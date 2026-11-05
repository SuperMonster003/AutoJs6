package org.autojs.autojs.runtime.api.modules.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * One delivery is queued on the script thread at a time (3-Prism Camera roadmap P1.4, D11): frames that arrive while a
 * delivery waits fold into it (the frame slot keeps the newest), a frame arriving during a delivery queues the next one,
 * a refused or failed schedule lets the next frame try again, and nothing runs after [CameraFramePump.stop].
 *
 * zh-CN: 脚本线程上同一时刻只排队一次投递 (3-Prism Camera 路线图 P1.4, D11): 等待投递期间到达的帧并入这次投递 (帧槽只保留最新一帧), 投递过程中到达的帧
 * 排队下一次投递, 调度被拒或失败后下一帧可再次尝试, [CameraFramePump.stop] 之后不再运行任何投递.
 */
class CameraFramePumpTest {

    private val queue = ArrayDeque<() -> Unit>()
    private var accept = true
    private var delivered = 0

    private fun drain() {
        while (queue.isNotEmpty()) queue.removeFirst().invoke()
    }

    @Test
    fun framesWaitingForTheScriptThreadFoldIntoOneDelivery() {
        val pump = CameraFramePump(schedule = { run -> queue.addLast(run); true }, deliverOne = { delivered++; true })
        repeat(5) { pump.onFrameAvailable() }
        assertEquals(1, queue.size)
        drain()
        assertEquals(1, delivered)
        pump.onFrameAvailable()
        drain()
        assertEquals(2, delivered)
    }

    @Test
    fun aFrameArrivingDuringADeliveryQueuesTheNext() {
        lateinit var pump: CameraFramePump
        pump = CameraFramePump(schedule = { run -> queue.addLast(run); true }, deliverOne = {
            delivered++
            if (delivered == 1) pump.onFrameAvailable()
            true
        })
        pump.onFrameAvailable()
        drain()
        assertEquals(2, delivered)
    }

    @Test
    fun aRefusedOrFailedScheduleLetsTheNextFrameTryAgain() {
        var fail = false
        val pump = CameraFramePump(schedule = { run ->
            if (fail) throw IllegalStateException("overflow")
            if (accept) queue.addLast(run)
            accept
        }, deliverOne = { delivered++; true })
        accept = false
        pump.onFrameAvailable()
        assertTrue(queue.isEmpty())
        accept = true
        pump.onFrameAvailable()
        assertEquals(1, queue.size)
        drain()
        fail = true
        try {
            pump.onFrameAvailable()
            fail("expected the schedule failure")
        } catch (_: IllegalStateException) {
        }
        fail = false
        pump.onFrameAvailable()
        drain()
        assertEquals(2, delivered)
    }

    @Test
    fun nothingRunsAfterStop() {
        val pump = CameraFramePump(schedule = { run -> queue.addLast(run); true }, deliverOne = { delivered++; true })
        pump.onFrameAvailable()
        assertFalse(pump.isStopped)
        pump.stop()
        assertTrue(pump.isStopped)
        drain()
        pump.onFrameAvailable()
        assertTrue(queue.isEmpty())
        assertEquals(0, delivered)
    }
}
