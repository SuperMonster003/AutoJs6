package org.autojs.autojs.core.plugin.pdf

/**
 * Host-side view of one PDF plugin failure (3-Paper PDF roadmap P1.2, D38): a code from `PdfErrorCodes` and a message
 * bounded by `PdfContract.MAX_ERROR_MESSAGE_BYTES`.
 * zh-CN: 一次 PDF 插件失败的宿主端表示 (3-Paper PDF 路线图 P1.2, D38): `PdfErrorCodes` 中的码与不超过 `PdfContract.MAX_ERROR_MESSAGE_BYTES` 的消息.
 */
data class PdfError(
    val code: String,
    val message: String,
)

/**
 * Thrown by the PDF host client; the script layer (roadmap P1.3) turns it into the `PdfError` JS object.
 * zh-CN: PDF 宿主客户端抛出的异常; 脚本层 (路线图 P1.3) 把它转换为 JS 的 `PdfError` 对象.
 */
class PdfPluginException(val error: PdfError, cause: Throwable? = null) : RuntimeException("${error.code}: ${error.message}", cause) {

    val code: String
        get() = error.code
}
