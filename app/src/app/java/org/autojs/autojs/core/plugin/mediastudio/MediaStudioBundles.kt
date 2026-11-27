package org.autojs.autojs.core.plugin.mediastudio

import android.os.Bundle
import android.os.Parcelable
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioError
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioRequestKeys

/**
 * Bundle plumbing of the media studio contract (`docs/dev/media-studio-plugin-protocol.md`, "Common rules"): requests
 * carry `contractVersion`, answers are checked for `errorCode`, a null answer and a version the host does not
 * implement, and plain values leave as Kotlin maps for the script layer.
 * zh-CN: 媒体加工契约的 Bundle 处理 (协议文档 "Common rules" 一节): 请求带 `contractVersion`, 应答检查 `errorCode`, 空应答与宿主未实现的版本,
 * 普通值以 Kotlin map 交给脚本层.
 */
internal object MediaStudioBundles {

    fun request(fill: Bundle.() -> Unit = {}): Bundle = Bundle().apply {
        putInt(MediaStudioContract.KEY_CONTRACT_VERSION, MediaStudioContract.CONTRACT_VERSION)
        fill()
    }

    /** The submit Bundle of [request]. zh-CN: [request] 对应的 submit Bundle. */
    fun submit(request: MediaStudioRequest): Bundle = request {
        putString(MediaStudioRequestKeys.OP, request.op)
        putStringArray(MediaStudioRequestKeys.INPUTS, request.inputs.toTypedArray())
        request.output?.let { putString(MediaStudioRequestKeys.OUTPUT, it) }
        putBundle(MediaStudioRequestKeys.OPTIONS, toBundle(request.options))
        request.timeline?.let { putBundle(MediaStudioRequestKeys.TIMELINE, toBundle(it)) }
        putString(MediaStudioRequestKeys.HOST_TOKEN, request.hostToken)
        putString(MediaStudioRequestKeys.ORIGIN, request.origin)
        putBoolean(MediaStudioRequestKeys.REGISTER_MEDIA, request.registerMedia)
    }

    /** Writes the values of [MediaStudioValues] into a Bundle. zh-CN: 把 [MediaStudioValues] 的值写入 Bundle. */
    fun toBundle(values: Map<String, Any>): Bundle = Bundle().apply {
        values.forEach { (key, value) ->
            when (value) {
                is String -> putString(key, value)
                is Boolean -> putBoolean(key, value)
                is Long -> putLong(key, value)
                is Int -> putLong(key, value.toLong())
                is Double -> putDouble(key, value)
                is Number -> putDouble(key, value.toDouble())
                is LongArray -> putLongArray(key, value)
                is DoubleArray -> putDoubleArray(key, value)
                is BooleanArray -> putBooleanArray(key, value)
                is Array<*> -> putStringArray(key, value.map { it.toString() }.toTypedArray())
                is Map<*, *> -> putBundle(key, toBundle(asStringMap(value)))
                is List<*> -> putParcelableArrayList(key, ArrayList<Bundle>(value.map { toBundle(asStringMap(it as Map<*, *>)) }))
                else -> throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, "options.$key cannot be sent")
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun asStringMap(map: Map<*, *>): Map<String, Any> = map as Map<String, Any>

    /** The error of an answer or callback Bundle, or null when it carries no error code. zh-CN: 应答或回调 Bundle 中的错误; 无错误码时为 null. */
    fun errorOf(bundle: Bundle?, taskId: Int? = null): MediaStudioError? {
        val code = bundle?.getString(MediaStudioContract.KEY_ERROR_CODE) ?: return null
        val message = bundle.getString(MediaStudioContract.KEY_ERROR_MESSAGE)
        // A plugin may repeat the code at the start of the message (`CODE: detail`); keep the detail once.
        // zh-CN: 插件可能在消息开头重复错误码 (`CODE: detail`); 只保留一次详情.
        val detail = MediaStudioErrorCodes.decode(message)?.takeIf { it.first == code }?.second ?: message
        return MediaStudioErrorMapper.normalize(code, detail, taskId)
    }

    /** [bundle] when it is a successful answer of a version the host implements; throws otherwise. zh-CN: 是宿主实现的版本的成功应答时返回 [bundle], 否则抛出. */
    fun answer(bundle: Bundle?, label: String, taskId: Int? = null): Bundle {
        if (bundle == null) throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INTERNAL_ERROR, "$label answered null", taskId = taskId)
        errorOf(bundle, taskId)?.let { throw MediaStudioPluginException(it) }
        if (bundle.containsKey(MediaStudioContract.KEY_CONTRACT_VERSION)) {
            val version = intOf(bundle, MediaStudioContract.KEY_CONTRACT_VERSION) ?: -1
            if (!MediaStudioContract.supportsContractVersion(version)) {
                throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE, "$label answered contract version $version", taskId = taskId)
            }
        }
        return bundle
    }

    /**
     * The plain values of [bundle] (strings, numbers, booleans, arrays as lists, nested Bundles as maps), without the
     * contract stamp and the error keys; Binder objects and descriptors are left out.
     * zh-CN: [bundle] 的普通值 (字符串, 数字, 布尔值, 数组转为列表, 嵌套 Bundle 转为 map), 不含契约版本与错误键; Binder 对象与描述符不包括在内.
     */
    fun plain(bundle: Bundle?): Map<String, Any?> {
        if (bundle == null) return emptyMap()
        val result = linkedMapOf<String, Any?>()
        bundle.keySet().sorted().forEach { key ->
            if (key == MediaStudioContract.KEY_CONTRACT_VERSION || key == MediaStudioContract.KEY_ERROR_CODE || key == MediaStudioContract.KEY_ERROR_MESSAGE) return@forEach
            val value = plainValue(@Suppress("DEPRECATION") bundle.get(key)) ?: return@forEach
            result[key] = value
        }
        return result
    }

    fun intOf(bundle: Bundle, key: String): Int? = PluginCapabilityResolver.coerceLong(@Suppress("DEPRECATION") bundle.get(key))?.toInt()

    fun longOf(bundle: Bundle, key: String): Long? = PluginCapabilityResolver.coerceLong(@Suppress("DEPRECATION") bundle.get(key))

    fun doubleOf(bundle: Bundle, key: String): Double? = when (val value = @Suppress("DEPRECATION") bundle.get(key)) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }

    /** A string array or string list of [bundle]. zh-CN: [bundle] 中的字符串数组或字符串列表. */
    fun stringsOf(bundle: Bundle, key: String): List<String>? = when (val value = @Suppress("DEPRECATION") bundle.get(key)) {
        is Array<*> -> value.mapNotNull { it?.toString() }
        is List<*> -> value.mapNotNull { it?.toString() }
        is String -> listOf(value)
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
        is Parcelable -> null
        else -> null
    }
}
