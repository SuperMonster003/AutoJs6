package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.plugin.alarm.api.AlarmPluginActions
import org.autojs.plugin.alarm.api.AlarmPluginIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The 3-Chime Alarm package exports an INFO and an ALARM service (3-Chime Alarm roadmap P1.3, T23). The Plugin Center
 * keys its entry by the common INFO endpoint and probes the package through the ALARM service, which both discovery
 * tables of [InstalledPluginRepository] list; the plugin is enabled by default and listed under the tools category of the
 * install wizard. The manifest queries the package, the ALARM service and the system clock intents of `alarms.system`
 * (D8), and exports the trigger receiver behind the host's signature permission (T11).
 *
 * zh-CN: 3-Chime Alarm 包导出 INFO 与 ALARM 服务 (3-Chime Alarm 路线图 P1.3, T23). 插件中心以公共 INFO 端点为条目键, 并经 ALARM 服务探测该包,
 * [InstalledPluginRepository] 的两张发现表都列出该服务; 插件默认启用, 列在安装向导的工具分类下. 清单查询该包, ALARM 服务与 `alarms.system`
 * 使用的系统时钟 Intent (D8), 并以宿主签名权限导出触发接收器 (T11).
 */
class PluginCenterAlarmRegistrationTest {

    @Test
    fun engineResolvesToTheAlarmServiceAction() {
        assertEquals("org.autojs.plugin.ALARM", AlarmPluginHost.ACTION_ALARM)
        assertEquals(AlarmPluginActions.ALARM, PluginCenterViewModel.serviceActionFromEngine(AlarmPluginIds.ENGINE))
        assertEquals(AlarmPluginActions.ALARM, PluginCenterViewModel.serviceActionFromEngine(" Alarm "))
        assertNull(PluginCenterViewModel.serviceActionFromEngine("alarm-clock"))
    }

    @Test
    fun bothDiscoveryTablesListTheAlarmService() {
        val source = compact(locate("src/main/java/org/autojs/autojs/core/plugin/center/InstalledPluginRepository.kt").readText())
        // The probe table: a package whose preferred endpoint is the ALARM service is probed through AlarmPluginHost.
        assertTrue(source.contains("AlarmPluginHost.ACTION_ALARM->AlarmPluginHost.discover(context,packageName)"))
        assertTrue(source.contains("serviceAction=AlarmPluginHost.ACTION_ALARM)"))
        // The declared-service table: the ALARM service is queried with its category.
        assertTrue(source.contains("ServiceQuery(action=AlarmPluginHost.ACTION_ALARM,category=AlarmPluginActions.SERVICE_CATEGORY,)"))
    }

    @Test
    fun theCommonInfoEndpointWinsForTheTwoServicePackage() {
        assertNull(PluginDiscoveryEndpointPolicy.selectAction(listOf(AlarmPluginActions.ALARM, null)))
    }

    @Test
    fun thePluginIsEnabledByDefault() {
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(AlarmPluginIds.ENGINE))
    }

    @Test
    fun theInstallWizardListsThePluginUnderTools() {
        val entry = PluginInstallWizardCatalog.find(AlarmPluginIds.OFFICIAL_PACKAGE_NAME)
        assertEquals(PluginInstallWizardCategory.TOOLS, entry?.category)
        assertEquals("Three Chime Alarm", entry?.fallbackTitle)
        assertFalse(entry?.inStandard == true)
        assertFalse(entry?.inMinimal == true)
    }

    @Test
    fun theManifestQueriesTheServiceThePackageAndTheClockIntents() {
        val lines = manifestLines()
        val action = lines.indexOf("<action android:name=\"${AlarmPluginActions.ALARM}\" />")
        assertTrue("the ALARM intent is queried", action >= 0)
        assertEquals("<category android:name=\"${AlarmPluginActions.SERVICE_CATEGORY}\" />", lines[action + 1])
        assertTrue(lines.contains("<package android:name=\"${AlarmPluginIds.OFFICIAL_PACKAGE_NAME}\" />"))
        val queries = lines.subList(lines.indexOf("<queries>"), lines.indexOf("</queries>"))
        for (clock in listOf("SET_ALARM", "SET_TIMER", "SHOW_ALARMS", "SHOW_TIMERS", "DISMISS_ALARM", "SNOOZE_ALARM", "DISMISS_TIMER")) {
            assertTrue("$clock is queried", queries.contains("<action android:name=\"android.intent.action.$clock\" />"))
        }
        assertTrue(lines.contains("<uses-permission android:name=\"com.android.alarm.permission.SET_ALARM\" />"))
    }

    @Test
    fun theTriggerReceiverIsExportedOnlyBehindThePluginPermission() {
        // Packaged apps have no caller for it, so it is declared in the app flavor manifest (docs/inrt-slim/ROADMAP.md P1.3, P1.4).
        // zh-CN: 打包应用中没有它的调用方, 因此声明在 app 风味清单中 (docs/inrt-slim/ROADMAP.md P1.3, P1.4).
        assertFalse("not in the main manifest", manifestLines().any { it.contains("AlarmTriggerReceiver") })
        val lines = locate("src/app/AndroidManifest.xml").readLines().map { it.trim() }
        val name = lines.indexOf("android:name=\"org.autojs.autojs.core.plugin.alarm.AlarmTriggerReceiver\"")
        assertTrue("the receiver is declared", name > 0)
        assertEquals("<receiver", lines[name - 1])
        assertEquals("android:exported=\"true\"", lines[name + 1])
        assertEquals("android:permission=\"${AlarmPluginActions.PLUGIN_PERMISSION}\">", lines[name + 2])
        val end = lines.subList(name, lines.size).indexOf("</receiver>") + name
        val body = lines.subList(name, end)
        assertTrue(body.contains("<action android:name=\"${AlarmPluginActions.HOST_TRIGGER}\" />"))
        assertFalse("not direct boot aware", body.any { it.contains("directBootAware") })
        assertEquals("one receiver handles the trigger", 1, lines.count { it == "<action android:name=\"${AlarmPluginActions.HOST_TRIGGER}\" />" })
    }

    private fun manifestLines(): List<String> = locate("src/main/AndroidManifest.xml").readLines().map { it.trim() }

    private fun compact(text: String): String = text.filterNot { it.isWhitespace() }

    private fun locate(relative: String): File =
        listOf(File(relative), File("app", relative)).firstOrNull(File::isFile) ?: error("$relative not found from ${File("").absolutePath}")
}
