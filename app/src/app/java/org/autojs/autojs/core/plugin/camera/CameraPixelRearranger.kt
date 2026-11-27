package org.autojs.autojs.core.plugin.camera

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer

/**
 * Moves the pixels of one analysis frame where a [CameraPixelTransform] puts them, in a single pass from the frame block
 * into one reused array (3-Prism Camera roadmap appendix D Q63 (a)): rotation and mirror together become one address
 * step per source column and one per source row, read off [CameraPixelTransform.map], so the result is the same
 * permutation the `Matrix` of [CameraPixelTransform.matrixValues] draws, without an intermediate `Bitmap` and without a
 * resampling draw. Pixels move as whole 32-bit words in native byte order, so the RGBA bytes of the plugin reach the
 * `Bitmap` unchanged (`Bitmap.copyPixelsFromBuffer` copies the words as they are). Frames whose sides swap go through
 * bands of [BAND_ROWS] source rows so that the writes of a band stay within a few cache lines.
 *
 * Not thread safe: [CameraFrameTransport] calls it under its own lock, and the array of [rearrange] is valid until the
 * next call. Pure Kotlin, so the JVM tests check every rotation and mirror on fake frames.
 *
 * zh-CN: 把一帧分析帧的像素移到 [CameraPixelTransform] 规定的位置, 一趟完成, 从帧块直接写入一个复用的数组 (3-Prism Camera 路线图附录 D Q63 (a)):
 * 旋转与镜像合成为 "每个源列一个地址步长, 每个源行一个地址步长", 二者从 [CameraPixelTransform.map] 读出, 因此结果与按
 * [CameraPixelTransform.matrixValues] 的 `Matrix` 绘制得到的置换相同, 但不需要中间 `Bitmap`, 也没有重采样绘制. 像素以本机字节序的 32 位字整体移动,
 * 因此插件给出的 RGBA 字节原样到达 `Bitmap` (`Bitmap.copyPixelsFromBuffer` 按原样拷贝这些字). 宽高互换的帧按 [BAND_ROWS] 个源行为一段处理,
 * 使一段的写入集中在少数几个缓存行内.
 *
 * 非线程安全: [CameraFrameTransport] 在自身锁内调用它, [rearrange] 返回的数组在下次调用前有效. 纯 Kotlin 实现, JVM 测试用假帧检查每种旋转与镜像.
 */
internal class CameraPixelRearranger(val width: Int, val height: Int) {

    init {
        require(width > 0 && height > 0) { "frame size ${width}x$height is empty" }
    }

    private var output: IntArray? = null

    private var band: IntArray? = null

    /**
     * Reads `width * height` pixels from the position of [source] onwards (it advances by that many) and returns them
     * moved by [transform], row by row in the output size of [transform]. The array is reused by the next call.
     * zh-CN: 从 [source] 的当前位置起读取 `width * height` 个像素 ([source] 随之前进相同个数), 返回按 [transform] 移动后的像素, 按 [transform] 的输出尺寸
     * 逐行排列. 该数组在下一次调用时被复用.
     */
    fun rearrange(source: IntBuffer, transform: CameraPixelTransform): IntArray {
        val count = width * height
        require(source.remaining() >= count) { "frame holds ${source.remaining()} pixels, below $count" }
        val out = output ?: IntArray(count).also { output = it }
        val outWidth = transform.outputWidth(width, height)
        val origin = indexOf(transform.map(0, 0, width, height), outWidth)
        val stepX = indexOf(transform.map(1, 0, width, height), outWidth) - origin
        val stepY = indexOf(transform.map(0, 1, width, height), outWidth) - origin
        if (transform.swapsSides) {
            rearrangeInBands(source, out, origin, stepX, stepY)
        } else {
            rearrangeByRows(source, out, origin, stepX, stepY)
        }
        return out
    }

    /** Rotation 0 or 180: each source row lands on one output row. zh-CN: 旋转 0 或 180: 每个源行落在一个输出行上. */
    private fun rearrangeByRows(source: IntBuffer, out: IntArray, origin: Int, stepX: Int, stepY: Int) {
        if (stepX == 1) {
            for (y in 0 until height) source.get(out, origin + y * stepY, width)
            return
        }
        val row = bandOf(1)
        for (y in 0 until height) {
            source.get(row, 0, width)
            var d = origin + y * stepY
            for (x in 0 until width) {
                out[d] = row[x]
                d += stepX
            }
        }
    }

    /**
     * Rotation 90 or 270: a source row lands on one output column, so a band of rows is read first and each source
     * column of the band is written as a short run within one output row.
     * zh-CN: 旋转 90 或 270: 一个源行落在一个输出列上, 因此先读入一段源行, 再把这段中的每个源列写成某个输出行内的一小段连续像素.
     */
    private fun rearrangeInBands(source: IntBuffer, out: IntArray, origin: Int, stepX: Int, stepY: Int) {
        val rows = bandOf(BAND_ROWS)
        var y = 0
        while (y < height) {
            val n = minOf(BAND_ROWS, height - y)
            source.get(rows, 0, n * width)
            val base = origin + y * stepY
            for (x in 0 until width) {
                var d = base + x * stepX
                var s = x
                for (k in 0 until n) {
                    out[d] = rows[s]
                    d += stepY
                    s += width
                }
            }
            y += n
        }
    }

    private fun bandOf(rows: Int): IntArray {
        val size = rows * width
        band?.takeIf { it.size >= size }?.let { return it }
        return IntArray(maxOf(size, BAND_ROWS * width)).also { band = it }
    }

    private fun indexOf(point: Pair<Int, Int>, outWidth: Int): Int = point.second * outWidth + point.first

    companion object {

        /** Source rows per band when the sides swap. zh-CN: 宽高互换时每段的源行数. */
        const val BAND_ROWS = 16

        /**
         * [frame] (RGBA bytes, position 0, limit at the end of the frame) as pixels: 32-bit words in native byte order,
         * the layout `Bitmap.copyPixelsFromBuffer` copies. The order of [frame] is set to native.
         * zh-CN: 把 [frame] (RGBA 字节, 位置 0, 上限位于帧末尾) 视为像素: 本机字节序的 32 位字, 即 `Bitmap.copyPixelsFromBuffer` 所拷贝的布局. [frame]
         * 的字节序被设为本机字节序.
         */
        fun pixelsOf(frame: ByteBuffer): IntBuffer = frame.order(ByteOrder.nativeOrder()).asIntBuffer()
    }
}
