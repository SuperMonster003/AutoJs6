package org.autojs.autojs.apkbuilder.template

import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.service.ForegroundServicePermissionGuard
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
 * Opt-in producer for Q8 of issue #594 (docs/issues/ROADMAP.md P7.4 / P7.3, driven by `tools/issue594/q8_capture_check.py`):
 * builds packaged apps with the real APK Builder template plugin and keeps them in the external files directory, together
 * with a summary (`q8-<app>.json`) of the permissions requested by the built APK.
 *
 * Apps: `capture` keeps the default permissions without `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `capturefull` keeps the
 * default permissions; the script of both calls `requestScreenCapture()`, takes one screenshot when granted, and writes
 * the result to `q8-result.json` in its own external files directory, again after the start timeout of a foreground
 * service. `boot` keeps the default permissions without `RECEIVE_BOOT_COMPLETED` and turns on `launchConfig.runOnBoot`,
 * to check that the packaging keeps that permission (D12); it is not run.
 *
 * zh-CN:
 *
 * issue #594 的 Q8 按需生产者 (docs/issues/ROADMAP.md P7.4 / P7.3, 由 `tools/issue594/q8_capture_check.py` 驱动):
 * 用真实的 APK Builder 模板插件打包应用, 产物留在外部文件目录, 另附摘要 (`q8-<app>.json`): 构建出的 APK 申请的权限.
 *
 * 应用: `capture` 保留去掉 `FOREGROUND_SERVICE_MEDIA_PROJECTION` 的默认权限, `capturefull` 保留默认权限; 两者的脚本都调用
 * `requestScreenCapture()`, 获准时截一次屏, 把结果写到自身外部文件目录的 `q8-result.json`, 等过前台服务的启动超时后再写一次.
 * `boot` 保留去掉 `RECEIVE_BOOT_COMPLETED` 的默认权限并开启 `launchConfig.runOnBoot`, 用于核对打包时保留该权限 (D12), 不运行.
 */
@RunWith(AndroidJUnit4::class)
class Issue594ScreenCaptureProducerDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun producesPackagedApps() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Opt-in; pass -e $ARG_APPS capture,capturefull,boot", !arguments.getString(ARG_APPS).isNullOrBlank())
        val apps = arguments.getString(ARG_APPS)!!.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val externalFiles = requireNotNull(context.getExternalFilesDir(null))
        val root = File(context.cacheDir, "q8-sources").apply { deleteRecursively() }
        try {
            apps.forEach { app ->
                val left = requireNotNull(LEFT_OUT[app]) { "Unknown app: $app" }
                val source = File(root, app).apply { check(mkdirs()) }
                val output = File(externalFiles, "q8-$app.apk").apply { delete() }
                val summaryFile = File(externalFiles, "q8-$app.json").apply { delete() }
                val config = ProjectConfig()
                    .setName("Q8 $app")
                    .setPackageName("$PACKAGE_PREFIX$app")
                    .setVersionName("1.0.0")
                    .setVersionCode(1)
                    .setMainScriptFileName("main.js")
                    .setProjectType("rhino")
                    .setSourcePath(source.absolutePath)
                    .setAbis(listOf(Build.SUPPORTED_ABIS.first()))
                    .setPermissions(ProjectConfig.DEFAULT_PERMISSIONS.filterNot { it == left })
                if (app == APP_BOOT) {
                    config.launchConfig.isRunOnBoot = true
                }
                File(source, "project.json").writeText(config.toJson(false), Charsets.UTF_8)
                File(source, "main.js").writeText(if (app == APP_BOOT) "toast('Q8 boot');\n" else SCRIPT, Charsets.UTF_8)

                val outcome = RemoteApkBuildClient.buildBlocking(
                    context = context,
                    projectConfig = config,
                    outApk = output,
                    cancelSignal = AtomicBoolean(false),
                    preferredPluginPackageName = ApkBuilderTemplatePluginIds.PACKAGE_NAME,
                )
                assertEquals("$app: ${outcome.errors}", ApkBuildResult.STATUS_OK, outcome.status)

                @Suppress("DEPRECATION")
                val requested = context.packageManager
                    .getPackageArchiveInfo(output.path, PackageManager.GET_PERMISSIONS)
                    ?.requestedPermissions.orEmpty().toList()
                val summary = JSONObject().apply {
                    put("app", app)
                    put("bytes", output.length())
                    put("leftOut", left)
                    put("runOnBoot", config.launchConfig.isRunOnBoot)
                    put("userPermissions", JSONArray(config.permissions))
                    put("manifestPermissions", JSONArray(requested.sorted()))
                }
                summaryFile.writeText(summary.toString(), Charsets.UTF_8)
                Log.i(TAG, "$MARK app=$app summary=$summary")
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private companion object {
        const val TAG = "Q8Producer"
        const val MARK = "Q8_PRODUCER"
        const val ARG_APPS = "autojs.issue594.q8apps"
        const val APP_BOOT = "boot"
        const val PACKAGE_PREFIX = "org.autojs.autojs6.q8"

        // The default permission each app leaves out (none for capturefull).
        // zh-CN: 每个应用去掉的默认权限 (capturefull 不去掉).
        val LEFT_OUT = mapOf(
            "capture" to ForegroundServicePermissionGuard.FOREGROUND_SERVICE_MEDIA_PROJECTION,
            "capturefull" to "",
            APP_BOOT to RuntimeRequiredPermissions.RECEIVE_BOOT_COMPLETED,
        )

        // The result is written before the request, after it, and again past the start timeout of a foreground service,
        // so a crash in between leaves the last step reached.
        // zh-CN: 请求前, 请求后, 以及等过前台服务启动超时后各写一次结果, 中途崩溃时留下最后到达的步骤.
        val SCRIPT = """
            var resultFile = new java.io.File(context.getExternalFilesDir(null), 'q8-result.json');
            var result = { sdk: android.os.Build.VERSION.SDK_INT, step: 'requesting' };
            function save() {
                var writer = new java.io.FileWriter(resultFile);
                try {
                    writer.write(JSON.stringify(result));
                } finally {
                    writer.close();
                }
            }
            save();
            var started = Date.now();
            try {
                result.request = String(requestScreenCapture());
            } catch (e) {
                result.request = 'throws | ' + String(e && e.message || e);
            }
            result.requestMillis = Date.now() - started;
            result.step = 'requested';
            save();
            if (result.request === 'true') {
                try {
                    var image = captureScreen();
                    result.capture = image.getWidth() + 'x' + image.getHeight();
                } catch (e) {
                    result.capture = 'throws | ' + String(e && e.message || e);
                }
                save();
            }
            setTimeout(function () {
                result.step = 'alive';
                result.aliveMillis = Date.now() - started;
                save();
                console.log('Q8_CAPTURE_RESULT ' + JSON.stringify(result));
            }, 12000);
        """.trimIndent() + "\n"
    }

}
