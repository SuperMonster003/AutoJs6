package org.autojs.plugin.downloadkit

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * plugin-center P10.2 (T19): requests with several mirrors against an HTTP server in the test process: a 404 hands over
 * to the next mirror at once; a mirror that keeps cutting the connection hands over once its retries are used up, and
 * the next mirror continues the `.part` with `Range` (no `If-Range`) sending only the remaining bytes; a continued file
 * that fails its SHA-256 is downloaded whole once, and only once; when every mirror fails the failure lists each of them;
 * the progress never goes back across mirrors; a file without SHA-256 starts over on another mirror.
 *
 * zh-CN: plugin-center P10.2 (T19): 在测试进程内的 HTTP 服务器上验证多镜像请求: 404 立即换下一个镜像; 不断断开连接的镜像在重试用尽后交给下一个镜像,
 * 后者带 `Range` (不带 `If-Range`) 续传 `.part`, 只发送剩余字节; 续传得到的文件 SHA-256 不符时整包重下一次且只一次; 全部镜像失败时失败详情列出每个镜像;
 * 换镜像时进度不回退; 没有 SHA-256 的文件在另一个镜像上从头开始.
 */
class DownloadMirrorsTest {

    private lateinit var dir: File
    private lateinit var server: TinyHttpServer
    private lateinit var store: DownloadStore
    private lateinit var fetcher: DownloadFetcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val body = Random(21).nextBytes(300_000)
    private val sha = DownloadKey.sha256Hex(body)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("download_kit_mirrors").toFile()
        server = TinyHttpServer()
        store = DownloadStore(dir)
        fetcher = DownloadFetcher(store, retryDelaysMillis = longArrayOf(0L, 0L), scope = scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        dir.deleteRecursively()
    }

    private class Recorder : DownloadListener {
        val progress = CopyOnWriteArrayList<Long>()
        val mirrors = CopyOnWriteArrayList<Pair<Int, String>>()
        val retries = CopyOnWriteArrayList<Int>()
        override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {
            progress += downloadedBytes
        }
        override suspend fun onRetry(retry: Int, delayMillis: Long, failure: DownloadFailure) {
            retries += retry
        }
        override suspend fun onMirrorChanged(mirrorIndex: Int, url: String, failure: DownloadFailure) {
            mirrors += mirrorIndex to url
        }
    }

    private fun request(vararg paths: String, content: ByteArray = body, sha256: String? = DownloadKey.sha256Hex(content)) =
        DownloadRequest(paths.map { if (it.startsWith("http")) it else server.url(it) }, sha256, content.size.toLong())

    private fun fetch(request: DownloadRequest, listener: DownloadListener = Recorder()) =
        runBlocking { fetcher.fetch(request, AtomicBoolean(false), listener) }

    private fun ready(outcome: DownloadOutcome): DownloadOutcome.Ready {
        assertTrue("expected Ready, got $outcome", outcome is DownloadOutcome.Ready)
        return outcome as DownloadOutcome.Ready
    }

    private fun paths() = server.gets.map { it.request.path to it.status }

    @Test
    fun a404OnTheFirstMirrorHandsOverToTheSecondAtOnce() {
        server.handler = { r -> if (r.path == "/b/m.bin") TinyHttpServer.file(r, body) else TinyHttpServer.Response(404) }
        val recorder = Recorder()

        val result = ready(fetch(request("/a/m.bin", "/b/m.bin"), recorder))

        assertArrayEquals(body, result.file.readBytes())
        // A 404 is not retried on the same mirror. zh-CN: 404 不在同一镜像上重试.
        assertEquals(listOf("/a/m.bin" to 404, "/b/m.bin" to 200), paths())
        assertTrue(recorder.retries.isEmpty())
        assertEquals(listOf(1 to server.url("/b/m.bin")), recorder.mirrors.toList())
        assertEquals(server.url("/b/m.bin"), store.metaOrNull(sha)!!.sourceUrl)
        assertEquals(server.url("/a/m.bin"), store.metaOrNull(sha)!!.url)
    }

    @Test
    fun aMirrorThatKeepsCuttingHandsOverAndTheNextMirrorContinuesWithOnlyTheRemainingBytes() {
        // Mirror a cuts every response after 40 000 body bytes: 3 attempts (2 retries) leave 120 000 bytes.
        // zh-CN: 镜像 a 每次应答发送 40 000 字节后断开: 3 次尝试 (重试 2 次) 留下 120 000 字节.
        server.handler = { r ->
            when (r.path) {
                "/a/m.bin" -> TinyHttpServer.file(r, body, etag = "\"a1\"", cutAfter = 40_000)
                else -> TinyHttpServer.file(r, body, etag = "\"b1\"")
            }
        }
        val recorder = Recorder()

        val result = ready(fetch(request("/a/m.bin", "/b/m.bin"), recorder))

        assertArrayEquals(body, result.file.readBytes())
        val gets = server.gets
        assertEquals(listOf("/a/m.bin", "/a/m.bin", "/a/m.bin", "/b/m.bin"), gets.map { it.request.path })
        assertEquals(listOf(null, "bytes=40000-", "bytes=80000-"), gets.take(3).map { it.request.header("Range") })
        assertEquals(listOf(null, "\"a1\"", "\"a1\""), gets.take(3).map { it.request.header("If-Range") })
        val handOver = gets.last()
        assertEquals("bytes=120000-", handOver.request.header("Range"))
        // Validators of another server do not go to this one (T19). zh-CN: 另一台服务器的验证头不发给这一台 (T19).
        assertNull(handOver.request.header("If-Range"))
        assertEquals(206, handOver.status)
        assertEquals(body.size - 120_000, handOver.sentBytes)
        assertEquals(listOf(1, 2), recorder.retries.toList())
        assertEquals(listOf(1 to server.url("/b/m.bin")), recorder.mirrors.toList())
        // The progress never goes back, across retries and mirrors. zh-CN: 跨重试与镜像, 进度从不回退.
        assertEquals(recorder.progress.sorted(), recorder.progress.toList())
        assertEquals(body.size.toLong(), recorder.progress.last())
        assertEquals("\"b1\"", store.metaOrNull(sha)!!.etag)
        assertEquals(server.url("/b/m.bin"), store.metaOrNull(sha)!!.sourceUrl)
    }

    @Test
    fun aContinuedFileThatFailsItsHashIsDownloadedWholeOnce() {
        // Mirror a serves another file of the same size and keeps cutting; mirror b serves the right one.
        // zh-CN: 镜像 a 提供大小相同的另一个文件且不断断开; 镜像 b 提供正确的文件.
        val other = Random(22).nextBytes(body.size)
        server.handler = { r ->
            when (r.path) {
                "/a/m.bin" -> TinyHttpServer.file(r, other, cutAfter = 40_000)
                else -> TinyHttpServer.file(r, body)
            }
        }

        val result = ready(fetch(request("/a/m.bin", "/b/m.bin")))

        assertArrayEquals(body, result.file.readBytes())
        val onB = server.gets.filter { it.request.path == "/b/m.bin" }
        assertEquals(listOf(206, 200), onB.map { it.status })
        assertEquals("bytes=120000-", onB[0].request.header("Range"))
        assertNull(onB[1].request.header("Range"))
        assertEquals(body.size, onB[1].sentBytes)
    }

    @Test
    fun theWholeDownloadAfterAContinuedFileFailedHappensOnlyOnce() {
        // Both mirrors serve a wrong file: one continued attempt, one whole download, then the failure.
        // zh-CN: 两个镜像都提供错误的文件: 一次续传, 一次整包下载, 然后失败.
        val other = Random(23).nextBytes(body.size)
        server.handler = { r ->
            when (r.path) {
                "/a/m.bin" -> TinyHttpServer.file(r, other, cutAfter = 40_000)
                else -> TinyHttpServer.file(r, other)
            }
        }

        val outcome = fetch(request("/a/m.bin", "/b/m.bin"))

        assertTrue(outcome is DownloadOutcome.Failed)
        val failure = (outcome as DownloadOutcome.Failed).failure
        assertEquals(DownloadFailureKind.CHECKSUM_MISMATCH, failure.kind)
        assertEquals(server.url("/b/m.bin"), failure.url)
        assertEquals(listOf(206, 200), server.gets.filter { it.request.path == "/b/m.bin" }.map { it.status })
        assertEquals(listOf(DownloadFailureKind.NETWORK, DownloadFailureKind.CHECKSUM_MISMATCH), failure.mirrors.map { it.kind })
        assertFalse(store.partFile(sha).exists())
        assertFalse(store.file(sha).exists())
    }

    @Test
    fun whenEveryMirrorFailsTheFailureListsEachOfThem() {
        val closedPort = ServerSocket(0).use { it.localPort }
        server.handler = { r ->
            when (r.path) {
                "/a/m.bin" -> TinyHttpServer.Response(404)
                else -> TinyHttpServer.Response(503)
            }
        }
        val recorder = Recorder()

        val outcome = fetch(request("/a/m.bin", "/b/m.bin", "http://127.0.0.1:$closedPort/c/m.bin"), recorder)

        assertTrue(outcome is DownloadOutcome.Failed)
        val failure = (outcome as DownloadOutcome.Failed).failure
        assertEquals(3, failure.mirrors.size)
        val (a, b, c) = failure.mirrors
        assertEquals(server.url("/a/m.bin"), a.url)
        assertEquals(DownloadFailureKind.HTTP_STATUS, a.kind)
        assertEquals(404, a.httpStatus)
        assertEquals(0, a.retries)
        assertEquals(DownloadFailureKind.HTTP_STATUS, b.kind)
        assertEquals(503, b.httpStatus)
        assertEquals(2, b.retries)
        assertEquals("http://127.0.0.1:$closedPort/c/m.bin", c.url)
        assertEquals(DownloadFailureKind.NETWORK, c.kind)
        assertEquals(2, c.retries)
        // The top level is the last mirror. zh-CN: 顶层字段即最后一个镜像.
        assertEquals(c.url, failure.url)
        assertEquals(DownloadFailureKind.NETWORK, failure.kind)
        assertEquals(listOf("/a/m.bin" to 404, "/b/m.bin" to 503, "/b/m.bin" to 503, "/b/m.bin" to 503), paths())
        assertEquals(listOf(1, 2), recorder.mirrors.map { it.first })
    }

    @Test
    fun aFileWithoutSha256StartsOverOnAnotherMirror() {
        server.handler = { r ->
            when (r.path) {
                "/a/u.bin" -> TinyHttpServer.file(r, body, etag = "\"a1\"", cutAfter = 40_000)
                else -> TinyHttpServer.file(r, body, etag = "\"b1\"")
            }
        }
        val recorder = Recorder()

        val result = ready(fetch(request("/a/u.bin", "/b/u.bin", sha256 = null), recorder))

        assertArrayEquals(body, result.file.readBytes())
        val onB = server.gets.filter { it.request.path == "/b/u.bin" }.single()
        assertNull(onB.request.header("Range"))
        assertEquals(200, onB.status)
        assertEquals(DownloadKey.forUrl(server.url("/a/u.bin")), result.key)
    }

    @Test
    fun aPartFromAnotherMirrorContinuesOnTheFirstMirrorOfTheNextRequest() {
        // The `.part` came from mirror b in an earlier run; the next run starts at mirror a and continues it there.
        // zh-CN: `.part` 在之前的运行中来自镜像 b; 下次运行从镜像 a 开始, 在 a 上继续.
        val req = request("/a/m.bin", "/b/m.bin")
        store.prepare(req)
        store.setValidators(sha, "\"b1\"", null, null, server.url("/b/m.bin"))
        store.partFile(sha).writeBytes(body.copyOfRange(0, 70_000))
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"a1\"") }

        val result = ready(fetch(req))

        assertArrayEquals(body, result.file.readBytes())
        val get = server.gets.single()
        assertEquals("/a/m.bin", get.request.path)
        assertEquals("bytes=70000-", get.request.header("Range"))
        assertNull(get.request.header("If-Range"))
        assertEquals(body.size - 70_000, get.sentBytes)
    }

}
