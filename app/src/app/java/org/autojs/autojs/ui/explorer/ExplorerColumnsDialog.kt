package org.autojs.autojs.ui.explorer

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.ui.widget.ColumnsDialog
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs6.R

/**
 * The "Multi-column" dialog of the file list (docs/multi-column/ROADMAP.md D2, T4 / T7; docs/explorer/ROADMAP.md D13 /
 * P4.7), opened from the path menu row "Multi-column" and from Settings > File manager > "Multi-column". The file page
 * shows panes ([SUPPORTS_SPLIT], P5.2), so the dialog offers the three modes "Tiled", "Split" and "Split + tiled" with the
 * groups of the chosen mode, portrait and landscape: "Columns", "Panes" or "Panes" and "Columns per pane", each "Auto"
 * (columns only) or a fixed count (at most [ExplorerColumnPolicy.STORED_MAX], up to the limit of the display). A choice
 * is stored ([ExplorerKeys.MULTI_COLUMN]) and reported at once. The options menu of the title holds "Use default" and
 * "Learn more" (how the counts and narrow rows work), as in the other settings dialogs. Width bound as the other
 * Explorer dialogs ([ExplorerDialogWidth]). The dialog itself is [ColumnsDialog], shared with the Plugin Center
 * (docs/plugin-center/ROADMAP.md T26).
 *
 * zh-CN: 文件列表的 "多栏显示" 对话框 (docs/multi-column/ROADMAP.md D2, T4 / T7; docs/explorer/ROADMAP.md D13 / P4.7), 由路径菜单
 * "多栏显示" 行与 设置 > 文件管理器 > "多栏显示" 打开. 文件页可以分栏 ([SUPPORTS_SPLIT], P5.2), 因此对话框提供 "平铺", "分栏" 与
 * "分栏 + 平铺" 三种模式, 以及所选模式下竖屏与横屏的各组数字: "列数", "栏数", 或 "栏数" 与 "每栏列数", 各为 "自动" (仅列数) 或固定
 * 数字 (最多 [ExplorerColumnPolicy.STORED_MAX], 不超过显示屏的上限). 选择后立即写入 ([ExplorerKeys.MULTI_COLUMN]) 并通知调用方. 标题栏的选项菜单含 "使用默认值" 与 "了解更多" (列数与窄行的说明), 与其他设置对话框一致. 宽度上限与其他文件管理器
 * 对话框相同 ([ExplorerDialogWidth]). 对话框本身是与插件中心共用的 [ColumnsDialog] (docs/plugin-center/ROADMAP.md T26).
 */
internal object ExplorerColumnsDialog {

    /**
     * Whether the file page shows panes: yes since docs/multi-column/ROADMAP.md P5.2 (ExplorerPanes), so the modes
     * "Split" and "Split + tiled" are offered and laid out. Turned off, they would not be offered and a stored split mode
     * would be laid out tiled (T18).
     *
     * zh-CN: 文件页能否分栏显示: docs/multi-column/ROADMAP.md P5.2 起可以 (ExplorerPanes), 因此提供并按 "分栏" 与 "分栏 + 平铺" 排版.
     * 关闭时不提供这两种模式, 存储的分栏模式按平铺排版 (T18).
     */
    const val SUPPORTS_SPLIT = true

    /** The layout rule of the file list for all three modes. zh-CN: 文件列表三种模式的排版规则. */
    val policy = MultiColumnPolicy(ExplorerColumnPolicy.policy)

    fun show(explorer: ExplorerView): MaterialDialog = show(explorer.context) { explorer.reloadColumnSettings() }

    fun show(context: Context, onChanged: () -> Unit): MaterialDialog = ColumnsDialog.show(
        context = context,
        spec = ColumnsDialog.Spec(
            title = context.getString(R.string.text_multi_column),
            details = context.getString(R.string.description_explorer_columns_preference),
            policy = policy,
            store = ExplorerKeys.MULTI_COLUMN,
            supportsSplit = SUPPORTS_SPLIT,
            bindWidth = ExplorerDialogWidth::apply,
        ),
        onChanged = onChanged,
    )

    /**
     * The stored settings: the mode and the three groups of both orientations.
     *
     * zh-CN: 存储的设置: 模式与三组数字的两个方向.
     */
    fun settings(): MultiColumnPolicy.Settings = ExplorerKeys.MULTI_COLUMN.settings()

    /**
     * The summary shared by the path menu row and the settings item (T7): tiled reads "Auto (portrait 2, landscape 3)"
     * when both are automatic, otherwise "Portrait 2, landscape 4" (an automatic side reads "auto (3)"); the split modes
     * read "Split: portrait 2, landscape 3" and "Split + tiled: portrait 2 x 1, landscape 3 x 2".
     *
     * zh-CN: 路径菜单行与设置项共用的副标题 (T7): 平铺时两个方向都自动为 "自动 (竖 2, 横 3)", 否则如 "竖 2, 横 4" (自动的一侧为
     * "自动 (3)"); 分栏的两个模式为 "分栏: 竖 2, 横 3" 与 "分栏 + 平铺: 竖 2 x 1, 横 3 x 2".
     */
    fun summary(context: Context, settings: MultiColumnPolicy.Settings, counts: MultiColumnPolicy.Counts): String =
        ColumnsDialog.summary(context, settings, SUPPORTS_SPLIT, counts)

    /**
     * Layouts of both orientations where no file list is at hand (the settings page): the window width stands for the
     * list width, the other orientation is estimated from the display as in [ExplorerView.columnCounts].
     *
     * zh-CN: 没有文件列表可量时 (设置页) 两个方向的排版: 以窗口宽度代替列表宽度, 另一方向按显示屏尺寸估算, 同 [ExplorerView.columnCounts].
     */
    fun estimatedCounts(context: Context, settings: MultiColumnPolicy.Settings = settings()): MultiColumnPolicy.Counts =
        ColumnsDialog.estimatedCounts(context, policy, settings, SUPPORTS_SPLIT)
}
