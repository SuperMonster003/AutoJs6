package org.autojs.autojs.core.debug

/**
 * The events of a [DebugTarget] (3-Probe Debugger ROADMAP P1.1). An event is delivered on the thread where it happens (a
 * thread that stops sends [Stopped] and then waits), so a listener must return quickly and must not wait for that thread.
 * zh-CN: [DebugTarget] 的事件 (3-Probe Debugger ROADMAP P1.1). 事件在发生的线程上送出 (停下的线程先送出 [Stopped] 再等待), 因此监听器要尽快返回,
 * 不能等待该线程.
 */
sealed class DebugEvent {

    /** The id of the execution, which is the id of its [DebugTarget]. zh-CN: 执行 id, 即其 [DebugTarget] 的 id. */
    abstract val executionId: Int

    /**
     * [threadId] stopped at [line] of [sourceName]. [allThreadsStopped] is true in the "pause all" mode, where the other
     * threads stop at their next line without events of their own. [hitBreakpointIds] are the breakpoints at the line whose
     * condition and hit count hold (also when a step or a pause ends there), and [conditionError] is the error of a condition
     * that could not be evaluated, which stops as a hit (P1.3). [exception] is the exception of a [StopReason.EXCEPTION] stop
     * (P1.4).
     * zh-CN: [threadId] 停在 [sourceName] 的第 [line] 行. "全部暂停" 模式下 [allThreadsStopped] 为 true, 其他线程在各自的下一行停下, 不另发事件.
     * [hitBreakpointIds] 为该行条件与命中次数都满足的断点 (单步或暂停恰好停在该行时同样给出), [conditionError] 为无法求值的条件的错误, 这样的断点按命中处理 (P1.3).
     * [exception] 为 [StopReason.EXCEPTION] 停下时的异常 (P1.4).
     */
    data class Stopped(
        override val executionId: Int,
        val threadId: Int,
        val reason: StopReason,
        val sourceName: String,
        val line: Int,
        val allThreadsStopped: Boolean,
        val hitBreakpointIds: List<Int> = emptyList(),
        val conditionError: String? = null,
        val exception: DebugExceptionDetails? = null,
    ) : DebugEvent()

    /** [threadId] runs again, with all threads when [allThreadsContinued]. zh-CN: [threadId] 恢复运行, [allThreadsContinued] 时全部线程一起恢复. */
    data class Continued(override val executionId: Int, val threadId: Int, val allThreadsContinued: Boolean) : DebugEvent()

    data class ThreadStarted(override val executionId: Int, val threadId: Int, val name: String) : DebugEvent()

    data class ThreadExited(override val executionId: Int, val threadId: Int) : DebugEvent()

    data class Output(
        override val executionId: Int,
        val category: OutputCategory,
        val text: String,
        val sourceName: String? = null,
        val line: Int = -1,
    ) : DebugEvent()

    /** A source was compiled or run for the first time; [sourceName] is its normalized name. zh-CN: 某个源首次被编译或运行; [sourceName] 为规范化源名. */
    data class SourceLoaded(override val executionId: Int, val sourceName: String, val source: DebugSourceInfo) : DebugEvent()

    /**
     * The state of a breakpoint changed after its source was loaded (verified, moved to a line with code, or no code).
     * The reply of [DebugSession.setBreakpoints] carries the state at that time instead.
     * zh-CN: 源加载后断点的状态发生变化 (通过校验, 移到有代码的行, 或没有代码). [DebugSession.setBreakpoints] 的返回值则带有当时的状态.
     */
    data class BreakpointChanged(override val executionId: Int, val breakpoint: BreakpointInfo) : DebugEvent()

    /** The execution ended, with [error] when it failed. zh-CN: 执行已结束, 失败时带 [error]. */
    data class TargetExited(override val executionId: Int, val error: Throwable?) : DebugEvent()

}

enum class StopReason {
    BREAKPOINT,
    STEP,
    PAUSE,
    ENTRY,
    EXCEPTION,
    DEBUGGER_STATEMENT,
}

enum class OutputCategory {
    CONSOLE,
    STDOUT,
    STDERR,

    /** The text of a log point, with its source and line (P1.3). zh-CN: 日志点的文本, 带有其源与行 (P1.3). */
    LOGPOINT,
}

/** Receives the events of the targets it listens to. zh-CN: 接收所监听目标的事件. */
fun interface DebugEventListener {
    fun onEvent(event: DebugEvent)
}

/**
 * A frontend that controls targets: the debugger inside the editor or a remote session (P2). One frontend at most controls an
 * execution at a time ([DebugError.ALREADY_CONTROLLED]); it receives the events of the targets it controls.
 * zh-CN: 控制目标的前端: 编辑器内调试器或远程会话 (P2). 同一执行同一时刻最多由一个前端控制 ([DebugError.ALREADY_CONTROLLED]); 前端接收其所控制目标的事件.
 */
interface DebugFrontend : DebugEventListener {

    /** A short name for messages, such as "editor" or the address of a remote client. zh-CN: 用于提示信息的简短名称, 例如 "editor" 或远程客户端地址. */
    val label: String

}

/** Learns when targets come and go, for a list of executions that can be attached to. zh-CN: 获知目标的登记与注销, 用于可附加执行的列表. */
interface DebugCoreListener {

    fun onTargetRegistered(target: DebugTarget) = Unit

    fun onTargetUnregistered(target: DebugTarget) = Unit

}

enum class DebugError(val code: String) {
    ALREADY_CONTROLLED("already_controlled"),
    NO_SUCH_TARGET("no_such_target"),
    NO_SUCH_THREAD("no_such_thread"),
    NOT_STOPPED("not_stopped"),
    NO_EXCEPTION("no_exception"),
    DETACHED("detached"),

    /** A frame id that is not one of a stopped thread, or no longer (P1.5). zh-CN: 不是 (或不再是) 已停下线程的帧 id (P1.5). */
    NO_SUCH_FRAME("no_such_frame"),

    /** A variables reference that is unknown or ended when its thread continued (P1.5). zh-CN: 未知的变量引用, 或其线程继续后已作废 (P1.5). */
    NO_SUCH_REFERENCE("no_such_reference"),

    INVALID_ARGUMENTS("invalid_arguments"),
    EVALUATION_FAILED("evaluation_failed"),
    EVALUATION_TIMEOUT("evaluation_timeout"),

    /** A hover evaluation would call a function or a getter written in script (P1.5). zh-CN: 悬停求值会调用函数或脚本写的 getter (P1.5). */
    EVALUATION_SIDE_EFFECT("evaluation_side_effect"),

    /** A source reference or name that is unknown, or whose text cannot be had (P1.6). zh-CN: 未知的源引用或源名, 或取不到其文本 (P1.6). */
    NO_SUCH_SOURCE("no_such_source"),

    /** A launch that could not start: debugging is off, the program is missing, or the start failed (P1.7). zh-CN: 无法启动: 调试未开启, 程序不存在, 或启动失败 (P1.7). */
    LAUNCH_FAILED("launch_failed"),

    /** The program runs on an engine this core cannot debug, such as Node.js (P1.7). zh-CN: 程序运行在本核心无法调试的引擎上, 例如 Node.js (P1.7). */
    ENGINE_UNAVAILABLE("engine_unavailable"),

    /** The target cannot be attached to any more: it exited (P1.7). zh-CN: 目标已不可附加: 已退出 (P1.7). */
    NOT_ATTACHABLE("not_attachable"),
}

class DebugException(val error: DebugError, message: String = error.code) : RuntimeException(message)
