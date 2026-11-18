package org.autojs.autojs.core.plugin.center.wizard

import android.graphics.drawable.Drawable
import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.ui.wizard.WizardSelectionPolicy

/**
 * One plugin row of the wizard, merged from the built-in catalog, the official
 * plugin index and the installed package state.
 *
 * zh-CN: 向导中的一个插件行, 由内置目录, 官方插件索引及已安装状态合并而成.
 */
data class PluginInstallWizardItem(
    val packageName: String,
    val title: String,
    val category: PluginInstallWizardCategory,
    val inStandard: Boolean,
    val inMinimal: Boolean,
    val isInstalled: Boolean,
    val apkUrl: String?,
    val apkSha256: String?,
    val apkSizeBytes: Long?,
    val iconUrl: String?,
    val nightIconUrl: String?,
    /** The ABI set of the selected release does not intersect the device ABIs. */
    val isAbiMismatch: Boolean = false,
    /** Native libraries are aligned below the page size of a 16 KB device. */
    val isNativeAlignmentMismatch: Boolean = false,
    /**
     * The selected release needs a higher AutoJs6 version, so the plugin could not be enabled once installed
     * (PluginHostRequirementPolicy); only set for plugins that are not installed.
     * zh-CN: 所选发行需要更高的 AutoJs6 版本, 安装后无法启用 (PluginHostRequirementPolicy); 仅对未安装的插件设置.
     */
    val isHostVersionTooLow: Boolean = false,
    /** Icon of the installed package, prepared off the UI thread; null when not installed. */
    val installedIcon: Drawable? = null,
    val iconBackgroundColor: String? = null,
    val nightIconBackgroundColor: String? = null,
    val indexEntry: PluginIndexEntry? = null,
) {

    val description: String? get() = indexEntry?.description

    val hasInstallableApk: Boolean
        get() = !apkUrl.isNullOrBlank()

    /**
     * Installed plugins, index entries without an APK and plugins that need a higher AutoJs6 version cannot be ticked;
     * the last can still be installed from their row or details in Plugin Center, which ask first.
     * zh-CN: 已安装的插件, 没有 APK 的索引条目以及需要更高 AutoJs6 版本的插件不能勾选; 后者仍可在插件中心的列表行或详情中安装, 安装前会先询问.
     */
    val isSelectable: Boolean
        get() = !isInstalled && hasInstallableApk && !isHostVersionTooLow

    val isPossiblyIncompatible: Boolean
        get() = isAbiMismatch || isNativeAlignmentMismatch

    fun toCandidate() = WizardSelectionPolicy.Candidate(
        id = packageName,
        inStandard = inStandard,
        inMinimal = inMinimal,
        selectable = isSelectable,
        done = isInstalled,
    )

}

sealed class PluginInstallWizardRow {

    data class Header(
        val category: PluginInstallWizardCategory,
        val packageNames: List<String>,
    ) : PluginInstallWizardRow()

    data class Plugin(val item: PluginInstallWizardItem) : PluginInstallWizardRow()

    companion object {

        /**
         * Groups [items] by category in catalog order. Installed plugins are left out unless
         * [showInstalled] is set, and categories without a visible row are dropped with their header.
         */
        fun build(items: List<PluginInstallWizardItem>, showInstalled: Boolean = true): List<PluginInstallWizardRow> {
            val rows = ArrayList<PluginInstallWizardRow>(items.size + PluginInstallWizardCategory.entries.size)
            PluginInstallWizardCategory.entries.forEach { category ->
                val members = items.filter {
                    it.category == category && WizardSelectionPolicy.isRowVisible(it.isInstalled, showInstalled)
                }
                if (members.isEmpty()) return@forEach
                rows += Header(category, members.map { it.packageName })
                members.forEach { rows += Plugin(it) }
            }
            return rows
        }

    }

}
