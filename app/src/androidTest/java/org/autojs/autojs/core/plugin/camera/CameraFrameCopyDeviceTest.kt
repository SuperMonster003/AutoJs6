package org.autojs.autojs.core.plugin.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Parcelable
import android.os.SharedMemory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraFrameKeys
import org.autojs.plugin.camera.api.CameraLimits
import org.autojs.plugin.camera.api.CameraResultKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

/**
 * The frame copy of the host on a real device, without the plugin (3-Prism Camera roadmap D19, appendix D Q63 (a)): for
 * every rotation and mirror, [CameraFrameTransport.copy] gives the same `Bitmap` as the `Matrix` draw the host used before
 * (`createBitmap` + `copyPixelsFromBuffer` + [CameraFrameTransport.transformed]), pixel for pixel, through shared memory
 * (API 27+) and through frame files, and each pixel keeps the RGBA bytes of its source. [copyBenchmark] times both ways
 * on the same frames and logs `COPY_BENCH` lines (P50 / P95 milliseconds) under the tag `CameraFrameCopyIT`; argument
 * `prismCopyRounds` (default 90). [pluginTurnedFramesMatchTheHostTurn] covers frames the plugin already turned (roadmap
 * appendix D Q66 (a)): the block holds the turned image with its sides swapped after a quarter turn, the host only
 * mirrors, and the script gets the pixels of the host's own turn.
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.camera.CameraFrameCopyDeviceTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * zh-CN: 宿主在真机上的帧拷贝, 不需要插件 (3-Prism Camera 路线图 D19, 附录 D Q63 (a)): 对每种旋转与镜像, [CameraFrameTransport.copy] 得到的 `Bitmap`
 * 与宿主此前的 `Matrix` 绘制 (`createBitmap` + `copyPixelsFromBuffer` + [CameraFrameTransport.transformed]) 逐像素相同, 经共享内存 (API 27+) 与经帧文件
 * 都是如此, 且每个像素保留其源像素的 RGBA 字节. [copyBenchmark] 在相同的帧上为两种做法计时, 以标签 `CameraFrameCopyIT` 记录 `COPY_BENCH` 行 (P50 / P95
 * 毫秒); 参数 `prismCopyRounds` (默认 90). [pluginTurnedFramesMatchTheHostTurn] 覆盖插件已旋正的帧 (路线图附录 D Q66 (a)): 块内是旋转后的图像,
 * 转过四分之一圈时宽高互换, 宿主只做镜像, 脚本得到的像素与宿主自己旋正时相同.
 */
class CameraFrameCopyDeviceTest {

    private val transforms = listOf(0, 90, 180, 270).flatMap { rotation -> listOf(CameraPixelTransform(rotation, false), CameraPixelTransform(rotation, true)) }

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun sharedMemoryCopiesMatchTheMatrixDraw() {
        assumeTrue("SharedMemory blocks need API 27+", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
        val width = 322
        val height = 242
        val bytes = pattern(width, height)
        sharedMemoryTransport(width, height, bytes).use { transport ->
            transforms.forEachIndexed { n, transform -> check(transport, frame(n + 1L, n % CameraLimits.FRAME_BUFFER_COUNT, width, height, null), transform, bytes, width, height) }
        }
    }

    @Test
    fun frameFileCopiesMatchTheMatrixDraw() {
        val width = 322
        val height = 242
        val bytes = pattern(width, height)
        val file = File(context.cacheDir, "prism-copy-test.rgba").apply { writeBytes(bytes) }
        try {
            CameraFrameTransport.open(answer(width, height, null)).use { transport ->
                assertTrue(!transport.sharedMemory)
                transforms.forEachIndexed { n, transform ->
                    val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    check(transport, frame(n + 1L, n % CameraLimits.FRAME_BUFFER_COUNT, width, height, fd), transform, bytes, width, height)
                }
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun pluginTurnedFramesMatchTheHostTurn() {
        val width = 322
        val height = 242
        val sensor = pattern(width, height)
        val geometry = CameraFrameGeometry(width, height)
        listOf(0, 90, 180, 270).forEach { applied ->
            val turned = turn(sensor, width, height, applied)
            val frameWidth = geometry.frameWidth(applied)
            val frameHeight = geometry.frameHeight(applied)
            val file = File(context.cacheDir, "prism-copy-turned.rgba").apply { writeBytes(turned) }
            try {
                val transports = buildList {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) add(sharedMemoryTransport(width, height, turned))
                    add(CameraFrameTransport.open(answer(width, height, null)))
                }
                transports.forEach { transport ->
                    transport.use {
                        listOf(false, true).forEachIndexed { n, mirror ->
                            val fd = if (transport.sharedMemory) null else ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                            val pending = frame(n + 1L, n, frameWidth, frameHeight, fd, applied)
                            assertEquals(null, geometry.checkFrame(pending.header, n.toLong()))
                            val transform = CameraPixelTransform.forFrame(pending.header.rotationDegrees, upright = true, mirror = mirror, appliedRotationDegrees = applied)
                            assertEquals(mirror, !transform.isIdentity)
                            // The pixels the host gave before the plugin turned frames: the Matrix draw of the sensor image.
                            // zh-CN: 插件旋正之前宿主给出的像素: 传感器图像的 Matrix 绘制.
                            val hostTurn = CameraPixelTransform(applied, mirror)
                            val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            raw.copyPixelsFromBuffer(ByteBuffer.wrap(sensor))
                            val drawn = CameraFrameTransport.transformed(raw, hostTurn)
                            val copied = transport.copy(pending, transform)
                            try {
                                val label = "applied $applied mirror $mirror sharedMemory ${transport.sharedMemory}"
                                assertEquals("$label width", hostTurn.outputWidth(width, height), copied.width)
                                assertEquals("$label height", hostTurn.outputHeight(width, height), copied.height)
                                assertTrue("$label differs from the host turn at ${firstDifference(copied, drawn)}", copied.sameAs(drawn))
                            } finally {
                                copied.recycle()
                                drawn.recycle()
                            }
                        }
                    }
                }
            } finally {
                file.delete()
            }
        }
    }

    @Test
    fun copyBenchmark() {
        assumeTrue("SharedMemory blocks need API 27+", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
        val rounds = InstrumentationRegistry.getArguments().getString("prismCopyRounds")?.toIntOrNull()?.coerceIn(10, 1000) ?: 90
        listOf(640 to 480, 1280 to 720).forEach { (width, height) ->
            val bytes = pattern(width, height)
            val direct = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); flip() }
            sharedMemoryTransport(width, height, bytes).use { transport ->
                listOf(CameraPixelTransform(90, false), CameraPixelTransform(270, true), CameraPixelTransform.IDENTITY).forEach { transform ->
                    val before = ArrayList<Long>()
                    val after = ArrayList<Long>()
                    repeat(WARM_UP_ROUNDS + rounds) { n ->
                        val oldStarted = System.nanoTime()
                        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        raw.copyPixelsFromBuffer(direct.duplicate())
                        CameraFrameTransport.transformed(raw, transform).recycle()
                        val newStarted = System.nanoTime()
                        transport.copy(frame(n + 1L, n % CameraLimits.FRAME_BUFFER_COUNT, width, height, null), transform).recycle()
                        val newEnded = System.nanoTime()
                        if (n >= WARM_UP_ROUNDS) {
                            before += newStarted - oldStarted
                            after += newEnded - newStarted
                        }
                    }
                    Log.i(TAG, "COPY_BENCH api=${Build.VERSION.SDK_INT} size=${width}x$height transform=${transform.rotationDegrees}${if (transform.mirror) "m" else ""} rounds=$rounds matrixDraw=${percentiles(before)} singlePass=${percentiles(after)}")
                }
            }
        }
    }

    private fun check(transport: CameraFrameTransport, pending: CameraPendingFrame, transform: CameraPixelTransform, bytes: ByteArray, width: Int, height: Int) {
        val copied = transport.copy(pending, transform)
        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        raw.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        val drawn = CameraFrameTransport.transformed(raw, transform)
        try {
            assertEquals("$transform width", transform.outputWidth(width, height), copied.width)
            assertEquals("$transform height", transform.outputHeight(width, height), copied.height)
            assertTrue("$transform differs from the Matrix draw at ${firstDifference(copied, drawn)}", copied.sameAs(drawn))
            for (y in 0 until height step 17) for (x in 0 until width step 23) {
                val (ox, oy) = transform.map(x, y, width, height)
                val at = (y * width + x) * 4
                val expected = Color.argb(bytes[at + 3].toInt() and 0xff, bytes[at].toInt() and 0xff, bytes[at + 1].toInt() and 0xff, bytes[at + 2].toInt() and 0xff)
                assertEquals("$transform ($x, $y) -> ($ox, $oy)", expected, copied.getPixel(ox, oy))
            }
        } finally {
            copied.recycle()
            drawn.recycle()
        }
    }

    /** The answer of `startAnalysis` sent through a `Parcel`, as the Binder delivers it. zh-CN: 经 `Parcel` 传递的 `startAnalysis` 应答, 与 Binder 送达时相同. */
    private fun answer(width: Int, height: Int, blocks: Array<SharedMemory>?): Bundle {
        val bundle = Bundle().apply {
            putInt(CameraResultKeys.WIDTH, width)
            putInt(CameraResultKeys.HEIGHT, height)
            putInt(CameraResultKeys.ROW_STRIDE, width * CameraLimits.BYTES_PER_PIXEL)
            putString(CameraResultKeys.FORMAT, CameraContract.FORMAT_RGBA_8888)
            blocks?.let { putParcelableArray(CameraResultKeys.BUFFERS, it.map { block -> block as Parcelable }.toTypedArray()) }
        }
        val parcel = Parcel.obtain()
        try {
            bundle.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            return Bundle.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    private fun sharedMemoryTransport(width: Int, height: Int, bytes: ByteArray): CameraFrameTransport {
        val blocks = Array(CameraLimits.FRAME_BUFFER_COUNT) { index ->
            SharedMemory.create("prism-copy-$index", bytes.size).also { block ->
                val map = block.mapReadWrite()
                try {
                    map.put(bytes)
                } finally {
                    SharedMemory.unmap(map)
                }
            }
        }
        try {
            return CameraFrameTransport.open(answer(width, height, blocks)).also { assertTrue(it.sharedMemory) }
        } finally {
            // The parcelled answer holds its own descriptors. zh-CN: 经 Parcel 传递的应答持有自己的描述符.
            blocks.forEach { it.close() }
        }
    }

    private fun frame(seq: Long, bufferIndex: Int, width: Int, height: Int, fd: ParcelFileDescriptor?, applied: Int? = null): CameraPendingFrame {
        val bundle = Bundle().apply {
            putLong(CameraFrameKeys.SEQ, seq)
            putInt(CameraFrameKeys.BUFFER_INDEX, bufferIndex)
            putInt(CameraFrameKeys.WIDTH, width)
            putInt(CameraFrameKeys.HEIGHT, height)
            putInt(CameraFrameKeys.ROTATION_DEGREES, 0)
            applied?.let { putInt(CameraFrameKeys.APPLIED_ROTATION_DEGREES, it) }
            fd?.let { putParcelable(CameraFrameKeys.FRAME_FD, it) }
        }
        return CameraPendingFrame.of(bundle) ?: throw AssertionError("incomplete frame header")
    }

    private companion object {
        const val TAG = "CameraFrameCopyIT"
        const val WARM_UP_ROUNDS = 15

        /** Opaque RGBA pixels whose bytes tell where they came from. zh-CN: 不透明的 RGBA 像素, 其字节标明来源位置. */
        fun pattern(width: Int, height: Int): ByteArray {
            val bytes = ByteArray(width * height * 4)
            for (y in 0 until height) for (x in 0 until width) {
                val at = (y * width + x) * 4
                bytes[at] = x.toByte()
                bytes[at + 1] = y.toByte()
                bytes[at + 2] = (x * 7 + y * 13 + (x shr 8) * 101 + (y shr 8) * 59).toByte()
                bytes[at + 3] = 0xff.toByte()
            }
            return bytes
        }

        /** [bytes] (RGBA, [width] x [height]) turned clockwise by [rotation], as the plugin's CameraX output gives it. zh-CN: 把 [bytes] 顺时针旋转 [rotation], 与插件 CameraX 输出相同. */
        fun turn(bytes: ByteArray, width: Int, height: Int, rotation: Int): ByteArray {
            val transform = CameraPixelTransform(rotation, false)
            val outWidth = transform.outputWidth(width, height)
            val out = ByteArray(bytes.size)
            for (y in 0 until height) for (x in 0 until width) {
                val (ox, oy) = transform.map(x, y, width, height)
                System.arraycopy(bytes, (y * width + x) * 4, out, (oy * outWidth + ox) * 4, 4)
            }
            return out
        }

        fun firstDifference(a: Bitmap, b: Bitmap): String {
            if (a.width != b.width || a.height != b.height) return "size ${a.width}x${a.height} vs ${b.width}x${b.height}"
            for (y in 0 until a.height) for (x in 0 until a.width) {
                val pa = a.getPixel(x, y)
                val pb = b.getPixel(x, y)
                if (pa != pb) return "($x, $y): ${Integer.toHexString(pa)} vs ${Integer.toHexString(pb)}"
            }
            return "config ${a.config} vs ${b.config}"
        }

        fun percentiles(values: List<Long>): String {
            val sorted = values.sorted()
            fun at(p: Double) = TimeUnit.NANOSECONDS.toMicros(sorted[((sorted.size - 1) * p).toInt()]) / 1000.0
            return "%.2f/%.2f".format(at(0.5), at(0.95))
        }
    }
}
