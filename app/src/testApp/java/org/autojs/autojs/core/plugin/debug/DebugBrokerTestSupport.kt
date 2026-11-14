package org.autojs.autojs.core.plugin.debug

import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Calls a [DebugHostBroker] the way the Binder layer does. zh-CN: 以 Binder 层的方式调用 [DebugHostBroker]. */
class BrokerClient(val broker: DebugHostBroker) {

    private val ids = AtomicLong()
    val events = CopyOnWriteArrayList<DebugBrokerEvent>()

    fun subscribe() = broker.subscribe { events += it }

    /** Sends a request and returns a queue that gets its response. zh-CN: 发送请求, 返回接收其应答的队列. */
    fun send(method: String, args: String? = null, session: Int = 1, client: String? = null): LinkedBlockingQueue<DebugBrokerResponse> {
        val box = LinkedBlockingQueue<DebugBrokerResponse>()
        broker.dispatch(DebugBrokerRequest(ids.incrementAndGet(), session, method, args, client)) { box.offer(it) }
        return box
    }

    fun call(method: String, args: String? = null, session: Int = 1, client: String? = null): DebugBrokerResponse =
        send(method, args, session, client).take(5_000)

    fun ok(method: String, args: String? = null, session: Int = 1, client: String? = null): JSONObject {
        val response = call(method, args, session, client)
        assertTrue("$method failed: ${response.errorCode}: ${response.errorMessage}", response.ok)
        return JSONObject(response.resultJson ?: "{}")
    }

    fun error(method: String, args: String? = null, session: Int = 1): String {
        val response = call(method, args, session)
        assertFalse("$method should fail but answered ${response.resultJson}", response.ok)
        return response.errorCode!!
    }

    fun eventsOf(type: String): List<DebugBrokerEvent> = events.filter { it.type == type }

}

fun LinkedBlockingQueue<DebugBrokerResponse>.take(timeoutMs: Long): DebugBrokerResponse =
    poll(timeoutMs, TimeUnit.MILLISECONDS) ?: run {
        fail("no response within $timeoutMs ms")
        throw AssertionError()
    }

/** A JSON object literal from pairs. zh-CN: 由键值对构造的 JSON 对象文本. */
fun json(vararg pairs: Pair<String, Any?>): String = JSONObject().apply { pairs.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }.toString()
