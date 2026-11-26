package org.autojs.autojs.core.pref.archive

import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.TypedValue
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.store.StoreId
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.autojs.autojs.ui.explorer.ExplorerMenuIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * docs/explorer/ROADMAP.md P7.4 (D20 / T23): the menu layout is a setting of the "File manager" category, so an export
 * writes it into `categories/explorer.json` and an import of that category restores it; "Restore default" removes it.
 *
 * zh-CN: ROADMAP P7.4 (D20 / T23): 菜单布局是 "文件管理器" 分类的设置, 导出时写入 `categories/explorer.json`, 导入该分类时恢复;
 * "恢复默认" 删除存储值.
 */
class ExplorerMenuCustomizationTransferTest : DomainKeysTestBase() {

    private val noAction: (SettingsEffects.Entry) -> SettingsEffects.Action = { SettingsEffects.Action { } }

    @Test
    fun theLayoutTravelsWithTheFileManagerCategory() {
        assertEquals(ExplorerMenuCustomization.DEFAULT, ExplorerKeys.menuCustomization())
        val layout = ExplorerMenuCustomization(
            listOf(
                Item("action_rename"),
                Group("group:user:x", "Mine", children = listOf(Item(ExplorerMenuIds.pluginItem("org.example.gone", "a")), Item("action_send"))),
                Item("action_info", hidden = true),
            ),
        )
        ExplorerKeys.setMenuCustomization(layout)
        assertEquals(layout, ExplorerKeys.menuCustomization())

        val category = SettingsSnapshot.capture(listOf(SettingCategory.EXPLORER)).category("explorer")!!
        val exported = category.stores.getValue(StoreId.DEFAULT.name)
        val name = ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION.name
        assertEquals(TypedValue("json", store.getString(name, null)!!), exported[name])
        val file = SettingsSnapshotCodec.decodeCategoryText(SettingsSnapshotCodec.categoryText(category))

        // "Restore default" removes the value; an import of the category brings the layout back, the item of an
        // uninstalled plugin included.
        ExplorerKeys.setMenuCustomization(ExplorerMenuCustomization.DEFAULT)
        assertFalse(ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION.isStored())
        val plan = SettingsImportPlanner.plan(listOf(file), listOf("explorer"), ImportEnvironment())
        assertEquals(emptyList<ImportPlan.Skip>(), plan.skips)
        assertEquals(setOf(name), plan.puts.map { it.name }.toSet())
        SettingsImportApplier.apply(plan, noAction)
        assertEquals(layout, ExplorerKeys.menuCustomization())
    }
}
