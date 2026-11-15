package org.autojs.autojs.core.virtualscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMuteStateTest {

    private class FakeVolume(initial: Int? = 7) {
        var current: Int? = initial
        var failWrites = false
        val writes = mutableListOf<Int>()

        fun read(): Int? = current

        fun write(index: Int): Boolean {
            if (failWrites) return false
            writes += index
            current = index
            return true
        }
    }

    @Test
    fun defaultIsMuted() {
        val state = AudioMuteState()
        assertTrue(state.muted)
        assertFalse(state.applied)
        assertNull(state.restoreIndex)
    }

    @Test
    fun firstLiveDisplayCapturesAndZerosVolume() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        assertTrue(state.sync(1, volume::read, volume::write))
        assertEquals(listOf(0), volume.writes)
        assertEquals(9, state.restoreIndex)
        assertTrue(state.applied)
    }

    @Test
    fun repeatedSyncIsIdempotent() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        repeat(4) { assertTrue(state.sync(1, volume::read, volume::write)) }
        assertEquals(listOf(0), volume.writes)
    }

    @Test
    fun additionalDisplaysDoNotRecapture() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        state.sync(1, volume::read, volume::write)
        volume.current = 3 // user lowered the volume while muted
        state.sync(2, volume::read, volume::write)
        assertEquals(9, state.restoreIndex)
        assertEquals(listOf(0), volume.writes)
    }

    @Test
    fun unmuteRestoresOriginalVolume() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        state.sync(1, volume::read, volume::write)
        assertTrue(state.setMuted(false))
        assertTrue(state.sync(1, volume::read, volume::write))
        assertEquals(listOf(0, 9), volume.writes)
        assertFalse(state.applied)
        assertNull(state.restoreIndex)
    }

    @Test
    fun muteAgainRecapturesTheCurrentVolume() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        state.sync(1, volume::read, volume::write)
        state.setMuted(false)
        state.sync(1, volume::read, volume::write)
        volume.current = 4 // user adjusted the volume while unmuted
        state.setMuted(true)
        assertTrue(state.sync(1, volume::read, volume::write))
        assertEquals(listOf(0, 9, 0), volume.writes)
        assertEquals(4, state.restoreIndex)
    }

    @Test
    fun lastDisplayReleasedRestoresVolume() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        state.sync(1, volume::read, volume::write)
        assertTrue(state.sync(0, volume::read, volume::write))
        assertEquals(listOf(0, 9), volume.writes)
        assertFalse(state.applied)
        assertNull(state.restoreIndex)
        // A later release is a no-op.
        assertTrue(state.sync(0, volume::read, volume::write))
        assertEquals(listOf(0, 9), volume.writes)
    }

    @Test
    fun preferenceChangeWithoutDisplaysNeverTouchesVolume() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        state.setMuted(false)
        assertTrue(state.sync(0, volume::read, volume::write))
        assertTrue(volume.writes.isEmpty())
        state.setMuted(true)
        assertTrue(state.sync(0, volume::read, volume::write))
        assertTrue(volume.writes.isEmpty())
    }

    @Test
    fun readFailureLeavesDeviceUntouched() {
        val state = AudioMuteState()
        val volume = FakeVolume(null)
        assertFalse(state.sync(1, volume::read, volume::write))
        assertTrue(volume.writes.isEmpty())
        assertFalse(state.applied)
        assertNull(state.restoreIndex)
    }

    @Test
    fun writeFailureDoesNotMarkAppliedAndCanBeRetried() {
        val state = AudioMuteState()
        val volume = FakeVolume(9).also { it.failWrites = true }
        assertFalse(state.sync(1, volume::read, volume::write))
        assertFalse(state.applied)
        assertNull(state.restoreIndex)
        volume.failWrites = false
        assertTrue(state.sync(1, volume::read, volume::write))
        assertEquals(listOf(0), volume.writes)
        assertEquals(9, state.restoreIndex)
    }

    @Test
    fun restoreFailureKeepsStateForTheNextAttempt() {
        val state = AudioMuteState()
        val volume = FakeVolume(9)
        state.sync(1, volume::read, volume::write)
        volume.failWrites = true
        assertFalse(state.sync(0, volume::read, volume::write))
        assertTrue(state.applied)
        assertEquals(9, state.restoreIndex)
        volume.failWrites = false
        assertTrue(state.sync(0, volume::read, volume::write))
        assertEquals(listOf(0, 9), volume.writes)
        assertFalse(state.applied)
    }

    @Test
    fun alreadySilentDeviceDoesNotWriteButStillTracksState() {
        val state = AudioMuteState()
        val volume = FakeVolume(0)
        assertTrue(state.sync(1, volume::read, volume::write))
        assertTrue(volume.writes.isEmpty())
        assertTrue(state.applied)
        assertEquals(0, state.restoreIndex)
        // Releasing writes back the captured index (0), which is idempotent.
        assertTrue(state.sync(0, volume::read, volume::write))
        assertEquals(listOf(0), volume.writes)
        assertFalse(state.applied)
    }

    @Test
    fun negativeVolumeReadingIsRejected() {
        val state = AudioMuteState()
        val volume = FakeVolume(-1)
        assertFalse(state.sync(1, volume::read, volume::write))
        assertTrue(volume.writes.isEmpty())
    }

    @Test
    fun changingToTheSamePreferenceReportsNoChange() {
        val state = AudioMuteState()
        assertFalse(state.setMuted(true))
        assertTrue(state.setMuted(false))
        assertFalse(state.setMuted(false))
    }

}
