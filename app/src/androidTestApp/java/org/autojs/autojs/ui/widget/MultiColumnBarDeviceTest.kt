package org.autojs.autojs.ui.widget

import android.app.UiAutomation
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The floating bar of the multi-column lists (docs/multi-column/ROADMAP.md P3.1, T9, T21 - T23), on a container laid
 * over a real page with a host that records what the bar asks of it and an in-memory store.
 *
 * The bar appears at the bottom of the list area above what the host puts below it, at most 480dp wide and centred, and
 * hides 3 seconds after it shows; a touch on it holds the timer and starts it again when the finger lifts. Dragging the
 * slider lays the list out with each step at once and stores the number of the current orientation (only that one) when
 * the finger lifts, a keyboard or TalkBack change is stored at once, a pinch moves the slider along and holds the timer.
 * The segments switch the mode and with it the group of the slider (a page without panes shows no segments and reads a
 * stored split mode as tiled), the button hides the bar and opens the dialog, Arabic mirrors the bar and its slider, and
 * a longer "Time to take action" of the accessibility settings keeps the bar longer.
 *
 * zh-CN: 多栏列表的浮动条 (docs/multi-column/ROADMAP.md P3.1, T9, T21 - T23), 放在叠加于真实页面之上的容器中, 宿主记录浮动条对它的请求,
 * 设置存于内存.
 *
 * 浮动条出现在列表区域底部, 位于宿主放在其下方的内容之上, 宽度至多 480dp 且居中, 显示 3 秒后隐藏; 触摸浮动条时暂停计时, 手指抬起后
 * 重新计时. 拖动滑块时每到一档立即按该档排列列表, 手指抬起时只写入当前方向的数字, 键盘或 TalkBack 的修改立即写入, 双指缩放同步移动
 * 滑块并暂停计时. 分段切换模式, 滑块调节的组随之改变 (不能分栏的页面不显示分段, 存储的分栏模式按平铺读取), 按钮隐藏浮动条并打开对话框,
 * 阿拉伯语镜像浮动条与滑块, 无障碍设置中更长的 "操作执行时长" 让浮动条显示更久.
 */
@RunWith(AndroidJUnit4::class)
class MultiColumnBarDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    /** An in-memory store with a count of the writes. zh-CN: 内存中的设置, 记录写入次数. */
    private class MemoryStore(private var mode: MultiColumnMode = MultiColumnMode.TILED) : MultiColumnStore {

        val values = HashMap<Pair<MultiColumnGroup, Boolean>, Int>()
        private var direction = MultiColumnPinchDirection.ENLARGE_ITEMS
        var writes = 0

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
        }
    }

    /**
     * A list that shows [current] for "Auto" and allows up to [limit], recording the previews, the changes and the
     * dialogs the bar asks for.
     *
     * zh-CN: "自动" 时显示 [current], 最多允许 [limit] 的列表, 记录浮动条请求的预览, 修改与对话框.
     */
    private class FakeHost(val landscape: Boolean = false, val current: Int = 3, val limit: Int = 5) : MultiColumnBar.Host {

        val previews = ArrayList<Pair<MultiColumnGroup, Int?>>()
        var changes = 0
        var dialogs = 0
        var offset: () -> Int = { 0 }

        override fun landscape() = landscape

        override fun current(group: MultiColumnGroup) = current

        override fun limit(group: MultiColumnGroup) = limit

        override fun preview(group: MultiColumnGroup, setting: Int?) {
            previews += group to setting
        }

        override fun onChanged() {
            changes += 1
        }

        override fun openDialog() {
            dialogs += 1
        }

        override fun bottomOffset() = offset()
    }

    private class Fixture(val container: FrameLayout, val bar: MultiColumnBar, val store: MemoryStore, val host: FakeHost) {
        val root: View get() = bar.view
        val modes: RadioGroup get() = root.findViewById(R.id.multi_column_bar_modes)
        val title: TextView get() = root.findViewById(R.id.multi_column_bar_title)
        val value: TextView get() = root.findViewById(R.id.multi_column_bar_value)
        val settings: ImageButton get() = root.findViewById(R.id.multi_column_bar_settings)
        val slider: SeekBar get() = root.findViewById(R.id.multi_column_bar_slider)
        fun segment(mode: MultiColumnMode): RadioButton = root.findViewById(bar.modeButtonId(mode))
    }

    /**
     * Runs [block] with a bar on a container laid over a real page (in [locale] when given, mirrored as that locale
     * reads), placed above the navigation bar where the page reaches below it.
     *
     * zh-CN: 在叠加于真实页面之上的容器中放一个浮动条后运行 [block] (给出 [locale] 时使用该语言, 并按其书写方向镜像), 页面延伸到导航栏
     * 之下时浮动条位于导航栏之上.
     */
    private fun withBar(
        store: MemoryStore = MemoryStore(),
        host: FakeHost = FakeHost(),
        supportsSplit: Boolean = false,
        locale: Locale? = null,
        block: (Fixture) -> Unit,
    ) {
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            var fixture: Fixture? = null
            scenario.onActivity { activity ->
                val barContext: Context = locale?.let {
                    val configuration = Configuration(activity.resources.configuration).apply { setLocale(it) }
                    ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
                } ?: activity
                val container = FrameLayout(barContext).apply { layoutDirection = barContext.resources.configuration.layoutDirection }
                activity.findViewById<ViewGroup>(android.R.id.content).addView(
                    container,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
                host.offset = { navigationBarOverlap(container) }
                fixture = Fixture(container, MultiColumnBar(container, store, supportsSplit, host), store, host)
            }
            instrumentation.waitForIdleSync()
            try {
                block(fixture!!)
            } finally {
                instrumentation.runOnMainSync { fixture!!.bar.detach() }
            }
        }
    }

    /** How far [container] reaches below the top of the navigation bar. zh-CN: [container] 伸入导航栏的高度. */
    private fun navigationBarOverlap(container: View): Int {
        val insets = ViewCompat.getRootWindowInsets(container)?.getInsets(WindowInsetsCompat.Type.navigationBars()) ?: return 0
        val location = IntArray(2)
        container.getLocationInWindow(location)
        return max(0, location[1] + container.height - (container.rootView.height - insets.bottom))
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()

    /** Shows the bar and returns the time it showed. zh-CN: 显示浮动条并返回显示的时间. */
    private fun show(f: Fixture): Long {
        var at = 0L
        instrumentation.runOnMainSync {
            f.bar.show()
            at = SystemClock.uptimeMillis()
        }
        // Lets the bar slide in. zh-CN: 等浮动条滑入.
        SystemClock.sleep(300)
        instrumentation.waitForIdleSync()
        return at
    }

    private fun shown(f: Fixture): Boolean {
        var shown = false
        instrumentation.runOnMainSync { shown = f.bar.isShown }
        return shown
    }

    /**
     * Checks that the bar still shows a little before [timeout] after [from] and hides soon after it, not before it.
     *
     * zh-CN: 核对浮动条在 [from] 之后接近 [timeout] 时仍显示, 并在其后不久隐藏, 不早于 [timeout].
     */
    private fun assertHidesAfter(f: Fixture, from: Long, timeout: Long, label: String) {
        SystemClock.sleep(max(0L, from + timeout - 500 - SystemClock.uptimeMillis()))
        assertTrue("$label: still shown ${timeout - 500} ms after", shown(f))
        val deadline = from + timeout + 2000
        while (shown(f) && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(20)
        val hiddenAt = SystemClock.uptimeMillis()
        assertFalse("$label: hidden within ${timeout + 2000} ms", shown(f))
        assertTrue("$label: not hidden before $timeout ms (${hiddenAt - from} ms)", hiddenAt - from >= timeout - 50)
        SystemClock.sleep(400)
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { assertFalse("$label: gone after the animation", f.root.isVisible) }
        Log.i(TAG, "$label: hidden ${hiddenAt - from} ms after")
    }

    /** The center of [view] on the screen. zh-CN: [view] 在屏幕上的中心点. */
    private fun center(view: View): Pair<Float, Float> {
        val location = IntArray(2)
        var size = 0 to 0
        instrumentation.runOnMainSync {
            view.getLocationOnScreen(location)
            size = view.width to view.height
        }
        return location[0] + size.first / 2f to location[1] + size.second / 2f
    }

    /** A real tap at the center of [view]. zh-CN: 在 [view] 中心真实点按一次. */
    private fun tap(view: View) {
        val (x, y) = center(view)
        val down = SystemClock.uptimeMillis()
        instrumentation.sendPointerSync(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        instrumentation.sendPointerSync(MotionEvent.obtain(down, down + 50, MotionEvent.ACTION_UP, x, y, 0))
        instrumentation.waitForIdleSync()
    }

    /**
     * The point of the slider at [setting] on the screen: steps run from the start edge (the right one in RTL).
     *
     * zh-CN: 滑块上 [setting] 一档在屏幕上的位置: 各档从起始边 (RTL 时为右边) 排起.
     */
    private fun sliderPoint(f: Fixture, setting: Int): Pair<Float, Float> {
        val location = IntArray(2)
        var x = 0f
        var y = 0f
        instrumentation.runOnMainSync {
            val slider = f.slider
            slider.getLocationOnScreen(location)
            val progress = if (f.bar.group.allowsAuto) setting else setting - 1
            val available = slider.width - slider.paddingLeft - slider.paddingRight
            val fraction = progress.toFloat() / slider.max
            val offset = if (slider.layoutDirection == View.LAYOUT_DIRECTION_RTL) 1 - fraction else fraction
            x = (location[0] + slider.paddingLeft + available * offset).roundToInt().toFloat()
            y = location[1] + slider.height / 2f
        }
        return x to y
    }

    /**
     * Drags the slider from the first of [settings] through the others, running [check] after each step, and lifts the
     * finger at the last.
     *
     * zh-CN: 从 [settings] 的第一档起拖动滑块依次经过其余各档, 每到一档运行 [check], 在最后一档抬起手指.
     */
    private fun drag(f: Fixture, settings: List<Int>, check: (Int) -> Unit) {
        val points = settings.map { sliderPoint(f, it) }
        val down = SystemClock.uptimeMillis()
        var (x, y) = points.first()
        instrumentation.sendPointerSync(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        settings.zip(points).drop(1).forEach { (setting, point) ->
            // Two moves per step, so that a slider in a scrolling container starts its drag past the touch slop first.
            // zh-CN: 每档移动两次, 使处于滚动容器中的滑块先越过触摸阈值开始拖动.
            val (toX, toY) = point
            val midX = (x + toX) / 2
            instrumentation.sendPointerSync(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, midX, toY, 0))
            instrumentation.sendPointerSync(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, toX, toY, 0))
            // The platform resamples the moves at the frame time and extrapolates the last two of them, which takes the
            // slider up to a step past its point (P8.1), and it keeps the extrapolated point for as long as the following
            // moves are at the same point (InputConsumer: a finger that rests is not to jitter), so that a move at the
            // same point does not bring the slider back (P14.3). A pixel further and back does: the two points differ, and
            // what is extrapolated from them is less than a pixel.
            // zh-CN: 系统按帧时间重采样移动事件, 并沿最后两次移动外推, 滑块因此最多越过目标一档 (P8.1); 只要之后的移动仍在同一点, 系统就沿用外推出的点
            // (InputConsumer: 手指停住时不应抖动), 所以在同一点再移动一次并不能让滑块回来 (P14.3). 多移动一个像素再移回来可以: 两点不同, 且由此外推的距离
            // 不足一个像素.
            for (offset in listOf(1f, 0f)) {
                SystemClock.sleep(FRAME_MS)
                instrumentation.sendPointerSync(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, toX + offset, toY, 0))
            }
            instrumentation.waitForIdleSync()
            x = toX
            y = toY
            check(setting)
        }
        instrumentation.sendPointerSync(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0))
        instrumentation.waitForIdleSync()
    }

    /** The text of the bar for [setting] of [group]. zh-CN: 浮动条对 [group] 的 [setting] 显示的文字. */
    private fun valueText(context: Context, group: MultiColumnGroup, setting: Int, current: Int = 3): String = when {
        group.allowsAuto && setting == ColumnPolicy.AUTO -> context.getString(R.string.text_multi_column_bar_auto, current)
        group == MultiColumnGroup.PANES -> context.resources.getQuantityString(R.plurals.text_n_panes, setting, setting)
        else -> context.resources.getQuantityString(R.plurals.text_n_columns, setting, setting)
    }

    /**
     * The bar appears at the bottom of the list area above what lies below it, at most 480dp wide and centred, with the
     * group of the mode for the orientation, and hides 3 seconds after it shows.
     *
     * zh-CN: 浮动条出现在列表区域底部, 位于其下方内容之上, 宽度至多 480dp 且居中, 显示当前模式在当前方向的组, 显示 3 秒后隐藏.
     */
    @Test
    fun theBarAppearsAtTheBottomAndHidesAfterThreeSeconds() {
        withBar { f ->
            instrumentation.runOnMainSync {
                assertFalse("hidden at first", f.bar.isShown)
                assertFalse("gone at first", f.root.isVisible)
            }
            val from = show(f)
            instrumentation.runOnMainSync {
                val root = f.root
                assertTrue("shown", f.bar.isShown && root.isVisible)
                assertEquals("faded in", 1f, root.alpha)
                assertEquals("slid in", 0f, root.translationY)
                val bottom = dp(12) + f.host.offset()
                assertEquals("above the navigation bar or what the host puts below", f.container.height - bottom, root.bottom)
                val expectedWidth = minOf(f.container.width - 2 * dp(12), dp(MultiColumnBarLayout.MAX_WIDTH_DP))
                assertTrue("width ${root.width}, expected $expectedWidth", abs(root.width - expectedWidth) <= 1)
                assertTrue("centred", abs((root.left + root.right) - f.container.width) <= 2)
                assertFalse("a page without panes has no segments", f.modes.isVisible)
                assertEquals(context.getString(ColumnsDialog.headerOf(MultiColumnGroup.COLUMNS, false)), f.title.text.toString())
                assertEquals(valueText(context, MultiColumnGroup.COLUMNS, ColumnPolicy.AUTO), f.value.text.toString())
                assertEquals("Auto and 1 to the limit", 5, f.slider.max)
                assertEquals(0, f.slider.progress)
                assertEquals(context.getString(R.string.text_multi_column), f.settings.contentDescription.toString())
            }
            assertHidesAfter(f, from, MultiColumnBar.TIMEOUT_MILLIS, "shown")
        }
    }

    /**
     * A touch on the bar holds the timer while the finger is down, and the bar hides 3 seconds after the finger lifts.
     *
     * zh-CN: 手指按在浮动条上期间暂停计时, 抬起 3 秒后浮动条隐藏.
     */
    @Test
    fun aTouchOnTheBarHoldsTheTimerAndStartsItAgain() {
        withBar { f ->
            show(f)
            SystemClock.sleep(2000)
            val (x, y) = center(f.title)
            val down = SystemClock.uptimeMillis()
            instrumentation.sendPointerSync(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
            SystemClock.sleep(2500)
            assertTrue("held while the finger is down (4.5 s after it showed)", shown(f))
            val up = SystemClock.uptimeMillis()
            instrumentation.sendPointerSync(MotionEvent.obtain(down, up, MotionEvent.ACTION_UP, x, y, 0))
            assertHidesAfter(f, up, MultiColumnBar.TIMEOUT_MILLIS, "after the touch")
        }
    }

    /**
     * Dragging the slider lays the list out with each step at once without storing anything, shows the number of the
     * step ("Auto (3)", "n columns"), and stores the step where the finger lifts for the current orientation only.
     *
     * zh-CN: 拖动滑块时每到一档立即按该档排列列表且不写入, 显示该档的数字 ("自动 (3)", "n 列"), 手指抬起时只为当前方向写入该档.
     */
    @Test
    fun theSliderLaysTheListOutAtEachStepAndStoresTheOrientationOnRelease() {
        listOf(false, true).forEach { landscape ->
            val label = if (landscape) "landscape" else "portrait"
            val host = FakeHost(landscape = landscape)
            withBar(host = host) { f ->
                show(f)
                instrumentation.runOnMainSync {
                    assertEquals(context.getString(ColumnsDialog.headerOf(MultiColumnGroup.COLUMNS, landscape)), f.title.text.toString())
                }
                drag(f, listOf(0, 1, 2, 3, 4, 5, 0, 2)) { setting ->
                    instrumentation.runOnMainSync {
                        assertEquals("$label: laid out at $setting", MultiColumnGroup.COLUMNS to setting, host.previews.lastOrNull())
                        assertEquals("$label: nothing stored while dragging", 0, f.store.writes)
                        assertEquals("$label: no change while dragging", 0, host.changes)
                        assertEquals(valueText(context, MultiColumnGroup.COLUMNS, setting), f.value.text.toString())
                        assertTrue("$label: shown while dragging", f.bar.isShown)
                    }
                }
                instrumentation.runOnMainSync {
                    assertEquals("$label: stored on release", 2, f.store.read(MultiColumnGroup.COLUMNS, landscape))
                    assertNull("$label: the other orientation is kept", f.store.values[MultiColumnGroup.COLUMNS to !landscape])
                    assertEquals("$label: one write", 1, f.store.writes)
                    assertEquals("$label: back to the stored setting", MultiColumnGroup.COLUMNS to null, host.previews.last())
                    assertEquals("$label: one change", 1, host.changes)
                    assertEquals(valueText(context, MultiColumnGroup.COLUMNS, 2), f.value.text.toString())
                    assertEquals(2, f.slider.progress)
                }
            }
        }
    }

    /**
     * A change without a drag (a keyboard, TalkBack) is stored at once.
     *
     * zh-CN: 不经拖动的修改 (键盘, TalkBack) 立即写入.
     */
    @Test
    fun aChangeWithoutADragIsStoredAtOnce() {
        withBar { f ->
            show(f)
            instrumentation.runOnMainSync {
                // The key towards the end of the slider: left in a right-to-left layout (the matrix of P8.1 also runs with the
                // app in Arabic). zh-CN: 朝滑块末端的方向键: 从右到左布局中为左 (P8.1 的矩阵也以阿拉伯语运行宿主).
                val forward = if (f.slider.layoutDirection == View.LAYOUT_DIRECTION_RTL) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
                f.slider.onKeyDown(forward, KeyEvent(KeyEvent.ACTION_DOWN, forward))
                assertEquals("a key", 1, f.store.read(MultiColumnGroup.COLUMNS, false))
                assertEquals(1, f.store.writes)
                assertEquals(1, f.host.changes)
                assertEquals(MultiColumnGroup.COLUMNS to null, f.host.previews.last())
                assertEquals(valueText(context, MultiColumnGroup.COLUMNS, 1), f.value.text.toString())
                assertTrue("an accessibility action", f.slider.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null))
                assertEquals(2, f.store.read(MultiColumnGroup.COLUMNS, false))
                assertEquals(2, f.store.writes)
                assertEquals(2, f.host.changes)
                assertEquals(valueText(context, MultiColumnGroup.COLUMNS, 2), f.value.text.toString())
            }
        }
    }

    /**
     * A pinch shows the bar, moves its slider along without storing anything (the host stores the pinch) and holds the
     * timer until it ends; then the bar shows the stored number and hides 3 seconds later.
     *
     * zh-CN: 双指缩放显示浮动条, 同步移动滑块且不写入 (由宿主写入缩放结果), 结束前暂停计时; 结束后浮动条显示已存储的数字, 3 秒后隐藏.
     */
    @Test
    fun aPinchMovesTheSliderAndHoldsTheTimer() {
        withBar { f ->
            instrumentation.runOnMainSync {
                f.bar.onPinchStart()
                assertTrue("shown by the pinch", f.bar.isShown)
                f.bar.onPinch(4)
                assertEquals(4, f.slider.progress)
                assertEquals(valueText(context, MultiColumnGroup.COLUMNS, 4), f.value.text.toString())
                assertEquals("the bar stores nothing", 0, f.store.writes)
                assertTrue("the host lays out the pinch", f.host.previews.isEmpty())
            }
            SystemClock.sleep(MultiColumnBar.TIMEOUT_MILLIS + 500)
            assertTrue("held during the pinch", shown(f))
            var from = 0L
            instrumentation.runOnMainSync {
                f.store.write(MultiColumnGroup.COLUMNS, false, 4)
                f.bar.onPinchEnd()
                from = SystemClock.uptimeMillis()
                assertEquals(4, f.slider.progress)
                assertEquals(valueText(context, MultiColumnGroup.COLUMNS, 4), f.value.text.toString())
            }
            assertHidesAfter(f, from, MultiColumnBar.TIMEOUT_MILLIS, "after the pinch")
        }
    }

    /**
     * The segments switch the mode and with it the group of the slider (T8): "Columns" when tiled, "Panes" (no "Auto")
     * when split, "Columns per pane" when split and tiled. A page without panes shows no segments and reads a stored
     * split mode as tiled (T18).
     *
     * zh-CN: 分段切换模式, 滑块调节的组随之改变 (T8): 平铺为 "列数", 分栏为 "分栏数" (没有 "自动"), 分栏 + 平铺为 "每栏列数". 不能分栏的
     * 页面不显示分段, 存储的分栏模式按平铺读取 (T18).
     */
    @Test
    fun theSegmentsSwitchTheModeAndTheGroupOfTheSlider() {
        withBar(supportsSplit = true) { f ->
            show(f)
            instrumentation.runOnMainSync {
                assertTrue("segments", f.modes.isVisible)
                assertEquals(f.segment(MultiColumnMode.TILED).id, f.modes.checkedRadioButtonId)
                assertEquals(MultiColumnGroup.COLUMNS, f.bar.group)
            }
            val expected = listOf(
                Triple(MultiColumnMode.SPLIT, MultiColumnGroup.PANES, 4),
                Triple(MultiColumnMode.SPLIT_TILED, MultiColumnGroup.PANE_COLUMNS, 5),
                Triple(MultiColumnMode.TILED, MultiColumnGroup.COLUMNS, 5),
            )
            expected.forEachIndexed { index, (mode, group, max) ->
                tap(f.segment(mode))
                instrumentation.runOnMainSync {
                    assertEquals("$mode stored", mode, f.store.mode())
                    assertEquals("$mode: a change", index + 1, f.host.changes)
                    assertEquals(f.segment(mode).id, f.modes.checkedRadioButtonId)
                    assertEquals("$mode: group", group, f.bar.group)
                    assertEquals(context.getString(ColumnsDialog.headerOf(group, false)), f.title.text.toString())
                    assertEquals("$mode: steps", max, f.slider.max)
                    assertEquals(valueText(context, group, group.default), f.value.text.toString())
                    assertTrue("$mode: still shown", f.bar.isShown)
                }
            }
        }
        withBar(store = MemoryStore(MultiColumnMode.SPLIT)) { f ->
            show(f)
            instrumentation.runOnMainSync {
                assertFalse("no segments", f.modes.isVisible)
                assertEquals("a stored split mode reads as tiled", MultiColumnGroup.COLUMNS, f.bar.group)
                assertEquals(context.getString(ColumnsDialog.headerOf(MultiColumnGroup.COLUMNS, false)), f.title.text.toString())
                assertEquals("the stored mode is kept", MultiColumnMode.SPLIT, f.store.mode())
            }
        }
    }

    /** The button hides the bar and opens the dialog. zh-CN: 按钮隐藏浮动条并打开对话框. */
    @Test
    fun theButtonHidesTheBarAndOpensTheDialog() {
        withBar { f ->
            show(f)
            tap(f.settings)
            instrumentation.runOnMainSync {
                assertEquals("the dialog", 1, f.host.dialogs)
                assertFalse("hidden", f.bar.isShown)
                assertEquals("nothing stored", 0, f.store.writes)
            }
        }
    }

    /**
     * Arabic mirrors the bar: "Tiled" at the right, the button at the left of the title, the slider growing to the left,
     * and the texts in Arabic.
     *
     * zh-CN: 阿拉伯语镜像浮动条: "平铺" 在右, 按钮在标题左侧, 滑块向左增大, 文字为阿拉伯语.
     */
    @Test
    fun arabicMirrorsTheBar() {
        withBar(supportsSplit = true, locale = Locale.forLanguageTag("ar")) { f ->
            show(f)
            val arabic = f.container.context
            instrumentation.runOnMainSync {
                assertEquals(View.LAYOUT_DIRECTION_RTL, f.root.layoutDirection)
                val tiled = f.segment(MultiColumnMode.TILED)
                val splitTiled = f.segment(MultiColumnMode.SPLIT_TILED)
                assertTrue("\"Tiled\" at the right (${tiled.left} > ${splitTiled.left})", tiled.left > splitTiled.left)
                assertTrue("\"Tiled\" at the right edge", f.modes.width - tiled.right <= f.modes.paddingRight + 1)
                assertEquals(arabic.getString(R.string.entry_multi_column_mode_tiled), tiled.text.toString())
                assertTrue("the button at the left of the title", f.settings.right <= f.title.left)
                assertEquals(arabic.getString(ColumnsDialog.headerOf(MultiColumnGroup.COLUMNS, false)), f.title.text.toString())
                assertEquals(valueText(arabic, MultiColumnGroup.COLUMNS, ColumnPolicy.AUTO), f.value.text.toString())
                // Not the English text, also when the app itself runs in Arabic. zh-CN: 不是英文文字, 宿主本身以阿拉伯语运行时也是如此.
                val english = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) })
                assertNotEquals("in Arabic", valueText(english, MultiColumnGroup.COLUMNS, ColumnPolicy.AUTO), f.value.text.toString())
                assertEquals(View.LAYOUT_DIRECTION_RTL, f.slider.layoutDirection)
            }
            val start = sliderPoint(f, 0).first
            val three = sliderPoint(f, 3).first
            assertTrue("the slider grows to the left ($three < $start)", three < start)
            drag(f, listOf(0, 3)) { setting ->
                instrumentation.runOnMainSync { assertEquals(MultiColumnGroup.COLUMNS to setting, f.host.previews.lastOrNull()) }
            }
            instrumentation.runOnMainSync { assertEquals(3, f.store.read(MultiColumnGroup.COLUMNS, false)) }
        }
    }

    /**
     * A longer "Time to take action" of the accessibility settings keeps the bar longer, a shorter one does not shorten
     * its 3 seconds (Android 10 and above; the setting applies without an accessibility service).
     *
     * zh-CN: 无障碍设置中更长的 "操作执行时长" 让浮动条显示更久, 更短的不会缩短其 3 秒 (Android 10 及以上; 该设置无需无障碍服务即生效).
     */
    @Test
    fun aLongerTimeToTakeActionKeepsTheBarLonger() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val automation = instrumentation.uiAutomation
        val key = "accessibility_interactive_ui_timeout_ms"
        val previous = shellOutput(automation, "settings get secure $key").trim()
        val manager = context.getSystemService(AccessibilityManager::class.java)
        fun awaitTimeout(millis: Int) {
            val deadline = SystemClock.uptimeMillis() + 10000
            while (manager.getRecommendedTimeoutMillis(0, AccessibilityManager.FLAG_CONTENT_CONTROLS) != millis && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(100)
            }
            assertEquals("the system reports $millis ms", millis, manager.getRecommendedTimeoutMillis(0, AccessibilityManager.FLAG_CONTENT_CONTROLS))
        }
        try {
            shell(automation, "settings put secure $key 6000")
            awaitTimeout(6000)
            assertEquals(6000L, MultiColumnBar.recommendedTimeoutMillis(context))
            withBar { f -> assertHidesAfter(f, show(f), 6000L, "time to take action 6 s") }
            shell(automation, "settings put secure $key 1000")
            awaitTimeout(1000)
            assertEquals("not shorter than 3 s", MultiColumnBar.TIMEOUT_MILLIS, MultiColumnBar.recommendedTimeoutMillis(context))
        } finally {
            if (previous.isEmpty() || previous == "null") shell(automation, "settings delete secure $key") else shell(automation, "settings put secure $key $previous")
        }
    }

    private fun shell(automation: UiAutomation, command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun shellOutput(automation: UiAutomation, command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { String(it.readBytes()) }

    private companion object {
        const val TAG = "MultiColumnBarTest"
        const val FRAME_MS = 40L
    }
}
