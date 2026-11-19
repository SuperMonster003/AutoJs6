package org.autojs.autojs.ui.edit.debug

import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import androidx.core.content.ContextCompat
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.debug.BreakpointInfo
import org.autojs.autojs.core.debug.BreakpointProblem
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointTarget
import org.autojs.autojs.core.debug.DebugFrameInfo
import org.autojs.autojs.core.debug.DebugScopeKind
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugThreadRole
import org.autojs.autojs.core.debug.DebugThreadState
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.core.debug.StopReason
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.io.File

/**
 * Fills the debug panel of the editor from [EditorDebugger] (3-Probe Debugger ROADMAP P8.1 - P8.4): the summary row, the
 * variable tree of the selected frame (P8.2), the watch expressions with the value under the cursor first (P8.2), the threads
 * with the frames of stopped ones (P8.3), and the breakpoints of [EditorBreakpointStore] with what the debugger made of them
 * (P8.4). It keeps the state on the main thread; every read of the script goes through the debugger, off the main thread.
 *
 * Data breakpoints (P10.2e) start from the menu of a variable ("Pause when value changes..."), live in [dataBreakpoints] for
 * this session only (never in the store), show as a group of their own on the breakpoint page, and a stop for one names the
 * location, its new value and the line of the write in the summary row.
 *
 * zh-CN: 根据 [EditorDebugger] 填充编辑器调试面板 (3-Probe Debugger ROADMAP P8.1 - P8.4): 摘要行, 所选帧的变量树 (P8.2), 监视表达式 (光标处的值在最前, P8.2),
 * 线程及已停下线程的帧 (P8.3), 以及 [EditorBreakpointStore] 中的断点与调试器的校验结果 (P8.4). 状态保存在主线程上; 对脚本的每次读取都经由调试器, 不在主线程上进行.
 *
 * 数据断点 (P10.2e) 从变量的菜单 ("值改变时暂停...") 添加, 只在本次会话的 [dataBreakpoints] 中 (不进存储), 在断点页单独成组; 因数据断点停下时摘要行写明
 * 被写入的位置, 新值与写入所在的行.
 */
class EditorDebugPanelController(
    private val context: Context,
    val panel: EditorDebugPanel,
    private val debugger: EditorDebugger,
    private val store: EditorBreakpointStore,
    private val host: Host,
) : EditorBreakpointStore.Listener {

    /** The editor side of the panel. zh-CN: 面板对应的编辑器一方. */
    interface Host {

        /**
         * Shows [source] in the editor ([text] when it is not the started source, which then shows read-only), goes to [line]
         * (1-based) and marks [executionLine] (1-based, 0 for none) as the line the script is at.
         * zh-CN: 在编辑器中显示 [source] (不是所启动的源时给出 [text], 此时只读显示), 跳到第 [line] 行 (从 1 开始), 并把 [executionLine] (从 1 开始, 0 为无)
         * 标为脚本所在的行.
         */
        fun showLocation(source: String, line: Int, text: String?, executionLine: Int)

        /** The selected thread is stopped (steps and resume apply) or not. zh-CN: 所选线程已停下 (可单步与继续) 或未停下. */
        fun onSelectionStopped(stopped: Boolean)

        /** Opens the dialog that runs code in the selected frame. zh-CN: 打开在所选帧中运行代码的对话框. */
        fun openExecuteDialog()
    }

    private var stop: EditorDebugger.Stop? = null
    private var ended = false
    private var threads: List<DebugThreadInfo> = emptyList()
    private val frames = HashMap<Int, List<DebugFrameInfo>>()
    private val openThreads = HashSet<Int>()
    private var selectedThread: Int? = null
    private var selectedFrame: Int? = null
    private var watchExpressions: MutableList<String> = ArrayList()
    private var cursorExpression: String? = null
    private var autoExpansions = 0

    /** The variables of the selected frame. zh-CN: 所选帧的变量. */
    val variables = DebugVariableTree().apply {
        expandedKeys += "scope:${DebugScopeKind.LOCALS.key}"
        expandedKeys += "scope:${DebugScopeKind.CLOSURE.key}"
    }

    /** The watch expressions (the value under the cursor first). zh-CN: 监视表达式 (光标处的值在最前). */
    val watches = DebugVariableTree()

    val variablesAdapter = DebugTreeAdapter(::onTreeClick, { onTreeLongClick(variables, it) }, ::labelOf)
    val watchesAdapter = DebugTreeAdapter(::onWatchClick, { onTreeLongClick(watches, it) }, ::labelOf)
    val threadsAdapter = DebugThreadsAdapter(::onThreadClick, ::onPauseClick, ::onFrameClick, ::threadLabel, ::stateLabel)
    val breakpointsAdapter = DebugBreakpointsAdapter(
        ::openBreakpoint, ::enableBreakpoint, ::editBreakpoint, ::removeBreakpoint,
        ::enableDataBreakpoint, ::editDataBreakpoint, ::removeDataBreakpoint,
    )

    /** The data breakpoints of this session (P10.2e). zh-CN: 本次会话的数据断点 (P10.2e). */
    val dataBreakpoints = EditorDataBreakpoints()

    /** The started source, the key of the watch expressions. zh-CN: 所启动的源, 监视表达式的键. */
    private val startedSource: String? get() = debugger.startedSource

    init {
        bindViews()
        // The panel builds its views again when the editor turns light or dark (T288). zh-CN: 编辑器在亮暗之间切换时面板重建视图 (T288).
        panel.onRebuilt = {
            bindViews()
            renderSummary()
        }
        panel.openLevel = store.panelLevel
        panel.onLevelSettled = { if (it != DebugPanelLevel.SUMMARY) store.panelLevel = it }
        panel.onTabSelected = { tab -> if (tab == EditorDebugPanel.Tab.CALL_STACK) loadThreads() }
    }

    private fun bindViews() {
        panel.variablesView.adapter = variablesAdapter
        panel.watchesView.adapter = watchesAdapter
        panel.threadsView.adapter = threadsAdapter
        panel.breakpointsView.adapter = breakpointsAdapter
        panel.addWatchButton.setOnClickListener { askWatch(null) }
        panel.executeButton.setOnClickListener { host.openExecuteDialog() }
    }

    /** Debugging started: the panel shows at the last open height. zh-CN: 调试已开始: 面板以上次展开的高度显示. */
    fun start() {
        store.addListener(this)
        watchExpressions = startedSource?.let { store.watches(it).toMutableList() } ?: ArrayList()
        panel.showPanel(store.panelLevel)
        renderSummary()
        renderVariables()
        renderWatches()
        renderThreads()
        renderBreakpoints()
    }

    /**
     * The document was edited while debugging and its lines moved (T285): the stop and the call stack follow.
     * zh-CN: 调试期间文档被编辑且行发生移动 (T285): 停顿与调用栈随之移动.
     */
    fun onLinesMoved(map: EditorLineMap) {
        val stop = stop
        if (stop != null && DebugSourceNames.normalize(stop.sourceName) == startedSource?.let(DebugSourceNames::normalize)) {
            val line = map.map(stop.line - 1) + 1
            if (line >= 1 && line != stop.line) {
                this.stop = EditorDebugger.Stop(
                    stop.sourceName, line, stop.sourceText, stop.message, stop.threadId, stop.reason, stop.conditionError, stop.frameId, stop.dataBreakpoint,
                )
            }
        }
        renderSummary()
        if (panel.currentTab == EditorDebugPanel.Tab.CALL_STACK) loadThreads()
    }

    /** Debugging ended: the panel hides. zh-CN: 调试已结束: 面板隐藏. */
    fun stop() {
        store.removeListener(this)
        panel.onRebuilt = null
        panel.hidePanel()
    }

    // region Events of the debugger. zh-CN: 调试器事件.

    fun onStopped(stop: EditorDebugger.Stop) {
        this.stop = stop
        ended = false
        frames.clear()
        selectedThread = stop.threadId.takeIf { it > 0 }
        selectedFrame = stop.frameId.takeIf { it > 0 }
        selectedThread?.let { openThreads += it }
        autoExpansions = 0
        stop.conditionError?.let { ViewUtils.showToast(context, context.getString(R.string.text_editor_debug_panel_condition_error, it), true) }
        renderSummary()
        loadThreads()
        selectedThread?.let { loadFrames(it) }
        loadVariables()
        refreshWatches()
        // An array element waits for a stopped thread to be watched (P10.2e). zh-CN: 数组元素要等到有线程停下才能监视 (P10.2e).
        if (dataBreakpoints.waitsForStop) sendDataBreakpoints() else renderBreakpoints()
        host.onSelectionStopped(true)
    }

    fun onContinued() {
        stop = null
        frames.clear()
        selectedThread = null
        selectedFrame = null
        variables.roots.clear()
        watches.roots.forEach { it.children = null; it.expanded = false }
        renderSummary()
        renderVariables()
        refreshWatches()
        renderThreads()
        renderBreakpoints()
        host.onSelectionStopped(false)
        if (panel.currentTab == EditorDebugPanel.Tab.CALL_STACK) loadThreads()
    }

    fun onThreadsChanged() {
        if (!ended) loadThreads()
    }

    fun onTargetExited() {
        ended = true
        threads = emptyList()
        renderSummary()
        renderThreads()
    }

    fun onBreakpointsVerified(@Suppress("UNUSED_PARAMETER") source: String) = renderBreakpoints()

    /** The data breakpoint [info] no longer watches (P10.2e). zh-CN: 数据断点 [info] 不再监视 (P10.2e). */
    fun onDataBreakpointChanged(info: DataBreakpointInfo) {
        if (dataBreakpoints.changed(info)) renderBreakpoints()
    }

    /** Breakpoints of [source] changed in the store: the debugger gets them, the list shows them. zh-CN: 存储中 [source] 的断点有变化: 下发给调试器, 并在列表中显示. */
    override fun onBreakpointsChanged(source: String) {
        debugger.setBreakpoints(source, store.breakpoints(source).filter { it.enabled }.map { it.toRequest() })
        renderBreakpoints()
    }

    /** The cursor of the editor is on [expression] (null for none): its value shows first on the watch page. zh-CN: 编辑器光标位于 [expression] (没有时为 null): 其值显示在监视页最前. */
    fun showCursorValue(expression: String?) {
        cursorExpression = expression?.takeIf { it.isNotBlank() }
        refreshWatches(onlyCursor = true)
    }

    // endregion

    // region Summary row. zh-CN: 摘要行.

    private fun renderSummary() {
        val stop = stop
        val color: Int
        when {
            ended -> {
                panel.title.setText(R.string.text_editor_debug_panel_ended)
                panel.subtitle.text = startedSource?.let(PFiles::getName).orEmpty()
                color = R.color.text_color_secondary
            }
            stop == null -> {
                panel.title.setText(R.string.text_editor_debug_panel_running)
                panel.subtitle.text = startedSource?.let(PFiles::getName).orEmpty()
                color = R.color.editor_debug_state_running
            }
            else -> {
                panel.title.text = context.getString(R.string.text_editor_debug_panel_paused_at, PFiles.getName(stop.sourceName), stop.line)
                val thread = threads.firstOrNull { it.id == stop.threadId }?.let(::threadLabel) ?: "#${stop.threadId}"
                val data = stop.dataBreakpoint
                panel.subtitle.text = if (data == null) {
                    context.getString(R.string.text_editor_debug_panel_stop_detail, thread, reasonLabel(stop.reason))
                } else {
                    // The change first: the row has one line (P10.2e). zh-CN: 改变的内容在前: 该行只有一行 (P10.2e).
                    context.getString(R.string.text_editor_debug_panel_data_stop_detail, EditorDataBreakpointTexts.reason(data, stop.sourceName, ::text), thread)
                }
                color = R.color.editor_debug_state_paused
            }
        }
        panel.stateIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(panel.uiContext, color))
    }

    private fun text(id: Int, args: Array<out Any>): String = context.getString(id, *args)

    private fun reasonLabel(reason: StopReason?): String = context.getString(
        when (reason) {
            StopReason.BREAKPOINT -> R.string.text_editor_debug_reason_breakpoint
            StopReason.STEP -> R.string.text_editor_debug_reason_step
            StopReason.PAUSE -> R.string.text_editor_debug_reason_pause
            StopReason.ENTRY -> R.string.text_editor_debug_reason_entry
            StopReason.EXCEPTION -> R.string.text_editor_debug_reason_exception
            StopReason.DEBUGGER_STATEMENT -> R.string.text_editor_debug_reason_debugger_statement
            null -> R.string.text_editor_debug_reason_breakpoint
        },
    )

    /** "Java name (role)", the role in the language of the app (T47). zh-CN: "Java 名称 (角色)", 角色用应用的语言 (T47). */
    fun threadLabel(info: DebugThreadInfo): String {
        val role = context.getString(
            when (info.role) {
                DebugThreadRole.MAIN -> R.string.text_editor_debug_thread_role_main
                DebugThreadRole.UI -> R.string.text_editor_debug_thread_role_ui
                DebugThreadRole.WORKER -> R.string.text_editor_debug_thread_role_worker
                DebugThreadRole.OTHER -> R.string.text_editor_debug_thread_role_other
            },
        )
        return "${info.javaName} ($role)"
    }

    private fun stateLabel(state: DebugThreadState): String = context.getString(
        when (state) {
            DebugThreadState.STOPPED -> R.string.text_editor_debug_thread_state_paused
            DebugThreadState.RUNNING -> R.string.text_editor_debug_thread_state_running
            DebugThreadState.RUNNING_BLOCKED -> R.string.text_editor_debug_thread_state_blocked
        },
    )

    // endregion

    // region Variables (P8.2). zh-CN: 变量 (P8.2).

    private fun loadVariables() {
        variables.roots.clear()
        val frame = selectedFrame
        if (frame == null) {
            renderVariables()
            return
        }
        renderVariables(loading = true)
        debugger.scopes(frame) { scopes, error ->
            if (frame != selectedFrame) return@scopes
            variables.roots.clear()
            if (scopes == null) {
                variables.roots += DebugTreeNode("!error", DebugTreeNode.Kind.MESSAGE, 0, error.orEmpty(), isError = true)
            } else {
                scopes.forEach { variables.roots += DebugVariableTree.scopeNode(it, scopeLabel(it.kind)) }
            }
            renderVariables()
            expandPending(variables)
        }
    }

    private fun scopeLabel(kind: DebugScopeKind) = context.getString(
        when (kind) {
            DebugScopeKind.LOCALS -> R.string.text_editor_debug_scope_locals
            DebugScopeKind.CLOSURE -> R.string.text_editor_debug_scope_closure
            DebugScopeKind.GLOBAL -> R.string.text_editor_debug_scope_global
        },
    )

    private fun labelOf(node: DebugTreeNode): CharSequence = when (node.kind) {
        DebugTreeNode.Kind.MORE -> context.getString(R.string.text_editor_debug_panel_load_more)
        DebugTreeNode.Kind.VARIABLE, DebugTreeNode.Kind.WATCH -> context.getString(R.string.text_editor_debug_panel_loading)
        else -> node.name
    }

    private fun renderVariables(loading: Boolean = false) {
        variablesAdapter.submit(variables.rows())
        panel.setEmptyText(
            EditorDebugPanel.Tab.VARIABLES,
            when {
                variables.roots.isNotEmpty() -> null
                loading -> context.getString(R.string.text_editor_debug_panel_loading)
                ended -> context.getString(R.string.text_editor_debug_panel_ended)
                else -> context.getString(R.string.text_editor_debug_panel_not_paused)
            },
        )
    }

    private fun treeOf(node: DebugTreeNode) = if (watches.roots.any { it === node } || watches.parentOf(node) != null) watches else variables

    private fun onTreeClick(node: DebugTreeNode) {
        val tree = treeOf(node)
        when {
            node.kind == DebugTreeNode.Kind.MORE -> load(tree, node, DebugTreeLoad(node.reference, node.filter, node.start, node.count))
            node.expandable -> if (node.expanded) {
                tree.collapse(node)
                render(tree)
            } else expand(tree, node)
            node.kind == DebugTreeNode.Kind.VARIABLE || node.kind == DebugTreeNode.Kind.WATCH -> showValue(node)
        }
    }

    private fun onWatchClick(node: DebugTreeNode) = onTreeClick(node)

    /** Expands [node] of [tree], loading its children when needed. zh-CN: 展开 [tree] 中的 [node], 需要时加载其子项. */
    fun expand(tree: DebugVariableTree, node: DebugTreeNode) {
        val load = tree.expand(node)
        render(tree)
        if (load != null) load(tree, node, load)
    }

    private fun load(tree: DebugVariableTree, node: DebugTreeNode, load: DebugTreeLoad) {
        if (node.kind == DebugTreeNode.Kind.MORE) node.loading = true
        debugger.variables(load) { list, error ->
            if (list == null) tree.failed(node, error.orEmpty()) else tree.loaded(node, load, list)
            render(tree)
            expandPending(tree)
        }
    }

    // Opens again the rows the user had open at the last stop, a bounded number per stop.
    // zh-CN: 重新展开用户在上一次停顿时展开过的行, 每次停顿有数量上限.
    private fun expandPending(tree: DebugVariableTree) {
        for (node in tree.pendingExpansions()) {
            if (autoExpansions >= MAX_AUTO_EXPANSIONS) return
            autoExpansions++
            expand(tree, node)
        }
    }

    private fun render(tree: DebugVariableTree) = if (tree === watches) renderWatches() else renderVariables()

    private fun showValue(node: DebugTreeNode) {
        val value = node.value ?: return
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(node.name)
                .content(value)
                .neutralText(R.string.text_copy_value)
                .neutralColor(EditorDebugDialogColors.button())
                .onNeutral { _, _ -> copyValue(node) }
                .positiveText(R.string.dialog_button_dismiss)
                .positiveColor(EditorDebugDialogColors.button())
                .build()
        }
    }

    private fun onTreeLongClick(tree: DebugVariableTree, node: DebugTreeNode) {
        if (node.kind != DebugTreeNode.Kind.VARIABLE && node.kind != DebugTreeNode.Kind.WATCH) return
        val actions = ArrayList<Pair<Int, () -> Unit>>()
        actions += R.string.text_copy_value to { copyValue(node) }
        if (node.kind == DebugTreeNode.Kind.VARIABLE && !node.readOnly && node.parentReference > 0 && stop != null) {
            actions += R.string.text_editor_debug_panel_set_value to { askValue(tree, node) }
        }
        // Any variable of a container may be asked; the debugger says when it cannot be watched (P10.2e).
        // zh-CN: 容器中的任何变量都可以询问; 不能监视时由调试器说明原因 (P10.2e).
        if (node.kind == DebugTreeNode.Kind.VARIABLE && node.parentReference > 0 && stop != null) {
            actions += R.string.text_editor_data_breakpoint_add to { askDataBreakpoint(node) }
        }
        val expression = node.evaluateName
        if (tree === watches && node.depth == 0 && node.key != CURSOR_KEY) {
            actions += R.string.text_editor_debug_panel_edit_watch to { askWatch(node.name) }
            actions += R.string.text_editor_debug_panel_remove_watch to { removeWatch(node.name) }
        } else if (expression != null) {
            actions += R.string.text_editor_debug_panel_add_to_watch to { addWatch(expression) }
            actions += R.string.text_editor_debug_panel_copy_expression to { copy(expression) }
        }
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(node.name)
                .items(actions.map { context.getString(it.first) })
                .itemsCallback { dialog, _, position, _ ->
                    dialog.dismiss()
                    actions.getOrNull(position)?.second?.invoke()
                }
                .build()
        }
    }

    // The whole value when the variable can be read again (a clipboard evaluation is not cut), else the value shown.
    // zh-CN: 变量可再次读取时复制完整值 (剪贴板求值不截断), 否则复制显示的值.
    private fun copyValue(node: DebugTreeNode) {
        val expression = node.evaluateName
        val shown = node.value.orEmpty()
        if (expression == null || stop == null || node.isError) {
            copy(shown)
            return
        }
        debugger.evaluateValue(expression, EvaluateContext.CLIPBOARD) { result, _ ->
            copy(result?.result ?: shown)
        }
    }

    private fun copy(text: String) {
        ClipboardUtils.setClip(context, text)
        ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
    }

    private fun askValue(tree: DebugVariableTree, node: DebugTreeNode) {
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(context.getString(R.string.text_editor_debug_panel_set_value_of, node.name))
                .inputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                .input(context.getString(R.string.text_editor_debug_panel_set_value_hint), node.value.orEmpty()) { _, input ->
                    setValue(tree, node, input.toString())
                }
                .negativeText(R.string.dialog_button_cancel)
                .negativeColor(EditorDebugDialogColors.button())
                .positiveText(R.string.dialog_button_confirm)
                .positiveColor(EditorDebugDialogColors.button())
                .build()
        }
    }

    /** Sets the variable [node] to the value of [expression] (P8.2). zh-CN: 把变量 [node] 设为 [expression] 的值 (P8.2). */
    fun setValue(tree: DebugVariableTree, node: DebugTreeNode, expression: String) {
        if (expression.isBlank()) return
        debugger.setVariable(node.parentReference, node.name, expression) { variable, error ->
            if (variable == null) {
                ViewUtils.showToast(context, context.getString(R.string.text_editor_debug_panel_set_value_failed, error.orEmpty()), true)
                return@setVariable
            }
            node.value = variable.value
            node.type = variable.type
            node.reference = variable.variablesReference
            node.namedCount = variable.namedVariables
            node.indexedCount = variable.indexedVariables
            node.children = null
            node.expanded = false
            render(tree)
            refreshWatches()
        }
    }

    // endregion

    // region Watch (P8.2). zh-CN: 监视 (P8.2).

    private fun askWatch(old: String?) {
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(if (old == null) R.string.text_editor_debug_panel_add_watch else R.string.text_editor_debug_panel_edit_watch)
                .inputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                .input(context.getString(R.string.text_variable_or_expr), old.orEmpty()) { _, input ->
                    val expression = input.toString().trim()
                    if (old == null) addWatch(expression) else replaceWatch(old, expression)
                }
                .negativeText(R.string.dialog_button_cancel)
                .negativeColor(EditorDebugDialogColors.button())
                .positiveText(R.string.dialog_button_confirm)
                .positiveColor(EditorDebugDialogColors.button())
                .build()
        }
    }

    /** Adds the watch expression [expression] (kept with the started file). zh-CN: 添加监视表达式 [expression] (随所启动的文件保存). */
    fun addWatch(expression: String) {
        if (expression.isEmpty() || expression in watchExpressions) {
            panel.showTab(EditorDebugPanel.Tab.WATCH)
            return
        }
        watchExpressions += expression
        saveWatches()
        refreshWatches()
        panel.showTab(EditorDebugPanel.Tab.WATCH)
    }

    fun removeWatch(expression: String) {
        if (!watchExpressions.remove(expression)) return
        saveWatches()
        refreshWatches()
    }

    private fun replaceWatch(old: String, expression: String) {
        val at = watchExpressions.indexOf(old)
        if (at < 0) return
        if (expression.isEmpty()) watchExpressions.removeAt(at)
        else if (expression != old && expression !in watchExpressions) watchExpressions[at] = expression
        saveWatches()
        refreshWatches()
    }

    /** The watch expressions in order. zh-CN: 按顺序的监视表达式. */
    val watchList: List<String> get() = watchExpressions.toList()

    private fun saveWatches() {
        startedSource?.let { store.setWatches(it, watchExpressions) }
    }

    // Rebuilds the rows of the watch page and evaluates them in the selected frame while a thread is stopped.
    // zh-CN: 重建监视页的行; 有线程停下时在所选帧中对它们求值.
    private fun refreshWatches(onlyCursor: Boolean = false) {
        val previous = watches.roots.associateBy { it.key }
        val cursor = cursorExpression
        val roots = ArrayList<DebugTreeNode>()
        if (cursor != null) roots += previous[CURSOR_KEY]?.takeIf { onlyCursor.not() && it.name == cursor }
            ?: DebugVariableTree.watchNode(CURSOR_KEY, cursor, null, null).also { it.loading = stop != null }
        watchExpressions.forEach { expression ->
            val key = "watch:$expression"
            roots += if (onlyCursor) previous[key] ?: DebugVariableTree.watchNode(key, expression, null, null)
            else DebugVariableTree.watchNode(key, expression, null, null).also { it.loading = stop != null }
        }
        watches.roots.clear()
        watches.roots += roots
        watchesAdapter.cursorKey = CURSOR_KEY
        renderWatches()
        if (stop == null) return
        roots.forEach { node ->
            if (onlyCursor && node.key != CURSOR_KEY) return@forEach
            val context = if (node.key == CURSOR_KEY) EvaluateContext.HOVER else EvaluateContext.WATCH
            val asked = selectedFrame
            debugger.evaluateValue(node.name, context) { result, error ->
                if (asked != selectedFrame) return@evaluateValue
                val at = watches.roots.indexOfFirst { it === node }
                if (at < 0) return@evaluateValue
                watches.roots[at] = DebugVariableTree.watchNode(node.key, node.name, result, if (result == null) error.orEmpty() else null)
                renderWatches()
                expandPending(watches)
            }
        }
    }

    private fun renderWatches() {
        watchesAdapter.submit(watches.rows())
        panel.setEmptyText(
            EditorDebugPanel.Tab.WATCH,
            if (watches.roots.isEmpty()) context.getString(R.string.text_editor_debug_panel_no_watches) else null,
        )
    }

    /** The row of the value under the cursor, or null. zh-CN: 光标处值所在的行, 没有时为 null. */
    val cursorRow: DebugTreeNode? get() = watches.roots.firstOrNull { it.key == CURSOR_KEY }

    // endregion

    // region Call stack and threads (P8.3). zh-CN: 调用栈与线程 (P8.3).

    private fun loadThreads() {
        debugger.threads { list, _ ->
            threads = list?.sortedBy { it.id } ?: return@threads
            renderThreads()
            renderSummary()
        }
    }

    private fun loadFrames(threadId: Int, select: Boolean = false) {
        debugger.frames(threadId) { page, error ->
            if (page == null) {
                frames.remove(threadId)
                if (error != null) renderThreads()
                return@frames
            }
            frames[threadId] = page.frames
            if (select) page.frames.firstOrNull()?.let { selectFrame(threadId, it) }
            renderThreads()
        }
    }

    private fun renderThreads() {
        val items = ArrayList<DebugThreadsAdapter.Item>()
        threads.forEach { info ->
            val open = info.id in openThreads
            items += DebugThreadsAdapter.Item.Thread(info, open)
            if (!open) return@forEach
            if (info.state != DebugThreadState.STOPPED) {
                items += DebugThreadsAdapter.Item.Message(stateLabel(info.state))
                return@forEach
            }
            val list = frames[info.id]
            if (list == null) {
                items += DebugThreadsAdapter.Item.Message(context.getString(R.string.text_editor_debug_panel_loading))
                return@forEach
            }
            list.forEach { frame ->
                items += DebugThreadsAdapter.Item.Frame(info.id, frame, info.id == selectedThread && frame.id == selectedFrame)
            }
        }
        threadsAdapter.submit(items)
        panel.setEmptyText(
            EditorDebugPanel.Tab.CALL_STACK,
            when {
                items.isNotEmpty() -> null
                ended -> context.getString(R.string.text_editor_debug_panel_ended)
                else -> context.getString(R.string.text_editor_debug_panel_no_threads)
            },
        )
    }

    private fun onThreadClick(info: DebugThreadInfo) {
        if (info.state == DebugThreadState.STOPPED && info.id != selectedThread) {
            openThreads += info.id
            val list = frames[info.id]
            if (list == null) loadFrames(info.id, select = true) else list.firstOrNull()?.let { selectFrame(info.id, it) }
            renderThreads()
            return
        }
        if (!openThreads.remove(info.id)) {
            openThreads += info.id
            if (info.state == DebugThreadState.STOPPED && frames[info.id] == null) loadFrames(info.id)
        }
        renderThreads()
    }

    private fun onPauseClick(info: DebugThreadInfo) {
        debugger.pause(info.id)
    }

    private fun onFrameClick(threadId: Int, frame: DebugFrameInfo) = selectFrame(threadId, frame)

    /**
     * Shows [frame] of [threadId]: the editor goes to its line (another file shows read-only), the variables and watches are
     * read in it, steps go to that thread.
     * zh-CN: 显示 [threadId] 的帧 [frame]: 编辑器跳到其所在行 (其他文件只读显示), 变量与监视在该帧中读取, 单步作用于该线程.
     */
    fun selectFrame(threadId: Int, frame: DebugFrameInfo) {
        selectedThread = threadId
        selectedFrame = frame.id
        debugger.select(threadId, frame.id)
        autoExpansions = 0
        showSource(frame.sourceName, frame.line, frame.line)
        loadVariables()
        refreshWatches()
        renderThreads()
        host.onSelectionStopped(true)
    }

    // endregion

    // region Breakpoints (P8.4). zh-CN: 断点 (P8.4).

    private fun renderBreakpoints() {
        val items = ArrayList<DebugBreakpointsAdapter.Item>()
        // The data breakpoints of the session first, in a group of their own (P10.2e). zh-CN: 本次会话的数据断点单独成组, 排在最前 (P10.2e).
        if (!dataBreakpoints.isEmpty) {
            items += DebugBreakpointsAdapter.Item.DataGroup(
                context.getString(R.string.text_editor_data_breakpoints),
                context.getString(R.string.text_editor_data_breakpoints_hint),
            )
            val hitIds = stop?.dataBreakpoint?.breakpointIds.orEmpty()
            dataBreakpoints.list.forEach { entry ->
                val (detail, error) = dataDetailOf(entry)
                val hit = entry.info?.id?.let { it in hitIds } == true
                items += DebugBreakpointsAdapter.Item.DataBreakpoint(entry.spec, detail, error, hit)
            }
        }
        store.sources(startedSource).forEach { source ->
            val specs = store.breakpoints(source)
            if (specs.isEmpty()) return@forEach
            items += DebugBreakpointsAdapter.Item.File(source, PFiles.getName(source))
            val requests = debugger.breakpointRequests(source)
            val infos = debugger.breakpointInfos(source)
            specs.forEach { spec ->
                val at = requests.indexOfFirst { it.line == spec.line }
                val info = if (spec.enabled && at >= 0 && at < infos.size) infos[at] else null
                val (detail, error) = detailOf(spec, info)
                val hit = stop?.let { it.sourceName == source && (it.line == spec.line || it.line == info?.line) } == true
                items += DebugBreakpointsAdapter.Item.Breakpoint(source, spec, context.getString(R.string.text_editor_breakpoint_line, spec.line), detail, error, hit)
            }
        }
        breakpointsAdapter.submit(items)
        panel.setEmptyText(
            EditorDebugPanel.Tab.BREAKPOINTS,
            if (items.isEmpty()) context.getString(R.string.text_editor_debug_panel_no_breakpoints) else null,
        )
    }

    private fun detailOf(spec: EditorBreakpointSpec, info: BreakpointInfo?): Pair<String?, Boolean> {
        val parts = ArrayList<String>()
        if (!spec.enabled) parts += context.getString(R.string.text_editor_breakpoint_disabled)
        spec.logMessage?.let { parts += context.getString(R.string.text_editor_breakpoint_log_value, it) }
        spec.condition?.let { parts += context.getString(R.string.text_editor_breakpoint_condition_value, it) }
        spec.hitCondition?.let { parts += context.getString(R.string.text_editor_breakpoint_hit_value, it) }
        var error = false
        // A line that came in after the run started: the breakpoint takes effect in the next run (T285).
        // zh-CN: 运行开始后新增的行: 断点在下次调试时生效 (T285).
        if (info?.id == EditorDebugger.UNSENT_ID) {
            parts += context.getString(R.string.text_editor_breakpoint_next_run)
            return parts.joinToString("; ") to false
        }
        when (info?.problem) {
            BreakpointProblem.PENDING -> parts += context.getString(R.string.text_editor_breakpoint_pending)
            BreakpointProblem.NO_CODE -> parts += context.getString(R.string.text_editor_breakpoint_no_code).also { error = true }
            BreakpointProblem.INVALID_CONDITION -> parts += context.getString(R.string.text_editor_breakpoint_invalid_condition, info.detail.orEmpty()).also { error = true }
            BreakpointProblem.INVALID_HIT_CONDITION -> parts += context.getString(R.string.text_editor_breakpoint_invalid_hit_condition).also { error = true }
            BreakpointProblem.INVALID_LOG_MESSAGE -> parts += context.getString(R.string.text_editor_breakpoint_invalid_log_message, info.detail.orEmpty()).also { error = true }
            null -> if (info != null && info.verified && info.line != spec.line) parts += context.getString(R.string.text_editor_breakpoint_moved, info.line)
        }
        return parts.joinToString("; ").ifEmpty { null } to error
    }

    private fun openBreakpoint(source: String, spec: EditorBreakpointSpec) {
        val execution = stop?.takeIf { it.sourceName == source && selectedFrame == it.frameId }?.line ?: 0
        showSource(source, spec.line, execution)
    }

    private fun enableBreakpoint(source: String, spec: EditorBreakpointSpec, enabled: Boolean) = store.setEnabled(source, spec.line, enabled)

    private fun editBreakpoint(source: String, spec: EditorBreakpointSpec) =
        EditorBreakpointDialogs.showEditor(context, store, source, spec.line, EditorBreakpointDialogs.Kind.BREAKPOINT, spec)

    private fun removeBreakpoint(source: String, spec: EditorBreakpointSpec) = store.remove(source, spec.line)

    // endregion

    // region Data breakpoints (P10.2e). zh-CN: 数据断点 (P10.2e).

    /**
     * Asks the debugger whether the variable [node] can be watched for writes, then opens the dialog of its data breakpoint
     * (a new one, or the one already set at that location), or says why it cannot be watched.
     * zh-CN: 询问调试器变量 [node] 能否被监视写入, 然后打开其数据断点的对话框 (新建, 或该位置已有的那个), 或说明不能监视的原因.
     */
    fun askDataBreakpoint(node: DebugTreeNode) {
        debugger.dataBreakpointInfo(node.parentReference, node.name) { target, error ->
            if (target == null) {
                ViewUtils.showToast(context, context.getString(R.string.text_editor_data_breakpoint_failed, error.orEmpty()), true)
                return@dataBreakpointInfo
            }
            val dataId = target.dataId
            if (dataId == null) {
                showUnwatchable(node.evaluateName ?: target.description, target)
                return@dataBreakpointInfo
            }
            val existing = dataBreakpoints.find(dataId)
            if (existing == null && dataBreakpoints.isFull) {
                ViewUtils.showToast(context, context.getString(R.string.text_editor_data_breakpoint_limit_reached, EditorDataBreakpoints.MAX), true)
                return@dataBreakpointInfo
            }
            openDataEditor(dataId, target.description, existing?.spec)
        }
    }

    private fun showUnwatchable(description: String, target: DataBreakpointTarget) {
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(context.getString(R.string.text_editor_data_breakpoint_unwatchable, description))
                .content(EditorDataBreakpointTexts.unwatchable(target.problem))
                .positiveText(R.string.dialog_button_dismiss)
                .positiveColor(EditorDebugDialogColors.button())
                .build()
        }
    }

    private fun openDataEditor(dataId: String, description: String, existing: EditorDataBreakpointSpec?) {
        EditorBreakpointDialogs.showDataEditor(
            context, dataId, description, existing,
            onSave = { spec ->
                if (!dataBreakpoints.put(spec)) {
                    ViewUtils.showToast(context, context.getString(R.string.text_editor_data_breakpoint_limit_reached, EditorDataBreakpoints.MAX), true)
                } else {
                    if (existing == null) ViewUtils.showToast(context, context.getString(R.string.text_editor_data_breakpoint_added, spec.description))
                    sendDataBreakpoints()
                }
            },
            onRemove = existing?.let { { removeDataBreakpoint(it) } },
        )
    }

    private fun editDataBreakpoint(spec: EditorDataBreakpointSpec) = openDataEditor(spec.dataId, spec.description, spec)

    private fun enableDataBreakpoint(spec: EditorDataBreakpointSpec, enabled: Boolean) {
        if (dataBreakpoints.setEnabled(spec.dataId, enabled)) sendDataBreakpoints()
    }

    private fun removeDataBreakpoint(spec: EditorDataBreakpointSpec) {
        if (dataBreakpoints.remove(spec.dataId)) sendDataBreakpoints()
    }

    // The whole table goes to the debugger; only the answer of the latest table is taken (T262). zh-CN: 整张表下发给调试器; 只采用最新一张表的答复 (T262).
    private fun sendDataBreakpoints() {
        renderBreakpoints()
        if (ended) return
        val (version, requests) = dataBreakpoints.snapshot()
        debugger.setDataBreakpoints(requests) { infos, error ->
            if (infos == null) {
                if (!ended) ViewUtils.showToast(context, context.getString(R.string.text_editor_data_breakpoint_failed, error.orEmpty()), true)
                return@setDataBreakpoints
            }
            if (dataBreakpoints.applied(version, infos)) renderBreakpoints()
        }
    }

    private fun dataDetailOf(entry: EditorDataBreakpoints.Entry): Pair<String?, Boolean> {
        val spec = entry.spec
        val parts = ArrayList<String>()
        if (!spec.enabled) parts += context.getString(R.string.text_editor_breakpoint_disabled)
        spec.condition?.let { parts += context.getString(R.string.text_editor_breakpoint_condition_value, it) }
        spec.hitCondition?.let { parts += context.getString(R.string.text_editor_breakpoint_hit_value, it) }
        var error = false
        val info = entry.info
        if (spec.enabled && info != null) {
            EditorDataBreakpointTexts.problem(info, ::text)?.let { (problem, isError) ->
                parts += problem
                error = isError
            }
        }
        return parts.joinToString("; ").ifEmpty { null } to error
    }

    // endregion

    // Shows [line] of [source]: the started source as it is, another one with the text of the debugger (or of the file).
    // zh-CN: 显示 [source] 的第 [line] 行: 所启动的源原样显示, 其他源用调试器 (或文件) 的文本显示.
    private fun showSource(source: String, line: Int, executionLine: Int) {
        if (source == startedSource || source == debugger.currentSource) {
            host.showLocation(source, line, null, executionLine)
            return
        }
        debugger.sourceText(source) { text, _ ->
            val content = text ?: runCatching { File(source).takeIf { it.isFile }?.readText() }.getOrNull()
            if (content == null) {
                ViewUtils.showToast(context, context.getString(R.string.text_editor_debug_panel_source_unavailable, PFiles.getName(source)))
                return@sourceText
            }
            host.showLocation(source, line, content, executionLine)
        }
    }

    companion object {
        const val CURSOR_KEY = "cursor"
        const val MAX_AUTO_EXPANSIONS = 32
    }

}
