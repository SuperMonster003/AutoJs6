package org.autojs.autojs.engine

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64

/**
 * The source maps a Node.js debug launch inlines into compiled TypeScript (3-Probe P2.6, Q80 B).
 * zh-CN: Node.js 调试启动内联进编译后 TypeScript 的源映射 (3-Probe P2.6, Q80 B).
 */
class NodeDebugSourceMapTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val map = """{"version":3,"file":"main.js","sourceRoot":"","sources":["../sources/main.ts"],"names":[],"mappings":"AAAA;AACA"}"""

    @Test
    fun theCompilerCommentBecomesAnInlineMapAndTheLinesStay() {
        val javaScript = listOf("\"use strict\";", "let b = 1;", "//# sourceMappingURL=main.js.map").joinToString("\n")
        val inlined = NodeDebugSourceMap.inline(
            javaScript = javaScript,
            sourceMap = map,
            generatedPath = "/sdcard/Scripts/demo/autojs-typescript-entry.generated.js",
            originalPath = "/sdcard/Scripts/demo/main.ts",
            originalContent = "let b: number = 1;\n",
            lineOffset = 2,
        )
        val lines = inlined.lines()
        assertEquals(listOf("\"use strict\";", "let b = 1;"), lines.take(2))
        assertFalse(inlined.contains("main.js.map"))
        val decoded = decode(inlined)
        assertEquals("autojs-typescript-entry.generated.js", decoded.get("file").asString)
        assertEquals("", decoded.get("sourceRoot").asString)
        assertEquals("main.ts", decoded.getAsJsonArray("sources").single().asString)
        assertEquals("let b: number = 1;\n", decoded.getAsJsonArray("sourcesContent").single().asString)
        // Both lines in front of the module map to line 1 of the original, then the compiler's mappings follow.
        // zh-CN: 模块前面的两行都映射到原文第 1 行, 其后是编译器的 mappings.
        assertEquals("AAAA;AAAA;AAAA;AACA", decoded.get("mappings").asString)
    }

    @Test
    fun leadingCompiledLinesWithoutMappingsJoinThePrologue() {
        // An ES module pauses on entry at line 0, its "use strict" line that maps nothing. zh-CN: ES 模块的入口暂停在第 0 行, 即不映射任何位置的 "use strict" 行.
        val esm = """{"version":3,"sources":["main.mts"],"mappings":";AAAA;AACA"}"""
        val javaScript = "\"use strict\";\nconst a = 1;\nconst b = 2;\n//# sourceMappingURL=main.mjs.map"
        assertEquals("AAAA;AAAA;AACA", decode(NodeDebugSourceMap.inline(javaScript, esm, "/p/main.mjs", "/p/main.mts", null)).get("mappings").asString)
        assertEquals("AAAA;AAAA;AAAA;AACA", decode(NodeDebugSourceMap.inline(javaScript, esm, "/p/main.mjs", "/p/main.mts", null, lineOffset = 1)).get("mappings").asString)
        // A map without any segment keeps its lines. zh-CN: 没有任何映射段的源映射保持原有行.
        val empty = """{"version":3,"sources":["main.mts"],"mappings":";;"}"""
        assertEquals("AAAA;;;", decode(NodeDebugSourceMap.inline(javaScript, empty, "/p/main.mjs", "/p/main.mts", null, lineOffset = 1)).get("mappings").asString)
    }

    @Test
    fun aCommentInTheMiddleLeavesItsLineEmpty() {
        val javaScript = "a();\n//# sourceMappingURL=main.js.map\nb();\n"
        val inlined = NodeDebugSourceMap.inline(javaScript, map, "/p/out/main.js", "/p/src/main.ts", null)
        val lines = inlined.lines()
        assertEquals(listOf("a();", "", "b();"), lines.take(3))
        assertTrue(lines[3].startsWith(NodeDebugSourceMap.COMMENT_PREFIX + NodeDebugSourceMap.DATA_URL_PREFIX))
        assertEquals("../src/main.ts", decode(inlined).getAsJsonArray("sources").single().asString)
        assertNull(decode(inlined).get("sourcesContent"))
    }

    @Test
    fun aMapTooLargeDropsTheContentFirstAndThenStaysUnchanged() {
        val javaScript = "a();\n//# sourceMappingURL=main.js.map"
        val content = "x".repeat(10_000)
        val withoutContent = NodeDebugSourceMap.inline(javaScript, map, "/p/main.js", "/p/main.ts", content, maxBytes = 2_000)
        assertNull(decode(withoutContent).get("sourcesContent"))
        assertEquals("main.ts", decode(withoutContent).getAsJsonArray("sources").single().asString)
        assertEquals(javaScript, NodeDebugSourceMap.inline(javaScript, map, "/p/main.js", "/p/main.ts", content, maxBytes = 50))
    }

    @Test
    fun anUnreadableMapLeavesTheJavaScriptAsItIs() {
        val javaScript = "a();\n//# sourceMappingURL=main.js.map"
        assertEquals(javaScript, NodeDebugSourceMap.inline(javaScript, "not json", "/p/main.js", "/p/main.ts", null))
        val twoSources = """{"version":3,"sources":["a.ts","b.ts"],"mappings":"AAAA"}"""
        assertEquals(javaScript, NodeDebugSourceMap.inline(javaScript, twoSources, "/p/main.js", "/p/main.ts", null))
        val noMappings = """{"version":3,"sources":["a.ts"]}"""
        assertEquals(javaScript, NodeDebugSourceMap.inline(javaScript, noMappings, "/p/main.js", "/p/main.ts", null))
    }

    @Test
    fun relativePathsClimbOutOfTheGeneratedDirectory() {
        assertEquals("main.ts", NodeDebugSourceMap.relativePath("/sdcard/Scripts/demo", "/sdcard/Scripts/demo/main.ts"))
        assertEquals("../../src/lib/a.ts", NodeDebugSourceMap.relativePath("/p/dist/lib", "/p/src/lib/a.ts"))
        assertEquals("x.ts", NodeDebugSourceMap.relativePath("/", "/x.ts"))
        assertEquals("../src/a.ts", NodeDebugSourceMap.relativePath("C:\\p\\dist", "C:\\p\\src\\a.ts"))
    }

    @Test
    fun aProjectInlinesTheEntryAndEveryPrecompiledModule() {
        val root = folder.root.canonicalFile
        val mainTs = File(root, "src/main.ts").apply { parentFile.mkdirs(); writeText("import { a } from './lib/a';\n") }
        val aTs = File(root, "src/lib/a.ts").apply { parentFile.mkdirs(); writeText("export const a = 1;\n") }
        val mainJs = File(root, "dist/main.js").path
        val aJs = File(root, "dist/lib/a.js").path
        val packageJson = File(root, "package.json").path
        val entryJs = "require('./lib/a');\n//# sourceMappingURL=main.js.map"
        val request = NodePluginScriptRequest(
            source = "boot();\nboot();\n$entryJs",
            sourceName = mainJs,
            sourceLineOffset = 2,
            moduleSources = linkedMapOf(
                packageJson to "{}",
                mainJs to entryJs,
                aJs to "exports.a = 1;\n//# sourceMappingURL=a.js.map",
            ),
        )
        val modules = listOf(
            NodeDebugSourceMap.Module(map, mainJs, mainTs),
            NodeDebugSourceMap.Module(map.replace("main", "a"), aJs, aTs),
            // A module that is not among the module sources is left out. zh-CN: 不在模块源码里的模块被跳过.
            NodeDebugSourceMap.Module(map, File(root, "dist/lib/b.js").path, File(root, "src/lib/b.ts")),
        )
        val result = NodeDebugSourceMap.apply(request, modules.first(), modules)

        assertTrue(result.source.startsWith("boot();\nboot();\nrequire('./lib/a');\n"))
        val entry = decode(result.source)
        assertEquals("AAAA;AAAA;AAAA;AACA", entry.get("mappings").asString)
        assertEquals("../src/main.ts", entry.getAsJsonArray("sources").single().asString)
        assertEquals("import { a } from './lib/a';\n", entry.getAsJsonArray("sourcesContent").single().asString)

        assertEquals(listOf(packageJson, mainJs, aJs), result.moduleSources.keys.toList())
        assertEquals("{}", result.moduleSources[packageJson])
        assertEquals("AAAA;AACA", decode(result.moduleSources.getValue(mainJs)).get("mappings").asString)
        val a = decode(result.moduleSources.getValue(aJs))
        assertEquals("a.js", a.get("file").asString)
        assertEquals("../../src/lib/a.ts", a.getAsJsonArray("sources").single().asString)
        assertEquals("export const a = 1;\n", a.getAsJsonArray("sourcesContent").single().asString)
        // Everything else of the request stays. zh-CN: 请求的其余部分不变.
        assertEquals(request.copy(source = result.source, moduleSources = result.moduleSources), result)
    }

    @Test
    fun aSingleFileOnlyChangesTheMainScript() {
        val request = NodePluginScriptRequest(source = "a();\n//# sourceMappingURL=main.js.map", sourceName = "main.js", moduleSources = mapOf("x.js" to "1"))
        val result = NodeDebugSourceMap.apply(request, NodeDebugSourceMap.Module(map, "/p/main.js", File("/p/main.ts")), emptyList())
        assertNotNull(decode(result.source))
        assertEquals(request.moduleSources, result.moduleSources)
    }

    private fun decode(javaScript: String): JsonObject {
        val prefix = NodeDebugSourceMap.COMMENT_PREFIX + NodeDebugSourceMap.DATA_URL_PREFIX
        val comment = javaScript.lines().single { it.startsWith(prefix) }
        return JsonParser.parseString(String(Base64.getDecoder().decode(comment.removePrefix(prefix)), Charsets.UTF_8)).asJsonObject
    }

}
