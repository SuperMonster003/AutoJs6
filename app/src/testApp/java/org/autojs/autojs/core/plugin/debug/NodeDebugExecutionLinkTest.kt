package org.autojs.autojs.core.plugin.debug

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.TimeUnit
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * A Node.js debug launch is an execution of the script execution service (3-Probe P2.6, Q79 B): the broker, the real
 * launcher and a simulated service, engine and bridge. The three links: a stop from the task list ends the target and the
 * frontend hears targetExited; DAP terminate takes the script off the task list; a stop from either side while the inspector
 * waits for a frontend cancels the wait once, without a second runtime run, also when it comes before the runtime registered
 * the execution.
 * zh-CN: Node.js 调试启动是脚本执行服务的一次执行 (3-Probe P2.6, Q79 B): 用 broker, 真实启动器与模拟的执行服务, 引擎, 桥接验证三条联动:
 * 从任务列表停止使目标结束且前端收到 targetExited; DAP terminate 使脚本从任务列表消失; Inspector 等待前端期间从任一侧停止都只取消一次等待,
 * 不再次运行运行时, 停止早于运行时登记执行时也如此.
 */
class NodeDebugExecutionLinkTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val backend = FakeDebugBrokerBackend()
    private val brokers = ArrayList<DebugHostBroker>()

    @After
    fun tearDown() = brokers.forEach { it.destroy("test end") }

    private fun client(executions: SimulatedNodeExecutions): BrokerClient {
        val launcher = BridgeDebugNodeLauncher({ folder.root }, executions, pollMs = 20L)
        val broker = DebugHostBroker(backend, 6641, "6.8.1", launcher, { C.DEFAULT_RELAY_PORT }, { C.ENGINE_NODE }, DebugBrokerExecutors.newExecutor(), { 1_000L })
        brokers += broker
        return BrokerClient(broker).also { it.subscribe() }
    }

    private fun launch(client: BrokerClient): JSONObject = client.ok(C.METHOD_TARGET_LAUNCH, json(F.CONTENT to "debugger\n", F.NAME to "probe.js", F.ENGINE to C.ENGINE_NODE))

    @Test
    fun aStopFromTheTaskListEndsTheTargetAndTheFrontendHearsIt() {
        val executions = SimulatedNodeExecutions(result = null)
        val client = client(executions)
        val result = launch(client)
        assertEquals("node:1", result.getJSONObject(F.TARGET).getString(F.TARGET_ID))
        val executionId = result.getJSONObject(F.NODE).getString(F.EXECUTION_ID)
        // Listed among the running scripts while it waits for a frontend. zh-CN: 等待前端期间列在运行中脚本里.
        val listed = executions.running.values.single()
        assertEquals(executionId, listed.launch.executionId)
        // The text runs as a file of its name (Q138 A). zh-CN: 文本以同名文件运行 (Q138 A).
        val start = executions.starts.single() as BridgeDebugNodeLauncher.Start.Script
        assertEquals("probe.js", start.file.name)
        assertEquals(folder.root.canonicalFile, start.workingDirectory.parentFile)
        assertTrue(start.temporary)

        assertTrue(executions.stop(listed.id))
        awaitCondition { client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).isNotEmpty() }
        val exited = client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).single()
        assertEquals("node:1", exited.targetId)
        assertTrue(JSONObject(exited.bodyJson).getString(F.ERROR).contains("cancelled"))
        awaitCondition { client.ok(C.METHOD_TARGETS_LIST).getJSONArray(F.TARGETS).length() == 0 }
        // The engine thread is removed from the task list after it told the end (as RunnableScriptExecution).
        // zh-CN: 引擎线程告知结束之后才从任务列表移除 (与 RunnableScriptExecution 一致).
        awaitCondition { executions.running.isEmpty() }
        assertEquals(listOf(executionId), executions.bridgeCancels)
        assertEquals(1, executions.runtimeRuns.get())
    }

    @Test
    fun dapTerminateTakesTheScriptOffTheTaskList() {
        val executions = SimulatedNodeExecutions(result = null)
        val client = client(executions)
        val executionId = launch(client).getJSONObject(F.NODE).getString(F.EXECUTION_ID)
        assertEquals(1, executions.running.size)

        client.ok(C.METHOD_TARGET_TERMINATE, json(F.TARGET_ID to "node:1"))
        awaitCondition { executions.running.isEmpty() }
        awaitCondition { client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).isNotEmpty() }
        assertTrue(JSONObject(client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).single().bodyJson).getString(F.ERROR).contains("cancelled"))
        assertEquals(listOf(executionId), executions.bridgeCancels)
        assertEquals(1, executions.runtimeRuns.get())
        assertEquals(1, executions.starts.size)
    }

    @Test
    fun aStopBeforeTheEngineReachedTheRuntimeNeverRunsIt() {
        val executions = SimulatedNodeExecutions(result = null)
        executions.hold = SimulatedNodeExecutions.Hold.BEFORE_STOP_CHECK
        val client = client(executions)
        val pending = client.send(C.METHOD_TARGET_LAUNCH, json(F.CONTENT to "debugger\n", F.ENGINE to C.ENGINE_NODE))
        assertTrue(executions.held.await(5, TimeUnit.SECONDS))
        // The engine has not called the runtime yet: the stop only marks the launch. zh-CN: 引擎尚未调用运行时: 停止只标记启动.
        assertTrue(executions.stop(executions.running.values.single().id))
        executions.release.countDown()

        val answer = pending.take(5_000)
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, answer.errorCode)
        assertTrue(answer.errorMessage!!.contains(BridgeDebugNodeLauncher.MESSAGE_STOPPED))
        awaitCondition { executions.running.isEmpty() }
        assertTrue(client.events.isEmpty())
        assertEquals(0, executions.runtimeRuns.get())
        assertTrue(executions.bridgeCancels.isEmpty())
    }

    @Test
    fun aStopBeforeTheBridgeRegisteredTheLaunchCancelsAtTheInspectorWaiting() {
        val executions = SimulatedNodeExecutions(result = null)
        executions.hold = SimulatedNodeExecutions.Hold.BEFORE_REGISTRATION
        val client = client(executions)
        val pending = client.send(C.METHOD_TARGET_LAUNCH, json(F.CONTENT to "debugger\n", F.ENGINE to C.ENGINE_NODE))
        assertTrue(executions.held.await(5, TimeUnit.SECONDS))
        val listed = executions.running.values.single()
        val executionId = listed.launch.executionId
        // The bridge does not know the id yet: the cancel of forceStop misses. zh-CN: 桥接还不认识该 id: forceStop 的取消落空.
        assertTrue(executions.stop(listed.id))
        assertEquals(listOf(executionId), executions.bridgeCancels)
        executions.release.countDown()

        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, pending.take(5_000).errorCode)
        awaitCondition { executions.running.isEmpty() }
        // The inspector waiting saw the stop and cancelled once more, now effective; no waiting reached the broker and the
        // runtime ran once. zh-CN: Inspector 等待时发现已停止并再次取消 (此次生效); 没有等待到达 broker, 运行时只运行一次.
        assertEquals(listOf(executionId, executionId), executions.bridgeCancels)
        assertEquals(1, executions.runtimeRuns.get())
        assertTrue(client.events.isEmpty())
    }

    @Test
    fun aLaunchNobodyStopsEndsWithTheScript() {
        val executions = SimulatedNodeExecutions()
        val client = client(executions)
        launch(client)
        awaitCondition { client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).isNotEmpty() }
        assertEquals(0, JSONObject(client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).single().bodyJson).getInt(F.EXIT_CODE))
        awaitCondition { executions.running.isEmpty() }
        assertTrue(executions.bridgeCancels.isEmpty())
        assertFalse(executions.launches.single().isStopRequested)
    }

    private fun awaitCondition(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("condition not met within 5 s")
            Thread.sleep(10)
        }
    }

}
