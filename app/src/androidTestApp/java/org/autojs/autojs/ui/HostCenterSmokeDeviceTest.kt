package org.autojs.autojs.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AppHostUi
import org.autojs.autojs.HostUi
import org.autojs.autojs.core.plugin.center.PluginAboutActivity
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginInstructionActivity
import org.autojs.autojs.core.plugin.center.PluginSettingsActivity
import org.autojs.autojs.core.plugin.docs.OfflineDocsNodeBridgeProvider
import org.autojs.autojs.core.plugin.docs.OfflineDocsPluginStateMonitor
import org.autojs.autojs.engine.NodeBridgeOfflineDocs
import org.autojs.autojs.engine.NodeBridgePluginFamilyStatus
import org.autojs.autojs.engine.NodeBridgeRequest
import org.autojs.autojs.engine.NodeBridgeSamplesBridge
import org.autojs.autojs.network.update.AppUpdateSourceOverride
import org.autojs.autojs.ui.settings.AboutActivity
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/**
 * Exercises the host after the plugin center, network and the plugin hosts of MCP Server, Screen Color Picker and Offline
 * Documentation moved to the app flavor (docs/inrt-slim/ROADMAP.md P6.15, P6.16, P6.22), driven by
 * `tools/inrt-slim/host_pages_check.py --suite host-center`: the registrations of the app flavor ([AppHostUi],
 * [OfflineDocsNodeBridgeProvider]), the plugin center entries that shared code reaches through [HostUi] (the plugin center
 * limited to a source and searching, the install wizard, its notification intent, the settings page of a plugin), the
 * moved plugin pages (plugin center settings, plugin details, plugin instructions), the plugin center component and the
 * `docs` family that the Node bridge reports, `app.listDocs()` of the Node bridge matching the state of the documentation
 * monitor, and the debug update source override of `appDebug`. Each check goes to `files/inrt-slim-host-center.json` of the
 * host with its time, so one failing does not hide the others. Everything the run creates is removed.
 *
 * zh-CN: 插件中心, 网络与 MCP Server, 屏幕取色器, 离线文档三个插件宿主搬到 app 风味之后 (docs/inrt-slim/ROADMAP.md P6.15, P6.16, P6.22)
 * 逐项检验宿主, 由 `tools/inrt-slim/host_pages_check.py --suite host-center` 驱动: app 风味的登记 ([AppHostUi],
 * [OfflineDocsNodeBridgeProvider]), 共用代码经 [HostUi] 到达的插件中心入口 (限定来源并搜索的插件中心, 安装向导, 供通知用的向导 intent,
 * 插件设置页), 随迁的插件页面 (插件中心设置, 插件详情, 插件使用说明), Node 桥报告的插件中心组件与 `docs` 家族, Node 桥的
 * `app.listDocs()` 与文档监视器的状态一致, 以及 `appDebug` 的调试用更新来源覆盖. 每项结果连同耗时写入宿主的
 * `files/inrt-slim-host-center.json`, 一项失败不会掩盖其他项. 运行产生的内容全部删除.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
class HostCenterSmokeDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun hostCenterWorks() {
        val results = JSONObject()
        fun record(name: String, check: () -> String) {
            val started = SystemClock.elapsedRealtime()
            val result = JSONObject()
            try {
                result.put("detail", check()).put("ok", true)
            } catch (t: Throwable) {
                result.put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}".take(400))
            }
            results.put(name, result.put("ms", SystemClock.elapsedRealtime() - started))
        }
        record("registration") {
            check(HostUi.delegate === AppHostUi) { "HostUi delegate is ${HostUi.delegate.javaClass.name}" }
            val docs = NodeBridgeOfflineDocs.delegate
            check(docs === OfflineDocsNodeBridgeProvider) { "NodeBridgeOfflineDocs delegate is ${docs.javaClass.name}" }
            "AppHostUi, OfflineDocsNodeBridgeProvider"
        }
        record("pluginCenter") {
            opens(PluginCenterActivity::class.java) { HostUi.delegate.openPluginCenter(it, PluginIndexSource.OFFICIAL, PRESELECT) }
        }
        record("pluginInstallWizard") {
            opens(PluginCenterActivity::class.java) { HostUi.delegate.openPluginInstallWizard(it, listOf(PRESELECT)) }
        }
        record("pluginInstallWizardIntent") {
            val intent = checkNotNull(HostUi.delegate.pluginInstallWizardIntent(context, listOf(PRESELECT))) { "no intent" }
            val resolved = checkNotNull(intent.resolveActivity(context.packageManager)) { "the intent does not resolve" }
            check(resolved.className == PluginCenterActivity::class.java.name) { "resolves to ${resolved.className}" }
            resolved.shortClassName
        }
        record("pluginSettings") {
            opens(PluginSettingsActivity::class.java) { HostUi.delegate.openPluginSettings(it, PRESELECT, TITLE, PluginIndexSource.OFFICIAL) }
        }
        record("pluginCenterSettings") {
            opens(PluginCenterSettingsActivity::class.java) { it.startActivity(Intent(it, PluginCenterSettingsActivity::class.java)) }
        }
        record("pluginAbout") {
            opens(PluginAboutActivity::class.java) { PluginAboutActivity.launch(it, PRESELECT, TITLE, PluginIndexSource.OFFICIAL) }
        }
        record("pluginInstruction") {
            opens(PluginInstructionActivity::class.java) {
                PluginInstructionActivity.launch(it, PRESELECT, TITLE, PluginIndexSource.OFFICIAL, "inrt-slim host center smoke", null)
            }
        }
        record("pluginFamilyReport") { pluginFamilyReport() }
        record("nodeBridgeDocs") { nodeBridgeDocs() }
        record("updateSourceOverride") { updateSourceOverride() }

        val output = File(context.getExternalFilesDir(null), RESULT)
        output.writeText(results.toString(2))
        val failed = results.keys().asSequence().filterNot { results.getJSONObject(it).getBoolean("ok") }.toList()
        assertTrue("host center checks that failed: $failed (details in $output)", failed.isEmpty())
    }

    /**
     * Runs [action] on a launcher page and waits for [expected] to open; the page that opened is closed again.
     * zh-CN: 在启动页上执行 [action] 并等待 [expected] 打开; 打开的页面随后关闭.
     */
    private fun opens(expected: Class<out Activity>, action: (Activity) -> Unit): String {
        val monitor = instrumentation.addMonitor(expected.name, null, false)
        try {
            ActivityScenario.launch(AboutActivity::class.java).use { scenario ->
                scenario.onActivity(action)
                val opened = instrumentation.waitForMonitorWithTimeout(monitor, OPEN_TIMEOUT_MS)
                    ?: throw AssertionError("${expected.simpleName} did not open")
                // Let the first frames and the work started from onResume run before the page is closed.
                // zh-CN: 关闭页面之前, 让最初几帧与 onResume 中开始的工作先运行.
                SystemClock.sleep(SETTLE_MS)
                val finishing = opened.isFinishing
                instrumentation.runOnMainSync { opened.finish() }
                check(!finishing) { "${expected.simpleName} finished at once" }
                return expected.simpleName
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    /**
     * The plugin center component of the family report resolves to [PluginCenterActivity], and the `docs` family has the
     * status the documentation monitor gives (the report answers "loading" from a direct load).
     * zh-CN: 家族报告中的插件中心组件解析到 [PluginCenterActivity], `docs` 家族的状态与文档监视器给出的一致 (报告在 "加载中" 时以直接加载作答).
     */
    private fun pluginFamilyReport(): String {
        val report = NodeBridgePluginFamilyStatus.report(context)
        val component = ComponentName.unflattenFromString(report.getJSONObject("pluginCenter").getString("component"))
        val resolved = checkNotNull(Intent().setComponent(component).resolveActivity(context.packageManager)) { "$component does not resolve" }
        check(resolved.className == PluginCenterActivity::class.java.name) { "plugin center component resolves to ${resolved.className}" }
        val families = report.getJSONArray("families")
        val docs = (0 until families.length()).map { families.getJSONObject(it) }.first { it.getString("id") == "docs" }
        val status = docs.getString("status")
        val monitor = OfflineDocsPluginStateMonitor.current(context).status
        val expected = when (monitor) {
            OfflineDocsPluginStateMonitor.Status.AVAILABLE -> "available"
            OfflineDocsPluginStateMonitor.Status.NOT_INSTALLED -> "not_installed"
            OfflineDocsPluginStateMonitor.Status.DISABLED -> "disabled"
            OfflineDocsPluginStateMonitor.Status.INELIGIBLE -> "incompatible"
            OfflineDocsPluginStateMonitor.Status.LOADING -> null
        }
        check(expected == null || status == expected) { "docs family is $status, monitor $monitor" }
        return "${resolved.shortClassName}; docs $status (monitor $monitor)"
    }

    /**
     * `app.listDocs()` of the Node bridge: the documents of the trusted plugin when there is one, otherwise the state of the
     * documentation monitor in lower case.
     * zh-CN: Node 桥的 `app.listDocs()`: 有受信任的插件时给出其文档, 否则给出文档监视器状态的小写形式.
     */
    private fun nodeBridgeDocs(): String {
        val response = NodeBridgeSamplesBridge(context).dispatch(NodeBridgeRequest("1", "app", "listDocs", "[]", 5_000L))
        check(response.ok) { "listDocs failed: ${response.error?.message}" }
        val result = JSONObject(checkNotNull(response.resultJson))
        val available = result.getBoolean("available")
        if (available) {
            check(result.getInt("count") > 0) { "available without documents" }
            return "available, ${result.getInt("count")} documents from ${result.optString("packageName")}"
        }
        val status = result.getString("status")
        val monitor = OfflineDocsNodeBridgeProvider.state(context).status.name.lowercase(Locale.ROOT)
        check(status == monitor) { "listDocs status $status, monitor $monitor" }
        check(result.getInt("count") == 0) { "documents without a plugin" }
        return "not available, status $status"
    }

    /**
     * The debug update source override (`appDebug`, docs/inrt-slim/ROADMAP.md P6.16) reads a test file in the files
     * directory of the host; the file is removed afterwards.
     * zh-CN: 调试用的更新来源覆盖 (`appDebug`, docs/inrt-slim/ROADMAP.md P6.16) 读取宿主文件目录中的测试文件; 文件随后删除.
     */
    private fun updateSourceOverride(): String {
        val file = File(context.filesDir, AppUpdateSourceOverride.FILE_NAME)
        check(!file.exists()) { "an override is already in place" }
        try {
            file.writeText(
                JSONObject()
                    .put("versionPropertiesUrl", "http://127.0.0.1:9/version.properties")
                    .put("apiBaseUrl", "http://127.0.0.1:9/")
                    .put("owner", "inrt-slim")
                    .put("repo", "smoke")
                    .toString(),
            )
            val source = checkNotNull(AppUpdateSourceOverride.read(context.filesDir)) { "the override was not read" }
            check(source.owner == "inrt-slim" && source.repo == "smoke") { "read $source" }
            return "read ${source.owner}/${source.repo}"
        } finally {
            file.delete()
        }
    }

    companion object {
        const val RESULT = "inrt-slim-host-center.json"
        private const val PRESELECT = "org.autojs.plugin.inrt.slim.smoke"
        private const val TITLE = "inrt-slim smoke"
        private const val SETTLE_MS = 1500L
        private const val OPEN_TIMEOUT_MS = 8000L
    }

}
