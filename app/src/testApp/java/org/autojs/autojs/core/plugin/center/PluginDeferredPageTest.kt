package org.autojs.autojs.core.plugin.center

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The "Deferred plugins" page (plugin-center P23.2): what each row says beyond its index entry, how the menu item counts and
 * when it is enabled, and that the page shows every deferred entry without the chips of the categories.
 * zh-CN: "暂缓的插件" 页面 (plugin-center P23.2): 每一行在索引条目之外说明的内容, 菜单项的计数与可用条件, 以及页面显示全部暂缓条目且没有分类标签行.
 */
class PluginDeferredPageTest {

    private fun entry(packageName: String, requires: Long?, vararg versionCodes: Long, matrix: Boolean = false) = PluginIndexEntry(
        packageName = packageName, title = packageName, requiresHostVersion = requires,
        releases = versionCodes.map { PluginIndexRelease("v$it", it, compatibilityMatrixMatched = matrix) },
    )

    @Test
    fun rowsNameTheRequirementAndTheInstalledVersion() {
        val rows = PluginDeferredPage.rowsOf(
            listOf(entry("b", 6641L, 14L), entry("c", 6643L, 89L, 90L), entry("m", 6641L, 3L, matrix = true), entry("n", null, 1L)),
        ) { packageName -> "1.0.0 (14)".takeIf { packageName == "b" } }
        assertEquals(PluginDeferredPage.Row(6641L, "1.0.0 (14)"), rows["b"])
        assertEquals(PluginDeferredPage.Row(6643L, null), rows["c"])
        // A release the compatibility matrix matched, or an entry without a requirement, names none (PluginHostRequirementPolicy).
        assertEquals(PluginDeferredPage.Row(null, null), rows["m"])
        assertEquals(PluginDeferredPage.Row(null, null), rows["n"])
    }

    @Test
    fun theMenuItemCountsTheDeferredPluginsThatAreNotHidden() {
        assertNull(PluginDeferredPage.countOf(null) { false })
        val cached = PluginIndexRepository.CachedDeferred(
            entries = listOf(entry("b", 6641L, 14L), entry("c", 6641L, 90L), entry("b", 6641L, 14L), entry("hidden", 6641L, 1L)),
            publishedHost = PluginIndexPublishedHost("6.8.0", 6640L),
        )
        assertEquals(2, PluginDeferredPage.countOf(cached) { it == "hidden" })
        assertEquals(0, PluginDeferredPage.countOf(PluginIndexRepository.CachedDeferred(emptyList(), null)) { false })

        // "Deferred plugins (N)" is disabled at 0 like "Update all (N)", and enabled without a number while unknown (Q205).
        assertTrue(PluginDeferredPage.isMenuEnabled(null))
        assertFalse(PluginDeferredPage.isMenuEnabled(0))
        assertTrue(PluginDeferredPage.isMenuEnabled(6))
    }

    @Test
    fun thePageShowsEveryDeferredEntryWithoutCategoryChips() {
        for (featured in listOf(true, false)) {
            for (installed in listOf(true, false)) {
                assertTrue(PluginVariantDisplayPolicy.shouldDisplay(featured, installed, PluginVariantDisplayMode.DEFERRED))
            }
        }
        assertFalse(
            org.autojs.autojs.core.plugin.center.category.PluginCenterCategoryPolicy.isShownFor(PluginIndexSource.OFFICIAL, PluginVariantDisplayMode.DEFERRED),
        )
    }
}
