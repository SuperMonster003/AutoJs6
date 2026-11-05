package org.autojs.plugin.camera.api

/**
 * Version, common answer keys and closed value sets of the camera contract (3-Prism Camera roadmap D16, D23, appendix
 * B.1; docs/dev/camera-plugin-protocol-v1.md). Every answer Bundle carries [KEY_CONTRACT_VERSION]; a failure is
 * [KEY_ERROR_CODE] (a [CameraErrorCodes] code) plus [KEY_ERROR_MESSAGE], never an exception across Binder. The values
 * are frozen (CameraContractTest): later versions append, never edit.
 *
 * zh-CN: 相机契约的版本, 通用应答键与闭合取值集合 (3-Prism Camera 路线图 D16, D23, 附录 B.1; docs/dev/camera-plugin-protocol-v1.md).
 * 每个应答 Bundle 都带 [KEY_CONTRACT_VERSION]; 失败以 [KEY_ERROR_CODE] ([CameraErrorCodes] 中的错误码) 加 [KEY_ERROR_MESSAGE] 表达,
 * 不跨 Binder 抛异常. 这些值已冻结 (CameraContractTest): 后续版本只追加, 不修改.
 */
object CameraContract {

    /** Contract version of this module (roadmap D16: recording appends version 2 in plugin 1.1.0). */
    const val CONTRACT_VERSION = 1
    const val MIN_CONTRACT_VERSION = 1
    const val MAX_CONTRACT_VERSION = 1

    fun supportsContractVersion(version: Int): Boolean = version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    /** Int; present in every answer Bundle and every callback Bundle. */
    const val KEY_CONTRACT_VERSION = "contractVersion"

    /** String, one of [CameraErrorCodes.ALL]; present only when the call failed. */
    const val KEY_ERROR_CODE = "errorCode"

    /** String, at most [CameraLimits.MAX_ERROR_MESSAGE_BYTES] UTF-8 bytes; for logs, not for scripts. */
    const val KEY_ERROR_MESSAGE = "errorMessage"

    // Lens facing (CameraOptionKeys.FACING, CameraResultKeys.FACING).
    // zh-CN: 镜头朝向.
    const val FACING_BACK = "back"
    const val FACING_FRONT = "front"
    const val FACING_EXTERNAL = "external"
    val FACINGS: Set<String> = setOf(FACING_BACK, FACING_FRONT, FACING_EXTERNAL)

    // Capture flash mode (CameraOptionKeys.FLASH_MODE, ICameraSession.setFlashMode).
    // zh-CN: 拍照闪光模式.
    const val FLASH_AUTO = "auto"
    const val FLASH_ON = "on"
    const val FLASH_OFF = "off"
    val FLASH_MODES: Set<String> = setOf(FLASH_AUTO, FLASH_ON, FLASH_OFF)

    // Pixel format of the analysis frames (CameraResultKeys.FORMAT; appendix C: rows packed, 4 bytes per pixel).
    // zh-CN: 连续帧像素格式 (附录 C: 行紧排, 每像素 4 字节).
    const val FORMAT_RGBA_8888 = "RGBA_8888"
    val FORMATS: Set<String> = setOf(FORMAT_RGBA_8888)

    // Session lifecycle (CameraResultKeys.STATE of getState and ICameraSessionCallback.onStateChanged).
    // zh-CN: 会话生命周期.
    /** The session object exists and the camera is being opened. */
    const val STATE_OPENING = "opening"

    /** The camera is open; actual resolution and frame rate are known (roadmap D33). */
    const val STATE_READY = "ready"

    /** The session ended; onClosed carries the reason. */
    const val STATE_CLOSED = "closed"
    val STATES: Set<String> = setOf(STATE_OPENING, STATE_READY, STATE_CLOSED)

    // Close reasons (CameraResultKeys.REASON of ICameraSessionCallback.onClosed).
    // zh-CN: 关闭原因.
    /** The host closed the session (host shutdown, plugin disabled, binding lost on the host side). */
    const val CLOSE_REASON_HOST = "host"

    /** The script called close, or the script ended and the host closed its sessions. */
    const val CLOSE_REASON_SCRIPT = "script"

    /**
     * The user pressed "stop this script" on the plugin viewfinder that met CAMERA_BUSY (roadmap appendix D Q7 (a)); the
     * host closes the session, sends the script a close event with this reason and stops the holding script.
     */
    const val CLOSE_REASON_PLUGIN_UI = "pluginUi"

    /** CameraX reported the camera as disconnected or taken by another application. */
    const val CLOSE_REASON_CAMERA_DISCONNECTED = "cameraDisconnected"

    /** A system policy took the camera away (device policy, background restriction, privacy toggle). */
    const val CLOSE_REASON_POLICY = "policy"

    /** An unrecoverable error; the Bundle also carries KEY_ERROR_CODE and KEY_ERROR_MESSAGE. */
    const val CLOSE_REASON_ERROR = "error"
    val CLOSE_REASONS: Set<String> = setOf(
        CLOSE_REASON_HOST,
        CLOSE_REASON_SCRIPT,
        CLOSE_REASON_PLUGIN_UI,
        CLOSE_REASON_CAMERA_DISCONNECTED,
        CLOSE_REASON_POLICY,
        CLOSE_REASON_ERROR,
    )

    /** CameraResultKeys.HOLDER of CAMERA_BUSY when the plugin's own viewfinder holds the camera (roadmap D17, D31). */
    const val HOLDER_PLUGIN_UI = "pluginUi"

    // Features advertised through CameraCapabilityKeys.FEATURES (roadmap D42).
    // zh-CN: 经 CameraCapabilityKeys.FEATURES 声明的功能.
    const val FEATURE_PREVIEW = "preview"
    const val FEATURE_ANALYSIS = "analysis"
    const val FEATURE_CAPTURE = "capture"
    const val FEATURE_TORCH = "torch"
    const val FEATURE_ZOOM = "zoom"
    const val FEATURE_EXPOSURE = "exposure"
    const val FEATURE_FOCUS = "focus"
    const val FEATURE_FLASH = "flash"
    const val FEATURE_CAPTURE_UI = "captureUi"
    const val FEATURE_SHARED_MEMORY = "sharedMemory"
    val FEATURES: Set<String> = setOf(
        FEATURE_PREVIEW,
        FEATURE_ANALYSIS,
        FEATURE_CAPTURE,
        FEATURE_TORCH,
        FEATURE_ZOOM,
        FEATURE_EXPOSURE,
        FEATURE_FOCUS,
        FEATURE_FLASH,
        FEATURE_CAPTURE_UI,
        FEATURE_SHARED_MEMORY,
    )
}
