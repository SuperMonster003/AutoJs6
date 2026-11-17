package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.center.PluginInstructionCodeBlocks.CodeBlock
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ItemPluginInstructionCodeBlockBinding

/**
 * "Copy code" of the usage instruction page (plugin-center P16.2, D35): every fenced code block is a row with a check
 * box, its first line and "language, lines" below it (two lines at most, so many blocks scroll in a short list), all of
 * them ticked at first; the options menu of the dialog selects all, none or the inverse; "Copy" joins the ticked blocks
 * in document order with two line breaks and is unavailable while none is ticked. One block shows the dialog as well.
 *
 * zh-CN: 使用说明页的 "复制代码" (plugin-center P16.2, D35): 每个围栏代码块一行, 带复选框, 显示首行与其下的 "语言, 行数" (每项至多两行,
 * 代码块多时列表可滚动而不冗长), 初始全部勾选; 对话框的选项菜单提供全选, 取消全选与反选; "复制" 按文档顺序以两个换行拼合所勾选的代码块,
 * 没有勾选时不可用. 只有一个代码块时同样弹出对话框.
 */
object PluginInstructionCopyCodeDialog {

    fun show(context: Context, blocks: List<CodeBlock>): MaterialDialog? {
        if (blocks.isEmpty()) return null
        val adapter = Adapter(context, blocks)
        fun option(titleRes: Int, action: (Adapter) -> Unit) = MaterialDialog.OptionMenuItemSpec(context.getString(titleRes)) {
            action(adapter)
        }
        val dialog = MaterialDialog.Builder(context)
            .title(R.string.text_copy_code)
            .options(
                listOf(
                    option(R.string.text_select_all) { it.selectAll() },
                    option(R.string.text_deselect_all) { it.clearSelection() },
                    option(R.string.text_invert_selection) { it.invertSelection() },
                ),
            )
            .adapter(adapter, LinearLayoutManager(context))
            .widgetThemeColor()
            .autoDismiss(false)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .positiveText(R.string.dialog_button_copy)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { d, _ ->
                val chosen = adapter.selectedBlocks()
                if (chosen.isEmpty()) return@onPositive
                ClipboardUtils.setClip(context, PluginInstructionCodeBlocks.join(chosen))
                ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
                d.dismiss()
            }
            .showAdaptive()
        adapter.onSelectionChanged = { count ->
            dialog.getActionButton(DialogAction.POSITIVE).isEnabled = count > 0
        }
        return dialog
    }

    internal class Adapter(private val context: Context, private val blocks: List<CodeBlock>) : RecyclerView.Adapter<Adapter.Holder>() {

        private val selected = BooleanArray(blocks.size) { true }

        var onSelectionChanged: ((Int) -> Unit)? = null

        fun selectedBlocks(): List<CodeBlock> = blocks.filterIndexed { index, _ -> selected[index] }

        fun selectAll() = update { true }

        fun clearSelection() = update { false }

        fun invertSelection() = update { !selected[it] }

        private fun update(value: (Int) -> Boolean) {
            for (i in selected.indices) selected[i] = value(i)
            notifyItemRangeChanged(0, blocks.size)
            onSelectionChanged?.invoke(selected.count { it })
        }

        override fun getItemCount() = blocks.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemPluginInstructionCodeBlockBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val block = blocks[position]
            holder.binding.codeBlockFirstLine.text = block.firstLine
            holder.binding.codeBlockSummary.text = summaryOf(block)
            holder.binding.codeBlockCheckbox.isChecked = selected[position]
            holder.binding.root.contentDescription = "${block.firstLine}, ${holder.binding.codeBlockSummary.text}"
            holder.binding.root.setOnClickListener {
                val index = holder.bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION } ?: return@setOnClickListener
                selected[index] = !selected[index]
                holder.binding.codeBlockCheckbox.isChecked = selected[index]
                onSelectionChanged?.invoke(selected.count { it })
            }
        }

        private fun summaryOf(block: CodeBlock): CharSequence = SpannableStringBuilder().apply {
            val language = block.language.ifBlank { context.getString(R.string.text_code_block_no_language) }
            append(language, StyleSpan(if (block.language.isBlank()) Typeface.ITALIC else Typeface.BOLD), 0)
            append("   ")
            append(context.resources.getQuantityString(R.plurals.text_n_lines, block.lineCount, block.lineCount))
        }

        class Holder(val binding: ItemPluginInstructionCodeBlockBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
