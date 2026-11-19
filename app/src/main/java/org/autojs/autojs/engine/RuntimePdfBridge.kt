package org.autojs.autojs.engine

import android.content.Context
import android.util.Base64
import com.google.gson.JsonElement
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfRenderFallback
import org.autojs.autojs.core.plugin.pdf.PdfScriptCapabilities
import org.autojs.autojs.core.plugin.pdf.PdfViewerClient
import org.autojs.autojs.core.plugin.pdf.PdfViewerSink
import org.autojs.autojs.runtime.api.modules.pdf.PdfViewSession
import org.autojs.autojs.runtime.api.pdf.PdfDocumentHandle
import org.autojs.autojs.runtime.api.pdf.PdfMethods
import org.autojs.autojs.runtime.api.pdf.PdfOutline
import org.autojs.autojs.runtime.api.pdf.PdfOutputPaths
import org.autojs.autojs.runtime.api.pdf.PdfProgressSink
import org.autojs.autojs.runtime.api.pdf.PdfRunner
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfScriptValues
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Host side of the `pdf` script API for the JS runtimes (3-Paper PDF roadmap P1.5): the method table, argument rules,
 * outputs and per-client [PdfService] of Rhino's `pdf`, shared by Node and Bun through [RuntimeOperationClients]. Every
 * call is one operation of the client; its `progress` events carry the progress object of Rhino's `onProgress`. What
 * differs from Rhino is only what JSON cannot carry: `text` answers `{ texts, pages, sources }` (Q22); `outline`
 * answers `{ items, truncated }` (Q280), which the facades turn back into the outline array with a hidden `truncated`;
 * `render` writes a PNG and answers `{ path, width, height, format, sizeBytes }` (by default
 * `.pdf-render/<source>-render-p<page>-<time>.png` under the script's working directory, or `output`), or `{ base64,
 * ... }` with `encoding: 'base64'` (at most [MAX_BASE64_BYTES]); `open` answers `{ id, path, pageCount }` and the
 * document's methods are the `document.<name>` operations with that id first; `view` answers `{ id, path }` and then
 * follows the viewer on its own event stream (`{ type: 'page', page, pageCount }`, the terminal `{ type: 'close',
 * reason }`), driven by the `view.<name>` operations. Closing the client (the script or Worker ended) leaves the viewer
 * to the user without a `close` event and closes the documents, as at Rhino's script exit. Capabilities are those of
 * [PdfScriptCapabilities] (Q20); a file-writing `render` adds `files.write` (Q27). The contract version 2 methods of
 * 3-Paper PDF 1.1.0 (`forms`, `fillForm`, `watermark`, `stamp`, `addTextLayer`, `compress`, `setInfo`, `setOutline`,
 * `makeSearchable`, P6.10) are operations of both the module and the document like the others; against a plugin that
 * negotiated version 1 they fail with `UNSUPPORTED` and the upgrade hint, as in Rhino, and `makeSearchable` also needs
 * `ocr` (D63).
 *
 * zh-CN: JS 运行时的 `pdf` 脚本 API 宿主侧 (3-Paper PDF 路线图 P1.5): 方法表, 参数规则, 输出与每客户端的 [PdfService] 同 Rhino 的 `pdf`, Node 与 Bun
 * 经 [RuntimeOperationClients] 共用. 每次调用是客户端的一个操作; 其 `progress` 事件携带与 Rhino `onProgress` 相同的进度对象. 与 Rhino 的差别只在 JSON
 * 无法承载的部分: `text` 返回 `{ texts, pages, sources }` (Q22), `outline` 返回 `{ items, truncated }` (Q280), 由门面还原为带隐藏 `truncated` 的大纲数组;
 * `render` 写出 PNG 并返回 `{ path, width, height, format, sizeBytes }` (默认写到脚本工作目录下的
 * `.pdf-render/<源名>-render-p<页>-<时间>.png`, 或 `output`), 或在 `encoding: 'base64'` 时返回 `{ base64, ... }` (至多 [MAX_BASE64_BYTES]); `open` 返回
 * `{ id, path, pageCount }`, 文档方法是以该 id 为首参的 `document.<name>` 操作; `view` 返回 `{ id, path }`, 之后在自己的事件流上跟随查看器
 * (`{ type: 'page', page, pageCount }` 与终结的 `{ type: 'close', reason }`), 由 `view.<name>` 操作驱动. 关闭客户端 (脚本或 Worker 结束) 时
 * 把查看器留给用户且不发 `close` 事件, 并关闭文档, 同 Rhino 的脚本退出. 能力取自 [PdfScriptCapabilities] (Q20); 写文件的 `render` 另加 `files.write` (Q27).
 * 3-Paper PDF 1.1.0 的契约版本 2 方法 (`forms`, `fillForm`, `watermark`, `stamp`, `addTextLayer`, `compress`, `setInfo`, `setOutline`,
 * `makeSearchable`, P6.10) 与其他方法一样同时是模块与文档的操作; 插件协商为版本 1 时以 `UNSUPPORTED` 与升级提示失败, 同 Rhino; `makeSearchable` 另需 `ocr` (D63).
 */
internal class RuntimePdfBridge(
    private val context: Context,
    private val resolve: (String) -> File?,
    /** Runs the `run` operations; null for the plugin, the JVM tests put a fake here. zh-CN: 执行 `run` 操作; null 表示插件, JVM 测试在此放入假实现. */
    private val runner: PdfRunner? = null,
) : RuntimeOperationClients<RuntimePdfBridge.Session>(MODULE, ERROR_PREFIX) {

    override val operations = OPERATIONS

    override fun newSession() = Session()

    override fun errorOf(error: Throwable): Pair<String, String> =
        PdfErrorMapper.fromThrowable(error, PdfErrorMapper.Phase.CALL).let { it.code to it.message }

    /**
     * A cancelled `open` closes its document; a cancelled `view` disconnects its viewer like a script exit.
     * zh-CN: 被取消的 `open` 关闭其文档; 被取消的 `view` 像脚本退出一样断开查看器.
     */
    override fun onCancel(client: Client, id: String) {
        client.session.documents.remove(id)?.let { runCatching { it.close() } }
        client.session.viewers[id]?.cancelSilently()
    }

    /** What one client owns: its [PdfService], open documents and viewers. zh-CN: 一个客户端拥有的对象: 其 [PdfService], 打开的文档与查看器. */
    inner class Session : Closeable {
        val service = PdfService(context, { path -> resolve(path)?.path ?: path }, runner = runner)
        val methods = PdfMethods(service)
        val documents = ConcurrentHashMap<String, PdfDocumentHandle>()
        val viewers = ConcurrentHashMap<String, Viewer>()

        override fun close() {
            viewers.values.toList().forEach { runCatching { it.cancelSilently() } }
            documents.clear()
            service.close()
        }
    }

    override suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any? {
        val session = client.session
        val values = (0 until args.length()).map { args.json(it) }
        val progress = PdfProgressSink { value -> if (client.pending(id) < MAX_PENDING_EVENTS) client.emit(id, EVENT_PROGRESS, value) }
        val result = when {
            method == "isAvailable" -> {
                PdfMethods.Args("pdf.isAvailable", values).done(0)
                session.service.isAvailable()
            }
            method == "render" -> render(session, values)
            method == "open" -> open(session, id, values)
            method == "view" -> view(client, id, values)
            method.startsWith(DOCUMENT_PREFIX) -> document(session, method.removePrefix(DOCUMENT_PREFIX), values, progress)
            method.startsWith(VIEW_PREFIX) -> viewCall(session, method.removePrefix(VIEW_PREFIX), values)
            else -> (session.methods.module(method, values) ?: throw IllegalArgumentException("Unknown pdf operation: $method")).run(progress)
        }
        return plain(result)
    }

    // ------------------------------------------------------------------ module calls

    /** `render(path, page, options?)`. zh-CN: `render(path, page, options?)`. */
    private suspend fun render(session: Session, values: List<JsonElement?>): Any? {
        val a = PdfMethods.Args("pdf.render", values)
        val path = a.path("path")
        val page = a.next()
        val (render, target) = renderOptions(page, a.next())
        a.done(3)
        return session.service.withDocument(path, render.password) { document -> renderPage(session, document, render, target) }
    }

    /** `open(path, options?)`: `{ id, path, pageCount }`, the id naming the document in `document.*`. zh-CN: `open(path, options?)`: 返回的 id 在 `document.*` 中指代文档. */
    private suspend fun open(session: Session, id: String, values: List<JsonElement?>): Any? {
        val a = PdfMethods.Args("pdf.open", values)
        val path = a.path("path")
        val options = PdfScriptArguments.open(a.next())
        a.done(2)
        val handle = session.service.openDocument(path, options.password)
        try {
            val pageCount = handle.pageCount()
            currentCoroutineContext().ensureActive()
            session.documents[id] = handle
            // A cancel before the registration found nothing to close: the job is cancelled before onCancel runs, so this check sees it.
            // zh-CN: 登记之前的取消找不到可关闭的文档: 作业先于 onCancel 被取消, 因此这里的检查能看到.
            currentCoroutineContext().ensureActive()
            return linkedMapOf("id" to id, "path" to handle.file.path, "pageCount" to pageCount)
        } catch (t: Throwable) {
            session.documents.remove(id, handle)
            runCatching { handle.close() }
            throw t
        }
    }

    /** `view(path, options?)` (D21): `{ id, path }`, then the events of [Viewer]. zh-CN: `view(path, options?)` (D21): 返回 `{ id, path }`, 随后是 [Viewer] 的事件. */
    private suspend fun view(client: Client, id: String, values: List<JsonElement?>): Any? {
        val session = client.session
        val a = PdfMethods.Args("pdf.view", values)
        val path = a.path("path")
        val options = PdfScriptArguments.view(a.next())
        a.done(2)
        session.service.ensureOpen()
        val viewer = Viewer(client, id)
        session.viewers[id] = viewer
        try {
            viewer.attach(session.service.openViewer(path, options.password, options.request, viewer))
        } catch (t: Throwable) {
            viewer.cancelSilently()
            throw t
        }
        return linkedMapOf("id" to id, "path" to session.service.file(path).path)
    }

    // ------------------------------------------------------------------ PdfDocument

    private suspend fun document(session: Session, name: String, values: List<JsonElement?>, progress: PdfProgressSink): Any? {
        val documentId = idOf(values.firstOrNull(), "document")
        val rest = values.drop(1)
        if (name == "close") {
            PdfMethods.Args("PdfDocument.close", rest).done(0)
            session.documents.remove(documentId)?.close()
            return null
        }
        val handle = session.documents[documentId]?.takeUnless { it.isClosed }
            ?: throw PdfErrorMapper.failure(PdfErrorCodes.SESSION_CLOSED, "the document is closed")
        if (name == "render") {
            val a = PdfMethods.Args("PdfDocument.render", rest)
            val page = a.next()
            val (render, target) = renderOptions(page, a.next())
            if (render.password != null) throw PdfScriptArguments.invalid("PdfDocument.render takes no password; the document is already open")
            a.done(2)
            return renderPage(session, handle, render, target)
        }
        val work = session.methods.document(handle, name, rest) ?: throw IllegalArgumentException("Unknown pdf operation: document.$name")
        return work.run(progress)
    }

    // ------------------------------------------------------------------ render

    /** Where a `render` goes: [output] (a path), Base64 text, or the default `.pdf-render/` file. zh-CN: `render` 的去向. */
    internal class RenderTarget(val output: String?, val base64: Boolean)

    private suspend fun renderPage(session: Session, document: PdfDocumentHandle, render: PdfScriptArguments.Render, target: RenderTarget): Map<String, Any?> {
        if (!target.base64) {
            val file = target.output?.let(session.service::file) ?: PdfOutputPaths.defaultOutput(
                session.service.file(RENDER_DIRECTORY),
                PdfOutputPaths.sourceName(document.file.name, "pdf"),
                "render-p${render.page}",
                PdfOutputPaths.extensionOf(render.format),
                Date(),
            )
            return document.renderToFile(render, file)
        }
        return PdfRenderFallback.create(session.service.appContext).use { temp ->
            val rendered = document.renderToFile(render, temp.file)
            val size = temp.file.length()
            if (size > MAX_BASE64_BYTES) {
                throw PdfErrorMapper.failure(
                    PdfErrorCodes.LIMIT_EXCEEDED,
                    "the rendered page has $size bytes, more than the $MAX_BASE64_BYTES of encoding: 'base64'; render it to a file instead",
                )
            }
            val text = Base64.encodeToString(temp.file.readBytes(), Base64.NO_WRAP)
            linkedMapOf<String, Any?>("base64" to text).apply { putAll(rendered - "path") }
        }
    }

    // ------------------------------------------------------------------ PdfViewSession

    private fun viewCall(session: Session, name: String, values: List<JsonElement?>): Any? {
        val viewId = idOf(values.firstOrNull(), "session")
        val a = PdfMethods.Args("PdfViewSession.$name", values.drop(1))
        val viewer = session.viewers[viewId]
        return when (name) {
            "goTo" -> {
                val page = PdfScriptArguments.page(a.next(), "page")
                a.done(1)
                bound(viewer).goTo(page)
                null
            }
            "state" -> {
                a.done(0)
                PdfScriptValues.viewState(bound(viewer).state())
            }
            "close" -> {
                val finish = PdfScriptArguments.close(a.next()).finish
                a.done(1)
                viewer?.close(finish)
                null
            }
            else -> throw IllegalArgumentException("Unknown pdf operation: view.$name")
        }
    }

    private fun bound(viewer: Viewer?): PdfViewerClient =
        viewer?.client() ?: throw PdfErrorMapper.failure(PdfErrorCodes.SESSION_CLOSED, "the viewer session is closed")

    /**
     * One viewer session: the `page` and `close` events of Rhino's [PdfViewSession], delivered to the event stream of the
     * `view` operation. A script that stops draining gets `close` with `reason` `overflow` and the viewer stays with the
     * user.
     * zh-CN: 一个查看器会话: Rhino [PdfViewSession] 的 `page` 与 `close` 事件, 投递到 `view` 操作的事件流. 脚本不再取事件时收到 `reason` 为 `overflow`
     * 的 `close`, 查看器留给用户.
     */
    inner class Viewer(private val client: RuntimeOperationClients<Session>.Client, private val id: String) : PdfViewerSink {

        private val finished = AtomicBoolean(false)
        private val plugin = AtomicReference<PdfViewerClient?>()

        fun client(): PdfViewerClient? = plugin.get()?.takeUnless { finished.get() || it.isClosed }

        fun attach(viewer: PdfViewerClient) {
            plugin.set(viewer)
            if (finished.get() || viewer.isClosed) runCatching { viewer.close(finish = false) }
        }

        /** Disconnects without a `close` event (script exit, cancel, a failed open). zh-CN: 断开且不发 `close` 事件 (脚本退出, 取消, 打开失败). */
        fun cancelSilently() {
            if (!finished.compareAndSet(false, true)) return
            runCatching { plugin.get()?.close(finish = false) }
            forget()
        }

        /** `close({ finish })` (D23); the plugin client answers with [onClosed]. zh-CN: `close({ finish })` (D23); 插件客户端随后回调 [onClosed]. */
        fun close(finish: Boolean) {
            if (finished.get()) return
            plugin.get()?.close(finish)
        }

        override fun onPage(page: Int, pageCount: Int) {
            if (finished.get()) return
            if (client.pending(id) >= MAX_PENDING_EVENTS) return overflow()
            send(linkedMapOf("type" to PdfViewSession.EVENT_PAGE, PdfViewSession.FIELD_PAGE to page, PdfViewSession.FIELD_PAGE_COUNT to pageCount))
        }

        override fun onClosed(reason: String) {
            if (!finished.compareAndSet(false, true)) return
            send(closeEvent(reason))
            forget()
        }

        private fun overflow() {
            if (!finished.compareAndSet(false, true)) return
            send(closeEvent(REASON_OVERFLOW))
            runCatching { plugin.get()?.close(finish = false) }
            forget()
        }

        private fun send(value: Map<String, Any?>) = client.emit(id, EVENT_VIEW, value)

        private fun closeEvent(reason: String) = linkedMapOf<String, Any?>("type" to PdfViewSession.EVENT_CLOSE, PdfViewSession.FIELD_REASON to reason)

        private fun forget() {
            client.session.viewers.remove(id, this)
        }
    }

    companion object {

        const val MODULE = "pdf"

        const val ERROR_PREFIX = "PDF"

        const val DOCUMENT_PREFIX = "document."

        const val VIEW_PREFIX = "view."

        /** The progress events of an operation. zh-CN: 操作的进度事件. */
        const val EVENT_PROGRESS = "progress"

        /** The `page` and `close` events of a viewer. zh-CN: 查看器的 `page` 与 `close` 事件. */
        const val EVENT_VIEW = "event"

        /** A viewer whose events were not drained. zh-CN: 事件未被取走的查看器. */
        const val REASON_OVERFLOW = "overflow"

        /** The default `render` folder under the script's working directory. zh-CN: 脚本工作目录下 `render` 的默认目录. */
        const val RENDER_DIRECTORY = ".pdf-render"

        /** The largest PNG `encoding: 'base64'` answers (Q27). zh-CN: `encoding: 'base64'` 可返回的最大 PNG (Q27). */
        const val MAX_BASE64_BYTES = 16L * 1024 * 1024

        const val ENCODING_BASE64 = "base64"

        /**
         * What the Bun provider declares for pdf.control (D13): the capabilities of every pdf operation except OCR, which
         * stays with ocr.control (board Q26).
         * zh-CN: Bun provider 为 pdf.control 声明的能力 (D13): 除 OCR 外每个 pdf 操作所需的能力, OCR 仍归 ocr.control (看板 Q26).
         */
        val BUN_PROVIDER_CAPABILITIES = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.FILES_WRITE, NodeBridgePermissionManifest.UI)

        /**
         * The module methods of the shared table, the contract version 2 methods of appendix B.6 last (P6.10).
         * zh-CN: 共享方法表中的模块方法, 附录 B.6 的契约版本 2 方法在后 (P6.10).
         */
        val TABLE_METHODS = listOf(
            "info", "text", "outline", "search", "renderToFile", "images", "extractImages", "merge", "split", "extract",
            "delete", "reorder", "rotate", "fromImages", "fromText", "fromHtml", "encrypt", "decrypt",
        ) + PdfScriptCapabilities.VERSION_2_METHODS

        /**
         * `PdfDocument` methods; `close` ends the document. The contract version 2 methods (P6.10) follow `save`.
         * zh-CN: `PdfDocument` 的方法; `close` 结束文档. 契约版本 2 的方法 (P6.10) 在 `save` 之后.
         */
        val DOCUMENT_METHODS = listOf(
            "info", "pageCount", "pageSize", "text", "outline", "search", "render", "renderToFile", "images", "extractImages", "save",
        ) + PdfScriptCapabilities.VERSION_2_METHODS + "close"

        /** `PdfViewSession` methods (`on` stays in the JS runtime). zh-CN: `PdfViewSession` 的方法 (`on` 留在 JS 运行时). */
        val VIEW_METHODS = listOf("goTo", "state", "close")

        /** Every operation `start` accepts. zh-CN: `start` 接受的全部操作. */
        val OPERATIONS: Set<String> = linkedSetOf<String>().apply {
            addAll(TABLE_METHODS)
            addAll(listOf("render", "open", "view", "isAvailable"))
            DOCUMENT_METHODS.mapTo(this) { DOCUMENT_PREFIX + it }
            VIEW_METHODS.mapTo(this) { VIEW_PREFIX + it }
        }

        /**
         * The page and options of `render` / `PdfDocument.render`: the bitmap options of Rhino's `render` plus `output` or
         * `encoding: 'base64'` (P1.5); the bridge always renders PNG.
         * zh-CN: `render` / `PdfDocument.render` 的页码与选项: Rhino `render` 的位图选项, 另加 `output` 或 `encoding: 'base64'` (P1.5); 桥接总是渲染 PNG.
         */
        internal fun renderOptions(page: JsonElement?, options: JsonElement?): Pair<PdfScriptArguments.Render, RenderTarget> {
            var target = RenderTarget(null, false)
            val render = PdfScriptArguments.render(page, options, toFile = false) { reader -> target = renderTarget(reader) }
            render.request.put(PdfContract.KEY_FORMAT, PdfContract.FORMAT_PNG)
            return render to target
        }

        /**
         * Reads `encoding` and `output` of a Node `render` (Q27): `encoding` is `'base64'` or absent, and `output` and
         * Base64 exclude each other.
         * zh-CN: 读取 Node `render` 的 `encoding` 与 `output` (Q27): `encoding` 只能是 `'base64'` 或缺失, `output` 与 Base64 互斥.
         */
        internal fun renderTarget(reader: PdfScriptArguments.PdfOptions): RenderTarget {
            val encoding = reader.string("encoding")
            if (encoding != null && encoding != ENCODING_BASE64) throw PdfScriptArguments.invalid("'${reader.label}.encoding' must be '$ENCODING_BASE64'")
            val output = reader.element("output")?.let { PdfScriptArguments.path(it, "${reader.label}.output") }
            if (encoding != null && output != null) throw PdfScriptArguments.invalid("'${reader.label}.output' and encoding: '$ENCODING_BASE64' exclude each other")
            return RenderTarget(output, encoding != null)
        }

        /**
         * The capabilities of a `pdf` bridge request (`NodeBridgePermissionManifest`): those of [PdfScriptCapabilities]
         * for the operation of a `start` (the `ocr` option of `text` included), `files.write` for a `render` that writes
         * a file (Q27); the client methods need none, an unknown operation needs `files`.
         * zh-CN: `pdf` 桥接请求所需的能力: `start` 的操作取 [PdfScriptCapabilities] 的能力 (含 `text` 的 `ocr` 选项), 写文件的 `render` 另加
         * `files.write` (Q27); 客户端方法不需要能力, 未知操作需要 `files`.
         */
        fun capabilities(method: String, argsJson: String): List<String> {
            if (method != "start") return emptyList()
            val request = runCatching { JSONArray(argsJson) }.getOrNull()
            val operation = request?.optString(1)?.takeIf { it in OPERATIONS } ?: return listOf(NodeBridgePermissionManifest.FILES)
            val args = request.optJSONArray(2) ?: JSONArray()
            val name = scriptMethodOf(operation)
            val options = when (operation) {
                "text", "document.text" -> args.opt(1) as? JSONObject
                "render" -> args.opt(2) as? JSONObject
                "document.render" -> args.opt(2) as? JSONObject
                else -> null
            }
            val required = PdfScriptCapabilities.requiredFor(name, options?.opt("ocr")?.takeUnless { it == JSONObject.NULL })
            val writesFile = (operation == "render" || operation == "document.render") && options?.optString("encoding") != ENCODING_BASE64
            return if (writesFile && NodeBridgePermissionManifest.FILES_WRITE !in required) required + NodeBridgePermissionManifest.FILES_WRITE else required
        }

        /** The id an `open` or `view` answered. zh-CN: `open` 或 `view` 返回的 id. */
        internal fun idOf(value: JsonElement?, label: String): String =
            value?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.takeIf { it.isNotBlank() }
                ?: throw PdfScriptArguments.invalid("'$label' must be the id answered by ${if (label == "session") "view" else "open"}")

        /** `text` -> `pdf.text`, `document.save` -> `PdfDocument.save`, `view.goTo` -> `PdfViewSession.goTo`. zh-CN: 操作名到脚本方法名. */
        fun scriptMethodOf(operation: String): String = when {
            operation.startsWith(DOCUMENT_PREFIX) -> PdfScriptCapabilities.DOCUMENT + "." + operation.removePrefix(DOCUMENT_PREFIX)
            operation.startsWith(VIEW_PREFIX) -> PdfScriptCapabilities.VIEW_SESSION + "." + operation.removePrefix(VIEW_PREFIX)
            else -> PdfScriptCapabilities.MODULE + "." + operation
        }

        /**
         * Results JSON can carry: `PdfTexts` -> `{ texts, pages, sources }` (Q22), `PdfOutline` -> `{ items, truncated }`
         * (Q280; the facade gives the `items` array a hidden `truncated`, as Rhino does).
         * zh-CN: JSON 可承载的结果: `PdfTexts` -> `{ texts, pages, sources }` (Q22), `PdfOutline` -> `{ items, truncated }` (Q280; 门面同 Rhino 一样给
         * `items` 数组加上隐藏的 `truncated`).
         */
        internal fun plain(result: Any?): Any? = when (result) {
            is PdfTexts -> result.toPlain()
            is PdfOutline -> result.toPlain()
            else -> result
        }
    }
}
