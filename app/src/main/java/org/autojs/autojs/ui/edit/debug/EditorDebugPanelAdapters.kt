package org.autojs.autojs.ui.edit.debug

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import org.autojs.autojs.core.debug.DebugFrameInfo
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugThreadState
import org.autojs.autojs6.R

/**
 * The rows of a [DebugVariableTree] (the variables page and the watch page of the debug panel, 3-Probe Debugger ROADMAP
 * P8.2): an arrow for rows that expand, the name, the value; the start padding follows the depth.
 * zh-CN: [DebugVariableTree] 的各行 (调试面板的变量页与监视页, 3-Probe Debugger ROADMAP P8.2): 可展开的行带箭头, 然后是名称与值; 起始内边距随深度变化.
 */
class DebugTreeAdapter(
    private val onClick: (DebugTreeNode) -> Unit,
    private val onLongClick: (DebugTreeNode) -> Unit,
    private val label: (DebugTreeNode) -> CharSequence,
) : RecyclerView.Adapter<DebugTreeAdapter.Holder>() {

    var rows: List<DebugTreeNode> = emptyList()
        private set

    /** The row of the variable under the cursor (shown in italics). zh-CN: 光标处变量所在的行 (以斜体显示). */
    var cursorKey: String? = null

    @Suppress("NotifyDataSetChanged")
    fun submit(rows: List<DebugTreeNode>) {
        this.rows = rows
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_editor_debug_tree, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(rows[position])

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val arrow: ImageView = view.findViewById(R.id.tree_arrow)
        private val name: TextView = view.findViewById(R.id.tree_name)
        private val value: TextView = view.findViewById(R.id.tree_value)

        init {
            view.setOnClickListener { rows.getOrNull(bindingAdapterPosition)?.let(onClick) }
            view.setOnLongClickListener { rows.getOrNull(bindingAdapterPosition)?.let(onLongClick); true }
        }

        fun bind(node: DebugTreeNode) {
            val context = itemView.context
            val density = context.resources.displayMetrics.density
            itemView.setPaddingRelative((8 * density + node.depth * 16 * density).toInt(), itemView.paddingTop, itemView.paddingEnd, itemView.paddingBottom)
            arrow.visibility = if (node.expandable) View.VISIBLE else View.INVISIBLE
            arrow.rotation = if (node.expanded) 90f else 0f
            val secondary = ContextCompat.getColor(context, R.color.text_color_secondary)
            when (node.kind) {
                DebugTreeNode.Kind.SCOPE -> {
                    name.text = label(node)
                    name.setTextColor(ContextCompat.getColor(context, R.color.editor_debug_scope))
                    name.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                    value.text = node.namedCount?.let { "($it)" } ?: ""
                    value.setTextColor(secondary)
                }
                DebugTreeNode.Kind.MORE, DebugTreeNode.Kind.MESSAGE, DebugTreeNode.Kind.RANGE -> {
                    name.text = label(node)
                    name.setTextColor(
                        when {
                            node.isError -> ContextCompat.getColor(context, R.color.editor_debug_error)
                            node.kind == DebugTreeNode.Kind.RANGE -> ContextCompat.getColor(context, R.color.editor_debug_name)
                            else -> secondary
                        },
                    )
                    name.setTypeface(Typeface.MONOSPACE, if (node.kind == DebugTreeNode.Kind.MORE) Typeface.ITALIC else Typeface.NORMAL)
                    value.text = ""
                }
                DebugTreeNode.Kind.VARIABLE, DebugTreeNode.Kind.WATCH -> {
                    name.text = node.name
                    name.setTextColor(ContextCompat.getColor(context, R.color.editor_debug_name))
                    name.setTypeface(Typeface.MONOSPACE, if (node.key == cursorKey) Typeface.ITALIC else Typeface.NORMAL)
                    value.text = if (node.loading && node.value == null) label(node) else node.value.orEmpty()
                    value.setTextColor(
                        if (node.isError) ContextCompat.getColor(context, R.color.editor_debug_error)
                        else ContextCompat.getColor(context, R.color.text_color_primary),
                    )
                }
            }
        }
    }

}

/**
 * The call stack page of the debug panel (3-Probe Debugger ROADMAP P8.3): each thread with its state, and under an open
 * stopped thread its frames; the selected frame is marked and internal frames are dimmed (D20).
 * zh-CN: 调试面板的调用栈页 (3-Probe Debugger ROADMAP P8.3): 每个线程及其状态, 展开的已停下线程下方是它的帧; 所选帧有标记, 内部帧变暗 (D20).
 */
class DebugThreadsAdapter(
    private val onThread: (DebugThreadInfo) -> Unit,
    private val onPause: (DebugThreadInfo) -> Unit,
    private val onFrame: (Int, DebugFrameInfo) -> Unit,
    private val threadLabel: (DebugThreadInfo) -> CharSequence,
    private val stateLabel: (DebugThreadState) -> CharSequence,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed class Item {
        data class Thread(val info: DebugThreadInfo, val open: Boolean) : Item()
        data class Frame(val threadId: Int, val frame: DebugFrameInfo, val selected: Boolean) : Item()
        data class Message(val text: CharSequence) : Item()
    }

    var items: List<Item> = emptyList()
        private set

    @Suppress("NotifyDataSetChanged")
    fun submit(items: List<Item>) {
        this.items = items
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun getItemViewType(position: Int) = when (items[position]) {
        is Item.Thread -> 0
        is Item.Frame -> 1
        is Item.Message -> 2
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            0 -> ThreadHolder(inflater.inflate(R.layout.item_editor_debug_thread, parent, false))
            1 -> FrameHolder(inflater.inflate(R.layout.item_editor_debug_frame, parent, false))
            else -> MessageHolder(inflater.inflate(R.layout.item_editor_debug_frame, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Thread -> (holder as ThreadHolder).bind(item)
            is Item.Frame -> (holder as FrameHolder).bind(item)
            is Item.Message -> (holder as MessageHolder).bind(item)
        }
    }

    private inner class ThreadHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val arrow: ImageView = view.findViewById(R.id.thread_arrow)
        private val name: TextView = view.findViewById(R.id.thread_name)
        private val state: TextView = view.findViewById(R.id.thread_state)
        private val pause: ImageView = view.findViewById(R.id.thread_pause)

        init {
            view.setOnClickListener { (items.getOrNull(bindingAdapterPosition) as? Item.Thread)?.let { onThread(it.info) } }
            pause.setOnClickListener { (items.getOrNull(bindingAdapterPosition) as? Item.Thread)?.let { onPause(it.info) } }
        }

        fun bind(item: Item.Thread) {
            val context = itemView.context
            arrow.rotation = if (item.open) 90f else 0f
            name.text = threadLabel(item.info)
            state.text = stateLabel(item.info.state)
            state.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (item.info.state == DebugThreadState.STOPPED) R.color.editor_debug_state_paused else R.color.editor_debug_state_running,
                ),
            )
            pause.visibility = if (item.info.state == DebugThreadState.RUNNING) View.VISIBLE else View.GONE
        }
    }

    private inner class FrameHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val function: TextView = view.findViewById(R.id.frame_function)
        private val location: TextView = view.findViewById(R.id.frame_location)

        init {
            view.setOnClickListener { (items.getOrNull(bindingAdapterPosition) as? Item.Frame)?.let { onFrame(it.threadId, it.frame) } }
        }

        fun bind(item: Item.Frame) {
            val context = itemView.context
            function.text = item.frame.functionName
            location.text = "${org.autojs.autojs.pio.PFiles.getName(item.frame.sourceName)}:${item.frame.line}"
            val dim = item.frame.internal
            function.alpha = if (dim) 0.45f else 1f
            location.alpha = if (dim) 0.45f else 1f
            function.setTypeface(Typeface.MONOSPACE, if (item.selected) Typeface.BOLD else Typeface.NORMAL)
            itemView.setBackgroundColor(if (item.selected) ContextCompat.getColor(context, R.color.editor_debug_selected_row) else 0)
        }
    }

    private inner class MessageHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val function: TextView = view.findViewById(R.id.frame_function)
        private val location: TextView = view.findViewById(R.id.frame_location)

        fun bind(item: Item.Message) {
            function.text = item.text
            function.alpha = 0.6f
            function.setTypeface(Typeface.DEFAULT, Typeface.ITALIC)
            location.text = ""
            itemView.isClickable = false
        }
    }

}

/**
 * The breakpoint page of the debug panel (3-Probe Debugger ROADMAP P8.4): the breakpoints by file, each with enabled, its
 * kind, the line, its condition, hit count or log message and what the debugger made of it. The data breakpoints of the
 * session come first in a group of their own (P10.2e): each with enabled, where it watches, its condition and hit count and
 * what the debugger made of it; a tap edits it.
 * zh-CN: 调试面板的断点页 (3-Probe Debugger ROADMAP P8.4): 按文件列出断点, 每个断点带启用状态, 类别, 行号, 条件, 命中次数或日志消息, 以及调试器的校验结果.
 * 本次会话的数据断点单独成组排在最前 (P10.2e): 每个带启用状态, 监视位置, 条件与命中次数, 以及调试器的校验结果; 点按即编辑.
 */
class DebugBreakpointsAdapter(
    private val onOpen: (String, EditorBreakpointSpec) -> Unit,
    private val onEnabled: (String, EditorBreakpointSpec, Boolean) -> Unit,
    private val onEdit: (String, EditorBreakpointSpec) -> Unit,
    private val onRemove: (String, EditorBreakpointSpec) -> Unit,
    private val onDataEnabled: (EditorDataBreakpointSpec, Boolean) -> Unit = { _, _ -> },
    private val onDataEdit: (EditorDataBreakpointSpec) -> Unit = {},
    private val onDataRemove: (EditorDataBreakpointSpec) -> Unit = {},
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed class Item {
        data class File(val source: String, val title: String) : Item()
        data class Breakpoint(val source: String, val spec: EditorBreakpointSpec, val title: CharSequence, val detail: CharSequence?, val error: Boolean, val hit: Boolean) : Item()

        /** The title of the data breakpoints (P10.2e). zh-CN: 数据断点组的标题 (P10.2e). */
        data class DataGroup(val title: String, val subtitle: String) : Item()

        /** A data breakpoint (P10.2e). zh-CN: 一个数据断点 (P10.2e). */
        data class DataBreakpoint(val spec: EditorDataBreakpointSpec, val detail: CharSequence?, val error: Boolean, val hit: Boolean) : Item()
    }

    var items: List<Item> = emptyList()
        private set

    @Suppress("NotifyDataSetChanged")
    fun submit(items: List<Item>) {
        this.items = items
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun getItemViewType(position: Int) = when (items[position]) {
        is Item.File, is Item.DataGroup -> 0
        is Item.Breakpoint, is Item.DataBreakpoint -> 1
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) FileHolder(inflater.inflate(R.layout.item_editor_debug_header, parent, false))
        else BreakpointHolder(inflater.inflate(R.layout.item_editor_debug_breakpoint, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.File -> (holder as FileHolder).bind(item.title, item.source)
            is Item.DataGroup -> (holder as FileHolder).bind(item.title, item.subtitle)
            is Item.Breakpoint -> (holder as BreakpointHolder).bind(item)
            is Item.DataBreakpoint -> (holder as BreakpointHolder).bind(item)
        }
    }

    private class FileHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(R.id.header_title)
        private val subtitle: TextView = view.findViewById(R.id.header_subtitle)

        fun bind(titleText: String, subtitleText: String) {
            title.text = titleText
            subtitle.text = subtitleText
            itemView.isClickable = false
        }
    }

    private inner class BreakpointHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val enabled: CheckBox = view.findViewById(R.id.breakpoint_enabled)
        private val kind: ImageView = view.findViewById(R.id.breakpoint_kind)
        private val title: TextView = view.findViewById(R.id.breakpoint_title)
        private val detail: TextView = view.findViewById(R.id.breakpoint_detail)
        private var binding = false

        private fun item() = items.getOrNull(bindingAdapterPosition)

        init {
            view.setOnClickListener {
                when (val item = item()) {
                    is Item.Breakpoint -> onOpen(item.source, item.spec)
                    is Item.DataBreakpoint -> onDataEdit(item.spec)
                    else -> Unit
                }
            }
            view.findViewById<View>(R.id.breakpoint_edit).setOnClickListener {
                when (val item = item()) {
                    is Item.Breakpoint -> onEdit(item.source, item.spec)
                    is Item.DataBreakpoint -> onDataEdit(item.spec)
                    else -> Unit
                }
            }
            view.findViewById<View>(R.id.breakpoint_remove).setOnClickListener {
                when (val item = item()) {
                    is Item.Breakpoint -> onRemove(item.source, item.spec)
                    is Item.DataBreakpoint -> onDataRemove(item.spec)
                    else -> Unit
                }
            }
            enabled.setOnCheckedChangeListener { _, checked ->
                if (binding) return@setOnCheckedChangeListener
                when (val item = item()) {
                    is Item.Breakpoint -> onEnabled(item.source, item.spec, checked)
                    is Item.DataBreakpoint -> onDataEnabled(item.spec, checked)
                    else -> Unit
                }
            }
        }

        fun bind(item: Item.Breakpoint) {
            bindRow(
                item.spec.enabled,
                when {
                    item.spec.isLogpoint -> R.drawable.ic_editor_breakpoint_logpoint
                    item.spec.isConditional -> R.drawable.ic_editor_breakpoint_conditional
                    else -> R.drawable.ic_editor_breakpoint
                },
                item.title, Typeface.DEFAULT, item.detail, item.error, item.hit,
            )
        }

        fun bind(item: Item.DataBreakpoint) {
            bindRow(
                item.spec.enabled,
                if (item.spec.isConditional) R.drawable.ic_editor_breakpoint_data_conditional else R.drawable.ic_editor_breakpoint_data,
                item.spec.description, Typeface.MONOSPACE, item.detail, item.error, item.hit,
            )
        }

        private fun bindRow(isEnabled: Boolean, icon: Int, titleText: CharSequence, face: Typeface, detailText: CharSequence?, error: Boolean, hit: Boolean) {
            val context = itemView.context
            binding = true
            enabled.isChecked = isEnabled
            binding = false
            kind.setImageResource(icon)
            kind.alpha = if (isEnabled) 1f else 0.35f
            title.text = titleText
            title.setTypeface(face, if (hit) Typeface.BOLD else Typeface.NORMAL)
            detail.text = detailText
            detail.visibility = if (detailText.isNullOrEmpty()) View.GONE else View.VISIBLE
            detail.setTextColor(ContextCompat.getColor(context, if (error) R.color.editor_debug_error else R.color.text_color_secondary))
            itemView.setBackgroundColor(if (hit) ContextCompat.getColor(context, R.color.editor_debug_selected_row) else 0)
        }
    }

}
