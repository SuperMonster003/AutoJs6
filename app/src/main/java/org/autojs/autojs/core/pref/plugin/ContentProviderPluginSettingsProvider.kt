package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * [PluginSettingsProvider] over the plugin's own ContentProvider (docs/settings/ROADMAP.md T25): the discovered
 * [plugin] called through [client]. [exportSettings] without a purpose is a user export (`export`, T23), [importSettings]
 * without one an import of an archive (`import`, appendix C Q70); failures are [PluginSettingsTransferIOException]s with
 * their code.
 *
 * zh-CN: 基于插件自身 ContentProvider 的 [PluginSettingsProvider] (ROADMAP T25): 经 [client] 调用已发现的 [plugin]. 不带用途的
 * [exportSettings] 视为用户导出 (`export`, T23), 不带用途的 [importSettings] 视为导入归档 (`import`, 附录 C Q70); 失败时抛带错误码的
 * [PluginSettingsTransferIOException].
 */
class ContentProviderPluginSettingsProvider(
    val plugin: PluginSettingsDiscovery.Plugin,
    private val client: PluginSettingsTransferClient,
) : PluginSettingsProvider {

    override val packageName: String
        get() = plugin.packageName

    override val label: String
        get() = plugin.label

    override fun exportSettings(): PluginSettingsProvider.Exported = exportSettings(Contract.PURPOSE_EXPORT)

    override fun exportSettings(purpose: String): PluginSettingsProvider.Exported =
        client.exportSettings(packageName, purpose, plugin.protocolVersion).let {
            PluginSettingsProvider.Exported(it.payload, it.entries, it.sensitive)
        }

    override fun importSettings(text: String): PluginSettingsProvider.Imported = importSettings(text, Contract.PURPOSE_IMPORT)

    override fun importSettings(text: String, purpose: String): PluginSettingsProvider.Imported =
        client.importSettings(packageName, text, plugin.protocolVersion, purpose).let {
            PluginSettingsProvider.Imported(it.written, it.skipped, it.restartNeeded)
        }

    override fun toString() = "ContentProviderPluginSettingsProvider(${plugin.packageName})"

    /**
     * The providers of the app: one per plugin [PluginSettingsDiscovery] lists right now, the default source of
     * [org.autojs.autojs.core.pref.SettingsRegistry.pluginSettingsProviders]. Without an application context (JVM tests)
     * there are none.
     * zh-CN: 应用的提供方: 为 [PluginSettingsDiscovery] 当前列出的每个插件给出一个, 是
     * [org.autojs.autojs.core.pref.SettingsRegistry.pluginSettingsProviders] 的默认来源. 没有应用 Context 时 (JVM 测试) 为空.
     */
    object AndroidSource : PluginSettingsProvider.Source {

        override fun providers(): List<PluginSettingsProvider> {
            val context = runCatching { GlobalAppContext.get() }.getOrNull() ?: return emptyList()
            val client = PluginSettingsTransferClient.of(context)
            return PluginSettingsDiscovery.of(context).plugins().map { ContentProviderPluginSettingsProvider(it, client) }
        }

        override fun provider(packageName: String): PluginSettingsProvider? {
            val context = runCatching { GlobalAppContext.get() }.getOrNull() ?: return null
            val plugin = PluginSettingsDiscovery.of(context).plugin(packageName) ?: return null
            return ContentProviderPluginSettingsProvider(plugin, PluginSettingsTransferClient.of(context))
        }
    }
}
