package org.autojs.autojs.core.accessibility.codegen.store

import org.autojs.autojs.core.accessibility.codegen.model.ModelManifest
import org.autojs.autojs.core.accessibility.codegen.model.ModelMetricSummary
import org.autojs.autojs.core.accessibility.codegen.model.ModelMetrics
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloadSource
import org.autojs.autojs.ui.edit.editor.ace.font.FontSourceConnections
import org.autojs.autojs.ui.edit.editor.ace.font.OkHttpFontDownloadSource
import org.autojs.plugin.downloadkit.DownloadFailure
import org.autojs.plugin.downloadkit.DownloadFailureKind
import org.autojs.plugin.downloadkit.DownloadFetcher
import org.autojs.plugin.downloadkit.DownloadListener
import org.autojs.plugin.downloadkit.DownloadOutcome
import org.autojs.plugin.downloadkit.DownloadRequest
import org.autojs.plugin.downloadkit.DownloadStore
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.ArrayDeque
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

sealed class ModelDownloadEvent {
    data object Queued : ModelDownloadEvent()
    data class Progress(val bytesDownloaded: Long, val totalBytes: Long) : ModelDownloadEvent()
    data class Success(val installed: InstalledModel) : ModelDownloadEvent()
    data class Failure(val error: Throwable) : ModelDownloadEvent()
    data object Cancelled : ModelDownloadEvent()
}

fun interface ModelDownloadListener { fun onEvent(event: ModelDownloadEvent) }

class ModelDownloadSubscription internal constructor(
    val future: CompletableFuture<InstalledModel>,
    private val cancelAction: () -> Boolean,
) {
    fun cancel(): Boolean = cancelAction()
    val isCancelled: Boolean get() = future.isCancelled
}

class ModelDownloadAuthorizationException(message: String) : ModelCatalogException(message)
open class ModelDownloadException(message: String, cause: Throwable? = null) : Exception(message, cause)
class ModelDownloadIntegrityException(message: String) : ModelDownloadException(message)
class ModelMirrorsExhaustedException(failures: List<Throwable>) :
    ModelDownloadException("All model download URLs failed", failures.lastOrNull()) {
    init { failures.dropLast(1).forEach(::addSuppressed) }
}

/** One subscription/transfer per model version. Cancellation is shared by its observers.
 * Terminal events follow staging cleanup; future cancellation may signal the request earlier.
 * zh-CN: 同一模型版本共享一个订阅和传输, 任一观察者取消即取消该传输.
 * 终止事件在临时文件清理后发出; future 取消可以先表明取消请求已接受.
 *
 * The transfer is the shared download kit (plugin-center P12, T19, T24): the catalog mirrors are tried in order, a cut
 * transfer is retried (2 s, 5 s) and continued with `Range`, the next mirror continues the bytes already on disk, and a
 * cancelled download leaves them in [downloadDirectory] for the next request. The kit is only a staging area (T20): the
 * verified package is moved into a staging lease of [store] and installed through [ModelStore.installStaged] with the
 * catalog checks as before; the entry of the kit is then removed. The download dialog is unchanged (D24).
 * zh-CN: 传输由共用下载库完成 (plugin-center P12, T19, T24): 按顺序尝试目录中的镜像, 中断的传输自动重试 (2 s, 5 s) 并以 `Range` 续传, 下一个镜像接着
 * 磁盘上已有的字节继续, 取消的下载把字节留在 [downloadDirectory] 供下次请求使用. 共用库只作暂存 (T20): 校验通过的模型包移入 [store] 的暂存租约,
 * 照旧经 [ModelStore.installStaged] 与目录校验后落库, 随后删除共用库中的条目. 下载对话框不变 (D24). */
class ModelDownloader(
    private val store: ModelStore,
    private val catalogRepository: ModelCatalogRepository,
    private val source: FontDownloadSource = OkHttpFontDownloadSource(),
    private val workerExecutor: ExecutorService = Executors.newFixedThreadPool(2) { task ->
        Thread(task, "CodegenModelDownloader").apply { isDaemon = true }
    },
    private val callbackExecutor: Executor = Executor(Runnable::run),
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000 },
    downloadDirectory: File = File(store.rootDirectory, DOWNLOADS_DIRECTORY_NAME),
    retryDelaysMillis: LongArray = DownloadFetcher.DEFAULT_RETRY_DELAYS_MILLIS,
    log: (String) -> Unit = {},
) : Closeable {
    private val lock = Any()
    private val active = HashMap<String, Transfer>()
    private var closed = false
    private val connections = FontSourceConnections(source, ::isWanted)

    /** One store and one fetcher per download directory (download-kit.md 4.5). zh-CN: 每个下载目录一个仓库与一个取包器. */
    internal val downloads = DownloadStore(downloadDirectory, DOWNLOAD_FILE_NAME, log = log, logName = "Codegen model store")
    private val fetcher = DownloadFetcher(downloads, retryDelaysMillis, connections::open, log = log, logName = "Codegen model")

    init {
        // Bytes of cancelled or failed downloads expire with the default limits (`.part` after 3 days).
        // zh-CN: 取消或失败的下载留下的字节按默认期限过期 (`.part` 3 天).
        try {
            workerExecutor.execute { runCatching { downloads.cleanup() } }
        } catch (_: RejectedExecutionException) {
            // Cleaned up by the next downloader. zh-CN: 由下一个下载器清理.
        }
    }

    fun enqueue(
        modelId: String,
        version: CatalogModelVersion,
        listener: ModelDownloadListener? = null,
        replaceKey: String? = null,
    ): ModelDownloadSubscription {
        val detached = version.copy(artifact = version.artifact.copy(urls = version.artifact.urls.toList()))
        val id = "$modelId@${version.versionCode}"
        var start = false
        var failure: Throwable? = null
        val task = synchronized(lock) {
            val existing = active[id]
            if (existing != null && existing.version.copy(deprecated = detached.deprecated) == detached && existing.replaceKey == replaceKey) {
                existing.also { attach(it, listener, replay = true) }
            } else {
                Transfer(id, modelId, detached, replaceKey).also {
                    attach(it, listener, replay = false)
                    when {
                        closed -> failure = ModelDownloadException("Model downloader is closed")
                        existing != null -> failure = ModelDownloadException("Another request for this model version is active")
                        else -> { active[id] = it; start = true }
                    }
                }
            }
        }
        task.deliveries.flush()
        if (failure != null) finish(task, ModelDownloadEvent.Failure(requireNotNull(failure)))
        else if (start) {
            try { workerExecutor.execute { run(task) } }
            catch (error: RuntimeException) { finish(task, ModelDownloadEvent.Failure(error)) }
        }
        return task.subscription
    }

    fun isDownloading(modelId: String, versionCode: Int): Boolean = synchronized(lock) {
        active["$modelId@$versionCode"]?.let { !it.cancelled && !it.finished } == true
    }

    override fun close() {
        val tasks = synchronized(lock) {
            if (closed) return
            closed = true
            active.values.toList()
        }
        tasks.forEach(::cancel)
        // Tasks already inside the durable commit gate complete normally.
        workerExecutor.shutdown()
    }

    private fun run(task: Transfer) {
        synchronized(lock) {
            if (task.finished) return
            task.started = true
        }
        var stage: ModelStaging? = null
        var terminal: ModelDownloadEvent
        try {
            checkCancelled(task)
            catalogRepository.withDownloadAuthorization(task.modelId, task.version) { _, _ -> }
            val ready = fetch(task)
            checkCancelled(task)
            val staging = store.beginStaging()
            stage = staging
            downloads.usingKey(ready.key) {
                try {
                    FontSourceConnections.moveInto(ready.file, staging.file)
                } finally {
                    // The download store is only a staging area (T20). zh-CN: 下载仓库只作暂存 (T20).
                    downloads.remove(ready.key)
                }
            }
            val installed = catalogRepository.withDownloadAuthorization(task.modelId, task.version) { catalogVersion, version ->
                synchronized(lock) {
                    checkCancelled(task)
                    task.committing = true
                }
                store.installStaged(staging, "catalog:$catalogVersion", replaceKey = task.replaceKey,
                    expectedSha256 = version.artifact.sha256, expectedSizeBytes = version.artifact.size,
                    validateManifest = { validateManifest(it, task.modelId, version) })
            }
            terminal = ModelDownloadEvent.Success(installed)
        } catch (_: CancellationException) {
            terminal = ModelDownloadEvent.Cancelled
        } catch (error: Throwable) {
            terminal = if (synchronized(lock) { task.cancelled }) ModelDownloadEvent.Cancelled else ModelDownloadEvent.Failure(error)
        }
        try { stage?.close() }
        catch (error: Throwable) {
            // A successful durable installation is retained even if unrelated temporary cleanup
            // fails; callers must not be told that an installed package was cancelled.
            if (terminal !is ModelDownloadEvent.Success) terminal = ModelDownloadEvent.Failure(error)
        }
        finish(task, terminal)
    }

    /**
     * Fetches the package through the shared download kit: Ready (size and SHA-256 of the catalog verified), or a
     * [CancellationException], or a [ModelMirrorsExhaustedException] listing the reason of every mirror.
     * zh-CN: 经共用下载库获取模型包: 返回 Ready (已按目录校验大小与 SHA-256), 或抛出 [CancellationException], 或抛出列出每个镜像原因的
     * [ModelMirrorsExhaustedException].
     */
    private fun fetch(task: Transfer): DownloadOutcome.Ready {
        val artifact = task.version.artifact
        val request = DownloadRequest(artifact.urls, artifact.sha256, artifact.size)
        val listener = object : DownloadListener {
            override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {
                // The last bytes are reported once the package is verified. zh-CN: 最后的字节在模型包校验之后报告.
                if (downloadedBytes < artifact.size) reportProgress(task, downloadedBytes)
            }
        }
        return when (val outcome = fetcher.fetchBlocking(request, task.cancelFlag, listener)) {
            is DownloadOutcome.Ready -> outcome.also { reportProgress(task, artifact.size, complete = true) }
            is DownloadOutcome.Failed -> throw ModelMirrorsExhaustedException(mirrorFailures(outcome.failure))
            DownloadOutcome.Cancelled -> throw CancellationException()
        }
    }

    private fun isWanted(url: String): Boolean = synchronized(lock) {
        active.values.any { !it.cancelled && !it.finished && url in it.version.artifact.urls }
    }

    private fun reportProgress(task: Transfer, received: Long, complete: Boolean = false) {
        synchronized(lock) {
            if (task.cancelled || task.finished) return
            val previous = task.lastProgress
            // A mirror retry cannot move the displayed progress backwards.
            val observed = maxOf(received, previous?.bytesDownloaded ?: 0)
            val now = clockMillis()
            val percentChanged = previous == null || observed * 100 / task.version.artifact.size > previous.bytesDownloaded * 100 / task.version.artifact.size
            val elapsed = now - task.lastProgressAt
            if (previous != null && observed == previous.bytesDownloaded) return
            if (previous != null && !complete && elapsed < 100 && !percentChanged) return
            val event = ModelDownloadEvent.Progress(observed, task.version.artifact.size)
            task.lastProgress = event
            task.lastProgressAt = now
            task.deliveries.offer(task.listeners.toList(), event)
        }
        task.deliveries.flush()
    }

    private fun cancel(task: Transfer): Boolean {
        val started: Boolean
        synchronized(lock) {
            if (task.finished || task.committing || task.cancelled) return false
            task.cancelled = true
            task.cancelFlag.set(true)
            started = task.started
        }
        connections.cancel(task.version.artifact.urls)
        task.future.cancelFromDownloader()
        if (!started) finish(task, ModelDownloadEvent.Cancelled)
        return true
    }

    private fun checkCancelled(task: Transfer) {
        if (synchronized(lock) { task.cancelled } || Thread.currentThread().isInterrupted) throw CancellationException()
    }

    private fun finish(task: Transfer, event: ModelDownloadEvent) {
        val terminal: ModelDownloadEvent
        synchronized(lock) {
            if (task.finished) return
            terminal = if (task.cancelled && event !is ModelDownloadEvent.Success) ModelDownloadEvent.Cancelled else event
            task.finished = true
            if (active[task.id] === task) active.remove(task.id)
            task.deliveries.offer(task.listeners.toList(), terminal)
            task.listeners.clear()
        }
        when (terminal) {
            is ModelDownloadEvent.Success -> task.future.complete(terminal.installed)
            is ModelDownloadEvent.Failure -> task.future.completeExceptionally(terminal.error)
            ModelDownloadEvent.Cancelled -> task.future.cancelFromDownloader()
            else -> error("Expected a terminal download event")
        }
        task.deliveries.flush()
    }

    /** Caller holds lock; callbacks are only scheduled after releasing it. */
    private fun attach(task: Transfer, listener: ModelDownloadListener?, replay: Boolean) {
        if (listener == null) return
        task.listeners += listener
        task.deliveries.offer(listOf(listener), ModelDownloadEvent.Queued)
        if (replay) task.lastProgress?.let { task.deliveries.offer(listOf(listener), it) }
    }

    private inner class Transfer(val id: String, val modelId: String, val version: CatalogModelVersion, val replaceKey: String?) {
        val future = ManagedFuture()
        val subscription = ModelDownloadSubscription(future) { cancel(this) }
        val deliveries = Deliveries()
        val listeners = ArrayList<ModelDownloadListener>()

        /** Leaves the transfer of the download kit. zh-CN: 离开共用下载库的传输. */
        val cancelFlag = AtomicBoolean(false)
        var started = false
        var cancelled = false
        var committing = false
        var finished = false
        var lastProgress: ModelDownloadEvent.Progress? = null
        var lastProgressAt = 0L
        init { future.cancellationHandler = { cancel(this) } }
    }

    /** FIFO delivery even with a parallel callback executor, with no callback under transfer lock. */
    private inner class Deliveries {
        private val queue = ArrayDeque<Pair<List<ModelDownloadListener>, ModelDownloadEvent>>()
        private var draining = false
        fun offer(listeners: List<ModelDownloadListener>, event: ModelDownloadEvent) = synchronized(queue) {
            if (listeners.isNotEmpty()) queue.addLast(listeners to event)
            Unit
        }
        fun flush() {
            synchronized(queue) {
                if (draining || queue.isEmpty()) return
                draining = true
            }
            try { callbackExecutor.execute(::drain) }
            catch (_: RuntimeException) { synchronized(queue) { queue.clear(); draining = false } }
        }
        private fun drain() {
            while (true) {
                val next = synchronized(queue) {
                    if (queue.isEmpty()) { draining = false; return }
                    queue.removeFirst()
                }
                next.first.forEach { listener -> runCatching { listener.onEvent(next.second) } }
            }
        }
    }

    private class ManagedFuture : CompletableFuture<InstalledModel>() {
        var cancellationHandler: (() -> Boolean)? = null
        override fun cancel(mayInterruptIfRunning: Boolean): Boolean = cancellationHandler?.invoke() ?: super.cancel(false)
        fun cancelFromDownloader(): Boolean = super.cancel(false)
    }

    companion object {
        /** The download store under the model store root; the leading dot keeps it apart from the model directories. */
        internal const val DOWNLOADS_DIRECTORY_NAME = ".downloads"
        private const val DOWNLOAD_FILE_NAME = "model.ajcgm"

        /**
         * The reason of every mirror, in order, as the exceptions of the former downloader: a size or SHA-256 mismatch is a
         * [ModelDownloadIntegrityException] ("invalid package" on the model page), an HTTP error or a network error an
         * [IOException] ("network").
         * zh-CN: 按顺序给出每个镜像的原因, 用原下载器的异常表示: 大小或 SHA-256 不符为 [ModelDownloadIntegrityException] (模型页显示 "模型包无效"),
         * HTTP 错误与网络错误为 [IOException] ("网络").
         */
        private fun mirrorFailures(failure: DownloadFailure): List<Throwable> =
            failure.mirrors.ifEmpty { listOf(failure.toMirror()) }.map { mirror ->
                val where = mirror.host ?: mirror.url
                when (mirror.kind) {
                    DownloadFailureKind.SIZE_MISMATCH -> ModelDownloadIntegrityException("Model size differs from catalog at $where: ${mirror.message}")
                    DownloadFailureKind.CHECKSUM_MISMATCH -> ModelDownloadIntegrityException("Model SHA-256 differs from catalog at $where")
                    DownloadFailureKind.HTTP_STATUS -> IOException("HTTP ${mirror.httpStatus} while downloading model from ${mirror.url}")
                    DownloadFailureKind.SECURITY -> SecurityException("${mirror.message} (model from ${mirror.url})")
                    DownloadFailureKind.NETWORK -> IOException("${mirror.message} (model from ${mirror.url}, ${mirror.retries} retries)")
                    DownloadFailureKind.OTHER -> ModelDownloadException("${mirror.message} (model from ${mirror.url})")
                }
            }

        private fun validateManifest(manifest: ModelManifest, modelId: String, version: CatalogModelVersion) {
            if (manifest.modelId != modelId || manifest.versionCode != version.versionCode || manifest.versionName != version.versionName ||
                manifest.featureSchemaVersion != version.featureSchemaVersion || manifest.featureNamesHash != version.featureNamesHash ||
                manifest.minHostVersionCode != version.minHostVersionCode || manifest.dataset.datasetId != version.datasetId ||
                normalized(manifest.metrics) != normalized(version.metrics) || manifest.license != version.license) {
                throw ModelDownloadIntegrityException("Model manifest differs from the signed catalog")
            }
        }

        // The catalog parser and Python release validator treat +0.0 and -0.0 as the same value.
        private fun normalized(metrics: ModelMetrics) = ModelMetrics(normalized(metrics.test), normalized(metrics.realTest))
        private fun normalized(summary: ModelMetricSummary): ModelMetricSummary {
            fun zero(value: Double?) = value?.let { if (it == 0.0) 0.0 else it }
            return summary.copy(top1Survival = zero(summary.top1Survival), ruleTop1Survival = zero(summary.ruleTop1Survival), regret = zero(summary.regret))
        }
    }
}
