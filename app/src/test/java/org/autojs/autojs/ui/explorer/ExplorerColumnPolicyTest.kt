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
    fun `wide lists get one column per 300dp up to three`() {
        assertTrue(ExplorerColumnPolicy.isWide(600f))
        assertEquals(2, ExplorerColumnPolicy.columns(600f))
        assertEquals(2, ExplorerColumnPolicy.columns(720f))
        assertEquals(2, ExplorerColumnPolicy.columns(899f))
        assertEquals(3, ExplorerColumnPolicy.columns(900f))
        assertEquals(3, ExplorerColumnPolicy.columns(1152f))
        assertEquals(3, ExplorerColumnPolicy.columns(1200f))
        assertEquals(3, ExplorerColumnPolicy.columns(2400f))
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
        assertEquals(6, ExplorerColumnPolicy.spanCount(5))
        assertEquals(2, ExplorerColumnPolicy.spanCount(0))

        val directoryCategory = ExplorerListRow.Category(directories = true)
        val fileCategory = ExplorerListRow.Category(directories = false)
        val directory = ExplorerListRow.Entry(directories = true, index = 0)
        val file = ExplorerListRow.Entry(directories = false, index = 0)
        (1..3).forEach { columns ->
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
