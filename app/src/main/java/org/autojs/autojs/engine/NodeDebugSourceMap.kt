package org.autojs.autojs.engine

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.util.Base64

/**
 * The source map of a TypeScript module compiled for a Node.js debug launch (3-Probe P2.6, Q80 B), inlined into its JavaScript
 * as a `data:` URL so that the inspector reports it in `Debugger.scriptParsed` (`sourceMapURL`) and the frontend maps
 * breakpoints and stack frames to the `.ts` file itself; the CDP traffic is not translated on the Node.js path. The compiler
 * writes `//# sourceMappingURL=<module>.js.map`, a file that does not exist where the module runs, so that comment is replaced.
 * `sources` becomes the path of the original file relative to the directory of the generated module (the URL the frontend
 * resolves it against), `sourcesContent` carries the original text when it is readable and fits, and every line put in front of
 * the module (the project bootstrap and the pre-execute script of an entry) maps to the first line of the original, so a pause on
 * entry that lands in that prologue shows on the first line of the `.ts` file; so do the leading compiled lines that map nothing
 * (the `"use strict"` of an ES module, where the module pauses on entry). Lines of the JavaScript stay where they are: the
 * old comment leaves its line empty and the new one goes on a line after the code, so the host's own TypeScript stack mapping
 * still matches. A map that cannot be read, or a module that would exceed [maxBytes] even without `sourcesContent`, keeps its
 * JavaScript unchanged.
 * zh-CN: Node.js 调试启动所编译 TypeScript 模块的源映射 (3-Probe P2.6, Q80 B), 以 `data:` URL 内联进其 JavaScript, 这样 Inspector 会在
 * `Debugger.scriptParsed` 里报告它 (`sourceMapURL`), 前端据此把断点与栈帧换算到 `.ts` 文件本身; Node.js 这条路不翻译 CDP. 编译器写入的是
 * `//# sourceMappingURL=<module>.js.map`, 该文件在模块运行处并不存在, 所以替换这条注释. `sources` 改为原始文件相对生成模块所在目录 (前端解析
 * 它所依据的 URL) 的路径, 原文可读且放得下时 `sourcesContent` 带上原文, 模块前面插入的每一行 (项目引导代码与入口的预执行脚本) 都映射到原文第 1 行,
 * 这样落在这段前置代码里的入口暂停显示在 `.ts` 文件第 1 行; 编译结果开头不映射任何位置的行 (ES 模块的 `"use strict"`, 模块入口暂停在这里)
 * 同样处理. JavaScript 的行号
 * 不变: 旧注释所在行变为空行, 新注释放在代码之后的一行, 宿主自己的 TypeScript 堆栈换算照样对得上. 源映射读不出, 或去掉 `sourcesContent` 后仍超过
 * [maxBytes] 的模块, 保持原 JavaScript 不变.
 */
internal object NodeDebugSourceMap {

    const val DATA_URL_PREFIX = "data:application/json;charset=utf-8;base64,"
    const val COMMENT_PREFIX = "//# sourceMappingURL="

    /**
     * The mapping of one prologue line: its column 0 at line 1, column 1 of the original, leaving the decoder state where the
     * compiler's mappings start. zh-CN: 一行前置代码的映射: 其第 0 列对应原文第 1 行第 1 列, 解码状态保持在编译器 mappings 的起点.
     */
    private const val PROLOGUE_LINE = "AAAA;"

    private val SOURCE_MAPPING_URL = Regex("(?m)^[ \\t]*//[#@][ \\t]*sourceMappingURL=[^\\r\\n]*")

    /** One compiled module: its source map, the path it runs under, its original file. zh-CN: 一个编译后的模块: 其源映射, 运行时路径, 原始文件. */
    data class Module(val sourceMap: String, val generatedPath: String, val originalFile: File)

    /**
     * [request] with the source maps of [entry] (its main script, moved down by `sourceLineOffset`) and of [modules] (the
     * project modules in `moduleSources`, keyed by their generated paths) inlined; module sources that would exceed the total
     * limit of the runtime keep their compiler comments.
     * zh-CN: 内联了 [entry] (主脚本, 按 `sourceLineOffset` 下移) 与 [modules] (`moduleSources` 里的项目模块, 以生成路径为键) 源映射的 [request];
     * 内联后超过运行时总量上限的模块源码保留编译器原来的注释.
     */
    fun apply(request: NodePluginScriptRequest, entry: Module?, modules: List<Module>): NodePluginScriptRequest {
        val source = entry?.let {
            inline(request.source, it, request.sourceLineOffset, request.sourceColumnOffset, NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES)
        } ?: request.source
        if (modules.isEmpty()) return request.copy(source = source)
        val sources = LinkedHashMap(request.moduleSources)
        for (module in modules) {
            val javaScript = sources[module.generatedPath] ?: continue
            sources[module.generatedPath] = inline(javaScript, module, 0, 0, NodeRuntimeCapabilities.RUNTIME_MODULE_SOURCE_MAX_BYTES)
        }
        val total = sources.values.sumOf { it.toByteArray(Charsets.UTF_8).size.toLong() }
        return request.copy(
            source = source,
            moduleSources = if (total <= NodeRuntimeCapabilities.RUNTIME_MODULE_SOURCES_MAX_BYTES) sources else request.moduleSources,
        )
    }

    private fun inline(javaScript: String, module: Module, lineOffset: Int, columnOffset: Int, maxBytes: Int): String = inline(
        javaScript = javaScript,
        sourceMap = module.sourceMap,
        generatedPath = module.generatedPath,
        originalPath = module.originalFile.path,
        originalContent = readContent(module.originalFile),
        lineOffset = lineOffset,
        maxBytes = maxBytes,
        columnOffset = columnOffset,
    )

    fun inline(
        javaScript: String,
        sourceMap: String,
        generatedPath: String,
        originalPath: String,
        originalContent: String?,
        lineOffset: Int = 0,
        maxBytes: Int = NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES,
        columnOffset: Int = 0,
    ): String {
        require(lineOffset >= 0 && columnOffset >= 0)
        val map = runCatching { JsonParser.parseString(sourceMap).asJsonObject }.getOrNull() ?: return javaScript
        val sources = map.get("sources")?.takeIf { it.isJsonArray }?.asJsonArray
        val mappings = map.get("mappings")?.takeIf { it.isJsonPrimitive }?.asString
        if (sources == null || sources.size() != 1 || mappings == null) return javaScript
        val stripped = SOURCE_MAPPING_URL.replace(javaScript, "")
        val body = if (stripped.isEmpty() || stripped.endsWith('\n')) stripped else stripped + '\n'
        val generated = segmentsOf(generatedPath)
        map.addProperty("file", generated.lastOrNull().orEmpty())
        map.addProperty("sourceRoot", "")
        map.add("sources", JsonArray().apply { add(relativePath(generated.dropLast(1).joinToString("/", prefix = "/"), originalPath)) })
        map.addProperty("mappings", prologueMappings(mappings, lineOffset, columnOffset))
        map.remove("sourcesContent")
        val candidates = buildList {
            if (originalContent != null) add(map.deepCopy().apply { add("sourcesContent", JsonArray().apply { add(originalContent) }) })
            add(map)
        }
        for (candidate in candidates) {
            val inlined = body + commentOf(candidate) + '\n'
            if (inlined.toByteArray(Charsets.UTF_8).size <= maxBytes) return inlined
        }
        return javaScript
    }

    /**
     * [mappings] with the prologue mapped: the [lineOffset] lines in front of the module, the [columnOffset] columns in front of
     * its first line (a debug launch puts the project bootstrap there, Q101 C) and the leading compiled lines that map nothing
     * (the `"use strict"` of an ES module, where it pauses on entry) all map to the first position the compiler mapped, the
     * first statement of the original, so a pause on entry shows there (T130); the segments of the first line move right by
     * [columnOffset]. A map without any segment maps the prologue to line 1, column 1.
     * zh-CN: 映射了前置部分的 [mappings]: 模块前面的 [lineOffset] 行, 其第一行前面的 [columnOffset] 列 (调试启动把项目引导代码放在这里, Q101 C)
     * 与编译结果开头不映射任何位置的行 (ES 模块的 `"use strict"`, 模块入口暂停在这里) 都映射到编译器映射的第一个位置, 即原文的第一条语句,
     * 这样入口暂停显示在那里 (T130); 第一行的映射段右移 [columnOffset] 列. 没有任何映射段的源映射把前置部分映射到第 1 行第 1 列.
     */
    internal fun prologueMappings(mappings: String, lineOffset: Int, columnOffset: Int): String {
        val lines = mappings.split(';')
        val firstMapped = lines.indexOfFirst { it.isNotEmpty() }
        if (firstMapped < 0) return PROLOGUE_LINE.repeat(lineOffset) + mappings
        val segments = lines[firstMapped].split(',')
        val first = decodeVlq(segments[0])
        if (first.size < 4) return PROLOGUE_LINE.repeat(lineOffset) + mappings
        // The first segment of a map is absolute for the source fields; generated columns restart on every line.
        // zh-CN: 源映射第一个映射段的源字段是绝对值; 生成列每行从头算起.
        val target = encodeVlq(listOf(0, first[1], first[2], first[3])) + ";"
        val prologueLines = lineOffset + firstMapped
        val shift = if (prologueLines == 0) columnOffset else 0
        val head = if (prologueLines == 0) {
            if (shift == 0 && first[0] == 0) return mappings
            // The bootstrap at column 0 maps to the first statement, then the compiler's first segment, relative to it.
            // zh-CN: 第 0 列的引导代码映射到第一条语句, 然后是编译器的第一个映射段, 相对于它.
            val moved = encodeVlq(listOf(first[0] + shift, 0, 0, 0) + first.drop(4))
            target.dropLast(1) + "," + (listOf(moved) + segments.drop(1)).joinToString(",")
        } else {
            target + PROLOGUE_LINE.repeat(prologueLines - 1) + encodeVlq(listOf(first[0], 0, 0, 0) + first.drop(4)) +
                segments.drop(1).joinToString("") { ",$it" }
        }
        return (listOf(head) + lines.drop(firstMapped + 1)).joinToString(";")
    }

    private const val VLQ_DIGITS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    internal fun decodeVlq(segment: String): List<Int> {
        val values = ArrayList<Int>(5)
        var value = 0
        var shift = 0
        for (character in segment) {
            val digit = VLQ_DIGITS.indexOf(character)
            if (digit < 0) return emptyList()
            value += (digit and 31) shl shift
            if (digit and 32 != 0) {
                shift += 5
                continue
            }
            values += if (value and 1 != 0) -(value ushr 1) else value ushr 1
            value = 0
            shift = 0
        }
        return values
    }

    internal fun encodeVlq(values: List<Int>): String = buildString {
        for (number in values) {
            var value = if (number < 0) (-number shl 1) or 1 else number shl 1
            do {
                var digit = value and 31
                value = value ushr 5
                if (value != 0) digit = digit or 32
                append(VLQ_DIGITS[digit])
            } while (value != 0)
        }
    }

    /** The text of [file] for `sourcesContent`, or null when it is missing, unreadable or larger than [maxBytes]. zh-CN: 供 `sourcesContent` 用的 [file] 文本, 缺失, 读不出或超过 [maxBytes] 时为 null. */
    fun readContent(file: File, maxBytes: Int = NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES): String? = runCatching {
        file.takeIf { it.isFile && it.length() <= maxBytes }?.readText(Charsets.UTF_8)
    }.getOrNull()

    /** [target] relative to the directory [base], both absolute with `/`; a target outside [base] climbs with `..`. zh-CN: [target] 相对目录 [base] 的路径, 两者都是以 `/` 分隔的绝对路径; 不在 [base] 下时用 `..` 上溯. */
    fun relativePath(base: String, target: String): String {
        val from = segmentsOf(base)
        val to = segmentsOf(target)
        var common = 0
        while (common < from.size && common < to.size - 1 && from[common] == to[common]) common++
        return (List(from.size - common) { ".." } + to.drop(common)).joinToString("/")
    }

    private fun segmentsOf(path: String): List<String> = path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }

    private fun commentOf(map: JsonObject): String =
        COMMENT_PREFIX + DATA_URL_PREFIX + Base64.getEncoder().encodeToString(map.toString().toByteArray(Charsets.UTF_8))

}
