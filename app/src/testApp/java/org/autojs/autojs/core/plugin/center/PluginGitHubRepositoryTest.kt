package org.autojs.autojs.core.plugin.center

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The GitHub repository of a plugin (plugin-center T56): the index's `repository` in its forms, and the inference from the
 * releases of an entry without it, which never takes a repository that only hosts packages (the third-party index).
 * zh-CN: 插件的 GitHub 仓库 (plugin-center T56): 索引 `repository` 的各种写法, 以及条目没有该字段时由发行条目推断, 推断时不取只存放安装包的仓库 (第三方索引).
 */
class PluginGitHubRepositoryTest {

    private val maple = PluginGitHubRepository("SuperMonster003", "AutoJs6-Plugin-Three-Maple-Image")

    @Test
    fun repositoryMembersAreReadInTheirForms() {
        assertEquals(maple, PluginGitHubRepository.parse(JSONObject("""{"owner":"SuperMonster003","name":"AutoJs6-Plugin-Three-Maple-Image"}""")))
        assertEquals(maple, PluginGitHubRepository.parse(mapOf("owner" to "SuperMonster003", "name" to "AutoJs6-Plugin-Three-Maple-Image")))
        assertEquals(maple, PluginGitHubRepository.parse("SuperMonster003/AutoJs6-Plugin-Three-Maple-Image"))
        assertEquals(maple, PluginGitHubRepository.parse("https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Maple-Image.git"))
        for (bad in listOf(null, JSONObject.NULL, "", "no-slash", "a/b/c", mapOf("owner" to "x"), JSONObject("""{"owner":"-bad","name":"repo"}"""),
            JSONObject("""{"owner":"ok","name":".."}"""), 42)) {
            assertNull(bad.toString(), PluginGitHubRepository.parse(bad))
        }
    }

    @Test
    fun addressesFollowTheRepository() {
        assertEquals("https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Maple-Image", maple.url)
        assertEquals("https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Maple-Image/issues", maple.issuesUrl)
        val base = "https://raw.githubusercontent.com/SuperMonster003/AutoJs6-Plugin-Three-Maple-Image/HEAD/app/src/main/assets/doc"
        assertEquals(listOf("$base/CHANGELOG-zh-Hant-TW.md", "$base/CHANGELOG-en.md", "$base/CHANGELOG.md"), maple.changelogUrls("zh-Hant-TW"))
        assertEquals(listOf("$base/CHANGELOG-en.md", "$base/CHANGELOG.md"), maple.changelogUrls("en"))
    }

    @Test
    fun theIndexRepositoryWinsOverTheReleases() {
        val entry = PluginIndexEntry(
            packageName = "p", title = "P", repository = maple,
            releases = listOf(PluginIndexRelease("1.0.0", 1L, changelogUrl = "https://github.com/other/repo/releases/tag/v1.0.0")),
        )
        assertEquals(maple, PluginGitHubRepository.resolve(entry))
        assertNull(PluginGitHubRepository.resolve(null))
    }

    @Test
    fun theReleasesTellTheRepositoryOfAThirdPartyEntry() {
        fun entry(vararg releases: PluginIndexRelease) = PluginIndexEntry(packageName = "p", title = "P", releases = releases.toList(), source = PluginIndexSource.THIRD_PARTY)
        // The newest release with an address decides. zh-CN: 由带地址的最新发行条目决定.
        assertEquals(
            PluginGitHubRepository("someone", "plugin"),
            PluginGitHubRepository.resolve(entry(
                PluginIndexRelease("1.0.0", 1L, changelogUrl = "https://github.com/old/place/releases/tag/v1.0.0"),
                PluginIndexRelease("2.0.0", 2L, changelogUrl = "https://raw.githubusercontent.com/someone/plugin/main/CHANGELOG.md"),
            )),
        )
        assertEquals(
            PluginGitHubRepository("someone", "plugin"),
            PluginGitHubRepository.resolve(entry(PluginIndexRelease("1.0.0", 1L, apkUrl = "https://github.com/someone/plugin/releases/download/v1.0.0/p.apk"))),
        )
        assertEquals(
            PluginGitHubRepository("someone", "plugin"),
            PluginGitHubRepository.resolve(entry(PluginIndexRelease("1.0.0", 1L, changelogUrl = "https://github.com/someone/plugin/blob/main/CHANGELOG.md"))),
        )
    }

    @Test
    fun packagesHostedElsewhereSayNothingAboutTheRepository() {
        // The third-party index keeps the APKs of its plugins in its own repository (plugin-center P16.4).
        // zh-CN: 第三方索引把其插件的 APK 放在自己的仓库里 (plugin-center P16.4).
        val garage = "https://github.com/SuperMonster003/Auto.js-SDK-Plugins-Garage/raw/refs/heads/main/com.tony.websocket/websocket-plugin-1.0-buid-1.apk"
        val entry = PluginIndexEntry(
            packageName = "com.tony.websocket", title = "websocket-plugin", source = PluginIndexSource.THIRD_PARTY,
            releases = listOf(PluginIndexRelease("1.0", 1L, apkUrl = garage)),
        )
        assertNull(PluginGitHubRepository.resolve(entry))
        assertNull(PluginGitHubRepository.fromApkUrl("https://github.com/someone/plugin/raw/main/p.apk"))
        assertNull(PluginGitHubRepository.fromApkUrl("https://example.test/someone/plugin/releases/download/v1/p.apk"))
        assertNull(PluginGitHubRepository.fromApkUrl("https://github.com/SuperMonster003/Auto.js-SDK-Plugins-Garage/releases/download/v1/p.apk"))
        assertNull(PluginGitHubRepository.fromChangelogUrl("https://github.com/SuperMonster003/Auto.js-SDK-Plugins-Garage/raw/main/x/CHANGELOG.md"))
        assertNull(PluginGitHubRepository.fromChangelogUrl("https://github.com/someone/plugin/issues/3"))
        assertNull(PluginGitHubRepository.fromChangelogUrl("https://example.test/changelog.md"))
        assertNull(PluginGitHubRepository.fromChangelogUrl(null))
    }
}
