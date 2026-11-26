package org.autojs.autojs.ui

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.batchrename.AndroidBatchRenameEnvironment
import org.autojs.autojs.core.plugin.center.PluginCenterServiceHosts
import org.autojs.autojs.core.plugin.explorer.ExplorerActionPluginHost
import org.autojs.autojs.core.pref.archive.AndroidSettingsAutoBackup
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup
import org.autojs.autojs.external.ScriptIntents
import org.autojs.autojs.model.explorer.ExplorerChangeEvent
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.ExplorerRefreshNotifier
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.ui.common.ScriptLoopDialog
import org.autojs.autojs.ui.explorer.ExplorerView
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.settings.AboutActivity
import org.autojs.autojs.ui.settings.transfer.SettingsTransferActivity
import org.autojs.autojs.ui.storage.VersionHistoryActivity
import org.autojs.autojs.ui.timing.TimedTaskSettingActivity
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import org.greenrobot.eventbus.Subscribe
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Exercises the host file pages after the file manager, the version history and trash pages, the date and time picker
 * library and the settings import and backup left the packaged app template (docs/inrt-slim/ROADMAP.md P6.14 / P6.17),
 * driven by `tools/inrt-slim/host_pages_check.py --suite host-files`: the registrations of the app flavor (the workspace
 * refresh of [ExplorerRefreshNotifier], the Explorer Action host of [PluginCenterServiceHosts], the automatic settings
 * backups started by its start-up maintenance), the workspace refresh through the notifier and through the Batch Rename
 * environment (from a worker thread, as after a batch rename), new and rename through the Explorer model, the file page
 * of the home page refreshing its list after a new file, a batch rename and a delete in the working directory (skipped
 * when the working directory is not writable), the script loop dialog, the version history page, the date and time
 * pickers of the timed task page, the settings transfer page and an operation backup of the settings. Each check goes to
 * `files/inrt-slim-host-files.json` of the host with its time, so one failing does not hide the others. Everything the run
 * creates is removed.
 *
 * zh-CN: 文件管理器, 版本历史与回收站页面, 日期时间选择器库与设置导入备份离开打包应用模板之后 (docs/inrt-slim/ROADMAP.md P6.14 /
 * P6.17), 逐项检验宿主的文件相关页面, 由 `tools/inrt-slim/host_pages_check.py --suite host-files` 驱动: app 风味的登记
 * ([ExplorerRefreshNotifier] 的工作区刷新, [PluginCenterServiceHosts] 的 Explorer Action 宿主, 启动维护开始的设置自动备份),
 * 经通知器与经 Batch Rename 环境 (在工作线程, 与批量重命名之后相同) 的工作区刷新, 经 Explorer 模型的新建与重命名, 主页的文件页在工作目录
 * 中新建文件, 批量重命名与删除之后刷新列表 (工作目录不可写时跳过), 脚本循环对话框, 版本历史页, 定时任务页的日期与时间选择器,
 * 设置迁移页, 以及一次设置的操作后备份. 每项结果连同耗时写入宿主的 `files/inrt-slim-host-files.json`, 一项失败不会掩盖其他项.
 * 运行产生的内容全部删除.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
class HostFilesSmokeDeviceTest {

    private class Skipped(message: String) : Exception(message)

    /** Records the changes posted to the event bus of the explorers. zh-CN: 记录发到 Explorer 事件总线上的变化. */
    class ChangeRecorder {
        val events = CopyOnWriteArrayList<ExplorerChangeEvent>()

        @Subscribe
        fun onExplorerChange(event: ExplorerChangeEvent) {
            events.add(event)
        }

        fun count(action: Int) = events.count { it.action == action }
    }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val recorder = ChangeRecorder()

    @Test
    fun hostFilesWork() {
        val results = JSONObject()
        fun record(name: String, check: () -> String) {
            val started = SystemClock.elapsedRealtime()
            val result = JSONObject()
            try {
                result.put("detail", check()).put("ok", true)
            } catch (e: Skipped) {
                result.put("detail", e.message).put("ok", true).put("skipped", true)
            } catch (t: Throwable) {
                result.put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}".take(400))
            }
            results.put(name, result.put("ms", SystemClock.elapsedRealtime() - started))
        }
        val root = File(context.getExternalFilesDir(null), WORK_DIR).apply { deleteRecursively(); check(mkdirs()) }
        Explorers.workspace().registerChangeListener(recorder)
        try {
            record("registrations") { registrations() }
            record("refreshNotifier") { refreshNotifier() }
            record("batchRenameRefresh") { batchRenameRefresh(root) }
            record("explorerNewRename") { explorerNewRename(root) }
            record("filePage") { filePage() }
            record("scriptLoopDialog") { scriptLoopDialog(root) }
            record("versionHistory") { opens(Intent(context, VersionHistoryActivity::class.java)) }
            record("timedTaskPickers") { timedTaskPickers(root) }
            record("settingsTransfer") { opens(SettingsTransferActivity.intent(context)) }
            record("settingsBackup") { settingsBackup() }
        } finally {
            Explorers.workspace().unregisterChangeListener(recorder)
            root.deleteRecursively()
        }
        val output = File(context.getExternalFilesDir(null), RESULT)
        output.writeText(results.toString(2))
        val failed = results.keys().asSequence().filterNot { results.getJSONObject(it).getBoolean("ok") }.toList()
        assertTrue("checks that failed: $failed (details in $output)", failed.isEmpty())
    }

    private fun registrations(): String {
        val listener = ExplorerRefreshNotifier::class.java.getDeclaredField("listener").apply { isAccessible = true }.get(null)
        checkNotNull(listener) { "no workspace refresh is registered" }
        checkNotNull(PluginCenterServiceHosts[ExplorerActionPluginHost.ACTION_EXPLORER_ACTION]) { "no Explorer Action host is registered" }
        // The start-up maintenance runs on its own thread shortly after the app starts.
        // zh-CN: 启动维护在应用启动后不久于单独的线程中运行.
        val subscription = AndroidSettingsAutoBackup::class.java.getDeclaredField("subscription").apply { isAccessible = true }
        check(waitUntil(DIALOG_TIMEOUT_MS) { subscription.get(null) != null }) { "the automatic settings backups did not start" }
        return "workspace refresh, Explorer Action host, automatic settings backups"
    }

    private fun refreshNotifier(): String {
        val before = recorder.count(ExplorerChangeEvent.ALL)
        instrumentation.runOnMainSync { ExplorerRefreshNotifier.refreshWorkspace() }
        check(recorder.count(ExplorerChangeEvent.ALL) == before + 1) { "no EVENT_ALL after refreshWorkspace()" }
        return "EVENT_ALL posted"
    }

    private fun batchRenameRefresh(root: File): String {
        val before = recorder.count(ExplorerChangeEvent.ALL)
        val worker = Thread { AndroidBatchRenameEnvironment(context.applicationContext).notifyChanged(listOf(root)) }
        worker.start()
        worker.join()
        check(waitUntil { recorder.count(ExplorerChangeEvent.ALL) > before }) { "no EVENT_ALL after notifyChanged() from a worker thread" }
        return "EVENT_ALL posted to the main thread"
    }

    private fun explorerNewRename(root: File): String {
        val explorer = Explorers.workspace()
        val page = ExplorerDirPage(root, null)
        val file = File(root, NEW_NAME).apply { writeText("console.log('inrt-slim host files');\n") }
        val item = ExplorerFileItem(file, page)
        instrumentation.runOnMainSync { explorer.notifyItemCreated(item) }
        check(recorder.events.any { it.action == ExplorerChangeEvent.CREATE && it.item?.path == file.path }) { "no CREATE event" }
        val renamed = item.rename(RENAMED_NAME)
        check(!file.exists() && File(root, RENAMED_NAME).isFile) { "the file was not renamed on disk" }
        instrumentation.runOnMainSync { explorer.notifyItemChanged(item, renamed) }
        check(recorder.events.any { it.action == ExplorerChangeEvent.CHANGE && it.newItem?.path == renamed.path }) { "no CHANGE event" }
        val names = explorer.fetchChildren(ExplorerDirPage(root, null)).blockingGet().map { it.name }
        check(names == listOf(RENAMED_NAME)) { "children are $names" }
        return "CREATE, rename on disk, CHANGE, children $names"
    }

    private fun filePage(): String = ActivityScenario.launch(MainActivity::class.java).use { scenario ->
        var view: ExplorerView? = null
        check(waitUntil(OPEN_TIMEOUT_MS) {
            scenario.onActivity { view = find(it.window.decorView) { v -> v is ExplorerView && v.isShown } as? ExplorerView }
            view != null
        }) { "the file page did not show" }
        val directory = File(WorkingDirectoryUtils.path)
        val probe = File(directory, "$LIST_PREFIX${SystemClock.uptimeMillis()}.js")
        val renamed = File(directory, probe.name.replace(".js", "-renamed.js"))
        val writable = runCatching { directory.isDirectory && probe.createNewFile() }.getOrDefault(false)
        if (!writable) throw Skipped("file page shown; ${directory.path} is not writable, so the list refresh is not checked")
        try {
            fun shows(name: String): Boolean {
                var shown = false
                scenario.onActivity { shown = name in texts(view!!) }
                return shown
            }
            instrumentation.runOnMainSync { ExplorerRefreshNotifier.refreshWorkspace() }
            check(waitUntil { shows(probe.name) }) { "the new file is not listed after the refresh" }
            check(probe.renameTo(renamed)) { "the file could not be renamed" }
            AndroidBatchRenameEnvironment(context.applicationContext).notifyChanged(listOf(directory))
            check(waitUntil { shows(renamed.name) && !shows(probe.name) }) { "the list did not follow the batch rename" }
            check(renamed.delete()) { "the file could not be deleted" }
            instrumentation.runOnMainSync { ExplorerRefreshNotifier.refreshWorkspace() }
            check(waitUntil { !shows(renamed.name) }) { "the deleted file is still listed" }
        } finally {
            probe.delete()
            renamed.delete()
            instrumentation.runOnMainSync { ExplorerRefreshNotifier.refreshWorkspace() }
        }
        "file page lists a new file, follows a batch rename and a delete"
    }

    private fun scriptLoopDialog(root: File): String {
        val script = File(root, "loop.js").apply { writeText("console.log('inrt-slim loop');\n") }
        return ActivityScenario.launch(AboutActivity::class.java).use { scenario ->
            SystemClock.sleep(SETTLE_MS)
            val before = roots()
            scenario.onActivity { ScriptLoopDialog(it, ScriptFile(script)).show() }
            waitForRoot(before) { it.findViewById<View>(R.id.loop_times) != null } ?: throw AssertionError("the dialog did not show")
            dismissTopWindow()
            "dialog shown"
        }
    }

    private fun timedTaskPickers(root: File): String {
        val script = File(root, "timed.js").apply { writeText("console.log('inrt-slim timed');\n") }
        val intent = Intent(context, TimedTaskSettingActivity::class.java).putExtra(ScriptIntents.EXTRA_KEY_PATH, script.path)
        return ActivityScenario.launch<TimedTaskSettingActivity>(intent).use { scenario ->
            SystemClock.sleep(SETTLE_MS)
            check(scenario.state == Lifecycle.State.RESUMED) { "the timed task page is ${scenario.state}" }
            val pickers = listOf(R.id.disposable_task_time to "TimedTaskTimePickerDialog", R.id.disposable_task_date to "TimedTaskDatePickerDialog")
            for ((id, tag) in pickers) {
                scenario.onActivity { it.findViewById<View>(id).performClick() }
                fun picker(activity: FragmentActivity) = activity.supportFragmentManager.findFragmentByTag(tag) as? DialogFragment
                var shown = false
                check(waitUntil(DIALOG_TIMEOUT_MS) {
                    scenario.onActivity { shown = picker(it)?.dialog?.isShowing == true }
                    shown
                }) { "$tag did not show" }
                scenario.onActivity { picker(it)?.dismissAllowingStateLoss() }
                SystemClock.sleep(SETTLE_MS / 3)
            }
            pickers.joinToString { it.second }
        }
    }

    private fun settingsBackup(): String {
        val outcome = AndroidSettingsAutoBackup.afterOperation(context)
        return when (outcome) {
            is SettingsAutoBackup.Outcome.Written -> {
                val file = outcome.backup.file
                check(file.isFile && file.length() > 0) { "${file.name} is missing or empty" }
                file.delete()
                "operation backup written and removed (${file.name})"
            }
            SettingsAutoBackup.Outcome.Off -> throw Skipped("the operation backup is switched off")
            is SettingsAutoBackup.Outcome.Failed -> {
                val directory = AndroidSettingsAutoBackup.directory()
                if (!(directory.parentFile?.canWrite() ?: false)) throw Skipped("${directory.path} is not writable: ${outcome.error.message}")
                throw AssertionError("the operation backup failed: ${outcome.error.message}")
            }
        }
    }

    private fun opens(intent: Intent): String {
        val expected = intent.component!!.className
        return ActivityScenario.launch<Activity>(intent).use { scenario ->
            SystemClock.sleep(SETTLE_MS)
            var actual = ""
            var finishing = true
            scenario.onActivity {
                actual = it.javaClass.name
                finishing = it.isFinishing
            }
            check(actual == expected && !finishing && scenario.state == Lifecycle.State.RESUMED) {
                "actual $actual, finishing $finishing, state ${scenario.state}"
            }
            expected.substringAfterLast('.')
        }
    }

    private fun find(view: View, accept: (View) -> Boolean): View? {
        if (accept(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i), accept)?.let { return it }
        return null
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun roots(): List<View> {
        var views: List<View> = emptyList()
        instrumentation.runOnMainSync { views = rootsOnMainThread() }
        return views
    }

    /**
     * The root views of the windows of this process (the list Espresso reads as well); call on the main thread.
     * zh-CN: 本进程各窗口的根视图 (Espresso 读取的也是这份列表); 在主线程调用.
     */
    private fun rootsOnMainThread(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        return (field.get(instance) as List<*>).filterIsInstance<View>()
    }

    private fun waitForRoot(before: List<View>, accept: (View) -> Boolean): View? {
        var found: View? = null
        waitUntil(DIALOG_TIMEOUT_MS) {
            instrumentation.runOnMainSync {
                found = rootsOnMainThread().firstOrNull { root -> before.none { it === root } && root.isShown && accept(root) }
            }
            found != null
        }
        return found
    }

    private fun dismissTopWindow() {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        SystemClock.sleep(SETTLE_MS / 3)
    }

    private fun waitUntil(timeoutMs: Long = OPEN_TIMEOUT_MS, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            if (condition()) return true
            if (SystemClock.elapsedRealtime() > deadline) return false
            SystemClock.sleep(POLL_MS)
        }
    }

    companion object {
        const val RESULT = "inrt-slim-host-files.json"
        private const val WORK_DIR = "inrt-slim-host-files"
        private const val NEW_NAME = "inrt-slim-new.js"
        private const val RENAMED_NAME = "inrt-slim-renamed.js"
        private const val LIST_PREFIX = "0-inrt-slim-host-files-"
        private const val SETTLE_MS = 1500L
        private const val OPEN_TIMEOUT_MS = 8000L
        private const val DIALOG_TIMEOUT_MS = 10000L
        private const val POLL_MS = 200L
    }

}
