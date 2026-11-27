package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The event channel of one session (3-Prism Camera roadmap D30, appendix D Q7): the first close wins and runs the
 * client's clean-up before the listener hears `onClosed`, nothing reaches the listener afterwards, and the reason and
 * holder of the plugin pass through unchanged (`pluginUi` when the viewfinder took the camera).
 * zh-CN: 一个会话的事件通道 (3-Prism Camera 路线图 D30, 附录 D Q7): 首次关闭生效, 先运行客户端清理再让监听器收到 `onClosed`, 之后不再有事件到达监听器;
 * 插件给出的原因与持有者原样传递 (取景页接管相机时为 `pluginUi`).
 */
class CameraSessionEventsTest {

    private class Recorder : CameraSessionListener {
        val calls = mutableListOf<String>()
        override fun onStateChanged(state: Map<String, Any?>) {
            calls += "state:${state["state"]}"
        }

        override fun onError(error: CameraError) {
            calls += "error:${error.code}"
        }

        override fun onClosed(close: CameraClose) {
            calls += "closed:${close.reason}:${close.holder}"
        }
    }

    @Test
    fun theFirstCloseWinsAndRunsTheHookBeforeTheListener() {
        val recorder = Recorder()
        val events = CameraSessionEvents(recorder)
        events.attach { recorder.calls += "hook:${it.reason}" }
        events.state(mapOf("state" to CameraContract.STATE_READY))
        events.error(CameraErrorMapper.normalize(CameraErrorCodes.TIMEOUT, null))
        assertTrue(events.close(CameraClose(CameraContract.CLOSE_REASON_PLUGIN_UI, "/sdcard/Scripts/a.js")))
        assertFalse(events.close(CameraClose(CameraContract.CLOSE_REASON_SCRIPT)))
        events.state(mapOf("state" to "late"))
        events.error(CameraErrorMapper.normalize(CameraErrorCodes.INTERNAL, null))
        assertEquals(
            listOf(
                "state:${CameraContract.STATE_READY}",
                "error:${CameraErrorCodes.TIMEOUT}",
                "hook:${CameraContract.CLOSE_REASON_PLUGIN_UI}",
                "closed:${CameraContract.CLOSE_REASON_PLUGIN_UI}:/sdcard/Scripts/a.js",
            ),
            recorder.calls,
        )
        assertTrue(events.isClosed)
        assertEquals(CameraContract.CLOSE_REASON_PLUGIN_UI, events.closeInfo!!.reason)
        assertEquals(mapOf("state" to CameraContract.STATE_READY), events.lastState)
        assertFalse(events.holdsListener)
    }

    @Test
    fun aHookAttachedAfterTheCloseRunsAtOnce() {
        val events = CameraSessionEvents(Recorder())
        events.close(CameraClose(CameraContract.CLOSE_REASON_POLICY))
        var ran: CameraClose? = null
        events.attach { ran = it }
        assertEquals(CameraClose(CameraContract.CLOSE_REASON_POLICY), ran)
    }

    @Test
    fun aFailingListenerDoesNotStopTheClose() {
        val events = CameraSessionEvents(object : CameraSessionListener {
            override fun onStateChanged(state: Map<String, Any?>) = throw IllegalStateException("script")
            override fun onError(error: CameraError) = throw IllegalStateException("script")
            override fun onClosed(close: CameraClose) = throw IllegalStateException("script")
        })
        var hooked = false
        events.attach { hooked = true }
        events.state(emptyMap())
        assertTrue(events.close(CameraClose(CameraContract.CLOSE_REASON_SCRIPT)))
        assertTrue(hooked)
        assertFalse(events.holdsListener)
    }

    @Test
    fun discardRunsTheHookButKeepsTheListenerSilent() {
        val recorder = Recorder()
        val events = CameraSessionEvents(recorder)
        var hooked: String? = null
        events.attach { hooked = it.reason }
        events.discard()
        assertEquals(CameraContract.CLOSE_REASON_HOST, hooked)
        assertTrue(recorder.calls.isEmpty())
        assertTrue(events.isClosed)
    }

    @Test
    fun closeOfPassesKnownReasonsAndHoldersThrough() {
        assertEquals(
            CameraClose(CameraContract.CLOSE_REASON_PLUGIN_UI, "/sdcard/Scripts/a.js"),
            CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_PLUGIN_UI, "/sdcard/Scripts/a.js", null),
        )
        assertEquals(CameraClose(CameraContract.CLOSE_REASON_CAMERA_DISCONNECTED), CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_CAMERA_DISCONNECTED, " ", null))
        assertEquals(CameraClose(CameraContract.CLOSE_REASON_SCRIPT), CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_SCRIPT, null, null))
        val long = "h".repeat(CameraLimits.MAX_HOLDER_LABEL_CHARS + 5)
        assertEquals(CameraLimits.MAX_HOLDER_LABEL_CHARS, CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_POLICY, long, null).holder!!.length)
    }

    @Test
    fun closeOfTurnsErrorsUnknownReasonsAndHostIntoError() {
        val busy = CameraErrorMapper.normalize(CameraErrorCodes.CAMERA_DISABLED, "policy")
        assertEquals(CameraClose(CameraContract.CLOSE_REASON_ERROR, null, busy), CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_ERROR, null, busy))
        val bare = CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_ERROR, null, null)
        assertEquals(CameraContract.CLOSE_REASON_ERROR, bare.reason)
        assertEquals(CameraErrorCodes.INTERNAL, bare.error!!.code)
        val unknown = CameraSessionEvents.closeOf("sleep", "x", null)
        assertEquals(CameraContract.CLOSE_REASON_ERROR, unknown.reason)
        assertEquals("x", unknown.holder)
        assertTrue(unknown.error!!.message.contains("\"sleep\""))
        // The plugin never sends host; the host closes the session itself. zh-CN: 插件从不发送 host, 该原因只由宿主自己关闭会话时产生.
        assertEquals(CameraContract.CLOSE_REASON_ERROR, CameraSessionEvents.closeOf(CameraContract.CLOSE_REASON_HOST, null, null).reason)
        assertNull(CameraSessionEvents.closeOf(null, null, null).holder)
        assertEquals(CameraContract.CLOSE_REASON_ERROR, CameraSessionEvents.closeOf(null, null, null).reason)
    }
}
