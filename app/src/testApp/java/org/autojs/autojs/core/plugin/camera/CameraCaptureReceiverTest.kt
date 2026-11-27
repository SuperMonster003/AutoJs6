package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraErrorCodes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Reading and writing captured pictures (3-Prism Camera roadmap D13, appendix A.4, appendix D Q9): the read-only
 * picture is read up to the size limit (`LIMIT_EXCEEDED` with `limit` above it, `INTERNAL` when it differs from the
 * declared size or is empty), and `{path}` gets the bytes unchanged through a hidden staging file.
 * zh-CN: 照片的读取与写入 (3-Prism Camera 路线图 D13, 附录 A.4, 附录 D Q9): 只读照片按大小上限读取 (超过时为带 `limit` 的 `LIMIT_EXCEEDED`, 与声明大小不符或
 * 为空时为 `INTERNAL`), `{path}` 经隐藏的暂存文件原样得到这些字节.
 */
class CameraCaptureReceiverTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Hands out at most 7 bytes per read, as a pipe does. zh-CN: 每次至多给出 7 字节, 与管道类似. */
    private class Trickle(private val data: ByteArray) : InputStream() {
        private var position = 0
        override fun read(): Int = if (position < data.size) data[position++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (position >= data.size) return -1
            val n = minOf(len, 7, data.size - position)
            System.arraycopy(data, position, b, off, n)
            position += n
            return n
        }
    }

    private val picture = ByteArray(200) { (it * 31).toByte() }

    private fun failure(block: () -> Unit): CameraPluginException {
        try {
            block()
        } catch (e: CameraPluginException) {
            return e
        }
        fail("expected a CameraPluginException")
        throw AssertionError()
    }

    @Test
    fun thePictureIsReadWholeWithOrWithoutADeclaredSize() {
        assertArrayEquals(picture, CameraCaptureReceiver.readBounded(Trickle(picture), 200L, 1_000L))
        assertArrayEquals(picture, CameraCaptureReceiver.readBounded(Trickle(picture), null, 1_000L))
        assertArrayEquals(picture, CameraCaptureReceiver.readBounded(ByteArrayInputStream(picture), 0L, 200L))
    }

    @Test
    fun aPictureAboveTheLimitIsLimitExceededWithTheLimit() {
        val declared = failure { CameraCaptureReceiver.readBounded(Trickle(picture), 201L, 200L) }
        assertEquals(CameraErrorCodes.LIMIT_EXCEEDED, declared.code)
        assertEquals(200L, declared.error.limit)
        val undeclared = failure { CameraCaptureReceiver.readBounded(Trickle(picture), null, 199L) }
        assertEquals(CameraErrorCodes.LIMIT_EXCEEDED, undeclared.code)
        assertEquals(199L, undeclared.error.limit)
        // It declares less than it holds, and what it holds is above the limit. zh-CN: 声明少于实际, 实际又超过上限.
        val understated = failure { CameraCaptureReceiver.readBounded(Trickle(picture), 100L, 150L) }
        assertEquals(CameraErrorCodes.LIMIT_EXCEEDED, understated.code)
    }

    @Test
    fun aPictureThatDiffersFromItsDeclaredSizeIsInternal() {
        val short = failure { CameraCaptureReceiver.readBounded(Trickle(picture), 300L, 1_000L) }
        assertEquals(CameraErrorCodes.INTERNAL, short.code)
        assertTrue(short.error.message, short.error.message.contains("declares 300 bytes but holds 200"))
        val long = failure { CameraCaptureReceiver.readBounded(Trickle(picture), 100L, 1_000L) }
        assertEquals(CameraErrorCodes.INTERNAL, long.code)
        assertTrue(long.error.message, long.error.message.contains("declares 100 bytes but holds 200"))
        assertEquals(CameraErrorCodes.INTERNAL, failure { CameraCaptureReceiver.readBounded(Trickle(ByteArray(0)), null, 10L) }.code)
    }

    @Test
    fun theFileGetsTheBytesUnchangedAndNoStagingFileRemains() {
        val target = File(folder.root, "shots/2026/a.jpg")
        val written = CameraCaptureReceiver.writeAtomically(target, picture)
        assertEquals(target.absoluteFile, written)
        assertArrayEquals(picture, target.readBytes())
        // Overwriting an existing picture works and leaves only the target. zh-CN: 覆盖已有照片可行, 目录中只剩目标文件.
        val second = ByteArray(10) { 9 }
        CameraCaptureReceiver.writeAtomically(target, second)
        assertArrayEquals(second, target.readBytes())
        assertEquals(listOf("a.jpg"), target.parentFile!!.list()!!.toList())
    }

    @Test
    fun aDirectoryTargetIsInvalidArgument() {
        val directory = folder.newFolder("dir")
        assertEquals(CameraErrorCodes.INVALID_ARGUMENT, failure { CameraCaptureReceiver.writeAtomically(directory, picture) }.code)
        assertTrue(directory.isDirectory)
    }
}
