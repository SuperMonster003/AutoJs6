package org.autojs.autojs.core.plugin.mediastudio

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
 * `3-slate-p2-notes.md`, section 2): the envelope, absolute paths, the output extension, the option rules of the seven
 * P2.1 operations, the default output of roadmap D14 and the advertised encoders; other operations pass their options
 * through unchecked (board Q24).
 *
 * zh-CN: 宿主调用插件前的 submit 检查 (3-Slate Studio 路线图 P1.3; 插件交接笔记 `3-slate-p2-notes.md` 第 2 节): 外层字段, 绝对路径, 输出扩展名,
 * P2.1 七个操作的选项规则, 路线图 D14 的默认输出与声明的编码器; 其他操作的选项原样透传 (看板 Q24).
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
    fun uncheckedOperationsPassTheirOptionsThrough() {
        // Board Q24: the plugin judges the options of operations P2.1 has not frozen and fills their default output.
        // zh-CN: 看板 Q24: P2.1 尚未冻结的操作由插件判断选项并填写默认输出.
        val overlay = plan(MediaStudioOps.OVERLAY, options = mapOf("overlays" to listOf(mapOf("text" to "hi")), "anything" to true, "absent" to null))
        assertNull(overlay.output)
        assertEquals(mapOf("overlays" to listOf(mapOf("text" to "hi")), "anything" to true), overlay.options)
        // A frames output may name a directory; other unchecked outputs still must be absolute files.
        // zh-CN: frames 的输出可以是目录; 其他未校验操作的输出仍须为绝对文件路径.
        assertEquals("/sdcard/frames/", plan(MediaStudioOps.FRAMES, output = "/sdcard/frames/").output)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { plan(MediaStudioOps.TO_GIF, output = "/sdcard/gif/") })
        // Unchecked outputs keep any extension. zh-CN: 未校验操作的输出保留任意扩展名.
        assertEquals("/sdcard/out.gif", plan(MediaStudioOps.TO_GIF, output = "/sdcard/out.gif").output)
        val compose = MediaStudioRequests.plan(
            MediaStudioOps.COMPOSE, emptyList(), null, emptyMap(), "token", "/s", { false },
            timeline = mapOf("clips" to listOf(mapOf("src" to "/a.mp4"))), registerMedia = false,
        )
        assertEquals(emptyList<String>(), compose.inputs)
        assertFalse(compose.registerMedia)
        assertEquals(mapOf("clips" to listOf(mapOf("src" to "/a.mp4"))), compose.timeline)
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
    }
}
