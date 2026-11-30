package org.autojs.autojs.ui.widget

import android.content.Context
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView

/**
 * A grid whose column count follows a [ColumnPolicy] and a pair of column settings ([setting] for portrait or
 * landscape): before each layout of the children it measures the list (its width without the paddings, and whether the
 * list area is wider than high) and changes the span count to [spansPerColumn] times the column count when it differs.
 * Rotation, split screen, window resizing and [reload] after a settings change therefore relayout the bound rows with
 * the new count without binding them again, around the row the user left at the top ([PlaceKeepingGridLayoutManager]).
 * While the soft keyboard shows, the orientation decided before stays (the keyboard shortens the list, as in the
 * Explorer). [onColumnsChanged] reports a new count (after the first layout too).
 *
 * zh-CN: 列数跟随 [ColumnPolicy] 与一组列数设置 ([setting] 取竖屏或横屏) 的网格: 每次布局子项之前测量列表 (去掉内边距后的宽度,
 * 以及列表区域是否宽大于高), 列数变化时把总格数改为 [spansPerColumn] 乘以列数. 因此旋转, 分屏, 窗口尺寸变化以及设置修改后的
 * [reload] 都只按新列数重新排列已绑定的行, 不重新绑定, 并以用户停下时位于顶部的行为准 ([PlaceKeepingGridLayoutManager]). 软键盘可见时沿用之前的
 * 横竖判定 (键盘会压低列表, 与 Explorer 相同). [onColumnsChanged] 报告新的列数 (首次布局后也会报告).
 */
internal class ColumnGridLayoutManager(
    context: Context,
    private val policy: ColumnPolicy,
    private val setting: (landscape: Boolean) -> Int,
    private val spansPerColumn: Int = 1,
) : PlaceKeepingGridLayoutManager(context, spansPerColumn) {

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

    // The setting a pinch or the floating bar shows before it is stored (null: the stored one).
    // zh-CN: 缩放或浮动条在写入之前预览的设置 (null 表示使用已存储的设置).
    private var previewSetting: Int? = null

    /**
     * Whether the list was last laid out as landscape (wider than high, see [ColumnPolicy.isLandscape]); before the first
     * layout the shape of the list decides.
     *
     * zh-CN: 列表最近一次是否按横屏排列 (宽大于高, 见 [ColumnPolicy.isLandscape]); 首次布局前按列表的形状判断.
     */
    val isLandscape: Boolean
        get() = landscape ?: ColumnPolicy.isLandscape(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)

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

    /**
     * Lays the list out with [setting] in place of the stored setting of the current orientation, or with the stored one
     * again when [setting] is null (docs/multi-column/ROADMAP.md T8, T9: a pinch and the floating bar show each step at
     * once and store it when the finger lifts).
     *
     * zh-CN: 用 [setting] 代替当前方向已存储的设置排列列表; [setting] 为 null 时恢复使用已存储的设置 (docs/multi-column/ROADMAP.md T8,
     * T9: 缩放与浮动条每变一档都立即显示, 手指抬起时才写入).
     */
    fun preview(setting: Int?) {
        previewSetting = setting
        updateColumns()
    }

    /**
     * The most columns the list fits at its current width (the upper bound of a pinch and of the floating bar).
     *
     * zh-CN: 列表在当前宽度下最多可排的列数 (缩放与浮动条的上限).
     */
    fun maxColumns(): Int = policy.columns(width, paddingLeft, paddingRight, density, ColumnPolicy.STORED_MAX)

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
        val count = policy.columns(widthPx, paddingLeft, paddingRight, density, previewSetting ?: setting(landscapeNow))
        if (count == columns && spanCount == count * spansPerColumn) return
        columns = count
        spanCount = count * spansPerColumn
        onColumnsChanged?.invoke(count)
    }
}
