package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.core.looper.TimerCallbackRejectedException
import org.autojs.autojs.runtime.api.modules.camera.CameraFramePump
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque
import java.util.PriorityQueue

/**
 * A drain posted on the looper runs one round: the actions queued when it starts. Actions queued meanwhile run in a
 * drain posted behind it, so a timer that fell due in between runs first (3-Prism Camera roadmap Q43: an analyze
 * callback slower than the frame interval starved a setTimeout of the script). A blocking wait still drains the whole
 * queue. The looper is modeled like android.os.MessageQueue: messages by due time, then in the order of posting.
 *
 * zh-CN: 投递到 Looper 上的排空只运行一轮: 开始时已排队的动作. 期间新入队的动作在排在它之后投递的排空中运行, 因此期间到期的定时器先运行
 * (3-Prism Camera 路线图 Q43: 慢于帧间隔的分析回调曾饿死脚本的 setTimeout). 阻塞等待仍排空整个队列. Looper 按 android.os.MessageQueue
 * 建模: 消息按到期时间排列, 再按投递顺序.
 */
class ScriptAsyncDispatcherRoundsTest {

    private class VirtualLooper {
        var now = 0L
        private var order = 0L
        private val messages = PriorityQueue<Message>(compareBy<Message>({ it.due }, { it.order }))

        private class Message(val due: Long, val order: Long, val run: () -> Unit)

        fun post(delay: Long, run: () -> Unit) {
            messages.add(Message(now + delay, order++, run))
        }

        fun loop(until: () -> Boolean, deadline: Long) {
            while (!until() && messages.isNotEmpty()) {
                val message = messages.poll()!!
                if (message.due > now) now = message.due
                if (now > deadline) return
                message.run()
            }
        }
    }

    /**
     * The device repro of Q43 (prism-p3-q43-starve-repro.js on AVD_API_26_PRISM): frames every 33 ms, a callback that
     * sleeps 300 ms, and a setTimeout of 3 s that did not run within 15.5 s. The camera stops after 100 frames here, so
     * that a drain that never returns ends the test instead of hanging it.
     *
     * zh-CN: Q43 的设备复现 (AVD_API_26_PRISM 上的 prism-p3-q43-starve-repro.js): 每 33 ms 一帧, 回调睡眠 300 ms, 3 秒的 setTimeout 在
     * 15.5 秒内未运行. 这里相机在 100 帧后停止, 使永不返回的排空让测试结束而不是挂起.
     */
    @Test
    fun aDueTimerRunsWhileTheAnalyzeCallbackIsSlowerThanTheFrames() {
        val looper = VirtualLooper()
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = { looper.post(0L, it) }, releaseWait = {})
        var frames = 0
        var timerRanAt = -1L
        lateinit var pump: CameraFramePump
        pump = CameraFramePump(
            schedule = { run -> dispatcher.dispatchValues(emptyArray()) { run() } },
            deliverOne = {
                frames++
                // The callback sleeps 300 ms; the camera accepts frames on a Binder thread meanwhile.
                // zh-CN: 回调睡眠 300 ms; 期间相机在 Binder 线程上接受帧.
                looper.now += 300L
                if (frames < 100) pump.onFrameAvailable()
                true
            },
        )
        looper.post(3_000L) { timerRanAt = looper.now }
        pump.onFrameAvailable()

        looper.loop(until = { timerRanAt >= 0L }, deadline = 60_000L)
        assertTrue("the timer of 3 s ran at $timerRanAt ms", timerRanAt in 3_000L until 4_000L)

        // Frames keep coming at the pace of the callback after the timer ran.
        // zh-CN: 定时器运行后帧仍按回调的节奏继续到来.
        val framesAtTimer = frames
        looper.loop(until = { looper.now >= 6_000L }, deadline = 60_000L)
        assertTrue("frames after the timer: ${frames - framesAtTimer}", frames - framesAtTimer >= 9)
        assertEquals("one frame per 300 ms", looper.now / 300L, frames.toLong())
    }

    @Test
    fun actionsQueuedDuringARoundRunInTheNextDrain() {
        val drains = ArrayDeque<() -> Unit>()
        val delivered = ArrayList<String>()
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = { drains.add(it) }, releaseWait = {})
        dispatcher.dispatchValues(emptyArray()) {
            delivered += "a"
            dispatcher.dispatchValues(emptyArray()) { delivered += "b" }
        }
        assertEquals(1, drains.size)
        drains.removeFirst().invoke()
        assertEquals(listOf("a"), delivered)
        assertEquals("the rest is posted behind the round", 1, drains.size)
        drains.removeFirst().invoke()
        assertEquals(listOf("a", "b"), delivered)
        assertTrue(drains.isEmpty())

        dispatcher.dispatchValues(emptyArray()) { delivered += "c" }
        assertEquals("an empty queue lets the next action post a drain", 1, drains.size)
        drains.removeFirst().invoke()
        assertEquals(listOf("a", "b", "c"), delivered)
    }

    @Test
    fun actionsQueuedBeforeTheRoundRunInOneDrain() {
        val drains = ArrayDeque<() -> Unit>()
        val delivered = ArrayList<Int>()
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = { drains.add(it) }, releaseWait = {})
        repeat(10) { index -> dispatcher.dispatchValues(emptyArray()) { delivered += index } }
        assertEquals(1, drains.size)
        drains.removeFirst().invoke()
        assertEquals((0 until 10).toList(), delivered)
        assertTrue(drains.isEmpty())
    }

    @Test
    fun aTerminalActionQueuedDuringARoundReleasesTheWaitInTheNextDrain() {
        val drains = ArrayDeque<() -> Unit>()
        var releases = 0
        var closed = false
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = { drains.add(it) }, releaseWait = { releases++ })
        dispatcher.dispatchValues(emptyArray()) {
            dispatcher.terminalValues(emptyArray()) { closed = true }
        }
        drains.removeFirst().invoke()
        assertFalse(closed)
        assertEquals(0, releases)
        drains.removeFirst().invoke()
        assertTrue(closed)
        assertEquals(1, releases)
        assertFalse(dispatcher.dispatchValues(emptyArray()) {})
    }

    @Test
    fun aBlockingWaitDrainsActionsQueuedMeanwhile() {
        val drains = ArrayDeque<() -> Unit>()
        val delivered = ArrayList<String>()
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = { drains.add(it) }, releaseWait = {})
        dispatcher.dispatchValues(emptyArray()) {
            delivered += "a"
            dispatcher.dispatchValues(emptyArray()) {
                delivered += "b"
                dispatcher.dispatchValues(emptyArray()) { delivered += "c" }
            }
        }
        dispatcher.drainOnOriginatingThread()
        assertEquals(listOf("a", "b", "c"), delivered)
        // The drain posted by the first action finds nothing left.
        // zh-CN: 第一个动作投递的排空发现已无剩余.
        drains.removeFirst().invoke()
        assertEquals(listOf("a", "b", "c"), delivered)
        assertTrue(drains.isEmpty())
    }

    @Test
    fun aQuittingLooperDropsTheRestAndReleasesTheWaitWithoutAFailure() {
        val drains = ArrayDeque<() -> Unit>()
        var schedules = 0
        var releases = 0
        var closed = false
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = {
            if (++schedules > 1) throw TimerCallbackRejectedException()
            drains.add(it)
        }, releaseWait = { releases++ })
        dispatcher.dispatchValues(emptyArray()) {
            dispatcher.terminalValues(emptyArray()) { closed = true }
        }
        drains.removeFirst().invoke()
        assertEquals(2, schedules)
        assertFalse(closed)
        assertEquals(1, releases)
        assertTrue(dispatcher.isTerminal)
    }

    @Test
    fun aListenerFailureIsRethrownAfterTheRoundAndTheRestStillRuns() {
        val drains = ArrayDeque<() -> Unit>()
        val delivered = ArrayList<String>()
        val dispatcher = ScriptAsyncDispatcher(valueMapper = { it }, scheduler = { drains.add(it) }, releaseWait = {})
        dispatcher.dispatchValues(emptyArray()) {
            dispatcher.dispatchValues(emptyArray()) { delivered += "later" }
            throw IllegalStateException("listener")
        }
        dispatcher.dispatchValues(emptyArray()) { delivered += "same round" }
        val failure = runCatching { drains.removeFirst().invoke() }.exceptionOrNull()
        assertNotNull(failure)
        assertEquals("listener", failure!!.message)
        assertEquals(listOf("same round"), delivered)
        drains.removeFirst().invoke()
        assertEquals(listOf("same round", "later"), delivered)
    }
}
