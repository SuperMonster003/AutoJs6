package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.autojs.plugin.downloadkit.DownloadFailure
import org.autojs.plugin.downloadkit.DownloadFetcher
import org.autojs.plugin.downloadkit.DownloadListener
import org.autojs.plugin.downloadkit.DownloadMeta
import org.autojs.plugin.downloadkit.DownloadOutcome
import org.autojs.plugin.downloadkit.DownloadRequest
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads plugin packages into a [PluginPackageStore] (plugin-center T3, T4, T5, D12, D13).
 *
 * - A package with a known SHA-256 is looked up first: a finished file that hashes to its key is reused without any
 *   request ("verifying", D12). A URL package is reused only when the server answers its conditional request with
 *   304 (D13); without validators it is downloaded again.
 * - Downloads write a `.part` and continue it with `Range: bytes=N-` and `If-Range`. A 206 is appended only when its
 *   `Content-Range` starts at N with the expected total and its validator is the stored one (release assets on GitHub
 *   ignore `If-Range`, see docs/plugin-center/evidence); a 200 starts over, a 416 drops the `.part`. A URL package
 *   without validators is not resumed. A resumed package that fails its size or SHA-256 check is deleted and downloaded
 *   whole once more, only once. The finished file appears by an atomic rename.
 * - Failures retry automatically after [retryDelaysMillis] (2 s, 5 s), each retry continuing the `.part` (T4).
 * - One download per key: concurrent requests for the same key share one flight and its progress; the flight stops only
 *   when every caller has cancelled or left (T5).
 *
 * Since plugin-center P10.1 (T18) the downloads are those of [DownloadFetcher] of the shared download kit ([core]); this
 * class keeps the plugin request (package name and version code for the retention rules) and the types of P1.
 *
 * zh-CN: 把插件安装包下载进 [PluginPackageStore] (plugin-center T3, T4, T5, D12, D13).
 * 已知 SHA-256 的安装包先查仓库: 哈希等于键的已完成文件直接复用, 不发任何请求 ("校验中", D12); URL 安装包仅在条件请求得到 304 时复用 (D13),
 * 没有验证头时重新下载. 下载写入 `.part`, 以 `Range: bytes=N-` 与 `If-Range` 续传: 206 仅在 `Content-Range` 起点为 N, 总长相符且验证头与保存的相同时追加
 * (GitHub 的发布资产忽略 `If-Range`, 见 docs/plugin-center/evidence); 200 从头开始, 416 丢弃 `.part`. 没有验证头的 URL 安装包不续传. 续传得到的
 * 安装包大小或 SHA-256 不符时删除并整包重下一次, 且只一次. 已完成的文件经原子改名出现. 失败后按 [retryDelaysMillis] (2 s, 5 s) 自动重试, 每次重试
 * 都续传 `.part` (T4). 同一个键同时只有一个下载: 对同一个键的并发请求共享同一个任务及其进度, 只有全部调用方都取消或离开时任务才停止 (T5).
 * plugin-center P10.1 (T18) 起下载由共用下载库的 [DownloadFetcher] ([core]) 完成; 本类保留插件的请求 (供保留规则使用的包名与版本号) 与 P1 的类型.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 * Modified by Claude (Opus 5.5) as of Nov 16, 2026.
 */
class PluginPackageFetcher(
    val store: PluginPackageStore,
    retryDelaysMillis: LongArray = DEFAULT_RETRY_DELAYS_MILLIS,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    log: (String) -> Unit = {},
) {

    /** The fetcher of the shared download kit underneath. zh-CN: 底层的共用下载库取包器. */
    val core = DownloadFetcher(store.core, retryDelaysMillis, open, scope, log, LOG_NAME)

    /**
     * What to fetch. [expectedSha256] makes it a package keyed and verified by its hash; without it the package is a URL
     * package (D13). [packageName] and [versionCode] go to the metadata for the retention rules.
     * zh-CN: 要获取的内容. 有 [expectedSha256] 时安装包以哈希为键并按哈希校验; 没有时为 URL 安装包 (D13). [packageName] 与 [versionCode] 写入元数据供保留规则使用.
     */
    data class Request(
        val url: String,
        val expectedSha256: String? = null,
        val expectedSizeBytes: Long? = null,
        val packageName: String? = null,
        val versionCode: Long? = null,
        val origin: PluginPackageMeta.Origin = PluginPackageMeta.Origin.USER,
    ) {
        val key: String = PluginPackageKey.of(url, expectedSha256)
        val hasSha256: Boolean get() = PluginPackageKey.isSha256Key(key)
        internal val expectedSize: Long? get() = expectedSizeBytes?.takeIf { it > 0 }

        /** The request of the shared download kit; the plugin fields become extras. zh-CN: 共用下载库的请求; 插件字段成为 extras. */
        fun toCore(): DownloadRequest = DownloadRequest(
            url = url,
            expectedSha256 = expectedSha256,
            expectedSizeBytes = expectedSizeBytes,
            origin = DownloadMeta.Origin.valueOf(origin.name),
            extras = LinkedHashMap<String, Any?>().apply {
                packageName?.let { put(PluginPackageMeta.PACKAGE_NAME, it) }
                versionCode?.takeIf { it > 0 }?.let { put(PluginPackageMeta.VERSION_CODE, it) }
            },
        )
    }

    /**
     * Callbacks of a fetch; they run in the coroutine that called [fetch], and the download does not wait for them.
     * zh-CN: 获取过程的回调; 在调用 [fetch] 的协程中运行, 下载不等待它们.
     */
    interface Listener {
        /** A cached package is being checked ("verifying", D12). zh-CN: 正在检查缓存的安装包 ("校验中", D12). */
        suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) {}

        /** Download progress; it starts at the bytes already in the `.part` (total is -1 when unknown). zh-CN: 下载进度; 从 `.part` 中已有的字节数起步 (未知总长为 -1). */
        suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {}

        suspend fun onRetry(retry: Int, delayMillis: Long, failure: Failure) {}
    }

    enum class FailureKind { HTTP_STATUS, NETWORK, SIZE_MISMATCH, CHECKSUM_MISMATCH, SECURITY, OTHER }

    /**
     * Facts of a failed download for the failure details of feedback-680 T2. [host] is the final host after redirects;
     * [downloadedBytes] counts the bytes of the package on disk, the resumed part included.
     * zh-CN: 下载失败的细节, 用于 feedback-680 T2 的失败详情. [host] 为重定向后的最终域名; [downloadedBytes] 为磁盘上安装包的字节数, 含续传的部分.
     */
    data class Failure(
        val kind: FailureKind,
        val message: String,
        val url: String,
        val host: String?,
        val httpStatus: Int? = null,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val retries: Int = 0,
        val retryable: Boolean = false,
        val expectedSize: Long? = null,
        val actualSize: Long? = null,
        val expectedSha256: String? = null,
        val actualSha256: String? = null,
    ) {
        internal companion object {
            fun of(failure: DownloadFailure) = Failure(
                FailureKind.valueOf(failure.kind.name), failure.message, failure.url, failure.host, failure.httpStatus, failure.downloadedBytes,
                failure.totalBytes, failure.retries, failure.retryable, failure.expectedSize, failure.actualSize, failure.expectedSha256, failure.actualSha256,
            )
        }
    }

    sealed interface Outcome {
        /** [reused] is true when no byte was downloaded for this fetch. zh-CN: 本次获取没有下载任何字节时 [reused] 为真. */
        data class Ready(val key: String, val file: File, val sha256: String, val sizeBytes: Long, val reused: Boolean) : Outcome
        data class Failed(val failure: Failure) : Outcome
        data object Cancelled : Outcome

        companion object {
            internal fun of(outcome: DownloadOutcome): Outcome = when (outcome) {
                is DownloadOutcome.Ready -> Ready(outcome.key, outcome.file, outcome.sha256, outcome.sizeBytes, outcome.reused)
                is DownloadOutcome.Failed -> Failed(Failure.of(outcome.failure))
                DownloadOutcome.Cancelled -> Cancelled
            }
        }
    }

    private class CoreListener(private val listener: Listener) : DownloadListener {
        override suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) = listener.onVerifying(checkedBytes, totalBytes)
        override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) = listener.onProgress(downloadedBytes, totalBytes)
        override suspend fun onRetry(retry: Int, delayMillis: Long, failure: DownloadFailure) = listener.onRetry(retry, delayMillis, Failure.of(failure))
    }

    fun isFetching(key: String): Boolean = core.isFetching(key)

    /**
     * Fetches [request] into the store; [cancelFlag] leaves the flight (it stops when no other caller wants it).
     * zh-CN: 把 [request] 获取到仓库; 置位 [cancelFlag] 即离开任务 (没有其他调用方需要时任务停止).
     */
    suspend fun fetch(request: Request, cancelFlag: AtomicBoolean, listener: Listener): Outcome =
        Outcome.of(core.fetch(request.toCore(), cancelFlag, CoreListener(listener)))

    /**
     * Imports a package another downloader fetched (the system download manager, T4) into the store, checked like a download.
     * zh-CN: 把其他下载方式 (系统下载管理器, T4) 得到的安装包导入仓库, 按下载的标准检查.
     */
    suspend fun importFile(request: Request, source: File, host: String?): Outcome = Outcome.of(core.importFile(request.toCore(), source, host))

    companion object {

        /** feedback-680 T2: two retries, 2 s then 5 s. zh-CN: feedback-680 T2: 重试两次, 先 2 s 后 5 s. */
        val DEFAULT_RETRY_DELAYS_MILLIS: LongArray get() = DownloadFetcher.DEFAULT_RETRY_DELAYS_MILLIS

        /** The start of the log messages; the device tools match them (tools/plugin-center). zh-CN: 日志消息的开头; 设备工具按它匹配 (tools/plugin-center). */
        internal const val LOG_NAME = "Plugin package"

        fun hostOf(url: String): String? = DownloadFetcher.hostOf(url)

        fun describe(e: Throwable): String = DownloadFetcher.describe(e)

    }

}
