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
     * threads stop at their next line without events of their own.
     * zh-CN: [threadId] 停在 [sourceName] 的第 [line] 行. "全部暂停" 模式下 [allThreadsStopped] 为 true, 其他线程在各自的下一行停下, 不另发事件.
     */
    data class Stopped(
        override val executionId: Int,
        val threadId: Int,
        val reason: StopReason,
        val sourceName: String,
        val line: Int,
        val allThreadsStopped: Boolean,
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

    data class SourceLoaded(override val executionId: Int, val sourceName: String) : DebugEvent()

    data class BreakpointChanged(override val executionId: Int, val sourceName: String, val line: Int, val verified: Boolean) : DebugEvent()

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
    DETACHED("detached"),
}

class DebugException(val error: DebugError, message: String = error.code) : RuntimeException(message)
