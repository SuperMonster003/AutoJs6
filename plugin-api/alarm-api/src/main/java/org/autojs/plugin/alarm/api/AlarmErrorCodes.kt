package org.autojs.plugin.alarm.api

/**
 * Error codes of Bundle answers ([AlarmContract.KEY_ERROR_CODE]), of the exceptions thrown by calls that do not answer
 * with a Bundle, of progress failures and of the host-side `alarms.AlarmError` (roadmap appendix A section 11). A code
 * the host does not know is reported as [INTERNAL].
 *
 * zh-CN: Bundle 应答 ([AlarmContract.KEY_ERROR_CODE]), 不以 Bundle 应答的调用抛出的异常, 进度失败, 以及宿主侧 `alarms.AlarmError` 的错误码
 * (路线图附录 A 第 11 节). 宿主不认识的码报告为 [INTERNAL].
 */
object AlarmErrorCodes {

    const val PLUGIN_UNAVAILABLE = "PLUGIN_UNAVAILABLE"
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"
    const val PLUGIN_INCOMPATIBLE = "PLUGIN_INCOMPATIBLE"

    /** The plugin lacks the exact alarm, notification or full-screen permission; the user grants it on the plugin's screen. */
    const val PERMISSION_REQUIRED = "PERMISSION_REQUIRED"

    /** An option is unknown, of the wrong type or out of range; the message names the key. */
    const val INVALID_OPTIONS = "INVALID_OPTIONS"

    /** The recurrence rule is malformed or uses an unsupported part; the message names the part. */
    const val INVALID_RULE = "INVALID_RULE"

    /** No alarm, timer, ringtone or operation has the id. */
    const val NOT_FOUND = "NOT_FOUND"

    /** A ceiling of [AlarmLimits] would be exceeded. */
    const val LIMIT_EXCEEDED = "LIMIT_EXCEEDED"

    /** No application handles a system clock intent (`alarms.system`, host only). */
    const val NO_HANDLER = "NO_HANDLER"

    /** The feature is not implemented by this plugin build, or the API level is too low (`alarms.system`). */
    const val UNSUPPORTED = "UNSUPPORTED"

    /** A ringtone file cannot be read or its format is not supported. */
    const val IO_FAILED = "IO_FAILED"

    /** The requested region has no holiday data. */
    const val HOLIDAY_DATA_MISSING = "HOLIDAY_DATA_MISSING"

    const val TIMEOUT = "TIMEOUT"

    /** The Binder connection died during the call, or an operation was cancelled. */
    const val SESSION_CLOSED = "SESSION_CLOSED"

    const val INTERNAL = "INTERNAL"

    /** Every code, in the order of roadmap appendix A section 11. */
    val ALL: List<String> = listOf(
        PLUGIN_UNAVAILABLE,
        PLUGIN_DISABLED,
        PLUGIN_INCOMPATIBLE,
        PERMISSION_REQUIRED,
        INVALID_OPTIONS,
        INVALID_RULE,
        NOT_FOUND,
        LIMIT_EXCEEDED,
        NO_HANDLER,
        UNSUPPORTED,
        IO_FAILED,
        HOLIDAY_DATA_MISSING,
        TIMEOUT,
        SESSION_CLOSED,
        INTERNAL,
    )

    /** Codes the host produces itself before any Binder call reaches the plugin. */
    val HOST_ONLY: Set<String> = setOf(PLUGIN_UNAVAILABLE, PLUGIN_DISABLED, PLUGIN_INCOMPATIBLE, NO_HANDLER)

    private const val SEPARATOR = ": "

    fun isKnown(code: String?): Boolean = code != null && code in ALL

    /**
     * Message of an exception thrown across Binder by a call that cannot answer with a Bundle: the code, [SEPARATOR]
     * and the detail (empty detail yields the bare code).
     */
    fun encode(code: String, detail: String? = null): String {
        require(isKnown(code)) { "Unknown alarm error code: $code" }
        val text = detail?.trim().orEmpty()
        return if (text.isEmpty()) code else code + SEPARATOR + text
    }

    /**
     * Splits an [encode]d message into its code and detail; null when the message does not start with a known code, in
     * which case the caller reports [INTERNAL] with the whole message.
     */
    fun decode(message: String?): Pair<String, String>? {
        val text = message?.trim() ?: return null
        val code = text.substringBefore(SEPARATOR)
        if (!isKnown(code)) return null
        val detail = if (code.length == text.length) "" else text.substring(code.length + SEPARATOR.length)
        return code to detail
    }
}
