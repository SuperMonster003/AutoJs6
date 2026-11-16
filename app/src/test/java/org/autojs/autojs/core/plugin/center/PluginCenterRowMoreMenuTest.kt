package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginCenterRowMoreMenu.Entry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * plugin-center P8.4 (T25, appendix A Q49 A): the "More" menu of a row lists Settings (an installed plugin with a settings
 * page), Details and Uninstall (an installed plugin) in this order, Details only for a plugin that is not installed, and
 * each item runs its row callback.
 * zh-CN: plugin-center P8.4 (T25, 附录 A Q49 A): 行的 "更多" 菜单按顺序列出 设置 (有设置页的已安装插件), 详情与卸载 (已安装插件),
 * 未安装的插件只有 详情, 每一项执行其行回调.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class PluginCenterRowMoreMenuTest {

    private val notInstalled = PluginCenterItem(
        title = "Fixture", packageName = "org.example.fixture", versionName = "2.0.0", isInstalled = false,
        installableApkUrl = "https://example.com/fixture.apk",
    )
    private val installed = notInstalled.copy(isInstalled = true, installableApkUrl = null)
    private val withSettings = installed.copy(settings = PluginCenterItemSettings())

    @Test
    fun theItemsFollowTheKindOfRow() {
        assertEquals(listOf(Entry.DETAILS), PluginCenterRowMoreMenu.entriesOf(notInstalled))
        assertEquals("No settings item for a plugin without a settings page", listOf(Entry.DETAILS, Entry.UNINSTALL), PluginCenterRowMoreMenu.entriesOf(installed))
        assertEquals(listOf(Entry.SETTINGS, Entry.DETAILS, Entry.UNINSTALL), PluginCenterRowMoreMenu.entriesOf(withSettings))
        assertEquals("A plugin that is not installed has no settings item", listOf(Entry.DETAILS), PluginCenterRowMoreMenu.entriesOf(notInstalled.copy(settings = PluginCenterItemSettings())))
    }

    @Test
    fun eachItemRunsItsRowCallback() {
        val calls = mutableListOf<String>()
        val listener = object : PluginCenterItemAdapter.Listener {
            override fun onInstall(item: PluginCenterItem) { calls += "install" }
            override fun onToggleEnable(item: PluginCenterItem, enabled: Boolean) { calls += "toggle" }
            override fun onUninstall(item: PluginCenterItem) { calls += "uninstall" }
            override fun onDetails(item: PluginCenterItem) { calls += "details" }
            override fun onUpdate(item: PluginCenterItem) { calls += "update" }
            override fun onSettings(item: PluginCenterItem) { calls += "settings" }
        }
        Entry.entries.forEach { PluginCenterRowMoreMenu.dispatch(it, withSettings, listener) }
        assertEquals(listOf("settings", "details", "uninstall"), calls)
        assertEquals("The menu items have distinct ids", Entry.entries.size, Entry.entries.map { it.menuItemId }.toSet().size)
    }
}
