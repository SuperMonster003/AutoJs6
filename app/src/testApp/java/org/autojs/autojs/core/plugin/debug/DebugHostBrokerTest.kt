package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.DataBreakpointHit
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointProblem
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugExternalParent
import org.autojs.autojs.core.debug.DebugSourceInfo
import org.autojs.autojs.core.debug.DebugSourceKind
import org.autojs.autojs.core.debug.DebugSourceOrigin
import org.autojs.autojs.core.debug.ExceptionFilter
import org.autojs.autojs.core.debug.OutputCategory
import org.autojs.autojs.core.debug.OutputLevel
import org.autojs.autojs.core.debug.StopReason
import org.autojs.autojs.runtime.exception.ScriptCompilationDiagnostic
import org.autojs.autojs.runtime.exception.ScriptCompilationDiagnosticSeverity
import org.autojs.autojs.runtime.exception.ScriptCompilationException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * Method mapping, identifiers, limits and events of [DebugHostBroker] over a fake core (3-Probe P2.2, T87 - T91).
 * zh-CN: 基于假核心验证 [DebugHostBroker] 的方法映射, 标识符, 上限与事件 (3-Probe P2.2, T87 - T91).
 */
class DebugHostBrokerTest {

    private val backend = FakeDebugBrokerBackend()
    private val brokers = ArrayList<DebugHostBroker>()

    private fun broker(
        launcher: DebugNodeLauncher? = null,
        engineOf: (DebugBrokerProgram) -> String = { C.ENGINE_RHINO },
        direct: Boolean = true,
    ): BrokerClient {
        val executor = if (direct) DirectExecutorService() else DebugBrokerExecutors.newExecutor()
        val broker = DebugHostBroker(backend, 6641, "6.8.1", launcher, { C.DEFAULT_RELAY_PORT }, engineOf, executor, { 1_000L })
        brokers += broker
        return BrokerClient(broker)
    }

    @After
    fun tearDown() = brokers.forEach { it.destroy("test end") }

    private val main = "/storage/emulated/0/Scripts/main.js"

    private fun attached(client: BrokerClient, executionId: Int = 1, session: Int = 1): FakeControl {
        val target = backend.all[executionId] ?: backend.start(executionId, main)
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:$executionId"), session)
        return target.control!!
    }

    // ------------------------------------------------------------ info and dispatch

    @Test
    fun infoServesEveryMethodButTheReservedOnes() {
        val info = broker().broker.info()
        assertEquals(C.METHODS - C.RESERVED_METHODS, info.methods.toSet())
        assertEquals(info.methods.size, info.methods.toSet().size)
        assertEquals(listOf(C.ENGINE_RHINO), info.engines)
        assertTrue(C.FEATURES.containsAll(info.features))
        assertFalse(C.FEATURE_NODE_LAUNCH in info.features)
        assertFalse(C.FEATURE_UI_THREAD_PAUSE in info.features)
        assertFalse(C.FEATURE_CHILD_SESSIONS in info.features)
        assertFalse(C.FEATURE_DATA_BREAKPOINTS in info.features)
        assertEquals(C.EXCEPTION_FILTERS, info.exceptionFilters.toSet())
        assertEquals(C.EVALUATE_CONTEXTS, info.evaluateContexts.toSet())
        assertEquals(C.CONTRACT_VERSION, info.contractVersion)

        val withNode = broker(launcher = FakeNodeLauncher { _, _ -> DebugNodeOutcome(true) }).broker.info()
        assertEquals(listOf(C.ENGINE_RHINO, C.ENGINE_NODE), withNode.engines)
        assertTrue(C.FEATURE_NODE_LAUNCH in withNode.features)
    }

    @Test
    fun reservedAndUnknownMethodsAreUnsupported() {
        val client = broker()
        assertEquals(C.DEBUG_ERROR_UNSUPPORTED_METHOD, client.error(C.METHOD_BREAKPOINTS_DATA_INFO))
        assertEquals(C.DEBUG_ERROR_UNSUPPORTED_METHOD, client.error(C.METHOD_BREAKPOINTS_SET_DATA))
        assertEquals(C.DEBUG_ERROR_UNSUPPORTED_METHOD, client.error("debugger.magic"))
    }

    @Test
    fun malformedArgumentsAreInvalid() {
        val client = broker()
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_ATTACH, "{not json"))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to 7)))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_ATTACH, json(F.WAIT_FOR_TARGET to "yes")))
    }

    @Test
    fun argumentsOverThePayloadLimitAreRefused() {
        val client = broker()
        val big = "{\"x\":\"" + "a".repeat(C.MAX_PAYLOAD_BYTES) + "\"}"
        assertEquals(C.DEBUG_ERROR_PAYLOAD_TOO_LARGE, client.error(C.METHOD_TARGETS_LIST, big))
    }

    // ------------------------------------------------------------ targets

    @Test
    fun targetsListUsesRhinoIdsOldestFirst() {
        backend.start(3, "/storage/emulated/0/Scripts/b.js", startTime = 30)
        backend.start(2, "\$remote/a.js", startTime = 20)
        val client = broker()
        val targets = client.ok(C.METHOD_TARGETS_LIST).getJSONArray(F.TARGETS)
        assertEquals(2, targets.length())
        val first = targets.getJSONObject(0)
        assertEquals("rhino:2", first.getString(F.TARGET_ID))
        assertEquals("a.js", first.getString(F.NAME))
        assertEquals(C.ENGINE_RHINO, first.getString(F.ENGINE))
        assertEquals(C.TARGET_STATE_RUNNING, first.getString(F.STATE))
        assertFalse(first.has(F.PROGRAM))
        assertFalse(first.has(F.CONTROLLER))
        val second = targets.getJSONObject(1)
        assertEquals("/storage/emulated/0/Scripts/b.js", second.getString(F.PROGRAM))

        attached(client, 3)
        val after = client.ok(C.METHOD_TARGETS_LIST).getJSONArray(F.TARGETS).getJSONObject(1)
        assertEquals(C.CONTROLLER_REMOTE, after.getString(F.CONTROLLER))
    }

    @Test
    fun attachPicksTargetsByIdOrName() {
        backend.start(1, main, startTime = 10)
        backend.start(2, main, startTime = 20)
        backend.start(3, "/storage/emulated/0/Scripts/other.js", startTime = 30)
        val client = broker()
        val byName = client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_NAME to "main.js")).getJSONObject(F.TARGET)
        assertEquals("rhino:2", byName.getString(F.TARGET_ID))
        val byPath = client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_NAME to "/sdcard/Scripts/main.js"), session = 2).getJSONObject(F.TARGET)
        assertEquals("rhino:1", byPath.getString(F.TARGET_ID))
        val newest = client.ok(C.METHOD_TARGET_ATTACH, session = 3).getJSONObject(F.TARGET)
        assertEquals("rhino:3", newest.getString(F.TARGET_ID))

        assertEquals(C.DEBUG_ERROR_NOT_ATTACHABLE, client.error(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "node:1"), session = 4))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_TARGET, client.error(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:99"), session = 4))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_TARGET, client.error(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "pid-1"), session = 4))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_TARGET, client.error(C.METHOD_TARGET_ATTACH, json(F.TARGET_NAME to "missing.js"), session = 4))
    }

    @Test
    fun aTargetHasOneController() {
        backend.start(1, main)
        val client = broker()
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1"), client = "VS Code")
        val response = client.call(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1"), session = 2)
        assertEquals(C.DEBUG_ERROR_ALREADY_CONTROLLED, response.errorCode)
        assertTrue(response.errorMessage!!.contains("VS Code"))
        assertEquals(C.DEBUG_ERROR_ALREADY_CONTROLLED, client.error(C.METHOD_TARGET_TERMINATE, json(F.TARGET_ID to "rhino:1"), session = 2))
    }

    @Test
    fun attachOptionsReachTheCore() {
        backend.start(1, main)
        val client = broker()
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1", F.STOP_ALL_THREADS to false, F.JUST_MY_CODE to false))
        val options = backend.all[1]!!.control!!.options
        assertFalse(options.stopAllThreads)
        assertFalse(options.justMyCode)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_ATTACH, json(F.UI_THREAD_PAUSE_TIMEOUT_MS to -1), session = 2))
    }

    @Test
    fun waitForTargetGetsTheNextMatchingStart() {
        val client = broker(direct = false)
        val pending = client.send(C.METHOD_TARGET_ATTACH, json(F.WAIT_FOR_TARGET to true, F.TARGET_NAME to "later.js", F.WAIT_TIMEOUT_MS to 5_000))
        awaitCondition { client.broker.waitingAttachCount == 1 }
        backend.start(4, "/storage/emulated/0/Scripts/other.js")
        backend.start(5, "/storage/emulated/0/Scripts/later.js")
        val response = pending.take(5_000)
        assertTrue(response.errorMessage, response.ok)
        assertEquals("rhino:5", JSONObject(response.resultJson!!).getJSONObject(F.TARGET).getString(F.TARGET_ID))
        assertEquals(0, client.broker.waitingAttachCount)

        val timeout = client.call(C.METHOD_TARGET_ATTACH, json(F.WAIT_FOR_TARGET to true, F.TARGET_NAME to "never.js", F.WAIT_TIMEOUT_MS to 50), session = 2)
        assertEquals(C.DEBUG_ERROR_WAIT_TIMEOUT, timeout.errorCode)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_ATTACH, json(F.WAIT_FOR_TARGET to true, F.WAIT_TIMEOUT_MS to -5), session = 2))
    }

    @Test
    fun closingTheSessionEndsItsWait() {
        val client = broker(direct = false)
        val pending = client.send(C.METHOD_TARGET_ATTACH, json(F.WAIT_FOR_TARGET to true, F.WAIT_TIMEOUT_MS to 5_000))
        awaitCondition { client.broker.waitingAttachCount == 1 }
        client.ok(C.METHOD_SESSION_CLOSE)
        assertEquals(C.DEBUG_ERROR_DETACHED, pending.take(5_000).errorCode)
    }

    @Test
    fun detachAndTerminate() {
        val client = broker()
        val control = attached(client, 1)
        backend.start(2, "/storage/emulated/0/Scripts/two.js")
        assertEquals(C.DEBUG_ERROR_DETACHED, client.error(C.METHOD_TARGET_DETACH, json(F.TARGET_ID to "rhino:2")))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_TARGET, client.error(C.METHOD_TARGET_DETACH, json(F.TARGET_ID to "rhino:9")))
        client.ok(C.METHOD_TARGET_DETACH, json(F.TARGET_ID to "rhino:1", F.TERMINATE_DEBUGGEE to true))
        assertFalse(control.active)
        assertEquals(listOf(1), backend.terminated)
        // Without a controlled target the session sees no threads. zh-CN: 没有受控目标时会话看不到线程.
        assertEquals(0, client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS).length())

        client.ok(C.METHOD_TARGET_TERMINATE, json(F.TARGET_ID to "rhino:2"))
        assertEquals(listOf(1, 2), backend.terminated)
        assertEquals(C.DEBUG_ERROR_NO_SUCH_TARGET, client.error(C.METHOD_TARGET_TERMINATE, json(F.TARGET_ID to "rhino:9")))

        val again = attached(client, 2)
        client.ok(C.METHOD_TARGET_DETACH)
        assertFalse(again.active)
    }

    // ------------------------------------------------------------ sessions and limits

    @Test
    fun sessionLimitAndClose() {
        backend.start(1, main)
        val client = broker()
        for (session in 1..C.MAX_SESSIONS) client.ok(C.METHOD_TARGETS_LIST, session = session)
        assertEquals(C.DEBUG_ERROR_TOO_MANY_SESSIONS, client.error(C.METHOD_TARGETS_LIST, session = 99))
        // Closing an unknown session takes no slot. zh-CN: 关闭未知会话不占槽位.
        client.ok(C.METHOD_SESSION_CLOSE, session = 98)
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1"), session = 1)
        val control = backend.all[1]!!.control!!
        client.ok(C.METHOD_SESSION_CLOSE, session = 1)
        assertFalse(control.active)
        client.ok(C.METHOD_TARGETS_LIST, session = 99)
        // The id of a closed session starts afresh. zh-CN: 已关闭会话的 id 重新开始.
        assertEquals(C.DEBUG_ERROR_TOO_MANY_SESSIONS, client.error(C.METHOD_TARGETS_LIST, session = 1))
    }

    @Test
    fun unansweredRequestsPerSessionAreLimited() {
        backend.start(1, main)
        val client = broker(direct = false)
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1"))
        val gate = CountDownLatch(1)
        val entered = CountDownLatch(1)
        backend.all[1]!!.control!!.evaluateHook = {
            entered.countDown()
            gate.await(5, TimeUnit.SECONDS)
        }
        val queued = ArrayList<java.util.concurrent.LinkedBlockingQueue<DebugBrokerResponse>>()
        queued += client.send(C.METHOD_EVALUATE, json(F.EXPRESSION to "1"))
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        repeat(C.MAX_CONCURRENT_CALLS_PER_SESSION - 1) { queued += client.send(C.METHOD_THREADS_LIST) }
        assertEquals(C.DEBUG_ERROR_TOO_MANY_CALLS, client.call(C.METHOD_THREADS_LIST).errorCode)
        // Another session is not affected. zh-CN: 其他会话不受影响.
        client.ok(C.METHOD_TARGETS_LIST, session = 2)
        gate.countDown()
        queued.forEach { assertTrue(it.take(5_000).ok) }
        client.ok(C.METHOD_THREADS_LIST)
    }

    // ------------------------------------------------------------ breakpoints and filters

    @Test
    fun breakpointsBelongToTheSession() {
        val client = broker()
        backend.start(1, main)
        val source = json(F.SOURCE to JSONObject().put(F.PATH, "/sdcard/Scripts/main.js"), F.BREAKPOINTS to JSONArray().put(JSONObject().put(F.LINE, 3)).put(JSONObject().put(F.LINE, 50)))
        val before = client.ok(C.METHOD_BREAKPOINTS_SET, source).getJSONArray(F.BREAKPOINTS)
        assertEquals(1, before.getJSONObject(0).getInt(F.ID))
        assertEquals(2, before.getJSONObject(1).getInt(F.ID))
        assertFalse(before.getJSONObject(0).getBoolean(F.VERIFIED))
        assertEquals(C.BREAKPOINT_REASON_PENDING, before.getJSONObject(0).getString(F.REASON))
        assertEquals(main, before.getJSONObject(0).getJSONObject(F.SOURCE).getString(F.PATH))

        val control = attached(client, 1)
        assertEquals(listOf(3, 50), control.breakpoints[main]!!.map { it.line })

        val after = client.ok(C.METHOD_BREAKPOINTS_SET, source).getJSONArray(F.BREAKPOINTS)
        val ok = after.getJSONObject(0)
        assertEquals(3, ok.getInt(F.ID))
        assertTrue(ok.getBoolean(F.VERIFIED))
        assertFalse(ok.has(F.REASON))
        val failed = after.getJSONObject(1)
        assertFalse(failed.getBoolean(F.VERIFIED))
        assertEquals(C.BREAKPOINT_REASON_FAILED, failed.getString(F.REASON))
        assertEquals("no_code", failed.getString(F.MESSAGE))

        // Another session numbers its own breakpoints. zh-CN: 另一个会话自行编号.
        val other = client.ok(C.METHOD_BREAKPOINTS_SET, source, session = 2).getJSONArray(F.BREAKPOINTS)
        assertEquals(1, other.getJSONObject(0).getInt(F.ID))

        client.subscribe()
        val coreId = control.nextBreakpointId - 2
        backend.all[1]!!.emit(DebugEvent.Stopped(1, 1, StopReason.BREAKPOINT, main, 3, true, listOf(coreId)))
        val stopped = JSONObject(client.eventsOf(C.DEBUG_EVENT_STOPPED).single().bodyJson)
        assertEquals(JSONArray().put(3).toString(), stopped.getJSONArray(F.HIT_BREAKPOINT_IDS).toString())

        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_BREAKPOINTS_SET, json(F.SOURCE to main, F.BREAKPOINTS to JSONArray().put(JSONObject().put(F.LINE, 0)))))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_SOURCE, client.error(C.METHOD_BREAKPOINTS_SET, json(F.SOURCE to JSONObject().put(F.SOURCE_REFERENCE, 77))))
        val locations = client.ok(C.METHOD_BREAKPOINTS_LOCATIONS, json(F.SOURCE to main, F.LINE to 19, F.END_LINE to 22)).getJSONArray(F.BREAKPOINTS)
        assertEquals(2, locations.length())
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_BREAKPOINTS_LOCATIONS, json(F.SOURCE to main, F.LINE to 5, F.END_LINE to 4)))
    }

    @Test
    fun dataBreakpointsAreServedWhenTheBackendSupportsThem() {
        backend.supportsDataBreakpoints = true
        val client = broker()
        val info = client.broker.info()
        assertEquals(C.METHODS, info.methods.toSet())
        assertTrue(C.FEATURE_DATA_BREAKPOINTS in info.features)
        val control = attached(client, 1)
        val threadId = client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS).getJSONObject(0).getInt(F.THREAD_ID)
        val frameId = client.ok(C.METHOD_STACK_FRAMES, json(F.THREAD_ID to threadId)).getJSONArray(F.STACK_FRAMES).getJSONObject(0).getInt(F.ID)
        val locals = client.ok(C.METHOD_STACK_SCOPES, json(F.FRAME_ID to frameId)).getJSONArray(F.SCOPES).getJSONObject(0).getInt(F.VARIABLES_REFERENCE)
        val o = client.ok(C.METHOD_VARIABLES_LIST, json(F.VARIABLES_REFERENCE to locals)).getJSONArray(F.VARIABLES).getJSONObject(1).getInt(F.VARIABLES_REFERENCE)

        val x = client.ok(C.METHOD_BREAKPOINTS_DATA_INFO, json(F.VARIABLES_REFERENCE to o, F.NAME to "x"))
        val dataId = x.getString(F.DATA_ID)
        assertEquals("1/data-1", dataId)
        assertEquals("o.x", x.getString(F.DESCRIPTION))
        assertEquals(JSONArray().put(C.DATA_ACCESS_TYPE_WRITE).toString(), x.getJSONArray(F.ACCESS_TYPES).toString())
        assertFalse(x.has(F.REASON))
        val g = client.ok(C.METHOD_BREAKPOINTS_DATA_INFO, json(F.VARIABLES_REFERENCE to o, F.NAME to "g"))
        assertTrue(g.isNull(F.DATA_ID))
        assertEquals("Cannot watch o.g: it is an accessor property", g.getString(F.DESCRIPTION))
        assertEquals(0, g.getJSONArray(F.ACCESS_TYPES).length())
        assertEquals("accessor", g.getString(F.REASON))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_BREAKPOINTS_DATA_INFO, json(F.VARIABLES_REFERENCE to o)))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_BREAKPOINTS_DATA_INFO, json(F.VARIABLES_REFERENCE to o, F.NAME to "")))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_REFERENCE, client.error(C.METHOD_BREAKPOINTS_DATA_INFO, json(F.VARIABLES_REFERENCE to 4040, F.NAME to "x")))

        fun item(dataId: String, accessType: String? = null) = JSONObject().put(F.DATA_ID, dataId).putOpt(F.ACCESS_TYPE, accessType)
        val list = JSONArray().put(item(dataId).put(F.CONDITION, "\$newValue > 1").put(F.HIT_CONDITION, " ")).put(item(dataId, C.DATA_ACCESS_TYPE_READ)).put(item("9/data-1")).put(item("junk"))
        val set = client.ok(C.METHOD_BREAKPOINTS_SET_DATA, json(F.BREAKPOINTS to list)).getJSONArray(F.BREAKPOINTS)
        assertEquals(listOf(1, 2, 3, 4), (0 until set.length()).map { set.getJSONObject(it).getInt(F.ID) })
        assertTrue(set.getJSONObject(0).getBoolean(F.VERIFIED))
        assertFalse(set.getJSONObject(0).has(F.REASON))
        assertEquals(listOf("unsupported_access_type", "unknown_data_id", "unknown_data_id"), (1..3).map { set.getJSONObject(it).getString(F.MESSAGE) })
        assertTrue((1..3).all { !set.getJSONObject(it).getBoolean(F.VERIFIED) && set.getJSONObject(it).getString(F.REASON) == C.BREAKPOINT_REASON_FAILED })
        // Only the items of this target reach it, with the dataId of the core. zh-CN: 只有本目标的项到达它, 带核心的 dataId.
        val requests = control.dataRequests.single()
        assertEquals(listOf("data-1", "data-1"), requests.map { it.dataId })
        assertEquals("\$newValue > 1", requests[0].condition)
        assertNull(requests[0].hitCondition)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_BREAKPOINTS_SET_DATA, json(F.BREAKPOINTS to JSONArray().put(item(dataId, "always")))))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_BREAKPOINTS_SET_DATA, json(F.BREAKPOINTS to JSONArray().put(JSONObject()))))

        client.subscribe()
        val coreId = control.nextBreakpointId - 2
        val target = backend.all[1]!!
        target.emit(DebugEvent.Stopped(1, 1, StopReason.BREAKPOINT, main, 5, true, listOf(coreId), dataBreakpoint = DataBreakpointHit(listOf(coreId), "o.x", "7", main, 4, 1)))
        target.emit(DebugEvent.Stopped(1, 1, StopReason.BREAKPOINT, main, 5, true, listOf(coreId), dataBreakpoint = DataBreakpointHit(listOf(coreId), "o.x", "9", "/sdcard/lib.js", 2, 3)))
        val stops = client.eventsOf(C.DEBUG_EVENT_STOPPED).map { JSONObject(it.bodyJson) }
        assertEquals(C.STOP_REASON_DATA_BREAKPOINT, stops[0].getString(F.REASON))
        assertEquals("o.x", stops[0].getString(F.TEXT))
        assertEquals("Paused on data breakpoint: o.x was set to 7 at line 4", stops[0].getString(F.DESCRIPTION))
        assertEquals(JSONArray().put(1).toString(), stops[0].getJSONArray(F.HIT_BREAKPOINT_IDS).toString())
        assertEquals("Paused on data breakpoint: o.x was set to 9 at line 2 of lib.js (written 3 times)", stops[1].getString(F.DESCRIPTION))

        target.emit(DebugEvent.DataBreakpointChanged(1, DataBreakpointInfo(coreId, "data-1", "o.x", false, DataBreakpointProblem.GONE)))
        val changed = JSONObject(client.eventsOf(C.DEBUG_EVENT_BREAKPOINT_CHANGED).single().bodyJson)
        assertEquals(C.CHANGE_REASON_CHANGED, changed.getString(F.REASON))
        val gone = changed.getJSONObject(F.BREAKPOINT)
        assertEquals(1, gone.getInt(F.ID))
        assertFalse(gone.getBoolean(F.VERIFIED))
        assertEquals(C.BREAKPOINT_REASON_FAILED, gone.getString(F.REASON))
        assertEquals("gone", gone.getString(F.MESSAGE))

        // An empty list clears the target once; a target without data breakpoints is not called.
        // zh-CN: 空列表清除一次; 没有数据断点的目标不会被调用.
        client.ok(C.METHOD_BREAKPOINTS_SET_DATA, json(F.BREAKPOINTS to JSONArray()))
        assertEquals(emptyList<Any>(), control.dataRequests.last())
        client.ok(C.METHOD_BREAKPOINTS_SET_DATA, json(F.BREAKPOINTS to JSONArray()))
        assertEquals(2, control.dataRequests.size)
        target.emit(DebugEvent.DataBreakpointChanged(1, DataBreakpointInfo(coreId, "data-1", "o.x", false, DataBreakpointProblem.GONE)))
        assertEquals(1, client.eventsOf(C.DEBUG_EVENT_BREAKPOINT_CHANGED).size)
    }

    @Test
    fun exceptionFiltersStayUnsetUntilAsked() {
        val client = broker()
        val control = attached(client, 1)
        // Q45: the core keeps its defaults until the client sets filters. zh-CN: 客户端设置之前核心保持默认.
        assertNull(control.filters)
        client.ok(C.METHOD_EXCEPTIONS_SET_FILTERS, json(F.FILTERS to JSONArray().put(C.EXCEPTION_FILTER_UNCAUGHT)))
        assertEquals(setOf(ExceptionFilter.UNCAUGHT), control.filters)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_EXCEPTIONS_SET_FILTERS, json(F.FILTERS to JSONArray().put("caught"))))
        backend.start(2, "/storage/emulated/0/Scripts/two.js")
        val second = attached(client, 2)
        assertEquals(setOf(ExceptionFilter.UNCAUGHT), second.filters)
    }

    // ------------------------------------------------------------ child scripts (P1.7, notes 9.5)

    @Test
    fun aJoinedChildScriptIsControlledByTheParentSession() {
        backend.supportsChildSessions = true
        val client = broker()
        assertTrue(C.FEATURE_CHILD_SESSIONS in client.broker.info().features)
        val parentControl = attached(client, 1)
        val childName = "/storage/emulated/0/Scripts/child.js"
        val lineFour = json(F.SOURCE to childName, F.BREAKPOINTS to JSONArray().put(JSONObject().put(F.LINE, 4)))
        val pending = client.ok(C.METHOD_BREAKPOINTS_SET, lineFour).getJSONArray(F.BREAKPOINTS).getJSONObject(0)
        assertFalse(pending.getBoolean(F.VERIFIED))
        val breakpointId = pending.getInt(F.ID)
        client.ok(C.METHOD_EXCEPTIONS_SET_FILTERS, json(F.FILTERS to JSONArray().put(C.EXCEPTION_FILTER_UNCAUGHT)))
        client.subscribe()

        val child = backend.join(backend.all[1]!!, 2, childName)
        val childControl = child.control!!
        // The child got the breakpoints and filters of the session before it ran a line. zh-CN: 子脚本在运行第一行之前就得到了会话的断点与过滤器.
        assertEquals(listOf(4), childControl.breakpoints[childName]!!.map { it.line })
        assertEquals(setOf(ExceptionFilter.UNCAUGHT), childControl.filters)
        val started = client.eventsOf(C.DEBUG_EVENT_TARGET_STARTED).single { it.targetId == "rhino:2" }
        assertEquals(1, started.sessionId)
        assertEquals("rhino:1", JSONObject(started.bodyJson).getJSONObject(F.TARGET).getString(F.PARENT_TARGET_ID))

        // Events of the child carry its own target id, and its breakpoint ids map to the session's. zh-CN: 子目标的事件带自己的目标 id, 其断点 id 映射为会话的断点 id.
        child.emit(DebugEvent.Stopped(2, 1, StopReason.BREAKPOINT, childName, 4, true, listOf(childControl.nextBreakpointId - 1)))
        val stopped = client.eventsOf(C.DEBUG_EVENT_STOPPED).single()
        assertEquals("rhino:2", stopped.targetId)
        assertEquals(1, stopped.sessionId)
        val body = JSONObject(stopped.bodyJson)
        assertEquals(JSONArray().put(breakpointId).toString(), body.getJSONArray(F.HIT_BREAKPOINT_IDS).toString())
        client.ok(C.METHOD_THREAD_CONTINUE, json(F.THREAD_ID to body.getInt(F.THREAD_ID)))
        assertEquals(listOf("resume:1"), childControl.calls.toList())
        assertTrue(parentControl.calls.isEmpty())

        // Later changes reach the child too. zh-CN: 之后的修改也送达子目标.
        client.ok(C.METHOD_BREAKPOINTS_SET, json(F.SOURCE to childName, F.BREAKPOINTS to JSONArray().put(JSONObject().put(F.LINE, 6))))
        assertEquals(listOf(6), childControl.breakpoints[childName]!!.map { it.line })
        assertEquals(listOf(6), parentControl.breakpoints[childName]!!.map { it.line })
        val threads = client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS)
        assertEquals(setOf("rhino:1", "rhino:2"), (0 until threads.length()).map { threads.getJSONObject(it).getString(F.TARGET_ID) }.toSet())

        // Detaching the parent releases the joined child as well. zh-CN: 分离父目标时并入的子目标也一并释放.
        client.ok(C.METHOD_TARGET_DETACH, json(F.TARGET_ID to "rhino:1"))
        assertFalse(childControl.active)
        assertEquals(0, client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS).length())
    }

    @Test
    fun aJoinedChildOutlivesItsParentInTheSession() {
        backend.supportsChildSessions = true
        val client = broker()
        attached(client, 1)
        val child = backend.join(backend.all[1]!!, 2, "/storage/emulated/0/Scripts/child.js")
        // A parent that ends by itself leaves its joined child running in the session. zh-CN: 父目标自行结束时, 并入的子目标继续留在会话中运行.
        backend.exit(backend.all[1]!!)
        assertTrue(child.control!!.active)
        val threads = client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS)
        assertEquals(setOf("rhino:2"), (0 until threads.length()).map { threads.getJSONObject(it).getString(F.TARGET_ID) }.toSet())
        client.ok(C.METHOD_SESSION_CLOSE)
        assertFalse(child.control!!.active)
    }

    @Test
    fun aHeldChildIsAnnouncedToTheParentSessionAndAttachedByAnother() {
        backend.supportsChildSessions = true
        val client = broker()
        backend.start(1, main)
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1", F.CHILD_SESSIONS to true))
        val parentControl = backend.all[1]!!.control!!
        assertTrue(parentControl.options.childSessions)
        assertTrue(parentControl.options.debugChildScripts)
        client.subscribe()

        backend.holdChild(backend.all[1]!!, 3, "/storage/emulated/0/Scripts/worker.js")
        val announced = client.eventsOf(C.DEBUG_EVENT_CHILD_TARGET_STARTED).single()
        assertEquals("rhino:3", announced.targetId)
        assertEquals(1, announced.sessionId)
        val target = JSONObject(announced.bodyJson).getJSONObject(F.TARGET)
        assertEquals(C.TARGET_STATE_HELD, target.getString(F.STATE))
        assertEquals(C.HOLD_REASON_CHILD, target.getString(F.HOLD_REASON))
        assertEquals("rhino:1", target.getString(F.PARENT_TARGET_ID))
        // The plain targetStarted names no session: nobody controls the child yet. zh-CN: 普通的 targetStarted 不带会话: 子目标尚无控制者.
        assertNull(client.eventsOf(C.DEBUG_EVENT_TARGET_STARTED).single { it.targetId == "rhino:3" }.sessionId)

        // A child DAP session attaches by targetId and releases the hold. zh-CN: 子 DAP 会话按 targetId 附加并放行持有.
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:3"), session = 2)
        client.ok(C.METHOD_TARGET_CONFIGURATION_DONE, "{}", session = 2)
        assertEquals(1, backend.all[3]!!.control!!.configured)
        assertEquals(0, parentControl.configured)
    }

    // ------------------------------------------------------------ threads, stack and values

    @Test
    fun threadsStackScopesAndVariables() {
        val client = broker()
        val control = attached(client, 1)
        val threads = client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS)
        assertEquals(2, threads.length())
        val mainThread = threads.getJSONObject(0)
        assertEquals(C.THREAD_ROLE_MAIN, mainThread.getString(F.ROLE))
        assertEquals("rhino:1", mainThread.getString(F.TARGET_ID))
        assertEquals(C.THREAD_ROLE_UI, threads.getJSONObject(1).getString(F.ROLE))
        val threadId = mainThread.getInt(F.THREAD_ID)
        val uiThreadId = threads.getJSONObject(1).getInt(F.THREAD_ID)
        assertNotEquals(threadId, uiThreadId)

        client.ok(C.METHOD_THREAD_NEXT, json(F.THREAD_ID to threadId))
        client.ok(C.METHOD_THREAD_STEP_IN, json(F.THREAD_ID to threadId))
        client.ok(C.METHOD_THREAD_STEP_OUT, json(F.THREAD_ID to threadId))
        client.ok(C.METHOD_THREAD_PAUSE, json(F.THREAD_ID to uiThreadId))
        assertTrue(client.ok(C.METHOD_THREAD_CONTINUE, json(F.THREAD_ID to threadId)).getBoolean(F.ALL_THREADS_CONTINUED))
        assertEquals(listOf("step:1:OVER", "step:1:INTO", "step:1:OUT", "pause:2", "resume:1"), control.calls.toList())
        assertEquals(C.DEBUG_ERROR_NO_SUCH_THREAD, client.error(C.METHOD_THREAD_NEXT, json(F.THREAD_ID to 999)))

        val stack = client.ok(C.METHOD_STACK_FRAMES, json(F.THREAD_ID to threadId, F.LEVELS to 0))
        assertTrue(control.calls.contains("frames:1:0:${C.MAX_STACK_FRAMES_PAGE}"))
        assertEquals(2, stack.getInt(F.TOTAL_FRAMES))
        val frames = stack.getJSONArray(F.STACK_FRAMES)
        val top = frames.getJSONObject(0)
        assertEquals("inner", top.getString(F.NAME))
        assertEquals(main, top.getJSONObject(F.SOURCE).getString(F.PATH))
        assertEquals(3, top.getInt(F.LINE))
        assertFalse(top.has(F.PRESENTATION_HINT))
        assertEquals(C.FRAME_HINT_SUBTLE, frames.getJSONObject(1).getString(F.PRESENTATION_HINT))
        val frameId = top.getInt(F.ID)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_STACK_FRAMES, json(F.THREAD_ID to threadId, F.START_FRAME to -1)))

        val scopes = client.ok(C.METHOD_STACK_SCOPES, json(F.FRAME_ID to frameId)).getJSONArray(F.SCOPES)
        val locals = scopes.getJSONObject(0)
        assertEquals(C.SCOPE_KIND_LOCALS, locals.getString(F.KIND))
        assertTrue(scopes.getJSONObject(1).getBoolean(F.EXPENSIVE))
        val reference = locals.getInt(F.VARIABLES_REFERENCE)
        assertTrue(reference > 0)

        val variables = client.ok(C.METHOD_VARIABLES_LIST, json(F.VARIABLES_REFERENCE to reference, F.FILTER to C.VARIABLES_FILTER_NAMED)).getJSONArray(F.VARIABLES)
        assertTrue(control.calls.contains("variables:21:NAMED:0:${C.MAX_VARIABLES_PAGE}"))
        assertEquals(3, variables.length())
        assertEquals(0, variables.getJSONObject(0).getInt(F.VARIABLES_REFERENCE))
        assertFalse(variables.getJSONObject(0).has(F.READ_ONLY))
        val child = variables.getJSONObject(1).getInt(F.VARIABLES_REFERENCE)
        assertTrue(child > 0 && child != reference)
        // Q56: getters stay [Getter] and read-only. zh-CN: getter 保持 [Getter] 且只读.
        assertEquals("[Getter]", variables.getJSONObject(2).getString(F.VALUE))
        assertTrue(variables.getJSONObject(2).getBoolean(F.READ_ONLY))
        client.ok(C.METHOD_VARIABLES_LIST, json(F.VARIABLES_REFERENCE to child))
        assertEquals("7", client.ok(C.METHOD_VARIABLES_SET, json(F.VARIABLES_REFERENCE to reference, F.NAME to "a", F.VALUE to "7")).getString(F.VALUE))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_REFERENCE, client.error(C.METHOD_VARIABLES_LIST, json(F.VARIABLES_REFERENCE to 4040)))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_VARIABLES_LIST, json(F.VARIABLES_REFERENCE to reference, F.FILTER to "odd")))

        // Handles expire when the thread continues. zh-CN: 线程继续后句柄失效.
        backend.all[1]!!.emit(DebugEvent.Continued(1, 1, false))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_FRAME, client.error(C.METHOD_STACK_SCOPES, json(F.FRAME_ID to frameId)))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_REFERENCE, client.error(C.METHOD_VARIABLES_LIST, json(F.VARIABLES_REFERENCE to reference)))
        // New handles never reuse old numbers. zh-CN: 新句柄不复用旧编号.
        val again = client.ok(C.METHOD_STACK_FRAMES, json(F.THREAD_ID to threadId)).getJSONArray(F.STACK_FRAMES).getJSONObject(0).getInt(F.ID)
        assertTrue(again > frameId)
    }

    @Test
    fun evaluateCompletionsAndExceptionInfo() {
        val client = broker()
        assertEquals(C.DEBUG_ERROR_DETACHED, client.error(C.METHOD_EVALUATE, json(F.EXPRESSION to "1")))
        val control = attached(client, 1)
        assertEquals("42", client.ok(C.METHOD_EVALUATE, json(F.EXPRESSION to "6*7")).getString(F.RESULT))
        assertEquals("evaluate:null:repl:${C.MAX_EVALUATE_TIMEOUT_MS}", control.calls.last())
        client.ok(C.METHOD_EVALUATE, json(F.EXPRESSION to "x", F.CONTEXT to C.EVALUATE_CONTEXT_HOVER, F.TIMEOUT_MS to 99_999))
        assertEquals("evaluate:null:hover:${C.MAX_EVALUATE_TIMEOUT_MS}", control.calls.last())
        client.ok(C.METHOD_EVALUATE, json(F.EXPRESSION to "x", F.TIMEOUT_MS to 100))
        assertEquals("evaluate:null:repl:100", control.calls.last())
        assertTrue(client.ok(C.METHOD_EVALUATE, json(F.EXPRESSION to "obj")).getInt(F.VARIABLES_REFERENCE) > 0)
        assertEquals(C.DEBUG_ERROR_EVALUATION_FAILED, client.error(C.METHOD_EVALUATE, json(F.EXPRESSION to "boom")))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_EVALUATE, json(F.EXPRESSION to "x", F.CONTEXT to "console")))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_EVALUATE, json(F.EXPRESSION to "x", F.TIMEOUT_MS to 0)))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_EVALUATE, json()))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_FRAME, client.error(C.METHOD_EVALUATE, json(F.EXPRESSION to "x", F.FRAME_ID to 5)))

        val items = client.ok(C.METHOD_COMPLETIONS, json(F.TEXT to "it", F.COLUMN to 3)).getJSONArray(F.ITEMS)
        assertEquals(C.MAX_COMPLETION_ITEMS, items.length())
        assertEquals(0, items.getJSONObject(0).getInt(F.START))
        assertEquals(2, items.getJSONObject(0).getInt(F.LENGTH))
        assertFalse(items.getJSONObject(1).has(F.START))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_COMPLETIONS, json(F.TEXT to "it")))

        val threads = client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS)
        val info = client.ok(C.METHOD_EXCEPTION_INFO, json(F.THREAD_ID to threads.getJSONObject(0).getInt(F.THREAD_ID)))
        assertEquals("TypeError", info.getString(F.EXCEPTION_ID))
        assertEquals("TypeError: x is undefined", info.getString(F.DESCRIPTION))
        assertEquals(C.BREAK_MODE_UNHANDLED, info.getString(F.BREAK_MODE))
        assertEquals("org.mozilla.javascript.EcmaError", info.getJSONObject(F.DETAILS).getString(F.FULL_TYPE_NAME))
        // The core's no_exception is the contract's not_stopped. zh-CN: 核心的 no_exception 对应契约的 not_stopped.
        assertEquals(C.DEBUG_ERROR_NOT_STOPPED, client.error(C.METHOD_EXCEPTION_INFO, json(F.THREAD_ID to threads.getJSONObject(1).getInt(F.THREAD_ID))))
    }

    @Test
    fun sourcesUsePathsForFilesAndReferencesForTheRest() {
        val client = broker()
        attached(client, 1)
        val sources = client.ok(C.METHOD_SOURCES_LIST).getJSONArray(F.SOURCES)
        assertEquals(2, sources.length())
        val file = sources.getJSONObject(0)
        assertEquals(main, file.getString(F.PATH))
        assertFalse(file.has(F.SOURCE_REFERENCE))
        assertEquals("main.js", file.getString(F.NAME))
        assertEquals(C.SOURCE_ORIGIN_FILE, file.getString(F.ORIGIN))
        val remote = sources.getJSONObject(1)
        assertFalse(remote.has(F.PATH))
        assertEquals(C.SOURCE_ORIGIN_REMOTE, remote.getString(F.ORIGIN))
        val reference = remote.getInt(F.SOURCE_REFERENCE)

        assertEquals("// \$remote/snippet.js", client.ok(C.METHOD_SOURCES_CONTENT, json(F.SOURCE_REFERENCE to reference)).getString(F.CONTENT))
        assertEquals("// \$remote/snippet.js", client.ok(C.METHOD_SOURCES_CONTENT, json(F.SOURCE to JSONObject().put(F.SOURCE_REFERENCE, reference))).getString(F.CONTENT))
        val byPath = client.ok(C.METHOD_SOURCES_CONTENT, json(F.SOURCE to JSONObject().put(F.PATH, "/sdcard/Scripts/main.js")))
        assertEquals("// $main", byPath.getString(F.CONTENT))
        assertEquals("text/javascript", byPath.getString(F.MIME_TYPE))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_SOURCE, client.error(C.METHOD_SOURCES_CONTENT, json(F.SOURCE_REFERENCE to 999)))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_SOURCE, client.error(C.METHOD_SOURCES_CONTENT, json(F.SOURCE to "/sdcard/none.js")))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_SOURCES_CONTENT))
    }

    @Test
    fun sourcesCarryTheirFullNames() {
        val client = broker()
        assertTrue(C.FEATURE_SOURCE_NAMES in client.broker.info().features)
        val control = attached(client, 1)
        control.sourceList = listOf(
            DebugSourceInfo(7, main, DebugSourceKind.FILE, false),
            DebugSourceInfo(8, "launch", DebugSourceKind.REMOTE, false, DebugSourceOrigin.REMOTE),
            DebugSourceInfo(9, "\$remote/lib/util.js", DebugSourceKind.REMOTE, false, DebugSourceOrigin.REMOTE),
            DebugSourceInfo(10, "\$remote/a/util.js", DebugSourceKind.REMOTE, false, DebugSourceOrigin.REMOTE),
            DebugSourceInfo(11, "\$remote/b/util.js", DebugSourceKind.REMOTE, false, DebugSourceOrigin.REMOTE),
        )
        val sources = client.ok(C.METHOD_SOURCES_LIST).getJSONArray(F.SOURCES)
        val byName = (0 until sources.length()).map { sources.getJSONObject(it) }.associateBy { it.getString(F.SOURCE_NAME) }
        assertEquals(5, byName.size)
        // A file: the full name is its path. zh-CN: 文件: 完整源名就是其路径.
        assertEquals(main, byName.getValue(main).getString(F.PATH))
        // A text launch has no device path; its full name is the launch name. zh-CN: 文本启动没有设备路径, 其完整源名是启动名.
        val text = byName.getValue("launch")
        assertFalse(text.has(F.PATH))
        assertTrue(text.has(F.SOURCE_REFERENCE))
        assertEquals("launch", text.getString(F.NAME))
        // A `$remote/` module keeps its directories in the full name. zh-CN: `$remote/` 模块的完整源名保留目录.
        assertEquals("util.js", byName.getValue("\$remote/lib/util.js").getString(F.NAME))
        // Two sources that share the display name stay apart by the full name. zh-CN: 显示名相同的两个源靠完整源名区分.
        val a = byName.getValue("\$remote/a/util.js")
        val b = byName.getValue("\$remote/b/util.js")
        assertEquals(a.getString(F.NAME), b.getString(F.NAME))
        assertNotEquals(a.getInt(F.SOURCE_REFERENCE), b.getInt(F.SOURCE_REFERENCE))
        val bySourceName = json(F.SOURCE to JSONObject().put(F.SOURCE_NAME, "\$remote/b/util.js"))
        assertEquals("// \$remote/b/util.js", client.ok(C.METHOD_SOURCES_CONTENT, bySourceName).getString(F.CONTENT))
        // sourceName wins over path and name; a bare display name names no source. zh-CN: sourceName 优先于 path 与 name; 单独的显示名不指向任何源.
        val all = JSONObject().put(F.SOURCE_NAME, "\$remote/a/util.js").put(F.PATH, "/sdcard/none.js").put(F.NAME, "util.js")
        assertEquals("// \$remote/a/util.js", client.ok(C.METHOD_SOURCES_CONTENT, json(F.SOURCE to all)).getString(F.CONTENT))
        assertEquals(C.DEBUG_ERROR_NO_SUCH_SOURCE, client.error(C.METHOD_SOURCES_CONTENT, json(F.SOURCE to JSONObject().put(F.NAME, "util.js"))))
        val lineTwo = json(F.SOURCE to JSONObject().put(F.SOURCE_NAME, "\$remote/b/util.js"), F.BREAKPOINTS to JSONArray().put(JSONObject().put(F.LINE, 2)))
        val breakpoint = client.ok(C.METHOD_BREAKPOINTS_SET, lineTwo).getJSONArray(F.BREAKPOINTS).getJSONObject(0)
        assertEquals("\$remote/b/util.js", breakpoint.getJSONObject(F.SOURCE).getString(F.SOURCE_NAME))
        assertEquals(listOf(2), control.breakpoints["\$remote/b/util.js"]!!.map { it.line })
        assertNull(control.breakpoints["\$remote/a/util.js"])
    }

    // ------------------------------------------------------------ events

    @Test
    fun eventsCarrySessionsAndStrictSequenceNumbers() {
        val client = broker()
        client.subscribe()
        backend.start(1, main)
        val started = client.events.single()
        assertEquals(C.DEBUG_EVENT_TARGET_STARTED, started.type)
        assertEquals("rhino:1", started.targetId)
        assertNull(started.sessionId)
        assertEquals(1L, started.sequence)

        attached(client, 1)
        val target = backend.all[1]!!
        target.emit(DebugEvent.ThreadStarted(1, 3, "worker-1"))
        target.emit(DebugEvent.Stopped(1, 2, StopReason.PAUSE, main, 4, true))
        target.emit(DebugEvent.Output(1, OutputCategory.LOGPOINT, "x = 1", main, 4))
        target.emit(DebugEvent.SourceLoaded(1, "\$remote/a.js", DebugSourceInfo(9, "\$remote/a.js", DebugSourceKind.REMOTE, false)))
        target.emit(DebugEvent.Continued(1, 2, true))
        target.emit(DebugEvent.ThreadExited(1, 3))
        backend.exit(target, IllegalStateException("bad"))

        val types = client.events.map { it.type }
        assertEquals(
            listOf(
                C.DEBUG_EVENT_TARGET_STARTED,
                C.DEBUG_EVENT_THREAD_STARTED,
                C.DEBUG_EVENT_STOPPED,
                C.DEBUG_EVENT_OUTPUT,
                C.DEBUG_EVENT_SOURCE_LOADED,
                C.DEBUG_EVENT_CONTINUED,
                C.DEBUG_EVENT_THREAD_EXITED,
                C.DEBUG_EVENT_TARGET_EXITED,
            ),
            types,
        )
        assertEquals((1L..client.events.size).toList(), client.events.map { it.sequence })
        assertTrue(client.events.drop(1).all { it.sessionId == 1 && it.targetId == "rhino:1" })

        val thread = JSONObject(client.events[1].bodyJson).getJSONObject(F.THREAD)
        assertEquals("worker-1", thread.getString(F.NAME))
        val stopped = JSONObject(client.events[2].bodyJson)
        assertEquals(C.STOP_REASON_PAUSE, stopped.getString(F.REASON))
        assertTrue(stopped.getBoolean(F.UI_THREAD))
        assertTrue(stopped.getBoolean(F.ALL_THREADS_STOPPED))
        val output = JSONObject(client.events[3].bodyJson)
        assertEquals(C.OUTPUT_CATEGORY_CONSOLE, output.getString(F.CATEGORY))
        assertEquals(4, output.getInt(F.LINE))
        assertEquals(main, output.getJSONObject(F.SOURCE).getString(F.PATH))
        val loaded = JSONObject(client.events[4].bodyJson)
        assertEquals(C.CHANGE_REASON_NEW, loaded.getString(F.REASON))
        assertTrue(loaded.getJSONObject(F.SOURCE).getInt(F.SOURCE_REFERENCE) > 0)
        assertEquals(C.CONTINUE_REASON_REQUEST, JSONObject(client.events[5].bodyJson).getString(F.REASON))
        assertEquals("IllegalStateException: bad", JSONObject(client.events[7].bodyJson).getString(F.ERROR))
        assertTrue(client.events.all { it.droppedCount == 0 })
    }

    @Test
    fun stopsWithConditionErrorsAndExceptions() {
        val client = broker()
        client.subscribe()
        attached(client, 1)
        val target = backend.all[1]!!
        target.emit(DebugEvent.Stopped(1, 1, StopReason.BREAKPOINT, main, 3, false, conditionError = "ReferenceError: y"))
        val details = org.autojs.autojs.core.debug.DebugExceptionDetails("Error", "", null, "", false, ExceptionFilter.ALL, org.autojs.autojs.core.debug.ExceptionStopKind.THROWN)
        target.emit(DebugEvent.Stopped(1, 1, StopReason.EXCEPTION, main, 5, false, exception = details))
        val stops = client.eventsOf(C.DEBUG_EVENT_STOPPED).map { JSONObject(it.bodyJson) }
        assertEquals(C.STOP_REASON_CONDITION_ERROR, stops[0].getString(F.REASON))
        assertEquals("ReferenceError: y", stops[0].getString(F.TEXT))
        assertFalse(stops[0].getBoolean(F.UI_THREAD))
        assertEquals(C.STOP_REASON_EXCEPTION, stops[1].getString(F.REASON))
        assertEquals("Error", stops[1].getString(F.TEXT))
        assertEquals("Error", stops[1].getString(F.DESCRIPTION))
    }

    @Test
    fun aStoppedUiThreadCarriesTheTimeLeftAndGoesOnWithItsReason() {
        backend.supportsUiThreadPause = true
        val client = broker()
        assertTrue(C.FEATURE_UI_THREAD_PAUSE in client.broker.info().features)
        assertEquals(C.CONTINUE_REASONS, org.autojs.autojs.core.debug.ContinueReason.entries.map { DebugBrokerWords.continueReason(it) }.toSet())
        client.subscribe()
        attached(client, 1)
        val target = backend.all[1]!!
        target.emit(DebugEvent.Stopped(1, 1, StopReason.BREAKPOINT, main, 3, false, uiThread = true, uiThreadPauseRemainingMs = 59_000L))
        target.emit(DebugEvent.Continued(1, 1, false, org.autojs.autojs.core.debug.ContinueReason.UI_THREAD_TIMEOUT))
        target.emit(DebugEvent.Stopped(1, 1, StopReason.STEP, main, 4, false))
        val stops = client.eventsOf(C.DEBUG_EVENT_STOPPED).map { JSONObject(it.bodyJson) }
        assertTrue(stops[0].getBoolean(F.UI_THREAD))
        assertEquals(59_000L, stops[0].getLong(F.UI_THREAD_PAUSE_REMAINING_MS))
        assertFalse(stops[1].has(F.UI_THREAD_PAUSE_REMAINING_MS))
        val continued = JSONObject(client.eventsOf(C.DEBUG_EVENT_CONTINUED).single().bodyJson)
        assertEquals(C.CONTINUE_REASON_UI_THREAD_TIMEOUT, continued.getString(F.REASON))
        assertFalse(continued.getBoolean(F.ALL_THREADS_CONTINUED))
    }

    @Test
    fun aStopOfTheUiThreadKeptRunningGoesOnWithItsOwnReason() {
        // Q143 B (T178): ui_thread_timeout only for the time of D9; a session that keeps the UI thread running says so.
        // zh-CN: Q143 B (T178): ui_thread_timeout 只用于 D9 的时间到; 让界面线程保持运行的会话用自己的原因.
        backend.supportsUiThreadPause = true
        val client = broker()
        assertEquals("ui_thread_kept_running", C.CONTINUE_REASON_UI_THREAD_KEPT_RUNNING)
        assertTrue(C.CONTINUE_REASON_UI_THREAD_KEPT_RUNNING in C.CONTINUE_REASONS)
        client.subscribe()
        attached(client, 1)
        val target = backend.all[1]!!
        target.emit(DebugEvent.Stopped(1, 1, StopReason.BREAKPOINT, main, 3, false, uiThread = true, uiThreadPauseRemainingMs = 0L))
        target.emit(DebugEvent.Continued(1, 1, false, org.autojs.autojs.core.debug.ContinueReason.UI_THREAD_KEPT_RUNNING))
        val continued = JSONObject(client.eventsOf(C.DEBUG_EVENT_CONTINUED).single().bodyJson)
        assertEquals(C.CONTINUE_REASON_UI_THREAD_KEPT_RUNNING, continued.getString(F.REASON))
        assertFalse(continued.getBoolean(F.ALL_THREADS_CONTINUED))
    }

    @Test
    fun aTargetThatDoesNotCompileEndsWithItsDiagnostics() {
        // Q139 A (T177): the diagnostics reach the frontend as the console shows them. zh-CN: 诊断按控制台的样子到达前端.
        val client = broker()
        client.subscribe()
        attached(client, 1)
        val diagnostic = ScriptCompilationDiagnostic("q139.ts", 1, 19, ScriptCompilationDiagnosticSeverity.ERROR, "TS1109", "Expression expected.")
        backend.exit(backend.all[1]!!, RuntimeException("wrapped", ScriptCompilationException("compilation failed", listOf(diagnostic))))
        val error = JSONObject(client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).single().bodyJson).getString(F.ERROR)
        assertEquals("ScriptCompilationException: compilation failed\nq139.ts:1:19 - error TS1109: Expression expected.", error)
    }

    @Test
    fun theBrokerAnnouncesTheAddressOfTunnelPeers() {
        // Q137 A (T179): open frames carry tunnelPeerAddress. zh-CN: open 帧携带 tunnelPeerAddress.
        assertTrue(C.FEATURE_TUNNEL_PEER_ADDRESS in broker().broker.info().features)
        assertEquals("tunnelPeerAddress", C.KEY_TUNNEL_PEER_ADDRESS)
    }

    @Test
    fun longOutputIsSplit() {
        val client = broker()
        client.subscribe()
        attached(client, 1)
        val text = "中".repeat(C.MAX_OUTPUT_EVENT_BYTES / 3 * 2 + 5)
        backend.all[1]!!.emit(DebugEvent.Output(1, OutputCategory.STDOUT, text))
        val parts = client.eventsOf(C.DEBUG_EVENT_OUTPUT).map { JSONObject(it.bodyJson).getString(F.OUTPUT) }
        assertEquals(3, parts.size)
        assertTrue(parts.all { DebugBrokerText.utf8Length(it) <= C.MAX_OUTPUT_EVENT_BYTES })
        assertEquals(text, parts.joinToString(""))
    }

    // Console lines carry their level in every part, log points none (3-Probe P3.3, D10).
    // zh-CN: 控制台行的每一段都带级别, 日志点不带 (3-Probe P3.3, D10).
    @Test
    fun consoleLinesCarryTheirLevel() {
        val client = broker()
        client.subscribe()
        attached(client, 1)
        val target = backend.all[1]!!
        for (level in OutputLevel.entries) target.emit(DebugEvent.Output(1, OutputCategory.CONSOLE, level.name, main, 2, level))
        target.emit(DebugEvent.Output(1, OutputCategory.LOGPOINT, "x = 1", main, 3))
        val long = "w".repeat(C.MAX_OUTPUT_EVENT_BYTES + 1)
        target.emit(DebugEvent.Output(1, OutputCategory.CONSOLE, long, null, -1, OutputLevel.WARN))
        val bodies = client.eventsOf(C.DEBUG_EVENT_OUTPUT).map { JSONObject(it.bodyJson) }
        assertEquals(
            listOf(C.OUTPUT_LEVEL_VERBOSE, C.OUTPUT_LEVEL_DEBUG, C.OUTPUT_LEVEL_INFO, C.OUTPUT_LEVEL_WARN, C.OUTPUT_LEVEL_ERROR),
            bodies.take(5).map { it.getString(F.LEVEL) },
        )
        assertTrue(bodies.take(5).all { it.getString(F.CATEGORY) == C.OUTPUT_CATEGORY_CONSOLE && it.getInt(F.LINE) == 2 })
        assertEquals(main, bodies[0].getJSONObject(F.SOURCE).getString(F.PATH))
        assertFalse(bodies[5].has(F.LEVEL))
        val parts = bodies.drop(6)
        assertEquals(2, parts.size)
        assertTrue(parts.all { it.getString(F.LEVEL) == C.OUTPUT_LEVEL_WARN && !it.has(F.SOURCE) && !it.has(F.LINE) })
        assertEquals(long, parts.joinToString("") { it.getString(F.OUTPUT) })
    }

    @Test
    fun outputIsDroppedFirstWhenTheQueueIsFull() {
        val client = broker()
        attached(client, 1)
        val target = backend.all[1]!!
        val extra = 40
        repeat(C.MAX_PENDING_EVENTS + extra) { target.emit(DebugEvent.Output(1, OutputCategory.CONSOLE, "line $it")) }
        target.emit(DebugEvent.Stopped(1, 1, StopReason.PAUSE, main, 1, true))
        client.subscribe()
        // targetStarted, the outputs and the stop were offered; outputs made way. zh-CN: 已交入 targetStarted, 输出与停下事件; 输出让位.
        val offered = 1 + C.MAX_PENDING_EVENTS + extra + 1
        assertEquals(C.MAX_PENDING_EVENTS, client.events.size)
        assertEquals(C.DEBUG_EVENT_TARGET_STARTED, client.events.first().type)
        assertEquals(offered - C.MAX_PENDING_EVENTS, client.events.first().droppedCount)
        assertEquals(offered - C.MAX_PENDING_EVENTS, client.events.sumOf { it.droppedCount })
        assertEquals(C.DEBUG_EVENT_STOPPED, client.events.last().type)
        assertEquals((1L..C.MAX_PENDING_EVENTS).toList(), client.events.map { it.sequence })
    }

    @Test
    fun eventsOfAClosedSessionAreDropped() {
        val client = broker()
        client.subscribe()
        attached(client, 1)
        val target = backend.all[1]!!
        client.ok(C.METHOD_SESSION_CLOSE)
        target.emit(DebugEvent.Stopped(1, 1, StopReason.PAUSE, main, 1, true))
        assertTrue(client.eventsOf(C.DEBUG_EVENT_STOPPED).isEmpty())
    }

    // ------------------------------------------------------------ launch

    @Test
    fun rhinoLaunchWithABackendThatCannotHold() {
        val client = broker()
        val response = client.call(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to main))
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, response.errorCode)
        assertEquals(DebugHostBroker.RHINO_LAUNCH_UNAVAILABLE, response.errorMessage)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to main, F.CONTENT to "1")))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_LAUNCH))
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to main, F.ENGINE to "python")))
        // Without a Node.js launcher the node engine is unavailable too. zh-CN: 没有 Node.js 启动器时 node 引擎同样不可用.
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, client.error(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to main, F.ENGINE to C.ENGINE_NODE)))
    }

    @Test
    fun rhinoLaunchWithACoreThatHolds() {
        backend.supportsLaunch = true
        val client = broker()
        val result = client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to main, F.STOP_ON_ENTRY to true))
        assertEquals(C.PROTOCOL_DAP, result.getString(F.PROTOCOL))
        val target = result.getJSONObject(F.TARGET)
        assertEquals(C.TARGET_STATE_HELD, target.getString(F.STATE))
        assertEquals(C.HOLD_REASON_LAUNCH, target.getString(F.HOLD_REASON))
        val control = backend.launched!!.control!!
        assertEquals(0, control.configured)
        client.ok(C.METHOD_TARGET_CONFIGURATION_DONE)
        assertEquals(1, control.configured)
    }

    @Test
    fun nodeLaunchAnswersOnceTheInspectorListens() {
        val launcher = FakeNodeLauncher { onStarted, onWaiting ->
            onStarted("exec-1")
            onWaiting(DebugNodeWaiting("exec-1", "127.0.0.1", 9229, "ws://127.0.0.1:9229/abc", "/data/user/0/x", 30_000, C.NODE_WAIT_ACTION_FAIL))
            DebugNodeOutcome(true, exitCode = 0)
        }
        val client = broker(launcher = launcher, engineOf = { C.ENGINE_NODE })
        client.subscribe()
        val result = client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/app.mjs", F.STOP_ON_ENTRY to true))
        assertEquals(C.PROTOCOL_CDP, result.getString(F.PROTOCOL))
        assertEquals(C.DEFAULT_RELAY_PORT, result.getInt(F.RELAY_PORT))
        val target = result.getJSONObject(F.TARGET)
        assertEquals("node:1", target.getString(F.TARGET_ID))
        assertEquals(C.ENGINE_NODE, target.getString(F.ENGINE))
        assertEquals("app.mjs", target.getString(F.NAME))
        val node = result.getJSONObject(F.NODE)
        assertEquals("exec-1", node.getString(F.EXECUTION_ID))
        assertEquals(9229, node.getInt(F.INSPECTOR_PORT))
        assertEquals("ws://127.0.0.1:9229/abc", node.getString(F.INSPECTOR_ENTRY_URL))
        assertEquals(C.NODE_WAIT_ACTION_FAIL, node.getString(F.INSPECTOR_WAIT_TIMEOUT_ACTION))
        assertEquals(listOf(true), launcher.stopOnEntry)

        val types = client.events.map { it.type }
        assertEquals(listOf(C.DEBUG_EVENT_TARGET_STARTED, C.DEBUG_EVENT_TARGET_EXITED), types)
        assertTrue(client.events.all { it.targetId == "node:1" && it.sessionId == 1 })
        assertEquals(0, JSONObject(client.events[1].bodyJson).getInt(F.EXIT_CODE))
        // A Node.js target cannot be attached through the broker. zh-CN: Node.js 目标不能经 broker 附加.
        assertEquals(C.DEBUG_ERROR_NOT_ATTACHABLE, client.error(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "node:1")))
    }

    @Test
    fun aNodeLaunchSaysHowLongTheScriptWaitsForAFrontEnd() {
        val launcher = FakeNodeLauncher { onStarted, onWaiting ->
            onStarted("exec-1")
            onWaiting(DebugNodeWaiting("exec-1", "127.0.0.1", 9229, null, null, 30_000, C.NODE_WAIT_ACTION_FAIL))
            DebugNodeOutcome(true, exitCode = 0)
        }
        val client = broker(launcher = launcher)
        client.subscribe()
        val wait = F.INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS
        fun launch(value: Any?) = if (value == null) json(F.CONTENT to "1", F.ENGINE to C.ENGINE_NODE) else json(F.CONTENT to "1", F.ENGINE to C.ENGINE_NODE, wait to value)
        for (value in listOf(null, 0, 120_000, 120_000.0)) client.ok(C.METHOD_TARGET_LAUNCH, launch(value))
        // Longer than the runtime waits: its ceiling. zh-CN: 超过运行时的上限时按上限.
        client.ok(C.METHOD_TARGET_LAUNCH, launch(600_001))
        assertEquals(listOf(null, null, 120_000L, 120_000L, 600_000L), launcher.waitForFrontend)
        for (bad in listOf<Any>(-1, "120000", true)) {
            assertEquals("$bad", C.DEBUG_ERROR_INVALID_ARGUMENTS, client.error(C.METHOD_TARGET_LAUNCH, launch(bad)))
        }
        assertEquals(5, launcher.waitForFrontend.size)
    }

    @Test
    fun nodeLaunchFailuresMapToContractCodes() {
        var outcome = DebugNodeOutcome(false, DebugNodeLaunchErrors.DEBUG_LAUNCH_UNSUPPORTED, "old")
        val client = broker(launcher = FakeNodeLauncher { _, _ -> outcome })
        client.subscribe()
        val tooOld = client.call(C.METHOD_TARGET_LAUNCH, json(F.CONTENT to "1", F.ENGINE to C.ENGINE_NODE))
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, tooOld.errorCode)
        assertTrue(tooOld.errorMessage!!.contains("too old"))
        outcome = DebugNodeOutcome(false, DebugNodeLaunchErrors.INSPECTOR_OPEN_FAILED, "EADDRINUSE")
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, client.error(C.METHOD_TARGET_LAUNCH, json(F.CONTENT to "1", F.ENGINE to C.ENGINE_NODE)))
        outcome = DebugNodeOutcome(true, exitCode = 0)
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, client.error(C.METHOD_TARGET_LAUNCH, json(F.CONTENT to "1", F.ENGINE to C.ENGINE_NODE)))
        // Failed launches never announced a target. zh-CN: 失败的启动从未宣告目标.
        assertTrue(client.events.isEmpty())
    }

    @Test
    fun terminateCancelsARunningNodeLaunch() {
        val cancelled = CountDownLatch(1)
        val launcher = object : DebugNodeLauncher {
            val ids = ArrayList<String>()
            override fun run(
                program: DebugBrokerProgram,
                stopOnEntry: Boolean,
                onStarted: (String) -> Unit,
                onWaiting: (DebugNodeWaiting) -> Unit,
                waitForFrontendTimeoutMs: Long?,
            ): DebugNodeOutcome {
                onStarted("exec-9")
                onWaiting(DebugNodeWaiting("exec-9", "127.0.0.1", 9230, null, null, 30_000, C.NODE_WAIT_ACTION_FAIL))
                cancelled.await(5, TimeUnit.SECONDS)
                return DebugNodeOutcome(false, "ERR_AUTOJS6_NODE_PLUGIN_EXECUTION_CANCELLED", "cancelled")
            }

            override fun cancel(executionId: String): Boolean {
                ids += executionId
                cancelled.countDown()
                return true
            }
        }
        val client = broker(launcher = launcher, direct = false)
        client.subscribe()
        assertEquals("node:1", client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/a.js", F.ENGINE to C.ENGINE_NODE)).getJSONObject(F.TARGET).getString(F.TARGET_ID))
        val listed = client.ok(C.METHOD_TARGETS_LIST).getJSONArray(F.TARGETS)
        assertEquals("node:1", listed.getJSONObject(0).getString(F.TARGET_ID))
        client.ok(C.METHOD_TARGET_TERMINATE, json(F.TARGET_ID to "node:1"))
        assertEquals(listOf("exec-9"), launcher.ids)
        awaitCondition { client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).isNotEmpty() }
        assertEquals("cancelled", JSONObject(client.eventsOf(C.DEBUG_EVENT_TARGET_EXITED).single().bodyJson).getString(F.ERROR))
        awaitCondition { client.ok(C.METHOD_TARGETS_LIST).getJSONArray(F.TARGETS).length() == 0 }
    }

    // ------------------------------------------------------------ child scripts of Node.js launches (Q99 B)

    private val childName = "/storage/emulated/0/Scripts/child.js"

    /** A Node.js launch that runs until [release] opens. zh-CN: 运行到 [release] 打开为止的 Node.js 启动. */
    private fun runningNode(executionId: String, release: CountDownLatch) = FakeNodeLauncher { onStarted, onWaiting ->
        onStarted(executionId)
        onWaiting(DebugNodeWaiting(executionId, "127.0.0.1", 9229, null, null, 30_000, C.NODE_WAIT_ACTION_FAIL))
        release.await(5, TimeUnit.SECONDS)
        DebugNodeOutcome(true, exitCode = 0)
    }

    private fun threadTargets(client: BrokerClient): Set<String> {
        val threads = client.ok(C.METHOD_THREADS_LIST).getJSONArray(F.THREADS)
        return (0 until threads.length()).map { threads.getJSONObject(it).getString(F.TARGET_ID) }.toSet()
    }

    @Test
    fun nodeChildTargetsNeedALauncherAndACoreThatSupportsThem() {
        backend.supportsNodeChildTargets = true
        assertFalse(C.FEATURE_NODE_CHILD_TARGETS in broker().broker.info().features)
        val launcher = FakeNodeLauncher { _, _ -> DebugNodeOutcome(true) }
        assertTrue(C.FEATURE_NODE_CHILD_TARGETS in broker(launcher = launcher).broker.info().features)
        backend.supportsNodeChildTargets = false
        assertFalse(C.FEATURE_NODE_CHILD_TARGETS in broker(launcher = launcher).broker.info().features)
    }

    @Test
    fun withoutNodeChildTargetsANodeLaunchMakesNoParent() {
        val launcher = FakeNodeLauncher { onStarted, onWaiting ->
            onStarted("exec-0")
            onWaiting(DebugNodeWaiting("exec-0", "127.0.0.1", 9229, null, null, 30_000, C.NODE_WAIT_ACTION_FAIL))
            assertNull(DebugExternalParent.of("exec-0"))
            DebugNodeOutcome(true, exitCode = 0)
        }
        val client = broker(launcher = launcher, engineOf = { C.ENGINE_NODE })
        // A core without the feature ignores the argument, an old plugin never sends it. zh-CN: 不支持该特性的核心忽略此参数, 旧插件从不发送它.
        client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/app.js", F.NODE_CHILD_TARGETS to true))
        backend.supportsNodeChildTargets = true
        client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/app.js"))
        client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/app.js", F.NODE_CHILD_TARGETS to false))
        assertTrue(backend.externalParents.isEmpty())
    }

    @Test
    fun rhinoScriptsOfANodeLaunchJoinItsSession() {
        backend.supportsNodeChildTargets = true
        var parent: DebugExternalParent? = null
        var child: FakeTarget? = null
        val launcher = FakeNodeLauncher { onStarted, onWaiting ->
            onStarted("exec-1")
            onWaiting(DebugNodeWaiting("exec-1", "127.0.0.1", 9229, null, null, 30_000, C.NODE_WAIT_ACTION_FAIL))
            // The engines bridge finds the parent by the runtime execution id. zh-CN: engines 桥按运行时执行 id 找到父方.
            parent = DebugExternalParent.of("exec-1")
            child = backend.joinNode(parent!!, 2, childName)
            DebugNodeOutcome(true, exitCode = 0)
        }
        val client = broker(launcher = launcher, engineOf = { C.ENGINE_NODE })
        client.ok(C.METHOD_BREAKPOINTS_SET, json(F.SOURCE to childName, F.BREAKPOINTS to JSONArray().put(JSONObject().put(F.LINE, 4))))
        client.ok(C.METHOD_EXCEPTIONS_SET_FILTERS, json(F.FILTERS to JSONArray().put(C.EXCEPTION_FILTER_UNCAUGHT)))
        client.subscribe()
        client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/app.mjs", F.NODE_CHILD_TARGETS to true, F.STOP_ALL_THREADS to false))

        assertEquals("node:1", parent!!.targetId)
        assertEquals(listOf(parent), backend.externalParents.toList())
        val childControl = child!!.control!!
        // The child got the breakpoints and filters of the session before its first line, and the options of the launch.
        // zh-CN: 子脚本在第一行之前得到会话的断点与过滤器, 以及本次启动的选项.
        assertEquals(listOf(4), childControl.breakpoints[childName]!!.map { it.line })
        assertEquals(setOf(ExceptionFilter.UNCAUGHT), childControl.filters)
        assertFalse(childControl.stopAllThreads)
        val started = client.eventsOf(C.DEBUG_EVENT_TARGET_STARTED).single { it.targetId == "rhino:2" }
        assertEquals(1, started.sessionId)
        assertEquals("node:1", JSONObject(started.bodyJson).getJSONObject(F.TARGET).getString(F.PARENT_TARGET_ID))

        // The Node.js target ended by itself: its parent is closed, the joined child keeps running in the session.
        // zh-CN: Node.js 目标自行结束: 其父方关闭, 并入的子脚本继续在会话中运行.
        assertFalse(parent!!.isActive)
        assertNull(DebugExternalParent.of("exec-1"))
        assertTrue(childControl.active)
        val listed = client.ok(C.METHOD_TARGETS_LIST).getJSONArray(F.TARGETS)
        val rhino = (0 until listed.length()).map { listed.getJSONObject(it) }.single { it.getString(F.TARGET_ID) == "rhino:2" }
        assertEquals("node:1", rhino.getString(F.PARENT_TARGET_ID))
        child.emit(DebugEvent.Stopped(2, 1, StopReason.BREAKPOINT, childName, 4, true))
        val stopped = client.eventsOf(C.DEBUG_EVENT_STOPPED).single()
        assertEquals("rhino:2", stopped.targetId)
        assertEquals(1, stopped.sessionId)
    }

    @Test
    fun detachingANodeTargetReleasesItsChildren() {
        backend.supportsNodeChildTargets = true
        val release = CountDownLatch(1)
        val client = broker(launcher = runningNode("exec-2", release), engineOf = { C.ENGINE_NODE }, direct = false)
        try {
            client.subscribe()
            client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/app.js", F.NODE_CHILD_TARGETS to true, F.CHILD_SESSIONS to true))
            val parent = backend.externalParents.single()
            assertTrue(parent.isActive)
            assertTrue(parent.options.childSessions)
            assertTrue(parent === DebugExternalParent.of("exec-2"))

            backend.holdNodeChild(parent, 3, "/storage/emulated/0/Scripts/worker.js")
            awaitCondition { client.eventsOf(C.DEBUG_EVENT_CHILD_TARGET_STARTED).isNotEmpty() }
            val announced = client.eventsOf(C.DEBUG_EVENT_CHILD_TARGET_STARTED).single()
            assertEquals("rhino:3", announced.targetId)
            assertEquals(1, announced.sessionId)
            val held = JSONObject(announced.bodyJson).getJSONObject(F.TARGET)
            assertEquals(C.TARGET_STATE_HELD, held.getString(F.STATE))
            assertEquals("node:1", held.getString(F.PARENT_TARGET_ID))

            val child = backend.joinNode(parent, 2, childName)
            awaitCondition { threadTargets(client) == setOf("rhino:2") }
            assertTrue(child.control!!.options.childSessions)

            // Detaching the Node.js target detaches its joined children and closes its parent.
            // zh-CN: 分离 Node.js 目标时, 分离其并入的子脚本并关闭其父方.
            client.ok(C.METHOD_TARGET_DETACH, json(F.TARGET_ID to "node:1"))
            assertFalse(child.control!!.active)
            assertFalse(parent!!.isActive)
            assertNull(DebugExternalParent.of("exec-2"))
            assertTrue(threadTargets(client).isEmpty())
        } finally {
            release.countDown()
        }
    }

    @Test
    fun closingTheSessionOrTheBrokerClosesTheParents() {
        backend.supportsNodeChildTargets = true
        val release = CountDownLatch(1)
        val client = broker(launcher = runningNode("exec-3", release), engineOf = { C.ENGINE_NODE }, direct = false)
        try {
            client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/a.js", F.NODE_CHILD_TARGETS to true))
            val first = backend.externalParents.single()
            val child = backend.joinNode(first, 2, childName)
            awaitCondition { threadTargets(client) == setOf("rhino:2") }
            client.ok(C.METHOD_SESSION_CLOSE)
            assertFalse(first.isActive)
            assertFalse(child.control!!.active)

            client.ok(C.METHOD_TARGET_LAUNCH, json(F.PROGRAM to "/sdcard/Scripts/b.js", F.NODE_CHILD_TARGETS to true), session = 2)
            val second = backend.externalParents.last()
            assertTrue(second.isActive)
            client.broker.destroy("plugin died")
            assertFalse(second.isActive)
        } finally {
            release.countDown()
        }
    }

    // ------------------------------------------------------------ destroy

    @Test
    fun destroyDetachesAndAnswersEverything() {
        backend.start(1, main)
        val client = broker(direct = false)
        client.subscribe()
        client.ok(C.METHOD_TARGET_ATTACH, json(F.TARGET_ID to "rhino:1"))
        val control = backend.all[1]!!.control!!
        val gate = CountDownLatch(1)
        val entered = CountDownLatch(1)
        control.evaluateHook = {
            entered.countDown()
            gate.await(5, TimeUnit.SECONDS)
        }
        val pending = client.send(C.METHOD_EVALUATE, json(F.EXPRESSION to "1"))
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        val queued = client.send(C.METHOD_THREADS_LIST)
        client.broker.destroy("plugin died")
        val first = pending.take(5_000)
        assertEquals(C.DEBUG_ERROR_BROKER_DESTROYED, first.errorCode)
        assertTrue(first.errorMessage!!.contains("plugin died"))
        assertEquals(C.DEBUG_ERROR_BROKER_DESTROYED, queued.take(5_000).errorCode)
        assertFalse(control.active)
        assertTrue(backend.leaseClosed)
        assertTrue(client.broker.isDestroyed)
        gate.countDown()
        assertEquals(C.DEBUG_ERROR_BROKER_DESTROYED, client.call(C.METHOD_TARGETS_LIST).errorCode)
        val before = client.events.size
        backend.all[1]!!.emit(DebugEvent.Stopped(1, 1, StopReason.PAUSE, main, 1, true))
        assertEquals(before, client.events.size)
        // The script keeps running. zh-CN: 脚本继续运行.
        assertTrue(backend.terminated.isEmpty())
    }

    private fun awaitCondition(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("condition not met within 5 s")
            Thread.sleep(10)
        }
    }

}

/** A Node.js launcher whose run is [body]. zh-CN: run 行为由 [body] 决定的 Node.js 启动器. */
class FakeNodeLauncher(private val body: (onStarted: (String) -> Unit, onWaiting: (DebugNodeWaiting) -> Unit) -> DebugNodeOutcome) : DebugNodeLauncher {

    val stopOnEntry = ArrayList<Boolean>()
    val waitForFrontend = ArrayList<Long?>()
    val cancelled = ArrayList<String>()

    override fun run(
        program: DebugBrokerProgram,
        stopOnEntry: Boolean,
        onStarted: (String) -> Unit,
        onWaiting: (DebugNodeWaiting) -> Unit,
        waitForFrontendTimeoutMs: Long?,
    ): DebugNodeOutcome {
        this.stopOnEntry += stopOnEntry
        waitForFrontend += waitForFrontendTimeoutMs
        return body(onStarted, onWaiting)
    }

    override fun cancel(executionId: String): Boolean {
        cancelled += executionId
        return true
    }

}
