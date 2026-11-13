package org.autojs.autojs.apkbuilder.template

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.project.ProjectConfig
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Builds the packaged app of the 3-Paper PDF packaged app check (3-Paper PDF ROADMAP P5.5, Q145 (b)), driven by
 * `.python/packaged_app_check.py` of the 3-Paper PDF plugin repository.
 *
 * [producesPackagedApp] (opt-in) packs a Rhino project with the real APK Builder template plugin and keeps the APK in
 * the external files directory together with a summary. The script of the app calls `pdf.fromText`, `open`, `render`,
 * `merge`, `info`, `encrypt` and `view` once each and writes every result or error code to
 * `paper-packaged-result.json` in its own external files directory; with the plugin present it then keeps one
 * document open and stays alive, so the driver can kill the app and watch the plugin release what it held.
 *
 * zh-CN:
 *
 * 生成 3-Paper PDF 打包应用检查所用的打包应用 (3-Paper PDF ROADMAP P5.5, Q145 (b)), 由 3-Paper PDF 插件仓库的
 * `.python/packaged_app_check.py` 驱动.
 *
 * [producesPackagedApp] (按需) 用真实的 APK Builder 模板插件打包一个 Rhino 项目, APK 与摘要留在外部文件目录.
 * 应用脚本对 `pdf.fromText`, `open`, `render`, `merge`, `info`, `encrypt` 与 `view` 各调用一次, 把每项结果或错误码
 * 写到自身外部文件目录的 `paper-packaged-result.json`; 插件可用时随后保持一个文档打开并让进程常驻,
 * 驱动脚本据此杀掉应用, 观察插件释放它持有的文档与临时目录.
 */
@RunWith(AndroidJUnit4::class)
class PackagedAppPdfDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun producesPackagedApp() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Opt-in; pass -e $ARG_PRODUCE true", arguments.getString(ARG_PRODUCE) == "true")
        val externalFiles = requireNotNull(context.getExternalFilesDir(null))
        val source = File(context.cacheDir, "paper-packaged-source").apply { deleteRecursively(); check(mkdirs()) }
        val output = File(externalFiles, "$APP_FILE_NAME.apk").apply { delete() }
        val summaryFile = File(externalFiles, "$APP_FILE_NAME.json").apply { delete() }
        try {
            val config = ProjectConfig()
                .setName("Paper packaged")
                .setPackageName(APP_PACKAGE)
                .setVersionName("1.0.0")
                .setVersionCode(1)
                .setMainScriptFileName("main.js")
                .setProjectType("rhino")
                .setSourcePath(source.absolutePath)
                .setAbis(listOf(Build.SUPPORTED_ABIS.first()))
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

            val summary = JSONObject().apply {
                put("packageName", APP_PACKAGE)
                put("bytes", output.length())
            }
            summaryFile.writeText(summary.toString(), Charsets.UTF_8)
            Log.i(TAG, "$MARK summary=$summary")
        } finally {
            source.deleteRecursively()
        }
    }

    private companion object {
        const val TAG = "PaperPackaged"
        const val MARK = "PAPER_PACKAGED_PRODUCER"
        const val ARG_PRODUCE = "autojs.paper.packaged.produce"
        const val APP_PACKAGE = "org.autojs.autojs6.paperpdf"
        const val APP_FILE_NAME = "paper-packaged"
        const val RESULT_FILE_NAME = "paper-packaged-result.json"

        // Every step records { ok, value } or { ok: false, code }, so the run without the plugin reports
        // PLUGIN_UNAVAILABLE per call; that run first writes placeholder inputs, since the host checks that an input
        // exists before it reaches the plugin. zh-CN: 每一步记录 { ok, value } 或 { ok: false, code }, 未装插件的一遍逐项报
        // PLUGIN_UNAVAILABLE; 这一遍先写占位输入, 因为宿主在接触插件之前先检查输入文件是否存在.
        val SCRIPT = """
            var dir = context.getExternalFilesDir(null);
            var resultFile = new java.io.File(dir, '$RESULT_FILE_NAME');
            resultFile.delete();
            function path(name) {
                var file = new java.io.File(dir, name);
                file.delete();
                return String(file.getAbsolutePath());
            }
            var A = path('a.pdf'), B = path('b.pdf'), M = path('m.pdf'), E = path('e.pdf');
            var result = {
                sdk: android.os.Build.VERSION.SDK_INT,
                uid: android.os.Process.myUid(),
                pid: android.os.Process.myPid(),
                available: String(pdf.isAvailable()),
                steps: {},
                done: false
            };
            if (result.available !== 'true') {
                // Inputs exist, so each call reaches the availability check instead of FILE_NOT_FOUND.
                [A, B, M, E].forEach(function (name) {
                    var out = new java.io.FileOutputStream(name);
                    try {
                        out.write(new java.lang.String('placeholder').getBytes('UTF-8'));
                    } finally {
                        out.close();
                    }
                });
            }
            function save() {
                var writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(resultFile), 'UTF-8');
                try {
                    writer.write(JSON.stringify(result));
                } finally {
                    writer.close();
                }
            }
            function codeOf(e) {
                return String(e && (e.code || e.name) || 'ERROR');
            }
            function step(name, body) {
                var started = Date.now();
                try {
                    result.steps[name] = { ok: true, value: body() };
                } catch (e) {
                    result.steps[name] = { ok: false, code: codeOf(e), message: String(e && e.message || e).slice(0, 160) };
                }
                result.steps[name].ms = Date.now() - started;
                save();
                return result.steps[name].ok;
            }

            step('fromText', function () {
                var one = pdf.fromText('Packaged app\n\nPage one of the 3-Paper PDF check', A);
                var two = pdf.fromText('Packaged app\n\nPage two', B);
                return { pageCount: one.pageCount + two.pageCount, sizeBytes: one.sizeBytes };
            });
            step('open', function () {
                var doc = pdf.open(A);
                try {
                    return { pageCount: doc.pageCount };
                } finally {
                    doc.close();
                }
            });
            step('render', function () {
                var img = pdf.render(A, 1, { dpi: 72 });
                try {
                    return { width: img.getWidth(), height: img.getHeight() };
                } finally {
                    img.recycle();
                }
            });
            step('merge', function () {
                var merged = pdf.merge([A, B], M);
                return { pageCount: merged.pageCount, sizeBytes: merged.sizeBytes };
            });
            step('info', function () {
                var info = pdf.info(M);
                return { pageCount: info.pageCount, encrypted: info.encrypted };
            });
            step('encrypt', function () {
                pdf.encrypt(A, E, { userPassword: 'open-me' });
                var withoutPassword = 'OK';
                try {
                    pdf.info(E);
                } catch (e) {
                    withoutPassword = codeOf(e);
                }
                return { withoutPassword: withoutPassword, encrypted: pdf.info(E, { password: 'open-me' }).encrypted };
            });

            var finished = false;
            var held = null;
            function finish() {
                if (finished) return;
                finished = true;
                step('hold', function () {
                    held = pdf.open(A);
                    return { pageCount: held.pageCount };
                });
                result.done = true;
                save();
                console.log('PAPER_PACKAGED_RESULT ' + JSON.stringify(result));
                if (held) {
                    // Keeps the process alive with the document open until the driver kills the app.
                    setInterval(function () {}, 60000);
                }
            }

            var session = null;
            var view = { pages: [] };
            if (!step('view', function () {
                session = pdf.view(M, { page: 2 });
                return view;
            })) {
                finish();
            } else {
                session.on('page', function (e) {
                    view.pages.push(e.page);
                });
                session.on('close', function (e) {
                    view.reason = String(e.reason);
                    save();
                    finish();
                });
                setTimeout(function () {
                    try {
                        var state = session.state();
                        view.state = { page: state.page, pageCount: state.pageCount, visible: state.visible };
                    } catch (e) {
                        view.stateError = codeOf(e);
                    }
                    save();
                    session.close({ finish: true });
                }, 4000);
                setTimeout(function () {
                    if (!finished) {
                        view.reason = view.reason || 'no close event';
                        finish();
                    }
                }, 20000);
            }
        """.trimIndent() + "\n"
    }

}
