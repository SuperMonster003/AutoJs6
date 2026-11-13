package org.autojs.autojs.runtime.api.modules

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * [SettleOnceCall] hands the outcome over exactly once, also when a cancel skips the body (3-Paper PDF board Q92 B). The
 * body runs on a queue that the test drains, so "before the body was dispatched" is a state the test controls.
 *
 * zh-CN: [SettleOnceCall] 只交出一次结果, 取消跳过协程体时也是如此 (3-Paper PDF 看板 Q92 B). 协程体运行在由测试排空的队列上, 因此
 * "协程体被调度之前" 是测试可控的状态.
 */
class SettleOnceCallTest {

    private class QueueExecutor : Executor {
        private val tasks = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            synchronized(tasks) { tasks.addLast(command) }
        }

        val pending: Int
            get() = synchronized(tasks) { tasks.size }

        fun drain() {
            while (true) {
                val task = synchronized(tasks) { tasks.pollFirst() } ?: return
                task.run()
            }
        }
    }

    private val queue = QueueExecutor()
    private val context = queue.asCoroutineDispatcher()
    private val uncaught = CopyOnWriteArrayList<Throwable>()
    private val scope = CoroutineScope(SupervisorJob() + CoroutineExceptionHandler { _, e -> uncaught.add(e) })
    private val outcomes = CopyOnWriteArrayList<Result<Any?>>()

    private fun call(body: suspend () -> Any?, settle: (Result<Any?>) -> Unit = { outcomes.add(it) }) =
        SettleOnceCall.create(scope, context, body, settle)

    @Test
    fun aCancelBeforeTheBodyWasDispatchedSkipsTheBodyAndStillSettlesOnce() {
        var bodyRan = false
        val call = call({ bodyRan = true; "value" }).start()
        assertEquals(1, queue.pending)
        assertTrue(call.cancel("early"))
        assertTrue(outcomes.isEmpty())
        queue.drain()
        assertFalse(bodyRan)
        assertEquals(1, outcomes.size)
        val failure = outcomes.single().exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertEquals("early", failure!!.message)
        assertTrue(call.isSettled)
        assertTrue(call.job.isCancelled)
        assertTrue(uncaught.isEmpty())
    }

    @Test
    fun aCancelBeforeStartSettlesAtOnceOnTheCancellingThread() {
        var bodyRan = false
        val call = call({ bodyRan = true; "value" })
        assertFalse(call.isRunning)
        assertFalse(call.cancel("before start"))
        assertEquals(1, outcomes.size)
        assertTrue(outcomes.single().exceptionOrNull() is CancellationException)
        call.start()
        queue.drain()
        assertFalse(bodyRan)
        assertEquals(1, outcomes.size)
        assertTrue(uncaught.isEmpty())
    }

    @Test
    fun aCancelAfterTheOutcomeWasHandedOverReportsNotRunningAndSettlesNothingMore() {
        lateinit var call: SettleOnceCall
        val cancelsInsideSettle = mutableListOf<Boolean>()
        call = call({ "value" }, settle = { outcome ->
            outcomes.add(outcome)
            // The job is still completing here; the call no longer runs. zh-CN: 此时 Job 仍在完成中; 调用已不再运行.
            cancelsInsideSettle.add(call.cancel("inside settle"))
        }).start()
        queue.drain()
        assertEquals(listOf(false), cancelsInsideSettle)
        assertFalse(call.cancel("after completion"))
        assertEquals(1, outcomes.size)
        assertEquals("value", outcomes.single().getOrNull())
        assertTrue(uncaught.isEmpty())
    }

    @Test
    fun aThrowingBodySettlesOnceWithItsFailure() {
        val error = IllegalStateException("boom")
        val call = call({ throw error }).start()
        queue.drain()
        assertEquals(1, outcomes.size)
        assertEquals(error, outcomes.single().exceptionOrNull())
        assertTrue(call.isSettled)
        assertTrue(call.job.isCompleted)
        assertFalse(call.job.isCancelled)
        assertTrue(uncaught.isEmpty())
    }

    @Test
    fun aNormalCompletionSettlesOnceWithTheValue() {
        val call = call({ 42 }).start()
        assertFalse(call.isSettled)
        assertTrue(call.isRunning)
        queue.drain()
        assertEquals(listOf<Any?>(42), outcomes.map { it.getOrNull() })
        assertTrue(call.isSettled)
        assertFalse(call.isRunning)
        assertTrue(uncaught.isEmpty())
    }

    @Test
    fun aCancelWhileTheBodyIsSuspendedSettlesOnceWithTheCancellation() {
        var bodyStarted = false
        val call = call({ bodyStarted = true; awaitCancellation() }).start()
        queue.drain()
        assertTrue(bodyStarted)
        assertTrue(outcomes.isEmpty())
        assertTrue(call.cancel("while suspended"))
        queue.drain()
        assertEquals(1, outcomes.size)
        assertEquals("while suspended", outcomes.single().exceptionOrNull()?.message)
        assertTrue(call.job.isCancelled)
        assertTrue(uncaught.isEmpty())
    }

    @Test
    fun aThrowingSettleNeverEscapesIntoTheScope() {
        val throwing: (Result<Any?>) -> Unit = { outcome -> outcomes.add(outcome); throw IllegalStateException("settle failed") }
        val completed = call({ "value" }, settle = throwing).start()
        val early = call({ "value" }, settle = throwing).start()
        early.cancel("early")
        queue.drain()
        val beforeStart = call({ "value" }, settle = throwing)
        beforeStart.cancel("before start")
        assertEquals(3, outcomes.size)
        listOf(completed, early, beforeStart).forEach { assertTrue(it.job.isCompleted) }
        assertTrue(uncaught.isEmpty())
    }
}
