package org.autojs.autojs.ui.widget

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The column settings of a version before the multi-column display, read after an upgrade, and the settings of a fresh
 * install (docs/multi-column/ROADMAP.md P8.1, T3: "the existing column keys are not migrated"). Driven by
 * tools/multi-column/device_upgrade_check.py, which installs the old version (07465950a, before P1.1), stores the column
 * settings of the file list and the plugin lists in its preferences file, upgrades to the version under test, and runs
 * this class with the expected values; skipped without the argument `upgrade.phase`.
 *
 *   - `upgrade.phase upgrade`, `upgrade.explorer P,L`, `upgrade.pluginCenter P,L` (0 = auto): the four keys still hold the
 *     strings the old version stored, read as those columns; the new keys (display mode, panes, columns per pane, start
 *     directory of the panes) are not stored and read as their defaults (tiled, 2 panes, auto, working directory);
 *   - `upgrade.phase fresh`: nothing of the multi-column display is stored and everything reads as the defaults.
 *
 * Nothing is written here, so the script can compare the preferences file before and after.
 *
 * zh-CN: 多栏显示之前的版本保存的列数设置在升级后的读取, 以及全新安装时的设置 (docs/multi-column/ROADMAP.md P8.1, T3: "现有的列数键不迁移").
 * 由 tools/multi-column/device_upgrade_check.py 驱动: 安装旧版本 (07465950a, P1.1 之前), 在其偏好文件中写入文件列表与插件列表的列数设置,
 * 升级到被测版本, 再带着期望值运行本类; 没有参数 `upgrade.phase` 时跳过.
 *
 *   - `upgrade.phase upgrade`, `upgrade.explorer 竖,横`, `upgrade.pluginCenter 竖,横` (0 为自动): 四个键仍是旧版本写入的字符串, 读作对应的列数;
 *     新键 (显示模式, 分栏数, 每栏列数, 各栏的启动目录) 都未存储, 读作默认值 (平铺, 2 栏, 自动, 工作目录);
 *   - `upgrade.phase fresh`: 多栏显示的设置都未存储, 全部读作默认值.
 *
 * 本类不写入任何设置, 脚本可以比对前后的偏好文件.
 */
@RunWith(AndroidJUnit4::class)
class MultiColumnUpgradeDeviceTest {

    private val arguments = InstrumentationRegistry.getArguments()
    private val phase: String? = arguments.getString("upgrade.phase")

    @Test
    fun theOldColumnSettingsReadUnchangedAndTheNewOnesAsTheirDefaults() {
        assumeTrue("Run by tools/multi-column/device_upgrade_check.py (-e upgrade.phase upgrade)", phase == "upgrade")
        val explorer = expected("upgrade.explorer")
        val pluginCenter = expected("upgrade.pluginCenter")

        // The strings of the old version, as stored. zh-CN: 旧版本写入的字符串, 原样保留.
        assertEquals(columnKey(explorer.first), ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT.storedKey())
        assertEquals(columnKey(explorer.second), ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE.storedKey())
        assertEquals(columnKey(pluginCenter.first), PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.storedKey())
        assertEquals(columnKey(pluginCenter.second), PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.storedKey())

        // Read as those columns, by the readers of the pages and by the multi-column settings.
        // zh-CN: 页面的读取方与多栏显示设置都读作对应的列数.
        assertEquals(explorer, ExplorerKeys.columnsSetting(false) to ExplorerKeys.columnsSetting(true))
        assertEquals(pluginCenter, PluginCenterKeys.columnsSetting(false) to PluginCenterKeys.columnsSetting(true))
        assertSettings("explorer", ExplorerKeys.MULTI_COLUMN, explorer)
        assertSettings("plugin center", PluginCenterKeys.MULTI_COLUMN, pluginCenter)
        assertNewKeysNotStored()
    }

    @Test
    fun aFreshInstallStoresNothingAndReadsTheDefaults() {
        assumeTrue("Run by tools/multi-column/device_upgrade_check.py (-e upgrade.phase fresh)", phase == "fresh")
        listOf(
            ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_COLUMNS_LANDSCAPE,
            PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT, PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE,
        ).forEach { key -> assertNull("${key.name} is not stored", key.storedKey()) }
        val auto = ColumnPolicy.AUTO to ColumnPolicy.AUTO
        assertEquals(auto, ExplorerKeys.columnsSetting(false) to ExplorerKeys.columnsSetting(true))
        assertEquals(auto, PluginCenterKeys.columnsSetting(false) to PluginCenterKeys.columnsSetting(true))
        assertSettings("explorer", ExplorerKeys.MULTI_COLUMN, auto)
        assertSettings("plugin center", PluginCenterKeys.MULTI_COLUMN, auto)
        assertNewKeysNotStored()
    }

    private fun assertSettings(page: String, store: MultiColumnStore, columns: Pair<Int, Int>) {
        val settings = store.settings()
        assertEquals("$page: the display mode", MultiColumnMode.TILED, settings.mode)
        assertEquals("$page: columns", ColumnPolicy.Settings(columns.first, columns.second), settings.columns)
        assertEquals("$page: panes", MultiColumnPolicy.Panes(MultiColumnPolicy.DEFAULT_PANES, MultiColumnPolicy.DEFAULT_PANES), settings.panes)
        assertEquals("$page: columns per pane", ColumnPolicy.Settings(ColumnPolicy.AUTO, ColumnPolicy.AUTO), settings.paneColumns)
    }

    private fun assertNewKeysNotStored() {
        listOf(
            ExplorerKeys.EXPLORER_DISPLAY_MODE, ExplorerKeys.EXPLORER_PANES_PORTRAIT, ExplorerKeys.EXPLORER_PANES_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANE_COLUMNS_PORTRAIT, ExplorerKeys.EXPLORER_PANE_COLUMNS_LANDSCAPE,
            ExplorerKeys.EXPLORER_PANE_START_DIRECTORY, ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES,
            PluginCenterKeys.PLUGIN_CENTER_DISPLAY_MODE, PluginCenterKeys.PLUGIN_CENTER_PANES_PORTRAIT,
            PluginCenterKeys.PLUGIN_CENTER_PANES_LANDSCAPE, PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT,
            PluginCenterKeys.PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE,
        ).forEach { key -> assertEquals("${key.name} is not stored", false, key.isStored()) }
        assertEquals(PaneStartDirectory.WORKING, ExplorerKeys.paneStartDirectory())
        assertEquals(emptyList<String>(), ExplorerKeys.paneStartDirectories())
    }

    /** "P,L" of the argument [name]: portrait and landscape, 0 = auto. zh-CN: 参数 [name] 的 "竖,横", 0 为自动. */
    private fun expected(name: String): Pair<Int, Int> {
        val value = checkNotNull(arguments.getString(name)) { "-e $name P,L" }
        val (portrait, landscape) = value.split(',').map { it.trim().toInt() }
        return portrait to landscape
    }

    /** The stored string of [columns] (0 = auto), as both versions write it. zh-CN: [columns] 的存储字符串 (0 为自动), 两个版本写法相同. */
    private fun columnKey(columns: Int): String = "key_\$_explorer_columns_" + if (columns == ColumnPolicy.AUTO) "auto" else columns.toString()
}
