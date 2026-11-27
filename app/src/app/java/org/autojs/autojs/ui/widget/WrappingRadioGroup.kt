package org.autojs.autojs.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.RadioGroup
import kotlin.math.max
import kotlin.math.min

/**
 * A [RadioGroup] that lays its buttons out in a grid of equal cells and wraps to further rows when they do not fit one
 * (docs/multi-column/ROADMAP.md T4), for groups whose number of choices follows the display (the "Columns" dialog
 * offers up to 16). The single choice, [check], [getCheckedRadioButtonId] and the listener stay those of [RadioGroup],
 * so a button is still found by its tag or id.
 *
 * The cell width is the widest button that is not [LayoutParams.wide]; a wide button (a word such as "Auto") spans as
 * many cells as it needs. The cells of a row stretch to fill the width, and no more columns are made than the buttons
 * need, so a group that fits one row fills it. With [singleRow] all buttons share one row and the cells shrink instead
 * of wrapping. Rows follow the layout direction (mirrored in RTL). Child margins are not used, the gaps are
 * [horizontalSpacing] and [verticalSpacing].
 *
 * zh-CN: 按等宽单元格排列单选按钮, 一行放不下时换到下一行的 [RadioGroup] (docs/multi-column/ROADMAP.md T4), 用于选项数随显示屏
 * 变化的单选组 ("列数" 对话框最多 16 项). 单选语义, [check], [getCheckedRadioButtonId] 与监听器沿用 [RadioGroup], 因此仍可按
 * tag 或 id 找到按钮.
 *
 * 单元格宽度取非 [LayoutParams.wide] 按钮中最宽的一个; 宽按钮 (例如 "自动" 这样的词) 按需要跨越多个单元格. 每行的单元格拉伸到占满
 * 宽度, 列数不超过按钮所需, 因此一行放得下的组会占满这一行. [singleRow] 为真时所有按钮共用一行, 单元格缩小而不换行. 行内顺序跟随
 * 布局方向 (RTL 下镜像). 不使用子视图的外边距, 间距由 [horizontalSpacing] 与 [verticalSpacing] 决定.
 */
internal class WrappingRadioGroup @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : RadioGroup(context, attrs) {

    /**
     * Layout parameters of a button: [wide] lets it span several cells instead of widening every cell.
     *
     * zh-CN: 按钮的布局参数: [wide] 为真时该按钮跨越多个单元格, 而不是让所有单元格变宽.
     */
    class LayoutParams : RadioGroup.LayoutParams {

        var wide: Boolean = false

        constructor(wide: Boolean = false) : super(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) {
            this.wide = wide
        }

        constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

        constructor(source: ViewGroup.LayoutParams) : super(source) {
            if (source is LayoutParams) wide = source.wide
        }
    }

    /**
     * All buttons in one row, the cells shrinking to share the width (a short group such as a mode switch).
     *
     * zh-CN: 所有按钮放在同一行, 单元格缩小以平分宽度 (例如模式切换这类短组).
     */
    var singleRow: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    /** The gap between two cells of a row, in px. zh-CN: 同一行两个单元格之间的间距, 单位 px. */
    var horizontalSpacing: Int = 0
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    /** The gap between two rows, in px. zh-CN: 两行之间的间距, 单位 px. */
    var verticalSpacing: Int = 0
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    /** The number of rows of the last measure, for tests. zh-CN: 最近一次测量的行数, 供测试使用. */
    var rowCount: Int = 0
        private set

    private var cellWidth = 0
    private var cells = IntArray(0)
    private var rowTops = IntArray(0)
    private var rowHeights = IntArray(0)
    private var rows = IntArray(0)

    init {
        orientation = HORIZONTAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val count = childCount
        val visible = (0 until count).map(::getChildAt).filter { it.visibility != View.GONE }
        val natural = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        visible.forEach { child -> child.measure(natural, getChildMeasureSpec(heightMeasureSpec, 0, child.layoutParams.height)) }
        val widest = visible.maxOfOrNull { it.measuredWidth } ?: 0
        val unit = visible.filter { !isWide(it) }.maxOfOrNull { it.measuredWidth } ?: widest
        val gap = horizontalSpacing
        fun span(child: View): Int = when {
            !isWide(child) || unit <= 0 -> 1
            else -> max(1, (child.measuredWidth + gap + unit + gap - 1) / (unit + gap))
        }
        val spans = visible.map(::span)
        val totalSpans = spans.sum()
        val widthMode = View.MeasureSpec.getMode(widthMeasureSpec)
        val horizontalPadding = paddingLeft + paddingRight
        val available = when (widthMode) {
            View.MeasureSpec.UNSPECIFIED -> totalSpans * unit + max(0, totalSpans - 1) * gap
            else -> max(0, View.MeasureSpec.getSize(widthMeasureSpec) - horizontalPadding)
        }
        val columns = when {
            totalSpans == 0 -> 1
            singleRow -> totalSpans
            unit <= 0 -> totalSpans
            else -> min(totalSpans, max(1, (available + gap) / (unit + gap)))
        }
        cellWidth = max(0, (available - (columns - 1) * gap) / columns)

        cells = IntArray(count)
        rows = IntArray(count)
        var row = 0
        var column = 0
        visible.forEachIndexed { index, child ->
            val span = min(spans[index], columns)
            if (column > 0 && column + span > columns) {
                row += 1
                column = 0
            }
            val childIndex = indexOfChild(child)
            cells[childIndex] = column
            rows[childIndex] = row
            val width = cellWidth * span + (span - 1) * gap
            child.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                getChildMeasureSpec(heightMeasureSpec, 0, child.layoutParams.height),
            )
            column += span
        }
        rowCount = if (visible.isEmpty()) 0 else row + 1
        rowHeights = IntArray(rowCount)
        visible.forEach { child ->
            val r = rows[indexOfChild(child)]
            rowHeights[r] = max(rowHeights[r], child.measuredHeight)
        }
        rowTops = IntArray(rowCount)
        var top = paddingTop
        for (r in 0 until rowCount) {
            rowTops[r] = top
            top += rowHeights[r] + if (r < rowCount - 1) verticalSpacing else 0
        }
        val contentWidth = when (widthMode) {
            View.MeasureSpec.EXACTLY -> View.MeasureSpec.getSize(widthMeasureSpec)
            else -> min(
                columns * cellWidth + (columns - 1) * gap + horizontalPadding,
                if (widthMode == View.MeasureSpec.AT_MOST) View.MeasureSpec.getSize(widthMeasureSpec) else Int.MAX_VALUE,
            )
        }
        val contentHeight = top + paddingBottom
        setMeasuredDimension(
            resolveSize(max(contentWidth, suggestedMinimumWidth), widthMeasureSpec),
            resolveSize(max(contentHeight, suggestedMinimumHeight), heightMeasureSpec),
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        val width = r - l
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE || index >= cells.size) continue
            val row = rows[index]
            if (row >= rowCount) continue
            val start = cells[index] * (cellWidth + horizontalSpacing)
            val left = if (rtl) width - paddingRight - start - child.measuredWidth else paddingLeft + start
            val top = rowTops[row] + (rowHeights[row] - child.measuredHeight) / 2
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    private fun isWide(child: View) = (child.layoutParams as? LayoutParams)?.wide == true

    override fun checkLayoutParams(p: ViewGroup.LayoutParams?) = p is LayoutParams

    override fun generateDefaultLayoutParams() = LayoutParams()

    override fun generateLayoutParams(attrs: AttributeSet?) = LayoutParams(context, attrs)

    override fun generateLayoutParams(p: ViewGroup.LayoutParams) = LayoutParams(p)
}
