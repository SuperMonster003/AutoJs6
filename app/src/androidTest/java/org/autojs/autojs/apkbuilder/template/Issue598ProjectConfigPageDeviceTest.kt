package org.autojs.autojs.apkbuilder.template

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.project.ProjectJsonMerge
import org.autojs.autojs.ui.project.ProjectConfigActivity
import org.autojs.autojs6.R
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

/**
 * Issue #598 on a device (docs/issues/ROADMAP.md P12.1 / P12.2), driven by `tools/issue594/issue598_page_check.py`.
 *
 * - [samplesReadLikeBefore]: the 5 built-in samples migrated in P12.1 read the same values as their old texts, and give the same
 *   project config to the packaging request.
 * - [pageOffersCanonicalKeysOnlyForAliasKeys]: the project config page offers "Use canonical keys" in its overflow menu only for a
 *   project.json with alias keys, not for one with canonical keys only, nor for one that only the repair or the fallback reads (T41).
 * - [pageRewritesProjectJsonWithCanonicalKeys]: on a project with `package`, `version`, a `launch` section, `hideLogs`,
 *   `displaySplash` and `splashText`, the confirmation of the dialog rewrites project.json with canonical keys only, the menu entry
 *   goes away, and saving the page afterwards writes the same bytes. Screenshots of the page, the open menu and the dialog are
 *   kept in `files/issue598-page/` of the host.
 * - [packagedAppsKeepLaunchConfig] (opt-in, real APK Builder template plugin): packs the 3 layout samples before and after P12.1
 *   and the device project before and after the upgrade; the project.json packed into each pair carries the same config.
 *
 * zh-CN:
 *
 * issue #598 的设备测试 (docs/issues/ROADMAP.md P12.1 / P12.2), 由 `tools/issue594/issue598_page_check.py` 驱动.
 *
 * - [samplesReadLikeBefore]: P12.1 改写的 5 个内置样例读出的值与旧文本相同, 交给打包请求的项目配置也相同.
 * - [pageOffersCanonicalKeysOnlyForAliasKeys]: 项目配置页只对含别名键的 project.json 在溢出菜单中提供 "改用规范键名",
 *   只含规范键的不提供, 只能经修复或兜底读取的也不提供 (T41).
 * - [pageRewritesProjectJsonWithCanonicalKeys]: 对含 `package`, `version`, `launch` 段, `hideLogs`, `displaySplash` 与 `splashText`
 *   的项目, 在对话框中确认后 project.json 改写为只含规范键, 菜单项消失, 之后保存本页写出的字节相同.
 *   页面, 展开的菜单与对话框的截图保存在宿主的 `files/issue598-page/`.
 * - [packagedAppsKeepLaunchConfig] (按需, 真实的 APK Builder 模板插件): 打包 P12.1 前后的 3 个布局样例, 以及升级前后的设备项目;
 *   每一对打包进去的 project.json 配置相同.
 */
@RunWith(AndroidJUnit4::class)
class Issue598ProjectConfigPageDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun samplesReadLikeBefore() {
        val pairs = ProjectConfigCanonicalKeysTest.OLD_SAMPLES + OLD_CONTINUATION_SAMPLES
        assertEquals(ProjectConfigCanonicalKeysTest.NEW_SAMPLE_PATHS.toSet(), pairs.keys)
        pairs.forEach { (path, oldText) ->
            val newText = context.assets.open("sample/$path/${ProjectConfig.CONFIG_FILE_NAME}").use { it.readBytes().toString(Charsets.UTF_8) }
            val before = ProjectConfig.fromJson(oldText)
            val after = ProjectConfig.fromJson(newText)
            assertNotNull("$path: old text", before)
            assertNotNull("$path: new text", after)
            assertEquals("$path: values", ProjectConfigCanonicalKeysTest.snapshot(before), ProjectConfigCanonicalKeysTest.snapshot(after))
            assertEquals(
                "$path: packaging request",
                RemoteApkBuildRequestPreparer.serializeProjectConfigForRemoteRequest(before!!),
                RemoteApkBuildRequestPreparer.serializeProjectConfigForRemoteRequest(after!!),
            )
            assertTrue("$path: the new text has alias keys: ${after.aliasKeys}", after.aliasKeys.isEmpty())
            Log.i(TAG, "$MARK sample $path same values, ${before.aliasKeys.size} alias keys before")
        }
    }

    @Test
    fun pageOffersCanonicalKeysOnlyForAliasKeys() {
        val cases = linkedMapOf(
            "aliases" to (ProjectConfigCanonicalKeysTest.DEVICE_PROJECT to true),
            "canonical" to (canonicalOutput(ProjectConfigCanonicalKeysTest.DEVICE_PROJECT) to false),
            "unreadable" to (BROKEN_PROJECT to false),
        )
        cases.forEach { (label, entry) ->
            val (text, offered) = entry
            withProject("offer-$label", text) { dir ->
                ActivityScenario.launch<ProjectConfigActivity>(pageIntent(dir)).use { scenario ->
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals("$label: canUseCanonicalKeys", offered, activity.canUseCanonicalKeys())
                        assertEquals("$label: menu item visible", offered, menuItemVisible(activity))
                    }
                }
            }
        }
    }

    @Test
    fun pageRewritesProjectJsonWithCanonicalKeys() {
        val input = ProjectConfigCanonicalKeysTest.DEVICE_PROJECT
        // The page merges into the file: renamed keys keep their places (maintainer, 2026-11-19).
        // zh-CN: 页面并入原文件写回: 改名的键留在原位置 (维护者, 2026-11-19).
        val expected = ProjectJsonMerge.merge(input, canonicalOutput(input))
        withProject("rewrite", input) { dir ->
            val file = File(dir, ProjectConfig.CONFIG_FILE_NAME)
            ActivityScenario.launch<ProjectConfigActivity>(pageIntent(dir)).use { scenario ->
                instrumentation.waitForIdleSync()
                screenshot("1-page")
                scenario.onActivity { it.openOptionsMenu() }
                instrumentation.waitForIdleSync()
                SystemClock.sleep(UI_SETTLE_MS)
                screenshot("2-menu")
                scenario.onActivity { it.closeOptionsMenu() }
                instrumentation.waitForIdleSync()

                var dialog: MaterialDialog? = null
                scenario.onActivity { dialog = it.confirmCanonicalKeys() }
                assertNotNull("dialog", dialog)
                instrumentation.waitForIdleSync()
                SystemClock.sleep(UI_SETTLE_MS)
                screenshot("3-dialog")
                assertEquals("file before confirming", input, file.readText())

                scenario.onActivity { dialog!!.getActionButton(DialogAction.POSITIVE).performClick() }
                val rewritten = awaitChange(file, input)
                assertEquals("project.json after confirming", expected, rewritten)
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    assertFalse("canUseCanonicalKeys after confirming", activity.canUseCanonicalKeys())
                    assertFalse("menu item after confirming", menuItemVisible(activity))
                }
                screenshot("4-after")

                // Saving the page afterwards writes canonical keys as well (the same bytes, since no field changed).
                // zh-CN: 之后保存本页同样写规范键名 (没有改动字段, 所以字节相同).
                val modified = file.lastModified()
                scenario.onActivity { it.commit() }
                val deadline = SystemClock.uptimeMillis() + WAIT_MS
                while (scenario.state != Lifecycle.State.DESTROYED && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
                assertEquals("the page finishes after saving", Lifecycle.State.DESTROYED, scenario.state)
                assertTrue("project.json was written again", file.lastModified() >= modified)
                assertEquals("project.json after saving the page", expected, file.readText())
                Log.i(TAG, "$MARK rewrite ok, ${expected.length} chars")
            }
        }
    }

    @Test
    fun packagedAppsKeepLaunchConfig() {
        assumeTrue("Opt-in; pass -e $ARG_PACKAGE true", InstrumentationRegistry.getArguments().getString(ARG_PACKAGE) == "true")
        val pairs = ProjectConfigCanonicalKeysTest.OLD_SAMPLES.entries.mapIndexed { index, (path, oldText) ->
            val newText = context.assets.open("sample/$path/${ProjectConfig.CONFIG_FILE_NAME}").use { it.readBytes().toString(Charsets.UTF_8) }
            Triple("sample-${index + 1}", oldText, newText)
        } + Triple("device-project", ProjectConfigCanonicalKeysTest.DEVICE_PROJECT, canonicalOutput(ProjectConfigCanonicalKeysTest.DEVICE_PROJECT))
        val summary = JSONObject()
        pairs.forEach { (label, beforeText, afterText) ->
            val before = packedConfig("$label-before", beforeText)
            val after = packedConfig("$label-after", afterText)
            val beforeValues = ProjectConfigCanonicalKeysTest.snapshot(before).withoutBuild()
            val afterValues = ProjectConfigCanonicalKeysTest.snapshot(after).withoutBuild()
            assertEquals("$label: packed project.json", beforeValues, afterValues)
            summary.put(label, JSONObject().apply {
                put("same", beforeValues == afterValues)
                put("launchConfig", JSONObject(before.toJson(false)).getJSONObject("launchConfig"))
            })
            Log.i(TAG, "$MARK packed $label same launchConfig ${JSONObject(before.toJson(false)).getJSONObject("launchConfig")}")
        }
        File(evidenceDir(), "packed-summary.json").writeText(summary.toString(2))
    }

    private fun packedConfig(label: String, text: String): ProjectConfig {
        val source = File(context.cacheDir, "issue598-pack-$label").apply { deleteRecursively(); check(mkdirs()) }
        val output = File(context.cacheDir, "issue598-pack-$label.apk").apply { delete() }
        try {
            val config = requireNotNull(ProjectConfig.fromJson(text)) { "$label: invalid project.json" }
                .setSourcePath(source.absolutePath)
                .setAbis(listOf(Build.SUPPORTED_ABIS.first()))
            File(source, ProjectConfig.CONFIG_FILE_NAME).writeText(text)
            File(source, config.mainScriptFileName).writeText("toast('issue598');\n")
            val outcome = RemoteApkBuildClient.buildBlocking(
                context = context,
                projectConfig = config,
                outApk = output,
                cancelSignal = AtomicBoolean(false),
                preferredPluginPackageName = ApkBuilderTemplatePluginIds.PACKAGE_NAME,
            )
            assertEquals("$label: ${outcome.errors}", ApkBuildResult.STATUS_OK, outcome.status)
            val packed = ZipFile(output).use { zip ->
                zip.getEntry(PACKED_PROJECT_JSON)?.let { entry -> zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) } }
            }
            return requireNotNull(packed?.let(ProjectConfig::fromJson)) { "$label: no readable $PACKED_PROJECT_JSON in the APK" }
        } finally {
            source.deleteRecursively()
            output.delete()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun Any?.withoutBuild() = (this as Map<String, Any?>) - "mBuildInfo"

    private fun canonicalOutput(text: String) = ProjectConfig.fromJsonForCanonicalKeys(text)!!.apply { useCanonicalKeys() }.toJson(true)

    private fun pageIntent(dir: File) = Intent(context, ProjectConfigActivity::class.java)
        .putExtra(ProjectConfigActivity.EXTRA_DIRECTORY, dir.path)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun menuItemVisible(activity: ProjectConfigActivity) =
        activity.findViewById<Toolbar>(R.id.toolbar).menu.findItem(R.id.action_use_canonical_keys)?.isVisible == true

    private fun withProject(label: String, text: String, block: (File) -> Unit) {
        val dir = File(context.cacheDir, "issue598-page-$label").apply { deleteRecursively(); check(mkdirs()) }
        try {
            File(dir, ProjectConfig.CONFIG_FILE_NAME).writeText(text)
            File(dir, "main.js").writeText("toast('issue598');\n")
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun awaitChange(file: File, before: String): String {
        val deadline = SystemClock.uptimeMillis() + WAIT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            val text = file.readText()
            if (text != before) return text
            SystemClock.sleep(100)
        }
        return file.readText()
    }

    private fun evidenceDir() = File(requireNotNull(context.getExternalFilesDir(null)), EVIDENCE_DIR_NAME).apply { mkdirs() }

    private fun screenshot(name: String) {
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        try {
            File(evidenceDir(), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val TAG = "Issue598Page"
        const val MARK = "ISSUE598_PAGE"
        const val ARG_PACKAGE = "autojs.issue598.package"
        const val EVIDENCE_DIR_NAME = "issue598-page"
        const val PACKED_PROJECT_JSON = "assets/project/project.json"
        const val WAIT_MS = 5_000L
        const val UI_SETTLE_MS = 600L

        // A project.json that Gson cannot read (a missing closing brace); normal reading opens it through the repair or the fallback.
        // zh-CN: Gson 读不了的 project.json (缺少右括号); 正常读取经修复或兜底打开.
        val BROKEN_PROJECT = """{"name": "Issue 598", "packageName": "org.autojs.test.issue598", "versionName": "1.0.0", "versionCode": 1, "main": "main.js", "launchConfig": {"hideLogs": true}"""

        fun oldContinuationSample(name: String, packageName: String) = """
            {
              "name": "$name",
              "main": "main.js",
              "ignore": [
                "build"
              ],
              "packageName": "$packageName",
              "versionName": "1.0.0",
              "versionCode": 1,
              "useFeatures": ["continuation"]
            }
        """.trimIndent()

        // The two continuation samples before P12.1, which wrote "excludeDirs" as "ignore".
        // zh-CN: P12.1 之前的两个协程样例, 把 "excludeDirs" 写作 "ignore".
        val OLD_CONTINUATION_SAMPLES = linkedMapOf(
            "协程/UI模式中使用协程" to oldContinuationSample("协程UI示例", "com.example.cont.ui"),
            "协程/协程HelloWorld" to oldContinuationSample("协程HelloWorld", "com.example.cont.helloworld"),
        )
    }

}
