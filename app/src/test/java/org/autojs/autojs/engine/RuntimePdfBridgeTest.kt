package org.autojs.autojs.engine

import android.content.Context
import android.content.ContextWrapper
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import org.autojs.autojs.core.plugin.bun.BunHostCapabilityGrants as Grants
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.core.plugin.pdf.PdfScriptCapabilities
import org.autojs.autojs.engine.RuntimeOperationClients.Companion.json
import org.autojs.autojs.runtime.api.pdf.PdfMethods
import org.autojs.autojs.runtime.api.pdf.PdfOutline
import org.autojs.autojs.runtime.api.pdf.PdfScriptValues
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.autojs.autojs.core.plugin.pdf.PdfPeer
import org.autojs.autojs.runtime.api.pdf.PdfAnswer
import org.autojs.autojs.runtime.api.pdf.PdfProgressSink
import org.autojs.autojs.runtime.api.pdf.PdfRequest
import org.autojs.autojs.runtime.api.pdf.PdfRunner
import org.autojs.plugin.pdf.api.PdfOps
import org.autojs.plugin.pdf.api.PdfWarningCodes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The Node / Bun pdf bridge (3-Paper PDF roadmap P1.5, D13; board Q26 / Q27): the operations are Rhino's methods, the
 * client actions declare no capability while a `start` declares those of its Rhino method, Bun's pdf.control answers every
 * operation but OCR, and the arguments and results cross the bridge as JSON.
 * zh-CN: Node / Bun 的 pdf 桥接 (3-Paper PDF 路线图 P1.5, D13; 看板 Q26 / Q27): 操作即 Rhino 的方法, 客户端动作不声明能力, `start` 声明其 Rhino 方法的能力,
 * Bun 的 pdf.control 覆盖除 OCR 外的全部操作, 参数与结果以 JSON 经过桥接.
 */
class RuntimePdfBridgeTest {

    private fun start(operation: String, vararg args: Any?): String =
        JSONArray().put("client-1").put(operation).put(JSONArray().apply { args.forEach { put(it ?: JSONObject.NULL) } }).toString()

    private fun required(operation: String, vararg args: Any?): List<String> =
        NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.PDF, "start", start(operation, *args))

    private val files = NodeBridgePermissionManifest.FILES
    private val write = NodeBridgePermissionManifest.FILES_WRITE
    private val ui = NodeBridgePermissionManifest.UI
    private val ocr = NodeBridgePermissionManifest.OCR

    @Test
    fun theOperationsAreTheRhinoMethods() {
        assertEquals("pdf", NodeBridgeModules.PDF)
        // Every Rhino method has its operation, the methods of contract version 2 included (P6.10); `PdfViewSession.on` stays
        // in the JS runtime, fed by the view events.
        // zh-CN: 每个 Rhino 方法都有对应操作, 包括契约版本 2 的方法 (P6.10); `PdfViewSession.on` 留在 JS 运行时, 由查看器事件驱动.
        assertEquals(
            PdfScriptCapabilities.ALL_METHODS.toSet() - "${PdfScriptCapabilities.VIEW_SESSION}.on",
            RuntimePdfBridge.OPERATIONS.map(RuntimePdfBridge::scriptMethodOf).toSet(),
        )
        for (name in PdfScriptCapabilities.VERSION_2_METHODS) {
            assertTrue(name, name in RuntimePdfBridge.OPERATIONS)
            assertTrue(name, "document.$name" in RuntimePdfBridge.OPERATIONS)
        }
        assertEquals(RuntimePdfBridge.OPERATIONS.size, RuntimePdfBridge.OPERATIONS.toSet().size)
        assertEquals("pdf.text", RuntimePdfBridge.scriptMethodOf("text"))
        assertEquals("PdfDocument.save", RuntimePdfBridge.scriptMethodOf("document.save"))
        assertEquals("PdfViewSession.goTo", RuntimePdfBridge.scriptMethodOf("view.goTo"))
        for (action in RuntimeOperationClients.METHODS) assertTrue(action, NodeBridgeModules.supports(NodeBridgeModules.PDF, action))
        assertFalse(NodeBridgeModules.supports(NodeBridgeModules.PDF, "info"))
    }

    @Test
    fun theTableMethodsAreThoseOfTheSharedTableAndTheEnginesKeepTheirOwn() {
        val service = PdfService(TestContext(), resolve = { it })
        try {
            val methods = PdfMethods(service)
            // A method of the table answers a call or refuses its arguments; any other name is not in the table.
            // zh-CN: 表内方法返回调用或拒绝其参数; 其他名称不在表内.
            fun inTable(name: String): Boolean = try {
                methods.module(name, listOf(JsonPrimitive("a.pdf"))) != null
            } catch (e: PdfPluginException) {
                assertEquals(e.error.message, PdfErrorCodes.INVALID_ARGUMENT, e.code)
                true
            }
            for (name in RuntimePdfBridge.TABLE_METHODS) assertTrue(name, inTable(name))
            for (name in listOf("render", "open", "view", "isAvailable")) assertFalse(name, inTable(name))
        } finally {
            service.close()
        }
    }

    @Test
    fun aStartDeclaresTheCapabilitiesOfItsRhinoMethod() {
        assertEquals(listOf(files), required("info", "/sdcard/a.pdf"))
        assertEquals(listOf(files), required("open", "/sdcard/a.pdf"))
        assertEquals(listOf(files), required("isAvailable"))
        assertEquals(listOf(files, write), required("merge", JSONArray().put("a.pdf").put("b.pdf")))
        assertEquals(listOf(files, write), required("document.save", "doc-1", "out.pdf"))
        assertEquals(listOf(files, ui), required("view", "/sdcard/a.pdf"))
        assertEquals(listOf(files, ui), required("view.goTo", "session-1", 3))
        assertEquals(listOf(files, ui), required("view.close", "session-1"))
        assertEquals(listOf(files), required("document.close", "doc-1"))
        // OCR: true and 'always' may recognize pages, false and absent do not (D19). zh-CN: true 与 'always' 可能识别, false 与缺失不会 (D19).
        assertEquals(listOf(files, ocr), required("text", "a.pdf", JSONObject().put("ocr", true)))
        assertEquals(listOf(files, ocr), required("text", "a.pdf", JSONObject().put("ocr", "always")))
        assertEquals(listOf(files), required("text", "a.pdf", JSONObject().put("ocr", false)))
        assertEquals(listOf(files), required("text", "a.pdf", "1-3"))
        assertEquals(listOf(files, ocr), required("document.text", "doc-1", JSONObject().put("ocr", true)))
        // render writes a file unless it answers Base64 (Q27). zh-CN: render 除非返回 Base64, 否则写文件 (Q27).
        assertEquals(listOf(files, write), required("render", "a.pdf", 1))
        assertEquals(listOf(files, write), required("render", "a.pdf", 1, JSONObject().put("output", "p1.png")))
        assertEquals(listOf(files), required("render", "a.pdf", 1, JSONObject().put("encoding", "base64")))
        assertEquals(listOf(files, write), required("document.render", "doc-1", 2))
        assertEquals(listOf(files), required("document.render", "doc-1", 2, JSONObject().put("encoding", "base64")))
        // Contract version 2 (P6.10): forms reads, the others write, makeSearchable always recognizes pages (D63).
        // zh-CN: 契约版本 2 (P6.10): forms 只读, 其余写出, makeSearchable 总是识别页面 (D63).
        assertEquals(listOf(files), required("forms", "a.pdf"))
        assertEquals(listOf(files), required("document.forms", "doc-1"))
        assertEquals(listOf(files, write), required("fillForm", "a.pdf", JSONObject().put("name", "x")))
        assertEquals(listOf(files, write), required("stamp", "a.pdf", JSONObject().put("pageNumbers", JSONObject().put("start", 5))))
        assertEquals(listOf(files, write), required("document.compress", "doc-1"))
        assertEquals(listOf(files, write, ocr), required("makeSearchable", "a.pdf"))
        assertEquals(listOf(files, write, ocr), required("document.makeSearchable", "doc-1", "o.pdf", JSONObject().put("ocrDpi", 200)))
        // The same table as Rhino's declarations. zh-CN: 与 Rhino 的声明为同一张表.
        for (operation in RuntimePdfBridge.OPERATIONS.filter { it != "render" && it != "document.render" }) {
            assertEquals(operation, PdfScriptCapabilities.requiredFor(RuntimePdfBridge.scriptMethodOf(operation)), required(operation))
        }
        // An unknown or broken request still declares files. zh-CN: 未知或损坏的请求仍声明 files.
        assertEquals(listOf(files), required("nothing"))
        assertEquals(listOf(files), NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.PDF, "start", "{"))
        for (action in listOf("open", "poll", "cancel", "close")) {
            assertEquals(action, emptyList<String>(), NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.PDF, action))
        }
    }

    @Test
    fun bunAnswersEveryOperationButOcrWithPdfControl() {
        assertTrue(Grants.PDF_CONTROL in Grants.PLUGIN_FAMILY)
        assertEquals("pdf.control", Grants.PDF_CONTROL)
        assertEquals(RuntimeOperationClients.METHODS, BunAutomationBridge.methods[Grants.PDF_CONTROL])
        assertEquals(listOf(Grants.PDF_CONTROL), Grants.validatePackagedCapabilities(listOf(Grants.PDF_CONTROL)))
        // pdf.control widens no other grant: the flow tools check reads nodeCapabilities. zh-CN: pdf.control 不扩大其他授权: flow 工具检查读取 nodeCapabilities.
        assertEquals(emptyList<String>(), BunAutomationBridge.nodeCapabilities(listOf(Grants.PDF_CONTROL)))
        assertEquals(PdfScriptCapabilities.ALL_CAPABILITIES - ocr, RuntimePdfBridge.BUN_PROVIDER_CAPABILITIES)
        // The provider declares enough for every operation but OCR, which needs ocr.control. zh-CN: provider 的声明足够除 OCR 外的全部操作, OCR 需要 ocr.control.
        val declared = RuntimePdfBridge.BUN_PROVIDER_CAPABILITIES + NodeBridgePermissionManifest.IMAGE
        val recognizing = PdfScriptCapabilities.OCR_METHODS.flatMap { listOf(it, "document.$it") }
        assertEquals(listOf("makeSearchable", "document.makeSearchable"), recognizing)
        for (operation in RuntimePdfBridge.OPERATIONS - recognizing.toSet()) {
            assertEquals(operation, emptyList<String>(), NodeBridgePermissionManifest.missingCapabilities(declared, required(operation)))
        }
        for (operation in recognizing) {
            assertEquals(operation, listOf(ocr), NodeBridgePermissionManifest.missingCapabilities(declared, required(operation)))
        }
        val ocrText = required("text", "a.pdf", JSONObject().put("ocr", true))
        assertEquals(listOf(ocr), NodeBridgePermissionManifest.missingCapabilities(declared, ocrText))
        assertEquals(emptyList<String>(), NodeBridgePermissionManifest.missingCapabilities(declared + BunAutomationBridge.nodeCapabilities(listOf(Grants.OCR_CONTROL)), ocrText))

        val base = listOf(Grants.PDF_CONTROL)
        fun check(grants: List<String>, operation: String, vararg args: Any?) = BunAutomationBridge.checkPdf(grants, JSONArray(start(operation, *args)))
        check(base, "info", "a.pdf")
        check(base, "text", "a.pdf", JSONObject().put("ocr", false))
        check(base, "render", "a.pdf", 1)
        check(base, "view", "a.pdf")
        check(base, "compress", "a.pdf")
        check(base, "document.forms", "doc-1")
        val ocrCalls = listOf(
            "text" to arrayOf<Any?>("a.pdf", JSONObject().put("ocr", true)),
            "document.text" to arrayOf<Any?>("doc-1", JSONObject().put("ocr", "always")),
            "makeSearchable" to arrayOf<Any?>("a.pdf"),
            "document.makeSearchable" to arrayOf<Any?>("doc-1", null, JSONObject().put("force", true)),
        )
        for ((operation, args) in ocrCalls) {
            val refused = assertThrows(SecurityException::class.java) { check(base, operation, *args) }
            assertEquals("Recognizing PDF pages with OCR requires the ocr.control grant", refused.message)
            check(base + Grants.OCR_CONTROL, operation, *args)
        }
    }

    @Test
    fun renderAnswersAPathByDefaultOrBase64() {
        val (render, target) = RuntimePdfBridge.renderOptions(j("2"), j("""{ "dpi": 150 }"""))
        assertEquals(2, render.page)
        assertEquals(PdfContract.FORMAT_PNG, render.request[PdfContract.KEY_FORMAT])
        assertNull(target.output)
        assertFalse(target.base64)
        assertEquals("out/p2.png", RuntimePdfBridge.renderOptions(j("2"), j("""{ "output": "out/p2.png" }""")).second.output)
        assertTrue(RuntimePdfBridge.renderOptions(j("2"), j("""{ "encoding": "base64", "password": "pw" }""")).second.base64)
        assertEquals("pw", RuntimePdfBridge.renderOptions(j("2"), j("""{ "encoding": "base64", "password": "pw" }""")).first.password)
        invalid("'options.encoding' must be 'base64'") { RuntimePdfBridge.renderOptions(j("1"), j("""{ "encoding": "hex" }""")) }
        invalid("'options.output' and encoding: 'base64' exclude each other") {
            RuntimePdfBridge.renderOptions(j("1"), j("""{ "encoding": "base64", "output": "p.png" }"""))
        }
        invalid("URIs are not accepted") { RuntimePdfBridge.renderOptions(j("1"), j("""{ "output": "content://x/1" }""")) }
        invalid("unknown option 'options.format'") { RuntimePdfBridge.renderOptions(j("1"), j("""{ "format": "jpg" }""")) }
        assertEquals(".pdf-render", RuntimePdfBridge.RENDER_DIRECTORY)
        assertEquals(16L * 1024 * 1024, RuntimePdfBridge.MAX_BASE64_BYTES)
    }

    @Test
    fun documentAndSessionIdsMustBeTheIdsOpenAndViewAnswered() {
        assertEquals("doc-1", RuntimePdfBridge.idOf(JsonPrimitive("doc-1"), "document"))
        invalid("'document' must be the id answered by open") { RuntimePdfBridge.idOf(JsonPrimitive(" "), "document") }
        invalid("'document' must be the id answered by open") { RuntimePdfBridge.idOf(null, "document") }
        invalid("'session' must be the id answered by view") { RuntimePdfBridge.idOf(JsonPrimitive(3), "session") }
    }

    @Test
    fun newContractOptionsCrossTheBridgeLikeRhinoOptions() {
        // Node / Bun send the options object as JSON; the shared table checks javaScript and the displayNames of merge (Q81 (B)).
        // zh-CN: Node / Bun 以 JSON 发送选项对象; 共用表检查 javaScript 与 merge 的 displayNames (Q81 (B)).
        val service = PdfService(TestContext(), resolve = { it })
        try {
            val methods = PdfMethods(service)
            fun call(name: String, json: String) = JSONArray(json).let { args -> methods.module(name, (0 until args.length()).map { args.json(it) }) }
            assertTrue(call("fromHtml", """["<p>hi</p>", null, { "javaScript": false, "timeout": 5000 }]""") != null)
            invalid("'options.javaScript' must be a boolean") { call("fromHtml", """["<p>hi</p>", { "javaScript": "false" }]""") }
            assertTrue(call("merge", """[["a.pdf", "b.pdf"], { "outline": "merge" }]""") != null)
            assertTrue(call("merge", """[["a.pdf", "b.pdf"], { "displayNames": ["A", null] }]""") != null)
            invalid("'options.displayNames' must be an array with one name (or null) per input") { call("merge", """[["a.pdf", "b.pdf"], { "displayNames": ["A"] }]""") }
        } finally {
            service.close()
        }
    }

    @Test
    fun argumentsAndResultsCrossTheBridgeAsJson() {
        // Arguments: JSON values become Gson elements, null stays null. zh-CN: 参数: JSON 值变为 Gson 元素, null 仍为 null.
        val args = JSONArray("""["a.pdf", null, { "ocr": "always", "pages": [1, 2] }, 3]""")
        val values = (0 until args.length()).map { args.json(it) }
        assertEquals("a.pdf", values[0]!!.asString)
        assertNull(values[1])
        assertEquals("always", values[2]!!.asJsonObject["ocr"].asString)
        assertEquals(listOf(1, 2), values[2]!!.asJsonObject["pages"].asJsonArray.map { it.asInt })
        assertEquals(3, values[3]!!.asInt)

        // Results: text is { texts, pages, sources } (Q22), other values pass through. zh-CN: 结果: text 为 { texts, pages, sources } (Q22), 其他值原样传递.
        val texts = PdfTexts().apply { add(1, "one"); add(2, ""); replace(2, "scanned") }
        assertEquals(
            JsonParser.parseString("""{ "texts": ["one", "scanned"], "pages": [1, 2], "sources": ["text", "ocr"] }"""),
            encode(RuntimePdfBridge.plain(texts)),
        )
        // outline is { items, truncated } (Q280); the facades turn it back into the array with a hidden truncated.
        // zh-CN: outline 为 { items, truncated } (Q280); 门面再还原为带隐藏 truncated 的数组.
        val items = listOf(mapOf("title" to "One", "page" to 1, "level" to 0, "children" to emptyList<Any>()))
        assertEquals(
            JsonParser.parseString("""{ "items": [{ "title": "One", "page": 1, "level": 0, "children": [] }], "truncated": true }"""),
            encode(RuntimePdfBridge.plain(PdfOutline(items, truncated = true))),
        )
        assertEquals(
            JsonParser.parseString("""{ "items": [{ "title": "One", "page": 1, "level": 0, "children": [] }], "truncated": false }"""),
            encode(RuntimePdfBridge.plain(PdfOutline(items, truncated = false))),
        )
        assertEquals(JsonParser.parseString("""{ "items": [], "truncated": false }"""), encode(RuntimePdfBridge.plain(PdfOutline(emptyList(), false))))
        val result = PdfScriptValues.result("/sdcard/Documents/3-Paper PDF/a-merge.pdf", PdfAnswer.of(mapOf(PdfContract.KEY_PAGE_COUNT to 3)))
        assertSame(result, RuntimePdfBridge.plain(result))
        assertEquals(JsonParser.parseString("""{ "path": "/sdcard/Documents/3-Paper PDF/a-merge.pdf", "pageCount": 3 }"""), encode(result).asJsonObject.apply { remove("sizeBytes"); remove("warnings"); remove("warningCodes") })
        // Q302: codes travel to Node.js and Bun with null for a warning without code. zh-CN: 代码传给 Node.js 与 Bun, 没有代码的警告为 null.
        val warned = PdfScriptValues.result(
            "/sdcard/a.pdf",
            PdfAnswer.of(mapOf(PdfContract.KEY_WARNINGS to arrayOf("copied", "newer"), PdfContract.KEY_WARNING_CODES to arrayOf(PdfWarningCodes.NOT_ENCRYPTED, ""))),
        )
        assertEquals(JsonParser.parseString("""{ "warnings": ["copied", "newer"], "warningCodes": ["NOT_ENCRYPTED", null] }"""), encode(RuntimePdfBridge.plain(warned)).asJsonObject.apply { listOf("path", "pageCount", "sizeBytes").forEach(::remove) })
        assertEquals(JsonParser.parseString("""[{ "title": "One", "page": 1 }]"""), encode(listOf(mapOf("title" to "One", "page" to 1))))
    }

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theNewMethodsCrossTheBridgeWithTheProgressCancelAndVersionGateOfRhino() {
        // Contract version 2 through open / start / poll / cancel (P6.10), over the shared table Rhino calls, with a fake plugin.
        // zh-CN: 契约版本 2 经 open / start / poll / cancel (P6.10), 走 Rhino 调用的同一张表, 以假插件代替 IPdfPlugin.run.
        val root = folder.newFolder("work")
        val cache = folder.newFolder("cache")
        val runner = FakeRunner(PdfPeer(PdfContract.CONTRACT_VERSION_2, emptySet()))
        val bridge = RuntimePdfBridge(TestContext(cache), { File(root, it) }, runner)
        try {
            val client = bridge.open()
            // Progress reaches the script as Rhino's onProgress does, then the result with the nested images of compress.
            // zh-CN: 进度与 Rhino 的 onProgress 相同, 随后是带嵌套 images 的 compress 结果.
            runner.progress = mapOf("opId" to 0, "percent" to 40, "stage" to "verifying", "current" to 2, "total" to 5)
            runner.answers[PdfOps.COMPRESS] = mapOf(
                PdfContract.KEY_PAGE_COUNT to 3,
                PdfContract.KEY_SIZE_BYTES to 900L,
                PdfContract.KEY_SOURCE_BYTES to 4_000L,
                PdfContract.KEY_IMAGES_TOTAL to 5,
                PdfContract.KEY_IMAGES_RECOMPRESSED to 3,
                PdfContract.KEY_IMAGES_SKIPPED to 2,
                PdfContract.KEY_OBJECT_STREAMS to true,
            )
            val compress = bridge.start(client, "compress", "a.pdf", "o.pdf")
            val (progress, done) = bridge.messages(client, compress, 2)
            assertEquals("progress", progress.getString("type"))
            assertEquals(encode(runner.progress), JsonParser.parseString(progress.getJSONObject("value").toString()))
            assertEquals("resolve", done.getString("type"))
            val result = JsonParser.parseString(done.getJSONObject("value").toString()).asJsonObject
            assertEquals(File(root, "o.pdf").path, result["path"].asString)
            assertEquals(3, result["pageCount"].asInt)
            assertEquals(4000, result["sourceBytes"].asInt)
            assertEquals(JsonParser.parseString("""{ "total": 5, "recompressed": 3, "skipped": 2 }"""), result["images"])
            assertTrue(result["objectStreams"].asBoolean)
            assertEquals(PdfOps.COMPRESS, runner.ops.last())

            // Cancel ends the plugin call and deletes the payload, and no answer follows, as Rhino's cancel().
            // zh-CN: 取消结束插件调用并删除 payload, 之后不再有结果, 同 Rhino 的 cancel().
            runner.progress = null
            runner.hold = CompletableDeferred()
            val entered = CompletableDeferred<Unit>().also { runner.entered = it }
            val setInfo = bridge.start(client, "setInfo", "a.pdf", "o2.pdf", JSONObject().put("title", "t"))
            runBlocking { withTimeout(5_000) { entered.await() } }
            val payload = runner.payloads.last()
            assertTrue(payload.exists())
            assertEquals("true", bridge.call("cancel", client, setInfo).resultJson)
            await("the payload is deleted") { !payload.exists() }
            await("the plugin call is cancelled") { runner.cancelled.get() }
            assertEquals(0, JSONArray(bridge.call("poll", client, JSONArray(listOf(setInfo))).resultJson!!).length())
        } finally {
            bridge.close()
        }

        // A plugin that negotiated version 1 refuses each new method before anything starts (D58), as in Rhino.
        // zh-CN: 协商为版本 1 的插件在启动任何操作之前拒绝每个新方法 (D58), 同 Rhino.
        val old = FakeRunner(PdfPeer.BASELINE)
        val oldBridge = RuntimePdfBridge(TestContext(cache), { File(root, it) }, old)
        try {
            val client = oldBridge.open()
            val calls = listOf(
                "watermark" to arrayOf<Any?>("a.pdf", "o.pdf", JSONObject().put("text", "W")),
                "compress" to arrayOf<Any?>("a.pdf", "o.pdf"),
                "setOutline" to arrayOf<Any?>("a.pdf", "o.pdf", JSONArray()),
            )
            for ((name, args) in calls) {
                val answer = oldBridge.messages(client, oldBridge.start(client, name, *args), 1).single()
                assertEquals(name, "reject", answer.getString("type"))
                val error = answer.getJSONObject("value")
                assertEquals(name, PdfErrorCodes.UNSUPPORTED, error.getString("code"))
                assertTrue(error.getString("message"), error.getString("message").startsWith("Requires 3-Paper PDF 1.1.0 or later ("))
            }
            assertEquals(0, old.started)
            assertEquals(emptyList<File>(), old.payloads.filter { it.exists() })
        } finally {
            oldBridge.close()
        }
    }

    private fun RuntimePdfBridge.call(method: String, vararg args: Any?): NodeBridgeResponse {
        var answer: NodeBridgeResponse? = null
        dispatch(NodeBridgeRequest("1", NodeBridgeModules.PDF, method, JSONArray(args.toList()).toString(), 1000L)) { answer = it }
        return answer!!.also { assertNull(it.error?.message, it.error) }
    }

    private fun RuntimePdfBridge.open(): String = JSONObject(call("open").resultJson!!).getString("id")

    private fun RuntimePdfBridge.start(client: String, operation: String, vararg args: Any?): String =
        JSONObject(call("start", client, operation, JSONArray(args.map { it ?: JSONObject.NULL })).resultJson!!).getString("id")

    /** Polls until [id] delivered [count] whole events. zh-CN: 轮询直到 [id] 送达 [count] 个完整事件. */
    private fun RuntimePdfBridge.messages(client: String, id: String, count: Int): List<JSONObject> {
        val messages = ArrayList<JSONObject>()
        val bytes = java.io.ByteArrayOutputStream()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (messages.size < count) {
            if (System.nanoTime() > deadline) throw AssertionError("$id delivered ${messages.size} of $count events")
            val parts = JSONArray(call("poll", client, JSONArray(listOf(id))).resultJson!!)
            if (parts.length() == 0) Thread.sleep(5)
            for (index in 0 until parts.length()) {
                val part = parts.getJSONObject(index)
                bytes.write(Base64.getDecoder().decode(part.getString("data")))
                if (part.getBoolean("last")) {
                    messages += JSONObject(bytes.toString(Charsets.UTF_8))
                    bytes.reset()
                }
            }
        }
        return messages
    }

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            if (System.nanoTime() > deadline) throw AssertionError(what)
            Thread.sleep(5)
        }
    }

    /**
     * Answers each `run` with [answers] after the version gate of `PdfRuns.launch` for [peer] (nothing starts for a refused
     * operation); [hold] keeps a call running until it is cancelled.
     * zh-CN: 先按 [peer] 走 `PdfRuns.launch` 的版本门 (被拒绝的操作不启动), 再以 [answers] 应答每次 `run`; [hold] 让调用一直运行到被取消.
     */
    private class FakeRunner(private val peer: PdfPeer) : PdfRunner {
        val ops = CopyOnWriteArrayList<String>()
        val payloads = CopyOnWriteArrayList<File>()
        val answers = HashMap<String, Map<String, Any?>>()
        val cancelled = AtomicBoolean(false)
        @Volatile var started = 0
        @Volatile var progress: Map<String, Any?>? = null
        @Volatile var hold: CompletableDeferred<Unit>? = null
        @Volatile var entered: CompletableDeferred<Unit>? = null

        override suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): PdfAnswer = answer(op, progress)

        override suspend fun runPayload(
            op: String,
            source: File,
            payload: File,
            images: List<File>,
            font: File?,
            output: File,
            request: PdfRequest,
            progress: PdfProgressSink?,
        ): PdfAnswer {
            payloads += payload
            return answer(op, progress)
        }

        private suspend fun answer(op: String, sink: PdfProgressSink?): PdfAnswer {
            peer.requireSupported(op, PdfPeer::defaultUpgradeHint)
            started += 1
            ops += op
            progress?.let { sink?.onProgress(it) }
            entered?.complete(Unit)
            try {
                hold?.await()
            } catch (e: CancellationException) {
                cancelled.set(true)
                throw e
            }
            return PdfAnswer.of(answers[op] ?: mapOf(PdfContract.KEY_PAGE_COUNT to 1, PdfContract.KEY_SIZE_BYTES to 1L))
        }
    }

    private fun encode(value: Any?): JsonElement = JsonParser.parseString(NodeBridgeJson.valueToJson(JSONObject.wrap(value)))

    private fun j(json: String): JsonElement = JsonParser.parseString(json)

    private fun invalid(expected: String, block: () -> Unit) {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, PdfErrorCodes.INVALID_ARGUMENT, e.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return
        }
        fail("expected INVALID_ARGUMENT containing '$expected'")
    }

    private class TestContext(private val cache: File? = null) : ContextWrapper(null) {

        override fun getApplicationContext(): Context = this

        override fun getCacheDir(): File = cache ?: throw IllegalStateException("no cache directory")
    }
}
