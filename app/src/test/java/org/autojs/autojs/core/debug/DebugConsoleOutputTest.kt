package org.autojs.autojs.core.debug

import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBinding
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ScriptableObject
import java.util.Collections

/**
 * JVM tests of the console output of a debugged execution (3-Probe Debugger P3.3, D10): [DebugTarget.consoleOutput] sends
 * each line as console output with its level and the shown position of the innermost frame of user code; lines of internal
 * code name the user code that called it, TypeScript lines name the .ts file, and threads without script code send no
 * position. Nothing is sent while no frontend or listener is there, or after the target closed.
 * zh-CN: 被调试执行的控制台输出的 JVM 测试 (3-Probe Debugger P3.3, D10): [DebugTarget.consoleOutput] 把每一行作为控制台输出送出, 带级别与最内层用户代码帧的显示位置;
 * 内部代码打印的行指向调用它的用户代码, TypeScript 的行指向 .ts 文件, 不运行脚本代码的线程不带位置. 没有前端或监听者时, 以及目标关闭之后, 什么也不送.
 */
class DebugConsoleOutputTest {

    private val factory = ContextFactory()
    private val started = ArrayList<Thread>()

    /** What scripts call as `out.line(priority, text)`: the console of the host calls the target the same way. zh-CN: 脚本以 `out.line(priority, text)` 调用; 宿主的控制台以同样方式调用目标. */
    class Out(private val target: DebugTarget) {
        fun line(priority: Int, text: String) = target.consoleOutput(priority, text)
    }

    private class Recorder : DebugFrontend {
        override val label = "recorder"
        val events: MutableList<DebugEvent> = Collections.synchronizedList(ArrayList())
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        fun outputs(): List<DebugEvent.Output> = synchronized(events) { events.filterIsInstance<DebugEvent.Output>() }
    }

    // Runs the scripts one after another on a new thread, in one scope with `out`. zh-CN: 在新线程上依次运行脚本, 共用一个带 `out` 的作用域.
    private inner class ScriptThread(val target: DebugTarget, private val scripts: List<Pair<String, String>>) : Thread("script-out") {

        @Volatile
        var error: Throwable? = null

        override fun run() {
            val cx = factory.enterContext()
            try {
                cx.isInterpretedMode = true
                cx.languageVersion = Context.VERSION_ES6
                target.install(cx)
                val scope = cx.initStandardObjects()
                ScriptableObject.putProperty(scope, "out", Context.javaToJS(Out(target), scope))
                for ((name, source) in scripts) cx.evaluateString(scope, source, name, 1, null)
            } catch (e: Throwable) {
                error = e
            } finally {
                target.threadLeft(this)
                Context.exit()
            }
        }
    }

    private fun run(target: DebugTarget, vararg scripts: Pair<String, String>) {
        val thread = ScriptThread(target, scripts.toList())
        started += thread
        thread.start()
        thread.join(10_000)
        assertFalse("the script does not end", thread.isAlive)
        thread.error?.let { throw AssertionError("script failed", it) }
    }

    @After
    fun tearDown() {
        started.forEach { it.join(10_000) }
    }

    private fun lines(vararg lines: String) = lines.joinToString(NL, postfix = NL)

    @Test(timeout = 30_000)
    fun linesCarryTheirLevelAndThePositionOfTheirCaller() {
        val target = DebugTarget(null, 71, "out.js")
        val recorder = Recorder()
        target.attach(recorder)
        run(
            target,
            "out.js" to lines(
                "out.line(2, 'verbose');",
                "out.line(3, 'log');",
                "function f(x) { out.line(4, 'info ' + x); }",
                "f(1);",
                "out.line(5, 'warn'); out.line(6, 'error'); out.line(7, 'assert');",
                "out.line(42, 'other');",
            ),
        )
        val outputs = recorder.outputs()
        assertEquals(listOf("verbose", "log", "info 1", "warn", "error", "assert", "other"), outputs.map { it.text })
        assertEquals(
            listOf(OutputLevel.VERBOSE, OutputLevel.DEBUG, OutputLevel.INFO, OutputLevel.WARN, OutputLevel.ERROR, OutputLevel.ERROR, OutputLevel.ERROR),
            outputs.map { it.level },
        )
        assertTrue(outputs.all { it.category == OutputCategory.CONSOLE && it.executionId == 71 && it.sourceName == "out.js" })
        assertEquals(listOf(1, 2, 3, 5, 5, 5, 6), outputs.map { it.line })
    }

    @Test
    fun levelsFollowTheLogPriorities() {
        assertEquals(OutputLevel.VERBOSE, OutputLevel.ofPriority(0))
        assertEquals(OutputLevel.VERBOSE, OutputLevel.ofPriority(2))
        assertEquals(OutputLevel.DEBUG, OutputLevel.ofPriority(3))
        assertEquals(OutputLevel.INFO, OutputLevel.ofPriority(4))
        assertEquals(OutputLevel.WARN, OutputLevel.ofPriority(5))
        assertEquals(OutputLevel.ERROR, OutputLevel.ofPriority(6))
        assertEquals(OutputLevel.ERROR, OutputLevel.ofPriority(7))
    }

    @Test(timeout = 30_000)
    fun linesOfInternalCodeNameTheUserCodeThatCalledIt() {
        val target = DebugTarget(null, 72, "out.js")
        val recorder = Recorder()
        target.attach(recorder)
        run(
            target,
            // Not a path and not the main script: an internal source (T43). zh-CN: 既不是路径也不是主脚本: 内部源 (T43).
            "lib.js" to lines("function libLog(t) {", "  out.line(3, t);", "}", "out.line(3, 'lib top');"),
            "out.js" to lines("var a = 1;", "libLog('through lib');"),
        )
        val outputs = recorder.outputs()
        assertEquals(listOf("lib top", "through lib"), outputs.map { it.text })
        assertNull(outputs[0].sourceName)
        assertEquals(-1, outputs[0].line)
        assertEquals("out.js", outputs[1].sourceName)
        assertEquals(2, outputs[1].line)
    }

    @Test(timeout = 30_000)
    fun typeScriptLinesNameTheTsFile() {
        val storage = DebugSourceNames.normalize("/sdcard")
        val tsName = "$storage/p33/main.ts"
        val generatedName = "$tsName.generated.js"
        val target = DebugTarget(null, 73, tsName)
        val recorder = Recorder()
        target.attach(recorder)
        target.useSourceMaps(listOf(mapped(tsName, generatedName)))
        // Generated line 2 -> 1, 3 has no mapping, 4 -> 3. zh-CN: 生成行 2 -> 1, 3 无映射, 4 -> 3.
        run(target, generatedName to lines("var helper = 0;", "out.line(3, 'ts 1');", "out.line(3, 'generated 3');", "out.line(5, 'ts 3');"))
        val outputs = recorder.outputs()
        assertEquals(listOf("ts 1", "generated 3", "ts 3"), outputs.map { it.text })
        assertEquals(listOf(tsName, generatedName, tsName), outputs.map { it.sourceName })
        assertEquals(listOf(1, 3, 3), outputs.map { it.line })
    }

    @Test(timeout = 30_000)
    fun listenersGetLinesWithoutAFrontendAndThreadsWithoutScriptCodeSendNoPosition() {
        val target = DebugTarget(null, 74, "out.js")
        val recorder = Recorder()
        target.addListener(recorder)
        val thread = Thread { target.consoleOutput(4, "from java") }
        thread.start()
        thread.join(10_000)
        val output = recorder.outputs().single()
        assertEquals("from java", output.text)
        assertEquals(OutputLevel.INFO, output.level)
        assertNull(output.sourceName)
        assertEquals(-1, output.line)
    }

    @Test(timeout = 30_000)
    fun nothingIsSentWithoutFrontendOrListenerAndAfterTheTargetClosed() {
        val target = DebugTarget(null, 75, "out.js")
        // No frontend and no listener: returns at once. zh-CN: 没有前端也没有监听者: 立即返回.
        run(target, "out.js" to lines("out.line(3, 'nobody');"))
        val recorder = Recorder()
        target.attach(recorder)
        target.consoleOutput(3, "attached")
        target.close()
        target.consoleOutput(3, "closed")
        assertEquals(listOf("attached"), recorder.outputs().map { it.text })
    }

    @Test(timeout = 30_000)
    fun logPointsStayLogPointsWithoutLevel() {
        val target = DebugTarget(null, 76, "out.js")
        val recorder = Recorder()
        val session = target.attach(recorder)
        session.setBreakpoints("out.js", listOf(BreakpointRequest(2, logMessage = "x = {x}")))
        run(target, "out.js" to lines("var x = 5;", "out.line(3, 'line 2');"))
        val outputs = recorder.outputs()
        assertEquals(2, outputs.size)
        assertEquals(DebugEvent.Output(76, OutputCategory.LOGPOINT, "x = 5", "out.js", 2), outputs[0])
        assertEquals(DebugEvent.Output(76, OutputCategory.CONSOLE, "line 2", "out.js", 2, OutputLevel.DEBUG), outputs[1])
    }

    private fun mapped(tsName: String, generatedName: String): DebugMappedSource {
        val binding = TypeScriptSourceMapBinding.parse(
            sourceMapText = """{"version":3,"file":"main.js","sourceRoot":"","sources":["main.ts"],"names":[],"mappings":";AAAA;;AAEA"}""",
            generatedSourceName = generatedName,
            expectedGeneratedFileName = "main.js",
            originalSourceName = tsName,
        )
        return DebugMappedSource(generatedName, tsName, DebugTypeScriptSources.lineMapOf(binding))
    }

    private companion object {
        val NL = Char(10).toString()
    }
}
