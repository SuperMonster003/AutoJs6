package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.BreakpointInfo
import org.autojs.autojs.core.debug.BreakpointProblem
import org.autojs.autojs.core.debug.BreakpointRequest
import org.autojs.autojs.core.debug.DataAccessType
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointProblem
import org.autojs.autojs.core.debug.DataBreakpointRequest
import org.autojs.autojs.core.debug.DataBreakpointTarget
import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugChildEvent
import org.autojs.autojs.core.debug.DebugCompletionItem
import org.autojs.autojs.core.debug.DebugError
import org.autojs.autojs.core.debug.DebugEvaluation
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugEventListener
import org.autojs.autojs.core.debug.DebugException
import org.autojs.autojs.core.debug.DebugExceptionDetails
import org.autojs.autojs.core.debug.DebugExternalParent
import org.autojs.autojs.core.debug.DebugFrameInfo
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugHoldReason
import org.autojs.autojs.core.debug.DebugScopeInfo
import org.autojs.autojs.core.debug.DebugScopeKind
import org.autojs.autojs.core.debug.DebugSourceContent
import org.autojs.autojs.core.debug.DebugSourceInfo
import org.autojs.autojs.core.debug.DebugSourceKind
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugStackPage
import org.autojs.autojs.core.debug.DebugTarget
import org.autojs.autojs.core.debug.DebugTargetInfo
import org.autojs.autojs.core.debug.DebugTargetState
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugThreadRole
import org.autojs.autojs.core.debug.DebugThreadState
import org.autojs.autojs.core.debug.DebugVariable
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.core.debug.ExceptionFilter
import org.autojs.autojs.core.debug.ExceptionStopKind
import org.autojs.autojs.core.debug.StepKind
import org.autojs.autojs.core.debug.VariablesFilter
import org.autojs.autojs.core.plugin.debug.CoreDebugBrokerBackend.Companion.toCore
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** A fake debug core for broker tests (3-Probe P2.2). zh-CN: broker 测试用的假调试核心 (3-Probe P2.2). */
class FakeDebugBrokerBackend : DebugBrokerBackend {

    var listener: DebugBrokerBackend.Listener? = null
    var leaseClosed = false
    val all = LinkedHashMap<Int, FakeTarget>()
    val terminated = ArrayList<Int>()
    override var supportsLaunch = false
    override var supportsChildSessions = false
    override var supportsUiThreadPause = false
    override var supportsNodeChildTargets = false
    override var supportsDataBreakpoints = false
    var launched: FakeTarget? = null

    /** Parents the broker made for Node.js launches (Q99 B), oldest first. zh-CN: broker 为 Node.js 启动创建的父方 (Q99 B), 按先后. */
    val externalParents = CopyOnWriteArrayList<DebugExternalParent>()
    private val externalOptions = HashMap<String, DebugBrokerAttachOptions>()

    override fun enable(listener: DebugBrokerBackend.Listener): AutoCloseable {
        this.listener = listener
        return AutoCloseable { leaseClosed = true }
    }

    override fun targets(): List<DebugBrokerBackend.Target> = all.values.filter { !it.isClosed }

    override fun target(executionId: Int): DebugBrokerBackend.Target? = all[executionId]

    override fun launch(program: DebugBrokerProgram, frontend: DebugFrontend, options: DebugBrokerAttachOptions, stopOnEntry: Boolean): DebugBrokerBackend.Control {
        val name = (program as? DebugBrokerProgram.File)?.path ?: "/sdcard/Scripts/launched.js"
        val target = start(100 + all.size, name).also {
            it.state = DebugAdapterContract.TARGET_STATE_HELD
            it.holdReason = DebugAdapterContract.HOLD_REASON_LAUNCH
        }
        launched = target
        return target.attach(frontend, options)
    }

    override fun terminate(executionId: Int): Boolean {
        val target = all[executionId] ?: return false
        if (target.isClosed) return false
        terminated += executionId
        return true
    }

    override fun childControl(child: DebugSession): DebugBrokerBackend.Control = all.getValue(child.target.executionId).control!!

    override fun externalParent(targetId: String, frontend: DebugFrontend, options: DebugBrokerAttachOptions, isOpen: () -> Boolean): DebugExternalParent =
        DebugExternalParent(null, targetId, frontend, options.toCore(), isOpen).also {
            externalOptions[targetId] = options
            externalParents += it
        }

    fun start(executionId: Int, sourceName: String, startTime: Long = executionId.toLong()): FakeTarget {
        val target = FakeTarget(executionId, sourceName, startTime)
        all[executionId] = target
        listener?.onTargetRegistered(target)
        return target
    }

    /**
     * Like the core when a child script joins the session of [parent] (notes 9.5): attaches it with the frontend of that
     * session, tells the frontend, then registers it.
     * zh-CN: 模拟子脚本并入 [parent] 的会话时的核心 (笔记 9.5): 用该会话的前端附加, 通知前端, 然后登记.
     */
    fun join(parent: FakeTarget, executionId: Int, sourceName: String): FakeTarget {
        val parentControl = parent.control!!
        val child = FakeTarget(executionId, sourceName, executionId.toLong(), parent.executionId)
        all[executionId] = child
        child.attach(parentControl.frontend, parentControl.options)
        // A real session of the core carries the child only as the key of childControl.
        // zh-CN: 核心的真实会话只作为 childControl 的键携带子目标.
        val session = DebugTarget(null, executionId, sourceName, parentExecutionId = parent.executionId).attach(parentControl.frontend, DebugAttachOptions())
        parentControl.frontend.onChildEvent(DebugChildEvent.Attached(parent.executionId, session))
        listener?.onTargetRegistered(child)
        return child
    }

    /** Like the core with childSessions: the child is held and announced to the session of [parent]. zh-CN: 模拟 childSessions 时的核心: 子目标被持有并告知 [parent] 的会话. */
    fun holdChild(parent: FakeTarget, executionId: Int, sourceName: String): FakeTarget {
        val child = FakeTarget(executionId, sourceName, executionId.toLong(), parent.executionId).also {
            it.state = DebugAdapterContract.TARGET_STATE_HELD
            it.holdReason = DebugAdapterContract.HOLD_REASON_CHILD
        }
        all[executionId] = child
        listener?.onTargetRegistered(child)
        val info = DebugTargetInfo(executionId, sourceName, DebugTarget.ENGINE_RHINO, DebugTargetState.HELD, DebugHoldReason.CHILD, parent.executionId, null, executionId.toLong(), null)
        parent.control!!.frontend.onChildEvent(DebugChildEvent.TargetStarted(parent.executionId, info))
        return child
    }

    /**
     * Like the core when a Rhino script started by the Node.js launch of [parent] joins its session (Q99 B): attaches it
     * with the options of that launch, tells the frontend, then registers it.
     * zh-CN: 模拟 [parent] 这次 Node.js 启动所启动的 Rhino 脚本并入其会话时的核心 (Q99 B): 用该次启动的选项附加, 通知前端, 然后登记.
     */
    fun joinNode(parent: DebugExternalParent, executionId: Int, sourceName: String): FakeTarget {
        val child = FakeTarget(executionId, sourceName, executionId.toLong(), parentTargetId = parent.targetId)
        all[executionId] = child
        child.attach(parent.frontend, externalOptions.getValue(parent.targetId))
        val session = DebugTarget(null, executionId, sourceName, parentTargetId = parent.targetId).attach(parent.frontend, DebugAttachOptions())
        parent.frontend.onChildEvent(DebugChildEvent.Attached(DebugExternalParent.NO_EXECUTION, session, parent.targetId))
        listener?.onTargetRegistered(child)
        return child
    }

    /** As [holdChild], for a script started by the Node.js launch of [parent] (Q99 B). zh-CN: 与 [holdChild] 相同, 用于 [parent] 这次 Node.js 启动所启动的脚本 (Q99 B). */
    fun holdNodeChild(parent: DebugExternalParent, executionId: Int, sourceName: String): FakeTarget {
        val child = FakeTarget(executionId, sourceName, executionId.toLong(), parentTargetId = parent.targetId).also {
            it.state = DebugAdapterContract.TARGET_STATE_HELD
            it.holdReason = DebugAdapterContract.HOLD_REASON_CHILD
        }
        all[executionId] = child
        listener?.onTargetRegistered(child)
        val info = DebugTargetInfo(executionId, sourceName, DebugTarget.ENGINE_RHINO, DebugTargetState.HELD, DebugHoldReason.CHILD, null, null, executionId.toLong(), null, parent.targetId)
        parent.frontend.onChildEvent(DebugChildEvent.TargetStarted(DebugExternalParent.NO_EXECUTION, info, parent.targetId))
        return child
    }

    fun exit(target: FakeTarget, error: Throwable? = null) {
        target.isClosed = true
        target.emit(DebugEvent.TargetExited(target.executionId, error))
        listener?.onTargetUnregistered(target)
    }

}

class FakeTarget(
    override val executionId: Int,
    override val sourceName: String,
    override val startTime: Long,
    override val parentExecutionId: Int? = null,
    override val parentTargetId: String? = null,
) : DebugBrokerBackend.Target {

    @Volatile
    override var isClosed = false

    var state0: String? = null
    override var state: String
        get() = state0 ?: if (isClosed) DebugAdapterContract.TARGET_STATE_EXITED else DebugAdapterContract.TARGET_STATE_RUNNING
        set(value) {
            state0 = value
        }
    override var holdReason: String? = null
    var control: FakeControl? = null
    val listeners = CopyOnWriteArrayList<DebugEventListener>()
    val controls = ArrayList<FakeControl>()

    var threadList = listOf(
        DebugThreadInfo(1, "main", "ScriptThread-1", DebugThreadRole.MAIN, DebugThreadState.RUNNING, null, null, -1),
        DebugThreadInfo(2, "ui", "main", DebugThreadRole.UI, DebugThreadState.RUNNING, null, null, -1),
    )

    override val controller: DebugFrontend? get() = control?.takeIf { it.active }?.frontend

    override fun addListener(listener: DebugEventListener) {
        listeners += listener
    }

    override fun removeListener(listener: DebugEventListener) {
        listeners -= listener
    }

    override fun attach(frontend: DebugFrontend, options: DebugBrokerAttachOptions): DebugBrokerBackend.Control {
        if (isClosed) throw DebugException(DebugError.NO_SUCH_TARGET)
        control?.takeIf { it.active }?.let { throw DebugException(DebugError.ALREADY_CONTROLLED, "already_controlled: ${it.frontend.label}") }
        return FakeControl(this, frontend, options).also {
            control = it
            controls += it
            listeners += frontend
        }
    }

    override fun threads(): List<DebugThreadInfo> = threadList

    fun emit(event: DebugEvent) = listeners.forEach { it.onEvent(event) }

}

class FakeControl(val target: FakeTarget, val frontend: DebugFrontend, val options: DebugBrokerAttachOptions) : DebugBrokerBackend.Control {

    @Volatile
    var active = true
    var filters: Set<ExceptionFilter>? = null
    val breakpoints = LinkedHashMap<String, List<BreakpointRequest>>()
    var nextBreakpointId = 500
    val calls = CopyOnWriteArrayList<String>()
    var configured = 0

    /** Lines that hold code; a breakpoint elsewhere is pending. zh-CN: 有代码的行, 其他行的断点为 pending. */
    var codeLines: Set<Int> = (1..20).toSet()
    var evaluateHook: (() -> Unit)? = null
    var sourceList = listOf(
        DebugSourceInfo(7, target.sourceName, DebugSourceKind.FILE, false),
        DebugSourceInfo(8, "\$remote/snippet.js", DebugSourceKind.REMOTE, false, org.autojs.autojs.core.debug.DebugSourceOrigin.REMOTE),
    )

    override val executionId: Int get() = target.executionId
    override val stopAllThreads: Boolean get() = options.stopAllThreads
    override val isActive: Boolean get() = active

    private fun check() {
        if (!active) throw DebugException(DebugError.DETACHED)
    }

    override fun setExceptionFilters(filters: Set<ExceptionFilter>) {
        check()
        this.filters = filters
    }

    override fun exceptionInfo(threadId: Int): DebugExceptionDetails {
        check()
        if (threadId != 1) throw DebugException(DebugError.NO_EXCEPTION)
        return DebugExceptionDetails("TypeError", "x is undefined", "org.mozilla.javascript.EcmaError", "at main.js:3", true, ExceptionFilter.UNCAUGHT, ExceptionStopKind.THROWN)
    }

    override fun setBreakpoints(sourceName: String, breakpoints: List<BreakpointRequest>): List<BreakpointInfo> {
        check()
        this.breakpoints[sourceName] = breakpoints
        val loaded = sourceName == target.sourceName
        return breakpoints.map {
            val ok = loaded && it.line in codeLines
            BreakpointInfo(nextBreakpointId++, sourceName, it.line, it.line, ok, if (ok) null else if (loaded) BreakpointProblem.NO_CODE else BreakpointProblem.PENDING)
        }
    }

    override fun breakpointLocations(sourceName: String, line: Int, endLine: Int): List<Int>? = (line..endLine).filter { it in codeLines }

    override fun sources(): List<DebugSourceInfo> = sourceList.also { check() }

    override fun sourceContent(sourceReference: Int): DebugSourceContent {
        check()
        val source = sourceList.firstOrNull { it.reference == sourceReference } ?: throw DebugException(DebugError.NO_SUCH_SOURCE)
        return DebugSourceContent("// ${source.name}", "text/javascript")
    }

    override fun sourceContent(sourceName: String): DebugSourceContent {
        check()
        val source = sourceList.firstOrNull { it.name == sourceName } ?: throw DebugException(DebugError.NO_SUCH_SOURCE)
        return DebugSourceContent("// ${source.name}", "text/javascript")
    }

    override fun resume(threadId: Int?) {
        check()
        calls += "resume:$threadId"
    }

    override fun step(threadId: Int, kind: StepKind) {
        check()
        calls += "step:$threadId:$kind"
    }

    override fun pause(threadId: Int?) {
        check()
        calls += "pause:$threadId"
    }

    override fun threads(): List<DebugThreadInfo> = target.threadList.also { check() }

    override fun stackFrames(threadId: Int, startFrame: Int, levels: Int): DebugStackPage {
        check()
        calls += "frames:$threadId:$startFrame:$levels"
        val frames = listOf(
            DebugFrameInfo("inner", target.sourceName, 3, 11),
            DebugFrameInfo("<module>", "file:///android_asset/modules/__x__.js", 9, 12, internal = true),
        )
        return DebugStackPage(frames.drop(startFrame).take(levels), frames.size)
    }

    override fun scopes(frameId: Int): List<DebugScopeInfo> {
        check()
        if (frameId != 11 && frameId != 12) throw DebugException(DebugError.NO_SUCH_FRAME)
        return listOf(DebugScopeInfo("Local", DebugScopeKind.LOCALS, 21, 2, false), DebugScopeInfo("Global", DebugScopeKind.GLOBAL, 22, null, true))
    }

    override fun variables(variablesReference: Int, filter: VariablesFilter?, start: Int, count: Int): List<DebugVariable> {
        check()
        if (variablesReference != 21 && variablesReference != 22 && variablesReference != 31) throw DebugException(DebugError.NO_SUCH_REFERENCE)
        calls += "variables:$variablesReference:$filter:$start:$count"
        return listOf(
            DebugVariable("a", "1", "number", 0, null, null, "a", false, false),
            DebugVariable("o", "Object", "object", 31, 1, null, "o", false, false),
            DebugVariable("g", "[Getter]", null, 0, null, null, "o.g", false, true),
        )
    }

    override fun setVariable(variablesReference: Int, name: String, value: String): DebugVariable {
        check()
        return DebugVariable(name, value, "number", 0, null, null, name, false, false)
    }

    override fun evaluate(expression: String, frameId: Int?, context: EvaluateContext, timeoutMs: Long?): DebugEvaluation {
        check()
        evaluateHook?.invoke()
        calls += "evaluate:$frameId:${context.key}:$timeoutMs"
        if (expression == "boom") throw DebugException(DebugError.EVALUATION_FAILED, "ReferenceError: boom is not defined")
        return DebugEvaluation("42", "number", if (expression == "obj") 31 else 0, null, null, false)
    }

    override fun completions(text: String, column: Int, line: Int?, frameId: Int?): List<DebugCompletionItem> {
        check()
        return (1..300).map { DebugCompletionItem("item$it", "property", if (it == 1) 0 else -1, if (it == 1) 2 else -1) }
    }

    /** Every list [setDataBreakpoints] got, in order (3-Probe P10.2c). zh-CN: [setDataBreakpoints] 收到的每个列表, 按先后 (3-Probe P10.2c). */
    val dataRequests = CopyOnWriteArrayList<List<DataBreakpointRequest>>()

    /** `x` of the object entry `o` (reference 31) can be watched, its getter `g` cannot. zh-CN: 对象条目 `o` (引用 31) 的 `x` 可监视, 其 getter `g` 不可. */
    override fun dataBreakpointInfo(variablesReference: Int, name: String): DataBreakpointTarget {
        check()
        if (variablesReference != 31) throw DebugException(DebugError.NO_SUCH_REFERENCE)
        return when (name) {
            "x" -> DataBreakpointTarget("data-1", "o.x", listOf(DataAccessType.WRITE))
            "g" -> DataBreakpointTarget(null, "o.g", emptyList(), DataBreakpointProblem.ACCESSOR)
            else -> DataBreakpointTarget(null, "o.$name", emptyList(), DataBreakpointProblem.NOT_FOUND)
        }
    }

    override fun setDataBreakpoints(breakpoints: List<DataBreakpointRequest>): List<DataBreakpointInfo> {
        check()
        dataRequests += breakpoints
        return breakpoints.map {
            val problem = when {
                it.dataId != "data-1" -> DataBreakpointProblem.UNKNOWN_DATA_ID
                it.accessType != null && it.accessType != DataAccessType.WRITE -> DataBreakpointProblem.UNSUPPORTED_ACCESS_TYPE
                else -> null
            }
            DataBreakpointInfo(nextBreakpointId++, it.dataId, "o.x", problem == null, problem)
        }
    }

    override fun configurationDone() {
        check()
        configured++
    }

    override fun detach() {
        active = false
        target.listeners -= frontend
    }

}

/** Runs tasks on the calling thread. zh-CN: 在调用线程上运行任务. */
class DirectExecutorService : AbstractExecutorService() {

    @Volatile
    private var shutdown = false

    override fun execute(command: Runnable) {
        if (shutdown) throw java.util.concurrent.RejectedExecutionException("shut down")
        command.run()
    }

    override fun shutdown() {
        shutdown = true
    }

    override fun shutdownNow(): MutableList<Runnable> = mutableListOf<Runnable>().also { shutdown = true }

    override fun isShutdown(): Boolean = shutdown

    override fun isTerminated(): Boolean = shutdown

    override fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = true

}
