package org.autojs.plugin.debug.adapter.api

import org.autojs.plugin.common.api.PluginCapabilityKeys

/**
 * Keys of the `PluginInfo.capabilities` Bundle and of [IDebugAdapterPlugin.getCapabilities]. Every
 * value is readable without opening a server, so the plugin center and the drawer can show
 * compatibility before the user switches the listener on.
 */
object DebugAdapterCapabilityKeys {

    /** Long: host `versionCode` the plugin requires (read type-agnostically by the host). */
    const val REQUIRES_HOST_VERSION = PluginCapabilityKeys.REQUIRES_HOST_VERSION

    /** Int: [DebugAdapterContract.CONTRACT_VERSION] implemented by the plugin. */
    const val CONTRACT_VERSION = "debugAdapterContractVersion"

    /** String: Debug Adapter Protocol specification version the listener follows, for example `1.70`. */
    const val DAP_SPEC_VERSION = "debugAdapterDapSpecVersion"

    /** String array: engines the plugin can debug, subset of [DebugAdapterContract.ENGINES]. */
    const val ENGINES = "debugAdapterEngines"

    /** String array: optional features the plugin implements, subset of [DebugAdapterContract.FEATURES]. */
    const val FEATURES = "debugAdapterFeatures"

    /** Int: optional settings extension. Version 1 supports OPEN_SETTINGS and saved configuration. */
    const val SETTINGS_VERSION = "debugAdapterSettingsVersion"

    /** Boolean, getCapabilities only: true after a user stop or before the first successful start. */
    const val USER_STOPPED = "debugAdapterUserStopped"
}
