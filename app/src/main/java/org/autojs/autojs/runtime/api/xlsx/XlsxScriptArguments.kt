package org.autojs.autojs.runtime.api.xlsx

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.google.gson.ToNumberPolicy
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Engine-neutral argument rules of the `xlsx` module (3-Tally Sheet roadmap P1.3, D34, appendix B): A1 references and ranges,
 * column letters, sheet selectors and the typed reading of option values. Every engine converts its script values into
 * plain JVM values first (`String`, `Boolean`, `Number`, `List`, `Map`, `Date`, null), so the rules below are shared by the
 * Rhino module and the Node / Bun bridge.
 * zh-CN: `xlsx` 模块与引擎无关的参数规则 (3-Tally Sheet 路线图 P1.3, D34, 附录 B): A1 引用与范围, 列字母, sheet 选择器与选项值的类型读取. 各引擎先把
 * 脚本值转为普通 JVM 值 (`String`, `Boolean`, `Number`, `List`, `Map`, `Date`, null), 因此下列规则由 Rhino 模块与 Node / Bun 桥接共用.
 */
internal object XlsxRanges {

    private val CELL = Regex("^\\$?([A-Za-z]{1,3})\\$?([0-9]{1,7})$")
    private val COLUMN = Regex("^\\$?([A-Za-z]{1,3})$")
    private val ROW = Regex("^\\$?([0-9]{1,7})$")

    /** Column letters of the 1-based [column] (1 -> `A`, 27 -> `AA`). zh-CN: 1 基列号 [column] 的列字母 (1 -> `A`, 27 -> `AA`). */
    fun columnLetters(column: Int): String {
        if (column < 1 || column > XlsxContract.MAX_COLUMNS_XLSX) throw invalidRange("column $column is outside 1..${XlsxContract.MAX_COLUMNS_XLSX}")
        val builder = StringBuilder()
        var rest = column
        while (rest > 0) {
            val digit = (rest - 1) % 26
            builder.append('A' + digit)
            rest = (rest - 1) / 26
        }
        return builder.reverse().toString()
    }

    /** The 1-based column number of [letters] (case-insensitive). zh-CN: [letters] 的 1 基列号 (不区分大小写). */
    fun columnNumber(letters: String): Int {
        if (letters.isEmpty() || letters.length > 3 || !letters.all { it in 'A'..'Z' || it in 'a'..'z' }) throw invalidRange("'$letters' is not a column")
        var number = 0
        for (char in letters.uppercase(Locale.ROOT)) number = number * 26 + (char - 'A' + 1)
        if (number > XlsxContract.MAX_COLUMNS_XLSX) throw invalidRange("column $letters is beyond ${columnLetters(XlsxContract.MAX_COLUMNS_XLSX)}")
        return number
    }

    /** A column given as a 1-based number or as letters, answered as letters. zh-CN: 以 1 基列号或列字母给出的列, 以列字母返回. */
    fun column(value: Any?, label: String): String = columnLetters(columnIndex(value, label))

    /** A column given as a 1-based number or as letters, answered as its 1-based number. zh-CN: 以 1 基列号或列字母给出的列, 以 1 基列号返回. */
    fun columnIndex(value: Any?, label: String): Int = when (value) {
        is Number -> XlsxValues.integer(value, label, 1, XlsxContract.MAX_COLUMNS_XLSX)
        is CharSequence -> {
            val text = value.toString().trim()
            COLUMN.matchEntire(text)?.let { columnNumber(it.groupValues[1]) }
                ?: throw invalidRange("'$label' must be a column number or letters, got '$text'")
        }
        else -> throw XlsxValues.invalid("'$label' must be a column number or letters, got ${XlsxValues.describe(value)}")
    }

    /** A 1-based row number. zh-CN: 1 基行号. */
    fun row(value: Any?, label: String): Int = XlsxValues.integer(value, label, 1, XlsxContract.MAX_ROWS_XLSX)

    /** The A1 reference of [row] and [column]. zh-CN: [row] 与 [column] 的 A1 引用. */
    fun cellRef(row: Int, column: Int): String {
        if (row < 1 || row > XlsxContract.MAX_ROWS_XLSX) throw invalidRange("row $row is outside 1..${XlsxContract.MAX_ROWS_XLSX}")
        return columnLetters(column) + row
    }

    /** One cell in A1 notation, normalized to upper case without `$`. zh-CN: A1 写法的单个单元格, 规范为大写且不含 `$`. */
    fun ref(value: Any?, label: String): String {
        val text = (value as? CharSequence)?.toString()?.trim()
            ?: throw XlsxValues.invalid("'$label' must be an A1 cell reference string, got ${XlsxValues.describe(value)}")
        val match = CELL.matchEntire(text) ?: throw invalidRange("'$label' must be one A1 cell such as B4, got '$text'")
        return cellRef(XlsxValues.integer(match.groupValues[2].toLong(), label, 1, XlsxContract.MAX_ROWS_XLSX), columnNumber(match.groupValues[1]))
    }

    /**
     * A range in A1 notation (`A1`, `A1:D20`, `B:B`, `B:D`, `3:3`, `3:7`), normalized to upper case without `$`; a reversed
     * range is reordered, mixed forms (`A1:C`) fail with `RANGE_INVALID`.
     * zh-CN: A1 写法的范围 (`A1`, `A1:D20`, `B:B`, `B:D`, `3:3`, `3:7`), 规范为大写且不含 `$`; 反向范围会被重新排序, 混合形式 (`A1:C`) 以
     * `RANGE_INVALID` 失败.
     */
    fun range(value: Any?, label: String): String {
        val text = (value as? CharSequence)?.toString()?.trim()
            ?: throw XlsxValues.invalid("'$label' must be an A1 range string, got ${XlsxValues.describe(value)}")
        val parts = text.split(':')
        if (parts.size > 2 || parts.any { it.isBlank() }) throw invalidRange("'$label' must be an A1 range such as A1:D20, B:B or 3:3, got '$text'")
        if (parts.size == 1) {
            CELL.matchEntire(parts[0]) ?: throw invalidRange("'$label' must be an A1 range such as A1:D20, B:B or 3:3, got '$text'")
            return ref(parts[0], label)
        }
        val (first, second) = parts
        val cells = CELL.matchEntire(first) to CELL.matchEntire(second)
        if (cells.first != null && cells.second != null) {
            val r1 = row(cells.first!!.groupValues[2].toLong(), label)
            val r2 = row(cells.second!!.groupValues[2].toLong(), label)
            val c1 = columnNumber(cells.first!!.groupValues[1])
            val c2 = columnNumber(cells.second!!.groupValues[1])
            return cellRef(minOf(r1, r2), minOf(c1, c2)) + ":" + cellRef(maxOf(r1, r2), maxOf(c1, c2))
        }
        val columns = COLUMN.matchEntire(first) to COLUMN.matchEntire(second)
        if (columns.first != null && columns.second != null) {
            val c1 = columnNumber(columns.first!!.groupValues[1])
            val c2 = columnNumber(columns.second!!.groupValues[1])
            return columnLetters(minOf(c1, c2)) + ":" + columnLetters(maxOf(c1, c2))
        }
        val rows = ROW.matchEntire(first) to ROW.matchEntire(second)
        if (rows.first != null && rows.second != null) {
            val r1 = row(rows.first!!.groupValues[1].toLong(), label)
            val r2 = row(rows.second!!.groupValues[1].toLong(), label)
            return "${minOf(r1, r2)}:${maxOf(r1, r2)}"
        }
        throw invalidRange("'$label' mixes a cell with a whole row or column ('$text'); use A1:D20, B:D or 3:7")
    }

    /** The A1 range of [rowCount] rows and [columnCount] columns written from [firstRow] in column A. zh-CN: 从 A 列 [firstRow] 行起写入的范围. */
    fun block(firstRow: Int, rowCount: Int, columnCount: Int): String? {
        if (rowCount <= 0 || columnCount <= 0) return null
        return cellRef(firstRow, 1) + ":" + cellRef(firstRow + rowCount - 1, columnCount)
    }

    private fun invalidRange(message: String): XlsxPluginException = XlsxErrorMapper.failure(XlsxErrorCodes.RANGE_INVALID, message)
}

/**
 * Typed reading of plain option values; every refusal is `INVALID_ARGUMENT` naming the option.
 * zh-CN: 普通选项值的类型读取; 每个拒绝都是指明选项名的 `INVALID_ARGUMENT`.
 */
internal object XlsxValues {

    private val gson = GsonBuilder().serializeNulls().disableHtmlEscaping().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create()

    fun invalid(message: String): XlsxPluginException = XlsxErrorMapper.failure(XlsxErrorCodes.INVALID_ARGUMENT, message)

    fun describe(value: Any?): String = when (value) {
        null -> "null"
        is CharSequence -> "a string"
        is Boolean -> "a boolean"
        is Number -> "a number"
        is Date -> "a Date"
        is List<*> -> "an array"
        is Map<*, *> -> "an object"
        else -> "a value of type " + value.javaClass.simpleName
    }

    fun string(value: Any?, label: String, allowBlank: Boolean = false): String {
        val text = (value as? CharSequence)?.toString() ?: throw invalid("'$label' must be a string, got ${describe(value)}")
        if (!allowBlank && text.isBlank()) throw invalid("'$label' must not be blank")
        return text
    }

    fun boolean(value: Any?, label: String): Boolean = value as? Boolean ?: throw invalid("'$label' must be a boolean, got ${describe(value)}")

    fun integer(value: Any?, label: String, min: Int, max: Int = Int.MAX_VALUE): Int {
        val number = value as? Number ?: throw invalid("'$label' must be an integer, got ${describe(value)}")
        val double = number.toDouble()
        if (double.isNaN() || double != Math.floor(double) || double < min || double > max) {
            throw invalid("'$label' must be an integer in $min..$max, got $number")
        }
        return double.toInt()
    }

    fun number(value: Any?, label: String, min: Double = 0.0): Double {
        val number = (value as? Number)?.toDouble() ?: throw invalid("'$label' must be a number, got ${describe(value)}")
        if (number.isNaN() || number.isInfinite() || number < min) throw invalid("'$label' must be a finite number >= $min, got $number")
        return number
    }

    fun list(value: Any?, label: String): List<Any?> = value as? List<*> ?: throw invalid("'$label' must be an array, got ${describe(value)}")

    @Suppress("UNCHECKED_CAST")
    fun map(value: Any?, label: String): Map<String, Any?> = value as? Map<String, Any?> ?: throw invalid("'$label' must be an object, got ${describe(value)}")

    fun strings(value: Any?, label: String): Array<String> = list(value, label).mapIndexed { index, item -> string(item, "$label[$index]", allowBlank = true) }.toTypedArray()

    /**
     * JSON of a plain value (a style spec, a rule, column widths ...) of at most [limit] UTF-8 bytes; dates become
     * `{"$d": epochMillis}`.
     * zh-CN: 普通值的 JSON, UTF-8 形式不超过 [limit] 字节; 日期成为 `{"$d": epochMillis}`.
     */
    fun json(value: Any?, label: String, limit: Int = XlsxContract.MAX_DOCUMENT_BYTES): String {
        val text = try {
            gson.toJson(jsonable(value, label, 0))
        } catch (e: XlsxPluginException) {
            throw e
        } catch (e: RuntimeException) {
            throw invalid("'$label' must be JSON-compatible: ${e.message.orEmpty()}")
        }
        if (text.toByteArray(Charsets.UTF_8).size > limit) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "'$label' is larger than $limit bytes as JSON")
        }
        return text
    }

    private fun jsonable(value: Any?, label: String, depth: Int): Any? {
        if (depth > 32) throw invalid("'$label' is nested too deeply")
        return when (value) {
            null, is String, is Boolean -> value
            is CharSequence -> value.toString()
            is Number -> {
                val double = value.toDouble()
                if (double.isNaN() || double.isInfinite()) throw invalid("'$label' holds $double, which JSON cannot carry")
                if (double == Math.floor(double) && Math.abs(double) < 9.007199254740991E15) double.toLong() else double
            }
            is Date -> mapOf(XlsxContract.FIELD_DATE to value.time)
            is List<*> -> value.map { jsonable(it, label, depth + 1) }
            is Map<*, *> -> LinkedHashMap<String, Any?>().also { out -> value.forEach { (k, v) -> if (k != null) out[k.toString()] = jsonable(v, label, depth + 1) } }
            else -> throw invalid("'$label' holds ${describe(value)}, which JSON cannot carry")
        }
    }

    /**
     * Parses a JSON document of the plugin into plain values: objects keep their key order, integral numbers become `Long`
     * (or `Int` when they fit), `{"$d": n}` stays an object (documents carry no dates).
     * zh-CN: 把插件的 JSON 文档解析为普通值: 对象保持键顺序, 整数成为 `Long` (能放下时为 `Int`), `{"$d": n}` 保持为对象 (文档不含日期).
     */
    fun parse(json: String?): Any? {
        if (json == null) return null
        return try {
            plain(JsonParser.parseString(json))
        } catch (e: RuntimeException) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the plugin answered malformed JSON: ${e.message.orEmpty()}")
        }
    }

    private fun plain(element: com.google.gson.JsonElement): Any? = when {
        element.isJsonNull -> null
        element.isJsonArray -> element.asJsonArray.map { plain(it) }
        element.isJsonObject -> LinkedHashMap<String, Any?>().also { out -> element.asJsonObject.entrySet().forEach { (k, v) -> out[k] = plain(v) } }
        element.asJsonPrimitive.isBoolean -> element.asBoolean
        element.asJsonPrimitive.isString -> element.asString
        else -> {
            val number = element.asBigDecimal
            when {
                number.scale() <= 0 || number.stripTrailingZeros().scale() <= 0 -> number.toLong().let { if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else it }
                else -> number.toDouble()
            }
        }
    }
}

/**
 * The options object of one script call: unknown keys are refused with `INVALID_ARGUMENT` before any plugin call
 * (docs/dev/plugin-xlsx-contract.md "Conventions"); nullish means no options.
 * zh-CN: 一次脚本调用的选项对象: 未知键在调用插件之前以 `INVALID_ARGUMENT` 拒绝 (docs/dev/plugin-xlsx-contract.md "Conventions"); nullish 表示无选项.
 */
internal class XlsxOptions private constructor(val method: String, private val values: Map<String, Any?>) {

    val keys: Set<String> get() = values.keys

    fun has(key: String): Boolean = values[key] != null

    operator fun get(key: String): Any? = values[key]

    fun string(key: String): String? = values[key]?.let { XlsxValues.string(it, label(key)) }

    fun boolean(key: String): Boolean? = values[key]?.let { XlsxValues.boolean(it, label(key)) }

    fun integer(key: String, min: Int, max: Int = Int.MAX_VALUE): Int? = values[key]?.let { XlsxValues.integer(it, label(key), min, max) }

    fun label(key: String) = "$method options.$key"

    /** A copy without [removed] keys, for options handed on to a nested step. zh-CN: 去掉 [removed] 键的副本, 供传给嵌套步骤的选项使用. */
    fun without(vararg removed: String): XlsxOptions = XlsxOptions(method, values.filterKeys { it !in removed })

    companion object {

        val EMPTY_MAP: Map<String, Any?> = emptyMap()

        fun of(value: Any?, method: String, allowed: Set<String>): XlsxOptions {
            val map = when (value) {
                null -> EMPTY_MAP
                is Map<*, *> -> LinkedHashMap<String, Any?>().also { out -> value.forEach { (k, v) -> if (k != null) out[k.toString()] = v } }
                else -> throw XlsxValues.invalid("$method options must be an object, got ${XlsxValues.describe(value)}")
            }
            val unknown = map.keys.filter { it !in allowed }
            if (unknown.isNotEmpty()) {
                throw XlsxValues.invalid("$method does not know the option" + (if (unknown.size > 1) "s " else " ") + unknown.joinToString { "'$it'" } +
                    "; known: " + allowed.sorted().joinToString())
            }
            return XlsxOptions(method, map)
        }
    }
}

/**
 * Default outputs of the convenience layer (roadmap P1.3): `<directory>/<source name>-<operation>-<timestamp>.<extension>`,
 * `/sdcard/Documents/3-Tally Sheet` by default, with `-2`, `-3` ... appended when the name is taken; the format of a path
 * follows its extension.
 * zh-CN: 便捷层的默认输出 (路线图 P1.3): `<目录>/<源名>-<操作>-<时间戳>.<扩展名>`, 默认目录 `/sdcard/Documents/3-Tally Sheet`, 重名时追加 `-2`, `-3` ...;
 * 路径的格式由扩展名决定.
 */
internal object XlsxOutputPaths {

    const val DIRECTORY_NAME = "3-Tally Sheet"

    /** The table formats by extension, ods included (roadmap P11.1, D234). zh-CN: 按扩展名识别的表格格式, 含 ods (路线图 P11.1, D234). */
    private val FORMATS = listOf(XlsxContract.FORMAT_XLSX, XlsxContract.FORMAT_XLSM, XlsxContract.FORMAT_XLS, XlsxContract.FORMAT_CSV, XlsxContract.FORMAT_TSV, XlsxContract.FORMAT_ODS)

    /** The format of [path] by its extension, or null. zh-CN: 按扩展名得到 [path] 的格式, 无法识别时为 null. */
    fun formatOf(path: String): String? = File(path).extension.lowercase(Locale.ROOT).takeIf { it in FORMATS }

    /** [format] checked against the known formats. zh-CN: 校验 [format] 是否为已知格式. */
    fun format(value: Any?, label: String): String {
        val text = XlsxValues.string(value, label).lowercase(Locale.ROOT)
        if (text !in FORMATS) throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "'$label' must be one of ${FORMATS.joinToString()}, got '$text'")
        return text
    }

    /** The file name of [path] without its extension. zh-CN: [path] 不含扩展名的文件名. */
    fun baseName(path: String?): String = path?.let { File(it).nameWithoutExtension }?.takeIf { it.isNotBlank() } ?: "sheet"

    fun timestamp(now: Date): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(now)

    /**
     * The default output in [directory] for [operation] on [source] (null for a new workbook); [taken] reports names in use.
     * zh-CN: [source] 上 [operation] 在 [directory] 中的默认输出 ([source] 为 null 表示新工作簿); [taken] 判断名称是否已被占用.
     */
    fun defaultOutput(directory: File, source: String?, operation: String, extension: String, now: Date, taken: (File) -> Boolean = File::exists): File {
        val stem = "${baseName(source)}-$operation-${timestamp(now)}"
        var candidate = File(directory, "$stem.$extension")
        var suffix = 2
        while (taken(candidate)) candidate = File(directory, "$stem-${suffix++}.$extension")
        return candidate
    }

    /** The default directory of a split. zh-CN: 拆分的默认目录. */
    fun defaultDirectory(directory: File, source: String?, operation: String, now: Date, taken: (File) -> Boolean = File::exists): File {
        val stem = "${baseName(source)}-$operation-${timestamp(now)}"
        var candidate = File(directory, stem)
        var suffix = 2
        while (taken(candidate)) candidate = File(directory, "$stem-${suffix++}")
        return candidate
    }
}
