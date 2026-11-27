package org.autojs.autojs.core.debug

import org.autojs.autojs.execution.ScriptExecutionListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * JVM part of the gate of 3-Probe Debugger ROADMAP P7.2 (host): with debugging off the core registers nothing on the host and
 * leaves no debugger on a Context, and a session that stopped, was inspected and ended leaves nothing behind once the last
 * lease closes: no execution listener, no target, no listener of the lease, no reported pause of the UI thread, and the
 * target, the session and the frontend can be collected. The device part is DebugOffGateDeviceTest and the memory gate S18.
 * zh-CN: 3-Probe Debugger ROADMAP P7.2 (宿主) 门禁的 JVM 部分: 调试关闭时核心不在宿主上登记任何东西, 也不在 Context 上留下调试器; 一次停下, 检查后结束的会话
 * 在最后一个租约关闭后不留残留: 没有执行监听器, 没有目标, 没有租约的监听器, 没有报告中的界面线程暂停, 目标, 会话与前端都可被回收. 设备部分是
 * DebugOffGateDeviceTest 与内存门禁 S18.
 */
class DebugResidueTest {

    private val factory = ContextFactory()

    private class FakeHost : DebugHost {
        val listeners = CopyOnWriteArrayList<ScriptExecutionListener>()
        override fun addExecutionListener(listener: ScriptExecutionListener) {
            listeners += listener
        }

        override fun removeExecutionListener(listener: ScriptExecutionListener) {
            listeners -= listener
        }
    }

    private class CoreListener : DebugCoreListener {
        val calls = AtomicInteger()
        override fun onTargetRegistered(target: DebugTarget) {
            calls.incrementAndGet()
        }

        override fun onTargetUnregistered(target: DebugTarget) {
            calls.incrementAndGet()
        }
    }

    // Inspects every stop on the stopped thread itself (frames, scopes, variables, an evaluation, so that handles are made),
    // then resumes it. zh-CN: 在停下的线程上检查每次停下 (帧, 作用域, 变量, 一次求值, 以便产生句柄), 然后继续.
    private class InspectingFrontend : DebugFrontend {
        override val label = "residue"
        val session = AtomicReference<DebugSession>()
        val stops = AtomicInteger()
        val failures = CopyOnWriteArrayList<String>()
        val values = CopyOnWriteArrayList<String>()

        override fun onEvent(event: DebugEvent) {
            if (event !is DebugEvent.Stopped) return
            val session = session.get() ?: return
            stops.incrementAndGet()
            try {
                val frame = session.stackFrames(event.threadId, 0, 1).frames.first()
                val scope = session.scopes(frame.id).first()
                session.variables(scope.variablesReference)
                values += session.evaluate("total", frame.id, EvaluateContext.WATCH).result
            } catch (e: Exception) {
                failures += "${e.javaClass.simpleName}: ${e.message}"
            } finally {
                session.resume()
            }
        }
    }

    private class Run(val target: WeakReference<DebugTarget>, val session: WeakReference<DebugSession>, val frontend: WeakReference<DebugFrontend>)

    // Kept in its own frame, so that no local of the test references the target, the session or the frontend afterwards.
    // zh-CN: 放在单独的栈帧里, 之后测试的局部变量不再引用目标, 会话与前端.
    private fun debugOnce(core: DebugCore): Run {
        val target = DebugTarget(core, 41, "residue.js")
        core.register(target)
        val frontend = InspectingFrontend()
        val session = target.attach(frontend)
        frontend.session.set(session)
        session.setBreakpoints("residue.js", listOf(BreakpointRequest(3)))
        val done = CountDownLatch(1)
        val thread = Thread {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                target.install(cx)
                cx.evaluateString(cx.initStandardObjects(), SCRIPT, "residue.js", 1, null)
            } finally {
                target.threadLeft(Thread.currentThread())
                DebugCore.onBindingCleared(cx)
                Context.exit()
                done.countDown()
            }
        }
        thread.start()
        assertTrue("the script did not end", done.await(10, TimeUnit.SECONDS))
        thread.join(5_000)
        assertEquals(3, frontend.stops.get())
        assertEquals("inspection failed: ${frontend.failures}", emptyList<String>(), frontend.failures.toList())
        assertEquals(listOf("0", "0", "1"), frontend.values.toList())
        // The engine ends: the core unregisters the target and its session ends. zh-CN: 引擎结束: 核心注销目标, 会话随之结束.
        core.unregister(target)
        assertFalse(session.isActive)
        return Run(WeakReference(target), WeakReference(session), WeakReference(frontend))
    }

    private fun awaitCollected(what: String, reference: WeakReference<*>) {
        val deadline = System.currentTimeMillis() + 10_000
        while (reference.get() != null) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("$what is still reachable after the session ended")
            System.gc()
            Thread.sleep(20)
        }
    }

    @Test
    fun withDebuggingOffNothingIsHooked() {
        val host = FakeHost()
        val core = DebugCore(host)
        assertFalse(core.isEnabled)
        assertTrue(host.listeners.isEmpty())
        assertTrue(core.targets().isEmpty())
        // A Context bound again without a target loses the debugger of an earlier target. zh-CN: 不带目标重新绑定的 Context 失去先前目标的调试器.
        val cx = factory.enterContext()
        try {
            DebugTarget(core, 1, "earlier.js").install(cx)
            assertTrue(cx.debugger is ForwardingDebugger)
            DebugCore.onBindingCleared(cx)
            assertNull(cx.debugger)
            assertNull(cx.debuggerContextData)
        } finally {
            Context.exit()
        }
    }

    @Test(timeout = 60_000)
    fun aFinishedSessionLeavesNothingBehind() {
        val host = FakeHost()
        val core = DebugCore(host)
        val listener = CoreListener()
        val lease = core.enableDebugging(listener)
        assertTrue(core.isEnabled)
        assertEquals(1, host.listeners.size)

        val run = debugOnce(core)
        val calls = listener.calls.get()
        lease.close()

        assertFalse(core.isEnabled)
        assertTrue("execution listeners left on the host", host.listeners.isEmpty())
        assertTrue("targets left", core.targets().isEmpty())
        assertFalse("a pause of the UI thread is still reported", DebugCore.isUiThreadPaused)
        // The listener of the closed lease hears nothing more. zh-CN: 已关闭租约的监听器不再收到任何通知.
        val late = DebugTarget(core, 42, "late.js")
        core.register(late)
        core.unregister(late)
        assertEquals(calls, listener.calls.get())
        awaitCollected("the target", run.target)
        awaitCollected("the session", run.session)
        awaitCollected("the frontend", run.frontend)
    }

    private companion object {
        // Line 3 runs three times. zh-CN: 第 3 行运行三次.
        val SCRIPT = """
            var total = 0;
            for (var i = 0; i < 3; i++) {
              total += i;
            }
        """.trimIndent()
    }

}
