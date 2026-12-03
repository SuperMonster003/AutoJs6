package org.autojs.autojs.util

import org.autojs.autojs.core.pref.keys.GeneralKeys
import org.autojs.autojs.util.StringUtils.key
import org.autojs.autojs6.R

/** URL and route conversion shared by online documentation and the Offline Docs plugin. */
object DocsUtils {

    const val INDEX_URL_SUFFIX = "index.html"
    const val OFFLINE_DOCS_ORIGIN = "https://offline-docs.autojs6.local"
    const val ONLINE_DOCS_ORIGIN = "https://supermonster003.github.io/AutoJs6-Documentation"

    private const val LEGACY_LOCAL_DOCS_URL_BODY = "file:///android_asset/docs/"

    /**
     * The online origin followed by the former custom domain. Addresses saved with the custom domain
     * still map to pages, and the site redirects to it until it is removed from GitHub Pages.
     */
    private val ONLINE_DOCS_ORIGINS = listOf(
        ONLINE_DOCS_ORIGIN,
        "https://docs.autojs6.com",
        "http://docs.autojs6.com",
    )

    enum class Source {
        OFFLINE,
        ONLINE,
    }

    @JvmStatic
    val currentSource: Source
        get() = GeneralKeys.DOCUMENTATION_SOURCE.storedKey().let { preference ->
            if (preference == null || preference == key(R.string.key_documentation_source_local)) {
                Source.OFFLINE
            } else {
                Source.ONLINE
            }
        }

    @JvmStatic
    fun isOfflineSourceSelected() = currentSource == Source.OFFLINE

    @JvmStatic
    fun getUrl(suffix: String) = getUrl(currentSource, suffix)

    @JvmStatic
    fun getUrl(source: Source, suffix: String): String {
        val normalizedSuffix = suffix.trimStart('/')
        return when (source) {
            Source.OFFLINE -> "$OFFLINE_DOCS_ORIGIN/${normalizedSuffix.ifBlank { INDEX_URL_SUFFIX }}"
            Source.ONLINE -> "$ONLINE_DOCS_ORIGIN/${urlSuffixToHashRoute(normalizedSuffix)}"
        }
    }

    @JvmStatic
    fun getOfflineUrl(suffix: String) = getUrl(Source.OFFLINE, suffix)

    @JvmStatic
    fun getOnlineUrl(suffix: String) = getUrl(Source.ONLINE, suffix)

    @JvmStatic
    fun getUrlByCurrentSource(url: String?) = getUrl(extractUrlSuffix(url) ?: INDEX_URL_SUFFIX)

    @JvmStatic
    fun isDocumentationSourcePreferenceKey(changedKey: String?) =
        changedKey == GeneralKeys.DOCUMENTATION_SOURCE.name

    @JvmStatic
    fun extractUrlSuffix(url: String?): String? {
        val normalizedUrl = url?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return extractUrlSuffixByBase(normalizedUrl, OFFLINE_DOCS_ORIGIN)
            ?: extractUrlSuffixByBase(normalizedUrl, LEGACY_LOCAL_DOCS_URL_BODY)
            ?: ONLINE_DOCS_ORIGINS.firstNotNullOfOrNull { extractUrlSuffixByBase(normalizedUrl, it) }
    }

    @JvmStatic
    fun isOfflineDocsUrl(url: String?): Boolean {
        val normalizedUrl = url?.trim() ?: return false
        return normalizedUrl == OFFLINE_DOCS_ORIGIN || normalizedUrl.startsWith("$OFFLINE_DOCS_ORIGIN/")
    }

    private fun extractUrlSuffixByBase(url: String, baseUrl: String): String? {
        val normalizedBaseUrl = baseUrl.trimEnd('/')
        if (url == normalizedBaseUrl || url == "$normalizedBaseUrl/") {
            return INDEX_URL_SUFFIX
        }

        val suffix = when {
            url.startsWith("$normalizedBaseUrl/") -> url.removePrefix("$normalizedBaseUrl/")
            url.startsWith("$normalizedBaseUrl#") -> url.removePrefix(normalizedBaseUrl)
            else -> return null
        }
        return when {
            suffix.isBlank() -> INDEX_URL_SUFFIX
            suffix.startsWith("#/") -> hashRouteToUrlSuffix(suffix.removePrefix("#/"))
            suffix.startsWith("$INDEX_URL_SUFFIX#/") -> hashRouteToUrlSuffix(suffix.removePrefix("$INDEX_URL_SUFFIX#/"))
            else -> suffix
        }
    }

    private fun hashRouteToUrlSuffix(route: String): String {
        val normalizedRoute = route.trimStart('/')
        if (normalizedRoute.isBlank()) {
            return INDEX_URL_SUFFIX
        }

        val pageEnd = normalizedRoute.indexOfAny(charArrayOf('?', '#')).takeIf { it >= 0 }
            ?: normalizedRoute.length
        val page = normalizedRoute.take(pageEnd).takeIf { it.isNotBlank() && it != "index" }
            ?: INDEX_URL_SUFFIX
        val tail = normalizedRoute.substring(pageEnd)
        val pageWithExtension = when {
            page.endsWith(".html", ignoreCase = true) -> page
            else -> "$page.html"
        }
        return pageWithExtension + tail
    }

    /**
     * The online site is a Docsify app that only serves `index.html`, so a page such as
     * `app.html?x=1` opens as the hash route `#/app?x=1`. Anchors of the offline pages do not
     * match the heading ids Docsify generates, so they are dropped and the page opens at its top.
     */
    private fun urlSuffixToHashRoute(suffix: String): String {
        if (suffix.startsWith("#/")) {
            return suffix
        }
        val pageEnd = suffix.indexOfAny(charArrayOf('?', '#')).takeIf { it >= 0 } ?: suffix.length
        val page = suffix.take(pageEnd).removeSuffix(".html").removeSuffix(".HTML")
        val query = suffix.substring(pageEnd).substringBefore('#')
        val route = page.takeIf { it.isNotBlank() && !it.equals("index", ignoreCase = true) }.orEmpty()
        return "#/$route$query"
    }
}
