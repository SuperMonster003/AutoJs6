package org.autojs.autojs.app.tool

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs6.BuildConfig
import org.autojs.plugin.debug.adapter.api.DebugAdapterActions
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds

/**
 * What the debug service entry shows (3-Probe P2.3, T20): the availability of the 3-Probe Debugger plugin before a start,
 * then the state of its listener. The listener is shown whoever opened it: the drawer switch, a debug run or a dev
 * connection (T102).
 * zh-CN: 调试服务入口显示的内容 (3-Probe P2.3, T20): 开启前是 3-Probe Debugger 插件的可用性, 之后是其监听的状态. 无论监听由谁打开
 * (抽屉开关, 调试运行或开发连接) 都会显示 (T102).
 */
enum class DebugAdapterUiState {
    NOT_INSTALLED, APPLICATION_DISABLED, ACTIVATION_REQUIRED, PLUGIN_DISABLED, AUTHORIZATION_REQUIRED, INCOMPATIBLE, AVAILABLE,
    CHECKING, STARTING, RUNNING, HOST_UNAVAILABLE, STOPPING, STOPPED, FAILED,
}

/** The facts [DebugAdapterUiPolicy.availability] decides from. zh-CN: [DebugAdapterUiPolicy.availability] 据以判断的事实. */
data class DebugAdapterPluginFacts(
    val installed: Boolean,
    val applicationEnabled: Boolean = true,
    val stopped: Boolean = false,
    val pluginEnabled: Boolean = false,
    val authorized: Boolean = false,
    val compatible: Boolean = true,
)

/**
 * The result of [DebugAdapterInspector.inspect]; [versionName] and [versionCode] belong to the installed plugin (`debug.info`, P2.4).
 * zh-CN: [DebugAdapterInspector.inspect] 的结果; [versionName] 与 [versionCode] 属于已安装的插件 (`debug.info`, P2.4).
 */
data class DebugAdapterInspection(
    val state: DebugAdapterUiState,
    val requiredHostVersion: Long = DebugAdapterIds.REQUIRED_HOST_VERSION_CODE,
    val versionName: String? = null,
    val versionCode: Long = 0L,
)

/**
 * The pure rules of the debug service entry, after `McpServerUiPolicy` without the trust confirmation: the plugin is
 * official only, and an unofficial signer is an authorization the user gives in Plugin Center.
 * zh-CN: 调试服务入口的纯规则, 仿 `McpServerUiPolicy`, 但没有信任确认: 插件只有官方版, 非官方签名由用户在插件中心授权.
 */
object DebugAdapterUiPolicy {

    fun availability(facts: DebugAdapterPluginFacts): DebugAdapterUiState = when {
        !facts.installed -> DebugAdapterUiState.NOT_INSTALLED
        !facts.applicationEnabled -> DebugAdapterUiState.APPLICATION_DISABLED
        !facts.compatible -> DebugAdapterUiState.INCOMPATIBLE
        !facts.authorized -> DebugAdapterUiState.AUTHORIZATION_REQUIRED
        facts.stopped -> DebugAdapterUiState.ACTIVATION_REQUIRED
        !facts.pluginEnabled -> DebugAdapterUiState.PLUGIN_DISABLED
        else -> DebugAdapterUiState.AVAILABLE
    }

    /** The entry state of a listener in contract [state]. zh-CN: 契约状态 [state] 的监听对应的入口状态. */
    fun state(state: String?, hostAvailable: Boolean): DebugAdapterUiState = when (state) {
        DebugAdapterContract.STATE_STARTING -> DebugAdapterUiState.STARTING
        DebugAdapterContract.STATE_RUNNING -> if (hostAvailable) DebugAdapterUiState.RUNNING else DebugAdapterUiState.HOST_UNAVAILABLE
        DebugAdapterContract.STATE_STOPPING -> DebugAdapterUiState.STOPPING
        DebugAdapterContract.STATE_FAILED -> DebugAdapterUiState.FAILED
        else -> DebugAdapterUiState.STOPPED
    }

    /** Whether the drawer switch is on. zh-CN: 抽屉开关是否为开. */
    fun checked(state: DebugAdapterUiState): Boolean = state in CHECKED

    fun progress(state: DebugAdapterUiState): Boolean = state in PROGRESS

    /** States that explain what the user has to do before a start. zh-CN: 说明开启前用户要做什么的状态. */
    fun guidance(state: DebugAdapterUiState): Boolean = state in GUIDANCE

    /** Guidance shown while the switch is off, without a start attempt. zh-CN: 开关关闭时不经开启尝试就显示的引导. */
    val idleGuidance: Set<DebugAdapterUiState> = setOf(DebugAdapterUiState.ACTIVATION_REQUIRED)

    fun refreshedGuidance(current: DebugAdapterUiState, inspected: DebugAdapterUiState): DebugAdapterUiState? = when {
        current == DebugAdapterUiState.STOPPED -> inspected.takeIf { it in idleGuidance }
        !guidance(current) -> null
        inspected == DebugAdapterUiState.AVAILABLE -> DebugAdapterUiState.STOPPED
        inspected == current || !guidance(inspected) -> null
        else -> inspected
    }

    /**
     * The `reason` of `debug.info` (P2.4) for an unavailable plugin, as a lower-case code; null when it is available.
     * zh-CN: 插件不可用时 `debug.info` (P2.4) 的 `reason`, 为小写代码; 可用时为 null.
     */
    fun reasonOf(state: DebugAdapterUiState): String? = when (state) {
        DebugAdapterUiState.NOT_INSTALLED -> "not_installed"
        DebugAdapterUiState.APPLICATION_DISABLED -> "application_disabled"
        DebugAdapterUiState.ACTIVATION_REQUIRED -> "activation_required"
        DebugAdapterUiState.PLUGIN_DISABLED -> "plugin_disabled"
        DebugAdapterUiState.AUTHORIZATION_REQUIRED -> "authorization_required"
        DebugAdapterUiState.INCOMPATIBLE -> "incompatible"
        DebugAdapterUiState.AVAILABLE -> null
        else -> "unavailable"
    }

    private val CHECKED = setOf(
        DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING, DebugAdapterUiState.RUNNING, DebugAdapterUiState.HOST_UNAVAILABLE,
    )

    private val PROGRESS = setOf(DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING, DebugAdapterUiState.STOPPING)

    private val GUIDANCE = setOf(
        DebugAdapterUiState.NOT_INSTALLED, DebugAdapterUiState.APPLICATION_DISABLED, DebugAdapterUiState.ACTIVATION_REQUIRED,
        DebugAdapterUiState.PLUGIN_DISABLED, DebugAdapterUiState.AUTHORIZATION_REQUIRED, DebugAdapterUiState.INCOMPATIBLE,
    )
}

/**
 * Reads the facts of the installed 3-Probe Debugger without binding it, as `McpServerPluginInspector` does: the
 * `DEBUG_ADAPTER` service must require the plugin permission, be exported and declare a host requirement this build meets;
 * the plugin is off until the user turns it on in Plugin Center (T15, T103).
 * zh-CN: 不绑定插件即读取已安装的 3-Probe Debugger 的事实, 与 `McpServerPluginInspector` 相同: `DEBUG_ADAPTER` 服务须要求插件权限,
 * 已导出, 且声明的宿主要求本构建能满足; 插件在用户于插件中心开启之前保持关闭 (T15, T103).
 */
object DebugAdapterInspector {

    @Suppress("DEPRECATION")
    fun inspect(context: Context): DebugAdapterInspection {
        val pm = context.packageManager
        val pkg = try {
            pm.getPackageInfo(DebugAdapterIds.DEFAULT_PACKAGE_NAME, PackageManager.GET_SERVICES or PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (_: PackageManager.NameNotFoundException) {
            return DebugAdapterInspection(DebugAdapterUiState.NOT_INSTALLED)
        }
        val versionName = pkg.versionName
        val versionCode = PackageInfoCompat.getLongVersionCode(pkg)
        val app = pkg.applicationInfo ?: return DebugAdapterInspection(DebugAdapterUiState.FAILED, versionName = versionName, versionCode = versionCode)
        val enabled = when (pm.getApplicationEnabledSetting(DebugAdapterIds.DEFAULT_PACKAGE_NAME)) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            else -> app.enabled
        }
        val serviceNames = pm.queryIntentServices(
            Intent(DebugAdapterActions.SERVICE_ACTION).addCategory(DebugAdapterActions.SERVICE_CATEGORY).setPackage(DebugAdapterIds.DEFAULT_PACKAGE_NAME),
            PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS,
        ).mapNotNull { it.serviceInfo?.name }.toSet()
        val services = pkg.services.orEmpty().filter { it.name in serviceNames && it.permission == DebugAdapterActions.PLUGIN_PERMISSION && it.exported }
        val required = services.mapNotNull { service ->
            service.metaData?.get("requiresHostVersion")?.let(PluginCapabilityResolver::coerceLong)
        }.maxOrNull() ?: DebugAdapterIds.REQUIRED_HOST_VERSION_CODE
        val trust = PluginTrustManager.resolveTrustInfo(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
        val facts = DebugAdapterPluginFacts(
            installed = true,
            applicationEnabled = enabled,
            stopped = app.flags and ApplicationInfo.FLAG_STOPPED != 0,
            pluginEnabled = PluginEnableStore.isEnabled(
                context,
                DebugAdapterIds.DEFAULT_PACKAGE_NAME,
                defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(DebugAdapterIds.ENGINE, trust.authorizedState),
            ),
            authorized = PluginTrustManager.isAuthorized(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME),
            compatible = required <= BuildConfig.VERSION_CODE && services.isNotEmpty(),
        )
        return DebugAdapterInspection(DebugAdapterUiPolicy.availability(facts), required, versionName, versionCode)
    }
}
