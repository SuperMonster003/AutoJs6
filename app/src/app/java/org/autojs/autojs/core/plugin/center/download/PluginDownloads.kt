package org.autojs.autojs.core.plugin.center.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginInstaller
import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.autojs.autojs.core.plugin.center.PluginPackageVerifier
import org.autojs.autojs.core.plugin.center.download.PluginInstallCoordinator.RouteResult
import org.autojs.autojs.core.plugin.installer.InstallerPluginHost
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.installer.api.InstallerContract
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The process-wide download manager and install coordinator of Plugin Center on the package store of
 * [PluginPackageStores] (plugin-center T6, T7), with the Android parts: the installed versions, the checks of
 * [PluginPackageVerifier], the install route of D10 / D11 and the registry of install hosts ([hosts], D5).
 *
 * zh-CN: 插件中心的进程级下载管理器与安装协调器, 基于 [PluginPackageStores] 的安装包仓库 (plugin-center T6, T7), 以及其 Android 部分: 已安装的版本,
 * [PluginPackageVerifier] 的检查, D10 / D11 的安装路径与安装宿主的登记 ([hosts], D5).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
object PluginDownloads {

    private class Components(
        val manager: PluginDownloadManager,
        val coordinator: PluginInstallCoordinator,
        val hosts: PluginInstallHosts,
        val reinstalls: PluginReinstallPlans,
    )

    @Volatile
    private var components: Components? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun manager(context: Context): PluginDownloadManager = components(context).manager

    fun coordinator(context: Context): PluginInstallCoordinator = components(context).coordinator

    /** Where Plugin Center pages say whether they are shown (D5). zh-CN: 插件中心页面登记自己是否显示 (D5). */
    fun hosts(context: Context): PluginInstallHosts = components(context).hosts

    /** Reinstalls that uninstall the installed version first (P3.5). zh-CN: 先卸载已安装版本的重新安装 (P3.5). */
    fun reinstalls(context: Context): PluginReinstallPlans = components(context).reinstalls

    /** Whether the manager exists, so a store cleanup does not create it. zh-CN: 管理器是否已创建, 使仓库清理不会因此创建它. */
    internal val isStarted: Boolean get() = components != null

    private fun components(context: Context): Components = components ?: synchronized(this) {
        components ?: run {
            val app = context.applicationContext
            val store = PluginPackageStores.store(app)
            val fetcher = PluginPackageStores.fetcher(app)
            val manager = PluginDownloadManager(
                fetcher = { request, cancelFlag, listener -> fetcher.fetch(request, cancelFlag, listener) },
                store = object : PluginDownloadManager.StoreView {
                    override fun entries() = store.entries()
                    override fun entry(key: String) = store.entry(key)
                    override fun installedVersionCode(packageName: String) = installedVersionCode(app, packageName)
                    override fun claimForUser(key: String) = store.claimForUser(key)
                },
                scope = scope,
                log = PluginPackageStores::log,
            )
            val hosts = PluginInstallHosts()
            val coordinator = PluginInstallCoordinator(
                manager = manager,
                hosts = hosts,
                verifier = { ready -> PluginPackageVerifier.verify(app, ready.file, ready.request.expectation) },
                route = AndroidInstallRoute(app),
                device = { packageName -> installedVersionCode(app, packageName) },
                store = object : PluginInstallCoordinator.StoreWrites {
                    override fun markInUse(key: String) = store.markInUse(key)
                    override fun releaseInUse(key: String) = store.releaseInUse(key)
                    override fun remove(key: String) {
                        store.remove(key)
                    }

                    override fun recordInstallFailure(key: String, reason: String?) = store.recordInstallFailure(key, reason)
                },
                scope = scope,
                log = PluginPackageStores::log,
            )
            manager.readyHandler = coordinator
            val reinstalls = PluginReinstallPlans(
                manager = manager,
                store = object : PluginReinstallPlans.Store {
                    override fun markInUse(key: String) = store.markInUse(key)
                    override fun releaseInUse(key: String) = store.releaseInUse(key)
                    override fun hasPackage(key: String) = store.entry(key)?.hasPackage == true
                    override fun savePlan(request: PluginDownloadRequest, plan: PluginPackageMeta.ReinstallPlan?) {
                        store.setReinstallPlan(PluginReinstallPlans.baseMetaOf(request), plan)
                    }

                    override fun savedPlans() = store.reinstallPlans().mapNotNull(PluginReinstallPlans::savedPlanOf)
                },
                device = { packageName -> installedVersionCode(app, packageName) },
                uninstaller = AndroidReinstallUninstaller(hosts),
                scope = scope,
                log = PluginPackageStores::log,
            )
            scope.launch { manager.restore() }
            // Plans kept from an earlier process (Q33 B). zh-CN: 之前进程保留的计划 (Q33 B).
            scope.launch { reinstalls.restore() }
            Components(manager, coordinator, hosts, reinstalls)
        }.also { components = it }
    }

    /** Rebuilds the resting states after the store changed underneath (a cleanup). zh-CN: 仓库内容被改变后 (清理) 重建静止状态. */
    fun refresh(context: Context) {
        if (!isStarted) return
        val manager = manager(context)
        scope.launch { manager.restore() }
    }

    /**
     * The request for the index release whose APK is at [url] with the SHA-256 [sha256], from the cached index the page
     * was built from; null when the index does not list it (the caller keeps the modal download then).
     * zh-CN: APK 位于 [url] 且 SHA-256 为 [sha256] 的索引发布对应的请求, 取自页面所用的同一份缓存索引; 索引未收录时为 null (调用方此时保留模态下载).
     */
    suspend fun requestFor(context: Context, url: String, sha256: String?): PluginDownloadRequest? = withContext(Dispatchers.IO) {
        val normalized = PluginPackageKey.normalizeSha256(sha256) ?: return@withContext null
        val entries = runCatching { PluginIndexRepository().getCachedIndex(context.applicationContext, PluginIndexSource.entries.toSet()) }.getOrNull()
            ?: return@withContext null
        for (entry in entries) {
            // A package of another ABI ("Choose ABI to download and install", feedback-680 P31.1) is found by its address too.
            // zh-CN: 其他 ABI 的安装包 ("选择 ABI 下载安装", feedback-680 P31.1) 同样按地址找到.
            val (release, apk) = entry.releases.firstNotNullOfOrNull { release -> release.packageAt(url)?.let { release to it } } ?: continue
            val indexSha256 = PluginPackageKey.normalizeSha256(apk.sha256)
            if (indexSha256 != null && indexSha256 != normalized) continue
            val expectation = PluginPackageExpectation(
                packageName = entry.packageName,
                versionCode = release.versionCode.takeIf { it > 0 },
                sizeBytes = apk.sizeBytes?.takeIf { it > 0 },
                sha256 = normalized,
                signerSha256 = apk.signerSha256.toSet(),
            )
            return@withContext PluginDownloadRequest(
                packageName = entry.packageName,
                title = entry.title,
                url = url,
                sha256 = normalized,
                sizeBytes = expectation.sizeBytes,
                versionCode = expectation.versionCode,
                signerSha256 = expectation.signerSha256,
                confirmBeforeInstall = !PluginDirectInstallPolicy.isDirect(entry.source, expectation),
            )
        }
        null
    }

    /**
     * Deletes the stored package (and part) of [key] for [packageName] (plugin-center P3.4, "Delete the package" of the
     * plugin info dialog); false while a download or installation of the plugin runs.
     * zh-CN: 删除 [packageName] 在仓库中键为 [key] 的安装包 (及未完成部分) (plugin-center P3.4, 插件信息对话框的 "删除安装包"); 该插件的下载或安装进行中时返回 false.
     */
    suspend fun deletePackage(context: Context, packageName: String, key: String): Boolean = withContext(Dispatchers.IO) {
        val manager = manager(context)
        if (manager.isRunning(packageName) || manager.state(packageName).isActive) return@withContext false
        val store = PluginPackageStores.store(context)
        if (store.isInUse(key)) return@withContext false
        val bytes = store.remove(key)
        PluginPackageStores.log("Plugin package of $packageName deleted by the user: key=${key.take(12)}, $bytes B.")
        manager.settle(packageName)
        true
    }

    /**
     * Downloads [request] again from the start (plugin-center P3.4, "Download again"): the stored package and part are
     * deleted first, then the download asks for the installation once ready (D5).
     * zh-CN: 从头重新下载 [request] (plugin-center P3.4, "重新下载"): 先删除仓库中的安装包与未完成部分, 下载就绪后请求安装 (D5).
     */
    suspend fun downloadAgain(context: Context, request: PluginDownloadRequest): Boolean {
        if (!deletePackage(context, request.packageName, request.key)) return false
        manager(context).enqueue(request.copy(installWhenReady = true))
        return true
    }

    internal fun installedVersionCode(context: Context, packageName: String): Long? = runCatching {
        @Suppress("DEPRECATION")
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(packageName, 0))
    }.getOrNull()
}

/**
 * The pages that can carry an installation (D5): Plugin Center pages register while their list is shown, a dialog that
 * starts an installation holds its own page for that time. [currentHost] is the newest usable one. Pages are held weakly
 * and leave on [AutoCloseable.close] or once collected.
 *
 * zh-CN: 可以承载安装的页面 (D5): 插件中心页面在列表显示期间登记, 发起安装的对话框在此期间持有其所在页面. [currentHost] 为最新的可用页面.
 * 页面以弱引用持有, 在 [AutoCloseable.close] 或被回收后离开.
 */
class PluginInstallHosts : PluginInstallCoordinator.HostGate {

    /** A registered page. zh-CN: 一个登记的页面. */
    abstract class Host : PluginInstallCoordinator.InstallHost {
        abstract val activity: ComponentActivity?
        abstract val isGone: Boolean
    }

    private class FragmentHost<F : Fragment>(fragment: F, private val isShown: (F) -> Boolean) : Host() {
        private val ref = WeakReference(fragment)
        override val activity: ComponentActivity? get() = ref.get()?.activity as? ComponentActivity
        override val isGone: Boolean get() = ref.get().let { it == null || it.isRemoving || it.activity?.isDestroyed != false }
        override val isUsable: Boolean
            get() {
                val fragment = ref.get() ?: return false
                val page = fragment.activity ?: return false
                return fragment.isAdded && fragment.view != null && !page.isFinishing && !page.isDestroyed &&
                        fragment.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && isShown(fragment)
            }
    }

    private class ActivityHost(activity: ComponentActivity) : Host() {
        private val ref = WeakReference(activity)
        override val activity: ComponentActivity? get() = ref.get()
        override val isGone: Boolean get() = ref.get().let { it == null || it.isDestroyed }
        override val isUsable: Boolean
            get() {
                val page = ref.get() ?: return false
                return !page.isFinishing && !page.isDestroyed && page.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            }
    }

    private val hosts = CopyOnWriteArrayList<Host>()

    /**
     * Registers [fragment], usable while it is started and [isShown] says so (a non-capturing function keeps the registry
     * from holding the page).
     * zh-CN: 登记 [fragment], 在其处于 STARTED 且 [isShown] 为真时可用 (使用不捕获外部对象的函数, 登记表因此不会持有页面).
     */
    fun <F : Fragment> register(fragment: F, isShown: (F) -> Boolean): AutoCloseable = add(FragmentHost(fragment, isShown))

    /** Holds the page behind [context] until closed; a context without a page holds nothing. zh-CN: 持有 [context] 所在页面直到关闭; 没有页面的 context 不持有任何内容. */
    fun hold(context: Context): AutoCloseable {
        val activity = context.findActivity() as? ComponentActivity ?: return AutoCloseable {}
        return add(ActivityHost(activity))
    }

    private fun add(host: Host): AutoCloseable {
        hosts.removeAll { it.isGone }
        hosts += host
        return AutoCloseable { hosts.remove(host) }
    }

    override fun currentHost(): Host? {
        hosts.removeAll { it.isGone }
        return hosts.lastOrNull { it.isUsable }
    }
}

/**
 * The install route of a ready package (T7, D10, D11): a package outside D11 goes to the "APK information" confirmation;
 * the others are installed from the store through FileProvider without a copy, with the `auto` interaction of 3-Setup
 * Installer, or with the system installer after the "install unknown apps" access. On the system installer path the
 * page is watched as in the plugin install wizard: back from the installer and not installed 3 s later counts as not
 * confirmed.
 *
 * zh-CN: 就绪安装包的安装路径 (T7, D10, D11): 不满足 D11 的安装包进入 "APK 信息" 确认; 其他安装包经 FileProvider 直接从仓库安装, 不复制,
 * 使用 3-Setup Installer 的 `auto` 交互, 或在 "安装未知应用" 授权后使用系统安装器. 系统安装器路径与插件安装向导一样观察页面:
 * 从安装器返回 3 s 后仍未装上即视为未确认.
 */
internal class AndroidInstallRoute(private val app: Context) : PluginInstallCoordinator.Route {

    override suspend fun install(ready: PluginDownloadManager.ReadyPackage, host: PluginInstallCoordinator.InstallHost): RouteResult {
        val activity = (host as? PluginInstallHosts.Host)?.activity ?: return RouteResult.Cancelled
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", ready.file)
        if (ready.request.confirmBeforeInstall) {
            withContext(Dispatchers.Main) { PluginInstaller.installFromFileUriWithPrompt(activity, uri, PluginInstaller.displayNameOf(ready.request.url)) }
            return RouteResult.Handed
        }
        val viaSystemInstaller = !InstallerPluginHost.isAvailable(app)
        // A failure rests in the plugin's row as "downloaded" with its reason (plugin-center P3.3, D1), a refused package as
        // a failure there; no dialog is shown for either.
        // zh-CN: 失败以带原因的 "已下载" 留在插件所在的行上 (plugin-center P3.3, D1), 未通过检查的安装包在该行显示为失败; 两者都不再弹出对话框.
        return withContext(Dispatchers.Main) {
            if (viaSystemInstaller) ensureUnknownAppsAllowed(activity)
            awaitInstall(activity, ready, uri, viaSystemInstaller)
        }
    }

    /**
     * Asks once for the "install unknown apps" access before the system installer (as the plugin install wizard does), so
     * the installer does not send the user to the settings in the middle of it.
     * zh-CN: 使用系统安装器之前请求一次 "安装未知应用" 授权 (与插件安装向导相同), 避免安装器中途把用户带到设置页.
     */
    private suspend fun ensureUnknownAppsAllowed(activity: ComponentActivity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (activity.packageManager.canRequestPackageInstalls()) return
        ViewUtils.showToast(activity, R.string.text_plugin_install_wizard_allow_unknown_apps, true)
        WizardUi.launchAndAwaitReturn(activity) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${activity.packageName}".toUri()).startSafely(activity)
        }
    }

    private suspend fun awaitInstall(activity: ComponentActivity, ready: PluginDownloadManager.ReadyPackage, uri: Uri, viaSystemInstaller: Boolean): RouteResult = coroutineScope {
        val installJob = async(start = CoroutineStart.LAZY) {
            PackageInstallRouter.installAndAwait(app, uri, ready.request.packageName, interaction = InstallerContract.INTERACTION_AUTO)
        }
        var notConfirmed = false
        val watcher = if (viaSystemInstaller) {
            // Undispatched, so the lifecycle observer is in place before the installer appears.
            // zh-CN: 不经调度立即执行, 确保在安装器出现前完成生命周期观察者的注册.
            launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val result = WizardUi.launchAndAwaitReturn(activity, SYSTEM_INSTALLER_LEAVE_TIMEOUT_MILLIS) { installJob.start(); true }
                    if (result == WizardUi.ReturnResult.RETURNED && !installJob.isCompleted) {
                        delay(SYSTEM_INSTALLER_RETURN_GRACE_MILLIS)
                        if (!installJob.isCompleted) {
                            notConfirmed = true
                            installJob.cancel()
                        }
                    }
                } finally {
                    installJob.start()
                }
            }
        } else {
            installJob.start()
            null
        }
        try {
            when (val result = installJob.await()) {
                PackageInstallRouter.AwaitResult.Success -> {
                    // The success broadcast can come before the installer's result screen closes. zh-CN: 成功广播可能早于安装结果页面的关闭.
                    watcher?.join()
                    RouteResult.Success
                }
                is PackageInstallRouter.AwaitResult.Failure -> RouteResult.Failure(result.detail)
            }
        } catch (e: CancellationException) {
            ensureActive()
            if (notConfirmed) RouteResult.Failure(app.getString(R.string.text_plugin_install_wizard_install_not_confirmed)) else RouteResult.Cancelled
        } finally {
            watcher?.cancel()
        }
    }

    private companion object {
        /** As in the plugin install wizard. zh-CN: 与插件安装向导相同. */
        const val SYSTEM_INSTALLER_LEAVE_TIMEOUT_MILLIS = 10_000L
        const val SYSTEM_INSTALLER_RETURN_GRACE_MILLIS = 3_000L
    }
}
