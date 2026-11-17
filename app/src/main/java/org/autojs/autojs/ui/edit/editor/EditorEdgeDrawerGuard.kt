package org.autojs.autojs.ui.edit.editor

import kotlin.math.abs

/**
 * Keeps the drawer of the editor from taking a finger that rests at the left edge of the code (3-Probe Debugger P8.6, Q198 A).
 *
 * A touch within the edge zone of a closed drawer makes the drawer peek after 160 ms and cancel the touch of the editor,
 * and that zone covers the line numbers (the gutter of the native editor is about 20 dp wide), so a long press on a line
 * number never reached the editor. While the finger rests there, the editor keeps the touch and the drawer does not peek;
 * once the finger moves to the right by half the touch slop (more than it moves vertically), the gesture goes back to the
 * drawer, which still opens with a swipe from the edge.
 *
 * zh-CN: 让编辑器的抽屉不再抢走停在代码左缘的手指 (3-Probe Debugger P8.6, Q198 A).
 * 抽屉关闭时, 落在其边缘区的触摸会让抽屉在 160 ms 后探出并取消编辑器的触摸, 而这个区域盖住了行号 (原生编辑器的行号栏约 20 dp 宽),
 * 所以长按行号到不了编辑器. 手指停在那里时, 触摸留给编辑器, 抽屉不探出; 手指向右移动超过触摸阈值的一半 (且大于纵向移动) 后, 手势交还给抽屉,
 * 从边缘滑动仍能打开抽屉.
 */
class EditorEdgeDrawerGuard(private val touchSlop: Float) {

    /** Whether the current touch is kept from the drawer. zh-CN: 当前触摸是否不交给抽屉. */
    var isGuarding = false
        private set

    private var downX = 0f
    private var downY = 0f

    /**
     * The touch went down at ([x], [y]); [nearEditorEdge] tells whether that is on the code within the guarded width of its
     * left edge while the drawer is closed and unlocked. Returns true when the drawer must give up this touch.
     * zh-CN: 触摸在 ([x], [y]) 按下; [nearEditorEdge] 表示该点是否在代码左缘的守护宽度内且抽屉关闭未锁定. 返回 true 表示抽屉要放弃这次触摸.
     */
    fun onDown(x: Float, y: Float, nearEditorEdge: Boolean): Boolean {
        downX = x
        downY = y
        isGuarding = nearEditorEdge
        return isGuarding
    }

    /**
     * The finger moved to ([x], [y]). Returns true once, when the gesture goes back to the drawer: half the touch slop to
     * the right, so that the drawer sees the move that crosses the full slop before the scrolling code does.
     * zh-CN: 手指移到 ([x], [y]). 手势交还给抽屉时返回 true (仅一次): 向右超过触摸阈值的一半, 使抽屉先于滚动的代码看到越过完整阈值的那次移动.
     */
    fun onMove(x: Float, y: Float): Boolean {
        if (!isGuarding) return false
        val dx = x - downX
        val dy = y - downY
        if (dx > touchSlop / 2f && dx > abs(dy)) {
            isGuarding = false
            return true
        }
        return false
    }

    /** The touch ended or was canceled. zh-CN: 触摸结束或被取消. */
    fun onEnd() {
        isGuarding = false
    }

    companion object {

        /**
         * The guarded width from the left edge of the code: wider than the edge zone of the drawer (20 dp, or the left
         * system gesture inset when larger) and than the line numbers of either editor.
         * zh-CN: 从代码左缘算起的守护宽度: 大于抽屉的边缘区 (20 dp, 系统手势区更宽时取其宽度) 与两种编辑器的行号栏.
         */
        const val GUARD_WIDTH_DP = 48f
    }
}
