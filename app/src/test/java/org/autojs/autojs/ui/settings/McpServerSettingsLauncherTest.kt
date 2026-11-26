package org.autojs.autojs.ui.settings

import org.autojs.autojs.core.plugin.center.PluginAuthorizedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MCP Server issue #3 (issues P20): the settings entry must follow the same default as the drawer switch, so an
 * official MCP Server that the user never toggled in Plugin Center opens the plugin's own settings page.
 * zh-CN: MCP Server issue #3 (issues P20): 设置入口须与抽屉开关使用同一默认值, 用户从未在插件中心切换过的官方 MCP Server
 * 打开插件自己的设置页.
 */
class McpServerSettingsLauncherTest {

    @Test
    fun officialPluginWithoutRecordOpensPluginSettings() {
        val defaults = mutableListOf<Boolean>()
        val opens = McpServerSettingsLauncher.opensPluginSettings(PluginAuthorizedState.OFFICIAL) { default ->
            defaults += default
            default
        }
        assertTrue(opens)
        assertEquals(listOf(true), defaults)
    }

    @Test
    fun savedOffSwitchOpensGenericPage() {
        assertFalse(McpServerSettingsLauncher.opensPluginSettings(PluginAuthorizedState.OFFICIAL) { false })
    }

    @Test
    fun nonOfficialSignerNeedsAnExplicitRecord() {
        for (state in listOf(PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED)) {
            assertFalse(state.name, McpServerSettingsLauncher.opensPluginSettings(state) { default -> default })
            assertTrue(state.name, McpServerSettingsLauncher.opensPluginSettings(state) { true })
        }
    }

    @Test
    fun unauthorizedOrUnknownSignerOpensGenericPage() {
        var asked = false
        for (state in listOf(PluginAuthorizedState.REQUIRED, null)) {
            assertFalse(state.toString(), McpServerSettingsLauncher.opensPluginSettings(state) { asked = true; true })
        }
        assertFalse(asked)
    }
}
