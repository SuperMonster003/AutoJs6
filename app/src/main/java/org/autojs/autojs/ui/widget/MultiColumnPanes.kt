package org.autojs.autojs.ui.widget

import android.content.Context
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import org.autojs.autojs6.R
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The panes of a page that follows the multi-column settings, side by side (docs/multi-column/ROADMAP.md T11, P5.1):
 * one pane when tiled, the stored number of panes in the split modes, as [MultiColumnPolicy.layout] allows at the width
 * of the container. Pane 0 is the child the layout declares and is never removed (a page may keep state in it that a
 * detach would clear); [Host.createPane] creates the panes after it and [Host.onPaneRemoved] lets go of the last ones
 * when there are fewer. The order of the panes follows the layout direction (mirrored in RTL), a thin divider between
 * them.
 *
 * The container decides the orientation from its own size (T6): with the soft keyboard showing, the decision made before
 * stays. The active pane is the one touched last (pressed, not only scrolled); the host acts on it with what the page
 * offers once (a floating button, the search of the toolbar, the back key).
 *
 * zh-CN: 跟随多栏显示设置的页面的栏, 并排显示 (docs/multi-column/ROADMAP.md T11, P5.1): 平铺时一栏, 分栏模式下为存储的栏数,
 * 以容器宽度下 [MultiColumnPolicy.layout] 允许的为准. 第 0 栏是布局声明的子视图, 从不移除 (页面可能在其中保存状态, 脱离窗口会清空);
 * 之后的栏由 [Host.createPane] 新建, 栏数减少时由 [Host.onPaneRemoved] 释放末尾的栏. 栏序跟随布局方向 (RTL 时镜像), 栏间有细分隔线.
 *
 * 容器按自身尺寸判定横竖 (T6): 软键盘可见时沿用之前的判定. 活动栏为最后触摸 (按下, 不只是滚动) 的栏; 页面只有一份的操作
 * (悬浮按钮, 工具栏搜索, 返回键) 由宿主作用于活动栏.
 */
internal class MultiColumnPanes @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    interface Host {

        /**
         * Creates the view of pane [index] (1 and up). [initial] is true while the page is laid out the first time (the
         * panes take their stored state or the start directories of a cold start), false for a pane added later.
         *
         * zh-CN: 新建第 [index] 栏 (从 1 起) 的视图. 页面首次排版时 [initial] 为 true (各栏取已保存的状态或冷启动的起始目录), 之后
         * 增加的栏为 false.
         */
        fun createPane(index: Int, initial: Boolean): View

        /**
         * Pane [index] leaves the page (there are fewer panes now): end what it was doing and forget its stored state.
         * Called before its view is removed.
         *
         * zh-CN: 第 [index] 栏离开页面 (栏数减少): 结束它正在进行的操作并丢弃其已保存的状态. 在移除其视图之前调用.
         */
        fun onPaneRemoved(index: Int, view: View)

        /** The active pane changed. zh-CN: 活动栏发生变化. */
        fun onActivePaneChanged(index: Int) = Unit

        /**
         * The panes were laid out again ([layout]: the mode, the orientation, the panes and the columns per pane), after
         * panes were added or removed.
         *
         * zh-CN: 栏重新排列 ([layout]: 模式, 横竖, 栏数与每栏列数), 在增删栏之后调用.
         */
        fun onLayoutChanged(layout: MultiColumnPolicy.Layout) = Unit
    }

    private var host: Host? = null
    private lateinit var policy: MultiColumnPolicy
    private lateinit var store: MultiColumnStore
    private var supportsSplit = false

    private val dividerPx = max(1, resources.displayMetrics.density.roundToInt())

    /** The width of the divider between two panes. zh-CN: 两栏之间分隔线的宽度. */
    val dividerWidthDp: Float get() = dividerPx / resources.displayMetrics.density

    // The orientation decided last for a measured container (null before the first layout).
    // zh-CN: 上一次为已测量的容器作出的横竖判定 (首次布局前为 null).
    private var lastLandscape: Boolean? = null

    // A value of a group laid out in place of the stored one (a pinch, the slider of the floating bar).
    // zh-CN: 代替已存储值用来排列的某一组的数字 (缩放, 浮动条的滑块).
    private var preview: Pair<MultiColumnGroup, Int>? = null

    private var laidOut = false

    private val syncRunnable = Runnable { reload() }

    /** The index of the active pane. zh-CN: 活动栏的序号. */
    var activeIndex = 0
        private set

    /** The last layout of the panes. zh-CN: 栏的最近一次排列. */
    var layout: MultiColumnPolicy.Layout? = null
        private set

    init {
        orientation = HORIZONTAL
        isBaselineAligned = false
        showDividers = SHOW_DIVIDER_MIDDLE
        dividerDrawable = GradientDrawable().apply {
            setColor(context.getColor(R.color.day_night_alpha_20))
            setSize(dividerPx, 0)
        }
    }

    /**
     * Starts following [store] for [host], with the panes [policy] allows ([supportsSplit] false keeps one pane).
     *
     * zh-CN: 开始为 [host] 跟随 [store] 的设置, 栏数按 [policy] 允许的计算 ([supportsSplit] 为 false 时只有一栏).
     */
    fun setup(policy: MultiColumnPolicy, store: MultiColumnStore, supportsSplit: Boolean, host: Host) {
        this.policy = policy
        this.store = store
        this.supportsSplit = supportsSplit
        this.host = host
        if (width > 0) post(syncRunnable)
    }

    /** The panes laid out now (the visible children), in index order. zh-CN: 当前排列的栏 (可见的子视图), 按序号排列. */
    val panes: List<View> get() = (0 until childCount).map(::getChildAt).filter { it.isVisible }

    /** All panes, the ones a preview hides included. zh-CN: 所有栏, 包括预览中隐藏的. */
    val allPanes: List<View> get() = (0 until childCount).map(::getChildAt)

    /** The active pane. zh-CN: 活动栏. */
    val activePane: View? get() = getChildAt(activeIndex)

    /** The index of [view] among the panes, or -1. zh-CN: [view] 在各栏中的序号, 不是栏时为 -1. */
    fun paneIndexOf(view: View): Int = indexOfChild(view)

    /**
     * Makes pane [index] the active one.
     *
     * zh-CN: 把第 [index] 栏设为活动栏.
     */
    fun setActive(index: Int) {
        if (index !in 0 until childCount || index == activeIndex) return
        activeIndex = index
        host?.onActivePaneChanged(index)
    }

    /**
     * Whether the container is laid out as landscape (T6): wider than high, the decision made before while the soft
     * keyboard shows.
     *
     * zh-CN: 容器当前是否按横屏排列 (T6): 宽大于高; 软键盘可见时沿用之前的判定.
     */
    fun landscape(): Boolean {
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        val imeVisible = ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        return ColumnPolicy.isLandscape(w, h, imeVisible, lastLandscape).also { if (w > 0 && h > 0) lastLandscape = it }
    }

    /** The stored settings with the value of a preview in place. zh-CN: 已存储的设置, 预览值代替其中对应的一项. */
    fun settings(landscape: Boolean = landscape()): MultiColumnPolicy.Settings {
        val stored = store.settings()
        return preview?.let { (group, value) -> stored.with(group, landscape, value) } ?: stored
    }

    /** The width of the container in dp. zh-CN: 容器的宽度 (dp). */
    val widthDp: Float get() = (width - paddingLeft - paddingRight).coerceAtLeast(0) / resources.displayMetrics.density

    /**
     * The layout of the panes at the current width for [settings] (the stored ones, a preview in place).
     *
     * zh-CN: 当前宽度下按 [settings] (已存储的设置, 预览值代替其中一项) 得出的栏排列.
     */
    fun computeLayout(landscape: Boolean = landscape(), settings: MultiColumnPolicy.Settings = settings(landscape)): MultiColumnPolicy.Layout =
        policy.layout(widthDp, landscape, settings, supportsSplit, displayLimits(settings), dividerWidthDp)

    /**
     * The most panes the current width allows (the display and the narrowest pane, 180dp, included).
     *
     * zh-CN: 当前宽度最多容得下的栏数 (计入显示屏上限与最窄栏宽 180dp).
     */
    fun maxPanes(): Int {
        val landscape = landscape()
        val settings = store.settings().copy(mode = MultiColumnMode.SPLIT).with(MultiColumnGroup.PANES, landscape, ColumnPolicy.STORED_MAX)
        return policy.layout(widthDp, landscape, settings, supportsSplit = true, displayLimits(settings), dividerWidthDp).panes
    }

    /**
     * Layouts of both orientations for summaries: the current one as laid out, the other estimated from the display.
     *
     * zh-CN: 供副标题使用的两个方向的排列: 当前方向为实际排列, 另一方向按显示屏估算.
     */
    fun counts(): MultiColumnPolicy.Counts {
        val display = displaySizeDp()
        return policy.counts(store.settings(), supportsSplit, landscape(), widthDp, display.first, display.second, dividerWidthDp)
    }

    /**
     * Lays the panes out with [setting] for [group] in place of the stored value, or with the stored settings again when
     * [setting] is null. Panes beyond a smaller preview are only hidden; [reload] removes them once the value is stored.
     *
     * zh-CN: 用 [setting] 代替 [group] 已存储的值排列各栏; [setting] 为 null 时恢复使用已存储的设置. 预览值较小时多出的栏只隐藏,
     * 写入之后由 [reload] 移除.
     */
    fun preview(group: MultiColumnGroup, setting: Int?) {
        preview = setting?.let { group to it }
        sync(removeExtras = false)
    }

    /**
     * Reads the settings again and lays the panes out (the settings changed, the size changed): adds the panes missing
     * and removes the ones beyond the layout.
     *
     * zh-CN: 重新读取设置并排列各栏 (设置或尺寸变化时): 补上缺少的栏, 移除超出排列的栏.
     */
    fun reload() {
        removeCallbacks(syncRunnable)
        sync(removeExtras = preview == null)
    }

    private fun sync(removeExtras: Boolean) {
        val host = host ?: return
        if (width <= 0 || childCount == 0) return
        val layout = computeLayout()
        val wanted = layout.panes.coerceAtLeast(1)
        val initial = !laidOut
        laidOut = true
        while (childCount < wanted) {
            val index = childCount
            val pane = host.createPane(index, initial)
            // The views inside every pane have the ids of pane 0; a created pane keeps its state through the host
            // instead of the saved state of the window. zh-CN: 每一栏内部视图的 id 与第 0 栏相同; 新建的栏由宿主保存状态,
            // 不参与窗口的状态保存.
            pane.isSaveFromParentEnabled = false
            addView(pane, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        for (index in childCount - 1 downTo 1) {
            val view = getChildAt(index)
            when {
                index < wanted -> view.isVisible = true
                removeExtras -> {
                    host.onPaneRemoved(index, view)
                    removeViewAt(index)
                }
                else -> view.isVisible = false
            }
        }
        if (activeIndex >= wanted) {
            activeIndex = wanted - 1
            host.onActivePaneChanged(activeIndex)
        }
        this.layout = layout
        host.onLayoutChanged(layout)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) {
            // Children are added and removed after this layout pass. zh-CN: 在本次布局之后增删子视图.
            removeCallbacks(syncRunnable)
            post(syncRunnable)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            paneAt(ev.x.toInt(), ev.y.toInt())?.let(::setActive)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun paneAt(x: Int, y: Int): Int? = (0 until childCount).firstOrNull { index ->
        val child = getChildAt(index)
        child.isVisible && x >= child.left && x < child.right && y >= child.top && y < child.bottom
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(syncRunnable)
        super.onDetachedFromWindow()
    }

    private fun displayLimits(settings: MultiColumnPolicy.Settings): MultiColumnPolicy.Limits {
        val display = displaySizeDp()
        return policy.limits(display.first, display.second, settings, dividerWidthDp)
    }

    private fun displaySizeDp(): Pair<Float, Float> {
        val metrics = resources.displayMetrics
        val size = Point(metrics.widthPixels, metrics.heightPixels).also { size ->
            @Suppress("DEPRECATION")
            display?.getRealSize(size)
        }
        return size.x / metrics.density to size.y / metrics.density
    }
}
