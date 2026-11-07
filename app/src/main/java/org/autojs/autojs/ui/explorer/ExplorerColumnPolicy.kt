package org.autojs.autojs.ui.explorer

import kotlin.math.floor

/**
 * Column policy of the Explorer file list on wide screens (docs/explorer/ROADMAP.md D7 / T10).
 *
 * A list at least [WIDE_MIN_WIDTH_DP] wide shows one column per [COLUMN_MIN_WIDTH_DP], at most [MAX_COLUMNS];
 * narrower lists keep the single full-width column. Each column holds [SPANS_PER_COLUMN] spans of the
 * `GridLayoutManager`, so a file row takes one column, a directory row takes the span size its host chose
 * (`ExplorerView.setDirectorySpanSize`, 2 by default) and a category row takes the whole row. Only the width
 * counts: the layout direction and which side the insets sit on do not change the result, the grid itself mirrors
 * the columns in RTL. [ExplorerListLayout] stays the flat row model and knows nothing about columns.
 *
 * zh-CN: Explorer 文件列表在宽屏上的列数策略 (docs/explorer/ROADMAP.md D7 / T10).
 *
 * 列表宽度不小于 [WIDE_MIN_WIDTH_DP] 时按每列 [COLUMN_MIN_WIDTH_DP] 分列, 最多 [MAX_COLUMNS] 列; 更窄时保持单列满宽.
 * 每列占 `GridLayoutManager` 的 [SPANS_PER_COLUMN] 格: 文件行占一列, 目录行占宿主设定的格数
 * (`ExplorerView.setDirectorySpanSize`, 默认 2), 分类行占满整行. 结果只取决于宽度, 与布局方向及内边距在哪一侧无关,
 * RTL 下由网格自身镜像各列. [ExplorerListLayout] 仍是扁平的行模型, 不感知列.
 */
internal object ExplorerColumnPolicy {

    const val WIDE_MIN_WIDTH_DP = 600

    const val COLUMN_MIN_WIDTH_DP = 300

    const val MAX_COLUMNS = 3

    const val SPANS_PER_COLUMN = 2

    /**
     * Whether a list (or panel host) of [widthDp] counts as wide.
     *
     * zh-CN: 宽度为 [widthDp] 的列表 (或面板宿主) 是否算作宽屏.
     */
    fun isWide(widthDp: Float): Boolean = widthDp >= WIDE_MIN_WIDTH_DP

    /**
     * Column count for a list of [widthDp] available width.
     *
     * zh-CN: 可用宽度为 [widthDp] 的列表应显示的列数.
     */
    fun columns(widthDp: Float): Int = when {
        !isWide(widthDp) -> 1
        else -> floor(widthDp / COLUMN_MIN_WIDTH_DP).toInt().coerceIn(1, MAX_COLUMNS)
    }

    /**
     * Column count from the measured list: [widthPx] minus both horizontal paddings, in dp. The paddings only add up,
     * so mirrored insets (RTL) give the same count.
     *
     * zh-CN: 由列表测量值计算列数: [widthPx] 减去左右两侧内边距后换算为 dp. 两侧内边距只做加法, 镜像的内边距 (RTL) 得到相同列数.
     */
    fun columns(widthPx: Int, paddingLeftPx: Int, paddingRightPx: Int, density: Float): Int {
        if (density <= 0f) return 1
        val available = (widthPx - paddingLeftPx - paddingRightPx).coerceAtLeast(0)
        return columns(available / density)
    }

    /**
     * Span count of the grid for [columns] columns.
     *
     * zh-CN: [columns] 列对应的网格总格数.
     */
    fun spanCount(columns: Int): Int = columns.coerceIn(1, MAX_COLUMNS) * SPANS_PER_COLUMN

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
