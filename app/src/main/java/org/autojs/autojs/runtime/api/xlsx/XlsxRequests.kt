package org.autojs.autojs.runtime.api.xlsx

import android.os.Bundle
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import java.util.Locale

/**
 * One request of the XLSX contract as typed plain values (`String`, `Boolean`, `Int`, `Long`, `Double`, `IntArray`,
 * `Array<String>`), so the serialization of script options is testable on the JVM; [toBundle] makes the Binder request.
 * [put] with null leaves a key out; [putNull] keeps it with a null value (roadmap appendix D Q16 (a)).
 * zh-CN: XLSX 契约的一个请求, 以带类型的普通值表示 (`String`, `Boolean`, `Int`, `Long`, `Double`, `IntArray`, `Array<String>`), 使脚本选项的序列化
 * 可在 JVM 上测试; [toBundle] 生成 Binder 请求. [put] 传入 null 时不带该键; [putNull] 以 null 值保留该键 (路线图附录 D Q16 (a)).
 */
internal class XlsxRequest {

    val values = LinkedHashMap<String, Any>()

    fun put(key: String, value: Any?): XlsxRequest = apply {
        when (value) {
            null -> values.remove(key)
            is String, is Boolean, is Int, is Long, is Double, is IntArray -> values[key] = value
            is Array<*> -> values[key] = value.map { it as String }.toTypedArray()
            else -> throw IllegalArgumentException("unsupported request value for '$key': ${value.javaClass.name}")
        }
    }

    /**
     * Keeps [key] with a null value, which the Bundle carries as a present key (`containsKey` true, `getString` null).
     * zh-CN: 以 null 值保留 [key], Bundle 中该键存在 (`containsKey` 为 true, `getString` 为 null).
     */
    fun putNull(key: String): XlsxRequest = apply { values[key] = NULL }

    /** Whether [key] is kept with a null value. zh-CN: [key] 是否以 null 值保留. */
    fun isNull(key: String): Boolean = values[key] === NULL

    operator fun get(key: String): Any? = values[key]?.takeUnless { it === NULL }

    /** A copy to vary for the next page or call. zh-CN: 供下一页或下一次调用修改的副本. */
    fun copy(): XlsxRequest = XlsxRequest().also { it.values.putAll(values) }

    fun toBundle(): Bundle = Bundle().also { bundle ->
        values.forEach { (key, value) ->
            when (value) {
                is String -> bundle.putString(key, value)
                is Boolean -> bundle.putBoolean(key, value)
                is Int -> bundle.putInt(key, value)
                is Long -> bundle.putLong(key, value)
                is Double -> bundle.putDouble(key, value)
                is IntArray -> bundle.putIntArray(key, value)
                is Array<*> -> bundle.putStringArray(key, value.map { it as String }.toTypedArray())
                NULL -> bundle.putString(key, null)
            }
        }
    }

    private object NULL
}

/**
 * Script options of the `xlsx` API (roadmap appendix B) to contract requests (docs/dev/plugin-xlsx-contract.md): the option
 * sets each method knows, sheet selectors, the writer layout values as the JSON the contract carries, and the run
 * operations; the layout options of `write` are checked by [XlsxLayout] and travel on the last `writeRows` chunk.
 * zh-CN: `xlsx` API 的脚本选项 (路线图附录 B) 到契约请求 (docs/dev/plugin-xlsx-contract.md) 的转换: 每个方法认识的选项集合, sheet 选择器, 写入器的
 * 版式值转为契约携带的 JSON, 以及 run 操作; `write` 的版式选项由 [XlsxLayout] 校验, 随最后一块 `writeRows` 发送.
 */
internal object XlsxRequests {

    private val SOURCE_KEYS = setOf("password", "format", "encoding", "delimiter", "parseNumbers", "parseBooleans")

    val OPEN_KEYS = SOURCE_KEYS + "mode"
    val INFO_KEYS = SOURCE_KEYS
    val ROW_KEYS = setOf("sheet", "range", "from", "to", "header", "cells", "formatted", "blankRows", "trim", "limit")
    val READ_KEYS = OPEN_KEYS + ROW_KEYS
    val READ_ALL_KEYS = READ_KEYS - "sheet"
    val SHEET_READ_KEYS = ROW_KEYS - "sheet"
    val EACH_ROW_KEYS = setOf("batch", "from", "to", "range", "header", "cells", "formatted", "blankRows", "trim")
    val LAYOUT_KEYS = XlsxLayout.KEYS
    val WRITE_KEYS = setOf("sheet", "header", "format", "encoding", "delimiter", "bom", "password", "dateFormat", "formulas", "evaluate") + LAYOUT_KEYS
    val WRITE_ALL_KEYS = WRITE_KEYS - "sheet"
    val APPEND_KEYS = setOf("sheet", "header", "createIfMissing", "password", "dateFormat", "formulas", "encoding", "delimiter") + LAYOUT_KEYS
    val CONVERT_KEYS = setOf("sheet", "format", "sourceFormat", "encoding", "sourceEncoding", "delimiter", "bom", "password", "parseNumbers", "formatted")
    val TO_CSV_KEYS = setOf("sheet", "encoding", "sourceEncoding", "delimiter", "bom", "password", "formatted")
    val MERGE_KEYS = setOf("mode", "header", "sheetNames", "passwords", "outputPassword", "format")
    val SPLIT_KEYS = setOf("by", "namePattern", "password", "sheet", "header")
    val DEDUPE_KEYS = setOf("sheet", "columns", "keep", "header", "password")
    val RECALC_KEYS = setOf("output", "password")
    val PASSWORD_KEYS = setOf("password")
    val SNIFF_KEYS = emptySet<String>()
    val CREATE_KEYS = setOf("format", "sheet")
    val WRITER_KEYS = setOf("sheet", "header", "format", "encoding", "delimiter", "bom", "password", "columnWidths", "freeze", "autoFilter")
    val WRITER_SHEET_KEYS = setOf("header", "columnWidths", "freeze", "autoFilter")
    val SAVE_KEYS = setOf("password", "format", "evaluate")
    val VIEW_KEYS = setOf("title", "sheet", "header", "columns", "selectable", "password", "format", "encoding", "delimiter")
    val ADD_SHEET_KEYS = setOf("index")
    val CELL_KEYS = setOf("cells", "formatted")
    val SET_ROWS_KEYS = setOf("style", "dateFormat", "formulas")
    val FIND_KEYS = setOf("regex", "caseSensitive", "range", "limit", "offset")
    val SORT_KEYS = setOf("desc", "hasHeader", "range")
    val HYPERLINK_KEYS = setOf("label")
    val COMMENT_KEYS = setOf("author")
    val IMAGE_KEYS = setOf("from", "to", "width", "height")
    val WRITER_ROW_KEYS = setOf("style")
    val VIEW_CLOSE_KEYS = setOf("finish")

    /**
     * Every format of an existing source the plugin may read; ods needs a plugin of contract version 2 that reads it, checked
     * before the call (3-Tally Sheet roadmap P11.1, D234).
     * zh-CN: 插件可读取的已有源文件格式; ods 需要读取 ods 的契约版本 2 插件, 在调用前检查 (3-Tally Sheet 路线图 P11.1, D234).
     */
    private val FORMATS = listOf(XlsxContract.FORMAT_XLSX, XlsxContract.FORMAT_XLSM, XlsxContract.FORMAT_XLS, XlsxContract.FORMAT_CSV, XlsxContract.FORMAT_TSV, XlsxContract.FORMAT_ODS)

    private val TEXT_FORMATS = setOf(XlsxContract.FORMAT_CSV, XlsxContract.FORMAT_TSV)

    fun isText(format: String?): Boolean = format in TEXT_FORMATS

    /** Sheet selector: a name, or a 1-based index. zh-CN: sheet 选择器: 名称或 1 基序号. */
    fun putSheet(request: XlsxRequest, value: Any?, label: String) {
        when (value) {
            null -> Unit
            is Number -> request.put(XlsxContract.KEY_SHEET_INDEX, XlsxValues.integer(value, label, 1))
            is CharSequence -> request.put(XlsxContract.KEY_SHEET, XlsxValues.string(value, label))
            else -> throw XlsxValues.invalid("'$label' must be a sheet name or a 1-based index, got ${XlsxValues.describe(value)}")
        }
    }

    fun format(value: Any?, label: String): String {
        val text = XlsxValues.string(value, label).lowercase(Locale.ROOT)
        if (text !in FORMATS) throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "'$label' must be one of ${FORMATS.joinToString()}, got '$text'")
        return text
    }

    private fun putSource(request: XlsxRequest, options: XlsxOptions, displayName: String?) {
        request.put(XlsxContract.KEY_DISPLAY_NAME, displayName)
        options["format"]?.let { request.put(XlsxContract.KEY_SOURCE_FORMAT, format(it, options.label("format"))) }
        request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
        request.put(XlsxContract.KEY_ENCODING, options.string("encoding"))
        request.put(XlsxContract.KEY_DELIMITER, options.string("delimiter"))
        request.put(XlsxContract.KEY_PARSE_NUMBERS, options.boolean("parseNumbers"))
        request.put(XlsxContract.KEY_PARSE_BOOLEANS, options.boolean("parseBooleans"))
    }

    /** `open`: the source keys plus `mode`. zh-CN: `open`: 源文件键加 `mode`. */
    fun open(options: XlsxOptions, displayName: String?): XlsxRequest = XlsxRequest().also { request ->
        putSource(request, options, displayName)
        options["mode"]?.let { mode ->
            val text = XlsxValues.string(mode, options.label("mode"))
            if (text !in XlsxContract.MODES) throw XlsxValues.invalid("'${options.label("mode")}' must be one of ${XlsxContract.MODES.joinToString()}, got '$text'")
            request.put(XlsxContract.KEY_MODE, text)
        }
    }

    /** `readRows` (and `streamRows` with [batch]) from row [from] on. zh-CN: 从 [from] 行起的 `readRows` (带 [batch] 时为 `streamRows`). */
    fun rows(options: XlsxOptions, sheet: Any?, from: Int? = null, batch: Boolean = false): XlsxRequest = XlsxRequest().also { request ->
        putSheet(request, sheet, options.label("sheet"))
        options["range"]?.let { request.put(XlsxContract.KEY_RANGE, XlsxRanges.range(it, options.label("range"))) }
        val first = from ?: options["from"]?.let { XlsxRanges.row(it, options.label("from")) }
        request.put(XlsxContract.KEY_FROM, first)
        options["to"]?.let { request.put(XlsxContract.KEY_TO, XlsxRanges.row(it, options.label("to"))) }
        val to = request[XlsxContract.KEY_TO] as Int?
        if (first != null && to != null && to < first) throw XlsxErrorMapper.failure(XlsxErrorCodes.RANGE_INVALID, "'${options.label("to")}' ($to) is before row $first")
        request.put(XlsxContract.KEY_HEADER, options.boolean("header"))
        request.put(XlsxContract.KEY_CELLS, options.boolean("cells"))
        request.put(XlsxContract.KEY_FORMATTED, options.boolean("formatted"))
        request.put(XlsxContract.KEY_BLANK_ROWS, options.boolean("blankRows"))
        request.put(XlsxContract.KEY_TRIM, options.boolean("trim"))
        if (!batch) request.put(XlsxContract.KEY_LIMIT, options.integer("limit", 0))
        if (batch) request.put(XlsxContract.KEY_BATCH, options.integer("batch", 1, XlsxContract.ROW_CHUNK_ROWS) ?: XlsxContract.ROW_CHUNK_ROWS)
    }

    /**
     * Header names of a write: a string array; `true` / `false` say whether the first written row is a header (styled by
     * `styles.header`).
     * zh-CN: 写入的表头: 字符串数组; `true` / `false` 表示首个写入的行是否为表头 (由 `styles.header` 设置样式).
     */
    fun putHeader(request: XlsxRequest, value: Any?, label: String) {
        when (value) {
            null -> Unit
            is Boolean -> request.put(XlsxContract.KEY_HEADER, value)
            is List<*> -> {
                val names = XlsxValues.strings(value, label)
                if (names.isEmpty()) throw XlsxValues.invalid("'$label' must name at least one column")
                if (names.size > XlsxContract.MAX_COLUMNS_XLSX) throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "'$label' names more than ${XlsxContract.MAX_COLUMNS_XLSX} columns")
                request.put(XlsxContract.KEY_HEADER_NAMES, names)
                request.put(XlsxContract.KEY_HEADER, true)
            }
            else -> throw XlsxValues.invalid("'$label' must be a boolean or an array of column names, got ${XlsxValues.describe(value)}")
        }
    }

    /**
     * Writer `columnWidths` as contract JSON (`{"A": 12, "B": "auto"}`); `'auto'` covers the [columnCount] header columns.
     * zh-CN: 写入器的 `columnWidths` 转为契约 JSON (`{"A": 12, "B": "auto"}`); `'auto'` 覆盖 [columnCount] 个表头列.
     */
    fun columnWidths(value: Any?, label: String, columnCount: Int): String {
        if (value is CharSequence && value.toString() == XlsxLayout.AUTO && columnCount == 0) {
            throw XlsxValues.invalid("'$label' 'auto' needs 'header' to know the columns; give the widths by column instead")
        }
        return XlsxValues.json(XlsxLayout.widths(value, label, columnCount), label)
    }

    /** Writer `freeze` as contract JSON (`{"rows": 1, "cols": 0}`). zh-CN: 写入器的 `freeze` 转为契约 JSON. */
    fun freeze(value: Any?, label: String): String {
        val (rows, cols) = XlsxLayout.freeze(value, label)
        return XlsxValues.json(linkedMapOf("rows" to rows, "cols" to cols), label)
    }

    /** Writer `autoFilter`: an A1 range, or `*` for the rows written. zh-CN: 写入器的 `autoFilter`: A1 区域, 或 `*` 表示写入的行. */
    fun autoFilter(value: Any?, label: String): String = XlsxLayout.autoFilter(value, label)

    /** A style given as a spec object (JSON) or a style id. zh-CN: 以规格对象 (JSON) 或样式 id 给出的样式. */
    fun putStyle(request: XlsxRequest, value: Any?, label: String) {
        when (value) {
            null -> Unit
            is Number -> request.put(XlsxContract.KEY_STYLE_ID, XlsxValues.integer(value, label, 0))
            is Map<*, *> -> request.put(XlsxContract.KEY_STYLE, XlsxValues.json(value, label))
            else -> throw XlsxValues.invalid("'$label' must be a style spec object or a style id, got ${XlsxValues.describe(value)}")
        }
    }

    /**
     * `writeRows` at [rowStart] with the header, style, date and formula options of a write; [XlsxLayout.putInto] adds the
     * layout options to the last chunk of a sheet (Q22 (b)).
     * zh-CN: [rowStart] 处的 `writeRows`, 带写入的表头, 样式, 日期与公式选项; 版式选项由 [XlsxLayout.putInto] 加到一个 sheet 的最后一块 (Q22 (b)).
     */
    fun writeRows(options: XlsxOptions, sheet: Any?, rowStart: Int, header: Boolean = true): XlsxRequest = XlsxRequest().also { request ->
        putSheet(request, sheet, options.label("sheet"))
        request.put(XlsxContract.KEY_ROW_START, rowStart)
        if (header && "header" in options.keys) putHeader(request, options["header"], options.label("header"))
        if ("style" in options.keys) putStyle(request, options["style"], options.label("style"))
        request.put(XlsxContract.KEY_DATE_FORMAT, options.string("dateFormat"))
        request.put(XlsxContract.KEY_FORMULAS, options.boolean("formulas"))
    }

    /** `save`: `format`, `password`, `evaluate`. zh-CN: `save`: `format`, `password`, `evaluate`. */
    fun save(options: XlsxOptions, format: String?): XlsxRequest = XlsxRequest().also { request ->
        request.put(XlsxContract.KEY_FORMAT, format)
        putSavePassword(request, options)
        request.put(XlsxContract.KEY_EVALUATE, options.boolean("evaluate"))
    }

    /**
     * The `password` of a save: a string encrypts the output (an empty one removes the encryption, like null); an explicit
     * `password: null` is sent as a present null key, so the plugin removes the encryption of a workbook opened with a
     * password (roadmap appendix D Q16 (a), D81); without the key the plugin keeps the password the workbook was opened with.
     * zh-CN: 保存的 `password`: 字符串加密输出 (空串与 null 一样去除加密); 显式的 `password: null` 以存在的 null 键发送, 插件据此去除以密码打开的工作簿的
     * 加密 (路线图附录 D Q16 (a), D81); 不带该键时插件沿用工作簿打开时的密码.
     */
    fun putSavePassword(request: XlsxRequest, options: XlsxOptions) {
        if ("password" in options.keys && options["password"] == null) {
            request.putNull(XlsxContract.KEY_PASSWORD)
        } else {
            request.put(XlsxContract.KEY_PASSWORD, options["password"]?.let { XlsxValues.string(it, options.label("password"), allowBlank = true) })
        }
    }

    /** `createWriter`: target format and the csv keys. zh-CN: `createWriter`: 目标格式与 csv 键. */
    fun writer(options: XlsxOptions, format: String): XlsxRequest = XlsxRequest().also { request ->
        request.put(XlsxContract.KEY_FORMAT, format)
        request.put(XlsxContract.KEY_ENCODING, options.string("encoding"))
        request.put(XlsxContract.KEY_DELIMITER, options.string("delimiter"))
        request.put(XlsxContract.KEY_BOM, options.boolean("bom"))
        request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
    }

    /**
     * Header of a streaming writer sheet: a string array names the header row; `false` writes no header row, so object rows
     * are written by the keys of the first object row (roadmap appendix D Q12 (b)); `true` or nothing keeps the header row.
     * zh-CN: 流式写入器 sheet 的表头: 字符串数组给出表头行; `false` 不写表头行, 对象行按首个对象行的键写入 (路线图附录 D Q12 (b)); `true` 或不给时保留表头行.
     */
    fun putWriterHeader(request: XlsxRequest, value: Any?, label: String) {
        when (value) {
            null, true -> Unit
            false -> request.put(XlsxContract.KEY_HEADER, false)
            is List<*> -> {
                val names = XlsxValues.strings(value, label)
                if (names.isEmpty()) throw XlsxValues.invalid("'$label' must name at least one column")
                if (names.size > XlsxContract.MAX_COLUMNS_XLSX) throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "'$label' names more than ${XlsxContract.MAX_COLUMNS_XLSX} columns")
                request.put(XlsxContract.KEY_HEADER_NAMES, names)
            }
            else -> throw XlsxValues.invalid("'$label' must be a boolean or an array of column names, got ${XlsxValues.describe(value)}")
        }
    }

    /** The writer `addSheet`. zh-CN: 写入器的 `addSheet`. */
    fun writerSheet(name: String, options: XlsxOptions): XlsxRequest = XlsxRequest().also { request ->
        request.put(XlsxContract.KEY_NAME, sheetName(name, options.label("name")))
        putWriterHeader(request, options["header"], options.label("header"))
        val columns = (request[XlsxContract.KEY_HEADER_NAMES] as Array<*>?)?.size ?: 0
        options["columnWidths"]?.let { request.put(XlsxContract.KEY_COLUMN_WIDTHS, columnWidths(it, options.label("columnWidths"), columns)) }
        options["freeze"]?.let { request.put(XlsxContract.KEY_FREEZE, freeze(it, options.label("freeze"))) }
        options["autoFilter"]?.let { request.put(XlsxContract.KEY_AUTO_FILTER, autoFilter(it, options.label("autoFilter"))) }
    }

    fun sheetName(value: Any?, label: String): String {
        val name = XlsxValues.string(value, label)
        if (name.length > XlsxContract.MAX_SHEET_NAME_CHARS) throw XlsxValues.invalid("'$label' is longer than ${XlsxContract.MAX_SHEET_NAME_CHARS} characters")
        return name
    }

    /** A `run` request of [op] with the display names of its inputs. zh-CN: [op] 的 `run` 请求, 带输入的显示名. */
    fun run(op: String, displayNames: List<String>): XlsxRequest = XlsxRequest().also { request ->
        request.put(XlsxContract.KEY_OP, op)
        if (displayNames.isNotEmpty()) request.put(XlsxContract.KEY_DISPLAY_NAMES, displayNames.toTypedArray())
    }

    /**
     * `convert` to [format]. `sourceEncoding` travels as well, so a csv / tsv source has a named encoding when the formats
     * differ too (csv to tsv, text to a workbook; roadmap Q92 (a)); the plugin detects it when absent.
     * zh-CN: 转换为 [format]. `sourceEncoding` 同样转发, 因此格式不同时 (csv 转 tsv, 文本转工作簿) 也能指定 csv / tsv 源的编码 (路线图 Q92 (a));
     * 未给出时由插件探测.
     */
    fun convert(options: XlsxOptions, displayName: String, format: String): XlsxRequest = run(org.autojs.plugin.xlsx.api.XlsxOps.CONVERT, listOf(displayName)).also { request ->
        request.put(XlsxContract.KEY_FORMAT, format)
        options["sourceFormat"]?.let { request.put(XlsxContract.KEY_SOURCE_FORMAT, format(it, options.label("sourceFormat"))) }
        putSheet(request, options["sheet"], options.label("sheet"))
        request.put(XlsxContract.KEY_SOURCE_ENCODING, options.string("sourceEncoding"))
        request.put(XlsxContract.KEY_ENCODING, options.string("encoding"))
        request.put(XlsxContract.KEY_DELIMITER, options.string("delimiter"))
        request.put(XlsxContract.KEY_BOM, options.boolean("bom"))
        request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
        request.put(XlsxContract.KEY_PARSE_NUMBERS, options.boolean("parseNumbers"))
        request.put(XlsxContract.KEY_FORMATTED, options.boolean("formatted"))
    }

    /** `csvRecode` between two text formats. zh-CN: 两种文本格式之间的 `csvRecode`. */
    fun csvRecode(options: XlsxOptions, displayName: String): XlsxRequest = run(org.autojs.plugin.xlsx.api.XlsxOps.CSV_RECODE, listOf(displayName)).also { request ->
        request.put(XlsxContract.KEY_SOURCE_ENCODING, options.string("sourceEncoding"))
        request.put(XlsxContract.KEY_ENCODING, options.string("encoding"))
        request.put(XlsxContract.KEY_DELIMITER, options.string("delimiter"))
        request.put(XlsxContract.KEY_BOM, options.boolean("bom"))
    }

    /** `merge` of [displayNames]. zh-CN: 合并 [displayNames]. */
    fun merge(options: XlsxOptions, displayNames: List<String>, format: String): XlsxRequest = run(org.autojs.plugin.xlsx.api.XlsxOps.MERGE, displayNames).also { request ->
        request.put(XlsxContract.KEY_FORMAT, format)
        options["mode"]?.let { mode ->
            val text = XlsxValues.string(mode, options.label("mode"))
            if (text !in XlsxContract.MERGE_MODES) throw XlsxValues.invalid("'${options.label("mode")}' must be one of ${XlsxContract.MERGE_MODES.joinToString()}, got '$text'")
            request.put(XlsxContract.KEY_MERGE_MODE, text)
        }
        request.put(XlsxContract.KEY_HEADER, options.boolean("header"))
        options["sheetNames"]?.let { names ->
            val list = XlsxValues.strings(names, options.label("sheetNames"))
            if (list.size != displayNames.size) throw XlsxValues.invalid("'${options.label("sheetNames")}' must name one sheet per input (${displayNames.size}), got ${list.size}")
            list.forEachIndexed { index, name -> sheetName(name, "${options.label("sheetNames")}[$index]") }
            request.put(XlsxContract.KEY_SHEET_NAMES, list)
        }
        options["passwords"]?.let { passwords ->
            val list = XlsxValues.list(passwords, options.label("passwords")).mapIndexed { index, item ->
                if (item == null) "" else XlsxValues.string(item, "${options.label("passwords")}[$index]", allowBlank = true)
            }
            if (list.size != displayNames.size) throw XlsxValues.invalid("'${options.label("passwords")}' must give one entry per input (${displayNames.size}), got ${list.size}")
            request.put(XlsxContract.KEY_PASSWORDS, list.toTypedArray())
        }
        putOutputPassword(request, options, format)
    }

    /**
     * The `outputPassword` of a merge (roadmap appendix D Q31 (c), D113): a non-empty string encrypts a workbook output and is
     * not available for a csv or tsv output; an explicit `null` is sent as a present null key and `''` as is, both a plain
     * output without a warning; without the key the plugin encrypts a workbook output with the password of the first input
     * opened with one (Q31 (a)).
     * zh-CN: 合并的 `outputPassword` (路线图附录 D Q31 (c), D113): 非空字符串加密工作簿输出, 不能用于 csv / tsv 输出; 显式的 `null` 以存在的 null 键发送,
     * `''` 原样发送, 两者都输出明文且不附警告; 不给该键时插件用第一个带密码打开的输入的密码加密工作簿输出 (Q31 (a)).
     */
    fun putOutputPassword(request: XlsxRequest, options: XlsxOptions, format: String) {
        if ("outputPassword" !in options.keys) return
        val value = options["outputPassword"]
        if (value == null) {
            request.putNull(XlsxContract.KEY_OUTPUT_PASSWORD)
            return
        }
        val password = XlsxValues.string(value, options.label("outputPassword"), allowBlank = true)
        if (password.isNotEmpty() && isText(format)) throw XlsxValues.invalid("'${options.label("outputPassword")}' is not available for a $format target")
        request.put(XlsxContract.KEY_OUTPUT_PASSWORD, password)
    }

    /** `dedupe`. zh-CN: 去重. */
    fun dedupe(options: XlsxOptions, displayName: String): XlsxRequest = run(org.autojs.plugin.xlsx.api.XlsxOps.DEDUPE, listOf(displayName)).also { request ->
        putSheet(request, options["sheet"], options.label("sheet"))
        options["columns"]?.let { columns ->
            val list = when (columns) {
                is List<*> -> columns
                else -> listOf(columns)
            }
            if (list.isEmpty()) throw XlsxValues.invalid("'${options.label("columns")}' must name at least one column")
            request.put(XlsxContract.KEY_COLUMNS, list.mapIndexed { index, column -> XlsxRanges.columnIndex(column, "${options.label("columns")}[$index]") }.toIntArray())
        }
        options["keep"]?.let { keep ->
            val text = XlsxValues.string(keep, options.label("keep"))
            if (text !in XlsxContract.KEEPS) throw XlsxValues.invalid("'${options.label("keep")}' must be one of ${XlsxContract.KEEPS.joinToString()}, got '$text'")
            request.put(XlsxContract.KEY_KEEP, text)
        }
        request.put(XlsxContract.KEY_HEADER, options.boolean("header"))
        request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
    }

    /** `encrypt` / `decrypt` / `recalc` with a password. zh-CN: 带密码的 `encrypt` / `decrypt` / `recalc`. */
    fun password(op: String, options: XlsxOptions, displayName: String, required: Boolean): XlsxRequest = run(op, listOf(displayName)).also { request ->
        val password = options.string("password")
        if (required && password == null) throw XlsxValues.invalid("'${options.label("password")}' is required")
        request.put(XlsxContract.KEY_PASSWORD, password)
    }

    /**
     * `planSplit`: `by` is `'sheet'`, `{ rows: n }` or `{ column: 'C' }`; `header: false` stops repeating row 1 atop each output
     * of a split by rows or by column (roadmap appendix D Q30 (b), D112).
     * zh-CN: `planSplit`: `by` 为 `'sheet'`, `{ rows: n }` 或 `{ column: 'C' }`; `header: false` 时按行或按列拆分不再在每个输出顶部重复第 1 行 (路线图附录 D Q30 (b), D112).
     */
    fun planSplit(options: XlsxOptions): XlsxRequest = XlsxRequest().also { request ->
        putSheet(request, options["sheet"], options.label("sheet"))
        when (val by = options["by"] ?: XlsxContract.SPLIT_BY_SHEET) {
            is CharSequence -> {
                if (by.toString() != XlsxContract.SPLIT_BY_SHEET) throw XlsxValues.invalid("'${options.label("by")}' must be 'sheet', { rows: n } or { column: 'C' }, got '$by'")
                request.put(XlsxContract.KEY_BY, XlsxContract.SPLIT_BY_SHEET)
            }
            is Map<*, *> -> {
                val map = XlsxValues.map(by, options.label("by"))
                when {
                    map.keys == setOf("rows") -> {
                        request.put(XlsxContract.KEY_BY, XlsxContract.SPLIT_BY_ROWS)
                        request.put(XlsxContract.KEY_COUNT, XlsxValues.integer(map["rows"], "${options.label("by")}.rows", 1, XlsxContract.MAX_ROWS_XLSX))
                    }
                    map.keys == setOf("column") -> {
                        request.put(XlsxContract.KEY_BY, XlsxContract.SPLIT_BY_COLUMN)
                        request.put(XlsxContract.KEY_COLUMN, XlsxRanges.column(map["column"], "${options.label("by")}.column"))
                    }
                    else -> throw XlsxValues.invalid("'${options.label("by")}' must be 'sheet', { rows: n } or { column: 'C' }")
                }
            }
            else -> throw XlsxValues.invalid("'${options.label("by")}' must be 'sheet', { rows: n } or { column: 'C' }, got ${XlsxValues.describe(by)}")
        }
        request.put(XlsxContract.KEY_NAME_PATTERN, options.string("namePattern"))
        request.put(XlsxContract.KEY_HEADER, options.boolean("header"))
    }

    /**
     * `openViewer`: `columns` as numbers or letters becomes `columns`, as objects `columnSpecs` (Q21 (a)); `selectable` is a
     * boolean or one of `'row'`, `'cell'` and `'none'`, sent as given (Q35 (a), D111).
     * zh-CN: `openViewer`: 以数字或字母给出的 `columns` 成为 `columns`, 以对象给出时成为 `columnSpecs` (Q21 (a)); `selectable` 为布尔值或 `'row'`, `'cell'`,
     * `'none'` 之一, 原样发送 (Q35 (a), D111).
     */
    fun viewer(options: XlsxOptions, displayName: String?, rows: Boolean): XlsxRequest = XlsxRequest().also { request ->
        request.put(XlsxContract.KEY_SOURCE_KIND, if (rows) XlsxContract.SOURCE_ROWS else XlsxContract.SOURCE_FILE)
        request.put(XlsxContract.KEY_DISPLAY_NAME, displayName)
        request.put(XlsxContract.KEY_TITLE, options.string("title"))
        putSheet(request, options["sheet"], options.label("sheet"))
        request.put(XlsxContract.KEY_HEADER, options.boolean("header"))
        request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
        options["format"]?.let { request.put(XlsxContract.KEY_SOURCE_FORMAT, format(it, options.label("format"))) }
        request.put(XlsxContract.KEY_ENCODING, options.string("encoding"))
        request.put(XlsxContract.KEY_DELIMITER, options.string("delimiter"))
        options["columns"]?.let { columns ->
            val list = XlsxValues.list(columns, options.label("columns"))
            if (list.isNotEmpty() && list.all { it is Map<*, *> }) {
                request.put(XlsxContract.KEY_COLUMN_SPECS, columnSpecs(list, options.label("columns")))
            } else {
                request.put(XlsxContract.KEY_COLUMNS, list.mapIndexed { index, column -> XlsxRanges.columnIndex(column, "${options.label("columns")}[$index]") }.toIntArray())
            }
        }
        options["selectable"]?.let { selectable ->
            val expected = "a boolean or one of ${XlsxContract.SELECTABLES.joinToString { "'$it'" }}"
            request.put(
                XlsxContract.KEY_SELECTABLE, when (selectable) {
                    is Boolean -> selectable
                    is CharSequence -> selectable.toString().also { text ->
                        if (text !in XlsxContract.SELECTABLES) throw XlsxValues.invalid("'${options.label("selectable")}' must be $expected, got '$text'")
                    }
                    else -> throw XlsxValues.invalid("'${options.label("selectable")}' must be $expected, got ${XlsxValues.describe(selectable)}")
                },
            )
        }
    }

    fun columnSpecs(list: List<Any?>, label: String): String {
        val specs = list.mapIndexed { index, item ->
            val map = XlsxValues.map(item, "$label[$index]")
            val unknown = map.keys - setOf("key", "title", "width", "align")
            if (unknown.isNotEmpty()) throw XlsxValues.invalid("'$label[$index]' does not know ${unknown.joinToString { "'$it'" }}; known: align, key, title, width")
            LinkedHashMap<String, Any?>().also { spec ->
                spec["key"] = when (val key = map["key"]) {
                    is Number -> XlsxRanges.columnLetters(XlsxRanges.columnIndex(key, "$label[$index].key"))
                    else -> XlsxValues.string(key, "$label[$index].key")
                }
                map["title"]?.let { spec["title"] = XlsxValues.string(it, "$label[$index].title", allowBlank = true) }
                map["width"]?.let { spec["width"] = XlsxValues.number(it, "$label[$index].width") }
                map["align"]?.let {
                    val align = XlsxValues.string(it, "$label[$index].align")
                    if (align !in ALIGNS) throw XlsxValues.invalid("'$label[$index].align' must be one of ${ALIGNS.joinToString()}, got '$align'")
                    spec["align"] = align
                }
            }
        }
        return XlsxValues.json(specs, label)
    }

    private val ALIGNS = listOf("left", "center", "right")
}
