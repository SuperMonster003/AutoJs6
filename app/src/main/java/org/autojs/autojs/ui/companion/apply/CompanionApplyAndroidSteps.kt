package org.autojs.autojs.ui.companion.apply

import android.app.Application
import android.net.Uri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.companion.CompanionApplyEngine
import org.autojs.autojs.core.companion.CompanionApplyEngine.InstallReport
import org.autojs.autojs.core.companion.CompanionApplyEngine.SettingsReport
import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionFileWriter
import org.autojs.autojs.core.companion.CompanionPackException
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPackReader
import org.autojs.autojs.core.companion.FileAction
import org.autojs.autojs.core.companion.FileStep
import org.autojs.autojs.core.companion.PluginAction
import org.autojs.autojs.core.companion.PluginStep
import org.autojs.autojs.core.plugin.center.InstalledPluginRepository
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginNativeAlignmentPolicy
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallResult
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallSource
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallTarget
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardInstaller
import org.autojs.autojs.core.plugin.installer.PackageChangeObserver
import org.autojs.autojs.core.plugin.nativealign.NativePageSize
import org.autojs.autojs.core.pref.SettingsRegistry
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.storage.history.TrashRepository
import org.autojs.autojs.ui.settings.transfer.DeploymentConfirmStep
import org.autojs.autojs.ui.settings.transfer.SettingsImporter
import org.autojs.autojs.ui.settings.transfer.SettingsOperations
import org.autojs.autojs.ui.settings.transfer.SettingsWizard
import org.autojs.autojs.ui.settings.transfer.SettingsWizardHost
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import org.autojs.autojs.ui.settings.transfer.SettingsWizardStep
import org.autojs.autojs.ui.wizard.permission.PermissionWizardDialog
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.ui.wizard.permission.PermissionWizardStates
import org.autojs.autojs.util.DialogUtils
import org.autojs.autojs6.R
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * The page the steps of an apply show their dialogs on (the permission wizard, the batch installer, the deployment
 * items): the activity of "Apply companion pack" while it exists. [onPage] runs a block on it and, when the page is
 * destroyed for a recreation before the block ends, runs the block again on the new page, so a rotation does not lose a
 * question of the apply.
 *
 * zh-CN: 应用步骤显示对话框所在的页面 (权限向导, 批量安装器, 部署项): "应用伴生包" 的活动 (存在时). [onPage] 在其上运行代码块; 代码块结束前页面因重建而销毁时,
 * 在新页面上重新运行, 因此旋转屏幕不会丢失应用过程中的询问.
 */
internal class CompanionApplyPages {

    private val current = MutableStateFlow<FragmentActivity?>(null)

    fun attach(activity: FragmentActivity) {
        current.value = activity
    }

    fun detach(activity: FragmentActivity) {
        if (current.value === activity) current.value = null
    }

    suspend fun await(): FragmentActivity = current.first { it != null && !it.isFinishing && !it.isDestroyed }!!

    private class Done<T>(val value: T)

    suspend fun <T> onPage(block: suspend (FragmentActivity) -> T): T {
        while (true) {
            val activity = await()
            val done: Done<T>? = withContext(Dispatchers.Main.immediate) {
                coroutineScope {
                    val destroyed = CompletableDeferred<Unit>()
                    val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) destroyed.complete(Unit) }
                    activity.lifecycle.addObserver(observer)
                    try {
                        val work = async { block(activity) }
                        select<Done<T>?> {
                            work.onAwait { Done(it) }
                            destroyed.onAwait { null }
                        }.also { if (it == null) work.cancel() }
                    } finally {
                        activity.lifecycle.removeObserver(observer)
                    }
                }
            }
            if (done != null) return done.value
        }
    }
}

/**
 * The steps of [CompanionApplyEngine] on the device (docs/companion/ROADMAP.md P3.6, P3.7, T8): the permission wizard
 * with the preselection of the pack (P3.4) and the accessibility service, the batch installer with the packages of the
 * pack and downloads from the index (P3.5, T6, T7), the wait for the new plugins, the settings import with the choices
 * of the category step ([SettingsImporter], its deployment items confirmed first, [DeploymentConfirmStep]) and the files
 * ([CompanionFileWriter] with the trash of AutoJs6). The unattended executor (P6.3) implements the same interface
 * without pages.
 *
 * zh-CN: [CompanionApplyEngine] 在设备上的各步骤 (ROADMAP P3.6, P3.7, T8): 带伴生包预选的权限向导 (P3.4) 与无障碍服务, 以包内安装包与索引下载为来源的批量安装器
 * (P3.5, T6, T7), 等待新插件, 以分类步骤的选择导入设置 ([SettingsImporter], 先确认部署项 [DeploymentConfirmStep]), 以及文件 ([CompanionFileWriter], 使用
 * AutoJs6 的回收站). 无人值守执行器 (P6.3) 以不带页面的方式实现同一接口.
 */
internal class CompanionApplyAndroidSteps(
    private val app: Application,
    private val pages: CompanionApplyPages,
    private val source: CompanionPackSource,
    private val manifest: CompanionPackManifest,
    private val facts: CompanionApplyFacts,
    private val choices: CompanionApplyChoices,
    private val settings: SettingsWizardState?,
) : CompanionApplyEngine.Steps {

    private val cancelled = AtomicBoolean(false)

    private val operationFlow = MutableStateFlow<String?>(null)

    /** The id of the settings operation running now, whose deployment items the run page shows. zh-CN: 运行中的设置操作 id, 运行页据此显示部署项. */
    val operation: StateFlow<String?> = operationFlow

    fun cancel() = cancelled.set(true)

    override fun isCancelled(): Boolean = cancelled.get()

    private fun reader(): CompanionPackReader = source.reader(app)

    /* Permissions (P3.4, D14). zh-CN: 权限. */

    override suspend fun permissions(ids: List<String>, accessibilityService: Boolean, storage: Boolean): CompanionApplyEngine.PermissionReport {
        val asked = ids.toMutableList()
        val storageGranted = withContext(Dispatchers.IO) { AllFilesAccessPermission(app).has() }
        if (storage && !storageGranted && ALL_FILES_ACCESS !in asked && entryOf(ALL_FILES_ACCESS)?.let { PermissionWizardStates.isVisible(app, it) } == true) {
            asked += ALL_FILES_ACCESS
        }
        val before = withContext(Dispatchers.IO) { granted(asked) }
        if (asked.any { before[it] != true }) {
            pages.onPage { activity ->
                suspendCancellableCoroutine { continuation ->
                    PermissionWizardDialog.show(activity, true, asked, activity.getString(R.string.companion_pack_apply_permissions_label)) {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }
            }
        }
        val after = withContext(Dispatchers.IO) { granted(asked) }
        val accessibility = when {
            !accessibilityService -> CompanionApplyResult.Accessibility.NOT_WANTED
            facts.accessibilityOn || withContext(Dispatchers.IO) { runCatching { AccessibilityTool(app).hasService() }.getOrDefault(false) } -> CompanionApplyResult.Accessibility.ALREADY_ON
            withContext(Dispatchers.Main) { runCatching { AccessibilityTool(app).startService(false) }.getOrDefault(false) } -> CompanionApplyResult.Accessibility.TURNED_ON
            else -> CompanionApplyResult.Accessibility.NEEDS_USER
        }
        return CompanionApplyEngine.PermissionReport(asked.map { CompanionApplyResult.Permission(it, before[it] == true, after[it] == true) }, accessibility)
    }

    private fun entryOf(id: String): PermissionWizardEntry? = PermissionWizardEntry.entries.firstOrNull { it.id == id }

    private fun granted(ids: List<String>): Map<String, Boolean> =
        ids.associateWith { id -> entryOf(id)?.let { PermissionWizardStates.isGranted(app, it) } ?: false }

    /* Installation (P3.5, T6, T7, D4). zh-CN: 安装. */

    override suspend fun install(plugins: List<PluginStep>): List<InstallReport> {
        val mutex = Mutex()
        var session: CompanionPackReader.Session? = null
        try {
            val prepared = plugins.map { step -> step to target(step) { entry, request -> mutex.withLock { extract(session ?: reader().session().also { session = it }, entry, request) } } }
            val targets = prepared.mapNotNull { it.second }
            val results: List<PluginInstallResult> = if (targets.isEmpty()) emptyList() else {
                val activity = pages.await()
                PluginInstallWizardInstaller.install(activity, targets, showLauncherIcons = true, showSummary = false)
            }
            val byName = results.associateBy { it.target.packageName }
            val reports = prepared.map { (step, target) ->
                val result = byName[step.packageName]
                when {
                    target == null -> InstallReport(step.packageName, InstallReport.State.FAILED, app.getString(R.string.companion_pack_apply_failure_no_release))
                    result == null -> InstallReport(step.packageName, InstallReport.State.CANCELLED)
                    result.state == PluginInstallResult.State.INSTALLED -> InstallReport(step.packageName, InstallReport.State.INSTALLED)
                    result.state == PluginInstallResult.State.CANCELLED -> InstallReport(step.packageName, InstallReport.State.CANCELLED)
                    else -> InstallReport(step.packageName, InstallReport.State.FAILED, result.detail, refused = result.problem != null)
                }
            }
            // "Cancel remaining" while an installation is finishing cancels the wait for it, not the installation.
            // zh-CN: 安装收尾时按 "取消其余" 取消的是对它的等待, 而不是安装本身.
            return withContext(Dispatchers.IO) {
                reports.zip(prepared) { report, (_, target) ->
                    if (report.state != InstallReport.State.CANCELLED) report
                    else CompanionApplyFacts.installedOf(app, report.packageName).let { InstallReport.reconciled(report, it?.versionCode, target?.versionCode, it?.official == true) }
                }
            }
        } finally {
            withContext(Dispatchers.IO) { mutex.withLock { session?.close() } }
        }
    }

    /** The target of [step]: the package of the pack, or the release of the index; null when the index lost it. */
    private fun target(step: PluginStep, provide: suspend (String, PluginInstallSource.LocalRequest) -> File): PluginInstallTarget? {
        val target = step.target ?: return null
        return when (step.action) {
            PluginAction.INSTALL -> {
                val entry = target.entry ?: return null
                PluginInstallTarget(
                    packageName = step.packageName,
                    title = step.title,
                    source = PluginInstallSource.Local(target.sha256) { request -> provide(entry, request) },
                    sizeBytes = target.sizeBytes,
                    versionCode = target.versionCode,
                    requireOfficialSigner = true,
                    updatesInstalled = true,
                )
            }
            PluginAction.DOWNLOAD -> {
                val release = facts.index.releaseOf(step) ?: return null
                val entry = facts.index.entries[step.packageName]
                val alignment = release.nativePageAlignment ?: entry?.nativePageAlignment
                PluginInstallTarget(
                    packageName = step.packageName,
                    title = step.title,
                    source = PluginInstallSource.Download(release.apkUrl.orEmpty(), release.apkSha256),
                    sizeBytes = release.apkSizeBytes,
                    versionCode = release.versionCode,
                    declaredSignerSha256 = release.apkSignerSha256.toSet(),
                    requireOfficialSigner = true,
                    updatesInstalled = true,
                    isPossiblyIncompatible = PluginNativeAlignmentPolicy.needsWarning(alignment, NativePageSize.current()),
                )
            }
            else -> null
        }
    }

    /** Streams [entry] to the target of [request]; a failure becomes a readable message for the summary. */
    private suspend fun extract(session: CompanionPackReader.Session, entry: String, request: PluginInstallSource.LocalRequest): File = withContext(Dispatchers.IO) {
        try {
            session.extract(entry, request.target, object : CompanionPackProgress {
                override fun isCancelled(): Boolean = request.isCancelled()

                override fun onProgress(done: Long, total: Long) = request.onProgress(done, total)
            })
        } catch (e: CompanionPackException) {
            throw IOException(app.getString(CompanionPackApplyActivity.reasonRes(CompanionPackFailure.of(e).kind)), e)
        }
        request.target
    }

    /* Readiness (T8). zh-CN: 就绪. */

    override suspend fun awaitReady(packageNames: List<String>): Set<String> = withContext(Dispatchers.IO) {
        val withSettings = settings?.selectedPlugins.orEmpty().toSet()
        val ready = HashSet<String>()
        val deadline = System.currentTimeMillis() + READY_TIMEOUT_MILLIS
        while (true) {
            packageNames.filter { it !in ready }.forEach { name ->
                val installed = PackageChangeObserver.isPackageInstalled(app, name) &&
                    runCatching { PluginTrustManager.resolveTrustInfo(app, name).isOfficial }.getOrDefault(false)
                val provider = name !in withSettings || runCatching { SettingsRegistry.pluginSettingsProvider(name) != null }.getOrDefault(false)
                if (installed && provider) ready += name
            }
            if (ready.size == packageNames.size || isCancelled() || System.currentTimeMillis() > deadline) break
            delay(READY_POLL_MILLIS)
        }
        ready
    }

    /* Settings (T4, T8, D12). zh-CN: 设置. */

    override suspend fun importSettings(): SettingsReport {
        val base = settings ?: return SettingsReport(CompanionApplyResult.SectionState.FAILED, app.getString(R.string.companion_pack_apply_failure_no_settings))
        if (base.archive == null || !File(base.archive).isFile) return SettingsReport(CompanionApplyResult.SectionState.FAILED, app.getString(R.string.companion_pack_apply_failure_no_settings))
        var state = base.copy(kind = SettingsWizardState.Kind.IMPORT, step = SettingsWizardState.Step.CONFIRM_DEPLOYMENTS, deploy = null, operation = null, outcome = null)
        val pending = withContext(Dispatchers.IO) { SettingsImporter.pendingDeployments(app, state) }
        state = if (pending.isEmpty()) state.copy(deploy = emptyList()) else {
            pages.onPage { activity -> confirmDeployments(activity, state) } ?: return SettingsReport(CompanionApplyResult.SectionState.CANCELLED)
        }
        val id = SettingsOperations.newId()
        state = state.copy(step = SettingsWizardState.Step.APPLY, operation = id)
        operationFlow.value = id
        return try {
            val outcome = withContext(Dispatchers.Main) { SettingsImporter.importArchive(app, state) }
            SettingsReport(CompanionApplyResult.SectionState.DONE, report = outcome)
        } finally {
            operationFlow.value = null
            withContext(Dispatchers.Main) { SettingsOperations.forget(id) }
        }
    }

    /** The deployment step of the settings import, nested (T18); null when the user cancels. */
    private suspend fun confirmDeployments(activity: FragmentActivity, state: SettingsWizardState): SettingsWizardState? {
        var current = state
        val proxy = object : SettingsWizardHost {
            override val hostActivity: FragmentActivity get() = activity
            override var wizardState: SettingsWizardState?
                get() = current
                set(value) {
                    if (value != null) current = value
                }

            override fun requestDocument(fileName: String) = throw UnsupportedOperationException()
            override fun requestOpenDocument() = throw UnsupportedOperationException()
            override suspend fun awaitDocument(): Uri? = null
        }
        val wizard = object : SettingsWizard(proxy) {
            override val titleRes: Int = R.string.companion_pack_apply_title
            override val steps: List<SettingsWizardStep> = listOf(DeploymentConfirmStep(), Edge)
        }
        val next = wizard.steps.first().run(wizard, state) ?: return null
        return when (next.step) {
            Edge.id -> next
            SettingsWizardState.Step.FAILED -> throw IOException(next.failureDetail ?: next.failure?.name ?: "Failed")
            else -> null
        }
    }

    /** Marks the way out of the nested deployment step; never shown. */
    private object Edge : SettingsWizardStep(SettingsWizardState.Step.DONE) {
        override suspend fun run(wizard: SettingsWizard, state: SettingsWizardState): SettingsWizardState? = null
    }

    /* Files (P3.7, R6, D13). zh-CN: 文件. */

    override suspend fun writeFiles(files: List<FileStep>, onFile: (Int, Int) -> Unit): List<CompanionFileWriter.Result> = withContext(Dispatchers.IO) {
        val wanted = files.filter { it.action != FileAction.EXCLUDED }.map { it.path }.toSet()
        val entries = manifest.files?.entries.orEmpty().filter { it.path in wanted }
        if (!AllFilesAccessPermission(app).has()) {
            return@withContext entries.map {
                CompanionFileWriter.Result(it.path, it.sizeBytes, CompanionFileWriter.Outcome.FAILED, CompanionFileWriter.Failure.ACCESS, app.getString(R.string.companion_pack_apply_failure_no_storage))
            }
        }
        val trash = CompanionFileWriter.Trash { file ->
            val repository = TrashRepository(app)
            repository.moveToTrashWithProgress(file.path, null, null, DialogUtils.OperationController(), null, repository.newTrashId()).trashId
        }
        reader().session().use { session ->
            CompanionFileWriter(facts.workingDirectory, trash).write(
                entries,
                choices.filePolicy,
                { entry, target ->
                    session.extract(entry, target, object : CompanionPackProgress {
                        override fun isCancelled(): Boolean = this@CompanionApplyAndroidSteps.isCancelled()
                    })
                },
                ::isCancelled,
                onFile,
            )
        }
    }

    /* Enable states (D12). zh-CN: 启用状态. */

    override suspend fun enabled(packageNames: List<String>): Map<String, Boolean> = withContext(Dispatchers.IO) {
        val engines = runCatching { InstalledPluginRepository().discoverInstalledSnapshot(app) }.getOrDefault(emptyList()).associate { it.packageName to it.engine }
        packageNames.filter { PackageChangeObserver.isPackageInstalled(app, it) }.associateWith { name ->
            PluginEnableStore.isEnabled(app, name, PluginDefaultEnabledPolicy.isEnabledByDefault(app, engines[name], name))
        }
    }

    companion object {

        const val ALL_FILES_ACCESS = "all_files_access"

        /** How long the apply waits for new plugins before it goes on (T8). zh-CN: 应用等待新插件的时长 (T8). */
        const val READY_TIMEOUT_MILLIS = 30_000L

        private const val READY_POLL_MILLIS = 500L
    }
}
