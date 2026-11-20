package org.autojs.autojs.core.plugin.xlsx

import android.os.Bundle
import android.os.DeadObjectException
import android.os.RemoteException
import kotlinx.coroutines.TimeoutCancellationException
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException

/**
 * Normalizes the plugin's error answers and host-side failures into [XlsxError] values (3-Tally Sheet roadmap P1.2,
 * appendix C.3). Bundle answers carry `errorCode` / `errorMessage` plus the optional details; the methods of the
 * contract that do not answer with a Bundle throw across Binder with the message `CODE: detail`, which [fromThrowable]
 * decodes whatever the exception class. Unknown codes collapse to `INTERNAL`, a code the plugin must never answer
 * ([PLUGIN_REFUSED]) becomes `INTERNAL` as well, and texts are cut to the contract ceiling.
 * zh-CN: 把插件的错误应答与宿主侧失败规范化为 [XlsxError] (3-Tally Sheet 路线图 P1.2, 附录 C.3). Bundle 应答带 `errorCode` / `errorMessage` 与可选详情;
 * 契约中不以 Bundle 应答的方法跨 Binder 抛出消息为 `CODE: detail` 的异常, [fromThrowable] 不论异常类型都按消息解码. 未知错误码归为 `INTERNAL`,
 * 插件不应应答的错误码 ([PLUGIN_REFUSED]) 同样归为 `INTERNAL`, 文本截断到契约上限.
 */
object XlsxErrorMapper {

    /**
     * Where a throwable was raised; the same exception type maps differently per phase.
     * zh-CN: 异常抛出的阶段; 同一异常类型在不同阶段的映射不同.
     */
    enum class Phase { DISCOVERY, OPEN, CALL, TRANSFER }

    /**
     * Codes only the host may produce: the four `HOST_ONLY` codes plus `STORAGE_PERMISSION_DENIED`, which stays inside the
     * plugin's own screens and never crosses the Binder contract.
     * zh-CN: 只能由宿主产生的错误码: 四个 `HOST_ONLY` 错误码, 加上只出现在插件自身界面, 从不跨越 Binder 契约的 `STORAGE_PERMISSION_DENIED`.
     */
    val PLUGIN_REFUSED: Set<String> = XlsxErrorCodes.HOST_ONLY + XlsxErrorCodes.STORAGE_PERMISSION_DENIED

    /**
     * An error with a known code and bounded texts. [fromPlugin] marks a code the plugin answered, which must not be one of
     * [PLUGIN_REFUSED].
     * zh-CN: 错误码已知且文本有界的错误. [fromPlugin] 表示该错误码来自插件应答, 此时它不能属于 [PLUGIN_REFUSED].
     */
    fun normalize(
        code: String?,
        message: String?,
        cause: String? = null,
        sheet: String? = null,
        ref: String? = null,
        fromPlugin: Boolean = false,
        maxScale: Double? = null,
    ): XlsxError {
        val trimmedCode = code?.trim().orEmpty()
        val refused = fromPlugin && trimmedCode in PLUGIN_REFUSED
        val knownCode = if (XlsxErrorCodes.isKnown(trimmedCode) && !refused) trimmedCode else XlsxErrorCodes.INTERNAL
        val text = buildString {
            if (knownCode != trimmedCode && trimmedCode.isNotEmpty()) {
                append(if (refused) "the plugin answered the host-only error code " else "unknown error code ").append(trimmedCode)
                if (!message.isNullOrBlank()) append(": ")
            }
            append(message?.trim().orEmpty())
        }.ifBlank { defaultMessage(knownCode) }
        return XlsxError(
            code = knownCode,
            message = truncate(text, XlsxContract.MAX_ERROR_MESSAGE_BYTES),
            cause = detail(cause),
            sheet = detail(sheet),
            ref = detail(ref),
            maxScale = renderScale(knownCode, maxScale),
        )
    }

    /**
     * The `maxScale` an error keeps (3-Tally Sheet roadmap D252, Q228 (a)): only on `LIMIT_EXCEEDED`, and only a finite
     * scale within `MIN_RENDER_SCALE` to `MAX_RENDER_SCALE`; anything else is dropped.
     * zh-CN: 错误保留的 `maxScale` (3-Tally Sheet 路线图 D252, Q228 (a)): 只在 `LIMIT_EXCEEDED` 上, 且只保留 `MIN_RENDER_SCALE` 到 `MAX_RENDER_SCALE` 之间的有限值;
     * 其他一律丢弃.
     */
    fun renderScale(code: String, maxScale: Double?): Double? = maxScale?.takeIf {
        code == XlsxErrorCodes.LIMIT_EXCEEDED && it.isFinite() && it >= XlsxContract.MIN_RENDER_SCALE && it <= XlsxContract.MAX_RENDER_SCALE
    }

    /**
     * The error of a plugin Bundle (an answer, or the error bundle of a callback), or null when it carries no error code.
     * A render beyond the ceilings carries `maxScale` (contract version 2).
     * zh-CN: 插件 Bundle (应答或回调的错误 Bundle) 中的错误, 不带错误码时为 null. 超出上限的渲染带 `maxScale` (契约版本 2).
     */
    fun fromBundle(bundle: Bundle?): XlsxError? {
        val code = bundle?.getString(XlsxContract.KEY_ERROR_CODE) ?: return null
        return normalize(
            code = code,
            message = bundle.getString(XlsxContract.KEY_ERROR_MESSAGE),
            cause = bundle.getString(XlsxContract.KEY_ERROR_CAUSE),
            sheet = bundle.getString(XlsxContract.KEY_ERROR_SHEET),
            ref = bundle.getString(XlsxContract.KEY_ERROR_REF),
            fromPlugin = true,
            maxScale = if (bundle.containsKey(XlsxContract.KEY_MAX_SCALE)) bundle.getDouble(XlsxContract.KEY_MAX_SCALE, Double.NaN) else null,
        )
    }

    /**
     * The error of a callback's error bundle; a bundle without a code is reported as `INTERNAL`.
     * zh-CN: 回调错误 Bundle 中的错误; 不带错误码的 Bundle 报告为 `INTERNAL`.
     */
    fun fromErrorBundle(bundle: Bundle?, label: String): XlsxError =
        fromBundle(bundle) ?: normalize(XlsxErrorCodes.INTERNAL, "$label reported an error without a code")

    fun fromThrowable(throwable: Throwable, phase: Phase): XlsxError = when (throwable) {
        is XlsxPluginException -> throwable.error
        is TimeoutCancellationException -> error(XlsxErrorCodes.TIMEOUT, throwable.message ?: "XLSX operation timed out")
        is CancellationException -> error(XlsxErrorCodes.CANCELLED, "XLSX operation cancelled")
        is InterruptedException, is InterruptedIOException -> error(XlsxErrorCodes.CANCELLED, "XLSX operation interrupted")
        is DeadObjectException -> when (phase) {
            Phase.CALL, Phase.TRANSFER -> error(XlsxErrorCodes.SESSION_CLOSED, "XLSX plugin process died")
            else -> error(XlsxErrorCodes.PLUGIN_UNAVAILABLE, "XLSX plugin process died")
        }
        is RemoteException -> when (phase) {
            Phase.CALL, Phase.TRANSFER -> error(XlsxErrorCodes.SESSION_CLOSED, describe("XLSX plugin call failed", throwable))
            else -> error(XlsxErrorCodes.PLUGIN_UNAVAILABLE, describe("XLSX plugin binding failed", throwable))
        }
        is SecurityException -> encoded(throwable) ?: error(XlsxErrorCodes.PLUGIN_UNAVAILABLE, describe("XLSX plugin refused the caller", throwable))
        is IllegalArgumentException -> encoded(throwable) ?: error(XlsxErrorCodes.INVALID_ARGUMENT, describe("invalid argument", throwable))
        is IllegalStateException -> encoded(throwable) ?: when (phase) {
            Phase.DISCOVERY, Phase.OPEN -> error(XlsxErrorCodes.PLUGIN_UNAVAILABLE, describe("XLSX plugin is unavailable", throwable))
            else -> error(XlsxErrorCodes.INTERNAL, describe("XLSX host failure", throwable))
        }
        is FileNotFoundException -> error(XlsxErrorCodes.FILE_NOT_FOUND, describe("file not found", throwable))
        is IOException -> error(XlsxErrorCodes.IO_ERROR, describe("XLSX transfer failed", throwable))
        else -> encoded(throwable) ?: error(XlsxErrorCodes.INTERNAL, describe("XLSX host failure", throwable))
    }

    /**
     * The code the plugin encoded into an exception message (`CODE: detail`), or null for an ordinary message.
     * zh-CN: 插件编码进异常消息 (`CODE: detail`) 的错误码, 普通消息为 null.
     */
    fun encoded(throwable: Throwable): XlsxError? {
        val decoded = XlsxErrorCodes.decode(throwable.message ?: return null) ?: return null
        return normalize(decoded.first, decoded.second, fromPlugin = true)
    }

    /**
     * A ready exception for a host-side failure.
     * zh-CN: 宿主侧失败对应的异常.
     */
    fun failure(code: String, message: String?, cause: Throwable? = null): XlsxPluginException =
        XlsxPluginException(normalize(code, message), cause)

    fun defaultMessage(code: String): String = when (code) {
        XlsxErrorCodes.PLUGIN_UNAVAILABLE -> "XLSX plugin is unavailable"
        XlsxErrorCodes.PLUGIN_DISABLED -> "XLSX plugin is disabled"
        XlsxErrorCodes.PLUGIN_INCOMPATIBLE -> "XLSX plugin is incompatible with this host"
        XlsxErrorCodes.INVALID_ARGUMENT -> "invalid argument"
        XlsxErrorCodes.FILE_NOT_FOUND -> "file not found"
        XlsxErrorCodes.INVALID_FILE -> "file is damaged or not a spreadsheet"
        XlsxErrorCodes.UNSUPPORTED_FORMAT -> "unsupported format"
        XlsxErrorCodes.PASSWORD_REQUIRED -> "the file is encrypted and needs a password"
        XlsxErrorCodes.WRONG_PASSWORD -> "wrong password"
        XlsxErrorCodes.SHEET_NOT_FOUND -> "sheet not found"
        XlsxErrorCodes.RANGE_INVALID -> "invalid range"
        XlsxErrorCodes.LIMIT_EXCEEDED -> "limit exceeded"
        XlsxErrorCodes.TOO_MANY_HANDLES -> "too many open workbooks and writers"
        XlsxErrorCodes.READ_ONLY -> "the workbook is read-only"
        XlsxErrorCodes.FORMULA_ERROR -> "formula evaluation failed"
        XlsxErrorCodes.SESSION_CLOSED -> "the handle is closed"
        XlsxErrorCodes.UI_REQUIRES_FOREGROUND -> "the viewer needs AutoJs6 in the foreground"
        XlsxErrorCodes.STORAGE_PERMISSION_DENIED -> "storage permission denied"
        XlsxErrorCodes.CANCELLED -> "operation cancelled"
        XlsxErrorCodes.TIMEOUT -> "operation timed out"
        XlsxErrorCodes.UNSUPPORTED -> "unsupported feature"
        XlsxErrorCodes.IO_ERROR -> "I/O failure"
        else -> "XLSX plugin failure"
    }

    /**
     * [text] cut at a character boundary so that its UTF-8 form fits [maxBytes].
     * zh-CN: 在字符边界截断 [text], 使其 UTF-8 形式不超过 [maxBytes].
     */
    fun truncate(text: String, maxBytes: Int): String {
        if (text.length * 3 <= maxBytes || text.toByteArray(StandardCharsets.UTF_8).size <= maxBytes) return text
        var bytes = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val size = when {
                codePoint < 0x80 -> 1
                codePoint < 0x800 -> 2
                codePoint < 0x10000 -> 3
                else -> 4
            }
            if (bytes + size > maxBytes) break
            bytes += size
            index += Character.charCount(codePoint)
        }
        return text.substring(0, index)
    }

    private fun detail(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }?.let { truncate(it, XlsxContract.MAX_ERROR_MESSAGE_BYTES) }

    private fun error(code: String, message: String) = normalize(code, message)

    private fun describe(prefix: String, throwable: Throwable): String {
        val detail = throwable.message?.trim().orEmpty()
        return if (detail.isEmpty()) prefix else "$prefix: $detail"
    }
}
