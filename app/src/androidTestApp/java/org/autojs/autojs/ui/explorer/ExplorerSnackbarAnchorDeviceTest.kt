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
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.ListView
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import com.google.android.material.snackbar.Snackbar
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.model.explorer.WorkspaceFileProvider
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.storage.history.HistoryPaths
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.SnackbarUtils.coverNavigationBar
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * The snackbars of the file page and the multi-select toolbar (docs/multi-column/ROADMAP.md P9.1, appendix A Q7 (a),
 * T63 - T65): while the toolbar shows, a snackbar of the page shows above it and the toolbar takes taps; a snackbar shown
 * before the toolbar moves above it once the toolbar is in place; while the toolbar goes a snackbar stays where it is and
 * goes back to the bottom once it has gone; without a toolbar a snackbar of the page shows where a snackbar of the home
 * page does, as before. The snackbars of the home page (T64), the welcome prompt of new data among them, do the same. One
 * pane in "Tiled" mode and two panes in "Split" mode, with the snackbars the page really shows: "Operation completed" of a
 * copy and the reason of a dimmed cross-pane button; the moves are checked with snackbars that stay until the test
 * dismisses them.
 *
 * The fixture lies in shared storage, so the host needs all files access (tools/multi-column/device_matrix_check.py grants
 * it); without it the cases are skipped. Run at the phone, tablet and narrow sizes, and once with the app locale set to
 * Arabic (device_matrix_check.py --rtl).
 *
 * zh-CN: 文件页的 snackbar 与多选工具栏 (docs/multi-column/ROADMAP.md P9.1, 附录 A Q7 (a), T63 - T65): 工具栏显示期间, 页面的
 * snackbar 显示在其上方, 工具栏照常响应点按; 先于工具栏显示的 snackbar 在工具栏到位后移到其上方; 工具栏收起期间 snackbar 留在原处,
 * 收起后回到底部; 没有工具栏时页面的 snackbar 与主页的 snackbar 位置相同, 与以前一样. 主页的 snackbar (T64, 包括新数据的欢迎提示)
 * 同样如此. 覆盖 "平铺" 一栏与 "分栏" 两栏, 使用页面真实显示的 snackbar: 复制完成时的 "操作完成" 与跨栏按钮变暗时的原因; 移动位置用
 * 测试自己关闭的常驻 snackbar 核对.
 *
 * 夹具位于共享存储, 宿主需要所有文件访问权限 (由 tools/multi-column/device_matrix_check.py 授予); 没有该权限时跳过各用例. 在手机,
 * 平板, 窄屏三种尺寸下运行, 并在应用语言设为阿拉伯语时运行一次 (device_matrix_check.py --rtl).
 */
@RunWith(AndroidJUnit4::class)
class ExplorerSnackbarAnchorDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private val restores = ArrayList<() -> Unit>()

    // A directory of its own per test: the explorer caches listings by path.
    // zh-CN: 每个用例使用自己的目录: 文件管理器按路径缓存列表.
    private val fixtureRoot = File(HistoryPaths.DEFAULT_INTERNAL_STORAGE_ROOT, "mc-snack-test")
    private val fixture = File(fixtureRoot, UUID.randomUUID().toString().substring(0, 8))
    private val alpha = File(fixture, "alpha")
    private val bravo = File(fixture, "bravo")

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    @Before
    fun keepTheStoredStateAndMakeTheFixture() {
        assumeTrue("Popups are found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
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
        alpha.mkdirs()
        repeat(FILES) { File(alpha, name(it)).writeText("// alpha $it") }
        bravo.mkdirs()
        File(bravo, "b-00.js").writeText("// b")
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
    fun onePaneACopyCompletedWhileSelectingShowsAboveTheToolbarWhichTakesTaps() = withPage(MultiColumnMode.TILED, 1) { page ->
        val (first) = page.open(alpha)
        page.select(first, name(0))
        page.awaitToolbarInPlace(first)

        // A copy ends while the user selects: "Operation completed" of ScriptOperations. zh-CN: 选择期间一次复制结束: ScriptOperations 的 "操作完成".
        page.main { ScriptOperations(context, first, first.currentPage).copyTo(ScriptFile(File(alpha, name(1))), bravo).subscribe({}, {}) }
        val completed = context.getString(R.string.text_operation_completed)
        page.awaitSnackSettled(completed)
        page.assertAbove(completed, first)
        page.assertToolbarTakesATap(first, completed)
    }

    @Test
    fun onePaneASnackbarShownFirstMovesAboveTheToolbarAndGoesBackOnceItHasGone() = withPage(MultiColumnMode.TILED, 1) { page ->
        val (first) = page.open(alpha)

        // Without a toolbar: where a snackbar of the home page shows. zh-CN: 没有工具栏: 与主页的 snackbar 位置相同.
        val home = page.homeSnackBottom()
        val bar = page.show(first, "mc-snack-1")
        page.awaitSnackSettled("mc-snack-1")
        val before = page.main { page.snackRect("mc-snack-1") }
        assertTrue("Without a toolbar the snackbar of the page shows at the bottom of the home page ($home): $before", abs(before.bottom - home) <= 1)

        // The toolbar comes: the snackbar moves above it. zh-CN: 工具栏出现: snackbar 移到其上方.
        page.select(first, name(0))
        page.awaitToolbarInPlace(first)
        page.awaitAbove("mc-snack-1", first)
        page.assertToolbarTakesATap(first, "mc-snack-1")

        // The toolbar goes: the snackbar goes back to the bottom (T65). zh-CN: 工具栏收起: snackbar 回到底部 (T65).
        page.exitSelection(first)
        page.awaitAt("mc-snack-1", before)
        page.main { bar.dismiss() }
    }

    @Test
    fun theSnackbarsOfTheHomePageShowAboveTheToolbarAndGoBackDownOnceItHasGone() = withPage(MultiColumnMode.TILED, 1) { page ->
        val (first) = page.open(alpha)
        val home = page.main { page.activity.findViewById<View>(R.id.viewpager).parent as View }

        // A snackbar of the home page that reaches under the navigation bar, as the welcome prompt and the reminders of the
        // home page do: at the bottom first. zh-CN: 一条延伸到导航栏下方的主页 snackbar, 与欢迎提示及主页的提醒一样: 先在底部.
        val bar = page.main { ViewUtils.anchorSnackbar(Snackbar.make(home, "mc-home-1", Snackbar.LENGTH_INDEFINITE).coverNavigationBar(), home).also { it.show() } }
        page.awaitSnackSettled("mc-home-1")
        val bottom = page.main { page.snackRect("mc-home-1") }
        val navigationBar = page.main { page.navigationBarBottom() }

        // The toolbar comes: it moves above it, without the room it kept for the navigation bar (T64).
        // zh-CN: 工具栏出现: 它移到工具栏之上, 不再为导航栏留出空间 (T64).
        page.select(first, name(0))
        page.awaitToolbarInPlace(first)
        page.awaitAbove("mc-home-1", first)
        val raised = page.main { page.snackRect("mc-home-1") }
        assertTrue("Above the toolbar the snackbar leaves out the $navigationBar px it kept for the navigation bar: $bottom, then $raised",
            abs(raised.height() - (bottom.height() - navigationBar)) <= 1)
        page.assertToolbarTakesATap(first, "mc-home-1")

        // A snackbar of the home page shown while selecting (WizardUi.showSnack, as "All installed"): above the toolbar.
        // zh-CN: 选择期间显示的主页 snackbar (WizardUi.showSnack, 如 "已全部安装"): 位于工具栏之上.
        page.main { bar.dismiss() }
        page.await({ "The snackbar mc-home-1 went" }) { page.snackLayout("mc-home-1") == null }
        page.main { WizardUi.showSnack(page.activity, "mc-home-2") }
        page.awaitSnackSettled("mc-home-2")
        page.assertAbove("mc-home-2", first)

        // The toolbar goes: back to the bottom, where it reaches under the navigation bar again (T65).
        // zh-CN: 工具栏收起: 回到底部, 再次延伸到导航栏下方 (T65).
        val again = page.main { ViewUtils.anchorSnackbar(Snackbar.make(home, "mc-home-3", Snackbar.LENGTH_INDEFINITE).coverNavigationBar(), home).also { it.show() } }
        page.awaitAbove("mc-home-3", first)
        page.exitSelection(first)
        page.awaitAt("mc-home-3", bottom)
        page.main { again.dismiss() }
    }

    @Test
    fun theWelcomePromptOfNewDataMovesAboveTheToolbarAndBack() = withPage(MultiColumnMode.TILED, 1, welcome = true) { page ->
        val (first) = page.open(alpha)
        val welcome = context.getString(R.string.text_welcome_to_app, context.getString(R.string.app_name))
        page.awaitSnackSettled(welcome, WELCOME_TIMEOUT_MS)
        val bottom = page.main { page.snackRect(welcome) }

        page.select(first, name(0))
        page.awaitToolbarInPlace(first)
        page.awaitAbove(welcome, first)
        page.assertToolbarTakesATap(first, welcome)
        page.exitSelection(first)
        page.awaitAt(welcome, bottom)
        // "Close" answers it, as a person does (the stored state is put back after the test).
        // zh-CN: 点 "关闭" 作答, 与人的操作相同 (测试结束后恢复已保存的状态).
        page.tap(page.main { page.snackLayout(welcome)!!.findViewById(R.id.snackbar_action_two) })
        page.await({ "The welcome prompt went" }) { page.snackLayout(welcome) == null }
    }

    @Test
    fun twoPanesTheReasonOfADimmedButtonShowsAboveTheToolbarWhichTakesTaps() = withPage(MultiColumnMode.SPLIT, 2) { page ->
        val (first, second) = page.open(alpha, bravo)
        val sample = File(context.filesDir, WorkspaceFileProvider.SAMPLE_PATH)
        page.main { second.setExplorer(sample.path, sample.path) }
        page.awaitDirectory(second, sample)

        page.select(first, name(0))
        page.awaitToolbarInPlace(first)
        val copyToOther = context.getString(R.string.text_copy_to_other_pane)
        page.await({ "$copyToOther is dimmed" }) { page.buttonOf(first, copyToOther).alpha < 0.5f }
        val reason = context.getString(R.string.text_explorer_cross_pane_unavailable, context.getString(ExplorerCrossPane.Restriction.SAMPLE.reasonRes))
        page.tap(page.main { page.buttonOf(first, copyToOther) })
        page.awaitSnackSettled(reason)
        page.assertAbove(reason, first)
        page.assertToolbarTakesATap(first, reason)
    }

    @Test
    fun twoPanesTheSnackbarsOfBothPanesStayAboveTheToolbarThatSpansThePage() = withPage(MultiColumnMode.SPLIT, 2) { page ->
        val (first, second) = page.open(alpha, bravo)

        // "Copy to other pane" ends the selection with "Operation completed"; a new selection moves it up.
        // zh-CN: "复制到另一栏" 结束多选并显示 "操作完成"; 新的多选使其上移.
        page.select(first, name(0))
        page.awaitToolbarInPlace(first)
        val copyToOther = context.getString(R.string.text_copy_to_other_pane)
        page.await({ "$copyToOther is lit" }) { page.buttonOf(first, copyToOther).alpha == 1f }
        page.tap(page.main { page.buttonOf(first, copyToOther) })
        page.await({ "The copy arrived" }) { File(bravo, name(0)).isFile && !first.isSelecting }

        // The pane without the toolbar: its snackbar shows above the toolbar of the other pane, which spans the page (T31).
        // zh-CN: 没有工具栏的一栏: 其 snackbar 显示在横跨整页的另一栏工具栏之上 (T31).
        val bar = page.show(second, "mc-snack-2")
        page.awaitSnackSettled("mc-snack-2")
        page.select(first, name(1))
        page.awaitToolbarInPlace(first)
        page.awaitAbove("mc-snack-2", first)
        page.assertToolbarTakesATap(first, "mc-snack-2")
        page.main { bar.dismiss() }
    }

    // ------------------------------------------------------------------------------------------------ page

    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    private fun withPage(mode: MultiColumnMode, panes: Int, welcome: Boolean = false, block: (Page) -> Unit) {
        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(mode)
        store.write(MultiColumnGroup.PANES, false, panes)
        store.write(MultiColumnGroup.PANES, true, panes)
        // The welcome prompt of new data shows only where a case asks for it. zh-CN: 新数据的欢迎提示只在用例需要时显示.
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(!welcome, commit = true)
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
                SystemClock.sleep(30L)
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

        fun awaitDirectory(view: ExplorerView, dir: File) = await({ "${view.paneIndex}: in ${view.currentPageState.page?.path}, not $dir" }, 15_000L) {
            view.currentPageState.page?.path == dir.absolutePath && !view.isRefreshing && !view.isDirectoryOperationsBlocked &&
                (view.explorerItemListView?.adapter?.itemCount ?: 0) > 0
        }

        /** A long press on the first row named [name], as a person starts a selection. zh-CN: 像人一样长按名为 [name] 的行开始多选. */
        fun select(view: ExplorerView, name: String) {
            longPress(nameView(view, name))
            await({ "${view.paneIndex} selects" }) { view.isSelecting && view.isSelectionToolbarShown }
        }

        fun awaitToolbarInPlace(view: ExplorerView) = await({ "The toolbar of ${view.paneIndex} is in place" }) {
            val toolbar = view.selectionToolbarView!!
            toolbar.isShown && toolbar.translationY == 0f && toolbar.height > 0 && !toolbar.isLayoutRequested
        }

        /** Shows a snackbar on [view] the way the page does, until dismissed. zh-CN: 像页面那样在 [view] 上显示 snackbar, 直到关闭. */
        fun show(view: ExplorerView, text: String): Snackbar = main {
            ViewUtils.anchorSnackbar(Snackbar.make(view, text, Snackbar.LENGTH_INDEFINITE), view).also { it.show() }
        }

        /** The bottom of a snackbar of the home page (on the activity, no anchor). zh-CN: 主页 snackbar (在 Activity 上, 无锚点) 的底边. */
        fun homeSnackBottom(): Int {
            val text = "mc-snack-home"
            val bar = main { Snackbar.make(activity.findViewById<View>(R.id.viewpager).parent as View, text, Snackbar.LENGTH_INDEFINITE).also { it.show() } }
            awaitSnackSettled(text)
            val bottom = main { snackRect(text).bottom }
            main { bar.dismiss() }
            await({ "The snackbar $text went" }) { snackLayout(text) == null }
            return bottom
        }

        /** The snackbar showing [text]: in place, no longer moving. zh-CN: 显示 [text] 的 snackbar: 已到位, 不再移动. */
        fun awaitSnackSettled(text: String, timeoutMs: Long = 15_000L) {
            var last: Rect? = null
            await({ "No settled snackbar \"$text\" (last at $last)" }, timeoutMs) {
                val layout = snackLayout(text) ?: return@await false
                val rect = screenRect(layout)
                val settled = layout.translationY == 0f && !layout.isLayoutRequested && rect == last
                last = rect
                settled
            }
        }

        fun awaitAbove(text: String, view: ExplorerView) = await({ "\"$text\" at ${snackLayout(text)?.let(::screenRect)}, the toolbar at ${screenRect(view.selectionToolbarView!!)}" }) {
            val layout = snackLayout(text) ?: return@await false
            layout.translationY == 0f && !layout.isLayoutRequested && screenRect(layout).bottom <= screenRect(view.selectionToolbarView!!).top + 1
        }

        /** The snackbar showing [text] settles at [rect] again. zh-CN: 显示 [text] 的 snackbar 再次停在 [rect]. */
        fun awaitAt(text: String, rect: Rect) = await({ "\"$text\" at ${snackLayout(text)?.let(::screenRect)}, not back at $rect" }) {
            val layout = snackLayout(text) ?: return@await false
            val now = screenRect(layout)
            layout.translationY == 0f && !layout.isLayoutRequested && abs(now.top - rect.top) <= 1 && abs(now.bottom - rect.bottom) <= 1
        }

        /** "Exit" of the toolbar, and the toolbar gone. zh-CN: 点按工具栏的 "退出", 工具栏收起. */
        fun exitSelection(view: ExplorerView) {
            tap(main { view.selectionToolbarView!!.findViewById(R.id.selection_close) })
            await({ "The selection of ${view.paneIndex} ended" }) { !view.isSelecting && !view.isSelectionToolbarShown && !view.selectionToolbarView!!.isShown }
        }

        /** The height of the navigation bar at the bottom of the window. zh-CN: 窗口底部导航栏的高度. */
        fun navigationBarBottom(): Int =
            ViewCompat.getRootWindowInsets(activity.window.decorView)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0

        fun assertAbove(text: String, view: ExplorerView) = main {
            val snack = snackRect(text)
            val toolbar = screenRect(view.selectionToolbarView!!)
            assertTrue("The bottom of \"$text\" ($snack) is not below the top of the toolbar ($toolbar)", snack.bottom <= toolbar.top + 1)
        }

        /**
         * While the snackbar showing [text] is there, a tap on "More" of the toolbar opens its popup.
         * zh-CN: 显示 [text] 的 snackbar 仍在时, 点按工具栏的 "更多" 打开其弹出菜单.
         */
        fun assertToolbarTakesATap(view: ExplorerView, text: String) {
            val more = main { view.selectionToolbarView!!.findViewById<View>(R.id.selection_more) }
            assertTrue("\"More\" shows", main { more.isShown })
            assertTrue("The snackbar \"$text\" still shows", main { snackLayout(text) != null })
            val before = main { windowRoots() }
            tap(more)
            await({ "A tap on \"More\" of the toolbar opened its popup" }) {
                windowRoots().filter { it !in before }.any { root -> descendants(root).any { it is ListView && it.isShown } }
            }
            dismissPopups()
        }

        fun snackRect(text: String): Rect = screenRect(snackLayout(text) ?: error("No snackbar \"$text\""))

        // The snackbar: the child of its parent (the coordinator of the home page) that holds a text starting with [text]
        // (the welcome prompt can add a line). zh-CN: snackbar: 其父布局 (主页的 coordinator) 中包含以 [text] 开头的文字的子视图
        // (欢迎提示可能多一行).
        fun snackLayout(text: String): View? {
            val label = descendants(activity.window.decorView).firstOrNull {
                it.id == com.google.android.material.R.id.snackbar_text && it.isShown && (it as TextView).text.toString().startsWith(text)
            } ?: return null
            var current: View = label
            while (true) {
                val parent = current.parent as? ViewGroup ?: return null
                if (parent is CoordinatorLayout || parent.id == android.R.id.content) return current
                current = parent
            }
        }

        fun buttonOf(view: ExplorerView, label: String): View {
            val actions = view.selectionToolbarView!!.findViewById<ViewGroup>(R.id.selection_actions)
            return (0 until actions.childCount).map(actions::getChildAt).firstOrNull { it.isShown && it.contentDescription?.toString() == label }
                ?: error("No button $label")
        }

        /** Back until no popup is left. zh-CN: 连续返回直到没有弹出菜单. */
        fun dismissPopups() {
            repeat(4) {
                val open = main { popupCount() }
                if (open == 0) return
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                val deadline = SystemClock.uptimeMillis() + 2_000L
                while (SystemClock.uptimeMillis() < deadline && main { popupCount() } >= open) SystemClock.sleep(50L)
            }
        }

        private fun popupCount(): Int = windowRoots().count { root -> root !== activity.window.decorView && descendants(root).any { it is ListView } }

        /** The name of the row named [name] of [view], scrolled into sight. zh-CN: [view] 中名为 [name] 的行的名称, 已滚动到可见处. */
        fun nameView(view: ExplorerView, name: String): View {
            var found: TextView? = null
            await({ "${view.paneIndex}: no row $name" }) {
                val list = view.explorerItemListView!!
                val labels = (0 until list.childCount).mapNotNull { list.getChildAt(it).findViewById<TextView>(R.id.name) }
                found = labels.firstOrNull { it.text?.toString()?.removeSuffix(".js") == name.removeSuffix(".js") }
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
        const val FILES = 3

        // The welcome prompt waits for the scan of companion packs. zh-CN: 欢迎提示要等伴生包扫描结束.
        const val WELCOME_TIMEOUT_MS = 60_000L

        fun name(index: Int) = "a-%02d.js".format(Locale.ROOT, index)
    }
}
