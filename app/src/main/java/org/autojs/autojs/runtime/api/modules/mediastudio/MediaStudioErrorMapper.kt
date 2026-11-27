package org.autojs.autojs.runtime.api.modules.mediastudio

import android.os.DeadObjectException
import android.os.RemoteException
import android.os.TransactionTooLargeException
import kotlinx.coroutines.TimeoutCancellationException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * A media studio failure as the host sees it (3-Slate Studio roadmap appendix C.3): [code] is one of
 * [MediaStudioErrorCodes.ALL], [message] is English text, and [taskId] names the task when the failure belongs to one.
 * zh-CN: 宿主所见的媒体加工失败 (3-Slate Studio 路线图附录 C.3): [code] 属于 [MediaStudioErrorCodes.ALL], [message] 是英文文本,
 * 失败属于某个任务时 [taskId] 为该任务的 id.
 */
data class MediaStudioError(
    val code: String,
    val message: String,
    val taskId: Int? = null,
)

/**
 * The exception media studio failures travel as inside the host; never sent across Binder.
 * zh-CN: 媒体加工失败在宿主内部传递时使用的异常; 从不跨越 Binder.
 */
class MediaStudioPluginException(val error: MediaStudioError, cause: Throwable? = null) : RuntimeException("${error.code}: ${error.message}", cause) {

    val code: String
        get() = error.code

    val taskId: Int?
        get() = error.taskId
}

/**
 * Maps plugin answers and host failures to [MediaStudioError] (`docs/dev/media-studio-plugin-protocol.md`, "Errors"):
 * unknown codes become `INTERNAL_ERROR` with the code kept in the message, messages are cut to
 * [MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS], and exceptions map per [Phase]. Pure Kotlin, so JVM tests cover it.
 * zh-CN: 把插件应答与宿主失败映射为 [MediaStudioError] (协议文档 "Errors" 一节): 未知错误码变为 `INTERNAL_ERROR` 并在信息中保留原码,
 * 信息截断到 [MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS], 异常按 [Phase] 映射. 纯 Kotlin, JVM 测试可覆盖.
 */
object MediaStudioErrorMapper {

    /** Where a throwable was raised; the same exception type maps differently per phase. zh-CN: 异常发生的阶段; 同一异常类型在不同阶段映射不同. */
    enum class Phase { DISCOVERY, CALL, TASK }

    fun normalize(code: String?, message: String?, taskId: Int? = null): MediaStudioError {
        val trimmedCode = code?.trim().orEmpty()
        val knownCode = if (isKnown(trimmedCode)) trimmedCode else MediaStudioErrorCodes.INTERNAL_ERROR
        val text = buildString {
            if (knownCode != trimmedCode && trimmedCode.isNotEmpty()) {
                append("unknown error code ").append(trimmedCode)
                if (!message.isNullOrBlank()) append(": ")
            }
            append(message?.trim().orEmpty())
        }.ifBlank { defaultMessage(knownCode) }
        return MediaStudioError(knownCode, truncateChars(text, MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS), taskId)
    }

    fun fromThrowable(throwable: Throwable, phase: Phase, taskId: Int? = null): MediaStudioError = when (throwable) {
        is MediaStudioPluginException -> if (taskId != null && throwable.error.taskId == null) throwable.error.copy(taskId = taskId) else throwable.error
        is TimeoutCancellationException -> error(MediaStudioErrorCodes.INTERNAL_ERROR, throwable.message ?: "media studio call timed out", taskId)
        is CancellationException -> error(MediaStudioErrorCodes.TASK_CANCELLED, "media studio task cancelled", taskId)
        is InterruptedException, is InterruptedIOException -> error(MediaStudioErrorCodes.TASK_CANCELLED, "media studio call interrupted", taskId)
        is TransactionTooLargeException -> error(MediaStudioErrorCodes.LIMIT_EXCEEDED, describe("the request is too large for one Binder transaction", throwable), taskId)
        is DeadObjectException -> when (phase) {
            Phase.DISCOVERY -> error(MediaStudioErrorCodes.PLUGIN_UNAVAILABLE, "media studio plugin process died", taskId)
            else -> error(MediaStudioErrorCodes.INTERNAL_ERROR, "media studio plugin process died", taskId)
        }
        is RemoteException -> when (phase) {
            Phase.DISCOVERY -> error(MediaStudioErrorCodes.PLUGIN_UNAVAILABLE, describe("media studio plugin binding failed", throwable), taskId)
            else -> error(MediaStudioErrorCodes.INTERNAL_ERROR, describe("media studio plugin call failed", throwable), taskId)
        }
        is SecurityException -> encoded(throwable, taskId) ?: error(MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE, describe("media studio plugin refused the caller", throwable), taskId)
        is IllegalArgumentException -> encoded(throwable, taskId) ?: error(MediaStudioErrorCodes.INVALID_OPTIONS, describe("invalid options", throwable), taskId)
        is IllegalStateException -> encoded(throwable, taskId) ?: when (phase) {
            Phase.DISCOVERY -> error(MediaStudioErrorCodes.PLUGIN_UNAVAILABLE, describe("media studio plugin is unavailable", throwable), taskId)
            else -> error(MediaStudioErrorCodes.INTERNAL_ERROR, describe("media studio host failure", throwable), taskId)
        }
        is UnsupportedOperationException -> encoded(throwable, taskId) ?: error(MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE, describe("media studio plugin does not implement the call", throwable), taskId)
        is OutOfMemoryError -> error(MediaStudioErrorCodes.LIMIT_EXCEEDED, describe("not enough memory", throwable), taskId)
        is IOException -> error(MediaStudioErrorCodes.IO_ERROR, describe("media transfer failed", throwable), taskId)
        else -> encoded(throwable, taskId) ?: error(MediaStudioErrorCodes.INTERNAL_ERROR, describe("media studio host failure", throwable), taskId)
    }

    /** The code the plugin encoded into an exception message (`CODE: detail`), or null for an ordinary message. zh-CN: 插件编码进异常消息的错误码 (`CODE: detail`); 普通消息为 null. */
    fun encoded(throwable: Throwable, taskId: Int? = null): MediaStudioError? {
        val decoded = decode(throwable.message ?: return null) ?: return null
        return normalize(decoded.first, decoded.second, taskId)
    }

    fun defaultMessage(code: String): String = when (code) {
        MediaStudioErrorCodes.PLUGIN_UNAVAILABLE -> "the media studio plugin is not installed"
        MediaStudioErrorCodes.PLUGIN_DISABLED -> "the media studio plugin is disabled"
        MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE -> "the media studio plugin does not match this host"
        MediaStudioErrorCodes.INVALID_OPTIONS -> "invalid options"
        MediaStudioErrorCodes.LIMIT_EXCEEDED -> "limit exceeded"
        MediaStudioErrorCodes.TASK_LIMIT -> "too many unfinished media tasks"
        MediaStudioErrorCodes.UNSUPPORTED_FORMAT -> "unsupported format"
        MediaStudioErrorCodes.CODEC_ERROR -> "codec failure"
        MediaStudioErrorCodes.IO_ERROR -> "cannot read the input or write the output"
        MediaStudioErrorCodes.STORAGE_PERMISSION_DENIED -> "the media studio plugin has no all files access; open the plugin to grant it"
        MediaStudioErrorCodes.TASK_CANCELLED -> "the task was cancelled"
        MediaStudioErrorCodes.TASK_NOT_FOUND -> "no such task"
        MediaStudioErrorCodes.LIBRARY_MISSING -> "the FFmpeg library is not installed"
        MediaStudioErrorCodes.PERMISSION_DENIED -> "permission denied"
        else -> "media studio failure"
    }

    /** [text] cut to [maxChars] UTF-16 units without splitting a surrogate pair. zh-CN: 把 [text] 截断到 [maxChars] 个 UTF-16 单元, 不拆开代理对. */
    fun truncateChars(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        var end = maxChars
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
        return text.substring(0, end)
    }

    /** A host-side failure as an exception. zh-CN: 以异常表示的宿主侧失败. */
    fun failure(code: String, message: String, cause: Throwable? = null, taskId: Int? = null): MediaStudioPluginException =
        MediaStudioPluginException(normalize(code, message, taskId), cause)

    /** [fromThrowable] as an exception, keeping a [MediaStudioPluginException] as it is. zh-CN: 以异常形式返回 [fromThrowable]; [MediaStudioPluginException] 原样保留. */
    fun wrap(throwable: Throwable, phase: Phase, taskId: Int? = null): MediaStudioPluginException =
        (throwable as? MediaStudioPluginException)?.takeIf { taskId == null || it.taskId != null }
            ?: MediaStudioPluginException(fromThrowable(throwable, phase, taskId), throwable)

    /**
     * Every code of `MediaStudioErrorCodes.ALL`, in its order (a copy: the contract's list is not a compile-time constant,
     * and packaged apps carry the contract for its constants only; docs/inrt-slim/ROADMAP.md P6.26).
     *
     * zh-CN: `MediaStudioErrorCodes.ALL` 的每个错误码, 顺序相同 (拷贝: 契约里的清单不是编译期常量, 而打包应用只带契约的常量;
     * docs/inrt-slim/ROADMAP.md P6.26).
     */
    internal val KNOWN_CODES: List<String> = listOf(
        MediaStudioErrorCodes.PLUGIN_UNAVAILABLE,
        MediaStudioErrorCodes.PLUGIN_DISABLED,
        MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE,
        MediaStudioErrorCodes.INVALID_OPTIONS,
        MediaStudioErrorCodes.LIMIT_EXCEEDED,
        MediaStudioErrorCodes.TASK_LIMIT,
        MediaStudioErrorCodes.UNSUPPORTED_FORMAT,
        MediaStudioErrorCodes.CODEC_ERROR,
        MediaStudioErrorCodes.IO_ERROR,
        MediaStudioErrorCodes.STORAGE_PERMISSION_DENIED,
        MediaStudioErrorCodes.TASK_CANCELLED,
        MediaStudioErrorCodes.TASK_NOT_FOUND,
        MediaStudioErrorCodes.LIBRARY_MISSING,
        MediaStudioErrorCodes.PERMISSION_DENIED,
        MediaStudioErrorCodes.INTERNAL_ERROR,
    )

    private const val SEPARATOR = ": "

    /** As `MediaStudioErrorCodes.isKnown`. zh-CN: 同 `MediaStudioErrorCodes.isKnown`. */
    internal fun isKnown(code: String?): Boolean = code != null && code in KNOWN_CODES

    /**
     * As `MediaStudioErrorCodes.decode`: the code and detail of a message encoded as `CODE: detail`, or null when the message
     * does not start with a known code.
     *
     * zh-CN: 同 `MediaStudioErrorCodes.decode`: 编码为 `CODE: detail` 的消息的错误码与详情; 消息不以已知错误码开头时为 null.
     */
    internal fun decode(message: String?): Pair<String, String>? {
        val text = message?.trim() ?: return null
        val code = text.substringBefore(SEPARATOR)
        if (!isKnown(code)) return null
        val detail = if (code.length == text.length) "" else text.substring(code.length + SEPARATOR.length)
        return code to detail
    }

    private fun error(code: String, message: String, taskId: Int?) = normalize(code, message, taskId)

    private fun describe(prefix: String, throwable: Throwable): String {
        val detail = throwable.message?.trim().orEmpty()
        return if (detail.isEmpty()) prefix else "$prefix: $detail"
    }
}
