package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Reinstalls of a matched version lower than the installed one (plugin-center P3.5): Android installs no lower version
 * over an app, so after the user confirms, the package is downloaded and its SHA-256 checked first, then the installed
 * plugin is uninstalled through the system, and once it is gone the package installs from the store without another
 * download, while a Plugin Center page is shown (D5; otherwise it rests as downloaded).
 *
 * - [start]: downloads (or checks again) the package; when it is ready and a page is shown, [Uninstaller] asks the system
 *   to uninstall the plugin; without a page the package rests as downloaded and the next confirmation asks at once.
 * - [onUninstalled]: the package broadcast of a page, or [resume] when a page is shown again, ends the plan: the package
 *   goes to the download manager with the installation asked for (a cache hit, then the install coordinator).
 * - A plan holds its package in use in the store, as the retention rules would delete a package below the installed
 *   version. Plans live in the process; a cancelled or failed download ends the plan.
 *
 * zh-CN: 配套版本低于已安装版本时的重新安装 (plugin-center P3.5): Android 不允许在应用上安装更低的版本, 因此用户确认后先下载安装包并核对 SHA-256,
 * 再经系统卸载已安装的插件, 插件卸载后无需再次下载, 在插件中心页面显示时从仓库安装该安装包 (D5; 否则停在 "已下载").
 * [start]: 下载 (或重新校验) 安装包; 就绪且有页面显示时由 [Uninstaller] 请求系统卸载插件; 没有页面时安装包停在 "已下载", 下次确认时立即请求卸载.
 * [onUninstalled]: 页面的包广播, 或页面再次显示时的 [resume], 结束计划: 安装包交给下载管理器并要求安装 (命中缓存后交给安装协调器).
 * 计划期间在仓库中把安装包标记为使用中, 因为保留规则会删除低于已安装版本的安装包. 计划只存在于进程内; 下载被取消或失败即结束计划.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
class PluginReinstallPlans(
    private val manager: PluginDownloadManager,
    private val store: Store,
    private val device: Device,
    private val uninstaller: Uninstaller,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
) {

    interface Store {
        fun markInUse(key: String)

        fun releaseInUse(key: String)

        fun hasPackage(key: String): Boolean
    }

    fun interface Device {
        fun isInstalled(packageName: String): Boolean
    }

    /** Asks the system to uninstall [packageName] from a shown page; false without one. zh-CN: 在显示中的页面上请求系统卸载 [packageName]; 没有页面时返回 false. */
    fun interface Uninstaller {
        suspend fun uninstall(packageName: String): Boolean
    }

    private class Plan(val request: PluginDownloadRequest) {
        var job: Job? = null
    }

    private val plans = ConcurrentHashMap<String, Plan>()

    fun isPlanned(packageName: String): Boolean = plans.containsKey(packageName)

    /** The user confirmed the reinstall of [request]. zh-CN: 用户确认重新安装 [request]. */
    fun start(request: PluginDownloadRequest) {
        val packageName = request.packageName
        val plan = Plan(request)
        store.markInUse(request.key)
        plans.put(packageName, plan)?.let { old ->
            old.job?.cancel()
            store.releaseInUse(old.request.key)
        }
        log("Plugin reinstall of $packageName planned: ${request.key.take(12)}.")
        manager.enqueue(request.copy(installWhenReady = false))
        plan.job = scope.launch {
            val key = request.key
            val settled = manager.stateOf(packageName).first { state ->
                when (state) {
                    is PluginDownloadState.Downloaded -> state.target.key == key
                    is PluginDownloadState.Failed, is PluginDownloadState.Partial -> true
                    PluginDownloadState.Idle -> !manager.isRunning(packageName)
                    else -> false
                }
            }
            // A state the store no longer backs (a restore drops packages below the installed version) still counts when the
            // package is there. zh-CN: 仓库中仍有安装包时, 不再由仓库支撑的状态 (恢复时会丢弃低于已安装版本的安装包) 同样算作已下载.
            val downloaded = settled is PluginDownloadState.Downloaded || (settled == PluginDownloadState.Idle && store.hasPackage(key))
            if (!downloaded) {
                log("Plugin reinstall of $packageName ends: the download did not finish (${settled.javaClass.simpleName}).")
                end(packageName, plan)
                return@launch
            }
            if (!device.isInstalled(packageName)) {
                onUninstalled(packageName)
            } else if (!uninstaller.uninstall(packageName)) {
                log("Plugin reinstall of $packageName waits: no page is shown to uninstall from.")
            }
        }
    }

    /**
     * The plugin left the device: its package installs from the store (D5). False without a plan.
     * zh-CN: 插件已从设备上移除: 从仓库安装其安装包 (D5). 没有计划时返回 false.
     */
    fun onUninstalled(packageName: String): Boolean {
        val plan = plans[packageName] ?: return false
        if (device.isInstalled(packageName)) return false
        if (!plans.remove(packageName, plan)) return false
        plan.job?.cancel()
        log("Plugin reinstall of $packageName: uninstalled, the package installs from the store.")
        manager.enqueue(plan.request.copy(installWhenReady = true))
        // The download task holds the package once it runs. zh-CN: 下载任务运行后会自行持有安装包.
        scope.launch {
            try {
                manager.stateOf(packageName).first { it !is PluginDownloadState.Queued }
            } finally {
                store.releaseInUse(plan.request.key)
            }
        }
        return true
    }

    /** A Plugin Center page is shown again: plans whose plugin is gone go on. zh-CN: 插件中心页面再次显示: 插件已移除的计划继续进行. */
    fun resume() {
        for (packageName in plans.keys.toList()) onUninstalled(packageName)
    }

    fun cancel(packageName: String) {
        plans[packageName]?.let { end(packageName, it) }
    }

    private fun end(packageName: String, plan: Plan) {
        if (!plans.remove(packageName, plan)) return
        plan.job?.cancel()
        store.releaseInUse(plan.request.key)
    }
}
