package org.autojs.autojs.core.companion

import kotlinx.coroutines.CancellationException
import org.autojs.autojs.core.companion.CompanionApplyResult.Accessibility
import org.autojs.autojs.core.companion.CompanionApplyResult.PluginOutcome
import org.autojs.autojs.core.companion.CompanionApplyResult.SectionState

/**
 * Applies a [CompanionPlan] in the order of ROADMAP T8 (docs/companion/ROADMAP.md P3.6): the permissions (at least the
 * storage access the files need), the installation of the plugins (3-Setup Installer first, T7), the wait until the
 * plugins installed now are found and ready (a timeout only gets recorded), the import of the embedded settings archive
 * (after the plugins, so their enable states and settings find them, D12), then the files (P3.7). The work of each part
 * belongs to [Steps], so the apply wizard (P3c) and the unattended executor (P6.3) share the order, the isolation of
 * failures (a part that fails does not stop the next), the cancellation (once [Steps.isCancelled] turns true, or the
 * user stops the installer, the parts not started yet are [SectionState.CANCELLED]) and the [CompanionApplyResult].
 * Pure JVM (R9); [CancellationException] of the calling coroutine is passed on.
 *
 * zh-CN: 按 ROADMAP T8 的顺序应用 [CompanionPlan] (ROADMAP P3.6): 权限 (至少是文件所需的存储权限), 安装插件 (3-Setup Installer 在先, T7), 等待本次装上的
 * 插件被发现并就绪 (超时只记录), 导入内嵌设置归档 (在插件之后, 启用状态与插件设置才能找到插件, D12), 然后写入文件 (P3.7). 各部分的实际工作由 [Steps]
 * 提供, 因此应用向导 (P3c) 与无人值守执行器 (P6.3) 共用顺序, 失败隔离 (某部分失败不阻止下一部分), 取消 ([Steps.isCancelled] 为真或用户停止安装器之后,
 * 尚未开始的部分为 [SectionState.CANCELLED]) 与 [CompanionApplyResult]. 纯 JVM (R9); 调用方协程的 [CancellationException] 照常向外传递.
 */
class CompanionApplyEngine(private val steps: Steps) {

    /** The parts of an apply, in their order. zh-CN: 应用的各部分, 按顺序. */
    enum class Section { PERMISSIONS, PLUGINS, READY, SETTINGS, FILES }

    enum class Phase { WAITING, RUNNING, DONE, SKIPPED, FAILED, CANCELLED }

    /** The progress of one part: [done] of [total] items when counted. zh-CN: 一个部分的进度: 可计数时为已完成 [done] / 总数 [total]. */
    data class Progress(val section: Section, val phase: Phase, val done: Int = 0, val total: Int = 0)

    /** What the permission step found: each asked id before and after, and the accessibility service. */
    data class PermissionReport(val entries: List<CompanionApplyResult.Permission>, val accessibility: Accessibility)

    /** The result of one installation (in the order of the steps asked for). zh-CN: 一次安装的结果 (与请求的步骤同序). */
    data class InstallReport @JvmOverloads constructor(
        val packageName: String,
        val state: State,
        val detail: String? = null,
        val refused: Boolean = false,
    ) {
        enum class State { INSTALLED, FAILED, CANCELLED }

        companion object {

            /**
             * [report] as the device has it: a cancelled installation whose package is on the device anyway, officially
             * signed and at least at [targetVersion], counts as installed (the stop came while that installation was
             * finishing), so the result page agrees with the device and with what "Apply again" plans (T9). Other reports,
             * and any report when [targetVersion] is unknown, stay as they are.
             * zh-CN: 按设备现状修正 [report]: 已取消的安装若其安装包仍已在设备上 (官方签名且不低于 [targetVersion]), 记为已安装 (停止时该安装
             * 正在收尾), 使结果页与设备以及 "再次应用" 的计划一致 (T9). 其他结果, 以及 [targetVersion] 未知时, 保持不变.
             */
            @JvmStatic
            fun reconciled(report: InstallReport, installedVersion: Long?, targetVersion: Long?, official: Boolean): InstallReport = when {
                report.state != State.CANCELLED -> report
                targetVersion == null || installedVersion == null || !official -> report
                installedVersion >= targetVersion -> InstallReport(report.packageName, State.INSTALLED)
                else -> report
            }
        }
    }

    /** The result of the settings import: [imported] or a failure [detail]; [report] is the import's own report. */
    data class SettingsReport @JvmOverloads constructor(val state: SectionState, val detail: String? = null, val report: Any? = null)

    /**
     * The work behind the parts. Every function runs in the caller's coroutine; throwing (but cancelling) marks the part
     * failed with the message.
     * zh-CN: 各部分的实际工作. 每个函数都在调用方协程中运行; 抛出异常 (取消除外) 时该部分记为失败, 附上消息.
     */
    interface Steps {

        /** True once the user wants the rest stopped. zh-CN: 用户要求停止其余部分后为 true. */
        fun isCancelled(): Boolean

        /**
         * Asks for the permission entries [ids] (the preselection of the pack, empty when none or left out) and, with
         * [accessibilityService], for the accessibility service; with [storage] also for the storage access the files
         * need when it is missing. Returns the state of every id asked before and after.
         * zh-CN: 请求权限条目 [ids] (包内的预选, 无或未选时为空), [accessibilityService] 为真时请求无障碍服务; [storage] 为真且缺少存储权限时一并请求文件所需的
         * 存储权限. 返回每个请求的 id 在请求前后的状态.
         */
        suspend fun permissions(ids: List<String>, accessibilityService: Boolean, storage: Boolean): PermissionReport

        /** Installs [plugins] in their order; one report per plugin in the same order. zh-CN: 按顺序安装, 每个插件一个结果, 同序. */
        suspend fun install(plugins: List<PluginStep>): List<InstallReport>

        /**
         * Waits until the plugins [packageNames] installed now are found (and their settings providers answer when the
         * settings have some for them); returns which were ready before the timeout.
         * zh-CN: 等待本次装上的插件 [packageNames] 被发现 (设置中有其插件设置时还要等到其设置提供方可用); 返回超时前已就绪的插件.
         */
        suspend fun awaitReady(packageNames: List<String>): Set<String>

        /** Imports the embedded settings archive with the choices of the user. zh-CN: 以用户的选择导入内嵌设置归档. */
        suspend fun importSettings(): SettingsReport

        /** Writes the files of the plan ([CompanionFileWriter]). zh-CN: 写入计划中的文件. */
        suspend fun writeFiles(files: List<FileStep>, onFile: (index: Int, count: Int) -> Unit): List<CompanionFileWriter.Result>

        /** Whether each of [packageNames] is enabled now; missing when unknown. zh-CN: 各插件当前是否已启用; 未知时不含该项. */
        suspend fun enabled(packageNames: List<String>): Map<String, Boolean>
    }

    @JvmOverloads
    suspend fun run(plan: CompanionPlan, onProgress: (Progress) -> Unit = {}): CompanionApplyResult {
        var cancelled = false
        fun stop(): Boolean {
            if (!cancelled && steps.isCancelled()) cancelled = true
            return cancelled
        }

        val writesFiles = plan.files.any { it.action != FileAction.EXCLUDED }
        val permissions = permissions(plan, writesFiles, ::stop, onProgress)

        val installs = plan.installs
        val reports: Map<String, InstallReport> = when {
            installs.isEmpty() -> emptyMap<String, InstallReport>().also { onProgress(Progress(Section.PLUGINS, Phase.SKIPPED)) }
            stop() -> installs.associate { it.packageName to InstallReport(it.packageName, InstallReport.State.CANCELLED) }.also { onProgress(Progress(Section.PLUGINS, Phase.CANCELLED)) }
            else -> {
                onProgress(Progress(Section.PLUGINS, Phase.RUNNING, 0, installs.size))
                val list = try {
                    steps.install(installs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    installs.map { InstallReport(it.packageName, InstallReport.State.FAILED, messageOf(e)) }
                }
                val byName = installs.indices.associate { i -> installs[i].packageName to (list.getOrNull(i)?.takeIf { it.packageName == installs[i].packageName } ?: list.firstOrNull { it.packageName == installs[i].packageName } ?: InstallReport(installs[i].packageName, InstallReport.State.FAILED)) }
                // The user stopped the installer: the rest of the apply stops too.
                if (byName.values.any { it.state == InstallReport.State.CANCELLED }) cancelled = true
                val failed = byName.values.any { it.state == InstallReport.State.FAILED }
                onProgress(Progress(Section.PLUGINS, if (cancelled) Phase.CANCELLED else if (failed) Phase.FAILED else Phase.DONE, byName.values.count { it.state == InstallReport.State.INSTALLED }, installs.size))
                byName
            }
        }

        val fresh = installs.filter { reports[it.packageName]?.state == InstallReport.State.INSTALLED }.map { it.packageName }
        val ready: Set<String>? = when {
            fresh.isEmpty() -> null.also { onProgress(Progress(Section.READY, Phase.SKIPPED)) }
            stop() -> null.also { onProgress(Progress(Section.READY, Phase.CANCELLED)) }
            else -> {
                onProgress(Progress(Section.READY, Phase.RUNNING, 0, fresh.size))
                val found = try {
                    steps.awaitReady(fresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptySet()
                }
                onProgress(Progress(Section.READY, Phase.DONE, fresh.count { it in found }, fresh.size))
                found
            }
        }

        val settings = when (plan.settings.action) {
            SettingsStep.Action.NOT_IN_PACK -> CompanionApplyResult.Settings(SectionState.NOT_IN_PACK).also { onProgress(Progress(Section.SETTINGS, Phase.SKIPPED)) }
            SettingsStep.Action.EXCLUDED -> CompanionApplyResult.Settings(SectionState.EXCLUDED).also { onProgress(Progress(Section.SETTINGS, Phase.SKIPPED)) }
            SettingsStep.Action.IMPORT -> if (stop()) {
                onProgress(Progress(Section.SETTINGS, Phase.CANCELLED))
                CompanionApplyResult.Settings(SectionState.CANCELLED)
            } else {
                onProgress(Progress(Section.SETTINGS, Phase.RUNNING))
                val report = try {
                    steps.importSettings()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SettingsReport(SectionState.FAILED, messageOf(e))
                }
                if (report.state == SectionState.CANCELLED) cancelled = true
                onProgress(Progress(Section.SETTINGS, phaseOf(report.state)))
                CompanionApplyResult.Settings(report.state, report.detail, report.report)
            }
        }

        val files: List<CompanionFileWriter.Result> = when {
            plan.files.isEmpty() -> emptyList<CompanionFileWriter.Result>().also { onProgress(Progress(Section.FILES, Phase.SKIPPED)) }
            !writesFiles -> plan.files.map { CompanionFileWriter.Result(it.path, it.sizeBytes, CompanionFileWriter.Outcome.EXCLUDED) }.also { onProgress(Progress(Section.FILES, Phase.SKIPPED)) }
            stop() -> plan.files.map { CompanionFileWriter.Result(it.path, it.sizeBytes, CompanionFileWriter.Outcome.CANCELLED) }.also { onProgress(Progress(Section.FILES, Phase.CANCELLED)) }
            else -> {
                onProgress(Progress(Section.FILES, Phase.RUNNING, 0, plan.files.size))
                val written = try {
                    steps.writeFiles(plan.files) { index, count -> onProgress(Progress(Section.FILES, Phase.RUNNING, index, count)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    plan.files.map { CompanionFileWriter.Result(it.path, it.sizeBytes, CompanionFileWriter.Outcome.FAILED, CompanionFileWriter.Failure.WRITE, messageOf(e)) }
                }
                if (written.any { it.outcome == CompanionFileWriter.Outcome.CANCELLED }) cancelled = true
                val failed = written.any { it.outcome == CompanionFileWriter.Outcome.FAILED }
                onProgress(Progress(Section.FILES, if (cancelled) Phase.CANCELLED else if (failed) Phase.FAILED else Phase.DONE, written.count { it.outcome.done }, written.size))
                written
            }
        }

        val plugins = plan.plugins.map { step ->
            val report = reports[step.packageName]
            val outcome = when (step.action) {
                PluginAction.INSTALL, PluginAction.DOWNLOAD -> when (report?.state) {
                    InstallReport.State.INSTALLED -> if (step.isUpdate) PluginOutcome.UPDATED else PluginOutcome.INSTALLED
                    InstallReport.State.FAILED -> PluginOutcome.FAILED
                    InstallReport.State.CANCELLED, null -> PluginOutcome.CANCELLED
                }
                PluginAction.SKIP -> PluginOutcome.SKIPPED
                PluginAction.NOT_APPLICABLE -> PluginOutcome.NOT_APPLICABLE
                PluginAction.UNAVAILABLE -> PluginOutcome.UNAVAILABLE
                PluginAction.REJECTED -> PluginOutcome.REJECTED
                PluginAction.EXCLUDED -> PluginOutcome.EXCLUDED
            }
            Triple(step, outcome, report)
        }
        val present = plugins.filter { (step, outcome, _) -> outcome.installedNow || outcome == PluginOutcome.SKIPPED || (step.installedVersionCode != null && outcome != PluginOutcome.REJECTED) }
            .map { it.first.packageName }
        val enabled = if (present.isEmpty()) emptyMap() else try {
            steps.enabled(present)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        return CompanionApplyResult(
            plugins = plugins.map { (step, outcome, report) ->
                CompanionApplyResult.Plugin(
                    step = step,
                    outcome = outcome,
                    detail = report?.detail?.takeIf { outcome == PluginOutcome.FAILED },
                    // Unknown (null) when the wait was skipped because of a stop, so no timeout is reported.
                    // zh-CN: 因停止而未等待时为未知 (null), 不报超时.
                    ready = if (outcome.installedNow && ready != null) step.packageName in ready else null,
                    enabled = enabled[step.packageName],
                    refused = report?.refused == true,
                )
            },
            permissions = permissions,
            settings = settings,
            files = files,
            cancelled = cancelled,
        )
    }

    private suspend fun permissions(plan: CompanionPlan, writesFiles: Boolean, stop: () -> Boolean, onProgress: (Progress) -> Unit): CompanionApplyResult.Permissions {
        val step = plan.permissions
        val ids = if (step.included) step.preselect else emptyList()
        val accessibility = step.included && step.accessibilityService
        val unsupported = if (step.included) step.unsupported else emptyList()
        if (ids.isEmpty() && !accessibility && !writesFiles) {
            onProgress(Progress(Section.PERMISSIONS, Phase.SKIPPED))
            return CompanionApplyResult.Permissions(if (step.included) SectionState.SKIPPED else SectionState.EXCLUDED, unsupported = unsupported)
        }
        if (stop()) {
            onProgress(Progress(Section.PERMISSIONS, Phase.CANCELLED))
            return CompanionApplyResult.Permissions(SectionState.CANCELLED, unsupported = unsupported)
        }
        onProgress(Progress(Section.PERMISSIONS, Phase.RUNNING))
        return try {
            val report = steps.permissions(ids, accessibility, writesFiles)
            val missing = report.entries.count { !it.after }
            onProgress(Progress(Section.PERMISSIONS, if (missing > 0) Phase.FAILED else Phase.DONE, report.entries.size - missing, report.entries.size))
            val state = if (!step.included && report.entries.isEmpty()) SectionState.EXCLUDED else SectionState.DONE
            CompanionApplyResult.Permissions(state, report.entries, unsupported, report.accessibility)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onProgress(Progress(Section.PERMISSIONS, Phase.FAILED))
            CompanionApplyResult.Permissions(SectionState.FAILED, unsupported = unsupported, detail = messageOf(e))
        }
    }

    private fun phaseOf(state: SectionState): Phase = when (state) {
        SectionState.DONE -> Phase.DONE
        SectionState.SKIPPED, SectionState.NOT_IN_PACK, SectionState.EXCLUDED -> Phase.SKIPPED
        SectionState.FAILED -> Phase.FAILED
        SectionState.CANCELLED -> Phase.CANCELLED
    }

    private fun messageOf(e: Exception): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
}
