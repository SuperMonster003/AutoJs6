package org.autojs.autojs.ui.widget

import android.content.Context
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * A grid that stays where the user left it while its size changes (docs/multi-column/ROADMAP.md P10.1): split screen, a
 * free-form window, rotation and panes that come and go change the width of a list several times in a row, and with it
 * the columns. A grid on its own keeps the first cell of the first row instead, so each change of the columns may move
 * the list by a row, and a list near its end moves when it gets higher; back at the size of before, the list is elsewhere.
 *
 * The first layout at another size takes the [place] of the list (its first visible row and how much of it is scrolled
 * out of sight) and lays the list out around it, and so does every later change of size, until the user scrolls the list,
 * something else scrolls it ([scrollToPosition], [scrollToPositionWithOffset]), or its content is replaced; rows added or
 * removed before the place move it along. [restore] takes the place a list had in an earlier view.
 *
 * zh-CN: 尺寸变化时停留在用户离开之处的网格 (docs/multi-column/ROADMAP.md P10.1): 分屏, 自由窗口, 旋转以及栏的增减会使列表宽度连续变化多次,
 * 列数随之变化. 网格自身保留的是首行的第一个单元格, 因此每次列数变化都可能使列表移动一行, 接近末尾的列表变高时也会移动; 回到原来的尺寸时,
 * 列表已在别处.
 *
 * 尺寸变化后的第一次布局记下列表的 [place] (首个可见行及其移出可见区域的部分), 并以它为准排列, 之后每次尺寸变化都如此, 直到用户滚动列表, 列表
 * 被其他操作滚动 ([scrollToPosition], [scrollToPositionWithOffset]), 或内容被替换; 在该位置之前增删行时位置随之移动. [restore] 采用列表在
 * 先前视图中的位置.
 */
internal open class PlaceKeepingGridLayoutManager(context: Context, spanCount: Int) : GridLayoutManager(context, spanCount) {

    /**
     * Where a list is: the adapter [position] of its first visible row and the [offset] of that row from the top of the
     * list in pixels, negative when its top is scrolled out of sight.
     *
     * zh-CN: 列表所在的位置: 首个可见行的适配器位置 [position], 以及该行距列表顶部的像素 [offset], 行的顶部移出可见区域时为负值.
     */
    data class Place(val position: Int, val offset: Int)

    // The place to return to, null while the list is where the user left it. zh-CN: 要回到的位置; 列表就在用户离开之处时为 null.
    private var kept: Place? = null

    // A scroll that the next layout carries out: this class does not replace it. zh-CN: 由下一次布局执行的滚动, 此类不会取代它.
    private var scrollRequested = false

    private var laidOutWidth = 0
    private var laidOutHeight = 0

    /**
     * Where the user left the list, also before the rows of a restored place are laid out and while a size in between
     * shows it elsewhere; null without rows.
     *
     * zh-CN: 用户离开列表时所在的位置, 在恢复的位置尚未排列以及中间尺寸下列表位于别处时也是如此; 没有行时为 null.
     */
    val place: Place? get() = kept ?: placeNow()

    /**
     * Scrolls the list to [place] in the next layout, without animation, and keeps it through changes of size.
     *
     * zh-CN: 在下一次布局中把列表滚动到 [place] (没有动画), 并在尺寸变化中保持它.
     */
    fun restore(place: Place) {
        scrollToPositionWithOffset(place.position, place.offset)
        kept = place
    }

    private fun placeNow(): Place? {
        val position = findFirstVisibleItemPosition()
        val view = findViewByPosition(position) ?: return null
        val margin = (view.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        return Place(position, getDecoratedTop(view) - margin - paddingTop)
    }

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        if (!state.isPreLayout) keepPlaceThroughResize(state)
        super.onLayoutChildren(recycler, state)
    }

    private fun keepPlaceThroughResize(state: RecyclerView.State) {
        if (width <= 0 || height <= 0) return
        val resized = laidOutWidth > 0 && (width != laidOutWidth || height != laidOutHeight)
        laidOutWidth = width
        laidOutHeight = height
        if (!resized || scrollRequested) return
        val place = place ?: return
        if (place.position !in 0 until state.itemCount) return
        // Asks for a layout that RecyclerView drops, since this one carries it out. zh-CN: 会请求一次布局, RecyclerView 会忽略它, 因为本次布局已在执行.
        super.scrollToPositionWithOffset(place.position, place.offset)
        kept = place
    }

    override fun onLayoutCompleted(state: RecyclerView.State?) {
        super.onLayoutCompleted(state)
        scrollRequested = false
    }

    override fun scrollToPosition(position: Int) {
        super.scrollToPosition(position)
        kept = null
        scrollRequested = true
    }

    override fun scrollToPositionWithOffset(position: Int, offset: Int) {
        super.scrollToPositionWithOffset(position, offset)
        kept = null
        scrollRequested = true
    }

    override fun scrollVerticallyBy(dy: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): Int {
        val scrolled = super.scrollVerticallyBy(dy, recycler, state)
        if (scrolled != 0) kept = null
        return scrolled
    }

    override fun onAdapterChanged(oldAdapter: RecyclerView.Adapter<*>?, newAdapter: RecyclerView.Adapter<*>?) {
        super.onAdapterChanged(oldAdapter, newAdapter)
        kept = null
    }

    // The changes of the rows below come in the layout after them, so a place restored since then already counts them.
    // zh-CN: 以下各项行的变化在其后的布局中才通知, 因此在此期间恢复的位置已经计入这些变化.

    override fun onItemsChanged(recyclerView: RecyclerView) {
        super.onItemsChanged(recyclerView)
        if (!scrollRequested) kept = null
    }

    override fun onItemsAdded(recyclerView: RecyclerView, positionStart: Int, itemCount: Int) {
        super.onItemsAdded(recyclerView, positionStart, itemCount)
        movePlace { position -> if (position >= positionStart) position + itemCount else position }
    }

    override fun onItemsRemoved(recyclerView: RecyclerView, positionStart: Int, itemCount: Int) {
        super.onItemsRemoved(recyclerView, positionStart, itemCount)
        movePlace { position ->
            when {
                position < positionStart -> position
                position >= positionStart + itemCount -> position - itemCount
                else -> null
            }
        }
    }

    override fun onItemsMoved(recyclerView: RecyclerView, from: Int, to: Int, itemCount: Int) {
        super.onItemsMoved(recyclerView, from, to, itemCount)
        if (!scrollRequested) kept = null
    }

    private fun movePlace(position: (Int) -> Int?) {
        if (scrollRequested) return
        val place = kept ?: return
        kept = position(place.position)?.let { place.copy(position = it) }
    }
}
