package org.autojs.autojs.core.debug

import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.console.ConsoleImpl
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the console output of a debugged execution (3-Probe Debugger P3.3, D10): `console.log` / `warn` /
 * `error` / `verbose` / `info` and `print` on the script thread, on a `threads.start` thread and in a `setTimeout` callback
 * reach the target once each, in the order and with the text of the console of the script, with their level and line; a
 * log point keeps its own output; an execution that is not debugged has no target on its console.
 * zh-CN: 被调试执行的控制台输出的设备验收 (3-Probe Debugger P3.3, D10): 脚本线程, `threads.start` 线程与 `setTimeout` 回调里的 `console.log` / `warn` /
 * `error` / `verbose` / `info` 与 `print` 各送到目标一次, 顺序与文本与脚本的控制台一致, 带级别与行号; 日志点保持自己的输出; 未被调试的执行, 其控制台不挂目标.
 */
class DebugConsoleOutputDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val history: MutableList<DebugEvent> = Collections.synchronizedList(ArrayList())
        override fun onEvent(event: DebugEvent) {
            history += event
        }

        fun outputs(): List<DebugEvent.Output> = synchronized(history) { history.filterIsInstance<DebugEvent.Output>() }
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

        val engine: RhinoJavaScriptEngine get() = execution.engine as RhinoJavaScriptEngine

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

    // The target the console sends its lines to, read by reflection (the field is internal to the app module).
    // zh-CN: 控制台送出各行的目标, 经反射读取 (该字段对 app 模块是 internal).
    private fun targetOf(console: ConsoleImpl): Any? =
        ConsoleImpl::class.java.getDeclaredField("debugTarget").apply { isAccessible = true }.get(console)

    @Test
    fun consoleLinesOfAllThreadsReachTheDebuggedTargetOnceInOrder() {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start("p33-console", MAIN)
        try {
            val target = targets.take(run.execution.id)
            val gate = run.awaitProperty<CountDownLatch>("p33.gate")
            val console = run.engine.runtime.console
            assertSame("the console has no target", target, targetOf(console))
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            val logPoint = session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(5, logMessage = "lp {1 + 1}"))).single()
            assertTrue("the log point was not verified", logPoint.verified)
            gate.countDown()
            run.finish()

            val outputs = frontend.outputs()
            val lines = outputs.filter { it.category == OutputCategory.CONSOLE }
            val shown = console.snapshotLogEntries().map { it.content.toString() }
            assertEquals("text and order as in the console", shown, lines.map { it.text })
            assertEquals(EXPECTED.map { it.first }, lines.map { it.text })
            assertEquals(EXPECTED.map { it.second }, lines.map { it.level })
            assertEquals(EXPECTED.map { it.third }, lines.map { it.line })
            assertTrue(lines.all { it.sourceName == target.sourceName && it.executionId == target.executionId })
            Log.i(TAG, "PASS console-lines count=${lines.size}")

            val logPoints = outputs.filter { it.category == OutputCategory.LOGPOINT }
            assertEquals(listOf("lp 2"), logPoints.map { it.text })
            assertNull(logPoints.single().level)
            assertEquals("the log point comes right before its line", "main warn", outputs[outputs.indexOf(logPoints.single()) + 1].text)
            Log.i(TAG, "PASS log-point-once")

            assertTrue("the engine did not end", waitUntil { run.engine.isDestroyed })
            assertNull("the console keeps the target after the engine ended", targetOf(console))
            Log.i(TAG, "PASS target-cleared")
        } finally {
            run.stop()
            lease.close()
        }
    }

    @Test
    fun anExecutionThatIsNotDebuggedHasNoTargetOnItsConsole() {
        val run = start("p33-console-plain", PLAIN)
        try {
            val gate = run.awaitProperty<CountDownLatch>("p33.gate")
            val console = run.engine.runtime.console
            assertNull(targetOf(console))
            gate.countDown()
            run.finish()
            assertEquals(listOf("plain 1"), console.snapshotLogEntries().map { it.content.toString() })
            Log.i(TAG, "PASS not-debugged")
        } finally {
            run.stop()
        }
    }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    private companion object {

        const val TAG = "DebugConsoleOutputDeviceTest"

        // The log point is at line 5. zh-CN: 日志点在第 5 行.
        val MAIN = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p33.gate", gate);
            gate.await();
            console.log("main log %d", 1);
            console.warn("main warn");
            console.error("main error");
            print("main print");
            console.verbose("main verbose"); console.info("main info");
            var worker = threads.start(function () {
                console.log("thread log");
                console.error("thread error");
            });
            worker.join();
            setTimeout(function () {
                console.warn("timer warn");
                print("timer print");
            }, 10);
        """.trimIndent() + "\n"

        val EXPECTED = listOf(
            Triple("main log 1", OutputLevel.DEBUG, 4),
            Triple("main warn", OutputLevel.WARN, 5),
            Triple("main error", OutputLevel.ERROR, 6),
            Triple("main print", OutputLevel.DEBUG, 7),
            Triple("main verbose", OutputLevel.VERBOSE, 8),
            Triple("main info", OutputLevel.INFO, 8),
            Triple("thread log", OutputLevel.DEBUG, 10),
            Triple("thread error", OutputLevel.ERROR, 11),
            Triple("timer warn", OutputLevel.WARN, 15),
            Triple("timer print", OutputLevel.DEBUG, 16),
        )

        val PLAIN = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p33.gate", gate);
            gate.await();
            console.log("plain %d", 1);
        """.trimIndent() + "\n"

    }

}
