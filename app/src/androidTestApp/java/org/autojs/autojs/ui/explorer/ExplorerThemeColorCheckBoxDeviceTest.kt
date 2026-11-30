package org.autojs.autojs.ui.explorer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.RadioButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.SettingKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileProvider
import org.autojs.autojs.model.explorer.ExplorerShortcutClickAction
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import org.autojs.autojs.theme.dialog.ControlColorContrast

/**
 * The check boxes and radio buttons of the file manager dialogs and popup menus follow the theme color, adjusted for
 * contrast with the background (docs/multi-column/ROADMAP.md P7.2, Q6 (a), T14): "Don't ask again" of the "Ask every
 * time" dialog of the favorites, the choices of the dialog of the filename encoding of an archive, and "Record folders"
 * in the "More" menu of the recent items, in day and night mode, with a dark and a light theme color, and again after the
 * theme color changes. Each widget is checked by its tint and by the pixels it draws (the checked color is there, the
 * fixed accent color #03A9F4 is not). Screenshots: -e explorerThemeColor.screenshots true (target app cache,
 * explorer-theme-color-screenshots).
 *
 * zh-CN: 文件管理器对话框与弹出菜单中的复选框与单选按钮跟随主题色, 并按背景调整对比度 (docs/multi-column/ROADMAP.md P7.2, Q6 (a), T14):
 * 收藏夹 "每次询问" 对话框的 "不再询问", 压缩包文件名编码对话框的选项, 最近访问 "更多" 菜单中的 "记录文件夹"; 覆盖日间与夜间模式,
 * 深色与浅色主题色, 以及主题色改变之后. 每个控件都核对着色与实际绘制的像素 (有勾选色, 没有固定强调色 #03A9F4).
 * 截图: -e explorerThemeColor.screenshots true (目标应用缓存目录 explorer-theme-color-screenshots).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class ExplorerThemeColorCheckBoxDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private lateinit var activity: ExplorerPathMenuProbeActivity
    private lateinit var explorer: ExplorerView
    private lateinit var directory: File
    private lateinit var savedThemeColor: ThemeColor
    private val savedSettings = mutableListOf<SavedSetting>()

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
        listOf(
            ExplorerKeys.EXPLORER_FAVORITES, ExplorerKeys.EXPLORER_RECENT_ITEMS, ExplorerKeys.EXPLORER_RECENT_HISTORY,
            ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES, ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION,
        ).forEach { savedSettings += SavedSetting(it) }
        ExplorerKeys.EXPLORER_FAVORITES.set(emptyList())
        directory = File(targetContext.cacheDir, "explorer-theme-color-${UUID.randomUUID()}").apply { check(mkdir()) }
        activity = instrumentation.startActivitySync(
            Intent(targetContext, ExplorerPathMenuProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as ExplorerPathMenuProbeActivity
    }

    @After
    fun tearDown() {
        if (::explorer.isInitialized) dismissAll()
        onMain { if (::activity.isInitialized) activity.finish() }
        onMain { ThemeColorManager.setThemeColor(savedThemeColor) }
        savedSettings.forEach { it.restore() }
        if (::directory.isInitialized) directory.deleteRecursively()
    }

    @Test
    fun dontAskAgainOfTheAskDialogFollowsTheThemeColor() = eachCase { case ->
        ExplorerKeys.setShortcutClickAction(ExplorerShortcutClickAction.ASK)
        assertTrue(onMain { ExplorerFavoriteToggle.toggle(explorer, explorer.currentPageState.page) })
        openMenu()
        onMain { panelView().findViewById<View>(R.id.explorer_menu_favorites).performClick() }
        val row = awaitMain("$case: the favorites should list the directory") { shortcutRowOf(directory.name) }
        onMain { row.performClick() }
        val box = awaitMain("$case: the ask dialog should show \"Don't ask again\"") {
            windowRoots().firstNotNullOfOrNull { it.findViewById<CheckBox>(com.afollestad.materialdialogs.R.id.md_promptCheckbox)?.takeIf(View::isShown) }
        }
        assertTint(case, "\"Don't ask again\"", box, dialogColors(box))
        onMain { box.performClick() }
        assertDrawn(case, "\"Don't ask again\" (checked)", box, checked(dialogColors(box)))
        screenshot("ask-$case")
    }

    @Test
    fun choicesOfTheFilenameEncodingDialogFollowTheThemeColor() = eachCase { case ->
        val dialog = onMain { filenameEncodingDialog(explorer.context, listOf("Default", "UTF-8", "GBK"), 1).show() }
        try {
            val radios = awaitMain("$case: the encoding dialog should list three choices") {
                descendants(dialog.view).filterIsInstance<RadioButton>().filter { it.id == com.afollestad.materialdialogs.R.id.md_control && it.isShown }
                    .takeIf { it.size == 3 }
            }
            radios.forEachIndexed { index, radio ->
                assertEquals("$case: only the selected choice is checked", index == 1, onMain { radio.isChecked })
                assertTint(case, "choice $index", radio, dialogColors(radio))
            }
            assertDrawn(case, "the selected choice", radios[1], checked(dialogColors(radios[1])))
            screenshot("encoding-$case")
        } finally {
            onMain { dialog.dismiss() }
        }
    }

    @Test
    fun recordFoldersOfTheRecentItemsMenuFollowsTheThemeColor() = eachCase { case ->
        ExplorerKeys.EXPLORER_RECENT_HISTORY.set(true)
        ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.set(true)
        openMenu()
        onMain { panelView().findViewById<View>(R.id.explorer_menu_recent).performClick() }
        val overflow = awaitMain("$case: the recent items page should show") {
            panelView().findViewById<View>(R.id.explorer_shortcut_overflow)?.takeIf { it.isShown && it.width > 0 }
        }
        val before = windowRoots()
        onMain { overflow.performClick() }
        val box = awaitMain("$case: the menu should show \"Record folders\" with a check box") {
            windowRoots().filter { it !in before }.flatMap(::descendants).filterIsInstance<CheckBox>().firstOrNull { it.isShown && it.width > 0 }
        }
        val drawable = onMain { box.buttonDrawable }
        assertTrue("$case: the check box should draw ExplorerThemeColorCheckBoxDrawable, not $drawable", drawable is ExplorerThemeColorCheckBoxDrawable)
        val expected = onMain { ExplorerThemeColorCheckBoxDrawable.colorsFor(box.context.getColor(R.color.window_background), ThemeColorManager.colorPrimary) }
        val actual = requireNotNull((drawable as ExplorerThemeColorCheckBoxDrawable).colors)
        listOf(CHECKED, UNCHECKED).forEach { state ->
            assertEquals("$case: tint for ${state.toList()}", expected.getColorForState(state, 0), actual.getColorForState(state, 1))
        }
        assertTrue("$case: \"Record folders\" should be checked", onMain { box.isChecked })
        assertDrawn(case, "\"Record folders\" (checked)", box, expected.getColorForState(CHECKED, 0))
        screenshot("recent-menu-$case")
    }

    /**
     * Runs [block] in day and night mode with a dark and a light theme color, the theme color changing between the runs
     * while the activity stays.
     * zh-CN: 在日间与夜间模式下分别以深色与浅色主题色运行 [block], 各轮之间 Activity 不变, 主题色改变.
     */
    private fun eachCase(block: (String) -> Unit) {
        listOf(false, true).forEach { night ->
            THEME_COLORS.forEach { (name, color) ->
                val case = "${if (night) "night" else "day"}-$name"
                onMain { ThemeColorManager.setThemeColor(color) }
                ExplorerKeys.EXPLORER_FAVORITES.set(emptyList())
                installExplorer(night)
                try {
                    block(case)
                } finally {
                    dismissAll()
                }
            }
        }
    }

    /** The checked / unchecked colors of the dialogs (DialogWidgetColors.choiceColors). */
    private fun dialogColors(view: View): Pair<Int, Int> = onMain {
        val background = MaterialDialog.getDefaultBackgroundColor(view.context)
        ColorUtils.adjustColorForContrast(background, ThemeColorManager.colorPrimary, 3.0) to
            ControlColorContrast.unchecked(ThemeColorManager.colorPrimary, background)
    }

    private fun checked(colors: Pair<Int, Int>) = colors.first

    private fun assertTint(case: String, name: String, button: CompoundButton, expected: Pair<Int, Int>) {
        val tint: ColorStateList? = onMain { button.buttonTintList }
        assertTrue("$case: $name should be tinted", tint != null)
        assertEquals("$case: $name checked color", hex(expected.first), hex(tint!!.getColorForState(CHECKED, 0)))
        assertEquals("$case: $name unchecked color", hex(expected.second), hex(tint.getColorForState(UNCHECKED, 0)))
        assertFalse("$case: $name should not keep the accent color", tint.getColorForState(CHECKED, 0) == ACCENT)
    }

    /**
     * The button draws [color] (opaque, within a few levels per channel) and nothing near the fixed accent color.
     * zh-CN: 按钮绘制出 [color] (不透明, 各通道误差在几级以内), 并且没有接近固定强调色的像素.
     */
    private fun assertDrawn(case: String, name: String, button: CompoundButton, color: Int) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var pixels = IntArray(0)
        while (SystemClock.elapsedRealtime() < deadline) {
            pixels = onMain {
                button.jumpDrawablesToCurrentState()
                val bitmap = Bitmap.createBitmap(button.width, button.height, Bitmap.Config.ARGB_8888)
                try {
                    button.draw(Canvas(bitmap))
                    IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
                } finally {
                    bitmap.recycle()
                }
            }
            if (pixels.any { near(it, color) }) break
            SystemClock.sleep(100)
        }
        assertTrue("$case: $name should draw ${hex(color)}; drawn: ${pixels.filter { Color.alpha(it) > 250 }.distinct().take(8).map(::hex)}", pixels.any { near(it, color) })
        assertFalse("$case: $name should not draw the accent color", pixels.any { near(it, ACCENT) })
    }

    private fun near(pixel: Int, color: Int) = Color.alpha(pixel) > 250 &&
        abs(Color.red(pixel) - Color.red(color)) <= 6 && abs(Color.green(pixel) - Color.green(color)) <= 6 && abs(Color.blue(pixel) - Color.blue(color)) <= 6

    private fun installExplorer(night: Boolean) {
        val configuration = Configuration(targetContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        onMain {
            val context = ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
            explorer = ExplorerView(context).apply {
                setExplorer(Explorer(ExplorerFileProvider(), 0), ExplorerDirPage.createRoot(directory))
            }
            activity.showExplorer(explorer)
        }
        awaitTrue("The Explorer should attach and finish its first directory load") {
            explorer.isAttachedToWindow && explorer.width > 0 && !explorer.isRefreshing
        }
    }

    private fun openMenu() {
        onMain { explorer.findViewById<View>(R.id.explorer_path_more).performClick() }
        awaitTrue("The path menu should open") {
            runCatching { panelView().findViewById<View>(R.id.explorer_menu_favorites).let { it.isShown && it.width > 0 } }.getOrDefault(false)
        }
    }

    private fun panelView(): View {
        val pathMenu = ExplorerView::class.java.getDeclaredField("mPathMenu").apply { isAccessible = true }.get(explorer)
        val popup = checkNotNull(pathMenu).javaClass.getDeclaredField("popup").apply { isAccessible = true }.get(pathMenu) as android.widget.PopupWindow
        return popup.contentView
    }

    /** The clickable part of the shortcut row named [name]. zh-CN: 名为 [name] 的快捷行中可点击的部分. */
    private fun shortcutRowOf(name: String): View? {
        val list = panelView().findViewById<RecyclerView>(R.id.explorer_shortcut_list)?.takeIf { it.isShown } ?: return null
        return (0 until list.childCount).map(list::getChildAt).firstOrNull { row ->
            descendants(row).any { it is TextView && it.text.toString() == name }
        }?.let { it.findViewById(R.id.item) ?: it }
    }

    /** Back until no dialog, popup or path menu is left. zh-CN: 连续返回, 直到没有对话框, 弹出菜单与路径菜单. */
    private fun dismissAll() {
        repeat(6) {
            val open = onMain {
                explorer.findViewById<View>(R.id.explorer_path_more).isSelected ||
                    WindowInspector.getGlobalWindowViews().any { it.isShown && it !== activity.window.decorView }
            }
            if (!open) return
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            SystemClock.sleep(400)
        }
    }

    private fun windowRoots(): List<View> = onMain { WindowInspector.getGlobalWindowViews().filter { it.isShown } }

    private fun descendants(root: View): List<View> = buildList {
        fun collect(view: View) {
            add(view)
            if (view is ViewGroup) (0 until view.childCount).forEach { collect(view.getChildAt(it)) }
        }
        collect(root)
    }

    /** Enabled with -e explorerThemeColor.screenshots true. zh-CN: 加 -e explorerThemeColor.screenshots true 时截图. */
    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("explorerThemeColor.screenshots") != "true") return
        SystemClock.sleep(400)
        // A busy emulator sometimes returns no frame; the screenshots are evidence, not assertions.
        // zh-CN: 繁忙的模拟器偶尔取不到画面; 截图只作证据, 不作断言.
        val bitmap = (1..5).firstNotNullOfOrNull { attempt ->
            instrumentation.uiAutomation.takeScreenshot().also { if (it == null) SystemClock.sleep(300L * attempt) }
        }
        if (bitmap == null) {
            Log.w(TAG, "Could not capture $name")
            return
        }
        try {
            val screenshots = File(targetContext.cacheDir, "explorer-theme-color-screenshots").apply { mkdirs() }
            File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun <T : Any> awaitMain(message: String, find: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            onMain { runCatching(find).getOrNull() }?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError(message)
    }

    private fun awaitTrue(message: String, condition: () -> Boolean) {
        awaitMain(message) { condition().takeIf { it } }
    }

    private fun <T> onMain(block: () -> T): T {
        // Finders run by awaitMain are already on the main thread and use helpers that call onMain; runOnMainSync would
        // throw there, and awaitMain would swallow it and wait until the timeout.
        // zh-CN: awaitMain 的查找函数已在主线程运行, 其中的辅助函数又会调用 onMain; 在主线程调用 runOnMainSync 会抛出异常,
        // 被 awaitMain 吞掉后一直等到超时.
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private fun hex(color: Int) = String.format("#%08X", color)

    /** A setting as found before the test, put back after it. zh-CN: 测试前的设置, 测试后还原. */
    private class SavedSetting(setting: SettingKey<*>) {
        @Suppress("UNCHECKED_CAST")
        private val key = setting as SettingKey<Any>
        private val stored = key.isStored()
        private val value = if (stored) key.get() else null
        fun restore() = if (stored) key.set(value) else key.remove()
    }

    private companion object {
        const val TAG = "ExplorerThemeColorTest"
        const val TIMEOUT_MS = 20_000L

        /** The fixed accent color the widgets showed before (colorAccent). zh-CN: 此前控件显示的固定强调色 (colorAccent). */
        val ACCENT = Color.parseColor("#03A9F4")

        val CHECKED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
        val UNCHECKED = intArrayOf(android.R.attr.state_enabled)

        // Indigo keeps its color on both backgrounds; amber is lightened or darkened for contrast.
        // zh-CN: 靛蓝在两种背景上都保持原色; 琥珀色会为对比度变暗或变亮.
        val THEME_COLORS = listOf("indigo" to Color.parseColor("#FF3F51B5"), "amber" to Color.parseColor("#FFFFC107"))
    }
}
