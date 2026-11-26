package org.autojs.autojs.apkbuilder.template

import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.project.ProjectConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.lang.reflect.InvocationTargetException

/**
 * Coverage of the fallback parser (`ProjectConfig.tryReadCrucialData`) compared with the Gson path
 * (docs/issues/ROADMAP.md P8.1, P9.1, P15.2 and P26.2, decisions D9 - D11, D13 - D15, D18, D19 and D27).
 *
 * Groups:
 * - g: the 18 top-level aliases that the fallback parser lacked before P8.2 (D9), each read from the same input by Gson and by the fallback,
 *      the fields must be the same and the alias must be kept when written back.
 * - h: canonical keys `id`, `number`, `time` of the `build` section (and its alias `buildInfo`), which the fallback parser lacked before P8.2 (D10),
 *      and the 6 aliases `buildId`, `build_id` etc. as the control. The section is looked up by the name written in the input
 *      (the fallback parser wrote `buildInfo` back as `build` before P9.2, D13).
 * - i: counter examples, inputs whose `node`, `bun` and `agent` sections, nested objects or string values contain the same key names (D10 / D11);
 *      plus a list whose strings contain commas (P8.2 reads list values in one pass);
 *      all fields read by the fallback parser must equal those read by Gson from the same input (or from the input completed with the missing brackets).
 * - j: sections written with an alias of their name (`launch`, `buildInfo`, with case and underscore variants), which the fallback parser
 *      wrote back with the canonical name before P9.2 (D13); the canonical names and an alias followed by the canonical name as the control.
 * - k: escapes in string values and list items (quotes, backslashes, control characters, Unicode escapes), which the fallback parser kept
 *      as written before P9.2 (D14); escapes that Gson rejects, kept as written, as the control.
 * - l: single-quoted keys and values, which the fallback parser did not read before P9.2, and brackets or keys inside single-quoted strings (D15);
 *      an apostrophe inside an unquoted literal, an unclosed single quote and single-quoted keys inside a double-quoted string or a comment as the control.
 * - m: combinations of D13, D14 and D15.
 * - n: key names written with escapes (D18): top-level keys and aliases, keys in the `launchConfig` and `build` sections, section names
 *      and single-quoted keys, which the fallback parser compared as written before P15.2; the sections `node`, `bun` and `agent`
 *      named with escapes, generic words outside the top level and an escaped quote inside a key name as the counter examples.
 * - o: unquoted keys, string values and section names (D19), read by the literal rules of the lenient mode of Gson, which the fallback parser
 *      did not read before P15.2; numbers and keywords given to string fields; the sections `node`, `bun` and `agent` named without quotes
 *      or holding unquoted keys, colons and commas inside string values and a quote inside an unquoted key as the counter examples.
 *      Groups j - o and q compare all fields read by the fallback parser with those read by Gson, and the JSON saved by both paths with the keys sorted
 *      (the sections `node`, `bun` and `agent`, which only Gson reads, left out); where the input names a section with an alias,
 *      the saved JSON must keep that name at the top level.
 * - p: performance, about 1 MB of input (a `node` section, an `assets` list, a double-quoted string with escapes and a single-quoted string);
 *      the time of each read is written to `files/issue596-p8-perf/` of the target app.
 * - q: unquoted list items (D27), read by the same literal rules as string values (T120), which the fallback parser did not read
 *      before P26.2: unquoted and mixed lists, commas, colons and brackets inside quoted items, numbers and keywords as items,
 *      semicolons and comments between items, empty items and a trailing comma (skipped, Q122); nested lists, an item followed by
 *      a colon or by another item and an unclosed list (not read, T121), lists inside the sections `node`, `bun` and `agent`
 *      and generic words outside the top level as the counter examples. For the inputs that Gson rejects as a whole, the reference
 *      leaves out the list that is not read, and it leaves out the empty and null items that Gson keeps as null elements (Q122).
 *
 * zh-CN:
 *
 * 兜底解析 (`ProjectConfig.tryReadCrucialData`) 与 Gson 路径的对照覆盖 (docs/issues/ROADMAP.md P8.1, P9.1, P15.2 与 P26.2, 决定 D9 - D11, D13 - D15, D18, D19 与 D27).
 *
 * 分组:
 * - g: P8.2 之前兜底解析缺少的 18 个顶层别名 (D9), 同一输入分别经 Gson 与兜底读取, 字段应相同, 写回时应保留别名.
 * - h: `build` 段 (及其别名 `buildInfo`) 的规范键 `id`, `number`, `time`, P8.2 之前兜底解析缺少 (D10),
 *      另有 `buildId`, `build_id` 等 6 个别名作对照. 按输入里写的段名取段 (P9.2 之前兜底把 `buildInfo` 写回为 `build`, D13).
 * - i: 反例, `node`, `bun`, `agent` 三段, 嵌套对象或字符串值里含同名键的输入 (D10 / D11);
 *      另有字符串内含逗号的列表 (P8.2 起列表值一遍读出); 兜底读到的全部字段应与 Gson 从同一输入 (或补齐缺失括号后的输入) 读到的相同.
 * - j: 用段名别名 (`launch`, `buildInfo`, 及其大小写与下划线变体) 写的段, P9.2 之前兜底写回时改为规范名 (D13);
 *      规范名, 以及别名之后跟规范名的输入作对照.
 * - k: 字符串值与列表项里的转义 (引号, 反斜杠, 控制字符, Unicode 转义), P9.2 之前兜底原样保留 (D14);
 *      Gson 会拒绝, 兜底原样保留的转义作对照.
 * - l: 单引号写的键与值 (P9.2 之前兜底不读), 以及单引号字符串里的括号或键 (D15);
 *      未加引号字面量中间的撇号, 没有闭引号的单引号, 双引号字符串或注释里单引号写的键作对照.
 * - m: D13, D14, D15 的组合.
 * - n: 用转义写的键名 (D18): 顶层键与别名, `launchConfig` 段与 `build` 段内的键, 段名, 单引号写的键, P15.2 之前兜底按原文比较;
 *      用转义写段名的 `node`, `bun`, `agent` 三段, 顶层之外的通用词, 键名里被转义的引号作反例.
 * - o: 未加引号的键, 字符串值与段名 (D19), 按 Gson 宽松模式的字面量规则读取, P15.2 之前兜底不读; 交给字符串字段的数值与关键字;
 *      段名未加引号或段内键未加引号的 `node`, `bun`, `agent` 三段, 字符串值里的冒号与逗号, 未加引号的键中间的引号作反例.
 *      j - o 组与 q 组比较兜底与 Gson 读到的全部字段, 以及两条路径保存的 JSON (按键排序, 去掉只有 Gson 读取的 `node`, `bun`, `agent` 三段);
 *      输入用别名写段名时, 保存的 JSON 应在顶层保留该写法.
 * - p: 性能, 约 1 MB 的输入 (`node` 段, `assets` 列表, 含转义的双引号字符串, 单引号字符串); 每次读取的耗时写入目标应用的 `files/issue596-p8-perf/`.
 * - q: 未加引号的列表项 (D27), 与字符串值按相同的字面量规则读取 (T120), P26.2 之前兜底不读: 未加引号的列表与混合列表,
 *      引号内含逗号, 冒号与方括号的项, 作为列表项的数值与关键字, 项之间的分号与注释, 空项与尾逗号 (跳过, Q122);
 *      嵌套列表, 项后接冒号或另一项, 没有闭合的列表 (不读, T121), `node`, `bun`, `agent` 三段内的列表, 顶层之外的通用词作反例.
 *      对 Gson 整体拒绝的输入, 参照文本去掉不读的那个列表; 参照文本也去掉 Gson 保留为 null 元素的空项与 null 项 (Q122).
 */
@RunWith(Parameterized::class)
class ProjectConfigFallbackCoverageTest(private val case: Case) {

    data class Case(
        val group: String,
        val label: String,
        // Text given to the fallback parser.
        // zh-CN: 交给兜底解析的文本.
        val input: String,
        // Valid JSON read by Gson as the expected result; differs from [input] only for truncated or broken inputs.
        // zh-CN: 由 Gson 读取作为预期结果的合法 JSON; 只有截断或损坏的输入才与 [input] 不同.
        val reference: String = input,
        // Groups g and h: the key written in the input, its canonical key and the section that holds it (null for top level).
        // zh-CN: g 组与 h 组: 输入中写的键, 其规范键, 以及所在的段 (顶层为 null).
        val key: String? = null,
        val canonicalKey: String? = null,
        val section: String? = null,
        // Groups j - m: top-level section keys written in the input with their canonical key, checked in the saved JSON.
        // zh-CN: j - m 组: 输入中写的顶层段名及其规范名, 在保存的 JSON 中检查.
        val sections: List<Pair<String, String>> = emptyList(),
    ) {
        val id get() = "$group-$label"

        override fun toString() = id
    }

    @Test
    fun fallback() {
        // Ensure the target Application (and GlobalAppContext used by LaunchConfig) is ready.
        // zh-CN: 确保目标 Application (以及 LaunchConfig 使用的 GlobalAppContext) 已就绪.
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

        when (case.group) {
            "g", "h" -> verifyKeyRoundTrip()
            "i" -> verifySnapshot(readWithFallbackParser(case.input))
            "j", "k", "l", "m", "n", "o", "q" -> verifyAgainstGson()
            "p" -> verifyPerformance()
            else -> throw IllegalArgumentException("Unknown group: ${case.group}")
        }
    }

    private fun verifyKeyRoundTrip() {
        val key = case.key!!
        val canonicalKey = case.canonicalKey!!
        val viaGson = readWithGson(case.input)
        val viaFallback = readWithFallbackParser(case.input)
        val expected = expectedValue(case.input, case.section, key)

        assertEquals("Gson read: $canonicalKey", expected, fieldOf(viaGson, canonicalKey))
        assertEquals("fallback read: $canonicalKey", expected, fieldOf(viaFallback, canonicalKey))
        verifySnapshot(viaFallback, viaGson)

        // The key is written back as it was read, with the same JSON value as the Gson path writes.
        // zh-CN: 键按读取时的原样写回, JSON 值与 Gson 路径写回的相同.
        val savedViaFallback = JSONObject(viaFallback.toJson(true))
        val savedViaGson = JSONObject(viaGson.toJson(true))
        val holderViaFallback = holderOf(savedViaFallback)
        val holderViaGson = holderOf(savedViaGson)
        assertTrue("fallback save: key \"$key\" is kept, got $holderViaFallback", holderViaFallback.has(key))
        if (key != canonicalKey) {
            assertFalse("fallback save: canonical key \"$canonicalKey\" is not added, got $holderViaFallback", holderViaFallback.has(canonicalKey))
        }
        assertEquals("fallback save: JSON value of \"$key\"", holderViaGson.get(key).toString(), holderViaFallback.get(key).toString())
        assertEquals("fallback save: ${case.section ?: "top level"} written back", holderViaGson.toString(), holderViaFallback.toString())

        val reread = ProjectConfig.fromJson(savedViaFallback.toString())
        assertNotNull("fallback save: re-read", reread)
        assertEquals("fallback save: $canonicalKey after re-read", expected, fieldOf(reread!!, canonicalKey))
    }

    private fun verifySnapshot(viaFallback: ProjectConfig, viaGson: ProjectConfig = readWithGson(case.reference)) {
        val expected = snapshot(viaGson)
        val actual = snapshot(viaFallback)
        val differences = expected.keys.filter { expected[it] != actual[it] }.map { "$it: Gson ${brief(expected[it])}, fallback ${brief(actual[it])}" }
        assertTrue("fields read by the fallback parser differ from Gson: $differences", differences.isEmpty())
    }

    private fun verifyAgainstGson() {
        val viaGson = readWithGson(case.reference)
        val viaFallback = readWithFallbackParser(case.input)
        verifySnapshot(viaFallback, viaGson)

        // Saved with the same keys and JSON values as the Gson path saves (in any key order).
        // zh-CN: 保存的键与 JSON 值与 Gson 路径保存的相同 (键序不限).
        val savedViaGson = withoutSkippedSections(JSONObject(viaGson.toJson(true)))
        val savedViaFallback = withoutSkippedSections(JSONObject(viaFallback.toJson(true)))
        assertEquals("fallback save: saved JSON (keys sorted)", canonical(savedViaGson), canonical(savedViaFallback))
        val keys = savedViaFallback.keys().asSequence().toList()
        case.sections.forEach { (key, canonicalKey) ->
            assertTrue("fallback save: section key \"$key\" is kept, got $keys", savedViaFallback.has(key))
            if (key != canonicalKey) {
                assertFalse("fallback save: canonical key \"$canonicalKey\" is not added, got $keys", savedViaFallback.has(canonicalKey))
            }
        }
    }

    private fun verifyPerformance() {
        val gsonStart = System.nanoTime()
        val viaGson = readWithGson(case.reference)
        val gsonMs = (System.nanoTime() - gsonStart) / 1_000_000

        val timings = mutableListOf<Long>()
        var viaFallback: ProjectConfig? = null
        var error: Throwable? = null
        repeat(PERFORMANCE_ROUNDS) {
            val start = System.nanoTime()
            try {
                viaFallback = readWithFallbackParser(case.input)
            } catch (e: Throwable) {
                error = (e as? InvocationTargetException)?.targetException ?: e
            }
            timings += (System.nanoTime() - start) / 1_000_000
        }
        val median = timings.sorted()[timings.size / 2]
        writePerformanceEvidence(
            "length=${case.input.length} fallbackMs=${timings.joinToString(",")} medianMs=$median gsonMs=$gsonMs" +
                    (error?.let { " error=${it.javaClass.name}: ${it.message.orEmpty().take(200)}" } ?: "")
        )
        assertTrue("fallback parser failed: $error", error == null)
        verifySnapshot(viaFallback!!, viaGson)
        assertTrue("median time of the fallback parser $median ms exceeds $PERFORMANCE_LIMIT_MS ms", median < PERFORMANCE_LIMIT_MS)
    }

    // The section is looked up by the name written in the input, which both paths keep since P9.2 (D13).
    // zh-CN: 按输入里写的段名取段, P9.2 起两条路径都保留该写法 (D13).
    private fun holderOf(saved: JSONObject): JSONObject = when (val section = case.section) {
        null -> saved
        else -> saved.optJSONObject(section) ?: throw AssertionError("section \"$section\" is not saved, got ${saved.keys().asSequence().toList()}")
    }

    private fun writePerformanceEvidence(content: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), PERFORMANCE_DIR_NAME).apply { mkdirs() }
        File(dir, "${case.id}.txt").writeText(content)
    }

    companion object {

        private const val CONFIG_PATH = "/p8/project.json"
        private const val PERFORMANCE_DIR_NAME = "issue596-p8-perf"
        private const val PERFORMANCE_ROUNDS = 3
        private const val PERFORMANCE_LIMIT_MS = 30_000L
        private const val ONE_MB = 1 shl 20

        private val BASE = listOf(
            "name" to q("P8 Project"),
            "packageName" to q("org.autojs.test.p8"),
            "versionName" to q("1.0.0"),
            "versionCode" to "1",
            "main" to q("main.js"),
        )

        private val MAIN_ALIASES = listOf("mainName", "mainScript", "mainScriptName", "mainScriptFile", "mainScriptFileName", "mainFile", "mainFileName")

        // The 18 top-level aliases (D9): key, canonical key, JSON value.
        // zh-CN: 18 个顶层别名 (D9): 键, 规范键, JSON 值.
        private val TOP_LEVEL_ALIASES = listOf(
            Triple("projectName", "name", q("P8 Alias Name")),
            Triple("version", "versionName", q("8.1.0")),
            Triple("package", "packageName", q("org.autojs.test.p8.alias")),
        ) + MAIN_ALIASES.map { Triple(it, "main", q("p8-main.js")) } + listOf(
            Triple("iconPath", "icon", q("images/p8.png")),
            Triple("signatureSchemes", "signatureScheme", q("V1 + V2 + V3")),
            Triple("signature", "signatureScheme", q("V2 + V3")),
            Triple("ignoredDirs", "excludeDirs", """["p8-ignored", "p8-tmp"]"""),
            Triple("ignore", "excludeDirs", """["p8-ignore"]"""),
            Triple("features", "useFeatures", """["continuation"]"""),
            Triple("feature", "useFeatures", """["continuation"]"""),
            Triple("featureList", "useFeatures", """["continuation"]"""),
        )

        // Keys of the build section: key, canonical key, JSON value.
        // zh-CN: build 段的键: 键, 规范键, JSON 值.
        private val BUILD_KEYS = listOf(
            Triple("id", "id", q("p8-build-id")),
            Triple("number", "number", "81"),
            Triple("time", "time", "1762934400000"),
        )
        private val BUILD_ALIASES = listOf(
            Triple("buildId", "id", q("p8-build-id")),
            Triple("buildNumber", "number", "82"),
            Triple("buildTime", "time", "1762934400001"),
            Triple("build_id", "id", q("p8-build-id-2")),
            Triple("build_number", "number", "83"),
            Triple("build_time", "time", "1762934400002"),
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Case> {
            val g = TOP_LEVEL_ALIASES.map { (alias, canonical, value) ->
                Case("g", alias, project(BASE.filter { it.first != canonical } + (alias to value)), key = alias, canonicalKey = canonical)
            }
            val h = listOf("build", "buildInfo").flatMap { section ->
                BUILD_KEYS.map { (key, canonical, value) ->
                    Case("h", "$section-$key", project(BASE + (section to "{${q(key)}: $value}")), key = key, canonicalKey = canonical, section = section)
                }
            } + BUILD_ALIASES.map { (key, canonical, value) ->
                Case("h", "build-$key", project(BASE + ("build" to "{${q(key)}: $value}")), key = key, canonicalKey = canonical, section = "build")
            }
            return g + h + counterExamples() + sectionNameCases() + escapeCases() + singleQuoteCases() + combinationCases() +
                    escapedKeyCases() + unquotedCases() + unquotedListCases() + performanceCases()
        }

        private fun counterExamples(): List<Case> {
            val base = BASE.joinToString(",\n") { (key, value) -> "  ${q(key)}: $value" }
            val baseWithout = { omitted: String -> BASE.filter { it.first != omitted }.joinToString(",\n") { (key, value) -> "  ${q(key)}: $value" } }
            val genericWords = """"version": "9.9.9", "package": "org.example.section", "signature": "V1", "ignore": ["section-dir"], "feature": ["section-feature"]"""
            val sectionWords = """"name": "section-name", "main": "section-main.js", "id": "section-id", "number": 99, "time": 98, "type": "section-type""""
            val truncatedNode = """{
                |$base,
                |  "node": {"name": "node-name", "permissions": ["fs.read"""".trimMargin()
            val truncatedAgent = """{
                |$base,
                |  "agent": {"id": "agent-id", "name": "agent-name", "parameters": {"type": "object", "properties": {""".trimMargin()
            val noRoot = """
                |$base,
                |  "node": {"name": "node-name", "permissions": ["fs.read"]},
                |  "permissions": ["android.permission.INTERNET"]
                """.trimMargin()
            return listOf(
                Case("i", "node-permissions-after", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  "node": {"backend": "bundled", "permissions": ["fs.read"]}
                    |}""".trimMargin()),
                Case("i", "node-permissions-before", """{
                    |$base,
                    |  "node": {"backend": "bundled", "permissions": ["fs.read"]},
                    |  "permissions": ["android.permission.INTERNET"]
                    |}""".trimMargin()),
                Case("i", "agent-id-without-build", """{
                    |$base,
                    |  "agent": {"id": "p8-agent", "description": "P8 agent"}
                    |}""".trimMargin()),
                Case("i", "agent-id-before-build", """{
                    |$base,
                    |  "agent": {"id": "p8-agent", "description": "P8 agent"},
                    |  "build": {"id": "p8-build", "number": 3, "time": 4}
                    |}""".trimMargin()),
                Case("i", "agent-id-after-build", """{
                    |$base,
                    |  "build": {"id": "p8-build", "number": 3, "time": 4},
                    |  "agent": {"id": "p8-agent", "description": "P8 agent"}
                    |}""".trimMargin()),
                Case("i", "node-generic-words", """{
                    |$base,
                    |  "node": {"backend": "bundled", $genericWords, $sectionWords}
                    |}""".trimMargin()),
                Case("i", "bun-generic-words", """{
                    |$base,
                    |  "bun": {"timeoutMs": 1000, $genericWords, $sectionWords}
                    |}""".trimMargin()),
                Case("i", "agent-generic-words", """{
                    |$base,
                    |  "agent": {
                    |    "description": "P8 agent",
                    |    "parameters": {"type": "object", "properties": {"name": {"type": "string"}}},
                    |    $genericWords, $sectionWords, "tags": ["p8"]
                    |  }
                    |}""".trimMargin()),
                Case("i", "generic-words-in-launchConfig", """{
                    |$base,
                    |  "launchConfig": {"hideLogs": true, $genericWords}
                    |}""".trimMargin()),
                Case("i", "generic-words-in-build", """{
                    |$base,
                    |  "build": {"buildId": "p8-build", $genericWords}
                    |}""".trimMargin()),
                Case("i", "generic-words-in-unknown-section", """{
                    |$base,
                    |  "extra": {$genericWords, "id": "extra-id", "number": 7, "time": 8}
                    |}""".trimMargin()),
                Case("i", "build-keys-in-launchConfig", """{
                    |$base,
                    |  "launchConfig": {"id": "launch-id", "number": 5, "time": 6}
                    |}""".trimMargin()),
                Case("i", "build-keys-at-top-level", """{
                    |$base,
                    |  "id": "top-id", "number": 7, "time": 8
                    |}""".trimMargin()),
                Case("i", "string-brackets-and-section-names", """{
                    |${baseWithout("versionName")},
                    |  "comment": "} ] node: { bun [ agent {{ \"node\": { \"version\": [",
                    |  "node": {"backend": "say \"hi\" } ]", "permissions": ["fs.read"]},
                    |  "version": "8.2.0"
                    |}""".trimMargin()),
                Case("i", "escaped-quotes-in-section", """{
                    |${baseWithout("main")},
                    |  "node": {"backend": "say \"}\" and \"{\" \\", "name": "node-name"},
                    |  "main": "after-node.js"
                    |}""".trimMargin()),
                Case("i", "comments-with-brackets", """{
                    |  // line comment with { and [ and node {
                    |  "name": "P8 Project",
                    |  /* block comment } ] */
                    |  "packageName": "org.autojs.test.p8",
                    |  # hash comment {{
                    |  "versionName": "1.0.0",
                    |  "versionCode": 1,
                    |  "node": {"name": "node-name"},
                    |  "main": "after-node.js"
                    |}""".trimMargin()),
                // Truncated inside a section at the end of the file: the fallback parser drops the section up to the end of the text.
                // zh-CN: 在文件末尾的段内截断: 兜底解析把该段剔除到文本末尾.
                Case("i", "truncated-node-at-end", truncatedNode, reference = "$truncatedNode]}}"),
                Case("i", "truncated-agent-at-end", truncatedAgent, reference = "$truncatedAgent}}}}"),
                Case("i", "section-name-case-variants", """{
                    |$base,
                    |  "NODE": {"name": "node-name"},
                    |  "Bun": {"main": "bun-main.js"},
                    |  "Agent": {"version": "9", "type": "agent-type"}
                    |}""".trimMargin()),
                // Without the root object the outermost keys are the top-level keys.
                // zh-CN: 没有根对象时, 最外层的键即顶层键.
                Case("i", "no-root-object", noRoot, reference = "{\n$noRoot\n}"),
                // A comma inside a string of a list stays in that string (the list value is read in one pass since P8.2).
                // zh-CN: 列表中字符串内的逗号留在该字符串中 (P8.2 起列表值一遍读出).
                Case("i", "string-list-with-commas", """{
                    |$base,
                    |  "assets": ["assets/a, b.js", "assets/c.js"],
                    |  "excludeDirs": ["tmp, old"]
                    |}""".trimMargin()),
            )
        }

        // Group j (D13): sections written with an alias of their name.
        // zh-CN: j 组 (D13): 用段名别名写的段.
        private fun sectionNameCases(): List<Case> {
            val launch = """{"hideLogs": true, "slug": "P9 slug"}"""
            val build = """{"id": "p9-build", "number": 9, "time": 10}"""
            // Label, key written in the input, canonical key.
            // zh-CN: 标签, 输入中写的键, 规范键.
            val aliases = listOf(
                Triple("launch", "launch", "launchConfig"),
                Triple("Launch-capitalized", "Launch", "launchConfig"),
                Triple("launch_config", "launch_config", "launchConfig"),
                Triple("LaunchConfig-capitalized", "LaunchConfig", "launchConfig"),
                Triple("buildInfo", "buildInfo", "build"),
                Triple("build_info", "build_info", "build"),
                Triple("BUILD-upper-case", "BUILD", "build"),
            )
            return aliases.map { (label, key, canonicalKey) ->
                Case("j", label, project(BASE + (key to if (canonicalKey == "build") build else launch)), sections = listOf(key to canonicalKey))
            } + listOf(
                Case("j", "launch-and-buildInfo", project(BASE + ("launch" to launch) + ("buildInfo" to build)),
                    sections = listOf("launch" to "launchConfig", "buildInfo" to "build")),
                // Of two keys for one section Gson takes the last one, and so does the fallback parser; both sections have the same keys, so that the values agree.
                // zh-CN: 同一段有两个键时 Gson 取后一个, 兜底解析也是; 两段的键相同, 使读出的值也一致.
                Case("j", "launchConfig-then-launch",
                    project(BASE + ("launchConfig" to """{"hideLogs": true, "slug": "first"}""") + ("launch" to """{"hideLogs": false, "slug": "second"}""")),
                    sections = listOf("launch" to "launchConfig")),
                // Gson keeps the key of a section whose value is null (or not an object) as well.
                // zh-CN: 段的值为 null (或不是对象) 时, Gson 同样保留其键.
                Case("j", "launch-null", project(BASE + ("launch" to "null")), sections = listOf("launch" to "launchConfig")),
                // Controls, passing before and after P9.2: the canonical names, and an alias followed by the canonical name.
                // zh-CN: 对照, P9.2 前后都通过: 规范名, 以及别名之后跟规范名.
                Case("j", "canonical-launchConfig", project(BASE + ("launchConfig" to launch)), sections = listOf("launchConfig" to "launchConfig")),
                Case("j", "canonical-build", project(BASE + ("build" to build)), sections = listOf("build" to "build")),
                Case("j", "launch-then-launchConfig",
                    project(BASE + ("launch" to """{"hideLogs": false, "slug": "first"}""") + ("launchConfig" to """{"hideLogs": true, "slug": "second"}""")),
                    sections = listOf("launchConfig" to "launchConfig")),
            )
        }

        // Group k (D14): escapes in string values and list items.
        // zh-CN: k 组 (D14): 字符串值与列表项里的转义.
        private fun escapeCases(): List<Case> {
            val b = BACKSLASH
            return listOf(
                Case("k", "quote-and-backslash-in-name", project(replaced(BASE, "name", q("""P9 \"Quoted\" C:\\dir""")))),
                // The old pattern required the closing quote not to follow a backslash, so it read past a value ending with an escaped backslash.
                // zh-CN: 旧模式要求闭引号前不是反斜杠, 所以以转义反斜杠结尾的值会被读过头.
                Case("k", "value-ending-with-backslash", project(BASE.filter { it.first != "main" } + ("icon" to q("""images\\""")) + ("main" to q("p9-main.js")))),
                Case("k", "control-escapes-in-slug", project(BASE + ("launchConfig" to """{"slug": "P9\nslug\twith\bcontrol\fchars\r"}"""))),
                Case("k", "slash-and-apostrophe-in-main", project(replaced(BASE, "main", q("""scripts\/p9\'s.js""")))),
                Case("k", "unicode-escapes-in-name-and-versionName", project(
                    replaced(replaced(BASE, "name", q("P9 ${u("00e9")}${u("4E2D")} ${u("d83d")}${u("de00")}")), "versionName", q("9.${u("0031")}.0"))
                )),
                // A backslash followed by a line feed, which Gson accepts in lenient mode.
                // zh-CN: 反斜杠后跟换行, Gson 在宽松模式下接受.
                Case("k", "backslash-newline-in-name", project(replaced(BASE, "name", q("P9 line 1$b\nline 2")))),
                Case("k", "escapes-in-lists", project(
                    BASE + ("assets" to """["assets/a\"b.js", "assets\\c.js", "assets\/d.js"]""") + ("excludeDirs" to "[${q("tmp-${u("4e2d")}")}, ${q("""old\tdir""")}]")
                )),
                Case("k", "tab-in-build-id", project(BASE + ("build" to """{"id": "p9\tbuild", "number": 9}"""))),
                // Control (T25), passing before and after P9.2: escapes that Gson rejects are kept as written; the reference writes those backslashes escaped.
                // zh-CN: 对照 (T25), P9.2 前后都通过: Gson 会拒绝的转义原样保留; 参照文本把这些反斜杠写成转义形式.
                Case("k", "unknown-escapes-kept",
                    project(replaced(BASE, "name", q("""P9 \x name""")) + ("icon" to q("img${b}u12G4.png"))),
                    reference = project(replaced(BASE, "name", q("""P9 \\x name""")) + ("icon" to q("img$b${b}u12G4.png")))),
            )
        }

        // Group l (D15): single-quoted keys and values.
        // zh-CN: l 组 (D15): 单引号写的键与值.
        private fun singleQuoteCases(): List<Case> {
            val base = body(BASE)
            val baseWithoutVersionName = body(BASE.filter { it.first != "versionName" })
            val singleQuotedBase = listOf(
                "name" to sq("P9 Single"),
                "packageName" to sq("org.autojs.test.p9.single"),
                "versionName" to sq("1.0.9"),
                "versionCode" to "9",
                "main" to sq("single.js"),
            ).joinToString(",\n", "{\n", "\n}") { (key, value) -> "  ${sq(key)}: $value" }
            val withComment = { comment: String ->
                """{
                |$baseWithoutVersionName,
                |  "comment": $comment,
                |  "version": "9.4.0"
                |}""".trimMargin()
            }
            return listOf(
                Case("l", "single-quoted-base", singleQuotedBase),
                Case("l", "mixed-quotes", """{
                    |  "name": 'P9 Mixed',
                    |  'packageName': "org.autojs.test.p9.mixed",
                    |  'versionName': '1.2.0',
                    |  "versionCode": '3',
                    |  'main': "mixed.js",
                    |  'launchConfig': {'hideLogs': true, "splashVisible": false, 'runOnBoot': true}
                    |}""".trimMargin()),
                Case("l", "single-quoted-lists", """{
                    |$base,
                    |  'assets': ['assets/a.js', "assets/b.js"],
                    |  "abis": ['arm64-v8a'],
                    |  'permissions': ['android.permission.INTERNET', 'android.permission.VIBRATE']
                    |}""".trimMargin()),
                // Brackets inside a single-quoted string do not count, so the generic word after it is still at the top level.
                // zh-CN: 单引号字符串里的括号不计入, 其后的通用词仍在顶层.
                Case("l", "brackets-in-single-quoted-string", withComment("'} ] { node: { ['")),
                // ... and the node section after it is still at the top level, so it is skipped.
                // zh-CN: ... 其后的 node 段也仍在顶层, 所以被剔除.
                Case("l", "brackets-in-single-quoted-string-before-node", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  "comment": '{ [',
                    |  "node": {"backend": "bundled", "permissions": ["fs.read"]}
                    |}""".trimMargin()),
                Case("l", "double-quoted-keys-in-single-quoted-string", """{
                    |$base,
                    |  "comment": '{"name": "Inner Name", "main": "inner.js"}'
                    |}""".trimMargin()),
                Case("l", "single-quoted-node-section", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  'node': {"backend": "bundled", "permissions": ["fs.read"], 'version': '9.9.9'}
                    |}""".trimMargin()),
                Case("l", "single-quoted-generic-words-at-top-level", """{
                    |${body(BASE.filter { it.first != "versionName" && it.first != "packageName" })},
                    |  'version': '9.2.0',
                    |  'package': 'org.autojs.test.p9.generic',
                    |  'signature': 'V2 + V3',
                    |  'ignore': ['p9-ignore'],
                    |  'feature': ['continuation']
                    |}""".trimMargin()),
                Case("l", "single-quoted-build-section", """{
                    |$base,
                    |  'build': {"id": "p9-build", 'number': 9, "time": 10}
                    |}""".trimMargin()),
                // Controls, passing before and after P9.2.
                // zh-CN: 对照, P9.2 前后都通过.
                Case("l", "single-quoted-generic-words-in-launchConfig", """{
                    |$base,
                    |  "launchConfig": {"hideLogs": true, 'version': '9.9.9', 'package': 'org.example.section', 'signature': 'V1'}
                    |}""".trimMargin()),
                // An apostrophe inside an unquoted literal (which Gson accepts in lenient mode) does not start a string (T26).
                // zh-CN: 未加引号字面量 (Gson 宽松模式接受) 中间的撇号不开始字符串 (T26).
                Case("l", "apostrophe-in-unquoted-literal", """{
                    |${body(BASE.filter { it.first != "name" })},
                    |  "comment": Tom's,
                    |  "name": "P9 Name",
                    |  "note": 'x'
                    |}""".trimMargin()),
                // A single quote without a closing one does not start a string either (T26); Gson rejects it, so the reference has a double-quoted string instead.
                // zh-CN: 没有闭引号的单引号也不开始字符串 (T26); Gson 不接受它, 所以参照文本改用双引号字符串.
                Case("l", "unclosed-single-quote", withComment("'oops"), reference = withComment(q("oops"))),
                // Single-quoted keys inside a double-quoted string or a comment are not keys (T27).
                // zh-CN: 双引号字符串或注释里单引号写的键不是键 (T27).
                Case("l", "single-quoted-keys-in-double-quoted-string", """{
                    |$base,
                    |  "comment": "'name': 'Wrong', 'version': '0.0.0', 'main': 'wrong.js'"
                    |}""".trimMargin()),
                Case("l", "single-quoted-keys-in-comments", """{
                    |$base
                    |  // 'name': 'Wrong Line'
                    |  /* 'main': 'wrong.js' */
                    |  # 'versionName': '0.0.0'
                    |}""".trimMargin()),
            )
        }

        // Group m: combinations of D13, D14 and D15.
        // zh-CN: m 组: D13, D14, D15 的组合.
        private fun combinationCases(): List<Case> {
            val base = body(BASE)
            return listOf(
                Case("m", "escaped-apostrophe-in-single-quoted-name", project(replaced(BASE, "name", """'it\'s P9'"""))),
                Case("m", "double-quotes-in-single-quoted-name", project(replaced(BASE, "name", """'say "hi"'"""))),
                Case("m", "single-quoted-launch-alias-with-escapes", """{
                    |$base,
                    |  'launch': {'hideLogs': true, 'slug': 'P9 \"slug\"\tx'}
                    |}""".trimMargin(), sections = listOf("launch" to "launchConfig")),
                Case("m", "single-quoted-buildInfo-with-tab", """{
                    |$base,
                    |  'buildInfo': {'id': 'p9\tbuild', 'number': 9}
                    |}""".trimMargin(), sections = listOf("buildInfo" to "build")),
                Case("m", "escapes-in-single-quoted-list", """{
                    |$base,
                    |  'assets': ['assets/a\'b.js', 'assets\\c.js', "assets/e\"f.js"]
                    |}""".trimMargin()),
                Case("m", "escaped-apostrophe-and-brackets-in-single-quoted-string", """{
                    |${body(BASE.filter { it.first != "versionName" })},
                    |  "comment": 'it\'s } ] { [',
                    |  "version": "9.3.0"
                    |}""".trimMargin()),
                Case("m", "unicode-in-single-quoted-icon", """{
                    |$base,
                    |  'icon': 'images/${u("4e2d")}.png'
                    |}""".trimMargin()),
            )
        }

        // Group n (D18): key names written with escapes, compared after unescaping and sanitizing as Gson does (T75).
        // zh-CN: n 组 (D18): 用转义写的键名, 按 Gson 的方式反转义并清洗后比较 (T75).
        private fun escapedKeyCases(): List<Case> {
            val b = BACKSLASH
            val base = body(BASE)
            return listOf(
                Case("n", "escaped-top-level-keys", project(listOf(
                    "n${u("0061")}me" to q("P15 Escaped"),
                    "package${u("004e")}ame" to q("org.autojs.test.p15.escaped"),
                    "versionName" to q("1.5.0"),
                    "version${u("0043")}ode" to "15",
                    "m${u("0061")}in" to q("p15.js"),
                    "${u("0069")}con" to q("images/p15.png"),
                    "${u("0061")}ssets" to """["assets/p15.js"]""",
                ))),
                Case("n", "escaped-alias-keys", project(BASE.filter { it.first != "versionName" && it.first != "main" } + listOf(
                    "version${u("005f")}name" to q("1.5.1"),
                    "Main${u("0053")}cript" to q("p15-alias.js"),
                    "ignored${u("0044")}irs" to """["p15-ignored"]""",
                ))),
                Case("n", "escaped-keys-in-launchConfig-and-build", project(BASE + listOf(
                    "launchConfig" to "{${q("hide${u("005f")}logs")}: true, ${q("sl${u("0075")}g")}: ${q("P15 slug")}, ${q("run${u("004f")}nBoot")}: true}",
                    "build" to "{${q("${u("0069")}d")}: ${q("p15-build")}, ${q("n${u("0075")}mber")}: 15, ${q("t${u("0069")}me")}: 16}",
                ))),
                Case("n", "escaped-section-names", project(BASE + listOf(
                    "${u("006c")}aunch" to """{"hideLogs": true, "slug": "P15 launch"}""",
                    "build${u("0049")}nfo" to """{"id": "p15-build", "number": 15, "time": 16}""",
                )), sections = listOf("launch" to "launchConfig", "buildInfo" to "build")),
                Case("n", "escaped-single-quoted-keys", """{
                    |${body(BASE.filter { it.first != "name" && it.first != "packageName" })},
                    |  'n${u("0061")}me': 'P15 Single Escaped',
                    |  'package${u("005f")}name': 'org.autojs.test.p15.single',
                    |  '${u("006c")}aunch': {'hide${u("004c")}ogs': true}
                    |}""".trimMargin(), sections = listOf("launch" to "launchConfig")),
                // Counter examples: sections node, bun and agent named with escapes are skipped (D11),
                // and the generic words and canonical build keys written with escapes count only where they would without (D9 / D10).
                // zh-CN: 反例: 用转义写段名的 node, bun, agent 三段同样剔除 (D11);
                // zh-CN: 用转义写的通用词与 build 段规范键, 只在不转义时也会计入的位置计入 (D9 / D10).
                Case("n", "escaped-node-section-name", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  "n${u("006f")}de": {"backend": "bundled", "permissions": ["fs.read"], "n${u("0061")}me": "node-name"}
                    |}""".trimMargin()),
                Case("n", "escaped-bun-and-agent-section-names", """{
                    |$base,
                    |  "${u("0042")}UN": {"timeoutMs": 1000, "main": "bun-main.js", "version": "9.9.9"},
                    |  "Ag${u("0065")}nt": {"id": "p15-agent", "description": "P15 agent", "name": "agent-name"}
                    |}""".trimMargin()),
                Case("n", "escaped-generic-words-outside-top-level", """{
                    |${body(BASE.filter { it.first != "versionName" })},
                    |  "launchConfig": {"hideLogs": true, "ver${u("0073")}ion": "0.0.0", "${u("0069")}d": "launch-id"},
                    |  "ver${u("0073")}ion": "9.5.0"
                    |}""".trimMargin()),
                // The escaped quote belongs to the key a"name, which is not name (T76).
                // zh-CN: 被转义的引号属于键 a"name, 它不是 name (T76).
                Case("n", "escaped-quote-in-key-name", """{
                    |$base,
                    |  "a$b"name": "Wrong Name"
                    |}""".trimMargin()),
            )
        }

        // Group o (D19): unquoted keys, string values and section names, read by the literal rules of the lenient mode of Gson (T77).
        // zh-CN: o 组 (D19): 未加引号的键, 字符串值与段名, 按 Gson 宽松模式的字面量规则读取 (T77).
        private fun unquotedCases(): List<Case> {
            val base = body(BASE)
            return listOf(
                Case("o", "unquoted-keys-and-values", """{
                    |  name: P15_Unquoted,
                    |  packageName: org.autojs.test.p15.unquoted,
                    |  versionName: 1.5.2,
                    |  versionCode: 152,
                    |  main: unquoted.js
                    |}""".trimMargin()),
                Case("o", "unquoted-keys-quoted-values", """{
                    |  name: "P15 Unquoted Keys",
                    |  package_name: 'org.autojs.test.p15.keys',
                    |  version_name: "1.5.3",
                    |  versionCode: 153,
                    |  mainScript: "keys.js",
                    |  icon: "images/p15.png",
                    |  assets: ["assets/a.js", 'assets/b.js'],
                    |  permissions: ["android.permission.INTERNET"]
                    |}""".trimMargin()),
                // Gson gives a number as written and a keyword in lower case to a string field (T77).
                // zh-CN: Gson 把数值按原文, 把关键字按小写交给字符串字段 (T77).
                Case("o", "numbers-and-keywords-as-string-values", """{
                    |  "name": 2026,
                    |  "packageName": org.autojs.test.p15.numbers,
                    |  "versionName": 2.0,
                    |  "versionCode": 2,
                    |  "main": TRUE,
                    |  "icon": it's.png
                    |}""".trimMargin()),
                Case("o", "unquoted-launchConfig-and-build", """{
                    |$base,
                    |  launchConfig: {hide_logs: true, splashVisible: FALSE, runOnBoot: True, slug: P15_slug},
                    |  build: {id: p15-build, number: 15, time: 16}
                    |}""".trimMargin()),
                Case("o", "unquoted-section-aliases", """{
                    |$base,
                    |  launch: {hideLogs: true, slug: P15},
                    |  build_info: {id: p15-build, number: 15}
                    |}""".trimMargin(), sections = listOf("launch" to "launchConfig", "build_info" to "build")),
                Case("o", "unquoted-generic-words-at-top-level", """{
                    |${body(BASE.filter { it.first != "versionName" && it.first != "packageName" })},
                    |  version: 9.6.0,
                    |  package: org.autojs.test.p15.generic,
                    |  signature: 'V2 + V3',
                    |  ignore: ["p15-ignore"],
                    |  feature: ["continuation"]
                    |}""".trimMargin()),
                // Counter examples: sections node, bun and agent named without quotes are skipped (D11), and so are their keys, quoted or not.
                // zh-CN: 反例: 段名未加引号的 node, bun, agent 三段同样剔除 (D11), 段内的键无论是否加引号都不计入.
                Case("o", "unquoted-node-section-name", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  node: {"backend": "bundled", "permissions": ["fs.read"], "name": "node-name"}
                    |}""".trimMargin()),
                Case("o", "unquoted-permissions-in-node-section", """{
                    |$base,
                    |  permissions: ["android.permission.INTERNET"],
                    |  "node": {backend: bundled, permissions: ["fs.read"], name: node-name, main: node.js}
                    |}""".trimMargin()),
                Case("o", "unquoted-keys-in-bun-and-agent-sections", """{
                    |$base,
                    |  bun: {timeoutMs: 1000, main: bun-main.js, version: 9.9.9},
                    |  agent: {id: p15-agent, description: P15_agent, name: agent-name}
                    |}""".trimMargin()),
                Case("o", "unquoted-generic-words-in-launchConfig", """{
                    |$base,
                    |  launchConfig: {hideLogs: true, version: 9.9.9, package: org.example.section, id: launch-id}
                    |}""".trimMargin()),
                // Colons and commas inside string values belong to the value, they do not make keys (T77).
                // zh-CN: 字符串值里的冒号与逗号属于该值, 不构成键 (T77).
                Case("o", "colons-and-commas-in-string-values", """{
                    |$base,
                    |  "comment": "x, name: Wrong, main: wrong.js, version: 0.0.0",
                    |  "note": 'y, packageName: org.wrong, permissions: z',
                    |  "launchConfig": {"slug": "a: b, hideLogs: false, runOnBoot: true"}
                    |}""".trimMargin()),
                // A quote inside an unquoted literal belongs to the literal, so the key is x"name", not name.
                // zh-CN: 未加引号字面量中间的引号属于该字面量, 所以键是 x"name", 不是 name.
                Case("o", "quote-inside-unquoted-key", """{
                    |$base,
                    |  x"name": "Wrong Name"
                    |}""".trimMargin()),
            )
        }

        // Group q (D27): unquoted list items, read by the same literal rules as string values (T120). The reference leaves out what
        // the fallback parser skips: the empty and null items (Q122), and the lists that it does not read and Gson rejects as a whole (T121).
        // zh-CN: q 组 (D27): 未加引号的列表项, 与字符串值按相同的字面量规则读取 (T120). 参照文本去掉兜底跳过的内容:
        // 空项与 null 项 (Q122), 以及兜底不读而 Gson 整体拒绝的列表 (T121).
        private fun unquotedListCases(): List<Case> {
            val base = body(BASE)
            return listOf(
                Case("q", "unquoted-list-items", """{
                    |$base,
                    |  assets: [a.js, b.js],
                    |  abis: [arm64-v8a, x86_64],
                    |  libs: [libjsc.so, libc++_shared.so],
                    |  useFeatures: [continuation],
                    |  permissions: [android.permission.INTERNET, android.permission.CAMERA],
                    |  excludeDirs: [p26-tmp, cache]
                    |}""".trimMargin()),
                // Each item is read on its own; a quote inside an unquoted item belongs to the item (T77 / T120).
                // zh-CN: 逐项读取; 未加引号的项中间的引号属于该项 (T77 / T120).
                Case("q", "mixed-quoted-and-unquoted-items", """{
                    |$base,
                    |  "assets": ["a b.js", c.js, 'd.js', e"f".js, it's.js],
                    |  "permissions": [android.permission.INTERNET, "android.permission.CAMERA"]
                    |}""".trimMargin()),
                Case("q", "special-characters-in-quoted-items", """{
                    |$base,
                    |  "assets": ["x, y.js", 'p: q.js', "[z].js", 'a]b.js', m.js],
                    |  "libs": ['lib{1}.so', "lib#2.so", lib3.so]
                    |}""".trimMargin()),
                // Gson gives a number as written and a keyword in lower case to a string item (T77 / T120).
                // zh-CN: Gson 把数值按原文, 把关键字按小写交给字符串项 (T77 / T120).
                Case("q", "numbers-and-keywords-as-items", """{
                    |$base,
                    |  "abis": [TRUE, False, 1.0, 007, -0, 12, 1e5]
                    |}""".trimMargin()),
                Case("q", "semicolons-and-comments-in-lists", """{
                    |$base,
                    |  "assets": [a.js; b.js # line comment
                    |    , c.js // another one
                    |    /* block, with ] and , */ ; 'd.js'],
                    |  "permissions": [
                    |    android.permission.INTERNET, # first
                    |    "android.permission.CAMERA" /* second */
                    |  ]
                    |}""".trimMargin()),
                // Empty and null items are skipped, while Gson keeps them as null elements (Q122); a list whose items are all
                // skipped is read as an empty list and counts (T122).
                // zh-CN: 空项与 null 项被跳过, 而 Gson 把它们保留为 null 元素 (Q122); 项全被跳过的列表读作空列表并计入 (T122).
                Case("q", "empty-items-and-trailing-comma", """{
                    |$base,
                    |  assets: [a.js, , b.js,],
                    |  abis: [null, arm64-v8a],
                    |  useFeatures: [;continuation;],
                    |  excludeDirs: ['p26-dir', null,],
                    |  permissions: [NULL]
                    |}""".trimMargin(), reference = """{
                    |$base,
                    |  assets: [a.js, b.js],
                    |  abis: [arm64-v8a],
                    |  useFeatures: [continuation],
                    |  excludeDirs: ['p26-dir'],
                    |  permissions: []
                    |}""".trimMargin()),
                // Counter examples (T121): a list that Gson rejects is not read, so the same key written before it counts.
                // zh-CN: 反例 (T121): Gson 拒绝的列表不读, 所以计入写在它前面的同名键.
                Case("q", "nested-list-not-read", """{
                    |$base,
                    |  "assets": ["first.js"],
                    |  "libs": ["first.so"],
                    |  "abis": ["x86"],
                    |  "assets": [[a.js], b.js],
                    |  "libs": [a.so, [b.so]],
                    |  "abis": [{x: 1}]
                    |}""".trimMargin(), reference = """{
                    |$base,
                    |  "assets": ["first.js"],
                    |  "libs": ["first.so"],
                    |  "abis": ["x86"]
                    |}""".trimMargin()),
                Case("q", "item-followed-by-colon-not-read", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  "useFeatures": ["continuation"],
                    |  "permissions": [android.permission.CAMERA: x],
                    |  "useFeatures": [a = b]
                    |}""".trimMargin(), reference = """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  "useFeatures": ["continuation"]
                    |}""".trimMargin()),
                Case("q", "missing-separator-not-read", """{
                    |$base,
                    |  "libs": ["first.so"],
                    |  "abis": ["x86"],
                    |  "libs": [a.so b.so],
                    |  "abis": ["arm64-v8a" "x86_64"]
                    |}""".trimMargin(), reference = """{
                    |$base,
                    |  "libs": ["first.so"],
                    |  "abis": ["x86"]
                    |}""".trimMargin()),
                Case("q", "unclosed-unquoted-list-at-end", """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"],
                    |  "assets": [a.js, b.js""".trimMargin(), reference = """{
                    |$base,
                    |  "permissions": ["android.permission.INTERNET"]
                    |}""".trimMargin()),
                // Counter examples: lists inside the sections node, bun and agent are not read (D11), quoted or not;
                // the generic words ignore and feature count only at the top level (D11).
                // zh-CN: 反例: node, bun, agent 三段内的列表不读 (D11), 无论是否加引号; 通用词 ignore 与 feature 只在顶层计入 (D11).
                Case("q", "unquoted-lists-in-node-bun-agent", """{
                    |$base,
                    |  permissions: [android.permission.INTERNET],
                    |  node: {backend: bundled, permissions: [fs.read, fs.write], assets: [node-a.js]},
                    |  bun: {timeoutMs: 1000, hostCapabilities: [fs, net], libs: [bun.so]},
                    |  agent: {id: p26-agent, description: P26_agent, tags: [p26, list], examples: [run-it], abis: [x86]}
                    |}""".trimMargin()),
                Case("q", "generic-word-lists", """{
                    |$base,
                    |  ignore: [p26-ignore, tmp],
                    |  feature: [continuation],
                    |  launchConfig: {hideLogs: true, ignore: [launch-dir], feature: [launch-feature]}
                    |}""".trimMargin()),
            )
        }

        private fun performanceCases(): List<Case> {
            // About 1 MB of node section, with a missing comma inside so that the text is not valid JSON.
            // zh-CN: 约 1 MB 的 node 段, 内部缺一个逗号, 使文本不是合法 JSON.
            val entries = mutableListOf<String>()
            var length = 0
            while (length < ONE_MB) {
                val entry = "\"k${entries.size}\": \"${"v".repeat(40)}-${entries.size}\""
                entries += entry
                length += entry.length + 2
            }
            val head = BASE.joinToString(",\n") { (key, value) -> "  ${q(key)}: $value" }
            fun nodeProject(separatorAt: (Int) -> String) = buildString {
                append("{\n").append(head).append(",\n  \"node\": {")
                entries.forEachIndexed { index, entry ->
                    if (index > 0) append(separatorAt(index))
                    append(entry)
                }
                append(", \"name\": \"node-name\"},\n  \"permissions\": [\"android.permission.INTERNET\"]\n}")
            }
            val brokenAt = entries.size / 2
            val nodeReference = nodeProject { ", " }
            val nodeInput = nodeProject { if (it == brokenAt) " " else ", " }

            val assets = mutableListOf<String>()
            length = 0
            while (length < ONE_MB) {
                val asset = q("assets/p8-${assets.size}.js")
                assets += asset
                length += asset.length + 2
            }
            val assetsProject = project(BASE + ("assets" to assets.joinToString(", ", "[", "]")))

            // About 1 MB of double-quoted name with escaped quotes and backslashes (D14),
            // and of single-quoted name with escaped apostrophes, double quotes and brackets (D15).
            // zh-CN: 约 1 MB 的双引号 name, 含转义的引号与反斜杠 (D14); 以及约 1 MB 的单引号 name, 含转义的撇号, 双引号与括号 (D15).
            val escapedName = buildString { while (this.length < ONE_MB) append("""ab\"cd\\ef """) }
            val singleQuotedName = buildString { while (this.length < ONE_MB) append("""it\'s {p9} [x] "y" """) }
            return listOf(
                Case("p", "node-section-1mb", nodeInput, reference = nodeReference),
                Case("p", "assets-1mb", assetsProject),
                Case("p", "escaped-string-1mb", project(replaced(BASE, "name", q(escapedName)))),
                Case("p", "single-quoted-string-1mb", project(replaced(BASE, "name", sq(singleQuotedName)))),
            )
        }

        // A backslash, given by its code so that no tool handling this file turns the escape sequences of the inputs into characters.
        // zh-CN: 反斜杠, 以字符码给出, 使处理本文件的工具不会把输入里的转义序列变成字符.
        private val BACKSLASH = 92.toChar()

        private val SKIPPED_SECTIONS = setOf("node", "bun", "agent")

        // A Unicode escape of JSON: a backslash, the letter u and 4 hexadecimal digits.
        // zh-CN: JSON 的 Unicode 转义: 反斜杠, 字母 u 与 4 位十六进制数.
        private fun u(hex: String) = "${BACKSLASH}u$hex"

        private fun q(value: String) = "\"$value\""

        private fun sq(value: String) = "'$value'"

        private fun body(entries: List<Pair<String, String>>) = entries.joinToString(",\n") { (key, value) -> "  ${q(key)}: $value" }

        private fun replaced(entries: List<Pair<String, String>>, key: String, value: String) = entries.map { if (it.first == key) key to value else it }

        // A JSON value as text with the keys of each object sorted, so that the comparison does not depend on the key order
        // (a key renamed on saving moves to the end of its object).
        // zh-CN: JSON 值的文本形式, 各对象的键排序, 使比较不依赖键序 (保存时改名的键移到所在对象末尾).
        private fun canonical(value: Any?): String = when (value) {
            is JSONObject -> value.keys().asSequence().sorted().joinToString(",", "{", "}") { "${JSONObject.quote(it)}:${canonical(value.get(it))}" }
            is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonical(value.get(it)) }
            is String -> JSONObject.quote(value)
            else -> value.toString()
        }

        // The sections node, bun and agent are read only by Gson (the fallback parser skips them, D11), so they are left out of the comparison.
        // zh-CN: node, bun, agent 三段只有 Gson 读取 (兜底解析跳过它们, D11), 所以不参与比较.
        private fun withoutSkippedSections(saved: JSONObject): JSONObject = saved.apply {
            keys().asSequence().toList().filter { key -> key.filter { it.isLetterOrDigit() }.lowercase() in SKIPPED_SECTIONS }.forEach { remove(it) }
        }

        // Long lists are shortened to their size and both ends, so that the failure message stays readable.
        // zh-CN: 长列表缩写为元素数与首尾元素, 使失败消息保持可读.
        private fun brief(value: Any?): String = when {
            value is List<*> && value.size > 6 -> "[${value.size} items: ${value.take(3).joinToString(", ")}, ..., ${value.takeLast(2).joinToString(", ")}]"
            else -> value.toString().let { if (it.length > 300) it.take(300) + "..." else it }
        }

        private fun project(entries: List<Pair<String, String>>) = entries.joinToString(",\n", "{\n", "\n}") { (key, value) -> "  ${q(key)}: $value" }

        // The value written in the input for [key] (in [section] if given): a String, a Long or a List<String>.
        // zh-CN: 输入中为 [key] (若给出 [section] 则在该段内) 写的值: String, Long 或 List<String>.
        private fun expectedValue(input: String, section: String?, key: String): Any {
            val root = JSONObject(input)
            val value = (if (section == null) root else root.getJSONObject(section)).get(key)
            return when (value) {
                is JSONArray -> (0 until value.length()).map { value.getString(it) }
                is Number -> value.toLong()
                else -> value.toString()
            }
        }

        private fun readWithGson(json: String): ProjectConfig {
            val config = ProjectConfig.fromJson(json)
            assertNotNull("Gson read", config)
            return config!!
        }

        private fun readWithFallbackParser(json: String): ProjectConfig {
            val method = ProjectConfig::class.java.getDeclaredMethod(
                "tryReadCrucialData",
                String::class.java,
                String::class.java,
                Boolean::class.javaPrimitiveType,
            )
            method.isAccessible = true
            return method.invoke(null, json, CONFIG_PATH, false) as ProjectConfig
        }

        private fun excludedDirsOf(config: ProjectConfig): List<String> {
            val field = ProjectConfig::class.java.getDeclaredField("mExcludedDirs")
            field.isAccessible = true
            return (field.get(config) as List<*>).map { it.toString() }
        }

        private fun fieldOf(config: ProjectConfig, canonicalKey: String): Any? = when (canonicalKey) {
            "name" -> config.name
            "versionName" -> config.versionName
            "packageName" -> config.packageName
            "main" -> config.mainScriptFileName
            "icon" -> config.iconPath
            "signatureScheme" -> config.signatureScheme
            "excludeDirs" -> excludedDirsOf(config)
            "useFeatures" -> config.features.toList()
            "id" -> config.buildInfo.buildId
            "number" -> config.buildInfo.buildNumber
            "time" -> config.buildInfo.buildTime
            else -> throw IllegalArgumentException("Unknown canonical key: $canonicalKey")
        }

        // All fields that the fallback parser reads, by canonical key.
        // zh-CN: 兜底解析读取的全部字段, 以规范键为名.
        private fun snapshot(config: ProjectConfig): Map<String, Any?> {
            val launch = config.launchConfig
            val build = config.buildInfo
            return linkedMapOf(
                "name" to config.name,
                "versionName" to config.versionName,
                "versionCode" to config.versionCode,
                "packageName" to config.packageName,
                "main" to config.mainScriptFileName,
                "type" to config.projectType,
                "icon" to config.iconPath,
                "assets" to config.assets.toList(),
                "abis" to config.abis.toList(),
                "libs" to config.libs.toList(),
                "useFeatures" to config.features.toList(),
                "permissions" to config.permissions.toList(),
                "signatureScheme" to config.signatureScheme,
                "excludeDirs" to excludedDirsOf(config),
                "build.id" to build.buildId,
                "build.number" to build.buildNumber,
                "build.time" to build.buildTime,
                "launchConfig.logsVisible" to launch.isLogsVisible,
                "launchConfig.splashVisible" to launch.isSplashVisible,
                "launchConfig.launcherVisible" to launch.isLauncherVisible,
                "launchConfig.logShortcutVisible" to launch.isLogShortcutVisible,
                "launchConfig.settingsShortcutVisible" to launch.isSettingsShortcutVisible,
                "launchConfig.runOnBoot" to launch.isRunOnBoot,
                "launchConfig.requiresSharedStorage" to launch.requiresSharedStorage,
                "launchConfig.slug" to launch.slug,
            )
        }

    }

}
