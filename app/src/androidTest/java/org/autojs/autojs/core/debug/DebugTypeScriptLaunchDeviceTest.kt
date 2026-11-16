package org.autojs.autojs.core.debug

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.runtime.exception.ScriptCompilationException
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Device acceptance of TypeScript launches on Rhino through the TypeScript Engine plugin (3-Probe Debugger Q139 A, T177): a
 * text named `.ts` compiles like a `.ts` file, a breakpoint set on a line of the `.ts` text stops there, the frame names the
 * text and its `.ts` line and a variable of that frame is visible; a `.ts` file launched by its device path does the same;
 * a text that does not compile ends its target with the compiler error. With `-e autojs.debugTs.expect no_compiler` (the
 * TypeScript Engine plugin not installed) only [withoutThePluginTheTargetEndsWithAClearError] runs, the other cases are
 * skipped, and the reverse without it. Only file names, line numbers and pass / fail reach the log, no script text.
 * zh-CN: 经 TypeScript Engine 插件在 Rhino 上启动 TypeScript 的设备验收 (3-Probe Debugger Q139 A, T177): 名为 `.ts` 的文本像 `.ts` 文件一样编译,
 * 在 `.ts` 文本某行下的断点在该处停下, 帧给出该文本与 `.ts` 行号, 该帧上的变量可见; 按设备路径启动的 `.ts` 文件同样如此; 不能编译的文本使目标以编译错误结束.
 * 带 `-e autojs.debugTs.expect no_compiler` (未安装 TypeScript Engine 插件) 时只运行 [withoutThePluginTheTargetEndsWithAClearError], 其余用例跳过,
 * 不带时相反. 日志里只有文件名, 行号与通过 / 失败, 没有脚本文本.
 */
class DebugTypeScriptLaunchDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.filesDir, "q139-debug").apply { mkdirs() }
    private val core = DebugCore.instance
    private val leases = ArrayList<AutoCloseable>()
    private val properties = LinkedHashSet<String>()
    private val expect = InstrumentationRegistry.getArguments().getString(ARG_EXPECT) ?: EXPECT_COMPILER

    private class Recorder : DebugFrontend {
        override val label = "q139-device"
        val events = LinkedBlockingQueue<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        inline fun <reified T : DebugEvent> await(timeoutMs: Long = EVENT_TIMEOUT_MS, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no ${T::class.simpleName} within $timeoutMs ms")
                if (event is T && predicate(event)) return event
            }
        }
    }

    @After
    fun tearDown() {
        properties.forEach { System.clearProperty(it) }
        leases.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun lease() = core.enableDebugging().also { leases += it }

    private fun key(name: String) = "aj6.q139.$name".also {
        properties += it
        System.clearProperty(it)
    }

    private fun awaitProperty(key: String, timeoutMs: Long = EVENT_TIMEOUT_MS): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            System.getProperty(key)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("$key was not set within $timeoutMs ms")
    }

    // `b` is set on line 3 and read at the breakpoint on line 4 (1-based lines of the .ts source).
    // zh-CN: `b` 在第 3 行赋值, 在第 4 行的断点处读取 (`.ts` 源的行号, 从 1 计数).
    private fun script(done: String) = """
        declare const java: any;
        const a: number = 20;
        const b: number = a + 22;
        java.lang.System.setProperty('$done', String(b));
    """.trimIndent() + "\n"

    // Stops at line 4 of [sourceName], checks the frame and `b`, resumes, and expects the script to finish.
    // zh-CN: 停在 [sourceName] 第 4 行, 检查帧与 `b`, 继续运行, 期望脚本运行完.
    private fun stopAtTheSourceLine(session: DebugSession, frontend: Recorder, sourceName: String, done: String, case: String) {
        val bound = session.setBreakpoints(sourceName, listOf(BreakpointRequest(BREAKPOINT_LINE)))
        assertEquals(1, bound.size)
        session.configurationDone()
        val stopped = frontend.await<DebugEvent.Stopped>(COMPILE_TIMEOUT_MS) { it.reason == StopReason.BREAKPOINT }
        assertEquals(BREAKPOINT_LINE, stopped.line)
        assertTrue(stopped.sourceName, stopped.sourceName.endsWith(File(sourceName).name))
        val top = session.stackFrames(stopped.threadId).frames.first()
        assertEquals(BREAKPOINT_LINE, top.line)
        assertTrue(top.sourceName, top.sourceName.endsWith(File(sourceName).name))
        val value = session.evaluate("b", top.id).result
        assertEquals("42", value)
        assertNull(System.getProperty(done))
        session.resume()
        assertEquals("42", awaitProperty(done))
        assertNull(frontend.await<DebugEvent.TargetExited>().error)
        Log.i(TAG, "$case PASS source=${File(sourceName).name} line=${stopped.line} b=$value")
    }

    @Test
    fun aTypeScriptTextStopsOnItsSourceLineWithItsVariables() {
        assumeTrue(expect == EXPECT_COMPILER)
        lease()
        val done = key("text")
        val frontend = Recorder()
        val session = core.launch(DebugProgram.Text(script(done), TEXT_NAME), frontend)
        assertEquals(DebugTarget.ENGINE_RHINO, session.target.info().engine)
        stopAtTheSourceLine(session, frontend, TEXT_NAME, done, "text_ts")
    }

    @Test
    fun aTypeScriptFileOnTheDeviceStopsOnItsSourceLineWithItsVariables() {
        assumeTrue(expect == EXPECT_COMPILER)
        lease()
        val done = key("file")
        val file = File(dir, FILE_NAME).apply { writeText(script(done)) }
        val frontend = Recorder()
        val session = core.launch(DebugProgram.File(file.absolutePath), frontend)
        assertEquals(DebugTarget.ENGINE_RHINO, session.target.info().engine)
        stopAtTheSourceLine(session, frontend, file.absolutePath, done, "file_ts")
    }

    @Test
    fun aTypeScriptTextThatDoesNotCompileEndsWithTheCompilerError() {
        assumeTrue(expect == EXPECT_COMPILER)
        lease()
        val frontend = Recorder()
        val session = core.launch(DebugProgram.Text("const a: number = ;\nconsole.log(a);\n", SYNTAX_NAME), frontend)
        session.configurationDone()
        val exited = frontend.await<DebugEvent.TargetExited>(COMPILE_TIMEOUT_MS)
        assertNotNull(exited.error)
        // The diagnostics of the compiler, as the console shows them. zh-CN: 编译器的诊断, 与控制台显示的一致.
        val compilation = generateSequence(exited.error) { it.cause }.take(8).filterIsInstance<ScriptCompilationException>().firstOrNull()
        assertNotNull("no compilation error in the chain", compilation)
        val codes = compilation!!.diagnostics.map { it.code }.filter { TS_CODE.matches(it) }
        assertTrue("no TypeScript error code", codes.isNotEmpty())
        assertTrue(compilation.diagnostics.any { it.sourceName.orEmpty().endsWith(SYNTAX_NAME) && it.lineNumber == 1 })
        assertTrue(session.target.isClosed)
        Log.i(TAG, "text_ts_syntax PASS codes=${codes.distinct().joinToString(",")}")
    }

    @Test
    fun withoutThePluginTheTargetEndsWithAClearError() {
        assumeTrue(expect == EXPECT_NO_COMPILER)
        lease()
        val frontend = Recorder()
        val session = core.launch(DebugProgram.Text(script(key("none")), TEXT_NAME), frontend)
        session.configurationDone()
        val exited = frontend.await<DebugEvent.TargetExited>(COMPILE_TIMEOUT_MS)
        val error = generateSequence(exited.error) { it.cause }.take(8).mapNotNull { it.message }.joinToString(" | ")
        val unavailable = context.getString(R.string.error_typescript_compiler_plugin_unavailable)
        assertTrue("the error does not say the plugin is missing", error.contains(unavailable))
        assertTrue(session.target.isClosed)
        Log.i(TAG, "no_compiler PASS message=plugin_unavailable")
    }

    private companion object {
        const val TAG = "DebugTypeScriptLaunch"
        const val ARG_EXPECT = "autojs.debugTs.expect"
        const val EXPECT_COMPILER = "compiler"
        const val EXPECT_NO_COMPILER = "no_compiler"
        const val TEXT_NAME = "q139-text.ts"
        const val FILE_NAME = "q139-file.ts"
        const val SYNTAX_NAME = "q139-syntax.ts"
        const val BREAKPOINT_LINE = 4
        const val EVENT_TIMEOUT_MS = 10_000L

        // The TypeScript Engine plugin may start cold (about 12 s seen on Redmi). zh-CN: TypeScript Engine 插件可能冷启动 (Redmi 上见过约 12 秒).
        const val COMPILE_TIMEOUT_MS = 60_000L
        val TS_CODE = Regex("""\bTS\d{4,5}\b""")
    }
}
