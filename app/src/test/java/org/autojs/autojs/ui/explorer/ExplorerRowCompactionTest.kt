package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerRowCompaction.Layout
import org.autojs.autojs.ui.explorer.ExplorerRowCompaction.SecondLine
import org.autojs.autojs.ui.explorer.ExplorerRowCompaction.Widths
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Widths in dp, taken from explorer_file.xml and explorer_directory.xml: a file row has 8dp of start padding,
 * a 12dp margin before its text and a 36dp more button (56dp in all), a 44dp icon and two 36dp buttons for a script;
 * a usual second line ("2026-01-01 08:00", a 6sp gap, "99.9 KiB") takes about 133dp at 11sp. A directory row has the
 * 36dp more button of the file rows, a 56dp icon (24dp with 16dp on each side), a 12dp gap once the icon hid, and two
 * 36dp buttons (run, edit) for a project; its date takes about 87dp.
 */
class ExplorerRowCompactionTest {

    private fun file(row: Int, actions: Int = 72) = Widths(row = row, fixed = 56, icon = 44, iconlessGap = 0, actions = actions, textMinimum = 133)

    private fun directory(row: Int, actions: Int = 0) = Widths(row = row, fixed = 36, icon = 56, iconlessGap = 12, actions = actions, textMinimum = 87)

    @Test
    fun `wide rows keep every part`() {
        // XQ-AT72 in portrait with one column (418dp), the file chooser (356dp), three columns in landscape (325dp).
        assertEquals(Layout(actionsCollapsed = false, iconHidden = false, textWidth = 246), ExplorerRowCompaction.resolve(file(418)))
        assertEquals(Layout(false, false, 184), ExplorerRowCompaction.resolve(file(356)))
        assertEquals(Layout(false, false, 153), ExplorerRowCompaction.resolve(file(325)))
        assertEquals(Layout(false, false, 133), ExplorerRowCompaction.resolve(file(305)))
    }

    @Test
    fun `the inline buttons go first`() {
        // Four columns on XQ-AT72 in landscape (243dp) and three on a Xiaomi Pad 6 Pro in portrait (240dp).
        assertEquals(Layout(actionsCollapsed = true, iconHidden = false, textWidth = 143), ExplorerRowCompaction.resolve(file(243)))
        assertEquals(Layout(true, false, 140), ExplorerRowCompaction.resolve(file(240)))
        assertEquals(Layout(true, false, 133), ExplorerRowCompaction.resolve(file(233)))
        // One button (an image to view) stays where two would not.
        assertEquals(Layout(false, false, 143), ExplorerRowCompaction.resolve(file(279, actions = 36)))
        assertEquals(Layout(true, false, 179), ExplorerRowCompaction.resolve(file(279)))
    }

    @Test
    fun `then the icon, the name always stays`() {
        // Two, three and four columns on XQ-AT72 in portrait (209dp, 139dp, 104dp), four on the tablet in portrait (180dp).
        assertEquals(Layout(actionsCollapsed = true, iconHidden = true, textWidth = 153), ExplorerRowCompaction.resolve(file(209)))
        assertEquals(Layout(true, true, 83), ExplorerRowCompaction.resolve(file(139)))
        assertEquals(Layout(true, true, 48), ExplorerRowCompaction.resolve(file(104)))
        assertEquals(Layout(true, true, 124), ExplorerRowCompaction.resolve(file(180)))
        // A row without buttons has nothing to collapse.
        assertEquals(Layout(actionsCollapsed = false, iconHidden = true, textWidth = 48), ExplorerRowCompaction.resolve(file(104, actions = 0)))
        assertEquals(Layout(false, false, 140), ExplorerRowCompaction.resolve(file(240, actions = 0)))
        // Narrower than the fixed parts: the text width goes below 0 and the name is cut to nothing, nothing else to hide.
        assertEquals(Layout(true, true, -16), ExplorerRowCompaction.resolve(file(40)))
    }

    @Test
    fun `rows of one width decide alike`() {
        // The layout depends on the width and the buttons only (the second line is weighed by a usual one), and the icon
        // hides at the same widths with or without buttons, so a column looks the same from row to row.
        listOf(104, 139, 180, 209, 240, 243, 325, 418).forEach { width ->
            val withoutButtons = ExplorerRowCompaction.resolve(file(width, actions = 0))
            val withButtons = ExplorerRowCompaction.resolve(file(width))
            assertEquals("width $width", withoutButtons.iconHidden, withButtons.iconHidden)
        }
    }

    @Test
    fun `a row not measured yet keeps every part`() {
        assertEquals(Layout.FULL, ExplorerRowCompaction.resolve(file(0)))
        assertEquals(Layout.FULL, ExplorerRowCompaction.resolve(file(-1)))
    }

    @Test
    fun `directory rows hide the icon, then the date`() {
        // The card leaves about 9dp of a column for its margins and shadow.
        assertEquals(Layout(false, false, 139), ExplorerRowCompaction.resolve(directory(231)))
        assertEquals(Layout(false, false, 108), ExplorerRowCompaction.resolve(directory(200)))
        assertEquals(Layout(actionsCollapsed = false, iconHidden = true, textWidth = 123), ExplorerRowCompaction.resolve(directory(171)))
        assertEquals(Layout(false, true, 82), ExplorerRowCompaction.resolve(directory(130)))
        // Four columns on XQ-AT72 in portrait: the more button has the width of the file rows from the start.
        assertEquals(Layout(false, true, 47), ExplorerRowCompaction.resolve(directory(95)))
        assertEquals(true, ExplorerRowCompaction.dateShown(123, 87))
        assertEquals(true, ExplorerRowCompaction.dateShown(87, 87))
        assertEquals(false, ExplorerRowCompaction.dateShown(82, 87))
    }

    @Test
    fun `a project folder collapses its run and edit buttons before its icon hides`() {
        assertEquals(Layout(false, false, 136), ExplorerRowCompaction.resolve(directory(300, actions = 72)))
        assertEquals(Layout(actionsCollapsed = true, iconHidden = false, textWidth = 158), ExplorerRowCompaction.resolve(directory(250, actions = 72)))
        assertEquals(Layout(true, true, 123), ExplorerRowCompaction.resolve(directory(171, actions = 72)))
        // A Python project runs only: one button.
        assertEquals(Layout(false, false, 92), ExplorerRowCompaction.resolve(directory(220, actions = 36)))
    }

    @Test
    fun `the size wins over the date on the second line`() {
        // "2026-11-07 10:11" (87), a gap (6) and "176 B" (30) or "999.99 MiB" (58).
        assertEquals(SecondLine(dateShown = true, sizeShown = true), ExplorerRowCompaction.secondLine(available = 153, date = 87, separator = 6, size = 30))
        assertEquals(SecondLine(true, true), ExplorerRowCompaction.secondLine(available = 123, date = 87, separator = 6, size = 30))
        assertEquals(SecondLine(dateShown = false, sizeShown = true), ExplorerRowCompaction.secondLine(available = 143, date = 87, separator = 6, size = 58))
        assertEquals(SecondLine(false, true), ExplorerRowCompaction.secondLine(available = 48, date = 87, separator = 6, size = 30))
        assertEquals(SecondLine(dateShown = false, sizeShown = false), ExplorerRowCompaction.secondLine(available = 48, date = 87, separator = 6, size = 58))
        assertEquals(SecondLine(false, false), ExplorerRowCompaction.secondLine(available = -16, date = 87, separator = 6, size = 30))
        // Texts not loaded yet take no room.
        assertEquals(SecondLine(true, true), ExplorerRowCompaction.secondLine(available = 48, date = 0, separator = 6, size = 0))
        // A full row reports no limit.
        assertEquals(SecondLine(true, true), ExplorerRowCompaction.secondLine(available = Layout.FULL.textWidth, date = 87, separator = 6, size = 58))
    }

}
