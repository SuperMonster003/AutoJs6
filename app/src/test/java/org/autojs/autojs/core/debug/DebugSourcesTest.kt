package org.autojs.autojs.core.debug

import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBinding
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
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
 * JVM tests of the source registry of the debug core (3-Probe Debugger ROADMAP P1.6): the origin and language of source
 * names, the loaded sources and their text, and TypeScript: breakpoints set in the `.ts` file stop in the generated code,
 * and stops, frames, steps and exceptions are shown at the `.ts` file and line.
 * zh-CN: 调试核心源登记表的 JVM 测试 (3-Probe Debugger ROADMAP P1.6): 源名的来处与语言, 已加载源及其文本, 以及 TypeScript: 在 `.ts` 文件中设置的断点在生成代码中停下,
 * 停下, 帧, 单步与异常都以 `.ts` 文件与行号显示.
 */
class DebugSourcesTest {

    private val factory = ContextFactory()
    private val counts = AtomicIntegerArray(4)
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

    // Runs [source] as [name] on a new thread with `counts` in scope. zh-CN: 在新线程上以 [name] 运行 [source], 作用域中有 `counts`.
    private inner class ScriptThread(val target: DebugTarget, private val scriptName: String, private val source: String) : Thread("script-src") {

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
                cx.evaluateString(scope, source, scriptName, 1, null)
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

    private fun ScriptThread.finish(): Throwable? {
        join(10_000)
        assertFalse("the script does not end", isAlive)
        return error
    }

    @After
    fun tearDown() {
        started.forEach { it.join(10_000) }
    }

    @Test
    fun sourceNamesHaveAnOriginAndALanguage() {
        val storage = DebugSourceNames.normalize("/sdcard")
        fun origin(name: String, internal: Boolean = false) = DebugSourceNames.originOf(name, internal)
        assertEquals(DebugSourceOrigin.FILE, origin("$storage/a.js"))
        assertEquals(DebugSourceOrigin.FILE, origin("$storage/a.ts"))
        assertEquals(DebugSourceOrigin.CACHE, origin("$storage/a.ts.generated.js"))
        assertEquals(DebugSourceOrigin.CACHE, origin("/data/data/org.autojs.autojs6/cache/typescript/main.js"))
        assertEquals(DebugSourceOrigin.CACHE, origin("/data/data/org.autojs.autojs6/code_cache/main.js"))
        assertEquals(DebugSourceOrigin.CACHE, origin("/storage/emulated/0/Android/data/org.autojs.autojs6/cache/main.js"))
        assertEquals(DebugSourceOrigin.FILE, origin("/data/data/org.autojs.autojs6/files/main.js"))
        assertEquals(DebugSourceOrigin.CACHE, origin("https://example.com/a.js"))
        assertEquals(DebugSourceOrigin.REMOTE, origin(DebugSourceNames.REMOTE_PREFIX + "main.js"))
        assertEquals(DebugSourceOrigin.EVAL, origin("$storage/a.js#3(eval)"))
        assertEquals(DebugSourceOrigin.BUILTIN, origin(DebugSourceNames.ASSET_PREFIX + "modules/x.js", true))
        assertEquals(DebugSourceOrigin.BUILTIN, origin(DebugSourceNames.PLUGIN_PREFIX + "p/x.js", true))
        assertEquals(DebugSourceOrigin.REMOTE, origin("main"))
        assertEquals(DebugSourceOrigin.BUILTIN, origin("<init>", true))
        for (name in listOf("$storage/a.ts", "a.mts", "a.cts", "$storage/A.TSX", "$storage/a.ts#2(eval)")) {
            assertEquals(name, DebugSourceLanguage.TYPESCRIPT, DebugSourceNames.languageOf(name))
        }
        for (name in listOf("$storage/a.js", "$storage/a.ts.generated.js", "$storage/a.ts/b.js", "main")) {
            assertEquals(name, DebugSourceLanguage.JAVASCRIPT, DebugSourceNames.languageOf(name))
        }
    }

    // Generated line 1: none; 2 -> 1; 3: none; 4 -> 3; 5 -> 3; 6 -> 4 (see TypeScriptSourceMapTest).
    // zh-CN: 生成行 1 无映射; 2 -> 1; 3 无映射; 4 -> 3; 5 -> 3; 6 -> 4 (见 TypeScriptSourceMapTest).
    private val mappings = ";AAAA;;AAEA;AAAA;AACA"

    private fun mapped(tsName: String, generatedName: String, tsText: String): DebugMappedSource {
        val binding = TypeScriptSourceMapBinding.parse(
            sourceMapText = """{"version":3,"file":"main.js","sourceRoot":"","sources":["main.ts"],"names":[],"mappings":"$mappings"}""",
            generatedSourceName = generatedName,
            expectedGeneratedFileName = "main.js",
            originalSourceName = tsName,
        )
        return DebugMappedSource(generatedName, tsName, DebugTypeScriptSources.lineMapOf(binding), originalText = { tsText })
    }

    @Test(timeout = 30_000)
    fun typeScriptBreakpointsStepsAndFramesAreShownAtTheTsFile() {
        val storage = DebugSourceNames.normalize("/sdcard")
        val tsName = "$storage/p16/main.ts"
        val generatedName = "$tsName.generated.js"
        val ts = listOf(
            "counts.incrementAndGet(0);",
            "interface Total { value: number }",
            "let total = 0; total += 1; counts.incrementAndGet(2);",
            "counts.addAndGet(1, total);",
        ).joinToString(NL, postfix = NL)
        val js = listOf(
            "var helper = 0;",
            "counts.incrementAndGet(0);",
            "helper++;",
            "var total = 0;",
            "total += 1; counts.incrementAndGet(2);",
            "counts.addAndGet(1, total);",
        ).joinToString(NL, postfix = NL)
        val target = DebugTarget(null, 61, tsName)
        val recorder = Recorder()
        val session = target.attach(recorder)
        // Set in the .ts file before it runs, as a frontend does at launch. zh-CN: 像前端在启动时那样, 在运行之前设置在 .ts 文件中.
        val set = session.setBreakpoints("/sdcard/p16/main.ts", listOf(BreakpointRequest(1), BreakpointRequest(2), BreakpointRequest(9)))
        assertTrue(set.all { it.sourceName == tsName && it.problem == BreakpointProblem.PENDING })
        target.useSourceMaps(listOf(mapped(tsName, generatedName, ts)))

        val thread = run(target, generatedName, js)
        val first = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.BREAKPOINT, first.reason)
        assertEquals(tsName, first.sourceName)
        assertEquals(1, first.line)
        assertEquals(listOf(set[0].id), first.hitBreakpointIds)
        val changed = recorder.all<DebugEvent.BreakpointChanged>().associate { it.breakpoint.id to it.breakpoint }
        assertEquals(BreakpointInfo(set[0].id, tsName, 1, 1, verified = true), changed[set[0].id])
        // Line 2 has no code (an interface): moved to line 3. zh-CN: 第 2 行没有代码 (接口): 移到第 3 行.
        assertEquals(BreakpointInfo(set[1].id, tsName, 2, 3, verified = true), changed[set[1].id])
        assertEquals(BreakpointProblem.NO_CODE, changed[set[2].id]?.problem)
        assertEquals(listOf(1, 3, 4), session.breakpointLocations(tsName, 1, 10))
        assertEquals(listOf(1, 2, 3, 4, 5, 6), session.breakpointLocations(generatedName, 1, 10))
        val top = session.stackFrames(first.threadId).frames.first()
        assertEquals(tsName, top.sourceName)
        assertEquals(1, top.line)
        assertFalse(top.internal)
        session.threads().single().let {
            assertEquals(tsName, it.sourceName)
            assertEquals(1, it.line)
        }

        // Into: the unmapped helper line 3 is passed over; generated line 4 is the .ts line 3 (with its breakpoint).
        // zh-CN: 进入: 越过无映射的辅助行 3; 生成行 4 即 .ts 第 3 行 (带断点).
        session.step(first.threadId, StepKind.INTO)
        val second = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.STEP, second.reason)
        assertEquals(tsName, second.sourceName)
        assertEquals(3, second.line)
        assertEquals(listOf(set[1].id), second.hitBreakpointIds)
        assertEquals(0, counts[2])

        // Over: generated line 5 is still .ts line 3 and is passed over. zh-CN: 跳过: 生成行 5 仍是 .ts 第 3 行, 被越过.
        session.step(second.threadId, StepKind.OVER)
        val third = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.STEP, third.reason)
        assertEquals(tsName, third.sourceName)
        assertEquals(4, third.line)
        assertEquals(1, counts[2])
        assertEquals(0, counts[1])
        session.resume()
        assertEquals(null, thread.finish())
        assertEquals(1, counts[1])

        val loaded = recorder.all<DebugEvent.SourceLoaded>().map { it.source }
        assertEquals(listOf(generatedName, tsName), loaded.map { it.name })
        assertEquals(
            listOf(
                DebugSourceInfo(1, generatedName, DebugSourceKind.FILE, false, DebugSourceOrigin.CACHE, DebugSourceLanguage.JAVASCRIPT, null),
                DebugSourceInfo(2, tsName, DebugSourceKind.FILE, false, DebugSourceOrigin.FILE, DebugSourceLanguage.TYPESCRIPT, generatedName),
            ),
            session.sources(),
        )
        assertEquals(DebugSourceContent(ts, "text/typescript"), session.sourceContent(2))
        assertEquals(DebugSourceContent(ts, "text/typescript"), session.sourceContent("/sdcard/p16/main.ts"))
        assertEquals(DebugSourceContent(js, "text/javascript"), session.sourceContent(1))
        assertEquals(DebugError.NO_SUCH_SOURCE, assertThrows(DebugException::class.java) { session.sourceContent(99) }.error)
        assertEquals(DebugError.NO_SUCH_SOURCE, assertThrows(DebugException::class.java) { session.sourceContent("/sdcard/none.js") }.error)
    }

    @Test(timeout = 30_000)
    fun typeScriptExceptionsAreShownAtTheTsFile() {
        val storage = DebugSourceNames.normalize("/sdcard")
        val tsName = "$storage/p16/fail.ts"
        val generatedName = "$tsName.generated.js"
        val js = listOf(
            "var helper = 0;",
            "function fail() {",
            "  helper++;",
            "  throw new Error('boom');",
            "}",
            "fail();",
        ).joinToString(NL, postfix = NL)
        val target = DebugTarget(null, 62, tsName)
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setExceptionBreakpoints(setOf(ExceptionFilter.ALL))
        val binding = TypeScriptSourceMapBinding.parse(
            sourceMapText = """{"version":3,"file":"main.js","sourceRoot":"","sources":["fail.ts"],"names":[],"mappings":"$mappings"}""",
            generatedSourceName = generatedName,
            expectedGeneratedFileName = "main.js",
            originalSourceName = tsName,
        )
        target.useSourceMaps(listOf(DebugMappedSource(generatedName, tsName, DebugTypeScriptSources.lineMapOf(binding))))

        val thread = run(target, generatedName, js)
        val stopped = recorder.next<DebugEvent.Stopped>()
        assertEquals(StopReason.EXCEPTION, stopped.reason)
        assertEquals(tsName, stopped.sourceName)
        assertEquals(3, stopped.line)
        val details = session.exceptionInfo(stopped.threadId)
        assertEquals(listOf("    at fail ($tsName:3)", "    at <anonymous> ($tsName:4)"), details.stackTrace.lines())
        val frames = session.stackFrames(stopped.threadId).frames
        assertEquals(listOf(tsName to 3, tsName to 4), frames.map { it.sourceName to it.line })
        // No text was given for the .ts file and it is not on disk. zh-CN: 没有给出 .ts 文件的文本, 磁盘上也没有.
        assertEquals(DebugError.NO_SUCH_SOURCE, assertThrows(DebugException::class.java) { session.sourceContent(tsName) }.error)
        session.resume()
        val error = thread.finish()
        assertNotNull(error)
        assertTrue(error.toString(), error is JavaScriptException)
    }

    private companion object {
        val NL = Char(10).toString()
    }

}
