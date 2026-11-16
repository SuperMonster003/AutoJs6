package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

/**
 * plugin-center P1.1 (T1, T2): the layout of the package store, its cache check (size, then a fresh SHA-256 every time),
 * damaged metadata read as a miss, the atomic finish of a download and the removal of the old flat layout.
 *
 * zh-CN: plugin-center P1.1 (T1, T2): 安装包仓库的目录结构, 缓存检查 (先比大小, 每次重算 SHA-256), 元数据损坏按未命中处理, 下载的原子完成, 以及旧平铺布局的清除.
 */
class PluginPackageStoreTest {

    private lateinit var dir: File
    private var now = 1_800_000_000_000L
    private lateinit var store: PluginPackageStore

    private val body = Random(3).nextBytes(50_000)
    private val sha = PluginPackageKey.sha256Hex(body)
    private val request = PluginPackageFetcher.Request("https://example.org/p.apk", sha, body.size.toLong(), "org.example.p", 7L)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("plugin_dl_store").toFile()
        store = PluginPackageStore(dir, clock = { now })
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun finished(bytes: ByteArray = body): File {
        store.prepare(request)
        store.partFile(request.key).writeBytes(bytes)
        return store.commit(request.key, PluginPackageKey.sha256Hex(bytes), bytes.size.toLong())
    }

    private fun check(expectedSize: Long? = body.size.toLong()) = runBlocking { store.checkSha256Hit(request.key, expectedSize) }

    @Test
    fun keysFollowT1() {
        assertEquals(sha, request.key)
        assertEquals(sha, PluginPackageKey.of("https://x/y.apk", sha.uppercase()))
        val urlKey = PluginPackageKey.of("https://x/y.apk", null)
        assertTrue(urlKey.startsWith("url-") && urlKey.length == 36)
        assertEquals(urlKey, PluginPackageKey.of("https://x/y.apk", "not-a-hash"))
        assertTrue(PluginPackageKey.isValid(urlKey) && PluginPackageKey.isValid(sha))
        assertFalse(PluginPackageKey.isValid("p1-test.apk"))
    }

    @Test
    fun aFinishedPackageIsAHitAndIsHashedEachTime() {
        val file = finished()
        assertEquals(File(File(dir, sha), PluginPackageStore.PACKAGE_FILE), file)
        assertFalse(store.partFile(sha).exists())
        val meta = store.metaOrNull(sha)!!
        assertEquals(now, meta.completedAt)
        assertEquals("org.example.p", meta.packageName)
        assertEquals(7L, meta.versionCode)

        now += 60_000
        val hit = check()

        assertTrue(hit is PluginPackageStore.HitCheck.Hit)
        assertEquals(now, store.metaOrNull(sha)!!.lastUsedAt)
    }

    @Test
    fun aSizeMismatchIsAMissAndDeletesThePackage() {
        val file = finished()

        val result = check(expectedSize = body.size + 1L)

        assertTrue(result is PluginPackageStore.HitCheck.Miss)
        assertFalse(file.exists())
    }

    @Test
    fun aHashMismatchIsAMissAndDeletesThePackage() {
        val file = finished()
        // One byte changed on disk (P1.7 c). zh-CN: 磁盘上改动 1 个字节 (P1.7 c).
        file.writeBytes(body.copyOf().also { it[100] = (it[100] + 1).toByte() })

        val result = check()

        assertTrue(result is PluginPackageStore.HitCheck.Miss)
        assertEquals("sha256 mismatch", (result as PluginPackageStore.HitCheck.Miss).reason)
        assertFalse(file.exists())
    }

    @Test
    fun damagedMetadataIsAMissAndTheEntryIsDropped() {
        val file = finished()
        for (damaged in listOf("{not json", """{"version":1,"key":"url-0000"}""", """{"version":99,"key":"$sha"}""", "")) {
            if (!file.exists()) finished()
            File(store.entryDir(sha), PluginPackageStore.META_FILE).writeText(damaged)

            assertTrue(store.readMeta(sha) is PluginPackageStore.MetaState.Damaged)
            assertTrue(check() is PluginPackageStore.HitCheck.Miss)
            assertFalse(store.entryDir(sha).exists())
        }
    }

    @Test
    fun aPackageWithoutMetadataIsAMiss() {
        val file = finished()
        File(store.entryDir(sha), PluginPackageStore.META_FILE).delete()

        assertTrue(check() is PluginPackageStore.HitCheck.Miss)
        assertFalse(file.exists())
    }

    @Test
    fun metadataRoundTrips() {
        val meta = PluginPackageMeta(
            key = sha, url = "https://example.org/p.apk", packageName = "p", versionCode = 3L, sizeBytes = 10L, sha256 = sha,
            etag = "\"x\"", lastModified = "Wed, 04 Nov 2026 05:18:55 GMT", completedAt = 5L, lastUsedAt = 6L,
            origin = PluginPackageMeta.Origin.PREFETCH, lastInstallFailure = "cancelled",
        )
        assertEquals(meta, PluginPackageMeta.decode(meta.encode()))
        assertEquals("\"x\"", meta.rangeValidator)
        assertEquals("Wed, 04 Nov 2026 05:18:55 GMT", meta.copy(etag = "W/\"x\"").rangeValidator)
        assertNull(meta.copy(etag = null, lastModified = null).rangeValidator)
    }

    @Test
    fun aUserDownloadTurnsAPrefetchedEntryIntoAUserOne() {
        store.prepare(request.copy(origin = PluginPackageMeta.Origin.PREFETCH))
        assertEquals(PluginPackageMeta.Origin.PREFETCH, store.metaOrNull(sha)!!.origin)
        store.prepare(request)
        assertEquals(PluginPackageMeta.Origin.USER, store.metaOrNull(sha)!!.origin)
        store.prepare(request.copy(origin = PluginPackageMeta.Origin.PREFETCH))
        assertEquals(PluginPackageMeta.Origin.USER, store.metaOrNull(sha)!!.origin)
    }

    @Test
    fun theOldFlatLayoutIsRemovedByTheCleanup() {
        finished()
        val legacy = File(dir, "autojs6-plugin-old.apk").apply { writeBytes(ByteArray(10)) }
        val unknown = File(dir, "something/else.bin").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(5)) }

        val report = store.cleanup({ null }, { null })

        assertEquals(15L, report.legacyBytes)
        assertFalse(legacy.exists())
        assertFalse(unknown.parentFile!!.exists())
        assertTrue(store.packageFile(sha).exists())
    }

    private val plan = PluginPackageMeta.ReinstallPlan(
        plannedAt = 11L, title = "P", signerSha256 = listOf("a".repeat(64)), confirmBeforeInstall = false, replacesVersionCode = 9L, uninstallAskedAt = 12L,
    )

    private fun baseMeta() = PluginPackageMeta(key = sha, url = request.url, packageName = "org.example.p", versionCode = 7L, sizeBytes = body.size.toLong(), sha256 = sha)

    @Test
    fun aReinstallPlanRoundTripsThroughTheMetadata() {
        // Q33 B: the plan is part of meta.json and comes back whole; a plan without a title is damaged metadata.
        // zh-CN: Q33 B: 计划是 meta.json 的一部分, 读回后完全一致; 没有标题的计划属于损坏的元数据.
        val meta = baseMeta().copy(reinstall = plan)
        assertEquals(meta, PluginPackageMeta.decode(meta.encode()))
        val bare = baseMeta().copy(reinstall = plan.copy(signerSha256 = emptyList(), replacesVersionCode = null, uninstallAskedAt = null))
        assertEquals(bare, PluginPackageMeta.decode(bare.encode()))
        assertNull(PluginPackageMeta.decode(baseMeta().encode()).reinstall)
        val broken = meta.encode().replace("\"title\"", "\"name\"")
        assertTrue(runCatching { PluginPackageMeta.decode(broken) }.isFailure)
    }

    @Test
    fun aPlanWrittenBeforeTheDownloadSurvivesTheDownload() {
        assertTrue(store.setReinstallPlan(baseMeta(), plan))
        assertEquals(plan, store.metaOrNull(sha)!!.reinstall)
        assertEquals(listOf(sha), store.reinstallPlans().map { it.key })

        finished()

        assertEquals("prepare and commit keep the plan", plan, store.metaOrNull(sha)!!.reinstall)
        assertTrue(store.setReinstallPlan(baseMeta(), null))
        assertNull(store.metaOrNull(sha)!!.reinstall)
        assertTrue(store.reinstallPlans().isEmpty())
        assertFalse("Removing a plan twice writes nothing", store.setReinstallPlan(baseMeta(), null))
    }

    @Test
    fun aPlannedPackageIsHeldInEveryProcess() {
        // Q33 B: a plan in the metadata holds the package for the retention rules, the manual clearing and the deletion,
        // as markInUse does within a process; a store of another process (a new object on the same directory) sees it too.
        // zh-CN: Q33 B: 元数据中的计划为保留规则, 手动清理与删除持有安装包, 与进程内的 markInUse 相同; 另一进程的仓库 (同一目录上的新对象) 同样看得到.
        finished()
        store.setReinstallPlan(baseMeta(), plan)
        val other = PluginPackageStore(dir, clock = { now })
        now += 30L * PluginPackageRetention.DAY_MILLIS

        val report = other.cleanup(installedVersionCode = { 9L }, newestIndexVersionCode = { 9L }, PluginPackageRetention.Limits(maxTotalBytes = 1L))
        assertTrue(report.decisions.isEmpty())
        assertTrue(other.isInUse(sha))
        assertEquals(0L to body.size.toLong() + other.entry(sha)!!.otherBytes, other.measure(0L))
        assertEquals(0L, other.clear(0L))
        assertTrue(other.packageFile(sha).exists())

        // Once the plan ends, the package is no longer held. zh-CN: 计划结束后不再持有安装包.
        other.setReinstallPlan(baseMeta(), null)
        assertFalse(other.isInUse(sha))
        assertEquals(PluginPackageRetention.Reason.INSTALLED, other.cleanup({ 7L }, { 9L }).decisions.single().reason)
        assertFalse(other.packageFile(sha).exists())
    }

    @Test
    fun aUserClaimTurnsAPrefetchedEntryIntoAUserOne() {
        store.prepare(request.copy(origin = PluginPackageMeta.Origin.PREFETCH))
        store.claimForUser(sha)
        assertEquals(PluginPackageMeta.Origin.USER, store.metaOrNull(sha)!!.origin)
    }

    @Test
    fun installFailuresAreRecorded() {
        finished()
        store.recordInstallFailure(sha, "not confirmed")
        assertEquals("not confirmed", store.metaOrNull(sha)!!.lastInstallFailure)
        store.recordInstallFailure(sha, null)
        assertNull(store.metaOrNull(sha)!!.lastInstallFailure)
    }

}
