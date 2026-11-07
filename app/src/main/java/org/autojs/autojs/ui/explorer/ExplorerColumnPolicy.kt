package org.autojs.autojs.ui.explorer

import kotlin.math.floor

/**
 * Column policy of the Explorer file list (docs/explorer/ROADMAP.md D7 / D13, T10 / T17).
 *
 * Automatic: a list at least [WIDE_MIN_WIDTH_DP] wide shows one column per [COLUMN_MIN_WIDTH_DP], at most
 * [MAX_COLUMNS]; narrower lists keep the single full-width column. Hosts that follow the column settings
 * (`ExplorerView.followsColumnSettings`, the main file page only) may fix the count for portrait and for landscape:
 * [AUTO] keeps the automatic count, 1 to [MAX_COLUMNS] is used as it is, also on a narrow screen (appendix B Q16 (a)),
 * and any other stored value counts as [AUTO]. Landscape means the list area is wider than high ([isLandscape]), so
 * split screen and free-form windows get the setting that matches their shape.
 *
 * Each column holds [SPANS_PER_COLUMN] spans of the `GridLayoutManager`, so a file row takes one column, a directory
 * row takes the span size its host chose (`ExplorerView.setDirectorySpanSize`, 2 by default) and a category row takes
 * the whole row. The layout direction and which side the insets sit on do not change the result, the grid itself
 * mirrors the columns in RTL. [ExplorerListLayout] stays the flat row model and knows nothing about columns.
 *
 * zh-CN: Explorer 文件列表的列数策略 (docs/explorer/ROADMAP.md D7 / D13, T10 / T17).
 *
 * 自动: 列表宽度不小于 [WIDE_MIN_WIDTH_DP] 时按每列 [COLUMN_MIN_WIDTH_DP] 分列, 最多 [MAX_COLUMNS] 列; 更窄时保持单列满宽.
 * 读取列数设置的宿主 (`ExplorerView.followsColumnSettings`, 仅主界面文件页) 可分别为竖屏与横屏指定列数: [AUTO] 沿用自动列数,
 * 1 到 [MAX_COLUMNS] 原样生效, 窄屏上也一样 (附录 B Q16 (a)), 其他存储值按 [AUTO] 处理. 横屏指列表区域宽大于高
 * ([isLandscape]), 因此分屏与自由窗口按自身形状取对应的设置.
 *
 * 每列占 `GridLayoutManager` 的 [SPANS_PER_COLUMN] 格: 文件行占一列, 目录行占宿主设定的格数
 * (`ExplorerView.setDirectorySpanSize`, 默认 2), 分类行占满整行. 结果与布局方向及内边距在哪一侧无关, RTL 下由网格自身镜像各列.
 * [ExplorerListLayout] 仍是扁平的行模型, 不感知列.
 */
internal object ExplorerColumnPolicy {

    const val WIDE_MIN_WIDTH_DP = 600

    const val COLUMN_MIN_WIDTH_DP = 300

    const val MAX_COLUMNS = 4

    const val SPANS_PER_COLUMN = 2

    /**
     * The column setting "Auto" (D13); 1 to [MAX_COLUMNS] fix the count.
     *
     * zh-CN: 列数设置 "自动" (D13); 1 到 [MAX_COLUMNS] 为固定列数.
     */
    const val AUTO = 0

    /**
     * The column settings for portrait and for landscape, each [AUTO] or 1 to [MAX_COLUMNS].
     *
     * zh-CN: 竖屏与横屏的列数设置, 各为 [AUTO] 或 1 到 [MAX_COLUMNS].
     */
    data class Settings(val portrait: Int = AUTO, val landscape: Int = AUTO) {

        /** The setting for [landscape] or portrait, a value out of range read as [AUTO]. zh-CN: 横屏或竖屏的设置, 越界值读作 [AUTO]. */
        fun forOrientation(landscape: Boolean): Int = normalize(if (landscape) this.landscape else portrait)

        /** Both orientations are [AUTO]. zh-CN: 两个方向都是 [AUTO]. */
        val isAuto: Boolean get() = forOrientation(false) == AUTO && forOrientation(true) == AUTO
    }

    /**
     * Column counts of portrait and landscape, for the summary of the path menu row "Columns".
     *
     * zh-CN: 竖屏与横屏的列数, 用于路径菜单 "列数" 行的副标题.
     */
    data class Counts(val portrait: Int, val landscape: Int)

    /**
     * Whether a list (or panel host) of [widthDp] counts as wide.
     *
     * zh-CN: 宽度为 [widthDp] 的列表 (或面板宿主) 是否算作宽屏.
     */
    fun isWide(widthDp: Float): Boolean = widthDp >= WIDE_MIN_WIDTH_DP

    /**
     * Automatic column count for a list of [widthDp] available width.
     *
     * zh-CN: 可用宽度为 [widthDp] 的列表的自动列数.
     */
    fun columns(widthDp: Float): Int = when {
        !isWide(widthDp) -> 1
        else -> floor(widthDp / COLUMN_MIN_WIDTH_DP).toInt().coerceIn(1, MAX_COLUMNS)
    }

    /**
     * Column count for a list of [widthDp] with the column [setting]: [AUTO] (or a value out of range) gives the
     * automatic count, 1 to [MAX_COLUMNS] is used as it is.
     *
     * zh-CN: 列数设置为 [setting] 时宽度为 [widthDp] 的列表的列数: [AUTO] (或越界值) 取自动列数, 1 到 [MAX_COLUMNS] 原样使用.
     */
    fun columns(widthDp: Float, setting: Int): Int = normalize(setting).takeIf { it != AUTO } ?: columns(widthDp)

    /**
     * Column count from the measured list: [widthPx] minus both horizontal paddings, in dp, with the column [setting]
     * ([AUTO] by default). The paddings only add up, so mirrored insets (RTL) give the same count.
     *
     * zh-CN: 由列表测量值计算列数: [widthPx] 减去左右两侧内边距后换算为 dp, 列数设置为 [setting] (默认 [AUTO]). 两侧内边距只做加法,
     * 镜像的内边距 (RTL) 得到相同列数.
     */
    fun columns(widthPx: Int, paddingLeftPx: Int, paddingRightPx: Int, density: Float, setting: Int = AUTO): Int {
        if (density <= 0f) return normalize(setting).takeIf { it != AUTO } ?: 1
        val available = (widthPx - paddingLeftPx - paddingRightPx).coerceAtLeast(0)
        return columns(available / density, setting)
    }

    /**
     * [setting] when it is [AUTO] or 1 to [MAX_COLUMNS], else [AUTO] (an old or hand-written value).
     *
     * zh-CN: [setting] 为 [AUTO] 或 1 到 [MAX_COLUMNS] 时原样返回, 否则返回 [AUTO] (旧值或手工写入的值).
     */
    fun normalize(setting: Int): Int = if (setting in 1..MAX_COLUMNS) setting else AUTO

    /**
     * Whether a list area of [width] by [height] (any unit) counts as landscape: wider than high (appendix B Q15 (a)).
     * A square or unmeasured area is portrait.
     *
     * zh-CN: [width] x [height] (单位不限) 的列表区域是否算作横屏: 宽大于高 (附录 B Q15 (a)). 正方形或尚未测量的区域算作竖屏.
     */
    fun isLandscape(width: Int, height: Int): Boolean = width > height

    /**
     * The orientation of a list area of [width] by [height] while the soft keyboard is [imeVisible]: the keyboard
     * shortens the area (for example while searching in portrait), so with it shown the [previous] decision stays;
     * without a previous decision, or with the keyboard hidden, [isLandscape] decides.
     *
     * zh-CN: 软键盘可见 ([imeVisible]) 时 [width] x [height] 列表区域的横竖: 软键盘会压低区域高度 (例如竖屏搜索时), 因此键盘可见时
     * 沿用之前的判定 [previous]; 没有之前的判定或键盘隐藏时按 [isLandscape] 判定.
     */
    fun isLandscape(width: Int, height: Int, imeVisible: Boolean, previous: Boolean?): Boolean =
        if (imeVisible && previous != null) previous else isLandscape(width, height)

    /**
     * The width the list would have in the other orientation: the other side of the display minus what the window,
     * the insets and the paddings take from the current side. [displayWidthDp] and [displayHeightDp] are the full
     * display in the current orientation. An estimate for the summary only: split screen and free-form windows do not
     * keep their shape when rotated.
     *
     * zh-CN: 列表在另一方向上的宽度: 显示屏另一边长减去窗口, 系统栏与内边距在当前方向上占去的宽度. [displayWidthDp] 与
     * [displayHeightDp] 为当前方向上的整个显示屏. 仅用于副标题的估算: 分屏与自由窗口旋转后不保持原有形状.
     */
    fun otherOrientationWidthDp(listWidthDp: Float, displayWidthDp: Float, displayHeightDp: Float): Float =
        (displayHeightDp - (displayWidthDp - listWidthDp).coerceAtLeast(0f)).coerceAtLeast(0f)

    /**
     * Column counts of both orientations: the current one ([landscapeNow]) from the list width [listWidthDp], the
     * other one from [otherOrientationWidthDp]; a fixed setting is used as it is.
     *
     * zh-CN: 两个方向的列数: 当前方向 ([landscapeNow]) 按列表宽度 [listWidthDp] 计算, 另一方向按 [otherOrientationWidthDp] 估算;
     * 固定的设置原样使用.
     */
    fun counts(settings: Settings, landscapeNow: Boolean, listWidthDp: Float, displayWidthDp: Float, displayHeightDp: Float): Counts {
        val current = columns(listWidthDp, settings.forOrientation(landscapeNow))
        val other = columns(otherOrientationWidthDp(listWidthDp, displayWidthDp, displayHeightDp), settings.forOrientation(!landscapeNow))
        return if (landscapeNow) Counts(portrait = other, landscape = current) else Counts(portrait = current, landscape = other)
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
