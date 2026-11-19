package org.autojs.autojs.ui.companion.export

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import org.autojs.autojs.core.companion.CompanionFileSelection.Check
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ItemCompanionExportRowBinding
import java.util.Locale

/**
 * One row of a list page of the export wizard (ROADMAP P2.4): [check] null shows no box, [Check.PARTIAL] a ticked box at
 * half opacity; [mode] is the tag of a plugin (embedded / manifest-only) and [onMode] switches it; [onCheck] makes the
 * box a target of its own (files: the row opens the folder); [chevron] is an icon at the end (a fold header).
 * zh-CN: 导出向导列表页的一行 (ROADMAP P2.4): [check] 为 null 时不显示勾选框, [Check.PARTIAL] 显示为半透明的勾选; [mode] 为插件的方式标签
 * (内嵌 / 仅清单), [onMode] 切换它; [onCheck] 使勾选框单独响应 (文件: 点行打开文件夹); [chevron] 为行尾图标 (折叠标题).
 */
class CompanionExportRow(
    val key: String,
    val title: CharSequence,
    val subtitle: CharSequence? = null,
    @DrawableRes val icon: Int? = null,
    val tintIcon: Boolean = false,
    val check: Check? = null,
    val mode: CharSequence? = null,
    @DrawableRes val chevron: Int? = null,
    val enabled: Boolean = true,
    val onClick: (() -> Unit)? = null,
    val onCheck: (() -> Unit)? = null,
    val onMode: (() -> Unit)? = null,
)

/** The adapter of [CompanionExportRow]s. zh-CN: [CompanionExportRow] 的适配器. */
class CompanionExportRowAdapter(context: Context) : RecyclerView.Adapter<CompanionExportRowAdapter.Holder>() {

    private var rows: List<CompanionExportRow> = emptyList()
    private val actionColor = ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 2.3)

    @SuppressLint("NotifyDataSetChanged")
    fun submit(rows: List<CompanionExportRow>) {
        this.rows = rows
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemCompanionExportRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(rows[position])

    inner class Holder(private val binding: ItemCompanionExportRowBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: CompanionExportRow) {
            val context = binding.root.context
            binding.companionRowTitle.text = row.title
            binding.companionRowSubtitle.text = row.subtitle
            binding.companionRowSubtitle.isVisible = !row.subtitle.isNullOrEmpty()
            binding.companionRowIcon.isVisible = row.icon != null
            row.icon?.let { binding.companionRowIcon.setImageResource(it) }
            binding.companionRowIcon.imageTintList = if (row.tintIcon) ColorStateList.valueOf(context.getColor(R.color.text_color_secondary)) else null
            binding.companionRowCheck.isVisible = row.check != null
            binding.companionRowCheck.isChecked = row.check != null && row.check != Check.NONE
            binding.companionRowCheck.alpha = when {
                !row.enabled -> WizardUi.LOCKED_CHECK_BOX_ALPHA
                row.check == Check.PARTIAL -> 0.5f
                else -> 1f
            }
            binding.companionRowCheck.isClickable = row.onCheck != null && row.enabled
            binding.companionRowCheck.isFocusable = row.onCheck != null && row.enabled
            binding.companionRowCheck.setOnClickListener(row.onCheck?.let { action -> { _ -> action() } })
            binding.companionRowMode.isVisible = row.mode != null
            binding.companionRowMode.text = row.mode
            binding.companionRowMode.setTextColor(if (row.onMode != null) actionColor else context.getColor(R.color.text_color_secondary))
            binding.companionRowMode.isClickable = row.onMode != null
            binding.companionRowMode.setOnClickListener(row.onMode?.let { action -> { _ -> action() } })
            binding.companionRowChevron.isVisible = row.chevron != null
            row.chevron?.let { binding.companionRowChevron.setImageResource(it) }
            binding.root.isClickable = row.onClick != null && row.enabled
            binding.root.setOnClickListener(row.onClick?.takeIf { row.enabled }?.let { action -> { _ -> action() } })
            binding.companionRowTitle.alpha = if (row.enabled) 1f else 0.5f
        }
    }
}

/** Texts and blocks shared by the pages of the export wizard. zh-CN: 导出向导各页共用的文本与信息块. */
object CompanionExportText {

    /**
     * [bytes] for people: B, KiB, MiB or GiB with one decimal (none for bytes).
     * zh-CN: 便于阅读的字节数: B, KiB, MiB 或 GiB, 保留一位小数 (字节不保留).
     */
    @JvmStatic
    fun size(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = listOf("KiB", "MiB", "GiB", "TiB")
        var value = bytes / 1024.0
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit])
    }

    /**
     * Fills [table] with label / value rows: the labels in one column at the width of the longest one, the values
     * wrapping in the other, with room between the rows (a key-value block rather than "label: value" lines).
     * zh-CN: 用 "标签 / 值" 行填充 [table]: 标签占一列, 宽度取最长的标签, 值在另一列内换行, 行间留出间距 (键值信息块, 而不是逐行平铺 "标签: 值").
     */
    @JvmStatic
    fun facts(table: TableLayout, rows: List<Pair<CharSequence, CharSequence>>) {
        table.removeAllViews()
        val context = table.context
        val gap = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16f, context.resources.displayMetrics).toInt()
        val space = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5f, context.resources.displayMetrics).toInt()
        rows.forEach { (label, value) ->
            val row = TableRow(context).apply { setPadding(0, space, 0, space) }
            row.addView(TextView(context).apply {
                text = label
                setTextColor(context.getColor(R.color.text_color_secondary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, 0, gap, 0)
            })
            row.addView(TextView(context).apply {
                text = value
                setTextColor(context.getColor(R.color.text_color_primary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setLineSpacing(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2f, context.resources.displayMetrics), 1f)
            })
            table.addView(row)
        }
    }
}
