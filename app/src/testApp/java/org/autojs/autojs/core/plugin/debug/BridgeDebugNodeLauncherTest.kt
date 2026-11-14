package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.engine.NodeInspectorLaunchInfo
import org.autojs.autojs.engine.NodePluginScriptRequest
import org.autojs.autojs.engine.NodePluginScriptResult
import org.autojs.autojs.engine.NodeRuntimeErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * The real Node.js debug launcher over a fake bridge (3-Probe P2.6, T92; Q52 A, Q67 A).
 * zh-CN: 基于假桥接的真实 Node.js 调试启动器 (3-Probe P2.6, T92; Q52 A, Q67 A).
 */
class BridgeDebugNodeLauncherTest {

    @get:Rule
    val folder = TemporaryFolder()

    private class FakeRuntime(
        private val info: ((String) -> NodeInspectorLaunchInfo)? = null,
        private val result: (NodePluginScriptRequest) -> NodePluginScriptResult = { result(it, true, exitCode = 0) },
    ) : BridgeDebugNodeLauncher.Runtime {
        val requests = mutableListOf<NodePluginScriptRequest>()
        val cancelled = mutableListOf<String>()

        override fun run(request: NodePluginScriptRequest, onInspector: (NodeInspectorLaunchInfo) -> Unit): NodePluginScriptResult {
            requests += request
            info?.let { onInspector(it(request.executionId!!)) }
            return result(request)
        }

        override fun cancel(executionId: String): Boolean {
            cancelled += executionId
            return true
        }
    }

    private fun launcher(runtime: FakeRuntime = FakeRuntime()) = BridgeDebugNodeLauncher({ folder.root }, runtime)

    @Test
    fun aFileLaunchCarriesTheDebugLaunchAndNoScriptTimeout() {
        val dir = folder.newFolder("scripts")
        val file = File(dir, "main.js").apply { writeText("#!/usr/bin/env node\nconsole.log(1)\n") }
        val request = launcher().requestOf(DebugBrokerProgram.File(file.path), stopOnEntry = true)
        assertTrue(request.executionId!!.startsWith(BridgeDebugNodeLauncher.EXECUTION_PREFIX))
        assertEquals(BridgeDebugNodeLauncher.NO_TIMEOUT_MS, request.timeoutMs)
        assertEquals(0, request.inspectorDebugLaunch!!.port)
        assertTrue(request.inspectorDebugLaunch!!.breakOnStart)
        assertEquals(file.canonicalPath, request.sourceName)
        assertEquals("//!/usr/bin/env node\nconsole.log(1)\n", request.source)
        assertEquals(dir.canonicalPath, request.workingDirectory)
        assertEquals(dir.canonicalPath, request.sandboxRoot)
        assertFalse(launcher().requestOf(DebugBrokerProgram.File(file.path), stopOnEntry = false).inspectorDebugLaunch!!.breakOnStart)
    }

    @Test
    fun aFileInsideANodeProjectResolvesFromTheProjectRoot() {
        val root = nodeProject("app", "index.js", "module.exports = 1\n")
        val lib = File(root, "lib").apply { mkdirs() }
        val file = File(lib, "x.js").apply { writeText("require('../index.js')\n") }
        val request = launcher().requestOf(DebugBrokerProgram.File(file.path), stopOnEntry = false)
        assertEquals(root.canonicalPath, request.workingDirectory)
        assertEquals(root.canonicalPath, request.sandboxRoot)
        assertEquals(root.canonicalFile, BridgeDebugNodeLauncher.projectRootOf(lib.canonicalFile))
    }

    @Test
    fun aTextLaunchRunsInTheScratchDirectory() {
        val named = launcher().requestOf(DebugBrokerProgram.Text("\uFEFF#!x\nlet a = 1\n", "probe.mjs"), stopOnEntry = false)
        assertEquals("probe.mjs", named.sourceName)
        assertEquals("\uFEFF//!x\nlet a = 1\n", named.source)
        assertEquals(folder.root.canonicalPath, named.workingDirectory)
        assertEquals(BridgeDebugNodeLauncher.DEFAULT_TEXT_NAME, launcher().requestOf(DebugBrokerProgram.Text("1", "a/b.js"), false).sourceName)
        assertEquals(BridgeDebugNodeLauncher.DEFAULT_TEXT_NAME, launcher().requestOf(DebugBrokerProgram.Text("1", null), false).sourceName)
    }

    @Test
    fun aProjectLaunchStartsTheEntryWithoutTheProjectTimeout() {
        val root = nodeProject("proj", "main.js", "console.log('entry')\n", timeoutMs = 5_000)
        val request = launcher().requestOf(DebugBrokerProgram.Project(root.path), stopOnEntry = true)
        assertTrue(request.source.contains("console.log('entry')"))
        assertEquals(BridgeDebugNodeLauncher.NO_TIMEOUT_MS, request.timeoutMs)
        assertTrue(request.inspectorDebugLaunch!!.breakOnStart)
    }

    @Test
    fun badProgramsFailBeforeThePluginIsCalled() {
        val runtime = FakeRuntime()
        val ts = File(folder.newFolder("ts"), "main.ts").apply { writeText("let a: number = 1\n") }
        val plainDir = folder.newFolder("plain")
        val cases = listOf(
            DebugBrokerProgram.File(File(folder.root, "missing.js").path) to "no such Node.js script",
            DebugBrokerProgram.File(ts.path) to BridgeDebugNodeLauncher.MESSAGE_TYPESCRIPT,
            DebugBrokerProgram.Project(plainDir.path) to "not a Node.js project",
            DebugBrokerProgram.Project(File(folder.root, "none").path) to "no such Node.js project",
        )
        for ((program, message) in cases) {
            var started: String? = null
            val outcome = launcher(runtime).run(program, false, { started = it }, { throw AssertionError("no waiting") })
            assertFalse(outcome.ok)
            assertNull(outcome.errorCode)
            assertTrue(outcome.errorMessage, outcome.errorMessage!!.startsWith(message))
            assertNull(started)
            assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, DebugNodeLaunchErrors.failureOf(outcome).code)
        }
        assertTrue(runtime.requests.isEmpty())
    }

    @Test
    fun aLaunchReportsItsIdThenTheInspectorThenTheEnd() {
        val runtime = FakeRuntime(
            info = { id -> NodeInspectorLaunchInfo(id, "127.0.0.1", 40123, "ws://127.0.0.1:40123/abc", "/data/user/0/x/w", 30_000, "fail") },
            result = { result(it, true, exitCode = 0) },
        )
        val file = File(folder.newFolder("ok"), "main.js").apply { writeText("debugger\n") }
        val order = mutableListOf<String>()
        var waiting: DebugNodeWaiting? = null
        val outcome = launcher(runtime).run(DebugBrokerProgram.File(file.path), true, { order += "started:$it" }, { order += "waiting"; waiting = it })
        val id = runtime.requests.single().executionId!!
        assertEquals(listOf("started:$id", "waiting"), order)
        assertEquals(DebugNodeWaiting(id, "127.0.0.1", 40123, "ws://127.0.0.1:40123/abc", "/data/user/0/x/w", 30_000, "fail"), waiting)
        assertEquals(DebugNodeOutcome(true, null, null, 0), outcome)
    }

    @Test
    fun anOldPluginAnswersEngineUnavailableTooOld() {
        val runtime = FakeRuntime(result = { result(it, false, NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED, "outdated", errorName = "NodeRuntimePluginUnavailableException") })
        val outcome = launcher(runtime).run(DebugBrokerProgram.Text("1", null), false, {}, { throw AssertionError("no waiting") })
        assertEquals(DebugNodeOutcome(false, NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED, "outdated", 1), outcome)
        val failure = DebugNodeLaunchErrors.failureOf(outcome)
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, failure.code)
        assertTrue(failure.message.startsWith(DebugNodeLaunchErrors.MESSAGE_TOO_OLD))
    }

    @Test
    fun theErrorNameStandsInForAMissingMessageAndCancelGoesToTheBridge() {
        val runtime = FakeRuntime(result = { result(it, false, "ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED", null, errorName = "Error") })
        val launcher = launcher(runtime)
        assertEquals("Error", launcher.run(DebugBrokerProgram.Text("1", null), false, {}, {}).errorMessage)
        assertTrue(launcher.cancel("probe-debug-1"))
        assertEquals(listOf("probe-debug-1"), runtime.cancelled)
    }

    private fun nodeProject(name: String, main: String, source: String, timeoutMs: Long? = null): File {
        val root = folder.newFolder(name)
        val node = timeoutMs?.let { ",\"node\":{\"timeoutMs\":$it}" }.orEmpty()
        File(root, "project.json").writeText("{\"type\":\"node\",\"main\":\"$main\"$node}")
        File(root, main).writeText(source)
        return root
    }

    private companion object {
        fun result(
            request: NodePluginScriptRequest,
            succeeded: Boolean,
            errorCode: String? = null,
            errorMessage: String? = null,
            errorName: String? = null,
            exitCode: Int? = if (succeeded) 0 else 1,
        ) = NodePluginScriptResult(
            succeeded = succeeded,
            exitCode = exitCode,
            resultText = null,
            stdout = "",
            stderr = "",
            errorName = errorName,
            errorMessage = errorMessage,
            errorStack = null,
            elapsedMs = 1,
            processName = "node",
            pid = 1,
            sourceName = request.sourceName,
            nativeValues = emptyMap(),
            errorCode = errorCode,
        )
    }
}
