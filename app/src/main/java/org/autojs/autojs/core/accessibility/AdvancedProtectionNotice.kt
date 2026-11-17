package org.autojs.autojs.core.accessibility

import android.content.Context
import android.os.Build
import android.security.advancedprotection.AdvancedProtectionManager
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

    /** The status line and the explanation, shown in the dialog of the row (the row itself has no summary). */
    fun details(context: Context): String {
        val status = when (isEnabled(context)) {
            true -> R.string.a11y_advanced_protection_on
            false -> R.string.a11y_advanced_protection_off
            null -> R.string.a11y_advanced_protection_unknown
        }
        return context.getString(R.string.a11y_advanced_protection_status, context.getString(status)) +
                "\n\n" + context.getString(R.string.a11y_advanced_protection_explanation)
    }
}
