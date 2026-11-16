package org.autojs.autojs.ui.widget

import java.util.Locale
import kotlin.math.floor

/**
 * Column policy shared by the lists that follow the column settings "Auto" or 1 to 4 for portrait and landscape: the
 * Explorer file list (docs/explorer/ROADMAP.md D7 / D13, T10 / T17, through `ExplorerColumnPolicy`) and the Plugin
 * Center with the plugin install wizard (docs/plugin-center/ROADMAP.md D19 / D25, T26). Only the width of one column
 * differs from list to list ([columnMinWidthDp]); the rest is the same rule.
 *
 * Automatic: a list at least [WIDE_MIN_WIDTH_DP] wide shows one column per [columnMinWidthDp], at most [MAX_COLUMNS];
 * narrower lists keep the single full-width column. A fixed setting (1 to [MAX_COLUMNS]) is used as it is, also on a
 * narrow screen, and any other stored value counts as [AUTO]. Landscape means the list area is wider than high
 * ([isLandscape]), so split screen and free-form windows get the setting that matches their shape. The layout
 * direction and which side the insets sit on do not change the result, the grid itself mirrors the columns in RTL.
 *
 * zh-CN: 跟随 "自动" 或 1 到 4 列 (竖屏与横屏各一项) 列数设置的列表共用的列数策略: Explorer 文件列表 (docs/explorer/ROADMAP.md
 * D7 / D13, T10 / T17, 经 `ExplorerColumnPolicy`) 以及插件中心与插件安装向导 (docs/plugin-center/ROADMAP.md D19 / D25, T26).
 * 各列表只有每列宽度不同 ([columnMinWidthDp]), 其余规则相同.
 *
 * 自动: 列表宽度不小于 [WIDE_MIN_WIDTH_DP] 时按每列 [columnMinWidthDp] 分列, 最多 [MAX_COLUMNS] 列; 更窄时保持单列满宽. 固定
 * 设置 (1 到 [MAX_COLUMNS]) 原样生效, 窄屏上也一样, 其他存储值按 [AUTO] 处理. 横屏指列表区域宽大于高 ([isLandscape]), 因此分屏与
 * 自由窗口按自身形状取对应的设置. 结果与布局方向及内边距在哪一侧无关, RTL 下由网格自身镜像各列.
 */
internal class ColumnPolicy(val columnMinWidthDp: Int) {

    init {
        require(columnMinWidthDp > 0) { "columnMinWidthDp must be positive" }
    }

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
     * Column counts of portrait and landscape, for the summary of the "Columns" items.
     *
     * zh-CN: 竖屏与横屏的列数, 用于 "列数" 条目的副标题.
     */
    data class Counts(val portrait: Int, val landscape: Int)

    /**
     * Automatic column count for a list of [widthDp] available width.
     *
     * zh-CN: 可用宽度为 [widthDp] 的列表的自动列数.
     */
    fun columns(widthDp: Float): Int = when {
        !isWide(widthDp) -> 1
        else -> floor(widthDp / columnMinWidthDp).toInt().coerceIn(1, MAX_COLUMNS)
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

    companion object {

        const val WIDE_MIN_WIDTH_DP = 600

        const val MAX_COLUMNS = 4

        /**
         * The column setting "Auto"; 1 to [MAX_COLUMNS] fix the count.
         *
         * zh-CN: 列数设置 "自动"; 1 到 [MAX_COLUMNS] 为固定列数.
         */
        const val AUTO = 0

        /**
         * Whether a list (or panel host) of [widthDp] counts as wide.
         *
         * zh-CN: 宽度为 [widthDp] 的列表 (或面板宿主) 是否算作宽屏.
         */
        fun isWide(widthDp: Float): Boolean = widthDp >= WIDE_MIN_WIDTH_DP

        /**
         * [setting] when it is [AUTO] or 1 to [MAX_COLUMNS], else [AUTO] (an old or hand-written value).
         *
         * zh-CN: [setting] 为 [AUTO] 或 1 到 [MAX_COLUMNS] 时原样返回, 否则返回 [AUTO] (旧值或手工写入的值).
         */
        fun normalize(setting: Int): Int = if (setting in 1..MAX_COLUMNS) setting else AUTO

        /**
         * Whether a list area of [width] by [height] (any unit) counts as landscape: wider than high. A square or
         * unmeasured area is portrait.
         *
         * zh-CN: [width] x [height] (单位不限) 的列表区域是否算作横屏: 宽大于高. 正方形或尚未测量的区域算作竖屏.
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
         * display in the current orientation. An estimate for the summary only: split screen and free-form windows do
         * not keep their shape when rotated.
         *
         * zh-CN: 列表在另一方向上的宽度: 显示屏另一边长减去窗口, 系统栏与内边距在当前方向上占去的宽度. [displayWidthDp] 与
         * [displayHeightDp] 为当前方向上的整个显示屏. 仅用于副标题的估算: 分屏与自由窗口旋转后不保持原有形状.
         */
        fun otherOrientationWidthDp(listWidthDp: Float, displayWidthDp: Float, displayHeightDp: Float): Float =
            (displayHeightDp - (displayWidthDp - listWidthDp).coerceAtLeast(0f)).coerceAtLeast(0f)

        /**
         * The summary of a "Columns" item: [auto] ("Auto (portrait %1$d, landscape %2$d)") when both orientations are
         * automatic, otherwise [fixed] ("Portrait %1$s, landscape %2$s") with [autoValue] ("auto (%1$d)") for an
         * automatic side.
         *
         * zh-CN: "列数" 条目的副标题: 两个方向都自动时为 [auto] ("自动 (竖 %1$d, 横 %2$d)"), 否则为 [fixed] ("竖 %1$s, 横 %2$s"),
         * 自动的一侧为 [autoValue] ("自动 (%1$d)").
         */
        fun summary(settings: Settings, counts: Counts, auto: String, fixed: String, autoValue: String, locale: Locale): String {
            if (settings.isAuto) return String.format(locale, auto, counts.portrait, counts.landscape)
            fun value(landscape: Boolean, count: Int): String = when (val setting = settings.forOrientation(landscape)) {
                AUTO -> String.format(locale, autoValue, count)
                else -> String.format(locale, "%d", setting)
            }
            return String.format(locale, fixed, value(false, counts.portrait), value(true, counts.landscape))
        }
    }
}
