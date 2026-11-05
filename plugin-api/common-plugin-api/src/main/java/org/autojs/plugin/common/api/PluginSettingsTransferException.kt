package org.autojs.plugin.common.api

import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * A failure of a plugin settings transfer that the plugin reports with a contract error [code], thrown from
 * [PluginSettingsTransferProvider.exportSettings] or [PluginSettingsTransferProvider.importSettings]: for example
 * [Contract.ERROR_BUSY] during a migration of the plugin, or [Contract.ERROR_NEWER_FORMAT] for a document of a newer
 * schema of the plugin. Any other exception is reported as [Contract.ERROR_FAILED].
 */
class PluginSettingsTransferException @JvmOverloads constructor(
    val code: String,
    message: String? = null,
    cause: Throwable? = null,
) : RuntimeException(message ?: code, cause) {

    init {
        require(code in CODES) { "Unknown plugin settings transfer error code: $code" }
    }

    companion object {

        /** Every error code of the contract. */
        @JvmField
        val CODES: Set<String> = setOf(
            Contract.ERROR_UNSUPPORTED_PROTOCOL,
            Contract.ERROR_INVALID_PAYLOAD,
            Contract.ERROR_NEWER_FORMAT,
            Contract.ERROR_TOO_LARGE,
            Contract.ERROR_BUSY,
            Contract.ERROR_FAILED,
        )
    }
}
