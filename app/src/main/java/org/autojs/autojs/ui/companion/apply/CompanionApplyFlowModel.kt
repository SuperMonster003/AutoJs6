package org.autojs.autojs.ui.companion.apply

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.companion.CompanionApplyEngine
import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPlan
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallSteps
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardInstaller
import org.autojs.autojs.core.plugin.installer.InstallerPluginHost
import org.autojs.autojs.ui.settings.transfer.DeploymentRun
import org.autojs.autojs.ui.settings.transfer.SettingsCategoryChoices
import org.autojs.autojs.ui.settings.transfer.SettingsImporter
import org.autojs.autojs.ui.settings.transfer.SettingsOperations
import org.autojs.autojs.ui.settings.transfer.SettingsPasswords
import org.autojs.autojs.ui.settings.transfer.SettingsPluginChoice
import org.autojs.autojs.ui.settings.transfer.SettingsPluginSelection
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.ui.wizard.permission.PermissionWizardStates
import java.io.File

/**
 * The steps of "Apply companion pack" after the overview (docs/companion/ROADMAP.md P3.2, P3.3, P3.6, P3.8), kept across
 * a recreation of the page: the selection page ([State.Select]: the plan of the current [CompanionApplyChoices] and the
 * facts of this device), the confirmation ([State.Confirm]: the install capability, the confirmations to expect, the
 * cache), the run ([State.Running], [CompanionApplyEngine] with [CompanionApplyAndroidSteps] in the scope of this model,
 * so a page recreated by the settings it applies follows the same run) and the result ([State.Result], with "Apply
 * again", T9). Every change of a choice plans again from the facts (T5).
 *
 * zh-CN: "应用伴生包" 概览之后的步骤 (ROADMAP P3.2, P3.3, P3.6, P3.8), 页面重建后保留: 选择页 ([State.Select]: 当前 [CompanionApplyChoices] 的计划与本机事实), 确认页
 * ([State.Confirm]: 安装能力, 预计的确认次数, 缓存), 运行 ([State.Running], 在本模型的作用域中以 [CompanionApplyAndroidSteps] 运行 [CompanionApplyEngine], 因此被所应用
 * 的设置重建的页面跟随同一次运行), 以及结果 ([State.Result], 含 "再次应用", T9). 每次改变选择都从事实重新计划 (T5).
 */
internal class CompanionApplyFlowModel(application: Application) : AndroidViewModel(application) {

    /** What the selection and confirmation pages show. zh-CN: 选择页与确认页显示的内容. */
    data class View(
        val name: String,
        val manifest: CompanionPackManifest,
        val facts: CompanionApplyFacts,
        val choices: CompanionApplyChoices,
        val plan: CompanionPlan,
        val settings: Settings?,
        val indexBusy: Boolean = false,
        val indexFailure: String? = null,
    ) {
        /** The cache the installs need and whether this device has it (P3.3). zh-CN: 安装所需的缓存及本机是否足够 (P3.3). */
        val cacheNeeded: Long
            get() = PluginInstallSteps.requiredCacheBytes(plan.installs.mapNotNull { it.target?.sizeBytes }, PluginInstallWizardInstaller.PACKAGES_IN_CACHE)

        val cacheEnough: Boolean
            get() = plan.installs.isEmpty() || facts.cacheFreeBytes >= cacheNeeded

        /** True when the plan does anything at all. zh-CN: 计划有任何要做的事时为 true. */
        val hasWork: Boolean
            get() = plan.installs.isNotEmpty() || plan.settings.action == org.autojs.autojs.core.companion.SettingsStep.Action.IMPORT ||
                (plan.permissions.included && (plan.permissions.preselect.isNotEmpty() || plan.permissions.accessibilityService)) ||
                plan.files.any { it.action != org.autojs.autojs.core.companion.FileAction.EXCLUDED }
    }

    /** The settings part: the state of the nested category step and what the archive holds. zh-CN: 设置部分: 嵌套分类步骤的状态与归档内容. */
    data class Settings(val state: SettingsWizardState, val inspection: SettingsImporter.Inspection, val plugins: List<SettingsPluginChoice>)

    sealed interface State {
        data object Loading : State
        data class Select(val view: View) : State
        data class Confirm(val view: View) : State
        data class Running(
            val view: View,
            val progress: Map<CompanionApplyEngine.Section, CompanionApplyEngine.Progress>,
            val deployments: List<DeploymentRun.Row> = emptyList(),
            val cancelling: Boolean = false,
        ) : State

        /** [restricted]: plugins installed now whose accessibility switch is likely restricted (Q23 B). zh-CN: 本次装上且无障碍开关很可能受限的插件 (Q23 B). */
        data class Result(val view: View, val result: CompanionApplyResult, val restricted: List<CompanionRestrictedA11y.Plugin> = emptyList()) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State?>(null)

    /** Null while the overview is shown. zh-CN: 显示概览时为 null. */
    val state: StateFlow<State?> = _state

    val pages = CompanionApplyPages()

    private var source: CompanionPackSource? = null

    private var settingsArchive: File? = null

    private var job: Job? = null

    private var steps: CompanionApplyAndroidSteps? = null

    val isActive: Boolean
        get() = _state.value != null

    /** The choices to keep with the instance state of the page. zh-CN: 保存到页面实例状态的选择. */
    val choices: CompanionApplyChoices?
        get() = viewOf(_state.value)?.choices

    /**
     * Starts with the checked pack: [verified] holds the manifest and the copy of its settings archive, [restored] the
     * choices of a recreated page.
     * zh-CN: 从校验通过的伴生包开始: [verified] 含清单与设置归档副本, [restored] 为重建页面的选择.
     */
    fun start(source: CompanionPackSource, name: String, manifest: CompanionPackManifest, settingsArchive: File?, restored: CompanionApplyChoices?) {
        this.source = source
        this.settingsArchive = settingsArchive
        val choices = restored ?: CompanionApplyChoices.initial(manifest.files?.policyHint)
        launch {
            _state.value = State.Loading
            val view = load(name, manifest, choices, online = choices.useLatest)
            _state.value = if (choices.page == CompanionApplyChoices.Page.CONFIRM) State.Confirm(view) else State.Select(view)
        }
    }

    /** Back to the overview. zh-CN: 回到概览. */
    fun close() {
        job?.cancel()
        forgetPasswords()
        _state.value = null
    }

    /**
     * Forgets the password that opened sealed parts of the settings (P7.7), once the page is left.
     * zh-CN: 离开页面时忘记打开设置加密部分的口令 (P7.7).
     */
    fun forgetPasswords() {
        viewOf(_state.value)?.settings?.state?.password?.let(SettingsPasswords::forget)
    }

    fun update(change: (CompanionApplyChoices) -> CompanionApplyChoices) {
        val view = (_state.value as? State.Select)?.view ?: return
        val choices = change(view.choices)
        _state.value = State.Select(view.copy(choices = choices, plan = view.facts.plan(view.manifest, choices)))
    }

    /** The settings of the nested category step changed (or were confirmed). zh-CN: 嵌套分类步骤的设置有变化 (或已确认). */
    fun updateSettings(state: SettingsWizardState) {
        if ((_state.value as? State.Select)?.view?.settings == null) return
        launch {
            val settings = withContext(Dispatchers.IO) { settingsOf(state) } ?: return@launch
            val current = (_state.value as? State.Select)?.view ?: return@launch
            val choices = current.choices.copy(settings = settings.state)
            _state.value = State.Select(current.copy(choices = choices, settings = settings, plan = current.facts.plan(current.manifest, choices)))
        }
    }

    /** "Use the latest versions" (D11): on fetches the index online and plans again. zh-CN: "改用最新版" (D11): 打开时联网取索引并重新计划. */
    fun setUseLatest(on: Boolean) {
        val view = (_state.value as? State.Select)?.view ?: return
        if (!on) {
            update { it.copy(useLatest = false) }
            return
        }
        _state.value = State.Select(view.copy(indexBusy = true, indexFailure = null))
        launch {
            val facts = CompanionApplyFacts.load(getApplication(), view.manifest, online = true)
            val current = (_state.value as? State.Select)?.view ?: return@launch
            val failure = facts.index.failure.takeIf { !facts.index.online }
            val choices = current.choices.copy(useLatest = failure == null)
            _state.value = State.Select(current.copy(facts = facts, choices = choices, plan = facts.plan(current.manifest, choices), indexBusy = false, indexFailure = failure))
        }
    }

    fun toConfirm() {
        val view = (_state.value as? State.Select)?.view ?: return
        launch {
            // The free cache and the installer may have changed meanwhile (P3.3).
            val installer = CompanionApplyFacts.installer(getApplication())
            val free = withContext(Dispatchers.IO) { runCatching { getApplication<Application>().cacheDir.usableSpace }.getOrDefault(0L) }
            val facts = view.facts.copy(installer = installer, cacheFreeBytes = free)
            val choices = view.choices.copy(page = CompanionApplyChoices.Page.CONFIRM)
            _state.value = State.Confirm(view.copy(facts = facts, choices = choices, plan = facts.plan(view.manifest, choices)))
        }
    }

    fun backToSelect() {
        val view = (_state.value as? State.Confirm)?.view ?: return
        _state.value = State.Select(view.copy(choices = view.choices.copy(page = CompanionApplyChoices.Page.SELECT)))
    }

    /** Asks 3-Setup Installer for [authorizer] (Shizuku, Root, Dhizuku), then probes it again (P3.3, T7). zh-CN: 请求授权方式后重新探测 (P3.3, T7). */
    fun requestAuthorizer(authorizer: String, onDone: (Boolean, String?) -> Unit) {
        launch {
            val failure = try {
                InstallerPluginHost.requestAuthorizer(getApplication(), authorizer)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
            val view = (_state.value as? State.Confirm)?.view
            if (view != null) {
                val facts = view.facts.copy(installer = CompanionApplyFacts.installer(getApplication()))
                _state.value = State.Confirm(view.copy(facts = facts, plan = facts.plan(view.manifest, view.choices)))
            }
            onDone(failure == null, failure)
        }
    }

    /** Runs the plan (P3.6). zh-CN: 运行计划 (P3.6). */
    fun apply() {
        val view = (_state.value as? State.Confirm)?.view ?: return
        val source = source ?: return
        val steps = CompanionApplyAndroidSteps(getApplication(), pages, source, view.manifest, view.facts, view.choices, view.settings?.state)
        this.steps = steps
        var progress = emptyMap<CompanionApplyEngine.Section, CompanionApplyEngine.Progress>()
        _state.value = State.Running(view, progress)
        job?.cancel()
        job = viewModelScope.launch {
            val follower = launch {
                steps.operation.collectLatest { id ->
                    if (id == null) return@collectLatest
                    SettingsOperations.deploymentsOf(id).collectLatest { run ->
                        run?.rows?.collect { rows -> (_state.value as? State.Running)?.let { _state.value = it.copy(deployments = rows) } }
                    }
                }
            }
            try {
                val result = CompanionApplyEngine(steps).run(view.plan) { p ->
                    progress = progress + (p.section to p)
                    (_state.value as? State.Running)?.let { _state.value = it.copy(progress = progress) }
                }
                val restricted = withContext(Dispatchers.IO) { CompanionRestrictedA11y.find(getApplication(), result) }
                _state.value = State.Result(view, result, restricted)
            } finally {
                follower.cancel()
                this@CompanionApplyFlowModel.steps = null
            }
        }
    }

    /** Stops the run after the part that runs now. zh-CN: 当前部分结束后停止运行. */
    fun cancel() {
        val running = _state.value as? State.Running ?: return
        steps?.cancel()
        steps?.operation?.value?.let { SettingsOperations.deploymentsOf(it).value?.cancelRequested = true }
        _state.value = running.copy(cancelling = true)
    }

    /** "Apply again" (T9): the same pack planned again from the facts of now. zh-CN: "再次应用" (T9): 以当前事实重新计划同一个伴生包. */
    fun applyAgain() {
        val state = _state.value as? State.Result ?: return
        val importedBefore = state.view.choices.settingsImportedBefore || state.result.settings.state == CompanionApplyResult.SectionState.DONE
        val choices = state.view.choices.copy(
            page = CompanionApplyChoices.Page.SELECT,
            settingsOn = state.view.choices.settingsOn && !importedBefore,
            settingsImportedBefore = importedBefore,
        )
        launch {
            _state.value = State.Loading
            _state.value = State.Select(load(state.view.name, state.view.manifest, choices, online = choices.useLatest))
        }
    }

    /**
     * Reads the permissions of the result again after the user went to the permission wizard, the accessibility
     * settings or the app info of a restricted plugin from the result page.
     * zh-CN: 用户从结果页去过权限向导, 无障碍设置或受限插件的应用信息后, 重新读取结果中的权限状态.
     */
    fun refreshPermissions() {
        val state = _state.value as? State.Result ?: return
        val app = getApplication<Application>()
        val permissions = state.result.permissions
        val entries = permissions.entries.map { p ->
            val entry = PermissionWizardEntry.entries.firstOrNull { it.id == p.id }
            p.copy(after = entry?.let { PermissionWizardStates.isGranted(app, it) } ?: p.after)
        }
        val accessibility = if (permissions.accessibility == CompanionApplyResult.Accessibility.NEEDS_USER && runCatching { AccessibilityTool(app).hasService() }.getOrDefault(false)) {
            CompanionApplyResult.Accessibility.TURNED_ON
        } else permissions.accessibility
        _state.value = state.copy(result = state.result.copy(permissions = permissions.copy(entries = entries, accessibility = accessibility)))
        if (state.restricted.isNotEmpty()) launch {
            val restricted = withContext(Dispatchers.IO) { CompanionRestrictedA11y.find(app, state.result) }
            (_state.value as? State.Result)?.let { _state.value = it.copy(restricted = restricted) }
        }
    }

    private suspend fun load(name: String, manifest: CompanionPackManifest, choices: CompanionApplyChoices, online: Boolean): View {
        val app = getApplication<Application>()
        val facts = CompanionApplyFacts.load(app, manifest, online)
        val base = settingsArchive?.takeIf { manifest.settings != null && it.isFile }?.let { file ->
            (choices.settings ?: SettingsWizardState(SettingsWizardState.Kind.IMPORT, SettingsWizardState.Step.PICK_CATEGORIES))
                .copy(kind = SettingsWizardState.Kind.IMPORT, step = SettingsWizardState.Step.PICK_CATEGORIES, archive = file.path, fileName = name)
        }
        val settings = base?.let { withContext(Dispatchers.IO) { settingsOf(it) } }
        val failure = facts.index.failure.takeIf { online && !facts.index.online }
        val adjusted = choices.copy(settings = settings?.state, useLatest = choices.useLatest && failure == null)
        return View(name, manifest, facts, adjusted, facts.plan(manifest, adjusted), settings, indexFailure = failure)
    }

    /**
     * Inspects the archive of [state] and gives a state that has never been through the category step the selection of
     * the import (categories and plugin folders, as the import wizard starts with). Null when the copy is unreadable.
     * zh-CN: 检查 [state] 的归档, 未经过分类步骤的状态取导入向导的初始勾选 (分类与插件目录). 副本无法读取时为 null.
     */
    private fun settingsOf(state: SettingsWizardState): Settings? {
        val app = getApplication<Application>()
        return try {
            val inspection = SettingsImporter.inspect(app, state)
            val plugins = SettingsImporter.pluginChoices(app, state)
            val initialized = if (state.plugins == null && state.selected.isEmpty()) {
                val selected = SettingsPluginSelection.importSelection(plugins)
                state.copy(selected = SettingsCategoryChoices.importSelection(inspection.choices), plugins = selected, sealedPlugins = SettingsPluginSelection.sensitive(selected, plugins))
            } else state
            Settings(initialized, inspection, plugins)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun launch(block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    override fun onCleared() {
        job?.cancel()
        forgetPasswords()
    }

    companion object {

        fun viewOf(state: State?): View? = when (state) {
            is State.Select -> state.view
            is State.Confirm -> state.view
            is State.Running -> state.view
            is State.Result -> state.view
            else -> null
        }
    }
}
