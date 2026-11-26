package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.util.AndroidUtils

/**
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 *
 * The ABI chosen per plugin in "Choose ABI to download and install" (docs/feedback-680/ROADMAP.md P31.3, Q176, T14), the
 * key family [PluginCenterKeys.ABI_CHOICE] (a setting of `plugin_center`, exported and imported with it): an ABI name or
 * [org.autojs.autojs.core.plugin.center.PluginAbiUtils.ABI_UNIVERSAL]; no value means "Automatic". A value this device
 * cannot use (imported from another device, see [PluginAbiChoicePolicy.validChoice]) reads as "Automatic" and stays
 * stored until the user chooses again.
 *
 * zh-CN: "选择 ABI 下载安装" 中按插件记住的 ABI (docs/feedback-680/ROADMAP.md P31.3, Q176, T14), 键族 [PluginCenterKeys.ABI_CHOICE]
 * (`plugin_center` 的设置, 随之导出与导入): ABI 名或 [org.autojs.autojs.core.plugin.center.PluginAbiUtils.ABI_UNIVERSAL]; 没有值表示 "自动".
 * 本设备用不了的值 (从另一台设备导入, 见 [PluginAbiChoicePolicy.validChoice]) 读作 "自动", 在用户重新选择前仍保留.
 */
object PluginAbiChoiceStore {

    fun get(packageName: String, deviceAbis: List<String> = AndroidUtils.deviceFilteredAbiList): String? {
        if (packageName.isBlank()) return null
        val stored = runCatching { PluginCenterKeys.ABI_CHOICE.key(packageName).storedOrNull() }.getOrNull()
        return PluginAbiChoicePolicy.validChoice(stored, deviceAbis)
    }

    /** Remembers [abi] for [packageName]; null (automatic) clears it. zh-CN: 为 [packageName] 记住 [abi]; null (自动) 时清除. */
    fun set(packageName: String, abi: String?) {
        if (packageName.isBlank()) return
        if (abi == null) {
            clear(packageName)
        } else {
            PluginCenterKeys.ABI_CHOICE.key(packageName).set(abi)
        }
    }

    fun clear(packageName: String) {
        if (packageName.isBlank()) return
        PluginCenterKeys.ABI_CHOICE.key(packageName).remove()
    }
}
