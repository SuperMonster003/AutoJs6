package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerRecentList
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.FavoriteAction
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Input
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.MoreRow
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.RecentToggle
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * [ExplorerPathMenuSections] (docs/explorer/ROADMAP.md P3.1 - P3.3, T13): the order of D6, the favorites with the
 * working directory fixed first (D5, Q4 (a)), the recent items (D9, Q7 (a)), directories only for hosts that pick a
 * file (Q2 (a)), the "More" rows, the favorite path action, moving a favorite up past hidden entries, the second line of
 * a row, and the row "Columns" with its summary (D13, P4.7).
 *
 * zh-CN: [ExplorerPathMenuSections] (ROADMAP P3.1 - P3.3, T13): D6 的顺序, 工作目录固定首行的收藏 (D5, Q4 (a)), 最近访问
 * (D9, Q7 (a)), 选择文件的宿主只列目录 (Q2 (a)), "更多" 区的行, 路径操作 "收藏", 越过隐藏条目上移收藏, 行的第二行文字, 以及
 * "列数" 行与其副标题 (D13, P4.7).
 */
class ExplorerPathMenuSectionsTest {

    private val home = "/storage/emulated/0/Scripts"

    private fun favorite(path: String, directory: Boolean = true, name: String = "") = ExplorerFavoriteList.Entry(path, name.ifEmpty { path.substringAfterLast('/') }, directory, 0L)

    private fun recent(count: Int, files: Int = 0): List<ExplorerRecentList.Entry> =
        (0 until count).map { ExplorerRecentList.Entry("/storage/emulated/0/d$it", true, 100L - it) } +
            (0 until files).map { ExplorerRecentList.Entry("/storage/emulated/0/f$it.js", false, 50L - it) }

    private fun input(
        favorites: List<ExplorerFavoriteList.Entry> = emptyList(),
        recent: List<ExplorerRecentList.Entry> = emptyList(),
        enabled: Boolean = true,
        listsFiles: Boolean = true,
        missing: Set<String> = emptySet(),
        recentExpanded: Boolean = false,
        moreExpanded: Boolean = false,
    ) = Input(home, favorites, recent, enabled, listsFiles, missing, recentExpanded, moreExpanded)

    @Test
    fun theSectionsFollowD6WithoutHeadingsOfStorageOrDisplayOptions() {
        val layout = ExplorerPathMenuSections.resolve(input(recent = recent(2)))
        assertEquals(
            listOf(
                Section.NAVIGATION, Section.PATH_ACTIONS, Section.FAVORITES, Section.RECENT, Section.STORAGE,
                Section.ACCESS_MODE, Section.HIDDEN_FILES, Section.EXTENSIONS, Section.MORE,
            ),
            layout.sections,
        )
        // No recent items: the section is left out, the favorites stay (with the working directory and the hint).
        val empty = ExplorerPathMenuSections.resolve(input())
        assertFalse(Section.RECENT in empty.sections)
        assertEquals(listOf(home), empty.favorites.map { it.path })
        assertTrue(empty.showFavoritesHint)
    }

    @Test
    fun theMoreRowsShowOnlyWhileExpanded() {
        assertEquals(emptyList<MoreRow>(), ExplorerPathMenuSections.resolve(input()).moreRows)
        assertEquals(
            listOf(MoreRow.ANDROID_DATA, MoreRow.ANDROID_OBB, MoreRow.PRIVILEGED_BACKUPS, MoreRow.FILE_MANAGER_SETTINGS),
            ExplorerPathMenuSections.resolve(input(moreExpanded = true)).moreRows,
        )
        assertEquals(Section.MORE, ExplorerPathMenuSections.resolve(input(moreExpanded = true)).sections.last())
    }

    @Test
    fun theWorkingDirectoryIsFixedFirstAndMissingFavoritesStayGreyed() {
        val layout = ExplorerPathMenuSections.resolve(
            input(
                favorites = listOf(favorite("/storage/emulated/0/Download"), favorite("$home/"), favorite("/storage/emulated/0/a.js", false, "Main")),
                missing = setOf("/storage/emulated/0/Download"),
            ),
        )
        val rows = layout.favorites
        assertEquals(listOf(home, "/storage/emulated/0/Download", "/storage/emulated/0/a.js"), rows.map { it.path })
        assertTrue(rows[0].workingDirectory)
        assertEquals("Scripts", rows[0].name)
        assertFalse(rows[0].canMoveUp)
        assertTrue(rows[1].missing)
        assertFalse(rows[1].canMoveUp)
        assertFalse(rows[2].missing)
        assertTrue(rows[2].canMoveUp)
        assertEquals("Main", rows[2].name)
        assertFalse(layout.showFavoritesHint)
    }

    @Test
    fun hostsThatPickAFileListDirectoriesOnly() {
        val favorites = listOf(favorite("/x/a.js", false), favorite("/x/lib"), favorite("/x/b.js", false), favorite("/x/out"))
        val layout = ExplorerPathMenuSections.resolve(input(favorites = favorites, recent = recent(3, files = 4), listsFiles = false))
        assertEquals(listOf(home, "/x/lib", "/x/out"), layout.favorites.map { it.path })
        assertFalse(layout.favorites[1].canMoveUp)
        assertTrue(layout.favorites[2].canMoveUp)
        assertTrue(layout.recent.all { it.directory })
        assertEquals(3, layout.recent.size)
        assertNull(layout.recentToggle)
        // Only file favorites: the hint shows, as no row is listed below the working directory.
        assertTrue(ExplorerPathMenuSections.resolve(input(favorites = listOf(favorite("/x/a.js", false)), listsFiles = false)).showFavoritesHint)
        // The browsing hosts list both.
        assertEquals(5, ExplorerPathMenuSections.resolve(input(favorites = favorites)).favorites.size)
        assertEquals(7, ExplorerPathMenuSections.recentCount(input(recent = recent(3, files = 4))))
    }

    @Test
    fun recentItemsShowFiveUntilExpanded() {
        val collapsed = ExplorerPathMenuSections.resolve(input(recent = recent(8, files = 2)))
        assertEquals(5, collapsed.recent.size)
        assertEquals("/storage/emulated/0/d0", collapsed.recent.first().path)
        assertEquals(RecentToggle.SHOW_ALL, collapsed.recentToggle)
        val expanded = ExplorerPathMenuSections.resolve(input(recent = recent(8, files = 2), recentExpanded = true))
        assertEquals(10, expanded.recent.size)
        assertEquals(RecentToggle.SHOW_LESS, expanded.recentToggle)
        // Exactly five: no toggle.
        assertNull(ExplorerPathMenuSections.resolve(input(recent = recent(5))).recentToggle)
        // The working directory (recorded before it became one) is not listed: it is fixed in the favorites.
        val withHome = listOf(ExplorerRecentList.Entry(home, true, 200L)) + recent(5)
        val layout = ExplorerPathMenuSections.resolve(input(recent = withHome))
        assertFalse(layout.recent.any { it.path == home })
        assertNull(layout.recentToggle)
    }

    @Test
    fun recentItemsAreHiddenWhileRecordingIsOff() {
        val layout = ExplorerPathMenuSections.resolve(input(recent = recent(7), enabled = false))
        assertFalse(Section.RECENT in layout.sections)
        assertTrue(layout.recent.isEmpty())
        assertNull(layout.recentToggle)
        assertEquals(0, ExplorerPathMenuSections.recentCount(input(recent = recent(7), enabled = false)))
        // Switched on again: the kept entries come back (Q7 (a)).
        assertEquals(5, ExplorerPathMenuSections.resolve(input(recent = recent(7))).recent.size)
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
    fun movingUpPassesEntriesTheMenuDoesNotShow() {
        val list = ExplorerFavoriteList(listOf(favorite("/x/lib"), favorite("/x/a.js", false), favorite(home), favorite("/x/out")))
        // A host that picks a file shows lib, out (home is the fixed row, a.js is a file): "out" goes above "lib".
        assertTrue(ExplorerPathMenuSections.moveUpPast(list, "/x/out", "/x/lib"))
        assertEquals(listOf("/x/out", "/x/lib", "/x/a.js", home), list.entries.map { it.path })
        // Already above, or unknown paths: nothing moves.
        assertFalse(ExplorerPathMenuSections.moveUpPast(list, "/x/out", "/x/lib"))
        assertFalse(ExplorerPathMenuSections.moveUpPast(list, "/x/none", "/x/lib"))
        assertFalse(ExplorerPathMenuSections.moveUpPast(list, "/x/lib", "/x/none"))
        // Neighbors: one step.
        assertTrue(ExplorerPathMenuSections.moveUpPast(list, "/x/a.js", "/x/lib"))
        assertEquals(listOf("/x/out", "/x/a.js", "/x/lib", home), list.entries.map { it.path })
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
        val main = ExplorerPathMenuSections.resolve(input(recent = recent(2)).copy(showsColumns = true))
        assertEquals(
            listOf(
                Section.NAVIGATION, Section.PATH_ACTIONS, Section.FAVORITES, Section.RECENT, Section.STORAGE,
                Section.ACCESS_MODE, Section.HIDDEN_FILES, Section.EXTENSIONS, Section.COLUMNS, Section.MORE,
            ),
            main.sections,
        )
        assertEquals(Section.MORE, ExplorerPathMenuSections.resolve(input(moreExpanded = true).copy(showsColumns = true)).sections.last())
        // File choosers, the floating script list and the pickers keep the automatic count and have no row (the default).
        assertFalse(Section.COLUMNS in ExplorerPathMenuSections.resolve(input()).sections)
        assertFalse(Section.COLUMNS in ExplorerPathMenuSections.resolve(input(listsFiles = false)).sections)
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
        // Fixed: the settings as they are.
        assertEquals("竖 2, 横 4", summary(2, 4, ExplorerColumnPolicy.Counts(2, 4)))
        assertEquals("Portrait 4, landscape 1", summary(4, 1, ExplorerColumnPolicy.Counts(4, 1), texts))
        // One on "auto": that one shows its count.
        assertEquals("竖 自动 (2), 横 4", summary(0, 4, ExplorerColumnPolicy.Counts(2, 4)))
        assertEquals("Portrait 3, landscape auto (3)", summary(3, 0, ExplorerColumnPolicy.Counts(3, 3), texts))
        // An old or hand-written value out of range reads as "auto".
        assertEquals("自动 (竖 1, 横 3)", summary(7, -1, ExplorerColumnPolicy.Counts(1, 3)))
    }
}
