package org.autojs.autojs.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.StyleRes
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

/**
 * Thin dividers of a list that may have several columns (docs/plugin-center/ROADMAP.md T27): a line under every cell,
 * as `DividerItemDecoration` draws under every row of a single column (which this reproduces), and a line on the end
 * side of a cell that ends before the last column, also when no cell follows it in its grid row: the last cell of a
 * list or of a group that does not fill its row is closed like the cells above it (9 cells in 4 columns: the ninth
 * has the line too; maintainer, 2026-11-22). A cell that reaches the last column, as a header across the row does,
 * has none. Cells of one grid row are equally high (`GridLayoutManager` measures them to the highest), so the lines
 * between columns run from the top of the row to its divider. The end side follows the layout direction, so RTL draws
 * the lines on the left of each cell.
 *
 * zh-CN: 可能分为多列的列表的细分隔线 (docs/plugin-center/ROADMAP.md T27): 每个单元格下方一条横线 (单列时与
 * `DividerItemDecoration` 在每行下方画的相同), 单元格没有排到最后一列时, 在它的末端一侧画一条竖线, 同一网格行里后面没有单元格时
 * 也画: 列表或分组的最后一个单元格没有排满一行时, 与上方的单元格一样有右侧的线 (4 列 9 个单元格时第 9 个也有; 维护者 2026-11-22).
 * 排到最后一列的单元格 (例如占满整行的标题) 不画. 同一网格行的单元格等高 (`GridLayoutManager` 按最高者测量), 因此列间竖线从行顶
 * 延伸到行下的横线. 末端一侧跟随布局方向, RTL 下竖线在各单元格左侧.
 *
 * With [insetInColumns], the lines of a grid of two or more columns stop short of the cell edges: the line under a cell
 * leaves [INSET_HORIZONTAL_DP] free on both sides, the line between columns [INSET_VERTICAL_DP] at the top and the bottom,
 * so the cells read as items rather than as the boxes of a table (plugin-center Q202, T101). A single column keeps the
 * full lines.
 *
 * zh-CN: [insetInColumns] 为真时, 两列及以上的网格中线条不触及单元格边缘: 单元格下方的横线两侧各留 [INSET_HORIZONTAL_DP], 列间竖线上下各留
 * [INSET_VERTICAL_DP], 单元格看起来是一个个条目而不是表格的格子 (plugin-center Q202, T101). 单列保持通栏的线.
 *
 * The line is `android:listDivider` of the theme of [context], or of [dividerTheme] when given (a page whose own theme
 * replaces the divider with a color of no size, as the settings pages do, still draws the lines of the main pages).
 *
 * zh-CN: 线条取 [context] 主题的 `android:listDivider`, 给出 [dividerTheme] 时取该主题的 (自身主题把分隔线换成无尺寸颜色的页面,
 * 例如设置页, 仍画出与主页面相同的线).
 */
internal class ColumnGridDividers(
    context: Context,
    @StyleRes dividerTheme: Int = 0,
    private val insetInColumns: Boolean = false,
) : RecyclerView.ItemDecoration() {

    private val density = context.resources.displayMetrics.density

    private val theme = if (dividerTheme == 0) context.theme else context.resources.newTheme().apply { applyStyle(dividerTheme, true) }

    private val divider: Drawable? = theme.obtainStyledAttributes(intArrayOf(android.R.attr.listDivider)).let { attributes ->
        try {
            attributes.getDrawable(0)
        } finally {
            attributes.recycle()
        }
    }

    private val bounds = Rect()

    private val thickness: Int
        get() = divider?.intrinsicHeight?.coerceAtLeast(0) ?: 0

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        outRect.set(0, 0, 0, thickness)
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val divider = divider ?: return
        val lineHeight = thickness
        val lineWidth = divider.intrinsicWidth.takeIf { it > 0 } ?: lineHeight
        val grid = parent.layoutManager as? GridLayoutManager
        val spanCount = grid?.spanCount ?: 1
        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        canvas.save()
        if (parent.clipToPadding) {
            canvas.clipRect(parent.paddingLeft, parent.paddingTop, parent.width - parent.paddingRight, parent.height - parent.paddingBottom)
        }
        val inset = insetInColumns && grid != null && spanCount > 1
        val horizontal = if (inset) (INSET_HORIZONTAL_DP * density).roundToInt() else 0
        val vertical = if (inset) (INSET_VERTICAL_DP * density).roundToInt() else 0
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            parent.getDecoratedBoundsWithMargins(child, bounds)
            val offsetY = child.translationY.roundToInt()
            val bottom = bounds.bottom + offsetY
            divider.setBounds(bounds.left + horizontal, bottom - lineHeight, bounds.right - horizontal, bottom)
            divider.draw(canvas)
            if (grid != null && spanCount > 1 && endsBeforeLastColumn(child, spanCount)) {
                val x = if (rtl) bounds.left else bounds.right - lineWidth
                val top = bounds.top + offsetY + vertical
                val end = bottom - lineHeight - vertical
                if (end > top) {
                    divider.setBounds(x, top, x + lineWidth, end)
                    divider.draw(canvas)
                }
            }
        }
        canvas.restore()
    }

    companion object {
        /** The free space at both ends of the line under a cell in columns (dp). zh-CN: 多列时单元格下方横线两端的留白 (dp). */
        const val INSET_HORIZONTAL_DP = 16

        /** The free space at both ends of the line between columns (dp). zh-CN: 列间竖线两端的留白 (dp). */
        const val INSET_VERTICAL_DP = 12
    }

    // The spans of the cell as laid out: a cell being removed keeps them while it leaves, so its line stays until then.
    // zh-CN: 取单元格布局时所占的格: 正在移除的单元格在离开期间保留这些值, 它的线也保留到那时.
    private fun endsBeforeLastColumn(child: View, spanCount: Int): Boolean {
        val params = child.layoutParams as? GridLayoutManager.LayoutParams ?: return false
        return params.spanIndex >= 0 && params.spanIndex + params.spanSize < spanCount
    }
}
