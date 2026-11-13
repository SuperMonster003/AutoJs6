package org.autojs.autojs.core.image.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests of the frame slot of docs/screen-capture/ROADMAP.md P7 (D6, T17 - T20, 6.5 Q16 (a) / Q17) on a fake pipeline with a fake
 * clock: which frame a capture answers (a queued frame, a frame within the grace, the cached frame, a new frame without a cache), when
 * the cache is voided, the probe of an old frame and the end of the session after captures without frames (Q13), and the bounded
 * retries of P7.4.
 * zh-CN: docs/screen-capture/ROADMAP.md P7 帧槽 (D6, T17 - T20, 6.5 节 Q16 (a) / Q17) 在假管线与假时钟上的 JVM 测试: 一次截图返回哪一帧 (已排队的帧, 宽限内的帧,
 * 缓存帧, 无缓存时的新帧), 缓存何时作废, 旧帧的探活, 连续无帧后结束会话 (Q13), 以及 P7.4 的有界重试.
 */
class ScreenCaptureFramesTest {

    private class Frame(val name: String, val composedAt: Long, val width: Int = 1080) {
        var closed = false
        override fun toString() = name
    }

    /**
     * A display that composes the frames of [arrivals] at their times; a refresh of a live display composes the current content
     * [refreshDelay] ms later. A new frame replaces the queued one without another callback, as the BufferQueue of an ImageReader does.
     * zh-CN: 在 [arrivals] 给定时刻合成帧的显示; 正常的显示刷新后在 [refreshDelay] 毫秒后合成当前内容. 新帧替换已排队的帧而不再回调, 与 ImageReader 的 BufferQueue 一致.
     */
    private class FakePipeline : ScreenCaptureFrames.Pipeline<Frame> {
        var now = 10_000L
        var callbacks = 0L
        var signal = false
        var queued: Frame? = null
        val arrivals = ArrayList<Frame>()
        var width = 1080
        var signature = 1
        var displayOn = true
        var liveDisplay = true
        var refreshDelay = 20L
        var refreshes = 0
        var released = false
        var stoppedForNoFrames = false
        var onAwait: (() -> Unit)? = null
        private var counter = 0

        fun frameAt(time: Long, frameWidth: Int = width) = Frame("f${++counter}", time, frameWidth)

        fun schedule(delay: Long, frameWidth: Int = width) = frameAt(now + delay, frameWidth).also { arrivals += it }

        fun queue(frame: Frame) {
            queued?.closed = true
            queued = frame
            callbacks++
            signal = true
        }

        private fun deliverUntil(time: Long): Boolean {
            val due = arrivals.filter { it.composedAt <= time }.sortedBy { it.composedAt }
            if (due.isEmpty()) return false
            arrivals.removeAll(due.toSet())
            // The first one calls back; later ones replace the queued buffer silently.
            // zh-CN: 第一帧触发回调; 之后的帧静默替换排队缓冲区.
            val hadQueued = queued != null
            due.forEachIndexed { i, frame ->
                queued?.closed = true
                queued = frame
                if (i == 0 && !hadQueued) callbacks++
            }
            now = maxOf(now, due.last().composedAt)
            signal = true
            return true
        }

        override fun now() = now
        override fun imageCallbacks() = callbacks
        override fun clearFrameSignal() {
            signal = false
        }

        override fun awaitFrameSignal(untilMillis: Long): Boolean {
            onAwait?.invoke()
            if (released) return false
            if (signal) return true
            val nextArrival = arrivals.minOfOrNull { it.composedAt }
            if (nextArrival != null && nextArrival <= untilMillis) return deliverUntil(nextArrival)
            now = maxOf(now, untilMillis)
            return false
        }

        override fun acquireLatest(): Frame? {
            deliverUntil(now)
            return queued.also { queued = null }
        }
        override fun fits(frame: Frame) = frame.width == width
        override fun composedAt(frame: Frame) = frame.composedAt
        override fun close(frame: Frame) {
            frame.closed = true
        }

        override fun refresh() {
            refreshes++
            // A new reader: the queued images of the old one are closed with it.
            // zh-CN: 新的 ImageReader: 旧 ImageReader 的排队图像随之关闭.
            queued?.closed = true
            queued = null
            arrivals.clear()
            if (liveDisplay) schedule(refreshDelay)
        }

        override fun displaySignature() = signature
        override fun isDisplayOn() = displayOn
        override fun refreshRate() = 60f
        override fun isReleased() = released
        override fun stopForNoFrames() {
            stoppedForNoFrames = true
            released = true
        }
    }

    private val pipeline = FakePipeline()
    private val frames = ScreenCaptureFrames(pipeline)

    /** Puts [frame] into the slot through a capture that takes it from the queue. zh-CN: 经一次从队列取帧的截图把 [frame] 放进帧槽. */
    private fun cache(frame: Frame = pipeline.frameAt(pipeline.now)): Frame {
        pipeline.queue(frame)
        assertSame(frame, frames.capture())
        frames.afterRead(true)
        return frame
    }

    @Test
    fun aQueuedFrameIsAnsweredAtOnceAndNeverTheCache() {
        val cached = cache()
        pipeline.now += 500
        val queued = pipeline.frameAt(pipeline.now - 5)
        pipeline.queue(queued)
        val start = pipeline.now
        assertSame(queued, frames.capture())
        frames.afterRead(true)
        assertEquals("no wait", start, pipeline.now)
        assertTrue("the replaced frame is closed", cached.closed)
        assertFalse(queued.closed)
        assertEquals(0, pipeline.refreshes)
    }

    @Test
    fun aFrameWithinTheGraceIsAnsweredInsteadOfTheCache() {
        val cached = cache()
        pipeline.now += 300
        val fresh = pipeline.schedule(10)
        val start = pipeline.now
        assertSame(fresh, frames.capture())
        frames.afterRead(true)
        assertEquals(10, pipeline.now - start)
        assertTrue(cached.closed)
        assertEquals(2L, frames.sequence)
    }

    @Test
    fun withoutAFrameWithinTheGraceTheCachedFrameIsAnswered() {
        val cached = cache()
        pipeline.now += 300
        pipeline.schedule(200)
        val start = pipeline.now
        assertSame(cached, frames.capture())
        frames.afterRead(true)
        assertEquals("the grace of 60 Hz", ScreenCaptureFrames.graceMillis(60f), pipeline.now - start)
        assertFalse("the slot keeps its frame", cached.closed)
        assertEquals(0, pipeline.refreshes)
        assertEquals(1L, frames.sequence)
        assertTrue(frames.hasFrame)
    }

    @Test
    fun withoutACacheACaptureWaitsForANewFrame() {
        val fresh = pipeline.schedule(100)
        val start = pipeline.now
        assertSame(fresh, frames.capture())
        frames.afterRead(true)
        assertEquals(100, pipeline.now - start)
        assertEquals("no early healing before 250 ms", 0, pipeline.refreshes)
    }

    @Test
    fun withoutACacheAStillScreenHealsEarly() {
        val start = pipeline.now
        val frame = frames.capture()
        frames.afterRead(true)
        assertEquals(1, pipeline.refreshes)
        assertEquals(ScreenCaptureFrames.HEAL_AT_MS + pipeline.refreshDelay, pipeline.now - start)
        assertEquals(frame!!.composedAt, pipeline.now)
    }

    @Test
    fun aTurnOrAPowerChangeVoidsTheCache() {
        val cached = cache()
        pipeline.now += 300
        pipeline.signature = 2
        val start = pipeline.now
        val fresh = frames.capture()
        frames.afterRead(true)
        assertTrue("the cached frame is voided", cached.closed)
        assertNotSame(cached, fresh)
        assertEquals(1, pipeline.refreshes)
        assertEquals(pipeline.refreshDelay, pipeline.now - start)
        // The new frame belongs to the new signature: the next capture of a still screen answers it from the cache.
        // zh-CN: 新帧属于新的签名: 静止画面的下一次截图从缓存返回它.
        pipeline.now += 100
        assertSame(fresh, frames.capture())
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun aFrameOfTheSizeBeforeATurnHealsAndIsNeverAnswered() {
        val stale = pipeline.frameAt(pipeline.now, frameWidth = 2400)
        pipeline.queue(stale)
        val frame = frames.capture()
        frames.afterRead(true)
        assertTrue(stale.closed)
        assertNotSame(stale, frame)
        assertEquals(1080, frame!!.width)
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun aRefusedFrameVoidsTheSlotWithoutRefreshing() {
        val frame = pipeline.frameAt(pipeline.now)
        pipeline.queue(frame)
        assertSame(frame, frames.capture())
        frames.afterRead(false)
        assertTrue(frame.closed)
        assertFalse(frames.hasFrame)
        assertEquals(0, pipeline.refreshes)
    }

    @Test
    fun anOldFrameIsAnsweredOnceThenTheLiveDisplayIsProbedAndTheSessionGoesOn() {
        val cached = cache()
        pipeline.now += ScreenCaptureFrames.PROBE_AFTER_MS
        assertSame("the old frame is still answered", cached, frames.capture())
        assertEquals("no refresh before the frame is read", 0, pipeline.refreshes)
        frames.afterRead(true)
        assertTrue("probed: the cache is voided", cached.closed)
        assertEquals(1, pipeline.refreshes)
        // The live display composed the current content: the next capture takes it from the queue.
        // zh-CN: 正常的显示已合成当前内容: 下一次截图从队列取得它.
        pipeline.now += 100
        val start = pipeline.now
        val fresh = frames.capture()
        frames.afterRead(true)
        assertNotSame(cached, fresh)
        assertEquals(start, pipeline.now)
        assertFalse(pipeline.stoppedForNoFrames)
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun anOldQueuedFrameIsAnsweredAndProbedAfterItsRead() {
        cache()
        val old = pipeline.frameAt(pipeline.now)
        pipeline.queue(old)
        pipeline.now += 1500
        assertSame(old, frames.capture())
        frames.afterRead(true)
        assertTrue(old.closed)
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun aDisplayWithoutContentEndsTheSessionAfterTwoCapturesWithoutFrames() {
        val cached = cache()
        val died = pipeline.now
        pipeline.liveDisplay = false
        pipeline.now += ScreenCaptureFrames.PROBE_AFTER_MS
        assertSame(cached, frames.capture())
        frames.afterRead(true)
        assertNull(frames.capture())
        assertFalse("one capture without frames is not enough (Q13)", pipeline.stoppedForNoFrames)
        assertNull(frames.capture())
        assertTrue(pipeline.stoppedForNoFrames)
        val ended = pipeline.now - died
        assertTrue("ended after $ended ms", ended in 3_000..3_600)
        assertNull(frames.capture())
    }

    @Test
    fun capturesWithoutFramesWhileTheDisplayIsOffNeverEndTheSession() {
        pipeline.liveDisplay = false
        pipeline.displayOn = false
        repeat(4) { assertNull(frames.capture()) }
        assertFalse(pipeline.stoppedForNoFrames)
    }

    @Test
    fun aCaptureWithAFrameCallbackResetsTheCountOfFramelessCaptures() {
        pipeline.liveDisplay = false
        assertNull(frames.capture())
        val frame = pipeline.schedule(100)
        assertSame(frame, frames.capture())
        frames.afterRead(false)
        assertNull(frames.capture())
        assertFalse(pipeline.stoppedForNoFrames)
        assertNull(frames.capture())
        assertTrue(pipeline.stoppedForNoFrames)
    }

    @Test
    fun aReleaseDuringTheGraceAnswersNothing() {
        cache()
        pipeline.now += 300
        pipeline.onAwait = { pipeline.released = true }
        assertNull(frames.capture())
        pipeline.onAwait = null
        assertNull("released", frames.capture())
    }

    @Test
    fun takeSlotHandsTheFrameOverWithoutClosingIt() {
        val cached = cache()
        assertSame(cached, frames.takeSlot())
        assertFalse(cached.closed)
        assertFalse(frames.hasFrame)
        assertNull(frames.takeSlot())
        frames.dropSlot()
    }

    @Test
    fun theGraceIsTwoRefreshPeriodsWithinItsBounds() {
        assertEquals(33L, ScreenCaptureFrames.graceMillis(60f))
        assertEquals(22L, ScreenCaptureFrames.graceMillis(90f))
        assertEquals(20L, ScreenCaptureFrames.graceMillis(120f))
        assertEquals(50L, ScreenCaptureFrames.graceMillis(30f))
        assertEquals(50L, ScreenCaptureFrames.graceMillis(0f))
        assertEquals(50L, ScreenCaptureFrames.graceMillis(Float.NaN))
    }

    @Test
    fun retriesStopAtTheFirstResult() {
        var calls = 0
        var pauses = 0
        val result = ScreenCaptureFrames.retryCapture({ 0L }, { pauses++; true }, { if (++calls < 3) null else "frame" })
        assertEquals("frame", result)
        assertEquals(3, calls)
        assertEquals(2, pauses)
    }

    @Test
    fun quickMissesAreRetriedUpToTheAttemptLimit() {
        var calls = 0
        var pauses = 0
        assertNull(ScreenCaptureFrames.retryCapture<String>({ 0L }, { pauses++; true }, { calls++; null }))
        assertEquals(ScreenCaptureFrames.RETRY_ATTEMPTS, calls)
        assertEquals(ScreenCaptureFrames.RETRY_ATTEMPTS - 1, pauses)
    }

    @Test
    fun capturesThatWaitedTheWholeBudgetAreRetriedOnce() {
        var clock = 0L
        var calls = 0
        assertNull(ScreenCaptureFrames.retryCapture<String>({ clock }, { clock += ScreenCaptureFrames.RETRY_PAUSE_MS; true }, {
            calls++
            clock += ScreenCaptureFrames.CAPTURE_BUDGET_MS
            null
        }))
        assertEquals(2, calls)
        assertTrue(clock <= ScreenCaptureFrames.RETRY_BUDGET_MS + ScreenCaptureFrames.RETRY_PAUSE_MS)
    }

    @Test
    fun aPauseThatAnswersFalseStopsTheRetries() {
        var calls = 0
        assertNull(ScreenCaptureFrames.retryCapture<String>({ 0L }, { false }, { calls++; null }))
        assertEquals(1, calls)
    }

}
