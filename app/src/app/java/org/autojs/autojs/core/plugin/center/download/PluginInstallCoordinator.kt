package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManager.ReadyPackage
import java.util.concurrent.atomic.AtomicInteger

/**
 * Installs the ready packages of [PluginDownloadManager] one at a time (plugin-center T7, D5, D10, D11).
 *
 * - D5: a package that finished while no install host is shown (Plugin Center or the home Plugins tab, see [HostGate])
 *   stays [PluginDownloadState.Downloaded] and waits for the user; with a host shown, or while another installation is
 *   running or waiting, it joins the queue and installs in turn ([PluginDownloadState.Installing], waiting first).
 * - Every installation first passes [Verifier] (the checks of PluginPackageVerifier, red line 1); a refused package leaves
 *   the store and the state is [PluginDownloadState.Failed]. [Route] then installs it (the `auto` interaction of 3-Setup
 *   Installer, or the system installer after the "install unknown apps" access, D10), or shows the "APK information"
 *   confirmation for a package outside D11.
 * - Success is judged on the device: the package is installed, at the target version code or higher (an update). The
 *   store deletes the package then (D3); otherwise it keeps the package with the reason, and the state is
 *   [PluginDownloadState.Downloaded] with that reason (D1).
 *
 * zh-CN: 逐个安装 [PluginDownloadManager] 中就绪的安装包 (plugin-center T7, D5, D10, D11).
 * D5: 下载完成时没有显示中的安装宿主 (插件中心或主页插件标签页, 见 [HostGate]) 的安装包停在 [PluginDownloadState.Downloaded], 由用户决定; 有宿主显示时,
 * 或已有安装正在进行或等待时, 进入队列依次安装 ([PluginDownloadState.Installing], 先为等待). 每次安装先经过 [Verifier] (PluginPackageVerifier 的检查,
 * 红线 1), 未通过的安装包移出仓库, 状态为 [PluginDownloadState.Failed]. 之后由 [Route] 安装 (3-Setup Installer 的 `auto` 交互, 或在 "安装未知应用" 授权后
 * 使用系统安装器, D10), 不满足 D11 的安装包则显示 "APK 信息" 确认. 是否成功以设备为准: 包已安装, 且版本号不低于目标 (更新). 成功时仓库删除安装包 (D3);
 * 否则保留安装包并记下原因, 状态为带该原因的 [PluginDownloadState.Downloaded] (D1).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
class PluginInstallCoordinator(
    private val manager: PluginDownloadManager,
    private val hosts: HostGate,
    private val verifier: Verifier,
    private val route: Route,
    private val device: Device,
    private val store: StoreWrites,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
) : PluginDownloadManager.ReadyHandler {

    /**
     * A page that can carry an installation (its installer screens, dialogs and the return from them). [isUsable] is
     * true while it is shown to the user.
     * zh-CN: 可以承载安装的页面 (安装器界面, 对话框及从中返回). 页面显示给用户时 [isUsable] 为真.
     */
    interface InstallHost {
        val isUsable: Boolean
    }

    /** The install host shown now, null when none is (D5's "in the foreground"). zh-CN: 当前显示的安装宿主, 没有时为 null (D5 的 "在前台"). */
    fun interface HostGate {
        fun currentHost(): InstallHost?
    }

    fun interface Verifier {
        suspend fun verify(ready: ReadyPackage): PluginPackageProblem?
    }

    fun interface Route {
        suspend fun install(ready: ReadyPackage, host: InstallHost): RouteResult

        /**
         * The package check refused [ready] while [host] was shown. The plugin's row shows the failure (plugin-center P3.3),
         * so the Android route adds nothing. zh-CN: 安装包检查在 [host] 显示期间拒绝了 [ready]. 插件所在的行会显示该失败 (plugin-center P3.3),
         * 因此 Android 安装路径不再另行提示.
         */
        fun refused(ready: ReadyPackage, host: InstallHost, problem: PluginPackageProblem) = Unit
    }

    sealed interface RouteResult {
        /** The installer reports the package installed. zh-CN: 安装器报告已安装. */
        data object Success : RouteResult

        /** [detail] is shown with the "downloaded" state (D1). zh-CN: [detail] 随 "已下载" 状态显示 (D1). */
        data class Failure(val detail: String) : RouteResult

        /** The package went to the "APK information" confirmation, whose outcome is not followed. zh-CN: 安装包已交给 "APK 信息" 确认, 不跟踪其结果. */
        data object Handed : RouteResult

        data object Cancelled : RouteResult
    }

    fun interface Device {
        fun installedVersionCode(packageName: String): Long?
    }

    interface StoreWrites {
        fun markInUse(key: String)

        fun releaseInUse(key: String)

        fun remove(key: String)

        fun recordInstallFailure(key: String, reason: String?)
    }

    private val mutex = Mutex()

    /** Installations running or waiting. zh-CN: 正在进行或等待中的安装数. */
    private val pending = AtomicInteger(0)

    val isBusy: Boolean get() = pending.get() > 0

    override fun onReady(ready: ReadyPackage) {
        val target = ready.target
        val host = hosts.currentHost()
        if (host == null && !isBusy) {
            // D5: not in the foreground, the user installs it later. zh-CN: D5: 不在前台, 由用户稍后安装.
            log("Plugin package of ${target.packageName} is downloaded, no install host is shown.")
            manager.markDownloaded(target, null)
            return
        }
        pending.incrementAndGet()
        manager.markInstalling(target, waiting = true)
        scope.launch {
            try {
                mutex.withLock { install(ready, host) }
            } finally {
                pending.decrementAndGet()
            }
        }
    }

    private suspend fun install(ready: ReadyPackage, hostAtReady: InstallHost?) {
        val target = ready.target
        val host = hostAtReady?.takeIf { it.isUsable } ?: hosts.currentHost()
        if (host == null) {
            log("Plugin package of ${target.packageName} waits as downloaded: the install host is gone.")
            manager.markDownloaded(target, null)
            return
        }
        manager.markInstalling(target, waiting = false)
        store.markInUse(target.key)
        try {
            verifier.verify(ready)?.let { problem ->
                log("Plugin package check failed: key=${target.key.take(12)}, problem=${problem.javaClass.simpleName}.")
                store.remove(target.key)
                manager.markFailed(target, PluginDownloadFailure.Package(problem))
                runCatching { route.refused(ready, host, problem) }
                return
            }
            log("Plugin package of ${target.packageName} goes to the installer (${target.key.take(12)}).")
            when (val result = route.install(ready, host)) {
                RouteResult.Success -> {
                    val installed = device.installedVersionCode(target.packageName)
                    if (isSatisfied(installed, target.versionCode)) {
                        store.remove(target.key)
                        manager.markInstalled(target)
                        log("Plugin ${target.packageName} installed at version $installed.")
                    } else {
                        val reason = "Installed version ${installed ?: "none"} is below ${target.versionCode}"
                        store.recordInstallFailure(target.key, reason)
                        manager.markDownloaded(target, reason)
                    }
                }
                is RouteResult.Failure -> {
                    store.recordInstallFailure(target.key, result.detail)
                    manager.markDownloaded(target, result.detail)
                }
                RouteResult.Handed, RouteResult.Cancelled -> manager.markDownloaded(target, null)
            }
        } catch (e: CancellationException) {
            manager.markDownloaded(target, null)
            throw e
        } catch (e: Throwable) {
            val reason = PluginPackageFetcher.describe(e)
            store.recordInstallFailure(target.key, reason)
            manager.markDownloaded(target, reason)
        } finally {
            store.releaseInUse(target.key)
        }
    }

    companion object {
        /**
         * T7: a fresh installation succeeds once the package is installed, an update once its version code reaches [target].
         * zh-CN: T7: 全新安装以包已安装为成功, 更新以版本号达到 [target] 为成功.
         */
        fun isSatisfied(installedVersionCode: Long?, target: Long?): Boolean = when {
            installedVersionCode == null -> false
            target == null || target <= 0 -> true
            else -> installedVersionCode >= target
        }
    }
}
