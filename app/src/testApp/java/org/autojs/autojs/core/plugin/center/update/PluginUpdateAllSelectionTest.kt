package org.autojs.autojs.core.plugin.center.update

import org.autojs.autojs.core.plugin.center.PluginAbiChoicePolicy
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIndexRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P5.3 (D8, D15, T15): the checklist of "Update all" opens with every update that fits ticked, the plugins
 * that are switched off included, lists the ones that may not fit apart and unticked, and sums what is ticked.
 * zh-CN: plugin-center P5.3 (D8, D15, T15): "全部更新" 清单打开时勾选所有适用的更新 (包括已关闭的插件), 可能不适用的单独列出且不勾选, 并合计所勾选的.
 */
class PluginUpdateAllSelectionTest {

    private fun updatable(name: String, size: Long?, enabled: Boolean = true, abis: List<String>? = null) = PluginCenterItem(
        title = name, packageName = "org.example.$name", versionName = "1.0", versionCode = 10L, isInstalled = true,
        updatableVersionName = "2.0", updatableVersionCode = 20L, updatableApkUrl = "https://example.com/$name-20.apk",
        updatableApkSha256 = "a".repeat(64), updatableApkSizeBytes = size, supportedAbis = abis, isEnabled = enabled,
    )

    private val entries = PluginUpdatableSet.of(
        listOf(
            updatable("alpha", 1_000L),
            updatable("bravo", 2_000L, enabled = false),
            updatable("charlie", 4_000L, abis = listOf("x86_64")),
            updatable("delta", null),
        ),
        { true }, listOf("arm64-v8a"), 4096L,
    )

    @Test
    fun itOpensWithTheFittingUpdatesTickedAndTheOthersApart() {
        val selection = PluginUpdateAllSelection(entries)
        assertEquals(listOf("alpha", "bravo", "delta"), selection.fitting.map { it.title })
        assertEquals(listOf("charlie"), selection.incompatible.map { it.title })
        assertEquals(listOf("alpha", "bravo", "delta"), selection.selectedEntries.map { it.title })
        assertTrue("A plugin that is off is ticked and the note shows (D15)", selection.hasSwitchedOffSelected)
        assertEquals(PluginUpdatableSet.Summary(3, 3_000L, 1), selection.summary)
        assertEquals(0, selection.incompatibleSelectedCount)
    }

    @Test
    fun togglingChangesTheTickedEntriesTheTotalAndTheNote() {
        val selection = PluginUpdateAllSelection(entries)
        assertFalse(selection.toggle("org.example.bravo"))
        assertFalse(selection.hasSwitchedOffSelected)
        assertTrue(selection.toggle("org.example.charlie"))
        assertEquals(1, selection.incompatibleSelectedCount)
        assertEquals(listOf("alpha", "charlie", "delta"), selection.selectedEntries.map { it.title })
        assertEquals(PluginUpdatableSet.Summary(3, 5_000L, 1), selection.summary)
        assertFalse("An unknown package is ignored", selection.toggle("org.example.unknown"))
        listOf("alpha", "charlie", "delta").forEach { selection.toggle("org.example.$it") }
        assertTrue(selection.summary.isEmpty)
    }

    @Test
    fun theBatchUpdateOfASelectionTicksOnlyTheSelectedFittingUpdates() {
        // plugin-center P25 (T129): the same checklist, with only the selected plugins ticked; an incompatible one stays unticked.
        // zh-CN: plugin-center P25 (T129): 同一份清单, 只勾选所选插件; 可能不适用的仍不勾选.
        val selection = PluginUpdateAllSelection(entries, preselected = setOf("org.example.bravo", "org.example.charlie"))
        assertEquals(listOf("alpha", "bravo", "delta"), selection.fitting.map { it.title })
        assertEquals(listOf("bravo"), selection.selectedEntries.map { it.title })
        assertEquals(PluginUpdatableSet.Summary(1, 2_000L, 0), selection.summary)
        assertTrue(selection.toggle("org.example.alpha"))
        assertEquals(listOf("alpha", "bravo"), selection.selectedEntries.map { it.title })
    }

    /**
     * [item] whose remembered ABI fell back in its update ([missing] = the ABI the new version lacks), or did not ([missing] = null).
     * zh-CN: 记住的 ABI 在其更新中回落 ([missing] 为新版本缺少的 ABI) 或未回落 ([missing] 为 null) 的 [item].
     */
    private fun choosing(item: PluginCenterItem, missing: String?) = item.copy(
        abiChoiceRelease = PluginIndexRelease(
            versionName = "2.0", versionCode = item.updatableVersionCode!!, apkUrl = item.updatableApkUrl, abiChoiceMissing = missing,
        ),
    )

    private fun selectionOf(vararg items: PluginCenterItem) = PluginUpdateAllSelection(PluginUpdatableSet.of(items.toList(), { true }, listOf("arm64-v8a"), 4096L))

    @Test
    fun theSummaryOfFallbacksIsEmptyWhenNoRememberedAbiFellBack() {
        // feedback-680 P31.7 (Q179 = C): no fallback, no summary; a remembered ABI that the update has is not one.
        // zh-CN: feedback-680 P31.7 (Q179 = C): 没有回落就没有汇总; 更新里有记住的 ABI 时不算回落.
        assertTrue(PluginUpdateAllSelection(entries).abiFallbacks.isEmpty())
        assertTrue(selectionOf(choosing(updatable("alpha", 1_000L), null), updatable("bravo", 2_000L)).abiFallbacks.isEmpty())
    }

    @Test
    fun theSummaryListsTheOnePluginWhoseRememberedAbiFellBack() {
        val selection = selectionOf(updatable("alpha", 1_000L), choosing(updatable("bravo", 2_000L), "x86"), updatable("charlie", 4_000L))
        assertEquals(listOf("bravo"), selection.abiFallbacks.map { it.title })
        // The summary only informs: the plugin stays ticked like the others. zh-CN: 汇总只作说明: 该插件和其他插件一样保持勾选.
        assertEquals(listOf("alpha", "bravo", "charlie"), selection.selectedEntries.map { it.title })
    }

    @Test
    fun theSummaryListsEveryFallbackInTheOrderOfTheChecklistTickedOrNot() {
        val selection = selectionOf(
            choosing(updatable("alpha", 1_000L, abis = listOf("x86_64")), "x86"),
            choosing(updatable("bravo", 2_000L, enabled = false), "armeabi-v7a"),
            updatable("charlie", 4_000L),
            choosing(updatable("delta", 8_000L), "universal"),
        )
        // The fitting ones first, then the group that may not fit, unticked. zh-CN: 先是适用的, 再是可能不适用的组 (未勾选).
        assertEquals(listOf("bravo", "delta", "alpha"), selection.abiFallbacks.map { it.title })
        assertFalse(selection.isSelected("org.example.alpha"))
        assertFalse(selection.toggle("org.example.bravo"))
        assertEquals("Unticking changes nothing in the summary", listOf("bravo", "delta", "alpha"), selection.abiFallbacks.map { it.title })
    }

    @Test
    fun aChoiceForAnotherReleaseIsNoFallbackOfTheUpdate() {
        // The selector targets another version (or package) than the update, so the update does not fall back.
        // zh-CN: 选择器面向的版本 (或安装包) 不是该更新, 该更新不算回落.
        val alpha = choosing(updatable("alpha", 1_000L), "x86")
        val otherVersion = alpha.copy(abiChoiceRelease = alpha.abiChoiceRelease!!.copy(versionCode = 10L))
        val otherPackage = alpha.copy(abiChoiceRelease = alpha.abiChoiceRelease.copy(apkUrl = "https://example.com/alpha-20-x86_64.apk"))
        val noUpdate = alpha.copy(updatableVersionCode = null)
        assertTrue(selectionOf(otherVersion, otherPackage).abiFallbacks.isEmpty())
        assertNull(PluginAbiChoicePolicy.updateFallbackOf(noUpdate))
        assertEquals(alpha.abiChoiceRelease, PluginAbiChoicePolicy.updateFallbackOf(alpha))
    }
}
