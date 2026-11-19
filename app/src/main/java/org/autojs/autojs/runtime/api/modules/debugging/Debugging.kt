package org.autojs.autojs.runtime.api.modules.debugging

import org.autojs.autojs.AbstractAutoJs
import org.autojs.autojs.core.debug.DebugControlListener
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugEventListener
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugTarget
import org.autojs.autojs.core.debug.DebugThread
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptArgs
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.ScriptMessages
import org.autojs.autojs.runtime.api.modules.bootstrap.BootstrapCalls
import org.autojs.autojs.runtime.api.modules.util.UtilValues
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.runtime.resource.RuntimeResourceScope
import org.autojs.autojs.util.RhinoUtils
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.Undefined
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What a script knows about the debugger of its own execution (3-Probe Debugger roadmap P2.5, appendix C, T21): whether
 * a frontend (the editor or a remote one through the plugin) is attached, waiting for one, a breakpoint in code, and the
 * events `attach` / `detach` / `pause` / `resume`. It reads the target of the debug core and never controls it: a script
 * cannot read breakpoints or variables, or step its own session.
 *
 * Without a target (debugging was off when the script started, the plugin is not installed, a packaged app, D14) the
 * script is never attached: `waitForAttach` returns false when its timeout ends (at once without a timeout), `breakpoint`
 * does nothing and the listeners never run.
 *
 * zh-CN: 脚本对自身执行的调试器所知的信息 (3-Probe Debugger 路线图 P2.5, 附录 C, T21): 是否有前端 (编辑器, 或经插件的远程前端) 附加, 等待附加,
 * 代码中的断点, 以及 `attach` / `detach` / `pause` / `resume` 事件. 只读取调试核心的目标, 从不控制它: 脚本不能读取断点或变量, 也不能单步自己的会话.
 *
 * 没有目标时 (脚本开始时调试未开启, 未安装插件, 打包应用, D14) 脚本永远不会被附加: `waitForAttach` 在超时结束时返回 false (未给超时则立即返回),
 * `breakpoint` 无操作, 监听器不会被调用.
 */
class Debugging internal constructor(private val scriptRuntime: ScriptRuntime) {

    private val listeners = CopyOnWriteArrayList<Listener>()

    private val hookLock = Any()

    // The target the listeners of the script are hooked on, guarded by hookLock. zh-CN: 脚本的监听器挂接到的目标, 由 hookLock 保护.
    private var hooked: DebugTarget? = null
    private var hookRegistration: RuntimeResourceScope.Registration? = null

    // Called on the thread of the event (the stopped script thread, or the thread of the frontend's request); the listeners
    // of the script run later on the thread that added them (appendix C).
    // zh-CN: 在事件所在线程上调用 (停下的脚本线程, 或前端请求所在线程); 脚本的监听器稍后在添加它们的线程上运行 (附录 C).
    private val events = DebugEventListener { event ->
        when (event) {
            is DebugEvent.Stopped -> deliver(EVENT_PAUSE, mapOf("reason" to reasonOf(event), "threadName" to threadNameOf(event)))
            is DebugEvent.Continued -> deliver(EVENT_RESUME, null)
            else -> Unit
        }
    }

    private val control = object : DebugControlListener {
        override fun onAttached(target: DebugTarget, session: DebugSession) = deliver(EVENT_ATTACH, mapOf("frontend" to frontendOf(session)))

        override fun onDetached(target: DebugTarget, session: DebugSession) = deliver(EVENT_DETACH, null)
    }

    fun isAttached(): Boolean = target()?.session != null

    /**
     * Waits until a frontend has attached and ended its configuration (DAP `configurationDone`, so that its breakpoints are
     * set before the script goes on; T125), at most [timeout] milliseconds (null: no limit). When the time ends, whether a
     * frontend is attached. Without a target: false when [timeout] ends, at once without one.
     * zh-CN: 等待前端附加并结束配置 (DAP `configurationDone`, 以便脚本继续之前断点已设好; T125), 最多 [timeout] 毫秒 (null 为不限). 时间到时返回是否有前端附加.
     * 没有目标时: [timeout] 结束时返回 false, 未给超时则立即返回 false.
     */
    fun waitForAttach(timeout: Long?): Boolean {
        if (timeout != null && timeout < 0) {
            throw UtilValues.rangeError(FUNCTION_WAIT_FOR_ATTACH, ScriptMessages.argumentType("timeout", "number not less than 0", UtilValues.quote(timeout)))
        }
        val target = target() ?: return waitWithoutTarget(timeout)
        if (isReady(target)) return true
        val ready = CountDownLatch(1)
        val configured = object : DebugControlListener {
            override fun onConfigured(target: DebugTarget, session: DebugSession) = ready.countDown()
        }
        val exited = DebugEventListener { if (it is DebugEvent.TargetExited) ready.countDown() }
        target.addControlListener(configured)
        target.addListener(exited)
        try {
            if (!isReady(target) && !target.isClosed) await(ready, timeout)
            return !target.isClosed && target.session != null
        } finally {
            target.removeListener(exited)
            target.removeControlListener(configured)
        }
    }

    /**
     * Stops here like a `debugger` statement while a frontend is attached (the reason is `debugger_statement`); does nothing
     * otherwise.
     * zh-CN: 有前端附加时像 `debugger` 语句一样在此停下 (原因为 `debugger_statement`); 否则无操作.
     */
    fun breakpoint(cx: Context) {
        val target = target() ?: return
        if (target.session == null) return
        val thread = (cx.debuggerContextData as? DebugThread)?.takeIf { it.target === target } ?: return
        val frame = thread.frames.lastOrNull() ?: return
        target.onDebuggerStatement(thread, frame)
    }

    fun on(event: Any?, listener: Any?): Any = listen(FUNCTION_ON, event, listener, once = false)

    fun once(event: Any?, listener: Any?): Any = listen(FUNCTION_ONCE, event, listener, once = true)

    /**
     * `off()` removes every listener of this script, `off(event)` those of [first], `off(listener)` / `off(event, listener)`
     * those calling that function.
     * zh-CN: `off()` 移除本脚本的全部监听, `off(event)` 移除该事件的, `off(listener)` / `off(event, listener)` 移除调用该函数的.
     */
    fun off(first: Any?, second: Any?) {
        var event: String? = null
        var function: Function? = null
        when {
            ScriptArgs.isNullish(first) -> Unit
            first is Function -> function = first
            else -> event = eventName(FUNCTION_OFF, first)
        }
        if (!ScriptArgs.isNullish(second)) {
            if (function != null) throw UtilValues.typeError(FUNCTION_OFF, ScriptMessages.argumentType("listener", "undefined", ScriptArgs.describe(second)))
            function = second as? Function ?: throw UtilValues.typeError(FUNCTION_OFF, "listener", "function", second)
        }
        listeners.filter { (event == null || it.event == event) && (function == null || it.function === function) }.forEach { close(it) }
    }

    // The target of this execution; null without one, and always in a packaged app (D14).
    // zh-CN: 本执行的目标; 没有时为 null, 打包应用中始终为 null (D14).
    private fun target(): DebugTarget? {
        if (AbstractAutoJs.isInrt) return null
        val engine = runCatching { scriptRuntime.engines.myEngine() }.getOrNull() as? RhinoJavaScriptEngine ?: return null
        return engine.debugTarget?.takeUnless { it.isClosed }
    }

    private fun isReady(target: DebugTarget) = target.session?.isConfigured == true

    private fun waitWithoutTarget(timeout: Long?): Boolean {
        if (timeout == null || timeout == 0L) return false
        try {
            Thread.sleep(timeout)
        } catch (e: InterruptedException) {
            throw ScriptInterruptedException(e)
        }
        return false
    }

    private fun await(latch: CountDownLatch, timeout: Long?) {
        try {
            if (timeout == null) latch.await() else latch.await(timeout, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            throw ScriptInterruptedException(e)
        }
    }

    private fun listen(function: String, event: Any?, listener: Any?, once: Boolean): Any {
        val name = eventName(function, event)
        val callback = listener as? Function ?: throw UtilValues.typeError(function, "listener", "function", listener)
        // The listeners do not keep the script running (T124). zh-CN: 监听器不让脚本保持运行 (T124).
        val entry = Listener(name, callback, once, ScriptAsyncDispatcher(scriptRuntime, keepAlive = false))
        entry.registration = scriptRuntime.resourceScope.own(RuntimeResourceScope.Stage.EVENTS, "debugging.listener") { release(entry) }
        listeners += entry
        hook()
        return RhinoUtils.withRhinoContext(scriptRuntime) { _ ->
            val scope = scriptRuntime.topLevelScope
            BootstrapCalls.literal(
                scope,
                "event" to name,
                "off" to BootstrapCalls.method(scope, "off", 0) { _, _, _, _ ->
                    close(entry)
                    Undefined.instance
                },
            )
        }
    }

    private fun hook() {
        val target = target() ?: return
        synchronized(hookLock) {
            if (hooked != null) return
            hooked = target
            target.addListener(events)
            target.addControlListener(control)
            hookRegistration = scriptRuntime.resourceScope.own(RuntimeResourceScope.Stage.EVENTS, "debugging.target") { unhook() }
        }
    }

    private fun unhook() {
        synchronized(hookLock) {
            val target = hooked ?: return
            hooked = null
            target.removeListener(events)
            target.removeControlListener(control)
            hookRegistration?.disown()
            hookRegistration = null
        }
    }

    private fun deliver(event: String, values: Map<String, Any?>?) {
        for (entry in listeners) {
            if (entry.event != event || entry.closed.get()) continue
            entry.dispatcher.dispatchValues(if (values == null) emptyArray() else arrayOf(values)) { mapped ->
                if (entry.once) {
                    if (!close(entry)) return@dispatchValues
                } else if (entry.closed.get()) {
                    return@dispatchValues
                }
                RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                    val scope = scriptRuntime.topLevelScope
                    entry.function.call(cx, scope, scope, mapped)
                }
            }
        }
    }

    /** Removes [entry] by script request; false when it was already gone. zh-CN: 按脚本请求移除 [entry]; 已移除时为 false. */
    private fun close(entry: Listener): Boolean {
        if (!entry.closed.compareAndSet(false, true)) return false
        entry.registration?.disown()
        release(entry)
        return true
    }

    private fun release(entry: Listener) {
        entry.closed.set(true)
        listeners.remove(entry)
        entry.dispatcher.cancelSilently()
        if (listeners.isEmpty()) unhook()
    }

    private fun eventName(function: String, value: Any?): String {
        val name = ScriptArgs.string(value, function, "event")
        if (name !in EVENTS) {
            throw UtilValues.rangeError(function, ScriptMessages.argumentType("event", EVENTS.joinToString(" / ") { "\"$it\"" }, UtilValues.quote(name)))
        }
        return name
    }

    private class Listener(val event: String, val function: Function, val once: Boolean, val dispatcher: ScriptAsyncDispatcher) {
        val closed = AtomicBoolean(false)

        @Volatile
        var registration: RuntimeResourceScope.Registration? = null
    }

    companion object {

        const val EVENT_ATTACH = "attach"
        const val EVENT_DETACH = "detach"
        const val EVENT_PAUSE = "pause"
        const val EVENT_RESUME = "resume"

        val EVENTS = listOf(EVENT_ATTACH, EVENT_DETACH, EVENT_PAUSE, EVENT_RESUME)

        const val FRONTEND_EDITOR = "editor"
        const val FRONTEND_REMOTE = "remote"

        private const val FUNCTION_WAIT_FOR_ATTACH = "debugging.waitForAttach"
        private const val FUNCTION_ON = "debugging.on"
        private const val FUNCTION_ONCE = "debugging.once"
        private const val FUNCTION_OFF = "debugging.off"

        /** `info.frontend` of the event `attach`. zh-CN: `attach` 事件的 `info.frontend`. */
        fun frontendOf(session: DebugSession): String =
            if (session.frontend.label == DebugFrontend.EDITOR_LABEL) FRONTEND_EDITOR else FRONTEND_REMOTE

        /** `e.reason` of the event `pause`: the stop reason key of the contract (T126). zh-CN: `pause` 事件的 `e.reason`: 契约中的停下原因键 (T126). */
        fun reasonOf(event: DebugEvent.Stopped): String = event.reason.name.lowercase(Locale.ROOT)

        // The event goes out on the stopped thread itself. zh-CN: 事件在停下的线程自身上送出.
        private fun threadNameOf(event: DebugEvent.Stopped): String {
            val current = Context.getCurrentContext()?.debuggerContextData as? DebugThread
            return current?.takeIf { it.id == event.threadId }?.name ?: Thread.currentThread().name
        }
    }
}
