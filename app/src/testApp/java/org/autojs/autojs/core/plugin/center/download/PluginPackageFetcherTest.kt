package org.autojs.autojs.core.plugin.center.download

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
 * plugin-center P1.2 (T3, T4) and P1.4 (D13): resumed downloads, the cases where a resume starts over, the single
 * whole download after a resumed package fails its check, and the conditional requests of URL packages, against an
 * HTTP server in the test process.
 *
 * zh-CN: plugin-center P1.2 (T3, T4) 与 P1.4 (D13): 在测试进程内的 HTTP 服务器上验证续传, 续传改为从头的各种情况, 续传后校验失败时只整包重下一次,
 * 以及 URL 安装包的条件请求.
 */
class PluginPackageFetcherTest {

    private lateinit var dir: File
    private lateinit var server: TinyHttpServer
    private lateinit var store: PluginPackageStore
    private lateinit var fetcher: PluginPackageFetcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val body = Random(7).nextBytes(300_000)
    private val sha = PluginPackageKey.sha256Hex(body)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("plugin_dl_fetch").toFile()
        server = TinyHttpServer()
        store = PluginPackageStore(dir)
        fetcher = PluginPackageFetcher(store, retryDelaysMillis = longArrayOf(0L, 0L), scope = scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        dir.deleteRecursively()
    }

    private class Recorder : PluginPackageFetcher.Listener {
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
        override suspend fun onRetry(retry: Int, delayMillis: Long, failure: PluginPackageFetcher.Failure) {
            retries.incrementAndGet()
            events += "retry"
        }
    }

    private fun indexRequest(path: String = "/p.apk", content: ByteArray = body) =
        PluginPackageFetcher.Request(server.url(path), PluginPackageKey.sha256Hex(content), content.size.toLong(), "org.example.p", 3L)

    private fun fetch(request: PluginPackageFetcher.Request, listener: PluginPackageFetcher.Listener = Recorder()) =
        runBlocking { fetcher.fetch(request, AtomicBoolean(false), listener) }

    private fun ready(outcome: PluginPackageFetcher.Outcome): PluginPackageFetcher.Outcome.Ready {
        assertTrue("expected Ready, got $outcome", outcome is PluginPackageFetcher.Outcome.Ready)
        return outcome as PluginPackageFetcher.Outcome.Ready
    }

    @Test
    fun aCutDownloadResumesWithOnlyTheRemainingBytes() {
        val first = AtomicBoolean(true)
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", cutAfter = if (first.getAndSet(false)) 120_000 else null) }
        val recorder = Recorder()

        val result = ready(fetch(indexRequest(), recorder))

        assertArrayEquals(body, result.file.readBytes())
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
        assertEquals(sha, store.metaOrNull(result.key)?.sha256)
    }

    @Test
    fun aServerThatIgnoresRangeAnswers200AndTheDownloadStartsOver() {
        seedPart(body.copyOfRange(0, 100_000), etag = "\"v1\"")
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", honorRange = false) }

        val result = ready(fetch(indexRequest()))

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

            val result = ready(fetch(indexRequest(content = newBody)))

            assertArrayEquals(newBody, result.file.readBytes())
            val sent = server.gets.map { it.status to it.sentBytes }
            if (honorIfRange) {
                assertEquals(listOf(200 to newBody.size), sent)
            } else {
                // GitHub answers 206 despite the old If-Range; the client sees the new ETag and asks again from 0.
                // zh-CN: GitHub 不理会旧的 If-Range 仍答 206; 客户端发现 ETag 已变, 从 0 重新请求.
                assertEquals(206, sent[0].first)
                assertEquals(listOf(200 to newBody.size), sent.drop(1))
                assertNull(server.gets[1].request.header("Range"))
            }
            store.remove(result.key)
        }
    }

    @Test
    fun rangeNotSatisfiableDropsThePart() {
        // A part longer than the unknown-size file, e.g. a URL package whose file got shorter.
        // zh-CN: 比文件更长的 part, 例如文件变短了的 URL 安装包.
        val request = PluginPackageFetcher.Request(server.url("/u.apk"))
        seedPart(ByteArray(400_000), etag = "\"v1\"", request = request)
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }

        val result = ready(fetch(request))

        assertArrayEquals(body, result.file.readBytes())
        assertEquals(listOf(416, 200), server.gets.map { it.status })
        assertNull(server.gets[1].request.header("Range"))
    }

    @Test
    fun aResumedPackageWithAWrongHashIsDownloadedWholeOnce() {
        // The part holds bytes of another file and the server has no validators to tell (T3).
        // zh-CN: part 中是另一个文件的字节, 服务器也没有验证头可供判断 (T3).
        seedPart(ByteArray(100_000), etag = null)
        server.handler = { r -> TinyHttpServer.file(r, body) }

        val result = ready(fetch(indexRequest()))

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

        val outcome = fetch(indexRequest())

        assertTrue(outcome is PluginPackageFetcher.Outcome.Failed)
        val failure = (outcome as PluginPackageFetcher.Outcome.Failed).failure
        assertEquals(PluginPackageFetcher.FailureKind.CHECKSUM_MISMATCH, failure.kind)
        assertEquals(sha, failure.expectedSha256)
        assertEquals(PluginPackageKey.sha256Hex(other), failure.actualSha256)
        assertEquals(listOf(206, 200), server.gets.map { it.status })
        assertFalse(store.partFile(indexRequest().key).exists())
        assertFalse(store.packageFile(indexRequest().key).exists())
    }

    @Test
    fun aCachedIndexPackageNeedsNoRequestAndIsHashedAgain() {
        server.handler = { r -> TinyHttpServer.file(r, body) }
        ready(fetch(indexRequest()))
        val recorder = Recorder()

        val again = ready(fetch(indexRequest(), recorder))

        assertTrue(again.reused)
        assertEquals(1, server.gets.size)
        assertTrue(recorder.verifying.get() > 0)
        assertTrue(recorder.progress.isEmpty())
    }

    @Test
    fun aUserRequestForAPrefetchedPackageMakesItAUserPackage() {
        // T13: prefetched packages are evicted first, until the user asks for one (a hit here).
        // zh-CN: T13: 预下载的安装包优先被驱逐, 直到用户请求它 (此处为命中).
        server.handler = { r -> TinyHttpServer.file(r, body) }
        val prefetch = indexRequest().copy(origin = PluginPackageMeta.Origin.PREFETCH)
        ready(fetch(prefetch))
        assertEquals(PluginPackageMeta.Origin.PREFETCH, store.metaOrNull(sha)!!.origin)
        ready(fetch(prefetch))
        assertEquals(PluginPackageMeta.Origin.PREFETCH, store.metaOrNull(sha)!!.origin)

        val hit = ready(fetch(indexRequest()))

        assertTrue(hit.reused)
        assertEquals(1, server.gets.size)
        assertEquals(PluginPackageMeta.Origin.USER, store.metaOrNull(sha)!!.origin)
    }

    @Test
    fun aUrlPackageIsReusedOnlyAfterA304() {
        val request = PluginPackageFetcher.Request(server.url("/u.apk"))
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
    fun aChangedUrlPackageIsDownloadedAgain() {
        val request = PluginPackageFetcher.Request(server.url("/u.apk"))
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }
        ready(fetch(request))
        val newBody = Random(10).nextBytes(250_000)
        server.handler = { r -> TinyHttpServer.file(r, newBody, etag = "\"v2\"") }

        val again = ready(fetch(request))

        assertFalse(again.reused)
        assertArrayEquals(newBody, again.file.readBytes())
        assertEquals(listOf(200, 200), server.gets.map { it.status })
        assertEquals("\"v2\"", store.metaOrNull(request.key)?.etag)
    }

    @Test
    fun aUrlPackageWithoutValidatorsIsNeitherReusedNorResumed() {
        val request = PluginPackageFetcher.Request(server.url("/u.apk"))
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
            val jobs = recorders.map { recorder -> async(Dispatchers.IO) { fetcher.fetch(indexRequest(), AtomicBoolean(false), recorder) } }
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
        // A dialog on a busy main thread must not slow the download or the hashing down (P1.7 d measures the hashing).
        // zh-CN: 主线程繁忙时的对话框不应拖慢下载与哈希计算 (P1.7 d 测量的是哈希计算).
        val release = CountDownLatch(1)
        server.handler = { r ->
            release.await(10, TimeUnit.SECONDS)
            TinyHttpServer.file(r, body)
        }
        val gate = CompletableDeferred<Unit>()
        val slow = object : PluginPackageFetcher.Listener {
            override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) = gate.await()
        }
        val fast = Recorder()
        runBlocking {
            val blocked = async(Dispatchers.IO) { fetcher.fetch(indexRequest(), AtomicBoolean(false), slow) }
            while (!fetcher.isFetching(indexRequest().key)) Thread.sleep(10)
            val other = async(Dispatchers.IO) { fetcher.fetch(indexRequest(), AtomicBoolean(false), fast) }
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
            val a = async(Dispatchers.IO) { fetcher.fetch(indexRequest(), cancel, Recorder()) }
            val b = async(Dispatchers.IO) { fetcher.fetch(indexRequest(), AtomicBoolean(false), Recorder()) }
            Thread.sleep(300)
            cancel.set(true)
            val first = a.await()
            release.countDown()
            first to b.await()
        }

        assertEquals(PluginPackageFetcher.Outcome.Cancelled, cancelled)
        assertArrayEquals(body, ready(kept).file.readBytes())
        assertEquals(1, server.gets.size)
    }

    private fun seedPart(
        bytes: ByteArray,
        etag: String?,
        content: ByteArray = body,
        request: PluginPackageFetcher.Request = indexRequest(content = content),
    ) {
        store.prepare(request)
        store.setValidators(request.key, etag, null, null)
        store.partFile(request.key).writeBytes(bytes)
    }

}
