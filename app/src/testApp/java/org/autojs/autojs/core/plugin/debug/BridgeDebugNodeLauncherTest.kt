package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.engine.NodeRuntimeCapabilities
import org.autojs.autojs.engine.NodeRuntimeErrorCodes
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.engine.NodeDebugLaunch
import org.autojs.autojs.runtime.exception.ScriptCompilationDiagnostic
import org.autojs.autojs.runtime.exception.ScriptCompilationDiagnosticSeverity
import org.autojs.autojs.runtime.exception.ScriptCompilationException
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import org.autojs.autojs.core.plugin.debug.BridgeDebugNodeLauncher.Start
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * The real Node.js debug launcher over a fake execution service (3-Probe P2.6, T92; Q79 B, Q80 B; Q52 A, Q67 A): what it
 * starts, the launch the engine receives, and how the end of the execution becomes the outcome.
 * zh-CN: 基于假执行服务的真实 Node.js 调试启动器 (3-Probe P2.6, T92; Q79 B, Q80 B; Q52 A, Q67 A): 启动什么, 引擎收到的启动参数,
 * 以及执行的结束如何变成结果.
 */
class BridgeDebugNodeLauncherTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun launcher(executions: BridgeDebugNodeLauncher.Executions = SimulatedNodeExecutions()) = BridgeDebugNodeLauncher({ folder.root }, executions, pollMs = 20L)

    @Test
    fun aFileRunsInItsDirectoryOrItsNodeProject() {
        val dir = folder.newFolder("scripts")
        val file = File(dir, "main.js").apply { writeText("console.log(1)\n") }
        assertEquals(Start.Script(file.canonicalFile, dir.canonicalFile), launcher().startOf(DebugBrokerProgram.File(file.path)))

        val root = nodeProject("app", "index.js", "module.exports = 1\n")
        val lib = File(root, "lib").apply { mkdirs() }
        val inner = File(lib, "x.js").apply { writeText("require('../index.js')\n") }
        assertEquals(Start.Script(inner.canonicalFile, root.canonicalFile), launcher().startOf(DebugBrokerProgram.File(inner.path)))
        assertEquals(root.canonicalFile, BridgeDebugNodeLauncher.projectRootOf(lib.canonicalFile))
    }

    @Test
    fun aTypeScriptEntryIsStartedLikeAnyFile() {
        // Q80 B: the engine path compiles it; the launcher no longer refuses it. zh-CN: Q80 B: 由引擎路径编译, 启动器不再拒绝.
        for (name in listOf("main.ts", "main.mts", "main.cts")) {
            val file = File(folder.newFolder(name.replace('.', '-')), name).apply { writeText("let a: number = 1\n") }
            val start = launcher().startOf(DebugBrokerProgram.File(file.path))
            assertEquals(file.canonicalFile, (start as Start.Script).file)
        }
    }

    @Test
    fun aTextBecomesAFileUnderASafeName() {
        // Q138 A: a plain Node.js text is a file too, so the Inspector reports a file: URL. zh-CN: 普通 Node.js 文本同样写成文件, Inspector 因此报告 file: URL.
        for (name in listOf("probe.node.js", "probe.mjs", "probe.cjs", "probe.js")) {
            val start = launcher().startOf(DebugBrokerProgram.Text("let a = 1\n", name)) as Start.Script
            assertTrue(start.temporary)
            assertEquals(name, start.file.name)
            assertEquals("let a = 1\n", start.file.readText())
            assertEquals(start.file.parentFile, start.workingDirectory)
            assertEquals(folder.root.canonicalFile, start.workingDirectory.parentFile)
            assertTrue(start.workingDirectory.name.startsWith(BridgeDebugNodeLauncher.TEXT_DIRECTORY_PREFIX))
        }
        for (name in listOf("a/b.js", "a\\b.js", " ", "", ".", "..", "a\u0000.js", null)) {
            val start = launcher().startOf(DebugBrokerProgram.Text("1", name)) as Start.Script
            assertEquals(BridgeDebugNodeLauncher.DEFAULT_TEXT_NAME, start.file.name)
            assertEquals(start.file.parentFile, start.workingDirectory)
        }
        assertEquals("x.mjs", BridgeDebugNodeLauncher.textFileNameOf("  x.mjs "))
        // Every launch gets a directory of its own. zh-CN: 每次启动各用一个目录.
        val one = launcher().startOf(DebugBrokerProgram.Text("1", "same.js")) as Start.Script
        val two = launcher().startOf(DebugBrokerProgram.Text("2", "same.js")) as Start.Script
        assertFalse(one.workingDirectory == two.workingDirectory)
        assertEquals("1", one.file.readText())
    }

    @Test
    fun aTypeScriptTextBecomesAFileOfItsNameThatGoesWithTheLaunch() {
        // Q98 B: the text takes the path of a file, its name stays the name of the source. zh-CN: 文本走文件的路径, 源名仍是其名字.
        val start = launcher().startOf(DebugBrokerProgram.Text("const a: number = 1\n", "cond.mts")) as Start.Script
        assertTrue(start.temporary)
        assertEquals("cond.mts", start.file.name)
        assertEquals("const a: number = 1\n", start.file.readText())
        assertEquals(start.file.parentFile, start.workingDirectory)
        assertTrue(start.workingDirectory.name.startsWith(BridgeDebugNodeLauncher.TEXT_DIRECTORY_PREFIX))
        assertTrue(launcher().startOf(DebugBrokerProgram.Text("1", "a.TS")) is Start.Script)
        assertTrue(launcher().startOf(DebugBrokerProgram.Text("1", "a.cts")) is Start.Script)
        // The directory goes when the launch ends, for TypeScript and plain texts alike (Q138 A).
        // zh-CN: 启动结束时目录随之删除, TypeScript 与普通文本都如此 (Q138 A).
        for (name in listOf("b.cts", "b.node.js", "b.mjs")) {
            val executions = SimulatedNodeExecutions()
            launcher(executions).run(DebugBrokerProgram.Text("let b = 2\n", name), false, {}, {})
            val ran = executions.starts.single() as Start.Script
            assertEquals(name, ran.file.name)
            assertFalse(ran.workingDirectory.exists())
        }
        // And when the execution never started. zh-CN: 执行从未开始时也删除.
        val failing = object : BridgeDebugNodeLauncher.Executions {
            var start: Start? = null
            override fun execute(start: Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener): Int {
                this.start = start
                throw IllegalStateException("no script service")
            }

            override fun isRegistered(id: Int) = false
            override fun stop(id: Int) = false
        }
        assertFalse(launcher(failing).run(DebugBrokerProgram.Text("1", "c.mjs"), false, {}, {}).ok)
        assertFalse((failing.start as Start.Script).workingDirectory.exists())
    }

    @Test
    fun aProjectStartsAsAProject() {
        val root = nodeProject("proj", "main.js", "console.log('entry')\n", timeoutMs = 5_000)
        assertEquals(Start.Project(root.canonicalFile), launcher().startOf(DebugBrokerProgram.Project(root.path)))
    }

    @Test
    fun theEngineGetsHowLongTheScriptWaitsForAFrontEnd() {
        val executions = SimulatedNodeExecutions()
        assertTrue(launcher(executions).run(DebugBrokerProgram.Text("1", null), false, {}, {}, 120_000L).ok)
        assertEquals(120_000L, executions.launches.single().inspector.waitForFrontendTimeoutMs)
        assertEquals("fail", executions.launches.single().inspector.waitTimeoutAction)
    }

    @Test
    fun badProgramsFailBeforeTheServiceIsCalled() {
        val executions = SimulatedNodeExecutions()
        val plainDir = folder.newFolder("plain")
        val cases = listOf(
            DebugBrokerProgram.File(File(folder.root, "missing.js").path) to "no such Node.js script",
            DebugBrokerProgram.Project(plainDir.path) to "not a Node.js project",
            DebugBrokerProgram.Project(File(folder.root, "none").path) to "no such Node.js project",
            DebugBrokerProgram.Text("x".repeat(NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES + 1), null) to "the script text exceeds",
        )
        for ((program, message) in cases) {
            var started: String? = null
            val outcome = launcher(executions).run(program, false, { started = it }, { throw AssertionError("no waiting") })
            assertFalse(outcome.ok)
            assertNull(outcome.errorCode)
            assertTrue(outcome.errorMessage, outcome.errorMessage!!.startsWith(message))
            assertNull(started)
            assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, DebugNodeLaunchErrors.failureOf(outcome).code)
        }
        assertTrue(executions.starts.isEmpty())
    }

    @Test
    fun theEngineGetsTheDebugLaunchAndTheOrderIsIdWaitingEnd() {
        val executions = SimulatedNodeExecutions()
        val order = mutableListOf<String>()
        var waiting: DebugNodeWaiting? = null
        val outcome = launcher(executions).run(DebugBrokerProgram.Text("debugger\n", null), true, { order += "started:$it" }, { order += "waiting"; waiting = it })
        val launch = executions.launches.single()
        val id = launch.executionId
        assertTrue(id.startsWith(BridgeDebugNodeLauncher.EXECUTION_PREFIX))
        assertEquals(0, launch.inspector.port)
        assertTrue(launch.inspector.breakOnStart)
        assertEquals(30_000L, launch.inspector.waitForFrontendTimeoutMs)
        assertEquals("fail", launch.inspector.waitTimeoutAction)
        assertEquals(listOf("started:$id", "waiting"), order)
        assertEquals(DebugNodeWaiting(id, "127.0.0.1", 40123, "ws://127.0.0.1:40123/abc", "/data/user/0/x/w", 30_000, "fail"), waiting)
        assertEquals(DebugNodeOutcome(true, null, null, 0), outcome)
        // The execution leaves the task list after the launch ends: as in RunnableScriptExecution, the engine thread tells
        // the end first and is removed afterwards, so the end of run does not wait for the removal.
        // zh-CN: 执行在启动结束之后离开任务列表: 与 RunnableScriptExecution 一致, 引擎线程先告知结束再被移除, 因此 run 结束时不必已移除.
        awaitCondition("the execution leaves the task list") { executions.running.isEmpty() }

        launcher(executions).run(DebugBrokerProgram.Text("1", null), false, {}, {})
        assertFalse(executions.launches.last().inspector.breakOnStart)
        assertEquals(BridgeDebugNodeLauncher.NO_TIMEOUT_MS, NodeDebugLaunch.NO_TIMEOUT_MS)
    }

    @Test
    fun anOldPluginAnswersEngineUnavailableTooOld() {
        val executions = SimulatedNodeExecutions(
            result = { SimulatedNodeExecutions.result(it.executionId, false, NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED, "outdated", errorName = "NodeRuntimePluginUnavailableException") },
            inspector = false,
        )
        val outcome = launcher(executions).run(DebugBrokerProgram.Text("1", null), false, {}, { throw AssertionError("no waiting") })
        assertEquals(DebugNodeOutcome(false, NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED, "outdated", 1), outcome)
        val failure = DebugNodeLaunchErrors.failureOf(outcome)
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, failure.code)
        assertTrue(failure.message.startsWith(DebugNodeLaunchErrors.MESSAGE_TOO_OLD))
    }

    @Test
    fun theErrorNameStandsInForAMissingMessage() {
        val executions = SimulatedNodeExecutions(result = { SimulatedNodeExecutions.result(it.executionId, false, "ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED", null, errorName = "Error") }, inspector = false)
        assertEquals("Error", launcher(executions).run(DebugBrokerProgram.Text("1", null), false, {}, {}).errorMessage)
        assertFalse(launcher(executions).cancel("probe-debug-unknown"))
    }

    @Test
    fun aTypeScriptEntryThatDoesNotCompileListsItsCompilerErrors() {
        // RunnableScriptExecution reports the compilation failure through onException without onStart (Q80 B).
        // zh-CN: RunnableScriptExecution 以 onException 报告编译失败, 不调 onStart (Q80 B).
        val diagnostics = listOf(
            ScriptCompilationDiagnostic("main.ts", 2, 7, ScriptCompilationDiagnosticSeverity.ERROR, "TS1005", "';' expected."),
            ScriptCompilationDiagnostic("main.ts", 3, 1, ScriptCompilationDiagnosticSeverity.ERROR, "TS1128", "Declaration or statement expected."),
        )
        val executions = object : BridgeDebugNodeLauncher.Executions {
            override fun execute(start: Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener): Int {
                listener.onException(SimulatedNodeExecutions.executionOf(7), ScriptCompilationException("TypeScript compilation failed", diagnostics))
                return 7
            }

            override fun isRegistered(id: Int) = false
            override fun stop(id: Int) = false
        }
        val file = File(folder.newFolder("bad"), "main.ts").apply { writeText("let a = \n}\n") }
        var waited = false
        val outcome = launcher(executions).run(DebugBrokerProgram.File(file.path), true, {}, { waited = true })
        assertFalse(waited)
        assertFalse(outcome.ok)
        assertNull(outcome.errorCode)
        val lines = outcome.errorMessage!!.lines()
        assertEquals("${BridgeDebugNodeLauncher.MESSAGE_TYPESCRIPT_FAILED}:", lines[0])
        assertEquals("main.ts:2:7 - error TS1005: ';' expected.", lines[1])
        assertEquals("main.ts:3:1 - error TS1128: Declaration or statement expected.", lines[2])
        val failure = DebugNodeLaunchErrors.failureOf(outcome)
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, failure.code)
        assertTrue(failure.message.contains("TS1005"))
    }

    @Test
    fun outcomesOfExceptions() {
        val wrapped = BridgeDebugNodeLauncher.outcomeOf(RuntimeException("outer", ScriptCompilationException("failed", emptyList())))
        assertEquals("${BridgeDebugNodeLauncher.MESSAGE_TYPESCRIPT_FAILED}: failed", wrapped.errorMessage)
        val stopped = BridgeDebugNodeLauncher.outcomeOf(ScriptInterruptedException())
        assertEquals(DebugNodeOutcome(false, NodeRuntimeErrorCodes.NODE_QUEUE_CANCELLED, BridgeDebugNodeLauncher.MESSAGE_STOPPED), stopped)
        assertEquals("no script service", BridgeDebugNodeLauncher.outcomeOf(IllegalStateException("no script service")).errorMessage)
        assertEquals("IllegalStateException", BridgeDebugNodeLauncher.outcomeOf(IllegalStateException()).errorMessage)
    }

    @Test
    fun aServiceThatThrowsOrDropsTheExecutionEndsTheLaunch() {
        val throwing = object : BridgeDebugNodeLauncher.Executions {
            override fun execute(start: Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener): Int = throw IllegalStateException("no script service")
            override fun isRegistered(id: Int) = false
            override fun stop(id: Int) = false
        }
        assertEquals(DebugNodeOutcome(false, errorMessage = "no script service"), launcher(throwing).run(DebugBrokerProgram.Text("1", null), false, {}, {}))

        val dropping = object : BridgeDebugNodeLauncher.Executions {
            override fun execute(start: Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener) = 9
            override fun isRegistered(id: Int) = false
            override fun stop(id: Int) = false
        }
        assertEquals(DebugNodeOutcome(false, errorMessage = BridgeDebugNodeLauncher.MESSAGE_NOT_STARTED), launcher(dropping).run(DebugBrokerProgram.Text("1", null), false, {}, {}))
    }

    private fun awaitCondition(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("$what: not within 5 s")
            Thread.sleep(10)
        }
    }

    private fun nodeProject(name: String, main: String, source: String, timeoutMs: Long? = null): File {
        val root = folder.newFolder(name)
        val node = timeoutMs?.let { ",\"node\":{\"timeoutMs\":$it}" }.orEmpty()
        File(root, "project.json").writeText("{\"type\":\"node\",\"main\":\"$main\"$node}")
        File(root, main).writeText(source)
        return root
    }

}
