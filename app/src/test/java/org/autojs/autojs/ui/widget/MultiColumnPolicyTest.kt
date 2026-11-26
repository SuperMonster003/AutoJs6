package org.autojs.autojs.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The layout of the multi-column display (docs/multi-column/ROADMAP.md P2.1): the three modes (D2), the tightening to
 * what the container and the display hold (D1 / T5), the orientation decided for the whole container and handed down
 * to every pane (T6), a host without panes (T18) and the summaries of the "Multi-column" items (T7). Column widths are
 * those of files (300dp / 90dp) and plugins (320dp / 180dp), a pane is at least 180dp wide.
 *
 * zh-CN: 多栏显示的排版 (docs/multi-column/ROADMAP.md P2.1): 三种模式 (D2), 收紧到容器与显示屏能容纳的数字 (D1 / T5), 横竖按整个
 * 容器判定并下发给每一栏 (T6), 不支持分栏的宿主 (T18), 以及 "多栏显示" 条目的副标题 (T7). 每列宽度为文件 (300dp / 90dp) 与插件
 * (320dp / 180dp), 每栏至少 180dp.
 */
class MultiColumnPolicyTest {

    private val files = ColumnPolicy(300, 90)
    private val plugins = ColumnPolicy(320, 180)
    private val fileLayout = MultiColumnPolicy(files)
    private val pluginLayout = MultiColumnPolicy(plugins)

    private val tiled = MultiColumnPolicy.Settings()
    private val split = MultiColumnPolicy.Settings(mode = MultiColumnMode.SPLIT)
    private val splitTiled = MultiColumnPolicy.Settings(mode = MultiColumnMode.SPLIT_TILED)

    private fun assertLayout(
        layout: MultiColumnPolicy.Layout,
        mode: MultiColumnMode,
        landscape: Boolean,
        panes: Int,
        columnsPerPane: Int,
        paneWidthDp: Float,
    ) {
        assertEquals("mode of $layout", mode, layout.mode)
        assertEquals("orientation of $layout", landscape, layout.landscape)
        assertEquals("panes of $layout", panes, layout.panes)
        assertEquals("columns per pane of $layout", columnsPerPane, layout.columnsPerPane)
        assertEquals("pane width of $layout", paneWidthDp, layout.paneWidthDp, 0.01f)
    }

    @Test
    fun `each mode reads its own groups and scales one of them`() {
        assertEquals(listOf(MultiColumnGroup.COLUMNS), MultiColumnMode.TILED.groups)
        assertEquals(listOf(MultiColumnGroup.PANES), MultiColumnMode.SPLIT.groups)
        assertEquals(listOf(MultiColumnGroup.PANES, MultiColumnGroup.PANE_COLUMNS), MultiColumnMode.SPLIT_TILED.groups)
        // A pinch adjusts "Columns" when tiled, "Panes" when split, "Columns per pane" when split and tiled (T8, Q1 (a)).
        assertEquals(MultiColumnGroup.COLUMNS, MultiColumnMode.TILED.scaleGroup)
        assertEquals(MultiColumnGroup.PANES, MultiColumnMode.SPLIT.scaleGroup)
        assertEquals(MultiColumnGroup.PANE_COLUMNS, MultiColumnMode.SPLIT_TILED.scaleGroup)
        assertFalse(MultiColumnMode.TILED.isSplit)
        assertTrue(MultiColumnMode.SPLIT.isSplit)
        assertTrue(MultiColumnMode.SPLIT_TILED.isSplit)
        // A host without panes offers only "Tiled" (T4) and lays a stored split mode out as tiled (T18).
        assertEquals(listOf(MultiColumnMode.TILED), MultiColumnMode.available(supportsSplit = false))
        assertEquals(listOf(MultiColumnMode.TILED, MultiColumnMode.SPLIT, MultiColumnMode.SPLIT_TILED), MultiColumnMode.available(supportsSplit = true))
        MultiColumnMode.entries.forEach {
            assertEquals(MultiColumnMode.TILED, MultiColumnMode.effective(it, supportsSplit = false))
            assertEquals(it, MultiColumnMode.effective(it, supportsSplit = true))
        }
    }

    @Test
    fun `the groups keep their values and read others as their defaults`() {
        // "Columns" and "Columns per pane": "Auto" (0) or 1 to 16, "Auto" by default; "Panes": 1 to 16, 2 by default (T3).
        listOf(MultiColumnGroup.COLUMNS, MultiColumnGroup.PANE_COLUMNS).forEach {
            assertTrue(it.allowsAuto)
            assertEquals(ColumnPolicy.AUTO, it.default)
            assertEquals(ColumnPolicy.AUTO, it.normalize(0))
            assertEquals(1, it.normalize(1))
            assertEquals(16, it.normalize(16))
            assertEquals(ColumnPolicy.AUTO, it.normalize(17))
            assertEquals(ColumnPolicy.AUTO, it.normalize(-1))
        }
        val panes = MultiColumnGroup.PANES
        assertFalse(panes.allowsAuto)
        assertEquals(2, panes.default)
        assertEquals(2, panes.normalize(0))
        assertEquals(1, panes.normalize(1))
        assertEquals(16, panes.normalize(16))
        assertEquals(2, panes.normalize(17))
        assertEquals(2, panes.normalize(-3))

        assertEquals(MultiColumnMode.TILED, tiled.mode)
        assertEquals(ColumnPolicy.AUTO, tiled.value(MultiColumnGroup.COLUMNS, landscape = false))
        assertEquals(2, tiled.value(MultiColumnGroup.PANES, landscape = true))
        assertEquals(ColumnPolicy.AUTO, tiled.value(MultiColumnGroup.PANE_COLUMNS, landscape = true))
        val changed = tiled.with(MultiColumnGroup.PANES, landscape = true, value = 5).with(MultiColumnGroup.PANE_COLUMNS, landscape = false, value = 3)
        assertEquals(2, changed.value(MultiColumnGroup.PANES, landscape = false))
        assertEquals(5, changed.value(MultiColumnGroup.PANES, landscape = true))
        assertEquals(3, changed.value(MultiColumnGroup.PANE_COLUMNS, landscape = false))
        assertEquals(ColumnPolicy.AUTO, changed.value(MultiColumnGroup.PANE_COLUMNS, landscape = true))
        assertEquals(4, changed.with(MultiColumnGroup.COLUMNS, landscape = true, value = 4).value(MultiColumnGroup.COLUMNS, landscape = true))
        assertEquals(2, MultiColumnPolicy.Panes(portrait = 0).forOrientation(landscape = false))
    }

    @Test
    fun `tiled lays the list out as the column policy does`() {
        listOf(360f, 418f, 599f, 600f, 847f, 975f, 1356f).forEach { width ->
            listOf(ColumnPolicy.AUTO, 1, 3, 16).forEach { setting ->
                val settings = tiled.with(MultiColumnGroup.COLUMNS, landscape = false, value = setting)
                listOf(true, false).forEach { supportsSplit ->
                    assertLayout(
                        fileLayout.layout(width, landscape = false, settings = settings, supportsSplit = supportsSplit),
                        MultiColumnMode.TILED, landscape = false, panes = 1, columnsPerPane = files.columns(width, setting), paneWidthDp = width,
                    )
                }
                assertEquals(plugins.columns(width, setting), pluginLayout.layout(width, false, settings, supportsSplit = true).columnsPerPane)
            }
        }
    }

    @Test
    fun `split shows the panes the container holds, one column each`() {
        assertLayout(fileLayout.layout(418f, false, split, supportsSplit = true), MultiColumnMode.SPLIT, false, panes = 2, columnsPerPane = 1, paneWidthDp = 209f)
        // A pane is at least 180dp wide: 359dp holds one pane, 360dp two.
        assertLayout(fileLayout.layout(359f, false, split, supportsSplit = true), MultiColumnMode.SPLIT, false, panes = 1, columnsPerPane = 1, paneWidthDp = 359f)
        assertLayout(fileLayout.layout(360f, false, split, supportsSplit = true), MultiColumnMode.SPLIT, false, panes = 2, columnsPerPane = 1, paneWidthDp = 180f)
        // A stored 16 is tightened when laid out and stays stored (D1).
        val sixteen = split.with(MultiColumnGroup.PANES, landscape = true, value = 16)
        assertLayout(fileLayout.layout(1356f, true, sixteen, supportsSplit = true), MultiColumnMode.SPLIT, true, panes = 7, columnsPerPane = 1, paneWidthDp = 1356f / 7)
        assertLayout(fileLayout.layout(975f, true, sixteen, supportsSplit = true), MultiColumnMode.SPLIT, true, panes = 5, columnsPerPane = 1, paneWidthDp = 195f)
        assertEquals(16, sixteen.value(MultiColumnGroup.PANES, landscape = true))
        // The dividers take their width from the panes: 5 panes of 900dp with 1dp dividers would be 179.2dp wide.
        assertLayout(
            fileLayout.layout(900f, true, sixteen, supportsSplit = true, dividerWidthDp = 1f),
            MultiColumnMode.SPLIT, true, panes = 4, columnsPerPane = 1, paneWidthDp = 224.25f,
        )
        assertEquals(5, fileLayout.layout(900f, true, sixteen, supportsSplit = true).panes)
        // One pane is the whole container.
        val one = split.with(MultiColumnGroup.PANES, landscape = false, value = 1)
        assertLayout(fileLayout.layout(847f, false, one, supportsSplit = true), MultiColumnMode.SPLIT, false, panes = 1, columnsPerPane = 1, paneWidthDp = 847f)
    }

    @Test
    fun `split and tiled splits each pane into the columns it holds`() {
        // "Auto" splits a pane only from 600dp on (one column per 300dp for files).
        assertLayout(fileLayout.layout(1356f, true, splitTiled, supportsSplit = true), MultiColumnMode.SPLIT_TILED, true, panes = 2, columnsPerPane = 2, paneWidthDp = 678f)
        assertLayout(fileLayout.layout(847f, false, splitTiled, supportsSplit = true), MultiColumnMode.SPLIT_TILED, false, panes = 2, columnsPerPane = 1, paneWidthDp = 423.5f)
        // A fixed count is tightened to what a pane holds: 423.5dp holds 4 columns of 90dp, 2 of 180dp.
        val four = splitTiled.with(MultiColumnGroup.PANE_COLUMNS, landscape = false, value = 4)
        val eight = splitTiled.with(MultiColumnGroup.PANE_COLUMNS, landscape = false, value = 8)
        assertEquals(4, fileLayout.layout(847f, false, four, supportsSplit = true).columnsPerPane)
        assertEquals(4, fileLayout.layout(847f, false, eight, supportsSplit = true).columnsPerPane)
        assertEquals(2, pluginLayout.layout(847f, false, eight, supportsSplit = true).columnsPerPane)
        // 16 panes on a 360dp phone: 2 panes of 180dp, each holding 2 columns of 90dp.
        val crowded = splitTiled.with(MultiColumnGroup.PANES, false, 16).with(MultiColumnGroup.PANE_COLUMNS, false, 16)
        assertLayout(fileLayout.layout(360f, false, crowded, supportsSplit = true), MultiColumnMode.SPLIT_TILED, false, panes = 2, columnsPerPane = 2, paneWidthDp = 180f)
        assertEquals(1, pluginLayout.layout(360f, false, crowded, supportsSplit = true).columnsPerPane)
    }

    @Test
    fun `a host without panes lays any stored mode out as tiled`() {
        // T18: the stored mode stays; the layout is that of "Tiled" with the "Columns" group.
        val stored = splitTiled.with(MultiColumnGroup.COLUMNS, landscape = false, value = 3)
        assertLayout(fileLayout.layout(847f, false, stored, supportsSplit = false), MultiColumnMode.TILED, false, panes = 1, columnsPerPane = 3, paneWidthDp = 847f)
        assertLayout(fileLayout.layout(418f, false, split, supportsSplit = false), MultiColumnMode.TILED, false, panes = 1, columnsPerPane = 1, paneWidthDp = 418f)
        assertEquals(MultiColumnMode.SPLIT_TILED, stored.mode)
    }

    @Test
    fun `the whole container decides the orientation and hands its setting down to every pane`() {
        val settings = MultiColumnPolicy.Settings(
            mode = MultiColumnMode.SPLIT_TILED,
            panes = MultiColumnPolicy.Panes(portrait = 2, landscape = 3),
            paneColumns = ColumnPolicy.Settings(portrait = 1, landscape = 2),
        )
        // 1356 x 847 is landscape: 3 panes of 452dp, each higher than wide, still use the landscape setting (T6).
        assertLayout(fileLayout.layout(1356f, 847f, settings, supportsSplit = true), MultiColumnMode.SPLIT_TILED, true, panes = 3, columnsPerPane = 2, paneWidthDp = 452f)
        assertLayout(fileLayout.layout(847f, 1356f, settings, supportsSplit = true), MultiColumnMode.SPLIT_TILED, false, panes = 2, columnsPerPane = 1, paneWidthDp = 423.5f)
        // A square container is portrait; the soft keyboard keeps the previous decision.
        assertFalse(fileLayout.layout(600f, 600f, settings, supportsSplit = true).landscape)
        val keyboard = fileLayout.layout(1356f, 400f, settings, supportsSplit = true, imeVisible = true, previousLandscape = false)
        assertLayout(keyboard, MultiColumnMode.SPLIT_TILED, false, panes = 2, columnsPerPane = 1, paneWidthDp = 678f)
        assertTrue(fileLayout.layout(1356f, 400f, settings, supportsSplit = true, imeVisible = true, previousLandscape = null).landscape)
        assertTrue(fileLayout.layout(400f, 1356f, settings, supportsSplit = true, imeVisible = true, previousLandscape = true).landscape)
    }

    @Test
    fun `the display limits the panes and the columns per pane of each orientation`() {
        // XQ-AT72 (418 x 975dp): portrait holds 2 panes, landscape 5; with 2 panes a pane holds 2 columns of 90dp in
        // portrait (209dp) and 5 in landscape (487.5dp).
        val phone = fileLayout.limits(418f, 975f, tiled)
        assertEquals(ColumnPolicy.Limits(4, 10), phone.columns)
        assertEquals(ColumnPolicy.Limits(2, 5), phone.panes)
        assertEquals(ColumnPolicy.Limits(2, 5), phone.paneColumns)
        assertEquals(phone, fileLayout.limits(975f, 418f, tiled))
        // The columns per pane follow the panes set (tightened to the limit): 16 panes are 2 / 5 panes, 1 pane is the side.
        assertEquals(ColumnPolicy.Limits(2, 2), fileLayout.limits(418f, 975f, tiled.with(MultiColumnGroup.PANES, true, 16).with(MultiColumnGroup.PANES, false, 16)).paneColumns)
        assertEquals(ColumnPolicy.Limits(4, 10), fileLayout.limits(418f, 975f, tiled.with(MultiColumnGroup.PANES, true, 1).with(MultiColumnGroup.PANES, false, 1)).paneColumns)
        // Xiaomi Pad (847 x 1356dp) and G8441 (360 x 640dp).
        val pad = fileLayout.limits(847f, 1356f, tiled)
        assertEquals(ColumnPolicy.Limits(4, 7), pad.panes)
        assertEquals(ColumnPolicy.Limits(4, 7), pad.paneColumns)
        val small = fileLayout.limits(360f, 640f, tiled)
        assertEquals(ColumnPolicy.Limits(2, 3), small.panes)
        assertEquals(ColumnPolicy.Limits(2, 3), small.paneColumns)
        assertEquals(ColumnPolicy.Limits(1, 1), pluginLayout.limits(360f, 640f, tiled).paneColumns)
        // The value the dialog checks: "Auto" stays, a number is tightened, a value of no choice reads as the default.
        assertEquals(2, phone.effective(MultiColumnGroup.PANES, 16, landscape = false))
        assertEquals(5, phone.effective(MultiColumnGroup.PANES, 16, landscape = true))
        assertEquals(2, phone.effective(MultiColumnGroup.PANES, 0, landscape = false))
        assertEquals(ColumnPolicy.AUTO, phone.effective(MultiColumnGroup.PANE_COLUMNS, ColumnPolicy.AUTO, landscape = true))
        assertEquals(2, phone.effective(MultiColumnGroup.PANE_COLUMNS, 16, landscape = false))
        assertEquals(4, phone.effective(MultiColumnGroup.COLUMNS, 16, landscape = false))
        assertEquals(phone.columns, phone.forGroup(MultiColumnGroup.COLUMNS))
        assertEquals(phone.panes, phone.forGroup(MultiColumnGroup.PANES))
        assertEquals(phone.paneColumns, phone.forGroup(MultiColumnGroup.PANE_COLUMNS))
    }

    @Test
    fun `the layout never shows more than the dialog offers`() {
        val settings = splitTiled.with(MultiColumnGroup.PANE_COLUMNS, false, 16)
        val limits = fileLayout.limits(400f, 800f, settings)
        assertEquals(2, limits.paneColumns.portrait)
        // A 359dp container holds one pane of 3 columns, the display offers 2 columns per pane in portrait.
        assertEquals(3, fileLayout.layout(359f, false, settings, supportsSplit = true).columnsPerPane)
        assertLayout(fileLayout.layout(359f, false, settings, supportsSplit = true, displayLimits = limits), MultiColumnMode.SPLIT_TILED, false, 1, 2, 359f)
        val panes = split.with(MultiColumnGroup.PANES, false, 16)
        assertEquals(2, fileLayout.layout(1000f, false, panes, supportsSplit = true, displayLimits = fileLayout.limits(418f, 975f, panes)).panes)
        assertEquals(5, fileLayout.layout(1000f, false, panes, supportsSplit = true).panes)
        val columns = tiled.with(MultiColumnGroup.COLUMNS, false, 16)
        assertEquals(4, fileLayout.layout(1000f, false, columns, supportsSplit = true, displayLimits = fileLayout.limits(418f, 975f, columns)).columnsPerPane)
    }

    @Test
    fun `panes and pane widths stay in range`() {
        assertEquals(1, fileLayout.maxPanes(Float.NaN))
        assertEquals(1, fileLayout.maxPanes(0f))
        assertEquals(1, fileLayout.maxPanes(179f))
        assertEquals(1, fileLayout.maxPanes(180f))
        assertEquals(2, fileLayout.maxPanes(360f))
        assertEquals(16, fileLayout.maxPanes(5000f))
        assertEquals(900f, fileLayout.paneWidthDp(900f, 0), 0f)
        assertEquals(449.5f, fileLayout.paneWidthDp(900f, 2, dividerWidthDp = 1f), 0f)
        assertEquals(0f, fileLayout.paneWidthDp(10f, 16, dividerWidthDp = 1f), 0f)
        assertLayout(fileLayout.layout(Float.NaN, false, split, supportsSplit = true), MultiColumnMode.SPLIT, false, 1, 1, 0f)
        assertLayout(fileLayout.layout(-5f, false, tiled, supportsSplit = true), MultiColumnMode.TILED, false, 1, 1, 0f)
    }

    @Test
    fun `the counts and the summary name the values in effect of both orientations`() {
        val locale = Locale.ROOT
        val tiledAuto = "Auto (portrait %1\$d, landscape %2\$d)"
        val tiledFixed = "Portrait %1\$s, landscape %2\$s"
        val tiledAutoValue = "auto (%1\$d)"
        val splitText = "Split: portrait %1\$d, landscape %2\$d"
        val splitTiledText = "Split + tiled: portrait %1\$d x %2\$d, landscape %3\$d x %4\$d"
        fun summary(settings: MultiColumnPolicy.Settings, supportsSplit: Boolean, counts: MultiColumnPolicy.Counts) =
            MultiColumnPolicy.summary(settings, supportsSplit, counts, tiledAuto, tiledFixed, tiledAutoValue, splitText, splitTiledText, locale)

        // XQ-AT72 in portrait with 16 panes stored: 2 panes in portrait, 5 in landscape (the other orientation estimated).
        val panes = split.with(MultiColumnGroup.PANES, false, 16).with(MultiColumnGroup.PANES, true, 16)
        val phone = fileLayout.counts(panes, supportsSplit = true, landscapeNow = false, listWidthDp = 418f, displayWidthDp = 418f, displayHeightDp = 975f)
        assertEquals(2, phone.portrait.panes)
        assertFalse(phone.portrait.landscape)
        assertEquals(5, phone.landscape.panes)
        assertTrue(phone.landscape.landscape)
        assertEquals("Split: portrait 2, landscape 5", summary(panes, true, phone))

        // Xiaomi Pad in landscape, split and tiled with "Auto": 2 panes of 678dp (2 columns), in portrait 2 of 423.5dp (1).
        val pad = fileLayout.counts(splitTiled, supportsSplit = true, landscapeNow = true, listWidthDp = 1356f, displayWidthDp = 1356f, displayHeightDp = 847f)
        assertLayout(pad.landscape, MultiColumnMode.SPLIT_TILED, true, 2, 2, 678f)
        assertLayout(pad.portrait, MultiColumnMode.SPLIT_TILED, false, 2, 1, 423.5f)
        assertEquals("Split + tiled: portrait 2 x 1, landscape 2 x 2", summary(splitTiled, true, pad))

        // Tiled keeps the summary of the columns; so does a stored split mode on a host without panes (T18).
        val fixed = split.with(MultiColumnGroup.COLUMNS, false, 3)
        val noPanes = fileLayout.counts(fixed, supportsSplit = false, landscapeNow = false, listWidthDp = 418f, displayWidthDp = 418f, displayHeightDp = 975f)
        assertEquals(3, noPanes.portrait.columnsPerPane)
        assertEquals(3, noPanes.landscape.columnsPerPane)
        assertEquals(1, noPanes.landscape.panes)
        assertEquals("Portrait 3, landscape auto (3)", summary(fixed, false, noPanes))
        val auto = fileLayout.counts(tiled, supportsSplit = true, landscapeNow = false, listWidthDp = 418f, displayWidthDp = 418f, displayHeightDp = 975f)
        assertEquals("Auto (portrait 1, landscape 3)", summary(tiled, true, auto))
    }
}
