package org.autojs.autojs.core.pref.plugin

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import org.autojs.autojs.core.plugin.center.PluginAuthorizedState
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * Finds the plugins whose settings go into settings archives (docs/settings/ROADMAP.md D26, T25;
 * docs/dev/plugin-settings-transfer-protocol-v1.md "Discovery"): an installed and enabled application that declares
 * the meta-data `org.autojs.plugin.contract.SETTINGS_TRANSFER`, exports the provider `<packageName>.autojs6.settings`
 * protected by `org.autojs.permission.PLUGIN` from its own package, is admitted ([admits]: official signers only in
 * v1) and enabled in the plugin center. Signer and enable state come from the plugin center's own checks
 * ([PluginTrustManager], [PluginEnableStore] with [PluginDefaultEnabledPolicy]); every check reads [Facts], so JVM tests
 * give their own. Nothing is cached: each call reads the current state.
 *
 * zh-CN: 查找设置进入设置归档的插件 (ROADMAP D26, T25; 协议文档 "Discovery"): 已安装且未被停用的应用, 声明 meta-data
 * `org.autojs.plugin.contract.SETTINGS_TRANSFER`, 由自身包导出受 `org.autojs.permission.PLUGIN` 保护的 provider
 * `<包名>.autojs6.settings`, 通过准入 ([admits]: v1 只认官方签名) 并在插件中心已启用. 签名与启用状态沿用插件中心的判定
 * ([PluginTrustManager], [PluginEnableStore] 与 [PluginDefaultEnabledPolicy]); 每项判定都经 [Facts] 读取, JVM 测试提供自己的
 * 实现. 不做缓存, 每次调用读取当前状态.
 */
class PluginSettingsDiscovery(private val facts: Facts) {

    /** What the discovery reads from the system; Android reads PackageManager and the plugin center. zh-CN: 发现所读取的系统事实. */
    interface Facts {

        /** Packages that declare the plugin service `org.autojs.plugin.INFO`. zh-CN: 声明插件服务 `org.autojs.plugin.INFO` 的包. */
        fun pluginPackages(): Collection<String>

        /** The installed application [packageName], or null. zh-CN: 已安装的应用 [packageName], 未安装时为 null. */
        fun application(packageName: String): Application?

        /** The enabled provider that serves [authority], or null. zh-CN: 提供 [authority] 的已启用 provider, 没有时为 null. */
        fun provider(authority: String): Provider?

        /** The signer classification of the plugin center, or null when it cannot be read. zh-CN: 插件中心的签名分类, 无法读取时为 null. */
        fun authorizedState(packageName: String): PluginAuthorizedState?

        /** Whether the plugin center has the plugin enabled. zh-CN: 插件中心中该插件是否已启用. */
        fun isPluginEnabled(packageName: String, authorizedState: PluginAuthorizedState): Boolean
    }

    /** [protocolVersion] is the meta-data value (null when absent or not an Int). zh-CN: [protocolVersion] 为 meta-data 的值. */
    data class Application(val packageName: String, val label: String, val enabled: Boolean, val protocolVersion: Int?)

    data class Provider(val packageName: String, val exported: Boolean, val readPermission: String?, val writePermission: String?)

    /**
     * A plugin to call: its application [label] and the [protocolVersion] the host speaks with it (the lower of its
     * declaration and [Contract.PROTOCOL_VERSION]).
     * zh-CN: 可调用的插件: 应用 [label] 与宿主与之通信所用的 [protocolVersion] (插件声明与 [Contract.PROTOCOL_VERSION] 中较小者).
     */
    data class Plugin(val packageName: String, val label: String, val protocolVersion: Int)

    /** Why a package is or is not listed, in check order. zh-CN: 包是否被列出的原因, 按判定顺序. */
    enum class Status {
        NOT_INSTALLED,

        /** The application is disabled in the system settings. zh-CN: 应用在系统设置中被停用. */
        APPLICATION_DISABLED,

        /** No meta-data, or no provider of the plugin protected by the plugin permission. zh-CN: 没有 meta-data 或合格的 provider. */
        UNSUPPORTED,

        /** The signer is not admitted ([admits]). zh-CN: 签名未通过准入 ([admits]). */
        NOT_ADMITTED,

        /** Disabled in the plugin center. zh-CN: 在插件中心中未启用. */
        PLUGIN_DISABLED,

        AVAILABLE,
    }

    /** The listed plugins, by package name. zh-CN: 列出的插件, 按包名排序. */
    fun plugins(): List<Plugin> = facts.pluginPackages().toSortedSet().mapNotNull(::plugin)

    /** The plugin [packageName] when it is listed, or null. zh-CN: [packageName] 被列出时的插件, 否则为 null. */
    fun plugin(packageName: String): Plugin? {
        val application = facts.application(packageName) ?: return null
        if (statusOf(application) != Status.AVAILABLE) return null
        val protocolVersion = minOf(application.protocolVersion ?: return null, Contract.PROTOCOL_VERSION)
        return Plugin(packageName, application.label, protocolVersion)
    }

    /** Why [packageName] is listed or not. zh-CN: [packageName] 被列出或未被列出的原因. */
    fun status(packageName: String): Status = facts.application(packageName)?.let(::statusOf) ?: Status.NOT_INSTALLED

    private fun statusOf(application: Application): Status {
        val packageName = application.packageName
        if (!application.enabled) return Status.APPLICATION_DISABLED
        val protocolVersion = application.protocolVersion
        if (protocolVersion == null || protocolVersion < 1) return Status.UNSUPPORTED
        val provider = facts.provider(Contract.authorityOf(packageName))
        // @formatter:off
        val served = provider != null
            && provider.packageName == packageName
            && provider.exported
            && provider.readPermission == Contract.PLUGIN_PERMISSION
            && provider.writePermission == Contract.PLUGIN_PERMISSION
        // @formatter:on
        if (!served) return Status.UNSUPPORTED
        val authorizedState = facts.authorizedState(packageName)
        if (authorizedState == null || !admits(authorizedState)) return Status.NOT_ADMITTED
        // Last: the enable store may switch a plugin off as it reads it. zh-CN: 放在最后: 启用存储读取时可能关闭插件.
        if (!facts.isPluginEnabled(packageName, authorizedState)) return Status.PLUGIN_DISABLED
        return Status.AVAILABLE
    }

    /** The plugin center and PackageManager of the app [context]. zh-CN: 应用 [context] 的插件中心与 PackageManager. */
    class AndroidFacts(private val context: Context) : Facts {

        private val packageManager: PackageManager
            get() = context.packageManager

        override fun pluginPackages(): Collection<String> {
            val intent = Intent(PluginActions.INFO).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentServices(intent, 0)
            }
            return resolved.mapNotNull { it.serviceInfo?.packageName }
        }

        override fun application(packageName: String): Application? {
            val flags = PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS
            val info: ApplicationInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getApplicationInfo(packageName, flags)
                }
            }.getOrNull() ?: return null
            @Suppress("DEPRECATION")
            val protocolVersion = info.metaData?.get(Contract.META_DATA_SETTINGS_TRANSFER) as? Int
            val label = runCatching { packageManager.getApplicationLabel(info).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName
            return Application(packageName, label, isApplicationEnabled(packageName, info), protocolVersion)
        }

        override fun provider(authority: String): Provider? {
            val info = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.resolveContentProvider(authority, PackageManager.ComponentInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.resolveContentProvider(authority, 0)
                }
            }.getOrNull() ?: return null
            return Provider(info.packageName, info.exported, info.readPermission, info.writePermission)
        }

        override fun authorizedState(packageName: String): PluginAuthorizedState? =
            runCatching { PluginTrustManager.resolveTrustInfo(context, packageName).authorizedState }.getOrNull()

        override fun isPluginEnabled(packageName: String, authorizedState: PluginAuthorizedState): Boolean {
            // Official signers are enabled by default whatever the engine; an engine is needed only once other signers
            // are admitted. zh-CN: 官方签名不论引擎都默认启用; 只有放开其他签名后才需要引擎.
            val defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(null, authorizedState)
            return PluginEnableStore.isEnabled(context, packageName, defaultEnabled)
        }

        private fun isApplicationEnabled(packageName: String, info: ApplicationInfo): Boolean =
            when (runCatching { packageManager.getApplicationEnabledSetting(packageName) }.getOrNull()) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
                -> false
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> info.enabled
            }
    }

    companion object {

        /**
         * The one admission decision (D26, appendix C Q44): official signers only in v1. Admitting third-party plugins
         * later changes only this function (and gives [AndroidFacts.isPluginEnabled] the plugin's engine).
         * zh-CN: 唯一的准入判定 (D26, 附录 C Q44): v1 只认官方签名. 以后放开第三方插件只改此函数 (并为 [AndroidFacts.isPluginEnabled]
         * 提供插件的引擎).
         */
        @JvmStatic
        fun admits(authorizedState: PluginAuthorizedState): Boolean = authorizedState == PluginAuthorizedState.OFFICIAL

        /** The discovery of the app [context]. zh-CN: 应用 [context] 的发现. */
        @JvmStatic
        fun of(context: Context) = PluginSettingsDiscovery(AndroidFacts(context))
    }
}
