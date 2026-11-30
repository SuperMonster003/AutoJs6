package org.autojs.autojs.ui.explorer

import android.Manifest
import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.main.FloatingActionMenu
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.scripts.ExplorerFragment
import org.autojs.autojs.ui.settings.ExplorerPaneStartDirectoryPreference
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The panes of the main file page (docs/multi-column/ROADMAP.md P5.2, T11 / T12, T29 - T32), driven on the real page
 * with injected touches and keys: two panes keep their own directory, history and scroll; the floating button and the
 * back key act on the active pane, the one last touched, whose path row is marked; the directories of the panes come
 * back after the page is recreated; a pane whose directory cannot be listed leaves the other working; one pane selects
 * at a time, its toolbar spanning the page and the navigation bar colored and restored once; a pinch changes the panes
 * in "Split" and the columns per pane in "Split + tiled" (T8, Q1 (a)); a pane the settings remove is forgotten and one
 * they add opens the directory of the active pane (T29 / T30); a pane that gets narrower keeps its current directory in
 * sight in its path row (T61); the panes follow the layout direction. After a cold start
 * panes 2 and up open the directory "Start directory of panes 2 and up" names (P5.4, appendix A Q2): the working
 * directory, the last directory of each pane or its custom directory, the working directory for a pane without a usable
 * one, while a recreated page keeps its panes; its dialog shows the rows of the panes for custom directories and stores
 * on "OK" only. The checks of pane 3 need a page of three panes (the tablet size). Run once more with the app locale set
 * to Arabic and `-e expectRtl true` for a right-to-left page.
 *
 * zh-CN: 主界面文件页的分栏 (docs/multi-column/ROADMAP.md P5.2, T11 / T12, T29 - T32), 在真实页面上以注入的触摸与按键驱动: 两栏各自
 * 保留目录, 历史与滚动位置; 悬浮按钮与返回键作用于活动栏 (最后触摸的栏), 其路径行带标记; 页面重建后各栏回到原来的目录; 一栏的目录
 * 无法列出时另一栏照常使用; 同一时间只有一栏多选, 工具栏横跨整页, 导航栏只着色一次并还原一次; 缩放在 "分栏" 下改变栏数, 在
 * "分栏 + 平铺" 下改变每栏列数 (T8, Q1 (a)); 设置移除的栏被丢弃, 设置增加的栏打开活动栏的目录 (T29 / T30); 变窄的栏的路径行仍显示当前目录 (T61); 栏序跟随布局方向.
 * 冷启动后第 2 栏起各栏打开 "第 2 栏起的启动目录" 指定的目录 (P5.4, 附录 A Q2): 工作目录, 各栏上次的目录或其自定义目录, 没有可用
 * 目录的栏打开工作目录, 而页面重建时各栏保持原样; 其对话框在自定义目录时显示各栏的行, 且只在 "确定" 时写入. 第 3 栏的核对需要能容纳
 * 三栏的页面 (平板尺寸). 应用语言设为阿拉伯语并加 `-e expectRtl true` 再运行一次, 核对从右到左的页面.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerPanesDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val density: Float get() = context.resources.displayMetrics.density

    private val restores = ArrayList<() -> Unit>()

    private val fixture = File(context.filesDir, "mc-panes")
    private val dirA = File(fixture, "alpha")
    private val dirB = File(fixture, "bravo")
    private val work = File(fixture, "work")

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    @Before
    fun keepTheStoredStateAndMakeTheFixture() {
        keep(ExplorerKeys.EXPLORER_DISPLAY_MODE)
        keep(ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE)
        keep(ExplorerKeys.EXPLORER_PANES_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_PANES_LANDSCAPE)
        keep(ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT)
        keep(ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE)
        keep(ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION)
        ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION.remove()
        keep(ExplorerKeys.EXPLORER_RECENT_ITEMS)
        keep(ExplorerKeys.WORKING_DIRECTORY)
        keep(ExplorerKeys.EXPLORER_PANE_START_DIRECTORY)
        keep(ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES)
        keep(MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE_STATE)
        keep(MiscStateKeys.EXPLORER_VIEW_PAGE)
        keep(MiscStateKeys.EXPLORER_VIEW_CURRENT)
        keep(MiscStateKeys.EXPLORER_VIEW_ROOT)
        keep(MiscStateKeys.EXPLORER_VIEW_HISTORY)
        keep(MiscStateKeys.EXPLORER_VIEW_PANES)
        keep(MiscStateKeys.SETUP_WIZARD_WELCOME_DONE)
        fixture.deleteRecursively()
        listOf(dirA to "a", dirB to "b", work to "w").forEach { (dir, prefix) ->
            File(dir, "sub").mkdirs()
            File(dir, "sub/inner-$prefix.js").writeText("// inner")
            repeat(FILES) { File(dir, "$prefix-%02d.js".format(Locale.ROOT, it)).writeText("// $it") }
        }
    }

    @After
    fun restoreTheStoredState() {
        restores.asReversed().forEach { it() }
        restores.clear()
        fixture.deleteRecursively()
    }

    // ------------------------------------------------------------------------------------------------ cases

    @Test
    fun twoPanesKeepTheirOwnDirectoriesAndTheActivePaneTakesTheFabAndTheBackKey() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        val (first, second) = page.open(dirA, dirB)

        // Side by side, the panes make up the container (the divider takes no width, T33). zh-CN: 并排, 各栏宽度之和等于容器宽度 (分隔线不占宽度, T33).
        page.main {
            val container = page.container
            val sum = first.width + second.width
            assertTrue("The panes fill the container: $sum of ${container.width}", abs(sum - container.width) <= 1)
            assertTrue("Both panes show", first.isShown && second.isShown)
        }

        // Each pane scrolls alone. zh-CN: 各栏独立滚动.
        page.main { first.explorerItemListView!!.scrollToPosition(FILES - 1) }
        page.await({ "The first pane scrolled" }) { firstVisible(first) > 0 }
        page.main { assertEquals("The second pane did not scroll", 0, firstVisible(second)) }

        // A real tap enters a directory in the second pane and makes it active; the first pane stays.
        // zh-CN: 真实点击使第二栏进入子目录并成为活动栏; 第一栏不变.
        page.tap(page.row(second, "sub"))
        page.awaitDirectory(second, File(dirB, "sub"))
        page.main {
            assertEquals(dirA.absolutePath, path(first))
            assertSame("The tapped pane is active", second, page.active)
            assertTrue("The active pane is marked", second.isActivePaneMarked)
            assertFalse("The other pane is not", first.isActivePaneMarked)
            assertNotNull("The path row of the active pane has the mark", second.findViewById<View>(R.id.explorer_path_row).background)
            assertEquals("The path row of the other pane has none", null, first.findViewById<View>(R.id.explorer_path_row).background)
        }

        // The floating button creates in the directory of the active pane. zh-CN: 悬浮按钮在活动栏的目录中新建.
        page.createFolder("made-in-active")
        assertTrue("Created in the active pane", File(dirB, "sub/made-in-active").isDirectory)
        assertFalse("Not in the other pane", File(dirA, "made-in-active").exists())

        // The back key goes back in the active pane only. zh-CN: 返回键只让活动栏后退.
        page.back()
        page.awaitDirectory(second, dirB)
        page.main { assertEquals(dirA.absolutePath, path(first)) }

        page.tap(page.row(first, "sub"))
        page.awaitDirectory(first, File(dirA, "sub"))
        page.main { assertSame(first, page.active) }
        page.back()
        page.awaitDirectory(first, dirA)
        page.main { assertEquals(dirB.absolutePath, path(second)) }

        // Both directories come back after the page is recreated. zh-CN: 页面重建后两栏回到各自的目录.
        page.tap(page.row(second, "sub"))
        page.awaitDirectory(second, File(dirB, "sub"))
        page.recreate()
        val (first2, second2) = page.awaitPanes(2)
        page.awaitDirectory(first2, dirA)
        page.awaitDirectory(second2, File(dirB, "sub"))
    }

    @Test
    fun aPaneThatCannotOpenItsDirectoryLeavesTheOtherWorking() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        val (first, second) = page.open(dirA, dirB)
        val fab = page.main { page.activity.findViewById<View>(R.id.fab) }
        page.await({ "The floating button shows" }) { fab.isShown }

        // The second pane fails to list a directory (as a privileged one does without access) and is active: the page
        // hides the floating button. zh-CN: 第二栏无法列出目录 (如无权限时的特权目录) 且为活动栏: 页面隐藏悬浮按钮.
        page.main {
            page.container.setActive(1)
            second.setExplorer("/", "/data")
        }
        page.await({ "The second pane shows the access error" }, 15_000L) {
            second.findViewById<View>(R.id.explorer_access_error)?.isShown == true && second.isDirectoryOperationsBlocked
        }
        page.await({ "The floating button hides for the blocked pane" }) { !fab.isShown }

        // The first pane still navigates; made active it brings the floating button back.
        // zh-CN: 第一栏仍可导航; 成为活动栏后悬浮按钮回来.
        page.tap(page.row(first, "sub"))
        page.awaitDirectory(first, File(dirA, "sub"))
        page.await({ "The floating button is back for the working pane" }) { fab.isShown }
        page.main { assertTrue("The second pane is still blocked", second.isDirectoryOperationsBlocked) }
        page.createFolder("made-beside-blocked")
        assertTrue(File(dirA, "sub/made-beside-blocked").isDirectory)
    }

    @Test
    fun oneSelectionAtATimeWithAToolbarAcrossThePage() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        val (first, second) = page.open(dirA, dirB)
        val overlay = page.main { page.fragment.requireView() as ViewGroup }
        val navigationBar = page.main { navigationBarColor(page) }
        val firstPadding = page.main { first.explorerItemListView!!.paddingBottom }
        val primary = ThemeColorManager.currentThemeColor.colorPrimary

        // A long press selects in the second pane: its toolbar spans the page and the navigation bar takes the color.
        // zh-CN: 长按在第二栏开始多选: 其工具栏横跨整页, 导航栏着色.
        page.longPress(page.row(second, "b-03"))
        page.await({ "The second pane selects" }) { second.isSelectionToolbarShown }
        page.main {
            assertSame(second, page.active)
            val toolbar = second.selectionToolbarView!!
            assertSame("The toolbar is in the page", overlay, toolbar.parent)
            assertEquals("It spans the page", overlay.width, toolbar.width)
            assertEquals(0, toolbar.left)
            assertEquals("The navigation bar takes the theme color", primary, navigationBarColor(page))
        }
        // The padded end of the first list is not below the top of the toolbar (both reach behind the navigation bar).
        // zh-CN: 第一栏列表留白后的末端不低于工具栏的顶部 (两者都延伸到导航栏后面).
        page.await({ "The first list keeps its last rows above the toolbar" }) {
            val list = first.explorerItemListView!!
            list.paddingBottom > firstPadding &&
                screenRect(list).bottom - list.paddingBottom <= screenRect(second.selectionToolbarView!!).top + 1
        }

        // A long press in the first pane moves the selection there; the navigation bar keeps its color throughout.
        // zh-CN: 在第一栏长按, 多选移到第一栏; 导航栏颜色全程不变.
        // A row near the top: on a narrow page the toolbar across the page covers the lower rows.
        // zh-CN: 靠上的一行: 窄屏上横跨整页的工具栏会盖住靠下的行.
        page.longPress(page.row(first, "a-01"))
        page.await({ "The selection moved to the first pane" }) { first.isSelectionToolbarShown && !second.isSelecting }
        val colors = HashSet<Int>()
        repeat(10) {
            colors += page.main { navigationBarColor(page) }
            SystemClock.sleep(60L)
        }
        page.await({ "The second toolbar went" }) { !second.isSelectionToolbarShown }
        colors += page.main { navigationBarColor(page) }
        assertEquals("The navigation bar is not restored between the panes", setOf(primary), colors)
        page.main {
            assertSame(first, page.active)
            assertSame(overlay, first.selectionToolbarView!!.parent)
        }

        // The back key ends the selection: the navigation bar and the lists are as before.
        // zh-CN: 返回键结束多选: 导航栏与列表恢复原样.
        page.back()
        page.await({ "The selection ended" }) { !first.isSelectionToolbarShown && !first.isSelecting }
        page.await({ "The navigation bar is restored" }) { navigationBarColor(page) == navigationBar }
        page.await({ "The first list is padded as before" }) { first.explorerItemListView!!.paddingBottom == firstPadding }
        page.main { assertEquals("The directory did not change", dirA.absolutePath, path(first)) }

        // Tiled, the toolbar stays at the bottom of its pane as before. zh-CN: 平铺时工具栏与以前一样位于所在栏底部.
        ExplorerKeys.MULTI_COLUMN.setMode(MultiColumnMode.TILED)
        page.main { first.columnHost!!.reloadColumnSettings() }
        page.awaitPanes(1)
        page.longPress(page.row(first, "a-05"))
        page.await({ "The single pane selects" }) { first.isSelectionToolbarShown }
        page.main { assertNotEquals("The toolbar is inside the pane", overlay, first.selectionToolbarView!!.parent) }
        page.back()
        page.await({ "The selection ended" }) { !first.isSelecting }
    }

    @Test
    fun aPinchChangesThePanesWhenSplitAndTheColumnsPerPaneWhenSplitTiled() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        val store = ExplorerKeys.MULTI_COLUMN
        val (first) = page.open(dirA, dirB)
        val landscape = page.main { page.container.landscape() }
        val columns = store.read(MultiColumnGroup.COLUMNS, landscape)
        val paneColumns = store.read(MultiColumnGroup.PANE_COLUMNS, landscape)

        // Split: spreading the fingers takes one pane away, pinching them adds it back (Q1 (a)); only the panes of the
        // current orientation change. zh-CN: 分栏: 张开双指减少一栏, 捏合加回 (Q1 (a)); 只改变当前方向的栏数.
        page.pinch(first, inward = false)
        page.await({ "One pane after spreading: ${store.read(MultiColumnGroup.PANES, landscape)}" }) {
            store.read(MultiColumnGroup.PANES, landscape) == 1 && page.shownPanes.size == 1
        }
        assertEquals("The other orientation keeps its panes", 2, store.read(MultiColumnGroup.PANES, !landscape))
        assertEquals("The columns stay", columns, store.read(MultiColumnGroup.COLUMNS, landscape))
        assertEquals("The columns per pane stay", paneColumns, store.read(MultiColumnGroup.PANE_COLUMNS, landscape))
        page.pinch(first, inward = true)
        page.await({ "Two panes after pinching: ${store.read(MultiColumnGroup.PANES, landscape)} stored, ${page.shownPanes.size} shown" }) {
            store.read(MultiColumnGroup.PANES, landscape) == 2 && page.shownPanes.size == 2
        }

        // Split + tiled, in one pane as wide as the page: a pinch changes the columns per pane.
        // zh-CN: 分栏 + 平铺, 一栏与页面同宽: 缩放改变每栏列数.
        store.setMode(MultiColumnMode.SPLIT_TILED)
        store.write(MultiColumnGroup.PANES, landscape, 1)
        store.write(MultiColumnGroup.PANE_COLUMNS, landscape, 1)
        page.main { first.columnHost!!.reloadColumnSettings() }
        page.awaitPanes(1)
        assumeTrue("The page holds two columns in one pane", page.main { first.columnLimit() } >= 2)
        page.pinch(first, inward = true)
        page.await({ "Two columns per pane: ${store.read(MultiColumnGroup.PANE_COLUMNS, landscape)}" }) {
            store.read(MultiColumnGroup.PANE_COLUMNS, landscape) == 2
        }
        assertEquals("The panes stay", 1, store.read(MultiColumnGroup.PANES, landscape))
        assertEquals("The columns stay", columns, store.read(MultiColumnGroup.COLUMNS, landscape))
    }

    @Test
    fun panesRemovedByTheSettingsAreForgottenAndAddedOnesOpenTheActiveDirectory() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        val store = ExplorerKeys.MULTI_COLUMN
        val (first, second) = page.open(dirA, dirB)
        val landscape = page.main { page.container.landscape() }
        page.tap(page.row(first, "sub"))
        page.awaitDirectory(first, File(dirA, "sub"))

        // The settings take the second pane away: it goes with its state (T30).
        // zh-CN: 设置移除第二栏: 该栏连同状态一起丢弃 (T30).
        store.write(MultiColumnGroup.PANES, landscape, 1)
        store.write(MultiColumnGroup.PANES, !landscape, 1)
        page.main { first.columnHost!!.reloadColumnSettings() }
        page.awaitPanes(1)
        page.main { assertFalse("The second pane let go of its view", second.isAttachedToWindow) }

        // Added again while the page shows, it opens the directory of the active pane, not its old one (T29).
        // zh-CN: 页面显示期间再次增加, 它打开活动栏的目录, 而不是原来的目录 (T29).
        store.write(MultiColumnGroup.PANES, landscape, 2)
        store.write(MultiColumnGroup.PANES, !landscape, 2)
        page.main { first.columnHost!!.reloadColumnSettings() }
        val (_, added) = page.awaitPanes(2)
        page.awaitDirectory(added, File(dirA, "sub"))
    }

    @Test
    fun thePathRowOfAPaneThatGetsNarrowerKeepsItsDirectoryInSight() = withPanes(MultiColumnMode.SPLIT, panes = 1) { page ->
        val store = ExplorerKeys.MULTI_COLUMN
        val deep = DEEP_DIRECTORIES.fold(dirA) { dir, name -> File(dir, name) }.apply { mkdirs() }
        File(deep, "deep.js").writeText("// deep")
        val (first) = page.open(deep)
        val landscape = page.main { page.container.landscape() }
        assumeTrue("The page holds two panes", page.main { page.container.maxPanes() } >= 2)
        page.awaitCurrentSegmentShown(first)
        val wide = page.main { first.width }

        // The page splits: the first pane keeps its page and gets narrower, its path row still ends at the directory
        // it is in (T61). zh-CN: 页面分栏: 第一栏保留原页面并变窄, 其路径行仍停在所在目录 (T61).
        store.write(MultiColumnGroup.PANES, landscape, 2)
        page.main { first.columnHost!!.reloadColumnSettings() }
        val (first2, second) = page.awaitPanes(2)
        assertSame("The first pane keeps its view", first, first2)
        page.awaitDirectory(second, deep)
        page.main { assertTrue("The first pane got narrower: ${first.width} of $wide", first.width < wide) }
        page.awaitCurrentSegmentShown(first)
        page.awaitCurrentSegmentShown(second)
    }

    @Test
    fun thePanesFollowTheLayoutDirection() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        val (first, second) = page.open(dirA, dirB)
        val expectRtl = InstrumentationRegistry.getArguments().getString("expectRtl")?.toBoolean()
        page.main {
            val rtl = page.container.layoutDirection == View.LAYOUT_DIRECTION_RTL
            Log.i(TAG, "layout direction: ${if (rtl) "rtl" else "ltr"}, expected ${expectRtl ?: "any"}")
            expectRtl?.let { assertEquals("The page is laid out right to left", it, rtl) }
            assertEquals("The first pane is at the start", rtl, screenRect(first).left > screenRect(second).left)
            // The other direction mirrors the panes too. zh-CN: 另一个方向同样镜像栏序.
            page.container.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
        }
        page.await({ "The panes are mirrored" }) {
            val rtl = page.container.layoutDirection == View.LAYOUT_DIRECTION_RTL
            !first.isLayoutRequested && rtl == (screenRect(first).left > screenRect(second).left)
        }
        page.main { page.container.layoutDirection = View.LAYOUT_DIRECTION_INHERIT }
    }

    // ------------------------------------------------------------------------------------------------ cold start (P5.4)

    @Test
    fun afterAColdStartPanesTwoAndUpOpenTheDirectoryTheSettingNames() {
        startFromTheFixture()
        // The working directory (the default) for every pane. zh-CN: 工作目录 (默认): 每一栏.
        assertEquals(PaneStartDirectory.WORKING, ExplorerKeys.paneStartDirectory())
        coldStart { page -> page.awaitPaneDirectories(work, work, work) }

        // The custom directory of each pane. zh-CN: 各栏的自定义目录.
        ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.CUSTOM)
        ExplorerKeys.setPaneStartDirectories(listOf(dirA.absolutePath, dirB.absolutePath))
        coldStart { page ->
            val panes = page.awaitPaneDirectories(work, dirA, dirB)
            // A real tap: the pane remembers where it went. zh-CN: 真实点击: 该栏记住它去过的目录.
            page.tap(page.row(panes[1], "sub"))
            page.awaitDirectory(panes[1], File(dirA, "sub"))
        }

        // The last directory of each pane, pane 1 still the working directory. zh-CN: 各栏上次的目录, 第 1 栏仍是工作目录.
        ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.LAST)
        coldStart { page -> page.awaitPaneDirectories(work, File(dirA, "sub"), dirB) }
    }

    @Test
    fun aPaneWithoutAUsableDirectoryOpensTheWorkingDirectory() {
        startFromTheFixture()
        val gone = File(fixture, "gone").apply { mkdirs() }
        ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.CUSTOM)

        // Only pane 2 set: pane 3 opens the working directory. zh-CN: 只设定了第 2 栏: 第 3 栏打开工作目录.
        ExplorerKeys.setPaneStartDirectories(listOf(dirA.absolutePath))
        coldStart { page -> page.awaitPaneDirectories(work, dirA, work) }

        // A directory deleted after it was chosen, as a custom and as a last directory.
        // zh-CN: 选定后被删除的目录, 作为自定义目录与作为上次的目录.
        ExplorerKeys.setPaneStartDirectories(listOf(gone.absolutePath, dirB.absolutePath))
        assertTrue(gone.delete())
        coldStart { page -> page.awaitPaneDirectories(work, work, dirB) }
        MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.set(listOf(gone.absolutePath, dirA.absolutePath), commit = true)
        ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.LAST)
        coldStart { page -> page.awaitPaneDirectories(work, work, dirA) }
    }

    @Test
    fun aRecreatedPageKeepsItsPanesWhateverTheSetting() {
        startFromTheFixture()
        ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.CUSTOM)
        ExplorerKeys.setPaneStartDirectories(listOf(dirA.absolutePath, dirB.absolutePath))
        coldStart { page ->
            val panes = page.awaitPaneDirectories(work, dirA, dirB)
            page.tap(page.row(panes[1], "sub"))
            page.awaitDirectory(panes[1], File(dirA, "sub"))
            // A recreated page is no cold start: changed custom directories and another choice leave the panes.
            // zh-CN: 页面重建不是冷启动: 自定义目录改变或选项改变都不影响各栏.
            ExplorerKeys.setPaneStartDirectories(listOf(dirB.absolutePath, dirA.absolutePath))
            page.recreate()
            page.awaitPaneDirectories(work, File(dirA, "sub"), dirB)
            ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.WORKING)
            page.recreate()
            page.awaitPaneDirectories(work, File(dirA, "sub"), dirB)
        }
    }

    @Test
    fun theStartDirectoryDialogShowsThePaneRowsForCustomAndStoresOnOkOnly() = withPanes(MultiColumnMode.SPLIT, panes = 2) { page ->
        ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.LAST)
        ExplorerKeys.setPaneStartDirectories(listOf(dirA.absolutePath, "", dirB.absolutePath))
        val unset = context.getString(R.string.text_explorer_pane_start_directory_unset)
        var changed = 0

        // Cancel: nothing stored. zh-CN: 取消: 不写入.
        page.startDirectoryDialog({ changed++ }) { dialog, content, rows ->
            page.main {
                assertTrue("The stored choice is checked", content.findViewWithTag<RadioButton>(PaneStartDirectory.LAST).isChecked)
                assertFalse("No rows unless custom", rows.isShown)
                // A radio button has no click listener of its own, so performClick() returns false; the rows below show it took.
                // zh-CN: 单选按钮自身没有点击监听器, performClick() 返回 false; 下面行的显示说明点击已生效.
                content.findViewWithTag<RadioButton>(PaneStartDirectory.CUSTOM).performClick()
            }
            page.await({ "The rows show for custom directories" }) { rows.isShown }
            page.main {
                // One row per pane from pane 2, as many as the stored directories at least.
                // zh-CN: 从第 2 栏起每栏一行, 不少于已存的目录数.
                assertTrue("Rows for panes 2 to 4: ${rows.childCount}", rows.childCount >= 3)
                val (row2, row3, row4) = (2..4).map { rows.findViewWithTag<ViewGroup>(it) }
                assertEquals(listOf(context.getString(R.string.text_explorer_pane_number, 2), dirA.absolutePath), texts(row2))
                assertEquals(listOf(context.getString(R.string.text_explorer_pane_number, 3), unset), texts(row3))
                assertFalse("No clear button for an unset pane", row3.findViewWithTag<View>(ExplorerPaneStartDirectoryPreference.CLEAR_TAG).isShown)
                assertEquals(dirB.absolutePath, texts(row4)[1])
                assertTrue(row4.findViewWithTag<View>(ExplorerPaneStartDirectoryPreference.CLEAR_TAG).performClick())
                assertEquals(unset, texts(row4)[1])
                assertTrue(dialog.getActionButton(DialogAction.NEGATIVE).performClick())
            }
        }
        assertEquals(0, changed)
        assertEquals(PaneStartDirectory.LAST, ExplorerKeys.paneStartDirectory())
        assertEquals(listOf(dirA.absolutePath, "", dirB.absolutePath), ExplorerKeys.paneStartDirectories())

        // OK: the choice and the directories, without the trailing unset panes. zh-CN: 确定: 写入选项与目录, 末尾未设定的栏省略.
        page.startDirectoryDialog({ changed++ }) { dialog, content, rows ->
            page.main {
                content.findViewWithTag<RadioButton>(PaneStartDirectory.CUSTOM).performClick()
                assertTrue("Custom checked", content.findViewWithTag<RadioButton>(PaneStartDirectory.CUSTOM).isChecked)
                assertTrue(rows.findViewWithTag<ViewGroup>(4).findViewWithTag<View>(ExplorerPaneStartDirectoryPreference.CLEAR_TAG).performClick())
                assertTrue(dialog.getActionButton(DialogAction.POSITIVE).performClick())
            }
        }
        assertEquals(1, changed)
        assertEquals(PaneStartDirectory.CUSTOM, ExplorerKeys.paneStartDirectory())
        assertEquals(listOf(dirA.absolutePath), ExplorerKeys.paneStartDirectories())

        // "Use default": the working directory and no custom directories. zh-CN: "使用默认值": 工作目录, 没有自定义目录.
        page.main {
            val content = ExplorerPaneStartDirectoryPreference.Content(page.activity, PaneStartDirectory.CUSTOM, listOf(dirA.absolutePath), 2)
            content.restoreDefaults()
            assertEquals(PaneStartDirectory.WORKING, content.choice)
            assertEquals(emptyList<String>(), content.directories)
            assertTrue(content.view.findViewWithTag<RadioButton>(PaneStartDirectory.WORKING).isChecked)
            assertFalse(content.view.findViewWithTag<View>(ExplorerPaneStartDirectoryPreference.ROWS_TAG).isVisible)
        }
    }

    /** The fixture's "work" as the working directory. zh-CN: 以夹具的 "work" 为工作目录. */
    private fun startFromTheFixture() {
        WorkingDirectoryUtils.setAbsolutePath(work.absolutePath)
        assertEquals(work.absolutePath, WorkingDirectoryUtils.path)
        MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.remove()
    }

    /**
     * A cold start of the page with three panes (as many as it holds): [withPanes] launches the activity anew, which
     * clears the state of the panes (ExplorerViewStateLifecyclePolicy).
     * zh-CN: 以三栏 (页面能容纳的最多栏数以内) 冷启动页面: [withPanes] 重新启动活动, 各栏的状态随之清除 (ExplorerViewStateLifecyclePolicy).
     */
    private fun coldStart(block: (Page) -> Unit) = withPanes(MultiColumnMode.SPLIT, panes = 3, block)

    private fun texts(row: ViewGroup): List<String> {
        val result = ArrayList<String>()
        fun walk(view: View) {
            if (view is TextView && view !is RadioButton) result += view.text.toString()
            if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        walk(row)
        return result
    }

    // ------------------------------------------------------------------------------------------------ page

    private fun withPanes(mode: MultiColumnMode, panes: Int, block: (Page) -> Unit) {
        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(mode)
        store.write(MultiColumnGroup.PANES, false, panes)
        store.write(MultiColumnGroup.PANES, true, panes)
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        // The home page asks for the notification permission at launch, and the system dialog takes the window focus.
        // zh-CN: 主页启动时申请通知权限, 系统对话框会夺走窗口焦点.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.main { page.activity.findViewById<ViewPager>(R.id.viewpager).setCurrentItem(page.activity.filesItemIndex, false) }
            page.await({ "The page has the window focus" }, 15_000L) { page.activity.window.decorView.hasWindowFocus() }
            block(page)
        }
    }

    private inner class Page(private val scenario: ActivityScenario<MainActivity>) {

        lateinit var activity: MainActivity
            private set

        init {
            scenario.onActivity { activity = it }
        }

        val container: MultiColumnPanes get() = activity.findViewById(R.id.explorer_panes)

        val fragment: ExplorerFragment get() = findFragment(activity.supportFragmentManager.fragments)!!

        // The panes, as the page orders them (main thread). zh-CN: 页面排列的各栏 (主线程).
        val shownPanes: List<ExplorerView> get() = container.panes.filterIsInstance<ExplorerView>()

        val active: ExplorerView? get() = container.activePane as? ExplorerView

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

        fun awaitPanes(count: Int): List<ExplorerView> {
            await({ "$count pane(s), found ${shownPanes.size}" }, 15_000L) { shownPanes.size == count && !container.isLayoutRequested }
            return main { shownPanes }
        }

        /** Opens [dirs] in the panes, in order. zh-CN: 依次在各栏打开 [dirs]. */
        fun open(vararg dirs: File): List<ExplorerView> {
            val views = awaitPanes(dirs.size)
            main { views.forEachIndexed { i, view -> view.setExplorer(fixture.absolutePath, dirs[i].absolutePath) } }
            views.forEachIndexed { i, view -> awaitDirectory(view, dirs[i]) }
            return views
        }

        fun awaitDirectory(view: ExplorerView, dir: File) = await({ "${view.paneIndex}: in ${path(view)}, not $dir" }, 15_000L) {
            path(view) == dir.absolutePath && !view.isRefreshing && !view.isDirectoryOperationsBlocked &&
                (view.explorerItemListView?.adapter?.itemCount ?: 0) > 0 && view.explorerItemListView?.isShown == true
        }

        /** The row named [name] of [view], scrolled into sight. zh-CN: [view] 中名为 [name] 的行, 已滚动到可见处. */
        fun row(view: ExplorerView, name: String): View {
            var found: View? = null
            var names: List<String?> = emptyList()
            await({ "${view.paneIndex}: no row $name in $names" }) {
                val list = view.explorerItemListView!!
                val children = (0 until list.childCount).map(list::getChildAt)
                names = children.map { it.findViewById<TextView>(R.id.name)?.text?.toString() }
                found = children.firstOrNull { child ->
                    child.findViewById<TextView>(R.id.name)?.text?.toString()?.removeSuffix(".js") == name
                }
                // The rows of the fixture are near the top. zh-CN: 夹具的行都在顶部附近.
                if (found == null) list.scrollToPosition(0)
                found?.let { it.isShown && screenRect(it).height() == it.height } == true && !list.isLayoutRequested
            }
            return found!!.findViewById<TextView>(R.id.name)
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

        fun back() {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            instrumentation.waitForIdleSync()
        }

        /** "New folder" of the floating button, named [name]. zh-CN: 悬浮按钮的 "新建文件夹", 名称为 [name]. */
        fun createFolder(name: String) {
            assumeTrue("Dialogs are found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            main { fragment.onClick(activity.findViewById<FloatingActionButton>(R.id.fab), FloatingActionMenu.ITEM_FOLDER) }
            var input: EditText? = null
            await({ "No name dialog" }) {
                input = WindowInspector.getGlobalWindowViews().filter { it !== activity.window.decorView && it.isShown }
                    .firstNotNullOfOrNull { findView(it) { view -> view is EditText && view.isShown } as EditText? }
                input != null
            }
            main {
                input!!.setText(name)
                val root = input!!.rootView
                val positive = context.resources.getIdentifier("md_buttonDefaultPositive", "id", context.packageName)
                assertTrue("The confirm button", root.findViewById<View>(positive).performClick())
            }
            await({ "The dialog closed" }) { input?.isAttachedToWindow != true }
        }

        /** Two fingers along the height of the list of [view], one step of the pinch. zh-CN: 沿 [view] 列表高度的双指, 缩放一档. */
        fun pinch(view: ExplorerView, inward: Boolean) {
            await({ "${view.paneIndex}: the list cannot pinch yet" }) { view.canPinchColumns && !view.isLayoutRequested }
            val rect = main { screenRect(view.explorerItemListView!!) }
            pinchGesture(fingers(rect, inward))
            SystemClock.sleep(SETTLE_MS)
            instrumentation.waitForIdleSync()
            main { view.multiColumnPinchForTest?.hide() }
            // A finger of the next pinch on the bar while it fades out would go to the bar.
            // zh-CN: 浮动条淡出期间, 下一次缩放落在它上面的手指会交给浮动条.
            await({ "The floating bar went" }) { view.multiColumnPinchForTest?.bar?.view?.isVisible != true }
        }

        /**
         * Waits for the panes the page holds of [dirs] (pane i in dirs[i]) and returns them.
         * zh-CN: 等待页面能容纳的各栏 (第 i 栏在 dirs[i]) 并返回它们.
         */
        fun awaitPaneDirectories(vararg dirs: File): List<ExplorerView> {
            await({ "The panes are laid out" }, 15_000L) { container.width > 0 && !container.isLayoutRequested }
            val count = main { minOf(dirs.size, container.maxPanes()) }
            Log.i(TAG, "cold start: $count of ${dirs.size} pane(s) shown")
            val views = awaitPanes(count)
            views.forEachIndexed { i, view -> awaitDirectory(view, dirs[i]) }
            return views
        }

        /**
         * Shows "Start directory of panes 2 and up" and runs [block] with the dialog, its content and the rows of the
         * panes, then waits for the dialog to close.
         * zh-CN: 显示 "第 2 栏起的启动目录" 对话框, 以对话框, 其内容与各栏的行运行 [block], 然后等待对话框关闭.
         */
        fun startDirectoryDialog(onChanged: () -> Unit, block: (MaterialDialog, View, ViewGroup) -> Unit) {
            val dialog = main { ExplorerPaneStartDirectoryPreference.show(activity, onChanged) }
            val content = main { dialog.customView!! }
            val rows = main { content.findViewWithTag<ViewGroup>(ExplorerPaneStartDirectoryPreference.ROWS_TAG) }
            await({ "The dialog shows" }) { content.isShown }
            try {
                block(dialog, content, rows)
                await({ "The dialog closed" }) { !dialog.isShowing }
            } finally {
                main { if (dialog.isShowing) dialog.dismiss() }
            }
        }

        /**
         * Waits until the current (last) segment of the path row of [view] lies within the row.
         * zh-CN: 等待 [view] 路径行的当前段 (最后一段) 完整地落在路径行之内.
         */
        fun awaitCurrentSegmentShown(view: ExplorerView) {
            fun rects(): Pair<Rect, Rect> {
                val bar = view.findViewById<ViewGroup>(R.id.explorer_path_bar)
                val segments = bar.getChildAt(0) as ViewGroup
                return screenRect(bar) to screenRect(segments.getChildAt(segments.childCount - 1))
            }
            await({ "${view.paneIndex}: the path row ${rects().first} hides the current segment ${rects().second}" }) {
                val (bar, last) = rects()
                !view.isLayoutRequested && last.width() > 0 && last.left >= bar.left - 1 && last.right <= bar.right + 1
            }
        }

        fun recreate() {
            scenario.recreate()
            scenario.onActivity { activity = it }
            await({ "The page has the window focus" }, 15_000L) { activity.window.decorView.hasWindowFocus() }
        }
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private fun path(view: ExplorerView): String? = view.currentPageState.page?.path

    private fun firstVisible(view: ExplorerView): Int =
        (view.explorerItemListView!!.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()

    @Suppress("DEPRECATION")
    private fun navigationBarColor(page: Page): Int = page.activity.window.navigationBarColor

    private fun findFragment(fragments: List<Fragment>): ExplorerFragment? {
        fragments.forEach { fragment ->
            if (fragment is ExplorerFragment && fragment.view != null) return fragment
            if (fragment.isAdded) findFragment(fragment.childFragmentManager.fragments)?.let { return it }
        }
        return null
    }

    private fun findView(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findView(view.getChildAt(i), predicate)?.let { return it }
        return null
    }

    private fun screenRect(view: View): Rect {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    private fun center(view: View): PointF = screenRect(view).let { PointF(it.exactCenterX(), it.exactCenterY()) }

    private class Fingers(val a0: PointF, val b0: PointF, val a1: PointF, val b1: PointF)

    /**
     * Two fingers along the height of [rect] (24dp from the top, 80dp from the bottom), in the middle of its width,
     * 0.7 of that length apart at one end of the gesture and all of it at the other: one step of the pinch. Tilted across
     * the width when the length keeps them closer than the detector's minimum span (as in MultiColumnPinchDeviceTest).
     *
     * zh-CN: 沿 [rect] 高度放置的两指 (距顶部 24dp, 底部 80dp), 位于宽度中点; 手势一端两指间距为该长度的 0.7, 另一端为全长: 缩放一档.
     * 该长度使两指间距小于检测器的最小跨度时沿宽度方向斜放 (与 MultiColumnPinchDeviceTest 相同).
     */
    private fun fingers(rect: Rect, inward: Boolean): Fingers {
        val low = rect.top + 24 * density
        val high = rect.bottom - 80 * density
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
        assertTrue("The fingers come close enough apart: $along along, $across across, $minSpan at least, in $rect", hypot(along, across) * INNER >= minSpan * 1.08f)
        val (startFraction, endFraction) = if (inward) 1f to INNER else INNER to 1f
        fun at(fraction: Float, side: Int) = PointF(cross + side * fraction * across / 2f, middle + side * fraction * along / 2f)
        return Fingers(at(startFraction, -1), at(startFraction, 1), at(endFraction, -1), at(endFraction, 1))
    }

    private fun pinchGesture(fingers: Fingers) {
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
        const val TAG = "ExplorerPanesTest"
        const val FILES = 40
        const val MOVES = 12
        const val INNER = 0.7f
        const val SETTLE_MS = 400L

        // A path longer than the row of a pane on a phone. zh-CN: 比手机上一栏的路径行更长的路径.
        val DEEP_DIRECTORIES = (1..5).map { "deeper-directory-%02d".format(Locale.ROOT, it) }
    }
}
