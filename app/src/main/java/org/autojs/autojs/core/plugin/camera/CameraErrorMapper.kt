package org.autojs.autojs.core.plugin.camera

import android.os.DeadObjectException
import android.os.RemoteException
import android.os.TransactionTooLargeException
import kotlinx.coroutines.TimeoutCancellationException
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException

/**
 * A camera failure as the host sees it (3-Prism Camera roadmap D29, appendix A.4): [code] is one of
 * [CameraErrorCodes.ALL], [message] is English text for logs (the script layer shows its own localized text), and the
 * optional details are what the error Bundle named (`holder` of `CAMERA_BUSY`, `cameraId`, `limit`).
 * zh-CN: 宿主所见的相机失败 (3-Prism Camera 路线图 D29, 附录 A.4): [code] 属于 [CameraErrorCodes.ALL], [message] 是供日志使用的英文文本
 * (脚本层显示自己的本地化文案), 可选详情来自错误 Bundle (`CAMERA_BUSY` 的 `holder`, `cameraId`, `limit`).
 */
data class CameraError(
    val code: String,
    val message: String,
    val holder: String? = null,
    val cameraId: String? = null,
    val limit: Long? = null,
)

/**
 * The exception camera failures travel as inside the host; never sent across Binder.
 * zh-CN: 相机失败在宿主内部传递时使用的异常; 从不跨越 Binder.
 */
class CameraPluginException(val error: CameraError, cause: Throwable? = null) : RuntimeException("${error.code}: ${error.message}", cause) {

    val code: String
        get() = error.code
}

/**
 * Maps plugin answers and host failures to [CameraError] (`docs/dev/camera-plugin-protocol-v1.md`, "Error codes"):
 * unknown codes become `INTERNAL` with the code kept in the message, messages are cut to
 * [CameraLimits.MAX_ERROR_MESSAGE_BYTES], and exceptions map per [Phase].
 * zh-CN: 把插件应答与宿主失败映射为 [CameraError] (协议文档 "Error codes" 一节): 未知错误码变为 `INTERNAL` 并在信息中保留原码, 信息截断到
 * [CameraLimits.MAX_ERROR_MESSAGE_BYTES], 异常按 [Phase] 映射.
 */
object CameraErrorMapper {

    /** Where a throwable was raised; the same exception type maps differently per phase. zh-CN: 异常发生的阶段; 同一异常类型在不同阶段映射不同. */
    enum class Phase { DISCOVERY, OPEN, CALL, CAPTURE }

    fun normalize(
        code: String?,
        message: String?,
        holder: String? = null,
        cameraId: String? = null,
        limit: Long? = null,
    ): CameraError {
        val trimmedCode = code?.trim().orEmpty()
        val knownCode = if (CameraErrorCodes.isKnown(trimmedCode)) trimmedCode else CameraErrorCodes.INTERNAL
        val text = buildString {
            if (knownCode != trimmedCode && trimmedCode.isNotEmpty()) {
                append("unknown error code ").append(trimmedCode)
                if (!message.isNullOrBlank()) append(": ")
            }
            append(message?.trim().orEmpty())
        }.ifBlank { defaultMessage(knownCode) }
        return CameraError(
            code = knownCode,
            message = truncate(text, CameraLimits.MAX_ERROR_MESSAGE_BYTES),
            holder = holder?.takeIf { it.isNotBlank() }?.let { truncateChars(it, CameraLimits.MAX_HOLDER_LABEL_CHARS) },
            cameraId = cameraId?.takeIf { it.isNotBlank() },
            limit = limit,
        )
    }

    fun fromThrowable(throwable: Throwable, phase: Phase): CameraError = when (throwable) {
        is CameraPluginException -> throwable.error
        is TimeoutCancellationException -> error(CameraErrorCodes.TIMEOUT, throwable.message ?: "camera call timed out")
        is CancellationException -> error(CameraErrorCodes.SESSION_CLOSED, "camera call cancelled")
        is InterruptedException, is InterruptedIOException -> error(CameraErrorCodes.SESSION_CLOSED, "camera call interrupted")
        is TransactionTooLargeException -> error(CameraErrorCodes.LIMIT_EXCEEDED, describe("the request is too large for one Binder transaction", throwable))
        is DeadObjectException -> when (phase) {
            Phase.DISCOVERY -> error(CameraErrorCodes.PLUGIN_NOT_INSTALLED, "camera plugin process died")
            else -> error(CameraErrorCodes.SESSION_CLOSED, "camera plugin process died")
        }
        is RemoteException -> when (phase) {
            Phase.DISCOVERY -> error(CameraErrorCodes.PLUGIN_NOT_INSTALLED, describe("camera plugin binding failed", throwable))
            else -> error(CameraErrorCodes.SESSION_CLOSED, describe("camera plugin call failed", throwable))
        }
        is SecurityException -> encoded(throwable) ?: error(CameraErrorCodes.UNSUPPORTED, describe("camera plugin refused the caller", throwable))
        is IllegalArgumentException -> encoded(throwable) ?: error(CameraErrorCodes.INVALID_ARGUMENT, describe("invalid options", throwable))
        is IllegalStateException -> encoded(throwable) ?: when (phase) {
            Phase.DISCOVERY, Phase.OPEN -> error(CameraErrorCodes.PLUGIN_NOT_INSTALLED, describe("camera plugin is unavailable", throwable))
            else -> error(CameraErrorCodes.INTERNAL, describe("camera host failure", throwable))
        }
        is UnsupportedOperationException -> encoded(throwable) ?: error(CameraErrorCodes.UNSUPPORTED, describe("camera plugin does not implement the call", throwable))
        is OutOfMemoryError -> error(CameraErrorCodes.LIMIT_EXCEEDED, describe("not enough memory for the image", throwable))
        is IOException -> error(CameraErrorCodes.INTERNAL, describe("camera transfer failed", throwable))
        else -> encoded(throwable) ?: error(CameraErrorCodes.INTERNAL, describe("camera host failure", throwable))
    }

    /** The code the plugin encoded into an exception message (`CODE: detail`), or null for an ordinary message. zh-CN: 插件编码进异常消息的错误码 (`CODE: detail`); 普通消息为 null. */
    fun encoded(throwable: Throwable): CameraError? {
        val decoded = CameraErrorCodes.decode(throwable.message ?: return null) ?: return null
        return normalize(decoded.first, decoded.second)
    }

    fun defaultMessage(code: String): String = when (code) {
        CameraErrorCodes.PLUGIN_NOT_INSTALLED -> "camera plugin is not installed"
        CameraErrorCodes.PLUGIN_DISABLED -> "camera plugin is disabled"
        CameraErrorCodes.HOST_VERSION_TOO_LOW -> "camera plugin requires a newer host"
        CameraErrorCodes.PERMISSION_DENIED -> "the camera plugin has no camera permission; open the plugin to grant it"
        CameraErrorCodes.CAMERA_BUSY -> "the camera is in use"
        CameraErrorCodes.CAMERA_UNAVAILABLE -> "no such camera, or another application holds it"
        CameraErrorCodes.CAMERA_DISABLED -> "the camera may not be used now"
        CameraErrorCodes.UI_REQUIRES_FOREGROUND -> "the camera screen needs the host in the foreground"
        CameraErrorCodes.UNSUPPORTED -> "not supported by the camera plugin or the camera"
        CameraErrorCodes.INVALID_ARGUMENT -> "invalid options"
        CameraErrorCodes.SESSION_CLOSED -> "the camera session is closed"
        CameraErrorCodes.TIMEOUT -> "camera call timed out"
        CameraErrorCodes.LIMIT_EXCEEDED -> "limit exceeded"
        CameraErrorCodes.CANCELLED -> "cancelled by the user"
        else -> "camera plugin failure"
    }

    fun truncate(text: String, maxBytes: Int): String {
        if (text.toByteArray(StandardCharsets.UTF_8).size <= maxBytes) return text
        var end = text.length
        while (end > 0 && text.substring(0, end).toByteArray(StandardCharsets.UTF_8).size > maxBytes) {
            end -= maxOf(1, end / 8)
        }
        // Never split a surrogate pair. zh-CN: 不拆开代理对.
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
        return text.substring(0, end)
    }

    /** [text] cut to [maxChars] UTF-16 units without splitting a surrogate pair (`holderLabel`). zh-CN: 把 [text] 截断到 [maxChars] 个 UTF-16 单元, 不拆开代理对. */
    fun truncateChars(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        var end = maxChars
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
        return text.substring(0, end)
    }

    /** A host-side failure as the exception the client throws. zh-CN: 以客户端抛出的异常表示的宿主侧失败. */
    fun failure(code: String, message: String, cause: Throwable? = null, limit: Long? = null): CameraPluginException =
        CameraPluginException(normalize(code, message, limit = limit), cause)

    /** [fromThrowable] as an exception, keeping a [CameraPluginException] as it is. zh-CN: 以异常形式返回 [fromThrowable]; [CameraPluginException] 原样保留. */
    fun wrap(throwable: Throwable, phase: Phase): CameraPluginException =
        throwable as? CameraPluginException ?: CameraPluginException(fromThrowable(throwable, phase), throwable)

    private fun error(code: String, message: String) = normalize(code, message)

    private fun describe(prefix: String, throwable: Throwable): String {
        val detail = throwable.message?.trim().orEmpty()
        return if (detail.isEmpty()) prefix else "$prefix: $detail"
    }
}
