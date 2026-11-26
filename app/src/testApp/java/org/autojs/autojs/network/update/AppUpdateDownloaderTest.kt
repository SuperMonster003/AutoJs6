package org.autojs.autojs.network.update

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.autojs.autojs.core.plugin.center.download.TinyHttpServer
import org.autojs.plugin.downloadkit.DownloadFetcher
import org.autojs.plugin.downloadkit.DownloadKey
import org.autojs.plugin.downloadkit.DownloadStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * plugin-center P11.2 (D20, T20 - T22): the app update download against an HTTP server in the test process: the state path,
 * one request for the same version started twice, the self check refusing and deleting a package for each of its three
 * reasons, installing again without a request, a damaged cached package downloaded again, the resting state found again after
 * a process start, and the retention rules (installed, superseded).
 *
 * zh-CN: plugin-center P11.2 (D20, T20 - T22): 在测试进程内的 HTTP 服务器上验证应用更新下载: 状态路径, 同一版本开始两次只发一次请求, 自检的三项各自拒绝并删除
 * 安装包, 再次安装不发请求, 损坏的缓存安装包重新下载, 进程重启后找回静止状态, 以及保留规则 (已安装, 已被取代).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class AppUpdateDownloaderTest {

    private lateinit var dir: File
    private lateinit var server: TinyHttpServer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val now = AtomicLong(1_000_000_000_000L)

    private val body = Random(11).nextBytes(400_000)
    private val sha = DownloadKey.sha256Hex(body)

    private class FakeHost : AppUpdateDownloader.Host {
        override val packageName = "org.autojs.autojs6"
        @Volatile var installed = 6640L
        @Volatile var signers = setOf("aa".repeat(32))
        @Volatile var archive = AppUpdateArchive("org.autojs.autojs6", 6641L, setOf("aa".repeat(32)))
        @Volatile var foreground = true
        val installs = CopyOnWriteArrayList<File>()
        val reads = CopyOnWriteArrayList<File>()
        override fun installedVersionCode() = installed
        override fun installedSignerSha256() = signers
        override fun readArchive(file: File): AppUpdateArchive {
            reads += file
            Thread.sleep(30)
            return archive
        }
        override suspend fun isForeground() = foreground
        override fun install(file: File) {
            installs += file
        }
    }

    private val host = FakeHost()

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("app_update").toFile()
        server = TinyHttpServer()
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"0x8DF3985029F9511\"") }
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        dir.deleteRecursively()
    }

    private fun store() = DownloadStore(dir, fileName = AppUpdates.FILE_NAME, clock = { now.get() })

    private fun downloader(store: DownloadStore = store()) =
        AppUpdateDownloader(store, DownloadFetcher(store, retryDelaysMillis = longArrayOf(0L, 0L), scope = scope), scope, host, retryCount = 2)

    private fun target(sha256: String? = sha, versionName: String = "6.8.1", versionCode: Long = 6641L, path: String = "/autojs6-v6.8.1-x86_64.apk") =
        AppUpdateTarget(versionName, versionCode, "x86_64", path.substringAfterLast('/'), server.url(path), sha256, body.size.toLong())

    private fun settle(downloader: AppUpdateDownloader): AppUpdateState = runBlocking {
        withTimeout(20_000) { downloader.state.first { !it.isActive } }
    }

    private fun seen(downloader: AppUpdateDownloader): MutableList<String> {
        val names = CopyOnWriteArrayList<String>()
        scope.launch(Dispatchers.Unconfined) {
            downloader.state.collect { state -> state.javaClass.simpleName.let { if (names.lastOrNull() != it) names += it } }
        }
        return names
    }

    private fun downloaded(state: AppUpdateState): AppUpdateState.Downloaded {
        assertTrue("expected Downloaded, got $state", state is AppUpdateState.Downloaded)
        return state as AppUpdateState.Downloaded
    }

    private fun failed(state: AppUpdateState): AppUpdateState.Failed {
        assertTrue("expected Failed, got $state", state is AppUpdateState.Failed)
        return state as AppUpdateState.Failed
    }

    @Test
    fun aDownloadGoesFromIdleThroughDownloadingAndVerifyingToDownloadedAndInstallsInTheForeground() {
        val downloader = downloader()
        val names = seen(downloader)
        assertTrue(downloader.start(target()))
        val done = downloaded(settle(downloader))
        assertEquals(listOf("Idle", "Downloading", "Verifying", "Downloaded"), names.toList())
        assertEquals(sha, done.key)
        assertEquals(6641L, done.target.versionCode)
        assertEquals(1, server.gets.size)
        assertEquals(listOf(File(File(dir, sha), "update.apk")), host.installs.toList())
        assertEquals(6641L, downloader.store.metaOrNull(sha)!!.long(AppUpdateTarget.EXTRA_VERSION_CODE))
        assertEquals("6.8.1", downloader.store.metaOrNull(sha)!!.string(AppUpdateTarget.EXTRA_VERSION_NAME))
    }

    @Test
    fun aPackageReadyWhileTheAppIsInTheBackgroundRestsAsDownloadedAndInstallsAgainWithoutARequest() {
        host.foreground = false
        val downloader = downloader()
        downloader.start(target())
        val done = downloaded(settle(downloader))
        assertTrue(host.installs.isEmpty())
        assertEquals(1, server.gets.size)

        // An entry starts it again in the foreground: hashed again, checked again, installed, no request (D20).
        host.foreground = true
        server.clearLog()
        val names = seen(downloader)
        downloader.start(done.target)
        downloaded(settle(downloader))
        assertEquals(0, server.log.size)
        assertEquals(1, host.installs.size)
        assertEquals(listOf("Downloaded", "Verifying", "Downloaded"), names.toList())
    }

    @Test
    fun theSameVersionStartedTwiceSendsOneRequest() {
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"").also { Thread.sleep(150) } }
        val downloader = downloader()
        assertTrue(downloader.start(target(), installWhenReady = false))
        assertFalse(downloader.start(target()))
        downloaded(settle(downloader))
        assertEquals(1, server.gets.size)
        // The second start asked for the installation, and the app is in the foreground.
        // zh-CN: 第二次开始要求安装, 且应用在前台.
        assertEquals(1, host.installs.size)
    }

    @Test
    fun eachFailedSelfCheckRefusesAndDeletesThePackage() {
        val cases = listOf(
            AppUpdateArchive("org.example.other", 6641L, setOf("aa".repeat(32))) to AppUpdatePackageProblem.PackageMismatch("org.autojs.autojs6", "org.example.other"),
            AppUpdateArchive("org.autojs.autojs6", 6641L, setOf("bb".repeat(32))) to AppUpdatePackageProblem.SignerMismatch,
            AppUpdateArchive("org.autojs.autojs6", 6640L, setOf("aa".repeat(32))) to AppUpdatePackageProblem.NotNewer(6640L, 6640L),
            AppUpdateArchive(null, null, emptySet()) to AppUpdatePackageProblem.NotAnApk,
        )
        for ((archive, problem) in cases) {
            host.archive = archive
            server.clearLog()
            val downloader = downloader()
            downloader.start(target())
            val result = failed(settle(downloader))
            assertEquals(AppUpdateFailure.Package(problem), result.failure)
            assertFalse(result.hasFile)
            assertNull("$problem: the entry is deleted", downloader.store.entry(sha))
            assertTrue(host.installs.isEmpty())
            assertEquals(1, server.gets.size)
        }
    }

    @Test
    fun unreadableCertificatesOnEitherSideFail() {
        host.archive = AppUpdateArchive("org.autojs.autojs6", 6641L, emptySet())
        assertEquals(AppUpdatePackageProblem.SignerMismatch, AppUpdatePackageCheck.check(host.archive, host.packageName, host.signers, 6640L))
        assertEquals(
            AppUpdatePackageProblem.SignerMismatch,
            AppUpdatePackageCheck.check(AppUpdateArchive("org.autojs.autojs6", 6641L, host.signers), host.packageName, emptySet(), 6640L),
        )
        // A rotated key keeps the installed certificate in the history; case does not matter.
        // zh-CN: 密钥轮换后历史中仍有已安装的证书; 大小写不影响.
        assertNull(
            AppUpdatePackageCheck.check(
                AppUpdateArchive("org.autojs.autojs6", 6641L, setOf("AA".repeat(32), "cc".repeat(32))), host.packageName, host.signers, 6640L,
            ),
        )
    }

    @Test
    fun aDamagedCachedPackageIsDetectedAndDownloadedAgain() {
        host.foreground = false
        val downloader = downloader()
        downloader.start(target())
        downloaded(settle(downloader))
        RandomAccessFile(File(File(dir, sha), "update.apk"), "rw").use { it.seek(1234); it.write(it.read() xor 0xff) }
        server.clearLog()
        downloader.start(target())
        downloaded(settle(downloader))
        assertEquals(1, server.gets.size)
        assertNull(server.gets[0].request.header("Range"))
        assertEquals(sha, DownloadKey.sha256Hex(File(File(dir, sha), "update.apk").readBytes()))
    }

    @Test
    fun anAssetWithoutDigestIsKeyedByUrlAndInstallsAgainWithoutARequest() {
        host.foreground = false
        val downloader = downloader()
        val target = target(sha256 = null)
        downloader.start(target)
        val done = downloaded(settle(downloader))
        assertTrue(done.key.startsWith(DownloadKey.URL_PREFIX))
        server.clearLog()
        downloader.start(done.target)
        downloaded(settle(downloader))
        assertEquals("no conditional request either", 0, server.log.size)

        // A damaged file of a URL key goes too.
        // zh-CN: URL 键的损坏文件同样被删除并重下.
        RandomAccessFile(File(File(dir, done.key), "update.apk"), "rw").use { it.seek(10); it.write(it.read() xor 0x01) }
        downloader.start(done.target)
        downloaded(settle(downloader))
        assertEquals(1, server.gets.size)
    }

    @Test
    fun aCancelledDownloadKeepsItsPartAndTheRetryResumesWithRange() {
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", cutAfter = if (r.header("Range") == null) 150_000 else null) }
        val store = store()
        val downloader = AppUpdateDownloader(store, DownloadFetcher(store, retryDelaysMillis = LongArray(0), scope = scope), scope, host, retryCount = 0)
        downloader.start(target())
        val first = failed(settle(downloader))
        assertTrue(first.failure is AppUpdateFailure.Fetch)
        assertEquals(150_000L, downloader.store.entry(sha)!!.partBytes)

        server.clearLog()
        downloader.start(target())
        downloaded(settle(downloader))
        assertEquals(1, server.gets.size)
        assertEquals("bytes=150000-", server.gets[0].request.header("Range"))
        assertEquals(body.size - 150_000, server.gets[0].sentBytes)
    }

    @Test
    fun cancellingGoesBackToIdleAndKeepsWhatArrived() {
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"").also { Thread.sleep(400) } }
        val downloader = downloader()
        downloader.start(target())
        Thread.sleep(100)
        downloader.cancel()
        assertEquals(AppUpdateState.Idle, downloader.state.value)
        Thread.sleep(800)
        assertEquals(AppUpdateState.Idle, downloader.state.value)
        assertTrue(host.installs.isEmpty())
    }

    @Test
    fun aRestartFindsTheDownloadedPackageAgain() {
        host.foreground = false
        downloaded(settle(downloader().also { it.start(target()) }))
        val restarted = downloader()
        assertEquals(AppUpdateState.Idle, restarted.state.value)
        val restored = downloaded(restarted.restore())
        assertEquals("6.8.1", restored.target.versionName)
        assertEquals(sha, restored.target.sha256)
        assertEquals(body.size.toLong(), restored.sizeBytes)
        assertEquals(restored, restarted.downloadedOf("6.8.1"))
        assertNull(restarted.downloadedOf("6.8.2"))

        // Once installed, it is not offered any more.
        // zh-CN: 装上之后不再提供.
        host.installed = 6641L
        assertNull(downloader().downloadedOf("6.8.1"))
    }

    @Test
    fun aPackageLeavesTheStoreOnceItsVersionIsInstalled() {
        host.foreground = false
        val downloader = downloader()
        downloader.start(target())
        downloaded(settle(downloader))
        assertTrue(downloader.cleanup().decisions.isEmpty())
        host.installed = 6641L
        val report = downloader.cleanup()
        assertEquals(listOf(AppUpdateDownloader.RULE_INSTALLED), report.decisions.map { it.rule })
        assertNull(downloader.store.entry(sha))
        assertEquals(AppUpdateState.Idle, downloader.state.value)
    }

    @Test
    fun aPackageLeavesTheStoreOnceANewerVersionIsFound() {
        host.foreground = false
        val downloader = downloader()
        downloader.start(target())
        downloaded(settle(downloader))
        now.addAndGet(10 * 60 * 1000L)
        // The same version name with a higher versionCode in version.properties (builds count up) keeps it.
        // zh-CN: 版本名相同而 version.properties 的 versionCode 更高 (构建会递增) 时保留.
        assertTrue(downloader.cleanup("6.8.1", 6650L).decisions.isEmpty())
        val report = downloader.cleanup("6.8.2", 6700L)
        assertEquals(listOf(AppUpdateDownloader.RULE_SUPERSEDED), report.decisions.map { it.rule })
        assertNull(downloader.store.entry(sha))
        assertEquals(AppUpdateState.Idle, downloader.state.value)
    }

    @Test
    fun anotherVersionReplacesTheRunningDownload() {
        val other = Random(12).nextBytes(200_000)
        val otherSha = DownloadKey.sha256Hex(other)
        server.handler = { r ->
            if (r.path.contains("6.8.2")) TinyHttpServer.file(r, other, etag = "\"v2\"")
            else TinyHttpServer.file(r, body, etag = "\"v1\"").also { Thread.sleep(500) }
        }
        host.archive = AppUpdateArchive("org.autojs.autojs6", 6700L, host.signers)
        val downloader = downloader()
        downloader.start(target(), installWhenReady = false)
        Thread.sleep(100)
        downloader.start(AppUpdateTarget("6.8.2", 6700L, "x86_64", "b.apk", server.url("/autojs6-v6.8.2.apk"), otherSha, other.size.toLong()), installWhenReady = false)
        val done = downloaded(settle(downloader))
        assertEquals("6.8.2", done.target.versionName)
        Thread.sleep(600)
        assertEquals(done, downloader.state.value)
    }
}
