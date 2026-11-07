package org.autojs.autojs.ui.explorer

import kotlin.math.roundToInt

/**
 * The buttons at the top of the path menu in two rows (docs/explorer/ROADMAP.md D19 / T22, appendix B Q34): first back,
 * forward, home, up and refresh, sharing the width equally with a single line of text each (ellipsized when it does not
 * fit); then copy path, set as working directory, favorites and recent items with at most two lines of text each, the
 * icons of the first and the last of them lined up with those of the first and the last button of the first row and the
 * icons between evenly spaced. Every button has a fixed 24dp icon over a text area of a fixed number of lines whose text
 * starts at the top, so the first lines of a row share one baseline and a second line only sinks below it; a button is
 * centered on its icon and never wider than the room around its center.
 *
 * zh-CN: 路径菜单顶部分两排的按钮 (ROADMAP D19 / T22, 附录 B Q34): 第一排为 后退, 前进, 首页, 上级, 刷新, 等分宽度, 文字各一行
 * (放不下时省略); 第二排为 复制路径, 设为工作目录, 收藏夹, 最近访问, 文字最多两行, 首尾两个按钮的图标与第一排首尾按钮的图标对齐,
 * 中间的图标等距排列. 每个按钮是固定 24dp 的图标加固定行数的文字区, 文字从顶部排起, 因此同一排的第一行文字基线一致, 第二行只向下
 * 延伸; 按钮以图标为中心, 宽度不超过其中心两侧可用的空间.
 */
internal object ExplorerNavigationLayout {

    /** The icon of a button (dp), never shrunk for a second line of text. zh-CN: 按钮图标尺寸 (dp), 不因第二行文字缩小. */
    const val ICON_DP = 24

    /** The buttons in the order of D19 (1 to 9). zh-CN: 按 D19 顺序 (1 到 9) 排列的按钮. */
    enum class Button {
        BACK,
        FORWARD,
        HOME,
        UP,
        REFRESH,
        COPY_PATH,
        SET_WORKING_DIRECTORY,
        FAVORITES,
        RECENT,
        ;

        /** The position of D19, from 1. zh-CN: D19 中的序号, 从 1 开始. */
        val order: Int get() = ordinal + 1
    }

    enum class Distribution {
        /** Every button takes an equal share of the row, centered in it. zh-CN: 每个按钮等分整排宽度, 居中于各自的一份. */
        EQUAL,

        /**
         * The first and the last button are centered where the first and the last button of the first row are, the
         * buttons between are evenly spaced (appendix B Q34).
         * zh-CN: 首尾按钮的中心与第一排首尾按钮的中心相同, 中间按钮等距排列 (附录 B Q34).
         */
        ALIGNED_ENDS,
    }

    /**
     * One row: its [buttons], how they share the width, and the lines of the text area ([lines]: the area is always
     * that high, single-line texts ellipsize, two-line texts wrap and ellipsize after the second line).
     * zh-CN: 一排: 按钮, 宽度分配方式, 以及文字区行数 ([lines]: 文字区始终为该高度, 一行时超出省略, 两行时换行并在第二行后省略).
     */
    data class Row(val buttons: List<Button>, val distribution: Distribution, val lines: Int)

    /** The two rows of D19. zh-CN: D19 的两排. */
    val rows: List<Row> = listOf(
        Row(listOf(Button.BACK, Button.FORWARD, Button.HOME, Button.UP, Button.REFRESH), Distribution.EQUAL, lines = 1),
        Row(listOf(Button.COPY_PATH, Button.SET_WORKING_DIRECTORY, Button.FAVORITES, Button.RECENT), Distribution.ALIGNED_ENDS, lines = 2),
    )

    /** The row holding [button]. zh-CN: [button] 所在的排. */
    fun rowOf(button: Button): Row = rows.first { button in it.buttons }

    /**
     * The height of the text area of [row] for a text line height of [lineHeight]: the same for every button, also for
     * a text of one line in a row of two.
     * zh-CN: 行高为 [lineHeight] 时 [row] 的文字区高度: 每个按钮相同, 两行的一排中只有一行文字时也是如此.
     */
    fun textHeight(lineHeight: Int, row: Row): Int = lineHeight * row.lines

    /**
     * The centers of the buttons of [row] in a row [rowWidth] wide, from its start edge (the left edge in LTR, the right
     * edge in RTL). A [Distribution.ALIGNED_ENDS] row takes the centers of the first and the last button of the first
     * row (an equal row of [rows] 0) for its own ends.
     * zh-CN: 宽 [rowWidth] 的一排中 [row] 各按钮的中心, 从起始边缘 (LTR 为左边缘, RTL 为右边缘) 算起. 首尾对齐的一排以第一排
     * (等分的 [rows] 0) 首尾按钮的中心为自己的两端.
     */
    fun centers(row: Row, rowWidth: Int): List<Double> {
        val count = row.buttons.size
        val width = rowWidth.coerceAtLeast(0).toDouble()
        return when (row.distribution) {
            Distribution.EQUAL -> List(count) { index -> width * (index + 0.5) / count }
            Distribution.ALIGNED_ENDS -> {
                val first = width / rows[0].buttons.size / 2
                val last = width - first
                if (count == 1) listOf(width / 2) else List(count) { index -> first + (last - first) * index / (count - 1) }
            }
        }
    }

    /**
     * The widest each button of [row] may be in a row [rowWidth] wide: twice the distance from its center to the nearer
     * of its bounds (the middle to a neighbor's center, or the edge), so that buttons centered on their icons never
     * overlap or leave the row whatever their texts.
     * zh-CN: 宽 [rowWidth] 的一排中 [row] 各按钮的最大宽度: 中心到较近边界 (与相邻按钮中心的中点, 或边缘) 距离的两倍, 因此以图标为
     * 中心的按钮无论文字长短都不会重叠或超出该排.
     */
    fun maxButtonWidths(row: Row, rowWidth: Int): List<Int> {
        val centers = centers(row, rowWidth)
        val width = rowWidth.coerceAtLeast(0).toDouble()
        return centers.mapIndexed { index, center ->
            val start = if (index == 0) 0.0 else (centers[index - 1] + center) / 2
            val end = if (index == centers.lastIndex) width else (center + centers[index + 1]) / 2
            (2 * minOf(center - start, end - center)).toInt().coerceAtLeast(0)
        }
    }

    /**
     * The offsets from the left edge of the buttons of [row], [widths] wide (each taken as at most its
     * [maxButtonWidths]), centered on their [centers] in a row [rowWidth] wide; mirrored when [rtl] (the first button
     * at the right).
     * zh-CN: 宽 [rowWidth] 的一排中, 宽度为 [widths] (各自不超过 [maxButtonWidths]) 并以 [centers] 为中心的 [row] 各按钮距左边缘的
     * 偏移; [rtl] 时镜像 (第一个按钮在右侧).
     */
    fun offsets(row: Row, widths: List<Int>, rowWidth: Int, rtl: Boolean): List<Int> {
        val centers = centers(row, rowWidth)
        val limits = maxButtonWidths(row, rowWidth)
        return widths.take(centers.size).mapIndexed { index, width ->
            val clamped = width.coerceIn(0, limits[index])
            val start = (centers[index] - clamped / 2.0).roundToInt()
            if (rtl) rowWidth - start - clamped else start
        }
    }
}
