package org.autojs.autojs.ui.widget

import android.content.Context
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * A grid whose column count follows a [ColumnPolicy] and a pair of column settings ([setting] for portrait or
 * landscape): before each layout of the children it measures the list (its width without the paddings, and whether the
 * list area is wider than high) and changes the span count to [spansPerColumn] times the column count when it differs.
 * Rotation, split screen, window resizing and [reload] after a settings change therefore relayout the bound rows with
 * the new count without binding them again. While the soft keyboard shows, the orientation decided before stays (the
 * keyboard shortens the list, as in the Explorer). [onColumnsChanged] reports a new count (after the first layout too).
 *
 * zh-CN: 列数跟随 [ColumnPolicy] 与一组列数设置 ([setting] 取竖屏或横屏) 的网格: 每次布局子项之前测量列表 (去掉内边距后的宽度,
 * 以及列表区域是否宽大于高), 列数变化时把总格数改为 [spansPerColumn] 乘以列数. 因此旋转, 分屏, 窗口尺寸变化以及设置修改后的
 * [reload] 都只按新列数重新排列已绑定的行, 不重新绑定. 软键盘可见时沿用之前的横竖判定 (键盘会压低列表, 与 Explorer 相同).
 * [onColumnsChanged] 报告新的列数 (首次布局后也会报告).
 */
internal class ColumnGridLayoutManager(
    context: Context,
    private val policy: ColumnPolicy,
    private val setting: (landscape: Boolean) -> Int,
    private val spansPerColumn: Int = 1,
) : GridLayoutManager(context, spansPerColumn) {

    private val density = context.resources.displayMetrics.density

    private var recyclerView: RecyclerView? = null

    // The last orientation decided for a measured list (null before the first layout).
    // zh-CN: 上一次为已测量列表作出的横竖判定 (首次布局前为 null).
    private var landscape: Boolean? = null

    /**
     * The column count of the last layout (1 before the first one).
     *
     * zh-CN: 最近一次布局的列数 (首次布局前为 1).
     */
    var columns: Int = 1
        private set

    var onColumnsChanged: ((columns: Int) -> Unit)? = null

    init {
        require(spansPerColumn > 0) { "spansPerColumn must be positive" }
    }

    override fun onAttachedToWindow(view: RecyclerView) {
        super.onAttachedToWindow(view)
        recyclerView = view
    }

    override fun onDetachedFromWindow(view: RecyclerView, recycler: RecyclerView.Recycler) {
        super.onDetachedFromWindow(view, recycler)
        recyclerView = null
    }

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        // Changing the span count here requests a layout that RecyclerView drops, since this one already uses the count.
        // zh-CN: 在此修改总格数会请求一次布局, RecyclerView 会忽略它, 因为本次布局已经采用新的格数.
        if (!state.isPreLayout) updateColumns()
        measureChangedGridRowsAgain()
        super.onLayoutChildren(recycler, state)
    }

    /**
     * GridLayoutManager stretches the shorter cells of a grid row to its tallest one, and measures a laid out cell again
     * only when the cell itself requested a layout. A cell that becomes shorter (a download ends) would keep its row at
     * the stretched height through the other cells: those of each grid row with a changed cell are marked to be measured
     * again (their natural height), so the row takes the height of its tallest cell as it is now. The other grid rows
     * keep their measurement.
     *
     * zh-CN: GridLayoutManager 会把同一网格行中较矮的单元格拉伸到最高单元格的高度, 并且只在单元格自身请求布局时才重新测量已布局的单元格.
     * 单元格变矮时 (下载结束), 同行其他单元格会让该行保持拉伸后的高度: 因此把含有变化单元格的网格行中的其他单元格也标记为重新测量 (按自然
     * 高度), 使该行取当前最高单元格的高度. 其他网格行保留原有测量结果.
     */
    private fun measureChangedGridRowsAgain() {
        if (spanCount <= 1) return
        val changedRowTops = (0 until childCount).mapNotNull { getChildAt(it) }
            .filter { it.isLayoutRequested }
            .mapTo(HashSet()) { getDecoratedTop(it) }
        if (changedRowTops.isEmpty()) return
        (0 until childCount).mapNotNull { getChildAt(it) }
            .filter { !it.isLayoutRequested && getDecoratedTop(it) in changedRowTops }
            .forEach { it.forceLayout() }
    }

    /**
     * Reads the settings again (after the dialog changed them) and lays the list out when the count changes.
     *
     * zh-CN: 重新读取设置 (对话框修改之后), 列数变化时重新排列列表.
     */
    fun reload() {
        updateColumns()
    }

    private fun updateColumns() {
        val widthPx = width
        val heightPx = height
        if (widthPx <= 0) return
        val imeVisible = recyclerView?.let { ViewCompat.getRootWindowInsets(it)?.isVisible(WindowInsetsCompat.Type.ime()) } == true
        val landscapeNow = ColumnPolicy.isLandscape(
            width = widthPx - paddingLeft - paddingRight,
            height = heightPx - paddingTop - paddingBottom,
            imeVisible = imeVisible,
            previous = landscape,
        )
        if (heightPx > 0) landscape = landscapeNow
        val count = policy.columns(widthPx, paddingLeft, paddingRight, density, setting(landscapeNow))
        if (count == columns && spanCount == count * spansPerColumn) return
        columns = count
        spanCount = count * spansPerColumn
        onColumnsChanged?.invoke(count)
    }
}
