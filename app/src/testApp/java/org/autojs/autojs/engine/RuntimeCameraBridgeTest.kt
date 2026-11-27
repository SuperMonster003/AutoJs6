package org.autojs.autojs.engine

import android.content.ContextWrapper
import org.autojs.autojs.core.plugin.camera.CameraAnalysisRequest
import org.autojs.autojs.core.plugin.camera.CameraOpenRequest
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.autojs.runtime.api.modules.camera.CameraScriptOptions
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
 * of the Rhino options, a frame pull and the session operations name a session of this execution only, `recycle` frees the
 * camera images of this bridge only (appendix D Q31 (b)), and the methods are those of the operation clients plus `frame`
 * and `recycle`. The plugin is not involved; device runs cover the sessions themselves.
 *
 * zh-CN: Node 与 Bun 的 `camera` 宿主侧 (3-Prism Camera 路线图 P1.5, Q21 (a)): 桥接参数转为 Rhino 选项的值树, 拉取帧与会话操作只能指代本次执行的会话, `recycle`
 * 只回收本桥的相机图像 (附录 D Q31 (b)), 方法为操作客户端的方法加 `frame` 与 `recycle`. 不涉及插件; 会话本身由真机运行覆盖.
 */
class RuntimeCameraBridgeTest {

    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext() = this
    }

    /** The image handles of the execution, by id. zh-CN: 本次执行的图像句柄, 按 id. */
    private class FakeImages(val active: MutableSet<String> = mutableSetOf()) : NodeBridgePluginModules.Images {
        val recycled = mutableListOf<String>()
        override fun register(bitmap: android.graphics.Bitmap, source: String) = JSONObject()
        override fun isActive(id: String) = id in active
        override fun recycle(id: String) {
            recycled += id
            active -= id
        }
    }

    private fun bridge(images: NodeBridgePluginModules.Images = FakeImages()) =
        RuntimeCameraBridge(context, { null }, { "/sdcard/Scripts/camera.js" }, images)

    private fun handle(id: String, key: String = "__autojs6ImageHandle") = JSONObject().put(key, id)

    private fun assertInvalid(block: () -> Unit) {
        try {
            block()
            fail("expected INVALID_ARGUMENT")
        } catch (e: CameraPluginException) {
            assertEquals("INVALID_ARGUMENT", e.code)
        }
    }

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

    /**
     * 3-Prism Camera roadmap Q41 (b): `camera.open()` of Node.js / Bun goes through the same options as Rhino, so a lens,
     * size or frame rate it was not given is not sent and the plugin fills it in from its settings.
     * zh-CN: 3-Prism Camera 路线图 Q41 (b): Node.js / Bun 的 `camera.open()` 与 Rhino 经同一套选项处理, 未给出的镜头, 尺寸或帧率不发送, 由插件按设置补齐.
     */
    @Test
    fun openOfNodeLeavesOutTheKeysItWasNotGiven() {
        val options = CameraScriptOptions()
        for (args in listOf("[]", "[null]", "[{}]", "[{\"facing\":null}]")) {
            val parsed = options.open(RuntimeCameraBridge.tree(JSONArray(args), 0))
            assertEquals(args, CameraOpenRequest(), parsed.request)
            assertEquals(args, CameraAnalysisRequest(), options.analyze(null, parsed.defaults))
        }
        val given = options.open(RuntimeCameraBridge.tree(JSONArray("""[{"facing":"front","resolution":"1280x720","fps":15}]"""), 0))
        assertEquals(CameraOpenRequest(facing = "front", width = 1280, height = 720, fps = 15), given.request)
        assertEquals(CameraAnalysisRequest(width = 1280, height = 720, fps = 15), options.analyze(RuntimeCameraBridge.tree(JSONArray("[{}]"), 0), given.defaults))
        assertEquals("1", options.open(RuntimeCameraBridge.tree(JSONArray("""[{"id":"1"}]"""), 0)).request.cameraId)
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
    fun recycleFreesTheCameraHandlesOfThisBridgeOnly() {
        val images = FakeImages(mutableSetOf("image-frame", "image-picture", "image-screenshot"))
        val handles = CameraImageHandles(images)
        handles.issue(handle("image-frame"))
        handles.issue(handle("image-picture", "id"))

        assertTrue(handles.recycle(handle("image-frame")))
        assertTrue(handles.recycle(handle("image-picture", "id")))
        assertEquals(listOf("image-frame", "image-picture"), images.recycled)
        // Recycled before, or never issued and gone: nothing to do, as images.recycle. zh-CN: 已回收或从未发出且已失效: 无事可做, 同 images.recycle.
        assertTrue(handles.recycle(handle("image-frame")))
        assertTrue(handles.recycle(handle("image-unknown")))
        assertEquals(2, images.recycled.size)
        // An active image of another domain stays: the camera grant frees camera images only. zh-CN: 其他域的有效图像保留: 相机授权只回收相机图像.
        assertInvalid { handles.recycle(handle("image-screenshot")) }
        assertTrue("image-screenshot" in images.active)
        for (value in listOf(null, JSONObject.NULL, "image-frame", 1, JSONObject(), handle(""), JSONObject().put("id", 7), JSONArray())) {
            assertInvalid { handles.recycle(value) }
        }
        assertEquals(0, handles.size)
    }

    @Test
    fun handlesRecycledElsewhereArePruned() {
        val images = FakeImages()
        val handles = CameraImageHandles(images)
        val total = CameraImageHandles.PRUNE_FLOOR + 1
        // Node recycles frames through images.recycle: only the last five are still active. zh-CN: Node 经 images.recycle 回收帧: 只有最后五个仍有效.
        for (i in 0 until total) {
            if (i >= total - 5) images.active += "image-$i"
            handles.issue(handle("image-$i"))
        }
        assertEquals(5, handles.size)
        assertTrue(handles.recycle(handle("image-0")))
        assertTrue(handles.recycle(handle("image-${total - 1}")))
        assertEquals(listOf("image-${total - 1}"), images.recycled)
    }

    @Test
    fun theRecycleCallAnswersTrueOrInvalidArgument() {
        val bridge = bridge(FakeImages(mutableSetOf("image-screenshot")))
        val gone = bridge.call("recycle", handle("image-unknown"))
        assertTrue(gone.ok)
        assertEquals("true", gone.resultJson)
        for (response in listOf(
            bridge.call("recycle", handle("image-screenshot")),
            bridge.call("recycle", "image-screenshot"),
            bridge.call("recycle"),
            bridge.call("recycle", handle("image-unknown"), 1),
        )) {
            assertFalse(response.ok)
            assertEquals("ERR_AUTOJS6_CAMERA_INVALID_ARGUMENT", response.error!!.code)
            assertEquals("camera", response.error!!.module)
            assertEquals("recycle", response.error!!.method)
        }
    }

    @Test
    fun theMethodsAreThoseOfTheClientsTheFramePullAndRecycle() {
        assertEquals(RuntimeOperationClients.METHODS + "frame" + "recycle", RuntimeCameraBridge.methods)
        assertTrue("session.analyze" in RuntimeCameraBridge.OPERATIONS)
        assertFalse("preview" in RuntimeCameraBridge.OPERATIONS)
        assertEquals(19, RuntimeCameraBridge.OPERATIONS.size)
    }
}
