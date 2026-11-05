package org.autojs.autojs.core.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordingOptionsTest {

    @get:Rule val folder = TemporaryFolder()

    private fun rejects(message: String, block: () -> Unit) {
        try {
            block()
            fail("Expected rejection: $message")
        } catch (error: IllegalArgumentException) {
            assertEquals(message, error.message)
        }
    }

    @Test fun playbackAndMixedDefaultToStereoAt192Kbps() {
        for (source in listOf(RecordingAudioSource.PLAYBACK, RecordingAudioSource.MIXED)) {
            assertEquals(AudioTrackOptions(source, 48_000, 2, 192_000), RecordingOptions.defaultTrack(source))
        }
        assertEquals(AudioTrackOptions(RecordingAudioSource.MICROPHONE, 48_000, 1, 128_000),
            RecordingOptions.defaultTrack(RecordingAudioSource.MICROPHONE))
    }

    @Test fun trackAcceptsMonoAndStereoOnly() {
        assertEquals(1, AudioTrackOptions(RecordingAudioSource.MICROPHONE, 48_000, 1, 128_000).channels)
        assertEquals(2, AudioTrackOptions(RecordingAudioSource.PLAYBACK, 48_000, 2, 192_000).channels)
        for (channels in listOf(0, 3, 6, -1)) {
            rejects(RecordingOptions.CHANNELS_MESSAGE) { AudioTrackOptions(RecordingAudioSource.PLAYBACK, 48_000, channels, 192_000) }
        }
    }

    @Test fun trackRejectsOutOfRangeValuesAndNoSource() {
        rejects("sampleRate must be an integer in 8000..192000.") { AudioTrackOptions(RecordingAudioSource.MICROPHONE, 7999, 1, 128_000) }
        rejects("sampleRate must be an integer in 8000..192000.") { AudioTrackOptions(RecordingAudioSource.MICROPHONE, 192_001, 1, 128_000) }
        rejects("bitRate must be an integer in 16000..320000.") { AudioTrackOptions(RecordingAudioSource.MICROPHONE, 48_000, 1, 15_999) }
        rejects("bitRate must be an integer in 16000..320000.") { AudioTrackOptions(RecordingAudioSource.MICROPHONE, 48_000, 1, 320_001) }
        rejects("An audio track needs a microphone, playback or mixed source.") { AudioTrackOptions(RecordingAudioSource.NONE, 48_000, 1, 128_000) }
    }

    @Test fun screenOptionsDefaultsAndEvenDimensions() {
        val options = ScreenRecordingOptions(1080, 2400)
        assertEquals(30, options.frameRate)
        assertEquals(8_000_000, options.bitRate)
        assertNull(options.audio)
        assertEquals(0L, options.maxDurationMillis)
        ScreenRecordingOptions(2, 2)
        ScreenRecordingOptions(8192, 8192)
        rejects(RecordingOptions.EVEN_DIMENSIONS_MESSAGE) { ScreenRecordingOptions(1081, 2400) }
        rejects(RecordingOptions.EVEN_DIMENSIONS_MESSAGE) { ScreenRecordingOptions(1080, 2401) }
    }

    @Test fun screenOptionsRejectOutOfRangeValues() {
        rejects("width must be an integer in 2..8192.") { ScreenRecordingOptions(0, 2400) }
        rejects("height must be an integer in 2..8192.") { ScreenRecordingOptions(1080, 8194) }
        rejects("frameRate must be an integer in 1..120.") { ScreenRecordingOptions(1080, 2400, frameRate = 0) }
        rejects("frameRate must be an integer in 1..120.") { ScreenRecordingOptions(1080, 2400, frameRate = 121) }
        rejects("bitRate must be an integer in 1..2147483647.") { ScreenRecordingOptions(1080, 2400, bitRate = 0) }
    }

    @Test fun maxDurationIsZeroOrPositiveUpTo24Hours() {
        val message = "maxDuration must be between 0 (no limit) and 86400000 milliseconds."
        ScreenRecordingOptions(2, 2, maxDurationMillis = 86_400_000)
        rejects(message) { ScreenRecordingOptions(2, 2, maxDurationMillis = -1) }
        rejects(message) { ScreenRecordingOptions(2, 2, maxDurationMillis = 86_400_001) }
        val track = RecordingOptions.defaultTrack(RecordingAudioSource.MICROPHONE)
        assertEquals(AudioOutputFormat.M4A, AudioRecordingOptions(track).format)
        rejects(message) { AudioRecordingOptions(track, maxDurationMillis = -5) }
    }

    @Test fun maxFramesAndMillisConvertAtTheSampleRate() {
        assertEquals(Long.MAX_VALUE, RecordingOptions.maxFrames(0, 48_000))
        assertEquals(48_000L, RecordingOptions.maxFrames(1000, 48_000))
        assertEquals(22_050L, RecordingOptions.maxFrames(500, 44_100))
        assertEquals(1000L, RecordingOptions.framesToMillis(48_000, 48_000))
        assertEquals(21L, RecordingOptions.framesToMillis(1024, 48_000))
    }

    @Test fun screenOutputMustBeANewMp4() {
        RecordingOptions.checkScreenOutput(File(folder.root, "clip.MP4"))
        rejects("Screen recording output must be an .mp4 file.") { RecordingOptions.checkScreenOutput(File(folder.root, "clip.mkv")) }
        val existing = folder.newFile("taken.mp4")
        rejects("Screen recording output already exists: ${existing.path}") { RecordingOptions.checkScreenOutput(existing) }
    }

    @Test fun audioOutputExistsOnlyWithOverwrite() {
        val existing = folder.newFile("voice.m4a")
        RecordingOptions.checkAudioOutput(existing, overwrite = true)
        RecordingOptions.checkAudioOutput(File(folder.root, "new.wav"), overwrite = false)
        rejects("Audio recording output already exists: ${existing.path}") { RecordingOptions.checkAudioOutput(existing, overwrite = false) }
        val directory = folder.newFolder("dir.wav")
        rejects("Audio recording output is a directory: ${directory.path}") { RecordingOptions.checkAudioOutput(directory, overwrite = true) }
    }

    @Test fun keysResolveSourcesAndFormats() {
        assertEquals(RecordingAudioSource.MIXED, RecordingAudioSource.of("mixed"))
        assertNull(RecordingAudioSource.of("stereo"))
        assertEquals(AudioOutputFormat.WAV, AudioOutputFormat.of("wav"))
        assertEquals("audio/wav", AudioOutputFormat.WAV.mimeType)
        assertEquals("audio/mp4", AudioOutputFormat.M4A.mimeType)
        assertTrue(RecordingAudioSource.MIXED.usesMicrophone && RecordingAudioSource.MIXED.usesPlayback)
        assertFalse(RecordingAudioSource.PLAYBACK.usesMicrophone)
        assertFalse(RecordingAudioSource.NONE.usesPlayback)
    }
}
