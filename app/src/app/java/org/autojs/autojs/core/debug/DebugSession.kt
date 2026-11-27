package org.autojs.autojs.core.debug

/**
 * The control of one [DebugTarget] by one [DebugFrontend] ([DebugTarget.attach]). Its calls fail with
 * [DebugError.DETACHED] after [detach] or after the target ended.
 * zh-CN: 一个 [DebugFrontend] 对一个 [DebugTarget] 的控制 ([DebugTarget.attach]). [detach] 之后或目标结束之后, 其调用以 [DebugError.DETACHED] 失败.
 */
class DebugSession internal constructor(val target: DebugTarget, val frontend: DebugFrontend, options: DebugAttachOptions) {

    /**
     * "Pause all" (true, the default) stops the other threads of the target at their next line when one thread stops;
     * "current thread only" (false) lets them run.
     * zh-CN: "全部暂停" (true, 默认) 在一个线程停下时让目标的其他线程在各自的下一行停下; "仅当前线程" (false) 让它们继续运行.
     */
    @Volatile
    var stopAllThreads: Boolean = options.stopAllThreads

    val isActive: Boolean get() = target.session === this

    /**
     * How long the UI thread may stay stopped before it continues by itself (P1.8), 0 for no limit; negative values fail
     * with [DebugError.INVALID_ARGUMENTS].
     * zh-CN: 主线程停下后自动继续前可停留的时长 (P1.8), 0 为不限; 负值以 [DebugError.INVALID_ARGUMENTS] 失败.
     */
    @Volatile
    var uiThreadPauseTimeoutMs: Long = options.uiThreadPauseTimeoutMs
        set(value) {
            if (value < 0) throw DebugException(DebugError.INVALID_ARGUMENTS, "${DebugError.INVALID_ARGUMENTS.code}: uiThreadPauseTimeoutMs")
            field = value
        }

    /** Whether child scripts of the target are debugged (P1.7, D19). zh-CN: 是否调试目标的子脚本 (P1.7, D19). */
    @Volatile
    var debugChildScripts: Boolean = options.debugChildScripts

    /**
     * Child scripts get targets of their own, held until a session attaches (true), or join this target (false, the
     * default) (P1.7, D19).
     * zh-CN: 子脚本得到独立目标并持有到有会话附加 (true), 或并入本目标 (false, 默认) (P1.7, D19).
     */
    @Volatile
    var childSessions: Boolean = options.childSessions

    /** See [DebugAttachOptions.keepUiThreadRunning] (Q111 B). zh-CN: 见 [DebugAttachOptions.keepUiThreadRunning] (Q111 B). */
    val keepUiThreadRunning: Boolean = options.keepUiThreadRunning

    /**
     * The session this one joined as a child script (P1.7, D19), with the same frontend; null for others.
     * zh-CN: 本会话作为子脚本所并入的会话 (P1.7, D19), 前端相同; 其他会话为 null.
     */
    @Volatile
    var parent: DebugSession? = null
        internal set

    // The child sessions joined to this one, and the child targets held for a session of their own (P1.7, D19).
    // zh-CN: 并入本会话的子会话, 以及为独立会话而持有的子目标 (P1.7, D19).
    private val joined = java.util.concurrent.CopyOnWriteArrayList<DebugSession>()
    private val heldChildren = java.util.concurrent.CopyOnWriteArrayList<DebugTarget>()

    /**
     * The child sessions joined to this one that are still attached (P1.7, D19). A frontend that changes breakpoints or
     * exception filters sends them to these too.
     * zh-CN: 并入本会话且仍附加的子会话 (P1.7, D19). 前端修改断点或异常过滤器时也要发给它们.
     */
    fun children(): List<DebugSession> {
        joined.removeAll { !it.isActive }
        return joined.toList()
    }

    internal fun addChild(child: DebugSession) {
        joined += child
    }

    internal fun addHeldChild(child: DebugTarget) {
        heldChildren += child
    }

    internal fun removeHeldChild(child: DebugTarget) {
        heldChildren -= child
    }

    // This session ended: [detached] (not by the end of the target) detaches the joined children; held children start.
    // zh-CN: 本会话结束: [detached] 时 (不是因目标结束) 分离并入的子会话; 持有中的子目标开始运行.
    internal fun ended(detached: Boolean) {
        if (detached) {
            joined.toList().forEach { runCatching { it.detach() }.onFailure { e -> e.printStackTrace() } }
            joined.clear()
        }
        heldChildren.toList().forEach { target.core?.releaseChild(it) }
        heldChildren.clear()
    }

    /**
     * Ends the configuration of a launch (DAP `configurationDone`): a held target starts; nothing happens for a running
     * one. [DebugError.LAUNCH_FAILED] when the start fails.
     * zh-CN: 结束启动的配置 (DAP `configurationDone`): 被持有的目标开始运行; 已运行的目标无变化. 启动失败时得到 [DebugError.LAUNCH_FAILED].
     */
    fun configurationDone() = target.configurationDone(this)

    /**
     * Whether the frontend ended its configuration ([configurationDone]; a child script joined to its parent's session takes
     * the configuration of the parent): `debugging.waitForAttach` returns then (P2.5).
     * zh-CN: 前端是否已结束配置 ([configurationDone]; 并入父会话的子脚本沿用父会话的配置): `debugging.waitForAttach` 此时返回 (P2.5).
     */
    @Volatile
    var isConfigured: Boolean = false
        internal set

    /**
     * Stops the execution (DAP `terminate`): a held target ends without running a line, a running one is stopped like
     * the stop button of the task list.
     * zh-CN: 停止执行 (DAP `terminate`): 被持有的目标一行也不运行即结束, 运行中的目标如同任务列表的停止按钮那样被停止.
     */
    fun terminate() = target.terminate(this)

    /**
     * justMyCode (D20, default true; the frontend passes the launch option): steps and pauses stop only in user code, and an
     * exception thrown in an internal source ([DebugSourceInfo.isInternal], T43) stops when it leaves for user code, at the call
     * there. Breakpoints and `debugger` statements in internal sources still stop.
     * zh-CN: justMyCode (D20, 默认 true; 由前端按启动选项传入): 单步与暂停只在用户代码中停下, 内部源 ([DebugSourceInfo.isInternal], T43) 中抛出的异常
     * 离开到用户代码时才停, 停在那里的调用处. 内部源里的断点与 `debugger` 语句照常停下.
     */
    @Volatile
    var justMyCode: Boolean = options.justMyCode

    /** The exception breakpoint filters, none at first (P1.4). zh-CN: 异常断点过滤器, 初始为空 (P1.4). */
    @Volatile
    var exceptionFilters: Set<ExceptionFilter> = emptySet()
        internal set

    /** Replaces the exception breakpoint filters (DAP `setExceptionBreakpoints`). zh-CN: 替换异常断点过滤器 (DAP `setExceptionBreakpoints`). */
    fun setExceptionBreakpoints(filters: Set<ExceptionFilter>) = target.setExceptionFilters(this, filters)

    /**
     * The exception of [threadId] stopped by one (DAP `exceptionInfo`); [DebugError.NO_EXCEPTION] for a stop of another reason.
     * zh-CN: 因异常停下的 [threadId] 的异常 (DAP `exceptionInfo`); 其他原因的停下得到 [DebugError.NO_EXCEPTION].
     */
    fun exceptionInfo(threadId: Int): DebugExceptionDetails = target.exceptionInfo(this, threadId)

    /**
     * Replaces the breakpoints of a source (DAP `setBreakpoints`), by its normalized name ([DebugSourceNames.normalize]); an
     * empty list removes them. Returns their state in the order of [breakpoints]: verified when the source is loaded (moved
     * to the next line with code), else [BreakpointProblem.PENDING] until it is, which then sends
     * [DebugEvent.BreakpointChanged].
     * zh-CN: 替换某个源的全部断点 (DAP `setBreakpoints`), 按规范化源名 ([DebugSourceNames.normalize]) 匹配; 空列表即删除. 按 [breakpoints] 的顺序返回其状态:
     * 源已加载时通过校验 (移到下一个有代码的行), 否则为 [BreakpointProblem.PENDING], 直到源加载时发送 [DebugEvent.BreakpointChanged].
     */
    fun setBreakpoints(sourceName: String, breakpoints: List<BreakpointRequest>): List<BreakpointInfo> =
        target.setBreakpoints(this, sourceName, breakpoints)

    /**
     * The lines in [line]..[endLine] of a source where a breakpoint can stop (DAP `breakpointLocations`), or null while the
     * source is not loaded.
     * zh-CN: 某个源在 [line]..[endLine] 内可以停下的行 (DAP `breakpointLocations`), 源尚未加载时为 null.
     */
    fun breakpointLocations(sourceName: String, line: Int, endLine: Int = line): List<Int>? =
        target.breakpointLocations(this, sourceName, line, endLine)

    /**
     * The sources loaded so far (contract `sources.list`, P1.6), by reference; an original source (such as `.ts`) is listed
     * once its generated code is loaded, and names it in [DebugSourceInfo.generatedName].
     * zh-CN: 至今已加载的源 (契约 `sources.list`, P1.6), 按引用排序; 原始源 (例如 `.ts`) 在其生成代码加载后列出, 并在 [DebugSourceInfo.generatedName] 中给出生成源.
     */
    fun sources(): List<DebugSourceInfo> = target.sources()

    /**
     * The text of a source by its reference (contract `sources.content`, P1.6), at most [DebugSourceEntry.MAX_CONTENT_BYTES]
     * UTF-8 bytes; [DebugError.NO_SUCH_SOURCE] when it is unknown or has no text.
     * zh-CN: 按引用取源的文本 (契约 `sources.content`, P1.6), 至多 [DebugSourceEntry.MAX_CONTENT_BYTES] 个 UTF-8 字节; 未知或没有文本时得到 [DebugError.NO_SUCH_SOURCE].
     */
    fun sourceContent(sourceReference: Int): DebugSourceContent = target.sourceContent(this, sourceReference)

    /** Like [sourceContent] by the name of the source. zh-CN: 与 [sourceContent] 相同, 按源名查找. */
    fun sourceContent(sourceName: String): DebugSourceContent = target.sourceContent(this, sourceName)

    /** Resumes [threadId], or every thread when it is null or in the "pause all" mode. zh-CN: 恢复 [threadId]; 为 null 或 "全部暂停" 模式下恢复全部线程. */
    fun resume(threadId: Int? = null) = target.resume(this, threadId)

    /**
     * Steps [threadId] (P1.4): only that thread runs, also in the "pause all" mode; with [justMyCode] it stops only in user code.
     * zh-CN: 单步 [threadId] (P1.4): 只放行该线程, "全部暂停" 模式下也是如此; [justMyCode] 时只在用户代码中停下.
     */
    fun step(threadId: Int, kind: StepKind) = target.step(this, threadId, kind)

    fun pause(threadId: Int? = null) = target.pause(this, threadId)

    fun threads() = target.threads()

    fun stackTrace(threadId: Int) = target.stackTrace(this, threadId)

    /**
     * A page of the frames of a stopped thread (DAP `stackTrace`, P1.5): [levels] frames from [startFrame], 0 for a page of
     * [DebugInspector.MAX_FRAMES]; with [justMyCode] the frames of internal sources are left out, except the one it stopped in.
     * Frame ids hold until the thread continues.
     * zh-CN: 已停下线程的一页帧 (DAP `stackTrace`, P1.5): 从 [startFrame] 起的 [levels] 个帧, 0 表示一页 [DebugInspector.MAX_FRAMES] 个; [justMyCode] 时省略内部源的帧,
     * 停下所在的帧除外. 帧 id 在线程继续之前有效.
     */
    fun stackFrames(threadId: Int, startFrame: Int = 0, levels: Int = 0): DebugStackPage = target.stackFrames(this, threadId, startFrame, levels)

    /** The scopes of a frame (DAP `scopes`): locals, closure when there is one, global. zh-CN: 帧的作用域 (DAP `scopes`): 局部, 有闭包时的闭包, 全局. */
    fun scopes(frameId: Int): List<DebugScopeInfo> = target.scopes(this, frameId)

    /**
     * The variables of a scope or the children of a value (DAP `variables`): [count] from [start], 0 for a page of
     * [DebugInspector.MAX_PAGE]; named children come before indexed ones when [filter] is null.
     * zh-CN: 作用域的变量或值的子项 (DAP `variables`): 从 [start] 起的 [count] 个, 0 表示一页 [DebugInspector.MAX_PAGE] 个; [filter] 为 null 时具名子项在下标子项之前.
     */
    fun variables(variablesReference: Int, filter: VariablesFilter? = null, start: Int = 0, count: Int = 0): List<DebugVariable> =
        target.variables(this, variablesReference, filter, start, count)

    /**
     * Sets a variable of a scope or a child of a value to the value of the expression [value], evaluated in its frame (DAP
     * `setVariable`); returns the variable read back.
     * zh-CN: 把作用域的变量或值的子项设为表达式 [value] 的值 (在其帧中求值, DAP `setVariable`); 返回重新读取的变量.
     */
    fun setVariable(variablesReference: Int, name: String, value: String): DebugVariable = target.setVariable(this, variablesReference, name, value)

    /**
     * Whether child [name] of a scope or a value can be watched for writes (DAP `dataBreakpointInfo`, 3-Probe P10.2b, T228):
     * its dataId, or null with the reason; the thread of [variablesReference] must be stopped. Watchable are own data
     * properties of script objects, array elements and the variables of the scopes (register locals until their frame exits,
     * closure variables, globals, top-level and block `let`); not Java objects or fields, typed arrays, Map / Set entries,
     * accessors, built-in properties, constants. A dataId holds for this session.
     * zh-CN: 作用域或值的子项 [name] 能否被监视写入 (DAP `dataBreakpointInfo`, 3-Probe P10.2b, T228): 返回其 dataId, 不能时为 null 并给出原因; [variablesReference]
     * 所属的线程必须已停下. 可监视的有: 脚本对象的自有数据属性, 数组元素, 各作用域的变量 (寄存器局部变量在其帧退出前, 闭包变量, 全局变量, 顶层与块级 `let`);
     * 不能监视 Java 对象或字段, 类型化数组, Map / Set 条目, 访问器, 内建属性与常量. dataId 在本会话内有效.
     */
    fun dataBreakpointInfo(variablesReference: Int, name: String): DataBreakpointTarget = target.dataBreakpointInfo(this, variablesReference, name)

    /**
     * Replaces the data breakpoints of the session (DAP `setDataBreakpoints`, 3-Probe P10.2b); an empty list removes them.
     * Returns their state in the order of [breakpoints]. A thread that writes a watched location stops at its next line
     * (T227), with [DebugEvent.Stopped.dataBreakpoint]; writes of other threads only send a note, and the debugger's own
     * writes do not count. At most [DebugDataBreakpoints.MAX_DATA_BREAKPOINTS] are verified; one that stops watching is told
     * by [DebugEvent.DataBreakpointChanged]. Call it while a thread is stopped, as watching an array element needs one.
     * zh-CN: 替换会话的全部数据断点 (DAP `setDataBreakpoints`, 3-Probe P10.2b); 空列表即删除. 按 [breakpoints] 的顺序返回其状态. 写入被监视位置的线程在其下一行停下
     * (T227), 带 [DebugEvent.Stopped.dataBreakpoint]; 其他线程的写入只发出一条说明, 调试器自己的写入不计入. 至多 [DebugDataBreakpoints.MAX_DATA_BREAKPOINTS]
     * 个通过校验; 不再监视的由 [DebugEvent.DataBreakpointChanged] 告知. 请在有线程停下时调用, 因为监视数组元素需要它.
     */
    fun setDataBreakpoints(breakpoints: List<DataBreakpointRequest>): List<DataBreakpointInfo> = target.setDataBreakpoints(this, breakpoints)

    /**
     * Evaluates [expression] in a frame, or at the top level of the first stopped thread when [frameId] is null (DAP
     * `evaluate`), within [timeoutMs] (at most [DebugInspector.MAX_EVALUATE_MILLIS], also the default).
     * zh-CN: 在帧中求 [expression] 的值, [frameId] 为 null 时在第一个已停下线程的顶层求值 (DAP `evaluate`), 时限 [timeoutMs] (最多且默认 [DebugInspector.MAX_EVALUATE_MILLIS]).
     */
    fun evaluate(expression: String, frameId: Int? = null, context: EvaluateContext = EvaluateContext.REPL, timeoutMs: Long? = null): DebugEvaluation =
        target.evaluate(this, expression, frameId, context, timeoutMs)

    /**
     * Completion items for the console input [text] at the 1-based [column] of [line] (DAP `completions`), at most
     * [DebugInspector.MAX_COMPLETIONS]; none while no thread is stopped.
     * zh-CN: 控制台输入 [text] 在第 [line] 行第 [column] 列 (从 1 开始) 的补全项 (DAP `completions`), 最多 [DebugInspector.MAX_COMPLETIONS] 个; 没有已停下的线程时为空.
     */
    fun completions(text: String, column: Int, line: Int? = null, frameId: Int? = null): List<DebugCompletionItem> =
        target.completions(this, text, column, line, frameId)

    /**
     * Gives up the control; stopped threads run again, and a target held by a launch starts (P1.7). A target of "debug run"
     * stays held until it times out. The joined child sessions detach too, and held child targets start ([children]).
     * zh-CN: 放弃控制; 已停下的线程恢复运行, 被启动持有的目标开始运行 (P1.7). "调试运行" 的目标保持持有, 直到超时. 并入的子会话一起分离, 持有中的子目标开始运行
     * ([children]).
     */
    fun detach() {
        target.detach(this)
        ended(detached = true)
    }

}
