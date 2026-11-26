package org.autojs.autojs.core.plugin.center.batch

import org.autojs.autojs6.R

/**
 * What a run of [PluginBatchInstaller] does, which decides its wording (plugin-center T12): the plugin install wizard and
 * companion packs install, "Update all" updates (P5.3). Lines shared by both (downloading, verifying, reading, failures,
 * cancellations) keep the wizard strings.
 *
 * zh-CN: [PluginBatchInstaller] 一次运行做什么, 决定其文案口径 (plugin-center T12): 插件安装向导与伴生包为安装, "全部更新" 为更新 (P5.3).
 * 两者共用的行 (下载中, 校验中, 读取中, 失败, 已取消) 沿用向导的文案.
 */
enum class PluginBatchMode(
    /** Title of the progress dialog. zh-CN: 进度对话框标题. */
    val progressTitleRes: Int,
    /** "Installing (1/3)" or "Updating (1/3)". zh-CN: "正在安装 (1/3)" 或 "正在更新 (1/3)". */
    val stepWithProgressRes: Int,
    /** The negative button of the progress dialog. zh-CN: 进度对话框的否定按钮. */
    val stopRes: Int,
    /** The hint under the step on the system installer path. zh-CN: 系统安装器路径下步骤下方的提示. */
    val confirmInSystemInstallerRes: Int,
    /** The snackbar of a run without failures, with the count. zh-CN: 没有失败的运行结束时的 Snackbar, 带数量. */
    val allDoneRes: Int,
    val summaryTitleRes: Int,
    /** "Installed: %d" or "Updated: %d". zh-CN: "已安装: %d" 或 "已更新: %d". */
    val summaryDoneRes: Int,
    /** Name in the process log. zh-CN: 进程日志中的名称. */
    val logName: String,
) {
    INSTALL(
        progressTitleRes = R.string.text_plugin_install_wizard_installing_plugins,
        stepWithProgressRes = R.string.text_plugin_install_wizard_installing_with_progress,
        stopRes = R.string.text_plugin_install_wizard_cancel_remaining,
        confirmInSystemInstallerRes = R.string.text_plugin_install_wizard_confirm_in_system_installer,
        allDoneRes = R.string.text_plugin_install_wizard_all_installed,
        summaryTitleRes = R.string.text_plugin_install_wizard_summary_title,
        summaryDoneRes = R.string.text_plugin_install_wizard_summary_installed,
        logName = "Plugin install wizard",
    ),
    UPDATE(
        progressTitleRes = R.string.text_plugin_update_all_updating_plugins,
        stepWithProgressRes = R.string.text_plugin_update_all_updating_with_progress,
        stopRes = R.string.text_plugin_update_all_stop,
        confirmInSystemInstallerRes = R.string.text_plugin_update_all_confirm_in_system_installer,
        allDoneRes = R.string.text_plugin_update_all_all_updated,
        summaryTitleRes = R.string.text_plugin_update_all_summary_title,
        summaryDoneRes = R.string.text_plugin_update_all_summary_updated,
        logName = "Plugin update all",
    ),
}
