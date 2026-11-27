package org.autojs.autojs.core.debug

import org.autojs.autojs.engine.ScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Parents of child scripts outside the core (3-Probe Q99 B): the Rhino scripts a Node.js debug launch starts join its frontend
 * or are held with `node:<n>` as their parent, scripts of a Node.js execution without a debug launch stay top-level, and a
 * Rhino parent keeps no external parent id.
 * zh-CN: 核心之外的子脚本父方 (3-Probe Q99 B): Node.js 调试启动所启动的 Rhino 脚本以 `node:<n>` 为父并入其前端或被持有, 没有调试启动的
 * Node.js 执行所启动的脚本保持顶层, Rhino 父执行不带外部父方 id.
 */
class DebugExternalParentTest {

    private val leases = ArrayList<AutoCloseable>()
    private val parents = ArrayList<DebugExternalParent>()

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
        private var nextId = 500

        override fun addExecutionListener(listener: ScriptExecutionListener) = Unit

        override fun removeExecutionListener(listener: ScriptExecutionListener) = Unit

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

    /** [request] is the debugging request the start saw; the start consumes it from [config]. zh-CN: [request] 是启动时看到的调试请求; 启动会从 [config] 中取走它. */
    private class Child(val execution: Execution, val started: AtomicInteger, val result: Boolean, val config: ExecutionConfig, val request: DebugStartRequest?)

    private val host = FakeHost()
    private val core = DebugCore(host)

    @After
    fun tearDown() {
        parents.forEach { it.close() }
        leases.forEach { it.close() }
    }

    /** A Node.js debug launch `node:1` bound to the runtime execution [key]. zh-CN: 绑定到运行时执行 [key] 的 Node.js 调试启动 `node:1`. */
    private fun nodeParent(frontend: DebugFrontend, options: DebugAttachOptions, key: String, open: AtomicBoolean = AtomicBoolean(true)): DebugExternalParent {
        leases += core.enableDebugging()
        return DebugExternalParent(core, "node:1", frontend, options) { open.get() }.also {
            it.bind(key)
            parents += it
        }
    }

    /** Starts a script from the Node.js execution [key] like the engines bridge does. zh-CN: 像 engines 桥那样从 Node.js 执行 [key] 启动脚本. */
    private fun childOf(key: String?, path: String = "/sdcard/child.js", engine: String = JavaScriptSource.ENGINE): Child {
        val config = DebugCore.markExternalChild(key, ExecutionConfig())
        val request = config.debugRequest as DebugStartRequest?
        val execution = Execution(host.nextId(), Source(path, engine), config)
        val started = AtomicInteger()
        val result = DebugCore.startExecution(execution, {
            started.incrementAndGet()
            true
        }, {})
        return Child(execution, started, result, config, request)
    }

    @Test
    fun childOfADebugLaunchedNodeParentJoinsItsFrontend() {
        val recorder = Recorder()
        val options = DebugAttachOptions(stopAllThreads = false, justMyCode = false)
        nodeParent(recorder, options, "node-exec-a")
        val child = childOf("node-exec-a")
        assertNotNull(child.request)
        assertNull(child.config.debugRequest)
        assertTrue(child.result)
        assertEquals(1, child.started.get())
        val attached = recorder.next<DebugChildEvent.Attached>()
        assertEquals("node:1", attached.parentTargetId)
        assertEquals(DebugExternalParent.NO_EXECUTION, attached.parentExecutionId)
        val session = attached.child
        assertSame(recorder, session.frontend)
        assertNull(session.parent)
        assertFalse(session.stopAllThreads)
        assertFalse(session.justMyCode)
        val target = core.target(child.execution.id)!!
        assertSame(session.target, target)
        assertEquals("node:1", target.parentTargetId)
        assertNull(target.parentExecutionId)
        assertEquals("node:1", target.info().parentTargetId)
        assertTrue(target.threadNamePrefix.startsWith("child.js"))
    }

    @Test
    fun childOfADebugLaunchedNodeParentIsHeldForASessionOfItsOwn() {
        val recorder = Recorder()
        nodeParent(recorder, DebugAttachOptions(childSessions = true), "node-exec-b")
        val child = childOf("node-exec-b")
        assertTrue(child.result)
        assertEquals(0, child.started.get())
        val started = recorder.next<DebugChildEvent.TargetStarted>()
        assertEquals("node:1", started.parentTargetId)
        assertEquals(child.execution.id, started.child.executionId)
        assertEquals(DebugTargetState.HELD, started.child.state)
        assertEquals(DebugHoldReason.CHILD, started.child.holdReason)
        assertEquals("node:1", started.child.parentTargetId)
        val own = core.attach(child.execution.id, Recorder("child"), DebugAttachOptions())
        own.configurationDone()
        assertEquals(1, child.started.get())
        assertTrue(recorder.none<DebugChildEvent.Attached>())
    }

    @Test
    fun heldChildOfANodeParentJoinsAfterTheTimeout() {
        val recorder = Recorder()
        nodeParent(recorder, DebugAttachOptions(childSessions = true), "node-exec-c")
        core.childHoldTimeoutMs = 200
        val child = childOf("node-exec-c")
        recorder.next<DebugChildEvent.TargetStarted>()
        val attached = recorder.next<DebugChildEvent.Attached>(5_000)
        assertEquals("node:1", attached.parentTargetId)
        assertEquals(child.execution.id, attached.child.target.executionId)
        waitFor { child.started.get() == 1 }
        assertEquals(DebugTargetState.RUNNING, attached.child.target.state)
    }

    @Test
    fun heldChildOfANodeParentStartsWhenTheParentCloses() {
        val recorder = Recorder()
        val parent = nodeParent(recorder, DebugAttachOptions(childSessions = true), "node-exec-d")
        val child = childOf("node-exec-d")
        recorder.next<DebugChildEvent.TargetStarted>()
        parent.close()
        assertEquals(1, child.started.get())
        assertNull(core.target(child.execution.id)!!.session)
        assertTrue(recorder.none<DebugChildEvent.Attached>())
        // A closed parent is no longer bound: later scripts are top-level. zh-CN: 关闭的父方不再绑定: 之后的脚本是顶层.
        assertNull(DebugExternalParent.of("node-exec-d"))
        assertNull(childOf("node-exec-d").request)
    }

    @Test
    fun childOfANodeParentIsATargetOfItsOwnWhenChildScriptsAreNotDebugged() {
        val recorder = Recorder()
        nodeParent(recorder, DebugAttachOptions(debugChildScripts = false), "node-exec-e")
        val child = childOf("node-exec-e")
        assertTrue(child.result)
        assertEquals(1, child.started.get())
        val target = core.target(child.execution.id)!!
        assertEquals("node:1", target.parentTargetId)
        assertNull(target.session)
        assertTrue(recorder.events.isEmpty())
    }

    @Test
    fun parentThatLeftItsSessionLeavesChildrenTopLevel() {
        val recorder = Recorder()
        val open = AtomicBoolean(true)
        nodeParent(recorder, DebugAttachOptions(), "node-exec-f", open)
        open.set(false)
        val child = childOf("node-exec-f")
        assertNull(child.request)
        assertTrue(child.result)
        assertEquals(1, child.started.get())
        assertTrue(recorder.events.isEmpty())
    }

    @Test
    fun childNotOnRhinoStartsWithoutTarget() {
        val recorder = Recorder()
        nodeParent(recorder, DebugAttachOptions(), "node-exec-g")
        val child = childOf("node-exec-g", "/sdcard/child.py", "python")
        assertTrue(child.result)
        assertEquals(1, child.started.get())
        assertNull(core.target(child.execution.id))
        assertTrue(recorder.events.isEmpty())
    }

    @Test
    fun scriptOfANodeExecutionWithoutDebugLaunchStaysTopLevel() {
        leases += core.enableDebugging()
        val config = ExecutionConfig()
        assertSame(config, DebugCore.markExternalChild("node-exec-plain", config))
        assertNull(config.debugRequest)
        assertSame(config, DebugCore.markExternalChild(null, config))
        assertSame(config, DebugCore.markExternalChild("", config))
        assertNull(config.debugRequest)
    }

    @Test
    fun rhinoParentKeepsNoExternalParentId() {
        val recorder = Recorder()
        leases += core.enableDebugging()
        val parent = core.launch(DebugProgram.File("/sdcard/parent.js"), recorder, DebugLaunchOptions(DebugAttachOptions(), false))
        parent.configurationDone()
        val config = ExecutionConfig()
        config.debugRequest = DebugStartRequest(core, DebugStartRequest.Kind.CHILD, parent = parent.target)
        val execution = Execution(host.nextId(), Source("/sdcard/child.js"), config)
        assertTrue(DebugCore.startExecution(execution, { true }, {}))
        val attached = recorder.next<DebugChildEvent.Attached>()
        assertNull(attached.parentTargetId)
        assertEquals(parent.target.executionId, attached.parentExecutionId)
        val target = core.target(execution.id)!!
        assertNull(target.parentTargetId)
        assertNull(target.info().parentTargetId)
        assertEquals(parent.target.executionId, target.parentExecutionId)
    }

    @Test
    fun bindingAfterCloseDoesNotRegister() {
        val parent = DebugExternalParent(core, "node:9", Recorder(), DebugAttachOptions())
        parent.close()
        parent.bind("node-exec-h")
        assertNull(DebugExternalParent.of("node-exec-h"))
    }

    private fun waitFor(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("timed out")
            Thread.sleep(10)
        }
    }
}
