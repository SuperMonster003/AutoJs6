package org.autojs.autojs.ui.edit.debug

import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugProgram
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugTargetState
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.model.script.Scripts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the debugger of the editor as a frontend of the debug core (3-Probe Debugger ROADMAP P1.9): the run of
 * the editor (`Scripts.runWithBroadcastSenderInteractive`) carries the request; values, steps and resumes are driven from the
 * main thread; breakpoints of a child thread and of a timer callback stop; a run controlled by another frontend is told.
 *
 * The first case keeps the constraint the former toolbar noted ("converting it to Kotlin causes FAILED ASSERTION at
 * Dim.interrupted"): a Kotlin frontend that evaluates, steps and resumes from the main thread while the script is stopped must
 * not fail and must not block the main thread.
 *
 * zh-CN: 编辑器调试器作为调试核心前端的设备验收 (3-Probe Debugger ROADMAP P1.9): 编辑器的运行入口 (`Scripts.runWithBroadcastSenderInteractive`)
 * 带上请求; 求值, 单步与继续都从主线程发起; 子线程与定时器回调里的断点会停下; 由其他前端控制的运行会被识别.
 *
 * 第一个用例保留原工具栏注释所述的约束 ("转为 Kotlin 会在 Dim.interrupted 处触发断言失败"): Kotlin 前端在脚本停下时从主线程求值, 单步并继续, 不得失败, 也不得阻塞主线程.
 */
class EditorDebuggerDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var directory: File
    private lateinit var script: File
    private lateinit var report: File
    private val debuggers = mutableListOf<EditorDebugger>()

    /** What [EditorDebugger.Listener] told, in order; every call must come on the main thread. */
    private class Recorder : EditorDebugger.Listener {
        val events = LinkedBlockingQueue<Any>()
        val offMainThread = AtomicBoolean()

        override fun onStopped(stop: EditorDebugger.Stop) {
            if (Looper.myLooper() != Looper.getMainLooper()) offMainThread.set(true)
            events += stop
        }

        override fun onContinued() {
            if (Looper.myLooper() != Looper.getMainLooper()) offMainThread.set(true)
            events += CONTINUED
        }

        /** Stops of the UI thread that went on at once (Q111 B), apart from [events]. */
        val uiThreadStops = LinkedBlockingQueue<EditorDebugger.Stop>()

        override fun onUiThreadContinued(stop: EditorDebugger.Stop) {
            if (Looper.myLooper() != Looper.getMainLooper()) offMainThread.set(true)
            uiThreadStops += stop
        }

        fun awaitUiThreadStop(line: Int, timeoutMs: Long = 15_000): EditorDebugger.Stop {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val stop = uiThreadStops.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no notice of the UI thread at line $line within $timeoutMs ms")
                if (stop.line == line) return stop
            }
        }

        fun awaitStop(timeoutMs: Long = 15_000): EditorDebugger.Stop {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS) ?: throw AssertionError("no stop within $timeoutMs ms")
                if (event is EditorDebugger.Stop) return event
            }
        }

        fun awaitContinued(timeoutMs: Long = 15_000) {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS) ?: throw AssertionError("no continue within $timeoutMs ms")
                if (event === CONTINUED) return
                if (event is EditorDebugger.Stop) throw AssertionError("stopped at ${event.line} instead of continuing")
            }
        }

        companion object {
            val CONTINUED = Any()
        }
    }

    private class Remote(override val label: String) : DebugFrontend {
        override fun onEvent(event: DebugEvent) = Unit
    }

    @Before
    fun setUp() {
        directory = File(context.cacheDir, "editor-debugger-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        report = File(directory, "report.txt")
        script = File(directory, "editor-debugged.js")
        script.writeText(SCRIPT.replace("REPORT", "'" + report.absolutePath + "'"))
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync { debuggers.forEach { it.detach() } }
        directory.deleteRecursively()
    }

    private fun <T> onMain(block: () -> T): T {
        val value = AtomicReference<T>()
        instrumentation.runOnMainSync { value.set(block()) }
        return value.get()
    }

    // Starts the script as the toolbar does: prepare, the run of the editor with the request, then start.
    // zh-CN: 与工具栏相同地启动脚本: prepare, 带请求的编辑器运行, 然后 start.
    private fun startDebugging(recorder: Recorder, lines: List<Int>): Pair<EditorDebugger, ScriptExecution> {
        val debugger = EditorDebugger(recorder)
        debuggers += debugger
        val request = debugger.prepare(script.path)
        val execution = Scripts.runWithBroadcastSenderInteractive(
            context = context,
            file = script,
            workingDirectory = directory.path,
            overriddenFullPath = script.path,
            debugRequest = request,
        )
        assertNotNull("the editor run did not start", execution)
        assertTrue("the run did not take the request", onMain { debugger.start(request, lines) })
        return debugger to execution!!
    }

    private fun evaluate(debugger: EditorDebugger, expression: String, context: EvaluateContext): String? {
        val result = AtomicReference<String?>()
        val done = CountDownLatch(1)
        instrumentation.runOnMainSync {
            debugger.evaluate(expression, context) {
                result.set(it)
                done.countDown()
            }
        }
        assertTrue("no result for an evaluation", done.await(10, TimeUnit.SECONDS))
        return result.get()
    }

    private fun awaitReport(): String {
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            if (report.isFile && report.length() > 0) return report.readText()
            Thread.sleep(50)
        }
        throw AssertionError("the script wrote no report")
    }

    private fun <T> awaitProperty(execution: ScriptExecution, key: String): T {
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            @Suppress("UNCHECKED_CAST")
            ((execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(key) as T?)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("the script did not publish $key")
    }

    // The main thread takes a message within [timeoutMs]: it is not held by a stopped script.
    // zh-CN: 主线程在 [timeoutMs] 内处理一条消息: 没有被停下的脚本占住.
    private fun assertMainThreadFree(timeoutMs: Long = 5_000) {
        val done = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { done.countDown() }
        assertTrue("the main thread is held", done.await(timeoutMs, TimeUnit.MILLISECONDS))
    }

    private fun awaitNoTarget(executionId: Int) {
        val deadline = System.currentTimeMillis() + 10_000
        while (DebugCore.instance.targets().any { it.executionId == executionId && !it.isClosed }) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("the target of $executionId did not end")
            Thread.sleep(50)
        }
    }

    /**
     * The constraint of the former toolbar, kept for the frontend of the core: evaluations, a step and a resume from the main
     * thread while the script is stopped. zh-CN: 原工具栏的约束, 为调试核心的前端保留: 脚本停下时从主线程求值, 单步并继续.
     */
    @Test
    fun kotlinFrontendEvaluatesStepsAndResumesFromTheMainThread() {
        val recorder = Recorder()
        val (debugger, execution) = startDebugging(recorder, listOf(LINE_MAIN))
        val name = DebugSourceNames.normalize(script.path)
        assertEquals(name, debugger.currentSource)

        val stop = recorder.awaitStop()
        assertEquals(name, stop.sourceName)
        assertEquals(LINE_MAIN, stop.line)
        assertNull("the editor shows this source already", stop.sourceText)
        assertNull("not an exception stop", stop.message)

        assertEquals("41", evaluate(debugger, "x", EvaluateContext.WATCH))
        assertEquals("42", evaluate(debugger, "x + 1", EvaluateContext.REPL))
        assertEquals("41", evaluate(debugger, "x", EvaluateContext.HOVER))
        assertTrue(evaluate(debugger, "notDefinedHere", EvaluateContext.WATCH).orEmpty().contains("notDefinedHere"))
        assertNull(evaluate(debugger, " ", EvaluateContext.WATCH))

        // Many evaluations at once from the main thread, as the watch list does on a stop.
        // zh-CN: 从主线程一次发起多个求值, 与停下时的监视列表相同.
        val results = LinkedBlockingQueue<String>()
        val count = 12
        instrumentation.runOnMainSync {
            repeat(count) { debugger.evaluate("x", EvaluateContext.WATCH) { value -> results += value.orEmpty() } }
        }
        repeat(count) { assertEquals("41", results.poll(10, TimeUnit.SECONDS)) }

        instrumentation.runOnMainSync { debugger.stepOver() }
        recorder.awaitContinued()
        assertEquals(LINE_MAIN + 1, recorder.awaitStop().line)
        assertEquals("1", evaluate(debugger, "log.length", EvaluateContext.WATCH))

        instrumentation.runOnMainSync { debugger.resume() }
        recorder.awaitContinued()
        assertEquals("42|thread|timer|82", awaitReport())
        awaitNoTarget(execution.id)
        assertTrue("a listener call came off the main thread", !recorder.offMainThread.get())
    }

    /** Breakpoints of a child thread and of a timer callback stop (P1.9). zh-CN: 子线程与定时器回调里的断点会停下 (P1.9). */
    @Test
    fun breakpointsOfChildThreadsAndTimersStop() {
        val recorder = Recorder()
        val (debugger, execution) = startDebugging(recorder, listOf(LINE_THREAD, LINE_TIMER))

        val inThread = recorder.awaitStop()
        assertEquals(LINE_THREAD, inThread.line)
        assertTrue(evaluate(debugger, "inThread", EvaluateContext.WATCH).orEmpty().contains("thread"))
        instrumentation.runOnMainSync { debugger.resume() }
        recorder.awaitContinued()

        val inTimer = recorder.awaitStop()
        assertEquals(LINE_TIMER, inTimer.line)
        assertTrue(evaluate(debugger, "inTimer", EvaluateContext.WATCH).orEmpty().contains("timer"))

        // A breakpoint added while stopped applies to the source the editor shows.
        // zh-CN: 停下时添加的断点作用于编辑器所显示的源.
        instrumentation.runOnMainSync {
            debugger.setBreakpoint(LINE_REPORT, true)
            debugger.resume()
        }
        recorder.awaitContinued()
        assertEquals(LINE_REPORT, recorder.awaitStop().line)
        instrumentation.runOnMainSync {
            debugger.clearBreakpoints()
            debugger.resume()
        }
        recorder.awaitContinued()
        assertEquals("42|thread|timer|82", awaitReport())
        awaitNoTarget(execution.id)
    }

    /**
     * A run controlled by another frontend is told, and the editor still debugs its own run (P1.9).
     * zh-CN: 由其他前端控制的运行会被识别, 编辑器仍可调试自己的那次运行 (P1.9).
     */
    @Test
    fun runControlledByAnotherFrontendIsTold() {
        val other = File(directory, "other.js").apply { writeText("var other = 1;\n") }
        assertNull(EditorDebugger.remoteController(script.path))
        val lease = DebugCore.instance.enableDebugging()
        try {
            val remote = DebugCore.instance.launch(DebugProgram.File(script.path), Remote(REMOTE_LABEL))
            assertEquals(DebugTargetState.HELD, remote.target.state)
            assertEquals(REMOTE_LABEL, EditorDebugger.remoteController(script.path))
            assertNull(EditorDebugger.remoteController(other.path))
            assertNull(EditorDebugger.remoteController(null))

            val recorder = Recorder()
            val (debugger, execution) = startDebugging(recorder, listOf(LINE_MAIN))
            assertEquals(LINE_MAIN, recorder.awaitStop().line)
            val own = DebugCore.instance.targets().first { it.executionId == execution.id }
            assertEquals(EditorDebugger.LABEL, own.controllerLabel)
            // The run of the editor is not "another frontend". zh-CN: 编辑器自己的运行不算 "其他前端".
            assertEquals(REMOTE_LABEL, EditorDebugger.remoteController(script.path))
            assertEquals(DebugTargetState.HELD, remote.target.state)

            instrumentation.runOnMainSync { debugger.detach() }
            awaitNoTarget(execution.id)
            remote.terminate()
            awaitNoTarget(remote.target.executionId)
            assertNull(EditorDebugger.remoteController(script.path))
        } finally {
            lease.close()
        }
    }

    /**
     * Q111 B: in a "ui" script a breakpoint of the UI thread (the thread of the editor), at the top level or in a click callback,
     * goes on at once and is told; the UI thread does not follow a stopped worker; breakpoints of the worker stop as usual.
     * zh-CN: Q111 B: "ui" 脚本中界面线程 (编辑器所在的线程) 上的断点, 无论在顶层还是点击回调里, 都立即继续并告知; 界面线程不跟随停下的工作线程;
     * 工作线程的断点照常停下.
     */
    @Test
    fun stopsOfTheUiThreadGoOnAtOnceAndAreTold() {
        script.writeText(UI_SCRIPT.replace("REPORT", "'" + report.absolutePath + "'"))
        val recorder = Recorder()
        val (debugger, execution) = startDebugging(recorder, listOf(LINE_UI_TOP, LINE_UI_CALLBACK, LINE_UI_WORKER))
        val name = DebugSourceNames.normalize(script.path)

        val top = recorder.awaitUiThreadStop(LINE_UI_TOP)
        assertEquals(name, top.sourceName)
        assertNull(top.message)
        val worker = recorder.awaitStop()
        assertEquals(LINE_UI_WORKER, worker.line)
        assertTrue(evaluate(debugger, "inThread", EvaluateContext.WATCH).orEmpty().contains("thread"))

        // The worker is stopped: a click runs its callback on the UI thread, which neither follows nor stays at its breakpoint.
        // zh-CN: 工作线程停着: 点击在界面线程上运行回调, 界面线程既不跟随, 也不停在回调的断点上.
        val hits = awaitProperty<AtomicInteger>(execution, "q111.hits")
        val button = awaitProperty<View>(execution, "q111.button")
        Handler(Looper.getMainLooper()).post { button.performClick() }
        recorder.awaitUiThreadStop(LINE_UI_CALLBACK)
        val deadline = System.currentTimeMillis() + 5_000
        while (hits.get() < 1) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("the click callback did not finish")
            Thread.sleep(20)
        }
        assertMainThreadFree()
        assertTrue("the UI thread is reported paused", !DebugCore.isUiThreadPaused)
        // The editor still shows the worker. zh-CN: 编辑器仍显示工作线程.
        assertTrue(evaluate(debugger, "inThread", EvaluateContext.WATCH).orEmpty().contains("thread"))

        instrumentation.runOnMainSync { debugger.resume() }
        recorder.awaitContinued()
        awaitProperty<CountDownLatch>(execution, "q111.gate").countDown()
        assertEquals("1|thread|1", awaitReport())
        awaitNoTarget(execution.id)
        assertTrue("a listener call came off the main thread", !recorder.offMainThread.get())
        assertTrue("a stop of the UI thread was shown as a stop", recorder.events.none { it is EditorDebugger.Stop })
    }

    private companion object {
        const val REMOTE_LABEL = "remote-ide"
        const val LINE_MAIN = 3
        const val LINE_THREAD = 7
        const val LINE_TIMER = 12
        const val LINE_REPORT = 13
        val SCRIPT = """
            var log = [];
            var x = 41;
            log.push(x + 1);
            var y = x * 2;
            var worker = threads.start(function () {
                var inThread = 'thread';
                log.push(inThread);
            });
            worker.join();
            setTimeout(function () {
                var inTimer = 'timer';
                log.push(inTimer);
                files.write(REPORT, log.join('|') + '|' + y);
            }, 10);
        """.trimIndent() + "\n"

        const val LINE_UI_TOP = 3
        const val LINE_UI_CALLBACK = 9
        const val LINE_UI_WORKER = 16

        // A "ui" script: its top level and the click callback run on the UI thread, the worker on its own thread.
        // zh-CN: "ui" 脚本: 顶层与点击回调运行在界面线程上, 工作线程在自己的线程上.
        val UI_SCRIPT = """
            "ui";
            var log = [];
            var a = 1;
            log.push(a);
            var hits = new java.util.concurrent.atomic.AtomicInteger(0);
            var button = new android.widget.Button(context);
            button.setOnClickListener(new android.view.View.OnClickListener({
                onClick: function (view) {
                    hits.incrementAndGet();
                }
            }));
            runtime.putProperty("q111.hits", hits);
            runtime.putProperty("q111.button", button);
            var worker = threads.start(function () {
                var inThread = 'thread';
                log.push(inThread);
            });
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("q111.gate", gate);
            threads.start(function () {
                gate.await();
                worker.join();
                files.write(REPORT, log.join('|') + '|' + hits.get());
                exit();
            });
        """.trimIndent() + "\n"
    }
}
