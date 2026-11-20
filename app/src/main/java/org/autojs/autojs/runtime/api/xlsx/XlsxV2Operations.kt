package org.autojs.autojs.runtime.api.xlsx

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxNeeds
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginHost
import org.autojs.autojs.core.plugin.xlsx.XlsxProgressRelay
import org.autojs.autojs.core.plugin.xlsx.XlsxProgressSink
import org.autojs.autojs.core.plugin.xlsx.XlsxWorkbookClient
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxOps
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * A bitmap rendered into the `Image` channel (D252); the Rhino module wraps it as a script `Image` registered with the
 * script's `RuntimeResourceScope`.
 * zh-CN: 经 `Image` 通道渲染得到的位图 (D252); Rhino 模块把它包装为脚本 `Image`, 并登记到脚本的 `RuntimeResourceScope`.
 */
internal class XlsxRenderedImage(val bitmap: Bitmap)

/**
 * The contract version 2 operations of the `xlsx` API (3-Tally Sheet roadmap P11.1, appendix B.9 / B.10): `xlsx.fill`,
 * `xlsx.renderImage` and the render and chart methods of sheets and writers. Arguments are checked when called; the plugin
 * is checked against the needs of each call before it is called (D243).
 * zh-CN: `xlsx` API 中契约版本 2 的操作 (3-Tally Sheet 路线图 P11.1, 附录 B.9 / B.10): `xlsx.fill`, `xlsx.renderImage`, 以及工作表与写入器的渲染和图表方法.
 * 参数在调用时检查; 每次调用插件之前先按该调用的要求检查插件 (D243).
 */
internal class XlsxV2Operations(private val ops: XlsxOperations) {

    private val service: XlsxService get() = ops.service

    // ------------------------------------------------------------------ fill

    /**
     * `xlsx.fill(template, output, data, options?)` (D260): the template, the data document when it is larger than
     * `MAX_DOCUMENT_BYTES`, then the images the data names. The output format is `format`, else the output's extension,
     * else the template's (Q224 (b)); a null output writes to the default location in that format.
     * zh-CN: `xlsx.fill(template, output, data, options?)` (D260): 依次发送模板, 数据文档 (大于 `MAX_DOCUMENT_BYTES` 时), 以及数据中引用的图片. 输出格式取
     * `format`, 其次取输出的扩展名, 再次取模板的格式 (Q224 (b)); 输出为 null 时按该格式写到默认位置.
     */
    fun fill(templateArg: Any?, outputArg: Any?, dataArg: Any?, optionsArg: Any?, progress: XlsxProgressListener?): XlsxWork {
        val template = service.input(templateArg, "fill template")
        val templateFormat = XlsxV2Requests.fillFormat(template.path, "fill template")
        val explicit = outputArg?.let { service.path(it, "fill output") }
        val options = XlsxOptions.of(optionsArg, "fill", XlsxV2Requests.FILL_KEYS)
        val format = XlsxV2Requests.fillTarget(options, explicit, templateFormat)
        val data = XlsxValues.map(dataArg, "fill data")
        val json = XlsxValues.json(data, "fill data", XlsxContract.MAX_INPUT_DOCUMENT_BYTES)
        val bytes = json.toByteArray(Charsets.UTF_8)
        val inline = bytes.size <= XlsxContract.MAX_DOCUMENT_BYTES
        val images = XlsxV2Requests.imageReferences(data) { File(service.resolvePath(it)).isFile }
        val imageInputs = images.map { XlsxInput(File(service.resolvePath(it))) }
        val displayNames = listOf(template.displayName) + listOfNotNull(DATA_DOCUMENT_NAME.takeUnless { inline }) + imageInputs.map { it.displayName }
        val request = XlsxV2Requests.fill(options, displayNames, format, json.takeIf { inline }, images)
        val needs = XlsxV2Requests.fillNeeds(options, templateFormat, format)
        val target = explicit?.let(::File) ?: ops.defaultOutput(template.path, "fill", format)
        return ops.work {
            val document = if (inline) null else XlsxRuns.io { temporary("xlsx-fill-", ".json") { it.write(bytes) } }
            try {
                val inputs = listOf(template) + listOfNotNull(document?.let(::XlsxInput)) + imageInputs
                ops.runOp(request, inputs, target, progress, needs)
            } finally {
                document?.delete()
            }
        }
    }

    // ------------------------------------------------------------------ render

    /** Where a render runs: a `run` source (file or rows) or an open workbook. zh-CN: 渲染在哪里执行: `run` 来源 (文件或行) 或已打开的工作簿. */
    private interface RenderTarget {

        /** The page names and the plan id of a paged render. zh-CN: 分页渲染的页名与清单 id. */
        suspend fun plan(request: XlsxRequest): Pair<List<String>, String?>

        /** Starts the render into [outputs] (closed by the call). zh-CN: 启动渲染到 [outputs] (由该调用关闭). */
        suspend fun start(request: XlsxRequest, outputs: Array<ParcelFileDescriptor>, sink: XlsxProgressSink): XlsxStarted
    }

    /**
     * `xlsx.renderImage(pathOrRows, output?, options?)` (D261): a path renders a workbook, csv or tsv file, an array renders
     * the rows; without an output the result is an `Image`.
     * zh-CN: `xlsx.renderImage(pathOrRows, output?, options?)` (D261): 路径渲染工作簿, csv 或 tsv 文件, 数组渲染行数据; 没有输出时结果为 `Image`.
     */
    fun renderImage(sourceArg: Any?, outputArg: Any?, optionsArg: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = ops.outputAndOptions(outputArg, optionsArg)
        val options = XlsxOptions.of(optionsValue, "renderImage", XlsxV2Requests.RENDER_KEYS)
        val output = outputValue?.let { service.path(it, "renderImage output") }
        if (sourceArg is CharSequence) {
            val input = service.input(sourceArg, "renderImage path")
            val render = XlsxV2Requests.render(options, XlsxV2Requests.RenderSource.FILE, output)
            val password = render.request[XlsxContract.KEY_PASSWORD] as? String
            val format = XlsxOutputPaths.formatOf(input.path)
            val needs = renderNeeds() + XlsxNeeds.formats(RENDER_METHOD, reads = listOf(format), encrypted = format == XlsxContract.FORMAT_ODS && !password.isNullOrEmpty())
            return ops.work { draw(render, output, progress, runTarget(listOf(input), needs)) }
        }
        val chunks = XlsxRuns.chunks(sourceArg)
        val render = XlsxV2Requests.render(options, XlsxV2Requests.RenderSource.ROWS, output)
        val document = rowsDocument(chunks)
        return ops.work {
            val file = XlsxRuns.io { temporary("xlsx-rows-", ".json") { it.write(document) } }
            try {
                draw(render, output, progress, runTarget(listOf(XlsxInput(file)), renderNeeds(), ROWS_DOCUMENT_NAME))
            } finally {
                file.delete()
            }
        }
    }

    /**
     * `sheet.renderImage(output?, options?)`: the current state of the sheet of [sheet] (unsaved changes included).
     * zh-CN: `sheet.renderImage(output?, options?)`: 渲染 [sheet] 所在工作表的当前状态 (含未保存的修改).
     */
    fun renderSheet(client: () -> XlsxWorkbookClient, sheet: () -> XlsxRequest, outputArg: Any?, optionsArg: Any?, progress: XlsxProgressListener?): XlsxWork {
        val (outputValue, optionsValue) = ops.outputAndOptions(outputArg, optionsArg)
        val options = XlsxOptions.of(optionsValue, "renderImage", XlsxV2Requests.SHEET_RENDER_KEYS)
        val output = outputValue?.let { service.path(it, "renderImage output") }
        val render = XlsxV2Requests.render(options, XlsxV2Requests.RenderSource.WORKBOOK, output)
        return ops.work {
            val selector = sheet()
            val sheetRender = XlsxV2Requests.Render(render.request.copy().put(XlsxContract.KEY_SHEET, selector[XlsxContract.KEY_SHEET]), render.imageFormat, render.paged)
            draw(sheetRender, output, progress, workbookTarget(client()))
        }
    }

    private fun renderNeeds(): XlsxNeeds = XlsxNeeds.forMethod(RENDER_METHOD)

    /** A `run` render of [inputs] (the file or the rows document). zh-CN: 对 [inputs] (文件或行文档) 的 `run` 渲染. */
    private fun runTarget(inputs: List<XlsxInput>, needs: XlsxNeeds, displayName: String? = null): RenderTarget = object : RenderTarget {

        private fun named(request: XlsxRequest, op: String): Bundle = request.copy()
            .put(XlsxContract.KEY_OP, op)
            .put(XlsxContract.KEY_DISPLAY_NAMES, inputs.map { displayName ?: it.displayName }.toTypedArray())
            .toBundle()

        override suspend fun plan(request: XlsxRequest): Pair<List<String>, String?> {
            val bundle = named(request, XlsxOps.PLAN_RENDER_IMAGE)
            val answer = XlsxRuns.awaitOperation(null) { sink -> start(bundle, emptyArray(), sink) }
            return planOf(answer)
        }

        override suspend fun start(request: XlsxRequest, outputs: Array<ParcelFileDescriptor>, sink: XlsxProgressSink): XlsxStarted =
            start(named(request, XlsxOps.RENDER_IMAGE), outputs, sink)

        private suspend fun start(bundle: Bundle, outputs: Array<ParcelFileDescriptor>, sink: XlsxProgressSink): XlsxStarted {
            val sources = try {
                ops.descriptors(inputs.map { input -> { input.descriptor() } })
            } catch (t: Throwable) {
                outputs.forEach { runCatching { it.close() } }
                throw t
            }
            val operation = XlsxPluginHost.run(service.appContext, service.registry, bundle, sources, outputs, sink, needs)
            return XlsxStarted(operation.opId) { operation.close() }
        }
    }

    /** A render of the open workbook [client]. zh-CN: 对已打开工作簿 [client] 的渲染. */
    private fun workbookTarget(client: XlsxWorkbookClient): RenderTarget = object : RenderTarget {

        override suspend fun plan(request: XlsxRequest): Pair<List<String>, String?> {
            val bundle = request.toBundle()
            return planOf(XlsxRuns.io { client.planRenderImage(bundle) })
        }

        override suspend fun start(request: XlsxRequest, outputs: Array<ParcelFileDescriptor>, sink: XlsxProgressSink): XlsxStarted {
            val opId = client.renderImage(request.toBundle(), outputs, XlsxProgressRelay(sink))
            return XlsxStarted(opId) { client.cancel(opId) }
        }
    }

    private fun planOf(answer: Bundle): Pair<List<String>, String?> =
        XlsxV2Requests.planNames(XlsxValues.parse(answer.getString(XlsxContract.KEY_RENDER_PLAN))) to answer.getString(XlsxContract.KEY_PLAN_ID)

    /**
     * Runs [render] on [target]: the `Image` channel without [output], one staged output without pages, else the plan step,
     * one staged output per page in the directory of [output] (renamed on collisions, D147) and the render step; outputs
     * are moved into place only when the whole render succeeds (D47).
     * zh-CN: 在 [target] 上执行 [render]: 无 [output] 时走 `Image` 通道, 不分页时写一个暂存输出, 否则先取清单, 在 [output] 所在目录为每页建一个暂存输出
     * (重名时改名, D147) 再渲染; 整个渲染成功后才把输出移动到位 (D47).
     */
    private suspend fun draw(render: XlsxV2Requests.Render, output: String?, progress: XlsxProgressListener?, target: RenderTarget): Any? {
        if (output == null) return image(render, progress, target)
        if (!render.paged) {
            val staged = service.stage(File(output), "renderImage output")
            try {
                val answer = XlsxRuns.awaitOperation(progress) { sink -> target.start(render.request, ops.descriptors(listOf { staged.descriptor() }), sink) }
                val path = staged.commit()
                return XlsxV2Requests.renderResult(XlsxRuns.document(answer, XlsxContract.KEY_RESULT), listOf(path), paged = false)
            } catch (t: Throwable) {
                staged.discard()
                throw t
            }
        }
        val (names, planId) = target.plan(render.request)
        if (names.isEmpty() || planId == null) throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the plugin answered an empty render plan")
        if (names.size > XlsxContract.MAX_RENDER_PAGES) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "the render plans ${names.size} pages, above ${XlsxContract.MAX_RENDER_PAGES}")
        }
        val directory = File(output).absoluteFile.parentFile ?: throw XlsxValues.invalid("'renderImage output' has no directory: $output")
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot create the directory ${directory.path}")
        }
        val outputs = ArrayList<XlsxStagedOutput>()
        try {
            val taken = HashSet<String>()
            names.forEach { outputs += service.stage(ops.uniqueFile(directory, it, taken), "renderImage output") }
            val request = render.request.copy().put(XlsxContract.KEY_PLAN_ID, planId)
            val answer = XlsxRuns.awaitOperation(progress) { sink ->
                target.start(request, ops.descriptors(outputs.map { staged -> { staged.descriptor() } }), sink)
            }
            val paths = outputs.map { it.commit() }
            return XlsxV2Requests.renderResult(XlsxRuns.document(answer, XlsxContract.KEY_RESULT), paths, paged = true)
        } catch (t: Throwable) {
            outputs.forEach { it.discard() }
            throw t
        }
    }

    /**
     * The `Image` channel (D252): an empty temporary png in the cache directory as the only output, decoded after the
     * completion and deleted after the completion, an error or a cancellation alike.
     * zh-CN: `Image` 通道 (D252): 以缓存目录中的空临时 png 作为唯一输出, 完成后解码; 无论完成, 出错还是取消都删除该文件.
     */
    private suspend fun image(render: XlsxV2Requests.Render, progress: XlsxProgressListener?, target: RenderTarget): XlsxRenderedImage {
        val file = XlsxRuns.io { temporary("xlsx-render-", ".png") {} }
        try {
            XlsxRuns.awaitOperation(progress) { sink -> target.start(render.request, ops.descriptors(listOf { writable(file) }), sink) }
            val bitmap = XlsxRuns.io { BitmapFactory.decodeFile(file.path) }
                ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the plugin rendered an image that cannot be decoded")
            return XlsxRenderedImage(bitmap)
        } finally {
            file.delete()
        }
    }

    // ------------------------------------------------------------------ charts

    /** `sheet.addChart(spec)` -> `{index, name}`. zh-CN: `sheet.addChart(spec)` -> `{index, name}`. */
    fun addChart(client: () -> XlsxWorkbookClient, sheet: () -> XlsxRequest, spec: Any?): XlsxWork {
        val chart = XlsxV2Requests.chart(spec, "addChart spec")
        return ops.work {
            val bundle = sheet().put(XlsxContract.KEY_CHART, chart).toBundle()
            chartAnswer(XlsxRuns.io { client().addChart(bundle) })
        }
    }

    /** `sheet.charts()` -> `ChartInfo[]`. zh-CN: `sheet.charts()` -> `ChartInfo[]`. */
    fun charts(client: () -> XlsxWorkbookClient, sheet: () -> XlsxRequest): XlsxWork = ops.work {
        val bundle = sheet().toBundle()
        XlsxRuns.document(XlsxRuns.io { client().getCharts(bundle) }, XlsxContract.KEY_CHARTS) ?: emptyList<Any?>()
    }

    /** `sheet.removeChart(index)` (1-based). zh-CN: `sheet.removeChart(index)` (从 1 开始). */
    fun removeChart(client: () -> XlsxWorkbookClient, sheet: () -> XlsxRequest, indexArg: Any?): XlsxWork {
        val index = XlsxValues.integer(indexArg, "removeChart index", 1)
        return ops.work {
            val bundle = sheet().put(XlsxContract.KEY_INDEX, index).toBundle()
            XlsxRuns.io { client().removeChart(bundle) }
            null
        }
    }

    /** `sheet.updateChart(index, spec)`: the keys of [specArg] replace those of the chart. zh-CN: `sheet.updateChart(index, spec)`: 以 [specArg] 的键替换图表的对应键. */
    fun updateChart(client: () -> XlsxWorkbookClient, sheet: () -> XlsxRequest, indexArg: Any?, specArg: Any?): XlsxWork {
        val index = XlsxValues.integer(indexArg, "updateChart index", 1)
        val chart = XlsxV2Requests.chart(specArg, "updateChart spec", partial = true)
        return ops.work {
            val bundle = sheet().put(XlsxContract.KEY_INDEX, index).put(XlsxContract.KEY_CHART, chart).toBundle()
            chartAnswer(XlsxRuns.io { client().updateChart(bundle) })
        }
    }

    /** The `{index, name}` answer of `addChart` / `updateChart`. zh-CN: `addChart` / `updateChart` 的 `{index, name}` 应答. */
    fun chartAnswer(answer: Bundle): Map<String, Any?> = XlsxV2Requests.chartAnswer(answer.getInt(XlsxContract.KEY_INDEX), answer.getString(XlsxContract.KEY_NAME))

    // ------------------------------------------------------------------ files

    /** A new file of the cache directory written by [write]. zh-CN: 由 [write] 写入的缓存目录新文件. */
    private fun temporary(prefix: String, suffix: String, write: (FileOutputStream) -> Unit): File {
        val file = try {
            File.createTempFile(prefix, suffix, service.appContext.cacheDir)
        } catch (e: IOException) {
            throw XlsxService.fileFailure(e, service.appContext.cacheDir.path)
        }
        try {
            FileOutputStream(file).use(write)
        } catch (e: IOException) {
            file.delete()
            throw XlsxService.fileFailure(e, file.path)
        } catch (t: Throwable) {
            file.delete()
            throw t
        }
        return file
    }

    private fun writable(file: File): ParcelFileDescriptor = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE)
    } catch (e: IOException) {
        throw XlsxService.fileFailure(e, file.path)
    }

    companion object {

        const val RENDER_METHOD = "xlsx.renderImage"

        /** Display name of a fill data document sent as an input. zh-CN: 作为输入发送的填充数据文档的显示名. */
        const val DATA_DOCUMENT_NAME = "data.json"

        /** Display name of the rows document of a rows render. zh-CN: 行数据渲染的行文档显示名. */
        const val ROWS_DOCUMENT_NAME = "rows.json"

        /**
         * The rows document of a rows render: one UTF-8 JSON array of the rows of [chunks] (the encoding of row chunks), at
         * most `MAX_INPUT_DOCUMENT_BYTES`.
         * zh-CN: 行数据渲染的行文档: 由 [chunks] 的行组成的一个 UTF-8 JSON 数组 (行块的编码), 不超过 `MAX_INPUT_DOCUMENT_BYTES`.
         */
        fun rowsDocument(chunks: List<RowChunk>): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            out.write('['.code)
            var first = true
            chunks.forEach { chunk ->
                if (chunk.rowCount == 0) return@forEach
                val bytes = chunk.bytes
                val open = bytes.indexOf('['.code.toByte())
                val close = bytes.lastIndexOf(']'.code.toByte())
                if (open < 0 || close <= open) throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "row chunk ${chunk.index} is not a JSON array")
                if (!first) out.write(','.code)
                out.write(bytes, open + 1, close - open - 1)
                first = false
                if (out.size() > XlsxContract.MAX_INPUT_DOCUMENT_BYTES) {
                    throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "the rows to render are larger than ${XlsxContract.MAX_INPUT_DOCUMENT_BYTES} bytes as JSON")
                }
            }
            out.write(']'.code)
            return out.toByteArray()
        }
    }
}
