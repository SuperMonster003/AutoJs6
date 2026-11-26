package org.autojs.autojs.core.plugin.center.update

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
