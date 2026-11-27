package org.autojs.autojs.core.plugin.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Upright rotation and mirroring of analysis frames (3-Prism Camera roadmap D19): the matrix handed to
 * `Matrix.setValues`, applied to the pixel centers of a fake 4 x 3 frame, moves every pixel where a clockwise quarter turn
 * and a mirror of the result put it, and each transform is a permutation of the output pixels.
 * zh-CN: 分析帧的旋正与镜像 (3-Prism Camera 路线图 D19): 交给 `Matrix.setValues` 的矩阵作用于 4 x 3 假帧的像素中心, 每个像素都落在顺时针四分之一圈
 * 旋转加结果镜像所规定的位置, 且每个变换都是输出像素的一个置换.
 */
class CameraPixelTransformTest {

    private val w = 4
    private val h = 3

    @Test
    fun eachQuarterTurnMovesPixelsClockwise() {
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals(x to y, CameraPixelTransform(0, false).map(x, y, w, h))
            assertEquals((h - 1 - y) to x, CameraPixelTransform(90, false).map(x, y, w, h))
            assertEquals((w - 1 - x) to (h - 1 - y), CameraPixelTransform(180, false).map(x, y, w, h))
            assertEquals(y to (w - 1 - x), CameraPixelTransform(270, false).map(x, y, w, h))
        }
    }

    @Test
    fun theMirrorFlipsTheRotatedImage() {
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals((w - 1 - x) to y, CameraPixelTransform(0, true).map(x, y, w, h))
            assertEquals(y to x, CameraPixelTransform(90, true).map(x, y, w, h))
            assertEquals(x to (h - 1 - y), CameraPixelTransform(180, true).map(x, y, w, h))
            assertEquals((h - 1 - y) to (w - 1 - x), CameraPixelTransform(270, true).map(x, y, w, h))
        }
    }

    @Test
    fun everyTransformIsAPermutationOfTheOutput() {
        listOf(0, 90, 180, 270).forEach { rotation ->
            listOf(false, true).forEach { mirror ->
                val transform = CameraPixelTransform(rotation, mirror)
                val outW = transform.outputWidth(w, h)
                val outH = transform.outputHeight(w, h)
                assertEquals(w * h, outW * outH)
                val hits = BooleanArray(outW * outH)
                for (y in 0 until h) for (x in 0 until w) {
                    val (ox, oy) = transform.map(x, y, w, h)
                    assertTrue("$transform ($x, $y) -> ($ox, $oy)", ox in 0 until outW && oy in 0 until outH)
                    assertFalse("$transform hits ($ox, $oy) twice", hits[oy * outW + ox])
                    hits[oy * outW + ox] = true
                }
            }
        }
    }

    @Test
    fun theMatrixHasTheSetValuesLayout() {
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f), CameraPixelTransform.IDENTITY.matrixValues(w, h), 0f)
        assertArrayEquals(floatArrayOf(0f, -1f, 3f, 1f, 0f, 0f, 0f, 0f, 1f), CameraPixelTransform(90, false).matrixValues(w, h), 0f)
        assertArrayEquals(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f), CameraPixelTransform(90, true).matrixValues(w, h), 0f)
    }

    @Test
    fun framesRotateUprightUnlessAskedNotTo() {
        assertEquals(CameraPixelTransform(270, false), CameraPixelTransform.forFrame(270, upright = true, mirror = false))
        assertEquals(CameraPixelTransform(0, true), CameraPixelTransform.forFrame(270, upright = false, mirror = true))
        assertTrue(CameraPixelTransform.forFrame(90, upright = false, mirror = false).isIdentity)
        // Roadmap appendix D Q66 (a): a frame the plugin turned needs only the mirror, or the turn back without upright.
        // zh-CN: 路线图附录 D Q66 (a): 插件已旋正的帧只需镜像; 不旋正时转回传感器方向.
        listOf(0, 90, 180, 270).forEach { applied ->
            assertTrue(CameraPixelTransform.forFrame(0, upright = true, mirror = false, appliedRotationDegrees = applied).isIdentity)
            assertEquals(CameraPixelTransform(0, true), CameraPixelTransform.forFrame(0, upright = true, mirror = true, appliedRotationDegrees = applied))
            assertEquals(CameraPixelTransform((360 - applied) % 360, true), CameraPixelTransform.forFrame(0, upright = false, mirror = true, appliedRotationDegrees = applied))
        }
        assertTrue(CameraPixelTransform(90, false).swapsSides)
        assertFalse(CameraPixelTransform(180, true).swapsSides)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aRotationOffTheQuarterTurnsIsRejected() {
        CameraPixelTransform(45, false)
    }
}
