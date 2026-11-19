package org.autojs.autojs.ui.edit.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The three heights of the debug panel and where a drag settles (3-Probe Debugger ROADMAP P8.1).
 * zh-CN: 调试面板的三档高度与拖拽后的吸附位置 (3-Probe Debugger ROADMAP P8.1).
 */
class DebugPanelHeightsTest {

    private val room = 1000
    private val summary = 120
    private val fling = 1000f

    @Test
    fun levelsFollowTheRoom() {
        assertEquals(120, DebugPanelHeights.heightOf(DebugPanelLevel.SUMMARY, room, summary))
        assertEquals(450, DebugPanelHeights.heightOf(DebugPanelLevel.HALF, room, summary))
        assertEquals(750, DebugPanelHeights.heightOf(DebugPanelLevel.LARGE, room, summary))
        // Rotation or split screen: the same levels in a smaller room. zh-CN: 旋转或分屏: 较小空间中的同样档位.
        assertEquals(180, DebugPanelHeights.heightOf(DebugPanelLevel.HALF, 400, summary))
        assertEquals(300, DebugPanelHeights.heightOf(DebugPanelLevel.LARGE, 400, summary))
    }

    @Test
    fun levelsNeverGoBelowTheSummaryRowNorAboveTheRoom() {
        // A room barely larger than the summary row (a small split window). zh-CN: 可用空间仅略大于摘要行 (很小的分屏窗口).
        assertEquals(120, DebugPanelHeights.heightOf(DebugPanelLevel.HALF, 150, summary))
        assertEquals(120, DebugPanelHeights.heightOf(DebugPanelLevel.LARGE, 150, summary))
        // No room yet (before layout). zh-CN: 尚无空间 (布局之前).
        assertEquals(120, DebugPanelHeights.heightOf(DebugPanelLevel.LARGE, 0, summary))
        assertEquals(0, DebugPanelHeights.heightOf(DebugPanelLevel.SUMMARY, 0, -5))
    }

    @Test
    fun dragIsClampedBetweenSummaryAndRoom() {
        assertEquals(120, DebugPanelHeights.clamp(10, room, summary))
        assertEquals(1000, DebugPanelHeights.clamp(5000, room, summary))
        assertEquals(640, DebugPanelHeights.clamp(640, room, summary))
    }

    @Test
    fun slowDragSettlesOnTheNearestLevel() {
        assertEquals(DebugPanelLevel.SUMMARY, DebugPanelHeights.settle(250, 0f, fling, room, summary))
        assertEquals(DebugPanelLevel.HALF, DebugPanelHeights.settle(300, 0f, fling, room, summary))
        assertEquals(DebugPanelLevel.HALF, DebugPanelHeights.settle(590, 500f, fling, room, summary))
        assertEquals(DebugPanelLevel.LARGE, DebugPanelHeights.settle(610, -500f, fling, room, summary))
        assertEquals(DebugPanelLevel.LARGE, DebugPanelHeights.settle(1000, 0f, fling, room, summary))
    }

    @Test
    fun flingGoesOneLevelFurtherInItsDirection() {
        // Upwards (the panel grows) from just above the summary row: the half level, not the nearest one.
        // zh-CN: 从略高于摘要行处向上快速滑动 (面板变高): 到半屏档, 而不是最近的档位.
        assertEquals(DebugPanelLevel.HALF, DebugPanelHeights.settle(130, 3000f, fling, room, summary))
        assertEquals(DebugPanelLevel.LARGE, DebugPanelHeights.settle(460, 3000f, fling, room, summary))
        assertEquals(DebugPanelLevel.LARGE, DebugPanelHeights.settle(900, 3000f, fling, room, summary))
        // Downwards. zh-CN: 向下.
        assertEquals(DebugPanelLevel.HALF, DebugPanelHeights.settle(740, -3000f, fling, room, summary))
        assertEquals(DebugPanelLevel.SUMMARY, DebugPanelHeights.settle(440, -3000f, fling, room, summary))
        assertEquals(DebugPanelLevel.SUMMARY, DebugPanelHeights.settle(120, -3000f, fling, room, summary))
    }

    @Test
    fun levelKeys() {
        DebugPanelLevel.entries.forEach { assertEquals(it, DebugPanelLevel.ofKey(it.key)) }
        assertNull(DebugPanelLevel.ofKey("full"))
        assertNull(DebugPanelLevel.ofKey(null))
    }

}
