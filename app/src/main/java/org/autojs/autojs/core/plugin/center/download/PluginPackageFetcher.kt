package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey.toHex
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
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
 * zh-CN: 把插件安装包下载进 [PluginPackageStore] (plugin-center T3, T4, T5, D12, D13).
 * 已知 SHA-256 的安装包先查仓库: 哈希等于键的已完成文件直接复用, 不发任何请求 ("校验中", D12); URL 安装包仅在条件请求得到 304 时复用 (D13),
 * 没有验证头时重新下载. 下载写入 `.part`, 以 `Range: bytes=N-` 与 `If-Range` 续传: 206 仅在 `Content-Range` 起点为 N, 总长相符且验证头与保存的相同时追加
 * (GitHub 的发布资产忽略 `If-Range`, 见 docs/plugin-center/evidence); 200 从头开始, 416 丢弃 `.part`. 没有验证头的 URL 安装包不续传. 续传得到的
 * 安装包大小或 SHA-256 不符时删除并整包重下一次, 且只一次. 已完成的文件经原子改名出现. 失败后按 [retryDelaysMillis] (2 s, 5 s) 自动重试, 每次重试
 * 都续传 `.part` (T4). 同一个键同时只有一个下载: 对同一个键的并发请求共享同一个任务及其进度, 只有全部调用方都取消或离开时任务才停止 (T5).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
class PluginPackageFetcher(
    val store: PluginPackageStore,
    private val retryDelaysMillis: LongArray = DEFAULT_RETRY_DELAYS_MILLIS,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val log: (String) -> Unit = {},
) {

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
    )

    sealed interface Outcome {
        /** [reused] is true when no byte was downloaded for this fetch. zh-CN: 本次获取没有下载任何字节时 [reused] 为真. */
        data class Ready(val key: String, val file: File, val sha256: String, val sizeBytes: Long, val reused: Boolean) : Outcome
        data class Failed(val failure: Failure) : Outcome
        data object Cancelled : Outcome
    }

    /**
     * A caller of [fetch]. Events wait in its mailbox until the caller's own coroutine hands them to [listener], so a slow
     * listener (e.g. a dialog on a busy main thread) neither holds up the download and the hashing nor the other callers.
     * Of a run of progress events the mailbox keeps the first and the newest.
     * zh-CN: [fetch] 的一个调用方. 事件先进入它的信箱, 由调用方自己的协程交给 [listener], 因此慢的监听器 (例如主线程繁忙时的对话框) 既不拖慢下载与哈希计算, 也不拖慢其他调用方. 连续的进度事件只保留第一个与最新的一个.
     */
    private class Subscriber(val cancel: AtomicBoolean, val listener: Listener) {
        @Volatile var gone = false
        val active get() = !gone && !cancel.get()
        private val mailbox = ArrayDeque<Event>()
        val signal = Channel<Unit>(Channel.CONFLATED)

        fun post(event: Event) {
            synchronized(mailbox) {
                val n = mailbox.size
                if (event !is Event.Retry && n >= 2 && mailbox[n - 1]::class == event::class && mailbox[n - 2]::class == event::class) {
                    mailbox[n - 1] = event
                } else {
                    mailbox.addLast(event)
                }
            }
            signal.trySend(Unit)
        }

        fun take(): Event? = synchronized(mailbox) { mailbox.removeFirstOrNull() }
    }

    private sealed interface Event {
        data class Verifying(val checked: Long, val total: Long) : Event
        data class Progress(val downloaded: Long, val total: Long) : Event
        data class Retry(val retry: Int, val delayMillis: Long, val failure: Failure) : Event
    }

    private inner class Flight(val request: Request) {
        val subscribers = CopyOnWriteArrayList<Subscriber>()
        val result = CompletableDeferred<Outcome>()

        /** Set under the lock of [flights] once the flight takes no new subscribers. zh-CN: 任务不再接受新订阅者时在 [flights] 的锁内置位. */
        var closed = false

        @Volatile var lastEvent: Event? = null

        /**
         * True once no subscriber wants the result; the flight is then closed, so a new request starts a new flight.
         * zh-CN: 没有订阅者需要结果时为真; 此时任务关闭, 新的请求会开始新的任务.
         */
        fun isAbandoned(): Boolean {
            if (subscribers.any { it.active }) return false
            synchronized(flights) {
                if (subscribers.any { it.active }) return false
                if (flights[request.key] === this) flights.remove(request.key)
                closed = true
                return true
            }
        }

        fun emit(event: Event) {
            lastEvent = event
            for (subscriber in subscribers) {
                if (!subscriber.gone) subscriber.post(event)
            }
        }

        fun emitRetry(retry: Int, delayMillis: Long, failure: Failure) {
            for (subscriber in subscribers) {
                if (!subscriber.gone) subscriber.post(Event.Retry(retry, delayMillis, failure))
            }
        }
    }

    /** Key -> the running flight. zh-CN: 键 -> 正在运行的任务. */
    private val flights = HashMap<String, Flight>()

    fun isFetching(key: String): Boolean = synchronized(flights) { flights[key]?.closed == false }

    /**
     * Fetches [request] into the store; [cancelFlag] leaves the flight (it stops when no other caller wants it).
     * zh-CN: 把 [request] 获取到仓库; 置位 [cancelFlag] 即离开任务 (没有其他调用方需要时任务停止).
     */
    suspend fun fetch(request: Request, cancelFlag: AtomicBoolean, listener: Listener): Outcome {
        val subscriber = Subscriber(cancelFlag, listener)
        val (flight, replay) = synchronized(flights) {
            val running = flights[request.key]?.takeUnless { it.closed }
            val flight = running ?: Flight(request).also { flights[request.key] = it }
            val replay = running?.lastEvent
            flight.subscribers += subscriber
            if (running == null) start(flight) else log("Plugin package ${request.key.take(12)} joins the running download.")
            flight to replay
        }
        try {
            replay?.let { subscriber.post(it) }
            while (true) {
                deliverPending(subscriber)
                if (flight.result.isCompleted) {
                    // Events come before the result, so the caller sees the last progress first.
                    // zh-CN: 事件先于结果产生, 因此调用方先看到最后的进度.
                    deliverPending(subscriber)
                    val outcome = flight.result.await()
                    // A user who asks for a prefetched package (a hit, or joining the prefetch) makes it a user package (T13).
                    // zh-CN: 用户请求预下载的安装包 (命中, 或并入预下载) 后, 它成为用户来源的安装包 (T13).
                    if (outcome is Outcome.Ready && request.origin == PluginPackageMeta.Origin.USER) store.claimForUser(outcome.key)
                    return outcome
                }
                if (cancelFlag.get()) return Outcome.Cancelled
                withTimeoutOrNull(CANCEL_POLL_MILLIS) {
                    select {
                        flight.result.onAwait { }
                        subscriber.signal.onReceive { }
                    }
                }
            }
        } finally {
            subscriber.gone = true
        }
    }

    private fun start(flight: Flight) {
        scope.launch {
            val outcome = try {
                run(flight)
            } catch (e: CancellationException) {
                Outcome.Cancelled
            } catch (e: Throwable) {
                Outcome.Failed(Failure(FailureKind.OTHER, describe(e), flight.request.url, hostOf(flight.request.url)))
            }
            synchronized(flights) {
                if (flights[flight.request.key] === flight) flights.remove(flight.request.key)
                flight.closed = true
            }
            flight.result.complete(outcome)
        }
    }

    private suspend fun run(flight: Flight): Outcome {
        val request = flight.request
        val key = request.key
        store.markInUse(key)
        try {
            if (request.hasSha256) {
                val hit = store.checkSha256Hit(key, request.expectedSize, flight::isAbandoned) { checked, total ->
                    flight.emit(Event.Verifying(checked, total))
                }
                when (hit) {
                    is PluginPackageStore.HitCheck.Hit -> return Outcome.Ready(key, hit.file, hit.sha256, hit.sizeBytes, reused = true)
                    is PluginPackageStore.HitCheck.Miss -> log("Plugin package ${key.take(12)} not reusable: ${hit.reason}.")
                }
            }
            var retries = 0
            var wholeAgain = false
            while (true) {
                when (val result = attempt(flight)) {
                    is AttemptResult.Done -> return result.outcome
                    is AttemptResult.ResumedBad -> {
                        if (wholeAgain) return Outcome.Failed(result.failure.copy(retries = retries, retryable = false))
                        // The server changed the file under the same validators (or sent none): download it whole once more.
                        // zh-CN: 服务器在验证头不变 (或没有验证头) 的情况下换了文件: 整包重下一次.
                        wholeAgain = true
                        log("Plugin package ${key.take(12)}: the resumed package failed its check (${result.failure.kind}), downloading it whole once more.")
                        store.discardPart(key)
                        store.setValidators(key, null, null, null)
                    }
                    is AttemptResult.Failed -> {
                        val failure = result.failure
                        if (!failure.retryable || retries >= retryDelaysMillis.size || flight.isAbandoned()) {
                            return Outcome.Failed(failure.copy(retries = retries))
                        }
                        val wait = retryDelaysMillis[retries]
                        retries += 1
                        log("Plugin package download retry $retries/${retryDelaysMillis.size} in $wait ms: ${failure.host}: ${failure.message}")
                        flight.emitRetry(retries, wait, failure)
                        if (!waitUnlessAbandoned(wait, flight)) return Outcome.Cancelled
                    }
                }
            }
        } catch (_: PluginPackageStore.AbandonedException) {
            return Outcome.Cancelled
        } finally {
            store.releaseInUse(key)
        }
    }

    private suspend fun waitUnlessAbandoned(millis: Long, flight: Flight): Boolean {
        var left = millis
        while (left > 0) {
            if (flight.isAbandoned()) return false
            val step = left.coerceAtMost(CANCEL_POLL_MILLIS)
            delay(step)
            left -= step
        }
        return !flight.isAbandoned()
    }

    private sealed interface AttemptResult {
        data class Done(val outcome: Outcome) : AttemptResult
        data class Failed(val failure: Failure) : AttemptResult
        /** A resumed package failed its size or SHA-256 check. zh-CN: 续传得到的安装包未通过大小或 SHA-256 检查. */
        data class ResumedBad(val failure: Failure) : AttemptResult
    }

    private class Facts(val url: String, var host: String?) {
        var httpStatus: Int? = null
        var downloaded = 0L
        var total = -1L

        fun failure(kind: FailureKind, message: String, retryable: Boolean) =
            Failure(kind, message, url, host, httpStatus, downloaded, total, retryable = retryable)
    }

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    /** One attempt: at most two exchanges, as a refused resume or conditional request starts over once. zh-CN: 一次尝试: 最多两次请求, 续传或条件请求被拒时从头再来一次. */
    private suspend fun attempt(flight: Flight): AttemptResult {
        val request = flight.request
        val key = request.key
        val facts = Facts(request.url, hostOf(request.url))
        try {
            var meta = store.prepare(request)
            val part = store.partFile(key)
            val pkg = store.packageFile(key)
            val expectedSize = request.expectedSize
            if (pkg.isFile && (request.hasSha256 || part.isFile)) {
                // A package with a known SHA-256 that is still here failed the cache check; next to a `.part` it is stale.
                // zh-CN: 已知 SHA-256 且仍在此处的安装包未通过缓存检查; 与 `.part` 并存时则已过时.
                store.discardPackage(key)
            }
            var conditional = pkg.isFile
            if (conditional && !meta.hasValidator) {
                // D13: without validators the server cannot confirm the package, so it is downloaded again.
                // zh-CN: D13: 没有验证头时服务器无法确认安装包, 因此重新下载.
                store.discardPackage(key)
                conditional = false
            }
            var offset = if (part.isFile) part.length() else 0L
            if (offset > 0 && !request.hasSha256 && meta.rangeValidator == null) {
                store.discardPart(key)
                offset = 0L
            }
            if (offset > 0 && expectedSize != null && offset >= expectedSize) {
                if (offset == expectedSize && request.hasSha256) {
                    // The download ended before the rename: check it without a request.
                    // zh-CN: 下载在改名之前结束: 不发请求直接检查.
                    finish(flight, facts, part, expectedSize, resumed = true, digest = null)?.let { return it }
                }
                store.discardPart(key)
                offset = 0L
            }
            var restarted = false
            while (true) {
                val headers = LinkedHashMap<String, String>()
                if (conditional) {
                    meta.etag?.let { headers["If-None-Match"] = it }
                    meta.lastModified?.let { headers["If-Modified-Since"] = it }
                    flight.emit(Event.Verifying(0L, pkg.length()))
                } else if (offset > 0) {
                    headers["Range"] = "bytes=$offset-"
                    meta.rangeValidator?.let { headers["If-Range"] = it }
                }
                val conn = open(URL(request.url)).apply {
                    connectTimeout = CONNECT_TIMEOUT_MILLIS
                    readTimeout = READ_TIMEOUT_MILLIS
                    useCaches = false
                    instanceFollowRedirects = true
                    // No transparent compression, so lengths and ranges count the bytes of the file.
                    // zh-CN: 不使用透明压缩, 长度与范围按文件本身的字节计算.
                    setRequestProperty("Accept-Encoding", "identity")
                    headers.forEach { (name, value) -> setRequestProperty(name, value) }
                }
                try {
                    conn.connect()
                    val code = conn.responseCode
                    facts.httpStatus = code
                    // The final host after redirects, e.g. the release asset storage of GitHub.
                    // zh-CN: 重定向之后的最终域名, 例如 GitHub 的发布资产存储.
                    facts.host = conn.url?.host ?: facts.host
                    val etag = conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }
                    val lastModified = conn.getHeaderField("Last-Modified")?.takeIf { it.isNotBlank() }
                    var append = false
                    var total: Long
                    when {
                        conditional && code == HttpURLConnection.HTTP_NOT_MODIFIED -> {
                            conn.disconnect()
                            reuseConfirmed(flight, meta)?.let { return it }
                            // The local copy does not match what the server confirmed: download it again.
                            // zh-CN: 本地副本与服务器确认的不符: 重新下载.
                            store.discardPackage(key)
                            conditional = false
                            if (restarted) throw IOException("The cached package does not match the confirmed one")
                            restarted = true
                            continue
                        }
                        offset > 0 && code == 416 -> {
                            conn.disconnect()
                            log("Plugin package ${key.take(12)}: range from $offset refused (416), starting over.")
                            store.discardPart(key)
                            offset = 0L
                            if (restarted) throw HttpStatusException(code, "HTTP $code: ${conn.responseMessage ?: "Range Not Satisfiable"}")
                            restarted = true
                            continue
                        }
                        offset > 0 && code == HttpURLConnection.HTTP_PARTIAL -> {
                            val range = parseContentRange(conn.getHeaderField("Content-Range"))
                            val expectedTotal = expectedSize ?: meta.sizeBytes
                            val problem = when {
                                range == null -> "no Content-Range"
                                range.first != offset -> "Content-Range starts at ${range.first}"
                                range.total != null && range.last != range.total - 1 -> "Content-Range ends at ${range.last}"
                                expectedTotal != null && range.total != null && range.total != expectedTotal -> "total ${range.total} instead of $expectedTotal"
                                validatorChanged(meta, etag, lastModified) -> "validator changed"
                                else -> null
                            }
                            if (problem != null) {
                                conn.disconnect()
                                log("Plugin package ${key.take(12)}: resume refused ($problem), starting over.")
                                store.discardPart(key)
                                offset = 0L
                                if (restarted) throw IOException("Unusable partial response: $problem")
                                restarted = true
                                continue
                            }
                            append = true
                            total = range!!.total ?: expectedTotal ?: -1L
                        }
                        code in 200..299 && code != HttpURLConnection.HTTP_PARTIAL -> {
                            if (pkg.isFile) store.discardPackage(key)
                            if (offset > 0) log("Plugin package ${key.take(12)}: the server sent the whole file ($code), starting over.")
                            offset = 0L
                            total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                            store.setValidators(key, etag, lastModified, total.takeIf { it > 0 && !request.hasSha256 })
                            meta = store.metaOrNull(key) ?: meta
                        }
                        else -> throw HttpStatusException(code, "HTTP $code: ${conn.responseMessage ?: "HTTP error"}")
                    }
                    facts.total = total
                    facts.downloaded = offset
                    val digest = MessageDigest.getInstance("SHA-256")
                    if (append) PluginPackageStore.digestInto(digest, part, offset, flight::isAbandoned)
                    flight.emit(Event.Progress(offset, total))
                    conn.inputStream.use { input ->
                        FileOutputStream(part, append).use { out ->
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            var lastReport = 0L
                            while (true) {
                                if (flight.isAbandoned()) throw PluginPackageStore.AbandonedException()
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                facts.downloaded += read
                                val now = System.currentTimeMillis()
                                if ((total > 0 && now - lastReport > PROGRESS_INTERVAL_MILLIS) || (total <= 0 && now - lastReport > PROGRESS_INTERVAL_UNKNOWN_MILLIS)) {
                                    flight.emit(Event.Progress(facts.downloaded, total))
                                    lastReport = now
                                }
                            }
                            out.flush()
                        }
                    }
                    if (total > 0 && facts.downloaded < total) {
                        throw EOFException("connection closed after ${facts.downloaded} of $total bytes")
                    }
                    flight.emit(Event.Progress(facts.downloaded, total))
                    return finish(flight, facts, part, expectedSize, resumed = append, digest = digest)
                        ?: AttemptResult.Failed(facts.failure(FailureKind.OTHER, "Cannot finish the download", retryable = false))
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: PluginPackageStore.AbandonedException) {
            return AttemptResult.Done(Outcome.Cancelled)
        } catch (he: HttpStatusException) {
            val retryable = he.code == 408 || he.code == 429 || he.code in 500..599
            return AttemptResult.Failed(facts.failure(FailureKind.HTTP_STATUS, he.message ?: "HTTP ${he.code}", retryable))
        } catch (ioe: IOException) {
            return AttemptResult.Failed(facts.failure(FailureKind.NETWORK, describe(ioe), retryable = true))
        } catch (e: SecurityException) {
            return AttemptResult.Failed(facts.failure(FailureKind.SECURITY, describe(e), retryable = false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return AttemptResult.Failed(facts.failure(FailureKind.OTHER, describe(e), retryable = false))
        }
    }

    /**
     * Checks a downloaded `.part` and turns it into the finished package. [digest] already holds the hash of the whole
     * `.part`; null hashes the file here. Null when the `.part` could not be used and was dropped (only for a `.part`
     * checked without a request).
     * zh-CN: 检查下载的 `.part` 并把它变为已完成的安装包. [digest] 已含整个 `.part` 的哈希; 为 null 时在此计算. `.part` 无法使用并已丢弃时返回 null
     * (仅针对不发请求直接检查的 `.part`).
     */
    private suspend fun finish(flight: Flight, facts: Facts, part: File, expectedSize: Long?, resumed: Boolean, digest: MessageDigest?): AttemptResult? {
        val request = flight.request
        val key = request.key
        val length = part.length()
        facts.downloaded = length
        val withoutRequest = digest == null
        if (expectedSize != null && length != expectedSize) {
            // A shorter file is most likely a cut connection, so it is retried and resumed; a longer one is a different file.
            // zh-CN: 文件偏小多半是连接中断, 因此重试并续传; 偏大说明是另一个文件.
            val failure = facts.failure(FailureKind.SIZE_MISMATCH, "size $length instead of $expectedSize", retryable = length < expectedSize)
                .copy(expectedSize = expectedSize, actualSize = length)
            return when {
                length < expectedSize -> AttemptResult.Failed(failure)
                resumed -> AttemptResult.ResumedBad(failure)
                else -> {
                    store.discardPart(key)
                    AttemptResult.Failed(failure)
                }
            }
        }
        val sha256 = digest?.digest()?.toHex() ?: PluginPackageStore.sha256Of(part, flight::isAbandoned) { checked, total ->
            flight.emit(Event.Verifying(checked, total))
        }
        if (request.hasSha256 && sha256 != key) {
            if (withoutRequest) return null
            val failure = facts.failure(FailureKind.CHECKSUM_MISMATCH, "sha256 mismatch", retryable = false)
                .copy(expectedSha256 = key, actualSha256 = sha256)
            if (resumed) return AttemptResult.ResumedBad(failure)
            store.discardPart(key)
            return AttemptResult.Failed(failure)
        }
        val file = store.commit(key, sha256, length)
        log("Plugin package ${key.take(12)} downloaded: $length B${if (resumed) " (resumed)" else ""}.")
        return AttemptResult.Done(Outcome.Ready(key, file, sha256, length, reused = withoutRequest))
    }

    /** The server answered 304: the local copy is reused when it is still what was stored. zh-CN: 服务器答 304: 本地副本仍与保存时一致才复用. */
    private suspend fun reuseConfirmed(flight: Flight, meta: PluginPackageMeta): AttemptResult? {
        val key = flight.request.key
        val pkg = store.packageFile(key)
        val length = pkg.length()
        if (meta.sizeBytes != null && length != meta.sizeBytes) return null
        val sha256 = PluginPackageStore.sha256Of(pkg, flight::isAbandoned) { checked, total -> flight.emit(Event.Verifying(checked, total)) }
        if (meta.sha256 != null && sha256 != meta.sha256) return null
        store.touch(key)
        log("Plugin package ${key.take(12)}: the server confirmed the cached package (304).")
        return AttemptResult.Done(Outcome.Ready(key, pkg, sha256, length, reused = true))
    }

    /**
     * Imports a package another downloader fetched (the system download manager, T4) into the store, checked like a download.
     * zh-CN: 把其他下载方式 (系统下载管理器, T4) 得到的安装包导入仓库, 按下载的标准检查.
     */
    suspend fun importFile(request: Request, source: File, host: String?): Outcome {
        val key = request.key
        val facts = Facts(request.url, host)
        return store.usingKey(key) {
            try {
                store.prepare(request)
                store.discardPart(key)
                store.discardPackage(key)
                val part = store.partFile(key)
                val digest = MessageDigest.getInstance("SHA-256")
                source.inputStream().use { input ->
                    FileOutputStream(part).use { out ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                        }
                    }
                }
                facts.total = part.length()
                val length = part.length()
                facts.downloaded = length
                val expectedSize = request.expectedSize
                val sha256 = digest.digest().toHex()
                when {
                    expectedSize != null && length != expectedSize -> {
                        store.discardPart(key)
                        Outcome.Failed(facts.failure(FailureKind.SIZE_MISMATCH, "size $length instead of $expectedSize", retryable = false).copy(expectedSize = expectedSize, actualSize = length))
                    }
                    request.hasSha256 && sha256 != key -> {
                        store.discardPart(key)
                        Outcome.Failed(facts.failure(FailureKind.CHECKSUM_MISMATCH, "sha256 mismatch", retryable = false).copy(expectedSha256 = key, actualSha256 = sha256))
                    }
                    else -> Outcome.Ready(key, store.commit(key, sha256, length), sha256, length, reused = false)
                }
            } catch (ioe: IOException) {
                Outcome.Failed(facts.failure(FailureKind.NETWORK, describe(ioe), retryable = false))
            }
        }
    }

    private suspend fun deliverPending(subscriber: Subscriber) {
        while (true) {
            val event = subscriber.take() ?: return
            runListener(subscriber) {
                when (event) {
                    is Event.Verifying -> onVerifying(event.checked, event.total)
                    is Event.Progress -> onProgress(event.downloaded, event.total)
                    is Event.Retry -> onRetry(event.retry, event.delayMillis, event.failure)
                }
            }
        }
    }

    private suspend fun runListener(subscriber: Subscriber, call: suspend Listener.() -> Unit) {
        try {
            subscriber.listener.call()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // A failing listener (e.g. a dismissed dialog) only loses its own updates.
            // zh-CN: 出错的监听器 (例如已关闭的对话框) 只是不再收到更新.
            log("Plugin package listener failed: ${describe(e)}")
        }
    }

    /** A strong ETag or Last-Modified of the response that differs from the stored one. zh-CN: 响应的强 ETag 或 Last-Modified 与保存的不同. */
    private fun validatorChanged(meta: PluginPackageMeta, etag: String?, lastModified: String?): Boolean {
        val stored = meta.strongEtag
        return when {
            stored != null && etag != null -> etag != stored
            stored == null && meta.lastModified != null && lastModified != null -> lastModified != meta.lastModified
            else -> false
        }
    }

    internal data class ContentRange(val first: Long, val last: Long, val total: Long?)

    companion object {

        /** feedback-680 T2: two retries, 2 s then 5 s. zh-CN: feedback-680 T2: 重试两次, 先 2 s 后 5 s. */
        val DEFAULT_RETRY_DELAYS_MILLIS = longArrayOf(2_000L, 5_000L)

        private const val CONNECT_TIMEOUT_MILLIS = 15_000
        private const val READ_TIMEOUT_MILLIS = 30_000
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val PROGRESS_INTERVAL_MILLIS = 80L
        private const val PROGRESS_INTERVAL_UNKNOWN_MILLIS = 300L
        private const val CANCEL_POLL_MILLIS = 100L

        private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)

        internal fun parseContentRange(value: String?): ContentRange? {
            val match = CONTENT_RANGE.matchEntire(value?.trim() ?: return null) ?: return null
            val (first, last, total) = match.destructured
            return ContentRange(first.toLong(), last.toLong(), total.toLongOrNull())
        }

        fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() }

        fun describe(e: Throwable): String = e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    }

}
