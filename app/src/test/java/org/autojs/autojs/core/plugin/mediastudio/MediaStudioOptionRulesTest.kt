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

/**
 * The option rules of the operations 3-Slate Studio froze in P2.3 - P2.5 (overlay; frames, frame, thumbnail, toGif;
 * the audio operations), copied from the plugin with its messages (board Q24, appendix B.1 - B.3). Values arrive as
 * [MediaStudioValues] leaves them: numbers as Double, arrays as lists, objects as maps.
 *
 * zh-CN: 3-Slate Studio 在 P2.3 - P2.5 冻结的操作 (overlay; frames, frame, thumbnail, toGif; 音频操作) 的选项规则, 照插件复制, 消息相同 (看板 Q24,
 * 附录 B.1 - B.3). 值按 [MediaStudioValues] 规整后的形式给出: 数字为 Double, 数组为列表, 对象为映射.
 */
class MediaStudioOptionRulesTest {

    private fun check(op: String, options: Map<String, Any?> = emptyMap(), inputs: Int = 1): String? =
        MediaStudioOptionRules.check(op, inputs, options)

    private fun failure(block: () -> Unit): MediaStudioPluginException = assertThrows(MediaStudioPluginException::class.java) { block() }

    private fun messageOf(block: () -> Unit): String = failure(block).error.message

    private fun invalid(expected: String, block: () -> Unit) {
        val error = failure(block)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, error.code)
        assertEquals(expected, error.error.message)
    }

    private fun limitExceeded(expected: String, block: () -> Unit) {
        val error = failure(block)
        assertEquals(MediaStudioErrorCodes.LIMIT_EXCEEDED, error.code)
        assertEquals(expected, error.error.message)
    }

    private fun overlay(vararg items: Map<String, Any?>, extra: Map<String, Any?> = emptyMap()) =
        check(MediaStudioOps.OVERLAY, mapOf("overlays" to items.toList()) + extra)

    private fun text(vararg entries: Pair<String, Any?>): Map<String, Any?> = mapOf("type" to "text", "text" to "hi") + entries

    private fun image(vararg entries: Pair<String, Any?>): Map<String, Any?> = mapOf("type" to "image", "src" to "/sdcard/logo.png") + entries

    @Test
    fun theOperationSets() {
        assertEquals(20, MediaStudioOptionRules.CHECKED_OPS.size)
        listOf(MediaStudioOps.SUBTITLES_PARSE, MediaStudioOps.SUBTITLES_WRITE, MediaStudioOps.AUDIO_PROBE)
            .forEach { assertFalse(it, it in MediaStudioOptionRules.CHECKED_OPS) }
        assertTrue(MediaStudioOptionRules.SINGLE_INPUT_OPS.all { it in MediaStudioOptionRules.CHECKED_OPS })
        invalid("overlay takes exactly 1 input, got 2") { check(MediaStudioOps.OVERLAY, inputs = 2) }
        invalid("audioSpeed takes exactly 1 input, got 0") { check(MediaStudioOps.AUDIO_SPEED, mapOf("factor" to 2.0), inputs = 0) }
        invalid("audioConcat takes at least 2 inputs, got 1") { check(MediaStudioOps.AUDIO_CONCAT) }
        invalid("audioMix takes at least 2 inputs, got 1") { check(MediaStudioOps.AUDIO_MIX) }
        limitExceeded("audioMix takes at most 16 inputs, got 17") { check(MediaStudioOps.AUDIO_MIX, inputs = 17) }
        assertEquals("m4a", check(MediaStudioOps.AUDIO_MIX, inputs = 16))
    }

    @Test
    fun overlaysAreCheckedOneByOne() {
        invalid("options.overlays is required") { check(MediaStudioOps.OVERLAY) }
        invalid("options.overlays must be an array of objects") { check(MediaStudioOps.OVERLAY, mapOf("overlays" to "hi")) }
        invalid("options.overlays must hold 1 to 64 overlays, got 0") { overlay() }
        invalid("options.overlays must hold 1 to 64 overlays, got 65") { overlay(*Array(65) { text() }) }
        invalid("options.overlays[0] must be an object") { check(MediaStudioOps.OVERLAY, mapOf("overlays" to listOf("hi"))) }
        invalid("options.overlays[0].type is required") { overlay(mapOf("text" to "hi")) }
        invalid("options.overlays[1].type must be one of text, image, got video") { overlay(text(), mapOf("type" to "video")) }
        invalid("unknown option options.overlays[0].foo") { overlay(text("foo" to 1.0)) }
        invalid("unknown option options.extra") { overlay(text(), extra = mapOf("extra" to true)) }
        invalid("options.codec must be one of h264, h265, got vp9") { overlay(text(), extra = mapOf("codec" to "vp9")) }
        assertNull(overlay(text(), image(), extra = mapOf("codec" to "h265", "bitRate" to 4_000_000.0)))
    }

    @Test
    fun textOverlays() {
        invalid("options.overlays[0].text is required") { overlay(mapOf("type" to "text")) }
        invalid("options.overlays[0].text must have 1 to 1000 characters, got 0") { overlay(text("text" to "")) }
        invalid("options.overlays[0].text must have 1 to 1000 characters, got 1001") { overlay(text("text" to "x".repeat(1001))) }
        invalid("options.overlays[0].font must be one of sans-serif, serif, monospace or an absolute font file path, got cursive") {
            overlay(text("font" to "cursive"))
        }
        invalid("options.overlays[0].fontSize must be greater than 0 and at most 1000, got 0") { overlay(text("fontSize" to 0.0)) }
        invalid("options.overlays[0].strokeWidth must be at least 0 and at most 100, got 101") { overlay(text("strokeWidth" to 101.0)) }
        invalid("options.overlays[0].shadowDx must be at least -100 and at most 100, got -101") { overlay(text("shadowDx" to -101.0)) }
        invalid("options.overlays[0].bold must be a boolean") { overlay(text("bold" to "yes")) }
        invalid("options.overlays[0].align must be one of left, center, right, got justify") { overlay(text("align" to "justify")) }
        overlay(
            text(
                "font" to "/system/fonts/Roboto-Regular.ttf", "fontSize" to 36.5, "stroke" to "#80FFFFFF", "strokeWidth" to 2.0,
                "shadow" to "Black", "shadowRadius" to 3.0, "shadowDx" to -2.0, "shadowDy" to 2.0, "bold" to true, "italic" to false,
                "color" to "#f00", "align" to "left", "x" to "50%", "y" to -10.0, "anchor" to "bottom-right", "alpha" to 0.5,
                "from" to 1000.0, "to" to 3000.0,
            ),
        )
    }

    @Test
    fun colors() {
        invalid("options.overlays[0].color must be #RGB, #RRGGBB, #AARRGGBB, a color name or an ARGB integer, got #12") {
            overlay(text("color" to "#12"))
        }
        invalid("options.overlays[0].stroke must be #RGB, #RRGGBB, #AARRGGBB, a color name or an ARGB integer, got orange") {
            overlay(text("stroke" to "orange"))
        }
        invalid("options.overlays[0].color as a number must be an ARGB integer, got 1.5") { overlay(text("color" to 1.5)) }
        invalid("options.overlays[0].color as a number must be an ARGB integer, got 4294967296") { overlay(text("color" to 4_294_967_296.0)) }
        invalid("options.overlays[0].color must be a number") { overlay(text("color" to true)) }
        overlay(text("color" to 0xFF00FF00L.toDouble()), text("color" to -16_777_216.0), text("color" to " #FF00ff00 "), text("color" to "Transparent"))
        assertTrue(MediaStudioOptionRules.isColor("#abc"))
        assertFalse(MediaStudioOptionRules.isColor("#abcd"))
        assertFalse(MediaStudioOptionRules.isColor("#ggg"))
    }

    @Test
    fun imageOverlaysAndPlacement() {
        invalid("options.overlays[0].src is required") { overlay(mapOf("type" to "image")) }
        invalid("options.overlays[0].src must be an absolute path, got logo.png") { overlay(image("src" to "logo.png")) }
        invalid("options.overlays[0].scale must be greater than 0 and at most 8, got 0") { overlay(image("scale" to 0.0)) }
        invalid("options.overlays[0].scale and options.overlays[0].width / options.overlays[0].height are exclusive") {
            overlay(image("scale" to 0.5, "height" to "10%"))
        }
        invalid("options.overlays[0].width must be greater than 0 and at most 16384 px, got 0") { overlay(image("width" to 0.0)) }
        invalid("options.overlays[0].height must be greater than 0 and at most 1000%, got 0%") { overlay(image("height" to "0%")) }
        invalid("options.overlays[0].x must be a number of pixels or a percentage like \"50%\", got 50") { overlay(image("x" to "50")) }
        invalid("options.overlays[0].x must be a number of pixels or a percentage like \"50%\", got abc%") { overlay(image("x" to "abc%")) }
        invalid("options.overlays[0].x must be at least -1000% and at most 1000%, got 2000%") { overlay(image("x" to "2000%")) }
        invalid("options.overlays[0].y must be at least -16384 px and at most 16384 px, got -20000") { overlay(image("y" to -20_000.0)) }
        invalid("options.overlays[0].to (1000) must be greater than options.overlays[0].from (1000)") { overlay(image("from" to 1000.0, "to" to 1000.0)) }
        invalid("options.overlays[0].from must be an integer, got 0.5") { overlay(image("from" to 0.5)) }
        invalid("options.overlays[0].anchor must be one of center, top-left, top, top-right, left, right, bottom-left, bottom, bottom-right, got middle") {
            overlay(image("anchor" to "middle"))
        }
        invalid("options.overlays[0].alpha must be at least 0 and at most 1, got 1.5") { overlay(image("alpha" to 1.5)) }
        overlay(image("width" to " 25 % ", "x" to -16_384.0, "y" to "-1000%", "to" to 1.0), image("scale" to 8.0), image("width" to 320.0, "height" to 180.0))
    }

    @Test
    fun framesTakePointsOrARange() {
        invalid("frames needs options.at, times, every or count") { check(MediaStudioOps.FRAMES) }
        invalid("options.at and options.times are exclusive") { check(MediaStudioOps.FRAMES, mapOf("at" to 0.0, "times" to listOf(1.0))) }
        invalid("options.at and options.every / options.count are exclusive") { check(MediaStudioOps.FRAMES, mapOf("at" to 0.0, "count" to 2.0)) }
        invalid("options.times and options.every / options.count are exclusive") { check(MediaStudioOps.FRAMES, mapOf("times" to listOf(1.0), "every" to 500.0)) }
        invalid("options.start and options.end apply to options.every and options.count only") { check(MediaStudioOps.FRAMES, mapOf("at" to 0.0, "end" to 9.0)) }
        invalid("options.end (1000) must be greater than options.start (2000)") {
            check(MediaStudioOps.FRAMES, mapOf("every" to 500.0, "start" to 2000.0, "end" to 1000.0))
        }
        invalid("options.end (1000) must be greater than options.start (1000.5)") {
            check(MediaStudioOps.FRAMES, mapOf("count" to 2.0, "start" to 1000.5, "end" to 1000.0))
        }
        invalid("options.end must be greater than 0 and at most 9007199254740992, got 0") { check(MediaStudioOps.FRAMES, mapOf("count" to 2.0, "end" to 0.0)) }
        invalid("options.every must be at least 1 and at most 9007199254740992, got 0.5") { check(MediaStudioOps.FRAMES, mapOf("every" to 0.5)) }
        invalid("options.count must be an integer, got 2.5") { check(MediaStudioOps.FRAMES, mapOf("count" to 2.5)) }
        limitExceeded("options.count is 1001, at most 1000 frames") { check(MediaStudioOps.FRAMES, mapOf("count" to 1001.0)) }
        invalid("options.times must hold at least 1 time") { check(MediaStudioOps.FRAMES, mapOf("times" to emptyList<Double>())) }
        limitExceeded("options.times holds 1001 times, at most 1000") { check(MediaStudioOps.FRAMES, mapOf("times" to List(1001) { it.toDouble() })) }
        invalid("options.times[1] must be at least 0 and at most 9007199254740992, got -1") { check(MediaStudioOps.FRAMES, mapOf("times" to listOf(0.0, -1.0))) }
        invalid("options.times[0] must be a finite number") { check(MediaStudioOps.FRAMES, mapOf("times" to listOf("a"))) }
        invalid("options.times[0] must be a finite number") { check(MediaStudioOps.FRAMES, mapOf("times" to listOf(Double.NaN))) }
        invalid("options.times must be an array of numbers") { check(MediaStudioOps.FRAMES, mapOf("times" to 1.0)) }
        assertEquals("png", check(MediaStudioOps.FRAMES, mapOf("times" to listOf(0.0, 1500.5))))
        assertEquals("jpg", check(MediaStudioOps.FRAMES, mapOf("every" to 1000.0, "start" to 500.0, "end" to 9000.0, "format" to "jpeg", "quality" to 80.0, "width" to 320.0)))
        assertEquals("png", check(MediaStudioOps.FRAMES, mapOf("count" to 1000.0, "at" to null)))
    }

    /**
     * Script arrays reach the rules as [MediaStudioValues] normalizes them: integral numbers as `LongArray`, numbers with a
     * fraction as `DoubleArray` (3-Slate Studio Q53 (a): `video.frames(src, { times: [500, 1500, 2500] })` was refused
     * with "options.times must be an array of numbers").
     * zh-CN: 脚本数组按 [MediaStudioValues] 规整后的形态到达规则: 整数为 `LongArray`, 含小数为 `DoubleArray` (3-Slate Studio Q53 (a):
     * `video.frames(src, { times: [500, 1500, 2500] })` 曾被报 "options.times must be an array of numbers").
     */
    @Test
    fun framesTakeTheNormalizedNumberArrays() {
        fun normalized(vararg entries: Pair<String, Any?>) = MediaStudioValues.normalizeMap(mapOf(*entries), "options")
        val integral = normalized("times" to listOf(500, 1500, 2500))
        assertTrue(integral["times"] is LongArray)
        assertEquals("png", check(MediaStudioOps.FRAMES, integral))
        val fractional = normalized("times" to listOf(0, 1500.5), "format" to "jpg")
        assertTrue(fractional["times"] is DoubleArray)
        assertEquals("jpg", check(MediaStudioOps.FRAMES, fractional))
        assertEquals("png", check(MediaStudioOps.FRAMES, mapOf("times" to longArrayOf(0L))))
        assertEquals("png", check(MediaStudioOps.FRAMES, mapOf("times" to doubleArrayOf(0.5))))
        assertEquals("png", check(MediaStudioOps.FRAMES, mapOf("times" to intArrayOf(1, 2))))
        assertEquals("png", check(MediaStudioOps.FRAMES, mapOf("times" to arrayOf<Any>(1.0, 2L))))
        // The same bounds and messages as for lists. zh-CN: 与列表相同的范围与消息.
        invalid("options.times[1] must be at least 0 and at most 9007199254740992, got -1") { check(MediaStudioOps.FRAMES, normalized("times" to listOf(0, -1))) }
        invalid("options.times[1] must be at least 0 and at most 9007199254740992, got -0.5") { check(MediaStudioOps.FRAMES, mapOf("times" to doubleArrayOf(0.0, -0.5))) }
        invalid("options.times[0] must be a finite number") { check(MediaStudioOps.FRAMES, mapOf("times" to doubleArrayOf(Double.POSITIVE_INFINITY))) }
        invalid("options.times[0] must be a finite number") { check(MediaStudioOps.FRAMES, normalized("times" to listOf("a"))) }
        invalid("options.times[0] must be a finite number") { check(MediaStudioOps.FRAMES, normalized("times" to listOf(true))) }
        invalid("options.times must hold at least 1 time") { check(MediaStudioOps.FRAMES, mapOf("times" to LongArray(0))) }
        limitExceeded("options.times holds 1001 times, at most 1000") { check(MediaStudioOps.FRAMES, normalized("times" to List(1001) { it })) }
        invalid("options.at and options.times are exclusive") { check(MediaStudioOps.FRAMES, normalized("at" to 0, "times" to listOf(1))) }
    }

    @Test
    fun stillImages() {
        invalid("options.at is required") { check(MediaStudioOps.FRAME) }
        invalid("options.at must be at least 0 and at most 9007199254740992, got -1") { check(MediaStudioOps.FRAME, mapOf("at" to -1.0)) }
        invalid("options.format must be one of png, jpg, jpeg, got webp") { check(MediaStudioOps.FRAME, mapOf("at" to 0.0, "format" to "webp")) }
        invalid("options.quality applies to jpg only") { check(MediaStudioOps.FRAME, mapOf("at" to 0.0, "quality" to 80.0)) }
        invalid("options.quality must be between 1 and 100, got 0") { check(MediaStudioOps.THUMBNAIL, mapOf("quality" to 0.0)) }
        invalid("options.width must be between 16 and 8192, got 8") { check(MediaStudioOps.THUMBNAIL, mapOf("width" to 8.0)) }
        invalid("unknown option options.height") { check(MediaStudioOps.THUMBNAIL, mapOf("height" to 90.0)) }
        assertEquals("png", check(MediaStudioOps.FRAME, mapOf("at" to 1500.5)))
        assertEquals("jpg", check(MediaStudioOps.FRAME, mapOf("at" to 0.0, "format" to "jpg", "quality" to 100.0)))
        assertEquals("jpg", check(MediaStudioOps.THUMBNAIL))
        assertEquals("png", check(MediaStudioOps.THUMBNAIL, mapOf("at" to 2000.0, "format" to "png", "width" to 16.0)))
        assertEquals("jpg", MediaStudioOptionRules.imageFormatOf("JPEG"))
        assertNull(MediaStudioOptionRules.imageFormatOf("webp"))
    }

    @Test
    fun gifs() {
        invalid("options.end must be greater than 0 and at most 9007199254740992, got 0") { check(MediaStudioOps.TO_GIF, mapOf("end" to 0.0)) }
        invalid("options.end (1000) must be greater than options.start (2000)") { check(MediaStudioOps.TO_GIF, mapOf("start" to 2000.0, "end" to 1000.0)) }
        invalid("options.fps must be between 1 and 50, got 60") { check(MediaStudioOps.TO_GIF, mapOf("fps" to 60.0)) }
        invalid("options.width must be between 16 and 8192, got 9000") { check(MediaStudioOps.TO_GIF, mapOf("width" to 9000.0)) }
        invalid("options.loop must be a boolean or an integer") { check(MediaStudioOps.TO_GIF, mapOf("loop" to "forever")) }
        invalid("options.loop must be between 0 and 65535, got 70000") { check(MediaStudioOps.TO_GIF, mapOf("loop" to 70_000.0)) }
        invalid("options.dither must be a boolean") { check(MediaStudioOps.TO_GIF, mapOf("dither" to 1.0)) }
        // At most 600 frames when the range is known before decoding. zh-CN: 解码前已知范围时最多 600 帧.
        limitExceeded("toGif would write 610 frames, at most 600; shorten options.start - options.end or lower options.fps") {
            check(MediaStudioOps.TO_GIF, mapOf("end" to 61_000.0))
        }
        limitExceeded("toGif would write 601 frames, at most 600; shorten options.start - options.end or lower options.fps") {
            check(MediaStudioOps.TO_GIF, mapOf("start" to 1000.0, "end" to 13_001.0, "fps" to 50.0))
        }
        assertNull(check(MediaStudioOps.TO_GIF, mapOf("end" to 60_000.0)))
        assertNull(check(MediaStudioOps.TO_GIF, mapOf("start" to 500.0, "end" to 2500.0, "fps" to 25.0, "width" to 480.0, "loop" to true, "dither" to false)))
        assertNull(check(MediaStudioOps.TO_GIF, mapOf("loop" to 3.0)))
        assertEquals(1, MediaStudioOptionRules.gifFrameCount(0.0, 1.0, 1))
        assertEquals(20, MediaStudioOptionRules.gifFrameCount(0.0, 2000.0, 10))
    }

    @Test
    fun audioTrimConcatConvertAndSpeed() {
        invalid("audioTrim needs options.start, options.end or options.duration") { check(MediaStudioOps.AUDIO_TRIM) }
        invalid("options.end and options.duration are exclusive") { check(MediaStudioOps.AUDIO_TRIM, mapOf("end" to 2.0, "duration" to 1.0)) }
        assertEquals("m4a", check(MediaStudioOps.AUDIO_TRIM, mapOf("start" to 1000.0, "duration" to 2000.0)))
        assertEquals("flac", check(MediaStudioOps.AUDIO_CONCAT, mapOf("format" to "flac", "sampleRate" to 44_100.0, "channels" to 1.0), inputs = 3))
        invalid("options.channels must be between 1 and 2, got 6") { check(MediaStudioOps.AUDIO_CONCAT, mapOf("channels" to 6.0), inputs = 2) }
        invalid("audioConvert needs options.format or an output ending with .m4a, .wav, .flac, .ogg") { check(MediaStudioOps.AUDIO_CONVERT) }
        invalid("options.format must be one of m4a, wav, flac, ogg, got mp3") { check(MediaStudioOps.AUDIO_CONVERT, mapOf("format" to "mp3")) }
        invalid("options.sampleRate must be one of 8000, 12000, 16000, 24000, 48000, got 44100") {
            check(MediaStudioOps.AUDIO_CONVERT, mapOf("format" to "ogg", "sampleRate" to 44_100.0))
        }
        invalid("options.bitRate does not apply to lossless flac") { check(MediaStudioOps.AUDIO_CONVERT, mapOf("format" to "flac", "bitRate" to 128_000.0)) }
        invalid("options.bitRate must be between 8000 and 512000, got 1000") { check(MediaStudioOps.AUDIO_CONVERT, mapOf("format" to "m4a", "bitRate" to 1000.0)) }
        assertEquals("ogg", check(MediaStudioOps.AUDIO_CONVERT, mapOf("format" to "ogg", "sampleRate" to 48_000.0, "bitRate" to 96_000.0)))
        invalid("options.factor is required") { check(MediaStudioOps.AUDIO_SPEED) }
        invalid("options.factor must be at least 0.25 and at most 8, got 0.2") { check(MediaStudioOps.AUDIO_SPEED, mapOf("factor" to 0.2)) }
        invalid("options.keepPitch must be a boolean") { check(MediaStudioOps.AUDIO_SPEED, mapOf("factor" to 2.0, "keepPitch" to "no")) }
        assertEquals("wav", check(MediaStudioOps.AUDIO_SPEED, mapOf("factor" to 0.5, "keepPitch" to false, "format" to "wav")))
    }

    @Test
    fun audioMixTracks() {
        invalid("options.tracks has 1 entries for 2 inputs") { check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to listOf(emptyMap<String, Any?>())), inputs = 2) }
        invalid("options.tracks must be an array of objects") { check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to 1.0), inputs = 2) }
        invalid("options.tracks[1] must be an object") { check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to listOf(emptyMap<String, Any?>(), 1.0)), inputs = 2) }
        invalid("options.tracks[0].volume must be at least 0 and at most 16, got 17") {
            check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to listOf(mapOf("volume" to 17.0), emptyMap())), inputs = 2)
        }
        invalid("options.tracks[1].at must be an integer, got 0.5") {
            check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to listOf(emptyMap(), mapOf("at" to 0.5))), inputs = 2)
        }
        invalid("unknown option options.tracks[1].pan") {
            check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to listOf(emptyMap(), mapOf("pan" to 1.0))), inputs = 2)
        }
        val tracks = listOf(mapOf("volume" to 0.5), mapOf("at" to 4000.0, "volume" to null), emptyMap())
        assertEquals("m4a", check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to tracks), inputs = 3))
        assertEquals("wav", check(MediaStudioOps.AUDIO_MIX, mapOf("tracks" to null, "format" to "wav"), inputs = 2))
    }

    @Test
    fun audioVolume() {
        invalid("audioVolume needs options.gain, normalize, fadeIn or fadeOut") { check(MediaStudioOps.AUDIO_VOLUME) }
        // normalize false and a zero fade are no change. zh-CN: normalize 为 false 与淡入淡出为 0 都表示不改变.
        invalid("audioVolume needs options.gain, normalize, fadeIn or fadeOut") {
            check(MediaStudioOps.AUDIO_VOLUME, mapOf("normalize" to false, "fadeIn" to 0.0, "fadeOut" to 0.0))
        }
        invalid("options.gain and options.normalize are exclusive") { check(MediaStudioOps.AUDIO_VOLUME, mapOf("gain" to 2.0, "normalize" to true)) }
        invalid("options.gain and options.normalize are exclusive") { check(MediaStudioOps.AUDIO_VOLUME, mapOf("gain" to 2.0, "normalize" to -3.0)) }
        invalid("options.gain must be at least 0 and at most 16, got 20") { check(MediaStudioOps.AUDIO_VOLUME, mapOf("gain" to 20.0)) }
        invalid("options.normalize must be at least -60 and at most 0, got -70") { check(MediaStudioOps.AUDIO_VOLUME, mapOf("normalize" to -70.0)) }
        invalid("options.normalize must be a boolean or a number") { check(MediaStudioOps.AUDIO_VOLUME, mapOf("normalize" to "peak")) }
        invalid("options.fadeIn must be an integer, got 0.5") { check(MediaStudioOps.AUDIO_VOLUME, mapOf("fadeIn" to 0.5)) }
        assertEquals("m4a", check(MediaStudioOps.AUDIO_VOLUME, mapOf("gain" to 2.0, "normalize" to false, "fadeOut" to 3000.0)))
        assertEquals("m4a", check(MediaStudioOps.AUDIO_VOLUME, mapOf("normalize" to true)))
        assertEquals("flac", check(MediaStudioOps.AUDIO_VOLUME, mapOf("normalize" to -1.0, "fadeIn" to 500.0, "format" to "flac")))
        assertEquals("m4a", check(MediaStudioOps.AUDIO_VOLUME, mapOf("gain" to 0.0)))
    }

    private fun compose(timeline: Map<String, Any?>?, options: Map<String, Any?> = emptyMap()): String? =
        MediaStudioOptionRules.check(MediaStudioOps.COMPOSE, 0, options, timeline)

    private fun clip(src: String, vararg entries: Pair<String, Any?>): Map<String, Any?> = mapOf("src" to src) + entries

    private fun track(vararg clips: Map<String, Any?>): Map<String, Any?> = mapOf("clips" to clips.toList())

    @Test
    fun composeTimelines() {
        // Plugin `core/Timeline.kt` (P3.1 / P3.2, appendix B.4): messages name the field path from `timeline.`.
        // zh-CN: 插件 `core/Timeline.kt` (P3.1 / P3.2, 附录 B.4): 消息给出自 `timeline.` 起的字段路径.
        val a = "/sdcard/Movies/a.mp4"
        val b = "/sdcard/Movies/b.mp4"
        val music = "/sdcard/Music/bgm.m4a"
        val full = mapOf(
            "width" to 1280.0, "height" to 720.0, "frameRate" to 30.0, "background" to "#202020",
            "video" to listOf(
                track(
                    clip(a, "start" to 1000.0, "end" to 5000.0, "speed" to 2.0, "volume" to 0.5),
                    clip(
                        b,
                        "transition" to mapOf("type" to "wipe", "duration" to 800.0, "direction" to "up"),
                        "transform" to mapOf(
                            "scale" to 1.5, "rotate" to -90.0, "flip" to "horizontal", "fit" to "cover",
                            "crop" to mapOf("x" to 0.0, "y" to 10.0, "width" to 640.0, "height" to 360.0),
                        ),
                    ),
                ),
                track(clip(a, "at" to 2000.0)),
            ),
            "audio" to listOf(track(clip(music, "volume" to 0.8, "fadeIn" to 500.0, "fadeOut" to 500.0))),
            "overlays" to listOf(text("from" to 0.0, "to" to 2000.0)),
        )
        assertNull(compose(full, mapOf("codec" to "h265", "bitRate" to 4_000_000.0)))
        assertEquals(listOf(a, b, music), MediaStudioOptionRules.timelineSources(full))
        assertNull(compose(mapOf("video" to listOf(track(clip(a))))))
        // An empty overlay array is no overlays (the Studio editor may save one). zh-CN: 空叠加数组表示没有叠加.
        assertNull(compose(mapOf("video" to listOf(track(clip(a))), "overlays" to emptyList<Any>())))

        invalid("timeline is required") { compose(null) }
        invalid("timeline.video must hold at least one clip") { compose(mapOf("audio" to listOf(track(clip(music))))) }
        invalid("timeline.video[0].clips is required") { compose(mapOf("video" to listOf(emptyMap<String, Any?>()))) }
        invalid("timeline.video[0].clips[1].src must be an absolute path, got b.mp4") { compose(mapOf("video" to listOf(track(clip(a), clip("b.mp4"))))) }
        invalid("timeline.video[0].clips[1].transition.duration must be between 100 and 3000, got 50") {
            compose(mapOf("video" to listOf(track(clip(a), clip(b, "transition" to mapOf("type" to "fade", "duration" to 50.0))))))
        }
        invalid("timeline.video[0].clips[1].transition.type must be one of cut, fade, dissolve, slide, wipe, zoom, blur, got spin") {
            compose(mapOf("video" to listOf(track(clip(a), clip(b, "transition" to mapOf("type" to "spin"))))))
        }
        invalid("timeline.video[0].clips[1].transition.direction applies to slide and wipe only") {
            compose(mapOf("video" to listOf(track(clip(a), clip(b, "transition" to mapOf("type" to "zoom", "direction" to "up"))))))
        }
        invalid("timeline.video[0].clips[0].transform.rotate must be a multiple of 90, got 45") {
            compose(mapOf("video" to listOf(track(clip(a, "transform" to mapOf("rotate" to 45.0))))))
        }
        invalid("timeline.video[0].clips[0].transform.crop.width is required") {
            compose(mapOf("video" to listOf(track(clip(a, "transform" to mapOf("crop" to mapOf("x" to 1.0)))))))
        }
        invalid("timeline.audio[0].clips[0].end (1000) must be greater than timeline.audio[0].clips[0].start (1000)") {
            compose(mapOf("video" to listOf(track(clip(a))), "audio" to listOf(track(clip(music, "start" to 1000.0, "end" to 1000.0)))))
        }
        invalid("timeline.overlays[0].type is required") { compose(mapOf("video" to listOf(track(clip(a))), "overlays" to listOf(mapOf("text" to "hi")))) }
        // timeline.subtitles (plugin P3.3): src or cues, and a style without encoding keys. zh-CN: src 或 cues, 以及不含编码键的样式.
        compose(mapOf("video" to listOf(track(clip(a))), "subtitles" to mapOf("src" to "/sdcard/a.srt", "style" to mapOf("fontSize" to 40.0, "align" to "top"))))
        invalid("timeline.subtitles must be an object") { compose(mapOf("video" to listOf(track(clip(a))), "subtitles" to "/sdcard/a.srt")) }
        invalid("timeline.subtitles needs timeline.subtitles.src or timeline.subtitles.cues") {
            compose(mapOf("video" to listOf(track(clip(a))), "subtitles" to mapOf("style" to mapOf("fontSize" to 40.0))))
        }
        invalid("unknown option timeline.subtitles.style.codec") {
            compose(mapOf("video" to listOf(track(clip(a))), "subtitles" to mapOf("src" to "/sdcard/a.srt", "style" to mapOf("codec" to "h264"))))
        }
        invalid("unknown option timeline.video[0].clips[0].fadeIn") { compose(mapOf("video" to listOf(track(clip(a, "fadeIn" to 100.0))))) }
        invalid("unknown option timeline.tracks") { compose(mapOf("video" to listOf(track(clip(a))), "tracks" to 1.0)) }
        invalid("timeline.frameRate must be between 1 and 120, got 240") { compose(mapOf("video" to listOf(track(clip(a))), "frameRate" to 240.0)) }
        invalid("timeline.background must be #RGB, #RRGGBB, #AARRGGBB, a color name or an ARGB integer, got dusk") {
            compose(mapOf("video" to listOf(track(clip(a))), "background" to "dusk"))
        }
        // The timeline comes first, then the two options. zh-CN: 先时间线, 后两个选项.
        invalid("options.codec must be one of h264, h265, got vp9") { compose(mapOf("video" to listOf(track(clip(a)))), mapOf("codec" to "vp9")) }
        invalid("unknown option options.width") { compose(mapOf("video" to listOf(track(clip(a)))), mapOf("width" to 640.0)) }
        compose(mapOf("video" to List(8) { track(clip(a)) }, "audio" to List(16) { track(clip(music)) }))
        limitExceeded("timeline.video holds 9 tracks, at most 8") { compose(mapOf("video" to List(9) { track(clip(a)) })) }
        limitExceeded("timeline.audio holds 17 tracks, at most 16") {
            compose(mapOf("video" to listOf(track(clip(a))), "audio" to List(17) { track(clip(music)) }))
        }
        limitExceeded("the timeline holds 257 clips, at most 256") {
            compose(mapOf("video" to listOf(track(*Array(200) { clip(a) })), "audio" to listOf(track(*Array(57) { clip(music) }))))
        }
    }

    @Test
    fun messagesPrintExactIntegersUpTo2Pow53() {
        val reader = MediaStudioOptionRules.OptionReader(emptyMap(), "options.")
        assertEquals("9007199254740992", reader.format(9_007_199_254_740_992.0))
        assertEquals("1.0E16", reader.format(1e16))
        assertEquals("-3", reader.format(-3.0))
        assertEquals("1.5", reader.format(1.5))
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, failure { check(MediaStudioOps.FRAME, mapOf("at" to Double.POSITIVE_INFINITY)) }.code)
        assertEquals("options.at must be a finite number", messageOf { check(MediaStudioOps.FRAME, mapOf("at" to Double.POSITIVE_INFINITY)) })
    }

    private fun cue(start: Double = 0.0, end: Double = 1000.0, text: String = "x"): Map<String, Any?> = mapOf("start" to start, "end" to end, "text" to text)

    @Test
    fun burnSubtitles() {
        // Plugin P3.3 (core/SubtitleOptions.kt). zh-CN: 插件 P3.3 (core/SubtitleOptions.kt).
        val op = MediaStudioOps.BURN_SUBTITLES
        assertEquals(null, check(op, mapOf("subtitles" to "/sdcard/a.srt", "style" to mapOf("fontSize" to 40.0, "codec" to "h265", "marginV" to "3%", "background" to "#80000000"))))
        assertEquals(null, check(op, mapOf("cues" to listOf(cue(), cue(500.0, 1500.0, "<i>y</i>")))))
        invalid("burnSubtitles takes exactly 1 input, got 2") { check(op, mapOf("subtitles" to "/sdcard/a.srt"), inputs = 2) }
        invalid("burnSubtitles needs options.subtitles or options.cues") { check(op) }
        invalid("options.subtitles and options.cues are exclusive") { check(op, mapOf("subtitles" to "/sdcard/a.srt", "cues" to listOf(cue()))) }
        invalid("options.subtitles must be an absolute path, got a.srt") { check(op, mapOf("subtitles" to "a.srt")) }
        invalid("options.cues must hold at least 1 cue") { check(op, mapOf("cues" to emptyList<Any>())) }
        invalid("options.cues[0].end (1000) must be greater than options.cues[0].start (1000)") { check(op, mapOf("cues" to listOf(cue(1000.0, 1000.0)))) }
        invalid("options.cues[1].text must have 1 to 1000 characters and not be blank, got 1") { check(op, mapOf("cues" to listOf(cue(), cue(text = " ")))) }
        invalid("unknown option options.cues[0].style") { check(op, mapOf("cues" to listOf(cue() + ("style" to "x")))) }
        limitExceeded("options.cues holds 10001 cues, at most 10000") { check(op, mapOf("cues" to List(10_001) { cue() })) }
        invalid("options.style.align must be one of center, top-left, top, top-right, left, right, bottom-left, bottom, bottom-right, got middle") {
            check(op, mapOf("subtitles" to "/sdcard/a.srt", "style" to mapOf("align" to "middle")))
        }
        invalid("options.style.marginV must be at least 0% and at most 50%, got 60%") { check(op, mapOf("subtitles" to "/sdcard/a.srt", "style" to mapOf("marginV" to "60%"))) }
        invalid("options.style.marginH must be at least 0 px and at most 4096 px, got 5000") { check(op, mapOf("subtitles" to "/sdcard/a.srt", "style" to mapOf("marginH" to 5000.0))) }
        invalid("unknown option options.style.text") { check(op, mapOf("subtitles" to "/sdcard/a.srt", "style" to mapOf("text" to "x"))) }
        invalid("unknown option options.format") { check(op, mapOf("subtitles" to "/sdcard/a.srt", "format" to "srt")) }
    }

}
