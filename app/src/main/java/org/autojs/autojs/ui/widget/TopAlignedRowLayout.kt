package org.autojs.autojs.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout

/**
 * The root of a list row that may be laid out in a grid (docs/plugin-center/ROADMAP.md T27): `GridLayoutManager`
 * measures every cell of a grid row to the height of the highest one, which would center the content of the lower
 * cells (their children are centered vertically). Given an exact height above its own, this layout keeps that height
 * as its size but lays the children out in a band of its own height at the top, so the content of every cell starts
 * at the top and stays as it is in a single column; the rest of the cell stays empty. Any other height is measured as
 * by [LinearLayout]. Before each measure it can tell its owner the width it got ([beforeMeasure]), so a narrow cell can
 * hide parts of itself first (plugin-center T49), as the rows of the file explorer do. A [pressSource] child lends it its
 * pressed and focused states, so a foreground on this layout highlights the whole cell, also the part below the content
 * in a grid row, while that child is pressed (plugin-center T102). [interceptTouch] lets the owner take the touches of
 * the children (plugin-center P25).
 *
 * zh-CN: 可能按网格排列的列表行的根布局 (docs/plugin-center/ROADMAP.md T27): `GridLayoutManager` 把同一网格行的每个单元格量成
 * 最高者的高度, 较矮单元格的内容会因子项垂直居中而居中. 本布局在得到高于自身的精确高度时, 尺寸采用该高度, 但子项按自身高度排在
 * 顶部的一段内, 因此每个单元格的内容都从顶部开始, 与单列时相同, 其余部分留空. 其他情况与 [LinearLayout] 相同. 每次测量前可把得到的
 * 宽度告诉持有者 ([beforeMeasure]), 使较窄的单元格先隐藏部分内容 (plugin-center T49), 与文件管理器的行相同. 子项 [pressSource]
 * 把其按下与聚焦状态借给本布局, 该子项被按下时本布局的前景高亮整个单元格, 包括网格行中内容下方的部分 (plugin-center T102).
 * [interceptTouch] 让持有者接管子项的触摸 (plugin-center P25).
 */
class TopAlignedRowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    // The height of the band the children are laid out in, or -1 to use the whole height.
    // zh-CN: 子项排列所在顶部区段的高度, -1 表示使用整个高度.
    private var contentHeight = -1

    /**
     * Called with the width (px) before each measure that has one; it may change the visibility or the layout parameters
     * of descendants, which this measure then takes into account.
     * zh-CN: 每次带宽度的测量之前以该宽度 (px) 调用; 可以改变子孙视图的可见性或布局参数, 本次测量随即生效.
     */
    var beforeMeasure: ((width: Int) -> Unit)? = null

    /**
     * A child whose drawable states (pressed, focused) this layout takes on as well, unlike [addStatesFromChildren], which
     * takes them from every child: the buttons of a row keep their own pressed state.
     * zh-CN: 本布局同时取用其可绘制状态 (按下, 聚焦) 的子项; 与取用所有子项状态的 [addStatesFromChildren] 不同, 行中的按钮保留各自的按下状态.
     */
    var pressSource: View? = null
        set(value) {
            field = value
            refreshDrawableState()
        }

    /**
     * Decides from each touch event whether this layout takes the gesture from its children (a row whose cells only toggle
     * their selection, plugin-center P25); null leaves it to [LinearLayout].
     * zh-CN: 按每个触摸事件决定本布局是否从子项手中接管手势 (单元格只切换选择状态的行, plugin-center P25); 为 null 时交给 [LinearLayout].
     */
    var interceptTouch: ((MotionEvent) -> Boolean)? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
        interceptTouch?.invoke(ev) ?: super.onInterceptTouchEvent(ev)

    override fun onCreateDrawableState(extraSpace: Int): IntArray {
        val source = pressSource ?: return super.onCreateDrawableState(extraSpace)
        val lent = source.drawableState.filter { it == android.R.attr.state_pressed || it == android.R.attr.state_focused }.toIntArray()
        return mergeDrawableStates(super.onCreateDrawableState(extraSpace + lent.size), lent)
    }

    override fun childDrawableStateChanged(child: View) {
        super.childDrawableStateChanged(child)
        if (child === pressSource) refreshDrawableState()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        contentHeight = -1
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            beforeMeasure?.invoke(MeasureSpec.getSize(widthMeasureSpec))
        }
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
