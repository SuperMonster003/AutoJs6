package org.autojs.autojs.core.debug

import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ContinuationPending
import org.mozilla.javascript.Function
import org.mozilla.javascript.LambdaFunction
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.SerializableCallable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicIntegerArray

/**
 * JVM tests of the thread model of a target (3-Probe Debugger ROADMAP P1.2) with real Rhino code on several Java threads:
 * "pause all" and "current thread only", a step that releases one thread, pause, blocked threads, stable thread ids, the stack
 * kept while no frontend is attached (T46), the end of a target, and the fork fixes Q31.1 / Q31.2. The device case `DebugThreadsDeviceTest` runs the same on the
 * engine with `threads.start`.
 * zh-CN: 目标线程模型的 JVM 测试 (3-Probe Debugger ROADMAP P1.2), 在多个 Java 线程上运行真实的 Rhino 代码: "全部暂停" 与 "仅当前线程", 只放行一个线程的步进,
 * 暂停, 阻塞中的线程, 稳定的线程 id, 未附加前端时维护的调用栈 (T46), 目标的结束, 以及 fork 的 Q31.1 / Q31.2 修复. 真机用例 `DebugThreadsDeviceTest` 在引擎上用 `threads.start` 做同样的检查.
 */
class DebugTargetThreadTest {

    private val factory = ContextFactory()
    private val flag = AtomicBoolean(true)
    private val counts = AtomicIntegerArray(3)
    private val gate = CountDownLatch(1)
    private val started = ArrayList<Thread>()

    private class Recorder : DebugFrontend {
        override val label = "recorder"
        val events = LinkedBlockingQueue<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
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
    }

    private inner class ScriptThread(val target: DebugTarget, val sourceName: String, private val source: String) : Thread("script-$sourceName") {

        @Volatile
        var error: Throwable? = null

        override fun run() {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                target.install(cx)
                val scope = cx.initStandardObjects()
                ScriptableObject.putProperty(scope, "flag", Context.javaToJS(flag, scope))
                ScriptableObject.putProperty(scope, "counts", Context.javaToJS(counts, scope))
                ScriptableObject.putProperty(scope, "gate", Context.javaToJS(gate, scope))
                cx.evaluateString(scope, source, sourceName, 1, null)
            } catch (e: Throwable) {
                error = e
            } finally {
                target.threadLeft(this)
                Context.exit()
            }
        }
    }

    private fun start(target: DebugTarget, sourceName: String, source: String) = ScriptThread(target, sourceName, source).also {
        started += it
        it.start()
    }

    // Line 2 counts, line 5 calls, line 6 sleeps. zh-CN: 第 2 行计数, 第 5 行调用, 第 6 行休眠.
    private fun counter(index: Int) = """
        function tick() {
          counts.incrementAndGet($index);
        }
        while (flag.get()) {
          tick();
          java.lang.Thread.sleep(2);
        }
    """.trimIndent()

    private fun startCounters(target: DebugTarget): List<ScriptThread> = (0..2).map { start(target, "t$it.js", counter(it)) }

    private fun waitUntil(timeoutMillis: Long = 5_000, message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError(message)
            Thread.sleep(5)
        }
    }

    private fun DebugTarget.state(thread: Thread) = threads().first { it.javaName == thread.name }.state

    private fun waitCounting(threads: List<ScriptThread>) {
        val before = IntArray(3) { counts[it] }
        waitUntil(message = "counters do not run") { (0..2).all { counts[it] > before[it] + 2 } && threads.all { it.isAlive } }
    }

    @After
    fun tearDown() {
        flag.set(false)
        gate.countDown()
        started.forEach { it.join(5_000) }
    }

    @Test(timeout = 30_000)
    fun pauseAllStopsTheOtherThreadsWithinOneLine() {
        val target = DebugTarget(null, 1, "t0.js")
        val threads = startCounters(target)
        waitCounting(threads)
        val recorder = Recorder()
        val session = target.attach(recorder, stopAllThreads = true)
        val atStop = IntArray(3)
        val snapshot = object : DebugEventListener {
            override fun onEvent(event: DebugEvent) {
                if (event is DebugEvent.Stopped && event.reason == StopReason.BREAKPOINT) (0..2).forEach { atStop[it] = counts[it] }
            }
        }
        target.addListener(snapshot)
        session.setBreakpoints("t0.js", breakpointsAt(2))

        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.BREAKPOINT, stopped.reason)
        assertEquals("t0.js", stopped.sourceName)
        assertEquals(2, stopped.line)
        assertTrue(stopped.allThreadsStopped)
        waitUntil(message = "the other threads do not stop") { target.threads().all { it.state == DebugThreadState.STOPPED } }
        val stoppedCounts = IntArray(3) { counts[it] }
        assertEquals(atStop[0], stoppedCounts[0])
        assertTrue("t1 ran ${stoppedCounts[1] - atStop[1]} lines on", stoppedCounts[1] - atStop[1] <= 1)
        assertTrue("t2 ran ${stoppedCounts[2] - atStop[2]} lines on", stoppedCounts[2] - atStop[2] <= 1)
        Thread.sleep(100)
        assertEquals(stoppedCounts.toList(), (0..2).map { counts[it] })

        val info = target.threads().first { it.id == stopped.threadId }
        assertEquals(StopReason.BREAKPOINT, info.stopReason)
        assertEquals(2, info.line)
        assertEquals(listOf("tick", "<anonymous>"), session.stackTrace(stopped.threadId).map { it.functionName })
        target.removeListener(snapshot)

        session.setBreakpoints("t0.js", emptyList())
        session.resume(stopped.threadId)
        recorder.next<DebugEvent.Continued> { it.allThreadsContinued }
        waitCounting(threads)
        assertTrue(target.threads().all { it.state != DebugThreadState.STOPPED })
        assertTrue(threads.all { it.error == null })
    }

    @Test(timeout = 30_000)
    fun aStepReleasesOnlyTheSteppedThread() {
        val target = DebugTarget(null, 2, "t0.js")
        val threads = startCounters(target)
        waitCounting(threads)
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("t0.js", breakpointsAt(5))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(5, stopped.line)
        session.setBreakpoints("t0.js", emptyList())
        waitUntil(message = "the other threads do not stop") { target.threads().all { it.state == DebugThreadState.STOPPED } }
        val before = IntArray(3) { counts[it] }

        session.step(stopped.threadId, StepKind.OVER)
        val stepped = recorder.next<DebugEvent.Stopped> { it.reason == StopReason.STEP }
        assertEquals(stopped.threadId, stepped.threadId)
        assertEquals(6, stepped.line)
        assertEquals(before[0] + 1, counts[0])
        assertEquals(before[1], counts[1])
        assertEquals(before[2], counts[2])

        // The condition of the loop may or may not have a line of its own. zh-CN: 循环条件不一定单独产生行事件.
        var line = stepped.line
        var steps = 0
        while (line != 5 && steps++ < 3) {
            session.step(stopped.threadId, StepKind.OVER)
            line = recorder.next<DebugEvent.Stopped> { it.reason == StopReason.STEP }.line
        }
        assertEquals(5, line)
        session.step(stopped.threadId, StepKind.INTO)
        var inside = recorder.next<DebugEvent.Stopped> { it.reason == StopReason.STEP }
        // The provisional step stops at the declaration line first (spike report 2.1); P1.4 decides whether to skip it.
        // zh-CN: 临时的单步先停在声明行 (spike 报告 2.1); 是否跳过由 P1.4 决定.
        assertEquals(1, inside.line)
        session.step(stopped.threadId, StepKind.INTO)
        inside = recorder.next<DebugEvent.Stopped> { it.reason == StopReason.STEP }
        assertEquals(2, inside.line)
        assertEquals(listOf("tick", "<anonymous>"), session.stackTrace(stopped.threadId).map { it.functionName })
        session.step(stopped.threadId, StepKind.OUT)
        assertEquals(6, recorder.next<DebugEvent.Stopped> { it.reason == StopReason.STEP }.line)
        assertEquals(before[1], counts[1])
        assertEquals(before[2], counts[2])
        assertTrue(target.threads().all { it.state == DebugThreadState.STOPPED })

        session.resume()
        waitCounting(threads)
    }

    @Test(timeout = 30_000)
    fun currentThreadOnlyLetsTheOthersRun() {
        val target = DebugTarget(null, 3, "t0.js")
        val threads = startCounters(target)
        waitCounting(threads)
        val recorder = Recorder()
        val session = target.attach(recorder, stopAllThreads = false)
        session.setBreakpoints("t0.js", breakpointsAt(2))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertFalse(stopped.allThreadsStopped)
        session.setBreakpoints("t0.js", emptyList())
        val before = IntArray(3) { counts[it] }

        Thread.sleep(100)
        assertEquals(before[0], counts[0])
        assertTrue(counts[1] > before[1] + 2)
        assertTrue(counts[2] > before[2] + 2)
        val states = target.threads().associate { it.id to it.state }
        assertEquals(DebugThreadState.STOPPED, states[stopped.threadId])
        assertEquals(2, states.values.count { it == DebugThreadState.RUNNING })

        // A step in this mode also leaves the others running. zh-CN: 此模式下的步进同样让其他线程继续运行.
        val running = target.threads().first { it.id != stopped.threadId }.id
        assertEquals(DebugError.NOT_STOPPED, assertThrows(DebugException::class.java) { session.step(running, StepKind.OVER) }.error)
        session.step(stopped.threadId, StepKind.OVER)
        assertEquals(StopReason.STEP, recorder.next<DebugEvent.Stopped>().reason)
        val afterStep = IntArray(3) { counts[it] }
        Thread.sleep(50)
        assertTrue(counts[1] > afterStep[1])

        session.resume(stopped.threadId)
        val continued = recorder.next<DebugEvent.Continued>()
        assertFalse(continued.allThreadsContinued)
        waitCounting(threads)
    }

    @Test(timeout = 30_000)
    fun pauseStopsTheRunningThreadsAndShowsBlockedOnes() {
        val target = DebugTarget(null, 4, "t0.js")
        val threads = startCounters(target).take(2) + start(target, "blocked.js", "gate.await();\ncounts.incrementAndGet(2);\n")
        waitUntil(message = "threads do not start") { target.threads().size == 4 && threads.last().state == Thread.State.WAITING }
        val recorder = Recorder()
        val session = target.attach(recorder)

        session.pause()
        val paused = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.PAUSE, paused.reason)
        val blocked = threads.last()
        waitUntil(message = "the counters do not stop") {
            target.threads().count { it.state == DebugThreadState.STOPPED } == 3
        }
        assertEquals(DebugThreadState.RUNNING_BLOCKED, target.state(blocked))
        assertNull(recorder.events.firstOrNull { it is DebugEvent.Stopped })

        gate.countDown()
        waitUntil(message = "the blocked thread does not stop at its next line") { target.state(blocked) == DebugThreadState.STOPPED }
        val info = target.threads().first { it.javaName == blocked.name }
        assertEquals(2, info.line)
        assertEquals("blocked.js", info.sourceName)

        session.resume()
        blocked.join(5_000)
        assertFalse(blocked.isAlive)
        recorder.next<DebugEvent.ThreadExited> { it.threadId == info.id }
    }

    @Test(timeout = 30_000)
    fun theStackIsKeptBeforeAFrontendAttaches() {
        val target = DebugTarget(null, 5, "stack.js")
        val thread = start(
            target, "stack.js", """
            function inner() {
              gate.await();
              counts.incrementAndGet(0);
            }
            function outer() {
              inner();
            }
            outer();
        """.trimIndent()
        )
        waitUntil(message = "the thread does not block") { thread.state == Thread.State.WAITING }
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.pause()
        gate.countDown()
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(3, stopped.line)
        val frames = session.stackTrace(stopped.threadId)
        assertEquals(listOf("inner", "outer", "<anonymous>"), frames.map { it.functionName })
        assertEquals(listOf(3, 6, 8), frames.map { it.line })
        session.detach()
        thread.join(5_000)
        assertNull(thread.error)
        assertEquals(1, counts[0])
    }

    @Test(timeout = 30_000)
    fun threadIdsStayTheSameForAJavaThread() {
        val target = DebugTarget(null, 6, "ids.js")
        val recorder = Recorder()
        target.attach(recorder)
        val ids = ArrayList<Int>()
        val worker = Thread {
            repeat(2) {
                val cx = factory.enterContext()
                try {
                    cx.isInterpretedMode = true
                    target.install(cx)
                    ids += target.threads().single().id
                    cx.evaluateString(cx.initStandardObjects(), "1 + 1", "ids.js", 1, null)
                } finally {
                    target.threadLeft(Thread.currentThread())
                    Context.exit()
                }
            }
        }
        worker.start()
        worker.join(5_000)
        assertEquals(2, ids.size)
        assertEquals(ids[0], ids[1])
        val other = start(target, "ids.js", "1")
        other.join(5_000)
        val events = recorder.events.toList()
        val startedIds = events.filterIsInstance<DebugEvent.ThreadStarted>().map { it.threadId }
        assertEquals(listOf(ids[0], ids[0]), startedIds.take(2))
        assertNotEquals(ids[0], startedIds[2])
        assertEquals(startedIds, events.filterIsInstance<DebugEvent.ThreadExited>().map { it.threadId })
        assertTrue(events.filterIsInstance<DebugEvent.ThreadStarted>()[0].name.endsWith("(thread)"))
        assertEquals(listOf("ids.js"), target.loadedSources)
    }

    @Test(timeout = 30_000)
    fun aDebuggerStatementStopsOnlyWhileAttached() {
        val target = DebugTarget(null, 7, "dbg.js")
        val first = start(target, "dbg.js", "counts.incrementAndGet(0);\ndebugger;\ncounts.incrementAndGet(0);\n")
        first.join(5_000)
        assertEquals(2, counts[0])

        val recorder = Recorder()
        val session = target.attach(recorder)
        start(target, "dbg.js", "counts.incrementAndGet(1);\ndebugger;\ncounts.incrementAndGet(1);\n")
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.DEBUGGER_STATEMENT, stopped.reason)
        // The fork reports the line of the statement before the stop (Q31.1). zh-CN: fork 在停下前报告该语句所在行 (Q31.1).
        assertEquals(2, stopped.line)
        assertEquals(1, counts[1])
        session.resume()
        waitUntil(message = "the script does not go on") { counts[1] == 2 }
    }

    // Captures a continuation in `f`, resumes it, then runs another script on the same thread (Q31.2).
    // zh-CN: 在 `f` 中捕获续延并恢复, 然后在同一线程上运行另一个脚本 (Q31.2).
    private inner class ContinuationThread(val target: DebugTarget) : Thread("script-cont") {

        @Volatile
        var error: Throwable? = null

        override fun run() {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                target.install(cx)
                val scope = cx.initStandardObjects()
                ScriptableObject.putProperty(scope, "counts", Context.javaToJS(counts, scope))
                // The fork calls `Callable.call` with a `VarScope`, so the old four-argument `BaseFunction.call` override is not used.
                // zh-CN: fork 以 `VarScope` 调用 `Callable.call`, 旧的四参数 `BaseFunction.call` 覆写不会被调用.
                val capture = LambdaFunction(scope, "capture", 0, SerializableCallable { c, _, _, _ -> throw c.captureContinuation() })
                ScriptableObject.putProperty(scope, "capture", capture)
                val source = """
                    function f() {
                      capture();
                      counts.incrementAndGet(2);
                    }
                """.trimIndent()
                cx.evaluateString(scope, source, "cont.js", 1, null)
                val f = ScriptableObject.getProperty(scope, "f") as Function
                val pending = try {
                    cx.callFunctionWithContinuations(f, scope, emptyArray())
                    throw AssertionError("no continuation captured")
                } catch (e: ContinuationPending) {
                    e
                }
                cx.resumeContinuation(pending.continuation, scope, null)
                cx.evaluateString(scope, "counts.incrementAndGet(2);", "after.js", 1, null)
            } catch (e: Throwable) {
                error = e
            } finally {
                target.threadLeft(this)
                Context.exit()
            }
        }
    }

    @Test(timeout = 30_000)
    fun aResumedContinuationKeepsItsFrame() {
        val target = DebugTarget(null, 11, "cont.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("cont.js", breakpointsAt(3))
        session.setBreakpoints("after.js", breakpointsAt(1))
        val thread = ContinuationThread(target).also {
            started += it
            it.start()
        }

        // The fork enters the frame again on resume (Q31.2): the stack shows `f` at the line after the capture.
        // zh-CN: fork 在恢复时重新进入该帧 (Q31.2): 调用栈显示 `f` 位于捕获点的下一行.
        val resumed = try {
            recorder.next<DebugEvent.Stopped> { it.sourceName == "cont.js" }
        } catch (e: AssertionError) {
            throw AssertionError("no stop after the resume; script error: ${thread.error}", thread.error ?: e)
        }
        assertEquals(3, resumed.line)
        assertEquals(listOf("f" to 3), session.stackTrace(resumed.threadId).map { it.functionName to it.line })
        session.resume()

        // No frame is left over after the continuation: the next script has its own frame only.
        // zh-CN: 续延结束后不留残余帧: 下一个脚本只有它自己的帧.
        val after = try {
            recorder.next<DebugEvent.Stopped> { it.sourceName == "after.js" }
        } catch (e: AssertionError) {
            thread.join(1_000)
            throw AssertionError("no stop in the next script; alive=${thread.isAlive} count=${counts[2]} script error: ${thread.error}", thread.error ?: e)
        }
        assertEquals(1, session.stackTrace(after.threadId).size)
        session.resume()
        thread.join(5_000)
        assertNull(thread.error)
        assertEquals(2, counts[2])
    }

    @Test(timeout = 30_000)
    fun interruptingAStoppedThreadEndsItsScriptCode() {
        val target = DebugTarget(null, 8, "t0.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("t0.js", breakpointsAt(2))
        val thread = start(target, "t0.js", counter(0))
        recorder.next<DebugEvent.Stopped>()

        thread.interrupt()
        thread.join(5_000)
        assertFalse(thread.isAlive)
        assertTrue(generateSequence(thread.error) { it.cause }.any { it is ScriptInterruptedException })
    }

    @Test(timeout = 30_000)
    fun closingTheTargetReleasesStoppedThreadsAndDropsTheDebugger() {
        val target = DebugTarget(null, 9, "t0.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("t0.js", breakpointsAt(2))
        val thread = start(target, "t0.js", counter(0))
        recorder.next<DebugEvent.Stopped>()

        target.close()
        recorder.next<DebugEvent.TargetExited>()
        assertFalse(session.isActive)
        val before = counts[0]
        waitUntil(message = "the thread does not run on") { counts[0] > before + 2 }
        assertEquals(emptyList<DebugThreadInfo>(), target.threads())
        flag.set(false)
        thread.join(5_000)
        assertNull(thread.error)
    }

    @Test
    fun theDebuggerOfTheEditorKeepsItsContext() {
        val target = DebugTarget(null, 10, "x.js")
        val cx = factory.enterContext()
        try {
            val editor = object : org.mozilla.javascript.debug.Debugger {
                override fun getFrame(cx: Context, fnOrScript: org.mozilla.javascript.debug.DebuggableScript) = null
            }
            cx.setDebugger(editor, "editor")
            target.install(cx)
            assertSame(editor, cx.debugger)
            assertEquals(emptyList<DebugThreadInfo>(), target.threads())

            cx.setDebugger(null, null)
            target.install(cx)
            assertSame(target.debugger, cx.debugger)
            target.close()
            target.install(cx)
            assertNull(cx.debugger)
        } finally {
            Context.exit()
        }
    }

}

// Breakpoints without conditions at [lines]. zh-CN: 在 [lines] 各行设置不带条件的断点.
private fun breakpointsAt(vararg lines: Int) = lines.map { BreakpointRequest(it) }
