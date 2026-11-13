package org.autojs.autojs.core.plugin.explorer

import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.xlsx.api.XlsxIds

/**
 * File manager rule for the official 3-Tally Sheet plugin (plugin roadmap P3.5). Its overflow tools (convert to xlsx,
 * convert to csv, split sheets, csv recode) match one table file through the catalog like any action, by extension;
 * its selection toolbar action (merge the selection) matches only when every selected item is a table file of the same
 * directory (the generic matcher, [ExplorerActionCatalogPolicy.matches]). The catalog has no minimum target count, so
 * the host adds one as for 3-Paper PDF ([ExplorerPdfActionPolicy]): a multi-target selection toolbar action of this
 * package needs at least [MIN_SELECTION_TARGETS] targets, since a merge of one file would only copy it.
 *
 * zh-CN: 官方 3-Tally Sheet 插件的文件管理器规则 (插件路线图 P3.5). 它的溢出工具 (转换为 xlsx, 转换为 csv, 拆分 sheet, CSV 转码) 与其他动作一样经目录
 * 按扩展名匹配单个表格文件; 它的选择栏动作 (合并所选) 只在所选的每一项都是同一目录下的表格文件时匹配 (通用匹配器, [ExplorerActionCatalogPolicy.matches]).
 * 目录没有最少目标数, 所以与 3-Paper PDF ([ExplorerPdfActionPolicy]) 一样由宿主补上: 本包的多目标选择栏动作至少需要 [MIN_SELECTION_TARGETS] 个目标,
 * 因为 "合并" 单个文件只是复制它.
 */
internal object ExplorerSheetActionPolicy {

    /** Fewest targets of a multi-target selection toolbar action of the official sheet plugin. zh-CN: 官方表格插件多目标选择栏动作的最少目标数. */
    const val MIN_SELECTION_TARGETS = 2

    /**
     * Whether [descriptor] of [packageName] may be offered for [targetCount] targets that the catalog already matched.
     * zh-CN: 目录已匹配的 [targetCount] 个目标能否提供 [packageName] 的 [descriptor].
     */
    fun allows(packageName: String, descriptor: ExplorerActionDescriptor, targetCount: Int): Boolean =
        !isSelectionAction(packageName, descriptor) || targetCount >= MIN_SELECTION_TARGETS

    private fun isSelectionAction(packageName: String, descriptor: ExplorerActionDescriptor): Boolean =
        packageName == XlsxIds.DEFAULT_PACKAGE_NAME &&
            descriptor.placement == ExplorerActionValues.PLACEMENT_SELECTION_TOOLBAR &&
            descriptor.cardinality == ExplorerActionValues.CARDINALITY_MULTIPLE
}
