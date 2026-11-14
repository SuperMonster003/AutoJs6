package org.autojs.autojs.core.plugin.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * Lanes, the event queue, attach waiters, the caller gate and UTF-8 limits of the broker (3-Probe P2.2, T88 / T90).
 * zh-CN: broker 的执行通道, 事件队列, 附加等待, 调用方闸门与 UTF-8 上限 (3-Probe P2.2, T88 / T90).
 */
class DebugBrokerSupportTest {

    @Test
    fun aLaneRunsTasksInOrderOneAtATime() {
        val pool = Executors.newFixedThreadPool(4)
        try {
            val lane = DebugBrokerLane(pool)
            val seen = Collections.synchronizedList(ArrayList<Int>())
            val busy = java.util.concurrent.atomic.AtomicInteger()
            val overlap = java.util.concurrent.atomic.AtomicBoolean()
            val done = CountDownLatch(200)
            repeat(200) { i ->
                lane.execute {
                    if (busy.incrementAndGet() > 1) overlap.set(true)
                    seen += i
                    busy.decrementAndGet()
                    done.countDown()
                }
            }
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertFalse(overlap.get())
            assertEquals((0 until 200).toList(), seen.toList())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun aLaneSurvivesAFailingTaskAndAStoppedExecutor() {
        val lane = DebugBrokerLane(DirectExecutorService())
        val seen = ArrayList<Int>()
        lane.execute { throw IllegalStateException("task failed") }
        lane.execute { seen += 1 }
        assertEquals(listOf(1), seen)

        val stopped = DirectExecutorService().apply { shutdown() }
        val dead = DebugBrokerLane(stopped)
        assertThrows(java.util.concurrent.RejectedExecutionException::class.java) { dead.execute { } }
        assertThrows(java.util.concurrent.RejectedExecutionException::class.java) { dead.execute { } }
    }

    @Test
    fun theQueueDropsOutputFirst() {
        val queue = DebugBrokerEventQueue<String>(limit = 3) { it.startsWith("out") }
        queue.offer("out1")
        queue.offer("stop1")
        queue.offer("out2")
        // Full: a new output is dropped. zh-CN: 已满: 新输出被丢弃.
        queue.offer("out3")
        // Full: another event pushes out the oldest output. zh-CN: 已满: 其他事件挤掉最早的输出.
        queue.offer("stop2")
        assertEquals(3, queue.size)
        assertEquals("stop1" to 2, queue.poll())
        assertEquals("out2" to 0, queue.poll())
        assertEquals("stop2" to 0, queue.poll())
        assertNull(queue.poll())

        // Without outputs to drop, other events still get in. zh-CN: 没有可丢的输出时其他事件照样进入.
        val strict = DebugBrokerEventQueue<String>(limit = 2) { it.startsWith("out") }
        repeat(4) { strict.offer("stop$it") }
        assertEquals(4, strict.size)
        strict.clear()
        assertEquals(0, strict.size)
        assertEquals(C.MAX_PENDING_EVENTS, DebugBrokerEventQueue<String> { true }.let { q ->
            repeat(C.MAX_PENDING_EVENTS + 10) { q.offer("out") }
            q.size
        })
    }

    @Test
    fun waitersCompleteAbortOrTimeOut() {
        val waiter = DebugBrokerWaiter<Int> { it > 2 }
        assertFalse(waiter.matches(1))
        assertTrue(waiter.matches(3))
        assertFalse(waiter.isDone)
        waiter.complete(3)
        waiter.complete(4)
        waiter.abort(C.DEBUG_ERROR_DETACHED)
        assertTrue(waiter.isDone)
        assertEquals(3, waiter.await(10))

        val aborted = DebugBrokerWaiter<Int> { true }
        aborted.abort(C.DEBUG_ERROR_BROKER_DESTROYED)
        aborted.complete(1)
        val error = assertThrows(DebugBrokerException::class.java) { aborted.await(10) }
        assertEquals(C.DEBUG_ERROR_BROKER_DESTROYED, error.code)

        val idle = DebugBrokerWaiter<Int> { true }
        assertNull(idle.await(20))
        assertFalse(idle.isDone)
    }

    @Test
    fun theGateOnlyLetsTheBoundUidIn() {
        val gate = DebugBrokerCallerGate(10123)
        assertTrue(gate.isAllowed(10123))
        assertFalse(gate.isAllowed(10124))
        gate.check(10123)
        assertThrows(SecurityException::class.java) { gate.check(1000) }
    }

    @Test
    fun utf8LimitsNeverCutACharacter() {
        assertEquals(1 + 2 + 3 + 4, DebugBrokerText.utf8Length("aé中😀"))
        assertEquals("aé", DebugBrokerText.clipUtf8("aé中", 5))
        assertEquals("ab", DebugBrokerText.clipUtf8("ab😀", 5))
        assertEquals("ab😀", DebugBrokerText.clipUtf8("ab😀", 6))
        val parts = DebugBrokerText.splitUtf8("😀".repeat(5) + "xyz", 9)
        assertEquals(listOf("😀😀", "😀😀", "😀xyz"), parts)
        assertEquals(listOf(""), DebugBrokerText.splitUtf8("", 4))
        // A limit smaller than one character still makes progress. zh-CN: 上限小于一个字符时仍能前进.
        assertEquals(listOf("中", "中"), DebugBrokerText.splitUtf8("中中", 2))
    }

}
