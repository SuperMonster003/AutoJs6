package org.autojs.autojs.ui.settings

import org.autojs.autojs.core.plugin.terminal.ThreeShellTerminalOfficialPlugin
import org.autojs.plugin.terminal.api.TerminalActions
import org.junit.Assert.assertEquals
import org.junit.Test

class PluginSettingsPolicyTest {

    @Test
    fun availabilityUsesOneDeterministicRecoveryPath() {
        assertState(PluginSettingsAvailability.INSTALL_REQUIRED, installed = false)
        assertState(
            PluginSettingsAvailability.APPLICATION_ENABLE_REQUIRED,
            applicationEnabled = false,
        )
        assertState(PluginSettingsAvailability.PLUGIN_ENABLE_REQUIRED, pluginEnabled = false)
        assertState(PluginSettingsAvailability.UPDATE_REQUIRED, official = false)
        assertState(
            PluginSettingsAvailability.UPDATE_REQUIRED,
            settingsEntryAvailable = false,
        )
        assertState(PluginSettingsAvailability.AVAILABLE)
    }

    @Test
    fun officialTargetsFollowTheirPluginContracts() {
        // The AI provider and mail entries left the developer options (2026-11-05); the Plugin Center "settings"
        // button of the terminal plugin is the remaining user of the launcher.
        // zh-CN: AI 服务与邮件入口已从开发者选项移除 (2026-11-05); 终端插件在插件中心的 "设置" 按钮是启动器余下的使用方.
        val terminal = TerminalPluginSettingsLauncher.target
        assertEquals(ThreeShellTerminalOfficialPlugin.PACKAGE_NAME, terminal.packageName)
        assertEquals("org.autojs.plugin.TERMINAL_SETTINGS", TerminalActions.OPEN_SETTINGS)
        assertEquals(TerminalActions.OPEN_SETTINGS, terminal.action)
        assertEquals(TerminalActions.PLUGIN_PERMISSION, terminal.permission)
    }

    private fun assertState(
        expected: PluginSettingsAvailability,
        installed: Boolean = true,
        applicationEnabled: Boolean = true,
        pluginEnabled: Boolean = true,
        official: Boolean = true,
        settingsEntryAvailable: Boolean = true,
    ) {
        assertEquals(
            expected,
            PluginSettingsPolicy.availability(
                PluginSettingsFacts(
                    installed = installed,
                    applicationEnabled = applicationEnabled,
                    pluginEnabled = pluginEnabled,
                    official = official,
                    settingsEntryAvailable = settingsEntryAvailable,
                ),
            ),
        )
    }
}
