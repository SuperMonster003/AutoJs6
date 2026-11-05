package org.autojs.autojs.core.pref.plugin

import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import java.io.IOException

/**
 * A failed settings transfer call to the plugin [packageName] (docs/settings/ROADMAP.md D27, T25): [code] is one of the
 * error codes of the contract (`UNSUPPORTED_PROTOCOL`, `INVALID_PAYLOAD`, `NEWER_FORMAT`, `TOO_LARGE`, `BUSY`,
 * `FAILED`) or one of the host codes ([TIMEOUT], [DENIED], [UNAVAILABLE], [INVALID_RESULT], [INTERRUPTED]); [reason]
 * groups them into the four kinds the wizards show (T26).
 *
 * zh-CN: 对插件 [packageName] 的设置迁移调用失败 (ROADMAP D27, T25): [code] 为契约的错误码 (`UNSUPPORTED_PROTOCOL`,
 * `INVALID_PAYLOAD`, `NEWER_FORMAT`, `TOO_LARGE`, `BUSY`, `FAILED`) 或宿主侧的错误码 ([TIMEOUT], [DENIED], [UNAVAILABLE],
 * [INVALID_RESULT], [INTERRUPTED]); [reason] 把它们归为向导显示的四种原因 (T26).
 */
class PluginSettingsTransferIOException @JvmOverloads constructor(
    val packageName: String,
    val code: String,
    detail: String? = null,
    cause: Throwable? = null,
) : IOException("$packageName: $code" + (detail?.let { ": $it" } ?: ""), cause) {

    /** The four kinds of failure the wizards show (T26). zh-CN: 向导显示的四种失败原因 (T26). */
    enum class Reason { TIMEOUT, DENIED, BUSY, FAILED }

    val reason: Reason
        get() = reasonOf(code)

    companion object {

        /** No result within [Contract.CALL_TIMEOUT_MILLIS]. zh-CN: 超时未返回. */
        const val TIMEOUT = "TIMEOUT"

        /** The plugin refused the host with a `SecurityException`. zh-CN: 插件以 `SecurityException` 拒绝宿主. */
        const val DENIED = "DENIED"

        /** No provider, no result Bundle or a failure of the call itself. zh-CN: 没有 provider, 没有结果 Bundle 或调用本身失败. */
        const val UNAVAILABLE = "UNAVAILABLE"

        /** A result Bundle that does not follow the contract. zh-CN: 结果 Bundle 不符合契约. */
        const val INVALID_RESULT = "INVALID_RESULT"

        /** The waiting thread was interrupted; its interrupt flag stays set. zh-CN: 等待线程被中断, 其中断标记保持. */
        const val INTERRUPTED = "INTERRUPTED"

        @JvmField
        val HOST_CODES: Set<String> = setOf(TIMEOUT, DENIED, UNAVAILABLE, INVALID_RESULT, INTERRUPTED)

        @JvmField
        val CONTRACT_CODES: Set<String> = setOf(
            Contract.ERROR_UNSUPPORTED_PROTOCOL,
            Contract.ERROR_INVALID_PAYLOAD,
            Contract.ERROR_NEWER_FORMAT,
            Contract.ERROR_TOO_LARGE,
            Contract.ERROR_BUSY,
            Contract.ERROR_FAILED,
        )

        @JvmStatic
        fun reasonOf(code: String): Reason = when (code) {
            TIMEOUT -> Reason.TIMEOUT
            DENIED -> Reason.DENIED
            Contract.ERROR_BUSY -> Reason.BUSY
            else -> Reason.FAILED
        }
    }
}
