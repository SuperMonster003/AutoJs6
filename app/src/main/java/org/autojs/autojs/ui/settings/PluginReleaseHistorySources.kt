package org.autojs.autojs.ui.settings

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginGitHubRepository
import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource

/**
 * Where the classic release history page finds the release history of a plugin opened by its package name
 * (plugin-center T55): the changelog bundled in the installed APK first (shown at once and offline), then the changelog
 * files on the default branch of the plugin's repository, from the `repository` of the index entry or, without one, from a
 * changelog address of its releases. A plugin with neither has no release history to show; callers grey their entry out.
 *
 * zh-CN: 经典发行历史页按包名打开插件的发行历史时的数据来源 (plugin-center T55): 先读已安装 APK 内置的更新日志 (立即显示, 离线可用), 再取插件仓库默认分支上的
 * 更新日志文件 (仓库来自索引条目的 `repository`, 没有时由其发行条目的更新日志地址换算). 两者都没有的插件没有可显示的发行历史, 调用方将入口置灰.
 */
object PluginReleaseHistorySources {

    data class Source(
        val packageName: String,
        /** The bundled changelog path inside the installed APK, null when not installed or none is bundled. zh-CN: 已安装 APK 内置的更新日志路径, 未安装或没有内置时为 null. */
        val bundledPath: String?,
        /** The online changelog addresses in the order they are tried. zh-CN: 按尝试顺序排列的在线更新日志地址. */
        val onlineUrls: List<String>,
    ) {
        val isAvailable: Boolean get() = bundledPath != null || onlineUrls.isNotEmpty()
    }

    /**
     * Resolves the [Source] of [packageName]: [source] picks the index entry when the package is in both indexes.
     * Reads the APK and the index cache only, nothing online.
     * zh-CN: 解析 [packageName] 的 [Source]: 该包同时在两个索引中时由 [source] 选择索引条目. 只读安装包与索引缓存, 不联网.
     */
    suspend fun resolve(context: Context, packageName: String, source: PluginIndexSource? = null): Source = withContext(Dispatchers.IO) {
        val languageTag = ReleaseHistoryRepository.pluginLanguageTag(context)
        val bundledPath = ReleaseHistoryRepository.pluginBundledChangelogPaths(languageTag).firstOrNull { path ->
            readBundled(context, packageName, path) != null
        }
        val entry = runCatching { PluginIndexRepository().getCachedEntry(context, packageName, source) }.getOrNull()
        Source(packageName, bundledPath, onlineUrls(entry, languageTag))
    }

    /** Whether [packageName] has a release history to show (for greying an entry out). zh-CN: [packageName] 是否有可显示的发行历史 (用于置灰入口). */
    suspend fun isAvailable(context: Context, packageName: String, source: PluginIndexSource? = null): Boolean =
        resolve(context, packageName, source).isAvailable

    /**
     * The online changelog addresses of [entry]: the files of its repository ([PluginGitHubRepository.changelogUrls]),
     * otherwise those a changelog address of its releases (newest first) maps to. Empty without an entry.
     * zh-CN: [entry] 的在线更新日志地址: 其仓库的文件 ([PluginGitHubRepository.changelogUrls]); 没有仓库时为其发行条目 (从新到旧) 的更新日志地址换算出的地址.
     * 没有条目时为空.
     */
    internal fun onlineUrls(entry: PluginIndexEntry?, languageTag: String): List<String> {
        entry ?: return emptyList()
        entry.repository?.let { return it.changelogUrls(languageTag) }
        val changelogUrl = entry.releases.sortedByDescending { it.versionCode }
            .firstNotNullOfOrNull { it.changelogUrl?.takeIf(String::isNotBlank) }
        return changelogUrl?.let { ReleaseHistoryRepository.pluginChangelogContentUrls(it, languageTag) }
            ?: PluginGitHubRepository.resolve(entry)?.changelogUrls(languageTag)
            ?: emptyList()
    }

    internal fun readBundled(context: Context, packageName: String, path: String): String? = runCatching {
        context.createPackageContext(packageName, Context.CONTEXT_IGNORE_SECURITY).assets.open(path).bufferedReader().use { it.readText() }
    }.getOrNull()
}
