package org.autojs.autojs.core.record

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.image.capture.ScreenCaptureRequester
import org.autojs.autojs.core.image.capture.ScreenCapturer
import org.autojs.autojs.engine.CaptureWorkerBridgeDeviceTest
import org.autojs.autojs.engine.RecordingAudioDeviceTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The core/record kernel on a real projection (3-Slate Studio P1.2): stereo playback AAC at 48 kHz in MP4 and M4A,
 * stereo PCM16 WAV, maxDuration auto stop with onStop, and capture() while recording. One consent dialog; with the
 * instrumentation argument manualConsent=true the person at the device taps it. The numbers are written to
 * record-kernel-stereo.json in the external files directory (tools/record/device_recording_check.py prints them).
 *
 * zh-CN: 在真实投影上检查 core/record 内核 (3-Slate Studio P1.2): MP4 与 M4A 中 48 kHz 立体声播放 AAC, 立体声 PCM16 WAV,
 * maxDuration 自动停止与 onStop, 以及录制中的 capture(). 只弹一次授权框; 带插桩参数 manualConsent=true 时由设备旁的人点按.
 * 关键数值写入外部文件目录的 record-kernel-stereo.json (由 tools/record/device_recording_check.py 打印).
 */
class RecordingKernelDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val harness = CaptureWorkerBridgeDeviceTest()
    private val main = Handler(Looper.getMainLooper())

    @Test fun stereoPlaybackMaxDurationAndCapture() {
        assumeTrue("Playback capture needs Android 10", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        assertEquals("RECORD_AUDIO must be granted before the suite", PackageManager.PERMISSION_GRANTED,
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        val folder = File(context.getExternalFilesDir(null), "record-kernel-${UUID.randomUUID()}").apply { mkdirs() }
        val evidence = JSONObject().put("sdk", Build.VERSION.SDK_INT).put("model", Build.MODEL)
        val evidenceFile = File(context.getExternalFilesDir(null), EVIDENCE)
        evidenceFile.delete()
        try {
            RecordingAudioDeviceTest.Tone(context, true).use { tone ->
                harness.withFixture {
                    val (requester, capturer) = requestCapturer()
                    try {
                        SystemClock.sleep(500)
                        tone.enabled = true
                        evidence.put("screen", stereoScreenRecording(capturer, folder))
                        evidence.put("maxDuration", maxDurationStop(capturer, folder))
                        evidence.put("m4a", audioOnly(capturer, folder, AudioOutputFormat.M4A))
                        evidence.put("wav", audioOnly(capturer, folder, AudioOutputFormat.WAV))
                        tone.enabled = false
                    } finally {
                        instrumentation.runOnMainSync { capturer.release(); requester.cancel() }
                    }
                    harness.awaitNoProjection()
                }
            }
            evidence.put("result", "pass")
        } catch (error: Throwable) {
            evidence.put("result", "fail").put("error", error.toString().take(300))
            throw error
        } finally {
            evidenceFile.writeText(evidence.toString(2))
            folder.deleteRecursively()
        }
    }

    private fun requestCapturer(): Pair<ScreenCaptureRequester, ScreenCapturer> {
        val consent = CompletableFuture<Intent>()
        val requester = ScreenCaptureRequester()
        main.post {
            requester.request(context, object : ScreenCaptureRequester.Callback {
                override fun onRequestError(t: Throwable) {
                    consent.completeExceptionally(t)
                }

                override fun onRequestResult(resultCode: Int, intent: Intent?) {
                    if (resultCode == Activity.RESULT_OK && intent != null) consent.complete(intent)
                    else consent.completeExceptionally(SecurityException("Screen capture permission was denied."))
                }
            })
        }
        harness.await("kernel consent") { if (consent.isDone) consent.get(); harness.consentButton(true) != null }
        harness.clickConsent(true)
        val data = consent.get(30, TimeUnit.SECONDS)
        lateinit var capturer: ScreenCapturer
        instrumentation.runOnMainSync {
            capturer = ScreenCapturer(context, data, ScreenCapturer.Options(0, 0, ScreenCapturer.ORIENTATION_AUTO,
                context.resources.displayMetrics.densityDpi, false), main)
        }
        return requester to capturer
    }

    /** Defaults of a playback track: stereo, 48 kHz, 192 kbit/s; capture() returns the fixture color. */
    private fun stereoScreenRecording(capturer: ScreenCapturer, folder: File): JSONObject {
        val track = RecordingOptions.defaultTrack(RecordingAudioSource.PLAYBACK)
        assertEquals(AudioTrackOptions(RecordingAudioSource.PLAYBACK, 48_000, 2, 192_000), track)
        val stops = CompletableFuture<String>()
        val recorder = ScreenRecorder(context, capturer, File(folder, "stereo.mp4"),
            ScreenRecordingOptions(320, 640, 30, 2_000_000, track),
            onStop = { reason, result, error -> stops.complete("$reason:${result != null}:${error == null}") })
        val started = recorder.start()
        assertEquals(RecordingStates.RECORDING, started.state)
        SystemClock.sleep(900)
        val frame = recorder.capture()
        val center = frame.getPixel(frame.width / 2, frame.height / 2)
        val captured = JSONObject().put("width", frame.width).put("height", frame.height).put("centerMatchesFixture", near(center, FIXTURE))
        frame.recycle()
        assertTrue("capture() center pixel ${Integer.toHexString(center)}", captured.getBoolean("centerMatchesFixture"))
        SystemClock.sleep(1600)
        val result = recorder.stop()
        assertSame("stop() is idempotent", result, recorder.stop())
        assertEquals("stopped:true:true", stops.get(5, TimeUnit.SECONDS))
        assertEquals(track, result.audio)
        assertEquals("aac", result.audioCodec)
        val proof = aacProof(File(result.path), expectedTracks = 2)
        return proof.put("durationMs", result.durationMillis).put("sizeBytes", result.sizeBytes).put("capture", captured)
    }

    /** maxDuration ends the recording by itself, saves it and reports max-duration to onStop exactly once. */
    private fun maxDurationStop(capturer: ScreenCapturer, folder: File): JSONObject {
        val stopped = CompletableFuture<Triple<String, ScreenRecordingResult?, Throwable?>>()
        val calls = AtomicInteger()
        val startedAt = SystemClock.elapsedRealtime()
        val recorder = ScreenRecorder(context, capturer, File(folder, "limited.mp4"),
            ScreenRecordingOptions(320, 640, maxDurationMillis = 1500),
            onStop = { reason, result, error -> calls.incrementAndGet(); stopped.complete(Triple(reason, result, error)) })
        recorder.start()
        val (reason, result, error) = stopped.get(10, TimeUnit.SECONDS)
        val stoppedAfter = SystemClock.elapsedRealtime() - startedAt
        assertNull(error)
        assertEquals(RecordingStopReasons.MAX_DURATION, reason)
        assertNotNull(result)
        assertSame(result, recorder.stop())
        assertTrue(File(result!!.path).isFile)
        assertNull(result.audio)
        SystemClock.sleep(200)
        assertEquals(1, calls.get())
        assertTrue("maxDuration stopped after $stoppedAfter ms", stoppedAfter in 1400..4000)
        return JSONObject().put("reason", reason).put("stoppedAfterMs", stoppedAfter).put("durationMs", result.durationMillis)
    }

    private fun audioOnly(capturer: ScreenCapturer, folder: File, format: AudioOutputFormat): JSONObject {
        val track = RecordingOptions.defaultTrack(RecordingAudioSource.PLAYBACK)
        val stopped = CompletableFuture<Pair<String, AudioRecordingResult?>>()
        val recorder = AudioRecorder(context, File(folder, "playback.${format.key}"),
            AudioRecordingOptions(track, format, maxDurationMillis = 2000), capturer,
            onStop = { reason, result, _ -> stopped.complete(reason to result) })
        recorder.start()
        val (reason, result) = stopped.get(10, TimeUnit.SECONDS)
        assertEquals(RecordingStopReasons.MAX_DURATION, reason)
        val saved = checkNotNull(result)
        assertSame(saved, recorder.stop())
        assertEquals(format.mimeType, saved.mimeType)
        assertTrue("${format.key} duration ${saved.durationMillis}", abs(saved.durationMillis - 2000) <= 150)
        val file = File(saved.path)
        val proof = if (format == AudioOutputFormat.WAV) wavProof(file) else aacProof(file, expectedTracks = 1)
        return proof.put("durationMs", saved.durationMillis).put("sizeBytes", saved.sizeBytes)
    }

    /** MediaExtractor format, decoder output format and the 660 Hz fixture tone in each channel. */
    private fun aacProof(file: File, expectedTracks: Int): JSONObject {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            assertEquals("Track count of ${file.name}", expectedTracks, extractor.trackCount)
            val index = (0 until extractor.trackCount).single { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC }
            val format = extractor.getTrackFormat(index)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            assertEquals("Extractor channel count of ${file.name}", 2, channels)
            assertEquals("Extractor sample rate of ${file.name}", 48_000, sampleRate)
            format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            extractor.selectTrack(index)
            val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also { decoder = it; it.configure(format, null, null, 0); it.start() }
            val info = MediaCodec.BufferInfo()
            val tone = ToneMeter(2)
            var decodedChannels = channels
            var inputDone = false
            var outputDone = false
            val deadline = SystemClock.elapsedRealtime() + 15_000
            while (!outputDone) {
                check(SystemClock.elapsedRealtime() < deadline) { "Audio decode deadline" }
                if (!inputDone) {
                    val input = codec.dequeueInputBuffer(10_000)
                    if (input >= 0) {
                        val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(input)), 0)
                        if (size < 0) {
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 10_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) decodedChannels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                if (output >= 0) {
                    val data = checkNotNull(codec.getOutputBuffer(output)).duplicate().order(ByteOrder.LITTLE_ENDIAN)
                    data.position(info.offset)
                    data.limit(info.offset + info.size)
                    tone.add(data.slice().order(ByteOrder.LITTLE_ENDIAN))
                    outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(output, false)
                }
            }
            assertEquals("Decoded channel count of ${file.name}", 2, decodedChannels)
            return tone.verify(file.name).put("channels", channels).put("sampleRate", sampleRate).put("decodedChannels", decodedChannels)
        } finally {
            runCatching { decoder?.stop() }
            decoder?.release()
            extractor.release()
        }
    }

    private fun wavProof(file: File): JSONObject {
        val bytes = file.readBytes()
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("data", String(bytes, 36, 4, Charsets.US_ASCII))
        val channels = header.getShort(22).toInt()
        val sampleRate = header.getInt(24)
        val bits = header.getShort(34).toInt()
        val dataBytes = header.getInt(40)
        assertEquals("WAV channel count", 2, channels)
        assertEquals("WAV sample rate", 48_000, sampleRate)
        assertEquals(16, bits)
        assertEquals(bytes.size - 44, dataBytes)
        assertEquals(36 + dataBytes, header.getInt(4))
        val tone = ToneMeter(2)
        tone.add(ByteBuffer.wrap(bytes, 44, dataBytes).slice().order(ByteOrder.LITTLE_ENDIAN))
        return tone.verify(file.name).put("channels", channels).put("sampleRate", sampleRate).put("bits", bits)
    }

    /** Amplitude of the 660 Hz fixture tone per channel over blocks of 1024 frames. */
    private class ToneMeter(val channels: Int) {
        private val pending = ShortArray(BLOCK * 2)
        private var filled = 0
        private var frames = 0L
        val peak = DoubleArray(2)

        fun add(pcm: ByteBuffer) {
            while (pcm.remaining() >= 2) {
                pending[filled++] = pcm.short
                if (filled == BLOCK * channels) flush()
            }
        }

        private fun flush() {
            for (channel in 0 until channels) {
                var re = 0.0
                var im = 0.0
                for (i in 0 until BLOCK) {
                    val value = pending[i * channels + channel].toDouble()
                    val angle = 2 * PI * 660 * i / 48_000
                    re += value * cos(angle)
                    im += value * sin(angle)
                }
                peak[channel] = maxOf(peak[channel], 2 * sqrt(re * re + im * im) / BLOCK)
            }
            frames += BLOCK
            filled = 0
        }

        fun verify(name: String): JSONObject {
            assertTrue("Decoded frames of $name: $frames", frames > 48_000)
            assertTrue("660 Hz tone in both channels of $name: ${peak.toList()}", peak.all { it > 150 })
            assertFalse(peak.any { it.isNaN() })
            return JSONObject().put("frames", frames).put("peak660Left", peak[0].toInt()).put("peak660Right", peak[1].toInt())
        }

        companion object {
            const val BLOCK = 1024
        }
    }

    private fun near(color: Int, expected: Int) = abs(Color.red(color) - Color.red(expected)) <= 24 &&
        abs(Color.green(color) - Color.green(expected)) <= 24 && abs(Color.blue(color) - Color.blue(expected)) <= 24

    private companion object {
        const val EVIDENCE = "record-kernel-stereo.json"
        val FIXTURE = Color.rgb(51, 102, 153)
    }
}
