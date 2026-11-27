package org.autojs.autojs.core.plugin.camera

/**
 * Reads the EXIF orientation (tag 0x0112 of IFD0) of a JPEG (3-Prism Camera roadmap D45: the host always honors EXIF,
 * the plugin flips it for a mirrored capture). Only the marker segments before the image data are scanned; a JPEG
 * without EXIF, a malformed header or a value outside 1 - 8 reads as [NORMAL]. Pure Kotlin, so the JVM tests feed it
 * samples of all eight orientations in both byte orders.
 * zh-CN: 读取 JPEG 的 EXIF 方向 (IFD0 的 0x0112 标签; 3-Prism Camera 路线图 D45: 宿主总是遵循 EXIF, 镜像拍照由插件翻转它). 只扫描图像数据之前的
 * 标记段; 无 EXIF, 头部格式错误或取值不在 1 - 8 时视为 [NORMAL]. 纯 Kotlin 实现, JVM 测试以两种字节序提供全部 8 个方向的样本.
 */
object JpegExifOrientation {

    const val NORMAL = 1

    private const val TAG_ORIENTATION = 0x0112
    private const val TYPE_SHORT = 3
    private const val MARKER_SOI = 0xD8
    private const val MARKER_EOI = 0xD9
    private const val MARKER_SOS = 0xDA
    private const val MARKER_APP1 = 0xE1
    private val EXIF_HEADER = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0x00, 0x00)

    fun read(jpeg: ByteArray): Int = try {
        scan(jpeg)
    } catch (_: IndexOutOfBoundsException) {
        NORMAL
    }

    private fun scan(jpeg: ByteArray): Int {
        if (jpeg.size < 4 || u8(jpeg, 0) != 0xFF || u8(jpeg, 1) != MARKER_SOI) return NORMAL
        var offset = 2
        while (offset + 4 <= jpeg.size) {
            if (u8(jpeg, offset) != 0xFF) return NORMAL
            var marker = u8(jpeg, offset + 1)
            // Fill bytes: any number of 0xFF may precede a marker. zh-CN: 填充字节: 标记前可以有任意个 0xFF.
            while (marker == 0xFF) {
                offset++
                marker = u8(jpeg, offset + 1)
            }
            offset += 2
            when (marker) {
                MARKER_SOS, MARKER_EOI -> return NORMAL
                0x01, in 0xD0..0xD7 -> continue
            }
            val length = u16(jpeg, offset, bigEndian = true)
            if (length < 2 || offset + length > jpeg.size) return NORMAL
            if (marker == MARKER_APP1 && length >= 2 + EXIF_HEADER.size + 8 && startsWith(jpeg, offset + 2, EXIF_HEADER)) {
                val orientation = readTiff(jpeg, offset + 2 + EXIF_HEADER.size, offset + length)
                if (orientation != null) return orientation
            }
            offset += length
        }
        return NORMAL
    }

    /** The orientation in the TIFF structure at [start] (bounded by [end]), or null when it has none. zh-CN: [start] 处 TIFF 结构中的方向 (以 [end] 为界), 没有时为 null. */
    private fun readTiff(data: ByteArray, start: Int, end: Int): Int? {
        val bigEndian = when {
            u8(data, start) == 0x4D && u8(data, start + 1) == 0x4D -> true
            u8(data, start) == 0x49 && u8(data, start + 1) == 0x49 -> false
            else -> return null
        }
        if (u16(data, start + 2, bigEndian) != 0x2A) return null
        val ifd = start + u32(data, start + 4, bigEndian)
        if (ifd < start + 8 || ifd + 2 > end) return null
        val count = u16(data, ifd, bigEndian)
        for (index in 0 until count) {
            val entry = ifd + 2 + index * 12
            if (entry + 12 > end) return null
            if (u16(data, entry, bigEndian) != TAG_ORIENTATION) continue
            if (u16(data, entry + 2, bigEndian) != TYPE_SHORT || u32(data, entry + 4, bigEndian) != 1) return null
            val value = u16(data, entry + 8, bigEndian)
            return if (value in 1..8) value else NORMAL
        }
        return null
    }

    private fun startsWith(data: ByteArray, offset: Int, prefix: ByteArray): Boolean =
        offset + prefix.size <= data.size && prefix.indices.all { data[offset + it] == prefix[it] }

    private fun u8(data: ByteArray, offset: Int): Int = data[offset].toInt() and 0xFF

    private fun u16(data: ByteArray, offset: Int, bigEndian: Boolean): Int =
        if (bigEndian) (u8(data, offset) shl 8) or u8(data, offset + 1) else (u8(data, offset + 1) shl 8) or u8(data, offset)

    private fun u32(data: ByteArray, offset: Int, bigEndian: Boolean): Int {
        val value = if (bigEndian) {
            (u8(data, offset).toLong() shl 24) or (u8(data, offset + 1).toLong() shl 16) or (u8(data, offset + 2).toLong() shl 8) or u8(data, offset + 3).toLong()
        } else {
            (u8(data, offset + 3).toLong() shl 24) or (u8(data, offset + 2).toLong() shl 16) or (u8(data, offset + 1).toLong() shl 8) or u8(data, offset).toLong()
        }
        return if (value > Int.MAX_VALUE) -1 else value.toInt()
    }
}
