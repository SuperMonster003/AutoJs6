package org.autojs.plugin.downloadkit

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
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
 * Downloads files into a [DownloadStore] (plugin-center T3, T4, T5, D12, D13, T18, T19).
 *
 * - A file with a known SHA-256 is looked up first: a finished file that hashes to its key is reused without any request
 *   ("verifying", D12). A file without one is reused only when its server answers a conditional request with 304 (D13);
 *   without validators it is downloaded again.
 * - Downloads write a `.part` and continue it with `Range: bytes=N-` and `If-Range`. A 206 is appended only when its
 *   `Content-Range` starts at N with the expected total and its validator is the stored one (release assets on GitHub
 *   ignore `If-Range`); a 200 starts over, a 416 drops the `.part`. A file without SHA-256 and validators is not
 *   resumed. A resumed file that fails its size or SHA-256 check is deleted and downloaded whole once more, only once.
 *   The finished file appears by an atomic rename. No byte past the expected size is read: a whole response declaring
 *   more is refused before its body, a body running past it is cut there and fails its size check (P12).
 * - Failures retry automatically after [retryDelaysMillis] (2 s, 5 s), each retry continuing the `.part` (T4).
 * - Mirrors (T19): when the retries of one URL are used up, or it fails in a way a retry cannot fix, the next URL of the
 *   request takes over. The `.part` stays: with a known SHA-256 it continues on the next mirror with `Range` but without
 *   `If-Range` and without comparing validators (they belong to another server), the final SHA-256 decides; without a
 *   SHA-256 it starts over. The failure of the last mirror lists the reason of every mirror.
 * - One download per key: concurrent requests for the same key share one flight and its progress; the flight stops only
 *   when every caller has cancelled or left (T5).
 *
 * zh-CN: 把文件下载进 [DownloadStore] (plugin-center T3, T4, T5, D12, D13, T18, T19). 已知 SHA-256 的文件先查仓库: 哈希等于键的已完成文件直接复用, 不发任何请求
 * ("校验中", D12); 没有 SHA-256 的文件仅在条件请求得到 304 时复用 (D13), 没有验证头时重新下载. 下载写入 `.part`, 以 `Range: bytes=N-` 与 `If-Range` 续传:
 * 206 仅在 `Content-Range` 起点为 N, 总长相符且验证头与保存的相同时追加 (GitHub 的发布资产忽略 `If-Range`); 200 从头开始, 416 丢弃 `.part`. 既无 SHA-256 也无
 * 验证头的文件不续传. 续传得到的文件大小或 SHA-256 不符时删除并整包重下一次, 且只一次. 已完成的文件经原子改名出现. 不读取超过预期大小的字节:
 * 声明更多字节的完整应答在读取正文之前被拒绝, 超出预期大小的正文在该处截断并通不过大小检查 (P12). 失败后按 [retryDelaysMillis] (2 s, 5 s)
 * 自动重试, 每次重试都续传 `.part` (T4). 镜像 (T19): 一个 URL 的重试用尽或失败无法靠重试解决时, 由请求中的下一个 URL 接手. `.part` 保留: 已知 SHA-256 时在下一个
 * 镜像上带 `Range` 续传, 不带 `If-Range` 也不比较验证头 (它们属于另一台服务器), 由最终 SHA-256 判定; 没有 SHA-256 时从头开始. 最后一个镜像的失败列出每个镜像的
 * 原因. 同一个键同时只有一个下载: 对同一个键的并发请求共享同一个任务及其进度, 只有全部调用方都取消或离开时任务才停止 (T5).
 *
 * [open] opens the connection of a URL (a caller can add headers there); [logName] starts the log messages.
 * zh-CN: [open] 打开 URL 的连接 (调用方可在此添加请求头); [logName] 是日志消息的开头.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class DownloadFetcher @JvmOverloads constructor(
    val store: DownloadStore,
    private val retryDelaysMillis: LongArray = DEFAULT_RETRY_DELAYS_MILLIS,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val log: (String) -> Unit = {},
    private val logName: String = "Download",
    private val connectTimeoutMillis: Int = CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = READ_TIMEOUT_MILLIS,
) {

    /**
     * A caller of [fetch]. Events wait in its mailbox until the caller's own coroutine hands them to [listener], so a slow
     * listener (e.g. a dialog on a busy main thread) neither holds up the download and the hashing nor the other callers.
     * Of a run of progress events the mailbox keeps the first and the newest.
     * zh-CN: [fetch] 的一个调用方. 事件先进入它的信箱, 由调用方自己的协程交给 [listener], 因此慢的监听器 (例如主线程繁忙时的对话框) 既不拖慢下载与哈希计算,
     * 也不拖慢其他调用方. 连续的进度事件只保留第一个与最新的一个.
     */
    private class Subscriber(val cancel: AtomicBoolean, val listener: DownloadListener) {
        @Volatile var gone = false
        val active get() = !gone && !cancel.get()
        private val mailbox = ArrayDeque<Event>()
        val signal = Channel<Unit>(Channel.CONFLATED)

        fun post(event: Event) {
            synchronized(mailbox) {
                val n = mailbox.size
                if (event.coalesces && n >= 2 && mailbox[n - 1]::class == event::class && mailbox[n - 2]::class == event::class) {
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
        val coalesces: Boolean get() = true

        data class Verifying(val checked: Long, val total: Long) : Event
        data class Progress(val downloaded: Long, val total: Long) : Event
        data class Retry(val retry: Int, val delayMillis: Long, val failure: DownloadFailure) : Event {
            override val coalesces: Boolean get() = false
        }
        data class Mirror(val index: Int, val url: String, val failure: DownloadFailure) : Event {
            override val coalesces: Boolean get() = false
        }
    }

    private inner class Flight(val request: DownloadRequest) {
        val subscribers = CopyOnWriteArrayList<Subscriber>()
        val result = CompletableDeferred<DownloadOutcome>()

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
            if (event.coalesces) lastEvent = event
            for (subscriber in subscribers) {
                if (!subscriber.gone) subscriber.post(event)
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
    suspend fun fetch(request: DownloadRequest, cancelFlag: AtomicBoolean = AtomicBoolean(false), listener: DownloadListener = DownloadListener.NONE): DownloadOutcome {
        val subscriber = Subscriber(cancelFlag, listener)
        val (flight, replay) = synchronized(flights) {
            val running = flights[request.key]?.takeUnless { it.closed }
            val flight = running ?: Flight(request).also { flights[request.key] = it }
            val replay = running?.lastEvent
            flight.subscribers += subscriber
            if (running == null) start(flight) else log("$logName ${request.key.take(12)} joins the running download.")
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
                    // A user who asks for a prefetched file (a hit, or joining the prefetch) makes it a user file (T13).
                    // zh-CN: 用户请求预下载的文件 (命中, 或并入预下载) 后, 它成为用户来源的文件 (T13).
                    if (outcome is DownloadOutcome.Ready && request.origin == DownloadMeta.Origin.USER) store.claimForUser(outcome.key)
                    return outcome
                }
                if (cancelFlag.get()) return DownloadOutcome.Cancelled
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

    /**
     * [fetch] for callers without coroutines (e.g. a worker thread of a plugin): blocks the calling thread, which also runs
     * the [listener]; setting [cancelFlag] from another thread leaves the flight within about 100 ms.
     * zh-CN: 供不使用协程的调用方 (例如插件的工作线程) 使用的 [fetch]: 阻塞调用线程, [listener] 也在该线程运行; 从其他线程置位 [cancelFlag] 约 100 ms 内离开任务.
     */
    @JvmOverloads
    fun fetchBlocking(request: DownloadRequest, cancelFlag: AtomicBoolean = AtomicBoolean(false), listener: DownloadListener = DownloadListener.NONE): DownloadOutcome =
        runBlocking { fetch(request, cancelFlag, listener) }

    private fun start(flight: Flight) {
        scope.launch {
            val outcome = try {
                run(flight)
            } catch (e: CancellationException) {
                DownloadOutcome.Cancelled
            } catch (e: Throwable) {
                val failure = DownloadFailure(DownloadFailureKind.OTHER, describe(e), flight.request.url, hostOf(flight.request.url))
                DownloadOutcome.Failed(failure.copy(mirrors = listOf(failure.toMirror())))
            }
            synchronized(flights) {
                if (flights[flight.request.key] === flight) flights.remove(flight.request.key)
                flight.closed = true
            }
            flight.result.complete(outcome)
        }
    }

    private suspend fun run(flight: Flight): DownloadOutcome {
        val request = flight.request
        val key = request.key
        store.markInUse(key)
        try {
            if (request.hasSha256) {
                val hit = store.checkSha256Hit(key, request.expectedSize, flight::isAbandoned) { checked, total ->
                    flight.emit(Event.Verifying(checked, total))
                }
                when (hit) {
                    is DownloadStore.HitCheck.Hit -> return DownloadOutcome.Ready(key, hit.file, hit.sha256, hit.sizeBytes, reused = true)
                    is DownloadStore.HitCheck.Miss -> log("$logName ${key.take(12)} not reusable: ${hit.reason}.")
                }
            }
            val urls = request.urls
            val mirrors = ArrayList<DownloadFailure.Mirror>()
            var index = 0
            var retries = 0
            var wholeAgain = false
            while (true) {
                when (val result = attempt(flight, urls[index])) {
                    is AttemptResult.Done -> return result.outcome
                    is AttemptResult.ResumedBad -> {
                        if (wholeAgain) {
                            val failure = result.failure.copy(retries = retries, retryable = false)
                            return DownloadOutcome.Failed(failure.copy(mirrors = mirrors + failure.toMirror()))
                        }
                        // The bytes on disk do not make the file (the server changed it under the same validators, sent none,
                        // or another mirror continued another file): download it whole once more.
                        // zh-CN: 磁盘上的字节拼不成该文件 (服务器在验证头不变或没有验证头的情况下换了文件, 或另一个镜像续传了别的文件): 整包重下一次.
                        wholeAgain = true
                        log("$logName ${key.take(12)}: the resumed ${noun()} failed its check (${result.failure.kind}), downloading it whole once more.")
                        store.discardPart(key)
                        store.setValidators(key, null, null, null)
                    }
                    is AttemptResult.Failed -> {
                        val failure = result.failure
                        if (failure.retryable && retries < retryDelaysMillis.size && !flight.isAbandoned()) {
                            val wait = retryDelaysMillis[retries]
                            retries += 1
                            log("$logName download retry $retries/${retryDelaysMillis.size} in $wait ms: ${failure.host}: ${failure.message}")
                            flight.emit(Event.Retry(retries, wait, failure))
                            if (!waitUnlessAbandoned(wait, flight)) return DownloadOutcome.Cancelled
                            continue
                        }
                        val final = failure.copy(retries = retries)
                        mirrors += final.toMirror()
                        if (index + 1 >= urls.size || flight.isAbandoned()) {
                            return DownloadOutcome.Failed(final.copy(mirrors = mirrors.toList()))
                        }
                        index += 1
                        retries = 0
                        log("$logName ${key.take(12)}: ${final.host}: ${final.message}; mirror ${index + 1}/${urls.size} takes over: ${hostOf(urls[index])}.")
                        flight.emit(Event.Mirror(index, urls[index], final))
                    }
                }
            }
        } catch (_: DownloadStore.AbandonedException) {
            return DownloadOutcome.Cancelled
        } finally {
            store.releaseInUse(key)
        }
    }

    private fun noun() = if (store.fileName == DownloadStore.DEFAULT_FILE_NAME) "file" else "package"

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
        data class Done(val outcome: DownloadOutcome) : AttemptResult
        data class Failed(val failure: DownloadFailure) : AttemptResult
        /** A resumed file failed its size or SHA-256 check. zh-CN: 续传得到的文件未通过大小或 SHA-256 检查. */
        data class ResumedBad(val failure: DownloadFailure) : AttemptResult
    }

    private class Facts(val url: String, var host: String?) {
        var httpStatus: Int? = null
        var downloaded = 0L
        var total = -1L

        fun failure(kind: DownloadFailureKind, message: String, retryable: Boolean) =
            DownloadFailure(kind, message, url, host, httpStatus, downloaded, total, retryable = retryable)
    }

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    /**
     * One attempt on [url]: at most two exchanges, as a refused resume or conditional request starts over once.
     * zh-CN: 在 [url] 上的一次尝试: 最多两次请求, 续传或条件请求被拒时从头再来一次.
     */
    private suspend fun attempt(flight: Flight, url: String): AttemptResult {
        val request = flight.request
        val key = request.key
        val facts = Facts(url, hostOf(url))
        try {
            var meta = store.prepare(request)
            val part = store.partFile(key)
            val file = store.file(key)
            val expectedSize = request.expectedSize
            // Whether the bytes on disk and their validators came from this URL (T19). zh-CN: 磁盘上的字节及其验证头是否来自此 URL (T19).
            val sameSource = meta.source.let { it == null || it == url }
            if (file.isFile && (request.hasSha256 || part.isFile)) {
                // A file with a known SHA-256 that is still here failed the cache check; next to a `.part` it is stale.
                // zh-CN: 已知 SHA-256 且仍在此处的文件未通过缓存检查; 与 `.part` 并存时则已过时.
                store.discardFile(key)
            }
            var conditional = file.isFile
            if (conditional && (!meta.hasValidator || !sameSource)) {
                // D13: without validators of this server it cannot confirm the file, so it is downloaded again.
                // zh-CN: D13: 没有此服务器的验证头时它无法确认文件, 因此重新下载.
                store.discardFile(key)
                conditional = false
            }
            var offset = if (part.isFile) part.length() else 0L
            if (offset > 0 && !request.hasSha256 && (meta.rangeValidator == null || !sameSource)) {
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
            // A `.part` of a known SHA-256 from another mirror continues without If-Range (T19).
            // zh-CN: 来自另一个镜像的已知 SHA-256 的 `.part` 续传时不带 If-Range (T19).
            var crossSource = offset > 0 && !sameSource
            var restarted = false
            while (true) {
                val headers = LinkedHashMap<String, String>()
                if (conditional) {
                    meta.etag?.let { headers["If-None-Match"] = it }
                    meta.lastModified?.let { headers["If-Modified-Since"] = it }
                    flight.emit(Event.Verifying(0L, file.length()))
                } else if (offset > 0) {
                    headers["Range"] = "bytes=$offset-"
                    if (!crossSource) meta.rangeValidator?.let { headers["If-Range"] = it }
                }
                val conn = open(URL(url)).apply {
                    connectTimeout = connectTimeoutMillis
                    readTimeout = readTimeoutMillis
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
                            store.discardFile(key)
                            conditional = false
                            if (restarted) throw IOException("The cached ${noun()} does not match the confirmed one")
                            restarted = true
                            continue
                        }
                        offset > 0 && code == 416 -> {
                            conn.disconnect()
                            log("$logName ${key.take(12)}: range from $offset refused (416), starting over.")
                            store.discardPart(key)
                            offset = 0L
                            crossSource = false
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
                                !crossSource && validatorChanged(meta, etag, lastModified) -> "validator changed"
                                else -> null
                            }
                            if (problem != null) {
                                conn.disconnect()
                                log("$logName ${key.take(12)}: resume refused ($problem), starting over.")
                                store.discardPart(key)
                                offset = 0L
                                crossSource = false
                                if (restarted) throw IOException("Unusable partial response: $problem")
                                restarted = true
                                continue
                            }
                            if (crossSource) {
                                // From now on the bytes continue on this mirror, with its validators.
                                // zh-CN: 此后字节在此镜像上继续, 使用它的验证头.
                                log("$logName ${key.take(12)}: continuing $offset B from another mirror on ${facts.host}.")
                                store.setValidators(key, etag, lastModified, null, url)
                                meta = store.metaOrNull(key) ?: meta
                            }
                            append = true
                            total = range!!.total ?: expectedTotal ?: -1L
                        }
                        code in 200..299 && code != HttpURLConnection.HTTP_PARTIAL -> {
                            val declared = conn.contentLengthLong
                            if (expectedSize != null && declared > expectedSize) {
                                // No byte past the expected size is read (P12): a whole response declaring more is another
                                // file, refused before its body; the bytes on disk stay as they are.
                                // zh-CN: 不读取超过预期大小的字节 (P12): 声明更多字节的完整应答是另一个文件, 在读取正文之前拒绝, 磁盘上的字节保持不变.
                                facts.total = declared
                                return AttemptResult.Failed(
                                    facts.failure(DownloadFailureKind.SIZE_MISMATCH, "Content-Length $declared instead of $expectedSize", retryable = false)
                                        .copy(expectedSize = expectedSize, actualSize = declared)
                                )
                            }
                            if (file.isFile) store.discardFile(key)
                            if (offset > 0) log("$logName ${key.take(12)}: the server sent the whole file ($code), starting over.")
                            offset = 0L
                            total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                            store.setValidators(key, etag, lastModified, total.takeIf { it > 0 && !request.hasSha256 }, url)
                            meta = store.metaOrNull(key) ?: meta
                        }
                        else -> throw HttpStatusException(code, "HTTP $code: ${conn.responseMessage ?: "HTTP error"}")
                    }
                    facts.total = total
                    facts.downloaded = offset
                    val digest = MessageDigest.getInstance("SHA-256")
                    if (append) DownloadStore.digestInto(digest, part, offset, flight::isAbandoned)
                    flight.emit(Event.Progress(offset, total))
                    var overrun = false
                    conn.inputStream.use { input ->
                        FileOutputStream(part, append).use { out ->
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            var lastReport = 0L
                            while (true) {
                                if (flight.isAbandoned()) throw DownloadStore.AbandonedException()
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                facts.downloaded += read
                                if (expectedSize != null && facts.downloaded > expectedSize) {
                                    // A body running past the expected size (e.g. one without Content-Length) is not read to its
                                    // end (P12); the size check below rejects the file.
                                    // zh-CN: 超出预期大小的正文 (例如没有 Content-Length 的) 不读到末尾 (P12); 下面的大小检查拒绝该文件.
                                    overrun = true
                                    break
                                }
                                val now = System.currentTimeMillis()
                                if ((total > 0 && now - lastReport > PROGRESS_INTERVAL_MILLIS) || (total <= 0 && now - lastReport > PROGRESS_INTERVAL_UNKNOWN_MILLIS)) {
                                    flight.emit(Event.Progress(facts.downloaded, total))
                                    lastReport = now
                                }
                            }
                            out.flush()
                        }
                    }
                    if (!overrun && total > 0 && facts.downloaded < total) {
                        throw EOFException("connection closed after ${facts.downloaded} of $total bytes")
                    }
                    flight.emit(Event.Progress(facts.downloaded, total))
                    return finish(flight, facts, part, expectedSize, resumed = append, digest = digest)
                        ?: AttemptResult.Failed(facts.failure(DownloadFailureKind.OTHER, "Cannot finish the download", retryable = false))
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: DownloadStore.AbandonedException) {
            return AttemptResult.Done(DownloadOutcome.Cancelled)
        } catch (he: HttpStatusException) {
            val retryable = he.code == 408 || he.code == 429 || he.code in 500..599
            return AttemptResult.Failed(facts.failure(DownloadFailureKind.HTTP_STATUS, he.message ?: "HTTP ${he.code}", retryable))
        } catch (ioe: IOException) {
            return AttemptResult.Failed(facts.failure(DownloadFailureKind.NETWORK, describe(ioe), retryable = true))
        } catch (e: SecurityException) {
            return AttemptResult.Failed(facts.failure(DownloadFailureKind.SECURITY, describe(e), retryable = false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return AttemptResult.Failed(facts.failure(DownloadFailureKind.OTHER, describe(e), retryable = false))
        }
    }

    /**
     * Checks a downloaded `.part` and turns it into the finished file. [digest] already holds the hash of the whole `.part`;
     * null hashes the file here. Null when the `.part` could not be used and was dropped (only for a `.part` checked
     * without a request).
     * zh-CN: 检查下载的 `.part` 并把它变为已完成的文件. [digest] 已含整个 `.part` 的哈希; 为 null 时在此计算. `.part` 无法使用并已丢弃时返回 null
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
            val failure = facts.failure(DownloadFailureKind.SIZE_MISMATCH, "size $length instead of $expectedSize", retryable = length < expectedSize)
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
        val sha256 = digest?.digest()?.let(DownloadKey::toHex) ?: DownloadStore.sha256Of(part, flight::isAbandoned) { checked, total ->
            flight.emit(Event.Verifying(checked, total))
        }
        if (request.hasSha256 && sha256 != key) {
            if (withoutRequest) return null
            val failure = facts.failure(DownloadFailureKind.CHECKSUM_MISMATCH, "sha256 mismatch", retryable = false)
                .copy(expectedSha256 = key, actualSha256 = sha256)
            if (resumed) return AttemptResult.ResumedBad(failure)
            store.discardPart(key)
            return AttemptResult.Failed(failure)
        }
        val file = store.commit(key, sha256, length)
        log("$logName ${key.take(12)} downloaded: $length B${if (resumed) " (resumed)" else ""}.")
        return AttemptResult.Done(DownloadOutcome.Ready(key, file, sha256, length, reused = withoutRequest))
    }

    /** The server answered 304: the local copy is reused when it is still what was stored. zh-CN: 服务器答 304: 本地副本仍与保存时一致才复用. */
    private suspend fun reuseConfirmed(flight: Flight, meta: DownloadMeta): AttemptResult? {
        val key = flight.request.key
        val file = store.file(key)
        val length = file.length()
        if (meta.sizeBytes != null && length != meta.sizeBytes) return null
        val sha256 = DownloadStore.sha256Of(file, flight::isAbandoned) { checked, total -> flight.emit(Event.Verifying(checked, total)) }
        if (meta.sha256 != null && sha256 != meta.sha256) return null
        store.touch(key)
        log("$logName ${key.take(12)}: the server confirmed the cached ${noun()} (304).")
        return AttemptResult.Done(DownloadOutcome.Ready(key, file, sha256, length, reused = true))
    }

    /**
     * Imports a whole file another downloader fetched (e.g. the system download manager, T4) into the store, checked like
     * a download. [source] is copied, not moved.
     * zh-CN: 把其他下载方式 (例如系统下载管理器, T4) 得到的完整文件导入仓库, 按下载的标准检查. [source] 被复制而非移动.
     */
    suspend fun importFile(request: DownloadRequest, source: File, host: String?): DownloadOutcome {
        val key = request.key
        val facts = Facts(request.url, host)
        return store.usingKey(key) {
            try {
                store.prepare(request)
                store.discardPart(key)
                store.discardFile(key)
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
                val sha256 = DownloadKey.toHex(digest.digest())
                when {
                    expectedSize != null && length != expectedSize -> {
                        store.discardPart(key)
                        DownloadOutcome.Failed(facts.failure(DownloadFailureKind.SIZE_MISMATCH, "size $length instead of $expectedSize", retryable = false).copy(expectedSize = expectedSize, actualSize = length))
                    }
                    request.hasSha256 && sha256 != key -> {
                        store.discardPart(key)
                        DownloadOutcome.Failed(facts.failure(DownloadFailureKind.CHECKSUM_MISMATCH, "sha256 mismatch", retryable = false).copy(expectedSha256 = key, actualSha256 = sha256))
                    }
                    else -> DownloadOutcome.Ready(key, store.commit(key, sha256, length), sha256, length, reused = false)
                }
            } catch (ioe: IOException) {
                DownloadOutcome.Failed(facts.failure(DownloadFailureKind.NETWORK, describe(ioe), retryable = false))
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
                    is Event.Mirror -> onMirrorChanged(event.index, event.url, event.failure)
                }
            }
        }
    }

    private suspend fun runListener(subscriber: Subscriber, call: suspend DownloadListener.() -> Unit) {
        try {
            subscriber.listener.call()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // A failing listener (e.g. a dismissed dialog) only loses its own updates.
            // zh-CN: 出错的监听器 (例如已关闭的对话框) 只是不再收到更新.
            log("$logName listener failed: ${describe(e)}")
        }
    }

    /** A strong ETag or Last-Modified of the response that differs from the stored one. zh-CN: 响应的强 ETag 或 Last-Modified 与保存的不同. */
    private fun validatorChanged(meta: DownloadMeta, etag: String?, lastModified: String?): Boolean {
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
        @JvmField
        val DEFAULT_RETRY_DELAYS_MILLIS = longArrayOf(2_000L, 5_000L)

        const val CONNECT_TIMEOUT_MILLIS = 15_000
        const val READ_TIMEOUT_MILLIS = 30_000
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

        @JvmStatic
        fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() }

        @JvmStatic
        fun describe(e: Throwable): String = e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    }

}
