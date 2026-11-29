package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPinchDirection
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The multi-column settings of the file list and the plugin lists (docs/multi-column/ROADMAP.md P2.1, T3): one set of
 * keys per page, the display mode tiled by default, the panes 2 and the columns per pane "Auto" by default; "Columns"
 * are the existing column keys (not migrated). Values of no choice read as the defaults, "Use default" removes all. The
 * direction of the pinch is one key both pages share (P11.1, T80 / T81).
 *
 * zh-CN: 文件列表与插件列表的多栏显示设置 (docs/multi-column/ROADMAP.md P2.1, T3): 每个界面一组键, 显示模式默认平铺, 分栏数默认 2,
 * 每栏列数默认 "自动"; "列数" 即现有的列数键 (不迁移). 不是候选值的存储值读作默认值, "使用默认值" 删除全部键. 双指缩放方向是两个界面
 * 共用的一个键 (P11.1, T80 / T81).
 */
class MultiColumnKeysTest : DomainKeysTestBase() {

    private val explorer get() = ExplorerKeys.MULTI_COLUMN
    private val pluginCenter get() = PluginCenterKeys.MULTI_COLUMN

    private val modeSuffixes = listOf("tiled", "split", "split_tiled")

    @Test
    fun theKeysOfBothPagesAreSettingsOfTheirCategoryWithTheDefaultsOfT3() {
        val explorerKeys = listOf(
            ExplorerKeys.EXPLORER_DISPLAY_MODE, ExplorerKeys.EXPLORER_PANES_PORTRAIT, ExplorerKeys.EXPLORER_PANES_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE,
        )
        val pluginKeys = listOf(
            PluginCenterKeys.PLUGIN_CENTER_DISPLAY_MODE, PluginCenterKeys.PLUGIN_CENTER_PANES_PORTRAIT, PluginCenterKeys.PLUGIN_CENTER_PANES_LANDSCAPE,
            PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT, PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE,
        )
        val names = listOf("display_mode", "panes_portrait", "panes_landscape", "pane_columns_portrait", "pane_columns_landscape")
        explorerKeys.zip(names).forEach { (setting, name) ->
            assertEquals(key("key_explorer_$name"), setting.name)
            assertEquals(setting.name, SettingCategory.EXPLORER, setting.category)
            assertTrue(setting.name, setting in ExplorerKeys.keys)
            assertFalse(setting.name, setting.isStored())
        }
        pluginKeys.zip(names).forEach { (setting, name) ->
            assertEquals(key("key_plugin_center_$name"), setting.name)
            assertEquals(setting.name, SettingCategory.PLUGIN_CENTER, setting.category)
            assertTrue(setting.name, setting in PluginCenterKeys.keys)
            assertFalse(setting.name, setting.isStored())
        }
        // The display mode: three choices in the order of MultiColumnMode, tiled by default; the plugin lists share
        // the choices and defaults of the file list.
        val modes = modeSuffixes.map { key("key_explorer_display_mode_$it") }
        assertEquals(modes, ExplorerKeys.EXPLORER_DISPLAY_MODE.candidates)
        assertEquals(modes, PluginCenterKeys.PLUGIN_CENTER_DISPLAY_MODE.candidates)
        assertEquals(key("key_explorer_display_mode_tiled"), ExplorerKeys.EXPLORER_DISPLAY_MODE.storedKeyOrDefault())
        assertEquals(key("key_explorer_display_mode_tiled"), PluginCenterKeys.PLUGIN_CENTER_DISPLAY_MODE.storedKeyOrDefault())
        // Panes: 2 in both orientations.
        listOf(ExplorerKeys.EXPLORER_PANES_PORTRAIT, ExplorerKeys.EXPLORER_PANES_LANDSCAPE, PluginCenterKeys.PLUGIN_CENTER_PANES_PORTRAIT, PluginCenterKeys.PLUGIN_CENTER_PANES_LANDSCAPE).forEach {
            assertEquals(it.name, MultiColumnPolicy.DEFAULT_PANES, it.get())
            assertEquals(it.name, "2", it.defaultText)
        }
        // Columns per pane: the 17 choices of the columns, "Auto" by default.
        listOf(
            ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE,
            PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT, PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE,
        ).forEach {
            assertEquals(it.name, ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT.candidates, it.candidates)
            assertEquals(it.name, key("key_explorer_columns_auto"), it.storedKeyOrDefault())
        }
        // Read through the stores: everything at its default, nothing stored.
        listOf(explorer, pluginCenter).forEach { store ->
            assertEquals(MultiColumnMode.TILED, store.mode())
            listOf(false, true).forEach { landscape ->
                assertEquals(ColumnPolicy.AUTO, store.read(MultiColumnGroup.COLUMNS, landscape))
                assertEquals(2, store.read(MultiColumnGroup.PANES, landscape))
                assertEquals(ColumnPolicy.AUTO, store.read(MultiColumnGroup.PANE_COLUMNS, landscape))
            }
            assertEquals(MultiColumnPolicy.Settings(), store.settings())
        }
    }

    @Test
    fun eachGroupAndOrientationIsWrittenToItsOwnKey() {
        explorer.setMode(MultiColumnMode.SPLIT_TILED)
        assertEquals(key("key_explorer_display_mode_split_tiled"), store.getString(key("key_explorer_display_mode"), null))
        assertEquals(MultiColumnMode.SPLIT_TILED, explorer.mode())
        MultiColumnMode.entries.forEachIndexed { index, mode ->
            explorer.setMode(mode)
            assertEquals(key("key_explorer_display_mode_${modeSuffixes[index]}"), store.getString(key("key_explorer_display_mode"), null))
            assertEquals(mode, explorer.mode())
        }

        explorer.write(MultiColumnGroup.PANES, landscape = true, value = 5)
        assertEquals(5, store.getInt(key("key_explorer_panes_landscape"), 0))
        assertEquals(5, explorer.read(MultiColumnGroup.PANES, landscape = true))
        assertEquals(2, explorer.read(MultiColumnGroup.PANES, landscape = false))
        assertFalse(ExplorerKeys.EXPLORER_PANES_PORTRAIT.isStored())

        explorer.write(MultiColumnGroup.PANE_COLUMNS, landscape = false, value = 3)
        assertEquals(key("key_explorer_columns_3"), store.getString(key("key_explorer_pane_columns_portrait"), null))
        assertEquals(3, explorer.read(MultiColumnGroup.PANE_COLUMNS, landscape = false))
        assertEquals(ColumnPolicy.AUTO, explorer.read(MultiColumnGroup.PANE_COLUMNS, landscape = true))
        explorer.write(MultiColumnGroup.PANE_COLUMNS, landscape = false, value = ColumnPolicy.AUTO)
        assertEquals(key("key_explorer_columns_auto"), store.getString(key("key_explorer_pane_columns_portrait"), null))

        // "Columns" are the existing keys of the column settings (T3: not migrated).
        explorer.write(MultiColumnGroup.COLUMNS, landscape = true, value = 4)
        assertEquals(4, ExplorerKeys.columnsSetting(landscape = true))
        ExplorerKeys.setColumnsSetting(landscape = false, columns = 7)
        assertEquals(7, explorer.read(MultiColumnGroup.COLUMNS, landscape = false))

        (1..ColumnPolicy.STORED_MAX).forEach { value ->
            listOf(false, true).forEach { landscape ->
                MultiColumnGroup.entries.forEach { group ->
                    explorer.write(group, landscape, value)
                    assertEquals("$group $landscape", value, explorer.read(group, landscape))
                }
            }
        }
        assertEquals(
            MultiColumnPolicy.Settings(
                mode = MultiColumnMode.SPLIT_TILED,
                columns = ColumnPolicy.Settings(16, 16),
                panes = MultiColumnPolicy.Panes(16, 16),
                paneColumns = ColumnPolicy.Settings(16, 16),
            ),
            explorer.settings(),
        )

        // Out of range: "Panes" have no "Auto".
        assertThrows(IllegalArgumentException::class.java) { explorer.write(MultiColumnGroup.PANES, false, 0) }
        assertThrows(IllegalArgumentException::class.java) { explorer.write(MultiColumnGroup.PANES, false, 17) }
        assertThrows(IllegalArgumentException::class.java) { explorer.write(MultiColumnGroup.COLUMNS, false, 17) }
        assertThrows(IllegalArgumentException::class.java) { explorer.write(MultiColumnGroup.PANE_COLUMNS, true, -1) }
    }

    @Test
    fun storedValuesOfNoChoiceReadAsTheDefaults() {
        val modeKey = key("key_explorer_display_mode")
        store.put(modeKey, "key_\$_explorer_display_mode_grid")
        assertEquals(MultiColumnMode.TILED, explorer.mode())
        store.put(modeKey, 1)
        assertEquals(MultiColumnMode.TILED, explorer.mode())

        val panesKey = key("key_explorer_panes_portrait")
        listOf(0, 17, -3).forEach {
            store.put(panesKey, it)
            assertEquals("$it", 2, explorer.read(MultiColumnGroup.PANES, landscape = false))
        }
        store.put(panesKey, "3")
        assertEquals(2, explorer.read(MultiColumnGroup.PANES, landscape = false))
        // A stored 16 stays 16 on a phone that holds 2 panes (tightened when laid out, D1).
        store.put(panesKey, 16)
        assertEquals(16, explorer.read(MultiColumnGroup.PANES, landscape = false))

        val paneColumnsKey = key("key_explorer_pane_columns_landscape")
        store.put(paneColumnsKey, "key_\$_explorer_columns_17")
        assertEquals(ColumnPolicy.AUTO, explorer.read(MultiColumnGroup.PANE_COLUMNS, landscape = true))
        store.put(paneColumnsKey, 2)
        assertEquals(ColumnPolicy.AUTO, explorer.read(MultiColumnGroup.PANE_COLUMNS, landscape = true))
        store.put(paneColumnsKey, "key_\$_explorer_columns_2")
        assertEquals(2, explorer.read(MultiColumnGroup.PANE_COLUMNS, landscape = true))
    }

    /**
     * The direction of the pinch (P11.1): one key of the category of the file manager, read and written through both
     * stores, enlarging the items by default; no choice and another type read as the default, "Use default" of either
     * page removes it.
     *
     * zh-CN: 双指缩放方向 (P11.1): 文件管理器分类的一个键, 经两个界面的存储读写, 默认放大条目; 不是候选值或类型不符的存储值读作默认值,
     * 任一界面的 "使用默认值" 都删除它.
     */
    @Test
    fun theDirectionOfThePinchIsOneKeyBothPagesShare() {
        val setting = ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION
        assertEquals(key("key_multi_column_pinch_direction"), setting.name)
        assertEquals(SettingCategory.EXPLORER, setting.category)
        assertTrue(setting in ExplorerKeys.keys)
        assertFalse(setting in PluginCenterKeys.keys)
        val choices = listOf("enlarge_items", "more_columns").map { key("key_multi_column_pinch_direction_$it") }
        assertEquals(choices, setting.candidates)
        assertEquals(choices[0], setting.storedKeyOrDefault())
        assertFalse(setting.isStored())

        val stores = listOf(explorer, pluginCenter)
        stores.forEach { assertEquals(MultiColumnPinchDirection.ENLARGE_ITEMS, it.pinchDirection()) }
        // Written through one page, read by both. zh-CN: 经一个界面写入, 两个界面都读到.
        stores.forEach { writer ->
            MultiColumnPinchDirection.entries.reversed().forEach { direction ->
                writer.setPinchDirection(direction)
                assertEquals(choices[direction.ordinal], store.getString(setting.name, null))
                stores.forEach { assertEquals(direction, it.pinchDirection()) }
            }
        }

        listOf<Any>("key_\$_multi_column_pinch_direction_removed", 1).forEach { stored ->
            store.put(setting.name, stored)
            stores.forEach { assertEquals("$stored", MultiColumnPinchDirection.ENLARGE_ITEMS, it.pinchDirection()) }
        }

        // "Use default" of either page brings it back, the other settings of the other page staying.
        // zh-CN: 任一界面的 "使用默认值" 都恢复它, 另一界面的其他设置保留.
        stores.forEach { store ->
            val other = stores.first { it !== store }
            other.setMode(MultiColumnMode.SPLIT)
            store.setPinchDirection(MultiColumnPinchDirection.MORE_COLUMNS)
            store.restoreDefaults()
            assertFalse(setting.isStored())
            stores.forEach { assertEquals(MultiColumnPinchDirection.ENLARGE_ITEMS, it.pinchDirection()) }
            assertEquals(MultiColumnMode.SPLIT, other.mode())
            other.restoreDefaults()
        }
    }

    @Test
    fun useDefaultRemovesTheModeAndAllGroupsOfThePageOnly() {
        listOf(explorer, pluginCenter).forEach { store ->
            store.setMode(MultiColumnMode.SPLIT)
            MultiColumnGroup.entries.forEach { group ->
                store.write(group, landscape = false, value = 3)
                store.write(group, landscape = true, value = 4)
            }
        }
        assertEquals(MultiColumnMode.SPLIT, pluginCenter.mode())
        assertEquals(3, PluginCenterKeys.columnsSetting(landscape = false))
        assertEquals(4, pluginCenter.read(MultiColumnGroup.PANES, landscape = true))

        explorer.restoreDefaults()
        listOf(
            ExplorerKeys.EXPLORER_DISPLAY_MODE, ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANES_PORTRAIT, ExplorerKeys.EXPLORER_PANES_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE,
        ).forEach { assertFalse(it.name, it.isStored()) }
        assertEquals(MultiColumnPolicy.Settings(), explorer.settings())
        // The plugin lists keep their own settings.
        assertEquals(
            MultiColumnPolicy.Settings(
                mode = MultiColumnMode.SPLIT,
                columns = ColumnPolicy.Settings(3, 4),
                panes = MultiColumnPolicy.Panes(3, 4),
                paneColumns = ColumnPolicy.Settings(3, 4),
            ),
            pluginCenter.settings(),
        )
        pluginCenter.restoreDefaults()
        assertEquals(MultiColumnPolicy.Settings(), pluginCenter.settings())
        assertFalse(PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.isStored())
    }
}
