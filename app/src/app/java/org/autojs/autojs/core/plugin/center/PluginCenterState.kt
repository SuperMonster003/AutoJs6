package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.util.StringUtils.str
import org.autojs.autojs6.R

enum class PluginMechanism(private val displayNameRes: Int) {
    AIDL(R.string.text_plugin_mechanism_aidl),
    SDK(R.string.text_plugin_mechanism_sdk),
    ;

    val displayName: String
        get() = str(displayNameRes)
}

enum class PluginActivatedState {
    NOT_SUPPORTED,
    UNKNOWN,
    RECOMMENDED,
    DONE,
}

sealed class PluginEnabledState {
    data object READY : PluginEnabledState()
    data object DISABLED : PluginEnabledState()
    data class ERROR(val error: PluginError) : PluginEnabledState()
}
