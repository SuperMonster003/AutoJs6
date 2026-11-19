package org.autojs.autojs.runtime.api.modules.pdf

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.pdf.PdfBitmapReceiver
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.pdf.PdfMethods
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.runtime.resource.RuntimeResourceScope.Stage
import java.util.concurrent.ConcurrentHashMap

/**
 * The global `pdf` object (3-Paper PDF roadmap P1.3, appendix B.1): the convenience layer (`info`, `text`, `outline`,
 * `search`, `render`, `renderToFile`, `images`, `extractImages`, `merge`, `split`, `extract`, `delete`, `reorder`,
 * `rotate`, `fromImages`, `fromText`, `fromHtml`, `encrypt`, `decrypt`; each opens the document, answers and closes it),
 * the methods of contract version 2 (appendix B.6, P6.9: `forms`, `fillForm`, `watermark`, `stamp`, `addTextLayer`,
 * `compress`, `setInfo`, `setOutline`, `makeSearchable`; they need 3-Paper PDF 1.1.0; `makeSearchable` also needs an OCR
 * engine, D63), `open(path, options?)` -> `PdfDocument`, `view(path, options?)` -> `PdfViewSession`, `isAvailable()`, every one with
 * its `xxxAsync` form (D4), and the `PdfError` constructor. Paths follow the script's working-directory rules
 * (`files.path`); default outputs go to `Documents/3-Paper PDF` and the result carries the real path. Arguments of the
 * table methods are parsed by [PdfMethods] (shared with the Node / Bun bridge); `render`, `open`, `view` and
 * `isAvailable` are built here. The per-script [PdfService] is created on first use and registered with the runtime's
 * resource scope ([Stage.PDF]): the script's exit ends the view sessions silently, cancels operations (their unfinished
 * outputs are deleted) and closes documents. `text` with `ocr` prefers the engine of `ocr.mode` when `ocrOptions` names
 * none (P1.4).
 * zh-CN: 全局 `pdf` 对象 (3-Paper PDF 路线图 P1.3, 附录 B.1): 便捷层 (`info`, `text`, `outline`, `search`, `render`, `renderToFile`, `images`,
 * `extractImages`, `merge`, `split`, `extract`, `delete`, `reorder`, `rotate`, `fromImages`, `fromText`, `fromHtml`, `encrypt`, `decrypt`; 各自打开文档,
 * 应答后关闭), 契约版本 2 的方法 (附录 B.6, P6.9: `forms`, `fillForm`, `watermark`, `stamp`, `addTextLayer`, `compress`, `setInfo`, `setOutline`,
 * `makeSearchable`; `makeSearchable` 另需 OCR 引擎, D63; 需要
 * 3-Paper PDF 1.1.0), `open(path, options?)` -> `PdfDocument`, `view(path, options?)` -> `PdfViewSession`, `isAvailable()`, 每个都带 `xxxAsync` 形态 (D4),
 * 以及 `PdfError` 构造器. 路径遵循脚本工作目录规则 (`files.path`); 默认输出写到 `Documents/3-Paper PDF`, 结果带实际路径. 表内方法的参数由 [PdfMethods] 解析
 * (与 Node / Bun 桥接共用); `render`, `open`, `view` 与 `isAvailable` 在这里构建. 每脚本的 [PdfService] 在首次使用时创建, 并登记到运行时资源作用域
 * ([Stage.PDF]): 脚本退出时静默结束查看会话, 取消操作 (删除其未完成的输出) 并关闭文档. 带 `ocr` 的 `text` 在 `ocrOptions` 未指定引擎时优先使用
 * `ocr.mode` 对应的引擎 (P1.4).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class Pdf(private val scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val sessions: MutableSet<PdfViewSession> = ConcurrentHashMap.newKeySet()

    private val service: PdfService by lazy {
        PdfService(
            context = scriptRuntime.uiHandler.applicationContext,
            resolve = { path -> scriptRuntime.files.path(path) ?: path },
            defaultOcrEngine = { scriptRuntime.ocr.mode.engine },
        ).also { created ->
            scriptRuntime.resourceScope.ownOnce(Stage.PDF, "pdf.close") {
                sessions.toList().forEach { runCatching { it.cancelSilently() } }
                created.close()
            }
        }
    }

    private val methods by lazy { PdfMethods(service) }

    val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(PdfJsErrors.NAME to PdfJsErrors.constructor(scriptRuntime))
    }

    // Appendix B.1, in table order. zh-CN: 附录 B.1, 按表序.

    @RhinoRuntimeFunctionInterface
    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) { PdfCalls.syncOf(scriptRuntime, ::service) { availableCall() } }
    }

    @RhinoRuntimeFunctionInterface
    fun isAvailableAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsIsEmpty(args) { PdfCalls.asyncOf(scriptRuntime, ::service) { availableCall() } }
    }

    @RhinoRuntimeFunctionInterface
    fun info(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> sync("info", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun infoAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> async("info", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun text(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> sync("text", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun textAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> async("text", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun outline(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> sync("outline", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun outlineAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> async("outline", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun search(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> sync("search", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun searchAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> async("search", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun render(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> PdfCalls.syncOf(scriptRuntime, ::service) { renderCall(a) } }
    }

    @RhinoRuntimeFunctionInterface
    fun renderAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> PdfCalls.asyncOf(scriptRuntime, ::service) { renderCall(a) } }
    }

    @RhinoRuntimeFunctionInterface
    fun renderToFile(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("renderToFile", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun renderToFileAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("renderToFile", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun images(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> sync("images", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun imagesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> async("images", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun extractImages(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("extractImages", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun extractImagesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("extractImages", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun merge(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("merge", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun mergeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("merge", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun split(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> sync("split", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun splitAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> async("split", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun extract(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("extract", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun extractAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("extract", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun delete(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("delete", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun deleteAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("delete", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun reorder(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("reorder", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun reorderAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("reorder", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun rotate(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("rotate", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun rotateAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("rotate", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fromImages(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("fromImages", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fromImagesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("fromImages", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fromText(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("fromText", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fromTextAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("fromText", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fromHtml(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("fromHtml", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fromHtmlAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("fromHtml", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun encrypt(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> sync("encrypt", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun encryptAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> async("encrypt", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun decrypt(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("decrypt", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun decryptAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("decrypt", a) }
    }

    // Appendix B.6 (contract version 2, 3-Paper PDF 1.1.0, P6.9), in table order. zh-CN: 附录 B.6 (契约版本 2, 3-Paper PDF 1.1.0, P6.9), 按表序.

    @RhinoRuntimeFunctionInterface
    fun forms(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> sync("forms", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun formsAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> async("forms", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fillForm(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("fillForm", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun fillFormAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("fillForm", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun watermark(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> sync("watermark", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun watermarkAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> async("watermark", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun stamp(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> sync("stamp", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun stampAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a -> async("stamp", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun addTextLayer(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("addTextLayer", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun addTextLayerAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("addTextLayer", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun compress(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("compress", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun compressAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("compress", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun setInfo(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("setInfo", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun setInfoAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("setInfo", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun setOutline(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> sync("setOutline", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun setOutlineAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..4) { a -> async("setOutline", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun makeSearchable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> sync("makeSearchable", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun makeSearchableAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..3) { a -> async("makeSearchable", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun open(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> PdfCalls.syncOf(scriptRuntime, ::service) { openCall(a) } }
    }

    @RhinoRuntimeFunctionInterface
    fun openAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> PdfCalls.asyncOf(scriptRuntime, ::service) { openCall(a) } }
    }

    @RhinoRuntimeFunctionInterface
    fun view(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> PdfCalls.syncOf(scriptRuntime, ::service) { viewCall(a) } }
    }

    @RhinoRuntimeFunctionInterface
    fun viewAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a -> PdfCalls.asyncOf(scriptRuntime, ::service) { viewCall(a) } }
    }

    private fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        PdfJsErrors.throwInto(scriptRuntime, t)
    }

    // ------------------------------------------------------------------ calls

    private fun sync(name: String, args: Array<Any?>): Any? = PdfCalls.syncOf(scriptRuntime, ::service) { tableCall(name, args) }

    private fun async(name: String, args: Array<Any?>): Any = PdfCalls.asyncOf(scriptRuntime, ::service) { tableCall(name, args) }

    /** A method of the shared table ([PdfMethods.module]). zh-CN: 共享方法表中的方法 ([PdfMethods.module]). */
    private fun tableCall(name: String, args: Array<Any?>): PdfCall {
        val onProgress = PdfCalls.onProgress(args)
        val work = methods.module(name, PdfCalls.jsonArgs(args)) ?: throw IllegalStateException("pdf.$name is not in the method table")
        return PdfCall(MODULE_PREFIX + name, onProgress) { sink -> work.run(sink) }
    }

    private fun availableCall() = PdfCall(MODULE_PREFIX + "isAvailable", null) { _ -> service.isAvailable() }

    /** `render(path, page, options?)`: one page as an `Image`. zh-CN: `render(path, page, options?)`: 以 `Image` 返回一页. */
    private fun renderCall(args: Array<Any?>): PdfCall {
        val path = PdfScriptArguments.path(PdfCalls.json(args.getOrNull(0)), "path")
        val options = PdfScriptArguments.render(PdfCalls.json(args.getOrNull(1)), PdfCalls.json(args.getOrNull(2)), toFile = false)
        return PdfCall(MODULE_PREFIX + "render", PdfCalls.onProgress(args)) { _ ->
            val bitmap = service.withDocument(path, options.password) { it.renderBitmap(options.request) }
            PdfCalls.OnScriptThread { PdfBitmapReceiver.toImage(scriptRuntime, bitmap) }
        }
    }

    /**
     * `open(path, options?)`: the document stays open until `close()` or the script's exit (at most 8 per script, D10);
     * `pageCount` is read right away.
     * zh-CN: `open(path, options?)`: 文档保持打开, 直到 `close()` 或脚本退出 (每脚本至多 8 个, D10); `pageCount` 立即读取.
     */
    private fun openCall(args: Array<Any?>): PdfCall {
        val path = PdfScriptArguments.path(PdfCalls.json(args.getOrNull(0)), "path")
        val options = PdfScriptArguments.open(PdfCalls.json(args.getOrNull(1)))
        return PdfCall(MODULE_PREFIX + "open", null) { _ ->
            val handle = service.openDocument(path, options.password)
            val pageCount = try {
                handle.pageCount().also { currentCoroutineContext().ensureActive() }
            } catch (t: Throwable) {
                runCatching { handle.close() }
                throw t
            }
            PdfCalls.OnScriptThread { PdfDocumentNativeObject(scriptRuntime, service, methods, handle, pageCount) }
        }
    }

    /**
     * `view(path, options?)` (D21): the dispatcher and the session are created on the script thread, the viewer opens in
     * the coroutine; a failed open ends the session silently.
     * zh-CN: `view(path, options?)` (D21): 分发器与会话在脚本线程上创建, 查看器在协程中打开; 打开失败时静默结束会话.
     */
    private fun viewCall(args: Array<Any?>): PdfCall {
        val path = PdfScriptArguments.path(PdfCalls.json(args.getOrNull(0)), "path")
        val options = PdfScriptArguments.view(PdfCalls.json(args.getOrNull(1)))
        service.ensureOpen()
        val session = PdfViewSession(ScriptAsyncDispatcher(scriptRuntime), scriptRuntime.bridges, service.file(path).path, scriptRuntime) { sessions.remove(it) }
        sessions.add(session)
        return PdfCall(MODULE_PREFIX + "view", null) { _ ->
            try {
                session.attach(service.openViewer(path, options.password, options.request, session))
                session
            } catch (t: Throwable) {
                session.cancelSilently(PdfViewSession.REASON_OPEN_FAILED)
                throw t
            }
        }
    }

    private companion object {
        const val MODULE_PREFIX = "pdf."
    }
}
