package org.autojs.autojs.ui.explorer

import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExplorerDialogWidthTest {

    // 560dp at density 2.5 (Xiaomi Pad 6 Pro).
    private val max = 1400

    @Test
    fun `dialogs within the bound keep their width`() {
        // material-dialogs on a phone (356dp) and on sw720dp portrait (496dp).
        assertNull(ExplorerDialogWidth.cappedWidth(width = 935, available = 1080, max = 1470))
        assertNull(ExplorerDialogWidth.cappedWidth(width = 1240, available = 1800, max = max))
        assertNull(ExplorerDialogWidth.cappedWidth(width = max, available = 2880, max = max))
    }

    @Test
    fun `wider dialogs are trimmed to the bound`() {
        // material-dialogs on sw720dp landscape: 564dp.
        assertEquals(max, ExplorerDialogWidth.cappedWidth(width = 1410, available = 2880, max = max))
        assertEquals(max, ExplorerDialogWidth.cappedWidth(width = 2800, available = 2880, max = max))
    }

    @Test
    fun `match parent resolves to the available width and wrap content is left alone`() {
        assertEquals(max, ExplorerDialogWidth.cappedWidth(ViewGroup.LayoutParams.MATCH_PARENT, available = 2880, max = max))
        assertNull(ExplorerDialogWidth.cappedWidth(ViewGroup.LayoutParams.MATCH_PARENT, available = 1080, max = max))
        assertNull(ExplorerDialogWidth.cappedWidth(ViewGroup.LayoutParams.WRAP_CONTENT, available = 2880, max = max))
        assertNull(ExplorerDialogWidth.cappedWidth(width = 2880, available = 2880, max = 0))
    }
}
