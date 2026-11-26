package org.autojs.autojs.core.plugin.imagequant

import org.autojs.autojs.core.plugin.center.PluginAuthorizedState
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.util.AndroidUtils
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract

internal object ImageQuantPluginPolicy {

    fun rejectionCode(
        enabled: Boolean,
        authorizedState: PluginAuthorizedState,
        sameSignerAsHost: Boolean,
        contractVersion: Int,
        libimagequantVersion: String,
        libpngVersion: String,
        nativeLibraryName: String,
        nativeNdkVersion: String,
        nativeStl: String,
        nativeAbiVersion: Int,
        nativeAbis: String,
        hostVersionCode: Long,
        requiresHostVersion: Long?,
        maxHostVersion: Long?,
    ): ImageQuantPluginLoadError? = when {
        !enabled -> ImageQuantPluginLoadError.PLUGIN_DISABLED
        !sameSignerAsHost &&
                authorizedState != PluginAuthorizedState.OFFICIAL &&
                authorizedState != PluginAuthorizedState.TRUSTED ->
            ImageQuantPluginLoadError.IN_PROCESS_TRUST_REQUIRED
        contractVersion !in ImageQuantPluginContract.MIN_SUPPORTED_VERSION..ImageQuantPluginContract.MAX_SUPPORTED_VERSION ->
            ImageQuantPluginLoadError.CONTRACT_VERSION_UNSUPPORTED
        libimagequantVersion != ImageQuantPluginContract.EXPECTED_LIBIMAGEQUANT_VERSION ->
            ImageQuantPluginLoadError.LIBIMAGEQUANT_VERSION_UNSUPPORTED
        libpngVersion != ImageQuantPluginContract.EXPECTED_LIBPNG_VERSION ->
            ImageQuantPluginLoadError.LIBPNG_VERSION_UNSUPPORTED
        nativeLibraryName != ImageQuantPluginContract.NATIVE_LIBRARY_NAME ->
            ImageQuantPluginLoadError.NATIVE_LIBRARY_UNSUPPORTED
        nativeNdkVersion !in ImageQuantPluginContract.SUPPORTED_NATIVE_NDK_VERSIONS ->
            ImageQuantPluginLoadError.NATIVE_NDK_VERSION_MISMATCH
        nativeStl != ImageQuantPluginContract.EXPECTED_NATIVE_STL ->
            ImageQuantPluginLoadError.NATIVE_STL_MISMATCH
        nativeAbiVersion != ImageQuantPluginContract.EXPECTED_NATIVE_ABI_VERSION ->
            ImageQuantPluginLoadError.NATIVE_ABI_VERSION_MISMATCH
        normalizedAbis(nativeAbis) != ImageQuantPluginContract.SUPPORTED_ABIS.toSet() ->
            ImageQuantPluginLoadError.NATIVE_ABIS_MISMATCH
        requiresHostVersion == null || requiresHostVersion < ImageQuantPluginContract.REQUIRED_HOST_VERSION_CODE ->
            ImageQuantPluginLoadError.CONTRACT_METADATA_INVALID
        !PluginCapabilityResolver.isHostVersionCompatible(hostVersionCode, requiresHostVersion) ->
            ImageQuantPluginLoadError.HOST_VERSION_TOO_LOW
        maxHostVersion != null && hostVersionCode > maxHostVersion ->
            ImageQuantPluginLoadError.HOST_VERSION_TOO_HIGH
        else -> null
    }

    private fun normalizedAbis(value: String): Set<String> = value
        .split(',')
        .map(String::trim)
        .filter(String::isNotEmpty)
        .toSet()
}

/**
 * Orders the ABIs whose Image Quantization library can be loaded into the AutoJs6 process, the ABI of the process first
 * (docs/feedback-680/ROADMAP.md P31.4, Q177), like [org.autojs.autojs.core.plugin.opencv.OpenCvProcessAbiPolicy]: the
 * device lists of one bitness are the same for every process and may start with another ABI on an emulator with ARM
 * translation. An unknown instruction set keeps the device order.
 * zh-CN: 排列可以加载进 AutoJs6 进程的图像量化库的 ABI, 进程的 ABI 排在最前 (docs/feedback-680/ROADMAP.md P31.4, Q177), 与
 * [org.autojs.autojs.core.plugin.opencv.OpenCvProcessAbiPolicy] 相同: 同位数的设备列表对所有进程都相同, 在带 ARM 转译的模拟器上首项可能是别的 ABI.
 * 指令集未知时保持设备顺序.
 */
internal object ImageQuantProcessAbiPolicy {

    fun select(
        is64Bit: Boolean,
        supported32BitAbis: List<String>,
        supported64BitAbis: List<String>,
        processInstructionSet: String? = null,
    ): List<String> = AndroidUtils.preferProcessAbis(
        abis = if (is64Bit) supported64BitAbis else supported32BitAbis,
        instructionSet = processInstructionSet,
    )
}

internal object ImageQuantOptionsApiPolicy {

    fun supports(optionsApiVersion: Int): Boolean =
        optionsApiVersion >= ImageQuantPluginContract.MIN_OPTIONS_API_VERSION

    fun supportsQuantizationResult(optionsApiVersion: Int): Boolean =
        optionsApiVersion >= ImageQuantPluginContract.QUANTIZATION_RESULT_API_VERSION

    fun supportsColorIo(optionsApiVersion: Int): Boolean =
        optionsApiVersion >= ImageQuantPluginContract.COLOR_IO_API_VERSION

    fun supportsResourceControl(optionsApiVersion: Int): Boolean =
        optionsApiVersion >= ImageQuantPluginContract.RESOURCE_CONTROL_API_VERSION
}

internal object ImageQuantRuntimeLifecyclePolicy {

    fun rejectionCode(
        bundled: Boolean,
        loadedPackageIdentity: String?,
        currentPackageIdentity: String?,
        currentError: ImageQuantPluginLoadError?,
    ): ImageQuantPluginLoadError? = when {
        bundled -> null
        currentError != null -> currentError
        currentPackageIdentity == null -> ImageQuantPluginLoadError.PLUGIN_NOT_FOUND
        loadedPackageIdentity != currentPackageIdentity ->
            ImageQuantPluginLoadError.PLUGIN_CHANGED_RESTART_REQUIRED
        else -> null
    }
}
