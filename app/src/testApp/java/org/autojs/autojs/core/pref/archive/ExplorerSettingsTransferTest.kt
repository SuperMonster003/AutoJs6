package org.autojs.autojs.core.pref.archive

import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.TypedValue
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.store.StoreId
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.ui.explorer.ExplorerViewStateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/explorer/ROADMAP.md P2.1 (D4 / D9): the favorites, the recent items and the switch "Record recent items" are
 * settings of the "File manager" category, so an export writes them into `categories/explorer.json` and an import of
 * that category restores them; the expanded state of the path menu (T9) is a remembered state of `other` and stays out
 * of the category.
 *
 * zh-CN: ROADMAP P2.1 (D4 / D9): 收藏, 最近访问与开关 "记录最近访问" 是 "文件管理器" 分类的设置, 导出时写入
 * `categories/explorer.json`, 导入该分类时恢复; 路径菜单的展开状态 (T9) 是 `other` 的记忆型状态, 不在该分类中.
 */
class ExplorerSettingsTransferTest : DomainKeysTestBase() {

    private val noAction: (SettingsEffects.Entry) -> SettingsEffects.Action = { SettingsEffects.Action { } }

    @Test
    fun favoritesAndRecentItemsTravelWithTheFileManagerCategory() {
        val home = "/storage/emulated/0/Scripts"
        assertEquals(ExplorerFavoriteList.AddResult.ADDED, ExplorerKeys.editFavorites { it.add("$home/demo/", true, home, at = 1L) })
        assertEquals(ExplorerFavoriteList.AddResult.ADDED, ExplorerKeys.editFavorites { it.add("/storage/emulated/0/Download/a.js", false, home, name = "A", at = 2L) })
        // Directories are recorded while "Record folders" is on (off by default, docs/explorer/ROADMAP.md P6.4).
        ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.set(true)
        assertTrue(ExplorerKeys.recordRecentItem("$home/demo", true, at = 3L))
        assertTrue(ExplorerKeys.recordRecentItem("$home/demo/main.js", false, at = 4L))
        ExplorerKeys.EXPLORER_RECENT_HISTORY.set(false)
        MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.set(true)
        val favorites = ExplorerKeys.favorites()
        val recent = ExplorerKeys.recentItems()

        // Export: the stored JSON texts as they are, tagged json (T6).
        val category = SettingsSnapshot.capture(listOf(SettingCategory.EXPLORER)).category("explorer")!!
        val exported = category.stores.getValue(StoreId.DEFAULT.name)
        assertEquals(TypedValue("json", store.getString(ExplorerKeys.EXPLORER_FAVORITES.name, null)!!), exported[ExplorerKeys.EXPLORER_FAVORITES.name])
        assertEquals(TypedValue("json", store.getString(ExplorerKeys.EXPLORER_RECENT_ITEMS.name, null)!!), exported[ExplorerKeys.EXPLORER_RECENT_ITEMS.name])
        assertEquals(TypedValue("bool", false), exported[ExplorerKeys.EXPLORER_RECENT_HISTORY.name])
        assertEquals(TypedValue("bool", true), exported[ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.name])
        assertFalse(MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.name in exported)
        val other = SettingsSnapshot.capture(listOf(SettingCategory.OTHER)).category("other")!!.stores.getValue(StoreId.DEFAULT.name)
        assertEquals(TypedValue("bool", true), other[MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.name])

        // The category file as the archive holds it.
        val file = SettingsSnapshotCodec.decodeCategoryText(SettingsSnapshotCodec.categoryText(category))

        // Import into cleared settings: the four keys come back.
        store.clear(commit = true)
        assertEquals(0, ExplorerKeys.favorites().size)
        assertTrue(ExplorerKeys.EXPLORER_RECENT_HISTORY.get())
        val plan = SettingsImportPlanner.plan(listOf(file), listOf("explorer"), ImportEnvironment())
        assertEquals(emptyList<ImportPlan.Skip>(), plan.skips)
        assertEquals(
            setOf(
                ExplorerKeys.EXPLORER_FAVORITES.name, ExplorerKeys.EXPLORER_RECENT_ITEMS.name, ExplorerKeys.EXPLORER_RECENT_HISTORY.name,
                ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.name,
            ),
            plan.puts.map { it.name }.toSet(),
        )
        SettingsImportApplier.apply(plan, noAction)
        assertEquals(favorites, ExplorerKeys.favorites())
        assertEquals(recent, ExplorerKeys.recentItems())
        assertFalse(ExplorerKeys.EXPLORER_RECENT_HISTORY.get())
        assertTrue(ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.get())
        assertFalse(MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.isStored())
    }

    @Test
    fun theStartDirectoryOfPanesTwoAndUpTravelsWithTheFileManagerCategory() {
        // docs/multi-column/ROADMAP.md P5.4: the choice and the custom directories are settings of the "File manager"
        // category; the last directory of each pane is a remembered state of `other` and stays out of the category.
        ExplorerKeys.setPaneStartDirectory(ExplorerKeys.PaneStartDirectory.CUSTOM)
        ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES.set(listOf("/Download", "", "file:///data/local/tmp/a"))
        ExplorerViewStateStore.recordPaneDirectory(1, "/sdcard/Music")
        val directories = store.getString(ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES.name, null)!!

        val category = SettingsSnapshot.capture(listOf(SettingCategory.EXPLORER)).category("explorer")!!
        val exported = category.stores.getValue(StoreId.DEFAULT.name)
        assertTrue(ExplorerKeys.EXPLORER_PANE_START_DIRECTORY.name in exported)
        assertEquals(TypedValue("json", directories), exported[ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES.name])
        assertFalse(MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.name in exported)
        val other = SettingsSnapshot.capture(listOf(SettingCategory.OTHER)).category("other")!!.stores.getValue(StoreId.DEFAULT.name)
        assertTrue(MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.name in other)

        val file = SettingsSnapshotCodec.decodeCategoryText(SettingsSnapshotCodec.categoryText(category))
        store.clear(commit = true)
        assertEquals(ExplorerKeys.PaneStartDirectory.WORKING, ExplorerKeys.paneStartDirectory())
        val plan = SettingsImportPlanner.plan(listOf(file), listOf("explorer"), ImportEnvironment())
        assertEquals(emptyList<ImportPlan.Skip>(), plan.skips)
        assertEquals(
            setOf(ExplorerKeys.EXPLORER_PANE_START_DIRECTORY.name, ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES.name),
            plan.puts.map { it.name }.toSet(),
        )
        SettingsImportApplier.apply(plan, noAction)
        assertEquals(ExplorerKeys.PaneStartDirectory.CUSTOM, ExplorerKeys.paneStartDirectory())
        assertEquals(directories, store.getString(ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES.name, null))
        assertFalse(MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.isStored())

        // An object is no list of directories.
        val name = ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES.name
        val refused = SettingsImportPlanner.plan(
            listOf(SettingsSnapshotCodec.Decoded(SettingsSnapshot.Category("explorer", linkedMapOf(StoreId.DEFAULT.name to mapOf(name to TypedValue("json", "{\"a\": 1}")))), emptyList())),
            listOf("explorer"),
            ImportEnvironment(),
        )
        assertEquals(SkipReason.INVALID_VALUE, refused.skips.single().reason)
    }

    @Test
    fun anImportNormalizesTheListsAndRefusesOtherShapes() {
        val name = ExplorerKeys.EXPLORER_FAVORITES.name
        fun planOf(value: TypedValue) = SettingsImportPlanner.plan(
            listOf(SettingsSnapshotCodec.Decoded(SettingsSnapshot.Category("explorer", linkedMapOf(StoreId.DEFAULT.name to mapOf(name to value))), emptyList())),
            listOf("explorer"),
            ImportEnvironment(),
        )
        // A list written by hand or by an older version: written in the normalized form of the codec.
        val lenient = planOf(TypedValue("json", "[{\"path\": \"/a/b/\"}, {\"path\": \"/a/b\"}, \"/c\"]"))
        assertEquals(
            "[{\"path\":\"/a/b\",\"name\":\"b\",\"directory\":true,\"addedAt\":0},{\"path\":\"/c\",\"name\":\"c\",\"directory\":true,\"addedAt\":0}]",
            lenient.puts.single().value,
        )
        // An object is no list of favorites (D9 INVALID_VALUE), a text that is no JSON was exported as a string (TYPE_MISMATCH).
        assertEquals(SkipReason.INVALID_VALUE, planOf(TypedValue("json", "{\"path\": \"/a\"}")).skips.single().reason)
        assertEquals(SkipReason.TYPE_MISMATCH, planOf(TypedValue("string", "[/a")).skips.single().reason)
        assertEquals("[]", SettingsJson.stringify(ExplorerFavoriteList.CODEC.encode(ExplorerKeys.EXPLORER_FAVORITES.get())))
    }
}
