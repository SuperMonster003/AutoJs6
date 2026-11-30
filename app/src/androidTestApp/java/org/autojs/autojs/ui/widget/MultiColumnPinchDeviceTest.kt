package org.autojs.autojs.ui.widget

import android.Manifest
import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.SeekBar
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginCenterFragment
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginCenterItemAdapter
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets
import org.autojs.autojs.core.plugin.center.PluginCenterViewModel
import org.autojs.autojs.core.plugin.center.PluginFilterStore
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.explorer.ExplorerColumnPolicy
import org.autojs.autojs.ui.explorer.ExplorerView
import org.autojs.autojs.ui.main.MainActivity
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
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The pinch of the multi-column lists on the pages that get it (docs/multi-column/ROADMAP.md P3.2, T8 / T9, T26 / T27),
 * driven by injected touches: two fingers on the list of the plugin center (its own page and the "Plugins" tab of the
 * home page) and of the main file page change the column count one step at a time, laid out at once and anchored at the
 * row under the fingers, store it for the current orientation only and show the floating bar. The pinch starts no pull
 * to refresh (a finger moving down at the top), turns no page of the home pager (a finger moving towards a neighbour),
 * starts no long press or selection and keeps a selection as it is; the bar keeps clear of the floating button and of the
 * selection toolbar. While the list refreshes nothing happens. One finger still pulls to refresh, long-presses into a
 * selection and swipes to the next page. The deferred plugins page and the file lists of other hosts get no pinch. The
 * setting of the direction (P11.1) applies to the next pinch in each of the three modes on both pages, with the page
 * left alone, and the row under the fingers stays there in both directions.
 *
 * zh-CN: 多栏列表在接入的页面上的双指缩放 (docs/multi-column/ROADMAP.md P3.2, T8 / T9, T26 / T27), 以注入的触摸驱动: 在插件中心
 * (独立页与主页 "插件" 标签) 与主界面文件页的列表上双指缩放逐档改变列数, 立即排列并以两指下的行为锚点, 只写入当前方向的设置,
 * 并显示浮动条. 缩放不会触发下拉刷新 (列表顶部向下移动的手指), 不会翻动主页的页面 (朝相邻页移动的手指), 不会触发长按或选择,
 * 已有的选择保持不变; 浮动条避开悬浮按钮与多选工具栏. 列表刷新期间缩放不起作用. 单指仍可下拉刷新, 长按进入选择, 滑动翻页.
 * 延后显示的插件页与其他宿主的文件列表没有缩放. 方向设置 (P11.1) 在两个界面的三种模式下对下一次缩放即生效, 页面不必重新加载, 两个
 * 方向下两指下的行都保持在原处.
 */
@RunWith(AndroidJUnit4::class)
class MultiColumnPinchDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val density: Float get() = context.resources.displayMetrics.density

    private val restores = ArrayList<() -> Unit>()

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    // The stored state the tests change is put back after each of them, written at once. Both lists start tiled with one
    // column in both orientations, so that a pinch has a step to take wherever the width allows two.
    // zh-CN: 测试会改变的已保存状态在每个用例后同步还原. 两个列表都从平铺, 两个方向各 1 列开始, 只要宽度容得下 2 列, 缩放就有一档可变.
    @Before
    fun startFromOneTiledColumn() {
        keep(PluginCenterKeys.PLUGIN_CENTER_DISPLAY_MODE)
        keep(PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT)
        keep(PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANES_PORTRAIT)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANES_LANDSCAPE)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE)
        keep(ExplorerKeys.EXPLORER_DISPLAY_MODE)
        keep(ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE)
        keep(ExplorerKeys.EXPLORER_PANES_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_PANES_LANDSCAPE)
        keep(ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE)
        keep(ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION)
        keep(ExplorerKeys.EXPLORER_RECENT_ITEMS)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE_STATE)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE)
        keep(MiscStateKeys.EXPLORER_VIEW_CURRENT)
        keep(MiscStateKeys.EXPLORER_VIEW_ROOT)
        keep(MiscStateKeys.EXPLORER_VIEW_HISTORY)
        keep(MiscStateKeys.SETUP_WIZARD_WELCOME_DONE)
        listOf(PluginCenterKeys.MULTI_COLUMN, ExplorerKeys.MULTI_COLUMN).forEach { store ->
            store.setMode(MultiColumnMode.TILED)
            store.write(MultiColumnGroup.COLUMNS, false, 1)
            store.write(MultiColumnGroup.COLUMNS, true, 1)
            store.setPinchDirection(MultiColumnPinchDirection.ENLARGE_ITEMS)
        }
    }

    @After
    fun restoreTheStoredState() {
        restores.asReversed().forEach { it() }
        restores.clear()
    }

    @Test
    fun onThePluginCenterPageAPinchChangesTheColumnsAndNothingElse() = withCenterPage { target ->
        target.awaitReady()
        val list = main { target.list() }
        log("center page", target)

        // Anchored at the row under the fingers; two long press timeouts of holding start no long press.
        // zh-CN: 以两指下的行为锚点; 按住两倍长按时长也不会触发长按.
        onMain { list.scrollToPosition(ROWS / 2) }
        val columns = pinchAndCheck(target, "anchored pinch", inward = true, vertical = false, holdMs = longPressHold(), anchor = true)

        // At the top a finger moving down starts no pull to refresh, in both directions of the pinch.
        // zh-CN: 列表顶部向下移动的手指不会触发下拉刷新, 捏合与张开都是如此.
        scrollToTop(target)
        pinchAndCheck(target, "pinch at the top", inward = true, vertical = true, sign = 1)
        scrollToTop(target)
        pinchAndCheck(target, "spread at the top", inward = false, vertical = true, sign = 1)
        scrollToTop(target)
        pinchAndCheck(target, "pinch at the top again", inward = true, vertical = true, sign = 1)

        // A long press of one finger starts a selection; a pinch keeps it and the bar keeps above the toolbar.
        // zh-CN: 单指长按进入选择; 缩放保持选择不变, 浮动条位于多选工具栏之上.
        longPressRow(target, "long press")
        await({ "The selection toolbar shows" }) { target.selectionToolbar()?.isShown == true }
        pinchAndCheck(target, "pinch while selecting", inward = false, vertical = false)
        assertBarClear(target, "bar and selection toolbar", main { target.selectionToolbar()!! })
        onMain { target.exitSelection() }
        await({ "The selection ends" }) { !target.selecting() }

        // Nothing happens while the list refreshes (T25). zh-CN: 列表刷新期间缩放不起作用 (T25).
        onMain { target.refreshLayout().isRefreshing = true }
        pinchAndCheck(target, "pinch while refreshing", inward = true, vertical = true, sign = -1, expectBar = false)
        onMain { target.refreshLayout().isRefreshing = false }

        // One finger still pulls to refresh. zh-CN: 单指仍可下拉刷新.
        pullToRefresh(target)
        Log.i(TAG, "center page: anchored pinch to $columns column(s)")
    }

    @Test
    fun theDeferredPluginsPageHasNoPinch() {
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            lateinit var activity: FragmentActivity
            scenario.onActivity { activity = it }
            val fragment = awaitFragment(activity)
            onMain { assertNull("The deferred page has no pinch (T27)", fragment.multiColumnPinchForTest) }
        }
    }

    @Test
    fun onThePluginsTabAPinchTurnsNoPageAndKeepsClearOfTheFloatingButton() = withHome { activity, pager ->
        onMain { pager.setCurrentItem(activity.pluginsIndex, false) }
        val fragment = awaitFragment(activity)
        val target = CenterTarget(activity, fragment, pager)
        onMain { target.start() }
        target.awaitReady()
        awaitWindowFocus(activity)
        val fab = activity.findViewById<View>(R.id.fab)
        await({ "The floating button shows on the tab" }) { fab.isShown }
        target.installCounter()
        try {
            log("plugins tab", target)
            checkHomePage(target, fab)
        } finally {
            target.removeCounter()
        }
    }

    @Test
    fun onTheMainFilePageAPinchTurnsNoPageAndOtherHostsHaveNone() = withFilePage { target ->
        val explorer = target.view
        log("file page", target)
        checkHomePage(target, target.activity.findViewById(R.id.fab))

        // Only the main file page follows the settings and has the pinch (other hosts keep the default).
        // zh-CN: 只有读取设置的主界面文件页才有缩放 (其他宿主保持默认).
        onMain {
            explorer.followsColumnSettings = false
            assertNull("A list that does not follow the settings has no pinch", explorer.multiColumnPinchForTest)
            explorer.followsColumnSettings = true
            assertNotNull("Following the settings again brings the pinch back", explorer.multiColumnPinchForTest)
        }
    }

    @Test
    fun inThePluginCenterTheDirectionSettingAppliesToEveryMode() = withCenterPage { target ->
        target.awaitReady()
        checkDirections(target)
    }

    @Test
    fun onTheMainFilePageTheDirectionSettingAppliesToEveryMode() = withFilePage { target -> checkDirections(target) }

    /**
     * Each mode starts from 1 (one column, one column per pane in one pane, one pane). For each direction, only its setting
     * changes while the page stays as it is: the gesture that should add a step gives 2, the opposite one gives 1 again and
     * takes no step further at that bound. Each step is stored in the number of the mode for the current orientation only,
     * the row under the fingers stays there, and the slider of the bar keeps its direction.
     *
     * zh-CN: 每种模式都从 1 开始 (1 列, 一栏时每栏 1 列, 1 栏). 对每个方向, 页面保持不动, 只改变方向设置: 应当增加的手势变为 2, 相反的
     * 手势回到 1, 到达下限后不再变化. 每一档只写入该模式的数字与当前方向, 两指下的行保持在原处, 浮动条滑块的方向不变.
     */
    private fun checkDirections(target: Target) {
        listOf(MultiColumnMode.TILED, MultiColumnMode.SPLIT_TILED, MultiColumnMode.SPLIT).forEach { mode ->
            val group = mode.scaleGroup
            target.store.setMode(mode)
            listOf(false, true).forEach { landscape ->
                target.store.write(MultiColumnGroup.PANES, landscape, 1)
                target.store.write(group, landscape, 1)
            }
            onMain { target.reload() }
            await({ "$mode: ${target.count(group)} of $group, expected 1" }) { target.count(group) == 1 && target.list().isLaidOut && !target.list().isLayoutRequested }
            val limit = main { target.limit(group) }
            assertTrue("$mode: the page holds two of $group ($limit)", limit >= 2)
            (MultiColumnPinchDirection.entries + MultiColumnPinchDirection.entries.first()).forEach { direction ->
                target.store.setPinchDirection(direction)
                val label = "${target.javaClass.simpleName}, $mode, $direction"
                val adding = direction == MultiColumnPinchDirection.ENLARGE_ITEMS
                onMain {
                    target.pinch()?.hide()
                    target.list().let { it.scrollToPosition(it.adapter!!.itemCount / 2) }
                }
                directionStep(target, "$label, ${if (adding) "pinching" else "spreading"}", group, inward = adding, expected = 2, limit = limit)
                directionStep(target, "$label, ${if (adding) "spreading" else "pinching"}", group, inward = !adding, expected = 1, limit = limit)
                directionStep(target, "$label, ${if (adding) "spreading" else "pinching"} at the bound", group, inward = !adding, expected = 1, limit = limit)
            }
        }
    }

    // One gesture of checkDirections. zh-CN: checkDirections 的一次手势.
    private fun directionStep(target: Target, label: String, group: MultiColumnGroup, inward: Boolean, expected: Int, limit: Int) {
        onMain { target.pinch()?.hide() }
        settle(target)
        val list = main { target.list() }
        val before = main { target.count(group) }
        val landscape = main { target.landscape() }
        val other = target.store.read(group, !landscape)
        val rest = MultiColumnGroup.entries.filter { it != group }.flatMap { g -> listOf(g to false, g to true) }
        val kept = rest.map { (g, l) -> target.store.read(g, l) }
        val rect = main { screenRect(list) }
        // Beside the middle of the list, where two columns meet; a pane of a narrow screen leaves the fingers less room at
        // its sides. zh-CN: 避开列表正中 (两列的分界处); 窄屏的一栏两侧留给手指的余量小一些.
        val shift = if (group == MultiColumnGroup.PANES) 0 else (12 * density).roundToInt()
        val sideDp = if (group == MultiColumnGroup.PANES && rect.width() < 240 * density) 12f else 40f
        val fingers = fingers(Rect(rect).apply { offset(shift, 0) }, vertical = true, inward = inward, sign = 1, sideDp = sideDp)
        val focusY = ((fingers.a0.y + fingers.b0.y) / 2f - rect.top)
        var position = RecyclerView.NO_POSITION
        var top = 0
        onMain {
            list.findChildViewUnder((fingers.a0.x + fingers.b0.x) / 2f - rect.left, focusY)?.let { child ->
                position = list.getChildAdapterPosition(child)
                top = list.layoutManager!!.getDecoratedTop(child)
            }
        }
        assertNotEquals("$label: a row under the fingers", RecyclerView.NO_POSITION, position)
        pinch(fingers, 0L)
        await({ "$label: ${target.count(group)} of $group, expected $expected (from $before, limit $limit)" }) {
            target.count(group) == expected && !list.isLayoutRequested
        }
        SystemClock.sleep(SETTLE_MS)
        onMain {
            assertEquals("$label: shown", expected, target.count(group))
            assertEquals("$label: stored", expected, target.store.read(group, landscape))
            assertEquals("$label: the other orientation is kept", other, target.store.read(group, !landscape))
            assertEquals("$label: the other groups are kept", kept, rest.map { (g, l) -> target.store.read(g, l) })
            val bar = target.pinch()!!.bar
            assertTrue("$label: the bar shows", bar.isShown)
            val slider = bar.view.findViewById<SeekBar>(R.id.multi_column_bar_slider)
            // The slider counts up from the left ("Auto" first where the group has it) in both directions.
            // zh-CN: 两个方向下滑块都从左到右递增 (有 "自动" 的组以 "自动" 开头).
            assertEquals("$label: the slider", if (group.allowsAuto) expected else expected - 1, slider.progress)
            if (expected == before) return@onMain
            val holder = list.findViewHolderForAdapterPosition(position)
            assertNotNull("$label: the anchor row $position is laid out", holder)
            val now = list.layoutManager!!.getDecoratedTop(holder!!.itemView)
            val bottom = list.layoutManager!!.getDecoratedBottom(holder.itemView)
            Log.i(TAG, "$label: $before -> $expected, anchor row $position from $top to $now - $bottom, focus ${focusY.roundToInt()}")
            assertTrue("$label: the anchor row $position moved from $top to $now", abs(now - top) <= 2)
        }
    }

    // The checks shared by the two pages of the home pager. zh-CN: 主页两个页面共用的检查.
    private fun checkHomePage(target: Target, fab: View) {
        val pager = target.pager!!
        val list = main { target.list() }
        val neighbour = main { if (pager.currentItem + 1 < pager.adapter!!.count) 1 else -1 }

        // Fingers moving towards either side turn no page; the bar keeps clear of the floating button, which stays.
        // zh-CN: 朝任一侧移动的手指都不会翻页; 浮动条避开悬浮按钮, 悬浮按钮保持显示.
        onMain { list.scrollToPosition(list.adapter!!.itemCount / 2) }
        pinchAndCheck(target, "pinch, first finger towards the previous page", inward = true, vertical = false, sign = 1, anchor = true)
        assertBarClear(target, "bar and floating button", fab)
        pinchAndCheck(target, "spread, first finger towards the previous page", inward = false, vertical = false, sign = 1)
        pinchAndCheck(target, "pinch, first finger towards the next page", inward = true, vertical = false, sign = -1)
        assertBarClear(target, "bar and floating button again", fab)
        pinchAndCheck(target, "spread, first finger towards the next page", inward = false, vertical = false, sign = -1)

        // At the top a finger moving down starts no pull to refresh. zh-CN: 列表顶部向下移动的手指不会触发下拉刷新.
        scrollToTop(target)
        pinchAndCheck(target, "pinch at the top", inward = true, vertical = true, sign = 1)
        scrollToTop(target)
        pinchAndCheck(target, "spread at the top", inward = false, vertical = true, sign = 1)

        // A long press of one finger starts a selection and hides the floating button; a pinch keeps the selection and the
        // bar keeps above the toolbar. zh-CN: 单指长按进入选择并隐藏悬浮按钮; 缩放保持选择, 浮动条位于多选工具栏之上.
        longPressRow(target, "long press")
        await({ "The selection toolbar shows" }) { target.selecting() && target.selectionToolbar()?.isShown == true }
        await({ "The floating button hides while selecting" }) { !fab.isShown || fab.scaleX == 0f || fab.alpha == 0f }
        pinchAndCheck(target, "pinch while selecting", inward = true, vertical = false, sign = neighbour)
        assertBarClear(target, "bar and selection toolbar", main { target.selectionToolbar()!! })
        onMain { target.exitSelection() }
        await({ "The selection ends" }) { !target.selecting() }

        // One finger still swipes to the neighbour page. zh-CN: 单指仍可滑动到相邻页.
        onMain { target.pinch()?.hide() }
        settle(target)
        val page = main { pager.currentItem }
        val rect = main { screenRect(list) }
        // Across 0.8 of the width: a slow emulator may deliver the lifting late enough for the velocity to count as zero,
        // and without a fling ViewPager turns the page only past 0.6 of the width.
        // zh-CN: 横跨 0.8 个宽度: 较慢的模拟器可能很晚才送达抬起事件, 使速度按零计算, 而没有甩动时 ViewPager 要拖过 0.6 个宽度才翻页.
        val from = PointF(rect.exactCenterX() + neighbour * rect.width() * 0.4f, rect.exactCenterY())
        val to = PointF(rect.exactCenterX() - neighbour * rect.width() * 0.4f, rect.exactCenterY())
        val scrollers = main { horizontalScrollersAt(pager, from, neighbour) }
        drag(from, to, moves = 8, stepMs = 10L)
        await({ "A swipe of one finger turns the page: ${pager.currentItem}, horizontal scrollers under the finger $scrollers" }) { pager.currentItem == page + neighbour }
        onMain { pager.setCurrentItem(page, false) }
    }

    // The fixture. zh-CN: 测试夹具.

    /**
     * A list that has the pinch, read and driven on the main thread.
     *
     * zh-CN: 带有缩放手势的列表, 在主线程读取与操作.
     */
    private abstract inner class Target(val activity: FragmentActivity, val pager: ViewPager?) {
        abstract val store: MultiColumnStore
        abstract fun list(): RecyclerView
        abstract fun refreshLayout(): SwipeRefreshLayout
        abstract fun pinch(): MultiColumnPinch?
        abstract fun columns(): Int
        abstract fun limit(): Int
        abstract fun landscape(): Boolean
        abstract fun selecting(): Boolean
        abstract fun selection(): Any
        abstract fun selectionToolbar(): View?
        abstract fun exitSelection()
        abstract fun pressTarget(holder: RecyclerView.ViewHolder): View?
        abstract fun ready(): Boolean

        /** The number of [group] laid out now. zh-CN: 当前排列的 [group] 的数字. */
        abstract fun count(group: MultiColumnGroup): Int

        /** The most [group] allows at the current width. zh-CN: 当前宽度下 [group] 的上限. */
        abstract fun limit(group: MultiColumnGroup): Int

        /** Reads the stored settings into the page. zh-CN: 让页面读取存储的设置. */
        abstract fun reload()

        private var counter: RefreshCounter? = null
        val refreshes: Int get() = counter?.count ?: 0

        fun awaitReady() = await({ "The list is not ready: ${list().adapter?.itemCount} item(s), ${list().childCount} child(ren)" }, 20_000L) {
            ready() && !refreshLayout().isRefreshing && list().childCount > 0 && list().isLaidOut
        }

        /** Counts the refreshes the layout starts, without running them. zh-CN: 统计刷新布局发起的刷新, 但不执行. */
        fun installCounter() = onMain { counter = RefreshCounter(refreshLayout()) }

        fun removeCounter() = onMain {
            counter?.close()
            counter = null
            refreshLayout().isRefreshing = false
        }
    }

    private inner class CenterTarget(activity: FragmentActivity, val fragment: PluginCenterFragment, pager: ViewPager? = null) : Target(activity, pager) {
        override val store: MultiColumnStore = PluginCenterKeys.MULTI_COLUMN
        override fun list(): RecyclerView = fragment.requireView().findViewById(R.id.plugin_center_recycler_view)
        override fun refreshLayout(): SwipeRefreshLayout = fragment.requireView().findViewById(R.id.plugin_center_swipe_refresh)
        override fun pinch() = fragment.multiColumnPinchForTest
        private fun grid() = list().layoutManager as ColumnGridLayoutManager
        override fun columns() = grid().columns
        override fun limit() = grid().maxColumns()

        // The page decides the orientation for all its grids from the whole list area (docs/multi-column/ROADMAP.md T42):
        // the grid's own guess counts the bottom padding of the selection toolbar, which on a 360 x 640dp display makes
        // the list look landscape while selecting.
        // zh-CN: 页面按整个列表区域为所有网格判定横竖 (docs/multi-column/ROADMAP.md T42): 网格自己的判断会算上多选工具栏的底部内边距,
        // 在 360 x 640dp 的显示屏上选择期间会把列表判成横屏.
        override fun landscape() = fragment.requireView().findViewById<MultiColumnPanes>(R.id.plugin_center_panes).landscape()
        override fun selecting() = fragment.isSelecting
        override fun selection(): Any = fragment.selectedPackageNamesForTest.toList()
        override fun selectionToolbar(): View? = fragment.view?.findViewById(R.id.plugin_center_selection)
        override fun exitSelection() {
            fragment.exitSelection()
        }

        override fun pressTarget(holder: RecyclerView.ViewHolder): View? = holder.itemView.findViewById(R.id.title)
        override fun ready() = (list().adapter as? PluginCenterItemAdapter)?.items()?.size == ROWS
        private fun panes() = fragment.requireView().findViewById<MultiColumnPanes>(R.id.plugin_center_panes)
        override fun count(group: MultiColumnGroup) = if (group == MultiColumnGroup.PANES) panes().panes.size else columns()
        override fun limit(group: MultiColumnGroup) = if (group == MultiColumnGroup.PANES) panes().maxPanes() else limit()
        override fun reload() = fragment.reloadColumnSettings()

        /** Stops the discovery and lists the rows of the fixture (main thread). zh-CN: 停止发现并列出夹具的行 (主线程). */
        @Suppress("UNCHECKED_CAST")
        fun start() {
            val model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
            (field(model, "loadJob") as? Job)?.cancel()
            fragment.setFilterState(PluginFilterStore.defaultFilterState())
            (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = rows()
        }
    }

    private inner class ExplorerTarget(activity: FragmentActivity, val view: ExplorerView, pager: ViewPager?) : Target(activity, pager) {
        override val store: MultiColumnStore = ExplorerKeys.MULTI_COLUMN
        override fun list(): RecyclerView = view.explorerItemListView!!
        override fun refreshLayout(): SwipeRefreshLayout = view
        override fun pinch() = view.multiColumnPinchForTest
        override fun columns() = field(view, "mColumns") as Int
        override fun limit() = ExplorerColumnPolicy.columns(
            widthPx = view.width - view.paddingLeft - view.paddingRight,
            paddingLeftPx = list().paddingLeft,
            paddingRightPx = list().paddingRight,
            density = view.resources.displayMetrics.density,
            setting = ExplorerColumnPolicy.STORED_MAX,
        )

        override fun landscape() = call(view, "isLandscapeArea", view.width, view.height) as Boolean
        override fun selecting() = field(view, "mSelectionToolbarShown") as Boolean
        override fun selection(): Any = selecting()
        override fun selectionToolbar(): View? = view.findViewById(R.id.selection_toolbar)
        override fun exitSelection() {
            call(view, "clearSelection", true)
        }

        override fun pressTarget(holder: RecyclerView.ViewHolder): View? = holder.itemView.findViewById(R.id.name)
        override fun ready() = (list().adapter?.itemCount ?: 0) >= FILES
        private fun panes() = activity.findViewById<MultiColumnPanes>(R.id.explorer_panes)
        override fun count(group: MultiColumnGroup) = if (group == MultiColumnGroup.PANES) panes().panes.size else columns()
        override fun limit(group: MultiColumnGroup) = if (group == MultiColumnGroup.PANES) panes().maxPanes() else limit()
        override fun reload() = view.reloadColumnSettings()
    }

    /** The state a pinch is checked against. zh-CN: 缩放前后对照的状态. */
    private class State(
        val columns: Int, val limit: Int, val landscape: Boolean, val portrait: Int, val landscapeValue: Int,
        val selecting: Boolean, val selection: Any, val refreshEnabled: Boolean, val refreshing: Boolean, val refreshes: Int,
        val page: Int?, val fabTranslation: Float?,
    ) {
        fun stored(landscape: Boolean) = if (landscape) landscapeValue else portrait
    }

    private fun stateOf(target: Target, fab: View?) = State(
        columns = target.columns(), limit = target.limit(), landscape = target.landscape(),
        portrait = target.store.read(MultiColumnGroup.COLUMNS, false), landscapeValue = target.store.read(MultiColumnGroup.COLUMNS, true),
        selecting = target.selecting(), selection = target.selection(),
        refreshEnabled = target.refreshLayout().isEnabled, refreshing = target.refreshLayout().isRefreshing, refreshes = target.refreshes,
        page = target.pager?.currentItem, fabTranslation = fab?.takeIf { it.isShown }?.translationY,
    )

    /**
     * Pinches the list of [target] with two fingers (closer together when [inward], along the height when [vertical]),
     * the first finger moving towards the bottom or the right when [sign] is 1, towards the top or the left when -1, and
     * checks one step (none at a bound or when [expectBar] is false), the stored settings, the bar, the selection, the
     * refresh layout and the page; with [anchor], also that the row under the fingers stays where it was.
     * Returns the column count after the pinch.
     *
     * zh-CN: 用两指缩放 [target] 的列表 ([inward] 时捏合, [vertical] 时沿高度方向), [sign] 为 1 时第一根手指朝下方或右侧移动,
     * 为 -1 时朝上方或左侧移动; 核对变化一档 (到达上下限或 [expectBar] 为 false 时不变), 已存储的设置, 浮动条, 选择, 刷新布局与页面;
     * 给出 [anchor] 时还核对两指下的行保持原位. 返回缩放后的列数.
     */
    private fun pinchAndCheck(
        target: Target, label: String, inward: Boolean, vertical: Boolean, sign: Int = 1,
        holdMs: Long = 0L, anchor: Boolean = false, expectBar: Boolean = true,
    ): Int {
        onMain { target.pinch()?.hide() }
        settle(target)
        val fab = main { target.activity.findViewById<View?>(R.id.fab)?.takeIf { target.pager != null } }
        val before = main { stateOf(target, fab) }
        val rect = main { screenRect(target.list()) }
        val fingers = fingers(rect, vertical, inward, sign)
        var anchorPosition = RecyclerView.NO_POSITION
        var anchorTop = 0
        if (anchor) onMain {
            val list = target.list()
            val focusX = (fingers.a0.x + fingers.b0.x) / 2f - rect.left
            val focusY = (fingers.a0.y + fingers.b0.y) / 2f - rect.top
            list.findChildViewUnder(focusX, focusY)?.let { child ->
                anchorPosition = list.getChildAdapterPosition(child)
                anchorTop = list.layoutManager!!.getDecoratedTop(child)
            }
        }
        if (anchor) assertNotEquals("$label: a row under the fingers", RecyclerView.NO_POSITION, anchorPosition)

        pinch(fingers, holdMs)

        val limit = max(1, before.limit)
        val start = before.columns.coerceIn(1, limit)
        val expected = if (expectBar) (start + if (inward) 1 else -1).coerceIn(1, limit) else before.columns
        val changed = expectBar && expected != start
        await({ "$label: ${target.columns()} column(s), expected $expected (from ${before.columns}, limit $limit)" }) {
            target.columns() == expected && !target.list().isLayoutRequested
        }
        SystemClock.sleep(SETTLE_MS)
        onMain {
            val landscape = target.landscape()
            assertEquals("$label: orientation", before.landscape, landscape)
            assertEquals("$label: ${target.columns()} column(s)", expected, target.columns())
            assertEquals("$label: stored for this orientation", if (changed) expected else before.stored(landscape), target.store.read(MultiColumnGroup.COLUMNS, landscape))
            assertEquals("$label: the other orientation is kept", before.stored(!landscape), target.store.read(MultiColumnGroup.COLUMNS, !landscape))
            assertEquals("$label: the bar shows", expectBar, target.pinch()?.bar?.isShown == true)
            assertEquals("$label: no long press or selection change", before.selecting, target.selecting())
            assertEquals("$label: the selection is kept", before.selection, target.selection())
            assertEquals("$label: the refresh layout is enabled as before", before.refreshEnabled, target.refreshLayout().isEnabled)
            assertEquals("$label: refreshing as before", before.refreshing, target.refreshLayout().isRefreshing)
            assertEquals("$label: no refresh started", before.refreshes, target.refreshes)
            target.pager?.let { pager ->
                assertEquals("$label: the page stays", before.page, pager.currentItem)
                assertEquals("$label: the pager rests on its page", pager.currentItem * (pager.width + pager.pageMargin), pager.scrollX)
            }
            if (before.fabTranslation != null && !before.selecting) {
                assertTrue("$label: the floating button stays", fab!!.isShown)
                assertEquals("$label: the floating button stays in place", before.fabTranslation, fab.translationY, 1f)
            }
            if (anchor && changed) {
                val list = target.list()
                val holder = list.findViewHolderForAdapterPosition(anchorPosition)
                assertNotNull("$label: the anchor row $anchorPosition is laid out", holder)
                val top = list.layoutManager!!.getDecoratedTop(holder!!.itemView)
                assertTrue("$label: the anchor row $anchorPosition moved from $anchorTop to $top", abs(top - anchorTop) <= 2)
            }
        }
        Log.i(TAG, "$label: ${before.columns} -> $expected (limit $limit, ${if (vertical) "vertical" else "horizontal"}, sign $sign)")
        return expected
    }

    private fun assertBarClear(target: Target, label: String, obstacle: View) = onMain {
        val bar = target.pinch()!!.bar.view
        assertTrue("$label: the bar shows", bar.isShown)
        val barRect = restRect(bar)
        val obstacleRect = restRect(obstacle)
        assertFalse("$label: the bar $barRect overlaps $obstacleRect", Rect.intersects(barRect, obstacleRect))
        Log.i(TAG, "$label: bar $barRect, obstacle $obstacleRect")
    }

    private fun longPressRow(target: Target, label: String) {
        onMain { target.pinch()?.hide() }
        settle(target)
        var point: PointF? = null
        onMain {
            val list = target.list()
            val rect = screenRect(list)
            (0 until list.childCount).map { list.getChildViewHolder(list.getChildAt(it)) }.forEach { holder ->
                if (point != null) return@forEach
                val view = target.pressTarget(holder)?.takeIf { it.isShown && it.width > 0 } ?: return@forEach
                val r = screenRect(view)
                if (r.top >= rect.top + 16 * density && r.bottom <= rect.bottom - 160 * density) point = PointF(r.exactCenterX(), r.exactCenterY())
            }
        }
        assertNotNull("$label: a row to press", point)
        drag(point!!, point!!, moves = 0, stepMs = 0L, holdMs = longPressHold())
        await({ "$label: the selection starts" }) { target.selecting() }
    }

    // Counted by the counter the test installed. zh-CN: 由用例安装的计数器统计.
    private fun pullToRefresh(target: Target) {
        scrollToTop(target)
        settle(target)
        val before = main { target.refreshes }
        val rect = main { screenRect(target.list()) }
        val from = PointF(rect.exactCenterX(), rect.top + 40 * density)
        val to = PointF(from.x, minOf(rect.bottom - 40 * density, from.y + 320 * density))
        drag(from, to, moves = 20, stepMs = 16L)
        await({ "A pull of one finger starts a refresh: ${target.refreshes} refresh(es), ${before} before" }) { target.refreshes == before + 1 }
        onMain { target.refreshLayout().isRefreshing = false }
    }

    private fun scrollToTop(target: Target) {
        onMain {
            target.pinch()?.hide()
            target.list().scrollToPosition(0)
        }
        await({ "The list is at the top" }) { !target.list().canScrollVertically(-1) }
    }

    // A bar that fades out still takes the touches that land on it. zh-CN: 正在淡出的浮动条仍会接收落在其上的触摸.
    private fun settle(target: Target) = await({ "The list settles" }) {
        val list = target.list()
        list.scrollState == RecyclerView.SCROLL_STATE_IDLE && !list.isLayoutRequested && list.itemAnimator?.isRunning != true &&
                target.pinch()?.bar?.let { it.isShown || it.view.isVisible } != true && (target.pager?.let { it.scrollX == it.currentItem * (it.width + it.pageMargin) } ?: true)
    }

    private fun log(label: String, target: Target) = onMain {
        Log.i(TAG, "$label: ${target.columns()} column(s), limit ${target.limit()}, landscape ${target.landscape()}, list ${screenRect(target.list())}")
    }

    /** Holds a finger twice the long press timeout. zh-CN: 按住两倍长按时长. */
    private fun longPressHold() = ViewConfiguration.getLongPressTimeout() * 2L

    private class Fingers(val a0: PointF, val b0: PointF, val a1: PointF, val b1: PointF)

    /**
     * Two fingers along the width or the height of [rect], [sideDp] from the sides or 24dp from the top and 120dp from the
     * bottom, in the middle of the same margins the other way, 0.7 of that length apart at one end of the gesture and
     * all of it at the other: one step of 1.25 and not two, whatever the slop eats from the start. The first finger (a)
     * moves the way of [sign]. When that length keeps the fingers closer than the detector's minimum span, they are
     * tilted the other way (within the same margins, around the same middle) just enough: the minimum span is 27mm at
     * the physical density of the display, which `wm size` / `wm density` do not change, so the narrow size on an
     * emulator with a dense display needs it.
     *
     * zh-CN: 沿 [rect] 宽度或高度放置的两指, 距两侧 [sideDp], 或距顶部 24dp, 底部 120dp, 另一个方向上位于同样边距之间的中点;
     * 手势一端两指间距为该长度的 0.7, 另一端为全长: 无论起始阶段被 slop 吃掉多少, 都恰好跨过一档 1.25 而不到两档.
     * 第一根手指 (a) 朝 [sign] 的方向移动. 该长度使两指间距小于检测器的最小跨度时, 两指沿另一个方向 (同样的边距之内, 中点不变)
     * 斜过去刚好足够的距离: 最小跨度是按屏幕物理密度计算的 27mm, `wm size` / `wm density` 不改变它,
     * 所以在屏幕密度较高的模拟器上模拟窄屏时需要这样做.
     */
    private fun fingers(rect: Rect, vertical: Boolean, inward: Boolean, sign: Int, sideDp: Float = 40f): Fingers {
        val low = if (vertical) rect.top + 24 * density else rect.left + sideDp * density
        val high = if (vertical) rect.bottom - 120 * density else rect.right - sideDp * density
        val middle = (low + high) / 2f
        val along = high - low
        val crossLow = if (vertical) rect.left + sideDp * density else rect.top + 24 * density
        val crossHigh = if (vertical) rect.right - sideDp * density else rect.bottom - 120 * density
        val cross = (crossLow + crossHigh) / 2f
        val minSpan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ViewConfiguration.get(context).scaledMinimumScalingSpan.toFloat()
        } else {
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_MM, 27f, context.resources.displayMetrics)
        }
        val needed = minSpan * 1.08f / INNER
        val across = if (along >= needed) 0f else minOf(sqrt(needed * needed - along * along), crossHigh - crossLow)
        val inner = hypot(along, across) * INNER
        assertTrue("The fingers come $inner px close, the detector needs $minSpan px", inner >= minSpan * 1.08f)
        val (startFraction, endFraction) = if (inward) 1f to INNER else INNER to 1f
        fun at(fraction: Float, side: Int): PointF {
            val position = middle + side * fraction * along / 2f
            val offset = cross + side * fraction * across / 2f
            return if (vertical) PointF(offset, position) else PointF(position, offset)
        }
        val lowStart = at(startFraction, -1)
        val highStart = at(startFraction, 1)
        val lowEnd = at(endFraction, -1)
        val highEnd = at(endFraction, 1)
        val firstIsLow = (inward && sign > 0) || (!inward && sign < 0)
        return if (firstIsLow) Fingers(lowStart, highStart, lowEnd, highEnd) else Fingers(highStart, lowStart, highEnd, lowEnd)
    }

    private fun pinch(fingers: Fingers, holdMs: Long) {
        val down = SystemClock.uptimeMillis()
        inject(event(down, down, MotionEvent.ACTION_DOWN, fingers.a0))
        SystemClock.sleep(30L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), fingers.a0, fingers.b0))
        if (holdMs > 0L) SystemClock.sleep(holdMs)
        for (i in 1..MOVES) {
            SystemClock.sleep(16L)
            val t = i.toFloat() / MOVES
            inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, lerp(fingers.a0, fingers.a1, t), lerp(fingers.b0, fingers.b1, t)))
        }
        SystemClock.sleep(16L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), fingers.a1, fingers.b1))
        SystemClock.sleep(16L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, fingers.a1))
    }

    /** One finger from [from] to [to] in [moves] moves, held [holdMs] first. zh-CN: 单指从 [from] 经 [moves] 次移动到 [to], 先按住 [holdMs]. */
    private fun drag(from: PointF, to: PointF, moves: Int, stepMs: Long, holdMs: Long = 0L) {
        val down = SystemClock.uptimeMillis()
        inject(event(down, down, MotionEvent.ACTION_DOWN, from))
        if (holdMs > 0L) SystemClock.sleep(holdMs)
        for (i in 1..moves) {
            SystemClock.sleep(stepMs)
            inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, lerp(from, to, i.toFloat() / moves)))
        }
        SystemClock.sleep(16L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, to))
    }

    private fun lerp(from: PointF, to: PointF, t: Float) = PointF(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)

    private fun event(down: Long, time: Long, action: Int, vararg points: PointF): MotionEvent {
        val properties = Array(points.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(points.size) { i -> MotionEvent.PointerCoords().apply { x = points[i].x; y = points[i].y; pressure = 1f; size = 1f } }
        return MotionEvent.obtain(down, time, action, points.size, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
    }

    private fun inject(event: MotionEvent) {
        try {
            assertTrue("Touch injection failed: $event", instrumentation.uiAutomation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
    }

    /**
     * The views under [point] (screen coordinates) that ViewPager.canScroll would find able to scroll the way a finger
     * moving towards [neighbour] scrolls them; any of them keeps the pager from taking the swipe.
     *
     * zh-CN: [point] (屏幕坐标) 下 ViewPager.canScroll 会认为能随朝 [neighbour] 移动的手指横向滚动的视图; 只要有一个, 分页就不接手这次滑动.
     */
    private fun horizontalScrollersAt(pager: ViewPager, point: PointF, neighbour: Int): List<String> {
        val found = mutableListOf<String>()
        fun walk(view: View, x: Int, y: Int, check: Boolean) {
            if (view is android.view.ViewGroup) {
                for (i in view.childCount - 1 downTo 0) {
                    val child = view.getChildAt(i)
                    val cx = x + view.scrollX
                    val cy = y + view.scrollY
                    if (cx >= child.left && cx < child.right && cy >= child.top && cy < child.bottom) {
                        walk(child, cx - child.left, cy - child.top, true)
                    }
                }
            }
            if (check && view.canScrollHorizontally(neighbour)) {
                val id = runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault("no-id")
                found += "${view.javaClass.simpleName}($id, shown ${view.isShown})"
            }
        }
        val origin = screenRect(pager)
        walk(pager, (point.x - origin.left).roundToInt(), (point.y - origin.top).roundToInt(), false)
        return found
    }

    private fun screenRect(view: View): Rect {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    // Where a view rests, without the translation of an animation or of a scroll behaviour. zh-CN: 视图的静止位置, 不计动画或滚动行为的平移.
    private fun restRect(view: View): Rect {
        val rect = screenRect(view)
        rect.offset(-view.translationX.roundToInt(), -view.translationY.roundToInt())
        return rect
    }

    private fun withCenterPage(block: (CenterTarget) -> Unit) {
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            lateinit var activity: FragmentActivity
            scenario.onActivity { activity = it }
            val target = CenterTarget(activity, awaitFragment(activity))
            onMain { target.start() }
            awaitWindowFocus(activity)
            target.installCounter()
            try {
                block(target)
            } finally {
                target.removeCounter()
            }
        }
    }

    /** The main file page with the files of the fixture in front. zh-CN: 前台的主界面文件页, 列出夹具的文件. */
    private fun withFilePage(block: (ExplorerTarget) -> Unit) {
        val directory = File(context.filesDir, "mc-pinch").apply {
            deleteRecursively()
            mkdirs()
            repeat(FILES) { File(this, "file-%02d.js".format(it)).writeText("// $it") }
        }
        try {
            withHome { activity, pager ->
                onMain { pager.setCurrentItem(activity.filesItemIndex, false) }
                var view: ExplorerView? = null
                await({ "The main file page shows its list" }, 20_000L) {
                    view = activity.findViewById<ExplorerView>(R.id.item_list)?.takeIf { it.isShown }
                    view != null
                }
                val explorer = view!!
                onMain { explorer.setExplorer(directory.absolutePath, directory.absolutePath) }
                val target = ExplorerTarget(activity, explorer, pager)
                target.awaitReady()
                awaitWindowFocus(activity)
                await({ "The floating button shows on the page" }) { activity.findViewById<View>(R.id.fab).isShown }
                target.installCounter()
                try {
                    block(target)
                } finally {
                    target.removeCounter()
                }
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun withHome(block: (MainActivity, ViewPager) -> Unit) {
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        // The home page asks for the notification permission at launch, and the system dialog takes the window focus.
        // zh-CN: 主页启动时申请通知权限, 系统对话框会夺走窗口焦点.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            block(activity, activity.findViewById(R.id.viewpager))
        }
    }

    private fun awaitFragment(activity: FragmentActivity): PluginCenterFragment {
        var found: PluginCenterFragment? = null
        await({ "No plugin list" }, 20_000L) {
            activity.supportFragmentManager.executePendingTransactions()
            found = findFragment(activity.supportFragmentManager.fragments)
            found != null
        }
        return found!!
    }

    private fun findFragment(fragments: List<Fragment>): PluginCenterFragment? {
        fragments.forEach { fragment ->
            if (fragment is PluginCenterFragment && fragment.view != null) return fragment
            if (fragment.isAdded) findFragment(fragment.childFragmentManager.fragments)?.let { return it }
        }
        return null
    }

    private fun awaitWindowFocus(activity: FragmentActivity) = await({ "The page has no window focus (a dialog over it?)" }, 15_000L) {
        activity.window.decorView.hasWindowFocus()
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun <T> main(block: () -> T): T {
        var result: Any? = null
        instrumentation.runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
    private fun await(message: () -> String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        do {
            if (main(condition)) return
            SystemClock.sleep(50L)
        } while (SystemClock.uptimeMillis() < deadline)
        var met = false
        var text = ""
        onMain {
            met = condition()
            text = message()
        }
        assertTrue(text, met)
    }

    /**
     * Replaces the refresh listener of a layout with one that only counts (the page would reload its list), until
     * [close] puts it back.
     *
     * zh-CN: 把刷新布局的刷新监听器换成只计数的监听器 (否则页面会重新加载列表), [close] 时换回.
     */
    private class RefreshCounter(private val layout: SwipeRefreshLayout) : AutoCloseable {
        private val listenerField = generateSequence<Class<*>>(SwipeRefreshLayout::class.java) { it.superclass }
            .flatMap { it.declaredFields.asSequence() }
            .first { it.type == SwipeRefreshLayout.OnRefreshListener::class.java }
            .apply { isAccessible = true }
        private val original = listenerField.get(layout)
        var count = 0
            private set

        init {
            listenerField.set(layout, SwipeRefreshLayout.OnRefreshListener { count += 1 })
        }

        override fun close() = listenerField.set(layout, original)
    }

    private fun field(owner: Any, name: String): Any? {
        var type: Class<*>? = owner.javaClass
        while (type != null) {
            type.declaredFields.firstOrNull { it.name == name }?.let { return it.apply { isAccessible = true }.get(owner) }
            type = type.superclass
        }
        error("No field $name in ${owner.javaClass}")
    }

    private fun call(owner: Any, name: String, vararg args: Any): Any? {
        var type: Class<*>? = owner.javaClass
        while (type != null) {
            type.declaredMethods.firstOrNull { it.name == name && it.parameterTypes.size == args.size }?.let {
                return it.apply { isAccessible = true }.invoke(owner, *args)
            }
            type = type.superclass
        }
        error("No method $name in ${owner.javaClass}")
    }

    private fun rows(): List<PluginCenterItem> = List(ROWS) { i ->
        when (i % 3) {
            0 -> PluginCenterRowSheets.notInstalled("grid$i", 'a' + i % 20)
            1 -> PluginCenterRowSheets.installedPlain("grid$i")
            else -> PluginCenterRowSheets.installedFull("grid$i")
        }
    }

    private companion object {
        const val TAG = "MultiColumnPinchTest"
        const val ROWS = 60
        const val FILES = 80
        const val MOVES = 12
        const val INNER = 0.7f
        const val SETTLE_MS = 400L
    }
}
