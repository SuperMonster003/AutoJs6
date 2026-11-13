package org.autojs.autojs.core.debug

import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device cases of the exception breakpoints and justMyCode (3-Probe Debugger ROADMAP P1.4) on the engine of the host: an
 * exception caught by try / catch stops only for "all"; with no catch, after an await nobody handles, or in a then handler
 * nobody handles, "uncaught" stops at the throw with the frame of the throw on the stack; a rethrow at finally stops once;
 * a step into a call of a built-in module (an internal source, T43) stops at the next line of user code. Each case logs a
 * PASS line with its key values and no script text.
 * zh-CN: 宿主引擎上的异常断点与 justMyCode 设备用例 (3-Probe Debugger ROADMAP P1.4): try / catch 接住的异常只在 "全部" 模式下停; 没有 catch, await
 * 之后没人接, then 处理函数里没人接的异常在 "未捕获" 模式下停在抛出点, 抛出帧在调用栈上; finally 重抛只停一次; 单步进入内置模块 (内部源, T43) 的调用时停在
 * 下一行用户代码. 每个用例输出一行带关键数值的 PASS, 不含脚本文本.
 */
class DebugExceptionsDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val stops = LinkedBlockingQueue<DebugEvent.Stopped>()
        override fun onEvent(event: DebugEvent) {
            if (event is DebugEvent.Stopped) stops += event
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

    // A stop with what the test read while the thread was stopped. zh-CN: 一次停下, 以及测试在线程停下期间读到的内容.
    private class Stop(val event: DebugEvent.Stopped, val top: DebugFrameInfo?, val exception: DebugExceptionDetails?)

    private class Outcome(val stops: List<Stop>, val failure: Throwable?, val mainSource: String)

    /**
     * Runs [script] under a frontend with [filters]; [onStop] answers each stop (resume by default). The script waits at a
     * gate on line 1 until the session is set up, so its own lines start at line 2.
     * zh-CN: 在附加了前端 (过滤器为 [filters]) 的情况下运行 [script]; [onStop] 处理每次停下 (默认继续). 脚本在第 1 行的闸门处等待会话设置完成, 自身的代码从第 2 行开始.
     */
    private fun debug(
        name: String,
        script: String,
        filters: Set<ExceptionFilter>,
        justMyCode: Boolean = true,
        setUp: (DebugTarget, DebugSession) -> Unit = { _, _ -> },
        onStop: (DebugSession, DebugEvent.Stopped) -> Unit = { session, stopped -> session.resume(stopped.threadId) },
    ): Outcome {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                failure.set(e)
                done.countDown()
            }
        }
        val execution = AutoJs.instance.scriptEngineService.execute(StringScriptSource(name, GATE + script.trimIndent() + "\n"), listener, ExecutionConfig())
        try {
            val target = targets.take(execution.id)
            val gate = awaitGate(execution, failure)
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            session.justMyCode = justMyCode
            session.setExceptionBreakpoints(filters)
            setUp(target, session)
            gate.countDown()
            val stops = ArrayList<Stop>()
            val deadline = System.currentTimeMillis() + 20_000
            while (done.count > 0 || frontend.stops.isNotEmpty()) {
                assertTrue("the script did not end", System.currentTimeMillis() < deadline)
                val stopped = frontend.stops.poll(50, TimeUnit.MILLISECONDS) ?: continue
                val top = session.stackTrace(stopped.threadId).firstOrNull()
                val exception = if (stopped.reason == StopReason.EXCEPTION) session.exceptionInfo(stopped.threadId) else null
                stops += Stop(stopped, top, exception)
                onStop(session, stopped)
            }
            return Outcome(stops, failure.get(), target.sourceName)
        } finally {
            (execution.engine as? RhinoJavaScriptEngine)?.takeIf { !it.isDestroyed }?.forceStop()
            lease.close()
        }
    }

    private fun awaitGate(execution: ScriptExecution, failure: AtomicReference<Throwable>): CountDownLatch {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            ((execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(GATE_KEY) as? CountDownLatch)?.let { return it }
            failure.get()?.let { throw AssertionError("script failed before its gate", it) }
            Thread.sleep(20)
        }
        throw AssertionError("script did not publish its gate")
    }

    @Test
    fun aCaughtExceptionStopsOnlyForAll() {
        val script = """
            function f() {
                var local = "caught";
                try {
                    throw new Error(local);
                } catch (e) {
                    local = e.message;
                }
            }
            f();
        """
        val uncaught = debug("p14-caught-u", script, setOf(ExceptionFilter.UNCAUGHT))
        assertNull(uncaught.failure)
        assertEquals(0, uncaught.stops.size)

        val all = debug("p14-caught-a", script, setOf(ExceptionFilter.ALL))
        assertNull(all.failure)
        assertEquals(listOf(5), all.stops.map { it.event.line })
        val stop = all.stops.single()
        val exception = stop.exception!!
        assertEquals(exception, stop.event.exception)
        assertEquals("Error", exception.typeName)
        assertEquals(false, exception.uncaught)
        assertEquals(ExceptionStopKind.THROWN, exception.stopKind)
        assertEquals("f", stop.top?.functionName)
        assertEquals(5, stop.top?.line)
        Log.i(TAG, "PASS caught uncaught_stops=0 all_line=${stop.event.line}")
    }

    @Test
    fun anExceptionWithNoCatchStopsAtTheThrowOnceThroughFinally() {
        val script = """
            function g() {
                var local = 42;
                try {
                    throw new TypeError("no catch");
                } finally {
                    local = 0;
                }
            }
            g();
        """
        for (filter in listOf(ExceptionFilter.UNCAUGHT, ExceptionFilter.ALL)) {
            val outcome = debug("p14-finally-${filter.name.lowercase()}", script, setOf(filter))
            assertNotNull("the script did not fail", outcome.failure)
            assertEquals(listOf(5), outcome.stops.map { it.event.line })
            val stop = outcome.stops.single()
            assertEquals("TypeError", stop.exception!!.typeName)
            assertTrue(stop.exception.uncaught)
            assertEquals(ExceptionStopKind.THROWN, stop.exception.stopKind)
            assertEquals("g", stop.top?.functionName)
            assertEquals(5, stop.top?.line)
            Log.i(TAG, "PASS finally filter=${filter.name.lowercase()} stops=1 line=${stop.event.line}")
        }
    }

    @Test
    fun rejectionsNobodyHandlesStopAtTheThrow() {
        val script = """
            async function a() {
                var local = "late";
                await null;
                throw new Error(local);
            }
            a();
            Promise.resolve().then(function () {
                throw new RangeError("then");
            });
        """
        val outcome = debug("p14-reject", script, setOf(ExceptionFilter.UNCAUGHT))
        assertEquals(setOf(5 to "Error", 9 to "RangeError"), outcome.stops.map { it.event.line to it.exception!!.typeName }.toSet())
        assertEquals(2, outcome.stops.size)
        for (stop in outcome.stops) {
            assertTrue(stop.exception!!.uncaught)
            assertEquals(ExceptionStopKind.THROWN, stop.exception.stopKind)
            assertEquals(stop.event.line, stop.top?.line)
        }
        assertEquals("a", outcome.stops.first { it.event.line == 5 }.top?.functionName)
        Log.i(TAG, "PASS rejections lines=${outcome.stops.map { it.event.line }.sorted()}")
    }

    @Test
    fun aStepIntoABuiltInModuleStopsAtTheNextUserLine() {
        val script = """
            var source = { list: [1, 2, 3] };
            var copy = structuredClone(source);
            var size = copy.list.length;
        """
        fun run(justMyCode: Boolean) = debug(
            "p14-step-${if (justMyCode) "mine" else "all"}", script, emptySet(), justMyCode,
            setUp = { target, session -> session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(3))) },
            onStop = { session, stopped ->
                if (stopped.reason == StopReason.BREAKPOINT) session.step(stopped.threadId, StepKind.INTO) else session.resume(stopped.threadId)
            },
        )
        val mine = run(justMyCode = true)
        assertNull(mine.failure)
        assertEquals(listOf(StopReason.BREAKPOINT to 3, StopReason.STEP to 4), mine.stops.map { it.event.reason to it.event.line })
        assertTrue(mine.stops.all { it.event.sourceName == mine.mainSource })
        Log.i(TAG, "PASS step-into-builtin lines=${mine.stops.map { it.event.line }}")

        // Without justMyCode the step may enter the module; only logged, as the module may have been compiled before.
        // zh-CN: 关闭 justMyCode 时单步可能进入模块; 模块可能早已编译, 所以只记录不断言.
        val all = run(justMyCode = false)
        val second = all.stops.getOrNull(1)?.event
        Log.i(TAG, "INFO step-into-builtin justMyCode=false source=${second?.sourceName} line=${second?.line}")
    }

    private companion object {

        const val TAG = "DebugExceptionsDeviceTest"
        const val GATE_KEY = "p14.gate"

        // Line 1 of every script. zh-CN: 每个脚本的第 1 行.
        const val GATE = "var gate = new java.util.concurrent.CountDownLatch(1); runtime.putProperty(\"$GATE_KEY\", gate); gate.await();\n"

    }

}
