package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.core.eventloop.EventEmitter
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.xlsx.XlsxViewEvents
import org.autojs.autojs.runtime.api.xlsx.XlsxViewHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxWork
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.mozilla.javascript.Callable
import java.util.concurrent.atomic.AtomicReference

/**
 * The script-visible `SheetViewSession` (3-Tally Sheet roadmap P1.3, appendix B.5, D12): the events `select`
 * (`{ sheet, row, col, values }`) and `close` (`{ reason }`) are emitted on the script thread, `update(rows | path)`,
 * `select(row)` and `state()` talk to the viewer, and `close({ finish })` ends the session: without `finish` the viewer stays
 * open for the user and only the events stop (no `close` event); with `finish` the viewer ends and `close` follows with reason
 * `finished`. While the session is open it keeps the script alive; the script's exit detaches the viewer, which stays in front.
 * zh-CN: 脚本可见的 `SheetViewSession` (3-Tally Sheet 路线图 P1.3, 附录 B.5, D12): 事件 `select` (`{ sheet, row, col, values }`) 与 `close`
 * (`{ reason }`) 在脚本线程上发出, `update(rows | path)`, `select(row)` 与 `state()` 与查看器交互, `close({ finish })` 结束会话: 不带 `finish` 时
 * 查看器留给用户, 只停止事件 (不发 `close` 事件); 带 `finish` 时查看器结束, 随后是原因为 `finished` 的 `close` 事件. 会话打开期间脚本保持运行;
 * 脚本退出时断开查看器, 查看器留在前台.
 */
class XlsxViewSession private constructor(
    private val scriptRuntime: ScriptRuntime,
    private val dispatcher: ScriptAsyncDispatcher,
) : EventEmitter(scriptRuntime.bridges) {

    private val bound = AtomicReference<XlsxViewHandle?>()

    @Volatile
    private var ended = false

    override fun on(eventName: String, listener: Callable): XlsxViewSession {
        super.on(eventName, listener)
        return this
    }

    override fun once(eventName: String, listener: Callable): XlsxViewSession {
        super.once(eventName, listener)
        return this
    }

    /** `update(rows | path)`: replaces what the viewer shows. zh-CN: `update(rows | path)`: 替换查看器显示的内容. */
    fun update(source: Any?): XlsxViewSession = guarded {
        perform { it.call(METHOD_UPDATE, listOf(XlsxCalls.rows(source))) }
        this
    }

    /** `select(row)`: moves the selection to a 1-based row. zh-CN: `select(row)`: 把选区移到 1 基行号. */
    fun select(row: Any?): XlsxViewSession = guarded {
        perform { it.call(METHOD_SELECT, listOf(XlsxJsValues.toPlain(row))) }
        this
    }

    /** `state()`: `{ sheet, row, col, rows, cols, token, visible }`. zh-CN: `state()`: 查看器当前状态. */
    fun state(): Any? = guarded { XlsxCalls.toJs(scriptRuntime, perform { it.call(METHOD_STATE, emptyList()) }) }

    /** `close({ finish })`; idempotent. zh-CN: `close({ finish })`; 幂等. */
    @JvmOverloads
    fun close(options: Any? = null): XlsxViewSession = guarded {
        val handle = bound.get() ?: return@guarded this
        val args = if (options == null) emptyList() else listOf(XlsxJsValues.toPlain(options))
        val finish = (args.firstOrNull() as? Map<*, *>)?.get(FINISH) == true
        val work = handle.call(METHOD_CLOSE, args)
        if (!bound.compareAndSet(handle, null)) return@guarded this
        var finished = false
        try {
            XlsxCalls.block(scriptRuntime, work)
            finished = finish
        } finally {
            // Without `finish` (or when finishing failed) the viewer only detaches and sends no `close` event: the session
            // ends here. zh-CN: 不带 `finish` (或结束失败) 时查看器只断开, 不发 `close` 事件: 会话在此结束.
            if (!finished) end()
        }
        this
    }

    override fun toString(): String = "SheetViewSession { ${if (bound.get() == null) "closed" else "open"} }"

    private fun perform(block: (XlsxViewHandle) -> XlsxWork): Any? {
        val handle = bound.get() ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the viewer session is closed")
        return XlsxCalls.block(scriptRuntime, block(handle))
    }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        XlsxJsErrors.throwInto(scriptRuntime, t)
    }

    private fun emitConverted(event: String, payload: Map<String, Any?>) {
        val value = RhinoUtils.withRhinoContext(scriptRuntime) { cx -> XlsxJsValues.toJs(cx, scriptRuntime.topLevelScope, payload) }
        emit(event, value)
    }

    private fun end() {
        ended = true
        bound.set(null)
        runCatching { dispatcher.cancelSilently() }
    }

    // ------------------------------------------------------------------ transitions (Opening only)

    private fun onSelect(event: Map<String, Any?>) {
        dispatcher.dispatchValues(emptyArray()) { emitConverted(EVENT_SELECT, event) }
    }

    private fun onClose(event: Map<String, Any?>) {
        ended = true
        bound.set(null)
        try {
            dispatcher.terminalValues(emptyArray()) { emitConverted(EVENT_CLOSE, event) }
        } catch (_: Throwable) {
            runCatching { dispatcher.cancelSilently() }
        }
    }

    private fun attach(handle: XlsxViewHandle) {
        bound.set(handle)
        // The viewer may have closed while it was opening. zh-CN: 查看器可能在打开期间已关闭.
        if (ended) bound.set(null)
    }

    /**
     * The opening of a session, kept off the object exposed to Rhino (Kotlin `internal` members are JVM-public and reachable
     * through reflection): the dispatcher and the emitter are created on the script thread before the viewer starts.
     * zh-CN: 会话的打开过程, 不放在暴露给 Rhino 的对象上 (Kotlin `internal` 成员在 JVM 上是 public 且可经反射到达): 分发器与发射器在查看器启动前于脚本线程上创建.
     */
    internal class Opening(scriptRuntime: ScriptRuntime) {

        val session = XlsxViewSession(scriptRuntime, ScriptAsyncDispatcher(scriptRuntime))

        val events: XlsxViewEvents = object : XlsxViewEvents {
            override fun onSelect(event: Map<String, Any?>) = session.onSelect(event)
            override fun onClose(event: Map<String, Any?>) = session.onClose(event)
        }

        fun attach(handle: XlsxViewHandle): XlsxViewSession = session.also { it.attach(handle) }

        /** The viewer did not open: the session ends without an event. zh-CN: 查看器未能打开: 会话无事件地结束. */
        fun abandon() = session.end()
    }

    companion object {

        const val EVENT_SELECT = "select"

        const val EVENT_CLOSE = "close"

        private const val METHOD_UPDATE = "update"
        private const val METHOD_SELECT = "select"
        private const val METHOD_STATE = "state"
        private const val METHOD_CLOSE = "close"
        private const val FINISH = "finish"
    }
}
