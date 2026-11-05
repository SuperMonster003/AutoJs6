package org.autojs.plugin.camera.api

/**
 * Error codes of the camera contract (roadmap D29). The plugin answers them as CameraContract.KEY_ERROR_CODE; the
 * host raises them to scripts as `CameraError.code`. [HOST_ONLY] codes come from the host's own discovery and version
 * checks and never from a plugin. [CANCELLED] is the plugin's answer to a viewfinder the user closed (roadmap D31):
 * the host turns it into a null result and never shows it to scripts. Codes may only ever be appended.
 *
 * zh-CN: 相机契约的错误码 (路线图 D29). 插件以 CameraContract.KEY_ERROR_CODE 应答, 宿主以 `CameraError.code` 抛给脚本. [HOST_ONLY]
 * 中的错误码来自宿主自己的发现与版本检查, 插件不会发出. [CANCELLED] 是用户关闭取景页时插件的应答 (路线图 D31): 宿主转为 null 结果,
 * 不暴露给脚本. 错误码只能追加.
 */
object CameraErrorCodes {

    const val PLUGIN_NOT_INSTALLED = "PLUGIN_NOT_INSTALLED"
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"
    const val HOST_VERSION_TOO_LOW = "HOST_VERSION_TOO_LOW"

    /** The plugin lacks android.permission.CAMERA. */
    const val PERMISSION_DENIED = "PERMISSION_DENIED"

    /** Another session or the plugin viewfinder holds the camera; CameraResultKeys.HOLDER names it. */
    const val CAMERA_BUSY = "CAMERA_BUSY"

    /** No camera matches the request, or another application holds it. */
    const val CAMERA_UNAVAILABLE = "CAMERA_UNAVAILABLE"

    /** The camera may not be used now: no background capability, device policy or privacy toggle. */
    const val CAMERA_DISABLED = "CAMERA_DISABLED"

    /** The request starts a plugin screen but the host is not visible. */
    const val UI_REQUIRES_FOREGROUND = "UI_REQUIRES_FOREGROUND"

    /** The camera or the plugin lacks the feature (torch without flash unit, preview in Node.js, for instance). */
    const val UNSUPPORTED = "UNSUPPORTED"

    /** An option is missing, of the wrong type or out of CameraLimits. */
    const val INVALID_ARGUMENT = "INVALID_ARGUMENT"

    /** The session was closed, the plugin died or the binding was lost. */
    const val SESSION_CLOSED = "SESSION_CLOSED"

    const val TIMEOUT = "TIMEOUT"

    /** A result exceeded CameraLimits (a JPEG above MAX_CAPTURE_BYTES); CameraResultKeys.LIMIT carries the limit. */
    const val LIMIT_EXCEEDED = "LIMIT_EXCEEDED"

    const val INTERNAL = "INTERNAL"

    /** The user closed the viewfinder without a picture; the host answers null (roadmap D31). */
    const val CANCELLED = "CANCELLED"

    val ALL: List<String> = listOf(
        PLUGIN_NOT_INSTALLED,
        PLUGIN_DISABLED,
        HOST_VERSION_TOO_LOW,
        PERMISSION_DENIED,
        CAMERA_BUSY,
        CAMERA_UNAVAILABLE,
        CAMERA_DISABLED,
        UI_REQUIRES_FOREGROUND,
        UNSUPPORTED,
        INVALID_ARGUMENT,
        SESSION_CLOSED,
        TIMEOUT,
        LIMIT_EXCEEDED,
        INTERNAL,
        CANCELLED,
    )

    val HOST_ONLY: Set<String> = setOf(PLUGIN_NOT_INSTALLED, PLUGIN_DISABLED, HOST_VERSION_TOO_LOW)

    /** Codes the host never raises to scripts. */
    val SCRIPT_HIDDEN: Set<String> = setOf(CANCELLED)

    private const val SEPARATOR = ": "

    fun isKnown(code: String?): Boolean = code != null && code in ALL

    /** `CODE` or `CODE: detail`; the form of exception messages inside the host (never across Binder). */
    fun encode(code: String, detail: String? = null): String {
        require(isKnown(code)) { "Unknown camera error code: $code" }
        val text = detail?.trim().orEmpty()
        return if (text.isEmpty()) code else code + SEPARATOR + text
    }

    /** Splits a message made by [encode]; null for any other message. */
    fun decode(message: String?): Pair<String, String>? {
        if (message.isNullOrEmpty()) return null
        val index = message.indexOf(SEPARATOR)
        val code = if (index < 0) message else message.substring(0, index)
        if (!isKnown(code)) return null
        val detail = if (index < 0) "" else message.substring(index + SEPARATOR.length)
        return code to detail
    }
}
