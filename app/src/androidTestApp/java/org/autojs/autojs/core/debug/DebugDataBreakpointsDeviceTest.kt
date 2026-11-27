package org.autojs.autojs.core.debug

import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the data breakpoints of the debug core (3-Probe Debugger ROADMAP P10.2b, T227 / T228), in a script
 * run by the production engine: an object property, an array element, a global variable, a closure variable and a register
 * local each stop at the line after the write, with the line of the write and the new value; the watch of the register local
 * ends with its frame. Logs one PASS line per kind.
 * zh-CN: 调试核心数据断点的设备验收 (3-Probe Debugger ROADMAP P10.2b, T227 / T228), 脚本由生产引擎运行: 对象属性, 数组元素, 全局变量, 闭包变量与寄存器局部变量
 * 各自在写入之后的一行停下, 并给出写入的行与新值; 寄存器局部变量的监视随其帧结束. 每种输出一行 PASS.
 */
class DebugDataBreakpointsDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val events = LinkedBlockingQueue<DebugEvent>()
        val history: MutableList<DebugEvent> = Collections.synchronizedList(ArrayList())

        override fun onEvent(event: DebugEvent) {
            history += event
            events += event
        }

        inline fun <reified T : DebugEvent> all(): List<T> = synchronized(history) { history.filterIsInstance<T>() }

        inline fun <reified T : DebugEvent> await(timeoutMs: Long = 10_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no matching ${T::class.simpleName} within $timeoutMs ms")
                if (event is T && predicate(event)) return event
            }
        }
    }

    private class Targets : DebugCoreListener {
        val registered = LinkedBlockingQueue<DebugTarget>()
        override fun onTargetRegistered(target: DebugTarget) {
            registered += target
        }

        fun take(executionId: Int): DebugTarget {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                val target = registered.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (target.executionId == executionId) return target
            }
            throw AssertionError("execution $executionId got no target event")
        }
    }

    private class Run(val execution: ScriptExecution, val done: CountDownLatch, val failure: AtomicReference<Throwable>) {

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

    private fun DebugSession.scopeOf(threadId: Int, kind: DebugScopeKind): Int {
        val frame = stackFrames(threadId).frames.first().id
        return scopes(frame).single { it.kind == kind }.variablesReference
    }

    private fun DebugSession.childOf(reference: Int, name: String): Int = variables(reference).single { it.name == name }.variablesReference

    @Test
    fun objectPropertyArrayElementGlobalClosureAndRegisterLocal() {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start("p10-data-breakpoints", MAIN)
        try {
            val target = targets.take(run.execution.id)
            val gate = run.awaitProperty<CountDownLatch>("p10.gate")
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            gate.countDown()

            val requests = ArrayList<DataBreakpointRequest>()
            fun watch(reference: Int, name: String, description: String): Int {
                val info = session.dataBreakpointInfo(reference, name)
                assertNull("$name: ${info.problem}", info.problem)
                assertEquals(description, info.description)
                requests += DataBreakpointRequest(info.dataId ?: throw AssertionError("$name: no dataId"))
                val states = session.setDataBreakpoints(requests)
                assertTrue("not verified: $states", states.all { it.verified })
                return states.last().id
            }

            // Expects a stop at [line] for a write at [writeLine] of [value] by [id]. zh-CN: 期望因 [id] 在 [writeLine] 写入 [value] 而停在 [line].
            fun expect(kind: String, id: Int, description: String, value: String, writeLine: Int, line: Int) {
                session.resume()
                val stopped = frontend.await<DebugEvent.Stopped>()
                val hit = stopped.dataBreakpoint ?: throw AssertionError("$kind: stopped for ${stopped.reason} at ${stopped.line}")
                assertEquals(StopReason.BREAKPOINT, stopped.reason)
                assertEquals(listOf(id), stopped.hitBreakpointIds)
                assertEquals(line, stopped.line)
                assertEquals(DataBreakpointHit(listOf(id), description, value, target.sourceName, writeLine, 1), hit)
                Log.i(TAG, "PASS $kind value=$value write=$writeLine stop=$line")
            }

            val top = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.DEBUGGER_STATEMENT, top.reason)
            assertEquals(22, top.line)
            val locals = session.scopeOf(top.threadId, DebugScopeKind.LOCALS)
            val property = watch(session.childOf(locals, "o"), "x", "o.x")
            val element = watch(session.childOf(locals, "a"), "1", "a[1]")
            val global = watch(session.scopeOf(top.threadId, DebugScopeKind.GLOBAL), "g", "g")
            expect("object-property", property, "o.x", "1", 23, 24)
            expect("array-element", element, "a[1]", "7", 24, 25)
            expect("global-variable", global, "g", "3", 25, 26)

            session.resume()
            val inner = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.DEBUGGER_STATEMENT, inner.reason)
            val closure = watch(session.scopeOf(inner.threadId, DebugScopeKind.CLOSURE), "c", "c")
            expect("closure-variable", closure, "c", "1", 11, 12)

            session.resume()
            val work = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.DEBUGGER_STATEMENT, work.reason)
            val register = watch(session.scopeOf(work.threadId, DebugScopeKind.LOCALS), "local", "local")
            expect("register-local", register, "local", "10", 18, 19)

            session.resume()
            val gone = frontend.await<DebugEvent.DataBreakpointChanged>().breakpoint
            assertEquals(register, gone.id)
            assertEquals(DataBreakpointProblem.GONE, gone.problem)
            run.finish()
            assertEquals("stops", 8, frontend.all<DebugEvent.Stopped>().size)
            Log.i(TAG, "PASS register-local-ends-with-frame")
        } finally {
            run.stop()
            lease.close()
        }
    }

    private companion object {

        const val TAG = "DebugDataBreakpointsDeviceTest"

        // Line numbers are fixed: the `debugger` of the top level is at line 22. zh-CN: 行号固定: 顶层的 `debugger` 在第 22 行.
        val MAIN = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p10.gate", gate);
            gate.await();
            var g = 0;
            var o = {x: 0};
            var a = [0, 0, 0];
            function counter() {
                var c = 0;
                return function () {
                    debugger;
                    c++;
                    return c;
                };
            }
            function work(n) {
                var local = 0;
                debugger;
                local = n * 2;
                return local;
            }
            var inc = counter();
            debugger;
            o.x = 1;
            a[1] = 7;
            g = 3;
            inc();
            work(5);
        """.trimIndent() + "\n"

    }

}
