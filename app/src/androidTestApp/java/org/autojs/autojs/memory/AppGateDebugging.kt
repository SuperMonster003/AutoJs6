package org.autojs.autojs.memory

import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugStartRequest
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.execution.ExecutionConfig
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * The debugger of gate scenario S18 in the app flavor ([GateDebugging], docs/inrt-slim/ROADMAP.md P6.19): the debug core,
 * one lease and one launch request per run, inspected by [GateDebugFrontend]. Created by [GateDebugging.create].
 * zh-CN: app 风味中门禁场景 S18 的调试器 ([GateDebugging], docs/inrt-slim/ROADMAP.md P6.19): 调试核心, 每次运行一个租约与一个 launch 请求, 由
 * [GateDebugFrontend] 检查. 由 [GateDebugging.create] 创建.
 */
class AppGateDebugging : GateDebugging {

    private val frontend = GateDebugFrontend()

    @Volatile
    private var lease: AutoCloseable? = null

    @Volatile
    private var request: DebugStartRequest? = null

    override fun prepare(config: ExecutionConfig) {
        val core = DebugCore.instance
        lease = core.enableDebugging()
        val request = core.launchRequest(frontend, DebugAttachOptions())
        this.request = request
        config.debugRequest = request
    }

    override fun attach(): Boolean {
        val session = request?.session ?: return false
        frontend.session.set(session)
        session.configurationDone()
        return true
    }

    override fun end(normal: Boolean, stats: MutableMap<String, Any>) {
        lease?.close()
        lease = null
        val core = DebugCore.instance
        stats["debugTargetsLeft"] = core.targets().size.toDouble()
        stats["debugEnabled"] = if (core.isEnabled) 1.0 else 0.0
        stats["debugUiThreadPaused"] = if (DebugCore.isUiThreadPaused) 1.0 else 0.0
        stats["debugInspectFailures"] = frontend.failures.get().toDouble()
        val stops = frontend.stops.get()
        stats["debugStops"] = stops.toDouble()
        stats["debugMissedStops"] = if (normal) maxOf(0, DEBUG_STOPS - stops).toDouble() else 0.0
    }

    override fun close() {
        lease?.let { runCatching { it.close() } }
        lease = null
    }

    /**
     * The frontend of S18: inspects each stop on the stopped thread (frames, scopes, variables, an evaluation) and resumes it.
     * zh-CN: S18 的前端: 在停下的线程上检查每次停下 (帧, 作用域, 变量, 一次求值) 后继续.
     */
    class GateDebugFrontend : DebugFrontend {
        override val label = "memory-gate"
        val session = AtomicReference<DebugSession>()
        val stops = AtomicInteger()
        val failures = AtomicInteger()

        override fun onEvent(event: DebugEvent) {
            if (event !is DebugEvent.Stopped) return
            val session = session.get() ?: return
            stops.incrementAndGet()
            try {
                val frame = session.stackFrames(event.threadId, 0, 1).frames.first()
                session.scopes(frame.id).forEach { session.variables(it.variablesReference) }
                session.evaluate("typeof total", frame.id, EvaluateContext.WATCH)
            } catch (e: Exception) {
                failures.incrementAndGet()
            } finally {
                runCatching { session.resume() }
            }
        }
    }

    private companion object {
        /** The debugger statements S18 passes in normal mode: four on the script thread, one on its worker. */
        const val DEBUG_STOPS = 5
    }

}
