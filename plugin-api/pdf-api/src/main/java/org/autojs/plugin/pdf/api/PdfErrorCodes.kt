package org.autojs.plugin.pdf.api

/**
 * Error codes of Bundle answers ([PdfContract.KEY_ERROR_CODE]), of [IPdfProgressCallback.onError], of the exceptions
 * thrown by calls that do not answer with a Bundle and of the host-side `PdfError` (roadmap appendix C.3, D38). The set
 * is closed for contract versions 1 and 2 (version 2 adds no code); a code the host does not know is reported as
 * [INTERNAL].
 *
 * zh-CN: Bundle 应答 ([PdfContract.KEY_ERROR_CODE]), [IPdfProgressCallback.onError], 非 Bundle 方法所抛异常与宿主 `PdfError` 共用的
 * 错误码 (路线图附录 C.3, D38). 契约版本 1 与 2 内为封闭集合 (版本 2 没有新增); 宿主不认识的码按 [INTERNAL] 报告.
 */
object PdfErrorCodes {

    /** Host only: no enabled, authorized and compatible plugin answers the PDF service. */
    const val PLUGIN_UNAVAILABLE = "PLUGIN_UNAVAILABLE"

    /** Host only: the plugin is installed but switched off in the plugin center. */
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"

    /** Host only: the plugin speaks no contract version of the host or requires a newer host. */
    const val PLUGIN_INCOMPATIBLE = "PLUGIN_INCOMPATIBLE"

    /** A request value or combination is invalid; the host also refuses unknown script option keys with it (roadmap D28). */
    const val INVALID_ARGUMENT = "INVALID_ARGUMENT"

    const val FILE_NOT_FOUND = "FILE_NOT_FOUND"

    /** The input is not a PDF the plugin can parse (or not an image of `fromImages`). */
    const val INVALID_PDF = "INVALID_PDF"

    /** The document is encrypted and the request carried no password (roadmap D12). */
    const val PASSWORD_REQUIRED = "PASSWORD_REQUIRED"

    /** The password does not open the document (roadmap D12). */
    const val WRONG_PASSWORD = "WRONG_PASSWORD"

    /** The permission bits of the document forbid the operation (for example `save` without the owner password). */
    const val PERMISSION_DENIED = "PERMISSION_DENIED"

    /** A page number or range lies outside `1..pageCount` (roadmap D32). */
    const val PAGE_OUT_OF_RANGE = "PAGE_OUT_OF_RANGE"

    /** A ceiling of [PdfContract] was hit: open documents, render pixels, options size, inputs, outputs or answers. */
    const val LIMIT_EXCEEDED = "LIMIT_EXCEEDED"

    /** The document or viewer session was closed, or the plugin process died, while the call ran. */
    const val SESSION_CLOSED = "SESSION_CLOSED"

    /** `pdf.view` while the host is in the background and cannot start an Activity (roadmap D21). */
    const val UI_REQUIRES_FOREGROUND = "UI_REQUIRES_FOREGROUND"

    /** Host only in practice: the OCR branch of `pdf.text` found no OCR engine (roadmap D19). */
    const val OCR_UNAVAILABLE = "OCR_UNAVAILABLE"

    /** Standalone plugin screens only: the plugin lacks its own storage permission (roadmap D7). */
    const val STORAGE_PERMISSION_DENIED = "STORAGE_PERMISSION_DENIED"

    /** The operation was cancelled through `cancel(opId)`, a stopped script or a dead callback Binder (roadmap D11). */
    const val CANCELLED = "CANCELLED"

    /** A timeout the caller asked for expired (contract version 1 sets no default operation timeout, appendix D Q7). */
    const val TIMEOUT = "TIMEOUT"

    /**
     * The plugin cannot do this on the device (for example `fromHtml` without a usable print adapter, Q5), or the
     * operation needs a contract version the peer did not negotiate (a version-1 plugin asked for `formFields`).
     */
    const val UNSUPPORTED = "UNSUPPORTED"

    const val IO_ERROR = "IO_ERROR"

    const val INTERNAL = "INTERNAL"

    /** Every code of contract versions 1 and 2, in the order of roadmap appendix C.3. */
    val ALL: List<String> = listOf(
        PLUGIN_UNAVAILABLE,
        PLUGIN_DISABLED,
        PLUGIN_INCOMPATIBLE,
        INVALID_ARGUMENT,
        FILE_NOT_FOUND,
        INVALID_PDF,
        PASSWORD_REQUIRED,
        WRONG_PASSWORD,
        PERMISSION_DENIED,
        PAGE_OUT_OF_RANGE,
        LIMIT_EXCEEDED,
        SESSION_CLOSED,
        UI_REQUIRES_FOREGROUND,
        OCR_UNAVAILABLE,
        STORAGE_PERMISSION_DENIED,
        CANCELLED,
        TIMEOUT,
        UNSUPPORTED,
        IO_ERROR,
        INTERNAL,
    )

    /** Codes the host produces itself before any Binder call reaches the plugin. */
    val HOST_ONLY: Set<String> = setOf(PLUGIN_UNAVAILABLE, PLUGIN_DISABLED, PLUGIN_INCOMPATIBLE)

    private const val SEPARATOR = ": "

    fun isKnown(code: String?): Boolean = code != null && code in ALL

    /**
     * Message of an exception thrown across Binder by a call that cannot answer with a Bundle: the code, [SEPARATOR]
     * and the detail (empty detail yields the bare code).
     */
    fun encode(code: String, detail: String? = null): String {
        require(isKnown(code)) { "Unknown PDF error code: $code" }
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
