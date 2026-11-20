package org.autojs.autojs.core.plugin.xlsx

/**
 * Host-side view of one XLSX plugin failure (3-Tally Sheet roadmap P1.2, appendix C.3): a code from `XlsxErrorCodes`, a
 * message bounded by the contract ceiling and the optional details the plugin attaches (`errorCause`, `errorSheet`,
 * `errorRef`, for example the failing cell of a recalculation; `maxScale`, the largest scale at which a render that
 * failed with `LIMIT_EXCEEDED` fits one image, roadmap D252 / Q228 (a)).
 * zh-CN: 一次 XLSX 插件失败的宿主侧表示 (3-Tally Sheet 路线图 P1.2, 附录 C.3): `XlsxErrorCodes` 中的错误码, 受契约上限约束的消息, 以及插件附带的可选详情
 * (`errorCause`, `errorSheet`, `errorRef`, 例如重算失败的单元格; `maxScale`, 以 `LIMIT_EXCEEDED` 失败的渲染能放进单张图片的最大比例, 路线图 D252 /
 * Q228 (a)).
 */
data class XlsxError(
    val code: String,
    val message: String,
    val cause: String? = null,
    val sheet: String? = null,
    val ref: String? = null,
    val maxScale: Double? = null,
)

/**
 * Thrown by the XLSX host clients; the script layer (roadmap P1.3) turns it into the `XlsxError` JS object. Open for the
 * failures that carry more than the error (the rows a `Writer` transfer had sent, roadmap Q100 (a)).
 * zh-CN: 由 XLSX 宿主客户端抛出; 脚本层 (路线图 P1.3) 将其转换为 `XlsxError` JS 对象. 可被继承, 供携带错误之外信息的失败使用 (`Writer` 传输失败前已发送的行,
 * 路线图 Q100 (a)).
 */
open class XlsxPluginException(val error: XlsxError, cause: Throwable? = null) : RuntimeException("${error.code}: ${error.message}", cause) {

    val code: String
        get() = error.code
}
