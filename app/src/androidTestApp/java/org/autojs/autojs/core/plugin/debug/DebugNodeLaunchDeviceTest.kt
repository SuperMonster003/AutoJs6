package org.autojs.autojs.core.plugin.debug

import android.content.Context
import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * `target.launch` with engine `node` against the installed Node.js runtime plugin (3-Probe P2.6), through the broker that
 * [DebugAdapterSessionController.defaultBroker] builds. Driven by `tools/debug/node_debug_launch_check.py`, which picks the case
 * with `-e autojs.debugNode.expect too_old|port`: `too_old` expects an older plugin to answer engine_unavailable "too old";
 * `port` expects the launch answer with the inspector port, publishes the port as an instrumentation status, and waits until
 * a CDP client on the computer (over `adb forward`) has released the launch and the script has ended. Only the port, ids and
 * codes are reported; the script text and its output are not logged.
 * zh-CN: 针对已安装的 Node.js 运行时插件测试引擎为 `node` 的 `target.launch` (3-Probe P2.6), 经由
 * [DebugAdapterSessionController.defaultBroker] 构建的 broker. 由 `tools/debug/node_debug_launch_check.py` 驱动, 以
 * `-e autojs.debugNode.expect too_old|port` 选择用例: `too_old` 期望旧版插件答 engine_unavailable "版本过低"; `port` 期望启动应答带
 * Inspector 端口, 把端口作为 instrumentation 状态发布, 然后等电脑上的 CDP 客户端 (经 `adb forward`) 放行启动并等脚本结束. 只报告端口,
 * id 与错误码, 不记录脚本文本与输出.
 */
class DebugNodeLaunchDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private var stub: DebugHostBrokerStub? = null
    private val events = CopyOnWriteArrayList<DebugBrokerEvent>()
    private val requestIds = AtomicLong()

    @After
    fun tearDown() {
        stub?.broker?.destroy("test_end")
    }

    @Test
    fun anOlderPluginAnswersEngineUnavailableTooOld() {
        requireCase(CASE_TOO_OLD)
        val broker = openBroker()
        assertTrue("node_launch must be advertised", C.FEATURE_NODE_LAUNCH in broker.info().features)
        val response = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(), LAUNCH_ANSWER_TIMEOUT_MS)
        assertFalse("an older plugin must refuse the debug launch", response.ok)
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, response.errorCode)
        assertTrue("message: ${response.errorMessage?.take(160)}", response.errorMessage.orEmpty().startsWith(DebugNodeLaunchErrors.MESSAGE_TOO_OLD))
        assertTrue(response.errorMessage.orEmpty().contains(DebugNodeLaunchErrors.DEBUG_LAUNCH_UNSUPPORTED))
        report("debugNodeResult", "too_old code=${response.errorCode}")
    }

    @Test
    fun aDebugLaunchAnnouncesItsPortAndEndsAfterTheFrontendReleasesIt() {
        requireCase(CASE_PORT)
        val broker = openBroker()
        val startedAt = System.currentTimeMillis()
        val response = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(), LAUNCH_ANSWER_TIMEOUT_MS)
        assertTrue("launch failed: ${response.errorCode} ${response.errorMessage?.take(160)}", response.ok)
        val result = JSONObject(response.resultJson!!)
        assertEquals(C.PROTOCOL_CDP, result.getString(F.PROTOCOL))
        assertEquals(RELAY_PORT, result.getInt(F.RELAY_PORT))
        val targetId = result.getJSONObject(F.TARGET).getString(F.TARGET_ID)
        assertTrue(targetId, targetId.startsWith("node:"))
        val node = result.getJSONObject(F.NODE)
        val port = node.getInt(F.INSPECTOR_PORT)
        assertTrue("port $port", port in 1..65_535)
        assertEquals("127.0.0.1", node.getString(F.INSPECTOR_HOST))
        assertTrue(node.getString(F.EXECUTION_ID).startsWith(BridgeDebugNodeLauncher.EXECUTION_PREFIX))
        assertTrue(node.getLong(F.INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS) > 0)
        // The computer side reads this status, forwards the port and attaches.
        // zh-CN: 电脑端读取这条状态, 转发端口并附加.
        report("debugNodePort", port.toString())
        report("debugNodeAnsweredMs", (System.currentTimeMillis() - startedAt).toString())

        val started = awaitEvent(C.DEBUG_EVENT_TARGET_STARTED, targetId, EVENT_TIMEOUT_MS)
        assertNotNull("no targetStarted for $targetId", started)
        val exited = awaitEvent(C.DEBUG_EVENT_TARGET_EXITED, targetId, EXIT_TIMEOUT_MS)
        assertNotNull("no targetExited for $targetId within ${EXIT_TIMEOUT_MS} ms", exited)
        val body = JSONObject(exited!!.bodyJson)
        assertNull("error: ${body.optString(F.ERROR).take(160)}", body.opt(F.ERROR))
        assertEquals(0, body.optInt(F.EXIT_CODE, -1))
        val list = JSONObject(call(broker, C.METHOD_TARGETS_LIST, "{}", EVENT_TIMEOUT_MS).resultJson!!)
        assertFalse("an ended Node.js launch is not listed", list.toString().contains(targetId))
        val sequences = events.map { it.sequence }
        assertEquals((1L..sequences.size).toList(), sequences)
        report("debugNodeResult", "ended exitCode=0 elapsedMs=${System.currentTimeMillis() - startedAt}")
    }

    private fun requireCase(case: String) {
        assumeTrue(
            "run through tools/debug/node_debug_launch_check.py (-e $ARG_EXPECT $case)",
            InstrumentationRegistry.getArguments().getString(ARG_EXPECT) == case,
        )
    }

    private fun openBroker(): DebugHostBroker {
        val created = DebugAdapterSessionController.defaultBroker(context, { RELAY_PORT }, Process.myUid())
        stub = created
        created.broker.subscribe { events += it }
        return created.broker
    }

    private fun launchArguments(): String = JSONObject()
        .put(F.CONTENT, SCRIPT)
        .put(F.NAME, SCRIPT_NAME)
        .put(F.ENGINE, C.ENGINE_NODE)
        .put(F.STOP_ON_ENTRY, true)
        .toString()

    private fun call(broker: DebugHostBroker, method: String, arguments: String, timeoutMs: Long): DebugBrokerResponse {
        val answers = LinkedBlockingQueue<DebugBrokerResponse>()
        broker.dispatch(DebugBrokerRequest(requestIds.incrementAndGet(), SESSION_ID, method, arguments, CLIENT_NAME)) { answers.put(it) }
        return answers.poll(timeoutMs, TimeUnit.MILLISECONDS) ?: throw AssertionError("$method did not answer within $timeoutMs ms")
    }

    private fun awaitEvent(type: String, targetId: String, timeoutMs: Long): DebugBrokerEvent? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            events.firstOrNull { it.type == type && it.targetId == targetId }?.let { return it }
            Thread.sleep(50)
        }
        return null
    }

    private fun report(key: String, value: String) {
        Log.i(TAG, "$key=$value")
        InstrumentationRegistry.getInstrumentation().sendStatus(STATUS_CODE, Bundle().apply { putString(key, value) })
    }

    private companion object {
        const val TAG = "DebugNodeLaunch"
        const val ARG_EXPECT = "autojs.debugNode.expect"
        const val CASE_TOO_OLD = "too_old"
        const val CASE_PORT = "port"
        const val STATUS_CODE = 2
        const val SESSION_ID = 1
        const val RELAY_PORT = 9672
        const val CLIENT_NAME = "node-launch-device-test"
        const val SCRIPT_NAME = "probe-node-launch.js"
        const val LAUNCH_ANSWER_TIMEOUT_MS = 60_000L
        const val EVENT_TIMEOUT_MS = 10_000L
        const val EXIT_TIMEOUT_MS = 120_000L

        // "Break on start" stops on line 0; the client then breaks on line 2 and reads b (42) on that frame without printing it.
        // zh-CN: "Break on start" 停在第 0 行; 客户端随后在第 2 行断下, 在该帧上读取 b (42), 不打印.
        val SCRIPT = listOf(
            "const a = 20;",
            "const b = a + 22;",
            "console.log('probe-node-sum=' + b);",
        ).joinToString("\n", postfix = "\n")
    }
}
