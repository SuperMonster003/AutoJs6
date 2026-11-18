package org.autojs.autojs.ui

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs.theme.app.ColorLibrariesActivity
import org.autojs.autojs.theme.app.ColorSelectActivity
import org.autojs.autojs.ui.doc.DocumentationActivity
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.log.LogActivity
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.project.BuildActivity
import org.autojs.autojs.ui.settings.AboutActivity
import org.autojs.autojs.ui.settings.PreferencesActivity
import org.autojs.autojs.ui.settings.TrashAndVersionHistorySettingsActivity
import org.autojs.autojs.ui.storage.TrashActivity
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Opens the host pages one by one after their declarations moved to the app flavor manifest (docs/inrt-slim/ROADMAP.md P1.1 /
 * P1.3), driven by `tools/inrt-slim/host_pages_check.py`. A page passes when it reaches RESUMED, is the page that was asked
 * for and is not finishing; the result of every page (with the time to RESUMED) goes to `files/inrt-slim-host-pages.json` of
 * the host, so one page failing does not hide the others. The pages are opened without a source file or a document of the
 * user (the editor shows read-only content, the build page starts without a source), so the run leaves nothing behind.
 *
 * zh-CN: 宿主页面的声明移到 app 风味清单之后 (docs/inrt-slim/ROADMAP.md P1.1 / P1.3), 逐页打开宿主页面, 由
 * `tools/inrt-slim/host_pages_check.py` 驱动. 页面到达 RESUMED, 是所请求的页面且未在结束时通过; 每页的结果 (含到达 RESUMED 的耗时)
 * 写入宿主的 `files/inrt-slim-host-pages.json`, 一页失败不会掩盖其他页. 打开时不带源文件, 也不打开用户的文档 (编辑器显示只读内容,
 * 打包页不带源文件启动), 因此运行后不留下任何内容.
 */
@RunWith(AndroidJUnit4::class)
class HostPagesSmokeDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun page(target: Class<out Activity>, extras: Intent.() -> Unit = {}) = Intent(context, target).apply(extras)

    @Test
    fun opensEveryPage() {
        val pages = linkedMapOf(
            "home" to page(MainActivity::class.java),
            "settings" to page(PreferencesActivity::class.java),
            "about" to page(AboutActivity::class.java),
            "editor" to page(EditActivity::class.java) {
                putExtra(EditorView.EXTRA_NAME, "inrt-slim-host-pages.js")
                putExtra(EditorView.EXTRA_CONTENT, "console.log('inrt-slim host pages');\n")
                putExtra(EditorView.EXTRA_READ_ONLY, true)
            },
            "build" to page(BuildActivity::class.java),
            "pluginCenter" to page(PluginCenterActivity::class.java),
            "pluginCenterSettings" to page(PluginCenterSettingsActivity::class.java),
            "themeColors" to page(ColorSelectActivity::class.java),
            "colorLibraries" to page(ColorLibrariesActivity::class.java),
            "trash" to page(TrashActivity::class.java),
            "trashSettings" to page(TrashAndVersionHistorySettingsActivity::class.java),
            "docs" to page(DocumentationActivity::class.java),
            "log" to page(LogActivity::class.java),
        )
        val results = JSONObject()
        pages.forEach { (name, intent) -> results.put(name, open(intent)) }
        val output = File(context.getExternalFilesDir(null), RESULT)
        output.writeText(results.toString(2))
        val failed = pages.keys.filterNot { results.getJSONObject(it).getBoolean("ok") }
        assertTrue("pages that did not open: $failed (details in $output)", failed.isEmpty())
    }

    private fun open(intent: Intent): JSONObject {
        val expected = intent.component!!.className
        val result = JSONObject().put("page", expected.substringAfterLast('.'))
        val started = SystemClock.elapsedRealtime()
        try {
            ActivityScenario.launch<Activity>(intent).use { scenario ->
                result.put("ms", SystemClock.elapsedRealtime() - started)
                var actual = ""
                var finishing = true
                scenario.onActivity { activity ->
                    actual = activity.javaClass.name
                    finishing = activity.isFinishing
                }
                // Let the first frames and the work started from onResume run before the page is closed.
                // zh-CN: 关闭页面之前, 让最初几帧与 onResume 中开始的工作先运行.
                SystemClock.sleep(SETTLE_MS)
                val state = scenario.state
                result.put("state", state.name)
                val ok = actual == expected && !finishing && state == Lifecycle.State.RESUMED
                result.put("ok", ok)
                if (!ok) result.put("error", "actual $actual, finishing $finishing")
            }
        } catch (t: Throwable) {
            result.put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}".take(400))
        }
        return result
    }

    companion object {
        const val RESULT = "inrt-slim-host-pages.json"
        private const val SETTLE_MS = 1500L
    }

}
