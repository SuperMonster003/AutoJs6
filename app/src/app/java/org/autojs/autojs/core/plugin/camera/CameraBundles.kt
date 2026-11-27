package org.autojs.autojs.core.plugin.camera

import android.os.Bundle
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraResultKeys

/**
 * Bundle plumbing of the camera contract (`docs/dev/camera-plugin-protocol-v1.md`, "Common rules"): requests carry the
 * agreed `contractVersion`, answers are checked for `errorCode`, a null answer and a version the host does not
 * implement, and plain values leave as Kotlin maps for the script layer.
 * zh-CN: 相机契约的 Bundle 处理 (协议文档 "Common rules" 一节): 请求带商定的 `contractVersion`, 应答检查 `errorCode`, 空应答与宿主未实现的版本,
 * 普通值以 Kotlin map 交给脚本层.
 */
internal object CameraBundles {

    fun request(contractVersion: Int, fill: Bundle.() -> Unit = {}): Bundle = Bundle().apply {
        putInt(CameraContract.KEY_CONTRACT_VERSION, contractVersion)
        fill()
    }

    /** The error of an answer or callback Bundle, or null when it carries no error code. zh-CN: 应答或回调 Bundle 中的错误; 无错误码时为 null. */
    fun errorOf(bundle: Bundle?): CameraError? {
        val code = bundle?.getString(CameraContract.KEY_ERROR_CODE) ?: return null
        return CameraErrorMapper.normalize(
            code = code,
            message = bundle.getString(CameraContract.KEY_ERROR_MESSAGE),
            holder = bundle.getString(CameraResultKeys.HOLDER),
            cameraId = bundle.getString(CameraResultKeys.ERROR_CAMERA_ID),
            limit = longOf(bundle, CameraResultKeys.LIMIT),
        )
    }

    /** [bundle] when it is a successful answer of a version the host implements; throws [CameraPluginException] otherwise. zh-CN: 是宿主实现的版本的成功应答时返回 [bundle], 否则抛出 [CameraPluginException]. */
    fun answer(bundle: Bundle?, label: String): Bundle {
        if (bundle == null) throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "$label answered null")
        errorOf(bundle)?.let { throw CameraPluginException(it) }
        if (bundle.containsKey(CameraContract.KEY_CONTRACT_VERSION)) {
            val version = intOf(bundle, CameraContract.KEY_CONTRACT_VERSION) ?: -1
            if (!CameraContract.supportsContractVersion(version)) {
                throw CameraErrorMapper.failure(CameraErrorCodes.UNSUPPORTED, "$label answered contract version $version")
            }
        }
        return bundle
    }

    /**
     * The plain values of [bundle] (strings, numbers, booleans, string arrays as lists, nested Bundles and Bundle arrays
     * as maps), without the contract stamp and the error keys; Binder objects and descriptors are left out.
     * zh-CN: [bundle] 的普通值 (字符串, 数字, 布尔值, 字符串数组转为列表, 嵌套 Bundle 与 Bundle 数组转为 map), 不含契约版本与错误键;
     * Binder 对象与描述符不包括在内.
     */
    fun plain(bundle: Bundle?): Map<String, Any?> {
        if (bundle == null) return emptyMap()
        val result = linkedMapOf<String, Any?>()
        bundle.keySet().sorted().forEach { key ->
            if (key == CameraContract.KEY_CONTRACT_VERSION || key == CameraContract.KEY_ERROR_CODE || key == CameraContract.KEY_ERROR_MESSAGE) return@forEach
            val value = plainValue(@Suppress("DEPRECATION") bundle.get(key)) ?: return@forEach
            result[key] = value
        }
        return result
    }

    fun intOf(bundle: Bundle, key: String): Int? = wholeNumber(@Suppress("DEPRECATION") bundle.get(key))?.toInt()

    fun longOf(bundle: Bundle, key: String): Long? = wholeNumber(@Suppress("DEPRECATION") bundle.get(key))

    /**
     * A whole number of a plugin Bundle, zero and negative values included (frame block 0, exposure index -2);
     * `PluginCapabilityResolver.coerceLong` keeps only positive values, as it reads host versions, and dropped every
     * frame of block 0.
     * zh-CN: 插件 Bundle 中的整数, 包括零与负数 (第 0 块的帧, 曝光索引 -2); `PluginCapabilityResolver.coerceLong` 读取宿主版本号, 只保留正数,
     * 曾使第 0 块的每一帧都被丢弃.
     */
    fun wholeNumber(value: Any?): Long? = when (value) {
        is Long -> value
        is Int -> value.toLong()
        is Short -> value.toLong()
        is Byte -> value.toLong()
        is Double -> value.toLong()
        is Float -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }

    private fun plainValue(value: Any?): Any? = when (value) {
        null -> null
        is String, is Boolean, is Int, is Long, is Float, is Double, is Short, is Byte -> value
        is Bundle -> plain(value)
        is Array<*> -> value.mapNotNull { plainValue(it) }
        is IntArray -> value.toList()
        is LongArray -> value.toList()
        is FloatArray -> value.toList()
        is DoubleArray -> value.toList()
        is BooleanArray -> value.toList()
        is List<*> -> value.mapNotNull { plainValue(it) }
        else -> null
    }
}
