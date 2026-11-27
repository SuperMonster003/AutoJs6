package org.autojs.autojs.core.plugin.center.update

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.Formatter
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import org.autojs.autojs.core.plugin.center.PluginAbiChooserDialog
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIconBackgroundPolicy
import org.autojs.autojs.core.plugin.center.PluginIconUrlResolver
import org.autojs.autojs.core.plugin.center.PluginIconView
import org.autojs.autojs.core.plugin.center.PluginInstalledIconResolver
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogPluginUpdateAllBinding
import org.autojs.autojs6.databinding.PluginUpdateAllGroupBinding
import org.autojs.autojs6.databinding.PluginUpdateAllItemBinding

/**
 * The checklist of "Update all" (plugin-center P5.3, D8, D15): one row per update with the plugin, its version change, its
 * size and marks ("Off" for a plugin that is switched off, "Downloaded" for a package already in the store), the total
 * of the ticked ones below the list, and the updates that may not fit the device in a collapsed group, not ticked. The
 * positive button runs the ticked updates. When the remembered ABI of some plugins has no package in their update, a
 * summary at the top lists them (feedback-680 P31.7, Q179 = C).
 *
 * zh-CN: "全部更新" 的清单 (plugin-center P5.3, D8, D15): 每个更新一行, 显示插件, 版本变化, 大小与标记 (已关闭的插件标 "已关闭", 仓库中已有安装包的标
 * "已下载"), 列表下方为所勾选更新的合计, 可能不适用本机的更新收在默认折叠, 不勾选的组里. 肯定按钮运行所勾选的更新. 有插件记住的 ABI 在其更新中没有安装包时,
 * 顶部的汇总列出这些插件 (feedback-680 P31.7, Q179 = C).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
internal class PluginUpdateAllDialog private constructor(
    private val context: Context,
    private val selection: PluginUpdateAllSelection,
    private val onUpdate: (List<PluginUpdatableSet.Entry>) -> Unit,
) {

    private val inflater = LayoutInflater.from(context)
    private val binding = DialogPluginUpdateAllBinding.inflate(inflater)
    private val rows = HashMap<String, PluginUpdateAllItemBinding>()
    private val accent = ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 3.2)
    private val downloaded: Set<String> = downloadedPackages()
    private var groupBinding: PluginUpdateAllGroupBinding? = null
    private var incompatibleExpanded = false
    private var dialog: MaterialDialog? = null
    private val fallbackIcon: Drawable? by lazy {
        AppCompatResources.getDrawable(context, R.drawable.ic_plugin_center_default)?.mutate()?.also {
            DrawableCompat.setTint(it, ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 2.3))
            DrawableCompat.setTintMode(it, PorterDuff.Mode.SRC_IN)
        }
    }

    private fun show() {
        abiFallbackSummary()?.let {
            binding.pluginUpdateAllAbiFallback.text = it
            binding.pluginUpdateAllAbiFallback.isVisible = true
        }
        selection.fitting.forEach { addRow(it) }
        if (selection.incompatible.isNotEmpty()) {
            groupBinding = PluginUpdateAllGroupBinding.inflate(inflater, binding.pluginUpdateAllRows, true).also { group ->
                group.root.setOnClickListener { setIncompatibleExpanded(!incompatibleExpanded) }
            }
            selection.incompatible.forEach { addRow(it).root.isVisible = false }
        }
        dialog = MaterialDialog.Builder(context)
            .title(R.string.text_plugin_update_all_title)
            .customView(binding.root, false)
            .widgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.text_plugin_update_all)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { d, _ ->
                val chosen = selection.selectedEntries
                d.dismiss()
                onUpdate(chosen)
            }
            .show()
        refresh()
    }

    private fun addRow(entry: PluginUpdatableSet.Entry): PluginUpdateAllItemBinding {
        val row = PluginUpdateAllItemBinding.inflate(inflater, binding.pluginUpdateAllRows, true)
        rows[entry.packageName] = row
        loadIcon(row.pluginUpdateAllItemIcon, entry.item)
        row.pluginUpdateAllItemTitle.text = entry.title
        row.pluginUpdateAllItemVersions.text = versionsLine(entry)
        row.pluginUpdateAllItemSize.text = entry.sizeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: context.getString(R.string.text_unknown)
        // Also the fallback when the chosen ABI has no package in this update (feedback-680 P31.3, Q176).
        // zh-CN: 所选 ABI 在此更新中没有安装包时的回落说明也写在这里 (feedback-680 P31.3, Q176).
        listOfNotNull(reasonOf(entry), PluginAbiChooserDialog.updateFallbackNotice(context, entry.item)).takeIf { it.isNotEmpty() }?.let {
            row.pluginUpdateAllItemReason.text = it.joinToString("\n")
            row.pluginUpdateAllItemReason.isVisible = true
        }
        row.root.setOnClickListener {
            selection.toggle(entry.packageName)
            refresh()
        }
        return row
    }

    /**
     * The icon as the list rows show it: the installed icon, else the icon of the index (day or night), else the default one.
     *
     * zh-CN: 与列表行一致的图标: 已安装的图标, 否则为索引中的图标 (按日间或夜间), 再否则为默认图标.
     */
    private fun loadIcon(view: PluginIconView, item: PluginCenterItem) {
        view.circleBackgroundColor = PluginIconBackgroundPolicy.resolve(
            item.packageName, ViewUtils.isNightModeEnabled, item.iconBackgroundColor,
            item.nightIconBackgroundColor, item.icon?.let(PluginInstalledIconResolver::backgroundForCurrentMode),
        )
        item.icon?.let {
            view.setImageDrawable(PluginInstalledIconResolver.forCurrentMode(it))
            return
        }
        val url = item.remoteIconUrl?.takeIf { it.isNotBlank() }
        if (url == null) {
            view.setImageDrawable(fallbackIcon)
            return
        }
        Glide.with(view)
            .load(PluginIconUrlResolver.resolveForCurrentMode(context, url, item.remoteNightIconUrl) ?: url)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .placeholder(fallbackIcon)
            .error(fallbackIcon)
            .into(view)
    }

    /** "1.2.0 -> 1.3.0" with the marks of the entry in the accent color. zh-CN: "1.2.0 -> 1.3.0", 条目的标记使用强调色. */
    private fun versionsLine(entry: PluginUpdatableSet.Entry): CharSequence {
        val item = entry.item
        val from = item.versionName
        val to = item.updatableVersionName?.takeIf { it.isNotBlank() } ?: from
        val change = if (from == to) "$from (${item.versionCode ?: "?"}) -> $to (${entry.versionCode})" else "$from -> $to"
        val marks = buildList {
            if (entry.isDisabled) add(context.getString(R.string.text_plugin_update_all_switched_off))
            if (entry.packageName in downloaded) add(context.getString(R.string.text_plugin_downloaded))
        }
        if (marks.isEmpty()) return change
        return SpannableStringBuilder(change).apply {
            marks.forEach { mark -> append("  ").append(mark, ForegroundColorSpan(accent), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
    }

    /**
     * The summary at the top (feedback-680 P31.7, Q179 = C): the plugins of [PluginUpdateAllSelection.abiFallbacks]; null
     * when nothing fell back. Their rows keep the notice of each one.
     * zh-CN: 顶部的汇总 (feedback-680 P31.7, Q179 = C): 列出 [PluginUpdateAllSelection.abiFallbacks] 中的插件; 没有回落时为 null. 各行仍保留各自的说明.
     */
    private fun abiFallbackSummary(): String? = selection.abiFallbacks.takeIf { it.isNotEmpty() }?.let { fallbacks ->
        context.getString(R.string.text_plugin_update_all_abi_fallback_summary, fallbacks.joinToString(", ") { it.title })
    }

    private fun reasonOf(entry: PluginUpdatableSet.Entry): String? = entry.incompatibilities.takeIf { it.isNotEmpty() }?.joinToString("\n") {
        when (it) {
            PluginUpdatableSet.Incompatibility.ABI -> context.getString(R.string.text_plugin_update_all_reason_abi)
            PluginUpdatableSet.Incompatibility.NATIVE_PAGE_SIZE -> context.getString(R.string.text_plugin_update_all_reason_page_size)
        }
    }

    private fun setIncompatibleExpanded(expanded: Boolean) {
        incompatibleExpanded = expanded
        selection.incompatible.forEach { rows[it.packageName]?.root?.isVisible = expanded }
        groupBinding?.pluginUpdateAllGroupChevron?.rotation = if (expanded) 180f else 0f
    }

    private fun refresh() {
        rows.forEach { (packageName, row) -> row.pluginUpdateAllItemCheckbox.isChecked = selection.isSelected(packageName) }
        groupBinding?.let { group ->
            group.pluginUpdateAllGroupTitle.text = context.getString(R.string.text_plugin_update_all_incompatible_group, selection.incompatible.size)
            val ticked = selection.incompatibleSelectedCount
            group.pluginUpdateAllGroupHint.text = if (ticked == 0) {
                context.getString(R.string.text_plugin_update_all_incompatible_group_hint)
            } else {
                context.getString(R.string.text_plugin_update_all_selected, ticked, sizeText(PluginUpdatableSet.Summary.of(selection.incompatible.filter { selection.isSelected(it.packageName) })))
            }
        }
        val summary = selection.summary
        binding.pluginUpdateAllTotal.text = context.getString(R.string.text_plugin_update_all_selected, summary.count, sizeText(summary))
        binding.pluginUpdateAllNote.isVisible = selection.hasSwitchedOffSelected
        dialog?.let { d ->
            d.setActionButton(DialogAction.POSITIVE, context.getString(R.string.text_plugin_update_all_update_with_count, summary.count))
            d.getActionButton(DialogAction.POSITIVE).isEnabled = !summary.isEmpty
        }
    }

    private fun sizeText(summary: PluginUpdatableSet.Summary): String =
        if (summary.bytes > 0 || summary.unknownSizes == 0) Formatter.formatShortFileSize(context, summary.bytes) else context.getString(R.string.text_unknown)

    /** Entries whose update package rests in the store, finished (D1). zh-CN: 更新安装包已完成并保存在仓库中的条目 (D1). */
    private fun downloadedPackages(): Set<String> {
        val manager = PluginDownloads.manager(context)
        return selection.entries.filter { entry ->
            val state = manager.state(entry.packageName)
            state is PluginDownloadState.Downloaded && state.target.key == PluginPackageKey.of(entry.url, entry.sha256)
        }.mapTo(HashSet()) { it.packageName }
    }

    val isShowing: Boolean get() = dialog?.isShowing == true

    fun dismiss() {
        dialog?.takeIf { it.isShowing }?.dismiss()
    }

    /** What the checklist shows, for the device test (P5.3). zh-CN: 清单显示的内容, 供设备测试使用 (P5.3). */
    internal data class Shown(
        val rows: List<Row>,
        val total: CharSequence,
        val stayOffNoteShown: Boolean,
        val positive: CharSequence,
        val positiveEnabled: Boolean,
        // The summary of the ABI fallbacks at the top, null while hidden (feedback-680 P31.7). zh-CN: 顶部的 ABI 回落汇总, 不显示时为 null (feedback-680 P31.7).
        val abiFallbackSummary: CharSequence? = null,
        // The reason line of each row by package, null while hidden. zh-CN: 各行的原因一行, 按包名, 不显示时为 null.
        val reasons: Map<String, CharSequence?> = emptyMap(),
    ) {
        data class Row(val packageName: String, val title: CharSequence, val versions: String, val size: CharSequence, val ticked: Boolean, val shown: Boolean)
    }

    internal fun shown(): Shown = Shown(
        rows = selection.entries.mapNotNull { entry ->
            val row = rows[entry.packageName] ?: return@mapNotNull null
            Shown.Row(
                entry.packageName, row.pluginUpdateAllItemTitle.text, row.pluginUpdateAllItemVersions.text.toString(), row.pluginUpdateAllItemSize.text,
                row.pluginUpdateAllItemCheckbox.isChecked, row.root.isVisible,
            )
        },
        total = binding.pluginUpdateAllTotal.text,
        stayOffNoteShown = binding.pluginUpdateAllNote.isVisible,
        positive = dialog?.getActionButton(DialogAction.POSITIVE)?.text ?: "",
        positiveEnabled = dialog?.getActionButton(DialogAction.POSITIVE)?.isEnabled == true,
        abiFallbackSummary = binding.pluginUpdateAllAbiFallback.takeIf { it.isVisible }?.text,
        reasons = rows.mapValues { (_, row) -> row.pluginUpdateAllItemReason.takeIf { it.isVisible }?.text },
    )

    /** Ticks or unticks the row of [packageName] as a tap does (device test). zh-CN: 与点按相同地勾选或取消 [packageName] 所在行 (设备测试). */
    internal fun tap(packageName: String): Boolean = rows[packageName]?.root?.performClick() == true

    /** Taps the header of the group that may not fit (device test). zh-CN: 点按可能不适用的组标题 (设备测试). */
    internal fun tapIncompatibleGroup(): Boolean = groupBinding?.root?.performClick() == true

    companion object {

        fun show(
            context: Context,
            entries: List<PluginUpdatableSet.Entry>,
            preselected: Set<String>? = null,
            onUpdate: (List<PluginUpdatableSet.Entry>) -> Unit,
        ): PluginUpdateAllDialog =
            PluginUpdateAllDialog(context, PluginUpdateAllSelection(entries, preselected), onUpdate).also { it.show() }
    }
}
