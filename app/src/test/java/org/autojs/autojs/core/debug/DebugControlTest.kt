package org.autojs.autojs.core.debug

import org.autojs.autojs.execution.ScriptExecutionListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests of the control listener of a debug target (3-Probe Debugger ROADMAP P2.5, used by the `debugging` module): attach,
 * the first configurationDone of a session, detach and the end of a target with a session, each once and in order; a listener
 * that throws does not keep the others from running; a removed listener hears nothing.
 * zh-CN: 调试目标控制监听器的 JVM 测试 (3-Probe Debugger ROADMAP P2.5, 供 `debugging` 模块使用): 附加, 会话的第一次 configurationDone,
 * 分离与带会话的目标结束各通知一次且按顺序; 抛出异常的监听器不妨碍其他监听器; 移除后的监听器不再收到通知.
 */
class DebugControlTest {

    private class FakeHost : DebugHost {
        override fun addExecutionListener(listener: ScriptExecutionListener) = Unit
        override fun removeExecutionListener(listener: ScriptExecutionListener) = Unit
    }

    private class Frontend(override val label: String) : DebugFrontend {
        override fun onEvent(event: DebugEvent) = Unit
    }

    private class Recorder : DebugControlListener {
        val calls = ArrayList<String>()
        override fun onAttached(target: DebugTarget, session: DebugSession) {
            calls += "attach:${target.executionId}:${session.frontend.label}:${session.isConfigured}"
        }

        override fun onConfigured(target: DebugTarget, session: DebugSession) {
            calls += "configured:${session.frontend.label}:${session.isConfigured}"
        }

        override fun onDetached(target: DebugTarget, session: DebugSession) {
            calls += "detach:${session.frontend.label}"
        }
    }

    private class Throwing : DebugControlListener {
        override fun onAttached(target: DebugTarget, session: DebugSession) = throw IllegalStateException("attach")
        override fun onConfigured(target: DebugTarget, session: DebugSession) = throw IllegalStateException("configured")
        override fun onDetached(target: DebugTarget, session: DebugSession) = throw IllegalStateException("detach")
    }

    @Test
    fun attachTheFirstConfigurationAndDetachAreReportedOnceEach() {
        val core = DebugCore(FakeHost())
        val target = DebugTarget(core, 11, "a.js")
        core.register(target)
        val recorder = Recorder()
        target.addControlListener(Throwing())
        target.addControlListener(recorder)

        val session = core.attach(11, Frontend("remote"))
        assertFalse(session.isConfigured)
        session.configurationDone()
        session.configurationDone()
        assertTrue(session.isConfigured)
        session.detach()

        assertEquals(listOf("attach:11:remote:false", "configured:remote:true", "detach:remote"), recorder.calls)
    }

    @Test
    fun theEndOfATargetWithASessionIsADetach() {
        val core = DebugCore(FakeHost())
        val target = DebugTarget(core, 12, "b.js")
        core.register(target)
        val recorder = Recorder()
        target.addControlListener(recorder)

        val session = core.attach(12, Frontend("editor"))
        session.configurationDone()
        core.unregister(target)
        assertFalse(session.isActive)

        assertEquals(listOf("attach:12:editor:false", "configured:editor:true", "detach:editor"), recorder.calls)
    }

    @Test
    fun theEndOfATargetWithoutASessionIsNotReported() {
        val core = DebugCore(FakeHost())
        val target = DebugTarget(core, 13, "c.js")
        core.register(target)
        val recorder = Recorder()
        target.addControlListener(recorder)

        core.attach(13, Frontend("remote")).detach()
        core.unregister(target)

        assertEquals(listOf("attach:13:remote:false", "detach:remote"), recorder.calls)
    }

    @Test
    fun aRemovedListenerHearsNothing() {
        val core = DebugCore(FakeHost())
        val target = DebugTarget(core, 14, "d.js")
        core.register(target)
        val recorder = Recorder()
        target.addControlListener(recorder)
        target.removeControlListener(recorder)

        val session = core.attach(14, Frontend("remote"))
        session.configurationDone()
        session.detach()

        assertTrue(recorder.calls.isEmpty())
    }

    @Test
    fun aNewSessionIsNotConfiguredUntilItsOwnConfigurationDone() {
        val core = DebugCore(FakeHost())
        val target = DebugTarget(core, 15, "e.js")
        core.register(target)
        val recorder = Recorder()
        target.addControlListener(recorder)

        val first = core.attach(15, Frontend("editor"))
        first.configurationDone()
        first.detach()
        val second = core.attach(15, Frontend("remote"))
        assertFalse(second.isConfigured)
        second.configurationDone()

        assertEquals(
            listOf("attach:15:editor:false", "configured:editor:true", "detach:editor", "attach:15:remote:false", "configured:remote:true"),
            recorder.calls,
        )
    }

}
