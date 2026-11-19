package org.autojs.autojs.core.plugin.center

/**
 * The selection of a Plugin Center list as its rows see it (plugin-center P25): a long press on a cell starts it, a tap
 * then toggles a cell. A list without a selection (the "Deferred plugins" page, T121) passes none.
 * zh-CN: 行所见的插件中心列表选择 (plugin-center P25): 长按单元格开始选择, 之后点按切换单元格. 没有选择的列表 ("暂缓的插件" 页面, T121) 不传入.
 */
interface PluginCenterRowSelection {

    /** Whether plugins are selected, so a tap toggles a cell. zh-CN: 是否有插件被选中, 此时点按切换单元格. */
    val isActive: Boolean

    fun isSelected(packageName: String): Boolean

    /** A long press on the cell of [item]. zh-CN: 长按 [item] 的单元格. */
    fun onLongPress(item: PluginCenterItem)

    /** A tap on the cell of [item] while [isActive]. zh-CN: [isActive] 时点按 [item] 的单元格. */
    fun onToggle(item: PluginCenterItem)
}
