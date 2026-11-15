package org.autojs.autojs.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.ImageWriter
import android.os.SystemClock
import android.util.Log
import android.view.Display
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.Random
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The single copy of padded rows (docs/screen-capture/ROADMAP.md P9.1) gives the same bytes as the cropping copy it replaces: on
 * synthetic direct buffers with chosen paddings, and on frames of real ImageReader buffers (the device's own row alignment, the width of
 * its display included), also when several threads copy the same frame at once (P8, Q18 (a)).
 * zh-CN: 带填充行的一次复制 (docs/screen-capture/ROADMAP.md P9.1) 与它取代的裁剪复制得到相同的字节: 在指定填充的合成直接缓冲区上, 以及真实 ImageReader
 * 缓冲区的帧上 (设备自身的行对齐, 含其显示宽度), 多个线程同时复制同一帧时也是如此 (P8, Q18 (a)).
 */
class ImagePlaneCopyInstrumentationTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun nativeRowCopyMatchesTheRowsOfPaddedBuffers() {
        assertTrue("libautojs6_image_copy must load", ImagePlaneCopyNative.isAvailable())
        val random = Random(91)
        // width, height, padding bytes per row; each with and without the padding after the last row.
        val cases = listOf(Triple(1, 1, 4), Triple(7, 3, 4), Triple(1000, 37, 96), Triple(1096, 21, 224), Triple(1800, 16, 224), Triple(2400, 9, 128))
        for ((width, height, padding) in cases) {
            for (lastRowPadded in listOf(true, false)) {
                val rowStride = width * 4 + padding
                val capacity = rowStride * (height - 1) + width * 4 + if (lastRowPadded) padding else 0
                val source = ByteBuffer.allocateDirect(capacity).apply { put(ByteArray(capacity).also(random::nextBytes)); position(capacity) }
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                assertTrue("copy ${width}x$height padding $padding last $lastRowPadded", ImagePlaneCopyNative.copyRows(source, rowStride, 4, bitmap))
                assertArrayEquals("bytes ${width}x$height padding $padding last $lastRowPadded", rowsOf(source, width, height, rowStride), bytesOf(bitmap))
                bitmap.recycle()
            }
        }
    }

    @Test
    fun nativeRowCopyDeclinesWhatDoesNotFitAndLeavesTheBitmapUntouched() {
        val width = 64
        val height = 8
        val rowStride = width * 4 + 32
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(0x11223344) }
        val untouched = bytesOf(bitmap)
        val tooSmall = ByteBuffer.allocateDirect(rowStride * (height - 1) + width * 4 - 1)
        assertFalse(ImagePlaneCopyNative.copyRows(tooSmall, rowStride, 4, bitmap))
        val enough = ByteBuffer.allocateDirect(rowStride * height)
        assertFalse("rows narrower than the image", ImagePlaneCopyNative.copyRows(enough, width * 4 - 4, 4, bitmap))
        assertFalse("not 4 bytes per pixel", ImagePlaneCopyNative.copyRows(enough, rowStride, 2, bitmap))
        assertFalse("heap buffer", ImagePlaneCopyNative.copyRows(ByteBuffer.allocate(rowStride * height), rowStride, 4, bitmap))
        assertArrayEquals(untouched, bytesOf(bitmap))
        val immutable = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        assertFalse("immutable bitmap", ImagePlaneCopyNative.copyRows(enough, rowStride, 4, immutable))
        val rgb565 = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        assertFalse("RGB_565 bitmap", ImagePlaneCopyNative.copyRows(enough, rowStride, 4, rgb565))
        listOf(bitmap, immutable, rgb565).forEach { it.recycle() }
    }

    @Test
    fun framesOfImageReadersCopyToTheSameBytesBothWays() {
        val display = displaySize()
        // Odd widths, widths of the test devices, the width of this display, and one whole display frame.
        val sizes = listOf(Point(1000, 37), Point(1096, 24), Point(1800, 24), Point(2400, 12), Point(64, 16), Point(display.x, 32), display)
        var padded = 0
        for (size in sizes) {
            withFrame(size.x, size.y, seed = size.x * 31 + size.y) { image, expected ->
                val plane = image.planes[0]
                val padding = plane.rowStride - plane.pixelStride * size.x
                if (padding != 0) padded++
                Log.i(TAG, "frame ${size.x}x${size.y} pixelStride ${plane.pixelStride} rowStride ${plane.rowStride} padding $padding")
                val single = ImageWrapper.toBitmap(image)
                val cropped = ImageWrapper.toBitmapWhole(image)
                try {
                    assertEquals(size.x, single.width)
                    assertEquals(size.y, single.height)
                    assertTrue(single.isMutable)
                    assertEquals(Bitmap.Config.ARGB_8888, single.config)
                    assertEquals(cropped.hasAlpha(), single.hasAlpha())
                    assertEquals(cropped.isPremultiplied, single.isPremultiplied)
                    assertEquals(cropped.density, single.density)
                    assertArrayEquals("single copy ${size.x}x${size.y} padding $padding", expected, bytesOf(single))
                    assertArrayEquals("cropping copy ${size.x}x${size.y} padding $padding", expected, bytesOf(cropped))
                    assertTrue(single.sameAs(cropped))
                } finally {
                    single.recycle()
                    cropped.recycle()
                }
            }
        }
        Log.i(TAG, "padded frames: $padded of ${sizes.size}")
    }

    @Test
    fun participantsCopyingTheSameFrameAtOnceGetTheSameBytes() {
        val display = displaySize()
        withFrame(display.x, display.y / 4, seed = 7) { image, expected ->
            // The planes are built before the threads start, as the frame slot does under the frame lock (P8).
            // zh-CN: 平面在线程开始前建好, 与帧槽在帧锁内的做法相同 (P8).
            assertEquals(1, image.planes.size)
            val pool = Executors.newFixedThreadPool(4)
            try {
                val copies = pool.invokeAll(List(4) { Callable { ImageWrapper.toBitmap(image) } }, 10, TimeUnit.SECONDS).map { it.get() }
                copies.forEach { copy ->
                    assertArrayEquals(expected, bytesOf(copy))
                    copy.recycle()
                }
            } finally {
                pool.shutdownNow()
            }
        }
    }

    // A frame of an RGBA_8888 ImageReader holding valid premultiplied pixels (opaque, half and fully transparent); [block] gets the
    // image and the bytes its rows must copy to.
    // zh-CN: RGBA_8888 ImageReader 的一帧, 像素为有效的预乘值 (不透明, 半透明与全透明); [block] 收到该图像及其各行应复制出的字节.
    private fun withFrame(width: Int, height: Int, seed: Int, block: (Image, ByteArray) -> Unit) {
        val random = Random(seed.toLong())
        // R, G, B, A in memory order, as an ARGB_8888 bitmap and an RGBA_8888 plane both keep them.
        // zh-CN: 内存顺序为 R, G, B, A, 与 ARGB_8888 位图及 RGBA_8888 平面的存放方式相同.
        val expected = ByteArray(width * height * 4)
        for (index in 0 until width * height) {
            val alpha = when (random.nextInt(8)) {
                0 -> 0
                1 -> 0x80
                else -> 0xff
            }
            for (channel in 0 until 3) expected[index * 4 + channel] = random.nextInt(alpha + 1).toByte()
            expected[index * 4 + 3] = alpha.toByte()
        }
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        try {
            if (!writeWithImageWriter(reader, expected, width, height)) {
                val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(ByteBuffer.wrap(expected)) }
                val canvas: Canvas = reader.surface.lockCanvas(null)
                canvas.drawBitmap(source, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) })
                reader.surface.unlockCanvasAndPost(canvas)
                source.recycle()
            }
            val image = acquire(reader)
            try {
                block(image, expected)
            } finally {
                image.close()
            }
        } finally {
            reader.close()
        }
    }

    // Writes the rows straight into a buffer of the reader (its padding filled with other bytes); false if this device's ImageWriter
    // does not take RGBA_8888.
    // zh-CN: 把各行直接写进读取器的缓冲区 (填充部分写入其他字节); 本机 ImageWriter 不接受 RGBA_8888 时返回 false.
    private fun writeWithImageWriter(reader: ImageReader, rows: ByteArray, width: Int, height: Int): Boolean {
        val writer = try {
            ImageWriter.newInstance(reader.surface, 1)
        } catch (e: RuntimeException) {
            Log.w(TAG, "ImageWriter unavailable: $e")
            return false
        }
        try {
            val image = try {
                writer.dequeueInputImage()
            } catch (e: RuntimeException) {
                Log.w(TAG, "ImageWriter cannot dequeue: $e")
                return false
            }
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowBytes = width * 4
            val filler = ByteArray(plane.rowStride - rowBytes) { 0x5A }
            for (y in 0 until height) {
                buffer.position(y * plane.rowStride)
                buffer.put(rows, y * rowBytes, rowBytes)
                if (filler.isNotEmpty() && buffer.remaining() >= filler.size) buffer.put(filler)
            }
            writer.queueInputImage(image)
            return true
        } finally {
            writer.close()
        }
    }

    private fun acquire(reader: ImageReader): Image {
        val deadline = SystemClock.uptimeMillis() + 3000
        while (SystemClock.uptimeMillis() < deadline) {
            reader.acquireNextImage()?.let { return it }
            SystemClock.sleep(5)
        }
        throw AssertionError("no frame arrived")
    }

    @Suppress("DEPRECATION")
    private fun displaySize(): Point {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        assertNotNull(display)
        return Point().also { display.getRealSize(it) }
    }

    private fun rowsOf(buffer: ByteBuffer, width: Int, height: Int, rowStride: Int): ByteArray {
        val rows = ByteArray(width * height * 4)
        val view = buffer.duplicate()
        for (y in 0 until height) {
            view.position(y * rowStride)
            view.get(rows, y * width * 4, width * 4)
        }
        return rows
    }

    private fun bytesOf(bitmap: Bitmap): ByteArray = ByteBuffer.allocate(bitmap.byteCount).also { bitmap.copyPixelsToBuffer(it) }.array()

    private companion object {
        const val TAG = "ImagePlaneCopyTest"
    }

}
