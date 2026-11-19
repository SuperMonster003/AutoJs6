package org.autojs.autojs.runtime.api.pdf

import android.graphics.Bitmap
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.pdf.PdfBitmapReceiver
import org.autojs.autojs.core.plugin.pdf.PdfDocumentClient
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfProgress
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One document a script opened (3-Paper PDF roadmap P1.3, appendix B.2): the steps of `PdfDocument` on top of the
 * [PdfDocumentClient] of the plugin. Lists the plugin answers in pages (`getText`, `search`, `planImages`) are read to
 * the end, outputs are written through part files, and the two-step outputs (D28) create one file per manifest entry.
 * Blocking Binder calls run on `Dispatchers.IO`. [close] forgets the document in the script's registry and closes it in
 * the plugin.
 * zh-CN: 脚本打开的一个文档 (3-Paper PDF 路线图 P1.3, 附录 B.2): 基于插件 [PdfDocumentClient] 的 `PdfDocument` 各步骤. 插件分页返回的列表 (`getText`,
 * `search`, `planImages`) 读到末尾, 输出经分段文件写出, 两步输出 (D28) 为清单的每个条目创建一个文件. 阻塞的 Binder 调用在 `Dispatchers.IO` 上运行. [close]
 * 把文档移出脚本的登记表并在插件中关闭它.
 */
class PdfDocumentHandle internal constructor(
    private val service: PdfService,
    private val client: PdfDocumentClient,
    /** The file the document was opened from. zh-CN: 打开文档所用的文件. */
    val file: File,
    /**
     * The password the document was opened with: the write methods of version 2 run on [file] again and open it with it
     * (D70). Never shown to the script. zh-CN: 打开文档所用的密码: 版本 2 的写出方法对 [file] 重新执行, 以它打开 (D70). 不向脚本展示.
     */
    internal val password: String? = null,
) : Closeable {

    private val closed = AtomicBoolean(false)

    @Volatile
    private var cachedInfo: Map<String, Any?>? = null

    val isClosed: Boolean get() = closed.get() || client.isClosed

    /** The source name of default outputs. zh-CN: 默认输出的源名. */
    val sourceName: String get() = PdfOutputPaths.sourceName(file.name, "pdf")

    /** `PdfInfo` (read once, then cached). zh-CN: `PdfInfo` (读取一次后缓存). */
    suspend fun info(): Map<String, Any?> = cachedInfo ?: io { PdfScriptValues.info(PdfAnswer.of(client.info())) }.also { cachedInfo = it }

    suspend fun pageCount(): Int = info()["pageCount"] as Int

    suspend fun pageSize(page: Int): Map<String, Any?> = PdfScriptValues.pageSize(info(), page)

    /** The texts of [options] (the OCR branch for `ocr: true | 'always'`, P1.4). zh-CN: [options] 的文本 (`ocr: true | 'always'` 时走 OCR 分支, P1.4). */
    suspend fun text(options: PdfScriptArguments.Text, progress: PdfProgressSink?): PdfTexts {
        val extract: suspend () -> PdfTexts = { io { readText(options) } }
        if (options.ocr == PdfOcrMode.OFF) return extract()
        val pages = PdfPageRanges.expand(options.pages, pageCount())
        val forward: ((PdfProgress) -> Unit)? = progress?.let { sink -> { value -> runCatching { sink.onProgress(PdfScriptValues.progress(0, value)) } } }
        return service.ocrOf(this, options).text(options.ocr, pages, options.ocrDpi, extract, forward)
    }

    /** The text layer of [pages] (null: every page), without OCR (`makeSearchable`). zh-CN: [pages] 的文本层 (null 为全部页), 不做 OCR (`makeSearchable`). */
    suspend fun textLayer(pages: String?): PdfTexts =
        io { readText(PdfScriptArguments.Text(null, pages, null, PdfOcrMode.OFF, PdfScriptArguments.DEFAULT_OCR_DPI, null)) }

    /**
     * Ends with `UNSUPPORTED` and the upgrade hint when the plugin's negotiated version cannot use [op] (D58).
     * zh-CN: 插件协商出的版本不能使用 [op] 时以 `UNSUPPORTED` 加升级提示结束 (D58).
     */
    fun requireSupported(op: String) = client.requireSupported(op)

    /** The outline tree and whether the plugin cut it short (Q270 (b), Q280). zh-CN: 大纲树, 以及插件是否将其截断 (Q270 (b), Q280). */
    suspend fun outline(): PdfOutline = io { PdfScriptValues.outline(PdfAnswer.of(client.outline())) }

    /**
     * The form fields (contract version 2, D62), read over the pages of `getFormFields`; a version-1 plugin ends with
     * `UNSUPPORTED` and the upgrade hint before the request is sent (D58).
     * zh-CN: 表单字段 (契约版本 2, D62), 逐页读取 `getFormFields`; 版本 1 的插件在请求发出之前以 `UNSUPPORTED` 加升级提示结束 (D58).
     */
    suspend fun forms(): List<Map<String, Any?>> = io {
        PdfScriptValues.collectFormFields { offset ->
            PdfAnswer.of(
                client.formFields {
                    putInt(PdfContract.KEY_OFFSET, offset)
                    putInt(PdfContract.KEY_LIMIT, PdfContract.MAX_FORM_FIELD_ITEMS)
                },
            )
        }
    }

    /** Hits of [search] up to its `limit`, reading the plugin's pages. zh-CN: [search] 的命中, 至多 `limit` 条, 逐页读取插件结果. */
    suspend fun search(search: PdfScriptArguments.Search): List<Map<String, Any?>> = io {
        val hits = ArrayList<Map<String, Any?>>()
        var offset = 0
        while (hits.size < search.limit) {
            val request = search.request.plus(
                PdfRequest().put(PdfContract.KEY_OFFSET, offset).put(PdfContract.KEY_LIMIT, minOf(search.limit - hits.size, PdfContract.MAX_SEARCH_HITS)),
            )
            val answer = PdfAnswer.of(client.search(bundle(request)))
            val found = PdfScriptValues.searchHits(answer)
            hits += found
            if (!answer.boolean(PdfContract.KEY_HAS_MORE) || found.isEmpty()) break
            offset = next(answer, offset, "search")
        }
        if (hits.size > search.limit) hits.subList(0, search.limit).toList() else hits
    }

    /** The page bitmap of [request] (`page` plus one of `dpi`, `scale`, `width`, `height`). zh-CN: [request] 的页位图. */
    suspend fun renderBitmap(request: PdfRequest): Bitmap = io { PdfBitmapReceiver.render(service.appContext, client, bundle(request)) }

    /** Renders one page into [output] (PNG / JPEG / WebP). zh-CN: 把一页渲染到 [output] (PNG / JPEG / WebP). */
    suspend fun renderToFile(render: PdfScriptArguments.Render, output: File): Map<String, Any?> = io {
        val target = PdfOutputFile(output)
        try {
            val answer = target.open().use { sink -> client.renderToFile(bundle(render.request), sink) }
            target.commit()
            PdfScriptValues.rendered(output.path, PdfAnswer.of(answer))
        } catch (t: Throwable) {
            target.abort()
            throw t
        }
    }

    /** The image manifest of [pages] (not exported). zh-CN: [pages] 的图片清单 (不导出). */
    suspend fun images(pages: String?): List<Map<String, Any?>> = io { planImages(pages) }

    /**
     * Exports the images of [pages] into [directory] (D28: manifest first, then one `extractImage` per entry); the
     * files are committed together after the last one was written.
     * zh-CN: 把 [pages] 的图片导出到 [directory] (D28: 先取清单, 再逐条 `extractImage`); 最后一个写完后一起提交.
     */
    suspend fun extractImages(directory: File, pages: String?, namePattern: String?, progress: PdfProgressSink?): Map<String, Any?> = io {
        checkDirectory(directory)
        val plan = planImages(pages)
        val names = PdfOutputPaths.names(
            namePattern ?: PdfOutputPaths.IMAGES_PATTERN,
            sourceName,
            plan.map { (it["index"] as Int) + 1 to it["page"] as Int },
            plan.map { PdfOutputPaths.extensionOf(it["format"] as? String ?: PdfContract.FORMAT_PNG) },
        )
        val outputs = names.map { PdfOutputFile(File(directory, it)) }
        try {
            plan.forEachIndexed { index, image ->
                currentCoroutineContext().ensureActive()
                progress?.let { sink -> runCatching { sink.onProgress(PdfScriptValues.progress(0, stepProgress(PdfOps.EXTRACT_IMAGE, index, plan.size))) } }
                val request = PdfRequest().put(PdfContract.KEY_PAGE, image["page"] as Int).put(PdfContract.KEY_INDEX, image["index"] as Int)
                outputs[index].open().use { sink -> client.extractImage(bundle(request), sink) }
            }
            outputs.forEach { it.commit() }
            progress?.let { sink -> runCatching { sink.onProgress(PdfScriptValues.progress(0, stepProgress(PdfOps.EXTRACT_IMAGE, plan.size, plan.size))) } }
            PdfScriptValues.paths(outputs.map { it.target.path })
        } catch (t: Throwable) {
            outputs.forEach { it.abort() }
            throw t
        }
    }

    /** Applies the page operations of [save] and writes the result into [output] (D32). zh-CN: 应用 [save] 的页面操作并把结果写入 [output] (D32). */
    suspend fun save(save: PdfScriptArguments.Save, output: File, progress: PdfProgressSink?): Map<String, Any?> {
        val target = PdfOutputFile(output)
        try {
            val answer = withContext(Dispatchers.IO) { target.open() }.use { sink ->
                service.awaitOperation(progress) { listener -> io { client.save(bundle(save.request), sink, listener) } }
            }
            target.commit()
            return PdfScriptValues.result(output.path, answer)
        } catch (t: Throwable) {
            target.abort()
            throw t
        }
    }

    /** Splits the document into [directory] (D28: `planSplit` names the parts, then one `split` writes them). zh-CN: 把文档拆分到 [directory]. */
    suspend fun split(split: PdfScriptArguments.Split, directory: File, progress: PdfProgressSink?): Map<String, Any?> {
        val plan = io {
            checkDirectory(directory)
            PdfScriptValues.splitPlan(PdfAnswer.of(client.planSplit(bundle(split.request))))
        }
        val names = PdfOutputPaths.names(
            split.namePattern ?: PdfOutputPaths.SPLIT_PATTERN,
            sourceName,
            plan.map { it.index + 1 to null },
            plan.map { PdfOutputPaths.EXTENSION_PDF },
        )
        val outputs = names.map { PdfOutputFile(File(directory, it)) }
        val sinks = ArrayList<ParcelFileDescriptor>()
        try {
            withContext(Dispatchers.IO) { outputs.forEach { sinks += it.open() } }
            val answer = service.awaitOperation(progress) { listener -> io { client.split(bundle(split.request), sinks.toTypedArray(), listener) } }
            outputs.forEach { it.commit() }
            return PdfScriptValues.paths(outputs.map { it.target.path }, answer.strings(PdfContract.KEY_WARNINGS).orEmpty())
        } catch (t: Throwable) {
            outputs.forEach { it.abort() }
            throw t
        } finally {
            sinks.forEach { runCatching { it.close() } }
        }
    }

    /** Closes the document in the plugin; later calls answer `SESSION_CLOSED`. zh-CN: 在插件中关闭文档; 之后的调用返回 `SESSION_CLOSED`. */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        service.binders.releaseDocument(this)
        runCatching { client.close() }
    }

    private fun readText(options: PdfScriptArguments.Text): PdfTexts = PdfTexts.collect { page, offset ->
        val request = PdfRequest()
            .putIfNotNull(PdfContract.KEY_PAGES, options.pages)
            .putIfNotNull(PdfContract.KEY_PAGE, page)
            .putIfNotNull(PdfContract.KEY_LAYOUT, options.layout)
        if (offset > 0) request.put(PdfContract.KEY_OFFSET, offset)
        PdfAnswer.of(client.text(bundle(request)))
    }

    private fun planImages(pages: String?): List<Map<String, Any?>> {
        val images = ArrayList<Map<String, Any?>>()
        var offset = 0
        while (true) {
            val request = PdfRequest().putIfNotNull(PdfContract.KEY_PAGES, pages).put(PdfContract.KEY_OFFSET, offset).put(PdfContract.KEY_LIMIT, PdfContract.MAX_PLAN_ITEMS)
            val answer = PdfAnswer.of(client.planImages(bundle(request)))
            val found = PdfScriptValues.images(answer)
            images += found
            if (!answer.boolean(PdfContract.KEY_HAS_MORE) || found.isEmpty()) return images
            offset = next(answer, offset, "planImages")
        }
    }

    private fun next(answer: PdfAnswer, offset: Int, label: String): Int {
        val next = answer.int(PdfContract.KEY_NEXT_OFFSET, -1)
        if (next <= offset) throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "$label did not move forward (offset $next)")
        return next
    }

    private fun checkDirectory(directory: File) {
        if (directory.exists() && !directory.isDirectory) {
            throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "the output folder '${directory.path}' is a file")
        }
    }

    private fun bundle(request: PdfRequest): Bundle = client.request { request.writeTo(this) }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {

        /** Progress of a host-side step loop: [current] of [total] done. zh-CN: 宿主侧逐项步骤的进度: [total] 项中已完成 [current] 项. */
        fun stepProgress(op: String, current: Int, total: Int) = PdfProgress(
            op = op,
            percent = if (total <= 0) 100 else current * 100 / total,
            stage = PdfContract.STAGE_WRITING,
            current = current,
            total = total,
        )
    }
}
