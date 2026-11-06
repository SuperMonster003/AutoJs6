package org.autojs.autojs.runtime.api.modules.camera

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 3-Prism Camera roadmap appendix D Q44 (b): the calls a session opened on the UI thread takes while it connects run in
 * order once it is there, the queue closes when it is drained, and a failed open gives the waiting calls up.
 *
 * zh-CN: 3-Prism Camera 路线图附录 D Q44 (b): 在 UI 线程上打开的会话在连接期间收到的调用, 在会话到达后按顺序运行; 排空后队列关闭; 打开失败时放弃等待中的调用.
 */
class CameraPendingCallsTest {

    private val log = mutableListOf<String>()

    private fun call(label: String, onDropped: (() -> Unit)? = null, work: suspend (String) -> Unit = { log += "$label:$it" }) =
        CameraPendingCalls.Call(label, onDropped, work)

    @Test
    fun theWaitingCallsRunInOrderWithTheSession() {
        val pending = CameraPendingCalls<String>()
        assertTrue(pending.offer(call("preview")))
        assertTrue(pending.offer(call("torch")))
        assertTrue(pending.offer(call("zoom")))
        assertTrue(pending.isWaiting)
        runBlocking { pending.drain("s1") { _, t -> fail("unexpected $t") } }
        assertEquals(listOf("preview:s1", "torch:s1", "zoom:s1"), log)
        assertFalse(pending.isWaiting)
    }

    @Test
    fun callsQueuedWhileTheDrainRunsRunToo() {
        val pending = CameraPendingCalls<String>()
        pending.offer(call("preview") {
            log += "preview:$it"
            assertTrue(pending.offer(call("analyze")))
        })
        runBlocking { pending.drain("s1") { _, t -> fail("unexpected $t") } }
        assertEquals(listOf("preview:s1", "analyze:s1"), log)
    }

    @Test
    fun theQueueClosesOnceDrained() {
        val pending = CameraPendingCalls<String>()
        runBlocking { pending.drain("s1") { _, t -> fail("unexpected $t") } }
        assertFalse(pending.offer(call("torch")))
        assertTrue(log.isEmpty())
    }

    @Test
    fun aFailingCallIsReportedAndTheNextOneRuns() {
        val pending = CameraPendingCalls<String>()
        val failures = mutableListOf<String>()
        pending.offer(call("torch") { throw IllegalStateException("no flash unit") })
        pending.offer(call("zoom"))
        runBlocking { pending.drain("s1") { failed, t -> failures += "${failed.label}:${t.message}" } }
        assertEquals(listOf("torch:no flash unit"), failures)
        assertEquals(listOf("zoom:s1"), log)
    }

    @Test
    fun aDroppedQueueReleasesItsCallsAndDeclinesNewOnes() {
        val pending = CameraPendingCalls<String>()
        pending.offer(call("analyze", onDropped = { log += "analyze dropped" }))
        pending.offer(call("torch"))
        pending.drop()
        assertEquals(listOf("analyze dropped"), log)
        assertFalse(pending.offer(call("zoom")))
        runBlocking { pending.drain("s1") { _, t -> fail("unexpected $t") } }
        assertEquals(listOf("analyze dropped"), log)
    }

    @Test
    fun aCancellationStopsTheDrainAndLeavesTheRestToDrop() {
        val pending = CameraPendingCalls<String>()
        pending.offer(call("preview") { throw CancellationException("closed") })
        pending.offer(call("analyze", onDropped = { log += "analyze dropped" }))
        try {
            runBlocking { pending.drain("s1") { _, t -> fail("unexpected $t") } }
            fail("the cancellation was swallowed")
        } catch (_: CancellationException) {
        }
        assertTrue(pending.isWaiting)
        pending.drop()
        assertEquals(listOf("analyze dropped"), log)
    }
}
