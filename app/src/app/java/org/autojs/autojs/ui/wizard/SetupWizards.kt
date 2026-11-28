package org.autojs.autojs.ui.wizard

import android.os.Bundle
import android.view.View
import androidx.annotation.ColorInt
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardDialog
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.ui.widget.CustomSnackbar
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.companion.apply.CompanionPackApplyActivity
import org.autojs.autojs.ui.companion.apply.CompanionPackDiscovery
import org.autojs.autojs.ui.companion.apply.CompanionPackScanner
import org.autojs.autojs.ui.settings.transfer.SettingsImportWizard
import org.autojs.autojs.ui.wizard.permission.PermissionWizardDialog
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.ui.wizard.permission.PermissionWizardRunner
import org.autojs.autojs.ui.wizard.permission.PermissionWizardStates
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.SnackbarUtils.coverNavigationBar
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Entry of the setup wizards. After the first launch the home screen shows a welcome snackbar
 * instead of requesting anything, so the app is usable right away; its "Start wizard" action opens
 * a chooser of the permission wizard, the plugin install wizard and the settings import wizard
 * (docs/settings/ROADMAP.md P11.1), and the chosen wizards run one after another. Later launches
 * only remind of missing permissions of the "Minimal" profile.
 *
 * Companion packs (docs/companion/ROADMAP.md P4.2, T12, T21, T28, D8) are looked for in the agreed
 * folders ([CompanionPackDiscovery]) when the welcome shows (with storage access already there, or
 * in the app folder), when the chooser opens, and once the permission wizard or the reminder has
 * granted the all files access; ordinary launches do not look. A pack found and not dismissed is
 * named in the welcome, listed in the chooser as "Apply companion pack" ([Kind.COMPANION_PACK],
 * ticked), or, after the permission wizard, prompted for by the dialog "Companion pack found",
 * which runs as the next wizard. Discovery only prompts: a pack is applied only after its overview
 * (R1).
 *
 * zh-CN: 设置向导的入口. 首次启动后主页显示欢迎 Snackbar 而不主动申请任何内容, 使应用可立即使用;
 * 其 "开始向导" 操作打开权限申请向导, 插件安装向导与设置导入向导 (ROADMAP P11.1) 的选择对话框, 所选向导依次进行.
 * 之后的启动仅在缺少 "最小" 配置中的权限时给出提醒.
 * 伴生包 (companion ROADMAP P4.2, T12, T21, T28, D8) 在以下时机于约定目录中查找 ([CompanionPackDiscovery]): 显示欢迎时
 * (存储权限已就绪, 或在应用专属目录中), 打开选择对话框时, 以及权限向导或权限提醒授予 "所有文件访问" 之后; 普通启动不查找.
 * 找到且未被关掉的伴生包会在欢迎中提及, 在选择对话框中列为 "应用伴生包" ([Kind.COMPANION_PACK], 默认勾选), 或在权限向导之后
 * 以 "发现伴生包" 对话框提示, 该对话框作为下一个向导运行. 发现只提示: 伴生包只有在其概览之后才会应用 (R1).
 */
object SetupWizards {

    enum class Kind { PERMISSIONS, PLUGINS, SETTINGS_IMPORT, COMPANION_PACK }

    /** Background of the AppCompat snackbar, against which action colors keep their contrast. */
    @ColorInt
    private const val SNACKBAR_BACKGROUND = 0xFF323232.toInt()

    private const val SNACKBAR_ACTION_MIN_CONTRAST = 3.0

    /** Startup hook of the home screen; does nothing when the activity is recreated. */
    fun onHomeCreated(activity: FragmentActivity, savedInstanceState: Bundle?) {
        if (savedInstanceState != null) return
        val anchor = WizardUi.findSnackbarAnchor(activity) ?: return
        anchor.post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            if (!MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.get()) {
                activity.lifecycleScope.launch(Dispatchers.Main) {
                    val found = CompanionPackDiscovery.scanInBackground(activity)
                    if (!activity.isFinishing && !activity.isDestroyed) showWelcome(activity, anchor, found)
                }
            } else {
                remindMissingPermissions(activity, anchor)
            }
        }
    }

    /**
     * Stays until the user picks an action or swipes it away; when another snackbar replaces it or
     * the app closes first, it returns on the next launch. With [found] companion packs it names the
     * newest, and "Start wizard" lists them in the chooser; closing it dismisses them (T12).
     */
    private fun showWelcome(activity: FragmentActivity, anchor: View, found: List<CompanionPackScanner.Found>) {
        val welcome = activity.getString(R.string.text_welcome_to_app, activity.getString(R.string.app_name))
        val text = found.firstOrNull()?.let { "$welcome\n${activity.getString(R.string.companion_pack_found_welcome, it.name)}" } ?: welcome
        CustomSnackbar.make(anchor, text, BaseTransientBottomBar.LENGTH_INDEFINITE)
            .setAnimationMode(BaseTransientBottomBar.ANIMATION_MODE_SLIDE)
            .setActionTwo(R.string.dialog_button_close) {
                markWelcomeDone()
                CompanionPackDiscovery.dismiss(found)
            }
            .setActionOne(R.string.text_start_wizard) {
                markWelcomeDone()
                showChooser(activity, found)
            }
            .setActionTextColor(snackbarActionColor())
            .coverNavigationBar()
            .addCallback(object : BaseTransientBottomBar.BaseCallback<CustomSnackbar>() {
                override fun onDismissed(transientBottomBar: CustomSnackbar?, event: Int) {
                    if (event == BaseTransientBottomBar.BaseCallback.DISMISS_EVENT_SWIPE) {
                        markWelcomeDone()
                        CompanionPackDiscovery.dismiss(found)
                    }
                }
            })
            // Above a multi-select toolbar while one shows (docs/multi-column/ROADMAP.md P9.1, T64).
            // zh-CN: 多选工具栏显示期间位于其上方 (docs/multi-column/ROADMAP.md P9.1, T64).
            .let { ViewUtils.anchorSnackbar(it, anchor) }
            .show()
    }

    private fun markWelcomeDone() = MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true)

    /** A non-blocking reminder replaces the permission dialogs that used to appear on every launch. */
    private fun remindMissingPermissions(activity: FragmentActivity, anchor: View) {
        val minimal = PermissionWizardEntry.entries.filter { it.inMinimal }
        val missing = PermissionWizardStates.missing(activity, minimal)
        if (missing.isEmpty()) return
        val names = missing.joinToString(", ") { activity.getString(it.titleRes) }
        Snackbar.make(anchor, activity.getString(R.string.text_permission_wizard_reminder, names), Snackbar.LENGTH_LONG)
            .setAction(R.string.text_permission_wizard_grant) { requestPermissions(activity, missing) }
            .setActionTextColor(snackbarActionColor())
            .coverNavigationBar()
            .let { ViewUtils.anchorSnackbar(it, anchor) }
            .show()
    }

    private fun requestPermissions(activity: FragmentActivity, entries: List<PermissionWizardEntry>) {
        val hadAllFilesAccess = PermissionWizardStates.isGranted(activity, PermissionWizardEntry.ALL_FILES_ACCESS)
        activity.lifecycleScope.launch(Dispatchers.Main) {
            PermissionWizardRunner.run(activity, entries)
            if (!hadAllFilesAccess && PermissionWizardStates.isGranted(activity, PermissionWizardEntry.ALL_FILES_ACCESS)) {
                onAllFilesAccessGranted()
                // T12: with storage access the agreed folders can be looked at now.
                val found = CompanionPackDiscovery.scanInBackground(activity)
                if (!activity.isFinishing && !activity.isDestroyed) CompanionPackDiscovery.showFound(activity, found) {}
            }
        }
    }

    @ColorInt
    private fun snackbarActionColor(): Int =
        ColorUtils.adjustColorForContrast(SNACKBAR_BACKGROUND, ThemeColorManager.colorPrimary, SNACKBAR_ACTION_MIN_CONTRAST)

    /**
     * Lets the user pick the wizards to run; all are ticked, and "Next" needs at least one. Companion
     * packs found and not dismissed add "Apply companion pack" after the permission wizard, ticked
     * (T12, T21); leaving it unticked dismisses them.
     */
    fun showChooser(activity: FragmentActivity) {
        activity.lifecycleScope.launch(Dispatchers.Main) {
            val found = CompanionPackDiscovery.scanInBackground(activity)
            if (!activity.isFinishing && !activity.isDestroyed) showChooser(activity, found)
        }
    }

    private fun showChooser(activity: FragmentActivity, found: List<CompanionPackScanner.Found>) {
        val kinds = when {
            found.isEmpty() -> listOf(Kind.PERMISSIONS, Kind.PLUGINS, Kind.SETTINGS_IMPORT)
            else -> listOf(Kind.PERMISSIONS, Kind.COMPANION_PACK, Kind.PLUGINS, Kind.SETTINGS_IMPORT)
        }
        MaterialDialog.Builder(activity)
            .title(R.string.text_setup_wizards)
            .content(R.string.text_setup_wizards_hint)
            .items(kinds.map { activity.getString(titleRes(it)) })
            .itemsCallbackMultiChoice(kinds.indices.toList().toTypedArray()) { dialog, which, _ ->
                dialog.getActionButton(DialogAction.POSITIVE).isEnabled = which.isNotEmpty()
                true
            }
            .alwaysCallMultiChoiceCallback()
            .choiceWidgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_next_step)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { dialog, _ ->
                val chosen = dialog.selectedIndices.orEmpty().sorted().mapNotNull { kinds.getOrNull(it) }
                if (Kind.COMPANION_PACK in kinds && Kind.COMPANION_PACK !in chosen) CompanionPackDiscovery.dismiss(found)
                if (chosen.isNotEmpty()) runFrom(activity, chosen, 0, fromChooser = true)
            }
            .show()
    }

    private fun titleRes(kind: Kind): Int = when (kind) {
        Kind.PERMISSIONS -> R.string.text_permission_wizard
        Kind.PLUGINS -> R.string.text_plugin_install_wizard
        Kind.SETTINGS_IMPORT -> R.string.settings_transfer_setup_wizard
        Kind.COMPANION_PACK -> R.string.companion_pack_apply_title
    }

    /** Opens the permission wizard alone. */
    fun showPermissionWizard(activity: FragmentActivity) = run(activity, listOf(Kind.PERMISSIONS))

    /** Runs [kinds] one after another; each wizard starts once the previous one has completely ended. */
    fun run(activity: FragmentActivity, kinds: List<Kind>) = runFrom(activity, kinds, 0, fromChooser = false)

    /**
     * [fromChooser]: the chain the user picked in the chooser, after whose permission wizard the
     * agreed folders are looked at even when the storage access was there before (T12).
     */
    private fun runFrom(activity: FragmentActivity, kinds: List<Kind>, index: Int, fromChooser: Boolean) {
        if (activity.isFinishing || activity.isDestroyed) return
        val kind = kinds.getOrNull(index) ?: return
        val isFollowed = index < kinds.lastIndex
        val next = { activity.window.decorView.post { runFrom(activity, kinds, index + 1, fromChooser) } }
        when (kind) {
            Kind.PERMISSIONS -> PermissionWizardDialog.show(activity, isFollowed) { allFilesAccessGranted ->
                if (allFilesAccessGranted) onAllFilesAccessGranted()
                if (Kind.COMPANION_PACK in kinds || !(allFilesAccessGranted || fromChooser)) {
                    next()
                } else {
                    // T12: a pack in the agreed folders, readable now, is prompted for as the next wizard.
                    activity.lifecycleScope.launch(Dispatchers.Main) {
                        val found = CompanionPackDiscovery.scanInBackground(activity)
                        when {
                            activity.isFinishing || activity.isDestroyed -> Unit
                            found.isEmpty() -> next()
                            else -> CompanionPackDiscovery.showFound(activity, found) { next() }
                        }
                    }
                }
            }
            Kind.PLUGINS -> PluginInstallWizardDialog.show(activity, activity.lifecycleScope, isFollowed) { next() }
            Kind.SETTINGS_IMPORT -> SettingsImportWizard.show(activity) { next() }
            Kind.COMPANION_PACK -> activity.lifecycleScope.launch(Dispatchers.Main) {
                val found = CompanionPackDiscovery.scanInBackground(activity)
                when {
                    activity.isFinishing || activity.isDestroyed -> Unit
                    // Ticked in the chooser, but the packs are gone or dismissed meanwhile: choose a file.
                    found.isEmpty() -> CompanionPackDiscovery.open(activity, CompanionPackApplyActivity.intent(activity)) { next() }
                    else -> CompanionPackDiscovery.showFound(activity, found) { next() }
                }
            }
        }
    }

    /** The workspace was listed without storage access; list it again now. */
    private fun onAllFilesAccessGranted() {
        runCatching { Explorers.workspace().refreshAll() }
    }

}
