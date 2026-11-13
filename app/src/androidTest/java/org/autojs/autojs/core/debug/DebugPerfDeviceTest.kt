package org.autojs.autojs.core.debug

import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.BlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Measures the cost of the debug core on pure computation (3-Probe Debugger ROADMAP P1.3), in the states of
 * `debug-perf-baseline.md`: m0 no debugging, lease (debugging on, no frontend), m1 a frontend attached with no breakpoint,
 * m2 one conditional breakpoint on the hot loop line that never holds. Each state runs once to warm up, then five rounds in
 * rotating order; the log gives the median of each state and its ratio to m0. A measurement, not a gate: it asserts nothing
 * about the numbers.
 * zh-CN: 测量调试核心在纯计算上的开销 (3-Probe Debugger ROADMAP P1.3), 状态与 `debug-perf-baseline.md` 一致: m0 不调试, lease (调试已开启, 无前端),
 * m1 附加前端但无断点, m2 热循环行上一个永不成立的条件断点. 每个状态先热身一次, 再按轮换顺序跑五轮; 日志给出各状态的中位数及其相对 m0 的比值.
 * 这是测量而不是门禁: 不对数值做断言.
 */
class DebugPerfDeviceTest {

    private enum class Mode { M0, LEASE, M1, M2 }

    private class Sample(val loopMs: Double, val callsMs: Double)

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

    private object Silent : DebugFrontend {
        override val label = "perf"
        override fun onEvent(event: DebugEvent) = Unit
    }

    private fun runOnce(mode: Mode): Sample {
        val targets = Targets()
        val lease = if (mode == Mode.M0) null else DebugCore.instance.enableDebugging(targets)
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                failure.set(e)
                done.countDown()
            }
        }
        val execution = AutoJs.instance.scriptEngineService.execute(StringScriptSource("p13-perf", SCRIPT), listener, ExecutionConfig())
        try {
            val gate = awaitProperty<CountDownLatch>(execution, failure, "perf.gate")
            val out = awaitProperty<BlockingQueue<Any?>>(execution, failure, "perf.out")
            if (mode == Mode.M1 || mode == Mode.M2) {
                val target = targets.take(execution.id)
                val session = target.attach(Silent)
                if (mode == Mode.M2) {
                    val bp = session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(LOOP_LINE, condition = "i < 0"))).single()
                    assertTrue("the breakpoint was not verified: $bp", bp.verified && bp.line == LOOP_LINE)
                }
            }
            gate.countDown()
            assertTrue("script did not end", done.await(60, TimeUnit.SECONDS))
            failure.get()?.let { throw AssertionError("script failed", it) }
            val loop = (out.poll(1, TimeUnit.SECONDS) as Number).toDouble()
            val calls = (out.poll(1, TimeUnit.SECONDS) as Number).toDouble()
            return Sample(loop, calls)
        } finally {
            (execution.engine as? RhinoJavaScriptEngine)?.takeIf { !it.isDestroyed }?.forceStop()
            lease?.close()
        }
    }

    private fun <T> awaitProperty(execution: ScriptExecution, failure: AtomicReference<Throwable>, key: String): T {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            @Suppress("UNCHECKED_CAST")
            ((execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(key) as T?)?.let { return it }
            failure.get()?.let { throw AssertionError("script failed before $key", it) }
            Thread.sleep(20)
        }
        throw AssertionError("script did not publish $key")
    }

    @Test
    fun measureComputeInEachState() {
        val modes = Mode.entries
        modes.forEach { runOnce(it) }
        val samples = modes.associateWith { ArrayList<Sample>() }
        repeat(ROUNDS) { round ->
            for (i in modes.indices) {
                val mode = modes[(i + round) % modes.size]
                samples.getValue(mode) += runOnce(mode)
            }
        }
        val loop0 = median(samples.getValue(Mode.M0).map { it.loopMs })
        val calls0 = median(samples.getValue(Mode.M0).map { it.callsMs })
        for (mode in modes) {
            val loop = median(samples.getValue(mode).map { it.loopMs })
            val calls = median(samples.getValue(mode).map { it.callsMs })
            Log.i(TAG, "PERF mode=${mode.name.lowercase()} loop_ms=%.1f calls_ms=%.1f loop_ratio=%.2f calls_ratio=%.2f".format(loop, calls, loop / loop0, calls / calls0))
        }
    }

    private fun median(values: List<Double>) = values.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }

    private companion object {

        const val TAG = "DebugPerfDeviceTest"
        const val ROUNDS = 5

        // The line of the loop body, where m2 sets its breakpoint. zh-CN: 循环体所在行, m2 在此下断点.
        const val LOOP_LINE = 13

        // The workload of `debug-core-spike/device/perf/compute.js`. zh-CN: 与 `debug-core-spike/device/perf/compute.js` 相同的负载.
        val SCRIPT = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            var out = new java.util.concurrent.LinkedBlockingQueue();
            runtime.putProperty("perf.gate", gate);
            runtime.putProperty("perf.out", out);
            gate.await();
            function fib(n) {
                return n < 2 ? n : fib(n - 1) + fib(n - 2);
            }
            function loop(n) {
                var s = 0;
                for (var i = 0; i < n; i++) {
                    // m2 sets its breakpoint on the next line.
                    s += i % 7;
                }
                return s;
            }
            java.lang.Runtime.getRuntime().gc();
            var t1 = java.lang.System.nanoTime();
            var r1 = loop(200000);
            var t2 = java.lang.System.nanoTime();
            var r2 = fib(20);
            var t3 = java.lang.System.nanoTime();
            out.put((t2 - t1) / 1e6);
            out.put((t3 - t2) / 1e6);
        """.trimIndent() + "\n"

    }

}
