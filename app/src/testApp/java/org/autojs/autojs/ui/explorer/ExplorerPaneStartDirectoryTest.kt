package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * [ExplorerPaneStartDirectory] (docs/multi-column/ROADMAP.md P5.4, appendix A Q2): where a pane of the main file page
 * opens after a cold start.
 *
 * zh-CN: [ExplorerPaneStartDirectory] (docs/multi-column/ROADMAP.md P5.4, 附录 A Q2): 主界面文件页的一栏冷启动后打开的目录.
 */
class ExplorerPaneStartDirectoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val working = "/sdcard/Scripts"
    private val custom = listOf("/sdcard/Download", "", "/sdcard/Gone")
    private val last = listOf("/sdcard/Music", "/sdcard/Movies")
    private val usable: (String) -> Boolean = { it != "/sdcard/Gone" }

    private fun resolve(choice: PaneStartDirectory, pane: Int) =
        ExplorerPaneStartDirectory.resolve(choice, pane, custom, last, working, usable)

    @Test
    fun `the first pane always opens the working directory`() {
        PaneStartDirectory.entries.forEach { assertEquals(it.name, working, resolve(it, 0)) }
        assertEquals(working, resolve(PaneStartDirectory.CUSTOM, -1))
    }

    @Test
    fun `the working directory for every pane by default`() {
        (1..4).forEach { assertEquals(working, resolve(PaneStartDirectory.WORKING, it)) }
    }

    @Test
    fun `the last directory of each pane and the working directory for a pane without one`() {
        assertEquals("/sdcard/Music", resolve(PaneStartDirectory.LAST, 1))
        assertEquals("/sdcard/Movies", resolve(PaneStartDirectory.LAST, 2))
        assertEquals(working, resolve(PaneStartDirectory.LAST, 3))
    }

    @Test
    fun `the custom directory of each pane and the working directory for one unset, gone or beyond the list`() {
        assertEquals("/sdcard/Download", resolve(PaneStartDirectory.CUSTOM, 1))
        // Only pane 2 (index 1) set: pane 3 (index 2) falls back.
        assertEquals(working, resolve(PaneStartDirectory.CUSTOM, 2))
        // A directory deleted after it was chosen.
        assertEquals(working, resolve(PaneStartDirectory.CUSTOM, 3))
        assertEquals(working, resolve(PaneStartDirectory.CUSTOM, 4))
    }

    @Test
    fun `a directory is usable when it exists and can be read`() {
        val directory = folder.newFolder("pane")
        val file = folder.newFile("file.txt")
        assertTrue(ExplorerPaneStartDirectory.usable(directory.path))
        assertFalse(ExplorerPaneStartDirectory.usable(file.path))
        assertFalse(ExplorerPaneStartDirectory.usable(directory.path + "/missing"))
    }

    @Test
    fun `with directory fills the panes before it and drops the trailing empty ones`() {
        assertEquals(listOf("", "/b"), ExplorerPaneStartDirectory.withDirectory(emptyList(), 2, "/b"))
        assertEquals(listOf("/a", "/b"), ExplorerPaneStartDirectory.withDirectory(listOf("/a", "/old"), 2, "/b"))
        assertEquals(listOf("/a"), ExplorerPaneStartDirectory.withDirectory(listOf("/a", "/b"), 2, ""))
        assertEquals(emptyList<String>(), ExplorerPaneStartDirectory.withDirectory(listOf("", "/b"), 2, ""))
        assertEquals(listOf("/a"), ExplorerPaneStartDirectory.withDirectory(listOf("/a"), 0, "/b"))
    }
}
