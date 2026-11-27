package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes

/**
 * Normalizes plain script values (already converted from JavaScript: strings, numbers, booleans, maps and lists) into the
 * shapes the options Bundle carries (`MediaStudioRequestKeys.OPTIONS`, like `JSON.stringify` would serialize them):
 * integral numbers up to 2^53 become Long, other numbers Double; null entries are dropped; a list becomes `Array<String>`,
 * `LongArray`, `DoubleArray`, `BooleanArray` or a list of maps (empty lists too), and a list mixing kinds is
 * INVALID_OPTIONS. Pure Kotlin; [MediaStudioBundles] writes the result into Bundles.
 * zh-CN: 把已从 JavaScript 转换的普通脚本值 (字符串, 数字, 布尔值, map 与 list) 规整为选项 Bundle (`MediaStudioRequestKeys.OPTIONS`, 与
 * `JSON.stringify` 的序列化一致) 所用的形态: 不超过 2^53 的整数值转为 Long, 其他数字转为 Double; 去掉值为 null 的条目; list 转为 `Array<String>`,
 * `LongArray`, `DoubleArray`, `BooleanArray` 或 map 列表 (空列表同样), 混合类型的 list 为 INVALID_OPTIONS. 纯 Kotlin; 由 [MediaStudioBundles]
 * 写入 Bundle.
 */
object MediaStudioValues {

    private const val MAX_EXACT = 9_007_199_254_740_992.0

    fun normalizeMap(values: Map<*, *>, name: String): Map<String, Any> {
        val result = linkedMapOf<String, Any>()
        values.forEach { (key, value) ->
            val childName = "$name.$key"
            normalize(value, childName)?.let { result[key.toString()] = it }
        }
        return result
    }

    fun normalize(value: Any?, name: String): Any? = when (value) {
        null -> null
        is CharSequence -> value.toString()
        is Boolean -> value
        is Number -> number(value)
        is Map<*, *> -> normalizeMap(value, name)
        is List<*> -> list(value, name)
        is Array<*> -> list(value.asList(), name)
        else -> throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, "$name must be a string, number, boolean, object or array")
    }

    private fun number(value: Number): Any {
        val double = value.toDouble()
        if (value is Long || value is Int || value is Short || value is Byte) return value.toLong()
        return if (!double.isNaN() && !double.isInfinite() && double == Math.floor(double) && Math.abs(double) <= MAX_EXACT) double.toLong() else double
    }

    private fun list(values: List<*>, name: String): Any {
        val items = values.mapIndexed { index, item ->
            normalize(item, "$name[$index]") ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, "$name[$index] must not be null")
        }
        if (items.isEmpty()) return emptyList<Map<String, Any>>()
        return when {
            items.all { it is String } -> items.map { it as String }.toTypedArray()
            items.all { it is Boolean } -> items.map { it as Boolean }.toBooleanArray()
            items.all { it is Long } -> items.map { it as Long }.toLongArray()
            items.all { it is Long || it is Double } -> items.map { (it as Number).toDouble() }.toDoubleArray()
            items.all { it is Map<*, *> } -> items.map {
                @Suppress("UNCHECKED_CAST")
                it as Map<String, Any>
            }
            else -> throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, "$name mixes value types")
        }
    }
}
