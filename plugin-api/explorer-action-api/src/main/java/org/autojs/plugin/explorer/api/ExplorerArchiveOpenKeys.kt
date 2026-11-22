package org.autojs.plugin.explorer.api

/** Bounded v11 result returned by IExplorerActionPlugin.openArchiveV11. */
object ExplorerArchiveOpenKeys {
    const val SESSION_BINDER = "sessionBinder"
    const val ERROR_CODE = "errorCode"
    const val ERROR_MESSAGE = "errorMessage"

    /**
     * Optional one-sentence explanation for the user, in the host's interface language, next to the
     * English [ERROR_MESSAGE] diagnostic. Same name in [ExplorerArchiveOperationKeys.ERROR_USER_MESSAGE]
     * and [ExplorerArchiveMutationKeys.ERROR_USER_MESSAGE]. Hosts read it whenever it is present,
     * regardless of the declared protocol version; see docs/dev/explorer-archive-user-message-v1.md.
     */
    const val ERROR_USER_MESSAGE = "errorUserMessage"
}
