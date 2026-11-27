package org.autojs.autojs.core.debug

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.ScriptableObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicIntegerArray

/**
 * JVM tests of the steps and the exception breakpoints of the debug core (3-Probe Debugger ROADMAP P1.4): "all" and
 * "uncaught" with try / catch, finally and async code, one stop per exception, the fallbacks of the outermost frame and of
 * unhandled rejections, the exception details, engine control flow that never stops, and justMyCode for steps and exceptions.
 * zh-CN: 调试核心单步与异常断点的 JVM 测试 (3-Probe Debugger ROADMAP P1.4): try / catch, finally 与 async 代码下的 "全部" 与 "未捕获", 每个异常只停一次,
 * 最外层帧与未处理拒绝的兜底, 异常详情, 从不停下的引擎控制流, 以及单步与异常的 justMyCode.
 */
class DebugExceptionsTest {

    private val factory = ContextFactory()
    private val counts = AtomicIntegerArray(4)
    private val started = ArrayList<Thread>()

    private class Recorder : DebugFrontend {
        override val label = "recorder"
        val events = LinkedBlockingQueue<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        inline fun <reified T : DebugEvent> next(timeoutMillis: Long = 10_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no ${T::class.simpleName} in $timeoutMillis ms")
                if (event is T && predicate(event)) return event
            }
        }

        inline fun <reified T : DebugEvent> rest(): List<T> = events.toList().filterIsInstance<T>()
    }

    // Runs the scripts one after another on a new thread with `counts` in scope, and hands the unhandled rejections to the debug
    // core after each like the microtask checkpoint of the host. Stops at the first script that fails.
    // zh-CN: 在新线程上依次运行脚本, 作用域中有 `counts`, 每个脚本之后像宿主的微任务检查点一样把未处理的拒绝交给调试核心. 遇到第一个失败的脚本即停止.
    private inner class ScriptThread(val target: DebugTarget, private val scripts: List<Pair<String, String>>) : Thread("script-ex") {

        @Volatile
        var error: Throwable? = null

        override fun run() {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                cx.setTrackUnhandledPromiseRejections(true)
                target.install(cx)
                val scope = cx.initStandardObjects()
                ScriptableObject.putProperty(scope, "counts", Context.javaToJS(counts, scope))
                for ((name, source) in scripts) {
                    cx.evaluateString(scope, source, name, 1, null)
                    cx.unhandledPromiseTracker.process { reason -> DebugCore.onUnhandledRejection(cx, reason) }
                }
            } catch (e: Throwable) {
                error = e
            } finally {
                target.threadLeft(this)
                Context.exit()
            }
        }
    }

    private fun run(target: DebugTarget, vararg scripts: Pair<String, String>) = ScriptThread(target, scripts.toList()).also {
        started += it
        it.start()
    }

    private fun ScriptThread.finish() {
        join(10_000)
        assertFalse("the script does not end", isAlive)
        error?.let { throw AssertionError("script failed", it) }
    }

    // The script ends by an uncaught JavaScript exception. zh-CN: 脚本因未捕获的 JavaScript 异常结束.
    private fun ScriptThread.fails() {
        join(10_000)
        assertFalse("the script does not end", isAlive)
        assertTrue("unexpected end: $error", error is JavaScriptException)
    }

    private fun attach(id: Int, name: String, vararg filters: ExceptionFilter, justMyCode: Boolean = true): Triple<DebugTarget, Recorder, DebugSession> {
        val target = DebugTarget(null, id, name)
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.justMyCode = justMyCode
        session.setExceptionBreakpoints(filters.toSet())
        return Triple(target, recorder, session)
    }

    // Resumes at every stop until the script ends; returns the stops. zh-CN: 每次停下都继续, 直到脚本结束; 返回全部停下.
    private fun stopsUntilEnd(recorder: Recorder, session: DebugSession, thread: ScriptThread): List<DebugEvent.Stopped> {
        val stops = ArrayList<DebugEvent.Stopped>()
        val deadline = System.currentTimeMillis() + 20_000
        while (true) {
            val event = recorder.events.poll(50, TimeUnit.MILLISECONDS)
            if (event == null) {
                if (!thread.isAlive && recorder.events.isEmpty()) break
                if (System.currentTimeMillis() > deadline) throw AssertionError("the script does not go on")
                continue
            }
            if (event is DebugEvent.Stopped) {
                stops += event
                session.resume()
            }
        }
        return stops
    }

    @After
    fun tearDown() {
        started.forEach { it.join(10_000) }
    }

    private val tryCatch = """
        function f() {
          try {
            throw new Error("boom");
          } catch (e) {
            counts.incrementAndGet(0);
          }
        }
        f();
    """.trimIndent()

    @Test(timeout = 30_000)
    fun aCaughtExceptionStopsOnlyForAll() {
        val (target, recorder, session) = attach(1, "tc.js", ExceptionFilter.UNCAUGHT)
        val thread = run(target, "tc.js" to tryCatch)
        assertTrue(stopsUntilEnd(recorder, session, thread).isEmpty())
        thread.finish()
        assertEquals(1, counts[0])

        counts.set(0, 0)
        val (target2, recorder2, session2) = attach(2, "tc.js", ExceptionFilter.ALL, ExceptionFilter.UNCAUGHT)
        val thread2 = run(target2, "tc.js" to tryCatch)
        val stopped = recorder2.next<DebugEvent.Stopped>()
        assertEquals(StopReason.EXCEPTION, stopped.reason)
        assertEquals("tc.js", stopped.sourceName)
        assertEquals(3, stopped.line)
        val details = stopped.exception!!
        assertEquals("Error", details.typeName)
        assertEquals("boom", details.message)
        assertFalse(details.uncaught)
        assertEquals(ExceptionFilter.ALL, details.filter)
        assertEquals(ExceptionStopKind.THROWN, details.stopKind)
        assertEquals("    at f (tc.js:3)", details.stackTrace.lines().first())
        assertEquals(details, session2.exceptionInfo(stopped.threadId))
        assertEquals(0, counts[0])
        session2.resume()
        thread2.finish()
        assertEquals(1, counts[0])
        assertTrue(recorder2.rest<DebugEvent.Stopped>().isEmpty())
    }

    @Test(timeout = 30_000)
    fun anExceptionNobodyCatchesStopsAtTheThrowOnce() {
        val (target, recorder, session) = attach(3, "nc.js", ExceptionFilter.UNCAUGHT)
        val source = """
            function g() {
              var local = 5;
              throw new TypeError("bad");
            }
            g();
        """.trimIndent()
        val thread = run(target, "nc.js" to source)
        val stops = stopsUntilEnd(recorder, session, thread)
        thread.fails()
        assertEquals(1, stops.size)
        val details = stops[0].exception!!
        assertEquals(3, stops[0].line)
        assertEquals("TypeError", details.typeName)
        assertEquals("bad", details.message)
        assertTrue(details.uncaught)
        assertEquals(ExceptionFilter.UNCAUGHT, details.filter)
        assertEquals(listOf("    at g (nc.js:3)", "    at <anonymous> (nc.js:5)"), details.stackTrace.lines())
    }

    @Test(timeout = 30_000)
    fun aRethrowAtFinallyStopsOnce() {
        val source = """
            function h() {
              try {
                throw new Error("x");
              } finally {
                counts.incrementAndGet(0);
              }
            }
            try { h(); } catch (e) { counts.incrementAndGet(1); }
            h();
        """.trimIndent()
        val (target, recorder, session) = attach(4, "fin.js", ExceptionFilter.ALL)
        val thread = run(target, "fin.js" to source)
        val stops = stopsUntilEnd(recorder, session, thread)
        thread.fails()
        assertEquals(listOf(3, 3), stops.map { it.line })
        assertEquals(listOf(false, true), stops.map { it.exception!!.uncaught })
        assertEquals(2, counts[0])
        assertEquals(1, counts[1])

        counts.set(0, 0)
        counts.set(1, 0)
        val (target2, recorder2, session2) = attach(5, "fin.js", ExceptionFilter.UNCAUGHT)
        val thread2 = run(target2, "fin.js" to source)
        val stops2 = stopsUntilEnd(recorder2, session2, thread2)
        thread2.fails()
        assertEquals(listOf(3), stops2.map { it.line })
        assertTrue(stops2[0].exception!!.uncaught)
    }

    @Test(timeout = 30_000)
    fun rejectionsNobodyHandlesStopAtTheThrow() {
        val source = """
            async function a() {
              await null;
              throw new Error("late");
            }
            a();
            Promise.resolve().then(function () {
              throw new RangeError("then");
            });
        """.trimIndent()
        val (target, recorder, session) = attach(6, "rj.js", ExceptionFilter.UNCAUGHT)
        val thread = run(target, "rj.js" to source)
        val first = recorder.next<DebugEvent.Stopped>()
        // The frame of the throw is on the stack. zh-CN: 抛出点所在帧在调用栈上.
        val top = session.stackTrace(first.threadId).first()
        assertEquals(first.line, top.line)
        session.resume()
        val stops = listOf(first) + stopsUntilEnd(recorder, session, thread)
        thread.finish()
        assertEquals(setOf(3 to "Error", 7 to "RangeError"), stops.map { it.line to it.exception!!.typeName }.toSet())
        assertEquals(2, stops.size)
        assertTrue(stops.all { it.exception!!.uncaught && it.exception!!.stopKind == ExceptionStopKind.THROWN })
    }

    @Test(timeout = 30_000)
    fun anAwaitInTryCatchesTheRejection() {
        val source = """
            async function inner() {
              await null;
              throw new Error("in");
            }
            async function outer() {
              try {
                await inner();
              } catch (e) {
                counts.incrementAndGet(0);
              }
            }
            outer();
        """.trimIndent()
        val (target, recorder, session) = attach(7, "aw.js", ExceptionFilter.UNCAUGHT)
        val thread = run(target, "aw.js" to source)
        assertTrue(stopsUntilEnd(recorder, session, thread).isEmpty())
        thread.finish()
        assertEquals(1, counts[0])

        counts.set(0, 0)
        val (target2, recorder2, session2) = attach(8, "aw.js", ExceptionFilter.ALL)
        val thread2 = run(target2, "aw.js" to source)
        val stops = stopsUntilEnd(recorder2, session2, thread2)
        thread2.finish()
        // The rejection seen again at the await is the same exception. zh-CN: 在 await 处再次见到的拒绝是同一个异常.
        assertEquals(listOf(3), stops.map { it.line })
        assertFalse(stops[0].exception!!.uncaught)
    }

    @Test(timeout = 30_000)
    fun aCatchAfterTheCallStillStopsAtTheThrowQ45() {
        val source = """
            async function f() {
              throw new Error("q45");
            }
            f().catch(function (e) { counts.incrementAndGet(0); });
        """.trimIndent()
        val (target, recorder, session) = attach(9, "q45.js", ExceptionFilter.UNCAUGHT)
        val thread = run(target, "q45.js" to source)
        val stops = stopsUntilEnd(recorder, session, thread)
        thread.finish()
        assertEquals(listOf(2), stops.map { it.line })
        assertEquals(1, counts[0])
    }

    @Test(timeout = 30_000)
    fun anUnhandledRejectionWithNoThrowStopsWithNoFrame() {
        val source = """
            var e = new Error("r");
            Promise.reject(e);
            counts.incrementAndGet(0);
        """.trimIndent()
        val (target, recorder, session) = attach(10, "nr.js", ExceptionFilter.UNCAUGHT)
        val thread = run(target, "nr.js" to source)
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(1, counts[0])
        assertEquals(StopReason.EXCEPTION, stopped.reason)
        assertEquals("nr.js", stopped.sourceName)
        assertEquals(1, stopped.line)
        val details = stopped.exception!!
        assertEquals(ExceptionStopKind.UNHANDLED_REJECTION, details.stopKind)
        assertEquals("r", details.message)
        assertTrue(details.uncaught)
        assertTrue(session.stackTrace(stopped.threadId).isEmpty())
        session.resume()
        thread.finish()

        // A rejection that stopped at its throw does not stop again. zh-CN: 已在抛出点停过的拒绝不再停下.
        val (target2, recorder2, session2) = attach(11, "nr2.js", ExceptionFilter.UNCAUGHT)
        val thread2 = run(target2, "nr2.js" to "async function c() {\n  throw new Error(\"c\");\n}\nc();\n")
        val stops = stopsUntilEnd(recorder2, session2, thread2)
        thread2.finish()
        assertEquals(listOf(ExceptionStopKind.THROWN), stops.map { it.exception!!.stopKind })
    }

    @Test(timeout = 30_000)
    fun closingAGeneratorDoesNotStop() {
        val source = """
            function* gen() {
              try {
                yield 1;
              } finally {
                counts.incrementAndGet(0);
              }
            }
            var it = gen();
            it.next();
            it.return(2);
        """.trimIndent()
        val (target, recorder, session) = attach(12, "gen.js", ExceptionFilter.ALL, ExceptionFilter.UNCAUGHT)
        val thread = run(target, "gen.js" to source)
        assertTrue(stopsUntilEnd(recorder, session, thread).isEmpty())
        thread.finish()
        assertEquals(1, counts[0])
    }

    // An internal source (T43) like a built-in module. zh-CN: 类似内置模块的内部源 (T43).
    private val libName = "file:///android_asset/modules/__lib__.js"
    private val lib = """
        function libCall(cb) {
          var x = 1;
          cb();
          return x;
        }
        function libThrow() {
          throw new Error("lib");
        }
    """.trimIndent()

    private fun stepStops(id: Int, justMyCode: Boolean, kinds: List<StepKind>): List<String> {
        val main = """
            function user() {
              counts.incrementAndGet(0);
            }
            debugger;
            libCall(user);
            counts.incrementAndGet(1);
        """.trimIndent()
        val (target, recorder, session) = attach(id, "main.js", justMyCode = justMyCode)
        val thread = run(target, libName to lib, "main.js" to main)
        val first = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.DEBUGGER_STATEMENT, first.reason)
        val stops = arrayListOf("${first.sourceName}:${first.line}")
        for (kind in kinds) {
            session.step(first.threadId, kind)
            val stopped = recorder.next<DebugEvent.Stopped>()
            assertEquals(StopReason.STEP, stopped.reason)
            stops += "${stopped.sourceName}:${stopped.line}"
        }
        session.resume()
        thread.finish()
        return stops
    }

    @Test(timeout = 30_000)
    fun justMyCodeStepsPassOverInternalSources() {
        assertEquals(
            listOf("main.js:4", "main.js:5", "main.js:2", "main.js:6"),
            stepStops(21, justMyCode = true, listOf(StepKind.INTO, StepKind.INTO, StepKind.OUT)),
        )
        val libSource = DebugSourceNames.normalize(libName)
        assertEquals(
            listOf("main.js:4", "main.js:5", "$libSource:2", "$libSource:3", "main.js:2"),
            stepStops(22, justMyCode = false, listOf(StepKind.INTO, StepKind.INTO, StepKind.OVER, StepKind.INTO)),
        )
    }

    // A step into a function stops at its first statement, not at the line of its body block; a function on one line stops
    // at that line. zh-CN: 单步进入函数停在第一条语句, 而不是函数体块的行; 写在一行内的函数停在那一行.
    @Test(timeout = 30_000)
    fun aStepIntoStopsAtTheFirstStatement() {
        val main = """
            function two() {
              counts.incrementAndGet(0);
            }
            function one() { counts.incrementAndGet(1); }
            debugger;
            two();
            one();
        """.trimIndent()
        val (target, recorder, session) = attach(24, "first.js")
        val thread = run(target, "first.js" to main)
        val first = recorder.next<DebugEvent.Stopped>()
        val lines = arrayListOf(first.line)
        for (kind in listOf(StepKind.INTO, StepKind.INTO, StepKind.OUT, StepKind.INTO)) {
            session.step(first.threadId, kind)
            val stopped = recorder.next<DebugEvent.Stopped>()
            assertEquals(StopReason.STEP, stopped.reason)
            lines += stopped.line
        }
        session.resume()
        thread.finish()
        assertEquals(listOf(5, 6, 2, 7, 4), lines)
    }

    @Test(timeout = 30_000)
    fun aStopOfAnotherReasonHasNoException() {
        val (target, recorder, session) = attach(23, "dbg.js", ExceptionFilter.ALL)
        val thread = run(target, "dbg.js" to "debugger;\ncounts.incrementAndGet(0);\n")
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertNull(stopped.exception)
        val error = runCatching { session.exceptionInfo(stopped.threadId) }.exceptionOrNull()
        assertEquals(DebugError.NO_EXCEPTION, (error as DebugException).error)
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun justMyCodeStopsAnInternalExceptionAtTheUserCall() {
        val main = """
            try {
              libThrow();
            } catch (e) {
              counts.incrementAndGet(0);
            }
            libThrow();
        """.trimIndent()
        val libSource = DebugSourceNames.normalize(libName)

        val (target, recorder, session) = attach(31, "main.js", ExceptionFilter.ALL)
        val thread = run(target, libName to lib, "main.js" to main)
        val stops = stopsUntilEnd(recorder, session, thread)
        thread.fails()
        assertEquals(listOf("main.js:2", "main.js:6"), stops.map { "${it.sourceName}:${it.line}" })
        assertEquals(listOf(false, true), stops.map { it.exception!!.uncaught })
        assertTrue(stops.all { it.exception!!.stopKind == ExceptionStopKind.USER_FRAME && it.exception!!.message == "lib" })

        val (target2, recorder2, session2) = attach(32, "main.js", ExceptionFilter.UNCAUGHT)
        val thread2 = run(target2, libName to lib, "main.js" to main)
        val stops2 = stopsUntilEnd(recorder2, session2, thread2)
        thread2.fails()
        assertEquals(listOf("main.js:6"), stops2.map { "${it.sourceName}:${it.line}" })

        val (target3, recorder3, session3) = attach(33, "main.js", ExceptionFilter.ALL, justMyCode = false)
        val thread3 = run(target3, libName to lib, "main.js" to main)
        val stops3 = stopsUntilEnd(recorder3, session3, thread3)
        thread3.fails()
        assertEquals(listOf("$libSource:7", "$libSource:7"), stops3.map { "${it.sourceName}:${it.line}" })
        assertTrue(stops3.all { it.exception!!.stopKind == ExceptionStopKind.THROWN })
    }

}
