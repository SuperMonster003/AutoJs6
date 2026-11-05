package org.autojs.autojs.core.pref

import java.io.IOException

/**
 * The extension point for the settings of an official plugin in a settings archive (docs/settings/ROADMAP.md D3,
 * P13.1): the plugin [packageName] exports its settings as one JSON document ([exportSettings]), which the archive holds
 * as `plugins/<packageName>/settings.json` and lists in the manifest's `plugins`, and takes such a document back
 * ([importSettings]). The second phase implements it over the plugin's ContentProvider
 * (`core.pref.plugin.ContentProviderPluginSettingsProvider`: `call` with `exportSettings` / `importSettings`,
 * docs/dev/plugin-settings-transfer-protocol-v1.md, T25); [SettingsRegistry.pluginSettingsProviders] discovers one per
 * plugin that takes part right now (D26), and an import counts the directory of any other plugin as `TARGET_MISSING`.
 * Both calls may block on another process: callers run them off the main thread.
 *
 * zh-CN: 设置归档中官方插件设置的扩展点 (ROADMAP D3, P13.1): 插件 [packageName] 把自己的设置导出为一个 JSON 文档
 * ([exportSettings]), 归档以 `plugins/<包名>/settings.json` 保存并在 manifest 的 `plugins` 中列出, 导入时再交还给插件
 * ([importSettings]). 第二期经插件的 ContentProvider 实现 (`core.pref.plugin.ContentProviderPluginSettingsProvider`: `call` 的
 * `exportSettings` / `importSettings`, docs/dev/plugin-settings-transfer-protocol-v1.md, T25); [SettingsRegistry.pluginSettingsProviders]
 * 为当前参与的每个插件发现一个提供方 (D26), 导入时其他插件的目录计为 `TARGET_MISSING`. 两个调用都可能阻塞于其他进程,
 * 调用方在主线程之外调用.
 */
interface PluginSettingsProvider {

    /** The package name of the plugin. zh-CN: 插件的包名. */
    val packageName: String

    /** The name the wizards show (the application label, T26). zh-CN: 向导显示的名称 (应用 label, T26). */
    val label: String
        get() = packageName

    /**
     * The settings of the plugin for a user export: the JSON document (P13.2) and the number of entries it holds, shown
     * by the wizards; throws [IOException] when the plugin cannot be reached or refuses.
     * zh-CN: 用户导出所用的插件设置: JSON 文档 (P13.2) 与其中的条目数 (向导显示); 无法连接插件或插件拒绝时抛 [IOException].
     */
    @Throws(IOException::class)
    fun exportSettings(): Exported

    /**
     * [exportSettings] for [purpose], `export` (a user export) or `backup` (an automatic backup, T23); the plugin
     * returns the same document for both.
     * zh-CN: 以 [purpose] 导出: `export` (用户导出) 或 `backup` (自动备份, T23); 插件对两者返回同样的文档.
     */
    @Throws(IOException::class)
    fun exportSettings(purpose: String): Exported = exportSettings()

    /**
     * Hands [text], a document [exportSettings] gave on this or another device, to the plugin and returns what it did;
     * throws [IOException] when the plugin cannot be reached or refuses the document as a whole.
     * zh-CN: 把 [text] (本机或其他设备上 [exportSettings] 给出的文档) 交给插件并返回其处理结果; 无法连接插件或插件整体拒绝该文档时抛
     * [IOException].
     */
    @Throws(IOException::class)
    fun importSettings(text: String): Imported

    /**
     * [importSettings] for [purpose], `import` (a document of an archive) or `undo` ("Undo last import" hands back the
     * backup taken on this device just before that import, so the plugin may take entries it refuses from an archive;
     * appendix C Q70).
     * zh-CN: 以 [purpose] 导入: `import` (归档中的文档) 或 `undo` ("撤销上次导入" 交还本机在那次导入前的备份, 插件可以接受从归档导入时
     * 拒绝的条目; 附录 C Q70).
     */
    @Throws(IOException::class)
    fun importSettings(text: String, purpose: String): Imported = importSettings(text)

    /**
     * An exported document and its number of entries; [sensitive] when it holds secrets, which the archive seals (D25,
     * T24).
     * zh-CN: 导出的文档及其条目数; 含密钥时 [sensitive] 为 true, 归档对其封信封 (D25, T24).
     */
    data class Exported @JvmOverloads constructor(val text: String, val entries: Int, val sensitive: Boolean = false)

    /**
     * What an import did: [written] entries taken, [skipped] entries left as they were (unknown, invalid, of a newer
     * format; D9 for plugins); [restartNeeded] when some settings apply only after the plugin restarts, which the
     * result page mentions (D32).
     * zh-CN: 导入的结果: [written] 为写入的条目数, [skipped] 为保持原样的条目数 (未知, 无效, 更新格式; 即插件侧的 D9); 部分设置
     * 需插件重启后生效时 [restartNeeded] 为 true, 结果页予以提示 (D32).
     */
    data class Imported @JvmOverloads constructor(val written: Int, val skipped: Int, val restartNeeded: Boolean = false)

    /**
     * Where [SettingsRegistry] gets the providers: discovered on each call, so that the list follows installs and the
     * plugin center; JVM tests install their own ([SettingsRegistry.installPluginSettingsProviders]).
     * zh-CN: [SettingsRegistry] 获取提供方的来源: 每次调用时发现, 以跟随安装与插件中心的变化; JVM 测试登记自己的来源
     * ([SettingsRegistry.installPluginSettingsProviders]).
     */
    interface Source {

        /** The providers of the plugins that take part right now. zh-CN: 当前参与的插件的提供方. */
        fun providers(): List<PluginSettingsProvider>

        /** The provider of the plugin [packageName], or null. zh-CN: 插件 [packageName] 的提供方, 没有时为 null. */
        fun provider(packageName: String): PluginSettingsProvider? = providers().firstOrNull { it.packageName == packageName }
    }
}
