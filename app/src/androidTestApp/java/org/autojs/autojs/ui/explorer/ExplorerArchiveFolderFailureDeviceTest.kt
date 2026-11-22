package org.autojs.autojs.ui.explorer

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ForeignAnrDialog
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileProvider
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 3-Tally Sheet Q287 (a): a folder of an archive opened by 3-Stack Archive that cannot be listed, here because the plugin
 * process was stopped after the archive opened, shows the directory access panel for archives: the title "Unable to read this
 * folder in the archive", the location as the archive name and the folder names (not the synthetic `archive-session://` path),
 * the text of the cause (a lost connection) instead of the English exception message, and the buttons "Reopen archive" and
 * "Back". "Reopen archive" opens the archive again and returns to the same folder; "Back" goes up one level and leaves the
 * archive at its root. Runs in Simplified Chinese and in English (an override configuration of the Explorer's context), with
 * 3-Stack Archive installed and authorized (skipped when it is not installed). Screenshots of the panels are written to the
 * cache directory when the argument `archiveFolderFailure.screenshots` is `true`.
 *
 * zh-CN: 3-Tally Sheet Q287 (a): 3-Stack Archive 打开的压缩包中的文件夹无法列出时 (这里是压缩包打开后插件进程被结束), 显示压缩包专用的目录访问面板:
 * 标题 "无法读取压缩包中的这个文件夹", 位置为压缩包名加各级文件夹名 (不是合成的 `archive-session://` 路径), 显示原因 (连接断开) 的文字而不是英文异常信息,
 * 按钮为 "重新打开压缩包" 与 "返回". "重新打开压缩包" 重新打开压缩包并回到同一文件夹; "返回" 回上一级, 在压缩包根目录时离开压缩包. 以简体中文与英文
 * (Explorer 上下文的覆盖配置) 各运行一次, 需要已安装并授权 3-Stack Archive (未安装时跳过). 参数 `archiveFolderFailure.screenshots` 为 `true` 时,
 * 面板截图写入缓存目录.
 *
 * Created by Claude (Opus 5.5) on Nov 22, 2026.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerArchiveFolderFailureDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private val hostLabel: CharSequence by lazy { targetContext.applicationInfo.loadLabel(targetContext.packageManager) }
    private lateinit var activity: ExplorerPathMenuProbeActivity
    private lateinit var explorer: ExplorerView
    private lateinit var localized: Context
    private lateinit var directory: File
    private lateinit var archive: File
    private var owner: ProbeLifecycleOwner? = null
    private var previousAccessibilityFlags = 0

    @Before
    fun setUp() {
        val installed = runCatching { targetContext.packageManager.getPackageInfo(PLUGIN_PACKAGE, 0) }.isSuccess
        assumeTrue("3-Stack Archive is not installed", installed)
        assertTrue("3-Stack Archive is not authorized in Plugin Center", PluginTrustManager.isAuthorized(targetContext, PLUGIN_PACKAGE))
        grantNotificationPermission()
        directory = File(targetContext.cacheDir, "archive-folder-failure-${UUID.randomUUID()}").apply { check(mkdirs()) }
        archive = createArchive(File(directory, ARCHIVE_NAME))
        runBlocking { ExplorerActionRegistry.refresh(targetContext) }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            previousAccessibilityFlags = info.flags
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            instrumentation.uiAutomation.serviceInfo = info
        }
        activity = instrumentation.startActivitySync(
            Intent(targetContext, ExplorerPathMenuProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as ExplorerPathMenuProbeActivity
    }

    @After
    fun tearDown() {
        if (!::directory.isInitialized) return
        runCatching { onMain { closeExplorer() } }
        runCatching { onMain { if (::activity.isInitialized) activity.finish() } }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            info.flags = previousAccessibilityFlags
            instrumentation.uiAutomation.serviceInfo = info
        }
        directory.deleteRecursively()
    }

    @Test
    fun aFolderThatCannotBeListedOffersToReopenTheArchiveOrToGoBack() {
        listOf("zh-Hans" to Locale.SIMPLIFIED_CHINESE, "en" to Locale.ENGLISH).forEach { (tag, locale) ->
            installExplorer(locale)
            openArchive()

            // The plugin process ends after the archive opened; the session can no longer list a folder.
            // zh-CN: 压缩包打开后插件进程结束; 会话再也无法列出文件夹.
            stopPlugin()
            click(text = FOLDER)
            val folderPanel = awaitPanel("$tag: the panel of the folder")
            assertPanel(tag, folderPanel, "$ARCHIVE_NAME/$FOLDER")
            screenshot("$tag-archive-folder-panel")

            // "Reopen archive": the same folder, listed by the new session. zh-CN: "重新打开压缩包": 回到同一文件夹, 由新会话列出.
            clickButton(R.id.explorer_access_primary)
            awaitMain("$tag: reopening returns to the folder") {
                val page = explorer.currentPage
                page is ArchiveExplorerPage && page.name == FOLDER && !explorer.isRefreshing && listIsShown() &&
                    fileNames() == setOf(FOLDER_FILE)
            }
            assertTrue("$tag: Back goes up from the restored folder", onMain { explorer.canGoBack() })

            // "Back": up to the root of the archive, then out of it. zh-CN: "返回": 回到压缩包根目录, 再离开压缩包.
            stopPlugin()
            onMain { explorer.reload() }
            assertPanel(tag, awaitPanel("$tag: the panel after the plugin stopped again"), "$ARCHIVE_NAME/$FOLDER")
            clickButton(R.id.explorer_access_secondary)
            awaitMain("$tag: Back shows the root of the archive") {
                val page = explorer.currentPage
                page is ArchiveExplorerPage && page.parent == null && panelIsShown()
            }
            val rootPanel = panelMessage()
            assertPanel(tag, rootPanel, ARCHIVE_NAME)
            assertFalse("$tag: the root shows no folder name: $rootPanel", rootPanel.contains("$ARCHIVE_NAME/"))
            clickButton(R.id.explorer_access_secondary)
            awaitMain("$tag: Back at the root leaves the archive") {
                explorer.currentPage.path == directory.path && !explorer.isRefreshing && listIsShown() && ARCHIVE_NAME in fileNames()
            }
            onMain { closeExplorer() }
        }
    }

    /**
     * On Android 13+ a fresh install of the debug host asks for the notification permission once it comes to the foreground:
     * LeakCanary starts its RequestPermissionActivity, which opens the system permission dialog. The dialog becomes the active
     * window and covers the Explorer, so the permission is granted before the probe activity starts.
     *
     * zh-CN: Android 13 起, 新安装的 debug 宿主来到前台时会请求通知权限: LeakCanary 启动它的 RequestPermissionActivity, 再由它打开系统的权限对话框.
     * 这个对话框成为活动窗口并盖住 Explorer, 所以在启动探针活动之前先授予该权限.
     */
    private fun grantNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun assertPanel(tag: String, message: String, location: String) {
        val title = localized.getString(R.string.text_explorer_access_archive_failed, "").substringBefore("\n")
        val cause = localized.getString(R.string.error_explorer_action_archive_connection_lost)
        assertTrue("$tag: title in $message", message.startsWith(title))
        assertTrue("$tag: location $location in $message", message.contains(location))
        assertTrue("$tag: the cause in $message", message.contains(cause))
        listOf("archive-session://", "Archive session", "Exception", "closed").forEach { english ->
            assertFalse("$tag: $english in $message", message.contains(english))
        }
        assertEquals(localized.getString(R.string.text_explorer_access_reopen_archive), buttonText(R.id.explorer_access_primary))
        assertEquals(localized.getString(R.string.text_back), buttonText(R.id.explorer_access_secondary))
        assertFalse(
            "$tag: no access methods inside an archive",
            listOf(buttonText(R.id.explorer_access_primary), buttonText(R.id.explorer_access_secondary))
                .contains(localized.getString(R.string.text_explorer_access_options)),
        )
    }

    private fun installExplorer(locale: Locale) {
        val configuration = Configuration(targetContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        onMain {
            val probeOwner = ProbeLifecycleOwner().also { owner = it }
            probeOwner.registry.currentState = Lifecycle.State.RESUMED
            localized = ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
            explorer = ExplorerView(localized).apply {
                setViewTreeLifecycleOwner(probeOwner)
                setExplorer(Explorer(ExplorerFileProvider(), 0), ExplorerDirPage.createRoot(directory))
                setPluginActionProvider(ExplorerSurface.MAIN_FILES, ExplorerActionRegistry)
            }
            activity.showExplorer(explorer)
        }
        awaitMain("The Explorer should attach and list the directory") {
            explorer.isAttachedToWindow && explorer.width > 0 && !explorer.isRefreshing && ARCHIVE_NAME in fileNames()
        }
    }

    private fun openArchive() {
        onMain { explorer.openFileShortcut(archive.path) }
        awaitMain("3-Stack Archive should open the archive") {
            val page = explorer.currentPage
            page is ArchiveExplorerPage && page.parent == null && !explorer.isRefreshing && listIsShown() &&
                directoryNames() == listOf(FOLDER)
        }
    }

    private fun closeExplorer() {
        if (::explorer.isInitialized) {
            explorer.releasePluginResources()
            (explorer.parent as? android.view.ViewGroup)?.removeView(explorer)
        }
        owner?.registry?.currentState = Lifecycle.State.DESTROYED
        owner = null
    }

    private fun stopPlugin() {
        instrumentation.uiAutomation.executeShellCommand("am force-stop $PLUGIN_PACKAGE").close()
        // The death notification of the session's Binder arrives on another thread. zh-CN: 会话 Binder 的死亡通知在其他线程到达.
        SystemClock.sleep(1_500)
    }

    private fun awaitPanel(message: String): String {
        awaitMain(message) { panelIsShown() && !explorer.isRefreshing }
        return panelMessage()
    }

    private fun panelIsShown() = explorer.findViewById<View>(R.id.explorer_access_error).visibility == View.VISIBLE

    private fun listIsShown() = !panelIsShown() && explorer.findViewById<View>(R.id.explorer_item_list).visibility == View.VISIBLE

    private fun panelMessage(): String = onMain { explorer.findViewById<TextView>(R.id.explorer_access_error_message).text.toString() }

    private fun buttonText(id: Int): String = onMain { explorer.findViewById<Button>(id).text.toString() }

    /** Called on the main thread. zh-CN: 在主线程调用. */
    private fun fileNames(): Set<String> = explorer.explorerItemManager.let { manager ->
        (0 until manager.itemCount()).map { manager.getFileItem(it).name }.toSet()
    }

    /** Called on the main thread. zh-CN: 在主线程调用. */
    private fun directoryNames(): List<String> = explorer.explorerItemManager.let { manager ->
        (0 until manager.groupCount()).map { manager.getDirItem(it).name }
    }

    private fun clickButton(id: Int) {
        assertTrue(onMain { explorer.findViewById<Button>(id).let { it.isShown && it.isEnabled } })
        val node = awaitNode("button ${targetContext.resources.getResourceEntryName(id)}") { root ->
            root.findAccessibilityNodeInfosByViewId(targetContext.resources.getResourceName(id)).firstOrNull { it.isVisibleToUser }
        }
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    /** Clicks the row showing [text], as a user would. zh-CN: 像用户一样点按显示 [text] 的行. */
    private fun click(text: String) {
        val node = awaitNode("row $text") { root ->
            root.findAccessibilityNodeInfosByText(text).firstOrNull { it.text?.toString() == text && it.isVisibleToUser }
        }
        var clickable: AccessibilityNodeInfo? = node
        while (clickable != null && !clickable.isClickable) clickable = clickable.parent
        assertTrue("row $text should accept clicks", clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun awaitNode(what: String, find: (AccessibilityNodeInfo) -> AccessibilityNodeInfo?): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.uiAutomation.rootInActiveWindow?.let(find)?.let { return it }
            ForeignAnrDialog.dismiss(instrumentation.uiAutomation, hostLabel)
            SystemClock.sleep(100)
        }
        throw AssertionError("$what not found")
    }

    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("archiveFolderFailure.screenshots") != "true") return
        SystemClock.sleep(500)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Could not capture $name" }
        try {
            val screenshots = File(targetContext.cacheDir, "archive-folder-failure-screenshots").apply { mkdirs() }
            File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun createArchive(target: File): File {
        ZipOutputStream(FileOutputStream(target)).use { output ->
            output.putNextEntry(ZipEntry("$FOLDER/"))
            output.closeEntry()
            output.putNextEntry(ZipEntry("$FOLDER/$FOLDER_FILE"))
            output.write("inside the folder".toByteArray())
            output.closeEntry()
            output.putNextEntry(ZipEntry(ROOT_FILE))
            output.write("at the root".toByteArray())
            output.closeEntry()
        }
        return target
    }

    private fun awaitMain(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (onMain(condition)) return
            SystemClock.sleep(50)
        }
        throw AssertionError(message)
    }

    private fun <T> onMain(block: () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    /** The lifecycle the archive workflow runs its jobs in, as the main activity would give it. zh-CN: 压缩包流程运行任务所用的生命周期. */
    private class ProbeLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        const val PLUGIN_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.stack.archive"
        const val ARCHIVE_NAME = "q287-sample.zip"
        const val FOLDER = "docs"
        const val FOLDER_FILE = "inner.txt"
        const val ROOT_FILE = "root.txt"
        const val TIMEOUT_MS = 30_000L
    }
}
