package org.autojs.autojs.ui.explorer

import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.explorer.ExplorerActionCatalogPolicy
import org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.ui.main.ResumedMainActivity
import org.autojs.autojs.util.FileUtils
import org.autojs.autojs6.R
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A tap on a `.pdf` file of the file manager (3-Paper PDF roadmap P1.6): the primary open action of the plugin's Explorer
 * Action service opens it, and without the plugin the guidance dialog names 3-Paper PDF, offers other apps and links to the
 * plugin's entry in the Plugin Center. The dialog test saves a screenshot as `pdf-guidance.png` in the host's cache
 * directory.
 * zh-CN: 在文件管理器中点按 `.pdf` 文件 (3-Paper PDF 路线图 P1.6): 插件 Explorer Action 服务的主打开动作打开它; 未安装插件时,
 * 引导对话框写明 3-Paper PDF, 提供其他应用并链接到插件中心里的该插件. 对话框测试把截图存为宿主缓存目录下的 `pdf-guidance.png`.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerPdfPreviewerInstrumentationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    @Test
    fun theOpenActionOfThePluginOpensAPdf() {
        val item = pdfItem()
        assertSame(FileUtils.TYPE.PDF, item.type)
        val open = action(PdfIds.OFFICIAL_PACKAGE, "open")
        listOf(ExplorerActionEntryPoint.DEFAULT_CLICK, ExplorerActionEntryPoint.PRIMARY_BUTTON).forEach { entryPoint ->
            val provider = RecordingProvider(listOf(open))
            assertTrue(controller(provider).launchDocumentPreviewerOrShowGuidance(context, entryPoint, item))
            assertSame(entryPoint.name, open, provider.launched)
        }
    }

    @Test
    fun withoutThePluginTheGuidanceDialogLinksToThePluginCenter() {
        assumeTrue("3-Paper PDF is installed on this device", !isInstalled(PdfIds.OFFICIAL_PACKAGE))
        val activity = ResumedMainActivity.launch()
        val monitor = instrumentation.addMonitor(PluginCenterActivity::class.java.name, null, false)
        try {
            val name = activity.getString(R.string.plugin_three_paper_pdf_name)
            instrumentation.runOnMainSync {
                assertTrue(controller(RecordingProvider(emptyList())).launchDocumentPreviewerOrShowGuidance(
                    activity, ExplorerActionEntryPoint.DEFAULT_CLICK, pdfItem(),
                ))
            }
            requireNode(name, clickable = false)
            requireNode(activity.getString(R.string.error_plugin_not_found_in_installed_apps, name), clickable = false)
            requireNode(activity.getString(R.string.text_open_by_other_apps), clickable = true)
            screenshot("pdf-guidance.png")
            val button = requireNode(activity.getString(R.string.text_plugin_center), clickable = true)
            assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            val center = instrumentation.waitForMonitorWithTimeout(monitor, 10_000) as? PluginCenterActivity
                ?: throw AssertionError("Plugin Center did not open")
            try {
                assertEquals(PdfIds.OFFICIAL_PACKAGE, center.intent.getStringExtra("extra_initial_query"))
                assertEquals("OFFICIAL", center.intent.getStringExtra("extra_source_scope"))
            } finally {
                instrumentation.runOnMainSync { center.finish() }
                awaitDestroyed(center)
            }
        } finally {
            instrumentation.removeMonitor(monitor)
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun requireNode(text: String, clickable: Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.uiAutomation.rootInActiveWindow
                ?.findAccessibilityNodeInfosByText(text)
                ?.firstOrNull { it.text?.toString()?.equals(text, ignoreCase = true) == true && it.isClickable == clickable }
                ?.let { return it }
            SystemClock.sleep(100)
        }
        screenshot("pdf-guidance-missing.png")
        throw AssertionError("Missing ${if (clickable) "button" else "text"}: $text")
    }

    /**
     * Waits for [activity] to be destroyed. The Plugin Center keeps animating while it loads, so on a software-rendered
     * emulator the main looper may never become idle and `waitForIdleSync()` would block forever.
     * zh-CN: 等待 [activity] 销毁. 插件中心加载时持续播放动画, 在软件渲染的模拟器上主线程可能始终不空闲, `waitForIdleSync()` 会永远阻塞.
     */
    private fun awaitDestroyed(activity: android.app.Activity) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            var destroyed = false
            instrumentation.runOnMainSync { destroyed = activity.isDestroyed }
            if (destroyed) return
            SystemClock.sleep(100)
        }
    }

    private fun screenshot(fileName: String) {
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(context.cacheDir, fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun isInstalled(packageName: String) =
        runCatching { context.packageManager.getApplicationInfo(packageName, 0) }.isSuccess

    private fun pdfItem(): ExplorerFileItem {
        val file = File(context.cacheDir, "p16-guidance.pdf")
        if (!file.exists()) file.writeText("%PDF-1.4" + System.lineSeparator() + "%%EOF" + System.lineSeparator())
        return ExplorerFileItem(file, null)
    }

    private fun controller(provider: RecordingProvider) =
        ExplorerPluginActionController { _, _, _, _, _ -> Result.success(Unit) }.apply {
            setProvider(ExplorerSurface.MAIN_FILES, provider)
        }

    private fun action(packageName: String, id: String): ResolvedExplorerAction {
        val descriptor = requireNotNull(ExplorerActionCatalogPolicy.normalizeDescriptor(
            protocolVersion = ExplorerActionProtocol.MAX_SUPPORTED_VERSION,
            packageName = packageName,
            id = id,
            labelResourceName = null,
            labelFallback = id,
            activityClassName = "$packageName.ViewerActivity",
            priority = 100,
            targetKind = ExplorerActionValues.TARGET_FILE,
            cardinality = ExplorerActionValues.CARDINALITY_SINGLE,
            accessMode = ExplorerActionValues.ACCESS_READ_ONLY,
            placement = ExplorerActionValues.PLACEMENT_PRIMARY,
            mimeTypes = listOf("application/pdf"),
            extensions = listOf("pdf"),
        ))
        return ResolvedExplorerAction(
            packageName, ComponentName(packageName, descriptor.activityClassName), id, id, descriptor,
            AidlPluginHost.Discovered(ServiceInfo(), null, null),
        )
    }

    private class RecordingProvider(private val actions: List<ResolvedExplorerAction>) : ExplorerPluginActionProvider {
        var launched: ResolvedExplorerAction? = null

        override fun actionsFor(
            surface: ExplorerSurface, entryPoint: ExplorerActionEntryPoint, items: List<ExplorerItem>,
        ): List<ResolvedExplorerAction> = actions

        override fun launch(
            context: Context, surface: ExplorerSurface, entryPoint: ExplorerActionEntryPoint,
            items: List<ExplorerItem>, action: ResolvedExplorerAction,
        ): Result<Unit> {
            launched = action
            return Result.success(Unit)
        }
    }
}
