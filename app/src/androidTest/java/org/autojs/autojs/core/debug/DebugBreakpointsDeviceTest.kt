package org.autojs.autojs.core.debug

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the breakpoint table of the debug core (3-Probe Debugger ROADMAP P1.3): a breakpoint set in a module
 * before `require` loads it moves to the next line with code and stops there, with its hit count; a log point in the main
 * script writes its text without stopping, and the code it evaluates hits no breakpoint.
 * zh-CN: 调试核心断点表的设备验收 (3-Probe Debugger ROADMAP P1.3): 在 `require` 加载模块之前下在模块里的断点, 加载后移到下一个有代码的行并按命中次数停下;
 * 主脚本里的日志点输出文本而不停下, 它求值的代码不会命中断点.
 */
class DebugBreakpointsDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val events = LinkedBlockingQueue<DebugEvent>()

        // Every event in order; await consumes events, the history keeps them. zh-CN: 按顺序记下的全部事件; await 会取走事件, 历史保留它们.
        val history: MutableList<DebugEvent> = Collections.synchronizedList(ArrayList())
        override fun onEvent(event: DebugEvent) {
            history += event
            events += event
        }

        inline fun <reified T : DebugEvent> all(): List<T> = synchronized(history) { history.filterIsInstance<T>() }

        inline fun <reified T : DebugEvent> await(timeoutMs: Long = 10_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no matching ${T::class.simpleName} within $timeoutMs ms")
                if (event is T && predicate(event)) return event
            }
        }
    }

    private class Targets : DebugCoreListener {
        val registered = LinkedBlockingQueue<DebugTarget>()
        override fun onTargetRegistered(target: DebugTarget) {
            registered += target
        }

        fun take(executionId: Int): DebugTarget {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                val target = registered.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (target.executionId == executionId) return target
            }
            throw AssertionError("execution $executionId got no target event")
        }
    }

    private class Run(val execution: ScriptExecution, val done: CountDownLatch, val failure: AtomicReference<Throwable>) {

        fun <T> awaitProperty(key: String): T {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                @Suppress("UNCHECKED_CAST")
                ((execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(key) as T?)?.let { return it }
                failure.get()?.let { throw AssertionError("script failed before $key", it) }
                Thread.sleep(20)
            }
            throw AssertionError("script did not publish $key")
        }

        fun finish() {
            assertTrue("script did not end", done.await(10, TimeUnit.SECONDS))
            failure.get()?.let { throw AssertionError("script failed", it) }
        }

        fun stop() {
            (execution.engine as? RhinoJavaScriptEngine)?.takeIf { !it.isDestroyed }?.forceStop()
        }
    }

    private fun start(name: String, script: String): Run {
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                failure.set(e)
                done.countDown()
            }
        }
        val execution = AutoJs.instance.scriptEngineService.execute(StringScriptSource(name, script), listener, ExecutionConfig())
        return Run(execution, done, failure)
    }

    @Test
    fun aModuleBreakpointSetBeforeRequireStopsAndLogPointsDoNotStop() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "p13-debug").apply { mkdirs() }
        val module = File(dir, "p13-mod.js").apply { writeText(MODULE) }
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start("p13-require", MAIN.replace("@MODULE@", module.absolutePath))
        try {
            val target = targets.take(run.execution.id)
            val gate = run.awaitProperty<CountDownLatch>("p13.gate")
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            val moduleName = DebugSourceNames.normalize(module.absolutePath)
            val pending = session.setBreakpoints(module.absolutePath, listOf(BreakpointRequest(3, hitCondition = "== 2"))).single()
            assertEquals(BreakpointProblem.PENDING, pending.problem)
            val log = session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(7, logMessage = "n = {n}, twice = {twice(n)}, tag = {tag}"))).single()
            assertTrue("the log point was not verified", log.verified)
            gate.countDown()

            val moved = try {
                frontend.await<DebugEvent.BreakpointChanged> { it.breakpoint.id == pending.id }.breakpoint
            } catch (e: AssertionError) {
                throw AssertionError("${e.message}; expected $moduleName, loaded ${target.loadedSources}", e)
            }
            assertEquals(moduleName, moved.sourceName)
            assertTrue("the breakpoint was not verified: $moved", moved.verified)
            assertEquals(4, moved.line)
            val stopped = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.BREAKPOINT, stopped.reason)
            assertEquals(moduleName, stopped.sourceName)
            assertEquals(4, stopped.line)
            assertEquals(listOf(pending.id), stopped.hitBreakpointIds)
            val stack = session.stackTrace(stopped.threadId)
            assertEquals("twice", stack.first().functionName)
            assertEquals(7, stack.first { it.sourceName == target.sourceName }.line)
            assertTrue(moduleName in target.loadedSources)
            Log.i(TAG, "PASS module-breakpoint line=${stopped.line}")
            session.resume()
            run.finish()

            val outputs = frontend.all<DebugEvent.Output>().filter { it.category == OutputCategory.LOGPOINT }
            assertEquals((1..3).map { "n = $it, twice = ${it * 2}, tag = p13" }, outputs.map { it.text })
            assertTrue(outputs.all { it.sourceName == target.sourceName && it.line == 7 })
            assertEquals("stops", 1, frontend.all<DebugEvent.Stopped>().size)
            Log.i(TAG, "PASS log-point outputs=${outputs.size}")
        } finally {
            run.stop()
            lease.close()
            dir.deleteRecursively()
        }
    }

    private companion object {

        const val TAG = "DebugBreakpointsDeviceTest"

        // Line 3 is blank, so its breakpoint moves to line 4. zh-CN: 第 3 行为空行, 断点因此移到第 4 行.
        val MODULE = """
            // P1.3 device case: a module required after its breakpoint is set.
            module.exports = function twice(n) {

                var doubled = n * 2;
                return doubled;
            };
        """.trimIndent() + "\n"

        // The log point is at line 7. zh-CN: 日志点在第 7 行.
        val MAIN = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p13.gate", gate);
            gate.await();
            var twice = require("@MODULE@");
            var tag = "p13";
            for (var n = 1; n <= 3; n++) {
                var r = twice(n);
            }
        """.trimIndent() + "\n"

    }

}
