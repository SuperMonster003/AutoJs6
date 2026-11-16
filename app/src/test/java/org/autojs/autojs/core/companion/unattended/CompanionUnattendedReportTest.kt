package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionApplyResult.Accessibility
import org.autojs.autojs.core.companion.CompanionApplyResult.PluginOutcome
import org.autojs.autojs.core.companion.CompanionApplyResult.SectionState
import org.autojs.autojs.core.companion.CompanionFileWriter
import org.autojs.autojs.core.companion.CompanionPackPlanner
import org.autojs.autojs.core.companion.CompanionPackTestKit
import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.PINYIN
import org.autojs.autojs.core.companion.PluginAction
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedReport.PasswordUse
import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.archive.SettingsEffects
import org.autojs.autojs.core.pref.deploy.DeploymentException
import org.autojs.autojs.core.pref.deploy.DeploymentResult
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.ui.settings.transfer.SettingsTransferOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/companion/ROADMAP.md P6.3 / P6.4 (R4, T14, T33): the result of an unattended apply lists every plugin, permission,
 * settings part and file by state, code and count; plugins the plan would install are `NOT_INSTALLED`; the declined and
 * failed deployment items show their kind and failure only; no value, target, label, password or message gets into the
 * JSON.
 *
 * zh-CN: ROADMAP P6.3 / P6.4 (R4, T14, T33): 无人值守应用的结果按状态, 结果码与计数列出每个插件, 权限, 设置部分与文件; 计划要安装的插件为
 * `NOT_INSTALLED`; 放弃与失败的部署项只给出种类与失败原因; JSON 中没有任何值, 目标, label, 口令或消息.
 */
class CompanionUnattendedReportTest {

    private val manifest = CompanionPackTestKit.standardPack().manifest

    private val plan = CompanionPackPlanner.plan(
        manifest,
        CompanionPackPlanner.Device(31, listOf("arm64-v8a"), HOST, 6641, setOf("post_notifications", "all_files_access")),
        // 3-Setup Installer is installed (adb did it); the others are not, so the plan would install them.
        mapOf(INSTALLER to CompanionPackPlanner.Installed(INSTALLER, 149, "1.2.2", official = true)),
        CompanionPackPlanner.InstallCapability(false),
        index = null,
        choices = CompanionPackPlanner.Choices(),
    )

    private val secret = "SECRET-VALUE-42"

    private fun result(): CompanionApplyResult = CompanionApplyResult(
        plugins = plan.plugins.map { step ->
            when (step.action) {
                PluginAction.SKIP -> CompanionApplyResult.Plugin(step, PluginOutcome.SKIPPED, enabled = true)
                PluginAction.INSTALL, PluginAction.DOWNLOAD -> CompanionApplyResult.Plugin(step, PluginOutcome.FAILED, detail = CompanionUnattendedReport.NOT_INSTALLED)
                else -> CompanionApplyResult.Plugin(step, PluginOutcome.UNAVAILABLE)
            }
        },
        permissions = CompanionApplyResult.Permissions(
            SectionState.DONE,
            listOf(CompanionApplyResult.Permission("post_notifications", true, true), CompanionApplyResult.Permission("all_files_access", false, false)),
            unsupported = listOf("xiaomi_background_popup"),
            accessibility = Accessibility.NEEDS_USER,
            detail = secret,
        ),
        settings = CompanionApplyResult.Settings(SectionState.DONE, detail = secret, report = secret),
        files = listOf(
            CompanionFileWriter.Result("p/main.js", 10, CompanionFileWriter.Outcome.WRITTEN),
            CompanionFileWriter.Result("p/lib.js", 10, CompanionFileWriter.Outcome.OVERWRITTEN, trashId = "trash-1"),
            CompanionFileWriter.Result("p/x.js", 10, CompanionFileWriter.Outcome.FAILED, CompanionFileWriter.Failure.WRITE, secret),
        ),
        cancelled = false,
    )

    private fun outcome() = SettingsTransferOutcome(
        categories = 28, written = 19, restored = 1, changed = 18,
        skips = mapOf(SkipReason.DECLINED to 2),
        failedEffects = listOf(SettingsEffects.Entry.THEME_COLOR),
        backupFailure = secret,
        deployments = listOf(
            DeploymentResult(DeploymentKind.CREATE_DIRECTORY, "store", secret, "/sdcard/$secret"),
            DeploymentResult(DeploymentKind.DOWNLOAD_EDITOR_FONT, "store", "font", secret, DeploymentException.Reason.NETWORK, secret),
        ),
        data = listOf(SettingsTransferOutcome.DataOutcome("data_shortcuts", 3, 2, restorable = listOf(secret), failure = secret)),
        plugins = listOf(SettingsTransferOutcome.PluginOutcome(PINYIN, secret, written = 4, skipped = 1, failure = secret)),
    )

    private fun report(details: CompanionUnattendedReport.SettingsDetails?) =
        CompanionUnattendedReport.of(result(), setOf(ACE), details, welcomeMarked = true)

    @Test
    fun pluginsTheUnattendedApplyLeavesToAdbAreNotInstalled() {
        @Suppress("UNCHECKED_CAST")
        val plugins = report(null)["plugins"] as List<Map<String, Any?>>
        val byName = plugins.associateBy { it["packageName"] }
        assertEquals("SKIPPED", byName[INSTALLER]!!["outcome"])
        assertEquals("INSTALLED_SAME", byName[INSTALLER]!!["reason"])
        assertEquals(true, byName[INSTALLER]!!["enabled"])
        assertEquals("NOT_INSTALLED", byName[ACE]!!["outcome"])
        assertEquals("INSTALL", byName[ACE]!!["action"])
        assertEquals(false, report(null)["clean"])
    }

    @Test
    fun theReportCarriesNoValue() {
        val details = CompanionUnattendedReport.SettingsDetails(
            categories = listOf("appearance", "credentials"), plugins = listOf(PINYIN), locked = emptyList(), lockedPlugins = listOf(ACE),
            ignored = listOf("unknown_one"), leftOut = listOf("developer"), leftOutPlugins = listOf(INSTALLER), password = PasswordUse.USED,
            outcome = outcome(), undoAvailable = true, ignoredPlugins = listOf("org.example.not.in.the.archive"),
        )
        val report = report(details)
        val text = CompanionUnattendedContract.json(report)
        assertFalse(text, text.contains(secret))
        assertFalse(text, text.contains("trash-1"))
        val parsed = SettingsJson.parse(text) as Map<*, *>
        val settings = parsed["settings"] as Map<*, *>
        assertEquals("used", settings["password"])
        assertEquals(true, settings["undoAvailable"])
        assertEquals(listOf("unknown_one"), settings["ignoredCategories"])
        assertEquals(listOf("developer"), settings["leftOut"])
        assertEquals(listOf(INSTALLER), settings["leftOutPlugins"])
        assertEquals(listOf("org.example.not.in.the.archive"), settings["ignoredPlugins"])
        val imported = settings["imported"] as Map<*, *>
        assertEquals(mapOf("DECLINED" to 2), imported["skips"])
        assertEquals(true, imported["backupFailed"])
        assertEquals(listOf(mapOf("kind" to "CREATE_DIRECTORY", "failure" to null), mapOf("kind" to "DOWNLOAD_EDITOR_FONT", "failure" to "NETWORK")), imported["deployments"])
        assertEquals(listOf(mapOf("id" to "data_shortcuts", "entries" to 3, "added" to 2, "failed" to true)), imported["data"])
        assertEquals(listOf(mapOf("packageName" to PINYIN, "written" to 4, "skipped" to 1, "failed" to true)), imported["plugins"])
        val permissions = parsed["permissions"] as Map<*, *>
        assertEquals(listOf("all_files_access"), permissions["missing"])
        assertEquals("NEEDS_USER", permissions["accessibility"])
        val files = parsed["files"] as List<*>
        assertEquals(listOf("WRITTEN", "OVERWRITTEN", "FAILED"), files.map { (it as Map<*, *>)["outcome"] })
        assertEquals(listOf(false, true, false), files.map { (it as Map<*, *>)["trashed"] })
        assertEquals(true, parsed["welcomeMarked"])
    }

    @Test
    fun settingsWithoutDetailsHaveTheirStateOnly() {
        assertEquals(mapOf("state" to "DONE"), report(null)["settings"])
        assertTrue(CompanionUnattendedContract.json(report(null)).contains("\"retryable\":true"))
    }
}
