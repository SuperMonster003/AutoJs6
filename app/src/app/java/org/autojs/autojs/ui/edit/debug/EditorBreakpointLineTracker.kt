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
 * Breakpoints (or marks) an edit takes away are kept with the text before the edit: when the document goes back to that text
 * or to a text it had before it (an undo, also one that undoes several edits at once, or the same text typed again) they come
 * back on their lines with their properties, and a redo takes them away again (Q222 B, T292).
 * zh-CN: 文本被编辑时让文档的断点随所在行移动 (3-Probe Debugger ROADMAP P8.5, E4, T284): 文档的每个文本都与前一个比较 ([EditorLineDiff]); 存储中的断点
 * (连同条件, 命中次数, 日志消息与启用状态) 随之移动, 行号栏跟随存储. 没有存储源的文档移动其行号栏标记. 新文档 (另一个源) 视为新的基线; 同一源的重新加载像编辑一样
 * 移动断点. 不保存而离开时把断点移回已保存文本的行 (T286). 调试期间 [runLines] 也计入这些编辑 (T285).
 * 被编辑移除的断点 (或标记) 与编辑前的文本一起记下: 文档回到该文本或其之前有过的文本时 (撤销, 包括一次撤销多次编辑, 或再次输入相同的文本) 它们连同属性回到原行,
 * 重做时再次移除 (Q222 B, T292).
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

    // What edits took away, oldest first (Q222 B, T292). zh-CN: 各次编辑移除的内容, 最早的在前 (Q222 B, T292).
    private val removals = ArrayDeque<Removal>()

    // The texts the document had while it had breakpoints, oldest first; the first has the index [historyBase].
    // zh-CN: 文档有断点期间先后有过的文本, 最早的在前; 第一个的序号为 [historyBase].
    private val history = ArrayDeque<TextKey>()
    private var historyBase = 0L

    // The text whose key is the last one of [history] (compared by identity). zh-CN: 键为 [history] 最后一项的文本 (按引用比较).
    private var historyText: String? = null

    // Breakpoints of the store ([specs], 1-based) or marks of the gutter ([marks], 0-based) an edit took away from the text
    // [key] (kept as [text] when not too long), the [at]-th text of the history.
    // zh-CN: 一次编辑从文本 [key] (不太长时保存为 [text]) 上移除的存储断点 ([specs], 从 1 开始) 或行号栏标记 ([marks], 从 0 开始), 该文本是历史中的第 [at] 个.
    private class Removal(
        val source: String?,
        val at: Long,
        val key: TextKey,
        val text: String?,
        val specs: List<EditorBreakpointSpec>,
        val marks: List<Int>,
    )

    /** Stands for a text: its length and two hashes. zh-CN: 代表一个文本: 长度与两个散列值. */
    internal data class TextKey(val length: Int, val hash: Int, val fnv: Long) {
        companion object {
            fun of(text: CharSequence): TextKey {
                var hash = 0
                var fnv = -0x340d631b7bdddcdbL
                for (k in 0 until text.length) {
                    val c = text[k]
                    hash = 31 * hash + c.code
                    fnv = (fnv xor c.code.toLong()) * 0x100000001b3L
                }
                return TextKey(text.length, hash, fnv)
            }
        }
    }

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
        if (value != null && before != null && source != null && source == lastSource) move(source, before, value) else forget()
        last = value
        lastSource = source
        saved = if (isSaved) value else null
    }

    /** The document [source] now has [text] (an edit, an undo or a redo). zh-CN: 文档 [source] 现在的文本为 [text] (编辑, 撤销或重做). */
    fun onTextChanged(source: String?, text: CharSequence) {
        if (text.length > MAX_CHARS) {
            last = null
            forget()
            return
        }
        val before = last
        val sameSource = source == lastSource
        if (before != null && sameSource && before.length == text.length && text.contentEquals(before)) return
        val value = text.toString()
        last = value
        lastSource = source
        if (before == null || !sameSource) {
            forget()
            return
        }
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
        forget()
    }

    private fun move(source: String?, before: String, after: String) {
        val runLines = runLines
        val hasBreakpoints = if (source != null) store.breakpoints(source).isNotEmpty() else marks().isNotEmpty()
        val undoable = hasBreakpoints || removals.isNotEmpty()
        if (runLines == null && !undoable) return
        // Only what earlier edits took away can come back with this one. zh-CN: 只有之前的编辑移除的内容才可能随这次编辑回来.
        val pending = removals.toList()
        val beforeAt = if (undoable) visit(before) else -1L
        if (runLines != null || hasBreakpoints) {
            val map = EditorLineDiff.between(before, after)
            if (!map.isIdentity) {
                if (runLines != null) {
                    runLines.onEdit(map)
                    onLinesMoved?.invoke(map)
                }
                if (hasBreakpoints) moveBreakpoints(source, before, after, beforeAt, map)
            }
        }
        if (!undoable) return
        val key = TextKey.of(after)
        val seen = history.indexOfLast { it == key }
        append(key, after)
        if (seen >= 0 && pending.isNotEmpty()) restore(source, after, key, historyBase + seen, pending)
    }

    private fun moveBreakpoints(source: String?, before: String, after: String, beforeAt: Long, map: EditorLineMap) {
        val kept = before.takeIf { it.length <= MAX_KEPT_CHARS }
        // A breakpoint past the end of the text has no line to follow and keeps its number (T295): moved with the lines added
        // at the end, it stayed past the end, where the gutter of the Ace editor plugin fought over it.
        // zh-CN: 文本末尾之后的断点没有可跟随的行, 保持原行号 (T295): 若随末尾新增的行移动, 它会一直留在末尾之后, Ace 编辑器插件的行号栏会为它来回修改.
        val beforeLines = lineCount(before)
        val follow: (Int) -> Int = { line -> if (line >= beforeLines) line else map.map(line) }
        if (source != null) {
            val dropped = ArrayList<EditorBreakpointSpec>()
            store.moveLines(source, follow, dropped::add)
            if (dropped.isNotEmpty()) remember(Removal(source, beforeAt, history.last(), kept, dropped, emptyList()))
        } else {
            val shown = marks()
            val wanted = HashSet<Int>()
            val dropped = ArrayList<Int>()
            shown.sorted().forEach { line ->
                val to = follow(line)
                if (to < 0 || !wanted.add(to)) dropped += line
            }
            // A mark past the end of the text stays (the Ace editor plugin would take the mark of the last line away, T295).
            // zh-CN: 文本末尾之后的标记保持不动 (Ace 编辑器插件会撤下最后一行的标记, T295).
            val count = lineCount(after)
            (shown - wanted).filter { it < count }.sorted().forEach { setMark(it, false) }
            (wanted - shown).sorted().forEach { setMark(it, true) }
            if (dropped.isNotEmpty()) remember(Removal(null, beforeAt, history.last(), kept, emptyList(), dropped))
        }
    }

    private fun lineCount(text: String) = text.count { it == '\n' } + 1

    // The index of [text] in the history, as its last text. zh-CN: [text] 在历史中的序号, 作为历史的最后一个文本.
    private fun visit(text: String): Long {
        if (text !== historyText || history.isEmpty()) {
            val key = TextKey.of(text)
            if (history.lastOrNull() != key) append(key, text) else historyText = text
        }
        return historyBase + history.size - 1
    }

    private fun append(key: TextKey, text: String) {
        history.addLast(key)
        historyText = text
        while (history.size > MAX_HISTORY) {
            history.removeFirst()
            historyBase++
        }
    }

    private fun remember(removal: Removal) {
        removals.addLast(removal)
        while (removals.size > MAX_REMOVALS) removals.removeFirst()
    }

    private fun forget() {
        removals.clear()
        history.clear()
        historyText = null
    }

    /**
     * The document has [text] again, the [at]-th text of the history: what edits took away from it or from a later text comes
     * back, mapped onto [text] (an undo of several edits at once skips the texts between) (Q222 B, T292).
     * zh-CN: 文档再次成为历史中第 [at] 个文本 [text]: 编辑从它或之后的文本上移除的内容回来, 并换算到 [text] 上 (一次撤销多次编辑时会跳过中间的文本) (Q222 B, T292).
     */
    private fun restore(source: String?, text: String, key: TextKey, at: Long, pending: List<Removal>) {
        val back = pending.filter { it.source == source && it.at >= at }
        if (back.isEmpty()) return
        removals.removeAll(back.toSet())
        val specs = ArrayList<EditorBreakpointSpec>()
        val lines = ArrayList<Int>()
        back.forEach { removal ->
            val map: (Int) -> Int = when {
                removal.key == key -> { line -> line }
                removal.text != null -> EditorLineDiff.between(removal.text, text)::map
                else -> return@forEach
            }
            removal.specs.forEach { spec -> map(spec.line - 1).takeIf { it >= 0 }?.let { specs += spec.copy(line = it + 1) } }
            removal.marks.forEach { line -> map(line).takeIf { it >= 0 }?.let { lines += it } }
        }
        if (source != null) {
            store.restore(source, specs)
        } else {
            val shown = marks()
            lines.filter { it !in shown }.distinct().sorted().forEach { setMark(it, true) }
        }
    }

    companion object {
        /** Longer texts are not followed (the breakpoints stay on their numbers). zh-CN: 更长的文本不跟随 (断点保持原行号). */
        const val MAX_CHARS = 2_000_000

        /** How many edits that took breakpoints away are kept for undo. zh-CN: 为撤销保留的移除过断点的编辑次数. */
        const val MAX_REMOVALS = 32

        /** How many texts of the document are remembered (by key) for undo. zh-CN: 为撤销记住 (按键) 的文档文本个数. */
        const val MAX_HISTORY = 1024

        /**
         * Longer texts before an edit are not kept, so what that edit took away comes back only on that very text.
         * zh-CN: 编辑前更长的文本不保存, 因此该编辑移除的内容只在恰好回到该文本时回来.
         */
        const val MAX_KEPT_CHARS = 500_000
    }

}
