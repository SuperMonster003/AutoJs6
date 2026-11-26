package org.autojs.autojs.core.debug

import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBinding
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The line maps of compiled TypeScript ([DebugTypeScriptSources.lineMapOf], app flavor since docs/inrt-slim/ROADMAP.md
 * P6.13) give the tables the shared debug core tests use ([DebugLineTableSourceMap] in DebugSourcesTest and
 * DebugConsoleOutputTest), so those tests still describe a TypeScript execution.
 *
 * zh-CN: 编译后 TypeScript 的行映射 ([DebugTypeScriptSources.lineMapOf], 自 docs/inrt-slim/ROADMAP.md P6.13 起属于 app 风味)
 * 给出共用调试核心测试所用的表 (DebugSourcesTest 与 DebugConsoleOutputTest 中的 [DebugLineTableSourceMap]), 因此那些测试描述的仍是
 * TypeScript 执行.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class DebugTypeScriptSourcesTest {

    private fun lineMapOf(mappings: String): DebugSourceMap {
        val binding = TypeScriptSourceMapBinding.parse(
            sourceMapText = """{"version":3,"file":"main.js","sourceRoot":"","sources":["main.ts"],"names":[],"mappings":"$mappings"}""",
            generatedSourceName = "/sdcard/p13/main.ts.generated.js",
            expectedGeneratedFileName = "main.js",
            originalSourceName = "/sdcard/p13/main.ts",
        )
        return DebugTypeScriptSources.lineMapOf(binding)
    }

    private fun assertSameLines(table: Map<Int, Int>, actual: DebugSourceMap) {
        val expected = DebugLineTableSourceMap(table)
        for (line in 1..8) {
            assertEquals("original line of generated line $line", expected.originalLineOf(line), actual.originalLineOf(line))
            assertArrayEquals("generated lines of original line $line", expected.generatedLinesOf(line), actual.generatedLinesOf(line))
        }
    }

    @Test
    fun theTableOfDebugSourcesTest() {
        assertSameLines(mapOf(2 to 1, 4 to 3, 5 to 3, 6 to 4), lineMapOf(";AAAA;;AAEA;AAAA;AACA"))
    }

    @Test
    fun theTableOfDebugConsoleOutputTest() {
        assertSameLines(mapOf(2 to 1, 4 to 3), lineMapOf(";AAAA;;AAEA"))
    }

}
