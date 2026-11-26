package org.autojs.autojs.core.plugin.explorer

import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.pdf.api.PdfIds

/**
 * File manager rule for the official 3-Paper PDF plugin (plugin roadmap D36, P3.3; protocol "Host Registration And File
 * Manager"). Its overflow tools (split, to images, encrypt, decrypt, extract text) match one PDF through the catalog like
 * any action, and its selection toolbar action (merge the selection) matches only when every selected item is a PDF of
 * the same directory (the generic matcher, [ExplorerActionCatalogPolicy.matches]). The catalog has no minimum target
 * count, so the host adds one: a multi-target selection toolbar action of this package needs at least
 * [MIN_SELECTION_TARGETS] targets, since merging a single file is not offered in the file manager (plugin roadmap
 * appendix D Q80; scripts may still merge one input, protocol "Run operations").
 *
 * zh-CN: 官方 3-Paper PDF 插件的文件管理器规则 (插件路线图 D36, P3.3; 协议 "Host Registration And File Manager" 一节). 它的溢出工具 (拆分, 转图片,
 * 加密, 解密, 提取文本) 与其他动作一样经目录匹配单个 PDF; 它的选择栏动作 (合并所选) 只在所选的每一项都是同一目录下的 PDF 时匹配 (通用匹配器,
 * [ExplorerActionCatalogPolicy.matches]). 目录没有最少目标数, 所以由宿主补上: 本包的多目标选择栏动作至少需要 [MIN_SELECTION_TARGETS] 个目标,
 * 文件管理器不提供 "合并" 单个文件 (插件路线图附录 D Q80; 脚本仍可合并单个输入, 见协议 "Run operations" 一节).
 */
internal object ExplorerPdfActionPolicy {

    /** Fewest targets of a multi-target selection toolbar action of the official PDF plugin. zh-CN: 官方 PDF 插件多目标选择栏动作的最少目标数. */
    const val MIN_SELECTION_TARGETS = 2

    /**
     * Whether [descriptor] of [packageName] may be offered for [targetCount] targets that the catalog already matched.
     * zh-CN: 目录已匹配的 [targetCount] 个目标能否提供 [packageName] 的 [descriptor].
     */
    fun allows(packageName: String, descriptor: ExplorerActionDescriptor, targetCount: Int): Boolean =
        !isSelectionAction(packageName, descriptor) || targetCount >= MIN_SELECTION_TARGETS

    private fun isSelectionAction(packageName: String, descriptor: ExplorerActionDescriptor): Boolean =
        packageName == PdfIds.OFFICIAL_PACKAGE &&
            descriptor.placement == ExplorerActionValues.PLACEMENT_SELECTION_TOOLBAR &&
            descriptor.cardinality == ExplorerActionValues.CARDINALITY_MULTIPLE
}
