package org.autojs.autojs.core.debug

import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.runtime.api.modules.debugging.Debugging
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.mozilla.javascript.Context
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.BooleanSupplier

/**
 * The debug core behind [DebugHooks] (docs/inrt-slim/ROADMAP.md P6.19, D48), registered by the app flavor at start-up
 * (`FlavorRegistrations`). The targets and requests the shared code hands back are the core's own ([DebugTarget],
 * [DebugStartRequest]); each hook forwards to the same code the engine and the Context called before the hooks.
 * zh-CN: [DebugHooks] 背后的调试核心 (docs/inrt-slim/ROADMAP.md P6.19, D48), 由 app 风味在启动时注册 (`FlavorRegistrations`). 共用代码交回的目标与请求
 * 都是核心自己的 ([DebugTarget], [DebugStartRequest]); 每个钩子都转给加入钩子之前引擎与 Context 所调用的同一段代码.
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
internal object DebugCoreHooks : DebugHooks.Delegate {

    override fun startExecution(execution: ScriptExecution, request: ScriptDebugRequest, start: BooleanSupplier, notStarted: Runnable): Boolean =
        DebugCore.startExecution(execution, request as DebugStartRequest, start, notStarted)

    override fun markChild(parent: ScriptDebugTarget, config: ExecutionConfig): ExecutionConfig = DebugCore.markChild(parent as DebugTarget, config)

    override fun markExternalChild(parentKey: String?, config: ExecutionConfig): ExecutionConfig = DebugCore.markExternalChild(parentKey, config)

    override fun install(target: ScriptDebugTarget, cx: Context) = (target as DebugTarget).install(cx)

    override fun onBindingCleared(cx: Context) = DebugCore.onBindingCleared(cx)

    override fun threadLeft(target: ScriptDebugTarget, thread: Thread) = (target as DebugTarget).threadLeft(thread)

    override fun targetEnded(target: ScriptDebugTarget) = DebugCore.onTargetEnded(target as DebugTarget)

    override fun onUnhandledRejection(cx: Context, reason: Any?) = DebugCore.onUnhandledRejection(cx, reason)

    override fun observeInstructions(cx: Context) = DebugEvalGuard.observe(cx)

    override fun consoleOutput(target: ScriptDebugTarget, level: Int, text: CharSequence) = (target as DebugTarget).consoleOutput(level, text)

    override fun debuggee(target: ScriptDebugTarget): ScriptDebuggee? = (target as DebugTarget).takeUnless { it.isClosed }?.let(::DebuggingTarget)

    override val isUiThreadPaused: Boolean
        get() = DebugCore.isUiThreadPaused

}

/**
 * What the `debugging` module of a script reads from [target], the target of its own execution (3-Probe Debugger P2.5,
 * appendix C, T21): it never controls the target. Moved out of [Debugging] by docs/inrt-slim/ROADMAP.md P6.19.
 * zh-CN: 脚本的 `debugging` 模块从 [target] (其自身执行的目标) 读取的内容 (3-Probe Debugger P2.5, 附录 C, T21): 从不控制目标. 由
 * docs/inrt-slim/ROADMAP.md P6.19 从 [Debugging] 移出.
 */
internal class DebuggingTarget(private val target: DebugTarget) : ScriptDebuggee {

    override val isAttached: Boolean
        get() = target.session != null

    // Waits for the configuration of a frontend (DAP `configurationDone`, so that its breakpoints are set before the script
    // goes on; T125) or the end of the target.
    // zh-CN: 等待前端结束配置 (DAP `configurationDone`, 以便脚本继续之前断点已设好; T125) 或目标结束.
    override fun waitForAttach(timeout: Long?): Boolean {
        if (isReady()) return true
        val ready = CountDownLatch(1)
        val configured = object : DebugControlListener {
            override fun onConfigured(target: DebugTarget, session: DebugSession) = ready.countDown()
        }
        val exited = DebugEventListener { if (it is DebugEvent.TargetExited) ready.countDown() }
        target.addControlListener(configured)
        target.addListener(exited)
        try {
            if (!isReady() && !target.isClosed) await(ready, timeout)
            return !target.isClosed && target.session != null
        } finally {
            target.removeListener(exited)
            target.removeControlListener(configured)
        }
    }

    override fun breakpoint(cx: Context) {
        if (target.session == null) return
        val thread = (cx.debuggerContextData as? DebugThread)?.takeIf { it.target === target } ?: return
        val frame = thread.frames.lastOrNull() ?: return
        target.onDebuggerStatement(thread, frame)
    }

    // Called on the thread of the event (the stopped script thread, or the thread of the frontend's request).
    // zh-CN: 在事件所在线程上调用 (停下的脚本线程, 或前端请求所在线程).
    override fun watch(sink: (event: String, values: Map<String, Any?>?) -> Unit): AutoCloseable {
        val events = DebugEventListener { event ->
            when (event) {
                is DebugEvent.Stopped -> sink(Debugging.EVENT_PAUSE, mapOf("reason" to reasonOf(event), "threadName" to threadNameOf(event)))
                is DebugEvent.Continued -> sink(Debugging.EVENT_RESUME, null)
                else -> Unit
            }
        }
        val control = object : DebugControlListener {
            override fun onAttached(target: DebugTarget, session: DebugSession) = sink(Debugging.EVENT_ATTACH, mapOf("frontend" to frontendOf(session)))

            override fun onDetached(target: DebugTarget, session: DebugSession) = sink(Debugging.EVENT_DETACH, null)
        }
        target.addListener(events)
        target.addControlListener(control)
        return AutoCloseable {
            target.removeListener(events)
            target.removeControlListener(control)
        }
    }

    private fun isReady() = target.session?.isConfigured == true

    private fun await(latch: CountDownLatch, timeout: Long?) {
        try {
            if (timeout == null) latch.await() else latch.await(timeout, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            throw ScriptInterruptedException(e)
        }
    }

    companion object {

        /** `info.frontend` of the event `attach`. zh-CN: `attach` 事件的 `info.frontend`. */
        fun frontendOf(session: DebugSession): String =
            if (session.frontend.label == DebugFrontend.EDITOR_LABEL) Debugging.FRONTEND_EDITOR else Debugging.FRONTEND_REMOTE

        /** `e.reason` of the event `pause`: the stop reason key of the contract (T126). zh-CN: `pause` 事件的 `e.reason`: 契约中的停下原因键 (T126). */
        fun reasonOf(event: DebugEvent.Stopped): String = event.reason.name.lowercase(Locale.ROOT)

        // The event goes out on the stopped thread itself. zh-CN: 事件在停下的线程自身上送出.
        private fun threadNameOf(event: DebugEvent.Stopped): String {
            val current = Context.getCurrentContext()?.debuggerContextData as? DebugThread
            return current?.takeIf { it.id == event.threadId }?.name ?: Thread.currentThread().name
        }

    }

}
