package org.autojs.autojs.core.plugin.center

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationTargetException

/**
 * The deferred entries of a plugin index (plugin-center P23.1, maintainer 2026-11-18): `deferredItems` and `publishedHost`
 * are read beside the items and never join them, indexes without them read as before, a malformed deferred member does not
 * fail the index, the local cache keeps them after its older members (a cache written before knows none), and an online
 * refresh replaces them source by source.
 *
 * zh-CN: 插件索引的暂缓条目 (plugin-center P23.1, 维护者 2026-11-18): `deferredItems` 与 `publishedHost` 与 items 并列读取且从不并入 items,
 * 没有它们的索引照旧读取, 格式错误的暂缓成员不使索引失效, 本地缓存把它们写在原有成员之后 (此前写下的缓存不知道任何暂缓条目), 在线刷新逐个来源替换它们.
 */
class PluginIndexDeferredItemsTest {

    private fun entry(packageName: String, versionCode: Long, requiresHostVersion: Long, extra: String = "") =
        """{"packageName":"$packageName","title":"$packageName","requiresHostVersion":$requiresHostVersion$extra,"releases":[""" +
            """{"versionName":"1.$versionCode.0","versionCode":$versionCode,"apkUrl":"https://example.test/$packageName-$versionCode.apk",""" +
            """"changelogUrl":"https://example.test/$packageName.md"}]}"""

    private fun document(json: String, source: PluginIndexSource = PluginIndexSource.OFFICIAL): PluginIndexDocument {
        val parser = PluginIndexRepository::class.java.getDeclaredMethod(
            "parseIndexDocument", JSONObject::class.java, PluginIndexSource::class.java, String::class.java,
        ).apply { isAccessible = true }
        return try {
            parser.invoke(PluginIndexRepository(), JSONObject(json), source, null) as PluginIndexDocument
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
    }

    private val host6640 = PluginIndexPublishedHost("6.8.0", 6640L)

    @Test
    fun deferredItemsAreReadApartFromTheItems() {
        val doc = document(
            """{"schemaVersion":2,"source":"official","publishedHost":{"versionName":"6.8.0","versionCode":6640},""" +
                """"items":[${entry("a", 5, 6600)}],"deferredItems":[${entry("b", 14, 6641)},${entry("c", 90, 6641)}]}""",
        )
        assertEquals(listOf("a"), doc.items.map { it.packageName })
        assertEquals(listOf("b", "c"), doc.deferred.map { it.packageName })
        assertEquals(listOf(6641L, 6641L), doc.deferred.map { it.requiresHostVersion })
        assertEquals("https://example.test/c-90.apk", doc.deferred[1].releases.single().apkUrl)
        assertEquals("https://example.test/c.md", doc.deferred[1].releases.single().changelogUrl)
        assertEquals(host6640, doc.publishedHost)
    }

    @Test
    fun indexesWithoutTheNewMembersReadAsBefore() {
        // Older official indexes and the third-party index have neither member; the older "plugins" array still reads.
        for (json in listOf("""{"schemaVersion":2,"items":[${entry("a", 5, 6600)}]}""", """{"plugins":[${entry("a", 5, 6600)}]}""")) {
            val doc = document(json, PluginIndexSource.THIRD_PARTY)
            assertEquals(json, listOf("a"), doc.items.map { it.packageName })
            assertEquals(json, emptyList<PluginIndexEntry>(), doc.deferred)
            assertNull(json, doc.publishedHost)
        }
        val empty = document("""{"publishedHost":{"versionName":"6.8.1","versionCode":6642},"items":[],"deferredItems":[]}""")
        assertEquals(emptyList<PluginIndexEntry>(), empty.items)
        assertEquals(emptyList<PluginIndexEntry>(), empty.deferred)
        assertEquals(PluginIndexPublishedHost("6.8.1", 6642L), empty.publishedHost)
    }

    @Test
    fun aPackageInBothListsIsUpdatedToTheReleaseTheItemsList() {
        // `items` holds the latest release the published AutoJs6 can use, `deferredItems` the latest release.
        val doc = document("""{"items":[${entry("x", 10, 6640)}],"deferredItems":[${entry("x", 12, 6641)}]}""")
        val item = doc.items.single()
        assertEquals(10L, item.releases.single().versionCode)
        assertEquals(12L, doc.deferred.single().releases.single().versionCode)
        // The update check reads the items: an installed 9 is offered 10, never the deferred 12.
        val target = PluginReleaseTargetPolicy.resolve(
            releases = item.releases,
            installedVersionCode = 9L,
            allowUpdateCheck = true,
            isIgnored = { false },
            isSupportedByHost = { PluginHostRequirementPolicy.isSupported(6640L, item.requiresHostVersion, it) },
        )
        assertEquals(10L, target?.release?.versionCode)
    }

    @Test
    fun malformedDeferredMembersDoNotFailTheIndex() {
        val items = """"items":[${entry("a", 5, 6600)}]"""
        assertEquals(emptyList<PluginIndexEntry>(), document("""{$items,"deferredItems":{"b":1}}""").deferred)
        assertEquals(emptyList<PluginIndexEntry>(), document("""{$items,"deferredItems":"b"}""").deferred)
        val mixed = document("""{$items,"deferredItems":[42,{},{"packageName":"  "},null,${entry("b", 14, 6641)}]}""")
        assertEquals(listOf("a"), mixed.items.map { it.packageName })
        assertEquals(listOf("b"), mixed.deferred.map { it.packageName })
        for (host in listOf("""{"versionName":"6.8.0"}""", """{"versionCode":0}""", """{"versionCode":"x"}""", "\"6.8.0\"", "null")) {
            assertNull(host, document("""{$items,"publishedHost":$host}""").publishedHost)
        }
        assertEquals(PluginIndexPublishedHost(null, 6640L), document("""{$items,"publishedHost":{"versionName":"null","versionCode":"6640"}}""").publishedHost)
        assertEquals(PluginIndexPublishedHost(null, 6640L), document("""{$items,"publishedHost":{"versionName":"  ","versionCode":6640.0}}""").publishedHost)
    }

    @Test
    fun malformedItemsStillFailTheIndex() {
        // Deferred entries alone never stand in for the items: a response without them is no authoritative empty source.
        assertThrows(IllegalArgumentException::class.java) { document("""{"deferredItems":[${entry("b", 14, 6641)}]}""") }
        assertThrows(IllegalArgumentException::class.java) { document("""{"items":[42],"deferredItems":[]}""") }
    }

    // A cache entry as the encoder writes it (no icons: android.net.Uri cannot be built on the JVM).
    private fun cached(packageName: String, versionCode: Long, source: PluginIndexSource = PluginIndexSource.OFFICIAL, requires: Long? = null) =
        PluginIndexEntry(
            packageName = packageName, title = packageName, supportedAbis = listOf("x86_64"), requiresHostVersion = requires, source = source,
            releases = listOf(PluginIndexRelease("1.$versionCode.0", versionCode, apkUrl = "https://example.test/$packageName-$versionCode.apk")),
        )

    @Test
    fun theCacheWritesTheDeferredListsAfterItsOlderMembers() {
        val snapshot = PluginIndexRepository.CacheSnapshot(
            entries = listOf(cached("a", 5)),
            fetchedSources = setOf(PluginIndexSource.OFFICIAL),
            languageTag = "en",
            fetchedAtMs = mapOf(PluginIndexSource.OFFICIAL to 1763430000000L),
            deferredEntries = listOf(cached("b", 14, requires = 6641L), cached("c", 90, requires = 6641L)),
            deferredSources = setOf(PluginIndexSource.OFFICIAL),
            publishedHosts = mapOf(PluginIndexSource.OFFICIAL to host6640),
        )
        val text = PluginIndexRepository.encodeCache(snapshot)
        val older = PluginIndexRepository.encodeCache(snapshot.copy(deferredEntries = emptyList(), deferredSources = emptySet(), publishedHosts = emptyMap()))
        assertTrue(text.startsWith(older.removeSuffix("}")))
        assertTrue(text.contains(""""fetchedSources":["OFFICIAL"],"deferredSources":["OFFICIAL"],"deferredItems":[{"packageName":"b","""))
        assertTrue(text.endsWith(""""publishedHost":{"OFFICIAL":{"versionName":"6.8.0","versionCode":6640}}}"""))
        assertFalse(older.contains("deferred"))
        assertFalse(older.contains("publishedHost"))
        assertEquals(snapshot, PluginIndexRepository.decodeCache(text))
        assertEquals(listOf("a"), snapshot.entriesOf(PluginIndexList.ITEMS).map { it.packageName })
        assertEquals(listOf("b", "c"), snapshot.entriesOf(PluginIndexList.DEFERRED).map { it.packageName })
    }

    @Test
    fun cachesWrittenBeforeKnowNoDeferredEntries() {
        val older = """{"fetchedAtMs":{"OFFICIAL":1763430000000},"languageTag":"en","items":[{"packageName":"a","title":"a"}],"fetchedSources":["OFFICIAL"]}"""
        val snapshot = PluginIndexRepository.decodeCache(older)
        assertEquals(listOf("a"), snapshot.entries.map { it.packageName })
        assertEquals(emptySet<PluginIndexSource>(), snapshot.deferredSources)
        assertEquals(emptyList<PluginIndexEntry>(), snapshot.deferredEntries)
        assertEquals(emptyMap<PluginIndexSource, PluginIndexPublishedHost>(), snapshot.publishedHosts)
        // Without their sources the deferred members are not trusted; entries of a source not listed and malformed ones are dropped.
        val orphan = """{"items":[],"deferredItems":[{"packageName":"b","title":"b"}],"publishedHost":{"OFFICIAL":{"versionCode":6640}}}"""
        assertEquals(emptyList<PluginIndexEntry>(), PluginIndexRepository.decodeCache(orphan).deferredEntries)
        assertEquals(emptyMap<PluginIndexSource, PluginIndexPublishedHost>(), PluginIndexRepository.decodeCache(orphan).publishedHosts)
        val mixed = PluginIndexRepository.decodeCache(
            """{"items":[{"packageName":"a"}],"deferredSources":["OFFICIAL","UNKNOWN"],"deferredItems":[42,{},""" +
                """{"packageName":"t","source":"THIRD_PARTY"},{"packageName":"b","source":"OFFICIAL"}],""" +
                """"publishedHost":{"OFFICIAL":{"versionName":"6.8.0","versionCode":6640},"THIRD_PARTY":{"versionCode":1}}}""",
        )
        assertEquals(listOf("a"), mixed.entries.map { it.packageName })
        assertEquals(setOf(PluginIndexSource.OFFICIAL), mixed.deferredSources)
        assertEquals(listOf("b"), mixed.deferredEntries.map { it.packageName })
        assertEquals(mapOf(PluginIndexSource.OFFICIAL to host6640), mixed.publishedHosts)
    }

    @Test
    fun aRefreshReplacesTheDeferredListsSourceBySourceAndNeverMergesThemIntoTheItems() {
        val official = PluginIndexSource.OFFICIAL
        val thirdParty = PluginIndexSource.THIRD_PARTY
        val cachedSnapshot = PluginIndexRepository.CacheSnapshot(
            entries = listOf(cached("a", 5), cached("t", 1, thirdParty)),
            fetchedSources = setOf(official, thirdParty),
            languageTag = "en",
            fetchedAtMs = emptyMap(),
            deferredEntries = listOf(cached("old", 3, requires = 6630L)),
            deferredSources = setOf(official),
            publishedHosts = mapOf(official to PluginIndexPublishedHost("6.7.9", 6630L)),
        )
        fun merge(cached: PluginIndexRepository.CacheSnapshot?, fresh: Map<PluginIndexSource, PluginIndexDocument>) =
            PluginIndexRepository.mergeFetched(cached, fresh, setOf(official, thirdParty), "en", emptyMap())

        val refreshed = merge(
            cachedSnapshot,
            mapOf(official to PluginIndexDocument(listOf(cached("a", 6)), listOf(cached("b", 14, requires = 6641L), cached("a", 7, requires = 6641L)), host6640)),
        )
        assertEquals(listOf("a" to 6L, "t" to 1L), refreshed.entries.map { it.packageName to it.releases.single().versionCode })
        assertEquals(listOf("b", "a"), refreshed.deferredEntries.map { it.packageName })
        assertEquals(setOf(official), refreshed.deferredSources)
        assertEquals(mapOf(official to host6640), refreshed.publishedHosts)

        // The third-party index has no deferred members: its source becomes known with none, the official ones stay.
        val withThirdParty = merge(refreshed, mapOf(thirdParty to PluginIndexDocument(listOf(cached("t", 2, thirdParty)))))
        assertEquals(listOf("t", "a"), withThirdParty.entries.map { it.packageName })
        assertEquals(listOf("b", "a"), withThirdParty.deferredEntries.map { it.packageName })
        assertEquals(setOf(official, thirdParty), withThirdParty.deferredSources)
        assertEquals(mapOf(official to host6640), withThirdParty.publishedHosts)

        // An official index generated without the members (an older generator) empties its deferred list and its host.
        val older = merge(withThirdParty, mapOf(official to PluginIndexDocument(listOf(cached("a", 6)))))
        assertEquals(emptyList<PluginIndexEntry>(), older.deferredEntries)
        assertEquals(emptyMap<PluginIndexSource, PluginIndexPublishedHost>(), older.publishedHosts)

        // A failed refresh (nothing fresh) of a cache written before keeps not knowing the deferred entries.
        val failed = merge(cachedSnapshot.copy(deferredEntries = emptyList(), deferredSources = emptySet(), publishedHosts = emptyMap()), emptyMap())
        assertEquals(emptySet<PluginIndexSource>(), failed.deferredSources)
        assertEquals(listOf("a", "t"), failed.entries.map { it.packageName })
        assertEquals(emptyList<PluginIndexEntry>(), merge(null, emptyMap()).deferredEntries)
    }
}
