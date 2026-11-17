package org.autojs.autojs.ui.edit.editor.service

import org.autojs.autojs.ui.edit.editor.engine.EditorBreakpoint
import org.autojs.autojs.ui.edit.editor.engine.EditorBreakpointChangeListener
import org.autojs.autojs.ui.edit.editor.engine.EditorGutterLongPressListener
import org.autojs.autojs.ui.edit.editor.engine.ScriptEditorEngine

class EditorBreakpointModelStore(
    private val currentEditor: () -> ScriptEditorEngine,
) {

    private var changeListener: EditorBreakpointChangeListener? = null
    private var listenerOwner: ScriptEditorEngine? = null
    private var longPressListener: EditorGutterLongPressListener? = null
    private var longPressOwner: ScriptEditorEngine? = null

    fun getBreakpoints(): Collection<EditorBreakpoint> {
        return currentEditor().breakpoints.values
    }

    fun getBreakpointsSnapshot(): List<EditorBreakpoint> {
        return currentEditor().breakpointsSnapshot
    }

    fun addOrRemoveAtCurrentLine() {
        currentEditor().addOrRemoveBreakpointAtCurrentLine()
    }

    fun removeAll() {
        currentEditor().removeAllBreakpoints()
    }

    /** Shows or takes away the gutter mark at [line] (0-based) of the current editor (P8.4). zh-CN: 在当前编辑器行号栏第 [line] 行 (从 0 开始) 显示或撤下标记 (P8.4). */
    fun setBreakpoint(line: Int, enabled: Boolean) {
        currentEditor().setBreakpoint(line, enabled)
    }

    fun setChangeListener(listener: EditorBreakpointChangeListener?) {
        if (listener == null) {
            clearChangeListener()
            return
        }
        changeListener = listener
        bindChangeListenerToCurrentEditor()
    }

    fun clearChangeListener() {
        listenerOwner?.setBreakpointChangeListener(null)
        listenerOwner = null
        changeListener = null
    }

    /** Listens to long presses on the line numbers of whichever editor is current (P8.4). zh-CN: 监听当前编辑器 (随编辑器切换) 行号上的长按 (P8.4). */
    fun setGutterLongPressListener(listener: EditorGutterLongPressListener?) {
        longPressListener = listener
        longPressOwner?.setGutterLongPressListener(null)
        longPressOwner = null
        bindLongPressListenerToCurrentEditor()
    }

    fun onEditorChanged() {
        bindChangeListenerToCurrentEditor()
        bindLongPressListenerToCurrentEditor()
    }

    private fun bindChangeListenerToCurrentEditor() {
        val listener = changeListener ?: return
        val owner = currentEditor()
        if (listenerOwner === owner) {
            return
        }
        listenerOwner?.setBreakpointChangeListener(null)
        listenerOwner = owner
        owner.setBreakpointChangeListener(listener)
    }

    private fun bindLongPressListenerToCurrentEditor() {
        val listener = longPressListener ?: return
        val owner = currentEditor()
        if (longPressOwner === owner) {
            return
        }
        longPressOwner?.setGutterLongPressListener(null)
        longPressOwner = owner
        owner.setGutterLongPressListener(listener)
    }
}
