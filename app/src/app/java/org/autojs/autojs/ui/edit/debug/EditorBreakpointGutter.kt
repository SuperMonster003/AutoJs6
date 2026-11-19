package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.ui.edit.editor.engine.EditorBreakpointChangeListener

/**
 * Keeps the gutter of the editor and [EditorBreakpointStore] in step (3-Probe Debugger ROADMAP P8.4): the gutter shows the
 * enabled breakpoints of [source]; a tap on it adds, enables or removes a breakpoint of the store; a change of the store
 * (the breakpoint list, the breakpoint dialog, another source shown while debugging) puts the marks right. Marks this class
 * sets itself come back as changes of the gutter (at once in the native editor, later from the Ace editor plugin); they are
 * expected for a while and not taken as taps. Lines past the end of the document are left alone (T295): the Ace editor plugin
 * puts a mark asked for there on its last line and takes the mark of its last line away when asked to take one away there, so
 * a breakpoint of the store past the end (the file got shorter) against a mark the plugin kept past the end (it does not move
 * marks with their lines) took the breakpoint of the last line away and put it back without end. They are put right when the
 * number of lines changes. The marks asked for and not told yet count as done, and the lines are those of the text the editor
 * told (T297).
 * zh-CN: 让编辑器行号栏与 [EditorBreakpointStore] 保持一致 (3-Probe Debugger ROADMAP P8.4): 行号栏显示 [source] 已启用的断点; 在行号栏上点击会在存储中新增,
 * 启用或移除断点; 存储变化 (断点列表, 断点对话框, 调试时显示另一个源) 时修正标记. 本类自己设置的标记会作为行号栏变化回来 (原生编辑器立即回来, Ace 编辑器插件稍后回来);
 * 这些变化在一段时间内被视为预期, 不当作点击. 文档末尾之后的行不做处理 (T295): Ace 编辑器插件把要求放在那里的标记放到最后一行, 要求撤下那里的标记时撤下的是最后一行的标记,
 * 因此存储中超出末尾的断点 (文件变短) 遇上插件留在末尾之后的标记 (插件不让标记随行移动) 时, 最后一行的断点会被不停地撤下又放回. 行数变化时再修正这些行.
 * 已请求而尚未告知的标记按已完成计算, 行数取编辑器告知的文本的行数 (T297).
 */
class EditorBreakpointGutter(
    private val store: EditorBreakpointStore,
    /** The 0-based lines with a mark now. zh-CN: 当前有标记的行 (从 0 开始). */
    private val marks: () -> Set<Int>,
    /** Sets or takes away the mark of a 0-based line. zh-CN: 设置或撤下某行 (从 0 开始) 的标记. */
    private val setMark: (Int, Boolean) -> Unit,
    /** The number of lines of the document on screen. zh-CN: 屏幕上文档的行数. */
    private val lines: () -> Int,
    /** The editor takes marks now. zh-CN: 编辑器此时可以接受标记. */
    private val ready: () -> Boolean,
    /** Runs a task later on the main thread. zh-CN: 稍后在主线程上运行任务. */
    private val schedule: (Long, () -> Unit) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) : EditorBreakpointChangeListener, EditorBreakpointStore.Listener {

    // Changes of the gutter this class caused, with the time they were made.
    // zh-CN: 本类引起的行号栏变化, 及其发生时间.
    private val expected = ArrayList<Triple<Int, Boolean, Long>>()

    private var retries = 0

    // The number of lines when the marks were last put right. zh-CN: 上次修正标记时的行数.
    private var appliedLines = -1

    // The number of lines of [text], counted when needed. zh-CN: [text] 的行数, 需要时才计算.
    private var textLines = -1

    /**
     * The text of the document as the editor last told it, null when not known (then the engine is asked) (T297): when the Ace
     * editor plugin tells a change of the text, the line count of its state can still be the one of the text before.
     * zh-CN: 编辑器最近告知的文档文本, 未知时为 null (此时询问引擎) (T297): Ace 编辑器插件告知文本变化时, 其状态中的行数可能仍是变化前文本的行数.
     */
    var text: CharSequence? = null
        set(value) {
            field = value
            textLines = -1
        }

    /** The normalized name of the source the gutter shows, null when the document has none. zh-CN: 行号栏所显示源的规范化名称, 文档没有时为 null. */
    var source: String? = null
        set(value) {
            if (field == value) return
            field = value
            retries = 0
            apply()
        }

    override fun onBreakpointChange(line: Int, enabled: Boolean) {
        if (consume(line, enabled)) return
        val source = source ?: return
        if (enabled) store.onGutterAdded(source, line + 1) else store.onGutterRemoved(source, line + 1)
    }

    override fun onAllBreakpointRemoved(count: Int) {
        val source = source ?: return
        expected.clear()
        store.clear(source)
    }

    override fun onBreakpointsChanged(source: String) {
        if (source == this.source) apply()
    }

    /** Puts the marks of the gutter right for [source]. zh-CN: 按 [source] 修正行号栏的标记. */
    fun apply() {
        val source = source ?: return
        if (!ready()) {
            if (retries++ < MAX_RETRIES) schedule(RETRY_DELAY_MS) { apply() }
            return
        }
        retries = 0
        val count = lineCount()
        appliedLines = count
        val wanted = store.gutterLines(source).mapNotNullTo(HashSet()) { line -> (line - 1).takeIf { it < count } }
        val shown = shownOnceDone()
        (shown - wanted).filter { it < count }.sorted().forEach { mark(it, false) }
        (wanted - shown).sorted().forEach { mark(it, true) }
    }

    /**
     * The text of the document changed: when its number of lines did, the lines that came into it or went out of it get their
     * marks put right.
     * zh-CN: 文档文本变化: 行数也变化时, 新进入或移出文档范围的行重新修正标记.
     */
    fun onTextChanged() {
        val source = source ?: return
        if (!ready() || store.gutterLines(source).isEmpty() && marks().isEmpty()) return
        if (lineCount() != appliedLines) apply()
    }

    private fun lineCount(): Int {
        val text = text ?: return lines()
        if (textLines < 0) textLines = countLines(text)
        return textLines
    }

    // The marks once the engine has done what this class asked for and not told yet (T297): an undo changes the store twice
    // (the lines move, then the breakpoints come back), and the Ace editor plugin tells its marks later, so the second change
    // saw a mark the first one had just asked to take away, and left it out.
    // zh-CN: 引擎完成本类已请求而尚未告知的变化之后的标记 (T297): 一次撤销会让存储变化两次 (先移动行, 再恢复断点), Ace 编辑器插件稍后才告知标记,
    // 第二次变化看到的仍是第一次刚请求撤下的标记, 于是漏放.
    private fun shownOnceDone(): Set<Int> {
        dropExpired(clock())
        val shown = marks().toHashSet()
        expected.forEach { (line, enabled) -> if (enabled) shown += line else shown -= line }
        return shown
    }

    private fun mark(line: Int, enabled: Boolean) {
        expected += Triple(line, enabled, clock())
        // Marks that never come back (the engine had the mark already) are dropped oldest first.
        // zh-CN: 永远不会回来的标记 (引擎早已有该标记) 从最旧的开始丢弃.
        if (expected.size > MAX_EXPECTED) expected.subList(0, expected.size - MAX_EXPECTED).clear()
        setMark(line, enabled)
    }

    private fun consume(line: Int, enabled: Boolean): Boolean {
        dropExpired(clock())
        val at = expected.indexOfFirst { it.first == line && it.second == enabled }
        if (at < 0) return false
        expected.removeAt(at)
        return true
    }

    private fun dropExpired(now: Long) {
        expected.removeAll { now - it.third > EXPECTED_FOR_MS }
    }

    companion object {
        const val EXPECTED_FOR_MS = 3_000L
        const val RETRY_DELAY_MS = 200L
        const val MAX_RETRIES = 50
        const val MAX_EXPECTED = 256

        /** The number of lines of [text] (one more than its line breaks). zh-CN: [text] 的行数 (换行符个数加一). */
        fun countLines(text: CharSequence): Int {
            var count = 1
            for (i in text.indices) if (text[i] == '\n') count++
            return count
        }
    }

}
