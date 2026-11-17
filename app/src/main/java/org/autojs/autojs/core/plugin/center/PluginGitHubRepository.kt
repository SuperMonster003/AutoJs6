package org.autojs.autojs.core.plugin.center

import org.json.JSONObject

/**
 * The GitHub repository of a plugin (plugin-center T56): the `repository {owner, name}` of an index entry, or, for an
 * entry without it (third-party indexes), inferred from the addresses of its releases. Used by the about page ("GitHub
 * project page", "Report an issue") and by the classic release history page (the online CHANGELOG files, T55).
 *
 * zh-CN: 插件的 GitHub 仓库 (plugin-center T56): 索引条目的 `repository {owner, name}`; 条目没有该字段时 (第三方索引) 由其发行条目的地址推断.
 * 供关于页 ("GitHub 项目页", "反馈问题") 与经典发行历史页 (在线 CHANGELOG 文件, T55) 使用.
 */
data class PluginGitHubRepository(val owner: String, val name: String) {

    val url: String get() = "https://github.com/$owner/$name"

    val issuesUrl: String get() = "$url/issues"

    /**
     * The bundled changelog files on the default branch, in the order of [languageTag], en and the file without a suffix.
     * zh-CN: 默认分支上内置的 CHANGELOG 文件, 顺序为 [languageTag], en 与无后缀的文件.
     */
    fun changelogUrls(languageTag: String): List<String> {
        val base = "https://raw.githubusercontent.com/$owner/$name/HEAD/app/src/main/assets/doc"
        return listOf("$base/CHANGELOG-$languageTag.md", "$base/CHANGELOG-en.md", "$base/CHANGELOG.md").distinct()
    }

    companion object {

        private val OWNER = Regex("""[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})""")
        private val NAME = Regex("""[A-Za-z0-9_.-]{1,100}""")

        // github.com/<owner>/<repo>/<kind>/..., the kind tells what the address points at.
        private val GITHUB_PATH = Regex("""^https?://(?:www\.)?github\.com/([^/?#]+)/([^/?#]+)(?:/([^/?#]+))?(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)
        private val RAW_PATH = Regex("""^https?://raw\.githubusercontent\.com/([^/?#]+)/([^/?#]+)/.*$""", RegexOption.IGNORE_CASE)

        /**
         * Repositories that host indexes or packages of other plugins, never a plugin's own repository: the third-party
         * index keeps the APKs of its plugins under `/raw/` (plugin-center P16.4).
         * zh-CN: 存放索引或其他插件安装包的仓库, 不是插件自己的仓库: 第三方索引把其插件的 APK 放在 `/raw/` 下 (plugin-center P16.4).
         */
        private val HOSTING_REPOSITORIES = setOf(
            "supermonster003/auto.js-sdk-plugins-garage",
            "supermonster003/autojs6-official-plugins-index",
        )

        fun of(owner: String?, name: String?): PluginGitHubRepository? {
            val o = owner?.trim().orEmpty()
            val n = name?.trim()?.removeSuffix(".git").orEmpty()
            if (!OWNER.matches(o) || !NAME.matches(n) || n == "." || n == "..") return null
            return PluginGitHubRepository(o, n)
        }

        /**
         * Reads the `repository` member of an index entry or of the cache: an object `{owner, name}` (org.json or a plain
         * map), a text `owner/name` or a GitHub address. Anything else is null.
         * zh-CN: 读取索引条目或缓存的 `repository` 成员: 对象 `{owner, name}` (org.json 或普通映射), 文本 `owner/name` 或 GitHub 地址. 其余为 null.
         */
        fun parse(value: Any?): PluginGitHubRepository? = when (value) {
            null, JSONObject.NULL -> null
            is JSONObject -> of(value.optString("owner"), value.optString("name"))
            is Map<*, *> -> of(value["owner"] as? String, value["name"] as? String)
            is String -> value.trim().let { text ->
                GITHUB_PATH.matchEntire(text)?.let { of(it.groupValues[1], it.groupValues[2]) }
                    ?: text.split('/').takeIf { it.size == 2 }?.let { (owner, name) -> of(owner, name) }
            }
            else -> null
        }

        /**
         * The repository of [entry]: its `repository`, otherwise the first one inferred from its releases (newest first):
         * a changelog address on GitHub (release page, file, or raw file) or an APK attached to a GitHub release. APKs
         * stored elsewhere in a repository (`/raw/`, as the third-party index does) say nothing about the plugin.
         *
         * zh-CN: [entry] 的仓库: 有 `repository` 时用它, 否则由发行条目 (从新到旧) 推断出的第一个: GitHub 上的更新日志地址 (发布页, 文件或原始文件),
         * 或附在 GitHub 发布上的 APK. 存放在仓库其他位置的 APK (`/raw/`, 第三方索引即如此) 与插件本身无关.
         */
        fun resolve(entry: PluginIndexEntry?): PluginGitHubRepository? {
            entry ?: return null
            entry.repository?.let { return it }
            return entry.releases.sortedByDescending { it.versionCode }.firstNotNullOfOrNull { release ->
                fromChangelogUrl(release.changelogUrl) ?: fromApkUrl(release.apkUrl)
            }
        }

        internal fun fromChangelogUrl(url: String?): PluginGitHubRepository? {
            val text = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val repository = GITHUB_PATH.matchEntire(text)
                ?.takeIf { it.groupValues[3].lowercase() in setOf("releases", "blob", "raw", "tree") }
                ?.let { of(it.groupValues[1], it.groupValues[2]) }
                ?: RAW_PATH.matchEntire(text)?.let { of(it.groupValues[1], it.groupValues[2]) }
            return repository?.takeUnless { it.isHosting() }
        }

        internal fun fromApkUrl(url: String?): PluginGitHubRepository? {
            val text = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val match = GITHUB_PATH.matchEntire(text) ?: return null
            if (!match.groupValues[3].equals("releases", ignoreCase = true) || !text.contains("/releases/download/", ignoreCase = true)) return null
            return of(match.groupValues[1], match.groupValues[2])?.takeUnless { it.isHosting() }
        }

        private fun PluginGitHubRepository.isHosting() = "${owner.lowercase()}/${name.lowercase()}" in HOSTING_REPOSITORIES
    }
}
