package org.autojs.plugin.camera.api

/**
 * Keys of the answer and callback Bundles the plugin sends to the host (roadmap appendix B.1). Besides these, every
 * Bundle carries CameraContract.KEY_CONTRACT_VERSION and, on failure, KEY_ERROR_CODE and KEY_ERROR_MESSAGE.
 *
 * zh-CN: 插件发给宿主的应答与回调 Bundle 的键 (路线图附录 B.1). 此外每个 Bundle 都带 CameraContract.KEY_CONTRACT_VERSION,
 * 失败时还带 KEY_ERROR_CODE 与 KEY_ERROR_MESSAGE.
 */
object CameraResultKeys {

    // openSession.
    /** IBinder of ICameraSession; the host owns the session from now on and must close it. */
    const val SESSION = "session"

    // startAnalysis (appendix C step 1).
    /** android.os.SharedMemory[CameraLimits.FRAME_BUFFER_COUNT]; absent below API 27, frames then carry CameraFrameKeys.FRAME_FD. */
    const val BUFFERS = "buffers"

    /** Int; actual analysis width or capture width. */
    const val WIDTH = "width"

    /** Int; actual analysis height or capture height. */
    const val HEIGHT = "height"

    /** Int; bytes per row of a frame block, always width * CameraLimits.BYTES_PER_PIXEL (rows packed). */
    const val ROW_STRIDE = "rowStride"

    /** String, CameraContract.FORMATS. */
    const val FORMAT = "format"

    /** Int; frame rate the camera actually runs at (state and startAnalysis). */
    const val ACTUAL_FPS = "actualFps"

    // listCameras: CAMERAS holds one Bundle per camera with the keys below.
    /** Bundle[]; at most CameraLimits.MAX_CAMERAS entries. */
    const val CAMERAS = "cameras"

    /** String; camera id. */
    const val ID = "id"

    /** String, CameraContract.FACINGS. */
    const val FACING = "facing"

    /** Boolean. */
    const val HAS_FLASH = "hasFlash"

    /** Int, 0 / 90 / 180 / 270. */
    const val SENSOR_ROTATION = "sensorRotation"

    /** Float; zoom ratio range of the camera. */
    const val ZOOM_MIN = "zoomMin"
    const val ZOOM_MAX = "zoomMax"

    /** Int; exposure compensation index range. */
    const val EXPOSURE_MIN = "exposureMin"
    const val EXPOSURE_MAX = "exposureMax"

    /** Float; exposure compensation step in EV. */
    const val EXPOSURE_STEP = "exposureStep"

    /** String[] of "WIDTHxHEIGHT"; at most CameraLimits.MAX_RESOLUTIONS entries each. */
    const val ANALYSIS_RESOLUTIONS = "analysisResolutions"
    const val CAPTURE_RESOLUTIONS = "captureResolutions"

    // getState and onStateChanged (script state(), appendix A.2); also ID, FACING, WIDTH, HEIGHT and ACTUAL_FPS.
    /** String, CameraContract.STATES. */
    const val STATE = "state"

    /** Boolean. */
    const val PREVIEWING = "previewing"

    /** Boolean. */
    const val ANALYZING = "analyzing"

    /** Boolean. */
    const val TORCH = "torch"

    /** String, CameraContract.FLASH_MODES. */
    const val FLASH_MODE = "flashMode"

    /** Float; current zoom ratio. */
    const val ZOOM_RATIO = "zoomRatio"

    /** Float, 0..1; current linear zoom. */
    const val ZOOM_LINEAR = "zoomLinear"

    /** Int; current exposure compensation index. */
    const val EXPOSURE_INDEX = "exposureIndex"

    /** Long; frames the plugin delivered in this session. */
    const val FRAMES = "frames"

    /** Long; frames the plugin dropped in this session (the host adds its own drops for the script). */
    const val DROPPED = "dropped"

    /** String; CAMERA_BUSY details and state: the holderLabel of the holding session or CameraContract.HOLDER_PLUGIN_UI. */
    const val HOLDER = "holder"

    /** Boolean; whether the bound preview shows a mirrored image (true for a front preview); absent or false without a preview. */
    const val STATE_PREVIEW_MIRRORED = "previewMirrored"

    // focusAt.
    /** Boolean; whether focus locked within CameraLimits.FOCUS_TIMEOUT_MILLIS. */
    const val FOCUSED = "focused"

    // requestPermission.
    /** Boolean; whether the permission screen was started (false when the permission is already granted). */
    const val LAUNCHED = "launched"

    // onClosed.
    /** String, CameraContract.CLOSE_REASONS. */
    const val REASON = "reason"

    // onCaptured meta (also WIDTH, HEIGHT, FACING).
    /** Long; size of the JPEG behind the descriptor, at most CameraLimits.MAX_CAPTURE_BYTES. */
    const val BYTE_COUNT = "byteCount"

    /** Int, 0 / 90 / 180 / 270; rotation the EXIF orientation encodes (informational, the host reads EXIF itself). */
    const val ROTATION_DEGREES = "rotationDegrees"

    /** Boolean; whether the plugin flipped the EXIF orientation for CameraOptionKeys.MIRROR. */
    const val MIRRORED = "mirrored"

    // Error details (appendix A.4) besides HOLDER.
    /** String; camera id an error refers to. */
    const val ERROR_CAMERA_ID = "cameraId"

    /** Long; the limit an option or result exceeded (LIMIT_EXCEEDED, INVALID_ARGUMENT). */
    const val LIMIT = "limit"
}
