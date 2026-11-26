package org.autojs.autojs.ui.widget

import android.app.UiAutomation
import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.center.PluginCenterColumns
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.explorer.ExplorerColumnPolicy
import org.autojs.autojs.ui.explorer.ExplorerColumnsDialog
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The "Columns" dialog follows the limits of the display (docs/multi-column/ROADMAP.md P1.3, D1 / T1 / T3 / T4): both
 * groups show "Auto" and 1 to max(m, n) wrapped to rows, the numbers above the limit of an orientation are disabled and
 * a real tap on them changes nothing, the checked choice is the value in effect (a stored value above the limit is shown
 * tightened and kept), the numbers are read as "n columns", the choices fit a 360dp screen in every language without
 * running over or being cut, Arabic mirrors the rows, and in landscape the dialog opens on the group of landscape (T17).
 * The device profiles of the roadmap (XQ-AT72 418 x 975dp, the
 * Xiaomi pad 847 x 1356dp, a 360 x 640dp phone) are checked with their numbers when the display matches one (an AVD
 * takes them with `wm size` / `wm density`); any other display is checked against [ColumnPolicy.limits].
 *
 * zh-CN: "列数" 对话框跟随显示屏的上限 (docs/multi-column/ROADMAP.md P1.3, D1 / T1 / T3 / T4): 两组都显示 "自动" 与 1 到 max(m, n)
 * 并换行排列, 超过该方向上限的数字灰显且真实点按不起作用, 选中的是生效值 (超限的存储值显示为收紧后的值且不改写), 数字读作 "n 列",
 * 各语言在 360dp 屏幕上不溢出也不截断, 阿拉伯语镜像排列, 横屏时对话框打开即显示横屏一组 (T17). 显示屏符合路线图的设备规格 (XQ-AT72 418 x 975dp, 小米平板 847 x 1356dp,
 * 360 x 640dp 手机) 时按其数字核对 (AVD 用 `wm size` / `wm density` 模拟), 其他显示屏按 [ColumnPolicy.limits] 核对.
 */
@RunWith(AndroidJUnit4::class)
class ColumnsDialogDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    /** A display of the roadmap and the limits it gives. zh-CN: 路线图中的显示屏及其上限. */
    private class Profile(val name: String, val widthDp: Int, val heightDp: Int, val files: ColumnPolicy.Limits, val plugins: ColumnPolicy.Limits)

    private val profiles = listOf(
        Profile("XQ-AT72", 418, 975, ColumnPolicy.Limits(4, 10), ColumnPolicy.Limits(2, 5)),
        Profile("Xiaomi pad", 847, 1356, ColumnPolicy.Limits(9, 15), ColumnPolicy.Limits(4, 7)),
        Profile("360dp phone", 360, 640, ColumnPolicy.Limits(4, 7), ColumnPolicy.Limits(2, 3)),
    )

    @Before
    @After
    fun removeTheColumnSettings() {
        ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT.remove(commit = true)
        ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE.remove(commit = true)
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.remove(commit = true)
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.remove(commit = true)
    }

    private fun realSizeDp(): Pair<Float, Float> {
        val metrics = context.resources.displayMetrics
        val size = Point()
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(size)
        return size.x / metrics.density to size.y / metrics.density
    }

    /** The profile of this display (either orientation, 2dp of rounding allowed). zh-CN: 当前显示屏对应的规格 (不分横竖, 允许 2dp 取整误差). */
    private fun profile(): Profile? {
        val (w, h) = realSizeDp()
        val short = minOf(w, h)
        val long = maxOf(w, h)
        return profiles.firstOrNull { abs(it.widthDp - short) <= 2f && abs(it.heightDp - long) <= 2f }
    }

    private fun groups(content: View) = listOf(false, true).associateWith { landscape ->
        content.findViewById<RadioGroup>(if (landscape) R.id.explorer_columns_landscape else R.id.explorer_columns_portrait)
    }

    private fun buttons(group: RadioGroup) = (0 until group.childCount).map { group.getChildAt(it) as RadioButton }

    private fun checkedValue(group: RadioGroup) = group.findViewById<View>(group.checkedRadioButtonId)?.tag as? Int

    /**
     * A real tap at the center of [view] through the input pipeline (a disabled button ignores it, unlike performClick).
     * zh-CN: 经输入管线在 [view] 中心的一次真实点按 (灰显按钮会忽略它, performClick 则不会).
     */
    private fun tap(view: View) {
        // A dialog that has just been shown may still get its focus or move (its width is capped after it shows), so the
        // tap waits until the window of the view has focus and the view stays in place.
        // zh-CN: 刚显示的对话框可能还没取得焦点或仍在移动 (显示后才限制宽度), 因此等到视图所在窗口取得焦点且视图位置不再变化再点按.
        val location = IntArray(2)
        val previous = IntArray(2) { Int.MIN_VALUE }
        val deadline = SystemClock.uptimeMillis() + 5000
        while (true) {
            var focused = false
            instrumentation.runOnMainSync {
                view.getLocationOnScreen(location)
                focused = view.hasWindowFocus() && view.width > 0
            }
            if (focused && location.contentEquals(previous) || SystemClock.uptimeMillis() > deadline) break
            location.copyInto(previous)
            SystemClock.sleep(100)
            instrumentation.waitForIdleSync()
        }
        val x = location[0] + view.width / 2f
        val y = location[1] + view.height / 2f
        val down = SystemClock.uptimeMillis()
        instrumentation.sendPointerSync(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        instrumentation.sendPointerSync(MotionEvent.obtain(down, down + 50, MotionEvent.ACTION_UP, x, y, 0))
        instrumentation.waitForIdleSync()
    }

    /** Checks one dialog against [limits] and its stored settings. zh-CN: 按上限 [limits] 与已存设置核对一个对话框. */
    private fun assertDialog(label: String, dialog: MaterialDialog, limits: ColumnPolicy.Limits, read: (Boolean) -> Int) {
        instrumentation.runOnMainSync {
            val content = dialog.customView!!
            groups(content).forEach { (landscape, group) ->
                val name = "$label, ${if (landscape) "landscape" else "portrait"}"
                assertNotNull(name, group)
                assertTrue("$name: a wrapping group", group is WrappingRadioGroup)
                val list = buttons(group)
                assertEquals("$name: tags", (0..limits.options).toList(), list.map { it.tag })
                assertEquals(
                    "$name: enabled",
                    (0..limits.options).map { it <= limits.forOrientation(landscape) },
                    list.map { it.isEnabled },
                )
                assertEquals("$name: checked", limits.effective(read(landscape), landscape), checkedValue(group))
                assertEquals("$name: Auto", context.getString(R.string.entry_explorer_columns_auto), list[0].contentDescription.toString())
                list.drop(1).forEach { button ->
                    val value = button.tag as Int
                    assertEquals("$name: description of $value", context.resources.getQuantityString(R.plurals.text_n_columns, value, value), button.contentDescription.toString())
                }
                assertInside(name, group)
            }
        }
    }

    /**
     * Every button lies inside its group, keeps its whole text and overlaps no other one.
     * zh-CN: 每个按钮都在所在组内, 文字完整, 且不与其他按钮重叠.
     */
    private fun assertInside(label: String, group: RadioGroup) {
        val list = buttons(group)
        list.forEach { button ->
            assertTrue("$label: ${button.tag} starts inside (${button.left})", button.left >= 0)
            assertTrue("$label: ${button.tag} ends inside (${button.right} of ${group.width})", button.right <= group.width)
            assertTrue("$label: ${button.tag} inside vertically", button.top >= 0 && button.bottom <= group.height)
            val natural = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            val copy = RadioButton(button.context).apply {
                text = button.text
                textSize = 14f
                minHeight = button.minHeight
                maxLines = 1
            }
            copy.measure(natural, natural)
            assertTrue("$label: ${button.tag} keeps its text (${copy.measuredWidth} of ${button.width})", copy.measuredWidth <= button.width)
        }
        list.forEachIndexed { i, a ->
            list.drop(i + 1).forEach { b ->
                val overlap = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
                assertFalse("$label: ${a.tag} and ${b.tag} overlap", overlap)
            }
        }
    }

    @Test
    fun bothRowsFollowTheLimitsOfTheDisplay() {
        val (w, h) = realSizeDp()
        val profile = profile()
        val files = ColumnsDialog.displayLimits(context, ExplorerColumnPolicy.policy)
        val plugins = ColumnsDialog.displayLimits(context, PluginCenterColumns.policy)
        Log.i(TAG, "display ${w}x$h dp, profile ${profile?.name}, files $files, plugins $plugins")
        assertEquals(ExplorerColumnPolicy.limits(w, h), files)
        assertEquals(PluginCenterColumns.policy.limits(w, h), plugins)
        if (profile != null) {
            assertEquals("${profile.name}: files", profile.files, files)
            assertEquals("${profile.name}: plugins", profile.plugins, plugins)
        }
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity -> dialog = ExplorerColumnsDialog.show(activity) {} }
            assertDialog("files", dialog!!, files, ExplorerKeys::columnsSetting)
            instrumentation.runOnMainSync { dialog!!.dismiss() }
            scenario.onActivity { activity -> dialog = PluginCenterColumns.showDialog(activity) {} }
            assertDialog("plugins", dialog!!, plugins, PluginCenterKeys::columnsSetting)
            instrumentation.runOnMainSync { dialog!!.dismiss() }
        }
    }

    @Test
    fun aDisabledNumberIgnoresATapAndAnEnabledOneIsStored() {
        val limits = ColumnsDialog.displayLimits(context, ExplorerColumnPolicy.policy)
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var changes = 0
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity -> dialog = ExplorerColumnsDialog.show(activity) { changes += 1 } }
            instrumentation.waitForIdleSync()
            lateinit var portrait: RadioGroup
            lateinit var landscape: RadioGroup
            instrumentation.runOnMainSync {
                groups(dialog!!.customView!!).let {
                    portrait = it.getValue(false)
                    landscape = it.getValue(true)
                }
            }
            // Every number above the portrait limit (XQ-AT72: 5 to 10) is disabled, and a real tap leaves it unchecked.
            // zh-CN: 超过竖屏上限的每个数字 (XQ-AT72 为 5 到 10) 都灰显, 真实点按后仍未选中.
            val disabled = buttons(portrait).filter { (it.tag as Int) > limits.portrait }
            assertEquals((limits.portrait + 1..limits.options).toList(), disabled.map { it.tag })
            disabled.forEach { button ->
                tap(button)
                instrumentation.runOnMainSync {
                    assertEquals("portrait after a tap on ${button.tag}", ColumnPolicy.AUTO, checkedValue(portrait))
                    assertFalse(button.isChecked)
                }
                assertEquals(ColumnPolicy.AUTO, ExplorerKeys.columnsSetting(false))
            }
            assertEquals("No change reported", 0, changes)
            // Every landscape number up to its limit (XQ-AT72: all of 1 to 10) takes a tap and is stored at once.
            // zh-CN: 横屏不超过上限的每个数字 (XQ-AT72 为 1 到 10 全部) 都能点按并立即写入.
            buttons(landscape).filter { it.isEnabled }.map { it.tag as Int }.filter { it != ColumnPolicy.AUTO }.forEach { value ->
                val button = landscape.findViewWithTag<RadioButton>(value)
                tap(button)
                instrumentation.runOnMainSync { assertEquals("landscape after a tap on $value", value, checkedValue(landscape)) }
                assertEquals(value, ExplorerKeys.columnsSetting(true))
            }
            assertEquals(limits.landscape, changes)
            // A portrait number within the limit works the same.
            // zh-CN: 竖屏上限以内的数字同样可用.
            tap(portrait.findViewWithTag(limits.portrait))
            assertEquals(limits.portrait, ExplorerKeys.columnsSetting(false))
            instrumentation.runOnMainSync { dialog!!.dismiss() }
        }
    }

    @Test
    fun aStoredValueAboveTheLimitIsShownTightenedAndKept() {
        val limits = ColumnsDialog.displayLimits(context, PluginCenterColumns.policy)
        // A phone keeps a stored 3 or 4 of the plugin lists in portrait (from an older version or a tablet) and shows 2.
        // zh-CN: 手机上插件列表竖屏存着 3 或 4 (旧版本或平板导入) 时保留存储值, 显示为 2.
        val stored = (limits.portrait + 1).coerceAtMost(ColumnPolicy.STORED_MAX)
        PluginCenterKeys.setColumnsSetting(landscape = false, columns = stored)
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity -> dialog = PluginCenterColumns.showDialog(activity) {} }
            instrumentation.runOnMainSync {
                val portrait = groups(dialog!!.customView!!).getValue(false)
                assertEquals(minOf(stored, limits.portrait), checkedValue(portrait))
            }
            assertEquals("Opening the dialog keeps the stored value", stored, PluginCenterKeys.columnsSetting(false))
            instrumentation.runOnMainSync { dialog!!.dismiss() }
        }
        assertEquals("Closing it too", stored, PluginCenterKeys.columnsSetting(false))
        // T16: a tap on the checked (tightened) number stores that number, once.
        // zh-CN: T16: 点按选中的 (收紧后的) 数字即写入该数字, 只上报一次.
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var changes = 0
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity -> dialog = PluginCenterColumns.showDialog(activity) { changes += 1 } }
            instrumentation.waitForIdleSync()
            lateinit var portrait: RadioGroup
            instrumentation.runOnMainSync { portrait = groups(dialog!!.customView!!).getValue(false) }
            val shown = minOf(stored, limits.portrait)
            tap(portrait.findViewWithTag<RadioButton>(shown))
            instrumentation.runOnMainSync { assertEquals(shown, checkedValue(portrait)) }
            assertEquals("A tap on the checked number stores it", shown, PluginCenterKeys.columnsSetting(false))
            assertEquals("Reported once", if (shown == stored) 0 else 1, changes)
            // Another tap on it changes nothing. zh-CN: 再次点按不再改变.
            tap(portrait.findViewWithTag<RadioButton>(shown))
            assertEquals(shown, PluginCenterKeys.columnsSetting(false))
            assertEquals(if (shown == stored) 0 else 1, changes)
            instrumentation.runOnMainSync { dialog!!.dismiss() }
        }
    }

    @Test
    fun theChoicesFitA360dpScreenInEveryLanguage() {
        // The content of a dialog on a 360dp wide screen is about 250dp (XQ-AT72: 308 of 418dp); 240dp leaves room, with
        // 16 numbers (the most a display can give) and the narrowest profile's numbers.
        // zh-CN: 360dp 宽屏幕上对话框内容约 250dp (XQ-AT72 为 418dp 中的 308dp); 取 240dp 留出余量, 数字取最多的 16 个与最窄规格的数字.
        val locales = listOf("en", "zh-CN", "zh-HK", "zh-TW", "ja", "ko", "fr", "es", "ru", "ar").map(Locale::forLanguageTag)
        val spec = ColumnsDialog.Spec("", "", ExplorerColumnPolicy.policy, read = { ColumnPolicy.AUTO }, write = { _, _ -> })
        instrumentation.runOnMainSync {
            locales.forEach { locale ->
                val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
                val themed = ContextThemeWrapper(context, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
                listOf(ColumnPolicy.Limits(4, 16), ColumnPolicy.Limits(4, 7), ColumnPolicy.Limits(2, 3)).forEach { limits ->
                    listOf(240, 250, 308).forEach { widthDp ->
                        val content = ColumnsDialog.createContent(themed, spec, limits) {}
                        if (configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) content.layoutDirection = View.LAYOUT_DIRECTION_RTL
                        val width = (widthDp * themed.resources.displayMetrics.density).roundToInt()
                        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                        content.layout(0, 0, width, content.measuredHeight)
                        groups(content).forEach { (landscape, group) ->
                            assertInside("$locale, $limits, ${widthDp}dp, landscape=$landscape", group)
                        }
                        if (widthDp == 308 && limits == ColumnPolicy.Limits(4, 16)) {
                            // A phone row of "Auto" and 1 to 10 or more wraps instead of running over.
                            // zh-CN: 手机上 "自动" 加 1 到 10 以上的一组换行而不溢出.
                            assertTrue("$locale: wrapped", (groups(content).getValue(true) as WrappingRadioGroup).rowCount > 1)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun arabicMirrorsTheRows() {
        val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar")) }
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity ->
                val arabic = ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
                dialog = ExplorerColumnsDialog.show(arabic) {}
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val content = dialog!!.customView!!
                assertEquals(View.LAYOUT_DIRECTION_RTL, content.layoutDirection)
                groups(content).forEach { (landscape, group) ->
                    val auto = group.findViewWithTag<RadioButton>(ColumnPolicy.AUTO)
                    val one = group.findViewWithTag<RadioButton>(1)
                    assertEquals("landscape=$landscape: same row", auto.top, one.top)
                    assertTrue("landscape=$landscape: \"Auto\" on the right (${auto.left} > ${one.left})", auto.left > one.left)
                    assertTrue("landscape=$landscape: \"Auto\" at the right edge", group.width - auto.right <= group.paddingRight + 1)
                    assertEquals(dialog!!.context.getString(R.string.entry_explorer_columns_auto), auto.text.toString())
                    assertInside("ar, landscape=$landscape", group)
                }
                (content as LinearLayout).getChildAt(0).let { header -> assertTrue("header text", header.isShown) }
                dialog!!.dismiss()
            }
        }
    }

    /**
     * T17: in landscape the dialog opens scrolled to the group of landscape, its header and all of its numbers in view (on
     * a phone in landscape the dialog scrolls, and the group would follow the portrait one below the fold). When the
     * scroll area is lower than the header and the group together (360 x 640dp in landscape), the header is in view and
     * the group fills the rest down to the bottom of the area.
     *
     * zh-CN: T17: 横屏时对话框打开即滚动到横屏一组, 标题与全部数字都可见 (手机横屏时对话框需要滚动, 这一组排在竖屏一组之后会落在
     * 可见区域以下). 滚动区域比标题与这一组合起来还矮时 (360 x 640dp 横屏), 标题可见, 这一组占满余下的高度直到区域底部.
     */
    @Test
    fun inLandscapeTheDialogOpensOnTheLandscapeGroup() {
        val resolver = context.contentResolver
        val accelerometer = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        val userRotation = Settings.System.getInt(resolver, Settings.System.USER_ROTATION, Surface.ROTATION_0)
        val automation = instrumentation.uiAutomation
        try {
            ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
                // The page rotates once it is in front (a launcher in front may keep the display in portrait).
                // zh-CN: 页面在前台后再旋转 (前台是桌面时显示屏可能保持竖屏).
                assertTrue("rotated", automation.setRotation(UiAutomation.ROTATION_FREEZE_90))
                awaitLandscape(scenario)
                var dialog: MaterialDialog? = null
                scenario.onActivity { activity -> dialog = ExplorerColumnsDialog.show(activity) {} }
                // The dialog lays its content out again when its width is capped after it shows, so the check waits.
                // zh-CN: 对话框显示后限制宽度会重新布局内容, 因此等待后再核对.
                val visible = Rect()
                val area = Rect()
                var shown = false
                var report = ""
                val deadline = SystemClock.uptimeMillis() + 5000
                while (true) {
                    instrumentation.waitForIdleSync()
                    instrumentation.runOnMainSync {
                        val content = dialog!!.customView as LinearLayout
                        val scroll = content.parent as View
                        val group = content.findViewById<View>(R.id.explorer_columns_landscape)
                        val header = content.getChildAt(content.indexOfChild(group) - 1)
                        val room = scroll.height - scroll.paddingTop - scroll.paddingBottom
                        val fits = group.bottom - header.top <= room
                        val headerShown = if (header.getGlobalVisibleRect(visible)) visible.height() else 0
                        val groupShown = if (group.getGlobalVisibleRect(visible)) visible.height() else 0
                        val groupBottom = visible.bottom
                        scroll.getGlobalVisibleRect(area)
                        shown = headerShown == header.height && when {
                            fits -> groupShown == group.height
                            else -> groupShown > 0 && groupBottom >= area.bottom - scroll.paddingBottom
                        }
                        report = "header $headerShown of ${header.height}, group $groupShown of ${group.height}, " +
                                "room $room (${if (fits) "fits" else "lower than both"}), scrollY ${scroll.scrollY}"
                    }
                    if (shown || SystemClock.uptimeMillis() > deadline) break
                    SystemClock.sleep(100)
                }
                Log.i(TAG, "landscape dialog: $report")
                assertTrue("The landscape group is in view: $report", shown)
                instrumentation.runOnMainSync { dialog!!.dismiss() }
            }
        } finally {
            // Restored through the settings: a thaw right after a freeze writes back the rotation the window manager has
            // not read yet (user_rotation stayed 1 after the test).
            // zh-CN: 经设置还原: 冻结后立即解冻会写回窗口管理器尚未读到的旋转 (测试后 user_rotation 一直是 1).
            shell(automation, "settings put system user_rotation $userRotation")
            shell(automation, "settings put system accelerometer_rotation $accelerometer")
            awaitDisplayRotation(userRotation)
        }
    }

    private fun shell(automation: UiAutomation, command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
    }

    /** Waits until the page of [scenario] is laid out in landscape. zh-CN: 等待 [scenario] 的页面以横屏布局. */
    private fun awaitLandscape(scenario: ActivityScenario<*>) {
        val deadline = SystemClock.uptimeMillis() + 10000
        while (true) {
            instrumentation.waitForIdleSync()
            var size = ""
            var landscape = false
            scenario.onActivity { activity ->
                val configuration = activity.resources.configuration
                size = "${configuration.screenWidthDp} x ${configuration.screenHeightDp}dp"
                landscape = ColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp)
            }
            if (landscape) return
            assertTrue("landscape ($size)", SystemClock.uptimeMillis() < deadline)
            SystemClock.sleep(200)
        }
    }

    @Suppress("DEPRECATION")
    private fun awaitDisplayRotation(rotation: Int) {
        val display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        val deadline = SystemClock.uptimeMillis() + 5000
        while (display.rotation != rotation && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
        instrumentation.waitForIdleSync()
    }

    private companion object {
        const val TAG = "ColumnsDialogDeviceTest"
    }
}
