package org.autojs.autojs.core.plugin.center.selection

import org.autojs.autojs.core.plugin.center.PluginCenterItem

/**
 * The plugins selected on a Plugin Center list (plugin-center P25, roadmap section 10), by package name in the order they
 * were selected. A long press on a cell starts the selection, a tap then toggles a cell, and the selection ends when the
 * last plugin is deselected, on "Exit" or Back, or after a batch action. A list rendered again keeps the plugins that are
 * still in it, with their new items (a category, a filter or a refresh), and drops the others.
 * zh-CN: 插件中心列表上已选择的插件 (plugin-center P25, 路线图第 10 节), 按包名, 依选择顺序. 长按单元格开始选择, 之后点按切换单元格,
 * 取消最后一个, 点 "退出" 或返回键, 或执行批量操作后结束选择. 列表重新渲染时 (分类, 过滤或刷新) 保留仍在列表中的插件并换成新条目, 其余移除.
 */
internal class PluginCenterSelection {

    private val selected = LinkedHashMap<String, PluginCenterItem>()

    /** Called after every change. zh-CN: 每次变化后调用. */
    var onChanged: (() -> Unit)? = null

    val isActive: Boolean get() = selected.isNotEmpty()

    val count: Int get() = selected.size

    /** The selected plugins, in the order they were selected. zh-CN: 已选择的插件, 依选择顺序. */
    val items: List<PluginCenterItem> get() = selected.values.toList()

    /** The package names of the selected plugins, in the order they were selected. zh-CN: 已选插件的包名, 依选择顺序. */
    val packageNames: List<String> get() = selected.keys.toList()

    fun isSelected(packageName: String): Boolean = packageName in selected

    /**
     * Selects again, in their order, the plugins of [packageNames] that are in [items] (the page was recreated, T122);
     * returns whether any plugin is selected afterwards.
     * zh-CN: 按顺序重新选中 [packageNames] 中仍在 [items] 里的插件 (页面已重建, T122); 返回之后是否有插件被选中.
     */
    fun restore(packageNames: List<String>, items: List<PluginCenterItem>): Boolean {
        val current = items.associateBy { it.packageName }
        val restored = LinkedHashMap<String, PluginCenterItem>()
        packageNames.forEach { name -> current[name]?.let { restored[name] = it } }
        if (restored.keys.toList() != selected.keys.toList() || restored.values.toList() != selected.values.toList()) {
            selected.clear()
            selected.putAll(restored)
            notifyChanged()
        }
        return selected.isNotEmpty()
    }

    /** Starts the selection with [item] (a long press); when it is already active, selects [item]. zh-CN: 以 [item] 开始选择 (长按); 已在选择中时选中 [item]. */
    fun enter(item: PluginCenterItem) {
        if (selected.containsKey(item.packageName)) return
        selected[item.packageName] = item
        notifyChanged()
    }

    fun toggle(item: PluginCenterItem) {
        if (selected.remove(item.packageName) == null) selected[item.packageName] = item
        notifyChanged()
    }

    /** Selects every plugin of [items] that is not selected yet. zh-CN: 选中 [items] 中尚未选中的全部插件. */
    fun selectAll(items: List<PluginCenterItem>) {
        var changed = false
        items.forEach { item ->
            if (!selected.containsKey(item.packageName)) {
                selected[item.packageName] = item
                changed = true
            }
        }
        if (changed) notifyChanged()
    }

    /** Whether every plugin of [items] is selected. zh-CN: [items] 中的插件是否全部已选中. */
    fun containsAll(items: List<PluginCenterItem>): Boolean = items.isNotEmpty() && items.all { it.packageName in selected }

    fun clear() {
        if (selected.isEmpty()) return
        selected.clear()
        notifyChanged()
    }

    /**
     * Keeps the selected plugins that are in [items], as the items there, and drops the others; returns whether anything
     * was dropped.
     * zh-CN: 保留 [items] 中仍有的已选插件 (换成其中的条目), 移除其余的; 返回是否有插件被移除.
     */
    fun retain(items: List<PluginCenterItem>): Boolean {
        if (selected.isEmpty()) return false
        val current = items.associateBy { it.packageName }
        val before = selected.size
        val iterator = selected.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val item = current[entry.key]
            if (item == null) iterator.remove() else entry.setValue(item)
        }
        val dropped = selected.size != before
        if (dropped) notifyChanged()
        return dropped
    }

    private fun notifyChanged() {
        onChanged?.invoke()
    }
}
