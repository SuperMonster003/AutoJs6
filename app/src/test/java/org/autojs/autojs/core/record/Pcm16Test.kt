package org.autojs.autojs.core.record

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class Pcm16Test {

    @Test fun equalGainMixingDoesNotOverflowOrClipFullScaleSources() {
        for ((a, b, expected) in listOf(Triple(32767, 32767, 32767), Triple(-32768, -32768, -32768),
            Triple(32767, -32768, 0), Triple(12000, 0, 6000), Triple(-12000, 0, -6000), Triple(30000, 10000, 20000))) {
            assertEquals(expected, Pcm16.mix(a.toShort(), b.toShort()).toInt())
        }
    }

    @Test fun mixIntoStopsAtTheCount() {
        val target = shortArrayOf(100, 200, 300)
        Pcm16.mixInto(target, shortArrayOf(0, 0, 0), 2)
        assertArrayEquals(shortArrayOf(50, 100, 300), target)
    }

    @Test fun monoToStereoDuplicatesEachFrame() {
        val stereo = ShortArray(6) { -1 }
        Pcm16.monoToStereo(shortArrayOf(1, -2, 3), stereo, 3)
        assertArrayEquals(shortArrayOf(1, 1, -2, -2, 3, 3), stereo)
    }

    @Test fun monoToStereoWorksInPlace() {
        val buffer = shortArrayOf(7, 8, 9, 0, 0, 0)
        Pcm16.monoToStereo(buffer, buffer, 3)
        assertArrayEquals(shortArrayOf(7, 7, 8, 8, 9, 9), buffer)
    }

    @Test fun framesToMicrosUsesTheSampleRate() {
        assertEquals(21_333L, Pcm16.framesToMicros(1024, 48_000))
        assertEquals(1_000_000L, Pcm16.framesToMicros(44_100, 44_100))
    }
}
