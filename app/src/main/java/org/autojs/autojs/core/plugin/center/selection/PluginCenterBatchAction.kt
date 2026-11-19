package org.autojs.autojs.core.plugin.center.selection

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs6.R

/**
 * The batch actions of a Plugin Center selection (plugin-center P25, Q212): each acts only on the selected plugins it
 * applies to ([PluginCenterBatchActions.applicable]) and skips the others, plugins already in the target state included.
 * [primary] actions get a button of the toolbar while there is room, the others are in "More", in [group]s.
 * zh-CN: 插件中心多选的批量操作 (plugin-center P25, Q212): 每项只作用于所选插件中适用的那些 ([PluginCenterBatchActions.applicable]), 跳过其余的,
 * 包括已处于目标状态的插件. [primary] 的操作在有空位时占工具栏的按钮, 其余在 "更多" 中, 按 [group] 分组.
 */
internal enum class PluginCenterBatchAction(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val primary: Boolean,
    val group: Int,
) {
    ENABLE(R.string.text_plugin_batch_enable, R.drawable.ic_plugin_batch_enable, true, 0),
    DISABLE(R.string.text_plugin_batch_disable, R.drawable.ic_plugin_batch_disable, true, 0),
    UPDATE(R.string.text_update, R.drawable.ic_plugin_batch_update, true, 1),
    INSTALL(R.string.text_install, R.drawable.ic_plugin_batch_install, true, 1),
    UNINSTALL(R.string.text_uninstall, R.drawable.ic_plugin_batch_uninstall, false, 1),
    SHOW_LAUNCHER_ICON(R.string.text_plugin_batch_show_launcher_icon, R.drawable.ic_plugin_batch_launcher_icon, false, 2),
    HIDE_LAUNCHER_ICON(R.string.text_plugin_batch_hide_launcher_icon, R.drawable.ic_plugin_batch_launcher_icon, false, 2),
    HIDE(R.string.text_plugin_batch_hide, R.drawable.ic_plugin_batch_hide, false, 2),
    AUTO_CHECK_ON(R.string.text_plugin_batch_auto_check_on, R.drawable.ic_plugin_batch_auto_check, false, 3),
    AUTO_CHECK_OFF(R.string.text_plugin_batch_auto_check_off, R.drawable.ic_plugin_batch_auto_check, false, 3),
}

/**
 * What the batch actions need to know about a plugin beyond its item.
 * zh-CN: 批量操作除条目之外需要知道的插件信息.
 */
internal interface PluginCenterBatchFacts {
    /** An update "Update all" would offer for the plugin, its own check switch aside. zh-CN: "全部更新" 会提供的更新, 不论插件自身的检查开关. */
    fun hasUpdate(item: PluginCenterItem): Boolean

    /** A release to install and no download or installation going on. zh-CN: 有可安装的版本, 且没有正在进行的下载或安装. */
    fun canInstall(item: PluginCenterItem): Boolean

    fun hasLauncherEntry(item: PluginCenterItem): Boolean

    fun isLauncherIconShown(item: PluginCenterItem): Boolean

    /** The global switch of the automatic update checks (Plugin Center settings). zh-CN: 自动检查更新的全局开关 (插件中心设置). */
    val isAutoCheckEnabledGlobally: Boolean

    fun isAutoCheckEnabled(item: PluginCenterItem): Boolean
}

internal object PluginCenterBatchActions {

    /** The selected plugins [action] applies to, in the order of [items]. zh-CN: [action] 适用的所选插件, 顺序同 [items]. */
    fun applicable(action: PluginCenterBatchAction, items: List<PluginCenterItem>, facts: PluginCenterBatchFacts): List<PluginCenterItem> =
        items.filter { appliesTo(action, it, facts) }

    fun appliesTo(action: PluginCenterBatchAction, item: PluginCenterItem, facts: PluginCenterBatchFacts): Boolean = when (action) {
        PluginCenterBatchAction.ENABLE -> item.isInstalled && !item.isEnabled
        PluginCenterBatchAction.DISABLE -> item.isInstalled && item.isEnabled
        PluginCenterBatchAction.UPDATE -> item.isInstalled && facts.hasUpdate(item)
        PluginCenterBatchAction.INSTALL -> !item.isInstalled && facts.canInstall(item)
        PluginCenterBatchAction.UNINSTALL -> item.isInstalled
        PluginCenterBatchAction.SHOW_LAUNCHER_ICON -> item.isInstalled && facts.hasLauncherEntry(item) && !facts.isLauncherIconShown(item)
        PluginCenterBatchAction.HIDE_LAUNCHER_ICON -> item.isInstalled && facts.hasLauncherEntry(item) && facts.isLauncherIconShown(item)
        PluginCenterBatchAction.HIDE -> item.isInstalled
        PluginCenterBatchAction.AUTO_CHECK_ON -> item.isInstalled && facts.isAutoCheckEnabledGlobally && !facts.isAutoCheckEnabled(item)
        PluginCenterBatchAction.AUTO_CHECK_OFF -> item.isInstalled && facts.isAutoCheckEnabledGlobally && facts.isAutoCheckEnabled(item)
    }
}
