package org.autojs.autojs.ui.explorer

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.core.pref.keys.AppearanceKeys
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileProvider
import org.autojs.autojs6.R
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 3-Tally Sheet Q288 (c): the toasts of three archive failures in the file manager with 3-Stack Archive, driven like a user
 * would: opening a file that is not an archive, renaming an entry to the name of another one, and extracting an entry whose
 * data no longer match its checksum. A plugin that sends `errorUserMessage` (3-Stack Archive 3.1.5 and later) gets its
 * sentence shown, in the host's interface language that the plugin reads from the host settings provider; with the argument
 * `archiveUserMessage.expect` set to `host` (3-Stack Archive 3.1.4, or a host built before this change) the toasts are the
 * host's reason-based texts. Runs with the host language set to Simplified Chinese and to English (restored afterwards), with
 * 3-Stack Archive installed and authorized (skipped when it is not installed). The test uses no class added by this change,
 * so the same test APK also checks an older host. Screenshots of the toasts are written to the cache directory when the
 * argument `archiveUserMessage.screenshots` is `true`.
 *
 * zh-CN: 3-Tally Sheet Q288 (c): 文件管理器中借助 3-Stack Archive 的三种压缩包失败的提示, 像用户一样操作: 打开不是压缩包的文件, 把条目改名为另一条目的名称,
 * 解压数据与校验和不符的条目. 插件发来 `errorUserMessage` 时 (3-Stack Archive 3.1.5 起) 显示这句话, 语言为插件从宿主设置 ContentProvider 读到的宿主界面语言;
 * 参数 `archiveUserMessage.expect` 为 `host` 时 (3-Stack Archive 3.1.4, 或本改动之前构建的宿主) 显示宿主按原因的文字. 宿主语言分别设为简体中文与英文
 * (结束后恢复), 需要已安装并授权 3-Stack Archive (未安装时跳过). 本测试不使用本改动新增的类, 因此同一个测试 APK 也能检查旧宿主.
 * 参数 `archiveUserMessage.screenshots` 为 `true` 时, toast 截图写入缓存目录.
 *
 * Created by Claude (Opus 5.5) on Nov 22, 2026.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerArchiveUserMessageDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private val hostLabel: CharSequence by lazy { targetContext.applicationInfo.loadLabel(targetContext.packageManager) }
    private val arguments: Bundle = InstrumentationRegistry.getArguments()
    private val expectPluginText = arguments.getString("archiveUserMessage.expect") != "host"
    private val toasts = CopyOnWriteArrayList<String>()
    private lateinit var activity: ExplorerPathMenuProbeActivity
    private lateinit var explorer: ExplorerView
    private lateinit var localized: android.content.Context
    private lateinit var directory: File
    private var owner: ProbeLifecycleOwner? = null
    private var previousAccessibilityFlags = 0
    private var savedLanguage: String? = null

    @Before
    fun setUp() {
        val installed = runCatching { targetContext.packageManager.getPackageInfo(PLUGIN_PACKAGE, 0) }.isSuccess
        assumeTrue("3-Stack Archive is not installed", installed)
        assertTrue("3-Stack Archive is not authorized in Plugin Center", PluginTrustManager.isAuthorized(targetContext, PLUGIN_PACKAGE))
        grantNotificationPermission()
        savedLanguage = AppearanceKeys.APP_LANGUAGE.storedKey()
        directory = File(targetContext.cacheDir, "archive-user-message-${UUID.randomUUID()}").apply { check(mkdirs()) }
        File(directory, NOT_AN_ARCHIVE).writeText("Plain text with a .zip name, not an archive.")
        createZip(File(directory, EDIT_ARCHIVE), mapOf("$KEPT_NAME/" to "", "$KEPT_NAME/a.txt" to "a", "$RENAMED_NAME/" to "", "$RENAMED_NAME/b.txt" to "b"))
        createDamagedZip(File(directory, DAMAGED_ARCHIVE))
        runBlocking { ExplorerActionRegistry.refresh(targetContext) }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            previousAccessibilityFlags = info.flags
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            instrumentation.uiAutomation.serviceInfo = info
        }
        instrumentation.uiAutomation.setOnAccessibilityEventListener { event ->
            if (
                event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
                event.packageName?.toString() == targetContext.packageName &&
                event.className?.toString().orEmpty().contains("Toast")
            ) {
                // The first text is the message; Android 12+ adds the app name after it. zh-CN: 第一段是消息, Android 12 起其后附有应用名.
                toasts += event.text.firstOrNull()?.toString().orEmpty()
            }
        }
        activity = instrumentation.startActivitySync(
            Intent(targetContext, ExplorerPathMenuProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as ExplorerPathMenuProbeActivity
    }

    @After
    fun tearDown() {
        if (!::directory.isInitialized) return
        instrumentation.uiAutomation.setOnAccessibilityEventListener(null)
        AppearanceKeys.APP_LANGUAGE.set(savedLanguage)
        runCatching { onMain { closeExplorer() } }
        runCatching { onMain { if (::activity.isInitialized) activity.finish() } }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            info.flags = previousAccessibilityFlags
            instrumentation.uiAutomation.serviceInfo = info
        }
        directory.deleteRecursively()
    }

    @Test
    fun archiveFailuresShowThePluginSentenceOrTheHostText() {
        val mode = if (expectPluginText) "plugin" else "host"
        listOf(
            Triple(Language.ZH_HANS, Locale.SIMPLIFIED_CHINESE, ZH_HANS_SENTENCES),
            Triple(Language.EN, Locale.ENGLISH, EN_SENTENCES),
        ).forEach { (language, locale, sentences) ->
            val tag = language.languageTag
            AppearanceKeys.APP_LANGUAGE.set(language.getKey())

            // Opening a file that is not an archive. zh-CN: 打开不是压缩包的文件.
            installExplorer(locale)
            toasts.clear()
            onMain { explorer.openFileShortcut(File(directory, NOT_AN_ARCHIVE).path) }
            val opened = awaitToast("$tag: the toast of the failed opening")
            screenshot("$mode-$tag-open")
            if (expectPluginText) {
                assertEquals("$tag: open", sentences.getValue("open"), opened)
            } else {
                assertHostTemplate("$tag: open", R.string.error_explorer_action_archive_open_failed, opened)
            }
            awaitToastsGone()
            onMain { closeExplorer() }

            // Renaming a folder to the name of another one; only folder rows of an archive have an options menu.
            // zh-CN: 把文件夹改名为另一文件夹的名称; 压缩包中只有文件夹行有选项菜单.
            installExplorer(locale)
            openArchive(EDIT_ARCHIVE) { RENAMED_NAME in dirNames() && KEPT_NAME in dirNames() && labelOf(RENAMED_NAME) != null }
            toasts.clear()
            onMain { optionsButtonOf(RENAMED_NAME).performClick() }
            clickNode("$tag: the rename item") { it.text?.toString() == localized.getString(R.string.text_rename) }
            val input = awaitNode("$tag: the name field") { it.className?.toString() == "android.widget.EditText" && it.isEditable }
            assertTrue(input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, KEPT_NAME)
            }))
            clickNode("$tag: the confirm button of the rename dialog") { it.viewIdResourceName == POSITIVE_BUTTON_ID && it.isEnabled }
            val renamed = awaitToast("$tag: the toast of the failed rename")
            screenshot("$mode-$tag-rename")
            if (expectPluginText) {
                assertEquals("$tag: rename", sentences.getValue("rename"), renamed)
            } else {
                // 3-Stack Archive 3.1.4 reports the clash as an unknown failure, 3.1.5 as a rejected request (Q295).
                // zh-CN: 3-Stack Archive 3.1.4 把重名报为未知失败, 3.1.5 报为请求被拒 (Q295).
                val hostTexts = listOf(
                    R.string.error_explorer_action_archive_request_rejected,
                    R.string.error_explorer_action_archive_modify_failed,
                ).map { res -> localized.getString(res, "", ExplorerActionProtocol.MAX_ARCHIVE_MUTATION_TARGETS) }
                assertTrue("$tag: rename: $renamed is not one of $hostTexts", renamed in hostTexts)
            }
            awaitMain("$tag: the archive keeps both names") { RENAMED_NAME in dirNames() && KEPT_NAME in dirNames() }
            awaitToastsGone()
            onMain { closeExplorer() }

            // Extracting an entry whose data no longer match its checksum. zh-CN: 解压数据与校验和不符的条目.
            installExplorer(locale)
            openArchive(DAMAGED_ARCHIVE) { DAMAGED_ENTRY in fileNames() && labelOf(DAMAGED_ENTRY) != null }
            toasts.clear()
            onMain { check(rowOf(DAMAGED_ENTRY).performLongClick()) }
            val extract = { findView(explorer) { it.contentDescription?.toString() == localized.getString(R.string.text_extract) && it.isShown && it.isEnabled } }
            awaitMain("$tag: the extract button of the selection toolbar") { extract() != null }
            onMain { checkNotNull(extract()).performClick() }
            clickNode("$tag: the confirm button of the destination chooser") { it.viewIdResourceName == POSITIVE_BUTTON_ID && it.isEnabled }
            val extracted = awaitToast("$tag: the toast of the failed extraction")
            screenshot("$mode-$tag-extract")
            if (expectPluginText) {
                assertEquals("$tag: extract", sentences.getValue("extract"), extracted)
            } else {
                assertEquals(
                    "$tag: extract",
                    localized.getString(R.string.error_explorer_action_archive_extract_failed, "", ExplorerActionProtocol.MAX_ARCHIVE_EXTRACTION_TARGETS),
                    extracted,
                )
            }
            awaitToastsGone()
            onMain { closeExplorer() }
        }
    }

    /** [text] is the host text [templateRes] with some plugin name. zh-CN: [text] 是带某个插件名的宿主文字 [templateRes]. */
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

    private fun assertHostTemplate(message: String, templateRes: Int, text: String) {
        val template = localized.getString(templateRes, "\u0000", ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST)
        val (prefix, suffix) = template.substringBefore("\u0000") to template.substringAfter("\u0000")
        assertTrue("$message: $text is not $template", text.startsWith(prefix) && text.endsWith(suffix))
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
            explorer.isAttachedToWindow && explorer.width > 0 && !explorer.isRefreshing && EDIT_ARCHIVE in fileNames()
        }
    }

    private fun openArchive(name: String, listed: () -> Boolean) {
        onMain { explorer.openFileShortcut(File(directory, name).path) }
        awaitMain("3-Stack Archive should open $name") {
            val page = explorer.currentPage
            page is ArchiveExplorerPage && page.parent == null && !explorer.isRefreshing && listed()
        }
    }

    private fun closeExplorer() {
        if (::explorer.isInitialized) {
            explorer.releasePluginResources()
            (explorer.parent as? ViewGroup)?.removeView(explorer)
        }
        owner?.registry?.currentState = Lifecycle.State.DESTROYED
        owner = null
    }

    /** Called on the main thread. zh-CN: 在主线程调用. */
    private fun fileNames(): Set<String> = explorer.explorerItemManager.let { manager ->
        (0 until manager.itemCount()).map { manager.getFileItem(it).name }.toSet()
    }

    /** Called on the main thread. zh-CN: 在主线程调用. */
    private fun dirNames(): Set<String> = explorer.explorerItemManager.let { manager ->
        (0 until manager.groupCount()).map { manager.getDirItem(it).name }.toSet()
    }

    /** The row of the file [name], called on the main thread. zh-CN: 文件 [name] 所在的行, 在主线程调用. */
    private fun rowOf(name: String): View {
        val label = checkNotNull(labelOf(name)) { "no row for $name" }
        var row: View = label
        while (!row.isLongClickable && row.parent is View) row = row.parent as View
        return row
    }

    /** The options button of the row of [name], called on the main thread. zh-CN: [name] 所在行的选项按钮, 在主线程调用. */
    private fun optionsButtonOf(name: String): View {
        var container: View = checkNotNull(labelOf(name)) { "no row for $name" }
        while (container.parent is View) {
            container = container.parent as View
            findView(container) { it.id == R.id.more && it.isShown }?.let { return it }
        }
        error("no options button for $name")
    }

    /**
     * The name label of the row of [name], which is bound off the main thread and may hide the extension; called on the main thread.
     * zh-CN: [name] 所在行的名称标签, 它在主线程之外绑定, 且可能隐藏扩展名; 在主线程调用.
     */
    private fun labelOf(name: String): View? = findView(explorer) {
        it is TextView && it.isShown && it.text?.toString().let { text -> text == name || text == name.substringBeforeLast('.') }
    }

    private fun findView(root: View, predicate: (View) -> Boolean): View? {
        if (predicate(root)) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) findView(root.getChildAt(index), predicate)?.let { return it }
        }
        return null
    }

    /** A node of any window, so that popups and dialogs are found as well. zh-CN: 在所有窗口中查找节点, 弹出菜单与对话框也能找到. */
    private fun awaitNode(what: String, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            val roots = instrumentation.uiAutomation.windows.mapNotNull { it.root } + listOfNotNull(instrumentation.uiAutomation.rootInActiveWindow)
            roots.firstNotNullOfOrNull { search(it, predicate) }?.let { return it }
            ForeignAnrDialog.dismiss(instrumentation.uiAutomation, hostLabel)
            SystemClock.sleep(100)
        }
        throw AssertionError("$what not found")
    }

    private fun search(node: AccessibilityNodeInfo, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && predicate(node)) return node
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { child -> search(child, predicate)?.let { return it } }
        }
        return null
    }

    private fun clickNode(what: String, predicate: (AccessibilityNodeInfo) -> Boolean) {
        var node: AccessibilityNodeInfo? = awaitNode(what, predicate)
        while (node != null && !node.isClickable) node = node.parent
        assertTrue("$what should accept clicks", node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun awaitToast(what: String): String {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            toasts.firstOrNull()?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("$what was not shown")
    }

    /** Lets a long toast go before the next case, so that its screenshot shows only its own. zh-CN: 等长 toast 消失后再进行下一项, 使截图只有自己的提示. */
    private fun awaitToastsGone() {
        SystemClock.sleep(4_500)
    }

    private fun screenshot(name: String) {
        if (arguments.getString("archiveUserMessage.screenshots") != "true") return
        SystemClock.sleep(400)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Could not capture $name" }
        try {
            val screenshots = File(targetContext.cacheDir, "archive-user-message-screenshots").apply { mkdirs() }
            File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun createZip(target: File, files: Map<String, String>) {
        ZipOutputStream(FileOutputStream(target)).use { output ->
            files.forEach { (name, text) ->
                output.putNextEntry(ZipEntry(name))
                output.write(text.toByteArray())
                output.closeEntry()
            }
        }
    }

    /** A stored entry with one flipped bit: listed normally, rejected by its checksum on extraction. zh-CN: 翻转一位的存储条目. */
    private fun createDamagedZip(target: File) {
        val payload = "stored data whose checksum will not match".toByteArray()
        ZipOutputStream(FileOutputStream(target)).use { output ->
            output.putNextEntry(
                ZipEntry(DAMAGED_ENTRY).apply {
                    method = ZipEntry.STORED
                    size = payload.size.toLong()
                    compressedSize = payload.size.toLong()
                    crc = CRC32().apply { update(payload) }.value
                },
            )
            output.write(payload)
            output.closeEntry()
        }
        val bytes = target.readBytes()
        val offset = (0..bytes.size - payload.size).first { start -> payload.indices.all { bytes[start + it] == payload[it] } }
        bytes[offset] = (bytes[offset].toInt() xor 0x20).toByte()
        target.writeBytes(bytes)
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

    /** The lifecycle the archive workflow runs its jobs in. zh-CN: 压缩包流程运行任务所用的生命周期. */
    private class ProbeLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        const val PLUGIN_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.stack.archive"
        const val NOT_AN_ARCHIVE = "q288-not-an-archive.zip"
        const val EDIT_ARCHIVE = "q288-edit.zip"
        const val DAMAGED_ARCHIVE = "q288-damaged.zip"
        const val KEPT_NAME = "kept"
        const val RENAMED_NAME = "renamed"
        const val DAMAGED_ENTRY = "damaged.bin"
        const val POSITIVE_BUTTON_ID = "org.autojs.autojs6:id/md_buttonDefaultPositive"
        const val TIMEOUT_MS = 30_000L

        /** The sentences of 3-Stack Archive 3.1.5 (its values-zh and values-en). zh-CN: 3-Stack Archive 3.1.5 的句子. */
        val ZH_HANS_SENTENCES = mapOf(
            "open" to "此文件不是可识别的压缩包.",
            "rename" to "已有同名的文件或文件夹.",
            "extract" to "压缩包已损坏或不完整.",
        )
        val EN_SENTENCES = mapOf(
            "open" to "This file is not a recognized archive.",
            "rename" to "A file or folder with this name already exists.",
            "extract" to "The archive is damaged or incomplete.",
        )
    }
}
