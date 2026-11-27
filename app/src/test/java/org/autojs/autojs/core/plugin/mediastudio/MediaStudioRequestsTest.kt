package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * The submit checks the host runs before it calls the plugin (3-Slate Studio roadmap P1.3; plugin hand-over note
 * `3-slate-p2-notes.md`, section 2): the envelope, absolute paths, the output extension by output kind, the option rules
 * of the P2.1 operations, the default output of roadmap D14 (appendix D Q14 for images) and the advertised encoders;
 * compose (its timeline, roadmap P3.1) is checked too, the subtitle operations pass their options through unchecked (board
 * Q24). The rules of the P2.3 - P2.5 operations are in [MediaStudioOptionRulesTest].
 *
 * zh-CN: 宿主调用插件前的 submit 检查 (3-Slate Studio 路线图 P1.3; 插件交接笔记 `3-slate-p2-notes.md` 第 2 节): 外层字段, 绝对路径, 按输出类别的扩展名,
 * P2.1 操作的选项规则, 路线图 D14 的默认输出 (图片按附录 D Q14) 与声明的编码器; compose (时间线, 路线图 P3.1) 同样校验, 字幕操作的选项原样透传 (看板 Q24).
 * P2.3 - P2.5 操作的规则见 [MediaStudioOptionRulesTest].
 */
class MediaStudioRequestsTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /** 2026-11-06 01:02:03 UTC. */
    private val now = 1_793_926_923_000L

    private fun plan(
        op: String?,
        inputs: List<String?> = listOf("/sdcard/in.mp4"),
        output: String? = null,
        options: Map<String, Any?> = emptyMap(),
        taken: (String) -> Boolean = { false },
        encoders: Set<String>? = null,
    ) = MediaStudioRequests.plan(
        op = op,
        inputs = inputs,
        output = output,
        options = options,
        hostToken = "token",
        storageRoot = "/storage/emulated/0",
        taken = taken,
        clock = { now },
        zone = { utc },
        encoders = encoders,
    )

    private fun codeOf(block: () -> Unit): String = assertThrows(MediaStudioPluginException::class.java) { block() }.code

    private fun messageOf(block: () -> Unit): String = assertThrows(MediaStudioPluginException::class.java) { block() }.error.message

    @Test
    fun theEnvelopeIsCheckedFirst() {
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { plan(null) })
        assertEquals("unknown op nope", messageOf { plan("nope") })
        assertEquals(MediaStudioErrorCodes.LIMIT_EXCEEDED, codeOf { plan(MediaStudioOps.CONCAT, inputs = List(257) { "/a$it.mp4" }) })
        assertEquals("inputs must be non-empty paths", messageOf { plan(MediaStudioOps.TRIM, inputs = listOf(" ")) })
        assertEquals("inputs must be absolute paths, got in.mp4", messageOf { plan(MediaStudioOps.TRIM, inputs = listOf("in.mp4")) })
        val longToken = assertThrows(MediaStudioPluginException::class.java) {
            MediaStudioRequests.plan(MediaStudioOps.TRIM, listOf("/a.mp4"), null, mapOf("end" to 1.0), "x".repeat(129), "/s", { false })
        }
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, longToken.code)
    }

    @Test
    fun explicitOutputsMustBeAbsoluteFilesWithTheRightExtension() {
        assertEquals("output must be an absolute file path, got out.mp4", messageOf { plan(MediaStudioOps.TRIM, output = "out.mp4", options = mapOf("end" to 1000.0)) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { plan(MediaStudioOps.TRIM, output = "/sdcard/dir/", options = mapOf("end" to 1000.0)) })
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.TRIM, output = "/sdcard/out.mov", options = mapOf("end" to 1000.0)) })
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.EXTRACT_AUDIO, output = "/sdcard/out.mp3") })
        val request = plan(MediaStudioOps.TRIM, output = "/sdcard/OUT.MP4", options = mapOf("start" to 0.0, "end" to 1000.0))
        assertEquals("/sdcard/OUT.MP4", request.output)
        assertEquals(mapOf("start" to 0.0, "end" to 1000.0), request.options)
        assertNull(request.audioFormat)
    }

    @Test
    fun extractAudioTakesItsFormatFromTheOutputExtension() {
        val flac = plan(MediaStudioOps.EXTRACT_AUDIO, output = "/sdcard/out.flac")
        assertEquals("flac", flac.audioFormat)
        assertEquals("flac", flac.options["format"])
        assertEquals("options.format wav does not match the output extension .flac", messageOf { plan(MediaStudioOps.EXTRACT_AUDIO, output = "/sdcard/out.flac", options = mapOf("format" to "wav")) })
        assertEquals("options.bitRate does not apply to lossless wav", messageOf { plan(MediaStudioOps.EXTRACT_AUDIO, options = mapOf("format" to "wav", "bitRate" to 128_000.0)) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { plan(MediaStudioOps.EXTRACT_AUDIO, options = mapOf("format" to "ogg", "sampleRate" to 44_100.0)) })
    }

    @Test
    fun defaultOutputsFollowD14() {
        val trim = plan(MediaStudioOps.TRIM, inputs = listOf("/sdcard/DCIM/clip.final.mp4"), options = mapOf("duration" to 5000.0))
        assertEquals("/storage/emulated/0/Movies/3-Slate Studio/clip.final-trim-20261106-010203.mp4", trim.output)
        val concat = plan(MediaStudioOps.CONCAT, inputs = listOf("/a.mp4", "/b.mp4"))
        assertEquals("/storage/emulated/0/Movies/3-Slate Studio/slate-concat-20261106-010203.mp4", concat.output)
        val audio = plan(MediaStudioOps.EXTRACT_AUDIO, options = mapOf("format" to "ogg"))
        assertEquals("/storage/emulated/0/Music/3-Slate Studio/in-extractAudio-20261106-010203.ogg", audio.output)
        assertEquals("m4a", plan(MediaStudioOps.EXTRACT_AUDIO).audioFormat)
        val first = "/storage/emulated/0/Movies/3-Slate Studio/in-removeAudio-20261106-010203.mp4"
        val second = "/storage/emulated/0/Movies/3-Slate Studio/in-removeAudio-20261106-010203-1.mp4"
        val taken = setOf(first, second)
        assertEquals(
            "/storage/emulated/0/Movies/3-Slate Studio/in-removeAudio-20261106-010203-2.mp4",
            plan(MediaStudioOps.REMOVE_AUDIO, taken = { it in taken }).output,
        )
    }

    @Test
    fun imageGifAndFolderOutputsFollowTheirKind() {
        assertEquals(
            "image output must end with .png, .jpg or .jpeg, got shot.webp",
            messageOf { plan(MediaStudioOps.FRAME, output = "/sdcard/shot.webp", options = mapOf("at" to 0.0)) },
        )
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.THUMBNAIL, output = "/sdcard/shot") })
        assertEquals("GIF output must end with .gif, got out.mp4", messageOf { plan(MediaStudioOps.TO_GIF, output = "/sdcard/out.mp4") })
        assertEquals("video output must end with .mp4, got out.gif", messageOf { plan(MediaStudioOps.OVERLAY, output = "/sdcard/out.gif") })
        assertEquals(
            "audio output must end with .m4a, .wav, .flac, .ogg, got out.mp3",
            messageOf { plan(MediaStudioOps.AUDIO_CONVERT, inputs = listOf("/sdcard/in.wav"), output = "/sdcard/out.mp3") },
        )
        assertEquals("output must be an absolute file path, got /sdcard/gif/", messageOf { plan(MediaStudioOps.TO_GIF, output = "/sdcard/gif/") })
        // The extension is checked before the options. zh-CN: 扩展名先于选项检查.
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.FRAME, output = "/sdcard/a.bmp") })

        // An image extension fills options.format as it is written; jpg and jpeg are the same format.
        // zh-CN: 图片扩展名按原样补上 options.format; jpg 与 jpeg 是同一格式.
        val frame = plan(MediaStudioOps.FRAME, output = "/sdcard/shot.JPEG", options = mapOf("at" to 1500.0, "quality" to 80.0))
        assertEquals("/sdcard/shot.JPEG", frame.output)
        assertEquals(mapOf("at" to 1500.0, "quality" to 80.0, "format" to "jpeg"), frame.options)
        assertNull(frame.audioFormat)
        plan(MediaStudioOps.THUMBNAIL, output = "/sdcard/t.jpg", options = mapOf("format" to "jpeg"))
        assertEquals(
            "options.format jpg does not match the output extension .png",
            messageOf { plan(MediaStudioOps.THUMBNAIL, output = "/sdcard/t.png", options = mapOf("format" to "jpg")) },
        )
        assertEquals(
            "options.quality applies to jpg only",
            messageOf { plan(MediaStudioOps.FRAME, output = "/sdcard/shot.png", options = mapOf("at" to 0.0, "quality" to 80.0)) },
        )

        // A frames output is a folder: a trailing slash is dropped, relative paths are refused.
        // zh-CN: frames 的输出为文件夹: 去掉末尾的斜杠, 拒绝相对路径.
        assertEquals("/sdcard/frames", plan(MediaStudioOps.FRAMES, output = "/sdcard/frames//", options = mapOf("count" to 3.0)).output)
        assertEquals("/sdcard/frames.v2", plan(MediaStudioOps.FRAMES, output = "/sdcard/frames.v2", options = mapOf("count" to 3.0)).output)
        assertEquals("/", plan(MediaStudioOps.FRAMES, output = "/", options = mapOf("count" to 3.0)).output)
        assertEquals("output must be an absolute folder path, got frames/", messageOf { plan(MediaStudioOps.FRAMES, output = "frames/") })

        // An audio extension fills the container of every audio operation. zh-CN: 音频扩展名为每个音频操作补上容器.
        val convert = plan(MediaStudioOps.AUDIO_CONVERT, inputs = listOf("/sdcard/in.wav"), output = "/sdcard/out.OGG")
        assertEquals("ogg", convert.audioFormat)
        assertEquals("ogg", convert.options["format"])
        assertEquals(
            "options.format m4a does not match the output extension .wav",
            messageOf { plan(MediaStudioOps.AUDIO_MIX, inputs = listOf("/a.wav", "/b.wav"), output = "/sdcard/mix.wav", options = mapOf("format" to "m4a")) },
        )
    }

    @Test
    fun picturesHoldTheDefaultImagesGifsAndFrameFolders() {
        val root = "/storage/emulated/0"
        assertEquals("$root/Pictures/3-Slate Studio/in-frames-20261106-010203", plan(MediaStudioOps.FRAMES, options = mapOf("count" to 3.0)).output)
        assertEquals("$root/Pictures/3-Slate Studio/in-thumbnail-20261106-010203.jpg", plan(MediaStudioOps.THUMBNAIL).output)
        assertEquals("$root/Pictures/3-Slate Studio/in-frame-20261106-010203.png", plan(MediaStudioOps.FRAME, options = mapOf("at" to 0.0)).output)
        assertEquals(
            "$root/Pictures/3-Slate Studio/in-frame-20261106-010203.jpg",
            plan(MediaStudioOps.FRAME, options = mapOf("at" to 0.0, "format" to "jpeg")).output,
        )
        assertEquals("$root/Pictures/3-Slate Studio/in-toGif-20261106-010203.gif", plan(MediaStudioOps.TO_GIF).output)
        val overlay = plan(MediaStudioOps.OVERLAY, options = mapOf("overlays" to listOf(mapOf("type" to "text", "text" to "hi"))))
        assertEquals("$root/Movies/3-Slate Studio/in-overlay-20261106-010203.mp4", overlay.output)
        // audioMix has no single source; the audio operations default to m4a (appendix D Q16 (a)).
        // zh-CN: audioMix 没有单一来源; 音频操作默认 m4a (附录 D Q16 (a)).
        val mix = plan(MediaStudioOps.AUDIO_MIX, inputs = listOf("/a.wav", "/b.flac"))
        assertEquals("$root/Music/3-Slate Studio/slate-audioMix-20261106-010203.m4a", mix.output)
        assertEquals("m4a", mix.audioFormat)
        assertEquals(
            "$root/Music/3-Slate Studio/in-audioConvert-20261106-010203.flac",
            plan(MediaStudioOps.AUDIO_CONVERT, inputs = listOf("/sdcard/in.wav"), options = mapOf("format" to "flac")).output,
        )
        // A taken frame folder gets the suffix after its whole name, dots included.
        // zh-CN: 被占用的帧文件夹在完整名称之后加后缀, 名称里的点也算在内.
        val folder = "$root/Pictures/3-Slate Studio/clip.v2-frames-20261106-010203"
        assertEquals(
            "$folder-1",
            plan(MediaStudioOps.FRAMES, inputs = listOf("/sdcard/clip.v2.mp4"), options = mapOf("every" to 1000.0), taken = { it == folder }).output,
        )
    }

    @Test
    fun uncheckedOperationsPassTheirOptionsThrough() {
        // Board Q24 / Q35: the plugin alone judges subtitlesParse and subtitlesWrite (no default output, a subtitle
        // extension); burnSubtitles is checked by the host since plugin P3.3.
        // zh-CN: 看板 Q24 / Q35: subtitlesParse 与 subtitlesWrite (无默认输出, 字幕扩展名) 只由插件判断; burnSubtitles 自插件 P3.3 起由宿主校验.
        val parse = plan(MediaStudioOps.SUBTITLES_PARSE, options = mapOf("anything" to true, "absent" to null))
        assertNull(parse.output)
        assertEquals(mapOf("anything" to true), parse.options)
        // Unchecked outputs keep any extension but still must be absolute files.
        // zh-CN: 未校验操作的输出保留任意扩展名, 但仍须为绝对文件路径.
        assertEquals("/sdcard/out.srt", plan(MediaStudioOps.SUBTITLES_WRITE, output = "/sdcard/out.srt").output)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { plan(MediaStudioOps.SUBTITLES_WRITE, output = "/sdcard/dir/") })
        val burn = plan(MediaStudioOps.BURN_SUBTITLES, options = mapOf("subtitles" to "/sdcard/a.srt"))
        assertTrue(burn.output!!.endsWith("-burnSubtitles-20261106-010203.mp4"))
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.BURN_SUBTITLES, output = "/sdcard/out.mkv", options = mapOf("subtitles" to "/sdcard/a.srt")) })
    }

    @Test
    fun composeReadsTheClipsOfItsTimeline() {
        // Roadmap P3.1: the host checks the timeline (board Q24), lists its clips as the inputs and fills the default output.
        // zh-CN: 路线图 P3.1: 宿主校验时间线 (看板 Q24), 以其片段为输入并填写默认输出.
        val timeline = mapOf(
            "video" to listOf(mapOf("clips" to listOf(mapOf("src" to "/sdcard/a.mp4"), mapOf("src" to "/sdcard/b.mp4")))),
            "audio" to listOf(mapOf("clips" to listOf(mapOf("src" to "/sdcard/a.mp4")))),
        )
        fun compose(timeline: Map<String, Any>, output: String? = null, encoders: Set<String>? = null, options: Map<String, Any?> = emptyMap()) =
            MediaStudioRequests.plan(
                MediaStudioOps.COMPOSE, emptyList(), output, options, "token", "/storage/emulated/0", { false },
                encoders = encoders, timeline = timeline, registerMedia = false,
            )
        val request = compose(timeline)
        assertEquals(listOf("/sdcard/a.mp4", "/sdcard/b.mp4"), request.inputs)
        assertFalse(request.registerMedia)
        assertEquals(timeline, request.timeline)
        val output = request.output!!
        assertTrue(output, output.startsWith("/storage/emulated/0/Movies/") && output.endsWith(".mp4"))
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { compose(timeline, output = "/sdcard/out.mkv") })
        assertEquals(
            "this device has no H.265 encoder; use codec h264",
            messageOf { compose(timeline, encoders = setOf("h264", "aac"), options = mapOf("codec" to "h265")) },
        )
        assertEquals(
            "timeline.video must hold at least one clip",
            messageOf { compose(mapOf("audio" to listOf(mapOf("clips" to listOf(mapOf("src" to "/sdcard/a.mp4")))))) },
        )
    }

    @Test
    fun theOptionRulesOfTheCheckedOperations() {
        assertEquals("trim needs options.start, options.end or options.duration", messageOf { plan(MediaStudioOps.TRIM) })
        assertEquals("options.end and options.duration are exclusive", messageOf { plan(MediaStudioOps.TRIM, options = mapOf("end" to 2.0, "duration" to 1.0)) })
        assertEquals("options.end (1000) must be greater than options.start (1000)", messageOf { plan(MediaStudioOps.TRIM, options = mapOf("start" to 1000.0, "end" to 1000.0)) })
        assertEquals("options.start must be an integer, got 1.5", messageOf { plan(MediaStudioOps.TRIM, options = mapOf("start" to 1.5, "end" to 9.0)) })
        assertEquals("unknown option options.foo", messageOf { plan(MediaStudioOps.TRIM, options = mapOf("end" to 9.0, "foo" to 1.0)) })
        // A null value counts as absent, for unknown keys too. zh-CN: 值为 null 视为未提供, 未知键同样.
        plan(MediaStudioOps.TRIM, options = mapOf("end" to 9.0, "foo" to null, "start" to null))

        assertEquals("concat takes at least 2 inputs, got 1", messageOf { plan(MediaStudioOps.CONCAT) })
        assertEquals("trim takes exactly 1 input, got 2", messageOf { plan(MediaStudioOps.TRIM, inputs = listOf("/a.mp4", "/b.mp4"), options = mapOf("end" to 9.0)) })
        assertEquals("options.factor is required", messageOf { plan(MediaStudioOps.SPEED) })
        assertEquals("options.factor must be at least 0.25 and at most 8, got 9", messageOf { plan(MediaStudioOps.SPEED, options = mapOf("factor" to 9.0)) })
        assertEquals("options.codec must be one of h264, h265, got vp9", messageOf { plan(MediaStudioOps.TRANSCODE, options = mapOf("codec" to "vp9")) })
        assertEquals("transform needs one of options.width, height, scale, rotate, crop or flip", messageOf { plan(MediaStudioOps.TRANSFORM) })
        assertEquals("options.rotate must be a multiple of 90, got 45", messageOf { plan(MediaStudioOps.TRANSFORM, options = mapOf("rotate" to 45.0)) })
        assertEquals("options.scale and options.width / options.height are exclusive", messageOf { plan(MediaStudioOps.TRANSFORM, options = mapOf("scale" to 0.5, "width" to 640.0)) })
        assertEquals("options.crop.width is required", messageOf { plan(MediaStudioOps.TRANSFORM, options = mapOf("crop" to mapOf("height" to 100.0))) })
        assertEquals("unknown option options.audio.foo", messageOf { plan(MediaStudioOps.TRANSCODE, options = mapOf("audio" to mapOf("foo" to 1.0))) })
        plan(MediaStudioOps.TRANSFORM, options = mapOf("rotate" to -270.0, "flip" to "both", "crop" to mapOf("x" to 0.0, "width" to 64.0, "height" to 64.0)))
        plan(MediaStudioOps.TRANSCODE, options = mapOf("codec" to "h265", "frameRate" to 29.97, "audio" to mapOf("sampleRate" to 44_100.0, "channels" to 2.0)))
    }

    @Test
    fun advertisedEncodersAreCheckedWhenThePluginListsThem() {
        val noH265 = setOf("h264", "aac")
        assertEquals("this device has no H.265 encoder; use codec h264", messageOf { plan(MediaStudioOps.TRANSCODE, options = mapOf("codec" to "h265"), encoders = noH265) })
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.EXTRACT_AUDIO, options = mapOf("format" to "flac"), encoders = noH265) })
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { plan(MediaStudioOps.CONCAT, inputs = listOf("/a.mp4", "/b.mp4"), encoders = setOf("aac")) })
        // trim and removeAudio copy the samples, so no encoder is needed; no list skips the check.
        // zh-CN: trim 与 removeAudio 直接复制样本, 不需要编码器; 没有列表时跳过检查.
        plan(MediaStudioOps.TRIM, options = mapOf("end" to 9.0), encoders = emptySet())
        plan(MediaStudioOps.REMOVE_AUDIO, encoders = emptySet())
        plan(MediaStudioOps.TRANSCODE, options = mapOf("codec" to "h265"), encoders = null)
        assertTrue(MediaStudioRequests.isAudioOutput(MediaStudioOps.AUDIO_MIX))
        assertTrue(MediaStudioRequests.isAudioOutput(MediaStudioOps.EXTRACT_AUDIO))
        assertFalse(MediaStudioRequests.isAudioOutput(MediaStudioOps.REMOVE_AUDIO))
        assertFalse(MediaStudioRequests.isAudioOutput(MediaStudioOps.TO_GIF))
    }

    @Test
    fun overlayAndTheAudioOperationsNeedTheirEncoders() {
        val overlays = mapOf("overlays" to listOf(mapOf("type" to "text", "text" to "hi")))
        assertEquals(
            "this device has no H.265 encoder; use codec h264",
            messageOf { plan(MediaStudioOps.OVERLAY, options = overlays + ("codec" to "h265"), encoders = setOf("h264", "aac")) },
        )
        assertEquals("this device has no H.264 encoder", messageOf { plan(MediaStudioOps.OVERLAY, options = overlays, encoders = setOf("aac")) })
        val twoInputs = listOf("/a.wav", "/b.wav")
        assertEquals("this device has no AAC encoder", messageOf { plan(MediaStudioOps.AUDIO_MIX, inputs = twoInputs, encoders = setOf("h264")) })
        assertEquals(
            "this device has no FLAC encoder",
            messageOf { plan(MediaStudioOps.AUDIO_CONCAT, inputs = twoInputs, output = "/sdcard/x.flac", encoders = setOf("aac")) },
        )
        // WAV, frames, frame, thumbnail and toGif need no encoder. zh-CN: WAV, frames, frame, thumbnail 与 toGif 不需要编码器.
        plan(MediaStudioOps.AUDIO_VOLUME, inputs = listOf("/a.wav"), output = "/sdcard/x.wav", options = mapOf("gain" to 2.0), encoders = emptySet())
        plan(MediaStudioOps.FRAMES, options = mapOf("count" to 3.0), encoders = emptySet())
        plan(MediaStudioOps.THUMBNAIL, encoders = emptySet())
        plan(MediaStudioOps.TO_GIF, encoders = emptySet())

        // OGG needs the MediaMuxer of Android 10, checked first and even without an encoder list.
        // zh-CN: OGG 需要 Android 10 的 MediaMuxer, 最先检查, 没有编码器列表时也检查.
        val ogg = plan(MediaStudioOps.AUDIO_CONVERT, inputs = listOf("/a.wav"), options = mapOf("format" to "ogg"))
        assertEquals("ogg output needs Android 10 (API 29) or later", messageOf { MediaStudioRequests.checkEncoders(ogg, null, oggMuxer = false) })
        assertEquals("ogg output needs Android 10 (API 29) or later", messageOf { MediaStudioRequests.checkEncoders(ogg, setOf("aac"), oggMuxer = false) })
        assertEquals("this device has no Opus encoder", messageOf { MediaStudioRequests.checkEncoders(ogg, setOf("aac"), oggMuxer = true) })
        MediaStudioRequests.checkEncoders(ogg, setOf("opus"), oggMuxer = true)
        MediaStudioRequests.checkEncoders(plan(MediaStudioOps.AUDIO_SPEED, inputs = listOf("/a.wav"), options = mapOf("factor" to 2.0)), null, oggMuxer = false)
    }
}
