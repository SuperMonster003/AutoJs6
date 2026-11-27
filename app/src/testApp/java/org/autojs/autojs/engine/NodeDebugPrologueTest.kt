package org.autojs.autojs.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The prologue of a Node.js debug launch on the first line of the entry (3-Probe Q102 B / Q101 C, T130): the lines the inspector
 * reports are those of the file on disk, and the source map of a TypeScript entry moves its first line by the width of the prologue.
 * zh-CN: Node.js 调试启动放在入口第一行的前置代码 (3-Probe Q102 B / Q101 C, T130): Inspector 报告的行号就是磁盘文件的行号,
 * TypeScript 入口的源映射把第一行按前置代码的宽度右移.
 */
class NodeDebugPrologueTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun project(entry: String): Pair<File, File> {
        val root = folder.newFolder("demo").canonicalFile
        File(root, "project.json").writeText("""{"name":"demo","main":"main.js","type":"node"}""")
        File(root, "lib").mkdirs()
        val main = File(root, "main.js").apply { writeText(entry) }
        return root to main
    }

    private fun request(root: File, main: File) = NodeProjectRunner.Request(
        projectRoot = root,
        entryFile = main,
        workingDirectory = File(root, "lib"),
        argv = listOf("--flag"),
        env = mapOf("B" to "two\nlines", "A" to "1"),
    )

    @Test
    fun aDebugLaunchKeepsTheLinesOfTheEntry() {
        val entry = "const a = 1;\nconsole.log(a);\n"
        val (root, main) = project(entry)
        val debug = NodeProjectRunner.buildResolvedEntryRequest(request(root, main), debugPrologue = true)
        val lines = debug.source.lines()
        assertEquals(0, debug.sourceLineOffset)
        assertTrue(debug.sourceColumnOffset > 0)
        assertEquals("const a = 1;", lines[0].substring(debug.sourceColumnOffset))
        assertEquals("console.log(a);", lines[1])
        val prologue = lines[0].substring(0, debug.sourceColumnOffset)
        assertTrue(prologue.startsWith("\"nodejs\";(process.argv.splice(0, process.argv.length, ..."))
        // One statement: environment and working directory join the argv call; no line break, even inside values.
        // zh-CN: 一条语句: 环境变量与工作目录并入 argv 调用; 不含换行, 值里的换行也已转义.
        assertTrue(prologue.endsWith(", process.env[\"A\"] = \"1\", process.env[\"B\"] = \"two\\nlines\", process.chdir(\"lib\"));"))
        assertEquals(2, prologue.count { it == ';' })
        assertTrue('\n' !in prologue)
    }

    @Test
    fun aShebangLineStaysAsAnEmptyLine() {
        val (root, main) = project("#!/usr/bin/env node\nconst a = 1;\n")
        val debug = NodeProjectRunner.buildResolvedEntryRequest(request(root, main), debugPrologue = true)
        val lines = debug.source.lines()
        assertEquals(debug.sourceColumnOffset, lines[0].length)
        assertEquals("const a = 1;", lines[1])
    }

    @Test
    fun aNormalRunKeepsItsBootstrapLines() {
        val (root, main) = project("const a = 1;\n")
        val normal = NodeProjectRunner.buildResolvedEntryRequest(request(root, main))
        assertEquals(0, normal.sourceColumnOffset)
        assertTrue(normal.source.startsWith("\"nodejs\";\nprocess.argv.splice("))
        assertTrue(normal.source.endsWith("process.chdir(\"lib\");\nconst a = 1;\n"))
        // A generated entry (compiled TypeScript) counts the bootstrap lines. zh-CN: 生成的入口 (编译后的 TypeScript) 计入引导代码的行数.
        val generated = NodeProjectRunner.buildResolvedEntryRequest(request(root, main).copy(entrySource = "let b;\n"))
        assertEquals(generated.source.count { it == '\n' } - 1, generated.sourceLineOffset)
    }

    @Test
    fun theFirstLineMovesRightAndThePrologueMapsToTheFirstStatement() {
        // Mapped first line: the prologue maps to the first position the compiler mapped, its segments move right.
        // zh-CN: 第一行有映射: 前置代码映射到编译器映射的第一个位置, 其映射段右移.
        assertEquals("AAAA,UAAA,EAAE;AACA", NodeDebugSourceMap.prologueMappings("AAAA,EAAE;AACA", 0, 10))
        assertEquals("AAEE,YAAA;AACA", NodeDebugSourceMap.prologueMappings("EAEE;AACA", 0, 10))
        assertEquals("AAEE,EAAA;AACA", NodeDebugSourceMap.prologueMappings("EAEE;AACA", 0, 0))
        assertEquals("AAAA;AACA", NodeDebugSourceMap.prologueMappings("AAAA;AACA", 0, 0))
        // A first line that maps nothing (the "use strict" of a module) is all prologue, so is every line in front.
        // zh-CN: 不映射任何位置的第一行 (模块的 "use strict") 全部属于前置部分, 前面插入的每一行也是.
        assertEquals("AAEI;AAAA;AACA", NodeDebugSourceMap.prologueMappings(";AAEI;AACA", 0, 30))
        assertEquals("AAEI;AAAA;AAAA;AACA", NodeDebugSourceMap.prologueMappings(";AAEI;AACA", 1, 0))
        assertEquals("AAAA;;;", NodeDebugSourceMap.prologueMappings(";;", 1, 0))
    }

    @Test
    fun vlqRoundTrips() {
        val values = listOf(0, 1, -1, 15, 16, -17, 1024, -100000)
        assertEquals(values, NodeDebugSourceMap.decodeVlq(NodeDebugSourceMap.encodeVlq(values)))
        assertEquals(listOf(0, 0, 2, 4), NodeDebugSourceMap.decodeVlq("AAEI"))
    }

    @Test
    fun anInlinedEntryCarriesTheMovedMappings() {
        val map = """{"version":3,"sources":["main.ts"],"mappings":"AAAA;AACA"}"""
        val inlined = NodeDebugSourceMap.inline("\"nodejs\";(x);let a = 1;\nlet b = 2;", map, "/p/main.js", "/p/main.ts", null, columnOffset = 13)
        val comment = inlined.lines().first { it.startsWith(NodeDebugSourceMap.COMMENT_PREFIX) }
        val json = String(java.util.Base64.getDecoder().decode(comment.substringAfter(NodeDebugSourceMap.DATA_URL_PREFIX)))
        assertTrue(json.contains("\"mappings\":\"AAAA,aAAA;AACA\""))
    }
}
