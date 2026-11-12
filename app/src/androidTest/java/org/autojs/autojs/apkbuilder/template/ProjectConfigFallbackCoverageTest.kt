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
 * Coverage of the regex fallback parser (`ProjectConfig.tryReadCrucialData`) compared with the Gson path
 * (docs/issues/ROADMAP.md P8.1, decisions D9 / D10 / D11).
 *
 * Groups:
 * - g: the 18 top-level aliases that the fallback parser lacked before P8.2 (D9), each read from the same input by Gson and by the fallback,
 *      the fields must be the same and the alias must be kept when written back.
 * - h: canonical keys `id`, `number`, `time` of the `build` section (and its alias `buildInfo`), which the fallback parser lacked before P8.2 (D10),
 *      and the 6 aliases `buildId`, `build_id` etc. as the control.
 * - i: counter examples, inputs whose `node`, `bun` and `agent` sections, nested objects or string values contain the same key names (D10 / D11);
 *      plus a list whose strings contain commas (P8.2 reads list values in one pass);
 *      all fields read by the fallback parser must equal those read by Gson from the same input (or from the input completed with the missing brackets).
 * - p: performance, about 1 MB of input (a `node` section, and an `assets` list); the time of each read is written to `files/issue596-p8-perf/` of the target app.
 *
 * zh-CN:
 *
 * 正则兜底解析 (`ProjectConfig.tryReadCrucialData`) 与 Gson 路径的对照覆盖 (docs/issues/ROADMAP.md P8.1, 决定 D9 / D10 / D11).
 *
 * 分组:
 * - g: P8.2 之前兜底解析缺少的 18 个顶层别名 (D9), 同一输入分别经 Gson 与兜底读取, 字段应相同, 写回时应保留别名.
 * - h: `build` 段 (及其别名 `buildInfo`) 的规范键 `id`, `number`, `time`, P8.2 之前兜底解析缺少 (D10),
 *      另有 `buildId`, `build_id` 等 6 个别名作对照.
 * - i: 反例, `node`, `bun`, `agent` 三段, 嵌套对象或字符串值里含同名键的输入 (D10 / D11);
 *      另有字符串内含逗号的列表 (P8.2 起列表值一遍读出); 兜底读到的全部字段应与 Gson 从同一输入 (或补齐缺失括号后的输入) 读到的相同.
 * - p: 性能, 约 1 MB 的输入 (`node` 段, 以及 `assets` 列表); 每次读取的耗时写入目标应用的 `files/issue596-p8-perf/`.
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

    private fun holderOf(saved: JSONObject): JSONObject = when (case.section) {
        null -> saved
        // The fallback parser writes the section back as "build" even if it was "buildInfo" (registered as Q12).
        // zh-CN: 兜底解析把该段写回为 "build", 即使原为 "buildInfo" (登记为 Q12).
        else -> saved.optJSONObject(case.section) ?: saved.getJSONObject("build")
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
            return g + h + counterExamples() + performanceCases()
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
            return listOf(
                Case("p", "node-section-1mb", nodeInput, reference = nodeReference),
                Case("p", "assets-1mb", assetsProject),
            )
        }

        private fun q(value: String) = "\"$value\""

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
