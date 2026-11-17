package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.runtime.api.modules.bootstrap.require.ScriptRequire
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The text the editor shows for another source (3-Probe Debugger ROADMAP P8.3): a module without the wrapper of `require`.
 * zh-CN: 编辑器为其他源显示的文本 (3-Probe Debugger ROADMAP P8.3): 模块去掉 `require` 的包装.
 */
class EditorDebuggerShownTextTest {

    @Test
    fun aModuleShowsWithoutTheWrapperAndKeepsItsLines() {
        val module = "module.exports = {\n    twice: function (v) {\n        return v * 2;\n    }\n};\n"
        val compiled = ScriptRequire.WRAPPER_HEAD + module + ScriptRequire.WRAPPER_TAIL
        val shown = EditorDebugger.shownText(compiled)
        assertEquals(module, shown)
        assertEquals(compiled.lines().size, shown.lines().size + 1)
    }

    @Test
    fun otherTextStaysAsItIs() {
        assertEquals("var a = 1;\n", EditorDebugger.shownText("var a = 1;\n"))
        assertEquals("function (exports) {\n}", EditorDebugger.shownText("function (exports) {\n}"))
    }

}
