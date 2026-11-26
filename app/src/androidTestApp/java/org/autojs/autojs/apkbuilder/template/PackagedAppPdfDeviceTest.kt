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
 * Builds the packaged app of the 3-Paper PDF packaged app check (3-Paper PDF ROADMAP P5.5 and P6.15, Q145 (b)), driven by
 * `.python/packaged_app_check.py` of the 3-Paper PDF plugin repository.
 *
 * [producesPackagedApp] (opt-in) packs a Rhino project with the real APK Builder template plugin and keeps the APK in
 * the external files directory together with a summary. The script of the app calls `pdf.fromText`, `open`, `render`,
 * `merge`, `info`, `encrypt` and `view` once each, and the methods of contract version 2 (3-Paper PDF 1.1.0)
 * `watermark`, `compress` and `fillForm` once each (the form is a two-field AcroForm the script writes itself), and
 * writes every result or error code to `paper-packaged-result.json` in its own external files directory; with the
 * plugin present it then keeps one
 * document open and stays alive, so the driver can kill the app and watch the plugin release what it held.
 *
 * zh-CN:
 *
 * 生成 3-Paper PDF 打包应用检查所用的打包应用 (3-Paper PDF ROADMAP P5.5 与 P6.15, Q145 (b)), 由 3-Paper PDF 插件仓库的
 * `.python/packaged_app_check.py` 驱动.
 *
 * [producesPackagedApp] (按需) 用真实的 APK Builder 模板插件打包一个 Rhino 项目, APK 与摘要留在外部文件目录.
 * 应用脚本对 `pdf.fromText`, `open`, `render`, `merge`, `info`, `encrypt` 与 `view` 各调用一次, 对契约版本 2 (3-Paper PDF
 * 1.1.0) 的 `watermark`, `compress` 与 `fillForm` 各调用一次 (表单是脚本自己写出的两个字段的 AcroForm), 把每项结果或错误码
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
            var W = path('w.pdf'), C = path('c.pdf'), F = path('form.pdf'), G = path('form-filled.pdf');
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
                [A, B, M, E, F].forEach(function (name) {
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

            // Contract version 2 (3-Paper PDF 1.1.0). The pdf module cannot create form fields, so the script writes a
            // one-page AcroForm with a text field (name, default Ada) and a checkbox (agree); every character is ASCII,
            // so the string length is the byte offset of the cross-reference table.
            // zh-CN: 契约版本 2 (3-Paper PDF 1.1.0). pdf 模块不能新建表单字段, 脚本直接写出一页 AcroForm, 带一个文本框 (name, 默认值
            // Ada) 与一个复选框 (agree); 全部为 ASCII 字符, 字符串长度即交叉引用表的字节偏移.
            function stream(dict, content) {
                return '<< ' + dict + '/Length ' + content.length + ' >>\nstream\n' + content + '\nendstream';
            }
            function writeForm(name) {
                var objects = [
                    '<< /Type /Catalog /Pages 2 0 R /AcroForm << /Fields [5 0 R 6 0 R] /DR << /Font << /Helv 4 0 R >> >> /DA (/Helv 12 Tf 0 g) >> >>',
                    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
                    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /Helv 4 0 R >> >> /Contents 7 0 R /Annots [5 0 R 6 0 R] >>',
                    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>',
                    '<< /Type /Annot /Subtype /Widget /P 3 0 R /F 4 /Rect [160 740 460 760] /FT /Tx /T (name) /V (Ada) /DV (Ada) /DA (/Helv 12 Tf 0 g) >>',
                    '<< /Type /Annot /Subtype /Widget /P 3 0 R /F 4 /Rect [160 700 174 714] /FT /Btn /T (agree) /V /Off /AS /Off /AP << /N << /Yes 8 0 R /Off 9 0 R >> >> >>',
                    stream('', 'BT /Helv 12 Tf 72 745 Td (Name:) Tj 0 -40 Td (I agree:) Tj ET'),
                    stream('/Type /XObject /Subtype /Form /BBox [0 0 14 14] ', '0 G 0.5 0.5 13 13 re S 0 g 3 3 8 8 re f'),
                    stream('/Type /XObject /Subtype /Form /BBox [0 0 14 14] ', '0 G 0.5 0.5 13 13 re S')
                ];
                var text = '%PDF-1.7\n';
                var offsets = [];
                objects.forEach(function (body, i) {
                    offsets.push(text.length);
                    text += (i + 1) + ' 0 obj\n' + body + '\nendobj\n';
                });
                var xref = text.length;
                text += 'xref\n0 ' + (objects.length + 1) + '\n0000000000 65535 f \n';
                offsets.forEach(function (offset) {
                    text += ('0000000000' + offset).slice(-10) + ' 00000 n \n';
                });
                text += 'trailer\n<< /Size ' + (objects.length + 1) + ' /Root 1 0 R >>\nstartxref\n' + xref + '\n%%EOF\n';
                var out = new java.io.FileOutputStream(name);
                try {
                    out.write(new java.lang.String(text).getBytes('US-ASCII'));
                } finally {
                    out.close();
                }
            }
            function codes(r) {
                return r.warningCodes ? r.warningCodes.map(function (c) { return c === null ? null : String(c); }) : null;
            }
            step('watermark', function () {
                var r = pdf.watermark(A, W, { text: 'PACKAGED', opacity: 0.3 });
                return { pageCount: r.pageCount, sizeBytes: r.sizeBytes, sourceBytes: Number(new java.io.File(A).length()), warningCodes: codes(r) };
            });
            step('compress', function () {
                var r = pdf.compress(M, C);
                return { pageCount: pdf.info(C).pageCount, sourceBytes: r.sourceBytes, sizeBytes: r.sizeBytes, warnings: r.warnings.length, warningCodes: codes(r) };
            });
            step('fillForm', function () {
                if (result.available === 'true') writeForm(F);
                var r = pdf.fillForm(F, G, { name: 'Packaged', agree: true });
                var after = {};
                pdf.forms(G).forEach(function (f) {
                    after[f.name] = f.value;
                });
                return { filled: r.filled, name: String(after.name), agree: after.agree === true, warningCodes: codes(r) };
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
