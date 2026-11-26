package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.optArray
import org.autojs.autojs.core.pref.optBoolean
import org.autojs.autojs.core.pref.optLong
import org.autojs.autojs.core.pref.optObject
import org.autojs.autojs.core.pref.optString
import org.autojs.autojs.core.pref.putOrRemove
import org.autojs.autojs.network.GitHubTokenStore
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException

@Suppress("SameParameterValue")
data class PluginIndexFetchIssue(
    val source: PluginIndexSource,
    val message: String,
    /** Every failed request of the source, host by host (empty for a failure outside the requests). zh-CN: 该源每个失败的请求, 按域名列出 (请求之外的失败为空). */
    val attempts: List<PluginIndexFetchAttempt> = emptyList(),
)

class PluginIndexRepository {

    companion object {
        private const val TAG = "PluginIndexRepository"
        // The JSON file store `JsonFileStores.PLUGIN_INDEX`, plain values of `SettingsJson` (settings P5.1 / P5.3, encodeCache / decodeCache).
        private const val CACHE_FILE_NAME = "autojs6_plugin_index_v12.json"

        // Caches of earlier formats (v12 keeps every APK asset of a release, docs/feedback-680/ROADMAP.md P31.1): never read,
        // deleted when the current cache is created and by [clearCache].
        // zh-CN: 旧格式的缓存 (v12 保留每个版本的全部 APK 资产, docs/feedback-680/ROADMAP.md P31.1): 不再读取, 新建当前缓存时以及 [clearCache] 时删除.
        private val LEGACY_CACHE_FILE_NAMES = listOf("autojs6_plugin_index_v11.json", "autojs6_plugin_index_v10.json")

        private const val OFFICIAL_OWNER = "SuperMonster003"
        private const val OFFICIAL_INDEX_REPO = "AutoJs6-Official-Plugins-Index"
        private const val OFFICIAL_INDEX_BRANCH = "main"
        private const val OFFICIAL_GENERATED_INDEX_PATH = "plugins.official.generated.json"
        private const val APK_BUILDER_REPO = "AutoJs6-Plugin-APK-Builder-Template"
        private const val APK_BUILDER_MATRIX_BRANCH = "master"
        private const val APK_BUILDER_MATRIX_PATH = "compat-matrix.json"
        private const val THIRD_PARTY_OWNER = "SuperMonster003"
        private const val THIRD_PARTY_REPO = "Auto.js-SDK-Plugins-Garage"
        private const val THIRD_PARTY_BRANCH = "main"
        private const val THIRD_PARTY_GENERATED_INDEX_PATH = "plugins.generated.json"

        private const val OFFICIAL_ABI_GAP_RETRY_INTERVAL_MS = 60_000L
        private const val AUTHENTICATED_OFFICIAL_ABI_GAP_RETRY_INTERVAL_MS = 15_000L
        private const val FORCE_REFRESH_MIN_INTERVAL_MS = 15_000L
        private const val AUTHENTICATED_FORCE_REFRESH_MIN_INTERVAL_MS = 3_000L

        @Volatile
        private var apiRateLimitCooldownUntilMs: Long = 0L

        @Volatile
        private var apiRateLimitCooldownKey: String? = null

        @Volatile
        private var lastNetworkFetchAttemptMs: Long = 0L

        @Volatile
        private var lastNetworkFetchAttemptKey: String? = null

        @Volatile
        private var validatedGitHubApiAuthKey: String? = null

        // Bumped by [clearCache]: memory snapshots of an older generation are not used, and an online refresh that
        // started before the cleanup does not write its result back.
        // zh-CN: 由 [clearCache] 递增: 不再使用旧代的内存快照, 清理前开始的在线刷新也不把结果写回.
        @Volatile
        private var cacheGeneration: Long = 0L

        /**
         * The cache files: the persistent file in filesDir with the siblings of its `AtomicFile` (`.new` / `.bak`) and
         * the legacy copy in cacheDir, which [resolveCacheFile] would migrate back, followed by the same files of the
         * earlier cache formats ([legacyCacheFiles]). The first one is the current persistent file.
         * zh-CN: 缓存文件: filesDir 中的持久文件及其 `AtomicFile` 的同名文件 (`.new` / `.bak`), 以及 cacheDir 中的旧版副本
         * ([resolveCacheFile] 会把它迁移回来), 其后是旧缓存格式的同样几个文件 ([legacyCacheFiles]). 第一个是当前的持久文件.
         */
        internal fun cacheFiles(context: Context): List<File> = cacheFilesOf(context, CACHE_FILE_NAME) + legacyCacheFiles(context)

        /** The files of the earlier cache formats. zh-CN: 旧缓存格式的文件. */
        internal fun legacyCacheFiles(context: Context): List<File> = LEGACY_CACHE_FILE_NAMES.flatMap { cacheFilesOf(context, it) }

        private fun cacheFilesOf(context: Context, fileName: String): List<File> {
            val persistentFile = File(File(context.filesDir, "plugin_center"), fileName)
            return listOf(
                persistentFile,
                File("${persistentFile.path}.new"),
                File("${persistentFile.path}.bak"),
                File(context.cacheDir, fileName),
            )
        }

        /**
         * Clears the index cache of every instance (developer options > clear plugin center cache): the memory
         * snapshots are dropped and [cacheFiles] deleted. Returns the freed bytes.
         * zh-CN: 清理所有实例的索引缓存 (开发者选项 > 清理插件中心缓存): 丢弃内存快照并删除 [cacheFiles]. 返回释放的字节数.
         */
        @Synchronized
        internal fun clearCache(context: Context): Long {
            cacheGeneration++
            return cacheFiles(context).sumOf { file ->
                val length = file.length()
                if (file.isFile && file.delete()) length else 0L
            }
        }

        private fun githubAuthKeyOf(token: String?): String = token?.let { "${it.length}:${it.hashCode()}" } ?: "anonymous"

        private fun normalizeLanguageTag(tag: String?): String? {
            return tag
                ?.trim()
                ?.replace('_', '-')
                ?.lowercase()
                ?.takeIf { it.isNotBlank() }
        }

        /**
         * Writes the local cache as plain values of `SettingsJson` (settings P5.3), with the members and the member order
         * the cache has always had: a member whose value is null is left out (org.json's `put` with null), except
         * `languageTag` and `supportedAbis`, which are JSON nulls.
         *
         * zh-CN: 以 `SettingsJson` 普通值写出本地缓存 (设置 P5.3), 成员及其顺序与缓存一直以来的写法相同: 值为 null 的成员省略
         * (即 org.json 的 `put` 传入 null), 只有 `languageTag` 与 `supportedAbis` 写为 JSON null.
         */
        internal fun encodeCache(snapshot: CacheSnapshot): String = SettingsJson.stringify(
            linkedMapOf<String, Any?>(
                "fetchedAtMs" to snapshot.fetchedAtMs.mapKeys { (source, _) -> source.name },
                "languageTag" to snapshot.languageTag,
                "items" to snapshot.entries.map { cacheItem(it) },
                "fetchedSources" to snapshot.fetchedSources.map { it.name }.sorted(),
            ).apply {
                // The deferred lists (plugin-center P23.1) follow, once a source has been fetched by a host that reads them; a
                // cache without them reads as one that does not know the deferred entries of any source yet.
                // zh-CN: 暂缓列表 (plugin-center P23.1) 写在其后, 前提是某个来源已由能读取它的宿主获取过; 没有这些成员的缓存视为尚不知道任何来源的暂缓条目.
                if (snapshot.deferredSources.isNotEmpty()) {
                    put("deferredSources", snapshot.deferredSources.map { it.name }.sorted())
                    put("deferredItems", snapshot.deferredEntries.map { cacheItem(it) })
                    put("publishedHost", snapshot.publishedHosts.entries.sortedBy { it.key.name }.associateTo(linkedMapOf()) { (source, host) ->
                        source.name to LinkedHashMap<String, Any?>().apply {
                            putOrRemove("versionName", host.versionName)
                            put("versionCode", host.versionCode)
                        }
                    })
                }
            },
        )

        /**
         * Reads a local cache ([encodeCache]) into the entries that the index parser read from it before P5.3, which had
         * no language for the cache (the cache keeps the texts of the language it was fetched in) and no release assets
         * to look at (the cache keeps the selected APK of each release). A malformed cache throws
         * [IllegalArgumentException] like a malformed index does; [uri] turns the icon addresses into [Uri]s.
         *
         * zh-CN: 把本地缓存 ([encodeCache]) 读为 P5.3 之前索引解析器从中读出的条目: 解析缓存时不带语言 (缓存保存的是获取时那种语言的
         * 文本), 也没有发行版资源可看 (缓存保存的是每个发行版选定的 APK). 缓存格式错误时与索引格式错误一样抛
         * [IllegalArgumentException]; [uri] 把图标地址转为 [Uri].
         */
        internal fun decodeCache(text: String, uri: (String) -> Uri? = { it.toUri() }): CacheSnapshot {
            val root = SettingsJson.parseMap(text)
            val items = root.optArray("items")
                ?: throw IllegalArgumentException("Plugin index cache must contain an items array")
            // A malformed cache must not masquerade as an authoritative empty source.
            val objects = items.mapIndexed { i, item ->
                val obj = cacheObject(item) ?: throw IllegalArgumentException("Plugin index cache item $i is not an object")
                obj.also { require(it.optString("packageName").isNotBlank()) { "Plugin index cache item $i has no package name" } }
            }
            val entries = objects.map { cachedEntry(it, uri) }
            val fetchedSources = root.optArray("fetchedSources")
                ?.mapNotNullTo(linkedSetOf<PluginIndexSource>()) { name -> PluginIndexSource.entries.firstOrNull { it.name == name } }
                ?.takeIf { it.isNotEmpty() }
                ?: entries.mapTo(linkedSetOf()) { it.source }
            // The deferred lists are not authoritative for the list of Plugin Center: an entry that cannot be read is skipped
            // instead of failing the whole cache (plugin-center P23.1).
            // zh-CN: 暂缓列表不影响插件中心列表的可信度: 无法读取的条目被跳过, 而不使整个缓存失效 (plugin-center P23.1).
            val deferredSources = root.optArray("deferredSources")
                ?.mapNotNullTo(linkedSetOf<PluginIndexSource>()) { name -> PluginIndexSource.entries.firstOrNull { it.name == name } }
                .orEmpty()
            val deferredEntries = if (deferredSources.isEmpty()) emptyList() else root.optArray("deferredItems").orEmpty()
                .mapNotNull { item -> cacheObject(item)?.takeIf { it.optString("packageName").isNotBlank() } }
                .map { cachedEntry(it, uri) }
                .filter { it.source in deferredSources }
            val publishedHosts = if (deferredSources.isEmpty()) emptyMap() else root.optObject("publishedHost")?.let { hosts ->
                deferredSources.mapNotNull { source -> PluginIndexPublishedHost.parse(hosts[source.name])?.let { source to it } }.toMap()
            }.orEmpty()
            return CacheSnapshot(
                entries = entries,
                fetchedSources = fetchedSources,
                languageTag = root.optString("languageTag")
                    .takeIf { it.isNotBlank() && !it.equals("null", true) }
                    ?.let { normalizeLanguageTag(it) },
                fetchedAtMs = root.optObject("fetchedAtMs")?.let { times ->
                    PluginIndexSource.entries.mapNotNull { source ->
                        times.optLong(source.name, 0L).takeIf { it > 0 }?.let { source to it }
                    }.toMap()
                }.orEmpty(),
                deferredEntries = deferredEntries,
                deferredSources = deferredSources,
                publishedHosts = publishedHosts,
            )
        }

        private fun cacheItem(entry: PluginIndexEntry): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
            put("packageName", entry.packageName)
            putOrRemove("iconUrl", entry.iconUrl?.toString())
            putOrRemove("nightIconUrl", entry.nightIconUrl?.toString())
            put("forceIgnoreLocalIcon", entry.forceIgnoreLocalIcon)
            putOrRemove("iconBackgroundColor", entry.iconBackgroundColor)
            putOrRemove("nightIconBackgroundColor", entry.nightIconBackgroundColor)
            put("title", entry.title)
            putOrRemove("description", entry.description)
            putOrRemove("instructionHardCoded", entry.instructionHardCoded)
            putOrRemove("instructionMarkdownUrl", entry.instructionMarkdownUrl)
            putOrRemove("author", entry.author)
            put("collaborators", ArrayList(entry.collaborators))
            putOrRemove("repository", entry.repository?.let { linkedMapOf("owner" to it.owner, "name" to it.name) })
            putOrRemove("engine", entry.engine)
            putOrRemove("variant", entry.variant)
            putOrRemove("engineId", entry.engineId)
            put("featured", entry.isFeatured)
            put("supportedAbis", entry.supportedAbis?.let { ArrayList(it) })
            put("tags", ArrayList(entry.tags))
            putOrRemove("requiresHostVersion", entry.requiresHostVersion)
            putOrRemove("nativePageAlignment", entry.nativePageAlignment)
            putOrRemove("nativePageAlignmentSource", entry.nativePageAlignmentSource)
            put("source", entry.source.name)
            put("releases", entry.releases.map { cacheRelease(it) })
        }

        private fun cacheRelease(release: PluginIndexRelease): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
            put("versionName", release.versionName)
            put("versionCode", release.versionCode)
            putOrRemove("versionDate", release.versionDate)
            putOrRemove("apkUrl", release.apkUrl)
            putOrRemove("apkSha256", release.apkSha256)
            putOrRemove("apkSizeBytes", release.apkSizeBytes)
            if (release.apkSignerSha256.isNotEmpty()) put("apkSignerSha256", ArrayList(release.apkSignerSha256))
            // Every APK asset (P31.1), with the members of an index asset, so that [releaseAssetOf] reads both alike.
            // zh-CN: 全部 APK 资产 (P31.1), 成员与索引中的资产相同, 使 [releaseAssetOf] 以同样的方式读取两者.
            if (release.assets.isNotEmpty()) put("assets", release.assets.map { cacheAsset(it) })
            putOrRemove("changelogUrl", release.changelogUrl)
            putOrRemove("changelogText", release.changelogText)
            put("compatibilityMatrixMatched", release.compatibilityMatrixMatched)
            putOrRemove("nativePageAlignment", release.nativePageAlignment)
            putOrRemove("nativePageAlignmentSource", release.nativePageAlignmentSource)
        }

        /**
         * The cache after an online refresh: only successful responses ([fresh]) replace a source, in both lists. Removed
         * entries are not appended back from [cached]; failed or disabled sources keep their snapshot. A fresh index
         * without `publishedHost` drops the cached one; its source counts as one whose deferred entries are known
         * (plugin-center P23.1). The deferred entries never join [CacheSnapshot.entries].
         * zh-CN: 在线刷新后的缓存: 两个列表都只由成功的响应 ([fresh]) 替换对应来源. 已移除的条目不会从 [cached] 补回; 失败或未启用的来源保留其快照.
         * 新获取的索引没有 `publishedHost` 时丢弃缓存中的值; 其来源视为已知暂缓条目的来源 (plugin-center P23.1). 暂缓条目从不并入 [CacheSnapshot.entries].
         */
        internal fun mergeFetched(
            cached: CacheSnapshot?,
            fresh: Map<PluginIndexSource, PluginIndexDocument>,
            fetchedSources: Set<PluginIndexSource>,
            languageTag: String?,
            fetchedAtMs: Map<PluginIndexSource, Long>,
        ): CacheSnapshot {
            fun merge(list: List<PluginIndexEntry>?, of: (PluginIndexDocument) -> List<PluginIndexEntry>) =
                PluginIndexCachePolicy.replaceSuccessfulSources(list.orEmpty(), fresh.mapValues { (_, document) -> of(document) }, PluginIndexEntry::source)
                    .distinctBy { "${it.source}:${it.packageName}" }
            return CacheSnapshot(
                entries = merge(cached?.entries) { it.items },
                fetchedSources = fetchedSources,
                languageTag = languageTag,
                fetchedAtMs = fetchedAtMs,
                deferredEntries = merge(cached?.deferredEntries) { it.deferred },
                deferredSources = cached?.deferredSources.orEmpty() + fresh.keys,
                publishedHosts = (cached?.publishedHosts.orEmpty() - fresh.keys) +
                        fresh.mapNotNull { (source, document) -> document.publishedHost?.let { source to it } },
            )
        }

        private fun cacheAsset(asset: PluginIndexReleaseAsset): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
            put("name", asset.name)
            put("downloadUrl", asset.url)
            putOrRemove("size", asset.sizeBytes)
            putOrRemove("sha256", asset.sha256)
            if (asset.signerSha256.isNotEmpty()) put("signerSha256", ArrayList(asset.signerSha256))
        }

        /**
         * A release asset of the index (an org.json object) or of the cache (a plain map), read through [member]: only APKs
         * with a name and an address count; the SHA-256 comes from the GitHub `digest` ("sha256:..."), else `sha256` or
         * `apkSha256`.
         * zh-CN: 索引 (org.json 对象) 或缓存 (普通映射) 中的发行版资产, 经 [member] 读取: 只认有名称与地址的 APK; SHA-256 取自 GitHub 的
         * `digest` ("sha256:..."), 否则取 `sha256` 或 `apkSha256`.
         */
        internal fun releaseAssetOf(member: (String) -> Any?): PluginIndexReleaseAsset? {
            fun text(key: String): String? = (member(key) as? String)?.takeIf { it.isNotBlank() }
            val name = text("name")?.takeIf { it.endsWith(".apk", ignoreCase = true) } ?: return null
            val url = text("browser_download_url") ?: text("downloadUrl") ?: text("apkUrl") ?: return null
            val size = when (val value = member("size")) {
                is Number -> value.toLong()
                is String -> value.trim().toLongOrNull()
                else -> null
            }?.takeIf { it > 0 }
            val sha256 = text("digest")?.substringAfter("sha256:", missingDelimiterValue = "")
                ?: text("sha256")
                ?: text("apkSha256")
            return PluginIndexReleaseAsset(
                name = name,
                url = url,
                sizeBytes = size,
                sha256 = sha256?.ifBlank { null },
                signerSha256 = signerSha256List(member("signerSha256")),
            )
        }

        // Each member is read as `parseIndexEntries` reads it with no language: the same defaults, trimming and checks.
        private fun cachedEntry(item: Map<String, Any?>, uri: (String) -> Uri?): PluginIndexEntry {
            val packageName = item.optString("packageName")
            val releases = item.optArray("releases").orEmpty().mapNotNull { release -> cacheObject(release)?.let { cachedRelease(it) } }
            val nativePageAlignment = PluginNativeAlignmentPolicy.parse(item["nativePageAlignment"])
            val nativePageAlignmentSource = item.optString("nativePageAlignmentSource").takeIf { it in setOf("measured", "declared") }
            // Unknown ABIs are unrestricted only after a measured absence of native code in the latest release (or in the
            // entry when it has no release), like the index parser decides it; the cache has no release assets.
            val latestRelease = releases.maxByOrNull { it.versionCode }
            val hasNoNativeCode = if (latestRelease != null) {
                latestRelease.nativePageAlignment == 0L && latestRelease.nativePageAlignmentSource == "measured"
            } else {
                nativePageAlignment == 0L && nativePageAlignmentSource == "measured"
            }
            return PluginIndexEntry(
                packageName = packageName,
                iconUrl = item.optString("iconUrl").takeIf { it.isNotBlank() }?.let(uri),
                nightIconUrl = item.optString("nightIconUrl").takeIf { it.isNotBlank() }?.let(uri),
                forceIgnoreLocalIcon = item.optBoolean("forceIgnoreLocalIcon", false),
                iconBackgroundColor = PluginIconBackgroundPolicy.normalized(item.optString("iconBackgroundColor")),
                nightIconBackgroundColor = PluginIconBackgroundPolicy.normalized(item.optString("nightIconBackgroundColor")),
                title = item.optString("title").takeIf { it.isNotBlank() } ?: packageName,
                description = cachedText(item, "description"),
                instructionHardCoded = cachedText(item, "instructionHardCoded"),
                instructionMarkdownUrl = cachedText(item, "instructionMarkdownUrl"),
                author = cachedName(item, "author"),
                collaborators = cachedStrings(item.optArray("collaborators")),
                repository = PluginGitHubRepository.parse(item["repository"]),
                engine = cachedName(item, "engine"),
                variant = cachedName(item, "variant"),
                engineId = cachedName(item, "engineId"),
                isFeatured = item.optBoolean("featured", true),
                releases = releases,
                supportedAbis = item["supportedAbis"]?.let { PluginAbiUtils.resolveSupportedAbisFromValue(it) }
                    ?: emptyList<String>().takeIf { hasNoNativeCode },
                tags = cachedStrings(item.optArray("tags")),
                requiresHostVersion = item.optLong("requiresHostVersion", -1L).takeIf { it > 0 },
                nativePageAlignment = nativePageAlignment,
                nativePageAlignmentSource = nativePageAlignmentSource,
                source = item.optString("source").let { name -> PluginIndexSource.entries.firstOrNull { it.name == name } }
                    ?: PluginIndexSource.OFFICIAL,
            )
        }

        private fun cachedRelease(release: Map<String, Any?>) = PluginIndexRelease(
            versionName = release.optString("versionName", "0.0.0"),
            versionCode = release.optLong("versionCode", 0L),
            versionDate = release.optString("versionDate").takeIf { it.isNotBlank() },
            apkUrl = release.optString("apkUrl").takeIf { it.isNotBlank() },
            apkSha256 = release.optString("apkSha256").takeIf { it.isNotBlank() },
            apkSizeBytes = release.optLong("apkSizeBytes", -1L).takeIf { it > 0 },
            apkSignerSha256 = signerSha256List(release["apkSignerSha256"]),
            assets = release.optArray("assets").orEmpty().mapNotNull { asset -> cacheObject(asset)?.let { obj -> releaseAssetOf { obj[it] } } },
            changelogUrl = release.optString("changelogUrl").takeIf { it.isNotBlank() },
            changelogText = release.optString("changelogText").takeIf { it.isNotBlank() },
            compatibilityMatrixMatched = release.optBoolean("compatibilityMatrixMatched", false),
            nativePageAlignment = PluginNativeAlignmentPolicy.parse(release["nativePageAlignment"]),
            nativePageAlignmentSource = release.optString("nativePageAlignmentSource").takeIf { it in setOf("measured", "declared") },
        )

        @Suppress("UNCHECKED_CAST")
        private fun cacheObject(value: Any?): Map<String, Any?>? = value as? Map<String, Any?>

        private val SIGNER_SHA256 = Regex("[0-9a-f]{64}")

        /**
         * The signer certificates of a release asset (`signerSha256`, plugin-center T11) or of a cached release
         * (`apkSignerSha256`): a JSON array (org.json or plain list) or a single string; anything that is not a SHA-256 is dropped.
         * zh-CN: 发布资产 (`signerSha256`, plugin-center T11) 或缓存发布 (`apkSignerSha256`) 的签名证书: JSON 数组 (org.json 或普通列表) 或单个字符串;
         * 不是 SHA-256 的值被丢弃.
         */
        internal fun signerSha256List(value: Any?): List<String> {
            val raw: List<Any?> = when (value) {
                is JSONArray -> List(value.length()) { value.opt(it) }
                is List<*> -> value
                is String -> listOf(value)
                else -> emptyList()
            }
            return raw.mapNotNull { (it as? String)?.trim()?.lowercase()?.takeIf { hex -> SIGNER_SHA256.matches(hex) } }.distinct()
        }

        // A localized text of the parser (`asJsonStringOrNull`): trimmed, and neither blank nor the text "null".
        private fun cachedText(item: Map<String, Any?>, key: String): String? =
            item.optString(key).trim().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

        private fun cachedName(item: Map<String, Any?>, key: String): String? =
            item.optString(key).takeIf { it.isNotBlank() && !it.equals("null", true) }

        // Android's `JSONArray.optString`: a JSON null is the text "null", another value its JSON text; blanks are dropped.
        private fun cachedStrings(array: List<Any?>?): List<String> =
            array.orEmpty().map { it as? String ?: SettingsJson.stringify(it) }.filter { it.isNotBlank() }
    }

    // Entries, source membership, locale and freshness always travel together; [MemorySnapshot.generation] is the
    // [cacheGeneration] it was read or written in.
    @Volatile
    private var memorySnapshot: MemorySnapshot? = null

    private class MemorySnapshot(val generation: Long, val snapshot: CacheSnapshot)

    private fun cachedSnapshot(cacheFile: File, generation: Long): CacheSnapshot? =
        memorySnapshot?.takeIf { it.generation == generation }?.snapshot
            ?: readCacheSafely(cacheFile)?.also { memorySnapshot = MemorySnapshot(generation, it) }

    /**
     * The cached entries of [list] from [enabledSources]; [PluginIndexList.ITEMS] (the default) for Plugin Center and
     * everything that installs or updates, [PluginIndexList.DEFERRED] only for the "Deferred plugins" page (P23.1).
     * zh-CN: [enabledSources] 中 [list] 的缓存条目; [PluginIndexList.ITEMS] (默认) 供插件中心及所有安装或更新使用,
     * [PluginIndexList.DEFERRED] 只供 "暂缓的插件" 页面使用 (P23.1).
     */
    suspend fun getCachedIndex(
        context: Context,
        enabledSources: Set<PluginIndexSource>,
        list: PluginIndexList = PluginIndexList.ITEMS,
    ): List<PluginIndexEntry> = withAbiChoices(getCachedIndexAutomatic(context, enabledSources, list))

    // [getCachedIndex] with the automatic pick of the cache. zh-CN: 带缓存中自动挑选结果的 [getCachedIndex].
    private suspend fun getCachedIndexAutomatic(
        context: Context,
        enabledSources: Set<PluginIndexSource>,
        list: PluginIndexList,
    ): List<PluginIndexEntry> = withContext(Dispatchers.IO) {
        if (enabledSources.isEmpty()) {
            return@withContext emptyList()
        }
        val currentLanguageTag = normalizeLanguageTag(Language.getPrefLanguage().getLocalCompatibleLanguageTag()) ?: "en"
        val generation = cacheGeneration
        val cacheFile = resolveCacheFile(context)
        val cacheSnapshot = cachedSnapshot(cacheFile, generation) ?: return@withContext emptyList()
        if (!isSameLanguageTag(cacheSnapshot.languageTag, currentLanguageTag)) {
            Log.i(TAG, "Plugin index cache language changed: ${cacheSnapshot.languageTag} -> $currentLanguageTag, skip cached index.")
            return@withContext emptyList()
        }
        return@withContext filterBySource(cacheSnapshot.entriesOf(list), enabledSources)
    }

    /**
     * What the cache knows about the deferred entries of [source] (plugin-center P23.1): their number (hidden plugins left
     * out by the caller) and the `publishedHost` of the index; null while the cache does not know them (nothing cached, or
     * cached by a host that did not read `deferredItems`). The language of the cache does not matter here.
     * zh-CN: 缓存所知的 [source] 的暂缓条目 (plugin-center P23.1): 条目 (隐藏的插件由调用方排除) 与索引的 `publishedHost`; 缓存尚不知道时为 null
     * (没有缓存, 或由不读取 `deferredItems` 的宿主写入). 这里与缓存的语言无关.
     */
    suspend fun getCachedDeferred(context: Context, source: PluginIndexSource): CachedDeferred? = withContext(Dispatchers.IO) {
        val snapshot = cachedSnapshot(resolveCacheFile(context), cacheGeneration) ?: return@withContext null
        if (source !in snapshot.deferredSources) return@withContext null
        CachedDeferred(
            entries = withAbiChoicesNow(snapshot.deferredEntries.filter { it.source == source }),
            publishedHost = snapshot.publishedHosts[source],
        )
    }

    /** See [getCachedDeferred]. zh-CN: 见 [getCachedDeferred]. */
    data class CachedDeferred(val entries: List<PluginIndexEntry>, val publishedHost: PluginIndexPublishedHost?)

    /**
     * The cached index entry of [packageName], for pages opened with only a package name (the about page and the release
     * history of a plugin, plugin-center T56): the entry of [source] when the cache has the package in both indexes,
     * otherwise the official one, otherwise the one the cache has. Unlike [getCachedIndex] it neither filters by the
     * enabled sources (an index fetched before its source was turned off still names the developers and the repository
     * of an installed plugin) nor skips a cache fetched in another language, since the members these pages use
     * (repository, author, collaborators, release addresses) do not depend on it; the texts of such an entry are in the
     * language of the cache. Null when the cache does not have the package. A package that only the deferred entries list
     * (installed although its release needs a newer AutoJs6, plugin-center P23.1) is looked up there.
     *
     * zh-CN: [packageName] 的缓存索引条目, 供只带包名打开的页面使用 (插件的关于页与发行历史, plugin-center T56): 缓存中两个索引都有该包时取 [source]
     * 的条目, 否则取官方的, 再否则取缓存中有的那一个. 与 [getCachedIndex] 不同, 既不按启用的来源过滤 (来源关闭前取得的索引仍能给出已装插件的开发者与仓库),
     * 缓存的语言与当前语言不同时也不跳过, 因为这些页面用到的成员 (仓库, 开发者, 合作者, 发行地址) 与语言无关; 这种条目的文本是缓存的语言. 缓存中没有该包时为 null.
     * 只有暂缓条目列出的包 (发行需要更新的 AutoJs6 却已安装, plugin-center P23.1) 从暂缓条目中查找.
     */
    suspend fun getCachedEntry(
        context: Context,
        packageName: String,
        source: PluginIndexSource? = null,
    ): PluginIndexEntry? = withContext(Dispatchers.IO) {
        val snapshot = cachedSnapshot(resolveCacheFile(context), cacheGeneration) ?: return@withContext null
        val candidates = snapshot.entries.filter { it.packageName == packageName }
            .ifEmpty { snapshot.deferredEntries.filter { it.packageName == packageName } }
        (candidates.firstOrNull { it.source == source }
            ?: candidates.firstOrNull { it.source == PluginIndexSource.OFFICIAL }
            ?: candidates.firstOrNull())
            ?.let { withAbiChoicesNow(listOf(it)).first() }
    }

    /**
     * The entries of [list] from [enabledSources], fetched online unless the cache is fresh; every fetch refreshes both
     * lists of the sources it reaches. For [PluginIndexList.DEFERRED] a source whose deferred entries the cache does not
     * know yet (cached by a host that did not read them) counts as missing (plugin-center P23.1).
     * zh-CN: [enabledSources] 中 [list] 的条目, 缓存不新鲜时在线获取; 每次获取都会刷新所到达来源的两个列表. 对 [PluginIndexList.DEFERRED] 而言,
     * 缓存尚不知道其暂缓条目的来源 (由不读取它的宿主写入) 视为缺失 (plugin-center P23.1).
     */
    suspend fun fetchOnlineIndex(
        context: Context,
        forceRefresh: Boolean,
        enabledSources: Set<PluginIndexSource>,
        onIssue: ((PluginIndexFetchIssue) -> Unit)? = null,
        list: PluginIndexList = PluginIndexList.ITEMS,
    ): List<PluginIndexEntry> = withAbiChoices(fetchOnlineIndexAutomatic(context, forceRefresh, enabledSources, onIssue, list))

    // [fetchOnlineIndex] with the automatic pick of the index. zh-CN: 带索引中自动挑选结果的 [fetchOnlineIndex].
    private suspend fun fetchOnlineIndexAutomatic(
        context: Context,
        forceRefresh: Boolean,
        enabledSources: Set<PluginIndexSource>,
        onIssue: ((PluginIndexFetchIssue) -> Unit)?,
        list: PluginIndexList,
    ): List<PluginIndexEntry> = withContext(Dispatchers.IO) {
        val currentLanguageTag = normalizeLanguageTag(Language.getPrefLanguage().getLocalCompatibleLanguageTag()) ?: "en"
        val generation = cacheGeneration
        val cacheFile = resolveCacheFile(context)
        val cacheSnapshot = cachedSnapshot(cacheFile, generation)
        val cachedAll = cacheSnapshot?.entries
        val cachedList = cacheSnapshot?.entriesOf(list)
        val cachedDeferredSources = cacheSnapshot?.deferredSources.orEmpty()
        val cachedFetchedSources = cacheSnapshot?.fetchedSources.orEmpty()
        val cachedLanguageTag = cacheSnapshot?.languageTag
        val cachedFetchedAtMs = cacheSnapshot?.fetchedAtMs.orEmpty()
        val hasLanguageMismatch = cachedAll != null && !isSameLanguageTag(cachedLanguageTag, currentLanguageTag)
        val now = System.currentTimeMillis()
        val githubAuthKey = githubAuthKeyOf(GitHubTokenStore.getToken(context))
        val hasValidatedGitHubToken = githubAuthKey != "anonymous" && validatedGitHubApiAuthKey == githubAuthKey
        val officialAbiGapRetryIntervalMs = if (hasValidatedGitHubToken) {
            AUTHENTICATED_OFFICIAL_ABI_GAP_RETRY_INTERVAL_MS
        } else {
            OFFICIAL_ABI_GAP_RETRY_INTERVAL_MS
        }
        val forceRefreshMinIntervalMs = if (hasValidatedGitHubToken) {
            AUTHENTICATED_FORCE_REFRESH_MIN_INTERVAL_MS
        } else {
            FORCE_REFRESH_MIN_INTERVAL_MS
        }

        if (lastNetworkFetchAttemptKey != githubAuthKey) {
            lastNetworkFetchAttemptKey = githubAuthKey
            lastNetworkFetchAttemptMs = 0L
        }

        if (!forceRefresh) {
            cachedAll?.let {
                val missingSources = (enabledSources - cachedFetchedSources).let { missing ->
                    if (list == PluginIndexList.DEFERRED) missing + (enabledSources - cachedDeferredSources) else missing
                }
                val hasOfficialAbiGaps = hasOfficialAbiGaps(it, enabledSources)
                val sourcesFresh = enabledSources.all { source -> PluginIndexCachePolicy.isFresh(cachedFetchedAtMs[source], now) }
                if (missingSources.isEmpty() && !hasOfficialAbiGaps && !hasLanguageMismatch && sourcesFresh) {
                    return@withContext filterBySource(cachedList.orEmpty(), enabledSources)
                }
                if (missingSources.isEmpty() && !hasLanguageMismatch &&
                    PluginIndexCachePolicy.wasAttemptRecent(lastNetworkFetchAttemptMs, now, officialAbiGapRetryIntervalMs)) {
                    Log.i(TAG, "Index cache needs refresh, but a refresh was attempted recently. Use the last good snapshot.")
                    return@withContext filterBySource(cachedList.orEmpty(), enabledSources)
                }
                Log.i(TAG, "Cache missing sources $missingSources, try online fetch once.")
                if (missingSources.isEmpty() && hasOfficialAbiGaps) {
                    Log.i(TAG, "Cache has official entries with unknown ABI, try online fetch once.")
                }
                if (hasLanguageMismatch) {
                    Log.i(TAG, "Plugin index cache language changed: $cachedLanguageTag -> $currentLanguageTag, try online fetch once.")
                }
            }
        }

        if (forceRefresh && cachedAll != null &&
            PluginIndexCachePolicy.wasAttemptRecent(lastNetworkFetchAttemptMs, now, forceRefreshMinIntervalMs)) {
            Log.i(TAG, "Skip too-frequent force refresh (<${forceRefreshMinIntervalMs / 1000}s), use cache.")
            PluginCenterProcessLogger.i("Skip online plugin index refresh: refresh interval is too short.")
            return@withContext filterBySource(cachedList.orEmpty(), enabledSources)
        }

        if (enabledSources.isEmpty()) {
            PluginCenterProcessLogger.i("Skip online plugin index refresh: no source enabled.")
            return@withContext emptyList()
        }

        lastNetworkFetchAttemptMs = now
        PluginCenterProcessLogger.i("Start online plugin index refresh: sources=${enabledSources.joinToString { it.name }}.")

        val freshDocuments = linkedMapOf<PluginIndexSource, PluginIndexDocument>()
        val fetchedFromNetworkBySource = linkedMapOf<PluginIndexSource, Boolean>()
        val mirrors = PluginIndexMirrorSession { failed, nextUrl ->
            val next = PluginIndexFetchAttempt.hostOf(nextUrl)
            Log.w(TAG, "Plugin index host ${failed.host} failed (${failed.reason}), try $next.")
            PluginCenterProcessLogger.i("Plugin index host ${failed.host} failed (${failed.reason}), try $next.")
        }

        if (PluginIndexSource.OFFICIAL in enabledSources) {
            val fetchResult = runCatching {
                fetchOfficialEntries(context, currentLanguageTag, mirrors)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                val message = e.toIssueMessage()
                Log.w(TAG, "Failed to fetch official plugin index: $message")
                PluginCenterProcessLogger.i("Failed to fetch official plugin index: $message")
                onIssue?.invoke(PluginIndexFetchIssue(PluginIndexSource.OFFICIAL, message, e.fetchAttempts()))
            }
            fetchedFromNetworkBySource[PluginIndexSource.OFFICIAL] = fetchResult.isSuccess
            fetchResult.onSuccess { document -> freshDocuments[PluginIndexSource.OFFICIAL] = document }
        }

        if (PluginIndexSource.THIRD_PARTY in enabledSources) {
            val fetchResult = runCatching {
                fetchThirdPartyEntries(context, currentLanguageTag, mirrors)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                val message = e.toIssueMessage()
                Log.w(TAG, "Failed to fetch third-party plugin index: $message")
                PluginCenterProcessLogger.i("Failed to fetch third-party plugin index: $message")
                onIssue?.invoke(PluginIndexFetchIssue(PluginIndexSource.THIRD_PARTY, message, e.fetchAttempts()))
            }
            fetchedFromNetworkBySource[PluginIndexSource.THIRD_PARTY] = fetchResult.isSuccess
            fetchResult.onSuccess { document -> freshDocuments[PluginIndexSource.THIRD_PARTY] = document }
        }

        val finalFetchedAtMs = cachedFetchedAtMs + freshDocuments.keys.associateWith { now }
        val fetchedThisRound = enabledSources.filterTo(linkedSetOf()) { source ->
            fetchedFromNetworkBySource[source] == true || source in cachedFetchedSources
        }
        val finalFetchedSources = cachedFetchedSources + fetchedThisRound
        val allEnabledSourcesFetchedFromNetwork = enabledSources.all { fetchedFromNetworkBySource[it] == true }
        val finalLanguageTag = when {
            !hasLanguageMismatch -> currentLanguageTag
            allEnabledSourcesFetchedFromNetwork -> currentLanguageTag
            else -> cachedLanguageTag
        }

        val finalSnapshot = mergeFetched(cacheSnapshot, freshDocuments, finalFetchedSources, finalLanguageTag, finalFetchedAtMs)
        val finalAll = finalSnapshot.entries
        val finalDeferred = finalSnapshot.deferredEntries
        if (generation == cacheGeneration) {
            memorySnapshot = MemorySnapshot(generation, finalSnapshot)
            writeCache(cacheFile, finalSnapshot)
            // Packages superseded by the refreshed index leave the package store (plugin-center D3, P1.5).
            // zh-CN: 被刷新后的索引取代的安装包移出安装包仓库 (plugin-center D3, P1.5).
            PluginPackageStores.cleanupInBackground(context)
        } else {
            Log.i(TAG, "Plugin index cache was cleared during the refresh, skip writing it back.")
        }
        PluginCenterProcessLogger.i(
            "Online plugin index refresh finished: entries=${filterBySource(finalAll, enabledSources).size}, " +
                    "deferred=${filterBySource(finalDeferred, enabledSources).size}.",
        )

        return@withContext filterBySource(if (list == PluginIndexList.DEFERRED) finalDeferred else finalAll, enabledSources)
    }

    /**
     * [entries] with the ABI each plugin remembers from "Choose ABI to download and install" applied to its releases
     * (docs/feedback-680/ROADMAP.md P31.3, Q176), so that the list, the update dialog, "Update all", the prefetch and the
     * install wizard all download that package. The cache keeps the automatic pick: changing the choice, or going back to
     * "Automatic", needs no new fetch.
     * zh-CN: 把每个插件在 "选择 ABI 下载安装" 中记住的 ABI 套用到其各版本后的 [entries] (docs/feedback-680/ROADMAP.md P31.3, Q176), 使列表,
     * 更新对话框, "全部更新", 预取与安装向导都下载该安装包. 缓存保留自动挑选的结果: 改选或回到 "自动" 都不必重新获取.
     */
    private suspend fun withAbiChoices(entries: List<PluginIndexEntry>): List<PluginIndexEntry> =
        if (entries.isEmpty()) entries else withContext(Dispatchers.IO) { withAbiChoicesNow(entries) }

    /** [withAbiChoices] on the calling thread; also for device tests. zh-CN: 在调用线程上执行的 [withAbiChoices]; 也供设备测试使用. */
    @VisibleForTesting
    internal fun withAbiChoicesNow(entries: List<PluginIndexEntry>): List<PluginIndexEntry> {
        if (entries.isEmpty()) return entries
        return runCatching {
            val deviceAbis = AndroidUtils.deviceFilteredAbiList
            PluginAbiChoicePolicy.applyChoices(entries, AndroidUtils.processAbiList, deviceAbis) { PluginAbiChoiceStore.get(it, deviceAbis) }
        }.onFailure { Log.w(TAG, "Failed to apply the chosen plugin ABIs: ${it.message}") }.getOrDefault(entries)
    }

    private fun filterBySource(
        source: List<PluginIndexEntry>,
        enabledSources: Set<PluginIndexSource>,
    ): List<PluginIndexEntry> {
        if (enabledSources.isEmpty()) {
            return emptyList()
        }
        return source.filter { it.source in enabledSources }
    }

    private fun hasOfficialAbiGaps(
        entries: List<PluginIndexEntry>,
        enabledSources: Set<PluginIndexSource>,
    ): Boolean {
        if (PluginIndexSource.OFFICIAL !in enabledSources) return false
        return entries.any { it.source == PluginIndexSource.OFFICIAL && it.supportedAbis == null }
    }

    private fun Throwable.toIssueMessage(): String = message
        ?.takeIf { it.isNotBlank() }
        ?: javaClass.simpleName

    private fun Throwable.fetchAttempts(): List<PluginIndexFetchAttempt> =
        (this as? PluginIndexSourcesFailedException)?.attempts.orEmpty()

    private fun fetchOfficialEntries(
        context: Context,
        languageTag: String,
        mirrors: PluginIndexMirrorSession,
    ): PluginIndexDocument {
        val location = GitHubFileLocation(
            owner = OFFICIAL_OWNER,
            repo = OFFICIAL_INDEX_REPO,
            branch = OFFICIAL_INDEX_BRANCH,
            path = OFFICIAL_GENERATED_INDEX_PATH,
        )
        val document = mirrors.fetch(location) { indexUrl ->
            PluginCenterProcessLogger.i("Fetch official generated plugin index: $indexUrl")
            fetchGeneratedEntries(
                context = context,
                languageTag = languageTag,
                indexUrl = indexUrl,
                source = PluginIndexSource.OFFICIAL,
                fallbackTag = "official",
            )
        }.value
        // The compatibility matrix picks what the current AutoJs6 installs, so it applies to the items only.
        // zh-CN: 兼容矩阵选取当前 AutoJs6 可安装的版本, 因此只作用于 items.
        return document.copy(items = overlayApkBuilderCompatibilityMatrix(context, document.items, mirrors))
    }

    private fun overlayApkBuilderCompatibilityMatrix(
        context: Context,
        entries: List<PluginIndexEntry>,
        mirrors: PluginIndexMirrorSession,
    ): List<PluginIndexEntry> {
        val targetIndex = entries.indexOfFirst {
            it.packageName == ApkBuilderTemplatePluginIds.PACKAGE_NAME
        }
        if (targetIndex < 0) return entries

        val matrixLocation = GitHubFileLocation(
            owner = OFFICIAL_OWNER,
            repo = APK_BUILDER_REPO,
            branch = APK_BUILDER_MATRIX_BRANCH,
            path = APK_BUILDER_MATRIX_PATH,
        )
        val resolutionResult = runCatching {
            mirrors.fetch(matrixLocation) { matrixUrl ->
                val matrixJson = getText(
                    context = context,
                    url = matrixUrl,
                    accept = "application/json",
                    connectTimeoutMs = 6_000,
                    readTimeoutMs = 8_000,
                )
                ApkBuilderCompatibilityMatrixResolver.resolve(
                    json = matrixJson,
                    hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
                    deviceAbis = AndroidUtils.deviceFilteredAbiList,
                )
            }.value
        }.onFailure { error ->
            Log.w(TAG, "Failed to resolve APK Builder compatibility matrix; use release index.", error)
            PluginCenterProcessLogger.i(
                "APK Builder compatibility matrix unavailable; use release-index fallback: " +
                        (error.message ?: error.javaClass.simpleName) + ".",
            )
        }
        if (resolutionResult.isFailure) return entries
        val resolution = resolutionResult.getOrNull()

        if (resolution == null) {
            PluginCenterProcessLogger.i(
                "APK Builder compatibility matrix has no usable match for host " +
                        "${BuildConfig.VERSION_CODE}; use release-index fallback.",
            )
            return entries
        }

        val targetEntry = entries[targetIndex]
        val indexedRelease = targetEntry.releases.firstOrNull {
            it.versionCode == resolution.release.versionCode
        }
        val resolvedRelease = resolution.release.copy(
            versionDate = resolution.release.versionDate ?: indexedRelease?.versionDate,
            changelogUrl = indexedRelease?.changelogUrl,
            changelogText = indexedRelease?.changelogText,
        )
        val overlaid = targetEntry.copy(
            releases = listOf(resolvedRelease),
            supportedAbis = resolution.supportedAbis,
        )
        PluginCenterProcessLogger.i(
            "APK Builder compatibility matrix matched host ${BuildConfig.VERSION_CODE}: " +
                    "plugin=${resolvedRelease.versionCode}, variant=${resolution.artifactVariant}.",
        )
        return entries.toMutableList().apply { this[targetIndex] = overlaid }
    }

    private fun fetchThirdPartyEntries(
        context: Context,
        languageTag: String,
        mirrors: PluginIndexMirrorSession,
    ): PluginIndexDocument {
        val location = GitHubFileLocation(
            owner = THIRD_PARTY_OWNER,
            repo = THIRD_PARTY_REPO,
            branch = THIRD_PARTY_BRANCH,
            path = THIRD_PARTY_GENERATED_INDEX_PATH,
        )
        return mirrors.fetch(location) { indexUrl ->
            PluginCenterProcessLogger.i("Fetch third-party generated plugin index: $indexUrl")
            fetchGeneratedEntries(
                context = context,
                languageTag = languageTag,
                indexUrl = indexUrl,
                source = PluginIndexSource.THIRD_PARTY,
                fallbackTag = "third-party",
            )
        }.value
    }

    private fun fetchGeneratedEntries(
        context: Context,
        languageTag: String,
        indexUrl: String,
        source: PluginIndexSource,
        fallbackTag: String,
    ): PluginIndexDocument {
        val content = getText(
            context = context,
            url = indexUrl,
            accept = "application/json",
        )
        fun List<PluginIndexEntry>.ofSource() = map { entry ->
            entry.copy(
                source = source,
                tags = entry.tags.ifEmpty { listOf(fallbackTag) },
            )
        }
        val document = parseIndexEntriesJson(
            json = content,
            defaultSource = source,
            languageTag = languageTag,
        )
        return document.copy(items = document.items.ofSource(), deferred = document.deferred.ofSource()).also {
            PluginCenterProcessLogger.i(
                "Parsed ${source.name.lowercase()} generated plugin index: entries=${it.items.size}, deferred=${it.deferred.size}, " +
                        "publishedHost=${it.publishedHost?.versionCode ?: "none"}.",
            )
        }
    }

    private fun parseReleaseAssets(array: JSONArray?): List<PluginIndexReleaseAsset> {
        if (array == null) return emptyList()
        return List(array.length()) { array.optJSONObject(it) }.mapNotNull { obj -> obj?.let { releaseAssetOf(it::opt) } }
    }

    private fun parseSupportedAbisFromReleaseAssets(array: JSONArray?): List<String>? {
        if (array == null) return null
        var hasAnyAssetName = false
        val foundSpecific = linkedSetOf<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
            hasAnyAssetName = true
            val parsed = PluginAbiUtils.parseSupportedAbisFromText(name)
            foundSpecific += parsed.filterNot { it == PluginAbiUtils.ABI_UNIVERSAL }
        }
        if (!hasAnyAssetName) return null
        return PluginAbiUtils.normalizeAbiList(foundSpecific).takeIf { it.isNotEmpty() }
    }

    // The ABI of the AutoJs6 process comes first: on an x86_64 emulator with ARM translation an arm64-v8a package
    // cannot be loaded into an x86_64 AutoJs6 process (docs/feedback-680/ROADMAP.md P27, Q161).
    // zh-CN: AutoJs6 进程的 ABI 优先: 在带 ARM 转译的 x86_64 模拟器上, arm64-v8a 安装包无法加载进 x86_64 的 AutoJs6 进程 (docs/feedback-680/ROADMAP.md P27, Q161).
    // A release without packages never reads the ABI lists. zh-CN: 没有安装包的版本不读取 ABI 列表.
    private fun pickAssetByAbiOrFallback(assets: List<PluginIndexReleaseAsset>): PluginIndexReleaseAsset? =
        if (assets.isEmpty()) null else PluginAbiChoicePolicy.autoAsset(assets, AndroidUtils.processPreferredAbiList)

    private fun languageTagToAndroidResourceDirs(languageTag: String): List<String> {
        val normalized = languageTag.trim()
        val primary = normalized.substringBefore('-').lowercase()

        val dirs = linkedSetOf<String>()
        when {
            normalized.equals("zh-Hant-HK", ignoreCase = true) -> {
                dirs += "values-zh-rHK"
                dirs += "values-zh-rTW"
                dirs += "values-zh"
            }
            normalized.equals("zh-Hant-TW", ignoreCase = true) -> {
                dirs += "values-zh-rTW"
                dirs += "values-zh-rHK"
                dirs += "values-zh"
            }
            primary == "zh" -> {
                dirs += "values-zh"
                dirs += "values-zh-rHK"
                dirs += "values-zh-rTW"
            }
            else -> {
                dirs += "values-$primary"
            }
        }
        dirs += "values-en"
        dirs += "values"
        return dirs.toList()
    }

    private fun isLikelyVersionLike(value: String): Boolean {
        val text = value.trim()
        if (text.isBlank()) return false
        return Regex("""^[vV]?\d+(?:\.\d+){1,4}(?:[-+._][A-Za-z0-9]+)*$""").matches(text)
    }

    private fun resolveCacheFile(context: Context): File {
        val persistentDir = File(context.filesDir, "plugin_center").apply { mkdirs() }
        val persistentFile = File(persistentDir, CACHE_FILE_NAME)
        if (!persistentFile.exists()) {
            legacyCacheFiles(context).forEach { runCatching { if (it.isFile) it.delete() } }
            val legacyCacheFile = File(context.cacheDir, CACHE_FILE_NAME)
            if (legacyCacheFile.exists() && legacyCacheFile.canRead()) {
                runCatching {
                    legacyCacheFile.copyTo(persistentFile, overwrite = true)
                }.onFailure {
                    Log.w(TAG, "Failed to migrate plugin index cache: ${it.message}")
                }
            }
        }
        return persistentFile
    }

    private fun getText(
        context: Context,
        url: String,
        accept: String = "*/*",
        // 10 s per host, so a blocked primary leaves time for the fallback hosts (feedback-680 T1).
        // zh-CN: 每个域名 10 s, 主源被屏蔽时给回退域名留出时间 (feedback-680 T1).
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
    ): String {
        val isGitHubApi = url.startsWith("https://api.github.com/")
        val githubToken = if (isGitHubApi) GitHubTokenStore.getToken(context) else null
        val githubAuthKey = githubAuthKeyOf(githubToken)
        if (isGitHubApi) {
            if (apiRateLimitCooldownKey != githubAuthKey) {
                apiRateLimitCooldownKey = githubAuthKey
                apiRateLimitCooldownUntilMs = 0L
            }
            val now = System.currentTimeMillis()
            if (now < apiRateLimitCooldownUntilMs) {
                val remainMs = apiRateLimitCooldownUntilMs - now
                throw IllegalStateException("GitHub API cooldown active (${remainMs / 1000}s remaining)")
            }
        }

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            // This repository owns freshness and offline fallback. Once it elects
            // to fetch, revalidate mutable branch metadata with HTTP caches too.
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "${context.getString(R.string.app_name)}/${BuildConfig.VERSION_NAME} (PluginCenter)")
            if (isGitHubApi) {
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                githubToken?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
        }
        return try {
            conn.connect()
            val code = conn.responseCode
            if (isGitHubApi) {
                updateGitHubApiRateLimitCooldown(conn, code)
                updateGitHubApiTokenValidation(githubToken, githubAuthKey, code)
            }
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }?.trim().orEmpty()
                val shortErr = err.take(220)
                throw PluginIndexHttpStatusException(
                    code = code,
                    url = url,
                    message = if (shortErr.isBlank()) "HTTP $code for $url" else "HTTP $code for $url: $shortErr",
                )
            }
            conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun updateGitHubApiRateLimitCooldown(conn: HttpURLConnection, code: Int) {
        val remain = conn.getHeaderField("X-RateLimit-Remaining")?.toLongOrNull()
        val resetEpoch = conn.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
        val shouldCooldown = code == HttpURLConnection.HTTP_FORBIDDEN || code == 429 || remain == 0L
        if (!shouldCooldown) return

        val until = ((resetEpoch ?: (System.currentTimeMillis() / 1000L + 60L)) * 1000L) + 3_000L
        if (until > apiRateLimitCooldownUntilMs) {
            apiRateLimitCooldownUntilMs = until
            Log.w(TAG, "GitHub API rate limit cooldown until $apiRateLimitCooldownUntilMs")
        }
    }

    private fun updateGitHubApiTokenValidation(token: String?, authKey: String, code: Int) {
        if (token == null) return
        when (code) {
            in 200..299 -> validatedGitHubApiAuthKey = authKey
            HttpURLConnection.HTTP_UNAUTHORIZED -> {
                if (validatedGitHubApiAuthKey == authKey) {
                    validatedGitHubApiAuthKey = null
                }
            }
        }
    }

    private fun readCacheSafely(file: File): CacheSnapshot? =
        runCatching {
            val text = AtomicFile(file).openRead().bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            decodeCache(text)
        }.getOrNull()

    private fun writeCache(file: File, snapshot: CacheSnapshot) {
        runCatching {
            val text = encodeCache(snapshot)
            val atomic = AtomicFile(file)
            val stream = atomic.startWrite()
            try {
                stream.write(text.toByteArray(StandardCharsets.UTF_8))
                atomic.finishWrite(stream)
            } catch (failure: Throwable) {
                atomic.failWrite(stream)
                throw failure
            }
        }.onFailure {
            Log.w(TAG, "Failed to write plugin index cache: ${it.message}")
        }
    }

    private fun parseIndexEntriesJson(
        json: String,
        defaultSource: PluginIndexSource,
        languageTag: String? = null,
    ): PluginIndexDocument = parseIndexDocument(
        root = JSONObject(json),
        defaultSource = defaultSource,
        languageTag = languageTag,
    )

    /**
     * Reads an index response: `items` (or `plugins`) strictly, as before; `deferredItems` and `publishedHost` leniently
     * (plugin-center P23.1): a missing or malformed `deferredItems` is an empty list and an element that is not an entry
     * is skipped, so an index the host cannot fully read still lists its items. Indexes without the two members (older
     * official indexes, third-party indexes) read as before.
     * zh-CN: 读取一次索引响应: `items` (或 `plugins`) 与以往一样严格读取; `deferredItems` 与 `publishedHost` 宽松读取 (plugin-center P23.1):
     * `deferredItems` 缺失或格式错误时为空列表, 不是条目的元素被跳过, 因此宿主无法完全读取的索引仍能列出其 items. 没有这两个成员的索引
     * (旧的官方索引, 第三方索引) 照旧读取.
     */
    private fun parseIndexDocument(
        root: JSONObject,
        defaultSource: PluginIndexSource,
        languageTag: String?,
    ): PluginIndexDocument {
        val deferredArray = root.optJSONArray("deferredItems")
        val deferredObjects = if (deferredArray == null) emptyList() else (0 until deferredArray.length())
            .mapNotNull { deferredArray.optJSONObject(it)?.takeIf { obj -> obj.optString("packageName").isNotBlank() } }
        return PluginIndexDocument(
            items = parseIndexEntries(root, defaultSource, languageTag),
            deferred = parseEntryObjects(deferredObjects, defaultSource, languageTag),
            publishedHost = PluginIndexPublishedHost.parse(root.opt("publishedHost")),
        )
    }

    private fun parseIndexEntries(
        root: JSONObject,
        defaultSource: PluginIndexSource,
        languageTag: String?,
    ): List<PluginIndexEntry> {
        val arr = root.optJSONArray("items") ?: root.optJSONArray("plugins")
            ?: throw IllegalArgumentException("Plugin index must contain an items or plugins array")
        // A malformed response must not masquerade as an authoritative empty source.
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i)
                ?: throw IllegalArgumentException("Plugin index item $i is not an object")
            require(item.optString("packageName").isNotBlank()) { "Plugin index item $i has no package name" }
        }
        return parseEntryObjects((0 until arr.length()).mapNotNull { arr.optJSONObject(it) }, defaultSource, languageTag)
    }

    private fun parseEntryObjects(
        objects: List<JSONObject>,
        defaultSource: PluginIndexSource,
        languageTag: String?,
    ): List<PluginIndexEntry> {
        val list = mutableListOf<PluginIndexEntry>()

        for (obj in objects) {
            val packageName = obj.optString("packageName").takeIf { it.isNotBlank() } ?: continue
            val title = obj.optString("title").takeIf { it.isNotBlank() } ?: packageName
            val description = selectLocalizedString(
                obj = obj,
                scalarKey = "description",
                localizedKey = "localizedDescriptions",
                languageTag = languageTag,
                keyCandidates = languageTag?.let(::languageTagToAndroidResourceDirs).orEmpty(),
            )
            val instructionHardCoded = selectLocalizedString(
                obj = obj,
                scalarKey = "instructionHardCoded",
                localizedKey = "localizedInstructionHardCoded",
                languageTag = languageTag,
                keyCandidates = languageTag?.let(::languageTagToAndroidResourceDirs).orEmpty(),
            )
            val instructionMarkdownUrl = selectLocalizedString(
                obj = obj,
                scalarKey = "instructionMarkdownUrl",
                localizedKey = "localizedInstructionMarkdownUrls",
                languageTag = languageTag,
                keyCandidates = languageTag
                    ?.let(::languageTagToAndroidResourceDirs)
                    ?.map { it.replaceFirst("values", "raw") }
                    .orEmpty(),
            )
            val author = obj.optString("author").takeIf { it.isNotBlank() && !it.equals("null", true) }
            val iconUrl = obj.optString("iconUrl").takeIf { it.isNotBlank() }?.toUri()
            val nightIconUrl = obj.optString("nightIconUrl").takeIf { it.isNotBlank() }?.toUri()
            val forceIgnoreLocalIcon = obj.optBoolean("forceIgnoreLocalIcon", false)
            val engine = obj.optString("engine").takeIf { it.isNotBlank() && !it.equals("null", true) }
            val variant = obj.optString("variant").takeIf { it.isNotBlank() && !it.equals("null", true) }
            val engineId = obj.optString("engineId").takeIf { it.isNotBlank() && !it.equals("null", true) }
            val isFeatured = when {
                obj.has("featured") -> obj.optBoolean("featured", true)
                obj.has("isFeatured") -> obj.optBoolean("isFeatured", true)
                else -> true
            }
            val requiresHostVersion = obj.optLong("requiresHostVersion", -1L).takeIf { it > 0 }
            val source = obj.optString("source")
                .takeIf { it.isNotBlank() }
                ?.runCatching { PluginIndexSource.valueOf(this) }
                ?.getOrNull()
                ?: defaultSource

            val collaborators = obj.optJSONArray("collaborators")?.let { ja ->
                List(ja.length()) { idx -> ja.optString(idx) }.filter { it.isNotBlank() }
            } ?: emptyList()
            val releaseArray = obj.optJSONArray("releases")
            val latestRelease = releaseArray?.latestReleaseOrNull()
            val supportedAbisFromAssets = latestRelease?.optJSONArray("assets")
                ?.let(::parseSupportedAbisFromReleaseAssets)
            // Older official indexes use null for ABI-independent plugins. Only a measured
            // absence of native code confirms unrestricted ABIs; a universal filename cannot.
            // zh-CN: 旧官方索引对无 ABI 限制的插件使用 null. 仅实测无原生代码可确认不受限制,
            // 不能仅凭 universal 文件名推断, 也不能沿用旧发行版的结果.
            val alignmentMetadata = latestRelease ?: obj
            val hasNoNativeCode = PluginNativeAlignmentPolicy.parse(alignmentMetadata.opt("nativePageAlignment")) == 0L &&
                    alignmentMetadata.optString("nativePageAlignmentSource") == "measured"
            val supportedAbis = when {
                !obj.has("supportedAbis") || obj.isNull("supportedAbis") -> null
                else -> PluginAbiUtils.resolveSupportedAbisFromValue(obj.opt("supportedAbis"))
            } ?: supportedAbisFromAssets ?: emptyList<String>().takeIf { hasNoNativeCode }
            val tags = obj.optJSONArray("tags")?.let { ja ->
                List(ja.length()) { idx -> ja.optString(idx) }.filter { it.isNotBlank() }
            } ?: emptyList()

            val releases = releaseArray?.let { ja ->
                buildList {
                    for (j in 0 until ja.length()) {
                        val rel = ja.optJSONObject(j) ?: continue
                        val assets = parseReleaseAssets(rel.optJSONArray("assets"))
                        val selectedAsset = pickAssetByAbiOrFallback(assets)
                        add(
                            PluginIndexRelease(
                                versionName = rel.optString("versionName", "0.0.0"),
                                versionCode = rel.optLong("versionCode", 0L),
                                versionDate = rel.optString("versionDate").takeIf { it.isNotBlank() },
                                apkUrl = selectedAsset?.url ?: rel.optString("apkUrl").takeIf { it.isNotBlank() },
                                apkSha256 = selectedAsset?.sha256 ?: rel.optString("apkSha256").takeIf { it.isNotBlank() },
                                apkSizeBytes = if (selectedAsset != null) selectedAsset.sizeBytes else rel.optLong("apkSizeBytes", -1L).takeIf { it > 0 },
                                apkSignerSha256 = selectedAsset?.signerSha256?.takeIf { it.isNotEmpty() } ?: signerSha256List(rel.opt("apkSignerSha256")),
                                assets = assets,
                                changelogUrl = rel.optString("changelogUrl").takeIf { it.isNotBlank() },
                                changelogText = rel.optString("changelogText").takeIf { it.isNotBlank() },
                                compatibilityMatrixMatched = rel.optBoolean("compatibilityMatrixMatched", false),
                                nativePageAlignment = PluginNativeAlignmentPolicy.parse(rel.opt("nativePageAlignment")),
                                nativePageAlignmentSource = rel.optString("nativePageAlignmentSource").takeIf { it in setOf("measured", "declared") },
                            ),
                        )
                    }
                }
            } ?: emptyList()

            list += PluginIndexEntry(
                packageName = packageName,
                iconUrl = iconUrl,
                nightIconUrl = nightIconUrl,
                forceIgnoreLocalIcon = forceIgnoreLocalIcon,
                iconBackgroundColor = PluginIconBackgroundPolicy.normalized(obj.optString("iconBackgroundColor")),
                nightIconBackgroundColor = PluginIconBackgroundPolicy.normalized(obj.optString("nightIconBackgroundColor")),
                title = title,
                description = description,
                instructionHardCoded = instructionHardCoded,
                instructionMarkdownUrl = instructionMarkdownUrl,
                author = author,
                collaborators = collaborators,
                repository = PluginGitHubRepository.parse(obj.opt("repository")),
                engine = engine,
                variant = variant,
                engineId = engineId,
                isFeatured = isFeatured,
                releases = releases,
                supportedAbis = supportedAbis,
                tags = tags,
                requiresHostVersion = requiresHostVersion,
                nativePageAlignment = PluginNativeAlignmentPolicy.parse(obj.opt("nativePageAlignment")),
                nativePageAlignmentSource = obj.optString("nativePageAlignmentSource").takeIf { it in setOf("measured", "declared") },
                source = source,
            )
        }
        return list
    }

    private fun selectLocalizedString(
        obj: JSONObject,
        scalarKey: String,
        localizedKey: String,
        languageTag: String?,
        keyCandidates: List<String>,
    ): String? {
        val candidates = if (languageTag == null) {
            emptyList()
        } else {
            (keyCandidates + normalizeLanguageTag(languageTag).orEmpty()).filter { it.isNotBlank() }.distinct()
        }

        obj.optJSONObject(localizedKey)
            ?.let { localized -> selectStringFromObject(localized, candidates) }
            ?.let { return it }

        val raw: Any? = obj.opt(scalarKey)
        return when (raw) {
            is JSONObject -> selectStringFromObject(raw, candidates)
            else -> raw.asJsonStringOrNull()
        }
    }

    private fun selectStringFromObject(
        obj: JSONObject,
        candidates: List<String>,
    ): String? {
        candidates.forEach { key ->
            obj.opt(key).asJsonStringOrNull()?.let { return it }
        }
        return obj.opt("default").asJsonStringOrNull()
            ?: obj.opt("values").asJsonStringOrNull()
            ?: obj.opt("en").asJsonStringOrNull()
    }

    private fun Any?.asJsonStringOrNull(): String? {
        if (this == null || this == JSONObject.NULL) return null
        return toString()
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONArray.latestReleaseOrNull(): JSONObject? =
        (0 until length()).mapNotNull { optJSONObject(it) }.maxByOrNull { it.optLong("versionCode", 0L) }

    private fun isSameLanguageTag(cached: String?, current: String?): Boolean {
        return normalizeLanguageTag(cached) == normalizeLanguageTag(current)
    }

    /**
     * The cached index. [deferredEntries] are the `deferredItems` of the sources in [deferredSources], the sources fetched
     * by a host that reads them (plugin-center P23.1); [publishedHosts] are their `publishedHost`.
     * zh-CN: 缓存的索引. [deferredEntries] 是 [deferredSources] 中各来源的 `deferredItems`, 这些来源由能读取它的宿主获取过 (plugin-center P23.1);
     * [publishedHosts] 是它们的 `publishedHost`.
     */
    internal data class CacheSnapshot(
        val entries: List<PluginIndexEntry>,
        val fetchedSources: Set<PluginIndexSource>,
        val languageTag: String?,
        val fetchedAtMs: Map<PluginIndexSource, Long>,
        val deferredEntries: List<PluginIndexEntry> = emptyList(),
        val deferredSources: Set<PluginIndexSource> = emptySet(),
        val publishedHosts: Map<PluginIndexSource, PluginIndexPublishedHost> = emptyMap(),
    ) {
        fun entriesOf(list: PluginIndexList): List<PluginIndexEntry> = when (list) {
            PluginIndexList.ITEMS -> entries
            PluginIndexList.DEFERRED -> deferredEntries
        }
    }
}
