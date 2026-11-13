package org.autojs.autojs.engine

import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Debug launch of Node.js scripts on the host side (3-Probe P2.6).
 * zh-CN: 宿主侧的 Node.js 脚本调试启动 (3-Probe P2.6).
 */
class NodeJsRuntimePluginDebugLaunchTest {

    @Test
    fun debugLaunchDefaultsPickAFreePortAndFailAfterThirtySeconds() {
        val launch = NodeInspectorDebugLaunch()

        assertEquals(0, launch.port)
        assertEquals(30_000L, launch.waitForFrontendTimeoutMs)
        assertEquals(NodeJsRuntimeContract.INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL, launch.waitTimeoutAction)
        assertFalse(launch.breakOnStart)
    }

    @Test
    fun debugLaunchRejectsValuesThePluginCannotHonor() {
        assertThrows(IllegalArgumentException::class.java) { NodeInspectorDebugLaunch(port = -1) }
        assertThrows(IllegalArgumentException::class.java) { NodeInspectorDebugLaunch(port = 65_536) }
        assertThrows(IllegalArgumentException::class.java) { NodeInspectorDebugLaunch(waitForFrontendTimeoutMs = 0L) }
        assertThrows(IllegalArgumentException::class.java) {
            NodeInspectorDebugLaunch(
                waitForFrontendTimeoutMs = NodeJsRuntimeContract.MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS + 1,
            )
        }
        assertThrows(IllegalArgumentException::class.java) { NodeInspectorDebugLaunch(waitTimeoutAction = "retry") }

        val longest = NodeInspectorDebugLaunch(
            port = 9229,
            waitForFrontendTimeoutMs = NodeJsRuntimeContract.MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS,
            waitTimeoutAction = NodeJsRuntimeContract.INSPECTOR_WAIT_TIMEOUT_ACTION_CONTINUE,
            breakOnStart = true,
        )
        assertEquals(600_000L, longest.waitForFrontendTimeoutMs)
    }

    @Test
    fun onlyDebugLaunchesRequireTheDebugLaunchCapability() {
        val plain = NodePluginScriptRequest(source = "console.log(1)", sourceName = "main.js")
        val debug = plain.copy(inspectorDebugLaunch = NodeInspectorDebugLaunch())

        with(NodeJsRuntimePluginBridge) {
            assertEquals(emptySet<String>(), plain.requiredPluginCapabilities())
            assertEquals(
                setOf(NodeJsRuntimeContract.CAPABILITY_INSPECTOR_DEBUG_LAUNCH),
                debug.requiredPluginCapabilities(),
            )
        }
    }

    @Test
    fun oldPluginsThatDoNotDeclareDebugLaunchAreDetected() {
        val required = setOf(NodeJsRuntimeContract.CAPABILITY_INSPECTOR_DEBUG_LAUNCH)
        val oldPlugin = arrayOf(
            NodeJsRuntimeContract.CAPABILITY_SYNC_SCRIPT_EXECUTION,
            NodeJsRuntimeContract.CAPABILITY_ASYNC_SCRIPT_EXECUTION,
        )

        assertEquals(required, NodeRuntimePluginCapabilityException.missingCapabilities(oldPlugin, required))
        assertEquals(required, NodeRuntimePluginCapabilityException.missingCapabilities(null, required))
        assertEquals(
            emptySet<String>(),
            NodeRuntimePluginCapabilityException.missingCapabilities(
                oldPlugin + NodeJsRuntimeContract.CAPABILITY_INSPECTOR_DEBUG_LAUNCH,
                required,
            ),
        )
        assertEquals(emptySet<String>(), NodeRuntimePluginCapabilityException.missingCapabilities(null, emptySet()))
    }

    @Test
    fun missingDebugLaunchCapabilityIsAnExplicitNonFallbackFailure() {
        val error = NodeRuntimePluginCapabilityException(
            message = "Node.js runtime plugin does not declare required capabilities: inspectorDebugLaunch",
            missingCapabilities = setOf(NodeJsRuntimeContract.CAPABILITY_INSPECTOR_DEBUG_LAUNCH),
            candidate = null,
            diagnostics = null,
        )

        val classification = NodeJsRuntimePluginBridge.classifyPluginFailure(error)

        assertEquals("capability", classification.failureKind)
        assertEquals(NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED, classification.errorCode)
        assertEquals("ERR_AUTOJS6_NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED", classification.errorCode)
        assertFalse(classification.fallbackSafe)
    }

    @Test
    fun otherMissingCapabilitiesAreReportedAsAContractMismatch() {
        val error = NodeRuntimePluginCapabilityException(
            message = "Node.js runtime plugin does not declare required capabilities: someFutureFeature",
            missingCapabilities = setOf("someFutureFeature"),
            candidate = null,
            diagnostics = null,
        )

        val classification = NodeJsRuntimePluginBridge.classifyPluginFailure(error)

        assertEquals("capability", classification.failureKind)
        assertEquals(NodeRuntimeErrorCodes.NODE_PLUGIN_CONTRACT_MISMATCH, classification.errorCode)
        assertFalse(classification.fallbackSafe)
    }

    @Test
    fun inspectorWaitTimeoutCodeMatchesTheContract() {
        assertEquals(NodeJsRuntimeContract.ERROR_INSPECTOR_WAIT_TIMEOUT, NodeRuntimeErrorCodes.NODE_INSPECTOR_WAIT_TIMEOUT)
    }

    @Test
    fun theOutdatedPluginMessageExistsInEveryLanguageWithAsciiPunctuation() {
        val texts = LANGUAGES.associateWith { dir ->
            Regex("<string name=\"$MESSAGE\">(.*?)</string>").find(File(RES, "$dir/strings.xml").readText())?.groupValues?.get(1)
        }
        val problems = texts.mapNotNull { (dir, text) ->
            when {
                text.isNullOrBlank() -> "$dir: $MESSAGE is missing"
                text.any { it in FULL_WIDTH_PUNCTUATION } -> "$dir: $MESSAGE uses full-width punctuation"
                "AutoJs6 Node.js Runtime" !in text -> "$dir: $MESSAGE does not name the plugin"
                dir == "values-en" && text != texts["values"] -> "$dir: $MESSAGE differs from the default resource"
                else -> null
            }
        }
        assertTrue(problems.joinToString(System.lineSeparator()), problems.isEmpty())
    }

    @Test
    fun debugLaunchResultAttachesOverCdpWithTheNodeEngine() {
        val inspector = NodeInspectorLaunchInfo(
            executionId = "execution-1",
            host = "127.0.0.1",
            port = 40_123,
            entryUrl = "file:///data/data/org.autojs.autojs6/cache/node-plugin-workspaces/w/sandbox/main.js",
            remoteRoot = "/data/data/org.autojs.autojs6/cache/node-plugin-workspaces/w/sandbox",
            waitForFrontendTimeoutMs = 30_000L,
            waitTimeoutAction = NodeJsRuntimeContract.INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL,
        )

        val result = NodeDebugLaunchResult(relayPort = 8348, inspector = inspector)

        assertEquals("node", result.engine)
        assertEquals("cdp", result.protocol)
        assertEquals(8348, result.relayPort)
        assertTrue(result.inspector.entryUrl!!.startsWith("file://" + result.inspector.remoteRoot))
    }

    private companion object {
        val RES = File("src/main/res")
        const val MESSAGE = "error_node_runtime_plugin_debug_launch_unsupported"
        val LANGUAGES = listOf(
            "values", "values-en", "values-ar", "values-es", "values-fr", "values-ja", "values-ko", "values-ru",
            "values-zh", "values-zh-rHK", "values-zh-rTW",
        )

        /** Full-width comma, full stop, colon, semicolon, marks, brackets, quotes, enumeration comma and the Arabic comma. */
        val FULL_WIDTH_PUNCTUATION = listOf(
            0xFF0C, 0x3002, 0xFF1A, 0xFF1B, 0xFF01, 0xFF1F, 0xFF08, 0xFF09, 0x201C, 0x201D, 0x2018, 0x2019, 0x3001, 0x060C,
        ).map { it.toChar() }.toSet()
    }
}
