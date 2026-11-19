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
     * (P1.4). [uiThread] is true when the stopped thread is the UI thread, and [uiThreadPauseRemainingMs] is then the time left
     * before it goes on by itself (`uiThreadPauseTimeoutMs`, null when that is 0, P1.8; 0 for a session that keeps the UI thread
     * running, which goes on at once, Q111 B). [dataBreakpoint] is set when data breakpoints were hit (3-Probe P10.2b): the
     * reason stays [StopReason.BREAKPOINT] (or the step or pause that ends here), [hitBreakpointIds] also lists them, and the
     * thread stops at the line after the write (T227), so [dataBreakpoint] names where the write was and the new value.
     * zh-CN: [threadId] 停在 [sourceName] 的第 [line] 行. "全部暂停" 模式下 [allThreadsStopped] 为 true, 其他线程在各自的下一行停下, 不另发事件.
     * [hitBreakpointIds] 为该行条件与命中次数都满足的断点 (单步或暂停恰好停在该行时同样给出), [conditionError] 为无法求值的条件的错误, 这样的断点按命中处理 (P1.3).
     * [exception] 为 [StopReason.EXCEPTION] 停下时的异常 (P1.4). 停下的是界面线程时 [uiThread] 为 true, [uiThreadPauseRemainingMs] 为它自行继续前的剩余时间
     * (`uiThreadPauseTimeoutMs`, 为 0 时是 null, P1.8; 让界面线程保持运行的会话为 0, 界面线程立即继续, Q111 B). 命中数据断点时 [dataBreakpoint] 不为 null
     * (3-Probe P10.2b): 原因仍为 [StopReason.BREAKPOINT] (或恰好在此结束的单步与暂停), [hitBreakpointIds] 同样列出它们; 线程停在写入之后的一行 (T227),
     * 因此由 [dataBreakpoint] 写明写入的位置与新值.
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
        val uiThread: Boolean = false,
        val uiThreadPauseRemainingMs: Long? = null,
        val dataBreakpoint: DataBreakpointHit? = null,
    ) : DebugEvent()

    /**
     * [threadId] runs again, with all threads when [allThreadsContinued], for [reason]: a request of the frontend, the end
     * of the time the UI thread may stay stopped (P1.8), or a stop of the UI thread let go at once by a session that keeps
     * it running (Q111 B, Q143 B).
     * zh-CN: [threadId] 恢复运行, [allThreadsContinued] 时全部线程一起恢复, 原因为 [reason]: 前端的请求, 界面线程可停留的时间已到 (P1.8),
     * 或让界面线程保持运行的会话立即放行了界面线程的停下 (Q111 B, Q143 B).
     */
    data class Continued(
        override val executionId: Int,
        val threadId: Int,
        val allThreadsContinued: Boolean,
        val reason: ContinueReason = ContinueReason.REQUEST,
    ) : DebugEvent()

    data class ThreadStarted(override val executionId: Int, val threadId: Int, val name: String) : DebugEvent()

    data class ThreadExited(override val executionId: Int, val threadId: Int) : DebugEvent()

    /**
     * Output of the script: a line of its console with its [level] (3-Probe P3.3, D10), the text of a log point, or output of
     * the target. [sourceName] and [line] give the shown position of the code that wrote it, when known.
     * zh-CN: 脚本的输出: 其控制台的一行及其 [level] (3-Probe P3.3, D10), 日志点的文本, 或目标的输出. [sourceName] 与 [line] 为写出它的代码对前端显示的位置
     * (已知时).
     */
    data class Output(
        override val executionId: Int,
        val category: OutputCategory,
        val text: String,
        val sourceName: String? = null,
        val line: Int = -1,
        val level: OutputLevel? = null,
    ) : DebugEvent()

    /** A source was compiled or run for the first time; [sourceName] is its normalized name. zh-CN: 某个源首次被编译或运行; [sourceName] 为规范化源名. */
    data class SourceLoaded(override val executionId: Int, val sourceName: String, val source: DebugSourceInfo) : DebugEvent()

    /**
     * The state of a breakpoint changed after its source was loaded (verified, moved to a line with code, or no code).
     * The reply of [DebugSession.setBreakpoints] carries the state at that time instead.
     * zh-CN: 源加载后断点的状态发生变化 (通过校验, 移到有代码的行, 或没有代码). [DebugSession.setBreakpoints] 的返回值则带有当时的状态.
     */
    data class BreakpointChanged(override val executionId: Int, val breakpoint: BreakpointInfo) : DebugEvent()

    /**
     * A data breakpoint stopped watching (3-Probe P10.2b, T228): the frame of its local variable exited, its property was
     * deleted or became an accessor, or its object was collected. It stays in the list of the session, unverified, with
     * [DataBreakpointProblem.GONE], until the frontend sets the list again.
     * zh-CN: 某个数据断点不再监视 (3-Probe P10.2b, T228): 其局部变量所在的帧已退出, 属性被删除或改成访问器, 或对象已被回收. 它仍留在会话的列表中,
     * 未通过校验, 原因为 [DataBreakpointProblem.GONE], 直到前端重新设置列表.
     */
    data class DataBreakpointChanged(override val executionId: Int, val breakpoint: DataBreakpointInfo) : DebugEvent()

    /** The execution ended, with [error] when it failed. zh-CN: 执行已结束, 失败时带 [error]. */
    data class TargetExited(override val executionId: Int, val error: Throwable?) : DebugEvent()

}

/**
 * The child scripts of a session (P1.7, D19), told only to the frontend of that session ([DebugFrontend.onChildEvent]): one of
 * them carries a session, which must not reach the listeners of the target that do not control it.
 * zh-CN: 会话的子脚本 (P1.7, D19), 只告知该会话的前端 ([DebugFrontend.onChildEvent]): 其中一个事件携带会话, 不能送到不控制目标的目标监听器.
 */
sealed class DebugChildEvent {

    /** The execution of the parent script. zh-CN: 父脚本的执行. */
    abstract val parentExecutionId: Int

    /**
     * Set when the parent is outside the core ([DebugExternalParent], Q99 B): its contract id, for example `node:1`;
     * [parentExecutionId] is then the host execution of the parent script, which is not a target.
     * zh-CN: 父方在核心之外时设置 ([DebugExternalParent], Q99 B): 其契约 id, 例如 `node:1`; 此时 [parentExecutionId] 是父脚本的宿主执行,
     * 它不是目标.
     */
    abstract val parentTargetId: String?

    /**
     * A child script joined the session of [parentExecutionId]: [child] is attached with the frontend of that session, before the
     * child runs a line; the events of the child then come to the same frontend with the id of the child execution.
     * zh-CN: 子脚本并入 [parentExecutionId] 的会话: [child] 已用该会话的前端附加, 子脚本一行也还没运行; 之后子目标的事件以子执行 id 送给同一前端.
     */
    data class Attached(override val parentExecutionId: Int, val child: DebugSession, override val parentTargetId: String? = null) : DebugChildEvent()

    /**
     * A child script waits for a session of its own (childSessions): [child] is held ([DebugHoldReason.CHILD]) until a session
     * attaches and ends its configuration, or until it joins the session of [parentExecutionId] after
     * [DebugCore.CHILD_HOLD_TIMEOUT_MS].
     * zh-CN: 子脚本等待独立会话 (childSessions): [child] 被持有 ([DebugHoldReason.CHILD]), 直到有会话附加并完成配置, 或
     * [DebugCore.CHILD_HOLD_TIMEOUT_MS] 之后并入 [parentExecutionId] 的会话.
     */
    data class TargetStarted(override val parentExecutionId: Int, val child: DebugTargetInfo, override val parentTargetId: String? = null) : DebugChildEvent()

}

enum class StopReason {
    BREAKPOINT,
    STEP,
    PAUSE,
    ENTRY,
    EXCEPTION,
    DEBUGGER_STATEMENT,
}

/**
 * Why a thread runs again (P1.8); [key] is the key of the contract. zh-CN: 线程恢复运行的原因 (P1.8); [key] 为契约中的键.
 */
enum class ContinueReason(val key: String) {

    /** A continue or step request, or a detach. zh-CN: 继续或单步请求, 或分离. */
    REQUEST("request"),

    /** The UI thread went on by itself after `uiThreadPauseTimeoutMs` (D9). zh-CN: 界面线程在 `uiThreadPauseTimeoutMs` 后自行继续 (D9). */
    UI_THREAD_TIMEOUT("ui_thread_timeout"),

    /**
     * A stop of the UI thread went on at once because the session keeps that thread running ([DebugAttachOptions.keepUiThreadRunning],
     * the editor, Q111 B); added by Q143 B (T178), so `ui_thread_timeout` only means the time of D9 ran out.
     * zh-CN: 会话让界面线程保持运行 ([DebugAttachOptions.keepUiThreadRunning], 编辑器, Q111 B), 界面线程的停下因此立即继续; 由 Q143 B 新增 (T178),
     * 此后 `ui_thread_timeout` 只表示 D9 的时间已到.
     */
    UI_THREAD_KEPT_RUNNING("ui_thread_kept_running"),
}

enum class OutputCategory {
    CONSOLE,
    STDOUT,
    STDERR,

    /** The text of a log point, with its source and line (P1.3). zh-CN: 日志点的文本, 带有其源与行 (P1.3). */
    LOGPOINT,
}

/**
 * The level of a console line (3-Probe P3.3, D10): `console.verbose`, `console.log` / `print` (and `console.debug` where a
 * console has it), `console.info`, `console.warn`, `console.error` / failed `console.assert`.
 * zh-CN: 控制台一行的级别 (3-Probe P3.3, D10): `console.verbose`, `console.log` / `print` (以及控制台提供的 `console.debug`), `console.info`,
 * `console.warn`, `console.error` / 不成立的 `console.assert`.
 */
enum class OutputLevel {
    VERBOSE,
    DEBUG,
    INFO,
    WARN,
    ERROR,
    ;

    companion object {

        /**
         * The level of an [android.util.Log] priority, the level a console line carries: below DEBUG is VERBOSE, ASSERT and
         * above are ERROR.
         * zh-CN: [android.util.Log] 优先级对应的级别 (控制台行携带的级别): 低于 DEBUG 为 VERBOSE, ASSERT 及以上为 ERROR.
         */
        @JvmStatic
        fun ofPriority(priority: Int): OutputLevel = when {
            priority <= PRIORITY_VERBOSE -> VERBOSE
            priority == PRIORITY_DEBUG -> DEBUG
            priority == PRIORITY_INFO -> INFO
            priority == PRIORITY_WARN -> WARN
            else -> ERROR
        }

        // The values of android.util.Log, written out so that JVM tests do not need the Android stubs.
        // zh-CN: android.util.Log 的取值, 直接写出, 使 JVM 测试不依赖 Android 桩.
        private const val PRIORITY_VERBOSE = 2
        private const val PRIORITY_DEBUG = 3
        private const val PRIORITY_INFO = 4
        private const val PRIORITY_WARN = 5
    }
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

    /** A child script of a session of this frontend joined it or waits for a session (P1.7, D19). zh-CN: 本前端会话的子脚本并入该会话, 或等待会话 (P1.7, D19). */
    fun onChildEvent(event: DebugChildEvent) = Unit

    companion object {

        /**
         * The [label] of the debugger inside the editor (`EditorDebugger.LABEL`, host only), for the scripts that tell it from a
         * remote session (docs/inrt-slim/ROADMAP.md P4.2).
         * zh-CN: 编辑器内调试器的 [label] (`EditorDebugger.LABEL`, 仅宿主), 供脚本区分它与远程会话 (ROADMAP P4.2).
         */
        const val EDITOR_LABEL = "editor"

    }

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
