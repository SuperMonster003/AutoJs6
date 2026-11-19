package org.autojs.autojs.core.companion.unattended

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.companion.CompanionApplyEngine
import org.autojs.autojs.core.companion.CompanionApplyEngine.InstallReport
import org.autojs.autojs.core.companion.CompanionApplyEngine.SettingsReport
import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionFileWriter
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPackReader
import org.autojs.autojs.core.companion.FileAction
import org.autojs.autojs.core.companion.FileStep
import org.autojs.autojs.core.companion.PluginStep
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedReport.PasswordUse
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedReport.SettingsDetails
import org.autojs.autojs.core.plugin.center.InstalledPluginRepository
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.installer.PackageChangeObserver
import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.plugin.PluginSettingsDiscovery
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.storage.history.TrashRepository
import org.autojs.autojs.ui.settings.transfer.SettingsCategoryChoices
import org.autojs.autojs.ui.settings.transfer.SettingsImporter
import org.autojs.autojs.ui.settings.transfer.SettingsPluginSelection
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.ui.wizard.permission.PermissionWizardStates
import org.autojs.autojs.util.DialogUtils
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The steps of [CompanionApplyEngine] without pages (docs/companion/ROADMAP.md P6.3, T14, T33, D12): the permissions
 * are granted by adb beforehand (T17), so this step only reads them and turns the accessibility service on when it can;
 * the plugins are installed by adb beforehand (T16), so a plugin the plan would install is reported, not installed
 * (T33); the settings import waits until the plugins of the archive that are on the device are found, selects as the
 * import wizard does (plus the sealed parts the password of the apply opens, T15), runs the deployment items that need
 * no page (T14) and imports with the internal backup ("Undo last import" stays available, T10); the files are written
 * with the trash of AutoJs6 (D13, R6). Nothing here shows a page or logs a value (R4).
 *
 * zh-CN: 不带页面的 [CompanionApplyEngine] 各步骤 (ROADMAP P6.3, T14, T33, D12): 权限由 adb 事先授予 (T17), 本步骤只读取其状态, 能开启时开启无障碍服务;
 * 插件由 adb 事先安装 (T16), 计划要安装的插件只报告不安装 (T33); 设置导入先等待设备上已有的归档插件被发现, 按导入向导的方式勾选 (另加本次应用的口令打开的
 * 加密部分, T15), 运行不需要页面的部署项 (T14), 并带内部备份导入 (仍可 "撤销上次导入", T10); 文件经 AutoJs6 的回收站写入 (D13, R6). 这里不显示页面,
 * 也不记录任何值 (R4).
 */
internal class CompanionUnattendedSteps(
    private val app: Application,
    private val pack: File,
    private val manifest: CompanionPackManifest,
    private val workingDirectory: File,
    private val filePolicy: FilePolicy,
    private val settings: Settings?,
    private val cancelled: AtomicBoolean,
) : CompanionApplyEngine.Steps {

    /**
     * The settings part of the apply: the [archive] copied out of the pack, the [fileName] shown for it, the requested
     * [categories] (null: the import's selection), the [passwordToken] of `SettingsPasswords` with the [password] use
     * the preflight found, and the requested [plugins] (null: the import's selection; empty: no plugin settings, Q38 B).
     * zh-CN: 应用的设置部分: 从伴生包复制出的归档 [archive], 显示用的 [fileName], 请求的分类 [categories] (null: 导入的默认勾选),
     * `SettingsPasswords` 中的口令令牌 [passwordToken] 与预检得出的口令使用情况 [password], 以及请求的插件 [plugins] (null: 导入的默认勾选;
     * 空列表: 不导入插件设置, Q38 B).
     */
    data class Settings @JvmOverloads constructor(
        val archive: File,
        val fileName: String,
        val categories: List<String>?,
        val passwordToken: String?,
        val password: PasswordUse,
        val plugins: List<String>? = null,
    )

    /** The plugins the plan wanted installed (T33). zh-CN: 计划要安装的插件 (T33). */
    val notInstalled: MutableSet<String> = linkedSetOf()

    /** What the settings import chose, once it ran. zh-CN: 设置导入运行后的选择. */
    @Volatile
    var settingsDetails: SettingsDetails? = null
        private set

    fun cancel() = cancelled.set(true)

    override fun isCancelled(): Boolean = cancelled.get()

    /* Permissions: granted by adb (T17); read, and the accessibility service turned on when possible. */

    override suspend fun permissions(ids: List<String>, accessibilityService: Boolean, storage: Boolean): CompanionApplyEngine.PermissionReport {
        val asked = ids.toMutableList()
        val storageGranted = withContext(Dispatchers.IO) { AllFilesAccessPermission(app).has() }
        if (storage && !storageGranted && ALL_FILES_ACCESS !in asked) asked += ALL_FILES_ACCESS
        val states = withContext(Dispatchers.IO) {
            asked.associateWith { id -> PermissionWizardEntry.entries.firstOrNull { it.id == id }?.let { PermissionWizardStates.isGranted(app, it) } ?: false }
        }
        val accessibility = when {
            !accessibilityService -> CompanionApplyResult.Accessibility.NOT_WANTED
            withContext(Dispatchers.IO) { runCatching { AccessibilityTool(app).hasService() }.getOrDefault(false) } -> CompanionApplyResult.Accessibility.ALREADY_ON
            withContext(Dispatchers.Main) { runCatching { AccessibilityTool(app).startService(false) }.getOrDefault(false) } -> CompanionApplyResult.Accessibility.TURNED_ON
            else -> CompanionApplyResult.Accessibility.NEEDS_USER
        }
        return CompanionApplyEngine.PermissionReport(asked.map { CompanionApplyResult.Permission(it, states[it] == true, states[it] == true) }, accessibility)
    }

    /* Installation: left to adb (T16, T33). */

    override suspend fun install(plugins: List<PluginStep>): List<InstallReport> {
        notInstalled += plugins.map { it.packageName }
        return plugins.map { InstallReport(it.packageName, InstallReport.State.FAILED, CompanionUnattendedReport.NOT_INSTALLED) }
    }

    override suspend fun awaitReady(packageNames: List<String>): Set<String> = emptySet()

    /* Settings (T4, T8, T14, T15, D12). */

    override suspend fun importSettings(): SettingsReport {
        val settings = settings ?: return SettingsReport(CompanionApplyResult.SectionState.FAILED, "NO_SETTINGS")
        var state = SettingsWizardState(
            SettingsWizardState.Kind.IMPORT, SettingsWizardState.Step.PICK_CATEGORIES,
            archive = settings.archive.path, fileName = settings.fileName, password = settings.passwordToken,
        )
        val archivePlugins = withContext(Dispatchers.IO) { SettingsImporter.inspect(app, state).manifest.plugins.map { it.id }.distinct() }
        awaitPlugins(archivePlugins)
        if (isCancelled()) return SettingsReport(CompanionApplyResult.SectionState.CANCELLED)
        val selection = withContext(Dispatchers.IO) { select(state, settings) }
        state = state.copy(selected = selection.categories, plugins = selection.plugins, sealedPlugins = selection.sealedPlugins)
        // T14: the items that need no page run (a failure is only recorded); installing or enabling a plugin is left
        // out and counts as DECLINED. zh-CN: 不需要页面的部署项照常运行 (失败只记录); 安装或启用插件不运行, 计为 DECLINED.
        val pending = withContext(Dispatchers.IO) { SettingsImporter.pendingDeployments(app, state) }
        val deploy = pending.filter { !it.pending.blocked && it.pending.deployment.kind in AUTOMATIC_DEPLOYMENTS }.map { it.pending.key }
        state = state.copy(step = SettingsWizardState.Step.APPLY, deploy = deploy)
        val outcome = withContext(Dispatchers.Main) { SettingsImporter.importArchive(app, state) }
        val undo = withContext(Dispatchers.IO) { runCatching { SettingsImporter.lastOperation(app) != null }.getOrDefault(false) }
        settingsDetails = selection.details.copy(outcome = outcome, undoAvailable = undo)
        return SettingsReport(CompanionApplyResult.SectionState.DONE, report = outcome)
    }

    private class Selection(val categories: List<String>, val plugins: List<String>, val sealedPlugins: List<String>, val details: SettingsDetails)

    /**
     * The selection of the import wizard (T15): its default categories and plugins, or the requested categories and
     * plugins that can be ticked (Q38 B); with a password that opened sealed parts and no request, the sealed
     * categories and plugins it opened as well.
     * zh-CN: 导入向导的勾选 (T15): 其默认的分类与插件, 或请求中可勾选的分类与插件 (Q38 B); 口令打开了加密部分且没有请求时, 一并勾选它打开的
     * 加密分类与插件.
     */
    private fun select(state: SettingsWizardState, settings: Settings): Selection {
        val inspection = SettingsImporter.inspect(app, state)
        val choices = inspection.choices
        val selectable = SettingsCategoryChoices.selectable(choices).map { it.id }.toSet()
        // A password file asks for the sealed parts: those it opens, and those the key of this device opens (a pack
        // made on this device); without one, the default ticks of the import wizard, which leave them out (T34).
        // zh-CN: 给了口令文件即表示要导入加密部分: 口令能打开的, 以及本设备密钥能打开的 (本机导出的包); 没给时按导入向导的默认勾选, 不含它们 (T34).
        val withPassword = settings.password != PasswordUse.NONE
        val sealed = choices.filter { it.isSelectable && it.category.sensitive }.map { it.category.id }
        val requested = settings.categories
        val categories = when (requested) {
            null -> (SettingsCategoryChoices.importSelection(choices) + if (withPassword) sealed else emptyList()).distinct()
            else -> requested.filter { it in selectable }
        }.let { ids -> choices.map { it.category.id }.filter { it in ids } }
        val ignored = requested.orEmpty().filter { it !in selectable }
        val pluginChoices = SettingsImporter.pluginChoices(app, state)
        val pluginSelection = CompanionUnattendedSelection.plugins(settings.plugins, pluginChoices, withPassword)
        val plugins = pluginSelection.selected
        val details = SettingsDetails(
            categories = categories,
            plugins = plugins,
            locked = inspection.locked,
            lockedPlugins = inspection.lockedPlugins,
            ignored = ignored,
            // In the archive, could be imported, not chosen (not ticked by default, or not in `categories`).
            // zh-CN: 归档中有, 可以导入, 但未选 (不在默认勾选中, 或不在 `categories` 中).
            leftOut = choices.filter { it.isSelectable && it.category.id !in categories }.map { it.category.id },
            leftOutPlugins = pluginChoices.filter { it.isSelectable && it.packageName !in plugins }.map { it.packageName },
            password = settings.password,
            ignoredPlugins = pluginSelection.ignored,
        )
        return Selection(categories, plugins, SettingsPluginSelection.sensitive(plugins, pluginChoices), details)
    }

    /**
     * Waits until each plugin of [packageNames] that is installed, officially signed and not switched off answers as a
     * settings provider (adb installed it just now, T8); [READY_TIMEOUT_MILLIS] at most, then the import goes on.
     * zh-CN: 等待 [packageNames] 中已安装, 官方签名且未关闭的插件作为设置提供方可用 (adb 刚安装它们, T8); 至多 [READY_TIMEOUT_MILLIS], 之后照常导入.
     */
    private suspend fun awaitPlugins(packageNames: List<String>) = withContext(Dispatchers.IO) {
        if (packageNames.isEmpty()) return@withContext
        val discovery = PluginSettingsDiscovery.of(app)
        val deadline = System.currentTimeMillis() + READY_TIMEOUT_MILLIS
        val waiting = packageNames.filter { name ->
            PackageChangeObserver.isPackageInstalled(app, name) && runCatching { PluginTrustManager.resolveTrustInfo(app, name).isOfficial }.getOrDefault(false)
        }.toMutableSet()
        while (waiting.isNotEmpty() && !isCancelled() && System.currentTimeMillis() < deadline) {
            waiting.removeAll { name ->
                when (runCatching { discovery.status(name) }.getOrNull()) {
                    PluginSettingsDiscovery.Status.AVAILABLE -> true
                    // Switched off by the user or the system, or not a settings provider: nothing to wait for.
                    PluginSettingsDiscovery.Status.PLUGIN_DISABLED, PluginSettingsDiscovery.Status.APPLICATION_DISABLED,
                    PluginSettingsDiscovery.Status.UNSUPPORTED, PluginSettingsDiscovery.Status.NOT_ADMITTED -> true
                    else -> false
                }
            }
            if (waiting.isNotEmpty()) delay(READY_POLL_MILLIS)
        }
    }

    /* Files (P3.7, R6, D13). */

    override suspend fun writeFiles(files: List<FileStep>, onFile: (Int, Int) -> Unit): List<CompanionFileWriter.Result> = withContext(Dispatchers.IO) {
        val wanted = files.filter { it.action != FileAction.EXCLUDED }.map { it.path }.toSet()
        val entries = manifest.files?.entries.orEmpty().filter { it.path in wanted }
        if (!AllFilesAccessPermission(app).has()) {
            return@withContext entries.map { CompanionFileWriter.Result(it.path, it.sizeBytes, CompanionFileWriter.Outcome.FAILED, CompanionFileWriter.Failure.ACCESS) }
        }
        val trash = CompanionFileWriter.Trash { file ->
            val repository = TrashRepository(app)
            repository.moveToTrashWithProgress(file.path, null, null, DialogUtils.OperationController(), null, repository.newTrashId()).trashId
        }
        CompanionPackReader({ pack.inputStream() }).session().use { session ->
            CompanionFileWriter(workingDirectory, trash).write(
                entries,
                filePolicy,
                { entry, target ->
                    session.extract(entry, target, object : CompanionPackProgress {
                        override fun isCancelled(): Boolean = this@CompanionUnattendedSteps.isCancelled()
                    })
                },
                ::isCancelled,
                onFile,
            )
        }
    }

    /* Enable states (D12): as the archive set them. */

    override suspend fun enabled(packageNames: List<String>): Map<String, Boolean> = withContext(Dispatchers.IO) {
        val engines = runCatching { InstalledPluginRepository().discoverInstalledSnapshot(app) }.getOrDefault(emptyList()).associate { it.packageName to it.engine }
        packageNames.filter { PackageChangeObserver.isPackageInstalled(app, it) }.associateWith { name ->
            PluginEnableStore.isEnabled(app, name, PluginDefaultEnabledPolicy.isEnabledByDefault(app, engines[name], name))
        }
    }

    companion object {

        const val ALL_FILES_ACCESS = "all_files_access"

        /** The deployment items an unattended import runs (T14). zh-CN: 无人值守导入运行的部署项 (T14). */
        @JvmField
        val AUTOMATIC_DEPLOYMENTS: Set<DeploymentKind> = setOf(DeploymentKind.CREATE_DIRECTORY, DeploymentKind.DOWNLOAD_EDITOR_FONT)

        /** How long the import waits for the plugins adb installed (T8). zh-CN: 导入等待 adb 安装的插件的时长 (T8). */
        const val READY_TIMEOUT_MILLIS = 30_000L

        private const val READY_POLL_MILLIS = 500L
    }
}
