package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.plugin.xlsx.api.XlsxIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3-Tally Sheet is listed by the install wizard under "File manager" and enabled by default
 * (plugin roadmap 5.5 and D21).
 * zh-CN: 3-Tally Sheet 在安装向导的 "文件管理器" 分类中列出, 默认启用 (插件路线图 5.5 节与 D21).
 */
class PluginCenterTallySheetRegistrationTest {

    @Test
    fun thePluginIsEnabledByDefault() {
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(XlsxIds.ENGINE))
    }

    @Test
    fun theInstallWizardListsThePluginUnderFileManager() {
        val entry = PluginInstallWizardCatalog.find(XlsxIds.DEFAULT_PACKAGE_NAME)
        assertEquals(PluginInstallWizardCategory.FILE_MANAGER, entry?.category)
        assertEquals("Three Tally Sheet", entry?.fallbackTitle)
        assertFalse(entry?.inStandard == true)
        assertFalse(entry?.inMinimal == true)
    }

    @Test
    fun theWizardRowAppearsOnceTheOfficialIndexListsThePlugin() {
        val packageName = XlsxIds.DEFAULT_PACKAGE_NAME
        val indexed = PluginIndexEntry(packageName = packageName, title = "", source = PluginIndexSource.OFFICIAL)
        val item = PluginInstallWizardLoader.buildItems(listOf(indexed), { false }, listOf("arm64-v8a"), 6641L).single()
        assertEquals(PluginInstallWizardCategory.FILE_MANAGER, item.category)
        assertEquals("Three Tally Sheet", item.title)
        assertFalse(item.isInstalled)
    }
}
