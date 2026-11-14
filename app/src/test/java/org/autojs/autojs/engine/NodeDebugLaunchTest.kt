package org.autojs.autojs.engine

import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The debug launch the Node.js plugin engine applies to the request of a normal run (3-Probe P2.6, Q79 B; Q52 A).
 * zh-CN: Node.js 插件引擎套用到普通运行请求上的调试启动 (3-Probe P2.6, Q79 B; Q52 A).
 */
class NodeDebugLaunchTest {

    private val inspector = NodeInspectorDebugLaunch(port = 0, breakOnStart = true)

    @Test
    fun theRequestOfANormalRunBecomesTheDebugLaunch() {
        val launch = NodeDebugLaunch("probe-debug-1", inspector, {}, {})
        val normal = NodePluginScriptRequest(
            source = "console.log(1)\n",
            sourceName = "/sdcard/Scripts/proj/main.js",
            sourceLineOffset = 2,
            workingDirectory = "/sdcard/Scripts/proj",
            sandboxRoot = "/sdcard/Scripts/proj",
            executionId = "node-123",
            timeoutMs = 5_000,
            moduleSources = mapOf("lib/a.js" to "1"),
            idleExitMs = 30_000,
        )
        val request = launch.requestOf(normal)
        assertEquals("probe-debug-1", request.executionId)
        assertEquals(NodeDebugLaunch.NO_TIMEOUT_MS, request.timeoutMs)
        assertEquals(0L, request.idleExitMs)
        assertEquals(inspector, request.inspectorDebugLaunch)
        // Everything else stays as the normal run built it. zh-CN: 其余字段保持普通运行构造的样子.
        assertEquals(normal.copy(executionId = "probe-debug-1", timeoutMs = 0L, idleExitMs = 0L, inspectorDebugLaunch = inspector), request)
    }

    @Test
    fun aStoppedLaunchNeverReachesTheRuntime() {
        val launch = NodeDebugLaunch("probe-debug-2", inspector, {}, {})
        launch.checkNotStopped()
        assertFalse(launch.isStopRequested)
        launch.requestStop()
        assertTrue(launch.isStopRequested)
        try {
            launch.checkNotStopped()
            fail("a stopped launch must not start")
        } catch (_: ScriptInterruptedException) {
            // Expected. zh-CN: 符合预期.
        }
    }

    @Test
    fun theInspectorWaitingGoesToTheBrokerUnlessTheLaunchWasStopped() {
        val info = NodeInspectorLaunchInfo("probe-debug-3", "127.0.0.1", 40123, null, null, 30_000, "fail")
        var forwarded: NodeInspectorLaunchInfo? = null
        val cancelled = ArrayList<String>()
        val launch = NodeDebugLaunch("probe-debug-3", inspector, { forwarded = it }, {})
        launch.inspectorWaiting(info) { cancelled += it; true }
        assertEquals(info, forwarded)
        assertTrue(cancelled.isEmpty())

        forwarded = null
        launch.requestStop()
        launch.inspectorWaiting(info) { cancelled += it; true }
        assertNull(forwarded)
        assertEquals(listOf("probe-debug-3"), cancelled)
    }

}
