package org.autojs.autojs.core.plugin.center

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * feedback-680 P1.1: the index falls back from raw.githubusercontent.com to the jsDelivr mirror, and a refresh that
 * fails everywhere names every host and keeps the cached snapshot.
 *
 * zh-CN: 索引从 raw.githubusercontent.com 回退到 jsDelivr 镜像; 全部失败的刷新列出每个域名并保留缓存快照.
 */
class PluginIndexMirrorSessionTest {

    private val official = GitHubFileLocation("SuperMonster003", "AutoJs6-Official-Plugins-Index", "main", "plugins.official.generated.json")
    private val matrix = GitHubFileLocation("SuperMonster003", "AutoJs6-Plugin-APK-Builder-Template", "master", "compat-matrix.json")

    private data class Entry(val source: String, val packageName: String)

    @Test fun candidatesAreBuiltFromTheRepositoryCoordinates() {
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/SuperMonster003/AutoJs6-Official-Plugins-Index/refs/heads/main/plugins.official.generated.json",
                "https://cdn.jsdelivr.net/gh/SuperMonster003/AutoJs6-Official-Plugins-Index@main/plugins.official.generated.json",
                "https://fastly.jsdelivr.net/gh/SuperMonster003/AutoJs6-Official-Plugins-Index@main/plugins.official.generated.json",
            ),
            official.candidateUrls,
        )
        assertEquals("https://cdn.jsdelivr.net/gh/SuperMonster003/AutoJs6-Plugin-APK-Builder-Template@master/compat-matrix.json", matrix.candidateUrls[1])
    }

    @Test fun primaryFailsAndTheFallbackSucceeds() {
        val fallbacks = mutableListOf<String>()
        val session = PluginIndexMirrorSession { failed, next -> fallbacks += "${failed.host}->${PluginIndexFetchAttempt.hostOf(next)}" }
        val requested = mutableListOf<String>()
        val result = session.fetch(official) { url ->
            requested += PluginIndexFetchAttempt.hostOf(url)
            if ("raw.githubusercontent.com" in url) throw UnknownHostException("Unable to resolve host \"raw.githubusercontent.com\"")
            "index from $url"
        }
        assertEquals(listOf("raw.githubusercontent.com", "cdn.jsdelivr.net"), requested)
        assertTrue(result.value.startsWith("index from https://cdn.jsdelivr.net/gh/"))
        assertTrue(result.usedFallback)
        assertEquals(listOf(PluginIndexFetchAttempt("raw.githubusercontent.com", NetworkFailureKind.DNS, "UnknownHostException")), result.failedAttempts)
        assertEquals(listOf("raw.githubusercontent.com->cdn.jsdelivr.net"), fallbacks)
    }

    @Test fun aBlockedPrimaryCostsItsTimeoutOncePerRefresh() {
        val session = PluginIndexMirrorSession()
        val requested = mutableListOf<String>()
        val fetch: (String) -> String = { url ->
            requested += PluginIndexFetchAttempt.hostOf(url)
            if ("raw.githubusercontent.com" in url) throw SocketTimeoutException("failed to connect after 10000ms")
            "ok"
        }
        session.fetch(official, fetch)
        val second = session.fetch(matrix, fetch)
        assertEquals(listOf("raw.githubusercontent.com", "cdn.jsdelivr.net", "cdn.jsdelivr.net"), requested)
        assertFalse(second.usedFallback)
        // A new refresh tries the primary first again. zh-CN: 新的刷新仍先试主源.
        assertEquals("raw.githubusercontent.com", PluginIndexFetchAttempt.hostOf(PluginIndexMirrorSession().orderedUrls(official).first()))
    }

    @Test fun httpAndContentFailuresDoNotDemoteTheHost() {
        val session = PluginIndexMirrorSession()
        val result = session.fetch(official) { url ->
            when {
                "raw.githubusercontent.com" in url -> throw PluginIndexHttpStatusException(404, url, "HTTP 404 for $url")
                "cdn.jsdelivr.net" in url -> throw JSONException("Value <html> of type java.lang.String cannot be converted to JSONObject")
                else -> "ok"
            }
        }
        assertEquals("ok", result.value)
        assertEquals(listOf("HTTP 404", "JSONException"), result.failedAttempts.map { it.reason })
        assertEquals(listOf(NetworkFailureKind.HTTP, NetworkFailureKind.CONTENT), result.failedAttempts.map { it.kind })
        assertEquals("raw.githubusercontent.com", PluginIndexFetchAttempt.hostOf(session.orderedUrls(matrix).first()))
    }

    @Test fun allHostsFailNamesEveryHostAndKeepsTheCache() {
        val cached = listOf(Entry("official", "org.autojs.plugin.ace"), Entry("thirdParty", "external.plugin"))
        val fresh = linkedMapOf<String, List<Entry>>()
        val session = PluginIndexMirrorSession()
        val result = runCatching {
            session.fetch<List<Entry>>(official) { url ->
                if ("fastly" in url) throw PluginIndexHttpStatusException(503, url, "HTTP 503 for $url")
                throw UnknownHostException(url)
            }
        }
        result.onSuccess { fresh["official"] = it.value }
        val error = result.exceptionOrNull() as? PluginIndexSourcesFailedException ?: return fail("every host failed, the fetch must throw")
        assertEquals(listOf("raw.githubusercontent.com", "cdn.jsdelivr.net", "fastly.jsdelivr.net"), error.attempts.map { it.host })
        assertEquals("UnknownHostException: raw.githubusercontent.com, cdn.jsdelivr.net; HTTP 503: fastly.jsdelivr.net", error.message)
        // Only a successful source replaces its snapshot, so the cached entries survive. zh-CN: 只有成功的源替换快照, 缓存条目保留.
        assertEquals(cached, PluginIndexCachePolicy.replaceSuccessfulSources(cached, fresh, Entry::source))
    }

    @Test fun failureKindsCoverTheCommonNetworkErrors() {
        assertEquals(NetworkFailureKind.DNS, NetworkFailureKind.of(UnknownHostException()))
        assertEquals(NetworkFailureKind.TIMEOUT, NetworkFailureKind.of(SocketTimeoutException()))
        assertEquals(NetworkFailureKind.TLS, NetworkFailureKind.of(javax.net.ssl.SSLHandshakeException("handshake")))
        assertEquals(NetworkFailureKind.CONNECTION, NetworkFailureKind.of(java.net.ConnectException()))
        assertEquals(NetworkFailureKind.CONNECTION, NetworkFailureKind.of(java.io.EOFException()))
        assertEquals(NetworkFailureKind.OTHER, NetworkFailureKind.of(IllegalStateException()))
        assertTrue(NetworkFailureKind.TIMEOUT.isHostWide)
        assertFalse(NetworkFailureKind.HTTP.isHostWide)
    }
}
