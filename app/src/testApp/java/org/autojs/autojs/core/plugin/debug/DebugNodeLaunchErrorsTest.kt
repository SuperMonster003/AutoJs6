package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.engine.NodeRuntimeErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * How Node.js debug launch failures answer `target.launch` (3-Probe P2.6, T92; Q67 A).
 * zh-CN: Node.js 调试启动失败时 `target.launch` 的应答 (3-Probe P2.6, T92; Q67 A).
 */
class DebugNodeLaunchErrorsTest {

    private fun failure(code: String?, message: String? = null) = DebugNodeLaunchErrors.failureOf(DebugNodeOutcome(false, code, message))

    @Test
    fun anOldPluginIsEngineUnavailable() {
        val f = failure(NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED, "unknown action")
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, f.code)
        assertTrue(f.message.startsWith(DebugNodeLaunchErrors.MESSAGE_TOO_OLD))
        assertTrue(f.message.endsWith("(${NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED})"))
    }

    @Test
    fun missingRuntimesAreEngineUnavailable() {
        for (code in DebugNodeLaunchErrors.ENGINE_UNAVAILABLE_CODES) {
            assertEquals(code, C.DEBUG_ERROR_ENGINE_UNAVAILABLE, failure(code).code)
        }
        assertEquals("Node.js is off ($NODE_DISABLED)", failure(NODE_DISABLED, "Node.js is off").message)
        assertEquals(NODE_DISABLED, failure(NODE_DISABLED).message)
    }

    @Test
    fun anInspectorThatCannotListenIsLaunchFailed() {
        val f = failure("ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED", "EADDRINUSE")
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, f.code)
        assertEquals("${DebugNodeLaunchErrors.MESSAGE_INSPECTOR_OPEN_FAILED}: EADDRINUSE (ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED)", f.message)
    }

    @Test
    fun otherEndingsAreLaunchFailed() {
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, failure(NodeRuntimeErrorCodes.NODE_INSPECTOR_WAIT_TIMEOUT).code)
        assertEquals(DebugNodeLaunchErrors.MESSAGE_ENDED_EARLY, DebugNodeLaunchErrors.failureOf(DebugNodeOutcome(true, exitCode = 0)).message)
        val f = failure("ERR_SOMETHING", "it says ERR_SOMETHING already")
        assertEquals("it says ERR_SOMETHING already", f.message)
    }

    private companion object {
        const val NODE_DISABLED = NodeRuntimeErrorCodes.NODE_DISABLED
    }

}
