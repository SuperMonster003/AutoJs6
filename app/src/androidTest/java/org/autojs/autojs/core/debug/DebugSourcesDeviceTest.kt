package org.autojs.autojs.core.debug

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.plugin.typescript.CompiledTypeScriptSource
import org.autojs.autojs.core.plugin.typescript.TypeScriptEmittedModule
import org.autojs.autojs.core.plugin.typescript.TypeScriptExecutableSource
import org.autojs.autojs.core.plugin.typescript.TypeScriptPreparedSource
import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBinding
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.TypeScriptFileSource
import org.autojs.plugin.typescript.api.TypeScriptCompilerContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the source registry and TypeScript positions of the debug core (3-Probe Debugger ROADMAP P1.6): a
 * `.ts` file compiled for Rhino (a fixed compiler output, so no compiler plugin is needed) runs through the engine; a
 * breakpoint set at line N of the `.ts` file stops there and the frontend gets the `.ts` file and line N in the stop, the
 * frames and the step that follows; the sources list the `.ts` file with its generated code, and its text is read by
 * reference.
 * zh-CN: 调试核心源登记表与 TypeScript 位置的设备验收 (3-Probe Debugger ROADMAP P1.6): 为 Rhino 编译好的 `.ts` 文件 (固定的编译输出, 不需要编译器插件)
 * 经引擎运行; 在 `.ts` 文件第 N 行下的断点在该处停下, 前端在停下事件, 帧以及随后的单步中得到 `.ts` 文件与第 N 行; 源列表含 `.ts` 文件及其生成代码,
 * 并可按引用读取其文本.
 */
class DebugSourcesDeviceTest {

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

    // The compiler output for [ts], as TypeScriptExecutionCompiler.prepare gives it for a single file.
    // zh-CN: [ts] 的编译输出, 与 TypeScriptExecutionCompiler.prepare 对单个文件给出的形式相同.
    private fun compiledOf(ts: File): CompiledTypeScriptSource {
        val generatedName = ts.path + ".generated.js"
        val map = """{"version":3,"file":"main.js","sourceRoot":"","sources":["main.ts"],"names":[],"mappings":"$MAPPINGS"}"""
        val prepared = TypeScriptPreparedSource("main.ts", "main.ts", ts, "0".repeat(64))
        val module = TypeScriptEmittedModule(listOf("main.ts"), prepared, "main.js", JS, "main.js.map", map, null)
        val binding = TypeScriptSourceMapBinding.parse(map, generatedName, "main.js", ts.path)
        val executable = TypeScriptExecutableSource(
            "main.ts", TypeScriptCompilerContract.PROFILE_RHINO, JS, binding, generatedName,
            emptyList(), listOf(module), "main.js", null, emptyList(), null, null,
        )
        // The execution is named by the .ts file, as for a script run from it. zh-CN: 执行以 .ts 文件命名, 与从该文件运行的脚本相同.
        return CompiledTypeScriptSource(TypeScriptFileSource(ts), executable).apply { overriddenFullPath = ts.path }
    }

    private fun start(source: CompiledTypeScriptSource): Run {
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                failure.set(e)
                done.countDown()
            }
        }
        val execution = AutoJs.instance.scriptEngineService.execute(source, listener, ExecutionConfig())
        return Run(execution, done, failure)
    }

    @Test
    fun aBreakpointAtLineNOfATsFileStopsAtLineNOfTheTsFile() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "p16-debug").apply { mkdirs() }
        val ts = File(dir, "main.ts").apply { writeText(TS) }
        val tsName = DebugSourceNames.normalize(ts.path)
        val generatedName = DebugSourceNames.normalize(ts.path + ".generated.js")
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start(compiledOf(ts))
        try {
            val target = targets.take(run.execution.id)
            assertEquals(tsName, target.sourceName)
            val gate = run.awaitProperty<CountDownLatch>("p16.gate")
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            // Line 4 is an interface (no code): it moves to line 5. zh-CN: 第 4 行是接口 (没有代码): 移到第 5 行.
            val set = session.setBreakpoints(ts.path, listOf(BreakpointRequest(4), BreakpointRequest(6)))
            assertEquals(listOf(tsName, tsName), set.map { it.sourceName })
            assertEquals(listOf(5, 6), set.map { it.line })
            assertTrue("not verified: $set", set.all { it.verified })
            assertEquals(listOf(1, 2, 3, 5, 6, 7), session.breakpointLocations(tsName, 1, 20))
            gate.countDown()

            val first = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.BREAKPOINT, first.reason)
            assertEquals(tsName, first.sourceName)
            assertEquals(5, first.line)
            assertEquals(listOf(set[0].id), first.hitBreakpointIds)
            val top = session.stackFrames(first.threadId).frames.first()
            assertEquals(tsName to 5, top.sourceName to top.line)
            Log.i(TAG, "PASS ts-breakpoint line=${first.line} frame=${top.line}")

            session.resume()
            val second = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.BREAKPOINT, second.reason)
            assertEquals(tsName to 6, second.sourceName to second.line)
            // Over: the second generated line of .ts line 6 is passed over. zh-CN: 跳过: .ts 第 6 行的第二个生成行被越过.
            session.step(second.threadId, StepKind.OVER)
            val third = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.STEP, third.reason)
            assertEquals(tsName to 7, third.sourceName to third.line)
            val frameId = session.stackFrames(third.threadId).frames.first().id
            assertEquals("3", session.evaluate("total", frameId, EvaluateContext.WATCH).result)
            Log.i(TAG, "PASS ts-step line=${third.line}")

            val sources = session.sources()
            val original = sources.single { it.name == tsName }
            assertEquals(DebugSourceLanguage.TYPESCRIPT, original.language)
            assertEquals(DebugSourceOrigin.FILE, original.origin)
            assertEquals(generatedName, original.generatedName)
            val generated = sources.single { it.name == generatedName }
            assertEquals(DebugSourceOrigin.CACHE, generated.origin)
            assertEquals(DebugSourceLanguage.JAVASCRIPT, generated.language)
            val content = session.sourceContent(original.reference)
            assertEquals(TS, content.content)
            assertEquals("text/typescript", content.mimeType)
            assertEquals(JS, session.sourceContent(generated.reference).content)
            Log.i(TAG, "PASS ts-sources count=${sources.size} chars=${content.content.length}")

            session.resume()
            run.finish()
            assertEquals("stops", 3, frontend.all<DebugEvent.Stopped>().size)
        } finally {
            run.stop()
            lease.close()
            dir.deleteRecursively()
        }
    }

    private companion object {

        const val TAG = "DebugSourcesDeviceTest"

        val NL = Char(10).toString()

        val TS = listOf(
            "const gate = new java.util.concurrent.CountDownLatch(1);",
            "runtime.putProperty('p16.gate', gate);",
            "gate.await();",
            "interface Total { value: number }",
            "let total = 0;",
            "total += 1; total += 2;",
            "runtime.putProperty('p16.total', total);",
        ).joinToString(NL, postfix = NL)

        // Generated line 1 and 5 are helpers with no mapping; 2-4 -> 1-3, 6 -> 5, 7 and 8 -> 6, 9 -> 7.
        // zh-CN: 生成行 1 与 5 是无映射的辅助代码; 2-4 -> 1-3, 6 -> 5, 7 与 8 -> 6, 9 -> 7.
        val JS = listOf(
            "var helper = 0;",
            "var gate = new java.util.concurrent.CountDownLatch(1);",
            "runtime.putProperty('p16.gate', gate);",
            "gate.await();",
            "helper++;",
            "var total = 0;",
            "total += 1;",
            "total += 2;",
            "runtime.putProperty('p16.total', total);",
        ).joinToString(NL, postfix = NL)

        const val MAPPINGS = ";AAAA;AACA;AACA;;AAEA;AACA;AAAA;AACA"

    }

}
