package org.autojs.autojs.script

import org.autojs.autojs.script.JsBeautifier.FormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.mozilla.javascript.commonjs.module.provider.UrlModuleSourceProvider
import java.io.File
import java.io.IOException

/**
 * The built-in editor's formatter (feedback-680 P33.2): it runs at all under Rhino 2.0, keeps modern number literals and
 * private class members intact, and refuses output that no longer parses.
 * zh-CN: 内置编辑器的格式化器: 在 Rhino 2.0 下能运行, 保持现代数字字面量与类私有成员完整, 拒绝无法解析的结果.
 */
class JsBeautifierEngineTest {

    private val assetDir = File("src/main/assets-app/js-beautify")

    private fun newEngine(source: JsBeautifier.SourceReader = JsBeautifier.SourceReader { File(assetDir, "beautify.js").readText() }) =
        JsBeautifier.Engine(source, UrlModuleSourceProvider(listOf(assetDir.absoluteFile.toURI()), null))

    private fun failureOf(block: () -> Unit): FormatException {
        try {
            block()
        } catch (e: FormatException) {
            return e
        }
        fail("expected a FormatException")
        throw AssertionError()
    }

    @Test
    fun formatsCodeUnderRhino2Scopes() {
        // 6.8.0 failed here with "Scriptable scope has no parent VarScope" for any input.
        // zh-CN: 6.8.0 在这里对任何输入都报 "Scriptable scope has no parent VarScope".
        val engine = newEngine()
        val expected = "function f(a, b) {\n    if (a) {\n        return b\n    }\n    return a + b\n}"
        assertEquals(expected, engine.format("function f(a,b){if(a){return b}return a+b}"))
        assertEquals(expected, engine.format("function f(a, b) {if (a) {return b}\nreturn a + b}"))
    }

    @Test
    fun formatsUiLayoutWithTheXmlFormatterModule() {
        val output = newEngine().format("\"ui\";\nui.layout(<vertical><text id=\"t\" text=\"a\"/></vertical>);")
        assertEquals("\"ui\";\nui.layout(\n    <vertical>\n        <text id=\"t\" text=\"a\"/>\n    </vertical>);", output)
    }

    @Test
    fun keepsNumericSeparatorsAndBigIntSuffixes() {
        val output = newEngine().format("const a=1_000_000,b=10n+0x1F_FFn;")
        assertEquals("const a = 1_000_000,\n    b = 10n + 0x1F_FFn;", output)
    }

    @Test
    fun keepsPrivateClassMembers() {
        val output = newEngine().format(
            "class C{#x=1;static #n=0;get x(){return this.#x}#m(){return C.#n}static has(o){return #x in o}}"
        )
        val expected = listOf(
            "class C {",
            "    #x = 1;",
            "    static #n = 0;",
            "    get x() {",
            "        return this.#x",
            "    }",
            "    #m() {",
            "        return C.#n",
            "    }",
            "    static has(o) {",
            "        return #x in o",
            "    }",
            "}",
        ).joinToString("\n")
        assertEquals(expected, output)
    }

    @Test
    fun refusesOutputThatNoLongerParses() {
        val e = failureOf { JsBeautifier.Engine.verify("const a = 1;\nconst b = 1_000;", "const a = 1;\nconst b = 1 _000;") }
        assertEquals(FormatException.Reason.OUTPUT_INVALID, e.reason)
        assertEquals(2, e.line)
        assertNotNull(e.detail)
    }

    @Test
    fun refusesToSplitCodePointEscapesInIdentifiers() {
        // The 2017 tokenizer still splits an ES6 code point escape in an identifier; the check catches it, so the
        // editor keeps the original text. zh-CN: 2017 版分词器仍会拆开标识符里的 ES6 码点转义, 由检查拦下, 编辑器保留原文.
        val input = "var ${BACKSLASH}u{62}c = 1;\nlog(bc);"
        val e = failureOf { newEngine().format(input) }
        assertEquals(FormatException.Reason.OUTPUT_INVALID, e.reason)
        assertEquals(1, e.line)
    }

    @Test
    fun doesNotCheckInputThatRhinoCannotParse() {
        // Syntax errors and syntax the checker does not know (ES modules) are never refused by the check.
        // zh-CN: 语法错误与检查器不认识的语法 (ES 模块) 不会被检查拒绝.
        JsBeautifier.Engine.verify("function (", "function (\n")
        JsBeautifier.Engine.verify("import a from 'a';", "import a from 'a' ;\n")
        assertEquals("import a from 'a';\nexport default a;", newEngine().format("import a from 'a';\nexport default a;"))
    }

    @Test
    fun reportsEngineErrorsWithAShortDetail() {
        val broken = failureOf { newEngine { "(function (code) { throw new Error('boom ' + code) })" }.format("x") }
        assertEquals(FormatException.Reason.ENGINE_ERROR, broken.reason)
        assertTrue(broken.detail, broken.detail!!.contains("boom x"))

        val unreadable = failureOf { newEngine { throw IOException("asset missing") }.format("x") }
        assertEquals(FormatException.Reason.ENGINE_ERROR, unreadable.reason)
        assertTrue(unreadable.detail, unreadable.detail!!.contains("asset missing"))
    }

    @Test
    fun recoversAfterAFailedPrepare() {
        var calls = 0
        val engine = newEngine {
            calls++
            if (calls == 1) throw IOException("first read fails")
            File(assetDir, "beautify.js").readText()
        }
        assertEquals(FormatException.Reason.ENGINE_ERROR, failureOf { engine.prepare() }.reason)
        assertEquals("var a = 1;", engine.format("var a=1;"))
    }

    private companion object {
        val BACKSLASH = Char(92)
    }
}
