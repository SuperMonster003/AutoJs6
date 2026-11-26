package org.autojs.autojs.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerColumnPolicyTest {

    @Test
    fun `lists narrower than 600dp keep a single column`() {
        assertFalse(ExplorerColumnPolicy.isWide(599f))
        assertFalse(ExplorerColumnPolicy.isWide(599.9f))
        assertEquals(1, ExplorerColumnPolicy.columns(0f))
        assertEquals(1, ExplorerColumnPolicy.columns(360f))
        assertEquals(1, ExplorerColumnPolicy.columns(599f))
        assertEquals(1, ExplorerColumnPolicy.columns(599.9f))
    }

    @Test
    fun `wide lists get one column per 300dp, no longer at most four`() {
        assertTrue(ExplorerColumnPolicy.isWide(600f))
        assertEquals(2, ExplorerColumnPolicy.columns(600f))
        assertEquals(2, ExplorerColumnPolicy.columns(720f))
        assertEquals(2, ExplorerColumnPolicy.columns(899f))
        assertEquals(3, ExplorerColumnPolicy.columns(900f))
        // Xiaomi Pad 6 Pro in landscape (1152dp) keeps three columns; four from 1200dp on (appendix B Q14 (a)).
        assertEquals(3, ExplorerColumnPolicy.columns(1152f))
        assertEquals(3, ExplorerColumnPolicy.columns(1199.9f))
        assertEquals(4, ExplorerColumnPolicy.columns(1200f))
        // docs/multi-column/ROADMAP.md T2: the cap of 4 is gone, so other hosts (file choosers and the like) get more
        // columns on lists from 1500dp on.
        assertEquals(5, ExplorerColumnPolicy.columns(1500f))
        assertEquals(8, ExplorerColumnPolicy.columns(2400f))
        assertEquals(16, ExplorerColumnPolicy.STORED_MAX)
        assertEquals(90, ExplorerColumnPolicy.COLUMN_FLOOR_WIDTH_DP)
    }

    @Test
    fun `the limits of the display are one column per 90dp`() {
        // XQ-AT72 418 x 975dp: 4 / 10; Xiaomi pad 847 x 1356dp: 9 / 15; G8441 360 x 640dp: 4 / 7.
        assertEquals(ExplorerColumnPolicy.Limits(4, 10), ExplorerColumnPolicy.limits(418f, 975f))
        assertEquals(ExplorerColumnPolicy.Limits(4, 10), ExplorerColumnPolicy.limits(975f, 418f))
        assertEquals(ExplorerColumnPolicy.Limits(9, 15), ExplorerColumnPolicy.limits(847f, 1356f))
        assertEquals(ExplorerColumnPolicy.Limits(9, 15), ExplorerColumnPolicy.limits(1356f, 847f))
        assertEquals(ExplorerColumnPolicy.Limits(4, 7), ExplorerColumnPolicy.limits(360f, 640f))
        assertEquals(4, ExplorerColumnPolicy.maxColumns(418f))
        assertEquals(10, ExplorerColumnPolicy.maxColumns(975f))
        assertEquals(1, ExplorerColumnPolicy.maxColumns(0f))
        assertEquals(16, ExplorerColumnPolicy.maxColumns(3000f))
    }

    @Test
    fun `a fixed setting is used up to the limit of the list`() {
        // Any phone of 360dp or wider keeps 1 to 4 in portrait (docs/multi-column/ROADMAP.md 2.1, was appendix B Q16 (a)).
        listOf(360f, 418f, 599f, 720f, 1152f, 2400f).forEach { width ->
            (1..4).forEach { setting -> assertEquals("width $width, setting $setting", setting, ExplorerColumnPolicy.columns(width, setting)) }
            assertEquals("width $width, auto", ExplorerColumnPolicy.columns(width), ExplorerColumnPolicy.columns(width, ExplorerColumnPolicy.AUTO))
        }
        // A list not measured yet gets a single column.
        assertEquals(1, ExplorerColumnPolicy.columns(0f, 4))
        // XQ-AT72 in portrait (1096 px at 2.625, 418dp): 4 columns of 4, also of 10.
        assertEquals(4, ExplorerColumnPolicy.columns(widthPx = 1096, paddingLeftPx = 0, paddingRightPx = 0, density = 2.625f, setting = 4))
        assertEquals(4, ExplorerColumnPolicy.columns(widthPx = 1096, paddingLeftPx = 0, paddingRightPx = 0, density = 2.625f, setting = 10))
        // ... and in landscape (2560 px, 975dp) 10 columns of 10, also of 16.
        assertEquals(10, ExplorerColumnPolicy.columns(widthPx = 2560, paddingLeftPx = 0, paddingRightPx = 0, density = 2.625f, setting = 10))
        assertEquals(10, ExplorerColumnPolicy.columns(widthPx = 2560, paddingLeftPx = 0, paddingRightPx = 0, density = 2.625f, setting = 16))
        // A side bar of 48dp in landscape (927dp left) still holds 10.
        assertEquals(10, ExplorerColumnPolicy.columns(widthPx = 2560, paddingLeftPx = 126, paddingRightPx = 0, density = 2.625f, setting = 10))
        // Split screen: half of the tablet in landscape (674dp) holds 7.
        assertEquals(7, ExplorerColumnPolicy.columns(674f, 15))
        assertEquals(1, ExplorerColumnPolicy.columns(widthPx = 2880, paddingLeftPx = 0, paddingRightPx = 0, density = 2.5f, setting = 1))
        assertEquals(4, ExplorerColumnPolicy.columns(widthPx = 3000, paddingLeftPx = 0, paddingRightPx = 0, density = 2.5f))
        // Without a density only a fixed setting gives more than one column.
        assertEquals(3, ExplorerColumnPolicy.columns(widthPx = 1000, paddingLeftPx = 0, paddingRightPx = 0, density = 0f, setting = 3))
    }

    @Test
    fun `a hand-written setting out of range falls back to auto`() {
        listOf(-1, 17, 99, Int.MIN_VALUE, Int.MAX_VALUE).forEach { setting ->
            assertEquals("setting $setting", ExplorerColumnPolicy.AUTO, ExplorerColumnPolicy.normalize(setting))
            assertEquals("setting $setting", 2, ExplorerColumnPolicy.columns(720f, setting))
            assertEquals("setting $setting", 1, ExplorerColumnPolicy.columns(418f, setting))
        }
        (0..16).forEach { assertEquals(it, ExplorerColumnPolicy.normalize(it)) }
        // A value above the limit of this display (imported from a tablet) is kept and tightened when laid out.
        assertEquals(9, ExplorerColumnPolicy.Settings(portrait = 9, landscape = 15).forOrientation(false))
        assertEquals(4, ExplorerColumnPolicy.columns(418f, 9))
        val settings = ExplorerColumnPolicy.Settings(portrait = 17, landscape = -3)
        assertEquals(ExplorerColumnPolicy.AUTO, settings.forOrientation(false))
        assertEquals(ExplorerColumnPolicy.AUTO, settings.forOrientation(true))
        assertTrue(settings.isAuto)
        assertFalse(ExplorerColumnPolicy.Settings(portrait = 0, landscape = 4).isAuto)
        assertEquals(4, ExplorerColumnPolicy.Settings(portrait = 0, landscape = 4).forOrientation(true))
    }

    @Test
    fun `landscape means the list area is wider than high`() {
        // Appendix B Q15 (a): the shape of the list, so split screen and free-form windows count by their own shape.
        assertTrue(ExplorerColumnPolicy.isLandscape(2880, 1700))
        assertFalse(ExplorerColumnPolicy.isLandscape(1800, 2700))
        assertTrue(ExplorerColumnPolicy.isLandscape(901, 900))
        // Square or not measured yet: portrait.
        assertFalse(ExplorerColumnPolicy.isLandscape(900, 900))
        assertFalse(ExplorerColumnPolicy.isLandscape(0, 0))
        // A tablet in landscape split in half: each half is higher than wide, so it takes the portrait setting.
        assertFalse(ExplorerColumnPolicy.isLandscape(1430, 1700))
    }

    @Test
    fun `the soft keyboard keeps the orientation decided before it showed`() {
        // Searching in portrait: the keyboard leaves 1096 x 800 px of a 1096 x 1900 px list, still portrait.
        assertFalse(ExplorerColumnPolicy.isLandscape(1096, 800, imeVisible = true, previous = false))
        // Landscape with the keyboard stays landscape, also when the rest is higher than wide (it cannot be, but the
        // previous decision wins either way).
        assertTrue(ExplorerColumnPolicy.isLandscape(2560, 300, imeVisible = true, previous = true))
        assertTrue(ExplorerColumnPolicy.isLandscape(800, 900, imeVisible = true, previous = true))
        // Without a previous decision, or with the keyboard hidden, the shape decides (rotation, split screen).
        assertTrue(ExplorerColumnPolicy.isLandscape(1096, 800, imeVisible = true, previous = null))
        assertTrue(ExplorerColumnPolicy.isLandscape(1096, 800, imeVisible = false, previous = false))
        assertFalse(ExplorerColumnPolicy.isLandscape(1096, 1900, imeVisible = false, previous = true))
    }

    @Test
    fun `counts of both orientations estimate the other one from the display`() {
        val auto = ExplorerColumnPolicy.Settings()
        // Xiaomi Pad 6 Pro: 720 x 1152dp. Portrait list 720dp -> 2, landscape estimated 1152dp -> 3, and the other way round.
        assertEquals(1152f, ExplorerColumnPolicy.otherOrientationWidthDp(720f, 720f, 1152f))
        assertEquals(ExplorerColumnPolicy.Counts(2, 3), ExplorerColumnPolicy.counts(auto, false, 720f, 720f, 1152f))
        assertEquals(ExplorerColumnPolicy.Counts(2, 3), ExplorerColumnPolicy.counts(auto, true, 1152f, 1152f, 720f))
        // XQ-AT72: 418 x 975dp, a single column in portrait and three in landscape (D7).
        assertEquals(ExplorerColumnPolicy.Counts(1, 3), ExplorerColumnPolicy.counts(auto, false, 418f, 418f, 975f))
        // A side bar that takes 48dp in landscape is taken off the estimate too.
        assertEquals(672f, ExplorerColumnPolicy.otherOrientationWidthDp(1104f, 1152f, 720f))
        assertEquals(0f, ExplorerColumnPolicy.otherOrientationWidthDp(100f, 1152f, 720f))
        // Fixed settings are used up to the limit of each width.
        assertEquals(ExplorerColumnPolicy.Counts(3, 4), ExplorerColumnPolicy.counts(ExplorerColumnPolicy.Settings(3, 4), false, 720f, 720f, 1152f))
        assertEquals(ExplorerColumnPolicy.Counts(4, 10), ExplorerColumnPolicy.counts(ExplorerColumnPolicy.Settings(10, 16), false, 418f, 418f, 975f))
        assertEquals(ExplorerColumnPolicy.Counts(4, 10), ExplorerColumnPolicy.counts(ExplorerColumnPolicy.Settings(10, 16), true, 975f, 975f, 418f))
        assertEquals(ExplorerColumnPolicy.Counts(4, 3), ExplorerColumnPolicy.counts(ExplorerColumnPolicy.Settings(4, 0), true, 1152f, 1152f, 720f))
        assertEquals(ExplorerColumnPolicy.Counts(2, 1), ExplorerColumnPolicy.counts(ExplorerColumnPolicy.Settings(0, 1), true, 1152f, 1152f, 720f))
    }

    @Test
    fun `measured width subtracts both paddings and converts by density`() {
        // Xiaomi Pad 6 Pro: 1800 x 2880 px at density 2.5 is 720dp portrait and 1152dp landscape.
        assertEquals(2, ExplorerColumnPolicy.columns(widthPx = 1800, paddingLeftPx = 0, paddingRightPx = 0, density = 2.5f))
        assertEquals(3, ExplorerColumnPolicy.columns(widthPx = 2880, paddingLeftPx = 0, paddingRightPx = 0, density = 2.5f))
        // 620dp minus 2 x 12dp of padding is below 600dp.
        assertEquals(1, ExplorerColumnPolicy.columns(widthPx = 1550, paddingLeftPx = 30, paddingRightPx = 30, density = 2.5f))
        assertEquals(1, ExplorerColumnPolicy.columns(widthPx = 1080, paddingLeftPx = 0, paddingRightPx = 0, density = 2.625f))
        assertEquals(1, ExplorerColumnPolicy.columns(widthPx = 1000, paddingLeftPx = 0, paddingRightPx = 0, density = 0f))
        assertEquals(1, ExplorerColumnPolicy.columns(widthPx = 10, paddingLeftPx = 40, paddingRightPx = 0, density = 1f))
    }

    @Test
    fun `layout direction does not change the column count`() {
        // RTL mirrors the insets: what was on the left is now on the right. Only the sum counts.
        listOf(1499, 1500, 1501, 2249, 2250, 2880, 3000).forEach { width ->
            listOf(0 to 0, 0 to 120, 48 to 96, 300 to 0).forEach { (left, right) ->
                assertEquals(
                    "width $width, paddings $left / $right",
                    ExplorerColumnPolicy.columns(width, left, right, 2.5f),
                    ExplorerColumnPolicy.columns(width, right, left, 2.5f),
                )
            }
        }
    }

    @Test
    fun `span count and row spans keep files in one column and categories across the row`() {
        assertEquals(2, ExplorerColumnPolicy.spanCount(1))
        assertEquals(4, ExplorerColumnPolicy.spanCount(2))
        assertEquals(6, ExplorerColumnPolicy.spanCount(3))
        assertEquals(8, ExplorerColumnPolicy.spanCount(4))
        // No longer at most 4 columns (docs/multi-column/ROADMAP.md T2): up to 16.
        assertEquals(10, ExplorerColumnPolicy.spanCount(5))
        assertEquals(20, ExplorerColumnPolicy.spanCount(10))
        assertEquals(32, ExplorerColumnPolicy.spanCount(16))
        assertEquals(32, ExplorerColumnPolicy.spanCount(17))
        assertEquals(2, ExplorerColumnPolicy.spanCount(0))

        val directoryCategory = ExplorerListRow.Category(directories = true)
        val fileCategory = ExplorerListRow.Category(directories = false)
        val directory = ExplorerListRow.Entry(directories = true, index = 0)
        val file = ExplorerListRow.Entry(directories = false, index = 0)
        (1..16).forEach { columns ->
            val full = columns * 2
            assertEquals(full, ExplorerColumnPolicy.spanSize(directoryCategory, columns, directorySpanSize = 2))
            assertEquals(full, ExplorerColumnPolicy.spanSize(fileCategory, columns, directorySpanSize = 2))
            assertEquals(full, ExplorerColumnPolicy.spanSize(null, columns, directorySpanSize = 2))
            assertEquals(2, ExplorerColumnPolicy.spanSize(file, columns, directorySpanSize = 2))
            assertEquals(2, ExplorerColumnPolicy.spanSize(directory, columns, directorySpanSize = 2))
            assertEquals(1, ExplorerColumnPolicy.spanSize(directory, columns, directorySpanSize = 1))
            assertEquals(1, ExplorerColumnPolicy.spanSize(directory, columns, directorySpanSize = 0))
            assertEquals(full, ExplorerColumnPolicy.spanSize(directory, columns, directorySpanSize = 99))
        }
    }
}
