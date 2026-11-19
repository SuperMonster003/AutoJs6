package org.autojs.autojs.core.plugin.center.wizard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import de.hdodenhof.circleimageview.CircleImageView
import org.autojs.autojs.core.plugin.center.PluginCenterColumns
import org.autojs.autojs.core.plugin.center.PluginIconUrlResolver
import org.autojs.autojs.core.plugin.center.PluginInstalledIconResolver
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.widget.ColumnGridLayoutManager
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginInstallWizardHeaderItemBinding
import org.autojs.autojs6.databinding.PluginInstallWizardPluginItemBinding

/**
 * Category headers plus checkable plugin rows. Every plugin shows a check box independently
 * of the selected profile. Installed plugins are always ticked and locked; they can be hidden
 * altogether. Icons load asynchronously through Glide so the list renders immediately with placeholders.
 *
 * zh-CN: 分类标题与可勾选的插件行. 所有插件均显示复选框, 不受当前配置限制.
 * 已安装插件始终勾选且锁定, 也可整体隐藏. 图标通过 Glide 异步加载, 列表先以占位图立即渲染.
 */
class PluginInstallWizardAdapter(
    private val listener: Listener,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    interface Listener {
        fun onSelectionChanged(selectedPackageNames: Set<String>)
        fun onDetails(item: PluginInstallWizardItem)
    }

    private var rows: List<PluginInstallWizardRow> = emptyList()
    private val itemsByPackage = LinkedHashMap<String, PluginInstallWizardItem>()
    private val selected = LinkedHashSet<String>()
    private var showInstalled = true
    private var showDescriptions = true

    val allItems: List<PluginInstallWizardItem>
        get() = itemsByPackage.values.toList()

    val selectableItems: List<PluginInstallWizardItem>
        get() = itemsByPackage.values.filter { it.isSelectable }

    val selectedPackageNames: Set<String>
        get() = LinkedHashSet(selected)

    fun selectedItems(): List<PluginInstallWizardItem> = itemsByPackage.values.filter { it.packageName in selected }

    @SuppressLint("NotifyDataSetChanged")
    fun submit(items: List<PluginInstallWizardItem>) {
        itemsByPackage.clear()
        items.forEach { itemsByPackage[it.packageName] = it }
        rows = PluginInstallWizardRow.build(items, showInstalled)
        selected.retainAll { itemsByPackage[it]?.isSelectable == true }
        notifyDataSetChanged()
        listener.onSelectionChanged(selectedPackageNames)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setShowInstalled(show: Boolean) {
        if (showInstalled == show) return
        showInstalled = show
        rows = PluginInstallWizardRow.build(itemsByPackage.values.toList(), show)
        notifyDataSetChanged()
    }

    fun setShowDescriptions(show: Boolean) {
        if (showDescriptions == show) return
        showDescriptions = show
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount, PAYLOAD_DESCRIPTION)
    }

    fun setSelection(packageNames: Collection<String>) {
        selected.clear()
        packageNames.forEach { packageName ->
            if (itemsByPackage[packageName]?.isSelectable == true) selected += packageName
        }
        publishSelection()
    }

    fun selectAll() = setSelection(selectableItems.map { it.packageName })

    /**
     * Adapter position of the row of [packageName], or -1 when it is not shown.
     * zh-CN: [packageName] 所在行的适配器位置, 未显示时为 -1.
     */
    fun positionOf(packageName: String): Int = rows.indexOfFirst { it is PluginInstallWizardRow.Plugin && it.item.packageName == packageName }

    fun clearSelection() = setSelection(emptyList())

    private fun toggle(item: PluginInstallWizardItem) {
        if (!item.isSelectable) return
        if (!selected.remove(item.packageName)) selected += item.packageName
        publishSelection()
    }

    private fun toggleCategory(header: PluginInstallWizardRow.Header) {
        val members = header.packageNames.mapNotNull { itemsByPackage[it] }.filter { it.isSelectable }
        if (members.isEmpty()) return
        if (members.all { it.packageName in selected }) {
            members.forEach { selected -= it.packageName }
        } else {
            members.forEach { selected += it.packageName }
        }
        publishSelection()
    }

    private fun publishSelection() {
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount, PAYLOAD_SELECTION)
        listener.onSelectionChanged(selectedPackageNames)
    }

    override fun getItemCount(): Int = rows.size

    /**
     * Whether the row at [position] is a category header, which takes a whole grid row (D25 / T29); a stale position
     * counts as a header.
     * zh-CN: [position] 处是否为分类标题 (占满整个网格行, D25 / T29); 过期的位置按标题处理.
     */
    fun isHeader(position: Int): Boolean = rows.getOrNull(position) !is PluginInstallWizardRow.Plugin

    /**
     * The grid of the wizard list (D25 / T29): the columns of the plugin lists ([PluginCenterColumns]), counted with the
     * width of the list itself, so a narrow dialog keeps a single column under "Auto"; a header takes the whole grid row.
     * zh-CN: 向导列表的网格 (D25 / T29): 插件列表的列数 ([PluginCenterColumns]), 按列表自身的宽度计算, 因此 "自动" 下窄对话框仍为
     * 单列; 分类标题占满整个网格行.
     */
    internal fun gridLayoutManager(context: Context): ColumnGridLayoutManager =
        ColumnGridLayoutManager(context, PluginCenterColumns.policy, PluginCenterKeys::columnsSetting).also { grid ->
            grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (isHeader(position)) grid.spanCount else 1
            }
        }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is PluginInstallWizardRow.Header -> TYPE_HEADER
        is PluginInstallWizardRow.Plugin -> TYPE_PLUGIN
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderViewHolder(PluginInstallWizardHeaderItemBinding.inflate(inflater, parent, false))
            else -> PluginViewHolder(PluginInstallWizardPluginItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is PluginInstallWizardRow.Header -> (holder as HeaderViewHolder).bind(row)
            is PluginInstallWizardRow.Plugin -> (holder as PluginViewHolder).bind(row.item)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty() || payloads.any { it !== PAYLOAD_SELECTION && it !== PAYLOAD_DESCRIPTION }) {
            onBindViewHolder(holder, position)
            return
        }
        when (val row = rows[position]) {
            is PluginInstallWizardRow.Header -> (holder as HeaderViewHolder).bindSelection(row)
            is PluginInstallWizardRow.Plugin -> (holder as PluginViewHolder).apply {
                bindSelection(row.item)
                if (PAYLOAD_DESCRIPTION in payloads) bindDescription(row.item)
            }
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        super.onViewRecycled(holder)
        (holder as? PluginViewHolder)?.clearIcon()
    }

    private inner class HeaderViewHolder(
        private val binding: PluginInstallWizardHeaderItemBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        private var header: PluginInstallWizardRow.Header? = null

        init {
            binding.root.setOnClickListener { header?.let(::toggleCategory) }
        }

        fun bind(header: PluginInstallWizardRow.Header) {
            this.header = header
            binding.pluginInstallWizardHeaderTitle.setText(header.category.titleRes)
            bindSelection(header)
        }

        fun bindSelection(header: PluginInstallWizardRow.Header) {
            val selectable = header.packageNames.mapNotNull { itemsByPackage[it] }.filter { it.isSelectable }
            val hasSelectable = selectable.isNotEmpty()
            val selectedCount = selectable.count { it.packageName in selected }
            // A category without installable plugins needs neither the 0/0 counter nor a check box.
            // zh-CN: 无可安装插件的分类无需 0/0 计数及复选框.
            binding.pluginInstallWizardHeaderCount.apply {
                isVisible = hasSelectable
                text = "$selectedCount/${selectable.size}"
            }
            binding.pluginInstallWizardHeaderCheckbox.apply {
                isVisible = hasSelectable
                isChecked = hasSelectable && selectedCount == selectable.size
            }
            binding.root.isEnabled = hasSelectable
        }

    }

    private inner class PluginViewHolder(
        private val binding: PluginInstallWizardPluginItemBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        private val context: Context = binding.root.context
        private var item: PluginInstallWizardItem? = null
        private var hasIconRequest = false

        private val fallbackIcon: Drawable? by lazy { buildFallbackIcon(context) }

        init {
            binding.root.setOnClickListener { item?.let(::toggle) }
            binding.pluginInstallWizardItemIcon.apply {
                ignoreLongPress = true
                isLongClickable = false
                setOnClickListener { item?.let(listener::onDetails) }
            }
        }

        fun bind(item: PluginInstallWizardItem) {
            this.item = item
            binding.pluginInstallWizardItemTitle.text = item.title
            binding.pluginInstallWizardItemSubtitle.text = buildSubtitle(item)
            bindDescription(item)
            loadIcon(binding.pluginInstallWizardItemIcon, item)
            bindSelection(item)
        }

        fun bindDescription(item: PluginInstallWizardItem) {
            binding.pluginInstallWizardItemDescription.apply {
                text = item.description
                isVisible = showDescriptions && !item.description.isNullOrBlank()
            }
        }

        fun bindSelection(item: PluginInstallWizardItem) {
            binding.pluginInstallWizardItemCheckbox.apply {
                isVisible = true
                isEnabled = item.isSelectable
                alpha = if (item.isInstalled) WizardUi.LOCKED_CHECK_BOX_ALPHA else 1f
                isChecked = item.isInstalled || item.packageName in selected
            }
            binding.root.isEnabled = item.isSelectable
            binding.root.alpha = if (!item.isInstalled && !item.isSelectable) 0.5f else 1f
        }

        fun clearIcon() {
            binding.pluginInstallWizardItemIcon.cancelPendingInputEvents()
            if (!hasIconRequest) return
            runCatching { Glide.with(binding.pluginInstallWizardItemIcon).clear(binding.pluginInstallWizardItemIcon) }
            hasIconRequest = false
        }

        private fun buildSubtitle(item: PluginInstallWizardItem): CharSequence {
            val parts = ArrayList<String>(3)
            when {
                item.isInstalled -> parts += context.getString(R.string.text_installed)
                !item.hasInstallableApk -> parts += context.getString(R.string.text_unavailable)
                else -> item.apkSizeBytes?.takeIf { it > 0 }?.let { parts += Formatter.formatFileSize(context, it) }
            }
            if (item.isPossiblyIncompatible) {
                parts += context.getString(R.string.text_plugin_install_wizard_incompatible_hint)
            }
            if (item.isHostVersionTooLow) {
                parts += context.getString(R.string.text_plugin_install_wizard_incompatible_host_hint)
            }
            return parts.joinToString(" | ")
        }

        private fun loadIcon(iconView: CircleImageView, item: PluginInstallWizardItem) {
            iconView.circleBackgroundColor = org.autojs.autojs.core.plugin.center.PluginIconBackgroundPolicy.resolve(
                item.packageName, org.autojs.autojs.util.ViewUtils.isNightModeEnabled, item.iconBackgroundColor,
                item.nightIconBackgroundColor, item.installedIcon?.let(PluginInstalledIconResolver::backgroundForCurrentMode),
            )
            item.installedIcon?.let { installedIcon ->
                clearIcon()
                iconView.setImageDrawable(PluginInstalledIconResolver.forCurrentMode(installedIcon))
                return
            }
            val url = item.iconUrl?.takeIf { it.isNotBlank() }
            if (url == null) {
                clearIcon()
                iconView.setImageDrawable(fallbackIcon)
                return
            }
            val preferredUrl = PluginIconUrlResolver.resolveForCurrentMode(context, url, item.nightIconUrl) ?: url
            Glide.with(iconView)
                .load(preferredUrl)
                .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .placeholder(fallbackIcon)
                .error(fallbackIcon)
                .into(iconView)
            hasIconRequest = true
        }

    }

    companion object {

        private const val TYPE_HEADER = 0
        private const val TYPE_PLUGIN = 1

        private val PAYLOAD_SELECTION = Any()
        private val PAYLOAD_DESCRIPTION = Any()

        private fun buildFallbackIcon(context: Context): Drawable? {
            val tint = ColorUtils.adjustColorForContrast(
                context.getColor(R.color.window_background),
                ThemeColorManager.colorPrimary,
                2.3,
            )
            return AppCompatResources.getDrawable(context, R.drawable.ic_plugin_center_default)
                ?.mutate()
                ?.also { drawable ->
                    DrawableCompat.setTint(drawable, tint)
                    DrawableCompat.setTintMode(drawable, PorterDuff.Mode.SRC_IN)
                }
        }

    }

}
