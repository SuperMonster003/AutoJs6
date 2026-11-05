package org.autojs.autojs.ui.edit.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/feedback-680/ROADMAP.md P2.2 (T5): save / run text requests to a slow Ace plugin.
 * zh-CN: docs/feedback-680/ROADMAP.md P2.2 (T5): 向响应缓慢的 Ace 插件索取保存 / 运行文本.
 */
class EditorTextSnapshotRequestTest {

    private class VirtualClock : EditorTextSnapshotRequest.Scheduler {
        var now = 0L
            private set
        private val tasks = mutableListOf<Pair<Long, () -> Unit>>()

        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            val task = now + delayMs to action
            tasks += task
            return { tasks.remove(task) }
        }

        fun advanceTo(time: Long) {
            while (true) {
                val next = tasks.filter { it.first <= time }.minByOrNull { it.first } ?: break
                tasks.remove(next)
                now = next.first
                next.second()
            }
            now = time
        }

        val pendingCount get() = tasks.size
    }

    private class Recorder {
        var delivered: Pair<Long, String>? = null
        val lateReplies = mutableListOf<Pair<Long, String>>()
        var timedOutAt: Long? = null
        var failure: Throwable? = null
        var finished = 0
    }

    private fun newRequest(
        clock: VirtualClock,
        recorder: Recorder,
        request: (reply: (String) -> Unit) -> Unit,
    ) = EditorTextSnapshotRequest(
        scheduler = clock,
        request = request,
        onDelivered = { recorder.delivered = clock.now to it },
        onLateReply = { recorder.lateReplies += clock.now to it },
        onTimedOut = { recorder.timedOutAt = clock.now },
        onRequestFailed = { recorder.failure = it },
        onFinished = { recorder.finished += 1 },
    )

    /** A plugin that answers every request [delayMs] after it was asked. zh-CN: 每次请求后 [delayMs] 作答的插件. */
    private fun delayedPlugin(clock: VirtualClock, delayMs: Long, text: String, requests: MutableList<Long>) =
        { reply: (String) -> Unit ->
            requests += clock.now
            clock.schedule(delayMs) { reply(text) }
            Unit
        }

    @Test
    fun pluginAnsweringAfterOneSecondSavesTheNewText() {
        val clock = VirtualClock()
        val recorder = Recorder()
        val requests = mutableListOf<Long>()
        newRequest(clock, recorder, delayedPlugin(clock, 1000L, "new text", requests)).start()

        clock.advanceTo(5000L)

        assertEquals(1000L to "new text", recorder.delivered)
        assertNull(recorder.timedOutAt)
        assertEquals(listOf(0L, 750L), requests)
        assertTrue(recorder.lateReplies.isEmpty())
        assertEquals(1, recorder.finished)
    }

    @Test
    fun pluginAnsweringAfterThreeSecondsCancelsTheSaveAndRefreshesTheCacheLater() {
        val clock = VirtualClock()
        val recorder = Recorder()
        val requests = mutableListOf<Long>()
        newRequest(clock, recorder, delayedPlugin(clock, 3000L, "new text", requests)).start()

        clock.advanceTo(2999L)
        assertEquals(2000L, recorder.timedOutAt)
        assertNull(recorder.delivered)

        clock.advanceTo(5000L)
        assertNull(recorder.delivered)
        assertEquals(listOf(3000L to "new text", 3750L to "new text"), recorder.lateReplies)
        assertEquals(1, recorder.finished)
        assertEquals(0, clock.pendingCount)
    }

    @Test
    fun pluginAnsweringBeforeTheFirstWaitIsNotAskedAgain() {
        val clock = VirtualClock()
        val recorder = Recorder()
        val requests = mutableListOf<Long>()
        newRequest(clock, recorder, delayedPlugin(clock, 100L, "text", requests)).start()

        clock.advanceTo(5000L)

        assertEquals(100L to "text", recorder.delivered)
        assertEquals(listOf(0L), requests)
        assertEquals(0, clock.pendingCount)
    }

    @Test
    fun secondRequestAnswersWhenTheFirstOneIsLost() {
        val clock = VirtualClock()
        val recorder = Recorder()
        var calls = 0
        newRequest(clock, recorder) { reply ->
            calls += 1
            if (calls == 2) clock.schedule(200L) { reply("retried") }
        }.start()

        clock.advanceTo(5000L)

        assertEquals(950L to "retried", recorder.delivered)
        assertNull(recorder.timedOutAt)
    }

    @Test
    fun synchronousReplyIsDeliveredWithoutTimers() {
        val clock = VirtualClock()
        val recorder = Recorder()
        newRequest(clock, recorder) { reply -> reply("immediate") }.start()

        assertEquals(0L to "immediate", recorder.delivered)
        assertEquals(0, clock.pendingCount)
    }

    @Test
    fun failingRequestReportsTheFailure() {
        val clock = VirtualClock()
        val recorder = Recorder()
        val error = IllegalStateException("session closed")
        newRequest(clock, recorder) { throw error }.start()

        assertEquals(error, recorder.failure)
        assertEquals(0, clock.pendingCount)
        assertEquals(1, recorder.finished)
    }

    @Test
    fun cancelledRequestStaysSilent() {
        val clock = VirtualClock()
        val recorder = Recorder()
        val requests = mutableListOf<Long>()
        val request = newRequest(clock, recorder, delayedPlugin(clock, 3000L, "text", requests))
        request.start()
        clock.advanceTo(500L)
        request.cancel()

        clock.advanceTo(5000L)

        assertNull(recorder.delivered)
        assertNull(recorder.timedOutAt)
        assertTrue(recorder.lateReplies.isEmpty())
        assertEquals(listOf(0L), requests)
    }
}
