package org.autojs.autojs.ui.log

import android.text.Layout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Fits the title of the multi-select bar (the action mode) of the log page, the selected count, into the room the bar
 * leaves it (a follow-up of docs/multi-column/ROADMAP.md P7.4): it was cut off with an ellipsis on a phone. The action
 * buttons show as icons for that, and a title still too wide at the size of the bar style (a 360dp wide phone in some
 * languages, for example "4096 件を選択済み") shrinks to fit, down to [MIN_SCALE] times that size; it goes back to that size
 * once the title fits. The room is worked out as ActionBarContextView measures the title: the bar width less its padding,
 * the close button with its margins and the action buttons, then the padding of the title layout and of the title. A fitted
 * size less than [SIZE_TOLERANCE_PX] from the current one is left as is, so a title a pixel too wide can stay cut off
 * ("1 件を選択済み" takes 409 px of 408 px at 60 px, fitted to 59.85 px); the size then steps down half a pixel at a time
 * until the title is not cut off. It runs before a frame is drawn, not in a layout pass, so a new size needs no second
 * layout pass within that pass and the fitted title shows from the first frame; nothing is done while the title and the
 * room stay the same and the title is not cut off.
 *
 * zh-CN: 让日志页多选栏 (action mode) 的标题, 即已选数量, 放进多选栏留给它的空间 (docs/multi-column/ROADMAP.md P7.4 的后续): 此前它在手机上
 * 被省略号截断. 为此操作按钮改为图标显示; 标题按多选栏样式的字号仍然过宽时 (部分语言在 360dp 宽的手机上, 例如 "4096 件を選択済み"),
 * 缩小字号直到放下, 最多缩到该字号的 [MIN_SCALE] 倍; 标题放得下时恢复为该字号. 空间按 ActionBarContextView 测量标题的方式计算:
 * 多选栏宽度减去内边距, 关闭按钮及其外边距与操作按钮, 再减去标题布局与标题的内边距. 算出的字号与当前字号相差不到 [SIZE_TOLERANCE_PX] 时保持不变,
 * 因此只宽出一个像素的标题可能仍被截断 (60 px 时 "1 件を選択済み" 需要 409 px, 空间是 408 px, 算出 59.85 px); 这时每次缩小半个像素,
 * 直到不再截断. 它在绘制每一帧之前运行, 而不是在布局过程中, 因此改变字号不会在布局过程中再触发一次布局, 首帧就显示调整后的标题;
 * 标题与空间都不变且标题没有被截断时不做任何事.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal class LogActionModeTitleFit {

    private var bar: ViewGroup? = null
    private var title: TextView? = null

    /** The size of the bar style, taken from the title before it is first fitted. zh-CN: 多选栏样式的字号, 在首次调整之前从标题取得. */
    private var defaultSize = 0f

    private var fittedText: String? = null
    private var fittedRoom = -1

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener { fit() }

    /**
     * Fits the title of [bar] (the action mode bar of the page) until [detach].
     * zh-CN: 调整 [bar] (页面的 action mode 栏) 的标题, 直到 [detach].
     */
    fun attach(bar: View) {
        val group = bar as? ViewGroup ?: return
        if (this.bar !== group) {
            detach()
            this.bar = group
            group.viewTreeObserver.addOnPreDrawListener(preDrawListener)
        }
        fittedText = null
        fittedRoom = -1
    }

    fun detach() {
        bar?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDrawListener)
        bar = null
    }

    /**
     * Returns false, so that the frame is laid out and drawn again, when it changed the size of the title.
     * zh-CN: 改变了标题字号时返回 false, 使这一帧重新布局并绘制.
     */
    private fun fit(): Boolean {
        val bar = bar?.takeIf { it.isShown && it.measuredWidth > 0 } ?: return true
        val title = bar.findViewById<TextView>(androidx.appcompat.R.id.action_bar_title) ?: return true
        if (this.title !== title) {
            this.title = title
            defaultSize = title.textSize
            fittedText = null
        }
        val text = title.text?.toString().orEmpty()
        val room = room(bar, title)
        if (text == fittedText && room == fittedRoom) return stepDownIfCutOff(title)
        fittedText = text
        fittedRoom = room
        val size = fittedSize(text, TextPaint(title.paint), defaultSize, room)
        if (abs(size - title.textSize) < SIZE_TOLERANCE_PX) return stepDownIfCutOff(title)
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        return false
    }

    /**
     * Steps the size of [title] down by [STEP_PX] when the title is still cut off with an ellipsis (a fitted size less than
     * [SIZE_TOLERANCE_PX] below the current one is not applied, which leaves a title up to about a pixel too wide), no lower
     * than [MIN_SCALE] times the size of the bar style. Returns false, so that the frame is laid out again before it is
     * drawn, when it changed the size.
     * zh-CN: 标题仍被省略号截断时 (比当前字号小不到 [SIZE_TOLERANCE_PX] 的调整结果不会生效, 标题因此可能宽出约一个像素), 把 [title] 的字号缩小
     * [STEP_PX], 不低于多选栏样式字号的 [MIN_SCALE] 倍. 改变了字号时返回 false, 使这一帧在绘制之前重新布局.
     */
    private fun stepDownIfCutOff(title: TextView): Boolean {
        val layout = title.layout ?: return true
        if (layout.lineCount == 0 || layout.getEllipsisCount(0) == 0) return true
        val min = defaultSize * MIN_SCALE
        if (title.textSize <= min + SIZE_TOLERANCE_PX) return true
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, (title.textSize - STEP_PX).coerceAtLeast(min))
        return false
    }

    /** The width the bar gives the text of [title]. zh-CN: 多选栏留给 [title] 文字的宽度. */
    private fun room(bar: ViewGroup, title: TextView): Int {
        val titleLayout = title.parent as? View ?: return 0
        var room = bar.measuredWidth - bar.paddingLeft - bar.paddingRight
        for (index in 0 until bar.childCount) {
            val child = bar.getChildAt(index)
            if (child === titleLayout) continue
            room -= child.measuredWidth + horizontalMargins(child)
        }
        room -= titleLayout.paddingLeft + titleLayout.paddingRight + horizontalMargins(title)
        return room - title.compoundPaddingLeft - title.compoundPaddingRight
    }

    private fun horizontalMargins(view: View) = (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.leftMargin + it.rightMargin } ?: 0

    companion object {

        /** The least scale of the title size. zh-CN: 标题字号的最小缩放比例. */
        internal const val MIN_SCALE = 0.7f

        private const val STEP_PX = 0.5f
        private const val SIZE_TOLERANCE_PX = 0.25f

        /**
         * The largest size, from [defaultSize] down to [MIN_SCALE] times it, at which [text] takes no more than [room] pixels
         * (as TextView measures a single line); [MIN_SCALE] times [defaultSize] when even that is too wide.
         * zh-CN: 从 [defaultSize] 到它的 [MIN_SCALE] 倍之间, 使 [text] 宽度不超过 [room] 像素 (按 TextView 测量单行的方式) 的最大字号;
         * 连 [MIN_SCALE] 倍都放不下时取 [MIN_SCALE] 倍.
         */
        internal fun fittedSize(text: CharSequence, paint: TextPaint, defaultSize: Float, room: Int): Float {
            if (room <= 0 || text.isEmpty() || defaultSize <= 0f) return defaultSize
            fun width(size: Float): Float {
                paint.textSize = size
                return ceil(Layout.getDesiredWidth(text, paint))
            }
            val width = width(defaultSize)
            if (width <= room) return defaultSize
            val min = defaultSize * MIN_SCALE
            var size = (defaultSize * room / width).coerceIn(min, defaultSize)
            while (size > min && width(size) > room) {
                size = (size - STEP_PX).coerceAtLeast(min)
            }
            return size
        }
    }
}
