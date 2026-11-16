package org.autojs.plugin.downloadkit

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * plugin-center P10.1 (T18): the fetcher of the shared download kit against an HTTP server in the test process: resumed
 * downloads (206 checked, 200 starting over, 416 dropping the `.part`), the single whole download after a resumed file
 * fails its check, the conditional requests of files without a SHA-256, merged requests and cancelling, the blocking
 * entry, and the import of an unfinished file of an older downloader (Q51).
 *
 * zh-CN: plugin-center P10.1 (T18): 在测试进程内的 HTTP 服务器上验证共用下载库的取包器: 续传 (校验 206, 200 从头开始, 416 丢弃 `.part`), 续传后校验失败时
 * 只整包重下一次, 没有 SHA-256 的文件的条件请求, 请求合并与取消, 阻塞入口, 以及导入旧下载器的未完成文件 (Q51).
 */
class DownloadFetcherTest {

    private lateinit var dir: File
    private lateinit var server: TinyHttpServer
    private lateinit var store: DownloadStore
    private lateinit var fetcher: DownloadFetcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val body = Random(7).nextBytes(300_000)
    private val sha = DownloadKey.sha256Hex(body)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("download_kit_fetch").toFile()
        server = TinyHttpServer()
        store = DownloadStore(dir, "model.bin")
        fetcher = DownloadFetcher(store, retryDelaysMillis = longArrayOf(0L, 0L), scope = scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        dir.deleteRecursively()
    }

    private class Recorder : DownloadListener {
        val progress = CopyOnWriteArrayList<Pair<Long, Long>>()
        val events = CopyOnWriteArrayList<String>()
        val verifying = AtomicInteger()
        val retries = AtomicInteger()
        override suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) {
            verifying.incrementAndGet()
        }
        override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {
            progress += downloadedBytes to totalBytes
            events += "progress:$downloadedBytes:$totalBytes"
        }
        override suspend fun onRetry(retry: Int, delayMillis: Long, failure: DownloadFailure) {
            retries.incrementAndGet()
            events += "retry"
        }
    }

    private fun shaRequest(path: String = "/m.bin", content: ByteArray = body) =
        DownloadRequest(server.url(path), DownloadKey.sha256Hex(content), content.size.toLong(), extras = mapOf("model" to "m1"))

    private fun fetch(request: DownloadRequest, listener: DownloadListener = Recorder()) =
        runBlocking { fetcher.fetch(request, AtomicBoolean(false), listener) }

    private fun ready(outcome: DownloadOutcome): DownloadOutcome.Ready {
        assertTrue("expected Ready, got $outcome", outcome is DownloadOutcome.Ready)
        return outcome as DownloadOutcome.Ready
    }

    @Test
    fun aCutDownloadResumesWithOnlyTheRemainingBytes() {
        val first = AtomicBoolean(true)
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", cutAfter = if (first.getAndSet(false)) 120_000 else null) }
        val recorder = Recorder()

        val result = ready(fetch(shaRequest(), recorder))

        assertArrayEquals(body, result.file.readBytes())
        assertEquals(File(File(dir, sha), "model.bin"), result.file)
        assertFalse(result.reused)
        val gets = server.gets
        assertEquals(2, gets.size)
        assertNull(gets[0].request.header("Range"))
        assertEquals("bytes=120000-", gets[1].request.header("Range"))
        assertEquals("\"v1\"", gets[1].request.header("If-Range"))
        assertEquals(206, gets[1].status)
        assertEquals(body.size - 120_000, gets[1].sentBytes)
        assertEquals(1, recorder.retries.get())
        // The progress of the retry starts at the bytes already on disk. zh-CN: 重试的进度从磁盘上已有的字节数起步.
        val afterRetry = recorder.events.drop(recorder.events.indexOf("retry") + 1)
        assertEquals("progress:120000:${body.size}", afterRetry.first())
        assertEquals("progress:${body.size}:${body.size}", recorder.events.last())
        assertFalse(store.partFile(result.key).exists())
        val meta = store.metaOrNull(result.key)!!
        assertEquals(sha, meta.sha256)
        assertEquals("m1", meta.string("model"))
        assertEquals(server.url("/m.bin"), meta.sourceUrl)
    }

    @Test
    fun aServerThatIgnoresRangeAnswers200AndTheDownloadStartsOver() {
        seedPart(body.copyOfRange(0, 100_000), etag = "\"v1\"")
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", honorRange = false) }

        val result = ready(fetch(shaRequest()))

        assertArrayEquals(body, result.file.readBytes())
        assertEquals(1, server.gets.size)
        assertEquals("bytes=100000-", server.gets[0].request.header("Range"))
        assertEquals(200, server.gets[0].status)
        assertEquals(body.size, server.gets[0].sentBytes)
    }

    @Test
    fun aChangedEtagStartsOverWhetherTheServerHonoursIfRangeOrNot() {
        val newBody = Random(8).nextBytes(body.size)
        for (honorIfRange in listOf(true, false)) {
            server.clearLog()
            seedPart(body.copyOfRange(0, 100_000), etag = "\"old\"", content = newBody)
            server.handler = { r -> TinyHttpServer.file(r, newBody, etag = "\"new\"", honorIfRange = honorIfRange) }

            val result = ready(fetch(shaRequest(content = newBody)))

            assertArrayEquals(newBody, result.file.readBytes())
            val sent = server.gets.map { it.status to it.sentBytes }
            if (honorIfRange) {
                assertEquals(listOf(200 to newBody.size), sent)
            } else {
                assertEquals(206, sent[0].first)
                assertEquals(listOf(200 to newBody.size), sent.drop(1))
                assertNull(server.gets[1].request.header("Range"))
            }
            store.remove(result.key)
        }
    }

    @Test
    fun rangeNotSatisfiableDropsThePart() {
        val request = DownloadRequest(server.url("/u.bin"))
        seedPart(ByteArray(400_000), etag = "\"v1\"", request = request)
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }

        val result = ready(fetch(request))

        assertArrayEquals(body, result.file.readBytes())
        assertEquals(listOf(416, 200), server.gets.map { it.status })
        assertNull(server.gets[1].request.header("Range"))
    }

    @Test
    fun aResumedFileWithAWrongHashIsDownloadedWholeOnce() {
        seedPart(ByteArray(100_000), etag = null)
        server.handler = { r -> TinyHttpServer.file(r, body) }

        val result = ready(fetch(shaRequest()))

        assertArrayEquals(body, result.file.readBytes())
        assertEquals(listOf(206, 200), server.gets.map { it.status })
        assertEquals("bytes=100000-", server.gets[0].request.header("Range"))
        assertNull(server.gets[1].request.header("Range"))
    }

    @Test
    fun aWholeDownloadAfterABadResumeHappensOnlyOnce() {
        val other = Random(9).nextBytes(body.size)
        seedPart(ByteArray(100_000), etag = null)
        server.handler = { r -> TinyHttpServer.file(r, other) }

        val outcome = fetch(shaRequest())

        assertTrue(outcome is DownloadOutcome.Failed)
        val failure = (outcome as DownloadOutcome.Failed).failure
        assertEquals(DownloadFailureKind.CHECKSUM_MISMATCH, failure.kind)
        assertEquals(sha, failure.expectedSha256)
        assertEquals(DownloadKey.sha256Hex(other), failure.actualSha256)
        assertEquals(listOf(206, 200), server.gets.map { it.status })
        assertEquals(1, failure.mirrors.size)
        assertFalse(store.partFile(shaRequest().key).exists())
        assertFalse(store.file(shaRequest().key).exists())
    }

    @Test
    fun aCachedFileNeedsNoRequestAndIsHashedAgain() {
        server.handler = { r -> TinyHttpServer.file(r, body) }
        ready(fetch(shaRequest()))
        val recorder = Recorder()

        val again = ready(fetch(shaRequest(), recorder))

        assertTrue(again.reused)
        assertEquals(1, server.gets.size)
        assertTrue(recorder.verifying.get() > 0)
        assertTrue(recorder.progress.isEmpty())
    }

    @Test
    fun aCorruptedCachedFileIsDetectedAndDownloadedAgain() {
        server.handler = { r -> TinyHttpServer.file(r, body) }
        val first = ready(fetch(shaRequest()))
        first.file.writeBytes(body.copyOf().also { it[1234] = (it[1234] + 1).toByte() })

        val again = ready(fetch(shaRequest()))

        assertFalse(again.reused)
        assertArrayEquals(body, again.file.readBytes())
        assertEquals(listOf(200, 200), server.gets.map { it.status })
    }

    @Test
    fun aUserRequestForAPrefetchedFileMakesItAUserFile() {
        server.handler = { r -> TinyHttpServer.file(r, body) }
        val prefetch = shaRequest().copy(origin = DownloadMeta.Origin.PREFETCH)
        ready(fetch(prefetch))
        assertEquals(DownloadMeta.Origin.PREFETCH, store.metaOrNull(sha)!!.origin)

        val hit = ready(fetch(shaRequest()))

        assertTrue(hit.reused)
        assertEquals(1, server.gets.size)
        assertEquals(DownloadMeta.Origin.USER, store.metaOrNull(sha)!!.origin)
    }

    @Test
    fun aUrlFileIsReusedOnlyAfterA304() {
        val request = DownloadRequest(server.url("/u.bin"))
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", lastModified = "Wed, 04 Nov 2026 05:18:55 GMT") }
        ready(fetch(request))

        val again = ready(fetch(request))

        assertTrue(again.reused)
        assertArrayEquals(body, again.file.readBytes())
        assertEquals(listOf(200, 304), server.gets.map { it.status })
        assertEquals("\"v1\"", server.gets[1].request.header("If-None-Match"))
        assertEquals("Wed, 04 Nov 2026 05:18:55 GMT", server.gets[1].request.header("If-Modified-Since"))
    }

    @Test
    fun aChangedUrlFileIsDownloadedAgain() {
        val request = DownloadRequest(server.url("/u.bin"))
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }
        ready(fetch(request))
        val newBody = Random(10).nextBytes(250_000)
        server.handler = { r -> TinyHttpServer.file(r, newBody, etag = "\"v2\"") }

        val again = ready(fetch(request))

        assertFalse(again.reused)
        assertArrayEquals(newBody, again.file.readBytes())
        assertEquals(listOf(200, 200), server.gets.map { it.status })
        assertEquals("\"v2\"", store.metaOrNull(request.key)?.etag)
        assertEquals(250_000L, store.metaOrNull(request.key)?.sizeBytes)
    }

    @Test
    fun aUrlFileWithoutValidatorsIsNeitherReusedNorResumed() {
        val request = DownloadRequest(server.url("/u.bin"))
        server.handler = { r -> TinyHttpServer.file(r, body) }
        ready(fetch(request))

        ready(fetch(request))
        assertEquals(listOf(200, 200), server.gets.map { it.status })
        assertTrue(server.gets.all { it.request.header("If-None-Match") == null && it.request.header("If-Modified-Since") == null })

        server.clearLog()
        store.remove(request.key)
        val first = AtomicBoolean(true)
        server.handler = { r -> TinyHttpServer.file(r, body, cutAfter = if (first.getAndSet(false)) 100_000 else null) }
        ready(fetch(request))
        assertEquals(2, server.gets.size)
        assertTrue(server.gets.all { it.request.header("Range") == null })
    }

    @Test
    fun concurrentRequestsForOneKeyDownloadOnceAndShareProgress() {
        val release = CountDownLatch(1)
        server.handler = { r ->
            release.await(10, TimeUnit.SECONDS)
            TinyHttpServer.file(r, body)
        }
        val recorders = List(3) { Recorder() }
        val results = runBlocking {
            val jobs = recorders.map { recorder -> async(Dispatchers.IO) { fetcher.fetch(shaRequest(), AtomicBoolean(false), recorder) } }
            Thread.sleep(300)
            release.countDown()
            jobs.awaitAll()
        }

        results.forEach { assertArrayEquals(body, ready(it).file.readBytes()) }
        assertEquals(1, server.gets.size)
        recorders.forEach { assertEquals(body.size.toLong(), it.progress.last().first) }
    }

    @Test
    fun aSlowListenerHoldsUpNeitherTheDownloadNorTheOtherCallers() {
        val release = CountDownLatch(1)
        server.handler = { r ->
            release.await(10, TimeUnit.SECONDS)
            TinyHttpServer.file(r, body)
        }
        val gate = CompletableDeferred<Unit>()
        val slow = object : DownloadListener {
            override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) = gate.await()
        }
        val fast = Recorder()
        runBlocking {
            val blocked = async(Dispatchers.IO) { fetcher.fetch(shaRequest(), AtomicBoolean(false), slow) }
            while (!fetcher.isFetching(shaRequest().key)) Thread.sleep(10)
            val other = async(Dispatchers.IO) { fetcher.fetch(shaRequest(), AtomicBoolean(false), fast) }
            Thread.sleep(300)
            release.countDown()
            ready(withTimeout(10_000) { other.await() })
            assertFalse(blocked.isCompleted)
            gate.complete(Unit)
            ready(withTimeout(10_000) { blocked.await() })
        }
        assertEquals(1, server.gets.size)
        assertEquals(body.size.toLong(), fast.progress.last().first)
    }

    @Test
    fun cancellingOneOfTwoCallersKeepsTheDownloadForTheOther() {
        val release = CountDownLatch(1)
        server.handler = { r ->
            release.await(10, TimeUnit.SECONDS)
            TinyHttpServer.file(r, body)
        }
        val cancel = AtomicBoolean(false)
        val (cancelled, kept) = runBlocking {
            val a = async(Dispatchers.IO) { fetcher.fetch(shaRequest(), cancel, Recorder()) }
            val b = async(Dispatchers.IO) { fetcher.fetch(shaRequest(), AtomicBoolean(false), Recorder()) }
            Thread.sleep(300)
            cancel.set(true)
            val first = a.await()
            release.countDown()
            first to b.await()
        }

        assertEquals(DownloadOutcome.Cancelled, cancelled)
        assertArrayEquals(body, ready(kept).file.readBytes())
        assertEquals(1, server.gets.size)
    }

    @Test
    fun cancellingTheOnlyCallerStopsTheDownloadAndKeepsThePartForLater() {
        // The server sends slowly, so the cancel arrives mid-transfer. zh-CN: 服务器慢速发送, 取消发生在传输途中.
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", pauseMillis = 20L) }
        val cancel = AtomicBoolean(false)
        val progressed = CountDownLatch(1)
        val listener = object : DownloadListener {
            override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {
                if (downloadedBytes > 0) progressed.countDown()
            }
        }
        val outcome = runBlocking {
            val job = async(Dispatchers.IO) { fetcher.fetch(shaRequest(), cancel, listener) }
            assertTrue(progressed.await(10, TimeUnit.SECONDS))
            cancel.set(true)
            job.await()
        }
        assertEquals(DownloadOutcome.Cancelled, outcome)
        // The flight notices within its poll interval that nobody wants it and keeps the bytes. zh-CN: 任务在轮询间隔内察觉无人需要并保留已下载的字节.
        val deadline = System.currentTimeMillis() + 5_000
        while (fetcher.isFetching(sha) && System.currentTimeMillis() < deadline) Thread.sleep(20)
        Thread.sleep(200)
        val kept = store.partFile(sha).length()
        assertTrue("kept $kept", kept in 1 until body.size)
        server.clearLog()
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }

        val resumed = ready(fetch(shaRequest()))

        assertArrayEquals(body, resumed.file.readBytes())
        assertEquals("bytes=$kept-", server.gets.single().request.header("Range"))
        assertEquals(body.size - kept, server.gets.single().sentBytes.toLong())
    }

    @Test
    fun theBlockingEntryRunsTheListenerOnTheCallingThread() {
        server.handler = { r -> TinyHttpServer.file(r, body) }
        val threads = CopyOnWriteArrayList<Thread>()
        val caller = Thread.currentThread()

        val result = ready(fetcher.fetchBlocking(shaRequest(), AtomicBoolean(false), DownloadListener.ofProgress { _, _ -> threads += Thread.currentThread() }))

        assertArrayEquals(body, result.file.readBytes())
        assertTrue(threads.isNotEmpty())
        assertTrue(threads.all { it === caller })
    }

    @Test
    fun anImportedFileIsCheckedLikeADownload() {
        val source = File(dir.parentFile, "dm-${System.nanoTime()}.bin").apply { writeBytes(body) }
        try {
            val ok = ready(runBlocking { fetcher.importFile(shaRequest(), source, "dm.example") })
            assertArrayEquals(body, ok.file.readBytes())
            assertTrue(source.isFile)

            source.writeBytes(Random(11).nextBytes(body.size))
            store.remove(sha)
            val bad = runBlocking { fetcher.importFile(shaRequest(), source, "dm.example") }
            assertTrue(bad is DownloadOutcome.Failed)
            assertEquals(DownloadFailureKind.CHECKSUM_MISMATCH, (bad as DownloadOutcome.Failed).failure.kind)
            assertFalse(store.file(sha).exists())
        } finally {
            source.delete()
        }
    }

    @Test
    fun anUnfinishedFileOfAnOlderDownloaderIsImportedAndContinued() {
        // Q51 A: e.g. `<sha256>.part` of 3-Macaw Speech, moved into the store with what is known about it.
        // zh-CN: Q51 A: 例如 3-Macaw Speech 的 `<sha256>.part`, 连同已知信息移入仓库.
        val legacy = File(dir.parentFile, "$sha.part-${System.nanoTime()}").apply { writeBytes(body.copyOfRange(0, 180_000)) }
        try {
            assertEquals(DownloadStore.PartialImport.IMPORTED, store.importPartial(shaRequest(), legacy, etag = "\"v1\""))
            assertFalse(legacy.exists())
            server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }

            val result = ready(fetch(shaRequest()))

            assertArrayEquals(body, result.file.readBytes())
            val get = server.gets.single()
            assertEquals("bytes=180000-", get.request.header("Range"))
            assertEquals("\"v1\"", get.request.header("If-Range"))
            assertEquals(body.size - 180_000, get.sentBytes)
        } finally {
            legacy.delete()
        }
    }

    @Test
    fun anImportIsRefusedWhenItCannotBeContinuedOrTheStoreHasMore() {
        val longer = File(dir.parentFile, "longer-${System.nanoTime()}").apply { writeBytes(ByteArray(body.size + 1)) }
        val short = File(dir.parentFile, "short-${System.nanoTime()}").apply { writeBytes(body.copyOfRange(0, 1000)) }
        val noValidator = File(dir.parentFile, "url-${System.nanoTime()}").apply { writeBytes(body.copyOfRange(0, 1000)) }
        try {
            assertEquals(DownloadStore.PartialImport.REJECTED, store.importPartial(shaRequest(), longer))
            assertEquals(DownloadStore.PartialImport.REJECTED, store.importPartial(DownloadRequest(server.url("/u.bin")), noValidator))
            seedPart(body.copyOfRange(0, 5000), etag = null)
            assertEquals(DownloadStore.PartialImport.KEPT_EXISTING, store.importPartial(shaRequest(), short))
            assertTrue(longer.exists() && short.exists() && noValidator.exists())
            assertEquals(5000L, store.partFile(sha).length())
            store.markInUse(sha)
            assertEquals(DownloadStore.PartialImport.BUSY, store.importPartial(shaRequest(), short))
            store.releaseInUse(sha)
        } finally {
            longer.delete()
            short.delete()
            noValidator.delete()
        }
    }

    private fun seedPart(
        bytes: ByteArray,
        etag: String?,
        content: ByteArray = body,
        request: DownloadRequest = shaRequest(content = content),
    ) {
        store.prepare(request)
        store.setValidators(request.key, etag, null, null)
        store.partFile(request.key).writeBytes(bytes)
    }

}
