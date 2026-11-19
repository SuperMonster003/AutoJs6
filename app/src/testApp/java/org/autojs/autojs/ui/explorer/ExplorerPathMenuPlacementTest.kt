package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerPathMenuPlacement.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExplorerPathMenuPlacementTest {

    @Test
    fun `narrow hosts keep the previous full-width left-aligned panel in both directions`() {
        // A 411dp phone at density 2.625: the path row spans the 1080 px window.
        val expected = Placement(x = 21, width = 1038)
        assertEquals(expected, ExplorerPathMenuPlacement.place(0, 1080, 1080, 2.625f, wide = false, rtl = false))
        assertEquals(expected, ExplorerPathMenuPlacement.place(0, 1080, 1080, 2.625f, wide = false, rtl = true))
        // The visible frame still bounds the width.
        assertEquals(Placement(x = 21, width = 958), ExplorerPathMenuPlacement.place(0, 1080, 1000, 2.625f, wide = false, rtl = false))
    }

    @Test
    fun `wide hosts get a 360dp panel below the More button`() {
        // Xiaomi Pad 6 Pro landscape: 2880 px at density 2.5, the panel is 900 px and ends 20 px inside the row.
        assertEquals(Placement(x = 1960, width = 900), ExplorerPathMenuPlacement.place(0, 2880, 2880, 2.5f, wide = true, rtl = false))
        // A row that does not start at the window edge (side panel, split screen).
        assertEquals(Placement(x = 2060, width = 900), ExplorerPathMenuPlacement.place(100, 2880, 3000, 2.5f, wide = true, rtl = false))
    }

    @Test
    fun `wide panels mirror to the left edge in RTL`() {
        assertEquals(Placement(x = 20, width = 900), ExplorerPathMenuPlacement.place(0, 2880, 2880, 2.5f, wide = true, rtl = true))
        assertEquals(Placement(x = 120, width = 900), ExplorerPathMenuPlacement.place(100, 2880, 3000, 2.5f, wide = true, rtl = true))
        // Mirror image: the gap to the near edge is the same 8dp in both directions.
        val ltr = ExplorerPathMenuPlacement.place(0, 1800, 1800, 2.5f, wide = true, rtl = false)!!
        val rtl = ExplorerPathMenuPlacement.place(0, 1800, 1800, 2.5f, wide = true, rtl = true)!!
        assertEquals(ltr.width, rtl.width)
        assertEquals(1800 - (ltr.x + ltr.width), rtl.x)
    }

    @Test
    fun `wide panels never exceed the row or the frame`() {
        // A 300dp row cannot hold 360dp: the panel falls back to the row minus both insets.
        assertEquals(Placement(x = 20, width = 710), ExplorerPathMenuPlacement.place(0, 750, 2880, 2.5f, wide = true, rtl = false))
        assertEquals(Placement(x = 20, width = 710), ExplorerPathMenuPlacement.place(0, 750, 2880, 2.5f, wide = true, rtl = true))
        // A visible frame narrower than the row (soft keyboard in a floating window) bounds the width too.
        assertEquals(Placement(x = 1032, width = 340), ExplorerPathMenuPlacement.place(0, 1380, 356, 1f, wide = true, rtl = false))
    }

    @Test
    fun `no room means no panel`() {
        assertNull(ExplorerPathMenuPlacement.place(0, 40, 1080, 2.5f, wide = false, rtl = false))
        assertNull(ExplorerPathMenuPlacement.place(0, 40, 1080, 2.5f, wide = true, rtl = true))
        assertNull(ExplorerPathMenuPlacement.place(0, 1080, 30, 2.5f, wide = true, rtl = false))
    }
}
