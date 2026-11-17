package org.autojs.autojs.ui.edit.debug

import kotlin.math.abs

/**
 * The three heights of the debug panel of the editor (3-Probe Debugger ROADMAP P8.1, D6): the summary row only, half of the
 * room, and most of it.
 * zh-CN: 编辑器调试面板的三档高度 (3-Probe Debugger ROADMAP P8.1, D6): 只有摘要行, 一半空间, 大半空间.
 */
enum class DebugPanelLevel(val key: String) {
    SUMMARY("summary"),
    HALF("half"),
    LARGE("large");

    companion object {
        @JvmStatic
        fun ofKey(key: String?): DebugPanelLevel? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Heights of the panel from the room it has (the height of the column that holds the editor and the panel) and the height of
 * its summary row, and where a drag ends. Pure arithmetic, so that it can be checked on the JVM.
 * zh-CN: 由面板可用空间 (容纳编辑器与面板的那一列的高度) 与摘要行高度算出面板的各档高度, 以及拖拽结束时停在哪一档. 纯算术, 可在 JVM 上检查.
 */
object DebugPanelHeights {

    /** The share of the room at [DebugPanelLevel.HALF]. zh-CN: [DebugPanelLevel.HALF] 占可用空间的比例. */
    const val HALF_FRACTION = 0.45f

    /** The share of the room at [DebugPanelLevel.LARGE]. zh-CN: [DebugPanelLevel.LARGE] 占可用空间的比例. */
    const val LARGE_FRACTION = 0.75f

    /**
     * The height of [level]: never below the summary row, never above the room, and the higher levels never below the lower.
     * zh-CN: [level] 的高度: 不低于摘要行, 不高于可用空间, 较高档位不低于较低档位.
     */
    @JvmStatic
    fun heightOf(level: DebugPanelLevel, room: Int, summary: Int): Int {
        val floor = summary.coerceAtLeast(0)
        val ceiling = room.coerceAtLeast(floor)
        val half = (room * HALF_FRACTION).toInt().coerceIn(floor, ceiling)
        return when (level) {
            DebugPanelLevel.SUMMARY -> floor
            DebugPanelLevel.HALF -> half
            DebugPanelLevel.LARGE -> (room * LARGE_FRACTION).toInt().coerceIn(half, ceiling)
        }
    }

    /** A height a drag may give: between the summary row and the room. zh-CN: 拖拽可给出的高度: 介于摘要行与可用空间之间. */
    @JvmStatic
    fun clamp(height: Int, room: Int, summary: Int): Int = height.coerceIn(summary.coerceAtLeast(0), room.coerceAtLeast(summary.coerceAtLeast(0)))

    /**
     * The level a drag that ends at [height] settles on. A fling (the speed [velocity] in px/s, positive when the panel grows,
     * at least [flingVelocity]) goes one level further in its direction from the level below or above [height]; otherwise
     * the nearest level wins.
     * zh-CN: 结束于 [height] 的拖拽停在哪一档. 快速滑动 ([velocity] 为速度, 单位 px/s, 面板变高时为正, 不小于 [flingVelocity]) 从 [height] 下方或上方的档位
     * 沿滑动方向再进一档; 否则取最近的一档.
     */
    @JvmStatic
    fun settle(height: Int, velocity: Float, flingVelocity: Float, room: Int, summary: Int): DebugPanelLevel {
        val levels = DebugPanelLevel.entries
        val heights = levels.map { heightOf(it, room, summary) }
        if (abs(velocity) >= flingVelocity && flingVelocity > 0f) {
            return if (velocity > 0f) {
                levels.firstOrNull { heights[it.ordinal] > height } ?: DebugPanelLevel.LARGE
            } else {
                levels.lastOrNull { heights[it.ordinal] < height } ?: DebugPanelLevel.SUMMARY
            }
        }
        return levels.minBy { abs(heights[it.ordinal] - height) }
    }

}
