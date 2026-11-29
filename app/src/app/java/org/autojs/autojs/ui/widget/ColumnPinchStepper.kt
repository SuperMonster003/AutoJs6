package org.autojs.autojs.ui.widget

/**
 * The step logic of one pinch on a list that follows the multi-column settings (docs/multi-column/ROADMAP.md T8, P11.1):
 * with the default [direction], MultiColumnPinchDirection.ENLARGE_ITEMS, spreading the fingers ("zoom in") takes one step
 * down and pinching them ("zoom out") one step up; with MultiColumnPinchDirection.MORE_COLUMNS the other way round. A step
 * is taken each time the scale since the last step crosses [threshold] (or its inverse). The gesture starts from [start],
 * the count in effect (the actual count when the setting is "Auto"), and stays within [min] and [max], the limit of the
 * current orientation. At a bound the scale does not build up in the blocked direction, so turning back reacts after
 * one threshold instead of first undoing the overshoot. A gesture that ends where it started stores nothing ([changed]),
 * otherwise [value] is stored as a fixed count of the current orientation.
 *
 * zh-CN: 跟随多栏显示设置的列表上一次双指缩放的分档逻辑 (docs/multi-column/ROADMAP.md T8, P11.1): [direction] 为默认的
 * MultiColumnPinchDirection.ENLARGE_ITEMS 时, 张开 (放大) 减少一档, 捏合 (缩小) 增加一档; 为 MultiColumnPinchDirection.MORE_COLUMNS
 * 时相反. 自上一档起的缩放比例每跨过 [threshold] (或其倒数) 变一档. 手势从 [start] 出发 (当前生效的数字, 设置为 "自动" 时即实际列数),
 * 保持在 [min] 与 [max] (当前方向的上限) 之间. 到达上下限时受阻方向上的比例不再累积, 因此反向时跨过一个阈值即变档, 不必先抵消多出的
 * 比例. 手势结束时回到出发值则不写入 ([changed]), 否则把 [value] 作为当前方向的固定值写入.
 */
internal class ColumnPinchStepper(
    val start: Int,
    val max: Int,
    val min: Int = 1,
    val threshold: Float = DEFAULT_THRESHOLD,
    val direction: MultiColumnPinchDirection = MultiColumnPinchDirection.ENLARGE_ITEMS,
) {

    init {
        require(threshold > 1f) { "threshold must be above 1: $threshold" }
    }

    /** The upper bound, never below [min]. zh-CN: 上限, 不低于 [min]. */
    private val upper = max.coerceAtLeast(min)

    /** The count the gesture is at now. zh-CN: 手势当前所在的数字. */
    var value: Int = start.coerceIn(min, upper)
        private set

    /**
     * The scale of the items since the last step: above 1 takes steps down, below 1 steps up. With
     * MultiColumnPinchDirection.MORE_COLUMNS it is the inverse of the scale of the fingers.
     *
     * zh-CN: 自上一档起条目的缩放比例: 大于 1 时减少, 小于 1 时增加. MultiColumnPinchDirection.MORE_COLUMNS 下它是手指缩放比例的倒数.
     */
    private var scale = 1f

    /** Whether the gesture is at another count than where it started, so that [value] is to be stored. zh-CN: 是否已离开出发值 (需要写入 [value]). */
    val changed: Boolean get() = value != start.coerceIn(min, upper)

    /**
     * Feeds the scale factor of one move of the gesture (`ScaleGestureDetector.getScaleFactor`, above 1 when the fingers
     * spread) and returns whether [value] changed. A large factor may take several steps at once.
     *
     * zh-CN: 输入手势一次移动的缩放系数 (`ScaleGestureDetector.getScaleFactor`, 张开时大于 1), 返回 [value] 是否改变. 系数较大时可一次
     * 变多档.
     */
    fun onScale(factor: Float): Boolean {
        if (!factor.isFinite() || factor <= 0f) return false
        when (direction) {
            MultiColumnPinchDirection.ENLARGE_ITEMS -> scale *= factor
            MultiColumnPinchDirection.MORE_COLUMNS -> scale /= factor
        }
        val before = value
        while (scale >= threshold && value > min) {
            value -= 1
            scale /= threshold
        }
        while (scale <= 1f / threshold && value < upper) {
            value += 1
            scale *= threshold
        }
        // At a bound the scale does not build up in the blocked direction. zh-CN: 到达上下限时, 受阻方向上的比例不再累积.
        if (value == min && scale > 1f) scale = 1f
        if (value == upper && scale < 1f) scale = 1f
        return value != before
    }

    companion object {

        /**
         * The scale that takes one step: the distance between the fingers grows or shrinks by a quarter.
         *
         * zh-CN: 变一档所需的缩放比例: 两指间距增大或缩小四分之一.
         */
        const val DEFAULT_THRESHOLD = 1.25f

    }

}
