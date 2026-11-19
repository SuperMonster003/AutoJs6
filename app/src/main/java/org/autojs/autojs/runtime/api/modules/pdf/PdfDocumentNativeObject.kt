package org.autojs.autojs.runtime.api.modules.pdf

import org.autojs.autojs.core.plugin.pdf.PdfBitmapReceiver
import org.autojs.autojs.rhino.ArgumentGuards.Companion.ensureArgumentsIsEmpty
import org.autojs.autojs.rhino.ArgumentGuards.Companion.ensureArgumentsLengthInRange
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.pdf.PdfDocumentHandle
import org.autojs.autojs.runtime.api.pdf.PdfMethods
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.RhinoUtils.UNDEFINED
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.mozilla.javascript.NativeObject
import java.io.Closeable

/**
 * The script-visible `PdfDocument` of `pdf.open` (3-Paper PDF roadmap P1.3, D10, appendix B.2): the properties `path`,
 * `pageCount` (read when the document opened) and `isClosed`; the methods `info()`, `pageSize(page)`, `text(options?)`,
 * `outline()`, `search(keyword, options?)`, `render(page, options?)` (an `Image`), `renderToFile(page, output?,
 * options?)`, `images(options?)`, `extractImages(outputDir?, options?)`, `save(output?, options?)` and the methods of
 * contract version 2 (appendix B.6: `forms()`, `fillForm(output?, values, options?)`, `watermark(output?, options)`,
 * `stamp(output?, options)`, `addTextLayer(output?, layers, options?)`, `compress(output?, options?)`, `setInfo(output?,
 * info)`, `setOutline(output?, items)`, `makeSearchable(output?, options?)`; the write methods run on the file again with
 * the password it was opened with, D70), each with its `xxxAsync` form (D4); and `close()`. The document is already open, so no method takes a `password`. Arguments are
 * parsed by [PdfMethods] (shared with the Node / Bun bridge); a call on a closed document is `SESSION_CLOSED`. The
 * script's exit closes a document that is still open (`PdfBinders`).
 * zh-CN: `pdf.open` 返回的脚本可见 `PdfDocument` (3-Paper PDF 路线图 P1.3, D10, 附录 B.2): 属性 `path`, `pageCount` (打开文档时读取) 与 `isClosed`; 方法
 * `info()`, `pageSize(page)`, `text(options?)`, `outline()`, `search(keyword, options?)`, `render(page, options?)` (返回 `Image`), `renderToFile(page,
 * output?, options?)`, `images(options?)`, `extractImages(outputDir?, options?)`, `save(output?, options?)` 与契约版本 2 的方法 (附录 B.6: `forms()`,
 * `fillForm(output?, values, options?)`, `watermark(output?, options)`, `stamp(output?, options)`, `addTextLayer(output?, layers, options?)`,
 * `compress(output?, options?)`, `setInfo(output?, info)`, `setOutline(output?, items)`, `makeSearchable(output?, options?)`; 写出方法以打开时的密码对
 * 文件重新执行, D70), 各带 `xxxAsync` 形态 (D4); 以及 `close()`.
 * 文档已经打开, 因此没有方法接受 `password`. 参数由 [PdfMethods] 解析 (与 Node / Bun 桥接共用); 在已关闭的文档上调用为 `SESSION_CLOSED`. 脚本退出时
 * 关闭仍打开的文档 (`PdfBinders`).
 */
class PdfDocumentNativeObject internal constructor(
    private val scriptRuntime: ScriptRuntime,
    private val service: PdfService,
    private val methods: PdfMethods,
    internal val handle: PdfDocumentHandle,
    pageCount: Int,
) : NativeObject(), Closeable {

    init {
        RhinoUtils.initNativeObjectPrototype(this)
        defineProperty("path", handle.file.path, READONLY or PERMANENT)
        defineProperty("pageCount", pageCount, READONLY or PERMANENT)
        defineProperty("isClosed", { isClosed }, null, READONLY or PERMANENT)

        // Appendix B.2, in table order. zh-CN: 附录 B.2, 按表序.
        defineOp("info", 0..0)
        defineOp("pageSize", 1..1)
        defineOp("text", 0..1)
        defineOp("outline", 0..0)
        defineOp("search", 1..2)
        defineOp("render", 1..2) { a -> renderCall(a) }
        defineOp("renderToFile", 1..3)
        defineOp("images", 0..1)
        defineOp("extractImages", 0..2)
        defineOp("save", 0..2)
        // Appendix B.6 (contract version 2, P6.9; D70: the write methods run on the file with the opening password).
        // zh-CN: 附录 B.6 (契约版本 2, P6.9; D70: 写出方法以打开时的密码对文件重新执行).
        defineOp("forms", 0..0)
        defineOp("fillForm", 1..3)
        defineOp("watermark", 1..2)
        defineOp("stamp", 1..2)
        defineOp("addTextLayer", 1..3)
        defineOp("compress", 0..2)
        defineOp("setInfo", 1..2)
        defineOp("setOutline", 1..2)
        defineOp("makeSearchable", 0..2)
        defineFunction("close") { args ->
            ensureArgumentsIsEmpty(args) {
                close()
                UNDEFINED
            }
        }
        defineFunction("toString") { describe() }
    }

    override fun getClassName(): String = "PdfDocument"

    val path: String
        get() = handle.file.path

    val isClosed: Boolean
        get() = handle.isClosed

    fun describe(): String = "PdfDocument { path: $path${if (isClosed) ", closed" else ""} }"

    /** Closes the document in the plugin; idempotent. zh-CN: 在插件中关闭文档; 幂等. */
    override fun close() = handle.close()

    /** `render(page, options?)`: a bitmap the script receives as `Image`. zh-CN: `render(page, options?)`: 脚本以 `Image` 接收的位图. */
    private fun renderCall(args: Array<Any?>): PdfCall {
        val options = PdfScriptArguments.render(PdfCalls.json(args.getOrNull(0)), PdfCalls.json(args.getOrNull(1)), toFile = false)
        if (options.password != null) throw PdfScriptArguments.invalid("PdfDocument.render takes no password; the document is already open")
        return PdfCall(METHOD_PREFIX + "render", PdfCalls.onProgress(args)) { _ ->
            val bitmap = handle.renderBitmap(options.request)
            PdfCalls.OnScriptThread { PdfBitmapReceiver.toImage(scriptRuntime, bitmap) }
        }
    }

    private fun tableCall(name: String, args: Array<Any?>): PdfCall {
        val onProgress = PdfCalls.onProgress(args)
        val work = methods.document(handle, name, PdfCalls.jsonArgs(args))
            ?: throw IllegalStateException("PdfDocument.$name is not in the method table")
        return PdfCall(METHOD_PREFIX + name, onProgress) { sink -> work.run(sink) }
    }

    private fun ensureOpen() {
        if (isClosed) throw PdfJsErrors.failure(PdfErrorCodes.SESSION_CLOSED, "the document is closed")
    }

    // ------------------------------------------------------------------ definition helpers

    /** Defines `name` (sync) and `nameAsync`; argument errors throw or reject as `PdfError`. zh-CN: 定义 `name` (同步) 与 `nameAsync`; 参数错误以 `PdfError` 抛出或拒绝. */
    private fun defineOp(name: String, arity: IntRange, build: (Array<Any?>) -> PdfCall = { a -> tableCall(name, a) }) {
        defineFunction(name) { args ->
            ensureArgumentsLengthInRange(args, arity) { a ->
                PdfCalls.syncOf(scriptRuntime, { service }) {
                    ensureOpen()
                    build(a)
                }
            }
        }
        defineFunction("${name}Async") { args ->
            val parsed = try {
                ensureArgumentsLengthInRange(args, arity) { a -> a }
            } catch (t: Throwable) {
                return@defineFunction PdfCalls.rejected(scriptRuntime, t)
            }
            PdfCalls.asyncOf(scriptRuntime, { service }) {
                ensureOpen()
                build(parsed)
            }
        }
    }

    private fun defineFunction(name: String, body: (Array<out Any?>) -> Any?) =
        PdfCalls.defineFunction(scriptRuntime, this, name, body)

    private companion object {
        const val METHOD_PREFIX = "PdfDocument."
    }
}
