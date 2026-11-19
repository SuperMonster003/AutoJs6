package org.autojs.autojs.runtime.api.xlsx

import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.RowChunkCarrier
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxNeeds
import org.autojs.autojs.core.plugin.xlsx.XlsxPeerGate
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginHost
import org.autojs.autojs.core.plugin.xlsx.XlsxProgressRelay
import org.autojs.autojs.core.plugin.xlsx.XlsxWorkbookClient
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxOps
import java.io.File
import java.util.Date

/**
 * The convenience layer of the `xlsx` API (3-Tally Sheet roadmap P1.3, appendix B.1), shared by the Rhino module and the
 * Node / Bun bridge: every method checks its arguments when called (unknown options, ranges, paths, the rows to write) and
 * returns the [XlsxWork] that talks to the plugin. Arguments are plain values (maps, lists, dates), rows may also be Rhino
 * arrays; results are plain values. Outputs are written to a staged file and moved into place on success (D39); omitted
 * outputs default to `/sdcard/Documents/3-Tally Sheet/<source>-<operation>-<timestamp>.<extension>`.
 * zh-CN: `xlsx` API 的便捷层 (3-Tally Sheet 路线图 P1.3, 附录 B.1), 由 Rhino 模块与 Node / Bun 桥接共用: 每个方法在调用时检查参数 (未知选项, 区域, 路径,
 * 要写入的行), 返回与插件交互的 [XlsxWork]. 参数为普通值 (map, list, 日期), 行也可以是 Rhino 数组; 结果为普通值. 输出先写入暂存文件, 成功后移动到位
 * (D39); 省略的输出默认为 `/sdcard/Documents/3-Tally Sheet/<源名>-<操作>-<时间戳>.<扩展名>`.
 */
internal class XlsxOperations(val service: XlsxService) {

    val carrier: RowChunkCarrier by lazy { RowChunkCarrier.of(service.appContext) }

    /** The contract version 2 operations (roadmap P11.1). zh-CN: 契约版本 2 的操作 (路线图 P11.1). */
    val v2: XlsxV2Operations by lazy { XlsxV2Operations(this) }

    /** The rows of one sheet of a write, encoded up front. zh-CN: 一次写入中一个工作表的行, 已预先编码. */
    class SheetRows(val name: String?, val chunks: List<RowChunk>)

    fun work(block: suspend () -> Any?): XlsxWork = { service.call { block() } }

    // ------------------------------------------------------------------ opening

    /**
     * Opens [input] with [request]; an ods source is checked against the plugin before it is called ([readNeeds], D243).
     * zh-CN: 以 [request] 打开 [input]; ods 源在调用插件之前先检查插件能力 ([readNeeds], D243).
     */
    suspend fun open(input: XlsxInput, request: XlsxRequest, method: String = "xlsx.open"): XlsxWorkbookClient {
        service.ensureOpen()
        val needs = readNeeds(method, input, request)
        val descriptor = XlsxRuns.io { input.descriptor() }
        return XlsxPluginHost.openWorkbook(service.appContext, service.registry, descriptor, request.toBundle(), needs)
    }

    /** Creates a workbook of [format]; ods needs a plugin that writes it (D243). zh-CN: 新建 [format] 格式的工作簿; ods 需要能写出它的插件 (D243). */
    suspend fun create(format: String, method: String = "xlsx.create"): XlsxWorkbookClient {
        service.ensureOpen()
        val needs = XlsxNeeds.formats(method, writes = listOf(format))
        return XlsxPluginHost.createWorkbook(service.appContext, service.registry, XlsxRequest().put(XlsxContract.KEY_FORMAT, format).toBundle(), needs)
    }

    /**
     * What opening [input] with [request] needs: its format (the `format` option, else the extension) and ods encryption
     * when a password is given.
     * zh-CN: 以 [request] 打开 [input] 的要求: 其格式 (`format` 选项, 否则按扩展名), 给出密码时还要求 ods 加密.
     */
    fun readNeeds(method: String, input: XlsxInput, request: XlsxRequest): XlsxNeeds {
        val format = request[XlsxContract.KEY_SOURCE_FORMAT] as? String ?: XlsxOutputPaths.formatOf(input.path)
        val password = request[XlsxContract.KEY_PASSWORD] as? String
        return XlsxNeeds.formats(method, reads = listOf(format), encrypted = !password.isNullOrEmpty())
    }

    /** Opens, runs [block] and closes the workbook, also when the caller is cancelled. zh-CN: 打开, 执行 [block] 并关闭工作簿, 调用方取消时同样关闭. */
    suspend fun <T> withWorkbook(open: suspend () -> XlsxWorkbookClient, block: suspend (XlsxWorkbookClient) -> T): T {
        val client = open()
        try {
            return block(client)
        } finally {
            XlsxRuns.quietly { client.close() }
        }
    }

    suspend fun info(client: XlsxWorkbookClient): Any? = XlsxValues.parse(XlsxRuns.io { client.info() })

    suspend fun sheetInfo(client: XlsxWorkbookClient, request: XlsxRequest): Any? {
        val bundle = request.toBundle()
        return XlsxValues.parse(XlsxRuns.io { client.sheetInfo(bundle) })
    }

    // ------------------------------------------------------------------ reading

    fun info(path: Any?, options: Any?): XlsxWork {
        val input = service.input(path, "info path")
        val opts = XlsxOptions.of(options, "info", XlsxRequests.INFO_KEYS)
        val request = XlsxRequests.open(opts, input.displayName)
        return work { withWorkbook({ open(input, request, "xlsx.info") }) { info(it) } }
    }

    fun sheetNames(path: Any?, options: Any?): XlsxWork {
        val input = service.input(path, "sheetNames path")
        val opts = XlsxOptions.of(options, "sheetNames", XlsxRequests.INFO_KEYS)
        val request = XlsxRequests.open(opts, input.displayName)
        return work { withWorkbook({ open(input, request, "xlsx.sheetNames") }) { XlsxRuns.sheetNames(info(it)) } }
    }

    fun read(path: Any?, options: Any?): XlsxWork {
        val input = service.input(path, "read path")
        val opts = XlsxOptions.of(options, "read", XlsxRequests.READ_KEYS)
        val request = XlsxRequests.open(opts, input.displayName)
        val rows = XlsxRequests.rows(opts, opts["sheet"])
        return work { withWorkbook({ open(input, request, "xlsx.read") }) { XlsxRuns.readAll(it, rows) } }
    }

    fun readAll(path: Any?, options: Any?): XlsxWork {
        val input = service.input(path, "readAll path")
        val opts = XlsxOptions.of(options, "readAll", XlsxRequests.READ_ALL_KEYS)
        val request = XlsxRequests.open(opts, input.displayName)
        XlsxRequests.rows(opts, null)
        return work {
            withWorkbook({ open(input, request, "xlsx.readAll") }) { client ->
                LinkedHashMap<String, Any?>().also { out ->
                    XlsxRuns.sheetNames(info(client)).forEach { name -> out[name] = XlsxRuns.readAll(client, XlsxRequests.rows(opts, name)) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ writing

    fun write(path: Any?, rows: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val target = File(service.path(path, "write path"))
        val opts = XlsxOptions.of(options, "write", XlsxRequests.WRITE_KEYS)
        val name = opts["sheet"]?.let { XlsxRequests.sheetName(it, opts.label("sheet")) }
        val sheets = listOf(SheetRows(name, XlsxRuns.chunks(rows)))
        return writeWork(target, sheets, opts, progress)
    }

    fun writeAll(path: Any?, sheets: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val target = File(service.path(path, "writeAll path"))
        val opts = XlsxOptions.of(options, "writeAll", XlsxRequests.WRITE_ALL_KEYS)
        val map = XlsxValues.map(sheets, "writeAll sheets")
        if (map.isEmpty()) throw XlsxValues.invalid("'writeAll sheets' must name at least one sheet")
        val list = map.map { (name, rows) -> SheetRows(XlsxRequests.sheetName(name, "writeAll sheets key"), XlsxRuns.chunks(rows)) }
        return writeWork(target, list, opts, progress)
    }

    /**
     * Checks the target format and the options that depend on it, then writes: csv and tsv through the streaming writer (one
     * sheet, no layout, D62), workbooks through `create`, `writeRows` (the layout keys on the last chunk of each sheet, Q22 (b))
     * and `save` (D63).
     * zh-CN: 检查目标格式及依赖它的选项, 然后写入: csv 与 tsv 经流式写入器 (单个工作表, 无版式, D62), 工作簿经 `create`, `writeRows` (版式键随每个 sheet 的
     * 最后一块发送, Q22 (b)) 与 `save` (D63).
     */
    fun writeWork(target: File, sheets: List<SheetRows>, options: XlsxOptions, progress: XlsxProgressListener?): XlsxWork {
        val format = targetFormat(options, target.path)
        val layout = XlsxLayout.of(options)
        if (XlsxRequests.isText(format)) {
            if (!layout.isEmpty) throw XlsxValues.invalid("${options.method}: ${XlsxLayout.KEYS.sorted().joinToString()} are not available for a $format target")
            if (options.has("password")) throw XlsxValues.invalid("'${options.label("password")}' is not available for a $format target")
            if (sheets.size > 1) throw XlsxRuns.unsupported("a $format file holds one sheet, got ${sheets.size}")
            val sheet = sheets.single()
            val writerRequest = XlsxRequests.writer(options, format)
            val sheetRequest = XlsxRequest().put(XlsxContract.KEY_NAME, sheet.name ?: DEFAULT_SHEET)
            XlsxRequests.putWriterHeader(sheetRequest, options["header"], options.label("header"))
            return work { writeText(target, writerRequest, sheetRequest, sheet.chunks, progress) }
        }
        XlsxRequests.writeRows(options, null, 1)
        val save = XlsxRequests.save(options, format)
        return work { writeWorkbook(target, format, sheets, options, layout, save, progress) }
    }

    private fun targetFormat(options: XlsxOptions, path: String): String =
        options["format"]?.let { XlsxOutputPaths.format(it, options.label("format")) }
            ?: XlsxOutputPaths.formatOf(path)
            ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "cannot tell the format of $path by its extension; give '${options.label("format")}'")

    private suspend fun writeText(target: File, writerRequest: XlsxRequest, sheetRequest: XlsxRequest, chunks: List<RowChunk>, progress: XlsxProgressListener?): Any? {
        val output = service.stage(target, "path")
        try {
            val writer = XlsxRuns.io { output.descriptor() }.let { XlsxPluginHost.createWriter(service.appContext, service.registry, it, writerRequest.toBundle()) }
            try {
                val sheetBundle = sheetRequest.toBundle()
                XlsxRuns.io { writer.addSheet(sheetBundle) }
                for (chunk in chunks) XlsxRuns.io { writer.addRows(Bundle(), chunk) }
                val answer = XlsxRuns.awaitOperation(progress) { sink ->
                    val opId = writer.finish(Bundle(), XlsxProgressRelay(sink))
                    XlsxStarted(opId) { writer.close() }
                }
                return XlsxRuns.result(answer, output.commit())
            } finally {
                XlsxRuns.quietly { writer.close() }
            }
        } catch (t: Throwable) {
            output.discard()
            throw t
        }
    }

    private suspend fun writeWorkbook(
        target: File,
        format: String,
        sheets: List<SheetRows>,
        options: XlsxOptions,
        layout: XlsxLayout,
        save: XlsxRequest,
        progress: XlsxProgressListener?,
    ): Any? = withWorkbook({ create(format, options.method.let { if ('.' in it) it else "xlsx.$it" }) }) { client ->
        val existing = XlsxRuns.sheetNames(info(client))
        sheets.forEachIndexed { index, sheet ->
            val name = if (index == 0) {
                val first = existing.firstOrNull() ?: DEFAULT_SHEET
                if (sheet.name != null && sheet.name != first) sheetOp(client, XlsxContract.SHEET_OP_RENAME, first) { put(XlsxContract.KEY_NAME, sheet.name) }
                sheet.name ?: first
            } else {
                sheetOp(client, XlsxContract.SHEET_OP_ADD, null) { put(XlsxContract.KEY_NAME, sheet.name) }
                sheet.name!!
            }
            writeChunks(client, name, sheet.chunks, options, firstRow = 1, writeHeader = true, columnNames = null, layout = layout, headerRow = headerRow(options, sheet.chunks))
        }
        val output = service.stage(target, "path")
        try {
            XlsxRuns.result(save(client, output, save, progress), output.commit())
        } catch (t: Throwable) {
            output.discard()
            throw t
        }
    }

    fun append(path: Any?, rows: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val target = File(service.path(path, "append path"))
        val opts = XlsxOptions.of(options, "append", XlsxRequests.APPEND_KEYS)
        val sheet = opts["sheet"]
        val selector = XlsxRequest().also { XlsxRequests.putSheet(it, sheet, opts.label("sheet")) }
        val chunks = XlsxRuns.chunks(rows)
        XlsxRequests.writeRows(opts, sheet, 1)
        val layout = XlsxLayout.of(opts)
        val createIfMissing = opts.boolean("createIfMissing") == true
        val missingName = (sheet as? CharSequence)?.toString()
        if (!target.isFile) {
            if (!createIfMissing) throw XlsxErrorMapper.failure(XlsxErrorCodes.FILE_NOT_FOUND, "'append path' is not an existing file: ${target.path}")
            return writeWork(target, listOf(SheetRows(missingName, chunks)), opts.without("createIfMissing", "sheet"), progress)
        }
        val input = XlsxInput(target)
        val request = XlsxRequests.open(opts, input.displayName).put(XlsxContract.KEY_MODE, XlsxContract.MODE_FULL)
        return work {
            withWorkbook({ open(input, request, "xlsx.append") }) { client ->
                val format = (info(client) as? Map<*, *>)?.get("format")?.toString()
                if (!layout.isEmpty && format != null && XlsxRequests.isText(format)) {
                    throw XlsxValues.invalid("append: ${XlsxLayout.KEYS.sorted().joinToString()} are not available for a $format target")
                }
                val current = try {
                    sheetInfo(client, selector)
                } catch (e: XlsxPluginException) {
                    if (e.error.code != XlsxErrorCodes.SHEET_NOT_FOUND || !createIfMissing || missingName == null) throw e
                    XlsxValues.parse(sheetOp(client, XlsxContract.SHEET_OP_ADD, null) { put(XlsxContract.KEY_NAME, missingName) }.getString(XlsxContract.KEY_SHEET_INFO))
                }
                val name = (current as? Map<*, *>)?.get("name")?.toString() ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the plugin answered a sheetInfo without a name")
                appendRows(client, name, XlsxRuns.count(current, "rows"), chunks, opts, layout)
                val output = service.stage(target, "path")
                try {
                    val save = XlsxRequest().put(XlsxContract.KEY_FORMAT, format).also { XlsxRequests.putSavePassword(it, opts) }
                    XlsxRuns.result(save(client, output, save, progress), output.commit())
                } catch (t: Throwable) {
                    output.discard()
                    throw t
                }
            }
        }
    }

    /**
     * Appends [chunks] after the [used] rows of [sheet]: an empty sheet gets the header row of object rows, a filled one maps
     * object rows to the texts of its first row. A non-empty [layout] goes with the last chunk and applies to the appended
     * block, from row [used] + 1 on, whose first row is a header row only when the sheet was empty (roadmap appendix D Q25 (b)).
     * Returns the sheet rows written.
     * zh-CN: 在 [sheet] 已用的 [used] 行之后追加 [chunks]: 空表为对象行写表头行, 非空表按首行文本对应对象行的列. 非空的 [layout] 随最后一块发送, 应用到
     * 本次追加的区块 (从第 [used] + 1 行起), 仅当工作表原本为空时区块首行是表头行 (路线图附录 D Q25 (b)). 返回写入的工作表行数.
     */
    suspend fun appendRows(client: XlsxWorkbookClient, sheet: String, used: Int, chunks: List<RowChunk>, options: XlsxOptions, layout: XlsxLayout? = null): Int {
        val columnNames = if (used > 0 && XlsxRuns.objectKeys(chunks.firstOrNull()) != null) firstRowNames(client, sheet) else null
        val headerRow = used == 0 && Companion.headerRow(options, chunks)
        return writeChunks(client, sheet, chunks, options, firstRow = used + 1, writeHeader = used == 0, columnNames = columnNames, layout = layout, headerRow = headerRow)
    }

    /** The texts of the first row of [sheet], the column names object rows of an append map to. zh-CN: [sheet] 首行的文本, 即追加对象行时对应的列名. */
    suspend fun firstRowNames(client: XlsxWorkbookClient, sheet: String): Array<String> {
        val request = XlsxRequest().put(XlsxContract.KEY_SHEET, sheet).put(XlsxContract.KEY_FROM, 1).put(XlsxContract.KEY_TO, 1).put(XlsxContract.KEY_FORMATTED, true)
        val first = XlsxRuns.readAll(client, request).firstOrNull() as? List<*> ?: return emptyArray()
        return first.map { it?.toString().orEmpty() }.toTypedArray()
    }

    /**
     * Writes [chunks] from [firstRow] on: the header keys of [options] go with the first chunk when [writeHeader] (object rows
     * without them get `header` true, so their keys become the header row); object rows of the other chunks carry
     * `headerNames` ([columnNames], the header names of the options, or the keys of the first object row) so every chunk keeps
     * the same columns. A non-empty [layout] goes with the last chunk, [headerRow] telling whether [firstRow] is a header row
     * (Q22 (b)); no rows still send one empty chunk, so the header row and the layout reach the plugin. Returns the sheet rows
     * written.
     * zh-CN: 从 [firstRow] 起写入 [chunks]: [writeHeader] 时 [options] 的表头键随第一块发送 (未给出时对象行带 `header` true, 其键成为表头行); 其他块的对象行
     * 带 `headerNames` ([columnNames], 选项中的表头名, 或首个对象行的键), 使每块的列保持一致. 非空的 [layout] 随最后一块发送, [headerRow] 表示 [firstRow]
     * 是否为表头行 (Q22 (b)); 没有行时仍发送一个空块, 使表头行与版式到达插件. 返回写入的工作表行数.
     */
    suspend fun writeChunks(
        client: XlsxWorkbookClient,
        sheet: String,
        chunks: List<RowChunk>,
        options: XlsxOptions,
        firstRow: Int,
        writeHeader: Boolean,
        columnNames: Array<String>?,
        layout: XlsxLayout? = null,
        headerRow: Boolean = false,
    ): Int {
        val write = XlsxRowWrite(sheet, options, chunks, firstRow, writeHeader, columnNames, layout, headerRow)
        var rowStart = firstRow
        write.chunks.forEachIndexed { index, chunk ->
            val bundle = write.request(index, rowStart).toBundle()
            val start = rowStart
            val answer = XlsxRuns.io { client.writeRows(bundle, chunk, start) }
            rowStart += answer.getInt(XlsxContract.KEY_ROW_COUNT)
        }
        return rowStart - firstRow
    }

    suspend fun sheetOp(client: XlsxWorkbookClient, op: String, sheet: Any?, build: XlsxRequest.() -> Unit = {}): Bundle {
        val request = XlsxRequest().put(XlsxContract.KEY_SHEET_OP, op)
        XlsxRequests.putSheet(request, sheet, "sheet")
        request.build()
        val bundle = request.toBundle()
        return XlsxRuns.io { client.sheetOps(bundle) }
    }

    /**
     * Saves [client] into [output] (closed by the call); an ods target is checked against the plugin first (D243).
     * zh-CN: 把 [client] 保存到 [output] (由调用关闭); ods 目标先检查插件能力 (D243).
     */
    suspend fun save(client: XlsxWorkbookClient, output: XlsxStagedOutput, request: XlsxRequest, progress: XlsxProgressListener?, method: String = "Workbook.save"): Bundle {
        val password = request[XlsxContract.KEY_PASSWORD] as? String
        XlsxPeerGate.check(client.peer, XlsxNeeds.formats(method, writes = listOf(request[XlsxContract.KEY_FORMAT] as? String), encrypted = !password.isNullOrEmpty()))
        val bundle = request.toBundle()
        return XlsxRuns.awaitOperation(progress) { sink ->
            val opId = client.save(bundle, output.descriptor(), XlsxProgressRelay(sink))
            XlsxStarted(opId) { client.cancel(opId) }
        }
    }

    // ------------------------------------------------------------------ run operations

    /** `(input, output?, options?)`: an object in place of the output with nothing after it is the options. zh-CN: `(input, output?, options?)`: 输出位置上的对象且其后无参数时视为选项. */
    fun outputAndOptions(output: Any?, options: Any?): Pair<Any?, Any?> =
        if (options == null && output is Map<*, *>) null to output else output to options

    fun convert(input: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork = convertWork("convert", null, input, output, options, progress)

    fun toCsv(input: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork =
        convertWork("toCsv", XlsxContract.FORMAT_CSV, input, output, options, progress)

    private fun convertWork(method: String, forced: String?, inputArg: Any?, outputArg: Any?, optionsArg: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = outputAndOptions(outputArg, optionsArg)
        val input = service.input(inputArg, "$method input")
        val opts = XlsxOptions.of(optionsValue, method, if (forced == null) XlsxRequests.CONVERT_KEYS else XlsxRequests.TO_CSV_KEYS)
        val explicit = outputValue?.let { service.path(it, "$method output") }
        val format = forced
            ?: opts["format"]?.let { XlsxOutputPaths.format(it, opts.label("format")) }
            ?: explicit?.let { XlsxOutputPaths.formatOf(it) }
            ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "$method needs '${opts.label("format")}' or an output path with a known extension")
        val sourceFormat = opts["sourceFormat"]?.let { XlsxOutputPaths.format(it, opts.label("sourceFormat")) } ?: XlsxOutputPaths.formatOf(input.path)
        val request = if (sourceFormat == format && XlsxRequests.isText(format)) {
            XlsxRequests.csvRecode(opts, input.displayName)
        } else {
            XlsxRequests.convert(opts, input.displayName, format)
        }
        val needs = XlsxNeeds.formats("xlsx.$method", listOf(sourceFormat), listOf(format), encrypted = sourceFormat == XlsxContract.FORMAT_ODS && !opts.string("password").isNullOrEmpty())
        return work { runOp(request, listOf(input), explicit?.let(::File) ?: defaultOutput(input.path, method, format), progress, needs) }
    }

    fun merge(inputs: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = outputAndOptions(output, options)
        val list = XlsxValues.list(inputs, "merge inputs")
        if (list.size < 2) throw XlsxValues.invalid("'merge inputs' must name at least 2 files, got ${list.size}")
        if (list.size > XlsxContract.MAX_MERGE_INPUTS) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "'merge inputs' names ${list.size} files, above the ${XlsxContract.MAX_MERGE_INPUTS} a merge takes")
        }
        val sources = list.mapIndexed { index, item -> service.input(item, "merge inputs[$index]") }
        val opts = XlsxOptions.of(optionsValue, "merge", XlsxRequests.MERGE_KEYS)
        val explicit = outputValue?.let { service.path(it, "merge output") }
        val format = opts["format"]?.let { XlsxOutputPaths.format(it, opts.label("format")) }
            ?: explicit?.let { XlsxOutputPaths.formatOf(it) }
            ?: XlsxOutputPaths.formatOf(sources.first().path)
            ?: XlsxContract.FORMAT_XLSX
        val request = XlsxRequests.merge(opts, sources.map { it.displayName }, format)
        val needs = mergeNeeds(request, sources.map { XlsxOutputPaths.formatOf(it.path) }, format)
        return work { runOp(request, sources, explicit?.let(::File) ?: defaultOutput(sources.first().path, "merge", format), progress, needs) }
    }

    fun dedupe(path: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = outputAndOptions(output, options)
        val input = service.input(path, "dedupe path")
        val opts = XlsxOptions.of(optionsValue, "dedupe", XlsxRequests.DEDUPE_KEYS)
        val explicit = outputValue?.let { service.path(it, "dedupe output") }
        val request = XlsxRequests.dedupe(opts, input.displayName)
        return work { runOp(request, listOf(input), explicit?.let(::File) ?: defaultOutput(input.path, "dedupe", sourceExtension(input)), progress, sameFormatNeeds("xlsx.dedupe", input, request)) }
    }

    fun recalc(path: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val input = service.input(path, "recalc path")
        val opts = XlsxOptions.of(options, "recalc", XlsxRequests.RECALC_KEYS)
        val explicit = opts["output"]?.let { service.path(it, opts.label("output")) }
        val request = XlsxRequests.password(XlsxOps.RECALC, opts, input.displayName, required = false)
        return work { runOp(request, listOf(input), explicit?.let(::File) ?: defaultOutput(input.path, "recalc", sourceExtension(input)), progress, sameFormatNeeds("xlsx.recalc", input, request)) }
    }

    fun encrypt(path: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork = passwordWork("encrypt", XlsxOps.ENCRYPT, path, output, options, progress)

    fun decrypt(path: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork = passwordWork("decrypt", XlsxOps.DECRYPT, path, output, options, progress)

    private fun passwordWork(method: String, op: String, path: Any?, output: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = outputAndOptions(output, options)
        val input = service.input(path, "$method path")
        val opts = XlsxOptions.of(optionsValue, method, XlsxRequests.PASSWORD_KEYS)
        val explicit = outputValue?.let { service.path(it, "$method output") }
        val request = XlsxRequests.password(op, opts, input.displayName, required = true)
        return work { runOp(request, listOf(input), explicit?.let(::File) ?: defaultOutput(input.path, method, sourceExtension(input)), progress, sameFormatNeeds("xlsx.$method", input, request)) }
    }

    /**
     * What a run that writes the format of its one [input] needs: that format both ways, ods encryption when an ods file
     * carries a password (D243).
     * zh-CN: 写出与唯一输入 [input] 同格式的 run 的要求: 读写该格式, ods 文件带密码时还要求 ods 加密 (D243).
     */
    private fun sameFormatNeeds(method: String, input: XlsxInput, request: XlsxRequest): XlsxNeeds {
        val format = XlsxOutputPaths.formatOf(input.path)
        val password = request[XlsxContract.KEY_PASSWORD] as? String
        return XlsxNeeds.formats(method, listOf(format), listOf(format), encrypted = format == XlsxContract.FORMAT_ODS && !password.isNullOrEmpty())
    }

    /**
     * What a merge of inputs of [formats] into [format] needs: every format, and ods encryption when an ods input has a
     * password or an ods output gets one (`outputPassword`, else the first input password, Q31 (a)).
     * zh-CN: 把 [formats] 格式的输入合并为 [format] 的要求: 全部格式, 以及 ods 输入带密码或 ods 输出被加密 (`outputPassword`, 否则第一个输入密码, Q31 (a))
     * 时的 ods 加密.
     */
    private fun mergeNeeds(request: XlsxRequest, formats: List<String?>, format: String): XlsxNeeds {
        val ods = XlsxContract.FORMAT_ODS
        val passwords = (request[XlsxContract.KEY_PASSWORDS] as? Array<*>).orEmpty().map { (it as? String).orEmpty() }
        val inputEncrypted = formats.indices.any { formats[it] == ods && passwords.getOrNull(it).orEmpty().isNotEmpty() }
        val outputPassword = request[XlsxContract.KEY_OUTPUT_PASSWORD] as? String
        val outputEncrypted = format == ods && when {
            request.isNull(XlsxContract.KEY_OUTPUT_PASSWORD) -> false
            outputPassword != null -> outputPassword.isNotEmpty()
            else -> passwords.any { it.isNotEmpty() }
        }
        return XlsxNeeds.formats("xlsx.merge", formats, listOf(format), encrypted = inputEncrypted || outputEncrypted)
    }

    fun sniff(path: Any?, progress: XlsxProgressListener?): XlsxWork {
        val input = service.input(path, "sniff path")
        val request = XlsxRequests.run(XlsxOps.SNIFF, listOf(input.displayName))
        return work { runOp(request, listOf(input), null, progress) }
    }

    fun split(path: Any?, outputDir: Any?, options: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (dirValue, optionsValue) = outputAndOptions(outputDir, options)
        val input = service.input(path, "split path")
        val opts = XlsxOptions.of(optionsValue, "split", XlsxRequests.SPLIT_KEYS)
        val explicit = dirValue?.let { service.path(it, "split outputDir") }
        val open = XlsxRequests.open(opts, input.displayName)
        val plan = XlsxRequests.planSplit(opts)
        return work {
            withWorkbook({ open(input, open, "xlsx.split") }) { client ->
                val planBundle = plan.toBundle()
                val planned = XlsxRuns.io { client.planSplit(planBundle) }
                val names = planned.getStringArray(XlsxContract.KEY_PLAN).orEmpty()
                val planId = planned.getString(XlsxContract.KEY_PLAN_ID)
                if (names.size > XlsxContract.MAX_SPLIT_OUTPUTS) {
                    throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "the split plans ${names.size} files, above ${XlsxContract.MAX_SPLIT_OUTPUTS}")
                }
                val directory = explicit?.let(::File) ?: XlsxOutputPaths.defaultDirectory(service.defaultDirectory(), input.path, "split", Date())
                if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                    throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot create the directory ${directory.path}")
                }
                val outputs = ArrayList<XlsxStagedOutput>()
                try {
                    val taken = HashSet<String>()
                    names.forEach { outputs += service.stage(uniqueFile(directory, it, taken), "split outputDir") }
                    val request = XlsxRequest().put(XlsxContract.KEY_PLAN_ID, planId).toBundle()
                    val answer = XlsxRuns.awaitOperation(progress) { sink ->
                        val descriptors = descriptors(outputs.map { output -> { output.descriptor() } })
                        val opId = client.split(request, descriptors, XlsxProgressRelay(sink))
                        XlsxStarted(opId) { client.cancel(opId) }
                    }
                    val paths = outputs.map { it.commit() }
                    val document = XlsxRuns.document(answer, XlsxContract.KEY_RESULT) as? Map<*, *>
                    linkedMapOf("paths" to paths, "outputs" to (document?.get("outputs") ?: emptyList<Any?>()), "warnings" to (document?.get("warnings") ?: emptyList<Any?>()))
                } catch (t: Throwable) {
                    outputs.forEach { it.discard() }
                    throw t
                }
            }
        }
    }

    /** A plan entry as a file of [directory]: only its last name segment, renamed when taken. zh-CN: 把计划条目作为 [directory] 中的文件: 只取最后一段名称, 重名时改名. */
    fun uniqueFile(directory: File, planned: String, taken: MutableSet<String>): File {
        val name = File(planned).name.takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the plugin planned an invalid file name '$planned'")
        val stem = File(name).nameWithoutExtension
        val extension = File(name).extension.let { if (it.isEmpty()) "" else ".$it" }
        var candidate = File(directory, name)
        var suffix = 2
        while (candidate.exists() || !taken.add(candidate.name.lowercase())) candidate = File(directory, "$stem-${suffix++}$extension")
        return candidate
    }

    private fun sourceExtension(input: XlsxInput): String = XlsxOutputPaths.formatOf(input.path) ?: XlsxContract.FORMAT_XLSX

    fun defaultOutput(source: String, operation: String, format: String): File =
        XlsxOutputPaths.defaultOutput(service.defaultDirectory(), source, operation, format, Date())

    /** Opens every descriptor, closing the opened ones when a later one fails. zh-CN: 打开全部描述符, 后面的失败时关闭已打开的. */
    fun descriptors(openers: List<() -> ParcelFileDescriptor>): Array<ParcelFileDescriptor> {
        val opened = ArrayList<ParcelFileDescriptor>()
        try {
            openers.forEach { opened += it() }
        } catch (t: Throwable) {
            opened.forEach { runCatching { it.close() } }
            throw t
        }
        return opened.toTypedArray()
    }

    /**
     * One `run` operation from [inputs] into the staged [target] (none for `sniff`): progress goes to [progress], the result
     * carries the committed path.
     * zh-CN: 从 [inputs] 写入暂存 [target] 的一个 `run` 操作 (`sniff` 无输出): 进度交给 [progress], 结果带提交后的路径.
     */
    suspend fun runOp(request: XlsxRequest, inputs: List<XlsxInput>, target: File?, progress: XlsxProgressListener?, needs: XlsxNeeds = XlsxNeeds.NONE): Any? {
        val output = target?.let { service.stage(it, "output") }
        try {
            val bundle = request.toBundle()
            val answer = XlsxRuns.awaitOperation(progress) { sink ->
                val sources = descriptors(inputs.map { input -> { input.descriptor() } })
                val targets = try {
                    descriptors(listOfNotNull(output?.let { staged -> { staged.descriptor() } }))
                } catch (t: Throwable) {
                    sources.forEach { runCatching { it.close() } }
                    throw t
                }
                val operation = XlsxPluginHost.run(service.appContext, service.registry, bundle, sources, targets, sink, needs)
                XlsxStarted(operation.opId) { operation.close() }
            }
            return XlsxRuns.result(answer, output?.commit())
        } catch (t: Throwable) {
            output?.discard()
            throw t
        }
    }

    companion object {
        const val DEFAULT_SHEET = "Sheet1"

        /**
         * Whether a write of [chunks] from row 1 starts with a header row: header names, `header` true, or object rows without
         * `header`.
         * zh-CN: 从第 1 行写入 [chunks] 时首行是否为表头行: 给出表头名, `header` 为 true, 或未给 `header` 的对象行.
         */
        fun headerRow(options: XlsxOptions, chunks: List<RowChunk>): Boolean = when (val header = options["header"]) {
            is List<*> -> true
            is Boolean -> header
            else -> XlsxRuns.objectKeys(chunks.firstOrNull()) != null
        }
    }
}

/**
 * The `writeRows` requests of one sheet write from [firstRow] (D63, Q22 (b)): see [XlsxOperations.writeChunks]. [chunks] are
 * the chunks to send, one empty chunk (`[]`) when there are no rows.
 * zh-CN: 从 [firstRow] 起一次 sheet 写入的 `writeRows` 请求 (D63, Q22 (b)), 见 [XlsxOperations.writeChunks]. [chunks] 为要发送的行块, 没有行时为一个空块 (`[]`).
 */
internal class XlsxRowWrite(
    private val sheet: String,
    private val options: XlsxOptions,
    chunks: List<RowChunk>,
    private val firstRow: Int,
    private val writeHeader: Boolean,
    columnNames: Array<String>?,
    private val layout: XlsxLayout?,
    private val headerRow: Boolean,
) {

    val chunks: List<RowChunk> = chunks.ifEmpty { listOf(RowChunk(0, 0, 0, EMPTY_CHUNK)) }

    private val objectKeys = XlsxRuns.objectKeys(chunks.firstOrNull())

    private val names = columnNames
        ?: (options["header"] as? List<*>)?.let { XlsxValues.strings(it, options.label("header")) }
        ?: objectKeys?.toTypedArray()

    /** The request of chunk [index], written from sheet row [rowStart]. zh-CN: 第 [index] 块的请求, 从工作表第 [rowStart] 行写入. */
    fun request(index: Int, rowStart: Int): XlsxRequest {
        val headed = index == 0 && writeHeader
        val request = XlsxRequests.writeRows(options, null, rowStart, header = headed).put(XlsxContract.KEY_SHEET, sheet)
        if (headed && "header" !in options.keys && objectKeys != null) request.put(XlsxContract.KEY_HEADER, true)
        if (!headed && objectKeys != null && names != null) request.put(XlsxContract.KEY_HEADER_NAMES, names)
        if (index == chunks.lastIndex) layout?.putInto(request, firstRow, headerRow)
        return request
    }

    private companion object {
        val EMPTY_CHUNK = "[]".toByteArray(Charsets.UTF_8)
    }
}
