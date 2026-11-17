package org.autojs.autojs.core.plugin.center

/** Plans component overrides without changing a plugin's application or service state. */
internal object PluginLauncherIconPolicy {
    const val DEFAULT = 0
    const val DISABLED = 2

    fun plan(
        show: Boolean,
        current: Map<String, Int>,
        saved: Map<String, Int>?,
        hasVisibleEntry: Boolean,
    ): Map<String, Int> = when {
        !show -> current.mapValues { DISABLED }
        saved != null -> current.mapValues { (name, _) -> saved[name] ?: DEFAULT }
        hasVisibleEntry -> current
        else -> current.mapValues { DEFAULT }
    }

    /** What the "Show launcher icon" row of the plugin settings page shows (T51). */
    enum class RowSummary { SHOWN, HIDDEN, NO_ENTRY }

    data class Row(val enabled: Boolean, val checked: Boolean, val summary: RowSummary)

    /**
     * [hasEntry]: the plugin declares a launcher activity, disabled ones included (a hidden icon is still an entry).
     * Without one the switch is off and unavailable; with one it follows the stored choice as before.
     */
    fun row(hasEntry: Boolean, shown: Boolean): Row = when {
        !hasEntry -> Row(enabled = false, checked = false, summary = RowSummary.NO_ENTRY)
        shown -> Row(enabled = true, checked = true, summary = RowSummary.SHOWN)
        else -> Row(enabled = true, checked = false, summary = RowSummary.HIDDEN)
    }

    fun appliesToNewInstall(installedAtStart: Boolean, installedBeforeAttempt: Boolean, succeeded: Boolean): Boolean =
        succeeded && !installedAtStart && !installedBeforeAttempt

    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
