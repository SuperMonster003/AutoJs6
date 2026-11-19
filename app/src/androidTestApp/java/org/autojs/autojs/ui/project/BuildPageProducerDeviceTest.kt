package org.autojs.autojs.ui.project

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.LocaleList
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.util.LocaleUtils
import org.autojs.autojs6.R
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Producer of the inrt-slim smoke that builds through the build page instead of calling the remote build directly
 * (docs/inrt-slim/ROADMAP.md batch 4: "Runtime DEX compilation" selected or not on the page, the build result notices of
 * Q47). Driven by tools/inrt-slim/smoke/smoke_check.py `--producer build-page`, which then installs and runs the APK.
 *
 * Arguments (prefix `autojs.inrtSlim.`), the ones of InrtSlimSmokeProducerDeviceTest plus:
 * - `runtimeDex`: `true` / `false` sets the "Runtime DEX compilation" check box before the build (it must be shown);
 *   absent leaves the page as it loaded the project.
 * - `shots`: screenshot prefix; the page before the build, the precheck prompt when it shows and the success dialog are
 *   written next to the APK as `<shots>-page.png`, `<shots>-precheck.png` and `<shots>-succeeded.png`.
 * - `locale` (for example `zh-Hans`, Android 13 and later) and `orientation` (`portrait` / `landscape`) for the run.
 * The precheck prompt (D11) is answered with "Continue". The summary adds `notices` (lines of the success dialog),
 * `precheck`, `runtimeDexRow`, `runtimeDexChecked` and the `libs` of project.json after the build.
 *
 * zh-CN:
 *
 * inrt-slim 冒烟的另一个生产者: 经打包页打包, 而不是直接调用远程构建 (docs/inrt-slim/ROADMAP.md 批次 4: 在打包页勾选或不勾选
 * "运行时 DEX 编译", Q47 的构建结果提示). 由 tools/inrt-slim/smoke/smoke_check.py `--producer build-page` 驱动, 之后安装并运行产物.
 * 参数 (前缀 `autojs.inrtSlim.`) 在 InrtSlimSmokeProducerDeviceTest 的基础上增加: `runtimeDex` (`true` / `false` 在打包前设置
 * "运行时 DEX 编译" 复选框, 该行须已显示; 不给则保持打包页载入项目时的状态), `shots` (截图前缀: 打包前的页面, 出现时的预检提示,
 * 打包成功对话框), `locale` (例如 `zh-Hans`, Android 13 起) 与 `orientation` (`portrait` / `landscape`). 预检提示 (D11) 选 "继续".
 * 摘要另含 `notices` (成功对话框里的提示行), `precheck`, `runtimeDexRow`, `runtimeDexChecked` 与打包后 project.json 的 `libs`.
 */
@RunWith(AndroidJUnit4::class)
class BuildPageProducerDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()

    @Test
    fun producesPackagedAppThroughTheBuildPage() {
        assumeTrue("Opt-in; pass -e $PREFIX.produce true", arguments.getString("$PREFIX.produce") == "true")
        // Connects the UiAutomation before any dialog shows. zh-CN: 在对话框出现之前先连接 UiAutomation.
        instrumentation.uiAutomation
        val sourceInput = File(requireNotNull(arguments.getString("$PREFIX.source")) { "$PREFIX.source is required" })
        val name = arguments.getString("$PREFIX.name", "inrt-slim-smoke").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val abi = arguments.getString("$PREFIX.abi")?.trim()?.takeIf { it.isNotEmpty() }
        val runtimeDex = arguments.getString("$PREFIX.runtimeDex")?.toBooleanStrictOrNull()
        val shots = arguments.getString("$PREFIX.shots")?.replace(Regex("[^A-Za-z0-9._-]"), "_")

        val outputDir = File(context.getExternalFilesDir(null), "inrt-slim").apply { mkdirs() }
        val output = File(outputDir, "$name.apk").apply { delete() }
        val report = File(outputDir, "$name.json").apply { delete() }
        val buildDir = File(outputDir, "$name-build").apply { deleteRecursively() }
        val source = File(context.getExternalFilesDir(null), "inrt-slim-build-page-src/$name").apply {
            deleteRecursively()
            mkdirs()
        }
        val template = ApkBuilderTemplatePluginIds.PACKAGE_NAME
        val enableState = context.getSharedPreferences(ENABLE_STATE_PREFERENCES, Context.MODE_PRIVATE)
        val previousState = listOf(PluginCenterKeys.PLUGIN_ENABLED.key(template).name, PluginCenterKeys.PLUGIN_SUSPENDED.key(template).name)
            .associateWith { key -> if (enableState.contains(key)) enableState.getBoolean(key, false) else null }
        val result = JSONObject().put("name", name).put("sdk", Build.VERSION.SDK_INT).put("producer", "build-page")
        val previousLocale = switchLocale(arguments.getString("locale") ?: arguments.getString("$PREFIX.locale"))
        try {
            check(File(sourceInput, "project.json").isFile) { "project.json not found in $sourceInput" }
            sourceInput.copyRecursively(source, overwrite = true)
            val projectJson = File(source, "project.json")
            if (abi != null) {
                projectJson.writeText(JSONObject(projectJson.readText()).put("abis", JSONArray(listOf(abi))).toString(2))
            }
            PluginEnableStore.setEnabled(context, template, true)
            val intent = Intent(context, BuildActivity::class.java).putExtra(BuildActivity.EXTRA_SOURCE, source.path)
            ActivityScenario.launch<Activity>(intent).use { scenario ->
                orientation()?.let { requested -> scenario.onActivity { it.requestedOrientation = requested } }
                // The plugin answers in the background; the section shows once it has. zh-CN: 插件在后台答复, 答复后整段显示.
                val shownBy = SystemClock.elapsedRealtime() + 20_000
                var section = false
                while (!section && SystemClock.elapsedRealtime() < shownBy) {
                    SystemClock.sleep(250)
                    scenario.onActivity { section = it.findViewById<View>(R.id.apk_contents).visibility == View.VISIBLE }
                }
                SystemClock.sleep(1500)
                scenario.onActivity { activity ->
                    val box = activity.findViewById<CheckBox>(R.id.checkbox_runtime_dex_compilation)
                    result.put("section", section).put("runtimeDexRow", box.visibility == View.VISIBLE)
                    if (runtimeDex != null && box.visibility == View.VISIBLE) box.isChecked = runtimeDex
                    result.put("runtimeDexChecked", box.isChecked)
                    activity.findViewById<EditText>(R.id.output_path).setText(buildDir.path)
                }
                SystemClock.sleep(800)
                scenario.onActivity { activity ->
                    scrollToSection(activity)
                    result.put("runtimeDexHint", activity.findViewById<View>(R.id.runtime_dex_compilation_hint).visibility == View.VISIBLE)
                }
                SystemClock.sleep(600)
                shots?.let { screenshot(File(outputDir, "$it-page.png")) }
                if (runtimeDex != null) {
                    check(result.getBoolean("runtimeDexRow")) { "the \"Runtime DEX compilation\" row is not shown" }
                }

                val started = SystemClock.elapsedRealtime()
                scenario.onActivity { (it as BuildActivity).buildApk() }
                var precheck = false
                var active = false
                // Until the build starts: answer the precheck prompt (D11) with "Continue". zh-CN: 打包开始前: 预检提示 (D11) 选 "继续".
                val startBy = started + 60_000
                while (!active && SystemClock.elapsedRealtime() < startBy) {
                    SystemClock.sleep(300)
                    if (!precheck && clickDialogButton(context.getString(R.string.text_runtime_dex_compilation), context.getString(R.string.dialog_button_continue)) { shots?.let { screenshot(File(outputDir, "$it-precheck.png")) } }) {
                        precheck = true
                    }
                    scenario.onActivity { active = isBuildOperationActive(it) }
                }
                result.put("precheck", precheck)
                check(active) { "the build did not start within 60 s (precheck shown: $precheck)" }
                val doneBy = SystemClock.elapsedRealtime() + 15 * 60_000
                while (active && SystemClock.elapsedRealtime() < doneBy) {
                    SystemClock.sleep(500)
                    scenario.onActivity { active = isBuildOperationActive(it) }
                }
                // finishBuildState resets mBuildSuccessCommitted once the build is over; a success keeps the progress dialog
                // open with the title "build succeeded", a failure dismisses it. zh-CN: 打包结束后 finishBuildState 会把
                // mBuildSuccessCommitted 复位; 成功时进度对话框保持打开, 标题为 "打包成功", 失败时对话框被关闭.
                var succeeded = false
                var dialogState = ""
                val settleBy = SystemClock.elapsedRealtime() + 10_000
                while (true) {
                    scenario.onActivity { activity ->
                        val dialog = field<com.afollestad.materialdialogs.MaterialDialog>(activity, "mProgressDialog")
                        val title = dialog?.titleView?.text?.toString().orEmpty()
                        dialogState = if (dialog?.isShowing == true) title else "dismissed"
                        succeeded = dialogState == activity.getString(R.string.text_build_succeeded)
                    }
                    if (succeeded || dialogState == "dismissed" || SystemClock.elapsedRealtime() > settleBy) break
                    SystemClock.sleep(500)
                }
                result.put("dialog", dialogState)
                scenario.onActivity { activity ->
                    result.put("notices", JSONArray(field<List<String>>(activity, "mBuildNotices").orEmpty()))
                    val noticesView = field<TextView>(activity, "mStateNoticesText")
                    result.put("noticesShown", noticesView?.visibility == View.VISIBLE)
                }
                shots?.let { screenshot(File(outputDir, "$it-succeeded.png")) }
                val built = buildDir.listFiles { file -> file.extension == "apk" }.orEmpty().singleOrNull()
                built?.renameTo(output)
                @Suppress("DEPRECATION")
                val archive = output.takeIf { it.isFile }?.let {
                    context.packageManager.getPackageArchiveInfo(it.path, PackageManager.GET_PERMISSIONS)
                }
                val config = JSONObject(projectJson.readText())
                result.put("status", if (succeeded) 0 else -1)
                    .put("success", succeeded && output.isFile)
                    .put("elapsedMs", SystemClock.elapsedRealtime() - started)
                    .put("bytes", if (output.isFile) output.length() else -1)
                    .put("packageName", archive?.packageName ?: JSONObject.NULL)
                    .put("abis", config.optJSONArray("abis") ?: JSONArray())
                    .put("libs", config.optJSONArray("libs") ?: JSONArray())
                    .put("locales", config.optJSONArray("locales") ?: JSONObject.NULL)
                    .put("requestedPermissions", JSONArray(archive?.requestedPermissions.orEmpty().sorted()))
                // Closes the success dialog. zh-CN: 关闭打包成功对话框.
                scenario.onActivity { field<com.afollestad.materialdialogs.MaterialDialog>(it, "mProgressDialog")?.dismiss() }
                Log.i(TAG, "$name: success $succeeded, ${output.length()} bytes, notices ${result.optJSONArray("notices")}")
            }
        } catch (error: Throwable) {
            result.put("success", false).put("exception", error.stackTraceToString().take(4000))
        } finally {
            restoreLocale(previousLocale)
            enableState.edit().apply {
                previousState.forEach { (key, value) -> if (value == null) remove(key) else putBoolean(key, value) }
            }.commit()
            source.parentFile?.deleteRecursively()
            buildDir.deleteRecursively()
            report.writeText(result.toString(2), Charsets.UTF_8)
        }
        assertTrue("build of $name through the build page: ${result.optString("exception")}", result.optBoolean("success"))
    }

    private fun orientation(): Int? = when (arguments.getString("orientation") ?: arguments.getString("$PREFIX.orientation")) {
        "portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        else -> null
    }

    /**
     * Clicks [button] of the dialog whose window shows [title], after [beforeClick]; false when no such dialog shows.
     * zh-CN: 找到显示 [title] 的对话框后先执行 [beforeClick], 再点 [button]; 没有这样的对话框时返回 false.
     */
    private fun clickDialogButton(title: String, button: String, beforeClick: () -> Unit): Boolean {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return false
        if (root.findAccessibilityNodeInfosByText(title).isEmpty()) return false
        val target = root.findAccessibilityNodeInfosByText(button).firstOrNull { it.isClickable } ?: return false
        beforeClick()
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun isBuildOperationActive(activity: Activity): Boolean =
        BuildActivity::class.java.getDeclaredMethod("isBuildOperationActive").apply { isAccessible = true }.invoke(activity) as Boolean

    @Suppress("UNCHECKED_CAST")
    private fun <T> field(activity: Activity, name: String): T? =
        BuildActivity::class.java.getDeclaredField(name).apply { isAccessible = true }.get(activity) as T?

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

    private companion object {
        const val PREFIX = "autojs.inrtSlim"
        const val TAG = "BuildPageProducer"
        const val ENABLE_STATE_PREFERENCES = "plugin_center_enable_state"
    }
}
