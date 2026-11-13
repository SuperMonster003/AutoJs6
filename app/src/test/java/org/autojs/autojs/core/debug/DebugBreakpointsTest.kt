package org.autojs.autojs.core.debug

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * JVM tests of the breakpoint table of the debug core (3-Probe Debugger ROADMAP P1.3): hit count conditions, log message
 * templates, normalized source names, pending breakpoints corrected when their source loads, conditions, hit counts, log
 * points, condition errors and the deadline of code that the debugger runs.
 * zh-CN: 调试核心断点表的 JVM 测试 (3-Probe Debugger ROADMAP P1.3): 命中次数条件, 日志消息模板, 规范化源名, 源加载时校正的待定断点, 条件, 命中次数,
 * 日志点, 条件出错以及调试器所运行代码的时限.
 */
class DebugBreakpointsTest {

    // Checks the deadline of debugger code like the context factories of the host. zh-CN: 与宿主的 Context 工厂一样检查调试器代码的时限.
    private class GuardedFactory : ContextFactory() {
        override fun observeInstructionCount(cx: Context, instructionCount: Int) = DebugEvalGuard.observe(cx)
        override fun makeContext(): Context = super.makeContext().apply { instructionObserverThreshold = 1000 }
    }

    private val factory = GuardedFactory()
    private val counts = AtomicIntegerArray(4)
    private val started = ArrayList<Thread>()

    private class Recorder : DebugFrontend {
        override val label = "recorder"
        val events = LinkedBlockingQueue<DebugEvent>()

        // Every event received, also those that [next] passed over. zh-CN: 收到的全部事件, 包括 [next] 跳过的.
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

        inline fun <reified T : DebugEvent> rest(): List<T> = events.toList().filterIsInstance<T>()

        inline fun <reified T : DebugEvent> all(): List<T> = synchronized(history) { history.filterIsInstance<T>() }
    }

    // Runs the scripts one after another on a new thread with `counts` in scope. zh-CN: 在新线程上依次运行脚本, 作用域中有 `counts`.
    private inner class ScriptThread(val target: DebugTarget, private val scripts: List<Pair<String, String>>) : Thread("script-bp") {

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
                for ((name, source) in scripts) cx.evaluateString(scope, source, name, 1, null)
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

    @After
    fun tearDown() {
        started.forEach { it.join(10_000) }
    }

    // Line 2 runs ten times with i = 0..9. zh-CN: 第 2 行运行十次, i = 0..9.
    private val loop = "for (var i = 0; i < 10; i++) {\n  counts.incrementAndGet(0);\n}\n"

    @Test
    fun hitConditionsParse() {
        fun hits(text: String) = (1..10).filter { HitCondition.parse(text).matches(it) }
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10), hits(">= 3"))
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10), hits("3"))
        assertEquals(listOf(8, 9, 10), hits(">=8"))
        assertEquals(listOf(3), hits("== 3"))
        assertEquals(listOf(3), hits("=3"))
        assertEquals(listOf(3), hits(" === 3 "))
        assertEquals(listOf(4, 8), hits("% 4"))
        assertEquals(listOf(9, 10), hits("> 8"))
        assertEquals(listOf(1, 2), hits("< 3"))
        assertEquals(listOf(1, 2, 3), hits("<= 3"))
        for (bad in listOf("", "abc", "% 0", ">= -1", "== 1.5", "3 3", "!= 2")) {
            assertThrows(bad, IllegalArgumentException::class.java) { HitCondition.parse(bad) }
        }
    }

    @Test
    fun logMessagesSplitIntoTextAndExpressions() {
        val template = LogMessageTemplate.parse("i = {i}, sq = {i * i}!")
        assertEquals(
            listOf(
                LogMessageTemplate.Part.Text("i = "),
                LogMessageTemplate.Part.Expression("i"),
                LogMessageTemplate.Part.Text(", sq = "),
                LogMessageTemplate.Part.Expression("i * i"),
                LogMessageTemplate.Part.Text("!"),
            ),
            template.parts,
        )
        // Nested braces, braces in strings and template literals, escapes. zh-CN: 嵌套花括号, 字符串与模板字面量中的花括号, 转义.
        assertEquals(listOf(" {a: 1}.a ", "'}' + \"{\"", "`\${ {b: 2}.b }}`"), LogMessageTemplate.parse("{ {a: 1}.a }{'}' + \"{\"}{`\${ {b: 2}.b }}`}").expressions)
        val escaped = LogMessageTemplate.parse("\\{x\\} \\\\ {y}")
        assertEquals(listOf(LogMessageTemplate.Part.Text("{x} \\ "), LogMessageTemplate.Part.Expression("y")), escaped.parts)
        assertEquals(listOf(LogMessageTemplate.Part.Text("no expressions")), LogMessageTemplate.parse("no expressions").parts)
        for (bad in listOf("{x", "a {}", "{ }", "{'}", "{`\${x`}")) {
            assertThrows(bad, IllegalArgumentException::class.java) { LogMessageTemplate.parse(bad) }
        }
    }

    @Test
    fun sourceNamesAreNormalized() {
        val storage = DebugSourceNames.normalize("/sdcard")
        assertTrue(storage, storage.startsWith("/storage/"))
        assertEquals("$storage/a.js", DebugSourceNames.normalize("/sdcard/a.js"))
        assertEquals("$storage/a.js", DebugSourceNames.normalize("/mnt/sdcard/./x/../a.js"))
        assertEquals("$storage/a.js", DebugSourceNames.normalize("file:/sdcard//a.js"))
        assertEquals("/storage/emulated/0/dir with space/a.js", DebugSourceNames.normalize("file:/storage/emulated/0/dir%20with%20space/a.js"))
        assertEquals("/data/data/x/a.js", DebugSourceNames.normalize("/data/user/0/x/a.js"))
        assertEquals("/data/data/x/a.js", DebugSourceNames.normalize("file:///data/user/0/x/./a.js"))
        assertEquals("/data/user/10/x/a.js", DebugSourceNames.normalize("/data/user/10/x/a.js"))
        assertEquals("/data/user/01/a.js", DebugSourceNames.normalize("/data/user/01/a.js"))
        assertEquals("file:///android_asset/modules/__app__.js", DebugSourceNames.normalize("file:///android_asset/modules/./__app__.js"))
        assertEquals("$storage/a.js#3(eval)", DebugSourceNames.normalize("/sdcard/a.js#3(eval)"))
        assertEquals("$storage/a.js#3(eval)#1(Function)", DebugSourceNames.normalize("file:/sdcard/a.js#3(eval)#1(Function)"))
        assertEquals("\$remote/main.js", DebugSourceNames.normalize("\$remote/main.js"))
        assertEquals("<init>", DebugSourceNames.normalize("<init>"))

        assertEquals(DebugSourceKind.FILE, DebugSourceNames.kindOf("$storage/a.js"))
        assertEquals(DebugSourceKind.ASSET, DebugSourceNames.kindOf("file:///android_asset/modules/__app__.js"))
        assertEquals(DebugSourceKind.PLUGIN, DebugSourceNames.kindOf("file:///android_asset/plugin-modules/org.x/index.js"))
        assertEquals(DebugSourceKind.REMOTE, DebugSourceNames.kindOf("\$remote/main.js"))
        assertEquals(DebugSourceKind.URL, DebugSourceNames.kindOf("https://example.com/m.js"))
        assertEquals(DebugSourceKind.EVAL, DebugSourceNames.kindOf("$storage/a.js#3(eval)"))
        assertEquals(DebugSourceKind.OTHER, DebugSourceNames.kindOf("batch-rename-error.js"))

        // T43: built-in and plugin modules, names that are not paths and code they generate are internal.
        // zh-CN: T43: 内置模块, 插件模块, 不是路径的名称以及它们生成的代码都是内部源.
        assertFalse(DebugSourceNames.isInternal("$storage/a.js", "$storage/a.js"))
        assertFalse(DebugSourceNames.isInternal("$storage/b.js#2(eval)", "$storage/a.js"))
        assertFalse(DebugSourceNames.isInternal("\$remote/main.js", "\$remote/main.js"))
        assertFalse(DebugSourceNames.isInternal("p13-name", "p13-name"))
        assertTrue(DebugSourceNames.isInternal("file:///android_asset/modules/__app__.js", "$storage/a.js"))
        assertTrue(DebugSourceNames.isInternal("file:///android_asset/plugin-modules/org.x/index.js", "$storage/a.js"))
        assertTrue(DebugSourceNames.isInternal("<init>", "$storage/a.js"))
        assertTrue(DebugSourceNames.isInternal("batch-rename-error.js", "$storage/a.js"))
        assertTrue(DebugSourceNames.isInternal("file:///android_asset/modules/x.js#5(eval)", "$storage/a.js"))
    }

    @Test(timeout = 30_000)
    fun aPendingBreakpointMovesToCodeWhenItsSourceLoads() {
        val target = DebugTarget(null, 21, "/sdcard/main.js")
        val storage = DebugSourceNames.normalize("/sdcard")
        assertEquals("$storage/main.js", target.sourceName)
        val recorder = Recorder()
        val session = target.attach(recorder)
        // Line 2 of the module is blank; the module is named by a `file:` URI like a required module.
        // zh-CN: 模块第 2 行为空行; 模块像 require 加载的模块那样以 `file:` URI 命名.
        val set = session.setBreakpoints("/sdcard/lib/mod.js", listOf(BreakpointRequest(2), BreakpointRequest(40)))
        assertEquals(listOf("$storage/lib/mod.js", "$storage/lib/mod.js"), set.map { it.sourceName })
        assertTrue(set.all { !it.verified && it.problem == BreakpointProblem.PENDING })
        assertNull(session.breakpointLocations("$storage/lib/mod.js", 1, 10))

        val thread = run(
            target,
            "/sdcard/main.js" to "counts.incrementAndGet(0);\n",
            "file:/storage/emulated/0/lib/../lib/mod.js".replace("/storage/emulated/0", storage) to "var a = 1;\n\ncounts.incrementAndGet(1);\n",
        )
        val moved = recorder.next<DebugEvent.BreakpointChanged> { it.breakpoint.id == set[0].id }.breakpoint
        assertEquals(BreakpointInfo(set[0].id, "$storage/lib/mod.js", 2, 3, verified = true), moved)
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.BREAKPOINT, stopped.reason)
        assertEquals("$storage/lib/mod.js", stopped.sourceName)
        assertEquals(3, stopped.line)
        assertEquals(listOf(set[0].id), stopped.hitBreakpointIds)
        assertNull(stopped.conditionError)
        assertEquals(0, counts[1])
        val noCode = recorder.all<DebugEvent.BreakpointChanged>().single { it.breakpoint.id == set[1].id }.breakpoint
        assertEquals(BreakpointProblem.NO_CODE, noCode.problem)
        assertFalse(noCode.verified)
        assertEquals(listOf(1, 3), session.breakpointLocations("$storage/lib/mod.js", 1, 10))
        assertEquals(listOf(3), session.breakpointLocations("file:/sdcard/lib/mod.js", 2, 3))
        session.resume()
        thread.finish()
        assertEquals(1, counts[1])

        val loaded = recorder.all<DebugEvent.SourceLoaded>().map { it.source }
        assertEquals(listOf("$storage/main.js", "$storage/lib/mod.js"), loaded.map { it.name })
        assertTrue(loaded.all { it.kind == DebugSourceKind.FILE && !it.isInternal })
        assertEquals(listOf("$storage/main.js", "$storage/lib/mod.js"), target.loadedSources)
        assertEquals(listOf(1, 2), target.sources().map { it.reference })
    }

    // Runs [loop] with [request] at line 2 and returns the values of counts[0] at each stop.
    // zh-CN: 在第 2 行设置 [request] 后运行 [loop], 返回每次停下时 counts[0] 的值.
    private fun stopsOf(request: BreakpointRequest, executionId: Int): List<Int> {
        counts.set(0, 0)
        val target = DebugTarget(null, executionId, "loop.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val info = session.setBreakpoints("loop.js", listOf(request)).single()
        assertNull(info.problem.toString(), info.detail)
        val thread = run(target, "loop.js" to loop)
        val seen = ArrayList<Int>()
        val deadline = System.currentTimeMillis() + 20_000
        while (true) {
            val event = recorder.events.poll(50, TimeUnit.MILLISECONDS)
            if (event == null) {
                if (!thread.isAlive && recorder.events.isEmpty()) break
                if (System.currentTimeMillis() > deadline) throw AssertionError("the script does not go on")
                continue
            }
            if (event is DebugEvent.Stopped) {
                assertEquals(StopReason.BREAKPOINT, event.reason)
                assertEquals(listOf(info.id), event.hitBreakpointIds)
                seen += counts[0]
                session.resume()
            }
        }
        thread.finish()
        assertEquals(10, counts[0])
        return seen
    }

    @Test(timeout = 60_000)
    fun conditionsAndHitCountsChooseTheStops() {
        assertEquals((0..9).toList(), stopsOf(BreakpointRequest(2), 31))
        assertEquals(listOf(4), stopsOf(BreakpointRequest(2, condition = "i == 4"), 32))
        assertEquals(listOf(2), stopsOf(BreakpointRequest(2, hitCondition = "== 3"), 33))
        assertEquals(listOf(7, 8, 9), stopsOf(BreakpointRequest(2, hitCondition = ">= 8"), 34))
        assertEquals(listOf(3, 7), stopsOf(BreakpointRequest(2, hitCondition = "% 4"), 35))
        // The hit count counts only the hits whose condition holds. zh-CN: 命中次数只计条件成立的命中.
        assertEquals(listOf(4, 6, 8), stopsOf(BreakpointRequest(2, condition = "i % 2 == 0", hitCondition = ">= 3"), 36))
    }

    @Test(timeout = 30_000)
    fun aConditionSeesLocalsAndClosures() {
        val target = DebugTarget(null, 41, "fn.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val source = """
            var base = 10;
            function outer(k) {
              var local = k * 2;
              counts.incrementAndGet(1);
            }
            for (var j = 0; j < 5; j++) outer(j);
        """.trimIndent()
        session.setBreakpoints("fn.js", listOf(BreakpointRequest(4, condition = "local == 6 && k == 3 && base == 10")))
        val thread = run(target, "fn.js" to source)
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(4, stopped.line)
        assertEquals(3, counts[1])
        session.resume()
        thread.finish()
        assertEquals(5, counts[1])
        assertTrue(recorder.rest<DebugEvent.Stopped>().isEmpty())
    }

    @Test(timeout = 30_000)
    fun aConditionSeesTopLevelAndBlockBindings() {
        val target = DebugTarget(null, 42, "blocks.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val source = """
            var v = 1;
            let t = 2;
            const c = 3;
            for (let b = 0; b < 3; b++) {
              counts.incrementAndGet(1);
            }
            function f(k) {
              for (let m = 0; m < 3; m++) {
                counts.incrementAndGet(2);
              }
            }
            f(7);
            function g() {
              var h = function () { return v; };
              for (let q = 0; q < 3; q++) {
                counts.incrementAndGet(3);
              }
              return h;
            }
            g();
        """.trimIndent()
        session.setBreakpoints(
            "blocks.js",
            listOf(
                BreakpointRequest(5, condition = "v == 1 && t == 2 && c == 3 && b == 2"),
                BreakpointRequest(9, condition = "k == 7 && m == 1"),
                BreakpointRequest(16, condition = "q == 2 && typeof h == 'function'"),
            ),
        )
        val thread = run(target, "blocks.js" to source)
        val seen = ArrayList<String>()
        repeat(3) {
            val stopped = recorder.next<DebugEvent.Stopped>()
            assertNull(stopped.conditionError)
            seen += "${stopped.line}:${counts[1]}:${counts[2]}:${counts[3]}"
            session.resume()
        }
        thread.finish()
        assertEquals(listOf("5:2:0:0", "9:3:1:0", "16:3:3:2"), seen)
        assertTrue(recorder.rest<DebugEvent.Stopped>().isEmpty())
    }

    @Test(timeout = 30_000)
    fun logPointsWriteTheirTextAndDoNotStop() {
        val target = DebugTarget(null, 51, "loop.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints(
            "loop.js",
            listOf(BreakpointRequest(2, hitCondition = "<= 3", logMessage = "i = {i}, sq = {i * i}, obj = { {a: i}.a }, s = {'x' + i}, \\{lit\\}, bad = {nope}")),
        )
        val thread = run(target, "loop.js" to loop)
        thread.finish()
        val outputs = recorder.events.toList().filterIsInstance<DebugEvent.Output>()
        assertEquals(3, outputs.size)
        assertTrue(outputs.all { it.category == OutputCategory.LOGPOINT && it.sourceName == "loop.js" && it.line == 2 })
        val prefix = (0..2).map { "i = $it, sq = ${it * it}, obj = $it, s = x$it, {lit}, bad = {" }
        assertEquals(prefix, outputs.map { it.text.substringBefore("{ReferenceError") + "{" })
        assertTrue(outputs[0].text, outputs[0].text.contains("{ReferenceError"))
        assertTrue(recorder.rest<DebugEvent.Stopped>().isEmpty())
        assertEquals(10, counts[0])
    }

    @Test(timeout = 30_000)
    fun aConditionErrorStopsWithItsMessage() {
        val target = DebugTarget(null, 61, "err.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        val id = session.setBreakpoints("err.js", listOf(BreakpointRequest(2, condition = "nope.x > 1"))).single().id
        val thread = run(target, "err.js" to "counts.incrementAndGet(2);\ncounts.incrementAndGet(2);\n")
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.BREAKPOINT, stopped.reason)
        assertEquals(listOf(id), stopped.hitBreakpointIds)
        assertNotNull(stopped.conditionError)
        assertTrue(stopped.conditionError!!, stopped.conditionError!!.startsWith("ReferenceError"))
        assertEquals(1, counts[2])
        session.resume()
        thread.finish()
    }

    @Test
    fun invalidTextsAreNeverVerified() {
        val target = DebugTarget(null, 71, "bad.js")
        val session = target.attach(Recorder())
        val infos = session.setBreakpoints(
            "bad.js",
            listOf(
                BreakpointRequest(1, condition = "i =="),
                BreakpointRequest(1, condition = "1; 2"),
                BreakpointRequest(1, hitCondition = "often"),
                BreakpointRequest(1, logMessage = "{x"),
                BreakpointRequest(1, logMessage = "{x +}"),
                BreakpointRequest(1, condition = " ", hitCondition = "", logMessage = ""),
            ),
        )
        assertEquals(
            listOf(
                BreakpointProblem.INVALID_CONDITION,
                BreakpointProblem.INVALID_CONDITION,
                BreakpointProblem.INVALID_HIT_CONDITION,
                BreakpointProblem.INVALID_LOG_MESSAGE,
                BreakpointProblem.INVALID_LOG_MESSAGE,
                BreakpointProblem.PENDING,
            ),
            infos.map { it.problem },
        )
        assertNotNull(infos[0].detail)
        assertEquals(infos.map { it.id }.distinct().size, infos.size)
    }

    @Test(timeout = 30_000)
    fun aConditionThatRunsTooLongEndsAsAnError() {
        val target = DebugTarget(null, 81, "slow.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("slow.js", listOf(BreakpointRequest(1, condition = "(function () { try { while (true) {} } catch (e) { return false; } })()")))
        val thread = run(target, "slow.js" to "counts.incrementAndGet(3);\n")
        val stopped = recorder.next<DebugEvent.Stopped>(timeoutMillis = 15_000)
        assertEquals("timeout", stopped.conditionError)
        session.resume()
        thread.finish()
        assertEquals(1, counts[3])
    }

    @Test
    fun theGuardEndsCodeThatACatchCannotKeep() {
        val cx = factory.enterContext()
        try {
            cx.isInterpretedMode = true
            cx.languageVersion = Context.VERSION_ES6
            val scope = cx.initStandardObjects()
            // Without a run the check does nothing. zh-CN: 没有受保护的运行时检查不做任何事.
            DebugEvalGuard.observe(cx)
            // Code that ends before the first check reads no clock. zh-CN: 在首次检查前结束的代码不读时钟.
            val short = DebugEvalGuard.run(cx, 200) {
                cx.evaluateString(scope, "1 + 2", "guard.js", 1, null)
                cx.debuggerContextData as DebugEvalGuard.Run
            }
            assertEquals(0L, short.deadline)
            assertNull(cx.debuggerContextData)
            val started = System.nanoTime()
            assertThrows(DebugEvalTimeoutException::class.java) {
                DebugEvalGuard.run(cx, 200) {
                    cx.evaluateString(scope, "try { while (true) {} } catch (e) { 'caught' }", "guard.js", 1, null)
                }
            }
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 5_000)
            assertNull(cx.debuggerContextData)
            // A nested deadline keeps the earlier outer one. zh-CN: 嵌套的时限沿用外层更早的截止时间.
            assertThrows(DebugEvalTimeoutException::class.java) {
                DebugEvalGuard.run(cx, 200) { DebugEvalGuard.run(cx, 60_000) { cx.evaluateString(scope, "while (true) {}", "guard.js", 1, null) } }
            }
            assertEquals(3.0, (cx.evaluateString(scope, "1 + 2", "guard.js", 1, null) as Number).toDouble(), 0.0)
        } finally {
            Context.exit()
        }
    }

    @Test(timeout = 30_000)
    fun replacingAndDetachingClearTheBreakpoints() {
        val target = DebugTarget(null, 91, "loop.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("loop.js", listOf(BreakpointRequest(2)))
        // A new list replaces the old one of the same source. zh-CN: 新列表整表替换同一源的旧列表.
        session.setBreakpoints("loop.js", listOf(BreakpointRequest(2, condition = "i == 9")))
        val thread = run(target, "loop.js" to loop)
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(9, counts[0])
        session.detach()
        thread.finish()
        assertEquals(2, stopped.line)

        val again = target.attach(recorder)
        assertEquals(listOf(1, 2), again.breakpointLocations("loop.js", 1, 2))
        counts.set(0, 0)
        recorder.events.clear()
        run(target, "loop.js" to loop).finish()
        assertTrue(recorder.rest<DebugEvent.Stopped>().isEmpty())
    }

}
