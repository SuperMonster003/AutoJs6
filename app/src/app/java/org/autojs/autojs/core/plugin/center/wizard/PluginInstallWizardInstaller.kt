package org.autojs.autojs.core.plugin.center.wizard

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.autojs.autojs.core.plugin.center.batch.PluginBatchInstaller
import org.autojs.autojs.core.plugin.center.batch.PluginBatchMode
import org.autojs.autojs.core.plugin.installer.PackageChangeObserver
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Batch installer of the plugin install wizard and of companion packs, on the batch core [PluginBatchInstaller]
 * (plugin-center T12, P5.1). Downloads and installations overlap: while one plugin installs, the next one downloads, all
 * in one progress dialog. With the installer plugin the `auto` interaction installs silently whenever a privileged
 * authorizer is usable; with the system installer the "install unknown apps" access is checked once. A fully successful
 * run ends with a snackbar; a summary dialog appears only for failures or cancellations.
 *
 * A package comes from a [PluginInstallSource] (companion P3.5, T7): downloaded (an index package through the download
 * manager of Plugin Center, T6), or written into the cache by a local provider such as a companion pack. Every package is
 * checked before any installer sees it (feedback-680 T3); local packages and targets that ask for it must be signed by the
 * official certificate (T6, D4). [start] is the plugin install wizard; [install] runs given targets and returns their results.
 *
 * zh-CN: 插件安装向导与伴生包的批量安装器, 基于批量核心 [PluginBatchInstaller] (plugin-center T12, P5.1). 下载与安装交叠进行: 一个插件安装时下载下一个,
 * 全程使用同一个进度对话框. 使用安装器插件时以 `auto` 交互方式安装, 有可用的特权授权方式时静默安装; 使用系统安装器时检查一次 "安装未知应用" 权限.
 * 全部成功时以 Snackbar 告知, 仅在有失败或取消时显示汇总对话框. 安装包来自 [PluginInstallSource] (companion P3.5, T7): 下载 (索引安装包经插件中心的下载管理器,
 * T6), 或由本地提供方 (例如伴生包) 写入缓存. 每个安装包在交给任何安装器之前都经过检查 (feedback-680 T3); 本地安装包及要求如此的目标必须由官方证书签名
 * (T6, D4). [start] 即插件安装向导; [install] 运行给定的目标并返回结果.
 */
object PluginInstallWizardInstaller {

    /**
     * At most this many packages of [install] are in the cache at once: one installs while the next is prepared, which is
     * what the cache of a companion plan counts (`CompanionPlan.cacheBytes`, R5).
     * zh-CN: [install] 的安装包在缓存中最多同时有这么多个: 一个安装时准备下一个, 与伴生包计划的缓存需求一致 (`CompanionPlan.cacheBytes`, R5).
     */
    const val PACKAGES_IN_CACHE = PluginBatchInstaller.PACKAGES_IN_CACHE

    /** Starts the installation of the selectable [items]; [onFinished] runs once everything has ended. */
    fun start(context: Context, scope: CoroutineScope, items: List<PluginInstallWizardItem>, showLauncherIcons: Boolean = true, onFinished: () -> Unit = {}) {
        // Snapshot at the click, including packages installed since the selection list was built.
        val installedAtStart = items.filter { PackageChangeObserver.isPackageInstalled(context, it.packageName) }
            .mapTo(HashSet()) { it.packageName }
        scope.launch(Dispatchers.Main) {
            try {
                val targets = items.filter { it.isSelectable }.map { it.toInstallTarget() }
                if (targets.isEmpty()) {
                    ViewUtils.showToast(context, R.string.text_plugin_install_wizard_no_selection)
                    return@launch
                }
                PluginBatchInstaller.run(
                    context, targets,
                    PluginBatchInstaller.Options(
                        mode = PluginBatchMode.INSTALL,
                        showLauncherIcons = showLauncherIcons,
                        packagesInCache = Int.MAX_VALUE,
                        showSummary = true,
                        askUnknownAppsFirst = true,
                        installedAtStart = installedAtStart,
                    ),
                )
            } finally {
                onFinished()
            }
        }
    }

    /**
     * Installs [targets] in order with the progress dialog of the wizard and returns one result per target in the same
     * order (companion P3.5). At most [PACKAGES_IN_CACHE] packages are in the cache at once. [showSummary] shows the
     * snackbar or summary dialog of the wizard at the end. Must be called with an activity context; runs on the main
     * thread. When the user declines a question before the start (possibly incompatible plugins, cache space), every
     * target is [PluginInstallResult.State.CANCELLED]. Unlike the wizard, the "install unknown apps" access is asked
     * for only right before the first package goes to the system installer, so a run whose packages are all refused
     * or already installed shows no installation screen at all (R3).
     *
     * zh-CN: 按顺序安装 [targets], 使用向导的进度对话框, 按相同顺序返回每个目标的结果 (companion P3.5). 缓存中最多同时有 [PACKAGES_IN_CACHE] 个安装包.
     * [showSummary] 为真时最后显示向导的 Snackbar 或汇总对话框. 须以活动的 Context 调用; 在主线程运行. 用户在开始前的询问 (可能不兼容的插件,
     * 缓存空间) 中拒绝时, 全部目标为 [PluginInstallResult.State.CANCELLED]. 与向导不同, "安装未知应用" 权限只在第一个安装包交给系统安装器之前
     * 才询问, 因此安装包全部被拒绝或均已安装时不会出现任何安装界面 (R3).
     */
    suspend fun install(
        context: Context,
        targets: List<PluginInstallTarget>,
        showLauncherIcons: Boolean = true,
        showSummary: Boolean = true,
    ): List<PluginInstallResult> = PluginBatchInstaller.run(
        context, targets,
        PluginBatchInstaller.Options(
            mode = PluginBatchMode.INSTALL,
            showLauncherIcons = showLauncherIcons,
            packagesInCache = PACKAGES_IN_CACHE,
            showSummary = showSummary,
            askUnknownAppsFirst = false,
        ),
    )
}
