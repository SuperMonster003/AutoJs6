package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.ui.settings.transfer.SettingsPluginChoice
import org.autojs.autojs.ui.settings.transfer.SettingsPluginSelection

/**
 * Which plugin settings an unattended import takes (docs/companion/ROADMAP.md appendix C Q38 B, T34): without a
 * request the plugins the import wizard ticks, plus the sealed ones the password of the apply opened; with a request
 * (the `plugins` extra, contract section 5.2) the requested plugins that can be ticked, and nothing else, an empty
 * request none at all. Requested plugins the archive does not have, or has locked, are [PluginSelection.ignored].
 * Pure JVM (R9).
 *
 * zh-CN: 无人值守导入选择哪些插件设置 (ROADMAP 附录 C Q38 B, T34): 没有请求时取导入向导默认勾选的插件, 另加本次应用的口令打开的加密插件; 有请求时
 * (`plugins` extra, 契约第 5.2 节) 只取请求中可以勾选的插件, 空请求一个都不取. 请求中归档没有或已锁定的插件列在 [PluginSelection.ignored]. 纯 JVM (R9).
 */
object CompanionUnattendedSelection {

    /**
     * The plugins whose settings are imported, in row order, and the requested package names left out of them.
     * zh-CN: 要导入设置的插件 (按行顺序), 以及请求中未被选上的包名.
     */
    data class PluginSelection(val selected: List<String>, val ignored: List<String>)

    /**
     * The plugin settings to import from [choices] (the rows of the import wizard): [requested] null takes the
     * default ticks, plus the sealed rows that can be ticked when [withPassword]; a list takes those of its plugins
     * that can be ticked (sealed ones only when the password or the key of this device opened them).
     * zh-CN: 从 [choices] (导入向导的行) 中选出要导入的插件设置: [requested] 为 null 时取默认勾选, [withPassword] 时另加可勾选的加密行;
     * 为列表时取其中可勾选的插件 (加密插件只有在口令或本设备密钥打开时才可勾选).
     */
    @JvmStatic
    fun plugins(requested: List<String>?, choices: List<SettingsPluginChoice>, withPassword: Boolean): PluginSelection {
        if (requested == null) {
            val ticked = SettingsPluginSelection.importSelection(choices) +
                if (withPassword) choices.filter { it.isSelectable && it.sensitive }.map { it.packageName } else emptyList()
            return PluginSelection(SettingsPluginSelection.normalize(ticked, choices), emptyList())
        }
        val selected = SettingsPluginSelection.normalize(requested, choices)
        return PluginSelection(selected, requested.distinct().filter { it !in selected })
    }
}
