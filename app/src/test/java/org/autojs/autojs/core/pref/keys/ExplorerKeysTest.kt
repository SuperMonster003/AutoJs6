package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.SettingKind
import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerShortcutClickAction
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExplorerKeys] (docs/settings/ROADMAP.md P2.2): the readings that `WorkingDirectoryUtils`, the explorer views and
 * menus, `ScriptOperations`, the batch rename history (the former `BatchRenameHistoryPrefs`, removed in P5.2) and the
 * former `Pref.isHiddenFilesShown` / file extension getters (removed in P14.1) forward to.
 *
 * zh-CN: [ExplorerKeys] (ROADMAP P2.2): `WorkingDirectoryUtils`, 文件管理器视图与菜单, `ScriptOperations`, 批量重命名历史, 以及
 * 原 `Pref.isHiddenFilesShown` / 文件扩展名读取 (P14.1 已删除) 所转发的读法 (原 `BatchRenameHistoryPrefs` 已于 P5.2 删除).
 */
class ExplorerKeysTest : DomainKeysTestBase() {

    @Test
    fun workingDirectoryDefaultsToTheResourceAndDeploysADirectory() {
        // 10 since P4.2 declared the four sort keys of ExplorerItemManager.SortConfig (appendix C Q18), 13 since the
        // favorites, the recent items and their switch (docs/explorer/ROADMAP.md P2.1), 15 since the column settings for
        // portrait and landscape (docs/explorer/ROADMAP.md P4.6), 17 since the tap action of the favorites and the recent
        // items and the switch "Record folders" (docs/explorer/ROADMAP.md P6.4), 18 since the menu layout
        // (docs/explorer/ROADMAP.md P7.4), 23 since the display mode, the panes and the columns per pane
        // (docs/multi-column/ROADMAP.md P2.1), 25 since the start directory of panes 2 and up and their custom
        // directories (docs/multi-column/ROADMAP.md P5.4), 26 since the direction of the pinch (P11.1).
        assertEquals(26, ExplorerKeys.keys.size)
        assertEquals("/Scripts", ExplorerKeys.WORKING_DIRECTORY.get())
        assertEquals(DeploymentKind.CREATE_DIRECTORY, ExplorerKeys.WORKING_DIRECTORY.deployment)
        assertFalse(ExplorerKeys.WORKING_DIRECTORY.isStored())
        ExplorerKeys.WORKING_DIRECTORY.set("/Scripts/sub")
        assertEquals("/Scripts/sub", store.getString(key("key_working_directory"), null))
    }

    @Test
    fun hiddenFilesAreShownOnlyForTheShowKey() {
        assertFalse(ExplorerKeys.isHiddenFilesShown)
        ExplorerKeys.HIDDEN_FILES.set(key("key_hidden_files_show"))
        assertTrue(ExplorerKeys.isHiddenFilesShown)
        ExplorerKeys.HIDDEN_FILES.set(key("key_hidden_files_not_show"))
        assertFalse(ExplorerKeys.isHiddenFilesShown)
        store.put(ExplorerKeys.HIDDEN_FILES.name, "key_\$_hidden_files_removed")
        assertFalse(ExplorerKeys.isHiddenFilesShown)
    }

    @Test
    fun fileExtensionsMatchExactlyOneChoice() {
        // The default shows every extension (R.string.default_key_file_extensions).
        assertEquals(listOf(true, false, false), extensions())
        ExplorerKeys.FILE_EXTENSIONS.set(key("key_file_extensions_show_all_but_executable"))
        assertEquals(listOf(false, true, false), extensions())
        ExplorerKeys.FILE_EXTENSIONS.set(key("key_file_extensions_not_show"))
        assertEquals(listOf(false, false, true), extensions())
        // A key out of the candidates matches none, as the old string comparisons did (R2).
        store.put(ExplorerKeys.FILE_EXTENSIONS.name, "key_\$_file_extensions_removed")
        assertEquals(listOf(false, false, false), extensions())
        assertEquals("key_\$_file_extensions_removed", ExplorerKeys.FILE_EXTENSIONS.storedKeyOrDefault())
    }

    @Test
    fun playbackHistoryAndDefaultPrefix() {
        assertFalse(ExplorerKeys.EXPLORER_PLAYBACK_HISTORY.get())
        ExplorerKeys.EXPLORER_PLAYBACK_HISTORY.set(true)
        assertTrue(ExplorerKeys.EXPLORER_PLAYBACK_HISTORY.get())
        assertEquals(0, ExplorerKeys.EXPLORER_FILE_DEFAULT_PREFIX.get())
        ExplorerKeys.EXPLORER_FILE_DEFAULT_PREFIX.set(2)
        assertEquals(2, store.getInt(key("key_explorer_file_default_prefix"), 0))
    }

    @Test
    fun batchRenameRetentionFallsBackToTheDefault() {
        assertEquals(20, ExplorerKeys.batchRenameHistoryRetention())
        ExplorerKeys.setBatchRenameHistoryRetention(50)
        assertEquals(50, ExplorerKeys.batchRenameHistoryRetention())
        store.put(ExplorerKeys.BATCH_RENAME_HISTORY_RETENTION.name, 33)
        assertEquals(20, ExplorerKeys.batchRenameHistoryRetention())
        assertThrows(IllegalArgumentException::class.java) { ExplorerKeys.setBatchRenameHistoryRetention(33) }
    }

    @Test
    fun favoritesAndRecentItemsAreJsonSettingsOfTheFileManager() {
        listOf(ExplorerKeys.EXPLORER_FAVORITES, ExplorerKeys.EXPLORER_RECENT_ITEMS, ExplorerKeys.EXPLORER_RECENT_HISTORY).forEach {
            assertEquals(it.name, SettingCategory.EXPLORER, it.category)
            assertFalse(it.name, it.isStored())
        }
        assertEquals(key("key_explorer_favorites"), ExplorerKeys.EXPLORER_FAVORITES.name)
        assertEquals(key("key_explorer_recent_items"), ExplorerKeys.EXPLORER_RECENT_ITEMS.name)
        assertEquals(key("key_explorer_recent_history"), ExplorerKeys.EXPLORER_RECENT_HISTORY.name)
        assertEquals("json", ExplorerKeys.EXPLORER_FAVORITES.type.tag)
        assertEquals("[]", ExplorerKeys.EXPLORER_FAVORITES.defaultText)
        assertEquals("[]", ExplorerKeys.EXPLORER_RECENT_ITEMS.defaultText)
        // On by default (D9, res/values/bools.xml).
        assertTrue(ExplorerKeys.EXPLORER_RECENT_HISTORY.get())
        assertEquals(0, ExplorerKeys.favorites().size)
        assertTrue(ExplorerKeys.recentItems().isEmpty)
        // The expanded state of the path menu is a remembered state (T9): `other`, collapsed by default.
        assertEquals(key("key_explorer_path_menu_more_expanded"), MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.name)
        assertEquals(SettingKind.STATE, MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.kind)
        assertEquals(SettingCategory.OTHER, MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.category)
        assertFalse(MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.get())
    }

    @Test
    fun columnSettingsAreAutoByDefaultAndReadOutOfRangeValuesAsAuto() {
        // docs/explorer/ROADMAP.md P4.6 (D13): two Enum settings of the file manager category, "auto" (0) by default;
        // 1 to 16 since docs/multi-column/ROADMAP.md P1.2 (the dialogs offer what the display holds, D1 / T1).
        val portrait = ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT
        val landscape = ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE
        assertEquals(key("key_explorer_columns_portrait"), portrait.name)
        assertEquals(key("key_explorer_columns_landscape"), landscape.name)
        listOf(portrait, landscape).forEach {
            assertEquals(it.name, SettingCategory.EXPLORER, it.category)
            assertFalse(it.name, it.isStored())
            assertEquals(it.name, key("key_explorer_columns_auto"), it.storedKeyOrDefault())
            assertEquals(it.name, (listOf("auto") + (1..16).map(Int::toString)).map { suffix -> key("key_explorer_columns_$suffix") }, it.candidates)
        }
        assertEquals(ColumnPolicy.STORED_MAX, ExplorerKeys.EXPLORER_COLUMNS_MAX)
        assertEquals(0, ExplorerKeys.columnsSetting(landscape = false))
        assertEquals(0, ExplorerKeys.columnsSetting(landscape = true))
        // Each orientation keeps its own value.
        ExplorerKeys.setColumnsSetting(landscape = false, columns = 3)
        ExplorerKeys.setColumnsSetting(landscape = true, columns = 4)
        assertEquals(key("key_explorer_columns_3"), store.getString(portrait.name, null))
        assertEquals(key("key_explorer_columns_4"), store.getString(landscape.name, null))
        assertEquals(3, ExplorerKeys.columnsSetting(landscape = false))
        assertEquals(4, ExplorerKeys.columnsSetting(landscape = true))
        ExplorerKeys.setColumnsSetting(landscape = true, columns = 0)
        assertEquals(key("key_explorer_columns_auto"), store.getString(landscape.name, null))
        assertEquals(0, ExplorerKeys.columnsSetting(landscape = true))
        assertEquals(3, ExplorerKeys.columnsSetting(landscape = false))
        // The keys written before (auto, 1 to 4) read back as they were; 5 to 16 are stored as their own keys.
        (0..ExplorerKeys.EXPLORER_COLUMNS_MAX).forEach { columns ->
            ExplorerKeys.setColumnsSetting(landscape = false, columns = columns)
            val suffix = if (columns == 0) "auto" else "$columns"
            assertEquals(key("key_explorer_columns_$suffix"), store.getString(portrait.name, null))
            assertEquals(columns, ExplorerKeys.columnsSetting(landscape = false))
        }
        listOf("auto", "1", "2", "3", "4").forEachIndexed { index, suffix ->
            store.put(portrait.name, "key_\$_explorer_columns_$suffix")
            assertEquals(index, ExplorerKeys.columnsSetting(landscape = false))
        }
        // A key out of the candidates (a hand-written value) or a value of another type reads as auto.
        store.put(portrait.name, "key_\$_explorer_columns_17")
        assertEquals(0, ExplorerKeys.columnsSetting(landscape = false))
        store.put(portrait.name, "key_\$_explorer_columns_0")
        assertEquals(0, ExplorerKeys.columnsSetting(landscape = false))
        store.put(portrait.name, 2)
        assertEquals(0, ExplorerKeys.columnsSetting(landscape = false))
        assertThrows(IllegalArgumentException::class.java) { ExplorerKeys.setColumnsSetting(landscape = false, columns = 17) }
        assertThrows(IllegalArgumentException::class.java) { ExplorerKeys.setColumnsSetting(landscape = false, columns = -1) }
        // The 17 choices are registered value constants (22 with the hidden files and the extensions, 25 with the
        // three tap actions of P6.4, 28 with the three display modes of docs/multi-column/ROADMAP.md P2.1, 31 with the three
        // start directories of panes 2 and up of P5.4, 33 with the two directions of the pinch of P11.1).
        val constants = ExplorerKeys.names.filter { it.kind == SettingKind.VALUE_CONSTANT }.size
        assertEquals(33, constants)
    }

    @Test
    fun theColumnSettingsOfThePluginListsShareTheChoicesOfTheFileList() {
        // docs/plugin-center/ROADMAP.md D19 / D25 with the values of the file list, 1 to 16 since docs/multi-column/ROADMAP.md P1.2.
        listOf(PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT, PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE).forEach {
            assertEquals(it.name, SettingCategory.PLUGIN_CENTER, it.category)
            assertEquals(it.name, key("key_explorer_columns_auto"), it.storedKeyOrDefault())
            assertEquals(it.name, ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT.candidates, it.candidates)
        }
        val portrait = PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.name
        assertEquals(0, PluginCenterKeys.columnsSetting(landscape = false))
        (0..ColumnPolicy.STORED_MAX).forEach { columns ->
            PluginCenterKeys.setColumnsSetting(landscape = true, columns = columns)
            assertEquals(columns, PluginCenterKeys.columnsSetting(landscape = true))
        }
        // Stored 1 to 4 (before P1.2) read back as they were; a stored 4 stays 4 on a phone that shows 2 in portrait
        // (the tightening is done when laid out, docs/multi-column/ROADMAP.md D1).
        listOf("auto", "1", "2", "3", "4").forEachIndexed { index, suffix ->
            store.put(portrait, "key_\$_explorer_columns_$suffix")
            assertEquals(index, PluginCenterKeys.columnsSetting(landscape = false))
        }
        store.put(portrait, "key_\$_explorer_columns_17")
        assertEquals(0, PluginCenterKeys.columnsSetting(landscape = false))
        assertThrows(IllegalArgumentException::class.java) { PluginCenterKeys.setColumnsSetting(landscape = false, columns = 17) }
        assertThrows(IllegalArgumentException::class.java) { PluginCenterKeys.setColumnsSetting(landscape = false, columns = -1) }
    }

    @Test
    fun shortcutClickActionAsksByDefaultAndReadsUnknownValuesAsAsk() {
        // docs/explorer/ROADMAP.md P6.4 (D17 / T21): an Enum setting of the file manager category, "ask" by default.
        val setting = ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION
        assertEquals(key("key_explorer_shortcut_click_action"), setting.name)
        assertEquals(SettingCategory.EXPLORER, setting.category)
        assertFalse(setting.isStored())
        assertEquals(listOf("ask", "default", "locate").map { key("key_explorer_shortcut_click_action_$it") }, setting.candidates)
        assertEquals(ExplorerShortcutClickAction.ASK, ExplorerKeys.shortcutClickAction())
        ExplorerShortcutClickAction.entries.forEach { action ->
            ExplorerKeys.setShortcutClickAction(action)
            assertEquals(action, ExplorerKeys.shortcutClickAction())
        }
        assertEquals(key("key_explorer_shortcut_click_action_locate"), store.getString(setting.name, null))
        // A key out of the candidates or a value of another type reads as "ask".
        store.put(setting.name, "key_\$_explorer_shortcut_click_action_removed")
        assertEquals(ExplorerShortcutClickAction.ASK, ExplorerKeys.shortcutClickAction())
        store.put(setting.name, 1)
        assertEquals(ExplorerShortcutClickAction.ASK, ExplorerKeys.shortcutClickAction())
    }

    @Test
    fun paneStartDirectoryIsTheWorkingDirectoryByDefaultAndReadsUnknownValuesAsIt() {
        // docs/multi-column/ROADMAP.md P5.4 (appendix A Q2): an Enum setting of the file manager category, the working
        // directory by default.
        val setting = ExplorerKeys.EXPLORER_PANE_START_DIRECTORY
        assertEquals(key("key_explorer_pane_start_directory"), setting.name)
        assertEquals(SettingCategory.EXPLORER, setting.category)
        assertFalse(setting.isStored())
        assertEquals(listOf("working", "last", "custom").map { key("key_explorer_pane_start_directory_$it") }, setting.candidates)
        assertEquals(PaneStartDirectory.WORKING, ExplorerKeys.paneStartDirectory())
        PaneStartDirectory.entries.forEach { choice ->
            ExplorerKeys.setPaneStartDirectory(choice)
            assertEquals(choice, ExplorerKeys.paneStartDirectory())
        }
        assertEquals(key("key_explorer_pane_start_directory_custom"), store.getString(setting.name, null))
        // A key out of the candidates or a value of another type reads as the working directory.
        store.put(setting.name, "key_\$_explorer_pane_start_directory_removed")
        assertEquals(PaneStartDirectory.WORKING, ExplorerKeys.paneStartDirectory())
        store.put(setting.name, 1)
        assertEquals(PaneStartDirectory.WORKING, ExplorerKeys.paneStartDirectory())
    }

    @Test
    fun paneStartDirectoriesAreStoredLikeTheWorkingDirectory() {
        // docs/multi-column/ROADMAP.md P5.4: a Json setting of the file manager category, no custom directories by default.
        val setting = ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES
        assertEquals(key("key_explorer_pane_start_directories"), setting.name)
        assertEquals(SettingCategory.EXPLORER, setting.category)
        assertEquals(SettingKind.SETTING, setting.kind)
        assertEquals("json", setting.type.tag)
        assertEquals("[]", setting.defaultText)
        assertFalse(setting.isStored())
        val root = "/storage/emulated/0"
        // Under the storage root a directory is stored relative to it, the root itself as "/" (not "", which means
        // "none"); outside it as a file URI; a value that is no absolute path counts as none; trailing nones are left out.
        val stored = ExplorerKeys.encodePaneStartDirectories(
            listOf("$root/Download", "", root, "/data/local/tmp/a b", "relative", "/a${0.toChar()}b", "", ""),
            root,
        )
        assertEquals(listOf("/Download", "", "/", "file:///data/local/tmp/a%20b"), stored)
        assertEquals(listOf("$root/Download", "", root, "/data/local/tmp/a b"), ExplorerKeys.decodePaneStartDirectories(stored, root))
        assertEquals(emptyList<String>(), ExplorerKeys.encodePaneStartDirectories(listOf("", "relative"), root))
        // A value written by hand without the leading slash still reads relative to the storage root.
        assertEquals(listOf("$root/Scripts", ""), ExplorerKeys.decodePaneStartDirectories(listOf("Scripts", ""), root))
    }

    @Test
    fun directoriesAreRecordedOnlyWhileRecordFoldersIsOn() {
        // docs/explorer/ROADMAP.md P6.4 (D17): "Record folders" is off by default, files are recorded anyway.
        val folders = ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES
        assertEquals(key("key_explorer_recent_records_directories"), folders.name)
        assertEquals(SettingCategory.EXPLORER, folders.category)
        assertFalse(folders.get())
        assertFalse(ExplorerKeys.recordRecentItem("/sdcard/Scripts", true, at = 1L))
        assertTrue(ExplorerKeys.recordRecentItem("/sdcard/Scripts/main.js", false, at = 2L))
        assertEquals(listOf("/sdcard/Scripts/main.js"), ExplorerKeys.recentItems().entries.map { it.path })
        folders.set(true)
        assertTrue(ExplorerKeys.recordRecentItem("/sdcard/Scripts", true, at = 3L))
        assertEquals(listOf("/sdcard/Scripts", "/sdcard/Scripts/main.js"), ExplorerKeys.recentItems().entries.map { it.path })
        // "Record recent items" off records neither kind.
        ExplorerKeys.EXPLORER_RECENT_HISTORY.set(false)
        assertFalse(ExplorerKeys.recordRecentItem("/sdcard/Download", true, at = 4L))
        assertFalse(ExplorerKeys.recordRecentItem("/sdcard/Download/a.js", false, at = 5L))
        assertEquals(2, ExplorerKeys.recentItems().size)
    }

    @Test
    fun editingTheFavoritesWritesOnlyAChange() {
        val name = ExplorerKeys.EXPLORER_FAVORITES.name
        assertEquals(ExplorerFavoriteList.AddResult.ADDED, ExplorerKeys.editFavorites { it.add("/sdcard/Scripts/demo/", true, "/sdcard/Scripts", at = 5L) })
        assertEquals("[{\"path\":\"/sdcard/Scripts/demo\",\"name\":\"demo\",\"directory\":true,\"addedAt\":5}]", store.getString(name, null))
        // No change, no write: a text written in another layout stays as it is.
        val handWritten = "[{\"path\": \"/sdcard/Scripts/demo\", \"name\": \"demo\", \"directory\": true, \"addedAt\": 5}]"
        store.edit { put(name, handWritten) }
        assertEquals(ExplorerFavoriteList.AddResult.ALREADY_ADDED, ExplorerKeys.editFavorites { it.add("/sdcard/Scripts/demo", true, null) })
        assertEquals(ExplorerFavoriteList.AddResult.WORKING_DIRECTORY, ExplorerKeys.editFavorites { it.add("/sdcard/Scripts", true, "/sdcard/Scripts/") })
        assertTrue(ExplorerKeys.editFavorites { "/sdcard/Scripts/demo" in it })
        assertEquals(handWritten, store.getString(name, null))
        assertTrue(ExplorerKeys.editFavorites { it.rename("/sdcard/Scripts/demo", "Demo") })
        assertEquals("Demo", ExplorerKeys.favorites().find("/sdcard/Scripts/demo")?.name)
        // A value that is no list of favorites reads as none.
        store.edit { put(name, "{\"path\": \"/a\"}") }
        assertEquals(0, ExplorerKeys.favorites().size)
        store.edit { put(name, 3) }
        assertEquals(0, ExplorerKeys.favorites().size)
    }

    @Test
    fun recentItemsAreRecordedOnlyWhileTheSwitchIsOn() {
        val name = ExplorerKeys.EXPLORER_RECENT_ITEMS.name
        // Directories are recorded while "Record folders" is on (off by default since P6.4).
        ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.set(true)
        assertTrue(ExplorerKeys.recordRecentItem("/sdcard/Scripts", true, at = 1L))
        assertTrue(ExplorerKeys.recordRecentItem("/sdcard/Scripts/main.js", false, at = 2L))
        assertFalse(ExplorerKeys.recordRecentItem("/sdcard/Scripts/main.js", false, at = 2L))
        val written = store.getString(name, null)
        assertEquals(
            "[{\"path\":\"/sdcard/Scripts/main.js\",\"directory\":false,\"at\":2},{\"path\":\"/sdcard/Scripts\",\"directory\":true,\"at\":1}]",
            written,
        )
        // Off: nothing is recorded and the entries stay (T6).
        ExplorerKeys.EXPLORER_RECENT_HISTORY.set(false)
        assertFalse(ExplorerKeys.recordRecentItem("/sdcard/Download", true, at = 3L))
        assertEquals(written, store.getString(name, null))
        assertEquals(2, ExplorerKeys.recentItems().size)
        // Pruning writes back only when an entry went.
        assertFalse(ExplorerKeys.editRecentItems { it.prune { true } })
        assertTrue(ExplorerKeys.editRecentItems { it.prune { entry -> entry.directory } })
        assertEquals(listOf("/sdcard/Scripts"), ExplorerKeys.recentItems().entries.map { it.path })
        // Clearing removes the stored list and keeps the switch.
        assertEquals(1, ExplorerKeys.clearRecentItems())
        assertFalse(ExplorerKeys.EXPLORER_RECENT_ITEMS.isStored())
        assertEquals(0, ExplorerKeys.clearRecentItems())
        assertFalse(ExplorerKeys.EXPLORER_RECENT_HISTORY.get())
        ExplorerKeys.EXPLORER_RECENT_HISTORY.set(true)
        assertTrue(ExplorerKeys.recordRecentItem("/sdcard/Download/", true, at = 4L))
        assertEquals(listOf("/sdcard/Download"), ExplorerKeys.recentItems().entries.map { it.path })
    }

    private fun extensions() = listOf(
        ExplorerKeys.isFileExtensionsShownForAll,
        ExplorerKeys.isFileExtensionsShownForAllButExecutable,
        ExplorerKeys.isFileExtensionsHidden,
    )
}
