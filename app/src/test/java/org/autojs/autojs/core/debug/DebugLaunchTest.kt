package org.autojs.autojs.core.debug

import org.autojs.autojs.engine.ScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.core.plugin.typescript.TypeScriptExecutionCompiler
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.script.TypeScriptStringSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * JVM tests of launch, attach and "debug run" (3-Probe Debugger ROADMAP P1.7): the held start of an execution with a debugging
 * request, its release by configurationDone, detach, timeout and runNow, its cancel by terminate and cancel, the execution
 * listener kept for starts on their way to onStart, the argument checks, the wait for a target, and stopOnEntry on real Rhino
 * code. The device test `DebugLaunchDeviceTest` runs the three launch methods on the engine.
 * zh-CN: 启动, 附加与 "调试运行" 的 JVM 测试 (3-Probe Debugger ROADMAP P1.7): 带调试请求的执行被持有的启动, 由 configurationDone, 分离, 超时与 runNow 放行,
 * 由 terminate 与 cancel 取消, 为尚未到达 onStart 的启动保留的执行监听器, 参数检查, 等待目标, 以及在真实 Rhino 代码上的 stopOnEntry.
 * 真机用例 `DebugLaunchDeviceTest` 在引擎上运行三种启动方式.
 */
class DebugLaunchTest {

    private val leases = ArrayList<AutoCloseable>()

    private class Source(private val path: String) : ScriptSource("t") {
        override val engineName: String = "test"
        override fun toString() = path
    }

    private class Execution(private val id: Int, private val source: ScriptSource, private val config: ExecutionConfig) : ScriptExecution {
        override fun getEngine(): ScriptEngine<out ScriptSource>? = null
        override fun getSource() = source
        override fun getListener(): ScriptExecutionListener? = null
        override fun getConfig() = config
        override fun getId() = id
    }

    /** Starts executions like ScriptEngineService: the start is counted, onStart comes when the test calls [arrive]. */
    private class FakeHost : DebugHost {
        val listeners = ArrayList<ScriptExecutionListener>()
        val executions = LinkedHashMap<Int, Execution>()
        val started = AtomicInteger()
        val removed = AtomicInteger()
        val stopped = ArrayList<Int>()
        var startResult = true
        var failure: Exception? = null
        private var nextId = 100

        override fun addExecutionListener(listener: ScriptExecutionListener) {
            synchronized(listeners) { listeners += listener }
        }

        override fun removeExecutionListener(listener: ScriptExecutionListener) {
            synchronized(listeners) { listeners -= listener }
        }

        val listenerCount: Int get() = synchronized(listeners) { listeners.size }

        override fun engineOf(program: DebugProgram) = DebugTarget.ENGINE_RHINO

        override fun execute(program: DebugProgram, workingDirectory: String?, request: DebugStartRequest): Int {
            failure?.let { throw it }
            val config = ExecutionConfig()
            config.debugRequest = request
            val execution = Execution(++nextId, Source(program.path ?: "/sdcard/text.js"), config)
            executions[execution.id] = execution
            DebugCore.startExecution(execution, {
                started.incrementAndGet()
                startResult
            }, { removed.incrementAndGet() })
            return execution.id
        }

        override fun stop(executionId: Int) {
            stopped += executionId
        }

        /** The engine thread reaches onStart (there is no Rhino engine here, so the target goes undebugged). */
        fun arrive(executionId: Int) {
            val execution = executions.getValue(executionId)
            synchronized(listeners) { listeners.toList() }.forEach { it.onStart(execution) }
        }

        /** The execution fails before onStart, as a TypeScript entry that does not compile. zh-CN: 执行在 onStart 之前失败, 如未能编译的 TypeScript 入口. */
        fun failBeforeStart(executionId: Int, e: Throwable) {
            val execution = executions.getValue(executionId)
            synchronized(listeners) { listeners.toList() }.forEach { it.onException(execution, e) }
        }
    }

    private class Recorder(override val label: String = "recorder") : DebugFrontend {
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

    private class States : DebugWaitListener {
        val states = LinkedBlockingQueue<DebugWaitState>()
        override fun onStateChanged(handle: DebugWaitHandle, state: DebugWaitState) {
            states += state
        }

        fun next(timeoutMillis: Long = 5_000): DebugWaitState =
            states.poll(timeoutMillis, TimeUnit.MILLISECONDS) ?: throw AssertionError("no state in $timeoutMillis ms")

        /** The states up to [last], which may come from another thread in any order with the ones before it. */
        fun until(last: DebugWaitState, timeoutMillis: Long = 5_000): Set<DebugWaitState> {
            val seen = LinkedHashSet<DebugWaitState>()
            while (last !in seen) seen += next(timeoutMillis)
            return seen
        }

        fun untilAll(vararg expected: DebugWaitState, timeoutMillis: Long = 5_000): Set<DebugWaitState> {
            val seen = LinkedHashSet<DebugWaitState>()
            while (!seen.containsAll(expected.toList())) seen += next(timeoutMillis)
            return seen
        }
    }

    private fun lease(core: DebugCore) = core.enableDebugging().also { leases += it }

    @After
    fun tearDown() {
        leases.forEach { it.close() }
    }

    private fun DebugCore.launchFile(frontend: DebugFrontend, stopOnEntry: Boolean = false) =
        launch(DebugProgram.File("/sdcard/a.js"), frontend, DebugLaunchOptions(DebugAttachOptions(), stopOnEntry))

    @Test
    fun aLaunchHoldsTheTargetUntilConfigurationDone() {
        val host = FakeHost()
        val core = DebugCore(host)
        lease(core)
        val frontend = Recorder("vscode")

        val session = core.launchFile(frontend)
        val target = session.target
        assertEquals(0, host.started.get())
        assertSame(target, core.target(target.executionId))
        val held = target.info()
        assertEquals(DebugTargetState.HELD, held.state)
        assertEquals(DebugHoldReason.LAUNCH, held.holdReason)
        assertEquals("vscode", held.controller)
        assertEquals("/sdcard/a.js", held.program)
        // The name is normalized like every source name; the program stays as given. zh-CN: 名字与所有源名一样规范化; program 保持原样.
        assertEquals("/storage/emulated/0/a.js", held.name)
        assertEquals(1, host.listenerCount)

        session.configurationDone()
        assertEquals(1, host.started.get())
        assertEquals(DebugTargetState.RUNNING, target.info().state)
        assertNull(target.info().holdReason)
        session.configurationDone()
        assertEquals(1, host.started.get())

        host.arrive(target.executionId)
        assertTrue(target.isClosed)
        assertEquals(DebugTargetState.EXITED, target.info().state)
        assertEquals(1, host.listenerCount)
        assertEquals(0, host.removed.get())
    }

    @Test
    fun aLaunchFailsWhileDebuggingIsOff() {
        val host = FakeHost()
        val core = DebugCore(host)
        val error = assertThrows(DebugException::class.java) { core.launchFile(Recorder()) }
        assertEquals(DebugError.LAUNCH_FAILED, error.error)
        assertTrue(host.executions.isEmpty())
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun detachStartsATargetHeldByALaunch() {
        val host = FakeHost()
        val core = DebugCore(host)
        lease(core)
        val session = core.launchFile(Recorder())

        session.detach()
        assertEquals(1, host.started.get())
        assertEquals(DebugTargetState.RUNNING, session.target.info().state)
        assertNull(session.target.info().controller)
    }

    @Test
    fun terminateEndsAHeldTargetWithoutStartingIt() {
        val host = FakeHost()
        val core = DebugCore(host)
        lease(core)
        val frontend = Recorder()
        val session = core.launchFile(frontend)

        session.terminate()
        assertEquals(0, host.started.get())
        assertEquals(1, host.removed.get())
        assertTrue(session.target.isClosed)
        assertTrue(frontend.next<DebugEvent.TargetExited>().error is ScriptInterruptedException)
        assertEquals(1, host.listenerCount)
        assertTrue(host.stopped.isEmpty())
    }

    @Test
    fun terminateBeforeOnStartEndsTheExecutionThere() {
        val host = FakeHost()
        val core = DebugCore(host)
        lease(core)
        val frontend = Recorder()
        val session = core.launchFile(frontend)
        session.configurationDone()

        session.terminate()
        assertTrue(host.stopped.isEmpty())
        assertThrows(ScriptInterruptedException::class.java) { host.arrive(session.target.executionId) }
        assertTrue(session.target.isClosed)
        assertTrue(frontend.next<DebugEvent.TargetExited>().error is ScriptInterruptedException)
        assertEquals(1, host.listenerCount)
    }

    @Test
    fun terminateAfterOnStartStopsTheExecution() {
        val host = FakeHost()
        val core = DebugCore(host)
        lease(core)
        val target = DebugTarget(core, 5, "/sdcard/r.js")
        core.register(target)
        val session = target.attach(Recorder())

        session.terminate()
        assertEquals(listOf(5), host.stopped)
    }

    @Test
    fun aStartThatFailsEndsTheTarget() {
        val host = FakeHost()
        host.startResult = false
        val core = DebugCore(host)
        lease(core)
        val frontend = Recorder()
        val session = core.launchFile(frontend)

        val error = assertThrows(DebugException::class.java) { session.configurationDone() }
        assertEquals(DebugError.LAUNCH_FAILED, error.error)
        assertEquals(1, host.removed.get())
        assertTrue(session.target.isClosed)
        assertTrue(frontend.next<DebugEvent.TargetExited>().error is IllegalStateException)
        assertEquals(1, host.listenerCount)
    }

    @Test
    fun anExecutionThatFailsBeforeOnStartEndsItsTarget() {
        // T177: a TypeScript entry that does not compile fails in the engine thread before onStart; the frontend hears the
        // error and the listener goes. zh-CN: T177: 未能编译的 TypeScript 入口在引擎线程上于 onStart 之前失败; 前端得知错误, 监听器随之移除.
        val host = FakeHost()
        val core = DebugCore(host)
        val lease = core.enableDebugging()
        val frontend = Recorder()
        val session = core.launch(DebugProgram.Text("const a: number = ;", "typed.ts"), frontend, DebugLaunchOptions(DebugAttachOptions(), false))
        session.configurationDone()
        assertEquals(1, host.started.get())

        val failure = IllegalStateException("TS1109: Expression expected.")
        host.failBeforeStart(session.target.executionId, failure)
        assertSame(failure, frontend.next<DebugEvent.TargetExited>().error)
        assertTrue(session.target.isClosed)
        assertTrue(core.targets().isEmpty())
        lease.close()
        assertEquals(0, host.listenerCount)
        // A failure of an execution that already started leaves the start alone. zh-CN: 已开始执行的失败不影响启动表.
        host.failBeforeStart(session.target.executionId, failure)
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun theListenerStaysForAStartOnItsWayToOnStart() {
        val host = FakeHost()
        val core = DebugCore(host)
        val lease = core.enableDebugging()
        val session = core.launchFile(Recorder())
        session.configurationDone()

        lease.close()
        assertFalse(core.isEnabled)
        assertTrue(session.target.isClosed)
        assertEquals(1, host.listenerCount)

        host.arrive(session.target.executionId)
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun aHeldTargetStartsWithoutADebuggerWhenTheLastLeaseEnds() {
        val host = FakeHost()
        val core = DebugCore(host)
        val lease = core.enableDebugging()
        val session = core.launchFile(Recorder())

        lease.close()
        assertEquals(1, host.started.get())
        assertTrue(session.target.isClosed)
        assertEquals(1, host.listenerCount)
        host.arrive(session.target.executionId)
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun launchErrorsAreMapped() {
        val host = FakeHost()
        val core = DebugCore(host)
        lease(core)
        val frontend = Recorder()

        host.failure = DebugException(DebugError.ENGINE_UNAVAILABLE, "engine_unavailable: node")
        assertEquals(DebugError.ENGINE_UNAVAILABLE, assertThrows(DebugException::class.java) { core.launchFile(frontend) }.error)
        host.failure = IllegalStateException("no such file")
        val failed = assertThrows(DebugException::class.java) { core.launchFile(frontend) }
        assertEquals(DebugError.LAUNCH_FAILED, failed.error)
        assertTrue(failed.message!!.contains("no such file"))
        host.failure = null
        assertEquals(
            DebugError.INVALID_ARGUMENTS,
            assertThrows(DebugException::class.java) { core.launch(DebugProgram.File(" "), frontend) }.error,
        )
        assertEquals(DebugTarget.ENGINE_RHINO, core.engineOf(DebugProgram.Text("1")))
        assertEquals(1, host.listenerCount)
    }

    @Test
    fun aNamedTextProgramKeepsItsNameAsTheSourceName() {
        // Breakpoints set for "cond.js" must bind to a text launch named "cond.js" (roadmap T129).
        // zh-CN: 按 "cond.js" 设的断点必须绑定到名为 "cond.js" 的文本启动 (路线图 T129).
        assertEquals("cond.js", ScriptEngineServiceHost.textSource(DebugProgram.Text("1", "cond.js")).fullPath)
        assertEquals("lib/util.mjs", ScriptEngineServiceHost.textSource(DebugProgram.Text("1", "lib/util.mjs")).fullPath)
        assertEquals("launch.js", ScriptEngineServiceHost.textSource(DebugProgram.Text("1")).fullPath)
        assertEquals("launch.js", ScriptEngineServiceHost.textSource(DebugProgram.Text("1", " ")).fullPath)
    }

    @Test
    fun aTypeScriptTextProgramCompilesUnderItsName() {
        // Q139 A (T177): a text named .ts / .tsx is a TypeScript entry the execution compiles, its source map under that
        // name; a declaration name stays a plain text, a name with a separator fails the launch.
        // zh-CN: Q139 A (T177): 名为 .ts / .tsx 的文本是执行时编译的 TypeScript 入口, 源映射以该名字登记; 声明文件名仍是普通文本, 带分隔符的名字使启动失败.
        for (name in listOf("typed.ts", "view.tsx")) {
            val source = ScriptEngineServiceHost.textSource(DebugProgram.Text("const a: number = 1;\n", name))
            assertTrue(name, source is TypeScriptStringSource)
            assertEquals(name, source.fullPath)
            assertEquals(name, (source as TypeScriptStringSource).compilationSourceName)
            assertEquals(JavaScriptSource.ENGINE, source.engineName)
            assertTrue(name, TypeScriptExecutionCompiler.requiresPreparation(source))
            assertEquals(DebugTarget.ENGINE_RHINO, ScriptEngineServiceHost.engineKey(source.engineName))
        }
        assertFalse(ScriptEngineServiceHost.textSource(DebugProgram.Text("1", "types.d.ts")) is TypeScriptStringSource)
        assertFalse(ScriptEngineServiceHost.textSource(DebugProgram.Text("1", "cond.js")) is TypeScriptStringSource)
        val refused = assertThrows(DebugException::class.java) { ScriptEngineServiceHost.textSource(DebugProgram.Text("1", "lib/typed.ts")) }
        assertEquals(DebugError.LAUNCH_FAILED, refused.error)
        assertTrue(refused.message, refused.message!!.endsWith("lib/typed.ts"))
    }

    @Test
    fun aDebugRunWaitsForAFrontendThatAttachesAndEndsItsConfiguration() {
        val host = FakeHost()
        val core = DebugCore(host)
        val states = States()

        val handle = core.runWaitingForDebugger(DebugProgram.File("/sdcard/w.js"), DebugWaitOptions(timeoutMs = 0))
        handle.addListener(states)
        assertTrue(core.isEnabled)
        assertEquals(DebugWaitState.WAITING, handle.state)
        assertEquals(-1L, handle.remainingMs())
        val target = handle.target!!
        assertEquals(target.executionId, handle.executionId)
        assertEquals(DebugHoldReason.WAIT_FOR_DEBUGGER, target.info().holdReason)

        val first = core.attach(handle.executionId, Recorder("first"))
        assertEquals(DebugWaitState.ATTACHED, states.next())
        first.detach()
        assertEquals(DebugWaitState.WAITING, states.next())
        assertEquals(0, host.started.get())
        assertEquals(DebugTargetState.HELD, target.info().state)

        val second = core.attach(handle.executionId, Recorder("second"), DebugAttachOptions(stopAllThreads = false))
        assertFalse(second.stopAllThreads)
        assertEquals(DebugWaitState.ATTACHED, states.next())
        second.configurationDone()
        assertEquals(DebugWaitState.RELEASED, states.next())
        assertEquals(1, host.started.get())
        assertTrue(core.isEnabled)

        host.arrive(handle.executionId)
        assertTrue(target.isClosed)
        assertFalse(core.isEnabled)
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun aDebugRunTimesOutOnlyWhileNoFrontendIsAttached() {
        val host = FakeHost()
        val core = DebugCore(host)
        val states = States()
        val handle = core.runWaitingForDebugger(DebugProgram.File("/sdcard/w.js"), DebugWaitOptions(timeoutMs = 200))
        handle.addListener(states)

        val session = core.attach(handle.executionId, Recorder())
        assertEquals(DebugWaitState.ATTACHED, states.next())
        Thread.sleep(400)
        assertEquals(DebugWaitState.ATTACHED, handle.state)
        assertEquals(0, host.started.get())
        assertEquals(0L, handle.remainingMs())

        session.detach()
        // The detaching thread tells WAITING and the watch thread TIMED_OUT, so either may come first.
        // zh-CN: WAITING 由分离的线程告知, TIMED_OUT 由计时线程告知, 两者先后不定.
        assertEquals(setOf(DebugWaitState.WAITING, DebugWaitState.TIMED_OUT), states.untilAll(DebugWaitState.WAITING, DebugWaitState.TIMED_OUT))
        assertEquals(DebugWaitState.TIMED_OUT, handle.state)
        assertEquals(1, host.started.get())
        assertFalse(core.isEnabled)
        assertEquals(1, host.listenerCount)
        host.arrive(handle.executionId)
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun aDebugRunWithNoFrontendRunsWhenItTimesOut() {
        val host = FakeHost()
        val core = DebugCore(host)
        val done = CountDownLatch(1)
        val handle = core.runWaitingForDebugger(DebugProgram.Text("1", "t.js"), DebugWaitOptions(timeoutMs = 300))
        handle.addListener { _, state -> if (state.isFinal) done.countDown() }
        assertTrue(done.await(5, TimeUnit.SECONDS) || handle.state.isFinal)
        assertEquals(DebugWaitState.TIMED_OUT, handle.state)
        assertEquals(1, host.started.get())
    }

    @Test
    fun aDebugRunCanBeCancelledOrRunNow() {
        val host = FakeHost()
        val core = DebugCore(host)

        val cancelled = core.runWaitingForDebugger(DebugProgram.File("/sdcard/c.js"))
        assertTrue(cancelled.remainingMs() in 1..DebugCore.DEFAULT_WAIT_FOR_DEBUGGER_TIMEOUT_MS)
        cancelled.cancel()
        assertEquals(DebugWaitState.CANCELLED, cancelled.state)
        assertEquals(0, host.started.get())
        assertEquals(1, host.removed.get())
        assertTrue(cancelled.target!!.isClosed)
        assertTrue(cancelled.target!!.exitError is ScriptInterruptedException)
        assertFalse(core.isEnabled)
        assertEquals(0, host.listenerCount)
        cancelled.runNow()
        assertEquals(DebugWaitState.CANCELLED, cancelled.state)

        val now = core.runWaitingForDebugger(DebugProgram.File("/sdcard/n.js"))
        now.runNow()
        assertEquals(DebugWaitState.RELEASED, now.state)
        assertEquals(1, host.started.get())
        assertFalse(core.isEnabled)
        host.arrive(now.executionId)
        assertEquals(0, host.listenerCount)
    }

    @Test
    fun aDebugRunChecksItsArguments() {
        val host = FakeHost()
        val core = DebugCore(host)
        val program = DebugProgram.File("/sdcard/a.js")
        for (timeout in listOf(-1L, DebugCore.MAX_TARGET_WAIT_MS + 1)) {
            val error = assertThrows(DebugException::class.java) { core.runWaitingForDebugger(program, DebugWaitOptions(timeoutMs = timeout)) }
            assertEquals(DebugError.INVALID_ARGUMENTS, error.error)
        }
        host.failure = DebugException(DebugError.ENGINE_UNAVAILABLE, "engine_unavailable: node")
        assertEquals(DebugError.ENGINE_UNAVAILABLE, assertThrows(DebugException::class.java) { core.runWaitingForDebugger(program) }.error)
        assertFalse(core.isEnabled)
        assertEquals(0, host.listenerCount)
        assertThrows(DebugException::class.java) { DebugAttachOptions(uiThreadPauseTimeoutMs = -1) }
    }

    @Test
    fun awaitTargetWaitsForARegistration() {
        val core = DebugCore(FakeHost())
        lease(core)
        assertNull(core.awaitTarget(0) { true })
        assertEquals(DebugError.INVALID_ARGUMENTS, assertThrows(DebugException::class.java) { core.awaitTarget(-1) { true } }.error)

        val target = DebugTarget(core, 8, "/sdcard/late.js")
        val registrar = Thread {
            Thread.sleep(100)
            core.register(target)
        }
        registrar.start()
        assertSame(target, core.awaitTarget(5_000) { it.sourceName.endsWith("late.js") })
        registrar.join()
        assertNull(core.awaitTarget(50) { it.executionId == 9 })
    }

    @Test
    fun stopOnEntryStopsAtTheFirstLineOnlyWithASession() {
        val factory = ContextFactory()

        fun run(target: DebugTarget, entry: Boolean): Thread = Thread {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                target.bind({ DebugThreadRole.OTHER }, if (entry) Thread.currentThread() else null)
                target.install(cx)
                cx.evaluateString(cx.initStandardObjects(), "var a = 1;\nvar b = a + 1;\n", "entry.js", 1, null)
            } finally {
                target.threadLeft(Thread.currentThread())
                Context.exit()
            }
        }.also { it.start() }

        val attached = DebugTarget(null, 11, "entry.js")
        val frontend = Recorder()
        val session = attached.attach(frontend)
        val thread = run(attached, entry = true)
        val stopped = frontend.next<DebugEvent.Stopped>()
        assertEquals(StopReason.ENTRY, stopped.reason)
        assertEquals(1, stopped.line)
        session.resume()
        thread.join(5_000)
        assertFalse(thread.isAlive)
        assertTrue(frontend.events.none { it is DebugEvent.Stopped })

        val alone = DebugTarget(null, 12, "entry.js")
        val unattached = run(alone, entry = true)
        unattached.join(5_000)
        assertFalse(unattached.isAlive)
    }

}
