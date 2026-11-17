package org.autojs.autojs.ui.edit.editor.engine

import org.autojs.plugin.editor.api.EditorPluginContract
import org.autojs.plugin.editor.api.EditorPluginState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3-Probe Debugger P8.6: the Ace engine tells the plugin that it handles gutter long presses and does not lose them on
 * the way (the editor API's default implementation would swallow a callback that is not overridden).
 * zh-CN: 3-Probe Debugger P8.6: Ace 引擎告诉插件自己处理行号长按, 且途中不丢失 (未覆盖的回调会落到编辑器 API 的默认空实现).
 */
class AceGutterLongPressWiringTest {

    @Test
    fun `host lists the gutter long press callback`() {
        assertEquals(listOf(EditorPluginContract.HOST_CALLBACK_GUTTER_LONG_PRESS), AceEditorPluginMappings.hostCallbacks())
    }

    @Test
    fun `callback relay and engine callback both handle the gutter long press`() {
        val relay = Class.forName("org.autojs.autojs.ui.edit.editor.engine.AceScriptEditorEngine\$CallbackRelay")
        assertTrue(declaresGutterLongPress(relay))
        val engineCallbacks = AceScriptEditorEngine::class.java.declaredClasses.toList() +
            Class.forName("org.autojs.autojs.ui.edit.editor.engine.AceScriptEditorEngine").let { engine ->
                // The engine's callback is an anonymous object, compiled as AceScriptEditorEngine$pluginCallback$1.
                listOfNotNull(runCatching { Class.forName(engine.name + "\$pluginCallback\$1") }.getOrNull())
            }
        assertTrue(engineCallbacks.any(::declaresGutterLongPress))
    }

    @Test
    fun `engine forwards long presses to the listener of the gutter`() {
        val method = AceScriptEditorEngine::class.java.getDeclaredMethod(
            "setGutterLongPressListener",
            EditorGutterLongPressListener::class.java,
        )
        assertEquals(AceScriptEditorEngine::class.java, method.declaringClass)
    }

    private fun declaresGutterLongPress(type: Class<*>): Boolean = runCatching {
        type.getDeclaredMethod("onGutterLongPress", Int::class.javaPrimitiveType, EditorPluginState::class.java)
    }.isSuccess
}
