package org.autojs.autojs.ui.companion.export

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.companion.CompanionPackReader
import org.autojs.autojs.ui.ActivityRecreationSupport
import org.autojs.autojs.ui.ActivityRecreationSupport.Path
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Failure
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Mode
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Step
import org.autojs.autojs.ui.settings.transfer.SettingsTransferActivity
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The export wizard of a companion pack on a device (ROADMAP P2.4 / P2.5), driven through its dialogs over "Manage
 * AutoJs6 settings" with clicks on their views (no system page is tapped, the page "create document" is only left with
 * Back):
 *
 * - every page keeps its step and choices when the page is recreated (in the process, and through the system server
 *   with "Don't keep activities"), every page goes back to the one before, and the estimated size follows the choices;
 * - the write of a state whose document is a file: done page with the size and counts, the pack reads back; cancelled
 *   midway it leaves no document and goes back to the name page; recreated midway it is written again and completes.
 *
 * zh-CN: 伴生包导出向导的设备测试 (ROADMAP P2.4 / P2.5), 在 "管理 AutoJs6 设置" 之上经对话框的视图点击驱动 (不点按任何系统页面, "创建文档"
 * 页面只用返回键离开): 每页在页面重建 (进程内, 以及经系统服务的 "不保留活动") 后保持步骤与选择, 每页都能返回上一页, 预计大小随选择变化; 文档为
 * 文件的状态写出: 完成页显示大小与计数, 包可读回; 中途取消不留下文档并回到名称页; 中途重建会重新写出并完成.
 */
@RunWith(AndroidJUnit4::class)
class CompanionPackExportWizardDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val support = ActivityRecreationSupport(instrumentation)
    private val activities = CopyOnWriteArrayList<Activity>()
    private val outputs = CopyOnWriteArrayList<File>()
    private val fixtureName = "aj6-companion-ui-test"
    private val fixture get() = File(WorkingDirectoryUtils.path, fixtureName)

    @Before
    fun setUp() {
        HiddenApiBypass.addHiddenApiExemptions("Landroid/view/WindowManagerGlobal")
        File(fixture, "main.js").apply { parentFile?.mkdirs() }.writeText("console.log('companion');\n".repeat(16_000)) // 400 KB: moves the estimate shown in tenths of MiB
        File(fixture, "project.json").writeText("""{"name": "companion-ui-test"}""")
        File(fixture, ".hidden").writeText("x")
    }

    @After
    fun tearDown() {
        support.onMain { activities.filterNot { it.isDestroyed }.forEach { it.finishAndRemoveTask() } }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(500)
        fixture.deleteRecursively()
        outputs.forEach { it.delete() }
        CompanionPackExportFragment.clearCache(context)
    }

    /* Pages. zh-CN: 页面. */

    @Test
    fun everyPageKeepsItsChoicesAcrossRecreationAndGoesBack() {
        var activity = launch()
        support.onMain { CompanionPackExportFragment.start(activity.supportFragmentManager) }

        // 1. Plugins: the estimate follows a tick and a mode switch, both survive a recreation.
        var dialog = awaitPage(activity, Step.PLUGINS)
        val facts = fragmentOf(activity)!!.facts!!
        val offered = facts.plugins.plugins
        assertEquals(offered.map { it.packageName }, state(activity).plugins!!.keys.toList())
        if (offered.isNotEmpty()) {
            val before = estimateOf(dialog)
            val first = offered.last()
            clickRow(dialog, first.installed.title)
            support.waitUntil("${first.packageName} should be unticked") { first.packageName !in state(activity).plugins!! }
            assertNotEquals(before, estimateOf(dialog))
            offered.firstOrNull { it.embeddable && it.packageName != first.packageName }?.let { plugin ->
                val embedded = estimateOf(dialog)
                clickRow(dialog, plugin.installed.title, R.id.companion_row_mode)
                support.waitUntil("${plugin.packageName} should be manifest-only") { state(activity).plugins!![plugin.packageName] == Mode.MANIFEST }
                assertNotEquals(embedded, estimateOf(dialog))
            }
        }
        val plugins = state(activity).plugins
        val pluginsEstimate = estimateOf(dialog)
        activity = recreate(Path.RECREATE, activity)
        dialog = awaitPage(activity, Step.PLUGINS)
        assertEquals(plugins, state(activity).plugins)
        assertEquals(pluginsEstimate, estimateOf(dialog))

        // 2. Settings (the steps of the settings export): Back returns to the plugins, forward writes the archive.
        press(dialog, DialogAction.POSITIVE)
        var settings = awaitSettingsPage(activity)
        clickRootButton(settings, "md_buttonDefaultNeutral")
        dialog = awaitPage(activity, Step.PLUGINS)
        assertEquals(plugins, state(activity).plugins)
        press(dialog, DialogAction.POSITIVE)
        settings = awaitSettingsPage(activity)
        activity = recreate(Path.DONT_KEEP_ACTIVITIES, activity)
        settings = awaitSettingsPage(activity)
        assertEquals(plugins, state(activity).plugins)
        leaveSettingsForward(activity, settings)

        // 3. Permissions: the accessibility switch and the ticks survive the system server; Back goes to the settings.
        dialog = awaitPage(activity, Step.PERMISSIONS)
        val accessibility = state(activity).accessibility == true
        clickRow(dialog, context.getString(R.string.companion_export_accessibility))
        support.waitUntil("The accessibility switch should flip") { state(activity).accessibility == !accessibility }
        val permissions = state(activity).permissions
        activity = recreate(Path.DONT_KEEP_ACTIVITIES, activity)
        dialog = awaitPage(activity, Step.PERMISSIONS)
        assertEquals(!accessibility, state(activity).accessibility)
        assertEquals(permissions, state(activity).permissions)
        press(dialog, DialogAction.NEUTRAL)
        leaveSettingsForward(activity, awaitSettingsPage(activity))
        dialog = awaitPage(activity, Step.PERMISSIONS)
        assertEquals(!accessibility, state(activity).accessibility)

        // 4. Files: ticking a folder counts its files (dot entries left out) and moves the estimate.
        press(dialog, DialogAction.POSITIVE)
        dialog = awaitPage(activity, Step.FILES)
        val noFiles = estimateOf(dialog)
        awaitRow(dialog, fixtureName)
        clickRow(dialog, fixtureName, R.id.companion_row_check)
        support.waitUntil("The fixture should be counted") { state(activity).let { it.files == listOf(fixtureName) && it.filesCount == 2 } }
        support.waitUntil("Next should wait for the count only") { support.onMain { dialog.getActionButton(DialogAction.POSITIVE).isEnabled } }
        assertNotEquals(noFiles, estimateOf(dialog))
        val filesBytes = state(activity).filesBytes
        activity = recreate(Path.RECREATE, activity)
        dialog = awaitPage(activity, Step.FILES)
        support.waitUntil("The count should come back") { state(activity).filesCount == 2 }
        assertEquals(filesBytes, state(activity).filesBytes)
        press(dialog, DialogAction.NEUTRAL)
        dialog = awaitPage(activity, Step.PERMISSIONS)
        press(dialog, DialogAction.POSITIVE)
        dialog = awaitPage(activity, Step.FILES)
        assertEquals(listOf(fixtureName), state(activity).files)

        // 5. AutoJs6 package: off at first; ticked it survives a recreation.
        support.waitUntil("Next") { support.onMain { dialog.getActionButton(DialogAction.POSITIVE).isEnabled } }
        press(dialog, DialogAction.POSITIVE)
        dialog = awaitPage(activity, Step.HOST)
        assertFalse(state(activity).includeHost)
        if (facts.host.carriable) {
            support.onMain { dialog.customView!!.findViewById<View>(R.id.companion_form_toggle).performClick() }
            support.waitUntil("The package should be ticked") { state(activity).includeHost }
            activity = recreate(Path.RECREATE, activity)
            dialog = awaitPage(activity, Step.HOST)
            assertTrue(state(activity).includeHost)
        }
        press(dialog, DialogAction.NEUTRAL)
        dialog = awaitPage(activity, Step.FILES)
        support.waitUntil("Next") { support.onMain { dialog.getActionButton(DialogAction.POSITIVE).isEnabled } }
        press(dialog, DialogAction.POSITIVE)
        dialog = awaitPage(activity, Step.HOST)

        // 6. Name: the typed name survives a recreation; Back returns to the package page.
        press(dialog, DialogAction.POSITIVE)
        dialog = awaitPage(activity, Step.NAME)
        support.onMain { dialog.customView!!.findViewById<EditText>(R.id.companion_form_name).setText("UI test pack") }
        support.waitUntil("The name should be kept") { state(activity).name == "UI test pack" }
        activity = recreate(Path.DONT_KEEP_ACTIVITIES, activity)
        dialog = awaitPage(activity, Step.NAME)
        assertEquals("UI test pack", support.onMain { dialog.customView!!.findViewById<EditText>(R.id.companion_form_name).text.toString() })
        press(dialog, DialogAction.NEUTRAL)
        dialog = awaitPage(activity, Step.HOST)
        press(dialog, DialogAction.POSITIVE)
        dialog = awaitPage(activity, Step.NAME)

        // The page "create document" opens with the default name; leaving it with Back returns to the name page.
        press(dialog, DialogAction.POSITIVE)
        support.waitUntil("The system page should open", 20_000) { state(activity).locationRequested && fragmentOf(activity)?.shownDialog == null && !isResumed(activity) }
        SystemClock.sleep(1500)
        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        dialog = awaitPage(activity, Step.NAME, 30_000)
        assertFalse(state(activity).locationRequested)
        assertEquals("UI test pack", state(activity).name)

        // Cancel ends the wizard and clears its cache.
        press(dialog, DialogAction.NEGATIVE)
        support.waitUntil("The wizard should end") { fragmentOf(activity) == null }
        assertFalse(CompanionPackExportFragment.cacheDir(context).exists())
    }

    /* Write. zh-CN: 写出. */

    @Test
    fun aWrittenPackShowsItsSizeAndCountsAndReadsBack() {
        val out = output("done")
        val activity = launch()
        support.onMain { CompanionPackExportFragment.start(activity.supportFragmentManager, writeState(out, includeHost = false)) }
        val done = awaitDialog(activity, context.getString(R.string.companion_export_done_title), 120_000)
        val written = state(activity).written!!
        assertTrue(out.isFile)
        assertEquals(out.length(), written.bytes)
        assertEquals(2, written.files)
        assertEquals(out.name, written.fileName)
        val texts = support.onMain { textsOf(done.customView!!) }
        assertTrue(texts.toString(), texts.any { it == CompanionExportText.size(written.bytes) })
        val verified = CompanionPackReader({ FileInputStream(out) }).verify(hashPackages = true)
        assertEquals(2, verified.manifest.files!!.entries.size)
        assertEquals(written.embedded, verified.manifest.plugins.count { it.apk != null })
        press(done, DialogAction.POSITIVE)
        support.waitUntil("The wizard should end") { fragmentOf(activity) == null }
    }

    @Test
    fun aWriteCancelledMidwayLeavesNoDocument() {
        val out = output("cancelled")
        val activity = launch()
        val heavy = writeState(out, includeHost = true)
        assumeTrue("A pack that takes a while to write is needed", heavyEnough(activity, heavy))
        support.onMain { CompanionPackExportFragment.start(activity.supportFragmentManager, heavy) }
        val progress = awaitDialog(activity, context.getString(R.string.companion_export_title), 60_000)
        support.waitUntil("The write should start") { out.length() > 0 || support.onMain { progress.currentProgress } > 0 }
        press(progress, DialogAction.NEGATIVE, dismissed = false)
        val failed = awaitDialog(activity, context.getString(R.string.companion_export_cancelled_title), 60_000)
        assertEquals(Failure.CANCELLED, state(activity).failure)
        assertTrue(state(activity).incompleteDeleted)
        assertFalse("The incomplete document should be deleted", out.exists())
        // Back returns to the name page, which asks for a location again.
        press(failed, DialogAction.NEUTRAL)
        val name = awaitPage(activity, Step.NAME)
        assertNull(state(activity).document)
        press(name, DialogAction.NEGATIVE)
        support.waitUntil("The wizard should end") { fragmentOf(activity) == null }
        assertFalse(out.exists())
    }

    @Test
    fun aWriteInterruptedByARecreationIsWrittenAgain() {
        val out = output("recreated")
        var activity = launch()
        val heavy = writeState(out, includeHost = true)
        assumeTrue("A pack that takes a while to write is needed", heavyEnough(activity, heavy))
        support.onMain { CompanionPackExportFragment.start(activity.supportFragmentManager, heavy) }
        awaitDialog(activity, context.getString(R.string.companion_export_title), 60_000)
        activity = recreate(Path.RECREATE, activity)
        val done = awaitDialog(activity, context.getString(R.string.companion_export_done_title), 180_000)
        assertEquals(out.length(), state(activity).written!!.bytes)
        CompanionPackReader({ FileInputStream(out) }).verify(hashPackages = true)
        press(done, DialogAction.POSITIVE)
        support.waitUntil("The wizard should end") { fragmentOf(activity) == null }
    }

    /* Helpers. zh-CN: 辅助方法. */

    private fun output(name: String) = File(context.getExternalFilesDir(null), "companion-ui-test-$name.aj6pack").also {
        it.delete()
        outputs += it
    }

    /** A state at the write step: every embeddable plugin embedded, the fixture, no settings, and [includeHost]. */
    private fun writeState(out: File, includeHost: Boolean): CompanionPackExportState {
        val facts = CompanionExportFacts(
            CompanionExportSources.installedPlugins(context), CompanionExportSources.hostApk(context), CompanionExportSources.permissionRows(context), false,
        )
        val plugins = CompanionPackExportState.initialPlugins(facts.plugins.plugins.map { it.packageName }, facts::embeddable)
        val files = org.autojs.autojs.core.companion.CompanionFileSelection.resolve(CompanionExportSources.workingDirectory(), listOf(fixtureName))
        return CompanionPackExportWizard.initialState().copy(
            step = Step.WRITE,
            plugins = plugins,
            permissions = emptyList(),
            accessibility = false,
            files = listOf(fixtureName),
            filesCount = files.count,
            filesBytes = files.bytes,
            includeHost = includeHost && facts.host.carriable,
            name = "UI test pack",
            locationRequested = true,
            document = Uri.fromFile(out).toString(),
        )
    }

    private fun heavyEnough(activity: Activity, state: CompanionPackExportState): Boolean {
        val host = CompanionExportSources.hostApk(activity)
        return state.includeHost && host.sizeBytes > 20L * 1024 * 1024
    }

    private fun launch(): SettingsTransferActivity {
        val monitor = instrumentation.addMonitor(SettingsTransferActivity::class.java.name, null, false)
        val launched = try {
            context.startActivity(Intent(context, SettingsTransferActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            instrumentation.waitForMonitorWithTimeout(monitor, 15_000) as? SettingsTransferActivity
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertNotNull("SettingsTransferActivity should launch", launched)
        activities += launched!!
        support.ensureResumed(launched)
        return launched
    }

    private fun recreate(path: Path, activity: SettingsTransferActivity): SettingsTransferActivity =
        support.recreate(path, activity, SettingsTransferActivity::class.java).also { activities += it }

    private fun isResumed(activity: Activity) = support.onMain {
        androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity) == androidx.test.runner.lifecycle.Stage.RESUMED
    }

    /** On the main thread only. */
    private fun fragmentNow(activity: SettingsTransferActivity): CompanionPackExportFragment? =
        activity.supportFragmentManager.findFragmentByTag(CompanionPackExportFragment.TAG) as? CompanionPackExportFragment

    private fun fragmentOf(activity: SettingsTransferActivity): CompanionPackExportFragment? = support.onMain { fragmentNow(activity) }

    private fun state(activity: SettingsTransferActivity): CompanionPackExportState = support.onMain { fragmentNow(activity)?.exportState } ?: throw AssertionError("No wizard state")

    private fun title(step: Step) = context.getString(R.string.companion_export_title_step, step.number, Step.PAGES)

    /** The dialog of [step] once it is shown with its title. */
    private fun awaitPage(activity: SettingsTransferActivity, step: Step, timeout: Long = 30_000): MaterialDialog {
        var found: MaterialDialog? = null
        support.waitUntil("The page $step should show", timeout) {
            found = support.onMain {
                fragmentNow(activity)?.takeIf { it.exportState?.step == step }?.shownDialog?.takeIf { it.isShowing && it.titleView.text.toString() == title(step) }
            }
            found != null
        }
        return found!!
    }

    private fun awaitDialog(activity: SettingsTransferActivity, title: String, timeout: Long): MaterialDialog {
        var found: MaterialDialog? = null
        support.waitUntil("A dialog \"$title\" should show", timeout) {
            found = support.onMain { fragmentNow(activity)?.shownDialog?.takeIf { it.isShowing && it.titleView.text.toString() == title } }
            found != null
        }
        return found!!
    }

    private fun press(dialog: MaterialDialog, action: DialogAction, dismissed: Boolean = true) {
        support.onMain { dialog.getActionButton(action).performClick() }
        if (dismissed) support.waitUntil("The dialog should close") { support.onMain { !dialog.isShowing } }
    }

    private fun estimateOf(dialog: MaterialDialog): String = support.onMain { dialog.customView!!.findViewById<TextView>(R.id.companion_page_estimate).text.toString() }

    private fun holderOf(dialog: MaterialDialog, title: String): View? = support.onMain {
        val list = dialog.customView!!.findViewById<RecyclerView>(R.id.companion_page_list)
        (0 until list.childCount).map { list.getChildAt(it) }.firstOrNull { it.findViewById<TextView>(R.id.companion_row_title)?.text?.toString() == title }
    }

    private fun awaitRow(dialog: MaterialDialog, title: String) = support.waitUntil("The row $title should show") { holderOf(dialog, title) != null }

    private fun clickRow(dialog: MaterialDialog, title: String, viewId: Int? = null) {
        val holder = holderOf(dialog, title) ?: run {
            // Scroll it into view first.
            support.onMain {
                val list = dialog.customView!!.findViewById<RecyclerView>(R.id.companion_page_list)
                val adapter = list.adapter!!
                for (i in 0 until adapter.itemCount) {
                    list.scrollToPosition(i)
                    list.measure(View.MeasureSpec.makeMeasureSpec(list.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(list.height, View.MeasureSpec.EXACTLY))
                    list.layout(list.left, list.top, list.right, list.bottom)
                    if ((0 until list.childCount).any { list.getChildAt(it).findViewById<TextView>(R.id.companion_row_title)?.text?.toString() == title }) break
                }
            }
            holderOf(dialog, title)
        } ?: throw AssertionError("No row $title")
        support.onMain { (if (viewId == null) holder else holder.findViewById(viewId)).performClick() }
    }

    /* The steps of the settings export are dialogs of their own: found among the windows. */

    private fun roots(): List<View> = support.onMain {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
        views.filterIsInstance<View>().filter { it.isShown }
    }

    private fun textsOf(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { textsOf(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun awaitSettingsPage(activity: SettingsTransferActivity): View {
        val title = context.getString(R.string.companion_export_title_settings)
        var found: View? = null
        support.waitUntil("The settings page should show", 30_000) {
            found = if (state(activity).step == Step.SETTINGS) roots().lastOrNull { root -> support.onMain { textsOf(root) }.contains(title) } else null
            found != null
        }
        return found!!
    }

    private fun clickRootButton(root: View, idName: String) {
        val id = context.resources.getIdentifier(idName, "id", context.packageName)
        support.onMain { root.findViewById<View>(id).performClick() }
    }

    /** Next on the category page, a password where the selection asks for one, until the permission page. */
    private fun leaveSettingsForward(activity: SettingsTransferActivity, page: View) {
        var root = page
        repeat(3) {
            val password = support.onMain { root.findViewById<EditText>(R.id.settings_password) }
            if (password != null) {
                support.onMain {
                    password.setText("companion-ui-test")
                    root.findViewById<EditText>(R.id.settings_password_confirm).setText("companion-ui-test")
                }
            }
            clickRootButton(root, "md_buttonDefaultPositive")
            var next: View? = null
            support.waitUntil("The settings should be left forward", 60_000) {
                if (state(activity).step == Step.PERMISSIONS) return@waitUntil true
                next = roots().lastOrNull { it !== root && support.onMain { textsOf(it) }.contains(context.getString(R.string.companion_export_title_settings)) }
                next != null
            }
            if (state(activity).step == Step.PERMISSIONS) return
            root = next!!
        }
        throw AssertionError("The settings were not left forward")
    }
}
