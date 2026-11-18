package org.autojs.autojs.runtime.api.pdf

import android.os.Bundle
import com.google.gson.JsonElement
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper

/**
 * The plugin part of a script request (3-Paper PDF roadmap P1.3): contract keys with the value types the contract names
 * (String, Int, Long, Float, Double, Boolean, String / Int / Float arrays). Kept apart from `Bundle` so the JVM tests can
 * read what a script call sends; [writeTo] copies it into the request Bundle.
 *
 * zh-CN: 脚本请求的插件部分 (3-Paper PDF 路线图 P1.3): 契约键及契约规定的取值类型 (String, Int, Long, Float, Double, Boolean, String / Int / Float 数组).
 * 与 `Bundle` 分开, 使 JVM 测试能读取脚本调用发送的内容; [writeTo] 把它复制进请求 Bundle.
 */
class PdfRequest {

    private val entries = LinkedHashMap<String, Any>()

    val keys: Set<String> get() = entries.keys

    operator fun get(key: String): Any? = entries[key]

    fun has(key: String) = key in entries

    fun string(key: String): String? = entries[key] as? String

    fun put(key: String, value: Any): PdfRequest {
        require(value is String || value is Int || value is Long || value is Float || value is Double || value is Boolean || value is Array<*> || value is IntArray || value is FloatArray) {
            "unsupported request value for '$key': ${value.javaClass.name}"
        }
        entries[key] = value
        return this
    }

    fun putIfNotNull(key: String, value: Any?): PdfRequest = if (value == null) this else put(key, value)

    /** A copy with [other]'s entries added (later wins). zh-CN: 加入 [other] 条目后的副本 (后者优先). */
    fun plus(other: PdfRequest): PdfRequest = PdfRequest().also { copy ->
        copy.entries.putAll(entries)
        copy.entries.putAll(other.entries)
    }

    /** Copies every entry into [bundle]. zh-CN: 把每个条目复制进 [bundle]. */
    fun writeTo(bundle: Bundle) {
        entries.forEach { (key, value) ->
            when (value) {
                is String -> bundle.putString(key, value)
                is Int -> bundle.putInt(key, value)
                is Long -> bundle.putLong(key, value)
                is Float -> bundle.putFloat(key, value)
                is Double -> bundle.putDouble(key, value)
                is Boolean -> bundle.putBoolean(key, value)
                is IntArray -> bundle.putIntArray(key, value)
                is FloatArray -> bundle.putFloatArray(key, value)
                is Array<*> -> bundle.putStringArray(key, value.map { it as String }.toTypedArray())
            }
        }
    }

    /**
     * The parcel bytes these entries take inside a request Bundle (key, type tag and value as `Parcel.writeString16` and
     * `writeInt` lay them out), for the `MAX_OPTIONS_BYTES` budget the host keeps before sending.
     * zh-CN: 这些条目在请求 Bundle 中占用的 parcel 字节数 (键, 类型标记与值按 `Parcel.writeString16` 与 `writeInt` 的布局), 用于宿主发送前
     * 遵守 `MAX_OPTIONS_BYTES` 预算.
     */
    fun estimatedParcelBytes(): Int = entries.entries.sumOf { (key, value) ->
        parcelStringBytes(key) + 4 + when (value) {
            is String -> parcelStringBytes(value)
            is Long, is Double -> 8
            is IntArray -> 4 + 4 * value.size
            is FloatArray -> 4 + 4 * value.size
            is Array<*> -> 4 + value.sumOf { parcelStringBytes(it as String) }
            else -> 4
        }
    }

    /** A readable form for tests and diagnostics (arrays expanded). zh-CN: 供测试与诊断的可读形式 (数组展开). */
    fun toMap(): Map<String, Any> = entries.mapValues { (_, value) ->
        when (value) {
            is IntArray -> value.toList()
            is FloatArray -> value.toList()
            is Array<*> -> value.toList()
            else -> value
        }
    }

    override fun toString() = toMap().toString()

    companion object {

        /** Bytes of `Parcel.writeString16`: length, UTF-16 units and terminator, padded to 4. zh-CN: 长度, UTF-16 单元与结束符, 补齐到 4. */
        fun parcelStringBytes(text: String): Int = 4 + ((text.length + 1) * 2 + 3) / 4 * 4
    }
}

/**
 * Page ranges of the script API (protocol "Conventions"): a String `1-3,5,8-` (blanks ignored), one page number or an
 * array of page numbers / range strings. The host checks the syntax and sends the compact String; whether pages exist is
 * the plugin's check (`PAGE_OUT_OF_RANGE`), except where the host itself walks the pages ([expand]).
 *
 * zh-CN: 脚本 API 的页码范围 (协议 "Conventions" 一节): 字符串 `1-3,5,8-` (忽略空白), 单个页码或页码 / 范围字符串的数组. 宿主检查语法并发送紧凑的字符串;
 * 页是否存在由插件检查 (`PAGE_OUT_OF_RANGE`), 宿主自己逐页处理时 ([expand]) 除外.
 */
object PdfPageRanges {

    private val ITEM = Regex("^(\\d+)(-(\\d*))?$")

    /** The compact range of [value]; null when absent, null or `undefined`. zh-CN: [value] 的紧凑范围; 缺失, null 或 `undefined` 时为 null. */
    fun of(value: JsonElement?, label: String): String? {
        if (value == null || value.isJsonNull) return null
        return when {
            value.isJsonPrimitive && value.asJsonPrimitive.isString -> normalize(value.asString, label)
            value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> PdfScriptArguments.integral(value, label, 1.0, Int.MAX_VALUE.toDouble()).toLong().toString()
            value.isJsonArray -> {
                if (value.asJsonArray.isEmpty) throw PdfScriptArguments.invalid("'$label' must not be empty")
                val items = value.asJsonArray.mapIndexed { index, element ->
                    when {
                        element.isJsonPrimitive && element.asJsonPrimitive.isNumber -> PdfScriptArguments.integral(element, "$label[$index]", 1.0, Int.MAX_VALUE.toDouble()).toLong().toString()
                        element.isJsonPrimitive && element.asJsonPrimitive.isString -> normalize(element.asString, "$label[$index]")
                        else -> throw PdfScriptArguments.invalid("'$label[$index]' must be a page number or a page range, got ${PdfScriptArguments.brief(element)}")
                    }
                }
                compact(items.joinToString(","))
            }
            else -> throw PdfScriptArguments.invalid("'$label' must be a page range string, a page number or an array, got ${PdfScriptArguments.brief(value)}")
        }
    }

    /** Checks [text] and answers it without blanks. zh-CN: 检查 [text] 并返回去掉空白的形式. */
    fun normalize(text: String, label: String): String {
        val compact = text.filterNot { it.isWhitespace() }
        if (compact.isEmpty()) throw PdfScriptArguments.invalid("'$label' must not be empty")
        compact.split(',').forEach { item ->
            val match = ITEM.matchEntire(item) ?: throw PdfScriptArguments.invalid("'$label' is not a page range (use '1-3,5,8-'), got \"${text.take(60)}\"")
            val start = match.groupValues[1].toLongOrNull()?.takeIf { it in 1..Int.MAX_VALUE }
                ?: throw PdfScriptArguments.invalid("'$label' counts pages from 1, got \"${text.take(60)}\"")
            val end = match.groupValues[3]
            if (end.isNotEmpty()) {
                val last = end.toLongOrNull()?.takeIf { it in 1..Int.MAX_VALUE } ?: throw PdfScriptArguments.invalid("'$label' counts pages from 1, got \"${text.take(60)}\"")
                if (last < start) throw PdfScriptArguments.invalid("'$label' has the range $item whose end is before its start")
            }
        }
        return compact
    }

    /**
     * The pages [range] selects in a document of [pageCount] pages, ascending without duplicates; null selects every page.
     * A page above [pageCount] fails with `PAGE_OUT_OF_RANGE`, like the plugin.
     * zh-CN: [range] 在 [pageCount] 页的文档里选中的页, 升序且无重复; null 选中全部页. 超过 [pageCount] 的页与插件一样以 `PAGE_OUT_OF_RANGE` 失败.
     */
    fun expand(range: String?, pageCount: Int): List<Int> {
        if (range == null) return (1..pageCount).toList()
        val pages = sortedSetOf<Int>()
        normalize(range, "pages").split(',').forEach { item ->
            val match = ITEM.matchEntire(item)!!
            val start = match.groupValues[1].toInt()
            val end = when {
                match.groupValues[2].isEmpty() -> start
                match.groupValues[3].isEmpty() -> pageCount
                else -> match.groupValues[3].toInt()
            }
            if (start > pageCount || end > pageCount) {
                throw PdfErrorMapper.failure(PdfErrorCodes.PAGE_OUT_OF_RANGE, "page range $item is outside 1..$pageCount")
            }
            for (page in start..end) pages += page
        }
        return pages.toList()
    }

    /**
     * The first page [range] selects (its smallest start), without knowing the page count; null selects from page 1.
     * zh-CN: [range] 选中的第一页 (各项起点的最小值), 不需要知道总页数; null 从第 1 页起.
     */
    fun first(range: String?): Int = range?.let { normalize(it, "pages").split(',').minOf { item -> item.substringBefore('-').toInt() } } ?: 1

    /** Joins consecutive single pages into ranges: `1,2,3,5` -> `1-3,5`. zh-CN: 把连续的单页合并成范围: `1,2,3,5` -> `1-3,5`. */
    fun compact(range: String): String {
        val items = range.split(',')
        if (items.any { it.contains('-') }) return range
        val numbers = items.map { it.toInt() }
        val parts = mutableListOf<String>()
        var start = numbers.first()
        var previous = start
        for (number in numbers.drop(1) + Int.MIN_VALUE) {
            if (number == previous + 1 && previous != Int.MAX_VALUE) {
                previous = number
                continue
            }
            parts += if (start == previous) "$start" else "$start-$previous"
            start = number
            previous = number
        }
        return parts.joinToString(",")
    }
}
