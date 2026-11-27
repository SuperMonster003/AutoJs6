package org.autojs.autojs.core.plugin.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer

/**
 * The single-pass pixel move of analysis frames (3-Prism Camera roadmap D19, appendix D Q63 (a)): for every rotation and
 * mirror, on frames whose sides are odd, even, square, taller than a band and not a multiple of it, each source pixel
 * lands exactly where [CameraPixelTransform.map] (the discrete reading of the `Matrix` the host drew before) puts it;
 * hand-written expectations of a 3 x 2 frame check the same independently; RGBA bytes come out as they went in; the
 * reused arrays carry nothing over from the previous frame.
 * zh-CN: 分析帧的一趟像素移动 (3-Prism Camera 路线图 D19, 附录 D Q63 (a)): 对每种旋转与镜像, 在边长为奇数, 偶数, 正方形, 高于一段且不是段长整数倍的帧上,
 * 每个源像素都恰好落在 [CameraPixelTransform.map] (宿主此前绘制所用 `Matrix` 的离散形式) 规定的位置; 3 x 2 帧的手写期望值独立验证同一结论;
 * RGBA 字节原样输出; 复用的数组不会带入上一帧的内容.
 */
class CameraPixelRearrangerTest {

    private val transforms = listOf(0, 90, 180, 270).flatMap { rotation -> listOf(CameraPixelTransform(rotation, false), CameraPixelTransform(rotation, true)) }

    private fun frame(width: Int, height: Int, salt: Int = 0) = IntArray(width * height) { (it + 1) * 7919 + salt }

    @Test
    fun everyPixelLandsWhereTheMatrixPutsIt() {
        val sizes = listOf(4 to 3, 3 to 4, 5 to 5, 7 to 2, 2 to 7, 1 to 5, 5 to 1, 33 to 37, 640 to 480 / 16 + 3)
        sizes.forEach { (w, h) ->
            val rearranger = CameraPixelRearranger(w, h)
            transforms.forEach { transform ->
                val source = frame(w, h)
                val out = rearranger.rearrange(IntBuffer.wrap(source), transform)
                val outW = transform.outputWidth(w, h)
                assertEquals(w * h, out.size)
                for (y in 0 until h) for (x in 0 until w) {
                    val (ox, oy) = transform.map(x, y, w, h)
                    assertEquals("$transform ${w}x$h ($x, $y) -> ($ox, $oy)", source[y * w + x], out[oy * outW + ox])
                }
            }
        }
    }

    @Test
    fun aFrameThePluginTurnedComesOutAsTheHostTurnedOne() {
        // Roadmap appendix D Q66 (a): an older plugin sends the sensor image (the host turns and mirrors it), a newer one
        // the image turned by the applied rotation (the host only mirrors it, or turns it back without upright). Both
        // give the script the same pixels.
        // zh-CN: 路线图附录 D Q66 (a): 旧插件发送传感器图像 (宿主旋正并镜像), 新插件发送已按施加角度旋转的图像 (宿主只镜像, 不旋正时转回). 两者给脚本的像素相同.
        val sizes = listOf(4 to 3, 5 to 5, 33 to 37, 640 to 480 / 16 + 3)
        sizes.forEach { (w, h) ->
            val geometry = CameraFrameGeometry(w, h)
            val sensor = frame(w, h, salt = 11)
            listOf(0, 90, 180, 270).forEach { rotation ->
                val turned = CameraPixelRearranger(w, h).rearrange(IntBuffer.wrap(sensor), CameraPixelTransform(rotation, false)).copyOf()
                val frameW = geometry.frameWidth(rotation)
                val frameH = geometry.frameHeight(rotation)
                assertEquals(CameraPixelTransform(rotation, false).outputWidth(w, h), frameW)
                listOf(true, false).forEach { upright ->
                    listOf(false, true).forEach { mirror ->
                        val label = "${w}x$h rotation $rotation upright $upright mirror $mirror"
                        val oldTransform = CameraPixelTransform.forFrame(rotation, upright, mirror)
                        val expected = CameraPixelRearranger(w, h).rearrange(IntBuffer.wrap(sensor), oldTransform).copyOf()
                        val newTransform = CameraPixelTransform.forFrame(0, upright, mirror, appliedRotationDegrees = rotation)
                        val actual = if (newTransform.isIdentity) turned else CameraPixelRearranger(frameW, frameH).rearrange(IntBuffer.wrap(turned), newTransform)
                        assertEquals(label, oldTransform.outputWidth(w, h), newTransform.outputWidth(frameW, frameH))
                        assertArrayEquals(label, expected, actual)
                    }
                }
            }
        }
    }

    @Test
    fun aThreeByTwoFrameMatchesTheHandWrittenTurns() {
        // a b c
        // d e f
        val a = 1
        val b = 2
        val c = 3
        val d = 4
        val e = 5
        val f = 6
        val source = intArrayOf(a, b, c, d, e, f)
        val expected = mapOf(
            CameraPixelTransform(0, false) to intArrayOf(a, b, c, d, e, f),
            CameraPixelTransform(0, true) to intArrayOf(c, b, a, f, e, d),
            // Clockwise: the left column becomes the top row. zh-CN: 顺时针: 左列成为顶行.
            CameraPixelTransform(90, false) to intArrayOf(d, a, e, b, f, c),
            CameraPixelTransform(90, true) to intArrayOf(a, d, b, e, c, f),
            CameraPixelTransform(180, false) to intArrayOf(f, e, d, c, b, a),
            CameraPixelTransform(180, true) to intArrayOf(d, e, f, a, b, c),
            CameraPixelTransform(270, false) to intArrayOf(c, f, b, e, a, d),
            CameraPixelTransform(270, true) to intArrayOf(f, c, e, b, d, a),
        )
        val rearranger = CameraPixelRearranger(3, 2)
        expected.forEach { (transform, pixels) ->
            assertArrayEquals("$transform", pixels, rearranger.rearrange(IntBuffer.wrap(source), transform).copyOf())
        }
    }

    @Test
    fun rgbaBytesComeOutAsTheyWentIn() {
        val w = 5
        val h = 3
        val bytes = ByteArray(w * h * 4) { (it * 37 + 11).toByte() }
        // A read-only big-endian view, like the block view of the transport: pixelsOf switches it to native order.
        // zh-CN: 只读的大端视图, 与传输的块视图相同: pixelsOf 把它切换为本机字节序.
        val view = ByteBuffer.wrap(bytes).asReadOnlyBuffer()
        assertEquals(ByteOrder.BIG_ENDIAN, view.order())
        val transform = CameraPixelTransform(90, true)
        val out = CameraPixelRearranger(w, h).rearrange(CameraPixelRearranger.pixelsOf(view), transform)
        // What Bitmap.copyPixelsFromBuffer(IntBuffer.wrap(out)) copies: the words in native byte order.
        // zh-CN: Bitmap.copyPixelsFromBuffer(IntBuffer.wrap(out)) 所拷贝的内容: 本机字节序的字.
        val written = ByteBuffer.allocate(out.size * 4).order(ByteOrder.nativeOrder())
        written.asIntBuffer().put(out)
        val outW = transform.outputWidth(w, h)
        for (y in 0 until h) for (x in 0 until w) {
            val (ox, oy) = transform.map(x, y, w, h)
            val from = (y * w + x) * 4
            val to = (oy * outW + ox) * 4
            for (channel in 0 until 4) assertEquals("($x, $y) channel $channel", bytes[from + channel], written.get(to + channel))
        }
    }

    @Test
    fun theReusedArraysCarryNothingOver() {
        val w = 37
        val h = 21
        val rearranger = CameraPixelRearranger(w, h)
        transforms.forEachIndexed { n, transform ->
            val source = frame(w, h, salt = n * 1_000_003)
            val out = rearranger.rearrange(IntBuffer.wrap(source), transform)
            assertEquals("$transform is a permutation of its frame", source.sorted(), out.sorted())
        }
    }

    @Test
    fun theSourceAdvancesByOneFrame() {
        val w = 4
        val h = 3
        val source = IntBuffer.wrap(IntArray(w * h * 2) { it })
        val rearranger = CameraPixelRearranger(w, h)
        rearranger.rearrange(source, CameraPixelTransform(90, false))
        assertEquals(w * h, source.position())
        val second = rearranger.rearrange(source, CameraPixelTransform.IDENTITY)
        assertArrayEquals(IntArray(w * h) { w * h + it }, second.copyOf())
    }

    @Test(expected = IllegalArgumentException::class)
    fun aShortFrameIsRejected() {
        CameraPixelRearranger(4, 3).rearrange(IntBuffer.wrap(IntArray(11)), CameraPixelTransform(90, false))
    }
}
