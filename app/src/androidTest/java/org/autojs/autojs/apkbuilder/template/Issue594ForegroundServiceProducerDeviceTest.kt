package org.autojs.autojs.apkbuilder.template

import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
 * Opt-in producer for issue #594 (docs/issues/ROADMAP.md P2.1 / P2.5, driven by `tools/issue594/issue594_fgs_check.py`):
 * builds packaged apps with the real APK Builder template plugin and keeps them in the external files directory,
 * together with a summary (`issue594-<app>.json`) of the permissions requested by the built APK and of the
 * `permissions` left in the `project.json` on disk after the build.
 *
 * Apps: `custom` declares only the 4 permissions of the report (no foreground service permission),
 * `default` keeps the default permissions. The script of each app starts the foreground service through
 * the same `ForegroundService.start()` that the "Foreground service" switch of a packaged app calls,
 * and writes the result to `issue594-result.json` in its own external files directory; after a started service,
 * it calls `stop()` (the switch turned off) once the check script creates `issue594-stop`. When `start()` refuses,
 * the script also starts the service directly a few seconds later, to probe the `try / catch` in `AppForegroundService.onCreate`.
 *
 * zh-CN:
 *
 * issue #594 的按需生产者 (docs/issues/ROADMAP.md P2.1 / P2.5, 由 `tools/issue594/issue594_fgs_check.py` 驱动):
 * 用真实的 APK Builder 模板插件打包应用, 产物留在外部文件目录, 另附摘要 (`issue594-<app>.json`):
 * 构建出的 APK 申请的权限, 以及构建后磁盘上 `project.json` 里的 `permissions`.
 *
 * 应用: `custom` 只声明报告里的 4 项权限 (不含前台服务权限), `default` 保留默认权限. 每个应用的脚本
 * 经打包应用 "前台服务" 开关调用的同一个 `ForegroundService.start()` 启动前台服务,
 * 并把结果写到自身外部文件目录的 `issue594-result.json`; 服务启动后, 检查脚本创建 `issue594-stop` 时调用 `stop()` (即关闭开关).
 * `start()` 拒绝启动时, 脚本数秒后还会直接启动服务,
 * 用于探查 `AppForegroundService.onCreate` 里的 `try / catch`.
 */
@RunWith(AndroidJUnit4::class)
class Issue594ForegroundServiceProducerDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun producesPackagedApps() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Opt-in; pass -e $ARG_APPS custom,default", !arguments.getString(ARG_APPS).isNullOrBlank())
        val apps = arguments.getString(ARG_APPS)!!.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val externalFiles = requireNotNull(context.getExternalFilesDir(null))
        val root = File(context.cacheDir, "issue594-sources").apply { deleteRecursively() }
        try {
            apps.forEach { app ->
                require(app == APP_CUSTOM || app == APP_DEFAULT) { "Unknown app: $app" }
                val source = File(root, app).apply { check(mkdirs()) }
                val output = File(externalFiles, "issue594-$app.apk").apply { delete() }
                val summaryFile = File(externalFiles, "issue594-$app.json").apply { delete() }
                val config = ProjectConfig()
                    .setName("Issue594 $app")
                    .setPackageName("$PACKAGE_PREFIX$app")
                    .setVersionName("1.0.0")
                    .setVersionCode(1)
                    .setMainScriptFileName("main.js")
                    .setProjectType("rhino")
                    .setSourcePath(source.absolutePath)
                    .setAbis(listOf(Build.SUPPORTED_ABIS.first()))
                if (app == APP_CUSTOM) {
                    config.setPermissions(CUSTOM_PERMISSIONS)
                }
                val projectFile = File(source, "project.json").apply { writeText(config.toJson(false), Charsets.UTF_8) }
                File(source, "main.js").writeText(SCRIPT, Charsets.UTF_8)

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
                val diskPermissions = ProjectConfig.fromJson(projectFile.readText(Charsets.UTF_8))?.permissions
                val summary = JSONObject().apply {
                    put("app", app)
                    put("bytes", output.length())
                    put("userPermissions", JSONArray(config.permissions))
                    put("manifestPermissions", JSONArray(requested.sorted()))
                    put("diskPermissions", diskPermissions?.let { JSONArray(it) } ?: JSONObject.NULL)
                }
                summaryFile.writeText(summary.toString(), Charsets.UTF_8)
                Log.i(TAG, "$MARK app=$app summary=$summary")
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private companion object {
        const val TAG = "Issue594Producer"
        const val MARK = "ISSUE594_PRODUCER"
        const val ARG_APPS = "autojs.issue594.apps"
        const val APP_CUSTOM = "custom"
        const val APP_DEFAULT = "default"
        const val PACKAGE_PREFIX = "org.autojs.autojs6.issue594"

        // The 4 permissions of the report. zh-CN: 报告里的 4 项权限.
        val CUSTOM_PERMISSIONS = listOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.SYSTEM_ALERT_WINDOW",
        )

        // The result is written right after start() and again after a few seconds; a crash in between leaves the first one.
        // zh-CN: start() 返回后立即写一次结果, 数秒后再写一次; 两次之间崩溃时只留下第一次.
        val SCRIPT = """
            var resultFile = new java.io.File(context.getExternalFilesDir(null), 'issue594-result.json');
            var result = { sdk: android.os.Build.VERSION.SDK_INT };
            function save() {
                var writer = new java.io.FileWriter(resultFile);
                try {
                    writer.write(JSON.stringify(result));
                } finally {
                    writer.close();
                }
            }
            function service() {
                return new org.autojs.autojs.service.ForegroundService(context);
            }
            try {
                result.start = String(service().start());
            } catch (e) {
                result.start = 'throws | ' + String(e && e.message || e);
            }
            save();
            setTimeout(function () {
                try {
                    result.running = String(service().isRunning());
                } catch (e) {
                    result.running = 'throws | ' + String(e && e.message || e);
                }
                if (result.start === 'true') {
                    result.stopStep = 'waiting';
                }
                save();
                console.log('ISSUE594_RESULT ' + JSON.stringify(result));
                if (result.start === 'false') {
                    setTimeout(probeDirectStart, 6000);
                } else if (result.start === 'true') {
                    waitForStopRequest(0);
                }
            }, 4000);
            // After it has looked at the foreground state, the check script asks for the stop by creating issue594-stop
            // next to the result; stop() is what switching the "Foreground service" switch off calls.
            // zh-CN: 检查脚本看完前台状态后, 在结果文件旁创建 issue594-stop 请求停止; stop() 就是关闭 "前台服务" 开关时的调用.
            var stopFile = new java.io.File(context.getExternalFilesDir(null), 'issue594-stop');
            function waitForStopRequest(elapsed) {
                if (!stopFile.exists() && elapsed < 60000) {
                    setTimeout(function () {
                        waitForStopRequest(elapsed + 500);
                    }, 500);
                    return;
                }
                try {
                    result.stop = String(service().stop());
                } catch (e) {
                    result.stop = 'throws | ' + String(e && e.message || e);
                }
                save();
                setTimeout(function () {
                    try {
                        result.stopRunning = String(service().isRunning());
                    } catch (e) {
                        result.stopRunning = 'throws | ' + String(e && e.message || e);
                    }
                    save();
                }, 3000);
            }
            // When start() refuses, start the service directly, bypassing the permission check of start(), to see what
            // the try / catch around startForeground() in AppForegroundService.onCreate leaves (ROADMAP T4).
            // zh-CN: start() 拒绝启动时, 绕过 start() 的权限检查直接启动服务, 观察 AppForegroundService.onCreate 里
            // startForeground() 外的 try / catch 留下的结果 (ROADMAP T4).
            function probeDirectStart() {
                try {
                    var intent = new android.content.Intent(context, org.autojs.autojs.external.foreground.AppForegroundService);
                    context.startForegroundService(intent);
                    result.direct = 'called';
                } catch (e) {
                    result.direct = 'throws | ' + String(e && e.message || e);
                }
                save();
                setTimeout(function () {
                    try {
                        result.directRunning = String(service().isRunning());
                    } catch (e) {
                        result.directRunning = 'throws | ' + String(e && e.message || e);
                    }
                    save();
                }, 6000);
            }
        """.trimIndent() + "\n"
    }

}
