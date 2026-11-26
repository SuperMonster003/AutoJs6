package org.autojs.autojs.ui.widget

import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Column policy shared by the lists that follow the column settings "Auto" or a fixed count for portrait and landscape:
 * the Explorer file list (docs/explorer/ROADMAP.md D7 / D13, T10 / T17, through `ExplorerColumnPolicy`) and the Plugin
 * Center with the plugin install wizard (docs/plugin-center/ROADMAP.md D19 / D25, T26). Only the widths of one column
 * differ from list to list ([columnMinWidthDp] for "Auto", [columnFloorWidthDp] as the floor of a fixed count); the rest
 * is the same rule (docs/multi-column/ROADMAP.md D1, T1 / T2).
 *
 * Limits: a list of a given width holds at most [maxColumns] columns, one per [columnFloorWidthDp] and never more than
 * [STORED_MAX]. The limits of the dialog ([Limits]) come from the real size of the display, its short side for portrait
 * and its long side for landscape ([limits]); the layout tightens with the width of the list itself, so split screen,
 * free-form windows and panes get fewer columns.
 *
 * Automatic: a list at least [WIDE_MIN_WIDTH_DP] wide shows one column per [columnMinWidthDp] (no longer at most 4, the
 * limit bounds it); narrower lists keep the single full-width column. A fixed setting (1 to [STORED_MAX]) is used up to
 * the limit of the list, a stored value above it is read tightened and not rewritten, and any other stored value counts
 * as [AUTO]. Landscape means the list area is wider than high ([isLandscape]), so split screen and free-form windows get
 * the setting that matches their shape. The layout direction and which side the insets sit on do not change the result,
 * the grid itself mirrors the columns in RTL.
 *
 * zh-CN: 跟随 "自动" 或固定列数 (竖屏与横屏各一项) 列数设置的列表共用的列数策略: Explorer 文件列表 (docs/explorer/ROADMAP.md
 * D7 / D13, T10 / T17, 经 `ExplorerColumnPolicy`) 以及插件中心与插件安装向导 (docs/plugin-center/ROADMAP.md D19 / D25, T26).
 * 各列表只有每列宽度不同 ("自动" 用 [columnMinWidthDp], 固定列数的每列下限为 [columnFloorWidthDp]), 其余规则相同
 * (docs/multi-column/ROADMAP.md D1, T1 / T2).
 *
 * 上限: 一定宽度的列表最多容纳 [maxColumns] 列, 每列至少 [columnFloorWidthDp], 且不超过 [STORED_MAX]. 对话框的上限 ([Limits])
 * 取显示屏的真实尺寸, 短边为竖屏, 长边为横屏 ([limits]); 排列时再按列表自身宽度收紧, 因此分屏, 自由窗口与分栏的列数更少.
 *
 * 自动: 列表宽度不小于 [WIDE_MIN_WIDTH_DP] 时按每列 [columnMinWidthDp] 分列 (不再最多 4 列, 由上限约束); 更窄时保持单列满宽.
 * 固定设置 (1 到 [STORED_MAX]) 在列表的上限以内原样生效, 超过上限的存储值按收紧后的值读取且不改写存储, 其他存储值按 [AUTO] 处理.
 * 横屏指列表区域宽大于高 ([isLandscape]), 因此分屏与自由窗口按自身形状取对应的设置. 结果与布局方向及内边距在哪一侧无关, RTL 下由
 * 网格自身镜像各列.
 */
internal class ColumnPolicy(val columnMinWidthDp: Int, val columnFloorWidthDp: Int) {

    init {
        require(columnMinWidthDp > 0) { "columnMinWidthDp must be positive" }
        require(columnFloorWidthDp in 1..columnMinWidthDp) { "columnFloorWidthDp must be positive and at most columnMinWidthDp" }
    }

    /**
     * The column settings for portrait and for landscape, each [AUTO] or 1 to [STORED_MAX].
     *
     * zh-CN: 竖屏与横屏的列数设置, 各为 [AUTO] 或 1 到 [STORED_MAX].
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
     * The most columns a full-width list holds in portrait (m) and in landscape (n), from the display ([limits]). The
     * dialog offers 1 to [options] in both rows and disables the values above the limit of each row.
     *
     * zh-CN: 满宽列表在竖屏 (m) 与横屏 (n) 下最多容纳的列数, 取自显示屏 ([limits]). 对话框两排都提供 1 到 [options], 超出各排上限的值
     * 灰显.
     */
    data class Limits(val portrait: Int, val landscape: Int) {

        /** The limit for [landscape] or portrait. zh-CN: 横屏或竖屏的上限. */
        fun forOrientation(landscape: Boolean): Int = if (landscape) this.landscape else portrait

        /** The largest value either row shows, max(m, n). zh-CN: 两排显示的最大值, 即 max(m, n). */
        val options: Int get() = max(portrait, landscape)

        /**
         * The value a stored [setting] takes for [landscape] or portrait: [AUTO] stays, a fixed count is tightened to the
         * limit of that orientation (the value the dialog checks), a value out of range is read as [AUTO].
         *
         * zh-CN: 存储的设置 [setting] 在横屏或竖屏 ([landscape]) 下的取值: [AUTO] 不变, 固定列数收紧到该方向的上限 (对话框选中的值),
         * 越界值读作 [AUTO].
         */
        fun effective(setting: Int, landscape: Boolean): Int = when (val normalized = normalize(setting)) {
            AUTO -> AUTO
            else -> min(normalized, forOrientation(landscape))
        }
    }

    /**
     * The most columns a list of [widthDp] holds: one per [columnFloorWidthDp], 1 to [STORED_MAX].
     *
     * zh-CN: 宽度为 [widthDp] 的列表最多容纳的列数: 每列 [columnFloorWidthDp], 取 1 到 [STORED_MAX].
     */
    fun maxColumns(widthDp: Float): Int = when {
        widthDp.isNaN() || widthDp <= 0f -> 1
        else -> floor(widthDp / columnFloorWidthDp).toInt().coerceIn(1, STORED_MAX)
    }

    /**
     * The limits of both orientations for a display of [displayWidthDp] by [displayHeightDp] (its real size in the
     * current orientation, system bars included): the short side is the portrait width, the long side the landscape one.
     *
     * zh-CN: [displayWidthDp] x [displayHeightDp] (当前方向上的真实尺寸, 含系统栏) 的显示屏两个方向的上限: 短边为竖屏宽度, 长边为
     * 横屏宽度.
     */
    fun limits(displayWidthDp: Float, displayHeightDp: Float): Limits = Limits(
        portrait = maxColumns(min(displayWidthDp, displayHeightDp)),
        landscape = maxColumns(max(displayWidthDp, displayHeightDp)),
    )

    /**
     * Automatic column count for a list of [widthDp] available width.
     *
     * zh-CN: 可用宽度为 [widthDp] 的列表的自动列数.
     */
    fun columns(widthDp: Float): Int = when {
        !isWide(widthDp) -> 1
        else -> floor(widthDp / columnMinWidthDp).toInt().coerceIn(1, maxColumns(widthDp))
    }

    /**
     * Column count for a list of [widthDp] with the column [setting]: [AUTO] (or a value out of range) gives the
     * automatic count, a fixed count is used up to [maxColumns] of the list.
     *
     * zh-CN: 列数设置为 [setting] 时宽度为 [widthDp] 的列表的列数: [AUTO] (或越界值) 取自动列数, 固定列数在列表的 [maxColumns]
     * 以内原样使用.
     */
    fun columns(widthDp: Float, setting: Int): Int = when (val normalized = normalize(setting)) {
        AUTO -> columns(widthDp)
        else -> min(normalized, maxColumns(widthDp))
    }

    /**
     * Column count from the measured list: [widthPx] minus both horizontal paddings, in dp, with the column [setting]
     * ([AUTO] by default). The paddings only add up, so mirrored insets (RTL) give the same count. Without a density
     * (not attached yet) a fixed setting is used as it is.
     *
     * zh-CN: 由列表测量值计算列数: [widthPx] 减去左右两侧内边距后换算为 dp, 列数设置为 [setting] (默认 [AUTO]). 两侧内边距只做加法,
     * 镜像的内边距 (RTL) 得到相同列数. 没有密度 (尚未挂到窗口) 时固定设置原样使用.
     */
    fun columns(widthPx: Int, paddingLeftPx: Int, paddingRightPx: Int, density: Float, setting: Int = AUTO): Int {
        if (density <= 0f) return normalize(setting).takeIf { it != AUTO } ?: 1
        val available = (widthPx - paddingLeftPx - paddingRightPx).coerceAtLeast(0)
        return columns(available / density, setting)
    }

    /**
     * Column counts of both orientations: the current one ([landscapeNow]) from the list width [listWidthDp], the
     * other one from [otherOrientationWidthDp]; a fixed setting is tightened by each width like the layout does.
     *
     * zh-CN: 两个方向的列数: 当前方向 ([landscapeNow]) 按列表宽度 [listWidthDp] 计算, 另一方向按 [otherOrientationWidthDp] 估算;
     * 固定的设置与排列时一样按各自的宽度收紧.
     */
    fun counts(settings: Settings, landscapeNow: Boolean, listWidthDp: Float, displayWidthDp: Float, displayHeightDp: Float): Counts {
        val current = columns(listWidthDp, settings.forOrientation(landscapeNow))
        val other = columns(otherOrientationWidthDp(listWidthDp, displayWidthDp, displayHeightDp), settings.forOrientation(!landscapeNow))
        return if (landscapeNow) Counts(portrait = other, landscape = current) else Counts(portrait = current, landscape = other)
    }

    companion object {

        const val WIDE_MIN_WIDTH_DP = 600

        /**
         * The largest column count a setting can store (docs/multi-column/ROADMAP.md D1); the display usually allows
         * fewer ([maxColumns]).
         *
         * zh-CN: 列数设置可存储的最大值 (docs/multi-column/ROADMAP.md D1); 显示屏允许的通常更少 ([maxColumns]).
         */
        const val STORED_MAX = 16

        /**
         * The column setting "Auto"; 1 to [STORED_MAX] fix the count.
         *
         * zh-CN: 列数设置 "自动"; 1 到 [STORED_MAX] 为固定列数.
         */
        const val AUTO = 0

        /**
         * Whether a list (or panel host) of [widthDp] counts as wide.
         *
         * zh-CN: 宽度为 [widthDp] 的列表 (或面板宿主) 是否算作宽屏.
         */
        fun isWide(widthDp: Float): Boolean = widthDp >= WIDE_MIN_WIDTH_DP

        /**
         * [setting] when it is [AUTO] or 1 to [STORED_MAX], else [AUTO] (a hand-written value). A stored value above
         * the limit of the display stays here; [columns] and [Limits.effective] tighten it.
         *
         * zh-CN: [setting] 为 [AUTO] 或 1 到 [STORED_MAX] 时原样返回, 否则返回 [AUTO] (手工写入的值). 超过显示屏上限的存储值在此保留,
         * 由 [columns] 与 [Limits.effective] 收紧.
         */
        fun normalize(setting: Int): Int = if (setting in 1..STORED_MAX) setting else AUTO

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
         * automatic, otherwise [fixed] ("Portrait %1$s, landscape %2$s") with the effective count of a fixed side and
         * [autoValue] ("auto (%1$d)") for an automatic side.
         *
         * zh-CN: "列数" 条目的副标题: 两个方向都自动时为 [auto] ("自动 (竖 %1$d, 横 %2$d)"), 否则为 [fixed] ("竖 %1$s, 横 %2$s"),
         * 固定的一侧为生效列数, 自动的一侧为 [autoValue] ("自动 (%1$d)").
         */
        fun summary(settings: Settings, counts: Counts, auto: String, fixed: String, autoValue: String, locale: Locale): String {
            if (settings.isAuto) return String.format(locale, auto, counts.portrait, counts.landscape)
            fun value(landscape: Boolean, count: Int): String = when (settings.forOrientation(landscape)) {
                AUTO -> String.format(locale, autoValue, count)
                else -> String.format(locale, "%d", count)
            }
            return String.format(locale, fixed, value(false, counts.portrait), value(true, counts.landscape))
        }
    }
}
