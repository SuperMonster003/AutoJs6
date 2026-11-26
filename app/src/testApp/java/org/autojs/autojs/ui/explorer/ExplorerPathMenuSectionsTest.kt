package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerRecentList
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.FavoriteAction
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Input
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.MoreRow
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * [ExplorerPathMenuSections] (docs/explorer/ROADMAP.md P3.1 - P3.3, P6.1 / P6.3, T13 / T19): the order of the home page
 * (D6 / D19: the favorites and the recent items are buttons, no flat areas any more), the "More" rows, the entries of
 * the second-level pages (D17: every favorite in its stored order with pinned ones first and no fixed working directory
 * row, the recent items with "Record folders"), directories only for hosts that pick a file (Q2 (a)), the favorite
 * action of the current page, the second line of a missing favorite, and the row "Columns" with its summary (D13, P4.7).
 *
 * zh-CN: [ExplorerPathMenuSections] (ROADMAP P3.1 - P3.3, P6.1 / P6.3, T13 / T19): 主页的顺序 (D6 / D19: 收藏夹与最近访问为按钮,
 * 不再有平铺区), "更多" 区的行, 二级页的条目 (D17: 按存储顺序列出全部收藏, 置顶在前, 不再有固定的工作目录行; 最近访问受 "记录
 * 文件夹" 控制), 选择文件的宿主只列目录 (Q2 (a)), 当前页面的收藏操作, 不存在的收藏的第二行文字, 以及 "列数" 行与其副标题 (D13, P4.7).
 */
class ExplorerPathMenuSectionsTest {

    private val home = "/storage/emulated/0/Scripts"

    private fun favorite(path: String, directory: Boolean = true, name: String = "", pinned: Boolean = false) =
        ExplorerFavoriteList.Entry(path, name.ifEmpty { path.substringAfterLast('/') }, directory, 0L, pinned)

    private fun recent(count: Int, files: Int = 0): List<ExplorerRecentList.Entry> =
        (0 until count).map { ExplorerRecentList.Entry("/storage/emulated/0/d$it", true, 100L - it) } +
            (0 until files).map { ExplorerRecentList.Entry("/storage/emulated/0/f$it.js", false, 50L - it) }

    @Test
    fun theHomePageHasTheButtonsAndNoFlatFavoritesOrRecentAreas() {
        assertEquals(
            listOf(Section.NAVIGATION, Section.STORAGE, Section.ACCESS_MODE, Section.HIDDEN_FILES, Section.EXTENSIONS, Section.MORE),
            ExplorerPathMenuSections.resolve(Input()).sections,
        )
        // The favorites and the recent items are the last two buttons of the second row (D19).
        val buttons = ExplorerNavigationLayout.rows.flatMap { it.buttons }
        assertEquals(listOf(ExplorerNavigationLayout.Button.FAVORITES, ExplorerNavigationLayout.Button.RECENT), buttons.takeLast(2))
    }

    @Test
    fun theMoreRowsShowOnlyWhileExpanded() {
        assertEquals(emptyList<MoreRow>(), ExplorerPathMenuSections.resolve(Input()).moreRows)
        assertEquals(
            listOf(MoreRow.ANDROID_DATA, MoreRow.ANDROID_OBB, MoreRow.PRIVILEGED_BACKUPS, MoreRow.FILE_MANAGER_SETTINGS),
            ExplorerPathMenuSections.resolve(Input(moreExpanded = true)).moreRows,
        )
        assertEquals(Section.MORE, ExplorerPathMenuSections.resolve(Input(moreExpanded = true)).sections.last())
    }

    @Test
    fun theFavoritesPageListsEveryEntryInItsOrderWithMissingOnesGreyed() {
        val list = ExplorerFavoriteList(
            listOf(
                favorite("/storage/emulated/0/Download"),
                favorite("/storage/emulated/0/a.js", false, "Main"),
                favorite("/storage/emulated/0/Music", pinned = true),
            ),
        )
        val rows = ExplorerPathMenuSections.favoriteRows(list.entries, listsFiles = true, missing = setOf("/storage/emulated/0/Download"))
        // Pinned first, then the stored order; no fixed working directory row (D17).
        assertEquals(listOf("/storage/emulated/0/Music", "/storage/emulated/0/Download", "/storage/emulated/0/a.js"), rows.map { it.path })
        assertTrue(rows[0].pinned)
        assertTrue(rows[1].missing)
        assertFalse(rows[2].missing)
        assertEquals("Main", rows[2].name)
        assertFalse(rows.any { it.path == home })
        assertTrue(ExplorerPathMenuSections.favoriteRows(emptyList(), listsFiles = true).isEmpty())
    }

    @Test
    fun hostsThatPickAFileListDirectoriesOnly() {
        val favorites = listOf(favorite("/x/a.js", false), favorite("/x/lib"), favorite("/x/b.js", false), favorite("/x/out"))
        assertEquals(listOf("/x/lib", "/x/out"), ExplorerPathMenuSections.favoriteRows(favorites, listsFiles = false).map { it.path })
        assertEquals(4, ExplorerPathMenuSections.favoriteRows(favorites, listsFiles = true).size)
        val rows = ExplorerPathMenuSections.recentRows(recent(3, files = 4), historyEnabled = true, recordsDirectories = true, listsFiles = false, workingDirectory = home)
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.directory })
        assertEquals(7, ExplorerPathMenuSections.recentRows(recent(3, files = 4), true, true, true, home).size)
    }

    @Test
    fun theRecentPageFollowsRecordRecentItemsAndRecordFolders() {
        val entries = listOf(ExplorerRecentList.Entry(home, true, 200L)) + recent(3, files = 2)
        // Both on: everything but the working directory, which the "Home" button opens.
        val all = ExplorerPathMenuSections.recentRows(entries, historyEnabled = true, recordsDirectories = true, listsFiles = true, workingDirectory = "$home/")
        assertEquals(5, all.size)
        assertFalse(all.any { it.path == home })
        assertEquals("d0", all.first().name)
        // "Record folders" off: the folders stay stored but are not listed (D17, as Q7 (a)).
        val files = ExplorerPathMenuSections.recentRows(entries, historyEnabled = true, recordsDirectories = false, listsFiles = true, workingDirectory = home)
        assertEquals(listOf("/storage/emulated/0/f0.js", "/storage/emulated/0/f1.js"), files.map { it.path })
        // "Record recent items" off: nothing (Q7 (a)).
        assertTrue(ExplorerPathMenuSections.recentRows(entries, historyEnabled = false, recordsDirectories = true, listsFiles = true, workingDirectory = home).isEmpty())
        // Pinned entries keep their flag.
        val pinned = listOf(ExplorerRecentList.Entry("/x/p", true, 1L, pinned = true))
        assertTrue(ExplorerPathMenuSections.recentRows(pinned, true, true, true, home).single().pinned)
    }

    @Test
    fun theFavoriteActionOfTheCurrentPage() {
        val favorites = listOf(favorite("/storage/emulated/0/Download"))
        assertEquals(FavoriteAction.ADD, ExplorerPathMenuSections.favoriteActionFor("/storage/emulated/0/Music", true, home, favorites))
        assertEquals(FavoriteAction.REMOVE, ExplorerPathMenuSections.favoriteActionFor("/storage/emulated/0/Download/", true, home, favorites))
        assertEquals(FavoriteAction.UNAVAILABLE, ExplorerPathMenuSections.favoriteActionFor("$home/", true, home, favorites))
        assertEquals(FavoriteAction.UNAVAILABLE, ExplorerPathMenuSections.favoriteActionFor("/storage/emulated/0/Music", false, home, favorites))
        assertEquals(FavoriteAction.UNAVAILABLE, ExplorerPathMenuSections.favoriteActionFor(null, true, home, favorites))
    }

    @Test
    fun theSecondLineShowsTheParentWithTheStorageTitle() {
        val root = "/storage/emulated/0"
        assertEquals("Internal storage", ExplorerPathMenuSections.displayParent("$root/Scripts", root, "Internal storage"))
        assertEquals("Internal storage/Scripts/lib", ExplorerPathMenuSections.displayParent("$root/Scripts/lib/a.js", "$root/", "Internal storage"))
        assertEquals("/storage/1234-5678/Music", ExplorerPathMenuSections.displayParent("/storage/1234-5678/Music/a.mp3", root, "Internal storage"))
        assertEquals("/", ExplorerPathMenuSections.displayParent("/sdcard", root, "Internal storage"))
        // A sibling whose name starts with the root's name is not inside the root.
        assertEquals("/storage/emulated/01", ExplorerPathMenuSections.displayParent("/storage/emulated/01/a", root, "Internal storage"))
        assertEquals("/data", ExplorerPathMenuSections.displayParent("/data/a", null, "Internal storage"))
    }

    @Test
    fun theColumnsRowFollowsTheExtensionsOnlyInTheHostThatFollowsTheColumnSettings() {
        // D13 / appendix B Q13 (a), Q15 (a): the main file page shows the row after hidden files and extensions.
        assertEquals(
            listOf(
                Section.NAVIGATION, Section.STORAGE, Section.ACCESS_MODE, Section.HIDDEN_FILES, Section.EXTENSIONS,
                Section.COLUMNS, Section.MORE,
            ),
            ExplorerPathMenuSections.resolve(Input(showsColumns = true)).sections,
        )
        assertEquals(Section.MORE, ExplorerPathMenuSections.resolve(Input(moreExpanded = true, showsColumns = true)).sections.last())
        // File choosers, the floating script list and the pickers keep the automatic count and have no row (the default).
        assertFalse(Section.COLUMNS in ExplorerPathMenuSections.resolve(Input()).sections)
    }

    @Test
    fun theColumnsSummaryShowsTheCountsOnAutoAndTheSettingsOtherwise() {
        val texts = ExplorerPathMenuSections.ColumnsTexts(
            auto = "Auto (portrait %1\$d, landscape %2\$d)",
            fixed = "Portrait %1\$s, landscape %2\$s",
            autoValue = "auto (%1\$d)",
        )
        val zh = ExplorerPathMenuSections.ColumnsTexts(auto = "自动 (竖 %1\$d, 横 %2\$d)", fixed = "竖 %1\$s, 横 %2\$s", autoValue = "自动 (%1\$d)")
        fun summary(portrait: Int, landscape: Int, counts: ExplorerColumnPolicy.Counts, texts: ExplorerPathMenuSections.ColumnsTexts = zh) =
            ExplorerPathMenuSections.columnsSummary(ExplorerColumnPolicy.Settings(portrait, landscape), counts, texts, Locale.ROOT)
        // Both on "auto": the counts in use (tablet 720dp / 1152dp, appendix B Q13 (a)).
        assertEquals("自动 (竖 2, 横 3)", summary(0, 0, ExplorerColumnPolicy.Counts(2, 3)))
        assertEquals("Auto (portrait 1, landscape 3)", summary(0, 0, ExplorerColumnPolicy.Counts(1, 3), texts))
        // Fixed: the effective counts (a stored value above the limit of the display reads tightened).
        assertEquals("竖 2, 横 4", summary(2, 4, ExplorerColumnPolicy.Counts(2, 4)))
        assertEquals("Portrait 4, landscape 1", summary(4, 1, ExplorerColumnPolicy.Counts(4, 1), texts))
        assertEquals("竖 4, 横 10", summary(10, 16, ExplorerColumnPolicy.Counts(4, 10)))
        // One on "auto": that one shows its count.
        assertEquals("竖 自动 (2), 横 4", summary(0, 4, ExplorerColumnPolicy.Counts(2, 4)))
        assertEquals("Portrait 3, landscape auto (3)", summary(3, 0, ExplorerColumnPolicy.Counts(3, 3), texts))
        // A hand-written value out of range reads as "auto".
        assertEquals("自动 (竖 1, 横 3)", summary(17, -1, ExplorerColumnPolicy.Counts(1, 3)))
    }
}
