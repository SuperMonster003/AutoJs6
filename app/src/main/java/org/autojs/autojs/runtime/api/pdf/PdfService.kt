package org.autojs.autojs.runtime.api.pdf

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.core.plugin.pdf.PdfBinders
import org.autojs.autojs.core.plugin.pdf.PdfError
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfHostOcr
import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.core.plugin.pdf.PdfOcrSelection
import org.autojs.autojs.core.plugin.pdf.PdfOperation
import org.autojs.autojs.core.plugin.pdf.PdfOperationListener
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.core.plugin.pdf.PdfPluginHost
import org.autojs.autojs.core.plugin.pdf.PdfProgress
import org.autojs.autojs.core.plugin.pdf.PdfViewerClient
import org.autojs.autojs.core.plugin.pdf.PdfViewerSink
import org.autojs.autojs6.R
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

/** Receives the progress objects of one call (any thread). zh-CN: 接收一次调用的进度对象 (任意线程). */
fun interface PdfProgressSink {
    fun onProgress(progress: Map<String, Any?>)
}

/**
 * Runs the `run` operations of [PdfService] against the plugin (descriptors, part file, the version gate of
 * `PdfPluginHost.startRun`); the JVM tests put a fake plugin in its place, which sees the files in protocol order, the
 * request keys and the payload file while the call lasts (3-Paper PDF roadmap P6.9).
 * zh-CN: 让插件执行 [PdfService] 的 `run` 操作 (描述符, 分段文件, `PdfPluginHost.startRun` 的版本门); JVM 测试以假插件替换它, 假插件在调用期间看到按协议顺序
 * 排列的文件, 请求键与 payload 文件 (3-Paper PDF 路线图 P6.9).
 */
interface PdfRunner {

    /** `IPdfPlugin.run` of [op] with [inputs] into [output]; answers the completion bundle. zh-CN: 以 [inputs] 把 [op] 写入 [output]; 返回完成包. */
    suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): PdfAnswer

    /**
     * A payload operation (`PdfOps.PAYLOAD_OPS`, D59): [source], the [payload] file, then for `stamp` the [images] and
     * the [font]; the order, `imageCount` and `hasFont` are those of `PdfPluginHost.startPayloadRun`.
     * zh-CN: payload 操作 (`PdfOps.PAYLOAD_OPS`, D59): [source], [payload] 文件, `stamp` 另有 [images] 与 [font]; 顺序, `imageCount` 与 `hasFont` 同
     * `PdfPluginHost.startPayloadRun`.
     */
    suspend fun runPayload(
        op: String,
        source: File,
        payload: File,
        images: List<File>,
        font: File?,
        output: File,
        request: PdfRequest,
        progress: PdfProgressSink?,
    ): PdfAnswer
}

/**
 * Per-script owner of the `pdf` script API (3-Paper PDF roadmap P1.3, P1.5): the [PdfBinders] registry of the documents,
 * operations and viewer session a script holds, the path rules (inputs resolved like `files.path`, default outputs under
 * `Documents/3-Paper PDF`) and the plugin calls that need more than one step (`run` operations with their descriptors,
 * outputs written through part files, the OCR branch of `text`). The Rhino module and the Node / Bun bridge each own
 * one instance per script; [close] runs at script exit and cancels the operations, ends the viewer session without
 * finishing the viewer (D23) and closes the documents. Plugin-availability refusals get the localized hint of the plugin
 * center in front ([localized]).
 * zh-CN: `pdf` 脚本 API 的每脚本属主 (3-Paper PDF 路线图 P1.3, P1.5): 脚本持有的文档, 操作与查看器会话的 [PdfBinders] 登记表, 路径规则 (输入像 `files.path`
 * 那样解析, 默认输出在 `Documents/3-Paper PDF` 下), 以及需要多个步骤的插件调用 (带描述符的 `run` 操作, 经分段文件写出的输出, `text` 的 OCR 分支). Rhino 模块与
 * Node / Bun 桥接各自为每个脚本持有一个实例; [close] 在脚本退出时运行: 取消操作, 结束查看器会话但不关闭查看器 (D23), 关闭文档. 插件可用性拒绝在前面加上插件中心的
 * 本地化提示 ([localized]).
 */
class PdfService(
    context: Context,
    private val resolve: (String) -> String,
    private val outputRoot: () -> File = PdfOutputPaths::defaultRoot,
    private val now: () -> Date = ::Date,
    /** The OCR engine `pdf.text` prefers when `ocrOptions` names none (Rhino: the engine of `ocr.mode`). zh-CN: `ocrOptions` 未指定时 `pdf.text` 优先的 OCR 引擎 (Rhino: `ocr.mode` 对应的引擎). */
    private val defaultOcrEngine: () -> String? = { null },
    /** Runs the `run` operations; null for the plugin ([PluginRunner]). zh-CN: 执行 `run` 操作; null 表示插件 ([PluginRunner]). */
    runner: PdfRunner? = null,
    /** The documents `makeSearchable` reads (P6.9 row 2); the JVM tests put fakes here. zh-CN: `makeSearchable` 读取的文档 (P6.9 第 2 行); JVM 测试在此放入假实现. */
    private val searchables: PdfSearchableSources = PdfSearchableSources.PLUGIN,
) : Closeable {

    val appContext: Context = context.applicationContext

    val binders = PdfBinders()

    private val closed = AtomicBoolean(false)

    private val runner: PdfRunner = runner ?: PluginRunner()

    /** Temporary inputs in the cache (texts, HTML, payloads) not yet deleted; [close] deletes them too. zh-CN: 缓存中尚未删除的临时输入; [close] 也会删除. */
    private val temporaries: MutableSet<File> = ConcurrentHashMap.newKeySet()

    val isClosed: Boolean get() = closed.get()

    /** A script path as a file (relative paths against the script's working directory). zh-CN: 脚本路径对应的文件 (相对路径基于脚本工作目录). */
    fun file(path: String): File = File(resolve(path))

    /** Whether a compatible, enabled PDF plugin answers right now; never throws. zh-CN: 当前是否有兼容且启用的 PDF 插件应答; 从不抛出. */
    suspend fun isAvailable(): Boolean = try {
        MissingPluginGuide.quietly { PdfPluginHost.getCapabilities(appContext) }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    /**
     * Opens [path] in the plugin and registers the document (at most 8 per script, D10); the handle keeps [password] for
     * the write methods of version 2, which run on the file again (D70).
     * zh-CN: 在插件中打开 [path] 并登记该文档 (每脚本至多 8 个, D10); 句柄记住 [password], 供版本 2 的写出方法对文件重新执行时使用 (D70).
     */
    suspend fun openDocument(path: String, password: String?): PdfDocumentHandle = openFile(file(path), password)

    /** [openDocument] of a resolved [file]. zh-CN: 已解析的 [file] 的 [openDocument]. */
    suspend fun openFile(file: File, password: String?): PdfDocumentHandle = guard {
        ensureOpen()
        val slot = binders.reserveDocument()
        try {
            val client = openInput(file).use { source ->
                PdfPluginHost.openDocument(appContext, source) {
                    putString(PdfContract.KEY_DISPLAY_NAME, file.name)
                    password?.let { putString(PdfContract.KEY_PASSWORD, it) }
                }
            }
            slot.attach(PdfDocumentHandle(this, client, file, password))
        } catch (t: Throwable) {
            slot.close()
            throw t
        }
    }

    /** Opens [path], runs [block] and closes the document again (the convenience layer). zh-CN: 打开 [path], 运行 [block] 后再关闭文档 (便捷层). */
    suspend fun <T> withDocument(path: String, password: String?, block: suspend (PdfDocumentHandle) -> T): T {
        val document = openDocument(path, password)
        try {
            return guard { block(document) }
        } finally {
            withContext(Dispatchers.IO) { document.close() }
        }
    }

    /**
     * Runs one `run` operation ([PdfContract] `merge`, `fromImages`, `fromText`, `fromHtml`, `encrypt`, `decrypt`) from
     * [inputs] into [output] and answers the `PdfResult`; the output is written through a part file.
     * zh-CN: 以 [inputs] 为输入, 把一次 `run` 操作写入 [output] 并返回 `PdfResult`; 输出经分段文件写出.
     */
    suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): Map<String, Any?> = guard {
        ensureOpen()
        PdfScriptValues.result(output.path, runner.run(op, inputs, output, request, progress))
    }

    /**
     * Runs the version-2 write operation [edit] on [source] into [output] (3-Paper PDF roadmap P6.9, D59): [password]
     * opens the source (the `password` option, or the one a `PdfDocument` was opened with, D70), `stamp` gets
     * `displayName` (the source's file name, for `{name}`), and the payload goes to the plugin as a temporary file of the
     * cache, deleted when the call ends (also when it fails or is cancelled, and at script exit). A version-1 plugin ends
     * the call with `UNSUPPORTED` and the upgrade hint before it receives anything (D58).
     * zh-CN: 把版本 2 的写出操作 [edit] 作用于 [source] 并写入 [output] (3-Paper PDF 路线图 P6.9, D59): [password] 用于打开源文件 (`password` 选项, 或
     * `PdfDocument` 打开时的密码, D70), `stamp` 另带 `displayName` (源文件名, 供 `{name}`), payload 以缓存中的临时文件交给插件, 调用结束时删除 (失败,
     * 取消与脚本退出时同样删除). 版本 1 的插件在收到任何内容之前以 `UNSUPPORTED` 加升级提示结束调用 (D58).
     */
    suspend fun edit(edit: PdfEdit, source: File, password: String?, output: File, progress: PdfProgressSink?): Map<String, Any?> = guard {
        ensureOpen()
        val request = PdfRequest().putIfNotNull(PdfContract.KEY_PASSWORD, password).plus(edit.request)
        if (edit.op == PdfOps.STAMP) request.put(PdfContract.KEY_DISPLAY_NAME, source.name)
        val answer = when (val payload = edit.payload) {
            null -> runner.run(edit.op, listOf(source), output, request, progress)
            else -> withTemporary("payload", ".json", payload) { file ->
                runner.runPayload(edit.op, source, file, edit.images.map(::file), edit.fontPath?.let(::file), output, request, progress)
            }
        }
        PdfScriptValues.edited(edit.op, output.path, answer)
    }

    /**
     * `fromText`: [text] goes to the plugin as a UTF-8 file in the cache (at most `MAX_TEXT_INPUT_BYTES`, else
     * `LIMIT_EXCEEDED`), [fontPath] as the second input.
     * zh-CN: `fromText`: [text] 以缓存中的 UTF-8 文件交给插件 (至多 `MAX_TEXT_INPUT_BYTES`, 否则为 `LIMIT_EXCEEDED`), [fontPath] 作为第二个输入.
     */
    suspend fun fromText(text: String, fontPath: String?, output: File, request: PdfRequest, progress: PdfProgressSink?): Map<String, Any?> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size > PdfContract.MAX_TEXT_INPUT_BYTES) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "fromText takes at most ${PdfContract.MAX_TEXT_INPUT_BYTES} bytes of UTF-8 text, got ${bytes.size}")
        }
        return withTemporary("text", ".txt", bytes) { input -> run(PdfOps.FROM_TEXT, listOfNotNull(input, fontPath?.let(::file)), output, request, progress) }
    }

    /**
     * `fromHtml`: a string that contains `<` is the HTML itself (Q24), anything else a path to an HTML file.
     * zh-CN: `fromHtml`: 含 `<` 的字符串就是 HTML 本身 (Q24), 其他情况视为 HTML 文件的路径.
     */
    suspend fun fromHtml(htmlOrPath: String, output: File, request: PdfRequest, progress: PdfProgressSink?): Map<String, Any?> {
        if (!isHtml(htmlOrPath)) return run(PdfOps.FROM_HTML, listOf(file(htmlOrPath)), output, request, progress)
        val bytes = htmlOrPath.toByteArray(Charsets.UTF_8)
        if (bytes.size > PdfContract.MAX_TEXT_INPUT_BYTES) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "fromHtml takes at most ${PdfContract.MAX_TEXT_INPUT_BYTES} bytes of HTML, got ${bytes.size}")
        }
        return withTemporary("page", ".html", bytes) { input -> run(PdfOps.FROM_HTML, listOf(input), output, request, progress) }
    }

    /**
     * Writes [bytes] to a new file of the cache's [INPUT_DIRECTORY], runs [block] with it and deletes it again, whether
     * [block] returns, fails or is cancelled; [close] deletes a file still listed (the script stopped while it ran).
     * zh-CN: 把 [bytes] 写入缓存 [INPUT_DIRECTORY] 中的新文件, 以它运行 [block] 后删除, 无论 [block] 返回, 失败还是被取消; [close] 删除仍在登记中的文件
     * (脚本在运行期间停止).
     */
    internal suspend fun <T> withTemporary(prefix: String, suffix: String, bytes: ByteArray, block: suspend (File) -> T): T {
        val file = File(File(appContext.cacheDir, INPUT_DIRECTORY), "$prefix-${UUID.randomUUID()}$suffix")
        temporaries += file
        try {
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
            return block(file)
        } finally {
            file.delete()
            temporaries -= file
        }
    }

    /** Temporary inputs not yet deleted (tests). zh-CN: 尚未删除的临时输入 (测试用). */
    internal val pendingTemporaries: Set<File> get() = temporaries.toSet()

    /**
     * Opens the viewer for [path] (D21); events reach [sink] until the session ends. The session replaces the script's
     * previous one (which then ends with `replaced`).
     * zh-CN: 为 [path] 打开查看器 (D21); 会话结束前事件投递给 [sink]. 新会话替换脚本之前的会话 (后者随即以 `replaced` 结束).
     */
    suspend fun openViewer(path: String, password: String?, request: PdfRequest, sink: PdfViewerSink): PdfViewerClient = guard {
        ensureOpen()
        val file = file(path)
        val holder = AtomicReference<PdfViewerClient?>()
        val tracking = object : PdfViewerSink {
            override fun onPage(page: Int, pageCount: Int) = sink.onPage(page, pageCount)

            override fun onClosed(reason: String) {
                holder.get()?.let { binders.releaseViewer(it) }
                sink.onClosed(reason)
            }
        }
        val client = openInput(file).use { source ->
            PdfPluginHost.openViewer(appContext, source, tracking) {
                putString(PdfContract.KEY_DISPLAY_NAME, file.name)
                password?.let { putString(PdfContract.KEY_PASSWORD, it) }
                request.writeTo(this)
            }
        }
        holder.set(client)
        (binders.replaceViewer(client) as? PdfViewerClient)?.closedByPlugin(PdfContract.REASON_REPLACED)
        if (client.isClosed) binders.releaseViewer(client)
        client
    }

    /**
     * The output for [path] (resolved), or the default `<root>/<source>-<operation>-<time>.<extension>` (a directory when
     * [extension] is null).
     * zh-CN: [path] 对应的输出 (已解析), 或默认的 `<root>/<源名>-<操作>-<时间>.<扩展名>` ([extension] 为 null 时为目录).
     */
    fun output(path: String?, source: String?, operation: String, extension: String?): File =
        if (path != null) file(path) else PdfOutputPaths.defaultOutput(outputRoot(), PdfOutputPaths.sourceName(source, "pdf"), operation, extension, now())

    /** The OCR branch of [document] for `text` (P1.4). zh-CN: [document] 用于 `text` 的 OCR 分支 (P1.4). */
    internal fun ocrOf(document: PdfDocumentHandle, options: PdfScriptArguments.Text): PdfOcr<Bitmap> {
        val selection = PdfOcrSelection.of(options.ocrOptions, defaultOcrEngine())
        return PdfOcr(renderer = bitmapRenderer(document), engine = { PdfHostOcr.engine(appContext, selection) })
    }

    /** Page bitmaps of [document] at a dpi, recycled after use (the OCR of `text` and `makeSearchable`). zh-CN: [document] 以指定 dpi 渲染的页位图, 用后回收. */
    internal fun bitmapRenderer(document: PdfDocumentHandle) = object : PdfOcr.Renderer<Bitmap> {
        override suspend fun render(page: Int, dpi: Int): Bitmap = document.renderBitmap(PdfRequest().put(PdfContract.KEY_PAGE, page).put(PdfContract.KEY_DPI, dpi))

        override fun release(image: Bitmap) = image.recycle()
    }

    /**
     * `makeSearchable` (3-Paper PDF roadmap P6.9 row 2, D63): the OCR stage reads [source] ([document] when the script
     * holds it open, else a document opened for this call and closed after the stage), refuses a plugin without text
     * layers (3-Paper PDF 1.0.x: `UNSUPPORTED` and the upgrade hint, before any page is recognized), recognizes the pages
     * of [options] that have no text layer (every page with `force`) and reports one progress step per page (stage `ocr`,
     * `opId` 0); the write stage then runs `addTextLayer` on [source] with [password] into [output] like
     * [PdfEditArguments.addTextLayer] (its progress follows with the plugin's stages and operation id; the request carries
     * `force`, the host having chosen the pages). Cancellation ends either stage; the output is written through a part
     * file and never left half-written. Answers `PdfResult` plus `ocrPages` (pages recognized), `layerPages` and `lines`
     * (written by the plugin) and `skippedPages` (pages of the range left alone because they already had text).
     * zh-CN: `makeSearchable` (3-Paper PDF 路线图 P6.9 第 2 行, D63): OCR 阶段读取 [source] (脚本持有打开的 [document] 时用它, 否则为本次调用打开文档, 该阶段
     * 结束后关闭), 拒绝不能写文本层的插件 (3-Paper PDF 1.0.x: `UNSUPPORTED` 加升级提示, 先于识别任何页), 识别 [options] 范围内没有文本层的页 (`force` 时为全部页),
     * 每页报告一步进度 (阶段 `ocr`, `opId` 为 0); 写入阶段随后以 [password] 对 [source] 执行 `addTextLayer` 并写入 [output], 与 [PdfEditArguments.addTextLayer]
     * 相同 (其进度接着报告, 阶段与操作 id 为插件的; 页已由宿主选定, 因此请求带 `force`). 取消对两个阶段都生效; 输出经分段文件写出, 不会留下写了一半的文件.
     * 返回 `PdfResult` 加 `ocrPages` (识别的页数), `layerPages` 与 `lines` (插件写入的页数与行数) 以及 `skippedPages` (范围内因已有文本而未处理的页数).
     */
    suspend fun makeSearchable(
        document: PdfDocumentHandle?,
        source: File,
        password: String?,
        options: PdfSearchableOptions,
        output: File,
        progress: PdfProgressSink?,
    ): Map<String, Any?> = guard {
        ensureOpen()
        val selection = PdfOcrSelection.of(options.ocrOptions, defaultOcrEngine())
        val forward: ((PdfProgress) -> Unit)? = progress?.let { sink -> { value -> runCatching { sink.onProgress(PdfScriptValues.progress(0, value)) } } }
        val reader = if (document != null) searchables.of(this, document) else searchables.open(this, source, password)
        var pageCount = 0
        val detected = try {
            reader.requireTextLayers()
            val pages = PdfPageRanges.expand(options.pages, reader.pageCount())
            pageCount = pages.size
            reader.ocr(selection).detect(options.force, pages, options.ocrDpi, { reader.textLayer(options.pages) }, forward)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { runCatching { reader.close() } }
        }
        val written = edit(PdfEditArguments.textLayers(PdfSearchable.METHOD, password, detected.layers), source, password, output, progress)
        LinkedHashMap(written).apply {
            val layerPages = remove("layerPages")
            val lines = remove("lines")
            remove("skippedPages")
            put("ocrPages", detected.targets.size)
            put("layerPages", layerPages)
            put("skippedPages", pageCount - detected.targets.size)
            put("lines", lines)
        }
    }

    /**
     * Starts one cancellable operation with [start] and waits for its end: progress goes to [progress], the operation is
     * registered for script exit, a cancelled caller cancels it. Answers the completion bundle.
     * zh-CN: 以 [start] 启动一次可取消的操作并等待其结束: 进度交给 [progress], 操作登记以便脚本退出时处理, 调用方被取消时取消它. 返回完成包.
     */
    internal suspend fun awaitOperation(progress: PdfProgressSink?, start: suspend (PdfOperationListener) -> PdfOperation): PdfAnswer {
        val done = CompletableDeferred<Bundle>()
        val started = AtomicReference<PdfOperation?>()
        val sink = progress
        val listener = object : PdfOperationListener {
            override fun onProgress(progress: PdfProgress) {
                if (sink != null) runCatching { sink.onProgress(PdfScriptValues.progress(started.get()?.opId ?: 0, progress)) }
            }

            override fun onComplete(result: Bundle) {
                done.complete(result)
            }

            override fun onError(error: PdfError) {
                done.completeExceptionally(PdfPluginException(error))
            }
        }
        val operation = start(listener)
        started.set(operation)
        binders.trackOperation(operation)
        try {
            return PdfAnswer.of(done.await())
        } finally {
            if (!operation.isEnded) operation.requestCancel()
            binders.releaseOperation(operation)
        }
    }

    /** An input descriptor; a missing file is `FILE_NOT_FOUND`, an unreadable one `IO_ERROR`. zh-CN: 输入描述符; 文件不存在为 `FILE_NOT_FOUND`, 无法读取为 `IO_ERROR`. */
    internal fun openInput(file: File): ParcelFileDescriptor {
        if (file.isDirectory) throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "'${file.path}' is a directory, not a file")
        if (!file.exists()) throw PdfErrorMapper.failure(PdfErrorCodes.FILE_NOT_FOUND, "no such file: ${file.path}")
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: FileNotFoundException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "AutoJs6 cannot read '${file.path}'; check its storage access (${e.message.orEmpty()})", e)
        } catch (e: SecurityException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "AutoJs6 cannot read '${file.path}'; check its storage access (${e.message.orEmpty()})", e)
        }
    }

    /** Runs [block] with plugin-availability failures localized. zh-CN: 运行 [block], 并本地化插件可用性失败. */
    suspend fun <T> guard(block: suspend () -> T): T = try {
        block()
    } catch (e: PdfPluginException) {
        throw localized(e)
    }

    /** The plugin-availability failures with the localized hint in front (script-facing). zh-CN: 带本地化提示前缀的插件可用性失败 (面向脚本). */
    fun localized(e: PdfPluginException): PdfPluginException {
        if (e.code !in AVAILABILITY_CODES) return e
        val hint = appContext.getString(R.string.error_pdf_plugin_unavailable)
        if (e.error.message.startsWith(hint)) return e
        return PdfPluginException(PdfError(e.code, PdfErrorMapper.truncate("$hint (${e.error.message})", PdfContract.MAX_ERROR_MESSAGE_BYTES)), e)
    }

    internal fun ensureOpen() {
        if (closed.get() || binders.isClosed) throw PdfErrorMapper.failure(PdfErrorCodes.SESSION_CLOSED, "the script is exiting")
    }

    /** Script exit: cancels operations, ends the viewer session (D23), closes documents. zh-CN: 脚本退出: 取消操作, 结束查看器会话 (D23), 关闭文档. */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        binders.close()
        temporaries.toList().forEach { file ->
            runCatching { file.delete() }
            temporaries -= file
        }
    }

    /**
     * The plugin side of [PdfRunner]: input descriptors, the output through a part file (deleted on failure), the
     * operation awaited with [awaitOperation]; `PdfPluginHost.startRun` / `startPayloadRun` check the negotiated version.
     * zh-CN: [PdfRunner] 的插件侧实现: 输入描述符, 经分段文件写出的输出 (失败时删除), 用 [awaitOperation] 等待操作; `PdfPluginHost.startRun` /
     * `startPayloadRun` 检查协商版本.
     */
    private inner class PluginRunner : PdfRunner {

        override suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): PdfAnswer =
            write(inputs, output) { sources, sink ->
                awaitOperation(progress) { listener ->
                    PdfPluginHost.startRun(appContext, op, sources.toTypedArray(), sink, listener) { request.writeTo(this) }
                }
            }

        override suspend fun runPayload(
            op: String,
            source: File,
            payload: File,
            images: List<File>,
            font: File?,
            output: File,
            request: PdfRequest,
            progress: PdfProgressSink?,
        ): PdfAnswer = write(listOf(source, payload) + images + listOfNotNull(font), output) { sources, sink ->
            awaitOperation(progress) { listener ->
                PdfPluginHost.startPayloadRun(
                    context = appContext,
                    op = op,
                    source = sources[0],
                    payload = sources[1],
                    output = sink,
                    listener = listener,
                    images = sources.subList(2, 2 + images.size),
                    font = if (font != null) sources.last() else null,
                ) { request.writeTo(this) }
            }
        }

        private suspend fun write(inputs: List<File>, output: File, start: suspend (List<ParcelFileDescriptor>, ParcelFileDescriptor) -> PdfAnswer): PdfAnswer {
            val target = PdfOutputFile(output)
            val sources = ArrayList<ParcelFileDescriptor>()
            try {
                inputs.forEach { sources += openInput(it) }
                val answer = target.open().use { sink -> start(sources, sink) }
                target.commit()
                return answer
            } catch (t: Throwable) {
                target.abort()
                throw t
            } finally {
                sources.forEach { runCatching { it.close() } }
            }
        }
    }

    companion object {

        /** Cache folder of the temporary inputs (`fromText`, `fromHtml`, the payloads of version 2). zh-CN: 临时输入的缓存文件夹 (`fromText`, `fromHtml`, 版本 2 的 payload). */
        const val INPUT_DIRECTORY = "pdf-input"

        val AVAILABILITY_CODES = setOf(PdfErrorCodes.PLUGIN_UNAVAILABLE, PdfErrorCodes.PLUGIN_DISABLED, PdfErrorCodes.PLUGIN_INCOMPATIBLE)

        /** Whether the first argument of `fromHtml` is HTML rather than a path (Q24). zh-CN: `fromHtml` 的第一个参数是 HTML 而不是路径 (Q24). */
        fun isHtml(htmlOrPath: String) = htmlOrPath.contains('<')
    }
}
