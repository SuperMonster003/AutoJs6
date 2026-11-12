package org.autojs.autojs.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests of the linear scanner used by the regex fallback parser of project.json (docs/issues/ROADMAP.md D10 / D11, T20 / T22).
 * The fallback parser itself is covered on a device by `ProjectConfigFallbackCoverageTest`.
 *
 * zh-CN:
 *
 * project.json 正则兜底解析所用线性扫描器的单元测试 (docs/issues/ROADMAP.md D10 / D11, T20 / T22).
 * 兜底解析本身由设备上的 `ProjectConfigFallbackCoverageTest` 覆盖.
 */
class ProjectConfigFallbackScannerTest {

    @Test
    fun keysOfRootObjectAreTopLevel() {
        val text = """{"name": "a", "version": "1", "launchConfig": {"version": "2"}, "build": {"id": "b", "x": {"id": "c"}}}"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"name\"")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"version\"")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"launchConfig\"")))
        assertEquals(OTHER, scanner.labelAt(text.indexOf("\"version\"", text.indexOf("launchConfig"))))
        assertEquals(BUILD, scanner.labelAt(text.indexOf("\"id\"")))
        // Only the direct keys of the build section count.
        // zh-CN: 只有 build 段的直接子键才算.
        assertEquals(OTHER, scanner.labelAt(text.lastIndexOf("\"id\"")))
        assertEquals(text, scanner.strippedText())
    }

    @Test
    fun buildSectionAliasAndSanitizedNames() {
        val text = """{"buildInfo": {"number": 1}, "Build_Info": {"time": 2}, "launch": {"id": "x"}}"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(BUILD, scanner.labelAt(text.indexOf("\"number\"")))
        assertEquals(BUILD, scanner.labelAt(text.indexOf("\"time\"")))
        assertEquals(OTHER, scanner.labelAt(text.indexOf("\"id\"")))
    }

    @Test
    fun valuesAndCommentsAreNotKeys() {
        val text = """{"comment": "\"version\": 1", // "name": "x"
            |  # "package": "y"
            |  /* "main": "z" */ "main": "m.js"}""".trimMargin()
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"comment\"")))
        assertEquals(NOT_A_KEY, scanner.labelAt(text.indexOf("\"\\\"version")))
        assertEquals(NOT_A_KEY, scanner.labelAt(text.indexOf("\"name\"")))
        assertEquals(NOT_A_KEY, scanner.labelAt(text.indexOf("\"package\"")))
        assertEquals(NOT_A_KEY, scanner.labelAt(text.indexOf("\"main\"")))
        assertEquals(TOP, scanner.labelAt(text.lastIndexOf("\"main\"")))
    }

    @Test
    fun topLevelSectionsAreReplacedBySpaces() {
        val node = "{\"name\": \"n\", \"x\": [1, {\"y\": 2}]}"
        val bun = "[\"b\"]"
        val agent = "{\"id\": \"c\"}"
        val text = "{\"name\": \"a\", \"node\": $node, \"BUN\": $bun, \"Agent\": $agent, \"main\": \"m.js\"}"
        val stripped = ProjectConfigFallbackScanner(text).strippedText()
        assertEquals(text.length, stripped.length)
        assertEquals("{\"name\": \"a\", \"node\": ${blank(node)}, \"BUN\": ${blank(bun)}, \"Agent\": ${blank(agent)}, \"main\": \"m.js\"}", stripped)
    }

    @Test
    fun nestedOrScalarSectionsAreKept() {
        val text = """{"launchConfig": {"node": {"name": "n"}}, "node": "plain", "bun": 1}"""
        assertEquals(text, ProjectConfigFallbackScanner(text).strippedText())
    }

    @Test
    fun bracketsInStringsAndCommentsAreNotCounted() {
        val section = """{"backend": "say \"}\" and \"{\" \\", /* } */ "a": "]" // }
            |  # ]
            |}""".trimMargin()
        val text = "{\"node\": $section, \"main\": \"after.js\"}"
        val stripped = ProjectConfigFallbackScanner(text).strippedText()
        assertEquals("{\"node\": ${blank(section)}, \"main\": \"after.js\"}", stripped)
    }

    @Test
    fun truncatedSectionIsReplacedToTheEnd() {
        val head = """{"name": "a", "agent": """
        val text = head + """{"id": "c", "parameters": {"type": "object", "properties": {"""
        val stripped = ProjectConfigFallbackScanner(text).strippedText()
        assertEquals(head + " ".repeat(text.length - head.length), stripped)
    }

    @Test
    fun unterminatedStringAndCommentDoNotFail() {
        val texts = listOf("{\"name\": \"a", "{\"name\": \"a\\\"", "{\"node\": {/* x", "{\"node\": {\"a\": 1} // x", "\"", "\\")
        for (text in texts) {
            assertEquals(text.length, ProjectConfigFallbackScanner(text).strippedText().length)
        }
    }

    @Test
    fun extraClosingBracketsAreIgnored() {
        val text = """}] {"name": "a", "node": {"x": 1}}, "version": "2"}"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"name\"")))
        // After the root object is closed, the following keys are outermost keys again.
        // zh-CN: 根对象闭合后, 其后的键又是最外层的键.
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"version\"")))
        assertFalse(scanner.strippedText().contains("\"x\""))
    }

    @Test
    fun withoutRootObjectOutermostKeysAreTopLevel() {
        val text = """"name": "a", "node": {"name": "n"}, "build": {"id": "b"}, "permissions": ["p"]"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"name\"")))
        assertEquals(BUILD, scanner.labelAt(text.indexOf("\"id\"")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"permissions\"")))
        assertFalse(scanner.strippedText().contains("\"n\""))
    }

    @Test
    fun keysInArraysAreNotTopLevel() {
        val text = """[{"name": "a"}, "version": "1"]"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(OTHER, scanner.labelAt(text.indexOf("\"name\"")))
        assertEquals(OTHER, scanner.labelAt(text.indexOf("\"version\"")))
    }

    @Test
    fun largeInputIsScannedInOnePass() {
        val entries = (0 until 25_000).joinToString(", ") { "\"k$it\": \"${"v".repeat(36)}\"" }
        val text = "{\"name\": \"a\", \"node\": {$entries}, \"main\": \"m.js\"}"
        assertTrue(text.length > 1_000_000)
        val start = System.nanoTime()
        val scanner = ProjectConfigFallbackScanner(text)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(TOP, scanner.labelAt(text.lastIndexOf("\"main\"")))
        assertFalse(scanner.strippedText().contains("\"k0\""))
        // A loose bound, only to catch a non-linear scan.
        // zh-CN: 宽松的上限, 只用于发现非线性扫描.
        assertTrue("elapsed $elapsedMs ms", elapsedMs < 5_000)
    }

    @Test
    fun stringListsAreRead() {
        assertEquals(listOf<String>() to 3, readList("[ ]"))
        assertEquals(listOf<String>() to 2, readList("[]x"))
        assertEquals(listOf("a", "b") to 13, readList("[ \"a\" ,\n\"b\" ], \"c\""))
        // Commas inside a string stay in it, and escapes are kept as written.
        // zh-CN: 字符串内的逗号保留在字符串中, 转义保持原样.
        assertEquals(listOf("a, b", "c\\\"d") to 16, readList("[\"a, b\", \"c\\\"d\"]"))
        val text = "\"assets\": [\"x\"]"
        assertEquals(listOf("x") to text.length, readList(text, text.indexOf('[')))
    }

    @Test
    fun otherValuesAreNotStringLists() {
        val texts = listOf("[\"a\",]", "[1]", "[\"a\" \"b\"]", "[\"a\"", "[\"a", "[\"a\\\"]", "[{\"a\": 1}]", "\"a\"", "", "[")
        for (text in texts) {
            assertEquals(text, -1, ProjectConfigFallbackScanner.readStringList(text, 0, mutableListOf()))
        }
        assertEquals(-1, ProjectConfigFallbackScanner.readStringList("[]", 2, mutableListOf()))
        assertEquals(-1, ProjectConfigFallbackScanner.readStringList("[]", -1, mutableListOf()))
    }

    @Test
    fun largeStringListIsReadInOnePass() {
        val text = (0 until 60_000).joinToString(", ", "[", "]") { "\"assets/p8-$it.js\"" }
        assertTrue(text.length > 1_000_000)
        val items = mutableListOf<String>()
        val start = System.nanoTime()
        val end = ProjectConfigFallbackScanner.readStringList(text, 0, items)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(text.length, end)
        assertEquals(60_000, items.size)
        assertEquals("assets/p8-59999.js", items.last())
        // A loose bound, only to catch a non-linear read.
        // zh-CN: 宽松的上限, 只用于发现非线性读取.
        assertTrue("elapsed $elapsedMs ms", elapsedMs < 5_000)
    }

    private fun readList(text: String, from: Int = 0): Pair<List<String>, Int> {
        val items = mutableListOf<String>()
        val end = ProjectConfigFallbackScanner.readStringList(text, from, items)
        return items to end
    }

    private fun blank(text: String) = " ".repeat(text.length)

    private companion object {
        const val NOT_A_KEY = ProjectConfigFallbackScanner.NOT_A_KEY
        const val TOP = ProjectConfigFallbackScanner.TOP_LEVEL
        const val BUILD = ProjectConfigFallbackScanner.BUILD_SECTION
        const val OTHER = ProjectConfigFallbackScanner.OTHER_SECTION
    }

}
