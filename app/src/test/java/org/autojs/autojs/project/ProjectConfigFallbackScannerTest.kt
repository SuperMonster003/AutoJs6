package org.autojs.autojs.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests of the linear scanner used by the fallback parser of project.json
 * (docs/issues/ROADMAP.md D10 / D11 / D13 - D15 / D18 / D19 / D27, T20 / T22 / T25 - T28 / T75 - T78 / T120 - T122).
 * The fallback parser itself is covered on a device by `ProjectConfigFallbackCoverageTest`.
 *
 * zh-CN:
 *
 * project.json 兜底解析所用线性扫描器的单元测试 (docs/issues/ROADMAP.md D10 / D11 / D13 - D15 / D18 / D19 / D27, T20 / T22 / T25 - T28 / T75 - T78 / T120 - T122).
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
    fun unquotedListItemsAreRead() {
        // Unquoted items are read by the literal rules of string values (D27, T120): the keywords in any letter case give
        // "true" / "false", any other literal (a number included) the text as written, and a quote inside a literal is an ordinary character.
        // zh-CN: 未加引号的项按字符串值的字面量规则读取 (D27, T120): 关键字 (大小写不限) 得到 "true" / "false", 其他字面量 (包括数值)
        // 得到原文, 字面量内部的引号是普通字符.
        val text = "[a.js, b.js]"
        assertEquals(listOf("a.js", "b.js") to text.length, readList(text))
        assertEquals(listOf("a b.js", "c.js", "d.js", "e\"f\".js", "it's"), readList("""["a b.js", c.js, 'd.js', e"f".js, it's]""").first)
        assertEquals(
            listOf("true", "false", "1.0", "007", "-0", "12", "+1", "0x1A", "nullx", "truey"),
            readList("[TRUE, False, 1.0, 007, -0, 12, +1, 0x1A, nullx, truey]").first,
        )
        // Commas, colons and brackets inside quoted items stay in them.
        // zh-CN: 引号项内的逗号, 冒号与方括号保留在项中.
        assertEquals(listOf("x, y", "p: q", "[z]", "a]b", "m"), readList("""["x, y", 'p: q', "[z]", 'a]b', m]""").first)
        // A Unicode space character is part of a literal, as in Gson (T120).
        // zh-CN: Unicode 空格类字符属于字面量, 与 Gson 相同 (T120).
        assertEquals(listOf("${NBSP}a", "b$NBSP"), readList("[${NBSP}a, b$NBSP]").first)
    }

    @Test
    fun semicolonsAndCommentsInLists() {
        // Semicolons separate items as commas do, and comments between tokens are skipped (T120).
        // zh-CN: 分号与逗号一样分隔各项, 记号之间的注释跳过 (T120).
        assertEquals(listOf("a", "b", "c", "d"), readList("[a; b /* x, y */ , c # z, w\n, d // ]\n]").first)
        assertEquals(listOf("a"), readList("[a//b\n]").first)
        assertEquals(listOf("a", "b"), readList("[/* a */ a,\r# b\rb]").first)
    }

    @Test
    fun emptyAndNullItemsAreSkipped() {
        // Gson keeps a null element for each of these items (Q122); a list whose items are all skipped is an empty list (T122).
        // zh-CN: Gson 为这些项各保留一个 null 元素 (Q122); 各项都被跳过的列表是空列表 (T122).
        val text = "[a.js, null, b.js]"
        assertEquals(listOf("a.js", "b.js") to text.length, readList(text))
        val cases = listOf(
            "[a,]" to listOf("a"), "[,a]" to listOf("a"), "[a,,b]" to listOf("a", "b"), "[\"a\",]" to listOf("a"),
            "[a; ;]" to listOf("a"), "[a, # c\n]" to listOf("a"), "[,]" to listOf<String>(), "[ , ]" to listOf<String>(),
            "[NULL, Null]" to listOf<String>(),
        )
        for ((input, expected) in cases) {
            assertEquals(input, expected to input.length, readList(input))
        }
    }

    @Test
    fun otherValuesAreNotStringLists() {
        // Gson fails on each of these lists as well (T121).
        // zh-CN: Gson 同样无法读取这些列表 (T121).
        val texts = listOf(
            "[\"a\" \"b\"]", "[\"a\"", "[\"a", "[\"a$B\"]", "[{\"a\": 1}]", "\"a\"", "", "[", "[ ",
            "[a \"b\"]", "[a b]", "[\"a\" b]", "[a: b]", "[a=b]", "[a /b]", "[a${B}b]", "[[a], b]", "[a, [b]]", "[{x: 1}]",
            "[a,", "[a, \"b", "[a#b]", "[a /* b]", "[/]", "[a", "[a$FF]", "['a, b]",
        )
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
    fun largeUnquotedListIsReadInOnePass() {
        val text = (0 until 90_000).joinToString(", ", "[", "]") { if (it % 3 == 0) "null" else "assets-p26-$it.js" }
        assertTrue(text.length > 1_000_000)
        val items = mutableListOf<String>()
        val start = System.nanoTime()
        val end = ProjectConfigFallbackScanner.readStringList(text, 0, items)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(text.length, end)
        assertEquals(60_000, items.size)
        assertEquals("assets-p26-89999.js", items.last())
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
    fun keysInOrder() {
        val text = """{'name': 'say "main": 1', "comment": "'icon': 2", /* 'type': 3 */ // "slug": "s"
            |"version": '5'}""".trimMargin()
        val keys = ProjectConfigFallbackScanner(text).keys()
        // A key inside a single-quoted string does not count, nor a single-quoted key where the scan found no key (T27).
        // A double-quoted key still counts anywhere else, as in P8 (Q14, T76), with the label NOT_A_KEY.
        // zh-CN: 单引号字符串内部的键不计入, 扫描未认作键的位置上的单引号键也不计入 (T27).
        // zh-CN: 其他位置的双引号键仍计入, 与 P8 相同 (Q14, T76), 标签为 NOT_A_KEY.
        assertEquals(listOf("name", "comment", "slug", "version"), keys.map { it.name })
        assertEquals(listOf(TOP, TOP, NOT_A_KEY, TOP), keys.map { it.label })
        assertEquals(listOf(text.indexOf("'name'"), text.indexOf("\"comment\""), text.indexOf("\"slug\""), text.indexOf("\"version\"")), keys.map { it.start })
        keys.forEach { assertEquals(':', text[it.colon]) }
    }

    @Test
    fun escapedKeyNamesAreUnescapedAndSanitized() {
        // D18 (T75): the name of a key is unescaped as Gson reads it, then sanitized as Gson compares it, section names included.
        // zh-CN: D18 (T75): 键名按 Gson 的读法反转义, 再按 Gson 的比较方式清洗, 段名同样如此.
        val text = "{\"n${B}u0061me\": \"a\", 'Version${B}u005fName': '1', \"${B}u006caunch\": {\"Hide_Logs\": true}, \"bu${B}u0069ld\": {\"${B}u0069d\": \"x\"}}"
        val scanner = ProjectConfigFallbackScanner(text)
        val keys = scanner.keys()
        assertEquals(listOf("name", "Version_Name", "launch", "Hide_Logs", "build", "id"), keys.map { it.name })
        assertEquals(listOf("name", "versionname", "launch", "hidelogs", "build", "id"), keys.map { it.sanitizedName })
        assertEquals(listOf(TOP, TOP, TOP, OTHER, TOP, BUILD), keys.map { it.label })
        assertEquals("launch", scanner.launchSectionKey())
        assertEquals("build", scanner.buildSectionKey())
    }

    @Test
    fun escapedSectionNamesAreStripped() {
        val text = "{\"n${B}u006fde\": {\"permissions\": [\"x\"]}, \"${B}u0062un\": {\"name\": \"b\"}, \"Ag${B}u0065nt\": [1], \"name\": \"a\"}"
        val scanner = ProjectConfigFallbackScanner(text)
        assertFalse(scanner.strippedText().contains("permissions"))
        assertFalse(scanner.strippedText().contains("\"b\""))
        assertFalse(scanner.strippedText().contains("[1]"))
        assertEquals(listOf("node", "bun", "Agent", "name"), scanner.keys().map { it.name })
    }

    @Test
    fun unquotedKeysAndSectionNames() {
        // D19 (T77): keys may be unquoted literals, section names included; the keys inside node / bun / agent do not count.
        // zh-CN: D19 (T77): 键可以是未加引号的字面量, 段名也是; node / bun / agent 段内的键不计入.
        val text = """{name: a, node: {permissions: [x], name: b}, launch_config: {hideLogs: true}, build: {id: c, x: {id: d}}, bun: [y]}"""
        val scanner = ProjectConfigFallbackScanner(text)
        val keys = scanner.keys()
        assertEquals(listOf("name", "node", "launch_config", "hideLogs", "build", "id", "x", "id", "bun"), keys.map { it.name })
        assertEquals(listOf(TOP, TOP, TOP, OTHER, TOP, BUILD, BUILD, OTHER, TOP), keys.map { it.label })
        assertFalse(scanner.strippedText().contains("permissions"))
        assertFalse(scanner.strippedText().contains("[y]"))
        assertEquals(TOP, scanner.labelAt(text.indexOf("name")))
        assertEquals("launch_config", scanner.launchSectionKey())
        assertEquals("build", scanner.buildSectionKey())
    }

    @Test
    fun literalsWithQuotesAndEscapedQuotes() {
        // A quote inside a literal is a literal character, so x"name" is one key; an escaped quote does not end a double-quoted key.
        // zh-CN: 字面量中间的引号是普通字符, 所以 x"name" 是一个键; 被转义的引号不结束双引号键.
        val text = "{x\"name\": 1, \"a${B}\"main\": 2, it's: 3, \"icon\" /* c */ : \"i\"}"
        val keys = ProjectConfigFallbackScanner(text).keys()
        assertEquals(listOf("x\"name\"", "a\"main", "it's", "icon"), keys.map { it.name })
        assertEquals(listOf("xname", "amain", "its", "icon"), keys.map { it.sanitizedName })
        assertEquals(listOf(TOP, TOP, TOP, TOP), keys.map { it.label })
    }

    @Test
    fun colonsAndCommasInStringValuesAreNotKeys() {
        val text = """{"slug": "a, version: 2, \"name\": b", 'main': 'm, "icon": 1', "type": "c:/d"}"""
        val keys = ProjectConfigFallbackScanner(text).keys()
        assertEquals(listOf("slug", "main", "type"), keys.map { it.name })
    }

    @Test
    fun readStringValues() {
        assertEquals("a${'\t'}b" to 6, readString("\"a${B}tb\","))
        assertEquals("x" to 3, readString("'x'"))
        assertEquals("abc" to 3, readString("abc, d"))
        assertEquals("it's" to 4, readString("it's}"))
        assertEquals("12.5" to 4, readString("12.5,"))
        // Keywords as the lenient mode of Gson reads them; null is not a value (Q79).
        // zh-CN: 关键字按 Gson 宽松模式的读法; null 不算值 (Q79).
        assertEquals("true" to 4, readString("TRUE"))
        assertEquals("false" to 5, readString("False}"))
        assertEquals("nullable" to 8, readString("nullable"))
        assertEquals(null to -1, readString("null"))
        assertEquals(null to -1, readString("NULL,"))
        // A literal followed by a colon is the next key, not a value (T77).
        // zh-CN: 后跟冒号的字面量是下一个键, 不是值 (T77).
        assertEquals(null to -1, readString("version : 1"))
        assertEquals(null to -1, readString("C:${B}a.png"))
        assertEquals(null to -1, readString("\"abc"))
        assertEquals(null to -1, readString("{"))
        assertEquals(null to -1, readString(""))
    }

    @Test
    fun readNumberValues() {
        assertEquals("12" to 4, readNumber("\"12\""))
        assertEquals("7" to 3, readNumber("'7',"))
        assertEquals("12" to 2, readNumber("12.5"))
        assertEquals(null to -1, readNumber("-1"))
        assertEquals(null to -1, readNumber("x"))
        // Only ASCII digits (T78).
        // zh-CN: 只认 ASCII 数字 (T78).
        assertEquals(null to -1, readNumber("${0x663.toChar()}"))
    }

    @Test
    fun readBooleanValues() {
        assertEquals(true to 4, readBoolean("TRUE"))
        assertEquals(false to 7, readBoolean("'false'"))
        assertEquals(true to 6, readBoolean("\"True\","))
        assertEquals(true to 4, readBoolean("truex"))
        assertEquals(null to -1, readBoolean("yes"))
        assertEquals(null to -1, readBoolean(""))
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

    private fun readString(text: String): Pair<String?, Int> {
        var value: String? = null
        val end = ProjectConfigFallbackScanner.readStringValue(text, 0) { value = it }
        return value to end
    }

    private fun readNumber(text: String): Pair<String?, Int> {
        var value: String? = null
        val end = ProjectConfigFallbackScanner.readNumberValue(text, 0) { value = it }
        return value to end
    }

    private fun readBoolean(text: String): Pair<Boolean?, Int> {
        var value: Boolean? = null
        val end = ProjectConfigFallbackScanner.readBooleanValue(text, 0) { value = it }
        return value to end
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

        // A no-break space, a Unicode space character that Gson reads as part of a literal.
        // zh-CN: 不间断空格, Gson 把这个 Unicode 空格类字符读作字面量的一部分.
        val NBSP = 0xA0.toChar()
    }

}
