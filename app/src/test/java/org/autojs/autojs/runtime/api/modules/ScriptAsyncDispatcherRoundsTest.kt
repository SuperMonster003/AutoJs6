package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.core.looper.TimerCallbackRejectedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque

/**
 * A drain posted on the looper runs one round: the actions queued when it starts. Actions queued meanwhile run in a
 * drain posted behind it, so a timer that fell due in between runs first (3-Prism Camera roadmap Q43: an analyze
 * callback slower than the frame interval starved a setTimeout of the script). A blocking wait still drains the whole
 * queue. The device repro of Q43 with the camera frame pump is ScriptAsyncDispatcherCameraRoundsTest (app flavor,
 * inrt-slim P6.25).
 *
 * zh-CN: 投递到 Looper 上的排空只运行一轮: 开始时已排队的动作. 期间新入队的动作在排在它之后投递的排空中运行, 因此期间到期的定时器先运行
 * (3-Prism Camera 路线图 Q43: 慢于帧间隔的分析回调曾饿死脚本的 setTimeout). 阻塞等待仍排空整个队列. 用相机帧泵做的 Q43 设备复现在
 * ScriptAsyncDispatcherCameraRoundsTest (app 风味, inrt-slim P6.25).
 */
class ScriptAsyncDispatcherRoundsTest {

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
