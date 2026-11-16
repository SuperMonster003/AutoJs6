package org.autojs.autojs.core.debug

import android.os.Looper
import org.autojs.autojs.core.looper.TimerThread
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.project.ProjectLauncher
import org.autojs.autojs.rhino.AutoJsContext
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptLaunchSourceFactory
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.script.StringScriptSource
import org.autojs.autojs.script.TypeScriptStringSource
import org.mozilla.javascript.Context
import org.mozilla.javascript.debug.Debugger
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import java.util.function.BooleanSupplier
import kotlin.concurrent.withLock

/**
 * The process-wide entry of debugging (3-Probe Debugger ROADMAP P1.1): the debuggable executions ([DebugTarget]) and their
 * frontends. Debugging is on while a lease of [enableDebugging] is open: then each Rhino execution that starts gets a target,
 * until its engine ends (T32). With no lease, nothing is registered with [ScriptEngineService] and no Context carries a
 * debugger of this core.
 * zh-CN: 进程级的调试入口 (3-Probe Debugger ROADMAP P1.1): 可调试的执行 ([DebugTarget]) 及其前端. 存在未关闭的 [enableDebugging] 租约时调试开启:
 * 此后开始的每个 Rhino 执行得到一个目标, 直到其引擎结束 (T32). 没有租约时, 不向 [ScriptEngineService] 登记任何东西, 也没有 Context 挂本核心的调试器.
 */
class DebugCore internal constructor(private val host: DebugHost) {

    private val targets = ConcurrentHashMap<Int, DebugTarget>()
    private val listeners = CopyOnWriteArrayList<DebugCoreListener>()
    private val leaseLock = Any()
    private var leases = 0

    // Leases plus starts let through but not yet at onStart: the execution listener stays registered while any is left (P1.7).
    // Guarded by leaseLock. zh-CN: 租约数加上已放行但尚未到达 onStart 的启动数: 其中任一不为零时执行监听器保持登记 (P1.7). 由 leaseLock 保护.
    private var listenerRefs = 0

    // The executions that carry a debugging request, from their start to onStart, by execution id (P1.7).
    // zh-CN: 带调试请求的执行, 从启动到 onStart 期间, 按执行 id 索引 (P1.7).
    private val pendingStarts = ConcurrentHashMap<Int, PendingStart>()

    private val targetsLock = ReentrantLock()
    private val targetsChanged = targetsLock.newCondition()

    /**
     * The debugging service, set by the session controller of the plugin (P2.2); "debug run" asks it to listen while it waits.
     * zh-CN: 调试服务, 由插件的会话控制器设置 (P2.2); "调试运行" 等待期间请求它监听.
     */
    @Volatile
    var serverHost: DebugServerHost? = null

    // How long a child target waits for a session of its own ([CHILD_HOLD_TIMEOUT_MS]; tests shorten it).
    // zh-CN: 子目标等待独立会话的时长 ([CHILD_HOLD_TIMEOUT_MS]; 测试中缩短).
    @Volatile
    internal var childHoldTimeoutMs = CHILD_HOLD_TIMEOUT_MS

    private val childTimer: ScheduledThreadPoolExecutor by lazy {
        ScheduledThreadPoolExecutor(1) { runnable -> Thread(runnable, "debug-child-hold").apply { isDaemon = true } }.apply {
            setKeepAliveTime(10, TimeUnit.SECONDS)
            allowCoreThreadTimeOut(true)
            removeOnCancelPolicy = true
        }
    }

    @Volatile
    var isEnabled = false
        private set

    private val executionListener = ExecutionListener()

    /**
     * Turns debugging on until the returned lease is closed; [listener] learns about targets meanwhile. Executions that
     * started before stay without a target.
     * zh-CN: 开启调试, 直到返回的租约被关闭; 期间 [listener] 获知目标的登记与注销. 在此之前已开始的执行没有目标.
     */
    fun enableDebugging(listener: DebugCoreListener? = null): AutoCloseable {
        synchronized(leaseLock) {
            leases++
            retainListenerLocked()
            isEnabled = true
        }
        listener?.let { listeners += it }
        val closed = AtomicBoolean()
        return AutoCloseable {
            if (!closed.compareAndSet(false, true)) return@AutoCloseable
            listener?.let { listeners -= it }
            releaseLease()
        }
    }

    fun targets(): List<DebugTarget> = targets.values.concurrentSnapshot().sortedBy { it.executionId }

    fun target(executionId: Int): DebugTarget? = targets[executionId]

    /** [DebugTarget.attach] for the execution [executionId]. zh-CN: 对执行 [executionId] 调用 [DebugTarget.attach]. */
    fun attach(executionId: Int, frontend: DebugFrontend, stopAllThreads: Boolean = true): DebugSession =
        (targets[executionId] ?: throw DebugException(DebugError.NO_SUCH_TARGET)).attach(frontend, stopAllThreads)

    /** [DebugTarget.attach] with options for the execution [executionId] (P1.7). zh-CN: 带选项对执行 [executionId] 调用 [DebugTarget.attach] (P1.7). */
    fun attach(executionId: Int, frontend: DebugFrontend, options: DebugAttachOptions): DebugSession =
        (targets[executionId] ?: throw DebugException(DebugError.NO_SUCH_TARGET)).attach(frontend, options)

    /**
     * The first target (by execution id) that has not exited and matches [predicate], waiting up to [timeoutMillis] for one to
     * be registered; null when none comes (P1.7). The caller caps the time ([MAX_TARGET_WAIT_MS]).
     * zh-CN: 第一个 (按执行 id) 未退出且满足 [predicate] 的目标, 没有时最多等 [timeoutMillis] 毫秒等它登记; 没等到时为 null (P1.7). 时长上限 ([MAX_TARGET_WAIT_MS]) 由调用方控制.
     */
    fun awaitTarget(timeoutMillis: Long, predicate: (DebugTarget) -> Boolean): DebugTarget? {
        if (timeoutMillis < 0) throw DebugException(DebugError.INVALID_ARGUMENTS, "${DebugError.INVALID_ARGUMENTS.code}: timeoutMillis")
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        targetsLock.withLock {
            while (true) {
                targets().firstOrNull { !it.isClosed && predicate(it) }?.let { return it }
                val left = deadline - System.nanoTime()
                if (left <= 0L) return null
                targetsChanged.awaitNanos(left)
            }
        }
    }

    /**
     * The engine of [program] as the contract names it: "rhino", "node", or the name of another engine (P1.7);
     * [DebugError.LAUNCH_FAILED] when it is missing.
     * zh-CN: 契约中 [program] 的引擎名: "rhino", "node" 或其他引擎的名称 (P1.7); 程序不存在时得到 [DebugError.LAUNCH_FAILED].
     */
    fun engineOf(program: DebugProgram): String {
        checkProgram(program)
        return try {
            host.engineOf(program)
        } catch (e: DebugException) {
            throw e
        } catch (e: Exception) {
            throw launchFailed(e)
        }
    }

    /**
     * Starts [program] under [frontend] (DAP `launch`, P1.7): the returned session controls a target that is held
     * ([DebugTargetState.HELD], [DebugHoldReason.LAUNCH]): the execution exists and is registered, but runs only at
     * [DebugSession.configurationDone]. Fails with [DebugError.LAUNCH_FAILED] while debugging is off or when the program is
     * missing or does not start, [DebugError.ENGINE_UNAVAILABLE] for an engine other than Rhino, and
     * [DebugError.INVALID_ARGUMENTS] for bad arguments.
     * zh-CN: 在 [frontend] 控制下启动 [program] (DAP `launch`, P1.7): 返回的会话控制一个被持有的目标 ([DebugTargetState.HELD], [DebugHoldReason.LAUNCH]):
     * 执行已创建并登记, 但在 [DebugSession.configurationDone] 时才运行. 调试未开启, 程序不存在或无法启动时以 [DebugError.LAUNCH_FAILED] 失败,
     * 引擎不是 Rhino 时为 [DebugError.ENGINE_UNAVAILABLE], 参数不合法时为 [DebugError.INVALID_ARGUMENTS].
     */
    fun launch(program: DebugProgram, frontend: DebugFrontend, options: DebugLaunchOptions = DebugLaunchOptions()): DebugSession {
        if (!isEnabled) throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: debugging is off")
        checkProgram(program)
        val request = DebugStartRequest(this, DebugStartRequest.Kind.LAUNCH, program.path, options.stopOnEntry, frontend, options.attach)
        startProgram(program, options.workingDirectory, request)
        return request.session ?: throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: not debuggable")
    }

    /**
     * A launch for an execution its caller starts itself (the debugger of the editor, P1.9): put into
     * [ExecutionConfig.debugRequest], it makes the start of that execution like one of [launch]: held, with [frontend] in
     * control before the target is listed, and [DebugStartRequest.session] set once the execution exists. Needs a lease, like
     * [launch]; [program] is shown as `program` of the target.
     * zh-CN: 由调用方自行启动的执行的 launch 请求 (编辑器调试器, P1.9): 放进 [ExecutionConfig.debugRequest] 后, 该执行的启动与 [launch] 相同:
     * 被持有, 在目标列出之前由 [frontend] 控制, 执行创建后 [DebugStartRequest.session] 即被设置. 与 [launch] 一样需要租约; [program] 作为目标的 `program` 显示.
     */
    fun launchRequest(frontend: DebugFrontend, options: DebugAttachOptions = DebugAttachOptions(), stopOnEntry: Boolean = false, program: String? = null): DebugStartRequest {
        if (!isEnabled) throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: debugging is off")
        return DebugStartRequest(this, DebugStartRequest.Kind.LAUNCH, program, stopOnEntry, frontend, options)
    }

    /**
     * Runs [program] once a frontend has attached and ended its configuration ("debug run" of the app, P1.7), see
     * [DebugWaitHandle]; fails like [launch], except that it needs no lease.
     * zh-CN: 在前端附加并结束配置之后运行 [program] (应用内的 "调试运行", P1.7), 见 [DebugWaitHandle]; 失败情形与 [launch] 相同, 但不需要租约.
     */
    fun runWaitingForDebugger(program: DebugProgram, options: DebugWaitOptions = DebugWaitOptions()): DebugWaitHandle {
        if (options.timeoutMs !in 0..MAX_TARGET_WAIT_MS) {
            throw DebugException(DebugError.INVALID_ARGUMENTS, "${DebugError.INVALID_ARGUMENTS.code}: timeoutMs")
        }
        checkProgram(program)
        val handle = DebugWaitHandle(this, program, options.timeoutMs)
        handle.open()
        try {
            val request = DebugStartRequest(this, DebugStartRequest.Kind.WAIT, program.path, options.stopOnEntry, waitHandle = handle)
            startProgram(program, options.workingDirectory, request)
            if (handle.target == null) throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: not debuggable")
        } catch (e: Throwable) {
            handle.abort()
            throw e
        }
        return handle
    }

    private fun checkProgram(program: DebugProgram) {
        val path = program.path ?: return
        if (path.isBlank()) throw DebugException(DebugError.INVALID_ARGUMENTS, "${DebugError.INVALID_ARGUMENTS.code}: path")
    }

    private fun startProgram(program: DebugProgram, workingDirectory: String?, request: DebugStartRequest) {
        try {
            host.execute(program, workingDirectory, request)
        } catch (e: DebugException) {
            throw e
        } catch (e: Exception) {
            throw launchFailed(e)
        }
    }

    private fun launchFailed(e: Throwable) =
        DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: ${e.message ?: e.javaClass.simpleName}")

    /**
     * Holds the start of [execution], which carries [request] (P1.7): a target is registered for it now, and [start] runs
     * when the hold ends. [notStarted] removes the execution when it never starts.
     * zh-CN: 持有带 [request] 的 [execution] 的启动 (P1.7): 现在就为它登记目标, 持有结束时才运行 [start]. 执行最终没有启动时由 [notStarted] 移除它.
     */
    internal fun gate(execution: ScriptExecution, request: DebugStartRequest, start: BooleanSupplier, notStarted: Runnable): Boolean {
        if (request.kind == DebugStartRequest.Kind.CHILD) return gateChild(execution, request, start, notStarted)
        val target = DebugTarget(
            core = this,
            executionId = execution.id,
            sourceName = execution.source.fullPath,
            program = request.program,
        )
        val pending = pend(target, request)
        val held = heldStart(pending, start, notStarted)
        when (request.kind) {
            DebugStartRequest.Kind.LAUNCH -> {
                target.hold(DebugHoldReason.LAUNCH, held)
                request.session = target.attach(request.frontend ?: throw IllegalArgumentException("frontend"), request.options)
            }
            DebugStartRequest.Kind.WAIT -> {
                target.hold(DebugHoldReason.WAIT_FOR_DEBUGGER, held)
                target.holdListener = request.waitHandle
            }
            DebugStartRequest.Kind.CHILD -> Unit
        }
        register(target)
        request.waitHandle?.onHeld(target)
        return true
    }

    private fun pend(target: DebugTarget, request: DebugStartRequest): PendingStart {
        val pending = PendingStart(target, request)
        synchronized(leaseLock) { retainListenerLocked() }
        pendingStarts[target.executionId] = pending
        return pending
    }

    private fun heldStart(pending: PendingStart, start: BooleanSupplier, notStarted: Runnable) = DebugHeldStart(
        run = {
            val error = try {
                if (start.asBoolean) null else IllegalStateException("not started")
            } catch (e: Throwable) {
                e
            }
            if (error != null) dropPending(pending, notStarted, error)
            error
        },
        cancel = { dropPending(pending, notStarted, ScriptInterruptedException()) },
    )

    /**
     * A child script started by the debugged execution of [DebugStartRequest.parent] (P1.7, D19, notes 9.5): its target
     * names the parent. Without a session of the parent that debugs child scripts it starts at once as a target of its own;
     * else it joins that session before its first line, or with childSessions is held for a session of its own until
     * [childHoldTimeoutMs] ends, then joins. A child that is not on Rhino, or whose parent ended, starts as usual.
     * zh-CN: 由 [DebugStartRequest.parent] 的被调试执行启动的子脚本 (P1.7, D19, 笔记 9.5): 其目标记下父执行. 父执行没有调试子脚本的会话时立即作为独立目标开始;
     * 否则在第一行之前并入该会话, 或在 childSessions 时为独立会话而持有, [childHoldTimeoutMs] 到期后并入. 不在 Rhino 上运行或父执行已结束的子脚本照常开始.
     */
    private fun gateChild(execution: ScriptExecution, request: DebugStartRequest, start: BooleanSupplier, notStarted: Runnable): Boolean {
        request.externalParent?.let { return gateExternalChild(execution, request, it, start, notStarted) }
        val parent = request.parent
        if (parent == null || parent.isClosed || ScriptEngineServiceHost.engineKey(execution.source.engineName) != DebugTarget.ENGINE_RHINO) {
            return start.asBoolean
        }
        val target = DebugTarget(
            core = this,
            executionId = execution.id,
            sourceName = execution.source.fullPath,
            parentExecutionId = parent.executionId,
        )
        val pending = pend(target, request)
        val session = parent.session?.takeIf { it.debugChildScripts }
        if (session != null && session.childSessions) {
            target.hold(DebugHoldReason.CHILD, heldStart(pending, start, notStarted))
            session.addHeldChild(target)
            register(target)
            parent.postChild(DebugChildEvent.TargetStarted(parent.executionId, target.info()))
            scheduleChildHold(target, session)
            return true
        }
        if (session != null) join(target, session)
        register(target)
        return startNow(pending, start)
    }

    private fun startNow(pending: PendingStart, start: BooleanSupplier): Boolean {
        val started = try {
            start.asBoolean
        } catch (e: Throwable) {
            dropPending(pending, {}, e)
            throw e
        }
        if (!started) dropPending(pending, {}, null)
        return started
    }

    /**
     * A child script started by a script outside the core, a Node.js debug launch ([DebugExternalParent], 3-Probe Q99 B): as
     * [gateChild], with the options and frontend of [parent] in place of a parent session. The frontend gets the breakpoints
     * to the joined child itself (it adopts the child before the child runs a line).
     * zh-CN: 由核心之外的脚本 (Node.js 调试启动, [DebugExternalParent], 3-Probe Q99 B) 启动的子脚本: 与 [gateChild] 相同, 以 [parent]
     * 的选项与前端代替父会话. 并入的子脚本由前端自己下发断点 (前端在子脚本运行任何一行之前接管它).
     */
    private fun gateExternalChild(
        execution: ScriptExecution,
        request: DebugStartRequest,
        parent: DebugExternalParent,
        start: BooleanSupplier,
        notStarted: Runnable,
    ): Boolean {
        if (!parent.isActive || ScriptEngineServiceHost.engineKey(execution.source.engineName) != DebugTarget.ENGINE_RHINO) {
            return start.asBoolean
        }
        val target = DebugTarget(
            core = this,
            executionId = execution.id,
            sourceName = execution.source.fullPath,
            parentTargetId = parent.targetId,
        )
        val pending = pend(target, request)
        val options = parent.options
        if (options.debugChildScripts && options.childSessions) {
            target.hold(DebugHoldReason.CHILD, heldStart(pending, start, notStarted))
            parent.addHeldChild(target)
            register(target)
            parent.post(DebugChildEvent.TargetStarted(DebugExternalParent.NO_EXECUTION, target.info(), parent.targetId))
            childTimer.schedule({ expireExternalHold(target, parent) }, childHoldTimeoutMs, TimeUnit.MILLISECONDS)
            return true
        }
        if (options.debugChildScripts) joinExternal(target, parent)
        register(target)
        return startNow(pending, start)
    }

    // Attaches [child] with the frontend and options of [parent], telling the frontend first (Q99 B).
    // zh-CN: 用 [parent] 的前端与选项附加 [child], 并先通知该前端 (Q99 B).
    private fun joinExternal(child: DebugTarget, parent: DebugExternalParent): DebugSession? {
        if (!parent.isActive) return null
        val session = try {
            child.attach(parent.frontend, parent.options)
        } catch (e: DebugException) {
            return null
        }
        if (session.frontend !== parent.frontend) return null
        child.threadNamePrefix = child.sourceName.substringAfterLast('/') + " / "
        parent.post(DebugChildEvent.Attached(DebugExternalParent.NO_EXECUTION, session, parent.targetId))
        return session
    }

    // As expireChildHold, for a child of an external parent. zh-CN: 与 expireChildHold 相同, 用于外部父方的子目标.
    private fun expireExternalHold(child: DebugTarget, parent: DebugExternalParent) {
        if (child.holdReason != DebugHoldReason.CHILD) return
        parent.removeHeldChild(child)
        if (child.session == null && parent.options.debugChildScripts) joinExternal(child, parent)
        runCatching { child.releaseHold() }.onFailure { it.printStackTrace() }
    }

    // Attaches [child] with the frontend of [parent] and the state of that session, telling the frontend first (P1.7, D19).
    // zh-CN: 用 [parent] 的前端与该会话的状态附加 [child], 并先通知该前端 (P1.7, D19).
    private fun join(child: DebugTarget, parent: DebugSession): DebugSession? {
        if (!parent.isActive) return null
        val session = try {
            child.attach(
                parent.frontend,
                DebugAttachOptions(
                    stopAllThreads = parent.stopAllThreads,
                    justMyCode = parent.justMyCode,
                    uiThreadPauseTimeoutMs = parent.uiThreadPauseTimeoutMs,
                    debugChildScripts = parent.debugChildScripts,
                    childSessions = parent.childSessions,
                    keepUiThreadRunning = parent.keepUiThreadRunning,
                ),
            )
        } catch (e: DebugException) {
            return null
        }
        if (session.frontend !== parent.frontend) return null
        session.parent = parent
        child.threadNamePrefix = child.sourceName.substringAfterLast('/') + " / "
        runCatching {
            parent.target.breakpointRequests().forEach { (name, requests) -> session.setBreakpoints(name, requests) }
            session.setExceptionBreakpoints(parent.exceptionFilters)
        }.onFailure { it.printStackTrace() }
        // The child takes the configuration of its parent (P2.5). zh-CN: 子脚本沿用父会话的配置 (P2.5).
        session.isConfigured = parent.isConfigured
        parent.addChild(session)
        parent.target.postChild(DebugChildEvent.Attached(parent.target.executionId, session))
        return session
    }

    private fun scheduleChildHold(child: DebugTarget, parent: DebugSession) {
        childTimer.schedule({ expireChildHold(child, parent) }, childHoldTimeoutMs, TimeUnit.MILLISECONDS)
    }

    // The hold of a child ends after childHoldTimeoutMs: one that no session attached joins the parent session first.
    // zh-CN: 子目标的持有在 childHoldTimeoutMs 后结束: 没有会话附加的先并入父会话.
    private fun expireChildHold(child: DebugTarget, parent: DebugSession) {
        if (child.holdReason != DebugHoldReason.CHILD) return
        parent.removeHeldChild(child)
        if (child.session == null && parent.debugChildScripts) join(child, parent)
        runCatching { child.releaseHold() }.onFailure { it.printStackTrace() }
    }

    // The session of the parent of [child] ended: a child no session attached starts now (P1.7, D19).
    // zh-CN: [child] 的父会话已结束: 没有会话附加的子目标此时开始运行 (P1.7, D19).
    internal fun releaseChild(child: DebugTarget) {
        if (child.holdReason != DebugHoldReason.CHILD || child.session != null) return
        runCatching { child.releaseHold() }.onFailure { it.printStackTrace() }
    }

    // A start that will not reach onStart: the execution goes, and its target exits with [error].
    // zh-CN: 不会到达 onStart 的启动: 移除执行, 其目标以 [error] 退出.
    private fun dropPending(pending: PendingStart, notStarted: Runnable, error: Throwable?) {
        if (!pendingStarts.remove(pending.target.executionId, pending)) return
        synchronized(leaseLock) { releaseListenerLocked() }
        runCatching { notStarted.run() }.onFailure { it.printStackTrace() }
        pending.target.exitError = error
        unregister(pending.target)
    }

    /**
     * Stops the execution of [target] (DAP `terminate`, P1.7): one that started but did not reach onStart yet ends there.
     * zh-CN: 停止 [target] 的执行 (DAP `terminate`, P1.7): 已启动但尚未到达 onStart 的执行在那里结束.
     */
    internal fun stopExecution(target: DebugTarget) {
        val pending = pendingStarts[target.executionId]
        if (pending != null && pending.target === target) {
            pending.cancelled = true
            if (pendingStarts[target.executionId] === pending) return
        }
        host.stop(target.executionId)
    }

    internal fun register(target: DebugTarget) {
        targets.put(target.executionId, target)?.takeIf { it !== target }?.let { unregister(it) }
        listeners.forEach { it.onTargetRegistered(target) }
        targetsLock.withLock { targetsChanged.signalAll() }
    }

    internal fun unregister(target: DebugTarget) {
        val removed = targets.remove(target.executionId, target)
        target.close()
        if (removed) listeners.forEach { it.onTargetUnregistered(target) }
    }

    // The last lease closes the targets: their Contexts drop the debugger at the next binding and build no frames meanwhile.
    // zh-CN: 最后一个租约关闭时结束全部目标: 其 Context 在下次绑定时卸下调试器, 期间不再构造帧.
    private fun releaseLease() {
        synchronized(leaseLock) {
            releaseListenerLocked()
            if (--leases > 0) return
            isEnabled = false
        }
        targets.values.concurrentSnapshot().forEach { unregister(it) }
    }

    private fun retainListenerLocked() {
        if (listenerRefs++ == 0) host.addExecutionListener(executionListener)
    }

    private fun releaseListenerLocked() {
        if (--listenerRefs == 0) host.removeExecutionListener(executionListener)
    }

    private fun roles(engineThread: Thread): (Thread) -> DebugThreadRole {
        val mainThread = runCatching { Looper.getMainLooper()?.thread }.getOrNull()
        return { thread ->
            when {
                thread === mainThread -> DebugThreadRole.UI
                thread === engineThread -> DebugThreadRole.MAIN
                thread is TimerThread -> DebugThreadRole.WORKER
                else -> DebugThreadRole.OTHER
            }
        }
    }

    private inner class ExecutionListener : ScriptExecutionListener {

        // Runs on the thread of the engine (the main thread for a UI script) before the main script.
        // zh-CN: 在引擎线程 (UI 脚本为主线程) 上于主脚本之前运行.
        override fun onStart(execution: ScriptExecution) {
            val pending = pendingStarts.remove(execution.id)
            if (pending != null) {
                try {
                    startPending(execution, pending)
                } finally {
                    synchronized(leaseLock) { releaseListenerLocked() }
                }
                return
            }
            if (!isEnabled) return
            val engine = debuggableEngineOf(execution) ?: return
            if (engine.debugTarget != null || engine.isDestroyed) return
            val target = DebugTarget(
                core = this@DebugCore,
                executionId = execution.id,
                sourceName = execution.source.fullPath,
                roleOf = roles(Thread.currentThread()),
            )
            register(target)
            engine.debugTarget = target
            val cx = Context.getCurrentContext()
            if (cx != null && cx === engine.context) target.install(cx)
        }

        // A target registered at the start (P1.7) gets its engine here; one terminated meanwhile ends before the first line.
        // zh-CN: 启动时登记的目标 (P1.7) 在此得到引擎; 期间被终止的执行在第一行之前结束.
        private fun startPending(execution: ScriptExecution, pending: PendingStart) {
            val target = pending.target
            if (pending.cancelled) {
                target.exitError = ScriptInterruptedException()
                unregister(target)
                throw ScriptInterruptedException()
            }
            val engine = debuggableEngineOf(execution)
            if (target.isClosed || engine == null || engine.isDestroyed || engine.debugTarget != null) {
                unregister(target)
                return
            }
            val thread = Thread.currentThread()
            target.bind(roles(thread), if (pending.request.stopOnEntry) thread else null)
            engine.debugTarget = target
            val cx = Context.getCurrentContext()
            if (cx != null && cx === engine.context) target.install(cx)
        }

        override fun onSuccess(execution: ScriptExecution, result: Any?) = Unit

        override fun onException(execution: ScriptExecution, e: Throwable) {
            // A held start that fails before onStart (a TypeScript entry that does not compile, no TypeScript Engine plugin,
            // an engine that cannot be made) never gets there: its start goes and its target exits with the error (T177).
            // zh-CN: 在 onStart 之前失败的被持有启动 (未能编译的 TypeScript 入口, 未安装 TypeScript Engine 插件, 无法创建引擎) 不会到达那里:
            // 移除其启动, 目标以该错误退出 (T177).
            val pending = pendingStarts[execution.id]
            if (pending != null) {
                if (pendingStarts.remove(execution.id, pending)) {
                    synchronized(leaseLock) { releaseListenerLocked() }
                    pending.target.exitError = e
                    unregister(pending.target)
                }
                return
            }
            debuggableEngineOf(execution)?.debugTarget?.exitError = e
        }

    }

    private class PendingStart(val target: DebugTarget, val request: DebugStartRequest) {
        @Volatile
        var cancelled = false
    }

    companion object {

        /** The default time "debug run" waits for a frontend (P1.7). zh-CN: "调试运行" 等待前端的默认时长 (P1.7). */
        const val DEFAULT_WAIT_FOR_DEBUGGER_TIMEOUT_MS = 60_000L

        /** The longest wait for a target or a frontend (P1.7, the contract). zh-CN: 等待目标或前端的最长时长 (P1.7, 与契约一致). */
        const val MAX_TARGET_WAIT_MS = 600_000L

        /** The default time the UI thread may stay stopped (P1.8, the contract). zh-CN: 主线程可停留的默认时长 (P1.8, 与契约一致). */
        const val DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS = 60_000L

        private val uiThreadPauses = AtomicInteger()

        /**
         * Whether the debugger holds the UI thread stopped now (P1.8): the main thread watchdog judges nothing meanwhile. With
         * debugging off it reads one field.
         * zh-CN: 调试器当前是否让界面线程停着 (P1.8): 其间主线程看门狗不作判定. 调试关闭时只读一个字段.
         */
        @JvmStatic
        val isUiThreadPaused: Boolean
            get() = uiThreadPauses.get() > 0

        internal fun enterUiThreadPause() {
            uiThreadPauses.incrementAndGet()
        }

        internal fun leaveUiThreadPause() {
            uiThreadPauses.decrementAndGet()
        }

        /**
         * How long a child script waits for a session of its own (childSessions) before it joins the session of its parent
         * (P1.7, D19). zh-CN: 子脚本等待独立会话 (childSessions) 的时长, 之后并入父会话 (P1.7, D19).
         */
        const val CHILD_HOLD_TIMEOUT_MS = 30_000L

        /**
         * Whether an engine of [type] runs its script on Rhino, where the core debugs it: the Node.js plugin engine, a subclass
         * of the Rhino engine that runs only its prelude there, is left out, since its scripts are debugged over the Node
         * inspector (3-Probe P2.6, Q79).
         * zh-CN: [type] 引擎是否在 Rhino 上运行脚本 (核心在此调试它): Node.js 插件引擎是 Rhino 引擎的子类, 只在 Rhino 上运行序幕, 其脚本经 Node
         * Inspector 调试, 因此排除 (3-Probe P2.6, Q79).
         */
        @JvmStatic
        internal fun isDebuggableEngine(type: Class<*>): Boolean =
            RhinoJavaScriptEngine::class.java.isAssignableFrom(type) && !NodePluginJavaScriptEngine::class.java.isAssignableFrom(type)

        private fun debuggableEngineOf(execution: ScriptExecution): RhinoJavaScriptEngine? =
            (execution.engine as? RhinoJavaScriptEngine)?.takeIf { isDebuggableEngine(it.javaClass) }

        /**
         * Marks [config] as the config of a child script started by [engine] (`engines.execScript` / `execScriptFile`, P1.7,
         * D19) when that engine is debugged; with debugging off it reads one field. Returns [config].
         * zh-CN: [engine] 被调试时, 把 [config] 标记为由它启动的子脚本的配置 (`engines.execScript` / `execScriptFile`, P1.7, D19); 调试关闭时只读一个字段.
         * 返回 [config].
         */
        @JvmStatic
        fun markChild(engine: Any?, config: ExecutionConfig): ExecutionConfig {
            val parent = (engine as? RhinoJavaScriptEngine)?.debugTarget ?: return config
            val core = parent.core
            if (core == null || parent.isClosed || config.debugRequest != null) return config
            config.debugRequest = DebugStartRequest(core, DebugStartRequest.Kind.CHILD, parent = parent)
            return config
        }

        /**
         * Marks [config] as the config of a child script started by the execution whose runtime execution id is [parentKey]
         * when a Node.js debug launch bound a [DebugExternalParent] to it (3-Probe Q99 B); otherwise one map lookup and
         * [config] stays as it is. Returns [config].
         * zh-CN: Node.js 调试启动为运行时执行 id 为 [parentKey] 的执行绑定了 [DebugExternalParent] 时 (3-Probe Q99 B), 把 [config] 标记为
         * 该执行启动的子脚本的配置; 否则只查一次表, [config] 保持不变. 返回 [config].
         */
        @JvmStatic
        fun markExternalChild(parentKey: String?, config: ExecutionConfig): ExecutionConfig {
            val parent = DebugExternalParent.of(parentKey) ?: return config
            val core = parent.core
            if (core == null || config.debugRequest != null) return config
            config.debugRequest = DebugStartRequest(core, DebugStartRequest.Kind.CHILD, externalParent = parent)
            return config
        }

        /** The core of this process. zh-CN: 本进程的调试核心. */
        @JvmStatic
        val instance: DebugCore by lazy { DebugCore(ScriptEngineServiceHost) }

        /**
         * Starts [execution] (called by [ScriptEngineService] for every execution, P1.7): runs [start] at once unless the
         * config carries a debugging request; that one goes to its core, which may hold the start and call [notStarted] when
         * it never comes. Returns whether the execution counts as started.
         * zh-CN: 启动 [execution] (由 [ScriptEngineService] 对每个执行调用, P1.7): 配置不带调试请求时立即运行 [start]; 带请求时交给其调试核心,
         * 核心可能持有该启动, 并在最终没有启动时调用 [notStarted]. 返回执行是否算作已启动.
         */
        @JvmStatic
        fun startExecution(execution: ScriptExecution, start: BooleanSupplier, notStarted: Runnable): Boolean {
            val config: ExecutionConfig? = execution.config
            val request = config?.debugRequest ?: return start.asBoolean
            config.debugRequest = null
            return request.core.gate(execution, request, start, notStarted)
        }

        // The hooks below are called by the engine and the Context on every binding; with debugging off they read one field.
        // zh-CN: 以下钩子在每次绑定时由引擎与 Context 调用; 调试关闭时只读一个字段.

        /** [engine] was bound to [cx], a Context of the current thread. zh-CN: [engine] 绑定到当前线程的 Context [cx]. */
        internal fun onBindingInstalled(engine: RhinoJavaScriptEngine, cx: Context) {
            val target = engine.debugTarget
            if (target != null) target.install(cx) else clearDebugger(cx)
        }

        /** No engine is bound to [cx] any more. zh-CN: [cx] 已不绑定任何引擎. */
        internal fun onBindingCleared(cx: Context) = clearDebugger(cx)

        /** The top call that [engine] owned for a while ended on [thread], which runs no engine now (Q36). zh-CN: [engine] 临时持有的顶层调用在 [thread] 上结束, 该线程已不运行任何引擎 (Q36). */
        internal fun onThreadLeft(engine: RhinoJavaScriptEngine, thread: Thread) {
            engine.debugTarget?.threadLeft(thread)
        }

        /** [cx] is no longer entered on its thread. zh-CN: [cx] 已在其线程上退出. */
        internal fun onContextReleased(cx: Context) {
            val autoJs = cx as? AutoJsContext ?: return
            autoJs.rhinoJavaScriptEngine?.debugTarget?.threadLeft(autoJs.thread)
        }

        /**
         * The microtask checkpoint of [cx] found [reason] rejected with no handler (P1.4): the exception breakpoints of a
         * debugged execution may stop for it (fallback of T55). Only called for unhandled rejections.
         * zh-CN: [cx] 的微任务检查点发现 [reason] 被拒绝且无人处理 (P1.4): 被调试执行的异常断点可能为此停下 (T55 的兜底). 只在有未处理的拒绝时调用.
         */
        internal fun onUnhandledRejection(cx: Context, reason: Any?) {
            val debugger = cx.debugger as? ForwardingDebugger ?: return
            if (debugger.target.session == null) return
            val thread = cx.debuggerContextData as? DebugThread ?: return
            debugger.target.onUnhandledRejection(cx, thread, reason)
        }

        /** [engine] ended: its target ends (T32). zh-CN: [engine] 已结束: 其目标随之结束 (T32). */
        internal fun onEngineDestroyed(engine: RhinoJavaScriptEngine) {
            val target = engine.debugTarget ?: return
            engine.debugTarget = null
            target.core?.unregister(target) ?: target.close()
        }

        private fun clearDebugger(cx: Context) {
            val debugger: Debugger? = cx.debugger
            if (debugger is ForwardingDebugger) cx.setDebugger(null, null)
        }

    }

}

/** Where the core learns about executions and starts them (a fake one in JVM tests). zh-CN: 核心获知并启动执行之处 (JVM 测试中为替身). */
interface DebugHost {

    fun addExecutionListener(listener: ScriptExecutionListener)

    fun removeExecutionListener(listener: ScriptExecutionListener)

    /** [DebugCore.engineOf] (P1.7). zh-CN: [DebugCore.engineOf] (P1.7). */
    fun engineOf(program: DebugProgram): String = throw DebugException(DebugError.LAUNCH_FAILED)

    /**
     * Starts [program] with [request] in its config, after checking that it runs on Rhino ([DebugError.ENGINE_UNAVAILABLE]);
     * returns the id of the execution (P1.7).
     * zh-CN: 检查 [program] 运行在 Rhino 上 ([DebugError.ENGINE_UNAVAILABLE]) 之后, 以配置中带 [request] 的方式启动它; 返回执行 id (P1.7).
     */
    fun execute(program: DebugProgram, workingDirectory: String?, request: DebugStartRequest): Int = throw DebugException(DebugError.LAUNCH_FAILED)

    /** Stops the execution [executionId] like the stop button of the task list (P1.7). zh-CN: 如同任务列表的停止按钮那样停止执行 [executionId] (P1.7). */
    fun stop(executionId: Int) = Unit

}

/**
 * A text source whose full name is exactly its given name; the engine is still chosen from that name as for
 * [StringScriptSource]. zh-CN: 完整源名恰为所给名字的文本源; 引擎仍按该名字选择, 与 [StringScriptSource] 相同.
 */
private class NamedTextSource(name: String, script: String) : StringScriptSource(name, script) {
    override fun toString(): String = prefix.orEmpty() + name
}

internal object ScriptEngineServiceHost : DebugHost {

    /** The name of the source of a text program without one. zh-CN: 未命名文本程序的源名. */
    private const val TEXT_PROGRAM_NAME = "launch"

    override fun addExecutionListener(listener: ScriptExecutionListener) {
        ScriptEngineService.getInstance().registerGlobalScriptExecutionListener(listener)
    }

    override fun removeExecutionListener(listener: ScriptExecutionListener) {
        ScriptEngineService.getInstance().unregisterGlobalScriptExecutionListener(listener)
    }

    override fun engineOf(program: DebugProgram): String = when (program) {
        is DebugProgram.Project -> engineKey(ProjectLauncher(projectDir(program.path)).mainScriptEngineName)
        else -> engineKey(launchOf(program, null).source.engineName)
    }

    override fun execute(program: DebugProgram, workingDirectory: String?, request: DebugStartRequest): Int {
        val service = ScriptEngineService.getInstance() ?: throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: no script service")
        if (program is DebugProgram.Project) {
            val launcher = ProjectLauncher(projectDir(program.path))
            return launcher.launch(service) { source, config ->
                checkEngine(source)
                config.debugRequest = request
            }.id
        }
        val launch = launchOf(program, workingDirectory)
        checkEngine(launch.source)
        val config = launch.createExecutionConfig()
        config.debugRequest = request
        return service.execute(launch.source, config).id
    }

    override fun stop(executionId: Int) {
        ScriptEngineService.getInstance()?.getScriptExecution(executionId)?.engine?.forceStop()
    }

    /**
     * The source of a text program: a named one keeps the name the client gave as its full source name
     * (no ".js" appended), so breakpoints set for that name bind (roadmap T129); an unnamed one stays "launch.js".
     * zh-CN: 文本程序的源: 有名字时完整源名就是客户端给的名字 (不再追加 ".js"), 按该名字设的断点才能绑定 (路线图 T129); 无名字时仍是 "launch.js".
     *
     * A name that ends with `.ts` / `.tsx` (not a declaration file) makes a TypeScript text: the execution compiles it through
     * the TypeScript Engine plugin like a `.ts` file and registers its source map under that name, so breakpoints bind on
     * the `.ts` lines; compiler errors and a missing plugin end the execution as they do for a `.ts` file (Q139 A, T177).
     * Such a name has to be one plain file name (no separator), else the launch fails with launch_failed.
     * zh-CN: 名字以 `.ts` / `.tsx` 结尾 (非声明文件) 时是 TypeScript 文本: 执行像 `.ts` 文件一样经 TypeScript Engine 插件编译, 并以该名字登记源映射,
     * 断点按 `.ts` 的行绑定; 编译错误与未安装插件时, 执行以与 `.ts` 文件相同的方式结束 (Q139 A, T177). 这种名字必须是单个普通文件名 (无分隔符),
     * 否则启动以 launch_failed 失败.
     */
    internal fun textSource(program: DebugProgram.Text): ScriptSource {
        val name = program.name?.takeIf { it.isNotBlank() } ?: return StringScriptSource(TEXT_PROGRAM_NAME, program.content)
        if (JavaScriptSource.isRhinoTypeScriptFileName(name)) {
            return try {
                TypeScriptStringSource(name, program.content)
            } catch (e: IllegalArgumentException) {
                throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: ${e.message}: $name")
            }
        }
        return NamedTextSource(name, program.content)
    }

    private fun launchOf(program: DebugProgram, workingDirectory: String?): ScriptLaunchSourceFactory.Launch = when (program) {
        is DebugProgram.Text -> ScriptLaunchSourceFactory.createSourceLaunch(textSource(program), workingDirectory)
        is DebugProgram.File -> {
            val file = File(program.path)
            if (!file.isFile || !file.canRead()) {
                throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: no such file: ${program.path}")
            }
            val persisted = ScriptLaunchSourceFactory.capturePersistedLaunchContext(file.path)
            ScriptLaunchSourceFactory.createPersistedPathLaunch(
                path = file.path,
                sourceKind = persisted.sourceKind,
                projectRoot = persisted.projectRoot,
                workingDirectory = workingDirectory,
            )
        }
        is DebugProgram.Project -> throw IllegalArgumentException("project")
    }

    // A project directory, or the one of its project.json. zh-CN: 项目目录, 或其 project.json 所在目录.
    private fun projectDir(path: String): String {
        val file = File(path)
        val dir = if (file.isFile && file.name == PROJECT_CONFIG_NAME) file.parentFile else file
        if (dir == null || !dir.isDirectory || !File(dir, PROJECT_CONFIG_NAME).isFile) {
            throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: no project: $path")
        }
        return dir.path
    }

    private fun checkEngine(source: ScriptSource) {
        val engine = engineKey(source.engineName)
        if (engine != DebugTarget.ENGINE_RHINO) {
            throw DebugException(DebugError.ENGINE_UNAVAILABLE, "${DebugError.ENGINE_UNAVAILABLE.code}: $engine")
        }
    }

    private const val PROJECT_CONFIG_NAME = "project.json"

    /** The contract name of an engine of the host. zh-CN: 宿主引擎在契约中的名称. */
    internal fun engineKey(engineName: String?): String = when (engineName) {
        JavaScriptSource.ENGINE -> DebugTarget.ENGINE_RHINO
        JavaScriptSource.ENGINE_NODEJS -> ENGINE_NODE
        null, "" -> ENGINE_UNKNOWN
        else -> engineName
    }

    private const val ENGINE_NODE = "node"
    private const val ENGINE_UNKNOWN = "unknown"

}
