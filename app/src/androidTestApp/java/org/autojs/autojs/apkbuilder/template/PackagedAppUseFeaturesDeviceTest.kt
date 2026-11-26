package org.autojs.autojs.apkbuilder.template

import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.inrt.launch.AssetsProjectLauncher
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.project.ProjectLauncher
import org.autojs.autojs.script.ScriptLaunchSourceFactory
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

/**
 * Packaged apps read `useFeatures` of their project.json (docs/issues/ROADMAP.md P5, D6), driven by
 * `tools/issue594/packaged_usefeatures_check.py`.
 *
 * - [producesPackagedApp] (opt-in): builds a packaged app whose project.json has `"useFeatures": ["continuation"]`
 *   with the real APK Builder template plugin, and keeps the APK in the external files directory together with a summary
 *   of the project.json packed into it. The script of the app writes `continuation.enabled` and the result of a
 *   `continuation.create().await()` resumed by a timer to `issues-usefeatures-result.json` in its own external files directory.
 * - [inAppProjectRunEnablesContinuation]: the same project run inside AutoJs6 through [ProjectLauncher]
 *   (the "Run project" path), the control of the packaged app.
 * - [executionConfigOfPackagedAppCarriesUseFeatures]: the execution config made by [AssetsProjectLauncher]
 *   carries `useFeatures`, read from the canonical key or from any of its aliases.
 *
 * zh-CN:
 *
 * 打包应用读取 project.json 的 `useFeatures` (docs/issues/ROADMAP.md P5, D6), 由 `tools/issue594/packaged_usefeatures_check.py` 驱动.
 *
 * - [producesPackagedApp] (按需): 用真实的 APK Builder 模板插件打包一个 project.json 写有 `"useFeatures": ["continuation"]` 的应用,
 *   APK 留在外部文件目录, 另附打包进去的 project.json 的摘要. 应用脚本把 `continuation.enabled` 与由定时器恢复的
 *   `continuation.create().await()` 的结果写到自身外部文件目录的 `issues-usefeatures-result.json`.
 * - [inAppProjectRunEnablesContinuation]: 同一项目在 AutoJs6 内经 [ProjectLauncher] 运行 ("运行项目" 的路径), 是打包应用的对照.
 * - [executionConfigOfPackagedAppCarriesUseFeatures]: [AssetsProjectLauncher] 生成的执行配置带上 `useFeatures`,
 *   无论读自规范键还是其任一别名.
 */
@RunWith(AndroidJUnit4::class)
class PackagedAppUseFeaturesDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun producesPackagedApp() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Opt-in; pass -e $ARG_PRODUCE true", arguments.getString(ARG_PRODUCE) == "true")
        val externalFiles = requireNotNull(context.getExternalFilesDir(null))
        val source = File(context.cacheDir, "issues-usefeatures-source").apply { deleteRecursively(); check(mkdirs()) }
        val output = File(externalFiles, "$APP_FILE_NAME.apk").apply { delete() }
        val summaryFile = File(externalFiles, "$APP_FILE_NAME.json").apply { delete() }
        try {
            val config = projectConfig(source)
            File(source, "project.json").writeText(config.toJson(false), Charsets.UTF_8)
            File(source, "main.js").writeText(SCRIPT, Charsets.UTF_8)

            val outcome = RemoteApkBuildClient.buildBlocking(
                context = context,
                projectConfig = config,
                outApk = output,
                cancelSignal = AtomicBoolean(false),
                preferredPluginPackageName = ApkBuilderTemplatePluginIds.PACKAGE_NAME,
            )
            assertEquals("${outcome.errors}", ApkBuildResult.STATUS_OK, outcome.status)

            val packed = ZipFile(output).use { zip ->
                zip.getEntry(PACKED_PROJECT_JSON)?.let { entry -> zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) } }
            }
            val summary = JSONObject().apply {
                put("packageName", APP_PACKAGE)
                put("bytes", output.length())
                put("packedProjectJson", packed != null)
                put("packedHasUseFeaturesKey", packed?.contains("\"useFeatures\"") == true)
                put("packedFeatures", packed?.let { ProjectConfig.fromJson(it)?.features?.joinToString(",") } ?: JSONObject.NULL)
            }
            summaryFile.writeText(summary.toString(), Charsets.UTF_8)
            Log.i(TAG, "$MARK summary=$summary")
        } finally {
            source.deleteRecursively()
        }
    }

    @Test
    fun inAppProjectRunEnablesContinuation() {
        val root = File(context.cacheDir, "issues-usefeatures-control").apply { deleteRecursively(); check(mkdirs()) }
        val resultFile = File(requireNotNull(context.getExternalFilesDir(null)), RESULT_FILE_NAME).apply { delete() }
        val keepResult = InstrumentationRegistry.getArguments().getString(ARG_KEEP_RESULT) == "true"
        try {
            File(root, "project.json").writeText(projectConfig(root).toJson(false), Charsets.UTF_8)
            File(root, "main.js").writeText(SCRIPT, Charsets.UTF_8)

            ProjectLauncher(root.absolutePath).launch(AutoJs.instance.scriptEngineService)

            val result = awaitResult(resultFile)
            assertNotNull("no result in $RESULT_TIMEOUT_MS ms", result)
            result!!
            assertEquals("continuation.enabled ($result)", "true", result.optString("enabled"))
            assertEquals("await() ($result)", RESUMED_VALUE, result.optString("awaited"))
        } finally {
            root.deleteRecursively()
            if (!keepResult) resultFile.delete()
        }
    }

    @Test
    fun executionConfigOfPackagedAppCarriesUseFeatures() {
        val root = File(context.cacheDir, "issues-usefeatures-config").apply { deleteRecursively(); check(mkdirs()) }
        try {
            val main = File(root, "main.js").apply { writeText("'use strict';\n", Charsets.UTF_8) }
            val launch = ScriptLaunchSourceFactory.createPathLaunch(
                path = main.path,
                workingDirectory = root.path,
                defaultWorkingDirectory = root.path,
            )
            fun featuresOf(entry: String): List<String> {
                val config = ProjectConfig.fromJson(projectJson(entry))
                assertNotNull("read {$entry}", config)
                return AssetsProjectLauncher.withProjectFeatures(launch, config).createExecutionConfig().scriptConfig.features
            }
            FEATURE_KEYS.forEach { key ->
                assertEquals("execution config features of \"$key\"", listOf(FEATURE), featuresOf("\"$key\": [\"$FEATURE\"],"))
            }
            assertEquals("execution config features without useFeatures", emptyList<String>(), featuresOf(""))
        } finally {
            root.deleteRecursively()
        }
    }

    private fun projectConfig(source: File): ProjectConfig = ProjectConfig()
        .setName("Issues useFeatures")
        .setPackageName(APP_PACKAGE)
        .setVersionName("1.0.0")
        .setVersionCode(1)
        .setMainScriptFileName("main.js")
        .setProjectType("rhino")
        .setSourcePath(source.absolutePath)
        .setAbis(listOf(Build.SUPPORTED_ABIS.first()))
        .also { it.features = listOf(FEATURE) }

    private fun awaitResult(file: File): JSONObject? {
        val deadline = SystemClock.uptimeMillis() + RESULT_TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            val text = if (file.isFile) file.readText(Charsets.UTF_8) else ""
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (json != null && json.has("awaited")) return json
            SystemClock.sleep(200)
        }
        return null
    }

    private companion object {
        const val TAG = "IssuesUseFeatures"
        const val MARK = "ISSUES_USEFEATURES_PRODUCER"
        const val ARG_PRODUCE = "autojs.issues.usefeatures.produce"
        const val ARG_KEEP_RESULT = "autojs.issues.usefeatures.keepResult"
        const val APP_PACKAGE = "org.autojs.autojs6.issuesfeatures"
        const val APP_FILE_NAME = "issues-usefeatures"
        const val RESULT_FILE_NAME = "issues-usefeatures-result.json"
        const val PACKED_PROJECT_JSON = "assets/project/project.json"
        const val FEATURE = "continuation"
        const val RESUMED_VALUE = "resumed-42"
        const val RESULT_TIMEOUT_MS = 20_000L

        // The canonical key and its 5 aliases. zh-CN: 规范键与其 5 个别名.
        val FEATURE_KEYS = listOf("useFeatures", "useFeature", "useFeatureList", "features", "feature", "featureList")

        fun projectJson(entry: String) = """
            {
              "name": "Issues useFeatures",
              "packageName": "$APP_PACKAGE",
              "versionName": "1.0.0",
              "versionCode": 1,
              $entry
              "main": "main.js"
            }
        """.trimIndent()

        // The main body awaits a continuation that a timer resumes; without the continuation feature, await() throws.
        // zh-CN: 主体代码等待一个由定时器恢复的续体; 未启用 continuation 特性时 await() 抛出异常.
        val SCRIPT = """
            var resultFile = new java.io.File(context.getExternalFilesDir(null), '$RESULT_FILE_NAME');
            var result = { sdk: android.os.Build.VERSION.SDK_INT, enabled: String(continuation.enabled) };
            function save() {
                var writer = new java.io.FileWriter(resultFile);
                try {
                    writer.write(JSON.stringify(result));
                } finally {
                    writer.close();
                }
            }
            var control = continuation.create();
            var timer = setTimeout(function () {
                control.resume('$RESUMED_VALUE');
            }, 300);
            try {
                result.awaited = String(control.await());
            } catch (e) {
                clearTimeout(timer);
                result.awaited = 'throws | ' + String(e && e.message || e);
            }
            save();
            console.log('ISSUES_USEFEATURES_RESULT ' + JSON.stringify(result));
        """.trimIndent() + "\n"
    }

}
