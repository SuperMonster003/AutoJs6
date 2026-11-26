package org.autojs.autojs.core.plugin.center.category

import androidx.lifecycle.SavedStateHandle
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginVariantDisplayMode
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.IMAGE
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.LIBRARY
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.OTHERS
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.RUNTIME
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.TOOLS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginCenterCategoryPolicyTest {

    private val rows = listOf(
        row("mcp.server"), // TOOLS
        row("opencv"), // IMAGE
        row("nodejs"), // RUNTIME
        row("mlkitocr"), // IMAGE
        row("com.example.thirdparty", source = PluginIndexSource.THIRD_PARTY), // OTHERS
        row("lua.runtime"), // RUNTIME
        row("paddleocr.v5"), // IMAGE
        row("java.libraries"), // LIBRARY
    )

    @Test
    fun chipsAreAllThenTheCategoriesWithRowsInCatalogOrderWithCounts() {
        val chips = PluginCenterCategoryPolicy.chips(rows, selected = null, hasRows = true)
        assertEquals(
            listOf(null to 8, RUNTIME to 2, LIBRARY to 1, IMAGE to 3, TOOLS to 1, OTHERS to 1),
            chips.map { it.category to it.count },
        )
        assertEquals(listOf(true, false, false, false, false, false), chips.map { it.isSelected })
    }

    @Test
    fun theOrderFollowsTheCategoryEnumWithoutAFixedNumberOfChips() {
        // One row per category: every category of the enum gets a chip, so a category added later needs no change here.
        // zh-CN: 每个分类一行: 枚举中的每个分类都有标签, 以后新增的分类无需修改此处.
        val oneEach = PluginInstallWizardCategory.entries.map { category -> row(category.name, category = category) }
        val chips = PluginCenterCategoryPolicy.chips(oneEach, selected = null, hasRows = true) { it.category() }
        assertEquals(listOf<PluginInstallWizardCategory?>(null) + PluginInstallWizardCategory.entries, chips.map { it.category })
        assertEquals(OTHERS, chips.last().category)
    }

    @Test
    fun countsFollowTheRowsThatPassedTheSearchAndAnEmptiedChoiceStaysWithZero() {
        val searched = rows.filter { it.packageName.endsWith("ocr") || it.packageName.endsWith("opencv") }
        val chips = PluginCenterCategoryPolicy.chips(searched, selected = RUNTIME, hasRows = true)
        assertEquals(listOf(null to 2, RUNTIME to 0, IMAGE to 2), chips.map { it.category to it.count })
        assertEquals(RUNTIME, chips.single { it.isSelected }.category)
    }

    @Test
    fun withoutRowsOnlyAllOrTheKeptChoiceIsShownWithoutNumbers() {
        assertEquals(
            listOf(PluginCenterCategoryChip(null, null, true)),
            PluginCenterCategoryPolicy.chips(emptyList(), selected = null, hasRows = false),
        )
        assertEquals(
            listOf(PluginCenterCategoryChip(null, null, false), PluginCenterCategoryChip(IMAGE, null, true)),
            PluginCenterCategoryPolicy.chips(emptyList(), selected = IMAGE, hasRows = false),
        )
    }

    @Test
    fun filterKeepsTheChosenCategoryAndRetainedRows() {
        assertEquals(rows, PluginCenterCategoryPolicy.filter(rows, selected = null, isRetained = { false }))
        assertEquals(
            listOf("opencv", "mlkitocr", "paddleocr.v5"),
            PluginCenterCategoryPolicy.filter(rows, selected = IMAGE, isRetained = { false }).map { it.title },
        )
        assertEquals(
            listOf("mcp.server", "opencv", "mlkitocr", "paddleocr.v5"),
            PluginCenterCategoryPolicy.filter(rows, selected = IMAGE, isRetained = { it == PREFIX + "mcp.server" }).map { it.title },
        )
    }

    @Test
    fun theRowIsShownOnTheHomeListAndTheOfficialLibraryOnly() {
        assertTrue(PluginCenterCategoryPolicy.isShownFor(null, PluginVariantDisplayMode.STANDARD))
        assertTrue(PluginCenterCategoryPolicy.isShownFor(PluginIndexSource.OFFICIAL, PluginVariantDisplayMode.STANDARD))
        assertFalse(PluginCenterCategoryPolicy.isShownFor(PluginIndexSource.THIRD_PARTY, PluginVariantDisplayMode.STANDARD))
        assertFalse(PluginCenterCategoryPolicy.isShownFor(PluginIndexSource.OFFICIAL, PluginVariantDisplayMode.ADDITIONAL_ONLY))
    }

    @Test
    fun theSelectionLivesInTheSavedStateOfTheHostingActivity() {
        val handle = SavedStateHandle()
        val selection = PluginCenterCategorySelection(handle)
        assertNull(selection.selected)
        selection.selected = TOOLS
        assertEquals(TOOLS, PluginCenterCategorySelection(handle).selected)
        selection.selected = null
        assertNull(PluginCenterCategorySelection(handle).selected)
        // A category removed by a later version reads as "All". zh-CN: 后续版本移除的分类读作 "全部".
        assertNull(PluginCenterCategorySelection(SavedStateHandle(mapOf("selected" to "REMOVED"))).selected)
    }

    private fun PluginCenterItem.category(): PluginInstallWizardCategory = PluginInstallWizardCategory.valueOf(description!!)

    private fun row(
        suffix: String,
        source: PluginIndexSource = PluginIndexSource.OFFICIAL,
        category: PluginInstallWizardCategory? = null,
    ) = PluginCenterItem(
        title = suffix, packageName = if (suffix.contains('.') && source == PluginIndexSource.THIRD_PARTY) suffix else PREFIX + suffix,
        versionName = "1.0", isInstalled = true, source = source, description = category?.name,
    )

    private companion object {
        const val PREFIX = "io.github.supermonster003.autojs6.plugin."
    }

}
