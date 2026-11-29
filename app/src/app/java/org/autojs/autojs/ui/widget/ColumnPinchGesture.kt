package org.autojs.autojs.ui.widget

import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlin.math.abs

/**
 * A two-finger pinch on a list that follows the multi-column settings (docs/multi-column/ROADMAP.md T8, T24): spreading the
 * fingers takes the number of the current mode's scale group (MultiColumnMode.scaleGroup) one step down, pinching them
 * one step up, or the other way round by the setting MultiColumnPinchDirection ([ColumnPinchStepper], P11.1). The list is
 * told about each step so that it lays itself out with the new number at once, and about the end of the gesture so that
 * it stores the number of the current orientation.
 *
 * The gesture listens as an item touch listener of the list: one finger reaches the list as before (scrolling, taps,
 * long presses, pull-to-refresh and the swipes of a pager). When a second finger touches down and [Callback.canPinch]
 * agrees, the list takes the whole gesture: the rows get a cancel (no tap or long press follows), scrolling stops, and
 * every parent is asked not to intercept and the SwipeRefreshLayouts among them are disabled until the gesture ends
 * (one ignores the request when its target does not scroll nested and would neither pass it on), so neither a
 * SwipeRefreshLayout nor a ViewPager takes the gesture over. The finger left on the screen after the pinch does not
 * scroll until it is lifted.
 *
 * zh-CN: 跟随多栏显示设置的列表上的双指缩放 (docs/multi-column/ROADMAP.md T8, T24): 张开把当前模式的缩放组 (MultiColumnMode.scaleGroup)
 * 的数字减少一档, 捏合增加一档, 也可按设置 MultiColumnPinchDirection 反过来 ([ColumnPinchStepper], P11.1). 每变一档都通知列表, 由它
 * 立即按新数字排列; 手势结束时也通知列表, 由它写入当前方向的数字.
 *
 * 手势作为列表的条目触摸监听器工作: 单指照旧交给列表 (滚动, 点按, 长按, 下拉刷新与翻页滑动). 第二根手指按下且 [Callback.canPinch]
 * 同意时, 列表接管整个手势: 各行收到取消 (不会再触发点按或长按), 滚动停止, 并请求每一层父视图不再拦截, 其中的 SwipeRefreshLayout
 * 在手势结束前停用 (其目标视图不支持嵌套滚动时, 它会忽略这个请求, 也不向上传递), 因此 SwipeRefreshLayout 与 ViewPager 都不会接走手势.
 * 缩放后仍留在屏幕上的那根手指在抬起之前不会滚动列表.
 */
internal class ColumnPinchGesture(private val callback: Callback) : RecyclerView.OnItemTouchListener {

    interface Callback {

        /**
         * Whether a pinch may start now (for example not while the list is empty or refreshing).
         *
         * zh-CN: 现在是否可以开始缩放 (例如列表为空或正在刷新时不可以).
         */
        fun canPinch(): Boolean = true

        /**
         * A pinch begins: returns the stepper starting from the number in effect, or null to ignore this pinch.
         *
         * zh-CN: 缩放开始: 返回从当前生效数字出发的分档器, 返回 null 则忽略这次缩放.
         */
        fun onPinchStart(): ColumnPinchStepper?

        /**
         * The stepper took a step: lay the list out with [ColumnPinchStepper.value], anchored at the item under the focus
         * of the fingers ([keepAnchor], coordinates of the list).
         *
         * zh-CN: 分档器变了一档: 按 [ColumnPinchStepper.value] 排列列表, 以两指中心下的条目为锚点 ([keepAnchor], 列表内的坐标).
         */
        fun onPinchStep(stepper: ColumnPinchStepper, focusX: Float, focusY: Float)

        /**
         * The pinch ended: store [ColumnPinchStepper.value] for the current orientation when [ColumnPinchStepper.changed].
         *
         * zh-CN: 缩放结束: [ColumnPinchStepper.changed] 为真时把 [ColumnPinchStepper.value] 写入当前方向的设置.
         */
        fun onPinchEnd(stepper: ColumnPinchStepper)
    }

    private var recyclerView: RecyclerView? = null

    private var detector: ScaleGestureDetector? = null

    // Whether the list has taken the current gesture. zh-CN: 列表是否已接管当前手势.
    private var intercepting = false

    private var stepper: ColumnPinchStepper? = null

    // The SwipeRefreshLayouts disabled for the current gesture. zh-CN: 为当前手势停用的 SwipeRefreshLayout.
    private val disabledRefreshLayouts = mutableListOf<SwipeRefreshLayout>()

    /**
     * Whether a pinch is in progress (from its first move to the lifting of a finger); tests read it.
     *
     * zh-CN: 是否正在缩放 (从第一次移动到抬起一根手指); 供测试读取.
     */
    val isPinching: Boolean get() = stepper != null

    private val listener = object : ScaleGestureDetector.SimpleOnScaleGestureListener() {

        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            if (!intercepting) return false
            stepper = callback.onPinchStart()
            return stepper != null
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val stepper = stepper ?: return false
            if (stepper.onScale(detector.scaleFactor)) {
                callback.onPinchStep(stepper, detector.focusX, detector.focusY)
            }
            // The factor is taken in: the next one counts from here. zh-CN: 系数已计入, 下一次从这里算起.
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            finishPinch()
        }
    }

    fun attach(recyclerView: RecyclerView) {
        if (this.recyclerView === recyclerView) return
        detach()
        this.recyclerView = recyclerView
        detector = ScaleGestureDetector(recyclerView.context, listener).apply {
            // A double tap and drag would change the number with one finger. zh-CN: 双击后拖动会用单指改变数字.
            isQuickScaleEnabled = false
        }
        recyclerView.addOnItemTouchListener(this)
    }

    fun detach() {
        recyclerView?.removeOnItemTouchListener(this)
        endGesture()
        recyclerView = null
        detector = null
    }

    override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                intercepting = false
                stepper = null
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (!intercepting && e.pointerCount == 2 && callback.canPinch()) {
                intercepting = true
                holdParents(rv)
            }
        }
        detector?.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) endGesture()
        return intercepting
    }

    override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
        detector?.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) endGesture()
    }

    // A row that asks the list not to intercept (a horizontal scroller) keeps its gesture: the list, and with it this
    // listener, no longer sees the events. zh-CN: 请求列表不要拦截的行 (横向滚动视图) 保留其手势: 列表与本监听器不再收到事件.
    override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

    private fun endGesture() {
        finishPinch()
        intercepting = false
        disabledRefreshLayouts.forEach { it.isEnabled = true }
        disabledRefreshLayouts.clear()
    }

    private fun holdParents(rv: RecyclerView) {
        var parent = rv.parent
        while (parent is ViewGroup) {
            if (parent is SwipeRefreshLayout && parent.isEnabled && !parent.isRefreshing) {
                parent.isEnabled = false
                disabledRefreshLayouts += parent
            }
            parent.requestDisallowInterceptTouchEvent(true)
            parent = parent.parent
        }
    }

    private fun finishPinch() {
        val stepper = stepper ?: return
        this.stepper = null
        callback.onPinchEnd(stepper)
    }

    companion object {

        /**
         * Runs [relayout] (a new column or pane count) and keeps the item under ([x], [y]) where it was, so that the list
         * grows or shrinks around the fingers. Without an item under the point the nearest row is the anchor.
         *
         * zh-CN: 执行 [relayout] (新的列数或栏数), 并让 ([x], [y]) 下的条目保持原位, 使列表围绕两指放大或缩小. 该点下没有条目时以最近的行为锚点.
         */
        fun keepAnchor(recyclerView: RecyclerView, x: Float, y: Float, relayout: () -> Unit) {
            val manager = recyclerView.layoutManager as? LinearLayoutManager
            val anchor = recyclerView.findChildViewUnder(x, y) ?: nearestChild(recyclerView, y)
            val position = anchor?.let { recyclerView.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
            if (manager == null || anchor == null || position == RecyclerView.NO_POSITION) {
                relayout()
                return
            }
            val offset = manager.getDecoratedTop(anchor) - recyclerView.paddingTop
            relayout()
            manager.scrollToPositionWithOffset(position, offset)
        }

        private fun nearestChild(recyclerView: RecyclerView, y: Float): View? = (0 until recyclerView.childCount)
            .map { recyclerView.getChildAt(it) }
            .filter { recyclerView.getChildAdapterPosition(it) != RecyclerView.NO_POSITION }
            .minByOrNull { child ->
                when {
                    y < child.top -> child.top - y
                    y > child.bottom -> y - child.bottom
                    else -> 0f
                }.let(::abs)
            }
    }
}
