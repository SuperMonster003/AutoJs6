package org.autojs.autojs.engine

import android.content.Context
import android.content.ContextWrapper
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import org.autojs.autojs.core.plugin.bun.BunHostCapabilityGrants as Grants
import org.autojs.autojs.core.plugin.xlsx.XlsxError
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.core.plugin.xlsx.XlsxScriptCapabilities
import org.autojs.autojs.engine.RuntimeOperationClients.Companion.json
import org.autojs.autojs.runtime.api.xlsx.XlsxSheetHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxWriterHandle
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * The Node / Bun xlsx bridge (3-Tally Sheet roadmap P1.4): the operations are Rhino's methods, the client actions declare no
 * capability while a `start` declares those of its Rhino method (Q23 (a): `files.write` for the writing methods, `ui` for the
 * viewer), Bun's xlsx.control answers every operation, and the arguments and results cross the bridge as JSON with
 * `{"$d": epochMillis}` dates.
 * zh-CN: Node / Bun 的 xlsx 桥接 (3-Tally Sheet 路线图 P1.4): 操作即 Rhino 的方法, 客户端动作不声明能力, `start` 声明其 Rhino 方法的能力 (Q23 (a): 写入
 * 方法另加 `files.write`, 查看器另加 `ui`), Bun 的 xlsx.control 覆盖全部操作, 参数与结果以 JSON 经过桥接, 日期为 `{"$d": 毫秒}`.
 */
class RuntimeXlsxBridgeTest {

    private fun start(operation: String, vararg args: Any?): String =
        JSONArray().put("client-1").put(operation).put(JSONArray().apply { args.forEach { put(it ?: JSONObject.NULL) } }).toString()

    private fun required(operation: String, vararg args: Any?): List<String> =
        NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.XLSX, "start", start(operation, *args))

    private val files = NodeBridgePermissionManifest.FILES
    private val write = NodeBridgePermissionManifest.FILES_WRITE
    private val ui = NodeBridgePermissionManifest.UI

    @Test
    fun theOperationsAreTheRhinoMethods() {
        assertEquals("xlsx", NodeBridgeModules.XLSX)
        // Every synchronous module method has its operation; the `Async` twins are the JS facade's. zh-CN: 每个同步模块方法都有对应操作; `Async` 形态属于 JS 门面.
        assertEquals(
            XlsxScriptCapabilities.MODULE_METHODS.toSet(),
            RuntimeXlsxBridge.MODULE_METHODS.keys.map(RuntimeXlsxBridge::scriptMethodOf).toSet(),
        )
        // The contract version 2 methods are carried too (3-Tally Sheet P11.2, D312). zh-CN: 契约版本 2 的方法同样承载 (3-Tally Sheet P11.2, D312).
        for (method in XlsxScriptCapabilities.VERSION_2_METHODS) {
            assertTrue(method, RuntimeXlsxBridge.OPERATIONS.any { RuntimeXlsxBridge.scriptMethodOf(it) == method })
        }
        assertEquals(3..4, RuntimeXlsxBridge.MODULE_METHODS.getValue("fill"))
        assertEquals(1..3, RuntimeXlsxBridge.MODULE_METHODS.getValue("renderImage"))
        assertEquals(RuntimeXlsxBridge.OPERATIONS.size, RuntimeXlsxBridge.OPERATIONS.toSet().size)
        assertEquals("xlsx.read", RuntimeXlsxBridge.scriptMethodOf("read"))
        assertEquals("Workbook.save", RuntimeXlsxBridge.scriptMethodOf("workbook.save"))
        assertEquals("Sheet.eachRow", RuntimeXlsxBridge.scriptMethodOf("sheet.eachRow"))
        assertEquals("Writer.close", RuntimeXlsxBridge.scriptMethodOf("writer.close"))
        // `close(options?)` carries `onProgress` of closeAsync (Q40 (a)). zh-CN: `close(options?)` 携带 closeAsync 的 `onProgress` (Q40 (a)).
        assertEquals(0..1, XlsxWriterHandle.METHODS.getValue("close"))
        assertEquals("SheetViewSession.update", RuntimeXlsxBridge.scriptMethodOf("view.update"))
        // Live getters are `<kind>.properties`; the internal `info` of a sheet stays inside. zh-CN: 实时属性走 `<kind>.properties`; 工作表内部的 `info` 不公开.
        for (operation in listOf("workbook.properties", "sheet.properties", "writer.properties", "sheet.eachRow", "view.close")) {
            assertTrue(operation, operation in RuntimeXlsxBridge.OPERATIONS)
        }
        for (internal in XlsxSheetHandle.INTERNAL_METHODS) assertFalse(internal, "sheet.$internal" in RuntimeXlsxBridge.OPERATIONS)
        assertFalse("readAsync" in RuntimeXlsxBridge.OPERATIONS)
        for (action in RuntimeOperationClients.STAGED_METHODS) assertTrue(action, NodeBridgeModules.supports(NodeBridgeModules.XLSX, action))
        assertFalse(NodeBridgeModules.supports(NodeBridgeModules.XLSX, "read"))
    }

    @Test
    fun theDispatcherRoutesStageToTheXlsxBridge() {
        // The method table and the dispatcher's branch are two declarations; on a device a dispatcher matching METHODS
        // answered `xlsx.stage` as unavailable for Node and Bun (Q41 (a)). Read the branch rather than trust the table.
        // zh-CN: 方法表与分派分支是两处声明; 设备上分派按 METHODS 匹配时, Node 与 Bun 的 `xlsx.stage` 被答复为不可用 (Q41 (a)). 读取分支本身, 不只信方法表.
        val relative = "src/main/java/org/autojs/autojs/engine/NodeBridgeProtocol.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val branch = Regex("""request\.module == NodeBridgeModules\.XLSX && request\.method in ([\w.]+)""").findAll(source).map { it.groupValues[1] }.toList()
        assertEquals(listOf("RuntimeOperationClients.STAGED_METHODS"), branch)
    }

    @Test
    fun aStartDeclaresTheCapabilitiesOfItsRhinoMethod() {
        assertEquals(listOf(files), required("read", "a.xlsx"))
        assertEquals(listOf(files), required("sniff", "a.csv"))
        assertEquals(listOf(files), required("open", "a.xlsx"))
        assertEquals(listOf(files, write), required("write", "out.xlsx", JSONArray()))
        assertEquals(listOf(files, write), required("createWriter", "out.csv"))
        assertEquals(listOf(files, write), required("workbook.save", "wb-1"))
        assertEquals(listOf(files), required("workbook.sheet", "wb-1", 0))
        assertEquals(listOf(files), required("workbook.properties", "wb-1"))
        assertEquals(listOf(files), required("sheet.eachRow", "sheet-1"))
        assertEquals(listOf(files, write), required("writer.addRows", "writer-1", JSONArray()))
        assertEquals(listOf(files, write), required("writer.properties", "writer-1"))
        assertEquals(listOf(files, ui), required("view", "a.xlsx"))
        assertEquals(listOf(files, ui), required("view.update", "view-1", JSONObject()))
        // Contract version 2: a render writes even without an output (B.10), charts on a workbook do not. zh-CN: 契约版本 2: 渲染即使不给输出也算写入 (B.10), 工作簿上的图表不算.
        assertEquals(listOf(files, write), required("fill", "t.xlsx", "out.xlsx", JSONObject()))
        assertEquals(listOf(files, write), required("renderImage", "a.xlsx"))
        assertEquals(listOf(files, write), required("sheet.renderImage", "sheet-1"))
        assertEquals(listOf(files), required("sheet.addChart", "sheet-1", JSONObject()))
        assertEquals(listOf(files), required("sheet.charts", "sheet-1"))
        assertEquals(listOf(files, write), required("writer.addChart", "writer-1", JSONObject()))
        // The same table as Rhino's declarations. zh-CN: 与 Rhino 的声明为同一张表.
        for (operation in RuntimeXlsxBridge.OPERATIONS) {
            val expected = XlsxScriptCapabilities.requiredFor(RuntimeXlsxBridge.scriptMethodOf(operation))
            assertTrue(operation, expected.isNotEmpty())
            assertEquals(operation, expected, required(operation))
        }
        // An unknown or broken request still declares files. zh-CN: 未知或损坏的请求仍声明 files.
        assertEquals(listOf(files), required("nothing"))
        assertEquals(listOf(files), NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.XLSX, "start", "{"))
        for (action in listOf("open", "stage", "poll", "cancel", "close")) {
            assertEquals(action, emptyList<String>(), NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.XLSX, action))
        }
    }

    @Test
    fun bunAnswersEveryOperationWithXlsxControl() {
        assertTrue(Grants.XLSX_CONTROL in Grants.PLUGIN_FAMILY)
        assertEquals("xlsx.control", Grants.XLSX_CONTROL)
        assertEquals(RuntimeOperationClients.STAGED_METHODS, BunAutomationBridge.methods[Grants.XLSX_CONTROL])
        assertEquals(listOf(Grants.XLSX_CONTROL), Grants.validatePackagedCapabilities(listOf(Grants.XLSX_CONTROL)))
        // xlsx.control widens no other grant: the flow tools check reads nodeCapabilities. zh-CN: xlsx.control 不扩大其他授权.
        assertEquals(emptyList<String>(), BunAutomationBridge.nodeCapabilities(listOf(Grants.XLSX_CONTROL)))
        assertEquals(listOf(files, write, ui), RuntimeXlsxBridge.BUN_PROVIDER_CAPABILITIES)
        val declared = RuntimeXlsxBridge.BUN_PROVIDER_CAPABILITIES + NodeBridgePermissionManifest.IMAGE
        for (operation in RuntimeXlsxBridge.OPERATIONS) {
            assertEquals(operation, emptyList<String>(), NodeBridgePermissionManifest.missingCapabilities(declared, required(operation)))
        }
    }

    @Test
    fun referencesMustBeTheIdsTheBridgeAnswered() {
        assertEquals("wb-1", RuntimeXlsxBridge.idOf(JsonPrimitive("wb-1"), "workbook"))
        invalid("'workbook' must be the id of an xlsx workbook reference") { RuntimeXlsxBridge.idOf(JsonPrimitive(" "), "workbook") }
        invalid("'sheet' must be the id of an xlsx sheet reference") { RuntimeXlsxBridge.idOf(null, "sheet") }
        invalid("'session' must be the id of an xlsx session reference") { RuntimeXlsxBridge.idOf(JsonPrimitive(3), "session") }
        RuntimeXlsxBridge.checkArity("xlsx.read", listOf("a.csv"), 1..2)
        invalid("xlsx.read needs at least 1 argument(s), got 0") { RuntimeXlsxBridge.checkArity("xlsx.read", emptyList(), 1..2) }
        invalid("xlsx.read takes at most 2 argument(s), got 3") { RuntimeXlsxBridge.checkArity("xlsx.read", listOf(1, 2, 3), 1..2) }
    }

    @Test
    fun rejectionsCarryTheDetailsOfRhinosXlsxError() {
        // D427 / Q228 (a): cause, sheet, ref and maxScale when known, as Rhino's XlsxError has them. zh-CN: 已知时带 cause, sheet, ref 与 maxScale.
        val limit = XlsxPluginException(XlsxError(XlsxErrorCodes.LIMIT_EXCEEDED, "too wide", maxScale = 0.36))
        assertEquals(linkedMapOf("code" to XlsxErrorCodes.LIMIT_EXCEEDED, "message" to "too wide", "maxScale" to 0.36), RuntimeXlsxBridge.rejection(limit))
        val formula = XlsxPluginException(XlsxError(XlsxErrorCodes.FORMULA_ERROR, "#DIV/0!", cause = "ArithmeticException", sheet = "Data", ref = "B2"))
        assertEquals(
            linkedMapOf("code" to XlsxErrorCodes.FORMULA_ERROR, "message" to "#DIV/0!", "cause" to "ArithmeticException", "sheet" to "Data", "ref" to "B2"),
            RuntimeXlsxBridge.rejection(formula),
        )
        assertEquals(setOf("code", "message"), RuntimeXlsxBridge.rejection(IllegalStateException("x")).keys)
        // The value crosses as JSON with maxScale a number. zh-CN: 该值以 JSON 传递, maxScale 为数字.
        assertEquals(0.36, JSONObject(RuntimeXlsxBridge.rejection(limit)).getDouble("maxScale"), 0.0)
    }

    @Test
    fun argumentsAndResultsCrossTheBridgeAsJson() {
        // Arguments: the plain values of the shared layer, `{"$d": n}` becomes a date (D31). zh-CN: 参数: 共享层的普通值, `{"$d": n}` 变为日期 (D31).
        val args = JSONArray("""["a.csv", null, { "header": true, "n": 3, "at": { "${'$'}d": 86400000 }, "rows": [[1, "x", null]] }]""")
        val values = RuntimeXlsxBridge.arguments((0 until args.length()).map { args.json(it) })
        assertEquals("a.csv", values[0])
        assertNull(values[1])
        val options = values[2] as Map<*, *>
        assertEquals(true, options["header"])
        assertEquals(3.0, options["n"])
        assertEquals(Date(86_400_000L), options["at"])
        assertEquals(listOf(listOf(1.0, "x", null)), options["rows"])
        // A map with more than the date key stays a map. zh-CN: 除日期键外还有其他键的对象仍是对象.
        assertEquals(mapOf(XlsxContract.FIELD_DATE to 1.0, "x" to 2.0), RuntimeXlsxBridge.arguments(listOf(j("""{ "${'$'}d": 1, "x": 2 }""")))[0])

        // Results: dates become `{"$d": n}` at any depth. zh-CN: 结果: 任意深度的日期都变为 `{"$d": n}`.
        val result = linkedMapOf("rows" to listOf(listOf("a", Date(5L), 2.5)), "dates" to arrayOf(Date(7L)), "count" to 1)
        assertEquals(
            JsonParser.parseString("""{ "rows": [["a", { "${'$'}d": 5 }, 2.5]], "dates": [{ "${'$'}d": 7 }], "count": 1 }"""),
            encoded(RuntimeXlsxBridge.encode(result)),
        )
        // A date survives the round trip through JSON. zh-CN: 日期经 JSON 往返后不变.
        val back = RuntimeXlsxBridge.arguments(listOf(Gson().toJsonTree(RuntimeXlsxBridge.encode(listOf(Date(1_234L))))))[0]
        assertEquals(listOf(Date(1_234L)), back)
    }

    @Test
    fun callsOnUnknownReferencesAreRefusedBeforeThePluginIsBound() {
        val bridge = RuntimeXlsxBridge(TestContext()) { null }
        try {
            val client = bridge.call("open").string("id")
            fun rejected(operation: String, vararg args: Any?): JSONObject {
                val answer = bridge.message(client, bridge.call("start", client, operation, JSONArray(args.toList())).string("id"))
                assertEquals(operation, "reject", answer.getString("type"))
                return answer.getJSONObject("value")
            }
            rejected("workbook.sheet", "wb-9", 0).let {
                assertEquals(XlsxErrorCodes.SESSION_CLOSED, it.getString("code"))
                assertTrue(it.getString("message"), it.getString("message").contains("the workbook is closed or belongs to another execution"))
            }
            rejected("writer.addRow", "writer-9", JSONArray()).let { assertEquals(XlsxErrorCodes.SESSION_CLOSED, it.getString("code")) }
            rejected("view.update", "view-9", JSONObject()).let {
                assertEquals(XlsxErrorCodes.SESSION_CLOSED, it.getString("code"))
                assertTrue(it.getString("message"), it.getString("message").contains("the viewer session is closed"))
            }
            rejected("sheet.cell", 3, 1, 1).let { assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, it.getString("code")) }
            rejected("read").let {
                assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, it.getString("code"))
                assertTrue(it.getString("message"), it.getString("message").contains("xlsx.read needs at least 1 argument(s), got 0"))
            }
            rejected("sniff", "a.csv", JSONObject().put("sheet", 1)).let { assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, it.getString("code")) }
            rejected("fill", "t.xlsx", "out.xlsx").let {
                assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, it.getString("code"))
                assertTrue(it.getString("message"), it.getString("message").contains("xlsx.fill needs at least 3 argument(s), got 2"))
            }
            rejected("renderImage").let { assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, it.getString("code")) }
            rejected("sheet.addChart", "sheet-9", JSONObject()).let { assertEquals(XlsxErrorCodes.SESSION_CLOSED, it.getString("code")) }
            rejected("writer.addChart", "writer-9", JSONObject()).let { assertEquals(XlsxErrorCodes.SESSION_CLOSED, it.getString("code")) }
            // Closing a viewer twice is fine, as in Rhino. zh-CN: 查看器可重复关闭, 同 Rhino.
            val closed = bridge.message(client, bridge.call("start", client, "view.close", JSONArray(listOf("view-9"))).string("id"))
            assertEquals("resolve", closed.getString("type"))
            assertTrue(closed.isNull("value"))
            assertTrue(bridge.call("close", client).resultJson.toBoolean())
        } finally {
            bridge.close()
        }
    }

    private fun RuntimeXlsxBridge.call(method: String, vararg args: Any?): NodeBridgeResponse {
        var answer: NodeBridgeResponse? = null
        dispatch(NodeBridgeRequest("1", NodeBridgeModules.XLSX, method, JSONArray(args.toList()).toString(), 1000L)) { answer = it }
        return answer!!
    }

    private fun NodeBridgeResponse.string(key: String) = JSONObject(resultJson!!).getString(key)

    /** Polls until [id] delivered a whole message. zh-CN: 轮询直到 [id] 交付一条完整消息. */
    private fun RuntimeXlsxBridge.message(client: String, id: String): JSONObject {
        val bytes = java.io.ByteArrayOutputStream()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            val answered = JSONArray(call("poll", client, JSONArray(listOf(id))).resultJson!!)
            if (answered.length() == 0) Thread.sleep(5)
            for (index in 0 until answered.length()) {
                val part = answered.getJSONObject(index)
                bytes.write(Base64.getDecoder().decode(part.getString("data")))
                if (part.getBoolean("last")) return JSONObject(bytes.toString(Charsets.UTF_8))
            }
        }
        throw AssertionError("no message for $id")
    }

    private fun encoded(value: Any?): JsonElement = JsonParser.parseString(NodeBridgeJson.valueToJson(JSONObject.wrap(value)))

    private fun j(json: String): JsonElement = JsonParser.parseString(json)

    private fun invalid(expected: String, block: () -> Unit) {
        try {
            block()
        } catch (e: XlsxPluginException) {
            assertEquals(e.error.message, XlsxErrorCodes.INVALID_ARGUMENT, e.error.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return
        }
        fail("expected INVALID_ARGUMENT containing '$expected'")
    }

    private class TestContext : ContextWrapper(null) {

        override fun getApplicationContext(): Context = this
    }
}
