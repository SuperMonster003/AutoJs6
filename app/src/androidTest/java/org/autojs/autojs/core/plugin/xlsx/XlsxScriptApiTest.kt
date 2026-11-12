package org.autojs.autojs.core.plugin.xlsx

import android.content.Context
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.AutoJs
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The `xlsx` script module end to end against the installed 3-Tally Sheet plugin (3-Tally Sheet roadmap P1.3): a script run by
 * the production Rhino engine reads CSV files through the convenience layer (rows, header objects, A1 ranges, 2 500 rows over
 * several chunks), the object layer (`open`, `sheet`, `eachRow` in chunks and stopped early, `cell` by ref and by row / col,
 * `find`), `sniff`, the `Async` forms with `promise.cancel()` rejecting with `CANCELLED`, and the `XlsxError` codes of refused
 * calls; then writes what it saw to a marker file. Writing is checked against the plugin's `FORMATS_WRITE`: while it is empty
 * (before plugin P2.3) a write fails without leaving the output behind. Skipped when the plugin is not installed.
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.xlsx.XlsxScriptApiTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * zh-CN: 针对已安装的 3-Tally Sheet 插件端到端检查 `xlsx` 脚本模块 (3-Tally Sheet 路线图 P1.3): 由正式 Rhino 引擎运行的脚本经便捷层读取 CSV (行, 表头对象,
 * A1 范围, 跨多个块的 2500 行), 经对象层 (`open`, `sheet`, 分块与提前停止的 `eachRow`, 按引用与按行列的 `cell`, `find`), `sniff`, `Async` 形态 (其中
 * `promise.cancel()` 以 `CANCELLED` 拒绝) 以及被拒调用的 `XlsxError` 错误码, 再把所见写入标记文件. 写入按插件的 `FORMATS_WRITE` 检查: 为空时
 * (插件 P2.3 之前) 写入失败且不留下输出文件. 未安装插件时跳过.
 */
class XlsxScriptApiTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val root by lazy { File(context.cacheDir, "xlsx-script-${System.nanoTime()}").apply { assertTrue(mkdirs()) } }

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun scriptsReadThroughBothLayers() {
        assumeTrue("the 3-Tally Sheet plugin is not installed", XlsxPluginHost.queryServiceCount(context) > 0)
        val formatsWrite = runBlocking { XlsxPluginHost.peerOf(XlsxPluginHost.getCapabilities(context)).formatsWrite }
        File(root, "people.csv").writeText("name,age,city\nAda,36,London\nBob,41,Paris\nCy,29,Rome\n")
        File(root, "big.csv").writeText(buildString {
            append("id,label\n")
            for (i in 1..BIG_ROWS) append(i).append(",row-").append(i).append('\n')
        })

        val result = runScript(
            """
            var result = {};
            function texts(row) { return row.map(String); }
            result.available = xlsx.isAvailable();
            result.names = xlsx.sheetNames("people.csv");
            result.infoType = typeof xlsx.info("people.csv");
            var rows = xlsx.read("people.csv");
            result.rows = [rows.length, texts(rows[0]), texts(rows[1])];
            var objects = xlsx.read("people.csv", { header: true });
            result.objects = [objects.length, Object.keys(objects[0]).join(), String(objects[0].name), String(objects[0].age)];
            result.ranged = xlsx.read("people.csv", { range: "A2:B3" }).map(texts);
            result.bigCount = xlsx.read("big.csv").length;

            var wb = xlsx.open("big.csv");
            var sheet = wb.sheet(wb.sheetNames()[0]);
            var each = { chunks: 0, rows: 0, starts: [] };
            sheet.eachRow(function (chunk, start) { each.chunks++; each.rows += chunk.length; each.starts.push(start); });
            result.each = [each.chunks, each.rows, each.starts.join()];
            var stopped = 0;
            sheet.eachRow(function () { stopped++; return false; }, { batch: 100 });
            result.stopped = stopped;
            result.cells = [String(sheet.cell("B2")), String(sheet.cell(3, 2))];
            var found = sheet.find("row-1500");
            result.found = found.map(function (f) { return f.ref; });
            wb.close();

            try { xlsx.read("missing.csv"); } catch (e) { result.missing = [e.code, e instanceof xlsx.XlsxError, e instanceof Error, e.name]; }
            try { xlsx.read("people.csv", { colour: 1 }); } catch (e) { result.badOption = e.code; }
            try { xlsx.read("people.csv", { range: "A1:B" }); } catch (e) { result.badRange = e.code; }
            try { xlsx.info(); } catch (e) { result.noArgs = e.code; }
            try { xlsx.read("people.csv", { onProgress: function () {} }); } catch (e) { result.syncProgress = e.code; }
            try { result.written = files.getName(xlsx.write("out.xlsx", [["a", 1]]).path); } catch (e) { result.writeCode = e.code; }
            result.outExists = files.exists("out.xlsx");
            var sniffed = xlsx.sniff("people.csv");
            result.sniff = [sniffed.format, sniffed.delimiter];

            xlsx.readAsync("people.csv", { header: true }).then(function (r) {
                result.async = r.length;
                var pending = xlsx.readAllAsync("big.csv");
                result.cancelReturned = pending.cancel();
                return pending.then(function () { return "resolved"; }, function (e) { return e.code; });
            }).then(function (outcome) {
                result.cancelOutcome = outcome;
                return xlsx.sniffAsync("people.csv", { onProgress: function () { result.progressSeen = true; } });
            }).then(function (s) {
                result.asyncSniff = s.format;
            }).catch(function (e) {
                result.asyncError = String(e);
            }).then(function () {
                result.listing = files.listDir(".").sort();
                files.write(MARKER, JSON.stringify(result));
            });
            """,
        )
        Log.i(TAG, "result: $result")

        assertTrue(result.getBoolean("available"))
        assertEquals(1, result.getJSONArray("names").length())
        assertEquals("object", result.getString("infoType"))
        assertEquals("""[4,["name","age","city"],["Ada","36","London"]]""", result.getJSONArray("rows").toString())
        assertEquals("""[3,"name,age,city","Ada","36"]""", result.getJSONArray("objects").toString())
        assertEquals("""[["Ada","36"],["Bob","41"]]""", result.getJSONArray("ranged").toString())
        assertEquals(BIG_ROWS + 1, result.getInt("bigCount"))
        assertEquals("""[3,${BIG_ROWS + 1},"1,1001,2001"]""", result.getJSONArray("each").toString())
        assertEquals(1, result.getInt("stopped"))
        assertEquals("""["row-1","row-2"]""", result.getJSONArray("cells").toString())
        assertEquals("""["B1501"]""", result.getJSONArray("found").toString())
        assertEquals("""["${XlsxErrorCodes.FILE_NOT_FOUND}",true,true,"XlsxError"]""", result.getJSONArray("missing").toString())
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, result.getString("badOption"))
        assertEquals(XlsxErrorCodes.RANGE_INVALID, result.getString("badRange"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, result.getString("noArgs"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, result.getString("syncProgress"))
        if (formatsWrite.isEmpty()) {
            assertTrue(result.optString("writeCode"), result.optString("writeCode") in setOf(XlsxErrorCodes.UNSUPPORTED, XlsxErrorCodes.UNSUPPORTED_FORMAT))
            assertFalse("a failed write leaves no output", result.getBoolean("outExists"))
        } else {
            assertEquals("out.xlsx", result.getString("written"))
            assertTrue(result.getBoolean("outExists"))
        }
        assertEquals("""["csv",","]""", result.getJSONArray("sniff").toString())
        assertEquals(3, result.getInt("async"))
        assertTrue(result.getBoolean("cancelReturned"))
        assertEquals(XlsxErrorCodes.CANCELLED, result.getString("cancelOutcome"))
        assertEquals("csv", result.getString("asyncSniff"))
        assertFalse(result.optString("asyncError"), result.has("asyncError"))
        val listing = result.getJSONArray("listing").toString()
        assertFalse("no staging file is left behind: $listing", listing.contains(".tmp") || listing.contains(".xlsx-"))
        Log.i(TAG, "XLSX_SCRIPT PASS formatsWrite=${formatsWrite.sorted()} writeCode=${result.optString("writeCode")} progressSeen=${result.optBoolean("progressSeen")}")
    }

    private fun runScript(body: String, timeoutSeconds: Long = 120): JSONObject {
        val marker = File(root, "marker.json")
        val source = "var MARKER = " + JSONObject.quote(marker.path) + ";\n" + body.trimIndent()
        val completed = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) {
                completed.countDown()
            }

            override fun onException(execution: ScriptExecution, error: Throwable) {
                failure.set(error)
                completed.countDown()
            }
        }
        val execution = AutoJs.instance.scriptEngineService.execute(
            StringScriptSource("xlsx-script-api", source),
            listener,
            ExecutionConfig(workingDirectory = root.absolutePath),
        )
        try {
            assertTrue("the script did not finish", completed.await(timeoutSeconds, TimeUnit.SECONDS))
            failure.get()?.let { throw AssertionError("the script failed", it) }
            assertTrue("the script wrote no result", marker.isFile)
            return JSONObject(marker.readText())
        } finally {
            execution.engine?.forceStop()
        }
    }

    private companion object {
        const val TAG = "XlsxScriptApi"
        const val BIG_ROWS = 2500
    }
}
