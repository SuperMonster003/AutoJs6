package org.autojs.autojs.ui.edit.editor.engine

fun interface EditorBreakpointChangeListener {
    fun onBreakpointChange(line: Int, enabled: Boolean)

    fun onAllBreakpointRemoved(count: Int) {
        /* Optional. */
    }
}

/**
 * A line number of the gutter was long pressed (3-Probe Debugger ROADMAP P8.4); [line] is 0-based.
 * zh-CN: 行号栏的某个行号被长按 (3-Probe Debugger ROADMAP P8.4); [line] 从 0 开始.
 */
fun interface EditorGutterLongPressListener {
    fun onGutterLongPress(line: Int)
}

fun interface EditorCursorChangeListener {
    fun onCursorChange(lineText: String, line: Int, column: Int)
}

fun interface EditorTextChangeListener {
    fun onTextChanged(text: CharSequence?)
}
