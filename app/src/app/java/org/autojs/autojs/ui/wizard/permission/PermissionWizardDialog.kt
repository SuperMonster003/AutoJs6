package org.autojs.autojs.ui.wizard.permission

import android.util.Log
import android.view.LayoutInflater
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.autojs.autojs.core.pref.keys.WizardKeys
import org.autojs.autojs.ui.wizard.WizardProfile
import org.autojs.autojs.ui.wizard.WizardProfileController
import org.autojs.autojs.ui.wizard.WizardProfileStore
import org.autojs.autojs.ui.wizard.WizardSelectionPolicy
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogWizardBinding

/**
 * The permission wizard dialog: the drawer permissions as a checkable list with built-in and
 * custom selection profiles. The selected permissions are then requested one after another.
 *
 * zh-CN: 权限申请向导对话框: 以可勾选列表展示抽屉中的权限, 支持内置及自定义选择配置.
 * 选中的权限随后依次申请.
 */
object PermissionWizardDialog {

    private const val TAG = "PermissionWizardDialog"

    val store = WizardProfileStore(
        keys = WizardKeys.PERMISSION_WIZARD,
        membersKey = "permissions",
    )

    /**
     * Shows the wizard. [onFinished] runs once, after the wizard closed without requesting or
     * after the requests it started have ended; its argument tells whether the all files access
     * was granted during the run. [isFollowedByAnotherWizard] labels the dismiss button "Skip".
     *
     * [preselectedIds] are entry ids ([PermissionWizardEntry.id]) ticked for this run instead of the
     * current profile, such as the permissions of a companion pack (companion P3.4). The saved
     * profiles and the last profile stay as they are; granted entries among the ids show as done,
     * ids of no entry and entries that cannot be requested here tick nothing. The profile spinner
     * shows [preselectionLabel] (default "Custom") until the user picks a profile.
     *
     * zh-CN: [preselectedIds] 为本次代替当前配置勾选的条目 id ([PermissionWizardEntry.id]), 例如伴生包的权限配置 (companion P3.4).
     * 已保存的配置与上次配置保持不变; 其中已授予的条目显示为完成, 不对应任何条目的 id 与此处无法申请的条目不勾选.
     * 在用户选择配置之前, 配置下拉框显示 [preselectionLabel] (默认 "自定义").
     */
    fun show(
        activity: FragmentActivity,
        isFollowedByAnotherWizard: Boolean = false,
        preselectedIds: Collection<String>? = null,
        preselectionLabel: String? = null,
        onFinished: (allFilesAccessGranted: Boolean) -> Unit = {},
    ) {
        Session(activity, isFollowedByAnotherWizard, preselectedIds?.toList(), preselectionLabel, onFinished).show()
    }

    private class Session(
        private val activity: FragmentActivity,
        private val isFollowedByAnotherWizard: Boolean,
        private val preselectedIds: List<String>?,
        private val preselectionLabel: String?,
        private val onFinished: (Boolean) -> Unit,
    ) : PermissionWizardAdapter.Listener, WizardProfileController.Callbacks {

        private val binding = DialogWizardBinding.inflate(LayoutInflater.from(activity))
        private val adapter = PermissionWizardAdapter(this)
        private val profiles = WizardProfileController(activity, store, binding.wizardProfileSpinner, this)
        private val options = ArrayList<MaterialDialog.OptionMenuItemSpec>()

        private var showGranted = store.isShowDone(activity)
        private var loadJob: Job? = null
        private var dialog: MaterialDialog? = null
        private var handedOver = false

        fun show() {
            binding.wizardHint.setText(R.string.text_permission_wizard_hint)
            WizardUi.tintLoadingProgress(binding.wizardProgress)
            binding.wizardRetry.isVisible = false
            binding.wizardList.apply {
                layoutManager = LinearLayoutManager(activity)
                adapter = this@Session.adapter
                itemAnimator = null
            }

            profiles.setUp()
            adapter.setShowGranted(showGranted)
            rebuildOptions()

            dialog = MaterialDialog.Builder(activity)
                .title(R.string.text_permission_wizard)
                .options(options)
                .customView(binding.root, false)
                .widgetThemeColor()
                .negativeText(if (isFollowedByAnotherWizard) R.string.text_skip else R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .onNegative { d, _ -> d.dismiss() }
                .positiveText(R.string.text_permission_wizard_grant)
                .positiveColorRes(R.color.dialog_button_attraction)
                .onPositive { d, _ -> onGrantClicked(d) }
                .autoDismiss(false)
                .dismissListener {
                    loadJob?.cancel()
                    if (!handedOver) onFinished(false)
                }
                .show()

            updateGrantButton(0)
            load()
        }

        private fun load() {
            binding.wizardList.isVisible = false
            binding.wizardStatusContainer.isVisible = true
            binding.wizardProgress.isVisible = true
            binding.wizardStatusText.text = null
            loadJob = activity.lifecycleScope.launch(Dispatchers.Main) {
                adapter.submit(PermissionWizardStates.load(activity))
                val preselection = preselectedIds
                if (preselection != null) applyPreselection(preselection) else applyProfile(profiles.current)
                binding.wizardStatusContainer.isVisible = false
                binding.wizardList.isVisible = true
            }
        }

        // ---- Profiles and options ----

        private fun candidates() = adapter.allItems.map { it.toCandidate() }

        private fun applyProfile(profile: WizardProfile) {
            adapter.applyProfile(profile, WizardSelectionPolicy.resolveSelection(profile, candidates()))
        }

        /** The selection handed to this run; nothing is stored (companion P3.4). zh-CN: 交给本次运行的选择; 不保存任何内容 (companion P3.4). */
        private fun applyPreselection(ids: List<String>) {
            val profile = WizardSelectionPolicy.preselectionProfile(ids)
            val selection = WizardSelectionPolicy.resolveSelection(profile, candidates())
            adapter.applyProfile(profile, selection)
            profiles.setSelectionModified(true, preselectionLabel)
            Log.i(TAG, "Preselection: ${ids.size} id(s), ticked ${selection.joinToString(",").ifEmpty { "-" }}.")
        }

        override fun membersToSave(profile: WizardProfile): Set<String> =
            WizardSelectionPolicy.membersToSave(profile, candidates(), adapter.selectedIds)

        override fun onProfileApplied(profile: WizardProfile) = applyProfile(profile)

        override fun onProfilesChanged() = rebuildOptions()

        private fun rebuildOptions() {
            options.clear()
            options += MaterialDialog.OptionMenuItemSpec(
                activity.getString(R.string.text_permission_wizard_show_granted),
                { toggleShowGranted() },
                showGranted,
            )
            options += MaterialDialog.OptionMenuItemSpec(activity.getString(R.string.text_select_all)) { adapter.selectAll() }
            options += MaterialDialog.OptionMenuItemSpec(activity.getString(R.string.text_deselect_all)) { adapter.clearSelection() }
            options += profiles.options()
        }

        private fun toggleShowGranted() {
            showGranted = !showGranted
            store.setShowDone(activity, showGranted)
            adapter.setShowGranted(showGranted)
            rebuildOptions()
        }

        // ---- Selection / requests ----

        override fun onSelectionChanged(selectedIds: Set<String>) {
            updateGrantButton(selectedIds.size)
        }

        override fun onDescriptionRequested(item: PermissionWizardItem) {
            MaterialDialog.Builder(activity)
                .title(item.entry.titleRes)
                .content(item.entry.descriptionRes)
                .positiveText(R.string.dialog_button_dismiss)
                .positiveColorRes(R.color.dialog_button_default)
                .show()
        }

        private fun updateGrantButton(selectedCount: Int) {
            val d = dialog ?: return
            d.setActionButton(DialogAction.POSITIVE, activity.getString(R.string.text_permission_wizard_grant_with_count, selectedCount))
            d.getActionButton(DialogAction.POSITIVE).isEnabled = selectedCount > 0
        }

        private fun onGrantClicked(d: MaterialDialog) {
            val entries = adapter.selectedEntries()
            if (entries.isEmpty()) return
            handedOver = true
            d.dismiss()
            val hadAllFilesAccess = PermissionWizardStates.isGranted(activity, PermissionWizardEntry.ALL_FILES_ACCESS)
            activity.lifecycleScope.launch(Dispatchers.Main) {
                var allFilesAccessGranted = false
                try {
                    PermissionWizardRunner.run(activity, entries)
                    allFilesAccessGranted = !hadAllFilesAccess &&
                            PermissionWizardStates.isGranted(activity, PermissionWizardEntry.ALL_FILES_ACCESS)
                } finally {
                    onFinished(allFilesAccessGranted)
                }
            }
        }

    }

}
