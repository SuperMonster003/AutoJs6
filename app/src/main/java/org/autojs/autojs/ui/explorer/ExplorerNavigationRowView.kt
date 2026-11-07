package org.autojs.autojs.ui.explorer

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One row of buttons at the top of the path menu, laid out by [ExplorerNavigationLayout] (docs/explorer/ROADMAP.md
 * D19 / T22, appendix B Q34): every button is centered on the center the layout gives it, mirrored in RTL; in an
 * [ExplorerNavigationLayout.Distribution.EQUAL] row it is as wide as its share, in an
 * [ExplorerNavigationLayout.Distribution.ALIGNED_ENDS] row as wide as its content (at most the room around its center, at
 * least 48dp when that room allows). All buttons of a row are as high as the highest one, so that their texts, which
 * start at the top of a text area of a fixed number of lines, share the baseline of their first line.
 *
 * zh-CN: 路径菜单顶部的一排按钮, 按 [ExplorerNavigationLayout] 排列 (ROADMAP D19 / T22, 附录 B Q34): 每个按钮以布局给出的中心
 * 居中, RTL 下镜像; 等分排中按钮宽度为等分宽度, 首尾对齐排中按钮取内容宽度 (不超过其中心两侧可用的空间, 空间允许时不小于 48dp).
 * 同一排的按钮高度一致 (取最高者), 文字从固定行数的文字区顶部排起, 因此第一行文字基线一致.
 */
@SuppressLint("ViewConstructor")
internal class ExplorerNavigationRowView(
    context: Context,
    val row: ExplorerNavigationLayout.Row,
) : ViewGroup(context) {

    private val minButtonWidth = (resources.displayMetrics.density * MIN_BUTTON_DP).roundToInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inner = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val buttons = children.filter { it.visibility != GONE }.toList()
        val limits = ExplorerNavigationLayout.maxButtonWidths(row, inner)
        val equal = row.distribution == ExplorerNavigationLayout.Distribution.EQUAL
        var height = 0
        buttons.forEachIndexed { index, button ->
            val limit = limits.getOrElse(index) { 0 }
            button.measure(MeasureSpec.makeMeasureSpec(limit, if (equal) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            height = maxOf(height, button.measuredHeight)
        }
        buttons.forEachIndexed { index, button ->
            val limit = limits.getOrElse(index) { 0 }
            val buttonWidth = if (equal) limit else button.measuredWidth.coerceIn(min(minButtonWidth, limit), limit)
            button.measure(MeasureSpec.makeMeasureSpec(buttonWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(width, height + paddingTop + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val buttons = children.filter { it.visibility != GONE }.toList()
        val inner = (r - l - paddingLeft - paddingRight).coerceAtLeast(0)
        val offsets = ExplorerNavigationLayout.offsets(row, buttons.map(View::getMeasuredWidth), inner, layoutDirection == LAYOUT_DIRECTION_RTL)
        buttons.forEachIndexed { index, button ->
            val x = paddingLeft + offsets.getOrElse(index) { 0 }
            button.layout(x, paddingTop, x + button.measuredWidth, paddingTop + button.measuredHeight)
        }
    }

    override fun shouldDelayChildPressedState() = false

    private companion object {
        const val MIN_BUTTON_DP = 48
    }
}
