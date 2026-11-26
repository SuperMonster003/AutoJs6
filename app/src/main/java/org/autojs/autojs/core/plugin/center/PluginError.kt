package org.autojs.autojs.core.plugin.center

/**
 * The failure codes of a plugin connection and the failure itself, read by the plugin center and by the suspension
 * reason that [PluginEnableStore] stores ([PluginSuspensionReason]), so they stay in main while the plugin center
 * moves to the app flavor (inrt-slim P6.15, D35).
 * zh-CN: 插件连接的失败码与失败本身, 由插件中心与 [PluginEnableStore] 存储的挂起原因 ([PluginSuspensionReason]) 读取,
 * 所以插件中心移到 app 风味后它们仍留在 main (inrt-slim P6.15, D35).
 */
enum class PluginErrorCode {
    NOT_AUTHORIZED,
    BIND_FAILED,
    BIND_SECURITY_EXCEPTION,
    SERVICE_NOT_FOUND,
    HANDSHAKE_TIMEOUT,
    DEAD_OBJECT,
    PLUGIN_PROCESS_CRASHED,
    PROTOCOL_MISMATCH,
    HOST_VERSION_TOO_LOW,
    ROM_FIRST_RUN_RESTRICTED_SUSPECTED,
    INTERNAL_ERROR,
}

data class PluginError(
    val code: PluginErrorCode,
    val message: String? = null,
    val recoverHint: String? = null,
    val causeClass: String? = null,
    // The system refused the binding (PluginBindRefusedException), as ColorOS does for a plugin that is not running.
    // zh-CN: 系统拒绝了绑定 (PluginBindRefusedException), 如 ColorOS 对未运行的插件.
    val bindRefused: Boolean = false,
)
