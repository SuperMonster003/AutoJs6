package org.autojs.autojs.core.debug

import android.os.Looper
import org.autojs.autojs.core.looper.TimerThread
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.rhino.AutoJsContext
import org.mozilla.javascript.Context
import org.mozilla.javascript.debug.Debugger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The process-wide entry of debugging (3-Probe Debugger ROADMAP P1.1): the debuggable executions ([DebugTarget]) and their
 * frontends. Debugging is on while a lease of [enableDebugging] is open: then each Rhino execution that starts gets a target,
 * until its engine ends (T32). With no lease, nothing is registered with [ScriptEngineService] and no Context carries a
 * debugger of this core.
 * zh-CN: 进程级的调试入口 (3-Probe Debugger ROADMAP P1.1): 可调试的执行 ([DebugTarget]) 及其前端. 存在未关闭的 [enableDebugging] 租约时调试开启:
 * 此后开始的每个 Rhino 执行得到一个目标, 直到其引擎结束 (T32). 没有租约时, 不向 [ScriptEngineService] 登记任何东西, 也没有 Context 挂本核心的调试器.
 */
class DebugCore internal constructor(private val host: DebugHost) {

    private val targets = ConcurrentHashMap<Int, DebugTarget>()
    private val listeners = CopyOnWriteArrayList<DebugCoreListener>()
    private val leaseLock = Any()
    private var leases = 0

    @Volatile
    var isEnabled = false
        private set

    private val executionListener = ExecutionListener()

    /**
     * Turns debugging on until the returned lease is closed; [listener] learns about targets meanwhile. Executions that
     * started before stay without a target.
     * zh-CN: 开启调试, 直到返回的租约被关闭; 期间 [listener] 获知目标的登记与注销. 在此之前已开始的执行没有目标.
     */
    fun enableDebugging(listener: DebugCoreListener? = null): AutoCloseable {
        synchronized(leaseLock) {
            if (leases++ == 0) {
                host.addExecutionListener(executionListener)
                isEnabled = true
            }
        }
        listener?.let { listeners += it }
        val closed = AtomicBoolean()
        return AutoCloseable {
            if (!closed.compareAndSet(false, true)) return@AutoCloseable
            listener?.let { listeners -= it }
            releaseLease()
        }
    }

    fun targets(): List<DebugTarget> = targets.values.concurrentSnapshot().sortedBy { it.executionId }

    fun target(executionId: Int): DebugTarget? = targets[executionId]

    /** [DebugTarget.attach] for the execution [executionId]. zh-CN: 对执行 [executionId] 调用 [DebugTarget.attach]. */
    fun attach(executionId: Int, frontend: DebugFrontend, stopAllThreads: Boolean = true): DebugSession =
        (targets[executionId] ?: throw DebugException(DebugError.NO_SUCH_TARGET)).attach(frontend, stopAllThreads)

    internal fun register(target: DebugTarget) {
        targets.put(target.executionId, target)?.takeIf { it !== target }?.let { unregister(it) }
        listeners.forEach { it.onTargetRegistered(target) }
    }

    internal fun unregister(target: DebugTarget) {
        val removed = targets.remove(target.executionId, target)
        target.close()
        if (removed) listeners.forEach { it.onTargetUnregistered(target) }
    }

    // The last lease closes the targets: their Contexts drop the debugger at the next binding and build no frames meanwhile.
    // zh-CN: 最后一个租约关闭时结束全部目标: 其 Context 在下次绑定时卸下调试器, 期间不再构造帧.
    private fun releaseLease() {
        synchronized(leaseLock) {
            if (--leases > 0) return
            isEnabled = false
            host.removeExecutionListener(executionListener)
        }
        targets.values.concurrentSnapshot().forEach { unregister(it) }
    }

    private fun roles(engineThread: Thread): (Thread) -> DebugThreadRole {
        val mainThread = runCatching { Looper.getMainLooper()?.thread }.getOrNull()
        return { thread ->
            when {
                thread === mainThread -> DebugThreadRole.UI
                thread === engineThread -> DebugThreadRole.MAIN
                thread is TimerThread -> DebugThreadRole.WORKER
                else -> DebugThreadRole.OTHER
            }
        }
    }

    private inner class ExecutionListener : ScriptExecutionListener {

        // Runs on the thread of the engine (the main thread for a UI script) before the main script.
        // zh-CN: 在引擎线程 (UI 脚本为主线程) 上于主脚本之前运行.
        override fun onStart(execution: ScriptExecution) {
            if (!isEnabled) return
            val engine = execution.engine as? RhinoJavaScriptEngine ?: return
            if (engine.debugTarget != null || engine.isDestroyed) return
            val target = DebugTarget(
                core = this@DebugCore,
                executionId = execution.id,
                sourceName = execution.source.fullPath,
                roleOf = roles(Thread.currentThread()),
            )
            register(target)
            engine.debugTarget = target
            val cx = Context.getCurrentContext()
            if (cx != null && cx === engine.context) target.install(cx)
        }

        override fun onSuccess(execution: ScriptExecution, result: Any?) = Unit

        override fun onException(execution: ScriptExecution, e: Throwable) {
            (execution.engine as? RhinoJavaScriptEngine)?.debugTarget?.exitError = e
        }

    }

    companion object {

        /** The core of this process. zh-CN: 本进程的调试核心. */
        @JvmStatic
        val instance: DebugCore by lazy { DebugCore(ScriptEngineServiceHost) }

        // The hooks below are called by the engine and the Context on every binding; with debugging off they read one field.
        // zh-CN: 以下钩子在每次绑定时由引擎与 Context 调用; 调试关闭时只读一个字段.

        /** [engine] was bound to [cx], a Context of the current thread. zh-CN: [engine] 绑定到当前线程的 Context [cx]. */
        internal fun onBindingInstalled(engine: RhinoJavaScriptEngine, cx: Context) {
            val target = engine.debugTarget
            if (target != null) target.install(cx) else clearDebugger(cx)
        }

        /** No engine is bound to [cx] any more. zh-CN: [cx] 已不绑定任何引擎. */
        internal fun onBindingCleared(cx: Context) = clearDebugger(cx)

        /** The top call that [engine] owned for a while ended on [thread], which runs no engine now (Q36). zh-CN: [engine] 临时持有的顶层调用在 [thread] 上结束, 该线程已不运行任何引擎 (Q36). */
        internal fun onThreadLeft(engine: RhinoJavaScriptEngine, thread: Thread) {
            engine.debugTarget?.threadLeft(thread)
        }

        /** [cx] is no longer entered on its thread. zh-CN: [cx] 已在其线程上退出. */
        internal fun onContextReleased(cx: Context) {
            val autoJs = cx as? AutoJsContext ?: return
            autoJs.rhinoJavaScriptEngine?.debugTarget?.threadLeft(autoJs.thread)
        }

        /**
         * The microtask checkpoint of [cx] found [reason] rejected with no handler (P1.4): the exception breakpoints of a
         * debugged execution may stop for it (fallback of T55). Only called for unhandled rejections.
         * zh-CN: [cx] 的微任务检查点发现 [reason] 被拒绝且无人处理 (P1.4): 被调试执行的异常断点可能为此停下 (T55 的兜底). 只在有未处理的拒绝时调用.
         */
        internal fun onUnhandledRejection(cx: Context, reason: Any?) {
            val debugger = cx.debugger as? ForwardingDebugger ?: return
            if (debugger.target.session == null) return
            val thread = cx.debuggerContextData as? DebugThread ?: return
            debugger.target.onUnhandledRejection(cx, thread, reason)
        }

        /** [engine] ended: its target ends (T32). zh-CN: [engine] 已结束: 其目标随之结束 (T32). */
        internal fun onEngineDestroyed(engine: RhinoJavaScriptEngine) {
            val target = engine.debugTarget ?: return
            engine.debugTarget = null
            target.core?.unregister(target) ?: target.close()
        }

        private fun clearDebugger(cx: Context) {
            val debugger: Debugger? = cx.debugger
            if (debugger is ForwardingDebugger) cx.setDebugger(null, null)
        }

    }

}

/** Where the core learns about executions (a fake one in JVM tests). zh-CN: 核心获知执行的来源 (JVM 测试中为替身). */
interface DebugHost {

    fun addExecutionListener(listener: ScriptExecutionListener)

    fun removeExecutionListener(listener: ScriptExecutionListener)

}

internal object ScriptEngineServiceHost : DebugHost {

    override fun addExecutionListener(listener: ScriptExecutionListener) {
        ScriptEngineService.getInstance().registerGlobalScriptExecutionListener(listener)
    }

    override fun removeExecutionListener(listener: ScriptExecutionListener) {
        ScriptEngineService.getInstance().unregisterGlobalScriptExecutionListener(listener)
    }

}
