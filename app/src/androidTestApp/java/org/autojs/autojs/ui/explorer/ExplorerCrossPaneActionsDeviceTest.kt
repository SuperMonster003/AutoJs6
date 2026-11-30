package org.autojs.autojs.ui.explorer

import android.Manifest
import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.ListView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.model.explorer.WorkspaceFileProvider
import org.autojs.autojs.storage.history.HistoryPaths
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * The entries of "Copy to other pane" and "Move to other pane" on the main file page (docs/multi-column/ROADMAP.md
 * P6.2, T12, appendix A Q3 (a), T50, T56), driven as a person does: with other panes the selection toolbar leads with
 * the two actions and "Delete", "Copy to" and "Move to" going under "More"; the menus of files and folders have each
 * item right after its counterpart; one pane offers neither; a restricted target dims the buttons, a tap on them says
 * why, and they light up again once the other pane can take files; with three panes the user picks the target. Every
 * transfer checks both lists and the contents of the files.
 *
 * Two panes run at the phone size, three panes at the tablet size (tools/explorer/device_cross_pane_check.py --size
 * tablet; at the phone size the three-pane case is skipped). The fixture lies in shared storage, so the host needs all
 * files access, granted by that script; without it the cases are skipped. Run once more with the app locale set to Arabic
 * and `-e expectRtl true` (tools/multi-column/device_matrix_check.py --rtl): the panes are laid out from the right and the
 * transfers still go to the other pane as shown (P8.1).
 *
 * zh-CN: 主界面文件页的 "复制到另一栏" 与 "移动到另一栏" 入口 (docs/multi-column/ROADMAP.md P6.2, T12, 附录 A Q3 (a), T50, T56), 按人的
 * 操作方式驱动: 有其他栏时多选工具栏以这两个动作与 "删除" 为按钮, "复制到" 与 "移动到" 进 "更多"; 文件与文件夹菜单中的新项各自紧跟
 * 对应项; 只有一栏时都不出现; 目标受限时按钮变暗, 点按时说明原因, 另一栏可以接收文件后恢复; 三栏时由用户选择目标. 每次传输都核对两栏
 * 列表与文件内容.
 *
 * 两栏在手机尺寸下运行, 三栏在平板尺寸下运行 (tools/explorer/device_cross_pane_check.py --size tablet; 手机尺寸下跳过三栏用例). 夹具位于
 * 共享存储, 宿主需要所有文件访问权限, 由该脚本授予; 没有该权限时跳过各用例. 应用语言设为阿拉伯语并加 `-e expectRtl true` 再运行一次
 * (tools/multi-column/device_matrix_check.py --rtl): 各栏从右侧排起, 传输仍然去往界面上的另一栏 (P8.1).
 */
@RunWith(AndroidJUnit4::class)
class ExplorerCrossPaneActionsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private val restores = ArrayList<() -> Unit>()

    // A directory of its own per test: the explorer caches listings by path.
    // zh-CN: 每个用例使用自己的目录: 文件管理器按路径缓存列表.
    private val fixtureRoot = File(HistoryPaths.DEFAULT_INTERNAL_STORAGE_ROOT, "mc-cross-test")
    private val fixture = File(fixtureRoot, UUID.randomUUID().toString().substring(0, 8))
    private val alpha = File(fixture, "alpha")
    private val bravo = File(fixture, "bravo")
    private val charlie = File(fixture, "charlie")

    private val copyToOther get() = context.getString(R.string.text_copy_to_other_pane)
    private val moveToOther get() = context.getString(R.string.text_move_to_other_pane)
    private val copyTo get() = context.getString(R.string.text_copy_to)
    private val moveTo get() = context.getString(R.string.text_move_to)
    private val delete get() = context.getString(R.string.text_delete)

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    @Before
    fun keepTheStoredStateAndMakeTheFixture() {
        assumeTrue("Popups and dialogs are found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        assumeTrue("The host needs all files access for the fixture in shared storage", hasAllFilesAccess())
        keep(ExplorerKeys.EXPLORER_DISPLAY_MODE)
        keep(ExplorerKeys.EXPLORER_PANES_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_PANES_LANDSCAPE)
        keep(ExplorerKeys.EXPLORER_RECENT_ITEMS)
        keep(MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE_STATE)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE)
        keep(MiscStateKeys.EXPLORER_VIEW_CURRENT)
        keep(MiscStateKeys.EXPLORER_VIEW_ROOT)
        keep(MiscStateKeys.EXPLORER_VIEW_HISTORY)
        keep(MiscStateKeys.EXPLORER_VIEW_PANES)
        keep(MiscStateKeys.SETUP_WIZARD_WELCOME_DONE)
        fixture.deleteRecursively()
        File(alpha, "sub").mkdirs()
        File(alpha, "sub/inner.js").writeText("// inner")
        repeat(FILES) { File(alpha, name(it)).writeText(content(it)) }
        bravo.mkdirs()
        File(bravo, "b-00.js").writeText("// b")
        charlie.mkdirs()
        File(charlie, "c-00.js").writeText("// c")
    }

    @After
    fun restoreTheStoredState() {
        restores.asReversed().forEach { it() }
        restores.clear()
        fixture.deleteRecursively()
        fixtureRoot.delete()
    }

    // ------------------------------------------------------------------------------------------------ cases

    @Test
    fun theToolbarLeadsWithTheCrossPaneActionsAndBothListsFollow() = withPanes(2) { page ->
        val (first, second) = page.open(alpha, bravo)

        // Two files selected: the buttons are the two cross-pane actions and "Delete"; "Copy to" and "Move to" are under
        // "More". zh-CN: 选中两个文件: 按钮为两个跨栏动作与 "删除"; "复制到" 与 "移动到" 在 "更多" 中.
        page.select(first, name(0), name(1))
        assertEquals(listOf(copyToOther, moveToOther, delete), page.buttons(first))
        val more = page.overflow(first)
        assertEquals("\"More\" starts with the former buttons: $more", listOf(copyTo, moveTo), more.take(2))
        assertFalse("\"More\" has no cross-pane action: $more", more.any { it == copyToOther || it == moveToOther })

        // "Copy to other pane": both files arrive, the sources stay and the selection ends.
        // zh-CN: "复制到另一栏": 两个文件都到达, 源文件保留, 多选结束.
        page.tapButton(first, copyToOther)
        page.awaitNames(second, name(0), name(1))
        assertEquals(content(0), File(bravo, name(0)).readText())
        assertEquals(content(1), File(bravo, name(1)).readText())
        page.awaitNames(first, name(0), name(1))
        page.await({ "The selection ended" }) { !first.isSelecting }

        // "Move to other pane": the file leaves the first list. zh-CN: "移动到另一栏": 文件离开第一栏.
        page.select(first, name(2))
        page.tapButton(first, moveToOther)
        page.awaitNames(second, name(2))
        page.awaitNoName(first, name(2))
        assertEquals(content(2), File(bravo, name(2)).readText())
        assertFalse(File(alpha, name(2)).exists())
        page.await({ "The selection ended" }) { !first.isSelecting }
    }

    @Test
    fun theMenusOfFilesAndFoldersHaveEachItemRightAfterItsCounterpart() = withPanes(2) { page ->
        val (first, second) = page.open(alpha, bravo)

        // A file: "Copy to other pane" from its menu. zh-CN: 文件: 从其菜单 "复制到另一栏".
        val fileMenu = page.rowMenu(first, name(0))
        assertAfter(fileMenu.titles, moveTo, moveToOther)
        assertAfter(fileMenu.titles, copyTo, copyToOther)
        page.pick(fileMenu, copyToOther)
        page.awaitNames(second, name(0))
        assertEquals(content(0), File(bravo, name(0)).readText())
        assertTrue("The source stays", File(alpha, name(0)).isFile)

        // A folder: "Move to other pane" from its menu, with its content. zh-CN: 文件夹: 从其菜单 "移动到另一栏", 连同内容.
        val folderMenu = page.rowMenu(first, "sub")
        assertAfter(folderMenu.titles, moveTo, moveToOther)
        assertAfter(folderMenu.titles, copyTo, copyToOther)
        page.pick(folderMenu, moveToOther)
        page.awaitNames(second, "sub")
        page.awaitNoName(first, "sub")
        assertEquals("// inner", File(bravo, "sub/inner.js").readText())
        assertFalse(File(alpha, "sub").exists())
    }

    @Test
    fun aSinglePaneOffersNeitherTheButtonsNorTheMenuItems() = withPanes(1) { page ->
        val (first) = page.open(alpha)

        listOf(name(0), "sub").forEach { row ->
            val menu = page.rowMenu(first, row)
            assertTrue("$row: the menu keeps \"Copy to\" and \"Move to\": ${menu.titles}", menu.titles.containsAll(listOf(copyTo, moveTo)))
            assertFalse("$row: no cross-pane item: ${menu.titles}", menu.titles.any { it == copyToOther || it == moveToOther })
            page.dismissPopups()
        }

        page.select(first, name(0))
        assertEquals(listOf(copyTo, moveTo, delete), page.buttons(first))
        val more = page.overflow(first)
        assertFalse("\"More\" has no cross-pane action: $more", more.any { it == copyToOther || it == moveToOther })
    }

    @Test
    fun aRestrictedTargetDimsTheButtonsATapSaysWhyAndTheyLightUpAgain() = withPanes(2) { page ->
        val (first, second) = page.open(alpha, bravo)
        val sample = File(context.filesDir, WorkspaceFileProvider.SAMPLE_PATH)
        page.main { second.setExplorer(sample.path, sample.path) }
        page.awaitDirectory(second, sample)
        val before = sample.list()!!.toSet()

        page.select(first, name(0))
        listOf(copyToOther, moveToOther).forEach { label ->
            page.await({ "$label is dimmed but can be tapped" }) { page.buttonOf(first, label).let { it.alpha < 0.5f && it.isEnabled } }
        }
        val reason = context.getString(R.string.text_explorer_cross_pane_unavailable, context.getString(ExplorerCrossPane.Restriction.SAMPLE.reasonRes))
        page.tapButton(first, copyToOther)
        page.awaitSnack(reason)
        assertEquals("Nothing reached the sample folder", before, sample.list()!!.toSet())
        assertTrue("The selection stays", page.main { first.isSelecting })

        // The other pane opens a directory that takes files: the buttons light up and work.
        // zh-CN: 另一栏打开可接收文件的目录: 按钮恢复并可用.
        page.main { second.setExplorer(fixture.path, bravo.path) }
        page.awaitDirectory(second, bravo)
        page.await({ "The buttons lit up again" }) { page.buttonOf(first, copyToOther).alpha == 1f && page.buttonOf(first, moveToOther).alpha == 1f }
        page.tapButton(first, copyToOther)
        page.awaitNames(second, name(0))
        assertEquals(content(0), File(bravo, name(0)).readText())
    }

    @Test
    fun threePanesLetTheUserPickTheTarget() = withPanes(3) { page ->
        assumeTrue("The page holds three panes (the tablet size)", page.main { page.container.maxPanes() } >= 3)
        val (first, second, third) = page.open(alpha, bravo, charlie)

        // The toolbar copies to the third pane. zh-CN: 工具栏复制到第三栏.
        page.select(first, name(0))
        page.tapButton(first, copyToOther)
        page.tap(page.awaitChoice(copyToOther, third, second))
        page.awaitNames(third, name(0))
        assertEquals(content(0), File(charlie, name(0)).readText())
        assertFalse("The second pane took nothing", File(bravo, name(0)).exists())
        page.awaitNames(first, name(0))

        // The menu of a file moves it to the second pane. zh-CN: 文件菜单把它移动到第二栏.
        page.await({ "The selection ended" }) { !first.isSelecting }
        page.pick(page.rowMenu(first, name(1)), moveToOther)
        page.tap(page.awaitChoice(moveToOther, second, third))
        page.awaitNames(second, name(1))
        page.awaitNoName(first, name(1))
        assertEquals(content(1), File(bravo, name(1)).readText())
        assertFalse(File(alpha, name(1)).exists())
        assertFalse("The third pane took nothing", File(charlie, name(1)).exists())
    }

    @Test
    fun theTransfersGoBetweenThePanesAsTheLayoutDirectionShowsThem() = withPanes(2) { page ->
        val expectRtl = InstrumentationRegistry.getArguments().getString("expectRtl")?.toBoolean() ?: false
        val (first, second) = page.open(alpha, bravo)
        val rtl = page.main { page.container.layoutDirection == View.LAYOUT_DIRECTION_RTL }
        assertEquals("The layout direction (-e expectRtl)", expectRtl, rtl)
        // Pane 1 at the start edge, the right one in a right-to-left page. zh-CN: 第 1 栏在起始边, 从右到左的页面中在右侧.
        val (firstRect, secondRect) = page.main { screenRect(first) to screenRect(second) }
        assertEquals("Pane 1 at the start edge: $firstRect, $secondRect", rtl, firstRect.left > secondRect.left)

        // The toolbar copies from the start pane to the end pane. zh-CN: 工具栏从起始栏复制到末尾栏.
        page.select(first, name(0))
        page.tapButton(first, copyToOther)
        page.awaitNames(second, name(0))
        assertEquals(content(0), File(bravo, name(0)).readText())
        page.await({ "The selection ended" }) { !first.isSelecting }

        // The menu of a file moves it back from the end pane to the start pane. zh-CN: 文件菜单把它从末尾栏移回起始栏.
        page.pick(page.rowMenu(second, "b-00.js"), moveToOther)
        page.awaitNames(first, "b-00.js")
        page.awaitNoName(second, "b-00.js")
        assertEquals("// b", File(alpha, "b-00.js").readText())
        assertFalse(File(bravo, "b-00.js").exists())
    }

    // ------------------------------------------------------------------------------------------------ checks

    private fun assertAfter(titles: List<String>, counterpart: String, item: String) {
        val index = titles.indexOf(counterpart)
        assertTrue("\"$counterpart\" in $titles", index >= 0)
        assertEquals("\"$item\" right after \"$counterpart\" (T56): $titles", item, titles.getOrNull(index + 1))
    }

    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    // ------------------------------------------------------------------------------------------------ page

    private fun withPanes(panes: Int, block: (Page) -> Unit) {
        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(MultiColumnMode.SPLIT)
        store.write(MultiColumnGroup.PANES, false, panes)
        store.write(MultiColumnGroup.PANES, true, panes)
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.main { page.activity.findViewById<ViewPager>(R.id.viewpager).setCurrentItem(page.activity.filesItemIndex, false) }
            page.await({ "The page has the window focus" }, 15_000L) { page.activity.window.decorView.hasWindowFocus() }
            try {
                block(page)
            } finally {
                page.dismissPopups()
            }
        }
    }

    /**
     * An open popup menu: its list and the titles of its items with their positions (a header would take a position).
     * zh-CN: 打开的弹出菜单: 其列表, 以及各项标题与所在位置 (标题栏也会占一个位置).
     */
    private class Popup(val root: View, val list: ListView, val entries: List<Pair<Int, String>>) {
        val titles: List<String> get() = entries.map { it.second }
    }

    private inner class Page(scenario: ActivityScenario<MainActivity>) {

        lateinit var activity: MainActivity
            private set

        init {
            scenario.onActivity { activity = it }
        }

        val container: MultiColumnPanes get() = activity.findViewById(R.id.explorer_panes)

        fun <T> main(block: () -> T): T {
            var result: Any? = null
            instrumentation.runOnMainSync { result = block() }
            @Suppress("UNCHECKED_CAST")
            return result as T
        }

        /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
        fun await(message: () -> String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            do {
                if (main { runCatching(condition).getOrDefault(false) }) return
                SystemClock.sleep(50L)
            } while (SystemClock.uptimeMillis() < deadline)
            assertTrue(main(message), main(condition))
        }

        fun open(vararg dirs: File): List<ExplorerView> {
            await({ "${dirs.size} pane(s), found ${panes().size}" }, 15_000L) { panes().size == dirs.size && !container.isLayoutRequested }
            val views = main { panes() }
            main { views.forEachIndexed { i, view -> view.setExplorer(fixture.absolutePath, dirs[i].absolutePath) } }
            views.forEachIndexed { i, view -> awaitDirectory(view, dirs[i]) }
            return views
        }

        fun awaitDirectory(view: ExplorerView, dir: File) = await({ "${view.paneIndex}: in ${path(view)}, not $dir" }, 15_000L) {
            path(view) == dir.absolutePath && !view.isRefreshing && !view.isDirectoryOperationsBlocked &&
                (view.explorerItemListView?.adapter?.itemCount ?: 0) > 0
        }

        fun awaitNames(view: ExplorerView, vararg expected: String) = await({ "${view.paneIndex}: ${expected.toList()} not in ${names(view)}" }) {
            !view.isRefreshing && names(view).containsAll(expected.toList())
        }

        fun awaitNoName(view: ExplorerView, name: String) = await({ "${view.paneIndex}: $name still in ${names(view)}" }) {
            !view.isRefreshing && name !in names(view)
        }

        // ---------------------------------------------------------------------------------------- selection toolbar

        /**
         * Selects the rows named [names] of [view] as a person does: a long press on the first, a tap on each other.
         * zh-CN: 像人一样选中 [view] 中名为 [names] 的行: 长按第一行, 再点按其余各行.
         */
        fun select(view: ExplorerView, vararg names: String) {
            longPress(nameView(view, names.first()))
            await({ "${view.paneIndex} selects" }) { view.isSelectionToolbarShown }
            names.drop(1).forEach { tap(nameView(view, it)) }
            val count = context.getString(R.string.text_selected_items, names.size)
            await({ "${view.paneIndex}: \"$count\", not \"${selectionCount(view)}\"" }) { selectionCount(view) == count }
        }

        private fun selectionCount(view: ExplorerView): String? =
            view.selectionToolbarView?.findViewById<TextView>(R.id.selection_count)?.text?.toString()

        /** The labels of the buttons of the toolbar, in order. zh-CN: 工具栏各按钮的文字, 按顺序. */
        fun buttons(view: ExplorerView): List<String> = main { actionButtons(view).map { it.contentDescription.toString() } }

        fun button(view: ExplorerView, label: String): View = main { buttonOf(view, label) }

        /** The button labeled [label] (main thread). zh-CN: 文字为 [label] 的按钮 (主线程). */
        fun buttonOf(view: ExplorerView, label: String): View = actionButtons(view).firstOrNull { it.contentDescription?.toString() == label }
            ?: error("No button $label in ${actionButtons(view).map { it.contentDescription }}")

        /**
         * Taps the button labeled [label] once no snackbar lies over it, as a person waits for it: the snackbars of the
         * page ("Operation completed", the reason of a dimmed button) cover the bottom of the screen, where the toolbar is.
         * zh-CN: 像人一样等按钮上方没有 snackbar 后点按文字为 [label] 的按钮: 页面的 snackbar ("操作完成", 按钮变暗的原因) 覆盖屏幕
         * 底部, 也就是工具栏所在的位置.
         */
        fun tapButton(view: ExplorerView, label: String) {
            await({ "A snackbar still lies over $label" }, 15_000L) {
                val button = screenRect(buttonOf(view, label))
                // The content of a snackbar fills it. zh-CN: snackbar 的内容布满整个 snackbar.
                descendants(activity.window.decorView).none { it.id == com.google.android.material.R.id.snackbar_text && it.isShown && Rect.intersects(screenRect(it.parent as View), button) }
            }
            tap(button(view, label))
        }

        private fun actionButtons(view: ExplorerView): List<View> {
            val actions = view.selectionToolbarView!!.findViewById<ViewGroup>(R.id.selection_actions)
            return (0 until actions.childCount).map(actions::getChildAt)
                .filter { it.id != R.id.selection_close && it.id != R.id.selection_more && it.isShown && it.contentDescription != null }
        }

        /** Opens "More" of the toolbar and returns its titles, the popup closed again. zh-CN: 打开工具栏的 "更多", 返回各项标题后关闭. */
        fun overflow(view: ExplorerView): List<String> {
            val more = main { view.selectionToolbarView!!.findViewById<View>(R.id.selection_more) }
            val popup = openPopup("\"More\" of the toolbar") { main { assertTrue(more.isShown); more.performClick() } }
            dismissPopups()
            return popup.titles
        }

        // ---------------------------------------------------------------------------------------- row menus

        /** Opens the menu of the row named [name] of [view] through its "More" button. zh-CN: 通过行的 "更多" 按钮打开该行的菜单. */
        fun rowMenu(view: ExplorerView, name: String): Popup {
            val label = nameView(view, name)
            val more = main {
                var row: View? = label
                var found: View? = null
                while (row != null && row !== view && found == null) {
                    found = row.findViewById<View>(R.id.more)?.takeIf { it.isShown && it.width > 0 }
                    row = row.parent as? View
                }
                found ?: error("${view.paneIndex}: the row $name has no \"More\" button")
            }
            return openPopup("The menu of $name") { tap(more) }
        }

        /** Picks the item titled [title] of [popup]. zh-CN: 点选 [popup] 中标题为 [title] 的项. */
        fun pick(popup: Popup, title: String) = main {
            val position = popup.entries.firstOrNull { it.second == title }?.first
            assertTrue("\"$title\" in ${popup.titles}", position != null)
            val list = popup.list
            list.performItemClick(list.getChildAt(position!! - list.firstVisiblePosition), position, list.getItemIdAtPosition(position))
        }

        private fun openPopup(what: String, open: () -> Unit): Popup {
            val before = main { windowRoots() }
            open()
            var found: Popup? = null
            await({ "$what opened" }) {
                found = windowRoots().filter { it !in before }.firstNotNullOfOrNull { root ->
                    descendants(root).filterIsInstance<ListView>().firstOrNull { it.isShown && it.adapter != null && it.adapter.count > 0 }?.let { list ->
                        Popup(root, list, (0 until list.adapter.count).mapNotNull { position ->
                            (list.adapter.getItem(position) as? MenuItem)?.title?.toString()?.let { position to it }
                        })
                    }
                }
                found?.titles?.isNotEmpty() == true
            }
            return found!!
        }

        /**
         * Back until no popup is left, each back waiting for its popup to go (a back during the exit animation would reach
         * the activity). zh-CN: 连续返回直到没有弹出菜单, 每次都等对应的弹出菜单消失 (退出动画期间的返回会传到 Activity).
         */
        fun dismissPopups() {
            repeat(4) {
                val open = main { popupCount() }
                if (open == 0) return
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                val deadline = SystemClock.uptimeMillis() + 2_000L
                while (SystemClock.uptimeMillis() < deadline && main { popupCount() } >= open) SystemClock.sleep(50L)
            }
        }

        // Only popup menus count: a back with nothing of the kind open would reach the page.
        // zh-CN: 只计弹出菜单: 没有弹出菜单时按返回会传到页面.
        private fun popupCount(): Int = windowRoots().count { root -> root !== activity.window.decorView && descendants(root).any { it is ListView } }

        // ---------------------------------------------------------------------------------------- dialogs and snackbars

        /**
         * The row of [pick] in the list of targets titled [title], which offers [pick] and [other] with their directories.
         * zh-CN: 标题为 [title] 的目标列表中 [pick] 的那一行; 列表列出 [pick] 与 [other] 及其目录.
         */
        fun awaitChoice(title: String, pick: ExplorerView, other: ExplorerView): View {
            fun label(view: ExplorerView) = context.getString(R.string.text_explorer_pane_number, view.paneIndex + 1) + "\n" + path(view)
            var row: View? = null
            await({ "A list \"$title\" with ${label(pick)} and ${label(other)}" }, 15_000L) {
                val root = windowRoots().firstOrNull { root ->
                    root !== activity.window.decorView && descendants(root).any { it.id == id("md_title") && it.isShown && (it as TextView).text.toString() == title }
                } ?: return@await false
                val texts = descendants(root).filterIsInstance<TextView>().filter { it.isShown }
                row = texts.firstOrNull { it.text.toString() == label(pick) }
                row != null && texts.any { it.text.toString() == label(other) }
            }
            return row!!
        }

        fun awaitSnack(text: String) = await({ "No snackbar \"$text\"" }, 30_000L) { snack()?.text?.toString() == text }

        private fun snack(): TextView? =
            descendants(activity.window.decorView).firstOrNull { it.id == com.google.android.material.R.id.snackbar_text && it.isShown } as TextView?

        // ---------------------------------------------------------------------------------------- touches

        /** The name of the row named [name] of [view], scrolled into sight. zh-CN: [view] 中名为 [name] 的行的名称, 已滚动到可见处. */
        fun nameView(view: ExplorerView, name: String): View {
            var found: TextView? = null
            var shown: List<String?> = emptyList()
            await({ "${view.paneIndex}: no row $name in $shown" }) {
                val list = view.explorerItemListView!!
                val labels = (0 until list.childCount).mapNotNull { list.getChildAt(it).findViewById<TextView>(R.id.name) }
                shown = labels.map { it.text?.toString() }
                found = labels.firstOrNull { it.text?.toString()?.removeSuffix(".js") == name.removeSuffix(".js") }
                // The rows of the fixture are near the top. zh-CN: 夹具的行都在顶部附近.
                if (found == null) list.scrollToPosition(0)
                found?.let { it.isShown && screenRect(it).height() == it.height } == true && !list.isLayoutRequested
            }
            return found!!
        }

        fun tap(target: View) {
            val point = main { center(target) }
            val down = SystemClock.uptimeMillis()
            inject(event(down, down, MotionEvent.ACTION_DOWN, point))
            SystemClock.sleep(40L)
            inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point))
            instrumentation.waitForIdleSync()
        }

        fun longPress(target: View) {
            val point = main { center(target) }
            val down = SystemClock.uptimeMillis()
            inject(event(down, down, MotionEvent.ACTION_DOWN, point))
            SystemClock.sleep(ViewConfiguration.getLongPressTimeout() * 2L)
            inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point))
            instrumentation.waitForIdleSync()
        }

        private fun windowRoots(): List<View> = WindowInspector.getGlobalWindowViews().filter { it.isShown }

        private fun panes(): List<ExplorerView> = container.panes.filterIsInstance<ExplorerView>()
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private fun path(view: ExplorerView): String? = view.currentPageState.page?.path

    private fun names(view: ExplorerView): List<String> {
        val manager = view.explorerItemManager
        return (0 until manager.groupCount()).map { manager.getDirItem(it).name } + (0 until manager.itemCount()).map { manager.getFileItem(it).name }
    }

    private fun id(name: String): Int = context.resources.getIdentifier(name, "id", context.packageName)

    private fun descendants(root: View): List<View> = buildList {
        fun collect(view: View) {
            add(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i))
        }
        collect(root)
    }

    private fun screenRect(view: View): Rect {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    private fun center(view: View): PointF = screenRect(view).let { PointF(it.exactCenterX(), it.exactCenterY()) }

    private fun event(down: Long, time: Long, action: Int, point: PointF): MotionEvent {
        val properties = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { x = point.x; y = point.y; pressure = 1f; size = 1f })
        return MotionEvent.obtain(down, time, action, 1, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
    }

    private fun inject(event: MotionEvent) {
        try {
            assertTrue("Touch injection failed: $event", instrumentation.uiAutomation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
    }

    private companion object {
        const val FILES = 4

        fun name(index: Int) = "a-%02d.js".format(Locale.ROOT, index)

        fun content(index: Int) = "// alpha $index"
    }
}
