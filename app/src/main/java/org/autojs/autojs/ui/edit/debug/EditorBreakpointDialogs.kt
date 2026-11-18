package org.autojs.autojs.ui.edit.debug

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.TextView
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.debug.HitCondition
import org.autojs.autojs.core.debug.LogMessageTemplate
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs.util.DialogUtils
import org.autojs.autojs6.R

/**
 * The breakpoint menu of a line (a long press on its line number, or "Edit breakpoint..." of the debug menu) and the breakpoint
 * dialog (3-Probe Debugger ROADMAP P8.4). Both change [EditorBreakpointStore]; the gutter and the debugger follow the store.
 * The dialog keeps what is rarely needed (the hit count) folded, with its current value as the subtitle.
 * zh-CN: 某一行的断点菜单 (长按行号, 或调试菜单的 "编辑断点...") 与断点对话框 (3-Probe Debugger ROADMAP P8.4). 两者都修改 [EditorBreakpointStore];
 * 行号栏与调试器随存储变化. 对话框把不常用的项 (命中次数) 折叠起来, 副标题写当前值.
 */
object EditorBreakpointDialogs {

    enum class Kind { BREAKPOINT, LOGPOINT }

    /** The title of a line of [source]: the file name and the line. zh-CN: [source] 某一行的标题: 文件名与行号. */
    @JvmStatic
    fun titleOf(context: Context, source: String, line: Int): String =
        context.getString(R.string.text_editor_breakpoint_title, PFiles.getName(source), line)

    /**
     * The menu of [line] (1-based) of [source]: adds a breakpoint, a conditional one or a log point; or edits, enables or
     * disables, removes the one there.
     * zh-CN: [source] 第 [line] 行 (从 1 开始) 的菜单: 添加断点, 条件断点或日志点; 或编辑, 启用或停用, 移除该行的断点.
     */
    @JvmStatic
    fun showMenu(context: Context, store: EditorBreakpointStore, source: String, line: Int) {
        val spec = store.breakpoint(source, line)
        val actions: List<Pair<Int, () -> Unit>> = if (spec == null) listOf(
            R.string.text_editor_breakpoint_add to { store.put(source, EditorBreakpointSpec(line)) },
            R.string.text_editor_breakpoint_add_conditional to { showEditor(context, store, source, line, Kind.BREAKPOINT, null) },
            R.string.text_editor_breakpoint_add_logpoint to { showEditor(context, store, source, line, Kind.LOGPOINT, null) },
        ) else listOf(
            R.string.text_editor_breakpoint_edit to { showEditor(context, store, source, line, if (spec.isLogpoint) Kind.LOGPOINT else Kind.BREAKPOINT, spec) },
            (if (spec.enabled) R.string.text_editor_breakpoint_disable else R.string.text_editor_breakpoint_enable) to {
                store.setEnabled(source, line, !spec.enabled)
            },
            R.string.text_editor_breakpoint_remove to { store.remove(source, line) },
        )
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(titleOf(context, source, line))
                .items(actions.map { context.getString(it.first) })
                .itemsCallback { dialog, _, position, _ ->
                    dialog.dismiss()
                    actions.getOrNull(position)?.second?.invoke()
                }
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .build()
        }
    }

    /**
     * The dialog of the breakpoint at [line] of [source]: [existing] when there is one, else a new breakpoint of [kind].
     * zh-CN: [source] 第 [line] 行断点的对话框: 已有断点时为 [existing], 否则为 [kind] 类的新断点.
     */
    @JvmStatic
    fun showEditor(context: Context, store: EditorBreakpointStore, source: String, line: Int, kind: Kind, existing: EditorBreakpointSpec?) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_editor_breakpoint, null)
        val breakpointKind = view.findViewById<RadioButton>(R.id.breakpoint_kind_breakpoint)
        val logpointKind = view.findViewById<RadioButton>(R.id.breakpoint_kind_logpoint)
        val logGroup = view.findViewById<View>(R.id.breakpoint_log_group)
        val logMessage = view.findViewById<EditText>(R.id.breakpoint_log_message)
        val condition = view.findViewById<EditText>(R.id.breakpoint_condition)
        val moreToggle = view.findViewById<View>(R.id.breakpoint_more_toggle)
        val moreSummary = view.findViewById<TextView>(R.id.breakpoint_more_summary)
        val moreArrow = view.findViewById<ImageView>(R.id.breakpoint_more_arrow)
        val moreGroup = view.findViewById<View>(R.id.breakpoint_more_group)
        val hitCondition = view.findViewById<EditText>(R.id.breakpoint_hit_condition)
        val enabled = view.findViewById<CheckBox>(R.id.breakpoint_enabled_check)

        fun showKind(logpoint: Boolean) {
            logGroup.visibility = if (logpoint) View.VISIBLE else View.GONE
        }

        fun showMore(open: Boolean) {
            moreGroup.visibility = if (open) View.VISIBLE else View.GONE
            moreArrow.rotation = if (open) 180f else 0f
        }

        fun summarize() {
            val text = hitCondition.text?.toString()?.trim().orEmpty()
            moreSummary.text = text.ifEmpty { context.getString(R.string.text_editor_breakpoint_not_set) }
        }

        val logpoint = existing?.isLogpoint ?: (kind == Kind.LOGPOINT)
        breakpointKind.isChecked = !logpoint
        logpointKind.isChecked = logpoint
        showKind(logpoint)
        logMessage.setText(existing?.logMessage.orEmpty())
        condition.setText(existing?.condition.orEmpty())
        hitCondition.setText(existing?.hitCondition.orEmpty())
        enabled.isChecked = existing?.enabled ?: true
        summarize()
        showMore(false)
        breakpointKind.setOnCheckedChangeListener { _, checked -> if (checked) showKind(false) }
        logpointKind.setOnCheckedChangeListener { _, checked -> if (checked) showKind(true) }
        moreToggle.setOnClickListener {
            showMore(moreGroup.visibility != View.VISIBLE)
            summarize()
        }
        hitCondition.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = summarize()
        })
        if (logpoint) logMessage.requestFocus() else condition.requestFocus()

        val builder = MaterialDialog.Builder(context)
            .title(titleOf(context, source, line))
            .customView(view, true)
            .autoDismiss(false)
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { dialog, _ -> dialog.dismiss() }
            .onPositive { dialog, _ ->
                val isLog = logpointKind.isChecked
                val message = logMessage.text?.toString().orEmpty()
                val hit = hitCondition.text?.toString()?.trim().orEmpty()
                val error = validate(context, isLog, message, hit)
                when (error?.first) {
                    Field.LOG -> {
                        logMessage.error = error.second
                        logMessage.requestFocus()
                    }
                    Field.HIT -> {
                        showMore(true)
                        hitCondition.error = error.second
                        hitCondition.requestFocus()
                    }
                    null -> {
                        val spec = EditorBreakpointSpec(
                            line = line,
                            enabled = enabled.isChecked,
                            condition = condition.text?.toString(),
                            hitCondition = hit,
                            logMessage = if (isLog) message else null,
                        )
                        store.replace(source, existing?.line ?: line, spec)
                        dialog.dismiss()
                    }
                }
            }
        if (existing != null) {
            builder.neutralText(R.string.text_editor_breakpoint_remove)
                .neutralColorRes(R.color.dialog_button_warn)
                .onNeutral { dialog, which ->
                    if (which == DialogAction.NEUTRAL) {
                        store.remove(source, existing.line)
                        dialog.dismiss()
                    }
                }
        }
        DialogUtils.buildAndShowAdaptive { builder.build() }
    }

    /**
     * The dialog of a data breakpoint (3-Probe Debugger ROADMAP P10.2e): the condition (with `$newValue` for the value
     * written), the hit count folded, enabled; [existing] when it is already set, else a new one at [target] ([dataId],
     * [description]). [onSave] gets the breakpoint, [onRemove] (with [existing] only) removes it. The kind and the log message
     * of line breakpoints are hidden.
     * zh-CN: 数据断点的对话框 (3-Probe Debugger ROADMAP P10.2e): 条件 (可用 `$newValue` 表示写入的值), 折叠的命中次数, 启用; 已设置时为 [existing],
     * 否则为位置 ([dataId], [description]) 的新断点. [onSave] 接收断点, [onRemove] (仅 [existing] 时) 移除它. 行断点的类型与日志消息不显示.
     */
    @JvmStatic
    fun showDataEditor(
        context: Context,
        dataId: String,
        description: String,
        existing: EditorDataBreakpointSpec?,
        onSave: (EditorDataBreakpointSpec) -> Unit,
        onRemove: (() -> Unit)?,
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_editor_breakpoint, null)
        view.findViewById<View>(R.id.breakpoint_kind_group).visibility = View.GONE
        view.findViewById<View>(R.id.breakpoint_log_group).visibility = View.GONE
        val condition = view.findViewById<EditText>(R.id.breakpoint_condition)
        val moreToggle = view.findViewById<View>(R.id.breakpoint_more_toggle)
        val moreSummary = view.findViewById<TextView>(R.id.breakpoint_more_summary)
        val moreArrow = view.findViewById<ImageView>(R.id.breakpoint_more_arrow)
        val moreGroup = view.findViewById<View>(R.id.breakpoint_more_group)
        val hitCondition = view.findViewById<EditText>(R.id.breakpoint_hit_condition)
        val enabled = view.findViewById<CheckBox>(R.id.breakpoint_enabled_check)

        fun showMore(open: Boolean) {
            moreGroup.visibility = if (open) View.VISIBLE else View.GONE
            moreArrow.rotation = if (open) 180f else 0f
        }

        fun summarize() {
            val text = hitCondition.text?.toString()?.trim().orEmpty()
            moreSummary.text = text.ifEmpty { context.getString(R.string.text_editor_breakpoint_not_set) }
        }

        condition.setHint(R.string.text_editor_data_breakpoint_condition_hint)
        condition.setText(existing?.condition.orEmpty())
        hitCondition.setText(existing?.hitCondition.orEmpty())
        enabled.isChecked = existing?.enabled ?: true
        summarize()
        showMore(false)
        moreToggle.setOnClickListener {
            showMore(moreGroup.visibility != View.VISIBLE)
            summarize()
        }
        hitCondition.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = summarize()
        })

        val builder = MaterialDialog.Builder(context)
            .title(context.getString(R.string.text_editor_data_breakpoint_title, description))
            .customView(view, true)
            .autoDismiss(false)
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { dialog, _ -> dialog.dismiss() }
            .onPositive { dialog, _ ->
                val hit = hitCondition.text?.toString()?.trim().orEmpty()
                val error = validate(context, false, "", hit)
                if (error != null) {
                    showMore(true)
                    hitCondition.error = error.second
                    hitCondition.requestFocus()
                    return@onPositive
                }
                onSave(EditorDataBreakpointSpec(dataId, description, enabled.isChecked, condition.text?.toString(), hit).normalized())
                dialog.dismiss()
            }
        if (existing != null && onRemove != null) {
            builder.neutralText(R.string.text_editor_breakpoint_remove)
                .neutralColorRes(R.color.dialog_button_warn)
                .onNeutral { dialog, which ->
                    if (which == DialogAction.NEUTRAL) {
                        onRemove()
                        dialog.dismiss()
                    }
                }
        }
        DialogUtils.buildAndShowAdaptive { builder.build() }
    }

    private enum class Field { LOG, HIT }

    // The local checks of the dialog; the condition is checked by the debugger (its problem shows in the breakpoint list).
    // zh-CN: 对话框的本地检查; 条件由调试器检查 (问题显示在断点列表中).
    private fun validate(context: Context, logpoint: Boolean, message: String, hit: String): Pair<Field, String>? {
        if (logpoint) {
            if (message.isEmpty()) return Field.LOG to context.getString(R.string.text_editor_breakpoint_log_message_empty)
            try {
                LogMessageTemplate.parse(message)
            } catch (e: IllegalArgumentException) {
                return Field.LOG to context.getString(R.string.text_editor_breakpoint_invalid_log_message, e.message ?: message)
            }
        }
        if (hit.isNotEmpty()) {
            try {
                HitCondition.parse(hit)
            } catch (e: IllegalArgumentException) {
                return Field.HIT to context.getString(R.string.text_editor_breakpoint_hit_condition_error)
            }
        }
        return null
    }

}
