package org.autojs.plugin.mediastudio.api

/**
 * Error codes of Bundle answers and `onError` bundles ([MediaStudioContract.KEY_ERROR_CODE]), of the exceptions thrown by
 * `submit`, and of the host-side `MediaStudioError` (roadmap appendix C.3). A code the host does not know is reported as
 * [INTERNAL_ERROR].
 *
 * zh-CN: Bundle 应答与 `onError` ([MediaStudioContract.KEY_ERROR_CODE]), `submit` 抛出的异常, 以及宿主侧 `MediaStudioError` 的错误码
 * (路线图附录 C.3). 宿主不认识的码报告为 [INTERNAL_ERROR].
 */
object MediaStudioErrorCodes {

    /** The plugin is not installed or its service cannot be bound (host only). */
    const val PLUGIN_UNAVAILABLE = "PLUGIN_UNAVAILABLE"

    /** The plugin is switched off in the Plugin Center (host only). */
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"

    /** The plugin's contract version or required host version does not match this host (host only). */
    const val PLUGIN_INCOMPATIBLE = "PLUGIN_INCOMPATIBLE"

    /** An option is unknown, of the wrong type or out of range, or the operation is not implemented; the message names the key. */
    const val INVALID_OPTIONS = "INVALID_OPTIONS"

    /** A ceiling of [MediaStudioLimits] would be exceeded (GIF frames, inputs, overlays). */
    const val LIMIT_EXCEEDED = "LIMIT_EXCEEDED"

    /** The host token already has [MediaStudioLimits.MAX_TASKS_PER_TOKEN] unfinished tasks. */
    const val TASK_LIMIT = "TASK_LIMIT"

    /** The container, codec or subtitle format of an input or the requested output is not supported. */
    const val UNSUPPORTED_FORMAT = "UNSUPPORTED_FORMAT"

    /** A MediaCodec, MediaExtractor or MediaMuxer call failed. */
    const val CODEC_ERROR = "CODEC_ERROR"

    /** An input cannot be read or the output cannot be written (missing file, existing output, full storage). */
    const val IO_ERROR = "IO_ERROR"

    /** The plugin lacks the "all files access" permission; the user grants it on the plugin's screen (roadmap D9). */
    const val STORAGE_PERMISSION_DENIED = "STORAGE_PERMISSION_DENIED"

    /** The task was cancelled by `cancel`, `cancelAll`, the end of the script or the death of the host Binder. */
    const val TASK_CANCELLED = "TASK_CANCELLED"

    /** No task has the id. */
    const val TASK_NOT_FOUND = "TASK_NOT_FOUND"

    /** Plugin 1.1.0: the FFmpeg library is not installed (roadmap D5). */
    const val LIBRARY_MISSING = "LIBRARY_MISSING"

    /** Plugin 1.2.0: the projection or overlay permission was refused (roadmap D2). Host recording reports it as well. */
    const val PERMISSION_DENIED = "PERMISSION_DENIED"

    const val INTERNAL_ERROR = "INTERNAL_ERROR"

    /** Every code, in the order of roadmap appendix C.3. */
    val ALL: List<String> = listOf(
        PLUGIN_UNAVAILABLE,
        PLUGIN_DISABLED,
        PLUGIN_INCOMPATIBLE,
        INVALID_OPTIONS,
        LIMIT_EXCEEDED,
        TASK_LIMIT,
        UNSUPPORTED_FORMAT,
        CODEC_ERROR,
        IO_ERROR,
        STORAGE_PERMISSION_DENIED,
        TASK_CANCELLED,
        TASK_NOT_FOUND,
        LIBRARY_MISSING,
        PERMISSION_DENIED,
        INTERNAL_ERROR,
    )

    /** Codes the host produces itself before any Binder call reaches the plugin. */
    val HOST_ONLY: Set<String> = setOf(PLUGIN_UNAVAILABLE, PLUGIN_DISABLED, PLUGIN_INCOMPATIBLE)

    private const val SEPARATOR = ": "

    fun isKnown(code: String?): Boolean = code != null && code in ALL

    /**
     * Message of an exception thrown across Binder by `submit`: the code, [SEPARATOR] and the detail (empty detail
     * yields the bare code).
     */
    fun encode(code: String, detail: String? = null): String {
        require(isKnown(code)) { "Unknown media studio error code: $code" }
        val text = detail?.trim().orEmpty()
        return if (text.isEmpty()) code else code + SEPARATOR + text
    }

    /**
     * Splits an [encode]d message into its code and detail; null when the message does not start with a known code, in
     * which case the caller reports [INTERNAL_ERROR] with the whole message.
     */
    fun decode(message: String?): Pair<String, String>? {
        val text = message?.trim() ?: return null
        val code = text.substringBefore(SEPARATOR)
        if (!isKnown(code)) return null
        val detail = if (code.length == text.length) "" else text.substring(code.length + SEPARATOR.length)
        return code to detail
    }
}
