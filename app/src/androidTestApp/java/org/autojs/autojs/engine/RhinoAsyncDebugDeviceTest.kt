package org.autojs.autojs.engine

import android.os.Handler
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.StepKind
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.script.ScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentSkipListSet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * The debugger case of [RhinoAsyncDeviceTest] (appendix C Q60), on its own since the debug core is in the app flavor
 * (docs/inrt-slim/ROADMAP.md P6.19, D48): the transforms of for-of, of a class that extends another and of for await under
 * the debugger.
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.engine.RhinoAsyncDebugDeviceTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * zh-CN: [RhinoAsyncDeviceTest] 的调试器用例 (附录 C Q60), 因调试核心在 app 风味而单独成类 (docs/inrt-slim/ROADMAP.md P6.19, D48): 调试器下 for-of,
 * 继承其他类的 class 与 for await 的变换.
 */
class RhinoAsyncDebugDeviceTest {

    /**
     * Appendix C Q60: the debugger generates debug information, which the transforms of for-of, of a class that extends another
     * and of for await go through. The script stops on every line it reaches, as in the debug mode of the editor; since
     * 3-Probe Debugger P1.9 the debugger of the editor is a frontend of the debug core, so the core runs this case.
     * zh-CN: 附录 C Q60: 调试器打开调试信息生成, for-of, 继承其他类的 class 与 for await 的变换都要经过它. 脚本像编辑器的调试模式一样在每一行停下;
     * 自 3-Probe Debugger P1.9 起编辑器调试器是调试核心的前端, 因此由调试核心运行本用例.
     */
    @Test
    fun debugMode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "rhino-async-debug-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        val core = DebugCore.instance
        val lease = core.enableDebugging()
        try {
            val file = File(directory, "debugged.js")
            file.writeText(DEBUGGED_SCRIPT)
            val name = DebugSourceNames.normalize(file.path)
            val lines = ConcurrentSkipListSet<Int>()
            val stops = AtomicInteger()
            val handler = Handler(Looper.getMainLooper())
            val session = AtomicReference<DebugSession>()
            val frontend = object : DebugFrontend {
                override val label = "rhino-async-debug"
                override fun onEvent(event: DebugEvent) {
                    if (event !is DebugEvent.Stopped) return
                    if (event.sourceName == name) lines.add(event.line)
                    handler.post {
                        val current = session.get() ?: return@post
                        if (stops.incrementAndGet() < DEBUG_STEPS) current.step(event.threadId, StepKind.INTO) else current.resume()
                    }
                }
            }
            val request = core.launchRequest(frontend, DebugAttachOptions(debugChildScripts = false), stopOnEntry = true, program = file.path)
            val config = ExecutionConfig(workingDirectory = directory.absolutePath).apply { debugRequest = request }
            val run = start(JavaScriptFileSource(file), config)
            session.set(request.session ?: throw AssertionError("no session"))
            session.get().configurationDone()
            run.finish()
            assertEquals("1|2|1|2|ab|no", run.result)
            val reached = DEBUGGED_SCRIPT.lines().withIndex().filter { "// reached" in it.value }.map { it.index + 1 }
            assertTrue("stopped on $lines", lines.containsAll(reached))
        } finally {
            lease.close()
            directory.deleteRecursively()
        }
    }

    private fun start(source: ScriptSource, config: ExecutionConfig): Run {
        val completed = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = completed.countDown()
            override fun onException(execution: ScriptExecution, error: Throwable) {
                failure.set(error)
                completed.countDown()
            }
        }
        return Run(AutoJs.instance.scriptEngineService.execute(source, listener, config), completed, failure)
    }

    private class Run(val execution: ScriptExecution, val completed: CountDownLatch, val failure: AtomicReference<Throwable>) {

        val result: Any? get() = (execution.engine as RhinoJavaScriptEngine?)!!.runtime.getProperty("rhino.result")

        fun finish() {
            assertTrue("the script did not finish", completed.await(90, TimeUnit.SECONDS))
            val error = failure.get()
            assertNull("the script failed: $error", error)
        }
    }

    private companion object {
        const val DEBUG_STEPS = 400
        val DEBUGGED_SCRIPT = """
            var log = [];
            for (var number of [1, 2]) {
                log.push(number); // reached
            }
            class A {
                async value() {
                    await null;
                    return 'a'; // reached
                }
            }
            class B extends A {
                async value() {
                    return (await super.value()) + 'b'; // reached
                }
            }
            async function* items() {
                yield 1;
                yield Promise.resolve(2); // reached
            }
            async function main() {
                for await (var item of items()) {
                    log.push(item); // reached
                }
                log.push(await new B().value());
                try {
                    await Promise.reject(new Error('no'));
                } catch (e) {
                    log.push(e.message); // reached
                }
                runtime.putProperty('rhino.result', log.join('|'));
            }
            main();
        """.trimIndent()
    }
}
