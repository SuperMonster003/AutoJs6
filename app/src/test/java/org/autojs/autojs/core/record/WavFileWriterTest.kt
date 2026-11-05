package org.autojs.autojs.core.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavFileWriterTest {

    @get:Rule val folder = TemporaryFolder()

    @Test fun stereoFileHasCanonicalHeaderAndLittleEndianData() {
        val file = folder.newFile("tone.wav")
        WavFileWriter(file, 48_000, 2).use { writer ->
            writer.write(shortArrayOf(1, -1, 0x1234, -32768), 4)
            writer.write(shortArrayOf(32767, 0, 99), 2)
            assertEquals(12L, writer.dataBytes)
            writer.finish()
        }
        val bytes = file.readBytes()
        assertEquals(44 + 12, bytes.size)
        val wav = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun ascii(offset: Int) = String(bytes, offset, 4, Charsets.US_ASCII)
        assertEquals("RIFF", ascii(0))
        assertEquals(36 + 12, wav.getInt(4))
        assertEquals("WAVE", ascii(8))
        assertEquals("fmt ", ascii(12))
        assertEquals(16, wav.getInt(16))
        assertEquals(1, wav.getShort(20).toInt())
        assertEquals(2, wav.getShort(22).toInt())
        assertEquals(48_000, wav.getInt(24))
        assertEquals(48_000 * 4, wav.getInt(28))
        assertEquals(4, wav.getShort(32).toInt())
        assertEquals(16, wav.getShort(34).toInt())
        assertEquals("data", ascii(36))
        assertEquals(12, wav.getInt(40))
        val samples = (0 until 6).map { wav.getShort(44 + it * 2).toInt() }
        assertEquals(listOf(1, -1, 0x1234, -32768, 32767, 0), samples)
    }

    @Test fun monoHeaderAndReusedFileStartsEmpty() {
        val file = folder.newFile("voice.wav")
        file.writeBytes(ByteArray(100) { 7 })
        WavFileWriter(file, 8_000, 1).use { it.finish() }
        val wav = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(44, file.length().toInt())
        assertEquals(1, wav.getShort(22).toInt())
        assertEquals(16_000, wav.getInt(28))
        assertEquals(2, wav.getShort(32).toInt())
        assertEquals(0, wav.getInt(40))
    }

    @Test fun sizeLimitKeepsTheRiffSizeIn32Bits() {
        assertTrue(36 + WavFileWriter.MAX_DATA_BYTES <= 0xFFFFFFFFL)
        assertEquals(0L, WavFileWriter.MAX_DATA_BYTES % 4)
        WavFileWriter(folder.newFile("limit.wav"), 48_000, 2).use { writer ->
            assertTrue(writer.hasRoomFor(2048))
            assertFalse(writer.hasRoomFor(Int.MAX_VALUE))
            assertTrue(writer.hasRoomFor((WavFileWriter.MAX_DATA_BYTES / 2).toInt()))
        }
    }
}
