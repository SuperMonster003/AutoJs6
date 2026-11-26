package org.autojs.autojs.core.plugin.center

import org.autojs.plugin.common.api.AutoJs6PluginSettingsPageContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The checks of the exported plugin settings entry (plugin-center P17.4, T58, red line 16). */
class PluginSettingsBridgeRequestTest {

    private fun item(packageName: String, installed: Boolean = true, engine: String? = null) = PluginCenterItem(
        title = packageName.substringAfterLast('.'),
        packageName = packageName,
        versionName = "1.0.0",
        isInstalled = installed,
        engine = engine,
    )

    @Test
    fun theContractLiteralsAreFrozen() {
        assertEquals("org.autojs.autojs6.action.PLUGIN_SETTINGS", AutoJs6PluginSettingsPageContract.ACTION_PLUGIN_SETTINGS)
        assertEquals("org.autojs.autojs6", AutoJs6PluginSettingsPageContract.HOST_PACKAGE_NAME)
        assertEquals("org.autojs.permission.PLUGIN", AutoJs6PluginSettingsPageContract.PLUGIN_PERMISSION)
        assertEquals("packageName", AutoJs6PluginSettingsPageContract.EXTRA_PACKAGE_NAME)
        assertEquals("error", AutoJs6PluginSettingsPageContract.EXTRA_ERROR)
        assertEquals("INVALID_REQUEST", AutoJs6PluginSettingsPageContract.ERROR_INVALID_REQUEST)
        assertEquals("NOT_A_PLUGIN", AutoJs6PluginSettingsPageContract.ERROR_NOT_A_PLUGIN)
    }

    @Test
    fun aPackageNameIsAccepted() {
        assertEquals("org.autojs.plugin.mcp.server", PluginSettingsBridgeRequest.packageNameOf("org.autojs.plugin.mcp.server"))
        assertEquals(
            "io.github.supermonster003.autojs6.plugin.pinyin",
            PluginSettingsBridgeRequest.packageNameOf("io.github.supermonster003.autojs6.plugin.pinyin"),
        )
        assertEquals("a.b_1.C2", PluginSettingsBridgeRequest.packageNameOf("a.b_1.C2"))
    }

    @Test
    fun anythingButAPackageNameIsRefused() {
        listOf(
            null,
            42,
            "",
            " ",
            "pinyin",
            "org.autojs.autojs6/org.autojs.autojs.ui.main.MainActivity",
            "org.autojs.autojs6/.ui.main.MainActivity",
            "org.autojs.plugin.mcp.server ",
            "org..autojs",
            ".org.autojs",
            "org.autojs.",
            "org.1autojs",
            "intent:#Intent;component=org.autojs.autojs6/.Main;end",
            "content://org.autojs.autojs6.plugin.settings",
            "a." + "b".repeat(254),
        ).forEach { assertNull(it.toString(), PluginSettingsBridgeRequest.packageNameOf(it)) }
    }

    @Test
    fun onlyAnInstalledPluginItemIsUsed() {
        val installed = item("org.example.installed")
        val listed = item("org.example.listed", installed = false)
        val items = listOf(listed, installed)
        assertSame(installed, PluginSettingsBridgeRequest.installedItem(items, "org.example.installed"))
        assertNull(PluginSettingsBridgeRequest.installedItem(items, "org.example.listed"))
        assertNull(PluginSettingsBridgeRequest.installedItem(items, "org.example.missing"))
        assertNull(PluginSettingsBridgeRequest.installedItem(emptyList(), "org.example.installed"))
    }

    @Test
    fun onlyTheBridgeIsExportedAndItIsProtected() {
        val android = "http://schemas.android.com/apk/res/android"
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        // Host pages are declared in the app flavor manifest (docs/inrt-slim/ROADMAP.md P1.3, D15).
        // zh-CN: 宿主页面声明在 app 风味清单中 (docs/inrt-slim/ROADMAP.md P1.3, D15).
        val root = factory.newDocumentBuilder().parse(File("src/app/AndroidManifest.xml")).documentElement
        val activities = root.getElementsByTagName("activity").let { list -> (0 until list.length).map { list.item(it) as Element } }
            .associateBy { it.getAttributeNS(android, "name") }
        val center = "org.autojs.autojs.core.plugin.center"

        val bridge = requireNotNull(activities["$center.PluginSettingsBridgeActivity"])
        assertEquals("true", bridge.getAttributeNS(android, "exported"))
        assertEquals(AutoJs6PluginSettingsPageContract.PLUGIN_PERMISSION, bridge.getAttributeNS(android, "permission"))
        val actions = bridge.getElementsByTagName("action").let { list -> (0 until list.length).map { (list.item(it) as Element).getAttributeNS(android, "name") } }
        assertEquals(listOf(AutoJs6PluginSettingsPageContract.ACTION_PLUGIN_SETTINGS), actions)

        // Red line 16: the pages the bridge leads to stay private.
        listOf(
            "$center.PluginSettingsActivity",
            "$center.PluginInstructionActivity",
            "$center.PluginAboutActivity",
            "$center.PluginVariantPriorityActivity",
            "org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity",
        ).forEach { name ->
            val activity = requireNotNull(activities[name]) { name }
            assertNotEquals(name, "true", activity.getAttributeNS(android, "exported"))
            assertEquals(name, 0, activity.getElementsByTagName("intent-filter").length)
        }
    }

    @Test
    fun theEngineCountIsTheOneOfThePluginCenterRow() {
        val v3 = item("org.example.ocr.v3", engine = "paddle")
        val v5 = item("org.example.ocr.v5", engine = "paddle")
        val v6 = item("org.example.ocr.v6", installed = false, engine = "paddle")
        val other = item("org.example.other", engine = "rapid")
        val items = listOf(v3, v5, v6, other)
        assertEquals(2, PluginSettingsBridgeRequest.engineInstalledCount(items, v3))
        assertEquals(1, PluginSettingsBridgeRequest.engineInstalledCount(items, other))
        assertEquals(0, PluginSettingsBridgeRequest.engineInstalledCount(items, item("org.example.plain")))
        assertEquals(0, PluginSettingsBridgeRequest.engineInstalledCount(items, item("org.example.blank", engine = " ")))
    }
}
