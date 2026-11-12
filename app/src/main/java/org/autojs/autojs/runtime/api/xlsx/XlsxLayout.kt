package org.autojs.autojs.runtime.api.xlsx

import org.autojs.plugin.xlsx.api.XlsxContract

/**
 * The layout options of `xlsx.write` / `writeAll` (`styles`, `columnWidths`, `rowHeights`, `merges`, `freeze`, `autoFilter`,
 * roadmap appendix B.1), checked before any plugin call and sent as the contract JSON of `XlsxContract.WRITE_LAYOUT_KEYS` on
 * the last `writeRows` chunk of each sheet, with `from` (the first row of the write) and `hasHeader` (roadmap appendix D
 * Q22 (b)). The plugin applies them after that chunk: `styles.body` to the rows below a header row, each `styles.columns`
 * entry to its column over the written rows (the header row included), `styles.header` to the header row, each overlaid on
 * the existing cell style; then widths, heights, merges, freeze and the filter.
 * zh-CN: `xlsx.write` / `writeAll` 的版式选项 (`styles`, `columnWidths`, `rowHeights`, `merges`, `freeze`, `autoFilter`, 路线图附录 B.1), 在调用插件
 * 之前校验, 以 `XlsxContract.WRITE_LAYOUT_KEYS` 的契约 JSON 随每个 sheet 的最后一块 `writeRows` 发送, 同时带 `from` (该次写入的首行) 与 `hasHeader`
 * (路线图附录 D Q22 (b)). 插件写完该块后应用: `styles.body` 用于表头行以下的行, `styles.columns` 的每项用于其列中写入的行 (含表头行), `styles.header`
 * 用于表头行, 都叠加到单元格现有样式之上; 然后是列宽, 行高, 合并, 冻结与筛选.
 */
internal class XlsxLayout private constructor(
    private val header: Map<String, Any?>?,
    private val body: Map<String, Any?>?,
    private val columns: Map<String, Map<String, Any?>>,
    private val widths: Map<String, Any>,
    private val heights: Map<Int, Double>,
    private val merges: List<String>,
    private val freeze: Pair<Int, Int>?,
    private val autoFilter: String?,
) {

    val isEmpty: Boolean
        get() = header == null && body == null && columns.isEmpty() && widths.isEmpty() && heights.isEmpty() &&
            merges.isEmpty() && freeze == null && autoFilter == null

    /**
     * Puts the layout keys into [request], the last `writeRows` of a sheet whose write starts at [firstRow]; [headerRow] says
     * whether [firstRow] is a header row. An empty layout puts nothing.
     * zh-CN: 把版式键放进 [request], 即从 [firstRow] 开始写入的 sheet 的最后一块 `writeRows`; [headerRow] 表示 [firstRow] 是否为表头行. 空版式不放任何键.
     */
    fun putInto(request: XlsxRequest, firstRow: Int, headerRow: Boolean): XlsxRequest {
        if (isEmpty) return request
        if (header != null || body != null || columns.isNotEmpty()) {
            val styles = LinkedHashMap<String, Any?>()
            header?.let { styles["header"] = it }
            body?.let { styles["body"] = it }
            if (columns.isNotEmpty()) styles["columns"] = columns
            request.put(XlsxContract.KEY_STYLES, XlsxValues.json(styles, "styles"))
        }
        if (widths.isNotEmpty()) request.put(XlsxContract.KEY_COLUMN_WIDTHS, XlsxValues.json(widths, "columnWidths"))
        if (heights.isNotEmpty()) request.put(XlsxContract.KEY_ROW_HEIGHTS, XlsxValues.json(heights.mapKeys { it.key.toString() }, "rowHeights"))
        if (merges.isNotEmpty()) request.put(XlsxContract.KEY_MERGES, XlsxValues.json(merges, "merges"))
        freeze?.let { (rows, cols) -> request.put(XlsxContract.KEY_FREEZE, XlsxValues.json(linkedMapOf("rows" to rows, "cols" to cols), "freeze")) }
        autoFilter?.let { request.put(XlsxContract.KEY_AUTO_FILTER, it) }
        request.put(XlsxContract.KEY_FROM, firstRow)
        request.put(XlsxContract.KEY_HAS_HEADER, headerRow)
        return request
    }

    companion object {

        const val AUTO = "auto"
        private const val MAX_COLUMN_WIDTH = 255.0
        private const val MAX_ROW_HEIGHT = 409.0

        val KEYS = setOf("styles", "columnWidths", "rowHeights", "merges", "freeze", "autoFilter")

        /** The layout options of [options], checked before any plugin call. zh-CN: [options] 中的版式选项, 在调用插件之前校验. */
        fun of(options: XlsxOptions): XlsxLayout {
            var header: Map<String, Any?>? = null
            var body: Map<String, Any?>? = null
            val columns = LinkedHashMap<String, Map<String, Any?>>()
            options["styles"]?.let { value ->
                val label = options.label("styles")
                val map = XlsxValues.map(value, label)
                val unknown = map.keys - setOf("header", "body", "columns")
                if (unknown.isNotEmpty()) throw XlsxValues.invalid("'$label' does not know ${unknown.joinToString { "'$it'" }}; known: body, columns, header")
                header = map["header"]?.let { spec(it, "$label.header") }
                body = map["body"]?.let { spec(it, "$label.body") }
                map["columns"]?.let { specs ->
                    XlsxValues.map(specs, "$label.columns").forEach { (key, spec) -> columns[columnKey(key, "$label.columns")] = spec(spec, "$label.columns.$key") }
                }
            }
            val widths = LinkedHashMap<String, Any>()
            options["columnWidths"]?.let { value ->
                if (value is CharSequence && value.toString() == AUTO) widths[XlsxContract.WRITTEN_COLUMNS] = AUTO else widths.putAll(widths(value, options.label("columnWidths"), 0))
            }
            val heights = options["rowHeights"]?.let { heights(it, options.label("rowHeights")) } ?: emptyMap()
            val merges = options["merges"]?.let { merges(it, options.label("merges")) } ?: emptyList()
            val freeze = options["freeze"]?.let { freeze(it, options.label("freeze")) }
            val autoFilter = options["autoFilter"]?.let { autoFilter(it, options.label("autoFilter")) }
            return XlsxLayout(header, body, columns, widths, heights, merges, freeze, autoFilter)
        }

        /** A style spec (B.7); the plugin validates its properties. zh-CN: 样式规格 (B.7); 其属性由插件校验. */
        fun spec(value: Any?, label: String): Map<String, Any?> = XlsxValues.map(value, label).also { XlsxValues.json(it, label) }

        /**
         * `columnWidths`: `'auto'` for the first [columnCount] columns, an array by column, or an object keyed by column;
         * each width is a number of characters (at most 255) or `'auto'`.
         * zh-CN: `columnWidths`: `'auto'` 表示前 [columnCount] 列, 按列的数组, 或以列为键的对象; 每个宽度为字符数 (至多 255) 或 `'auto'`.
         */
        fun widths(value: Any?, label: String, columnCount: Int): LinkedHashMap<String, Any> {
            val widths = LinkedHashMap<String, Any>()
            when (value) {
                is CharSequence -> {
                    if (value.toString() != AUTO) throw XlsxValues.invalid("'$label' must be 'auto', an array or an object, got '$value'")
                    for (column in 1..columnCount) widths[XlsxRanges.columnLetters(column)] = AUTO
                }
                is List<*> -> value.forEachIndexed { index, width -> if (width != null) widths[XlsxRanges.columnLetters(index + 1)] = width(width, "$label[$index]") }
                is Map<*, *> -> XlsxValues.map(value, label).forEach { (key, width) -> widths[columnKey(key, label)] = width(width, "$label.$key") }
                else -> throw XlsxValues.invalid("'$label' must be 'auto', an array or an object, got ${XlsxValues.describe(value)}")
            }
            return widths
        }

        private fun width(value: Any?, label: String): Any = when {
            value is CharSequence && value.toString() == AUTO -> AUTO
            else -> XlsxValues.number(value, label).also { if (it > MAX_COLUMN_WIDTH) throw XlsxValues.invalid("'$label' must be at most $MAX_COLUMN_WIDTH characters") }
        }

        /** `rowHeights`: `{ 1: 24 }`, heights in points. zh-CN: `rowHeights`: `{ 1: 24 }`, 高度以磅为单位. */
        fun heights(value: Any?, label: String): Map<Int, Double> = LinkedHashMap<Int, Double>().also { out ->
            XlsxValues.map(value, label).forEach { (key, height) ->
                val row = key.trim().toIntOrNull() ?: throw XlsxValues.invalid("'$label' keys must be 1-based row numbers, got '$key'")
                out[XlsxRanges.row(row, "$label.$key")] = XlsxValues.number(height, "$label.$key").also {
                    if (it > MAX_ROW_HEIGHT) throw XlsxValues.invalid("'$label.$key' must be at most $MAX_ROW_HEIGHT points")
                }
            }
        }

        /** `merges`: one range or an array of ranges. zh-CN: `merges`: 一个范围或范围数组. */
        fun merges(value: Any?, label: String): List<String> = when (value) {
            is CharSequence -> listOf(XlsxRanges.range(value, label))
            else -> XlsxValues.list(value, label).mapIndexed { index, range -> XlsxRanges.range(range, "$label[$index]") }
        }

        /** `freeze`: `{ rows, cols }`, or a number of rows. zh-CN: `freeze`: `{ rows, cols }` 或冻结的行数. */
        fun freeze(value: Any?, label: String): Pair<Int, Int> = when (value) {
            is Number -> XlsxValues.integer(value, label, 0, XlsxContract.MAX_ROWS_XLSX) to 0
            else -> {
                val map = XlsxValues.map(value, label)
                val unknown = map.keys - setOf("rows", "cols")
                if (unknown.isNotEmpty()) throw XlsxValues.invalid("'$label' does not know ${unknown.joinToString { "'$it'" }}; known: cols, rows")
                (map["rows"]?.let { XlsxValues.integer(it, "$label.rows", 0, XlsxContract.MAX_ROWS_XLSX) } ?: 0) to
                    (map["cols"]?.let { XlsxValues.integer(it, "$label.cols", 0, XlsxContract.MAX_COLUMNS_XLSX) } ?: 0)
            }
        }

        /** `autoFilter`: an A1 range, or `true` (`'*'`) for the rows just written. zh-CN: `autoFilter`: A1 区域, 或 `true` (`'*'`) 表示刚写入的行. */
        fun autoFilter(value: Any?, label: String): String = when (value) {
            true -> XlsxContract.AUTO_FILTER_USED_RANGE
            is CharSequence -> if (value.toString() == XlsxContract.AUTO_FILTER_USED_RANGE) XlsxContract.AUTO_FILTER_USED_RANGE else XlsxRanges.range(value, label)
            else -> throw XlsxValues.invalid("'$label' must be an A1 range or true, got ${XlsxValues.describe(value)}")
        }

        /** A column key of a layout object: letters or a 1-based number, answered as letters. zh-CN: 版式对象的列键: 字母或 1 基列号, 以字母返回. */
        fun columnKey(key: String, label: String): String = key.trim().toIntOrNull()?.let { XlsxRanges.column(it, label) } ?: XlsxRanges.column(key, label)
    }
}
