package org.autojs.autojs.core.plugin.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The depth-1 frame queue of an analysis run (3-Prism Camera roadmap D27, appendix C steps 4 and 5), driven with fake
 * frames: a new frame replaces the waiting one and counts as a host drop, blocks the host holds are never offered twice,
 * and the stop drops the waiting frame without a release.
 * zh-CN: 一次分析的深度 1 帧队列 (3-Prism Camera 路线图 D27, 附录 C 第 4, 5 步), 以假帧驱动: 新帧替换等待中的帧并计为宿主丢帧, 宿主持有的块不会被
 * 再次接受, 停止时丢弃等待中的帧且不归还.
 */
class CameraFrameSlotTest {

    private data class Fake(val seq: Long, val index: Int)

    private fun slot() = CameraFrameSlot<Fake>({ it.index }, { it.seq })

    @Test
    fun aNewFrameReplacesTheWaitingOneAndCountsAsAHostDrop() {
        val slot = slot()
        val first = Fake(1, 0)
        val second = Fake(2, 1)
        assertEquals(CameraFrameSlot.Offer.Accepted<Fake>(null), slot.offer(first))
        assertEquals(CameraFrameSlot.Offer.Accepted(first), slot.offer(second))
        assertEquals(1L, slot.hostDropped)
        assertEquals(2L, slot.lastAcceptedSeq)
        assertTrue(slot.hasWaiting)
        assertSame(second, slot.take())
        assertFalse(slot.hasWaiting)
    }

    @Test
    fun theScriptHoldsAtMostOneFrameAndTheNextWaits() {
        val slot = slot()
        slot.offer(Fake(1, 0))
        val inHand = slot.take()!!
        assertEquals(CameraFrameSlot.Offer.Accepted<Fake>(null), slot.offer(Fake(2, 1)))
        // The script still holds a frame, so nothing more is handed out. zh-CN: 脚本仍持有一帧, 不再交出新帧.
        assertNull(slot.take())
        assertTrue(slot.finish(inHand))
        assertEquals(Fake(2, 1), slot.take())
        assertEquals(0L, slot.hostDropped)
    }

    @Test
    fun aFrameInABlockTheHostHoldsIsRejected() {
        val slot = slot()
        slot.offer(Fake(1, 0))
        assertTrue(slot.holds(0))
        assertFalse(slot.holds(1))
        assertTrue(slot.offer(Fake(2, 0)) is CameraFrameSlot.Offer.Rejected)
        slot.take()
        // In the script's hands the block is still held. zh-CN: 在脚本手中的块同样仍被持有.
        assertTrue(slot.holds(0))
        assertTrue(slot.offer(Fake(3, 0)) is CameraFrameSlot.Offer.Rejected)
        assertEquals(1L, slot.lastAcceptedSeq)
        assertEquals(0L, slot.hostDropped)
    }

    @Test
    fun aSeqThatDoesNotFollowIsRejected() {
        val slot = slot()
        slot.offer(Fake(5, 0))
        val replay = slot.offer(Fake(5, 1))
        val older = slot.offer(Fake(4, 2))
        assertTrue(replay is CameraFrameSlot.Offer.Rejected)
        assertTrue(older is CameraFrameSlot.Offer.Rejected)
        assertEquals(5L, slot.lastAcceptedSeq)
    }

    @Test
    fun finishOnlyReleasesTheFrameInHand() {
        val slot = slot()
        val frame = Fake(1, 0)
        slot.offer(frame)
        assertFalse(slot.finish(frame))
        val inHand = slot.take()!!
        assertFalse(slot.finish(Fake(1, 0).copy(seq = 9)))
        assertTrue(slot.finish(inHand))
        assertFalse(slot.finish(inHand))
        assertFalse(slot.holds(0))
    }

    @Test
    fun closeDropsTheWaitingFrameOnceAndRejectsLaterFrames() {
        val slot = slot()
        slot.offer(Fake(1, 0))
        val inHand = slot.take()!!
        slot.offer(Fake(2, 1))
        assertEquals(Fake(2, 1), slot.close())
        assertNull(slot.close())
        assertTrue(slot.isClosed)
        assertFalse(slot.hasWaiting)
        assertNull(slot.take())
        assertTrue(slot.offer(Fake(3, 2)) is CameraFrameSlot.Offer.Rejected)
        // After the stop the plugin has dropped its blocks, so the frame in hand is not released. zh-CN: 停止后插件已丢弃其块, 手中的帧不再归还.
        assertFalse(slot.finish(inHand))
    }
}
