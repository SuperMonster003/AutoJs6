package org.autojs.autojs.core.plugin.explorer.archive

import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailure
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerArchiveOpenValues

/** Owns a transient password until one synchronous archive-open Binder call has returned. */
internal class ExplorerArchiveOpenRequestOptions(
    password: CharArray? = null,
) : AutoCloseable {

    private var passwordValue = password?.takeIf(CharArray::isNotEmpty)?.clone()

    init {
        if ((passwordValue?.size ?: 0) > ExplorerActionProtocol.MAX_ARCHIVE_PASSWORD_LENGTH) {
            passwordValue?.fill('\u0000')
            passwordValue = null
            throw IllegalArgumentException("Archive open password is too long")
        }
    }

    val hasPassword: Boolean
        @Synchronized get() = passwordValue != null

    @Synchronized
    fun passwordChars(): CharArray? = passwordValue?.clone()

    @Synchronized
    override fun close() {
        passwordValue?.fill('\u0000')
        passwordValue = null
    }

    override fun toString(): String =
        "ExplorerArchiveOpenRequestOptions(hasPassword=$hasPassword)"
}

internal class ExplorerArchiveOpenInteractionException(
    val interactionKind: Int,
    message: String,
    cause: Throwable,
) : IllegalStateException(message, cause)

/**
 * The plugin answered an archive opening with an error. [pluginMessage] is the text the plugin sent, if any, and [message]
 * too (it stays English when the plugin sent none). The host shows neither (3-Tally Sheet Q286 (a)): the official archive
 * plugin sends an English diagnostic, which goes to the log.
 * zh-CN: 插件对打开压缩包回应了错误. [pluginMessage] 为插件发来的文字 (若有), 也作为 [message] (未发来时保持英文). 宿主都不显示
 * (3-Tally Sheet Q286 (a)): 官方压缩包插件发来的是英文诊断信息, 只写进日志.
 *
 * [userMessage] is the sentence for the user that the plugin sent under `errorUserMessage`, already sanitized by
 * [ExplorerArchiveUserMessage]; the host shows it instead of its own text when present (3-Tally Sheet Q288 (c)).
 * zh-CN: [userMessage] 为插件在 `errorUserMessage` 下发来的给用户看的句子, 已经 [ExplorerArchiveUserMessage] 清洗; 有则宿主显示它,
 * 不显示自己的文字 (3-Tally Sheet Q288 (c)).
 */
internal class ExplorerArchiveOpenRemoteFailure(
    val errorCode: Int,
    message: String,
    val pluginMessage: String? = null,
    val userMessage: String? = null,
) : IllegalStateException(message), ExplorerActionFailure {
    override val reason: ExplorerActionFailureReason
        get() = ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED
}

internal fun archiveOpenInteractionForServiceError(
    protocolVersion: Int,
    serviceErrorCode: Int,
): Int? {
    if (protocolVersion < 11) return null
    return when (serviceErrorCode) {
        ExplorerArchiveOpenValues.ERROR_PASSWORD_REQUIRED ->
            ExplorerArchiveOpenValues.ERROR_PASSWORD_REQUIRED
        ExplorerArchiveOpenValues.ERROR_WRONG_PASSWORD ->
            ExplorerArchiveOpenValues.ERROR_WRONG_PASSWORD
        else -> null
    }
}
