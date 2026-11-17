package org.autojs.plugin.editor.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * The gutter long press callback is optional and versionless (3-Probe Debugger P8.6): existing callbacks keep compiling,
 * the contract version is unchanged so that plugins keep loading on earlier hosts, and the names that plugins inline
 * stay stable.
 */
class EditorPluginGutterLongPressContractTest {

    @Test
    fun callbackHasLineAndStateParameters() {
        val method = EditorPluginCallback::class.java.getMethod(
            "onGutterLongPress",
            Int::class.javaPrimitiveType,
            EditorPluginState::class.java,
        )
        assertNotNull(method)
        assertEquals(Void.TYPE, method.returnType)
    }

    @Test
    fun existingCallbacksNeedNoOverride() {
        val callback = object : EditorPluginCallback {}
        callback.onGutterLongPress(3, state())
    }

    @Test
    fun overridingCallbackReceivesTheLine() {
        val lines = mutableListOf<Int>()
        val callback = object : EditorPluginCallback {
            override fun onGutterLongPress(line: Int, state: EditorPluginState) {
                lines += line
            }
        }
        callback.onGutterLongPress(0, state())
        callback.onGutterLongPress(41, state())
        assertEquals(listOf(0, 41), lines)
    }

    @Test
    fun namesInlinedByPluginsAreStable() {
        assertEquals("org.autojs.plugin.editor.HOST_CALLBACKS", EditorPluginContract.EXTRA_HOST_CALLBACKS)
        assertEquals("gutterLongPress", EditorPluginContract.HOST_CALLBACK_GUTTER_LONG_PRESS)
        assertEquals("gutterLongPress", EditorPluginContract.CAPABILITY_GUTTER_LONG_PRESS)
    }

    private fun state() = EditorPluginState(
        text = "",
        dirty = false,
        canUndo = false,
        canRedo = false,
        lineCount = 1,
        cursor = EditorPluginCursor.EMPTY,
        selection = EditorPluginSelection.EMPTY,
        selectedText = "",
        breakpoints = emptyList(),
        firstVisibleLine = 0,
        firstVisibleColumn = 0,
    )
}
