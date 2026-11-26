package org.autojs.autojs.core.plugin.center.selection

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.AUTO_CHECK_OFF
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.AUTO_CHECK_ON
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.DISABLE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.ENABLE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.HIDE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.HIDE_LAUNCHER_ICON
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.INSTALL
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.SHOW_LAUNCHER_ICON
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.UNINSTALL
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.UPDATE
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * plugin-center P25 (Q212): each batch action applies only to the selected plugins it fits and skips those already in the
 * target state; the per-plugin update check is not offered while the global switch is off.
 * zh-CN: plugin-center P25 (Q212): 每项批量操作只适用于所选插件中合适的那些, 跳过已处于目标状态的插件; 全局开关关闭时不提供单个插件的更新检查.
 */
class PluginCenterBatchActionsTest {

    private class Facts(
        val updates: Set<String> = emptySet(),
        val installable: Set<String> = emptySet(),
        val launcherEntries: Set<String> = emptySet(),
        val launcherShown: Set<String> = emptySet(),
        override val isAutoCheckEnabledGlobally: Boolean = true,
        val autoCheckOff: Set<String> = emptySet(),
    ) : PluginCenterBatchFacts {
        override fun hasUpdate(item: PluginCenterItem) = item.title in updates
        override fun canInstall(item: PluginCenterItem) = item.title in installable
        override fun hasLauncherEntry(item: PluginCenterItem) = item.title in launcherEntries
        override fun isLauncherIconShown(item: PluginCenterItem) = item.title in launcherShown
        override fun isAutoCheckEnabled(item: PluginCenterItem) = item.title !in autoCheckOff
    }

    private fun item(name: String, installed: Boolean = true, enabled: Boolean = true) =
        PluginCenterItem(title = name, packageName = "org.example.$name", versionName = "1.0", isInstalled = installed, isEnabled = enabled)

    private val on = item("on")
    private val off = item("off", enabled = false)
    private val absent = item("absent", installed = false, enabled = false)
    private val absentNoRelease = item("absentNoRelease", installed = false, enabled = false)
    private val selected = listOf(on, off, absent, absentNoRelease)

    private fun names(action: PluginCenterBatchAction, facts: PluginCenterBatchFacts) =
        PluginCenterBatchActions.applicable(action, selected, facts).map { it.title }

    @Test
    fun enablingAndDisablingSkipThePluginsAlreadySoAndTheUninstalled() {
        val facts = Facts()
        assertEquals(listOf("off"), names(ENABLE, facts))
        assertEquals(listOf("on"), names(DISABLE, facts))
        assertEquals(listOf("on", "off"), names(UNINSTALL, facts))
        assertEquals(listOf("on", "off"), names(HIDE, facts))
    }

    @Test
    fun updatingTakesTheUpdatesAndInstallingTheReleases() {
        val facts = Facts(updates = setOf("off", "absent"), installable = setOf("absent", "on"))
        assertEquals("Only installed plugins update", listOf("off"), names(UPDATE, facts))
        assertEquals("Only plugins not installed install", listOf("absent"), names(INSTALL, facts))
    }

    @Test
    fun launcherIconsNeedAnEntryAndAnotherState() {
        val facts = Facts(launcherEntries = setOf("on", "off", "absent"), launcherShown = setOf("on", "absent"))
        assertEquals(listOf("off"), names(SHOW_LAUNCHER_ICON, facts))
        assertEquals(listOf("on"), names(HIDE_LAUNCHER_ICON, facts))
    }

    @Test
    fun theUpdateCheckFollowsTheGlobalSwitch() {
        assertEquals(listOf("off"), names(AUTO_CHECK_ON, Facts(autoCheckOff = setOf("off", "absent"))))
        assertEquals(listOf("on"), names(AUTO_CHECK_OFF, Facts(autoCheckOff = setOf("off"))))
        val globallyOff = Facts(isAutoCheckEnabledGlobally = false, autoCheckOff = setOf("off"))
        assertEquals(emptyList<String>(), names(AUTO_CHECK_ON, globallyOff))
        assertEquals(emptyList<String>(), names(AUTO_CHECK_OFF, globallyOff))
    }
}
