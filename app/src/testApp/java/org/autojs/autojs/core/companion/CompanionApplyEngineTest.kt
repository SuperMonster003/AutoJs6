package org.autojs.autojs.core.companion

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.companion.CompanionApplyEngine.InstallReport
import org.autojs.autojs.core.companion.CompanionApplyEngine.PermissionReport
import org.autojs.autojs.core.companion.CompanionApplyEngine.Phase
import org.autojs.autojs.core.companion.CompanionApplyEngine.Section
import org.autojs.autojs.core.companion.CompanionApplyEngine.SettingsReport
import org.autojs.autojs.core.companion.CompanionApplyResult.Accessibility
import org.autojs.autojs.core.companion.CompanionApplyResult.PluginOutcome
import org.autojs.autojs.core.companion.CompanionApplyResult.SectionState
import org.autojs.autojs.core.companion.CompanionFileWriter.Outcome
import org.autojs.autojs.core.companion.CompanionPackPlanner.Choices
import org.autojs.autojs.core.companion.CompanionPackPlanner.Device
import org.autojs.autojs.core.companion.CompanionPackPlanner.Index
import org.autojs.autojs.core.companion.CompanionPackPlanner.IndexRelease
import org.autojs.autojs.core.companion.CompanionPackPlanner.InstallCapability
import org.autojs.autojs.core.companion.CompanionPackPlanner.Installed
import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.PINYIN
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/companion/ROADMAP.md P3.6 / P3.8 (T8, T9, T10): [CompanionApplyEngine] runs the parts in the order of T8, keeps
 * a failing part from stopping the next, stops the parts not started once the user cancels (also from the installer),
 * leaves out what the choices leave out, asks for the storage access only when files are written, and maps everything
 * into [CompanionApplyResult] (outcomes, readiness, enable states, updates, what "Undo" covers, whether to offer "Apply
 * again").
 *
 * zh-CN: ROADMAP P3.6 / P3.8 (T8, T9, T10): [CompanionApplyEngine] 按 T8 的顺序运行各部分, 某部分失败不阻止下一部分, 用户取消 (含在安装器中停止)
 * 后不再开始其余部分, 略去用户未选的部分, 只在写入文件时请求存储权限, 并把一切归入 [CompanionApplyResult] (结果, 就绪, 启用状态, 更新, 撤销范围,
 * 是否提供 "再次应用").
 */
class CompanionApplyEngineTest {

    private val manifest = standardPack().manifest

    private val device = Device(31, listOf("arm64-v8a", "armeabi-v7a", "armeabi"), HOST, 6641, setOf("post_notifications", "all_files_access", "usage_stats"))

    private val index = Index(
        mapOf(
            PINYIN to listOf(IndexRelease(40, "1.4.0", sizeBytes = 400), IndexRelease(41, "1.4.1", sizeBytes = 410)),
            ACE to listOf(IndexRelease(393, "2.49.0", listOf("arm64-v8a")), IndexRelease(400, "2.50.0", listOf("arm64-v8a"))),
        ),
    )

    private fun plan(choices: Choices = Choices(), installed: Map<String, Installed> = emptyMap()) =
        CompanionPackPlanner.plan(manifest, device, installed, InstallCapability(silent = false), index, choices)

    /** Steps that log their calls and answer as configured. */
    private class FakeSteps : CompanionApplyEngine.Steps {
        val calls = mutableListOf<String>()
        var cancelAfter: String? = null
        var installAnswer: (List<PluginStep>) -> List<InstallReport> = { list -> list.map { InstallReport(it.packageName, InstallReport.State.INSTALLED) } }
        var settingsAnswer: () -> SettingsReport = { SettingsReport(SectionState.DONE, report = "report") }
        var ready: (List<String>) -> Set<String> = { it.toSet() }
        var permissionsAsked: Triple<List<String>, Boolean, Boolean>? = null

        override fun isCancelled(): Boolean = cancelAfter != null && cancelAfter in calls

        override suspend fun permissions(ids: List<String>, accessibilityService: Boolean, storage: Boolean): PermissionReport {
            calls += "permissions"
            permissionsAsked = Triple(ids, accessibilityService, storage)
            return PermissionReport(ids.map { CompanionApplyResult.Permission(it, before = it == "post_notifications", after = it != "usage_stats") }, if (accessibilityService) Accessibility.NEEDS_USER else Accessibility.NOT_WANTED)
        }

        override suspend fun install(plugins: List<PluginStep>): List<InstallReport> {
            calls += "install:" + plugins.joinToString(",") { it.packageName.substringAfterLast('.') }
            return installAnswer(plugins)
        }

        override suspend fun awaitReady(packageNames: List<String>): Set<String> {
            calls += "ready:" + packageNames.joinToString(",") { it.substringAfterLast('.') }
            return ready(packageNames)
        }

        override suspend fun importSettings(): SettingsReport {
            calls += "settings"
            return settingsAnswer()
        }

        override suspend fun writeFiles(files: List<FileStep>, onFile: (Int, Int) -> Unit): List<CompanionFileWriter.Result> {
            calls += "files:${files.size}"
            files.indices.forEach { onFile(it, files.size) }
            return files.map { CompanionFileWriter.Result(it.path, it.sizeBytes, Outcome.WRITTEN) }
        }

        override suspend fun enabled(packageNames: List<String>): Map<String, Boolean> {
            calls += "enabled"
            return packageNames.associateWith { it != ACE }
        }
    }

    @Test
    fun runsThePartsInTheOrderOfT8() {
        val steps = FakeSteps()
        val progress = mutableListOf<CompanionApplyEngine.Progress>()
        val result = runBlocking { CompanionApplyEngine(steps).run(plan(), progress::add) }
        assertEquals(listOf("permissions", "install:installer,editor,pinyin4j", "ready:installer,editor,pinyin4j", "settings", "files:2", "enabled"), steps.calls)
        assertEquals(Triple(listOf("post_notifications", "all_files_access"), true, true), steps.permissionsAsked)
        assertEquals(listOf(Section.PERMISSIONS, Section.PLUGINS, Section.READY, Section.SETTINGS, Section.FILES), progress.map { it.section }.distinct())
        assertTrue(progress.any { it.section == Section.FILES && it.phase == Phase.RUNNING && it.done == 1 && it.total == 2 })
        assertEquals(listOf(INSTALLER, ACE, PINYIN), result.plugins.map { it.step.packageName })
        assertEquals(listOf(PluginOutcome.INSTALLED, PluginOutcome.INSTALLED, PluginOutcome.INSTALLED), result.plugins.map { it.outcome })
        assertEquals(listOf(true, true, true), result.plugins.map { it.ready })
        assertEquals(listOf(true, false, true), result.plugins.map { it.enabled })
        assertEquals(SectionState.DONE, result.settings.state)
        assertEquals("report", result.settings.report)
        assertTrue(result.settingsUndoable)
        assertEquals(Accessibility.NEEDS_USER, result.permissions.accessibility)
        assertEquals(listOf(Outcome.WRITTEN, Outcome.WRITTEN), result.files.map { it.outcome })
        assertFalse(result.cancelled)
        assertFalse(result.retryable)
        // Ace Editor 2.50.0 and Pinyin4j 1.4.1 are newer than the versions just installed (D11).
        assertEquals(listOf(ACE, PINYIN), result.updates.map { it.step.packageName })
    }

    @Test
    fun aFailingPartDoesNotStopTheNext() {
        val steps = FakeSteps().apply {
            installAnswer = { throw IllegalStateException("installer gone") }
            settingsAnswer = { throw IllegalStateException("archive gone") }
        }
        val result = runBlocking { CompanionApplyEngine(steps).run(plan()) }
        // Nothing is installed, so no enable state is asked for.
        assertEquals(listOf("permissions", "install:installer,editor,pinyin4j", "settings", "files:2"), steps.calls)
        assertTrue(result.plugins.all { it.outcome == PluginOutcome.FAILED && it.detail == "installer gone" && it.ready == null })
        assertEquals(SectionState.FAILED, result.settings.state)
        assertEquals("archive gone", result.settings.detail)
        assertEquals(listOf(Outcome.WRITTEN, Outcome.WRITTEN), result.files.map { it.outcome })
        assertTrue(result.retryable)
    }

    @Test
    fun installResultsMapToOutcomesAndReadiness() {
        val steps = FakeSteps().apply {
            installAnswer = { list ->
                list.map {
                    when (it.packageName) {
                        ACE -> InstallReport(ACE, InstallReport.State.FAILED, "Not the official certificate", refused = true)
                        else -> InstallReport(it.packageName, InstallReport.State.INSTALLED)
                    }
                }
            }
            ready = { names -> names.filter { it != PINYIN }.toSet() }
        }
        // 3-Setup Installer 1.2.1 is installed: an update.
        val installed = mapOf(INSTALLER to Installed(INSTALLER, 140, "1.2.1", official = true))
        val result = runBlocking { CompanionApplyEngine(steps).run(plan(installed = installed)) }
        assertEquals("ready:installer,pinyin4j", steps.calls.first { it.startsWith("ready:") })
        val byName = result.plugins.associateBy { it.step.packageName }
        assertEquals(PluginOutcome.UPDATED, byName.getValue(INSTALLER).outcome)
        assertEquals(PluginOutcome.FAILED, byName.getValue(ACE).outcome)
        assertTrue(byName.getValue(ACE).refused)
        assertEquals("Not the official certificate", byName.getValue(ACE).detail)
        assertNull(byName.getValue(ACE).ready)
        assertEquals(true, byName.getValue(INSTALLER).ready)
        assertEquals(false, byName.getValue(PINYIN).ready)
        assertEquals(listOf(INSTALLER), result.installedNow.filter { it.outcome == PluginOutcome.UPDATED }.map { it.step.packageName })
        assertTrue(result.retryable)
    }

    @Test
    fun aCancelStopsThePartsNotStarted() {
        val steps = FakeSteps().apply { cancelAfter = "permissions" }
        val result = runBlocking { CompanionApplyEngine(steps).run(plan()) }
        assertEquals(listOf("permissions"), steps.calls)
        assertTrue(result.cancelled)
        assertTrue(result.plugins.all { it.outcome == PluginOutcome.CANCELLED })
        assertEquals(SectionState.CANCELLED, result.settings.state)
        assertEquals(listOf(Outcome.CANCELLED, Outcome.CANCELLED), result.files.map { it.outcome })
        assertFalse(result.settingsUndoable)
        assertTrue(result.retryable)
    }

    @Test
    fun stoppingTheInstallerStopsTheRest() {
        val steps = FakeSteps().apply {
            installAnswer = { list -> list.mapIndexed { i, p -> InstallReport(p.packageName, if (i == 0) InstallReport.State.INSTALLED else InstallReport.State.CANCELLED) } }
        }
        val result = runBlocking { CompanionApplyEngine(steps).run(plan()) }
        assertEquals(listOf("permissions", "install:installer,editor,pinyin4j", "enabled"), steps.calls)
        assertEquals(listOf(PluginOutcome.INSTALLED, PluginOutcome.CANCELLED, PluginOutcome.CANCELLED), result.plugins.map { it.outcome })
        // The wait for readiness is skipped after the stop: unknown, not a timeout.
        assertEquals(listOf(null, null, null), result.plugins.map { it.ready })
        assertEquals(SectionState.CANCELLED, result.settings.state)
        assertTrue(result.cancelled)
    }

    @Test
    fun aCancelledInstallationWhosePackageLandedCountsAsInstalled() {
        val cancelled = InstallReport(PINYIN, InstallReport.State.CANCELLED)
        assertEquals(InstallReport.State.INSTALLED, InstallReport.reconciled(cancelled, 12, 12, official = true).state)
        assertEquals(InstallReport.State.INSTALLED, InstallReport.reconciled(cancelled, 13, 12, official = true).state)
        // Not on the device, an older version, not official, or no known target version: still cancelled.
        assertEquals(cancelled, InstallReport.reconciled(cancelled, null, 12, official = true))
        assertEquals(cancelled, InstallReport.reconciled(cancelled, 11, 12, official = true))
        assertEquals(cancelled, InstallReport.reconciled(cancelled, 12, 12, official = false))
        assertEquals(cancelled, InstallReport.reconciled(cancelled, 12, null, official = true))
        // A failure stays a failure.
        val failed = InstallReport(PINYIN, InstallReport.State.FAILED, "refused")
        assertEquals(failed, InstallReport.reconciled(failed, 12, 12, official = true))
    }

    @Test
    fun leftOutPartsAreNotRun() {
        val steps = FakeSteps()
        val choices = Choices(settings = false, permissions = false, files = false, excludedPlugins = setOf(ACE, PINYIN))
        val result = runBlocking { CompanionApplyEngine(steps).run(plan(choices)) }
        assertEquals(listOf("install:installer", "ready:installer", "enabled"), steps.calls)
        assertEquals(SectionState.EXCLUDED, result.settings.state)
        assertEquals(SectionState.EXCLUDED, result.permissions.state)
        assertEquals(listOf(Outcome.EXCLUDED, Outcome.EXCLUDED), result.files.map { it.outcome })
        assertEquals(listOf(PluginOutcome.INSTALLED, PluginOutcome.EXCLUDED, PluginOutcome.EXCLUDED), result.plugins.map { it.outcome })
        assertFalse(result.settingsUndoable)
    }

    @Test
    fun filesWithoutThePermissionsPartStillAskForStorage() {
        val steps = FakeSteps()
        runBlocking { CompanionApplyEngine(steps).run(plan(Choices(permissions = false, settings = false, excludedPlugins = setOf(INSTALLER, ACE, PINYIN)))) }
        assertEquals(Triple(emptyList<String>(), false, true), steps.permissionsAsked)
        assertEquals(listOf("permissions", "files:2"), steps.calls)
    }

    @Test
    fun aSecondApplySkipsWhatIsInstalled() {
        val steps = FakeSteps()
        val installed = mapOf(
            INSTALLER to Installed(INSTALLER, 149, "1.2.2", official = true),
            ACE to Installed(ACE, 393, "2.49.0", official = true),
            PINYIN to Installed(PINYIN, 40, "1.4.0", official = true),
        )
        val result = runBlocking { CompanionApplyEngine(steps).run(plan(installed = installed)) }
        assertFalse(steps.calls.any { it.startsWith("install:") || it.startsWith("ready:") })
        assertTrue(result.plugins.all { it.outcome == PluginOutcome.SKIPPED && it.ready == null })
        assertEquals(listOf(true, false, true), result.plugins.map { it.enabled })
    }

    @Test
    fun aMissingPermissionOffersAnotherApply() {
        val steps = FakeSteps()
        val manifest2 = manifest.copy(permissions = CompanionPackManifest.Permissions(listOf("usage_stats")), files = null, settings = null, plugins = emptyList())
        val plan = CompanionPackPlanner.plan(manifest2, device, emptyMap(), InstallCapability(false), null, Choices())
        val result = runBlocking { CompanionApplyEngine(steps).run(plan) }
        assertEquals(listOf("usage_stats"), result.permissions.missing.map { it.id })
        assertEquals(SectionState.NOT_IN_PACK, result.settings.state)
        assertTrue(result.retryable)
    }
}
