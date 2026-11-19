package org.autojs.autojs.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.AppHostUi
import org.autojs.autojs.HostUi
import org.autojs.autojs.app.tool.FloatingButtonTool
import org.autojs.autojs.core.accessibility.Capture
import org.autojs.autojs.core.accessibility.NodeInfoSnapshot
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.guide.UpgradeGuideDocs
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.archive.SettingsArchiveReader
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import org.autojs.autojs.core.pref.data.SettingsDataCapture
import org.autojs.autojs.core.pref.data.SettingsDataEntries
import org.autojs.autojs.core.pref.data.SettingsDataImport
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.theme.app.ColorEntities.ColorLibrary
import org.autojs.autojs.theme.library.ColorLibraryRepository
import org.autojs.autojs.ui.doc.DocumentationActivity
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.editor.ace.AceEditorFontManager
import org.autojs.autojs.ui.edit.editor.ace.AceEditorFontOption
import org.autojs.autojs.ui.edit.editor.ace.AceEditorFontSortField
import org.autojs.autojs.ui.edit.editor.ace.AceEditorFontUiPreferences
import org.autojs.autojs.ui.edit.editor.ace.font.FontCatalog
import org.autojs.autojs.ui.edit.editor.ace.font.FontInstallationStatus
import org.autojs.autojs.ui.enhancedfloaty.FloatyService
import org.autojs.autojs.ui.floating.CircularMenuManager
import org.autojs.autojs.ui.floating.codegen.LayoutCodeGenerator
import org.autojs.autojs.ui.floating.layoutinspector.LayoutBoundsFloatyWindow
import org.autojs.autojs.ui.log.LogActivity
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.settings.AboutActivity
import org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity
import org.autojs.autojs.ui.settings.memory.MemoryDiagnosticsActivity
import org.autojs.autojs.ui.settings.memory.MemoryDiagnosticsEntry
import org.autojs.autojs.ui.settings.transfer.SettingsExporter
import org.autojs.autojs.ui.settings.transfer.SettingsImporter
import org.autojs.autojs.ui.settings.transfer.SettingsTransferActivity
import org.autojs.autojs.util.ConsoleUtils
import org.autojs.autojs6.R
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Exercises the host entries that code shared with packaged apps reaches through [HostUi] after the cut of
 * docs/inrt-slim/ROADMAP.md P4.2, driven by `tools/inrt-slim/host_pages_check.py --suite host-ui`: the registration of
 * [AppHostUi], the main page (the return target of notifications and the crash page), each page opener through its
 * caller (log, documentation, memory diagnostics, release histories, settings transfer, editor), the plugin install
 * wizard (menu of Plugin Center and the preselecting launch), the APK info dialog, the floating button of the drawer
 * tools, the settings export then import of the data categories (shortcuts read through the registered reader, a test
 * color library exported, deleted, imported back and removed) and the editor font download (the smallest font of the
 * catalog not yet installed, deleted afterwards), and "generate code" of the layout inspection (registered, offered in
 * the menu of a bounds window, its dialog opened; D23). Each check goes to `files/inrt-slim-host-ui.json` of the host
 * with its time, so one failing does not hide the others; a check without its precondition (the overlay permission) is
 * skipped or narrowed. Everything the run creates is removed; the floating button is left as it was.
 *
 * zh-CN: 逐项检验 docs/inrt-slim/ROADMAP.md P4.2 切断之后, 与打包应用共用的代码经 [HostUi] 到达的宿主入口, 由
 * `tools/inrt-slim/host_pages_check.py --suite host-ui` 驱动: [AppHostUi] 的登记, 主页 (通知与崩溃页的返回目标), 经调用方打开的各页面
 * (日志, 文档, 内存诊断, 版本历史, 设置迁移, 编辑器), 插件安装向导 (插件中心菜单与带预选的启动), 安装包信息对话框, 抽屉工具的悬浮按钮,
 * 数据分类的设置导出再导入 (经登记的读取器读取快捷方式, 测试颜色库导出, 删除, 导回再移除) 与编辑器字体下载 (目录中尚未安装的最小字体,
 * 之后删除), 以及布局分析的 "生成代码" (已登记, 布局范围窗口的菜单提供它, 能打开其对话框; D23). 每项结果连同耗时写入宿主的
 * `files/inrt-slim-host-ui.json`, 一项失败不会掩盖其他项; 缺少前提 (悬浮窗权限) 的项记为跳过或缩小检查范围.
 * 运行产生的内容全部删除, 悬浮按钮保持原状.
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
@RunWith(AndroidJUnit4::class)
class HostUiSmokeDeviceTest {

    private class Skipped(message: String) : Exception(message)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun hostEntriesWork() {
        val results = JSONObject()
        fun record(name: String, check: () -> String) {
            val started = SystemClock.elapsedRealtime()
            val result = JSONObject()
            try {
                result.put("detail", check()).put("ok", true)
            } catch (e: Skipped) {
                result.put("detail", e.message).put("ok", true).put("skipped", true)
            } catch (t: Throwable) {
                result.put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}".take(400))
            }
            results.put(name, result.put("ms", SystemClock.elapsedRealtime() - started))
        }
        record("registration") {
            check(HostUi.delegate === AppHostUi) { "delegate is ${HostUi.delegate.javaClass.name}" }
            "AppHostUi"
        }
        record("home") { opens(MainActivity::class.java) { it.startActivity(Intent(it, HostUi.delegate.homeActivity)) } }
        record("log") { opens(LogActivity::class.java) { ConsoleUtils.launch(it) } }
        record("documentation") { opens(DocumentationActivity::class.java) { UpgradeGuideDocs.open(it) } }
        record("memoryDiagnostics") { opens(MemoryDiagnosticsActivity::class.java) { MemoryDiagnosticsEntry.open(it) } }
        record("releaseHistory") { opens(DisplayReleaseHistoryActivity::class.java) { HostUi.delegate.openReleaseHistory(it) } }
        record("pluginReleaseHistory") {
            opens(DisplayReleaseHistoryActivity::class.java) {
                HostUi.delegate.openPluginReleaseHistory(it, "inrt-slim", "1.0.0", "- inrt-slim host UI smoke", null)
            }
        }
        record("settingsTransfer") {
            opens(SettingsTransferActivity::class.java) { it.startActivity(checkNotNull(HostUi.delegate.settingsTransferIntent(it))) }
        }
        val script = File(context.cacheDir, SCRIPT).apply { writeText("console.log('inrt-slim host UI smoke');\n") }
        try {
            record("editFile") { opens(EditActivity::class.java) { HostUi.delegate.editFile(it, script.name, script.path, false) } }
            record("editFileAt") {
                opens(EditActivity::class.java) { HostUi.delegate.editFileAt(it.applicationContext, script.name, script.path, 0, 0, true) }
            }
        } finally {
            script.delete()
        }
        record("pluginInstallWizardMenu") { pluginInstallWizardFromMenu() }
        record("pluginInstallWizardPreselect") { pluginInstallWizardPreselected() }
        record("apkInfoDialog") { apkInfoDialog() }
        record("floatingButton") { floatingButton() }
        record("settingsData") { settingsData() }
        record("editorFont") { editorFont() }
        record("layoutCodeGeneration") { layoutCodeGeneration() }

        val output = File(context.getExternalFilesDir(null), RESULT)
        output.writeText(results.toString(2))
        val failed = results.keys().asSequence().filterNot { results.getJSONObject(it).getBoolean("ok") }.toList()
        assertTrue("host entries that failed: $failed (details in $output)", failed.isEmpty())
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

    private fun pluginInstallWizardFromMenu(): String = ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
        SystemClock.sleep(SETTLE_MS)
        val before = roots()
        scenario.onActivity { activity ->
            val item = PopupMenu(activity, activity.window.decorView).menu.add(0, R.id.action_plugin_install_wizard, 0, "")
            check(activity.onOptionsItemSelected(item)) { "menu item not handled" }
        }
        waitForRoot(before, ::isWizard) ?: throw AssertionError("the wizard did not show")
        dismissTopWindow()
        "wizard shown from the Plugin Center menu"
    }

    private fun pluginInstallWizardPreselected(): String {
        val monitor = instrumentation.addMonitor(PluginCenterActivity::class.java.name, null, false)
        val before = roots()
        try {
            PluginCenterActivity.launchInstallWizard(context, listOf(PRESELECT))
            val center = instrumentation.waitForMonitorWithTimeout(monitor, OPEN_TIMEOUT_MS)
                ?: throw AssertionError("Plugin Center did not open")
            try {
                waitForRoot(before, ::isWizard) ?: throw AssertionError("the wizard did not show")
                dismissTopWindow()
            } finally {
                instrumentation.runOnMainSync { center.finish() }
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        return "wizard shown by the preselecting launch"
    }

    private fun apkInfoDialog(): String = ActivityScenario.launch(AboutActivity::class.java).use { scenario ->
        SystemClock.sleep(SETTLE_MS)
        val apk = File(context.applicationInfo.sourceDir)
        val before = roots()
        scenario.onActivity { HostUi.delegate.showApkInfoDialog(it, apk, null) }
        waitForRoot(before, ::isDialog) ?: throw AssertionError("the APK info dialog did not show")
        dismissTopWindow()
        "dialog shown for ${apk.name}"
    }

    private fun floatingButton(): String {
        if (!Settings.canDrawOverlays(context)) throw Skipped("overlay permission not granted")
        val wasShowing = CircularMenuManager.isCircularMenuShowing()
        // Hiding through the tool saves "shown" when the activity is not finishing (`CircularMenu.closeAndSaveState`
        // gets the state before it changes), so the remembered state is put back as it was.
        // zh-CN: 经工具隐藏时, 若页面未在结束, 记忆状态会被存为 "已显示" (`CircularMenu.closeAndSaveState` 取的是变化前的状态),
        // 因此把记忆状态恢复原样.
        val stored = MiscStateKeys.FLOATING_MENU_SHOWN.getOrNull().takeIf { MiscStateKeys.FLOATING_MENU_SHOWN.isStored() }
        try {
            return showAndHideFloatingButton(wasShowing)
        } finally {
            if (!wasShowing) {
                if (stored == null) MiscStateKeys.FLOATING_MENU_SHOWN.remove(true) else MiscStateKeys.FLOATING_MENU_SHOWN.set(stored, true)
            }
        }
    }

    private fun showAndHideFloatingButton(wasShowing: Boolean): String {
        return ActivityScenario.launch(AboutActivity::class.java).use { scenario ->
            var tool: FloatingButtonTool? = null
            if (!wasShowing) scenario.onActivity { tool = FloatingButtonTool(it).apply { show() } }
            check(waitUntil { CircularMenuManager.isCircularMenuShowing() && CircularMenuManager.getCircularMenu() != null }) {
                "the floating button did not show"
            }
            instrumentation.runOnMainSync { HostUi.delegate.saveFloatingButtonPosition(context.resources.configuration) }
            tool?.let { shown ->
                var hidden = false
                scenario.onActivity { hidden = shown.hide() }
                check(hidden && waitUntil { !CircularMenuManager.isCircularMenuShowing() }) { "the floating button did not hide" }
            }
            if (wasShowing) "already showing; position saved" else "shown, position saved, hidden"
        }
    }

    private fun settingsData(): String {
        val repository = ColorLibraryRepository.get(context)
        val name = "inrt-slim smoke ${System.currentTimeMillis()}"
        val created = runBlocking {
            repository.createPlainLibrary(name, ColorLibrary.Kind.CREATED, colors = listOf(ColorLibraryRepository.NewColor(TEST_COLOR, "smoke")))
        }
        val leftovers = mutableListOf(created.id)
        val archive = File(context.cacheDir, ARCHIVE)
        try {
            val now = System.currentTimeMillis()
            val categories = listOf(SettingCategory.DATA_SHORTCUTS, SettingCategory.DATA_COLOR_LIBRARY)
            val read = SettingsDataCapture.readAll(context, categories, now)
            val shortcuts = read[SettingCategory.DATA_SHORTCUTS] ?: throw AssertionError("shortcuts not read (no reader registered)")
            val data = SettingsExporter.dataFiles(context, categories, now = now)
            archive.outputStream().use {
                SettingsExporter.write(it, SettingsSnapshot.capture(emptyList()), now, SettingsExporter.host(context), SettingsExporter.device(), data = data)
            }
            val reader = SettingsArchiveReader({ archive.inputStream() })
            val inspection = SettingsImporter.inspect(reader, archive.name, context.packageName)
            val colors = SettingCategory.DATA_COLOR_LIBRARY.id
            val entry = inspection.manifest.data.firstOrNull { it.id == colors } ?: throw AssertionError("no color libraries in the archive")
            val exported = SettingsDataEntries.entries(colors, reader.data(entry.file))
            val mine = exported.firstOrNull { it.title == name } ?: throw AssertionError("the test library was not exported")
            runBlocking { repository.deleteLibrary(created) }
            leftovers.remove(created.id)
            val files = SettingsImporter.dataFiles(reader, inspection, listOf(colors), mapOf(colors to listOf(mine.id)))
            val imported = SettingsDataImport.import(context, files.single(), archive.name)
            check(imported.failure == null) { "import failed: ${imported.failure}" }
            leftovers += imported.added.mapNotNull { it.toLongOrNull() }
            val back = runBlocking { imported.added.mapNotNull { id -> id.toLongOrNull()?.let { repository.findLibrary(it) } } }
            check(back.singleOrNull()?.name == name) { "imported ${back.map { it.name }}" }
            val removal = SettingsDataImport.remove(context, imported.id, imported.added)
            check(removal.failure == null && removal.removed == 1) { "removal $removal" }
            leftovers.clear()
            return "shortcuts ${shortcuts.entries}, color libraries ${exported.size} exported; the test library imported back and removed"
        } finally {
            archive.delete()
            runBlocking { leftovers.forEach { id -> repository.findLibrary(id)?.let { repository.deleteLibrary(it) } } }
        }
    }

    private fun editorFont(): String {
        val sort = AceEditorFontUiPreferences.getSortMode(context)
        val locks = AceEditorFontSortField.entries.joinToString { "${it.name.lowercase()} ${AceEditorFontUiPreferences.getTypeLocked(context, it)}" }
        val manager = AceEditorFontManager.get(context)
        val refreshed = CompletableFuture<Result<FontCatalog>>()
        manager.refreshAsync { refreshed.complete(it) }
        val catalog = refreshed.get(NETWORK_TIMEOUT_S, TimeUnit.SECONDS)
        val option = manager.downloadOptions(context)
            .filter { it.delivery == AceEditorFontOption.Delivery.DOWNLOADABLE && it.remoteFont != null }
            .filter { manager.installationState(it)?.status == FontInstallationStatus.NOT_INSTALLED }
            .minByOrNull { it.remoteFont!!.artifact.sizeBytes }
            ?: throw AssertionError("no downloadable font left to install (catalog ${catalog.exceptionOrNull()?.message ?: "refreshed"})")
        val font = option.remoteFont!!
        try {
            val installed = manager.download(font.id, font.artifact.sha256) { }.future.get(NETWORK_TIMEOUT_S, TimeUnit.SECONDS)
            check(installed.sha256 == font.artifact.sha256 && manager.store.installedFont(font.id) != null) { "${font.id} not installed" }
        } finally {
            manager.cancelDownload(font.id)
            manager.delete(font.id)
        }
        check(manager.store.installedFont(font.id) == null) { "${font.id} not deleted" }
        return "sort $sort, type locks ($locks); ${font.id} (${font.artifact.sizeBytes} bytes) downloaded and deleted"
    }

    /**
     * "Generate code" of the layout inspection (docs/inrt-slim/ROADMAP.md D23): the host registers it, the menu of a bounds
     * window offers it for a selected node, choosing it opens the options dialog, and closing the window disposes the dialog.
     * Without the overlay permission only the registration and the dialog over a page are checked.
     * zh-CN: 布局分析的 "生成代码" (docs/inrt-slim/ROADMAP.md D23): 宿主登记了它, 选中节点后布局范围窗口的菜单提供它, 选择后打开选项对话框,
     * 关闭窗口时对话框随之释放. 没有悬浮窗权限时只检查登记与在页面上打开的对话框.
     */
    private fun layoutCodeGeneration(): String {
        val generation = HostUi.delegate.layoutCodeGeneration
        check(generation === LayoutCodeGenerator) { "generation is ${generation?.javaClass?.name}" }
        val root = NodeInfoSnapshot(
            className = "android.widget.LinearLayout", bounds = intArrayOf(0, 0, 600, 900),
            children = listOf(
                NodeInfoSnapshot(className = "android.widget.Button", text = "inrt-slim", bounds = intArrayOf(30, 120, 550, 180), clickable = true, depth = 1, indexInParent = 0),
            ),
        ).toNodeInfo()
        val target = root.children[0]
        if (!Settings.canDrawOverlays(context)) {
            ActivityScenario.launch(AboutActivity::class.java).use { scenario ->
                SystemClock.sleep(SETTLE_MS)
                val before = roots()
                var session: HostUi.LayoutCodeGenerationSession? = null
                scenario.onActivity { session = generation.start(it, root, target) { _, _ -> } }
                try {
                    val dialog = waitForRoot(before, ::isDialog) ?: throw AssertionError("the options dialog did not show")
                    instrumentation.runOnMainSync { session?.dispose() }
                    check(waitUntil { !dialog.isAttachedToWindow }) { "the options dialog stayed after dispose" }
                } finally {
                    instrumentation.runOnMainSync { session?.dispose() }
                }
            }
            return "registered; options dialog shown over a page and disposed (menu not checked: overlay permission not granted)"
        }
        val serviceWasRunning = FloatyService.isRunning()
        if (!serviceWasRunning) {
            instrumentation.runOnMainSync { context.startService(Intent(context, FloatyService::class.java)) }
            check(waitUntil { FloatyService.isRunning() }) { "the floaty service did not start" }
        }
        var window: BoundsProbe? = null
        try {
            instrumentation.runOnMainSync { window = BoundsProbe(Capture(emptyList(), root), context).also { FloatyService.addWindow(it) } }
            val probe = checkNotNull(window)
            var titles = emptyList<String>()
            instrumentation.runOnMainSync {
                probe.setLayoutSelectedNode(target)
                titles = probe.menuTitles()
            }
            val expected = context.getString(R.string.text_generate_code)
            check(expected in titles) { "the menu $titles has no \"$expected\"" }
            val before = roots()
            instrumentation.runOnMainSync { probe.chooseGenerateCode() }
            val dialog = waitForRoot(before) { true } ?: throw AssertionError("the options dialog did not show")
            instrumentation.runOnMainSync { probe.close() }
            window = null
            check(waitUntil { !dialog.isAttachedToWindow }) { "the options dialog stayed after the window closed" }
            return "registered; the menu of ${titles.size} items offers \"$expected\", its dialog shown and disposed with the window"
        } finally {
            window?.let { instrumentation.runOnMainSync { it.close() } }
            if (!serviceWasRunning && FloatyService.windowCount() == 0) FloatyService.stopService()
        }
    }

    /**
     * A bounds window exposing the titles of its pop menu and the "generate code" action.
     * zh-CN: 暴露弹出菜单标题与 "生成代码" 动作的布局范围窗口.
     */
    private class BoundsProbe(capture: Capture, context: Context) : LayoutBoundsFloatyWindow(capture, context, true) {

        fun menuTitles(): List<String> {
            val menu = getBubblePopMenu()
            val list = menu.contentView.findViewById<RecyclerView>(R.id.list)
            val adapter = checkNotNull(list.adapter)
            return (0 until adapter.itemCount).map { position ->
                @Suppress("UNCHECKED_CAST")
                val typed = adapter as RecyclerView.Adapter<RecyclerView.ViewHolder>
                val holder = typed.createViewHolder(list, typed.getItemViewType(position))
                typed.bindViewHolder(holder, position)
                texts(holder.itemView).joinToString(" ")
            }
        }

        fun chooseGenerateCode() = generateCode()

        private fun texts(view: View): List<String> = when (view) {
            is TextView -> listOf(view.text.toString())
            is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
            else -> emptyList()
        }

    }

    private fun isWizard(root: View) = root.findViewById<View>(R.id.wizard_hint) != null

    private fun isDialog(root: View) = (root.layoutParams as? WindowManager.LayoutParams)?.type == WindowManager.LayoutParams.TYPE_APPLICATION

    private fun roots(): List<View> {
        var views: List<View> = emptyList()
        instrumentation.runOnMainSync { views = rootsOnMainThread() }
        return views
    }

    /**
     * The root views of the windows of this process (the list Espresso reads as well); call on the main thread.
     * zh-CN: 本进程各窗口的根视图 (Espresso 读取的也是这份列表); 在主线程调用.
     */
    private fun rootsOnMainThread(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        return (field.get(instance) as List<*>).filterIsInstance<View>()
    }

    private fun waitForRoot(before: List<View>, accept: (View) -> Boolean): View? {
        var found: View? = null
        waitUntil(DIALOG_TIMEOUT_MS) {
            instrumentation.runOnMainSync {
                found = rootsOnMainThread().firstOrNull { root -> before.none { it === root } && root.isShown && accept(root) }
            }
            found != null
        }
        return found
    }

    private fun dismissTopWindow() {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        SystemClock.sleep(SETTLE_MS / 3)
    }

    private fun waitUntil(timeoutMs: Long = OPEN_TIMEOUT_MS, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            if (condition()) return true
            if (SystemClock.elapsedRealtime() > deadline) return false
            SystemClock.sleep(POLL_MS)
        }
    }

    companion object {
        const val RESULT = "inrt-slim-host-ui.json"
        private const val SCRIPT = "inrt-slim-host-ui.js"
        private const val ARCHIVE = "inrt-slim-host-ui-settings.zip"
        private const val PRESELECT = "org.autojs.plugin.inrt.slim.smoke"
        private const val TEST_COLOR = 0xFF2196F3.toInt()
        private const val SETTLE_MS = 1500L
        private const val OPEN_TIMEOUT_MS = 8000L
        private const val DIALOG_TIMEOUT_MS = 10000L
        private const val POLL_MS = 200L
        private const val NETWORK_TIMEOUT_S = 120L
    }

}
