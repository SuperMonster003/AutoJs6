package org.autojs.autojs.core.plugin.debug

import android.content.Context
import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * Child scripts through the broker over the real debug core (3-Probe P2.2 with P1.7, debug-core-interfaces 9.5): a launched
 * parent starts a child with `engines.execScriptFile`. By default the child joins the session of the parent, keeps the
 * breakpoints set before it started and stops at one of them as its own target; with `childSessions` it is held, announced
 * with childTargetStarted, and another broker session attaches to it by target id. Uses the broker that
 * [DebugAdapterSessionController.defaultBroker] builds, no plugin.
 * zh-CN: 基于真实调试核心, 经 broker 验证子脚本 (3-Probe P2.2 配合 P1.7, debug-core-interfaces 9.5): 启动的父脚本以 `engines.execScriptFile`
 * 启动子脚本. 默认情况下子脚本并入父脚本的会话, 保留启动前设置的断点, 并作为独立目标停在断点上; 指定 `childSessions` 时子脚本被持有, 以
 * childTargetStarted 宣告, 由另一个 broker 会话按目标 id 附加. 使用 [DebugAdapterSessionController.defaultBroker] 构建的 broker, 不需要插件.
 */
class DebugChildScriptBrokerDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val dir by lazy { File(context.filesDir, "p2b-debug").apply { mkdirs() } }
    private val properties = LinkedHashSet<String>()
    private var stub: DebugHostBrokerStub? = null
    private val events = CopyOnWriteArrayList<DebugBrokerEvent>()
    private val requestIds = AtomicLong()

    @After
    fun tearDown() {
        stub?.broker?.destroy("test_end")
        properties.forEach { System.clearProperty(it) }
        dir.deleteRecursively()
    }

    @Test
    fun aJoinedChildStopsAtABreakpointSetBeforeItStarted() {
        val done = key("joined")
        val child = file("p2b-child.js", "var c = 1;\nc++;\njava.lang.System.setProperty('$done', String(c));\n")
        val parent = file("p2b-parent.js", "engines.execScriptFile('${child.absolutePath}');\n")
        val broker = openBroker()
        assertTrue(C.FEATURE_CHILD_SESSIONS in broker.info().features)

        val parentId = ok(broker, C.METHOD_TARGET_LAUNCH, JSONObject().put(F.PROGRAM, parent.absolutePath)).getJSONObject(F.TARGET).getString(F.TARGET_ID)
        val breakpoint = ok(broker, C.METHOD_BREAKPOINTS_SET, breakpointArguments(child)).getJSONArray(F.BREAKPOINTS).getJSONObject(0)
        val breakpointId = breakpoint.getInt(F.ID)
        ok(broker, C.METHOD_TARGET_CONFIGURATION_DONE, JSONObject())

        val started = awaitEvent(C.DEBUG_EVENT_TARGET_STARTED) { JSONObject(it.bodyJson).getJSONObject(F.TARGET).optString(F.PARENT_TARGET_ID) == parentId }
        val childId = started.targetId!!
        assertEquals(SESSION, started.sessionId)
        val stopped = awaitEvent(C.DEBUG_EVENT_STOPPED) { it.targetId == childId }
        val body = JSONObject(stopped.bodyJson)
        assertEquals(C.STOP_REASON_BREAKPOINT, body.getString(F.REASON))
        assertEquals(JSONArray().put(breakpointId).toString(), body.getJSONArray(F.HIT_BREAKPOINT_IDS).toString())
        assertNull(System.getProperty(done))

        val threadId = body.getInt(F.THREAD_ID)
        val threads = ok(broker, C.METHOD_THREADS_LIST, JSONObject()).getJSONArray(F.THREADS)
        val thread = (0 until threads.length()).map { threads.getJSONObject(it) }.first { it.getInt(F.THREAD_ID) == threadId }
        assertEquals(childId, thread.getString(F.TARGET_ID))
        assertTrue(thread.getString(F.NAME), thread.getString(F.NAME).startsWith("p2b-child.js / "))
        val top = ok(broker, C.METHOD_STACK_FRAMES, JSONObject().put(F.THREAD_ID, threadId)).getJSONArray(F.STACK_FRAMES).getJSONObject(0)
        assertEquals(2, top.getInt(F.LINE))

        ok(broker, C.METHOD_THREAD_CONTINUE, JSONObject().put(F.THREAD_ID, threadId))
        assertEquals("2", awaitProperty(done))
        assertNotNull(awaitEvent(C.DEBUG_EVENT_TARGET_EXITED) { it.targetId == childId })
        assertSequences()
    }

    @Test
    fun aHeldChildIsAnnouncedAndAttachedByAnotherSession() {
        val done = key("held")
        val child = file("p2b-held-child.js", "var c = 1;\nc++;\njava.lang.System.setProperty('$done', String(c));\n")
        // The parent waits for the child: a held child starts as soon as its parent ends (DebugSession.ended).
        // zh-CN: 父脚本等待子脚本: 父目标一结束, 持有中的子目标就开始运行 (DebugSession.ended).
        val parent = file(
            "p2b-held-parent.js",
            "engines.execScriptFile('${child.absolutePath}');\n" +
                "var t = Date.now();\n" +
                "while (!java.lang.System.getProperty('$done') && Date.now() - t < 20000) sleep(50);\n",
        )
        val broker = openBroker()

        val launch = JSONObject().put(F.PROGRAM, parent.absolutePath).put(F.CHILD_SESSIONS, true)
        val parentId = ok(broker, C.METHOD_TARGET_LAUNCH, launch).getJSONObject(F.TARGET).getString(F.TARGET_ID)
        ok(broker, C.METHOD_TARGET_CONFIGURATION_DONE, JSONObject())

        val announced = awaitEvent(C.DEBUG_EVENT_CHILD_TARGET_STARTED) { true }
        assertEquals(SESSION, announced.sessionId)
        val target = JSONObject(announced.bodyJson).getJSONObject(F.TARGET)
        assertEquals(parentId, target.getString(F.PARENT_TARGET_ID))
        assertEquals(C.TARGET_STATE_HELD, target.getString(F.STATE))
        assertEquals(C.HOLD_REASON_CHILD, target.getString(F.HOLD_REASON))
        val childId = announced.targetId!!
        // Held, so not one line has run. zh-CN: 被持有, 所以一行也没运行.
        Thread.sleep(300)
        assertNull(System.getProperty(done))

        // A child DAP session: attach by id, set its breakpoint, then end its configuration. zh-CN: 子 DAP 会话: 按 id 附加, 设断点, 然后结束配置.
        ok(broker, C.METHOD_TARGET_ATTACH, JSONObject().put(F.TARGET_ID, childId), CHILD_SESSION)
        val breakpointId = ok(broker, C.METHOD_BREAKPOINTS_SET, breakpointArguments(child), CHILD_SESSION).getJSONArray(F.BREAKPOINTS).getJSONObject(0).getInt(F.ID)
        ok(broker, C.METHOD_TARGET_CONFIGURATION_DONE, JSONObject(), CHILD_SESSION)

        val stopped = awaitEvent(C.DEBUG_EVENT_STOPPED) { it.targetId == childId }
        assertEquals(CHILD_SESSION, stopped.sessionId)
        val body = JSONObject(stopped.bodyJson)
        assertEquals(JSONArray().put(breakpointId).toString(), body.getJSONArray(F.HIT_BREAKPOINT_IDS).toString())
        ok(broker, C.METHOD_THREAD_CONTINUE, JSONObject().put(F.THREAD_ID, body.getInt(F.THREAD_ID)), CHILD_SESSION)
        assertEquals("2", awaitProperty(done))
        assertSequences()
    }

    private fun openBroker(): DebugHostBroker {
        val created = DebugAdapterSessionController.defaultBroker(context, { RELAY_PORT }, Process.myUid())
        stub = created
        created.broker.subscribe { events += it }
        return created.broker
    }

    private fun key(name: String) = "aj6.p2b.$name".also {
        properties += it
        System.clearProperty(it)
    }

    private fun file(name: String, text: String) = File(dir, name).apply { writeText(text) }

    private fun breakpointArguments(script: File) = JSONObject()
        .put(F.SOURCE, JSONObject().put(F.PATH, script.absolutePath))
        .put(F.BREAKPOINTS, JSONArray().put(JSONObject().put(F.LINE, 2)))

    private fun ok(broker: DebugHostBroker, method: String, arguments: JSONObject, session: Int = SESSION): JSONObject {
        val answers = LinkedBlockingQueue<DebugBrokerResponse>()
        broker.dispatch(DebugBrokerRequest(requestIds.incrementAndGet(), session, method, arguments.toString(), CLIENT_NAME)) { answers.put(it) }
        val response = answers.poll(ANSWER_TIMEOUT_MS, TimeUnit.MILLISECONDS) ?: throw AssertionError("$method did not answer within $ANSWER_TIMEOUT_MS ms")
        assertTrue("$method: ${response.errorCode} ${response.errorMessage?.take(160)}", response.ok)
        return JSONObject(response.resultJson ?: "{}")
    }

    private fun awaitEvent(type: String, predicate: (DebugBrokerEvent) -> Boolean): DebugBrokerEvent {
        val deadline = System.currentTimeMillis() + EVENT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            events.firstOrNull { it.type == type && predicate(it) }?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("no $type within $EVENT_TIMEOUT_MS ms; seen ${events.map { it.type }.distinct()}")
    }

    private fun awaitProperty(key: String): String {
        val deadline = System.currentTimeMillis() + EVENT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            System.getProperty(key)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("$key was not set within $EVENT_TIMEOUT_MS ms")
    }

    private fun assertSequences() {
        val sequences = events.map { it.sequence }
        assertEquals((1L..sequences.size).toList(), sequences)
    }

    private companion object {
        const val SESSION = 1
        const val CHILD_SESSION = 2
        const val RELAY_PORT = 9672
        const val CLIENT_NAME = "child-script-device-test"
        const val ANSWER_TIMEOUT_MS = 15_000L
        const val EVENT_TIMEOUT_MS = 20_000L
    }
}
