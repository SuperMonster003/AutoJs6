package org.autojs.autojs.core.debug

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ScriptableObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicIntegerArray

/**
 * JVM tests of the pause of the UI thread (3-Probe Debugger ROADMAP P1.8, T9, D9): a stop of the thread with the UI role carries
 * the time left before the automatic continue, the thread goes on by itself when it runs out (with every thread in the "pause
 * all" mode, alone otherwise) with the reason `ui_thread_timeout`, a timeout of 0 never continues, the default is 60 000 ms, and
 * the core reports the pause to the main thread watchdog while it lasts. The thread named [UI] plays the UI thread.
 * zh-CN: 界面线程暂停的 JVM 测试 (3-Probe Debugger ROADMAP P1.8, T9, D9): 角色为界面的线程停下时带上自动继续前的剩余时间, 到点后自行继续 ("全部暂停" 模式下与全部线程一起,
 * 否则单独继续), 原因为 `ui_thread_timeout`; 超时为 0 时不自动继续; 默认值为 60 000 ms; 暂停期间核心向主线程看门狗报告暂停. 名为 [UI] 的线程扮演界面线程.
 */
class DebugUiThreadPauseTest {

    private val factory = ContextFactory()
    private val flag = AtomicBoolean(true)
    private val counts = AtomicIntegerArray(2)
    private val started = ArrayList<Thread>()
    private val sessions = ArrayList<DebugSession>()

    private class Recorder : DebugFrontend {
        override val label = "recorder"
        val events = LinkedBlockingQueue<DebugEvent>()

        // When each event was told and whether the core reported a pause of the UI thread then, both taken on the thread that
        // tells it, so that a late test thread does not shift them (T112).
        // zh-CN: 每个事件告知的时刻, 以及当时核心是否报告了界面线程暂停, 都在告知事件的线程上取得, 测试线程迟到不会使其偏移 (T112).
        val toldAt = ConcurrentHashMap<DebugEvent, Long>()
        val pausedWhenTold = ConcurrentHashMap<DebugEvent, Boolean>()

        override fun onEvent(event: DebugEvent) {
            toldAt[event] = System.nanoTime()
            pausedWhenTold[event] = DebugCore.isUiThreadPaused
            events += event
        }

        inline fun <reified T : DebugEvent> next(timeoutMillis: Long = 5_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no ${T::class.simpleName} in $timeoutMillis ms")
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

    private fun target() = DebugTarget(null, 1, "ui.js", roleOf = { if (it.name == UI) DebugThreadRole.UI else DebugThreadRole.WORKER })

    private fun start(target: DebugTarget, name: String, sourceName: String, index: Int) = Thread {
        val cx = factory.enterContext()
        try {
            cx.isInterpretedMode = true
            cx.languageVersion = Context.VERSION_ES6
            target.install(cx)
            val scope = cx.initStandardObjects()
            ScriptableObject.putProperty(scope, "flag", Context.javaToJS(flag, scope))
            ScriptableObject.putProperty(scope, "counts", Context.javaToJS(counts, scope))
            cx.evaluateString(scope, counter(index), sourceName, 1, null)
        } catch (_: Throwable) {
        } finally {
            target.threadLeft(Thread.currentThread())
            Context.exit()
        }
    }.also {
        it.name = name
        started += it
        it.start()
    }

    // Line 3 runs once per round. zh-CN: 第 3 行每轮运行一次.
    private fun counter(index: Int) = """
        while (flag.get()) {
          java.lang.Thread.sleep(2);
          counts.incrementAndGet($index);
        }
    """.trimIndent()

    private fun waitUntil(timeoutMillis: Long = 5_000, message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError(message)
            Thread.sleep(5)
        }
    }

    private fun waitCounting(index: Int) {
        val before = counts[index]
        waitUntil(message = "counter $index does not run") { counts[index] > before + 2 }
    }

    @After
    fun tearDown() {
        // A thread left stopped would keep the pause counter of the watchdog raised for the next test.
        // zh-CN: 留在停下状态的线程会让看门狗的暂停计数在下一个测试里仍为正.
        sessions.forEach { runCatching { it.detach() } }
        flag.set(false)
        started.forEach { it.join(5_000) }
    }

    @Test
    fun theDefaultTimeoutIsSixtySeconds() {
        assertEquals(60_000L, DebugCore.DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS)
        assertEquals(60_000L, DebugAttachOptions().uiThreadPauseTimeoutMs)
        assertEquals(60_000L, DebugLaunchOptions().attach.uiThreadPauseTimeoutMs)

        val target = target()
        start(target, UI, "ui.js", 0)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions()).also { sessions += it }
        assertEquals(60_000L, session.uiThreadPauseTimeoutMs)
        session.setBreakpoints("ui.js", listOf(BreakpointRequest(3)))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertTrue(stopped.uiThread)
        assertEquals(60_000L, stopped.uiThreadPauseRemainingMs)
        session.setBreakpoints("ui.js", emptyList())
        session.resume()
        assertEquals(ContinueReason.REQUEST, recorder.next<DebugEvent.Continued>().reason)
    }

    // T112: the pause is reported before the event (DebugTarget.stop), and the wait is measured between the moments the two
    // events were told, not when this thread took them, so that the load of a parallel build cannot fail it.
    // zh-CN: T112: 暂停在事件之前就已报告 (DebugTarget.stop), 等待时长按两个事件被告知的时刻计算, 而不是本线程取到它们的时刻, 因此并行构建的负载不会让它失败.
    @Test(timeout = 30_000)
    fun theUiThreadGoesOnByItselfWhenItsTimeRunsOut() {
        val target = target()
        start(target, UI, "ui.js", 0)
        waitCounting(0)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions(uiThreadPauseTimeoutMs = 400)).also { sessions += it }
        session.setBreakpoints("ui.js", listOf(BreakpointRequest(3)))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertTrue(stopped.uiThread)
        assertEquals(400L, stopped.uiThreadPauseRemainingMs)
        assertEquals("the pause was reported when the stop was told", true, recorder.pausedWhenTold[stopped])
        session.setBreakpoints("ui.js", emptyList())

        val continued = recorder.next<DebugEvent.Continued>(10_000)
        val waited = TimeUnit.NANOSECONDS.toMillis(recorder.toldAt.getValue(continued) - recorder.toldAt.getValue(stopped))
        assertEquals(ContinueReason.UI_THREAD_TIMEOUT, continued.reason)
        assertEquals(stopped.threadId, continued.threadId)
        assertTrue("continued after $waited ms", waited in 390..10_000)
        waitUntil(message = "the pause is still reported") { !DebugCore.isUiThreadPaused }
        waitCounting(0)
    }

    @Test(timeout = 30_000)
    fun aTimeoutOfZeroNeverContinues() {
        val target = target()
        start(target, UI, "ui.js", 0)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions(uiThreadPauseTimeoutMs = 0)).also { sessions += it }
        session.setBreakpoints("ui.js", listOf(BreakpointRequest(3)))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertTrue(stopped.uiThread)
        assertNull(stopped.uiThreadPauseRemainingMs)
        session.setBreakpoints("ui.js", emptyList())
        val before = counts[0]

        recorder.none(1_000) { it is DebugEvent.Continued }
        assertEquals(before, counts[0])
        assertTrue(DebugCore.isUiThreadPaused)
        session.resume()
        assertEquals(ContinueReason.REQUEST, recorder.next<DebugEvent.Continued>().reason)
        waitUntil(message = "the pause is still reported") { !DebugCore.isUiThreadPaused }
        waitCounting(0)
    }

    @Test(timeout = 30_000)
    fun inThePauseAllModeEveryThreadGoesOnWithTheUiThread() {
        val target = target()
        start(target, UI, "ui.js", 0)
        start(target, "worker", "worker.js", 1)
        waitCounting(0)
        waitCounting(1)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions(stopAllThreads = true, uiThreadPauseTimeoutMs = 400)).also { sessions += it }
        // The worker stops at a breakpoint; the UI thread follows with no event of its own and its timer starts then.
        // zh-CN: 工作线程停在断点上; 界面线程跟随停下, 不发自己的事件, 计时从此时开始.
        session.setBreakpoints("worker.js", listOf(BreakpointRequest(3)))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertFalse(stopped.uiThread)
        assertNull(stopped.uiThreadPauseRemainingMs)
        assertTrue(stopped.allThreadsStopped)
        session.setBreakpoints("worker.js", emptyList())

        val continued = recorder.next<DebugEvent.Continued>(3_000)
        assertEquals(ContinueReason.UI_THREAD_TIMEOUT, continued.reason)
        assertTrue(continued.allThreadsContinued)
        waitCounting(0)
        waitCounting(1)
    }

    @Test(timeout = 30_000)
    fun withoutThePauseAllModeOnlyTheUiThreadGoesOn() {
        val target = target()
        start(target, UI, "ui.js", 0)
        start(target, "worker", "worker.js", 1)
        waitCounting(0)
        waitCounting(1)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions(stopAllThreads = false, uiThreadPauseTimeoutMs = 400)).also { sessions += it }
        session.setBreakpoints("worker.js", listOf(BreakpointRequest(3)))
        val worker = recorder.next<DebugEvent.Stopped>()
        assertFalse(worker.uiThread)
        session.setBreakpoints("worker.js", emptyList())
        session.setBreakpoints("ui.js", listOf(BreakpointRequest(3)))
        val ui = recorder.next<DebugEvent.Stopped> { it.uiThread }
        assertEquals(400L, ui.uiThreadPauseRemainingMs)
        session.setBreakpoints("ui.js", emptyList())

        val continued = recorder.next<DebugEvent.Continued>(3_000)
        assertEquals(ContinueReason.UI_THREAD_TIMEOUT, continued.reason)
        assertEquals(ui.threadId, continued.threadId)
        assertFalse(continued.allThreadsContinued)
        waitCounting(0)
        // The worker stays at its breakpoint. zh-CN: 工作线程仍停在断点上.
        val held = counts[1]
        Thread.sleep(300)
        assertEquals(held, counts[1])
        session.resume(worker.threadId)
        waitCounting(1)
    }

    // Q111 B: a session that keeps the UI thread running (the editor) tells a stop of the UI thread and lets it go on at once.
    // zh-CN: Q111 B: 让界面线程保持运行的会话 (编辑器) 告知界面线程的停下并立即放行.
    @Test(timeout = 30_000)
    fun aSessionThatKeepsTheUiThreadRunningTellsItsStopsAndLetsThemGoOn() {
        val target = target()
        start(target, UI, "ui.js", 0)
        waitCounting(0)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions(keepUiThreadRunning = true)).also { sessions += it }
        assertTrue(session.keepUiThreadRunning)
        assertFalse(DebugAttachOptions().keepUiThreadRunning)
        session.setBreakpoints("ui.js", listOf(BreakpointRequest(3)))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertTrue(stopped.uiThread)
        assertEquals(StopReason.BREAKPOINT, stopped.reason)
        assertEquals(0L, stopped.uiThreadPauseRemainingMs)
        assertFalse(stopped.allThreadsStopped)
        assertEquals("not reported to the watchdog", false, recorder.pausedWhenTold[stopped])
        val continued = recorder.next<DebugEvent.Continued>()
        // Its own reason, not the one of the D9 time (Q143 B, T178). zh-CN: 用自己的原因, 不是 D9 时间到的原因 (Q143 B, T178).
        assertEquals(ContinueReason.UI_THREAD_KEPT_RUNNING, continued.reason)
        assertEquals(stopped.threadId, continued.threadId)
        assertFalse(continued.allThreadsContinued)
        // It runs on with the breakpoint still set, telling each stop. zh-CN: 断点仍在, 它继续运行, 每次停下都告知.
        waitCounting(0)
        recorder.next<DebugEvent.Stopped> { it.uiThread }
        assertFalse(DebugCore.isUiThreadPaused)
        assertTrue(session.threads().none { it.state == DebugThreadState.STOPPED })
        session.setBreakpoints("ui.js", emptyList())
        waitCounting(0)
    }

    // Q111 B: the UI thread does not follow a stopped worker, and its own stop does not release the worker.
    // zh-CN: Q111 B: 界面线程不跟随停下的工作线程, 它自身的停下也不放行工作线程.
    @Test(timeout = 30_000)
    fun aUiThreadKeptRunningNeitherFollowsNorReleasesAStoppedWorker() {
        val target = target()
        start(target, UI, "ui.js", 0)
        start(target, "worker", "worker.js", 1)
        waitCounting(0)
        waitCounting(1)
        val recorder = Recorder()
        val session = target.attach(recorder, DebugAttachOptions(stopAllThreads = true, keepUiThreadRunning = true)).also { sessions += it }
        session.setBreakpoints("worker.js", listOf(BreakpointRequest(3)))
        val worker = recorder.next<DebugEvent.Stopped>()
        assertFalse(worker.uiThread)
        assertTrue(worker.allThreadsStopped)
        session.setBreakpoints("worker.js", emptyList())
        // The UI thread goes on counting while the worker stays stopped. zh-CN: 工作线程保持停下时界面线程继续计数.
        waitCounting(0)
        waitCounting(0)
        val held = counts[1]

        session.setBreakpoints("ui.js", listOf(BreakpointRequest(3)))
        val ui = recorder.next<DebugEvent.Stopped> { it.uiThread }
        assertEquals(0L, ui.uiThreadPauseRemainingMs)
        assertFalse(recorder.next<DebugEvent.Continued>().allThreadsContinued)
        session.setBreakpoints("ui.js", emptyList())
        waitCounting(0)
        Thread.sleep(300)
        assertEquals("the worker stays at its breakpoint", held, counts[1])
        assertEquals(DebugThreadState.STOPPED, session.threads().first { it.id == worker.threadId }.state)
        assertFalse(DebugCore.isUiThreadPaused)

        session.resume(worker.threadId)
        waitCounting(1)
    }

    private companion object {
        const val UI = "ui-thread"
    }

}
