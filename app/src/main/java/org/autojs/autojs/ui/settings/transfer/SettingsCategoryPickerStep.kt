package org.autojs.autojs.ui.settings.transfer

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.SettingsRegistry
import org.autojs.autojs.core.pref.archive.SettingsPassword
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import org.autojs.autojs.core.pref.data.SettingsDataCapture
import org.autojs.autojs.core.pref.data.SettingsDataEntries
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.plugin.PluginSettingsCollector
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState.Failure
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState.Kind
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.ui.wizard.WizardUi.showAndAwait
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogSettingsCategoryPickerBinding
import org.autojs.autojs6.databinding.DialogSettingsPasswordBinding
import org.autojs.autojs6.databinding.SettingsCategoryPickerHeaderBinding
import org.autojs.autojs6.databinding.SettingsCategoryPickerItemBinding
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * The category step of the export, the import and the reset wizard (docs/settings/ROADMAP.md T10, D2 / D6 / D11): the rows of
 * [SettingsCategoryChoices] in page order, each with the number of its entries (the current settings for the export,
 * the manifest for the import), and "Select all" / "Deselect all" / "Invert selection" at the bottom (as in IDEA). The
 * import lists only the categories of the file (P7.5) and disables the credentials sealed for another device (D23);
 * when they have a password slot, tapping the row asks for the password and ticks them once it opens them (P7.7, the
 * password stays in [SettingsPasswords]). Ticking `credentials` for an export asks once
 * per wizard run (D2). The data categories show a "Refine..." entry that opens their detail page (P10.2): their
 * entries, all ticked at first ([SettingsWizardState.refine] keeps a choice of some of them; none unticks the
 * category, some tick it); a reset cannot tick `other` and the data categories (P8.1). Every change of the selection
 * is published to the host at once, so it survives the recreation of the page;
 * "Next" of the export remembers it without `credentials` ([MiscStateKeys.SETTINGS_EXPORT_CATEGORIES], appendix C Q28).
 * The rows are loaded off the main thread; a file that cannot be read any more ends the step at the failure page.
 *
 * The export lists the official plugins after the categories under "Official plugins" (T26, P16.3): the plugins
 * [SettingsRegistry.pluginSettingsProviders] discovers export once while the step loads ([PluginSettingsCollector]), each
 * row with the application label and the number of entries of its document. They start ticked except sensitive ones
 * (D25), which ask the D2 warning when ticked (once per plugin and wizard run, [SettingsWizardState.pluginsConfirmed]);
 * a plugin whose call failed is greyed out with the reason. "Next" waits for the plugin rows too and remembers the
 * unticked plugins that are not sensitive with the categories ([SettingsPluginSelection.toRemember], appendix C Q57).
 * The export of a companion pack (docs/companion/ROADMAP.md P2.4) passes [optionalHintRes]: an empty selection is allowed
 * there (the pack then carries no settings), the hint is that text, and the selection is not remembered.
 * "Select all" / "Deselect all" / "Invert selection" cover the plugin rows as well. The import lists the plugins of the
 * file the same way (P16.4, D19) with the entries of the manifest ([SettingsImporter.pluginChoices]): sensitive ones
 * start unticked like `credentials`, a plugin without a settings provider on this device now says so and can be ticked
 * (the import offers to install or enable it, D29), and a sealed plugin with a password slot asks for the password of
 * the file like the credentials.
 *
 * zh-CN: 导出, 导入与恢复默认向导的分类步骤 (ROADMAP T10, D2 / D6 / D11): 按页面顺序列出 [SettingsCategoryChoices] 的行, 每项显示条目数 (导出为当前
 * 设置, 导入为 manifest 的记录), 底部为 "全选" / "全不选" / "反选" (与 IDEA 一致). 导入只列出文件中的分类 (P7.5), 以其他设备密钥
 * 加密的凭据不可勾选 (D23); 带口令槽时点击该行询问口令, 口令正确后勾选 (P7.7, 口令保存在 [SettingsPasswords]). 导出时勾选 `credentials` 每次运行向导询问一次 (D2).
 * 数据分类显示 "细化..." 入口, 打开其细化页 (P10.2): 列出其条目, 初始全部勾选 ([SettingsWizardState.refine] 记录选中部分条目的情况;
 * 一条都不选时取消勾选该分类, 选了条目时勾选该分类); 恢复默认不可勾选 `other` 与数据分类 (P8.1). 勾选每次变化都立即写入宿主,
 * 因此页面重建后仍保留; 导出的
 * "下一步" 记住不含 `credentials` 的勾选 ([MiscStateKeys.SETTINGS_EXPORT_CATEGORIES], 附录 C Q28). 行在主线程之外加载; 文件已无法
 * 读取时本步骤转到失败页.
 *
 * 导出在各分类之后的 "官方插件" 分组下列出官方插件 (T26, P16.3): [SettingsRegistry.pluginSettingsProviders] 发现的插件在本步骤加载时各导出
 * 一次 ([PluginSettingsCollector]), 每行显示应用 label 与文档的条目数. 默认勾选, sensitive 插件除外 (D25), 勾选时弹 D2 警告 (每个插件每次
 * 运行向导一次, [SettingsWizardState.pluginsConfirmed]); 调用失败的插件灰显并注明原因. "下一步" 同样等待插件行加载完成, 与分类一起
 * 记住取消勾选的非 sensitive 插件 ([SettingsPluginSelection.toRemember], 附录 C Q57). 伴生包导出 (docs/companion/ROADMAP.md P2.4) 传入
 * [optionalHintRes]: 允许全不选 (伴生包随之不含设置), 提示文字为该文本, 且不记住勾选. "全选" / "全不选" / "反选" 同样作用于插件行. 导入
 * 以同样方式列出文件中的插件 (P16.4, D19), 条目数取自 manifest ([SettingsImporter.pluginChoices]): sensitive 插件与 `credentials` 一样默认
 * 不勾选, 本机当前没有设置提供方的插件注明这一点且仍可勾选 (导入时询问安装或启用, D29), 带口令槽的加密插件与凭据一样询问文件的口令.
 */
class SettingsCategoryPickerStep @JvmOverloads constructor(
    @StringRes private val optionalHintRes: Int? = null,
) : SettingsWizardStep(SettingsWizardState.Step.PICK_CATEGORIES) {

    override suspend fun run(wizard: SettingsWizard, state: SettingsWizardState): SettingsWizardState? = coroutineScope {
        val activity = wizard.host.hostActivity
        val binding = DialogSettingsCategoryPickerBinding.inflate(LayoutInflater.from(activity))
        var current = state
        var dialog: MaterialDialog? = null
        // The categories that can be ticked; null until the rows are loaded.
        var selectable: List<SettingCategory>? = null
        var loadFailure: Throwable? = null
        // The entries of the data categories: captured with the rows for an export, read on demand for an import.
        val dataEntries = mutableMapOf<String, List<SettingsDataEntries.Entry>>()
        var refining = false
        // The plugin rows (T26); null until they are loaded. The reset lists none.
        var pluginChoices: List<SettingsPluginChoice>? = null
        wizard.host.wizardState = current

        lateinit var adapter: CategoryAdapter

        fun canGo(): Boolean =
            selectable != null && pluginChoices != null && (optionalHintRes != null || current.selected.isNotEmpty() || current.selectedPlugins.isNotEmpty())

        // [plugins] stays null until the plugin rows are loaded (their initial selection is not known before).
        fun publish(selected: List<String>, plugins: List<String>? = current.plugins) {
            val choices = pluginChoices
            current = current.copy(
                selected = selected,
                plugins = plugins,
                sealedPlugins = if (choices != null && plugins != null) SettingsPluginSelection.sensitive(plugins, choices) else current.sealedPlugins,
            )
            wizard.host.wizardState = current
            adapter.setSelection(selected, plugins.orEmpty())
            dialog?.getActionButton(DialogAction.POSITIVE)?.isEnabled = canGo()
        }

        suspend fun warn(titleRes: Int, content: CharSequence): Boolean = MaterialDialog.Builder(activity)
            .title(titleRes)
            .content(content)
            .canceledOnTouchOutside(false)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_continue)
            .positiveColorRes(R.color.dialog_button_caution)
            .showAndAwait() == DialogAction.POSITIVE

        // Ticking `credentials` or a sensitive plugin for an export asks first (D2), once per wizard run.
        fun request(selected: List<String>, plugins: List<String>? = current.plugins) {
            val export = state.kind == Kind.EXPORT
            val credentials = export && !current.credentialsConfirmed && SettingsCategorySelection.addsCredentials(current.selected, selected)
            val choices = pluginChoices
            val sensitive = if (export && choices != null && plugins != null) {
                SettingsPluginSelection.addsSensitive(current.selectedPlugins, plugins, choices).filter { it !in current.pluginsConfirmed }
            } else emptyList()
            if (!credentials && sensitive.isEmpty()) {
                publish(selected, plugins)
                return
            }
            launch {
                var nextSelected = selected
                var nextPlugins = plugins
                if (credentials) {
                    if (warn(R.string.settings_transfer_credentials_warning_title, activity.getString(R.string.settings_transfer_credentials_warning))) {
                        current = current.copy(credentialsConfirmed = true)
                    } else {
                        nextSelected = selected - SettingCategory.CREDENTIALS.id
                    }
                }
                if (sensitive.isNotEmpty()) {
                    val labels = SettingsTransferMessages.labels(choices.orEmpty().filter { it.packageName in sensitive }.map { it.label })
                    if (warn(R.string.settings_transfer_plugin_sensitive_warning_title, activity.getString(R.string.settings_transfer_plugin_sensitive_warning, labels))) {
                        current = current.copy(pluginsConfirmed = (current.pluginsConfirmed + sensitive).distinct())
                    } else {
                        nextPlugins = nextPlugins?.minus(sensitive.toSet())
                    }
                }
                publish(nextSelected, nextPlugins)
            }
        }

        // The plugin rows are loaded: the selection kept by the host (a recreated page), or the initial one (T26).
        fun showPlugins(choices: List<SettingsPluginChoice>) {
            pluginChoices = choices
            adapter.setPlugins(choices, loading = false)
            val plugins = current.plugins?.let { SettingsPluginSelection.normalize(it, choices) } ?: when (state.kind) {
                Kind.EXPORT -> SettingsPluginSelection.initial(choices, MiscStateKeys.SETTINGS_EXPORT_CATEGORIES.storedOrNull())
                Kind.IMPORT -> SettingsPluginSelection.importSelection(choices)
                else -> emptyList()
            }
            publish(current.selected, plugins)
        }

        // Lists the plugins of the file off the main thread (P16.4), then ticks [tick] among them: rows already shown
        // stay while they are listed again (a password opened some of them), and "Next" waits for the new rows.
        suspend fun importPlugins(tick: String? = null) {
            pluginChoices?.let {
                pluginChoices = null
                adapter.setPlugins(it, loading = true)
                dialog?.getActionButton(DialogAction.POSITIVE)?.isEnabled = false
            }
            val snapshot = current
            val choices = runInterruptible(Dispatchers.IO) {
                try {
                    SettingsImporter.pluginChoices(activity, snapshot)
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
            showPlugins(choices)
            if (tick != null) publish(current.selected, SettingsPluginSelection.normalize(current.selectedPlugins + tick, choices))
        }

        // Discovers the plugins and exports each of them once off the main thread (T26); the calls are interrupted when
        // the step ends first. The import lists the plugins of the file ([importPlugins]).
        suspend fun loadPlugins() {
            if (state.kind == Kind.IMPORT) {
                importPlugins()
                return
            }
            if (state.kind != Kind.EXPORT) {
                showPlugins(emptyList())
                return
            }
            val providers = withContext(Dispatchers.IO) { runCatching { SettingsRegistry.pluginSettingsProviders }.getOrDefault(emptyList()) }
            if (providers.isEmpty()) {
                showPlugins(emptyList())
                return
            }
            adapter.setPlugins(emptyList(), loading = true)
            val results = runInterruptible(Dispatchers.IO) { PluginSettingsCollector.collect(providers, Contract.PURPOSE_EXPORT) }
            showPlugins(SettingsPluginChoices.export(results))
        }

        // Loads the rows of the current state off the main thread and ticks [select] among them.
        suspend fun load(select: List<String>) {
            withContext(Dispatchers.IO) { runCatching { rowsOf(activity, current) } }.onSuccess { (loaded, entries) ->
                val categories = SettingsCategoryChoices.selectable(loaded)
                selectable = categories
                dataEntries.putAll(entries)
                adapter.setRows(loaded)
                publish(SettingsCategorySelection.normalize(select, categories))
                binding.settingsCategoryPickerProgress.isVisible = false
                binding.settingsCategoryPickerList.isVisible = true
            }.onFailure {
                loadFailure = it
                dialog?.dismiss()
            }
        }

        // The file has one password for its sealed parts: once it opens one of them, the state keeps it.
        fun remember(password: SettingsPassword) {
            SettingsPasswords.forget(current.password)
            current = current.copy(password = SettingsPasswords.remember(password))
            wizard.host.wizardState = current
        }

        // A password opens the sealed row (P7.7): the rows are loaded again with it, and the row is ticked. The same
        // password opens the sealed plugins of the file, so their rows are listed again too (P16.4).
        fun unlock(category: SettingCategory) {
            launch {
                val snapshot = current
                val password = askPassword(wizard, activity.getString(R.string.settings_transfer_password_wrong), R.string.settings_transfer_password_skip) {
                    SettingsImporter.checkPassword(activity, snapshot, category.id, it)
                } ?: return@launch
                remember(password)
                load(current.selected + category.id)
                if (pluginChoices.orEmpty().any { it.state == SettingsPluginChoice.State.PASSWORD }) importPlugins()
            }
        }

        // A password opens the sealed plugin row like a category (P16.4): the rows are loaded again with it, and the
        // plugin is ticked.
        fun unlockPlugin(row: SettingsPluginChoice) {
            launch {
                val snapshot = current
                val password = askPassword(
                    wizard,
                    activity.getString(R.string.settings_transfer_password_wrong_plugin, row.label),
                    R.string.settings_transfer_password_skip_plugin,
                ) { SettingsImporter.checkPluginPassword(activity, snapshot, row.packageName, it) } ?: return@launch
                remember(password)
                load(current.selected)
                importPlugins(tick = row.packageName)
            }
        }

        // The detail page of a data category (P10.2): the chosen entries are kept, and the category is ticked with them.
        fun refine(category: SettingCategory) {
            val categories = selectable ?: return
            if (refining) return
            refining = true
            launch {
                try {
                    val entries = dataEntries[category.id] ?: withContext(Dispatchers.IO) {
                        runCatching { SettingsImporter.dataEntries(activity, current, category.id) }
                    }.getOrElse { e ->
                        ViewUtils.showToast(activity, SettingsTransferMessages.failureText(activity, Failure.of(e), e.message ?: e.javaClass.simpleName), true)
                        return@launch
                    }.also { dataEntries[category.id] = it }
                    if (entries.isEmpty()) {
                        ViewUtils.showToast(activity, R.string.settings_transfer_refine_empty, true)
                        return@launch
                    }
                    val chosen = chooseEntries(wizard, category, entries, current.refine[category.id]) ?: return@launch
                    current = current.copy(
                        refine = when (chosen.size) {
                            0, entries.size -> current.refine - category.id
                            else -> current.refine + (category.id to chosen)
                        },
                    )
                    adapter.setRefine(current.refine)
                    publish(
                        when {
                            chosen.isEmpty() -> current.selected - category.id
                            category.id in current.selected -> current.selected
                            else -> SettingsCategorySelection.toggled(current.selected, category.id, categories)
                        },
                    )
                } finally {
                    refining = false
                }
            }
        }

        adapter = CategoryAdapter(
            activity,
            onToggle = { category -> selectable?.let { request(SettingsCategorySelection.toggled(current.selected, category.id, it)) } },
            onRefine = { refine(it) },
            onLocked = { row ->
                when (row.state) {
                    SettingsCategoryChoice.State.PASSWORD -> unlock(row.category)
                    else -> ViewUtils.showToast(activity, R.string.settings_transfer_locked_no_password, true)
                }
            },
            onPluginToggle = { row ->
                pluginChoices?.let { request(current.selected, SettingsPluginSelection.toggled(current.selectedPlugins, row.packageName, it)) }
            },
            onPluginLocked = { row ->
                when (row.state) {
                    SettingsPluginChoice.State.PASSWORD -> unlockPlugin(row)
                    else -> ViewUtils.showToast(activity, R.string.settings_transfer_locked_no_password_plugin, true)
                }
            },
        )
        adapter.setSelection(current.selected, current.selectedPlugins)
        adapter.setRefine(current.refine)
        binding.settingsCategoryPickerHint.setText(
            optionalHintRes ?: when (state.kind) {
                Kind.IMPORT -> R.string.settings_transfer_pick_import
                Kind.RESET -> R.string.settings_transfer_pick_reset
                else -> R.string.settings_transfer_pick_export
            }
        )
        WizardUi.tintLoadingProgress(binding.settingsCategoryPickerProgress)
        binding.settingsCategoryPickerList.apply {
            layoutManager = LinearLayoutManager(activity)
            this.adapter = adapter
            itemAnimator = null
        }
        val actionColor = actionColor(activity)
        binding.settingsCategoryPickerSelectAll.apply {
            setTextColor(actionColor)
            // The plugin rows follow once they are loaded; until then only the categories change.
            setOnClickListener {
                val categories = selectable ?: return@setOnClickListener
                request(SettingsCategorySelection.all(categories), pluginChoices?.let { SettingsPluginSelection.all(it) } ?: current.plugins)
            }
        }
        binding.settingsCategoryPickerDeselectAll.apply {
            setTextColor(actionColor)
            setOnClickListener { if (selectable != null) publish(emptyList(), if (pluginChoices != null) emptyList() else current.plugins) }
        }
        binding.settingsCategoryPickerInvert.apply {
            setTextColor(actionColor)
            setOnClickListener {
                val categories = selectable ?: return@setOnClickListener
                request(
                    SettingsCategorySelection.inverted(current.selected, categories),
                    pluginChoices?.let { SettingsPluginSelection.inverted(current.selectedPlugins, it) } ?: current.plugins,
                )
            }
        }

        launch { load(current.selected) }
        launch { loadPlugins() }

        val builder = dialog(wizard, state)
            .customView(binding.root, false)
            .showListener {
                dialog = it as MaterialDialog
                it.getActionButton(DialogAction.POSITIVE).isEnabled = canGo()
                if (loadFailure != null) it.dismiss()
            }
        val next = navigate(wizard, state, builder) {
            if (state.kind == Kind.EXPORT && optionalHintRes == null) {
                val key = MiscStateKeys.SETTINGS_EXPORT_CATEGORIES
                key.set(SettingsPluginSelection.toRemember(current.selected, current.selectedPlugins, pluginChoices, key.storedOrNull()))
            }
            wizard.next(current)
        }
        coroutineContext.cancelChildren()
        loadFailure?.let { e ->
            current.copy(step = SettingsWizardState.Step.FAILED, failure = Failure.of(e), failureDetail = e.message ?: e.javaClass.simpleName)
        } ?: next
    }

    /**
     * Asks for the password of a sealed row of the import, a category (P7.7, D23 / T21) or a plugin (P16.4), and checks
     * it with [check] off the main thread behind a progress dialog; a wrong password says [wrong] and offers to try
     * again or to skip the row ([skipRes]). Returns the password that opens the row, or null when the user cancels or
     * skips (the row stays locked).
     * zh-CN: 询问导入文件中加密行的口令, 分类 (P7.7, D23 / T21) 或插件 (P16.4), 在主线程之外以 [check] 校验并显示进度; 口令错误时提示
     * [wrong], 可重试或跳过该行 ([skipRes]). 返回能打开该行的口令; 用户取消或跳过时为 null (该行保持锁定).
     */
    private suspend fun askPassword(wizard: SettingsWizard, wrong: CharSequence, skipRes: Int, check: (SettingsPassword) -> Boolean): SettingsPassword? {
        val activity = wizard.host.hostActivity
        while (true) {
            val binding = DialogSettingsPasswordBinding.inflate(LayoutInflater.from(activity))
            binding.settingsPasswordHint.setText(R.string.settings_transfer_password_import_hint)
            binding.settingsPasswordConfirmLayout.isVisible = false
            var dialog: MaterialDialog? = null
            binding.settingsPassword.doAfterTextChanged { dialog?.getActionButton(DialogAction.POSITIVE)?.isEnabled = !it.isNullOrEmpty() }
            val action = MaterialDialog.Builder(activity)
                .title(R.string.settings_transfer_password_enter_title)
                .customView(binding.root, true)
                .widgetThemeColor()
                .canceledOnTouchOutside(false)
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .positiveText(R.string.dialog_button_confirm)
                .positiveColorRes(R.color.dialog_button_attraction)
                .showListener {
                    dialog = it as MaterialDialog
                    it.getActionButton(DialogAction.POSITIVE).isEnabled = false
                }
                .showAndAwait()
            if (action != DialogAction.POSITIVE) return null
            val password = SettingsPassword.of(binding.settingsPassword.text ?: "") ?: return null
            binding.settingsPassword.text?.clear()
            val progress = MaterialDialog.Builder(activity)
                .title(wizard.titleRes)
                .content(R.string.settings_transfer_password_checking)
                .progress(true, 0)
                .widgetThemeColor()
                .cancelable(false)
                .show()
            val opens = try {
                withContext(Dispatchers.IO) { check(password) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ViewUtils.showToast(activity, SettingsTransferMessages.failureText(activity, Failure.of(e), e.message ?: e.javaClass.simpleName), true)
                return null
            } finally {
                progress.dismiss()
            }
            if (opens) return password
            val again = MaterialDialog.Builder(activity)
                .title(R.string.settings_transfer_password_wrong_title)
                .content(wrong)
                .widgetThemeColor()
                .canceledOnTouchOutside(false)
                .negativeText(skipRes)
                .negativeColorRes(R.color.dialog_button_default)
                .positiveText(R.string.dialog_button_retry)
                .positiveColorRes(R.color.dialog_button_attraction)
                .showAndAwait()
            if (again != DialogAction.POSITIVE) return null
        }
    }

    /**
     * Asks which of [entries] of the data category [category] to keep (P10.2), [chosen] ticked (all of them when null),
     * with "Invert selection"; returns the ids of the ticked entries in page order, or null when the user cancels.
     * zh-CN: 询问保留数据分类 [category] 的哪些条目 (P10.2), 初始勾选 [chosen] (为 null 时全部勾选), 提供 "反选"; 返回勾选条目的 id
     * (按页面顺序), 用户取消时为 null.
     */
    private suspend fun chooseEntries(
        wizard: SettingsWizard,
        category: SettingCategory,
        entries: List<SettingsDataEntries.Entry>,
        chosen: List<String>?,
    ): List<String>? {
        var result: List<String>? = null
        val ticked = entries.indices.filter { chosen == null || entries[it].id in chosen }
        MaterialDialog.Builder(wizard.host.hostActivity)
            .title(category.titleRes)
            .items(entries.map { entry -> entry.detail?.let { "${entry.title}\n$it" } ?: entry.title })
            .itemsCallbackMultiChoice(ticked.toTypedArray()) { _, _, _ -> true }
            .widgetThemeColor()
            .autoDismiss(false)
            .canceledOnTouchOutside(false)
            .neutralText(R.string.text_invert_selection)
            .neutralColorRes(R.color.dialog_button_default)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onNeutral { dialog, _ ->
                val selected = dialog.selectedIndices.orEmpty().toSet()
                dialog.setSelectedIndices(entries.indices.filterNot { it in selected }.toTypedArray())
            }
            .onNegative { dialog, _ -> dialog.dismiss() }
            .onPositive { dialog, _ ->
                val selected = dialog.selectedIndices.orEmpty().toSet()
                result = entries.filterIndexed { index, _ -> index in selected }.map { it.id }
                dialog.dismiss()
            }
            .showAndAwait()
        return result
    }

    /**
     * The rows of the wizard of [state] and, for an export, the entries of the data categories now (P10.2); runs on a
     * background thread.
     * zh-CN: [state] 所属向导的行, 导出时另有数据分类当前的条目 (P10.2); 在后台线程调用.
     */
    private fun rowsOf(context: Context, state: SettingsWizardState): Pair<List<SettingsCategoryChoice>, Map<String, List<SettingsDataEntries.Entry>>> =
        when (state.kind) {
            Kind.IMPORT -> SettingsImporter.inspect(context, state).choices to emptyMap()
            Kind.RESET -> SettingsCategoryChoices.reset(entryCounts()) to emptyMap()
            else -> {
                val entries = SettingsDataCapture.capture(context, SettingCategory.ALL.filter { it.isData }, System.currentTimeMillis())
                    .associate { it.id to SettingsDataEntries.entries(it.id, it.bytes) }
                SettingsCategoryChoices.export(entryCounts() + entries.mapValues { it.value.size }) to entries
            }
        }

    /** Entries per settings category in the current settings (the data categories are not in snapshots, T19). */
    private fun entryCounts(): Map<String, Int> =
        SettingsSnapshot.capture(SettingCategory.ALL).categories.associate { it.id to it.entries }

    private fun actionColor(context: Context): Int =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 2.3)

    /**
     * The rows of the step: the categories, then, when there are plugin rows or they are loading, the "Official plugins"
     * header and the plugin rows (T26).
     * zh-CN: 本步骤的行: 各分类, 有插件行或插件行正在加载时其后为 "官方插件" 分组标题与各插件行 (T26).
     */
    private class CategoryAdapter(
        private val context: Context,
        private val onToggle: (SettingCategory) -> Unit,
        private val onRefine: (SettingCategory) -> Unit,
        private val onLocked: (SettingsCategoryChoice) -> Unit,
        private val onPluginToggle: (SettingsPluginChoice) -> Unit,
        private val onPluginLocked: (SettingsPluginChoice) -> Unit,
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val refineColor = ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 2.3)
        private var rows: List<SettingsCategoryChoice> = emptyList()
        private var plugins: List<SettingsPluginChoice> = emptyList()
        private var pluginsLoading = false
        private var selected: Set<String> = emptySet()
        private var selectedPlugins: Set<String> = emptySet()
        private var refine: Map<String, List<String>> = emptyMap()

        private val hasHeader: Boolean
            get() = pluginsLoading || plugins.isNotEmpty()

        @SuppressLint("NotifyDataSetChanged")
        fun setSelection(ids: Collection<String>, packages: Collection<String>) {
            selected = ids.toSet()
            selectedPlugins = packages.toSet()
            notifyDataSetChanged()
        }

        @SuppressLint("NotifyDataSetChanged")
        fun setRefine(refine: Map<String, List<String>>) {
            this.refine = refine
            notifyDataSetChanged()
        }

        @SuppressLint("NotifyDataSetChanged")
        fun setRows(rows: List<SettingsCategoryChoice>) {
            this.rows = rows
            notifyDataSetChanged()
        }

        @SuppressLint("NotifyDataSetChanged")
        fun setPlugins(plugins: List<SettingsPluginChoice>, loading: Boolean) {
            this.plugins = plugins
            pluginsLoading = loading
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = rows.size + if (hasHeader) 1 + plugins.size else 0

        override fun getItemViewType(position: Int): Int = when {
            position < rows.size -> TYPE_CATEGORY
            position == rows.size -> TYPE_HEADER
            else -> TYPE_PLUGIN
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_HEADER -> HeaderViewHolder(SettingsCategoryPickerHeaderBinding.inflate(inflater, parent, false))
                TYPE_PLUGIN -> PluginViewHolder(SettingsCategoryPickerItemBinding.inflate(inflater, parent, false))
                else -> CategoryViewHolder(SettingsCategoryPickerItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (holder) {
                is CategoryViewHolder -> holder.bind(rows[position])
                is HeaderViewHolder -> holder.bind()
                is PluginViewHolder -> holder.bind(plugins[position - rows.size - 1])
            }
        }

        inner class CategoryViewHolder(private val binding: SettingsCategoryPickerItemBinding) : RecyclerView.ViewHolder(binding.root) {

            private var row: SettingsCategoryChoice? = null

            init {
                binding.root.setOnClickListener {
                    val row = row ?: return@setOnClickListener
                    when (row.state) {
                        SettingsCategoryChoice.State.SELECTABLE -> onToggle(row.category)
                        SettingsCategoryChoice.State.LOCKED, SettingsCategoryChoice.State.PASSWORD -> onLocked(row)
                        SettingsCategoryChoice.State.NOT_RESETTABLE -> Unit
                    }
                }
                binding.settingsCategoryPickerItemRefine.setOnClickListener { row?.let { onRefine(it.category) } }
                binding.settingsCategoryPickerItemRefine.setTextColor(refineColor)
            }

            fun bind(row: SettingsCategoryChoice) {
                this.row = row
                val category = row.category
                binding.settingsCategoryPickerItemTitle.setText(category.titleRes)
                val refined = refine[category.id]
                binding.settingsCategoryPickerItemSubtitle.text = when (row.state) {
                    SettingsCategoryChoice.State.LOCKED -> context.getString(R.string.settings_transfer_category_locked)
                    SettingsCategoryChoice.State.PASSWORD -> context.getString(R.string.settings_transfer_category_password)
                    SettingsCategoryChoice.State.NOT_RESETTABLE -> context.getString(R.string.settings_transfer_category_not_resettable)
                    SettingsCategoryChoice.State.SELECTABLE -> when {
                        refined != null && row.entries != null -> context.getString(R.string.settings_transfer_category_refined, refined.size, row.entries)
                        else -> row.entries?.let { context.resources.getQuantityString(R.plurals.settings_transfer_category_entries, it, it) }.orEmpty()
                    }
                }
                binding.settingsCategoryPickerItemRefine.isVisible =
                    SettingsDataEntries.isRefinable(category) && row.isSelectable && (row.entries ?: 0) > 0
                binding.settingsCategoryPickerItemCheckbox.apply {
                    isEnabled = row.isSelectable
                    isChecked = category.id in selected
                }
                val asks = row.state == SettingsCategoryChoice.State.PASSWORD
                binding.root.isClickable = row.isSelectable || asks || row.state == SettingsCategoryChoice.State.LOCKED
                binding.root.alpha = if (row.isSelectable || asks) 1f else 0.5f
            }
        }

        inner class HeaderViewHolder(private val binding: SettingsCategoryPickerHeaderBinding) : RecyclerView.ViewHolder(binding.root) {

            init {
                binding.settingsCategoryPickerHeaderTitle.setText(R.string.settings_transfer_plugins_group)
                binding.settingsCategoryPickerHeaderTitle.setTextColor(refineColor)
                binding.settingsCategoryPickerHeaderSubtitle.setText(R.string.settings_transfer_plugins_loading)
            }

            fun bind() {
                binding.settingsCategoryPickerHeaderSubtitle.isVisible = pluginsLoading
            }
        }

        inner class PluginViewHolder(private val binding: SettingsCategoryPickerItemBinding) : RecyclerView.ViewHolder(binding.root) {

            private var row: SettingsPluginChoice? = null

            init {
                binding.root.setOnClickListener {
                    val row = row ?: return@setOnClickListener
                    when (row.state) {
                        SettingsPluginChoice.State.SELECTABLE -> onPluginToggle(row)
                        SettingsPluginChoice.State.LOCKED, SettingsPluginChoice.State.PASSWORD -> onPluginLocked(row)
                        SettingsPluginChoice.State.UNAVAILABLE -> Unit
                    }
                }
                binding.settingsCategoryPickerItemRefine.isVisible = false
                binding.settingsCategoryPickerItemSubtitle.maxLines = 2
            }

            fun bind(row: SettingsPluginChoice) {
                this.row = row
                binding.settingsCategoryPickerItemTitle.text = row.label
                binding.settingsCategoryPickerItemSubtitle.text = when (row.state) {
                    SettingsPluginChoice.State.UNAVAILABLE -> context.getString(
                        R.string.settings_transfer_plugin_unavailable,
                        context.getString(SettingsTransferMessages.pluginFailureRes(row.failure ?: PluginSettingsTransferIOException.Reason.FAILED)),
                    )
                    SettingsPluginChoice.State.LOCKED -> context.getString(R.string.settings_transfer_category_locked)
                    SettingsPluginChoice.State.PASSWORD -> context.getString(R.string.settings_transfer_category_password)
                    SettingsPluginChoice.State.SELECTABLE -> {
                        val entries = context.resources.getQuantityString(R.plurals.settings_transfer_category_entries, row.entries, row.entries)
                        val text = if (row.sensitive) context.getString(R.string.settings_transfer_plugin_sensitive, entries) else entries
                        if (row.missing) context.getString(R.string.settings_transfer_plugin_missing, text) else text
                    }
                }
                binding.settingsCategoryPickerItemCheckbox.apply {
                    isEnabled = row.isSelectable
                    isChecked = row.packageName in selectedPlugins
                }
                val asks = row.state == SettingsPluginChoice.State.PASSWORD
                binding.root.isClickable = row.isSelectable || asks || row.state == SettingsPluginChoice.State.LOCKED
                binding.root.alpha = if (row.isSelectable || asks) 1f else 0.5f
            }
        }

        companion object {
            private const val TYPE_CATEGORY = 0
            private const val TYPE_HEADER = 1
            private const val TYPE_PLUGIN = 2
        }
    }
}
