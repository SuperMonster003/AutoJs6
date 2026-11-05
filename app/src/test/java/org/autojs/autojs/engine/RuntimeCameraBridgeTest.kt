package org.autojs.autojs.engine

import android.content.ContextWrapper
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * The host side of `camera` for Node and Bun (3-Prism Camera roadmap P1.5, Q21 (a)): bridge arguments become the value tree
 * of the Rhino options, a frame pull and the session operations name a session of this execution only, and the methods
 * are those of the operation clients plus `frame`. The plugin is not involved; device runs cover the sessions themselves.
 *
 * zh-CN: Node 与 Bun 的 `camera` 宿主侧 (3-Prism Camera 路线图 P1.5, Q21 (a)): 桥接参数转为 Rhino 选项的值树, 拉取帧与会话操作只能指代本次执行的会话, 方法为
 * 操作客户端的方法加 `frame`. 不涉及插件; 会话本身由真机运行覆盖.
 */
class RuntimeCameraBridgeTest {

    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext() = this
    }

    private fun bridge() = RuntimeCameraBridge(context, { null }, { "/sdcard/Scripts/camera.js" }) { _, _ -> JSONObject() }

    private fun RuntimeCameraBridge.call(method: String, vararg args: Any?): NodeBridgeResponse {
        var answer: NodeBridgeResponse? = null
        route(NodeBridgeRequest("1", "camera", method, JSONArray(args.toList()).toString(), 1000L)) { answer = it }
        return answer!!
    }

    private fun RuntimeCameraBridge.message(client: String, id: String): JSONObject {
        val bytes = java.io.ByteArrayOutputStream()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            val answered = JSONArray(call("poll", client, JSONArray(listOf(id))).resultJson!!)
            if (answered.length() == 0) Thread.sleep(5)
            for (i in 0 until answered.length()) {
                val part = answered.getJSONObject(i)
                bytes.write(Base64.getDecoder().decode(part.getString("data")))
                if (part.getBoolean("last")) return JSONObject(bytes.toString(Charsets.UTF_8.name()))
            }
        }
        throw AssertionError("no message for $id")
    }

    @Test
    fun argumentsBecomeTheValueTreeOfTheRhinoOptions() {
        val args = JSONArray("""[{"facing":"front","resolution":{"width":640,"height":480},"formats":["rgba",1],"none":null}]""")
        val tree = RuntimeCameraBridge.tree(args, 0) as Map<*, *>
        // The JVM org.json keeps no key order; the options are looked up by key. zh-CN: JVM 的 org.json 不保留键序; 选项按键查找.
        assertEquals(setOf("facing", "resolution", "formats", "none"), tree.keys)
        assertEquals(mapOf("width" to 640.0, "height" to 480.0), tree["resolution"])
        assertEquals(listOf("rgba", 1.0), tree["formats"])
        assertTrue(tree.containsKey("none"))
        assertNull(tree["none"])
        assertNull(RuntimeCameraBridge.tree(args, 1))
        assertNull(RuntimeCameraBridge.tree(JSONArray("[null]"), 0))

        var deep: Any = JSONObject()
        repeat(20) { deep = JSONObject().put("a", deep) }
        try {
            RuntimeCameraBridge.tree(JSONArray().put(deep), 0)
            fail("expected INVALID_ARGUMENT")
        } catch (e: CameraPluginException) {
            assertEquals("INVALID_ARGUMENT", e.code)
        }
    }

    @Test
    fun aFramePullNamesASessionOfThisExecution() {
        val response = bridge().call("frame", "missing")
        assertFalse(response.ok)
        assertEquals("ERR_AUTOJS6_CAMERA_SESSION_CLOSED", response.error!!.code)
        assertEquals("camera", response.error!!.module)
        assertEquals("frame", response.error!!.method)
        assertFalse(bridge().call("frame").ok)
    }

    @Test
    fun sessionOperationsRejectAnUnknownSession() {
        val bridge = bridge()
        val client = JSONObject(bridge.call("open").resultJson!!).getString("id")
        for (method in listOf("session.state", "session.capture", "session.close")) {
            val id = JSONObject(bridge.call("start", client, method, JSONArray(listOf("missing"))).resultJson!!).getString("id")
            val message = bridge.message(client, id)
            assertEquals("reject", message.getString("type"))
            assertEquals("SESSION_CLOSED", message.getJSONObject("value").getString("code"))
        }
        assertFalse(bridge.call("start", client, "preview", JSONArray()).ok)
        assertTrue(bridge.call("close", client).ok)
        bridge.close()
        assertFalse(bridge.call("open").ok)
    }

    @Test
    fun theMethodsAreThoseOfTheClientsAndTheFramePull() {
        assertEquals(RuntimeOperationClients.METHODS + "frame", RuntimeCameraBridge.methods)
        assertTrue("session.analyze" in RuntimeCameraBridge.OPERATIONS)
        assertFalse("preview" in RuntimeCameraBridge.OPERATIONS)
        assertEquals(19, RuntimeCameraBridge.OPERATIONS.size)
    }
}
