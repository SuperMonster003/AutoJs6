package org.autojs.autojs.core.image

import android.graphics.Bitmap
import android.util.Log
import androidx.annotation.Keep
import java.nio.ByteBuffer

/**
 * Copies the rows of an RGBA_8888 image plane straight into a bitmap of the image's own width, through `libautojs6_image_copy`
 * (docs/screen-capture/ROADMAP.md P9.1). When the rows of a plane are padded (its row stride is wider than the image), the Java API can
 * only copy the whole padded plane into a wider bitmap and then crop it into a second one; this copies each row once, leaving out the
 * padding, so a captured frame costs one allocation and one copy. The bytes are copied as they are (as `Bitmap.copyPixelsFromBuffer`
 * does). The buffer is read through its address only, never through its position, so participants copying the same pinned frame in
 * parallel do not disturb each other.
 *
 * zh-CN: 经 `libautojs6_image_copy` 把 RGBA_8888 图像平面的各行直接复制进与图像同宽的位图 (docs/screen-capture/ROADMAP.md P9.1). 平面的行带填充
 * (行跨度比图像宽) 时, Java API 只能先把带填充的整个平面复制进更宽的位图, 再裁剪成第二张; 这里每行只复制一次并跳过填充, 一帧截图只有一次分配与一次复制.
 * 字节原样复制 (与 `Bitmap.copyPixelsFromBuffer` 相同). 只经地址读取缓冲区, 从不使用其读取位置, 因此并行复制同一个被钉住帧的参与者互不干扰.
 */
@Keep
object ImagePlaneCopyNative {

    private const val TAG = "ImagePlaneCopyNative"

    // Result codes of the native copy (image_plane_copy.c). zh-CN: 原生复制的结果码 (image_plane_copy.c).
    private const val COPY_OK = 0

    private val loaded: Boolean by lazy {
        try {
            System.loadLibrary("autojs6_image_copy")
            true
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "libautojs6_image_copy is not available: ${e.message}")
            false
        }
    }

    /** Whether the native library could be loaded. zh-CN: 原生库是否已能加载. */
    @JvmStatic
    fun isAvailable() = loaded

    /**
     * Copies the rows of [buffer] (a direct buffer, rows [rowStride] bytes apart, [pixelStride] bytes per pixel) into [bitmap] (mutable,
     * ARGB_8888); true when copied, false when the library is missing or the arguments do not fit (nothing was copied then).
     * zh-CN: 把 [buffer] (直接缓冲区, 行间隔 [rowStride] 字节, 每像素 [pixelStride] 字节) 的各行复制进 [bitmap] (可变, ARGB_8888); 已复制时返回 true,
     * 库缺失或参数不符时返回 false (此时未复制任何内容).
     */
    @JvmStatic
    fun copyRows(buffer: ByteBuffer, rowStride: Int, pixelStride: Int, bitmap: Bitmap): Boolean {
        if (!loaded || !buffer.isDirect || !bitmap.isMutable || bitmap.config != Bitmap.Config.ARGB_8888) return false
        val result = try {
            copyRowsInternal(buffer, rowStride, pixelStride, bitmap)
        } catch (_: UnsatisfiedLinkError) {
            return false
        }
        if (result != COPY_OK && !declineLogged) {
            declineLogged = true
            Log.w(TAG, "Native row copy declined (code $result), falling back to the cropping copy")
        }
        return result == COPY_OK
    }

    // Logs the first declined copy only: a plane that does not fit is declined at every capture.
    // zh-CN: 只记录第一次拒绝: 不符合条件的平面在每次截图时都会被拒绝.
    @Volatile
    private var declineLogged = false

    @Keep
    @JvmStatic
    private external fun copyRowsInternal(buffer: ByteBuffer, rowStride: Int, pixelStride: Int, bitmap: Bitmap): Int

}
