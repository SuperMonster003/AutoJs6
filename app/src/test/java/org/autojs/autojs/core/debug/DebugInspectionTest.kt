package org.autojs.autojs.core.debug

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ScriptableObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicIntegerArray

/**
 * JVM tests of frames, scopes, variables, evaluation and completions of the debug core (3-Probe Debugger ROADMAP P1.5): ids
 * that end when the thread continues, pages of frames and of large arrays, Java values, changing variables, the contexts of
 * an evaluation and its time limit.
 * zh-CN: 调试核心帧, 作用域, 变量, 求值与补全的 JVM 测试 (3-Probe Debugger ROADMAP P1.5): 线程继续后作废的 id, 帧与大数组的分页, Java 值, 修改变量,
 * 求值的各种上下文及其时限.
 */
class DebugInspectionTest {

    // Checks the deadline of debugger code like the context factories of the host. zh-CN: 与宿主的 Context 工厂一样检查调试器代码的时限.
    private class GuardedFactory : ContextFactory() {
        override fun observeInstructionCount(cx: Context, instructionCount: Int) = DebugEvalGuard.observe(cx)
        override fun makeContext(): Context = super.makeContext().apply { instructionObserverThreshold = 1000 }
    }

    /** A Java object with a public field, a read-only property and a property with a setter. zh-CN: 带公开字段, 只读属性与可写属性的 Java 对象. */
    class Bean {
        @JvmField
        var count = 1
        var label = "first"
        val fixed = 3
    }

    private val factory = GuardedFactory()
    private val counts = AtomicIntegerArray(4)
    private val started = ArrayList<Thread>()

    private open class Recorder : DebugFrontend {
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
    }

    // Runs the scripts one after another on a new thread with `counts` and [globals] in scope.
    // zh-CN: 在新线程上依次运行脚本, 作用域中有 `counts` 与 [globals].
    private inner class ScriptThread(
        val target: DebugTarget,
        private val scripts: List<Pair<String, String>>,
        private val globals: Map<String, Any>,
    ) : Thread("script-inspect") {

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
                for ((name, value) in globals) ScriptableObject.putProperty(scope, name, Context.javaToJS(value, scope))
                for ((name, source) in scripts) cx.evaluateString(scope, source, name, 1, null)
            } catch (e: Throwable) {
                error = e
            } finally {
                target.threadLeft(this)
                Context.exit()
            }
        }
    }

    private fun run(target: DebugTarget, scripts: List<Pair<String, String>>, globals: Map<String, Any> = emptyMap()) =
        ScriptThread(target, scripts, globals).also {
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
        started.forEach { it.join(10_000) }
    }

    private fun errorOf(block: () -> Unit): DebugError = assertThrows(DebugException::class.java) { block() }.error

    private fun DebugSession.scope(frameId: Int, kind: DebugScopeKind) = scopes(frameId).first { it.kind == kind }.variablesReference

    private fun DebugSession.named(reference: Int): Map<String, DebugVariable> =
        variables(reference, VariablesFilter.NAMED).associateBy { it.name }

    // Every named child, page by page. zh-CN: 逐页取出全部具名子项.
    private fun DebugSession.allNamed(reference: Int): Map<String, DebugVariable> {
        val out = LinkedHashMap<String, DebugVariable>()
        var start = 0
        while (true) {
            val page = variables(reference, VariablesFilter.NAMED, start, 100)
            page.forEach { out[it.name] = it }
            if (page.size < 100) return out
            start += page.size
        }
    }

    private fun DebugSession.topFrame(threadId: Int) = stackFrames(threadId).frames.first().id

    private fun quoted(text: String) = DebugValueFormatter.quoted(text)

    @Test(timeout = 30_000)
    fun framesAndHandlesEndWhenTheThreadContinues() {
        val target = DebugTarget(null, 101, "frames.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        assertEquals(DebugError.NOT_STOPPED, errorOf { session.evaluate("1") })
        assertTrue(session.completions("a", 2).isEmpty())
        val source = """
            function inner(a) {
              var b = a + 1;
              counts.incrementAndGet(0);
              return b;
            }
            function outer() {
              return inner(5);
            }
            outer();
            counts.incrementAndGet(1);
        """.trimIndent()
        session.setBreakpoints("frames.js", listOf(BreakpointRequest(3), BreakpointRequest(10)))
        val thread = run(target, listOf("frames.js" to source))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(3, stopped.line)
        val page = session.stackFrames(stopped.threadId)
        assertEquals(3, page.totalFrames)
        assertEquals(listOf("inner" to 3, "outer" to 7, "<anonymous>" to 9), page.frames.map { it.functionName to it.line })
        val ids = page.frames.map { it.id }
        assertEquals(3, ids.toSet().size)
        // Frame ids stay the same during a stop. zh-CN: 一次停下期间帧 id 不变.
        assertEquals(ids, session.stackTrace(stopped.threadId).map { it.id })
        assertEquals(listOf(ids[1]), session.stackFrames(stopped.threadId, 1, 1).frames.map { it.id })
        assertEquals(ids.drop(1), session.stackFrames(stopped.threadId, 1).frames.map { it.id })
        assertTrue(session.stackFrames(stopped.threadId, 5).frames.isEmpty())
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.stackFrames(stopped.threadId, -1) })
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.variables(1, start = -1) })
        // A frame id is not a variables reference. zh-CN: 帧 id 不是变量引用.
        assertEquals(DebugError.NO_SUCH_REFERENCE, errorOf { session.variables(ids[0]) })
        val local = session.scope(ids[0], DebugScopeKind.LOCALS)
        assertEquals(DebugError.NO_SUCH_FRAME, errorOf { session.scopes(local) })
        val vars = session.named(local)
        assertEquals(listOf("this", "a", "b"), vars.keys.toList())
        assertEquals("5", vars.getValue("a").value)
        assertEquals("6", vars.getValue("b").value)
        assertEquals("number", vars.getValue("a").type)
        assertEquals("b", vars.getValue("b").evaluateName)
        assertEquals(listOf("this"), session.named(session.scope(ids[1], DebugScopeKind.LOCALS)).keys.toList())
        session.resume()
        val second = recorder.next<DebugEvent.Stopped>()
        assertEquals(10, second.line)
        // The ids of the first stop ended. zh-CN: 第一次停下的 id 已作废.
        assertEquals(DebugError.NO_SUCH_FRAME, errorOf { session.scopes(ids[0]) })
        assertEquals(DebugError.NO_SUCH_REFERENCE, errorOf { session.variables(local) })
        assertEquals(DebugError.NO_SUCH_FRAME, errorOf { session.evaluate("1", ids[0]) })
        val now = session.stackFrames(second.threadId).frames
        assertEquals(1, now.size)
        assertTrue(now[0].id !in ids && now[0].id != local)
        val nowLocal = session.scope(now[0].id, DebugScopeKind.LOCALS)
        session.step(second.threadId, StepKind.OVER)
        thread.finish()
        assertEquals(DebugError.NO_SUCH_REFERENCE, errorOf { session.variables(nowLocal) })
        assertEquals(2, counts[0] + counts[1])
    }

    @Test(timeout = 30_000)
    fun scopesOfFunctionsClosuresBlocksAndScripts() {
        val target = DebugTarget(null, 102, "scopes.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val source = """
            var v = 1;
            let t = 2;
            const c = 3;
            function make(k) {
              var captured = k * 10;
              return function inner(p) {
                var own = p + captured;
                for (let blk = 0; blk < 1; blk++) {
                  counts.incrementAndGet(0);
                }
                return own;
              };
            }
            make(4)(5);
            for (let s = 7; s < 8; s++) {
              counts.incrementAndGet(1);
            }
        """.trimIndent()
        session.setBreakpoints("scopes.js", listOf(BreakpointRequest(9), BreakpointRequest(16)))
        val thread = run(target, listOf("scopes.js" to source))
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(9, stopped.line)
        val top = session.topFrame(stopped.threadId)
        val scopes = session.scopes(top)
        assertEquals(listOf(DebugScopeKind.LOCALS, DebugScopeKind.CLOSURE, DebugScopeKind.GLOBAL), scopes.map { it.kind })
        assertTrue(scopes[2].expensive)
        assertEquals(null, scopes[2].namedVariables)
        val locals = session.named(scopes[0].variablesReference)
        assertEquals(scopes[0].namedVariables, locals.size)
        assertEquals("this", locals.keys.first())
        assertEquals("0", locals.getValue("blk").value)
        assertEquals("5", locals.getValue("p").value)
        assertEquals("45", locals.getValue("own").value)
        assertFalse("captured" in locals)
        val closure = session.named(scopes[1].variablesReference)
        assertEquals("40", closure.getValue("captured").value)
        assertEquals("4", closure.getValue("k").value)
        val global = session.allNamed(scopes[2].variablesReference)
        assertEquals("1", global.getValue("v").value)
        assertEquals("2", global.getValue("t").value)
        assertTrue(global.getValue("c").readOnly)
        assertFalse(global.getValue("t").readOnly)
        assertTrue("make" in global && "Object" in global)
        session.resume()
        val second = recorder.next<DebugEvent.Stopped>()
        assertEquals(16, second.line)
        val scriptScopes = session.scopes(session.topFrame(second.threadId))
        assertEquals(listOf(DebugScopeKind.LOCALS, DebugScopeKind.GLOBAL), scriptScopes.map { it.kind })
        val script = session.named(scriptScopes[0].variablesReference)
        assertFalse("this" in script)
        assertEquals("7", script.getValue("s").value)
        assertEquals("2", script.getValue("t").value)
        assertEquals("1", script.getValue("v").value)
        assertTrue(script.getValue("c").readOnly)
        assertTrue("make" in script)
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun pagesOfLargeArraysAndJavaValues() {
        val target = DebugTarget(null, 103, "values.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val bean = Bean()
        val globals = mapOf(
            "list" to java.util.ArrayList<Any>(listOf("x", "y")),
            "map" to java.util.LinkedHashMap<String, Any>(mapOf("k" to 1)),
            "ints" to intArrayOf(7, 8, 9),
            "bean" to bean,
        )
        val source = """
            var big = [];
            for (var i = 0; i < 10000; i++) big.push(i * 2);
            var obj = {a: 1, 'b c': 2, nested: {d: 4}};
            counts.incrementAndGet(0);
        """.trimIndent()
        session.setBreakpoints("values.js", listOf(BreakpointRequest(4)))
        val thread = run(target, listOf("values.js" to source), globals)
        val stopped = recorder.next<DebugEvent.Stopped>()
        val top = session.topFrame(stopped.threadId)
        val locals = session.named(session.scope(top, DebugScopeKind.LOCALS))

        // Page 3 of a 10 000-item array. zh-CN: 一万项数组的第 3 页.
        val big = locals.getValue("big")
        assertEquals(10_000, big.indexedVariables)
        assertTrue(big.variablesReference > 0)
        val page3 = session.variables(big.variablesReference, VariablesFilter.INDEXED, 200, 100)
        assertEquals((200 until 300).map { it.toString() }, page3.map { it.name })
        assertEquals((200 until 300).map { (it * 2).toString() }, page3.map { it.value })
        assertEquals("big[200]", page3.first().evaluateName)
        assertEquals(100, session.variables(big.variablesReference, VariablesFilter.INDEXED, 0, 500).size)
        assertEquals(listOf("9999"), session.variables(big.variablesReference, VariablesFilter.INDEXED, 9999, 100).map { it.name })
        assertTrue(session.variables(big.variablesReference, VariablesFilter.INDEXED, 10_000, 100).isEmpty())
        assertEquals(listOf("length", DebugInspector.PROTOTYPE), session.variables(big.variablesReference, VariablesFilter.NAMED).map { it.name })
        assertEquals("10000", session.named(big.variablesReference).getValue("length").value)
        // Named children first, then the elements. zh-CN: 先具名子项, 再元素.
        assertEquals(listOf("length", DebugInspector.PROTOTYPE, "0"), session.variables(big.variablesReference, null, 0, 3).map { it.name })
        assertEquals(listOf("1", "2"), session.variables(big.variablesReference, null, 3, 2).map { it.name })

        val obj = session.named(locals.getValue("obj").variablesReference)
        assertEquals(listOf("a", "b c", "nested", DebugInspector.PROTOTYPE), obj.keys.toList())
        assertEquals("obj[" + quoted("b c") + "]", obj.getValue("b c").evaluateName)
        assertTrue(obj.getValue(DebugInspector.PROTOTYPE).readOnly)
        val nested = session.named(obj.getValue("nested").variablesReference)
        assertEquals("4", nested.getValue("d").value)
        assertEquals("obj.nested.d", nested.getValue("d").evaluateName)

        // java.util.ArrayList: its size, then its elements. zh-CN: java.util.ArrayList: 先 size, 再元素.
        val list = session.evaluate("list", top, EvaluateContext.WATCH)
        assertEquals(2, list.indexedVariables)
        assertEquals(1, list.namedVariables)
        val items = session.variables(list.variablesReference)
        assertEquals(listOf("size", "0", "1"), items.map { it.name })
        assertEquals(listOf("2", quoted("x"), quoted("y")), items.map { it.value })
        assertEquals("list.get(0)", items[1].evaluateName)

        val map = session.variables(session.evaluate("map", top, EvaluateContext.WATCH).variablesReference)
        assertEquals(listOf("size", quoted("k")), map.map { it.name })
        assertEquals("1", map[1].value)
        assertEquals("map.get(" + quoted("k") + ")", map[1].evaluateName)

        val ints = session.variables(session.evaluate("ints", top, EvaluateContext.WATCH).variablesReference)
        assertEquals(listOf("length", "0", "1", "2"), ints.map { it.name })
        assertEquals(listOf("3", "7", "8", "9"), ints.map { it.value })
        assertEquals("ints[2]", ints[3].evaluateName)

        // Fields and bean properties of a Java object. zh-CN: Java 对象的字段与 bean 属性.
        val beanRef = session.evaluate("bean", top, EvaluateContext.WATCH).variablesReference
        val members = session.named(beanRef)
        assertEquals(listOf("count", "fixed", "label"), members.keys.toList())
        assertEquals(quoted("first"), members.getValue("label").value)
        assertTrue(members.getValue("fixed").readOnly)
        assertFalse(members.getValue("label").readOnly)
        assertFalse(members.getValue("count").readOnly)
        assertEquals("bean.label", members.getValue("label").evaluateName)
        assertEquals(quoted("second"), session.setVariable(beanRef, "label", "'second'").value)
        assertEquals("5", session.setVariable(beanRef, "count", "2 + 3").value)
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.setVariable(beanRef, "fixed", "1") })
        assertEquals("second", bean.label)
        assertEquals(5, bean.count)

        // Elements of Java arrays and lists can be set. zh-CN: Java 数组与列表的元素可以修改.
        val intsRef = session.evaluate("ints", top, EvaluateContext.WATCH).variablesReference
        assertEquals("70", session.setVariable(intsRef, "0", "70").value)
        val listRef = session.evaluate("list", top, EvaluateContext.WATCH).variablesReference
        assertEquals(quoted("z"), session.setVariable(listRef, "1", "'z'").value)
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.setVariable(listRef, "size", "1") })
        assertEquals(70, (globals.getValue("ints") as IntArray)[0])
        assertEquals("z", (globals.getValue("list") as List<*>)[1])
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun setVariableChangesWhatTheScriptReads() {
        val target = DebugTarget(null, 104, "set.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val source = """
            function f() {
              var x = 1;
              var o = {p: 1};
              counts.incrementAndGet(0);
              counts.addAndGet(1, x);
              counts.addAndGet(2, o.p);
            }
            function g() {
              var y = 1;
              var h = function () { return y; };
              counts.incrementAndGet(0);
              counts.addAndGet(3, h());
            }
            f();
            g();
            const k = 1;
            counts.incrementAndGet(0);
        """.trimIndent()
        session.setBreakpoints("set.js", listOf(BreakpointRequest(4), BreakpointRequest(11), BreakpointRequest(17)))
        val thread = run(target, listOf("set.js" to source))

        // A function with no activation keeps x in a register. zh-CN: 没有 activation 的函数把 x 放在寄存器中.
        val first = recorder.next<DebugEvent.Stopped>()
        assertEquals(4, first.line)
        val local = session.scope(session.topFrame(first.threadId), DebugScopeKind.LOCALS)
        assertEquals("42", session.setVariable(local, "x", "41 + 1").value)
        val o = session.named(local).getValue("o")
        assertEquals("84", session.setVariable(o.variablesReference, "p", "x * 2").value)
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.setVariable(local, "this", "1") })
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.setVariable(local, "nope", "1") })
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.setVariable(o.variablesReference, DebugInspector.PROTOTYPE, "null") })
        session.resume()

        // A function with a closure keeps y in its activation. zh-CN: 有闭包的函数把 y 放在 activation 中.
        val second = recorder.next<DebugEvent.Stopped>()
        assertEquals(11, second.line)
        val gLocal = session.scope(session.topFrame(second.threadId), DebugScopeKind.LOCALS)
        assertEquals("7", session.setVariable(gLocal, "y", "7").value)
        session.resume()

        val third = recorder.next<DebugEvent.Stopped>()
        assertEquals(17, third.line)
        assertEquals(42, counts[1])
        assertEquals(84, counts[2])
        assertEquals(7, counts[3])
        val scriptLocal = session.scope(session.topFrame(third.threadId), DebugScopeKind.LOCALS)
        assertTrue(session.named(scriptLocal).getValue("k").readOnly)
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.setVariable(scriptLocal, "k", "2") })
        session.resume()
        thread.finish()
    }

    @Test(timeout = 60_000)
    fun evaluationContextsAndTheTimeLimit() {
        val target = DebugTarget(null, 105, "eval.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val source = """
            var data = {n: 5, get g() { counts.incrementAndGet(2); return 1; }};
            function f(a) {
              var arr = [1, 2, 3];
              counts.incrementAndGet(0);
            }
            f(3);
        """.trimIndent()
        session.setBreakpoints("eval.js", listOf(BreakpointRequest(4)))
        val thread = run(target, listOf("eval.js" to source))
        val stopped = recorder.next<DebugEvent.Stopped>()
        val top = session.topFrame(stopped.threadId)

        val sum = session.evaluate("a * 2", top, EvaluateContext.WATCH)
        assertEquals("6", sum.result)
        assertEquals(0, sum.variablesReference)
        val arr = session.evaluate("arr", top, EvaluateContext.WATCH)
        assertEquals(3, arr.indexedVariables)
        assertEquals("arr[0]", session.variables(arr.variablesReference, VariablesFilter.INDEXED).first().evaluateName)
        val concat = session.evaluate("arr.concat([4])", top, EvaluateContext.WATCH)
        assertEquals("(arr.concat([4]))[3]", session.variables(concat.variablesReference, VariablesFilter.INDEXED)[3].evaluateName)

        // The console runs statements; a watch takes expressions only. zh-CN: 控制台可执行语句; 监视只接受表达式.
        assertEquals("4", session.evaluate("var z = 1; z + a", top, EvaluateContext.REPL).result)
        assertEquals(DebugError.EVALUATION_FAILED, errorOf { session.evaluate("var w = 1; w", top, EvaluateContext.WATCH) })

        // A hover reads, but never calls script code. zh-CN: 悬停只读取, 从不调用脚本代码.
        assertEquals("5", session.evaluate("data.n", top, EvaluateContext.HOVER).result)
        assertEquals("2", session.evaluate("arr[1]", top, EvaluateContext.HOVER).result)
        assertEquals("3", session.evaluate("arr.length", top, EvaluateContext.HOVER).result)
        assertEquals("-1", session.evaluate("(-1)", top, EvaluateContext.HOVER).result)
        for (expression in listOf("data.g", "f(1)", "a = 2", "a++", "data['g']")) {
            assertEquals(expression, DebugError.EVALUATION_SIDE_EFFECT, errorOf { session.evaluate(expression, top, EvaluateContext.HOVER) })
        }
        assertEquals(DebugError.EVALUATION_FAILED, errorOf { session.evaluate("nope", top, EvaluateContext.HOVER) })
        assertEquals(0, counts[2])

        // Listing does not call the getter either (Q56); a watch does. zh-CN: 列出变量同样不调用 getter (Q56); 监视会调用.
        val data = session.named(session.evaluate("data", top, EvaluateContext.WATCH).variablesReference)
        assertEquals("[Getter]", data.getValue("g").value)
        assertTrue(data.getValue("g").readOnly)
        assertEquals(0, counts[2])
        assertEquals("1", session.evaluate("data.g", top, EvaluateContext.WATCH).result)
        assertEquals(1, counts[2])

        // Code that runs too long ends, and the thread still answers. zh-CN: 运行过久的代码被结束, 线程仍可继续应答.
        val begin = System.nanoTime()
        assertEquals(
            DebugError.EVALUATION_TIMEOUT,
            errorOf { session.evaluate("(function () { while (true) {} })()", top, EvaluateContext.REPL, timeoutMs = 300) },
        )
        assertTrue(System.nanoTime() - begin < TimeUnit.SECONDS.toNanos(5))
        assertEquals("3", session.evaluate("a", top).result)
        assertEquals(DebugError.INVALID_ARGUMENTS, errorOf { session.evaluate("a", top, timeoutMs = 0) })

        // The clipboard gets the whole text, unquoted. zh-CN: 剪贴板得到不加引号的完整文本.
        val long = session.evaluate("'x'.repeat(5000)", top, EvaluateContext.CLIPBOARD)
        assertEquals(5000, long.result.length)
        assertFalse(long.valueTruncated)
        val cut = session.evaluate("'x'.repeat(5000)", top, EvaluateContext.REPL)
        assertTrue(cut.valueTruncated)
        assertTrue(cut.result.toByteArray(Charsets.UTF_8).size <= DebugValueFormatter.MAX_TEXT)

        // With no frame: the top level of the stopped thread. zh-CN: 没有帧时: 已停下线程的顶层.
        assertEquals("5", session.evaluate("data.n").result)
        assertEquals(DebugError.EVALUATION_FAILED, errorOf { session.evaluate("a") })
        session.resume()
        thread.finish()
        assertEquals(1, counts[0])
    }

    @Test(timeout = 30_000)
    fun completionsComeFromScopesAndProperties() {
        val target = DebugTarget(null, 106, "complete.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val source = """
            var data = {n: 5, get g() { counts.incrementAndGet(2); return 1; }};
            function f(a) {
              var arr = [1, 2, 3];
              counts.incrementAndGet(0);
            }
            f(3);
        """.trimIndent()
        session.setBreakpoints("complete.js", listOf(BreakpointRequest(4)))
        val thread = run(target, listOf("complete.js" to source))
        val stopped = recorder.next<DebugEvent.Stopped>()
        val top = session.topFrame(stopped.threadId)

        val ar = session.completions("ar", 3, frameId = top).first { it.label == "arr" }
        assertEquals("variable", ar.type)
        assertEquals(1, ar.start)
        assertEquals(2, ar.length)
        assertTrue(session.completions("x = ", 5, frameId = top).map { it.label }.containsAll(listOf("a", "arr", "data", "f")))
        val members = session.completions("x = data.", 10, frameId = top)
        assertTrue(members.map { it.label }.containsAll(listOf("n", "g", "toString")))
        assertTrue(members.all { it.start == 10 && it.length == 0 })
        val to = session.completions("data.to", 8, frameId = top)
        assertTrue(to.all { it.label.startsWith("to") })
        assertEquals("function", to.first { it.label == "toString" }.type)
        assertEquals(6, to.first().start)
        assertTrue(session.completions("arr.pu", 7, frameId = top).any { it.label == "push" })
        assertEquals("method", session.completions("counts.incr", 12, frameId = top).first { it.label == "incrementAndGet" }.type)
        assertTrue(session.completions("f(1).", 6, frameId = top).isEmpty())
        val lines = listOf("1;", "ar").joinToString(Char(10).toString())
        assertTrue(session.completions(lines, 3, line = 2, frameId = top).any { it.label == "arr" })
        assertTrue(session.completions("dat", 4).any { it.label == "data" })
        assertEquals(0, counts[2])
        session.resume()
        thread.finish()
    }

    @Test(timeout = 30_000)
    fun pagesOfFramesAndJustMyCode() {
        val target = DebugTarget(null, 107, "main.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val lib = """
            function libCall(fn) {
              return fn();
            }
        """.trimIndent()
        val main = """
            function down(n) {
              if (n > 0) return down(n - 1);
              counts.incrementAndGet(0);
            }
            down(250);
            libCall(function cb() {
              counts.incrementAndGet(1);
            });
        """.trimIndent()
        session.setBreakpoints("main.js", listOf(BreakpointRequest(3), BreakpointRequest(7)))
        val thread = run(target, listOf("file:///android_asset/modules/lib.js" to lib, "main.js" to main))

        val deep = recorder.next<DebugEvent.Stopped>()
        assertEquals(3, deep.line)
        val first = session.stackFrames(deep.threadId)
        assertEquals(252, first.totalFrames)
        assertEquals(DebugInspector.MAX_FRAMES, first.frames.size)
        val rest = session.stackFrames(deep.threadId, DebugInspector.MAX_FRAMES)
        assertEquals(52, rest.frames.size)
        assertEquals(DebugInspector.MAX_FRAMES, session.stackFrames(deep.threadId, 0, 500).frames.size)
        assertEquals(252, (first.frames + rest.frames).map { it.id }.toSet().size)
        session.resume()

        val callback = recorder.next<DebugEvent.Stopped>()
        assertEquals(7, callback.line)
        val mine = session.stackFrames(callback.threadId)
        assertEquals(listOf("cb", "<anonymous>"), mine.frames.map { it.functionName })
        assertEquals(2, mine.totalFrames)
        session.justMyCode = false
        val all = session.stackFrames(callback.threadId)
        assertEquals(listOf("cb", "libCall", "<anonymous>"), all.frames.map { it.functionName })
        assertEquals(listOf(false, true, false), all.frames.map { it.internal })
        assertEquals(mine.frames[0].id, all.frames[0].id)
        session.resume()
        thread.finish()
    }

    // A frontend may evaluate on the stopping thread itself while it handles the stop. zh-CN: 前端可在处理停下事件时直接在停下的线程上求值.
    @Test(timeout = 30_000)
    fun aListenerEvaluatesOnTheStoppedThread() {
        val target = DebugTarget(null, 108, "inline.js")
        val results = LinkedBlockingQueue<String>()
        lateinit var session: DebugSession
        val recorder = object : Recorder() {
            override fun onEvent(event: DebugEvent) {
                if (event is DebugEvent.Stopped) {
                    val top = session.stackFrames(event.threadId).frames.first().id
                    results += session.evaluate("a + 1", top, EvaluateContext.WATCH).result
                }
                super.onEvent(event)
            }
        }
        session = target.attach(recorder)
        val source = """
            function f(a) {
              counts.incrementAndGet(0);
            }
            f(41);
        """.trimIndent()
        session.setBreakpoints("inline.js", listOf(BreakpointRequest(2)))
        val thread = run(target, listOf("inline.js" to source))
        recorder.next<DebugEvent.Stopped>()
        assertEquals("42", results.poll(5, TimeUnit.SECONDS))
        session.resume()
        thread.finish()
    }

    @Test
    fun textsAreCutByUtf8Bytes() {
        val wide = Char(0x4E2D).toString().repeat(2000)
        val text = DebugValueFormatter.text(wide)
        assertTrue(text.truncated)
        assertTrue(text.text.toByteArray(Charsets.UTF_8).size <= DebugValueFormatter.MAX_TEXT)
        val emoji = String(Character.toChars(0x1F600)).repeat(1500)
        val cut = DebugValueFormatter.displayText(emoji, DebugValueFormatter.MAX_TEXT)
        assertTrue(cut.truncated)
        assertTrue(cut.text.toByteArray(Charsets.UTF_8).size <= DebugValueFormatter.MAX_TEXT)
        assertFalse(cut.text.any { it.isSurrogate() && !cut.text.isPairedAt(cut.text.indexOf(it)) })
        val whole = DebugValueFormatter.displayText(emoji, DebugValueFormatter.CLIPBOARD_MAX_BYTES)
        assertFalse(whole.truncated)
        assertEquals(emoji, whole.text)
        assertNotNull(DebugInspector.singleExpression("a.b"))
        assertEquals(null, DebugInspector.singleExpression("a; b"))
    }

    // Whether the surrogate at [index] is part of a pair. zh-CN: [index] 处的代理字符是否成对.
    private fun String.isPairedAt(index: Int): Boolean = when {
        this[index].isHighSurrogate() -> index + 1 < length && this[index + 1].isLowSurrogate()
        else -> index > 0 && this[index - 1].isHighSurrogate()
    }

}
