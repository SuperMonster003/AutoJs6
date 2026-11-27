package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.widget.MultiColumnPinch
import org.autojs.autojs.ui.widget.MultiColumnPolicy

/**
 * The page that lays out the lists of its panes ([ExplorerView.columnHost], docs/multi-column/ROADMAP.md P5.1, T11): it
 * decides the orientation from the whole page (T6), gives each list its column setting for the display mode and owns the
 * one pinch with its floating bar that serves all lists of the page.
 *
 * zh-CN: 为各栏列表排版的页面 ([ExplorerView.columnHost], docs/multi-column/ROADMAP.md P5.1, T11): 按整个页面判定横竖 (T6),
 * 按显示模式给出每个列表的列数设置, 并持有服务于页面上所有列表的同一个缩放及浮动条.
 */
internal interface ExplorerColumnHost {

    /** Whether the page reads as landscape. zh-CN: 页面是否判定为横屏. */
    fun landscape(): Boolean

    /**
     * The column setting [view] lays its list out with ("auto" is [ExplorerColumnPolicy.AUTO]); the count follows from
     * the width of [view].
     * zh-CN: [view] 排列列表所用的列数设置 ("自动" 为 [ExplorerColumnPolicy.AUTO]); 列数按 [view] 的宽度得出.
     */
    fun columnSetting(view: ExplorerView): Int

    /** The pinch of the page, null before the page is set up or after it is released. zh-CN: 页面的缩放, 页面建立前或释放后为 null. */
    fun pinch(): MultiColumnPinch?

    /** Reads the settings again and lays out every pane. zh-CN: 重新读取设置并排列每一栏. */
    fun reloadColumnSettings()

    /** The layouts of both orientations for the summary of the path menu of [view]. zh-CN: [view] 路径菜单副标题所用的两个方向的排版. */
    fun columnCounts(view: ExplorerView): MultiColumnPolicy.Counts

    /**
     * [ExplorerView.followsColumnSettings] of [view] changed (or the host was just set): the pinch serves its list only
     * while it follows the settings.
     * zh-CN: [view] 的 [ExplorerView.followsColumnSettings] 改变 (或刚设置宿主): 只有读取设置的列表才由缩放服务.
     */
    fun onFollowsColumnSettingsChanged(view: ExplorerView)

    /**
     * A setting every list shows by (hidden files, file extensions, the sort order) was changed from [view]: the other
     * lists of the page show it too (T11).
     * zh-CN: 从 [view] 修改了所有列表共用的显示设置 (隐藏文件, 扩展名, 排序): 页面上的其他列表随之刷新 (T11).
     */
    fun onDisplaySettingsChanged(view: ExplorerView)

    /**
     * [view] entered the selection mode: one pane selects at a time, so the others leave theirs (T12, P5.2).
     * zh-CN: [view] 进入多选: 同一时间只有一栏多选, 其他栏退出多选 (T12, P5.2).
     */
    fun onSelectionStarted(view: ExplorerView) = Unit

    /**
     * The selection toolbar of [view] showed, hid or changed its height (T12, P5.2).
     * zh-CN: [view] 的多选工具栏显示, 隐藏或高度变化 (T12, P5.2).
     */
    fun onSelectionToolbarChanged(view: ExplorerView) = Unit

    /**
     * [view] loaded a directory: the page remembers it as the last directory of the pane, for "Last directory" of
     * "Start directory of panes 2 and up" (P5.4).
     * zh-CN: [view] 加载了一个目录: 页面把它记作该栏上次的目录, 供 "第 2 栏起的启动目录" 的 "上次的目录" 使用 (P5.4).
     */
    fun onDirectoryLoaded(view: ExplorerView) = Unit

    /**
     * The panes laid out next to [view] now, in pane order: the targets of "Copy to other pane" and "Move to other
     * pane" (docs/multi-column/ROADMAP.md P6.1); empty while [view] is the only pane laid out.
     * zh-CN: 当前与 [view] 并排的各栏, 按栏的顺序: "复制到另一栏" 与 "移动到另一栏" 的目标 (docs/multi-column/ROADMAP.md P6.1);
     * [view] 是唯一排列的栏时为空.
     */
    fun otherPanes(view: ExplorerView): List<ExplorerView> = emptyList()

    /**
     * The directory of [view], or whether it can take files, changed: the other panes refresh their cross-pane actions
     * (docs/multi-column/ROADMAP.md T50).
     * zh-CN: [view] 的目录或其能否接收文件发生变化: 其他栏刷新各自的跨栏动作 (docs/multi-column/ROADMAP.md T50).
     */
    fun onCrossPaneTargetChanged(view: ExplorerView) = Unit
}
