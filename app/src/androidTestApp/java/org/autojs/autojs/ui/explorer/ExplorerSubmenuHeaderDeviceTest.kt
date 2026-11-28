package org.autojs.autojs.ui.explorer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Point
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.ListView
import android.widget.TextView
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileProvider
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * The submenu header titles of the file and directory "More" menus of the file manager follow the theme color with a
 * contrast of at least 4.5 to the popup background (docs/multi-column/ROADMAP.md P7.3, T14): the "More" submenu of a file
 * row and of a directory row, in day and night mode, with a dark and a light theme color, the theme color changing while
 * the activity stays. The header text carries the color as a span, and the drawn header shows it on the drawn background,
 * not the fixed accent color #03A9F4. Plugin groups and "AutoJs4" go through the same code ([ExplorerOptionsMenu.headerTitle]).
 * Screenshots: -e explorerSubmenuHeader.screenshots true (target app cache, explorer-submenu-header-screenshots).
 *
 * zh-CN: 文件管理器文件与目录 "更多" 菜单的子菜单标题跟随主题色, 与弹出菜单背景的对比度至少为 4.5 (docs/multi-column/ROADMAP.md P7.3, T14):
 * 覆盖文件行与目录行的 "更多" 子菜单, 日间与夜间模式, 深色与浅色主题色, 以及 Activity 不变时主题色改变. 标题文字以 span 携带颜色,
 * 绘制出的标题在绘制出的背景上显示该颜色, 而不是固定强调色 #03A9F4. 插件分组与 "AutoJs4" 走同一段代码 ([ExplorerOptionsMenu.headerTitle]).
 * 截图: -e explorerSubmenuHeader.screenshots true (目标应用缓存目录 explorer-submenu-header-screenshots).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class ExplorerSubmenuHeaderDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private lateinit var activity: ExplorerPathMenuProbeActivity
    private lateinit var explorer: ExplorerView
    private lateinit var directory: File
    private lateinit var savedThemeColor: ThemeColor
    private var savedCustomization: ExplorerMenuCustomization? = null

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
        // The default layout has the "More" group. zh-CN: 默认布局含有 "更多" 分组.
        savedCustomization = ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION.takeIf { it.isStored() }?.get()
        ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION.remove()
        directory = File(targetContext.cacheDir, "explorer-submenu-header-${UUID.randomUUID()}").apply { check(mkdir()) }
        File(directory, FILE_NAME).writeText("console.log(1);\n")
        check(File(directory, DIRECTORY_NAME).mkdir())
        instrumentation.startActivitySync(
            Intent(targetContext, ExplorerPathMenuProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    @After
    fun tearDown() {
        if (::explorer.isInitialized) dismissAll()
        onMain { if (::activity.isInitialized) activity.finish() }
        onMain { ThemeColorManager.setThemeColor(savedThemeColor) }
        savedCustomization?.let { ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION.set(it) }
        if (::directory.isInitialized) directory.deleteRecursively()
    }

    @Test
    fun moreSubmenuHeaderOfAFileRowFollowsTheThemeColor() = eachCase { case -> checkMoreHeader("file-$case", FILE_NAME) }

    @Test
    fun moreSubmenuHeaderOfADirectoryRowFollowsTheThemeColor() = eachCase { case -> checkMoreHeader("directory-$case", DIRECTORY_NAME) }

    private fun checkMoreHeader(case: String, rowName: String) {
        assumeFalse("Submenus cascade beside their menu, without a header, on this display", onMain { cascadingSubmenus() })
        val title = onMain { explorer.context.getString(R.string.text_explorer_menu_more) }
        val more = awaitMain("$case: the row $rowName should show its \"More\" button") { moreButtonOf(rowName) }
        val before = windowRoots()
        onMain { more.performClick() }
        // "More" is the last item of the row menu, below the part a short display shows (360 x 640dp), so it is found in
        // the adapter and scrolled to. zh-CN: "更多" 是行菜单的最后一项, 在较矮的屏幕 (360 x 640dp) 上位于可见部分之下, 因此从
        // 适配器中查找并滚动到该项.
        val (menuRoot, list) = awaitMain("$case: the row menu should open with \"$title\"") {
            windowRoots().filter { it !in before }.firstNotNullOfOrNull { root ->
                descendants(root).filterIsInstance<ListView>().firstOrNull { positionOf(it, title) >= 0 }?.let { root to it }
            }
        }
        val position = onMain { positionOf(list, title).also(list::setSelection) }
        val item = awaitMain("$case: the row menu should scroll to \"$title\"") {
            (0 until list.childCount).map(list::getChildAt).firstOrNull { row ->
                list.getPositionForView(row) == position && row.isShown && row.height > 0 && !list.isLayoutRequested
            }
        }
        onMain { list.performItemClick(item, position, list.getItemIdAtPosition(position)) }
        val (submenuRoot, header) = awaitMain("$case: the \"$title\" submenu should open with its header") {
            windowRoots().filter { it !in before && it !== menuRoot }.firstNotNullOfOrNull { root ->
                descendants(root).filterIsInstance<TextView>().firstOrNull { it.isShown && it.width > 0 && it.text.toString() == title }?.let { root to it }
            }
        }
        awaitSettled(case, submenuRoot, header)
        val text = onMain { header.text }
        assertTrue("$case: the header should carry its color as a span, not ${text.javaClass.name}", text is Spanned)
        val spans = (text as Spanned).getSpans(0, text.length, ForegroundColorSpan::class.java)
        assertEquals("$case: one color span", 1, spans.size)
        assertEquals("$case: the span covers the whole title", 0 to text.length, text.getSpanStart(spans[0]) to text.getSpanEnd(spans[0]))
        val color = spans[0].foregroundColor
        val expected = onMain { ExplorerOptionsMenu.headerTitleColor(explorer.context) }
        assertEquals("$case: header color", hex(expected), hex(color))

        val (background, drawn) = drawHeader(submenuRoot, header)
        val night = case.contains("night")
        assertEquals("$case: the popup background ${hex(background)} should match the mode", night, ColorUtils.isLuminanceDark(background))
        val contrast = calculateContrast(color, background)
        Log.i(TAG, "$case: header ${hex(color)} on ${hex(background)}, contrast ${"%.2f".format(contrast)}")
        assertTrue("$case: contrast of ${hex(color)} on ${hex(background)} is $contrast", contrast >= ExplorerOptionsMenu.HEADER_TITLE_CONTRAST - 0.05)
        assertTrue("$case: the header should draw ${hex(color)}; drawn: ${drawn.distinct().take(8).map(::hex)}", drawn.any { near(it, color) })
        assertFalse("$case: the header should not draw the accent color", drawn.any { near(it, ACCENT) })
        screenshot("more-header-$case")
    }

    /**
     * Waits until the enter transition of the submenu has finished: the header lies inside its window and keeps its place
     * over consecutive polls. While the popup still slides in, the header can lie above the window, and drawing it then
     * failed with "y must be >= 0".
     * zh-CN: 等待子菜单的进入动画结束: 标题位于窗口之内, 且连续几次轮询位置不变. 弹出菜单仍在滑入时, 标题可能位于窗口上方,
     * 此时绘制会以 "y must be >= 0" 失败.
     */
    private fun awaitSettled(case: String, root: View, header: TextView) {
        var last: Pair<Int, Int>? = null
        var stable = 0
        awaitTrue("$case: the submenu should settle inside its window") {
            val rootLocation = IntArray(2).also(root::getLocationInWindow)
            val headerLocation = IntArray(2).also(header::getLocationInWindow)
            val offset = headerLocation[0] - rootLocation[0] to headerLocation[1] - rootLocation[1]
            val inside = offset.first >= 0 && offset.second >= 0 &&
                offset.first + header.width <= root.width && offset.second + header.height <= root.height
            stable = if (inside && offset == last) stable + 1 else 0
            last = offset
            stable >= 3
        }
    }

    /**
     * The submenu window drawn to a bitmap: the background of the header (its most frequent pixel, as the title covers
     * fewer pixels; a fixed point beside the text can fall on an anti-aliased edge of the first letter), and the pixels
     * of the header.
     * zh-CN: 把子菜单窗口绘制到位图: 标题的背景 (标题区域中出现最多的像素, 因为文字占的像素较少; 文字旁的固定取样点可能落在首字母的
     * 抗锯齿边缘上), 以及标题区域的像素.
     */
    private fun drawHeader(root: View, header: TextView): Pair<Int, IntArray> = onMain {
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        try {
            root.draw(Canvas(bitmap))
            val rootLocation = IntArray(2).also(root::getLocationInWindow)
            val headerLocation = IntArray(2).also(header::getLocationInWindow)
            val left = headerLocation[0] - rootLocation[0]
            val top = headerLocation[1] - rootLocation[1]
            val width = header.width.coerceAtMost(bitmap.width - left)
            val height = header.height.coerceAtMost(bitmap.height - top)
            val pixels = IntArray(width * height).also { bitmap.getPixels(it, 0, width, left, top, width, height) }
            pixels.asList().groupingBy { it }.eachCount().maxBy { it.value }.key to pixels
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Runs [block] in day and night mode with a dark and a light theme color, the theme color changing between the runs
     * while the activity stays.
     * zh-CN: 在日间与夜间模式下分别以深色与浅色主题色运行 [block], 各轮之间 Activity 不变, 主题色改变.
     */
    private fun eachCase(block: (String) -> Unit) {
        listOf(false, true).forEach { night ->
            THEME_COLORS.forEach { (name, color) ->
                onMain { ThemeColorManager.setThemeColor(color) }
                installExplorer(night)
                try {
                    block("${if (night) "night" else "day"}-$name")
                } finally {
                    dismissAll()
                }
            }
        }
    }

    private fun near(pixel: Int, color: Int) = Color.alpha(pixel) > 250 &&
        abs(Color.red(pixel) - Color.red(color)) <= 6 && abs(Color.green(pixel) - Color.green(color)) <= 6 && abs(Color.blue(pixel) - Color.blue(color)) <= 6

    private fun installExplorer(night: Boolean) {
        activity = probeInFront()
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

    private fun probeInFront(): ExplorerPathMenuProbeActivity = awaitMain("The probe activity should be in front") {
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
            .filterIsInstance<ExplorerPathMenuProbeActivity>().firstOrNull { !it.isFinishing }
    }

    /** The position of the item titled [title] in the adapter of [list], or -1. zh-CN: [list] 的适配器中标题为 [title] 的项的位置, 没有时为 -1. */
    private fun positionOf(list: ListView, title: String): Int {
        val adapter = list.adapter ?: return -1
        return (0 until adapter.count).firstOrNull { (adapter.getItem(it) as? MenuItem)?.title?.toString() == title } ?: -1
    }

    /** The "More" button of the row named [name]. zh-CN: 名为 [name] 的行的 "更多" 按钮. */
    private fun moreButtonOf(name: String): View? {
        val label = descendants(explorer).firstOrNull { it is TextView && it.isShown && it.text.toString() == name } ?: return null
        var row: View? = label
        while (row != null && row !== explorer) {
            row.findViewById<View>(R.id.more)?.takeIf { it.isShown && it.width > 0 }?.let { return it }
            row = row.parent as? View
        }
        return null
    }

    /**
     * Back until no popup is left. Each BACK waits until its popup has gone: a popup playing its exit animation still
     * shows, and a BACK pressed then reached the activity and finished it, so the next case found no probe activity.
     * zh-CN: 连续返回, 直到没有弹出菜单. 每次返回都等对应的弹出菜单消失: 播放退出动画的弹出菜单仍然显示, 此时再按返回会传到
     * Activity 并将其结束, 下一轮就找不到探针 Activity.
     */
    private fun dismissAll() {
        repeat(6) {
            val open = popupCount()
            if (open == 0) return
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            val deadline = SystemClock.elapsedRealtime() + DISMISS_TIMEOUT_MS
            while (SystemClock.elapsedRealtime() < deadline && popupCount() >= open) SystemClock.sleep(50)
        }
    }

    private fun popupCount(): Int = onMain {
        WindowInspector.getGlobalWindowViews().count { it.isShown && it !== activity.window.decorView }
    }

    private fun windowRoots(): List<View> = onMain { WindowInspector.getGlobalWindowViews().filter { it.isShown } }

    private fun descendants(root: View): List<View> = buildList {
        fun collect(view: View) {
            add(view)
            if (view is ViewGroup) (0 until view.childCount).forEach { collect(view.getChildAt(it)) }
        }
        collect(root)
    }

    /** Enabled with -e explorerSubmenuHeader.screenshots true. zh-CN: 加 -e explorerSubmenuHeader.screenshots true 时截图. */
    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("explorerSubmenuHeader.screenshots") != "true") return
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
            val screenshots = File(targetContext.cacheDir, "explorer-submenu-header-screenshots").apply { mkdirs() }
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

    /**
     * Whether the platform popup menu of the rows shows its submenus cascading beside it: the way
     * com.android.internal.view.menu.MenuPopupHelper decides it, from the smaller side of the display against
     * `cascading_menus_min_smallest_width` (720dp). A cascading submenu has no header, so there is no title to color (a
     * tablet; docs/multi-column/ROADMAP.md P8.1).
     * zh-CN: 行的平台弹出菜单是否把子菜单级联显示在旁边: 按 com.android.internal.view.menu.MenuPopupHelper 的判断方式, 以显示屏较短的一边与
     * `cascading_menus_min_smallest_width` (720dp) 比较. 级联的子菜单没有标题, 也就没有可着色的标题 (平板; docs/multi-column/ROADMAP.md P8.1).
     */
    private fun cascadingSubmenus(): Boolean {
        val size = Point().also { @Suppress("DEPRECATION") explorer.display!!.getRealSize(it) }
        val resources = explorer.resources
        val id = resources.getIdentifier("cascading_menus_min_smallest_width", "dimen", "android")
        val threshold = if (id != 0) resources.getDimensionPixelSize(id) else (720 * resources.displayMetrics.density).toInt()
        return minOf(size.x, size.y) >= threshold
    }

    private companion object {
        const val TAG = "ExplorerSubmenuHeader"
        const val TIMEOUT_MS = 30_000L
        const val DISMISS_TIMEOUT_MS = 2_000L
        const val FILE_NAME = "sample.js"
        const val DIRECTORY_NAME = "folder"

        /** The fixed accent color (colorAccent). zh-CN: 固定强调色 (colorAccent). */
        val ACCENT = Color.parseColor("#03A9F4")

        // Indigo is lightened on the dark background; amber is darkened on the light one.
        // zh-CN: 靛蓝在深色背景上变亮; 琥珀色在浅色背景上变暗.
        val THEME_COLORS = listOf("indigo" to Color.parseColor("#FF3F51B5"), "amber" to Color.parseColor("#FFFFC107"))
    }
}
