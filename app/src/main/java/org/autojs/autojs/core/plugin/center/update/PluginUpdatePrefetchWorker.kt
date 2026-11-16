package org.autojs.autojs.core.plugin.center.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterViewModel
import org.autojs.autojs.core.plugin.center.PluginIndexSyncScheduler
import org.autojs.autojs.core.plugin.center.PluginOnlineSettingsStore
import org.autojs.autojs.core.plugin.center.PluginUpdateCheckStore
import org.autojs.autojs.core.plugin.center.download.PluginDownloadRequest
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey
import org.autojs.autojs.core.plugin.center.download.PluginPackageMeta
import org.autojs.autojs.core.plugin.center.download.PluginPackageRetention
import org.autojs.autojs.core.plugin.center.download.PluginPackageStore
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.plugin.nativealign.NativePageSize
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.util.AndroidUtils

/**
 * The prefetch of update packages (plugin-center P6.2, D9, T13): a one-time task that the daily index sync enqueues while
 * "Prefetch update packages" is on, and that runs on an unmetered network while neither the battery nor the storage is
 * low. It downloads the updates "Update all" would tick ([PluginUpdatableSet], T15: installed plugins whose update check
 * is on, no reinstall below the installed version, nothing that may not fit the device) through the download manager
 * with the same requests as the rows ([PluginDownloads.requestFor]), as prefetched packages that do not install, so the
 * rows show them as downloaded and their update needs no request (P6.3).
 *
 * - Room: only what the store limit leaves free (D3, 2 GiB, after the retention rules ran), so nothing the user downloaded
 *   is evicted for it; prefetched packages go first when the store evicts ([PluginPackageRetention]).
 * - A stop by the system (the network became metered, the battery low) leaves the downloads it started; their `.part`
 *   stays for the next run to resume. Downloads a user request joined meanwhile go on.
 * - The switch on schedules the daily index sync ([PluginIndexSyncScheduler], which nothing scheduled before), off
 *   cancels the sync and this task.
 *
 * zh-CN: 更新包预下载 (plugin-center P6.2, D9, T13): "预下载更新包" 打开时由每天一次的索引同步入队的一次性任务, 在不计流量的网络上, 且电量与存储都不低时运行.
 * 它经下载管理器, 用与列表行相同的请求 ([PluginDownloads.requestFor]) 下载 "全部更新" 会勾选的更新 ([PluginUpdatableSet], T15: 已安装且检查更新开着的插件,
 * 不含低于已安装版本的重装, 不含可能不适用本机的更新), 作为不安装的预下载安装包, 因此列表行显示为已下载, 更新时无需请求 (P6.3).
 * 空间: 只用仓库上限 (D3, 2 GiB, 先执行保留规则) 剩下的部分, 不为它驱逐用户下载的安装包; 仓库驱逐时预下载的安装包优先 ([PluginPackageRetention]).
 * 被系统停止 (网络变为按流量计费, 电量低) 时离开它开始的下载, 其 `.part` 留给下次运行续传; 期间有用户请求并入的下载继续进行.
 * 打开开关时安排每天一次的索引同步 ([PluginIndexSyncScheduler], 此前没有任何地方安排它), 关闭时取消同步与本任务.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class PluginUpdatePrefetchWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        if (!isEnabled()) {
            log("Plugin update prefetch skipped: switched off.")
            return Result.success()
        }
        PluginPackageStores.cleanup(app, force = true)
        val items = runCatching { PluginCenterViewModel().snapshotItems(app) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrElse {
                log("Plugin update prefetch skipped: the list cannot be built (${it.message ?: it.javaClass.simpleName}).")
                return Result.success()
            }
        val entries = PluginUpdatableSet.of(items, { PluginUpdateCheckStore.isEnabled(it) }, AndroidUtils.deviceFilteredAbiList, NativePageSize.current())
        val reinstalls = PluginDownloads.reinstalls(app)
        val requests = PluginUpdatePrefetchPlan.targets(entries).mapNotNull { entry ->
            if (reinstalls.isPlanned(entry.packageName)) return@mapNotNull null
            PluginDownloads.requestFor(app, entry.url, entry.sha256)?.let(PluginUpdatePrefetchPlan::prefetchOf)
        }
        val store = PluginPackageStores.store(app)
        val plan = PluginUpdatePrefetchPlan.budget(requests, store.entries(), PluginPackageRetention.Limits().maxTotalBytes)
        val manager = PluginDownloads.manager(app)
        val started = plan.fetch.filter { manager.enqueuePrefetch(it) }
        log(
            "Plugin update prefetch: ${entries.size} updatable, ${requests.size} to prefetch, ${plan.stored.size} already stored, " +
                    "${started.size} started (${plan.fetch.sumOf { it.sizeBytes ?: 0L }} B of ${plan.freeBytes} B free), " +
                    "${plan.noRoom.size} without room, ${plan.unknownSize.size} of unknown size, ${plan.fetch.size - started.size} busy.",
        )
        try {
            // Downloads run in the manager's scope; the task waits for them, so the system keeps the process for it.
            // zh-CN: 下载在管理器的作用域中运行; 任务等待它们结束, 系统因此为任务保留进程.
            while (started.any { manager.isRunning(it.packageName) || manager.state(it.packageName).isActive }) delay(POLL_MILLIS)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                val left = started.count { manager.cancelPrefetch(it.packageName, it.key) }
                log("Plugin update prefetch stopped by the system: $left download(s) left, their parts stay for the next run.")
            }
            throw e
        }
        val ready = started.count { store.hasFinishedPackage(it.key) }
        log("Plugin update prefetch finished: $ready of ${started.size} ready.")
        return Result.success()
    }

    companion object {

        const val UNIQUE_WORK_NAME = "plugin_update_prefetch"

        private const val POLL_MILLIS = 1000L

        /** The switch and the automatic update check it depends on. zh-CN: 开关及其所依赖的自动检查更新. */
        fun isEnabled(): Boolean =
            PluginCenterKeys.PLUGIN_CENTER_PREFETCH_UPDATES.get() && PluginOnlineSettingsStore.isAutoCheckUpdatesEnabled()

        /** The constraints of T13. zh-CN: T13 的约束. */
        fun constraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .build()

        /**
         * Enqueues a prefetch unless one is waiting or running (the index sync succeeded, T13).
         * zh-CN: 入队一次预下载, 已有等待或运行中的则保留 (索引同步成功后, T13).
         */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<PluginUpdatePrefetchWorker>().setConstraints(constraints()).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
            log("Plugin update prefetch enqueued.")
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        /**
         * "Prefetch update packages" changed (P6.1): on schedules the daily index sync, off cancels it and the prefetch.
         * zh-CN: "预下载更新包" 变化 (P6.1): 打开时安排每天一次的索引同步, 关闭时取消同步与预下载.
         */
        fun onSwitchChanged(context: Context, enabled: Boolean) {
            val app = context.applicationContext
            if (enabled) {
                PluginIndexSyncScheduler.schedulePeriodicSync(app)
                log("Plugin update prefetch switched on: the daily index sync is scheduled.")
            } else {
                cancel(app)
                PluginIndexSyncScheduler.cancelPeriodicSync(app)
                log("Plugin update prefetch switched off: the daily index sync and the prefetch are cancelled.")
            }
        }

        private fun log(message: String) = PluginPackageStores.log(message)
    }
}

/**
 * What a prefetch run downloads (plugin-center P6.2, D9, T13, T15), as pure functions for the tests.
 * zh-CN: 一次预下载运行要下载的内容 (plugin-center P6.2, D9, T13, T15), 以纯函数给出, 便于测试.
 */
object PluginUpdatePrefetchPlan {

    /**
     * The entries of the updatable set that a prefetch takes: those "Update all" ticks by default (an update that may not
     * fit the device is left to the user) with a package URL and a SHA-256 (only index packages are stored, T1).
     * zh-CN: 预下载从可更新集合中取用的条目: "全部更新" 默认勾选的 (可能不适用本机的更新留给用户决定), 且有安装包 URL 与 SHA-256 (仓库只存索引安装包, T1).
     */
    fun targets(entries: List<PluginUpdatableSet.Entry>): List<PluginUpdatableSet.Entry> =
        entries.filter { it.isSelectedByDefault && it.url.isNotBlank() && PluginPackageKey.normalizeSha256(it.sha256) != null }

    /** The request of a row's update as a prefetch: the same package, not installed (T13). zh-CN: 列表行的更新请求改作预下载: 同一个安装包, 不安装 (T13). */
    fun prefetchOf(request: PluginDownloadRequest): PluginDownloadRequest =
        request.copy(origin = PluginPackageMeta.Origin.PREFETCH, installWhenReady = false)

    /**
     * The split of [requests] by the room the store leaves: [Budget.fetch] fits into [Budget.freeBytes] (the limit minus
     * everything stored, parts included), counting only what each still lacks (a `.part` resumes), in the given order;
     * [Budget.stored] already has its package; [Budget.noRoom] does not fit; [Budget.unknownSize] has no size to count.
     * zh-CN: 按仓库剩余空间划分 [requests]: [Budget.fetch] 能放入 [Budget.freeBytes] (上限减去已存的全部内容, 含 `.part`), 只计各自仍缺少的部分
     * (`.part` 会续传), 按给定顺序; [Budget.stored] 已有安装包; [Budget.noRoom] 放不下; [Budget.unknownSize] 没有可计的大小.
     */
    fun budget(requests: List<PluginDownloadRequest>, stored: List<PluginPackageStore.EntryInfo>, maxTotalBytes: Long): Budget {
        val byKey = stored.associateBy { it.key }
        var free = (maxTotalBytes - stored.sumOf { it.totalBytes }).coerceAtLeast(0L)
        val freeBytes = free
        val fetch = ArrayList<PluginDownloadRequest>()
        val ready = ArrayList<PluginDownloadRequest>()
        val noRoom = ArrayList<PluginDownloadRequest>()
        val unknown = ArrayList<PluginDownloadRequest>()
        for (request in requests.distinctBy { it.packageName }) {
            val entry = byKey[request.key]
            if (entry?.hasPackage == true) {
                ready += request
                continue
            }
            val size = request.sizeBytes?.takeIf { it > 0 }
            if (size == null) {
                unknown += request
                continue
            }
            val lacking = (size - (entry?.partBytes ?: 0L)).coerceAtLeast(0L)
            if (lacking > free) {
                noRoom += request
                continue
            }
            free -= lacking
            fetch += request
        }
        return Budget(fetch, ready, noRoom, unknown, freeBytes)
    }

    data class Budget(
        val fetch: List<PluginDownloadRequest>,
        val stored: List<PluginDownloadRequest>,
        val noRoom: List<PluginDownloadRequest>,
        val unknownSize: List<PluginDownloadRequest>,
        val freeBytes: Long,
    )
}
