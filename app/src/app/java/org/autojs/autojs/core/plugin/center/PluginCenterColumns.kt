package org.autojs.autojs.core.plugin.center

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.explorer.ExplorerDialogWidth
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.autojs.autojs.ui.widget.ColumnsDialog
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs6.R

/**
 * Columns of the plugin lists (docs/plugin-center/ROADMAP.md D19 / D25, T26 - T29): the Plugin Center page, the
 * Plugins tab of the home page and the plugin install wizard follow one pair of settings
 * ([PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT] / `_LANDSCAPE`) with the shared rule of the file list
 * ([ColumnPolicy]); only the column widths differ: a plugin row holds more than a file row, so an automatic column is
 * [COLUMN_MIN_WIDTH_DP] wide at least (appendix A Q50) and a fixed count keeps [COLUMN_FLOOR_WIDTH_DP] per column
 * (docs/multi-column/ROADMAP.md D1, a phone in portrait keeps 1 or 2). The entries are the menu item "Multi-column" of
 * both lists and Plugin Center settings > Show > "Multi-column", which open the same dialog ([showDialog], T4 / T7); the
 * Plugin Center page and the Plugins tab also show panes ([SUPPORTS_SPLIT], docs/multi-column/ROADMAP.md P4.2), the
 * install wizard and the page of deferred plugins keep the columns (T27, T40).
 *
 * zh-CN: 插件列表的列数 (docs/plugin-center/ROADMAP.md D19 / D25, T26 - T29): 插件中心独立页, 主页 "插件" 标签与插件安装向导
 * 跟随同一组设置 ([PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT] / `_LANDSCAPE`), 规则与文件列表共用 ([ColumnPolicy]); 只有
 * 每列宽度不同: 插件行的内容比文件行多, 自动时每列至少 [COLUMN_MIN_WIDTH_DP] (附录 A Q50), 固定列数时每列至少
 * [COLUMN_FLOOR_WIDTH_DP] (docs/multi-column/ROADMAP.md D1, 手机竖屏只剩 1 与 2). 入口为两个列表菜单里的 "多栏显示" 与
 * 插件中心设置 > 显示 > "多栏显示", 打开同一个对话框 ([showDialog], T4 / T7); 插件中心独立页与 "插件" 标签还可以分栏
 * ([SUPPORTS_SPLIT], docs/multi-column/ROADMAP.md P4.2), 安装向导与暂缓插件页面只按列数排列 (T27, T40).
 */
internal object PluginCenterColumns {

    /**
     * The narrowest column of an automatic count (appendix A Q50): a 1356dp wide tablet in landscape gets 4 columns,
     * a 960dp one 3. Changing it changes the automatic count only, the fixed settings follow [COLUMN_FLOOR_WIDTH_DP].
     *
     * zh-CN: 自动列数下每列的最小宽度 (附录 A Q50): 1356dp 宽的平板横屏为 4 列, 960dp 宽时为 3 列. 修改它只影响自动列数,
     * 固定的设置跟随 [COLUMN_FLOOR_WIDTH_DP].
     */
    const val COLUMN_MIN_WIDTH_DP = 320

    /**
     * The floor of one column with a fixed count (docs/multi-column/ROADMAP.md D1): XQ-AT72 (418 x 975dp) allows 2 in
     * portrait and 5 in landscape, the Xiaomi pad (847 x 1356dp) 4 and 7.
     *
     * zh-CN: 固定列数时每列的下限 (docs/multi-column/ROADMAP.md D1): XQ-AT72 (418 x 975dp) 竖屏最多 2 列, 横屏 5 列, 小米平板
     * (847 x 1356dp) 为 4 与 7.
     */
    const val COLUMN_FLOOR_WIDTH_DP = 180

    val policy = ColumnPolicy(COLUMN_MIN_WIDTH_DP, COLUMN_FLOOR_WIDTH_DP)

    /**
     * Whether the plugin lists show panes: the Plugin Center page and the Plugins tab do since docs/multi-column/ROADMAP.md
     * P4.2, so the dialog offers "Split" and "Split + tiled" too; each pane has its own category, filter, sort and search
     * (D3). The install wizard and the page of deferred plugins keep one list (T27, T40).
     *
     * zh-CN: 插件列表能否分栏显示: 自 docs/multi-column/ROADMAP.md P4.2 起插件中心独立页与 "插件" 标签可以分栏, 因此对话框也提供
     * "分栏" 与 "分栏 + 平铺"; 每栏有自己的分类, 筛选, 排序与搜索 (D3). 安装向导与暂缓插件页面保持一个列表 (T27, T40).
     */
    const val SUPPORTS_SPLIT = true

    /** The layout rule of the plugin lists for all three modes. zh-CN: 插件列表三种模式的排版规则. */
    val multiColumnPolicy = MultiColumnPolicy(policy)

    /**
     * The stored settings of both orientations.
     *
     * zh-CN: 两个方向已保存的设置.
     */
    fun settings() = ColumnPolicy.Settings(portrait = PluginCenterKeys.columnsSetting(false), landscape = PluginCenterKeys.columnsSetting(true))

    /**
     * The text of "Learn more" and of a long click on the settings item, with the numbers of [policy]: the width of a
     * wide list, the narrowest automatic column and the floor of a fixed column (a fixed count is at most what the
     * screen holds, docs/multi-column/ROADMAP.md P1.4).
     *
     * zh-CN: "了解更多" 与长按设置项显示的说明, 数字取自 [policy]: 宽列表的宽度, 自动时每列的最小宽度与固定列数时每列的下限
     * (固定列数不超过屏幕能容纳的列数, docs/multi-column/ROADMAP.md P1.4).
     */
    fun details(context: Context): String = context.getString(
        R.string.description_plugin_center_columns_preference,
        ColumnPolicy.WIDE_MIN_WIDTH_DP, COLUMN_MIN_WIDTH_DP, COLUMN_FLOOR_WIDTH_DP,
    )

    /**
     * Opens the dialog of both settings; [onChanged] runs after each choice was stored.
     *
     * zh-CN: 打开两个设置的对话框; 每次选择写入后调用 [onChanged].
     */
    fun showDialog(context: Context, onChanged: () -> Unit): MaterialDialog = ColumnsDialog.show(
        context = context,
        spec = ColumnsDialog.Spec(
            title = context.getString(R.string.text_multi_column),
            details = details(context),
            policy = multiColumnPolicy,
            store = PluginCenterKeys.MULTI_COLUMN,
            supportsSplit = SUPPORTS_SPLIT,
            bindWidth = ExplorerDialogWidth::apply,
        ),
        onChanged = onChanged,
    )

    /**
     * The summary of the settings item (T7): tiled reads "Auto (portrait 1, landscape 2)" or "Portrait 2, landscape 4",
     * the split modes "Split: portrait 2, landscape 3" and "Split + tiled: portrait 2 x 1, landscape 3 x 2", the numbers
     * estimated from the window and the display.
     *
     * zh-CN: 设置项的副标题 (T7): 平铺为 "自动 (竖 1, 横 2)" 或 "竖 2, 横 4", 分栏的两个模式为 "分栏: 竖 2, 横 3" 与
     * "分栏 + 平铺: 竖 2 x 1, 横 3 x 2", 数字按窗口与显示屏估算.
     */
    fun summary(context: Context): String = PluginCenterKeys.MULTI_COLUMN.settings().let { settings ->
        ColumnsDialog.summary(context, settings, SUPPORTS_SPLIT, ColumnsDialog.estimatedCounts(context, multiColumnPolicy, settings, SUPPORTS_SPLIT))
    }

    /**
     * The column count a full-width list of the current window is expected to get, before it is measured (the preload
     * of the first rows).
     *
     * zh-CN: 当前窗口中满宽列表在测量之前预计的列数 (用于首批行的预加载).
     */
    fun expectedColumns(context: Context): Int {
        val configuration = context.resources.configuration
        val landscape = ColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp)
        return policy.columns(configuration.screenWidthDp.toFloat(), settings().forOrientation(landscape))
    }
}
