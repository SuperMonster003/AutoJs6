package org.autojs.plugin.camera.api

/**
 * Limits of the camera contract (roadmap D17, D18, D43, appendix C). Both sides enforce them: the host rejects script
 * options outside the ranges with INVALID_ARGUMENT before calling the plugin, and the plugin rejects them again.
 *
 * zh-CN: 相机契约的限制值 (路线图 D17, D18, D43, 附录 C). 双方都执行: 宿主在调用插件前以 INVALID_ARGUMENT 拒绝越界的脚本选项, 插件再校验一次.
 */
object CameraLimits {

    // Analysis resolution (target; the plugin answers the actual size inside these bounds).
    // zh-CN: 连续帧分辨率 (目标值; 插件在此范围内应答实际尺寸).
    const val MIN_ANALYSIS_WIDTH = 160
    const val MIN_ANALYSIS_HEIGHT = 120
    const val MAX_ANALYSIS_WIDTH = 1920
    const val MAX_ANALYSIS_HEIGHT = 1080

    /** Default analysis resolution (roadmap D18, CameraX ImageAnalysis default). */
    const val DEFAULT_ANALYSIS_WIDTH = 640
    const val DEFAULT_ANALYSIS_HEIGHT = 480

    // Target frame rate.
    // zh-CN: 目标帧率.
    const val MIN_FPS = 1
    const val MAX_FPS = 60

    /** Number of SharedMemory blocks (or frame files) of one analysis run. */
    const val FRAME_BUFFER_COUNT = 3

    /** RGBA_8888: rowStride = width * BYTES_PER_PIXEL, rows packed. */
    const val BYTES_PER_PIXEL = 4

    /** Largest frame block: 1920 * 1080 * 4 bytes (8.3 MB; three blocks 25 MB). */
    const val MAX_FRAME_BYTES = MAX_ANALYSIS_WIDTH * MAX_ANALYSIS_HEIGHT * BYTES_PER_PIXEL

    /** The plugin reports its dropped frames through onDropped every this many drops and at stopAnalysis. */
    const val DROPPED_REPORT_INTERVAL = 30

    /** Largest JPEG a capture may deliver (64 MB, same as 3-MLKit Barcode); a bigger one is LIMIT_EXCEEDED. */
    const val MAX_CAPTURE_BYTES = 64L * 1024 * 1024

    // JPEG quality of a capture.
    // zh-CN: 拍照 JPEG 质量.
    const val MIN_QUALITY = 1
    const val MAX_QUALITY = 100
    const val DEFAULT_QUALITY = 95

    /** Sessions per plugin process (roadmap D17: exclusive; a second open is CAMERA_BUSY). */
    const val MAX_SESSIONS = 1

    /** focusAt waits at most this long and answers focused = false on expiry. */
    const val FOCUS_TIMEOUT_MILLIS = 5_000L

    /** Default and largest auto-cancel delay of a focus and metering action; 0 keeps it until the next action. */
    const val DEFAULT_FOCUS_AUTO_CANCEL_MILLIS = 5_000L
    const val MAX_FOCUS_AUTO_CANCEL_MILLIS = 60_000L

    /** Default side of the focus and metering area, normalized to the upright frame (CameraX default 0.15). */
    const val DEFAULT_FOCUS_SIZE = 0.15f

    /** The host waits at most this long for onCaptured or onError after capture answered. */
    const val CAPTURE_TIMEOUT_MILLIS = 15_000L

    /** Host timeout of openSession (camera open plus foreground service start). */
    const val OPEN_TIMEOUT_MILLIS = 15_000L

    /** Host timeout of every other synchronous call (focusAt included, which answers within FOCUS_TIMEOUT_MILLIS). */
    const val CALL_TIMEOUT_MILLIS = 10_000L

    /** The viewfinder (openCaptureUi) waits for the user without limit; the host waits until onCaptured or onError. */
    const val CAPTURE_UI_TIMEOUT_MILLIS = 0L

    /** holderLabel of openSession (a script path) is cut to this many characters. */
    const val MAX_HOLDER_LABEL_CHARS = 512

    /** listCameras answers at most this many cameras, each with at most MAX_RESOLUTIONS entries per list. */
    const val MAX_CAMERAS = 16
    const val MAX_RESOLUTIONS = 64

    /** Upper bound of KEY_ERROR_MESSAGE in UTF-8 bytes. */
    const val MAX_ERROR_MESSAGE_BYTES = 4 * 1024
}
