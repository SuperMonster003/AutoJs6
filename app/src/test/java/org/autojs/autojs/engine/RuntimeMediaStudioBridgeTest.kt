package org.autojs.autojs.engine

import org.autojs.autojs.core.image.capture.ScreenCaptureRecordingBusyException
import org.autojs.autojs.core.plugin.bun.BunHostCapabilityGrants as Grants
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioRecordingOptions
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The capability rules of the Node / Bun media studio bridge (3-Slate Studio roadmap P1.6, board Q22 (B) / Q32 (a)): a
 * `start` declares the capabilities of the Rhino method it names (the D27 table), the other client actions none; Bun's
 * mediastudio.control maps to media, and recordings also need the screen recording grants of Node's screen.record. A
 * recording refused because another participant records the shared screen capture session is LIMIT_EXCEEDED with one
 * message for Rhino and for the bridge (docs/screen-capture/ROADMAP.md T7).
 *
 * zh-CN: Node / Bun 媒体工坊桥接的能力规则 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B) / Q32 (a)): `start` 声明其所指 Rhino 方法的能力 (D27 表),
 * 其他客户端动作不声明; Bun 的 mediastudio.control 映射为 media, 录制还需要 Node screen.record 的录屏授权. 因其他参与者正在录制共享屏幕捕获会话而被拒绝的录制
 * 为 LIMIT_EXCEEDED, Rhino 与桥接使用同一条消息 (docs/screen-capture/ROADMAP.md T7).
 */
class RuntimeMediaStudioBridgeTest {

    private fun start(operation: String, vararg args: Any?): String =
        JSONArray().put("client-1").put(operation).put(JSONArray().apply { args.forEach { put(it ?: JSONObject.NULL) } }).toString()

    private fun required(operation: String, vararg args: Any?): List<String> =
        NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.MEDIA_STUDIO, "start", start(operation, *args))

    @Test
    fun aStartDeclaresTheCapabilitiesOfItsRhinoMethod() {
        assertEquals(listOf("media"), required("video.trimAsync", "/sdcard/in.mp4", JSONObject().put("start", 0)))
        assertEquals(listOf("media"), required("audio.tasks"))
        assertEquals(listOf("screen_capture"), required("video.record", "/sdcard/rec.mp4"))
        assertEquals(listOf("screen_capture", "media", "media.recording"), required("video.record", JSONObject().put("audio", "mic")))
        assertEquals(listOf("screen_capture"), required("video.record", JSONObject().put("audio", JSONObject().put("source", "none"))))
        assertEquals(listOf("media", "media.recording"), required("audio.record"))
        // The same table as Rhino's declarations (`MediaStudioScriptCapabilities` reads it). zh-CN: 与 Rhino 的声明为同一张表 (`MediaStudioScriptCapabilities` 读取它).
        val declared = listOf(MediaRecordingScriptArgs.VIDEO_RECORD, MediaRecordingScriptArgs.AUDIO_RECORD) +
            MediaRecordingScriptArgs.PROCESSING_METHODS + MediaRecordingScriptArgs.TASK_METHODS
        for (method in declared) {
            assertEquals(method, RuntimeMediaStudioBridge.requiredFor(method), required(method))
            assertTrue(method, required(method).isNotEmpty())
        }
        for (method in MediaRecordingScriptArgs.HOST_METHODS - MediaRecordingScriptArgs.TASK_METHODS.toSet() + MediaRecordingScriptArgs.RECORD_CONTROLS) {
            assertEquals(method, emptyList<String>(), required(method))
        }
        // An unknown operation still declares media, so a broken request cannot pass a manifest without it.
        // zh-CN: 未知操作仍声明 media, 使错误请求无法绕过缺少它的清单.
        assertEquals(listOf("media"), required("video.nothing"))
        for (action in listOf("open", "poll", "cancel", "close")) {
            assertTrue(action, NodeBridgeModules.supports(NodeBridgeModules.MEDIA_STUDIO, action))
            assertEquals(action, emptyList<String>(), NodeBridgePermissionManifest.requiredCapabilitiesFor(NodeBridgeModules.MEDIA_STUDIO, action))
        }
        assertEquals(listOf("android.permission.RECORD_AUDIO"), NodeBridgePermissionManifest.fromDeclaredCapabilities(required("audio.record")).androidPermissions
            .filter { it == "android.permission.RECORD_AUDIO" })
    }

    @Test
    fun bunMapsTheGrantToMediaAndRecordingsNeedTheScreenRecordGrants() {
        assertEquals(listOf("media"), BunAutomationBridge.nodeCapabilities(listOf(Grants.MEDIASTUDIO_CONTROL)))
        assertEquals(listOf("media", "media.recording"), BunAutomationBridge.nodeCapabilities(listOf(Grants.MEDIASTUDIO_CONTROL, Grants.SCREEN_RECORD_MICROPHONE)))
        assertEquals(RuntimeOperationClients.METHODS, BunAutomationBridge.methods[Grants.MEDIASTUDIO_CONTROL])
        assertEquals(listOf(Grants.MEDIASTUDIO_CONTROL), Grants.validatePackagedCapabilities(listOf(Grants.MEDIASTUDIO_CONTROL)))
        fun check(grants: List<String>, operation: String, vararg args: Any?) =
            BunAutomationBridge.checkMediaStudio(grants, JSONArray(start(operation, *args)))
        fun refused(grants: List<String>, operation: String, vararg args: Any?): String =
            assertThrows(SecurityException::class.java) { check(grants, operation, *args) }.message!!
        val base = listOf(Grants.MEDIASTUDIO_CONTROL)
        // Processing needs no other grant. zh-CN: 加工不需要其他授权.
        check(base, "video.trim", "/sdcard/in.mp4", JSONObject().put("start", 0))
        check(base, "audio.cancelAll")
        assertEquals("video.record requires the screen.capture and screen.record grants", refused(base, "video.record"))
        assertEquals("video.record requires the screen.capture and screen.record grants", refused(base + Grants.SCREEN_CAPTURE, "video.record"))
        val screen = base + Grants.SCREEN_CAPTURE + Grants.SCREEN_RECORD
        check(screen, "video.record", "/sdcard/rec.mp4")
        assertEquals("Recording the microphone requires the screen.record.microphone grant", refused(screen, "video.record", JSONObject().put("audio", true)))
        check(screen + Grants.SCREEN_RECORD_MICROPHONE, "video.record", JSONObject().put("audio", true))
        assertEquals("Recording playback audio requires the screen.capture and screen.record.playback grants",
            refused(screen + Grants.SCREEN_RECORD_MICROPHONE, "video.record", JSONObject().put("audio", "mixed")))
        // audio.record needs no screen recording grant, only the grant of its source. zh-CN: audio.record 不需要录屏授权, 只需要声音来源的授权.
        assertEquals("Recording the microphone requires the screen.record.microphone grant", refused(base, "audio.record"))
        check(base + Grants.SCREEN_RECORD_MICROPHONE, "audio.record")
        assertEquals("Recording playback audio requires the screen.capture and screen.record.playback grants",
            refused(base + Grants.SCREEN_RECORD_PLAYBACK, "audio.record", JSONObject().put("source", "playback")))
        check(base + Grants.SCREEN_CAPTURE + Grants.SCREEN_RECORD_PLAYBACK, "audio.record", JSONObject().put("source", "playback"))
        // The Bun provider declares screen_capture with the screen.capture grant, so a silent video.record passes its manifest.
        // zh-CN: Bun 的 provider 在有 screen.capture 授权时声明 screen_capture, 因此无声的 video.record 通过其清单.
        val declared = BunAutomationBridge.nodeCapabilities(screen) + NodeBridgePermissionManifest.IMAGE + NodeBridgePermissionManifest.SCREEN_CAPTURE
        assertEquals(emptyList<String>(), NodeBridgePermissionManifest.missingCapabilities(declared, required("video.record")))
        assertEquals(listOf("media.recording"), NodeBridgePermissionManifest.missingCapabilities(declared, required("video.record", JSONObject().put("audio", "mic"))))
    }

    @Test
    fun aRecordingOfAnotherParticipantIsLimitExceededWithTheSharedMessage() {
        // MediaRecordings (Rhino) and the bridge's recording() step both map kernel failures through errorOf.
        // zh-CN: MediaRecordings (Rhino) 与桥接的 recording() 步骤都经 errorOf 映射内核失败.
        val busy = ScreenCaptureRecordingBusyException("runtime@1234")
        val failure = MediaStudioRecordingOptions.errorOf(busy)
        assertEquals(MediaStudioErrorCodes.LIMIT_EXCEEDED, failure.error.code)
        assertEquals(busy.message, failure.error.message)
        assertSame(busy, failure.cause)
        assertTrue(failure.error.message.contains("runtime@1234"))
    }
}
