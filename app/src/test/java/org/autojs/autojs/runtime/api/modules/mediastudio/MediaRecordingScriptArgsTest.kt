package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.Control
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.Record
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * The part of the Node / Bun mapping of `video` / `audio` that packaged apps keep (3-Slate Studio roadmap P1.6, board
 * Q22 (B); docs/inrt-slim/ROADMAP.md P6.26, D55): the method surface, the recording methods and their controls, the Rhino
 * argument rules of board Q27 for them, the callback marker and the sound source of record calls for the grant checks.
 * The processing mapping is tested in the app flavor (`MediaStudioScriptArgsTest`).
 *
 * zh-CN: `video` / `audio` 在 Node / Bun 中的映射里打包应用保留的部分 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B); docs/inrt-slim/ROADMAP.md P6.26, D55):
 * 方法表面, 录制方法及其控制, 看板 Q27 的 Rhino 参数规则, 回调标记, 以及授权检查所用的录制声音来源. 加工映射在 app 风味中测试 (`MediaStudioScriptArgsTest`).
 */
class MediaRecordingScriptArgsTest {

    private val env = MediaRecordingScriptArgs.Env(
        hostToken = "node:token",
        storageRoot = "/storage/emulated/0",
        resolve = { if (it.startsWith("/")) it else "/storage/emulated/0/Scripts/$it" },
        taken = { false },
        clock = { 1_793_926_923_000L },
        zone = { TimeZone.getTimeZone("UTC") },
    )

    private val callback = JSONObject().put(MediaRecordingScriptArgs.CALLBACK_MARKER, true)

    private fun recording(method: String, vararg args: Any?): Any? =
        MediaRecordingScriptArgs.recording(method, JSONArray().apply { args.forEach { put(it ?: JSONObject.NULL) } }, env)

    private fun failure(method: String, vararg args: Any?): MediaStudioPluginException =
        assertThrows(MediaStudioPluginException::class.java) { recording(method, *args) }

    @Test
    fun theSurfaceIsTheRhinoSurface() {
        val methods = MediaRecordingScriptArgs.METHODS
        listOf("video.trim", "video.trimAsync", "video.probe", "video.probeAsync", "video.subtitles.parseAsync", "audio.mixAsync",
            "video.record", "audio.record", "video.isAvailable", "audio.version", "video.tasks", "audio.cancelAll",
            "record.stop", "record.cancel", "record.status", "record.capture").forEach { assertTrue(it, it in methods) }
        // ffmpeg waits for plugin 1.1.0; recordings and host methods have no Async form. zh-CN: ffmpeg 等待插件 1.1.0; 录制与宿主方法没有 Async 形态.
        listOf("video.ffmpeg", "video.ffmpegAsync", "video.recordAsync", "audio.tasksAsync", "video.Async").forEach { assertFalse(it, it in methods) }
        assertEquals(8 + 2 + 24 * 2 + 4, methods.size)
        assertEquals("video.trim", MediaRecordingScriptArgs.canonical("video.trimAsync"))
        assertEquals("video.recordAsync", MediaRecordingScriptArgs.canonical("video.recordAsync"))
        assertEquals(MediaRecordingScriptArgs.SUBTITLES, MediaRecordingScriptArgs.moduleOf("video.subtitles.write"))
        assertEquals(MediaRecordingScriptArgs.AUDIO, MediaRecordingScriptArgs.moduleOf("audio.trim"))
        assertEquals(MediaRecordingScriptArgs.VIDEO, MediaRecordingScriptArgs.moduleOf("video.burnSubtitles"))
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, failure("video.nothing").code)
    }

    @Test
    fun otherMethodsAreNotRecordings() {
        // The bridge gives them to the processing part, the plugin's or the packaged app's. zh-CN: 桥接把它们交给加工部分, 即插件的或打包应用的.
        assertNull(recording("video.trimAsync", "/sdcard/in.mp4", JSONObject().put("start", 0)))
        assertNull(recording("video.isAvailable"))
        assertNull(recording("audio.cancelAll"))
        // Their arguments are not read here: the processing part reports them. zh-CN: 此处不读取它们的参数: 由加工部分报告.
        assertNull(recording("video.version", "x"))
    }

    @Test
    fun recordingControlsTakeTheRecordingId() {
        assertEquals(Control(MediaRecordingScriptArgs.RECORD_STOP, "recording-1"), recording("record.stop", "recording-1"))
        assertEquals("record.status needs the recording id, got 1", failure("record.status", 1).error.message)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, failure("record.cancel").code)
    }

    @Test
    fun recordCallsKeepOnStopAndTheirOptions() {
        val video = recording("video.record", "/sdcard/rec.mp4", JSONObject().put("audio", "mic").put("onStop", callback)) as Record
        assertFalse(video.audio)
        assertTrue(video.tail.onStop)
        assertFalse(video.tail.onProgress)
        assertEquals("/sdcard/rec.mp4", video.tail.output)
        assertEquals(mapOf("audio" to "mic"), video.tail.options)
        val audio = recording("audio.record") as Record
        assertTrue(audio.audio)
        assertNull(audio.tail.output)
        assertEquals("/storage/emulated/0/Scripts/a.m4a", (recording("audio.record", "a.m4a") as Record).tail.output)
        assertEquals("video.record takes 0 to 2 arguments, got 3", failure("video.record", null, null, null).error.message)
        assertEquals("video.record takes at most one options object", failure("video.record", JSONObject(), JSONObject()).error.message)
    }

    @Test
    fun theSoundSourceOfARecordDrivesTheGrants() {
        fun source(method: String, options: JSONObject?) = MediaRecordingScriptArgs.recordSource(method, JSONArray().apply { if (options != null) put(options) })
        assertEquals(RecordingAudioSource.NONE, source("video.record", null))
        assertEquals(RecordingAudioSource.MICROPHONE, source("video.record", JSONObject().put("audio", true)))
        assertEquals(RecordingAudioSource.PLAYBACK, source("video.record", JSONObject().put("audio", JSONObject().put("source", "playback"))))
        assertEquals(RecordingAudioSource.MICROPHONE, source("audio.record", null))
        assertEquals(RecordingAudioSource.MIXED, source("audio.record", JSONObject().put("source", "mixed")))
        // A value the options reject asks for every grant. zh-CN: 选项会拒绝的值要求全部授权.
        assertEquals(RecordingAudioSource.MIXED, source("video.record", JSONObject().put("audio", "loud")))
        assertNull(source("video.trim", null))
        assertEquals("mic", MediaRecordingScriptArgs.recordAudioOption("video.record", JSONArray().put("/sdcard/a.mp4").put(JSONObject().put("audio", "mic"))))
        assertNull(MediaRecordingScriptArgs.recordAudioOption("audio.record", JSONArray().put(JSONObject().put("source", "mic"))))
        assertFalse(MediaRecordingScriptArgs.recordsSound(null))
        assertFalse(MediaRecordingScriptArgs.recordsSound(mapOf("source" to "none")))
        assertTrue(MediaRecordingScriptArgs.recordsSound(mapOf("channels" to 1.0)))
    }

    @Test
    fun theTreeOfAJsonArgument() {
        assertEquals(MediaRecordingScriptArgs.Callback, MediaRecordingScriptArgs.tree(callback))
        assertEquals(mapOf("a" to 1.0, "b" to listOf("x", null), "c" to mapOf(MediaRecordingScriptArgs.CALLBACK_MARKER to true, "d" to 2.0)),
            MediaRecordingScriptArgs.tree(JSONObject().put("a", 1).put("b", JSONArray().put("x").put(JSONObject.NULL))
                .put("c", JSONObject().put(MediaRecordingScriptArgs.CALLBACK_MARKER, true).put("d", 2))))
        var deep: Any = JSONObject()
        repeat(40) { deep = JSONObject().put("x", deep) }
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, assertThrows(MediaStudioPluginException::class.java) { MediaRecordingScriptArgs.tree(deep) }.code)
    }
}
