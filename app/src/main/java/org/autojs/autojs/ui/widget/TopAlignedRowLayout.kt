package org.autojs.autojs.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout

/**
 * The root of a list row that may be laid out in a grid (docs/plugin-center/ROADMAP.md T27): `GridLayoutManager`
 * measures every cell of a grid row to the height of the highest one, which would center the content of the lower
 * cells (their children are centered vertically). Given an exact height above its own, this layout keeps that height
 * as its size but lays the children out in a band of its own height at the top, so the content of every cell starts
 * at the top and stays as it is in a single column; the rest of the cell stays empty. Any other height is measured as
 * by [LinearLayout].
 *
 * zh-CN: 可能按网格排列的列表行的根布局 (docs/plugin-center/ROADMAP.md T27): `GridLayoutManager` 把同一网格行的每个单元格量成
 * 最高者的高度, 较矮单元格的内容会因子项垂直居中而居中. 本布局在得到高于自身的精确高度时, 尺寸采用该高度, 但子项按自身高度排在
 * 顶部的一段内, 因此每个单元格的内容都从顶部开始, 与单列时相同, 其余部分留空. 其他情况与 [LinearLayout] 相同.
 */
class TopAlignedRowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    // The height of the band the children are laid out in, or -1 to use the whole height.
    // zh-CN: 子项排列所在顶部区段的高度, -1 表示使用整个高度.
    private var contentHeight = -1

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        contentHeight = -1
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.EXACTLY) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val exactHeight = MeasureSpec.getSize(heightMeasureSpec)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(exactHeight, MeasureSpec.AT_MOST))
        val ownHeight = measuredHeight
        if (ownHeight >= exactHeight) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        contentHeight = ownHeight
        setMeasuredDimension(measuredWidth, exactHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val band = contentHeight
        super.onLayout(changed, l, t, r, if (band >= 0) t + band else b)
    }
}
