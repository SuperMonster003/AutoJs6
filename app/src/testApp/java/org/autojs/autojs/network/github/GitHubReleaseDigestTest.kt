package org.autojs.autojs.network.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The `digest` of release assets (plugin-center P11.1, T21) on two real answers of the GitHub API, saved unchanged on
 * 2026-11-16: `GET /repos/SuperMonster003/AutoJs6/releases/latest` (v6.8.0, every asset has `sha256:...`) and
 * `GET /repos/SuperMonster003/AutoJs6/releases/tags/v6.6.4` (uploaded before GitHub added the field: `"digest": null`).
 *
 * zh-CN: 发布资产的 `digest` (plugin-center P11.1, T21), 用 2026-11-16 原样保存的两份 GitHub API 真实响应测试: v6.8.0 (latest, 每个资产都有
 * `sha256:...`) 与 v6.6.4 (在 GitHub 增加该字段之前上传, `"digest": null`).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class GitHubReleaseDigestTest {

    private fun release(name: String): GitHubRelease {
        val resource = GitHubReleaseDigestTest::class.java.classLoader!!.getResource("github/$name")
        assertNotNull("Missing test resource github/$name", resource)
        return GitHubReleaseParser.parseRelease(resource!!.readText())
    }

    @Test
    fun `assets of a release with digests give their SHA-256 as the expected value and key`() {
        val release = release("release-v6.8.0.json")
        assertEquals("v6.8.0", release.tagName)
        assertEquals(5, release.assets.size)
        assertTrue(release.assets.all { it.sha256 != null && it.digest!!.startsWith("sha256:") })

        val x86_64 = release.assets.single { it.name == "autojs6-v6.8.0-x86_64-b9726f1e.apk" }
        assertEquals(36_510_786L, x86_64.size)
        assertEquals("sha256:9dd3b0c38f4dcbea828fe464ad19d5e4a5a6697b928848a691d317ba81b6e3a7", x86_64.digest)
        // The digest was checked against the downloaded asset on 2026-11-16 (appendix B).
        // zh-CN: 该 digest 已于 2026-11-16 与下载的资产核对 (附录 B).
        assertEquals("9dd3b0c38f4dcbea828fe464ad19d5e4a5a6697b928848a691d317ba81b6e3a7", x86_64.sha256)

        val picked = GitHubReleaseAssetPicker.pick(release.assets, listOf("x86_64", "x86", "universal"))!!
        assertEquals(x86_64, picked.asset)
    }

    @Test
    fun `assets uploaded before digests existed have none and fall back to the URL key`() {
        val release = release("release-v6.6.4.json")
        assertEquals("v6.6.4", release.tagName)
        assertEquals(6, release.assets.size)
        release.assets.forEach { asset ->
            assertNull(asset.name, asset.digest)
            assertNull(asset.name, asset.sha256)
            assertTrue(asset.name, asset.size > 0)
            assertNotNull(asset.name, asset.browserDownloadUrl)
        }
    }

    @Test
    fun `only a well formed SHA-256 digest counts`() {
        fun asset(digest: String?) = GitHubReleaseAsset("a.apk", 1L, "https://example.com/a.apk", digest)
        val hex = "9DD3B0C38F4DCBEA828FE464AD19D5E4A5A6697B928848A691D317BA81B6E3A7"
        assertEquals(hex.lowercase(), asset("sha256:$hex").sha256)
        assertEquals(hex.lowercase(), asset(" SHA256:$hex ").sha256)
        assertNull(asset(null).sha256)
        assertNull(asset("").sha256)
        assertNull(asset("sha512:$hex$hex").sha256)
        assertNull(asset("sha256:${hex.dropLast(1)}").sha256)
        assertNull(asset(hex).sha256)

        val parsed = GitHubReleaseParser.parseRelease(
            """{"tag_name": "v1", "assets": [{"name": "a.apk", "size": 1, "digest": null}, {"name": "b.apk", "size": 2, "digest": ""}]}""",
        )
        assertNull(parsed.assets[0].digest)
        assertNull(parsed.assets[1].digest)
    }
}
