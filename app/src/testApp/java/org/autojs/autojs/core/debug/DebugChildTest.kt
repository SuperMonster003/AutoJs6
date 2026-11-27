package org.autojs.autojs.core.debug

import org.autojs.autojs.core.debug.ui.DebugRun
import org.autojs.autojs.engine.ScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Child scripts of a debugged execution (3-Probe Debugger ROADMAP P1.7, D19, notes 9.5): joined to the parent session with its
 * state, a target of their own, held for a session of their own until a timeout, released when the parent session ends; and
 * which files the in-app "debug run" offers.
 * zh-CN: 被调试执行的子脚本 (3-Probe Debugger ROADMAP P1.7, D19, 笔记 9.5): 带着父会话的状态并入父会话, 独立目标, 为独立会话持有到超时, 父会话结束时放行;
 * 以及应用内 "调试运行" 对哪些文件显示.
 */
class DebugChildTest {

    private val leases = ArrayList<AutoCloseable>()

    private class Source(private val path: String, override val engineName: String = JavaScriptSource.ENGINE) : ScriptSource("t") {
        override fun toString() = path
    }

    private class Execution(private val id: Int, private val source: ScriptSource, private val config: ExecutionConfig) : ScriptExecution {
        override fun getEngine(): ScriptEngine<out ScriptSource>? = null
        override fun getSource() = source
        override fun getListener(): ScriptExecutionListener? = null
        override fun getConfig() = config
        override fun getId() = id
    }

    private class FakeHost : DebugHost {
        val listeners = ArrayList<ScriptExecutionListener>()
        private var nextId = 100

        override fun addExecutionListener(listener: ScriptExecutionListener) {
            synchronized(listeners) { listeners += listener }
        }

        override fun removeExecutionListener(listener: ScriptExecutionListener) {
            synchronized(listeners) { listeners -= listener }
        }

        override fun engineOf(program: DebugProgram) = DebugTarget.ENGINE_RHINO

        override fun execute(program: DebugProgram, workingDirectory: String?, request: DebugStartRequest): Int {
            val config = ExecutionConfig()
            config.debugRequest = request
            val execution = Execution(++nextId, Source(program.path ?: "/sdcard/text.js"), config)
            DebugCore.startExecution(execution, { true }, {})
            return execution.id
        }

        fun nextId() = ++nextId
    }

    private class Recorder(override val label: String = "recorder") : DebugFrontend {
        val events = LinkedBlockingQueue<Any>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        override fun onChildEvent(event: DebugChildEvent) {
            events += event
        }

        inline fun <reified T : Any> next(timeoutMillis: Long = 5_000): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no ${T::class.simpleName} in $timeoutMillis ms")
                if (event is T) return event
            }
        }

        inline fun <reified T : Any> none(): Boolean = events.none { it is T }
    }

    private class Child(val execution: Execution, val started: AtomicInteger, val result: Boolean)

    private val host = FakeHost()
    private val core = DebugCore(host)

    @After
    fun tearDown() {
        leases.forEach { it.close() }
    }

    /** A launched parent that runs (configured), with [options]. zh-CN: 已启动并完成配置的父执行, 带 [options]. */
    private fun parent(frontend: DebugFrontend, options: DebugAttachOptions = DebugAttachOptions()): DebugSession {
        leases += core.enableDebugging()
        val session = core.launch(DebugProgram.File("/sdcard/parent.js"), frontend, DebugLaunchOptions(options, false))
        session.configurationDone()
        return session
    }

    /** Starts a child script of [parent] like `engines.execScriptFile`. zh-CN: 像 `engines.execScriptFile` 那样启动 [parent] 的子脚本. */
    private fun child(parent: DebugTarget, path: String = "/sdcard/child.js", engine: String = JavaScriptSource.ENGINE): Child {
        val config = ExecutionConfig()
        config.debugRequest = DebugStartRequest(core, DebugStartRequest.Kind.CHILD, parent = parent)
        val execution = Execution(host.nextId(), Source(path, engine), config)
        val started = AtomicInteger()
        val result = DebugCore.startExecution(execution, {
            started.incrementAndGet()
            true
        }, {})
        return Child(execution, started, result)
    }

    @Test
    fun childJoinsTheParentSessionWithItsState() {
        val recorder = Recorder()
        val parent = parent(recorder, DebugAttachOptions(stopAllThreads = false, justMyCode = false, uiThreadPauseTimeoutMs = 5_000))
        parent.setBreakpoints("/sdcard/child.js", listOf(BreakpointRequest(3, condition = "i > 2")))
        parent.setExceptionBreakpoints(setOf(ExceptionFilter.UNCAUGHT))
        val child = child(parent.target)
        assertTrue(child.result)
        assertEquals(1, child.started.get())
        val attached = recorder.next<DebugChildEvent.Attached>()
        assertEquals(parent.target.executionId, attached.parentExecutionId)
        val session = attached.child
        assertSame(recorder, session.frontend)
        assertSame(parent, session.parent)
        // The child takes the configuration of its parent, so debugging.waitForAttach returns in it too (P2.5).
        assertTrue(session.isConfigured)
        assertEquals(listOf(session), parent.children())
        assertEquals(parent.target.executionId, session.target.parentExecutionId)
        assertSame(session.target, core.target(child.execution.id))
        assertFalse(session.stopAllThreads)
        assertFalse(session.justMyCode)
        assertEquals(5_000L, session.uiThreadPauseTimeoutMs)
        assertEquals(setOf(ExceptionFilter.UNCAUGHT), session.exceptionFilters)
        assertEquals(listOf(BreakpointRequest(3, condition = "i > 2")), session.target.breakpointRequests()[DebugSourceNames.normalize("/sdcard/child.js")])
        assertEquals("child.js / ", session.target.threadNamePrefix)
    }

    @Test
    fun parentDetachDetachesJoinedChildren() {
        val recorder = Recorder()
        val parent = parent(recorder)
        child(parent.target)
        val session = recorder.next<DebugChildEvent.Attached>().child
        parent.detach()
        assertFalse(session.isActive)
        assertTrue(parent.children().isEmpty())
    }

    @Test
    fun childIsATargetOfItsOwnWhenChildScriptsAreNotDebugged() {
        val recorder = Recorder()
        val parent = parent(recorder, DebugAttachOptions(debugChildScripts = false))
        val child = child(parent.target)
        assertEquals(1, child.started.get())
        val target = core.target(child.execution.id)!!
        assertEquals(parent.target.executionId, target.parentExecutionId)
        assertNull(target.session)
        assertEquals(DebugTargetState.RUNNING, target.state)
        assertTrue(recorder.none<DebugChildEvent.Attached>())
    }

    @Test
    fun childOfAParentWithoutSessionIsATargetOfItsOwn() {
        val recorder = Recorder()
        val parent = parent(recorder)
        val target = parent.target
        parent.detach()
        val child = child(target)
        assertEquals(1, child.started.get())
        assertEquals(target.executionId, core.target(child.execution.id)!!.parentExecutionId)
        assertNull(core.target(child.execution.id)!!.session)
    }

    @Test
    fun childNotOnRhinoStartsWithoutTarget() {
        val parent = parent(Recorder())
        val child = child(parent.target, "/sdcard/child.py", "python")
        assertEquals(1, child.started.get())
        assertNull(core.target(child.execution.id))
    }

    @Test
    fun childSessionHoldsUntilASessionOfItsOwnIsConfigured() {
        val recorder = Recorder()
        val parent = parent(recorder, DebugAttachOptions(childSessions = true))
        val child = child(parent.target)
        assertTrue(child.result)
        assertEquals(0, child.started.get())
        val started = recorder.next<DebugChildEvent.TargetStarted>()
        assertEquals(parent.target.executionId, started.parentExecutionId)
        assertEquals(child.execution.id, started.child.executionId)
        assertEquals(DebugTargetState.HELD, started.child.state)
        assertEquals(DebugHoldReason.CHILD, started.child.holdReason)
        assertEquals(parent.target.executionId, started.child.parentExecutionId)
        val own = core.attach(child.execution.id, Recorder("child"), DebugAttachOptions())
        own.configurationDone()
        assertEquals(1, child.started.get())
        assertTrue(recorder.none<DebugChildEvent.Attached>())
        parent.detach()
        assertTrue(own.isActive)
    }

    @Test
    fun heldChildJoinsTheParentSessionAfterTheTimeout() {
        val recorder = Recorder()
        val parent = parent(recorder, DebugAttachOptions(childSessions = true))
        core.childHoldTimeoutMs = 200
        val child = child(parent.target)
        recorder.next<DebugChildEvent.TargetStarted>()
        val attached = recorder.next<DebugChildEvent.Attached>(5_000)
        assertEquals(child.execution.id, attached.child.target.executionId)
        assertSame(parent, attached.child.parent)
        waitFor { child.started.get() == 1 }
        assertEquals(DebugTargetState.RUNNING, attached.child.target.state)
    }

    @Test
    fun heldChildStartsWhenTheParentSessionEnds() {
        val recorder = Recorder()
        val parent = parent(recorder, DebugAttachOptions(childSessions = true))
        val child = child(parent.target)
        recorder.next<DebugChildEvent.TargetStarted>()
        parent.detach()
        assertEquals(1, child.started.get())
        assertNull(core.target(child.execution.id)!!.session)
        assertTrue(recorder.none<DebugChildEvent.Attached>())
    }

    @Test
    fun heldChildStartsWhenTheParentExits() {
        val recorder = Recorder()
        val parent = parent(recorder, DebugAttachOptions(childSessions = true))
        val child = child(parent.target)
        recorder.next<DebugChildEvent.TargetStarted>()
        core.unregister(parent.target)
        assertEquals(1, child.started.get())
    }

    @Test
    fun joinedChildStaysAttachedWhenTheParentExits() {
        val recorder = Recorder()
        val parent = parent(recorder)
        child(parent.target)
        val session = recorder.next<DebugChildEvent.Attached>().child
        core.unregister(parent.target)
        assertTrue(session.isActive)
        assertEquals(listOf(session), parent.children())
        parent.detach()
        assertFalse(session.isActive)
    }

    @Test
    fun debugRunOffersRhinoScriptFiles() {
        assertTrue(DebugRun.isCandidateName("a.js"))
        assertTrue(DebugRun.isCandidateName("A.JS"))
        assertTrue(DebugRun.isCandidateName("a.ts"))
        assertTrue(DebugRun.isCandidateName("a.tsx"))
        assertFalse(DebugRun.isCandidateName("a.node.js"))
        assertFalse(DebugRun.isCandidateName("a.d.ts"))
        assertFalse(DebugRun.isCandidateName("a.py"))
        assertFalse(DebugRun.isCandidateName("a.auto"))
        assertFalse(DebugRun.isCandidateName(null))
    }

    private fun waitFor(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("timed out")
            Thread.sleep(10)
        }
    }
}
