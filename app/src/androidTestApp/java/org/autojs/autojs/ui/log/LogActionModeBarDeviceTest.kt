package org.autojs.autojs.ui.log

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.console.ConsoleView
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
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
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The multi-select bar (the action mode) of the log page takes the theme color like the toolbar it covers
 * (docs/multi-column/ROADMAP.md P7.4, T14): a solid background in the theme color without the bottom line in the accent
 * color #03A9F4, nothing in the accent color below it, and the title, the close button and the action buttons in the day
 * or night color by the luminance of the theme color. The colors follow theme color changes while the bar shows, a new
 * selection count and a second multi-select on the same (reused) bar. A light (yellow) and a dark (indigo) theme color.
 * Screenshots: -e logActionMode.screenshots true (target app cache, log-action-mode-screenshots).
 *
 * zh-CN: 日志页的多选栏 (action mode) 与它覆盖的工具栏一样使用主题色 (docs/multi-column/ROADMAP.md P7.4, T14): 背景为纯色的主题色,
 * 没有强调色 #03A9F4 的底线, 下方也没有强调色; 标题, 关闭按钮与操作按钮按主题色亮度使用日间或夜间颜色. 多选栏显示期间主题色改变,
 * 已选数量改变, 以及在同一个 (复用的) 多选栏上再次多选时, 颜色都随之变化. 覆盖浅色 (黄色) 与深色 (靛蓝) 主题色.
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
                assertEquals("$case: color of \"${button.text}\"", hex(foreground), hex(button.currentTextColor))
            }
        }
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

    private fun near(pixel: Int, color: Int) = Color.alpha(pixel) > 250 &&
        abs(Color.red(pixel) - Color.red(color)) <= 6 && abs(Color.green(pixel) - Color.green(color)) <= 6 && abs(Color.blue(pixel) - Color.blue(color)) <= 6

    private fun title(count: Int) = targetContext.getString(R.string.text_selected_items, count)

    /** The log page in front (a slow emulator may still recreate it). zh-CN: 位于前台的日志页 (慢速模拟器可能仍会重建它). */
    private fun activity(): LogActivity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
        .filterIsInstance<LogActivity>().first { !it.isFinishing }

    private fun console(): ConsoleView = activity().findViewById(R.id.console)

    private fun logList(): RecyclerView = activity().findViewById(R.id.log_list)

    private fun bar(): View = activity().findViewById(androidx.appcompat.R.id.action_mode_bar)

    /** The action buttons of the bar (menu items shown as text). zh-CN: 多选栏的操作按钮 (以文字显示的菜单项). */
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
        if (InstrumentationRegistry.getArguments().getString("logActionMode.screenshots") != "true") return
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
            val screenshots = File(targetContext.cacheDir, "log-action-mode-screenshots").apply { mkdirs() }
            File(screenshots, "$name.png").outputStream().use { captured.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            captured.recycle()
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
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private fun hex(color: Int) = String.format("#%08X", color)

    companion object {

        private const val TAG = "LogActionModeBarTest"
        private const val TIMEOUT_MS = 30_000L
        private const val SCREENSHOT_TIMEOUT_MS = 10_000L
        private const val LINES = 3

        /** The rows checked at the bottom of the bar, and the band checked below it. zh-CN: 多选栏底部检查的行数, 以及其下方检查的区域. */
        private const val BOTTOM_ROWS_DP = 3f
        private const val BELOW_DP = 8f

        private val MENU_IDS = setOf(R.id.action_select_all, R.id.action_copy, R.id.action_share)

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
