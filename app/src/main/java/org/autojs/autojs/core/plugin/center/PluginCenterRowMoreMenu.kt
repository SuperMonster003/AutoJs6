package org.autojs.autojs.core.plugin.center

import androidx.annotation.IdRes
import org.autojs.autojs6.R

/**
 * The "More" menu of a Plugin Center row (plugin-center P8.4, D17, T25): Settings (an installed plugin with a settings
 * page), Details (every row), Uninstall (an installed plugin), in this order. A plugin that is not installed still shows
 * "More" with Details only, so every row has the same two cells (appendix A Q49 A).
 *
 * zh-CN: 插件中心列表行的 "更多" 菜单 (plugin-center P8.4, D17, T25): 设置 (有设置页的已安装插件), 详情 (每一行), 卸载 (已安装插件), 按此顺序.
 * 未安装的插件仍显示 "更多", 菜单只有 "详情", 因此每一行都是同样的两格 (附录 A Q49 A).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object PluginCenterRowMoreMenu {

    enum class Entry(@IdRes val menuItemId: Int) {
        SETTINGS(R.id.action_plugin_center_item_settings),
        DETAILS(R.id.action_plugin_center_item_details),
        UNINSTALL(R.id.action_plugin_center_item_uninstall),
    }

    fun entriesOf(item: PluginCenterItem): List<Entry> = buildList {
        if (item.isInstalled && item.settings != null) add(Entry.SETTINGS)
        add(Entry.DETAILS)
        if (item.isInstalled) add(Entry.UNINSTALL)
    }

    /** Runs the row callback of [entry] for [item]. zh-CN: 为 [item] 执行 [entry] 对应的行回调. */
    fun dispatch(entry: Entry, item: PluginCenterItem, listener: PluginCenterItemAdapter.Listener) = when (entry) {
        Entry.SETTINGS -> listener.onSettings(item)
        Entry.DETAILS -> listener.onDetails(item)
        Entry.UNINSTALL -> listener.onUninstall(item)
    }
}
