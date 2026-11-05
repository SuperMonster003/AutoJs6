package org.autojs.autojs.core.plugin.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.autojs.autojs.core.image.ImageWrapper
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.autojs.plugin.camera.api.CameraResultKeys
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * One picture the host received: the decoded upright [bitmap] (owned by the caller, null when decoding was not asked
 * for), the [file] it was written to (the script's `path`, null without one), the EXIF orientation it carried and the
 * informational meta of the plugin (`byteCount`, `width`, `height`, `rotationDegrees`, `mirrored`, `facing`).
 * zh-CN: 宿主收到的一张照片: 解码并旋正的 [bitmap] (归调用方所有, 未要求解码时为 null), 写入的 [file] (脚本的 `path`, 未给出时为 null),
 * 其 EXIF 方向, 以及插件的说明性 meta (`byteCount`, `width`, `height`, `rotationDegrees`, `mirrored`, `facing`).
 */
class CameraCapture internal constructor(
    val bitmap: Bitmap?,
    val file: File?,
    val byteCount: Int,
    val exifOrientation: Int,
    val meta: Map<String, Any?>,
) {

    /**
     * [bitmap] as an image of [scriptRuntime] (the script recycles it), null when decoding was not asked for.
     * zh-CN: 以 [scriptRuntime] 的图像形式返回 [bitmap] (由脚本回收); 未要求解码时为 null.
     */
    fun toImage(scriptRuntime: ScriptRuntime): ImageWrapper? = bitmap?.let { ImageWrapper.ofBitmap(scriptRuntime, it) }
}

/**
 * The host end of a capture (3-Prism Camera roadmap D13, D45, `docs/dev/camera-plugin-protocol-v1.md` "Capture"):
 * reads the read-only descriptor of the deleted JPEG file (at most [CameraLimits.MAX_CAPTURE_BYTES], `LIMIT_EXCEEDED`
 * before any decoding), writes the bytes as they are (EXIF included) to the script's `path` through a hidden staging
 * file next to it, and decodes them upright by the EXIF orientation. The descriptor is closed on every path.
 * zh-CN: 拍照的宿主端 (3-Prism Camera 路线图 D13, D45, 协议文档 "Capture" 一节): 读取已删除 JPEG 文件的只读描述符 (至多
 * [CameraLimits.MAX_CAPTURE_BYTES], 超出时在解码之前报 `LIMIT_EXCEEDED`), 把字节原样 (含 EXIF) 经同目录下的隐藏暂存文件写入脚本的 `path`,
 * 并按 EXIF 方向解码旋正. 描述符在每条路径上都会被关闭.
 */
object CameraCaptureReceiver {

    private const val READ_CHUNK = 64 * 1024

    /**
     * Receives [jpeg] (closed here) with its [meta]: writes it to [path] when given and decodes it when [decode] is
     * true (roadmap D13, appendix A.5).
     * zh-CN: 接收 [jpeg] (在此关闭) 及其 [meta]: 给出 [path] 时写入该文件, [decode] 为 true 时解码 (路线图 D13, 附录 A.5).
     */
    fun receive(jpeg: ParcelFileDescriptor?, meta: Bundle?, path: File?, decode: Boolean): CameraCapture {
        jpeg ?: throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "onCaptured carries no picture")
        val declared = meta?.let { CameraBundles.longOf(it, CameraResultKeys.BYTE_COUNT) }
        val bytes = ParcelFileDescriptor.AutoCloseInputStream(jpeg).use { input -> readBounded(input, declared, CameraLimits.MAX_CAPTURE_BYTES) }
        val written = path?.let { writeAtomically(it, bytes) }
        val orientation = JpegExifOrientation.read(bytes)
        val bitmap = if (decode) decodeUpright(bytes, orientation) else null
        return CameraCapture(bitmap, written, bytes.size, orientation, CameraBundles.plain(meta))
    }

    /**
     * Reads all of [input], at most [limit] bytes: a [declared] count above [limit] fails before reading, more bytes
     * than [limit] fail while reading (`LIMIT_EXCEEDED` with `limit`), an empty picture or one whose size differs from
     * [declared] is `INTERNAL`.
     * zh-CN: 读取 [input] 的全部内容, 至多 [limit] 字节: 声明的 [declared] 超过 [limit] 时在读取之前失败, 读到多于 [limit] 字节时在读取中失败 (`LIMIT_EXCEEDED`,
     * 带 `limit`); 照片为空或大小与 [declared] 不符为 `INTERNAL`.
     */
    fun readBounded(input: InputStream, declared: Long?, limit: Long): ByteArray {
        if (declared != null && declared > limit) throw tooLarge("the picture declares $declared bytes", limit)
        val bytes = try {
            if (declared != null && declared > 0) readExactly(input, declared.toInt(), limit) else readAll(input, limit)
        } catch (e: IOException) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "the picture is not readable: ${e.message}", e)
        }
        if (bytes.isEmpty()) throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "the picture is empty")
        return bytes
    }

    /**
     * Writes [bytes] to [target] through a hidden staging file in the same directory, renamed over [target] once
     * complete, so a script never sees half a picture; parent directories are created. Answers the absolute target.
     * zh-CN: 经同目录下的隐藏暂存文件把 [bytes] 写入 [target], 写完后改名覆盖 [target], 脚本永远看不到半张照片; 会创建父目录. 返回绝对路径的目标文件.
     */
    fun writeAtomically(target: File, bytes: ByteArray): File {
        val file = target.absoluteFile
        if (file.isDirectory) throw CameraRequestChecks.invalid("path ${file.path} is a directory")
        val parent = file.parentFile ?: throw CameraRequestChecks.invalid("path ${file.path} has no parent directory")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "cannot create ${parent.path}")
        }
        val staging = File(parent, ".${file.name}.${UUID.randomUUID()}.part")
        try {
            FileOutputStream(staging).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!staging.renameTo(file)) {
                // POSIX renames over an existing file; other file systems (the JVM tests on Windows) need it gone first.
                // zh-CN: POSIX 的改名会覆盖已有文件; 其他文件系统 (Windows 上的 JVM 测试) 需要先删除它.
                if (!file.delete() || !staging.renameTo(file)) throw IOException("cannot move the picture to ${file.path}")
            }
        } catch (e: IOException) {
            staging.delete()
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "cannot write the picture to ${file.path}: ${e.message}", e)
        }
        return file
    }

    /**
     * Decodes [jpeg] and applies the transform of EXIF [orientation]; an undecodable picture is `INTERNAL`, one that does
     * not fit the memory is `LIMIT_EXCEEDED`.
     * zh-CN: 解码 [jpeg] 并应用 EXIF [orientation] 的变换; 无法解码为 `INTERNAL`, 内存放不下为 `LIMIT_EXCEEDED`.
     */
    fun decodeUpright(jpeg: ByteArray, orientation: Int = JpegExifOrientation.read(jpeg)): Bitmap {
        val decoded = try {
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        } catch (e: OutOfMemoryError) {
            throw CameraErrorMapper.failure(CameraErrorCodes.LIMIT_EXCEEDED, "the picture of ${jpeg.size} bytes does not fit the memory", e, CameraLimits.MAX_CAPTURE_BYTES)
        } ?: throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "the picture of ${jpeg.size} bytes is not a decodable JPEG")
        return try {
            CameraFrameTransport.transformed(decoded, CameraPixelTransform.fromExifOrientation(orientation))
        } catch (e: OutOfMemoryError) {
            throw CameraErrorMapper.failure(CameraErrorCodes.LIMIT_EXCEEDED, "the picture of ${decoded.width}x${decoded.height} cannot be rotated in memory", e)
        }
    }

    private fun readExactly(input: InputStream, size: Int, limit: Long): ByteArray {
        val bytes = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(bytes, offset, size - offset)
            if (read < 0) break
            offset += read
        }
        if (offset < size) throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "the picture declares $size bytes but holds $offset")
        if (input.read() >= 0) {
            val more = 1L + drain(input, limit - size)
            if (size + more > limit) throw tooLarge("the picture holds more than $limit bytes", limit)
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "the picture declares $size bytes but holds ${size + more}")
        }
        return bytes
    }

    private fun readAll(input: InputStream, limit: Long): ByteArray {
        val output = ByteArrayOutputStream(READ_CHUNK)
        val buffer = ByteArray(READ_CHUNK)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw tooLarge("the picture holds more than $limit bytes", limit)
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    /** Counts the bytes left in [input], stopping one past [budget]. zh-CN: 统计 [input] 剩余字节数, 超过 [budget] 一个字节即停止. */
    private fun drain(input: InputStream, budget: Long): Long {
        val buffer = ByteArray(READ_CHUNK)
        var total = 0L
        while (total <= budget) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
        }
        return total
    }

    private fun tooLarge(detail: String, limit: Long): CameraPluginException =
        CameraErrorMapper.failure(CameraErrorCodes.LIMIT_EXCEEDED, "$detail, above the limit of $limit", limit = limit)
}
