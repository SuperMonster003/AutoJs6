package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.plugin.debug.adapter.api.DebugAdapterActions
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 3-Probe Debugger discovery (3-Probe P2.3): the user turns the plugin on in Plugin Center (T15), the install wizard lists it
 * under tools, and only the app flavor manifest queries the package and the debug adapter service with its category, since
 * packaged apps carry no debug proxy (D14, Q78).
 * zh-CN: 3-Probe Debugger 的发现 (3-Probe P2.3): 插件由用户在插件中心自己开启 (T15), 安装向导把它列在工具分类下, 只有 app 风味清单查询该包
 * 以及带分类的调试适配器服务, 因为打包应用不带调试代理 (D14, Q78).
 */
class PluginCenterDebugAdapterRegistrationTest {

    @Test
    fun thePluginIsDisabledByDefaultAndAfterAnInstallation() {
        assertFalse(PluginDefaultEnabledPolicy.isEnabledByDefault(DebugAdapterIds.ENGINE, PluginAuthorizedState.OFFICIAL))
        assertFalse(PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(DebugAdapterIds.ENGINE, PluginAuthorizedState.OFFICIAL))
    }

    @Test
    fun theInstallWizardListsThePluginUnderTools() {
        val entry = PluginInstallWizardCatalog.find(DebugAdapterIds.DEFAULT_PACKAGE_NAME)
        assertEquals(PluginInstallWizardCategory.TOOLS, entry?.category)
        assertEquals("Three Probe Debugger", entry?.fallbackTitle)
    }

    @Test
    fun onlyTheAppFlavorManifestQueriesTheServiceAndThePackage() {
        val lines = locate("src/app/AndroidManifest.xml").readLines().map { it.trim() }
        val queries = lines.subList(lines.indexOf("<queries>"), lines.indexOf("</queries>"))
        val action = queries.indexOf("<action android:name=\"${DebugAdapterActions.SERVICE_ACTION}\" />")
        assertTrue("the debug adapter intent is queried", action >= 0)
        assertEquals("<category android:name=\"${DebugAdapterActions.SERVICE_CATEGORY}\" />", queries[action + 1])
        assertTrue(queries.contains("<package android:name=\"${DebugAdapterIds.DEFAULT_PACKAGE_NAME}\" />"))
        val main = locate("src/main/AndroidManifest.xml").readText()
        assertFalse(main.contains(DebugAdapterActions.SERVICE_ACTION))
        assertFalse(main.contains(DebugAdapterIds.DEFAULT_PACKAGE_NAME))
    }

    private fun locate(relative: String): File =
        listOf(File(relative), File("app", relative)).firstOrNull(File::isFile) ?: error("$relative not found from ${File("").absolutePath}")
}
