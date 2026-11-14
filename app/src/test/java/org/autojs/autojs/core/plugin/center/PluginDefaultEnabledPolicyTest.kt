package org.autojs.autojs.core.plugin.center

import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import org.autojs.plugin.mcp.server.api.McpServerIds
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentIds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginDefaultEnabledPolicyTest {

    private val officialSignerEngines = listOf("three-stove-agent", " THREE-STOVE-AGENT ", McpServerIds.ENGINE, " MCP-SERVER ", "yolo", " YOLO ")

    @Test
    fun theAgentMcpServerAndYoloAreEnabledByDefaultOnlyWithTheOfficialSigner() {
        for (engine in officialSignerEngines) {
            for (state in PluginAuthorizedState.entries) {
                assertTrue("$engine $state", PluginDefaultEnabledPolicy.isEnabledByDefault(engine, state) == (state == PluginAuthorizedState.OFFICIAL))
            }
        }
    }

    @Test
    fun withoutAKnownSignerTheyStayDisabled() {
        for (engine in officialSignerEngines) {
            assertFalse(engine, PluginDefaultEnabledPolicy.isEnabledByDefault(engine))
        }
    }

    @Test
    fun theDebugAdapterIsNeverEnabledByDefaultOrAfterAnInstallation() {
        // 3-Probe Debugger T15: the user turns it on in Plugin Center, whatever the signer.
        // zh-CN: 3-Probe Debugger T15: 无论签名如何, 都由用户在插件中心自己开启.
        for (engine in listOf(DebugAdapterIds.ENGINE, " DEBUG-ADAPTER ")) {
            assertFalse(engine, PluginDefaultEnabledPolicy.isEnabledByDefault(engine))
            for (state in PluginAuthorizedState.entries) {
                assertFalse("$engine $state", PluginDefaultEnabledPolicy.isEnabledByDefault(engine, state))
                assertFalse("$engine $state", PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(engine, state))
            }
        }
    }

    @Test
    fun existingAndUnknownEnginesKeepLegacyDefault() {
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault("paddle-ocr"))
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(null))
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault("paddle-ocr", PluginAuthorizedState.REQUIRED))
    }

    @Test
    fun officialSignerAutoEnablesEveryEngineAfterInstall() {
        for (engine in officialSignerEngines + listOf("paddle-ocr", null)) {
            assertTrue("$engine", PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(engine, PluginAuthorizedState.OFFICIAL))
        }
    }

    @Test
    fun otherSignersKeepTheOfficialSignerEnginesDisabledAfterInstall() {
        val nonOfficial = listOf(PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED, PluginAuthorizedState.REQUIRED)
        for (state in nonOfficial) {
            for (engine in officialSignerEngines) {
                assertFalse("$engine $state", PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(engine, state))
            }
        }
    }

    @Test
    fun legacyEnginesAutoEnableForEveryAuthorizedSigner() {
        val authorized = listOf(PluginAuthorizedState.OFFICIAL, PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED)
        for (state in authorized) {
            assertTrue(state.name, PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall("paddle-ocr", state))
            assertTrue(state.name, PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(null, state))
        }
        assertFalse(PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall("paddle-ocr", PluginAuthorizedState.REQUIRED))
        assertFalse(PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(null, PluginAuthorizedState.REQUIRED))
    }

    @Test
    fun aFreshInstallationByAnAuthorizedSignerForgetsAnEarlierOff() {
        val packageName = "io.github.supermonster003.autojs6.plugin.java.libraries"
        for (state in listOf(PluginAuthorizedState.OFFICIAL, PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED)) {
            assertTrue(state.name, PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall(packageName, state, needsAlignmentWarning = false))
            // Wherever the default is on after that, the automatic enable after an installation switches the plugin on too.
            for (engine in officialSignerEngines + listOf("java-libraries", null)) {
                if (PluginDefaultEnabledPolicy.isEnabledByDefault(engine, state)) {
                    assertTrue("$engine $state", PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(engine, state))
                }
            }
        }
    }

    @Test
    fun anUnknownSignerTheAgentAndAnAlignmentWarningKeepTheEarlierSwitch() {
        val packageName = "io.github.supermonster003.autojs6.plugin.java.libraries"
        assertFalse(PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall(packageName, PluginAuthorizedState.REQUIRED, needsAlignmentWarning = false))
        assertFalse(PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall(packageName, null, needsAlignmentWarning = false))
        assertFalse(PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall(packageName, PluginAuthorizedState.OFFICIAL, needsAlignmentWarning = true))
        assertFalse(
            PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall(
                ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME, PluginAuthorizedState.OFFICIAL, needsAlignmentWarning = false,
            ),
        )
    }
}
