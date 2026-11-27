package org.autojs.autojs.core.debug

import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.runtime.api.modules.debugging.Debugging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory

/**
 * The debug core behind [DebugHooks] in the app flavor ([DebugCoreHooks], docs/inrt-slim/ROADMAP.md P6.19, D48): the hooks
 * reach the targets and requests of the core as the engine and the Context did before, and the `debugging` module reads a
 * target through [DebuggingTarget] (attached or not, the events of attach / detach). The registration itself is exercised by
 * the device tests of the core, which run in the app.
 *
 * zh-CN: app 风味中 [DebugHooks] 背后的调试核心 ([DebugCoreHooks], docs/inrt-slim/ROADMAP.md P6.19, D48): 钩子像加入钩子之前的引擎与 Context 一样到达核心的
 * 目标与请求, `debugging` 模块经 [DebuggingTarget] 读取目标 (是否附加, attach / detach 事件). 注册本身由在宿主中运行的调试核心设备测试覆盖.
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
class DebugCoreHooksTest {

    private class FakeHost : DebugHost {
        override fun addExecutionListener(listener: ScriptExecutionListener) = Unit
        override fun removeExecutionListener(listener: ScriptExecutionListener) = Unit
    }

    private class Frontend(override val label: String) : DebugFrontend {
        override fun onEvent(event: DebugEvent) = Unit
    }

    private val core = DebugCore(FakeHost())

    private fun target(id: Int): DebugTarget = DebugTarget(core, id, "hooks-$id.js").also { core.register(it) }

    @Test
    fun aChildOfAnOpenTargetGetsARequestOfTheCore() {
        val parent = target(21)
        val config = ExecutionConfig()
        assertSame(config, DebugCoreHooks.markChild(parent, config))
        val request = config.debugRequest as DebugStartRequest
        assertSame(core, request.core)
        assertEquals(DebugStartRequest.Kind.CHILD, request.kind)
        assertSame(parent, request.parent)

        val closed = target(22).also { core.unregister(it) }
        val other = ExecutionConfig()
        assertSame(other, DebugCoreHooks.markChild(closed, other))
        assertNull(other.debugRequest)
    }

    @Test
    fun theTargetHooksInstallAndRemoveTheDebuggerOfTheTarget() {
        val target = target(23)
        val cx = ContextFactory().enterContext()
        try {
            DebugCoreHooks.install(target, cx)
            assertSame(target.debugger, cx.debugger)
            DebugCoreHooks.onBindingCleared(cx)
            assertNull(cx.debugger)
        } finally {
            Context.exit()
        }
        DebugCoreHooks.targetEnded(target)
        assertTrue(target.isClosed)
        assertNull(core.target(23))
        assertNull(DebugCoreHooks.debuggee(target))
    }

    @Test
    fun theDebuggingModuleReadsAttachAndDetach() {
        val target = target(24)
        val debuggee = DebugCoreHooks.debuggee(target) ?: throw AssertionError("an open target has a debuggee")
        assertFalse(debuggee.isAttached)
        assertFalse(debuggee.waitForAttach(0))
        val events = ArrayList<String>()
        val watch = debuggee.watch { event, values -> events += "$event:${values?.get("frontend")}" }
        val session = core.attach(24, Frontend(DebugFrontend.EDITOR_LABEL))
        assertTrue(debuggee.isAttached)
        session.configurationDone()
        assertTrue(debuggee.waitForAttach(0))
        session.detach()
        watch.close()
        core.attach(24, Frontend("remote")).detach()
        assertEquals(listOf("${Debugging.EVENT_ATTACH}:${Debugging.FRONTEND_EDITOR}", "${Debugging.EVENT_DETACH}:null"), events)
        assertFalse(DebugCoreHooks.isUiThreadPaused)
    }

}
