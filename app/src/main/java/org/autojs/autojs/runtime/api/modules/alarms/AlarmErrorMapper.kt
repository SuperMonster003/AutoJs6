package org.autojs.autojs.runtime.api.modules.alarms

import android.os.DeadObjectException
import android.os.RemoteException
import android.os.TransactionTooLargeException
import kotlinx.coroutines.TimeoutCancellationException
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Host-side view of one alarm plugin failure (3-Chime Alarm roadmap 4.4, `docs/dev/alarm-plugin-protocol-v1.md` "Error
 * codes"): a code from `AlarmErrorCodes` and a message bounded by the contract's ceiling.
 *
 * zh-CN: 宿主侧对一次闹钟插件失败的描述 (3-Chime Alarm 路线图 4.4): 来自 `AlarmErrorCodes` 的错误码, 与受契约上限约束的信息.
 */
data class AlarmError(
    val code: String,
    val message: String,
)

/**
 * Thrown by the alarm host client and the binding store; the script layer (P1.4) turns it into the `AlarmError` JS object.
 *
 * zh-CN: 由闹钟宿主客户端与绑定存储抛出; 脚本层 (P1.4) 把它转换为 `AlarmError` JS 对象.
 */
class AlarmPluginException(val error: AlarmError, cause: Throwable? = null) : RuntimeException("${error.code}: ${error.message}", cause) {

    val code: String
        get() = error.code
}

/**
 * Normalizes the plugin's error answers and host-side failures into [AlarmError] values. Answers carry
 * `KEY_ERROR_CODE` / `KEY_ERROR_MESSAGE`; [fromThrowable] maps Binder, timeout and argument failures by the [Phase] they
 * were raised in. Unknown codes collapse to `INTERNAL` and messages are truncated to
 * [AlarmLimits.MAX_ERROR_MESSAGE_BYTES]. Pure apart from the exception types, so the JVM tests run it directly. In main
 * with `alarms.system` (docs/inrt-slim/ROADMAP.md P6.26): it reads only compile-time constants of the alarm contract and
 * keeps its own copies of the code list, [decode] and [truncateUtf8] (`AlarmErrorMapperContractTest` compares them); the
 * answers of the plugin are checked by `AlarmAnswers` in the app flavor.
 *
 * zh-CN: 把插件的错误应答与宿主侧失败规范化为 [AlarmError]. 应答携带 `KEY_ERROR_CODE` / `KEY_ERROR_MESSAGE`; [fromThrowable] 按异常发生的
 * [Phase] 映射 Binder, 超时与参数失败. 未知错误码归为 `INTERNAL`, 信息截断到 [AlarmLimits.MAX_ERROR_MESSAGE_BYTES]. 除异常类型外不依赖
 * Android, JVM 测试可直接运行. 与 `alarms.system` 一起留在 main (docs/inrt-slim/ROADMAP.md P6.26): 只读闹钟契约的编译期常量, 错误码清单,
 * [decode] 与 [truncateUtf8] 用自己的拷贝 (`AlarmErrorMapperContractTest` 核对两者一致); 插件应答由 app 风味的 `AlarmAnswers` 检查.
 */
object AlarmErrorMapper {

    /**
     * Where a throwable was raised; the same exception type maps differently per phase.
     *
     * zh-CN: 异常发生的阶段; 同一异常类型在不同阶段映射不同.
     */
    enum class Phase { DISCOVERY, CALL, LISTEN }

    fun normalize(code: String?, message: String?): AlarmError {
        val trimmedCode = code?.trim().orEmpty()
        val knownCode = if (isKnown(trimmedCode)) trimmedCode else AlarmErrorCodes.INTERNAL
        val text = buildString {
            if (knownCode != trimmedCode && trimmedCode.isNotEmpty()) {
                append("unknown error code ").append(trimmedCode)
                if (!message.isNullOrBlank()) append(": ")
            }
            append(message?.trim().orEmpty())
        }.ifBlank { defaultMessage(knownCode) }
        return AlarmError(knownCode, truncateUtf8(text, AlarmLimits.MAX_ERROR_MESSAGE_BYTES))
    }

    fun fromThrowable(throwable: Throwable, phase: Phase): AlarmError = when (throwable) {
        is AlarmPluginException -> throwable.error
        is TimeoutCancellationException -> error(AlarmErrorCodes.TIMEOUT, throwable.message ?: "alarm plugin call timed out")
        is CancellationException -> error(AlarmErrorCodes.SESSION_CLOSED, "alarm plugin call cancelled")
        is InterruptedException, is InterruptedIOException -> error(AlarmErrorCodes.SESSION_CLOSED, "alarm plugin call interrupted")
        is TransactionTooLargeException -> error(AlarmErrorCodes.LIMIT_EXCEEDED, describe("the request is too large for one Binder transaction", throwable))
        is DeadObjectException -> when (phase) {
            Phase.DISCOVERY -> error(AlarmErrorCodes.PLUGIN_UNAVAILABLE, "alarm plugin process died")
            else -> error(AlarmErrorCodes.SESSION_CLOSED, "alarm plugin process died")
        }
        is RemoteException -> when (phase) {
            Phase.DISCOVERY -> error(AlarmErrorCodes.PLUGIN_UNAVAILABLE, describe("alarm plugin binding failed", throwable))
            else -> error(AlarmErrorCodes.SESSION_CLOSED, describe("alarm plugin call failed", throwable))
        }
        is SecurityException -> encoded(throwable) ?: error(AlarmErrorCodes.PLUGIN_UNAVAILABLE, describe("alarm plugin refused the caller", throwable))
        is IllegalArgumentException -> encoded(throwable) ?: error(AlarmErrorCodes.INVALID_OPTIONS, describe("invalid options", throwable))
        is IllegalStateException -> encoded(throwable) ?: when (phase) {
            Phase.DISCOVERY -> error(AlarmErrorCodes.PLUGIN_UNAVAILABLE, describe("alarm plugin is unavailable", throwable))
            else -> error(AlarmErrorCodes.INTERNAL, describe("alarm host failure", throwable))
        }
        is UnsupportedOperationException -> encoded(throwable) ?: error(AlarmErrorCodes.UNSUPPORTED, describe("alarm plugin does not implement the call", throwable))
        is FileNotFoundException -> error(AlarmErrorCodes.IO_FAILED, describe("file not found", throwable))
        is IOException -> error(AlarmErrorCodes.IO_FAILED, describe("alarm file transfer failed", throwable))
        else -> error(AlarmErrorCodes.INTERNAL, describe("alarm host failure", throwable))
    }

    /**
     * The code a plugin encoded into an exception message (`CODE: detail`), or null for an ordinary message.
     *
     * zh-CN: 插件编码进异常消息的错误码 (`CODE: detail`); 普通消息为 null.
     */
    fun encoded(throwable: Throwable): AlarmError? {
        val decoded = decode(throwable.message ?: return null) ?: return null
        return normalize(decoded.first, decoded.second)
    }

    fun defaultMessage(code: String): String = when (code) {
        AlarmErrorCodes.PLUGIN_UNAVAILABLE -> "alarm plugin is unavailable"
        AlarmErrorCodes.PLUGIN_DISABLED -> "alarm plugin is disabled"
        AlarmErrorCodes.PLUGIN_INCOMPATIBLE -> "alarm plugin is incompatible with this host"
        AlarmErrorCodes.PERMISSION_REQUIRED -> "the alarm plugin lacks a permission; open the plugin to grant it"
        AlarmErrorCodes.INVALID_OPTIONS -> "invalid options"
        AlarmErrorCodes.INVALID_RULE -> "invalid recurrence rule"
        AlarmErrorCodes.NOT_FOUND -> "not found"
        AlarmErrorCodes.LIMIT_EXCEEDED -> "limit exceeded"
        AlarmErrorCodes.NO_HANDLER -> "no clock app handles the request"
        AlarmErrorCodes.UNSUPPORTED -> "not supported by the alarm plugin"
        AlarmErrorCodes.IO_FAILED -> "I/O failure"
        AlarmErrorCodes.HOLIDAY_DATA_MISSING -> "no holiday data for the requested year or region"
        AlarmErrorCodes.TIMEOUT -> "operation timed out"
        AlarmErrorCodes.SESSION_CLOSED -> "the connection to the alarm plugin was closed"
        else -> "alarm plugin failure"
    }

    /**
     * A host-side failure as the exception the client throws.
     *
     * zh-CN: 以客户端抛出的异常表示的宿主侧失败.
     */
    fun failure(code: String, message: String, cause: Throwable? = null): AlarmPluginException =
        AlarmPluginException(normalize(code, message), cause)

    /**
     * [fromThrowable] as an exception, keeping an [AlarmPluginException] as it is.
     *
     * zh-CN: 以异常形式返回 [fromThrowable]; [AlarmPluginException] 原样保留.
     */
    fun wrap(throwable: Throwable, phase: Phase): AlarmPluginException =
        throwable as? AlarmPluginException ?: AlarmPluginException(fromThrowable(throwable, phase), throwable)

    /**
     * Every code of `AlarmErrorCodes.ALL`, in its order (a copy: the contract's list is not a compile-time constant).
     *
     * zh-CN: `AlarmErrorCodes.ALL` 的每个错误码, 顺序相同 (拷贝: 契约里的清单不是编译期常量).
     */
    internal val KNOWN_CODES: List<String> = listOf(
        AlarmErrorCodes.PLUGIN_UNAVAILABLE,
        AlarmErrorCodes.PLUGIN_DISABLED,
        AlarmErrorCodes.PLUGIN_INCOMPATIBLE,
        AlarmErrorCodes.PERMISSION_REQUIRED,
        AlarmErrorCodes.INVALID_OPTIONS,
        AlarmErrorCodes.INVALID_RULE,
        AlarmErrorCodes.NOT_FOUND,
        AlarmErrorCodes.LIMIT_EXCEEDED,
        AlarmErrorCodes.NO_HANDLER,
        AlarmErrorCodes.UNSUPPORTED,
        AlarmErrorCodes.IO_FAILED,
        AlarmErrorCodes.HOLIDAY_DATA_MISSING,
        AlarmErrorCodes.TIMEOUT,
        AlarmErrorCodes.SESSION_CLOSED,
        AlarmErrorCodes.INTERNAL,
    )

    /** As `AlarmErrorCodes.isKnown`. zh-CN: 同 `AlarmErrorCodes.isKnown`. */
    internal fun isKnown(code: String?): Boolean = code != null && code in KNOWN_CODES

    /**
     * As `AlarmErrorCodes.decode`: the code and detail of a message encoded as `CODE: detail`, or null when the message does
     * not start with a known code.
     *
     * zh-CN: 同 `AlarmErrorCodes.decode`: 编码为 `CODE: detail` 的消息的错误码与详情; 消息不以已知错误码开头时为 null.
     */
    internal fun decode(message: String?): Pair<String, String>? {
        val text = message?.trim() ?: return null
        val code = text.substringBefore(SEPARATOR)
        if (!isKnown(code)) return null
        val detail = if (code.length == text.length) "" else text.substring(code.length + SEPARATOR.length)
        return code to detail
    }

    /**
     * As `AlarmBundles.truncateUtf8`: [text] cut at a code point so that its UTF-8 form has at most [maxBytes] bytes.
     *
     * zh-CN: 同 `AlarmBundles.truncateUtf8`: 在码点边界截断 [text], 使其 UTF-8 形式不超过 [maxBytes] 字节.
     */
    internal fun truncateUtf8(text: String, maxBytes: Int): String {
        if (text.toByteArray(Charsets.UTF_8).size <= maxBytes) return text
        val out = StringBuilder()
        var bytes = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val size = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8).size
            if (bytes + size > maxBytes) break
            out.appendCodePoint(codePoint)
            bytes += size
            index += Character.charCount(codePoint)
        }
        return out.toString()
    }

    private const val SEPARATOR = ": "

    private fun error(code: String, message: String) = normalize(code, message)

    private fun describe(prefix: String, throwable: Throwable): String {
        val detail = throwable.message?.trim().orEmpty()
        return if (detail.isEmpty()) prefix else "$prefix: $detail"
    }
}
