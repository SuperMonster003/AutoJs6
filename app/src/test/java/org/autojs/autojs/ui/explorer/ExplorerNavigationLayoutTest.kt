package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerNavigationLayout.Button
import org.autojs.autojs.ui.explorer.ExplorerNavigationLayout.Distribution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExplorerNavigationLayout] (docs/explorer/ROADMAP.md P6.1, D19 / T22, appendix B Q34): the order 1 - 9 in two rows,
 * equal shares with one line in the first row, two lines in the second with its first and last icons under those of the
 * first row and evenly spaced icons between, a fixed icon, the text area of a row, and the offsets of the buttons
 * centered on their icons in LTR and RTL that never let buttons overlap or leave the row.
 *
 * zh-CN: [ExplorerNavigationLayout] (ROADMAP P6.1, D19 / T22, 附录 B Q34): 两排中 1 - 9 的顺序, 第一排等分宽度且文字一行, 第二排
 * 文字两行且首尾图标与第一排首尾图标对齐, 中间图标等距, 固定尺寸的图标, 一排的文字区高度, 以及按钮以图标为中心在 LTR / RTL 下的
 * 偏移 (不会重叠, 不会超出该排).
 */
class ExplorerNavigationLayoutTest {

    @Test
    fun theButtonsFollowTheOrderOfD19InTwoRows() {
        val rows = ExplorerNavigationLayout.rows
        assertEquals(2, rows.size)
        assertEquals(listOf(Button.BACK, Button.FORWARD, Button.HOME, Button.UP, Button.REFRESH), rows[0].buttons)
        assertEquals(listOf(Button.COPY_PATH, Button.SET_WORKING_DIRECTORY, Button.FAVORITES, Button.RECENT), rows[1].buttons)
        assertEquals((1..9).toList(), rows.flatMap { it.buttons }.map { it.order })
        assertEquals(Distribution.EQUAL, rows[0].distribution)
        assertEquals(1, rows[0].lines)
        assertEquals(Distribution.ALIGNED_ENDS, rows[1].distribution)
        assertEquals(2, rows[1].lines)
        assertEquals(rows[1], ExplorerNavigationLayout.rowOf(Button.FAVORITES))
        assertEquals(rows[0], ExplorerNavigationLayout.rowOf(Button.HOME))
        // The icon keeps its size whatever the lines of text (D19).
        assertEquals(24, ExplorerNavigationLayout.ICON_DP)
    }

    @Test
    fun theTextAreaOfARowIsAsHighAsItsLines() {
        val (first, second) = ExplorerNavigationLayout.rows
        assertEquals(16, ExplorerNavigationLayout.textHeight(16, first))
        assertEquals(32, ExplorerNavigationLayout.textHeight(16, second))
    }

    @Test
    fun theEndsOfTheSecondRowLineUpWithTheEndsOfTheFirst() {
        val (first, second) = ExplorerNavigationLayout.rows
        // A 400 px row: five shares of 80 px centered at 40, 120, 200, 280 and 360; the second row from 40 to 360 with its
        // icons evenly spaced (Q34).
        assertEquals(listOf(40.0, 120.0, 200.0, 280.0, 360.0), ExplorerNavigationLayout.centers(first, 400))
        val centers = ExplorerNavigationLayout.centers(second, 400)
        assertEquals(40.0, centers.first(), 0.001)
        assertEquals(360.0, centers.last(), 0.001)
        val steps = centers.zipWithNext { a, b -> b - a }
        assertTrue("Icons should be evenly spaced: $steps", steps.all { kotlin.math.abs(it - steps[0]) < 0.001 })
        // The ends may be as wide as a share of the first row (to the edge), the buttons between as wide as the room
        // between the midpoints with their neighbors.
        assertEquals(listOf(80, 80, 80, 80, 80), ExplorerNavigationLayout.maxButtonWidths(first, 400))
        assertEquals(listOf(80, 106, 106, 80), ExplorerNavigationLayout.maxButtonWidths(second, 400))
        assertEquals(listOf(0, 0, 0, 0), ExplorerNavigationLayout.maxButtonWidths(second, -4))
    }

    @Test
    fun buttonsAreCenteredOnTheirIconsAndMirroredInRtl() {
        val (first, second) = ExplorerNavigationLayout.rows
        val widths = listOf(60, 90, 50, 70)
        val offsets = ExplorerNavigationLayout.offsets(second, widths, 400, rtl = false)
        val centers = ExplorerNavigationLayout.centers(second, 400)
        offsets.forEachIndexed { index, offset -> assertEquals(centers[index], offset + widths[index] / 2.0, 1.0) }
        // The icons of the second row stand under those of the first: Back / Copy path at 40, Refresh / Recent at 360.
        val firstOffsets = ExplorerNavigationLayout.offsets(first, List(5) { 80 }, 400, rtl = false)
        assertEquals(listOf(0, 80, 160, 240, 320), firstOffsets)
        assertEquals(firstOffsets.first() + 40.0, offsets.first() + widths.first() / 2.0, 1.0)
        assertEquals(firstOffsets.last() + 40.0, offsets.last() + widths.last() / 2.0, 1.0)
        // RTL: the first button at the right, mirrored.
        val mirrored = ExplorerNavigationLayout.offsets(second, widths, 400, rtl = true)
        widths.indices.forEach { index -> assertEquals(400 - offsets[index] - widths[index], mirrored[index]) }
        assertEquals(listOf(320, 240, 160, 80, 0), ExplorerNavigationLayout.offsets(first, List(5) { 80 }, 400, rtl = true))
    }

    @Test
    fun wideTextsAreClampedToTheirRoomAndNeverOverlapOrLeaveTheRow() {
        val second = ExplorerNavigationLayout.rows[1]
        val widths = List(4) { 300 }
        val offsets = ExplorerNavigationLayout.offsets(second, widths, 400, rtl = false)
        val limits = ExplorerNavigationLayout.maxButtonWidths(second, 400)
        assertEquals(0, offsets.first())
        assertEquals(400, offsets.last() + limits.last())
        offsets.indices.toList().zipWithNext { a, b -> assertTrue("Buttons $a and $b overlap: $offsets", offsets[a] + limits[a] <= offsets[b]) }
        // Fewer widths than buttons, or none.
        assertEquals(listOf(10), ExplorerNavigationLayout.offsets(second, listOf(60), 400, rtl = false))
        assertEquals(emptyList<Int>(), ExplorerNavigationLayout.offsets(second, emptyList(), 400, rtl = false))
    }
}
