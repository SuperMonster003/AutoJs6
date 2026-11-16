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
 * plugin-center P10.3 (T20): stores on two roots (e.g. plugin packages under `plugin_dl/` and app updates under their own
 * root) do not affect each other: the cleanup with its limits and rules, the measuring and the clearing of one leave the
 * other alone, the same key lives independently in both, and the fetchers of both download the same file separately.
 *
 * zh-CN: plugin-center P10.3 (T20): 两个根目录上的仓库 (例如 `plugin_dl/` 下的插件安装包与独立根目录下的应用更新) 互不影响: 一个仓库按其上限与规则清理,
 * 统计与清除都不动另一个; 同一个键在两边各自存在; 两边的取包器各自下载同一个文件.
 */
class DownloadStoreDomainsTest {

    private lateinit var base: File
    private var now = 1_800_000_000_000L
    private lateinit var plugins: DownloadStore
    private lateinit var updates: DownloadStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val small = Random(31).nextBytes(20_000)
    private val large = Random(32).nextBytes(60_000)

    @Before
    fun setUp() {
        base = Files.createTempDirectory("download_kit_domains").toFile()
        plugins = DownloadStore(File(base, "plugin_dl"), "package.apk", clock = { now })
        updates = DownloadStore(File(base, "app_update"), "update.apk", clock = { now })
    }

    @After
    fun tearDown() {
        scope.cancel()
        base.deleteRecursively()
    }

    private fun put(store: DownloadStore, bytes: ByteArray, origin: DownloadMeta.Origin = DownloadMeta.Origin.USER, extras: Map<String, Any?> = emptyMap()): String {
        val sha = DownloadKey.sha256Hex(bytes)
        store.prepare(DownloadRequest("https://example.org/${sha.take(8)}", sha, bytes.size.toLong(), origin, extras))
        store.partFile(sha).writeBytes(bytes)
        store.commit(sha, sha, bytes.size.toLong())
        return sha
    }

    @Test
    fun theCleanupOfOneRootLeavesTheOtherAlone() {
        val p1 = put(plugins, small)
        val p2 = put(plugins, large, DownloadMeta.Origin.PREFETCH)
        val u1 = put(updates, large, extras = mapOf("versionCode" to 100L))
        now += DAY_MILLIS

        // The plugin store over its (tiny) limit evicts its prefetched package; the update store has its own rule.
        // zh-CN: 插件仓库超出其 (很小的) 上限, 驱逐预下载的包; 更新仓库有自己的规则.
        val pluginReport = plugins.cleanup(DownloadRetention.Limits(maxTotalBytes = 30_000))
        assertEquals(listOf(p2), pluginReport.decisions.map { it.key })
        assertTrue(updates.file(u1).isFile)

        val updateReport = updates.cleanup(DownloadRetention.Limits(), { entry, _ -> if ((entry.meta?.long("versionCode") ?: 0L) <= 100L) "INSTALLED" else null })
        assertEquals(listOf(u1), updateReport.decisions.map { it.key })
        assertTrue(plugins.file(p1).isFile)
        assertFalse(updates.entryDir(u1).exists())
    }

    @Test
    fun measuringAndClearingStayWithinTheirRoot() {
        val p1 = put(plugins, small)
        val u1 = put(updates, large)
        now += DAY_MILLIS

        val pluginUsage = plugins.measure(0L)
        val updateUsage = updates.measure(0L)
        assertEquals(small.size.toLong(), pluginUsage.first - plugins.entry(p1)!!.otherBytes)
        assertEquals(large.size.toLong(), updateUsage.first - updates.entry(u1)!!.otherBytes)
        assertEquals(0L, pluginUsage.second)

        plugins.clear(0L)
        assertFalse(plugins.entryDir(p1).exists())
        assertTrue(updates.file(u1).isFile)
        assertEquals(updateUsage, updates.measure(0L))
    }

    @Test
    fun theSameKeyLivesIndependentlyInBothRoots() {
        val p = put(plugins, small)
        assertTrue(updates.entry(p) == null)
        val u = put(updates, small)
        assertEquals(p, u)
        updates.markInUse(u)
        assertFalse(plugins.isInUse(p))
        updates.releaseInUse(u)
        plugins.remove(p)
        assertTrue(updates.file(u).isFile)
        assertArrayEquals(small, updates.file(u).readBytes())
    }

    @Test
    fun fetchersOnTwoRootsDownloadTheSameFileSeparately() {
        TinyHttpServer().use { server ->
            server.handler = { r -> TinyHttpServer.file(r, large) }
            val sha = DownloadKey.sha256Hex(large)
            val request = DownloadRequest(server.url("/f.apk"), sha, large.size.toLong())
            val a = DownloadFetcher(plugins, scope = scope)
            val b = DownloadFetcher(updates, scope = scope)

            val first = runBlocking { a.fetch(request, AtomicBoolean(false)) } as DownloadOutcome.Ready
            val second = runBlocking { b.fetch(request, AtomicBoolean(false)) } as DownloadOutcome.Ready
            val again = runBlocking { a.fetch(request, AtomicBoolean(false)) } as DownloadOutcome.Ready

            assertEquals(File(File(File(base, "plugin_dl"), sha), "package.apk"), first.file)
            assertEquals(File(File(File(base, "app_update"), sha), "update.apk"), second.file)
            assertFalse(second.reused)
            assertTrue(again.reused)
            assertEquals(2, server.gets.size)
        }
    }

    private companion object {
        const val DAY_MILLIS = DownloadRetention.DAY_MILLIS
    }

}
