package org.autojs.autojs.ui.companion.export

import android.content.ActivityNotFoundException
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.companion.CompanionFileSelection
import org.autojs.autojs.core.companion.CompanionFileSelection.Check
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPermissionCollector
import org.autojs.autojs.core.companion.CompanionPluginCollector
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.archive.AndroidSettingsKeys
import org.autojs.autojs.core.pref.archive.SettingsArchive
import org.autojs.autojs.core.pref.archive.SettingsPassword
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.plugin.PluginSettingsCollector
import org.autojs.autojs.theme.dialog.DialogWidgetColors
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Failure
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Mode
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Step
import org.autojs.autojs.ui.settings.transfer.SettingsCategoryPickerStep
import org.autojs.autojs.ui.settings.transfer.SettingsExportWizard
import org.autojs.autojs.ui.settings.transfer.SettingsExporter
import org.autojs.autojs.ui.settings.transfer.SettingsPasswords
import org.autojs.autojs.ui.settings.transfer.SettingsTransferMessages
import org.autojs.autojs.ui.settings.transfer.SettingsWizard
import org.autojs.autojs.ui.settings.transfer.SettingsWizardHost
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import org.autojs.autojs.ui.settings.transfer.SettingsWizardStep
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.ui.wizard.WizardUi.showAndAwait
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogCompanionExportFormBinding
import org.autojs.autojs6.databinding.DialogCompanionExportPageBinding
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The export wizard of a companion pack (ROADMAP P2.4 / P2.5, T21): six pages, each a dialog with "Back" (but the first)
 * and the estimated size of the pack, which follows the choices:
 *
 * 1. Plugins (P2.1, D3 / D4, T7): the installed official plugins, all ticked, each embedded or manifest-only (a plugin
 *    installed with split APKs is manifest-only); a notice asks to add 3-Setup Installer when it is not ticked.
 * 2. Settings (T4): the category and password steps of the settings export as they are, with an empty selection allowed
 *    (no settings in the pack); leaving them forward writes the settings archive to the cache (`SettingsArchiveWriter`).
 * 3. Permissions (P2.2, D14): the entries of the permission wizard, the granted ones ticked, those this device does not
 *    show folded, and the accessibility service.
 * 4. Files (P2.3): a browser of the working directory with boxes (a folder takes everything under it), nothing ticked
 *    at first, with the count and size of the files.
 * 5. AutoJs6 package (T18): off at first, not offered for a split installation.
 * 6. Name and location: the name of the pack and a summary of the parts, then the system page "create document" with
 *    the default name `autojs6-companion-<yyyyMMdd-HHmmss>.aj6pack`.
 *
 * Then the write (P2.5): hashes and data behind one progress dialog that can be cancelled; a cancelled or failed write
 * deletes the document and says why, the done page shows the size and the count of each part. Every state goes to the
 * page before its step is shown ([CompanionPackExportHost.exportState]), so a recreated page continues at the same step
 * with the same choices; only a wizard that ends by itself clears the cache and forgets the password of the settings.
 *
 * zh-CN: 伴生包导出向导 (ROADMAP P2.4 / P2.5, T21): 六个页面, 每页是一个对话框, 除第一页外都有 "上一步", 并显示随选择更新的预计大小:
 * 1. 插件 (P2.1, D3 / D4, T7): 已安装的官方插件, 默认全部勾选, 逐个选择内嵌或仅清单 (分包安装的只能仅清单); 未勾选 3-Setup Installer 时提示加入.
 * 2. 设置 (T4): 原样复用设置导出的分类与口令步骤, 允许全不选 (伴生包不含设置); 向前离开时把设置归档写到缓存 (`SettingsArchiveWriter`).
 * 3. 权限 (P2.2, D14): 权限向导的条目, 预选已授予的, 本机不显示的折叠, 另加无障碍服务.
 * 4. 文件 (P2.3): 带勾选框的工作目录浏览 (文件夹包含其下全部内容), 初始不选, 显示文件数与体积.
 * 5. AutoJs6 安装包 (T18): 默认不勾选, 分包安装时不提供.
 * 6. 名称与保存位置: 伴生包名称与各部分摘要, 然后是系统 "创建文档" 页面, 默认名 `autojs6-companion-<yyyyMMdd-HHmmss>.aj6pack`.
 * 随后写出 (P2.5): 哈希与数据共用一个可取消的进度对话框; 取消或失败时删除文档并说明原因, 完成页显示大小与各部分数量. 每个状态在显示对应步骤之前都先
 * 写入页面 ([CompanionPackExportHost.exportState]), 因此页面重建后停留在同一步骤, 选择不变; 只有向导自行结束时才清理缓存并忘记设置口令.
 */
class CompanionPackExportWizard(val host: CompanionPackExportHost) {

    private val activity get() = host.hostActivity

    suspend fun run(initial: CompanionPackExportState) {
        val facts = host.facts ?: loadFacts() ?: return end(initial)
        host.facts = facts
        var state: CompanionPackExportState? = restore(initial)
        var last = initial
        while (state != null) {
            last = state
            host.exportState = state
            state = when (state.step) {
                Step.PLUGINS -> plugins(state, facts)
                Step.SETTINGS -> settings(state, facts)
                Step.PERMISSIONS -> permissions(state, facts)
                Step.FILES -> files(state, facts)
                Step.HOST -> hostPackage(state, facts)
                Step.NAME -> name(state, facts)
                Step.LOCATION -> location(state)
                Step.WRITE -> write(state, facts)
                Step.DONE -> done(state)
                Step.FAILED -> failed(state)
            }
        }
        end(host.exportState ?: last)
    }

    private fun end(state: CompanionPackExportState) {
        SettingsPasswords.forget(state.settings.password)
        CompanionPackExportFragment.clearCache(activity.applicationContext)
        host.exportState = null
        host.shownDialog = null
    }

    /** A settings archive lost with the cache (the process ended) is written again from the settings page. */
    private fun restore(state: CompanionPackExportState): CompanionPackExportState {
        val part = state.settingsPart ?: return state
        if (File(part.file).isFile) return state
        val back = state.step.ordinal > Step.SETTINGS.ordinal && state.step != Step.DONE
        return state.copy(
            settingsPart = null,
            step = if (back) Step.SETTINGS else state.step,
            settings = state.settings.copy(step = SettingsWizardState.Step.PICK_CATEGORIES),
        )
    }

    private suspend fun loadFacts(): CompanionExportFacts? {
        val progress = MaterialDialog.Builder(activity)
            .title(R.string.companion_export_title)
            .content(R.string.companion_export_loading)
            .progress(true, 0)
            .widgetThemeColor()
            .cancelable(false)
            .show()
        return try {
            val context = activity.applicationContext
            withContext(Dispatchers.IO) {
                CompanionExportFacts(
                    CompanionExportSources.installedPlugins(context),
                    CompanionExportSources.hostApk(context),
                    CompanionExportSources.permissionRows(context),
                    CompanionExportSources.accessibilityEnabled(context),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ViewUtils.showToast(activity, activity.getString(R.string.companion_export_failure_io, e.message ?: e.javaClass.simpleName), true)
            null
        } finally {
            progress.dismiss()
        }
    }

    /* Common frame. zh-CN: 公共框架. */

    private fun title(step: Step): String =
        if (step.number > 0) activity.getString(R.string.companion_export_title_step, step.number, Step.PAGES) else activity.getString(R.string.companion_export_title)

    private fun frame(state: CompanionPackExportState, positiveRes: Int = R.string.dialog_button_next_step, back: Boolean = true): MaterialDialog.Builder =
        MaterialDialog.Builder(activity)
            .title(title(state.step))
            .widgetThemeColor()
            .canceledOnTouchOutside(false)
            .positiveText(positiveRes)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .also { if (back && state.step.previous != null) it.neutralText(R.string.dialog_button_back).neutralColorRes(R.color.dialog_button_default) }

    /** Shows [builder] (published to the host for tests) and returns the pressed button. */
    private suspend fun show(builder: MaterialDialog.Builder, onShow: (MaterialDialog) -> Unit = {}): DialogAction? =
        builder.showListener {
            val dialog = it as MaterialDialog
            host.shownDialog = dialog
            onShow(dialog)
        }.showAndAwait().also { host.shownDialog = null }

    /** The state after a pressed button: positive [onPositive], "Back" the previous step, anything else ends. */
    private fun navigate(action: DialogAction?, current: CompanionPackExportState, onPositive: () -> CompanionPackExportState?): CompanionPackExportState? =
        when (action) {
            DialogAction.POSITIVE -> onPositive()
            DialogAction.NEUTRAL -> current.step.previous?.let { back(current, it) }
            else -> null
        }

    private fun back(state: CompanionPackExportState, step: Step): CompanionPackExportState = when (step) {
        // Back into the settings: their page again (the archive is written again when it is left).
        Step.SETTINGS -> state.copy(step = step, settings = state.settings.copy(step = SettingsWizardState.Step.PICK_CATEGORIES))
        else -> state.copy(step = step, locationRequested = false, document = if (step == Step.NAME) null else state.document)
    }

    private fun next(state: CompanionPackExportState): CompanionPackExportState? = state.step.next?.let { state.copy(step = it) }

    private fun estimateText(facts: CompanionExportFacts, state: CompanionPackExportState): String =
        activity.getString(R.string.companion_export_estimate, CompanionExportText.size(facts.estimate(state)))

    private fun page(): DialogCompanionExportPageBinding = DialogCompanionExportPageBinding.inflate(LayoutInflater.from(activity)).also { binding ->
        WizardUi.tintLoadingProgress(binding.companionPageProgress)
        binding.companionPageList.layoutManager = LinearLayoutManager(activity)
        binding.companionPageList.itemAnimator = null
    }

    private fun showList(binding: DialogCompanionExportPageBinding, empty: CharSequence?) {
        binding.companionPageProgress.isVisible = false
        binding.companionPageList.isVisible = empty == null
        binding.companionPageEmpty.isVisible = empty != null
        binding.companionPageEmpty.text = empty
    }

    /* 1. Plugins (P2.1, D3 / D4, T7). zh-CN: 插件. */

    private suspend fun plugins(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState? {
        val offered = facts.plugins.plugins
        val names = offered.map { it.packageName }
        var current = state.copy(
            plugins = state.plugins?.let { CompanionPackExportState.normalizePlugins(it, names, facts::embeddable) }
                ?: CompanionPackExportState.initialPlugins(names, facts::embeddable),
        )
        host.exportState = current
        val binding = page()
        val adapter = CompanionExportRowAdapter(activity)
        binding.companionPageList.adapter = adapter
        binding.companionPageHint.setText(R.string.companion_export_plugins_hint)
        showList(binding, if (offered.isEmpty()) activity.getString(R.string.companion_export_plugins_empty) else null)

        fun publish(plugins: Map<String, Mode>) {
            current = current.copy(plugins = plugins)
            host.exportState = current
        }

        lateinit var render: () -> Unit

        fun toggle(plugin: CompanionPluginCollector.Plugin) {
            val plugins = LinkedHashMap(current.plugins.orEmpty())
            if (plugin.packageName in plugins) plugins.remove(plugin.packageName) else plugins[plugin.packageName] = if (plugin.embeddable) Mode.EMBED else Mode.MANIFEST
            publish(CompanionPackExportState.normalizePlugins(plugins, names, facts::embeddable))
            render()
        }

        fun switchMode(plugin: CompanionPluginCollector.Plugin) {
            val plugins = LinkedHashMap(current.plugins.orEmpty())
            val mode = plugins[plugin.packageName] ?: return
            plugins[plugin.packageName] = if (mode == Mode.EMBED) Mode.MANIFEST else Mode.EMBED
            publish(CompanionPackExportState.normalizePlugins(plugins, names, facts::embeddable))
            render()
        }

        render = {
            val ticked = current.plugins.orEmpty()
            adapter.submit(offered.map { plugin ->
                val mode = ticked[plugin.packageName]
                CompanionExportRow(
                    key = plugin.packageName,
                    title = plugin.installed.title,
                    subtitle = pluginSubtitle(plugin),
                    check = if (mode != null) Check.ALL else Check.NONE,
                    mode = mode?.let { activity.getString(if (it == Mode.EMBED) R.string.companion_export_plugin_embed else R.string.companion_export_plugin_manifest) },
                    onClick = { toggle(plugin) },
                    onMode = if (mode != null && plugin.embeddable) ({ switchMode(plugin) }) else null,
                )
            })
            val installer = offered.firstOrNull { it.isInstaller }
            val notice = when {
                offered.isEmpty() -> null
                installer == null -> activity.getString(R.string.companion_export_installer_missing)
                installer.packageName !in ticked -> activity.getString(R.string.companion_export_installer_unticked)
                else -> null
            }
            binding.companionPageNotice.isVisible = notice != null
            binding.companionPageNoticeText.text = notice
            binding.companionPageNoticeAction.isVisible = installer != null && installer.packageName !in ticked
            binding.companionPageNoticeAction.setText(R.string.companion_export_installer_tick)
            binding.companionPageNoticeAction.setOnClickListener { installer?.let { toggle(it) } }
            binding.companionPageEstimate.text = estimateText(facts, current)
        }
        binding.companionPageSelectAll.isVisible = offered.isNotEmpty()
        binding.companionPageDeselectAll.isVisible = offered.isNotEmpty()
        binding.companionPageSelectAll.setOnClickListener {
            publish(CompanionPackExportState.normalizePlugins(names.associateWith { current.plugins?.get(it) ?: Mode.EMBED }, names, facts::embeddable))
            render()
        }
        binding.companionPageDeselectAll.setOnClickListener {
            publish(emptyMap())
            render()
        }
        render()
        val action = show(frame(current).customView(binding.root, false))
        return navigate(action, current) { next(current) }
    }

    private fun pluginSubtitle(plugin: CompanionPluginCollector.Plugin): String {
        val installed = plugin.installed
        val parts = mutableListOf(installed.versionName.ifBlank { installed.versionCode.toString() })
        if (installed.apkSizeBytes > 0) parts += CompanionExportText.size(installed.apkSizeBytes)
        installed.abis?.takeIf { it.isNotEmpty() }?.let { parts += it.joinToString(", ") }
        val line = parts.joinToString("  /  ")
        return when (plugin.block) {
            CompanionPluginCollector.Block.SPLIT -> line + "\n" + activity.getString(R.string.companion_export_plugin_split)
            CompanionPluginCollector.Block.UNREADABLE -> line + "\n" + activity.getString(R.string.companion_export_plugin_unreadable)
            null -> line
        }
    }

    /* 2. Settings (T4): the steps of the settings export, nested. zh-CN: 设置: 嵌套的设置导出步骤. */

    /** A step that is never shown: it only marks the way out of the settings steps. */
    private class Edge(id: SettingsWizardState.Step) : SettingsWizardStep(id) {
        override suspend fun run(wizard: SettingsWizard, state: SettingsWizardState): SettingsWizardState? = null
    }

    private inner class SettingsSteps(host: SettingsWizardHost) : SettingsWizard(host) {
        override val titleRes: Int = R.string.companion_export_title_settings
        override val steps: List<SettingsWizardStep> = listOf(
            Edge(BEFORE),
            SettingsCategoryPickerStep(R.string.companion_export_settings_hint),
            SettingsExportWizard.PasswordStep(),
            Edge(AFTER),
        )
    }

    private suspend fun settings(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState? {
        var current = state
        val proxy = object : SettingsWizardHost {
            override val hostActivity get() = activity
            override var wizardState: SettingsWizardState?
                get() = current.settings
                set(value) {
                    if (value != null) {
                        current = current.copy(settings = value)
                        host.exportState = current
                    }
                }

            override fun requestDocument(fileName: String) = throw UnsupportedOperationException()
            override fun requestOpenDocument() = throw UnsupportedOperationException()
            override suspend fun awaitDocument(): Uri? = null
        }
        val wizard = SettingsSteps(proxy)
        var settings = current.settings.let { if (it.step == BEFORE || it.step == AFTER || it.step == SettingsWizardState.Step.FAILED) it.copy(step = SettingsWizardState.Step.PICK_CATEGORIES) else it }
        while (true) {
            proxy.wizardState = settings
            when (settings.step) {
                BEFORE -> return current.copy(step = Step.PLUGINS, settings = settings.copy(step = SettingsWizardState.Step.PICK_CATEGORIES))
                AFTER -> {
                    val written = writeSettings(current, settings) ?: return current.copy(settings = settings.copy(step = SettingsWizardState.Step.PICK_CATEGORIES))
                    return when (written) {
                        is SettingsWrite.Again -> current.copy(settings = settings.copy(step = SettingsWizardState.Step.SET_PASSWORD, password = null))
                        is SettingsWrite.Done -> current.copy(step = Step.PERMISSIONS, settings = settings.copy(step = SettingsWizardState.Step.PICK_CATEGORIES), settingsPart = written.part)
                    }
                }
                SettingsWizardState.Step.FAILED -> {
                    ViewUtils.showToast(activity, SettingsTransferMessages.failureText(activity, settings.failure ?: SettingsWizardState.Failure.IO, settings.failureDetail), true)
                    return current.copy(step = Step.PLUGINS, settings = settings.copy(step = SettingsWizardState.Step.PICK_CATEGORIES, failure = null, failureDetail = null))
                }
                else -> {
                    val step = wizard.steps.firstOrNull { it.id == settings.step } ?: return null
                    host.shownDialog = null
                    settings = step.run(wizard, settings) ?: return null
                }
            }
        }
    }

    private sealed class SettingsWrite {
        data class Done(val part: CompanionPackExportState.SettingsPart?) : SettingsWrite()

        /** The password is not in this process any more (it ended meanwhile): ask again. */
        data object Again : SettingsWrite()
    }

    /**
     * Writes the settings archive of [settings] to the cache behind a progress dialog (null part for an empty
     * selection); null after a failure, which is shown first.
     */
    private suspend fun writeSettings(state: CompanionPackExportState, settings: SettingsWizardState): SettingsWrite? {
        val target = File(CompanionPackExportFragment.cacheDir(activity), SETTINGS_FILE)
        if (settings.selected.isEmpty() && settings.selectedPlugins.isEmpty()) {
            target.delete()
            return SettingsWrite.Done(null)
        }
        val password = settings.password?.let { SettingsPasswords.find(it) ?: return SettingsWrite.Again }
        val progress = MaterialDialog.Builder(activity)
            .title(title(state.step))
            .content(R.string.companion_export_settings_writing)
            .progress(true, 0)
            .widgetThemeColor()
            .cancelable(false)
            .show()
        return try {
            val context = activity.applicationContext
            val part = withContext(Dispatchers.IO) { writeSettingsArchive(context, target, settings, password) }
            SettingsWrite.Done(part)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            progress.dismiss()
            show(
                MaterialDialog.Builder(activity)
                    .title(title(state.step))
                    .content(activity.getString(R.string.companion_export_failure_settings, SettingsTransferMessages.failureText(activity, SettingsWizardState.Failure.of(e), e.message ?: e.javaClass.simpleName)))
                    .widgetThemeColor()
                    .positiveText(R.string.dialog_button_back)
                    .positiveColorRes(R.color.dialog_button_default),
            )
            null
        } finally {
            progress.dismiss()
        }
    }

    /* 3. Permissions (P2.2, D14). zh-CN: 权限. */

    private suspend fun permissions(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState? {
        val rows = facts.permissionRows
        var current = state.copy(
            permissions = state.permissions ?: CompanionPermissionCollector.preselect(rows),
            accessibility = state.accessibility ?: facts.accessibility,
        )
        host.exportState = current
        val binding = page()
        val adapter = CompanionExportRowAdapter(activity)
        binding.companionPageList.adapter = adapter
        binding.companionPageHint.setText(R.string.companion_export_permissions_hint)
        showList(binding, null)
        var unfolded = rows.any { !it.visible && it.id in current.permissions.orEmpty() }

        lateinit var render: () -> Unit

        fun publish(permissions: List<String>, accessibility: Boolean = current.accessibility == true) {
            current = current.copy(permissions = permissions, accessibility = accessibility)
            host.exportState = current
            render()
        }

        fun row(row: CompanionPermissionCollector.Row): CompanionExportRow {
            val entry = PermissionWizardEntry.fromId(row.id)
            val ticked = row.id in current.permissions.orEmpty()
            return CompanionExportRow(
                key = row.id,
                title = entry?.let { activity.getString(it.titleRes) } ?: row.id,
                subtitle = activity.getString(
                    when {
                        !row.visible -> R.string.companion_export_permission_hidden
                        row.granted -> R.string.companion_export_permission_granted
                        else -> R.string.companion_export_permission_not_granted
                    },
                ),
                check = if (ticked) Check.ALL else Check.NONE,
                onClick = { publish(CompanionPermissionCollector.toggled(rows, current.permissions.orEmpty(), row.id)) },
            )
        }

        render = {
            val visible = rows.filter { it.visible }
            val hidden = rows.filterNot { it.visible }
            val list = mutableListOf<CompanionExportRow>()
            list += CompanionExportRow(
                key = "accessibility",
                title = activity.getString(R.string.companion_export_accessibility),
                subtitle = activity.getString(if (facts.accessibility) R.string.companion_export_accessibility_on else R.string.companion_export_accessibility_off),
                check = if (current.accessibility == true) Check.ALL else Check.NONE,
                onClick = { publish(current.permissions.orEmpty(), current.accessibility != true) },
            )
            visible.forEach { list += row(it) }
            if (hidden.isNotEmpty()) {
                val ticked = hidden.count { it.id in current.permissions.orEmpty() }
                list += CompanionExportRow(
                    key = "fold",
                    title = activity.getString(R.string.companion_export_permissions_other, hidden.size),
                    subtitle = activity.getString(R.string.companion_export_permissions_other_summary, ticked),
                    chevron = if (unfolded) R.drawable.ic_expand_less_black_48dp else R.drawable.ic_expand_more_black_48dp,
                    onClick = {
                        unfolded = !unfolded
                        render()
                    },
                )
                if (unfolded) hidden.forEach { list += row(it) }
            }
            adapter.submit(list)
            binding.companionPageEstimate.text = estimateText(facts, current)
        }
        binding.companionPageSelectAll.isVisible = true
        binding.companionPageDeselectAll.isVisible = true
        binding.companionPageSelectAll.setOnClickListener { publish(rows.map { it.id }, true) }
        binding.companionPageDeselectAll.setOnClickListener { publish(emptyList(), false) }
        render()
        val action = show(frame(current).customView(binding.root, false))
        return navigate(action, current) { next(current) }
    }

    /* 4. Files (P2.3). zh-CN: 文件. */

    private suspend fun files(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState? = coroutineScope {
        var current = state
        val root = CompanionExportSources.workingDirectory()
        val rootName = activity.getString(R.string.companion_export_files_root)
        val binding = page()
        val adapter = CompanionExportRowAdapter(activity)
        binding.companionPageList.adapter = adapter
        binding.companionPageHint.setText(R.string.companion_export_files_hint)
        binding.companionPagePath.isVisible = true
        binding.companionPageSummary.isVisible = true
        var dir = ""
        var counting: Job? = null
        var ready = true
        var over = false
        var dialog: MaterialDialog? = null

        fun updateButton() {
            dialog?.getActionButton(DialogAction.POSITIVE)?.isEnabled = ready && !over
        }

        // Counts the files of the selection off the main thread; "Next" waits for it.
        fun count() {
            counting?.cancel()
            val selection = current.files
            if (selection.isEmpty()) {
                current = current.copy(filesCount = 0, filesBytes = 0)
                host.exportState = current
                ready = true
                over = false
                binding.companionPageSummary.setText(R.string.companion_export_files_none)
                binding.companionPageEstimate.text = estimateText(facts, current)
                updateButton()
                return
            }
            ready = false
            updateButton()
            binding.companionPageSummary.setText(R.string.companion_export_files_counting)
            counting = launch {
                val result = runInterruptible(Dispatchers.IO) { CompanionFileSelection.resolve(root, selection) }
                current = current.copy(filesCount = result.count, filesBytes = result.bytes)
                host.exportState = current
                over = result.overLimit
                ready = true
                binding.companionPageSummary.text = buildString {
                    append(activity.getString(R.string.companion_export_files_selected, result.count, CompanionExportText.size(result.bytes)))
                    if (result.rejected.isNotEmpty()) append('\n').append(activity.getString(R.string.companion_export_files_rejected, result.rejected.size))
                    if (result.overLimit) append('\n').append(activity.getString(R.string.companion_export_files_over_limit, CompanionFileSelection.MAX_FILES))
                }
                binding.companionPageEstimate.text = estimateText(facts, current)
                updateButton()
            }
        }

        lateinit var browse: (String) -> Unit

        fun toggle(path: String) {
            current = current.copy(files = CompanionFileSelection.toggle(root, current.files, path))
            host.exportState = current
            browse(dir)
            count()
        }

        browse = { path ->
            launch {
                val node = CompanionFileSelection.find(root, path)
                val children = withContext(Dispatchers.IO) { node?.let { CompanionFileSelection.children(it, path) } }
                if (children == null && path.isNotEmpty()) {
                    dir = path.substringBeforeLast('/', "")
                    browse(dir)
                    return@launch
                }
                dir = path
                binding.companionPagePath.text = (listOf(rootName) + path.split('/').filter { it.isNotEmpty() }).joinToString("  /  ")
                if (children == null) {
                    showList(binding, activity.getString(R.string.companion_export_files_unreadable))
                    return@launch
                }
                val rows = mutableListOf<CompanionExportRow>()
                if (path.isNotEmpty()) {
                    rows += CompanionExportRow(
                        key = "..",
                        title = activity.getString(R.string.companion_export_files_up),
                        icon = R.drawable.ic_chevron_left_black_48dp,
                        tintIcon = true,
                        onClick = { browse(path.substringBeforeLast('/', "")) },
                    )
                }
                children.forEach { child ->
                    val childPath = CompanionFileSelection.join(path, child.name)
                    val check = CompanionFileSelection.check(current.files, childPath)
                    rows += if (child.isDirectory) {
                        CompanionExportRow(
                            key = childPath,
                            title = child.name,
                            icon = R.drawable.ic_folder_yellow_100px,
                            chevron = R.drawable.ic_chevron_right_black_48dp,
                            check = check,
                            onClick = { browse(childPath) },
                            onCheck = { toggle(childPath) },
                        )
                    } else {
                        CompanionExportRow(
                            key = childPath,
                            title = child.name,
                            subtitle = if (child.isSymlink) activity.getString(R.string.companion_export_files_symlink) else CompanionExportText.size(child.length),
                            icon = R.drawable.ic_insert_drive_file_black_48dp,
                            tintIcon = true,
                            check = check,
                            enabled = !child.isSymlink,
                            onClick = { toggle(childPath) },
                            onCheck = { toggle(childPath) },
                        )
                    }
                }
                showList(binding, if (rows.isEmpty()) activity.getString(R.string.companion_export_files_empty) else null)
                adapter.submit(rows)
            }
        }
        browse("")
        count()
        val action = show(frame(current).customView(binding.root, false)) {
            dialog = it
            updateButton()
        }
        coroutineContext.cancelChildren()
        navigate(action, current) { next(current) }
    }

    /* 5. AutoJs6 package (T18). zh-CN: AutoJs6 安装包. */

    private suspend fun hostPackage(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState? {
        val apk = facts.host
        var current = state.copy(includeHost = state.includeHost && apk.carriable)
        host.exportState = current
        val binding = DialogCompanionExportFormBinding.inflate(LayoutInflater.from(activity))
        binding.companionFormHint.isVisible = true
        binding.companionFormHint.setText(R.string.companion_export_host_hint)
        binding.companionFormToggle.isVisible = true
        binding.companionFormToggleText.setText(R.string.companion_export_host_include)

        fun render() {
            binding.companionFormToggleCheck.isChecked = current.includeHost
            binding.companionFormToggle.isEnabled = apk.carriable
            binding.companionFormToggle.alpha = if (apk.carriable) 1f else 0.5f
            CompanionExportText.facts(
                binding.companionFormFacts,
                listOf(
                    activity.getString(R.string.companion_export_label_version) to "${apk.versionName} (${apk.versionCode})",
                    activity.getString(R.string.companion_export_label_size) to if (apk.sizeBytes > 0) CompanionExportText.size(apk.sizeBytes) else "-",
                    activity.getString(R.string.companion_export_label_abis) to apk.abis.joinToString(", ").ifEmpty { "-" },
                    activity.getString(R.string.companion_export_label_estimate) to CompanionExportText.size(facts.estimate(current)),
                ),
            )
            binding.companionFormNote.isVisible = !apk.carriable
            binding.companionFormNote.setText(R.string.companion_export_host_split)
        }
        binding.companionFormToggle.setOnClickListener {
            if (!apk.carriable) return@setOnClickListener
            current = current.copy(includeHost = !current.includeHost)
            host.exportState = current
            render()
        }
        render()
        val action = show(frame(current).customView(binding.root, true))
        return navigate(action, current) { next(current) }
    }

    /* 6. Name and location. zh-CN: 名称与保存位置. */

    private fun summary(facts: CompanionExportFacts, state: CompanionPackExportState): List<Pair<CharSequence, CharSequence>> {
        val none = activity.getString(R.string.companion_export_value_none)
        val permissions = CompanionPermissionCollector.toManifest(facts.permissionRows, state.permissions.orEmpty(), state.accessibility == true)
        return listOf(
            activity.getString(R.string.companion_export_part_plugins) to
                if (state.plugins.isNullOrEmpty()) none else activity.getString(R.string.companion_export_value_plugins, state.embedded.size, state.manifestOnly.size),
            activity.getString(R.string.companion_export_part_settings) to (state.settingsPart?.let {
                activity.getString(R.string.companion_export_value_settings, it.categories, it.plugins) +
                    if (it.passwordSlot) "\n" + activity.getString(R.string.companion_export_value_settings_password) else ""
            } ?: none),
            activity.getString(R.string.companion_export_part_permissions) to (permissions?.let {
                activity.getString(if (it.accessibilityService) R.string.companion_export_value_permissions_a11y else R.string.companion_export_value_permissions, it.entries.size)
            } ?: none),
            activity.getString(R.string.companion_export_part_files) to
                if (state.files.isEmpty()) none else activity.getString(R.string.companion_export_value_files, state.filesCount, CompanionExportText.size(state.filesBytes)),
            activity.getString(R.string.companion_export_part_host) to
                if (state.includeHost && facts.host.carriable) activity.getString(R.string.companion_export_value_host, facts.host.versionName) else none,
            activity.getString(R.string.companion_export_label_estimate) to CompanionExportText.size(facts.estimate(state)),
        )
    }

    private fun isEmpty(facts: CompanionExportFacts, state: CompanionPackExportState): Boolean =
        state.plugins.isNullOrEmpty() && state.settingsPart == null && state.files.isEmpty() && !(state.includeHost && facts.host.carriable) &&
            CompanionPermissionCollector.toManifest(facts.permissionRows, state.permissions.orEmpty(), state.accessibility == true) == null

    private suspend fun name(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState? {
        var current = state.copy(locationRequested = false, document = null)
        host.exportState = current
        val binding = DialogCompanionExportFormBinding.inflate(LayoutInflater.from(activity))
        binding.companionFormNameLayout.isVisible = true
        DialogWidgetColors.tint(binding.companionFormNameLayout)
        binding.companionFormName.setText(current.name)
        binding.companionFormName.doAfterTextChanged {
            current = current.copy(name = it?.toString().orEmpty().take(CompanionPackExportState.MAX_NAME_LENGTH))
            host.exportState = current
        }
        CompanionExportText.facts(binding.companionFormFacts, summary(facts, current))
        val empty = isEmpty(facts, current)
        binding.companionFormNote.isVisible = true
        binding.companionFormNote.setText(if (empty) R.string.companion_export_empty else R.string.companion_export_name_note)
        val action = show(frame(current, R.string.companion_export_choose_location).customView(binding.root, true)) {
            it.getActionButton(DialogAction.POSITIVE).isEnabled = !empty
        }
        return navigate(action, current) { current.copy(step = Step.LOCATION) }
    }

    /**
     * No dialog of its own: the request is recorded before the system page opens, so a recreated page waits for the
     * result instead of opening another one. Canceling it returns to the name page.
     */
    private suspend fun location(state: CompanionPackExportState): CompanionPackExportState? {
        if (state.document != null) return state.copy(step = Step.WRITE)
        var current = state
        if (!current.locationRequested) {
            current = current.copy(locationRequested = true)
            host.exportState = current
            try {
                host.requestDocument(CompanionPackExportState.defaultFileName(STAMP.format(java.time.Instant.now().atZone(ZoneId.systemDefault()))))
            } catch (e: ActivityNotFoundException) {
                return current.copy(step = Step.FAILED, failure = Failure.IO, failureDetail = e.message ?: e.javaClass.simpleName, locationRequested = false)
            }
        }
        val uri = host.awaitDocument()
        if (uri == null) {
            ViewUtils.showToast(activity, R.string.companion_export_location_canceled, true)
            return current.copy(step = Step.NAME, locationRequested = false)
        }
        return current.copy(step = Step.WRITE, document = uri.toString())
    }

    /* Write (P2.5). zh-CN: 写出. */

    private suspend fun write(state: CompanionPackExportState, facts: CompanionExportFacts): CompanionPackExportState {
        val document = state.document?.let(Uri::parse) ?: return state.copy(step = Step.NAME, locationRequested = false)
        val context = activity.applicationContext
        val userCancelled = AtomicBoolean(false)
        val job = currentCoroutineContext()[Job]
        val measuring = activity.getString(R.string.companion_export_writing_measure)
        val writing = activity.getString(R.string.companion_export_writing_write)
        val dialog = MaterialDialog.Builder(activity)
            .title(title(state.step))
            .content(measuring)
            .progress(false, PROGRESS_MAX, false)
            .widgetThemeColor()
            .cancelable(false)
            .autoDismiss(false)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ ->
                userCancelled.set(true)
                d.setContent(R.string.companion_export_cancelling)
                d.getActionButton(DialogAction.NEGATIVE).isEnabled = false
            }
            .showListener { host.shownDialog = it as MaterialDialog }
            .show()
        var lastPermille = -1
        var lastHalf = 0
        val progress = object : CompanionPackProgress {
            override fun isCancelled(): Boolean = userCancelled.get() || job?.isActive == false

            override fun onProgress(done: Long, total: Long) {
                if (total <= 0) return
                val permille = (done * PROGRESS_MAX / total).toInt().coerceIn(0, PROGRESS_MAX)
                if (permille == lastPermille) return
                lastPermille = permille
                val half = if (done * 2 >= total) 2 else 1
                val changed = half != lastHalf
                lastHalf = half
                activity.runOnUiThread {
                    if (!userCancelled.get() && changed) dialog.setContent(if (half == 1) measuring else writing)
                    dialog.setProgress(permille)
                }
            }
        }
        try {
            val createdAt = SettingsArchive.exportTime(System.currentTimeMillis())
            val outcome = withContext(Dispatchers.IO) {
                val files = if (state.files.isEmpty()) null else CompanionFileSelection.resolve(CompanionExportSources.workingDirectory(), state.files)
                val draft = CompanionPackExporter.draft(state, facts, createdAt, CompanionExportSources.device(), files)
                CompanionPackExporter.write(context, document, draft, facts.estimate(state), progress) { userCancelled.get() || job?.isActive != false }
            }
            currentCoroutineContext().ensureActive()
            return when (outcome) {
                is CompanionPackExporter.Outcome.Written -> state.copy(
                    step = Step.DONE,
                    written = CompanionPackExporter.written(CompanionPackExporter.displayName(context, document), outcome.bytes, outcome.manifest),
                )
                is CompanionPackExporter.Outcome.Failed -> state.copy(
                    step = Step.FAILED,
                    // Kept only to name a document that could not be deleted.
                    document = if (outcome.deleted) null else state.document,
                    locationRequested = false,
                    failure = outcome.failure,
                    incompleteDeleted = outcome.deleted,
                    failureDetail = when (outcome.failure) {
                        Failure.NO_SPACE -> if (outcome.free > 0) "${CompanionExportText.size(outcome.needed)}|${CompanionExportText.size(outcome.free)}" else null
                        else -> outcome.detail
                    },
                )
            }
        } finally {
            dialog.dismiss()
            host.shownDialog = null
        }
    }

    /* Done and failed pages. zh-CN: 完成页与失败页. */

    private suspend fun done(state: CompanionPackExportState): CompanionPackExportState? {
        val written = state.written ?: return null
        val binding = DialogCompanionExportFormBinding.inflate(LayoutInflater.from(activity))
        val none = activity.getString(R.string.companion_export_value_none)
        CompanionExportText.facts(
            binding.companionFormFacts,
            listOf(
                activity.getString(R.string.companion_export_label_file) to written.fileName,
                activity.getString(R.string.companion_export_label_size) to CompanionExportText.size(written.bytes),
                activity.getString(R.string.companion_export_part_plugins) to
                    if (written.embedded + written.manifestOnly == 0) none else activity.getString(R.string.companion_export_value_plugins, written.embedded, written.manifestOnly),
                activity.getString(R.string.companion_export_part_settings) to
                    if (written.categories + written.pluginSettings == 0) none else activity.getString(R.string.companion_export_value_settings, written.categories, written.pluginSettings),
                activity.getString(R.string.companion_export_part_permissions) to when {
                    written.permissions == 0 && !written.accessibility -> none
                    written.accessibility -> activity.getString(R.string.companion_export_value_permissions_a11y, written.permissions)
                    else -> activity.getString(R.string.companion_export_value_permissions, written.permissions)
                },
                activity.getString(R.string.companion_export_part_files) to
                    if (written.files == 0) none else activity.getString(R.string.companion_export_value_files, written.files, CompanionExportText.size(written.filesBytes)),
                activity.getString(R.string.companion_export_part_host) to if (written.host) activity.getString(R.string.companion_export_value_included) else none,
            ),
        )
        binding.companionFormNote.isVisible = state.settingsPart?.sealed == true
        binding.companionFormNote.setText(if (state.settingsPart?.passwordSlot == true) R.string.companion_export_done_sealed_password else R.string.companion_export_done_sealed)
        show(
            MaterialDialog.Builder(activity)
                .title(R.string.companion_export_done_title)
                .customView(binding.root, true)
                .widgetThemeColor()
                .canceledOnTouchOutside(false)
                .positiveText(R.string.text_done)
                .positiveColorRes(R.color.dialog_button_attraction),
        )
        return null
    }

    private suspend fun failed(state: CompanionPackExportState): CompanionPackExportState? {
        val detail = state.failureDetail.orEmpty()
        val text = when (state.failure ?: Failure.IO) {
            Failure.CANCELLED -> activity.getString(R.string.companion_export_failure_cancelled)
            Failure.NO_SPACE -> detail.split('|').takeIf { it.size == 2 }?.let { activity.getString(R.string.companion_export_failure_no_space, it[0], it[1]) }
                ?: activity.getString(R.string.companion_export_failure_no_space_unknown)
            Failure.TOO_LARGE -> activity.getString(R.string.companion_export_failure_too_large)
            Failure.SOURCE_CHANGED -> activity.getString(R.string.companion_export_failure_changed, detail)
            Failure.SETTINGS -> activity.getString(R.string.companion_export_failure_settings, detail)
            Failure.INVALID -> activity.getString(R.string.companion_export_failure_invalid, detail)
            Failure.IO -> activity.getString(R.string.companion_export_failure_io, detail)
        } + "\n\n" + when {
            state.incompleteDeleted -> activity.getString(R.string.companion_export_failure_deleted)
            else -> activity.getString(
                R.string.companion_export_failure_not_deleted,
                state.document?.let { CompanionPackExporter.displayName(activity, Uri.parse(it)) }.orEmpty(),
            )
        }
        val action = show(
            MaterialDialog.Builder(activity)
                .title(if (state.failure == Failure.CANCELLED) R.string.companion_export_cancelled_title else R.string.companion_export_failed_title)
                .content(text)
                .widgetThemeColor()
                .canceledOnTouchOutside(false)
                .positiveText(R.string.dialog_button_close)
                .positiveColorRes(R.color.dialog_button_default)
                .neutralText(R.string.dialog_button_back)
                .neutralColorRes(R.color.dialog_button_attraction),
        )
        return if (action == DialogAction.NEUTRAL) state.copy(step = Step.NAME, failure = null, failureDetail = null, document = null, locationRequested = false) else null
    }

    companion object {

        private const val PROGRESS_MAX = 1000
        private const val SETTINGS_FILE = "settings.zip"
        private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

        /** Marks the way back out of the settings steps. zh-CN: 标记从设置步骤返回. */
        private val BEFORE = SettingsWizardState.Step.CHOOSE_FILE

        /** Marks the way forward out of the settings steps. zh-CN: 标记从设置步骤前进. */
        private val AFTER = SettingsWizardState.Step.WRITE

        /**
         * The state a new wizard starts with: the first page, the settings with the selection the settings export
         * remembers (`MiscStateKeys.SETTINGS_EXPORT_CATEGORIES`) or its default.
         * zh-CN: 新向导的初始状态: 第一页, 设置部分使用设置导出记住的勾选或其默认勾选.
         */
        @JvmStatic
        fun initialState(): CompanionPackExportState = CompanionPackExportState(
            settings = SettingsExportWizard.initialState(MiscStateKeys.SETTINGS_EXPORT_CATEGORIES.storedOrNull()),
        )

        /**
         * Writes the settings archive of [settings] to [target] as the settings export does (`SettingsExporter`), and
         * returns its summary for `pack.json`; deletes [target] and rethrows when that fails. Runs on a background
         * thread; device scripts call it too.
         * zh-CN: 与设置导出相同地 (`SettingsExporter`) 把 [settings] 的设置归档写到 [target], 返回其在 `pack.json` 中的摘要; 失败时删除 [target]
         * 并重新抛出. 在后台线程调用; 设备脚本同样调用它.
         */
        @JvmStatic
        fun writeSettingsArchive(
            context: android.content.Context,
            target: File,
            settings: SettingsWizardState,
            password: SettingsPassword?,
        ): CompanionPackExportState.SettingsPart {
            target.parentFile?.mkdirs()
            try {
                val now = System.currentTimeMillis()
                val categories = settings.selected.mapNotNull(SettingCategory::ofIdOrNull)
                val snapshot = SettingsSnapshot.capture(categories)
                val collected = SettingsExporter.collectPlugins(settings.selectedPlugins)
                val files = PluginSettingsCollector.files(collected)
                val key = if (categories.any { it.sensitive } || files.any { it.sensitive }) AndroidSettingsKeys.device(context) else null
                val data = SettingsExporter.dataFiles(context, categories, settings.refine, now)
                val manifest = FileOutputStream(target).use {
                    SettingsExporter.write(it, snapshot, now, SettingsExporter.host(context), SettingsExporter.device(), key = key, password = password, data = data, plugins = files)
                }
                val sealed = manifest.categories.any { it.sensitive } || manifest.plugins.any { it.sensitive }
                return CompanionPackExportState.SettingsPart(
                    file = target.path,
                    bytes = target.length(),
                    categories = manifest.categories.size,
                    plugins = manifest.plugins.size,
                    sealed = sealed,
                    passwordSlot = sealed && password != null,
                )
            } catch (e: Exception) {
                target.delete()
                throw e
            }
        }
    }
}
