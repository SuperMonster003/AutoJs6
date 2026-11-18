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
import org.autojs.autojs.runtime.api.pdf.PdfScriptValues
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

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
        // Every Rhino method has its operation; `PdfViewSession.on` stays in the JS runtime, fed by the view events.
        // The methods of contract version 2 (3-Paper PDF P6.9) reach the bridge with roadmap P6.10, which drops this exclusion.
        // zh-CN: 每个 Rhino 方法都有对应操作; `PdfViewSession.on` 留在 JS 运行时, 由查看器事件驱动.
        // 契约版本 2 的方法 (3-Paper PDF P6.9) 随路线图 P6.10 进入桥接, 届时去掉这项排除.
        val pendingBridge = PdfScriptCapabilities.VERSION_2_METHODS.flatMap { listOf("${PdfScriptCapabilities.MODULE}.$it", "${PdfScriptCapabilities.DOCUMENT}.$it") }
        assertEquals(
            PdfScriptCapabilities.ALL_METHODS.toSet() - "${PdfScriptCapabilities.VIEW_SESSION}.on" - pendingBridge.toSet(),
            RuntimePdfBridge.OPERATIONS.map(RuntimePdfBridge::scriptMethodOf).toSet(),
        )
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
        for (operation in RuntimePdfBridge.OPERATIONS) {
            assertEquals(operation, emptyList<String>(), NodeBridgePermissionManifest.missingCapabilities(declared, required(operation)))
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
        for ((operation, args) in listOf("text" to arrayOf<Any?>("a.pdf", JSONObject().put("ocr", true)), "document.text" to arrayOf<Any?>("doc-1", JSONObject().put("ocr", "always")))) {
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
        val result = PdfScriptValues.result("/sdcard/Documents/3-Paper PDF/a-merge.pdf", org.autojs.autojs.runtime.api.pdf.PdfAnswer.of(mapOf(PdfContract.KEY_PAGE_COUNT to 3)))
        assertSame(result, RuntimePdfBridge.plain(result))
        assertEquals(JsonParser.parseString("""{ "path": "/sdcard/Documents/3-Paper PDF/a-merge.pdf", "pageCount": 3 }"""), encode(result).asJsonObject.apply { remove("sizeBytes"); remove("warnings") })
        assertEquals(JsonParser.parseString("""[{ "title": "One", "page": 1 }]"""), encode(listOf(mapOf("title" to "One", "page" to 1))))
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

    private class TestContext : ContextWrapper(null) {

        override fun getApplicationContext(): Context = this
    }
}
