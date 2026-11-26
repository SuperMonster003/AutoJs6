package org.autojs.autojs.ui.widget

import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The layout of a multi-column list from its settings (docs/multi-column/ROADMAP.md D1 / D2, T5 / T6): how many panes
 * and how many columns per pane a container of a given size shows. [columns] is the column policy of the list (the
 * widths of one column, [ColumnPolicy]); a pane is at least [paneFloorWidthDp] wide (180dp for files and plugins, T5).
 *
 * Orientation (T6): the whole container (all panes together) decides portrait or landscape, wider than high, and the
 * setting of that orientation is handed down to every pane; each pane uses only its own width to tighten. Tightening
 * (D1 / T5): the panes are at most [maxPanes] of the container and the limit of the display; the columns of a pane are
 * at most what the pane width holds ([ColumnPolicy.maxColumns]), "Auto" splits a pane only from
 * [ColumnPolicy.WIDE_MIN_WIDTH_DP]. Stored values above a limit are read tightened and not rewritten.
 *
 * zh-CN: 由设置计算多栏列表的排版 (docs/multi-column/ROADMAP.md D1 / D2, T5 / T6): 一定尺寸的容器显示几栏, 每栏几列. [columns]
 * 为该列表的列数策略 (每列宽度, [ColumnPolicy]); 每栏至少 [paneFloorWidthDp] 宽 (文件与插件都是 180dp, T5).
 *
 * 横竖 (T6): 由整个容器 (所有栏合起来) 判定, 宽大于高为横屏, 该方向的设置下发给每一栏; 各栏只用自己的宽度做收紧. 收紧 (D1 / T5):
 * 栏数不超过容器的 [maxPanes] 与显示屏的上限; 每栏的列数不超过栏宽能容纳的列数 ([ColumnPolicy.maxColumns]), "自动" 在栏宽达到
 * [ColumnPolicy.WIDE_MIN_WIDTH_DP] 时才分列. 超过上限的存储值按收紧后的值读取, 不改写存储.
 */
internal class MultiColumnPolicy(val columns: ColumnPolicy, val paneFloorWidthDp: Int = PANE_FLOOR_WIDTH_DP) {

    init {
        require(paneFloorWidthDp > 0) { "paneFloorWidthDp must be positive" }
    }

    /**
     * The pane settings for portrait and for landscape, each 1 to [ColumnPolicy.STORED_MAX].
     *
     * zh-CN: 竖屏与横屏的分栏数设置, 各为 1 到 [ColumnPolicy.STORED_MAX].
     */
    data class Panes(val portrait: Int = DEFAULT_PANES, val landscape: Int = DEFAULT_PANES) {

        /** The setting for [landscape] or portrait, a value out of range read as the default. zh-CN: 横屏或竖屏的设置, 越界值读作默认值. */
        fun forOrientation(landscape: Boolean): Int = MultiColumnGroup.PANES.normalize(if (landscape) this.landscape else portrait)
    }

    /**
     * All multi-column settings of a page: the stored [mode] and the three groups (D2), defaults as stored (T3).
     *
     * zh-CN: 一个界面的全部多栏显示设置: 存储的模式 [mode] 与三组数字 (D2), 默认值与存储的默认值相同 (T3).
     */
    data class Settings(
        val mode: MultiColumnMode = MultiColumnMode.TILED,
        val columns: ColumnPolicy.Settings = ColumnPolicy.Settings(),
        val panes: Panes = Panes(),
        val paneColumns: ColumnPolicy.Settings = ColumnPolicy.Settings(),
    ) {

        /** The setting of [group] for [landscape] or portrait. zh-CN: 该组在横屏或竖屏的设置. */
        fun value(group: MultiColumnGroup, landscape: Boolean): Int = when (group) {
            MultiColumnGroup.COLUMNS -> columns.forOrientation(landscape)
            MultiColumnGroup.PANES -> panes.forOrientation(landscape)
            MultiColumnGroup.PANE_COLUMNS -> paneColumns.forOrientation(landscape)
        }

        /** These settings with [value] for [group] in [landscape] or portrait. zh-CN: 把该组该方向改为 [value] 后的设置. */
        fun with(group: MultiColumnGroup, landscape: Boolean, value: Int): Settings {
            fun ColumnPolicy.Settings.with() = if (landscape) copy(landscape = value) else copy(portrait = value)
            return when (group) {
                MultiColumnGroup.COLUMNS -> copy(columns = columns.with())
                MultiColumnGroup.PANES -> copy(panes = if (landscape) panes.copy(landscape = value) else panes.copy(portrait = value))
                MultiColumnGroup.PANE_COLUMNS -> copy(paneColumns = paneColumns.with())
            }
        }
    }

    /**
     * The limits of the three groups from the display ([limits]): the dialog offers 1 to [ColumnPolicy.Limits.options]
     * in both rows of a group and disables the values above the limit of each row (D1 / T4).
     *
     * zh-CN: 由显示屏得到的三组上限 ([limits]): 对话框每组两排都提供 1 到 [ColumnPolicy.Limits.options], 超出各排上限的值灰显
     * (D1 / T4).
     */
    data class Limits(val columns: ColumnPolicy.Limits, val panes: ColumnPolicy.Limits, val paneColumns: ColumnPolicy.Limits) {

        /** The limits of [group]. zh-CN: 该组的上限. */
        fun forGroup(group: MultiColumnGroup): ColumnPolicy.Limits = when (group) {
            MultiColumnGroup.COLUMNS -> columns
            MultiColumnGroup.PANES -> panes
            MultiColumnGroup.PANE_COLUMNS -> paneColumns
        }

        /**
         * The value a stored [setting] of [group] takes for [landscape] or portrait (the value the dialog checks):
         * "Auto" stays, a number is tightened to the limit of that orientation.
         *
         * zh-CN: 该组的存储值 [setting] 在横屏或竖屏下的取值 (对话框选中的值): "自动" 不变, 数字收紧到该方向的上限.
         */
        fun effective(group: MultiColumnGroup, setting: Int, landscape: Boolean): Int = when (val normalized = group.normalize(setting)) {
            ColumnPolicy.AUTO -> ColumnPolicy.AUTO
            else -> min(normalized, forGroup(group).forOrientation(landscape))
        }
    }

    /**
     * What a container shows: the [mode] in effect, its orientation ([landscape], T6), the number of [panes] (1 when
     * tiled), the [columnsPerPane] (1 when split) and the width of one pane ([paneWidthDp], the container width when
     * tiled).
     *
     * zh-CN: 容器的显示结果: 生效的模式 [mode], 横竖 ([landscape], T6), 栏数 [panes] (平铺为 1), 每栏列数 [columnsPerPane] (分栏为
     * 1), 以及每栏宽度 ([paneWidthDp], 平铺时为容器宽度).
     */
    data class Layout(val mode: MultiColumnMode, val landscape: Boolean, val panes: Int, val columnsPerPane: Int, val paneWidthDp: Float) {

        /**
         * The number of [group] in effect: the panes for "Panes", the columns of a pane for the column groups (the base
         * a pinch from "Auto" starts at, T8).
         *
         * zh-CN: 该组生效的数字: "分栏数" 为栏数, 列数两组为每栏列数 (从 "自动" 出发的双指缩放以它为基准, T8).
         */
        fun value(group: MultiColumnGroup): Int = if (group == MultiColumnGroup.PANES) panes else columnsPerPane
    }

    /**
     * The layouts of both orientations, for the summary of the "Multi-column" items (T7).
     *
     * zh-CN: 两个方向的排版, 用于 "多栏显示" 条目的副标题 (T7).
     */
    data class Counts(val portrait: Layout, val landscape: Layout)

    /**
     * The most panes a container of [widthDp] holds: one per [paneFloorWidthDp], 1 to [ColumnPolicy.STORED_MAX].
     *
     * zh-CN: 宽度为 [widthDp] 的容器最多容纳的栏数: 每栏 [paneFloorWidthDp], 取 1 到 [ColumnPolicy.STORED_MAX].
     */
    fun maxPanes(widthDp: Float): Int = when {
        widthDp.isNaN() || widthDp <= 0f -> 1
        else -> floor(widthDp / paneFloorWidthDp).toInt().coerceIn(1, ColumnPolicy.STORED_MAX)
    }

    /**
     * The width of one of [panes] panes in a container of [containerWidthDp], with [dividerWidthDp] between two panes.
     *
     * zh-CN: 宽度为 [containerWidthDp] 的容器分为 [panes] 栏 (两栏之间有 [dividerWidthDp] 宽的分隔线) 时每栏的宽度.
     */
    fun paneWidthDp(containerWidthDp: Float, panes: Int, dividerWidthDp: Float = 0f): Float {
        val count = panes.coerceAtLeast(1)
        return ((containerWidthDp - dividerWidthDp * (count - 1)) / count).coerceAtLeast(0f)
    }

    /**
     * The limits of the three groups for a display of [displayWidthDp] by [displayHeightDp] (its real size in the
     * current orientation, system bars included; T1 / T5): the short side for portrait and the long side for landscape.
     * The panes hold one per [paneFloorWidthDp]; the columns per pane are those a pane holds when the side is split
     * into the panes of [settings] (tightened to the limit of that orientation).
     *
     * zh-CN: [displayWidthDp] x [displayHeightDp] (当前方向上的真实尺寸, 含系统栏; T1 / T5) 的显示屏三组的上限: 短边为竖屏, 长边为
     * 横屏. 栏数按每栏 [paneFloorWidthDp] 计算; 每栏列数为该边按 [settings] 的栏数 (收紧到该方向上限) 分栏后一栏能容纳的列数.
     */
    fun limits(displayWidthDp: Float, displayHeightDp: Float, settings: Settings, dividerWidthDp: Float = 0f): Limits {
        val short = min(displayWidthDp, displayHeightDp)
        val long = max(displayWidthDp, displayHeightDp)
        val panes = ColumnPolicy.Limits(portrait = maxPanes(short), landscape = maxPanes(long))
        fun paneColumns(side: Float, landscape: Boolean): Int {
            val count = min(settings.panes.forOrientation(landscape), panes.forOrientation(landscape))
            return columns.maxColumns(paneWidthDp(side, count, dividerWidthDp))
        }
        return Limits(
            columns = columns.limits(displayWidthDp, displayHeightDp),
            panes = panes,
            paneColumns = ColumnPolicy.Limits(portrait = paneColumns(short, false), landscape = paneColumns(long, true)),
        )
    }

    /**
     * The layout of a container of [widthDp] in the given orientation ([landscape], decided for the whole container,
     * T6) with [settings]. A host without panes ([supportsSplit] false) is laid out tiled whatever mode is stored
     * ([MultiColumnMode.effective]). [displayLimits], when given, bounds the panes and the tiled columns further (the
     * layout never shows more than the dialog offers); [dividerWidthDp] is taken from the container between two panes.
     *
     * zh-CN: 宽度为 [widthDp] 的容器在给定方向 ([landscape], 按整个容器判定, T6) 下按 [settings] 的排版. 宿主不支持分栏
     * ([supportsSplit] 为假) 时不论存储的模式如何都按平铺排版 ([MultiColumnMode.effective]). 给出 [displayLimits] 时栏数与平铺列数
     * 再受其约束 (排版不超过对话框提供的数字); 两栏之间从容器宽度中扣除 [dividerWidthDp].
     */
    fun layout(
        widthDp: Float,
        landscape: Boolean,
        settings: Settings,
        supportsSplit: Boolean,
        displayLimits: Limits? = null,
        dividerWidthDp: Float = 0f,
    ): Layout {
        val width = if (widthDp.isNaN()) 0f else widthDp.coerceAtLeast(0f)
        return when (val mode = MultiColumnMode.effective(settings.mode, supportsSplit)) {
            MultiColumnMode.TILED -> {
                val count = columns.columns(width, settings.columns.forOrientation(landscape))
                val limit = displayLimits?.columns?.forOrientation(landscape) ?: count
                Layout(mode, landscape, panes = 1, columnsPerPane = min(count, limit).coerceAtLeast(1), paneWidthDp = width)
            }
            MultiColumnMode.SPLIT, MultiColumnMode.SPLIT_TILED -> {
                val panes = panes(width, landscape, settings, displayLimits, dividerWidthDp)
                val paneWidth = paneWidthDp(width, panes, dividerWidthDp)
                val columnsPerPane = when (mode) {
                    MultiColumnMode.SPLIT -> 1
                    else -> {
                        val count = columns.columns(paneWidth, settings.paneColumns.forOrientation(landscape))
                        val limit = displayLimits?.paneColumns?.forOrientation(landscape) ?: count
                        min(count, limit).coerceAtLeast(1)
                    }
                }
                Layout(mode, landscape, panes, columnsPerPane, paneWidth)
            }
        }
    }

    /**
     * The layout of a container of [widthDp] by [heightDp]: landscape when the whole container is wider than high (T6),
     * with the soft keyboard ([imeVisible]) keeping the [previousLandscape] decision as [ColumnPolicy.isLandscape] does.
     *
     * zh-CN: [widthDp] x [heightDp] 容器的排版: 整个容器宽大于高为横屏 (T6); 软键盘可见 ([imeVisible]) 时沿用之前的判定
     * [previousLandscape], 与 [ColumnPolicy.isLandscape] 相同.
     */
    fun layout(
        widthDp: Float,
        heightDp: Float,
        settings: Settings,
        supportsSplit: Boolean,
        displayLimits: Limits? = null,
        dividerWidthDp: Float = 0f,
        imeVisible: Boolean = false,
        previousLandscape: Boolean? = null,
    ): Layout {
        val landscape = if (imeVisible && previousLandscape != null) previousLandscape else widthDp > heightDp
        return layout(widthDp, landscape, settings, supportsSplit, displayLimits, dividerWidthDp)
    }

    /**
     * The layouts of both orientations: the current one ([landscapeNow]) from the container width [listWidthDp], the
     * other one from [ColumnPolicy.otherOrientationWidthDp]; both bounded by the limits of the display.
     *
     * zh-CN: 两个方向的排版: 当前方向 ([landscapeNow]) 按容器宽度 [listWidthDp] 计算, 另一方向按
     * [ColumnPolicy.otherOrientationWidthDp] 估算; 两者都受显示屏上限约束.
     */
    fun counts(
        settings: Settings,
        supportsSplit: Boolean,
        landscapeNow: Boolean,
        listWidthDp: Float,
        displayWidthDp: Float,
        displayHeightDp: Float,
        dividerWidthDp: Float = 0f,
    ): Counts {
        val limits = limits(displayWidthDp, displayHeightDp, settings, dividerWidthDp)
        val current = layout(listWidthDp, landscapeNow, settings, supportsSplit, limits, dividerWidthDp)
        val otherWidth = ColumnPolicy.otherOrientationWidthDp(listWidthDp, displayWidthDp, displayHeightDp)
        val other = layout(otherWidth, !landscapeNow, settings, supportsSplit, limits, dividerWidthDp)
        return if (landscapeNow) Counts(portrait = other, landscape = current) else Counts(portrait = current, landscape = other)
    }

    private fun panes(width: Float, landscape: Boolean, settings: Settings, displayLimits: Limits?, dividerWidthDp: Float): Int {
        var count = min(settings.panes.forOrientation(landscape), maxPanes(width))
        displayLimits?.let { count = min(count, it.panes.forOrientation(landscape)) }
        // A divider takes its width from the panes: drop panes until each one keeps the floor width.
        // zh-CN: 分隔线占用栏的宽度: 减少栏数直到每栏都不窄于下限.
        while (count > 1 && paneWidthDp(width, count, dividerWidthDp) < paneFloorWidthDp) count--
        return count.coerceAtLeast(1)
    }

    companion object {

        /** The floor width of one pane, files and plugins alike (T5). zh-CN: 每栏的宽度下限, 文件与插件相同 (T5). */
        const val PANE_FLOOR_WIDTH_DP = 180

        /** The default of "Panes" in both orientations (T3). zh-CN: 两个方向 "分栏数" 的默认值 (T3). */
        const val DEFAULT_PANES = 2

        /**
         * The summary of a "Multi-column" item (T7) for the mode in effect: tiled keeps the summary of the columns
         * ([ColumnPolicy.summary] with [tiledAuto] / [tiledFixed] / [tiledAutoValue]); split reads [split] ("Split:
         * portrait %1$d, landscape %2$d", the panes); split and tiled reads [splitTiled] ("Split + tiled: portrait %1$d x
         * %2$d, landscape %3$d x %4$d", panes x columns per pane). All numbers are the values in effect ([counts]).
         *
         * zh-CN: "多栏显示" 条目按生效模式的副标题 (T7): 平铺沿用列数的副标题 ([ColumnPolicy.summary], 用 [tiledAuto] / [tiledFixed] /
         * [tiledAutoValue]); 分栏为 [split] ("分栏: 竖 %1$d, 横 %2$d", 栏数); 分栏 + 平铺为 [splitTiled] ("分栏 + 平铺: 竖 %1$d x
         * %2$d, 横 %3$d x %4$d", 栏数 x 每栏列数). 数字都是生效值 ([counts]).
         */
        fun summary(
            settings: Settings,
            supportsSplit: Boolean,
            counts: Counts,
            tiledAuto: String,
            tiledFixed: String,
            tiledAutoValue: String,
            split: String,
            splitTiled: String,
            locale: Locale,
        ): String = when (MultiColumnMode.effective(settings.mode, supportsSplit)) {
            MultiColumnMode.TILED -> ColumnPolicy.summary(
                settings = settings.columns,
                counts = ColumnPolicy.Counts(counts.portrait.columnsPerPane, counts.landscape.columnsPerPane),
                auto = tiledAuto,
                fixed = tiledFixed,
                autoValue = tiledAutoValue,
                locale = locale,
            )
            MultiColumnMode.SPLIT -> String.format(locale, split, counts.portrait.panes, counts.landscape.panes)
            MultiColumnMode.SPLIT_TILED -> String.format(
                locale, splitTiled,
                counts.portrait.panes, counts.portrait.columnsPerPane, counts.landscape.panes, counts.landscape.columnsPerPane,
            )
        }
    }
}
