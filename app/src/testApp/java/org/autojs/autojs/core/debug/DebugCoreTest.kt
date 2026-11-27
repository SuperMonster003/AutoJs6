package org.autojs.autojs.core.debug

import org.autojs.autojs.execution.ScriptExecutionListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests of the process-wide debug core (3-Probe Debugger ROADMAP P1.1): the lease that registers the execution listener,
 * the registration of targets and the single controlling frontend of a target.
 * zh-CN: 进程级调试核心的 JVM 测试 (3-Probe Debugger ROADMAP P1.1): 登记执行监听器的租约, 目标的登记与注销, 以及目标唯一的控制前端.
 */
class DebugCoreTest {

    private class FakeHost : DebugHost {
        val listeners = ArrayList<ScriptExecutionListener>()
        override fun addExecutionListener(listener: ScriptExecutionListener) {
            listeners += listener
        }

        override fun removeExecutionListener(listener: ScriptExecutionListener) {
            listeners -= listener
        }
    }

    private class Frontend(override val label: String) : DebugFrontend {
        val events = ArrayList<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
            synchronized(events) { events += event }
        }
    }

    private class CoreListener : DebugCoreListener {
        val registered = ArrayList<Int>()
        val unregistered = ArrayList<Int>()
        override fun onTargetRegistered(target: DebugTarget) {
            registered += target.executionId
        }

        override fun onTargetUnregistered(target: DebugTarget) {
            unregistered += target.executionId
        }
    }

    @Test
    fun theExecutionListenerIsRegisteredOnlyWhileALeaseIsOpen() {
        val host = FakeHost()
        val core = DebugCore(host)
        assertFalse(core.isEnabled)
        assertEquals(0, host.listeners.size)

        val first = core.enableDebugging()
        val second = core.enableDebugging()
        assertTrue(core.isEnabled)
        assertEquals(1, host.listeners.size)

        first.close()
        first.close()
        assertTrue(core.isEnabled)
        assertEquals(1, host.listeners.size)

        second.close()
        assertFalse(core.isEnabled)
        assertEquals(0, host.listeners.size)
    }

    @Test
    fun targetsAreRegisteredAndUnregistered() {
        val core = DebugCore(FakeHost())
        val listener = CoreListener()
        val lease = core.enableDebugging(listener)
        val target = DebugTarget(core, executionId = 7, sourceName = "/sdcard/a.js")

        core.register(target)
        assertSame(target, core.target(7))
        assertEquals(listOf(target), core.targets())
        assertEquals(listOf(7), listener.registered)

        core.unregister(target)
        assertNull(core.target(7))
        assertTrue(target.isClosed)
        assertEquals(listOf(7), listener.unregistered)

        core.unregister(target)
        assertEquals(listOf(7), listener.unregistered)
        lease.close()
    }

    @Test
    fun closingTheLastLeaseEndsEveryTarget() {
        val core = DebugCore(FakeHost())
        val listener = CoreListener()
        val lease = core.enableDebugging(listener)
        val a = DebugTarget(core, 1, "a.js")
        val b = DebugTarget(core, 2, "b.js")
        core.register(a)
        core.register(b)
        val frontend = Frontend("f")
        a.attach(frontend)

        lease.close()

        assertTrue(a.isClosed)
        assertTrue(b.isClosed)
        assertEquals(emptyList<DebugTarget>(), core.targets())
        assertEquals(listOf(DebugEvent.TargetExited(1, null)), frontend.events)
        // The listener of the lease is gone with it. zh-CN: 租约的监听器随租约一起移除.
        assertEquals(emptyList<Int>(), listener.unregistered)
    }

    @Test
    fun aSecondFrontendCannotControlATarget() {
        val core = DebugCore(FakeHost())
        val target = DebugTarget(core, 3, "c.js")
        core.register(target)
        val editor = Frontend("editor")
        val remote = Frontend("192.168.1.2")

        val session = core.attach(3, editor)
        assertSame(session, core.attach(3, editor))
        val error = assertThrows(DebugException::class.java) { core.attach(3, remote) }
        assertEquals(DebugError.ALREADY_CONTROLLED, error.error)
        assertTrue(error.message!!.contains("editor"))

        session.detach()
        assertFalse(session.isActive)
        assertEquals(DebugError.DETACHED, assertThrows(DebugException::class.java) { session.resume() }.error)

        val remoteSession = core.attach(3, remote)
        assertTrue(remoteSession.isActive)

        core.unregister(target)
        assertEquals(listOf(DebugEvent.TargetExited(3, null)), remote.events)
        assertEquals(DebugError.NO_SUCH_TARGET, assertThrows(DebugException::class.java) { core.attach(3, remote) }.error)
        assertEquals(DebugError.NOT_ATTACHABLE, assertThrows(DebugException::class.java) { target.attach(remote) }.error)
    }

    @Test
    fun theErrorOfTheExecutionGoesWithTargetExited() {
        val target = DebugTarget(null, 4, "d.js")
        val frontend = Frontend("f")
        target.attach(frontend)
        val error = IllegalStateException("boom")
        target.exitError = error

        target.close()
        target.close()

        assertEquals(listOf(DebugEvent.TargetExited(4, error)), frontend.events)
    }

    @Test
    fun registeringTheSameExecutionAgainEndsTheOldTarget() {
        val core = DebugCore(FakeHost())
        val old = DebugTarget(core, 5, "e.js")
        val new = DebugTarget(core, 5, "e.js")
        core.register(old)
        core.register(new)
        assertTrue(old.isClosed)
        assertFalse(new.isClosed)
        assertSame(new, core.target(5))
    }

}
