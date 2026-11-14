package org.autojs.autojs.core.image.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * JVM tests of the frame slot of docs/screen-capture/ROADMAP.md P7 (D6, T17 - T20, 6.5 Q16 (a) / Q17) on a fake pipeline with a fake
 * clock: which frame a capture answers (a queued frame, a frame within the grace, the cached frame, a new frame without a cache), when
 * the cache is voided, the probe of an old frame and the end of the session after captures without frames (Q13), and the bounded
 * retries of P7.4. The cases of P8 (T21, T22, Q18 (a)) run captures on real threads: participants that capture together get the same
 * frame and copy it in parallel outside the frame lock, a release never closes a frame that is being copied, a replaced frame is closed
 * after its last reader and no more frames are taken than the reader allows, overlapping captures without frames count once; and on
 * the fake clock: a participant gets the newest frame at once when it has not had it, an idle slot is released and the next capture
 * heals.
 * zh-CN: docs/screen-capture/ROADMAP.md P7 帧槽 (D6, T17 - T20, 6.5 节 Q16 (a) / Q17) 在假管线与假时钟上的 JVM 测试: 一次截图返回哪一帧 (已排队的帧, 宽限内的帧,
 * 缓存帧, 无缓存时的新帧), 缓存何时作废, 旧帧的探活, 连续无帧后结束会话 (Q13), 以及 P7.4 的有界重试. P8 (T21, T22, Q18 (a)) 的用例在真实线程上截图:
 * 一起截图的参与者得到同一帧并在帧锁之外并行复制; 释放从不关闭正在复制的帧; 被替换的帧在最后一个读者结束后关闭, 取帧数不超过 ImageReader 允许的数量;
 * 时间上重叠的无帧截图只计一次; 以及在假时钟上: 参与者还没拿到过最新一帧时立即得到它, 空闲的帧槽被释放, 之后的截图自愈.
 */
class ScreenCaptureFramesTest {

    private class Frame(val name: String, val composedAt: Long, val width: Int = 1080) {
        @Volatile
        var closed = false
        val copying = AtomicInteger()
        override fun toString() = name
    }

    /** A copy of [of] (the Bitmap of the capturer). zh-CN: [of] 的副本 (采集器中的 Bitmap). */
    private class Copy(val of: Frame)

    /**
     * A display that composes the frames of [arrivals] at their times; a refresh of a live display composes the current content
     * [refreshDelay] ms later. A new frame replaces the queued one without another callback, as the BufferQueue of an ImageReader does.
     * Single-threaded, on a fake clock.
     * zh-CN: 在 [arrivals] 给定时刻合成帧的显示; 正常的显示刷新后在 [refreshDelay] 毫秒后合成当前内容. 新帧替换已排队的帧而不再回调, 与 ImageReader 的 BufferQueue 一致.
     * 单线程, 假时钟.
     */
    private class FakePipeline : ScreenCaptureFrames.Pipeline<Frame, Copy> {
        var now = 10_000L
        var callbacks = 0L
        var signal = 0L
        var queued: Frame? = null
        val arrivals = ArrayList<Frame>()
        var width = 1080
        var signature = 1
        var displayOn = true
        var liveDisplay = true
        var recording = false
        var refreshDelay = 20L
        var refreshes = 0
        var frameCopies = 0
        val idleChecks = ArrayList<Long>()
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
            signal++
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
            signal++
            return true
        }

        override fun now() = now
        override fun imageCallbacks() = callbacks
        override fun signal() = signal

        override fun awaitSignal(seen: Long, untilMillis: Long): Boolean {
            onAwait?.invoke()
            if (released) return false
            if (signal != seen) return true
            val nextArrival = arrivals.minOfOrNull { it.composedAt }
            if (nextArrival != null && nextArrival <= untilMillis) return deliverUntil(nextArrival)
            now = maxOf(now, untilMillis)
            return false
        }

        override fun wake() {
            signal++
        }

        override fun prepare() = Unit

        override fun acquireLatest(): Frame? {
            deliverUntil(now)
            return queued.also { queued = null }
        }

        override fun fits(frame: Frame) = frame.width == width
        override fun composedAt(frame: Frame) = frame.composedAt
        override fun close(frame: Frame) {
            frame.closed = true
        }

        override fun copyFrame(frame: Frame): Copy {
            assertFalse("a closed frame is never read", frame.closed)
            frameCopies++
            return Copy(frame)
        }

        override fun maxFrames() = 3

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
        override fun isRecording() = recording
        override fun stopForNoFrames() {
            stoppedForNoFrames = true
            released = true
        }

        override fun scheduleIdleCheck(delayMillis: Long) {
            idleChecks += delayMillis
        }
    }

    /**
     * A display for captures on real threads and the real clock: [deliver] queues a frame and signals; nothing arrives on its own, a
     * refresh only counts. It records what must never happen: a frame closed while it is copied, a closed frame read, more frames held
     * than [maxFrames].
     * zh-CN: 供真实线程与真实时钟上的截图使用的显示: [deliver] 排入一帧并发出信号; 不会自行出帧, 刷新只计数. 记录绝不应发生的情况: 复制期间关闭帧, 读取已关闭的帧,
     * 持有的帧多于 [maxFrames].
     */
    private class ThreadedPipeline : ScreenCaptureFrames.Pipeline<Frame, Copy> {
        private val signalLock = ReentrantLock()
        private val changed = signalLock.newCondition()
        private var signal = 0L
        private var queued: Frame? = null
        private var counter = 0
        private val origin = System.nanoTime()

        @Volatile
        var released = false

        @Volatile
        var stoppedForNoFrames = false

        @Volatile
        var copyDelayMillis = 0L

        @Volatile
        var copyGate: CountDownLatch? = null

        @Volatile
        var violation: String? = null

        val callbacks = AtomicLong()
        val refreshes = AtomicInteger()
        val frameCopies = AtomicInteger()
        val copying = AtomicInteger()
        val mostCopying = AtomicInteger()
        val open = AtomicInteger()
        val closedFrames = CopyOnWriteArrayList<Frame>()

        fun deliver(): Frame = signalLock.withLock {
            val frame = Frame("t${++counter}", now())
            queued?.closed = true
            queued = frame
            callbacks.incrementAndGet()
            signal++
            changed.signalAll()
            frame
        }

        override fun now() = 10_000L + (System.nanoTime() - origin) / 1_000_000L
        override fun imageCallbacks() = callbacks.get()
        override fun signal() = signalLock.withLock { signal }

        override fun awaitSignal(seen: Long, untilMillis: Long): Boolean = signalLock.withLock {
            while (signal == seen && !released) {
                val remain = untilMillis - now()
                if (remain <= 0) return false
                changed.await(remain, TimeUnit.MILLISECONDS)
            }
            true
        }

        override fun wake() = signalLock.withLock {
            signal++
            changed.signalAll()
        }

        override fun prepare() = Unit
        override fun acquireLatest(): Frame? = signalLock.withLock {
            queued?.also {
                queued = null
                if (open.incrementAndGet() > maxFrames()) violation = "more than ${maxFrames()} frames held"
            }
        }

        override fun maxFrames() = 3
        override fun fits(frame: Frame) = true
        override fun composedAt(frame: Frame) = frame.composedAt

        override fun close(frame: Frame) {
            if (frame.copying.get() > 0) violation = "closed $frame while it was being copied"
            frame.closed = true
            open.decrementAndGet()
            closedFrames += frame
        }

        override fun copyFrame(frame: Frame): Copy {
            frame.copying.incrementAndGet()
            mostCopying.accumulateAndGet(copying.incrementAndGet(), ::maxOf)
            try {
                if (frame.closed) violation = "read the closed $frame"
                frameCopies.incrementAndGet()
                copyGate?.await(5, TimeUnit.SECONDS)
                if (copyDelayMillis > 0) Thread.sleep(copyDelayMillis)
                if (frame.closed) violation = "$frame was closed during its copy"
                return Copy(frame)
            } finally {
                copying.decrementAndGet()
                frame.copying.decrementAndGet()
            }
        }

        override fun refresh() {
            refreshes.incrementAndGet()
        }

        override fun displaySignature() = 1
        override fun isDisplayOn() = true
        override fun refreshRate() = 60f
        override fun isReleased() = released
        override fun isRecording() = false

        override fun stopForNoFrames() {
            stoppedForNoFrames = true
            released = true
        }

        override fun scheduleIdleCheck(delayMillis: Long) = Unit
    }

    private val pipeline = FakePipeline()
    private val frames = ScreenCaptureFrames(pipeline, Any())
    private var last: ScreenCaptureFrames.Captured<Copy>? = null

    /** A capture on the fake pipeline: the frame its copy was made of. zh-CN: 假管线上的一次截图: 其副本所复制的帧. */
    private fun capture(): Frame? = frames.capture()?.also { last = it }?.copy?.of

    /** [ScreenCaptureFrames.afterRead] of the last capture. zh-CN: 最近一次截图的 [ScreenCaptureFrames.afterRead]. */
    private fun afterRead(accepted: Boolean) = frames.afterRead(checkNotNull(last), accepted)

    /** Puts [frame] into the slot through a capture that takes it from the queue. zh-CN: 经一次从队列取帧的截图把 [frame] 放进帧槽. */
    private fun cache(frame: Frame = pipeline.frameAt(pipeline.now)): Frame {
        pipeline.queue(frame)
        assertSame(frame, capture())
        afterRead(true)
        return frame
    }

    private fun awaitTrue(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            assertTrue("timed out: $what", System.nanoTime() < deadline)
            Thread.sleep(2)
        }
    }

    @Test
    fun aQueuedFrameIsAnsweredAtOnceAndNeverTheCache() {
        val cached = cache()
        pipeline.now += 500
        val queued = pipeline.frameAt(pipeline.now - 5)
        pipeline.queue(queued)
        val start = pipeline.now
        assertSame(queued, capture())
        afterRead(true)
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
        assertSame(fresh, capture())
        afterRead(true)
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
        assertSame(cached, capture())
        afterRead(true)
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
        assertSame(fresh, capture())
        afterRead(true)
        assertEquals(100, pipeline.now - start)
        assertEquals("no early healing before 250 ms", 0, pipeline.refreshes)
    }

    @Test
    fun withoutACacheAStillScreenHealsEarly() {
        val start = pipeline.now
        val frame = capture()
        afterRead(true)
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
        val fresh = capture()
        afterRead(true)
        assertTrue("the cached frame is voided", cached.closed)
        assertNotSame(cached, fresh)
        assertEquals(1, pipeline.refreshes)
        assertEquals(pipeline.refreshDelay, pipeline.now - start)
        // The new frame belongs to the new signature: the next capture of a still screen answers it from the cache.
        // zh-CN: 新帧属于新的签名: 静止画面的下一次截图从缓存返回它.
        pipeline.now += 100
        assertSame(fresh, capture())
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun aFrameOfTheSizeBeforeATurnHealsAndIsNeverAnswered() {
        val stale = pipeline.frameAt(pipeline.now, frameWidth = 2400)
        pipeline.queue(stale)
        val frame = capture()
        afterRead(true)
        assertTrue(stale.closed)
        assertNotSame(stale, frame)
        assertEquals(1080, frame!!.width)
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun aRefusedFrameVoidsTheSlotWithoutRefreshing() {
        val frame = pipeline.frameAt(pipeline.now)
        pipeline.queue(frame)
        assertSame(frame, capture())
        afterRead(false)
        assertTrue(frame.closed)
        assertFalse(frames.hasFrame)
        assertEquals(0, pipeline.refreshes)
    }

    @Test
    fun anOldFrameIsAnsweredOnceThenTheLiveDisplayIsProbedAndTheSessionGoesOn() {
        val cached = cache()
        pipeline.now += ScreenCaptureFrames.PROBE_AFTER_MS
        assertSame("the old frame is still answered", cached, capture())
        assertEquals("no refresh before the frame is read", 0, pipeline.refreshes)
        afterRead(true)
        assertTrue("probed: the cache is voided", cached.closed)
        assertEquals(1, pipeline.refreshes)
        // The live display composed the current content: the next capture takes it from the queue.
        // zh-CN: 正常的显示已合成当前内容: 下一次截图从队列取得它.
        pipeline.now += 100
        val start = pipeline.now
        val fresh = capture()
        afterRead(true)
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
        assertSame(old, capture())
        afterRead(true)
        assertTrue(old.closed)
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun aDisplayWithoutContentEndsTheSessionAfterTwoCapturesWithoutFrames() {
        val cached = cache()
        val died = pipeline.now
        pipeline.liveDisplay = false
        pipeline.now += ScreenCaptureFrames.PROBE_AFTER_MS
        assertSame(cached, capture())
        afterRead(true)
        assertNull(capture())
        assertFalse("one capture without frames is not enough (Q13)", pipeline.stoppedForNoFrames)
        assertNull(capture())
        assertTrue(pipeline.stoppedForNoFrames)
        val ended = pipeline.now - died
        assertTrue("ended after $ended ms", ended in 3_000..3_600)
        assertNull(capture())
    }

    @Test
    fun capturesWithoutFramesWhileTheDisplayIsOffNeverEndTheSession() {
        pipeline.liveDisplay = false
        pipeline.displayOn = false
        repeat(4) { assertNull(capture()) }
        assertFalse(pipeline.stoppedForNoFrames)
    }

    @Test
    fun aCaptureWithAFrameCallbackResetsTheCountOfFramelessCaptures() {
        pipeline.liveDisplay = false
        assertNull(capture())
        val frame = pipeline.schedule(100)
        assertSame(frame, capture())
        afterRead(false)
        assertNull(capture())
        assertFalse(pipeline.stoppedForNoFrames)
        assertNull(capture())
        assertTrue(pipeline.stoppedForNoFrames)
    }

    @Test
    fun aReleaseDuringTheGraceAnswersNothing() {
        cache()
        pipeline.now += 300
        pipeline.onAwait = { pipeline.released = true }
        assertNull(capture())
        pipeline.onAwait = null
        assertNull("released", capture())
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

    @Test
    fun aCaptureAloneCopiesEachFrameOnce() {
        cache()
        repeat(3) {
            pipeline.now += 100
            capture()
            afterRead(true)
        }
        assertEquals("one copy out of the Image per capture (T20)", 4, pipeline.frameCopies)
        assertEquals(1, frames.heldFrames)
    }

    @Test
    fun aRecordingAnswersNothingWithoutWaiting() {
        cache()
        pipeline.recording = true
        val start = pipeline.now
        assertNull(capture())
        assertEquals(start, pipeline.now)
        assertEquals(0, frames.waitingCaptures)
    }

    @Test
    fun aParticipantGetsTheNewestFrameAtOnceWhenItHasNotHadIt() {
        val first = Any()
        val second = Any()
        val frame = pipeline.frameAt(pipeline.now)
        pipeline.queue(frame)
        assertSame(frame, frames.capture(first)!!.copy.of)
        val start = pipeline.now
        // The queue is empty: nothing newer was composed, and the second participant has not had the frame (Q18 (a)).
        // zh-CN: 队列为空: 没有更新的合成, 而第二个参与者还没拿到过这一帧 (Q18 (a)).
        val shared = frames.capture(second)!!
        assertSame(frame, shared.copy.of)
        assertEquals(1L, shared.sequence)
        assertEquals("no wait", start, pipeline.now)
        // The first participant had it: it waits for the grace as a participant alone does (T17).
        // zh-CN: 第一个参与者已拿到过它: 与单个参与者一样等待宽限 (T17).
        assertSame(frame, frames.capture(first)!!.copy.of)
        assertEquals(ScreenCaptureFrames.graceMillis(60f), pipeline.now - start)
        assertEquals(3, pipeline.frameCopies)
        assertEquals(1L, frames.sequence)
    }

    @Test
    fun anIdleSlotIsReleasedAndTheNextCaptureWaitsAndHeals() {
        val cached = cache()
        val cachedAt = pipeline.now
        assertEquals(listOf(ScreenCaptureFrames.IDLE_RELEASE_MS), pipeline.idleChecks)
        // A capture within the idle time keeps the slot; the pending check finds it in use and checks again later.
        // zh-CN: 空闲时限内的截图保留帧槽; 待执行的检查发现它仍在使用, 稍后再检查.
        pipeline.now += 500
        assertSame(cached, capture())
        afterRead(true)
        val lastUse = pipeline.now
        pipeline.now = cachedAt + ScreenCaptureFrames.IDLE_RELEASE_MS
        frames.releaseIfIdle()
        assertTrue(frames.hasFrame)
        assertFalse(cached.closed)
        assertEquals(lastUse + ScreenCaptureFrames.IDLE_RELEASE_MS - pipeline.now, pipeline.idleChecks.last())
        pipeline.now = lastUse + ScreenCaptureFrames.IDLE_RELEASE_MS
        frames.releaseIfIdle()
        assertFalse("released after 5 s idle (T22)", frames.hasFrame)
        assertTrue(cached.closed)
        assertEquals(1L, frames.idleReleases)
        assertEquals(0, frames.heldFrames)
        // The next capture waits for a new frame and heals as the first one does.
        // zh-CN: 之后的截图与首次截图一样等新帧并自愈.
        val start = pipeline.now
        val fresh = capture()
        afterRead(true)
        assertNotSame(cached, fresh)
        assertEquals(ScreenCaptureFrames.HEAL_AT_MS + pipeline.refreshDelay, pipeline.now - start)
        assertEquals(1, pipeline.refreshes)
    }

    @Test
    fun participantsCapturingTogetherCopyTheSameFrameInParallel() {
        val threaded = ThreadedPipeline().apply { copyDelayMillis = 60 }
        val slot = ScreenCaptureFrames(threaded, Any())
        val results = arrayOfNulls<ScreenCaptureFrames.Captured<Copy>>(4)
        val threads = results.indices.map { i -> thread(name = "capture-$i") { results[i] = slot.capture(Any()) } }
        awaitTrue("four captures wait") { slot.waitingCaptures == 4 }
        val frame = threaded.deliver()
        threads.forEach { it.join(5_000) }
        results.forEach {
            assertNotNull(it)
            assertEquals(1L, it!!.sequence)
            assertSame(frame, it.copy.of)
        }
        assertEquals("each participant copies the frame", 4, threaded.frameCopies.get())
        assertTrue("copies ran in parallel outside the frame lock: ${threaded.mostCopying.get()}", threaded.mostCopying.get() >= 2)
        assertEquals("each participant owns its copy", 4, results.map { System.identityHashCode(it!!.copy) }.toSet().size)
        assertEquals(0, slot.waitingCaptures)
        assertNull(threaded.violation)
        slot.dropSlot()
        assertTrue(frame.closed)
        assertEquals(0, slot.heldFrames)
    }

    @Test
    fun aReleaseClosesTheFrameOnlyAfterItsCopies() {
        val threaded = ThreadedPipeline().apply { copyDelayMillis = 80 }
        val lock = Any()
        val slot = ScreenCaptureFrames(threaded, lock)
        val frame = threaded.deliver()
        val results = arrayOfNulls<ScreenCaptureFrames.Captured<Copy>>(2)
        val threads = results.indices.map { i -> thread(name = "capture-$i") { results[i] = slot.capture(Any()) } }
        awaitTrue("both copy") { frame.copying.get() == 2 }
        // The release of the capturer: mark it released, wake the waiting captures, drain and close the frame under the frame lock (Q4 (a)).
        // zh-CN: 采集器的释放: 标记已释放, 唤醒等待中的截图, 在帧锁内排空并关闭帧 (Q4 (a)).
        threaded.released = true
        threaded.wake()
        synchronized(lock) {
            slot.drain()
            slot.takeSlot()?.let(threaded::close)
        }
        threads.forEach { it.join(5_000) }
        assertNull(threaded.violation)
        assertTrue(frame.closed)
        results.forEach { assertSame(frame, it!!.copy.of) }
        assertEquals(0, slot.heldFrames)
    }

    @Test
    fun aReplacedFrameIsClosedAfterItsLastReaderAndNoMoreFramesAreTakenThanTheReaderAllows() {
        val threaded = ThreadedPipeline().apply { copyGate = CountDownLatch(1) }
        val slot = ScreenCaptureFrames(threaded, Any())
        val first = threaded.deliver()
        var a: ScreenCaptureFrames.Captured<Copy>? = null
        val reading = thread(name = "capture-a") { a = slot.capture(Any()) }
        awaitTrue("a copies the first frame") { first.copying.get() == 1 }
        val second = threaded.deliver()
        var b: ScreenCaptureFrames.Captured<Copy>? = null
        val replacing = thread(name = "capture-b") { b = slot.capture(Any()) }
        awaitTrue("b copies the second frame") { second.copying.get() == 1 }
        assertFalse("still copied: not closed", first.closed)
        assertEquals(2, slot.heldFrames)
        // Two frames held of three: the third participant gets the newest frame it has not had, the queued one stays queued.
        // zh-CN: 已持有三帧中的两帧: 第三个参与者得到它还没拿到过的最新一帧, 排队的帧留在队列中.
        threaded.deliver()
        var c: ScreenCaptureFrames.Captured<Copy>? = null
        val third = thread(name = "capture-c") { c = slot.capture(Any()) }
        awaitTrue("c copies the second frame") { second.copying.get() == 2 }
        threaded.copyGate!!.countDown()
        listOf(reading, replacing, third).forEach { it.join(5_000) }
        assertEquals(1L, a!!.sequence)
        assertEquals(2L, b!!.sequence)
        assertEquals(2L, c!!.sequence)
        assertTrue("closed after its last reader", first.closed)
        assertFalse(second.closed)
        assertEquals(1, slot.heldFrames)
        assertNull(threaded.violation)
        slot.dropSlot()
        assertEquals(0, slot.heldFrames)
    }

    @Test
    fun overlappingCapturesWithoutFramesCountOnceAndHealTogether() {
        val threaded = ThreadedPipeline()
        val slot = ScreenCaptureFrames(threaded, Any())
        val results = arrayOfNulls<ScreenCaptureFrames.Captured<Copy>>(2)
        val threads = results.indices.map { i -> thread(name = "capture-$i") { results[i] = slot.capture(Any()) } }
        threads.forEach { it.join(5_000) }
        assertTrue(results.all { it == null })
        assertFalse("overlapping captures count once (Q13)", threaded.stoppedForNoFrames)
        assertTrue("healed together: ${threaded.refreshes.get()} refreshes", threaded.refreshes.get() in 2..3)
        assertNull(slot.capture(Any()))
        assertTrue("the next capture counts again", threaded.stoppedForNoFrames)
    }

}
