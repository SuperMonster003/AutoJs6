package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Answer
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Call
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * The Node / Bun mapping of the processing part of `video` / `audio` (3-Slate Studio roadmap P1.6, board Q22 (B)): the
 * Rhino argument rules of board Q27 (a string after the required arguments is the output, an object the options, a second
 * of either is INVALID_OPTIONS) and the copy of the processing methods packaged apps keep. The surface, the recording
 * methods and the callback marker are in `MediaRecordingScriptArgsTest` (docs/inrt-slim/ROADMAP.md P6.26, D55).
 *
 * zh-CN: `video` / `audio` 加工部分在 Node / Bun 中的映射 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B)): 看板 Q27 的 Rhino 参数规则 (必需参数之后
 * 字符串为输出, 对象为选项, 任一种出现第二个为 INVALID_OPTIONS), 以及打包应用保留的加工方法副本. 方法表面, 录制方法与回调标记在
 * `MediaRecordingScriptArgsTest` 中 (docs/inrt-slim/ROADMAP.md P6.26, D55).
 */
class MediaStudioScriptArgsTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /** 2026-11-06 01:02:03 UTC. */
    private val now = 1_793_926_923_000L

    private val env = MediaRecordingScriptArgs.Env(
        hostToken = "node:token",
        storageRoot = "/storage/emulated/0",
        resolve = { if (it.startsWith("/")) it else "/storage/emulated/0/Scripts/$it" },
        taken = { false },
        clock = { now },
        zone = { utc },
    )

    private val callback = JSONObject().put(MediaRecordingScriptArgs.CALLBACK_MARKER, true)

    private fun map(method: String, vararg args: Any?): Call = MediaStudioScriptArgs.map(method, JSONArray().apply { args.forEach { put(it ?: JSONObject.NULL) } }, env)

    private fun failure(method: String, vararg args: Any?): MediaStudioPluginException =
        assertThrows(MediaStudioPluginException::class.java) { map(method, *args) }

    @Test
    fun packagedAppsKeepACopyOfTheProcessingMethods() {
        // The packaged app's surface (MediaRecordingScriptArgs) cannot read the plugin contract. zh-CN: 打包应用的方法表面无法读取插件契约.
        assertEquals(MediaStudioScriptArgs.PROCESSING_METHODS, MediaRecordingScriptArgs.PROCESSING_METHODS)
        assertEquals(24, MediaStudioScriptArgs.PROCESSING_METHODS.size)
        assertFalse("video.ffmpeg" in MediaStudioScriptArgs.PROCESSING_METHODS)
    }

    @Test
    fun recordingsAndUnknownMethodsAreNotProcessing() {
        // The bridge answers recordings itself. zh-CN: 录制由桥接自己应答.
        listOf("video.record", "audio.record", "record.stop", "video.nothing").forEach { method ->
            val error = failure(method, "recording-1").error
            assertEquals(method, MediaStudioErrorCodes.INVALID_OPTIONS, error.code)
            assertEquals("unknown media studio processing method $method", error.message)
        }
    }

    @Test
    fun hostMethodsTakeNoArguments() {
        assertEquals(Call.Host("video", "tasks"), map("video.tasks"))
        assertEquals(Call.Host("audio", "cancelAll"), map("audio.cancelAll"))
        assertEquals("video.version takes 0 arguments, got 1", failure("video.version", "x").error.message)
    }

    @Test
    fun aStringIsTheOutputAndAnObjectTheOptions() {
        val call = map("video.trimAsync", "clips/in.mp4", "/sdcard/out.mp4", JSONObject().put("start", 0).put("end", 1500).put("onProgress", callback)) as Call.Task
        assertEquals(MediaRecordingScriptArgs.VIDEO, call.module)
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
        assertEquals(MediaRecordingScriptArgs.SUBTITLES, cues.module)
        assertEquals(Answer.CUES, cues.answer)
    }
}
