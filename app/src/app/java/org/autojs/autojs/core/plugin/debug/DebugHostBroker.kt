package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.BreakpointInfo
import org.autojs.autojs.core.debug.BreakpointProblem
import org.autojs.autojs.core.debug.BreakpointRequest
import org.autojs.autojs.core.debug.DataAccessType
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointProblem
import org.autojs.autojs.core.debug.DataBreakpointRequest
import org.autojs.autojs.core.debug.DebugChildEvent
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugEventListener
import org.autojs.autojs.core.debug.DebugException
import org.autojs.autojs.core.debug.DebugExternalParent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugSourceInfo
import org.autojs.autojs.core.debug.DebugSourceKind
import org.autojs.autojs.core.debug.DebugSourceLanguage
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugSourceOrigin
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugThreadRole
import org.autojs.autojs.core.debug.DebugThreadState
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.core.debug.ExceptionFilter
import org.autojs.autojs.core.debug.StepKind
import org.autojs.autojs.core.debug.VariablesFilter
import org.autojs.autojs.runtime.exception.ScriptCompilationException
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields as F

/**
 * The host side of `IDebugHostBroker` without Binder types (3-Probe P2.2): maps the broker methods of debug adapter
 * contract v1 onto the debug core, keeps per-session handles, and queues events for the one subscribed sink.
 *
 * - Identifiers (T87): `targetId` is `rhino:<executionId>` or `node:<n>`; `threadId` is unique per broker; `frameId`,
 *   `variablesReference` and `sourceReference` are unique per session and never reused. Breakpoint ids are per session.
 * - Order (T88): requests of one session run one after another in arrival order; `target.launch` and `target.attach` with
 *   `waitForTarget` run beside that lane so they do not block it. The broker never calls the core while holding its own lock.
 * - Errors (T89): see [DebugBrokerErrors]. Events (T90): see [DebugBrokerEventQueue]; sequence numbers start at 1 per broker.
 * - Breakpoints and exception filters belong to the session (T91) and are applied to every target it controls, also to
 *   targets attached later.
 * - Behaviour of the core is passed through unchanged (Q31.3, Q45, Q56 - Q59).
 *
 * zh-CN: 不含 Binder 类型的 `IDebugHostBroker` 宿主端 (3-Probe P2.2): 把调试适配器契约 v1 的 broker 方法映射到调试核心,
 * 维护每个会话的句柄, 并为唯一的订阅端排队事件. 标识符 (T87): `targetId` 为 `rhino:<executionId>` 或 `node:<n>`;
 * `threadId` 在 broker 内唯一; `frameId`, `variablesReference`, `sourceReference` 在会话内唯一且不复用; 断点 id 按会话分配.
 * 顺序 (T88): 同一会话的请求按到达顺序逐个执行; `target.launch` 与带 `waitForTarget` 的 `target.attach` 在通道之外执行,
 * 不阻塞通道; broker 持有自身锁时从不调用核心. 错误见 [DebugBrokerErrors] (T89); 事件见 [DebugBrokerEventQueue] (T90),
 * 序号按 broker 从 1 开始. 断点与异常过滤器属于会话 (T91), 作用于会话控制的全部目标, 包括之后附加的目标. 核心的既定行为
 * 原样透传 (Q31.3, Q45, Q56 - Q59).
 */
class DebugHostBroker(
    private val backend: DebugBrokerBackend,
    private val hostVersionCode: Long,
    private val hostVersionName: String,
    private val nodeLauncher: DebugNodeLauncher? = null,
    /** The relay port of the plugin's current status (P2.6). zh-CN: 插件当前状态里的中继端口 (P2.6). */
    private val relayPort: () -> Int = { C.DEFAULT_RELAY_PORT },
    /** Engine of `target.launch` with engine `auto`. zh-CN: 引擎为 `auto` 的 `target.launch` 所用的引擎. */
    private val engineOf: (DebugBrokerProgram) -> String = { C.ENGINE_RHINO },
    private val executor: ExecutorService = DebugBrokerExecutors.newExecutor(),
    private val clock: () -> Long = System::currentTimeMillis,
    val brokerId: String = UUID.randomUUID().toString(),
) {

    private val lock = Any()
    private val sessions = LinkedHashMap<Int, Session>()
    private val watches = HashMap<Int, TargetWatch>()
    private val exited = HashSet<Int>()
    private val waits = ArrayList<AttachWait>()
    private val nodeTargets = LinkedHashMap<String, NodeTarget>()
    private var nodeCounter = 0
    private val threadIds = HashMap<Long, Int>()
    private val threadKeys = HashMap<Int, Long>()
    private val threadInfos = HashMap<Int, DebugThreadInfo>()
    private var threadCounter = 0

    @Volatile
    var isDestroyed = false
        private set

    @Volatile
    private var destroyReason: String? = null

    private val events = DebugBrokerEventQueue<Pending> { it is Pending.Core && it.event is DebugEvent.Output }
    private val draining = AtomicBoolean()
    private val sequence = AtomicLong()

    @Volatile
    private var carriedDrops = 0

    @Volatile
    private var sink: ((DebugBrokerEvent) -> Unit)? = null

    private val coreListener = object : DebugBrokerBackend.Listener {
        override fun onTargetRegistered(target: DebugBrokerBackend.Target) = targetRegistered(target)
        override fun onTargetUnregistered(target: DebugBrokerBackend.Target) = targetUnregistered(target)
    }

    private val lease: AutoCloseable = backend.enable(coreListener)

    init {
        backend.targets().forEach { watch(it) }
    }

    /** `target.attach` calls waiting for a target, for tests. zh-CN: 正在等待目标的 `target.attach` 数目, 供测试使用. */
    internal val waitingAttachCount: Int get() = synchronized(lock) { waits.size }

    /**
     * The methods this broker serves: [METHODS], and [DATA_METHODS] when the backend supports data breakpoints (3-Probe
     * P10.2c). zh-CN: 本 broker 提供的方法: [METHODS], 后端支持数据断点时再加 [DATA_METHODS] (3-Probe P10.2c).
     */
    private val methods: List<String> = if (backend.supportsDataBreakpoints) METHODS + DATA_METHODS else METHODS

    // ---------------------------------------------------------------- public surface

    fun info(): DebugBrokerInfo = DebugBrokerInfo(
        brokerId = brokerId,
        hostVersionCode = hostVersionCode,
        hostVersionName = hostVersionName,
        methods = methods,
        engines = if (nodeLauncher != null) listOf(C.ENGINE_RHINO, C.ENGINE_NODE) else listOf(C.ENGINE_RHINO),
        features = FEATURES + listOfNotNull(
            C.FEATURE_UI_THREAD_PAUSE.takeIf { backend.supportsUiThreadPause },
            C.FEATURE_CHILD_SESSIONS.takeIf { backend.supportsChildSessions },
            C.FEATURE_NODE_LAUNCH.takeIf { nodeLauncher != null },
            C.FEATURE_NODE_CHILD_TARGETS.takeIf { nodeLauncher != null && backend.supportsNodeChildTargets },
            C.FEATURE_DATA_BREAKPOINTS.takeIf { backend.supportsDataBreakpoints },
        ),
        exceptionFilters = ExceptionFilter.entries.map { it.key },
        evaluateContexts = EvaluateContext.entries.map { it.key },
    )

    /**
     * Sets the one event sink (null stops delivery; events keep queueing up to the limit).
     * zh-CN: 设置唯一的事件订阅端 (null 表示暂停投递, 事件继续排队直到上限).
     */
    fun subscribe(sink: ((DebugBrokerEvent) -> Unit)?) {
        if (isDestroyed) return
        this.sink = sink
        scheduleDrain()
    }

    /**
     * Handles one request; [callback] gets exactly one response, possibly on another thread.
     * zh-CN: 处理一个请求; [callback] 恰好收到一个应答, 可能在其他线程上.
     */
    fun dispatch(request: DebugBrokerRequest, callback: (DebugBrokerResponse) -> Unit) {
        val method = request.method
        if (method !in methods) {
            answer(callback, DebugBrokerResponse.failure(request.requestId, C.DEBUG_ERROR_UNSUPPORTED_METHOD, DebugBrokerErrors.clip("method not served: $method")))
            return
        }
        var early: DebugBrokerResponse? = null
        var accepted: Pair<Session, Reply>? = null
        synchronized(lock) {
            if (isDestroyed) {
                early = DebugBrokerResponse.failure(request.requestId, C.DEBUG_ERROR_BROKER_DESTROYED, destroyedMessage())
                return@synchronized
            }
            var session = sessions[request.sessionId]
            if (session == null) {
                if (method == C.METHOD_SESSION_CLOSE) {
                    early = DebugBrokerResponse.success(request.requestId, EMPTY)
                    return@synchronized
                }
                if (sessions.size >= C.MAX_SESSIONS) {
                    early = DebugBrokerResponse.failure(request.requestId, C.DEBUG_ERROR_TOO_MANY_SESSIONS, "at most ${C.MAX_SESSIONS} sessions per broker")
                    return@synchronized
                }
                session = Session(request.sessionId).also { sessions[request.sessionId] = it }
            }
            if (session.replies.size >= C.MAX_CONCURRENT_CALLS_PER_SESSION) {
                early = DebugBrokerResponse.failure(request.requestId, C.DEBUG_ERROR_TOO_MANY_CALLS, "at most ${C.MAX_CONCURRENT_CALLS_PER_SESSION} unanswered requests per session")
                return@synchronized
            }
            request.clientName?.let { session.clientName = DebugBrokerText.clipUtf8(it, C.MAX_CLIENT_NAME_BYTES) }
            val reply = Reply(session, request.requestId, callback)
            session.replies += reply
            accepted = session to reply
        }
        early?.let {
            answer(callback, it)
            return
        }
        val (session, reply) = accepted ?: return
        val task = Runnable { execute(session, request, reply) }
        try {
            if (runsAside(request)) executor.execute(task) else session.lane.execute(task)
        } catch (e: RejectedExecutionException) {
            reply.fail(C.DEBUG_ERROR_BROKER_DESTROYED, destroyedMessage())
        }
    }

    /**
     * Detaches every session (stopped threads continue, held targets are released, scripts keep running), answers pending
     * and later requests with broker_destroyed and drops the sink.
     * zh-CN: 分离全部会话 (停下的线程继续, 持有的目标放行, 脚本继续运行), 未决与之后的请求答 broker_destroyed, 并丢弃订阅端.
     */
    fun destroy(reason: String? = null) {
        val controls = ArrayList<DebugBrokerBackend.Control>()
        val replies = ArrayList<Reply>()
        val aborted = ArrayList<AttachWait>()
        val watched = ArrayList<TargetWatch>()
        val parents = ArrayList<DebugExternalParent>()
        synchronized(lock) {
            if (isDestroyed) return
            destroyReason = reason
            isDestroyed = true
            sessions.values.forEach { session ->
                controls += session.controls.values
                replies += session.replies
                session.closed = true
                session.clear()
            }
            sessions.clear()
            aborted += waits
            waits.clear()
            watched += watches.values
            watches.clear()
            nodeTargets.values.mapNotNullTo(parents) { it.childParent }
            nodeTargets.clear()
            threadIds.clear()
            threadKeys.clear()
            threadInfos.clear()
        }
        sink = null
        events.clear()
        parents.forEach { it.close() }
        aborted.forEach { it.waiter.abort(C.DEBUG_ERROR_BROKER_DESTROYED) }
        val message = destroyedMessage()
        replies.forEach { it.fail(C.DEBUG_ERROR_BROKER_DESTROYED, message) }
        controls.forEach { runCatching { it.detach() } }
        watched.forEach { watch -> runCatching { watch.target.removeListener(watch) } }
        runCatching { lease.close() }
        executor.shutdown()
    }

    // ---------------------------------------------------------------- requests

    private fun runsAside(request: DebugBrokerRequest): Boolean = when (request.method) {
        C.METHOD_TARGET_LAUNCH -> true
        C.METHOD_TARGET_ATTACH -> request.argumentsJson
            ?.let { text -> runCatching { JSONObject(text).optBoolean(F.WAIT_FOR_TARGET, false) }.getOrDefault(false) }
            ?: false
        else -> false
    }

    private fun execute(session: Session, request: DebugBrokerRequest, reply: Reply) {
        if (reply.isDone) return
        if (isDestroyed) {
            reply.fail(C.DEBUG_ERROR_BROKER_DESTROYED, destroyedMessage())
            return
        }
        try {
            val text = request.argumentsReader?.invoke() ?: request.argumentsJson ?: EMPTY
            if (DebugBrokerText.utf8Length(text) > C.MAX_PAYLOAD_BYTES) {
                throw DebugBrokerException(C.DEBUG_ERROR_PAYLOAD_TOO_LARGE, "arguments exceed ${C.MAX_PAYLOAD_BYTES} bytes")
            }
            val args = DebugBrokerArgs.parse(text)
            handle(session, request.method, args, reply)?.let { reply.ok(it) }
        } catch (t: Throwable) {
            reply.fail(t)
        }
    }

    /** The result, or null when [reply] is answered later (Node.js launch). zh-CN: 返回结果; 稍后才应答时 (Node.js 启动) 返回 null. */
    private fun handle(s: Session, method: String, args: JSONObject, reply: Reply): JSONObject? = when (method) {
        C.METHOD_TARGETS_LIST -> targetsList()
        C.METHOD_TARGET_LAUNCH -> launch(s, args, reply)
        C.METHOD_TARGET_ATTACH -> attach(s, args)
        C.METHOD_TARGET_CONFIGURATION_DONE -> configurationDone(s)
        C.METHOD_TARGET_DETACH -> detach(s, args)
        C.METHOD_TARGET_TERMINATE -> terminate(s, args)
        C.METHOD_SESSION_CLOSE -> closeSession(s)
        C.METHOD_BREAKPOINTS_SET -> setBreakpoints(s, args)
        C.METHOD_BREAKPOINTS_LOCATIONS -> breakpointLocations(s, args)
        C.METHOD_BREAKPOINTS_DATA_INFO -> dataBreakpointInfo(s, args)
        C.METHOD_BREAKPOINTS_SET_DATA -> setDataBreakpoints(s, args)
        C.METHOD_EXCEPTIONS_SET_FILTERS -> setExceptionFilters(s, args)
        C.METHOD_THREADS_LIST -> threadsList(s)
        C.METHOD_THREAD_PAUSE -> threadOf(s, args).let { (control, thread) -> control.pause(thread); JSONObject() }
        C.METHOD_THREAD_CONTINUE -> threadOf(s, args).let { (control, thread) ->
            control.resume(thread)
            JSONObject().put(F.ALL_THREADS_CONTINUED, control.stopAllThreads)
        }
        C.METHOD_THREAD_NEXT -> step(s, args, StepKind.OVER)
        C.METHOD_THREAD_STEP_IN -> step(s, args, StepKind.INTO)
        C.METHOD_THREAD_STEP_OUT -> step(s, args, StepKind.OUT)
        C.METHOD_STACK_FRAMES -> stackFrames(s, args)
        C.METHOD_STACK_SCOPES -> scopes(s, args)
        C.METHOD_VARIABLES_LIST -> variables(s, args)
        C.METHOD_VARIABLES_SET -> setVariable(s, args)
        C.METHOD_EVALUATE -> evaluate(s, args)
        C.METHOD_COMPLETIONS -> completions(s, args)
        C.METHOD_EXCEPTION_INFO -> exceptionInfo(s, args)
        C.METHOD_SOURCES_LIST -> sourcesList(s)
        C.METHOD_SOURCES_CONTENT -> sourceContent(s, args)
        else -> throw DebugBrokerException(C.DEBUG_ERROR_UNSUPPORTED_METHOD, "method not served: $method")
    }

    private fun targetsList(): JSONObject {
        val array = JSONArray()
        backend.targets().filter { !it.isClosed }.sortedWith(OLDEST_FIRST).forEach { array.put(targetJson(it)) }
        synchronized(lock) { nodeTargets.values.filter { it.announced && !it.exited } }.forEach { array.put(nodeTargetJson(it)) }
        return JSONObject().put(F.TARGETS, array)
    }

    private fun launch(s: Session, args: JSONObject, reply: Reply): JSONObject? {
        val program = programOf(args)
        val engine = DebugBrokerArgs.string(args, F.ENGINE) ?: C.LAUNCH_ENGINE_AUTO
        if (engine !in LAUNCH_ENGINES) throw DebugBrokerErrors.invalid("unknown engine: $engine")
        val stopOnEntry = DebugBrokerArgs.bool(args, F.STOP_ON_ENTRY) ?: false
        val options = attachOptions(args)
        val resolved = if (engine == C.LAUNCH_ENGINE_AUTO) engineOf(program) else engine
        if (resolved == C.ENGINE_NODE) {
            val childOptions = options.takeIf { DebugBrokerArgs.bool(args, F.NODE_CHILD_TARGETS) == true }
            return launchNode(s, program, stopOnEntry, childOptions, waitForFrontend(args), reply)
        }
        if (!backend.supportsLaunch) throw DebugBrokerException(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, RHINO_LAUNCH_UNAVAILABLE)
        val control = backend.launch(program, s, options, stopOnEntry)
        adopt(s, control, options)
        val target = backend.target(control.executionId)?.let { targetJson(it) } ?: JSONObject().put(F.TARGET_ID, rhinoId(control.executionId))
        return JSONObject().put(F.TARGET, target).put(F.PROTOCOL, C.PROTOCOL_DAP)
    }

    private fun programOf(args: JSONObject): DebugBrokerProgram {
        val program = DebugBrokerArgs.string(args, F.PROGRAM)
        val content = DebugBrokerArgs.string(args, F.CONTENT)
        val project = DebugBrokerArgs.string(args, F.PROJECT)
        if (listOfNotNull(program, content, project).size != 1) {
            throw DebugBrokerErrors.invalid("exactly one of ${F.PROGRAM}, ${F.CONTENT} and ${F.PROJECT} is required")
        }
        return when {
            program != null -> DebugBrokerProgram.File(program.ifBlank { throw DebugBrokerErrors.invalid("${F.PROGRAM} is empty") })
            content != null -> DebugBrokerProgram.Text(content, DebugBrokerArgs.string(args, F.NAME))
            else -> DebugBrokerProgram.Project(project!!.ifBlank { throw DebugBrokerErrors.invalid("${F.PROJECT} is empty") })
        }
    }

    /**
     * Runs a Node.js launch until it ends. With [childOptions] (`nodeChildTargets`, Q99 B) the Rhino scripts it starts are
     * its child targets, joined to [s] or held per those options while the Node.js target is in [s].
     * [waitForFrontendMs] is what [waitForFrontend] read.
     * zh-CN: 运行一次 Node.js 启动直到结束. 带 [childOptions] (`nodeChildTargets`, Q99 B) 时, 它启动的 Rhino 脚本是其子目标, 在 Node.js
     * 目标属于 [s] 期间按这些选项并入 [s] 或被持有. [waitForFrontendMs] 是 [waitForFrontend] 读到的值.
     */
    private fun launchNode(
        s: Session,
        program: DebugBrokerProgram,
        stopOnEntry: Boolean,
        childOptions: DebugBrokerAttachOptions?,
        waitForFrontendMs: Long?,
        reply: Reply,
    ): JSONObject? {
        val launcher = nodeLauncher ?: throw DebugBrokerException(C.DEBUG_ERROR_ENGINE_UNAVAILABLE, NODE_UNAVAILABLE)
        val node = synchronized(lock) {
            NodeTarget(NODE_PREFIX + (++nodeCounter), programName(program), programPath(program), clock(), s).also {
                nodeTargets[it.id] = it
                s.nodeIds += it.id
            }
        }
        if (childOptions != null && backend.supportsNodeChildTargets) {
            node.childOptions = childOptions
            node.childParent = backend.externalParent(node.id, s, childOptions) {
                synchronized(lock) { !s.closed && !isDestroyed && !node.exited && node.id in s.nodeIds }
            }
        }
        val outcome = try {
            launcher.run(
                program,
                stopOnEntry,
                onStarted = {
                    node.executionId = it
                    node.childParent?.bind(it)
                },
                onWaiting = { waiting ->
                    if (!node.announced) {
                        node.executionId = waiting.executionId
                        node.announced = true
                        reply.ok(nodeLaunchResult(node, waiting))
                        offer(Pending.NodeStarted(node))
                    }
                },
                waitForFrontendTimeoutMs = waitForFrontendMs,
            )
        } catch (t: Throwable) {
            DebugNodeOutcome(false, errorMessage = t.message ?: t.javaClass.simpleName)
        }
        val announced = synchronized(lock) {
            node.exited = true
            nodeTargets.remove(node.id)
            s.nodeIds -= node.id
            node.announced
        }
        // Joined children keep running in the session, as when a Rhino parent ends by itself. zh-CN: 并入的子脚本继续在会话中运行, 与 Rhino 父目标自行结束时相同.
        node.childParent?.close()
        if (!reply.isDone) DebugNodeLaunchErrors.failureOf(outcome).let { reply.fail(it.code, it.message) }
        if (announced) {
            val error = if (outcome.ok) null else (outcome.errorMessage ?: outcome.errorCode)
            offer(Pending.NodeExited(node, outcome.exitCode, error?.let { DebugBrokerErrors.clip(it, C.MAX_EVENT_TEXT_BYTES) }))
        }
        return null
    }

    /**
     * How long the launched Node.js script waits for a front end (`inspectorWaitForFrontendTimeoutMs`, Q236), at most the
     * runtime's ceiling of 10 minutes; null (absent or 0) is the default of 30 s (Q53).
     * zh-CN: 所启动的 Node.js 脚本等待前端的时长 (`inspectorWaitForFrontendTimeoutMs`, Q236), 最多为运行时的上限 10 分钟;
     * null (缺省或 0) 表示缺省的 30 秒 (Q53).
     */
    private fun waitForFrontend(args: JSONObject): Long? {
        val value = DebugBrokerArgs.long(args, F.INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS) ?: return null
        if (value < 0) throw DebugBrokerErrors.invalid("${F.INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS} must not be negative")
        return value.takeIf { it > 0L }?.coerceAtMost(NodeJsRuntimeContract.MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS)
    }

    private fun nodeLaunchResult(node: NodeTarget, waiting: DebugNodeWaiting): JSONObject {
        val inspector = JSONObject()
            .put(F.EXECUTION_ID, waiting.executionId)
            .put(F.INSPECTOR_HOST, waiting.host)
            .put(F.INSPECTOR_PORT, waiting.port)
            .putOpt(F.INSPECTOR_ENTRY_URL, waiting.entryUrl)
            .putOpt(F.INSPECTOR_REMOTE_ROOT, waiting.remoteRoot)
            .put(F.INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS, waiting.waitForFrontendTimeoutMs)
            .put(F.INSPECTOR_WAIT_TIMEOUT_ACTION, waiting.waitTimeoutAction)
        return JSONObject()
            .put(F.TARGET, nodeTargetJson(node))
            .put(F.PROTOCOL, C.PROTOCOL_CDP)
            .put(F.RELAY_PORT, relayPort())
            .put(F.NODE, inspector)
    }

    private fun attach(s: Session, args: JSONObject): JSONObject {
        val options = attachOptions(args)
        val targetId = DebugBrokerArgs.string(args, F.TARGET_ID)
        val targetName = DebugBrokerArgs.string(args, F.TARGET_NAME)
        val target = when {
            targetId != null -> findTarget(targetId)
            DebugBrokerArgs.bool(args, F.WAIT_FOR_TARGET) == true -> waitForTarget(s, targetName, waitTimeout(args))
            else -> pickTarget(s, targetName)
        }
        val control = target.attach(s, options)
        adopt(s, control, options)
        return JSONObject().put(F.TARGET, targetJson(target))
    }

    private fun findTarget(targetId: String): DebugBrokerBackend.Target {
        if (targetId.startsWith(NODE_PREFIX)) {
            throw DebugBrokerException(C.DEBUG_ERROR_NOT_ATTACHABLE, "$targetId is a Node.js target, debugged over CDP and not through the broker")
        }
        val executionId = parseRhinoId(targetId) ?: throw noSuchTarget(targetId)
        return backend.target(executionId)?.takeIf { !it.isClosed } ?: throw noSuchTarget(targetId)
    }

    private fun waitTimeout(args: JSONObject): Long {
        val value = DebugBrokerArgs.long(args, F.WAIT_TIMEOUT_MS) ?: return C.MAX_TARGET_WAIT_MS
        if (value < 0) throw DebugBrokerErrors.invalid("${F.WAIT_TIMEOUT_MS} must not be negative")
        return if (value == 0L) C.MAX_TARGET_WAIT_MS else value.coerceAtMost(C.MAX_TARGET_WAIT_MS)
    }

    /**
     * Waits for the next matching target; a target already held for "wait for debugger" counts as that start.
     * zh-CN: 等待下一个匹配的目标; 已因 "等待调试器" 而持有的目标视为这次启动.
     */
    private fun waitForTarget(s: Session, name: String?, timeoutMs: Long): DebugBrokerBackend.Target {
        val wait = AttachWait(s, DebugBrokerWaiter { target -> !target.isClosed && matchesName(target, name) && isFree(target, s) })
        synchronized(lock) {
            if (s.closed) throw DebugBrokerException(C.DEBUG_ERROR_DETACHED, "the session was closed")
            waits += wait
        }
        try {
            backend.targets()
                .filter { it.state == C.TARGET_STATE_HELD && it.holdReason == C.HOLD_REASON_WAIT_FOR_DEBUGGER && wait.waiter.matches(it) }
                .maxWithOrNull(OLDEST_FIRST)
                ?.let { wait.waiter.complete(it) }
            return wait.waiter.await(timeoutMs)
                ?: throw DebugBrokerException(C.DEBUG_ERROR_WAIT_TIMEOUT, "no matching target started within $timeoutMs ms")
        } finally {
            synchronized(lock) { waits -= wait }
        }
    }

    /** The newest free target, or the newest one at all (attach then answers already_controlled). zh-CN: 最新的空闲目标, 否则最新的目标 (附加时答 already_controlled). */
    private fun pickTarget(s: Session, name: String?): DebugBrokerBackend.Target {
        val candidates = backend.targets().filter { !it.isClosed && matchesName(it, name) }
        return candidates.filter { isFree(it, s) }.maxWithOrNull(OLDEST_FIRST)
            ?: candidates.maxWithOrNull(OLDEST_FIRST)
            ?: throw DebugBrokerException(C.DEBUG_ERROR_NO_SUCH_TARGET, if (name == null) "no target is running" else "no target named $name")
    }

    private fun matchesName(target: DebugBrokerBackend.Target, name: String?): Boolean {
        if (name == null) return true
        val sourceName = target.sourceName
        return name == sourceName || name == DebugBrokerWords.displayName(sourceName) || normalizeName(name) == sourceName
    }

    private fun isFree(target: DebugBrokerBackend.Target, s: Session): Boolean = target.controller.let { it == null || it === s }

    private fun attachOptions(args: JSONObject): DebugBrokerAttachOptions {
        val pause = DebugBrokerArgs.long(args, F.UI_THREAD_PAUSE_TIMEOUT_MS)
        if (pause != null && pause < 0) throw DebugBrokerErrors.invalid("${F.UI_THREAD_PAUSE_TIMEOUT_MS} must not be negative")
        return DebugBrokerAttachOptions(
            stopAllThreads = DebugBrokerArgs.bool(args, F.STOP_ALL_THREADS) ?: true,
            justMyCode = DebugBrokerArgs.bool(args, F.JUST_MY_CODE) ?: true,
            uiThreadPauseTimeoutMs = pause ?: C.DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS,
            debugChildScripts = DebugBrokerArgs.bool(args, F.DEBUG_CHILD_SCRIPTS) ?: true,
            childSessions = DebugBrokerArgs.bool(args, F.CHILD_SESSIONS) ?: false,
        )
    }

    /**
     * Records the control and applies the session's filters and breakpoints to it (T91).
     * zh-CN: 登记控制, 并把会话的过滤器与断点下发给它 (T91).
     */
    private fun adopt(s: Session, control: DebugBrokerBackend.Control, options: DebugBrokerAttachOptions) {
        val state = synchronized(lock) {
            if (s.closed || isDestroyed) {
                null
            } else {
                s.controls[control.executionId] = control
                s.options = options
                s.filters to s.breakpoints.toList()
            }
        }
        if (state == null) {
            runCatching { control.detach() }
            throw if (isDestroyed) DebugBrokerException(C.DEBUG_ERROR_BROKER_DESTROYED, destroyedMessage())
            else DebugBrokerException(C.DEBUG_ERROR_DETACHED, "the session was closed")
        }
        val (filters, breakpoints) = state
        filters?.let { runCatching { control.setExceptionFilters(it) } }
        breakpoints.forEach { (source, specs) -> runCatching { applyBreakpoints(s, control, source, specs) } }
    }

    private fun configurationDone(s: Session): JSONObject {
        controlsOf(s).forEach { control -> ignoreGone { control.configurationDone() } }
        return JSONObject()
    }

    private fun detach(s: Session, args: JSONObject): JSONObject {
        val terminate = DebugBrokerArgs.bool(args, F.TERMINATE_DEBUGGEE) ?: false
        val targetId = DebugBrokerArgs.string(args, F.TARGET_ID)
        if (targetId == null) {
            val (controls, nodes) = synchronized(lock) { s.controls.values.toList() to s.nodeIds.mapNotNull { nodeTargets[it] } }
            controls.forEach { release(s, it, terminate) }
            nodes.forEach { forgetNode(s, it, terminate) }
            return JSONObject()
        }
        val node = synchronized(lock) { nodeTargets[targetId]?.takeIf { it.id in s.nodeIds } }
        if (node != null) {
            forgetNode(s, node, terminate)
            return JSONObject()
        }
        val executionId = parseRhinoId(targetId) ?: throw noSuchTarget(targetId)
        val control = synchronized(lock) { s.controls[executionId] }
            ?: throw if (backend.target(executionId)?.isClosed == false) detached(executionId) else noSuchTarget(targetId)
        release(s, control, terminate)
        return JSONObject()
    }

    private fun release(s: Session, control: DebugBrokerBackend.Control, terminate: Boolean) {
        val joined = synchronized(lock) {
            s.forgetTarget(control.executionId)
            s.takeJoined(control.executionId)
        }
        ignoreGone { control.detach() }
        // The core detaches the joined child sessions with their parent (notes 9.5); this only makes sure of it.
        // zh-CN: 核心会随父会话分离并入的子会话 (笔记 9.5); 这里只是确保这一点.
        joined.forEach { ignoreGone { it.detach() } }
        if (terminate) backend.terminate(control.executionId)
    }

    /**
     * A child script of a controlled target (P1.7, notes 9.5). A joined child session becomes a control of [s] at once,
     * before the child runs a line, and gets the breakpoints and filters of [s] with ids the broker can map; later changes
     * reach it as one of [Session.controls]. A child held for a session of its own is announced with childTargetStarted.
     * zh-CN: 受控目标的子脚本 (P1.7, 笔记 9.5). 并入的子会话立即成为 [s] 的控制 (子脚本一行也还没运行), 并得到 [s] 的断点与过滤器, 其 id 可被 broker
     * 映射; 之后的修改作为 [Session.controls] 之一送达. 为独立会话而持有的子目标以 childTargetStarted 宣告.
     */
    private fun childEvent(s: Session, event: DebugChildEvent) {
        when (event) {
            is DebugChildEvent.Attached -> {
                val control = backend.childControl(event.child)
                val nodeId = event.parentTargetId
                val options = synchronized(lock) {
                    if (nodeId != null) s.nodeChildren[control.executionId] = nodeId else s.childParents[control.executionId] = event.parentExecutionId
                    nodeId?.let { nodeTargets[it]?.childOptions } ?: s.options
                }
                try {
                    adopt(s, control, options)
                } catch (e: DebugBrokerException) {
                    // The session closed meanwhile; adopt detached the child. zh-CN: 会话已在此期间关闭; adopt 已分离子会话.
                    synchronized(lock) {
                        s.childParents.remove(control.executionId)
                        s.nodeChildren.remove(control.executionId)
                    }
                }
            }
            is DebugChildEvent.TargetStarted -> offer(Pending.ChildStarted(s, event.child.executionId))
        }
    }

    // A Node.js target leaves [s]: its held children start, its joined children are detached as with a Rhino parent (Q99 B).
    // zh-CN: Node.js 目标离开 [s]: 其持有的子目标开始运行, 并入的子脚本与 Rhino 父目标一样被分离 (Q99 B).
    private fun forgetNode(s: Session, node: NodeTarget, terminate: Boolean) {
        val joined = synchronized(lock) {
            s.nodeIds -= node.id
            s.takeNodeJoined(node.id)
        }
        node.childParent?.close()
        joined.forEach { ignoreGone { it.detach() } }
        if (terminate) node.executionId?.let { nodeLauncher?.cancel(it) }
    }

    private fun terminate(s: Session, args: JSONObject): JSONObject {
        val targetId = DebugBrokerArgs.string(args, F.TARGET_ID)
        if (targetId == null) {
            val (executions, nodes) = synchronized(lock) { s.controls.keys.toList() to s.nodeIds.mapNotNull { nodeTargets[it] } }
            executions.forEach { backend.terminate(it) }
            nodes.forEach { node -> node.executionId?.let { nodeLauncher?.cancel(it) } }
            return JSONObject()
        }
        val node = synchronized(lock) { nodeTargets[targetId] }
        if (node != null) {
            val executionId = node.executionId ?: throw noSuchTarget(targetId)
            if (nodeLauncher?.cancel(executionId) != true) throw noSuchTarget(targetId)
            return JSONObject()
        }
        val executionId = parseRhinoId(targetId) ?: throw noSuchTarget(targetId)
        val target = backend.target(executionId)?.takeIf { !it.isClosed } ?: throw noSuchTarget(targetId)
        val controller = target.controller
        if (controller != null && controller !== s) {
            throw DebugBrokerException(C.DEBUG_ERROR_ALREADY_CONTROLLED, "already_controlled: ${controller.label}")
        }
        if (!backend.terminate(executionId)) throw noSuchTarget(targetId)
        return JSONObject()
    }

    private fun closeSession(s: Session): JSONObject {
        val controls = ArrayList<DebugBrokerBackend.Control>()
        val aborted = ArrayList<AttachWait>()
        val parents = ArrayList<DebugExternalParent>()
        synchronized(lock) {
            s.closed = true
            if (sessions[s.id] === s) sessions.remove(s.id)
            controls += s.controls.values
            aborted += waits.filter { it.session === s }
            s.nodeIds.mapNotNullTo(parents) { nodeTargets[it]?.childParent }
            s.clear()
        }
        parents.forEach { it.close() }
        aborted.forEach { it.waiter.abort(C.DEBUG_ERROR_DETACHED) }
        controls.forEach { control -> runCatching { control.detach() } }
        return JSONObject()
    }

    private fun setBreakpoints(s: Session, args: JSONObject): JSONObject {
        val source = sourceNameOf(s, rawArg(args, F.SOURCE))
        val list = DebugBrokerArgs.array(args, F.BREAKPOINTS) ?: JSONArray()
        val requests = (0 until list.length()).map { i ->
            val item = list.opt(i) as? JSONObject ?: throw DebugBrokerErrors.invalid("${F.BREAKPOINTS}[$i] must be an object")
            val line = DebugBrokerArgs.requireInt(item, F.LINE)
            if (line < 1) throw DebugBrokerErrors.invalid("${F.LINE} must be at least 1")
            BreakpointRequest(
                line = line,
                condition = DebugBrokerArgs.string(item, F.CONDITION)?.takeIf { it.isNotBlank() },
                hitCondition = DebugBrokerArgs.string(item, F.HIT_CONDITION)?.takeIf { it.isNotBlank() },
                logMessage = DebugBrokerArgs.string(item, F.LOG_MESSAGE)?.takeIf { it.isNotEmpty() },
            )
        }
        val (specs, controls) = synchronized(lock) {
            val specs = requests.map { BreakpointSpec(++s.breakpointCounter, it) }
            if (specs.isEmpty()) s.breakpoints.remove(source) else s.breakpoints[source] = specs
            specs to s.controls.values.toList()
        }
        val results = controls.mapNotNull { control -> runCatching { applyBreakpoints(s, control, source, specs) }.getOrNull() }
        val sourceJson = sourceJsonByName(s, source)
        val array = JSONArray()
        specs.forEachIndexed { i, spec ->
            val infos = results.mapNotNull { it.getOrNull(i) }
            array.put(breakpointJson(spec.id, infos.firstOrNull { it.verified } ?: infos.firstOrNull(), spec.request.line, sourceJson))
        }
        return JSONObject().put(F.BREAKPOINTS, array)
    }

    private fun applyBreakpoints(s: Session, control: DebugBrokerBackend.Control, source: String, specs: List<BreakpointSpec>): List<BreakpointInfo> {
        val infos = control.setBreakpoints(source, specs.map { it.request })
        val executionId = control.executionId
        synchronized(lock) {
            val key = executionId to source
            s.coreBreakpoints.remove(key)?.forEach { s.breakpointIds.remove(pack(executionId, it)) }
            if (infos.isNotEmpty()) {
                infos.forEachIndexed { i, info -> specs.getOrNull(i)?.let { s.breakpointIds[pack(executionId, info.id)] = it.id } }
                s.coreBreakpoints[key] = infos.map { it.id }
            }
        }
        return infos
    }

    private fun breakpointJson(id: Int, info: BreakpointInfo?, requestedLine: Int, source: JSONObject): JSONObject {
        val o = JSONObject().put(F.ID, id)
        if (info == null) {
            return o.put(F.VERIFIED, false).put(F.LINE, requestedLine).put(F.SOURCE, source)
                .put(F.REASON, C.BREAKPOINT_REASON_PENDING).put(F.MESSAGE, NOT_LOADED)
        }
        o.put(F.VERIFIED, info.verified).put(F.LINE, if (info.line >= 1) info.line else requestedLine).put(F.SOURCE, source)
        if (!info.verified) {
            val problem = info.problem
            o.put(F.REASON, if (problem == null || problem == BreakpointProblem.PENDING) C.BREAKPOINT_REASON_PENDING else C.BREAKPOINT_REASON_FAILED)
            o.put(F.MESSAGE, DebugBrokerErrors.clip(info.detail ?: problem?.code ?: NOT_LOADED, C.MAX_EVENT_TEXT_BYTES))
        }
        return o
    }

    // Data breakpoints (3-Probe P10.2c, T229). The dataId of the contract is "<executionId>/<dataId of the core>", opaque to
    // the plugin; the ids share the numbering of the line breakpoints of the session.
    // zh-CN: 数据断点 (3-Probe P10.2c, T229). 契约的 dataId 为 "<executionId>/<核心的 dataId>", 对插件不透明; 编号与会话的行断点共用.

    private fun dataBreakpointInfo(s: Session, args: JSONObject): JSONObject {
        val reference = DebugBrokerArgs.requireInt(args, F.VARIABLES_REFERENCE)
        val name = DebugBrokerArgs.requireString(args, F.NAME)
        if (name.isEmpty()) throw DebugBrokerErrors.invalid("${F.NAME} must not be empty")
        val (control, handle) = referenceOf(s, reference)
        val target = control.dataBreakpointInfo(handle.coreId, name)
        val dataId = target.dataId
        if (dataId == null) {
            val problem = target.problem ?: DataBreakpointProblem.NOT_SUPPORTED
            val description = "Cannot watch ${target.description}: ${DebugBrokerWords.dataProblem(problem)}"
            return JSONObject().put(F.DATA_ID, JSONObject.NULL).put(F.DESCRIPTION, DebugBrokerErrors.clip(description, C.MAX_EVENT_TEXT_BYTES))
                .put(F.ACCESS_TYPES, JSONArray()).put(F.REASON, problem.code)
        }
        return JSONObject().put(F.DATA_ID, "${handle.executionId}$DATA_ID_SEPARATOR$dataId")
            .put(F.DESCRIPTION, DebugBrokerErrors.clip(target.description, C.MAX_EVENT_TEXT_BYTES))
            .put(F.ACCESS_TYPES, JSONArray(target.accessTypes.map { it.key }))
    }

    private fun setDataBreakpoints(s: Session, args: JSONObject): JSONObject {
        val list = DebugBrokerArgs.array(args, F.BREAKPOINTS) ?: JSONArray()
        // The target of each item (null for a dataId of no target) and its request. zh-CN: 每项的目标 (dataId 不属于任何目标时为 null) 与请求.
        val items = (0 until list.length()).map { i ->
            val item = list.opt(i) as? JSONObject ?: throw DebugBrokerErrors.invalid("${F.BREAKPOINTS}[$i] must be an object")
            val dataId = DebugBrokerArgs.requireString(item, F.DATA_ID)
            val accessType = DebugBrokerArgs.string(item, F.ACCESS_TYPE)?.let { key ->
                DataAccessType.ofKey(key) ?: throw DebugBrokerErrors.invalid("unknown ${F.ACCESS_TYPE}: $key")
            }
            val executionId = dataId.substringBefore(DATA_ID_SEPARATOR, "").toIntOrNull()
            val request = DataBreakpointRequest(
                dataId = dataId.substringAfter(DATA_ID_SEPARATOR),
                accessType = accessType,
                condition = DebugBrokerArgs.string(item, F.CONDITION)?.takeIf { it.isNotBlank() },
                hitCondition = DebugBrokerArgs.string(item, F.HIT_CONDITION)?.takeIf { it.isNotBlank() },
            )
            executionId to request
        }
        val (ids, controls) = synchronized(lock) { items.map { ++s.breakpointCounter } to s.controls.values.toList() }
        val infos = arrayOfNulls<DataBreakpointInfo>(items.size)
        val failures = arrayOfNulls<String>(items.size)
        controls.forEach { control ->
            val executionId = control.executionId
            val indices = items.indices.filter { items[it].first == executionId }
            // A target that never had data breakpoints of the session is left alone. zh-CN: 从未有过本会话数据断点的目标不去触动.
            if (indices.isEmpty() && synchronized(lock) { executionId !in s.coreDataBreakpoints }) return@forEach
            val result = runCatching { control.setDataBreakpoints(indices.map { items[it].second }) }
            synchronized(lock) {
                s.coreDataBreakpoints.remove(executionId)?.forEach { s.breakpointIds.remove(pack(executionId, it)) }
                val states = result.getOrNull().orEmpty()
                states.forEachIndexed { k, state ->
                    val index = indices.getOrNull(k) ?: return@forEachIndexed
                    infos[index] = state
                    s.breakpointIds[pack(executionId, state.id)] = ids[index]
                }
                if (states.isNotEmpty()) s.coreDataBreakpoints[executionId] = states.map { it.id }
            }
            result.exceptionOrNull()?.let { t -> indices.forEach { failures[it] = t.message ?: t.javaClass.simpleName } }
        }
        val array = JSONArray()
        items.indices.forEach { i -> array.put(dataBreakpointJson(ids[i], infos[i], failures[i])) }
        return JSONObject().put(F.BREAKPOINTS, array)
    }

    private fun dataBreakpointJson(id: Int, info: DataBreakpointInfo?, failure: String?): JSONObject {
        val verified = info?.verified == true
        val o = JSONObject().put(F.ID, id).put(F.VERIFIED, verified)
        if (verified) return o
        val message = info?.detail ?: info?.problem?.code ?: failure ?: DataBreakpointProblem.UNKNOWN_DATA_ID.code
        return o.put(F.REASON, C.BREAKPOINT_REASON_FAILED).put(F.MESSAGE, DebugBrokerErrors.clip(message, C.MAX_EVENT_TEXT_BYTES))
    }

    private fun breakpointLocations(s: Session, args: JSONObject): JSONObject {
        val source = sourceNameOf(s, rawArg(args, F.SOURCE))
        val line = DebugBrokerArgs.requireInt(args, F.LINE)
        if (line < 1) throw DebugBrokerErrors.invalid("${F.LINE} must be at least 1")
        val endLine = DebugBrokerArgs.int(args, F.END_LINE) ?: line
        if (endLine < line) throw DebugBrokerErrors.invalid("${F.END_LINE} must not be before ${F.LINE}")
        val lines = controlsOf(s).firstNotNullOfOrNull { control -> runCatching { control.breakpointLocations(source, line, endLine) }.getOrNull() }.orEmpty()
        val array = JSONArray()
        lines.forEach { array.put(JSONObject().put(F.LINE, it)) }
        return JSONObject().put(F.BREAKPOINTS, array)
    }

    private fun setExceptionFilters(s: Session, args: JSONObject): JSONObject {
        val list = DebugBrokerArgs.array(args, F.FILTERS) ?: JSONArray()
        val filters = (0 until list.length()).map { i ->
            val key = list.opt(i) as? String ?: throw DebugBrokerErrors.invalid("${F.FILTERS}[$i] must be a string")
            ExceptionFilter.entries.firstOrNull { it.key == key } ?: throw DebugBrokerErrors.invalid("unknown exception filter: $key")
        }.toSet()
        val controls = synchronized(lock) {
            s.filters = filters
            s.controls.values.toList()
        }
        controls.forEach { control -> ignoreGone { control.setExceptionFilters(filters) } }
        return JSONObject()
    }

    private fun threadsList(s: Session): JSONObject {
        val array = JSONArray()
        controlsOf(s).forEach { control ->
            val infos = try {
                control.threads()
            } catch (e: DebugException) {
                emptyList()
            }
            val targetId = rhinoId(control.executionId)
            infos.forEach { info -> array.put(DebugBrokerWords.threadJson(threadIdOf(control.executionId, info), info, targetId)) }
        }
        return JSONObject().put(F.THREADS, array)
    }

    private fun threadOf(s: Session, args: JSONObject): Pair<DebugBrokerBackend.Control, Int> {
        val threadId = DebugBrokerArgs.requireInt(args, F.THREAD_ID)
        return synchronized(lock) {
            val key = threadKeys[threadId] ?: throw DebugBrokerException(C.DEBUG_ERROR_NO_SUCH_THREAD, "no thread $threadId")
            val executionId = executionOf(key)
            val control = s.controls[executionId] ?: throw detached(executionId)
            control to coreOf(key)
        }
    }

    private fun step(s: Session, args: JSONObject, kind: StepKind): JSONObject {
        val (control, thread) = threadOf(s, args)
        control.step(thread, kind)
        return JSONObject()
    }

    private fun stackFrames(s: Session, args: JSONObject): JSONObject {
        val (control, thread) = threadOf(s, args)
        val startFrame = DebugBrokerArgs.int(args, F.START_FRAME) ?: 0
        if (startFrame < 0) throw DebugBrokerErrors.invalid("${F.START_FRAME} must not be negative")
        val levels = pageSize(args, F.LEVELS, C.MAX_STACK_FRAMES_PAGE)
        val page = control.stackFrames(thread, startFrame, levels)
        val executionId = control.executionId
        if (synchronized(lock) { page.frames.any { it.sourceName.isNotEmpty() && s.sourceInfo(executionId, it.sourceName) == null } }) {
            refreshSources(s, control)
        }
        val array = JSONArray()
        synchronized(lock) {
            page.frames.forEach { frame ->
                val o = JSONObject().put(F.ID, s.frameHandle(executionId, thread, frame.id)).put(F.NAME, frame.functionName)
                if (frame.sourceName.isNotEmpty()) o.put(F.SOURCE, sourceJsonLocked(s, executionId, frame.sourceName))
                o.put(F.LINE, frame.line.coerceAtLeast(0)).put(F.COLUMN, 1)
                if (frame.internal) o.put(F.PRESENTATION_HINT, C.FRAME_HINT_SUBTLE)
                array.put(o)
            }
        }
        return JSONObject().put(F.STACK_FRAMES, array).put(F.TOTAL_FRAMES, page.totalFrames)
    }

    private fun scopes(s: Session, args: JSONObject): JSONObject {
        val (control, handle) = frameOf(s, DebugBrokerArgs.requireInt(args, F.FRAME_ID))
        val scopes = control.scopes(handle.coreId)
        val array = JSONArray()
        synchronized(lock) {
            scopes.forEach { scope ->
                array.put(
                    JSONObject()
                        .put(F.NAME, scope.name)
                        .put(F.KIND, scope.kind.key)
                        .put(F.VARIABLES_REFERENCE, s.varHandle(handle.executionId, handle.thread, scope.variablesReference))
                        .putOpt(F.NAMED_VARIABLES, scope.namedVariables)
                        .put(F.EXPENSIVE, scope.expensive),
                )
            }
        }
        return JSONObject().put(F.SCOPES, array)
    }

    private fun variables(s: Session, args: JSONObject): JSONObject {
        val (control, handle) = referenceOf(s, DebugBrokerArgs.requireInt(args, F.VARIABLES_REFERENCE))
        val filter = DebugBrokerArgs.string(args, F.FILTER)?.let { key ->
            VariablesFilter.entries.firstOrNull { it.key == key } ?: throw DebugBrokerErrors.invalid("unknown filter: $key")
        }
        val start = DebugBrokerArgs.int(args, F.START) ?: 0
        if (start < 0) throw DebugBrokerErrors.invalid("${F.START} must not be negative")
        val count = pageSize(args, F.COUNT, C.MAX_VARIABLES_PAGE)
        val list = control.variables(handle.coreId, filter, start, count)
        val array = JSONArray()
        synchronized(lock) {
            list.forEach { v ->
                val o = JSONObject()
                    .put(F.NAME, v.name)
                    .put(F.VALUE, v.value)
                    .putOpt(F.TYPE, v.type)
                    .put(F.VARIABLES_REFERENCE, s.varHandle(handle.executionId, handle.thread, v.variablesReference))
                    .putOpt(F.NAMED_VARIABLES, v.namedVariables)
                    .putOpt(F.INDEXED_VARIABLES, v.indexedVariables)
                    .putOpt(F.EVALUATE_NAME, v.evaluateName)
                if (v.valueTruncated) o.put(F.VALUE_TRUNCATED, true)
                if (v.readOnly) o.put(F.READ_ONLY, true)
                array.put(o)
            }
        }
        return JSONObject().put(F.VARIABLES, array)
    }

    private fun setVariable(s: Session, args: JSONObject): JSONObject {
        val (control, handle) = referenceOf(s, DebugBrokerArgs.requireInt(args, F.VARIABLES_REFERENCE))
        val result = control.setVariable(handle.coreId, DebugBrokerArgs.requireString(args, F.NAME), DebugBrokerArgs.requireString(args, F.VALUE))
        val reference = synchronized(lock) { s.varHandle(handle.executionId, handle.thread, result.variablesReference) }
        val o = JSONObject().put(F.VALUE, result.value).putOpt(F.TYPE, result.type).put(F.VARIABLES_REFERENCE, reference)
        if (result.valueTruncated) o.put(F.VALUE_TRUNCATED, true)
        return o
    }

    private fun evaluate(s: Session, args: JSONObject): JSONObject {
        val expression = DebugBrokerArgs.requireString(args, F.EXPRESSION)
        val context = DebugBrokerArgs.string(args, F.CONTEXT)?.let { key ->
            EvaluateContext.entries.firstOrNull { it.key == key } ?: throw DebugBrokerErrors.invalid("unknown context: $key")
        } ?: EvaluateContext.REPL
        val timeout = DebugBrokerArgs.long(args, F.TIMEOUT_MS)?.let {
            if (it <= 0) throw DebugBrokerErrors.invalid("${F.TIMEOUT_MS} must be positive")
            it.coerceAtMost(C.MAX_EVALUATE_TIMEOUT_MS)
        } ?: C.MAX_EVALUATE_TIMEOUT_MS
        val frameId = DebugBrokerArgs.int(args, F.FRAME_ID)
        val (control, handle) = if (frameId != null) frameOf(s, frameId) else defaultControl(s) to null
        val result = control.evaluate(expression, handle?.coreId, context, timeout)
        val reference = synchronized(lock) { s.varHandle(control.executionId, handle?.thread, result.variablesReference) }
        val o = JSONObject()
            .put(F.RESULT, result.result)
            .putOpt(F.TYPE, result.type)
            .put(F.VARIABLES_REFERENCE, reference)
            .putOpt(F.NAMED_VARIABLES, result.namedVariables)
            .putOpt(F.INDEXED_VARIABLES, result.indexedVariables)
        if (result.valueTruncated) o.put(F.VALUE_TRUNCATED, true)
        return o
    }

    private fun completions(s: Session, args: JSONObject): JSONObject {
        val text = DebugBrokerArgs.requireString(args, F.TEXT)
        val column = DebugBrokerArgs.requireInt(args, F.COLUMN)
        val line = DebugBrokerArgs.int(args, F.LINE)
        val frameId = DebugBrokerArgs.int(args, F.FRAME_ID)
        val (control, handle) = if (frameId != null) frameOf(s, frameId) else defaultControl(s) to null
        val items = control.completions(text, column, line, handle?.coreId)
        val array = JSONArray()
        items.take(C.MAX_COMPLETION_ITEMS).forEach { item ->
            val o = JSONObject().put(F.LABEL, item.label).putOpt(F.TYPE, item.type)
            if (item.start >= 0) o.put(F.START, item.start)
            if (item.length >= 0) o.put(F.LENGTH, item.length)
            array.put(o)
        }
        return JSONObject().put(F.ITEMS, array)
    }

    private fun exceptionInfo(s: Session, args: JSONObject): JSONObject {
        val (control, thread) = threadOf(s, args)
        val details = control.exceptionInfo(thread)
        val body = JSONObject()
            .put(F.MESSAGE, details.message)
            .put(F.TYPE_NAME, details.typeName)
            .put(F.FULL_TYPE_NAME, details.javaClassName ?: details.typeName)
            .put(F.STACK_TRACE, details.stackTrace)
            .putOpt(F.JAVA_CLASS_NAME, details.javaClassName)
        return JSONObject()
            .put(F.EXCEPTION_ID, details.typeName)
            .put(F.DESCRIPTION, details.description)
            .put(F.BREAK_MODE, if (details.filter == ExceptionFilter.UNCAUGHT) C.BREAK_MODE_UNHANDLED else C.BREAK_MODE_ALWAYS)
            .put(F.DETAILS, body)
    }

    private fun sourcesList(s: Session): JSONObject {
        val array = JSONArray()
        controlsOf(s).forEach { control ->
            val infos = try {
                control.sources()
            } catch (e: DebugException) {
                emptyList()
            }
            synchronized(lock) {
                infos.forEach { info ->
                    s.cacheSource(control.executionId, info)
                    array.put(sourceJson(s, control.executionId, info))
                }
            }
        }
        return JSONObject().put(F.SOURCES, array)
    }

    private fun sourceContent(s: Session, args: JSONObject): JSONObject {
        val sourceArg = rawArg(args, F.SOURCE)
        val reference = DebugBrokerArgs.int(args, F.SOURCE_REFERENCE)
            ?: (sourceArg as? JSONObject)?.let { DebugBrokerArgs.int(it, F.SOURCE_REFERENCE) }
        val content = if (reference != null && reference > 0) {
            val (control, coreReference) = synchronized(lock) {
                val key = s.sourceRefs[reference] ?: throw noSuchSource("no source reference $reference")
                val control = s.controls[executionOf(key)] ?: throw noSuchSource("the target of source reference $reference is gone")
                control to coreOf(key)
            }
            control.sourceContent(coreReference)
        } else {
            if (sourceArg == null) throw DebugBrokerErrors.invalid("${F.SOURCE_REFERENCE} or ${F.SOURCE} is required")
            val name = sourceNameOf(s, sourceArg)
            controlsOf(s).firstNotNullOfOrNull { control ->
                try {
                    control.sourceContent(name)
                } catch (e: DebugException) {
                    null
                }
            } ?: throw noSuchSource("no source $name")
        }
        return JSONObject().put(F.CONTENT, content.content).put(F.MIME_TYPE, content.mimeType)
    }

    // ---------------------------------------------------------------- request helpers

    private fun controlsOf(s: Session): List<DebugBrokerBackend.Control> = synchronized(lock) { s.controls.values.toList() }

    private fun frameOf(s: Session, frameId: Int): Pair<DebugBrokerBackend.Control, Handle> = synchronized(lock) {
        val handle = s.frames[frameId] ?: throw DebugBrokerException(C.DEBUG_ERROR_NO_SUCH_FRAME, "no frame $frameId")
        val control = s.controls[handle.executionId] ?: throw detached(handle.executionId)
        control to handle
    }

    private fun referenceOf(s: Session, reference: Int): Pair<DebugBrokerBackend.Control, Handle> = synchronized(lock) {
        val handle = s.vars[reference] ?: throw DebugBrokerException(C.DEBUG_ERROR_NO_SUCH_REFERENCE, "no variables reference $reference")
        val control = s.controls[handle.executionId] ?: throw detached(handle.executionId)
        control to handle
    }

    /** The only control, or the first with a stopped thread. zh-CN: 唯一的控制, 否则第一个有停下线程的控制. */
    private fun defaultControl(s: Session): DebugBrokerBackend.Control {
        val controls = controlsOf(s)
        if (controls.isEmpty()) throw DebugBrokerException(C.DEBUG_ERROR_DETACHED, "the session controls no target")
        if (controls.size == 1) return controls[0]
        return controls.firstOrNull { control ->
            runCatching { control.threads().any { it.state == DebugThreadState.STOPPED } }.getOrDefault(false)
        } ?: controls[0]
    }

    private fun pageSize(args: JSONObject, key: String, max: Int): Int {
        val value = DebugBrokerArgs.int(args, key) ?: return max
        if (value < 0) throw DebugBrokerErrors.invalid("$key must not be negative")
        return if (value == 0) max else value.coerceAtMost(max)
    }

    private fun refreshSources(s: Session, control: DebugBrokerBackend.Control) {
        val infos = try {
            control.sources()
        } catch (e: DebugException) {
            return
        }
        synchronized(lock) { infos.forEach { s.cacheSource(control.executionId, it) } }
    }

    private fun sourceNameOf(s: Session, value: Any?): String = when (value) {
        null -> throw DebugBrokerErrors.invalid("${F.SOURCE} is required")
        is String -> value.ifEmpty { throw DebugBrokerErrors.invalid("${F.SOURCE} is empty") }.let { normalizeName(it) }
        is JSONObject -> {
            val reference = DebugBrokerArgs.int(value, F.SOURCE_REFERENCE)
            val sourceName = DebugBrokerArgs.string(value, F.SOURCE_NAME)
            val path = DebugBrokerArgs.string(value, F.PATH)
            val name = DebugBrokerArgs.string(value, F.NAME)
            when {
                reference != null && reference > 0 -> synchronized(lock) { s.sourceNameOfReference(reference) }
                    ?: throw noSuchSource("no source reference $reference")
                // The full source name tells apart sources without a path that share a display name (Q104 B).
                // zh-CN: 完整源名能区分没有路径且显示名相同的源 (Q104 B).
                !sourceName.isNullOrEmpty() -> normalizeName(sourceName)
                !path.isNullOrEmpty() -> normalizeName(path)
                !name.isNullOrEmpty() -> normalizeName(name)
                else -> throw DebugBrokerErrors.invalid("${F.SOURCE} needs a ${F.SOURCE_REFERENCE}, ${F.SOURCE_NAME}, ${F.PATH} or ${F.NAME}")
            }
        }
        else -> throw DebugBrokerErrors.invalid("${F.SOURCE} must be an object or a string")
    }

    private fun sourceJsonByName(s: Session, name: String): JSONObject = synchronized(lock) {
        val executionId = s.sourceInfos.entries.firstOrNull { name in it.value }?.key
        if (executionId != null) sourceJsonLocked(s, executionId, name) else fallbackSourceJson(name)
    }

    /** Called with the lock held. zh-CN: 持锁时调用. */
    private fun sourceJsonLocked(s: Session, executionId: Int, name: String): JSONObject =
        s.sourceInfo(executionId, name)?.let { sourceJson(s, executionId, it) } ?: fallbackSourceJson(name)

    /**
     * A source with a usable path gets `path`, any other a `sourceReference` (Q59 a); every source carries its full name
     * as `sourceName` (Q104 B). Called with the lock held.
     * zh-CN: 有可用路径的源给 `path`, 其他源给 `sourceReference` (Q59 a); 每个源都以 `sourceName` 带上完整源名 (Q104 B). 持锁时调用.
     */
    private fun sourceJson(s: Session, executionId: Int, info: DebugSourceInfo): JSONObject {
        val o = JSONObject().put(F.NAME, DebugBrokerWords.displayName(info.name)).put(F.SOURCE_NAME, info.name)
        if (info.kind == DebugSourceKind.FILE) o.put(F.PATH, info.name) else o.put(F.SOURCE_REFERENCE, s.sourceHandle(executionId, info.reference))
        return o.put(F.ORIGIN, info.origin.key).put(F.INTERNAL, info.isInternal).put(F.LANGUAGE, info.language.key)
    }

    private fun fallbackSourceJson(name: String): JSONObject {
        val o = JSONObject().put(F.NAME, DebugBrokerWords.displayName(name)).put(F.SOURCE_NAME, name)
        if (DebugBrokerWords.isDevicePath(name)) o.put(F.PATH, name)
        val language = if (name.endsWith(".ts") || name.endsWith(".mts") || name.endsWith(".cts")) DebugSourceLanguage.TYPESCRIPT else DebugSourceLanguage.JAVASCRIPT
        return o.put(F.ORIGIN, DebugSourceOrigin.FILE.key).put(F.INTERNAL, false).put(F.LANGUAGE, language.key)
    }

    private fun normalizeName(raw: String): String = runCatching { DebugSourceNames.normalize(raw) }.getOrDefault(raw)

    private fun rawArg(args: JSONObject, key: String): Any? = if (!args.has(key) || args.isNull(key)) null else args.get(key)

    private inline fun ignoreGone(block: () -> Unit) {
        try {
            block()
        } catch (e: DebugException) {
            // The target exited or the control ended meanwhile. zh-CN: 目标已退出或控制已结束.
        }
    }

    private fun noSuchTarget(targetId: String) = DebugBrokerException(C.DEBUG_ERROR_NO_SUCH_TARGET, "no target $targetId")

    private fun detached(executionId: Int) = DebugBrokerException(C.DEBUG_ERROR_DETACHED, "the session does not control ${rhinoId(executionId)}")

    private fun noSuchSource(message: String) = DebugBrokerException(C.DEBUG_ERROR_NO_SUCH_SOURCE, message)

    private fun destroyedMessage(): String = destroyReason?.let { "the debug broker was destroyed: $it" } ?: "the debug broker was destroyed"

    private fun answer(callback: (DebugBrokerResponse) -> Unit, response: DebugBrokerResponse) {
        try {
            callback(response)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ---------------------------------------------------------------- targets and threads

    private fun targetJson(target: DebugBrokerBackend.Target): JSONObject {
        val controller = target.controller
        val o = JSONObject()
            .put(F.TARGET_ID, rhinoId(target.executionId))
            .put(F.NAME, DebugBrokerWords.displayName(target.sourceName))
            .put(F.ENGINE, C.ENGINE_RHINO)
            .put(F.STATE, target.state)
            .putOpt(F.HOLD_REASON, target.holdReason)
            .putOpt(F.PARENT_TARGET_ID, target.parentTargetId ?: target.parentExecutionId?.let { rhinoId(it) })
        if (controller != null) o.put(F.CONTROLLER, if (controller is DebugHostBroker.Session) C.CONTROLLER_REMOTE else C.CONTROLLER_EDITOR)
        o.put(F.START_TIME, target.startTime)
        if (DebugBrokerWords.isDevicePath(target.sourceName)) o.put(F.PROGRAM, target.sourceName)
        return o
    }

    private fun nodeTargetJson(node: NodeTarget): JSONObject = JSONObject()
        .put(F.TARGET_ID, node.id)
        .put(F.NAME, node.name)
        .put(F.ENGINE, C.ENGINE_NODE)
        .put(F.STATE, if (node.exited) C.TARGET_STATE_EXITED else C.TARGET_STATE_RUNNING)
        .put(F.CONTROLLER, C.CONTROLLER_REMOTE)
        .put(F.START_TIME, node.startTime)
        .putOpt(F.PROGRAM, node.program)

    private fun programName(program: DebugBrokerProgram): String = when (program) {
        is DebugBrokerProgram.File -> DebugBrokerWords.displayName(program.path)
        is DebugBrokerProgram.Project -> DebugBrokerWords.displayName(program.path)
        is DebugBrokerProgram.Text -> program.name?.takeIf { it.isNotBlank() } ?: TEXT_PROGRAM_NAME
    }

    private fun programPath(program: DebugBrokerProgram): String? = when (program) {
        is DebugBrokerProgram.File -> program.path
        is DebugBrokerProgram.Project -> program.path
        is DebugBrokerProgram.Text -> null
    }

    private fun threadIdOf(executionId: Int, info: DebugThreadInfo): Int = synchronized(lock) {
        threadIdLocked(executionId, info.id).also { threadInfos[it] = info }
    }

    private fun threadIdOf(executionId: Int, coreThreadId: Int): Int = synchronized(lock) { threadIdLocked(executionId, coreThreadId) }

    private fun threadIdLocked(executionId: Int, coreThreadId: Int): Int {
        val key = pack(executionId, coreThreadId)
        return threadIds.getOrPut(key) { (++threadCounter).also { threadKeys[it] = key } }
    }

    private fun forgetThread(threadId: Int) = synchronized(lock) {
        threadKeys.remove(threadId)?.let { threadIds.remove(it) }
        threadInfos.remove(threadId)
    }

    private fun forgetThreads(executionId: Int) = synchronized(lock) {
        val iterator = threadKeys.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (executionOf(entry.value) == executionId) {
                threadIds.remove(entry.value)
                threadInfos.remove(entry.key)
                iterator.remove()
            }
        }
    }

    /** Thread info from the cache, else from the target. zh-CN: 先查缓存, 否则向目标查询线程信息. */
    private fun threadInfoOf(executionId: Int, coreThreadId: Int, threadId: Int): DebugThreadInfo? {
        synchronized(lock) { threadInfos[threadId] }?.let { return it }
        val info = backend.target(executionId)?.let { target ->
            runCatching { target.threads() }.getOrNull()?.firstOrNull { it.id == coreThreadId }
        } ?: return null
        synchronized(lock) { if (threadKeys[threadId] != null) threadInfos[threadId] = info }
        return info
    }

    private fun watch(target: DebugBrokerBackend.Target) {
        val created = synchronized(lock) {
            if (isDestroyed || target.executionId in watches) return
            TargetWatch(target).also { watches[target.executionId] = it }
        }
        target.addListener(created)
    }

    private fun targetRegistered(target: DebugBrokerBackend.Target) {
        watch(target)
        val snapshot = synchronized(lock) {
            if (isDestroyed) return
            waits.toList()
        }
        offer(Pending.Started(target))
        snapshot.firstOrNull { !it.waiter.isDone && it.waiter.matches(target) }?.waiter?.complete(target)
    }

    private fun targetUnregistered(target: DebugBrokerBackend.Target) {
        targetGone(target.executionId, null)
        val watch = synchronized(lock) {
            exited.remove(target.executionId)
            watches.remove(target.executionId)
        }
        watch?.let { runCatching { target.removeListener(it) } }
    }

    private fun targetGone(executionId: Int, error: Throwable?) {
        val sessionId = synchronized(lock) {
            if (isDestroyed || !exited.add(executionId)) return
            val owner = sessions.values.firstOrNull { executionId in it.controls }
            owner?.forgetTarget(executionId)
            owner?.id
        }
        val text = error?.let(::exitTextOf)
        offer(Pending.Exited(executionId, sessionId, text?.let { DebugBrokerErrors.clip(it, C.MAX_EVENT_TEXT_BYTES) }))
    }

    // A script that does not compile (a TypeScript launch, Q139 A) ends with its diagnostics, one per line, as the console
    // shows them and as a Node.js launch answers launch_failed. zh-CN: 不能编译的脚本 (TypeScript 启动, Q139 A) 以诊断结束, 每行一条,
    // 与控制台显示的一致, 也与 Node.js 启动答 launch_failed 时一致.
    private fun exitTextOf(e: Throwable): String {
        val compilation = generateSequence(e) { it.cause }.take(8).filterIsInstance<ScriptCompilationException>().firstOrNull()
        if (compilation != null) return "${compilation.javaClass.simpleName}: ${compilation.consoleMessage}"
        return e.message?.let { "${e.javaClass.simpleName}: $it" } ?: e.javaClass.simpleName
    }

    // ---------------------------------------------------------------- events

    private fun offer(item: Pending) {
        if (isDestroyed) return
        events.offer(item)
        scheduleDrain()
    }

    private fun scheduleDrain() {
        if (sink == null || isDestroyed || events.size == 0) return
        if (!draining.compareAndSet(false, true)) return
        try {
            executor.execute(::drain)
        } catch (e: RejectedExecutionException) {
            draining.set(false)
        }
    }

    private fun drain() {
        try {
            while (!isDestroyed) {
                val target = sink ?: break
                val (item, dropped) = events.poll() ?: break
                val outgoing = try {
                    convert(item)
                } catch (e: RuntimeException) {
                    e.printStackTrace()
                    emptyList()
                }
                if (outgoing.isEmpty()) {
                    carriedDrops += dropped
                    continue
                }
                outgoing.forEachIndexed { i, o ->
                    val drops = if (i == 0) (dropped + carriedDrops).also { carriedDrops = 0 } else 0
                    val event = DebugBrokerEvent(o.type, o.targetId, o.sessionId, sequence.incrementAndGet(), clock(), o.body.toString(), drops)
                    try {
                        target(event)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        } finally {
            draining.set(false)
        }
        scheduleDrain()
    }

    private fun convert(item: Pending): List<Outgoing> = when (item) {
        is Pending.Core -> convertCore(item.session, item.event)
        is Pending.Started -> {
            val executionId = item.target.executionId
            val sessionId = synchronized(lock) { sessions.values.firstOrNull { executionId in it.controls }?.id }
            listOf(Outgoing(C.DEBUG_EVENT_TARGET_STARTED, rhinoId(executionId), sessionId, JSONObject().put(F.TARGET, targetJson(item.target))))
        }
        is Pending.Exited -> {
            forgetThreads(item.executionId)
            listOf(Outgoing(C.DEBUG_EVENT_TARGET_EXITED, rhinoId(item.executionId), item.sessionId, JSONObject().putOpt(F.ERROR, item.error)))
        }
        is Pending.ChildStarted -> convertChildStarted(item)
        is Pending.NodeStarted -> listOf(
            Outgoing(C.DEBUG_EVENT_TARGET_STARTED, item.node.id, item.node.session.id, JSONObject().put(F.TARGET, nodeTargetJson(item.node))),
        )
        is Pending.NodeExited -> listOf(
            Outgoing(C.DEBUG_EVENT_TARGET_EXITED, item.node.id, item.node.session.id, JSONObject().putOpt(F.EXIT_CODE, item.exitCode).putOpt(F.ERROR, item.error)),
        )
    }

    // Only to the session of the parent; a held child that ended or found a controller meanwhile is not announced.
    // zh-CN: 只发给父目标所在的会话; 期间已结束或已有控制者的被持有子目标不再宣告.
    private fun convertChildStarted(item: Pending.ChildStarted): List<Outgoing> {
        if (synchronized(lock) { item.session.closed }) return emptyList()
        val target = backend.target(item.executionId)?.takeIf { !it.isClosed && it.state == C.TARGET_STATE_HELD } ?: return emptyList()
        val body = JSONObject().put(F.TARGET, targetJson(target))
        return listOf(Outgoing(C.DEBUG_EVENT_CHILD_TARGET_STARTED, rhinoId(item.executionId), item.session.id, body))
    }

    private fun convertCore(s: Session, event: DebugEvent): List<Outgoing> {
        if (synchronized(lock) { s.closed }) return emptyList()
        val executionId = event.executionId
        val targetId = rhinoId(executionId)
        fun one(type: String, body: JSONObject) = listOf(Outgoing(type, targetId, s.id, body))
        return when (event) {
            is DebugEvent.Stopped -> {
                val threadId = threadIdOf(executionId, event.threadId)
                val body = JSONObject().put(F.THREAD_ID, threadId)
                val conditionError = event.conditionError
                val data = event.dataBreakpoint
                if (conditionError != null) {
                    body.put(F.REASON, C.STOP_REASON_CONDITION_ERROR).put(F.TEXT, DebugBrokerErrors.clip(conditionError, C.MAX_EVENT_TEXT_BYTES))
                } else if (data != null) {
                    body.put(F.REASON, C.STOP_REASON_DATA_BREAKPOINT).put(F.TEXT, DebugBrokerErrors.clip(data.description, C.MAX_EVENT_TEXT_BYTES))
                    body.put(F.DESCRIPTION, DebugBrokerErrors.clip(DebugBrokerWords.dataStop(data, event.sourceName), C.MAX_EVENT_TEXT_BYTES))
                } else {
                    body.put(F.REASON, DebugBrokerWords.stopReason(event.reason))
                }
                event.exception?.let { exception ->
                    body.put(F.TEXT, DebugBrokerErrors.clip(exception.typeName, C.MAX_EVENT_TEXT_BYTES))
                    body.put(F.DESCRIPTION, DebugBrokerErrors.clip(exception.description, C.MAX_EVENT_TEXT_BYTES))
                }
                body.put(F.ALL_THREADS_STOPPED, event.allThreadsStopped)
                val hits = synchronized(lock) { event.hitBreakpointIds.mapNotNull { s.breakpointIds[pack(executionId, it)] } }
                if (hits.isNotEmpty()) body.put(F.HIT_BREAKPOINT_IDS, JSONArray(hits))
                body.put(F.UI_THREAD, event.uiThread || threadInfoOf(executionId, event.threadId, threadId)?.role == DebugThreadRole.UI)
                event.uiThreadPauseRemainingMs?.let { body.put(F.UI_THREAD_PAUSE_REMAINING_MS, it.coerceAtLeast(0L)) }
                one(C.DEBUG_EVENT_STOPPED, body)
            }
            is DebugEvent.Continued -> one(
                C.DEBUG_EVENT_CONTINUED,
                JSONObject()
                    .put(F.THREAD_ID, threadIdOf(executionId, event.threadId))
                    .put(F.ALL_THREADS_CONTINUED, event.allThreadsContinued)
                    .put(F.REASON, DebugBrokerWords.continueReason(event.reason)),
            )
            is DebugEvent.ThreadStarted -> {
                val threadId = threadIdOf(executionId, event.threadId)
                val info = threadInfoOf(executionId, event.threadId, threadId)
                val thread = info?.let { DebugBrokerWords.threadJson(threadId, it, targetId) } ?: JSONObject()
                    .put(F.THREAD_ID, threadId)
                    .put(F.NAME, event.name)
                    .put(F.JAVA_NAME, event.name)
                    .put(F.ROLE, DebugThreadRole.OTHER.key)
                    .put(F.STATE, C.THREAD_STATE_RUNNING)
                    .put(F.TARGET_ID, targetId)
                one(C.DEBUG_EVENT_THREAD_STARTED, JSONObject().put(F.THREAD, thread))
            }
            is DebugEvent.ThreadExited -> {
                val threadId = threadIdOf(executionId, event.threadId)
                forgetThread(threadId)
                one(C.DEBUG_EVENT_THREAD_EXITED, JSONObject().put(F.THREAD_ID, threadId))
            }
            is DebugEvent.Output -> {
                val source = event.sourceName?.takeIf { it.isNotEmpty() }?.let { name -> synchronized(lock) { sourceJsonLocked(s, executionId, name) } }
                val category = DebugBrokerWords.outputCategory(event.category)
                val level = event.level?.let(DebugBrokerWords::outputLevel)
                DebugBrokerText.splitUtf8(event.text, C.MAX_OUTPUT_EVENT_BYTES).map { part ->
                    val body = JSONObject().put(F.CATEGORY, category).put(F.OUTPUT, part).putOpt(F.LEVEL, level).putOpt(F.SOURCE, source)
                    if (event.line >= 1) body.put(F.LINE, event.line)
                    Outgoing(C.DEBUG_EVENT_OUTPUT, targetId, s.id, body)
                }
            }
            is DebugEvent.SourceLoaded -> {
                val source = synchronized(lock) {
                    s.cacheSource(executionId, event.source)
                    sourceJson(s, executionId, event.source)
                }
                one(C.DEBUG_EVENT_SOURCE_LOADED, JSONObject().put(F.REASON, C.CHANGE_REASON_NEW).put(F.SOURCE, source))
            }
            is DebugEvent.BreakpointChanged -> {
                val breakpoint = event.breakpoint
                val id = synchronized(lock) { s.breakpointIds[pack(executionId, breakpoint.id)] } ?: return emptyList()
                val json = breakpointJson(id, breakpoint, breakpoint.requestedLine, sourceJsonByName(s, breakpoint.sourceName))
                one(C.DEBUG_EVENT_BREAKPOINT_CHANGED, JSONObject().put(F.REASON, C.CHANGE_REASON_CHANGED).put(F.BREAKPOINT, json))
            }
            is DebugEvent.DataBreakpointChanged -> {
                val breakpoint = event.breakpoint
                val id = synchronized(lock) { s.breakpointIds[pack(executionId, breakpoint.id)] } ?: return emptyList()
                one(C.DEBUG_EVENT_BREAKPOINT_CHANGED, JSONObject().put(F.REASON, C.CHANGE_REASON_CHANGED).put(F.BREAKPOINT, dataBreakpointJson(id, breakpoint, null)))
            }
            is DebugEvent.TargetExited -> emptyList()
        }
    }

    // ---------------------------------------------------------------- inner types

    private class Outgoing(val type: String, val targetId: String, val sessionId: Int?, val body: JSONObject)

    private sealed class Pending {
        class Core(val session: Session, val event: DebugEvent) : Pending()
        class Started(val target: DebugBrokerBackend.Target) : Pending()
        class Exited(val executionId: Int, val sessionId: Int?, val error: String?) : Pending()
        class ChildStarted(val session: Session, val executionId: Int) : Pending()
        class NodeStarted(val node: NodeTarget) : Pending()
        class NodeExited(val node: NodeTarget, val exitCode: Int?, val error: String?) : Pending()
    }

    private class Handle(val executionId: Int, val thread: Int?, val coreId: Int)

    private class BreakpointSpec(val id: Int, val request: BreakpointRequest)

    private class AttachWait(val session: Session, val waiter: DebugBrokerWaiter<DebugBrokerBackend.Target>)

    private class NodeTarget(val id: String, val name: String, val program: String?, val startTime: Long, val session: Session) {
        @Volatile
        var executionId: String? = null

        /** The parent of the child scripts with `nodeChildTargets` (Q99 B). zh-CN: 带 `nodeChildTargets` 时的子脚本父方 (Q99 B). */
        @Volatile
        var childParent: DebugExternalParent? = null

        @Volatile
        var childOptions: DebugBrokerAttachOptions? = null

        @Volatile
        var announced = false

        @Volatile
        var exited = false
    }

    /** Hears TargetExited of every target, controlled or not. zh-CN: 接收每个目标 (无论是否受控) 的 TargetExited. */
    private inner class TargetWatch(val target: DebugBrokerBackend.Target) : DebugEventListener {
        override fun onEvent(event: DebugEvent) {
            if (event is DebugEvent.TargetExited) targetGone(target.executionId, event.error)
        }
    }

    private inner class Reply(val session: Session, val requestId: Long, val callback: (DebugBrokerResponse) -> Unit) {

        private val done = AtomicBoolean()

        val isDone: Boolean get() = done.get()

        fun ok(result: JSONObject) {
            val text = result.toString()
            if (DebugBrokerText.utf8Length(text) > C.MAX_PAYLOAD_BYTES) {
                fail(C.DEBUG_ERROR_PAYLOAD_TOO_LARGE, "the result exceeds ${C.MAX_PAYLOAD_BYTES} bytes")
            } else {
                send(DebugBrokerResponse.success(requestId, text))
            }
        }

        fun fail(code: String, message: String) = send(DebugBrokerResponse.failure(requestId, code, DebugBrokerErrors.clip(message)))

        fun fail(error: Throwable) = DebugBrokerErrors.failureOf(error).let { fail(it.code, it.message) }

        private fun send(response: DebugBrokerResponse) {
            if (!done.compareAndSet(false, true)) return
            synchronized(lock) { session.replies.remove(this) }
            answer(callback, response)
        }

    }

    /** One `requestSessionId` of the plugin: a front end of the debug core. zh-CN: 插件的一个 `requestSessionId`, 即调试核心的一个前端. */
    private inner class Session(val id: Int) : DebugFrontend {

        @Volatile
        var clientName: String? = null

        override val label: String get() = clientName?.takeIf { it.isNotBlank() } ?: C.CONTROLLER_REMOTE

        val lane = DebugBrokerLane(executor)
        val replies = HashSet<Reply>()
        val controls = LinkedHashMap<Int, DebugBrokerBackend.Control>()
        var options = DebugBrokerAttachOptions()
        val breakpoints = LinkedHashMap<String, List<BreakpointSpec>>()
        var breakpointCounter = 0
        val breakpointIds = HashMap<Long, Int>()
        val coreBreakpoints = HashMap<Pair<Int, String>, List<Int>>()

        /** The core ids of the data breakpoints per target (3-Probe P10.2c). zh-CN: 各目标的数据断点核心 id (3-Probe P10.2c). */
        val coreDataBreakpoints = HashMap<Int, List<Int>>()

        /** Null until `exceptions.setFilters`, so the core keeps its defaults (Q45). zh-CN: 调用 `exceptions.setFilters` 之前为 null, 核心保持默认 (Q45). */
        var filters: Set<ExceptionFilter>? = null
        val frames = HashMap<Int, Handle>()
        val frameIndex = HashMap<Long, Int>()
        var frameCounter = 0
        val vars = HashMap<Int, Handle>()
        val varIndex = HashMap<Long, Int>()
        var varCounter = 0
        val sourceRefs = HashMap<Int, Long>()
        val sourceIndex = HashMap<Long, Int>()
        var sourceCounter = 0
        val sourceInfos = HashMap<Int, HashMap<String, DebugSourceInfo>>()
        val nodeIds = HashSet<String>()

        /** Joined child sessions: child execution id to parent execution id (notes 9.5). zh-CN: 并入的子会话: 子执行 id 到父执行 id (笔记 9.5). */
        val childParents = HashMap<Int, Int>()

        /** Joined children of Node.js targets: child execution id to `node:<n>` (Q99 B). zh-CN: Node.js 目标并入的子脚本: 子执行 id 到 `node:<n>` (Q99 B). */
        val nodeChildren = HashMap<Int, String>()
        var closed = false

        // Called by the core on the thread that starts the child, before any event of the child target (notes 9.5).
        // zh-CN: 由核心在启动子脚本的线程上调用, 早于子目标的任何事件 (笔记 9.5).
        override fun onChildEvent(event: DebugChildEvent) {
            if (synchronized(lock) { closed }) return
            childEvent(this, event)
        }

        override fun onEvent(event: DebugEvent) {
            synchronized(lock) {
                if (closed) return
                when (event) {
                    is DebugEvent.TargetExited -> return
                    is DebugEvent.Continued -> invalidate(event.executionId, event.threadId, event.allThreadsContinued)
                    is DebugEvent.SourceLoaded -> cacheSource(event.executionId, event.source)
                    else -> Unit
                }
            }
            offer(Pending.Core(this, event))
        }

        // The members below are called with the lock held. zh-CN: 以下成员在持锁时调用.

        fun frameHandle(executionId: Int, thread: Int, coreId: Int): Int {
            val key = pack(executionId, coreId)
            return frameIndex.getOrPut(key) { (++frameCounter).also { frames[it] = Handle(executionId, thread, coreId) } }
        }

        fun varHandle(executionId: Int, thread: Int?, coreReference: Int): Int {
            if (coreReference == 0) return 0
            val key = pack(executionId, coreReference)
            return varIndex.getOrPut(key) { (++varCounter).also { vars[it] = Handle(executionId, thread, coreReference) } }
        }

        fun sourceHandle(executionId: Int, coreReference: Int): Int {
            val key = pack(executionId, coreReference)
            return sourceIndex.getOrPut(key) { (++sourceCounter).also { sourceRefs[it] = key } }
        }

        fun cacheSource(executionId: Int, info: DebugSourceInfo) {
            sourceInfos.getOrPut(executionId) { HashMap() }[info.name] = info
        }

        fun sourceInfo(executionId: Int, name: String): DebugSourceInfo? = sourceInfos[executionId]?.get(name)

        fun sourceNameOfReference(reference: Int): String? {
            val key = sourceRefs[reference] ?: return null
            val coreReference = coreOf(key)
            return sourceInfos[executionOf(key)]?.values?.firstOrNull { it.reference == coreReference }?.name
        }

        /** Handles expire when their thread continues (T11). zh-CN: 线程继续时句柄失效 (T11). */
        fun invalidate(executionId: Int, coreThreadId: Int, allThreads: Boolean) {
            val expired: (Handle) -> Boolean = { it.executionId == executionId && (allThreads || it.thread == null || it.thread == coreThreadId) }
            removeHandles(frames, frameIndex, expired)
            removeHandles(vars, varIndex, expired)
        }

        fun forgetTarget(executionId: Int) {
            controls.remove(executionId)
            val ofTarget: (Handle) -> Boolean = { it.executionId == executionId }
            removeHandles(frames, frameIndex, ofTarget)
            removeHandles(vars, varIndex, ofTarget)
            sourceRefs.entries.removeAll { entry -> (executionOf(entry.value) == executionId).also { if (it) sourceIndex.remove(entry.value) } }
            sourceInfos.remove(executionId)
            coreBreakpoints.keys.removeAll { it.first == executionId }
            coreDataBreakpoints.remove(executionId)
            breakpointIds.keys.removeAll { executionOf(it) == executionId }
            childParents.remove(executionId)
            nodeChildren.remove(executionId)
        }

        /**
         * Forgets the child sessions joined below [parentExecutionId] and returns their controls. Only for a detach: when a
         * parent ends by itself its joined children keep running in this session.
         * zh-CN: 忘记 [parentExecutionId] 之下并入的子会话并返回其控制. 仅用于分离: 父目标自行结束时, 并入的子脚本继续在本会话中运行.
         */
        fun takeJoined(parentExecutionId: Int): List<DebugBrokerBackend.Control> {
            val taken = ArrayList<DebugBrokerBackend.Control>()
            childParents.filterValues { it == parentExecutionId }.keys.forEach { child ->
                controls[child]?.let { taken += it }
                forgetTarget(child)
                taken += takeJoined(child)
            }
            return taken
        }

        /** As [takeJoined], for the children joined below the Node.js target [nodeId] (Q99 B). zh-CN: 与 [takeJoined] 相同, 用于 Node.js 目标 [nodeId] 之下并入的子脚本 (Q99 B). */
        fun takeNodeJoined(nodeId: String): List<DebugBrokerBackend.Control> {
            val taken = ArrayList<DebugBrokerBackend.Control>()
            nodeChildren.filterValues { it == nodeId }.keys.forEach { child ->
                controls[child]?.let { taken += it }
                forgetTarget(child)
                taken += takeJoined(child)
            }
            return taken
        }

        fun clear() {
            controls.clear()
            breakpoints.clear()
            breakpointIds.clear()
            coreBreakpoints.clear()
            coreDataBreakpoints.clear()
            filters = null
            frames.clear()
            frameIndex.clear()
            vars.clear()
            varIndex.clear()
            sourceRefs.clear()
            sourceIndex.clear()
            sourceInfos.clear()
            nodeIds.clear()
            childParents.clear()
            nodeChildren.clear()
        }

        private fun removeHandles(map: HashMap<Int, Handle>, index: HashMap<Long, Int>, predicate: (Handle) -> Boolean) {
            val iterator = map.entries.iterator()
            while (iterator.hasNext()) {
                val handle = iterator.next().value
                if (predicate(handle)) {
                    index.remove(pack(handle.executionId, handle.coreId))
                    iterator.remove()
                }
            }
        }

    }

    companion object {

        const val RHINO_PREFIX = "rhino:"
        const val NODE_PREFIX = "node:"

        /**
         * Every method a version 1 host serves; [DATA_METHODS] are added with a backend that supports data breakpoints.
         * zh-CN: v1 宿主服务的全部方法; 后端支持数据断点时另加 [DATA_METHODS].
         */
        val METHODS: List<String> = listOf(
            C.METHOD_TARGETS_LIST,
            C.METHOD_TARGET_LAUNCH,
            C.METHOD_TARGET_ATTACH,
            C.METHOD_TARGET_CONFIGURATION_DONE,
            C.METHOD_TARGET_DETACH,
            C.METHOD_TARGET_TERMINATE,
            C.METHOD_SESSION_CLOSE,
            C.METHOD_BREAKPOINTS_SET,
            C.METHOD_BREAKPOINTS_LOCATIONS,
            C.METHOD_EXCEPTIONS_SET_FILTERS,
            C.METHOD_THREADS_LIST,
            C.METHOD_THREAD_PAUSE,
            C.METHOD_THREAD_CONTINUE,
            C.METHOD_THREAD_NEXT,
            C.METHOD_THREAD_STEP_IN,
            C.METHOD_THREAD_STEP_OUT,
            C.METHOD_STACK_FRAMES,
            C.METHOD_STACK_SCOPES,
            C.METHOD_VARIABLES_LIST,
            C.METHOD_VARIABLES_SET,
            C.METHOD_EVALUATE,
            C.METHOD_COMPLETIONS,
            C.METHOD_EXCEPTION_INFO,
            C.METHOD_SOURCES_LIST,
            C.METHOD_SOURCES_CONTENT,
        )

        /** The methods of feature `data_breakpoints` (3-Probe P10.2c). zh-CN: 特性 `data_breakpoints` 的方法 (3-Probe P10.2c). */
        val DATA_METHODS: List<String> = listOf(C.METHOD_BREAKPOINTS_DATA_INFO, C.METHOD_BREAKPOINTS_SET_DATA)

        private const val DATA_ID_SEPARATOR = '/'

        /**
         * Features announced with every backend; ui_thread_pause, child_sessions, node_launch, node_child_targets and
         * data_breakpoints (3-Probe P10.2c) are added when available.
         * zh-CN: 任何后端都宣告的特性; ui_thread_pause, child_sessions, node_launch, node_child_targets 与 data_breakpoints (3-Probe P10.2c)
         * 在可用时追加.
         */
        val FEATURES: List<String> = listOf(
            C.FEATURE_CONDITIONAL_BREAKPOINTS,
            C.FEATURE_HIT_CONDITIONAL_BREAKPOINTS,
            C.FEATURE_LOG_POINTS,
            C.FEATURE_BREAKPOINT_LOCATIONS,
            C.FEATURE_EXCEPTION_INFO,
            C.FEATURE_SET_VARIABLE,
            C.FEATURE_COMPLETIONS,
            C.FEATURE_LOADED_SOURCES,
            C.FEATURE_JUST_MY_CODE,
            C.FEATURE_TYPESCRIPT_SOURCE_MAPS,
            C.FEATURE_SOURCE_NAMES,
            // Open frames of development connection tunnels carry the peer address (Q137 A, T179).
            // zh-CN: 开发连接隧道的 open 帧携带对端地址 (Q137 A, T179).
            C.FEATURE_TUNNEL_PEER_ADDRESS,
        )

        const val RHINO_LAUNCH_UNAVAILABLE = "Rhino target.launch is not available from this debug backend; attach to a running script instead"
        const val NODE_UNAVAILABLE = "no Node.js runtime plugin with debug launch is available"
        private const val NOT_LOADED = "the source is not loaded in a controlled target yet"
        private const val TEXT_PROGRAM_NAME = "script"
        private const val EMPTY = "{}"

        private val LAUNCH_ENGINES = setOf(C.LAUNCH_ENGINE_AUTO, C.ENGINE_RHINO, C.ENGINE_NODE)

        private val OLDEST_FIRST = compareBy<DebugBrokerBackend.Target>({ it.startTime }, { it.executionId })

        fun rhinoId(executionId: Int): String = "$RHINO_PREFIX$executionId"

        fun parseRhinoId(targetId: String): Int? = targetId.takeIf { it.startsWith(RHINO_PREFIX) }?.substring(RHINO_PREFIX.length)?.toIntOrNull()

        private fun pack(high: Int, low: Int): Long = (high.toLong() shl 32) or (low.toLong() and 0xffffffffL)

        private fun executionOf(key: Long): Int = (key shr 32).toInt()

        private fun coreOf(key: Long): Int = key.toInt()

    }

}
