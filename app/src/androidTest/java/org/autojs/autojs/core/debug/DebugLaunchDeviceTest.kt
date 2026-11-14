package org.autojs.autojs.core.debug

import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.script.StringScriptSource
import org.autojs.autojs.timing.TimedTask
import org.autojs.autojs.timing.TimedTaskScheduler
import org.joda.time.LocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Device acceptance of launch, attach and "debug run" (3-Probe Debugger ROADMAP P1.7): a text, a file and a project are
 * launched held, stop on entry or at a breakpoint and run on after resume or detach; a child script joins the session and
 * stops at a breakpoint set before it started; terminate ends a held launch; running
 * scripts, also one a timed task started, are listed as targets, attached and paused, and go on after detach; "debug run" waits
 * for a frontend, runs when it times out and ends when cancelled. Scripts report through system properties named
 * `aj6.p17.*`, so no evaluated text or script source reaches the log.
 * zh-CN: 启动, 附加与 "调试运行" 的设备验收 (3-Probe Debugger ROADMAP P1.7): 文本, 文件与项目以持有方式启动, 在入口或断点处停下, 恢复或分离后继续运行; 子脚本并入会话,
 * 停在它启动之前设置的断点处; terminate 结束被持有的启动;
 * 运行中的脚本 (含定时任务启动的脚本) 列为目标, 可附加并暂停, 分离后继续运行; "调试运行" 等待前端, 超时后运行, 取消后结束. 脚本通过名为 `aj6.p17.*` 的系统属性报告结果,
 * 日志中不出现求值文本或脚本源码.
 */
class DebugLaunchDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.filesDir, "p17-debug").apply { mkdirs() }
    private val core = DebugCore.instance
    private val leases = ArrayList<AutoCloseable>()
    private val properties = LinkedHashSet<String>()

    private class Recorder(override val label: String = "p17-device") : DebugFrontend {
        val events = LinkedBlockingQueue<Any>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        override fun onChildEvent(event: DebugChildEvent) {
            events += event
        }

        inline fun <reified T : Any> await(timeoutMs: Long = 10_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no ${T::class.simpleName} within $timeoutMs ms")
                if (event is T && predicate(event)) return event
            }
        }
    }

    @After
    fun tearDown() {
        properties.forEach { System.clearProperty(it) }
        leases.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun lease() = core.enableDebugging().also { leases += it }

    private fun key(name: String) = "aj6.p17.$name".also {
        properties += it
        System.clearProperty(it)
    }

    private fun awaitProperty(key: String, timeoutMs: Long = 10_000): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            System.getProperty(key)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("$key was not set within $timeoutMs ms")
    }

    private fun file(name: String, text: String) = File(dir, name).apply {
        parentFile?.mkdirs()
        writeText(text)
    }

    // Counts until the flag is set, then reports the count; `<stop>.running` tells that the loop runs.
    // zh-CN: 计数直到设置标志, 然后报告计数; `<stop>.running` 表示循环已在运行.
    private fun loop(stop: String, done: String) = """
        var i = 0;
        while (java.lang.System.getProperty('$stop') == null) {
            i++;
            java.lang.System.setProperty('$stop.running', '1');
            sleep(20);
        }
        java.lang.System.setProperty('$done', String(i));
    """.trimIndent()

    private fun executionGone(executionId: Int) = ScriptEngineService.getInstance()?.getScriptExecution(executionId) == null

    @Test
    fun aTextIsHeldUntilConfigurationDoneAndStopsOnEntry() {
        lease()
        val done = key("text")
        val frontend = Recorder()
        val session = core.launch(
            DebugProgram.Text("var a = 1;\njava.lang.System.setProperty('$done', String(a + 1));\n", "p17-text"),
            frontend,
            DebugLaunchOptions(stopOnEntry = true),
        )
        val target = session.target
        assertEquals(DebugTargetState.HELD, target.info().state)
        assertEquals(DebugHoldReason.LAUNCH, target.info().holdReason)
        assertEquals(DebugTarget.ENGINE_RHINO, target.info().engine)
        Thread.sleep(300)
        assertNull(System.getProperty(done))

        session.configurationDone()
        val stopped = frontend.await<DebugEvent.Stopped> { it.reason == StopReason.ENTRY }
        assertEquals(1, stopped.line)
        assertNull(System.getProperty(done))
        session.resume()
        assertEquals("2", awaitProperty(done))
        assertNull(frontend.await<DebugEvent.TargetExited>().error)
    }

    @Test
    fun aFileStopsAtABreakpointAndRunsOnAfterDetach() {
        lease()
        val done = key("file")
        val script = file("p17-file.js", "var n = 0;\nn++;\njava.lang.System.setProperty('$done', String(n));\n")
        val frontend = Recorder()
        val session = core.launch(DebugProgram.File(script.absolutePath), frontend)
        assertEquals(script.absolutePath, session.target.info().program)
        session.setBreakpoints(script.absolutePath, listOf(BreakpointRequest(2)))

        session.configurationDone()
        val stopped = frontend.await<DebugEvent.Stopped> { it.reason == StopReason.BREAKPOINT }
        assertEquals(2, stopped.line)
        assertNull(System.getProperty(done))
        session.detach()
        assertEquals("1", awaitProperty(done))
    }

    @Test
    fun aChildScriptJoinsTheSessionAndStopsAtItsBreakpoint() {
        lease()
        val done = key("child")
        val child = file("p17-child.js", "var c = 1;\nc++;\njava.lang.System.setProperty('$done', String(c));\n")
        val parent = file("p17-parent.js", "engines.execScriptFile('${child.absolutePath}');\n")
        val frontend = Recorder()
        val session = core.launch(DebugProgram.File(parent.absolutePath), frontend)
        session.setBreakpoints(child.absolutePath, listOf(BreakpointRequest(2)))

        session.configurationDone()
        val joined = frontend.await<DebugChildEvent.Attached>().child
        assertEquals(session.target.executionId, joined.target.parentExecutionId)
        val stopped = frontend.await<DebugEvent.Stopped> { it.executionId == joined.target.executionId && it.reason == StopReason.BREAKPOINT }
        assertEquals(2, stopped.line)
        assertTrue(joined.threads().first { it.id == stopped.threadId }.name.startsWith("p17-child.js / "))
        assertNull(System.getProperty(done))
        joined.resume()
        assertEquals("2", awaitProperty(done))
    }

    @Test
    fun aProjectStartsFromItsEntry() {
        lease()
        val done = key("project")
        val project = File(dir, "p17-project").apply { mkdirs() }
        file("p17-project/project.json", """{"name":"p17-project","main":"main.js","packageName":"org.autojs.p17","versionName":"1.0.0","versionCode":1}""")
        file("p17-project/main.js", "var from = 'main';\njava.lang.System.setProperty('$done', from);\n")
        assertEquals(DebugTarget.ENGINE_RHINO, core.engineOf(DebugProgram.Project(project.absolutePath)))

        val frontend = Recorder()
        val session = core.launch(DebugProgram.Project(project.absolutePath), frontend, DebugLaunchOptions(stopOnEntry = true))
        session.configurationDone()
        val stopped = frontend.await<DebugEvent.Stopped> { it.reason == StopReason.ENTRY }
        assertEquals(1, stopped.line)
        assertTrue(stopped.sourceName.endsWith("main.js"))
        session.resume()
        assertEquals("main", awaitProperty(done))
    }

    @Test
    fun terminateEndsAHeldLaunchWithoutRunningIt() {
        lease()
        val done = key("terminated")
        val frontend = Recorder()
        val session = core.launch(DebugProgram.Text("java.lang.System.setProperty('$done', 'ran');\n", "p17-terminate"), frontend)
        val executionId = session.target.executionId

        session.terminate()
        assertTrue(frontend.await<DebugEvent.TargetExited>().error is ScriptInterruptedException)
        assertTrue(executionGone(executionId))
        Thread.sleep(300)
        assertNull(System.getProperty(done))
    }

    @Test
    fun aRunningScriptIsListedAttachedAndGoesOnAfterDetach() {
        lease()
        val stop = key("attach.stop")
        val done = key("attach.done")
        val execution = AutoJs.instance.scriptEngineService.execute(StringScriptSource("p17-attach", loop(stop, done)), ExecutionConfig())
        val target = core.awaitTarget(10_000) { it.executionId == execution.id }
        assertNotNull(target)
        val info = target!!.info()
        assertEquals(DebugTargetState.RUNNING, info.state)
        assertEquals(DebugTarget.ENGINE_RHINO, info.engine)
        assertTrue(info.startTime > 0)

        attachPauseAndDetach(target, stop, done)
    }

    @Test
    fun aScriptStartedByATimedTaskIsAttachable() {
        lease()
        val stop = key("timed.stop")
        val done = key("timed.done")
        val script = file("p17-timed.js", loop(stop, done))
        val task = TimedTask.disposableTask(LocalDateTime.now().plusHours(1), script.absolutePath, ExecutionConfig())
        TimedTaskScheduler.runTask(context, task)
        // Target names are normalized (`/data/user/0` reads `/data/data`). zh-CN: 目标名经过规范化 (`/data/user/0` 读作 `/data/data`).
        val name = DebugSourceNames.normalize(script.absolutePath)
        val target = core.awaitTarget(10_000) { it.sourceName == name }
        assertNotNull(target)

        attachPauseAndDetach(target!!, stop, done)
    }

    private fun attachPauseAndDetach(target: DebugTarget, stop: String, done: String) {
        // The target is registered before the first line: wait until the loop runs. zh-CN: 目标在第一行之前就已登记: 等循环开始运行.
        awaitProperty(key("$stop.running".removePrefix("aj6.p17.")), 20_000)
        val frontend = Recorder()
        val session = target.attach(frontend)
        session.pause()
        try {
            frontend.await<DebugEvent.Stopped> { it.reason == StopReason.PAUSE }
        } catch (e: AssertionError) {
            // Names and states only, no script text. zh-CN: 只给名称与状态, 不含脚本文本.
            val sources = target.loadedSources
            throw AssertionError(
                "${e.message}; target ${target.info().state} ${target.sourceName}, main loaded ${target.sourceName in sources} " +
                    "of ${sources.size}, threads ${target.threads().map { "${it.javaName}:${it.state}" }}, done ${System.getProperty(done)}",
            )
        }
        session.detach()
        System.setProperty(stop, "1")
        assertTrue(awaitProperty(done).toInt() > 0)
    }

    @Test
    fun aDebugRunWaitsForAFrontend() {
        val done = key("wait")
        val script = file("p17-wait.js", "var w = 'waited';\njava.lang.System.setProperty('$done', w);\n")
        val handle = core.runWaitingForDebugger(DebugProgram.File(script.absolutePath), DebugWaitOptions(timeoutMs = 30_000, stopOnEntry = true))
        assertEquals(DebugWaitState.WAITING, handle.state)
        assertTrue(handle.remainingMs() > 0)
        Thread.sleep(300)
        assertNull(System.getProperty(done))

        val frontend = Recorder()
        val session = core.attach(handle.executionId, frontend, DebugAttachOptions())
        assertEquals(DebugWaitState.ATTACHED, handle.state)
        session.configurationDone()
        assertEquals(DebugWaitState.RELEASED, handle.state)
        frontend.await<DebugEvent.Stopped> { it.reason == StopReason.ENTRY }
        session.resume()
        assertEquals("waited", awaitProperty(done))
    }

    @Test
    fun aDebugRunRunsWhenItTimesOutAndEndsWhenCancelled() {
        val timedOut = key("wait.timeout")
        val late = file("p17-late.js", "java.lang.System.setProperty('$timedOut', 'ran');\n")
        val handle = core.runWaitingForDebugger(DebugProgram.File(late.absolutePath), DebugWaitOptions(timeoutMs = 500))
        assertEquals("ran", awaitProperty(timedOut))
        assertEquals(DebugWaitState.TIMED_OUT, handle.state)

        val cancelled = key("wait.cancel")
        val never = file("p17-never.js", "java.lang.System.setProperty('$cancelled', 'ran');\n")
        val waiting = core.runWaitingForDebugger(DebugProgram.File(never.absolutePath))
        val executionId = waiting.executionId
        waiting.cancel()
        assertEquals(DebugWaitState.CANCELLED, waiting.state)
        assertTrue(executionGone(executionId))
        Thread.sleep(300)
        assertNull(System.getProperty(cancelled))
    }

}
