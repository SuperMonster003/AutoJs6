package org.autojs.autojs.ui.settings

import org.autojs.autojs.core.plugin.center.PluginGitHubRepository
import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.core.plugin.center.PluginIndexRelease
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The online changelog addresses of a plugin opened by its package name (plugin-center T55): from the index's
 * `repository`, otherwise from a changelog address of its releases, otherwise from a repository inferred from its packages;
 * none without an entry. A plugin is available with a bundled changelog or an online address.
 * zh-CN: 按包名打开插件时的在线更新日志地址 (plugin-center T55): 来自索引的 `repository`; 没有时来自其发行条目的更新日志地址; 再没有时来自由安装包地址推断的仓库;
 * 没有条目时为空. 有内置更新日志或在线地址的插件即为可用.
 */
class PluginReleaseHistorySourcesTest {

    private fun raw(owner: String, name: String, file: String) =
        "https://raw.githubusercontent.com/$owner/$name/HEAD/app/src/main/assets/doc/$file"

    @Test
    fun theRepositoryGivesTheChangelogFilesOfTheDefaultBranch() {
        val entry = PluginIndexEntry(
            packageName = "p", title = "P", repository = PluginGitHubRepository("SuperMonster003", "AutoJs6-Plugin-APK-Inspector"),
            releases = listOf(PluginIndexRelease("1.2.4", 9L, changelogUrl = "https://github.com/elsewhere/repo/releases/tag/v1.2.4")),
        )
        assertEquals(
            listOf(
                raw("SuperMonster003", "AutoJs6-Plugin-APK-Inspector", "CHANGELOG-ja.md"),
                raw("SuperMonster003", "AutoJs6-Plugin-APK-Inspector", "CHANGELOG-en.md"),
                raw("SuperMonster003", "AutoJs6-Plugin-APK-Inspector", "CHANGELOG.md"),
            ),
            PluginReleaseHistorySources.onlineUrls(entry, "ja"),
        )
    }

    @Test
    fun withoutARepositoryTheNewestChangelogAddressIsConverted() {
        val entry = PluginIndexEntry(
            packageName = "p", title = "P", source = PluginIndexSource.THIRD_PARTY,
            releases = listOf(
                PluginIndexRelease("1.0.0", 1L, changelogUrl = "https://github.com/someone/old/releases/tag/v1.0.0"),
                PluginIndexRelease("1.1.0", 2L, changelogUrl = "https://github.com/someone/plugin/releases/tag/v1.1.0"),
                PluginIndexRelease("1.2.0", 3L),
            ),
        )
        assertEquals(
            listOf(raw("someone", "plugin", "CHANGELOG-en.md"), raw("someone", "plugin", "CHANGELOG.md")),
            PluginReleaseHistorySources.onlineUrls(entry, "en"),
        )
        // A changelog file elsewhere is used as it is, with its language siblings first.
        // zh-CN: 其他位置的更新日志文件按原样使用, 先尝试其同目录的语言版本.
        val file = entry.copy(releases = listOf(PluginIndexRelease("1.0.0", 1L, changelogUrl = "https://example.test/doc/CHANGELOG.md")))
        assertEquals(
            listOf("https://example.test/doc/CHANGELOG-fr.md", "https://example.test/doc/CHANGELOG-en.md", "https://example.test/doc/CHANGELOG.md"),
            PluginReleaseHistorySources.onlineUrls(file, "fr"),
        )
    }

    @Test
    fun aGitHubReleasePackageNamesTheRepositoryAndHostedPackagesDoNot() {
        val released = PluginIndexEntry(
            packageName = "p", title = "P", source = PluginIndexSource.THIRD_PARTY,
            releases = listOf(PluginIndexRelease("1.0.0", 1L, apkUrl = "https://github.com/someone/plugin/releases/download/v1.0.0/p.apk")),
        )
        assertEquals(raw("someone", "plugin", "CHANGELOG-en.md"), PluginReleaseHistorySources.onlineUrls(released, "en").first())
        val hosted = released.copy(releases = listOf(PluginIndexRelease("1.0", 1L, apkUrl = "https://github.com/SuperMonster003/Auto.js-SDK-Plugins-Garage/raw/refs/heads/main/p/p.apk")))
        assertEquals(emptyList<String>(), PluginReleaseHistorySources.onlineUrls(hosted, "en"))
        assertEquals(emptyList<String>(), PluginReleaseHistorySources.onlineUrls(null, "en"))
    }

    @Test
    fun aBundledChangelogOrAnOnlineAddressMakesItAvailable() {
        assertTrue(PluginReleaseHistorySources.Source("p", "doc/CHANGELOG-en.md", emptyList()).isAvailable)
        assertTrue(PluginReleaseHistorySources.Source("p", null, listOf("https://example.test/CHANGELOG.md")).isAvailable)
        assertFalse(PluginReleaseHistorySources.Source("p", null, emptyList()).isAvailable)
    }
}
