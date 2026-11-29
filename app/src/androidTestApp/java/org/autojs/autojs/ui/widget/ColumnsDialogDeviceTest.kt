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
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.view.isVisible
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The "Multi-column" dialog (docs/multi-column/ROADMAP.md P1.3 / P2.2, D1 / D2 / T1 / T3 / T4 / T7 / T16 - T19).
 *
 * The groups follow the limits of the display: "Columns" shows "Auto" and 1 to max(m, n), "Panes" 1 to the panes the
 * display holds, "Columns per pane" "Auto" and the numbers of "Columns", all wrapped to rows; the numbers above the
 * limit of an orientation are disabled and a real tap on them changes nothing, the checked choice is the value in effect
 * (a stored value above the limit is shown tightened and kept), the numbers are read as "n columns" / "n panes", the
 * choices fit a 360dp screen in every language without running over or being cut, Arabic mirrors the rows, and in
 * landscape the dialog opens on the landscape groups of the mode (T17). The device profiles of the roadmap (XQ-AT72 418 x
 * 975dp, the Xiaomi pad 847 x 1356dp, a 360 x 640dp phone) are checked with their numbers when the display matches one
 * (an AVD takes them with `wm size` / `wm density`); any other display is checked against [MultiColumnPolicy.limits].
 *
 * The file page shows panes since P5.2 and the Plugin Center since P4.2, so their dialogs offer the mode (Tiled by
 * default, which hides the pane groups as well); a page without panes would offer no mode and hide the pane groups (T4),
 * a stored split mode laid out tiled and kept (T18). The three modes are checked with a dialog of the same
 * policy whose host shows panes ([splitSpec], an in-memory store): each mode shows only its groups (T19) with their
 * defaults, "Panes" moves the limit of "Columns per pane", "Use default" of the title menu brings everything back, and
 * the summary has a form for each mode in every language (T7).
 *
 * The last row, the direction of the pinch (P11.2), is one setting of both pages: a tap in the dialog of one page is
 * stored at once and shows in the dialog of the other, "Use default" of either brings it back (T81), its choices speak of
 * the number the mode's pinch adjusts (T82), and they and the note below keep their whole text in every language.
 *
 * zh-CN: "多栏显示" 对话框 (docs/multi-column/ROADMAP.md P1.3 / P2.2, D1 / D2 / T1 / T3 / T4 / T7 / T16 - T19).
 *
 * 各组跟随显示屏的上限: "列数" 显示 "自动" 与 1 到 max(m, n), "分栏数" 显示 1 到显示屏能容纳的栏数, "每栏列数" 显示 "自动" 与
 * "列数" 的数字, 均换行排列; 超过该方向上限的数字灰显且真实点按不起作用, 选中的是生效值 (超限的存储值显示为收紧后的值且不改写),
 * 数字读作 "n 列" / "n 栏", 各语言在 360dp 屏幕上不溢出也不截断, 阿拉伯语镜像排列, 横屏时对话框打开即显示当前模式的横屏各组
 * (T17). 显示屏符合路线图的设备规格 (XQ-AT72 418 x 975dp, 小米平板 847 x 1356dp, 360 x 640dp 手机) 时按其数字核对 (AVD 用
 * `wm size` / `wm density` 模拟), 其他显示屏按 [MultiColumnPolicy.limits] 核对.
 *
 * 文件页自 P5.2 起, 插件中心自 P4.2 起可以分栏, 因此它们的对话框提供模式 (默认 "平铺", 同样隐藏分栏的两组); 不分栏的界面不提供模式
 * 并隐藏分栏的两组 (T4), 存储的分栏模式按平铺排版且保留 (T18). 三种模式用同一
 * 策略, 宿主能分栏的对话框核对 ([splitSpec], 内存存储): 每种模式只显示自己的组 (T19) 及其默认值, "分栏数" 改变 "每栏列数" 的上限,
 * 标题菜单的 "使用默认值" 恢复全部设置, 副标题在各语言下每种模式各有一种写法 (T7).
 *
 * 最后一行 "双指张开时" (P11.2) 是两个界面共用的一个设置: 在一个界面的对话框里点按立即写入, 另一个界面的对话框随之显示, 任一界面的
 * "使用默认值" 都恢复它 (T81), 选项文字按当前模式双指调整的数字书写 (T82), 选项与下方说明在各语言下文字完整.
 */
@RunWith(AndroidJUnit4::class)
class ColumnsDialogDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    /** A display of the roadmap and the limits it gives. zh-CN: 路线图中的显示屏及其上限. */
    private class Profile(
        val name: String,
        val widthDp: Int,
        val heightDp: Int,
        val files: ColumnPolicy.Limits,
        val plugins: ColumnPolicy.Limits,
        val panes: ColumnPolicy.Limits,
    )

    private val profiles = listOf(
        Profile("XQ-AT72", 418, 975, ColumnPolicy.Limits(4, 10), ColumnPolicy.Limits(2, 5), ColumnPolicy.Limits(2, 5)),
        Profile("Xiaomi pad", 847, 1356, ColumnPolicy.Limits(9, 15), ColumnPolicy.Limits(4, 7), ColumnPolicy.Limits(4, 7)),
        Profile("360dp phone", 360, 640, ColumnPolicy.Limits(4, 7), ColumnPolicy.Limits(2, 3), ColumnPolicy.Limits(2, 3)),
    )

    /**
     * The languages of the string resources: the ten translations and German for `values` (no resources of its own).
     * zh-CN: 字符串资源的各语言: 十种翻译, 以及代表 `values` 的德语 (没有自己的资源).
     */
    private val locales = listOf("en", "zh-CN", "zh-HK", "zh-TW", "ja", "ko", "fr", "es", "ru", "ar", "de").map(Locale::forLanguageTag)

    /**
     * The settings of a dialog whose host shows panes, kept in memory: the stored [mode] and values, with counts of the
     * writes and of "Use default".
     *
     * zh-CN: 宿主能分栏的对话框的设置, 存于内存: 存储的模式 [mode] 与取值, 并记录写入与 "使用默认值" 的次数.
     */
    private class MemoryStore(private var mode: MultiColumnMode = MultiColumnMode.TILED) : MultiColumnStore {

        val values = HashMap<Pair<MultiColumnGroup, Boolean>, Int>()
        private var direction = MultiColumnPinchDirection.ENLARGE_ITEMS
        var writes = 0
        var restores = 0

        override fun mode() = mode

        override fun setMode(mode: MultiColumnMode) {
            this.mode = mode
            writes += 1
        }

        override fun read(group: MultiColumnGroup, landscape: Boolean) = group.normalize(values[group to landscape] ?: group.default)

        override fun write(group: MultiColumnGroup, landscape: Boolean, value: Int) {
            values[group to landscape] = value
            writes += 1
        }

        override fun pinchDirection() = direction

        override fun setPinchDirection(direction: MultiColumnPinchDirection) {
            this.direction = direction
            writes += 1
        }

        override fun restoreDefaults() {
            mode = MultiColumnMode.TILED
            direction = MultiColumnPinchDirection.ENLARGE_ITEMS
            values.clear()
            restores += 1
        }
    }

    /**
     * The dialog of the file list as a host that shows panes would have it (the pages get panes in P4 / P5).
     * zh-CN: 宿主能分栏时文件列表的对话框 (各界面在 P4 / P5 才支持分栏).
     */
    private fun splitSpec(store: MultiColumnStore) = ColumnsDialog.Spec(
        title = context.getString(R.string.text_multi_column),
        details = "",
        policy = ExplorerColumnsDialog.policy,
        store = store,
        supportsSplit = true,
    )

    @Before
    @After
    fun removeTheColumnSettings() {
        ExplorerKeys.MULTI_COLUMN.restoreDefaults()
        PluginCenterKeys.MULTI_COLUMN.restoreDefaults()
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

    private fun groupOf(content: View, group: MultiColumnGroup, landscape: Boolean): WrappingRadioGroup =
        content.findViewById(ColumnsDialog.idOf(group, landscape))

    private fun header(group: View): View = (group.parent as ViewGroup).let { it.getChildAt(it.indexOfChild(group) - 1) }

    private fun modeButton(content: View, mode: MultiColumnMode): RadioButton =
        content.findViewById<RadioGroup>(R.id.multi_column_mode).findViewWithTag(mode.ordinal)

    private fun buttons(group: RadioGroup) = (0 until group.childCount).map { group.getChildAt(it) as RadioButton }

    private fun checkedValue(group: RadioGroup) = group.findViewById<View>(group.checkedRadioButtonId)?.tag as? Int

    private fun pinchGroup(content: View): WrappingRadioGroup = content.findViewById(R.id.multi_column_pinch_direction)

    private fun pinchButton(content: View, direction: MultiColumnPinchDirection): RadioButton = pinchGroup(content).findViewWithTag(direction.ordinal)

    /** The note below the direction of the pinch. zh-CN: 双指缩放方向下方的说明. */
    private fun pinchNote(content: View): TextView = pinchGroup(content).let { (it.parent as ViewGroup).getChildAt((it.parent as ViewGroup).indexOfChild(it) + 1) as TextView }

    /**
     * Checks the last row of a dialog in [mode]: its header, the two choices with the texts of the mode (T82), the stored
     * one ([direction]) checked, what they are read as (a radio button with its text, checked or not), and the note.
     * zh-CN: 核对对话框在 [mode] 下的最后一行: 标题, 按模式书写的两个选项 (T82), 选中存储的方向 ([direction]), 朗读内容 (单选按钮及其
     * 文字, 是否选中), 以及说明.
     */
    private fun assertPinchDirection(label: String, content: View, mode: MultiColumnMode, direction: MultiColumnPinchDirection) {
        val strings = content.context
        val group = pinchGroup(content)
        assertTrue("$label: the direction shows", group.isVisible && header(group).isVisible && pinchNote(content).isVisible)
        assertEquals("$label: header of the direction", strings.getString(R.string.text_multi_column_pinch_direction), (header(group) as TextView).text.toString())
        assertEquals("$label: note of the direction", strings.getString(R.string.text_multi_column_pinch_direction_note), pinchNote(content).text.toString())
        assertEquals("$label: the note is last", (content as ViewGroup).childCount - 1, content.indexOfChild(pinchNote(content)))
        val texts = when (mode) {
            MultiColumnMode.SPLIT -> listOf(R.string.entry_multi_column_pinch_direction_enlarge_items_panes, R.string.entry_multi_column_pinch_direction_more_panes)
            else -> listOf(R.string.entry_multi_column_pinch_direction_enlarge_items, R.string.entry_multi_column_pinch_direction_more_columns)
        }.map(strings::getString)
        assertEquals("$label: the directions", texts, buttons(group).map { it.text.toString() })
        assertEquals("$label: tags of the directions", MultiColumnPinchDirection.entries.map { it.ordinal }, buttons(group).map { it.tag })
        assertEquals("$label: direction checked", direction.ordinal, checkedValue(group))
        buttons(group).forEachIndexed { index, button ->
            assertTrue("$label: ${button.text} can be chosen", button.isEnabled && button.alpha == 1f)
            val node = button.createAccessibilityNodeInfo()
            assertEquals("$label: ${button.text} is read as its text", texts[index], node.contentDescription.toString())
            assertEquals("$label: ${button.text} is read as a radio button", RadioButton::class.java.name, node.className.toString())
            assertTrue("$label: ${button.text} is read as checkable", node.isCheckable)
            @Suppress("DEPRECATION")
            assertEquals("$label: ${button.text} is read as checked or not", index == direction.ordinal, node.isChecked)
        }
    }

    /**
     * Every button of [group] lies inside it and shows its whole text, on one line or wrapped, and so does the [note].
     * zh-CN: [group] 的每个按钮都在组内, 文字完整 (一行或换行), 说明 [note] 同样完整.
     */
    private fun assertWholeText(label: String, group: WrappingRadioGroup, note: TextView, header: TextView): Int {
        var lines = 0
        (buttons(group) + note + header).forEach { view ->
            val name = "$label: \"${view.text}\""
            assertTrue("$name starts inside (${view.left})", view.left >= 0)
            assertTrue("$name ends inside (${view.right})", view.right <= (view.parent as View).width)
            val layout = view.layout
            assertNotNull("$name is laid out", layout)
            assertEquals("$name keeps every character", view.text.length, layout.getLineEnd(layout.lineCount - 1))
            (0 until layout.lineCount).forEach { line ->
                assertEquals("$name: no ellipsis in line $line", 0, layout.getEllipsisCount(line))
                assertTrue("$name: line $line fits (${layout.getLineMax(line)} of ${layout.width})", layout.getLineMax(line) <= layout.width + 1f)
            }
            assertTrue("$name: its lines fit (${layout.height} of ${view.height})", layout.height + view.compoundPaddingTop + view.compoundPaddingBottom <= view.height)
            if (view is RadioButton) lines = maxOf(lines, layout.lineCount)
        }
        buttons(group).zipWithNext().forEach { (a, b) ->
            assertTrue("$label: ${a.text} and ${b.text} do not overlap", a.bottom <= b.top || a.right <= b.left || b.right <= a.left)
        }
        return lines
    }

    private fun orientation(landscape: Boolean) = if (landscape) "landscape" else "portrait"

    /**
     * A real tap at the center of [view] through the input pipeline (a disabled button ignores it, unlike performClick),
     * after scrolling it into view.
     * zh-CN: 先把 [view] 滚动到可见, 再经输入管线在其中心真实点按一次 (灰显按钮会忽略它, performClick 则不会).
     */
    private fun tap(view: View) {
        instrumentation.runOnMainSync { view.requestRectangleOnScreen(Rect(0, 0, view.width, view.height), true) }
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

    /**
     * "Use default" of the title menu of [dialog], run as the menu runs it (the popup itself is checked by the dialog
     * tests of the options menu), after checking the entries of the menu.
     * zh-CN: 按菜单的方式执行 [dialog] 标题菜单中的 "使用默认值" (弹出菜单本身由选项菜单的对话框测试核对), 执行前核对菜单的各项.
     */
    private fun useDefault(dialog: MaterialDialog) {
        val field = MaterialDialog.Builder::class.java.getDeclaredField("options").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val options = field.get(dialog.builder) as List<MaterialDialog.OptionMenuItemSpec>
        assertEquals(
            listOf(context.getString(R.string.dialog_button_use_default), context.getString(R.string.dialog_button_details)),
            options.map { it.title() },
        )
        options.first().onClickListener().onClick(dialog)
    }

    /**
     * Checks a dialog against [limits] and its stored settings: no mode for a host without panes, Tiled checked for a host
     * with panes ([panes], default settings), the pane groups hidden, both rows of "Columns" following the limits.
     * zh-CN: 按上限 [limits] 与已存设置核对对话框: 不支持分栏的宿主没有模式, 支持分栏的宿主 ([panes], 默认设置) 选中 "平铺",
     * 分栏的两组隐藏, "列数" 两排跟随上限.
     */
    private fun assertDialog(label: String, dialog: MaterialDialog, limits: ColumnPolicy.Limits, read: (Boolean) -> Int, panes: Boolean = false) {
        instrumentation.runOnMainSync {
            val content = dialog.customView!!
            if (panes) {
                assertTrue("$label: Tiled checked", modeButton(content, MultiColumnMode.TILED).isChecked)
            } else {
                assertNull("$label: no mode", content.findViewById<View>(R.id.multi_column_mode))
            }
            listOf(MultiColumnGroup.PANES, MultiColumnGroup.PANE_COLUMNS).forEach { group ->
                listOf(false, true).forEach { landscape ->
                    val radio = groupOf(content, group, landscape)
                    assertFalse("$label: $group ${orientation(landscape)} hidden", radio.isVisible || header(radio).isVisible)
                }
            }
            groups(content).forEach { (landscape, group) ->
                val name = "$label, ${orientation(landscape)}"
                assertNotNull(name, group)
                assertTrue("$name: a wrapping group", group is WrappingRadioGroup)
                assertTrue("$name: shown", group.isShown)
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
     * Checks a dialog of a host with panes in [mode]: the modes with [mode] checked, the groups of the mode shown with
     * their headers and the others hidden (T19), and in every group the numbers, the enabled ones ([limits]), the checked
     * one (the value in effect of [store]) and what they are read as.
     * zh-CN: 核对宿主能分栏的对话框在 [mode] 下的状态: 模式一组选中 [mode], 当前模式的组连同标题显示, 其他组隐藏 (T19), 每组的数字,
     * 可用的数字 ([limits]), 选中的数字 ([store] 的生效值) 与朗读文字.
     */
    private fun assertMode(label: String, content: View, mode: MultiColumnMode, limits: MultiColumnPolicy.Limits, store: MultiColumnStore) {
        val modes = content.findViewById<RadioGroup>(R.id.multi_column_mode)
        assertNotNull("$label: modes", modes)
        assertEquals("$label: mode checked", mode.ordinal, checkedValue(modes))
        assertEquals(
            "$label: modes",
            MultiColumnMode.entries.map { context.getString(ColumnsDialog.modeText(it)) },
            buttons(modes).map { it.text.toString() },
        )
        assertEquals("$label: header of the modes", context.getString(R.string.text_multi_column_mode), (header(modes) as TextView).text.toString())
        MultiColumnGroup.entries.forEach { group ->
            listOf(false, true).forEach { landscape ->
                val name = "$label, $group, ${orientation(landscape)}"
                val radio = groupOf(content, group, landscape)
                val shown = group in mode.groups
                assertEquals("$name: shown", shown, radio.isVisible)
                assertEquals("$name: header shown", shown, header(radio).isVisible)
                assertEquals("$name: header", context.getString(ColumnsDialog.headerOf(group, landscape)), (header(radio) as TextView).text.toString())
                val first = if (group.allowsAuto) ColumnPolicy.AUTO else 1
                val count = if (group == MultiColumnGroup.PANES) limits.panes.options else limits.columns.options
                val limit = limits.forGroup(group).forOrientation(landscape)
                val list = buttons(radio)
                assertEquals("$name: tags", (first..count).toList(), list.map { it.tag })
                assertEquals("$name: enabled", (first..count).map { it <= limit }, list.map { it.isEnabled })
                assertEquals("$name: checked", limits.effective(group, store.read(group, landscape), landscape), checkedValue(radio))
                val plurals = if (group == MultiColumnGroup.PANES) R.plurals.text_n_panes else R.plurals.text_n_columns
                list.forEach { button ->
                    val value = button.tag as Int
                    val description = when (value) {
                        ColumnPolicy.AUTO -> context.getString(R.string.entry_explorer_columns_auto)
                        else -> context.resources.getQuantityString(plurals, value, value)
                    }
                    assertEquals("$name: description of $value", description, button.contentDescription.toString())
                }
            }
        }
        assertPinchDirection(label, content, mode, store.pinchDirection())
    }

    /**
     * The checks of the defaults: "Columns" and "Columns per pane" on "Auto", "Panes" on 2 (tightened to the display).
     * zh-CN: 默认值的选中项: "列数" 与 "每栏列数" 为 "自动", "分栏数" 为 2 (收紧到显示屏上限).
     */
    private fun assertDefaults(label: String, content: View, limits: MultiColumnPolicy.Limits) {
        listOf(false, true).forEach { landscape ->
            val name = "$label, ${orientation(landscape)}"
            assertEquals("$name: columns", ColumnPolicy.AUTO, checkedValue(groupOf(content, MultiColumnGroup.COLUMNS, landscape)))
            assertEquals(
                "$name: panes",
                minOf(MultiColumnPolicy.DEFAULT_PANES, limits.panes.forOrientation(landscape)),
                checkedValue(groupOf(content, MultiColumnGroup.PANES, landscape)),
            )
            assertEquals("$name: columns per pane", ColumnPolicy.AUTO, checkedValue(groupOf(content, MultiColumnGroup.PANE_COLUMNS, landscape)))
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
        val files = ColumnsDialog.displayLimits(context, ExplorerColumnsDialog.policy)
        val plugins = ColumnsDialog.displayLimits(context, PluginCenterColumns.multiColumnPolicy)
        Log.i(TAG, "display ${w}x$h dp, profile ${profile?.name}, files $files, plugins $plugins")
        assertEquals(ExplorerColumnPolicy.limits(w, h), files.columns)
        assertEquals(PluginCenterColumns.policy.limits(w, h), plugins.columns)
        assertEquals(ExplorerColumnsDialog.policy.limits(w, h, MultiColumnPolicy.Settings()), files)
        if (profile != null) {
            assertEquals("${profile.name}: files", profile.files, files.columns)
            assertEquals("${profile.name}: plugins", profile.plugins, plugins.columns)
            assertEquals("${profile.name}: panes of the files", profile.panes, files.panes)
            assertEquals("${profile.name}: panes of the plugins", profile.panes, plugins.panes)
        }
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity -> dialog = ExplorerColumnsDialog.show(activity) {} }
            assertDialog("files", dialog!!, files.columns, ExplorerKeys::columnsSetting, ExplorerColumnsDialog.SUPPORTS_SPLIT)
            instrumentation.runOnMainSync { dialog!!.dismiss() }
            scenario.onActivity { activity -> dialog = PluginCenterColumns.showDialog(activity) {} }
            assertDialog("plugins", dialog!!, plugins.columns, PluginCenterKeys::columnsSetting, PluginCenterColumns.SUPPORTS_SPLIT)
            instrumentation.runOnMainSync { dialog!!.dismiss() }
        }
    }

    @Test
    fun aDisabledNumberIgnoresATapAndAnEnabledOneIsStored() {
        val limits = ColumnsDialog.displayLimits(context, ExplorerColumnsDialog.policy).columns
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
        val limits = ColumnsDialog.displayLimits(context, PluginCenterColumns.multiColumnPolicy).columns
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

    /**
     * T18: on a page without panes a stored split mode (imported, or kept from a host that shows panes) is laid out and
     * summarized as tiled, its dialog offers no mode, and opening and closing it rewrites nothing; "Use default" brings
     * all seven keys back, the mode included. The file page shows panes since P5.2 and the Plugin Center since P4.2: the
     * same stored mode is laid out, summarized and checked in their dialogs as it is.
     *
     * zh-CN: T18: 不分栏的界面遇到存储的分栏模式 (导入的, 或来自能分栏的宿主) 时按平铺排版与显示副标题, 对话框不提供模式, 打开与关闭都
     * 不改写; "使用默认值" 恢复全部七个键, 包括模式. 文件页自 P5.2 起, 插件中心自 P4.2 起可以分栏: 同样的存储模式按原样排版,
     * 显示副标题并在对话框中选中.
     */
    @Test
    fun aStoredSplitModeIsLaidOutTiledAndKeptWhereThePageHasNoPanes() {
        listOf(ExplorerKeys.MULTI_COLUMN, PluginCenterKeys.MULTI_COLUMN).forEach { store ->
            store.setMode(MultiColumnMode.SPLIT_TILED)
            store.write(MultiColumnGroup.PANES, false, 1)
            store.write(MultiColumnGroup.PANE_COLUMNS, true, 3)
        }
        val explorer = ExplorerColumnsDialog.settings()
        val explorerCounts = ExplorerColumnsDialog.estimatedCounts(context, explorer)
        assertEquals(MultiColumnMode.SPLIT_TILED, explorerCounts.portrait.mode)
        assertEquals(MultiColumnMode.SPLIT_TILED, explorerCounts.landscape.mode)
        assertNotEquals(
            "The summary of the files reads split + tiled",
            ExplorerColumnsDialog.summary(context, explorer.copy(mode = MultiColumnMode.TILED), explorerCounts),
            ExplorerColumnsDialog.summary(context, explorer, explorerCounts),
        )
        val plugins = PluginCenterKeys.MULTI_COLUMN.settings()
        val pluginCounts = ColumnsDialog.estimatedCounts(context, PluginCenterColumns.multiColumnPolicy, plugins, PluginCenterColumns.SUPPORTS_SPLIT)
        val pluginsTiled = ColumnsDialog.summary(context, plugins.copy(mode = MultiColumnMode.TILED), PluginCenterColumns.SUPPORTS_SPLIT, pluginCounts)
        if (PluginCenterColumns.SUPPORTS_SPLIT) {
            assertEquals(MultiColumnMode.SPLIT_TILED, pluginCounts.portrait.mode)
            assertEquals(MultiColumnMode.SPLIT_TILED, pluginCounts.landscape.mode)
            assertNotEquals("The summary of the plugins reads split + tiled", pluginsTiled, PluginCenterColumns.summary(context))
        } else {
            assertEquals("The summary of the plugins reads tiled", pluginsTiled, PluginCenterColumns.summary(context))
        }
        val storesWithPanes = listOfNotNull(ExplorerKeys.MULTI_COLUMN, PluginCenterKeys.MULTI_COLUMN.takeIf { PluginCenterColumns.SUPPORTS_SPLIT })
        val storesWithoutPanes = listOfNotNull(PluginCenterKeys.MULTI_COLUMN.takeUnless { PluginCenterColumns.SUPPORTS_SPLIT })
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            // The file page shows panes since docs/multi-column/ROADMAP.md P5.2 and the plugin lists since P4.2: their
            // dialogs check the stored mode as it is.
            // zh-CN: 文件页自 docs/multi-column/ROADMAP.md P5.2 起, 插件列表自 P4.2 起可以分栏: 它们的对话框按原样选中存储的模式.
            storesWithPanes.forEach { store ->
                val label = if (store === ExplorerKeys.MULTI_COLUMN) "files" else "plugins"
                var shown: MaterialDialog? = null
                scenario.onActivity { activity ->
                    shown = when (store) {
                        ExplorerKeys.MULTI_COLUMN -> ExplorerColumnsDialog.show(activity) {}
                        else -> PluginCenterColumns.showDialog(activity) {}
                    }
                }
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync {
                    val policy = if (store === ExplorerKeys.MULTI_COLUMN) ExplorerColumnsDialog.policy else PluginCenterColumns.multiColumnPolicy
                    val limits = ColumnsDialog.displayLimits(context, policy, store.settings())
                    assertMode(label, shown!!.customView!!, MultiColumnMode.SPLIT_TILED, limits, store)
                    shown!!.dismiss()
                }
                assertEquals("$label: the mode stays", MultiColumnMode.SPLIT_TILED, store.mode())
            }
            storesWithoutPanes.forEach { store ->
                val label = if (store === ExplorerKeys.MULTI_COLUMN) "files" else "plugins"
                var changes = 0
                var dialog: MaterialDialog? = null
                scenario.onActivity { activity ->
                    dialog = when (store) {
                        ExplorerKeys.MULTI_COLUMN -> ExplorerColumnsDialog.show(activity) { changes += 1 }
                        else -> PluginCenterColumns.showDialog(activity) { changes += 1 }
                    }
                }
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync {
                    val content = dialog!!.customView!!
                    assertNull("$label: no mode", content.findViewById<View>(R.id.multi_column_mode))
                    MultiColumnGroup.entries.forEach { group ->
                        listOf(false, true).forEach { landscape ->
                            assertEquals("$label: $group ${orientation(landscape)} shown", group == MultiColumnGroup.COLUMNS, groupOf(content, group, landscape).isVisible)
                        }
                    }
                }
                assertEquals("$label: opening keeps the mode", MultiColumnMode.SPLIT_TILED, store.mode())
                instrumentation.runOnMainSync { dialog!!.dismiss() }
                assertEquals("$label: closing too", MultiColumnMode.SPLIT_TILED, store.mode())
                assertEquals("$label: and the panes", 1, store.read(MultiColumnGroup.PANES, false))
                assertEquals(0, changes)
                scenario.onActivity { activity ->
                    dialog = when (store) {
                        ExplorerKeys.MULTI_COLUMN -> ExplorerColumnsDialog.show(activity) { changes += 1 }
                        else -> PluginCenterColumns.showDialog(activity) { changes += 1 }
                    }
                }
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync { useDefault(dialog!!) }
                assertEquals("$label: \"Use default\" reported", 1, changes)
                assertEquals("$label: \"Use default\" restores the mode", MultiColumnMode.TILED, store.mode())
                assertEquals("$label: and every group", MultiColumnPolicy.Settings(), store.settings())
                instrumentation.runOnMainSync { dialog!!.dismiss() }
            }
        }
    }

    /**
     * The three modes on a host that shows panes: each shows only its groups (T19) with their defaults, a real tap on a
     * mode or a number is stored at once, "Panes" moves the limit of "Columns per pane" (one pane holds the columns of the
     * list), and "Use default" of the title menu brings the mode and all groups back.
     *
     * zh-CN: 宿主能分栏时的三种模式: 每种模式只显示自己的组 (T19) 及其默认值, 真实点按模式或数字立即写入, "分栏数" 改变 "每栏列数" 的
     * 上限 (一栏时容纳整个列表的列数), 标题菜单的 "使用默认值" 恢复模式与全部各组.
     */
    @Test
    fun eachModeShowsItsGroupsAndUseDefaultBringsThemBack() {
        val store = MemoryStore()
        fun limits() = ColumnsDialog.displayLimits(context, ExplorerColumnsDialog.policy, store.settings())
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var changes = 0
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity -> dialog = ColumnsDialog.show(activity, splitSpec(store)) { changes += 1 } }
            instrumentation.waitForIdleSync()
            lateinit var content: View
            instrumentation.runOnMainSync {
                content = dialog!!.customView!!
                assertMode("opened", content, MultiColumnMode.TILED, limits(), store)
                assertDefaults("opened", content, limits())
            }
            assertEquals("Opening stores nothing", 0, store.writes)
            listOf(MultiColumnMode.SPLIT, MultiColumnMode.SPLIT_TILED, MultiColumnMode.TILED).forEachIndexed { index, mode ->
                tap(modeButton(content, mode))
                assertEquals(mode, store.mode())
                assertEquals(index + 1, changes)
                instrumentation.runOnMainSync {
                    assertMode("a tap on $mode", content, mode, limits(), store)
                    assertDefaults("a tap on $mode", content, limits())
                }
            }
            // One pane in landscape: a pane holds the columns of the whole list, and the numbers of "Columns per pane"
            // follow at once. zh-CN: 横屏一栏时一栏容纳整个列表的列数, "每栏列数" 的数字随即更新.
            tap(modeButton(content, MultiColumnMode.SPLIT_TILED))
            tap(groupOf(content, MultiColumnGroup.PANES, true).findViewWithTag(1))
            assertEquals(1, store.read(MultiColumnGroup.PANES, true))
            instrumentation.runOnMainSync {
                val limits = limits()
                assertEquals("One pane holds the columns of the list", limits.columns.landscape, limits.paneColumns.landscape)
                assertMode("one pane in landscape", content, MultiColumnMode.SPLIT_TILED, limits, store)
            }
            val most = limits().paneColumns.landscape
            tap(groupOf(content, MultiColumnGroup.PANE_COLUMNS, true).findViewWithTag(most))
            assertEquals(most, store.read(MultiColumnGroup.PANE_COLUMNS, true))
            // More panes again: the stored columns per pane stay and show tightened. zh-CN: 再增加栏数: 存储的每栏列数保留, 显示为收紧后的值.
            val panes = limits().panes.landscape
            if (panes > 1) {
                tap(groupOf(content, MultiColumnGroup.PANES, true).findViewWithTag(panes))
                instrumentation.runOnMainSync {
                    val limits = limits()
                    assertTrue("More panes hold fewer columns each", limits.paneColumns.landscape <= most)
                    assertMode("$panes panes in landscape", content, MultiColumnMode.SPLIT_TILED, limits, store)
                }
                assertEquals("The stored columns per pane stay", most, store.read(MultiColumnGroup.PANE_COLUMNS, true))
            }
            // The direction of the pinch: stored at once, kept through a change of the mode, and nothing to report.
            // zh-CN: 双指缩放方向: 立即写入, 切换模式后保留, 不需要通知.
            val before = changes
            tap(pinchButton(content, MultiColumnPinchDirection.MORE_COLUMNS))
            assertEquals(MultiColumnPinchDirection.MORE_COLUMNS, store.pinchDirection())
            assertEquals("No layout follows the direction", before, changes)
            MultiColumnMode.entries.forEach { mode ->
                tap(modeButton(content, mode))
                instrumentation.runOnMainSync { assertMode("more columns, $mode", content, mode, limits(), store) }
                assertEquals(MultiColumnPinchDirection.MORE_COLUMNS, store.pinchDirection())
            }
            tap(modeButton(content, MultiColumnMode.SPLIT_TILED))
            changes = before
            instrumentation.runOnMainSync { useDefault(dialog!!) }
            assertEquals("\"Use default\" restores once", 1, store.restores)
            assertEquals("\"Use default\" restores the direction", MultiColumnPinchDirection.ENLARGE_ITEMS, store.pinchDirection())
            assertEquals(MultiColumnMode.TILED, store.mode())
            assertTrue(store.values.isEmpty())
            assertEquals("\"Use default\" reported", before + 1, changes)
            instrumentation.runOnMainSync {
                assertMode("after \"Use default\"", content, MultiColumnMode.TILED, limits(), store)
                assertDefaults("after \"Use default\"", content, limits())
            }
            tap(modeButton(content, MultiColumnMode.SPLIT_TILED))
            instrumentation.runOnMainSync {
                assertMode("split + tiled after \"Use default\"", content, MultiColumnMode.SPLIT_TILED, limits(), store)
                assertDefaults("split + tiled after \"Use default\"", content, limits())
            }
            instrumentation.runOnMainSync { dialog!!.dismiss() }
        }
    }

    /**
     * P11.2: the direction of the pinch is one setting of both pages. Chosen with a real tap in the dialog of one page, it
     * is stored at once, shows in the dialog of the other page and when a dialog opens again, touches neither the modes nor
     * the numbers of either page, and is brought back by "Use default" of either page (T81). Opening a dialog stores
     * nothing, an unknown stored value shows as the default.
     *
     * zh-CN: P11.2: 双指缩放方向是两个界面共用的一个设置. 在一个界面的对话框里真实点按后立即写入, 另一个界面的对话框与再次打开的对话框
     * 都随之显示, 不改变两个界面的模式与数字, 任一界面的 "使用默认值" 都恢复它 (T81). 打开对话框不写入, 未知的存储值显示为默认值.
     */
    @Test
    fun theDirectionOfThePinchIsSharedByTheDialogsOfBothPages() {
        val key = ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var changes = 0
            fun open(files: Boolean): MaterialDialog {
                var dialog: MaterialDialog? = null
                scenario.onActivity { activity ->
                    dialog = if (files) ExplorerColumnsDialog.show(activity) { changes += 1 } else PluginCenterColumns.showDialog(activity) { changes += 1 }
                }
                instrumentation.waitForIdleSync()
                return dialog!!
            }

            fun check(label: String, files: Boolean, direction: MultiColumnPinchDirection, block: (MaterialDialog) -> Unit = {}) {
                val dialog = open(files)
                try {
                    val store = if (files) ExplorerKeys.MULTI_COLUMN else PluginCenterKeys.MULTI_COLUMN
                    instrumentation.runOnMainSync { assertPinchDirection("$label, ${if (files) "files" else "plugins"}", dialog.customView!!, store.mode(), direction) }
                    block(dialog)
                } finally {
                    instrumentation.runOnMainSync { dialog.dismiss() }
                    instrumentation.waitForIdleSync()
                }
            }

            val default = MultiColumnPinchDirection.ENLARGE_ITEMS
            val more = MultiColumnPinchDirection.MORE_COLUMNS
            assertFalse("Nothing stored at first", key.isStored())
            listOf(true, false).forEach { files -> check("default", files, default) }
            assertFalse("Opening stores nothing", key.isStored())

            // Chosen on one page, shown on both; a page split or tiled keeps its own mode.
            // zh-CN: 在一个界面选择, 两个界面都显示; 分栏或平铺的界面各自的模式不变.
            PluginCenterKeys.MULTI_COLUMN.setMode(MultiColumnMode.SPLIT)
            val explorer = ExplorerKeys.MULTI_COLUMN.settings()
            val plugins = PluginCenterKeys.MULTI_COLUMN.settings()
            listOf(true, false).forEach { files ->
                listOf(more, default).forEach { direction ->
                    check("before choosing $direction", files, if (direction == more) default else more) { dialog ->
                        tap(pinchButton(dialog.customView!!, direction))
                        assertEquals(key.candidates[direction.ordinal], key.storedKey())
                        instrumentation.runOnMainSync {
                            assertPinchDirection("a tap on $direction", dialog.customView!!, if (files) MultiColumnMode.TILED else MultiColumnMode.SPLIT, direction)
                        }
                    }
                    listOf(ExplorerKeys.MULTI_COLUMN, PluginCenterKeys.MULTI_COLUMN).forEach { assertEquals(direction, it.pinchDirection()) }
                    listOf(!files, files).forEach { other -> check("after choosing $direction", other, direction) }
                }
            }
            assertEquals("Nothing to report", 0, changes)
            assertEquals("The settings of the files stay", explorer, ExplorerKeys.MULTI_COLUMN.settings())
            assertEquals("The settings of the plugins stay", plugins, PluginCenterKeys.MULTI_COLUMN.settings())

            // "Use default" of either page. zh-CN: 任一界面的 "使用默认值".
            listOf(true, false).forEach { files ->
                key.set(key.candidates[more.ordinal])
                check("before \"Use default\"", files, more) { dialog ->
                    instrumentation.runOnMainSync {
                        useDefault(dialog)
                        assertPinchDirection("after \"Use default\"", dialog.customView!!, MultiColumnMode.TILED, default)
                    }
                    assertFalse("\"Use default\" removes the key", key.isStored())
                }
                check("after \"Use default\" of the other page", !files, default)
            }

            key.setStoredKey("key_removed")
            listOf(true, false).forEach { files -> check("an unknown value", files, default) }
            assertEquals("It is kept", "key_removed", key.storedKey())
        }
    }

    /**
     * In every mode, in portrait and then in landscape (where the dialog is lower than its content on a phone), every
     * enabled choice of the groups shown can be scrolled to and takes a real tap, which stores it.
     *
     * zh-CN: 每种模式下, 先竖屏再横屏 (手机横屏时对话框比内容矮), 显示的各组里每个可用的选项都能滚动到并真实点按, 点按即写入.
     */
    @Test
    fun everyEnabledChoiceCanBeScrolledToAndTapped() {
        val resolver = context.contentResolver
        val accelerometer = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        val userRotation = Settings.System.getInt(resolver, Settings.System.USER_ROTATION, Surface.ROTATION_0)
        val automation = instrumentation.uiAutomation
        try {
            ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
                listOf(false, true).forEach { rotated ->
                    if (rotated) {
                        assertTrue("rotated", automation.setRotation(UiAutomation.ROTATION_FREEZE_90))
                        awaitLandscape(scenario)
                    }
                    MultiColumnMode.entries.forEach { mode ->
                        val label = "${if (rotated) "landscape" else "portrait"} display, $mode"
                        val store = MemoryStore(mode)
                        var dialog: MaterialDialog? = null
                        scenario.onActivity { activity -> dialog = ColumnsDialog.show(activity, splitSpec(store)) {} }
                        instrumentation.waitForIdleSync()
                        val content = dialog!!.customView!!
                        var taps = 0
                        mode.groups.forEach { group ->
                            listOf(false, true).forEach { landscape ->
                                val radio = groupOf(content, group, landscape)
                                val values = buttons(radio).map { it.tag as Int }
                                values.forEach { value ->
                                    val button = radio.findViewWithTag<RadioButton>(value)
                                    var tappable = false
                                    instrumentation.runOnMainSync { tappable = button.isEnabled && !button.isChecked }
                                    if (tappable) {
                                        tap(button)
                                        taps += 1
                                        assertEquals("$label, $group ${orientation(landscape)}: a tap on $value", value, store.read(group, landscape))
                                    }
                                }
                            }
                        }
                        Log.i(TAG, "$label: $taps taps")
                        assertTrue("$label: something to tap", taps > 0)
                        listOf(MultiColumnPinchDirection.MORE_COLUMNS, MultiColumnPinchDirection.ENLARGE_ITEMS).forEach { direction ->
                            tap(pinchButton(content, direction))
                            assertEquals("$label: a tap on $direction", direction, store.pinchDirection())
                        }
                        instrumentation.runOnMainSync { dialog!!.dismiss() }
                    }
                }
            }
        } finally {
            shell(automation, "settings put system user_rotation $userRotation")
            shell(automation, "settings put system accelerometer_rotation $accelerometer")
            awaitDisplayRotation(userRotation)
        }
    }

    /**
     * T7: the summary of the "Multi-column" items has a form for each mode in every language: tiled keeps the summary of
     * the columns ("Auto (portrait 2, landscape 3)", "Portrait 2, landscape auto (3)"), split reads "Split: portrait 2,
     * landscape 3" and split and tiled "Split + tiled: portrait 2 x 1, landscape 3 x 2", each beginning with the name of
     * its mode; a host without panes reads a split mode as tiled (T18).
     *
     * zh-CN: T7: "多栏显示" 条目的副标题在各语言下每种模式各有一种写法: 平铺沿用列数的副标题 ("自动 (竖 2, 横 3)", "竖 2, 横 自动 (3)"),
     * 分栏为 "分栏: 竖 2, 横 3", 分栏 + 平铺为 "分栏 + 平铺: 竖 2 x 1, 横 3 x 2", 各以模式名称开头; 不支持分栏的宿主把分栏模式读作
     * 平铺 (T18).
     */
    @Test
    fun theSummaryHasAFormForEachModeInEveryLanguage() {
        fun layout(mode: MultiColumnMode, landscape: Boolean, panes: Int, columns: Int) = MultiColumnPolicy.Layout(mode, landscape, panes, columns, 200f)
        val tiled = MultiColumnPolicy.Counts(layout(MultiColumnMode.TILED, false, 1, 2), layout(MultiColumnMode.TILED, true, 1, 3))
        val split = MultiColumnPolicy.Counts(layout(MultiColumnMode.SPLIT, false, 2, 1), layout(MultiColumnMode.SPLIT, true, 3, 1))
        val splitTiled = MultiColumnPolicy.Counts(layout(MultiColumnMode.SPLIT_TILED, false, 2, 1), layout(MultiColumnMode.SPLIT_TILED, true, 3, 2))
        val auto = MultiColumnPolicy.Settings()
        val fixed = MultiColumnPolicy.Settings(columns = ColumnPolicy.Settings(portrait = 2, landscape = ColumnPolicy.AUTO))
        locales.forEach { locale ->
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })
            fun n(value: Int) = String.format(locale, "%d", value)
            fun assertOrder(label: String, summary: String, vararg parts: String) {
                var from = 0
                parts.forEach { part ->
                    val at = summary.indexOf(part, from)
                    assertTrue("$locale, $label: \"$part\" in order in \"$summary\"", at >= 0)
                    from = at + part.length
                }
                assertFalse("$locale, $label: no placeholder left in \"$summary\"", summary.contains('%'))
            }
            val splitName = localized.getString(R.string.entry_multi_column_mode_split)
            val splitTiledName = localized.getString(R.string.entry_multi_column_mode_split_tiled)
            val tiledAuto = ColumnsDialog.summary(localized, auto, true, tiled)
            val tiledFixed = ColumnsDialog.summary(localized, fixed, true, tiled)
            val splitSummary = ColumnsDialog.summary(localized, auto.copy(mode = MultiColumnMode.SPLIT), true, split)
            val splitTiledSummary = ColumnsDialog.summary(localized, auto.copy(mode = MultiColumnMode.SPLIT_TILED), true, splitTiled)
            assertOrder("tiled, auto", tiledAuto, n(2), n(3))
            assertOrder("tiled, fixed", tiledFixed, n(2), String.format(locale, localized.getString(R.string.text_explorer_columns_summary_auto_value), 3))
            assertOrder("split", splitSummary, "$splitName:", n(2), n(3))
            assertOrder("split + tiled", splitTiledSummary, "$splitTiledName:", "${n(2)} x ${n(1)}", "${n(3)} x ${n(2)}")
            assertTrue("$locale: split begins with its name", splitSummary.startsWith("$splitName:"))
            assertTrue("$locale: split + tiled begins with its name", splitTiledSummary.startsWith("$splitTiledName:"))
            listOf(tiledAuto, tiledFixed).forEach { summary ->
                assertFalse("$locale: tiled reads no split mode ($summary)", summary.startsWith("$splitName:") || summary.startsWith("$splitTiledName:"))
            }
            assertEquals("$locale: four forms", 4, setOf(tiledAuto, tiledFixed, splitSummary, splitTiledSummary).size)
            MultiColumnMode.entries.filter { it.isSplit }.forEach { mode ->
                assertEquals(
                    "$locale: a host without panes reads $mode as tiled",
                    ColumnsDialog.summary(localized, auto, false, tiled),
                    ColumnsDialog.summary(localized, auto.copy(mode = mode), false, tiled),
                )
            }
            Log.i(TAG, "$locale: $tiledAuto | $tiledFixed | $splitSummary | $splitTiledSummary")
        }
    }

    @Test
    fun theChoicesFitA360dpScreenInEveryLanguage() {
        // The content of a dialog on a 360dp wide screen is about 250dp (XQ-AT72: 308 of 418dp); 240dp leaves room, with
        // 16 numbers (the most a display can give) and the narrowest profile's numbers, in each of the three modes.
        // zh-CN: 360dp 宽屏幕上对话框内容约 250dp (XQ-AT72 为 418dp 中的 308dp); 取 240dp 留出余量, 数字取最多的 16 个与最窄规格的数字,
        // 三种模式各核对一次.
        val limitSets = listOf(
            MultiColumnPolicy.Limits(ColumnPolicy.Limits(4, 16), ColumnPolicy.Limits(4, 7), ColumnPolicy.Limits(4, 16)),
            MultiColumnPolicy.Limits(ColumnPolicy.Limits(4, 7), ColumnPolicy.Limits(2, 3), ColumnPolicy.Limits(2, 3)),
            MultiColumnPolicy.Limits(ColumnPolicy.Limits(2, 3), ColumnPolicy.Limits(2, 3), ColumnPolicy.Limits(1, 1)),
        )
        instrumentation.runOnMainSync {
            locales.forEach { locale ->
                val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
                val themed = ContextThemeWrapper(context, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
                limitSets.forEach { limits ->
                    listOf(240, 250, 308).forEach { widthDp ->
                        MultiColumnMode.entries.forEach { mode ->
                            val content = ColumnsDialog.Content(themed, splitSpec(MemoryStore(mode)), { limits }) {}.view
                            if (configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) content.layoutDirection = View.LAYOUT_DIRECTION_RTL
                            val width = (widthDp * themed.resources.displayMetrics.density).roundToInt()
                            content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                            content.layout(0, 0, width, content.measuredHeight)
                            val label = "$locale, ${limits.columns} / ${limits.panes}, ${widthDp}dp, $mode"
                            assertInside("$label, modes", content.findViewById(R.id.multi_column_mode))
                            mode.groups.forEach { group ->
                                listOf(false, true).forEach { landscape ->
                                    assertInside("$label, $group ${orientation(landscape)}", groupOf(content, group, landscape))
                                }
                            }
                            val lines = assertWholeText("$label, direction", pinchGroup(content), pinchNote(content), header(pinchGroup(content)) as TextView)
                            if (limits === limitSets[0]) Log.i(TAG, "$label: direction in ${pinchGroup(content).rowCount} row(s), $lines line(s), note ${pinchNote(content).lineCount} line(s)")
                            if (widthDp == 308 && limits.columns == ColumnPolicy.Limits(4, 16) && mode == MultiColumnMode.TILED) {
                                // A phone row of "Auto" and 1 to 10 or more wraps instead of running over.
                                // zh-CN: 手机上 "自动" 加 1 到 10 以上的一组换行而不溢出.
                                assertTrue("$locale: wrapped", (groups(content).getValue(true) as WrappingRadioGroup).rowCount > 1)
                            }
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
            // The modes and the pane groups of a host that shows panes mirror as well.
            // zh-CN: 宿主能分栏时, 模式与分栏的各组同样镜像.
            scenario.onActivity { activity ->
                val arabic = ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
                dialog = ColumnsDialog.show(arabic, splitSpec(MemoryStore(MultiColumnMode.SPLIT_TILED))) {}
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val content = dialog!!.customView!!
                val modes = content.findViewById<RadioGroup>(R.id.multi_column_mode)
                val tiled = modes.findViewWithTag<RadioButton>(MultiColumnMode.TILED.ordinal)
                assertTrue("\"Tiled\" at the right edge", modes.width - tiled.right <= modes.paddingRight + 1)
                assertEquals(dialog!!.context.getString(R.string.entry_multi_column_mode_tiled), tiled.text.toString())
                assertInside("ar, modes", modes)
                // The direction row (P11.2). zh-CN: 双指缩放方向一行 (P11.2).
                assertPinchDirection("ar", content, MultiColumnMode.SPLIT_TILED, MultiColumnPinchDirection.ENLARGE_ITEMS)
                assertWholeText("ar, direction", pinchGroup(content), pinchNote(content), header(pinchGroup(content)) as TextView)
                buttons(pinchGroup(content)).let { (first) ->
                    assertEquals("ar: the direction follows the layout", View.LAYOUT_DIRECTION_RTL, first.layoutDirection)
                    assertTrue("ar: the first direction at the right edge", pinchGroup(content).width - first.right <= pinchGroup(content).paddingRight + 1)
                    assertTrue("ar: its text starts at the right", first.compoundPaddingRight > first.compoundPaddingLeft)
                }
                listOf(MultiColumnGroup.PANES, MultiColumnGroup.PANE_COLUMNS).forEach { group ->
                    listOf(false, true).forEach { landscape ->
                        val radio = groupOf(content, group, landscape)
                        val first = buttons(radio).first()
                        assertTrue("$group ${orientation(landscape)}: the first at the right edge", radio.width - first.right <= radio.paddingRight + 1)
                        assertInside("ar, $group ${orientation(landscape)}", radio)
                    }
                }
                dialog!!.dismiss()
            }
        }
    }

    /**
     * T17: in landscape the dialog opens scrolled to the landscape groups of the mode, from the header of the first to all
     * numbers of the last in view (on a phone in landscape the dialog scrolls, and the groups would follow the portrait
     * ones below the fold). When the scroll area is lower than the headers and the groups together (360 x 640dp in
     * landscape), the header of the first is in view and the groups fill the rest down to the bottom of the area. Checked
     * for the file list ("Columns") and for a host that shows panes in split + tiled ("Panes" and "Columns per pane").
     *
     * zh-CN: T17: 横屏时对话框打开即滚动到当前模式的横屏各组, 从第一组的标题到最后一组的全部数字都可见 (手机横屏时对话框需要滚动,
     * 这些组排在竖屏各组之后会落在可见区域以下). 滚动区域比这些标题与组合起来还矮时 (360 x 640dp 横屏), 第一组的标题可见, 各组占满
     * 余下的高度直到区域底部. 文件列表 ("列数") 与宿主能分栏时的分栏 + 平铺 ("分栏数" 与 "每栏列数") 各核对一次.
     */
    @Test
    fun inLandscapeTheDialogOpensOnTheLandscapeGroups() {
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
                assertLandscapeGroupsInView("files", dialog!!, listOf(R.id.explorer_columns_landscape))
                instrumentation.runOnMainSync { dialog!!.dismiss() }
                scenario.onActivity { activity -> dialog = ColumnsDialog.show(activity, splitSpec(MemoryStore(MultiColumnMode.SPLIT_TILED))) {} }
                assertLandscapeGroupsInView("split + tiled", dialog!!, listOf(R.id.multi_column_panes_landscape, R.id.multi_column_pane_columns_landscape))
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

    /**
     * Waits until the groups of [ids] (the landscape groups of the mode, in order) are in view as T17 wants, then checks.
     * The dialog lays its content out again when its width is capped after it shows, so the check waits.
     * zh-CN: 等待 [ids] 对应的各组 (当前模式的横屏各组, 按顺序) 按 T17 的要求可见后核对. 对话框显示后限制宽度会重新布局内容, 因此需要等待.
     */
    private fun assertLandscapeGroupsInView(label: String, dialog: MaterialDialog, ids: List<Int>) {
        val visible = Rect()
        val area = Rect()
        var shown = false
        var report = ""
        val deadline = SystemClock.uptimeMillis() + 5000
        while (true) {
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val content = dialog.customView as LinearLayout
                val scroll = content.parent as View
                val groups = ids.map { content.findViewById<View>(it) }
                val header = header(groups.first())
                val room = scroll.height - scroll.paddingTop - scroll.paddingBottom
                val fits = groups.last().bottom - header.top <= room
                val headerShown = if (header.getGlobalVisibleRect(visible)) visible.height() else 0
                var lowest = 0
                val groupsShown = groups.map { group ->
                    if (group.getGlobalVisibleRect(visible)) visible.height().also { lowest = maxOf(lowest, visible.bottom) } else 0
                }
                scroll.getGlobalVisibleRect(area)
                shown = headerShown == header.height && when {
                    fits -> groups.zip(groupsShown).all { (group, height) -> height == group.height }
                    else -> groupsShown.first() > 0 && lowest >= area.bottom - scroll.paddingBottom
                }
                report = "header $headerShown of ${header.height}, groups $groupsShown of ${groups.map { it.height }}, " +
                        "room $room (${if (fits) "fits" else "lower than all"}), scrollY ${scroll.scrollY}"
            }
            if (shown || SystemClock.uptimeMillis() > deadline) break
            SystemClock.sleep(100)
        }
        Log.i(TAG, "landscape dialog, $label: $report")
        assertTrue("$label: the landscape groups are in view: $report", shown)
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
