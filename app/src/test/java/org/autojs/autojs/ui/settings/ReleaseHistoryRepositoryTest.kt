package org.autojs.autojs.ui.settings

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.LocalSampleCandidate
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.LocalSampleSource
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.chooseLocalSample
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.parseFirstVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import kotlinx.coroutines.CancellationException
import java.util.Locale
import org.junit.Test

class ReleaseHistoryRepositoryTest {

    @Test
    fun `regional display locales map to the plugins localized changelog names`() {
        for ((locale, expected) in mapOf("zh-CN" to "zh-Hans", "zh-TW" to "zh-Hant-TW", "zh-HK" to "zh-Hant-HK", "zh-Hant" to "zh-Hant-TW", "en-US" to "en", "fr-CA" to "fr", "de-DE" to "en")) {
            assertEquals(expected, ReleaseHistoryRepository.languageTagForLocale(Locale.forLanguageTag(locale)))
        }
    }

    private fun md(version: String) = "# v$version\n\n###### 2026/09/18\n\n* `Fix` something"

    private fun cache(tag: String, version: String) = LocalSampleCandidate(LocalSampleSource.CACHE, tag, md(version))
    private fun asset(tag: String, version: String) = LocalSampleCandidate(LocalSampleSource.ASSET, tag, md(version))
    private fun fallback(version: String) = LocalSampleCandidate(LocalSampleSource.FALLBACK_ASSET, "en", md(version))

    @Test
    fun `newest version wins between the cache and the asset of the same language`() {
        val newerAsset = asset("zh-Hans", "6.8.0")
        assertSame(newerAsset, chooseLocalSample(listOf(cache("zh-Hans", "6.7.0"), newerAsset)))
        val newerCache = cache("zh-Hans", "6.8.1")
        assertSame(newerCache, chooseLocalSample(listOf(newerCache, asset("zh-Hans", "6.8.0"))))
    }

    @Test
    fun `same version keeps the cache like before`() {
        val sameCache = cache("en", "6.8.0")
        assertSame(sameCache, chooseLocalSample(listOf(sameCache, asset("en", "6.8.0"))))
    }

    @Test
    fun `pruned language falls back to its cache and then to the en asset`() {
        val cached = cache("zh-Hant-TW", "6.8.0")
        assertSame(cached, chooseLocalSample(listOf(cached, fallback("6.8.0"))))
        val en = fallback("6.8.0")
        assertSame(en, chooseLocalSample(listOf(en)))
        // An outdated cache loses to a newer bundled en asset.
        val newerEn = fallback("6.8.0")
        assertSame(newerEn, chooseLocalSample(listOf(cache("ja", "6.7.0"), newerEn)))
    }

    @Test
    fun `blank candidates are ignored and nothing yields null`() {
        val en = fallback("6.8.0")
        assertSame(en, chooseLocalSample(listOf(LocalSampleCandidate(LocalSampleSource.CACHE, "ru", "   "), en)))
        assertNull(chooseLocalSample(emptyList()))
        assertNull(chooseLocalSample(listOf(LocalSampleCandidate(LocalSampleSource.ASSET, "en", ""))))
    }

    @Test
    fun `first version is parsed from the first version heading`() {
        assertEquals("6.8.0", "intro\n# v6.8.0\n# v6.7.0".parseFirstVersion())
        assertEquals("6.8.0-beta1", "#  v6.8.0-beta1 \n".parseFirstVersion())
        assertEquals(ReleaseHistoryRepository.DEFAULT_VERSION_NAME, "no heading".parseFirstVersion())
        assertEquals(ReleaseHistoryRepository.DEFAULT_VERSION_NAME, (null as String?).parseFirstVersion())
        assertEquals("6.8.0-beta1", fallback("6.8.0-beta1").latestVersion)
    }

    @Test
    fun `maps a GitHub release page to localized and fallback changelog files`() {
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/example/plugin/HEAD/app/src/main/assets/doc/CHANGELOG-zh-Hans.md",
                "https://raw.githubusercontent.com/example/plugin/HEAD/app/src/main/assets/doc/CHANGELOG-en.md",
                "https://raw.githubusercontent.com/example/plugin/HEAD/app/src/main/assets/doc/CHANGELOG.md",
            ),
            ReleaseHistoryRepository.pluginChangelogContentUrls(
                "https://github.com/example/plugin/releases/tag/v1.2.3",
                "zh-Hans",
            ),
        )
    }

    @Test
    fun `maps a GitHub blob URL directly to raw content`() {
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/example/plugin/main/CHANGELOG-en.md",
                "https://raw.githubusercontent.com/example/plugin/main/CHANGELOG.md",
            ),
            ReleaseHistoryRepository.pluginChangelogContentUrls(
                "https://github.com/example/plugin/blob/main/CHANGELOG.md?plain=1",
                "en",
            ),
        )
    }

    @Test
    fun `parses inline plugin release notes as one release`() = runBlocking {
        val items = ReleaseHistoryRepository.parseMarkdownFlow(
            "# v1.2.3\n\n* `Improvement` Keep release history inside the app",
        ).toList()

        assertEquals(1, items.size)
        assertEquals("v1.2.3", items.single().version)
        assertEquals(
            listOf("* `Improvement` Keep release history inside the app"),
            items.single().lines,
        )
    }

    @Test
    fun `plugin h2 versions preserve paragraphs lists indentation and code fences`() = runBlocking {
        val markdown = """
            # Release history

            ## v1.2.4

            ###### 2026/11/04

            A **formatted** paragraph.

            - A list item
              with a continuation
            + Another item
            1. Numbered item

            ```markdown
            # v9.9.9
            ###### 1999/01/01
            ```

            ## v1.2.3

            * `Fix` Previous version
        """.trimIndent()
        val items = ReleaseHistoryRepository.parseMarkdownFlow(markdown).toList()
        assertEquals(listOf("v1.2.4", "v1.2.3"), items.map { it.version })
        assertEquals("2026/11/04", items[0].date)
        assertEquals("", items[1].date)
        assertTrue(items[0].lines.contains("  with a continuation"))
        assertTrue(items[0].lines.contains("# v9.9.9"))
        assertTrue(items[0].lines.contains("A **formatted** paragraph."))
        assertEquals(listOf("* `Fix` Previous version"), items[1].lines)
    }

    @Test
    fun `history does not drop releases after the flow buffer fills`() = runBlocking {
        val items = ReleaseHistoryRepository.parseMarkdownFlow(
            (200 downTo 1).joinToString("\n") { "## v1.0.$it\n\n- Entry $it\n" },
        ).toList()
        assertEquals(200, items.size)
        assertEquals("v1.0.1", items.last().version)
        assertTrue(items.all { it.lines.isNotEmpty() })
    }

    @Test
    fun `localized notes take precedence over English inline notes and select the offered version`() = runBlocking {
        val requested = mutableListOf<String>()
        val repo = ReleaseHistoryRepository { url ->
            requested += url
            "# History\n## v1.2.5\n- Future release\n## v1.2.4\n* `优化` 图标\n## v1.2.3\n- Older release"
        }
        assertEquals("* `优化` 图标", repo.loadPluginReleaseNotes(
            "https://github.com/example/plugin/releases/tag/v1.2.4", "zh-Hans", "1.2.4", "English fallback",
        ))
        assertEquals(1, requested.size)
        assertTrue(requested.single().endsWith("CHANGELOG-zh-Hans.md"))
    }

    @Test
    fun `missing translation or missing target version falls back to English before inline notes`() = runBlocking {
        for (localized in listOf<String?>(null, "## v1.2.3\n- Older only")) {
            val requested = mutableListOf<String>()
            val repo = ReleaseHistoryRepository { url ->
                requested += url
                if (url.endsWith("CHANGELOG-fr.md")) localized ?: error("404")
                else "## v1.2.4\n- English changelog"
            }
            assertEquals("- English changelog", repo.loadPluginReleaseNotes(
                "https://github.com/example/plugin/releases/latest", "fr", "v1.2.4 (35)", "Inline fallback",
            ))
            assertEquals(2, requested.size)
            assertTrue(requested.last().endsWith("CHANGELOG-en.md"))
        }
    }

    @Test
    fun `offline fallback retains full Markdown instead of an empty release`() = runBlocking {
        val fallback = "Release **1.2.4**\n\n- Improve icons\n\nSee [details](https://example.test)."
        val repo = ReleaseHistoryRepository { error("offline") }
        assertEquals(fallback, repo.loadPluginReleaseNotes("https://example.test/notes.md", "zh-Hans", "1.2.4", fallback))
        val item = ReleaseHistoryRepository.inlinePluginRelease("1.2.4 (35)", fallback)
        assertEquals("v1.2.4", item.version)
        assertEquals(fallback, item.lines.joinToString("\n"))
        assertNull(repo.loadPluginReleaseNotes(null, "en", "1.2.4", null))
    }

    @Test
    fun `emphasized date lines of older plugin changelogs become the release date`() = runBlocking {
        // APK Inspector, File Inspector, 3-Color Picker and 3-Stack Archive (plugin-center T54).
        val markdown = """
            # 版本记录

            ## v1.2.4

            _2026/11/17_

            - `优化` 插件图标重新设计

            ## v1.2.3

            *2026-11-07*
            - `修复` 菜单文字
            - `修复` 日期 _2026/01/01_ 写在条目里

            ## v1.2.2

            - `优化` 没有日期
            _2026/10/05_
        """.trimIndent()
        val items = ReleaseHistoryRepository.parseMarkdownFlow(markdown).toList()
        assertEquals(listOf("v1.2.4", "v1.2.3", "v1.2.2"), items.map { it.version })
        assertEquals(listOf("2026/11/17", "2026-11-07", ""), items.map { it.date })
        assertEquals(listOf("- `优化` 插件图标重新设计"), items[0].lines)
        assertEquals(listOf("- `修复` 菜单文字", "- `修复` 日期 _2026/01/01_ 写在条目里"), items[1].lines)
        // A date line after the first entry stays in the body. zh-CN: 第一个条目之后的日期行仍属正文.
        assertEquals(listOf("- `优化` 没有日期", "_2026/10/05_"), items[2].lines)
        // Mismatched marks are not a date. zh-CN: 首尾标记不一致时不是日期.
        val mixed = ReleaseHistoryRepository.parseMarkdownFlow("## v1.0.0\n_2026/01/01*\n- entry").toList().single()
        assertEquals("", mixed.date)
        assertEquals(listOf("_2026/01/01*", "- entry"), mixed.lines)
    }

    @Test
    fun `bundled plugin changelogs are tried in the current language then en then without a suffix`() = runBlocking {
        assertEquals(
            listOf("doc/CHANGELOG-zh-Hans.md", "doc/CHANGELOG-en.md", "doc/CHANGELOG.md"),
            ReleaseHistoryRepository.pluginBundledChangelogPaths("zh-Hans"),
        )
        assertEquals(listOf("doc/CHANGELOG-en.md", "doc/CHANGELOG.md"), ReleaseHistoryRepository.pluginBundledChangelogPaths("en"))

        val files = mapOf(
            "doc/CHANGELOG-ja.md" to "# リリース履歴\n\n(no versions)",
            "doc/CHANGELOG-en.md" to "## v2.0.0\n\n###### 2026/11/01\n\n* `Feature` Everything",
        )
        val read = mutableListOf<String>()
        val (path, items) = checkNotNull(ReleaseHistoryRepository.readPluginBundledReleaseHistory("ja") { read += it; files[it] })
        // A file without any version falls through to the next one. zh-CN: 没有版本的文件让位于下一个文件.
        assertEquals("doc/CHANGELOG-en.md", path)
        assertEquals(listOf("doc/CHANGELOG-ja.md", "doc/CHANGELOG-en.md"), read)
        assertEquals("v2.0.0", items.single().version)
        assertEquals("2026/11/01", items.single().date)

        assertNull(ReleaseHistoryRepository.readPluginBundledReleaseHistory("fr") { null })
        assertNull(ReleaseHistoryRepository.readPluginBundledReleaseHistory("fr") { error("not installed") })
    }

    @Test(expected = CancellationException::class)
    fun `closing a dialog cancels loading instead of continuing through fallbacks`() {
        runBlocking {
            ReleaseHistoryRepository { throw CancellationException() }.loadPluginReleaseNotes(
                "https://github.com/example/plugin/releases/latest", "en", "1.2.4", "fallback",
            )
        }
    }
}
