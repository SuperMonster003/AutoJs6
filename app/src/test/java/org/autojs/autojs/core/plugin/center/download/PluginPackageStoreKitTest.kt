package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.plugin.downloadkit.DownloadMeta
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * plugin-center P10.1 (T18, red line 10): the plugin package store on top of the shared download kit keeps what P1 wrote
 * and what the device tools read: `meta.json` written by P1 (SettingsJson) is read with all plugin fields, the plugin
 * layer keeps members of the kit it does not know (the source URL of the bytes), and the log lines matched by
 * `tools/plugin-center` are unchanged.
 *
 * zh-CN: plugin-center P10.1 (T18, 红线 10): 建在共用下载库之上的插件安装包仓库保持 P1 写下的内容与设备工具读取的内容: P1 (SettingsJson) 写的 `meta.json`
 * 读出全部插件字段, 插件层保留它不认识的共用库成员 (字节的来源 URL), `tools/plugin-center` 匹配的日志行不变.
 */
class PluginPackageStoreKitTest {

    private lateinit var dir: File
    private lateinit var server: TinyHttpServer
    private val logs = CopyOnWriteArrayList<String>()
    private lateinit var store: PluginPackageStore
    private lateinit var fetcher: PluginPackageFetcher
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val body = Random(41).nextBytes(200_000)
    private val sha = PluginPackageKey.sha256Hex(body)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("plugin_dl_kit").toFile()
        server = TinyHttpServer()
        store = PluginPackageStore(dir, log = { logs += it })
        fetcher = PluginPackageFetcher(store, retryDelaysMillis = longArrayOf(0L, 0L), scope = scope, log = { logs += it })
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        dir.deleteRecursively()
    }

    @Test
    fun metadataWrittenByP1IsReadWithEveryPluginField() {
        // The encoder of P1, kept here verbatim. zh-CN: P1 的编码方式, 原样保留在此.
        val p1 = SettingsJson.stringify(
            linkedMapOf(
                "version" to 1, "key" to sha, "url" to "https://example.org/p.apk", "packageName" to "org.example.p", "versionCode" to 7L,
                "sizeBytes" to body.size.toLong(), "sha256" to sha, "etag" to "\"v1\"", "completedAt" to 5L, "lastUsedAt" to 6L, "origin" to "PREFETCH",
                "lastInstallFailure" to "not confirmed",
                "reinstall" to linkedMapOf("plannedAt" to 11L, "title" to "P", "signerSha256" to listOf("a".repeat(64)), "confirmBeforeInstall" to false, "replacesVersionCode" to 9L),
            ),
            indent = 2,
        )
        File(dir, sha).mkdirs()
        File(File(dir, sha), PluginPackageStore.META_FILE).writeText(p1)

        val meta = store.metaOrNull(sha)!!

        assertEquals(
            PluginPackageMeta(
                key = sha, url = "https://example.org/p.apk", packageName = "org.example.p", versionCode = 7L, sizeBytes = body.size.toLong(), sha256 = sha,
                etag = "\"v1\"", completedAt = 5L, lastUsedAt = 6L, origin = PluginPackageMeta.Origin.PREFETCH, lastInstallFailure = "not confirmed",
                reinstall = PluginPackageMeta.ReinstallPlan(plannedAt = 11L, title = "P", signerSha256 = listOf("a".repeat(64)), confirmBeforeInstall = false, replacesVersionCode = 9L),
            ),
            meta,
        )
        assertTrue(store.isInUse(sha))
        assertEquals(SettingsJson.parseMap(p1), SettingsJson.parseMap(meta.encode()))
    }

    @Test
    fun pluginUpdatesKeepTheMembersOfTheKit() {
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"") }
        val request = PluginPackageFetcher.Request(server.url("/p.apk"), sha, body.size.toLong(), "org.example.p", 3L)
        assertTrue(runBlocking { fetcher.fetch(request, AtomicBoolean(false), object : PluginPackageFetcher.Listener {}) } is PluginPackageFetcher.Outcome.Ready)
        assertEquals(server.url("/p.apk"), store.core.metaOrNull(sha)!!.sourceUrl)

        store.recordInstallFailure(sha, "cancelled")
        store.annotate(sha, "org.example.other", 9L)
        store.setReinstallPlan(store.metaOrNull(sha)!!, PluginPackageMeta.ReinstallPlan(plannedAt = 1L, title = "P"))

        val core = store.core.metaOrNull(sha)!!
        assertEquals(server.url("/p.apk"), core.sourceUrl)
        assertEquals("cancelled", core.string("lastInstallFailure"))
        assertEquals("org.example.p", core.string("packageName"))
        assertEquals(3L, core.long("versionCode"))
        assertEquals(DownloadMeta.Origin.USER, core.origin)
        // A finished download clears the last install failure (P1 commit). zh-CN: 下载完成时清除上次安装失败 (P1 的 commit).
        store.partFile(sha).writeBytes(body)
        store.commit(sha, sha, body.size.toLong())
        assertNull(store.metaOrNull(sha)!!.lastInstallFailure)
        assertEquals(server.url("/p.apk"), store.core.metaOrNull(sha)!!.sourceUrl)
    }

    @Test
    fun theLogLinesOfTheDeviceToolsAreUnchanged() {
        val first = AtomicBoolean(true)
        server.handler = { r -> TinyHttpServer.file(r, body, etag = "\"v1\"", cutAfter = if (first.getAndSet(false)) 50_000 else null) }
        val request = PluginPackageFetcher.Request(server.url("/p.apk"), sha, body.size.toLong(), "org.example.p", 3L)
        val listener = object : PluginPackageFetcher.Listener {}

        runBlocking { fetcher.fetch(request, AtomicBoolean(false), listener) }
        runBlocking { fetcher.fetch(request, AtomicBoolean(false), listener) }

        // tools/plugin-center/pc_device_check.py and p3_rows_check.py match these. zh-CN: pc_device_check.py 与 p3_rows_check.py 按这些匹配.
        assertTrue(logs.toString(), logs.any { Regex("""Plugin package ${sha.take(12)} downloaded: (\d+) B \(resumed\)""").containsMatchIn(it) })
        assertTrue(logs.toString(), logs.any { Regex("""Plugin package store: hit $sha \((\d+) B\) verified in (\d+) ms""").containsMatchIn(it) })
        assertTrue(logs.toString(), logs.any { it.startsWith("Plugin package download retry 1/2 in 0 ms: ") })
    }

}
