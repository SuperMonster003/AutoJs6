package org.autojs.autojs.ui.settings

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import org.autojs.autojs.util.ProcessLogger
import java.io.File
import org.autojs.autojs6.R
import java.util.EnumSet
import java.util.Locale

class ReleaseHistoryRepository(
    private val fetchMarkdown: (suspend (String) -> String)? = null,
) {

    private val mOkHttpClient by lazy { OkHttpClient() }

    fun loadReleaseHistoryFlow(
        context: Context,
        languageTag: String,
        urlRaw: String,
        urlBlob: String,
    ): Flow<ReleaseHistoryItem> = channelFlow {
        runCatching {
            ProcessLogger.i(context.getString(R.string.logger_ver_history_start_raw_thread))
            ProcessLogger.i("URL: $urlRaw")
            val markdown = fetchStreamString(urlRaw)
            ProcessLogger.i(context.getString(R.string.logger_ver_history_raw_thread_success))
            writeCacheMarkdown(context, languageTag, markdown)
            return@channelFlow parseMarkdownFlow(markdown).collect { send(it) }
        }.onFailure { eRaw ->
            eRaw.apply {
                printStackTrace()
                ProcessLogger.i("${context.getString(R.string.logger_ver_history_raw_thread_failure)}: $message")
            }
        }
        runCatching {
            ProcessLogger.i(context.getString(R.string.logger_ver_history_start_blob_thread))

            var niceUrlBlob = urlBlob
            val hasQuery = urlBlob.contains('?')
            val queryPrefix = if (hasQuery) "&" else "?"

            if (!urlBlob.contains("plain=")) {
                niceUrlBlob += "${queryPrefix}plain=1"
                if (!urlBlob.contains("raw=")) {
                    niceUrlBlob += "&raw=true"
                }
            } else if (!urlBlob.contains("raw=")) {
                niceUrlBlob += "${queryPrefix}raw=true"
            }

            ProcessLogger.i("URL: $niceUrlBlob")

            val markdown = fetchStreamString(niceUrlBlob)
            ProcessLogger.i(context.getString(R.string.logger_ver_history_blob_thread_success))
            writeCacheMarkdown(context, languageTag, markdown)
            return@channelFlow parseMarkdownFlow(markdown).collect { send(it) }
        }.onFailure { eBlob ->
            eBlob.apply {
                printStackTrace()
                ProcessLogger.i("${context.getString(R.string.logger_ver_history_blob_thread_failure)}: $message")
            }
        }
    }

    fun loadPluginReleaseHistoryFlow(
        context: Context,
        url: String,
        languageTag: String,
    ): Flow<ReleaseHistoryItem> = loadPluginReleaseHistoryFlow(context, pluginChangelogContentUrls(url, languageTag))

    /**
     * Emits the versions of the first of [contentUrls] that has any (plugin-center T55: the addresses of
     * [PluginReleaseHistorySources.Source.onlineUrls] or of a changelog address of the index).
     * zh-CN: 发送 [contentUrls] 中第一个含有版本的地址里的各版本 (plugin-center T55: [PluginReleaseHistorySources.Source.onlineUrls]
     * 或由索引的更新日志地址得到的地址).
     */
    fun loadPluginReleaseHistoryFlow(
        context: Context,
        contentUrls: List<String>,
    ): Flow<ReleaseHistoryItem> = channelFlow {
        var lastError: Throwable? = null
        for (contentUrl in contentUrls) {
            val result = runCatching {
                ProcessLogger.i(context.getString(R.string.logger_ver_history_start_raw_thread))
                ProcessLogger.i("URL: $contentUrl")
                val markdown = fetchStreamString(contentUrl)
                val items = parseMarkdownFlow(markdown).toList()
                check(items.any { item -> item.lines.any(String::isNotBlank) }) { "No release history entries at $contentUrl" }
                items.forEach { send(it) }
                ProcessLogger.i(context.getString(R.string.logger_ver_history_raw_thread_success))
            }
            if (result.isSuccess) {
                return@channelFlow
            }
            lastError = result.exceptionOrNull()
            if (lastError is CancellationException) throw lastError
        }
        lastError?.let { error ->
            error.printStackTrace()
            ProcessLogger.i(
                "${context.getString(R.string.logger_ver_history_raw_thread_failure)}: ${error.message}",
            )
        }
    }

    /** Prefer the current language's full changelog, selecting only the version being offered. */
    suspend fun loadPluginReleaseNotes(
        url: String?,
        languageTag: String,
        version: String,
        inlineText: String?,
    ): String? {
        if (!url.isNullOrBlank()) {
            for (contentUrl in pluginChangelogContentUrls(url, languageTag)) {
                try {
                    val markdown = fetchStreamString(contentUrl)
                    val releases = parseMarkdownFlow(markdown).toList()
                    val notes = releases.firstOrNull { normalizeVersion(it.version) == normalizeVersion(version) }
                        ?.lines?.joinToString("\n")?.trim()
                    if (!notes.isNullOrBlank()) return notes
                    if (releases.isEmpty() && markdown.isNotBlank()) return markdown.trim()
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                }
            }
        }
        return inlineText?.takeIf { it.isNotBlank() }
    }

    private suspend fun fetchStreamString(url: String): String {
        fetchMarkdown?.let { return it(url) }
        return withContext(Dispatchers.IO) {
            mOkHttpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                ensureSuccessfulResponse(response, url).string()
            }
        }
    }

    companion object {

        const val DEFAULT_VERSION_NAME = "0.0.0"

        private val regexValidMarkdownVersion = Regex(
            """^#{1,6}\s+([vV]?\d+(?:\.\d+)+(?:[-+][\w.-]+)?)(?:\s+.*)?$""",
        )
        private val regexFence = Regex("""^\s*(`{3,}|~{3,}).*$""")
        private val regexChangelogFile = Regex("""CHANGELOG(?:-[^/]+)?\.md$""", RegexOption.IGNORE_CASE)
        private val regexReleaseDate = Regex("""\d{4}[-/]\d{1,2}[-/]\d{1,2}.*""")

        // `_2026/11/17_`: the date line of the older changelogs of four plugins (plugin-center T54).
        // zh-CN: `_2026/11/17_`: 四个插件较早的更新日志中的日期行 (plugin-center T54).
        private val regexEmphasizedReleaseDate = Regex("""^([_*])(\d{4}[-/]\d{1,2}[-/]\d{1,2})\1$""")
        private val regexGitHubReleaseUrl = Regex(
            """^https://github\.com/([^/]+)/([^/]+)/releases(?:/.*)?$""",
            RegexOption.IGNORE_CASE,
        )

        fun pluginLanguageTag(context: Context): String = languageTagForLocale(context.resources.configuration.locales[0])

        internal fun languageTagForLocale(locale: Locale): String = when (locale.language) {
            "zh" -> when {
                locale.country in setOf("HK", "MO") -> "zh-Hant-HK"
                locale.country == "TW" || locale.script == "Hant" -> "zh-Hant-TW"
                else -> "zh-Hans"
            }
            "en", "fr", "es", "ja", "ko", "ru", "ar" -> locale.language
            else -> FALLBACK_LANGUAGE_TAG
        }

        /**
         * The changelog files bundled in an installed plugin, in the order they are tried: [languageTag], en, and the file
         * without a suffix (plugin-center T55).
         * zh-CN: 已安装插件内置的更新日志文件, 按尝试顺序: [languageTag], en, 以及无后缀的文件 (plugin-center T55).
         */
        internal fun pluginBundledChangelogPaths(languageTag: String): List<String> =
            listOf("doc/CHANGELOG-$languageTag.md", "doc/CHANGELOG-$FALLBACK_LANGUAGE_TAG.md", "doc/CHANGELOG.md").distinct()

        /**
         * The versions of the first of [pluginBundledChangelogPaths] that [read] finds with any version, with the path;
         * null when none has one. [read] returns null for a missing file.
         * zh-CN: [pluginBundledChangelogPaths] 中 [read] 读到且含有版本的第一个文件里的各版本, 以及其路径; 都没有时为 null. 文件不存在时 [read] 返回 null.
         */
        internal suspend fun readPluginBundledReleaseHistory(
            languageTag: String,
            read: (String) -> String?,
        ): Pair<String, List<ReleaseHistoryItem>>? {
            for (path in pluginBundledChangelogPaths(languageTag)) {
                val markdown = runCatching { read(path) }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
                val items = parseMarkdownFlow(markdown).toList()
                if (items.any { item -> item.lines.any(String::isNotBlank) }) return path to items
            }
            return null
        }

        internal fun pluginChangelogContentUrls(url: String, languageTag: String): List<String> {
            val cleanUrl = url.substringBefore('#').substringBefore('?')
            regexGitHubReleaseUrl.matchEntire(cleanUrl)?.let { match ->
                val (owner, repository) = match.destructured
                val base = "https://raw.githubusercontent.com/$owner/$repository/HEAD/app/src/main/assets/doc"
                return listOf(
                    "$base/CHANGELOG-$languageTag.md",
                    "$base/CHANGELOG-en.md",
                    "$base/CHANGELOG.md",
                ).distinct()
            }
            val contentUrl = if (cleanUrl.startsWith("https://github.com/", ignoreCase = true) && cleanUrl.contains("/blob/")) {
                cleanUrl.replace("https://github.com/", "https://raw.githubusercontent.com/", ignoreCase = true)
                    .replace("/blob/", "/")
            } else url
            if (regexChangelogFile.containsMatchIn(contentUrl)) {
                val base = contentUrl.substringBeforeLast('/')
                return listOf("$base/CHANGELOG-$languageTag.md", "$base/CHANGELOG-en.md", contentUrl, "$base/CHANGELOG.md").distinct()
            }
            return listOf(contentUrl)
        }

        enum class Category(val labelRes: Int, val priority: Int) {
            HINT(R.string.changelog_label_hint, -2),
            FEATURE(R.string.changelog_label_feature, 3),
            FIX(R.string.changelog_label_fix, 2),
            IMPROVEMENT(R.string.changelog_label_improvement, 1),
            DEPENDENCY(R.string.changelog_label_dependency, -1);
        }

        val DEFAULT_FILTER: EnumSet<Category> =
            EnumSet.of(Category.FEATURE, Category.FIX, Category.IMPROVEMENT)

        private fun String.toChangelogMarkdownFile(): String {
            return "CHANGELOG-$this.md"
        }

        private fun String.toChangelogMarkdownCacheFile(): String {
            return "CHANGELOG-$this.cache.md"
        }

        /** Language whose CHANGELOG asset is always bundled and serves as the offline fallback (D14). */
        const val FALLBACK_LANGUAGE_TAG = "en"

        enum class LocalSampleSource { ASSET, CACHE, FALLBACK_ASSET }

        /** One offline changelog candidate. zh-CN: 一个离线版本历史候选. */
        data class LocalSampleCandidate(val source: LocalSampleSource, val languageTag: String, val markdown: String) {
            val latestVersion: String get() = markdown.parseFirstVersion()
        }

        /**
         * Reads the offline candidates in chain order: the cache of [languageTag], the bundled asset of [languageTag]
         * (only zh-Hans and en ship, the other languages are pruned at asset merge time, see
         * `appMergedAssetPruneIncludes`), and the bundled en asset when [languageTag] is not en.
         *
         * zh-CN: 按链顺序读取离线候选: [languageTag] 的缓存, [languageTag] 的内置资产 (只内置 zh-Hans 与 en, 其余语言在资产
         * 合并期剪除, 见 `appMergedAssetPruneIncludes`), 以及 [languageTag] 非 en 时的内置 en 资产.
         */
        fun readLocalSampleCandidates(context: Context, languageTag: String): List<LocalSampleCandidate> {
            fun asset(tag: String) = runCatching {
                context.assets.open("doc/${tag.toChangelogMarkdownFile()}").bufferedReader().use { it.readText() }
            }.getOrNull()

            fun cache(tag: String) = runCatching {
                File(context.filesDir, tag.toChangelogMarkdownCacheFile()).readText()
            }.getOrNull()

            return listOfNotNull(
                cache(languageTag)?.let { LocalSampleCandidate(LocalSampleSource.CACHE, languageTag, it) },
                asset(languageTag)?.let { LocalSampleCandidate(LocalSampleSource.ASSET, languageTag, it) },
                if (languageTag != FALLBACK_LANGUAGE_TAG) {
                    asset(FALLBACK_LANGUAGE_TAG)?.let { LocalSampleCandidate(LocalSampleSource.FALLBACK_ASSET, FALLBACK_LANGUAGE_TAG, it) }
                } else null,
            )
        }

        /**
         * Picks the candidate with the newest first version; on a tie the earlier candidate wins, so the cache beats
         * the asset of the same language (unchanged behaviour) and the current language beats the en fallback.
         * Blank candidates are ignored.
         *
         * zh-CN: 选首个版本号最新的候选; 版本相同时靠前者胜出, 即同语言缓存优先于资产 (行为不变), 当前语言优先于 en 回退.
         * 空白候选忽略.
         */
        fun chooseLocalSample(candidates: List<LocalSampleCandidate>): LocalSampleCandidate? {
            var chosen: LocalSampleCandidate? = null
            for (candidate in candidates) {
                if (candidate.markdown.isBlank()) continue
                val current = chosen
                if (current == null || compareVersion(candidate.latestVersion, current.latestVersion) > 0) {
                    chosen = candidate
                }
            }
            return chosen
        }

        suspend fun readBestLocalSample(context: Context, languageTag: String): List<ReleaseHistoryItem> {
            val candidates = readLocalSampleCandidates(context, languageTag)
            val chosen = chooseLocalSample(candidates) ?: return emptyList()

            // `this.languageTag` on purpose: the enclosing parameter of the same name would shadow the candidate's.
            // zh-CN: 此处特意写 `this.languageTag`, 否则同名的外层参数会遮蔽候选自身的语言标签.
            fun LocalSampleCandidate.label(): String = when (source) {
                LocalSampleSource.ASSET -> context.getString(R.string.logger_ver_history_local_asset_file)
                LocalSampleSource.CACHE -> context.getString(R.string.logger_ver_history_offline_cache_file)
                LocalSampleSource.FALLBACK_ASSET -> "${context.getString(R.string.logger_ver_history_local_asset_file)} (${this.languageTag})"
            }

            candidates.forEach { candidate ->
                val what = when (candidate.source) {
                    LocalSampleSource.CACHE -> context.getString(R.string.logger_ver_history_offline_cache_latest)
                    else -> context.getString(R.string.logger_ver_history_local_asset_latest) + " (${candidate.languageTag})"
                }
                ProcessLogger.i("$what: ${candidate.latestVersion}")
            }
            ProcessLogger.i("${context.getString(R.string.logger_ver_history_initial_content_chosen)}: ${chosen.label()}")

            return parseMarkdownFlow(chosen.markdown).toList()
        }

        internal fun String?.parseFirstVersion(): String = this
            ?.lineSequence()
            ?.mapNotNull { regexValidMarkdownVersion.matchEntire(it.trim())?.groupValues?.get(1) }
            ?.firstOrNull()
            ?.trimStart('v', 'V')
            ?: DEFAULT_VERSION_NAME

        private fun ensureSuccessfulResponse(response: Response, url: String): ResponseBody {
            require(response.isSuccessful && response.body != null) {
                buildString {
                    append("URL: $url\nCode: ${response.code}")
                    val content = response.body?.string()
                    if (!content.isNullOrBlank() && content.length <= 200) {
                        append("\nBody: $content")
                    }
                }
            }
            return response.body!!
        }

        private fun writeCacheMarkdown(context: Context, languageTag: String, markdown: String) {
            File(context.filesDir, languageTag.toChangelogMarkdownCacheFile()).writeText(markdown)
        }

        internal fun normalizeVersion(version: String): String = version.trim().substringBefore(' ').trimStart('v', 'V')

        internal fun inlinePluginRelease(version: String, markdown: String): ReleaseHistoryItem = ReleaseHistoryItem(
            version = "v${normalizeVersion(version).ifBlank { DEFAULT_VERSION_NAME }}",
            date = "",
            lines = markdown.trim().lines(),
        )

        internal fun parseMarkdownFlow(md: String): Flow<ReleaseHistoryItem> = flow {
            var curTitle = ""
            var curDate = ""
            val bodyLines = mutableListOf<String>()
            var fence: String? = null

            suspend fun flush() {
                if (curTitle.isNotBlank()) {
                    emit(ReleaseHistoryItem(curTitle, curDate, bodyLines.dropWhile(String::isBlank).dropLastWhile(String::isBlank)))
                    bodyLines.clear()
                }
            }

            for (line in md.lineSequence()) {
                val trimmed = line.trim()
                val fenceMarker = regexFence.matchEntire(line)?.groupValues?.get(1)
                if (fence != null) {
                    if (curTitle.isNotBlank()) bodyLines += line
                    if (fenceMarker != null && fenceMarker.first() == fence.first() &&
                        fenceMarker.length >= fence.length && trimmed == fenceMarker
                    ) fence = null
                    continue
                }
                val heading = if (line.takeWhile(Char::isWhitespace).length < 4) regexValidMarkdownVersion.matchEntire(trimmed) else null
                when {
                    fenceMarker != null -> {
                        fence = fenceMarker
                        if (curTitle.isNotBlank()) bodyLines += line
                    }
                    heading != null -> {
                        flush()
                        curTitle = "v${normalizeVersion(heading.groupValues[1])}"
                        curDate = ""
                    }
                    trimmed.startsWith("###### ") && curTitle.isNotBlank() &&
                        trimmed.removePrefix("###### ").matches(regexReleaseDate) -> {
                        curDate = trimmed.removePrefix("###### ").trim()
                    }
                    // Only before the first line of the body, so a date quoted in an entry stays in the entry.
                    // zh-CN: 只在正文第一行之前识别, 条目中出现的日期仍留在条目里.
                    curTitle.isNotBlank() && curDate.isEmpty() && bodyLines.all(String::isBlank) &&
                        regexEmphasizedReleaseDate.matches(trimmed) -> {
                        curDate = regexEmphasizedReleaseDate.matchEntire(trimmed)!!.groupValues[2]
                    }
                    curTitle.isNotBlank() -> {
                        bodyLines += line
                    }
                }
            }
            flush()
        }

        fun compareVersion(v1: String, v2: String): Int {
            val a1 = v1.trimStart('v').split(".")
            val a2 = v2.trimStart('v').split(".")
            val max = maxOf(a1.size, a2.size)
            for (i in 0 until max) {
                val n1 = a1.getOrNull(i)?.toIntOrNull() ?: 0
                val n2 = a2.getOrNull(i)?.toIntOrNull() ?: 0
                if (n1 != n2) return n1.compareTo(n2)
            }
            return 0
        }

    }

}
