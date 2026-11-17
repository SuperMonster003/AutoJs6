package org.autojs.autojs.core.debug

/**
 * The role of a thread in a target (T47). Timers run on the looper of the thread that made them, so a timer callback belongs
 * to that thread and there is no role of its own for it. The text shown for a role is chosen by the frontend.
 * zh-CN: 线程在目标中的角色 (T47). 定时器运行在创建它的线程的 Looper 上, 因此定时器回调属于该线程, 不单设角色. 角色的显示文字由前端决定.
 */
enum class DebugThreadRole(val key: String) {
    /** The thread of the engine (the main script of a script that is not a UI script). zh-CN: 引擎线程 (非 UI 脚本的主脚本). */
    MAIN("main"),

    /** The main looper of the application: a UI script, `ui.run` / `ui.post`, widget callbacks. zh-CN: 应用主 Looper: UI 脚本, `ui.run` / `ui.post`, 控件回调. */
    UI("ui"),

    /** A thread of `threads.start` or of a thread pool of the script. zh-CN: `threads.start` 或脚本线程池的线程. */
    WORKER("worker"),

    /** Any other thread that runs code of the script: a Java thread the script made, an event or binder thread. zh-CN: 其他运行脚本代码的线程: 脚本创建的 Java 线程, 事件或 Binder 线程. */
    OTHER("thread"),
}

enum class DebugThreadState {
    RUNNING,

    /**
     * Asked to stop, but it has not reached a line yet: it waits in a native or Java call (`sleep`, I/O, an idle looper).
     * zh-CN: 已要求停下但尚未走到下一行: 正等在原生或 Java 调用里 (`sleep`, I/O, 空闲的 Looper).
     */
    RUNNING_BLOCKED,

    STOPPED,
}

data class DebugThreadInfo(
    val id: Int,
    val name: String,
    val javaName: String,
    val role: DebugThreadRole,
    val state: DebugThreadState,
    val stopReason: StopReason?,
    val sourceName: String?,
    val line: Int,
)

enum class StepKind {
    INTO,
    OVER,
    OUT,
}

/**
 * A thread of a [DebugTarget], from its first script code in the target until it leaves the Context bound to the target. Its
 * [id] stays the same for the same Java thread while the target lives (P1.2, T48).
 * zh-CN: [DebugTarget] 的一个线程, 从它首次运行该目标的脚本代码开始, 到它离开绑定该目标的 Context 为止. 在目标存续期间, 同一个 Java 线程的 [id] 不变 (P1.2, T48).
 */
class DebugThread internal constructor(val target: DebugTarget, val id: Int, val thread: Thread, val role: DebugThreadRole) {

    val name: String get() = "${target.threadNamePrefix}${thread.name} (${role.key})"

    // The frames of this thread, the innermost last. Only this thread changes it; others read it while the thread is stopped.
    // zh-CN: 本线程的帧, 最内层在最后. 只有本线程修改; 其他线程在它停下时读取.
    internal val frames = ArrayList<DebugStackFrame>()

    // Written under the lock of the target, read without it on the fast path of a line.
    // zh-CN: 在目标锁内写入, 行事件的快速路径不加锁读取.
    @Volatile
    internal var pending: PendingStop? = null
        set(value) {
            field = value
            attention = value != null || step != null
        }

    @Volatile
    internal var step: StepRequest? = null
        set(value) {
            field = value
            attention = value != null || pending != null
        }

    // Whether [pending] or [step] is set: the one read of the thread on the fast path of every line (P1.3). A field, not a
    // property, as a debuggable build calls getters without inlining them.
    // zh-CN: [pending] 或 [step] 是否已设置: 每一行的快速路径对线程只读这一项 (P1.3). 用字段而非属性, 因为可调试构建调用 getter 时不内联.
    @JvmField
    @Volatile
    internal var attention = false

    // Guarded by the lock of the target. zh-CN: 由目标锁保护.
    internal var stopped = false
    internal var stopReason: StopReason? = null
    internal var stopFrame: DebugStackFrame? = null
    internal var stopSourceName: String? = null
    internal var stopException: DebugExceptionDetails? = null
    internal var stopLine = -1
    internal var stopDepth = 0

    // When a stopped UI thread goes on by itself ([System.nanoTime]), 0 for never (P1.8). Guarded by the lock of the target.
    // zh-CN: 停下的界面线程自行继续的时刻 ([System.nanoTime]), 0 表示不自动继续 (P1.8). 由目标锁保护.
    internal var uiPauseDeadline = 0L

    @Volatile
    internal var exited = false

    // The writes data breakpoints saw since the last line event (3-Probe P10.2b, T227): this thread notes them during the
    // write and checks them at its next line event or when its last frame exits. Only this thread uses it.
    // zh-CN: 数据断点自上一个行事件以来遇到的写入 (3-Probe P10.2b, T227): 本线程在写入时记下, 在下一个行事件或最后一帧退出时检查. 只有本线程使用.
    @JvmField
    internal var dataWrites: DataWrites? = null

    // An exception of an internal source that stops when it leaves for user code (justMyCode, P1.4). Only this thread uses it.
    // zh-CN: 离开到用户代码时才停的内部源异常 (justMyCode, P1.4). 只有本线程使用.
    internal var deferredException: DeferredException? = null

    // Work of the frontend run by this thread while it is stopped (P1.5), guarded by the lock of the target.
    // zh-CN: 本线程停下期间替前端执行的工作 (P1.5), 由目标锁保护.
    internal val tasks = ArrayDeque<DebugTask<*>>()

    // The ids given out during the current stop, ended when it continues; frames keep one id per stop (P1.5). Guarded by the
    // lock of the target. zh-CN: 本次停下期间发出的 id, 继续时作废; 每次停下中同一帧只有一个 id (P1.5). 由目标锁保护.
    internal val handleIds = ArrayList<Int>()
    internal val frameIds = java.util.IdentityHashMap<DebugStackFrame, Int>()

    internal fun infoLocked() = DebugThreadInfo(
        id = id,
        name = name,
        javaName = thread.name,
        role = role,
        state = when {
            stopped -> DebugThreadState.STOPPED
            pending != null && pending != PendingStop.ENTRY -> DebugThreadState.RUNNING_BLOCKED
            else -> DebugThreadState.RUNNING
        },
        stopReason = if (stopped) stopReason else null,
        sourceName = if (stopped) stopSourceName else null,
        line = if (stopped) stopLine else -1,
    )

}

internal enum class PendingStop {
    /** Asked by [DebugSession.pause]: stops with [StopReason.PAUSE]. zh-CN: 由 [DebugSession.pause] 要求: 以 [StopReason.PAUSE] 停下. */
    PAUSE,

    /** Another thread stopped in the "pause all" mode: stops without an event. zh-CN: "全部暂停" 模式下另一线程已停下: 停下但不发事件. */
    FOLLOW,

    /**
     * stopOnEntry of a launch (P1.7): stops with [StopReason.ENTRY] at the first line of user code, passing over internal sources.
     * zh-CN: 启动的 stopOnEntry (P1.7): 在第一行用户代码处以 [StopReason.ENTRY] 停下, 越过内部源.
     */
    ENTRY,
}

/**
 * A step of [kind] from a stop at [depth] frames (P1.4): into stops at the next line, over at the next line at the same depth
 * or above, out at the next line above. The target applies justMyCode.
 * zh-CN: 从 [depth] 层帧处的停下开始的一次 [kind] 步进 (P1.4): 进入停在下一行, 跳过停在同层或更外层的下一行, 跳出停在更外层的下一行. justMyCode 由目标处理.
 */
internal class StepRequest(
    val kind: StepKind,
    val depth: Int,
    // Where the step started, as shown to the frontend (P1.6). zh-CN: 单步的起点, 即对前端显示的位置 (P1.6).
    val fromSourceName: String? = null,
    val fromLine: Int = -1,
) {

    fun reached(currentDepth: Int) = when (kind) {
        StepKind.INTO -> true
        StepKind.OVER -> currentDepth <= depth
        StepKind.OUT -> currentDepth < depth
    }

}
