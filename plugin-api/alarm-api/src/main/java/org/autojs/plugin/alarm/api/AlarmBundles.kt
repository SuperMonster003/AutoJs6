package org.autojs.plugin.alarm.api

import android.os.Bundle

/**
 * Bridge between the value tree of [AlarmValues] and `Bundle` (roadmap T24): nested maps become nested Bundles, map
 * lists parcelable array lists of Bundles, string lists string arrays, `LongArray` long arrays; a null value is kept as
 * a present key with a null value, which a patch reads as "clear this option". Values of other types found in a
 * Bundle are dropped. The host and the plugin both encode through here, so a snapshot written by one side reads back
 * unchanged on the other.
 *
 * zh-CN: [AlarmValues] 值树与 `Bundle` 之间的桥 (路线图 T24): 嵌套 map 成为嵌套 Bundle, map 列表成为 Bundle 的 parcelable array list, 字符串列表
 * 成为字符串数组, `LongArray` 成为 long 数组; null 值保留为 "键存在, 值为 null", 补丁据此表示 "清除该选项". Bundle 中的其他类型值被丢弃. 宿主与
 * 插件都经由这里编码, 因此一侧写出的快照在另一侧原样读回.
 */
object AlarmBundles {

    /** A request or answer stamped with [AlarmContract.KEY_CONTRACT_VERSION]. */
    fun of(values: Map<String, Any?> = emptyMap()): Bundle = toBundle(values).apply {
        putInt(AlarmContract.KEY_CONTRACT_VERSION, AlarmContract.CONTRACT_VERSION)
    }

    /** A failed answer carrying [code] and [message]. */
    fun error(code: String, message: String? = null): Bundle = of().apply {
        putString(AlarmContract.KEY_ERROR_CODE, if (AlarmErrorCodes.isKnown(code)) code else AlarmErrorCodes.INTERNAL)
        message?.let { putString(AlarmContract.KEY_ERROR_MESSAGE, truncateUtf8(it, AlarmLimits.MAX_ERROR_MESSAGE_BYTES)) }
    }

    /** The error code and message of a failed answer, or null when [bundle] carries no error code. */
    fun errorOf(bundle: Bundle?): Pair<String, String>? {
        val code = bundle?.getString(AlarmContract.KEY_ERROR_CODE) ?: return null
        return (if (AlarmErrorCodes.isKnown(code)) code else AlarmErrorCodes.INTERNAL) to bundle.getString(AlarmContract.KEY_ERROR_MESSAGE).orEmpty()
    }

    /** Encodes [values]; throws [IllegalArgumentException] for a value outside the value tree. */
    fun toBundle(values: Map<String, Any?>): Bundle {
        val bundle = Bundle()
        values.forEach { (key, value) -> put(bundle, key, value) }
        return bundle
    }

    /** Decodes [bundle] (null reads as an empty map). */
    fun fromBundle(bundle: Bundle?): Map<String, Any?> {
        if (bundle == null) return emptyMap()
        val values = LinkedHashMap<String, Any?>()
        for (key in bundle.keySet()) {
            @Suppress("DEPRECATION")
            val raw = bundle.get(key)
            if (raw == null) {
                values[key] = null
                continue
            }
            decode(raw)?.let { values[key] = it }
        }
        return values
    }

    private fun put(bundle: Bundle, key: String, value: Any?) {
        when (value) {
            null -> bundle.putString(key, null)
            is String -> bundle.putString(key, value)
            is Boolean -> bundle.putBoolean(key, value)
            is Int -> bundle.putInt(key, value)
            is Long -> bundle.putLong(key, value)
            is Double -> bundle.putDouble(key, value)
            is LongArray -> bundle.putLongArray(key, value)
            is Map<*, *> -> {
                require(AlarmValues.isWireMap(value)) { "Not a value tree map under '$key'" }
                @Suppress("UNCHECKED_CAST")
                bundle.putBundle(key, toBundle(value as Map<String, Any?>))
            }
            is List<*> -> when {
                value.all { it is String } -> bundle.putStringArray(key, value.map { it as String }.toTypedArray())
                value.all { it is Map<*, *> } -> {
                    @Suppress("UNCHECKED_CAST")
                    bundle.putParcelableArrayList(key, ArrayList(value.map { toBundle(it as Map<String, Any?>) }))
                }
                else -> throw IllegalArgumentException("Mixed list under '$key'")
            }
            else -> throw IllegalArgumentException("Not a value tree node under '$key': ${value::class.java.name}")
        }
    }

    private fun decode(raw: Any): Any? = when (raw) {
        is String, is Boolean, is Int, is Long, is Double, is LongArray -> raw
        is Float -> raw.toDouble()
        is IntArray -> LongArray(raw.size) { raw[it].toLong() }
        is Bundle -> fromBundle(raw)
        is Array<*> -> if (raw.all { it is String }) raw.map { it as String } else null
        is List<*> -> when {
            raw.all { it is Bundle } -> raw.map { fromBundle(it as Bundle) }
            raw.all { it is String } -> raw.map { it as String }
            else -> null
        }
        else -> null
    }

    /** [text] cut to at most [maxBytes] UTF-8 bytes on a character boundary. */
    fun truncateUtf8(text: String, maxBytes: Int): String {
        if (text.toByteArray(Charsets.UTF_8).size <= maxBytes) return text
        val out = StringBuilder()
        var bytes = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val size = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8).size
            if (bytes + size > maxBytes) break
            out.appendCodePoint(codePoint)
            bytes += size
            index += Character.charCount(codePoint)
        }
        return out.toString()
    }
}
