package org.autojs.autojs.ui.explorer

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.viewpager.widget.ViewPager
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.main.MainActivity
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
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The panes of the main file page through a narrower page (docs/multi-column/ROADMAP.md P10.1): as many panes as the page
 * holds (up to four), each scrolled elsewhere and stopped in the middle of a row, then half the width, about two thirds
 * of it (the widths of item 7 of the hand test on a tablet, 1428 and 1885 of 2880 px) and the full width again. Every
 * pane, the ones that stayed and the ones that left, is back at its directory, its first visible row and the pixels of
 * that row scrolled out of sight; at the widths between, the row the user left at the top stays the first one, whatever
 * the columns are. Once with the size of the display (`wm size`, as split screen does: the page is recreated, since the
 * activity does not handle the smallest width), once with the width of the page only (a rotation or a window that keeps
 * its smallest width: the page stays). In "Split" and in "Split + tiled", whose columns change with the width. A pane
 * that leaves before its directory is listed keeps its place, and a collapsed category stays collapsed. Needs a page of
 * two panes at least (360dp); four on a tablet.
 *
 * zh-CN: 主界面文件页各栏经过变窄的页面 (docs/multi-column/ROADMAP.md P10.1): 页面能容纳的栏数 (最多四栏), 各栏滚到不同位置并停在某一行
 * 中间, 然后依次变为一半宽度, 约三分之二宽度 (手测第 7 项在平板上的宽度, 2880 px 中的 1428 与 1885 px) 与原宽度. 每一栏, 无论一直留着还是
 * 离开过, 都回到原来的目录, 首个可见行以及该行移出可见区域的像素; 中间各宽度下, 用户停下时位于顶部的行仍是第一行, 不论列数是多少. 一次改变
 * 显示屏尺寸 (`wm size`, 与分屏相同: 活动不处理最小宽度, 页面重建), 一次只改变页面宽度 (旋转或最小宽度不变的窗口: 页面不重建). "分栏" 与
 * "分栏 + 平铺" (列数随宽度变化) 都核对. 在目录列出之前离开的栏保留其位置, 收起的分类仍为收起. 需要能容纳至少两栏的页面 (360dp), 平板上为四栏.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerPanesResizeDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private val restores = ArrayList<() -> Unit>()

    private val fixture = File(context.filesDir, "mc-panes-resize")
    private val dirs = listOf("alpha", "bravo", "charlie", "delta").map { File(fixture, it) }

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    @Before
    fun keepTheStoredStateAndMakeTheFixture() {
        listOf(
            ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANES_PORTRAIT, ExplorerKeys.EXPLORER_PANES_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE,
        ).forEach { keep(it) }
        keep(ExplorerKeys.EXPLORER_DISPLAY_MODE)
        keep(ExplorerKeys.EXPLORER_RECENT_ITEMS)
        keep(ExplorerKeys.EXPLORER_PANE_START_DIRECTORY)
        keep(MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE_STATE)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE)
        keep(MiscStateKeys.EXPLORER_VIEW_CURRENT)
        keep(MiscStateKeys.EXPLORER_VIEW_ROOT)
        keep(MiscStateKeys.EXPLORER_VIEW_HISTORY)
        keep(MiscStateKeys.EXPLORER_VIEW_PANES)
        keep(MiscStateKeys.SETUP_WIZARD_WELCOME_DONE)
        fixture.deleteRecursively()
        dirs.forEach { dir ->
            repeat(FOLDERS) { File(dir, "folder-%d".format(Locale.ROOT, it)).mkdirs() }
            repeat(FILES) { File(dir, "${dir.name}-%02d.txt".format(Locale.ROOT, it)).writeText("$it") }
        }
    }

    @After
    fun restoreTheStoredState() {
        restores.asReversed().forEach { it() }
        restores.clear()
        fixture.deleteRecursively()
    }

    @Test
    fun splitPanesComeBackToTheirRowsAfterANarrowerDisplay() = narrowerAndBack(MultiColumnMode.SPLIT, wholeDisplay = true)

    @Test
    fun splitTiledPanesComeBackToTheirRowsAfterANarrowerDisplay() = narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = true)

    @Test
    fun splitPanesComeBackToTheirRowsAfterANarrowerPage() = narrowerAndBack(MultiColumnMode.SPLIT, wholeDisplay = false)

    @Test
    fun splitTiledPanesComeBackToTheirRowsAfterANarrowerPage() = narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = false)

    // Two panes of several columns each on a page of 1200dp or more (a tablet in landscape), of one column when it is
    // narrower. zh-CN: 1200dp 及以上的页面 (平板横屏) 上的两栏各有多列, 变窄时各为一列.
    @Test
    fun tiledPanesComeBackToTheirRowsAfterFewerColumnsOfTheDisplay() =
        narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = true, count = 2, severalColumns = true)

    @Test
    fun tiledPanesComeBackToTheirRowsAfterFewerColumnsOfThePage() =
        narrowerAndBack(MultiColumnMode.SPLIT_TILED, wholeDisplay = false, count = 2, severalColumns = true)

    // A divider dragged to and fro changes the width again before the panes that came back have listed their directories.
    // zh-CN: 来回拖动分屏线时, 回来的栏还没有列出目录, 宽度就再次改变.
    @Test
    fun aPaneThatLeavesBeforeItsDirectoryIsListedKeepsItsPlace() = withPanes(MultiColumnMode.SPLIT) { page ->
        val before = page.openAndScroll()
        val full = page.main { page.container.width }
        val narrow = page.main { page.widthFor(1) }
        repeat(3) {
            page.main { page.setContainerWidth(narrow) }
            page.await({ "One pane" }) { page.panes.size == 1 }
            page.main { page.setContainerWidth(full) }
            page.await({ "The panes are back" }) { page.panes.size == before.size }
        }
        page.assertPlaces("after three quick changes", before)
    }

    // The page reads the settings each time it resumes, e.g. after the divider was dragged, when the panes may not be laid
    // out at the new width yet (T69). zh-CN: 页面每次恢复到前台都会读取设置, 例如拖动分屏线之后, 此时各栏可能尚未按新宽度排列 (T69).
    @Test
    fun aPageThatReadsTheSettingsRightAfterAResizeKeepsItsPanes() = withPanes(MultiColumnMode.SPLIT) { page ->
        val before = page.openAndScroll()
        val full = page.main { page.container.width }
        page.main {
            val container = page.container
            container.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int, oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                    if (right - left == oldRight - oldLeft) return
                    container.removeOnLayoutChangeListener(this)
                    Handler(Looper.getMainLooper()).postAtFrontOfQueue { container.reload() }
                }
            })
            page.setContainerWidth(page.widthFor(1))
        }
        page.await({ "One pane" }) { page.panes.size == 1 }
        page.main { page.setContainerWidth(full) }
        page.assertPlaces("the settings read right after the resize", before)
    }

    @Test
    fun aCollapsedCategoryOfAPaneStaysCollapsed() = withPanes(MultiColumnMode.SPLIT) { page ->
        val views = page.open()
        val last = views.lastIndex
        page.main {
            views[last].currentPageState.dirsCollapsed = true
            views[last].reload()
        }
        page.await({ "The folders of the last pane are collapsed: ${page.rows(page.panes[last])}" }) { page.rows(page.panes[last]) == FILES + 2 }
        page.scroll(last, 3.4f)
        page.settle()
        val place = page.main { page.place(page.panes[last]) }
        val full = page.main { page.container.width }
        page.main { page.setContainerWidth(page.widthFor(1)) }
        page.await({ "One pane" }) { page.panes.size == 1 }
        page.main { page.setContainerWidth(full) }
        page.settle()
        page.main {
            assertEquals("The folders of the last pane stay collapsed", FILES + 2, page.rows(page.panes[last]))
            assertClose("The last pane", place, page.place(page.panes[last]))
        }
        // The first pane stays, and the page recreated keeps both. zh-CN: 第 1 栏一直留着, 页面重建后两者都保留.
        page.recreate()
        page.settle()
        page.main {
            assertEquals("The folders of the last pane stay collapsed in a recreated page", FILES + 2, page.rows(page.panes[last]))
            assertClose("The last pane of a recreated page", place, page.place(page.panes[last]))
            assertEquals("The folders of the first pane show", FOLDERS + FILES + 2, page.rows(page.panes[0]))
        }
    }

    // Going back (the history of the pane) and a recreated page use the same place. zh-CN: 后退 (栏的历史) 与页面重建使用同样的位置.
    @Test
    fun goingBackReturnsToTheRowAndItsOffset() = withPanes(MultiColumnMode.SPLIT) { page ->
        val before = page.openAndScroll()
        page.main { page.panes[0].navigateToPath(File(dirs[0], "folder-0").absolutePath) }
        page.await({ "Not in folder-0: ${page.path(page.panes[0])}" }) {
            page.path(page.panes[0]) == File(dirs[0], "folder-0").absolutePath && !page.panes[0].isRefreshing
        }
        page.main { page.panes[0].goBack() }
        page.settle()
        page.assertPlaces("back", before)
        page.recreate()
        page.settle()
        page.assertPlaces("a recreated page", before)
    }

    /**
     * Full width -> half -> about two thirds -> full, the widths of item 7 of the hand test; [wholeDisplay] resizes the
     * display (the page is recreated), else only the container of the panes.
     * zh-CN: 原宽度 -> 一半 -> 约三分之二 -> 原宽度, 即手测第 7 项的宽度; [wholeDisplay] 时改变显示屏尺寸 (页面重建), 否则只改变栏容器.
     */
    private fun narrowerAndBack(mode: MultiColumnMode, wholeDisplay: Boolean, count: Int = MAX_PANES, severalColumns: Boolean = false) = withPanes(mode, count) { page ->
        if (severalColumns) assumeTrue("The panes have one column each", page.main { page.panes.all { it.columnsForTest() > 1 } })
        val before = page.openAndScroll()
        val full = page.main { page.container.width }
        val instance = page.activity
        val display = if (wholeDisplay) DeviceTestDisplaySize.read() else null
        display?.let { size -> restores += { size.restore() } }
        // All of what is wrong, not only the first of it: the panes fail in different ways.
        // zh-CN: 列出全部不符之处, 而不只是第一处: 各栏的失败方式不同.
        val problems = ArrayList<String>()
        fun check(block: () -> Unit) {
            try {
                block()
            } catch (e: AssertionError) {
                problems += e.message.orEmpty()
            }
        }
        fun resize(fraction: Float, label: String) {
            if (display != null) display.set((display.width * fraction).roundToInt())
            else page.main { page.setContainerWidth((full * fraction).roundToInt()) }
            page.awaitWidth((full * fraction).roundToInt())
            page.settle()
            page.main {
                val columns = page.panes.map { it.columnsForTest() }
                Log.i(TAG, "$mode $label: ${page.container.width} px, ${page.panes.size} pane(s) of $columns column(s), recreated=${page.activity !== instance}")
                page.panes.forEachIndexed { i, view -> check { page.assertFirstRowHolds("$label, pane ${i + 1}", view, before[i].position) } }
            }
        }
        resize(HALF, "half")
        resize(MIDDLE, "middle")
        resize(1f, "full")
        check { page.assertPlaces("full width again", before) }
        // Once more without touching the lists: nothing drifts with each change. zh-CN: 不触碰列表再来一轮: 不会逐次漂移.
        resize(MIDDLE, "middle again")
        resize(HALF, "half again")
        resize(1f, "full again")
        check { page.assertPlaces("full width after a second round", before) }
        // One pane: the wider page lays it out in several columns before the others are added (Split + tiled).
        // zh-CN: 只剩一栏: 页面变宽时先以多列排列这一栏, 再添加其他栏 (分栏 + 平铺).
        if (display == null) {
            resize(page.main { page.widthFor(1) }.toFloat() / full, "one pane")
            resize(1f, "full, from one pane")
            check { page.assertPlaces("full width after one pane", before) }
        }
        assertTrue("$mode, ${if (wholeDisplay) "display" else "page"}:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    // ------------------------------------------------------------------------------------------------ page

    private data class Place(val position: Int, val offset: Int, val name: String?)

    private fun isClose(expected: Place, actual: Place) =
        expected.position == actual.position && abs(expected.offset - actual.offset) <= TOLERANCE_PX

    private fun assertClose(label: String, expected: Place, actual: Place) =
        assertTrue("$label: expected $expected, found $actual", isClose(expected, actual))

    private fun ExplorerView.columnsForTest(): Int {
        val grid = explorerItemListView!!.layoutManager as GridLayoutManager
        return grid.spanCount / ExplorerColumnPolicy.SPANS_PER_COLUMN
    }

    private fun withPanes(mode: MultiColumnMode, count: Int = MAX_PANES, block: (Page) -> Unit) {
        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(mode)
        listOf(false, true).forEach { landscape ->
            store.write(MultiColumnGroup.PANES, landscape, count)
            store.write(MultiColumnGroup.PANE_COLUMNS, landscape, ColumnPolicy.AUTO)
        }
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        // The home page asks for the notification permission at launch, and the system dialog takes the window focus.
        // zh-CN: 主页启动时申请通知权限, 系统对话框会夺走窗口焦点.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.showFiles()
            assumeTrue("The page has no room for two panes", page.main { page.container.maxPanes() } >= 2)
            block(page)
        }
    }

    private inner class Page(private val scenario: ActivityScenario<MainActivity>) {

        val activity: MainActivity
            get() = onMainThread {
                val resumed = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                resumed.filterIsInstance<MainActivity>().firstOrNull() ?: error("No resumed page: $resumed")
            }

        val container: MultiColumnPanes get() = activity.findViewById(R.id.explorer_panes)

        // The panes laid out, as the page orders them (main thread). zh-CN: 页面排列的各栏 (主线程).
        val panes: List<ExplorerView> get() = container.panes.filterIsInstance<ExplorerView>()

        private fun <T> onMainThread(block: () -> T): T =
            if (Looper.myLooper() == Looper.getMainLooper()) block() else main(block)

        fun <T> main(block: () -> T): T {
            var result: Result<T>? = null
            instrumentation.runOnMainSync { result = runCatching(block) }
            return result!!.getOrThrow()
        }

        /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
        fun await(message: () -> String, timeoutMs: Long = 20_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            do {
                if (main { runCatching(condition).getOrDefault(false) }) return
                SystemClock.sleep(50L)
            } while (SystemClock.uptimeMillis() < deadline)
            val text = main { runCatching(message).getOrElse { it.toString() } }
            assertTrue(text, main { runCatching(condition).getOrDefault(false) })
        }

        fun showFiles() {
            await({ "No page" }) { activity.findViewById<ViewPager>(R.id.viewpager) != null }
            main { activity.findViewById<ViewPager>(R.id.viewpager).setCurrentItem(activity.filesItemIndex, false) }
            await({ "The panes are laid out" }) { container.width > 0 && !container.isLayoutRequested && container.layout != null }
        }

        fun path(view: ExplorerView): String? = view.currentPageState.page?.path

        fun rows(view: ExplorerView): Int = view.explorerItemListView?.adapter?.itemCount ?: -1

        /** Opens its directory in each pane (pane i in dirs[i]). zh-CN: 在每一栏打开各自的目录 (第 i 栏在 dirs[i]). */
        fun open(): List<ExplorerView> {
            val views = main { panes }
            main { views.forEachIndexed { i, view -> view.setExplorer(fixture.absolutePath, dirs[i].absolutePath) } }
            settle()
            return views
        }

        /** Opens the directories and scrolls each pane elsewhere, in the middle of a row. zh-CN: 打开各目录, 并把每一栏滚到不同位置, 停在某行中间. */
        fun openAndScroll(): List<Place> {
            val views = open()
            views.indices.forEach { scroll(it, SCROLLS[it]) }
            settle()
            return main { panes.map(::place) }.also { places ->
                Log.i(TAG, "places: $places")
                assertEquals("Each pane is somewhere else: $places", places.size, places.distinct().size)
                assertTrue("Every pane is scrolled: $places", places.all { it.position > 0 && it.offset < 0 })
            }
        }

        /** Scrolls pane [index] by [rows] heights of a file row. zh-CN: 把第 [index] 栏滚动 [rows] 个文件行的高度. */
        fun scroll(index: Int, rows: Float) = main {
            val list = panes[index].explorerItemListView!!
            val row = list.getChildAt(list.childCount - 1)
            list.scrollBy(0, (row.height * rows).roundToInt())
        }

        fun place(view: ExplorerView): Place {
            val list = view.explorerItemListView!!
            val manager = list.layoutManager as LinearLayoutManager
            val position = manager.findFirstVisibleItemPosition()
            val child = manager.findViewByPosition(position) ?: return Place(position, Int.MIN_VALUE, null)
            return Place(position, manager.getDecoratedTop(child) - list.paddingTop, name(child))
        }

        private fun name(child: View): String? = child.findViewById<TextView>(R.id.name)?.text?.toString()

        fun assertPlaces(label: String, expected: List<Place>) {
            settle()
            val found = main { panes.map(::place) }
            Log.i(TAG, "$label: $found")
            assertEquals("$label: the panes", expected.size, found.size)
            val paths = main { panes.map(::path) }
            assertEquals("$label: the directories", dirs.take(expected.size).map { it.absolutePath }, paths)
            val wrong = expected.indices.filterNot { isClose(expected[it], found[it]) }
            assertTrue("$label:" + wrong.joinToString("") { "\n  pane ${it + 1}: expected ${expected[it]}, found ${found[it]}" }, wrong.isEmpty())
        }

        /** The first visible row of [view] holds [position] (main thread). zh-CN: [view] 的首个可见行包含 [position] (主线程). */
        fun assertFirstRowHolds(label: String, view: ExplorerView, position: Int) {
            val list = view.explorerItemListView!!
            val manager = list.layoutManager as LinearLayoutManager
            val first = manager.findFirstVisibleItemPosition()
            val top = manager.findViewByPosition(first)?.let(manager::getDecoratedTop)
            val anchor = manager.findViewByPosition(position)?.let(manager::getDecoratedTop)
            assertTrue("$label: the first row (from $first, top $top) does not hold $position (top $anchor)", top != null && top == anchor)
        }

        // The width at which the page holds [count] panes of 180dp. zh-CN: 页面能容纳 [count] 栏 (每栏 180dp) 的宽度.
        fun widthFor(count: Int): Int =
            ((180f * count + 60f) * container.resources.displayMetrics.density).roundToInt() + container.paddingLeft + container.paddingRight

        fun setContainerWidth(width: Int) {
            container.layoutParams = container.layoutParams.apply { this.width = width }
        }

        fun awaitWidth(width: Int) = await({ "The panes are ${container.width} px wide, not $width" }, 30_000L) {
            abs(container.width - width) <= 2 && !container.isLayoutRequested
        }

        fun recreate() {
            scenario.recreate()
            showFiles()
        }

        /** The panes the width asks for are there, each in its directory with its rows laid out, for a while. zh-CN: 宽度所需的各栏都在, 各自的目录已列出并排列, 且保持片刻. */
        fun settle() {
            var since = 0L
            await({ "Not settled: ${panes.map { path(it) to rows(it) }} of ${container.computeLayout().panes} panes" }, 40_000L) {
                val ready = container.width > 0 && !container.isLayoutRequested && panes.size == container.computeLayout().panes &&
                    panes.all { view ->
                        val list = view.explorerItemListView!!
                        !view.isRefreshing && rows(view) > 0 && list.isShown && list.childCount > 0 && !list.isLayoutRequested && !list.isComputingLayout &&
                            list.scrollState == RecyclerView.SCROLL_STATE_IDLE
                    }
                val now = SystemClock.uptimeMillis()
                if (!ready) since = 0L else if (since == 0L) since = now
                ready && now - since >= SETTLE_MS
            }
            instrumentation.waitForIdleSync()
        }
    }

    private companion object {
        const val TAG = "ExplorerPanesResize"
        const val MAX_PANES = 4
        const val FOLDERS = 3
        const val FILES = 60
        const val TOLERANCE_PX = 2
        const val SETTLE_MS = 400L

        // The widths of item 7 of the hand test on the tablet. zh-CN: 手测第 7 项在平板上的宽度.
        const val HALF = 1428f / 2880f
        const val MIDDLE = 1885f / 2880f

        // How far each pane is scrolled, in file rows: never to the top of a row. zh-CN: 各栏滚动的距离 (以文件行计), 都不停在行的顶部.
        val SCROLLS = listOf(6.4f, 9.7f, 2.3f, 14.6f)
    }
}
