package org.autojs.autojs.core.plugin.center

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.core.plugin.center.PluginFilterStore.FilterState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.SourceState
import org.autojs.autojs.core.plugin.center.category.PluginCenterCategoryChip
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.IMAGE
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.RUNTIME
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.TOOLS
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.pager.ScrollControllableViewPager
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.autojs.autojs.ui.widget.DeviceTestDisplaySize
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The panes of Plugin Center in the "Split" mode (docs/multi-column/ROADMAP.md P4.2, D3) on the real Activity, Fragment
 * and adapters, with list snapshots published directly to the list model: each pane keeps its own category, filter,
 * sort, search and scroll; the toolbar acts on the pane touched last, whose query the search box shows (T45); the panes
 * keep all that through a recreated page and a rotation; the selection is one for all panes; the "Plugins" tab of the
 * home page splits as the page does; the panes mirror in a right-to-left layout; the number of panes tightens to what
 * keeps each one 180dp wide (T5, the divider taking no width, T33); a pane a narrower page drops comes back as it was
 * (T43); and a pinch in the "Split" mode changes the number of panes, a pane coming back starting without a query (T43,
 * T44).
 *
 * zh-CN: 插件中心 "分栏" 模式下的各栏 (docs/multi-column/ROADMAP.md P4.2, D3) 在真实 Activity, Fragment 与 adapter 上的测试,
 * 列表快照直接发布到列表模型: 每栏各有分类, 筛选, 排序, 搜索与滚动位置; 工具栏作用于最近触碰的栏, 搜索框显示其搜索词 (T45);
 * 页面重建与旋转后各栏保留这些内容; 选择为所有栏共用; 主页 "插件" 标签与独立页同样分栏; 从右到左的布局中各栏镜像排列;
 * 栏数收紧到每栏不窄于 180dp (T5, 分隔线不占宽度, T33); 页面变窄时离开的栏在变宽后原样回来 (T43); "分栏" 模式下双指缩放改变栏数,
 * 重新出现的栏不带搜索词 (T43, T44).
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterPanesDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val density: Float get() = context.resources.displayMetrics.density
    private val store = PluginCenterKeys.MULTI_COLUMN

    private val restores = ArrayList<() -> Unit>()

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    /** Keeps the whole store [name] and empties it. zh-CN: 保存整个存储 [name] 并清空它. */
    private fun keepAndClear(name: String) {
        val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val saved = HashMap(preferences.all)
        preferences.edit().clear().commit()
        restores += {
            preferences.edit().clear().apply { saved.forEach { (key, value) -> putAny(key, value) } }.commit()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun SharedPreferences.Editor.putAny(key: String, value: Any?) {
        when (value) {
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Set<*> -> putStringSet(key, value as Set<String>)
            else -> remove(key)
        }
    }

    // Every test starts split into two panes in both orientations, each pane sorted by title with no filter; the stored
    // state is put back after it, written at once.
    // zh-CN: 每个用例都从两个方向各分两栏开始, 每栏按标题排序且没有筛选; 已保存的状态在用例后同步还原.
    @Before
    fun startFromTwoPanes() {
        keep(PluginCenterKeys.PLUGIN_CENTER_DISPLAY_MODE)
        keep(PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT)
        keep(PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANES_PORTRAIT)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANES_LANDSCAPE)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT)
        keep(PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE)
        keep(ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION)
        ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION.remove()
        keep(MiscStateKeys.SETUP_WIZARD_WELCOME_DONE)
        keepAndClear(SORT_STORE)
        keepAndClear(FILTER_STORE)
        store.setMode(MultiColumnMode.SPLIT)
        store.write(MultiColumnGroup.PANES, false, 2)
        store.write(MultiColumnGroup.PANES, true, 2)
        (0 until 4).forEach { pane ->
            val memory = PluginCenterPaneMemory.of(context, pane, null)
            memory.setSort(Sort.TITLE_ASC)
            memory.setAscending(Sort.TITLE_ASC, true)
        }
    }

    @After
    fun restoreTheStoredState() {
        restores.asReversed().forEach { it() }
        restores.clear()
    }

    @Test
    fun twoPanesKeepTheirOwnCategoryFilterSortAndSearch() = withCenter { page ->
        page.assumeTwoPanes()
        page.awaitTitles(1, *ALL_TITLES)
        page.awaitMarks(0)

        // The category of pane 0. zh-CN: 第 0 栏的分类.
        page.click(0, IMAGE)
        page.awaitTitles(0, "mlkitocr", "opencv", "paddleocr")
        page.awaitTitles(1, *ALL_TITLES)
        page.awaitSelected(1, null)

        // The filter of pane 1, set as the filter of the toolbar sets it: on the pane touched last.
        // zh-CN: 第 1 栏的筛选, 与工具栏的筛选相同: 作用于最近触碰的栏.
        page.activate(1)
        page.awaitMarks(1)
        page.onMain { page.fragment.setFilterState(FilterState(sourceState = SourceState.THIRD_PARTY)) }
        page.awaitTitles(1, "thirdparty")
        page.awaitTitles(0, "mlkitocr", "opencv", "paddleocr")
        page.onMain { page.fragment.setFilterState(PluginFilterStore.defaultFilterState()) }
        page.awaitTitles(1, *ALL_TITLES)

        // The sort of pane 1. zh-CN: 第 1 栏的排序.
        page.onMain { page.fragment.setSort(Sort.LAST_UPDATE_DESC) }
        page.awaitTitles(1, *BY_UPDATE_TIME)
        page.awaitTitles(0, "mlkitocr", "opencv", "paddleocr")
        page.onMain {
            assertEquals(Sort.TITLE_ASC, page.pane(0).sort)
            assertEquals(Sort.LAST_UPDATE_DESC, page.pane(1).sort)
        }

        // The search of pane 0 narrows its category further and leaves pane 1 alone.
        // zh-CN: 第 0 栏的搜索在其分类内进一步缩小, 不影响第 1 栏.
        page.activate(0)
        page.onMain { page.fragment.setQuery("ocr") }
        page.awaitTitles(0, "mlkitocr", "paddleocr")
        page.awaitTitles(1, *BY_UPDATE_TIME)
        page.onMain {
            assertEquals("ocr", page.pane(0).query)
            assertEquals(null, page.pane(1).query)
        }
    }

    @Test
    fun theToolbarSearchActsOnTheActivePaneAndShowsItsQuery() = withCenter { page ->
        page.assumeTwoPanes()
        val item = page.main { page.searchItem() }
        page.onMain { assertTrue(item.expandActionView()) }
        page.onMain { page.searchView().setQuery("ocr", false) }
        page.awaitTitles(0, "mlkitocr", "paddleocr")
        page.awaitTitles(1, *ALL_TITLES)

        // The box shows the query of the pane made active, without searching it in that pane (T45).
        // zh-CN: 搜索框显示新的活动栏的搜索词, 不会在该栏重新搜索 (T45).
        page.activate(1)
        page.awaitCondition({ "The box shows \"${page.searchView().query}\", pane 1 has no query" }) { page.searchView().query.isEmpty() }
        page.onMain { page.searchView().setQuery("cv", false) }
        page.awaitTitles(1, "opencv")
        page.awaitTitles(0, "mlkitocr", "paddleocr")
        page.activate(0)
        page.awaitCondition({ "The box shows \"${page.searchView().query}\", pane 0 has \"ocr\"" }) { page.searchView().query.toString() == "ocr" }
        page.awaitTitles(1, "opencv")
        page.onMain { assertEquals("cv", page.pane(1).query) }

        // Closing the search clears the query of every pane (T44). zh-CN: 关闭搜索清除每一栏的搜索词 (T44).
        page.onMain { assertTrue(item.collapseActionView()) }
        page.awaitTitles(0, *ALL_TITLES)
        page.awaitTitles(1, *ALL_TITLES)
    }

    @Test
    fun thePanesKeepTheirStateThroughARecreationAndARotation() {
        withCenter { page ->
            page.assumeTwoPanes()
            page.click(0, IMAGE)
            page.onMain { page.fragment.setQuery("ocr") }
            page.activate(1)
            page.click(1, TOOLS)
            page.awaitTitles(1, "mcp")
            page.click(1, null)
            page.onMain {
                page.filter(FilterState(sourceState = SourceState.OFFICIAL))
                page.fragment.setQuery("cv")
            }
            page.awaitTitles(0, "mlkitocr", "paddleocr")
            page.awaitTitles(1, "opencv")

            val recreated = page.recreate { page.scenario!!.recreate() }
            recreated.checkKept("recreated")

            // The other orientation: the display of a tablet may be landscape by nature. zh-CN: 取另一个方向: 平板的屏幕可能本来就是横屏.
            val rotated = recreated.recreate {
                recreated.scenario!!.onActivity {
                    val landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    it.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
            }
            try {
                rotated.checkKept("rotated")
            } finally {
                rotated.recreate { rotated.scenario!!.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
            }
        }
    }

    private fun Page.checkKept(label: String) {
        assumeTwoPanes()
        awaitTitles(0, "mlkitocr", "paddleocr")
        awaitTitles(1, "opencv")
        awaitSelected(0, IMAGE)
        awaitSelected(1, null)
        awaitMarks(1)
        onMain {
            assertEquals("$label: active pane", 1, fragment.activePaneIndexForTest)
            assertEquals("$label: query of pane 0", "ocr", pane(0).query)
            assertEquals("$label: query of pane 1", "cv", pane(1).query)
            assertEquals("$label: filter of pane 1", FilterState(sourceState = SourceState.OFFICIAL), pane(1).filter)
            assertEquals("$label: filter of pane 0", PluginFilterStore.defaultFilterState(), pane(0).filter)
        }
    }

    @Test
    fun eachPaneKeepsItsScrollPositionThroughARecreation() = withCenter(rows = manyRows()) { page ->
        page.assumeTwoPanes()
        repeat(2) { page.awaitTitles(it, *manyRows().map { row -> row.title }.toTypedArray()) }
        page.onMain {
            (page.pane(0).recyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(24, 0)
            (page.pane(1).recyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(36, 0)
        }
        page.awaitCondition({ "The panes scroll: ${page.firstPositions()}" }) { page.firstPositions() == listOf(24, 36) }
        val recreated = page.recreate { page.scenario!!.recreate() }
        recreated.awaitCondition({ "Positions after the recreation: ${recreated.firstPositions()}" }) { recreated.firstPositions() == listOf(24, 36) }
    }

    // P10.1: as many panes as the page holds (up to four), each stopped in the middle of a row; half the width, about two
    // thirds and the full width again (item 7 of the hand test) bring every pane back to its row and its offset, with the
    // page resized and with the display resized (the page is recreated).
    // zh-CN: P10.1: 页面能容纳的栏数 (最多四栏), 各栏停在某行中间; 依次变为一半宽度, 约三分之二宽度与原宽度 (手测第 7 项) 后, 每栏都回到原来的
    // 行与偏移; 分别改变页面宽度与显示屏尺寸 (页面重建).
    @Test
    fun splitPanesComeBackToTheirRowsAfterANarrowerPage() = narrowerAndBack(MultiColumnMode.SPLIT, wholeDisplay = false)

    @Test
    fun splitTiledPanesComeBackToTheirRowsAfterANarrowerPage() = narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = false)

    @Test
    fun splitPanesComeBackToTheirRowsAfterANarrowerDisplay() = narrowerAndBack(MultiColumnMode.SPLIT, wholeDisplay = true)

    @Test
    fun splitTiledPanesComeBackToTheirRowsAfterANarrowerDisplay() = narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = true)

    // Two panes of several columns each on a page of 1200dp or more (a tablet in landscape), of one column when it is
    // narrower. zh-CN: 1200dp 及以上的页面 (平板横屏) 上的两栏各有多列, 变窄时各为一列.
    @Test
    fun tiledPanesComeBackToTheirRowsAfterFewerColumnsOfThePage() =
        narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = false, count = 2, severalColumns = true)

    @Test
    fun tiledPanesComeBackToTheirRowsAfterFewerColumnsOfTheDisplay() =
        narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = true, count = 2, severalColumns = true)

    private fun narrowerAndBack(mode: MultiColumnMode, wholeDisplay: Boolean, count: Int = 4, severalColumns: Boolean = false) {
        store.setMode(mode)
        listOf(false, true).forEach { landscape ->
            store.write(MultiColumnGroup.PANES, landscape, count)
            store.write(MultiColumnGroup.PANE_COLUMNS, landscape, ColumnPolicy.AUTO)
        }
        val display = if (wholeDisplay) DeviceTestDisplaySize.read() else null
        display?.let { size -> restores += { size.restore() } }
        val rows = manyRows()
        withCenter(rows) { first ->
            var page = first
            val full = page.main { page.container().width }
            page.settle(rows.size)
            assumeTrue("The page has no room for two panes", page.main { page.fragment.panesForTest.size } >= 2)
            if (severalColumns) assumeTrue("The panes have one column each", page.main { page.fragment.panesForTest.all { it.grid.columns > 1 } })
            page.onMain {
                page.fragment.panesForTest.forEachIndexed { i, pane ->
                    val list = pane.recyclerView
                    list.scrollBy(0, (list.getChildAt(0).height * SCROLLS[i]).roundToInt())
                }
            }
            page.settle(rows.size)
            val before = page.places()
            assertTrue("Every pane is scrolled, each elsewhere: $before", before.all { it.first > 0 && it.second < 0 } && before.distinct().size == before.size)
            val problems = ArrayList<String>()
            fun resize(fraction: Float, label: String) {
                val width = (full * fraction).roundToInt()
                if (display == null) page.onMain { page.container().layoutParams = page.container().layoutParams.apply { this.width = width } }
                else page = page.recreate(required = false) { display.set((display.width * fraction).roundToInt()) }
                page.awaitCondition({ "${page.container().width} px, not $width" }, 30_000L) { abs(page.container().width - width) <= 2 }
                page.settle(rows.size)
                page.onMain {
                    Log.i(TAG, "$mode $label: ${page.fragment.panesForTest.map { it.grid.columns }} columns")
                    page.fragment.panesForTest.forEachIndexed { i, pane ->
                        val grid = pane.grid
                        val top = grid.findViewByPosition(grid.findFirstVisibleItemPosition())?.let(grid::getDecoratedTop)
                        val anchor = grid.findViewByPosition(before[i].first)?.let(grid::getDecoratedTop)
                        if (top == null || top != anchor) problems += "$label, pane ${i + 1}: the first row (top $top) does not hold ${before[i].first} (top $anchor)"
                    }
                }
            }
            fun check(label: String) {
                val found = page.places()
                Log.i(TAG, "$mode $label: $before -> $found")
                found.indices.forEach { i ->
                    if (found[i].first != before[i].first || abs(found[i].second - before[i].second) > 2) problems += "$label, pane ${i + 1}: expected ${before[i]}, found ${found[i]}"
                }
            }
            resize(1428f / 2880f, "half")
            resize(1885f / 2880f, "middle")
            resize(1f, "full")
            check("full width again")
            resize(1885f / 2880f, "middle again")
            resize(1428f / 2880f, "half again")
            resize(1f, "full again")
            check("full width after a second round")
            // One pane: the wider page lays it out in several columns before the others are added (Split + tiled).
            // zh-CN: 只剩一栏: 页面变宽时先以多列排列这一栏, 再添加其他栏 (分栏 + 平铺).
            if (display == null) {
                resize(240f * density / full, "one pane")
                resize(1f, "full, from one pane")
                check("full width after one pane")
            }
            assertTrue("$mode, ${if (wholeDisplay) "display" else "page"}:\n" + problems.joinToString("\n"), problems.isEmpty())
        }
    }

    @Test
    fun theSelectionIsOneForAllPanes() = withCenter { page ->
        page.assumeTwoPanes()
        page.click(1, RUNTIME)
        page.awaitTitles(1, "lua", "nodejs")
        val first = page.holder(0, "nodejs")
        page.onMain { assertTrue(first.itemView.performLongClick()) }
        page.awaitCondition({ "Pane 1 shows nodejs selected" }) { page.cell(1, "nodejs")?.isShownSelected == true }
        val second = page.holder(1, "lua")
        page.onMain { assertTrue(second.itemView.performClick()) }
        page.holder(0, "mcp")
        page.awaitCondition({ "Both panes show both plugins selected" }) {
            listOf(0, 1).all { pane -> page.cell(pane, "lua")?.isShownSelected == true && page.cell(pane, "nodejs")?.isShownSelected == true } &&
                    page.cell(0, "mcp")?.let { !it.isShownSelected && it.isSelectionShown } == true
        }
        page.onMain { assertEquals(setOf(PREFIX + "nodejs", PREFIX + "lua.runtime"), page.fragment.selectedPackageNamesForTest.toSet()) }
        page.onMain { assertTrue(page.fragment.exitSelection()) }
        page.awaitCondition({ "No pane shows the selection" }) {
            listOf(0, 1).all { pane -> page.cell(pane, "lua")?.isSelectionShown == false && page.cell(pane, "nodejs")?.isShownSelected == false }
        }
    }

    @Test
    fun theHomeTabSplitsAsThePageDoes() {
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var activity: FragmentActivity
            scenario.onActivity { activity = it }
            val pager = activity.findViewById<ScrollControllableViewPager>(R.id.viewpager)
            instrumentation.runOnMainSync { pager.setCurrentItem(2, false) }
            val page = Page(null, activity, awaitTabFragment(activity))
            page.onMain { page.start(rows()) }
            page.awaitReady(rows().size)
            page.assumeTwoPanes()
            page.awaitTitles(1, *ALL_TITLES)

            page.activate(1)
            page.awaitMarks(1)
            page.click(1, RUNTIME)
            page.awaitTitles(1, "lua", "nodejs")
            page.awaitTitles(0, *ALL_TITLES)
            page.activate(0)
            page.awaitMarks(0)
            page.onMain { page.fragment.setQuery("ocr") }
            page.awaitTitles(0, "mlkitocr", "paddleocr")
            page.awaitTitles(1, "lua", "nodejs")

            // Leaving the tab sets every pane back to "All" (D14). zh-CN: 离开标签后每一栏都回到 "全部" (D14).
            page.onMain { pager.setCurrentItem(0, false) }
            page.onMain { pager.setCurrentItem(2, false) }
            page.awaitSelected(1, null)
            page.awaitTitles(1, *ALL_TITLES)
        }
    }

    @Test
    fun thePanesMirrorInARightToLeftLayout() = withCenter { page ->
        page.assumeTwoPanes()
        // With the app in Arabic (the matrix of P8.1 passes -e expectRtl true) the page starts right to left; otherwise
        // the test turns it right to left. zh-CN: 宿主以阿拉伯语运行时 (P8.1 的矩阵传入 -e expectRtl true) 页面一开始就是从右到左;
        // 否则由测试改为从右到左.
        val expectRtl = InstrumentationRegistry.getArguments().getString("expectRtl")?.toBoolean()
        val rtl = page.main { page.container().layoutDirection == View.LAYOUT_DIRECTION_RTL }
        expectRtl?.let { assertEquals("The page is laid out right to left", it, rtl) }
        if (!rtl) {
            page.onMain { assertTrue("Pane 0 is on the left", page.paneView(0).left < page.paneView(1).left) }
            page.onMain { page.fragment.requireView().layoutDirection = View.LAYOUT_DIRECTION_RTL }
        }
        page.awaitCondition({ "Pane 0 is on the right: ${page.paneView(0).left} vs ${page.paneView(1).left}" }) {
            !page.container().isLayoutRequested && page.paneView(0).left > page.paneView(1).left
        }
        // A touch on the right makes pane 0 active, on the left pane 1. zh-CN: 触碰右侧使第 0 栏成为活动栏, 左侧为第 1 栏.
        page.touchAt(0.9f)
        page.awaitCondition({ "Pane 0 is active" }) { page.fragment.activePaneIndexForTest == 0 }
        page.touchAt(0.1f)
        page.awaitCondition({ "Pane 1 is active" }) { page.fragment.activePaneIndexForTest == 1 }
        page.awaitMarks(1)
        page.awaitTitles(0, *ALL_TITLES)
        page.awaitTitles(1, *ALL_TITLES)
    }

    @Test
    fun theNumberOfPanesTightensToKeepEachOne180dpWide() {
        store.write(MultiColumnGroup.PANES, false, 4)
        store.write(MultiColumnGroup.PANES, true, 4)
        withCenter { page ->
            page.onMain {
                val container = page.container()
                // The divider is drawn over the edge of two panes and takes no width (T33).
                // zh-CN: 分隔线画在两栏的交界处, 不占宽度 (T33).
                val width = container.widthDp
                val shown = container.panes.size
                var expected = 4
                while (expected > 1 && width / expected < FLOOR_DP) expected--
                assertEquals("Panes in ${width}dp", expected, shown)
                if (shown < 4) {
                    assertTrue("One more pane would be narrower than ${FLOOR_DP}dp", width / (shown + 1) < FLOOR_DP)
                }
                if (shown > 1) {
                    container.panes.forEach { pane ->
                        assertTrue("A pane of ${pane.width / density}dp", pane.width / density >= FLOOR_DP - 1f / density)
                    }
                }
                assertEquals(shown, page.fragment.panesForTest.count { it.binding.root.isVisible })
            }
        }
    }

    @Test
    fun aPaneTheNarrowerPageDropsComesBackAsItWas() = withCenter { page ->
        page.assumeTwoPanes()
        page.activate(1)
        page.click(1, IMAGE)
        page.onMain {
            page.filter(FilterState(sourceState = SourceState.OFFICIAL))
            page.fragment.setQuery("ocr")
        }
        page.awaitTitles(1, "mlkitocr", "paddleocr")
        page.awaitTitles(0, *ALL_TITLES)

        // A page too narrow for two panes of 180dp drops pane 1 (a change of size, as rotating or splitting the screen
        // does); the stored settings stay. zh-CN: 页面窄到容不下两栏 180dp 时去掉第 1 栏 (尺寸变化, 如旋转或分屏); 存储的设置不变.
        val width = page.main { page.container().layoutParams.width }
        page.onMain {
            val container = page.container()
            container.layoutParams = container.layoutParams.apply {
                this.width = ((FLOOR_DP * 2 - 20f) * density).roundToInt() + container.paddingLeft + container.paddingRight
            }
        }
        try {
            page.awaitCondition({ "One pane: ${page.container().panes.size}" }) { page.container().panes.size == 1 && page.fragment.panesForTest.size == 1 }
            page.onMain { assertEquals(0, page.fragment.activePaneIndexForTest) }
            assertEquals(2, store.read(MultiColumnGroup.PANES, page.main { page.container().landscape() }))
        } finally {
            page.onMain {
                val container = page.container()
                container.layoutParams = container.layoutParams.apply { this.width = width }
            }
        }

        // Wide enough again, it comes back as it was: its category, filter and query (T43).
        // zh-CN: 再次足够宽时它原样回来: 分类, 筛选与搜索词都在 (T43).
        page.awaitCondition({ "Two panes: ${page.container().panes.size}" }) { page.container().panes.size == 2 && page.fragment.panesForTest.size == 2 }
        page.awaitTitles(1, "mlkitocr", "paddleocr")
        page.awaitSelected(1, IMAGE)
        page.awaitTitles(0, *ALL_TITLES)
        page.onMain {
            assertEquals("ocr", page.pane(1).query)
            assertEquals(FilterState(sourceState = SourceState.OFFICIAL), page.pane(1).filter)
            assertEquals(null, page.pane(0).query)
        }
    }

    @Test
    fun aPinchInTheSplitModeChangesThePanesAndAPaneComingBackStartsWithoutAQuery() = withCenter { page ->
        page.assumeTwoPanes()
        page.activate(1)
        page.click(1, RUNTIME)
        page.onMain {
            page.filter(FilterState(sourceState = SourceState.OFFICIAL))
            page.fragment.setQuery("lua")
        }
        page.awaitTitles(1, "lua")
        val landscape = page.main { page.container().landscape() }
        val columnsBefore = listOf(false, true).map { store.read(MultiColumnGroup.COLUMNS, it) to store.read(MultiColumnGroup.PANE_COLUMNS, it) }

        // Spreading two fingers takes a pane away. zh-CN: 双指张开减少一栏.
        page.pinch(0, inward = false)
        page.awaitCondition({ "One pane: ${page.container().panes.size}" }) { page.container().panes.size == 1 && page.fragment.panesForTest.size == 1 }
        assertEquals(1, store.read(MultiColumnGroup.PANES, landscape))
        assertEquals("The other orientation keeps its panes", 2, store.read(MultiColumnGroup.PANES, !landscape))
        page.onMain { assertEquals(0, page.fragment.activePaneIndexForTest) }

        // Pinching brings it back: its stored filter stays, its query and category are gone (T43, T44).
        // zh-CN: 双指捏合使其恢复: 已存储的筛选保留, 搜索词与分类不再保留 (T43, T44).
        page.pinch(0, inward = true)
        page.awaitCondition({ "Two panes: ${page.container().panes.size}" }) { page.container().panes.size == 2 && page.fragment.panesForTest.size == 2 }
        assertEquals(2, store.read(MultiColumnGroup.PANES, landscape))
        page.awaitTitles(1, *ALL_TITLES.filter { it != "thirdparty" }.toTypedArray())
        page.awaitSelected(1, null)
        page.onMain {
            assertEquals(null, page.pane(1).query)
            assertEquals(FilterState(sourceState = SourceState.OFFICIAL), page.pane(1).filter)
        }
        assertEquals(
            "A pinch in the \"Split\" mode changes no columns",
            columnsBefore, listOf(false, true).map { store.read(MultiColumnGroup.COLUMNS, it) to store.read(MultiColumnGroup.PANE_COLUMNS, it) },
        )
    }

    // The fixture. zh-CN: 测试夹具.

    private fun withCenter(rows: List<PluginCenterItem> = rows(), block: (Page) -> Unit) {
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            val page = pageOf(scenario)
            page.onMain { page.start(rows) }
            page.awaitReady(rows.size)
            block(page)
        }
    }

    private fun pageOf(scenario: ActivityScenario<PluginCenterActivity>): Page {
        lateinit var page: Page
        scenario.onActivity { activity ->
            activity.supportFragmentManager.executePendingTransactions()
            page = Page(scenario, activity, activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment)
        }
        return page
    }

    private fun awaitTabFragment(activity: FragmentActivity): PluginCenterFragment {
        var found: PluginCenterFragment? = null
        val deadline = SystemClock.uptimeMillis() + 20_000L
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync { found = findFragment(activity.supportFragmentManager.fragments) }
            if (found == null) SystemClock.sleep(200L)
        }
        return requireNotNull(found) { "No Plugin Center list on the tab" }
    }

    private fun findFragment(fragments: List<Fragment>): PluginCenterFragment? {
        fragments.forEach { fragment ->
            if (fragment is PluginCenterFragment && fragment.view != null) return fragment
            if (fragment.isAdded) findFragment(fragment.childFragmentManager.fragments)?.let { return it }
        }
        return null
    }

    private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)

    /** Stops the discovery of the page of [fragment] and lists [rows] (main thread). zh-CN: 停止 [fragment] 页面的发现并列出 [rows] (主线程). */
    @Suppress("UNCHECKED_CAST")
    private fun list(fragment: PluginCenterFragment, rows: List<PluginCenterItem>) {
        val model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
        (field(model, "loadJob") as? Job)?.cancel()
        (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = rows
    }

    /**
     * Lists [rows] on a Plugin Center page other than [before] as soon as its view is created, in the Activities created
     * while it is registered.
     * zh-CN: 在其注册期间创建的 Activity 中, 一旦 [before] 以外的插件中心页面创建了视图, 就列出 [rows].
     */
    private inner class RowsOnViewCreated(
        private val before: PluginCenterFragment,
        private val rows: List<PluginCenterItem>,
    ) : Application.ActivityLifecycleCallbacks {

        private val callbacks = object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                if (f is PluginCenterFragment && f !== before) list(f, rows)
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            (activity as? FragmentActivity)?.supportFragmentManager?.registerFragmentLifecycleCallbacks(callbacks, true)
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) {
            (activity as? FragmentActivity)?.supportFragmentManager?.unregisterFragmentLifecycleCallbacks(callbacks)
        }
    }

    private inner class Page(val scenario: ActivityScenario<PluginCenterActivity>?, val activity: FragmentActivity, val fragment: PluginCenterFragment) {

        private var rows: List<PluginCenterItem> = emptyList()

        /** Stops the discovery and lists [rows] (main thread). zh-CN: 停止发现并列出 [rows] (主线程). */
        fun start(rows: List<PluginCenterItem>) {
            this.rows = rows
            list(fragment, rows)
        }

        /**
         * Runs [action], which recreates the Activity, and returns the page of the new one with the same rows listed.
         * zh-CN: 执行会重建 Activity 的 [action], 返回新 Activity 的页面, 并列出相同的条目.
         */
        fun recreate(required: Boolean = true, action: () -> Unit): Page {
            val scenario = requireNotNull(scenario)
            val before = fragment
            val width = main { container().width }
            // The new page loads the plugins of the device as its view is created; list the rows right then, before that
            // shorter list ends the restoring of the scroll positions (the list got shorter than the saved position).
            // zh-CN: 新页面在创建视图时加载设备上的插件; 就在那时列出这些条目, 以免那份较短的列表结束滚动位置的恢复 (列表短于保存的位置).
            val application = instrumentation.targetContext.applicationContext as Application
            val listing = RowsOnViewCreated(before, rows)
            application.registerActivityLifecycleCallbacks(listing)
            try {
                action()
                // A change of the display recreates the page some time later. zh-CN: 显示屏变化时, 页面在稍后才重建.
                val deadline = SystemClock.uptimeMillis() + 15_000L
                var resizedAt = 0L
                while (SystemClock.uptimeMillis() < deadline) {
                    instrumentation.waitForIdleSync()
                    val page = runCatching { pageOf(scenario) }.getOrNull()
                    if (page != null && page.fragment !== before && page.fragment.view != null) {
                        page.onMain { page.start(rows) }
                        page.awaitReady(rows.size)
                        return page
                    }
                    // A width of the same resource qualifiers (a narrow display gets narrower) only resizes the page.
                    // zh-CN: 宽度仍属同一组资源限定符时 (窄屏变得更窄), 页面只改变尺寸.
                    if (!required && page?.fragment === before && main { container().width } != width) {
                        if (resizedAt == 0L) resizedAt = SystemClock.uptimeMillis()
                        if (SystemClock.uptimeMillis() - resizedAt > 3_000L) return this
                    }
                    SystemClock.sleep(100L)
                }
                throw AssertionError("The page was not recreated")
            } finally {
                application.unregisterActivityLifecycleCallbacks(listing)
            }
        }

        fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

        fun <T> main(block: () -> T): T {
            var result: Result<T>? = null
            onMain { result = runCatching(block) }
            return result!!.getOrThrow()
        }

        fun container(): MultiColumnPanes = fragment.requireView().findViewById(R.id.plugin_center_panes)

        fun pane(index: Int): PluginCenterPane = fragment.panesForTest[index]

        fun paneView(index: Int): View = pane(index).binding.root

        fun titles(index: Int): List<String> = pane(index).items().map { it.title }

        fun firstPositions(): List<Int> = fragment.panesForTest.map { it.grid.findFirstVisibleItemPosition() }

        /** The panes are laid out and each lists its rows. zh-CN: 各栏已排列, 每栏都已列出条目. */
        fun awaitReady(rows: Int) = awaitCondition({ "Not ready: panes ${fragment.panesForTest.map { it.items().size }}" }, 20_000L) {
            val container = container()
            val shown = fragment.panesForTest.filter { it.binding.root.isVisible }
            container.width > 0 && !container.isLayoutRequested && container.panes.size == shown.size && shown.isNotEmpty() &&
                    shown.all { it.recyclerView.isLaidOut && it.recyclerView.childCount > 0 && it.items().size in 1..rows }
        }

        /** The first visible row of each pane and its top from the top of the list. zh-CN: 各栏的首个可见行及其距列表顶部的距离. */
        fun places(): List<Pair<Int, Int>> = main {
            fragment.panesForTest.map { pane ->
                val position = pane.grid.findFirstVisibleItemPosition()
                position to pane.grid.getDecoratedTop(pane.grid.findViewByPosition(position)!!) - pane.recyclerView.paddingTop
            }
        }

        /** The panes the width asks for all list the [rows] rows, for a while. zh-CN: 宽度所需的各栏都列出了 [rows] 行, 且保持片刻. */
        fun settle(rows: Int) {
            var since = 0L
            awaitCondition({ "Not settled: ${fragment.panesForTest.map { it.items().size }} of ${container().computeLayout().panes} panes" }, 40_000L) {
                val container = container()
                val panes = fragment.panesForTest
                val ready = !container.isLayoutRequested && container.panes.size == container.computeLayout().panes && panes.size == container.panes.size &&
                    panes.all { it.items().size == rows && it.recyclerView.childCount > 0 && !it.recyclerView.isLayoutRequested }
                val now = SystemClock.uptimeMillis()
                if (!ready) since = 0L else if (since == 0L) since = now
                ready && now - since >= 500L
            }
        }

        /** Skips the test where the page has no room for two panes of 180dp. zh-CN: 页面容不下两栏 180dp 时跳过用例. */
        fun assumeTwoPanes() {
            val width = main { container().widthDp }
            assumeTrue("The page of ${width}dp has no room for two panes", width / 2 >= FLOOR_DP)
            awaitCondition({ "Two panes: ${container().panes.size}" }) { container().panes.size == 2 && fragment.panesForTest.size == 2 }
        }

        /** Makes pane [index] active the way a finger does, landing on it. zh-CN: 像手指落在其上那样使第 [index] 栏成为活动栏. */
        fun activate(index: Int) {
            onMain {
                val view = paneView(index)
                touch((view.left + view.right) / 2f, (view.top + view.bottom) / 2f)
            }
            awaitCondition({ "Pane $index is not active (${fragment.activePaneIndexForTest})" }) { fragment.activePaneIndexForTest == index }
        }

        /** A finger lands at [fraction] of the width of the panes. zh-CN: 手指落在各栏宽度的 [fraction] 处. */
        fun touchAt(fraction: Float) = onMain {
            val container = container()
            touch(container.width * fraction, container.height / 2f)
        }

        // A finger lands and is taken back (a cancelled touch), so nothing is tapped.
        // zh-CN: 手指落下后被收回 (取消的触摸), 不会点按任何内容.
        private fun touch(x: Float, y: Float) {
            val container = container()
            val time = SystemClock.uptimeMillis()
            MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0).also { container.dispatchTouchEvent(it) }.recycle()
            MotionEvent.obtain(time, time + 10L, MotionEvent.ACTION_CANCEL, x, y, 0).also { container.dispatchTouchEvent(it) }.recycle()
        }

        /** Only pane [index] shows the strip of the active pane. zh-CN: 只有第 [index] 栏显示活动栏细条. */
        fun awaitMarks(index: Int) = awaitCondition({ "Marks: ${fragment.panesForTest.map { it.isActiveMarkShown }}" }) {
            fragment.panesForTest.mapIndexed { i, pane -> pane.isActiveMarkShown == (i == index) }.all { it }
        }

        private fun chips(index: Int): List<PluginCenterCategoryChip> {
            val container = pane(index).binding.pluginCenterCategoryChips
            return container.children.filter { it.isVisible }.mapNotNull { it.tag as? PluginCenterCategoryChip }.toList()
        }

        fun click(index: Int, category: PluginInstallWizardCategory?) = onMain {
            val container: LinearLayout = pane(index).binding.pluginCenterCategoryChips
            val chip = container.children.firstOrNull { view ->
                view.isVisible && (view.tag as? PluginCenterCategoryChip)?.category == category
            } ?: throw AssertionError("No chip for $category in pane $index: ${chips(index)}")
            assertTrue(chip.performClick())
        }

        fun awaitSelected(index: Int, category: PluginInstallWizardCategory?) = awaitCondition({ "Pane $index selects ${chips(index)}" }) {
            chips(index).singleOrNull { it.isSelected }?.category == category
        }

        fun awaitTitles(index: Int, vararg expected: String) = awaitCondition({ "Pane $index lists ${titles(index)}" }) {
            titles(index) == expected.toList()
        }

        /** The cell of [title] in pane [index], scrolled to. zh-CN: 第 [index] 栏中 [title] 的单元格 (已滚动到该处). */
        fun holder(index: Int, title: String): PluginCenterItemViewHolder {
            var position = -1
            onMain {
                position = pane(index).items().indexOfFirst { it.title == title }
                if (position >= 0) pane(index).recyclerView.scrollToPosition(position)
            }
            assertTrue("No row $title in pane $index", position >= 0)
            var holder: PluginCenterItemViewHolder? = null
            awaitCondition({ "No cell for $title in pane $index" }) {
                holder = pane(index).recyclerView.findViewHolderForAdapterPosition(position) as? PluginCenterItemViewHolder
                holder?.itemView?.isLaidOut == true
            }
            return holder!!
        }

        /** The cell of [title] in pane [index] where it is laid out, without scrolling (main thread). zh-CN: 第 [index] 栏中已排列的 [title] 单元格, 不滚动 (主线程). */
        fun cell(index: Int, title: String): PluginCenterItemViewHolder? {
            val position = pane(index).items().indexOfFirst { it.title == title }
            if (position < 0) return null
            val holder = pane(index).recyclerView.findViewHolderForAdapterPosition(position) as? PluginCenterItemViewHolder
            return holder?.takeIf { it.itemView.isLaidOut }
        }

        /**
         * Sets the filter of the active pane as the filter dialog does: stored in the memory of the pane, then shown (main thread).
         * zh-CN: 像筛选对话框那样设置活动栏的筛选: 先存入该栏的记忆, 再显示 (主线程).
         */
        fun filter(state: FilterState) {
            fragment.activePaneMemory().setFilter(state)
            fragment.setFilterState(state)
        }

        fun searchItem() = activity.findViewById<Toolbar>(R.id.toolbar).menu.findItem(R.id.action_search)!!

        fun searchView() = searchItem().actionView as SearchView

        /**
         * Pinches the list of pane [index] along its height, closer together when [inward]: one step, as in
         * MultiColumnPinchDeviceTest.
         * zh-CN: 沿高度方向双指缩放第 [index] 栏的列表, [inward] 时捏合: 一档, 同 MultiColumnPinchDeviceTest.
         */
        fun pinch(index: Int, inward: Boolean) {
            awaitCondition({ "The pane settles" }) {
                val list = pane(index).recyclerView
                list.scrollState == 0 && !list.isLayoutRequested && fragment.multiColumnPinchForTest?.bar?.let { it.isShown || it.view.isVisible } != true
            }
            val rect = main {
                val location = IntArray(2)
                val list = pane(index).recyclerView
                list.getLocationOnScreen(location)
                Rect(location[0], location[1], location[0] + list.width, location[1] + list.height)
            }
            injectPinch(fingers(rect, inward))
            // The bar fades out before the next pinch. zh-CN: 浮动条在下一次缩放前淡出.
            onMain { fragment.multiColumnPinchForTest?.hide() }
        }

        /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
        fun awaitCondition(message: () -> String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            do {
                if (main(condition)) return
                SystemClock.sleep(50L)
            } while (SystemClock.uptimeMillis() < deadline)
            assertTrue(main(message), main(condition))
        }
    }

    // The pinch driver, after MultiColumnPinchDeviceTest: two fingers along the height of the list, 0.7 of the length apart
    // at one end and all of it at the other, one step of 1.25.
    // zh-CN: 缩放驱动, 仿 MultiColumnPinchDeviceTest: 沿列表高度放置的两指, 手势一端间距为长度的 0.7, 另一端为全长, 恰好一档 1.25.

    private class Fingers(val a0: PointF, val b0: PointF, val a1: PointF, val b1: PointF)

    private fun fingers(rect: Rect, inward: Boolean): Fingers {
        val low = rect.top + 24 * density
        val high = rect.bottom - 120 * density
        val middle = (low + high) / 2f
        val along = high - low
        val crossLow = rect.left + 40 * density
        val crossHigh = rect.right - 40 * density
        val cross = (crossLow + crossHigh) / 2f
        val minSpan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ViewConfiguration.get(context).scaledMinimumScalingSpan.toFloat()
        } else {
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_MM, 27f, context.resources.displayMetrics)
        }
        val needed = minSpan * 1.08f / INNER
        val across = if (along >= needed) 0f else minOf(sqrt(needed * needed - along * along), crossHigh - crossLow)
        assertTrue("The fingers come close enough for the detector", hypot(along, across) * INNER >= minSpan * 1.08f)
        val (startFraction, endFraction) = if (inward) 1f to INNER else INNER to 1f
        fun at(fraction: Float, side: Int) = PointF(cross + side * fraction * across / 2f, middle + side * fraction * along / 2f)
        return Fingers(at(startFraction, -1), at(startFraction, 1), at(endFraction, -1), at(endFraction, 1))
    }

    private fun injectPinch(fingers: Fingers) {
        val down = SystemClock.uptimeMillis()
        inject(event(down, down, MotionEvent.ACTION_DOWN, fingers.a0))
        SystemClock.sleep(30L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), fingers.a0, fingers.b0))
        for (i in 1..MOVES) {
            SystemClock.sleep(16L)
            val t = i.toFloat() / MOVES
            inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, lerp(fingers.a0, fingers.a1, t), lerp(fingers.b0, fingers.b1, t)))
        }
        SystemClock.sleep(16L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), fingers.a1, fingers.b1))
        SystemClock.sleep(16L)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, fingers.a1))
        instrumentation.waitForIdleSync()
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

    private companion object {

        const val PREFIX = "io.github.supermonster003.autojs6.plugin."
        const val SORT_STORE = "plugin_center_sort_state"
        const val FILTER_STORE = "plugin_center_filter_state"

        /** The floor width of a pane (T5). zh-CN: 每栏的宽度下限 (T5). */
        const val FLOOR_DP = 180f

        const val TAG = "PluginCenterPanesTest"
        const val INNER = 0.7f
        const val MOVES = 12

        // How far each pane is scrolled, in rows: never to the top of a row. zh-CN: 各栏滚动的距离 (以行计), 都不停在行的顶部.
        val SCROLLS = listOf(5.4f, 9.7f, 2.3f, 14.6f)

        /** Titles in title order. zh-CN: 按标题排序的标题. */
        val ALL_TITLES = arrayOf("javalibs", "lua", "mcp", "mlkitocr", "nodejs", "opencv", "paddleocr", "thirdparty")

        /** Titles by the time of the last update, the latest first. zh-CN: 按最近更新时间排序的标题, 最新的在前. */
        val BY_UPDATE_TIME = arrayOf("javalibs", "paddleocr", "lua", "thirdparty", "mlkitocr", "nodejs", "opencv", "mcp")

        fun rows() = listOf(
            row("mcp", PREFIX + "mcp.server", 100), // TOOLS
            row("opencv", PREFIX + "opencv", 110), // IMAGE
            row("nodejs", PREFIX + "nodejs", 120), // RUNTIME
            row("mlkitocr", PREFIX + "mlkitocr", 130), // IMAGE
            row("thirdparty", "org.autojs.autojs6.test.category.thirdparty", 140, PluginIndexSource.THIRD_PARTY), // OTHERS
            row("lua", PREFIX + "lua.runtime", 150), // RUNTIME
            row("paddleocr", PREFIX + "paddleocr.v5", 160), // IMAGE
            row("javalibs", PREFIX + "java.libraries", 170), // LIBRARY
        )

        /** Enough rows for each pane to scroll. zh-CN: 足以让每栏滚动的条目. */
        fun manyRows() = (0 until 60).map { i -> row("row%02d".format(Locale.ROOT, i), "org.autojs.autojs6.test.panes.row%02d".format(Locale.ROOT, i), 100L + i) }

        private fun row(title: String, packageName: String, time: Long, source: PluginIndexSource = PluginIndexSource.OFFICIAL) = PluginCenterItem(
            title = title, packageName = packageName, versionName = "1.0", isInstalled = true, isEnabled = true,
            lastUpdateTime = time, source = source,
        )

    }

}
