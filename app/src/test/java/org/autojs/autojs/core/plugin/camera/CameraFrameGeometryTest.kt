package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * The frame layout of a `startAnalysis` answer and the checks of one frame (3-Prism Camera roadmap appendix C steps 1 and
 * 3): row-packed RGBA_8888, three blocks, sizes within the analysis limits; the views of a block and the frame file of
 * API 24 - 26 read exactly one frame from position 0.
 * zh-CN: `startAnalysis` 应答的帧布局与单帧检查 (3-Prism Camera 路线图附录 C 第 1, 3 步): RGBA_8888 行紧排, 三块, 尺寸在分析范围之内; 块视图与
 * API 24 - 26 的帧文件都从位置 0 读取恰好一帧.
 */
class CameraFrameGeometryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val geometry = CameraFrameGeometry(160, 120)

    private fun header(seq: Long = 1, index: Int = 0, width: Int = 160, height: Int = 120, rotation: Int = 90, applied: Int? = null) =
        CameraFrameHeader(seq, index, width, height, rotation, 1_000L, CameraContract.FACING_BACK, applied)

    private fun assertInternal(expectedFragment: String, block: () -> Unit) {
        try {
            block()
            fail("expected INTERNAL containing \"$expectedFragment\"")
        } catch (e: CameraPluginException) {
            assertEquals(CameraErrorCodes.INTERNAL, e.code)
            assertTrue(e.error.message, e.error.message.contains(expectedFragment))
        }
    }

    @Test
    fun theLayoutIsRowPackedRgba() {
        assertEquals(640, geometry.rowStride)
        assertEquals(160 * 120 * 4, geometry.byteCount)
    }

    @Test
    fun aWellFormedAnswerIsAccepted() {
        val sizes = List(CameraLimits.FRAME_BUFFER_COUNT) { geometry.byteCount.toLong() + it }
        assertEquals(geometry, CameraFrameGeometry.of(160, 120, 640, CameraContract.FORMAT_RGBA_8888, sizes))
        // The frame file path carries no blocks. zh-CN: 帧文件路径不携带块.
        assertEquals(geometry, CameraFrameGeometry.of(160, 120, 640, CameraContract.FORMAT_RGBA_8888, null))
    }

    @Test
    fun malformedAnswersAreInternal() {
        val sizes = List(CameraLimits.FRAME_BUFFER_COUNT) { geometry.byteCount.toLong() }
        val rgba = CameraContract.FORMAT_RGBA_8888
        assertInternal("missing") { CameraFrameGeometry.of(null, 120, 640, rgba, sizes) }
        assertInternal("outside") { CameraFrameGeometry.of(159, 120, 636, rgba, sizes) }
        assertInternal("outside") { CameraFrameGeometry.of(1920, 1081, 7680, rgba, sizes) }
        assertInternal("rowStride") { CameraFrameGeometry.of(160, 120, 704, rgba, sizes) }
        assertInternal("format") { CameraFrameGeometry.of(160, 120, 640, "NV21", sizes) }
        assertInternal("buffers instead of") { CameraFrameGeometry.of(160, 120, 640, rgba, sizes.take(2)) }
        assertInternal("buffer 2 holds") { CameraFrameGeometry.of(160, 120, 640, rgba, sizes.mapIndexed { i, s -> if (i == 2) s - 1 else s }) }
    }

    @Test
    fun checkFrameNamesTheFirstProblem() {
        assertNull(geometry.checkFrame(header(), lastSeq = 0))
        listOf(0, 90, 180, 270).forEach { assertNull(geometry.checkFrame(header(rotation = it), lastSeq = 0)) }
        assertTrue(geometry.checkFrame(header(index = -1), 0)!!.contains("buffer index"))
        assertTrue(geometry.checkFrame(header(index = CameraLimits.FRAME_BUFFER_COUNT), 0)!!.contains("buffer index"))
        assertTrue(geometry.checkFrame(header(width = 320), 0)!!.contains("frame size"))
        assertTrue(geometry.checkFrame(header(rotation = 45), 0)!!.contains("rotation"))
        assertTrue(geometry.checkFrame(header(seq = 3), lastSeq = 3)!!.contains("does not follow"))
    }

    @Test
    fun aFrameThePluginTurnedHasTheAnsweredSidesSwappedAfterAQuarterTurn() {
        // Roadmap appendix D Q66 (a): the header carries the size in the block and the turn the plugin applied.
        // zh-CN: 路线图附录 D Q66 (a): 帧头携带块内尺寸与插件已施加的旋转.
        listOf(90, 270).forEach { applied ->
            assertNull(geometry.checkFrame(header(width = 120, height = 160, rotation = 0, applied = applied), 0))
            assertEquals(120, geometry.frameWidth(applied))
            assertEquals(160, geometry.frameHeight(applied))
            val unturned = geometry.checkFrame(header(rotation = 0, applied = applied), 0)!!
            assertTrue(unturned, unturned.contains("frame size 160x120") && unturned.contains("turned by $applied (120x160)"))
        }
        listOf(0, 180).forEach { applied ->
            assertNull(geometry.checkFrame(header(rotation = 0, applied = applied), 0))
            assertTrue(geometry.checkFrame(header(width = 120, height = 160, rotation = 0, applied = applied), 0)!!.contains("frame size"))
        }
        // A frame without the key keeps the answered size, even when its rotation is a quarter turn (an older plugin).
        // zh-CN: 不带该键的帧保持应答的尺寸, 即使其旋转是四分之一圈 (旧插件).
        assertEquals(160, geometry.frameWidth(null))
        assertTrue(geometry.checkFrame(header(width = 120, height = 160, rotation = 90), 0)!!.contains("frame size"))
        assertTrue(geometry.checkFrame(header(width = 120, height = 160, rotation = 0, applied = 45), 0)!!.contains("applied rotation 45"))
        // The byte count is the same whichever way the frame stands.
        // zh-CN: 不论帧朝哪个方向, 字节数都相同.
        assertEquals(geometry.byteCount, geometry.frameWidth(90) * geometry.frameHeight(90) * CameraLimits.BYTES_PER_PIXEL)
    }

    @Test
    fun theCameraRotationIsTheAppliedTurnPlusTheTurnLeft() {
        assertEquals(90, header(rotation = 90).cameraRotationDegrees)
        assertEquals(270, header(rotation = 0, applied = 270).cameraRotationDegrees)
        assertEquals(0, header(rotation = 90, applied = 270).cameraRotationDegrees)
        assertEquals(180, header(rotation = 90, applied = 90).cameraRotationDegrees)
    }

    @Test
    fun frameViewReadsOneFrameFromTheStartWithoutMovingTheBlock() {
        val block = ByteBuffer.allocate(geometry.byteCount + 64)
        repeat(block.capacity()) { block.put(it, (it % 251).toByte()) }
        block.position(17)
        val first = geometry.frameView(block)
        assertEquals(0, first.position())
        assertEquals(geometry.byteCount, first.limit())
        assertTrue(first.isReadOnly)
        first.position(first.limit())
        // A second view starts over, the block keeps its own position. zh-CN: 第二个视图重新开始, 块保持自己的位置.
        val second = geometry.frameView(block)
        assertEquals(0, second.position())
        assertEquals(17, block.position())
        assertEquals((geometry.byteCount - 1) % 251, second.get(geometry.byteCount - 1).toInt() and 0xFF)
        assertInternal("frame block holds") { geometry.frameView(ByteBuffer.allocate(geometry.byteCount - 1)) }
    }

    @Test
    fun readFrameReadsTheFrameFileFromPositionZero() {
        val file = folder.newFile("frame.bin")
        val bytes = ByteArray(geometry.byteCount + 10) { (it % 253).toByte() }
        file.writeBytes(bytes)
        RandomAccessFile(file, "r").use { raf ->
            val channel = raf.channel
            channel.position(100)
            val target = ByteBuffer.allocate(geometry.byteCount + 32)
            val frame = geometry.readFrame(channel, target)
            assertEquals(0, frame.position())
            assertEquals(geometry.byteCount, frame.limit())
            assertEquals(bytes[0], frame.get(0))
            assertEquals(bytes[geometry.byteCount - 1], frame.get(geometry.byteCount - 1))
            // Reading again gives the same frame. zh-CN: 再次读取得到同一帧.
            assertEquals(bytes[5], geometry.readFrame(channel, target).get(5))
            assertInternal("frame scratch holds") { geometry.readFrame(channel, ByteBuffer.allocate(16)) }
        }
        val short = folder.newFile("short.bin")
        short.writeBytes(ByteArray(geometry.byteCount - 1))
        RandomAccessFile(short, "r").use { raf ->
            assertInternal("frame file holds") { geometry.readFrame(raf.channel, ByteBuffer.allocate(geometry.byteCount)) }
        }
    }
}
