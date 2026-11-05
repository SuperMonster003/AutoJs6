package org.autojs.autojs.engine

import org.autojs.autojs.core.record.AudioTrackOptions
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.ScreenRecordingResult
import org.autojs.autojs.core.record.ScreenRecordingStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NodeRecordingJsonTest {

    private fun rejects(message: String, options: String) {
        try {
            NodeRecordingJson.screenOptions(JSONObject(options), 1080, 2400)
            fail("Expected rejection of $options")
        } catch (error: IllegalArgumentException) {
            assertEquals(message, error.message)
        }
    }

    @Test fun audioSourceKeepsTheBridgeValues() {
        assertEquals("none", NodeRecordingJson.audioSource(JSONObject()))
        assertEquals("none", NodeRecordingJson.audioSource(JSONObject("""{"audio":false}""")))
        assertEquals("none", NodeRecordingJson.audioSource(JSONObject("""{"audio":null}""")))
        assertEquals("none", NodeRecordingJson.audioSource(JSONObject("""{"audio":"none"}""")))
        for (source in listOf("microphone", "playback", "mixed")) {
            assertEquals(source, NodeRecordingJson.audioSource(JSONObject().put("audio", source)))
        }
        try {
            NodeRecordingJson.audioSource(JSONObject("""{"audio":true}"""))
            fail("audio true is not a source")
        } catch (error: IllegalArgumentException) {
            assertEquals("audio must be none, microphone, playback, mixed or false.", error.message)
        }
    }

    @Test fun defaultsFollowTheCaptureSizeWithoutAudio() {
        val options = NodeRecordingJson.screenOptions(JSONObject(), 1080, 2400)
        assertEquals(1080, options.width)
        assertEquals(2400, options.height)
        assertEquals(30, options.frameRate)
        assertEquals(8_000_000, options.bitRate)
        assertNull(options.audio)
        assertEquals(0L, options.maxDurationMillis)
    }

    @Test fun everyAudioSourceKeepsMonoAacAt48Khz() {
        for (source in listOf("microphone", "playback", "mixed")) {
            val options = NodeRecordingJson.screenOptions(JSONObject().put("audio", source).put("width", 720).put("height", 1280).put("frameRate", 24.0), 1080, 2400)
            assertEquals(AudioTrackOptions(checkNotNull(RecordingAudioSource.of(source)), 48_000, 1, 128_000), options.audio)
            assertEquals(720, options.width)
            assertEquals(24, options.frameRate)
        }
    }

    @Test fun messagesAndOrderMatchTheBridgeContract() {
        rejects("Recording options are width, height, frameRate, bitRate and audio.", """{"fps":30}""")
        rejects("frameRate must be an integer in 1..120.", """{"fps":30,"frameRate":0}""")
        rejects("frameRate must be an integer in 1..120.", """{"frameRate":29.97}""")
        rejects("width must be an integer in 2..8192.", """{"width":"720","height":1280}""")
        rejects("bitRate must be an integer in 1..2147483647.", """{"bitRate":-1}""")
        rejects("audio must be none, microphone, playback, mixed or false.", """{"audio":"stereo","fps":1}""")
        rejects("Recording width and height must be specified together.", """{"width":720}""")
        rejects("H.264 recording dimensions must be even.", """{"width":721,"height":1280}""")
        try {
            NodeRecordingJson.screenOptions(JSONObject(), 1081, 2400)
            fail("odd default size")
        } catch (error: IllegalArgumentException) {
            assertEquals("H.264 recording dimensions must be even.", error.message)
        }
    }

    @Test fun resultJsonKeepsTheBridgeFields() {
        val silent = NodeRecordingJson.screenResult(ScreenRecordingResult("recording-1", "/sdcard/a.mp4", "stopped", 1234, 2000,
            720, 1280, 30, 8_000_000, null))
        assertEquals(listOf("id", "path", "size", "durationMs", "width", "height", "mimeType", "videoCodec", "audio",
            "audioSource", "audioCodec", "audioSampleRate", "audioChannels").sorted(), silent.keys().asSequence().toList().sorted())
        assertEquals(1234L, silent.getLong("size"))
        assertEquals(2000L, silent.getLong("durationMs"))
        assertEquals("video/mp4", silent.getString("mimeType"))
        assertEquals("h264", silent.getString("videoCodec"))
        assertEquals(false, silent.getBoolean("audio"))
        assertEquals("none", silent.getString("audioSource"))
        assertTrue(silent.isNull("audioCodec") && silent.isNull("audioSampleRate") && silent.isNull("audioChannels"))
        val mixed = NodeRecordingJson.screenResult(ScreenRecordingResult("recording-2", "/sdcard/b.mp4", "stopped", 1, 1,
            720, 1280, 30, 8_000_000, AudioTrackOptions(RecordingAudioSource.MIXED, 48_000, 1, 128_000)))
        assertEquals("mixed", mixed.getString("audioSource"))
        assertEquals("aac", mixed.getString("audioCodec"))
        assertEquals(48_000, mixed.getInt("audioSampleRate"))
        assertEquals(1, mixed.getInt("audioChannels"))
    }

    @Test fun statusJsonReportsFailureFirst() {
        fun status(state: String, error: String?) = NodeRecordingJson.screenStatus(ScreenRecordingStatus("recording-3", state,
            "/sdcard/c.mp4", 720, 1280, 30, 8_000_000, AudioTrackOptions(RecordingAudioSource.PLAYBACK, 48_000, 1, 128_000), 42, 0, error))
        val running = status("recording", null)
        assertEquals("recording", running.getString("state"))
        assertEquals(42L, running.getLong("elapsedMs"))
        assertEquals(true, running.getBoolean("audio"))
        assertEquals("playback", running.getString("audioSource"))
        assertTrue(running.isNull("error"))
        val failed = status("failed", "encoder died")
        assertEquals("failed", failed.getString("state"))
        assertEquals("encoder died", failed.getString("error"))
        assertEquals("failed", status("recording", "late failure").getString("state"))
    }
}
