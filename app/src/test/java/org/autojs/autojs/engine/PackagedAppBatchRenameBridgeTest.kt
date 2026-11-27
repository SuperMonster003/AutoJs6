package org.autojs.autojs.engine

import org.autojs.autojs.runtime.api.modules.files.PackagedAppBatchRename
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * The `batch_rename` module of a packaged app for Node and Bun (docs/inrt-slim/ROADMAP.md P6.26, D55, Q222): the history
 * members answer the empty journal of AutoJs6 after its argument checks, the plugin members fail with
 * `PACKAGED_APP_UNAVAILABLE`, and a failed call carries `ERR_AUTOJS6_BATCH_RENAME_PACKAGED_APP_UNAVAILABLE`.
 *
 * zh-CN: 打包应用给 Node 与 Bun 的 `batch_rename` 模块 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q222): 历史成员在与 AutoJs6 相同的参数检查之后按空日志应答,
 * 插件成员以 `PACKAGED_APP_UNAVAILABLE` 失败, 调用本身失败时带 `ERR_AUTOJS6_BATCH_RENAME_PACKAGED_APP_UNAVAILABLE`.
 */
class PackagedAppBatchRenameBridgeTest {

    private val bridge = PackagedAppBatchRenameBridge()

    @After
    fun tearDown() = bridge.close()

    private fun call(method: String, vararg args: Any?): NodeBridgeResponse {
        var answer: NodeBridgeResponse? = null
        bridge.dispatch(NodeBridgeRequest("1", "batch_rename", method, JSONArray(args.toList()).toString(), 1000L)) { answer = it }
        return answer!!
    }

    private fun NodeBridgeResponse.string(key: String) = JSONObject(resultJson!!).getString(key)

    /** The `resolve` or `reject` message of the operation [method] started with [args]. */
    private fun answer(client: String, method: String, vararg args: Any?): JSONObject {
        val id = call("start", client, method, JSONArray(args.toList())).string("id")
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
        throw AssertionError("no answer for $method")
    }

    private fun JSONObject.rejected(code: String, message: String? = null) {
        assertEquals(toString(), "reject", getString("type"))
        assertEquals(code, getJSONObject("value").getString("code"))
        if (message != null) assertEquals(message, getJSONObject("value").getString("message"))
    }

    @Test
    fun historyMembersAnswerTheEmptyJournalOfAutoJs6() {
        val client = call("open").string("id")
        val batch = "b_" + "0123456789abcdef".repeat(2)
        answer(client, "history", null).let { assertEquals("resolve", it.getString("type")); assertEquals(0, it.getJSONArray("value").length()) }
        answer(client, "history", 3).let { assertEquals(0, it.getJSONArray("value").length()) }
        answer(client, "deleteHistory", batch).let { assertEquals("resolve", it.getString("type")); assertFalse(it.getBoolean("value")) }
        answer(client, "deleteHistory", JSONObject().put("batchId", batch)).let { assertFalse(it.getBoolean("value")) }
        answer(client, "clearHistory", null).let { assertEquals(0, it.getInt("value")) }
        answer(client, "clearHistory", JSONObject().put("source", "script")).let { assertEquals(0, it.getInt("value")) }
        answer(client, "undo", batch).rejected("UNDO_UNAVAILABLE")
    }

    @Test
    fun historyMembersCheckTheirArgumentsAsAutoJs6Does() {
        val client = call("open").string("id")
        answer(client, "history", -1).rejected("INVALID_OPTIONS")
        answer(client, "history", 1.5).rejected("INVALID_OPTIONS")
        answer(client, "deleteHistory", "not a batch").rejected("INVALID_OPTIONS")
        answer(client, "clearHistory", JSONObject().put("source", "nowhere")).rejected("INVALID_OPTIONS")
        answer(client, "clearHistory", "script").rejected("INVALID_OPTIONS")
        answer(client, "undo", "not a batch").rejected("UNDO_UNAVAILABLE")
    }

    @Test
    fun pluginMembersAreOnlyAvailableInAutoJs6() {
        val client = call("open").string("id")
        for (method in listOf("isAvailable", "plan", "preview", "apply", "presets", "importPresets")) {
            answer(client, method).rejected("PACKAGED_APP_UNAVAILABLE", "files.batchRename.$method: only available in AutoJs6, not in packaged applications.")
        }
        assertEquals("ERR_AUTOJS6_BATCH_RENAME_INVALID_OPTIONS", call("start", client, "rename", JSONArray()).error!!.code)
    }

    @Test
    fun failuresKeepTheCodesOfAutoJs6() {
        val failed = call("start", "no-such-client", "plan", JSONArray())
        assertFalse(failed.ok)
        assertEquals("ERR_AUTOJS6_BATCH_RENAME_INTERNAL", failed.error!!.code)
        assertEquals("ERR_AUTOJS6_BATCH_RENAME_INVALID_OPTIONS", call("open", 1).error!!.code)
        assertEquals(
            "PACKAGED_APP_UNAVAILABLE" to "files.batchRename: only available in AutoJs6, not in packaged applications.",
            PackagedAppBatchRenameBridge.errorOfBatchRename(PackagedAppBatchRename.failure(null)),
        )
    }

}
