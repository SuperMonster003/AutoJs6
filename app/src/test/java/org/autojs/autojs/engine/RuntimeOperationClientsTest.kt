package org.autojs.autojs.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

class RuntimeOperationClientsTest {

    private class Session(val closed: AtomicBoolean) : Closeable {
        override fun close() = closed.set(true)
    }

    private class Limit(message: String) : RuntimeException(message)

    private class Fake : RuntimeOperationClients<Session>("fake", "FAKE") {
        val sessionClosed = AtomicBoolean(false)
        val cancelled = ArrayList<String>()
        val release = CompletableDeferred<Unit>()
        @Volatile var lastClient: Client? = null
        override val operations = setOf("echo", "large", "hold", "fail", "expire", "send", "sent", "sending")
        override val maxStagedBytes = 64L
        override fun newSession() = Session(sessionClosed)
        override fun errorOf(error: Throwable): Pair<String, String> = when (error) {
            is Limit -> "LIMIT"
            is CancellationException -> "CANCELLED"
            else -> "BROKEN"
        } to (error.message ?: error.toString())
        override fun stagedLimitError(message: String): Throwable = Limit(message)
        override fun onCancel(client: Client, id: String) { cancelled += id }
        override fun reportsCancel(method: String) = method == "send" || method == "sent" || method == "sending"
        override suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any? = when (method.also { lastClient = client }) {
            "echo" -> args.getString(0)
            "send" -> { client.emit(id, "event", mapOf("type" to "started")); awaitCancellation() }
            "sent" -> "done"
            "sending" -> { client.emit(id, "event", mapOf("type" to "x".repeat(50 * 1024))); awaitCancellation() }
            "large" -> "x".repeat(40 * 1024)
            "hold" -> { client.emit(id, "event", mapOf("type" to "started")); awaitCancellation() }
            "fail" -> throw IllegalStateException("refused")
            "expire" -> withTimeout(1) { awaitCancellation() }
            else -> throw IllegalArgumentException(method)
        }
    }

    private fun Fake.call(method: String, vararg args: Any?): NodeBridgeResponse {
        var answer: NodeBridgeResponse? = null
        dispatch(NodeBridgeRequest("1", "fake", method, JSONArray(args.toList()).toString(), 1000L)) { answer = it }
        return answer!!
    }

    private fun NodeBridgeResponse.string(key: String) = JSONObject(resultJson!!).getString(key)

    private fun Fake.open() = call("open").string("id")

    private fun Fake.start(client: String, method: String, vararg args: Any?) = call("start", client, method, JSONArray(args.toList())).string("id")

    /** Polls until [id] delivered a whole message; [parts] receives the size of each poll. */
    private fun Fake.message(client: String, id: String, parts: MutableList<Int> = ArrayList()): JSONObject {
        val bytes = java.io.ByteArrayOutputStream()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            val answered = JSONArray(call("poll", client, JSONArray(listOf(id))).resultJson!!)
            if (answered.length() > 0) parts += answered.length() else Thread.sleep(5)
            for (index in 0 until answered.length()) {
                val part = answered.getJSONObject(index)
                assertEquals(id, part.getString("id"))
                bytes.write(Base64.getDecoder().decode(part.getString("data")))
                if (part.getBoolean("last")) return JSONObject(bytes.toString(Charsets.UTF_8))
            }
        }
        throw AssertionError("no message for $id")
    }

    private fun base64(text: String) = Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

    /** Waits until [id] has [count] undrained events. zh-CN: 等到 [id] 有 [count] 个未取走的事件. */
    private fun Fake.awaitPending(id: String, count: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (lastClient?.pending(id) != count) {
            if (System.nanoTime() > deadline) throw AssertionError("$id never had $count events")
            Thread.sleep(5)
        }
    }

    /** Stages [text] in pieces of [size] bytes and answers the upload id. */
    private fun Fake.stage(client: String, text: String, size: Int): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        var upload: String? = null
        for (offset in bytes.indices step size) {
            val piece = Base64.getEncoder().encodeToString(bytes.copyOfRange(offset, minOf(bytes.size, offset + size)))
            upload = call("stage", client, upload, piece).string("id")
        }
        return upload!!
    }

    @Test fun operationsResolveAndRejectThroughPoll() {
        val fake = Fake()
        val client = fake.open()
        val resolved = fake.message(client, fake.start(client, "echo", "hello"))
        assertEquals("resolve", resolved.getString("type"))
        assertEquals("hello", resolved.getString("value"))
        val rejected = fake.message(client, fake.start(client, "fail"))
        assertEquals("reject", rejected.getString("type"))
        assertEquals("BROKEN", rejected.getJSONObject("value").getString("code"))
        assertEquals("refused", rejected.getJSONObject("value").getString("message"))
    }

    @Test fun aLiveJobsTimeoutIsAFailure() {
        val fake = Fake()
        val client = fake.open()
        assertEquals("reject", fake.message(client, fake.start(client, "expire")).getString("type"))
    }

    @Test fun largeResultsArriveInBoundedFragments() {
        val fake = Fake()
        val client = fake.open()
        val parts = ArrayList<Int>()
        assertEquals(40 * 1024, fake.message(client, fake.start(client, "large"), parts).getString("value").length)
        assertEquals(listOf(3, 1), parts)
    }

    @Test fun cancelEndsTheOperationAndForgetsItsEvents() {
        val fake = Fake()
        val client = fake.open()
        val id = fake.start(client, "hold")
        assertEquals("event", fake.message(client, id).getString("type"))
        assertTrue(fake.call("cancel", client, id).resultJson.toBoolean())
        assertEquals(listOf(id), fake.cancelled)
        assertEquals("[]", fake.call("poll", client, JSONArray(listOf(id))).resultJson)
    }

    // 3-Tally Sheet Q104 (b): an operation that reports its cancel still answers, once. zh-CN: 报告取消的操作在取消后仍作答, 且只答一次.
    @Test fun aReportingOperationAnswersItsCancel() {
        val fake = Fake()
        val client = fake.open()
        val id = fake.start(client, "send")
        fake.awaitPending(id, 1)
        assertTrue(fake.call("cancel", client, id).resultJson.toBoolean())
        assertEquals(listOf(id), fake.cancelled)
        // The started event is forgotten, the answer stays. zh-CN: started 事件被丢弃, 结果保留.
        val answer = fake.message(client, id)
        assertEquals("reject", answer.getString("type"))
        assertEquals("CANCELLED", answer.getJSONObject("value").getString("code"))
        assertEquals("[]", fake.call("poll", client, JSONArray(listOf(id))).resultJson)
    }

    @Test fun aReportingOperationKeepsTheAnswerItGaveBeforeTheCancel() {
        val fake = Fake()
        val client = fake.open()
        val id = fake.start(client, "sent")
        fake.awaitPending(id, 1)
        fake.call("cancel", client, id)
        val answer = fake.message(client, id)
        assertEquals("resolve", answer.getString("type"))
        assertEquals("done", answer.getString("value"))
        assertEquals("[]", fake.call("poll", client, JSONArray(listOf(id))).resultJson)
        // An operation that does not report its cancel loses the answer it had queued. zh-CN: 不报告取消的操作丢掉已排队的结果.
        val echo = fake.start(client, "echo", "lost")
        fake.awaitPending(echo, 1)
        fake.call("cancel", client, echo)
        assertEquals("[]", fake.call("poll", client, JSONArray(listOf(echo))).resultJson)
    }

    @Test fun aReportingOperationFinishesTheEventItsCallerBeganToRead() {
        val fake = Fake()
        val client = fake.open()
        val id = fake.start(client, "sending")
        fake.awaitPending(id, 1)
        val first = JSONArray(fake.call("poll", client, JSONArray(listOf(id))).resultJson!!)
        assertEquals(3, first.length())
        assertFalse(first.getJSONObject(2).getBoolean("last"))
        fake.call("cancel", client, id)
        // The rest of the event the caller began, then the answer. zh-CN: 先是调用方已开始读取的事件的其余部分, 然后是结果.
        val bytes = java.io.ByteArrayOutputStream()
        for (index in 0 until 3) bytes.write(Base64.getDecoder().decode(first.getJSONObject(index).getString("data")))
        val messages = ArrayList<JSONObject>()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (messages.size < 2 && System.nanoTime() < deadline) {
            val parts = JSONArray(fake.call("poll", client, JSONArray(listOf(id))).resultJson!!)
            if (parts.length() == 0) Thread.sleep(5)
            for (index in 0 until parts.length()) {
                bytes.write(Base64.getDecoder().decode(parts.getJSONObject(index).getString("data")))
                if (parts.getJSONObject(index).getBoolean("last")) messages += JSONObject(bytes.toString(Charsets.UTF_8)).also { bytes.reset() }
            }
        }
        assertEquals(listOf("event", "reject"), messages.map { it.getString("type") })
        assertEquals("[]", fake.call("poll", client, JSONArray(listOf(id))).resultJson)
    }

    @Test fun aReportingOperationCancelledAtOnceAnswersOnce() {
        val fake = Fake()
        val client = fake.open()
        // Cancelled before or after it ran, it answers either its result or the cancellation. zh-CN: 无论在运行前还是运行后被取消, 都答其结果或取消.
        repeat(50) {
            val id = fake.start(client, "sent")
            fake.call("cancel", client, id)
            val answer = fake.message(client, id)
            when (answer.getString("type")) {
                "resolve" -> assertEquals("done", answer.getString("value"))
                "reject" -> assertEquals("CANCELLED", answer.getJSONObject("value").getString("code"))
                else -> throw AssertionError(answer.toString())
            }
            Thread.sleep(2)
            assertEquals("[]", fake.call("poll", client, JSONArray(listOf(id))).resultJson)
        }
    }

    @Test fun closingClosesTheSessionAndRefusesLaterCalls() {
        val fake = Fake()
        val client = fake.open()
        assertTrue(fake.call("close", client).resultJson.toBoolean())
        assertTrue(fake.sessionClosed.get())
        val late = fake.call("start", client, "echo", JSONArray())
        assertNotNull(late.error)
        assertEquals("ERR_AUTOJS6_FAKE_BROKEN", late.error!!.code)
        fake.close()
        assertEquals("ERR_AUTOJS6_FAKE_BROKEN", fake.call("open").error!!.code)
    }

    @Test fun unknownOperationsAreRefused() {
        val fake = Fake()
        val response = fake.call("start", fake.open(), "unknown", JSONArray())
        assertTrue(response.error!!.message!!.contains("Unknown fake operation"))
    }

    // 3-Tally Sheet Q41 (a): start arguments above one transport request arrive in pieces. zh-CN: 超过单次传输请求的 start 参数分段送达.
    @Test fun stagedArgumentsStartLikeTheArray() {
        val fake = Fake()
        val client = fake.open()
        // Pieces of 7 bytes split the UTF-8 of the CJK characters; the host joins bytes, not characters. zh-CN: 7 字节的分段切开汉字的 UTF-8; 宿主按字节拼接.
        val value = "表格-" + "x".repeat(20)
        val upload = fake.stage(client, JSONArray(listOf(value)).toString(), 7)
        val resolved = fake.message(client, fake.call("start", client, "echo", upload).string("id"))
        assertEquals(value, resolved.getString("value"))
        // An upload is taken once, and only by its own client. zh-CN: 上传只能取一次, 且只属于自己的客户端.
        assertTrue(fake.call("start", client, "echo", upload).error!!.message!!.contains("Unknown fake upload"))
        val other = fake.open()
        val foreign = fake.stage(client, "[\"a\"]", 64)
        assertTrue(fake.call("start", other, "echo", foreign).error!!.message!!.contains("Unknown fake upload"))
        assertTrue(fake.call("stage", other, foreign, base64("x")).error!!.message!!.contains("Unknown fake upload"))
    }

    @Test fun stagingIsBoundedAndEndsWithTheClient() {
        val fake = Fake()
        val client = fake.open()
        val upload = fake.call("stage", client, null, base64("x".repeat(60))).string("id")
        val over = fake.call("stage", client, upload, base64("x".repeat(10)))
        assertEquals("ERR_AUTOJS6_FAKE_LIMIT", over.error!!.code)
        // The refused upload is dropped and its bytes count no more. zh-CN: 被拒的上传被丢弃, 其字节不再计入.
        assertTrue(fake.call("start", client, "echo", upload).error!!.message!!.contains("Unknown fake upload"))
        val next = fake.stage(client, "[\"ok\"]", 64)
        assertEquals("ok", fake.message(client, fake.call("start", client, "echo", next).string("id")).getString("value"))
        val left = fake.stage(client, "[\"left\"]", 64)
        assertTrue(fake.call("close", client).resultJson.toBoolean())
        assertNotNull(fake.call("stage", client, left, base64("x")).error)
        assertNotNull(fake.call("start", client, "echo", left).error)
    }
}
