package org.autojs.autojs.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests of the linear scanner used by the regex fallback parser of project.json
 * (docs/issues/ROADMAP.md D10 / D11 / D13 - D15, T20 / T22 / T25 - T28).
 * The fallback parser itself is covered on a device by `ProjectConfigFallbackCoverageTest`.
 *
 * zh-CN:
 *
 * project.json 正则兜底解析所用线性扫描器的单元测试 (docs/issues/ROADMAP.md D10 / D11 / D13 - D15, T20 / T22 / T25 - T28).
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
        // Commas inside a string stay in it, and escapes are unescaped (D14).
        // zh-CN: 字符串内的逗号保留在字符串中, 转义被还原 (D14).
        assertEquals(listOf("a, b", "c\"d") to 16, readList("[\"a, b\", \"c\\\"d\"]"))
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

    @Test
    fun singleQuotedStringsAreSkipped() {
        val text = """{'name': 'a', 'comment': '} ] { node: {', "node": {"x": 1}, 'version': '2'}"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("'name'")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("'comment'")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"node\"")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("'version'")))
        // Every character inside a single-quoted string is labelled, and its brackets are not counted (D15).
        // zh-CN: 单引号字符串内部的每个字符都有标签, 其中的括号不计入 (D15).
        assertEquals(IN_SINGLE, scanner.labelAt(text.indexOf("node:")))
        assertFalse(scanner.strippedText().contains("\"x\""))
        assertTrue(scanner.strippedText().contains("'} ] { node: {'"))
    }

    @Test
    fun escapedQuotesInSingleQuotedStrings() {
        val text = "{'name': 'it${B}'s { [', 'main': 'm.js', \"node\": {\"x\": 1}}"
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("'main'")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"node\"")))
        assertFalse(scanner.strippedText().contains("\"x\""))
    }

    @Test
    fun singleQuoteOpensStringOnlyAtTokenStart() {
        val text = """{"comment": Tom's, "name": "a", "note": 'x', "main": "m.js"}"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"name\"")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"note\"")))
        assertEquals(IN_SINGLE, scanner.labelAt(text.indexOf("x'")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"main\"")))
    }

    @Test
    fun unclosedSingleQuoteIsAnOrdinaryCharacter() {
        val text = """{"comment": 'oops, "name": "a", "node": {"x": 1}, "main": "m.js"}"""
        val scanner = ProjectConfigFallbackScanner(text)
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"name\"")))
        assertEquals(TOP, scanner.labelAt(text.indexOf("\"main\"")))
        assertFalse(scanner.strippedText().contains("\"x\""))
    }

    @Test
    fun candidateKeys() {
        val text = """{'name': 'say "main": 1', "comment": "'icon': 2", /* 'type': 3 */ // "slug": "s"
            |"version": '5'}""".trimMargin()
        val scanner = ProjectConfigFallbackScanner(text)
        assertTrue(scanner.isCandidateKey(text.indexOf("'name'")))
        assertTrue(scanner.isCandidateKey(text.indexOf("\"version\"")))
        // A key inside a single-quoted string does not count, nor a single-quoted key where the scan found no key (T27).
        // zh-CN: 单引号字符串内部的键不计入, 扫描未认作键的位置上的单引号键也不计入 (T27).
        assertFalse(scanner.isCandidateKey(text.indexOf("\"main\"")))
        assertFalse(scanner.isCandidateKey(text.indexOf("'icon'")))
        assertFalse(scanner.isCandidateKey(text.indexOf("'type'")))
        // A double-quoted key still counts anywhere else, as in P8 (Q14).
        // zh-CN: 其他位置的双引号键仍计入, 与 P8 相同 (Q14).
        assertTrue(scanner.isCandidateKey(text.indexOf("\"slug\"")))
    }

    @Test
    fun sectionKeysAreRecordedAsWritten() {
        val text = "{\"launchConfig\": {}, 'Launch': null, \"build\": 1, \"Build${B}/Info\": {}, \"node\": {\"launch\": {}, \"buildInfo\": {}}}"
        val scanner = ProjectConfigFallbackScanner(text)
        // The last top-level key wins whatever its value is, and it is unescaped (T28).
        // zh-CN: 无论值是什么, 取最后一个顶层键, 并反转义 (T28).
        assertEquals("Launch", scanner.launchSectionKey())
        assertEquals("Build/Info", scanner.buildSectionKey())
        val canonical = ProjectConfigFallbackScanner("""{"launchConfig": {"slug": "x"}, "build": {"id": "b"}, "x": {"launch": {}}}""")
        assertEquals("launchConfig", canonical.launchSectionKey())
        assertEquals("build", canonical.buildSectionKey())
        val none = ProjectConfigFallbackScanner("""{"name": "a", "x": {"launch": {}, "build": {}}}""")
        assertNull(none.launchSectionKey())
        assertNull(none.buildSectionKey())
    }

    @Test
    fun closingQuotes() {
        val text = "'a${B}'b' \"c${B}${B}\" 'd"
        assertEquals(5, ProjectConfigFallbackScanner.closingQuoteOf(text, 0))
        assertEquals(text.indexOf("\" '"), ProjectConfigFallbackScanner.closingQuoteOf(text, text.indexOf('"')))
        assertEquals(-1, ProjectConfigFallbackScanner.closingQuoteOf(text, text.lastIndexOf('\'')))
        assertEquals(-1, ProjectConfigFallbackScanner.closingQuoteOf(text, 1))
        assertEquals(-1, ProjectConfigFallbackScanner.closingQuoteOf(text, text.length))
    }

    @Test
    fun unescapeFollowsGson() {
        assertEquals("plain", unescape("plain"))
        assertEquals("a\"b${B}c/d'e", unescape("a${B}\"b${B}${B}c${B}/d${B}'e"))
        assertEquals("\b$FF\n\r\t", unescape("${B}b${B}f${B}n${B}r${B}t"))
        assertEquals("line 1\nline 2", unescape("line 1${B}\nline 2"))
        assertEquals("A" + 0xE9.toChar() + 0x4E2D.toChar(), unescape("${B}u0041${B}u00e9${B}u4E2D"))
        assertEquals(String(charArrayOf(0xD83D.toChar(), 0xDE00.toChar())), unescape("${B}ud83d${B}uDE00"))
        // Escapes that Gson rejects are kept as written (T25).
        // zh-CN: Gson 会拒绝的转义原样保留 (T25).
        for (kept in listOf("${B}x", "a${B}u12G4", "${B}u12", "end$B", "cr$B\r", "${B}u" + 0xFF10.toChar() + "041")) {
            assertEquals(kept, unescape(kept))
        }
        // Only the given range is read.
        // zh-CN: 只读取给定的范围.
        assertEquals("b\"", ProjectConfigFallbackScanner.unescape("\"ab${B}\"\"", 2, 5))
    }

    @Test
    fun singleQuotedListItemsAreRead() {
        assertEquals(listOf("a", "b", "c'd") to 18, readList("['a', \"b\", 'c${B}'d']"))
        assertEquals(listOf("a\"b", "x\ty"), readList("[\"a${B}\"b\", 'x${B}ty']").first)
        assertEquals(-1, readList("['a]").second)
        assertEquals(-1, readList("['a\"]").second)
    }

    @Test
    fun largeSingleQuotedInputIsScannedInOnePass() {
        val entries = (0 until 25_000).joinToString(", ") { "'k$it': 'it${B}'s {${"v".repeat(30)}'" }
        val text = "{'name': 'a', 'node': {$entries}, 'main': 'm.js'}"
        assertTrue(text.length > 1_000_000)
        val start = System.nanoTime()
        val scanner = ProjectConfigFallbackScanner(text)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(TOP, scanner.labelAt(text.lastIndexOf("'main'")))
        assertFalse(scanner.strippedText().contains("'k0'"))
        // A loose bound, only to catch a non-linear scan.
        // zh-CN: 宽松的上限, 只用于发现非线性扫描.
        assertTrue("elapsed $elapsedMs ms", elapsedMs < 5_000)
    }

    private fun readList(text: String, from: Int = 0): Pair<List<String>, Int> {
        val items = mutableListOf<String>()
        val end = ProjectConfigFallbackScanner.readStringList(text, from, items)
        return items to end
    }

    private fun blank(text: String) = " ".repeat(text.length)

    private fun unescape(text: String) = ProjectConfigFallbackScanner.unescape(text, 0, text.length)

    private companion object {
        const val NOT_A_KEY = ProjectConfigFallbackScanner.NOT_A_KEY
        const val TOP = ProjectConfigFallbackScanner.TOP_LEVEL
        const val BUILD = ProjectConfigFallbackScanner.BUILD_SECTION
        const val OTHER = ProjectConfigFallbackScanner.OTHER_SECTION
        const val IN_SINGLE = ProjectConfigFallbackScanner.IN_SINGLE_QUOTED

        // A backslash, so that the escapes under test read as written in project.json, and a form feed, which Kotlin has no escape for.
        // zh-CN: 反斜杠, 使被测的转义与 project.json 里的写法一致; 以及换页符, Kotlin 没有它的转义写法.
        val B = 92.toChar().toString()
        val FF = 12.toChar()
    }

}
