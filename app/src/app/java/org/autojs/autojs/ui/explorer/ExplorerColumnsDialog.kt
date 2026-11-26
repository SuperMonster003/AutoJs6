package org.autojs.autojs.ui.explorer

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.ui.widget.ColumnsDialog
import org.autojs.autojs6.R

/**
 * The dialog of the column settings (docs/explorer/ROADMAP.md D13 / P4.7), opened from the path menu row "Columns" and
 * from Settings > File manager > "Columns": two groups of single choices, portrait and landscape, each "Auto" or a fixed
 * count (at most [ExplorerColumnPolicy.STORED_MAX], up to the limit of the display). A choice is stored
 * ([ExplorerKeys.setColumnsSetting]) and reported at once. The options menu of the title holds "Use default" (both back
 * to "Auto") and "Learn more" (how the counts and narrow rows work), as in the other settings dialogs. Width bound as
 * the other Explorer dialogs ([ExplorerDialogWidth]). The dialog itself is [ColumnsDialog], shared with the Plugin
 * Center (docs/plugin-center/ROADMAP.md T26).
 *
 * zh-CN: 列数设置对话框 (ROADMAP D13 / P4.7), 由路径菜单 "列数" 行与 设置 > 文件管理器 > "列数" 打开: 竖屏与横屏两组单选, 各为
 * "自动" 或固定列数 (最多 [ExplorerColumnPolicy.STORED_MAX], 不超过显示屏的上限). 选择后立即写入
 * ([ExplorerKeys.setColumnsSetting]) 并通知调用方. 标题栏的选项菜单含 "使用默认值" (两组改回 "自动") 与 "了解更多" (列数与窄行
 * 的说明), 与其他设置对话框一致. 宽度上限与其他文件管理器对话框相同 ([ExplorerDialogWidth]). 对话框本身是与插件中心共用的
 * [ColumnsDialog] (docs/plugin-center/ROADMAP.md T26).
 */
internal object ExplorerColumnsDialog {

    fun show(explorer: ExplorerView): MaterialDialog = show(explorer.context) { explorer.reloadColumnSettings() }

    fun show(context: Context, onChanged: () -> Unit): MaterialDialog = ColumnsDialog.show(
        context = context,
        spec = ColumnsDialog.Spec(
            title = context.getString(R.string.text_explorer_columns),
            details = context.getString(R.string.description_explorer_columns_preference),
            policy = ExplorerColumnPolicy.policy,
            read = ExplorerKeys::columnsSetting,
            write = ExplorerKeys::setColumnsSetting,
            bindWidth = ExplorerDialogWidth::apply,
        ),
        onChanged = onChanged,
    )

    /**
     * The stored settings of both orientations.
     *
     * zh-CN: 两个方向已保存的设置.
     */
    fun settings() = ExplorerColumnPolicy.Settings(portrait = ExplorerKeys.columnsSetting(false), landscape = ExplorerKeys.columnsSetting(true))

    /**
     * The summary shared by the path menu row and the settings item: "Auto (portrait 2, landscape 3)" when both are
     * automatic, otherwise "Portrait 2, landscape 4" (an automatic side reads "auto (3)").
     *
     * zh-CN: 路径菜单行与设置项共用的副标题: 两个方向都自动时为 "自动 (竖 2, 横 3)", 否则如 "竖 2, 横 4" (自动的一侧为 "自动 (3)").
     */
    fun summary(context: Context, settings: ExplorerColumnPolicy.Settings, counts: ExplorerColumnPolicy.Counts): String =
        ColumnsDialog.summary(context, settings, counts)

    /**
     * Counts of both orientations where no file list is at hand (the settings page): the window width stands for the
     * list width, the other orientation is estimated from the display as in [ExplorerView.columnCounts].
     *
     * zh-CN: 没有文件列表可量时 (设置页) 两个方向的列数: 以窗口宽度代替列表宽度, 另一方向按显示屏尺寸估算, 同 [ExplorerView.columnCounts].
     */
    fun estimatedCounts(context: Context, settings: ExplorerColumnPolicy.Settings = settings()): ExplorerColumnPolicy.Counts =
        ColumnsDialog.estimatedCounts(context, ExplorerColumnPolicy.policy, settings)
}
