package org.autojs.autojs.core.plugin.center

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R

/**
 * Applies all pre-download compatibility checks in a safe order.
 *
 * A plugin that is not installed and needs a higher AutoJs6 version is asked about first, before
 * the checks against the device.
 *
 * A matrix-selected downgrade must never reach Android's package installer as
 * an ordinary update. The user first confirms the destructive uninstall, then
 * returns to Plugin Center after system uninstallation to install the matched
 * build. Normal installs and upgrades continue through the existing ABI gate.
 */
object PluginInstallCompatibilityPrompt {

    /**
     * [onReinstall] takes over a matched-version downgrade once the user confirms it (plugin-center P3.5: download, then
     * uninstall, then install); without it the confirmation only starts the uninstallation as before.
     * zh-CN: 用户确认配套版本降级后由 [onReinstall] 接手 (plugin-center P3.5: 先下载, 再卸载, 再安装); 未提供时确认只像以前一样开始卸载.
     *
     * [onCancel] runs when the user cancels a prompt, so a batch can go on with the next plugin (plugin-center P25).
     * zh-CN: 用户取消提示时执行 [onCancel], 以便批量操作继续处理下一个插件 (plugin-center P25).
     *
     * [abiChosen] skips the ABI prompt for a package picked in "Choose ABI to download and install", whose selector only
     * offers what can run (docs/feedback-680/ROADMAP.md P31.2): on an x86_64 emulator with ARM translation that prompt judges
     * by arm64 and would call an x86_64 package that runs there a mismatch.
     * zh-CN: [abiChosen] 为在 "选择 ABI 下载安装" 中选定的安装包跳过 ABI 提示, 选择器只提供能运行的项 (docs/feedback-680/ROADMAP.md P31.2):
     * 在带 ARM 转译的 x86_64 模拟器上, 那个提示按 arm64 判断, 会把能在其上运行的 x86_64 安装包说成不匹配.
     */
    fun runBeforeDownload(
        context: Context,
        item: PluginCenterItem,
        onReinstall: (() -> Unit)? = null,
        onCancel: () -> Unit = {},
        abiChosen: Boolean = false,
        onContinue: () -> Unit,
    ) {
        showHostVersionPrompt(context, item, onCancel) { runDeviceChecks(context, item, onReinstall, onCancel, abiChosen, onContinue) }
    }

    /**
     * A plugin that is not installed and needs a higher AutoJs6 version could not be enabled once installed
     * ([PluginHostRequirementPolicy.asksBeforeInstall]): say so before the download and go on only when the user insists.
     * Updates that need a higher AutoJs6 version are not offered, so they never get here. Returns the dialog shown, or
     * null when nothing is asked and [onContinue] ran at once.
     * zh-CN: 未安装且需要更高 AutoJs6 版本的插件, 安装后无法启用 ([PluginHostRequirementPolicy.asksBeforeInstall]): 下载之前先说明, 用户坚持时才继续.
     * 需要更高 AutoJs6 版本的更新不提供, 因此不会走到这里. 返回已显示的对话框; 无需询问时立即执行 [onContinue] 并返回 null.
     */
    internal fun showHostVersionPrompt(context: Context, item: PluginCenterItem, onCancel: () -> Unit = {}, onContinue: () -> Unit): MaterialDialog? {
        val hostVersionCode = item.hostVersionCode ?: BuildConfig.VERSION_CODE.toLong()
        val requiresHostVersion = item.requiresHostVersion
        if (requiresHostVersion == null || !PluginHostRequirementPolicy.asksBeforeInstall(item.isInstalled, hostVersionCode, requiresHostVersion)) {
            onContinue()
            return null
        }
        return MaterialDialog.Builder(context)
            .title(R.string.text_prompt)
            .content(
                context.getString(
                    R.string.prompt_plugin_requires_higher_host_version_before_install,
                    item.title.takeUnless { it.isBlank() } ?: item.packageName,
                    requiresHostVersion,
                    hostVersionCode,
                ),
            )
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_continue)
            .positiveColorRes(R.color.dialog_button_not_recommended)
            .onPositive { _, _ -> onContinue() }
            .onNegative { _, _ -> onCancel() }
            .cancelListener { onCancel() }
            .showAdaptive()
    }

    private fun runDeviceChecks(
        context: Context,
        item: PluginCenterItem,
        onReinstall: (() -> Unit)?,
        onCancel: () -> Unit,
        abiChosen: Boolean,
        onContinue: () -> Unit,
    ) {
        if (!item.requiresDowngradeReinstall) {
            PluginNativeAlignmentPrompt.runBeforeAction(context, item, download = true, onCancel = onCancel) {
                if (abiChosen) onContinue() else PluginAbiCompatibilityPrompt.runBeforeDownload(context, item, onCancel, onContinue)
            }
            return
        }

        val installedVersion = item.versionSummary
        val matchedVersion = item.updatableVersionSummary ?: return onCancel()
        MaterialDialog.Builder(context)
            .title(R.string.text_reinstall_required)
            .content(
                context.getString(
                    R.string.prompt_plugin_matched_version_requires_reinstall,
                    installedVersion,
                    matchedVersion,
                ),
            )
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(if (onReinstall != null) R.string.text_reinstall else R.string.text_uninstall)
            .positiveColorRes(R.color.dialog_button_caution)
            .onPositive { dialog, _ ->
                dialog.dismiss()
                onReinstall?.invoke() ?: item.uninstall(context)
            }
            .onNegative { _, _ -> onCancel() }
            .cancelListener { onCancel() }
            .showAdaptive()
    }
}
