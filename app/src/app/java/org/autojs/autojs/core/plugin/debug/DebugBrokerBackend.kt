package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.BreakpointInfo
import org.autojs.autojs.core.debug.BreakpointRequest
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointRequest
import org.autojs.autojs.core.debug.DataBreakpointTarget
import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugCompletionItem
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugCoreListener
import org.autojs.autojs.core.debug.DebugEvaluation
import org.autojs.autojs.core.debug.DebugEventListener
import org.autojs.autojs.core.debug.DebugExceptionDetails
import org.autojs.autojs.core.debug.DebugExternalParent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugLaunchOptions
import org.autojs.autojs.core.debug.DebugProgram
import org.autojs.autojs.core.debug.DebugScopeInfo
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugSourceContent
import org.autojs.autojs.core.debug.DebugSourceInfo
import org.autojs.autojs.core.debug.DebugStackPage
import org.autojs.autojs.core.debug.DebugTarget
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugVariable
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.core.debug.ExceptionFilter
import org.autojs.autojs.core.debug.StepKind
import org.autojs.autojs.core.debug.VariablesFilter
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract

/**
 * What [DebugHostBroker] needs from the debug core (3-Probe P2.2). [CoreDebugBrokerBackend] wraps [DebugCore]; JVM tests use
 * a fake core. Methods throw [org.autojs.autojs.core.debug.DebugException] or [DebugBrokerException] on failure.
 * zh-CN: [DebugHostBroker] 对调试核心的需求 (3-Probe P2.2). [CoreDebugBrokerBackend] 包装 [DebugCore]; JVM 测试用假核心.
 * 失败时抛出 [org.autojs.autojs.core.debug.DebugException] 或 [DebugBrokerException].
 */
interface DebugBrokerBackend {

    /** Opens a lease of the core; while it is open [listener] hears targets come and go. zh-CN: 打开核心租约; 存续期间 [listener] 收到目标的登记与注销. */
    fun enable(listener: Listener): AutoCloseable

    /** Live Rhino targets (Node.js executions are not targets of the core). zh-CN: 存活的 Rhino 目标 (Node.js 执行不是核心的目标). */
    fun targets(): List<Target>

    fun target(executionId: Int): Target?

    /**
     * Whether Rhino `target.launch` and holding are available (debug-core-interfaces 9.3, roadmap P1.7).
     * zh-CN: Rhino `target.launch` 与持有是否可用 (debug-core-interfaces 9.3, 路线图 P1.7).
     */
    val supportsLaunch: Boolean

    /**
     * Starts [program] held with reason launch and attaches [frontend]; it runs at [Control.configurationDone].
     * zh-CN: 以持有原因 launch 启动 [program] 并附加 [frontend]; 在 [Control.configurationDone] 时开始执行.
     */
    fun launch(program: DebugBrokerProgram, frontend: DebugFrontend, options: DebugBrokerAttachOptions, stopOnEntry: Boolean): Control

    /** Stops the execution [executionId]; false when it is gone. zh-CN: 停止执行 [executionId]; 已不存在时返回 false. */
    fun terminate(executionId: Int): Boolean

    /**
     * Whether child scripts reach the frontend (debug-core-interfaces 9.5, roadmap P1.7): joined child sessions and child
     * targets held for a session of their own.
     * zh-CN: 子脚本是否会通知前端 (debug-core-interfaces 9.5, 路线图 P1.7): 并入的子会话, 以及为独立会话而持有的子目标.
     */
    val supportsChildSessions: Boolean

    /**
     * Whether a stopped UI thread goes on by itself after `uiThreadPauseTimeoutMs` (debug-core-interfaces 9.6, roadmap P1.8,
     * D9): Stopped then carries the time left and Continued the reason.
     * zh-CN: 停下的界面线程是否在 `uiThreadPauseTimeoutMs` 后自行继续 (debug-core-interfaces 9.6, 路线图 P1.8, D9): 此时 Stopped 带剩余时间, Continued 带原因.
     */
    val supportsUiThreadPause: Boolean

    /**
     * The control of a child session that joined a session of the broker ([org.autojs.autojs.core.debug.DebugChildEvent.Attached]).
     * zh-CN: 并入 broker 某会话的子会话的控制 ([org.autojs.autojs.core.debug.DebugChildEvent.Attached]).
     */
    fun childControl(child: DebugSession): Control

    /**
     * Whether the Rhino scripts a Node.js debug launch starts can be its child targets ([externalParent], 3-Probe Q99 B).
     * zh-CN: Node.js 调试启动所启动的 Rhino 脚本能否成为其子目标 ([externalParent], 3-Probe Q99 B).
     */
    val supportsNodeChildTargets: Boolean get() = false

    /**
     * A parent for the child scripts of the Node.js launch [targetId] that tells [frontend] about them while [isOpen]
     * (3-Probe Q99 B); null without [supportsNodeChildTargets].
     * zh-CN: Node.js 启动 [targetId] 的子脚本父方, 在 [isOpen] 期间把子脚本告诉 [frontend] (3-Probe Q99 B); 不支持 [supportsNodeChildTargets] 时为 null.
     */
    fun externalParent(targetId: String, frontend: DebugFrontend, options: DebugBrokerAttachOptions, isOpen: () -> Boolean): DebugExternalParent? = null

    /**
     * Whether controls serve data breakpoints ([Control.dataBreakpointInfo], [Control.setDataBreakpoints]); the broker then
     * announces feature `data_breakpoints` and serves its two methods (3-Probe P10.2c, T229).
     * zh-CN: 控制是否提供数据断点 ([Control.dataBreakpointInfo], [Control.setDataBreakpoints]); 是则 broker 宣告特性 `data_breakpoints` 并提供其两个方法
     * (3-Probe P10.2c, T229).
     */
    val supportsDataBreakpoints: Boolean get() = false

    interface Listener {
        fun onTargetRegistered(target: Target)
        fun onTargetUnregistered(target: Target)
    }

    interface Target {
        val executionId: Int

        /** Normalized source name of the main script. zh-CN: 主脚本的规范化源名. */
        val sourceName: String
        val startTime: Long
        val isClosed: Boolean

        /** A state of the contract (held / running / exited). zh-CN: 契约里的状态 (held / running / exited). */
        val state: String

        /** A hold reason of the contract while held. zh-CN: 持有中时为契约里的持有原因. */
        val holdReason: String?
        val parentExecutionId: Int?

        /** The contract id of a parent outside the core, for example `node:1` (Q99 B). zh-CN: 核心之外父方的契约 id, 例如 `node:1` (Q99 B). */
        val parentTargetId: String? get() = null

        /** The front end controlling it, null when none. zh-CN: 控制它的前端, 没有时为 null. */
        val controller: DebugFrontend?

        fun addListener(listener: DebugEventListener)
        fun removeListener(listener: DebugEventListener)
        fun attach(frontend: DebugFrontend, options: DebugBrokerAttachOptions): Control
        fun threads(): List<DebugThreadInfo>
    }

    /** One front end's control of one target; mirrors [DebugSession]. zh-CN: 一个前端对一个目标的控制; 与 [DebugSession] 对应. */
    interface Control {
        val executionId: Int
        val stopAllThreads: Boolean
        val isActive: Boolean
        fun setExceptionFilters(filters: Set<ExceptionFilter>)
        fun exceptionInfo(threadId: Int): DebugExceptionDetails
        fun setBreakpoints(sourceName: String, breakpoints: List<BreakpointRequest>): List<BreakpointInfo>
        fun breakpointLocations(sourceName: String, line: Int, endLine: Int): List<Int>?
        fun sources(): List<DebugSourceInfo>
        fun sourceContent(sourceReference: Int): DebugSourceContent
        fun sourceContent(sourceName: String): DebugSourceContent
        fun resume(threadId: Int?)
        fun step(threadId: Int, kind: StepKind)
        fun pause(threadId: Int?)
        fun threads(): List<DebugThreadInfo>
        fun stackFrames(threadId: Int, startFrame: Int, levels: Int): DebugStackPage
        fun scopes(frameId: Int): List<DebugScopeInfo>
        fun variables(variablesReference: Int, filter: VariablesFilter?, start: Int, count: Int): List<DebugVariable>
        fun setVariable(variablesReference: Int, name: String, value: String): DebugVariable
        fun evaluate(expression: String, frameId: Int?, context: EvaluateContext, timeoutMs: Long?): DebugEvaluation
        fun completions(text: String, column: Int, line: Int?, frameId: Int?): List<DebugCompletionItem>

        /** Only with [DebugBrokerBackend.supportsDataBreakpoints] (3-Probe P10.2c). zh-CN: 仅当 [DebugBrokerBackend.supportsDataBreakpoints] (3-Probe P10.2c). */
        fun dataBreakpointInfo(variablesReference: Int, name: String): DataBreakpointTarget = throw UnsupportedOperationException("data breakpoints")

        /** Only with [DebugBrokerBackend.supportsDataBreakpoints] (3-Probe P10.2c). zh-CN: 仅当 [DebugBrokerBackend.supportsDataBreakpoints] (3-Probe P10.2c). */
        fun setDataBreakpoints(breakpoints: List<DataBreakpointRequest>): List<DataBreakpointInfo> = throw UnsupportedOperationException("data breakpoints")

        /** Releases what this control holds (debug-core-interfaces 9.3). zh-CN: 放行本控制持有的目标 (9.3). */
        fun configurationDone()
        fun detach()
    }

}

/**
 * The backend over the real [DebugCore] (launch and holding since P1.7, debug-core-interfaces 9.1 - 9.4). Executions of
 * `NodePluginJavaScriptEngine` (a subclass of the Rhino engine the core also registers) are left out through [isNodeExecution].
 * zh-CN: 基于真实 [DebugCore] 的后端 (P1.7 起支持启动与持有, debug-core-interfaces 9.1 - 9.4). `NodePluginJavaScriptEngine`
 * (核心同样会登记的 Rhino 引擎子类) 的执行经 [isNodeExecution] 排除.
 */
class CoreDebugBrokerBackend(
    private val core: DebugCore,
    private val isNodeExecution: (Int) -> Boolean,
    private val stopExecution: (Int) -> Boolean,
) : DebugBrokerBackend {

    override val supportsLaunch: Boolean get() = true

    override val supportsChildSessions: Boolean get() = true

    override val supportsUiThreadPause: Boolean get() = true

    override fun childControl(child: DebugSession): DebugBrokerBackend.Control = CoreControl(child)

    override val supportsNodeChildTargets: Boolean get() = true

    override val supportsDataBreakpoints: Boolean get() = true

    override fun externalParent(targetId: String, frontend: DebugFrontend, options: DebugBrokerAttachOptions, isOpen: () -> Boolean): DebugExternalParent =
        DebugExternalParent(core, targetId, frontend, options.toCore(), isOpen)

    override fun enable(listener: DebugBrokerBackend.Listener): AutoCloseable = core.enableDebugging(object : DebugCoreListener {
        override fun onTargetRegistered(target: DebugTarget) {
            if (!isNodeExecution(target.executionId)) listener.onTargetRegistered(CoreTarget(target))
        }

        override fun onTargetUnregistered(target: DebugTarget) {
            if (!isNodeExecution(target.executionId)) listener.onTargetUnregistered(CoreTarget(target))
        }
    })

    override fun targets(): List<DebugBrokerBackend.Target> = core.targets().filter { !it.isClosed && !isNodeExecution(it.executionId) }.map { CoreTarget(it) }

    override fun target(executionId: Int): DebugBrokerBackend.Target? = core.target(executionId)
        ?.takeIf { !isNodeExecution(executionId) }
        ?.let { CoreTarget(it) }

    override fun launch(program: DebugBrokerProgram, frontend: DebugFrontend, options: DebugBrokerAttachOptions, stopOnEntry: Boolean): DebugBrokerBackend.Control =
        CoreControl(core.launch(program.toCore(), frontend, DebugLaunchOptions(attach = options.toCore(), stopOnEntry = stopOnEntry)))

    // A controlled target ends through its session, which also cancels a held one (debug-core-interfaces 9.3).
    // zh-CN: 受控目标经其会话结束, 被持有的目标也随之取消 (debug-core-interfaces 9.3).
    override fun terminate(executionId: Int): Boolean {
        val session = core.target(executionId)?.takeIf { !it.isClosed }?.session?.takeIf { it.isActive }
        if (session != null) {
            session.terminate()
            return true
        }
        return stopExecution(executionId)
    }

    private class CoreTarget(val target: DebugTarget) : DebugBrokerBackend.Target {
        override val executionId get() = target.executionId
        override val sourceName get() = target.sourceName
        override val startTime get() = target.startTime
        override val isClosed get() = target.isClosed
        override val state: String get() = if (target.isClosed) DebugAdapterContract.TARGET_STATE_EXITED else target.state.key
        override val holdReason: String? get() = target.holdReason?.key
        override val parentExecutionId: Int? get() = target.parentExecutionId
        override val parentTargetId: String? get() = target.parentTargetId
        override val controller: DebugFrontend? get() = target.session?.frontend
        override fun addListener(listener: DebugEventListener) = target.addListener(listener)
        override fun removeListener(listener: DebugEventListener) = target.removeListener(listener)
        override fun threads(): List<DebugThreadInfo> = target.threads()
        override fun attach(frontend: DebugFrontend, options: DebugBrokerAttachOptions): DebugBrokerBackend.Control =
            CoreControl(target.attach(frontend, options.toCore()))
    }

    private class CoreControl(val session: DebugSession) : DebugBrokerBackend.Control {
        override val executionId get() = session.target.executionId
        override val stopAllThreads get() = session.stopAllThreads
        override val isActive get() = session.isActive
        override fun setExceptionFilters(filters: Set<ExceptionFilter>) = session.setExceptionBreakpoints(filters)
        override fun exceptionInfo(threadId: Int) = session.exceptionInfo(threadId)
        override fun setBreakpoints(sourceName: String, breakpoints: List<BreakpointRequest>) = session.setBreakpoints(sourceName, breakpoints)
        override fun breakpointLocations(sourceName: String, line: Int, endLine: Int) = session.breakpointLocations(sourceName, line, endLine)
        override fun sources() = session.sources()
        override fun sourceContent(sourceReference: Int) = session.sourceContent(sourceReference)
        override fun sourceContent(sourceName: String) = session.sourceContent(sourceName)
        override fun resume(threadId: Int?) = session.resume(threadId)
        override fun step(threadId: Int, kind: StepKind) = session.step(threadId, kind)
        override fun pause(threadId: Int?) = session.pause(threadId)
        override fun threads() = session.threads()
        override fun stackFrames(threadId: Int, startFrame: Int, levels: Int) = session.stackFrames(threadId, startFrame, levels)
        override fun scopes(frameId: Int) = session.scopes(frameId)
        override fun variables(variablesReference: Int, filter: VariablesFilter?, start: Int, count: Int) = session.variables(variablesReference, filter, start, count)
        override fun setVariable(variablesReference: Int, name: String, value: String) = session.setVariable(variablesReference, name, value)
        override fun evaluate(expression: String, frameId: Int?, context: EvaluateContext, timeoutMs: Long?) = session.evaluate(expression, frameId, context, timeoutMs)
        override fun completions(text: String, column: Int, line: Int?, frameId: Int?) = session.completions(text, column, line, frameId)
        override fun dataBreakpointInfo(variablesReference: Int, name: String) = session.dataBreakpointInfo(variablesReference, name)
        override fun setDataBreakpoints(breakpoints: List<DataBreakpointRequest>) = session.setDataBreakpoints(breakpoints)
        override fun configurationDone() = session.configurationDone()
        override fun detach() = session.detach()
    }

    companion object {

        fun DebugBrokerProgram.toCore(): DebugProgram = when (this) {
            is DebugBrokerProgram.File -> DebugProgram.File(path)
            is DebugBrokerProgram.Text -> DebugProgram.Text(content, name)
            is DebugBrokerProgram.Project -> DebugProgram.Project(path)
        }

        fun DebugBrokerAttachOptions.toCore() = DebugAttachOptions(
            stopAllThreads = stopAllThreads,
            justMyCode = justMyCode,
            uiThreadPauseTimeoutMs = uiThreadPauseTimeoutMs,
            debugChildScripts = debugChildScripts,
            childSessions = childSessions,
        )

    }

}
