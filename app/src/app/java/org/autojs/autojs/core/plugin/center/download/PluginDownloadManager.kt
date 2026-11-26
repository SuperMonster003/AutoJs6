package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The application-wide download manager of Plugin Center (plugin-center T6, D4): downloads of index packages live in
 * its own scope ([scope], a SupervisorJob on IO in the app), so leaving a page or rotating the screen no longer stops
 * them; an ended process stops them and the next download resumes from the `.part` (T3).
 *
 * - [states] maps package names to their [PluginDownloadState]; [stateOf] is one package's flow, for a list row (T9).
 * - [enqueue] joins a running download of the same package and key (T5), replaces one of another key, and starts at
 *   most [maxParallel] downloads at a time; the others wait as [PluginDownloadState.Queued] in arrival order.
 * - [cancel] leaves the download: the state rests as [PluginDownloadState.Partial] while the `.part` stays, or goes back
 *   to what the store holds.
 * - A finished package becomes [PluginDownloadState.Downloaded]; with [PluginDownloadRequest.installWhenReady] it goes
 *   to [readyHandler] (the install coordinator, T7), which owns the states from then on.
 * - [restore] rebuilds the resting states from the store after a process start: finished packages and unfinished parts
 *   of index packages whose version is not installed yet.
 *
 * zh-CN: 插件中心的应用级下载管理器 (plugin-center T6, D4): 索引安装包的下载运行在它自己的作用域 ([scope], 应用中为 IO 上的 SupervisorJob),
 * 离开页面或旋转屏幕不再中断下载; 进程结束会中断下载, 下一次下载从 `.part` 续传 (T3).
 * [states] 为包名到 [PluginDownloadState] 的映射; [stateOf] 为单个包的状态流, 供列表行使用 (T9). [enqueue] 合并同包同键的进行中下载 (T5), 替换不同键的下载,
 * 同时最多开始 [maxParallel] 个下载, 其余按到达顺序以 [PluginDownloadState.Queued] 等待. [cancel] 离开下载: `.part` 保留时状态停在
 * [PluginDownloadState.Partial], 否则回到仓库中已有的内容. 下载完成的安装包变为 [PluginDownloadState.Downloaded]; 带有
 * [PluginDownloadRequest.installWhenReady] 时交给 [readyHandler] (安装协调器, T7), 之后的状态由它负责. [restore] 在进程启动后按仓库内容重建静止状态:
 * 版本尚未安装的索引安装包的已完成文件与未完成部分.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
class PluginDownloadManager(
    private val fetcher: Fetcher,
    private val store: StoreView,
    private val scope: CoroutineScope,
    val maxParallel: Int = DEFAULT_MAX_PARALLEL,
    private val retriesPerDownload: Int = PluginPackageFetcher.DEFAULT_RETRY_DELAYS_MILLIS.size,
    private val log: (String) -> Unit = {},
) {

    /** [PluginPackageFetcher.fetch], replaceable in tests. zh-CN: [PluginPackageFetcher.fetch], 测试中可替换. */
    fun interface Fetcher {
        suspend fun fetch(request: PluginPackageFetcher.Request, cancelFlag: AtomicBoolean, listener: PluginPackageFetcher.Listener): PluginPackageFetcher.Outcome
    }

    /** What the manager reads from the package store and the device. zh-CN: 管理器从安装包仓库与设备读取的信息. */
    interface StoreView {
        fun entries(): List<PluginPackageStore.EntryInfo>

        fun entry(key: String): PluginPackageStore.EntryInfo?

        fun installedVersionCode(packageName: String): Long?

        /** A user request joined a prefetch whose package is ready (T13). zh-CN: 用户请求并入了安装包已就绪的预下载 (T13). */
        fun claimForUser(key: String) {}
    }

    /** A package that is ready to install, freshly fetched or checked again. zh-CN: 可以安装的安装包, 刚获取或刚重新校验. */
    data class ReadyPackage(val request: PluginDownloadRequest, val file: File, val sha256: String, val sizeBytes: Long, val reused: Boolean) {
        val target: PluginDownloadTarget get() = request.target
    }

    /** Receives ready packages whose request asked for an installation (T7). zh-CN: 接收请求安装的就绪安装包 (T7). */
    fun interface ReadyHandler {
        fun onReady(ready: ReadyPackage)
    }

    enum class Enqueued {
        /** A new download (or check of a cached package) started or queued. zh-CN: 新的下载 (或缓存安装包的检查) 已开始或排队. */
        STARTED,

        /** The request joined the download or installation already running for this package and key. zh-CN: 请求并入该包同键的进行中下载或安装. */
        JOINED,
    }

    @Volatile
    var readyHandler: ReadyHandler? = null

    private val lock = Any()

    private class Task(val request: PluginDownloadRequest) {
        val cancelFlag = AtomicBoolean(false)
        @Volatile var installWhenReady = request.installWhenReady

        /** A user request joined this prefetch: [cancelPrefetch] leaves it alone (T13). zh-CN: 用户请求并入了本预下载: [cancelPrefetch] 不再结束它 (T13). */
        @Volatile var userJoined = false
        var job: Job? = null
    }

    /** Package name -> its running download. zh-CN: 包名 -> 其进行中的下载. */
    private val tasks = HashMap<String, Task>()

    private val permits = Semaphore(maxParallel)

    private val _states = MutableStateFlow<Map<String, PluginDownloadState>>(emptyMap())

    /** Every package that is not [PluginDownloadState.Idle]. zh-CN: 所有不处于 [PluginDownloadState.Idle] 的安装包. */
    val states: StateFlow<Map<String, PluginDownloadState>> = _states.asStateFlow()

    fun state(packageName: String): PluginDownloadState = _states.value[packageName] ?: PluginDownloadState.Idle

    fun stateOf(packageName: String): Flow<PluginDownloadState> =
        _states.map { it[packageName] ?: PluginDownloadState.Idle }.distinctUntilChanged()

    /** Starts, joins or replaces the download of [request] (T5, T6). zh-CN: 开始, 合并或替换 [request] 的下载 (T5, T6). */
    fun enqueue(request: PluginDownloadRequest): Enqueued = synchronized(lock) {
        val packageName = request.packageName
        val running = tasks[packageName]
        if (running != null && running.request.key == request.key && !running.cancelFlag.get()) {
            if (request.installWhenReady) running.installWhenReady = true
            if (request.origin == PluginPackageMeta.Origin.USER) running.userJoined = true
            log("Plugin download of $packageName joins the running one (${request.key.take(12)}).")
            return Enqueued.JOINED
        }
        val current = _states.value[packageName]
        if (running == null && current is PluginDownloadState.Installing && current.target.key == request.key) {
            return Enqueued.JOINED
        }
        if (running != null) {
            // Another release of the same plugin: the newer request wins, the old `.part` stays for the retention rules.
            // zh-CN: 同一插件的另一个发布: 以新请求为准, 旧的 `.part` 交给保留规则处理.
            log("Plugin download of $packageName (${running.request.key.take(12)}) is replaced by ${request.key.take(12)}.")
            running.cancelFlag.set(true)
            running.job?.cancel()
        }
        val task = Task(request)
        tasks[packageName] = task
        setState(packageName, PluginDownloadState.Queued(request.target))
        task.job = scope.launch { run(task) }
        Enqueued.STARTED
    }

    /**
     * Leaves the download of [packageName]; false when none runs. The state rests on what the store holds afterwards.
     * zh-CN: 离开 [packageName] 的下载; 没有进行中的下载时返回 false. 之后的状态取决于仓库中留下的内容.
     */
    fun cancel(packageName: String): Boolean = synchronized(lock) {
        val task = tasks[packageName] ?: return false
        log("Plugin download of $packageName cancelled.")
        task.cancelFlag.set(true)
        task.job?.cancel()
        true
    }

    fun isRunning(packageName: String): Boolean = synchronized(lock) { tasks[packageName] != null }

    /**
     * Starts the prefetch of [request] (plugin-center P6.2, T13: origin [PluginPackageMeta.Origin.PREFETCH], no installation
     * asked for), unless the package already has a download or an installation in hand: a prefetch never replaces or joins
     * what the user started. False when skipped.
     * zh-CN: 开始 [request] 的预下载 (plugin-center P6.2, T13: 来源为 [PluginPackageMeta.Origin.PREFETCH], 不要求安装), 除非该包已有进行中的下载或安装:
     * 预下载从不替换或并入用户发起的任务. 跳过时返回 false.
     */
    fun enqueuePrefetch(request: PluginDownloadRequest): Boolean = synchronized(lock) {
        require(request.origin == PluginPackageMeta.Origin.PREFETCH && !request.installWhenReady) { "Not a prefetch request: $request" }
        if (tasks[request.packageName] != null || state(request.packageName).isActive) return false
        enqueue(request) == Enqueued.STARTED
    }

    /**
     * Leaves the prefetch of [packageName] for [key] (the prefetch task was stopped, T13), unless a user request joined it.
     * The `.part` stays for the next download to resume. False when nothing was cancelled.
     * zh-CN: 离开 [packageName] 键为 [key] 的预下载 (预下载任务被停止, T13), 除非有用户请求并入. `.part` 保留, 供下一次下载续传. 没有取消任何内容时返回 false.
     */
    fun cancelPrefetch(packageName: String, key: String): Boolean = synchronized(lock) {
        val task = tasks[packageName] ?: return false
        if (task.request.key != key || task.request.origin != PluginPackageMeta.Origin.PREFETCH || task.userJoined || task.installWhenReady) return false
        cancel(packageName)
    }

    /**
     * Ends a failure the user has seen (plugin-center P3.3): the state rests on what the store holds for its package (a
     * part to resume, a package, or nothing). False when [packageName] is not failed or a new download runs.
     * zh-CN: 结束用户已查看的失败 (plugin-center P3.3): 状态回到仓库为该安装包保存的内容 (待续传的部分, 安装包, 或什么都没有). [packageName] 不处于失败,
     * 或已开始新的下载时返回 false.
     */
    fun dismissFailure(packageName: String): Boolean = synchronized(lock) {
        if (tasks[packageName] != null) return false
        val failed = _states.value[packageName] as? PluginDownloadState.Failed ?: return false
        setState(packageName, restingState(failed.target))
        true
    }

    /**
     * Reads again what the store holds for the resting state of [packageName], after its package or part was deleted
     * (plugin-center P3.4). Running downloads and installations keep their states.
     * zh-CN: 安装包或未完成部分被删除后, 按仓库内容重新得出 [packageName] 的静止状态 (plugin-center P3.4). 进行中的下载与安装保留其状态.
     */
    fun settle(packageName: String) = synchronized(lock) {
        if (tasks[packageName] != null) return@synchronized
        val state = _states.value[packageName] ?: return@synchronized
        if (state.isActive) return@synchronized
        val target = state.target ?: return@synchronized
        setState(packageName, restingState(target))
    }

    private suspend fun run(task: Task) {
        val request = task.request
        val packageName = request.packageName
        var ready: ReadyPackage? = null
        try {
            permits.withPermit {
                if (task.cancelFlag.get()) return@withPermit
                val entry = store.entry(request.key)
                val total = request.sizeBytes?.takeIf { it > 0 } ?: -1L
                updateIfCurrent(task) {
                    if (entry?.hasPackage == true) PluginDownloadState.Verifying(request.target, 0L, total)
                    else PluginDownloadState.Downloading(request.target, entry?.partBytes ?: 0L, total)
                }
                val outcome = fetcher.fetch(request.toFetchRequest(), task.cancelFlag, listenerFor(task))
                when (outcome) {
                    is PluginPackageFetcher.Outcome.Ready -> ready = ReadyPackage(request, outcome.file, outcome.sha256, outcome.sizeBytes, outcome.reused)
                    is PluginPackageFetcher.Outcome.Failed -> updateIfCurrent(task) {
                        PluginDownloadState.Failed(request.target, PluginDownloadFailure.Fetch(outcome.failure), outcome.failure.downloadedBytes, outcome.failure.totalBytes)
                    }
                    PluginPackageFetcher.Outcome.Cancelled -> updateIfCurrent(task) { restingState(request.target) }
                }
            }
        } catch (e: CancellationException) {
            updateIfCurrent(task) { restingState(request.target) }
            throw e
        } finally {
            if (ready != null && task.userJoined && request.origin == PluginPackageMeta.Origin.PREFETCH) runCatching { store.claimForUser(request.key) }
            val handoff = ready?.takeIf { task.installWhenReady && !task.cancelFlag.get() }
            synchronized(lock) {
                if (tasks[packageName] === task) {
                    tasks.remove(packageName)
                    ready?.let { setState(packageName, if (handoff != null) PluginDownloadState.Installing(it.target, waiting = true) else PluginDownloadState.Downloaded(it.target)) }
                }
            }
            handoff?.let { readyHandler?.onReady(it) ?: setStateIfStill(packageName, it.target.key, PluginDownloadState.Downloaded(it.target)) }
        }
    }

    private fun listenerFor(task: Task) = object : PluginPackageFetcher.Listener {
        val target = task.request.target
        var lastTotal = task.request.sizeBytes?.takeIf { it > 0 } ?: -1L
        var lastBytes = 0L

        override suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) {
            updateIfCurrent(task) { PluginDownloadState.Verifying(target, checkedBytes, totalBytes) }
        }

        override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {
            lastBytes = downloadedBytes
            if (totalBytes > 0) lastTotal = totalBytes
            updateIfCurrent(task) { PluginDownloadState.Downloading(target, downloadedBytes, if (totalBytes > 0) totalBytes else lastTotal) }
        }

        override suspend fun onRetry(retry: Int, delayMillis: Long, failure: PluginPackageFetcher.Failure) {
            if (failure.downloadedBytes > 0) lastBytes = failure.downloadedBytes
            updateIfCurrent(task) {
                PluginDownloadState.Downloading(target, lastBytes, lastTotal, PluginDownloadState.Retry(retry, retriesPerDownload, delayMillis, failure))
            }
        }
    }

    /**
     * Rebuilds the resting states from the store (a process start, or after a cleanup): for each package the finished file
     * of the highest version not installed yet, otherwise its unfinished part. Running downloads and installations keep
     * their states; resting states the store no longer backs go back to [PluginDownloadState.Idle].
     *
     * zh-CN: 按仓库内容重建静止状态 (进程启动或清理之后): 每个包取尚未安装的最高版本的已完成文件, 否则取其未完成部分. 进行中的下载与安装保留其状态;
     * 仓库中已没有依据的静止状态回到 [PluginDownloadState.Idle].
     */
    fun restore() {
        val resting = HashMap<String, Pair<PluginDownloadState, PluginPackageStore.EntryInfo>>()
        val installed = HashMap<String, Long?>()
        for (entry in store.entries()) {
            if (!PluginPackageKey.isSha256Key(entry.key)) continue
            val meta = entry.meta ?: continue
            val packageName = meta.packageName ?: continue
            val versionCode = meta.versionCode
            val installedVersion = installed.getOrPut(packageName) { store.installedVersionCode(packageName) }
            // A package below the installed version rests only while a reinstall plan holds it (P3.5, Q33 B).
            // zh-CN: 低于已安装版本的安装包只在重装计划持有时保留状态 (P3.5, Q33 B).
            if (installedVersion != null && versionCode != null && installedVersion >= versionCode && meta.reinstall == null) continue
            val target = PluginDownloadTarget(packageName, entry.key, versionCode, meta.sizeBytes, meta.url)
            val state = when {
                entry.hasPackage -> PluginDownloadState.Downloaded(target, meta.lastInstallFailure)
                entry.hasPart -> PluginDownloadState.Partial(target, entry.partBytes, meta.sizeBytes ?: -1L)
                else -> continue
            }
            val existing = resting[packageName]
            if (existing == null || prefers(state, entry, existing.first, existing.second)) resting[packageName] = state to entry
        }
        synchronized(lock) {
            val next = LinkedHashMap<String, PluginDownloadState>()
            _states.value.forEach { (name, state) -> if (state.isActive || name in tasks) next[name] = state }
            resting.forEach { (name, pair) -> if (name !in next) next[name] = pair.first }
            _states.value = next
        }
        log("Plugin download states restored: ${resting.size} resting.")
    }

    private fun prefers(candidate: PluginDownloadState, entry: PluginPackageStore.EntryInfo, current: PluginDownloadState, currentEntry: PluginPackageStore.EntryInfo): Boolean {
        val finished = candidate is PluginDownloadState.Downloaded
        val currentFinished = current is PluginDownloadState.Downloaded
        if (finished != currentFinished) return finished
        val version = candidate.target?.versionCode ?: 0L
        val currentVersion = current.target?.versionCode ?: 0L
        if (version != currentVersion) return version > currentVersion
        return entry.lastUsedAt > currentEntry.lastUsedAt
    }

    /** What the store holds for [target] once nothing runs for it. zh-CN: 没有进行中的任务时仓库为 [target] 保存的内容. */
    private fun restingState(target: PluginDownloadTarget): PluginDownloadState {
        val entry = store.entry(target.key) ?: return PluginDownloadState.Idle
        return when {
            entry.hasPackage -> PluginDownloadState.Downloaded(target, entry.meta?.lastInstallFailure)
            entry.hasPart -> PluginDownloadState.Partial(target, entry.partBytes, target.sizeBytes ?: entry.meta?.sizeBytes ?: -1L)
            else -> PluginDownloadState.Idle
        }
    }

    // ---- states written by the install coordinator (T7) ----

    internal fun markInstalling(target: PluginDownloadTarget, waiting: Boolean) = setStateIfFree(target, PluginDownloadState.Installing(target, waiting))

    internal fun markDownloaded(target: PluginDownloadTarget, lastInstallFailure: String?) =
        setStateIfFree(target, PluginDownloadState.Downloaded(target, lastInstallFailure))

    internal fun markFailed(target: PluginDownloadTarget, failure: PluginDownloadFailure) = setStateIfFree(target, PluginDownloadState.Failed(target, failure))

    internal fun markInstalled(target: PluginDownloadTarget) = setStateIfFree(target, PluginDownloadState.Idle)

    /** Writes [state] unless a new download of the package started meanwhile. zh-CN: 除非期间该包开始了新的下载, 否则写入 [state]. */
    private fun setStateIfFree(target: PluginDownloadTarget, state: PluginDownloadState) = synchronized(lock) {
        if (tasks[target.packageName] == null) setState(target.packageName, state)
    }

    private fun setStateIfStill(packageName: String, key: String, state: PluginDownloadState) = synchronized(lock) {
        if (tasks[packageName] == null && _states.value[packageName]?.target?.key == key) setState(packageName, state)
    }

    private inline fun updateIfCurrent(task: Task, state: () -> PluginDownloadState) = synchronized(lock) {
        if (tasks[task.request.packageName] === task) setState(task.request.packageName, state())
    }

    private fun setState(packageName: String, state: PluginDownloadState) {
        val current = _states.value
        if (current[packageName] == state) return
        _states.value = if (state == PluginDownloadState.Idle) current - packageName else current + (packageName to state)
    }

    companion object {
        /** Downloads at a time (T6). zh-CN: 同时进行的下载数 (T6). */
        const val DEFAULT_MAX_PARALLEL = 2
    }
}
