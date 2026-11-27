package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The header of one `onFrame` call (3-Prism Camera roadmap appendix C step 3); plain values, so the JVM tests build it.
 * [width] and [height] are those of the frame in the block, [rotationDegrees] the clockwise turn that still makes it
 * upright, [appliedRotationDegrees] the turn the plugin already applied (`CameraOptionKeys.OUTPUT_UPRIGHT`, roadmap
 * appendix D Q66 (a)), null for a frame in the sensor orientation (a plugin that does not know the key).
 * zh-CN: 一次 `onFrame` 调用的头部 (3-Prism Camera 路线图附录 C 第 3 步); 均为普通值, JVM 测试可直接构造. [width] 与 [height] 是块内帧的尺寸,
 * [rotationDegrees] 是让它转正还需的顺时针角度, [appliedRotationDegrees] 是插件已施加的旋转 (`CameraOptionKeys.OUTPUT_UPRIGHT`, 路线图附录 D
 * Q66 (a)); 帧保持传感器方向 (插件不认识该键) 时为 null.
 */
data class CameraFrameHeader(
    val seq: Long,
    val bufferIndex: Int,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val timestampNanos: Long,
    val facing: String?,
    val appliedRotationDegrees: Int? = null,
) {

    /** The camera's clockwise rotation from upright, whoever turns the frame (the `rotationDegrees` of the script). zh-CN: 相机相对正向的顺时针旋转, 不论由谁旋正 (脚本看到的 `rotationDegrees`). */
    val cameraRotationDegrees: Int get() = ((appliedRotationDegrees ?: 0) + rotationDegrees) % 360
}

/**
 * The frame layout a `startAnalysis` answer announced (appendix C step 1) and the checks of `CameraFrameTransport`:
 * RGBA_8888 with rows packed, [CameraLimits.FRAME_BUFFER_COUNT] blocks of [byteCount] bytes each, sizes within the
 * analysis limits. A malformed answer is `INTERNAL`; a malformed frame is reported by [checkFrame] and ignored.
 * zh-CN: `startAnalysis` 应答公布的帧布局 (附录 C 第 1 步) 及 `CameraFrameTransport` 的检查: RGBA_8888 行紧排, [CameraLimits.FRAME_BUFFER_COUNT]
 * 块, 每块 [byteCount] 字节, 尺寸在分析范围之内. 格式错误的应答为 `INTERNAL`; 格式错误的帧由 [checkFrame] 报告并被忽略.
 */
data class CameraFrameGeometry(
    val width: Int,
    val height: Int,
) {

    val rowStride: Int get() = width * CameraLimits.BYTES_PER_PIXEL

    val byteCount: Int get() = rowStride * height

    /**
     * Why [header] cannot be used, or null when it can: the buffer index, the size, the rotation and the order of `seq`
     * (above [lastSeq]). Whether the block is held already is the business of [CameraFrameSlot].
     * zh-CN: [header] 无法使用的原因, 可用时为 null: 检查缓冲序号, 尺寸, 旋转角度与 `seq` 的顺序 (须大于 [lastSeq]). 块是否已被持有由
     * [CameraFrameSlot] 判断.
     */
    fun checkFrame(header: CameraFrameHeader, lastSeq: Long): String? {
        val applied = header.appliedRotationDegrees
        return when {
            header.bufferIndex !in 0 until CameraLimits.FRAME_BUFFER_COUNT -> "buffer index ${header.bufferIndex} is outside 0 - ${CameraLimits.FRAME_BUFFER_COUNT - 1}"
            applied != null && !isRotation(applied) -> "applied rotation $applied is not one of $ROTATION_NAMES"
            header.width != frameWidth(applied) || header.height != frameHeight(applied) -> {
                val turned = if (applied != null && swapsSides(applied)) " turned by $applied (${frameWidth(applied)}x${frameHeight(applied)})" else ""
                "frame size ${header.width}x${header.height} differs from the analysis size ${width}x$height$turned"
            }
            !isRotation(header.rotationDegrees) -> "rotation ${header.rotationDegrees} is not one of $ROTATION_NAMES"
            header.seq <= lastSeq -> "seq ${header.seq} does not follow $lastSeq"
            else -> null
        }
    }

    /**
     * The width of a frame in a block: the answered width, or the answered height after a quarter turn of the plugin
     * ([appliedRotationDegrees] 90 or 270, roadmap appendix D Q66 (a)). The byte count stays [byteCount] either way.
     * zh-CN: 块内帧的宽度: 应答的宽度; 插件转过四分之一圈 ([appliedRotationDegrees] 为 90 或 270, 路线图附录 D Q66 (a)) 时为应答的高度. 字节数总是 [byteCount].
     */
    fun frameWidth(appliedRotationDegrees: Int?): Int = if (appliedRotationDegrees != null && swapsSides(appliedRotationDegrees)) height else width

    /** The height of a frame in a block, see [frameWidth]. zh-CN: 块内帧的高度, 见 [frameWidth]. */
    fun frameHeight(appliedRotationDegrees: Int?): Int = if (appliedRotationDegrees != null && swapsSides(appliedRotationDegrees)) width else height

    /**
     * A read-only view of the frame inside [block]: position 0, limit [byteCount]. [block] is never moved, so every view
     * reads the same bytes (`copyPixelsFromBuffer` advances the view).
     * zh-CN: [block] 中帧数据的只读视图: 位置 0, 上限 [byteCount]. [block] 本身不移动, 因此每个视图读取的是同一段字节 (`copyPixelsFromBuffer` 会推进视图位置).
     */
    fun frameView(block: ByteBuffer): ByteBuffer {
        if (block.capacity() < byteCount) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "frame block holds ${block.capacity()} bytes, below $byteCount")
        }
        val view = block.asReadOnlyBuffer()
        view.clear()
        view.limit(byteCount)
        return view
    }

    /**
     * Reads one frame of [byteCount] bytes from the start of [channel] into [target] (the frame file of API 24 - 26).
     * A shorter file is `INTERNAL`; bytes after the frame are not read.
     * zh-CN: 从 [channel] 起始处读取一帧 [byteCount] 字节到 [target] (API 24 - 26 的帧文件). 文件过短为 `INTERNAL`; 帧之后的字节不读取.
     */
    fun readFrame(channel: FileChannel, target: ByteBuffer): ByteBuffer {
        if (target.capacity() < byteCount) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "frame scratch holds ${target.capacity()} bytes, below $byteCount")
        }
        target.clear()
        target.limit(byteCount)
        var position = 0L
        try {
            while (target.hasRemaining()) {
                val read = channel.read(target, position)
                if (read < 0) break
                position += read
            }
        } catch (e: IOException) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "frame file is not readable: ${e.message}", e)
        }
        if (target.hasRemaining()) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "frame file holds $position bytes, below $byteCount")
        }
        target.flip()
        return target
    }

    companion object {

        /** The quarter turns a frame may carry. zh-CN: 帧可携带的四分之一圈旋转角度. */
        const val ROTATION_NAMES = "0, 90, 180, 270"

        fun isRotation(degrees: Int): Boolean = degrees == 0 || degrees == 90 || degrees == 180 || degrees == 270

        /** Whether a turn by [degrees] swaps width and height. zh-CN: 旋转 [degrees] 是否交换宽高. */
        fun swapsSides(degrees: Int): Boolean = degrees == 90 || degrees == 270

        /**
         * The geometry of a `startAnalysis` answer, checked: [blockSizes] is null for the frame file path (no `buffers`),
         * otherwise one size per `SharedMemory` block.
         * zh-CN: 经检查的 `startAnalysis` 应答几何信息: 帧文件路径 (无 `buffers`) 时 [blockSizes] 为 null, 否则为每个 `SharedMemory` 块的大小.
         */
        fun of(width: Int?, height: Int?, rowStride: Int?, format: String?, blockSizes: List<Long>?): CameraFrameGeometry {
            fun malformed(detail: String): Nothing = throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "malformed startAnalysis answer: $detail")
            if (width == null || height == null) malformed("width or height is missing")
            if (width !in CameraLimits.MIN_ANALYSIS_WIDTH..CameraLimits.MAX_ANALYSIS_WIDTH || height !in CameraLimits.MIN_ANALYSIS_HEIGHT..CameraLimits.MAX_ANALYSIS_HEIGHT) {
                malformed("size ${width}x$height is outside ${CameraLimits.MIN_ANALYSIS_WIDTH}x${CameraLimits.MIN_ANALYSIS_HEIGHT} - ${CameraLimits.MAX_ANALYSIS_WIDTH}x${CameraLimits.MAX_ANALYSIS_HEIGHT}")
            }
            val geometry = CameraFrameGeometry(width, height)
            if (rowStride != geometry.rowStride) malformed("rowStride $rowStride is not width * ${CameraLimits.BYTES_PER_PIXEL} = ${geometry.rowStride}")
            if (format != CameraContract.FORMAT_RGBA_8888) malformed("format $format is not ${CameraContract.FORMAT_RGBA_8888}")
            if (blockSizes != null) {
                if (blockSizes.size != CameraLimits.FRAME_BUFFER_COUNT) malformed("${blockSizes.size} buffers instead of ${CameraLimits.FRAME_BUFFER_COUNT}")
                blockSizes.forEachIndexed { index, size ->
                    if (size < geometry.byteCount) malformed("buffer $index holds $size bytes, below ${geometry.byteCount}")
                }
            }
            return geometry
        }
    }
}
