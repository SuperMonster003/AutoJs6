package org.autojs.autojs.core.debug

/**
 * The control of one [DebugTarget] by one [DebugFrontend] ([DebugTarget.attach]). Its calls fail with
 * [DebugError.DETACHED] after [detach] or after the target ended.
 * zh-CN: 一个 [DebugFrontend] 对一个 [DebugTarget] 的控制 ([DebugTarget.attach]). [detach] 之后或目标结束之后, 其调用以 [DebugError.DETACHED] 失败.
 */
class DebugSession internal constructor(val target: DebugTarget, val frontend: DebugFrontend, stopAllThreads: Boolean) {

    /**
     * "Pause all" (true, the default) stops the other threads of the target at their next line when one thread stops;
     * "current thread only" (false) lets them run.
     * zh-CN: "全部暂停" (true, 默认) 在一个线程停下时让目标的其他线程在各自的下一行停下; "仅当前线程" (false) 让它们继续运行.
     */
    @Volatile
    var stopAllThreads: Boolean = stopAllThreads

    val isActive: Boolean get() = target.session === this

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

    /** Resumes [threadId], or every thread when it is null or in the "pause all" mode. zh-CN: 恢复 [threadId]; 为 null 或 "全部暂停" 模式下恢复全部线程. */
    fun resume(threadId: Int? = null) = target.resume(this, threadId)

    /** Temporary until P1.4. zh-CN: 临时实现, 直到 P1.4. */
    fun step(threadId: Int, kind: StepKind) = target.step(this, threadId, kind)

    fun pause(threadId: Int? = null) = target.pause(this, threadId)

    fun threads() = target.threads()

    fun stackTrace(threadId: Int) = target.stackTrace(this, threadId)

    /** Gives up the control; stopped threads run again. zh-CN: 放弃控制; 已停下的线程恢复运行. */
    fun detach() = target.detach(this)

}
