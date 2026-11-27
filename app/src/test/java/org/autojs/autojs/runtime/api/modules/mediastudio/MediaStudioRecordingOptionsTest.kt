package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptCapabilities
import org.autojs.autojs.core.record.AudioOutputFormat
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.RecordingOptions
import org.autojs.autojs.core.record.VideoEncoderLimits
import org.autojs.autojs.core.record.VideoEncoderSource
import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.TimeZone

/**
 * The options, defaults, outputs and errors of `video.record` / `audio.record` (3-Slate Studio roadmap P1.3, Q1 defaults,
 * D14 paths) and their capability declarations (D27).
 *
 * zh-CN: `video.record` / `audio.record` 的选项, 默认值, 输出与错误 (3-Slate Studio 路线图 P1.3, Q1 默认值, D14 路径) 及能力声明 (D27).
 */
class MediaStudioRecordingOptionsTest {

    private companion object {
        /** No encoder: the default falls back to even numbers. zh-CN: 没有编码器: 默认值退回偶数. */
        val NO_ENCODERS = VideoEncoderSource { _, _, _ -> emptyList() }

        /** One encoder aligned to 16 x 16, up to 1920 x 1920. zh-CN: 一个 16 x 16 对齐, 最大 1920 x 1920 的编码器. */
        val ALIGNED_16 = VideoEncoderSource { _, _, _ ->
            listOf(VideoEncoderLimits("c2.test.avc.encoder", 16, 16, 128..1920, 128..1920) { w, h -> w % 16 == 0 && h % 16 == 0 && w <= 1920 && h <= 1920 })
        }
    }

    @Test
    fun screenDefaultsFollowTheEncoders() {
        val options = MediaStudioRecordingOptions.screen(emptyMap(), 720, 1650, ALIGNED_16)
        assertEquals(720, options.width)
        assertEquals(1648, options.height)
        val scaled = MediaStudioRecordingOptions.screen(emptyMap(), 1440, 3200, ALIGNED_16)
        assertEquals(864, scaled.width)
        assertEquals(1920, scaled.height)
        val explicit = MediaStudioRecordingOptions.screen(mapOf("width" to 720.0, "height" to 1650.0), 720, 1650, ALIGNED_16)
        assertEquals(1650, explicit.height)
    }

    private fun codeOf(block: () -> Unit): String = assertThrows(MediaStudioPluginException::class.java) { block() }.code

    private fun messageOf(block: () -> Unit): String = assertThrows(MediaStudioPluginException::class.java) { block() }.error.message

    @Test
    fun screenDefaultsComeFromTheCaptureSize() {
        val options = MediaStudioRecordingOptions.screen(emptyMap(), 1081, 2401, NO_ENCODERS)
        assertEquals(1080, options.width)
        assertEquals(2400, options.height)
        assertEquals(RecordingOptions.DEFAULT_FRAME_RATE, options.frameRate)
        assertEquals(RecordingOptions.DEFAULT_VIDEO_BIT_RATE, options.bitRate)
        assertNull(options.audio)
        assertEquals(0L, options.maxDurationMillis)
        val explicit = MediaStudioRecordingOptions.screen(mapOf("width" to 720.0, "height" to 1280.0, "frameRate" to 60.0, "maxDuration" to 10_000.0), 1080, 2400, NO_ENCODERS)
        assertEquals(720, explicit.width)
        assertEquals(60, explicit.frameRate)
        assertEquals(10_000L, explicit.maxDurationMillis)
    }

    @Test
    fun screenOptionsAreValidated() {
        assertEquals("options.width and options.height must be given together", messageOf { MediaStudioRecordingOptions.screen(mapOf("width" to 720.0), 1080, 2400, NO_ENCODERS) })
        assertTrue(messageOf { MediaStudioRecordingOptions.screen(mapOf("fps" to 30.0), 1080, 2400, NO_ENCODERS) }.startsWith("unknown option fps"))
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.screen(mapOf("width" to 721.0, "height" to 1280.0), 1080, 2400, NO_ENCODERS) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.screen(mapOf("frameRate" to 30.5), 1080, 2400, NO_ENCODERS) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.screen(mapOf("maxDuration" to -1.0), 1080, 2400, NO_ENCODERS) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.screen(mapOf("maxDuration" to 24.0 * 60 * 60 * 1000 + 1), 1080, 2400, NO_ENCODERS) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.screen(mapOf("audio" to "speaker"), 1080, 2400, NO_ENCODERS) })
    }

    @Test
    fun screenAudioTracksFollowQ1() {
        assertNull(MediaStudioRecordingOptions.screenTrack(null))
        assertNull(MediaStudioRecordingOptions.screenTrack(false))
        assertNull(MediaStudioRecordingOptions.screenTrack("none"))
        val mic = MediaStudioRecordingOptions.screenTrack(true)!!
        assertEquals(RecordingAudioSource.MICROPHONE, mic.source)
        assertEquals(1, mic.channels)
        assertEquals(48_000, mic.sampleRate)
        assertEquals(128_000, mic.bitRate)
        assertEquals(RecordingAudioSource.MICROPHONE, MediaStudioRecordingOptions.screenTrack("mic")!!.source)
        val playback = MediaStudioRecordingOptions.screenTrack("playback")!!
        assertEquals(2, playback.channels)
        assertEquals(48_000, playback.sampleRate)
        assertEquals(192_000, playback.bitRate)
        assertEquals(RecordingAudioSource.MIXED, MediaStudioRecordingOptions.screenTrack("mixed")!!.source)
        val custom = MediaStudioRecordingOptions.screenTrack(mapOf("source" to "playback", "channels" to 1.0, "bitRate" to 96_000.0))!!
        assertEquals(1, custom.channels)
        assertEquals(96_000, custom.bitRate)
        // An object without a source records the microphone. zh-CN: 不带 source 的对象录制麦克风.
        assertEquals(RecordingAudioSource.MICROPHONE, MediaStudioRecordingOptions.screenTrack(mapOf("sampleRate" to 44_100.0))!!.source)
        assertNull(MediaStudioRecordingOptions.screenTrack(mapOf("source" to "none")))
        assertEquals("unknown option audio.volume (expected source, sampleRate, channels, bitRate)", messageOf { MediaStudioRecordingOptions.screenTrack(mapOf("volume" to 1.0)) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.screenTrack(mapOf("channels" to 3.0)) })
    }

    @Test
    fun audioRecordingOptions() {
        val defaults = MediaStudioRecordingOptions.audio(emptyMap(), null)
        assertEquals(RecordingAudioSource.MICROPHONE, defaults.track.source)
        assertEquals(1, defaults.track.channels)
        assertEquals(AudioOutputFormat.M4A, defaults.format)
        assertFalse(defaults.overwrite)
        val wav = MediaStudioRecordingOptions.audio(mapOf("source" to "playback", "overwrite" to true), "/sdcard/a.WAV")
        assertEquals(AudioOutputFormat.WAV, wav.format)
        assertEquals(2, wav.track.channels)
        assertTrue(wav.overwrite)
        assertEquals("options.source must be mic, microphone, playback or mixed", messageOf { MediaStudioRecordingOptions.audio(mapOf("source" to "none"), null) })
        assertEquals("options.overwrite must be a boolean", messageOf { MediaStudioRecordingOptions.audio(mapOf("overwrite" to 1.0), null) })
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.audio(mapOf("bitRate" to 8_000.0), null) })
    }

    @Test
    fun audioFormatsFollowTheOutputExtension() {
        assertEquals(AudioOutputFormat.M4A, MediaStudioRecordingOptions.audioFormat(null, null))
        assertEquals(AudioOutputFormat.WAV, MediaStudioRecordingOptions.audioFormat("WAV", null))
        assertEquals(AudioOutputFormat.WAV, MediaStudioRecordingOptions.audioFormat(null, "/sdcard/x.wav"))
        assertEquals(AudioOutputFormat.M4A, MediaStudioRecordingOptions.audioFormat("m4a", "/sdcard/x.m4a"))
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { MediaStudioRecordingOptions.audioFormat("flac", null) })
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { MediaStudioRecordingOptions.audioFormat(null, "/sdcard/x.mp3") })
        assertEquals("options.format wav does not match the output extension .m4a", messageOf { MediaStudioRecordingOptions.audioFormat("wav", "/sdcard/x.m4a") })
    }

    @Test
    fun explicitOutputsAndDefaults() {
        MediaStudioRecordingOptions.checkScreenOutput("/sdcard/a.mp4") { false }
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, codeOf { MediaStudioRecordingOptions.checkScreenOutput("a.mp4") { false } })
        assertEquals(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, codeOf { MediaStudioRecordingOptions.checkScreenOutput("/sdcard/a.webm") { false } })
        assertEquals(MediaStudioErrorCodes.IO_ERROR, codeOf { MediaStudioRecordingOptions.checkScreenOutput("/sdcard/a.mp4") { true } })
        MediaStudioRecordingOptions.checkAudioOutput("/sdcard/a.m4a", overwrite = true, exists = { true }, isDirectory = { false })
        assertEquals(MediaStudioErrorCodes.IO_ERROR, codeOf { MediaStudioRecordingOptions.checkAudioOutput("/sdcard/a.m4a", false, { true }, { false }) })
        assertEquals(MediaStudioErrorCodes.IO_ERROR, codeOf { MediaStudioRecordingOptions.checkAudioOutput("/sdcard/a.m4a", true, { true }, { true }) })

        val utc = TimeZone.getTimeZone("UTC")
        val at = 1_793_926_923_000L
        assertEquals(
            "/storage/emulated/0/Movies/AutoJs6/screen-20261106-010203.mp4",
            MediaStudioRecordingOptions.defaultOutput("/storage/emulated/0/", null, at, utc) { false },
        )
        val taken = "/storage/emulated/0/Music/AutoJs6/audio-20261106-010203.wav"
        assertEquals(
            "/storage/emulated/0/Music/AutoJs6/audio-20261106-010203-1.wav",
            MediaStudioRecordingOptions.defaultOutput("/storage/emulated/0", AudioOutputFormat.WAV, at, utc) { it == taken },
        )
    }

    @Test
    fun kernelFailuresMapToScriptCodes() {
        assertEquals(MediaStudioErrorCodes.PERMISSION_DENIED, MediaStudioRecordingOptions.errorOf(SecurityException("RECORD_AUDIO not granted")).code)
        assertEquals(MediaStudioErrorCodes.IO_ERROR, MediaStudioRecordingOptions.errorOf(IllegalArgumentException("output already exists: /a.mp4")).code)
        assertEquals(MediaStudioErrorCodes.PERMISSION_DENIED, MediaStudioRecordingOptions.errorOf(IllegalArgumentException("playback capture requires a screen capture session")).code)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, MediaStudioRecordingOptions.errorOf(IllegalArgumentException("bad")).code)
        assertEquals(MediaStudioErrorCodes.IO_ERROR, MediaStudioRecordingOptions.errorOf(IOException("disk full")).code)
        val internal = MediaStudioRecordingOptions.errorOf(IllegalStateException("codec died"))
        assertEquals(MediaStudioErrorCodes.INTERNAL_ERROR, internal.code)
        assertEquals("recording failed: codec died", internal.error.message)
        val same = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.LIMIT_EXCEEDED, "one at a time")
        assertSame(same, MediaStudioRecordingOptions.errorOf(same))
        // Q21 = A: a failed recording reports reason "recorder-error" with the message. zh-CN: Q21 = A: 失败的录制报告 reason "recorder-error" 与消息.
        val event = MediaStudioRecordingOptions.stopEvent("recorder-error", null, IOException("disk full"), "/a.mp4", "r1")
        assertEquals(mapOf("id" to "r1", "path" to "/a.mp4", "reason" to "recorder-error", "error" to "disk full"), event)
        val result = mapOf("id" to "r1", "reason" to "stopped")
        assertSame(result, MediaStudioRecordingOptions.stopEvent("stopped", result, null, "/a.mp4", "r1"))
    }

    @Test
    fun capabilityDeclarationsFollowD27() {
        val screenCapture = NodeBridgePermissionManifest.SCREEN_CAPTURE
        val media = NodeBridgePermissionManifest.MEDIA
        val recording = NodeBridgePermissionManifest.MEDIA_RECORDING
        assertEquals(listOf(screenCapture), MediaStudioScriptCapabilities.requiredFor("video.record"))
        assertEquals(listOf(screenCapture), MediaStudioScriptCapabilities.requiredFor("video.record", "none"))
        assertEquals(listOf(screenCapture, media, recording), MediaStudioScriptCapabilities.requiredFor("video.record", "mic"))
        assertEquals(listOf(screenCapture, media, recording), MediaStudioScriptCapabilities.requiredFor("video.record", mapOf("channels" to 1.0)))
        assertEquals(listOf(screenCapture), MediaStudioScriptCapabilities.requiredFor("video.record", mapOf("source" to "none")))
        assertEquals(listOf(media, recording), MediaStudioScriptCapabilities.requiredFor("audio.record"))
        assertEquals(listOf(media), MediaStudioScriptCapabilities.requiredFor("video.trim"))
        assertEquals(listOf(media), MediaStudioScriptCapabilities.requiredFor("audio.mix"))
        assertEquals(listOf(media), MediaStudioScriptCapabilities.requiredFor("video.subtitles.parse"))
        assertEquals(listOf(media), MediaStudioScriptCapabilities.requiredFor("audio.cancelAll"))
        assertEquals(emptyList<String>(), MediaStudioScriptCapabilities.requiredFor("video.ffmpeg"))
        assertEquals(emptyList<String>(), MediaStudioScriptCapabilities.requiredFor("video.isAvailable"))
        assertTrue("video.record" in MediaStudioScriptCapabilities.METHODS)
        assertFalse("video.ffmpeg" in MediaStudioScriptCapabilities.METHODS)
        assertEquals(2 + 24 + 4, MediaStudioScriptCapabilities.METHODS.size)
    }
}
