package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Answer
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Call
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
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
 * The Node / Bun mapping of `video` / `audio` (3-Slate Studio roadmap P1.6, board Q22 (B)): the method surface, the Rhino
 * argument rules of board Q27 (a string after the required arguments is the output, an object the options, a second of
 * either is INVALID_OPTIONS), the callback marker and the sound source of record calls for the grant checks.
 *
 * zh-CN: `video` / `audio` 在 Node / Bun 中的映射 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B)): 方法表面, 看板 Q27 的 Rhino 参数规则 (必需参数之后
 * 字符串为输出, 对象为选项, 任一种出现第二个为 INVALID_OPTIONS), 回调标记, 以及授权检查所用的录制声音来源.
 */
class MediaStudioScriptArgsTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /** 2026-11-06 01:02:03 UTC. */
    private val now = 1_793_926_923_000L

    private val env = MediaStudioScriptArgs.Env(
        hostToken = "node:token",
        storageRoot = "/storage/emulated/0",
        resolve = { if (it.startsWith("/")) it else "/storage/emulated/0/Scripts/$it" },
        taken = { false },
        clock = { now },
        zone = { utc },
    )

    private val callback = JSONObject().put(MediaStudioScriptArgs.CALLBACK_MARKER, true)

    private fun map(method: String, vararg args: Any?): Call = MediaStudioScriptArgs.map(method, JSONArray().apply { args.forEach { put(it ?: JSONObject.NULL) } }, env)

    private fun failure(method: String, vararg args: Any?): MediaStudioPluginException =
        assertThrows(MediaStudioPluginException::class.java) { map(method, *args) }

    @Test
    fun theSurfaceIsTheRhinoSurface() {
        val methods = MediaStudioScriptArgs.METHODS
        listOf("video.trim", "video.trimAsync", "video.probe", "video.probeAsync", "video.subtitles.parseAsync", "audio.mixAsync",
            "video.record", "audio.record", "video.isAvailable", "audio.version", "video.tasks", "audio.cancelAll",
            "record.stop", "record.cancel", "record.status", "record.capture").forEach { assertTrue(it, it in methods) }
        // ffmpeg waits for plugin 1.1.0; recordings and host methods have no Async form. zh-CN: ffmpeg 等待插件 1.1.0; 录制与宿主方法没有 Async 形态.
        listOf("video.ffmpeg", "video.ffmpegAsync", "video.recordAsync", "audio.tasksAsync", "video.Async").forEach { assertFalse(it, it in methods) }
        assertEquals("video.trim", MediaStudioScriptArgs.canonical("video.trimAsync"))
        assertEquals("video.recordAsync", MediaStudioScriptArgs.canonical("video.recordAsync"))
        assertEquals(MediaStudioScriptArgs.SUBTITLES, MediaStudioScriptArgs.moduleOf("video.subtitles.write"))
        assertEquals(MediaStudioScriptArgs.AUDIO, MediaStudioScriptArgs.moduleOf("audio.trim"))
        assertEquals(MediaStudioScriptArgs.VIDEO, MediaStudioScriptArgs.moduleOf("video.burnSubtitles"))
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, failure("video.nothing").code)
    }

    @Test
    fun hostMethodsAndRecordingControlsTakeTheirOwnArguments() {
        assertEquals(Call.Host("video", "tasks"), map("video.tasks"))
        assertEquals(Call.Host("audio", "cancelAll"), map("audio.cancelAll"))
        assertEquals("video.version takes 0 arguments, got 1", failure("video.version", "x").error.message)
        assertEquals(Call.Control(MediaStudioScriptArgs.RECORD_STOP, "recording-1"), map("record.stop", "recording-1"))
        assertEquals("record.status needs the recording id, got 1", failure("record.status", 1).error.message)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, failure("record.cancel").code)
    }

    @Test
    fun aStringIsTheOutputAndAnObjectTheOptions() {
        val call = map("video.trimAsync", "clips/in.mp4", "/sdcard/out.mp4", JSONObject().put("start", 0).put("end", 1500).put("onProgress", callback)) as Call.Task
        assertEquals(MediaStudioScriptArgs.VIDEO, call.module)
        assertEquals(MediaStudioOps.TRIM, call.request.op)
        assertEquals(listOf("/storage/emulated/0/Scripts/clips/in.mp4"), call.request.inputs)
        assertEquals("/sdcard/out.mp4", call.request.output)
        assertEquals("node:token", call.request.hostToken)
        assertTrue(call.onProgress)
        assertEquals(Answer.VALUES, call.answer)
        assertFalse(call.request.options.containsKey("onProgress"))
        // The options may come first and the output may be null (the default output). zh-CN: 选项可以在前, 输出可以为 null (默认输出).
        val swapped = map("video.trim", "/sdcard/in.mp4", JSONObject().put("duration", 1000), null) as Call.Task
        assertFalse(swapped.onProgress)
        assertTrue(swapped.request.output!!, swapped.request.output!!.startsWith("/storage/emulated/0/"))
        assertTrue(swapped.request.output!!, swapped.request.output!!.endsWith(".mp4"))
    }

    @Test
    fun composeResolvesTheClipSourcesOfItsTimeline() {
        val clip = { src: String -> JSONObject().put("src", src) }
        val timeline = JSONObject()
            .put("video", JSONArray().put(JSONObject().put("clips", JSONArray().put(clip("clips/a.mp4")).put(clip("/sdcard/b.mp4")))))
            .put("audio", JSONArray().put(JSONObject().put("clips", JSONArray().put(clip("bgm.m4a")))))
        val call = map("video.composeAsync", timeline, "/sdcard/out.mp4", JSONObject().put("codec", "h264")) as Call.Task
        assertEquals(MediaStudioOps.COMPOSE, call.request.op)
        val sources = listOf("/storage/emulated/0/Scripts/clips/a.mp4", "/sdcard/b.mp4", "/storage/emulated/0/Scripts/bgm.m4a")
        assertEquals(sources, call.request.inputs)
        assertEquals(sources, MediaStudioOptionRules.timelineSources(call.request.timeline!!))
        assertEquals("/sdcard/out.mp4", call.request.output)
        assertEquals("timeline.video must hold at least one clip", failure("video.compose", JSONObject()).error.message)
        assertEquals("timeline must be an object, got 1", failure("video.compose", 1).error.message)
    }

    @Test
    fun aSecondOutputASecondOptionsObjectOrAStrayFunctionIsInvalid() {
        val options = JSONObject().put("start", 0)
        assertEquals("video.trim takes at most one output path", failure("video.trim", "/a.mp4", "/b.mp4", "/c.mp4").error.message)
        assertEquals("video.trim takes at most one options object", failure("video.trim", "/a.mp4", options, JSONObject().put("end", 5)).error.message)
        assertEquals("argument 2 of video.trim must be an output path or an options object, got a function", failure("video.trim", "/a.mp4", callback).error.message)
        assertEquals("options.onProgress must be a function, got true", failure("video.trim", "/a.mp4", JSONObject().put("start", 0).put("onProgress", true)).error.message)
        assertEquals("src must be a path string, got 1", failure("video.trim", 1).error.message)
        assertEquals("video.trim takes 1 to 3 arguments, got 0", failure("video.trim").error.message)
        // The option rules of the request checks still apply. zh-CN: 请求检查的选项规则照常生效.
        assertEquals("trim needs options.start, options.end or options.duration", failure("video.trim", "/a.mp4").error.message)
    }

    @Test
    fun probeFrameAndSubtitlesShapeTheirAnswers() {
        assertEquals(Call.Probe(MediaStudioOps.PROBE, "/sdcard/in.mp4"), map("video.probeAsync", "/sdcard/in.mp4"))
        assertEquals(Call.Probe(MediaStudioOps.AUDIO_PROBE, "/storage/emulated/0/Scripts/a.m4a"), map("audio.probe", "a.m4a"))
        val frame = map("video.frame", "/sdcard/in.mp4", 1500) as Call.Task
        assertEquals(Answer.IMAGE, frame.answer)
        assertEquals(frame.frame, frame.request.output)
        assertTrue(frame.frame!!, frame.frame!!.substringAfterLast('/').startsWith(".frame-") && frame.frame!!.endsWith(".png"))
        assertFalse(frame.request.registerMedia)
        assertEquals("video.frame answers an Image and takes no output path", failure("video.frame", "/sdcard/in.mp4", 0, "/sdcard/f.png").error.message)
        assertEquals("at must be a finite number of milliseconds, got a string", failure("video.frame", "/sdcard/in.mp4", "0").error.message)
        // An unsupported format names the option, not the hidden temporary image (3-Slate Studio card Q36 - Q38, item 4).
        // zh-CN: 不支持的格式按选项报告, 不露出隐藏的临时图片.
        val webp = failure("video.frame", "/sdcard/in.mp4", 0, JSONObject().put("format", "webp")).error
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, webp.code)
        assertEquals("video.frame writes png, jpg or jpeg images, got options.format webp", webp.message)
        val jpg = map("video.frame", "/sdcard/in.mp4", 0, JSONObject().put("format", "jpeg")) as Call.Task
        assertTrue(jpg.frame!!, jpg.frame!!.endsWith(".jpeg"))
        val frames = map("video.frames", "/sdcard/in.mp4", JSONObject().put("count", 3)) as Call.Task
        assertEquals(Answer.PATHS, frames.answer)
        // A times array reaches the plugin (3-Slate Studio Q53 (a)); integral times travel as a long array.
        // zh-CN: times 数组可以送达插件 (3-Slate Studio Q53 (a)); 整数时间以 long 数组传送.
        val times = map("video.frames", "/sdcard/in.mp4", JSONObject().put("times", JSONArray().put(500).put(1500).put(2500))) as Call.Task
        assertEquals(listOf(500L, 1500L, 2500L), (times.request.options["times"] as LongArray).toList())
        val fractional = map("video.frames", "/sdcard/in.mp4", JSONObject().put("times", JSONArray().put(0).put(1500.5))) as Call.Task
        assertEquals(listOf(0.0, 1500.5), (fractional.request.options["times"] as DoubleArray).toList())
        assertEquals("options.times[1] must be at least 0 and at most 9007199254740992, got -1",
            failure("video.frames", "/sdcard/in.mp4", JSONObject().put("times", JSONArray().put(0).put(-1))).error.message)
        val cues = map("video.subtitles.parse", "/sdcard/a.srt") as Call.Task
        assertEquals(MediaStudioScriptArgs.SUBTITLES, cues.module)
        assertEquals(Answer.CUES, cues.answer)
    }

    @Test
    fun recordCallsKeepOnStopAndTheirOptions() {
        val video = map("video.record", "/sdcard/rec.mp4", JSONObject().put("audio", "mic").put("onStop", callback)) as Call.Record
        assertFalse(video.audio)
        assertTrue(video.tail.onStop)
        assertFalse(video.tail.onProgress)
        assertEquals("/sdcard/rec.mp4", video.tail.output)
        assertEquals(mapOf("audio" to "mic"), video.tail.options)
        val audio = map("audio.record") as Call.Record
        assertTrue(audio.audio)
        assertNull(audio.tail.output)
        assertEquals("video.record takes 0 to 2 arguments, got 3", failure("video.record", null, null, null).error.message)
    }

    @Test
    fun theSoundSourceOfARecordDrivesTheGrants() {
        fun source(method: String, options: JSONObject?) = MediaStudioScriptArgs.recordSource(method, JSONArray().apply { if (options != null) put(options) })
        assertEquals(RecordingAudioSource.NONE, source("video.record", null))
        assertEquals(RecordingAudioSource.MICROPHONE, source("video.record", JSONObject().put("audio", true)))
        assertEquals(RecordingAudioSource.PLAYBACK, source("video.record", JSONObject().put("audio", JSONObject().put("source", "playback"))))
        assertEquals(RecordingAudioSource.MICROPHONE, source("audio.record", null))
        assertEquals(RecordingAudioSource.MIXED, source("audio.record", JSONObject().put("source", "mixed")))
        // A value the options reject asks for every grant. zh-CN: 选项会拒绝的值要求全部授权.
        assertEquals(RecordingAudioSource.MIXED, source("video.record", JSONObject().put("audio", "loud")))
        assertNull(source("video.trim", null))
        assertEquals("mic", MediaStudioScriptArgs.recordAudioOption("video.record", JSONArray().put("/sdcard/a.mp4").put(JSONObject().put("audio", "mic"))))
        assertNull(MediaStudioScriptArgs.recordAudioOption("audio.record", JSONArray().put(JSONObject().put("source", "mic"))))
    }

    @Test
    fun theTreeOfAJsonArgument() {
        assertEquals(MediaStudioScriptArgs.Callback, MediaStudioScriptArgs.tree(callback))
        assertEquals(mapOf("a" to 1.0, "b" to listOf("x", null), "c" to mapOf(MediaStudioScriptArgs.CALLBACK_MARKER to true, "d" to 2.0)),
            MediaStudioScriptArgs.tree(JSONObject().put("a", 1).put("b", JSONArray().put("x").put(JSONObject.NULL))
                .put("c", JSONObject().put(MediaStudioScriptArgs.CALLBACK_MARKER, true).put("d", 2))))
        var deep: Any = JSONObject()
        repeat(40) { deep = JSONObject().put("x", deep) }
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, assertThrows(MediaStudioPluginException::class.java) { MediaStudioScriptArgs.tree(deep) }.code)
    }
}
