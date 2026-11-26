package org.autojs.autojs.core.plugin.explorer

import org.autojs.autojs.core.plugin.xlsx.XlsxOdsSupport
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxIds

/**
 * File manager rule for the official 3-Tally Sheet plugin (plugin roadmap P3.5). Its overflow tools (convert to xlsx,
 * convert to csv, split sheets, csv recode) match one table file through the catalog like any action, by extension;
 * its selection toolbar action (merge the selection) matches only when every selected item is a table file of the same
 * directory (the generic matcher, [ExplorerActionCatalogPolicy.matches]). The catalog has no minimum target count, so
 * the host adds one as for 3-Paper PDF ([ExplorerPdfActionPolicy]): a multi-target selection toolbar action of this
 * package needs at least [MIN_SELECTION_TARGETS] targets, since a merge of one file would only copy it. An ods target is
 * offered the tools of this package only while the plugin serves ods (plugin roadmap P12.3, [XlsxOdsSupport]): a catalog
 * that lists ods before the plugin reads it would fail every launch.
 *
 * zh-CN: 官方 3-Tally Sheet 插件的文件管理器规则 (插件路线图 P3.5). 它的溢出工具 (转换为 xlsx, 转换为 csv, 拆分 sheet, CSV 转码) 与其他动作一样经目录
 * 按扩展名匹配单个表格文件; 它的选择栏动作 (合并所选) 只在所选的每一项都是同一目录下的表格文件时匹配 (通用匹配器, [ExplorerActionCatalogPolicy.matches]).
 * 目录没有最少目标数, 所以与 3-Paper PDF ([ExplorerPdfActionPolicy]) 一样由宿主补上: 本包的多目标选择栏动作至少需要 [MIN_SELECTION_TARGETS] 个目标,
 * 因为 "合并" 单个文件只是复制它. 只有插件支持 ods 时才对 ods 目标提供本包的工具 (插件路线图 P12.3, [XlsxOdsSupport]): 插件还不能读取 ods 时目录却列出 ods,
 * 每次启动都会失败.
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

    /**
     * [allows] for [targets], where an ods target also needs [odsDeclared] (whether the official plugin serves ods now).
     * zh-CN: 针对 [targets] 的 [allows], 其中 ods 目标还要求 [odsDeclared] (官方插件当前是否支持 ods).
     */
    fun allows(packageName: String, descriptor: ExplorerActionDescriptor, targets: List<ExplorerActionTarget>, odsDeclared: Boolean): Boolean =
        allows(packageName, descriptor, targets.size) &&
            (packageName != XlsxIds.DEFAULT_PACKAGE_NAME || odsDeclared || targets.none(::isOds))

    /** Whether [target] is an ods file (by extension or MIME type). zh-CN: [target] 是否是 ods 文件 (按扩展名或 MIME 类型). */
    fun isOds(target: ExplorerActionTarget): Boolean =
        target.kind == ExplorerActionValues.TARGET_FILE &&
            (target.extension.equals(XlsxContract.FORMAT_ODS, ignoreCase = true) || target.mimeType.equals(XlsxOdsSupport.MIME_ODS, ignoreCase = true))

    private fun isSelectionAction(packageName: String, descriptor: ExplorerActionDescriptor): Boolean =
        packageName == XlsxIds.DEFAULT_PACKAGE_NAME &&
            descriptor.placement == ExplorerActionValues.PLACEMENT_SELECTION_TOOLBAR &&
            descriptor.cardinality == ExplorerActionValues.CARDINALITY_MULTIPLE
}
