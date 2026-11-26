package org.autojs.autojs.theme

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.Surface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.ui.log.LogActivity
import org.autojs.autojs.util.ViewUtils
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
import java.util.concurrent.atomic.AtomicReference

/**
 * The status bar icons of a shown page follow a theme color change at once, together with the status bar background:
 * light icons on a dark status bar, dark icons on a light one. They followed only once ThemeChangeNotifier ran, which
 * comes after a change made through ThemeColorCoordinator only, so a page could keep dark icons on the dark status bar of
 * the new theme color. The theme color is changed directly here (ThemeColorManager.setThemeColor) and checked within the
 * same main thread task, then again after a ThemeChangeNotifier notification. The log page, a light (yellow) and a dark
 * (indigo) theme color. Screenshots of the status bar: -e themeStatusBar.screenshots true (target app cache,
 * theme-status-bar-screenshots).
 *
 * zh-CN: 显示中的页面的状态栏图标随主题色改变立即与状态栏背景一同改变: 深色状态栏上为浅色图标, 浅色状态栏上为深色图标. 此前图标只在
 * ThemeChangeNotifier 通知执行后才改变, 而该通知只在经 ThemeColorCoordinator 的改动之后发出, 因此页面可能在新主题色的深色状态栏上仍显示深色图标.
 * 这里直接改变主题色 (ThemeColorManager.setThemeColor) 并在同一个主线程任务中检查, 然后在 ThemeChangeNotifier 通知后再检查一次.
 * 使用日志页, 浅色 (黄色) 与深色 (靛蓝) 主题色. 状态栏截图: -e themeStatusBar.screenshots true (目标应用缓存目录 theme-status-bar-screenshots).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
class ThemeColorStatusBarDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private lateinit var savedThemeColor: ThemeColor

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
        onMain { ThemeColorManager.setThemeColor(themeColor(LIGHT.second)) }
        instrumentation.startActivitySync(Intent(targetContext, LogActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        instrumentation.waitForIdleSync()
    }

    @After
    fun tearDown() {
        onMain {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<LogActivity>().forEach { it.finish() }
        }
        onMain { ThemeColorManager.setThemeColor(savedThemeColor) }
    }

    @Test
    fun statusBarIconsFollowADirectThemeColorChange() {
        val light = check("light-${LIGHT.first}", LIGHT.second)
        val dark = check("dark-${DARK.first}", DARK.second)
        val lightAgain = check("light-${LIGHT.first}-again", LIGHT.second)
        assertFalse("The status bar of ${LIGHT.first} should take dark icons", light)
        assertTrue("The status bar of ${DARK.first} should take light icons", dark)
        assertFalse("The status bar of ${LIGHT.first} should take dark icons again", lightAgain)
    }

    /**
     * Changes the theme color to [color] and returns whether the status bar icons are light.
     * zh-CN: 把主题色改为 [color], 返回状态栏图标是否为浅色.
     */
    private fun check(case: String, color: Int): Boolean {
        val iconsLight = onMain {
            ThemeColorManager.setThemeColor(themeColor(color))
            checkStatusBar("$case, right after the change")
        }
        ThemeChangeNotifier.notifyThemeChanged()
        instrumentation.waitForIdleSync()
        SystemClock.sleep(SETTLE_MS)
        instrumentation.waitForIdleSync()
        assertEquals("$case: the icons after ThemeChangeNotifier", iconsLight, onMain { checkStatusBar("$case, after ThemeChangeNotifier") })
        screenshot("theme-status-bar-$case")
        return iconsLight
    }

    private fun checkStatusBar(case: String): Boolean {
        val activity = activity()
        val statusBarColor = ThemeColorManager.currentThemeColor.colorPrimaryDark
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            assertEquals("$case: status bar color", hex(statusBarColor), hex(activity.window.statusBarColor))
        }
        val iconsLight = ViewUtils.isStatusBarIconLight(activity)
        assertEquals(
            "$case: the icons on the status bar ${hex(statusBarColor)} should be ${if (ViewUtils.isLuminanceDark(statusBarColor)) "light" else "dark"}",
            ViewUtils.isLuminanceDark(statusBarColor),
            iconsLight,
        )
        return iconsLight
    }

    /**
     * A theme color that takes [color] for the status bar too (no derived darker color), so that the icons expected for it
     * are known.
     * zh-CN: 状态栏也使用 [color] 的主题色 (不使用派生的较深颜色), 以便确定预期的图标颜色.
     */
    private fun themeColor(color: Int) = ThemeColor(color, color, color)

    private fun activity(): LogActivity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
        .filterIsInstance<LogActivity>().first { !it.isFinishing }

    /** The top of the screen, enabled with -e themeStatusBar.screenshots true. zh-CN: 屏幕顶部, 加 -e themeStatusBar.screenshots true 时截取. */
    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("themeStatusBar.screenshots") != "true") return
        SystemClock.sleep(SETTLE_MS)
        val frame = instrumentation.uiAutomation.takeScreenshot() ?: return
        try {
            val height = (targetContext.resources.displayMetrics.density * SCREENSHOT_HEIGHT_DP).toInt().coerceAtMost(frame.height)
            val top = Bitmap.createBitmap(frame, 0, 0, frame.width, height)
            try {
                val screenshots = File(targetContext.cacheDir, "theme-status-bar-screenshots").apply { mkdirs() }
                File(screenshots, "$name.png").outputStream().use { top.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                top.recycle()
            }
        } finally {
            frame.recycle()
        }
    }

    private fun <T> onMain(block: () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private fun hex(color: Int) = String.format("#%08X", color)

    companion object {

        private const val SETTLE_MS = 500L
        private const val TIMEOUT_MS = 30_000L
        private const val SCREENSHOT_HEIGHT_DP = 80f

        // The status bar takes colorPrimaryDark, set to the same color: dark icons for yellow, light icons for indigo.
        // zh-CN: 状态栏使用 colorPrimaryDark, 这里设为同一颜色: 黄色使用深色图标, 靛蓝使用浅色图标.
        private val LIGHT = "yellow" to Color.parseColor("#FFFFEB3B")
        private val DARK = "indigo" to Color.parseColor("#FF3F51B5")

        private var savedAccelerometerRotation = 1
        private var savedUserRotation = Surface.ROTATION_0

        /**
         * Freezes the display upright for the class, after saving the rotation settings (a rotation recreates the page).
         * zh-CN: 保存旋转设置后, 在整个测试类期间把屏幕冻结为竖屏 (旋转会重建页面).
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
