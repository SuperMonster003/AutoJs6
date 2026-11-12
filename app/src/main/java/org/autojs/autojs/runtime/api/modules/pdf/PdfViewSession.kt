package org.autojs.autojs.runtime.api.modules.pdf

import org.autojs.autojs.core.eventloop.EventEmitter
import org.autojs.autojs.core.plugin.pdf.PdfViewerClient
import org.autojs.autojs.core.plugin.pdf.PdfViewerSink
import org.autojs.autojs.runtime.ScriptBridges
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfScriptValues
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.mozilla.javascript.Callable
import java.util.concurrent.atomic.AtomicReference

/**
 * The script-visible `PdfViewSession` of `pdf.view` (3-Paper PDF roadmap P1.3, D21, D23, appendix B.3): events `page`
 * (`{ page, pageCount }`) and `close` (`{ reason }`, the last event), methods `goTo(page)`, `state()` (`{ page,
 * pageCount, zoom, token, visible }`) and `close({ finish })`, and the properties `path`, `page`, `pageCount`,
 * `isClosed` and `reason`. `close()` only disconnects the events and leaves the viewer to the user; `close({ finish:
 * true })` finishes the viewer Activity too (D23). Events reach the script thread through the shared dispatcher, which
 * keeps the script alive while the session is open (the `epub` reader precedent); the script's exit ends the session
 * silently (`reason` `script-exit`, no `close` event) and leaves the viewer open.
 * zh-CN: `pdf.view` 返回的脚本可见 `PdfViewSession` (3-Paper PDF 路线图 P1.3, D21, D23, 附录 B.3): 事件 `page` (`{ page, pageCount }`) 与 `close`
 * (`{ reason }`, 最后一个事件), 方法 `goTo(page)`, `state()` (`{ page, pageCount, zoom, token, visible }`) 与 `close({ finish })`, 属性 `path`, `page`,
 * `pageCount`, `isClosed` 与 `reason`. `close()` 只断开事件, 查看器留给用户; `close({ finish: true })` 同时结束查看器 Activity (D23). 事件经共享分发器
 * 送到脚本线程, 会话打开期间分发器让脚本保持运行 (沿用 `epub` 阅读器的做法); 脚本退出时静默结束会话 (`reason` 为 `script-exit`, 不发 `close` 事件),
 * 查看器保持打开.
 */
class PdfViewSession internal constructor(
    private val dispatcher: ScriptAsyncDispatcher,
    bridges: ScriptBridges,
    val path: String,
    private val scriptRuntime: ScriptRuntime,
    private val onTerminal: (PdfViewSession) -> Unit = {},
) : EventEmitter(bridges), PdfViewerSink {

    private val client = AtomicReference<PdfViewerClient?>()
    private val lock = Any()

    @Volatile
    private var currentPage = 0

    @Volatile
    private var currentPageCount = 0

    @Volatile
    private var closeReason: String? = null

    /** The page the viewer last reported (1-based; 0 before the first `page` event). zh-CN: 查看器最近报告的页码 (从 1 开始; 首个 `page` 事件前为 0). */
    val page: Int
        get() = currentPage

    val pageCount: Int
        get() = currentPageCount

    @get:JvmName("getIsClosed")
    val isClosed: Boolean
        get() = dispatcher.isTerminal

    /** Why the session ended (`closed`, `replaced`, `timeout`, `finished`, `host`, `error`, `script-exit`); null while open. zh-CN: 会话结束的原因; 打开期间为 null. */
    val reason: String?
        get() = closeReason

    override fun on(eventName: String, listener: Callable): PdfViewSession {
        super.on(eventName, listener)
        return this
    }

    override fun once(eventName: String, listener: Callable): PdfViewSession {
        super.once(eventName, listener)
        return this
    }

    /** Turns the viewer to [page] (1-based). zh-CN: 让查看器翻到 [page] (从 1 开始). */
    fun goTo(page: Any?): PdfViewSession = guarded {
        val number = PdfScriptArguments.page(PdfCalls.json(page), "page")
        bound().goTo(number)
        this
    }

    /** The viewer's current state, read from the plugin. zh-CN: 从插件读取的查看器当前状态. */
    fun state(): Any? = guarded {
        PdfCalls.toJs(scriptRuntime, PdfScriptValues.viewState(bound().state()))
    }

    /**
     * Ends the session: `close()` disconnects the events, `close({ finish: true })` finishes the viewer too (D23). The
     * `close` event follows with `reason` `host` or `finished`; closing a closed session does nothing.
     * zh-CN: 结束会话: `close()` 断开事件, `close({ finish: true })` 同时结束查看器 (D23). 随后发出 `close` 事件, `reason` 为 `host` 或 `finished`;
     * 关闭已关闭的会话不做任何事.
     */
    @JvmOverloads
    fun close(options: Any? = null): PdfViewSession = guarded {
        val request = PdfScriptArguments.close(PdfCalls.json(options))
        client.get()?.close(request.finish)
        this
    }

    override fun toString(): String = buildString {
        append("PdfViewSession { path: ").append(path)
        append(", page: ").append(currentPage).append(", pageCount: ").append(currentPageCount)
        closeReason?.let { append(", reason: ").append(it) }
        append(" }")
    }

    // ------------------------------------------------------------------ viewer events (any thread)

    override fun onPage(page: Int, pageCount: Int) {
        if (dispatcher.isTerminal) return
        currentPage = page
        currentPageCount = pageCount
        val payload = linkedMapOf<String, Any?>(FIELD_PAGE to page, FIELD_PAGE_COUNT to pageCount)
        runCatching { dispatcher.dispatchValues(arrayOf(payload)) { values -> emit(EVENT_PAGE, values[0]) } }
    }

    override fun onClosed(reason: String) {
        synchronized(lock) {
            if (dispatcher.isTerminal) return
            closeReason = reason
            client.set(null)
            try {
                dispatcher.terminalValues(arrayOf(linkedMapOf<String, Any?>(FIELD_REASON to reason))) { values ->
                    try {
                        emit(EVENT_CLOSE, values[0])
                    } finally {
                        notifyTerminal()
                    }
                }
            } catch (_: Throwable) {
                // The script is gone: end without the event. zh-CN: 脚本已不在: 不发事件直接结束.
                dispatcher.cancelSilently(::notifyTerminal)
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle (the module only)

    /** Binds the opened viewer; false when the session already ended. zh-CN: 绑定已打开的查看器; 会话已结束时为 false. */
    internal fun attach(viewer: PdfViewerClient): Boolean = synchronized(lock) {
        if (dispatcher.isTerminal || viewer.isClosed) return false
        client.set(viewer)
        true
    }

    /** The script exits, or the viewer never opened: ends without a `close` event. zh-CN: 脚本退出或查看器未打开: 不发 `close` 事件直接结束. */
    internal fun cancelSilently(reason: String = REASON_SCRIPT_EXIT): Boolean = synchronized(lock) {
        if (!dispatcher.cancelSilently(::notifyTerminal)) return false
        closeReason = closeReason ?: reason
        client.set(null)
        true
    }

    private fun bound(): PdfViewerClient =
        client.get() ?: throw PdfJsErrors.failure(PdfErrorCodes.SESSION_CLOSED, "the viewer session is closed")

    private fun notifyTerminal() {
        runCatching { onTerminal(this) }
    }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        PdfJsErrors.throwInto(scriptRuntime, t)
    }

    companion object {
        const val EVENT_PAGE = "page"
        const val EVENT_CLOSE = "close"
        const val FIELD_PAGE = "page"
        const val FIELD_PAGE_COUNT = "pageCount"
        const val FIELD_REASON = "reason"

        /** The script exited while the session was open (no `close` event). zh-CN: 会话打开期间脚本退出 (不发 `close` 事件). */
        const val REASON_SCRIPT_EXIT = "script-exit"

        /** The viewer failed to open; `view` threw instead (no `close` event). zh-CN: 查看器未能打开; `view` 改为抛出 (不发 `close` 事件). */
        const val REASON_OPEN_FAILED = "open-failed"
    }
}
