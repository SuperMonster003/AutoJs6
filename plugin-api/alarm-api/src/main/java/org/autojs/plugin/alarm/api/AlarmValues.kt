package org.autojs.plugin.alarm.api

/**
 * The value tree every alarm Bundle and event document maps to: `Map<String, Any?>` whose values are `null`, `String`,
 * `Boolean`, `Int`, `Long`, `Double`, `LongArray`, a list of strings, a nested map or a list of nested maps. Each of
 * these has exactly one Bundle representation ([AlarmBundles]) and one JSON representation ([AlarmJson]), so the
 * typed snapshots convert through this tree and the JVM tests cover the conversions without Android.
 *
 * Readers are lenient about numbers (a Bundle keeps `Int` and `Long` apart, JSON does not) and return null for a
 * missing key or a value of another type.
 *
 * zh-CN: 闹钟 Bundle 与事件文档共同映射到的值树: `Map<String, Any?>`, 值为 `null`, `String`, `Boolean`, `Int`, `Long`, `Double`, `LongArray`,
 * 字符串列表, 嵌套 map 或嵌套 map 的列表. 每种值都有唯一的 Bundle 表示 ([AlarmBundles]) 与 JSON 表示 ([AlarmJson]), 因此类型化快照经由这棵树
 * 转换, JVM 测试无需 Android 即可覆盖. 读取函数对数字宽松 (Bundle 区分 `Int` 与 `Long`, JSON 不区分), 键缺失或类型不符时返回 null.
 */
object AlarmValues {

    /** Whether [value] is a node of the value tree. */
    fun isWireValue(value: Any?): Boolean = when (value) {
        null, is String, is Boolean, is Int, is Long, is Double, is LongArray -> true
        is List<*> -> value.all { it is String } || value.all { it is Map<*, *> && isWireMap(it) }
        is Map<*, *> -> isWireMap(value)
        else -> false
    }

    /** Whether every key of [map] is a string and every value a node of the value tree. */
    fun isWireMap(map: Map<*, *>): Boolean = map.all { (key, value) -> key is String && isWireValue(value) }

    fun string(values: Map<String, Any?>, key: String): String? = values[key] as? String

    fun boolean(values: Map<String, Any?>, key: String): Boolean? = values[key] as? Boolean

    fun int(values: Map<String, Any?>, key: String): Int? = when (val value = values[key]) {
        is Int -> value
        is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else null
        is Double -> if (value % 1.0 == 0.0 && value >= Int.MIN_VALUE && value <= Int.MAX_VALUE) value.toInt() else null
        else -> null
    }

    fun long(values: Map<String, Any?>, key: String): Long? = when (val value = values[key]) {
        is Long -> value
        is Int -> value.toLong()
        is Double -> if (value % 1.0 == 0.0 && value >= Long.MIN_VALUE.toDouble() && value <= Long.MAX_VALUE.toDouble()) value.toLong() else null
        else -> null
    }

    fun double(values: Map<String, Any?>, key: String): Double? = when (val value = values[key]) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        is Float -> value.toDouble()
        else -> null
    }

    fun stringList(values: Map<String, Any?>, key: String): List<String>? {
        val list = values[key] as? List<*> ?: return null
        if (!list.all { it is String }) return null
        return list.map { it as String }
    }

    fun longList(values: Map<String, Any?>, key: String): List<Long>? = when (val value = values[key]) {
        is LongArray -> value.toList()
        is IntArray -> value.map(Int::toLong)
        is List<*> -> if (value.all { it is Number && (it !is Double || it % 1.0 == 0.0) }) value.map { (it as Number).toLong() } else null
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    fun map(values: Map<String, Any?>, key: String): Map<String, Any?>? {
        val map = values[key] as? Map<*, *> ?: return null
        if (!map.keys.all { it is String }) return null
        return map as Map<String, Any?>
    }

    @Suppress("UNCHECKED_CAST")
    fun mapList(values: Map<String, Any?>, key: String): List<Map<String, Any?>>? {
        val list = values[key] as? List<*> ?: return null
        if (!list.all { item -> item is Map<*, *> && item.keys.all { it is String } }) return null
        return list as List<Map<String, Any?>>
    }

    /** Puts [value] under [key] unless it is null; keeps the snapshots free of absent fields. */
    fun MutableMap<String, Any?>.putIfPresent(key: String, value: Any?) {
        if (value != null) this[key] = value
    }

    /** The failure every typed parser reports for a missing or mistyped required key. */
    fun missing(key: String): IllegalArgumentException =
        IllegalArgumentException(AlarmErrorCodes.encode(AlarmErrorCodes.INVALID_OPTIONS, "missing or invalid key '$key'"))
}
