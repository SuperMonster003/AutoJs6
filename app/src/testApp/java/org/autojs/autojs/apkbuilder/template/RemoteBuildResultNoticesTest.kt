package org.autojs.autojs.apkbuilder.template

import org.autojs.autojs.apkbuilder.template.RemoteBuildResultNotices.Notice
import org.junit.Assert.assertEquals
import org.junit.Test

/** The content fields of a successful remote build result (docs/inrt-slim/ROADMAP.md D27). */
class RemoteBuildResultNoticesTest {

    @Test
    fun missingOrEmptyFieldsShowNothing() {
        assertEquals(emptyList<Notice>(), RemoteBuildResultNotices.of(ignoredLocales = null, dexCompilerAddonMissing = false))
        assertEquals(emptyList<Notice>(), RemoteBuildResultNotices.of(ignoredLocales = emptyList(), dexCompilerAddonMissing = false))
        assertEquals(emptyList<Notice>(), RemoteBuildResultNotices.parse(null))
    }

    @Test
    fun theAddOnComesFirstAndTheLocalesKeepTheirOrder() {
        assertEquals(
            listOf(Notice.DexCompilerAddonMissing, Notice.IgnoredLocales(listOf("pt", "zh-Hant-MO"))),
            RemoteBuildResultNotices.of(ignoredLocales = listOf("pt", "zh-Hant-MO"), dexCompilerAddonMissing = true),
        )
        assertEquals(
            listOf(Notice.DexCompilerAddonMissing),
            RemoteBuildResultNotices.of(ignoredLocales = emptyList(), dexCompilerAddonMissing = true),
        )
    }

    @Test
    fun tagsThatAreBlankRepeatedOrNotLanguageTagsAreLeftOut() {
        assertEquals(
            listOf(Notice.IgnoredLocales(listOf("pt", "de-CH"))),
            RemoteBuildResultNotices.of(
                ignoredLocales = listOf(" pt ", "", null, "pt", "de-CH", "<b>x</b>", "a".repeat(9), "en, fr"),
                dexCompilerAddonMissing = false,
            ),
        )
        assertEquals(
            emptyList<Notice>(),
            RemoteBuildResultNotices.of(ignoredLocales = listOf(" ", "\n"), dexCompilerAddonMissing = false),
        )
    }

    @Test
    fun atMostTheLimitOfLocalesIsListed() {
        val tags = (1..RemoteBuildResultNotices.MAX_IGNORED_LOCALES + 10).map { "x$it" }
        val notice = RemoteBuildResultNotices.of(ignoredLocales = tags, dexCompilerAddonMissing = false).single()
        assertEquals(tags.take(RemoteBuildResultNotices.MAX_IGNORED_LOCALES), (notice as Notice.IgnoredLocales).tags)
    }
}
