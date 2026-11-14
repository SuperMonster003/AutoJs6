package org.autojs.autojs.core.plugin.debug

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.debug.adapter.api.DebugAdapterActions
import org.autojs.plugin.debug.adapter.api.DebugAdapterCapabilityKeys
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import org.autojs.plugin.debug.adapter.api.IDebugAdapterCallback
import org.autojs.plugin.debug.adapter.api.IDebugAdapterPlugin
import org.autojs.plugin.debug.adapter.api.IDebugAdapterSession
import org.autojs.plugin.debug.adapter.api.IDebugHostBroker
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * Strict host wrapper of the 3-Probe Debugger Binder contract (3-Probe P2.2, T93), after [org.autojs.autojs.core.plugin.mcp.McpServerPluginHost]:
 * the plugin is disabled by default, must carry the official package name, protect its service with the plugin permission
 * and declare a contract version the host understands before a server is opened. The app flavor manifest queries the
 * package and the service with its category (P2.3), besides the main manifest's `QUERY_ALL_PACKAGES`.
 * zh-CN: 3-Probe Debugger Binder 契约的严格宿主封装 (3-Probe P2.2, T93), 仿 [org.autojs.autojs.core.plugin.mcp.McpServerPluginHost]: 插件默认关闭,
 * 必须使用官方包名, 用插件权限保护服务, 并声明宿主理解的契约版本, 之后才能打开服务. 除主清单的 `QUERY_ALL_PACKAGES` 之外, app 风味清单查询该包以及带分类的服务 (P2.3).
 */
object DebugAdapterPluginHost {

    const val ACTION_DEBUG_ADAPTER = DebugAdapterActions.SERVICE_ACTION

    private const val LABEL = "3-Probe Debugger"

    private val host = AidlPluginHost(
        action = ACTION_DEBUG_ADAPTER,
        category = DebugAdapterActions.SERVICE_CATEGORY,
        tag = "DebugAdapterHost",
        moduleLabel = LABEL,
        proxyFactory = { binder -> IDebugAdapterPlugin.Stub.asInterface(binder) },
        infoReader = { proxy -> validatePluginInfo(proxy.getInfo()) },
        defaultEnabled = false,
        defaultEnabledFor = { context, packageName -> PluginDefaultEnabledPolicy.isEnabledByDefault(context, DebugAdapterIds.ENGINE, packageName) },
        preBindValidator = ::validateService,
        // The plugin owns the pairing confirmation a computer requests, as MCP Server does.
        // zh-CN: 与 MCP Server 一样, 插件负责电脑发起的配对确认界面.
        allowActivityStarts = true,
    )

    suspend fun discover(context: Context) = withContext(Dispatchers.IO) {
        host.discover(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
    }

    suspend fun probe(context: Context, packageName: String): PluginInfo = withContext(Dispatchers.IO) {
        require(packageName == DebugAdapterIds.DEFAULT_PACKAGE_NAME) { "Unsupported debug adapter package: $packageName" }
        host.probe(context, packageName)
    }

    fun queryServiceCount(context: Context): Int = queryContractServices(context).size

    suspend fun getCapabilities(context: Context): Bundle = withContext(Dispatchers.IO) {
        val target = selectOrThrow(context)
        host.call(context, target) { proxy -> proxy.getCapabilities() ?: Bundle() }
    }

    /**
     * Opens a server on a dedicated binding lease. The caller owns the returned lease and closes it after
     * `IDebugAdapterSession.close()`; [DebugAdapterSessionController] does both and adds death handling and rebinding.
     * zh-CN: 在专用绑定租约上打开服务. 调用方持有返回的租约, 在 `IDebugAdapterSession.close()` 之后关闭它;
     * [DebugAdapterSessionController] 负责这两步, 并处理死亡与重绑.
     */
    suspend fun openServer(
        context: Context,
        config: DebugAdapterConfig,
        broker: IDebugHostBroker,
        callback: IDebugAdapterCallback,
    ): AidlPluginHost.LeasedCall<IDebugAdapterSession> = openingDebugAdapter {
        config.validate()?.let { throw IllegalArgumentException("${it.code}: ${it.message}") }
        val target = selectOrThrow(context)
        host.callWithDedicatedBindingLease(context, target, retryOnRemoteException = false) { proxy ->
            openServerWithContract(proxy, config, broker, callback)
        }
    }

    internal fun openServerWithContract(
        proxy: IDebugAdapterPlugin,
        config: DebugAdapterConfig,
        broker: IDebugHostBroker,
        callback: IDebugAdapterCallback,
    ): IDebugAdapterSession {
        validatePluginInfo(proxy.getInfo())
        val session = proxy.openServer(DebugAdapterBundles.configToBundle(config), broker, callback)
        return checkNotNull(session) { "the debug adapter returned no session" }
    }

    private suspend fun selectOrThrow(context: Context): AidlPluginHost.Discovered = host.selectOrThrow(
        context = context,
        engineId = DebugAdapterIds.PLUGIN_ID,
        engine = DebugAdapterIds.ENGINE,
        variant = DebugAdapterIds.VARIANT_DEFAULT,
        label = LABEL,
    )

    /** Checks the identity, contract version and host requirement of [info]. zh-CN: 检查 [info] 的身份, 契约版本与宿主要求. */
    fun validatePluginInfo(info: PluginInfo): PluginInfo = DebugAdapterPluginRules.validate(info)

    private fun validateService(context: Context, serviceInfo: ServiceInfo) {
        require(serviceInfo.packageName == DebugAdapterIds.DEFAULT_PACKAGE_NAME) { "Unsupported debug adapter package: ${serviceInfo.packageName}" }
        require(serviceInfo.exported && serviceInfo.enabled) { "the debug adapter service is not exported and enabled" }
        require(serviceInfo.permission == DebugAdapterActions.PLUGIN_PERMISSION) {
            "the debug adapter service must require ${DebugAdapterActions.PLUGIN_PERMISSION}"
        }
        val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
        require(component in queryContractServices(context)) { "the debug adapter service does not declare the required action and category" }
    }

    private fun queryContractServices(context: Context): Set<ComponentName> {
        val intent = Intent(DebugAdapterActions.SERVICE_ACTION).apply {
            addCategory(DebugAdapterActions.SERVICE_CATEGORY)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            setPackage(DebugAdapterIds.DEFAULT_PACKAGE_NAME)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentServices(intent, 0)
        }
        return resolved.mapNotNull { item -> item.serviceInfo?.let { ComponentName(it.packageName, it.name) } }.toSet()
    }

}

/**
 * The plugin rules of [DebugAdapterPluginHost], outside the object so that checking them does not build its pooled host
 * (which needs the main Looper).
 * zh-CN: [DebugAdapterPluginHost] 的插件规则, 放在对象之外, 检查时不会构造其池化宿主 (需要主线程 Looper).
 */
object DebugAdapterPluginRules {

    fun validate(info: PluginInfo): PluginInfo = info.also {
        require(it.id == DebugAdapterIds.PLUGIN_ID) { "Unexpected debug adapter plugin id: ${it.id}" }
        require(it.engine == DebugAdapterIds.ENGINE) { "Unexpected debug adapter engine: ${it.engine}" }
        require(it.variant == DebugAdapterIds.VARIANT_DEFAULT) { "Unexpected debug adapter variant: ${it.variant}" }
        val capabilities = requireNotNull(it.capabilities) { "the debug adapter capabilities are missing" }
        val version = contractVersionOf(capabilities)
        require(C.supportsContractVersion(version)) { "${C.ERROR_UNSUPPORTED_CONTRACT}: unsupported debug adapter contract version $version" }
        val requiredHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        require(requiredHostVersion >= DebugAdapterIds.REQUIRED_HOST_VERSION_CODE) { "the debug adapter required host version is missing or invalid" }
    }

    fun contractVersionOf(capabilities: Bundle): Int =
        PluginCapabilityResolver.coerceLong(@Suppress("DEPRECATION") capabilities.get(DebugAdapterCapabilityKeys.CONTRACT_VERSION))?.toInt() ?: 0

}

/**
 * The boundary of [DebugAdapterPluginHost.openServer]: a session the plugin opens after the caller was cancelled (the
 * listener switch went off meanwhile) is closed and its dedicated binding released instead of leaking.
 * zh-CN: [DebugAdapterPluginHost.openServer] 的边界: 调用方被取消 (期间关掉了监听开关) 之后插件才打开的会话, 会被关闭并释放专用绑定,
 * 不会泄漏.
 */
internal suspend fun openingDebugAdapter(
    open: suspend CoroutineScope.() -> AidlPluginHost.LeasedCall<IDebugAdapterSession>,
): AidlPluginHost.LeasedCall<IDebugAdapterSession> = AidlPluginHost.withContextAbandoningLate(Dispatchers.IO, ::abandonDebugAdapter, open)

internal fun abandonDebugAdapter(late: AidlPluginHost.LeasedCall<IDebugAdapterSession>) {
    try {
        runCatching { late.value.close() }
    } finally {
        late.bindingLease.close()
    }
}
