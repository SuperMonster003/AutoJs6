package org.autojs.autojs.ui.explorer

import android.Manifest
import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry
import org.autojs.autojs.core.plugin.explorer.ForeignAnrDialog
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.ui.filechooser.FileChooseListView
import org.autojs.autojs.ui.main.MainActivity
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
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A real extraction by 3-Stack Archive into the directory the other pane shows (docs/multi-column/ROADMAP.md P8.1, T13,
 * T54): with "Split" and two panes on the main file page, pane 1 opens an archive, selects its entries, "Extract" in the
 * selection toolbar picks the directory of pane 2 in the destination chooser, and once the extraction finishes pane 2 lists the extracted
 * entries by itself, the same names as on disk, without a refresh by the user. Needs 3-Stack Archive installed and
 * authorized in Plugin Center (skipped when it is not installed) and API 29 (the chooser is found through
 * WindowInspector). The fixture lies in the files directory of the host, so no storage permission is needed.
 *
 * zh-CN: 由 3-Stack Archive 真实解压到另一栏所显示的目录 (docs/multi-column/ROADMAP.md P8.1, T13, T54): 主界面文件页 "分栏" 两栏, 第 1 栏
 * 打开压缩包并选中其条目, 用多选工具栏的 "解压" 在目标选择对话框中选择第 2 栏的目录, 解压结束后第 2 栏自行列出解压出的条目, 与磁盘上的名称相同,
 * 不需要用户刷新. 需要已安装并在插件中心授权 3-Stack Archive (未安装时跳过) 与 API 29 (通过 WindowInspector 找到选择对话框). 夹具位于宿主的
 * files 目录, 不需要存储权限.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerArchiveExtractionPaneRefreshDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val hostLabel: CharSequence by lazy { context.applicationInfo.loadLabel(context.packageManager) }

    private val restores = ArrayList<() -> Unit>()
    private val fixtureRoot = File(context.filesDir, "mc-extract-test")
    private val fixture = File(fixtureRoot, UUID.randomUUID().toString().substring(0, 8))
    private val source = File(fixture, "source")
    private val target = File(fixture, "target")
    private val archive = File(source, ARCHIVE_NAME)

    private fun <T : Any> keep(key: PrefKey<T>) {
        val saved = key.storedOrNull()
        restores += { key.set(saved, commit = true) }
    }

    @Before
    fun keepTheStoredStateAndMakeTheFixture() {
        assumeTrue("The chooser is found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val installed = runCatching { context.packageManager.getPackageInfo(PLUGIN_PACKAGE, 0) }.isSuccess
        assumeTrue("3-Stack Archive is not installed", installed)
        assertTrue("3-Stack Archive is not authorized in Plugin Center", PluginTrustManager.isAuthorized(context, PLUGIN_PACKAGE))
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
        check(source.mkdirs() && target.mkdirs())
        ZipOutputStream(FileOutputStream(archive)).use { output ->
            output.putNextEntry(ZipEntry("$FOLDER/"))
            output.closeEntry()
            output.putNextEntry(ZipEntry("$FOLDER/$FOLDER_FILE"))
            output.write(FOLDER_TEXT.toByteArray())
            output.closeEntry()
            output.putNextEntry(ZipEntry(ROOT_FILE))
            output.write(ROOT_TEXT.toByteArray())
            output.closeEntry()
        }
        runBlocking { ExplorerActionRegistry.refresh(context) }
    }

    @After
    fun restoreTheStoredState() {
        restores.asReversed().forEach { it() }
        restores.clear()
        fixture.deleteRecursively()
        fixtureRoot.delete()
    }

    @Test
    fun theOtherPaneListsTheExtractedEntriesOnceTheExtractionEnds() {
        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(MultiColumnMode.SPLIT)
        store.write(MultiColumnGroup.PANES, false, 2)
        store.write(MultiColumnGroup.PANES, true, 2)
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            onMain { activity.findViewById<ViewPager>(R.id.viewpager).setCurrentItem(activity.filesItemIndex, false) }
            await("The page has the window focus", 15_000L) { activity.window.decorView.hasWindowFocus() }
            val container = onMain { activity.findViewById<MultiColumnPanes>(R.id.explorer_panes) }
            await("Two panes", 15_000L) { panes(container).size == 2 && !container.isLayoutRequested }
            val (first, second) = onMain { panes(container) }
            onMain {
                first.setExplorer(fixture.absolutePath, source.absolutePath)
                second.setExplorer(fixture.absolutePath, target.absolutePath)
            }
            await("Pane 1 lists the archive") { inDirectory(first, source) && names(first) == listOf(ARCHIVE_NAME) }
            await("Pane 2 shows the empty destination") { inDirectory(second, target) && names(second).isEmpty() }

            // Pane 1 opens the archive, selects both entries and taps "Extract". zh-CN: 第 1 栏打开压缩包, 选中两个条目并点按 "解压".
            onMain { first.openFileShortcut(archive.path) }
            await("3-Stack Archive opens the archive in pane 1", 30_000L) {
                val page = first.currentPage
                page is ArchiveExplorerPage && page.parent == null && !first.isRefreshing && names(first).sorted() == listOf(FOLDER, ROOT_FILE)
            }
            pressUntilSelected(first, ROOT_FILE)
            tap(nameView(first, FOLDER))
            val count = context.getString(R.string.text_selected_items, 2)
            await("\"$count\" in the toolbar of pane 1") {
                first.selectionToolbarView?.findViewById<TextView>(R.id.selection_count)?.text?.toString() == count
            }
            tap(onMain { toolbarButton(first, context.getString(R.string.text_extract)) })

            // The destination chooser: the directory of pane 2. zh-CN: 目标选择对话框: 第 2 栏的目录.
            await("The destination chooser opens") { windowViews().any { it is FileChooseListView } }
            onMain {
                windowViews().filterIsInstance<FileChooseListView>().last()
                    .setExplorer(Explorers.external(), ExplorerDirPage.createRoot(target))
            }
            await("The chooser shows the directory of pane 2") {
                windowViews().filterIsInstance<FileChooseListView>().lastOrNull()?.let {
                    !it.isRefreshing && it.currentDirectory.canonicalPath == target.canonicalPath
                } == true
            }
            clickText(context.getString(R.string.dialog_button_confirm))

            // The extraction ends; pane 2 lists what is on disk, with no refresh by the user.
            // zh-CN: 解压结束; 第 2 栏列出磁盘上的内容, 用户无需刷新.
            val extracted = awaitFile(ROOT_FILE)
            assertEquals(ROOT_TEXT, extracted.readText())
            assertEquals(FOLDER_TEXT, awaitFile(FOLDER_FILE).readText())
            val onDisk = target.list().orEmpty().sorted()
            assertTrue("Entries were extracted into $target", onDisk.isNotEmpty())
            await("Pane 2 lists the extracted entries $onDisk by itself", 30_000L) {
                inDirectory(second, target) && names(second).sorted() == onDisk
            }
            assertTrue("Pane 1 still shows the archive", onMain { first.currentPage is ArchiveExplorerPage })
        }
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private fun panes(container: MultiColumnPanes): List<ExplorerView> = container.panes.filterIsInstance<ExplorerView>()

    /** Called on the main thread. zh-CN: 在主线程调用. */
    private fun inDirectory(view: ExplorerView, dir: File): Boolean =
        view.currentPageState.page?.path == dir.absolutePath && !view.isRefreshing

    /** Called on the main thread. zh-CN: 在主线程调用. */
    private fun names(view: ExplorerView): List<String> {
        val manager = view.explorerItemManager
        return (0 until manager.groupCount()).map { manager.getDirItem(it).name } + (0 until manager.itemCount()).map { manager.getFileItem(it).name }
    }

    /** The button of the selection toolbar of [view] labeled [label] (main thread). zh-CN: [view] 多选工具栏中文字为 [label] 的按钮 (主线程). */
    private fun toolbarButton(view: ExplorerView, label: String): View {
        val actions = view.selectionToolbarView!!.findViewById<ViewGroup>(R.id.selection_actions)
        val buttons = (0 until actions.childCount).map(actions::getChildAt).filter { it.isShown && it.contentDescription != null }
        return buttons.firstOrNull { it.contentDescription.toString() == label && it.isEnabled }
            ?: error("No enabled button $label in ${buttons.map { it.contentDescription }}")
    }

    /** The name of the row named [name] of [view], in sight. zh-CN: [view] 中名为 [name] 的行的名称, 位于可见处. */
    private fun nameView(view: ExplorerView, name: String): View {
        var found: TextView? = null
        await("${view.paneIndex}: a row $name") {
            val list = view.explorerItemListView!!
            found = (0 until list.childCount).mapNotNull { list.getChildAt(it).findViewById<TextView>(R.id.name) }
                .firstOrNull { it.text?.toString() == name }
            found?.let { it.isShown && screenRect(it).height() == it.height } == true && !list.isLayoutRequested
        }
        return found!!
    }

    private fun tap(target: View) = touch(target, 40L)

    private fun longPress(target: View) = touch(target, ViewConfiguration.getLongPressTimeout() * 3L)

    /**
     * Long-presses the row [name] of [view] until its selection starts, up to three times: on a busy emulator the main
     * thread can take the down event so late that the press is over before the long-press timer runs out, and the row
     * then ignores it (it was still in the archive page and nothing else got the focus).
     * zh-CN: 长按 [view] 中名为 [name] 的行直到开始多选, 最多三次: 模拟器繁忙时主线程处理按下事件太晚, 长按计时未到按压就已结束,
     * 该行随之忽略这次按压 (仍在压缩包页面, 焦点也没有被别处取走).
     */
    private fun pressUntilSelected(view: ExplorerView, name: String) {
        repeat(3) { attempt ->
            longPress(nameView(view, name))
            val deadline = SystemClock.elapsedRealtime() + 5_000L
            while (SystemClock.elapsedRealtime() < deadline) {
                if (onMain { view.isSelectionToolbarShown }) return
                SystemClock.sleep(50L)
            }
            val state = onMain { "page ${view.currentPage.javaClass.simpleName}, focus ${view.rootView.hasWindowFocus()}" }
            Log.w(TAG, "Long press ${attempt + 1} on $name started no selection ($state)")
            assertTrue("Pane ${view.paneIndex} left the archive ($state)", onMain { view.currentPage is ArchiveExplorerPage && view.rootView.hasWindowFocus() })
        }
        throw AssertionError("Pane ${view.paneIndex} selects")
    }

    private fun touch(target: View, holdMs: Long) {
        instrumentation.waitForIdleSync()
        val point = onMain { screenRect(target).let { PointF(it.exactCenterX(), it.exactCenterY()) } }
        val down = SystemClock.uptimeMillis()
        inject(event(down, down, MotionEvent.ACTION_DOWN, point))
        SystemClock.sleep(holdMs)
        inject(event(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point))
        instrumentation.waitForIdleSync()
    }

    private fun screenRect(view: View): Rect {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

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

    /** The extracted file [name] anywhere under the destination. zh-CN: 目标目录下任意位置解压出的文件 [name]. */
    private fun awaitFile(name: String): File {
        val deadline = SystemClock.elapsedRealtime() + EXTRACTION_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            target.walkTopDown().firstOrNull { it.isFile && it.name == name && it.length() > 0 }?.let { return it }
            ForeignAnrDialog.dismiss(instrumentation.uiAutomation, hostLabel)
            SystemClock.sleep(200)
        }
        throw AssertionError("$name was not extracted into $target: ${target.walkTopDown().toList()}")
    }

    private fun clickText(text: String) = await("The button $text") {
        windowViews().filterIsInstance<TextView>()
            .lastOrNull { it.isShown && it.isEnabled && it.isClickable && it.text.toString() == text }
            ?.performClick() == true
    }

    private fun windowViews(): List<View> = WindowInspector.getGlobalWindowViews().filter { it.isShown }.flatMap(::descendants)

    private fun descendants(view: View): List<View> = buildList {
        add(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) addAll(descendants(view.getChildAt(index)))
    }

    /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
    private fun await(message: String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        do {
            if (onMain { runCatching(condition).getOrDefault(false) }) return
            ForeignAnrDialog.dismiss(instrumentation.uiAutomation, hostLabel)
            SystemClock.sleep(50L)
        } while (SystemClock.elapsedRealtime() < deadline)
        assertTrue(message, onMain(condition))
    }

    private fun <T> onMain(block: () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private companion object {
        const val TAG = "ExplorerArchiveRefreshTest"
        const val PLUGIN_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.stack.archive"
        const val ARCHIVE_NAME = "t54-sample.zip"
        const val FOLDER = "docs"
        const val FOLDER_FILE = "inner.txt"
        const val FOLDER_TEXT = "inside the folder"
        const val ROOT_FILE = "root.txt"
        const val ROOT_TEXT = "at the root"
        const val EXTRACTION_TIMEOUT_MS = 60_000L
    }
}
