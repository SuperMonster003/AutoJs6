package org.autojs.autojs.network.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.plugin.downloadkit.DownloadFailure
import org.autojs.plugin.downloadkit.DownloadFailureKind
import org.autojs.plugin.downloadkit.DownloadFetcher
import org.autojs.plugin.downloadkit.DownloadListener
import org.autojs.plugin.downloadkit.DownloadOutcome
import org.autojs.plugin.downloadkit.DownloadRetention
import org.autojs.plugin.downloadkit.DownloadStore
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The download of an app update on the shared download kit (plugin-center P11.2, D20, T20 - T22), independent of Android so
 * that it runs in JVM tests; [AppUpdates] wires it to the app.
 *
 * - One download at a time, the process-level [state] for every screen. Starting the file that is already on its way joins
 *   it (no second request); starting another file stops the first one (its `.part` stays for later).
 * - [start] first looks for a finished package: with a SHA-256 key the kit hashes it again without a request; with a URL key
 *   (an asset without digest) it is hashed here against the SHA-256 recorded when it was downloaded, also without a request
 *   (D20 "installing again sends no request"). A damaged package is deleted and downloaded again.
 * - Every finished package passes the self check of red line 13 ([AppUpdatePackageCheck]: package name, certificate,
 *   version) before it counts as downloaded; a package that fails is deleted at once.
 * - When the package is ready and the app is in the foreground ([Host.isForeground]), it goes to the installer; otherwise it
 *   rests as [AppUpdateState.Downloaded] until an entry starts it again (D20). No foreground service, no notification.
 * - [cleanup] applies the retention rules of T20 to the separate root: installed (the installed version is not lower than
 *   the package), superseded (a newer version name was found), and the kit's idle and `.part` limits.
 *
 * zh-CN: 基于共用下载库的应用更新下载 (plugin-center P11.2, D20, T20 - T22), 不依赖 Android, 可在 JVM 测试中运行; 由 [AppUpdates] 接入应用.
 * 同一时间只有一个下载, 进程级的 [state] 供所有界面使用. 开始一个已在下载的文件即并入 (不发第二次请求); 开始另一个文件则停止前一个 (其 `.part` 留待以后续传).
 * [start] 先找已完成的安装包: SHA-256 键由共用库重算哈希, 不发请求; URL 键 (没有 digest 的资产) 在此按下载时记录的 SHA-256 重算, 同样不发请求 (D20 "再点即安装,
 * 0 次请求"). 损坏的安装包被删除并重新下载. 每个下载完的安装包都要先通过红线 13 的自检 ([AppUpdatePackageCheck]: 包名, 证书, 版本) 才算已下载, 未通过的立即删除.
 * 安装包就绪时应用在前台 ([Host.isForeground]) 就交给安装器, 否则停在 [AppUpdateState.Downloaded], 等任一入口再次开始 (D20). 不用前台服务, 不发通知.
 * [cleanup] 对独立的根目录执行 T20 的保留规则: 已安装 (已安装的版本不低于安装包), 已被取代 (发现了新的版本名), 以及共用库的闲置与 `.part` 期限.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class AppUpdateDownloader(
    val store: DownloadStore,
    val fetcher: DownloadFetcher,
    private val scope: CoroutineScope,
    private val host: Host,
    private val retryCount: Int = DownloadFetcher.DEFAULT_RETRY_DELAYS_MILLIS.size,
    private val log: (String) -> Unit = {},
) {

    /** What the downloader needs from the app. zh-CN: 下载器需要应用提供的内容. */
    interface Host {
        /** The package name of the app. zh-CN: 本应用的包名. */
        val packageName: String

        /** The versionCode of the installed app. zh-CN: 已安装应用的 versionCode. */
        fun installedVersionCode(): Long

        /** SHA-256 of the signing certificates of the installed app, rotation history included. zh-CN: 已安装应用签名证书的 SHA-256, 含轮换历史. */
        fun installedSignerSha256(): Set<String>

        /** Reads a downloaded package; runs on an IO thread. zh-CN: 读取下载的安装包; 在 IO 线程上运行. */
        fun readArchive(file: File): AppUpdateArchive

        /** Whether the app is in the foreground (process lifecycle at least STARTED, T22). zh-CN: 应用是否在前台 (进程生命周期不低于 STARTED, T22). */
        suspend fun isForeground(): Boolean

        /** Hands a checked package to the installer. zh-CN: 把已检查的安装包交给安装器. */
        fun install(file: File)
    }

    private class Run(val target: AppUpdateTarget, @Volatile var install: Boolean) {
        val cancelFlag = AtomicBoolean(false)
        var job: Job? = null
    }

    private val lock = Any()

    /** The download in progress; guarded by [lock]. zh-CN: 进行中的下载; 由 [lock] 保护. */
    private var running: Run? = null

    private val mutableState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)

    val state: StateFlow<AppUpdateState> = mutableState.asStateFlow()

    /**
     * Starts (or joins) the download of [target]; [installWhenReady] lets a package that is ready while the app is in the
     * foreground go to the installer. Returns false when the same file was already on its way.
     * zh-CN: 开始 (或并入) [target] 的下载; [installWhenReady] 为真时, 就绪时应用在前台则交给安装器. 同一文件已在进行时返回 false.
     */
    @JvmOverloads
    fun start(target: AppUpdateTarget, installWhenReady: Boolean = true): Boolean = synchronized(lock) {
        val current = running
        if (current != null && current.target.key == target.key) {
            if (installWhenReady) current.install = true
            log("$LOG_NAME ${target.key.take(12)}: joins the running download.")
            return@synchronized false
        }
        current?.cancelFlag?.set(true)
        val run = Run(target, installWhenReady)
        running = run
        mutableState.value = if (store.hasFinishedFile(target.key)) {
            AppUpdateState.Verifying(target, 0L, target.sizeBytes)
        } else {
            AppUpdateState.Downloading(target, store.entry(target.key)?.partBytes ?: 0L, target.sizeBytes)
        }
        run.job = scope.launch { execute(run) }
        true
    }

    /**
     * Stops the download in progress; what arrived stays as a `.part` for the next start.
     * zh-CN: 停止进行中的下载; 已收到的部分留作 `.part`, 下次开始时续传.
     */
    fun cancel() = synchronized(lock) {
        val run = running ?: return@synchronized
        run.cancelFlag.set(true)
        running = null
        mutableState.value = AppUpdateState.Idle
        log("$LOG_NAME ${run.target.key.take(12)}: cancelled.")
    }

    /** Leaves a failure behind (the entries show "update" again). zh-CN: 不再显示失败 (各入口恢复为 "更新"). */
    fun dismissFailure() = synchronized(lock) {
        if (running == null && mutableState.value is AppUpdateState.Failed) mutableState.value = AppUpdateState.Idle
    }

    /**
     * After a process start the state is [AppUpdateState.Idle] although a package may rest in the store: this finds the
     * newest finished package that is newer than the installed app and shows it as downloaded (no hashing here; [start]
     * checks it again before installing).
     * zh-CN: 进程启动后状态为 [AppUpdateState.Idle], 但仓库里可能留有安装包: 此方法找出比已安装应用新的最新已完成安装包, 显示为已下载 (此处不计算哈希; 安装前
     * [start] 会再次检查).
     */
    fun restore(): AppUpdateState {
        if (synchronized(lock) { running != null || mutableState.value !is AppUpdateState.Idle }) return state.value
        val installed = host.installedVersionCode()
        val newest = store.entries()
            .filter { it.hasFile }
            .mapNotNull { entry -> entry.meta?.let(AppUpdateTarget::fromMeta)?.let { entry to it } }
            .filter { (_, target) -> target.versionCode > installed }
            .maxByOrNull { (_, target) -> target.versionCode }
        if (newest != null) synchronized(lock) {
            if (running == null && mutableState.value is AppUpdateState.Idle) {
                mutableState.value = AppUpdateState.Downloaded(newest.second, newest.first.key, newest.first.fileBytes)
            }
        }
        return state.value
    }

    /**
     * The downloaded package of [versionName], if one rests in the store. zh-CN: 若仓库中有 [versionName] 的已下载安装包, 返回其状态.
     */
    fun downloadedOf(versionName: String): AppUpdateState.Downloaded? =
        (restore() as? AppUpdateState.Downloaded)?.takeIf { it.target.versionName == versionName }

    /**
     * The retention rules of T20 for the app update root ([newestVersionName] / [newestVersionCode]: the latest version an
     * update check found, when known). A resting state whose package was removed goes back to [AppUpdateState.Idle].
     * zh-CN: 应用更新根目录的 T20 保留规则 ([newestVersionName] / [newestVersionCode]: 更新检查发现的最新版本, 已知时给出). 安装包被删除的静止状态回到
     * [AppUpdateState.Idle].
     */
    @JvmOverloads
    fun cleanup(newestVersionName: String? = null, newestVersionCode: Long? = null): DownloadStore.CleanupReport {
        val installed = host.installedVersionCode()
        val report = store.cleanup(LIMITS) { entry, recentlyUsed ->
            val meta = entry.meta ?: return@cleanup null
            val code = meta.long(AppUpdateTarget.EXTRA_VERSION_CODE) ?: return@cleanup null
            val name = meta.string(AppUpdateTarget.EXTRA_VERSION_NAME)
            when {
                installed >= code -> RULE_INSTALLED
                !recentlyUsed && newestVersionName != null && newestVersionCode != null &&
                        name != newestVersionName && newestVersionCode > code -> RULE_SUPERSEDED
                else -> null
            }
        }
        report.decisions.forEach { log("$LOG_NAME ${it.key.take(12)}: removed (${it.rule ?: it.reason.name}${if (it.partOnly) ", .part" else ""}, ${it.bytes} B).") }
        synchronized(lock) {
            val resting = mutableState.value
            val key = (resting as? AppUpdateState.Downloaded)?.key ?: (resting as? AppUpdateState.Failed)?.target?.key
            if (running == null && key != null && !store.hasFinishedFile(key) &&
                (resting is AppUpdateState.Downloaded || (resting as AppUpdateState.Failed).hasFile)
            ) mutableState.value = AppUpdateState.Idle
        }
        return report
    }

    private suspend fun execute(run: Run) {
        val target = run.target
        val outcome = try {
            localHit(run) ?: fetcher.fetch(target.toRequest(), run.cancelFlag, listener(run))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            DownloadOutcome.Failed(DownloadFailure(DownloadFailureKind.OTHER, describe(e), target.url, host = null))
        }
        when (outcome) {
            is DownloadOutcome.Ready -> afterReady(run, outcome)
            is DownloadOutcome.Failed -> {
                log("$LOG_NAME ${target.key.take(12)}: failed: ${outcome.failure.kind} ${outcome.failure.message}")
                finish(run, AppUpdateState.Failed(target, AppUpdateFailure.Fetch(outcome.failure), store.hasFinishedFile(target.key)))
            }
            DownloadOutcome.Cancelled -> finish(run, AppUpdateState.Idle)
        }
    }

    /**
     * A finished package of a URL key, hashed against the SHA-256 recorded at its download: no conditional request (D20).
     * zh-CN: URL 键的已完成安装包, 按下载时记录的 SHA-256 重算核对: 不发条件请求 (D20).
     */
    private suspend fun localHit(run: Run): DownloadOutcome.Ready? {
        val target = run.target
        if (target.hasSha256 || !store.hasFinishedFile(target.key)) return null
        val recorded = store.metaOrNull(target.key)?.sha256 ?: return null
        val file = store.file(target.key)
        val start = System.currentTimeMillis()
        val actual = withContext(Dispatchers.IO) {
            DownloadStore.sha256Of(file, { run.cancelFlag.get() }) { hashed, total -> update(run, AppUpdateState.Verifying(target, hashed, total)) }
        }
        if (actual != recorded) {
            store.discardFile(target.key)
            log("$LOG_NAME ${target.key.take(12)}: cached package hashed to $actual instead of $recorded, deleted.")
            return null
        }
        store.touch(target.key)
        log("$LOG_NAME ${target.key.take(12)}: hit (${file.length()} B) verified in ${System.currentTimeMillis() - start} ms.")
        return DownloadOutcome.Ready(target.key, file, actual, file.length(), reused = true)
    }

    private suspend fun afterReady(run: Run, ready: DownloadOutcome.Ready) {
        val target = run.target
        update(run, AppUpdateState.Verifying(target, ready.sizeBytes, ready.sizeBytes))
        val checked = store.usingKey(ready.key) {
            withContext(Dispatchers.IO) {
                val archive = runCatching { host.readArchive(ready.file) }.getOrElse { AppUpdateArchive(null, null, emptySet()) }
                archive to AppUpdatePackageCheck.check(archive, host.packageName, host.installedSignerSha256(), host.installedVersionCode())
            }
        }
        val (archive, problem) = checked
        if (problem != null) {
            store.remove(ready.key)
            log("$LOG_NAME ${target.key.take(12)}: package check failed (${problem.javaClass.simpleName}: package=${archive.packageName}, versionCode=${archive.versionCode}, signers=${archive.signerSha256.size}), deleted.")
            finish(run, AppUpdateState.Failed(target, AppUpdateFailure.Package(problem), hasFile = false))
            return
        }
        val versionCode = archive.versionCode ?: target.versionCode
        store.updateMeta(ready.key) { it.withExtra(AppUpdateTarget.EXTRA_VERSION_CODE, versionCode) }
        val downloaded = AppUpdateState.Downloaded(target.copy(versionCode = versionCode, sizeBytes = ready.sizeBytes), ready.key, ready.sizeBytes)
        val install = run.install && host.isForeground()
        log("$LOG_NAME ${target.key.take(12)}: ${if (ready.reused) "reused" else "downloaded"} ${ready.sizeBytes} B, package check passed (versionCode $versionCode), ${if (install) "installing" else "rests as downloaded"}.")
        if (finish(run, downloaded) && install) host.install(ready.file)
    }

    private fun listener(run: Run) = object : DownloadListener {
        override suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) = update(run, AppUpdateState.Verifying(run.target, checkedBytes, totalBytes))

        override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) =
            update(run, AppUpdateState.Downloading(run.target, downloadedBytes, totalBytes.takeIf { it > 0 } ?: run.target.sizeBytes))

        override suspend fun onRetry(retry: Int, delayMillis: Long, failure: DownloadFailure) {
            val downloaded = (state.value as? AppUpdateState.Downloading)?.downloadedBytes ?: failure.downloadedBytes
            update(run, AppUpdateState.Downloading(run.target, downloaded, run.target.sizeBytes, AppUpdateState.Retry(retry, retryCount, delayMillis, failure)))
        }
    }

    /** Publishes [next] while [run] is still the download in progress. zh-CN: [run] 仍是进行中的下载时发布 [next]. */
    private fun update(run: Run, next: AppUpdateState) = synchronized(lock) {
        if (running === run && !run.cancelFlag.get()) mutableState.value = next
    }

    /** Ends [run] with [last]; false when it was cancelled or replaced meanwhile. zh-CN: 以 [last] 结束 [run]; 期间已被取消或取代时返回 false. */
    private fun finish(run: Run, last: AppUpdateState): Boolean = synchronized(lock) {
        if (running !== run) return@synchronized false
        running = null
        mutableState.value = last
        true
    }

    private fun describe(e: Throwable) = e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    companion object {

        const val LOG_NAME = "App update"

        const val RULE_INSTALLED = "INSTALLED"
        const val RULE_SUPERSEDED = "SUPERSEDED"

        /**
         * T20: `.part` 3 days, 7 days unused, no total limit (one version at a time; separate from the 2 GiB of plugin packages).
         * zh-CN: T20: `.part` 3 天, 7 天未用, 不限总量 (同一时间只有一个版本; 与插件安装包的 2 GiB 分开).
         */
        @JvmField
        val LIMITS = DownloadRetention.Limits()
    }
}
