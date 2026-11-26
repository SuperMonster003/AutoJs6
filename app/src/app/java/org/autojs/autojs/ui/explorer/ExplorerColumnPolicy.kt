package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.widget.ColumnPolicy

/**
 * Column policy of the Explorer file list (docs/explorer/ROADMAP.md D7 / D13, T10 / T17, docs/multi-column/ROADMAP.md
 * D1 / T1 / T2).
 *
 * Automatic: a list at least [WIDE_MIN_WIDTH_DP] wide shows one column per [COLUMN_MIN_WIDTH_DP]; narrower lists keep
 * the single full-width column. Hosts that follow the column settings (`ExplorerView.followsColumnSettings`, the main
 * file page only) may fix the count for portrait and for landscape: [AUTO] keeps the automatic count, 1 to [STORED_MAX]
 * is used up to the limit of the list, one column per [COLUMN_FLOOR_WIDTH_DP] (a phone in portrait, 360dp or wider,
 * keeps 1 to 4), and any other stored value counts as [AUTO]. Landscape means the list area is wider than high
 * ([isLandscape]), so split screen and free-form windows get the setting that matches their shape.
 *
 * Each column holds [SPANS_PER_COLUMN] spans of the `GridLayoutManager`, so a file row takes one column, a directory
 * row takes the span size its host chose (`ExplorerView.setDirectorySpanSize`, 2 by default) and a category row takes
 * the whole row. The layout direction and which side the insets sit on do not change the result, the grid itself
 * mirrors the columns in RTL. [ExplorerListLayout] stays the flat row model and knows nothing about columns. The rule
 * itself is [ColumnPolicy], shared with the Plugin Center (docs/plugin-center/ROADMAP.md T26); this object keeps the
 * file list's column widths and the spans of its rows.
 *
 * zh-CN: Explorer 文件列表的列数策略 (docs/explorer/ROADMAP.md D7 / D13, T10 / T17, docs/multi-column/ROADMAP.md
 * D1 / T1 / T2).
 *
 * 自动: 列表宽度不小于 [WIDE_MIN_WIDTH_DP] 时按每列 [COLUMN_MIN_WIDTH_DP] 分列; 更窄时保持单列满宽. 读取列数设置的宿主
 * (`ExplorerView.followsColumnSettings`, 仅主界面文件页) 可分别为竖屏与横屏指定列数: [AUTO] 沿用自动列数, 1 到 [STORED_MAX]
 * 在列表的上限以内原样生效, 每列至少 [COLUMN_FLOOR_WIDTH_DP] (360dp 及以上的手机竖屏仍可选 1 到 4), 其他存储值按 [AUTO] 处理.
 * 横屏指列表区域宽大于高 ([isLandscape]), 因此分屏与自由窗口按自身形状取对应的设置.
 *
 * 每列占 `GridLayoutManager` 的 [SPANS_PER_COLUMN] 格: 文件行占一列, 目录行占宿主设定的格数
 * (`ExplorerView.setDirectorySpanSize`, 默认 2), 分类行占满整行. 结果与布局方向及内边距在哪一侧无关, RTL 下由网格自身镜像各列.
 * [ExplorerListLayout] 仍是扁平的行模型, 不感知列. 规则本身是与插件中心共用的 [ColumnPolicy] (docs/plugin-center/ROADMAP.md
 * T26), 本对象保留文件列表的两种每列宽度与各类行所占的格数.
 */
internal object ExplorerColumnPolicy {

    const val WIDE_MIN_WIDTH_DP = ColumnPolicy.WIDE_MIN_WIDTH_DP

    const val COLUMN_MIN_WIDTH_DP = 300

    /**
     * The floor of one column with a fixed count (docs/multi-column/ROADMAP.md D1): the file name stays readable.
     *
     * zh-CN: 固定列数时每列的下限 (docs/multi-column/ROADMAP.md D1): 文件名仍可辨认.
     */
    const val COLUMN_FLOOR_WIDTH_DP = 90

    const val STORED_MAX = ColumnPolicy.STORED_MAX

    const val SPANS_PER_COLUMN = 2

    /**
     * The column setting "Auto" (D13); 1 to [STORED_MAX] fix the count.
     *
     * zh-CN: 列数设置 "自动" (D13); 1 到 [STORED_MAX] 为固定列数.
     */
    const val AUTO = ColumnPolicy.AUTO

    /**
     * The shared rule with the file list's column widths (docs/plugin-center/ROADMAP.md T26); the functions below keep
     * the names the Explorer used before the rule was shared.
     *
     * zh-CN: 采用文件列表每列宽度的共用规则 (docs/plugin-center/ROADMAP.md T26); 下列函数保留规则共用之前 Explorer 使用的名称.
     */
    val policy = ColumnPolicy(COLUMN_MIN_WIDTH_DP, COLUMN_FLOOR_WIDTH_DP)

    /**
     * The column settings for portrait and for landscape, each [AUTO] or 1 to [STORED_MAX].
     *
     * zh-CN: 竖屏与横屏的列数设置, 各为 [AUTO] 或 1 到 [STORED_MAX].
     */
    typealias Settings = ColumnPolicy.Settings

    /**
     * Column counts of portrait and landscape, for the summary of the path menu row "Columns".
     *
     * zh-CN: 竖屏与横屏的列数, 用于路径菜单 "列数" 行的副标题.
     */
    typealias Counts = ColumnPolicy.Counts

    /**
     * The limits of both orientations from the display (docs/multi-column/ROADMAP.md T1).
     *
     * zh-CN: 由显示屏得出的两个方向的上限 (docs/multi-column/ROADMAP.md T1).
     */
    typealias Limits = ColumnPolicy.Limits

    /** See [ColumnPolicy.isWide]. zh-CN: 见 [ColumnPolicy.isWide]. */
    fun isWide(widthDp: Float): Boolean = ColumnPolicy.isWide(widthDp)

    /** See [ColumnPolicy.columns]. zh-CN: 见 [ColumnPolicy.columns]. */
    fun columns(widthDp: Float): Int = policy.columns(widthDp)

    /** See [ColumnPolicy.columns]. zh-CN: 见 [ColumnPolicy.columns]. */
    fun columns(widthDp: Float, setting: Int): Int = policy.columns(widthDp, setting)

    /** See [ColumnPolicy.columns]. zh-CN: 见 [ColumnPolicy.columns]. */
    fun columns(widthPx: Int, paddingLeftPx: Int, paddingRightPx: Int, density: Float, setting: Int = AUTO): Int =
        policy.columns(widthPx, paddingLeftPx, paddingRightPx, density, setting)

    /** See [ColumnPolicy.maxColumns]. zh-CN: 见 [ColumnPolicy.maxColumns]. */
    fun maxColumns(widthDp: Float): Int = policy.maxColumns(widthDp)

    /** See [ColumnPolicy.limits]. zh-CN: 见 [ColumnPolicy.limits]. */
    fun limits(displayWidthDp: Float, displayHeightDp: Float): Limits = policy.limits(displayWidthDp, displayHeightDp)

    /** See [ColumnPolicy.normalize]. zh-CN: 见 [ColumnPolicy.normalize]. */
    fun normalize(setting: Int): Int = ColumnPolicy.normalize(setting)

    /** See [ColumnPolicy.isLandscape] (appendix B Q15 (a)). zh-CN: 见 [ColumnPolicy.isLandscape] (附录 B Q15 (a)). */
    fun isLandscape(width: Int, height: Int): Boolean = ColumnPolicy.isLandscape(width, height)

    /** See [ColumnPolicy.isLandscape]. zh-CN: 见 [ColumnPolicy.isLandscape]. */
    fun isLandscape(width: Int, height: Int, imeVisible: Boolean, previous: Boolean?): Boolean =
        ColumnPolicy.isLandscape(width, height, imeVisible, previous)

    /** See [ColumnPolicy.otherOrientationWidthDp]. zh-CN: 见 [ColumnPolicy.otherOrientationWidthDp]. */
    fun otherOrientationWidthDp(listWidthDp: Float, displayWidthDp: Float, displayHeightDp: Float): Float =
        ColumnPolicy.otherOrientationWidthDp(listWidthDp, displayWidthDp, displayHeightDp)

    /** See [ColumnPolicy.counts]. zh-CN: 见 [ColumnPolicy.counts]. */
    fun counts(settings: Settings, landscapeNow: Boolean, listWidthDp: Float, displayWidthDp: Float, displayHeightDp: Float): Counts =
        policy.counts(settings, landscapeNow, listWidthDp, displayWidthDp, displayHeightDp)

    /**
     * Span count of the grid for [columns] columns.
     *
     * zh-CN: [columns] 列对应的网格总格数.
     */
    fun spanCount(columns: Int): Int = columns.coerceIn(1, STORED_MAX) * SPANS_PER_COLUMN

    /**
     * Spans taken by [row] in a grid of [columns] columns. A missing row (a stale adapter position) takes the whole
     * row, which is what a category does.
     *
     * zh-CN: [row] 在 [columns] 列网格中所占的格数. 行不存在 (过期的适配器位置) 时按分类行占满整行处理.
     */
    fun spanSize(row: ExplorerListRow?, columns: Int, directorySpanSize: Int): Int {
        val spanCount = spanCount(columns)
        return when (row) {
            null, is ExplorerListRow.Category -> spanCount
            is ExplorerListRow.Entry -> when {
                row.directories -> directorySpanSize.coerceIn(1, spanCount)
                else -> SPANS_PER_COLUMN
            }
        }
    }
}
