package org.autojs.autojs.core.plugin.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.os.ParcelFileDescriptor
import android.os.SharedMemory
import androidx.annotation.RequiresApi
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraFrameKeys
import org.autojs.plugin.camera.api.CameraResultKeys
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.IntBuffer

/**
 * One frame the plugin announced and the host has not released yet: its header and, on the frame file path of API
 * 24 - 26, the read-only descriptor of its file (the host owns it and closes it, `docs/dev/camera-plugin-protocol-v1.md`).
 * zh-CN: 插件已公布而宿主尚未归还的一帧: 其头部, 以及 API 24 - 26 帧文件路径下该文件的只读描述符 (归宿主所有并由宿主关闭).
 */
internal class CameraPendingFrame(val header: CameraFrameHeader, frameFd: ParcelFileDescriptor?) : Closeable {

    @Volatile
    private var frameFd: ParcelFileDescriptor? = frameFd

    /** Hands the descriptor over (the caller closes it); null when there is none or it was taken. zh-CN: 交出描述符 (由调用方关闭); 没有或已被取走时为 null. */
    @Synchronized
    fun takeFrameFd(): ParcelFileDescriptor? = frameFd.also { frameFd = null }

    override fun close() {
        takeFrameFd()?.let { runCatching { it.close() } }
    }

    companion object {

        /** Reads the header and the descriptor of an `onFrame` Bundle; null when a key is missing. zh-CN: 读取 `onFrame` Bundle 的头部与描述符; 缺少键时为 null. */
        fun of(frame: Bundle?): CameraPendingFrame? {
            frame ?: return null
            val fd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                frame.getParcelable(CameraFrameKeys.FRAME_FD, ParcelFileDescriptor::class.java)
            } else {
                @Suppress("DEPRECATION")
                frame.getParcelable(CameraFrameKeys.FRAME_FD) as? ParcelFileDescriptor
            }
            val seq = CameraBundles.longOf(frame, CameraFrameKeys.SEQ)
            val bufferIndex = CameraBundles.intOf(frame, CameraFrameKeys.BUFFER_INDEX)
            val width = CameraBundles.intOf(frame, CameraFrameKeys.WIDTH)
            val height = CameraBundles.intOf(frame, CameraFrameKeys.HEIGHT)
            if (seq == null || bufferIndex == null || width == null || height == null) {
                fd?.let { runCatching { it.close() } }
                return null
            }
            val header = CameraFrameHeader(
                seq = seq,
                bufferIndex = bufferIndex,
                width = width,
                height = height,
                rotationDegrees = CameraBundles.intOf(frame, CameraFrameKeys.ROTATION_DEGREES) ?: 0,
                timestampNanos = CameraBundles.longOf(frame, CameraFrameKeys.TIMESTAMP_NANOS) ?: 0L,
                facing = frame.getString(CameraFrameKeys.FACING),
                appliedRotationDegrees = CameraBundles.intOf(frame, CameraFrameKeys.APPLIED_ROTATION_DEGREES),
            )
            return CameraPendingFrame(header, fd)
        }
    }
}

/**
 * The host end of the frame transport of one analysis run (3-Prism Camera roadmap D26, D27, appendix C): the blocks of
 * the `startAnalysis` answer mapped with `SharedMemory.mapReadOnly` (API 27+), or the frame files of API 24 - 26 read
 * into one scratch buffer. [copy] turns a pending frame into an upright (optionally mirrored) `Bitmap`; [close] unmaps
 * the blocks and waits for a copy in progress, so no copy ever reads an unmapped block.
 * zh-CN: 一次分析的帧传输宿主端 (3-Prism Camera 路线图 D26, D27, 附录 C): `startAnalysis` 应答中的块以 `SharedMemory.mapReadOnly` 映射 (API 27+),
 * 或把 API 24 - 26 的帧文件读入一个暂存缓冲. [copy] 把待处理帧变为旋正 (可选镜像) 的 `Bitmap`; [close] 解除映射并等待进行中的拷贝, 因此拷贝
 * 永远不会读取已解除映射的块.
 */
internal class CameraFrameTransport private constructor(
    val geometry: CameraFrameGeometry,
    private val source: FrameSource,
) : Closeable {

    private var closed = false

    /** Whether frames travel through shared memory (false: frame files). zh-CN: 帧是否经共享内存传输 (false 表示帧文件). */
    val sharedMemory: Boolean get() = source is SharedMemorySource

    /**
     * Reused by every [copy] of this run while the frame size stays (guarded by the lock of [copy]); frames the plugin
     * turned swap their sides when the display turns (roadmap appendix D Q66 (a)).
     * zh-CN: 帧尺寸不变时本次分析的每次 [copy] 复用 (受 [copy] 的锁保护); 插件旋正的帧在屏幕转向时会交换宽高 (路线图附录 D Q66 (a)).
     */
    private var rearranger: CameraPixelRearranger? = null

    private fun rearrangerFor(width: Int, height: Int): CameraPixelRearranger =
        rearranger?.takeIf { it.width == width && it.height == height } ?: CameraPixelRearranger(width, height).also { rearranger = it }

    /**
     * Copies [frame] into a new `Bitmap` with [transform] applied; the caller owns the result. Must not run after
     * [frame] was released. Throws `SESSION_CLOSED` after [close]. One `Bitmap` per frame: the identity copies the
     * block as it is, any other transform moves the pixels in one pass into a reused array first ([CameraPixelRearranger],
     * roadmap appendix D Q63 (a)), the same pixels the `Matrix` draw of [transformed] gives. The size is that of the
     * frame header (the answered size, its sides swapped for a frame the plugin turned by a quarter turn), which
     * [CameraFrameGeometry.checkFrame] accepted.
     * zh-CN: 把 [frame] 拷贝到新的 `Bitmap` 并应用 [transform]; 结果归调用方所有. 不得在 [frame] 归还之后调用. [close] 之后抛出 `SESSION_CLOSED`. 每帧只
     * 创建一个 `Bitmap`: 恒等变换直接拷贝帧块, 其他变换先一趟把像素移入复用数组 ([CameraPixelRearranger], 路线图附录 D Q63 (a)), 结果与 [transformed]
     * 的 `Matrix` 绘制相同. 尺寸取帧头的尺寸 (应答的尺寸, 插件转过四分之一圈的帧宽高互换), 已经 [CameraFrameGeometry.checkFrame] 检查.
     */
    @Synchronized
    fun copy(frame: CameraPendingFrame, transform: CameraPixelTransform): Bitmap {
        if (closed) throw CameraErrorMapper.failure(CameraErrorCodes.SESSION_CLOSED, "the analysis has stopped")
        val width = geometry.frameWidth(frame.header.appliedRotationDegrees)
        val height = geometry.frameHeight(frame.header.appliedRotationDegrees)
        val pixels = source.view(frame)
        val bitmap = Bitmap.createBitmap(transform.outputWidth(width, height), transform.outputHeight(width, height), Bitmap.Config.ARGB_8888)
        try {
            if (transform.isIdentity) {
                bitmap.copyPixelsFromBuffer(pixels)
            } else {
                bitmap.copyPixelsFromBuffer(IntBuffer.wrap(rearrangerFor(width, height).rearrange(CameraPixelRearranger.pixelsOf(pixels), transform)))
            }
        } catch (t: Throwable) {
            bitmap.recycle()
            throw t
        }
        return bitmap
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        source.close()
    }

    private interface FrameSource : Closeable {
        fun view(frame: CameraPendingFrame): ByteBuffer
    }

    /** The mapped blocks of API 27+. zh-CN: API 27+ 的已映射块. */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private class SharedMemorySource(private val geometry: CameraFrameGeometry, private val blocks: List<SharedMemory>) : FrameSource {

        private val mapped = ArrayList<ByteBuffer>(blocks.size)

        init {
            try {
                blocks.forEach { mapped += it.mapReadOnly() }
            } catch (t: Throwable) {
                close()
                throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "frame blocks cannot be mapped: ${t.message}", t)
            }
        }

        override fun view(frame: CameraPendingFrame): ByteBuffer {
            frame.close()
            return geometry.frameView(mapped[frame.header.bufferIndex])
        }

        override fun close() {
            mapped.forEach { runCatching { SharedMemory.unmap(it) } }
            mapped.clear()
            blocks.forEach { runCatching { it.close() } }
        }
    }

    /** The frame files of API 24 - 26, read into one direct scratch buffer. zh-CN: API 24 - 26 的帧文件, 读入一个直接暂存缓冲. */
    private class FrameFileSource(private val geometry: CameraFrameGeometry) : FrameSource {

        private val scratch: ByteBuffer = ByteBuffer.allocateDirect(geometry.byteCount)

        override fun view(frame: CameraPendingFrame): ByteBuffer {
            val fd = frame.takeFrameFd()
                ?: throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "frame ${frame.header.seq} carries no frame file")
            ParcelFileDescriptor.AutoCloseInputStream(fd).use { input: FileInputStream ->
                return geometry.readFrame(input.channel, scratch)
            }
        }

        override fun close() = Unit
    }

    companion object {

        /**
         * The transport of a `startAnalysis` answer: shared memory when it carries `buffers`, frame files otherwise.
         * A malformed answer is `INTERNAL`; the blocks of a refused answer are closed.
         * zh-CN: `startAnalysis` 应答对应的传输: 带 `buffers` 时用共享内存, 否则用帧文件. 应答格式错误为 `INTERNAL`; 被拒应答中的块会被关闭.
         */
        fun open(answer: Bundle): CameraFrameTransport {
            val blocks = sharedMemoryBlocks(answer)
            try {
                val geometry = CameraFrameGeometry.of(
                    width = CameraBundles.intOf(answer, CameraResultKeys.WIDTH),
                    height = CameraBundles.intOf(answer, CameraResultKeys.HEIGHT),
                    rowStride = CameraBundles.intOf(answer, CameraResultKeys.ROW_STRIDE),
                    format = answer.getString(CameraResultKeys.FORMAT),
                    blockSizes = blocks?.let { list -> blockSizes(list) },
                )
                val source: FrameSource = if (blocks != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    @Suppress("UNCHECKED_CAST")
                    SharedMemorySource(geometry, blocks as List<SharedMemory>)
                } else {
                    FrameFileSource(geometry)
                }
                return CameraFrameTransport(geometry, source)
            } catch (t: Throwable) {
                blocks?.let { closeBlocks(it) }
                throw t
            }
        }

        /**
         * Closes the blocks of a `startAnalysis` answer the host does not use (it arrived after a timeout or after the
         * session closed); never throws.
         * zh-CN: 关闭宿主不再使用的 `startAnalysis` 应答中的块 (应答在超时或会话关闭之后才到达); 从不抛出.
         */
        fun discard(answer: Bundle?) {
            answer ?: return
            runCatching { sharedMemoryBlocks(answer)?.let { closeBlocks(it) } }
        }

        /** The `buffers` of [answer] (API 27+ only), or null when it carries none. zh-CN: [answer] 中的 `buffers` (仅 API 27+); 没有时为 null. */
        private fun sharedMemoryBlocks(answer: Bundle): List<Any>? {
            if (!answer.containsKey(CameraResultKeys.BUFFERS)) return null
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
                throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "malformed startAnalysis answer: buffers below API 27")
            }
            return readBlocks(answer)
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        private fun readBlocks(answer: Bundle): List<Any> {
            answer.classLoader = SharedMemory::class.java.classLoader
            val parcelables: Array<out Parcelable?>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                answer.getParcelableArray(CameraResultKeys.BUFFERS, SharedMemory::class.java)
            } else {
                @Suppress("DEPRECATION")
                answer.getParcelableArray(CameraResultKeys.BUFFERS)
            }
            val blocks = parcelables.orEmpty().map { it as? SharedMemory }
            if (blocks.any { it == null }) {
                blocks.filterNotNull().forEach { runCatching { it.close() } }
                throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "malformed startAnalysis answer: buffers holds a value that is not SharedMemory")
            }
            return blocks.filterNotNull()
        }

        private fun blockSizes(blocks: List<Any>): List<Long> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) blocks.map { (it as SharedMemory).size.toLong() } else emptyList()

        private fun closeBlocks(blocks: List<Any>) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) blocks.forEach { runCatching { (it as SharedMemory).close() } }
        }

        /**
         * [raw] with [transform] applied (a new `Bitmap`, [raw] recycled), or [raw] itself for the identity. Filtering
         * stays off: quarter turns and mirrors move whole pixels. Used for decoded JPEG captures; analysis frames go
         * through [copy].
         * zh-CN: 对 [raw] 应用 [transform] 的结果 (新的 `Bitmap`, [raw] 被回收); 恒等变换时返回 [raw] 本身. 不开启过滤: 四分之一圈旋转与镜像移动的是整像素.
         * 用于解码后的 JPEG 照片; 分析帧经 [copy] 处理.
         */
        fun transformed(raw: Bitmap, transform: CameraPixelTransform): Bitmap {
            if (transform.isIdentity) return raw
            val matrix = Matrix().apply { setValues(transform.matrixValues(raw.width, raw.height)) }
            val result = try {
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, false)
            } catch (t: Throwable) {
                raw.recycle()
                throw t
            }
            if (result !== raw) raw.recycle()
            return result
        }
    }
}
