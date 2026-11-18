package org.autojs.autojs.ui.edit.debug

/**
 * The lines of the text a debug run started with against the lines of the editor while the document is edited during the run
 * (P8.5, E4, T285): the debug core keeps the lines of the running text, the editor shows the edited one. Lines are 1-based.
 * Edits come on the main thread; the debugger reads on its own threads, so each edit puts a new table in place.
 * zh-CN: 调试运行开始时的文本行与运行期间被编辑的编辑器行之间的对应 (P8.5, E4, T285): 调试核心保持运行中文本的行号, 编辑器显示编辑后的文本. 行号从 1 开始.
 * 编辑发生在主线程; 调试器在自己的线程上读取, 因此每次编辑都换上一张新表.
 */
class EditorRunLines(lineCount: Int) {

    // Run line (0-based) -> editor line (0-based) or -1. zh-CN: 运行行 (从 0 开始) -> 编辑器行 (从 0 开始) 或 -1.
    @Volatile
    private var toEditor = IntArray(lineCount.coerceAtLeast(0)) { it }

    /** Takes in an edit of the editor. zh-CN: 计入编辑器的一次编辑. */
    fun onEdit(map: EditorLineMap) {
        if (map.isIdentity) return
        val table = toEditor
        toEditor = IntArray(table.size) { if (table[it] < 0) -1 else map.map(table[it]) }
    }

    /** No line moved since the run started. zh-CN: 运行开始后没有行移动. */
    val isIdentity: Boolean
        get() = toEditor.let { table -> table.indices.all { table[it] == it } }

    /**
     * The editor line of [runLine]; a line whose content is gone shows at the nearest line still there (the next one first);
     * lines past the table stay as they are.
     * zh-CN: [runLine] 对应的编辑器行; 内容已不存在的行显示在最近的仍存在的行 (先找后面的); 超出表的行号不变.
     */
    fun editorLine(runLine: Int): Int {
        val table = toEditor
        val index = runLine - 1
        if (index !in table.indices) return runLine
        if (table[index] >= 0) return table[index] + 1
        for (k in index + 1 until table.size) if (table[k] >= 0) return table[k] + 1
        for (k in index - 1 downTo 0) if (table[k] >= 0) return table[k] + 1
        return runLine
    }

    /**
     * The run line of [editorLine], or -1 when the line came in after the run started (its breakpoint takes effect in the next
     * run).
     * zh-CN: [editorLine] 对应的运行行, 该行是运行开始后新增的时为 -1 (其断点在下次运行时生效).
     */
    fun runLine(editorLine: Int): Int {
        val table = toEditor
        val index = table.indexOf(editorLine - 1)
        return if (index >= 0) index + 1 else if (table.isEmpty()) editorLine else -1
    }

    companion object {
        @JvmStatic
        fun of(text: CharSequence): EditorRunLines = EditorRunLines(text.count { it == '\n' } + 1)
    }

}

/**
 * Moves the breakpoints of the document with their lines as the text is edited (3-Probe Debugger ROADMAP P8.5, E4, T284): each
 * text of the document is compared with the one before it ([EditorLineDiff]); the breakpoints of the store (with condition,
 * hit count, log message and enabled state) move, and the gutter follows the store. A document without a source of the store
 * moves the marks of its gutter. A new document (another source) or a load is a new baseline; a load of the same source
 * (a reload) moves the breakpoints like an edit. Leaving without saving moves them back to the lines of the saved text (T286).
 * While debugging, [runLines] also takes the edits (T285).
 * zh-CN: 文本被编辑时让文档的断点随所在行移动 (3-Probe Debugger ROADMAP P8.5, E4, T284): 文档的每个文本都与前一个比较 ([EditorLineDiff]); 存储中的断点
 * (连同条件, 命中次数, 日志消息与启用状态) 随之移动, 行号栏跟随存储. 没有存储源的文档移动其行号栏标记. 新文档 (另一个源) 视为新的基线; 同一源的重新加载像编辑一样
 * 移动断点. 不保存而离开时把断点移回已保存文本的行 (T286). 调试期间 [runLines] 也计入这些编辑 (T285).
 */
class EditorBreakpointLineTracker(
    private val store: EditorBreakpointStore,
    /** The 0-based lines with a gutter mark now. zh-CN: 当前有行号栏标记的行 (从 0 开始). */
    private val marks: () -> Set<Int>,
    /** Sets or takes away the gutter mark of a 0-based line. zh-CN: 设置或撤下某行 (从 0 开始) 的行号栏标记. */
    private val setMark: (Int, Boolean) -> Unit,
) {

    private var last: String? = null
    private var lastSource: String? = null
    private var saved: String? = null

    /** The lines of the debug run in progress, null when not debugging. zh-CN: 进行中的调试运行的行对应, 未调试时为 null. */
    var runLines: EditorRunLines? = null

    /** Told of each edit that moved lines while debugging (the stop line follows). zh-CN: 调试期间每次移动了行的编辑都会告知 (停下的行随之移动). */
    var onLinesMoved: ((EditorLineMap) -> Unit)? = null

    /**
     * The document [source] was loaded with [text]: a new baseline, or for the same source a reload that moves the breakpoints.
     * [isSaved] is false when the text is not the one of the file (a restored draft).
     * zh-CN: 文档 [source] 以 [text] 加载完成: 新的基线; 同一源的重新加载则移动断点. 文本不是文件内容 (恢复的草稿) 时 [isSaved] 为 false.
     */
    fun onLoaded(source: String?, text: CharSequence?, isSaved: Boolean = true) {
        val value = text?.takeIf { it.length <= MAX_CHARS }?.toString()
        val before = last
        if (value != null && before != null && source != null && source == lastSource) move(source, before, value)
        last = value
        lastSource = source
        saved = if (isSaved) value else null
    }

    /** The document [source] now has [text] (an edit, an undo or a redo). zh-CN: 文档 [source] 现在的文本为 [text] (编辑, 撤销或重做). */
    fun onTextChanged(source: String?, text: CharSequence) {
        if (text.length > MAX_CHARS) {
            last = null
            return
        }
        val before = last
        val sameSource = source == lastSource
        if (before != null && sameSource && before.length == text.length && text.contentEquals(before)) return
        val value = text.toString()
        last = value
        lastSource = source
        if (before == null || !sameSource) return
        move(source, before, value)
    }

    /** The document was saved with [text]. zh-CN: 文档以 [text] 保存. */
    fun onSaved(text: CharSequence) {
        saved = text.takeIf { it.length <= MAX_CHARS }?.toString()
    }

    /**
     * The document is left without saving: its breakpoints go back to the lines of the saved text (T286).
     * zh-CN: 不保存而离开文档: 其断点回到已保存文本的行 (T286).
     */
    fun revertToSaved() {
        val before = last ?: return
        val target = saved ?: return
        val source = lastSource ?: return
        if (before != target) move(source, before, target)
        last = target
    }

    private fun move(source: String?, before: String, after: String) {
        val runLines = runLines
        val hasBreakpoints = if (source != null) store.breakpoints(source).isNotEmpty() else marks().isNotEmpty()
        if (runLines == null && !hasBreakpoints) return
        val map = EditorLineDiff.between(before, after)
        if (map.isIdentity) return
        if (runLines != null) {
            runLines.onEdit(map)
            onLinesMoved?.invoke(map)
        }
        if (!hasBreakpoints) return
        if (source != null) {
            store.moveLines(source, map::map)
        } else {
            val shown = marks()
            val wanted = shown.map(map::map).filterTo(HashSet()) { it >= 0 }
            (shown - wanted).sorted().forEach { setMark(it, false) }
            (wanted - shown).sorted().forEach { setMark(it, true) }
        }
    }

    companion object {
        /** Longer texts are not followed (the breakpoints stay on their numbers). zh-CN: 更长的文本不跟随 (断点保持原行号). */
        const val MAX_CHARS = 2_000_000
    }

}
