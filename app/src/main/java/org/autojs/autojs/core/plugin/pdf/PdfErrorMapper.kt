package org.autojs.autojs.core.plugin.pdf

import android.os.Bundle
import android.os.DeadObjectException
import android.os.RemoteException
import kotlinx.coroutines.TimeoutCancellationException
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Normalizes the plugin's error answers and host-side failures into [PdfError] values (3-Paper PDF roadmap P1.2,
 * appendix C.3, `docs/dev/pdf-plugin-protocol-v1.md` "Error Codes"). Bundle answers and `onError` carry
 * `KEY_ERROR_CODE` / `KEY_ERROR_MESSAGE`; the non-Bundle methods of the contract throw `IllegalArgumentException`,
 * `IllegalStateException` or `SecurityException` whose message starts with the code (`PdfErrorCodes.encode`), which
 * [fromThrowable] decodes. Unknown codes collapse to `INTERNAL` and messages are truncated to the contract ceiling.
 * zh-CN: 把插件的错误应答与宿主端失败统一为 [PdfError] (3-Paper PDF 路线图 P1.2, 附录 C.3, 协议文档 "Error Codes" 一节). Bundle 应答与 `onError` 带
 * `KEY_ERROR_CODE` / `KEY_ERROR_MESSAGE`; 契约中的非 Bundle 方法抛出消息以错误码开头 (`PdfErrorCodes.encode`) 的 `IllegalArgumentException`,
 * `IllegalStateException` 或 `SecurityException`, 由 [fromThrowable] 解码. 未知码归为 `INTERNAL`, 消息截断到契约上限.
 */
object PdfErrorMapper {

    /**
     * Where a throwable was raised; the same exception type maps differently per phase.
     * zh-CN: 异常发生的阶段; 同一种异常在不同阶段映射为不同的码.
     */
    enum class Phase { DISCOVERY, OPEN, CALL, TRANSFER }

    fun normalize(code: String?, message: String?): PdfError {
        val trimmedCode = code?.trim().orEmpty()
        val knownCode = if (PdfErrorCodes.isKnown(trimmedCode)) trimmedCode else PdfErrorCodes.INTERNAL
        val text = buildString {
            if (knownCode != trimmedCode && trimmedCode.isNotEmpty()) {
                append("unknown error code ").append(trimmedCode)
                if (!message.isNullOrBlank()) append(": ")
            }
            append(message?.trim().orEmpty())
        }.ifBlank { defaultMessage(knownCode) }
        return PdfError(knownCode, truncate(text, PdfContract.MAX_ERROR_MESSAGE_BYTES))
    }

    /** A failure as an exception of the host client. zh-CN: 以宿主客户端异常表示的失败. */
    fun failure(code: String, message: String?, cause: Throwable? = null) = PdfPluginException(normalize(code, message), cause)

    /**
     * The error of an answer carrying [code] and [message], or null when [code] is absent (a successful answer).
     * zh-CN: 带 [code] 与 [message] 的应答所表示的错误; [code] 缺失 (成功应答) 时为 null.
     */
    fun fromAnswer(code: String?, message: String?): PdfError? = code?.let { normalize(it, message) }

    /** The error of a Bundle answer or of `onError`, or null when the Bundle carries no error code. zh-CN: Bundle 应答或 `onError` 的错误; 不带错误码时为 null. */
    fun fromBundle(bundle: Bundle?): PdfError? =
        bundle?.let { fromAnswer(it.getString(PdfContract.KEY_ERROR_CODE), it.getString(PdfContract.KEY_ERROR_MESSAGE)) }

    fun fromThrowable(throwable: Throwable, phase: Phase): PdfError = when (throwable) {
        is PdfPluginException -> throwable.error
        is TimeoutCancellationException -> error(PdfErrorCodes.TIMEOUT, throwable.message ?: "PDF operation timed out")
        is CancellationException -> error(PdfErrorCodes.CANCELLED, "PDF operation cancelled")
        is InterruptedException, is InterruptedIOException -> error(PdfErrorCodes.CANCELLED, "PDF operation interrupted")
        is DeadObjectException -> when (phase) {
            Phase.CALL, Phase.TRANSFER -> error(PdfErrorCodes.SESSION_CLOSED, "PDF plugin process died")
            else -> error(PdfErrorCodes.PLUGIN_UNAVAILABLE, "PDF plugin process died")
        }
        is RemoteException -> when (phase) {
            Phase.CALL, Phase.TRANSFER -> error(PdfErrorCodes.SESSION_CLOSED, describe("PDF plugin call failed", throwable))
            else -> error(PdfErrorCodes.PLUGIN_UNAVAILABLE, describe("PDF plugin binding failed", throwable))
        }
        // The plugin may encode a code into a SecurityException too (protocol "Conventions"); a plain one is a refused caller.
        // zh-CN: 插件也可能把错误码编码进 SecurityException (协议 "Conventions" 一节); 普通的 SecurityException 表示调用方被拒.
        is SecurityException -> encoded(throwable) ?: error(PdfErrorCodes.PLUGIN_UNAVAILABLE, describe("PDF plugin refused the caller", throwable))
        is IllegalArgumentException -> encoded(throwable) ?: error(PdfErrorCodes.INVALID_ARGUMENT, describe("invalid argument", throwable))
        is IllegalStateException -> encoded(throwable) ?: when (phase) {
            Phase.DISCOVERY, Phase.OPEN -> error(PdfErrorCodes.PLUGIN_UNAVAILABLE, describe("PDF plugin is unavailable", throwable))
            else -> error(PdfErrorCodes.INTERNAL, describe("PDF host failure", throwable))
        }
        is FileNotFoundException -> error(PdfErrorCodes.FILE_NOT_FOUND, describe("file not found", throwable))
        is IOException -> error(PdfErrorCodes.IO_ERROR, describe("PDF transfer failed", throwable))
        else -> error(PdfErrorCodes.INTERNAL, describe("PDF host failure", throwable))
    }

    /** The code the plugin encoded into an exception message (`CODE: detail`), or null for an ordinary message. zh-CN: 插件编码进异常消息的码 (`CODE: detail`); 普通消息为 null. */
    fun encoded(throwable: Throwable): PdfError? {
        val decoded = PdfErrorCodes.decode(throwable.message ?: return null) ?: return null
        return normalize(decoded.first, decoded.second)
    }

    fun defaultMessage(code: String): String = when (code) {
        PdfErrorCodes.PLUGIN_UNAVAILABLE -> "PDF plugin is unavailable"
        PdfErrorCodes.PLUGIN_DISABLED -> "PDF plugin is disabled"
        PdfErrorCodes.PLUGIN_INCOMPATIBLE -> "PDF plugin is incompatible with this host"
        PdfErrorCodes.INVALID_ARGUMENT -> "invalid argument"
        PdfErrorCodes.FILE_NOT_FOUND -> "file not found"
        PdfErrorCodes.INVALID_PDF -> "file is not a readable PDF"
        PdfErrorCodes.PASSWORD_REQUIRED -> "the document needs a password"
        PdfErrorCodes.WRONG_PASSWORD -> "the password does not open the document"
        PdfErrorCodes.PERMISSION_DENIED -> "the document's permissions forbid this operation"
        PdfErrorCodes.PAGE_OUT_OF_RANGE -> "page out of range"
        PdfErrorCodes.LIMIT_EXCEEDED -> "limit exceeded"
        PdfErrorCodes.SESSION_CLOSED -> "session is closed"
        PdfErrorCodes.UI_REQUIRES_FOREGROUND -> "the PDF viewer needs AutoJs6 in the foreground"
        PdfErrorCodes.OCR_UNAVAILABLE -> "no OCR engine is available"
        PdfErrorCodes.STORAGE_PERMISSION_DENIED -> "storage permission denied"
        PdfErrorCodes.CANCELLED -> "operation cancelled"
        PdfErrorCodes.TIMEOUT -> "operation timed out"
        PdfErrorCodes.UNSUPPORTED -> "not supported on this device"
        PdfErrorCodes.IO_ERROR -> "I/O failure"
        else -> "PDF plugin failure"
    }

    /**
     * The longest prefix of [text] whose UTF-8 form fits [maxBytes], cut between code points so a surrogate pair is
     * never split; a lone surrogate is counted as 3 bytes (its encoder writes 1), which errs on the short side.
     * zh-CN: UTF-8 形式不超过 [maxBytes] 的 [text] 最长前缀, 在码点之间截断, 不拆开代理对; 孤立代理按 3 字节计 (编码器写 1 字节), 偏短而不超限.
     */
    fun truncate(text: String, maxBytes: Int): String {
        var bytes = 0
        var end = 0
        while (end < text.length) {
            val codePoint = text.codePointAt(end)
            val width = when {
                codePoint < 0x80 -> 1
                codePoint < 0x800 -> 2
                codePoint < 0x10000 -> 3
                else -> 4
            }
            if (bytes + width > maxBytes) break
            bytes += width
            end += Character.charCount(codePoint)
        }
        return if (end == text.length) text else text.substring(0, end)
    }

    private fun error(code: String, message: String) = normalize(code, message)

    private fun describe(prefix: String, throwable: Throwable): String {
        val detail = throwable.message?.trim().orEmpty()
        return if (detail.isEmpty()) prefix else "$prefix: $detail"
    }
}
