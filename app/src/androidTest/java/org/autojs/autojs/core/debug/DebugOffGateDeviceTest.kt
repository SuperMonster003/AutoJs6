package org.autojs.autojs.core.debug

import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.BlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Device gate of 3-Probe Debugger ROADMAP P7.2 (host), driven by `tools/debug/p72_gate.py`: with the debugging service off
 * (no lease) a new execution has no debug hook (no target, no debugger and no debugger data on its Rhino Context, no global
 * execution listener of the core), and its compute time stays within the measurement noise of the baseline; then one session
 * stops, is inspected and ends, and afterwards nothing of it is left (no lease, no target, the same global listeners, no
 * reported pause of the UI thread, the target collected) and the off state is as before (no hooks, the same time).
 *
 * The workload is the one of P0.2 / P1.3 (`loop(200000)` and `fib(20)`, `debug-perf-baseline.md`). The off state runs [WARM_UP]
 * times to warm up and [ROUNDS] times before and after the session; the medians are compared with each other (`p72PairTolerance`,
 * default 0.15) and, when the driver passes them, with the recorded baseline of the device (`p72BaselineLoopMs`,
 * `p72BaselineCallsMs`, `p72BaselineTolerance`, default 0.20). The report goes out as the instrumentation status `p72_json`.
 *
 * zh-CN: 3-Probe Debugger ROADMAP P7.2 (宿主) 的设备门禁, 由 `tools/debug/p72_gate.py` 驱动: 调试服务关闭 (无租约) 时新执行没有调试钩子 (没有目标, 其 Rhino
 * Context 上没有调试器与调试器数据, 核心没有全局执行监听器), 计算耗时与基线之差在测量噪声内; 然后一次会话停下, 被检查并结束, 之后不留下任何东西
 * (无租约, 无目标, 全局监听器数不变, 没有报告中的界面线程暂停, 目标已被回收), 关闭状态与之前相同 (无钩子, 耗时相同).
 *
 * 负载与 P0.2 / P1.3 相同 (`loop(200000)` 与 `fib(20)`, `debug-perf-baseline.md`). 关闭状态先热身 [WARM_UP] 次, 会话前后各跑 [ROUNDS] 次; 两组中位数相互比较
 * (`p72PairTolerance`, 默认 0.15), 驱动传入时再与设备记录的基线比较 (`p72BaselineLoopMs`, `p72BaselineCallsMs`, `p72BaselineTolerance`, 默认 0.20).
 * 报告以 instrumentation 状态 `p72_json` 送出.
 */
class DebugOffGateDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val arguments = InstrumentationRegistry.getArguments()
    private val service get() = AutoJs.instance.scriptEngineService

    private class Sample(val loopMs: Double, val callsMs: Double, val hooks: Int, val hooked: Boolean)

    // Called by the script on its own thread: whether its Rhino Context carries a debugger or debugger data.
    // zh-CN: 由脚本在自己的线程上调用: 其 Rhino Context 是否带有调试器或调试器数据.
    class HookProbe : Runnable {
        @Volatile
        var hooks = -1

        override fun run() {
            val cx = Context.getCurrentContext()
            hooks = (if (cx?.debugger != null) 1 else 0) + (if (cx?.debuggerContextData != null) 1 else 0)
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

    // Inspects each stop on the stopped thread (frames, scopes, variables, an evaluation), then resumes.
    // zh-CN: 在停下的线程上检查每次停下 (帧, 作用域, 变量, 一次求值), 然后继续.
    private class InspectingFrontend : DebugFrontend {
        override val label = "p72-gate"
        val session = AtomicReference<DebugSession>()
        val stops = AtomicInteger()
        val failures = LinkedBlockingQueue<String>()

        override fun onEvent(event: DebugEvent) {
            if (event !is DebugEvent.Stopped) return
            val session = session.get() ?: return
            stops.incrementAndGet()
            try {
                val frame = session.stackFrames(event.threadId, 0, 1).frames.first()
                session.scopes(frame.id).forEach { session.variables(it.variablesReference) }
                session.evaluate("typeof loop", frame.id, EvaluateContext.WATCH)
            } catch (e: Exception) {
                failures += "${e.javaClass.simpleName}: ${e.message}"
            } finally {
                session.resume()
            }
        }
    }

    private class Run(val execution: ScriptExecution, val done: CountDownLatch, val failure: AtomicReference<Throwable>)

    private fun start(): Run {
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                failure.set(e)
                done.countDown()
            }
        }
        return Run(service.execute(StringScriptSource("p72-gate", SCRIPT), listener, ExecutionConfig()), done, failure)
    }

    private fun <T> awaitProperty(run: Run, key: String): T {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            @Suppress("UNCHECKED_CAST")
            ((run.execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(key) as T?)?.let { return it }
            run.failure.get()?.let { throw AssertionError("script failed before $key", it) }
            Thread.sleep(20)
        }
        throw AssertionError("script did not publish $key")
    }

    private fun finish(run: Run, probe: HookProbe, hooked: Boolean): Sample {
        val out = awaitProperty<BlockingQueue<Any?>>(run, "p72.out")
        (run.execution.engine as RhinoJavaScriptEngine).runtime.putProperty("p72.hook", probe)
        awaitProperty<CountDownLatch>(run, "p72.gate").countDown()
        try {
            assertTrue("script did not end", run.done.await(60, TimeUnit.SECONDS))
            run.failure.get()?.let { throw AssertionError("script failed", it) }
            val loop = (out.poll(1, TimeUnit.SECONDS) as Number).toDouble()
            val calls = (out.poll(1, TimeUnit.SECONDS) as Number).toDouble()
            return Sample(loop, calls, probe.hooks, hooked)
        } finally {
            (run.execution.engine as? RhinoJavaScriptEngine)?.takeIf { !it.isDestroyed }?.forceStop()
        }
    }

    // One execution with the service off. zh-CN: 服务关闭时的一次执行.
    private fun runOff(): Sample {
        val run = start()
        awaitProperty<CountDownLatch>(run, "p72.gate")
        val engine = run.execution.engine as RhinoJavaScriptEngine
        val hooked = engine.debugTarget != null || DebugCore.instance.target(run.execution.id) != null
        return finish(run, HookProbe(), hooked)
    }

    private class Session(val target: WeakReference<DebugTarget>, val stops: Int, val failures: List<String>, val hooks: Int)

    // One debugged execution: a lease, a frontend with a breakpoint on the top level, inspected and resumed, then the lease
    // closes. Kept in its own frame so that only weak references to the target leave it.
    // zh-CN: 一次被调试的执行: 租约, 前端在顶层下断点, 检查后继续, 然后关闭租约. 放在单独的栈帧里, 只有对目标的弱引用离开它.
    private fun debugOnce(): Session {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        try {
            val run = start()
            val target = targets.take(run.execution.id)
            val frontend = InspectingFrontend()
            val session = target.attach(frontend)
            frontend.session.set(session)
            session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(BREAKPOINT_LINE)))
            val sample = finish(run, HookProbe(), true)
            val deadline = System.currentTimeMillis() + 10_000
            while (DebugCore.instance.target(run.execution.id) != null && System.currentTimeMillis() < deadline) Thread.sleep(20)
            return Session(WeakReference(target), frontend.stops.get(), frontend.failures.toList(), sample.hooks)
        } finally {
            lease.close()
        }
    }

    private fun collected(reference: WeakReference<*>): Boolean {
        val deadline = System.currentTimeMillis() + 10_000
        while (reference.get() != null) {
            if (System.currentTimeMillis() > deadline) return false
            Runtime.getRuntime().gc()
            System.runFinalization()
            Thread.sleep(50)
        }
        return true
    }

    private fun double(key: String): Double? = arguments.getString(key)?.toDoubleOrNull()

    @Test
    fun debuggingOffHasNoHooksKeepsItsTimeAndLeavesNothingAfterASession() {
        val failures = ArrayList<String>()
        val report = JSONObject()
        report.put("device", "${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT}")
        if (DebugCore.instance.isEnabled) failures += "debugging is on before the gate (a lease is open)"
        val listenersBefore = service.globalScriptExecutionListenerCount

        repeat(WARM_UP) { runOff() }
        val before = (1..ROUNDS).map { runOff() }
        val session = debugOnce()
        val enabledAfter = DebugCore.instance.isEnabled
        val targetsAfter = DebugCore.instance.targets().size
        val listenersAfter = service.globalScriptExecutionListenerCount
        val pausedAfter = DebugCore.isUiThreadPaused
        val targetCollected = collected(session.target)
        val after = (1..ROUNDS).map { runOff() }

        // Hooks with the service off, and the probe itself seeing the debugger of the session.
        // zh-CN: 服务关闭时的钩子, 以及探针本身能看到会话的调试器.
        val off = before + after
        val hookedRuns = off.count { it.hooks != 0 || it.hooked }
        if (off.any { it.hooks < 0 }) failures += "the hook probe did not run in every run"
        if (hookedRuns > 0) failures += "debug hooks in $hookedRuns of ${off.size} runs with the service off"
        if (session.hooks <= 0) failures += "the hook probe saw no debugger in the debugged run"
        report.put("hooks", JSONObject().put("offRuns", off.size).put("hookedRuns", hookedRuns).put("debuggedRunHooks", session.hooks))

        // The session and what it leaves. zh-CN: 会话及其残留.
        if (session.stops != 1) failures += "the session stopped ${session.stops} times, expected 1"
        if (session.failures.isNotEmpty()) failures += "inspection failed: ${session.failures.take(3)}"
        if (enabledAfter) failures += "debugging still on after the lease closed"
        if (targetsAfter != 0) failures += "$targetsAfter targets left"
        if (listenersAfter != listenersBefore) failures += "global execution listeners ${listenersBefore} -> $listenersAfter"
        if (pausedAfter) failures += "a pause of the UI thread is still reported"
        if (!targetCollected) failures += "the target of the session is still reachable"
        report.put(
            "residue", JSONObject().put("stops", session.stops).put("enabled", enabledAfter).put("targets", targetsAfter)
                .put("listenersBefore", listenersBefore).put("listenersAfter", listenersAfter).put("uiThreadPaused", pausedAfter)
                .put("targetCollected", targetCollected),
        )

        // Time: before against after, and against the baseline of the device. zh-CN: 耗时: 会话前后相比, 以及与设备基线相比.
        val pairTolerance = double("p72PairTolerance") ?: 0.15
        val loopBefore = median(before.map { it.loopMs })
        val callsBefore = median(before.map { it.callsMs })
        val loopAfter = median(after.map { it.loopMs })
        val callsAfter = median(after.map { it.callsMs })
        val time = JSONObject()
            .put("warmUp", WARM_UP).put("rounds", ROUNDS).put("pairTolerance", pairTolerance)
            .put("loopBefore", loopBefore).put("callsBefore", callsBefore).put("loopAfter", loopAfter).put("callsAfter", callsAfter)
            .put("loopRatio", loopAfter / loopBefore).put("callsRatio", callsAfter / callsBefore)
            .put("loopBeforeRuns", JSONArray(before.map { it.loopMs })).put("callsBeforeRuns", JSONArray(before.map { it.callsMs }))
            .put("loopAfterRuns", JSONArray(after.map { it.loopMs })).put("callsAfterRuns", JSONArray(after.map { it.callsMs }))
        for ((name, ratio) in listOf("loop" to loopAfter / loopBefore, "calls" to callsAfter / callsBefore)) {
            if (ratio < 1 - pairTolerance || ratio > 1 + pairTolerance) failures += "$name after the session x%.2f of before (tolerance %.2f)".format(Locale.ROOT, ratio, pairTolerance)
        }
        val baselineLoop = double("p72BaselineLoopMs")
        val baselineCalls = double("p72BaselineCallsMs")
        if (baselineLoop != null && baselineCalls != null) {
            val tolerance = double("p72BaselineTolerance") ?: 0.20
            val loop = median(off.map { it.loopMs })
            val calls = median(off.map { it.callsMs })
            time.put("baselineLoop", baselineLoop).put("baselineCalls", baselineCalls).put("baselineTolerance", tolerance)
                .put("loopOff", loop).put("callsOff", calls).put("loopVsBaseline", loop / baselineLoop).put("callsVsBaseline", calls / baselineCalls)
            for ((name, ratio) in listOf("loop" to loop / baselineLoop, "calls" to calls / baselineCalls)) {
                if (ratio < 1 - tolerance || ratio > 1 + tolerance) failures += "$name off x%.2f of the baseline (tolerance %.2f)".format(Locale.ROOT, ratio, tolerance)
            }
        }
        report.put("time", time)
        report.put("status", if (failures.isEmpty()) "pass" else "fail").put("failures", JSONArray(failures))
        instrumentation.sendStatus(STATUS_CODE, Bundle().apply { putString(STATUS_KEY, report.toString()) })
        Log.i(TAG, "P72 ${report.getString("status")} hooked=$hookedRuns/${off.size} loop=%.1f/%.1f calls=%.1f/%.1f stops=${session.stops} targets=$targetsAfter collected=$targetCollected".format(Locale.ROOT, loopBefore, loopAfter, callsBefore, callsAfter))
        assertTrue(failures.joinToString("; "), failures.isEmpty())
    }

    private fun median(values: List<Double>) = values.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }

    private companion object {

        const val TAG = "DebugOffGate"
        const val STATUS_KEY = "p72_json"
        const val STATUS_CODE = 2
        const val ROUNDS = 5

        // Off runs before the first counted one: on the XQ-AT72 the debug host's fib(20) settles only after a few runs (73 -> 22 ms),
        // one warm-up run left the before group slower than the after group (x0.79 against the tolerance 0.15; 3-Probe Q214 A).
        // zh-CN: 第一次计数之前的关闭状态运行: XQ-AT72 上 debug 宿主的 fib(20) 要跑几次才稳定 (73 -> 22 ms), 只热身一次时会话前一组比后一组慢
        // (x0.79, 容差 0.15; 3-Probe Q214 A).
        const val WARM_UP = 3

        // The top level line `var r1 = loop(200000);`, where the session stops once. zh-CN: 顶层行 `var r1 = loop(200000);`, 会话在此停下一次.
        const val BREAKPOINT_LINE = 19

        // The workload of DebugPerfDeviceTest (P1.3) and `debug-perf-baseline.md` (P0.2), with the hook probe after the gate.
        // zh-CN: 与 DebugPerfDeviceTest (P1.3) 及 `debug-perf-baseline.md` (P0.2) 相同的负载, 闸门之后调用钩子探针.
        val SCRIPT = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            var out = new java.util.concurrent.LinkedBlockingQueue();
            runtime.putProperty("p72.gate", gate);
            runtime.putProperty("p72.out", out);
            gate.await();
            runtime.getProperty("p72.hook").run();
            function fib(n) {
                return n < 2 ? n : fib(n - 1) + fib(n - 2);
            }
            function loop(n) {
                var s = 0;
                for (var i = 0; i < n; i++) {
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
