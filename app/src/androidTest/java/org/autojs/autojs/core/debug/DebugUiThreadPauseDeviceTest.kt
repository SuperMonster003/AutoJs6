package org.autojs.autojs.core.debug

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.autojs.autojs.tool.hang.MainThreadWatchdog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Device tests of the pause of the UI thread (3-Probe Debugger ROADMAP P1.8, T9, D9): a breakpoint in the click callback of a
 * button stops the main thread with the time left, which then goes on by itself with the reason `ui_thread_timeout` (a short
 * timeout here, and one stop that shows the default of 60 000 ms); a timeout of 0 never goes on by itself, and the main thread
 * watchdog writes no hang report while the main thread stays stopped longer than its report threshold (10 s).
 * zh-CN: 主线程暂停的设备测试 (3-Probe Debugger ROADMAP P1.8, T9, D9): 按钮点击回调中的断点让主线程停下并带上剩余时间, 到点后以 `ui_thread_timeout` 原因自行继续
 * (这里用缩短的超时, 另有一次停下验证默认值 60 000 ms); 超时为 0 时不自行继续, 主线程停留超过看门狗的报告阈值 (10 s) 期间看门狗不写卡死报告.
 */
class DebugUiThreadPauseDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val events = LinkedBlockingQueue<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        inline fun <reified T : DebugEvent> next(timeoutMs: Long = 10_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no ${T::class.simpleName} within $timeoutMs ms")
                if (event is T && predicate(event)) return event
            }
        }

        fun none(millis: Long, predicate: (DebugEvent) -> Boolean) {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis)
            while (true) {
                val left = deadline - System.nanoTime()
                if (left <= 0) return
                val event = events.poll(left, TimeUnit.NANOSECONDS) ?: return
                if (predicate(event)) throw AssertionError("unexpected $event")
            }
        }
    }

    private class Targets : DebugCoreListener {
        val registered = LinkedBlockingQueue<DebugTarget>()
        override fun onTargetRegistered(target: DebugTarget) {
            registered += target
        }

        override fun onTargetUnregistered(target: DebugTarget) = Unit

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
            awaitProperty<CountDownLatch>("p18.gate").countDown()
            assertTrue("script did not end", done.await(10, TimeUnit.SECONDS))
            failure.get()?.let { throw AssertionError("script failed", it) }
        }

        fun stop() {
            (execution.engine as? RhinoJavaScriptEngine)?.takeIf { !it.isDestroyed }?.forceStop()
        }
    }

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
        val execution = AutoJs.instance.scriptEngineService.execute(StringScriptSource("p18-ui", BUTTON), listener, ExecutionConfig())
        return Run(execution, done, failure)
    }

    // Clicks the button of the script on the main thread. zh-CN: 在主线程上点击脚本的按钮.
    private fun click(run: Run) {
        val button = run.awaitProperty<View>("p18.button")
        Handler(Looper.getMainLooper()).post { button.performClick() }
    }

    private fun waitUntil(timeoutMs: Long = 10_000, what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("$what within $timeoutMs ms")
            Thread.sleep(10)
        }
    }

    @Test
    fun aButtonCallbackStopsTheUiThreadThatGoesOnByItself() {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start()
        try {
            val target = targets.take(run.execution.id)
            val hits = run.awaitProperty<AtomicInteger>("p18.hits")
            val recorder = Recorder("p18")
            val session = target.attach(recorder, DebugAttachOptions(uiThreadPauseTimeoutMs = SHORT_TIMEOUT_MS))
            session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(CALLBACK_LINE)))

            click(run)
            val stopped = recorder.next<DebugEvent.Stopped>()
            val stoppedAt = SystemClock.elapsedRealtime()
            assertEquals(StopReason.BREAKPOINT, stopped.reason)
            assertEquals(CALLBACK_LINE, stopped.line)
            assertTrue(stopped.uiThread)
            assertEquals(SHORT_TIMEOUT_MS, stopped.uiThreadPauseRemainingMs)
            assertEquals(DebugThreadRole.UI, session.threads().first { it.id == stopped.threadId }.role)
            assertTrue(DebugCore.isUiThreadPaused)
            assertEquals(0, hits.get())

            val continued = recorder.next<DebugEvent.Continued>()
            val waited = SystemClock.elapsedRealtime() - stoppedAt
            assertEquals(ContinueReason.UI_THREAD_TIMEOUT, continued.reason)
            assertEquals(stopped.threadId, continued.threadId)
            assertTrue("went on after $waited ms", waited in SHORT_TIMEOUT_MS - 200..SHORT_TIMEOUT_MS + 5_000)
            waitUntil(what = "the callback did not finish") { hits.get() == 1 }
            waitUntil(what = "the pause is still reported") { !DebugCore.isUiThreadPaused }
            Log.i(TAG, "PASS auto-continue timeout=$SHORT_TIMEOUT_MS waited=$waited reason=${continued.reason.key}")

            // The default lets the UI thread stay 60 000 ms; the frontend continues it. zh-CN: 默认允许停留 60 000 ms; 由前端继续.
            session.uiThreadPauseTimeoutMs = DebugCore.DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS
            click(run)
            val again = recorder.next<DebugEvent.Stopped>()
            assertTrue(again.uiThread)
            assertEquals(60_000L, again.uiThreadPauseRemainingMs)
            assertEquals(60_000L, DebugAttachOptions().uiThreadPauseTimeoutMs)
            session.resume()
            assertEquals(ContinueReason.REQUEST, recorder.next<DebugEvent.Continued>().reason)
            waitUntil(what = "the second callback did not finish") { hits.get() == 2 }
            Log.i(TAG, "PASS default remaining=${again.uiThreadPauseRemainingMs}")

            session.setBreakpoints(target.sourceName, emptyList())
            run.finish()
        } finally {
            run.stop()
            lease.close()
        }
    }

    @Test
    fun aTimeoutOfZeroNeverGoesOnAndTheHostIsNotJudgedHung() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        MainThreadWatchdog.install(context)
        val reports = MainThreadWatchdog.reportDirectory(context)
        val before = reports.list()?.toSet() ?: emptySet()
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start()
        try {
            val target = targets.take(run.execution.id)
            val hits = run.awaitProperty<AtomicInteger>("p18.hits")
            val recorder = Recorder("p18-zero")
            val session = target.attach(recorder, DebugAttachOptions(uiThreadPauseTimeoutMs = 0))
            session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(CALLBACK_LINE)))

            click(run)
            val stopped = recorder.next<DebugEvent.Stopped>()
            assertTrue(stopped.uiThread)
            assertNull(stopped.uiThreadPauseRemainingMs)
            // Longer than the report threshold of the watchdog (10 s). zh-CN: 超过看门狗的报告阈值 (10 s).
            recorder.none(HELD_MS) { it is DebugEvent.Continued }
            assertEquals(0, hits.get())
            assertTrue(DebugCore.isUiThreadPaused)
            val written = (reports.list()?.toSet() ?: emptySet()) - before
            assertTrue("hang reports written: $written", written.isEmpty())

            session.resume()
            assertEquals(ContinueReason.REQUEST, recorder.next<DebugEvent.Continued>().reason)
            waitUntil(what = "the callback did not finish") { hits.get() == 1 }
            assertFalse(DebugCore.isUiThreadPaused)
            Log.i(TAG, "PASS zero held=$HELD_MS reports=${written.size}")

            session.setBreakpoints(target.sourceName, emptyList())
            run.finish()
        } finally {
            run.stop()
            lease.close()
        }
    }

    private companion object {
        const val TAG = "DebugUiThreadPause"
        const val SHORT_TIMEOUT_MS = 1_500L
        const val HELD_MS = 12_500L
        const val CALLBACK_LINE = 5

        // Line 5 runs on the main thread at each click. zh-CN: 每次点击时第 5 行在主线程上运行.
        val BUTTON = """
            var hits = new java.util.concurrent.atomic.AtomicInteger(0);
            var button = new android.widget.Button(context);
            button.setOnClickListener(new android.view.View.OnClickListener({
                onClick: function (view) {
                    hits.incrementAndGet();
                }
            }));
            runtime.putProperty("p18.hits", hits);
            runtime.putProperty("p18.button", button);
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p18.gate", gate);
            gate.await();
        """.trimIndent()
    }

}
