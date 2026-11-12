package org.autojs.autojs.core.plugin.pdf

import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/**
 * Both receiving paths of a `render` answer (3-Paper PDF roadmap P1.2, protocol "Rendering"): the SharedMemory layout
 * checks and row repacking, and the bounded PNG read of the fallback file.
 * zh-CN: `render` 应答的两条接收路径 (3-Paper PDF 路线图 P1.2, 协议 "Rendering" 一节): SharedMemory 的布局检查与逐行重排, 以及回落文件的有界 PNG 读取.
 */
class PdfBitmapReceiverTest {

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52)

    private fun expectCode(code: String, block: () -> Unit): PdfPluginException {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.message, code, e.code)
            return e
        }
        fail("expected $code")
        throw AssertionError()
    }

    // Transport choice. zh-CN: 传输方式的选择.

    @Test
    fun theHostAsksForSharedMemoryOnlyOnApi27WithTheFeature() {
        val shared = PdfPeer(1, setOf(PdfContract.FEATURE_RENDER_SHARED_MEMORY))
        assertEquals(PdfContract.TRANSPORT_SHARED_MEMORY, PdfBitmapReceiver.requestedTransport(27, shared))
        assertEquals(PdfContract.TRANSPORT_SHARED_MEMORY, PdfBitmapReceiver.requestedTransport(35, shared))
        assertEquals(PdfContract.TRANSPORT_FILE, PdfBitmapReceiver.requestedTransport(26, shared))
        assertEquals(PdfContract.TRANSPORT_FILE, PdfBitmapReceiver.requestedTransport(24, shared))
        assertEquals(PdfContract.TRANSPORT_FILE, PdfBitmapReceiver.requestedTransport(35, PdfPeer.BASELINE))
    }

    @Test
    fun theAnsweredTransportSelectsThePath() {
        assertEquals(PdfBitmapReceiver.Transport.SHARED_MEMORY, PdfBitmapReceiver.transportOf(PdfContract.TRANSPORT_SHARED_MEMORY, hasRegion = true))
        assertEquals(PdfBitmapReceiver.Transport.FILE, PdfBitmapReceiver.transportOf(PdfContract.TRANSPORT_FILE, hasRegion = false))
        // The plugin fell back to the file although the host asked for SharedMemory. zh-CN: 宿主请求 SharedMemory, 插件回落到文件.
        assertEquals(PdfBitmapReceiver.Transport.FILE, PdfBitmapReceiver.transportOf(PdfContract.TRANSPORT_FILE, hasRegion = true))
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.transportOf(PdfContract.TRANSPORT_SHARED_MEMORY, hasRegion = false) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.transportOf(null, hasRegion = true) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.transportOf("pigeon", hasRegion = false) }
    }

    @Test
    fun answeredSizesArePositiveAndWithinTheRenderCeiling() {
        PdfBitmapReceiver.checkSize(1, 1)
        PdfBitmapReceiver.checkSize(4000, 4000)
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkSize(0, 10) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkSize(10, -1) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkSize(4001, 4000) }
        // Overflowing Int arithmetic must not wrap below the ceiling. zh-CN: Int 乘法溢出不得绕回上限之下.
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkSize(65536, 65536) }
    }

    // SharedMemory path. zh-CN: SharedMemory 路径.

    @Test
    fun regionLayoutIsChecked() {
        assertEquals(PdfBitmapReceiver.Region(3, 2, 12), PdfBitmapReceiver.checkRegion(3, 2, 12, 24))
        assertEquals(PdfBitmapReceiver.Region(3, 2, 16), PdfBitmapReceiver.checkRegion(3, 2, 16, 32))
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkRegion(3, 2, 8, 24) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkRegion(3, 2, 14, 28) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkRegion(3, 2, 12, 23) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkRegion(3, 2, 16, 28) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkRegion(0, 2, 16, 32) }
    }

    @Test
    fun packedRowsAreReturnedAsAView() {
        val region = PdfBitmapReceiver.checkRegion(2, 2, 8, 16)
        val source = ByteBuffer.wrap(ByteArray(16) { it.toByte() })
        val packed = PdfBitmapReceiver.packedPixels(source, region)
        assertEquals(16, packed.remaining())
        assertArrayEquals(ByteArray(16) { it.toByte() }, ByteArray(16).also { packed.duplicate().get(it) })
        assertEquals(0, source.position())
    }

    @Test
    fun paddedRowsAreRepackedRowByRow() {
        // 2x3 pixels, rows padded from 8 to 12 bytes; padding bytes are 0x7F. zh-CN: 2x3 像素, 行从 8 字节填充到 12 字节; 填充字节为 0x7F.
        val region = PdfBitmapReceiver.checkRegion(2, 3, 12, 40)
        val source = ByteBuffer.allocate(40)
        for (y in 0 until 3) {
            for (x in 0 until 12) source.put(y * 12 + x, if (x < 8) (y * 8 + x).toByte() else 0x7F.toByte())
        }
        val packed = PdfBitmapReceiver.packedPixels(source, region)
        assertEquals(24, packed.remaining())
        assertArrayEquals(ByteArray(24) { it.toByte() }, ByteArray(24).also { packed.get(it) })
    }

    @Test
    fun aRegionLargerThanNeededIsReadUpToItsPixels() {
        val region = PdfBitmapReceiver.checkRegion(1, 1, 4, 4096)
        val source = ByteBuffer.allocate(4096).put(0, 1).put(1, 2).put(2, 3).put(3, 4)
        val packed = PdfBitmapReceiver.packedPixels(source, region)
        assertEquals(4, packed.remaining())
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), ByteArray(4).also { packed.get(it) })
    }

    // File path. zh-CN: 文件路径.

    @Test
    fun aPngOfTheDeclaredSizeIsRead() {
        assertArrayEquals(png, PdfBitmapReceiver.readPng(ByteArrayInputStream(png), png.size.toLong()))
        assertArrayEquals(png, PdfBitmapReceiver.readPng(ByteArrayInputStream(png), null))
    }

    @Test
    fun fallbackFilesOutsideTheContractAreInternal() {
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(ByteArrayInputStream(ByteArray(0)), null) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(ByteArrayInputStream(png), png.size + 1L) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(ByteArrayInputStream(png), -1L) }
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0x10, 0x4A, 0x46, 0x49)
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(ByteArrayInputStream(jpeg), null) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(ByteArrayInputStream(png.copyOf(4)), null) }
    }

    @Test
    fun theFileBoundIsCheckedBeforeAndWhileReading() {
        val limit = 32L
        // Declared above the limit: refused before reading. zh-CN: 声明超过上限: 读取之前拒绝.
        val untouched = object : InputStream() {
            override fun read(): Int = throw AssertionError("read before the declared size was checked")
        }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(untouched, limit + 1, limit) }
        // Content above the limit without a declared size: refused while reading. zh-CN: 未声明大小而内容超限: 读取中拒绝.
        val big = png + ByteArray(40)
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(ByteArrayInputStream(big), null, limit) }
        assertArrayEquals(png, PdfBitmapReceiver.readPng(ByteArrayInputStream(png), null, png.size.toLong()))
        assertEquals(96L * 1024 * 1024, PdfContract.MAX_RENDER_FILE_BYTES)
    }

    @Test
    fun unreadableFilesAreInternal() {
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("EIO")
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("EIO")
        }
        val error = expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.readPng(broken, null) }
        assertEquals("the rendered PNG is not readable: EIO", error.error.message)
    }

    @Test
    fun theDecodedPngMustHaveTheAnsweredSize() {
        PdfBitmapReceiver.checkDecoded(10, 20, 10, 20)
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkDecoded(10, 20, 20, 10) }
        expectCode(PdfErrorCodes.INTERNAL) { PdfBitmapReceiver.checkDecoded(10, 20, -1, -1) }
    }
}
