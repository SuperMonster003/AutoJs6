package org.autojs.autojs.core.plugin.camera

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * The EXIF orientation of captured JPEGs (3-Prism Camera roadmap D45): samples of all eight orientations in both TIFF
 * byte orders, with a JFIF segment and fill bytes in front, read back exactly; missing, malformed and truncated headers
 * read as 1; and the transform of each orientation shows the stored pixels the way the EXIF definition places row 0 and
 * column 0.
 * zh-CN: 照片 JPEG 的 EXIF 方向 (3-Prism Camera 路线图 D45): 两种 TIFF 字节序下全部 8 个方向的样本 (前置 JFIF 段与填充字节) 均被准确读出; 缺失, 格式错误
 * 与截断的头部读作 1; 每个方向的变换按 EXIF 定义的第 0 行与第 0 列位置显示存储的像素.
 */
class JpegExifOrientationTest {

    private class Sink : ByteArrayOutputStream() {
        fun u8(value: Int) = apply { write(value and 0xFF) }
        fun u16(value: Int, bigEndian: Boolean) = apply {
            if (bigEndian) u8(value shr 8).u8(value) else u8(value).u8(value shr 8)
        }
        fun u32(value: Int, bigEndian: Boolean) = apply {
            if (bigEndian) u16(value ushr 16, true).u16(value, true) else u16(value, false).u16(value ushr 16, false)
        }
        fun bytes(vararg values: Int) = apply { values.forEach { u8(it) } }
    }

    /** IFD0 with a Make entry (type ASCII) before the orientation entry. zh-CN: IFD0 在方向条目之前另有一个 Make 条目 (ASCII 类型). */
    private fun tiff(orientation: Int, bigEndian: Boolean, type: Int = 3, count: Int = 1): ByteArray = Sink().run {
        if (bigEndian) bytes(0x4D, 0x4D) else bytes(0x49, 0x49)
        u16(0x2A, bigEndian)
        u32(8, bigEndian)
        u16(2, bigEndian)
        u16(0x010F, bigEndian).u16(2, bigEndian).u32(4, bigEndian).bytes(0x41, 0x42, 0x43, 0x00)
        u16(0x0112, bigEndian).u16(type, bigEndian).u32(count, bigEndian).u16(orientation, bigEndian).u16(0, bigEndian)
        u32(0, bigEndian)
        toByteArray()
    }

    private fun jpeg(tiff: ByteArray?, fillBytes: Int = 0): ByteArray = Sink().run {
        bytes(0xFF, 0xD8)
        // APP0 JFIF. zh-CN: APP0 JFIF 段.
        bytes(0xFF, 0xE0).u16(16, true).bytes(0x4A, 0x46, 0x49, 0x46, 0x00, 1, 1, 0, 0, 1, 0, 1, 0, 0)
        if (tiff != null) {
            repeat(fillBytes) { u8(0xFF) }
            bytes(0xFF, 0xE1).u16(2 + 6 + tiff.size, true).bytes(0x45, 0x78, 0x69, 0x66, 0x00, 0x00)
            write(tiff)
        }
        bytes(0xFF, 0xDA).u16(8, true).bytes(1, 1, 0, 0, 0x3F, 0)
        bytes(0x12, 0x34, 0x56)
        bytes(0xFF, 0xD9)
        toByteArray()
    }

    @Test
    fun allEightOrientationsReadBackInBothByteOrders() {
        for (bigEndian in listOf(true, false)) {
            for (orientation in 1..8) {
                assertEquals("bigEndian=$bigEndian", orientation, JpegExifOrientation.read(jpeg(tiff(orientation, bigEndian))))
                assertEquals("fill bytes", orientation, JpegExifOrientation.read(jpeg(tiff(orientation, bigEndian), fillBytes = 3)))
            }
        }
    }

    @Test
    fun missingOrMalformedExifReadsAsNormal() {
        assertEquals(1, JpegExifOrientation.read(jpeg(null)))
        assertEquals(1, JpegExifOrientation.read(ByteArray(0)))
        assertEquals(1, JpegExifOrientation.read(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertEquals(1, JpegExifOrientation.read(jpeg(tiff(9, true))))
        assertEquals(1, JpegExifOrientation.read(jpeg(tiff(0, false))))
        // An orientation entry that is not one SHORT is ignored. zh-CN: 不是单个 SHORT 的方向条目被忽略.
        assertEquals(1, JpegExifOrientation.read(jpeg(tiff(6, true, type = 4))))
        assertEquals(1, JpegExifOrientation.read(jpeg(tiff(6, true, count = 2))))
        val badOrder = tiff(6, true).also { it[0] = 0x58; it[1] = 0x58 }
        assertEquals(1, JpegExifOrientation.read(jpeg(badOrder)))
        val badMagic = tiff(6, false).also { it[2] = 0x2B }
        assertEquals(1, JpegExifOrientation.read(jpeg(badMagic)))
        val farIfd = tiff(6, true).also { it[7] = 0x7F }
        assertEquals(1, JpegExifOrientation.read(jpeg(farIfd)))
    }

    @Test
    fun everyTruncationReadsAsNormalWithoutThrowing() {
        for (bigEndian in listOf(true, false)) {
            val full = jpeg(tiff(6, bigEndian))
            val app1End = 2 + 18 + 4 + 6 + tiff(6, bigEndian).size
            for (length in 0 until app1End) {
                assertEquals("length $length", 1, JpegExifOrientation.read(full.copyOf(length)))
            }
            for (length in app1End..full.size) {
                assertEquals("length $length", 6, JpegExifOrientation.read(full.copyOf(length)))
            }
        }
    }

    @Test
    fun eachOrientationShowsRowZeroAndColumnZeroWhereExifPlacesThem() {
        val w = 4
        val h = 3
        // Where the stored pixel (sx, sy) of a w x h image appears on screen, from the EXIF definitions of row 0 / column 0.
        // zh-CN: 由 EXIF 对第 0 行 / 第 0 列的定义得出 w x h 存储图像的像素 (sx, sy) 在屏幕上的位置.
        val expected: Map<Int, (Int, Int) -> Pair<Int, Int>> = mapOf(
            1 to { sx, sy -> sx to sy },
            2 to { sx, sy -> (w - 1 - sx) to sy },
            3 to { sx, sy -> (w - 1 - sx) to (h - 1 - sy) },
            4 to { sx, sy -> sx to (h - 1 - sy) },
            5 to { sx, sy -> sy to sx },
            6 to { sx, sy -> (h - 1 - sy) to sx },
            7 to { sx, sy -> (h - 1 - sy) to (w - 1 - sx) },
            8 to { sx, sy -> sy to (w - 1 - sx) },
        )
        expected.forEach { (orientation, place) ->
            val transform = CameraPixelTransform.fromExifOrientation(orientation)
            for (sy in 0 until h) for (sx in 0 until w) {
                assertEquals("orientation $orientation ($sx, $sy)", place(sx, sy), transform.map(sx, sy, w, h))
            }
        }
        assertEquals(CameraPixelTransform.IDENTITY, CameraPixelTransform.fromExifOrientation(0))
        assertEquals(CameraPixelTransform.IDENTITY, CameraPixelTransform.fromExifOrientation(9))
    }
}
