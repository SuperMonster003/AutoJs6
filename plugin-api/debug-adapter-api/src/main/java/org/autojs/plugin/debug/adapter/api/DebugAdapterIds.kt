package org.autojs.plugin.debug.adapter.api

/**
 * Identity of the official debug adapter plugin (3-Probe Debugger) as reported by `PluginInfo` and
 * checked by the host before binding. A third-party build with a different package name is never
 * selected.
 */
object DebugAdapterIds {

    const val PLUGIN_ID = "three-probe-debugger"
    const val ENGINE = "debug-adapter"
    const val VARIANT_DEFAULT = "default"

    const val DEFAULT_PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.three.probe.debugger"

    /**
     * Smallest host `versionCode` the plugin may declare through
     * `PluginCapabilityKeys.REQUIRES_HOST_VERSION`: the 6.8.1 host build that ships this contract
     * module (roadmap T28, P2.1).
     */
    const val REQUIRED_HOST_VERSION_CODE = 6641L
}
