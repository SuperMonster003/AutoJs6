package org.autojs.autojs.core.plugin.center

import androidx.annotation.IdRes
import org.autojs.autojs6.R

/**
 * The "More" menu of a Plugin Center row (plugin-center P8.4, D17, T25): Settings (an installed plugin with a settings
 * page), Update (an installed plugin with an update; appendix A Q92, T49), Details (every row), Uninstall (an installed
 * plugin), in this order. A plugin that is not installed still shows "More" with Details only, so every row has the same
 * two cells (appendix A Q49 A). The row names the update item as its "Update" button ([PluginCenterRowUpdateEntries]).
 * A narrow cell has no main action cell ([PluginCenterRowCompaction]); its action is the first item: "Enabled" with a
 * check mark for an installed plugin (a tap toggles it as the switch does), "Install" for one that is not installed
 * (named after the state of the download button it stands for).
 *
 * zh-CN: 插件中心列表行的 "更多" 菜单 (plugin-center P8.4, D17, T25): 设置 (有设置页的已安装插件), 更新 (有更新的已安装插件; 附录 A Q92, T49),
 * 详情 (每一行), 卸载 (已安装插件), 按此顺序. 未安装的插件仍显示 "更多", 菜单只有 "详情", 因此每一行都是同样的两格 (附录 A Q49 A).
 * 更新项的文字由行按其 "更新" 按钮设置 ([PluginCenterRowUpdateEntries]). 窄单元格没有主操作格 ([PluginCenterRowCompaction]), 其操作成为第一项:
 * 已安装插件为带勾选标记的 "已启用" (点按与开关一样切换), 未安装插件为 "安装" (文字按其代替的下载按钮的状态).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object PluginCenterRowMoreMenu {

    enum class Entry(@IdRes val menuItemId: Int) {
        ENABLE(R.id.action_plugin_center_item_enable),
        INSTALL(R.id.action_plugin_center_item_install),
        SETTINGS(R.id.action_plugin_center_item_settings),
        UPDATE(R.id.action_plugin_center_item_update),
        DETAILS(R.id.action_plugin_center_item_details),
        UNINSTALL(R.id.action_plugin_center_item_uninstall),
    }

    /**
     * The items for [item]; [narrow] adds the action of the main action cell first.
     * zh-CN: [item] 的菜单项; [narrow] 时把主操作格的操作放在第一项.
     */
    fun entriesOf(item: PluginCenterItem, narrow: Boolean = false): List<Entry> = buildList {
        if (narrow) add(if (item.isInstalled) Entry.ENABLE else Entry.INSTALL)
        if (item.isInstalled && item.settings != null) add(Entry.SETTINGS)
        if (PluginCenterRowUpdateEntries.applies(item)) add(Entry.UPDATE)
        add(Entry.DETAILS)
        if (item.isInstalled) add(Entry.UNINSTALL)
    }

    /**
     * Runs the row callback of [entry] for [item]; [toggleEnable] toggles the switch of the row, which then calls
     * [PluginCenterItemAdapter.Listener.onToggleEnable] as a tap on it does.
     * zh-CN: 为 [item] 执行 [entry] 对应的行回调; [toggleEnable] 切换行内开关, 随后与点按开关一样调用 [PluginCenterItemAdapter.Listener.onToggleEnable].
     */
    fun dispatch(entry: Entry, item: PluginCenterItem, listener: PluginCenterItemAdapter.Listener, toggleEnable: () -> Unit) = when (entry) {
        Entry.ENABLE -> toggleEnable()
        Entry.INSTALL -> listener.onInstall(item)
        Entry.SETTINGS -> listener.onSettings(item)
        Entry.UPDATE -> listener.onUpdate(item)
        Entry.DETAILS -> listener.onDetails(item)
        Entry.UNINSTALL -> listener.onUninstall(item)
    }
}
