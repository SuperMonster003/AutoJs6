package org.autojs.autojs.ui.log

import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.provider.Settings
import android.text.BoringLayout
import android.text.Layout
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.console.ConsoleView
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.core.graphics.ColorUtils as AndroidColorUtils

/**
 * The multi-select bar (the action mode) of the log page takes the theme color like the toolbar it covers
 * (docs/multi-column/ROADMAP.md P7.4, T14): a solid background in the theme color without the bottom line in the accent
 * color #03A9F4, nothing in the accent color below it, and the title, the close button and the action buttons in the day
 * or night color by the luminance of the theme color. The colors follow theme color changes while the bar shows, a new
 * selection count and a second multi-select on the same (reused) bar. A light (yellow) and a dark (indigo) theme color.
 * Follow-ups: the action buttons show as tinted icons with their titles as content descriptions, the title (the selected
 * count) fits in every language without an ellipsis (shrinking to 0.7 times its size at most; also run at 360dp with
 * `wm density`), and the selected rows of the list take the translucent theme color and follow its changes.
 * Screenshots: -e logActionMode.screenshots true (target app cache, log-action-mode-screenshots).
 *
 * zh-CN: 日志页的多选栏 (action mode) 与它覆盖的工具栏一样使用主题色 (docs/multi-column/ROADMAP.md P7.4, T14): 背景为纯色的主题色,
 * 没有强调色 #03A9F4 的底线, 下方也没有强调色; 标题, 关闭按钮与操作按钮按主题色亮度使用日间或夜间颜色. 多选栏显示期间主题色改变,
 * 已选数量改变, 以及在同一个 (复用的) 多选栏上再次多选时, 颜色都随之变化. 覆盖浅色 (黄色) 与深色 (靛蓝) 主题色.
 * 后续修正: 操作按钮显示为着色的图标, 标题作为内容描述; 标题 (已选数量) 在每种语言下都不被省略号截断 (最多缩小到 0.7 倍字号;
 * 另用 `wm density` 在 360dp 下运行); 列表中选中的行使用半透明的主题色, 并跟随主题色改变.
 * 截图: -e logActionMode.screenshots true (目标应用缓存目录 log-action-mode-screenshots).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
class LogActionModeBarDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private lateinit var savedThemeColor: ThemeColor
    private val marker = "log-action-mode-${UUID.randomUUID()}"

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
        onMain { ThemeColorManager.setThemeColor(LIGHT.second) }
        val console = AutoJs.instance.globalConsole
        repeat(LINES) { console.println(Log.INFO, "$marker $it") }
        instrumentation.startActivitySync(Intent(targetContext, LogActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @After
    fun tearDown() {
        ActivityLifecycleMonitorRegistry.getInstance().let { monitor ->
            onMain {
                monitor.getActivitiesInStage(Stage.RESUMED).filterIsInstance<LogActivity>().forEach { activity ->
                    activity.findViewById<ConsoleView>(R.id.console)?.finishMultiSelect()
                    activity.finish()
                }
            }
        }
        onMain { ThemeColorManager.setThemeColor(savedThemeColor) }
    }

    @Test
    fun barFollowsTheThemeColorWhileItShows() {
        startMultiSelect()
        checkBar("light-${LIGHT.first}", LIGHT.second, selected = 1)
        onMain { ThemeColorManager.setThemeColor(DARK.second) }
        checkBar("dark-${DARK.first}", DARK.second, selected = 1)
        onMain { ThemeColorManager.setThemeColor(LIGHT.second) }
        checkBar("light-${LIGHT.first}-again", LIGHT.second, selected = 1)
    }

    @Test
    fun barKeepsItsColorsForANewCountAndASecondMultiSelect() {
        onMain { ThemeColorManager.setThemeColor(DARK.second) }
        startMultiSelect()
        checkBar("dark-${DARK.first}-first", DARK.second, selected = 1)
        onMain { menuButtons(bar()).first { it.id == R.id.action_select_all }.performClick() }
        val total = awaitMain("\"Select all\" should select every entry and count them in the title") {
            console().selectedEntries.size.takeIf { count ->
                count >= LINES && bar().findViewById<TextView>(androidx.appcompat.R.id.action_bar_title)?.text?.toString() == title(count)
            }
        }
        checkBar("dark-${DARK.first}-all", DARK.second, selected = total)
        onMain { console().finishMultiSelect() }
        awaitTrue("The multi-select bar should close") { !console().isMultiSelecting && !bar().isShown }
        onMain { ThemeColorManager.setThemeColor(LIGHT.second) }
        startMultiSelect()
        checkBar("light-${LIGHT.first}-second", LIGHT.second, selected = 1)
    }

    /**
     * The title, the selected count, fits in every language for the fewest and the most entries: one line without an
     * ellipsis, clear of the action buttons, at the size of the bar style or shrunk to no less than 0.7 times it, and back
     * at that size for a short title. The localized titles are set on the title view of the bar in turn. The sizes are
     * logged, for a shrunk title with a probe of the room it gets at the size of the bar style; with screenshots on, the bar
     * is drawn for each title into one sheet.
     * zh-CN: 标题 (已选数量) 在每种语言下, 选中最少与最多的条目时都放得下: 单行, 没有省略号, 不与操作按钮重叠, 字号为多选栏样式的字号,
     * 或缩小到不小于它的 0.7 倍; 标题较短时恢复为该字号. 依次把各语言的标题设置到多选栏的标题视图上. 记录各字号, 缩小过的标题另记录它在多选栏样式字号下
     * 得到的空间; 开启截图时把每个标题下的多选栏绘制到同一张图中.
     */
    @Test
    fun titleFitsInEveryLanguage() {
        startMultiSelect()
        val original = title(1)
        awaitTitle("original", original)
        val base = showTitle("shortest", "1").size
        val cases = LANGUAGES.flatMap { locale -> COUNTS.map { count -> locale to count } }
        val (width, widthDp) = onMain { bar().width to bar().resources.configuration.screenWidthDp }
        val sheet = if (screenshotsOn()) onMain { Bitmap.createBitmap(width, bar().height * (cases.size + 1), Bitmap.Config.ARGB_8888) } else null
        try {
            val sizes = cases.mapIndexed { index, (locale, count) ->
                val text = localized(locale).getString(R.string.text_selected_items, count)
                val case = "${locale.toLanguageTag()}-$count"
                val fit = showTitle(case, text)
                assertTrue(
                    "$case: \"$text\" should take ${TITLE_MIN_SCALE}x to 1x of $base px, got ${fit.size} px",
                    fit.size >= base * TITLE_MIN_SCALE - SIZE_TOLERANCE_PX && fit.size <= base + SIZE_TOLERANCE_PX,
                )
                sheet?.let { onMain { drawBar(it, index) } }
                val probe = if (fit.size < base) "; ${probe(base)}" else ""
                Log.i(TAG, "${widthDp}dp $case: \"$text\" ${fit.size} px of $base px, room ${fit.room} px$probe")
                case to fit.size
            }
            Log.i(TAG, "${widthDp}dp: shrunk ${sizes.count { it.second < base }} of ${sizes.size} titles")
            val restored = showTitle("original-again", original)
            assertEquals("A short title should go back to the size of the bar style", base, restored.size, SIZE_TOLERANCE_PX)
            sheet?.let {
                onMain { drawBar(it, cases.size) }
                saveScreenshot("log-action-mode-title-languages-${widthDp}dp", it)
            }
        } finally {
            sheet?.recycle()
        }
    }

    private class TitleFit(val size: Float, val room: Int)

    /**
     * Sets [text] on the title view of the bar and checks it once it is laid out and fitted.
     * zh-CN: 把 [text] 设置到多选栏的标题视图上, 布局并调整完成后检查它.
     */
    private fun showTitle(case: String, text: String): TitleFit {
        onMain { bar().findViewById<TextView>(androidx.appcompat.R.id.action_bar_title).text = text }
        return awaitTitle(case, text)
    }

    private fun awaitTitle(case: String, text: String): TitleFit {
        val settled: () -> TextView? = {
            val bar = bar()
            bar.findViewById<TextView>(androidx.appcompat.R.id.action_bar_title)?.takeIf { title ->
                title.text.toString() == text && title.layout != null && !bar.isLayoutRequested && !title.isLayoutRequested
            }
        }
        awaitMain("$case: the title \"$text\" should be laid out", settled)
        // A changed size lays the bar out again in the next frame; it is settled when it stays laid out after a frame.
        // zh-CN: 字号改变后多选栏在下一帧重新布局; 隔一帧后仍无待处理的布局时才算稳定.
        instrumentation.waitForIdleSync()
        SystemClock.sleep(FRAME_MS)
        val title = awaitMain("$case: the title \"$text\" should stay laid out", settled)
        return onMain {
            val bar = bar()
            val layout = title.layout
            assertEquals("$case: \"$text\" should take one line", 1, title.lineCount)
            assertEquals("$case: \"$text\" should show without an ellipsis at ${title.textSize} px (${describe(bar as ViewGroup, title)})", 0, layout.getEllipsisCount(0))
            val textWidth = Layout.getDesiredWidth(title.text, title.paint)
            val room = title.width - title.compoundPaddingLeft - title.compoundPaddingRight
            assertTrue("$case: \"$text\" takes $textWidth px of $room px", textWidth <= room + 1)
            val titleBounds = bounds(title)
            descendants(bar).filterIsInstance<androidx.appcompat.widget.ActionMenuView>().filter { it.isShown }.forEach { menu ->
                val menuBounds = bounds(menu)
                assertTrue(
                    "$case: the title ${titleBounds.toList()} should be clear of the action buttons ${menuBounds.toList()}",
                    titleBounds[1] <= menuBounds[0] || menuBounds[1] <= titleBounds[0],
                )
            }
            TitleFit(title.textSize, room)
        }
    }

    /**
     * Measures the bar again with the title at [size] within one main thread task, describes the result and puts the fitted
     * size back: for a shrunk title, the room the bar gives the title at the size of the bar style against the room
     * LogActionModeTitleFit works out.
     * zh-CN: 在同一个主线程任务中把标题设为 [size] 并重新测量多选栏, 描述结果后恢复调整后的字号: 用于比较缩小过的标题在多选栏样式字号下
     * 实际得到的空间与 LogActionModeTitleFit 算出的空间.
     */
    private fun probe(size: Float): String = onMain {
        val bar = bar() as ViewGroup
        val title = bar.findViewById<TextView>(androidx.appcompat.R.id.action_bar_title)
        val fitted = title.textSize
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        try {
            bar.measure(
                View.MeasureSpec.makeMeasureSpec(bar.measuredWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(bar.measuredHeight, View.MeasureSpec.EXACTLY),
            )
            "probe at $size px: ${describe(bar, title)}"
        } finally {
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, fitted)
            bar.requestLayout()
        }
    }

    /**
     * The measured widths of the bar, its children and the title, the room worked out as LogActionModeTitleFit does, and the
     * widths of the text as Layout and BoringLayout measure it.
     * zh-CN: 多选栏, 其子视图与标题的测量宽度, 按 LogActionModeTitleFit 的方式算出的空间, 以及 Layout 与 BoringLayout 测得的文字宽度.
     */
    private fun describe(bar: ViewGroup, title: TextView): String {
        val titleLayout = title.parent as View
        val children = (0 until bar.childCount).map(bar::getChildAt).joinToString { child ->
            val margins = child.layoutParams as? ViewGroup.MarginLayoutParams
            val mark = if (child === titleLayout) "*" else ""
            val gone = if (child.visibility != View.VISIBLE) " visibility ${child.visibility}" else ""
            "${child.javaClass.simpleName}$mark ${child.measuredWidth} + ${margins?.leftMargin ?: 0} + ${margins?.rightMargin ?: 0}$gone"
        }
        val layout = title.layout
        val ellipsis = layout?.takeIf { it.lineCount > 0 }?.getEllipsisCount(0)
        return "bar ${bar.measuredWidth} padding ${bar.paddingLeft} / ${bar.paddingRight} [$children], " +
                "title layout padding ${titleLayout.paddingLeft} / ${titleLayout.paddingRight}, " +
                "title ${title.measuredWidth} compound ${title.compoundPaddingLeft} / ${title.compoundPaddingRight} at ${title.textSize} px, " +
                "formula ${formulaRoom(bar, title)}, desired ${Layout.getDesiredWidth(title.text, title.paint)}, " +
                "boring ${BoringLayout.isBoring(title.text, title.paint)?.width}, " +
                "layout ${layout?.javaClass?.simpleName} ${layout?.width} ellipsized ${layout?.ellipsizedWidth} ellipsis $ellipsis"
    }

    /** The room for the text of [title] as LogActionModeTitleFit works it out. zh-CN: 按 LogActionModeTitleFit 的方式算出的 [title] 文字空间. */
    private fun formulaRoom(bar: ViewGroup, title: TextView): Int {
        val titleLayout = title.parent as View
        fun margins(view: View) = (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.leftMargin + it.rightMargin } ?: 0
        var room = bar.measuredWidth - bar.paddingLeft - bar.paddingRight
        (0 until bar.childCount).map(bar::getChildAt).filter { it !== titleLayout }.forEach { room -= it.measuredWidth + margins(it) }
        room -= titleLayout.paddingLeft + titleLayout.paddingRight + margins(title)
        return room - title.compoundPaddingLeft - title.compoundPaddingRight
    }

    /** The left and right edges of [view] in the window. zh-CN: [view] 在窗口中的左右边缘. */
    private fun bounds(view: View): IntArray {
        val location = IntArray(2).also(view::getLocationInWindow)
        return intArrayOf(location[0], location[0] + view.width)
    }

    private fun localized(locale: Locale): Context =
        targetContext.createConfigurationContext(Configuration(targetContext.resources.configuration).apply { setLocale(locale) })

    /** Draws the bar into row [index] of [sheet]. zh-CN: 把多选栏绘制到 [sheet] 的第 [index] 行. */
    private fun drawBar(sheet: Bitmap, index: Int) {
        val bar = bar()
        val canvas = Canvas(sheet)
        canvas.translate(0f, (bar.height * index).toFloat())
        canvas.clipRect(0, 0, bar.width, bar.height)
        bar.draw(canvas)
        canvas.drawLine(0f, bar.height - 0.5f, bar.width.toFloat(), bar.height - 0.5f, Paint().apply { color = Color.GRAY })
    }

    /** Long-presses a row of this test's lines. zh-CN: 长按本测试写入的一行. */
    private fun startMultiSelect() {
        val row = awaitMain("A line of the test should show in the log list") {
            val list = logList()
            (0 until list.childCount).map(list::getChildAt).filterIsInstance<TextView>()
                .firstOrNull { it.isShown && it.width > 0 && it.text.contains(marker) }
        }
        assertTrue("The long press should start the multi-select", onMain { row.performLongClick() })
        awaitTrue("The multi-select bar should show") { console().isMultiSelecting && bar().isShown && bar().width > 0 }
    }

    private fun checkBar(case: String, themeColor: Int, selected: Int) {
        val (bar, foreground) = awaitMain("$case: the bar should take ${hex(themeColor)}") {
            val bar = bar()
            val titleView = bar.findViewById<TextView>(androidx.appcompat.R.id.action_bar_title) ?: return@awaitMain null
            (bar to ViewUtils.getDayOrNightColorByLuminance(activity(), themeColor)).takeIf {
                ThemeColorManager.colorPrimary == themeColor && (bar.background as? ColorDrawable)?.color == themeColor &&
                    titleView.text.toString() == title(selected) && titleView.currentTextColor == it.second && !bar.isLayoutRequested
            }
        }
        onMain {
            val titleView = bar.findViewById<TextView>(androidx.appcompat.R.id.action_bar_title)
            assertEquals("$case: title color", hex(foreground), hex(titleView.currentTextColor))
            val close = bar.findViewById<ImageView>(androidx.appcompat.R.id.action_mode_close_button)
            assertTrue("$case: the close button should show", close != null && close.isShown)
            assertEquals("$case: close button tint", hex(foreground), ImageViewCompat.getImageTintList(close)?.defaultColor?.let(::hex))
            val buttons = menuButtons(bar)
            assertEquals(
                "$case: action buttons",
                setOf(R.id.action_select_all, R.id.action_copy, R.id.action_share),
                buttons.map(View::getId).toSet(),
            )
            buttons.forEach { button ->
                val label = targetContext.getString(MENU_TITLES.getValue(button.id))
                assertEquals("$case: color of \"$label\"", hex(foreground), hex(button.currentTextColor))
                assertTrue(
                    "$case: \"$label\" should show its icon",
                    (button.compoundDrawables + button.compoundDrawablesRelative).any { it != null },
                )
                assertTrue("$case: \"$label\" should show no text, got \"${button.text}\"", button.text.isNullOrEmpty())
                assertEquals(
                    "$case: tint of the \"$label\" icon",
                    hex(foreground),
                    TextViewCompat.getCompoundDrawableTintList(button)?.defaultColor?.let(::hex),
                )
                assertEquals("$case: content description of \"$label\"", label, button.contentDescription?.toString())
            }
        }
        checkSelectedRows(case, themeColor, allSelected = selected > 1)
        checkPixels(case, bar, themeColor)
        Log.i(TAG, "$case: bar ${hex(themeColor)}, foreground ${hex(foreground)}")
        screenshot("log-action-mode-$case", bar, themeColor)
    }

    /**
     * The window drawn to a bitmap: the bottom rows of the bar are the theme color (no bottom line), and neither the bar
     * nor the band below it draws the accent color.
     * zh-CN: 把窗口绘制到位图: 多选栏底部几行为主题色 (没有底线), 多选栏及其下方一条区域都没有强调色.
     */
    private fun checkPixels(case: String, bar: View, themeColor: Int) {
        val (bottom, area) = onMain {
            val decor = activity().window.decorView
            val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            try {
                decor.draw(Canvas(bitmap))
                val location = IntArray(2).also(bar::getLocationInWindow)
                val left = location[0].coerceAtLeast(0)
                val width = bar.width.coerceAtMost(bitmap.width - left)
                val barBottom = location[1] + bar.height
                val rows = (bar.resources.displayMetrics.density * BOTTOM_ROWS_DP).roundToInt().coerceAtLeast(2)
                val below = (bar.resources.displayMetrics.density * BELOW_DP).roundToInt()
                val bottom = IntArray(width * rows).also { bitmap.getPixels(it, 0, width, left, barBottom - rows, width, rows) }
                val height = (bar.height + below).coerceAtMost(bitmap.height - location[1])
                bottom to IntArray(width * height).also { bitmap.getPixels(it, 0, width, left, location[1], width, height) }
            } finally {
                bitmap.recycle()
            }
        }
        val stray = bottom.filterNot { near(it, themeColor) }.distinct()
        assertTrue("$case: the bottom rows of the bar should be ${hex(themeColor)}; also drawn: ${stray.take(8).map(::hex)}", stray.isEmpty())
        assertFalse("$case: the bar and the band below it should not draw the accent color", area.any { near(it, ACCENT) })
    }

    /**
     * The selected rows take the theme color at a quarter of its opacity, moved away from the window background first when
     * it is too close to it (yellow in day mode); the other rows stay transparent. [allSelected]: every row shown is
     * selected, otherwise only the long-pressed one.
     * zh-CN: 选中的行使用四分之一不透明度的主题色, 主题色与窗口背景过于接近时 (日间的黄色) 先调整到与背景拉开距离; 其他行保持透明.
     * [allSelected]: 显示的每一行都被选中, 否则只有长按的那一行.
     */
    private fun checkSelectedRows(case: String, themeColor: Int, allSelected: Boolean) {
        val windowBackground = onMain { activity().getColor(R.color.window_background) }
        val expected = ColorUtils.adjustColorForContrast(windowBackground, themeColor, SELECTED_MIN_CONTRAST, SELECTED_ALPHA)
        val rows = awaitMain("$case: the selected rows should take ${hex(expected)}") {
            if (console().selectedBackgroundColor() != expected) return@awaitMain null
            val list = logList()
            val rows = (0 until list.childCount).map(list::getChildAt).filterIsInstance<TextView>().filter { it.isShown && it.height > 0 }
            val colors = rows.map { (it.background as? ColorDrawable)?.color ?: Color.TRANSPARENT }
            val selected = colors.count { it == expected }
            val others = colors.filter { it != expected }
            colors.takeIf {
                !list.isLayoutRequested && rows.isNotEmpty() && others.all { it == Color.TRANSPARENT } &&
                    (if (allSelected) selected == rows.size else selected == 1)
            }
        }
        assertEquals("$case: opacity of the selected rows", 0x40, Color.alpha(expected))
        val opaque = ColorUtils.applyAlpha(expected, 1.0)
        val contrast = AndroidColorUtils.calculateContrast(opaque, windowBackground)
        assertTrue("$case: contrast of ${hex(opaque)} with the window background ${hex(windowBackground)} is $contrast", contrast >= SELECTED_MIN_CONTRAST)
        if (AndroidColorUtils.calculateContrast(themeColor, windowBackground) >= SELECTED_MIN_CONTRAST) {
            assertEquals("$case: the selected rows should keep the theme color", hex(themeColor), hex(opaque))
        }
        Log.i(TAG, "$case: ${rows.count { it == expected }} of ${rows.size} rows ${hex(expected)} (contrast ${"%.2f".format(Locale.ROOT, contrast)})")
    }

    private fun near(pixel: Int, color: Int) = Color.alpha(pixel) > 250 &&
        abs(Color.red(pixel) - Color.red(color)) <= 6 && abs(Color.green(pixel) - Color.green(color)) <= 6 && abs(Color.blue(pixel) - Color.blue(color)) <= 6

    private fun title(count: Int) = targetContext.getString(R.string.text_selected_items, count)

    /** The log page in front (a slow emulator may still recreate it). zh-CN: 位于前台的日志页 (慢速模拟器可能仍会重建它). */
    private fun activity(): LogActivity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
        .filterIsInstance<LogActivity>().first { !it.isFinishing }

    private fun console(): ConsoleView = activity().findViewById(R.id.console)

    private fun logList(): RecyclerView = activity().findViewById(R.id.log_list)

    private fun bar(): View = activity().findViewById(androidx.appcompat.R.id.action_mode_bar)

    /** The action buttons of the bar (menu items shown as icons). zh-CN: 多选栏的操作按钮 (以图标显示的菜单项). */
    private fun menuButtons(bar: View): List<TextView> = descendants(bar).filterIsInstance<TextView>()
        .filter { it.isShown && it.id in MENU_IDS }

    private fun descendants(root: View): List<View> = buildList {
        fun collect(view: View) {
            add(view)
            if (view is ViewGroup) (0 until view.childCount).forEach { collect(view.getChildAt(it)) }
        }
        collect(root)
    }

    /**
     * Enabled with -e logActionMode.screenshots true. The screen may still show the previous frame (the bar in the old
     * theme color) for a while on a busy emulator, so the capture is repeated until a pixel near the bottom of the bar
     * shows [themeColor].
     * zh-CN: 加 -e logActionMode.screenshots true 时截图. 繁忙的模拟器上屏幕可能仍显示上一帧 (旧主题色的多选栏) 一段时间,
     * 因此重复截图, 直到多选栏底部附近的像素显示为 [themeColor].
     */
    private fun screenshot(name: String, bar: View, themeColor: Int) {
        if (!screenshotsOn()) return
        val (x, y) = onMain {
            val location = IntArray(2).also(bar::getLocationOnScreen)
            location[0] + bar.width / 2 to location[1] + bar.height - 2
        }
        // A busy emulator sometimes returns no frame; the screenshots are evidence, not assertions.
        // zh-CN: 繁忙的模拟器偶尔取不到画面; 截图只作证据, 不作断言.
        var bitmap: Bitmap? = null
        val deadline = SystemClock.elapsedRealtime() + SCREENSHOT_TIMEOUT_MS
        while (true) {
            instrumentation.waitForIdleSync()
            SystemClock.sleep(300)
            val frame = instrumentation.uiAutomation.takeScreenshot()
            if (frame != null) {
                bitmap?.recycle()
                bitmap = frame
                if (x in 0 until frame.width && y in 0 until frame.height && near(frame.getPixel(x, y), themeColor)) break
            }
            if (SystemClock.elapsedRealtime() >= deadline) {
                Log.w(TAG, "$name: the screen did not show ${hex(themeColor)} at ($x, $y)")
                break
            }
        }
        val captured = bitmap ?: return Unit.also { Log.w(TAG, "Could not capture $name") }
        try {
            saveScreenshot(name, captured)
        } finally {
            captured.recycle()
        }
    }

    private fun screenshotsOn() = InstrumentationRegistry.getArguments().getString("logActionMode.screenshots") == "true"

    private fun saveScreenshot(name: String, bitmap: Bitmap) {
        val screenshots = File(targetContext.cacheDir, "log-action-mode-screenshots").apply { mkdirs() }
        File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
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
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private fun hex(color: Int) = String.format("#%08X", color)

    companion object {

        private const val TAG = "LogActionModeBarTest"
        private const val TIMEOUT_MS = 30_000L
        private const val SCREENSHOT_TIMEOUT_MS = 10_000L
        private const val FRAME_MS = 100L
        private const val LINES = 3

        /** The rows checked at the bottom of the bar, and the band checked below it. zh-CN: 多选栏底部检查的行数, 以及其下方检查的区域. */
        private const val BOTTOM_ROWS_DP = 3f
        private const val BELOW_DP = 8f

        private val MENU_IDS = setOf(R.id.action_select_all, R.id.action_copy, R.id.action_share)

        /** The titles of the action buttons, read out as their content descriptions. zh-CN: 操作按钮的标题, 作为其内容描述朗读. */
        private val MENU_TITLES = mapOf(
            R.id.action_select_all to R.string.text_select_all,
            R.id.action_copy to R.string.text_copy,
            R.id.action_share to R.string.text_share,
        )

        /** The languages of the app (values-en also stands for the default values). zh-CN: 应用的各语言 (values-en 同时代表默认的 values). */
        private val LANGUAGES = listOf(
            Locale.ENGLISH,
            Locale.SIMPLIFIED_CHINESE,
            Locale.forLanguageTag("zh-HK"),
            Locale.TRADITIONAL_CHINESE,
            Locale.JAPANESE,
            Locale.KOREAN,
            Locale.FRENCH,
            Locale.forLanguageTag("es"),
            Locale.forLanguageTag("ru"),
            Locale.forLanguageTag("ar"),
        )

        /** The fewest entries selected, and the most (the console keeps 4096 entries). zh-CN: 最少的选中条目数与最多的 (控制台保留 4096 条). */
        private val COUNTS = listOf(1, 4096)

        /** The opacity and the least contrast of the selected rows (ConsoleView). zh-CN: 选中行的不透明度与最低对比度 (ConsoleView). */
        private const val SELECTED_ALPHA = 0.25
        private const val SELECTED_MIN_CONTRAST = 1.5

        /** The least scale of the title size (LogActionModeTitleFit.MIN_SCALE). zh-CN: 标题字号的最小缩放比例 (LogActionModeTitleFit.MIN_SCALE). */
        private const val TITLE_MIN_SCALE = 0.7f
        private const val SIZE_TOLERANCE_PX = 0.5f

        /** The fixed accent color (colorAccent). zh-CN: 固定强调色 (colorAccent). */
        private val ACCENT = Color.parseColor("#03A9F4")

        // Yellow takes the day (dark) foreground; indigo takes the night (light) foreground.
        // zh-CN: 黄色使用日间 (深色) 前景色; 靛蓝使用夜间 (浅色) 前景色.
        private val LIGHT = "yellow" to Color.parseColor("#FFFFEB3B")
        private val DARK = "indigo" to Color.parseColor("#FF3F51B5")

        private var savedAccelerometerRotation = 1
        private var savedUserRotation = Surface.ROTATION_0

        /**
         * Freezes the display upright for the class (an emulator may sit in landscape with auto-rotation on, and a rotation
         * recreates the page, which ends the multi-select), after saving the rotation settings.
         * zh-CN: 保存旋转设置后, 在整个测试类期间把屏幕冻结为竖屏 (模拟器可能在自动旋转开启时停在横屏, 旋转会重建页面并结束多选).
         */
        @JvmStatic
        @BeforeClass
        fun freezeRotation() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val resolver = instrumentation.targetContext.contentResolver
            savedAccelerometerRotation = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1)
            savedUserRotation = Settings.System.getInt(resolver, Settings.System.USER_ROTATION, Surface.ROTATION_0)
            assertTrue(instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0))
            val display = instrumentation.targetContext.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
            while (display.rotation != Surface.ROTATION_0 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
            assertEquals("The display should be upright", Surface.ROTATION_0, display.rotation)
        }

        /** Puts back the rotation settings found by [freezeRotation]. zh-CN: 还原 [freezeRotation] 保存的旋转设置. */
        @JvmStatic
        @AfterClass
        fun restoreRotation() {
            val rotation = when {
                savedAccelerometerRotation != 0 -> UiAutomation.ROTATION_UNFREEZE
                savedUserRotation == Surface.ROTATION_90 -> UiAutomation.ROTATION_FREEZE_90
                savedUserRotation == Surface.ROTATION_180 -> UiAutomation.ROTATION_FREEZE_180
                savedUserRotation == Surface.ROTATION_270 -> UiAutomation.ROTATION_FREEZE_270
                else -> UiAutomation.ROTATION_FREEZE_0
            }
            InstrumentationRegistry.getInstrumentation().uiAutomation.setRotation(rotation)
        }
    }
}
