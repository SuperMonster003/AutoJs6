package org.autojs.autojs.apkbuilder.template

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.project.ProjectConfig
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Producer of the packaged app smoke of the inrt-slim roadmap (docs/inrt-slim/ROADMAP.md P0.4), driven by
 * tools/inrt-slim/smoke/smoke_check.py, which pushes the project, installs, grants and runs the produced APK.
 *
 * The project is read as it is from the `source` directory (its project.json and every file below it), so a variant
 * (default or minimal build options) is a different project.json written by the driver; only `sourcePath` and, when
 * `abi` is given, `abis` are replaced. The APK Builder template is switched on in the Plugin Center store for the build
 * and the stored values are committed back afterwards.
 *
 * Arguments (prefix `autojs.inrtSlim.`):
 * - `produce`: must be `true`, otherwise the test is skipped.
 * - `source`: device directory of the project, readable by the host (for example below its external files directory).
 * - `name`: output base name, default `inrt-slim-smoke`; the APK and a JSON summary are written to
 *   `<external files>/inrt-slim/<name>.apk` and `<name>.json`.
 * - `abi`: packaged ABI replacing the `abis` of project.json.
 *
 * zh-CN:
 *
 * inrt-slim 路线图打包应用冒烟的生产者 (docs/inrt-slim/ROADMAP.md P0.4), 由 tools/inrt-slim/smoke/smoke_check.py 驱动
 * (推送项目, 安装, 授权, 运行产物). 项目按 `source` 目录原样读取 (其 project.json 与其下全部文件), 因此变体 (默认或最小打包选项)
 * 就是驱动脚本写出的另一份 project.json; 只替换 `sourcePath`, 给出 `abi` 时替换 `abis`. 构建期间在插件中心存储里开启
 * APK Builder 模板, 之后把原值提交回去. 参数见上.
 */
@RunWith(AndroidJUnit4::class)
class InrtSlimSmokeProducerDeviceTest {

    @Test
    fun producesPackagedApp() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Opt-in; pass -e $PREFIX.produce true", arguments.getString("$PREFIX.produce") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceInput = File(requireNotNull(arguments.getString("$PREFIX.source")) { "$PREFIX.source is required" })
        val name = arguments.getString("$PREFIX.name", "inrt-slim-smoke").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val abi = arguments.getString("$PREFIX.abi")?.trim()?.takeIf { it.isNotEmpty() }

        val outputDir = File(context.getExternalFilesDir(null), "inrt-slim").apply { mkdirs() }
        val output = File(outputDir, "$name.apk").apply { delete() }
        val report = File(outputDir, "$name.json").apply { delete() }
        val source = File(context.cacheDir, "inrt-slim-smoke-project").apply {
            deleteRecursively()
            mkdirs()
        }
        val template = ApkBuilderTemplatePluginIds.PACKAGE_NAME
        val enableState = context.getSharedPreferences(ENABLE_STATE_PREFERENCES, Context.MODE_PRIVATE)
        // The stored values (absent ones included) are put back as they were.
        // zh-CN: 按存储原值 (含缺失的键) 还原.
        val previousState = listOf(PluginCenterKeys.PLUGIN_ENABLED.key(template).name, PluginCenterKeys.PLUGIN_SUSPENDED.key(template).name)
            .associateWith { key -> if (enableState.contains(key)) enableState.getBoolean(key, false) else null }
        val result = JSONObject().put("name", name).put("sdk", Build.VERSION.SDK_INT)
        var status = Int.MIN_VALUE
        try {
            check(File(sourceInput, "project.json").isFile) { "project.json not found in $sourceInput" }
            sourceInput.copyRecursively(source, overwrite = true)
            val config = requireNotNull(ProjectConfig.fromJson(File(source, "project.json").readText(Charsets.UTF_8))) {
                "project.json of $sourceInput is not a project configuration"
            }
            config.setSourcePath(source.absolutePath)
            abi?.let { config.setAbis(listOf(it)) }
            File(source, "project.json").writeText(config.toJson(false), Charsets.UTF_8)
            PluginEnableStore.setEnabled(context, template, true)
            val started = SystemClock.elapsedRealtime()
            val outcome = RemoteApkBuildClient.buildBlocking(
                context = context,
                projectConfig = config,
                outApk = output,
                cancelSignal = AtomicBoolean(false),
                preferredPluginPackageName = template,
            )
            status = outcome.status

            @Suppress("DEPRECATION")
            val archive = output.takeIf { it.isFile }?.let {
                context.packageManager.getPackageArchiveInfo(it.path, PackageManager.GET_PERMISSIONS)
            }
            result.put("status", outcome.status)
                .put("success", outcome.isSuccess && output.isFile)
                .put("elapsedMs", SystemClock.elapsedRealtime() - started)
                .put("errors", JSONArray(outcome.errors))
                .put("warnings", JSONArray(outcome.warnings))
                .put("bytes", if (output.isFile) output.length() else -1)
                .put("packageName", archive?.packageName ?: JSONObject.NULL)
                .put("abis", JSONArray(config.abis))
                .put("libs", JSONArray(config.libs))
                .put("permissions", JSONArray(config.permissions))
                .put("requestedPermissions", JSONArray(archive?.requestedPermissions.orEmpty().sorted()))
            Log.i(TAG, "$name: status ${outcome.status}, ${output.length()} bytes, errors ${outcome.errors.size}")
        } catch (error: Throwable) {
            result.put("success", false).put("exception", error.stackTraceToString().take(4000))
        } finally {
            // PluginEnableStore writes asynchronously and the instrumentation kills the process right after the test.
            // zh-CN: PluginEnableStore 为异步写入, 测试结束后插测进程即被结束, 因此在此同步提交原值.
            enableState.edit().apply {
                previousState.forEach { (key, value) -> if (value == null) remove(key) else putBoolean(key, value) }
            }.commit()
            source.deleteRecursively()
            report.writeText(result.toString(2), Charsets.UTF_8)
        }
        assertEquals("build status of $name: ${result.optJSONArray("errors")} ${result.optString("exception")}", ApkBuildResult.STATUS_OK, status)
    }

    private companion object {
        const val PREFIX = "autojs.inrtSlim"
        const val TAG = "InrtSlimSmokeProducer"
        const val ENABLE_STATE_PREFERENCES = "plugin_center_enable_state"
    }
}
