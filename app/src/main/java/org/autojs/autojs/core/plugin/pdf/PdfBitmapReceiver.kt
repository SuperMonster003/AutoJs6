package org.autojs.autojs.core.plugin.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SharedMemory
import androidx.annotation.RequiresApi
import org.autojs.autojs.core.image.ImageWrapper
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/**
 * Host side of the `render` answer (3-Paper PDF roadmap P1.2, D17, D30, protocol "Rendering"): a read-only
 * `SharedMemory` region (API 27+, feature `render.sharedMemory`) is mapped, copied row by row into an ARGB_8888 bitmap
 * and closed; otherwise the PNG the plugin wrote to the host's fallback file is read with a bound and decoded. Every
 * size the plugin answers is checked before any memory is allocated; an answer outside the contract is `INTERNAL`, a
 * bitmap that does not fit the memory is `LIMIT_EXCEEDED`. The checks are pure so the JVM tests cover both paths.
 * zh-CN: `render` 应答的宿主端 (3-Paper PDF 路线图 P1.2, D17, D30, 协议 "Rendering" 一节): 只读 `SharedMemory` 区域 (API 27+, 特性
 * `render.sharedMemory`) 被映射, 逐行拷入 ARGB_8888 位图后关闭; 否则读取插件写入宿主回落文件的 PNG (有上限) 并解码. 插件应答的每个尺寸都在分配内存之前
 * 检查; 超出契约的应答为 `INTERNAL`, 内存放不下的位图为 `LIMIT_EXCEEDED`. 检查是纯函数, 便于 JVM 测试覆盖两条路径.
 */
object PdfBitmapReceiver {

    enum class Transport { SHARED_MEMORY, FILE }

    /** Pixel layout of a mapped region. zh-CN: 已映射区域的像素布局. */
    data class Region(val width: Int, val height: Int, val rowBytes: Int) {
        val packedRowBytes: Int get() = width * BYTES_PER_PIXEL
        val packedBytes: Int get() = packedRowBytes * height
    }

    const val BYTES_PER_PIXEL = 4

    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /**
     * The `transport` the host asks for: SharedMemory on API 27+ when the plugin advertises it, else the PNG file.
     * zh-CN: 宿主请求的 `transport`: API 27+ 且插件声明支持时为 SharedMemory, 否则为 PNG 文件.
     */
    fun requestedTransport(sdkInt: Int, peer: PdfPeer): String =
        if (sdkInt >= Build.VERSION_CODES.O_MR1 && peer.supportsSharedMemory) PdfContract.TRANSPORT_SHARED_MEMORY else PdfContract.TRANSPORT_FILE

    /**
     * The path of an answer: `sharedMemory` needs a region, `file` uses the fallback file; anything else is `INTERNAL`.
     * zh-CN: 应答走哪条路径: `sharedMemory` 需要区域, `file` 使用回落文件; 其他取值为 `INTERNAL`.
     */
    fun transportOf(transport: String?, hasRegion: Boolean): Transport = when (transport) {
        PdfContract.TRANSPORT_SHARED_MEMORY -> if (hasRegion) Transport.SHARED_MEMORY else throw contractBroken("render answered sharedMemory without a region")
        PdfContract.TRANSPORT_FILE -> Transport.FILE
        null -> throw contractBroken("render answered no transport")
        else -> throw contractBroken("render answered the unknown transport $transport")
    }

    /** Answered size: positive and at most `MAX_RENDER_PIXELS`, else `INTERNAL`. zh-CN: 应答尺寸须为正数且不超过 `MAX_RENDER_PIXELS`, 否则为 `INTERNAL`. */
    fun checkSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) throw contractBroken("render answered the size ${width}x$height")
        val pixels = width.toLong() * height
        if (pixels > PdfContract.MAX_RENDER_PIXELS) {
            throw contractBroken("render answered ${width}x$height = $pixels pixels, above ${PdfContract.MAX_RENDER_PIXELS}")
        }
    }

    /**
     * Layout of a SharedMemory answer: [rowBytes] a multiple of 4 and at least `width * 4`, the region at least
     * `rowBytes * height` bytes; else `INTERNAL`.
     * zh-CN: SharedMemory 应答的布局: [rowBytes] 为 4 的倍数且不小于 `width * 4`, 区域不小于 `rowBytes * height` 字节; 否则为 `INTERNAL`.
     */
    fun checkRegion(width: Int, height: Int, rowBytes: Int, regionSize: Int): Region {
        checkSize(width, height)
        val packedRowBytes = width.toLong() * BYTES_PER_PIXEL
        if (rowBytes < packedRowBytes || rowBytes % BYTES_PER_PIXEL != 0) {
            throw contractBroken("render answered rowBytes $rowBytes for width $width")
        }
        val needed = rowBytes.toLong() * height
        if (regionSize < needed) throw contractBroken("the render region holds $regionSize bytes, $needed needed")
        return Region(width, height, rowBytes)
    }

    /**
     * The pixels of [source] (position 0) without row padding, in the layout `Bitmap.copyPixelsFromBuffer` reads: a
     * view of [source] when the rows are packed, else a copy row by row.
     * zh-CN: 去掉行填充后的 [source] 像素 (从位置 0 起), 即 `Bitmap.copyPixelsFromBuffer` 读取的布局: 行已紧密排列时为 [source] 的视图, 否则逐行拷贝.
     */
    fun packedPixels(source: ByteBuffer, region: Region): ByteBuffer {
        if (region.rowBytes == region.packedRowBytes) {
            return source.duplicate().apply {
                position(0)
                limit(region.packedBytes)
            }.slice()
        }
        val packed = ByteBuffer.allocate(region.packedBytes)
        val row = ByteArray(region.packedRowBytes)
        val view = source.duplicate()
        for (y in 0 until region.height) {
            view.position(y * region.rowBytes)
            view.get(row)
            packed.put(row)
        }
        packed.flip()
        return packed
    }

    /**
     * Reads the PNG of the fallback file: [declared] (`sizeBytes`) and the content at most [limit]
     * (`MAX_RENDER_FILE_BYTES`), the content as long as declared, non-empty and starting with the PNG signature; else
     * `INTERNAL`.
     * zh-CN: 读取回落文件中的 PNG: [declared] (`sizeBytes`) 与内容都不超过 [limit] (`MAX_RENDER_FILE_BYTES`), 内容长度与声明一致, 非空且以 PNG 签名开头;
     * 否则为 `INTERNAL`.
     */
    fun readPng(input: InputStream, declared: Long?, limit: Long = PdfContract.MAX_RENDER_FILE_BYTES): ByteArray {
        if (declared != null && (declared < 0 || declared > limit)) throw contractBroken("render declares a PNG of $declared bytes, limit $limit")
        val bytes = try {
            readAtMost(input, limit)
        } catch (e: IOException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the rendered PNG is not readable: ${e.message}", e)
        }
        if (bytes.isEmpty()) throw contractBroken("the rendered PNG is empty")
        if (declared != null && declared != bytes.size.toLong()) throw contractBroken("render declares $declared bytes but wrote ${bytes.size}")
        if (bytes.size < PNG_SIGNATURE.size || !PNG_SIGNATURE.indices.all { bytes[it] == PNG_SIGNATURE[it] }) {
            throw contractBroken("the rendered file is not a PNG")
        }
        return bytes
    }

    /** The decoded PNG must have the answered size, else `INTERNAL`. zh-CN: 解码出的 PNG 须与应答尺寸一致, 否则为 `INTERNAL`. */
    fun checkDecoded(width: Int, height: Int, decodedWidth: Int, decodedHeight: Int) {
        if (decodedWidth <= 0 || decodedHeight <= 0) throw contractBroken("the rendered PNG cannot be decoded")
        if (decodedWidth != width || decodedHeight != height) {
            throw contractBroken("render answered ${width}x$height but the PNG is ${decodedWidth}x$decodedHeight")
        }
    }

    /**
     * Renders through [document] and receives the bitmap: the host creates the fallback file, sets `transport` unless
     * [request] carries one, and deletes the file afterwards. The caller owns the bitmap.
     * zh-CN: 经 [document] 渲染并接收位图: 宿主创建回落文件, [request] 未带 `transport` 时写入, 结束后删除该文件. 位图归调用方所有.
     */
    fun render(context: Context, document: PdfDocumentClient, request: Bundle): Bitmap {
        if (!request.containsKey(PdfContract.KEY_TRANSPORT)) {
            request.putString(PdfContract.KEY_TRANSPORT, requestedTransport(Build.VERSION.SDK_INT, document.peer))
        }
        return PdfRenderFallback.create(context).use { fallback ->
            val answer = fallback.openOutput().use { output -> document.render(request, output) }
            receive(answer, fallback.file)
        }
    }

    /**
     * The bitmap of one `render` answer; a region in the answer is closed on every path.
     * zh-CN: 一个 `render` 应答的位图; 应答中的区域在每条路径上都会关闭.
     */
    fun receive(answer: Bundle, fallbackFile: File): Bitmap {
        val region = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) sharedMemoryOf(answer) else null
        try {
            val width = answer.getInt(PdfContract.KEY_WIDTH)
            val height = answer.getInt(PdfContract.KEY_HEIGHT)
            checkSize(width, height)
            return when (transportOf(answer.getString(PdfContract.KEY_TRANSPORT), region != null)) {
                Transport.SHARED_MEMORY -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    fromSharedMemory(checkNotNull(region) as SharedMemory, width, height, answer.getInt(PdfContract.KEY_ROW_BYTES))
                } else throw contractBroken("render answered sharedMemory below API 27")
                Transport.FILE -> fromFile(fallbackFile, if (answer.containsKey(PdfContract.KEY_SIZE_BYTES)) answer.getLong(PdfContract.KEY_SIZE_BYTES) else null, width, height)
            }
        } finally {
            if (region != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) runCatching { (region as SharedMemory).close() }
        }
    }

    fun toImage(scriptRuntime: ScriptRuntime, bitmap: Bitmap): ImageWrapper = ImageWrapper.ofBitmap(scriptRuntime, bitmap)

    /** The region of [answer] as `Any` so the class loads below API 27. zh-CN: 以 `Any` 返回 [answer] 中的区域, 使本类在 API 27 以下也能加载. */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun sharedMemoryOf(answer: Bundle): Any? {
        answer.classLoader = SharedMemory::class.java.classLoader
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            answer.getParcelable(PdfContract.KEY_SHARED_MEMORY, SharedMemory::class.java)
        } else {
            @Suppress("DEPRECATION")
            answer.getParcelable(PdfContract.KEY_SHARED_MEMORY)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun fromSharedMemory(memory: SharedMemory, width: Int, height: Int, rowBytes: Int): Bitmap {
        val region = checkRegion(width, height, rowBytes, memory.size)
        val mapped = try {
            memory.mapReadOnly()
        } catch (t: Throwable) {
            throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the render region cannot be mapped: ${t.message}", t)
        }
        try {
            val bitmap = allocate(width, height)
            try {
                bitmap.copyPixelsFromBuffer(packedPixels(mapped, region))
            } catch (t: Throwable) {
                bitmap.recycle()
                throw t
            }
            return bitmap
        } finally {
            runCatching { SharedMemory.unmap(mapped) }
        }
    }

    private fun fromFile(file: File, declared: Long?, width: Int, height: Int): Bitmap {
        val bytes = try {
            FileInputStream(file).use { readPng(it, declared) }
        } catch (e: IOException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the rendered PNG is not readable: ${e.message}", e)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        checkDecoded(width, height, bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: OutOfMemoryError) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "a ${width}x$height page bitmap does not fit the memory", e)
        } ?: throw contractBroken("the rendered PNG cannot be decoded")
    }

    private fun allocate(width: Int, height: Int): Bitmap = try {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    } catch (e: OutOfMemoryError) {
        throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "a ${width}x$height page bitmap does not fit the memory", e)
    }

    private fun readAtMost(input: InputStream, limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw contractBroken("the rendered PNG holds more than $limit bytes")
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun contractBroken(message: String) = PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, message)
}

/**
 * The fallback output of one `render` (protocol "Rendering": `fallbackOutput` is always a valid output): an empty file
 * under `cacheDir/pdf-render/`, deleted by [close]. Leftovers older than an hour (a killed host process) are swept when
 * the next one is created.
 * zh-CN: 一次 `render` 的回落输出 (协议 "Rendering" 一节: `fallbackOutput` 总是有效的输出): `cacheDir/pdf-render/` 下的空文件, 由 [close] 删除. 创建下一个
 * 时清除超过一小时的残留 (宿主进程被杀时留下的).
 */
class PdfRenderFallback private constructor(val file: File) : Closeable {

    /** A write-only descriptor of the file for the Binder call; the caller closes it after the call. zh-CN: 供 Binder 调用的只写描述符; 调用后由调用方关闭. */
    fun openOutput(): ParcelFileDescriptor = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE)
    } catch (e: IOException) {
        throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "cannot open the render fallback file: ${e.message}", e)
    }

    override fun close() {
        file.delete()
    }

    companion object {

        private const val DIRECTORY = "pdf-render"
        private const val STALE_AFTER_MS = 60 * 60 * 1000L

        fun create(context: Context): PdfRenderFallback {
            val directory = File(context.cacheDir, DIRECTORY)
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "cannot create ${directory.path}")
            }
            sweep(directory, System.currentTimeMillis())
            val file = try {
                File.createTempFile("render-", ".png", directory)
            } catch (e: IOException) {
                throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "cannot create the render fallback file: ${e.message}", e)
            }
            return PdfRenderFallback(file)
        }

        private fun sweep(directory: File, now: Long) {
            directory.listFiles()?.forEach { file ->
                if (file.isFile && now - file.lastModified() > STALE_AFTER_MS) runCatching { file.delete() }
            }
        }
    }
}
