package org.autojs.autojs.core.plugin.debug

import android.content.Context
import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * `target.launch` with engine `node` against the installed Node.js runtime plugin (3-Probe P2.6), through the broker that
 * [DebugAdapterSessionController.defaultBroker] builds. Driven by `tools/debug/node_debug_launch_check.py`, which picks the case
 * with `-e autojs.debugNode.expect <case>` and, for `port`, the program with `-e autojs.debugNode.program text|cjs|esm|ts`:
 * - `too_old`: an older plugin answers engine_unavailable "too old".
 * - `port`: the launch answers with the inspector port, published as an instrumentation status; the test waits until a CDP
 *   client on the computer (over `adb forward`) has released the launch and the script has ended. `text` launches a script
 *   text, `cjs` / `esm` / `ts` a `.cjs` / `.mjs` / `.ts` file (the TypeScript one compiled like a normal run, Q80 B).
 *   Every text runs as a file in a directory of its own (Q98 B, Q138 A): the entry URL is a `file:` URL inside the remote
 *   root (the sandbox in which the Node.js runtime plugin mirrors that directory), reported as `debugNodeEntry`
 *   (`debugNodeEntryUrl` for the client to break by URL), and the directory in the cache of AutoJs6 is gone once the target
 *   exited (`debugNodeTemp`).
 * - `ts_throw`: a `.ts` file that throws on its line 2; the stack the host maps for the run names that line.
 * - `ts_syntax`: a `.ts` file that does not compile answers launch_failed with the compiler errors.
 * - `tasklist`: the launch is listed among the running scripts, and a stop there ends the target (Q79 B).
 * Only ports, ids, codes, file names and line numbers are reported; the script text and its output are not logged.
 * zh-CN: 针对已安装的 Node.js 运行时插件测试引擎为 `node` 的 `target.launch` (3-Probe P2.6), 经由 [DebugAdapterSessionController.defaultBroker]
 * 构建的 broker. 由 `tools/debug/node_debug_launch_check.py` 驱动, 以 `-e autojs.debugNode.expect <用例>` 选择用例, `port` 还以
 * `-e autojs.debugNode.program text|cjs|esm|ts` 选择程序:
 * - `too_old`: 旧版插件答 engine_unavailable "版本过低".
 * - `port`: 启动应答带 Inspector 端口, 作为 instrumentation 状态发布; 测试等电脑上的 CDP 客户端 (经 `adb forward`) 放行启动并等脚本结束.
 *   `text` 启动脚本文本, `cjs` / `esm` / `ts` 启动 `.cjs` / `.mjs` / `.ts` 文件 (TypeScript 文件与普通运行一样编译, Q80 B).
 *   每段文本都以单独目录里的文件运行 (Q98 B, Q138 A): 入口 URL 是远程根目录 (Node.js 运行时插件镜像该目录的沙箱) 内的 `file:` URL,
 *   报告为 `debugNodeEntry` (`debugNodeEntryUrl` 供客户端按 URL 下断点), 目标结束后 AutoJs6 缓存中的该目录已删除 (`debugNodeTemp`).
 * - `ts_throw`: 在第 2 行抛出的 `.ts` 文件; 宿主为该次运行换算的堆栈指向这一行.
 * - `ts_syntax`: 不能编译的 `.ts` 文件答 launch_failed, 带编译错误.
 * - `tasklist`: 启动列在运行中脚本里, 从那里停止使目标结束 (Q79 B).
 * 只报告端口, id, 错误码, 文件名与行号, 不记录脚本文本与输出.
 */
class DebugNodeLaunchDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private var stub: DebugHostBrokerStub? = null
    private val events = CopyOnWriteArrayList<DebugBrokerEvent>()
    private val requestIds = AtomicLong()
    private var programDirectory: File? = null
    private var remoteRoot: String? = null
    private var globalListener: ScriptExecutionListener? = null

    @After
    fun tearDown() {
        stub?.broker?.destroy("test_end")
        globalListener?.let { ScriptEngineService.getInstance()?.unregisterGlobalScriptExecutionListener(it) }
        programDirectory?.deleteRecursively()
    }

    // The text directories of the launcher in the cache of AutoJs6. zh-CN: 启动器在 AutoJs6 缓存中的文本目录.
    private fun textDirectories(): Set<String> = context.cacheDir.listFiles()
        ?.filter { it.isDirectory && it.name.startsWith(BridgeDebugNodeLauncher.TEXT_DIRECTORY_PREFIX) }
        ?.map { it.name }?.toSet() ?: emptySet()

    @Test
    fun anOlderPluginAnswersEngineUnavailableTooOld() {
        requireCase(CASE_TOO_OLD)
        val broker = openBroker()
        assertTrue("node_launch must be advertised", C.FEATURE_NODE_LAUNCH in broker.info().features)
        val response = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(PROGRAM_TEXT), LAUNCH_ANSWER_TIMEOUT_MS)
        assertFalse("an older plugin must refuse the debug launch", response.ok)
        assertEquals(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, response.errorCode)
        assertTrue("message: ${response.errorMessage?.take(160)}", response.errorMessage.orEmpty().startsWith(DebugNodeLaunchErrors.MESSAGE_TOO_OLD))
        assertTrue(response.errorMessage.orEmpty().contains(DebugNodeLaunchErrors.DEBUG_LAUNCH_UNSUPPORTED))
        report("debugNodeResult", "too_old code=${response.errorCode}")
    }

    @Test
    fun aDebugLaunchAnnouncesItsPortAndEndsAfterTheFrontendReleasesIt() {
        requireCase(CASE_PORT)
        val program = InstrumentationRegistry.getArguments().getString(ARG_PROGRAM) ?: PROGRAM_TEXT
        assertTrue("program $program", program == PROGRAM_TEXT || program in PORT_PROGRAMS)
        val broker = openBroker()
        val textDirectoriesBefore = textDirectories()
        val startedAt = System.currentTimeMillis()
        val (targetId, _) = launchAndAnnounce(broker, program, startedAt)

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
        // A text ran as a file in a directory of its own under the cache of AutoJs6, gone with the launch (Q98 B, Q138 A);
        // the remote root is the sandbox of the Node.js runtime plugin that mirrors it. zh-CN: 文本以 AutoJs6 缓存下单独目录里的文件运行,
        // 该目录随启动结束删除 (Q98 B, Q138 A); 远程根目录是 Node.js 运行时插件镜像它的沙箱.
        val temp = if (program == PROGRAM_TEXT || program in TEXT_PROGRAMS) {
            assertNotNull("no remote root", remoteRoot)
            val left = textDirectories() - textDirectoriesBefore
            assertTrue("the text directory is left after the launch: ${left.size}", left.isEmpty())
            "gone"
        } else "none"
        report("debugNodeTemp", temp)
        report("debugNodeResult", "ended program=$program exitCode=0 temp=$temp elapsedMs=${System.currentTimeMillis() - startedAt}")
    }

    @Test
    fun aThrowingTypeScriptEntryReportsItsTypeScriptLine() {
        requireCase(CASE_TS_THROW)
        val program = InstrumentationRegistry.getArguments().getString(ARG_PROGRAM) ?: PROGRAM_TS
        assertTrue("program $program", program in THROW_PROGRAMS)
        val stacks = LinkedBlockingQueue<String>()
        listenForNodeFailures(stacks)
        val broker = openBroker()
        val startedAt = System.currentTimeMillis()
        val (targetId, _) = launchAndAnnounce(broker, "${program}_throw", startedAt)

        val exited = awaitEvent(C.DEBUG_EVENT_TARGET_EXITED, targetId, EXIT_TIMEOUT_MS)
        assertNotNull("no targetExited for $targetId within ${EXIT_TIMEOUT_MS} ms", exited)
        val error = JSONObject(exited!!.bodyJson).optString(F.ERROR)
        assertTrue("the error of the throw is missing", error.contains(THROW_MARKER))
        val stack = stacks.poll(EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        assertNotNull("no mapped stack for the failed run", stack)
        val frame = TS_FRAME.find(stack!!)
        val generated = stack.contains(GENERATED_NAME_PART)
        report("debugNodeStack", "${frame?.value ?: "none"} generatedFrames=$generated")
        assertNotNull("no frame of the TypeScript entry in the mapped stack (generated frames: $generated)", frame)
        assertEquals("the throw is on line $THROW_LINE of the entry", THROW_LINE.toString(), frame!!.groupValues[1])
        report("debugNodeResult", "ts_throw program=$program frame=${frame.value} elapsedMs=${System.currentTimeMillis() - startedAt}")
    }

    @Test
    fun aTypeScriptEntryThatDoesNotCompileAnswersLaunchFailed() {
        requireCase(CASE_TS_SYNTAX)
        val broker = openBroker()
        val response = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(PROGRAM_TS_SYNTAX), LAUNCH_ANSWER_TIMEOUT_MS)
        assertFalse("a TypeScript entry that does not compile must not launch", response.ok)
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, response.errorCode)
        val message = response.errorMessage.orEmpty()
        assertTrue("message: ${message.take(80)}", message.startsWith(BridgeDebugNodeLauncher.MESSAGE_TYPESCRIPT_FAILED))
        val codes = TS_CODE.findAll(message).map { it.value }.distinct().toList()
        assertTrue("no TypeScript error code in the message", codes.isNotEmpty())
        // A single .ts file outside a Node.js project is refused like in a normal run (only .mts / .cts compile alone).
        // zh-CN: Node.js 项目之外的单个 .ts 文件与普通运行一样被拒绝 (单文件只编译 .mts / .cts).
        val single = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(PROGRAM_TS_SINGLE), LAUNCH_ANSWER_TIMEOUT_MS)
        assertFalse("a single .ts file must not launch", single.ok)
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, single.errorCode)
        assertTrue("message: ${single.errorMessage?.take(80)}", single.errorMessage.orEmpty().contains(SINGLE_TS_REFUSAL))
        // A text named .ts is refused the same way (Q98 B). zh-CN: 名为 .ts 的文本同样被拒绝 (Q98 B).
        val text = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(PROGRAM_TEXT_TS), LAUNCH_ANSWER_TIMEOUT_MS)
        assertFalse("a text named .ts must not launch", text.ok)
        assertEquals(C.DEBUG_ERROR_LAUNCH_FAILED, text.errorCode)
        assertTrue("message: ${text.errorMessage?.take(80)}", text.errorMessage.orEmpty().contains(SINGLE_TS_REFUSAL))
        report("debugNodeResult", "launch_failed codes=${codes.joinToString(",")} namesFile=${message.contains(TS_NAME)} singleTs=refused textTs=refused")
    }

    @Test
    fun aStopFromTheTaskListEndsTheLaunch() {
        requireCase(CASE_TASKLIST)
        val service = requireNotNull(ScriptEngineService.getInstance()) { "no script service" }
        val broker = openBroker()
        val response = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(PROGRAM_TEXT), LAUNCH_ANSWER_TIMEOUT_MS)
        assertTrue("launch failed: ${response.errorCode} ${response.errorMessage?.take(160)}", response.ok)
        val result = JSONObject(response.resultJson!!)
        val targetId = result.getJSONObject(F.TARGET).getString(F.TARGET_ID)
        val executionId = result.getJSONObject(F.NODE).getString(F.EXECUTION_ID)
        // The inspector waits for a frontend; the launch is one of the running scripts meanwhile.
        // zh-CN: Inspector 正在等待前端; 此时该启动是运行中脚本之一.
        val listed = service.scriptExecutions.firstOrNull { it.config?.nodeDebugLaunch?.executionId == executionId }
        assertNotNull("the launch is not among the running scripts", listed)
        val engine = listed!!.engine
        assertTrue("engine ${engine?.javaClass?.simpleName}", engine is NodePluginJavaScriptEngine)

        val stoppedAt = System.currentTimeMillis()
        engine!!.forceStop()
        val exited = awaitEvent(C.DEBUG_EVENT_TARGET_EXITED, targetId, EVENT_TIMEOUT_MS * 3)
        assertNotNull("no targetExited for $targetId after the stop", exited)
        val exitedMs = System.currentTimeMillis() - stoppedAt
        val error = JSONObject(exited!!.bodyJson).optString(F.ERROR)
        assertTrue("error: ${error.take(160)}", error.contains("cancel", ignoreCase = true))
        val gone = awaitCondition(EVENT_TIMEOUT_MS) { service.scriptExecutions.none { it.id == listed.id } }
        assertTrue("the stopped launch is still among the running scripts", gone)
        val list = JSONObject(call(broker, C.METHOD_TARGETS_LIST, "{}", EVENT_TIMEOUT_MS).resultJson!!)
        assertFalse("a stopped Node.js launch is not listed", list.toString().contains(targetId))
        report("debugNodeResult", "tasklist listed=true exitedMs=$exitedMs error=cancelled")
    }

    @Test
    fun aRhinoChildOfANodeLaunchNamesItAsItsParent() {
        requireCase(CASE_NODE_CHILD)
        val broker = openBroker()
        val startedAt = System.currentTimeMillis()
        val (targetId, _) = launchAndAnnounce(broker, PROGRAM_NODE_CHILD, startedAt)
        // The computer side releases the launch; the script starts a Rhino script through the engines bridge (Q99 B).
        // zh-CN: 电脑端放行启动; 脚本经 engines 桥启动一个 Rhino 脚本 (Q99 B).
        val deadline = System.currentTimeMillis() + EXIT_TIMEOUT_MS
        var child: DebugBrokerEvent? = null
        while (child == null && System.currentTimeMillis() < deadline) {
            child = events.firstOrNull { it.type == C.DEBUG_EVENT_TARGET_STARTED && it.targetId?.startsWith("rhino:") == true }
            if (child == null) Thread.sleep(50)
        }
        assertNotNull("no Rhino child target (events: ${events.joinToString { "${it.type}:${it.targetId}" }.take(300)})", child)
        val parent = JSONObject(child!!.bodyJson).getJSONObject(F.TARGET).optString(F.PARENT_TARGET_ID)
        assertEquals(targetId, parent)
        assertNotNull("no targetExited for $targetId", awaitEvent(C.DEBUG_EVENT_TARGET_EXITED, targetId, EXIT_TIMEOUT_MS))
        report("debugNodeResult", "child parent=${if (parent == targetId) "node" else "other"} childSession=${child.sessionId}")
    }

    /** Launches [program], checks the answer and publishes the inspector port. zh-CN: 启动 [program], 检查应答并发布 Inspector 端口. */
    private fun launchAndAnnounce(broker: DebugHostBroker, program: String, startedAt: Long): Pair<String, Int> {
        val response = call(broker, C.METHOD_TARGET_LAUNCH, launchArguments(program), LAUNCH_ANSWER_TIMEOUT_MS)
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
        // The entry: scheme, whether it lies inside the remote root, file name; the full URL only for the client.
        // zh-CN: 入口: 协议, 是否位于远程根目录内, 文件名; 完整 URL 只给客户端用.
        val entryUrl = node.optString(F.INSPECTOR_ENTRY_URL)
        remoteRoot = node.optString(F.INSPECTOR_REMOTE_ROOT).takeIf { it.isNotEmpty() }
        val entryPath = runCatching { java.net.URI(entryUrl).path }.getOrNull()
        val inRoot = remoteRoot != null && entryPath != null && File(entryPath).parentFile?.canonicalPath == File(remoteRoot!!).canonicalPath
        report("debugNodeEntry", "scheme=${entryUrl.substringBefore(':', "none")} inRoot=${if (inRoot) "yes" else "no"} name=${entryUrl.substringAfterLast('/')}")
        report("debugNodeEntryUrl", entryUrl)
        // The computer side reads this status, forwards the port and attaches.
        // zh-CN: 电脑端读取这条状态, 转发端口并附加.
        report("debugNodePort", port.toString())
        report("debugNodeAnsweredMs", (System.currentTimeMillis() - startedAt).toString())
        return targetId to port
    }

    /**
     * Puts the mapped error stack of every failed Node.js run into [stacks] (the engine keeps the last plugin result).
     * zh-CN: 把每次失败的 Node.js 运行换算后的错误堆栈放进 [stacks] (引擎保留最近一次插件结果).
     */
    private fun listenForNodeFailures(stacks: LinkedBlockingQueue<String>) {
        val listener = object : ScriptExecutionListener {
            override fun onStart(execution: ScriptExecution) = Unit
            override fun onSuccess(execution: ScriptExecution, result: Any?) = Unit
            override fun onException(execution: ScriptExecution, e: Throwable) {
                val engine = execution.engine as? NodePluginJavaScriptEngine ?: return
                engine.lastPluginScriptResult?.errorStack?.let(stacks::put)
            }
        }
        assertTrue(requireNotNull(ScriptEngineService.getInstance()).registerGlobalScriptExecutionListener(listener))
        globalListener = listener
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

    private fun launchArguments(program: String): String {
        val arguments = JSONObject().put(F.ENGINE, C.ENGINE_NODE).put(F.STOP_ON_ENTRY, true)
        if (program == PROGRAM_TEXT) return arguments.put(F.CONTENT, SCRIPT).put(F.NAME, SCRIPT_NAME).toString()
        if (program == PROGRAM_NODE_CHILD) {
            // The engines bridge needs the project to declare it (node.permissions). zh-CN: engines 桥要求项目声明 (node.permissions).
            val root = File(context.cacheDir, PROGRAM_DIRECTORY).apply { deleteRecursively() }
            programDirectory = root
            val directory = File(root, "child-project").apply { mkdirs() }
            File(directory, "project.json").writeText(
                """{"type":"node","main":"$SCRIPT_NAME","node":{"permissions":["engines","engines.exec"]}}""",
            )
            File(directory, "package.json").writeText("""{"type":"commonjs"}""")
            val file = File(directory, SCRIPT_NAME).apply { writeText(CHILD_SCRIPT) }
            return arguments.put(F.STOP_ON_ENTRY, false).put(F.NODE_CHILD_TARGETS, true).put(F.PROGRAM, file.path).toString()
        }
        TEXT_PROGRAMS[program]?.let { (name, text) -> return arguments.put(F.CONTENT, text).put(F.NAME, name).toString() }
        val (name, text) = requireNotNull(PROGRAMS[program]) { "unknown program $program" }
        val root = File(context.cacheDir, PROGRAM_DIRECTORY).apply { deleteRecursively() }
        programDirectory = root
        // A project program sits in a Node.js project (project.json of type node, CommonJS package), the others alone.
        // zh-CN: 项目程序放在 Node.js 项目里 (type 为 node 的 project.json, CommonJS 包), 其余程序单独放置.
        val directory = File(root, if (program in PROJECT_PROGRAMS) "project" else "single").apply { mkdirs() }
        if (program in PROJECT_PROGRAMS) {
            File(directory, "project.json").writeText("""{"type":"node","main":"$name"}""")
            File(directory, "package.json").writeText("""{"type":"commonjs"}""")
        }
        val file = File(directory, name).apply { writeText(text) }
        return arguments.put(F.PROGRAM, file.path).toString()
    }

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

    private fun awaitCondition(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(50)
        }
        return condition()
    }

    private fun report(key: String, value: String) {
        Log.i(TAG, "$key=$value")
        InstrumentationRegistry.getInstrumentation().sendStatus(STATUS_CODE, Bundle().apply { putString(key, value) })
    }

    private companion object {
        const val TAG = "DebugNodeLaunch"
        const val ARG_EXPECT = "autojs.debugNode.expect"
        const val ARG_PROGRAM = "autojs.debugNode.program"
        const val CASE_TOO_OLD = "too_old"
        const val CASE_PORT = "port"
        const val CASE_TS_THROW = "ts_throw"
        const val CASE_TS_SYNTAX = "ts_syntax"
        const val CASE_TASKLIST = "tasklist"
        const val CASE_NODE_CHILD = "node_child"
        const val PROGRAM_NODE_CHILD = "node_child"
        const val PROGRAM_TEXT = "text"
        const val PROGRAM_TS = "ts"
        const val PROGRAM_TS_SYNTAX = "ts_syntax"
        const val PROGRAM_TS_SINGLE = "ts_single"
        const val PROGRAM_TEXT_TS = "text_ts"
        const val SINGLE_TS_REFUSAL = "Single-file Node .ts compilation"
        const val PROGRAM_DIRECTORY = "probe-node-launch"
        const val STATUS_CODE = 2
        const val SESSION_ID = 1
        const val RELAY_PORT = 9672
        const val CLIENT_NAME = "node-launch-device-test"
        const val SCRIPT_NAME = "probe-node-launch.js"
        const val TS_NAME = "probe-node-launch.ts"
        const val GENERATED_NAME_PART = ".generated."
        const val THROW_MARKER = "probe-node-throw"
        const val THROW_LINE = 2
        const val LAUNCH_ANSWER_TIMEOUT_MS = 60_000L
        const val EVENT_TIMEOUT_MS = 10_000L
        const val EXIT_TIMEOUT_MS = 120_000L

        val TS_FRAME = Regex("""probe-node-launch\.[cm]?ts:(\d+)""")
        val TS_CODE = Regex("""\bTS\d{4,5}\b""")

        // "Break on start" stops on line 0; the client then breaks on line 2 and reads b (42) on that frame without printing it.
        // zh-CN: "Break on start" 停在第 0 行; 客户端随后在第 2 行断下, 在该帧上读取 b (42), 不打印.
        val SCRIPT = listOf(
            "const a = 20;",
            "const b = a + 22;",
            "console.log('probe-node-sum=' + b);",
        ).joinToString("\n", postfix = "\n")

        // The same lines in TypeScript: the client maps line 2 through the inline source map (Q80 B).
        // zh-CN: 同样几行的 TypeScript 版本: 客户端经内联源映射换算第 2 行 (Q80 B).
        val TS_SCRIPT = listOf(
            "const a: number = 20;",
            "const b: number = a + 22;",
            "console.log('probe-node-sum=' + b);",
        ).joinToString("\n", postfix = "\n")

        // Starts a Rhino script through the engines bridge and waits until the host has started it (Q99 B).
        // zh-CN: 经 engines 桥启动一个 Rhino 脚本, 等宿主启动它之后再结束 (Q99 B).
        val CHILD_SCRIPT = listOf(
            "const engines = require('engines');",
            "(async () => { await engines.execScript('probe-node-child', '\"rhino\";\\nvar ok = 1;'); })();",
        ).joinToString("\n", postfix = "\n")

        // Throws on line 2 (1-based). zh-CN: 在第 2 行 (从 1 计数) 抛出.
        val TS_THROW = listOf(
            "const a: number = 20;",
            "throw new Error('$THROW_MARKER ' + a);",
        ).joinToString("\n", postfix = "\n")

        val TS_SYNTAX = listOf(
            "const a: number = ;",
            "console.log(a);",
        ).joinToString("\n", postfix = "\n")

        // `ts`, `ts_throw` and `ts_syntax` are the entry of a Node.js project; the rest are single files.
        // zh-CN: `ts`, `ts_throw` 与 `ts_syntax` 是 Node.js 项目的入口, 其余是单个文件.
        val PROGRAMS = mapOf(
            "cjs" to ("probe-node-launch.cjs" to SCRIPT),
            "esm" to ("probe-node-launch.mjs" to SCRIPT),
            PROGRAM_TS to (TS_NAME to TS_SCRIPT),
            "cts" to ("probe-node-launch.cts" to TS_SCRIPT),
            "mts" to ("probe-node-launch.mts" to TS_SCRIPT),
            "ts_throw" to (TS_NAME to TS_THROW),
            "cts_throw" to ("probe-node-launch.cts" to TS_THROW),
            PROGRAM_TS_SYNTAX to (TS_NAME to TS_SYNTAX),
            PROGRAM_TS_SINGLE to (TS_NAME to TS_SCRIPT),
            "js" to (SCRIPT_NAME to SCRIPT),
            "jsproj" to (SCRIPT_NAME to SCRIPT),
        )

        // Texts launched under a TypeScript name (Q98 B) or a Node.js script name (Q138 A).
        // zh-CN: 以 TypeScript 名字 (Q98 B) 或 Node.js 脚本名 (Q138 A) 启动的文本.
        val TEXT_PROGRAMS = mapOf(
            "text_mts" to ("probe-node-launch.mts" to TS_SCRIPT),
            "text_cts" to ("probe-node-launch.cts" to TS_SCRIPT),
            PROGRAM_TEXT_TS to (TS_NAME to TS_SCRIPT),
            "text_node" to ("probe-node-launch.node.js" to SCRIPT),
            "text_mjs" to ("probe-node-launch.mjs" to SCRIPT),
            "text_cjs" to ("probe-node-launch.cjs" to SCRIPT),
        )
        val PROJECT_PROGRAMS = setOf(PROGRAM_TS, "ts_throw", PROGRAM_TS_SYNTAX, "jsproj")
        val PORT_PROGRAMS = setOf("cjs", "esm", PROGRAM_TS, "cts", "mts", "js", "jsproj", "text_mts", "text_cts", "text_node", "text_mjs", "text_cjs")
        val THROW_PROGRAMS = setOf(PROGRAM_TS, "cts")
    }
}
