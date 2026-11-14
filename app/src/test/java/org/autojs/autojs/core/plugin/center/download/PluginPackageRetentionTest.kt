package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.plugin.center.download.PluginPackageRetention.DAY_MILLIS
import org.autojs.autojs.core.plugin.center.download.PluginPackageRetention.Reason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * plugin-center P1.5 (D3): the retention rules with an injected clock: 7 days unused, `.part` after 3 days, installed or
 * superseded packages, the 2 GiB limit evicting prefetched packages first and then the least recently used, and entries
 * in use left alone.
 *
 * zh-CN: plugin-center P1.5 (D3): 用注入的时钟验证保留规则: 7 天未使用, `.part` 3 天, 已安装或被取代的安装包, 2 GiB 上限先驱逐预下载的包再按最久未使用,
 * 以及正在使用的条目不动.
 */
class PluginPackageRetentionTest {

    private val now = 1_800_000_000_000L

    private fun sha(n: Int) = n.toString(16).padStart(64, '0')

    private fun entry(
        n: Int,
        lastUsedAgo: Long = 0L,
        packageBytes: Long = 100L,
        partBytes: Long = 0L,
        partAgo: Long = 0L,
        packageName: String = "p$n",
        versionCode: Long = 5L,
        origin: PluginPackageMeta.Origin = PluginPackageMeta.Origin.USER,
        damaged: Boolean = false,
    ) = PluginPackageStore.EntryInfo(
        key = sha(n),
        meta = if (damaged) null else PluginPackageMeta(sha(n), packageName = packageName, versionCode = versionCode, sha256 = sha(n), lastUsedAt = now - lastUsedAgo, origin = origin),
        packageBytes = packageBytes,
        partBytes = partBytes,
        packageModified = if (packageBytes > 0) now - lastUsedAgo else 0L,
        partModified = if (partBytes > 0) now - partAgo else 0L,
    )

    private fun plan(
        vararg entries: PluginPackageStore.EntryInfo,
        inUse: Set<String> = emptySet(),
        installed: Map<String, Long> = emptyMap(),
        newest: Map<String, Long> = emptyMap(),
        limit: Long = 2L shl 30,
    ) = PluginPackageRetention.plan(entries.toList(), now, { it in inUse }, { installed[it] }, { newest[it] }, PluginPackageRetention.Limits(maxTotalBytes = limit))
        .associate { it.key to (it.reason to it.partOnly) }

    @Test
    fun packagesUnusedForSevenDaysAreDeleted() {
        val decisions = plan(entry(1, lastUsedAgo = 7 * DAY_MILLIS + 1), entry(2, lastUsedAgo = 6 * DAY_MILLIS))
        assertEquals(mapOf(sha(1) to (Reason.IDLE to false)), decisions)
    }

    @Test
    fun partsOlderThanThreeDaysAreDeleted() {
        val decisions = plan(
            entry(1, packageBytes = 0, partBytes = 50, partAgo = 3 * DAY_MILLIS + 1, lastUsedAgo = 3 * DAY_MILLIS + 1),
            entry(2, packageBytes = 0, partBytes = 50, partAgo = 2 * DAY_MILLIS, lastUsedAgo = 2 * DAY_MILLIS),
            entry(3, packageBytes = 100, partBytes = 50, partAgo = 4 * DAY_MILLIS, lastUsedAgo = DAY_MILLIS),
        )
        assertEquals(mapOf(sha(1) to (Reason.PART_EXPIRED to false), sha(3) to (Reason.PART_EXPIRED to true)), decisions)
    }

    @Test
    fun installedAndSupersededPackagesAreDeleted() {
        val decisions = plan(
            entry(1, versionCode = 5L, lastUsedAgo = DAY_MILLIS),
            entry(2, versionCode = 5L, lastUsedAgo = DAY_MILLIS),
            entry(3, versionCode = 5L, lastUsedAgo = DAY_MILLIS),
            entry(4, versionCode = 5L, lastUsedAgo = 60_000L),
            installed = mapOf("p1" to 5L, "p3" to 6L),
            newest = mapOf("p2" to 6L, "p3" to 5L, "p4" to 6L),
        )
        // p3: a newer version is installed but the index has nothing newer, so the package stays until it ages out; p4 was just used.
        // zh-CN: p3 已安装更新的版本但索引中没有更新的版本, 包保留到过期; p4 刚刚用过.
        assertEquals(mapOf(sha(1) to (Reason.INSTALLED to false), sha(2) to (Reason.SUPERSEDED to false)), decisions)
    }

    @Test
    fun overTheLimitPrefetchedPackagesGoFirstThenTheLeastRecentlyUsed() {
        val decisions = plan(
            entry(1, lastUsedAgo = 5 * DAY_MILLIS, packageBytes = 400),
            entry(2, lastUsedAgo = 1 * DAY_MILLIS, packageBytes = 400, origin = PluginPackageMeta.Origin.PREFETCH),
            entry(3, lastUsedAgo = 4 * DAY_MILLIS, packageBytes = 400),
            entry(4, lastUsedAgo = 3 * DAY_MILLIS, packageBytes = 400),
            entry(5, lastUsedAgo = 60_000L, packageBytes = 400),
            limit = 1_000L,
        )
        assertEquals(mapOf(sha(2) to (Reason.OVER_LIMIT to false), sha(1) to (Reason.OVER_LIMIT to false), sha(3) to (Reason.OVER_LIMIT to false)), decisions)
    }

    @Test
    fun entriesInUseAreNeverTouched() {
        val decisions = plan(
            entry(1, lastUsedAgo = 30 * DAY_MILLIS),
            entry(2, damaged = true, lastUsedAgo = 30 * DAY_MILLIS),
            entry(3, lastUsedAgo = 30 * DAY_MILLIS, packageBytes = 5_000),
            inUse = setOf(sha(1), sha(2), sha(3)),
            installed = mapOf("p1" to 5L),
            limit = 1_000L,
        )
        assertTrue(decisions.isEmpty())
    }

    @Test
    fun damagedEntriesAreDeleted() {
        assertEquals(mapOf(sha(1) to (Reason.DAMAGED to false)), plan(entry(1, damaged = true)))
    }

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("plugin_dl_retention").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun theStoreAppliesThePlanAndKeepsKeysInUse() {
        var clock = now
        val store = PluginPackageStore(dir, clock = { clock })
        fun add(n: Int, packageName: String): String {
            val request = PluginPackageFetcher.Request("https://example.org/$n.apk", sha(n), 10L, packageName, 5L)
            store.prepare(request)
            store.partFile(request.key).writeBytes(ByteArray(10))
            store.commit(request.key, sha(n), 10L)
            return request.key
        }
        val old = add(1, "a")
        val busy = add(2, "b")
        clock += 8 * DAY_MILLIS
        val fresh = add(3, "c")
        store.markInUse(busy)

        val report = store.cleanup({ null }, { null })

        assertEquals(listOf(old), report.decisions.map { it.key })
        assertFalse(store.entryDir(old).exists())
        assertTrue(store.packageFile(busy).exists())
        assertTrue(store.packageFile(fresh).exists())
        store.releaseInUse(busy)
        assertEquals(listOf(busy), store.cleanup({ null }, { null }).decisions.map { it.key })
    }

}
