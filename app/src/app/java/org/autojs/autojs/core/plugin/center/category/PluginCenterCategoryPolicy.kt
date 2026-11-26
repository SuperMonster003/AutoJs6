package org.autojs.autojs.core.plugin.center.category

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginVariantDisplayMode
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import java.util.EnumMap

/**
 * One chip of the category row. [category] null is "All"; [count] null hides the number (the list has no rows yet).
 *
 * zh-CN: 分类标签行中的一个标签. [category] 为 null 表示 "全部"; [count] 为 null 时不显示数量 (列表尚无条目).
 */
data class PluginCenterCategoryChip(
    val category: PluginInstallWizardCategory?,
    val count: Int?,
    val isSelected: Boolean,
)

/**
 * The category chips above the Plugin Center list (plugin-center roadmap D6, T14): "All" plus every category that has
 * rows, in the order of [PluginInstallWizardCategory] (the catalog order, "Others" last), each with the number of rows
 * that passed the current search and filter. The row never hard-codes the categories, so a category added to the
 * catalog (such as "Hardware") shows up by itself.
 *
 * zh-CN: 插件中心列表上方的分类标签 (plugin-center roadmap D6, T14): "全部" 加上每个有条目的分类, 按
 * [PluginInstallWizardCategory] 的顺序 (目录顺序, "其他" 在最后) 排列, 各自带有通过当前搜索与筛选的条目数.
 * 标签行不写死分类, 目录新增的分类 (例如 "硬件") 会自动出现.
 */
object PluginCenterCategoryPolicy {

    /**
     * Pages that show the row: the plugin list of the home page and of Plugin Center, and the official library.
     * The third-party library is "Others" only, the additional variants page lists variants of the featured plugins.
     *
     * zh-CN: 显示标签行的页面: 主页与插件中心的插件列表, 以及官方库. 第三方库只有 "其他", 附加变体页面列出的是精选插件的变体.
     */
    fun isShownFor(sourceScope: PluginIndexSource?, variantDisplayMode: PluginVariantDisplayMode): Boolean =
        variantDisplayMode == PluginVariantDisplayMode.STANDARD && sourceScope != PluginIndexSource.THIRD_PARTY

    /**
     * Chips for [items], the rows that passed the search and the filter. A category without rows is left out unless it
     * is [selected], so a search that empties the chosen category still shows it (with 0) and lets the user leave it.
     * [hasRows] false (nothing to list yet) leaves the numbers out.
     *
     * zh-CN: 为 [items] (通过搜索与筛选的条目) 生成标签. 没有条目的分类不显示, 除非它是 [selected],
     * 这样搜索清空了所选分类时它仍会显示 (数量为 0), 用户可以离开它. [hasRows] 为 false (尚无可列出的条目) 时不显示数量.
     */
    fun chips(
        items: List<PluginCenterItem>,
        selected: PluginInstallWizardCategory?,
        hasRows: Boolean,
        categoryOf: (PluginCenterItem) -> PluginInstallWizardCategory = PluginCenterCategoryResolver::categoryOf,
    ): List<PluginCenterCategoryChip> {
        val counts = EnumMap<PluginInstallWizardCategory, Int>(PluginInstallWizardCategory::class.java)
        items.forEach { item ->
            val category = categoryOf(item)
            counts[category] = (counts[category] ?: 0) + 1
        }
        val chips = ArrayList<PluginCenterCategoryChip>(counts.size + 2)
        chips += PluginCenterCategoryChip(null, items.size.takeIf { hasRows }, selected == null)
        PluginInstallWizardCategory.entries.forEach { category ->
            val count = counts[category] ?: 0
            if (count > 0 || category == selected) {
                chips += PluginCenterCategoryChip(category, count.takeIf { hasRows }, category == selected)
            }
        }
        return chips
    }

    /**
     * Rows of [selected] (all rows when null). A row the action position policy retains stays, as it does for the
     * search and the filter, until the user picks a category again.
     *
     * zh-CN: [selected] 分类的条目 (为 null 时为全部条目). 操作位置策略保留的条目与搜索, 筛选时一样保持可见, 直到用户再次选择分类.
     */
    fun filter(
        items: List<PluginCenterItem>,
        selected: PluginInstallWizardCategory?,
        isRetained: (String) -> Boolean,
        categoryOf: (PluginCenterItem) -> PluginInstallWizardCategory = PluginCenterCategoryResolver::categoryOf,
    ): List<PluginCenterItem> = when (selected) {
        null -> items
        else -> items.filter { item -> isRetained(item.packageName) || categoryOf(item) == selected }
    }

}
