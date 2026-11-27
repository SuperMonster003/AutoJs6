package org.autojs.autojs.core.plugin.center.update

import org.autojs.autojs.core.plugin.center.PluginAbiChoicePolicy

/**
 * What the "Update all" checklist has ticked (plugin-center P5.3, D8, D15, T15): it opens with [PluginUpdatableSet.Entry.isSelectedByDefault]
 * (every update that fits the device, the plugins that are switched off included) and lists the updates that may not fit
 * in a group of their own, not ticked. A pure model, so the dialog only draws it.
 *
 * zh-CN: "全部更新" 清单勾选了什么 (plugin-center P5.3, D8, D15, T15): 打开时按 [PluginUpdatableSet.Entry.isSelectedByDefault] 勾选 (所有适用本机的更新,
 * 包括已关闭的插件), 可能不适用的更新单独成组列出, 不勾选. 纯模型, 对话框只负责绘制.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class PluginUpdateAllSelection(
    val entries: List<PluginUpdatableSet.Entry>,
    // The plugins selected on the list (the batch "Update", plugin-center P25): only they are ticked, still as far as
    // [PluginUpdatableSet.Entry.isSelectedByDefault] allows. zh-CN: 列表上选中的插件 (批量 "更新", plugin-center P25): 只勾选它们,
    // 仍以 [PluginUpdatableSet.Entry.isSelectedByDefault] 为限.
    preselected: Set<String>? = null,
) {

    private val selected = entries
        .filter { it.isSelectedByDefault && (preselected == null || it.packageName in preselected) }
        .mapTo(LinkedHashSet()) { it.packageName }

    /** Updates that fit the device, in the order of [entries]. zh-CN: 适用本机的更新, 顺序同 [entries]. */
    val fitting: List<PluginUpdatableSet.Entry> = entries.filterNot { it.isIncompatible }

    /** Updates that may not fit the device, shown in their own group. zh-CN: 可能不适用本机的更新, 单独成组显示. */
    val incompatible: List<PluginUpdatableSet.Entry> = entries.filter { it.isIncompatible }

    /**
     * Updates whose remembered ABI has no package in the new version, so the automatic one is installed this time
     * (feedback-680 P31.7, Q176, Q179 = C), in the order the checklist shows them (the fitting ones, then the group that may
     * not fit). The summary at the top of the dialog lists them, ticked or not; empty hides it.
     *
     * zh-CN: 记住的 ABI 在新版本中没有安装包, 本次安装自动挑选的包的更新 (feedback-680 P31.7, Q176, Q179 = C), 顺序同清单的显示顺序 (先是适用的,
     * 再是可能不适用的组). 对话框顶部的汇总列出它们, 不论是否勾选; 为空时不显示汇总.
     */
    val abiFallbacks: List<PluginUpdatableSet.Entry> = (fitting + incompatible).filter { PluginAbiChoicePolicy.updateFallbackOf(it.item) != null }

    fun isSelected(packageName: String): Boolean = packageName in selected

    /** Ticks or unticks [packageName]; returns whether it is ticked now. zh-CN: 勾选或取消勾选 [packageName]; 返回现在是否勾选. */
    fun toggle(packageName: String): Boolean {
        if (entries.none { it.packageName == packageName }) return false
        return if (selected.remove(packageName)) false else selected.add(packageName)
    }

    /** The ticked entries in the order of [entries], which is the order of the run. zh-CN: 勾选的条目, 顺序同 [entries], 即运行顺序. */
    val selectedEntries: List<PluginUpdatableSet.Entry> get() = entries.filter { it.packageName in selected }

    val summary: PluginUpdatableSet.Summary get() = PluginUpdatableSet.Summary.of(selectedEntries)

    /** A ticked plugin is switched off, so the note that it stays off applies (D15). zh-CN: 有已关闭的插件被勾选, 适用 "保持关闭" 的说明 (D15). */
    val hasSwitchedOffSelected: Boolean get() = selectedEntries.any { it.isDisabled }

    /** Ticked plugins of the group that may not fit, for the subtitle of its collapsed header. zh-CN: 可能不适用的组中被勾选的插件数, 用于其折叠标题的副标题. */
    val incompatibleSelectedCount: Int get() = incompatible.count { it.packageName in selected }
}
