package org.autojs.autojs.apkbuilder.template

import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.annotations.SerializedName
import org.autojs.autojs.annotation.SerializedNameCompatible
import org.autojs.autojs.project.BuildInfo
import org.autojs.autojs.project.LaunchConfig
import org.autojs.autojs.project.ProjectConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * "Use canonical keys" of the project config page (issue #598, D16, docs/issues/ROADMAP.md P12.2), driven by
 * `tools/issue594/issue596_roundtrip_check.py` as group u.
 *
 * Every case reads a project.json with [ProjectConfig.fromJsonForCanonicalKeys], lists [ProjectConfig.getAliasKeys],
 * switches with [ProjectConfig.useCanonicalKeys] and writes with `toJson(true)`. Expected: the listed keys are the ones
 * written differently; the output has canonical keys only (top level, launchConfig, build); the values read back equal the values
 * read from the input (field by field, through reflection, not through serialization); a reversed alias is written negated;
 * the output read back lists no alias keys and saves byte for byte the same three times.
 *
 * - `alias-*`: each alias of the three classes (from their `@SerializedNameCompatible`), booleans with true and false.
 * - `spelling-*`: canonical keys written with other cases or separators, which are kept on saving as well (D3).
 * - `section-*` and `combo-*`: section aliases, the old built-in samples, the project of the device check, several aliases at once.
 * - `none-*`: files with canonical keys only (the built-in samples after P12.1): nothing listed, the upgrade output is the normal save.
 * - `unreadable-*`: a file read only by the repair or the regex fallback: [ProjectConfig.fromJsonForCanonicalKeys] gives null (T41),
 *   while normal reading still opens it.
 *
 * The outputs of the `combo-*` cases are written to `files/issue598-canonical-keys/` of the host for the roadmap evidence.
 *
 * zh-CN:
 *
 * 项目配置页 "改用规范键名" (issue #598, D16, docs/issues/ROADMAP.md P12.2), 由 `tools/issue594/issue596_roundtrip_check.py` 作为 u 组驱动.
 *
 * 每个用例用 [ProjectConfig.fromJsonForCanonicalKeys] 读取 project.json, 取 [ProjectConfig.getAliasKeys], 经 [ProjectConfig.useCanonicalKeys]
 * 切换后以 `toJson(true)` 写出. 预期: 列出的正是写法不同的键; 输出只含规范键 (顶层, launchConfig, build); 读回的取值与从输入读到的相同
 * (经反射逐字段比较, 不经序列化); 反向别名取反后写出; 输出读回后不再列出别名键, 连续保存三次逐字节相同.
 *
 * - `alias-*`: 三个类的每个别名 (取自 `@SerializedNameCompatible`), 布尔键取 true 与 false.
 * - `spelling-*`: 用其他大小写或分隔符写的规范键, 保存时同样保留原写法 (D3).
 * - `section-*` 与 `combo-*`: 段名别名, 旧的内置样例, 设备验收用的项目, 多个别名同时出现.
 * - `none-*`: 只含规范键的文件 (P12.1 之后的内置样例): 不列出任何键, 升级输出即正常保存的输出.
 * - `unreadable-*`: 只能经修复或正则兜底读取的文件: [ProjectConfig.fromJsonForCanonicalKeys] 返回 null (T41), 正常读取仍能打开.
 *
 * `combo-*` 用例的输出写入宿主的 `files/issue598-canonical-keys/`, 作为 roadmap 的证据.
 */
@RunWith(Parameterized::class)
class ProjectConfigCanonicalKeysTest(private val case: Case) {

    data class Case(
        val label: String,
        val input: String,
        // Keys expected in getAliasKeys, as "section.original -> section.canonical" (section omitted for top-level keys).
        // zh-CN: getAliasKeys 应列出的键, 写作 "段.原键 -> 段.规范键" (顶层键不带段名).
        val expectedAliases: List<String>?,
        // canonical path -> value expected in the output, for reversed aliases and section contents.
        // zh-CN: 规范路径 -> 输出中应有的值, 用于反向别名与段内的值.
        val expectedValues: Map<String, JsonElement> = emptyMap(),
        val readable: Boolean = true,
        val writeEvidence: Boolean = false,
    ) {
        override fun toString() = "u-$label"
    }

    @Test
    fun canonicalKeys() {
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        if (!case.readable) {
            verifyUnreadable()
            return
        }
        val config = ProjectConfig.fromJsonForCanonicalKeys(case.input)
        assertNotNull("read", config)
        config!!
        val normalSave = config.toJson(true)
        // Compared sorted: the keys are listed in field order, which ART gives by field name.
        // zh-CN: 排序后比较: 键按字段顺序列出, ART 上字段顺序按字段名排列.
        val listed = config.aliasKeys.map { it.toString().substringBefore(" (") }
        assertEquals("alias keys", case.expectedAliases!!.sorted(), listed.sorted())

        config.useCanonicalKeys()
        val output = config.toJson(true)
        assertNoAliasKeys(output)
        if (listed.isEmpty()) {
            assertEquals("without alias keys the output is the normal save", normalSave, output)
        }

        val fresh = ProjectConfig.fromJsonForCanonicalKeys(case.input)!!
        val reread = ProjectConfig.fromJsonForCanonicalKeys(output)
        assertNotNull("re-read", reread)
        reread!!
        assertEquals("values after the upgrade", snapshot(fresh), snapshot(reread))
        assertTrue("alias keys after re-read: ${reread.aliasKeys}", reread.aliasKeys.isEmpty())

        val tree = JsonParser.parseString(output).asJsonObject
        case.expectedValues.forEach { (path, value) ->
            assertEquals("value of $path", value, valueAt(tree, path))
        }

        var current: ProjectConfig = reread
        repeat(SAVE_ROUNDS) { round ->
            val saved = current.toJson(true)
            assertEquals("save ${round + 1} after the upgrade is byte for byte the output", output, saved)
            current = ProjectConfig.fromJsonForCanonicalKeys(saved)!!
        }
        if (case.writeEvidence) {
            writeEvidence(output)
        }
    }

    private fun verifyUnreadable() {
        assertNull("fromJsonForCanonicalKeys of a file that needs the repair or the fallback", ProjectConfig.fromJsonForCanonicalKeys(case.input))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.cacheDir, "issue598-unreadable").apply { deleteRecursively(); check(mkdirs()) }
        try {
            val file = File(dir, ProjectConfig.CONFIG_FILE_NAME).apply { writeText(case.input) }
            assertNotNull("normal reading still opens the file", ProjectConfig.fromFilePath(file.path))
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun assertNoAliasKeys(output: String) {
        val tree = JsonParser.parseString(output).asJsonObject
        val unknown = tree.keySet() - TOP_LEVEL_KEYS
        assertTrue("non-canonical top-level keys $unknown in $output", unknown.isEmpty())
        tree.get("launchConfig")?.takeIf { it.isJsonObject }?.asJsonObject?.let { launch ->
            val extra = launch.keySet() - LAUNCH_KEYS
            assertTrue("non-canonical launchConfig keys $extra in $output", extra.isEmpty())
        }
        tree.get("build")?.takeIf { it.isJsonObject }?.asJsonObject?.let { build ->
            val extra = build.keySet() - BUILD_KEYS
            assertTrue("non-canonical build keys $extra in $output", extra.isEmpty())
        }
    }

    private fun writeEvidence(content: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), EVIDENCE_DIR_NAME).apply { mkdirs() }
        File(dir, "${case.label}.json").writeText(content)
    }

    companion object {

        private const val SAVE_ROUNDS = 3
        private const val EVIDENCE_DIR_NAME = "issue598-canonical-keys"

        private val gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()

        private fun serializedFields(clazz: Class<*>): List<Field> = clazz.declaredFields.filter {
            !Modifier.isStatic(it.modifiers) && it.getAnnotation(SerializedName::class.java) != null
        }

        private fun canonicalKeysOf(clazz: Class<*>) = serializedFields(clazz).map { it.getAnnotation(SerializedName::class.java)!!.value }.toSet()

        private val TOP_LEVEL_KEYS = canonicalKeysOf(ProjectConfig::class.java)
        private val LAUNCH_KEYS = canonicalKeysOf(LaunchConfig::class.java)
        private val BUILD_KEYS = canonicalKeysOf(BuildInfo::class.java)

        // Top-level keys every input has, so that the configs are complete; the field under test replaces its own.
        // zh-CN: 每个输入都有的顶层键, 使配置完整; 被测字段替换自己的那个.
        private val BASE = linkedMapOf<String, JsonElement>(
            "name" to JsonPrimitive("Issue 598"),
            "packageName" to JsonPrimitive("org.autojs.test.issue598"),
            "versionName" to JsonPrimitive("1.0.0"),
            "versionCode" to JsonPrimitive(1),
            "main" to JsonPrimitive("main.js"),
        )

        private fun project(top: Map<String, JsonElement>, replacing: String? = null): String {
            val root = JsonObject()
            BASE.forEach { (key, value) -> if (key != replacing) root.add(key, value) }
            top.forEach { (key, value) -> root.add(key, value) }
            return gson.toJson(root)
        }

        private fun obj(vararg entries: Pair<String, Any>) = JsonObject().apply {
            entries.forEach { (key, value) -> add(key, element(value)) }
        }

        private fun element(value: Any): JsonElement = when (value) {
            is JsonElement -> value
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            is String -> JsonPrimitive(value)
            is List<*> -> JsonArray().apply { value.forEach { add(element(it!!)) } }
            else -> throw IllegalArgumentException("$value")
        }

        // A JSON value for a field of [type] (the canonical key decides for strings with a fixed form).
        // zh-CN: [type] 类型字段的 JSON 值 (有固定格式的字符串由规范键决定).
        private fun sampleValue(canonicalKey: String, type: Class<*>): List<JsonElement> = when {
            type == Boolean::class.javaPrimitiveType || type == Boolean::class.java -> listOf(JsonPrimitive(true), JsonPrimitive(false))
            type == Int::class.javaPrimitiveType || type == Long::class.javaPrimitiveType -> listOf(JsonPrimitive(7))
            type == String::class.java -> listOf(JsonPrimitive(if (canonicalKey == "signatureScheme") "V2" else "issue598-$canonicalKey"))
            List::class.java.isAssignableFrom(type) -> listOf(element(listOf("issue598-a", "issue598-b")))
            type == LaunchConfig::class.java -> listOf(obj("hideLogs" to true, "slug" to "issue598-slug"))
            type == BuildInfo::class.java -> listOf(obj("build_id" to "ISSUE598-3", "build_number" to 3, "build_time" to 5))
            else -> throw IllegalArgumentException("No sample value for $canonicalKey of $type")
        }

        private fun label(value: JsonElement) = when {
            value.isJsonPrimitive && value.asJsonPrimitive.isBoolean -> "-${value.asBoolean}"
            else -> ""
        }

        private fun aliasCases(): List<Case> {
            val cases = mutableListOf<Case>()
            fun each(clazz: Class<*>, block: (Field, String, SerializedNameCompatible.With) -> Unit) {
                serializedFields(clazz).forEach { field ->
                    val canonical = field.getAnnotation(SerializedName::class.java)!!.value
                    field.getAnnotation(SerializedNameCompatible::class.java)?.with?.forEach { block(field, canonical, it) }
                }
            }
            each(ProjectConfig::class.java) { field, canonical, with ->
                sampleValue(canonical, field.type).forEach { value ->
                    val nested = when (canonical) {
                        "launchConfig" -> listOf("launchConfig.hideLogs -> launchConfig.logsVisible")
                        "build" -> listOf("build.build_id -> build.id", "build.build_number -> build.number", "build.build_time -> build.time")
                        else -> emptyList()
                    }
                    val expected = when (canonical) {
                        "launchConfig" -> mapOf("launchConfig.logsVisible" to JsonPrimitive(false), "launchConfig.slug" to JsonPrimitive("issue598-slug"))
                        "build" -> mapOf("build.id" to JsonPrimitive("ISSUE598-3"), "build.number" to JsonPrimitive(3), "build.time" to JsonPrimitive(5))
                        else -> emptyMap()
                    }
                    cases += Case(
                        "alias-${with.value}${label(value)}",
                        project(mapOf(with.value to value), replacing = canonical),
                        listOf("${with.value} -> $canonical") + nested,
                        expected,
                    )
                }
            }
            each(LaunchConfig::class.java) { field, canonical, with ->
                sampleValue(canonical, field.type).forEach { value ->
                    val written = if (with.isReversed) JsonPrimitive(!value.asBoolean) else value
                    cases += Case(
                        "alias-launchConfig.${with.value}${label(value)}",
                        project(mapOf("launchConfig" to obj(with.value to value))),
                        listOf("launchConfig.${with.value} -> launchConfig.$canonical"),
                        mapOf("launchConfig.$canonical" to written),
                    )
                }
            }
            each(BuildInfo::class.java) { field, canonical, with ->
                sampleValue(canonical, field.type).forEach { value ->
                    cases += Case(
                        "alias-build.${with.value}",
                        project(mapOf("build" to obj(with.value to value))),
                        listOf("build.${with.value} -> build.$canonical"),
                        mapOf("build.$canonical" to value),
                    )
                }
            }
            return cases
        }

        private fun spellingCases() = listOf(
            Case("spelling-version_code", project(mapOf("version_code" to JsonPrimitive(9)), replacing = "versionCode"),
                listOf("version_code -> versionCode"), mapOf("versionCode" to JsonPrimitive(9))),
            Case("spelling-PACKAGE-NAME", project(mapOf("PACKAGE-NAME" to JsonPrimitive("org.autojs.test.upper")), replacing = "packageName"),
                listOf("PACKAGE-NAME -> packageName"), mapOf("packageName" to JsonPrimitive("org.autojs.test.upper"))),
            Case("spelling-launchConfig.logs_visible", project(mapOf("launchConfig" to obj("logs_visible" to false))),
                listOf("launchConfig.logs_visible -> launchConfig.logsVisible"), mapOf("launchConfig.logsVisible" to JsonPrimitive(false))),
            Case("spelling-launchConfig.Run-On-Boot", project(mapOf("launchConfig" to obj("Run-On-Boot" to true))),
                listOf("launchConfig.Run-On-Boot -> launchConfig.runOnBoot"), mapOf("launchConfig.runOnBoot" to JsonPrimitive(true))),
            Case("spelling-build.ID", project(mapOf("build" to obj("ID" to "ISSUE598-7", "number" to 7, "time" to 8))),
                listOf("build.ID -> build.id"), mapOf("build.id" to JsonPrimitive("ISSUE598-7"))),
        )

        private fun sectionCases() = listOf(
            Case("section-Launch", project(mapOf("Launch" to obj("hideSplash" to true))),
                listOf("Launch -> launchConfig", "launchConfig.hideSplash -> launchConfig.splashVisible"),
                mapOf("launchConfig.splashVisible" to JsonPrimitive(false))),
            Case("section-launch_config", project(mapOf("launch_config" to obj("logsVisible" to false))),
                listOf("launch_config -> launchConfig"), mapOf("launchConfig.logsVisible" to JsonPrimitive(false))),
            Case("section-build_info", project(mapOf("build_info" to obj("id" to "ISSUE598-9", "number" to 9, "time" to 10))),
                listOf("build_info -> build"), mapOf("build.id" to JsonPrimitive("ISSUE598-9"))),
            Case("section-launch-null", project(mapOf("launch" to com.google.gson.JsonNull.INSTANCE)),
                listOf("launch -> launchConfig"), mapOf("launchConfig.logsVisible" to JsonPrimitive(true))),
        )

        // The built-in samples before P12.1 (issue #598): legacy keys, plus stableMode and scripts, which no class reads.
        // zh-CN: P12.1 之前的内置样例 (issue #598): 旧键, 以及没有任何类读取的 stableMode 与 scripts.
        private fun oldSample(name: String, packageName: String) = """
            {
              "assets": [],
              "useFeatures": [],
              "launchConfig": {
                "displaySplash": true,
                "hideLogs": true,
                "splashText": "Powered by AutoJs6",
                "stableMode": false
              },
              "main": "main.js",
              "name": "$name",
              "packageName": "$packageName",
              "scripts": {},
              "versionCode": 1,
              "versionName": "1.0.0"
            }
        """.trimIndent()

        val OLD_SAMPLES = linkedMapOf(
            "布局/Android 原生布局/专注时光" to oldSample("专注时光", "org.example.android_native_focus"),
            "布局/Vue2 + Vant (SFC)" to oldSample("Vue2 + Vant (SFC)", "org.example.vue2_vant"),
            "布局/可交互 HTML" to oldSample("可交互 HTML", "org.example.interactive_html"),
        )

        // The project of the device check (P12.2): a launch section with hideLogs, displaySplash and splashText.
        // zh-CN: 设备验收用的项目 (P12.2): launch 段, 含 hideLogs, displaySplash 与 splashText.
        val DEVICE_PROJECT = """
            {
              "name": "Issue 598",
              "package": "org.autojs.test.issue598.device",
              "version": "1.0.0",
              "versionCode": 1,
              "main": "main.js",
              "launch": {
                "hideLogs": true,
                "displaySplash": false,
                "splashText": "Issue 598 slug"
              }
            }
        """.trimIndent()

        private val REVERSED_ALL = mapOf(
            "hideLogs" to "logsVisible",
            "hideSplash" to "splashVisible",
            "hideLauncher" to "launcherVisible",
            "hideLogShortcut" to "logShortcutVisible",
            "hideSettingsShortcut" to "settingsShortcutVisible",
        )

        private fun comboCases(): List<Case> {
            val samples = OLD_SAMPLES.entries.mapIndexed { index, (_, text) ->
                Case(
                    "combo-old-sample-${index + 1}", text,
                    listOf(
                        "launchConfig.hideLogs -> launchConfig.logsVisible",
                        "launchConfig.displaySplash -> launchConfig.splashVisible",
                        "launchConfig.splashText -> launchConfig.slug",
                    ),
                    mapOf(
                        "launchConfig.logsVisible" to JsonPrimitive(false),
                        "launchConfig.splashVisible" to JsonPrimitive(true),
                        "launchConfig.slug" to JsonPrimitive("Powered by AutoJs6"),
                    ),
                    writeEvidence = index == 0,
                )
            }
            val reversed = listOf(true, false).map { value ->
                Case(
                    "combo-all-reversed-$value",
                    project(mapOf("launchConfig" to obj(*REVERSED_ALL.keys.map { it to value }.toTypedArray()))),
                    REVERSED_ALL.map { (alias, canonical) -> "launchConfig.$alias -> launchConfig.$canonical" },
                    REVERSED_ALL.values.associate { "launchConfig.$it" to JsonPrimitive(!value) },
                    writeEvidence = value,
                )
            }
            return samples + reversed + listOf(
                Case(
                    "combo-device-project", DEVICE_PROJECT,
                    listOf(
                        "package -> packageName",
                        "version -> versionName",
                        "launch -> launchConfig",
                        "launchConfig.hideLogs -> launchConfig.logsVisible",
                        "launchConfig.displaySplash -> launchConfig.splashVisible",
                        "launchConfig.splashText -> launchConfig.slug",
                    ),
                    mapOf(
                        "packageName" to JsonPrimitive("org.autojs.test.issue598.device"),
                        "versionName" to JsonPrimitive("1.0.0"),
                        "launchConfig.logsVisible" to JsonPrimitive(false),
                        "launchConfig.splashVisible" to JsonPrimitive(false),
                        "launchConfig.slug" to JsonPrimitive("Issue 598 slug"),
                    ),
                    writeEvidence = true,
                ),
                Case(
                    "combo-canonical-and-aliases",
                    project(mapOf(
                        "ignore" to element(listOf("build")),
                        "features" to element(listOf("continuation")),
                        "launchConfig" to obj("logsVisible" to false, "showSplash" to false, "bootRun" to true),
                        "buildInfo" to obj("build_id" to "ISSUE598-11", "number" to 11, "build_time" to 12),
                    )),
                    listOf(
                        "ignore -> excludeDirs",
                        "features -> useFeatures",
                        "buildInfo -> build",
                        "launchConfig.showSplash -> launchConfig.splashVisible",
                        "launchConfig.bootRun -> launchConfig.runOnBoot",
                        "build.build_id -> build.id",
                        "build.build_time -> build.time",
                    ),
                    mapOf(
                        "excludeDirs" to element(listOf("build")),
                        "useFeatures" to element(listOf("continuation")),
                        "launchConfig.logsVisible" to JsonPrimitive(false),
                        "launchConfig.splashVisible" to JsonPrimitive(false),
                        "launchConfig.runOnBoot" to JsonPrimitive(true),
                        "build.number" to JsonPrimitive(11),
                    ),
                    writeEvidence = true,
                ),
            )
        }

        private fun noneCases(): List<Case> {
            val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
            val samples = (NEW_SAMPLE_PATHS).mapIndexed { index, path ->
                val text = assets.open("sample/$path/${ProjectConfig.CONFIG_FILE_NAME}").use { it.readBytes().toString(Charsets.UTF_8) }
                Case("none-sample-${index + 1}", text, emptyList())
            }
            return samples + Case(
                "none-canonical-launchConfig",
                project(mapOf("launchConfig" to obj("logsVisible" to false, "splashVisible" to true, "slug" to "x"))),
                emptyList(),
            )
        }

        // The built-in samples that had legacy keys before P12.1 (3 layout samples, 2 continuation samples with "ignore").
        // zh-CN: P12.1 之前含旧键的内置样例 (3 个布局样例, 2 个用 "ignore" 的协程样例).
        val NEW_SAMPLE_PATHS = OLD_SAMPLES.keys.toList() + listOf("协程/UI模式中使用协程", "协程/协程HelloWorld")

        // Files that Gson cannot read; normal reading opens them through the repair or the regex fallback.
        // zh-CN: Gson 读不了的文件; 正常读取经修复或正则兜底打开它们.
        private fun unreadableCases() = listOf(
            Case(
                "unreadable-truncated",
                """{"name": "Issue 598", "packageName": "org.autojs.test.issue598", "versionName": "1.0.0", "versionCode": 1, "main": "main.js", "launchConfig": {"hideLogs": true}""",
                null, readable = false,
            ),
            Case(
                "unreadable-missing-commas",
                """{"name": "Issue 598" "package": "org.autojs.test.issue598" "versionName": "1.0.0" "versionCode": 1, "main": "main.js"}""",
                null, readable = false,
            ),
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Case> = aliasCases() + spellingCases() + sectionCases() + comboCases() + noneCases() + unreadableCases()

        private fun valueAt(tree: JsonObject, path: String): JsonElement? {
            val parts = path.split(".")
            var current: JsonElement? = tree
            parts.forEach { part -> current = current?.takeIf { it.isJsonObject }?.asJsonObject?.get(part) }
            return current
        }

        // Field values by reflection (fields with @SerializedName, recursively for launchConfig and build).
        // zh-CN: 经反射取的字段值 (带 @SerializedName 的字段, launchConfig 与 build 递归).
        fun snapshot(value: Any?): Any? = when (value) {
            null, is String, is Number, is Boolean -> value
            is List<*> -> value.map { snapshot(it) }
            is ProjectConfig, is LaunchConfig, is BuildInfo -> serializedFields(value.javaClass).associate {
                it.isAccessible = true
                it.name to snapshot(it.get(value))
            }
            else -> value.toString()
        }

    }

}
