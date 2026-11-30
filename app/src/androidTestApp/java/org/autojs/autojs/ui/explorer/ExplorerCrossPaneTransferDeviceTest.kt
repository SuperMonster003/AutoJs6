package org.autojs.autojs.ui.explorer

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.WorkspaceFileProvider
import org.autojs.autojs.storage.history.HistoryDatabase
import org.autojs.autojs.storage.history.HistoryPaths
import org.autojs.autojs.storage.history.HistoryRepository
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * "Copy to other pane" and "Move to other pane" with two panes of the main file page (docs/multi-column/ROADMAP.md
 * P6.1, D4, T13, T50 - T55), started as the toolbar and the menus start them: files and folders go to the directory of
 * the other pane and both lists follow; in the same directory a copy is numbered (after a confirmation for one item from
 * a menu) and a move is aborted; an existing target is overwritten after a confirmation, keeping a version of what it
 * replaced and a single row; an aborted transfer leaves no partial file; a target pane that failed to load, shows the
 * sample folder or cannot be written explains why and takes nothing; a folder never goes into itself.
 *
 * The fixture lies in shared storage, where the version history applies, so the host needs all files access, granted by
 * the person running the test (`appops set <package> MANAGE_EXTERNAL_STORAGE allow`, see
 * tools/explorer/device_cross_pane_check.py); without it the cases are skipped. Archives, a pane still opening and
 * privileged panes are covered by ExplorerCrossPaneTest.
 *
 * zh-CN: 主界面文件页两栏下的 "复制到另一栏" 与 "移动到另一栏" (docs/multi-column/ROADMAP.md P6.1, D4, T13, T50 - T55), 以工具栏与菜单
 * 的方式启动: 文件与文件夹进入另一栏的目录, 两栏列表随之更新; 同一目录下复制自动编号 (菜单中的单个条目先确认), 移动则中止; 目标已存在时
 * 确认后覆盖, 保留被替换内容的版本且只有一行; 中止的传输不留下临时文件; 加载失败, 显示示例目录或不可写入的目标栏说明原因且不接收任何
 * 文件; 文件夹不会进入其自身.
 *
 * 夹具位于共享存储 (版本历史只作用于此), 因此宿主需要所有文件访问权限, 由运行测试的人授予 (`appops set <包名>
 * MANAGE_EXTERNAL_STORAGE allow`, 见 tools/explorer/device_cross_pane_check.py); 没有该权限时跳过各用例. 压缩包, 正在打开的栏与特权栏由
 * ExplorerCrossPaneTest 覆盖.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerCrossPaneTransferDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private val restores = ArrayList<() -> Unit>()

    // Each test has a directory of its own: the explorer caches listings by path, and a directory made again at the same
    // path would show the listing of the test before.
    // zh-CN: 每个用例使用自己的目录: 文件管理器按路径缓存列表, 在同一路径重新创建的目录会显示上一个用例的列表.
    private val fixtureRoot = File(HistoryPaths.DEFAULT_INTERNAL_STORAGE_ROOT, "mc-cross-test")
    private val fixture = File(fixtureRoot, UUID.randomUUID().toString().substring(0, 8))
    private val alpha = File(fixture, "alpha")
    private val bravo = File(fixture, "bravo")

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    @Before
    fun keepTheStoredStateAndMakeTheFixture() {
        assumeTrue("Dialogs are found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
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
    fun filesAndFoldersGoToTheDirectoryOfTheOtherPaneAndBothListsFollow() = withTwoPanes { page ->
        val (first, second) = page.open(alpha, bravo)

        // A copy from the toolbar keeps the source. zh-CN: 工具栏的复制保留源文件.
        page.start(first, move = false, single = false, name(0))
        page.awaitNames(second, "a-00.js")
        assertEquals(content(0), File(bravo, name(0)).readText())
        page.awaitNames(first, name(0))

        // One file from the menu of its row. zh-CN: 行菜单中的单个文件.
        page.start(first, move = false, single = true, name(1))
        page.awaitNames(second, name(1))
        assertEquals(content(1), File(bravo, name(1)).readText())

        // A folder moved: it leaves the first pane and arrives with its content in the second.
        // zh-CN: 移动文件夹: 它离开第一栏, 连同内容出现在第二栏.
        page.start(first, move = true, single = false, "sub")
        page.awaitNames(second, "sub")
        page.awaitNoName(first, "sub")
        assertEquals("// inner", File(bravo, "sub/inner.js").readText())
        assertFalse(File(alpha, "sub").exists())

        // A file moved from the menu, the other way round. zh-CN: 从菜单移动文件, 方向相反.
        page.start(second, move = true, single = true, "b-00.js")
        page.awaitNames(first, "b-00.js")
        page.awaitNoName(second, "b-00.js")
        assertEquals("// b", File(alpha, "b-00.js").readText())
        assertFalse(File(bravo, "b-00.js").exists())
    }

    @Test
    fun inTheSameDirectoryACopyIsNumberedAndAMoveIsAborted() = withTwoPanes { page ->
        val (first, second) = page.open(alpha, alpha)
        val before = alpha.list()!!.toSet()

        // Several items from the toolbar: numbered without asking. zh-CN: 工具栏的多个条目: 不询问, 直接编号.
        page.start(first, move = false, single = false, name(0))
        val numbered = page.awaitNewFile(before)
        assertTrue("$numbered is numbered after ${name(0)}", numbered.startsWith("a-00") && numbered != name(0))
        assertEquals(content(0), File(alpha, numbered).readText())
        page.awaitNames(second, numbered)

        // One item from a menu: the numbered name is confirmed first. zh-CN: 菜单中的单个条目: 先确认编号后的名称.
        val beforeSingle = alpha.list()!!.toSet()
        page.start(first, move = false, single = true, name(1))
        page.press(page.awaitDialog(firstLine(R.string.text_copy_same_path_confirm)), POSITIVE)
        val confirmed = page.awaitNewFile(beforeSingle)
        assertTrue("$confirmed is numbered after ${name(1)}", confirmed.startsWith("a-01") && confirmed != name(1))
        assertEquals(content(1), File(alpha, confirmed).readText())

        // A move to the same directory is aborted with a message and changes nothing.
        // zh-CN: 移动到同一目录时中止并提示, 不做任何改动.
        val beforeMove = alpha.list()!!.toSet()
        page.start(first, move = true, single = false, name(2))
        page.press(page.awaitDialog(context.getString(R.string.text_move_aborted_same_path)), POSITIVE)
        SystemClock.sleep(SETTLE_MS)
        assertEquals(beforeMove, alpha.list()!!.toSet())
        assertEquals(content(2), File(alpha, name(2)).readText())
    }

    @Test
    fun anExistingTargetIsOverwrittenAfterAConfirmationKeepingAVersionAndOneRow() = withTwoPanes { page ->
        File(bravo, name(0)).writeText(OLD_CONTENT)
        File(bravo, name(1)).writeText(OLD_CONTENT)
        val (first, second) = page.open(alpha, bravo)

        // Several items from the toolbar: one confirmation for all. zh-CN: 工具栏的多个条目: 统一确认一次.
        page.start(first, move = false, single = false, name(0))
        page.press(page.awaitDialog(context.getString(R.string.text_confirm_overwrite_selected_items)), POSITIVE)
        page.await({ "${name(0)} is overwritten" }) { File(bravo, name(0)).readText() == content(0) }
        assertKeptVersion(File(bravo, name(0)))
        page.awaitOneRow(second, name(0))

        // One item from a menu, moved: the file confirmation. zh-CN: 菜单中的单个条目, 移动: 文件的确认.
        page.start(first, move = true, single = true, name(1))
        page.press(page.awaitDialog(context.getString(R.string.confirm_overwrite_file)), POSITIVE)
        page.await({ "${name(1)} is replaced" }) { !File(alpha, name(1)).exists() && File(bravo, name(1)).readText() == content(1) }
        assertKeptVersion(File(bravo, name(1)))
        page.awaitNoName(first, name(1))
        page.awaitOneRow(second, name(1))
    }

    @Test
    fun anAbortedTransferLeavesNoPartialFileAndKeepsTheSource() = withTwoPanes { page ->
        val big = File(alpha, "big").apply { mkdirs() }
        val block = ByteArray(BIG_FILE_BYTES) { (it % 251).toByte() }
        repeat(BIG_FILES) { File(big, "part-%03d.bin".format(Locale.ROOT, it)).writeBytes(block) }
        val (first, _) = page.open(alpha, bravo)

        page.start(first, move = false, single = false, "big")
        val progress = page.awaitDialogWithButton(NEGATIVE, context.getString(R.string.dialog_button_abort))
        page.press(progress, NEGATIVE)
        page.awaitSnack(context.getString(R.string.text_operation_aborted))

        val copied = File(bravo, "big").walkTopDown().filter { it.isFile }.toList()
        assertTrue("No partial file in ${copied.map { it.name }}", copied.none { it.name.contains(".partial.") })
        assertTrue("The copy stopped early: ${copied.size} of $BIG_FILES", copied.size < BIG_FILES)
        copied.forEach { assertEquals("${it.name} is whole", BIG_FILE_BYTES.toLong(), it.length()) }
        assertEquals("The source is whole", BIG_FILES, big.listFiles()!!.count { it.length() == BIG_FILE_BYTES.toLong() })
    }

    @Test
    fun aRestrictedTargetPaneExplainsWhyAndTakesNothing() = withTwoPanes { page ->
        val (first, second) = page.open(alpha, bravo)
        val before = bravo.list()!!.toSet()

        // A directory that cannot be listed. zh-CN: 无法列出的目录.
        page.main { second.setExplorer("/", "/data") }
        page.await({ "The second pane shows the access error" }, 15_000L) {
            second.findViewById<View>(R.id.explorer_access_error)?.isShown == true && second.isDirectoryOperationsBlocked
        }
        page.expectRestricted(first, ExplorerCrossPane.Restriction.LOAD_FAILED)

        // The sample folder, read-only. zh-CN: 只读的示例目录.
        val sample = File(context.filesDir, WorkspaceFileProvider.SAMPLE_PATH)
        page.main { second.setExplorer(sample.path, sample.path) }
        page.awaitDirectory(second, sample)
        page.expectRestricted(first, ExplorerCrossPane.Restriction.SAMPLE)

        // A directory normal access cannot write. zh-CN: 普通访问无法写入的目录.
        val system = File("/system")
        page.main { second.setExplorer("/", system.path) }
        page.awaitDirectory(second, system)
        page.expectRestricted(first, ExplorerCrossPane.Restriction.NOT_WRITABLE)

        assertEquals("Nothing reached the fixture", before, bravo.list()!!.toSet())
        assertFalse(File(system, name(0)).exists())
        assertTrue("The source stays", File(alpha, name(0)).isFile)
    }

    @Test
    fun aFolderNeverGoesIntoItself() = withTwoPanes { page ->
        val (first, _) = page.open(alpha, File(alpha, "sub"))
        listOf(false, true).forEach { move ->
            page.start(first, move = move, single = false, "sub")
            page.press(page.awaitDialog(context.getString(R.string.text_explorer_transfer_into_itself)), POSITIVE)
            SystemClock.sleep(SETTLE_MS)
            assertEquals("Nothing went into the folder", listOf("inner.js"), File(alpha, "sub").list()!!.toList())
        }
    }

    // ------------------------------------------------------------------------------------------------ checks

    private fun assertKeptVersion(file: File) {
        val dao = HistoryDatabase.getInstance(context.applicationContext).historyDao()
        val entry = dao.findFileByPath(HistoryPaths.normalizePath(file.path))
        assertNotNull("${file.name} has a history", entry)
        val revision = dao.listRevisionsAsc(entry!!.fileId).lastOrNull { it.op == HistoryRepository.OP_OVERWRITE_PRE }
        assertNotNull("${file.name} kept a version before it was overwritten", revision)
        assertEquals(OLD_CONTENT, String(HistoryRepository(context.applicationContext).readRevisionBytes(revision!!)))
    }

    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    private fun firstLine(res: Int): String = context.getString(res, "").substringBefore('\n')

    // ------------------------------------------------------------------------------------------------ page

    private fun withTwoPanes(block: (Page) -> Unit) {
        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(MultiColumnMode.SPLIT)
        store.write(MultiColumnGroup.PANES, false, 2)
        store.write(MultiColumnGroup.PANES, true, 2)
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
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
            await({ "${dirs.size} pane(s)" }, 15_000L) { panes().size == dirs.size && !container.isLayoutRequested }
            val views = main { panes() }
            main { views.forEachIndexed { i, view -> view.setExplorer(fixture.absolutePath, dirs[i].absolutePath) } }
            views.forEachIndexed { i, view -> awaitDirectory(view, dirs[i]) }
            return views
        }

        fun awaitDirectory(view: ExplorerView, dir: File) = await({ "${view.paneIndex}: in ${path(view)}, not $dir" }, 15_000L) {
            path(view) == dir.absolutePath && !view.isRefreshing && !view.isDirectoryOperationsBlocked &&
                (view.explorerItemListView?.adapter?.itemCount ?: 0) > 0
        }

        /**
         * Starts the transfer of the items named [names] of [view], as the toolbar ([single] false) or the menu of a row
         * ([single] true) does. zh-CN: 像工具栏 ([single] 为 false) 或行菜单 ([single] 为 true) 那样, 开始传输 [view] 中名为 [names] 的条目.
         */
        fun start(view: ExplorerView, move: Boolean, single: Boolean, vararg names: String) = main {
            val items = names.map { name -> items(view).firstOrNull { it.name == name } ?: error("${view.paneIndex}: no item $name") }
            view.crossPaneTransfer.start(items, move, single)
        }

        fun awaitNames(view: ExplorerView, vararg expected: String) = await({ "${view.paneIndex}: ${expected.toList()} not in ${names(view)}" }) {
            !view.isRefreshing && names(view).containsAll(expected.toList())
        }

        fun awaitNoName(view: ExplorerView, name: String) = await({ "${view.paneIndex}: $name still in ${names(view)}" }) {
            !view.isRefreshing && name !in names(view)
        }

        /** The one new file of the fixture directory alpha since [before]. zh-CN: 自 [before] 以来 alpha 目录中唯一的新文件. */
        fun awaitNewFile(before: Set<String>): String {
            // A copy in progress writes a partial file first, renamed when it is whole.
            // zh-CN: 进行中的复制先写入临时文件, 完整后才改名.
            await({ "One new file beside ${before.size}: ${alpha.list()?.toList()}" }) {
                alpha.list()!!.toSet().minus(before).let { added -> added.size == 1 && added.none { it.contains(".partial.") } }
            }
            return alpha.list()!!.toSet().minus(before).single()
        }

        /**
         * Waits for the transfer to complete (its snackbar follows the change events on the main thread), then for the
         * refreshed list of [view]: the overwritten [name] has one row (T55).
         * zh-CN: 等待传输完成 (其提示条在主线程上排在变更事件之后), 再等待 [view] 的列表刷新完毕: 被覆盖的 [name] 只有一行 (T55).
         */
        fun awaitOneRow(view: ExplorerView, name: String) {
            awaitSnack(context.getString(R.string.text_operation_completed))
            SystemClock.sleep(SETTLE_MS)
            await({ "${view.paneIndex}: one row of $name in ${names(view)} (T55)" }) {
                !view.isRefreshing && names(view).count { it == name } == 1
            }
            awaitNoSnack()
        }

        fun awaitSnack(text: String) = await({ "No snackbar \"$text\"" }, 30_000L) { snack()?.text?.toString() == text }

        /** Waits until no snackbar shows, so the next one is new. zh-CN: 等待提示条消失, 下一条即为新的提示. */
        fun awaitNoSnack() = await({ "The snackbar \"${snack()?.text}\" went" }, 15_000L) { snack() == null }

        private fun snack(): TextView? =
            findView(activity.window.decorView) { it.id == com.google.android.material.R.id.snackbar_text && it.isShown } as TextView?

        /**
         * Asks [view] for the cross-pane action: the reason of [restriction] shows and nothing moves.
         * zh-CN: 让 [view] 执行跨栏动作: 显示 [restriction] 的原因, 不传输任何文件.
         */
        fun expectRestricted(view: ExplorerView, restriction: ExplorerCrossPane.Restriction) {
            await({ "The other pane is restricted as $restriction: ${view.crossPaneTransfer.targets()}" }) {
                view.crossPaneTransfer.targets().singleOrNull()?.restriction == restriction
            }
            main { assertFalse(ExplorerCrossPane.isEnabled(view.crossPaneTransfer.targets())) }
            val reason = context.getString(R.string.text_explorer_cross_pane_unavailable, context.getString(restriction.reasonRes))
            listOf(false, true).forEach { move ->
                awaitNoSnack()
                start(view, move = move, single = move, name(0))
                awaitSnack(reason)
            }
        }

        /** The root of the dialog window whose message contains [text]. zh-CN: 消息包含 [text] 的对话框窗口的根视图. */
        fun awaitDialog(text: String): View = awaitWindow("A dialog with \"$text\"") { root ->
            findView(root) { it.id == id("md_content") && it.isShown && (it as TextView).text.toString().contains(text) } != null
        }

        fun awaitDialogWithButton(button: String, text: String): View = awaitWindow("A dialog with the button \"$text\"") { root ->
            findView(root) { it.id == id(button) && it.isShown && (it as TextView).text.toString().equals(text, ignoreCase = true) } != null
        }

        fun press(root: View, button: String) {
            main { assertTrue("$button pressed", root.findViewById<View>(id(button)).performClick()) }
            await({ "The dialog closed" }) { !root.isAttachedToWindow || !root.isShown }
        }

        private fun awaitWindow(message: String, predicate: (View) -> Boolean): View {
            var found: View? = null
            await({ message }, 15_000L) {
                found = WindowInspector.getGlobalWindowViews().filter { it !== activity.window.decorView && it.isShown }.firstOrNull(predicate)
                found != null
            }
            return found!!
        }

        private fun panes(): List<ExplorerView> = container.panes.filterIsInstance<ExplorerView>()
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private fun path(view: ExplorerView): String? = view.currentPageState.page?.path

    /** The items [view] lists, folders first (main thread). zh-CN: [view] 列出的条目, 文件夹在前 (主线程). */
    private fun items(view: ExplorerView): List<ExplorerItem> {
        val manager = view.explorerItemManager
        return (0 until manager.groupCount()).map { manager.getDirItem(it) } + (0 until manager.itemCount()).map { manager.getFileItem(it) }
    }

    private fun names(view: ExplorerView): List<String> = items(view).map { it.name }

    private fun id(name: String): Int = context.resources.getIdentifier(name, "id", context.packageName)

    private fun findView(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findView(view.getChildAt(i), predicate)?.let { return it }
        return null
    }

    private companion object {
        const val FILES = 4
        const val BIG_FILES = 240
        const val BIG_FILE_BYTES = 1024 * 1024
        const val SETTLE_MS = 600L
        const val POSITIVE = "md_buttonDefaultPositive"
        const val NEGATIVE = "md_buttonDefaultNegative"
        const val OLD_CONTENT = "// replaced by the transfer"

        fun name(index: Int) = "a-%02d.js".format(Locale.ROOT, index)

        fun content(index: Int) = "// alpha $index"
    }
}
