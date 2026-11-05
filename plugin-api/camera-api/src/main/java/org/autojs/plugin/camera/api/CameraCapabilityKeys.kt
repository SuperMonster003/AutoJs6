package org.autojs.plugin.camera.api

import org.autojs.plugin.common.api.PluginCapabilityKeys

/**
 * Keys of the Bundle returned by ICameraPlugin.getCapabilities and of the `PluginInfo` capabilities (roadmap D42).
 * The `camera` prefix keeps them apart from the keys of other plugin families in the shared capability map.
 *
 * zh-CN: ICameraPlugin.getCapabilities 应答与 `PluginInfo` 能力表的键 (路线图 D42). 前缀 `camera` 使它们与其他插件家族在共享能力表中的键互不冲突.
 */
object CameraCapabilityKeys {

    /** Long; smallest host versionCode, at least CameraPluginIds.REQUIRED_HOST_VERSION_CODE. */
    const val REQUIRES_HOST_VERSION = PluginCapabilityKeys.REQUIRES_HOST_VERSION

    /** Int; the contract version the plugin implements (CameraContract.CONTRACT_VERSION). */
    const val CONTRACT_VERSION = "cameraContractVersion"

    /** String[]; subset of CameraContract.FEATURES. */
    const val FEATURES = "cameraFeatures"

    /** Boolean; whether the plugin holds android.permission.CAMERA right now. */
    const val PERMISSION_GRANTED = "cameraPermissionGranted"

    /** String; CameraX version of the plugin build, for diagnostics. */
    const val ENGINE_VERSION = "cameraEngineVersion"

    /** Int; number of cameras CameraX reports, 0 when the device has none or the permission is missing. */
    const val CAMERA_COUNT = "cameraCount"

    /** Boolean; true when analysis frames travel through SharedMemory (API 27+), false for the file path (API 24-26). */
    const val SHARED_MEMORY = "cameraSharedMemory"
}
