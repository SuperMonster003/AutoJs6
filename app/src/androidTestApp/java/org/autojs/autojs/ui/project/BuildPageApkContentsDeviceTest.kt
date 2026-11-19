package org.autojs.autojs.ui.project

import android.app.Activity
import android.app.LocaleManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.LocaleList
import android.os.SystemClock
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.util.LocaleUtils
import org.autojs.autojs6.R
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The "APK contents" section of the build page (docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3) with the installed APK Builder
 * plugin: which rows show, their summaries, and screenshots with the "System services" group collapsed and expanded and
 * with the "Languages to keep" dialog open. Instrumentation argument `locale` (for example `zh-Hans`) switches the app
 * language for the run on Android 13 and later and restores it afterwards; `shots` names the screenshot prefix;
 * `expectSection=false` expects the section to stay hidden (a plugin without the capabilities); `orientation`
 * (`portrait` / `landscape`) fixes the orientation of the page for the run. The project
 * is a temporary directory calling `runtime.loadJar(`, so the precheck hint shows when the plugin offers the option.
 * Results go to `files/inrt-slim-build-page/<shots>.json` of the external files of the host, screenshots next to it.
 *
 * zh-CN: 打包页 "打包内容" 一段 (docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3) 在已安装的 APK Builder 插件下的表现: 显示哪些行, 摘要,
 * 以及 "系统服务" 收起, 展开与 "保留语言" 对话框打开时的截图. 插桩参数 `locale` (例如 `zh-Hans`) 在 Android 13 及以上临时切换应用语言,
 * 结束后还原; `shots` 是截图的前缀; `expectSection=false` 期望整段保持隐藏 (不带这些能力的插件); `orientation` (`portrait` / `landscape`) 固定本次页面的方向. 项目是调用 `runtime.loadJar(` 的临时目录, 插件提供该选项时会显示预检提示.
 * 结果写入宿主外部文件目录的 `files/inrt-slim-build-page/<shots>.json`, 截图在同一目录.
 */
@RunWith(AndroidJUnit4::class)
class BuildPageApkContentsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()

    @Test
    fun showsTheApkContentsSection() {
        val shots = arguments.getString("shots") ?: "build-page"
        val out = File(context.getExternalFilesDir(null), OUTPUT_DIR).apply { mkdirs() }
        val project = File(context.getExternalFilesDir(null), "inrt-slim-build-page-project")
        project.deleteRecursively()
        project.mkdirs()
        File(project, "project.json").writeText(
            """{"name": "Build page check", "packageName": "org.autojs6.inrtslim.buildpage", "versionName": "1.0.0", "versionCode": 1, "main": "main.js"}""",
        )
        File(project, "main.js").writeText("runtime.loadJar('./libs/example.jar');\n")
        val result = JSONObject().put("sdk", Build.VERSION.SDK_INT)
        val previous = switchLocale(arguments.getString("locale"))
        try {
            val intent = Intent(context, BuildActivity::class.java).putExtra(BuildActivity.EXTRA_SOURCE, project.path)
            ActivityScenario.launch<Activity>(intent).use { scenario ->
                orientation()?.let { requested -> scenario.onActivity { it.requestedOrientation = requested } }
                // The plugin answers in the background; the section shows once it has. zh-CN: 插件在后台答复, 答复后整段显示.
                val deadline = SystemClock.elapsedRealtime() + 15_000
                var visible = false
                while (!visible && SystemClock.elapsedRealtime() < deadline) {
                    SystemClock.sleep(250)
                    scenario.onActivity { visible = it.findViewById<View>(R.id.apk_contents).visibility == View.VISIBLE }
                }
                SystemClock.sleep(1500)
                scenario.onActivity { activity -> scrollToSection(activity) }
                SystemClock.sleep(600)
                scenario.onActivity { activity -> describe(activity, result.put("section", visible)) }
                screenshot(File(out, "$shots-collapsed.png"))
                if (visible) {
                    scenario.onActivity { it.findViewById<View>(R.id.apk_contents_services_value).performClick() }
                    SystemClock.sleep(600)
                    scenario.onActivity { activity ->
                        scrollToSection(activity)
                        result.put("servicesExpanded", activity.findViewById<View>(R.id.apk_contents_services_group).visibility == View.VISIBLE)
                    }
                    SystemClock.sleep(600)
                    screenshot(File(out, "$shots-expanded.png"))
                    scenario.onActivity { it.findViewById<View>(R.id.apk_contents_locales_value).performClick() }
                    SystemClock.sleep(1200)
                    screenshot(File(out, "$shots-locales-dialog.png"))
                    instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                    SystemClock.sleep(600)
                }
            }
        } finally {
            restoreLocale(previous)
            project.deleteRecursively()
        }
        File(out, "$shots.json").writeText(result.toString(2))
        // expectSection=false: a plugin without the capabilities keeps the section hidden.
        // zh-CN: expectSection=false: 不带这些能力的插件下整段保持隐藏.
        val expected = arguments.getString("expectSection")?.toBoolean() ?: true
        assertEquals("section shown: $result", expected, result.optBoolean("section"))
    }

    private fun orientation(): Int? = when (arguments.getString("orientation")) {
        "portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        else -> null
    }

    private fun describe(activity: Activity, result: JSONObject) {
        fun shown(id: Int) = activity.findViewById<View>(id).visibility == View.VISIBLE
        fun text(id: Int) = activity.findViewById<TextView>(id).text.toString()
        result.put("locales", shown(R.id.apk_contents_locales_value))
            .put("localesSummary", text(R.id.apk_contents_locales_value))
            .put("services", shown(R.id.apk_contents_services_value))
            .put("servicesSummary", text(R.id.apk_contents_services_value))
            .put("servicesGroup", shown(R.id.apk_contents_services_group))
            .put("runtimeDexCompilation", shown(R.id.checkbox_runtime_dex_compilation))
            .put("runtimeDexHint", shown(R.id.runtime_dex_compilation_hint))
            .put("runtimeDexHintText", text(R.id.runtime_dex_compilation_hint))
    }

    private fun scrollToSection(activity: Activity) {
        val section = activity.findViewById<View>(R.id.apk_contents)
        var parent = section.parent
        while (parent != null && parent !is ScrollView) parent = parent.parent
        val scroll = parent as? ScrollView ?: return
        val sectionAt = IntArray(2).also { section.getLocationInWindow(it) }[1]
        val scrollAt = IntArray(2).also { scroll.getLocationInWindow(it) }[1]
        val margin = (48 * activity.resources.displayMetrics.density).toInt()
        scroll.scrollTo(0, (scroll.scrollY + sectionAt - scrollAt - margin).coerceAtLeast(0))
    }

    private fun screenshot(file: File) {
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun switchLocale(tags: String?): LocaleList? {
        if (tags.isNullOrBlank() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val manager = context.getSystemService(LocaleManager::class.java)
        val previous = manager.applicationLocales
        instrumentation.runOnMainSync { manager.applicationLocales = LocaleList.forLanguageTags(tags) }
        SystemClock.sleep(800)
        return previous
    }

    private fun restoreLocale(previous: LocaleList?) {
        if (previous == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        instrumentation.runOnMainSync {
            context.getSystemService(LocaleManager::class.java).applicationLocales = previous
            LocaleUtils.syncPrefWithCurrentStateIfNeeded(context)
        }
    }

    companion object {
        const val OUTPUT_DIR = "inrt-slim-build-page"
    }

}
