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
 * Round trip of launchConfig visibility keys through "read -> toJson(true) -> read" (issue #596, docs/issues/ROADMAP.md P1.1).
 *
 * Groups:
 * - a: Gson path, 5 reversed aliases x true / false.
 * - b: regex fallback path (`tryReadCrucialData`), 3 reversed aliases x true / false.
 * - c: control group, forward aliases and canonical keys x true / false.
 * - d: existing conflict behavior of `applyOriginalJsonKeys` (original key and canonical key both present).
 *
 * Outputs of groups c and d are written to `files/issue596-roundtrip/` of the target app,
 * so that `tools/issue594/issue596_roundtrip_check.py` can compare them byte by byte before and after the fix.
 *
 * zh-CN:
 *
 * launchConfig 可见性键在 "读取 -> toJson(true) -> 读取" 中的往返 (issue #596, docs/issues/ROADMAP.md P1.1).
 *
 * 分组:
 * - a: Gson 路径, 5 个反向别名 x true / false.
 * - b: 正则兜底路径 (`tryReadCrucialData`), 3 个反向别名 x true / false.
 * - c: 对照组, 正向别名与规范键 x true / false.
 * - d: `applyOriginalJsonKeys` 的既有冲突行为 (原键与规范键同时存在).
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
        val value: Boolean,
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
            else -> verifyRoundTrip()
        }
    }

    private fun verifyRoundTrip() {
        val input = projectJson("""{"${case.key}": ${case.value}}""")
        val first = when {
            case.usesFallbackParser -> readWithFallbackParser(input)
            else -> ProjectConfig.fromJson(input)
        }
        assertNotNull("first read", first)
        first!!

        val expectedField = if (case.isReversed) !case.value else case.value
        assertEquals("first read: ${case.canonicalKey}", expectedField, visibilityOf(first, case.canonicalKey))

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
            assertEquals("save $round: JSON value of \"${case.key}\"", case.value, launch.getBoolean(case.key))

            val reread = ProjectConfig.fromJson(saved)
            assertNotNull("save $round: re-read", reread)
            current = reread!!
            assertEquals("save $round: ${case.canonicalKey} after re-read", visibilityOf(first, case.canonicalKey), visibilityOf(current, case.canonicalKey))
        }
        assertEquals("save 1 and save 2 are identical", outputs[0], outputs[1])
        assertEquals("save 2 and save 3 are identical", outputs[1], outputs[2])

        if (case.group == "c") {
            writeEvidence(outputs[0])
        }
    }

    private fun verifyExistingConflictBehavior() {
        val launchConfig = LaunchConfig()
        launchConfig.recordOriginalJsonKey(case.canonicalKey, case.key)
        val json = JsonObject().apply {
            addProperty(case.canonicalKey, case.value)
            addProperty(case.key, case.value)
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

        // Reversed aliases that the regex fallback parser recognizes.
        // zh-CN: 正则兜底解析能识别的反向别名.
        private val FALLBACK_REVERSED_ALIASES = listOf("hideLogs", "hideLogShortcut", "hideSettingsShortcut")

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

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Case> {
            val values = listOf(true, false)
            val a = REVERSED_ALIASES.flatMap { (alias, canonical) ->
                values.map { Case("a", alias, canonical, it, isReversed = true) }
            }
            val b = FALLBACK_REVERSED_ALIASES.flatMap { alias ->
                values.map { Case("b", alias, REVERSED_ALIASES.getValue(alias), it, isReversed = true, usesFallbackParser = true) }
            }
            val c = FORWARD_ALIASES.flatMap { (alias, canonical) ->
                values.map { Case("c", alias, canonical, it) }
            } + CANONICAL_KEYS.flatMap { canonical ->
                values.map { Case("c", canonical, canonical, it) }
            }
            val d = listOf(true, false).map {
                Case("d", "hideLogs", "logsVisible", true, isReversed = true, detectConflicts = it)
            }
            return a + b + c + d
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

        private fun visibilityOf(config: ProjectConfig, canonicalKey: String): Boolean {
            val launchConfig = config.launchConfig
            return when (canonicalKey) {
                "logsVisible" -> launchConfig.isLogsVisible
                "splashVisible" -> launchConfig.isSplashVisible
                "launcherVisible" -> launchConfig.isLauncherVisible
                "logShortcutVisible" -> launchConfig.isLogShortcutVisible
                "settingsShortcutVisible" -> launchConfig.isSettingsShortcutVisible
                else -> throw IllegalArgumentException("Unknown canonical key: $canonicalKey")
            }
        }

    }

}
