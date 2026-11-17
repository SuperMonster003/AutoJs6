package org.autojs.autojs.core.debug

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicIntegerArray
import java.util.concurrent.atomic.AtomicReference

/**
 * JVM tests of the data breakpoints of the debug core (3-Probe Debugger ROADMAP P10.2b, T227 / T228): a write stops at the
 * next line of the writing thread (or when its last frame exits) and tells where the write was and the new value; object
 * properties, array elements, register locals, closure variables and globals; conditions with `$newValue` and hit counts that
 * count writes; what cannot be watched and why; the debugger's own writes, writes of other threads, deleted properties and
 * exited frames.
 * zh-CN: 调试核心数据断点的 JVM 测试 (3-Probe Debugger ROADMAP P10.2b, T227 / T228): 写入后在写入线程的下一行 (或其最后一帧退出时) 停下, 并给出写入位置与新值;
 * 对象属性, 数组元素, 寄存器局部变量, 闭包变量与全局变量; 带 `$newValue` 的条件与按写入计数的命中次数; 不能监视的种类及原因; 调试器自己的写入, 其他线程的写入,
 * 被删除的属性与已退出的帧.
 */
class DebugDataBreakpointsTest {

    // Checks the deadline of debugger code like the context factories of the host. zh-CN: 与宿主的 Context 工厂一样检查调试器代码的时限.
    private class GuardedFactory : ContextFactory() {
        override fun observeInstructionCount(cx: Context, instructionCount: Int) = DebugEvalGuard.observe(cx)
        override fun makeContext(): Context = super.makeContext().apply { instructionObserverThreshold = 1000 }
    }

    private val factory = GuardedFactory()
    private val counts = AtomicIntegerArray(4)
    private val holder = AtomicReference<Any?>()
    private val latch = CountDownLatch(1)
    private val started = ArrayList<Thread>()

    private class Recorder : DebugFrontend {
        override val label = "recorder"
        val events = LinkedBlockingQueue<DebugEvent>()
        val history: MutableList<DebugEvent> = java.util.Collections.synchronizedList(ArrayList())

        override fun onEvent(event: DebugEvent) {
            history += event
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

        inline fun <reified T : DebugEvent> all(): List<T> = synchronized(history) { history.filterIsInstance<T>() }
    }

    // Runs a script on a new thread with `counts`, `holder` and `latch` in scope. zh-CN: 在新线程上运行脚本, 作用域中有 `counts`, `holder` 与 `latch`.
    private inner class ScriptThread(val target: DebugTarget, private val name: String, private val source: String) : Thread("script-data-bp") {

        @Volatile
        var error: Throwable? = null

        override fun run() {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                target.install(cx)
                val scope = cx.initStandardObjects()
                ScriptableObject.putProperty(scope, "counts", Context.javaToJS(counts, scope))
                ScriptableObject.putProperty(scope, "holder", Context.javaToJS(holder, scope))
                ScriptableObject.putProperty(scope, "latch", Context.javaToJS(latch, scope))
                cx.evaluateString(scope, source, name, 1, null)
            } catch (e: Throwable) {
                error = e
            } finally {
                target.threadLeft(this)
                Context.exit()
            }
        }
    }

    private fun run(target: DebugTarget, name: String, source: String) = ScriptThread(target, name, source).also {
        started += it
        it.start()
    }

    private fun ScriptThread.finish() {
        join(10_000)
        assertFalse("the script does not end", isAlive)
        error?.let { throw AssertionError("script failed", it) }
    }

    @After
    fun tearDown() {
        latch.countDown()
        started.forEach { it.join(10_000) }
    }

    private fun DebugSession.scopeOf(threadId: Int, kind: DebugScopeKind): Int {
        val frame = stackFrames(threadId).frames.first().id
        return scopes(frame).single { it.kind == kind }.variablesReference
    }

    private fun DebugSession.childOf(reference: Int, name: String): Int = variables(reference).single { it.name == name }.variablesReference

    private fun DebugSession.watch(reference: Int, name: String, condition: String? = null, hitCondition: String? = null): DataBreakpointInfo {
        val target = dataBreakpointInfo(reference, name)
        assertNull(target.problem)
        val info = setDataBreakpoints(listOf(DataBreakpointRequest(target.dataId!!, DataAccessType.WRITE, condition, hitCondition))).single()
        assertTrue(info.toString(), info.verified)
        return info
    }

    @Test
    fun hitConditionsMatchARangeOfWrites() {
        fun any(text: String, from: Int, to: Int) = HitCondition.parse(text).matchesAny(from, to)
        assertTrue(any("== 3", 2, 4))
        assertFalse(any("== 3", 4, 6))
        assertTrue(any("% 4", 3, 5))
        assertFalse(any("% 4", 5, 7))
        assertTrue(any(">= 5", 3, 5))
        assertFalse(any(">= 5", 3, 4))
        assertTrue(any("< 3", 2, 9))
        assertFalse(any("< 3", 3, 9))
        assertTrue(any("<= 3", 3, 9))
        assertTrue(any("> 3", 1, 4))
        for (n in 1..12) assertEquals(HitCondition.parse("% 3").matches(n), HitCondition.parse("% 3").matchesAny(n, n))
    }

    @Test(timeout = 30_000)
    fun aPropertyWriteStopsAtTheNextLine() {
        val target = DebugTarget(null, 41, "prop.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "prop.js",
            "var o = {x: 0, y: 0};\n" +
                    "debugger;\n" +
                    "o.x = 1;\n" +
                    "counts.incrementAndGet(0);\n" +
                    "o.y = 2;\n" +
                    "o.x = 2; o.x = 3;\n" +
                    "counts.incrementAndGet(1);\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.DEBUGGER_STATEMENT, first.reason)
        assertNull(first.dataBreakpoint)
        val o = session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o")
        val info = session.dataBreakpointInfo(o, "x")
        assertNotNull(info.dataId)
        assertEquals("o.x", info.description)
        assertEquals(listOf(DataAccessType.WRITE), info.accessTypes)
        assertFalse(info.canPersist)
        assertEquals(info.dataId, session.dataBreakpointInfo(o, "x").dataId)
        val set = session.setDataBreakpoints(listOf(DataBreakpointRequest(info.dataId!!))).single()
        assertEquals(DataBreakpointInfo(set.id, info.dataId!!, "o.x", verified = true), set)

        session.resume()
        val hit = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.BREAKPOINT, hit.reason)
        assertEquals(4, hit.line)
        assertEquals(listOf(set.id), hit.hitBreakpointIds)
        assertEquals(DataBreakpointHit(listOf(set.id), "o.x", "1", "prop.js", 3, 1), hit.dataBreakpoint)
        assertEquals(0, counts[0])

        // Two writes on one line count both; the other property does not stop. zh-CN: 同一行的两次写入都计入; 另一个属性不会停下.
        session.resume()
        val second = recorder.next<DebugEvent.Stopped>()
        assertEquals(7, second.line)
        assertEquals(DataBreakpointHit(listOf(set.id), "o.x", "3", "prop.js", 6, 2), second.dataBreakpoint)
        assertEquals(0, counts[1])
        // Asked for again unchanged, it keeps its id. zh-CN: 原样再次请求时保留其 id.
        assertEquals(listOf(set), session.setDataBreakpoints(listOf(DataBreakpointRequest(info.dataId!!))))
        session.resume()
        thread.finish()
        assertEquals(1, counts[1])
    }

    @Test(timeout = 30_000)
    fun aRegisterLocalEndsWithItsFrame() {
        val target = DebugTarget(null, 42, "local.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "local.js",
            "function work(n) {\n" +
                    "  var local = 0;\n" +
                    "  debugger;\n" +
                    "  local = n * 2;\n" +
                    "  counts.incrementAndGet(0);\n" +
                    "  return local;\n" +
                    "}\n" +
                    "work(5);\n" +
                    "counts.incrementAndGet(1);\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val info = session.watch(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "local")
        session.resume()
        val hit = recorder.next<DebugEvent.Stopped>()
        assertEquals(5, hit.line)
        assertEquals(DataBreakpointHit(listOf(info.id), "local", "10", "local.js", 4, 1), hit.dataBreakpoint)
        session.resume()
        val gone = recorder.next<DebugEvent.DataBreakpointChanged>().breakpoint
        assertEquals(info.copy(verified = false, problem = DataBreakpointProblem.GONE), gone)
        thread.finish()
        assertEquals(1, counts[1])
        assertTrue(recorder.all<DebugEvent.Stopped>().size == 2)
    }

    @Test(timeout = 30_000)
    fun closureVariablesAndGlobalsStayWatched() {
        val target = DebugTarget(null, 43, "closure.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "closure.js",
            "var g = 0;\n" +
                    "function counter() {\n" +
                    "  var c = 0;\n" +
                    "  return function () {\n" +
                    "    debugger;\n" +
                    "    c++;\n" +
                    "    g = c * 10;\n" +
                    "    return c;\n" +
                    "  };\n" +
                    "}\n" +
                    "var inc = counter();\n" +
                    "inc();\n" +
                    "inc();\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val c = session.dataBreakpointInfo(session.scopeOf(first.threadId, DebugScopeKind.CLOSURE), "c")
        val g = session.dataBreakpointInfo(session.scopeOf(first.threadId, DebugScopeKind.GLOBAL), "g")
        assertEquals("c", c.description)
        assertEquals("g", g.description)
        val set = session.setDataBreakpoints(listOf(DataBreakpointRequest(c.dataId!!), DataBreakpointRequest(g.dataId!!)))
        assertTrue(set.all { it.verified })
        for (round in 1..2) {
            if (round == 2) assertEquals(StopReason.DEBUGGER_STATEMENT, recorder.next<DebugEvent.Stopped>().reason)
            session.resume()
            val cHit = recorder.next<DebugEvent.Stopped>()
            assertEquals(7, cHit.line)
            assertEquals(DataBreakpointHit(listOf(set[0].id), "c", "$round", "closure.js", 6, 1), cHit.dataBreakpoint)
            session.resume()
            val gHit = recorder.next<DebugEvent.Stopped>()
            assertEquals(8, gHit.line)
            assertEquals(DataBreakpointHit(listOf(set[1].id), "g", "${round * 10}", "closure.js", 7, 1), gHit.dataBreakpoint)
            session.resume()
        }
        thread.finish()
        assertTrue(recorder.all<DebugEvent.DataBreakpointChanged>().isEmpty())
    }

    @Test(timeout = 30_000)
    fun anArrayElementWithACondition() {
        val target = DebugTarget(null, 44, "array.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "array.js",
            "var a = [0, 0, 0];\n" +
                    "debugger;\n" +
                    "for (var i = 0; i < 5; i++) {\n" +
                    "  a[1] = i;\n" +
                    "}\n" +
                    "counts.set(0, a.join('') === '040' ? 1 : 2);\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val a = session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "a")
        val target1 = session.dataBreakpointInfo(a, "1")
        assertEquals("a[1]", target1.description)
        val info = session.watch(a, "1", condition = "\$newValue > 2")
        val values = ArrayList<String>()
        session.resume()
        repeat(2) {
            val hit = recorder.next<DebugEvent.Stopped>()
            assertEquals(4, hit.dataBreakpoint!!.line)
            assertEquals(listOf(info.id), hit.hitBreakpointIds)
            values += hit.dataBreakpoint!!.value
            session.resume()
        }
        thread.finish()
        assertEquals(listOf("3", "4"), values)
        assertEquals(1, counts[0])
    }

    @Test(timeout = 30_000)
    fun hitCountsCountWrites() {
        val target = DebugTarget(null, 45, "hits.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "hits.js",
            "var o = {n: 0};\n" +
                    "debugger;\n" +
                    "for (var i = 1; i <= 5; i++) {\n" +
                    "  o.n = i;\n" +
                    "}\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val o = session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o")
        session.watch(o, "n", hitCondition = "% 2")
        val values = ArrayList<String>()
        session.resume()
        repeat(2) {
            values += recorder.next<DebugEvent.Stopped>().dataBreakpoint!!.value
            session.resume()
        }
        thread.finish()
        assertEquals(listOf("2", "4"), values)
    }

    @Test(timeout = 30_000)
    fun whatCannotBeWatched() {
        val target = DebugTarget(null, 46, "kinds.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "kinds.js",
            "const k = 1;\n" +
                    "var arr = [1, 2];\n" +
                    "var o = {get acc() { return 1; }, v: 1};\n" +
                    "var jl = new java.util.ArrayList();\n" +
                    "jl.add(1);\n" +
                    "debugger;\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val locals = session.scopeOf(first.threadId, DebugScopeKind.LOCALS)
        fun problem(reference: Int, name: String) = session.dataBreakpointInfo(reference, name).also {
            assertNull(it.dataId)
            assertTrue(it.accessTypes.isEmpty())
        }.problem
        assertEquals(DataBreakpointProblem.READ_ONLY, problem(locals, "k"))
        assertEquals(DataBreakpointProblem.READ_ONLY, problem(locals, "this"))
        assertEquals(DataBreakpointProblem.NOT_FOUND, problem(locals, "missing"))
        val arr = session.childOf(locals, "arr")
        assertEquals(DataBreakpointProblem.BUILT_IN, problem(arr, "length"))
        assertEquals(DataBreakpointProblem.NOT_FOUND, problem(arr, "7"))
        val o = session.childOf(locals, "o")
        assertEquals(DataBreakpointProblem.ACCESSOR, problem(o, "acc"))
        assertEquals(DataBreakpointProblem.NOT_FOUND, problem(o, "nope"))
        assertEquals(DataBreakpointProblem.NOT_SUPPORTED, problem(o, DebugInspector.PROTOTYPE))
        assertEquals(DataBreakpointProblem.NOT_SUPPORTED, problem(session.childOf(locals, "jl"), "0"))

        val v = session.dataBreakpointInfo(o, "v").dataId!!
        val states = session.setDataBreakpoints(
            listOf(
                DataBreakpointRequest("data-999"),
                DataBreakpointRequest(v, DataAccessType.READ),
                DataBreakpointRequest(v, condition = "a +"),
                DataBreakpointRequest(v, hitCondition = "abc"),
            ),
        )
        assertEquals(
            listOf(
                DataBreakpointProblem.UNKNOWN_DATA_ID,
                DataBreakpointProblem.UNSUPPORTED_ACCESS_TYPE,
                DataBreakpointProblem.INVALID_CONDITION,
                DataBreakpointProblem.INVALID_HIT_CONDITION,
            ),
            states.map { it.problem },
        )
        assertTrue(states.none { it.verified })
        assertNotNull(states[2].detail)
        // At most 32 per session. zh-CN: 每个会话至多 32 个.
        val many = session.setDataBreakpoints(List(DebugDataBreakpoints.MAX_DATA_BREAKPOINTS + 1) { DataBreakpointRequest(v, condition = "true || $it") })
        assertTrue(many.take(DebugDataBreakpoints.MAX_DATA_BREAKPOINTS).all { it.verified })
        assertEquals(DataBreakpointProblem.LIMIT, many.last().problem)
        assertTrue(session.setDataBreakpoints(emptyList()).isEmpty())
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun theDebuggersOwnWritesDoNotStop() {
        val target = DebugTarget(null, 47, "own.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "own.js",
            "var o = {x: 0};\n" +
                    "debugger;\n" +
                    "counts.incrementAndGet(0);\n" +
                    "o.x = 9;\n" +
                    "counts.incrementAndGet(1);\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val o = session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o")
        val info = session.watch(o, "x")
        assertEquals("5", session.setVariable(o, "x", "5").value)
        val frame = session.stackFrames(first.threadId).frames.first().id
        assertEquals("6", session.evaluate("o.x = 6", frame).result)
        session.resume()
        val hit = recorder.next<DebugEvent.Stopped>()
        assertEquals(DataBreakpointHit(listOf(info.id), "o.x", "9", "own.js", 4, 1), hit.dataBreakpoint)
        assertEquals(1, counts[0])
        session.resume()
        thread.finish()
        assertEquals(2, recorder.all<DebugEvent.Stopped>().size)
    }

    @Test(timeout = 30_000)
    fun aDeletedPropertyIsToldBeforeTheNextStop() {
        val target = DebugTarget(null, 48, "delete.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(target, "delete.js", "var o = {x: 0};\ndebugger;\ndelete o.x;\ndebugger;\n")
        val first = recorder.next<DebugEvent.Stopped>()
        val info = session.watch(session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o"), "x")
        session.resume()
        val gone = recorder.next<DebugEvent.DataBreakpointChanged>().breakpoint
        assertEquals(DataBreakpointProblem.GONE, gone.problem)
        assertEquals(info.id, gone.id)
        val second = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.DEBUGGER_STATEMENT, second.reason)
        assertEquals(4, second.line)
        assertFalse(session.setDataBreakpoints(listOf(DataBreakpointRequest(info.dataId))).single().verified)
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun aWriteOfAnotherThreadOnlySendsANote() {
        val target = DebugTarget(null, 49, "other.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(
            target, "other.js",
            "var o = {x: 0};\n" +
                    "holder.set(o);\n" +
                    "debugger;\n" +
                    "latch.await();\n" +
                    "counts.incrementAndGet(0);\n",
        )
        val first = recorder.next<DebugEvent.Stopped>()
        val info = session.watch(session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o"), "x")
        session.resume()
        // This thread has no Context. zh-CN: 本线程没有 Context.
        ScriptableObject.putProperty(holder.get() as Scriptable, "x", 7)
        val note = recorder.next<DebugEvent.Output> { it.text.startsWith("Data breakpoint ${info.id} (o.x)") }
        assertEquals(OutputCategory.CONSOLE, note.category)
        latch.countDown()
        thread.finish()
        assertEquals(1, counts[0])
        assertEquals(1, recorder.all<DebugEvent.Stopped>().size)
    }

    @Test(timeout = 30_000)
    fun aWriteOnTheLastLineStopsBeforeTheScriptEnds() {
        val target = DebugTarget(null, 50, "last.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(target, "last.js", "var o = {x: 0};\ndebugger;\no.x = 1;\n")
        val first = recorder.next<DebugEvent.Stopped>()
        val info = session.watch(session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o"), "x")
        session.resume()
        val hit = recorder.next<DebugEvent.Stopped>()
        assertEquals(3, hit.line)
        assertEquals(DataBreakpointHit(listOf(info.id), "o.x", "1", "last.js", 3, 1), hit.dataBreakpoint)
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun detachingEndsTheWatches() {
        val target = DebugTarget(null, 51, "detach.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val thread = run(target, "detach.js", "var o = {x: 0};\ndebugger;\nlatch.await();\no.x = 1;\ncounts.incrementAndGet(0);\n")
        val first = recorder.next<DebugEvent.Stopped>()
        session.watch(session.childOf(session.scopeOf(first.threadId, DebugScopeKind.LOCALS), "o"), "x")
        session.detach()
        latch.countDown()
        thread.finish()
        assertEquals(1, counts[0])
        assertEquals(1, recorder.all<DebugEvent.Stopped>().size)
    }

}
