package org.autojs.autojs.core.plugin.center.wizard

import android.content.Context
import android.view.LayoutInflater
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.autojs.autojs.core.plugin.center.PluginInfoDialogManager
import org.autojs.autojs.core.plugin.guide.UpgradeGuideDocs
import org.autojs.autojs.ui.dialog.InfoDialog
import org.autojs.autojs.ui.wizard.WizardProfile
import org.autojs.autojs.ui.wizard.WizardProfileController
import org.autojs.autojs.ui.wizard.WizardSelectionPolicy
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogWizardBinding
import kotlin.math.roundToInt

/**
 * The plugin install wizard dialog: a categorized, checkable plugin list with
 * built-in and custom selection profiles, opened from the setup wizards, the
 * Plugins tab and the Plugin Center.
 *
 * zh-CN: 插件安装向导对话框: 按分类展示可勾选的插件列表, 支持内置及自定义选择配置,
 * 可从设置向导, 插件标签页及插件中心打开.
 */
object PluginInstallWizardDialog {

    /**
     * Shows the wizard. [onFinished] runs once, after the wizard closed without installing or after
     * the installation it started has finished. [isFollowedByAnotherWizard] labels the dismiss
     * button "Skip". A non-empty [preselect] (package names, e.g. the plugins a script was missing)
     * replaces the profile's selection once the list is loaded and scrolls to the first of them.
     *
     * zh-CN: 非空的 [preselect] (包名, 例如脚本缺少的插件) 在列表加载后代替配置的选择, 并滚动到其中第一个.
     */
    fun show(
        context: Context,
        scope: CoroutineScope,
        isFollowedByAnotherWizard: Boolean = false,
        preselect: Set<String> = emptySet(),
        onFinished: () -> Unit = {},
    ) {
        Session(context, scope, isFollowedByAnotherWizard, preselect, onFinished).show()
    }

    private class Session(
        private val context: Context,
        private val scope: CoroutineScope,
        private val isFollowedByAnotherWizard: Boolean,
        private var preselect: Set<String>,
        private val onFinished: () -> Unit,
    ) : PluginInstallWizardAdapter.Listener, WizardProfileController.Callbacks {

        private val store = PluginInstallWizardProfileStore.store
        private val binding = DialogWizardBinding.inflate(LayoutInflater.from(context))
        private val adapter = PluginInstallWizardAdapter(this)
        private val profiles = WizardProfileController(context, store, binding.wizardProfileSpinner, this)
        private val options = ArrayList<MaterialDialog.OptionMenuItemSpec>()

        private var showInstalled = store.isShowDone(context)
        private var showLauncherIcons = PluginInstallWizardProfileStore.showLauncherIcons(context)
        private var showDescriptions = PluginInstallWizardProfileStore.showDescriptions()
        private var loadJob: Job? = null
        private var detailsJob: Job? = null
        private var detailsDialog: InfoDialog? = null
        private var dialog: MaterialDialog? = null

        /** Set once the installer took over; it then reports the end of the wizard itself. */
        private var handedOver = false

        fun show() {
            binding.wizardHint.setText(R.string.text_plugin_install_wizard_hint)
            WizardUi.tintLoadingProgress(binding.wizardProgress)
            binding.wizardList.apply {
                // The columns of the plugin lists, counted with the width of this list (D25 / T29): a narrow dialog keeps a
                // single column under "Auto"; a category header takes the whole grid row.
                // zh-CN: 插件列表的列数, 按本列表的宽度计算 (D25 / T29): "自动" 下窄对话框仍为单列; 分类标题占满整个网格行.
                layoutManager = this@Session.adapter.gridLayoutManager(context)
                adapter = this@Session.adapter
                itemAnimator = null
            }
            binding.wizardRetry.setOnClickListener { load() }

            profiles.setUp()
            adapter.setShowInstalled(showInstalled)
            adapter.setShowDescriptions(showDescriptions)
            rebuildOptions()

            dialog = MaterialDialog.Builder(context)
                .title(R.string.text_plugin_install_wizard)
                .options(options)
                .customView(binding.root, false)
                .widgetThemeColor()
                .negativeText(if (isFollowedByAnotherWizard) R.string.text_skip else R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .onNegative { d, _ -> d.dismiss() }
                .positiveText(R.string.text_install)
                .positiveColorRes(R.color.dialog_button_attraction)
                .onPositive { d, _ -> onInstallClicked(d) }
                .autoDismiss(false)
                .dismissListener {
                    loadJob?.cancel()
                    detailsJob?.cancel()
                    detailsDialog?.dialog?.dismiss()
                    if (!handedOver) onFinished()
                }
                .show()
                .also(::followTheScreenWidth)

            updateInstallButton(0)
            load()
        }

        /**
         * On a wide screen the wizard takes [PluginInstallWizardWidth.widthDp], so its list gets columns under "Auto"
         * (Q59 A); after a rotation to a narrow screen (the home page keeps its dialogs) it returns to the width of
         * MaterialDialog. The width follows each layout of the window, since the configuration it depends on may change.
         *
         * zh-CN: 宽屏上向导取 [PluginInstallWizardWidth.widthDp] 的宽度, 使其列表在 "自动" 下也能分列 (Q59 A); 旋转到窄屏后 (主页
         * 会保留其对话框) 恢复 MaterialDialog 的宽度. 所依据的配置可能变化, 因此宽度在窗口每次布局时重新核对.
         */
        private fun followTheScreenWidth(dialog: MaterialDialog) {
            val window = dialog.window ?: return
            var widened = false
            fun apply() {
                val resources = context.resources
                val configuration = resources.configuration
                val density = resources.displayMetrics.density
                val wide = PluginInstallWizardWidth.widthDp(configuration.screenWidthDp)
                val width = when {
                    wide != null -> (wide * density).roundToInt()
                    widened -> {
                        // The width MaterialDialog gives a dialog (DialogInit). zh-CN: MaterialDialog 给对话框的宽度 (DialogInit).
                        val maxWidth = resources.getDimensionPixelSize(com.afollestad.materialdialogs.R.dimen.md_dialog_max_width)
                        val margin = resources.getDimensionPixelSize(com.afollestad.materialdialogs.R.dimen.md_dialog_horizontal_margin)
                        minOf(maxWidth, (configuration.screenWidthDp * density).roundToInt() - 2 * margin)
                    }
                    else -> return
                }
                widened = wide != null
                if (window.attributes.width != width) window.setLayout(width, window.attributes.height)
            }
            apply()
            window.decorView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> apply() }
        }

        // ---- Loading ----

        private fun load() {
            loadJob?.cancel()
            showLoading()
            loadJob = scope.launch(Dispatchers.Main) {
                when (val result = PluginInstallWizardLoader.load(context)) {
                    is PluginInstallWizardLoader.Result.Success -> {
                        if (result.items.isEmpty()) {
                            showError(context.getString(R.string.text_plugin_install_wizard_no_plugins_available))
                        } else {
                            adapter.submit(result.items)
                            if (!applyPreselection()) applyProfile(profiles.current)
                            showList()
                            result.warning?.let { reason ->
                                // Cached entries are shown; tell the user the index may be outdated.
                                // zh-CN: 展示的是缓存条目, 提示用户索引可能已过时.
                                ViewUtils.showToast(context, context.getString(R.string.error_plugin_index_fetch_failed_with_reason, reason), true)
                            }
                        }
                    }
                    is PluginInstallWizardLoader.Result.Failure -> {
                        showError(result.message)
                    }
                }
            }
        }

        private fun showLoading() {
            binding.wizardList.isVisible = false
            binding.wizardStatusContainer.isVisible = true
            binding.wizardProgress.isVisible = true
            binding.wizardRetry.isVisible = false
            binding.wizardStatusText.setText(R.string.text_plugin_install_wizard_loading_index)
        }

        private fun showError(message: String) {
            binding.wizardList.isVisible = false
            binding.wizardStatusContainer.isVisible = true
            binding.wizardProgress.isVisible = false
            binding.wizardRetry.isVisible = true
            binding.wizardStatusText.text = message
        }

        private fun showList() {
            binding.wizardStatusContainer.isVisible = false
            binding.wizardList.isVisible = true
        }

        // ---- Profiles and options ----

        private fun candidates() = adapter.allItems.map { it.toCandidate() }

        private fun applyProfile(profile: WizardProfile) {
            adapter.setSelection(WizardSelectionPolicy.resolveSelection(profile, candidates()))
        }

        /**
         * Selects the requested plugins instead of the profile's members, once (a retry keeps the user's
         * changes). Plugins already installed or not in the index are left out; returns false when none
         * of them can be selected.
         * zh-CN: 用请求的插件代替配置成员作为选择, 只做一次 (重试时保留用户的修改). 已安装或不在索引中的插件不选; 一个都选不了时返回 false.
         */
        private fun applyPreselection(): Boolean {
            val requested = preselect.takeIf { it.isNotEmpty() } ?: return false
            preselect = emptySet()
            val selectable = requested.filter { packageName -> adapter.allItems.any { it.packageName == packageName && it.isSelectable } }
            if (selectable.isEmpty()) {
                ViewUtils.showToast(context, R.string.text_plugin_install_wizard_preselection_unavailable, true)
                return false
            }
            adapter.setSelection(selectable)
            val position = adapter.positionOf(selectable.first())
            if (position >= 0) binding.wizardList.post { binding.wizardList.scrollToPosition(position) }
            return true
        }

        override fun membersToSave(profile: WizardProfile): Set<String> =
            WizardSelectionPolicy.membersToSave(profile, candidates(), adapter.selectedPackageNames, includeAllDone = true)

        override fun onProfileApplied(profile: WizardProfile) = applyProfile(profile)

        override fun onProfilesChanged() = rebuildOptions()

        private fun rebuildOptions() {
            options.clear()
            options += MaterialDialog.OptionMenuItemSpec(
                context.getString(R.string.text_plugin_install_wizard_show_descriptions),
                {
                    showDescriptions = !showDescriptions
                    PluginInstallWizardProfileStore.setShowDescriptions(showDescriptions)
                    adapter.setShowDescriptions(showDescriptions)
                    rebuildOptions()
                },
                showDescriptions,
            )
            options += MaterialDialog.OptionMenuItemSpec(
                context.getString(R.string.text_plugin_install_wizard_show_installed),
                { toggleShowInstalled() },
                showInstalled,
            )
            options += MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_select_all)) { adapter.selectAll() }
            options += MaterialDialog.OptionMenuItemSpec(
                context.getString(R.string.text_plugin_install_wizard_show_launcher_icons),
                {
                    showLauncherIcons = !showLauncherIcons
                    PluginInstallWizardProfileStore.setShowLauncherIcons(context, showLauncherIcons)
                    rebuildOptions()
                },
                showLauncherIcons,
            )
            options += MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_deselect_all)) { adapter.clearSelection() }
            options += profiles.options()
            options += MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_upgrade_guide_6_7_to_6_8)) {
                UpgradeGuideDocs.open(context)
            }
        }

        private fun toggleShowInstalled() {
            showInstalled = !showInstalled
            store.setShowDone(context, showInstalled)
            adapter.setShowInstalled(showInstalled)
            rebuildOptions()
        }

        // ---- Selection / install ----

        override fun onSelectionChanged(selectedPackageNames: Set<String>) {
            profiles.setSelectionModified(selectedPackageNames != WizardSelectionPolicy.resolveSelection(profiles.current, candidates()))
            updateInstallButton(selectedPackageNames.size)
        }

        override fun onDetails(item: PluginInstallWizardItem) {
            detailsJob?.cancel()
            detailsJob = scope.launch(Dispatchers.Main) {
                val details = PluginInstallWizardLoader.loadDetails(context, item)
                if (dialog?.isShowing != true) return@launch
                detailsDialog?.dialog?.dismiss()
                detailsDialog = PluginInfoDialogManager.showPluginInfoDialog(context, details, readOnly = true)
            }
        }

        private fun updateInstallButton(selectedCount: Int) {
            val d = dialog ?: return
            d.setActionButton(DialogAction.POSITIVE, context.getString(R.string.text_plugin_install_wizard_install_with_count, selectedCount))
            d.getActionButton(DialogAction.POSITIVE).isEnabled = selectedCount > 0
        }

        private fun onInstallClicked(d: MaterialDialog) {
            val items = adapter.selectedItems()
            if (items.isEmpty()) {
                ViewUtils.showToast(context, R.string.text_plugin_install_wizard_no_selection)
                return
            }
            handedOver = true
            d.dismiss()
            PluginInstallWizardInstaller.start(context, scope, items, showLauncherIcons, onFinished)
        }

    }

}

/**
 * Width of the plugin install wizard on a wide screen (plugin-center Q59 A): from [WIDE_SCREEN_DP] (the expanded window
 * class) the wizard takes [SCREEN_SHARE] of the screen width up to [MAX_WIDTH_DP], so a 1280dp landscape tablet shows
 * about 3 columns and a 914dp portrait one 2 under "Auto"; narrower screens keep the width of MaterialDialog.
 *
 * zh-CN: 宽屏上插件安装向导的宽度 (plugin-center Q59 A): 屏幕宽度达到 [WIDE_SCREEN_DP] (expanded 窗口级别) 时向导取屏宽的
 * [SCREEN_SHARE], 上限 [MAX_WIDTH_DP], 因此 "自动" 下 1280dp 横屏平板约 3 列, 914dp 竖屏约 2 列; 更窄的屏幕保留 MaterialDialog 的宽度.
 */
internal object PluginInstallWizardWidth {

    const val WIDE_SCREEN_DP = 840

    const val SCREEN_SHARE = 0.9f

    const val MAX_WIDTH_DP = 1200

    /** The wizard width in dp for [screenWidthDp], or null to keep the width of MaterialDialog. zh-CN: 向导宽度 (dp), null 表示保留. */
    fun widthDp(screenWidthDp: Int): Int? = when {
        screenWidthDp < WIDE_SCREEN_DP -> null
        else -> minOf((screenWidthDp * SCREEN_SHARE).toInt(), MAX_WIDTH_DP)
    }
}
