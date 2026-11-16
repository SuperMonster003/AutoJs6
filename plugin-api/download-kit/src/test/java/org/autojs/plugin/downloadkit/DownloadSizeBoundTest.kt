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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * plugin-center P12 (the bound the model and font downloaders had before T24): with a known size no byte past it is read.
 * A whole response whose Content-Length is larger is refused before its body, not retried, and the next mirror takes
 * over with the bytes on disk untouched; a body without Content-Length running past the size is cut there and rejected
 * by the size check.
 *
 * zh-CN: plugin-center P12 (模型与字体下载器在 T24 之前就有的上限): 已知大小时不读取超过它的字节. Content-Length 更大的完整应答在读取正文之前被拒绝,
 * 不重试, 由下一个镜像接手, 磁盘上的字节不受影响; 没有 Content-Length 且超出大小的正文在该处截断, 由大小检查拒绝.
 */
class DownloadSizeBoundTest {

    private lateinit var dir: File
    private lateinit var server: TinyHttpServer
    private lateinit var store: DownloadStore
    private lateinit var fetcher: DownloadFetcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val body = Random(33).nextBytes(200_000)
    private val sha = DownloadKey.sha256Hex(body)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("download_kit_bound").toFile()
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

    private fun request(vararg paths: String) = DownloadRequest(paths.map(server::url), sha, body.size.toLong())

    private fun fetch(request: DownloadRequest) = runBlocking { fetcher.fetch(request, AtomicBoolean(false)) }

    @Test
    fun aWholeResponseDeclaringMoreIsRefusedBeforeItsBodyAndTheNextMirrorContinuesThePart() {
        val longer = body + Random(34).nextBytes(500_000)
        store.prepare(request("/a/m.bin", "/b/m.bin"))
        store.partFile(sha).writeBytes(body.copyOf(50_000))
        server.handler = { r ->
            when (r.path) {
                // Ignores Range, as a misconfigured mirror would. zh-CN: 忽略 Range, 就像配置有误的镜像.
                "/a/m.bin" -> TinyHttpServer.Response(200, longer)
                else -> TinyHttpServer.file(r, body)
            }
        }

        val result = fetch(request("/a/m.bin", "/b/m.bin"))

        assertTrue("expected Ready, got $result", result is DownloadOutcome.Ready)
        assertArrayEquals(body, (result as DownloadOutcome.Ready).file.readBytes())
        val gets = server.gets
        // Not retried on mirror a; mirror b continues the untouched part. zh-CN: 不在镜像 a 上重试; 镜像 b 续传未被改动的 part.
        assertEquals(listOf("/a/m.bin" to 200, "/b/m.bin" to 206), gets.map { it.request.path to it.status })
        assertEquals("bytes=50000-", gets[1].request.header("Range"))
        assertEquals(body.size - 50_000, gets[1].sentBytes)
    }

    @Test
    fun aWholeResponseDeclaringMoreFailsWithItsDeclaredSize() {
        server.handler = { TinyHttpServer.Response(200, body + ByteArray(1)) }

        val outcome = fetch(request("/m.bin"))

        assertTrue("expected Failed, got $outcome", outcome is DownloadOutcome.Failed)
        val failure = (outcome as DownloadOutcome.Failed).failure
        assertEquals(DownloadFailureKind.SIZE_MISMATCH, failure.kind)
        assertFalse(failure.retryable)
        assertEquals(0, failure.retries)
        assertEquals(body.size.toLong(), failure.expectedSize)
        assertEquals(body.size + 1L, failure.actualSize)
        assertEquals(0L, failure.downloadedBytes)
        assertEquals(1, server.gets.size)
        assertFalse(store.partFile(sha).exists())
        assertFalse(store.file(sha).exists())
    }

    @Test
    fun aBodyWithoutLengthIsCutAtTheExpectedSizeAndRejected() {
        val longer = body + Random(35).nextBytes(2_000_000)
        server.handler = { TinyHttpServer.Response(200, longer, withoutLength = true) }

        val outcome = fetch(request("/m.bin"))

        assertTrue("expected Failed, got $outcome", outcome is DownloadOutcome.Failed)
        val failure = (outcome as DownloadOutcome.Failed).failure
        assertEquals(DownloadFailureKind.SIZE_MISMATCH, failure.kind)
        assertFalse(failure.retryable)
        // Read up to one buffer past the expected size, not the 2 MB more that were sent.
        // zh-CN: 最多读到预期大小之后的一个缓冲区, 而不是多发送的 2 MB.
        val actual = failure.actualSize!!
        assertTrue("read $actual bytes", actual > body.size && actual <= body.size + 64 * 1024)
        assertFalse(store.partFile(sha).exists())
        assertFalse(store.file(sha).exists())
    }

    @Test
    fun aBodyWithoutLengthOfTheExpectedSizeIsStillAccepted() {
        server.handler = { TinyHttpServer.Response(200, body, withoutLength = true) }

        val outcome = fetch(request("/m.bin"))

        assertTrue("expected Ready, got $outcome", outcome is DownloadOutcome.Ready)
        assertArrayEquals(body, (outcome as DownloadOutcome.Ready).file.readBytes())
    }

}
