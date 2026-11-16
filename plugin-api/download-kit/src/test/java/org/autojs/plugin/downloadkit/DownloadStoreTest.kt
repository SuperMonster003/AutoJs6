package org.autojs.plugin.downloadkit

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
 * plugin-center P10.1 (T18): the layout of the store with a caller's file name, its cache check (size, then a fresh
 * SHA-256 every time), damaged metadata read as a miss, the metadata with the caller's extras, and the policy hooks.
 *
 * zh-CN: plugin-center P10.1 (T18): 使用调用方文件名的仓库目录结构, 缓存检查 (先比大小, 每次重算 SHA-256), 元数据损坏按未命中处理, 带调用方 extras 的
 * 元数据, 以及策略钩子.
 */
class DownloadStoreTest {

    private lateinit var dir: File
    private var now = 1_800_000_000_000L
    private lateinit var store: DownloadStore

    private val body = Random(3).nextBytes(50_000)
    private val sha = DownloadKey.sha256Hex(body)
    private val request = DownloadRequest("https://example.org/f.woff2", sha, body.size.toLong(), extras = mapOf("font" to "fira", "fontVersion" to 3L))

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("download_kit_store").toFile()
        store = DownloadStore(dir, "font.woff2", clock = { now })
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun finished(bytes: ByteArray = body, target: DownloadStore = store): File {
        target.prepare(request)
        target.partFile(request.key).writeBytes(bytes)
        return target.commit(request.key, DownloadKey.sha256Hex(bytes), bytes.size.toLong())
    }

    private fun check(expectedSize: Long? = body.size.toLong()) = runBlocking { store.checkSha256Hit(request.key, expectedSize) }

    @Test
    fun keys() {
        assertEquals(sha, request.key)
        assertEquals(sha, DownloadKey.of("https://x/y", sha.uppercase()))
        val urlKey = DownloadKey.of("https://x/y", null)
        assertTrue(urlKey.startsWith("url-") && urlKey.length == 36)
        assertEquals(urlKey, DownloadKey.of("https://x/y", "not-a-hash"))
        assertEquals(urlKey, DownloadRequest(listOf("https://x/y", "https://mirror/y")).key)
        assertTrue(DownloadKey.isValid(urlKey) && DownloadKey.isValid(sha))
        assertFalse(DownloadKey.isValid("font.woff2"))
    }

    @Test
    fun aFinishedFileIsAHitAndIsHashedEachTime() {
        val file = finished()
        assertEquals(File(File(dir, sha), "font.woff2"), file)
        assertEquals(File(File(dir, sha), "font.woff2.part"), store.partFile(sha))
        assertFalse(store.partFile(sha).exists())
        val meta = store.metaOrNull(sha)!!
        assertEquals(now, meta.completedAt)
        assertEquals("fira", meta.string("font"))
        assertEquals(3L, meta.long("fontVersion"))

        now += 60_000
        val hit = check()

        assertTrue(hit is DownloadStore.HitCheck.Hit)
        assertEquals(now, store.metaOrNull(sha)!!.lastUsedAt)
        assertTrue(store.hasFinishedFile(sha, body.size.toLong()))
        assertFalse(store.hasFinishedFile(sha, body.size + 1L))
    }

    @Test
    fun aSizeOrHashMismatchIsAMissAndDeletesTheFile() {
        val file = finished()
        assertTrue(check(expectedSize = body.size + 1L) is DownloadStore.HitCheck.Miss)
        assertFalse(file.exists())

        finished()
        file.writeBytes(body.copyOf().also { it[100] = (it[100] + 1).toByte() })
        val result = check()
        assertEquals("sha256 mismatch", (result as DownloadStore.HitCheck.Miss).reason)
        assertFalse(file.exists())
    }

    @Test
    fun damagedOrMissingMetadataIsAMissAndTheEntryIsDropped() {
        for (damaged in listOf("{not json", """{"version":1,"key":"url-0000"}""", """{"version":99,"key":"$sha"}""", "", """{"version":1,"key":"$sha","sha256":"${"0".repeat(64)}"}""")) {
            finished()
            File(store.entryDir(sha), DownloadStore.META_FILE).writeText(damaged)

            assertTrue(damaged, store.readMeta(sha) is DownloadStore.MetaState.Damaged)
            assertTrue(check() is DownloadStore.HitCheck.Miss)
            assertFalse(store.entryDir(sha).exists())
        }
        finished()
        File(store.entryDir(sha), DownloadStore.META_FILE).delete()
        assertTrue(check() is DownloadStore.HitCheck.Miss)
        assertFalse(store.entryDir(sha).exists())
    }

    @Test
    fun metadataRoundTripsWithExtras() {
        val meta = DownloadMeta(
            key = sha, url = "https://example.org/f", sizeBytes = 10L, sha256 = sha, etag = "\"x\"", lastModified = "Wed, 04 Nov 2026 05:18:55 GMT",
            sourceUrl = "https://mirror.example.org/f", completedAt = 5L, lastUsedAt = 6L, origin = DownloadMeta.Origin.PREFETCH,
            extras = mapOf("name" to "n", "count" to 7L, "flag" to true, "ratio" to 0.5, "list" to listOf("a", "b"), "plan" to mapOf("at" to 11L, "title" to "T")),
        )
        assertEquals(meta, DownloadMeta.decode(meta.encode()))
        assertEquals("\"x\"", meta.rangeValidator)
        assertEquals("Wed, 04 Nov 2026 05:18:55 GMT", meta.copy(etag = "W/\"x\"").rangeValidator)
        assertNull(meta.copy(etag = null, lastModified = null).rangeValidator)
        assertEquals("https://mirror.example.org/f", meta.source)
        assertEquals("https://example.org/f", meta.copy(sourceUrl = null).source)
        assertEquals(meta.extras - "name", meta.withExtra("name", null).extras)
        assertTrue(runCatching { meta.withExtra("etag", "y") }.isFailure)
        assertTrue(runCatching { DownloadRequest("https://x", extras = mapOf("url" to "y")) }.isFailure)
    }

    @Test
    fun metadataWrittenByPluginCenterP1IsRead() {
        // The layout of `meta.json` did not change (P10.1): a file written before the kit existed reads the same.
        // zh-CN: `meta.json` 的布局没有变化 (P10.1): 共用库出现之前写下的文件读取结果相同.
        val text = """
            {
              "version": 1,
              "key": "$sha",
              "url": "https://github.com/x/y/releases/download/v1/p.apk",
              "packageName": "org.example.p",
              "versionCode": 7,
              "sizeBytes": 50000,
              "sha256": "$sha",
              "etag": "\"0x8D\"",
              "completedAt": 1800000000000,
              "lastUsedAt": 1800000000001,
              "origin": "PREFETCH",
              "reinstall": {"plannedAt": 11, "title": "P", "signerSha256": ["${"a".repeat(64)}"], "confirmBeforeInstall": false}
            }
        """.trimIndent()
        val meta = DownloadMeta.decode(text)
        assertEquals("https://github.com/x/y/releases/download/v1/p.apk", meta.url)
        assertNull(meta.sourceUrl)
        assertEquals(meta.url, meta.source)
        assertEquals(50_000L, meta.sizeBytes)
        assertEquals("\"0x8D\"", meta.etag)
        assertEquals(DownloadMeta.Origin.PREFETCH, meta.origin)
        assertEquals("org.example.p", meta.string("packageName"))
        assertEquals(7L, meta.long("versionCode"))
        assertEquals(mapOf("plannedAt" to 11L, "title" to "P", "signerSha256" to listOf("a".repeat(64)), "confirmBeforeInstall" to false), meta.extras["reinstall"])
        assertEquals(meta, DownloadMeta.decode(meta.encode()))
    }

    @Test
    fun prepareKeepsStoredExtrasAndTheUserOrigin() {
        store.prepare(request.copy(origin = DownloadMeta.Origin.PREFETCH, extras = mapOf("font" to "fira", "note" to "kept")))
        assertEquals(DownloadMeta.Origin.PREFETCH, store.metaOrNull(sha)!!.origin)
        store.prepare(request.copy(extras = mapOf("font" to "fira2", "note" to null)))
        val meta = store.metaOrNull(sha)!!
        assertEquals(DownloadMeta.Origin.USER, meta.origin)
        assertEquals("fira2", meta.string("font"))
        assertEquals("kept", meta.string("note"))
        store.prepare(request.copy(origin = DownloadMeta.Origin.PREFETCH))
        assertEquals(DownloadMeta.Origin.USER, store.metaOrNull(sha)!!.origin)
    }

    @Test
    fun thePolicyChecksHoldsAndAdjustsTheMetadata() {
        val policy = object : DownloadStore.MetaPolicy {
            override fun accepts(meta: DownloadMeta) = meta.extras["bad"] == null
            override fun holds(meta: DownloadMeta) = meta.extras["pinned"] == true
            override fun onCommit(meta: DownloadMeta) = meta.withExtra("error", null)
        }
        val held = DownloadStore(dir, "font.woff2", clock = { now }, policy = policy)
        held.prepare(request.copy(extras = mapOf("error" to "last time")))
        held.partFile(sha).writeBytes(body)
        held.commit(sha, sha, body.size.toLong())
        assertNull(held.metaOrNull(sha)!!.extras["error"])

        held.updateMeta(sha) { it.withExtra("pinned", true) }
        assertTrue(held.isInUse(sha))
        now += 30 * DownloadRetention.DAY_MILLIS
        assertTrue(held.cleanup(DownloadRetention.Limits(maxTotalBytes = 1L)).decisions.isEmpty())
        assertEquals(0L, held.clear(0L))
        // A store without the policy on the same root does not see the hold. zh-CN: 同一根目录上不带该策略的仓库看不到持有.
        assertFalse(DownloadStore(dir, "font.woff2", clock = { now }).isInUse(sha))

        held.updateMeta(sha) { it.withExtra("pinned", null).withExtra("bad", true) }
        assertTrue(held.readMeta(sha) is DownloadStore.MetaState.Damaged)
        assertFalse(held.isInUse(sha))
    }

    @Test
    fun foreignFilesAreRemovedByTheCleanup() {
        finished()
        val legacy = File(dir, "old-font.woff2").apply { writeBytes(ByteArray(10)) }
        val unknown = File(dir, "something/else.bin").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(5)) }

        val report = store.cleanup()

        assertEquals(15L, report.foreignBytes)
        assertFalse(legacy.exists())
        assertFalse(unknown.parentFile!!.exists())
        assertTrue(store.file(sha).exists())
    }

    @Test
    fun anInvalidFileNameIsRefused() {
        for (name in listOf("", "a/b", "meta.json", "x.part")) {
            assertTrue(name, runCatching { DownloadStore(dir, name) }.isFailure)
        }
    }

}
