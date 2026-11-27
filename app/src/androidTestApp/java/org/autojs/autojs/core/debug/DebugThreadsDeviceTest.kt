package org.autojs.autojs.core.debug

import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the thread model of the debug core (3-Probe Debugger ROADMAP P1.2): a script whose main thread and two
 * child threads each count at a line with a breakpoint; "pause all" stops the others within one line, "current thread only"
 * lets them count, a step releases only the stepped thread. Also the Java threads of Q36 (a) and the absence of hooks while
 * debugging is off (P1.1).
 * zh-CN: 调试核心线程模型的设备验收 (3-Probe Debugger ROADMAP P1.2): 脚本的主线程与两个子线程各在一行带断点的代码处计数; "全部暂停" 让其他线程在 1 行内停下,
 * "仅当前线程" 让它们继续计数, 单步只放行被单步的线程. 另含 Q36 (a) 的 Java 线程, 以及调试关闭时没有钩子 (P1.1).
 */
class DebugThreadsDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val events = LinkedBlockingQueue<DebugEvent>()
        val onStopped = AtomicReference<(DebugEvent.Stopped) -> Unit>()
        override fun onEvent(event: DebugEvent) {
            if (event is DebugEvent.Stopped) onStopped.get()?.invoke(event)
            events += event
        }

        fun awaitStopped(timeoutMs: Long = 10_000, predicate: (DebugEvent.Stopped) -> Boolean): DebugEvent.Stopped {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS) ?: throw AssertionError("no matching Stopped event within $timeoutMs ms")
                if (event is DebugEvent.Stopped && predicate(event)) return event
            }
        }
    }

    private class Targets : DebugCoreListener {
        val registered = LinkedBlockingQueue<DebugTarget>()
        val unregistered = LinkedBlockingQueue<DebugTarget>()
        override fun onTargetRegistered(target: DebugTarget) {
            registered += target
        }

        override fun onTargetUnregistered(target: DebugTarget) {
            unregistered += target
        }

        fun take(executionId: Int, queue: LinkedBlockingQueue<DebugTarget> = registered): DebugTarget {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                val target = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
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

    private fun snapshot(counts: AtomicLongArray) = LongArray(counts.length()) { counts[it] }

    private fun awaitAll(timeoutMs: Long, what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("$what within $timeoutMs ms")
            Thread.sleep(10)
        }
    }

    // Which counter a stopped thread drives, from the loop line in its stack.
    // zh-CN: 由栈中的循环行判断已停下的线程驱动哪个计数器.
    private fun counterOf(session: DebugSession, threadId: Int, loops: Map<Int, Int>): Int =
        session.stackTrace(threadId).firstNotNullOfOrNull { loops[it.line] }
            ?: throw AssertionError("thread $threadId stopped outside the loops: ${session.stackTrace(threadId)}")

    @Test
    fun mainAndTwoChildThreadsFollowTheModes() {
        val service = ScriptEngineService.getInstance()
        val baseline = service.globalScriptExecutionListenerCount
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        assertEquals(baseline + 1, service.globalScriptExecutionListenerCount)
        val run = start("p12-threads", COUNTERS)
        try {
            val target = targets.take(run.execution.id)
            val exited = CountDownLatch(1)
            target.addListener { if (it is DebugEvent.TargetExited) exited.countDown() }
            val counts = run.awaitProperty<AtomicLongArray>("p12.counts")
            val flag = run.awaitProperty<AtomicBoolean>("p12.flag")
            // A thread that has not reached its loop yet would follow at its declaration line (spike 2.1), so wait for all three.
            // zh-CN: 尚未进入循环的线程会在声明行跟随停下 (spike 2.1), 所以先等三个线程都在计数.
            awaitAll(10_000, "all three threads count") { (0..2).all { counts[it] > 0 } }
            assertTrue("the main script was not loaded as ${target.sourceName}: ${target.loadedSources}", target.sourceName in target.loadedSources)
            val source = target.sourceName
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            val loops = mapOf(19 to 0, 20 to 0, 10 to 1, 11 to 1, 15 to 2, 16 to 2)

            // 1. Pause all: the first breakpoint stops everything, the others within one line.
            // zh-CN: 1. 全部暂停: 第一个命中的断点让全部线程停下, 其他线程在 1 行内停下.
            val atFirstStop = AtomicReference<LongArray>()
            frontend.onStopped.set { if (atFirstStop.get() == null) atFirstStop.set(snapshot(counts)) }
            session.setBreakpoints(source, breakpointsAt(20, 11, 16))
            val first = frontend.awaitStopped { it.reason == StopReason.BREAKPOINT }
            frontend.onStopped.set(null)
            awaitAll(2_000, "all three threads stop") { session.threads().count { it.state == DebugThreadState.STOPPED } == 3 }
            val threads = session.threads()
            assertEquals(3, threads.size)
            val stoppedAt = snapshot(counts)
            val firstCounter = counterOf(session, first.threadId, loops)
            for (thread in threads) {
                val counter = counterOf(session, thread.id, loops)
                if (counter != firstCounter) assertTrue("thread ${thread.name} ran more than one line", stoppedAt[counter] - atFirstStop.get()[counter] <= 1)
            }
            Thread.sleep(300)
            assertTrue("a thread counted while all were stopped", snapshot(counts).contentEquals(stoppedAt))
            assertEquals(1, threads.count { it.role == DebugThreadRole.MAIN && it.name.endsWith("(main)") })
            assertEquals(2, threads.count { it.role == DebugThreadRole.WORKER && it.name.endsWith("(worker)") })
            val ids = threads.map { it.id }.toSet()
            Log.i(TAG, "PASS pause-all delta=${threads.map { stoppedAt[counterOf(session, it.id, loops)] - atFirstStop.get()[counterOf(session, it.id, loops)] }}")

            // 2. A step releases only the stepped thread.
            // zh-CN: 2. 单步只放行被单步的线程.
            repeat(4) {
                val before = snapshot(counts)
                session.step(first.threadId, StepKind.OVER)
                frontend.awaitStopped { it.threadId == first.threadId && it.reason == StopReason.STEP }
                val after = snapshot(counts)
                for (i in 0 until 3) if (i != firstCounter) assertEquals("counter $i changed during a step", before[i], after[i])
                assertTrue(after[firstCounter] - before[firstCounter] <= 1)
                assertEquals(3, session.threads().count { it.state == DebugThreadState.STOPPED })
            }
            Log.i(TAG, "PASS step-isolation steps=4")

            // 3. Resume all.
            session.setBreakpoints(source, emptyList())
            val resumed = snapshot(counts)
            session.resume()
            awaitAll(2_000, "all counters move after resume") { snapshot(counts).withIndex().all { (i, c) -> c > resumed[i] } }

            // 4. Current thread only: the others keep counting, also during a step.
            // zh-CN: 4. 仅当前线程: 其他线程继续计数, 单步期间也是.
            session.stopAllThreads = false
            frontend.events.clear()
            session.setBreakpoints(source, breakpointsAt(16))
            val childStop = frontend.awaitStopped { it.reason == StopReason.BREAKPOINT }
            assertFalse(childStop.allThreadsStopped)
            assertEquals(2, counterOf(session, childStop.threadId, loops))
            val heldAt = snapshot(counts)
            Thread.sleep(300)
            val heldLater = snapshot(counts)
            assertEquals("the stopped child counted", heldAt[2], heldLater[2])
            assertTrue("main stopped counting: ${heldAt.toList()} -> ${heldLater.toList()}", heldLater[0] - heldAt[0] >= 10)
            assertTrue("the other child stopped counting", heldLater[1] - heldAt[1] >= 10)
            session.setBreakpoints(source, emptyList())
            session.step(childStop.threadId, StepKind.OVER)
            frontend.awaitStopped { it.threadId == childStop.threadId && it.reason == StopReason.STEP }
            assertEquals(1, session.threads().count { it.state == DebugThreadState.STOPPED })
            val others = snapshot(counts)
            Thread.sleep(200)
            assertTrue("the others stopped during the step", snapshot(counts)[0] > others[0])
            session.resume(childStop.threadId)
            Log.i(TAG, "PASS current-only main+${heldLater[0] - heldAt[0]} child+${heldLater[1] - heldAt[1]}")

            // 5. Pause request: every thread stops, sleeping ones at their next line.
            // zh-CN: 5. 暂停请求: 全部线程停下, 正在 sleep 的在其下一行停下.
            session.stopAllThreads = true
            frontend.events.clear()
            session.pause()
            frontend.awaitStopped { it.reason == StopReason.PAUSE }
            awaitAll(2_000, "pause stops all three threads") { session.threads().count { it.state == DebugThreadState.STOPPED } == 3 }
            val paused = snapshot(counts)
            Thread.sleep(300)
            assertTrue("a thread counted while paused", snapshot(counts).contentEquals(paused))
            assertEquals("thread ids changed", ids, session.threads().map { it.id }.toSet())
            Log.i(TAG, "PASS pause")

            // 6. Detaching lets the stopped threads run; ending the script ends the target (T32).
            // zh-CN: 6. 断开后已停下的线程恢复运行; 脚本结束时目标随之结束 (T32).
            session.detach()
            assertFalse(session.isActive)
            awaitAll(2_000, "all counters move after detach") { snapshot(counts).withIndex().all { (i, c) -> c > paused[i] } }
            flag.set(false)
            run.finish()
            assertTrue("no TargetExited", exited.await(5, TimeUnit.SECONDS))
            assertSame(target, targets.take(run.execution.id, targets.unregistered))
            assertNull(DebugCore.instance.target(run.execution.id))
            assertNull(run.engine.debugTarget)
            Log.i(TAG, "PASS target-exited")
        } finally {
            run.stop()
            lease.close()
        }
        assertEquals("ScriptEngineService kept a listener", baseline, service.globalScriptExecutionListenerCount)
        assertFalse(DebugCore.instance.isEnabled)
    }

    @Test
    fun javaThreadsOfAScriptAreDebugged() {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start("q36-threads", JAVA_THREADS)
        try {
            val target = targets.take(run.execution.id)
            val engines = run.awaitProperty<ConcurrentHashMap<String, Any>>("q36.engines")
            val flag = run.awaitProperty<AtomicBoolean>("q36.flag")
            awaitAll(5_000, "both Java threads run") { engines.size == 2 }
            assertSame("a Runnable thread runs without its engine", run.engine, engines["runnable"])
            assertSame("a function thread runs without its engine", run.engine, engines["function"])
            val frontend = Recorder("device")
            val session = target.attach(frontend, stopAllThreads = false)
            session.setBreakpoints(target.sourceName, breakpointsAt(13, 21))
            val lines = HashMap<Int, Int>()
            while (lines.size < 2) {
                val stop = frontend.awaitStopped { it.reason == StopReason.BREAKPOINT }
                lines[stop.threadId] = stop.line
            }
            assertEquals(setOf(13, 21), lines.values.toSet())
            val infos = session.threads().filter { it.id in lines.keys }
            assertTrue(infos.all { it.role == DebugThreadRole.OTHER && it.name.endsWith("(thread)") })
            session.setBreakpoints(target.sourceName, emptyList())
            session.resume()
            flag.set(false)
            run.finish()
            Log.i(TAG, "PASS q36-java-threads")
        } finally {
            run.stop()
            lease.close()
        }
    }

    @Test
    fun withDebuggingOffNothingIsHooked() {
        val service = ScriptEngineService.getInstance()
        assertFalse(DebugCore.instance.isEnabled)
        val baseline = service.globalScriptExecutionListenerCount
        val run = start("p11-off", DEBUGGING_OFF)
        try {
            run.finish()
            val debuggers = run.awaitProperty<ConcurrentHashMap<String, String>>("off.debuggers")
            assertEquals(mapOf("main" to "none", "worker" to "none", "java" to "none"), debuggers.toMap())
            assertNull(run.engine.debugTarget)
            assertEquals(emptyList<DebugTarget>(), DebugCore.instance.targets())
            assertEquals(baseline, service.globalScriptExecutionListenerCount)
            Log.i(TAG, "PASS debugging-off")
        } finally {
            run.stop()
        }
    }

    private companion object {

        const val TAG = "DebugThreadsDeviceTest"

        // Line numbers matter: main counts at 20, the children at 11 and 16.
        // zh-CN: 行号有意义: 主线程在第 20 行计数, 子线程在第 11 与 16 行.
        val COUNTERS = """
            var counts = new java.util.concurrent.atomic.AtomicLongArray(3);
            var flag = new java.util.concurrent.atomic.AtomicBoolean(true);
            runtime.putProperty("p12.counts", counts);
            runtime.putProperty("p12.flag", flag);
            function work(i) {
                counts.incrementAndGet(i);
                java.lang.Thread.sleep(2);
            }
            var a = threads.start(function () {
                while (flag.get()) {
                    work(1);
                }
            });
            var b = threads.start(function () {
                while (flag.get()) {
                    work(2);
                }
            });
            while (flag.get()) {
                work(0);
            }
            a.join();
            b.join();
        """.trimIndent()

        // Line numbers matter: the Java threads count at 13 and 21.
        // zh-CN: 行号有意义: 两个 Java 线程分别在第 13 与 21 行计数.
        val JAVA_THREADS = """
            var counts = new java.util.concurrent.atomic.AtomicLongArray(2);
            var flag = new java.util.concurrent.atomic.AtomicBoolean(true);
            var engines = new java.util.concurrent.ConcurrentHashMap();
            runtime.putProperty("q36.flag", flag);
            function current() {
                return org.mozilla.javascript.Context.getCurrentContext().getRhinoJavaScriptEngine() || "none";
            }
            var a = new java.lang.Thread(new java.lang.Runnable({
                run: function () {
                    engines.put("runnable", current());
                    while (flag.get()) {
                        java.lang.Thread.sleep(2);
                        counts.incrementAndGet(0);
                    }
                },
            }));
            var b = new java.lang.Thread(function () {
                engines.put("function", current());
                while (flag.get()) {
                    java.lang.Thread.sleep(2);
                    counts.incrementAndGet(1);
                }
            });
            runtime.putProperty("q36.engines", engines);
            a.start();
            b.start();
            a.join();
            b.join();
        """.trimIndent()

        val DEBUGGING_OFF = """
            var debuggers = new java.util.concurrent.ConcurrentHashMap();
            function record(key) {
                debuggers.put(key, String(org.mozilla.javascript.Context.getCurrentContext().getDebugger() || "none"));
            }
            record("main");
            threads.start(function () { record("worker"); }).join();
            var t = new java.lang.Thread(function () { record("java"); });
            t.start();
            t.join();
            runtime.putProperty("off.debuggers", debuggers);
        """.trimIndent()

    }

}

// Breakpoints without conditions at [lines]. zh-CN: 在 [lines] 各行设置不带条件的断点.
private fun breakpointsAt(vararg lines: Int) = lines.map { BreakpointRequest(it) }
