package org.autojs.autojs.ui.widget

import android.view.View
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The pinch and the floating bar of a page list that follows the multi-column settings (docs/multi-column/ROADMAP.md
 * P3.2, T8 / T9): a two-finger pinch on the list ([ColumnPinchGesture]) changes the number of the current mode's scale
 * group step by step, the list laid out with each step at once and anchored at the item under the fingers, and stores it
 * for the current orientation when the fingers lift; the pinch shows the floating bar ([MultiColumnBar]), which follows
 * the steps and stays a few seconds for the slider, the mode and the dialog. Whether spreading the fingers takes the
 * number down or up is the setting [MultiColumnStore.pinchDirection] (P11.1); the slider keeps its direction.
 *
 * The bar sits above the navigation bar and above [Page.obstacles] (a Fab, a selection toolbar) that reach into its
 * width at the bottom of the list area, as they are when it shows or follows a pinch.
 *
 * zh-CN: 跟随多栏显示设置的页面列表的双指缩放与浮动条 (docs/multi-column/ROADMAP.md P3.2, T8 / T9): 在列表上双指缩放 ([ColumnPinchGesture])
 * 逐档改变当前模式缩放组的数字, 每一档立即排列列表并以两指下的条目为锚点, 手指抬起时写入当前方向的设置; 缩放会显示浮动条
 * ([MultiColumnBar]), 它跟随各档变化, 并停留几秒供使用滑块, 模式与对话框. 张开是减少还是增加数字由设置
 * [MultiColumnStore.pinchDirection] 决定 (P11.1); 滑块的方向不变.
 *
 * 浮动条位于导航栏之上, 也位于在列表区域底部伸入其宽度范围的 [Page.obstacles] (Fab, 多选工具栏) 之上, 以显示或跟随缩放时的位置为准.
 *
 * A page with several lists (the panes of the split modes, docs/multi-column/ROADMAP.md P5.1) creates it without a list
 * and [attach]es each of them: one bar for the page, the pinch on any list, anchored in the list under the fingers.
 *
 * zh-CN: 有多个列表的页面 (分栏模式的各栏, docs/multi-column/ROADMAP.md P5.1) 不带列表创建它, 再逐个 [attach] 列表: 整页一个浮动条,
 * 在任一列表上都可缩放, 锚点在两指下的那个列表里.
 */
internal class MultiColumnPinch(
    private val container: FrameLayout,
    private val store: MultiColumnStore,
    supportsSplit: Boolean,
    private val page: Page,
) {

    constructor(
        recyclerView: RecyclerView,
        container: FrameLayout,
        store: MultiColumnStore,
        supportsSplit: Boolean,
        page: Page,
    ) : this(container, store, supportsSplit, page) {
        attach(recyclerView)
    }

    interface Page {

        /**
         * Whether a pinch may start now (not while the list is empty or refreshing).
         *
         * zh-CN: 现在是否可以开始缩放 (列表为空或正在刷新时不可以).
         */
        fun canPinch(): Boolean

        /** Whether the list is laid out as landscape now. zh-CN: 列表当前是否按横屏排列. */
        fun landscape(): Boolean

        /** The number of [group] laid out now. zh-CN: 列表当前排列的 [group] 的数字. */
        fun current(group: MultiColumnGroup): Int

        /** The most [group] allows at the current width. zh-CN: 当前宽度下 [group] 最多允许的数字. */
        fun limit(group: MultiColumnGroup): Int

        /**
         * Lays the list out with [setting] for [group] in place of the stored setting, or with the stored one again when
         * [setting] is null.
         *
         * zh-CN: 用 [setting] 代替 [group] 已存储的设置排列列表; [setting] 为 null 时恢复使用已存储的设置.
         */
        fun preview(group: MultiColumnGroup, setting: Int?)

        /**
         * A setting was stored (a pinch, the bar): lay the list out again and update what shows the settings.
         *
         * zh-CN: 写入了设置 (缩放, 浮动条): 重新排列列表并更新显示这些设置的地方.
         */
        fun onChanged()

        /** Opens the "Multi-column" dialog. zh-CN: 打开 "多栏显示" 对话框. */
        fun openDialog()

        /**
         * Views at the bottom of the list area that the bar keeps above while they show (a Fab, a selection toolbar).
         *
         * zh-CN: 位于列表区域底部, 显示期间浮动条要避让到其上方的视图 (Fab, 多选工具栏).
         */
        fun obstacles(): List<View?> = emptyList()
    }

    private val host = object : MultiColumnBar.Host {
        override fun landscape() = page.landscape()
        override fun current(group: MultiColumnGroup) = page.current(group)
        override fun limit(group: MultiColumnGroup) = page.limit(group)
        override fun preview(group: MultiColumnGroup, setting: Int?) = page.preview(group, setting)
        override fun onChanged() = page.onChanged()
        override fun openDialog() = page.openDialog()
        override fun bottomOffset() = bottomOffsetOf(container, page.obstacles())
    }

    /** The floating bar; tests read it. zh-CN: 浮动条; 供测试读取. */
    val bar = MultiColumnBar(container, store, supportsSplit, host)

    private inner class Callback(private val recyclerView: RecyclerView) : ColumnPinchGesture.Callback {

        override fun canPinch() = page.canPinch()

        override fun onPinchStart(): ColumnPinchStepper {
            bar.onPinchStart()
            val group = bar.group
            // Read at the start of each pinch, so a change of the setting takes effect at the next one (P11.1).
            // zh-CN: 每次缩放开始时读取, 因此修改设置后下一次缩放即生效 (P11.1).
            return ColumnPinchStepper(start = page.current(group), max = page.limit(group), direction = store.pinchDirection())
        }

        override fun onPinchStep(stepper: ColumnPinchStepper, focusX: Float, focusY: Float) {
            ColumnPinchGesture.keepAnchor(recyclerView, focusX, focusY) { page.preview(bar.group, stepper.value) }
            bar.onPinch(stepper.value)
        }

        override fun onPinchEnd(stepper: ColumnPinchStepper) {
            val group = bar.group
            // Back at its start, the gesture stores nothing (T22). zh-CN: 回到出发值时不写入 (T22).
            if (stepper.changed) store.write(group, page.landscape(), stepper.value)
            page.preview(group, null)
            if (stepper.changed) page.onChanged()
            bar.onPinchEnd()
        }
    }

    private val gestures = LinkedHashMap<RecyclerView, ColumnPinchGesture>()

    /** The pinch of the first list; tests read it. zh-CN: 第一个列表的缩放手势; 供测试读取. */
    val gesture: ColumnPinchGesture? get() = gestures.values.firstOrNull()

    /** The lists the pinch is attached to. zh-CN: 已接入缩放的列表. */
    val lists: Set<RecyclerView> get() = gestures.keys

    /**
     * Lets [recyclerView] change the columns with a pinch too (another pane of the page).
     *
     * zh-CN: 让 [recyclerView] 也能双指缩放改变列数 (页面的另一栏).
     */
    fun attach(recyclerView: RecyclerView) {
        if (recyclerView in gestures) return
        gestures[recyclerView] = ColumnPinchGesture(Callback(recyclerView)).also { it.attach(recyclerView) }
    }

    /**
     * Stops the pinch on [recyclerView] (its pane left the page), the bar staying for the other lists.
     *
     * zh-CN: 停止 [recyclerView] 上的缩放 (其所在的栏离开页面), 浮动条仍为其他列表保留.
     */
    fun detach(recyclerView: RecyclerView) {
        gestures.remove(recyclerView)?.detach()
    }

    /**
     * Reads the settings into the bar again while it shows (they changed elsewhere, for example in the dialog).
     *
     * zh-CN: 浮动条显示期间重新读取设置 (设置在别处被修改, 例如对话框).
     */
    fun refresh() {
        if (bar.isShown) bar.refresh()
    }

    /**
     * Moves the bar above the obstacles as they are after the next layout (a selection toolbar showed or hid).
     *
     * zh-CN: 按下一次布局后的位置把浮动条移到障碍视图之上 (多选工具栏出现或隐藏时).
     */
    fun updatePosition() {
        if (bar.isShown) container.post { bar.updatePosition() }
    }

    /**
     * Hides the bar (the page leaves the screen).
     *
     * zh-CN: 隐藏浮动条 (页面离开屏幕时).
     */
    fun hide() = bar.hide()

    /** Detaches the pinch and removes the bar (the view is destroyed). zh-CN: 解除缩放手势并移除浮动条 (视图被销毁时). */
    fun detach() {
        gestures.values.forEach { it.detach() }
        gestures.clear()
        bar.detach()
    }

    companion object {

        /**
         * The distance of the bar from the bottom of [container]: the part of the navigation bar over the container, or a
         * visible view of [obstacles] whose top reaches higher within the width of the bar (centred, at most
         * MultiColumnBarLayout.MAX_WIDTH_DP wide). An obstacle counts where it rests, without its translation: a Fab moved
         * off by scrolling comes back there, a toolbar sliding in ends there.
         *
         * zh-CN: 浮动条与 [container] 底部的距离: 导航栏覆盖在容器上的部分, 或 [obstacles] 中在浮动条宽度范围内 (居中, 至多
         * MultiColumnBarLayout.MAX_WIDTH_DP 宽) 顶边更高的可见视图. 障碍视图按其静止位置计算, 不计平移: 因滚动移出的 Fab 会回到那里,
         * 滑入中的工具栏最终停在那里.
         */
        fun bottomOffsetOf(container: View, obstacles: List<View?>): Int {
            val location = IntArray(2)
            container.getLocationInWindow(location)
            val containerBottom = location[1] + container.height
            val navigationBar = ViewCompat.getRootWindowInsets(container)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
            var offset = max(0, containerBottom - (container.rootView.height - navigationBar))
            val density = container.resources.displayMetrics.density
            val barWidth = min(container.width, (MultiColumnBarLayout.MAX_WIDTH_DP * density).roundToInt())
            val barLeft = location[0] + (container.width - barWidth) / 2
            val barRight = barLeft + barWidth
            obstacles.filterNotNull().filter { it.isShown && it.width > 0 && it.height > 0 }.forEach { view ->
                view.getLocationInWindow(location)
                val left = location[0] - view.translationX.roundToInt()
                val right = left + view.width
                if (right <= barLeft || left >= barRight) return@forEach
                offset = max(offset, containerBottom - (location[1] - view.translationY.roundToInt()))
            }
            return offset.coerceIn(0, container.height / 2)
        }
    }
}
