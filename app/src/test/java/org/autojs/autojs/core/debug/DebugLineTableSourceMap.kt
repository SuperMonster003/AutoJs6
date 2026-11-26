package org.autojs.autojs.core.debug

/**
 * A [DebugSourceMap] given as a table of generated line to original line, for the tests of the debug core shared by both
 * flavors. The line maps of compiled TypeScript (DebugTypeScriptSources) belong to the app flavor since
 * docs/inrt-slim/ROADMAP.md P6.13; DebugTypeScriptSourcesTest checks that they give the same tables.
 *
 * zh-CN: 以 "生成行 -> 原始行" 表给出的 [DebugSourceMap], 供两个风味共用的调试核心测试使用. 编译后 TypeScript 的行映射
 * (DebugTypeScriptSources) 自 docs/inrt-slim/ROADMAP.md P6.13 起属于 app 风味; DebugTypeScriptSourcesTest 检查它们给出同样的表.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal class DebugLineTableSourceMap(private val originalByGenerated: Map<Int, Int>) : DebugSourceMap {

    override fun originalLineOf(line: Int): Int = originalByGenerated[line] ?: -1

    override fun generatedLinesOf(line: Int): IntArray =
        originalByGenerated.filterValues { it == line }.keys.sorted().toIntArray()

}
