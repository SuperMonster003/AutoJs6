package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import de.hdodenhof.circleimageview.CircleImageView

/**
 * CircleImageView 3.1.0 hit-tests every event, including CANCEL. A parent starting a scroll
 * outside the circle therefore leaves View's pending long press alive. Always cancel inside
 * the circle, and cancel a drag even when it has not yet left the icon or reached a parent.
 * zh-CN: 圆形控件会过滤圆外的取消事件, 导致滚动后长按仍触发. 将取消事件送至圆心,
 * 并在移动超过系统阈值时取消点击和长按, 不阻止父级列表或标签页接管滑动.
 */
class PluginIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : CircleImageView(context, attrs, defStyleAttr) {

    var ignoreLongPress: Boolean = false

    /**
     * Called with each new image, also one a request loads later; a row shows it again as its small title icon (T112).
     * zh-CN: 每次设置新图片时调用, 包括稍后由请求加载的图片; 行将其再显示为标题前的小图标 (T112).
     */
    var onImageChanged: ((Drawable?) -> Unit)? = null

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        onImageChanged?.invoke(drawable)
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var tracking = false
    private var cancelled = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            cancelGesture(event)
            downX = event.x
            downY = event.y
            cancelled = false
            tracking = super.onTouchEvent(event)
            return tracking
        }
        if (!tracking) return super.onTouchEvent(event)

        val dx = event.x - downX
        val dy = event.y - downY
        if (!cancelled && (
                event.actionMasked == MotionEvent.ACTION_CANCEL ||
                    event.actionMasked == MotionEvent.ACTION_POINTER_DOWN ||
                    dx * dx + dy * dy > touchSlop * touchSlop ||
                    (ignoreLongPress && event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout())
                )) {
            cancelGesture(event)
            cancelled = true
        }
        if (!cancelled && !super.onTouchEvent(event)) {
            // Even a tiny move can leave the circle when the initial press was near its edge.
            // zh-CN: 起点靠近圆周时, 未超过滑动阈值的小幅移动也可能离开圆形范围.
            cancelGesture(event)
            cancelled = true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            tracking = false
        }
        return true
    }

    private fun cancelGesture(event: MotionEvent) {
        cancelLongPress()
        val cancel = MotionEvent.obtain(event)
        try {
            cancel.action = MotionEvent.ACTION_CANCEL
            cancel.setLocation(width / 2f, height / 2f)
            super.onTouchEvent(cancel)
        } finally {
            cancel.recycle()
        }
    }
}
