package org.autojs.autojs.runtime.api.xlsx

import android.os.Bundle
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxIncomingChunk
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginHost
import org.autojs.autojs.core.plugin.xlsx.XlsxProgressRelay
import org.autojs.autojs.core.plugin.xlsx.XlsxViewerClient
import org.autojs.autojs.core.plugin.xlsx.XlsxViewerSelection
import org.autojs.autojs.core.plugin.xlsx.XlsxViewerSink
import org.autojs.autojs.core.plugin.xlsx.XlsxWorkbookClient
import org.autojs.autojs.core.plugin.xlsx.XlsxWriterClient
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.File

/**
 * One object of the `xlsx` object layer (roadmap appendix B.2 - B.5) as a method table shared by the Rhino objects and the
 * Node / Bun bridge: [call] checks the plain arguments of one method and returns its [XlsxWork]; results are plain values or
 * other handles. Callback methods (`eachRow`) and events (viewer sessions) are offered by the engine layers on top.
 * zh-CN: `xlsx` 对象层 (路线图附录 B.2 - B.5) 的一个对象, 以方法表的形式由 Rhino 对象与 Node / Bun 桥接共用: [call] 检查某个方法的普通参数并返回其
 * [XlsxWork]; 结果为普通值或其他句柄. 回调方法 (`eachRow`) 与事件 (查看器会话) 由上层引擎提供.
 */
internal abstract class XlsxHandle(val ops: XlsxOperations) {

    /** The script methods with their accepted argument counts. zh-CN: 脚本方法及其接受的参数个数. */
    abstract val methods: Map<String, IntRange>

    /** The noun of error messages (`Workbook`, `Sheet` ...). zh-CN: 错误信息中的名词. */
    abstract val noun: String

    /**
     * The script-side object of this handle (a Rhino object, a bridge id), so that the same handle always reaches a script
     * as the same object. zh-CN: 本句柄在脚本侧的对象 (Rhino 对象, 桥接 id), 使同一句柄总以同一对象到达脚本.
     */
    @Volatile
    var attachment: Any? = null

    fun call(method: String, args: List<Any?>, progress: XlsxProgressListener? = null): XlsxWork {
        val arity = methods[method] ?: throw XlsxValues.invalid("$noun has no method '$method'")
        if (args.size < arity.first) throw XlsxValues.invalid("$noun.$method needs at least ${arity.first} argument(s), got ${args.size}")
        if (args.size > arity.last) throw XlsxValues.invalid("$noun.$method takes at most ${arity.last} argument(s), got ${args.size}")
        return dispatch(method, args, progress)
    }

    protected abstract fun dispatch(method: String, args: List<Any?>, progress: XlsxProgressListener?): XlsxWork

    protected fun none(block: suspend () -> Unit): XlsxWork = ops.work { block(); null }

    /**
     * Releases the plugin side without a script call (a bridge operation cancelled after it made the handle); blocking,
     * idempotent, never throws. A sheet owns nothing of its own.
     * zh-CN: 不经脚本调用释放插件侧 (桥接操作在建立句柄之后被取消); 阻塞, 可重复调用, 从不抛出. 工作表没有自己拥有的对象.
     */
    open fun release() = Unit
}

/**
 * `Workbook` (B.2): a workbook open in the plugin until [close] or the end of the script. [format] and [mode] are those of the
 * opening; sheets are addressed by name at call time, so renames and removals reach the `Sheet` objects already handed out.
 * zh-CN: `Workbook` (B.2): 在插件中保持打开直到 [close] 或脚本结束的工作簿. [format] 与 [mode] 取自打开时; 工作表在调用时按名称寻址, 因此改名与删除
 * 会反映到已交出的 `Sheet` 对象.
 */
internal class XlsxWorkbookHandle(
    ops: XlsxOperations,
    val client: XlsxWorkbookClient,
    val source: String?,
    val format: String?,
    val mode: String?,
) : XlsxHandle(ops) {

    private val sheets = ArrayList<XlsxSheetHandle>()

    override val methods get() = METHODS

    override val noun = "Workbook"

    val isClosed: Boolean get() = client.isClosed

    override fun release() {
        runCatching { client.close() }
    }

    override fun dispatch(method: String, args: List<Any?>, progress: XlsxProgressListener?): XlsxWork = when (method) {
        "info" -> ops.work { ops.info(client) }
        "sheetNames" -> ops.work { XlsxRuns.sheetNames(ops.info(client)) }
        "sheet" -> {
            val selector = selector(args.getOrNull(0), "sheet nameOrIndex")
            ops.work { sheetOf(resolve(selector)) }
        }
        "addSheet" -> {
            val name = XlsxRequests.sheetName(args.getOrNull(0), "addSheet name")
            val index = XlsxOptions.of(args.getOrNull(1), "addSheet", XlsxRequests.ADD_SHEET_KEYS).integer("index", 1)
            ops.work { sheetOf(nameOf(ops.sheetOp(client, XlsxContract.SHEET_OP_ADD, null) { put(XlsxContract.KEY_NAME, name).put(XlsxContract.KEY_INDEX, index) }, name)) }
        }
        "removeSheet" -> {
            val selector = selector(args.getOrNull(0), "removeSheet nameOrIndex")
            none {
                val name = resolve(selector)
                ops.sheetOp(client, XlsxContract.SHEET_OP_REMOVE, name)
                synchronized(sheets) { sheets.filter { it.name == name }.forEach { it.removed = true; sheets.remove(it) } }
            }
        }
        "renameSheet" -> {
            val selector = selector(args.getOrNull(0), "renameSheet nameOrIndex")
            val name = XlsxRequests.sheetName(args.getOrNull(1), "renameSheet name")
            none {
                val old = resolve(selector)
                ops.sheetOp(client, XlsxContract.SHEET_OP_RENAME, old) { put(XlsxContract.KEY_NAME, name) }
                synchronized(sheets) { sheets.filter { it.name == old }.forEach { it.name = name } }
            }
        }
        "copySheet" -> {
            val selector = selector(args.getOrNull(0), "copySheet nameOrIndex")
            val name = XlsxRequests.sheetName(args.getOrNull(1), "copySheet name")
            ops.work { sheetOf(nameOf(ops.sheetOp(client, XlsxContract.SHEET_OP_COPY, resolve(selector)) { put(XlsxContract.KEY_NAME, name) }, name)) }
        }
        "moveSheet" -> {
            val selector = selector(args.getOrNull(0), "moveSheet nameOrIndex")
            val index = XlsxValues.integer(args.getOrNull(1), "moveSheet index", 1)
            none { ops.sheetOp(client, XlsxContract.SHEET_OP_MOVE, resolve(selector)) { put(XlsxContract.KEY_INDEX, index) } }
        }
        "setSheetHidden" -> {
            val selector = selector(args.getOrNull(0), "setSheetHidden nameOrIndex")
            val hidden = XlsxValues.boolean(args.getOrNull(1), "setSheetHidden hidden")
            none { ops.sheetOp(client, XlsxContract.SHEET_OP_SET_HIDDEN, resolve(selector)) { put(XlsxContract.KEY_HIDDEN, hidden) } }
        }
        "createStyle" -> {
            val request = XlsxRequest().put(XlsxContract.KEY_STYLE, XlsxValues.json(XlsxLayout.spec(args.getOrNull(0), "createStyle spec"), "createStyle spec"))
            ops.work { styleId(request) }
        }
        "recalc" -> ops.work {
            val bundle = Bundle()
            XlsxRuns.document(XlsxRuns.io { client.recalc(bundle) }, XlsxContract.KEY_RESULT)
        }
        "save" -> save(args, progress)
        "close" -> ops.work {
            XlsxRuns.quietly { client.close() }
            null
        }
        else -> throw XlsxValues.invalid("$noun has no method '$method'")
    }

    /** `save(output?, options?)`: an object as the only argument is the options; no output saves back to the source. zh-CN: 唯一参数为对象时视为选项; 无输出时保存回源文件. */
    private fun save(args: List<Any?>, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = if (args.size == 1 && args[0] is Map<*, *>) null to args[0] else args.getOrNull(0) to args.getOrNull(1)
        val options = XlsxOptions.of(optionsValue, "save", XlsxRequests.SAVE_KEYS)
        val target = outputValue?.let { File(ops.service.path(it, "save output")) }
            ?: source?.let(::File)
            ?: throw XlsxValues.invalid("save needs an output path for a workbook made by xlsx.create")
        val format = options["format"]?.let { XlsxOutputPaths.format(it, options.label("format")) }
            ?: XlsxOutputPaths.formatOf(target.path)
            ?: format
            ?: XlsxContract.FORMAT_XLSX
        val request = XlsxRequests.save(options, format)
        return ops.work {
            val output = ops.service.stage(target, "save output")
            try {
                XlsxRuns.result(ops.save(client, output, request, progress), output.commit())
            } catch (t: Throwable) {
                output.discard()
                throw t
            }
        }
    }

    suspend fun styleId(request: XlsxRequest): Int {
        val bundle = request.toBundle()
        return XlsxRuns.io { client.setStyles(bundle) }.getInt(XlsxContract.KEY_STYLE_ID)
    }

    /** The name of the sheet [selector] (a name or a 1-based index) addresses now. zh-CN: [selector] (名称或 1 基序号) 当前指向的工作表名称. */
    suspend fun resolve(selector: Any): String {
        val request = XlsxRequest().also { XlsxRequests.putSheet(it, selector, "sheet") }
        return nameOf(ops.sheetInfo(client, request), selector.toString())
    }

    private fun nameOf(answer: Bundle, fallback: String): String = nameOf(XlsxValues.parse(answer.getString(XlsxContract.KEY_SHEET_INFO)), fallback)

    private fun nameOf(info: Any?, fallback: String): String = (info as? Map<*, *>)?.get("name")?.toString() ?: fallback

    fun sheetOf(name: String): XlsxSheetHandle = synchronized(sheets) {
        sheets.firstOrNull { it.name == name } ?: XlsxSheetHandle(this, name).also { sheets += it }
    }

    companion object {

        val METHODS: Map<String, IntRange> = linkedMapOf(
            "info" to 0..0, "sheetNames" to 0..0, "sheet" to 1..1, "addSheet" to 1..2, "removeSheet" to 1..1, "renameSheet" to 2..2,
            "copySheet" to 2..2, "moveSheet" to 2..2, "setSheetHidden" to 2..2, "createStyle" to 1..1, "recalc" to 0..0, "save" to 0..2,
            "close" to 0..0,
        )

        /** Methods whose Async form reports progress. zh-CN: Async 形态会报告进度的方法. */
        val PROGRESS_METHODS = setOf("save")

        fun selector(value: Any?, label: String): Any = when (value) {
            is Number -> XlsxValues.integer(value, label, 1)
            is CharSequence -> XlsxRequests.sheetName(value, label)
            else -> throw XlsxValues.invalid("'$label' must be a sheet name or a 1-based index, got ${XlsxValues.describe(value)}")
        }
    }
}

/**
 * `Sheet` (B.3) of a [workbook], addressed by its current [name]; the live properties (`name`, `index`, `rows`, `cols`,
 * `dimension`) come from `getSheetInfo` ([info]).
 * zh-CN: [workbook] 中的 `Sheet` (B.3), 按当前 [name] 寻址; 实时属性 (`name`, `index`, `rows`, `cols`, `dimension`) 来自 `getSheetInfo` ([info]).
 */
internal class XlsxSheetHandle(val workbook: XlsxWorkbookHandle, @Volatile var name: String) : XlsxHandle(workbook.ops) {

    @Volatile
    var removed = false

    private val client: XlsxWorkbookClient get() = workbook.client

    override val methods get() = METHODS

    override val noun = "Sheet"

    /** The request addressing this sheet, checked at call time. zh-CN: 指向本工作表的请求, 在调用时检查. */
    fun selector(): XlsxRequest {
        if (removed) throw XlsxErrorMapper.failure(XlsxErrorCodes.SHEET_NOT_FOUND, "the sheet '$name' was removed")
        return XlsxRequest().put(XlsxContract.KEY_SHEET, name)
    }

    /** `getSheetInfo` of this sheet (the live properties). zh-CN: 本工作表的 `getSheetInfo` (实时属性). */
    suspend fun info(): Map<*, *> = ops.sheetInfo(client, selector()) as? Map<*, *> ?: emptyMap<String, Any?>()

    override fun dispatch(method: String, args: List<Any?>, progress: XlsxProgressListener?): XlsxWork = when (method) {
        "info" -> ops.work { info() }
        "read" -> {
            val options = XlsxOptions.of(args.getOrNull(0), "read", XlsxRequests.SHEET_READ_KEYS)
            XlsxRequests.rows(options, null)
            ops.work {
                selector()
                XlsxRuns.readAll(client, XlsxRequests.rows(options, name))
            }
        }
        "cell" -> cell(args)
        "set" -> set(args)
        "setRows" -> {
            val start = XlsxRanges.row(args.getOrNull(0), "setRows startRow")
            val chunks = XlsxRuns.chunks(args.getOrNull(1))
            val options = XlsxOptions.of(args.getOrNull(2), "setRows", XlsxRequests.SET_ROWS_KEYS)
            XlsxRequests.writeRows(options, null, start, header = false)
            ops.work { selector(); ops.writeChunks(client, name, chunks, options, firstRow = start, writeHeader = false, columnNames = null) }
        }
        "append" -> {
            val chunks = XlsxRuns.chunks(args.getOrNull(0))
            val options = XlsxOptions.of(null, "append", emptySet())
            ops.work { ops.appendRows(client, name, XlsxRuns.count(info(), "rows"), chunks, options) }
        }
        "insertRows", "deleteRows" -> rowColumn(method, XlsxRanges.row(args.getOrNull(0), "$method at"), count(args, method))
        "insertColumns", "deleteColumns" -> rowColumn(method, XlsxRanges.columnIndex(args.getOrNull(0), "$method at"), count(args, method))
        "clear" -> {
            val range = args.getOrNull(0)?.let { XlsxRanges.range(it, "clear range") }
            ops.work {
                rowColumnOps(XlsxRequest().put(XlsxContract.KEY_ROW_COLUMN_OP, XlsxContract.ROW_COLUMN_OP_CLEAR).put(XlsxContract.KEY_RANGE, range))
                null
            }
        }
        "sort" -> {
            val column = XlsxRanges.column(args.getOrNull(0), "sort col")
            val options = XlsxOptions.of(args.getOrNull(1), "sort", XlsxRequests.SORT_KEYS)
            val request = XlsxRequest().put(XlsxContract.KEY_ROW_COLUMN_OP, XlsxContract.ROW_COLUMN_OP_SORT)
                .put(XlsxContract.KEY_COLUMN, column)
                .put(XlsxContract.KEY_DESC, options.boolean("desc"))
                .put(XlsxContract.KEY_HAS_HEADER, options.boolean("hasHeader"))
                .put(XlsxContract.KEY_RANGE, options["range"]?.let { XlsxRanges.range(it, options.label("range")) })
            ops.work {
                rowColumnOps(request)
                null
            }
        }
        "setStyle" -> {
            val range = XlsxRanges.range(args.getOrNull(0), "setStyle range")
            val request = XlsxRequest().put(XlsxContract.KEY_RANGE, range)
            XlsxRequests.putStyle(request, args.getOrNull(1) ?: throw XlsxValues.invalid("'setStyle style' must be a style spec object or a style id, got null"), "setStyle style")
            ops.work { workbook.styleId(merged(request)) }
        }
        "setColumnWidth" -> {
            val column = XlsxRanges.column(args.getOrNull(0), "setColumnWidth col")
            val request = XlsxRequest().put(XlsxContract.KEY_COLUMN, column)
            when (val width = args.getOrNull(1)) {
                is CharSequence -> {
                    if (width.toString() != XlsxLayout.AUTO) throw XlsxValues.invalid("'setColumnWidth width' must be a number or 'auto', got '$width'")
                    request.put(XlsxContract.KEY_AUTO_WIDTH, true)
                }
                else -> request.put(XlsxContract.KEY_WIDTH, XlsxValues.number(width, "setColumnWidth width"))
            }
            prop(XlsxContract.PROP_COLUMN_WIDTH, request)
        }
        "setRowHeight" -> prop(
            XlsxContract.PROP_ROW_HEIGHT,
            XlsxRequest().put(XlsxContract.KEY_ROW, XlsxRanges.row(args.getOrNull(0), "setRowHeight row"))
                .put(XlsxContract.KEY_HEIGHT, XlsxValues.number(args.getOrNull(1), "setRowHeight height")),
        )
        "merge" -> prop(XlsxContract.PROP_MERGE, XlsxRequest().put(XlsxContract.KEY_RANGE, XlsxRanges.range(args.getOrNull(0), "merge range")))
        "unmerge" -> prop(XlsxContract.PROP_UNMERGE, XlsxRequest().put(XlsxContract.KEY_RANGE, XlsxRanges.range(args.getOrNull(0), "unmerge range")))
        "merges" -> ops.work { info()["merges"] ?: emptyList<String>() }
        "freeze" -> prop(
            XlsxContract.PROP_FREEZE,
            XlsxRequest().put(XlsxContract.KEY_ROWS, XlsxValues.integer(args.getOrNull(0), "freeze rows", 0, XlsxContract.MAX_ROWS_XLSX))
                .put(XlsxContract.KEY_COLS, args.getOrNull(1)?.let { XlsxValues.integer(it, "freeze cols", 0, XlsxContract.MAX_COLUMNS_XLSX) } ?: 0),
        )
        "autoFilter" -> prop(XlsxContract.PROP_AUTO_FILTER, XlsxRequest().put(XlsxContract.KEY_RANGE, XlsxLayout.autoFilter(args.getOrNull(0), "autoFilter range")))
        "setHyperlink" -> {
            val options = XlsxOptions.of(args.getOrNull(2), "setHyperlink", XlsxRequests.HYPERLINK_KEYS)
            prop(
                XlsxContract.PROP_HYPERLINK,
                XlsxRequest().put(XlsxContract.KEY_REF, XlsxRanges.ref(args.getOrNull(0), "setHyperlink ref"))
                    .put(XlsxContract.KEY_URL, XlsxValues.string(args.getOrNull(1), "setHyperlink url"))
                    .put(XlsxContract.KEY_LABEL, options["label"]?.let { XlsxValues.string(it, options.label("label"), allowBlank = true) }),
            )
        }
        "setComment" -> {
            val options = XlsxOptions.of(args.getOrNull(2), "setComment", XlsxRequests.COMMENT_KEYS)
            prop(
                XlsxContract.PROP_COMMENT,
                XlsxRequest().put(XlsxContract.KEY_REF, XlsxRanges.ref(args.getOrNull(0), "setComment ref"))
                    .put(XlsxContract.KEY_TEXT, XlsxValues.string(args.getOrNull(1), "setComment text", allowBlank = true))
                    .put(XlsxContract.KEY_AUTHOR, options.string("author")),
            )
        }
        "addImage" -> addImage(args)
        "addConditionalFormat" -> addRule(XlsxContract.RULE_CONDITIONAL_FORMAT, method, args)
        "addValidation" -> addRule(XlsxContract.RULE_VALIDATION, method, args)
        "conditionalFormats" -> rules(XlsxContract.RULE_CONDITIONAL_FORMAT)
        "validations" -> rules(XlsxContract.RULE_VALIDATION)
        "clearRules" -> {
            val request = XlsxRequest().put(XlsxContract.KEY_RANGE, XlsxRanges.range(args.getOrNull(0), "clearRules range"))
            ops.work {
                val bundle = merged(request).toBundle()
                XlsxRuns.io { client.clearRules(bundle) }.getInt(XlsxContract.KEY_COUNT)
            }
        }
        "find" -> find(args)
        "renderImage" -> ops.v2.renderSheet({ client }, ::selector, args.getOrNull(0), args.getOrNull(1), progress)
        "addChart" -> ops.v2.addChart({ client }, ::selector, args.getOrNull(0))
        "charts" -> ops.v2.charts({ client }, ::selector)
        "removeChart" -> ops.v2.removeChart({ client }, ::selector, args.getOrNull(0))
        "updateChart" -> ops.v2.updateChart({ client }, ::selector, args.getOrNull(0), args.getOrNull(1))
        else -> throw XlsxValues.invalid("$noun has no method '$method'")
    }

    /** `eachRow` with an engine-specific [deliver] (B.3): returns the rows handed to the script. zh-CN: 带引擎相关 [deliver] 的 `eachRow`: 返回交给脚本的行数. */
    fun eachRow(options: Any?, deliver: suspend (XlsxIncomingChunk) -> Boolean): XlsxWork {
        val opts = XlsxOptions.of(options, "eachRow", XlsxRequests.EACH_ROW_KEYS)
        XlsxRequests.rows(opts, null, batch = true)
        return ops.work {
            selector()
            XlsxRuns.stream(client, ops.carrier, XlsxRequests.rows(opts, name, batch = true), deliver)
        }
    }

    /** [request] plus the sheet selector. zh-CN: [request] 加上工作表选择器. */
    private fun merged(request: XlsxRequest): XlsxRequest = selector().also { it.values.putAll(request.values) }

    private fun count(args: List<Any?>, method: String): Int =
        args.getOrNull(1)?.let { XlsxValues.integer(it, "$method count", 1, XlsxContract.MAX_ROWS_XLSX) } ?: 1

    private fun rowColumn(op: String, at: Int, count: Int): XlsxWork {
        val request = XlsxRequest().put(XlsxContract.KEY_ROW_COLUMN_OP, op).put(XlsxContract.KEY_AT, at).put(XlsxContract.KEY_COUNT, count)
        return none { rowColumnOps(request) }
    }

    private suspend fun rowColumnOps(request: XlsxRequest): Bundle {
        val bundle = merged(request).toBundle()
        return XlsxRuns.io { client.rowColumnOps(bundle) }
    }

    private fun prop(prop: String, request: XlsxRequest): XlsxWork = none {
        val bundle = merged(request.put(XlsxContract.KEY_PROP, prop)).toBundle()
        XlsxRuns.io { client.setSheetProps(bundle) }
    }

    /** `cell(ref, options?)` or `cell(row, col, options?)`. zh-CN: `cell(ref, options?)` 或 `cell(row, col, options?)`. */
    private fun cell(args: List<Any?>): XlsxWork {
        val first = args.getOrNull(0)
        val (ref, optionsValue) = if (first is Number) {
            XlsxRanges.cellRef(XlsxRanges.row(first, "cell row"), XlsxRanges.columnIndex(args.getOrNull(1), "cell col")) to args.getOrNull(2)
        } else {
            if (args.size > 2) throw XlsxValues.invalid("Sheet.cell takes (ref, options?) or (row, col, options?)")
            XlsxRanges.ref(first, "cell ref") to args.getOrNull(1)
        }
        val options = XlsxOptions.of(optionsValue, "cell", XlsxRequests.CELL_KEYS)
        val request = XlsxRequest().put(XlsxContract.KEY_REF, ref)
            .put(XlsxContract.KEY_CELLS, options.boolean("cells"))
            .put(XlsxContract.KEY_FORMATTED, options.boolean("formatted"))
        return ops.work {
            val bundle = merged(request).toBundle()
            XlsxRuns.revive(XlsxValues.parse(XlsxRuns.io { client.getCell(bundle) }))
        }
    }

    /** `set(ref, value | { v, f, style })`; a style spec is registered first. zh-CN: `set(ref, value | { v, f, style })`; 样式规格先注册. */
    private fun set(args: List<Any?>): XlsxWork {
        val ref = XlsxRanges.ref(args.getOrNull(0), "set ref")
        val value = args.getOrNull(1)
        val entry = LinkedHashMap<String, Any?>()
        entry["ref"] = ref
        var styleSpec: String? = null
        if (value is Map<*, *>) {
            val unknown = value.keys.map { it.toString() } - setOf("v", "f", "style")
            if (unknown.isNotEmpty()) throw XlsxValues.invalid("'set value' does not know ${unknown.joinToString { "'$it'" }}; known: f, style, v")
            entry["v"] = value["v"]
            value["f"]?.let { entry["f"] = XlsxValues.string(it, "set value.f") }
            when (val style = value["style"]) {
                null -> Unit
                is Number -> entry["style"] = XlsxValues.integer(style, "set value.style", 0)
                is Map<*, *> -> styleSpec = XlsxValues.json(XlsxLayout.spec(style, "set value.style"), "set value.style")
                else -> throw XlsxValues.invalid("'set value.style' must be a style spec object or a style id, got ${XlsxValues.describe(style)}")
            }
        } else {
            entry["v"] = value
        }
        XlsxValues.json(listOf(entry), "set value")
        return none {
            styleSpec?.let { entry["style"] = workbook.styleId(XlsxRequest().put(XlsxContract.KEY_STYLE, it)) }
            val bundle = merged(XlsxRequest().put(XlsxContract.KEY_ENTRIES, XlsxValues.json(listOf(entry), "set value"))).toBundle()
            XlsxRuns.io { client.setCells(bundle) }
        }
    }

    private fun addImage(args: List<Any?>): XlsxWork {
        val input = ops.service.input(args.getOrNull(0), "addImage path")
        val options = XlsxOptions.of(args.getOrNull(1), "addImage", XlsxRequests.IMAGE_KEYS)
        val request = XlsxRequest()
            .put(XlsxContract.KEY_ANCHOR_FROM, XlsxRanges.ref(options["from"] ?: throw XlsxValues.invalid("'${options.label("from")}' is required"), options.label("from")))
            .put(XlsxContract.KEY_ANCHOR_TO, options["to"]?.let { XlsxRanges.ref(it, options.label("to")) })
            .put(XlsxContract.KEY_WIDTH, options["width"]?.let { XlsxValues.number(it, options.label("width")) })
            .put(XlsxContract.KEY_HEIGHT, options["height"]?.let { XlsxValues.number(it, options.label("height")) })
        return none {
            val bundle = merged(request).toBundle()
            XlsxRuns.io { client.addImage(bundle, input.descriptor()) }
        }
    }

    private fun addRule(kind: String, method: String, args: List<Any?>): XlsxWork {
        val request = XlsxRequest().put(XlsxContract.KEY_RULE_KIND, kind)
            .put(XlsxContract.KEY_RANGE, XlsxRanges.range(args.getOrNull(0), "$method range"))
            .put(XlsxContract.KEY_RULE, XlsxValues.json(XlsxValues.map(args.getOrNull(1), "$method rule"), "$method rule"))
        return none {
            val bundle = merged(request).toBundle()
            XlsxRuns.io { client.addRule(bundle) }
        }
    }

    private fun rules(kind: String): XlsxWork = ops.work {
        val bundle = merged(XlsxRequest().put(XlsxContract.KEY_RULE_KIND, kind)).toBundle()
        XlsxRuns.document(XlsxRuns.io { client.getRules(bundle) }, XlsxContract.KEY_RULES) ?: emptyList<Any?>()
    }

    private fun find(args: List<Any?>): XlsxWork {
        val keyword = XlsxValues.string(args.getOrNull(0), "find keyword")
        val options = XlsxOptions.of(args.getOrNull(1), "find", XlsxRequests.FIND_KEYS)
        val request = XlsxRequest().put(XlsxContract.KEY_KEYWORD, keyword)
            .put(XlsxContract.KEY_REGEX, options.boolean("regex"))
            .put(XlsxContract.KEY_CASE_SENSITIVE, options.boolean("caseSensitive"))
            .put(XlsxContract.KEY_RANGE, options["range"]?.let { XlsxRanges.range(it, options.label("range")) })
            .put(XlsxContract.KEY_LIMIT, options.integer("limit", 1, XlsxContract.MAX_FIND_RESULTS))
            .put(XlsxContract.KEY_OFFSET, options.integer("offset", 0))
        return ops.work {
            val bundle = merged(request).toBundle()
            XlsxRuns.document(XlsxRuns.io { client.find(bundle) }, XlsxContract.KEY_RESULTS) ?: emptyList<Any?>()
        }
    }

    companion object {

        val METHODS: Map<String, IntRange> = linkedMapOf(
            "info" to 0..0, "read" to 0..1, "eachRow" to 1..2, "cell" to 1..3, "set" to 2..2, "setRows" to 2..3, "append" to 1..1,
            "insertRows" to 1..2, "deleteRows" to 1..2, "insertColumns" to 1..2, "deleteColumns" to 1..2, "clear" to 0..1,
            "setStyle" to 2..2, "setColumnWidth" to 2..2, "setRowHeight" to 2..2, "merge" to 1..1, "unmerge" to 1..1, "merges" to 0..0,
            "freeze" to 1..2, "autoFilter" to 1..1, "setHyperlink" to 2..3, "setComment" to 2..3, "addImage" to 2..2,
            "addConditionalFormat" to 2..2, "conditionalFormats" to 0..0, "addValidation" to 2..2, "validations" to 0..0,
            "clearRules" to 1..1, "find" to 1..2, "sort" to 1..2,
            // Contract version 2 (roadmap P11.1, appendix B.9 / B.10). zh-CN: 契约版本 2 (路线图 P11.1, 附录 B.9 / B.10).
            "renderImage" to 0..2, "addChart" to 1..1, "charts" to 0..0, "removeChart" to 1..1, "updateChart" to 2..2,
        )

        /** Methods whose Async form reports progress. zh-CN: Async 形态会报告进度的方法. */
        val PROGRESS_METHODS = setOf("renderImage")

        /** Live properties read through `getSheetInfo`. zh-CN: 经 `getSheetInfo` 读取的实时属性. */
        val PROPERTIES = listOf("name", "index", "rows", "cols", "dimension")

        /** Methods the engine layers define themselves (they take a script callback). zh-CN: 由引擎层自行定义的方法 (接受脚本回调). */
        val CALLBACK_METHODS = setOf("eachRow")

        /** Methods behind the live properties, not offered to scripts as methods. zh-CN: 实时属性背后的方法, 不作为方法提供给脚本. */
        val INTERNAL_METHODS = setOf("info")
    }
}

/**
 * `Writer` (B.4): rows of [addRow] are buffered and sent by chunks of `ROW_CHUNK_ROWS`; a row with its own style travels
 * alone (D61). [rowCount] counts the data rows the script added (header rows not included). `close` completes the file and
 * moves it into place; `abort` (and the end of the script) discards it. After `close` (also a failed one) or `abort` every
 * method but `abort` fails with `SESSION_CLOSED` at once, a plain [addRow] included, and [rowCount] stays (Q93 (a),
 * [XlsxWriterRows]).
 * zh-CN: `Writer` (B.4): [addRow] 的行先缓冲, 按 `ROW_CHUNK_ROWS` 成块发送; 带独立样式的行单独发送 (D61). [rowCount] 统计脚本添加的数据行 (不含表头行).
 * `close` 完成文件并移动到位; `abort` (以及脚本结束) 丢弃它. `close` (包括失败的 `close`) 或 `abort` 之后, 除 `abort` 外的方法 (包括不带样式的 [addRow])
 * 立即以 `SESSION_CLOSED` 失败, [rowCount] 不再变化 (Q93 (a), [XlsxWriterRows]).
 */
internal class XlsxWriterHandle(
    ops: XlsxOperations,
    val client: XlsxWriterClient,
    private val output: XlsxStagedOutput,
    val format: String,
) : XlsxHandle(ops) {

    private val mutex = Mutex()
    private val rows = XlsxWriterRows()

    override val methods get() = METHODS

    override val noun = "Writer"

    val rowCount: Int get() = rows.rowCount

    /** Closes the writer and discards its output, as `abort`. zh-CN: 关闭写入器并丢弃其输出, 同 `abort`. */
    override fun release() {
        rows.markClosed()
        runCatching { client.close() }
        output.discard()
    }

    override fun dispatch(method: String, args: List<Any?>, progress: XlsxProgressListener?): XlsxWork = when (method) {
        "addSheet" -> {
            val name = XlsxRequests.sheetName(args.getOrNull(0), "addSheet name")
            val request = XlsxRequests.writerSheet(name, XlsxOptions.of(args.getOrNull(1), "addSheet", XlsxRequests.WRITER_SHEET_KEYS))
            none {
                mutex.withLock {
                    checkOpen("addSheet")
                    flush()
                    val bundle = request.toBundle()
                    XlsxRuns.io { client.addSheet(bundle) }
                }
            }
        }
        "addRow" -> {
            val row = args.getOrNull(0)
            if (row !is List<*> && row !is Map<*, *>) throw XlsxValues.invalid("'addRow values' must be an array or an object, got ${XlsxValues.describe(row)}")
            val options = XlsxOptions.of(args.getOrNull(1), "addRow", XlsxRequests.WRITER_ROW_KEYS)
            val style = options["style"]?.let { XlsxValues.json(XlsxLayout.spec(it, options.label("style")), options.label("style")) }
            if (style != null) {
                val chunks = XlsxRuns.chunks(listOf(row))
                none {
                    mutex.withLock {
                        checkOpen("addRow")
                        flush()
                        send(chunks, XlsxRequest().put(XlsxContract.KEY_STYLE, style))
                    }
                }
            } else {
                none {
                    mutex.withLock {
                        checkOpen("addRow")
                        if (rows.add(row)) flush()
                    }
                }
            }
        }
        "addRows" -> {
            val chunks = XlsxRuns.chunks(args.getOrNull(0))
            none {
                mutex.withLock {
                    // Every plugin failure of `addRows` tells how many of its rows left (none before they are sent, Q100 (a)).
                    // zh-CN: `addRows` 的每个插件失败都说明其行已发出多少 (开始发送它们之前为 0, Q100 (a)).
                    try {
                        checkOpen("addRows")
                        flush()
                    } catch (e: XlsxPluginException) {
                        throw XlsxRowsFailure(e, 0)
                    }
                    send(chunks, XlsxRequest())
                }
            }
        }
        "close" -> {
            // `close(options?)` knows only `onProgress`, which the engine layer took already (roadmap Q40 (a)).
            // zh-CN: `close(options?)` 只认 `onProgress`, 已由引擎层取走 (路线图 Q40 (a)).
            XlsxOptions.of(args.getOrNull(0), "close", emptySet())
            ops.work {
                mutex.withLock {
                    checkOpen("close")
                    try {
                        flush()
                        val answer = XlsxRuns.awaitOperation(progress) { sink ->
                            val opId = client.finish(Bundle(), XlsxProgressRelay(sink))
                            XlsxStarted(opId) { client.close() }
                        }
                        XlsxRuns.result(answer, output.commit())
                    } catch (t: Throwable) {
                        XlsxRuns.quietly { client.close() }
                        output.discard()
                        throw t
                    } finally {
                        rows.markClosed()
                    }
                }
            }
        }
        "abort" -> {
            rows.markClosed()
            ops.work {
                XlsxRuns.quietly { client.close() }
                output.discard()
                null
            }
        }
        "addChart" -> {
            // The buffered rows go first, so the anchor sees every row added before (contract 2, B.9).
            // zh-CN: 先发出缓冲的行, 使锚点能看到此前添加的全部行 (契约 2, B.9).
            val chart = XlsxV2Requests.chart(args.getOrNull(0), "addChart spec")
            ops.work {
                mutex.withLock {
                    checkOpen("addChart")
                    flush()
                    val bundle = XlsxRequest().put(XlsxContract.KEY_CHART, chart).toBundle()
                    ops.v2.chartAnswer(XlsxRuns.io { client.addChart(bundle) })
                }
            }
        }
        else -> throw XlsxValues.invalid("$noun has no method '$method'")
    }

    /**
     * Fails with `SESSION_CLOSED` once the writer was closed, aborted or lost its plugin (Q93 (a)).
     * zh-CN: 写入器已关闭, 已中止或失去插件后以 `SESSION_CLOSED` 失败 (Q93 (a)).
     */
    private fun checkOpen(method: String) {
        if (client.isClosed) rows.markClosed()
        rows.checkOpen(method)
    }

    private suspend fun flush() = rows.flush { chunk -> transfer(XlsxRequest(), chunk) }

    private suspend fun send(chunks: List<RowChunk>, request: XlsxRequest) = rows.send(chunks) { chunk -> transfer(request, chunk) }

    private suspend fun transfer(request: XlsxRequest, chunk: RowChunk) {
        val bundle = request.toBundle()
        // A chunk the plugin took counts even when the call is cancelled meanwhile (Q104 (b), [XlsxWriterRows.send]).
        // zh-CN: 插件已接收的行块即使调用期间被取消也计入 (Q104 (b), [XlsxWriterRows.send]).
        XlsxRuns.settled { client.addRows(bundle, chunk) }
    }

    companion object {

        val METHODS: Map<String, IntRange> = linkedMapOf(
            "addSheet" to 1..2, "addRow" to 1..2, "addRows" to 1..1, "close" to 0..1, "abort" to 0..0,
            // Contract version 2 (roadmap P11.1, appendix B.9). zh-CN: 契约版本 2 (路线图 P11.1, 附录 B.9).
            "addChart" to 1..1,
        )

        val PROGRESS_METHODS = setOf("close")
    }
}

/** Events of a viewer session, delivered on a plugin thread. zh-CN: 查看器会话的事件, 在插件线程上送达. */
internal interface XlsxViewEvents {
    fun onSelect(event: Map<String, Any?>)
    fun onClose(event: Map<String, Any?>)
}

/**
 * `SheetViewSession` (B.5): `update(rows | path)`, `select(row)`, `state()`, `close({ finish })`; the engine layer adds
 * `on('select' | 'close')` over [XlsxViewEvents].
 * zh-CN: `SheetViewSession` (B.5): `update(rows | path)`, `select(row)`, `state()`, `close({ finish })`; 引擎层基于 [XlsxViewEvents] 提供 `on('select' | 'close')`.
 */
internal class XlsxViewHandle(ops: XlsxOperations, val client: XlsxViewerClient) : XlsxHandle(ops) {

    override val methods get() = METHODS

    override val noun = "SheetViewSession"

    /** Detaches without a `close` event; the viewer stays with the user. zh-CN: 断开且不发 `close` 事件; 查看器留给用户. */
    override fun release() {
        runCatching { client.close(finish = false) }
    }

    override fun dispatch(method: String, args: List<Any?>, progress: XlsxProgressListener?): XlsxWork = when (method) {
        "update" -> when (val source = args.getOrNull(0)) {
            is CharSequence -> {
                val input = ops.service.input(source, "update path")
                none {
                    val bundle = XlsxRequest().put(XlsxContract.KEY_DISPLAY_NAME, input.displayName).toBundle()
                    XlsxRuns.io { client.update(bundle, input.descriptor()) }
                }
            }
            else -> {
                val chunks = XlsxRuns.chunks(source)
                none { sendRows(client, chunks) }
            }
        }
        "select" -> {
            val request = XlsxRequest().put(XlsxContract.KEY_ROW, XlsxRanges.row(args.getOrNull(0), "select row"))
            none {
                val bundle = request.toBundle()
                XlsxRuns.io { client.select(bundle) }
            }
        }
        "state" -> ops.work { state(XlsxRuns.io { client.state() }) }
        "close" -> {
            val finish = XlsxOptions.of(args.getOrNull(0), "close", XlsxRequests.VIEW_CLOSE_KEYS).boolean("finish") == true
            none { XlsxRuns.io { client.close(finish) } }
        }
        else -> throw XlsxValues.invalid("$noun has no method '$method'")
    }

    companion object {

        val METHODS: Map<String, IntRange> = linkedMapOf("update" to 1..1, "select" to 1..1, "state" to 0..0, "close" to 0..1)

        suspend fun sendRows(client: XlsxViewerClient, chunks: List<RowChunk>) {
            for (chunk in chunks) XlsxRuns.io { client.updateRows(Bundle(), chunk) }
        }

        fun state(bundle: Bundle): Map<String, Any?> = linkedMapOf(
            "sheet" to bundle.getString(XlsxContract.KEY_SHEET),
            "row" to bundle.getInt(XlsxContract.KEY_ROW),
            "col" to bundle.getInt(XlsxContract.KEY_COL),
            "rows" to bundle.getInt(XlsxContract.KEY_ROWS),
            "cols" to bundle.getInt(XlsxContract.KEY_COLS),
            "token" to bundle.getString(XlsxContract.KEY_TOKEN),
            "visible" to bundle.getBoolean(XlsxContract.KEY_VISIBLE),
        )

        fun selectEvent(selection: XlsxViewerSelection): Map<String, Any?> = linkedMapOf(
            "sheet" to selection.sheet,
            "row" to selection.row,
            "col" to selection.col,
            "values" to (XlsxRuns.revive(XlsxValues.parse(selection.valuesJson)) ?: emptyList<Any?>()),
        )
    }
}

// ---------------------------------------------------------------------- object layer entries

/** `xlsx.open(path, { password, mode, ... })` -> [XlsxWorkbookHandle]. zh-CN: 打开工作簿. */
internal fun XlsxOperations.openWorkbook(path: Any?, options: Any?): XlsxWork {
    val input = service.input(path, "open path")
    val request = XlsxRequests.open(XlsxOptions.of(options, "open", XlsxRequests.OPEN_KEYS), input.displayName)
    return work {
        val client = open(input, request)
        try {
            val info = info(client) as? Map<*, *>
            XlsxWorkbookHandle(this, client, input.path, info?.get("format")?.toString(), info?.get("mode")?.toString())
        } catch (t: Throwable) {
            XlsxRuns.quietly { client.close() }
            throw t
        }
    }
}

/** `xlsx.create({ format, sheet })` -> [XlsxWorkbookHandle] kept in plugin memory. zh-CN: 在插件内存中新建工作簿. */
internal fun XlsxOperations.createWorkbook(options: Any?): XlsxWork {
    val opts = XlsxOptions.of(options, "create", XlsxRequests.CREATE_KEYS)
    val format = opts["format"]?.let { XlsxOutputPaths.format(it, opts.label("format")) } ?: XlsxContract.FORMAT_XLSX
    val sheet = opts["sheet"]?.let { XlsxRequests.sheetName(it, opts.label("sheet")) }
    return work {
        val client = create(format)
        try {
            if (sheet != null) {
                val first = XlsxRuns.sheetNames(info(client)).firstOrNull() ?: XlsxOperations.DEFAULT_SHEET
                if (first != sheet) sheetOp(client, XlsxContract.SHEET_OP_RENAME, first) { put(XlsxContract.KEY_NAME, sheet) }
            }
            XlsxWorkbookHandle(this, client, null, format, XlsxContract.MODE_FULL)
        } catch (t: Throwable) {
            XlsxRuns.quietly { client.close() }
            throw t
        }
    }
}

/** `xlsx.createWriter(output, options)` -> [XlsxWriterHandle] with its first sheet added. zh-CN: 创建写入器并添加第一个工作表. */
internal fun XlsxOperations.createWriter(output: Any?, options: Any?): XlsxWork {
    val target = File(service.path(output, "createWriter output"))
    val opts = XlsxOptions.of(options, "createWriter", XlsxRequests.WRITER_KEYS)
    val format = opts["format"]?.let { XlsxOutputPaths.format(it, opts.label("format")) }
        ?: XlsxOutputPaths.formatOf(target.path)
        ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "cannot tell the format of ${target.path} by its extension; give '${opts.label("format")}'")
    if (format == XlsxContract.FORMAT_ODS) {
        // The streaming writer does not write ods (roadmap D241, Q138 (a)). zh-CN: 流式写入器不写 ods (路线图 D241, Q138 (a)).
        throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED, "xlsx.createWriter cannot write ods; write an xlsx file and convert it with xlsx.convert")
    }
    val writerRequest = XlsxRequests.writer(opts, format)
    val sheetRequest = XlsxRequests.writerSheet(opts["sheet"]?.let { XlsxRequests.sheetName(it, opts.label("sheet")) } ?: XlsxOperations.DEFAULT_SHEET, opts)
    return work {
        val staged = service.stage(target, "createWriter output")
        try {
            val descriptor = XlsxRuns.io { staged.descriptor() }
            val client = XlsxPluginHost.createWriter(service.appContext, service.registry, descriptor, writerRequest.toBundle())
            try {
                val bundle = sheetRequest.toBundle()
                XlsxRuns.io { client.addSheet(bundle) }
            } catch (t: Throwable) {
                XlsxRuns.quietly { client.close() }
                throw t
            }
            XlsxWriterHandle(this, client, staged, format)
        } catch (t: Throwable) {
            staged.discard()
            throw t
        }
    }
}

/**
 * `xlsx.view(pathOrRows, options)` -> [XlsxViewHandle]: a path opens the workbook in the viewer, rows are sent through
 * `update` before the viewer starts (contract "Viewer Sessions").
 * zh-CN: 路径在查看器中打开工作簿, 行数据在查看器启动前经 `update` 发送 (契约 "Viewer Sessions").
 */
internal fun XlsxOperations.view(source: Any?, options: Any?, events: XlsxViewEvents): XlsxWork {
    val opts = XlsxOptions.of(options, "view", XlsxRequests.VIEW_KEYS)
    val sink = object : XlsxViewerSink {
        override fun onSelect(selection: XlsxViewerSelection) = events.onSelect(XlsxViewHandle.selectEvent(selection))
        override fun onClosed(reason: String) = events.onClose(linkedMapOf("reason" to reason))
    }
    if (source is CharSequence) {
        val input = service.input(source, "view path")
        val request = XlsxRequests.viewer(opts, input.displayName, rows = false)
        return work {
            service.ensureOpen()
            val descriptor = XlsxRuns.io { input.descriptor() }
            val needs = readNeeds("xlsx.view", input, request)
            XlsxViewHandle(this, XlsxPluginHost.openViewer(service.appContext, service.registry, descriptor, request.toBundle(), sink, needs = needs))
        }
    }
    val chunks = XlsxRuns.chunks(source)
    val request = XlsxRequests.viewer(opts, null, rows = true)
    return work {
        service.ensureOpen()
        val client = XlsxPluginHost.openViewer(service.appContext, service.registry, null, request.toBundle(), sink) { XlsxViewHandle.sendRows(it, chunks) }
        XlsxViewHandle(this, client)
    }
}
