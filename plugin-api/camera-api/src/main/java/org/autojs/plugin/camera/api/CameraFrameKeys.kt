package org.autojs.plugin.camera.api

/**
 * Keys of the oneway ICameraFrameCallback Bundles (roadmap D26, appendix C). A frame is identified by ([BUFFER_INDEX],
 * [SEQ]); the host answers each one with ICameraSession.releaseFrame(bufferIndex, seq).
 *
 * zh-CN: oneway ICameraFrameCallback Bundle 的键 (路线图 D26, 附录 C). 一帧由 ([BUFFER_INDEX], [SEQ]) 标识; 宿主对每一帧调用
 * ICameraSession.releaseFrame(bufferIndex, seq) 归还.
 */
object CameraFrameKeys {

    /** Long; strictly increasing within one analysis run, starting at 1. */
    const val SEQ = "seq"

    /** Int, 0 until CameraLimits.FRAME_BUFFER_COUNT; index into CameraResultKeys.BUFFERS or the frame file. */
    const val BUFFER_INDEX = "bufferIndex"

    /**
     * Int; width of the frame in the block: the width answered by startAnalysis, or the answered height when
     * [APPLIED_ROTATION_DEGREES] is 90 or 270 (rows stay packed, so a row holds `width * 4` bytes).
     */
    const val WIDTH = "width"

    /** Int; height of the frame in the block: the answered height, or the answered width after a quarter turn. */
    const val HEIGHT = "height"

    /**
     * Int, 0 / 90 / 180 / 270; clockwise rotation that still makes the frame in the block upright
     * (ImageInfo.getRotationDegrees; 0 once the plugin turned it, see [APPLIED_ROTATION_DEGREES]).
     */
    const val ROTATION_DEGREES = "rotationDegrees"

    /**
     * Int, 0 / 90 / 180 / 270; present only when the host asked CameraOptionKeys.OUTPUT_UPRIGHT and the plugin turned the
     * frame (roadmap appendix D Q66 (a)): the clockwise rotation the plugin applied to the sensor image. The camera's
     * rotation from upright is this plus [ROTATION_DEGREES]. Absent: the frame has the sensor orientation and the size of
     * the startAnalysis answer.
     */
    const val APPLIED_ROTATION_DEGREES = "appliedRotationDegrees"

    /** Long; sensor timestamp in nanoseconds (ImageInfo.getTimestamp). */
    const val TIMESTAMP_NANOS = "timestampNanos"

    /** String, CameraContract.FACINGS. */
    const val FACING = "facing"

    /** ParcelFileDescriptor, read only; API 24-26 only: the frame file of this buffer index, closed by the host. */
    const val FRAME_FD = "frameFd"

    /** Long; onDropped: frames the plugin dropped since startAnalysis. */
    const val DROPPED_COUNT = "droppedCount"

    /** Long; onDropped: seq of the last frame the plugin sent. */
    const val LAST_SEQ = "lastSeq"
}
