package org.autojs.autojs.ui.companion.apply

import android.content.Context
import android.text.format.Formatter
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import org.autojs.autojs.core.companion.CompanionApplyEngine.Phase
import org.autojs.autojs.core.companion.CompanionApplyEngine.Section
import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionApplyResult.PluginOutcome
import org.autojs.autojs.core.companion.CompanionApplyResult.SectionState
import org.autojs.autojs.core.companion.CompanionFileWriter
import org.autojs.autojs.core.companion.CompanionPack
import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.FileAction
import org.autojs.autojs.core.companion.PluginAction
import org.autojs.autojs.core.companion.PluginReason
import org.autojs.autojs.core.companion.PluginStep
import org.autojs.autojs.core.companion.SettingsStep
import org.autojs.autojs.ui.companion.apply.CompanionApplyFlowModel.State
import org.autojs.autojs.ui.companion.apply.CompanionApplyFlowModel.View
import org.autojs.autojs.ui.settings.transfer.SettingsTransferMessages
import org.autojs.autojs.ui.settings.transfer.SettingsTransferOutcome
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs6.R
import org.autojs.plugin.installer.api.InstallerContract

/**
 * The pages of "Apply companion pack" after the overview (docs/companion/ROADMAP.md P3.2, P3.3, P3.6, P3.8), built with
 * [CompanionPackViews] into the content of the page: the selection (plugins with the status and reason of the plan,
 * "Use the latest versions", the settings with their categories, the permissions and the files with the policy for
 * existing files; seldom needed lists folded), the confirmation (the install capability with the confirmations to
 * expect and, without privilege, the two suggestions of D10; the cache), the run (one row per part) and the result (per
 * part, what failed and why, the plugins with updates, what "Undo last import" covers, "Apply again"). No value of a
 * setting or a password is ever shown (R4).
 *
 * zh-CN: "应用伴生包" 概览之后的页面 (ROADMAP P3.2, P3.3, P3.6, P3.8), 以 [CompanionPackViews] 构建在页面内容区: 选择页 (插件及计划给出的状态与原因, "改用最新版",
 * 设置及其分类, 权限, 文件及同名策略; 不常用的列表折叠), 确认页 (安装能力, 预计的确认次数, 无特权时 D10 的两条建议; 缓存), 运行页 (每部分一行), 结果页 (按部分列出
 * 失败与原因, 有更新的插件, "撤销上次导入" 的范围, "再次应用"). 从不显示设置值与口令 (R4).
 */
internal class CompanionApplyScreens(private val frame: Frame) {

    /** What the screens need from the page. zh-CN: 页面提供给各屏的能力. */
    interface Frame {
        val context: Context
        val content: ViewGroup

        @get:ColorInt
        val successColor: Int

        @get:ColorInt
        val warningColor: Int

        @get:ColorInt
        val errorColor: Int

        fun showContent(scrollToTop: Boolean)
        fun showLoading(text: CharSequence)
        fun buttons(neutral: Pair<Int, () -> Unit>?, negative: Pair<Int, () -> Unit>?, positive: Pair<Int, () -> Unit>?, positiveEnabled: Boolean)

        fun back()
        fun close()
        fun chooseSettings(view: View)
        fun openPermissionWizard(ids: List<String>)
        fun openAccessibilitySettings()
        fun openAppInfo(packageName: String)
        fun restart()
        fun authorize(authorizer: String)
    }

    /** Handlers of the choices on the selection page. zh-CN: 选择页上的选择处理. */
    interface Choices {
        fun update(change: (CompanionApplyChoices) -> CompanionApplyChoices)
        fun useLatest(on: Boolean)
        fun next()
        fun confirmBack()
        fun apply()
        fun stop()
        fun applyAgain()
    }

    private val context get() = frame.context

    private var shown: Class<*>? = null

    /** The next page starts at its top. zh-CN: 下一个页面从顶部开始. */
    fun reset() {
        shown = null
    }

    fun render(state: State, choices: Choices) {
        val first = shown != state.javaClass
        shown = state.javaClass
        when (state) {
            State.Loading -> frame.showLoading(context.getString(R.string.companion_pack_apply_loading)).also { shown = null }
            is State.Select -> select(state.view, choices, first)
            is State.Confirm -> confirm(state.view, choices, first)
            is State.Running -> running(state, choices, first)
            is State.Result -> result(state, choices, first)
            is State.Failed -> failed(state, first)
        }
    }

    private fun views(scrollToTop: Boolean): CompanionPackViews {
        frame.content.removeAllViews()
        frame.showContent(scrollToTop)
        return CompanionPackViews(context, frame.content)
    }

    private fun size(bytes: Long): String = Formatter.formatFileSize(context, bytes)

    private fun s(@StringRes res: Int, vararg args: Any): String = context.getString(res, *args)

    /* P3.2 Selection. zh-CN: 选择页. */

    private fun select(view: View, choices: Choices, first: Boolean) {
        val v = views(first)
        val plan = view.plan
        v.header(R.drawable.ic_companion_pack, v.accent, view.manifest.name.ifEmpty { view.name }, s(R.string.companion_pack_apply_select_subtitle))
        if (!view.hasWork) v.note(R.drawable.ic_companion_pack_warning, frame.warningColor, s(R.string.companion_pack_apply_nothing))

        if (plan.plugins.isNotEmpty()) {
            v.section(s(R.string.companion_pack_apply_section_plugins, plan.plugins.size))
            // While the index is fetched the switch stays on and a spinner says so (P5.2: it looked stuck when the switch fell back to off).
            // zh-CN: 获取索引期间开关保持打开, 并以转圈说明 (P5.2: 此前开关退回关闭, 看起来像卡住).
            v.toggle(
                s(R.string.companion_pack_apply_use_latest),
                s(R.string.companion_pack_apply_use_latest_detail),
                view.choices.useLatest || view.indexBusy,
                enabled = !view.indexBusy,
                switch = true,
            ) { choices.useLatest(it) }
            if (view.indexBusy) v.status().busy(s(R.string.companion_pack_apply_index_loading))
            view.indexFailure?.let { v.note(R.drawable.ic_companion_pack_warning, frame.warningColor, s(R.string.companion_pack_apply_index_failed, it)) }
            plan.plugins.forEach { step ->
                val toggleable = step.action.installs || step.action == PluginAction.EXCLUDED
                v.toggle(step.title, pluginDetail(view, step), checked = step.action.installs, enabled = toggleable) { on ->
                    choices.update { c -> c.copy(excludedPlugins = if (on) c.excludedPlugins - step.packageName else c.excludedPlugins + step.packageName) }
                }
            }
        }

        val settings = view.settings
        if (view.manifest.settings != null) {
            v.section(s(R.string.companion_pack_part_settings))
            if (view.choices.settingsImportedBefore) v.note(null, v.accent, s(R.string.companion_pack_apply_settings_imported_before))
            val summary = when {
                settings == null -> s(R.string.companion_pack_apply_settings_unreadable)
                else -> s(R.string.companion_pack_apply_settings_summary, settings.state.selected.size, settings.state.selectedPlugins.size)
            }
            v.toggle(s(R.string.companion_pack_apply_settings_import), summary, view.choices.settingsOn && settings != null, enabled = settings != null, switch = true) { on ->
                choices.update { it.copy(settingsOn = on) }
            }
            if (settings != null) {
                v.action(s(R.string.companion_pack_apply_settings_choose), enabled = view.choices.settingsOn) { frame.chooseSettings(view) }
                val inspection = settings.inspection
                val sealed = inspection.password.isNotEmpty() || inspection.passwordPlugins.isNotEmpty()
                if (sealed && settings.state.password == null) v.note(null, v.accent, s(R.string.companion_pack_apply_settings_password))
                val deviceOnly = (inspection.locked - inspection.password.toSet()).isNotEmpty() || (inspection.lockedPlugins - inspection.passwordPlugins.toSet()).isNotEmpty()
                if (deviceOnly) v.note(R.drawable.ic_companion_pack_warning, frame.warningColor, s(R.string.companion_pack_apply_settings_locked))
            }
        }

        val permissions = view.manifest.permissions
        if (permissions != null) {
            v.section(s(R.string.companion_pack_part_permissions))
            val ids = plan.permissions.preselect
            val granted = ids.count { it in view.facts.grantedPermissions }
            val detail = buildString {
                append(s(R.string.companion_pack_apply_permissions_summary, ids.size, granted))
                if (permissions.accessibilityService) append("\n").append(s(if (view.facts.accessibilityOn) R.string.companion_pack_apply_permissions_a11y_on else R.string.companion_pack_apply_permissions_a11y))
            }
            v.toggle(s(R.string.companion_pack_apply_permissions_apply), detail, view.choices.permissionsOn, switch = true) { on -> choices.update { it.copy(permissionsOn = on) } }
            if (ids.isNotEmpty() || plan.permissions.unsupported.isNotEmpty()) {
                v.fold(s(R.string.companion_pack_apply_permissions_list, ids.size + plan.permissions.unsupported.size)) {
                    ids.forEach { id ->
                        item(permissionTitle(id), s(if (id in view.facts.grantedPermissions) R.string.companion_pack_apply_permission_granted else R.string.companion_pack_apply_permission_missing))
                    }
                    plan.permissions.unsupported.forEach { id -> item(id, s(R.string.companion_pack_apply_permission_unsupported)) }
                }
            }
        }

        val files = view.manifest.files
        if (files != null && files.entries.isNotEmpty()) {
            v.section(s(R.string.companion_pack_part_files))
            val total = files.entries.sumOf { it.sizeBytes }
            v.toggle(
                s(R.string.companion_pack_apply_files_write),
                s(R.string.companion_pack_apply_files_summary, files.entries.size, size(total), view.facts.workingDirectory.path),
                view.choices.filesOn,
                switch = true,
            ) { on -> choices.update { it.copy(filesOn = on) } }
            v.paragraph(s(R.string.companion_pack_apply_files_policy), secondary = true)
            v.choice(
                listOf(s(R.string.companion_pack_apply_files_skip), s(R.string.companion_pack_apply_files_overwrite)),
                if (view.choices.filePolicy == FilePolicy.OVERWRITE) 1 else 0,
                enabled = view.choices.filesOn,
            ) { index -> choices.update { it.copy(filePolicy = if (index == 1) FilePolicy.OVERWRITE else FilePolicy.SKIP) } }
            v.fold(s(R.string.companion_pack_apply_files_list, plan.files.size)) {
                plan.files.forEach { step -> item(step.path, "${s(fileActionRes(step.action))} · ${size(step.sizeBytes)}") }
            }
        }

        if (plan.host.embedded && plan.host.packIsNewer) {
            v.note(null, v.accent, s(R.string.companion_pack_apply_host_newer, plan.host.packVersionName))
        }

        frame.buttons(
            neutral = R.string.dialog_button_back to { frame.back() },
            negative = R.string.dialog_button_cancel to { frame.close() },
            positive = R.string.dialog_button_next_step to { choices.next() },
            positiveEnabled = view.hasWork && !view.indexBusy,
        )
    }

    /** The status of a plugin on the selection page: what the plan does and why, the size, an update, a replacement. */
    private fun pluginDetail(view: View, step: PluginStep): String {
        val target = step.target
        val installedName = view.facts.installed[step.packageName]?.versionName.orEmpty()
        val main = when (step.reason) {
            PluginReason.PACK_VERSION -> if (step.isUpdate) s(R.string.companion_pack_apply_plugin_update, step.packVersionName, installedName) else s(R.string.companion_pack_apply_plugin_install, step.packVersionName)
            PluginReason.MANIFEST_ONLY -> s(R.string.companion_pack_apply_plugin_download, target?.versionName.orEmpty())
            PluginReason.ABI_MISMATCH -> s(R.string.companion_pack_apply_plugin_download_abi, target?.versionName.orEmpty())
            PluginReason.LATEST -> s(R.string.companion_pack_apply_plugin_download_latest, target?.versionName.orEmpty())
            else -> reasonText(step.reason, installedName)
        }
        val parts = mutableListOf(main)
        target?.sizeBytes?.let { parts += size(it) }
        val lines = mutableListOf(parts.joinToString(" · "))
        step.latest?.let { lines += s(R.string.companion_pack_apply_plugin_latest, it.versionName) }
        step.replacement?.let { lines += s(R.string.companion_pack_apply_plugin_retired, it) }
        return lines.joinToString("\n")
    }

    private fun reasonText(reason: PluginReason, installedName: String): String = when (reason) {
        PluginReason.INSTALLED_SAME -> s(R.string.companion_pack_apply_plugin_same)
        PluginReason.INSTALLED_NEWER -> s(R.string.companion_pack_apply_plugin_newer, installedName)
        PluginReason.ABI -> s(R.string.companion_pack_apply_plugin_abi)
        PluginReason.MIN_SDK -> s(R.string.companion_pack_apply_plugin_min_sdk)
        PluginReason.HOST_VERSION -> s(R.string.companion_pack_apply_plugin_host_version)
        PluginReason.OFFLINE -> s(R.string.companion_pack_apply_plugin_offline)
        PluginReason.NOT_IN_INDEX -> s(R.string.companion_pack_apply_plugin_not_in_index)
        PluginReason.INSTALLED_UNOFFICIAL -> s(R.string.companion_pack_apply_plugin_unofficial_installed)
        PluginReason.UNOFFICIAL_SIGNER -> s(R.string.companion_pack_apply_plugin_unofficial_signer)
        PluginReason.DESELECTED -> s(R.string.companion_pack_apply_plugin_excluded)
        else -> ""
    }

    private fun permissionTitle(id: String): String = PermissionWizardEntry.entries.firstOrNull { it.id == id }?.let { s(it.titleRes) } ?: id

    @StringRes
    private fun fileActionRes(action: FileAction): Int = when (action) {
        FileAction.WRITE -> R.string.companion_pack_apply_file_write
        FileAction.OVERWRITE -> R.string.companion_pack_apply_file_overwrite
        FileAction.SKIP_EXISTING -> R.string.companion_pack_apply_file_skip
        FileAction.CONFLICT -> R.string.companion_pack_apply_file_conflict
        FileAction.EXCLUDED -> R.string.companion_pack_apply_file_excluded
    }

    /* P3.3 Confirmation. zh-CN: 确认页. */

    private fun confirm(view: View, choices: Choices, first: Boolean) {
        val v = views(first)
        val plan = view.plan
        val installer = view.facts.installer
        v.header(R.drawable.ic_companion_pack, v.accent, view.manifest.name.ifEmpty { view.name }, s(R.string.companion_pack_apply_confirm_subtitle))

        val installs = plan.installs
        if (installs.isNotEmpty()) {
            v.section(s(R.string.companion_pack_apply_section_install))
            val installerFirst = installs.first().packageName == CompanionPack.INSTALLER_PACKAGE
            when {
                installer.privileged -> {
                    val name = installer.authorizers.first { it.name != InstallerContract.AUTHORIZER_NONE && it.usable }.name
                    v.note(R.drawable.ic_companion_pack_checked, frame.successColor, s(R.string.companion_pack_apply_install_silent, installs.size, authorizerLabel(name)))
                }
                installer.available -> v.note(R.drawable.ic_companion_pack_warning, frame.warningColor, s(R.string.companion_pack_apply_install_confirm_no_privilege, plan.systemConfirmations))
                else -> v.note(R.drawable.ic_companion_pack_warning, frame.warningColor, s(R.string.companion_pack_apply_install_confirm_system, plan.systemConfirmations))
            }
            if (!installer.privileged) {
                if (installerFirst) v.paragraph(s(R.string.companion_pack_apply_install_installer_first), secondary = true)
                v.paragraph(s(R.string.companion_pack_apply_tips_title))
                // D10: with 3-Setup Installer on the device already, only its authorization is missing.
                val tip = if (installer.installed) R.string.companion_pack_apply_tip_authorize else R.string.companion_pack_apply_tip_installer
                v.paragraph("- ${s(tip)}\n- ${s(R.string.companion_pack_apply_tip_adb)}", secondary = true)
                installer.grantable.forEach { a -> v.action(s(R.string.companion_pack_apply_authorize, authorizerLabel(a.name))) { frame.authorize(a.name) } }
            }

            v.section(s(R.string.companion_pack_apply_section_cache))
            v.facts(
                listOf(
                    s(R.string.companion_pack_apply_cache_needed) to size(view.cacheNeeded),
                    s(R.string.companion_pack_apply_cache_free) to size(view.facts.cacheFreeBytes),
                ),
            )
            if (!view.cacheEnough) v.note(R.drawable.ic_companion_pack_failed, frame.errorColor, s(R.string.companion_pack_apply_cache_short, size(view.cacheNeeded - view.facts.cacheFreeBytes)))
        }

        v.section(s(R.string.companion_pack_apply_section_summary))
        val skipped = plan.plugins.count { it.action == PluginAction.SKIP }
        val other = plan.plugins.size - installs.size - skipped
        val files = plan.files.filter { it.action != FileAction.EXCLUDED }
        v.facts(
            listOf(
                s(R.string.companion_pack_part_plugins) to plan.plugins.takeIf { it.isNotEmpty() }?.let { s(R.string.companion_pack_apply_summary_plugins, installs.size, skipped, other) },
                s(R.string.companion_pack_part_settings) to (if (plan.settings.action == SettingsStep.Action.IMPORT) view.settings?.let { s(R.string.companion_pack_apply_summary_settings, it.state.selected.size, it.state.selectedPlugins.size) } else null),
                s(R.string.companion_pack_part_permissions) to (if (plan.permissions.included && (plan.permissions.preselect.isNotEmpty() || plan.permissions.accessibilityService)) s(R.string.companion_pack_apply_summary_permissions, plan.permissions.preselect.size) else null),
                s(R.string.companion_pack_part_files) to files.takeIf { it.isNotEmpty() }?.let {
                    s(R.string.companion_pack_apply_summary_files, it.count { f -> f.action == FileAction.WRITE }, it.count { f -> f.action == FileAction.OVERWRITE }, it.count { f -> f.action == FileAction.SKIP_EXISTING || f.action == FileAction.CONFLICT })
                },
            ),
            none = s(R.string.companion_pack_apply_summary_none),
        )

        frame.buttons(
            neutral = R.string.dialog_button_back to { choices.confirmBack() },
            negative = R.string.dialog_button_cancel to { frame.close() },
            positive = R.string.companion_pack_apply_start to { choices.apply() },
            positiveEnabled = view.cacheEnough && view.hasWork,
        )
    }

    private fun authorizerLabel(name: String): String = when (name) {
        InstallerContract.AUTHORIZER_SHIZUKU -> "Shizuku"
        InstallerContract.AUTHORIZER_ROOT -> "Root"
        InstallerContract.AUTHORIZER_DHIZUKU -> "Dhizuku"
        else -> name
    }

    /* P3.6 Run. zh-CN: 运行页. */

    private fun running(state: State.Running, choices: Choices, first: Boolean) {
        val v = views(first)
        v.header(R.drawable.ic_companion_pack, v.accent, state.view.manifest.name.ifEmpty { state.view.name }, s(if (state.cancelling) R.string.companion_pack_apply_stopping else R.string.companion_pack_apply_running))
        v.section(s(R.string.companion_pack_apply_section_steps))
        Section.entries.forEach { section ->
            val row = v.step(s(stepRes(section)))
            val p = state.progress[section]
            val count = p?.takeIf { it.total > 0 }?.let { s(R.string.companion_pack_apply_count, it.done, it.total) }
            val deployments = if (section == Section.SETTINGS && state.deployments.isNotEmpty()) {
                s(R.string.companion_pack_apply_deployments, state.deployments.count { it.status.ordinal >= 2 }, state.deployments.size)
            } else null
            when (p?.phase) {
                null, Phase.WAITING -> row.waiting()
                Phase.RUNNING -> row.busy(deployments ?: count)
                Phase.DONE -> row.done(R.drawable.ic_companion_pack_checked, frame.successColor, count)
                Phase.SKIPPED -> row.done(R.drawable.ic_companion_pack_checked, frame.content.context.getColor(R.color.text_color_secondary), s(R.string.companion_pack_apply_phase_skipped))
                Phase.FAILED -> row.done(R.drawable.ic_companion_pack_warning, frame.warningColor, listOfNotNull(count, s(R.string.companion_pack_apply_phase_failed)).joinToString(" · "))
                Phase.CANCELLED -> row.done(R.drawable.ic_companion_pack_failed, frame.errorColor, s(R.string.companion_pack_apply_phase_cancelled))
            }
        }
        frame.buttons(
            neutral = null,
            negative = null,
            positive = R.string.companion_pack_apply_stop to { choices.stop() },
            positiveEnabled = !state.cancelling,
        )
    }

    @StringRes
    private fun stepRes(section: Section): Int = when (section) {
        Section.PERMISSIONS -> R.string.companion_pack_apply_step_permissions
        Section.PLUGINS -> R.string.companion_pack_apply_step_plugins
        Section.READY -> R.string.companion_pack_apply_step_ready
        Section.SETTINGS -> R.string.companion_pack_apply_step_settings
        Section.FILES -> R.string.companion_pack_apply_step_files
    }

    /* P3.8 Result. zh-CN: 结果页. */

    private fun result(state: State.Result, choices: Choices, first: Boolean) {
        val v = views(first)
        val r = state.result
        val (icon, color, title) = when {
            r.cancelled -> Triple(R.drawable.ic_companion_pack_failed, frame.errorColor, R.string.companion_pack_apply_stopped)
            r.clean -> Triple(R.drawable.ic_companion_pack_checked, frame.successColor, R.string.companion_pack_apply_done)
            else -> Triple(R.drawable.ic_companion_pack_warning, frame.warningColor, R.string.companion_pack_apply_done_partial)
        }
        v.header(icon, color, s(title), state.view.manifest.name.ifEmpty { state.view.name })

        if (r.plugins.isNotEmpty()) {
            v.section(s(R.string.companion_pack_part_plugins))
            val count = { o: PluginOutcome -> r.plugins.count { it.outcome == o } }
            v.facts(
                listOf(
                    s(R.string.companion_pack_apply_result_installed) to (count(PluginOutcome.INSTALLED) + count(PluginOutcome.UPDATED)).toString(),
                    s(R.string.companion_pack_apply_result_skipped) to (count(PluginOutcome.SKIPPED) + count(PluginOutcome.EXCLUDED) + count(PluginOutcome.NOT_APPLICABLE)).toString(),
                    s(R.string.companion_pack_apply_result_failed) to r.plugins.count { it.outcome.problem }.toString(),
                ),
            )
            r.plugins.filter { it.outcome.problem || it.ready == false }.forEach { p -> v.item(p.step.title, pluginResult(p)) }
            if (r.updates.isNotEmpty()) {
                v.note(null, v.accent, s(R.string.companion_pack_apply_result_updates, r.updates.size, r.updates.joinToString(", ") { "${it.step.title} ${it.step.latest!!.versionName}" }))
            }
            v.fold(s(R.string.companion_pack_apply_result_all_plugins, r.plugins.size)) {
                r.plugins.forEach { p -> item(p.step.title, pluginResult(p)) }
            }
        }

        val permissions = r.permissions
        val permissionsShown = permissions.state != SectionState.EXCLUDED && permissions.state != SectionState.SKIPPED || permissions.accessibility == CompanionApplyResult.Accessibility.NEEDS_USER
        if (permissionsShown || state.restricted.isNotEmpty()) {
            v.section(s(R.string.companion_pack_part_permissions))
            if (permissionsShown) when (permissions.state) {
                SectionState.FAILED -> v.paragraph(s(R.string.companion_pack_apply_result_failed_detail, permissions.detail.orEmpty()))
                SectionState.CANCELLED -> v.paragraph(s(R.string.companion_pack_apply_phase_cancelled))
                else -> {
                    v.facts(
                        listOf(
                            s(R.string.companion_pack_apply_result_granted) to permissions.entries.count { it.after }.toString(),
                            s(R.string.companion_pack_apply_result_missing) to permissions.missing.size.toString(),
                        ),
                    )
                    permissions.missing.forEach { v.item(permissionTitle(it.id), s(R.string.companion_pack_apply_permission_missing)) }
                    if (permissions.missing.isNotEmpty()) v.action(s(R.string.companion_pack_apply_result_open_permissions)) { frame.openPermissionWizard(permissions.missing.map { it.id }) }
                }
            }
            when (permissions.accessibility) {
                CompanionApplyResult.Accessibility.TURNED_ON -> v.paragraph(s(R.string.companion_pack_apply_result_a11y_on), secondary = true)
                CompanionApplyResult.Accessibility.NEEDS_USER -> {
                    v.paragraph(s(R.string.companion_pack_apply_result_a11y_needed))
                    v.action(s(R.string.companion_pack_apply_result_open_a11y)) { frame.openAccessibilitySettings() }
                }
                else -> Unit
            }
            restrictedA11y(v, state.restricted, a11yActionShown = permissions.accessibility == CompanionApplyResult.Accessibility.NEEDS_USER)
        }

        val settings = r.settings
        if (settings.state != SectionState.NOT_IN_PACK) {
            v.section(s(R.string.companion_pack_part_settings))
            val outcome = settings.report as? SettingsTransferOutcome
            when (settings.state) {
                SectionState.DONE -> {
                    v.paragraph(s(R.string.companion_pack_apply_result_settings_done, outcome?.categories ?: 0, outcome?.changed ?: 0))
                    if (outcome != null) {
                        v.fold(s(R.string.companion_pack_apply_result_settings_details)) { paragraph(SettingsTransferMessages.outcomeText(context, outcome), secondary = true) }
                        if (outcome.restartNeeded || outcome.failedEffects.isNotEmpty()) v.action(s(R.string.text_restart)) { frame.restart() }
                    }
                }
                SectionState.FAILED -> v.paragraph(s(R.string.companion_pack_apply_result_failed_detail, settings.detail.orEmpty()))
                SectionState.CANCELLED -> v.paragraph(s(R.string.companion_pack_apply_phase_cancelled))
                SectionState.EXCLUDED -> v.paragraph(s(if (state.view.choices.settingsImportedBefore) R.string.companion_pack_apply_result_settings_before else R.string.companion_pack_apply_result_not_chosen), secondary = true)
                else -> Unit
            }
        }

        if (r.files.isNotEmpty()) {
            v.section(s(R.string.companion_pack_part_files))
            val count = { o: CompanionFileWriter.Outcome -> r.files.count { it.outcome == o } }
            v.facts(
                listOf(
                    s(R.string.companion_pack_apply_result_written) to (count(CompanionFileWriter.Outcome.WRITTEN) + count(CompanionFileWriter.Outcome.OVERWRITTEN)).toString(),
                    s(R.string.companion_pack_apply_result_unchanged) to (count(CompanionFileWriter.Outcome.UNCHANGED) + count(CompanionFileWriter.Outcome.SKIPPED) + count(CompanionFileWriter.Outcome.EXCLUDED)).toString(),
                    s(R.string.companion_pack_apply_result_failed) to r.files.count { !it.outcome.done && it.outcome != CompanionFileWriter.Outcome.SKIPPED && it.outcome != CompanionFileWriter.Outcome.EXCLUDED }.toString(),
                ),
            )
            r.files.filter { it.outcome in PROBLEM_FILES }.take(MAX_LISTED).forEach { v.item(it.path, fileResult(it)) }
            v.fold(s(R.string.companion_pack_apply_files_list, r.files.size)) { r.files.forEach { item(it.path, fileResult(it)) } }
        }

        val undo = listOfNotNull(
            s(R.string.companion_pack_apply_undo_settings, s(R.string.settings_transfer_title), s(R.string.settings_transfer_undo_import)).takeIf { r.settingsUndoable },
            s(R.string.companion_pack_apply_undo_plugins).takeIf { r.installedNow.isNotEmpty() },
            s(R.string.companion_pack_apply_undo_files).takeIf { r.files.any { it.outcome == CompanionFileWriter.Outcome.WRITTEN || it.outcome == CompanionFileWriter.Outcome.OVERWRITTEN } },
        )
        if (undo.isNotEmpty()) {
            v.section(s(R.string.companion_pack_apply_section_undo))
            v.paragraph(undo.joinToString("\n"), secondary = true)
        }

        frame.buttons(
            neutral = (R.string.companion_pack_apply_again to { choices.applyAgain() }).takeIf { r.retryable },
            negative = null,
            positive = R.string.text_done to { frame.close() },
            positiveEnabled = true,
        )
    }

    /**
     * Plugins whose accessibility switch is likely held by "restricted settings" (Q23 B): each with "Open app info", one
     * line on how to allow it, and the accessibility settings unless they are offered just above.
     * zh-CN: 无障碍开关很可能被 "受限设置" 拦住的插件 (Q23 B): 每个附 "去应用信息", 一行解除方法, 上方未提供时附无障碍设置入口.
     */
    private fun restrictedA11y(v: CompanionPackViews, restricted: List<CompanionRestrictedA11y.Plugin>, a11yActionShown: Boolean) {
        if (restricted.isEmpty()) return
        restricted.forEach { p ->
            v.item(p.title, s(R.string.companion_pack_apply_result_a11y_restricted))
            v.action(s(R.string.dialog_button_a11y_restricted_settings_app_info)) { frame.openAppInfo(p.packageName) }
        }
        v.paragraph(s(R.string.companion_pack_apply_result_a11y_restricted_steps), secondary = true)
        if (!a11yActionShown) v.action(s(R.string.companion_pack_apply_result_open_a11y)) { frame.openAccessibilitySettings() }
    }

    private fun pluginResult(p: CompanionApplyResult.Plugin): String {
        val target = p.step.target
        val main = when (p.outcome) {
            PluginOutcome.INSTALLED -> s(R.string.companion_pack_apply_result_plugin_installed, target?.versionName.orEmpty())
            PluginOutcome.UPDATED -> s(R.string.companion_pack_apply_result_plugin_updated, target?.versionName.orEmpty())
            PluginOutcome.SKIPPED -> reasonText(p.step.reason, "")
            PluginOutcome.FAILED -> s(R.string.companion_pack_apply_result_failed_detail, p.detail ?: "")
            PluginOutcome.CANCELLED -> s(R.string.companion_pack_apply_phase_cancelled)
            else -> reasonText(p.step.reason, "")
        }
        val lines = mutableListOf(main)
        if (p.ready == false) lines += s(R.string.companion_pack_apply_result_not_ready, (CompanionApplyAndroidSteps.READY_TIMEOUT_MILLIS / 1000).toInt())
        p.enabled?.let { lines += s(if (it) R.string.companion_pack_apply_result_enabled else R.string.companion_pack_apply_result_disabled) }
        return lines.joinToString("\n")
    }

    private fun fileResult(r: CompanionFileWriter.Result): String = when (r.outcome) {
        CompanionFileWriter.Outcome.WRITTEN -> s(R.string.companion_pack_apply_file_written)
        CompanionFileWriter.Outcome.OVERWRITTEN -> s(R.string.companion_pack_apply_file_overwritten)
        CompanionFileWriter.Outcome.UNCHANGED -> s(R.string.companion_pack_apply_file_unchanged)
        CompanionFileWriter.Outcome.SKIPPED -> s(R.string.companion_pack_apply_file_skip)
        CompanionFileWriter.Outcome.CONFLICT -> s(R.string.companion_pack_apply_file_conflict)
        CompanionFileWriter.Outcome.REFUSED -> s(R.string.companion_pack_apply_file_refused)
        CompanionFileWriter.Outcome.EXCLUDED -> s(R.string.companion_pack_apply_file_excluded)
        CompanionFileWriter.Outcome.CANCELLED -> s(R.string.companion_pack_apply_phase_cancelled)
        CompanionFileWriter.Outcome.FAILED -> s(
            R.string.companion_pack_apply_result_failed_detail,
            when (r.failure) {
                CompanionFileWriter.Failure.READ -> s(R.string.companion_pack_apply_file_failure_read)
                CompanionFileWriter.Failure.TRASH -> s(R.string.companion_pack_apply_file_failure_trash)
                CompanionFileWriter.Failure.ACCESS -> s(R.string.companion_pack_apply_failure_no_storage)
                else -> s(R.string.companion_pack_apply_file_failure_write)
            },
        )
    }

    private fun failed(state: State.Failed, first: Boolean) {
        val v = views(first)
        v.header(R.drawable.ic_companion_pack_failed, frame.errorColor, s(R.string.companion_pack_apply_failed_title), null)
        v.fold(s(R.string.companion_pack_failure_details)) { paragraph(state.message, secondary = true) }
        frame.buttons(neutral = R.string.dialog_button_back to { frame.back() }, negative = null, positive = R.string.dialog_button_close to { frame.close() }, positiveEnabled = true)
    }

    private companion object {
        val PROBLEM_FILES = setOf(CompanionFileWriter.Outcome.FAILED, CompanionFileWriter.Outcome.CONFLICT, CompanionFileWriter.Outcome.REFUSED, CompanionFileWriter.Outcome.CANCELLED)
        const val MAX_LISTED = 20
    }
}
