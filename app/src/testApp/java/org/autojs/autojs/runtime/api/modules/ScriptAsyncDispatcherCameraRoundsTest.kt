package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.api.modules.camera.CameraFramePump
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.PriorityQueue

/**
 * The rounds of [ScriptAsyncDispatcher] with the camera frame pump (3-Prism Camera roadmap Q43; the rounds themselves are
 * ScriptAsyncDispatcherRoundsTest, shared by both flavors): a timer that falls due while the analyze callback is slower than
 * the frames still runs. The looper is modeled like android.os.MessageQueue: messages by due time, then in the order of
 * posting. In the app flavor with the camera module since inrt-slim P6.25.
 *
 * zh-CN: [ScriptAsyncDispatcher] 与相机帧泵一起的分轮排空 (3-Prism Camera 路线图 Q43; 分轮本身见两个风味共用的 ScriptAsyncDispatcherRoundsTest):
 * 分析回调慢于帧间隔时, 期间到期的定时器仍会运行. Looper 按 android.os.MessageQueue 建模: 消息按到期时间排列, 再按投递顺序.
 * 自 inrt-slim P6.25 起随相机模块在 app 风味中.
 */
class ScriptAsyncDispatcherCameraRoundsTest {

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

}
