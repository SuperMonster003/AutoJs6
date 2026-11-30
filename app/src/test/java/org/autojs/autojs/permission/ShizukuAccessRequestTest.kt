package org.autojs.autojs.permission

import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What each answer of Shizuku leads to (P10.2). zh-CN: Shizuku 的各种答复各自的结果 (P10.2). */
class ShizukuAccessRequestTest {

    private class FakeBackend : ShizukuAccessRequest.Backend {
        override var isInstalled = true
        override var isRunning = true
        override var canAsk = true
        override var isGranted = false
        override var isRefusedForGood = false
        var failure: Throwable? = null
        var asked = 0
        var sentToShizuku = 0
        var onResult: ((Boolean) -> Unit)? = null

        override fun ask(onResult: (granted: Boolean) -> Unit) {
            asked++
            this.onResult = onResult
            failure?.let { throw it }
        }

        override fun stop() {
            onResult = null
        }

        override fun requestInShizuku(): Boolean {
            sentToShizuku++
            return isInstalled
        }

        override fun openShizuku() = Unit
    }

    private val backend = FakeBackend()
    private val posted = ArrayList<() -> Unit>()
    private val messages = ArrayList<Int>()
    private val answers = ArrayList<Boolean>()
    private val request = ShizukuAccessRequest(backend, post = { posted += it }, showMessage = { messages += it })

    private fun start() = request.start { answers += it }

    private fun answer(granted: Boolean) {
        checkNotNull(backend.onResult) { "Nobody listens for the answer" }(granted)
        runPosted()
    }

    private fun runPosted() = posted.toList().also { posted.clear() }.forEach { it() }

    @Test
    fun `an allowed request answers without a message`() {
        start()
        assertEquals(1, backend.asked)
        answer(true)
        assertEquals(listOf(true), answers)
        assertTrue(messages.isEmpty())
        assertEquals(null, backend.onResult)
    }

    @Test
    fun `a refused request names the reason and the next choice asks again`() {
        start()
        answer(false)
        assertEquals(listOf(R.string.text_shizuku_access_denied), messages)
        assertEquals(listOf(false), answers)
        start()
        assertEquals(2, backend.asked)
        answer(true)
        assertEquals(listOf(false, true), answers)
        assertEquals("No message for the second answer", 1, messages.size)
        assertEquals(0, backend.sentToShizuku)
    }

    @Test
    fun `a refusal for good sends the user to Shizuku, and so does the next choice without asking`() {
        start()
        backend.isRefusedForGood = true
        answer(false)
        assertEquals(listOf(R.string.text_shizuku_access_denied_for_good), messages)
        start()
        assertEquals("Shizuku would refuse without showing anything", 1, backend.asked)
        assertEquals(1, backend.sentToShizuku)
        assertEquals(listOf(false), answers)
    }

    @Test
    fun `a refusal for good without a Shizuku app keeps the message`() {
        backend.isRefusedForGood = true
        backend.isInstalled = false
        start()
        assertEquals(listOf(R.string.text_shizuku_access_denied_for_good), messages)
        assertEquals(0, backend.asked)
        assertEquals(0, backend.sentToShizuku)
    }

    @Test
    fun `access granted before answers at once`() {
        backend.isGranted = true
        start()
        assertEquals(listOf(true), answers)
        assertEquals(0, backend.asked)
    }

    @Test
    fun `Shizuku that cannot be asked keeps its own messages`() {
        backend.canAsk = false
        start()
        assertEquals(1, backend.sentToShizuku)
        assertEquals(0, backend.asked)
        assertTrue(messages.isEmpty() && answers.isEmpty())
    }

    @Test
    fun `a request that fails keeps the messages of Shizuku and stops listening`() {
        backend.failure = IllegalStateException("binder died")
        start()
        assertEquals(1, backend.sentToShizuku)
        assertEquals(null, backend.onResult)
        assertTrue(messages.isEmpty() && answers.isEmpty())
    }

    @Test
    fun `a request tells whether it opened Shizuku instead of asking`() {
        assertEquals(false, request.start { })
        backend.isRefusedForGood = true
        assertEquals(true, request.start { })
        backend.isInstalled = false
        assertEquals(false, request.start { })
        backend.isGranted = true
        assertEquals(false, request.start { })
        backend.isGranted = false
        backend.canAsk = false
        backend.isInstalled = true
        assertEquals(true, request.start { })
        backend.isInstalled = false
        assertEquals("Shizuku that is not installed says so", false, request.start { })
    }

    @Test
    fun `an answer after the request was cancelled or replaced is ignored`() {
        start()
        val first = checkNotNull(backend.onResult)
        first(false)
        request.cancel()
        runPosted()
        start()
        val second = checkNotNull(backend.onResult)
        start()
        second(false)
        runPosted()
        assertTrue(messages.isEmpty() && answers.isEmpty())
        answer(false)
        assertEquals(listOf(R.string.text_shizuku_access_denied), messages)
        assertEquals(listOf(false), answers)
    }
}
