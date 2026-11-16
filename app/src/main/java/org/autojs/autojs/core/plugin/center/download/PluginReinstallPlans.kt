package org.autojs.autojs.core.plugin.center.download

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * Reinstalls of a matched version lower than the installed one (plugin-center P3.5): Android installs no lower version
 * over an app, so after the user confirms, the package is downloaded and its SHA-256 checked first, then the installed
 * plugin is uninstalled through the system, and once it is gone the package installs from the store without another
 * download, while a Plugin Center page is shown (D5; otherwise it rests as downloaded).
 *
 * - [start]: downloads (or checks again) the package; when it is ready and a page is shown, [Uninstaller] asks the system
 *   to uninstall the plugin, with a result; without a page the package rests as downloaded and the next confirmation
 *   asks at once.
 * - [onUninstallReturned]: the uninstall dialog returned. The plugin is gone: the plan goes on as below. The plugin is
 *   still there (the dialog was cancelled, or the uninstallation failed): the plan ends, the package rests as downloaded
 *   and a new confirmation starts a new plan without a download (Q33 B).
 * - [onUninstalled]: the package broadcast of a page, or [resume] when a page is shown again, ends the plan: the package
 *   goes to the download manager with the installation asked for (a cache hit, then the install coordinator).
 * - Plans are kept in the metadata of their package in the store (Q33 B), which holds the package for them in every
 *   process (the retention rules would delete a package below the installed version); [restore] picks them up after a
 *   process start. A cancelled or failed download ends the plan, as do a plugin whose installed version changed and a
 *   plan older than [MAX_AGE_MILLIS] (D3, 7 days) found by [restore].
 *
 * zh-CN: 配套版本低于已安装版本时的重新安装 (plugin-center P3.5): Android 不允许在应用上安装更低的版本, 因此用户确认后先下载安装包并核对 SHA-256,
 * 再经系统卸载已安装的插件, 插件卸载后无需再次下载, 在插件中心页面显示时从仓库安装该安装包 (D5; 否则停在 "已下载").
 * [start]: 下载 (或重新校验) 安装包; 就绪且有页面显示时由 [Uninstaller] 以带结果的方式请求系统卸载插件; 没有页面时安装包停在 "已下载", 下次确认时立即请求卸载.
 * [onUninstallReturned]: 卸载对话框已返回. 插件已移除: 计划按下述继续. 插件仍在 (对话框被取消, 或卸载失败): 计划结束, 安装包停在 "已下载",
 * 再次确认会开始新的计划且无需下载 (Q33 B).
 * [onUninstalled]: 页面的包广播, 或页面再次显示时的 [resume], 结束计划: 安装包交给下载管理器并要求安装 (命中缓存后交给安装协调器).
 * 计划记录在仓库中其安装包的元数据里 (Q33 B), 仓库因此在每个进程中都为它持有安装包 (保留规则会删除低于已安装版本的安装包); 进程启动后由 [restore] 重新接管.
 * 下载被取消或失败即结束计划; [restore] 发现已安装版本变化或计划超过 [MAX_AGE_MILLIS] (D3, 7 天) 时也结束计划.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 * Modified by Claude (Opus 5.5) as of Nov 16, 2026.
 */
class PluginReinstallPlans(
    private val manager: PluginDownloadManager,
    private val store: Store,
    private val device: Device,
    private val uninstaller: Uninstaller,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {

    interface Store {
        fun markInUse(key: String)

        fun releaseInUse(key: String)

        fun hasPackage(key: String): Boolean

        /** Writes the plan of [request] into the metadata of its package, or removes it with null (Q33 B). zh-CN: 把 [request] 的计划写入其安装包的元数据, null 为移除 (Q33 B). */
        fun savePlan(request: PluginDownloadRequest, plan: PluginPackageMeta.ReinstallPlan?)

        /** The plans kept in the store, for [restore]. zh-CN: 仓库中保留的计划, 供 [restore] 使用. */
        fun savedPlans(): List<SavedPlan>
    }

    /** A plan read from the store. zh-CN: 从仓库读到的计划. */
    data class SavedPlan(val request: PluginDownloadRequest, val plan: PluginPackageMeta.ReinstallPlan)

    fun interface Device {
        fun installedVersionCode(packageName: String): Long?
    }

    /** The system uninstallation with a result (Q33 B). zh-CN: 带结果的系统卸载 (Q33 B). */
    interface Uninstaller {
        /**
         * Asks the system, from a shown page, to uninstall [packageName]; [onReturned] runs once its dialog returns, whatever
         * the user chose. False without a page.
         * zh-CN: 在显示中的页面上请求系统卸载 [packageName]; 对话框返回后 (无论用户如何选择) 调用 [onReturned]. 没有页面时返回 false.
         */
        suspend fun uninstall(packageName: String, onReturned: () -> Unit): Boolean

        /**
         * Picks up, on a shown page, the result of an earlier request whose page was recreated meanwhile (a rotation, or a
         * process restart that kept the page state).
         * zh-CN: 在显示中的页面上接收先前请求的结果, 其页面在此期间被重建 (旋转屏幕, 或保留了页面状态的进程重启).
         */
        fun collect(packageName: String, onReturned: () -> Unit) {}

        /** The plan of [packageName] ended: a pending request is no longer of interest. zh-CN: [packageName] 的计划已结束: 不再关心待返回的请求. */
        fun forget(packageName: String) {}
    }

    private class Plan(val request: PluginDownloadRequest, @Volatile var record: PluginPackageMeta.ReinstallPlan) {
        var job: Job? = null
    }

    private val plans = ConcurrentHashMap<String, Plan>()

    private val restoreLock = Mutex()

    @Volatile
    private var restored = false

    fun isPlanned(packageName: String): Boolean = plans.containsKey(packageName)

    /** The user confirmed the reinstall of [request]. zh-CN: 用户确认重新安装 [request]. */
    fun start(request: PluginDownloadRequest) {
        val packageName = request.packageName
        val record = PluginPackageMeta.ReinstallPlan(
            plannedAt = clock(),
            title = request.title,
            signerSha256 = request.signerSha256.sorted(),
            confirmBeforeInstall = request.confirmBeforeInstall,
            replacesVersionCode = device.installedVersionCode(packageName),
        )
        val plan = Plan(request, record)
        store.markInUse(request.key)
        plans.put(packageName, plan)?.let { old ->
            old.job?.cancel()
            store.releaseInUse(old.request.key)
            if (old.request.key != request.key) store.savePlan(old.request, null)
        }
        store.savePlan(request, record)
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
            // A state the store no longer backs still counts when the package is there. zh-CN: 仓库中仍有安装包时, 不再由仓库支撑的状态同样算作已下载.
            val downloaded = settled is PluginDownloadState.Downloaded || (settled == PluginDownloadState.Idle && store.hasPackage(key))
            if (!downloaded) {
                log("Plugin reinstall of $packageName ends: the download did not finish (${settled.javaClass.simpleName}).")
                end(packageName, plan)
                return@launch
            }
            askToUninstall(packageName, plan)
        }
    }

    private suspend fun askToUninstall(packageName: String, plan: Plan) {
        if (!isInstalled(packageName)) {
            onUninstalled(packageName)
            return
        }
        if (!uninstaller.uninstall(packageName) { onUninstallReturned(packageName) }) {
            log("Plugin reinstall of $packageName waits: no page is shown to uninstall from.")
            return
        }
        if (plans[packageName] !== plan) return
        plan.record = plan.record.copy(uninstallAskedAt = clock())
        store.savePlan(plan.request, plan.record)
    }

    /**
     * The uninstall dialog of [packageName] returned (Q33 B): the plugin is gone, so its package installs; or it is still
     * there, so the plan ends and the package rests as downloaded.
     * zh-CN: [packageName] 的卸载对话框已返回 (Q33 B): 插件已移除, 则安装其安装包; 插件仍在, 则计划结束, 安装包停在 "已下载".
     */
    fun onUninstallReturned(packageName: String) {
        val plan = plans[packageName] ?: return
        if (!isInstalled(packageName)) {
            onUninstalled(packageName)
            return
        }
        log("Plugin reinstall of $packageName ends: the uninstall dialog returned with the plugin still installed.")
        end(packageName, plan)
    }

    /**
     * The plugin left the device: its package installs from the store (D5). False without a plan.
     * zh-CN: 插件已从设备上移除: 从仓库安装其安装包 (D5). 没有计划时返回 false.
     */
    fun onUninstalled(packageName: String): Boolean {
        val plan = plans[packageName] ?: return false
        if (isInstalled(packageName)) return false
        if (!plans.remove(packageName, plan)) return false
        plan.job?.cancel()
        uninstaller.forget(packageName)
        store.savePlan(plan.request, null)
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

    /**
     * A Plugin Center page is shown again: plans whose plugin is gone go on, and a page recreated since an uninstallation
     * was asked for picks up its result. Plans kept from an earlier process are read first ([restore]).
     * zh-CN: 插件中心页面再次显示: 插件已移除的计划继续进行, 自请求卸载以来被重建的页面接收其结果. 先读入之前进程保留的计划 ([restore]).
     */
    suspend fun resume() {
        restore()
        for ((packageName, plan) in plans.entries.toList()) {
            if (onUninstalled(packageName)) continue
            if (plan.record.uninstallAskedAt != null) uninstaller.collect(packageName) { onUninstallReturned(packageName) }
        }
    }

    /**
     * Picks up the plans kept in the store, once per process (Q33 B). A plan ends instead when its package is not there (the
     * process ended during the download), when the installed version is no longer the one it replaces, or when it is older
     * than [MAX_AGE_MILLIS].
     * zh-CN: 接管仓库中保留的计划, 每个进程一次 (Q33 B). 安装包不在 (进程在下载期间结束), 已安装的版本不再是它要替换的版本, 或计划超过 [MAX_AGE_MILLIS] 时,
     * 改为结束该计划.
     */
    suspend fun restore() {
        if (restored) return
        restoreLock.withLock {
            if (restored) return
            val saved = runCatching { store.savedPlans() }.onFailure { log("Plugin reinstall plans cannot be read: $it") }.getOrDefault(emptyList())
            for ((request, record) in saved) {
                val packageName = request.packageName
                val current = plans[packageName]
                if (current != null) {
                    // A plan of this process came first. zh-CN: 本进程的计划在先.
                    if (current.request.key != request.key) store.savePlan(request, null)
                    continue
                }
                val installed = device.installedVersionCode(packageName)
                val reason = when {
                    !store.hasPackage(request.key) -> "its package is not there"
                    clock() - record.plannedAt > MAX_AGE_MILLIS -> "it is older than ${MAX_AGE_MILLIS / PluginPackageRetention.DAY_MILLIS} days"
                    installed != null && record.replacesVersionCode != null && installed != record.replacesVersionCode -> "the installed version changed"
                    else -> null
                }
                if (reason != null) {
                    log("Plugin reinstall of $packageName ends at the process start: $reason.")
                    store.savePlan(request, null)
                    continue
                }
                store.markInUse(request.key)
                if (plans.putIfAbsent(packageName, Plan(request, record)) != null) {
                    store.releaseInUse(request.key)
                    continue
                }
                log("Plugin reinstall of $packageName restored: ${request.key.take(12)}${if (installed == null) ", the plugin is gone" else ""}.")
            }
            restored = true
        }
    }

    fun cancel(packageName: String) {
        plans[packageName]?.let { end(packageName, it) }
    }

    private fun end(packageName: String, plan: Plan) {
        if (!plans.remove(packageName, plan)) return
        plan.job?.cancel()
        uninstaller.forget(packageName)
        store.savePlan(plan.request, null)
        store.releaseInUse(plan.request.key)
    }

    private fun isInstalled(packageName: String) = device.installedVersionCode(packageName) != null

    companion object {

        /** A plan the user has not acted on for this long ends (D3: packages unused for 7 days go). zh-CN: 用户这么久没有处理的计划结束 (D3: 7 天未用的安装包删除). */
        val MAX_AGE_MILLIS = PluginPackageRetention.Limits().maxIdleMillis

        /**
         * The request of a plan kept in [meta] (Q33 B); null when the metadata lacks a part of it.
         * zh-CN: [meta] 中保留的计划对应的请求 (Q33 B); 元数据缺少其中某项时为 null.
         */
        fun savedPlanOf(meta: PluginPackageMeta): SavedPlan? {
            val plan = meta.reinstall ?: return null
            val packageName = meta.packageName ?: return null
            val url = meta.url ?: return null
            val sha256 = meta.sha256?.takeIf { it == meta.key } ?: return null
            val request = PluginDownloadRequest(
                packageName = packageName,
                title = plan.title,
                url = url,
                sha256 = sha256,
                sizeBytes = meta.sizeBytes,
                versionCode = meta.versionCode,
                signerSha256 = plan.signerSha256.toSet(),
                confirmBeforeInstall = plan.confirmBeforeInstall,
            )
            return SavedPlan(request, plan)
        }

        /** The metadata a plan creates for [request] before its download starts. zh-CN: 计划在下载开始之前为 [request] 创建的元数据. */
        fun baseMetaOf(request: PluginDownloadRequest) = PluginPackageMeta(
            key = request.key,
            url = request.url,
            packageName = request.packageName,
            versionCode = request.versionCode?.takeIf { it > 0 },
            sizeBytes = request.sizeBytes?.takeIf { it > 0 },
            sha256 = request.sha256,
            origin = PluginPackageMeta.Origin.USER,
        )
    }
}

/**
 * The system uninstallation of [PluginReinstallPlans] (Q33 B): `ACTION_UNINSTALL_PACKAGE` with `EXTRA_RETURN_RESULT`,
 * started for a result from the activity of the current install host (T17) through its result registry under a key per
 * package, so a page recreated while the dialog is shown gets the result once [collect] registers the same key again.
 * The registration ends with the result, with the plan ([forget]) or with its activity.
 *
 * zh-CN: [PluginReinstallPlans] 的系统卸载 (Q33 B): 带 `EXTRA_RETURN_RESULT` 的 `ACTION_UNINSTALL_PACKAGE`, 经当前安装宿主 (T17) 所在 Activity 的结果登记表,
 * 以每个包一个键请求结果启动; 对话框显示期间页面被重建时, [collect] 以同一个键重新登记即可收到结果. 登记在收到结果, 计划结束 ([forget]) 或其 Activity 销毁时结束.
 */
internal class AndroidReinstallUninstaller(private val hosts: PluginInstallHosts) : PluginReinstallPlans.Uninstaller {

    private class Pending(val activity: WeakReference<ComponentActivity>, val launcher: ActivityResultLauncher<Intent>, val observer: DefaultLifecycleObserver)

    /** Package name -> its registration. Main thread only. zh-CN: 包名 -> 其登记. 只在主线程访问. */
    private val pending = HashMap<String, Pending>()

    private val main = Handler(Looper.getMainLooper())

    override suspend fun uninstall(packageName: String, onReturned: () -> Unit): Boolean = withContext(Dispatchers.Main) {
        val activity = hosts.currentHost()?.activity ?: return@withContext false
        val launcher = register(activity, packageName, onReturned) ?: return@withContext true
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, "package:$packageName".toUri()).putExtra(Intent.EXTRA_RETURN_RESULT, true)
        runCatching { launcher.launch(intent) }
            .onFailure { PluginPackageStores.log("Plugin reinstall of $packageName cannot ask for the uninstallation: $it") }
            .isSuccess.also { if (!it) forgetNow(packageName) }
    }

    override fun collect(packageName: String, onReturned: () -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { collect(packageName, onReturned) }
            return
        }
        val activity = hosts.currentHost()?.activity ?: return
        if (pending[packageName]?.activity?.get() === activity) return
        register(activity, packageName, onReturned)
    }

    override fun forget(packageName: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) forgetNow(packageName) else main.post { forgetNow(packageName) }
    }

    /** Registers [packageName] on [activity]; null when a pending result was delivered at once. zh-CN: 在 [activity] 上登记 [packageName]; 待处理的结果被立即送达时为 null. */
    private fun register(activity: ComponentActivity, packageName: String, onReturned: () -> Unit): ActivityResultLauncher<Intent>? {
        forgetNow(packageName)
        var delivered = false
        var registered: ActivityResultLauncher<Intent>? = null
        val launcher = activity.activityResultRegistry.register(KEY_PREFIX + packageName, ActivityResultContracts.StartActivityForResult()) { result ->
            delivered = true
            // Null while the registry delivers a pending result from within register. zh-CN: 登记表在 register 内送达待处理结果时为 null.
            registered?.let { if (pending[packageName]?.launcher === it) forgetNow(packageName) else it.unregister() }
            PluginPackageStores.log("Plugin reinstall of $packageName: the uninstall dialog returned (result ${result.resultCode}).")
            onReturned()
        }
        if (delivered) {
            launcher.unregister()
            return null
        }
        registered = launcher
        val observer = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (pending[packageName]?.launcher === launcher) forgetNow(packageName)
            }
        }
        activity.lifecycle.addObserver(observer)
        pending[packageName] = Pending(WeakReference(activity), launcher, observer)
        return launcher
    }

    private fun forgetNow(packageName: String) {
        val entry = pending.remove(packageName) ?: return
        entry.launcher.unregister()
        entry.activity.get()?.lifecycle?.removeObserver(entry.observer)
    }

    private companion object {
        const val KEY_PREFIX = "org.autojs.autojs.plugin-center.reinstall-uninstall:"
    }
}
