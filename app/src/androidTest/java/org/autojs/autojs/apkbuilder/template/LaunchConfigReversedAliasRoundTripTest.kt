package org.autojs.autojs.apkbuilder.template

import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonObject
import org.autojs.autojs.project.LaunchConfig
import org.autojs.autojs.project.ProjectConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File

/**
 * Round trip of launchConfig keys through "read -> toJson(true) -> read" (issue #596, docs/issues/ROADMAP.md P1.1 and P6.1).
 *
 * Groups:
 * - a: Gson path, 5 reversed aliases x true / false.
 * - b: regex fallback path (`tryReadCrucialData`), 5 reversed aliases x true / false.
 * - c: control group, forward aliases and canonical keys x true / false.
 * - d: existing conflict behavior of `applyOriginalJsonKeys` (original key and canonical key both present).
 * - e: regex fallback path, the other 8 aliases that the fallback parser lacked before P6.2 (booleans x true / false, `splashText` x 2 strings).
 * - f: consistency, each of the 29 launchConfig keys (8 canonical keys and 21 aliases) read from the same input by Gson and by the regex fallback,
 *      the 8 fields and the launchConfig written back must be the same.
 *
 * Outputs of groups c and d are written to `files/issue596-roundtrip/` of the target app,
 * so that `tools/issue594/issue596_roundtrip_check.py` can compare them byte by byte before and after the fix.
 *
 * zh-CN:
 *
 * launchConfig 各键在 "读取 -> toJson(true) -> 读取" 中的往返 (issue #596, docs/issues/ROADMAP.md P1.1 与 P6.1).
 *
 * 分组:
 * - a: Gson 路径, 5 个反向别名 x true / false.
 * - b: 正则兜底路径 (`tryReadCrucialData`), 5 个反向别名 x true / false.
 * - c: 对照组, 正向别名与规范键 x true / false.
 * - d: `applyOriginalJsonKeys` 的既有冲突行为 (原键与规范键同时存在).
 * - e: 正则兜底路径, P6.2 之前兜底解析缺少的其余 8 个别名 (布尔键 x true / false, `splashText` x 2 个字符串).
 * - f: 一致性, launchConfig 的 29 个键 (规范键 8 个与别名 21 个) 的同一输入分别经 Gson 与正则兜底读取,
 *      8 个字段与写回的 launchConfig 应相同.
 *
 * c 组与 d 组的输出写入目标应用的 `files/issue596-roundtrip/`,
 * 供 `tools/issue594/issue596_roundtrip_check.py` 在修复前后逐字节比对.
 */
@RunWith(Parameterized::class)
class LaunchConfigReversedAliasRoundTripTest(private val case: Case) {

    data class Case(
        val group: String,
        val key: String,
        val canonicalKey: String,
        // Boolean, or String for slug and its aliases.
        // zh-CN: 布尔值, slug 及其别名为字符串.
        val value: Any,
        val isReversed: Boolean = false,
        val usesFallbackParser: Boolean = false,
        val detectConflicts: Boolean = false,
    ) {
        val id get() = "$group-$key-$value" + if (group == "d") "-detectConflicts=$detectConflicts" else ""

        override fun toString() = id
    }

    @Test
    fun roundTrip() {
        // Ensure the target Application (and GlobalAppContext used by LaunchConfig) is ready.
        // zh-CN: 确保目标 Application (以及 LaunchConfig 使用的 GlobalAppContext) 已就绪.
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

        when (case.group) {
            "d" -> verifyExistingConflictBehavior()
            "f" -> verifyConsistency()
            else -> verifyRoundTrip()
        }
    }

    private fun verifyRoundTrip() {
        val input = projectJson("""{"${case.key}": ${jsonLiteral(case.value)}}""")
        val first = when {
            case.usesFallbackParser -> readWithFallbackParser(input)
            else -> ProjectConfig.fromJson(input)
        }
        assertNotNull("first read", first)
        first!!

        val expectedField = if (case.isReversed) !(case.value as Boolean) else case.value
        assertEquals("first read: ${case.canonicalKey}", expectedField, fieldOf(first, case.canonicalKey))

        val outputs = mutableListOf<String>()
        var current: ProjectConfig = first
        repeat(SAVE_ROUNDS) { index ->
            val round = index + 1
            val saved = current.toJson(true)
            outputs += saved
            val launch = JSONObject(saved).getJSONObject("launchConfig")
            assertTrue("save $round: key \"${case.key}\" is kept, got $launch", launch.has(case.key))
            if (case.key != case.canonicalKey) {
                assertFalse("save $round: canonical key \"${case.canonicalKey}\" is not added, got $launch", launch.has(case.canonicalKey))
            }
            assertEquals("save $round: JSON value of \"${case.key}\"", case.value, launch.get(case.key))

            val reread = ProjectConfig.fromJson(saved)
            assertNotNull("save $round: re-read", reread)
            current = reread!!
            assertEquals("save $round: ${case.canonicalKey} after re-read", fieldOf(first, case.canonicalKey), fieldOf(current, case.canonicalKey))
        }
        assertEquals("save 1 and save 2 are identical", outputs[0], outputs[1])
        assertEquals("save 2 and save 3 are identical", outputs[1], outputs[2])

        if (case.group == "c") {
            writeEvidence(outputs[0])
        }
    }

    private fun verifyConsistency() {
        val input = projectJson("""{"${case.key}": ${jsonLiteral(case.value)}}""")
        val viaGson = ProjectConfig.fromJson(input)
        assertNotNull("Gson read", viaGson)
        viaGson!!
        val viaFallback = readWithFallbackParser(input)

        val differences = CANONICAL_FIELDS.filter { fieldOf(viaGson, it) != fieldOf(viaFallback, it) }.map {
            "$it: Gson ${fieldOf(viaGson, it)}, fallback ${fieldOf(viaFallback, it)}"
        }
        assertTrue("fields read from {\"${case.key}\": ${jsonLiteral(case.value)}} differ: $differences", differences.isEmpty())

        // The original key recorded by each parser decides how the launchConfig is written back.
        // zh-CN: 两种解析各自记录的原键名决定 launchConfig 如何写回.
        val savedViaGson = JSONObject(viaGson.toJson(true)).getJSONObject("launchConfig").toString()
        val savedViaFallback = JSONObject(viaFallback.toJson(true)).getJSONObject("launchConfig").toString()
        assertEquals("launchConfig written back after reading \"${case.key}\"", savedViaGson, savedViaFallback)
    }

    private fun verifyExistingConflictBehavior() {
        val launchConfig = LaunchConfig()
        launchConfig.recordOriginalJsonKey(case.canonicalKey, case.key)
        val value = case.value as Boolean
        val json = JsonObject().apply {
            addProperty(case.canonicalKey, value)
            addProperty(case.key, value)
        }
        if (case.detectConflicts) {
            try {
                launchConfig.applyOriginalJsonKeys(json, true)
                fail("detectConflicts = true should throw, got $json")
            } catch (e: IllegalStateException) {
                writeEvidence("IllegalStateException: ${e.message}")
            }
        } else {
            launchConfig.applyOriginalJsonKeys(json, false)
            assertEquals("""{"${case.key}":${case.value}}""", json.toString())
            writeEvidence(json.toString())
        }
    }

    private fun writeEvidence(content: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), EVIDENCE_DIR_NAME).apply { mkdirs() }
        File(dir, "${case.id}.txt").writeText(content)
    }

    companion object {

        private const val SAVE_ROUNDS = 3
        private const val EVIDENCE_DIR_NAME = "issue596-roundtrip"

        private val REVERSED_ALIASES = linkedMapOf(
            "hideLogs" to "logsVisible",
            "hideSplash" to "splashVisible",
            "hideLauncher" to "launcherVisible",
            "hideLogShortcut" to "logShortcutVisible",
            "hideSettingsShortcut" to "settingsShortcutVisible",
        )

        private val FORWARD_ALIASES = linkedMapOf(
            "showLogs" to "logsVisible",
            "displayLogs" to "logsVisible",
            "showSplash" to "splashVisible",
            "displaySplash" to "splashVisible",
            "showLauncher" to "launcherVisible",
            "displayLauncher" to "launcherVisible",
            "showLogShortcut" to "logShortcutVisible",
            "displayLogShortcut" to "logShortcutVisible",
            "showSettingsShortcut" to "settingsShortcutVisible",
            "displaySettingsShortcut" to "settingsShortcutVisible",
        )

        private val CANONICAL_KEYS = REVERSED_ALIASES.values.toList()

        private val RUN_ON_BOOT_ALIASES = listOf("bootRun", "autoRunOnBoot", "bootAutoStart", "autoStartOnBoot")

        private val SLUG_ALIASES = listOf("slugText", "splashText")

        // All 8 canonical keys of launchConfig, in field order.
        // zh-CN: launchConfig 的全部 8 个规范键, 按字段顺序.
        private val CANONICAL_FIELDS = CANONICAL_KEYS + listOf("runOnBoot", "requiresSharedStorage", "slug")

        // Aliases that the regex fallback parser lacked before P6.2 (D7), other than the reversed ones in group b.
        // zh-CN: P6.2 (D7) 之前正则兜底解析缺少的别名, 不含 b 组的反向别名.
        private val FALLBACK_FORWARD_ALIASES = linkedMapOf(
            "showLogs" to "logsVisible",
            "displayLogs" to "logsVisible",
            "showSplash" to "splashVisible",
            "showLauncher" to "launcherVisible",
            "bootRun" to "runOnBoot",
            "bootAutoStart" to "runOnBoot",
            "autoStartOnBoot" to "runOnBoot",
            "splashText" to "slug",
        )

        private val TEXT_VALUES = listOf("Q7-text-1", "Q7-text-2")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Case> {
            val values = listOf(true, false)
            val a = REVERSED_ALIASES.flatMap { (alias, canonical) ->
                values.map { Case("a", alias, canonical, it, isReversed = true) }
            }
            val b = REVERSED_ALIASES.flatMap { (alias, canonical) ->
                values.map { Case("b", alias, canonical, it, isReversed = true, usesFallbackParser = true) }
            }
            val c = FORWARD_ALIASES.flatMap { (alias, canonical) ->
                values.map { Case("c", alias, canonical, it) }
            } + CANONICAL_KEYS.flatMap { canonical ->
                values.map { Case("c", canonical, canonical, it) }
            }
            val d = listOf(true, false).map {
                Case("d", "hideLogs", "logsVisible", true, isReversed = true, detectConflicts = it)
            }
            val e = FALLBACK_FORWARD_ALIASES.flatMap { (alias, canonical) ->
                (if (canonical == "slug") TEXT_VALUES else values).map { Case("e", alias, canonical, it, usesFallbackParser = true) }
            }
            val allKeys = CANONICAL_FIELDS.map { Triple(it, it, false) } +
                    REVERSED_ALIASES.map { (alias, canonical) -> Triple(alias, canonical, true) } +
                    FORWARD_ALIASES.map { (alias, canonical) -> Triple(alias, canonical, false) } +
                    RUN_ON_BOOT_ALIASES.map { Triple(it, "runOnBoot", false) } +
                    SLUG_ALIASES.map { Triple(it, "slug", false) }
            val f = allKeys.flatMap { (key, canonical, isReversed) ->
                (if (canonical == "slug") TEXT_VALUES.take(1) else values).map { Case("f", key, canonical, it, isReversed = isReversed) }
            }
            return a + b + c + d + e + f
        }

        private fun jsonLiteral(value: Any) = when (value) {
            is String -> JSONObject.quote(value)
            else -> value.toString()
        }

        private fun projectJson(launchConfig: String) = """
            {
              "name": "Issue 596",
              "packageName": "org.autojs.test.issue596",
              "versionName": "1.0.0",
              "versionCode": 1,
              "main": "main.js",
              "launchConfig": $launchConfig
            }
        """.trimIndent()

        private fun readWithFallbackParser(json: String): ProjectConfig {
            val method = ProjectConfig::class.java.getDeclaredMethod(
                "tryReadCrucialData",
                String::class.java,
                String::class.java,
                Boolean::class.javaPrimitiveType,
            )
            method.isAccessible = true
            return method.invoke(null, json, "/issue596/project.json", false) as ProjectConfig
        }

        private fun fieldOf(config: ProjectConfig, canonicalKey: String): Any {
            val launchConfig = config.launchConfig
            return when (canonicalKey) {
                "logsVisible" -> launchConfig.isLogsVisible
                "splashVisible" -> launchConfig.isSplashVisible
                "launcherVisible" -> launchConfig.isLauncherVisible
                "logShortcutVisible" -> launchConfig.isLogShortcutVisible
                "settingsShortcutVisible" -> launchConfig.isSettingsShortcutVisible
                "runOnBoot" -> launchConfig.isRunOnBoot
                "requiresSharedStorage" -> launchConfig.requiresSharedStorage
                "slug" -> launchConfig.slug
                else -> throw IllegalArgumentException("Unknown canonical key: $canonicalKey")
            }
        }

    }

}
