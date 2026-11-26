package org.autojs.autojs.core.plugin.mcp

import org.autojs.autojs.core.plugin.PluginBindRefusedException
import org.autojs.plugin.mcp.server.api.McpServerContract

/** User-facing state; discovery failures never masquerade as an uninstalled package. */
enum class McpServerUiState {
    NOT_INSTALLED, APPLICATION_DISABLED, ACTIVATION_REQUIRED, PLUGIN_DISABLED,
    AUTHORIZATION_REQUIRED, TRUST_CONFIRMATION_REQUIRED, INCOMPATIBLE, AVAILABLE,
    CHECKING, STARTING, RUNNING, HOST_UNAVAILABLE, STOPPING, STOPPED, FAILED,
}

data class McpServerPluginFacts(
    val installed: Boolean,
    val applicationEnabled: Boolean = true,
    val stopped: Boolean = false,
    val pluginEnabled: Boolean = false,
    val authorized: Boolean = false,
    val trustedSigner: Boolean = false,
    val signerConfirmed: Boolean = false,
    val compatible: Boolean = true,
)

object McpServerUiPolicy {
    fun availability(facts: McpServerPluginFacts): McpServerUiState = when {
        !facts.installed -> McpServerUiState.NOT_INSTALLED
        !facts.applicationEnabled -> McpServerUiState.APPLICATION_DISABLED
        !facts.compatible -> McpServerUiState.INCOMPATIBLE
        !facts.authorized -> McpServerUiState.AUTHORIZATION_REQUIRED
        !facts.trustedSigner && !facts.signerConfirmed -> McpServerUiState.TRUST_CONFIRMATION_REQUIRED
        facts.stopped -> McpServerUiState.ACTIVATION_REQUIRED
        !facts.pluginEnabled -> McpServerUiState.PLUGIN_DISABLED
        else -> McpServerUiState.AVAILABLE
    }

    fun state(status: McpServerStatus): McpServerUiState = when (status.state) {
        McpServerContract.STATE_STARTING -> McpServerUiState.STARTING
        McpServerContract.STATE_RUNNING -> if (status.hostAvailable) McpServerUiState.RUNNING else McpServerUiState.HOST_UNAVAILABLE
        McpServerContract.STATE_STOPPING -> McpServerUiState.STOPPING
        McpServerContract.STATE_FAILED -> McpServerUiState.FAILED
        else -> McpServerUiState.STOPPED
    }

    fun checked(state: McpServerUiState): Boolean = state in setOf(
        McpServerUiState.CHECKING, McpServerUiState.STARTING, McpServerUiState.RUNNING, McpServerUiState.HOST_UNAVAILABLE,
    )

    fun progress(state: McpServerUiState): Boolean = state in setOf(
        McpServerUiState.CHECKING, McpServerUiState.STARTING, McpServerUiState.STOPPING,
    )

    /** Guidance left by a refused switch attempt; it goes stale when the plugin package or its plugin state changes. */
    fun guidance(state: McpServerUiState): Boolean = state in setOf(
        McpServerUiState.NOT_INSTALLED, McpServerUiState.APPLICATION_DISABLED, McpServerUiState.ACTIVATION_REQUIRED,
        McpServerUiState.PLUGIN_DISABLED, McpServerUiState.AUTHORIZATION_REQUIRED, McpServerUiState.TRUST_CONFIRMATION_REQUIRED,
        McpServerUiState.INCOMPATIBLE,
    )

    /**
     * Guidance shown while the switch is off without a refused attempt: an installed plugin that
     * Android has not activated yet (a new install stays stopped until something starts it) needs
     * one step from the user, so the drawer names it before the switch is touched. Missing or
     * disabled plugins keep waiting for a switch attempt, so users without the plugin see nothing.
     */
    val idleGuidance: Set<McpServerUiState> = setOf(McpServerUiState.ACTIVATION_REQUIRED)

    /** State to show after the plugin changed while the switch is off; null keeps the current state. */
    fun refreshedGuidance(current: McpServerUiState, inspected: McpServerUiState): McpServerUiState? = when {
        current == McpServerUiState.STOPPED -> inspected.takeIf { it in idleGuidance }
        !guidance(current) -> null
        inspected == McpServerUiState.AVAILABLE -> McpServerUiState.STOPPED
        inspected == current || !guidance(inspected) -> null
        else -> inspected
    }

    /**
     * Whether a start failed because the system did not let the host bind to the plugin: `bindService` returned false
     * ([PluginBindRefusedException], ColorOS refusing a plugin whose process is not running) or threw a
     * [SecurityException] (an IntentFirewall rule, or a system that blocks one app from starting another). Flyme makes
     * `bindService` return false until the plugin may run in the background (MCP Server issue #3, issues P22), so the
     * drawer names those settings instead of the port (issues P20).
     * zh-CN: 启动失败是否因为系统不让宿主绑定插件: `bindService` 返回 false ([PluginBindRefusedException], ColorOS 拒绝绑定进程未在运行的
     * 插件) 或抛出 [SecurityException] (IntentFirewall 规则, 或拦截一个应用启动另一个应用的系统). Flyme 在插件获准后台运行之前让
     * `bindService` 返回 false (MCP Server issue #3, issues P22), 因此抽屉提示这些设置, 而不是端口 (issues P20).
     */
    fun bindBlocked(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.take(8).any { it is PluginBindRefusedException || it is SecurityException }
}
