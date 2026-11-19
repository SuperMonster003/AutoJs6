package org.autojs.autojs.runtime.api.pdf

import android.content.Context
import android.content.ContextWrapper
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The method table shared by Rhino and the Node / Bun bridge (3-Paper PDF roadmap P1.3, P1.5): positional arguments,
 * the optional output rule and argument errors raised before any work.
 * zh-CN: Rhino 与 Node / Bun 桥接共用的方法表 (3-Paper PDF 路线图 P1.3, P1.5): 位置参数, 可选输出规则, 以及在任何工作之前抛出的参数错误.
 */
class PdfMethodsTest {

    private val service = PdfService(TestContext(), resolve = { it })

    private val methods = PdfMethods(service)

    @After
    fun tearDown() = service.close()

    @Test
    fun aStringIsTheOutputAndNullAsksForTheDefault() {
        PdfMethods.Args("pdf.x", args("""["out.pdf", { "a": 1 }]""")).run {
            assertEquals("out.pdf", output("output"))
            assertTrue(next()!!.isJsonObject)
        }
        PdfMethods.Args("pdf.x", args("""[null, { "a": 1 }]""")).run {
            assertNull(output("output"))
            assertTrue(next()!!.isJsonObject)
        }
    }

    @Test
    fun anyOtherValueMeansTheOutputWasLeftOut() {
        PdfMethods.Args("pdf.x", args("""[{ "a": 1 }]""")).run {
            assertNull(output("output"))
            assertTrue(next()!!.isJsonObject)
        }
        PdfMethods.Args("pdf.x", args("""[90, { "pages": "1" }]""")).run {
            assertNull(output("output"))
            assertEquals(90, next()!!.asInt)
        }
        PdfMethods.Args("pdf.x", args("[]")).run {
            assertNull(output("output"))
            assertNull(next())
        }
        PdfMethods.Args("pdf.x", args("""["content://x/1"]""")).run {
            invalid("URIs are not accepted") { output("output") }
        }
    }

    @Test
    fun beforeAPageRangeAStringIsTheOutputOnlyWhenARangeFollows() {
        // extract(path, "1-3"): the string is the pages. zh-CN: 字符串是页码范围.
        PdfMethods.Args("pdf.extract", args("""["1-3"]""")).run {
            assertNull(outputBeforeString("output"))
            assertEquals("1-3", next()!!.asString)
        }
        // extract(path, "1-3", { password }): still the pages. zh-CN: 仍是页码范围.
        PdfMethods.Args("pdf.extract", args("""["1-3", { "password": "p" }]""")).run {
            assertNull(outputBeforeString("output"))
            assertEquals("1-3", next()!!.asString)
        }
        // extract(path, "out.pdf", "1-3") and extract(path, "out.pdf", [1, 2]): the output, then the pages. zh-CN: 先输出, 再页码范围.
        PdfMethods.Args("pdf.extract", args("""["out.pdf", "1-3"]""")).run {
            assertEquals("out.pdf", outputBeforeString("output"))
            assertEquals("1-3", next()!!.asString)
        }
        PdfMethods.Args("pdf.extract", args("""["out.pdf", [1, 2]]""")).run {
            assertEquals("out.pdf", outputBeforeString("output"))
            assertTrue(next()!!.isJsonArray)
        }
        PdfMethods.Args("pdf.extract", args("""[null, 2]""")).run {
            assertNull(outputBeforeString("output"))
            assertEquals(2, next()!!.asInt)
        }
    }

    @Test
    fun trailingNullsDoNotCountAsArguments() {
        PdfMethods.Args("pdf.info", args("""["a.pdf", null, null]""")).done(1)
        invalid("pdf.info takes at most 1 arguments, got 3") { PdfMethods.Args("pdf.info", args("""["a.pdf", null, 0]""")).done(1) }
    }

    @Test
    fun everyModuleMethodOfTheTableParsesWithoutWork() {
        val calls = linkedMapOf(
            "info" to """["a.pdf"]""",
            "text" to """["a.pdf", { "ocr": true }]""",
            "outline" to """["a.pdf"]""",
            "search" to """["a.pdf", "k"]""",
            "renderToFile" to """["a.pdf", 1]""",
            "images" to """["a.pdf"]""",
            "extractImages" to """["a.pdf"]""",
            "merge" to """[["a.pdf", "b.pdf"]]""",
            "split" to """["a.pdf", null, { "every": 1 }]""",
            "extract" to """["a.pdf", "1"]""",
            "delete" to """["a.pdf", "out.pdf", "1"]""",
            "reorder" to """["a.pdf", [2, 1]]""",
            "rotate" to """["a.pdf", 90]""",
            "fromImages" to """[["a.png"]]""",
            "fromText" to """["hello"]""",
            "fromHtml" to """["<p>hi</p>"]""",
            "encrypt" to """["a.pdf", null, { "userPassword": "u" }]""",
            "decrypt" to """["a.pdf"]""",
            // Contract version 2 (P6.9). zh-CN: 契约版本 2 (P6.9).
            "forms" to """["a.pdf"]""",
            "fillForm" to """["a.pdf", { "a": "b" }]""",
            "watermark" to """["a.pdf", { "text": "W" }]""",
            "stamp" to """["a.pdf", { "pageNumbers": true }]""",
            "addTextLayer" to """["a.pdf", []]""",
            "compress" to """["a.pdf"]""",
            "setInfo" to """["a.pdf", { "title": "t" }]""",
            "setOutline" to """["a.pdf", null]""",
            "makeSearchable" to """["a.pdf"]""",
        )
        calls.forEach { (name, json) -> assertNotNull(name, methods.module(name, args(json))) }
        // The engines own render, open, view and isAvailable. zh-CN: render, open, view 与 isAvailable 归各引擎.
        listOf("render", "open", "view", "isAvailable", "save", "nope").forEach { assertNull(it, methods.module(it, args("""["a.pdf"]"""))) }
    }

    @Test
    fun argumentErrorsComeBeforeAnyWork() {
        invalid("pdf.info takes at most 2 arguments, got 3") { methods.module("info", args("""["a.pdf", {}, "x"]""")) }
        invalid("'options.ocrOptions' needs ocr: true or 'always'") { methods.module("text", args("""["a.pdf", { "ocrOptions": {} }]""")) }
        invalid("'keyword' is required") { methods.module("search", args("""["a.pdf"]""")) }
        invalid("'path' is required") { methods.module("outline", args("[]")) }
        invalid("one password (or null) per input") { methods.module("merge", args("""[["a.pdf", "b.pdf"], { "passwords": ["x"] }]""")) }
        invalid("'htmlOrPath' must be a file path, URIs are not accepted") { methods.module("fromHtml", args("""["https://example.com/a.html"]""")) }
        invalid("'inputs' must hold 1 to") { methods.module("merge", args("[[]]")) }
        invalid("unknown option 'options.pages'") { methods.module("info", args("""["a.pdf", { "pages": "1" }]""")) }
        invalid("'options.displayNames' must be an array with one name (or null) per input") { methods.module("merge", args("""[["a.pdf", "b.pdf"], { "displayNames": ["A"] }]""")) }
        invalid("'options.javaScript' must be a boolean") { methods.module("fromHtml", args("""["<p>hi</p>", "out.pdf", { "javaScript": 1 }]""")) }
    }

    @Test
    fun mergeTakesTheDisplayNamesFromTheResolvedFileNames() {
        // The table passes File.name of each resolved input, so directories never reach the names. zh-CN: 表传入各输入解析后的 File.name, 目录不会进入名称.
        assertEquals("Report", PdfScriptArguments.displayNameOf(service.file("/sdcard/Docs/Report.pdf").name))
        assertEquals("b", PdfScriptArguments.displayNameOf(service.file("sub/dir/b.PDF").name))
        assertNotNull(methods.module("merge", args("""[["/sdcard/Docs/Report.pdf", "sub/dir/b.PDF"], "out.pdf", { "outline": "merge" }]""")))
        // Q81 (B): a script names the outline entries itself. zh-CN: Q81 (B): 脚本自行命名书签条目.
        assertNotNull(methods.module("merge", args("""[["a.pdf", "b.pdf"], "out.pdf", { "displayNames": ["A", null] }]""")))
        assertNotNull(methods.module("fromHtml", args("""["<p>hi</p>", { "javaScript": false }]""")))
    }

    private fun args(json: String): List<JsonElement?> =
        JsonParser.parseString(json).asJsonArray.map { it.takeUnless { element -> element.isJsonNull } }

    private fun invalid(expected: String, block: () -> Unit) {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, PdfErrorCodes.INVALID_ARGUMENT, e.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return
        }
        fail("expected INVALID_ARGUMENT containing '$expected'")
    }

    private class TestContext : ContextWrapper(null) {

        override fun getApplicationContext(): Context = this
    }
}
