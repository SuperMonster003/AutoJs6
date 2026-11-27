package org.autojs.autojs.external.shortcut

/** Each desktop instance owns an ID, including instances which run the same script. */
internal data class ShortcutBackupEntry(
    val id: String,
    val shortLabel: String,
    val longLabel: String,
    val target: String,
    val path: String? = null,
    val sourceKind: String? = null,
    val projectRoot: String? = null,
    val icon: ByteArray?,
    val status: Status = Status.PENDING,
    val notified: Boolean = false,
    val requestToken: String? = null,
    val iconNoticeShown: Boolean = false,
) {
    enum class Status { PENDING, PINNED, MISSING, SAVED, REMOVED }

    fun sameLaunch(other: ShortcutBackupEntry): Boolean =
        copy(icon = other.icon, status = other.status, notified = other.notified,
            requestToken = other.requestToken, iconNoticeShown = other.iconNoticeShown) == other

    fun sameDefinition(other: ShortcutBackupEntry): Boolean = sameLaunch(other) &&
        (if (icon == null) other.icon == null else other.icon != null && icon.contentEquals(other.icon))
}

internal data class ShortcutBackupState(
    val entries: List<ShortcutBackupEntry> = emptyList(),
    val markerToken: String? = null,
    val launcher: String? = null,
    val activity: String? = null,
)
