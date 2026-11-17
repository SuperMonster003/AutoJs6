package org.autojs.autojs.core.plugin.debug

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.app.tool.DebugAdapterOwner
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.ServiceBindingLease
import org.autojs.autojs.pluginclient.DebugTunnelFrame
import org.autojs.plugin.debug.adapter.api.DebugAdapterActions
import org.autojs.plugin.debug.adapter.api.IDebugAdapterPlugin
import org.autojs.plugin.debug.adapter.api.IDebugAdapterSession
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.Closeable
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * Binder conformance of the host side of the debug adapter contract (3-Probe Debugger ROADMAP P2.7) against the
 * `test-apps/debug-adapter-conformance` fixture: the real [DebugAdapterSessionController] opens the fixture, hands it a real
 * [DebugHostBroker] over the real debug core, and the fixture relays broker requests sent as tunnel frames. Covers a launch ->
 * breakpoint -> stopped -> variables -> continue -> exited round trip (one request with piped arguments), a data breakpoint
 * round trip (3-Probe P10.2c), the wrong contract version, the plugin death with its rebind, and the "debug run" server host
 * hook. Opt-in with
 * `-e autojs.debugAdapter.conformance.enabled true`; the fixture must be installed (`adb install -r -t`). The script reports
 * nothing to the log; only method names and result shapes appear in failures.
 * zh-CN: 调试适配器契约宿主侧的 Binder 一致性测试 (3-Probe Debugger ROADMAP P2.7), 对象是 `test-apps/debug-adapter-conformance` 测试夹具:
 * 真实的 [DebugAdapterSessionController] 打开夹具, 把基于真实调试核心的 [DebugHostBroker] 交给它, 夹具把以隧道帧发来的请求转给 broker.
 * 覆盖 启动 -> 断点 -> 停下 -> 变量 -> 继续 -> 退出 的往返 (其中一个请求的参数走管道), 数据断点的往返 (3-Probe P10.2c), 契约版本不符,
 * 插件死亡与重绑, 以及 "调试运行" 的监听宿主钩子. 需要 `-e autojs.debugAdapter.conformance.enabled true` 才运行, 并且先安装夹具 (`adb install -r -t`). 脚本不向日志输出内容,
 * 失败信息里只有方法名与结果结构.
 */
class DebugAdapterAndroidConformanceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val dir by lazy { File(context.filesDir, "p27-debug-adapter").apply { mkdirs() } }
    private val harnesses = ArrayList<Harness>()

    @After
    fun tearDown() {
        harnesses.forEach { it.close() }
        dir.deleteRecursively()
    }

    @Test
    fun fixtureServicesDeclareTheContractShapeAndStayInvisibleToTheStrictHost() {
        requireConformanceEnvironment()
        val discovered = runBlocking { DebugAdapterPluginHost.discover(context) }
        assertTrue("the strict host must not discover the fixture", discovered.none { it.serviceInfo.packageName == FAKE_PACKAGE })
        val refused = runCatching { runBlocking { DebugAdapterPluginHost.probe(context, FAKE_PACKAGE) } }.exceptionOrNull()
        assertTrue("probing the fixture package must be refused", refused is IllegalArgumentException)
    }

    @Test
    fun relayRoundTripsLaunchBreakpointVariablesAndExit() {
        requireConformanceEnvironment()
        val harness = harness(RELAY_SERVICE)
        val opened = harness.open()
        assertEquals(C.STATE_RUNNING, harness.awaitState(C.STATE_RUNNING).state)
        assertTrue(opened.state == C.STATE_RUNNING || opened.state == C.STATE_STARTING)
        val raw = harness.rawStatus()
        assertTrue("the fixture must have read the broker info", raw.getBoolean(KEY_FAKE_BROKER_INFO_RECEIVED))
        assertEquals(C.CONTRACT_VERSION, raw.getInt(KEY_FAKE_BROKER_CONTRACT_VERSION))
        assertTrue("the broker must list its methods", raw.getInt(KEY_FAKE_BROKER_METHOD_COUNT) >= MIN_BROKER_METHODS)
        // Optional parts of version 1 (roadmap T127): full source names always, Node.js child targets with Node.js launches.
        // zh-CN: 版本 1 的可选部分 (路线图 T127): 完整源名总是提供, Node.js 子目标随 Node.js 启动提供.
        val features = raw.getStringArray(KEY_FAKE_BROKER_FEATURES).orEmpty().toSet()
        assertTrue("the broker must announce source_names", C.FEATURE_SOURCE_NAMES in features)
        assertEquals("node_child_targets goes with node_launch", C.FEATURE_NODE_LAUNCH in features, C.FEATURE_NODE_CHILD_TARGETS in features)
        // Q137 A (T179): tunnel open frames carry the address of the development connection; the plugin reads the key.
        // zh-CN: Q137 A (T179): 隧道 open 帧携带开发连接的地址; 插件读取该键.
        assertTrue("the broker must announce tunnel_peer_address", C.FEATURE_TUNNEL_PEER_ADDRESS in features)
        for (address in listOf("192.0.2.7", null)) {
            val open = DebugAdapterOwner.tunnelBundleOf(DebugTunnelFrame(TUNNEL_ID, C.TUNNEL_FRAME_OPEN, clientName = "conformance", peerAddress = address))
            runBlocking { harness.controller.sendTunnelFrame(open) }
            harness.awaitCondition(CALL_TIMEOUT_MILLIS, "tunnelPeerAddress ${address ?: "absent"} read by the fixture") {
                harness.rawStatus().getString(KEY_FAKE_TUNNEL_PEER_ADDRESS) == address.orEmpty()
            }
        }

        val script = File(dir, "roundtrip.js").apply {
            writeText(
                """
                function f(a) {
                    var b = { x: 1 };
                    var c = a + b.x;
                    return c;
                }
                f(41);
                console.warn("roundtrip %d", 42);
                print("roundtrip done");
                """.trimIndent() + "\n",
            )
        }
        val launched = harness.call(C.METHOD_TARGET_LAUNCH, JSONObject().put(F.PROGRAM, script.absolutePath).put(F.STOP_ON_ENTRY, false))
        assertEquals(C.PROTOCOL_DAP, launched.getString(F.PROTOCOL))
        val targetId = launched.getJSONObject(F.TARGET).getString(F.TARGET_ID)
        assertTrue("unexpected target id shape", targetId.startsWith("rhino:"))

        val breakpoints = harness.call(
            C.METHOD_BREAKPOINTS_SET,
            JSONObject()
                .put(F.SOURCE, JSONObject().put(F.PATH, script.absolutePath))
                .put(F.BREAKPOINTS, JSONArray().put(JSONObject().put(F.LINE, BREAKPOINT_LINE))),
            usePipe = true,
        ).getJSONArray(F.BREAKPOINTS)
        // The arguments travelled only through the pipe, so an answer for the requested line proves the fd path end to end.
        // zh-CN: 参数只经管道传递, 所以对所请求行的应答就证明了 fd 路径端到端可用.
        assertEquals(1, breakpoints.length())
        val requested = breakpoints.getJSONObject(0)
        assertEquals(BREAKPOINT_LINE, requested.getInt(F.LINE))
        val breakpointId = requested.getInt(F.ID)

        harness.call(C.METHOD_TARGET_CONFIGURATION_DONE, JSONObject())
        if (!requested.getBoolean(F.VERIFIED)) {
            // A launch is held before its execution starts (P1.7), so the script is not compiled yet and the breakpoint is
            // pending; it is verified by breakpointChanged once the script loads.
            // zh-CN: 启动在执行开始之前被持有 (P1.7), 脚本尚未编译, 断点处于待定状态; 脚本加载后以 breakpointChanged 确认.
            val changed = harness.awaitEvent(C.DEBUG_EVENT_BREAKPOINT_CHANGED) {
                it.body.optJSONObject(F.BREAKPOINT)?.let { b -> b.optInt(F.ID) == breakpointId && b.optBoolean(F.VERIFIED) } == true
            }
            assertEquals(BREAKPOINT_LINE, changed.body.getJSONObject(F.BREAKPOINT).getInt(F.LINE))
        }
        val stopped = harness.awaitEvent(C.DEBUG_EVENT_STOPPED) { it.target == targetId }
        assertEquals(C.STOP_REASON_BREAKPOINT, stopped.body.getString(F.REASON))
        val threadId = stopped.body.getInt(F.THREAD_ID)

        val threads = harness.call(C.METHOD_THREADS_LIST, JSONObject()).getJSONArray(F.THREADS)
        assertTrue("threads.list must contain the stopped thread", (0 until threads.length()).any { threads.getJSONObject(it).getInt(F.THREAD_ID) == threadId })
        val frames = harness.call(C.METHOD_STACK_FRAMES, JSONObject().put(F.THREAD_ID, threadId)).getJSONArray(F.STACK_FRAMES)
        val top = frames.getJSONObject(0)
        assertEquals(BREAKPOINT_LINE, top.getInt(F.LINE))
        // A file's full source name is its path (Q104 B). zh-CN: 文件的完整源名就是其路径 (Q104 B).
        val frameSource = top.getJSONObject(F.SOURCE)
        assertEquals(frameSource.getString(F.PATH), frameSource.getString(F.SOURCE_NAME))
        val sources = harness.call(C.METHOD_SOURCES_LIST, JSONObject()).getJSONArray(F.SOURCES)
        assertTrue("sources.list must list the script", sources.length() > 0)
        assertTrue("every source must carry its full name", (0 until sources.length()).all { sources.getJSONObject(it).has(F.SOURCE_NAME) })
        val scopes = harness.call(C.METHOD_STACK_SCOPES, JSONObject().put(F.FRAME_ID, top.getInt(F.ID))).getJSONArray(F.SCOPES)
        val values = HashMap<String, String>()
        for (i in 0 until scopes.length()) {
            val scope = scopes.getJSONObject(i)
            if (scope.optBoolean(F.EXPENSIVE)) continue
            val variables = harness.call(C.METHOD_VARIABLES_LIST, JSONObject().put(F.VARIABLES_REFERENCE, scope.getInt(F.VARIABLES_REFERENCE))).getJSONArray(F.VARIABLES)
            for (j in 0 until variables.length()) {
                val variable = variables.getJSONObject(j)
                values.putIfAbsent(variable.getString(F.NAME), variable.getString(F.VALUE))
            }
        }
        assertEquals("41", values["a"])
        assertTrue("the object local must be listed", values.containsKey("b"))

        harness.call(C.METHOD_THREAD_CONTINUE, JSONObject().put(F.THREAD_ID, threadId))
        harness.awaitEvent(C.DEBUG_EVENT_TARGET_EXITED) { it.target == targetId }
        // The console lines of the debugged execution arrive as output with their level and position (3-Probe P3.3, D10).
        // zh-CN: 被调试执行的控制台行以输出事件到达, 带级别与位置 (3-Probe P3.3, D10).
        val outputs = harness.events().filter { it.type == C.DEBUG_EVENT_OUTPUT && it.target == targetId }.map { it.body }
        assertEquals(listOf("roundtrip 42", "roundtrip done"), outputs.map { it.getString(F.OUTPUT) })
        assertEquals(listOf(C.OUTPUT_LEVEL_WARN, C.OUTPUT_LEVEL_DEBUG), outputs.map { it.getString(F.LEVEL) })
        assertTrue(outputs.all { it.getString(F.CATEGORY) == C.OUTPUT_CATEGORY_CONSOLE })
        assertEquals(listOf(7, 8), outputs.map { it.getInt(F.LINE) })
        // The same source object as the stack frames (the broker gives the normalized path). zh-CN: 与栈帧相同的源对象 (代理给出规范化路径).
        val framePath = top.getJSONObject(F.SOURCE).getString(F.PATH)
        assertEquals(listOf(framePath, framePath), outputs.map { it.getJSONObject(F.SOURCE).getString(F.PATH) })
        harness.call(C.METHOD_SESSION_CLOSE, JSONObject())

        val events = harness.events()
        assertEquals("event sequence numbers start at 1 per broker and have no gaps", (1L..events.size.toLong()).toList(), events.map { it.sequence })
        assertTrue("the round trip events belong to the session", events.filter { it.target == targetId }.all { it.session == SESSION_ID })
        assertTrue("no event may be dropped in a short round trip", events.all { it.dropped == 0 })

        harness.closeController()
        assertEquals(C.STATE_STOPPED, harness.awaitState(C.STATE_STOPPED).state)
        assertTrue("closing must destroy the session broker", harness.brokers.single().broker.isDestroyed)
    }

    /**
     * Feature `data_breakpoints` (3-Probe P10.2c, T229): `breakpoints.dataInfo` on a property of a local object, then
     * `breakpoints.setData`, and the write stops at the next line with reason `data_breakpoint`.
     * zh-CN: 特性 `data_breakpoints` (3-Probe P10.2c, T229): 对局部对象的属性调用 `breakpoints.dataInfo`, 再 `breakpoints.setData`, 写入后在下一行以
     * `data_breakpoint` 停下.
     */
    @Test
    fun relayRoundTripsADataBreakpoint() {
        requireConformanceEnvironment()
        val harness = harness(RELAY_SERVICE)
        harness.open()
        assertEquals(C.STATE_RUNNING, harness.awaitState(C.STATE_RUNNING).state)
        val features = harness.rawStatus().getStringArray(KEY_FAKE_BROKER_FEATURES).orEmpty().toSet()
        assertTrue("the broker must announce data_breakpoints", C.FEATURE_DATA_BREAKPOINTS in features)

        val script = File(dir, "data-breakpoint.js").apply {
            writeText(
                """
                function f(a) {
                    var b = { x: 1 };
                    var c = a + b.x;
                    b.x = 5;
                    c = c + b.x;
                    return c;
                }
                f(41);
                """.trimIndent() + "\n",
            )
        }
        val launched = harness.call(C.METHOD_TARGET_LAUNCH, JSONObject().put(F.PROGRAM, script.absolutePath).put(F.STOP_ON_ENTRY, false))
        val targetId = launched.getJSONObject(F.TARGET).getString(F.TARGET_ID)
        val breakpoints = harness.call(
            C.METHOD_BREAKPOINTS_SET,
            JSONObject().put(F.SOURCE, JSONObject().put(F.PATH, script.absolutePath)).put(F.BREAKPOINTS, JSONArray().put(JSONObject().put(F.LINE, BREAKPOINT_LINE))),
        ).getJSONArray(F.BREAKPOINTS)
        assertEquals(1, breakpoints.length())
        harness.call(C.METHOD_TARGET_CONFIGURATION_DONE, JSONObject())
        val stopped = harness.awaitEvent(C.DEBUG_EVENT_STOPPED) { it.target == targetId }
        assertEquals(C.STOP_REASON_BREAKPOINT, stopped.body.getString(F.REASON))
        val threadId = stopped.body.getInt(F.THREAD_ID)

        val top = harness.call(C.METHOD_STACK_FRAMES, JSONObject().put(F.THREAD_ID, threadId)).getJSONArray(F.STACK_FRAMES).getJSONObject(0)
        val scopes = harness.call(C.METHOD_STACK_SCOPES, JSONObject().put(F.FRAME_ID, top.getInt(F.ID))).getJSONArray(F.SCOPES)
        val locals = (0 until scopes.length()).map { scopes.getJSONObject(it) }.first { it.getString(F.KIND) == C.SCOPE_KIND_LOCALS }
        val variables = harness.call(C.METHOD_VARIABLES_LIST, JSONObject().put(F.VARIABLES_REFERENCE, locals.getInt(F.VARIABLES_REFERENCE))).getJSONArray(F.VARIABLES)
        val b = (0 until variables.length()).map { variables.getJSONObject(it) }.first { it.getString(F.NAME) == "b" }
        val info = harness.call(C.METHOD_BREAKPOINTS_DATA_INFO, JSONObject().put(F.VARIABLES_REFERENCE, b.getInt(F.VARIABLES_REFERENCE)).put(F.NAME, "x"))
        assertFalse("b.x must be watchable", info.isNull(F.DATA_ID))
        assertEquals("b.x", info.getString(F.DESCRIPTION))
        assertEquals(JSONArray().put(C.DATA_ACCESS_TYPE_WRITE).toString(), info.getJSONArray(F.ACCESS_TYPES).toString())
        val set = harness.call(
            C.METHOD_BREAKPOINTS_SET_DATA,
            JSONObject().put(F.BREAKPOINTS, JSONArray().put(JSONObject().put(F.DATA_ID, info.getString(F.DATA_ID)).put(F.ACCESS_TYPE, C.DATA_ACCESS_TYPE_WRITE))),
        ).getJSONArray(F.BREAKPOINTS)
        assertEquals(1, set.length())
        assertTrue("the data breakpoint must be verified", set.getJSONObject(0).getBoolean(F.VERIFIED))
        val dataBreakpointId = set.getJSONObject(0).getInt(F.ID)

        harness.call(C.METHOD_THREAD_CONTINUE, JSONObject().put(F.THREAD_ID, threadId))
        val hit = harness.awaitEvent(C.DEBUG_EVENT_STOPPED) { it.target == targetId && it.body.optString(F.REASON) == C.STOP_REASON_DATA_BREAKPOINT }
        assertEquals("b.x", hit.body.getString(F.TEXT))
        assertTrue("the description must give the value and the line of the write", hit.body.getString(F.DESCRIPTION).endsWith("b.x was set to 5 at line $DATA_WRITE_LINE"))
        val ids = hit.body.getJSONArray(F.HIT_BREAKPOINT_IDS)
        assertEquals(listOf(dataBreakpointId), (0 until ids.length()).map { ids.getInt(it) })
        val at = harness.call(C.METHOD_STACK_FRAMES, JSONObject().put(F.THREAD_ID, hit.body.getInt(F.THREAD_ID))).getJSONArray(F.STACK_FRAMES).getJSONObject(0)
        assertEquals(DATA_WRITE_LINE + 1, at.getInt(F.LINE))

        harness.call(C.METHOD_BREAKPOINTS_SET_DATA, JSONObject().put(F.BREAKPOINTS, JSONArray()))
        harness.call(C.METHOD_THREAD_CONTINUE, JSONObject().put(F.THREAD_ID, hit.body.getInt(F.THREAD_ID)))
        harness.awaitEvent(C.DEBUG_EVENT_TARGET_EXITED) { it.target == targetId }
        harness.call(C.METHOD_SESSION_CLOSE, JSONObject())
        harness.closeController()
        assertEquals(C.STATE_STOPPED, harness.awaitState(C.STATE_STOPPED).state)
    }

    @Test
    fun wrongContractVersionFailsTheOpenAndDestroysTheBroker() {
        requireConformanceEnvironment()
        val harness = harness(WRONG_CONTRACT_SERVICE)
        val error = runCatching { harness.open() }.exceptionOrNull()
        assertNotNull("opening a plugin with another contract version must fail", error)
        val failed = harness.awaitState(C.STATE_FAILED)
        assertEquals(C.ERROR_UNSUPPORTED_CONTRACT, failed.lastErrorCode)
        assertEquals(1, harness.openCalls.get())
        assertTrue(harness.brokers.single().broker.isDestroyed)
        assertTrue("no session may be opened", harness.sessions.isEmpty())
    }

    @Test
    fun pluginDeathDestroysTheBrokerAndRebinds() {
        requireConformanceEnvironment()
        val harness = harness(DEATH_SERVICE)
        harness.open()
        harness.awaitState(C.STATE_RUNNING)
        val died = harness.awaitStatus(DEATH_TIMEOUT_MILLIS) { it.state == C.STATE_STARTING && it.lastErrorCode == C.REASON_PLUGIN_DIED }
        assertNotNull(died.lastError)
        assertTrue("the dead session's broker must be destroyed", harness.brokers.first().broker.isDestroyed)
        harness.awaitCondition(REBIND_TIMEOUT_MILLIS, "a rebind after 1 s") { harness.openCalls.get() >= 2 }
        harness.closeController()
        harness.awaitStatus(STOP_TIMEOUT_MILLIS) { it.state == C.STATE_STOPPED }
        assertTrue("every broker must be destroyed after close", harness.brokers.all { it.broker.isDestroyed })
    }

    @Test
    fun aDebugRunHoldOpensTheListenerAndItsEndClosesIt() {
        requireConformanceEnvironment()
        val core = DebugCore.instance
        val previous = core.serverHost
        val harness = harness(RELAY_SERVICE)
        val installed = harness.controller.installAsDebugServerHost(core)
        try {
            val host = checkNotNull(core.serverHost)
            assertFalse(host.isRunning)
            val hold = checkNotNull(host.acquire(C.START_REASON_DEBUG_RUN))
            harness.awaitState(C.STATE_RUNNING)
            assertTrue(host.isRunning)
            hold.close()
            hold.close()
            harness.awaitStatus(STOP_TIMEOUT_MILLIS) { it.state == C.STATE_STOPPED }
            assertEquals(1, harness.openCalls.get())
        } finally {
            installed.close()
            core.serverHost = previous
        }
    }

    private fun harness(serviceClassName: String) = Harness(serviceClassName).also { harnesses += it }

    private fun requireConformanceEnvironment() {
        assumeTrue(
            "debug adapter Android conformance is opt-in; pass -e $ARG_ENABLED true",
            InstrumentationRegistry.getArguments().getString(ARG_ENABLED).toBoolean(),
        )
        assertTrue("the debug adapter fixture package is not installed", isPackageInstalled(FAKE_PACKAGE))
        val expected = ALL_SERVICES.map { ComponentName(FAKE_PACKAGE, it) }.toSet()
        val discovered = queryFixtureServices()
        assertEquals("fixture services must resolve through the contract action and category", expected, discovered.keys)
        discovered.forEach { (component, service) ->
            assertTrue("fixture service is not exported: $component", service.exported)
            assertTrue("fixture service is disabled: $component", service.enabled)
            assertEquals("fixture service must require the plugin permission: $component", DebugAdapterActions.PLUGIN_PERMISSION, service.permission)
        }
    }

    private fun queryFixtureServices(): Map<ComponentName, ServiceInfo> {
        val intent = Intent(DebugAdapterActions.SERVICE_ACTION).apply {
            addCategory(DebugAdapterActions.SERVICE_CATEGORY)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            setPackage(FAKE_PACKAGE)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentServices(intent, 0)
        }
        return resolved.mapNotNull { it.serviceInfo }.associateBy { ComponentName(it.packageName, it.name) }
    }

    private fun isPackageInstalled(packageName: String): Boolean = try {
        context.packageManager.getApplicationInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private data class LoggedEvent(val type: String, val session: Int?, val sequence: Long, val target: String?, val dropped: Int, val body: JSONObject)

    /** One controller over one fixture service, with every opened session, broker and tunnel answer recorded. */
    private inner class Harness(private val serviceClassName: String) : Closeable {

        val statuses = CopyOnWriteArrayList<DebugAdapterStatus>()
        val brokers = CopyOnWriteArrayList<DebugHostBrokerStub>()
        val sessions = CopyOnWriteArrayList<IDebugAdapterSession>()
        val openCalls = AtomicInteger()
        private val answers = LinkedBlockingQueue<Bundle>()
        private val bindings = CopyOnWriteArrayList<FixtureBinding>()
        private val callIds = AtomicLong()
        private val fakeUid = context.packageManager.getApplicationInfo(FAKE_PACKAGE, 0).uid

        val controller = DebugAdapterSessionController(
            context = context,
            listener = object : DebugAdapterSessionController.Listener {
                override fun onStatus(status: DebugAdapterStatus) {
                    statuses += status
                }

                override fun onEvent(event: DebugAdapterEvent) = Unit

                override fun onTunnelFrame(frame: Bundle) {
                    answers += frame
                }
            },
            brokerFactory = { _, relayPort -> DebugAdapterSessionController.defaultBroker(context, relayPort, fakeUid).also { brokers += it } },
            pluginAvailable = { true },
            openServer = { _, config, broker, callback ->
                openCalls.incrementAndGet()
                val binding = FixtureBinding.bind(context, serviceClassName).also { bindings += it }
                val session = try {
                    DebugAdapterPluginHost.openServerWithContract(binding.plugin, config, broker, callback)
                } catch (error: Throwable) {
                    binding.close()
                    throw error
                }
                sessions += session
                AidlPluginHost.LeasedCall(session, ServiceBindingLease { binding.close() }.also { it.markRegistered() })
            },
        )

        fun open(): DebugAdapterStatus = runBlocking { controller.open(DebugAdapterConfig(dapPort = DAP_PORT, relayPort = RELAY_PORT)) }

        fun closeController() = runBlocking { controller.close() }

        fun rawStatus(): Bundle = sessions.last().status

        /** Sends one broker call through the fixture and returns its result; a failed answer fails the test with its code. */
        fun call(method: String, arguments: JSONObject, usePipe: Boolean = false): JSONObject {
            val callId = callIds.incrementAndGet()
            val frame = Bundle().apply {
                putLong(KEY_FAKE_CALL_ID, callId)
                putString(KEY_FAKE_CALL_METHOD, method)
                putString(KEY_FAKE_CALL_ARGUMENTS_JSON, arguments.toString())
                putInt(KEY_FAKE_CALL_SESSION_ID, SESSION_ID)
                putBoolean(KEY_FAKE_CALL_USE_PIPE, usePipe)
            }
            runBlocking { controller.sendTunnelFrame(frame) }
            val deadline = System.currentTimeMillis() + CALL_TIMEOUT_MILLIS
            while (true) {
                val left = deadline - System.currentTimeMillis()
                val answer = answers.poll(left.coerceAtLeast(0), TimeUnit.MILLISECONDS) ?: throw AssertionError("$method: no answer within $CALL_TIMEOUT_MILLIS ms")
                if (answer.getLong(KEY_FAKE_CALL_ID) != callId) continue
                if (!answer.getBoolean(KEY_FAKE_RESPONSE_OK)) {
                    throw AssertionError("$method failed with ${answer.getString(KEY_FAKE_ERROR_CODE)}: ${answer.getString(KEY_FAKE_ERROR_MESSAGE)}")
                }
                return JSONObject(answer.getString(KEY_FAKE_RESPONSE_JSON) ?: "{}")
            }
        }

        fun events(): List<LoggedEvent> {
            val log = JSONObject(checkNotNull(rawStatus().getString(KEY_FAKE_EVENT_LOG_JSON)))
            val array = log.getJSONArray("events")
            return (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                LoggedEvent(
                    type = o.getString("type"),
                    session = if (o.isNull("session")) null else o.getInt("session"),
                    sequence = o.getLong("sequence"),
                    target = if (o.isNull("target")) null else o.getString("target"),
                    dropped = o.getInt("dropped"),
                    body = o.optJSONObject("body") ?: JSONObject(),
                )
            }
        }

        fun awaitEvent(type: String, predicate: (LoggedEvent) -> Boolean = { true }): LoggedEvent {
            var found: LoggedEvent? = null
            awaitCondition(EVENT_TIMEOUT_MILLIS, "a $type event") {
                found = events().firstOrNull { it.type == type && predicate(it) }
                found != null
            }
            return checkNotNull(found)
        }

        fun awaitState(state: String): DebugAdapterStatus = awaitStatus(OPEN_TIMEOUT_MILLIS) { it.state == state }

        fun awaitStatus(timeoutMillis: Long, predicate: (DebugAdapterStatus) -> Boolean): DebugAdapterStatus {
            var found: DebugAdapterStatus? = null
            awaitCondition(timeoutMillis, "a matching status (so far: ${statuses.map { it.state + "/" + it.lastErrorCode }})") {
                found = statuses.lastOrNull(predicate)
                found != null
            }
            return checkNotNull(found)
        }

        fun awaitCondition(timeoutMillis: Long, what: String, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (!condition()) {
                if (System.currentTimeMillis() > deadline) throw AssertionError("timed out after $timeoutMillis ms waiting for $what")
                Thread.sleep(POLL_MILLIS)
            }
        }

        override fun close() {
            runCatching { closeController() }
            bindings.forEach { it.close() }
        }
    }

    /** Exact-component binding to one fixture service; the strict host wrapper cannot reach the fixture. */
    private class FixtureBinding private constructor(
        private val context: Context,
        private val connection: ServiceConnection,
        val plugin: IDebugAdapterPlugin,
    ) : Closeable {

        private val closed = java.util.concurrent.atomic.AtomicBoolean(false)

        override fun close() {
            if (closed.compareAndSet(false, true)) runCatching { context.unbindService(connection) }
        }

        companion object {
            fun bind(context: Context, serviceClassName: String): FixtureBinding {
                val appContext = context.applicationContext
                val connected = CountDownLatch(1)
                val binderRef = AtomicReference<IBinder?>(null)
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                        binderRef.set(service)
                        connected.countDown()
                    }

                    override fun onServiceDisconnected(name: ComponentName?) = Unit

                    override fun onNullBinding(name: ComponentName?) {
                        connected.countDown()
                    }
                }
                val intent = Intent(DebugAdapterActions.SERVICE_ACTION).apply {
                    addCategory(DebugAdapterActions.SERVICE_CATEGORY)
                    component = ComponentName(FAKE_PACKAGE, serviceClassName)
                }
                check(appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)) { "bindService returned false for $serviceClassName" }
                if (!connected.await(BIND_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                    runCatching { appContext.unbindService(connection) }
                    error("the debug adapter fixture did not connect within $BIND_TIMEOUT_MILLIS ms: $serviceClassName")
                }
                val binder = binderRef.get() ?: run {
                    runCatching { appContext.unbindService(connection) }
                    error("the debug adapter fixture returned a null binding: $serviceClassName")
                }
                return FixtureBinding(appContext, connection, IDebugAdapterPlugin.Stub.asInterface(binder))
            }
        }
    }

    private companion object {
        const val ARG_ENABLED = "autojs.debugAdapter.conformance.enabled"
        const val FAKE_PACKAGE = "org.autojs.plugin.debug.adapter.fake"
        const val SERVICE_PACKAGE = "$FAKE_PACKAGE.service"
        const val RELAY_SERVICE = "$SERVICE_PACKAGE.RelayDebugAdapterService"
        const val WRONG_CONTRACT_SERVICE = "$SERVICE_PACKAGE.WrongContractVersionDebugAdapterService"
        const val DEATH_SERVICE = "$SERVICE_PACKAGE.DeathDebugAdapterService"
        val ALL_SERVICES = setOf(RELAY_SERVICE, WRONG_CONTRACT_SERVICE, DEATH_SERVICE)

        const val DAP_PORT = 9671
        const val RELAY_PORT = 9672
        const val SESSION_ID = 1
        const val BREAKPOINT_LINE = 3
        const val DATA_WRITE_LINE = 4
        const val MIN_BROKER_METHODS = 20

        // Fixture vocabulary, documented in test-apps/debug-adapter-conformance/README.md.
        const val KEY_FAKE_CALL_ID = "fakeCallId"
        const val KEY_FAKE_CALL_METHOD = "fakeCallMethod"
        const val KEY_FAKE_CALL_ARGUMENTS_JSON = "fakeCallArgumentsJson"
        const val KEY_FAKE_CALL_SESSION_ID = "fakeCallSessionId"
        const val KEY_FAKE_CALL_USE_PIPE = "fakeCallUsePipe"
        const val KEY_FAKE_RESPONSE_OK = "fakeResponseOk"
        const val KEY_FAKE_RESPONSE_JSON = "fakeResponseJson"
        const val KEY_FAKE_ERROR_CODE = "fakeErrorCode"
        const val KEY_FAKE_ERROR_MESSAGE = "fakeErrorMessage"
        const val KEY_FAKE_BROKER_INFO_RECEIVED = "fakeBrokerInfoReceived"
        const val KEY_FAKE_BROKER_CONTRACT_VERSION = "fakeBrokerContractVersion"
        const val KEY_FAKE_BROKER_METHOD_COUNT = "fakeBrokerMethodCount"
        const val KEY_FAKE_BROKER_FEATURES = "fakeBrokerFeatures"
        const val KEY_FAKE_TUNNEL_PEER_ADDRESS = "fakeTunnelPeerAddress"
        const val TUNNEL_ID = 7L
        const val KEY_FAKE_EVENT_LOG_JSON = "fakeEventLogJson"

        const val BIND_TIMEOUT_MILLIS = 10_000L
        const val OPEN_TIMEOUT_MILLIS = 20_000L
        const val CALL_TIMEOUT_MILLIS = 20_000L
        const val EVENT_TIMEOUT_MILLIS = 20_000L
        const val STOP_TIMEOUT_MILLIS = 10_000L
        const val DEATH_TIMEOUT_MILLIS = 10_000L
        const val REBIND_TIMEOUT_MILLIS = 15_000L
        const val POLL_MILLIS = 50L
    }
}
