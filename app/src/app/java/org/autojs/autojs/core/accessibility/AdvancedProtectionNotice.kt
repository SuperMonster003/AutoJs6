package org.autojs.autojs.core.accessibility

import android.content.Context
import android.os.Build
import android.security.advancedprotection.AdvancedProtectionManager
import androidx.core.content.ContextCompat
import org.autojs.autojs6.R

/** Reports the global mode, never a claim that a particular service is restricted. */
object AdvancedProtectionNotice {

    /** The plugin whose accessibility service Advanced Protection can restrict (3-Adapt A11y). */
    const val PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.three.adapt.a11y"

    /** Android 17. The manager exists from API 36, the row of the plugin settings page is shown from here on (T53). */
    const val MIN_SHOWN_SDK = 37

    /** Whether the plugin settings page of [packageName] has the "Security" section with the Advanced Protection row. */
    fun appliesTo(packageName: String, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        packageName == PACKAGE_NAME && sdkInt >= MIN_SHOWN_SDK

    /** The global mode: true / false, or null when the platform has no manager or the read fails. */
    fun isEnabled(context: Context): Boolean? = if (Build.VERSION.SDK_INT >= 36) runCatching {
        context.getSystemService(AdvancedProtectionManager::class.java)?.isAdvancedProtectionEnabled
    }.getOrNull() else null

    /** "On", "Off" or "Unavailable": the summary of the row on the plugin settings page (maintainer 2026-11-18). */
    fun statusText(context: Context, enabled: Boolean? = isEnabled(context)): String = context.getString(
        when (enabled) {
            true -> R.string.a11y_advanced_protection_on
            false -> R.string.a11y_advanced_protection_off
            null -> R.string.a11y_advanced_protection_unknown
        },
    )

    /** The status line and the explanation, shown in the dialog of the row. */
    fun details(context: Context): String =
        context.getString(R.string.a11y_advanced_protection_status, statusText(context)) +
                "\n\n" + context.getString(R.string.a11y_advanced_protection_explanation)

    /**
     * Calls [onChange] on the main thread whenever the global mode changes, until the returned handle is closed.
     * Null when the platform has no manager or the registration is refused.
     */
    fun watch(context: Context, onChange: (Boolean) -> Unit): AutoCloseable? {
        if (Build.VERSION.SDK_INT < 36) return null
        return runCatching {
            val manager = context.getSystemService(AdvancedProtectionManager::class.java) ?: return null
            val callback = AdvancedProtectionManager.Callback { enabled -> onChange(enabled) }
            manager.registerAdvancedProtectionCallback(ContextCompat.getMainExecutor(context), callback)
            AutoCloseable { runCatching { manager.unregisterAdvancedProtectionCallback(callback) } }
        }.getOrNull()
    }
}
