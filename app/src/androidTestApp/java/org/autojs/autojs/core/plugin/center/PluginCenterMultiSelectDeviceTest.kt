package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.AUTO_CHECK_OFF
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.AUTO_CHECK_ON
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.DISABLE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.ENABLE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.HIDE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.INSTALL
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.UNINSTALL
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction.UPDATE
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchRun
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchUninstall
import org.autojs.autojs.core.plugin.center.update.PluginUpdateAllDialog
import org.autojs.autojs.core.pref.keys.DialogStateKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.pager.ScrollControllableViewPager
import org.autojs.autojs.ui.widget.ColumnGridLayoutManager
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * The selection of the plugin lists and its batch actions (docs/plugin-center/ROADMAP.md section 10, P25.2 - P25.7) on
 * the real Activity and Fragment, with list snapshots published to the list model (no index download, no installed
 * plugin changes): a long press on a cell starts the selection in one column and in two, taps toggle, "Select all" and
 * Back work, a long press on the icon keeps its shortcut; the buttons follow what the selected plugins allow; each batch
 * action touches only the plugins it applies to, a cancelled prompt skips its plugin and failures go to the summary;
 * uninstalling goes one plugin after another through a replaceable launcher (no tap on the system dialog); on the
 * "Plugins" tab Back ends the selection before anything else and the floating button comes back.
 *
 * zh-CN: 插件列表的选择及其批量操作 (docs/plugin-center/ROADMAP.md 第 10 节, P25.2 - P25.7) 在真实 Activity 与 Fragment 上的测试, 列表快照直接发布到列表模型
 * (不下载索引, 不改变已安装的插件): 长按单元格在单列与 2 列下都进入选择, 点按切换, "全选" 与返回键可用, 长按图标保持其快捷方式; 按钮随所选插件变化;
 * 每项批量操作只作用于适用的插件, 在提示中取消只跳过该插件, 失败进入汇总; 卸载经可替换的启动步骤逐个进行 (不代点系统对话框);
 * "插件" 标签上返回键先结束选择, 悬浮按钮随后恢复.
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterMultiSelectDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    // An installed package that stays installed: the test APK, listed as "india". zh-CN: 一个始终已安装的包: 测试 APK, 列为 "india".
    private val testPackage: String = instrumentation.context.packageName

    // The stored state the tests change is removed before and after each of them, written at once (appendix B of the
    // roadmap: an apply() pending when the instrumentation process ends is lost).
    // zh-CN: 测试会改变的已保存状态在每个用例前后同步删除 (路线图附录 B: 仪器进程结束时尚未落盘的 apply() 会丢失).
    @Before
    @After
    fun removeTheStoredStateOfTheFixture() {
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.remove(commit = true)
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.remove(commit = true)
        DialogStateKeys.PLUGIN_BATCH_UNINSTALL_CONFIRM_PROMPT.remove(commit = true)
        DialogStateKeys.PLUGIN_BATCH_HIDE_CONFIRM_PROMPT.remove(commit = true)
        rows().forEach {
            PluginCenterKeys.UPDATE_CHECK.key(it.packageName).remove(commit = true)
            if (PluginVisibilityStore.isHidden(context, it.packageName)) PluginVisibilityStore.show(context, it.packageName)
        }
    }

    @Test
    fun aLongPressStartsTheSelectionInOneColumnAndInTwo() = listOf(1, 2).forEach { columns ->
        PluginCenterKeys.setColumnsSetting(false, columns)
        PluginCenterKeys.setColumnsSetting(true, columns)
        withCenter { page ->
            page.awaitRows(columns)
            val label = "$columns column(s)"

            // A long press on the icon keeps its shortcut (here: a toast, no launch page). zh-CN: 长按图标保持其快捷方式 (此处为提示, 没有启动页).
            val alphaIcon = page.cell("alpha").findViewById<View>(R.id.icon)
            page.onMain { assertTrue(alphaIcon.performLongClick()) }
            page.onMain { assertFalse("$label: the icon does not start a selection", page.fragment.isSelecting) }

            page.longPress("alpha")
            assertEquals(label, listOf("alpha"), page.selected())
            page.onMain { assertTrue("$label: the toolbar shows", page.toolbar().isShown) }
            page.tap("bravo")
            page.longPress("delta")
            assertEquals("$label: taps and long presses toggle while selecting", listOf("alpha", "bravo", "delta"), page.selected())
            page.tap("alpha")
            assertEquals(label, listOf("bravo", "delta"), page.selected())

            page.onMain { assertTrue(page.toolbar().selectAllView.performClick()) }
            assertEquals("$label: select all", rows().size, page.selected().size)
            page.onMain { assertTrue(page.toolbar().selectAllView.performClick()) }
            page.onMain { assertFalse("$label: deselect all ends it", page.fragment.isSelecting) }

            page.longPress("charlie")
            page.onMain { page.activity.onBackPressedDispatcher.onBackPressed() }
            page.onMain {
                assertFalse("$label: Back ends it", page.fragment.isSelecting)
                assertFalse("$label: Back did not close the page", page.activity.isFinishing)
            }
            page.longPress("charlie")
            page.onMain { assertTrue(page.toolbar().closeView.performClick()) }
            page.onMain { assertFalse("$label: Exit ends it", page.fragment.isSelecting) }
        }
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.remove(commit = true)
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.remove(commit = true)
    }

    @Test
    fun theButtonsFollowWhatTheSelectedPluginsAllow() = withAutoCheckSwitch(true) {
        withCenter { page ->
            page.awaitRows()
            page.longPress("bravo")
            page.assertEnabled("bravo (off)", ENABLE, UNINSTALL, HIDE, AUTO_CHECK_OFF)
            page.tap("alpha")
            page.assertEnabled("bravo, alpha (on, with an update)", ENABLE, DISABLE, UPDATE, UNINSTALL, HIDE, AUTO_CHECK_OFF)
            page.onMain { PluginUpdateCheckStore.setEnabled(packageOf("bravo"), false) }
            page.tap("delta")
            page.assertEnabled("an update check switched off", ENABLE, DISABLE, UPDATE, UNINSTALL, HIDE, AUTO_CHECK_ON, AUTO_CHECK_OFF)
            page.onMain {
                PluginCenterKeys.PLUGIN_CENTER_AUTO_CHECK_UPDATES.set(false, commit = true)
                // The switch reloads the list at once (onlinePrefListener): put the rows of the test back.
                // zh-CN: 该开关会立即重新加载列表 (onlinePrefListener): 换回测试用的行.
                page.start()
            }
            page.awaitRows()
            assertEquals("The listed plugins stay selected through the reload (T122)", listOf("bravo", "alpha", "delta"), page.selected())
            page.tap("delta")
            page.assertEnabled("the global switch off", ENABLE, DISABLE, UPDATE, UNINSTALL, HIDE)
            page.onMain { page.fragment.exitSelection() }

            page.longPress("charlie")
            page.tap("echo")
            page.assertEnabled("not installed, one of them downloadable", INSTALL)
            page.tap("charlie")
            page.assertEnabled("nothing downloadable")
        }
    }

    @Test
    fun disablingTouchesOnlyThePluginsThatAreOn() = withCenter { page ->
        page.awaitRows()
        page.select("alpha", "bravo", "echo")
        val report = page.run(DISABLE)
        assertEquals(DISABLE, report.action)
        assertEquals(PluginCenterBatchRun.Summary(1, 0, emptyList()), report.summary)
        assertEquals("bravo is off already, echo is not installed", 2, report.notApplicable)
        page.onMain {
            assertFalse("The selection ends as the action starts (Q223)", page.fragment.isSelecting)
            assertFalse(enablePreferences().getBoolean(enableKey(packageOf("alpha")), true))
        }
    }

    @Test
    fun aFailedEnablingGoesToTheSummaryAndACancelledPromptSkipsItsPlugin() = withCenter { page ->
        assumeTrue("Dialogs are found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        page.awaitRows()
        page.select("bravo", "foxtrot", "delta")
        val previous = page.report()
        page.onMain { page.fragment.runBatchActionForTest(ENABLE) }
        // bravo fails at once (not authorized, no fingerprint to grant); foxtrot asks for the authorization: cancel it.
        // zh-CN: bravo 立即失败 (未授权且没有可授予的指纹); foxtrot 请求授权: 取消.
        page.tapDialogButton(context.getString(R.string.text_authorize_plugin), context.getString(R.string.dialog_button_cancel))
        val report = page.awaitReport(previous)
        assertEquals(ENABLE, report.action)
        assertEquals(0, report.summary.done)
        assertEquals("foxtrot was skipped", 1, report.summary.skipped)
        assertEquals(listOf("bravo"), report.summary.failed.map { shortName(it.packageName) })
        assertEquals("delta is on already", 1, report.notApplicable)
        val title = context.getString(R.string.text_plugin_batch_summary_title)
        page.awaitDialogText(title, "bravo: ${context.getString(R.string.text_unavailable)}")
        page.tapDialogButton(title, context.getString(R.string.dialog_button_dismiss))
    }

    @Test
    fun uninstallingAsksOnceThenGoesOneAfterAnother() {
        val events = ArrayList<String>()
        val original = PluginCenterBatchUninstall.launcher
        PluginCenterBatchUninstall.launcher = PluginCenterBatchUninstall.Launcher { _, packageName, onReturned ->
            events += "launch ${shortName(packageName)}"
            Handler(Looper.getMainLooper()).postDelayed({
                events += "return ${shortName(packageName)}"
                onReturned()
            }, 200L)
        }
        try {
            withCenter { page ->
                page.awaitRows()
                page.select("alpha", "india", "echo")
                page.onMain { page.fragment.runBatchActionForTest(UNINSTALL) }
                page.onMain {
                    val prompt = page.fragment.batchPromptForTest
                    assertNotNull("One confirmation first (Q224)", prompt)
                    val content = prompt!!.contentView!!.text.toString()
                    assertTrue(content, content.contains("- alpha") && content.contains("- india") && !content.contains("echo"))
                    prompt.getActionButton(DialogAction.NEGATIVE).performClick()
                }
                page.onMain {
                    assertNull(page.fragment.batchPromptForTest)
                    assertEquals("Cancelled: nothing launched, the selection stays", emptyList<String>(), events)
                    assertTrue(page.fragment.isSelecting)
                }
                val previous = page.report()
                page.onMain { page.fragment.runBatchActionForTest(UNINSTALL) }
                page.onMain { page.fragment.batchPromptForTest!!.getActionButton(DialogAction.POSITIVE).performClick() }
                val report = page.awaitReport(previous)
                assertEquals(listOf("launch alpha", "return alpha", "launch india", "return india"), events)
                assertEquals(UNINSTALL, report.action)
                assertEquals("alpha is gone, india (still installed) was skipped", PluginCenterBatchRun.Summary(1, 1, emptyList()), report.summary)
                assertEquals(1, report.notApplicable)
            }
        } finally {
            PluginCenterBatchUninstall.launcher = original
        }
    }

    // "Do not show again" on the confirmation of batch uninstall and batch hide (P25.9 feedback): each action has its own
    // key, and once it is ticked the action runs without asking.
    // zh-CN: 批量卸载与批量隐藏的确认框支持 "不再提示" (P25.9 反馈): 每项操作各有一个键, 勾选后该操作不再询问直接执行.
    @Test
    fun aTickedDoNotShowAgainSkipsTheConfirmationOfThatActionOnly() {
        val events = ArrayList<String>()
        val original = PluginCenterBatchUninstall.launcher
        PluginCenterBatchUninstall.launcher = PluginCenterBatchUninstall.Launcher { _, packageName, onReturned ->
            events += "launch ${shortName(packageName)}"
            Handler(Looper.getMainLooper()).post { onReturned() }
        }
        try {
            withCenter { page ->
                page.awaitRows()
                page.select("alpha")
                var previous = page.report()
                page.onMain { page.fragment.runBatchActionForTest(UNINSTALL) }
                page.onMain {
                    val prompt = page.fragment.batchPromptForTest
                    assertNotNull("Asked the first time", prompt)
                    prompt!!.setPromptCheckBoxChecked(true)
                    assertFalse(DialogStateKeys.PLUGIN_BATCH_UNINSTALL_CONFIRM_PROMPT.get())
                    prompt.getActionButton(DialogAction.POSITIVE).performClick()
                }
                previous = page.awaitReport(previous)
                assertEquals(listOf("launch alpha"), events)

                page.select("alpha")
                page.onMain {
                    page.fragment.runBatchActionForTest(UNINSTALL)
                    assertNull("Not asked again after \"Do not show again\"", page.fragment.batchPromptForTest)
                }
                previous = page.awaitReport(previous)
                assertEquals(UNINSTALL, previous.action)
                assertEquals(listOf("launch alpha", "launch alpha"), events)

                page.select("delta")
                page.onMain {
                    page.fragment.runBatchActionForTest(HIDE)
                    val prompt = page.fragment.batchPromptForTest
                    assertNotNull("Hiding keeps its own confirmation", prompt)
                    prompt!!.getActionButton(DialogAction.NEGATIVE).performClick()
                    assertFalse(PluginVisibilityStore.isHidden(context, packageOf("delta")))
                }
                DialogStateKeys.PLUGIN_BATCH_HIDE_CONFIRM_PROMPT.set(false, commit = true)
                page.onMain {
                    page.fragment.runBatchActionForTest(HIDE)
                    assertNull(page.fragment.batchPromptForTest)
                }
                val report = page.awaitReport(previous)
                assertEquals(HIDE, report.action)
                assertEquals(PluginCenterBatchRun.Summary(1, 0, emptyList()), report.summary)
                page.onMain { assertTrue(PluginVisibilityStore.isHidden(context, packageOf("delta"))) }
            }
        } finally {
            PluginCenterBatchUninstall.launcher = original
        }
    }

    @Test
    fun hidingAndTheUpdateCheckSwitchesTouchOnlyTheSelectedPlugins() = withAutoCheckSwitch(true) {
        withCenter { page ->
            page.awaitRows()
            page.select("alpha", "delta", "echo")
            var report = page.run(AUTO_CHECK_OFF)
            assertEquals(PluginCenterBatchRun.Summary(2, 0, emptyList()), report.summary)
            assertEquals("echo is not installed", 1, report.notApplicable)
            page.onMain {
                assertFalse(PluginUpdateCheckStore.isEnabled(packageOf("alpha"), defaultEnabled = true))
                assertFalse(PluginUpdateCheckStore.isEnabled(packageOf("delta"), defaultEnabled = true))
                assertTrue(PluginUpdateCheckStore.isEnabled(packageOf("golf"), defaultEnabled = true))
            }
            page.select("alpha")
            report = page.run(AUTO_CHECK_ON)
            assertEquals(PluginCenterBatchRun.Summary(1, 0, emptyList()), report.summary)
            page.onMain { assertTrue(PluginUpdateCheckStore.isEnabled(packageOf("alpha"), defaultEnabled = true)) }

            page.select("delta", "echo")
            val previous = page.report()
            page.onMain { page.fragment.runBatchActionForTest(HIDE) }
            page.onMain { page.fragment.batchPromptForTest!!.getActionButton(DialogAction.POSITIVE).performClick() }
            report = page.awaitReport(previous)
            assertEquals(HIDE, report.action)
            assertEquals(PluginCenterBatchRun.Summary(1, 0, emptyList()), report.summary)
            assertEquals(1, report.notApplicable)
            page.onMain {
                assertTrue(PluginVisibilityStore.isHidden(context, packageOf("delta")))
                assertFalse(PluginVisibilityStore.isHidden(context, packageOf("echo")))
            }
            page.awaitCondition({ "delta is still listed" }) { page.adapter().items().none { it.packageName == packageOf("delta") } }
        }
    }

    @Test
    fun updatingOpensTheChecklistWithOnlyTheSelectedPluginsTicked() = withCenter { page ->
        page.awaitRows()
        page.awaitCondition({ "Updatable: ${page.fragment.updatableCount}" }) { page.fragment.updatableCount == 2 }
        page.select("alpha", "bravo")
        page.onMain { page.fragment.runBatchActionForTest(UPDATE) }
        page.awaitCondition({ "The checklist did not open" }) { page.checklist()?.isShowing == true }
        page.onMain {
            val shown = page.checklist()!!.shown()
            assertEquals(listOf("alpha", "golf"), shown.rows.map { shortName(it.packageName) })
            assertEquals("Only the selected update is ticked (T129)", listOf(true, false), shown.rows.map { it.ticked })
            assertFalse(page.fragment.isSelecting)
            page.checklist()!!.dismiss()
        }
    }

    @Test
    fun installingSkipsThePluginWhosePromptWasCancelled() = withCenter { page ->
        assumeTrue("Dialogs are found through WindowInspector (API 29)", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        page.awaitRows()
        page.select("hotel", "echo")
        page.assertEnabled("hotel can be downloaded, echo cannot", INSTALL)
        val previous = page.report()
        page.onMain { page.fragment.runBatchActionForTest(INSTALL) }
        // hotel needs a higher AutoJs6 version: the prompt before its download, cancelled. zh-CN: hotel 需要更高的 AutoJs6 版本: 下载前的提示, 取消.
        page.tapDialogButton(context.getString(R.string.text_prompt), context.getString(R.string.dialog_button_cancel))
        val report = page.awaitReport(previous)
        assertEquals(INSTALL, report.action)
        assertEquals("Nothing queued, hotel skipped", PluginCenterBatchRun.Summary(0, 1, emptyList()), report.summary)
        assertEquals("echo has no release", 1, report.notApplicable)
    }

    @Test
    fun onThePluginsTabBackEndsTheSelectionAndTheFloatingButtonComesBack() {
        val welcomeDone = MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.storedOrNull()
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var activity: FragmentActivity
                scenario.onActivity { activity = it }
                instrumentation.runOnMainSync { activity.findViewById<ScrollControllableViewPager>(R.id.viewpager).setCurrentItem(2, false) }
                var found: PluginCenterFragment? = null
                val deadline = SystemClock.uptimeMillis() + 20_000L
                while (found == null && SystemClock.uptimeMillis() < deadline) {
                    instrumentation.runOnMainSync { found = findFragment(activity.supportFragmentManager.fragments) }
                    if (found == null) SystemClock.sleep(200L)
                }
                val page = Page(activity, requireNotNull(found) { "No Plugin Center list on the tab" })
                page.onMain { page.start() }
                page.awaitRows()
                val fab = activity.findViewById<FloatingActionButton>(R.id.fab)
                page.awaitCondition({ "The floating button shows on the tab" }) { fab.isShown }

                page.longPress("alpha")
                page.awaitCondition({ "The floating button hides while selecting (T125)" }) { !fab.isShown }
                page.onMain { activity.onBackPressedDispatcher.onBackPressed() }
                page.onMain {
                    assertFalse("Back ends the selection first (T124)", page.fragment.isSelecting)
                    assertFalse(activity.isFinishing)
                }
                page.awaitCondition({ "The floating button comes back" }) { fab.isShown }

                page.longPress("alpha")
                page.onMain { activity.findViewById<ScrollControllableViewPager>(R.id.viewpager).setCurrentItem(0, false) }
                page.onMain { assertFalse("Leaving the tab ends the selection (T124)", page.fragment.isSelecting) }
            }
        } finally {
            MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(welcomeDone, commit = true)
        }
    }

    /**
     * The snackbars of the screen and the selection toolbar (docs/multi-column/ROADMAP.md P9.1, T64, T65): the page shows
     * none of its own while selecting (batch actions end the selection first and report with toasts), the snackbars of the
     * screen (a reminder, the "all done" of a wizard) show above the toolbar, which takes taps, and go back to the bottom
     * once it has gone.
     * zh-CN: 屏幕上的 snackbar 与选择工具栏 (docs/multi-column/ROADMAP.md P9.1, T64, T65): 页面自身在选择期间不显示 snackbar
     * (批量操作先结束选择, 以 toast 报告结果), 屏幕上的 snackbar (提醒, 向导的 "全部完成") 显示在工具栏上方, 工具栏照常响应点按,
     * 工具栏收起后回到底部.
     */
    @Test
    fun theSnackbarsOfTheScreenShowAboveTheSelectionToolbarWhichTakesTaps() = withCenter { page ->
        page.awaitRows()
        val content = page.activity.findViewById<ViewGroup>(android.R.id.content)
        fun show(text: String): Snackbar {
            lateinit var bar: Snackbar
            page.onMain { bar = ViewUtils.anchorSnackbar(Snackbar.make(content, text, Snackbar.LENGTH_INDEFINITE), content).also { it.show() } }
            return bar
        }

        // Without a toolbar: at the bottom. zh-CN: 没有工具栏: 位于底部.
        val first = show("mc-center-1")
        val bottom = page.awaitSnackSettled("mc-center-1")
        page.longPress("alpha")
        page.awaitToolbarInPlace()
        page.awaitSnackAbove("mc-center-1")
        page.onMain { first.dismiss() }
        page.awaitCondition({ "mc-center-1 went" }) { page.snackLayout("mc-center-1") == null }

        // Shown while selecting (WizardUi.showSnack, as the "all done" of a wizard): above it; "Select all" takes a tap.
        // zh-CN: 选择期间显示 (WizardUi.showSnack, 如向导的 "全部完成"): 位于其上方; "全选" 照常响应点按.
        page.onMain { WizardUi.showSnack(page.activity, "mc-center-2") }
        page.awaitSnackSettled("mc-center-2")
        page.awaitSnackAbove("mc-center-2")
        page.tapOnScreen(page.toolbar().selectAllView)
        page.awaitCondition({ "\"Select all\" took the tap: ${page.fragment.selectedPackageNamesForTest}" }) {
            page.fragment.selectedPackageNamesForTest.size == rows().size
        }

        // The toolbar goes: back to the bottom (T65). zh-CN: 工具栏收起: 回到底部 (T65).
        val third = show("mc-center-3")
        page.awaitSnackAbove("mc-center-3")
        page.onMain { assertTrue(page.toolbar().closeView.performClick()) }
        page.awaitCondition({ "mc-center-3 at ${page.snackLayout("mc-center-3")?.let(::screenRect)}, not back at $bottom" }) {
            val layout = page.snackLayout("mc-center-3") ?: return@awaitCondition false
            val now = screenRect(layout)
            !page.fragment.isSelecting && layout.translationY == 0f && !layout.isLayoutRequested &&
                    abs(now.top - bottom.top) <= 1 && abs(now.bottom - bottom.bottom) <= 1
        }
        page.onMain { third.dismiss() }
    }

    private fun screenRect(view: View): Rect {
        val location = IntArray(2).also(view::getLocationOnScreen)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    // The fixture. zh-CN: 测试夹具.

    private fun packageOf(name: String) = if (name == "india") testPackage else PREFIX + name

    private fun shortName(packageName: String) = if (packageName == testPackage) "india" else packageName.removePrefix(PREFIX)

    private fun enablePreferences() = context.getSharedPreferences("plugin_center_enable_state", Context.MODE_PRIVATE)

    private fun enableKey(packageName: String) = "key_\$_enabled_plugin_\$_$packageName"

    private fun withAutoCheckSwitch(enabled: Boolean, block: () -> Unit) {
        val key = PluginCenterKeys.PLUGIN_CENTER_AUTO_CHECK_UPDATES
        val saved = key.getOrNull()
        key.set(enabled, commit = true)
        try {
            block()
        } finally {
            if (saved == null) key.remove(commit = true) else key.set(saved, commit = true)
        }
    }

    private fun withCenter(block: (Page) -> Unit) {
        val preferences = enablePreferences()
        val keys = rows().map { enableKey(it.packageName) }
        val saved = keys.associateWith { preferences.all[it] as? Boolean }
        try {
            ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
                lateinit var page: Page
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.executePendingTransactions()
                    page = Page(activity, activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment)
                    page.start()
                }
                block(page)
            }
        } finally {
            preferences.edit().apply {
                saved.forEach { (key, value) -> if (value == null) remove(key) else putBoolean(key, value) }
            }.commit()
        }
    }

    private fun findFragment(fragments: List<Fragment>): PluginCenterFragment? {
        fragments.forEach { fragment ->
            if (fragment is PluginCenterFragment && fragment.view != null) return fragment
            if (fragment.isAdded) findFragment(fragment.childFragmentManager.fragments)?.let { return it }
        }
        return null
    }

    private inner class Page(val activity: FragmentActivity, val fragment: PluginCenterFragment) {

        private lateinit var model: PluginCenterViewModel

        /** Stops the discovery and lists the rows of the fixture (main thread). zh-CN: 停止发现并列出夹具的行 (主线程). */
        @Suppress("UNCHECKED_CAST")
        fun start() {
            model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
            (field(model, "loadJob") as? Job)?.cancel()
            fragment.setFilterState(PluginFilterStore.defaultFilterState())
            (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = rows()
        }

        // ActivityScenario.onActivity would wait for an idle main thread first; the tab page keeps it busier.
        // zh-CN: ActivityScenario.onActivity 会先等待主线程空闲; 标签页让主线程更忙.
        fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

        fun list(): RecyclerView = fragment.requireView().findViewById(R.id.plugin_center_recycler_view)

        fun adapter(): PluginCenterItemAdapter = list().adapter as PluginCenterItemAdapter

        fun toolbar() = fragment.selectionToolbarForTest!!

        fun checklist(): PluginUpdateAllDialog? = field(fragment, "updateAllChecklist") as? PluginUpdateAllDialog

        /**
         * All the rows are listed, in [columns] when given, tightened to what the list holds (multi-column P1.1: a fixed 2 is 1
         * column on a 360dp phone, whose list is narrower than two cells of 180dp).
         * zh-CN: 全部行都已列出; 给出 [columns] 时按该列数, 并收紧到列表容得下的列数 (多列 P1.1: 360dp 手机的列表窄于两个 180dp
         * 单元格, 固定 2 列在那里是 1 列).
         */
        fun awaitRows(columns: Int? = null) = awaitCondition({
            "Rows ${adapter().items().size}, cells ${list().childCount}, columns ${(list().layoutManager as ColumnGridLayoutManager).columns}" +
                    (columns?.let { ", expected ${expectedColumns(list(), it)}" } ?: "")
        }) {
            val list = list()
            adapter().items().size == rows().size && list.childCount > 0 &&
                    (columns == null || (list.layoutManager as ColumnGridLayoutManager).columns == expectedColumns(list, columns))
        }

        private fun expectedColumns(list: RecyclerView, columns: Int) = PluginCenterColumns.policy.columns(
            list.width, list.paddingLeft, list.paddingRight, list.resources.displayMetrics.density, columns,
        )

        fun cell(name: String): View {
            var position = -1
            onMain {
                position = adapter().items().indexOfFirst { it.packageName == packageOf(name) }
                if (position >= 0) list().scrollToPosition(position)
            }
            assertTrue("No row $name", position >= 0)
            var view: View? = null
            awaitCondition({ "No cell for $name" }) {
                view = list().findViewHolderForAdapterPosition(position)?.itemView?.takeIf { it.isLaidOut }
                view != null
            }
            return view!!
        }

        fun longPress(name: String) {
            val cell = cell(name)
            onMain { assertTrue("Long press on $name", cell.performLongClick()) }
        }

        fun tap(name: String) {
            val cell = cell(name)
            onMain { assertTrue("Tap on $name", cell.performClick()) }
        }

        /** Starts a selection of exactly [names]. zh-CN: 开始一个恰好包含 [names] 的选择. */
        fun select(vararg names: String) {
            onMain { fragment.exitSelection() }
            names.forEachIndexed { index, name -> if (index == 0) longPress(name) else tap(name) }
            assertEquals(names.toList(), selected())
        }

        fun selected(): List<String> {
            var names = emptyList<String>()
            onMain { names = fragment.selectedPackageNamesForTest.map(::shortName) }
            return names
        }

        /** Exactly [enabled] can be tapped, as buttons or in "More". zh-CN: 恰好 [enabled] 可以点按, 无论是按钮还是 "更多" 中的菜单项. */
        fun assertEnabled(label: String, vararg enabled: PluginCenterBatchAction) {
            val shown = LinkedHashMap<PluginCenterBatchAction, Boolean>()
            onMain {
                val toolbar = toolbar()
                PluginCenterBatchAction.entries.forEach { action -> toolbar.actionButtonView(action)?.let { shown[action] = it.isEnabled } }
                toolbar.showMoreForTest()
                val menu = toolbar.shownMoreMenu!!.menu
                for (i in 0 until menu.size()) {
                    val item = menu.getItem(i)
                    val action = PluginCenterBatchAction.entries.first { context.getString(it.labelRes) == item.title.toString() }
                    shown[action] = item.isEnabled
                }
                toolbar.shownMoreMenu?.dismiss()
            }
            assertEquals("$label: every action is a button or in \"More\"", PluginCenterBatchAction.entries.toSet(), shown.keys)
            assertEquals(label, enabled.toSet(), shown.filterValues { it }.keys)
        }

        fun report(): PluginCenterFragment.BatchReport? {
            var report: PluginCenterFragment.BatchReport? = null
            onMain { report = fragment.lastBatchReport }
            return report
        }

        fun awaitReport(previous: PluginCenterFragment.BatchReport?): PluginCenterFragment.BatchReport {
            awaitCondition({ "The batch action did not finish" }) { fragment.lastBatchReport.let { it != null && it !== previous } }
            return report()!!
        }

        /** Runs [action], which asks nothing, on the selection. zh-CN: 对当前选择执行不询问的 [action]. */
        fun run(action: PluginCenterBatchAction): PluginCenterFragment.BatchReport {
            val previous = report()
            onMain { fragment.runBatchActionForTest(action) }
            return awaitReport(previous).also { assertEquals(action, it.action) }
        }

        /** Taps [button] of the dialog titled [title]. zh-CN: 点按标题为 [title] 的对话框中的 [button]. */
        fun tapDialogButton(title: String, button: String) = awaitCondition({ "No dialog \"$title\" with \"$button\"" }) {
            val root = dialogRoot(title) ?: return@awaitCondition false
            val view = findText(root) { it.text.toString().equals(button, ignoreCase = true) } ?: return@awaitCondition false
            view.performClick()
        }

        fun awaitDialogText(title: String, text: String) = awaitCondition({ "No \"$text\" in the dialog \"$title\"" }) {
            dialogRoot(title)?.let { root -> findText(root) { it.text.toString() == text } } != null
        }

        private fun dialogRoot(title: String): View? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            val page = activity.window.decorView
            return WindowInspector.getGlobalWindowViews().lastOrNull { root ->
                root !== page && root.isShown && findText(root) { it.text.toString() == title } != null
            }
        }

        private fun findText(view: View, predicate: (TextView) -> Boolean): TextView? {
            if (view is TextView && view.isShown && predicate(view)) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) findText(view.getChildAt(i), predicate)?.let { return it }
            return null
        }

        fun selectionToolbarView(): View = fragment.requireView().findViewById(R.id.plugin_center_selection)

        fun awaitToolbarInPlace() = awaitCondition({ "The selection toolbar is in place" }) {
            val view = selectionToolbarView()
            toolbar().isShown && view.isShown && view.translationY == 0f && !view.isLayoutRequested
        }

        // The snackbar: the child of the coordinator (or of the content) that holds [text].
        // zh-CN: snackbar: coordinator (或内容视图) 中包含 [text] 的子视图.
        fun snackLayout(text: String): View? {
            val label = findText(activity.window.decorView) {
                it.id == com.google.android.material.R.id.snackbar_text && it.isShown && it.text.toString() == text
            } ?: return null
            var current: View = label
            while (true) {
                val parent = current.parent as? ViewGroup ?: return null
                if (parent is CoordinatorLayout || parent.id == android.R.id.content) return current
                current = parent
            }
        }

        /**
         * The snackbar showing [text], in place and no longer moving; its place on the screen.
         * zh-CN: 显示 [text] 的 snackbar 已到位且不再移动; 返回其屏幕位置.
         */
        fun awaitSnackSettled(text: String): Rect {
            var last: Rect? = null
            var stable = 0
            awaitCondition({ "No settled snackbar \"$text\" (last at $last)" }, 15_000L) {
                val now = snackLayout(text)?.takeIf { it.translationY == 0f && !it.isLayoutRequested }?.let(::screenRect)
                stable = if (now != null && now == last) stable + 1 else 0
                last = now
                stable >= 3
            }
            return last!!
        }

        fun awaitSnackAbove(text: String) = awaitCondition({
            "\"$text\" at ${snackLayout(text)?.let(::screenRect)}, the toolbar at ${screenRect(selectionToolbarView())}"
        }) {
            val layout = snackLayout(text) ?: return@awaitCondition false
            layout.translationY == 0f && !layout.isLayoutRequested && screenRect(layout).bottom <= screenRect(selectionToolbarView()).top
        }

        /** A tap of a finger at the middle of [target], through the input of the screen. zh-CN: 经屏幕输入在 [target] 中央点按一次. */
        fun tapOnScreen(target: View) {
            var x = 0f
            var y = 0f
            onMain { screenRect(target).let { x = it.exactCenterX(); y = it.exactCenterY() } }
            val down = SystemClock.uptimeMillis()
            inject(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
            SystemClock.sleep(40L)
            inject(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0))
        }

        private fun inject(event: MotionEvent) {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                assertTrue("The tap reached the screen", instrumentation.uiAutomation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }

        /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
        fun awaitCondition(message: () -> String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            do {
                var met = false
                onMain { met = condition() }
                if (met) return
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

        private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
    }

    private fun rows() = listOf(
        updatable("alpha"),
        installed("bravo", enabled = false).also { it.authorizedState = PluginAuthorizedState.REQUIRED },
        uninstalled("charlie", release = true),
        installed("delta"),
        uninstalled("echo", release = false),
        installed("foxtrot", enabled = false).also {
            it.authorizedState = PluginAuthorizedState.REQUIRED
            it.signingFingerprintSha256 = "AB".repeat(32)
        },
        updatable("golf"),
        uninstalled("hotel", release = true, requiresHostVersion = 999_999_999L),
        installed("india"),
    )

    private fun installed(name: String, enabled: Boolean = true) = PluginCenterItem(
        title = name, packageName = packageOf(name), versionName = "1.0", versionCode = 10L, isInstalled = true, isEnabled = enabled,
        lastUpdateTime = 100, source = PluginIndexSource.OFFICIAL,
    )

    private fun updatable(name: String) = installed(name).copy(
        updatableVersionName = "2.0", updatableVersionCode = 20L, updatableApkUrl = "https://example.com/$name-2.0.apk",
        updatableApkSha256 = "a".repeat(64), updatableApkSizeBytes = 1_000_000L,
    )

    private fun uninstalled(name: String, release: Boolean, requiresHostVersion: Long? = null) = PluginCenterItem(
        title = name, packageName = packageOf(name), versionName = "1.0", versionCode = 10L, isInstalled = false, lastUpdateTime = 100,
        source = PluginIndexSource.OFFICIAL, requiresHostVersion = requiresHostVersion,
        installableApkUrl = if (release) "https://example.com/$name-1.0.apk" else null,
        installableApkSha256 = if (release) "b".repeat(64) else null,
        installableApkSizeBytes = if (release) 1_000_000L else null,
    )

    private companion object {
        const val PREFIX = "org.autojs.autojs6.test.multiselect."
    }
}
