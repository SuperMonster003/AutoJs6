package org.autojs.plugin.xlsx.api

/**
 * Error codes of Bundle answers ([XlsxContract.KEY_ERROR_CODE]), of `onError` callbacks, of the exceptions thrown by calls
 * that do not answer with a Bundle and of the script-side `XlsxError` (roadmap D42, appendix C.3). The set is closed for
 * contract version 1; a code the host does not know is reported as [INTERNAL].
 *
 * zh-CN: Bundle 应答 ([XlsxContract.KEY_ERROR_CODE]), `onError` 回调, 不以 Bundle 应答的调用所抛异常, 以及脚本侧 `XlsxError` 的错误码 (路线图 D42, 附录 C.3).
 * 该集合在契约版本 1 中是封闭的; 宿主不认识的码按 [INTERNAL] 报告.
 */
object XlsxErrorCodes {

    const val PLUGIN_UNAVAILABLE = "PLUGIN_UNAVAILABLE"
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"
    const val PLUGIN_INCOMPATIBLE = "PLUGIN_INCOMPATIBLE"
    const val INVALID_ARGUMENT = "INVALID_ARGUMENT"
    const val FILE_NOT_FOUND = "FILE_NOT_FOUND"

    /** Damaged, or not a spreadsheet. zh-CN: 文件损坏或不是表格文件. */
    const val INVALID_FILE = "INVALID_FILE"
    const val UNSUPPORTED_FORMAT = "UNSUPPORTED_FORMAT"
    const val PASSWORD_REQUIRED = "PASSWORD_REQUIRED"
    const val WRONG_PASSWORD = "WRONG_PASSWORD"
    const val SHEET_NOT_FOUND = "SHEET_NOT_FOUND"
    const val RANGE_INVALID = "RANGE_INVALID"

    /** A ceiling of [XlsxContract] or of the format (cells, xls rows and columns, styles, chunk size). zh-CN: 触及契约或格式的上限 (单元格, xls 行列, 样式, 行块大小). */
    const val LIMIT_EXCEEDED = "LIMIT_EXCEEDED"
    const val TOO_MANY_HANDLES = "TOO_MANY_HANDLES"

    /** A write on a streamed workbook, or one the target format does not support. zh-CN: 对流式工作簿的写操作, 或目标格式不支持的写操作. */
    const val READ_ONLY = "READ_ONLY"
    const val FORMULA_ERROR = "FORMULA_ERROR"
    const val SESSION_CLOSED = "SESSION_CLOSED"
    const val UI_REQUIRES_FOREGROUND = "UI_REQUIRES_FOREGROUND"

    /** Only the plugin's own screens report it; it never crosses the Binder contract. zh-CN: 只在插件自己的界面中出现, 不经 Binder 契约传递. */
    const val STORAGE_PERMISSION_DENIED = "STORAGE_PERMISSION_DENIED"
    const val CANCELLED = "CANCELLED"
    const val TIMEOUT = "TIMEOUT"
    const val UNSUPPORTED = "UNSUPPORTED"
    const val IO_ERROR = "IO_ERROR"
    const val INTERNAL = "INTERNAL"

    /** Every code of contract version 1, in the order of roadmap appendix C.3. zh-CN: 契约版本 1 的全部错误码, 顺序同路线图附录 C.3. */
    val ALL: List<String> = listOf(
        PLUGIN_UNAVAILABLE,
        PLUGIN_DISABLED,
        PLUGIN_INCOMPATIBLE,
        INVALID_ARGUMENT,
        FILE_NOT_FOUND,
        INVALID_FILE,
        UNSUPPORTED_FORMAT,
        PASSWORD_REQUIRED,
        WRONG_PASSWORD,
        SHEET_NOT_FOUND,
        RANGE_INVALID,
        LIMIT_EXCEEDED,
        TOO_MANY_HANDLES,
        READ_ONLY,
        FORMULA_ERROR,
        SESSION_CLOSED,
        UI_REQUIRES_FOREGROUND,
        STORAGE_PERMISSION_DENIED,
        CANCELLED,
        TIMEOUT,
        UNSUPPORTED,
        IO_ERROR,
        INTERNAL,
    )

    /** Codes the host produces itself, never answered by the plugin. zh-CN: 由宿主自行产生, 插件从不应答的错误码. */
    val HOST_ONLY: Set<String> = setOf(PLUGIN_UNAVAILABLE, PLUGIN_DISABLED, PLUGIN_INCOMPATIBLE, UI_REQUIRES_FOREGROUND)

    private const val SEPARATOR = ": "

    fun isKnown(code: String?): Boolean = code != null && code in ALL

    /**
     * Message of an exception thrown across Binder by a call that cannot answer with a Bundle: the code, [SEPARATOR] and the
     * detail (an empty detail yields the bare code).
     * zh-CN: 不能以 Bundle 应答的调用跨 Binder 抛出的异常消息: 错误码, [SEPARATOR] 与详情 (详情为空时只有错误码).
     */
    fun encode(code: String, detail: String? = null): String {
        require(isKnown(code)) { "Unknown XLSX error code: $code" }
        val text = detail?.trim().orEmpty()
        return if (text.isEmpty()) code else code + SEPARATOR + text
    }

    /**
     * Splits an [encode]d message into its code and detail; null when the message does not start with a known code, in which
     * case the caller reports [INTERNAL] with the whole message.
     * zh-CN: 把 [encode] 得到的消息拆成错误码与详情; 消息不以已知错误码开头时返回 null, 调用方以 [INTERNAL] 报告整条消息.
     */
    fun decode(message: String?): Pair<String, String>? {
        val text = message?.trim() ?: return null
        val code = text.substringBefore(SEPARATOR)
        if (!isKnown(code)) return null
        val detail = if (code.length == text.length) "" else text.substring(code.length + SEPARATOR.length)
        return code to detail
    }
}
