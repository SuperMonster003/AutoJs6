package org.autojs.autojs.core.debug

/** The life of a target (3-Probe Debugger ROADMAP P1.7). zh-CN: 目标的生命周期 (3-Probe Debugger ROADMAP P1.7). */
enum class DebugTargetState(val key: String) {
    /** Created and registered, but not started: no engine, not one line run. zh-CN: 已创建并登记, 但尚未启动: 没有引擎, 一行也没跑. */
    HELD("held"),
    RUNNING("running"),
    EXITED("exited"),
}

/** Why a target is held. zh-CN: 目标被持有的原因. */
enum class DebugHoldReason(val key: String) {
    /** Started by [DebugCore.launch]; runs at [DebugSession.configurationDone]. zh-CN: 由 [DebugCore.launch] 启动; 在 [DebugSession.configurationDone] 时运行. */
    LAUNCH("launch"),

    /** Started by "debug run" ([DebugCore.runWaitingForDebugger]); runs when a frontend is configured. zh-CN: 由 "调试运行" 启动; 前端配置完成时运行. */
    WAIT_FOR_DEBUGGER("wait_for_debugger"),

    /** A child script waiting for its own session (P1.7, D19). zh-CN: 等待独立会话的子脚本 (P1.7, D19). */
    CHILD("child"),
}

/**
 * A snapshot of a target, field for field the target object of the contract; the broker maps [executionId] to `targetId` and
 * [parentExecutionId] to `parentTargetId`.
 * zh-CN: 目标的快照, 与契约的 target 对象逐字段对应; broker 把 [executionId] 映射为 `targetId`, [parentExecutionId] 映射为 `parentTargetId`.
 */
data class DebugTargetInfo(
    val executionId: Int,
    val name: String,
    val engine: String,
    val state: DebugTargetState,
    val holdReason: DebugHoldReason?,
    val parentExecutionId: Int?,
    val controller: String?,
    val startTime: Long,
    val program: String?,
    /** The id of a parent outside the core ([DebugExternalParent], Q99 B), for example `node:1`. zh-CN: 核心之外的父方 id ([DebugExternalParent], Q99 B), 例如 `node:1`. */
    val parentTargetId: String? = null,
)

/**
 * The options of a session, given when a frontend attaches or launches (the launch / attach arguments of the contract).
 * zh-CN: 会话的选项, 在前端附加或启动时给出 (对应契约 launch / attach 的参数).
 */
data class DebugAttachOptions(
    val stopAllThreads: Boolean = true,
    val justMyCode: Boolean = true,
    /** 0: the UI thread never continues by itself (P1.8). zh-CN: 0: 主线程不自动继续 (P1.8). */
    val uiThreadPauseTimeoutMs: Long = DebugCore.DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS,
    val debugChildScripts: Boolean = true,
    val childSessions: Boolean = false,
    /**
     * The UI thread never stays stopped (3-Probe Debugger Q111 B, the editor, which runs on that thread): a stop of its own
     * is told and goes on at once, as with a pause time of zero ([DebugEvent.Stopped] with `uiThread` and
     * `uiThreadPauseRemainingMs` 0, then [DebugEvent.Continued] with [ContinueReason.UI_THREAD_KEPT_RUNNING], Q143 B), and it does not
     * follow the stops of other threads. Not an argument of the contract.
     * zh-CN: 界面线程从不保持停下 (3-Probe Debugger Q111 B, 编辑器运行在该线程上): 它自身的停下照常告知并立即继续, 相当于暂停时长为零 (先发
     * `uiThread` 为 true, `uiThreadPauseRemainingMs` 为 0 的 [DebugEvent.Stopped], 再发原因为 [ContinueReason.UI_THREAD_KEPT_RUNNING] 的
     * [DebugEvent.Continued]), 也不跟随其他线程停下. 不是契约的参数.
     */
    val keepUiThreadRunning: Boolean = false,
) {
    init {
        if (uiThreadPauseTimeoutMs < 0) throw DebugException(DebugError.INVALID_ARGUMENTS, "invalid_arguments: uiThreadPauseTimeoutMs")
    }
}

/** What [DebugCore.launch] starts. zh-CN: [DebugCore.launch] 启动的内容. */
sealed class DebugProgram {

    /** A script text; [name] names its source. zh-CN: 脚本文本; [name] 为其源名. */
    data class Text(val content: String, val name: String? = null) : DebugProgram()

    /** A script file on the device. zh-CN: 设备上的脚本文件. */
    data class File(override val path: String) : DebugProgram()

    /** A project directory (or its project.json), started from its entry. zh-CN: 项目目录 (或其 project.json), 从入口启动. */
    data class Project(override val path: String) : DebugProgram()

    /** The device path shown as `program` of the target; null for a text. zh-CN: 作为目标 `program` 显示的设备路径; 文本为 null. */
    open val path: String?
        get() = null

}

data class DebugLaunchOptions(
    val attach: DebugAttachOptions = DebugAttachOptions(),
    val stopOnEntry: Boolean = false,
    val workingDirectory: String? = null,
)

data class DebugWaitOptions(
    /** 0: wait without a limit; at most [DebugCore.MAX_TARGET_WAIT_MS]. zh-CN: 0: 不限时等待; 至多 [DebugCore.MAX_TARGET_WAIT_MS]. */
    val timeoutMs: Long = DebugCore.DEFAULT_WAIT_FOR_DEBUGGER_TIMEOUT_MS,
    val stopOnEntry: Boolean = false,
    val workingDirectory: String? = null,
)

/** The states of a "debug run" ([DebugWaitHandle]). zh-CN: "调试运行" 的状态 ([DebugWaitHandle]). */
enum class DebugWaitState(val isFinal: Boolean) {
    WAITING(false),

    /** A frontend attached and is setting its breakpoints. zh-CN: 前端已附加, 正在设置断点. */
    ATTACHED(false),

    /** The script runs: a frontend finished its configuration, or [DebugWaitHandle.runNow]. zh-CN: 脚本已运行: 前端完成配置, 或 [DebugWaitHandle.runNow]. */
    RELEASED(true),

    /** No frontend came in time: the script runs without one. zh-CN: 前端未按时到来: 脚本不带调试器运行. */
    TIMED_OUT(true),

    /** The script does not run. zh-CN: 脚本不运行. */
    CANCELLED(true),
}

/**
 * Where the debug core asks for the debugging service (set by the session controller of the plugin, P2.2): "debug run" calls
 * [acquire] while it waits, so that the plugin listens for frontends.
 * zh-CN: 调试核心请求调试服务的挂点 (由插件的会话控制器设置, P2.2): "调试运行" 等待期间调用 [acquire], 使插件监听前端.
 */
interface DebugServerHost {

    val isRunning: Boolean

    /** Keeps the service running until the result is closed; null when it cannot run. zh-CN: 在结果关闭之前保持服务运行; 无法运行时为 null. */
    fun acquire(reason: String): AutoCloseable?

}

/**
 * The debugging request an execution carries in its config ([org.autojs.autojs.execution.ExecutionConfig.debugRequest]) to
 * [DebugCore.startExecution] (through [DebugHooks.startExecution]); only the core creates one.
 * zh-CN: 执行在其配置中携带的调试请求 (经 [DebugHooks.startExecution] 交给 [DebugCore.startExecution]); 只由调试核心创建.
 */
class DebugStartRequest internal constructor(
    internal val core: DebugCore,
    internal val kind: Kind,
    internal val program: String? = null,
    internal val stopOnEntry: Boolean = false,
    internal val frontend: DebugFrontend? = null,
    internal val options: DebugAttachOptions = DebugAttachOptions(),
    internal val waitHandle: DebugWaitHandle? = null,
    /** The target of the execution that starts this child script (CHILD). zh-CN: 启动本子脚本的执行的目标 (CHILD). */
    internal val parent: DebugTarget? = null,
    /** The parent outside the core of this child script (CHILD, Q99 B). zh-CN: 本子脚本在核心之外的父方 (CHILD, Q99 B). */
    internal val externalParent: DebugExternalParent? = null,
) : ScriptDebugRequest {

    internal enum class Kind { LAUNCH, WAIT, CHILD }

    /**
     * The session of a launch, set while the execution starts: after [org.autojs.autojs.engine.ScriptEngineService.execute]
     * returns, null when the execution did not carry the request to the core (P1.9).
     * zh-CN: 启动的会话, 在执行启动过程中设置: [org.autojs.autojs.engine.ScriptEngineService.execute] 返回后读取, 执行没有把请求交给调试核心时为 null (P1.9).
     */
    @Volatile
    var session: DebugSession? = null
        internal set

}

/**
 * A start held by the core (P1.7): [run] starts the execution and returns the error when it could not, [cancel] ends it
 * without a start.
 * zh-CN: 由调试核心持有的启动 (P1.7): [run] 启动执行, 无法启动时返回错误; [cancel] 不启动即结束它.
 */
internal class DebugHeldStart(val run: () -> Throwable?, val cancel: () -> Unit)

/** Learns how the hold of a target changes ("debug run", P1.7). zh-CN: 获知目标持有状态的变化 ("调试运行", P1.7). */
internal interface DebugHoldListener {

    fun onAttached(target: DebugTarget) = Unit

    fun onDetached(target: DebugTarget) = Unit

    /** The held start runs (called before it does). zh-CN: 被持有的启动即将运行. */
    fun onReleased(target: DebugTarget) = Unit

    fun onClosed(target: DebugTarget) = Unit

}
