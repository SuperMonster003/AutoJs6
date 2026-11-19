package org.autojs.autojs.ui.edit.debug

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.debug.BreakpointInfo
import org.autojs.autojs.core.debug.BreakpointRequest
import org.autojs.autojs.core.debug.ContinueReason
import org.autojs.autojs.core.debug.DataBreakpointHit
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointRequest
import org.autojs.autojs.core.debug.DataBreakpointTarget
import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvaluation
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugException
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugScopeInfo
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugStackPage
import org.autojs.autojs.core.debug.DebugStartRequest
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugVariable
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.core.debug.ExceptionFilter
import org.autojs.autojs.core.debug.OutputCategory
import org.autojs.autojs.core.debug.StepKind
import org.autojs.autojs.core.debug.StopReason
import org.autojs.autojs.runtime.api.modules.bootstrap.require.ScriptRequire
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * The debugger of the editor as a frontend of the debug core (3-Probe Debugger ROADMAP P1.9, D6): the script of the editor
 * starts held under this frontend ([prepare], [start]), with the breakpoints of the editor and a stop on every exception, as
 * the former debugger on Dim did. Breakpoints of child threads and timer callbacks stop like those of the main thread. The UI
 * thread is the thread of the editor itself, so a stop there goes on at once and is only told ([Listener.onUiThreadContinued],
 * 3-Probe Debugger Q111 B); to look into code on the UI thread, a remote debugger is the way.
 *
 * Since P8 it also serves the debug panel of the editor: threads, frames, scopes, variables (with paging and changes of
 * values), watches, breakpoints with conditions, hit counts and log points by source, and a pause. The text of a log point
 * goes to the global console (the log page of the app), as a line of `console.log` would. Since P10.2e it also sets the
 * data breakpoints of the panel ([dataBreakpointInfo], [setDataBreakpoints]) and tells what became of them
 * ([Listener.onDataBreakpointChanged], [Stop.dataBreakpoint]).
 *
 * The core tells the events on the thread of the script; this class reads frames, sources and values on a worker thread
 * and gives [Listener] and the callbacks the results on the main thread, so that no call of the editor waits for a stopped
 * script on the main thread. Results that concern a stop the script has left (the handles of the core end when a thread goes
 * on) are dropped.
 *
 * zh-CN: 编辑器调试器, 作为调试核心的一个前端 (3-Probe Debugger ROADMAP P1.9, D6): 编辑器的脚本在本前端控制下以持有状态启动 ([prepare], [start]),
 * 带编辑器的断点, 并在每个异常处停下, 与原先基于 Dim 的调试器一致. 子线程与定时器回调里的断点与主线程的一样会停下. 界面线程就是编辑器自身所在的线程,
 * 因此在那里的停下立即继续, 只做告知 ([Listener.onUiThreadContinued], 3-Probe Debugger Q111 B); 要查看界面线程上的代码, 请使用远程调试器.
 *
 * 自 P8 起它也服务于编辑器的调试面板: 线程, 帧, 作用域, 变量 (分页与改值), 监视, 按源下发的断点 (条件, 命中次数, 日志点) 与暂停. 日志点的文本写到全局控制台
 * (应用的日志页), 与 `console.log` 的一行相同. 自 P10.2e 起它也为面板设置数据断点 ([dataBreakpointInfo], [setDataBreakpoints]), 并告知其变化
 * ([Listener.onDataBreakpointChanged], [Stop.dataBreakpoint]).
 *
 * 调试核心在脚本线程上告知事件; 本类在工作线程上读取帧, 源与值, 再在主线程上把结果交给 [Listener] 与回调, 因此编辑器的任何调用都不会在主线程上等待已停下的脚本.
 * 涉及脚本已经离开的停顿的结果 (线程继续后调试核心的句柄作废) 被丢弃.
 */
class EditorDebugger(private val listener: Listener) : DebugFrontend {

    /** Told on the main thread. zh-CN: 在主线程上告知. */
    interface Listener {

        fun onStopped(stop: Stop)

        /**
         * The script runs again: a step or a resume of this debugger (told when asked, before the next stop), or the end of
         * the target.
         * zh-CN: 脚本重新运行: 本调试器的单步或继续 (在请求时告知, 先于下一次停顿), 或目标结束.
         */
        fun onContinued()

        /**
         * The UI thread stopped at [stop] (a breakpoint, a step, an exception or a `debugger` statement) and went on at once:
         * the editor runs on that thread, so it cannot stay stopped (Q111 B). Stops that come while one is still to be told
         * are told once, as the latest.
         * zh-CN: 界面线程在 [stop] 处停下 (断点, 单步, 异常或 `debugger` 语句) 并已立即继续: 编辑器运行在该线程上, 它不能保持停下 (Q111 B).
         * 前一次尚未告知时到来的停下合并为一次, 告知最近的那次.
         */
        fun onUiThreadContinued(stop: Stop)

        /** Threads started or ended (told once for a burst). zh-CN: 有线程开始或结束 (连续的变化合并告知一次). */
        fun onThreadsChanged() = Unit

        /** The state of the breakpoints of [source] changed ([breakpointInfos]). zh-CN: [source] 断点的状态有变化 ([breakpointInfos]). */
        fun onBreakpointsVerified(source: String) = Unit

        /** The target ended. zh-CN: 目标已结束. */
        fun onTargetExited() = Unit

        /**
         * The data breakpoint [info] no longer watches (P10.2e: the frame of the variable exited, the property was deleted, the
         * object was collected).
         * zh-CN: 数据断点 [info] 不再监视 (P10.2e: 变量所在的帧已退出, 属性被删除, 对象已被回收).
         */
        fun onDataBreakpointChanged(info: DataBreakpointInfo) = Unit

    }

    /** A stop to show. zh-CN: 一次要显示的停顿. */
    class Stop @JvmOverloads constructor(
        /** The normalized name of the source. zh-CN: 源的规范化名称. */
        val sourceName: String,
        /** 1-based. zh-CN: 从 1 开始. */
        val line: Int,
        /** The text of the source when the editor shows another source, else null. zh-CN: 编辑器显示的是另一个源时为该源的文本, 否则为 null. */
        val sourceText: String?,
        /** The description of the exception of an exception stop, else null. zh-CN: 异常停顿时为异常的描述, 否则为 null. */
        val message: String?,
        /** The thread that stopped, 0 when not known. zh-CN: 停下的线程, 未知时为 0. */
        val threadId: Int = 0,
        val reason: StopReason? = null,
        /** The error of a breakpoint condition that failed (the stop then counts as a hit). zh-CN: 断点条件求值出错时的错误 (此时按命中停下). */
        val conditionError: String? = null,
        /** The frame shown first (the innermost), 0 when not known. zh-CN: 首先显示的帧 (最内层), 未知时为 0. */
        val frameId: Int = 0,
        /**
         * Set when data breakpoints were hit (P10.2e): the location written, its new value and the line of the write; the
         * stop is at the line after it and its [reason] is still a breakpoint.
         * zh-CN: 命中数据断点时不为 null (P10.2e): 被写入的位置, 新值与写入所在的行; 停在其下一句, [reason] 仍为断点.
         */
        val dataBreakpoint: DataBreakpointHit? = null,
    )

    /** A result of [evaluate], on the main thread. zh-CN: [evaluate] 的结果, 在主线程上给出. */
    fun interface ResultCallback {
        fun onResult(result: String?)
    }

    /** A result or its error, on the main thread. zh-CN: 结果或其错误, 在主线程上给出. */
    fun interface Callback<T> {
        fun onResult(value: T?, error: String?)
    }

    override val label: String get() = LABEL

    private val main = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "editor-debugger").apply { isDaemon = true }
    }

    // The breakpoint requests by source and the last state the core gave for them.
    // zh-CN: 按源的断点请求, 以及调试核心对它们给出的最新状态.
    private val requests = ConcurrentHashMap<String, List<BreakpointRequest>>()
    private val infos = ConcurrentHashMap<String, List<BreakpointInfo>>()

    // What went to the core for each source and what it answered, in the lines of the run (T285).
    // zh-CN: 每个源发给调试核心的内容及其答复, 用运行文本的行号 (T285).
    private val sent = ConcurrentHashMap<String, List<BreakpointRequest>>()
    private val answered = ConcurrentHashMap<String, List<BreakpointInfo>>()

    /**
     * The lines of the text the run started with against the lines of the document as it is edited during the run (P8.5, E4,
     * T285): the requests, infos, stops and frames of the started source this class gives and takes are in the lines of the
     * editor, the core keeps the lines of the run. Null: the same lines.
     * zh-CN: 运行开始时的文本行与运行期间被编辑的文档行之间的对应 (P8.5, E4, T285): 本类收发的所启动源的请求, 状态, 停顿与帧都用编辑器的行号,
     * 调试核心保持运行文本的行号. 为 null 时两者相同.
     */
    @Volatile
    var runLines: EditorRunLines? = null

    @Volatile
    private var lease: AutoCloseable? = null

    @Volatile
    private var session: DebugSession? = null

    @Volatile
    private var stoppedThreadId: Int? = null

    // The thread and frame the panel shows (steps and evaluations use them); the stopped thread and its top frame by default.
    // zh-CN: 面板所显示的线程与帧 (单步与求值使用它们); 默认为停下的线程及其顶层帧.
    @Volatile
    private var selectedThreadId: Int? = null

    @Volatile
    private var frameId: Int? = null

    @Volatile
    private var initialSource: String? = null

    // Counts stops and continues: a result asked for under another count concerns handles that ended.
    // zh-CN: 对停顿与继续计数: 在另一计数下请求的结果涉及已作废的句柄.
    private val generation = AtomicInteger()

    // The latest stop of the UI thread still to be told; one message to the main thread at a time (Q111 B).
    // zh-CN: 尚未告知的最近一次界面线程停下; 同一时间只向主线程投递一条消息 (Q111 B).
    private val uiThreadStop = AtomicReference<Stop?>()

    private val threadsChangePending = AtomicBoolean()

    /** The normalized name of the source the editor shows. zh-CN: 编辑器所显示源的规范化名称. */
    @Volatile
    var currentSource: String? = null
        private set

    /** The normalized name of the started source. zh-CN: 所启动源的规范化名称. */
    val startedSource: String? get() = initialSource

    /** A session controls the target. zh-CN: 有会话控制目标. */
    val isAttached: Boolean get() = session?.isActive == true

    /** The editor shows a source other than the one it started. zh-CN: 编辑器显示的源不是它启动的那一个. */
    val isSourceChanged: Boolean get() = currentSource != initialSource

    /** The thread a step goes to, null while nothing is stopped. zh-CN: 单步作用的线程, 没有停下时为 null. */
    val selectedThread: Int? get() = selectedThreadId ?: stoppedThreadId

    /** The frame evaluations use, null for the top frame of the stopped thread. zh-CN: 求值所用的帧, 为 null 时用停下线程的顶层帧. */
    val selectedFrame: Int? get() = frameId

    /** The count of stops and continues so far (see [Callback]). zh-CN: 目前为止停顿与继续的计数 (见 [Callback]). */
    val stopGeneration: Int get() = generation.get()

    /** Only user code (D20); the panel may turn it off for this session. zh-CN: 只调试用户代码 (D20); 面板可为本次会话关闭. */
    var justMyCode: Boolean
        get() = session?.justMyCode ?: OPTIONS.justMyCode
        set(value) {
            val session = session ?: return
            submit { session.justMyCode = value }
        }

    /**
     * Turns debugging on for this debugger (a lease of the core until [detach]) and returns the request to put into the
     * config of the execution of [program]; [DebugCore.launchRequest] fails while debugging cannot start.
     * zh-CN: 为本调试器开启调试 (持有调试核心的租约直到 [detach]), 返回要放进 [program] 执行配置的请求; 无法开始调试时 [DebugCore.launchRequest] 抛出异常.
     */
    fun prepare(program: String?): DebugStartRequest {
        val core = DebugCore.instance
        val lease = core.enableDebugging()
        this.lease = lease
        return try {
            core.launchRequest(this, OPTIONS, stopOnEntry = false, program = program)
        } catch (e: Throwable) {
            closeLease()
            throw e
        }
    }

    /**
     * Sets the breakpoints [lines] (1-based) of the started source and the stop on exceptions, then lets the held execution
     * run. False when the execution did not take the request (it then runs without this debugger).
     * zh-CN: 设置所启动源的断点 [lines] (从 1 开始) 与异常停顿, 然后放行被持有的执行. 执行没有接受请求时为 false (此时它不带本调试器运行).
     */
    fun start(request: DebugStartRequest, lines: Collection<Int>): Boolean {
        val source = request.session?.target?.sourceName ?: return start(request, emptyMap())
        return start(request, mapOf(source to lines.sorted().map { BreakpointRequest(it) }))
    }

    /**
     * Like [start] with lines, with the breakpoint requests of every source in [breakpoints] (sources not loaded yet are
     * checked when they load; P8.4).
     * zh-CN: 与带行号的 [start] 相同, 但带 [breakpoints] 中每个源的断点请求 (尚未加载的源在加载时校验; P8.4).
     */
    fun start(request: DebugStartRequest, breakpoints: Map<String, List<BreakpointRequest>>): Boolean {
        val session = request.session ?: return false
        this.session = session
        val source = session.target.sourceName
        initialSource = source
        currentSource = source
        try {
            breakpoints.forEach { (name, list) ->
                val key = DebugSourceNames.normalize(name)
                requests[key] = list
                infos[key] = send(session, key, list)
            }
            session.setExceptionBreakpoints(setOf(ExceptionFilter.ALL))
        } catch (e: Exception) {
            Log.w(TAG, "configure: ${e.javaClass.simpleName}")
        }
        return try {
            session.configurationDone()
            true
        } catch (e: Exception) {
            // The target ended before it ran. zh-CN: 目标在运行之前已结束.
            Log.w(TAG, "configurationDone: ${e.javaClass.simpleName}")
            false
        }
    }

    /** Adds or removes the breakpoint at [line] (1-based) of the source the editor shows. zh-CN: 在编辑器所显示源的第 [line] 行 (从 1 开始) 添加或移除断点. */
    fun setBreakpoint(line: Int, enabled: Boolean) {
        val source = currentSource ?: return
        val current = requests[source].orEmpty().filter { it.line != line }
        setBreakpoints(source, if (enabled) current + BreakpointRequest(line) else current)
    }

    /** Removes the breakpoints of the source the editor shows. zh-CN: 移除编辑器所显示源的断点. */
    fun clearBreakpoints() {
        val source = currentSource ?: return
        setBreakpoints(source, emptyList())
    }

    /**
     * Replaces the breakpoints of [source] by [list] (P8.4); the state the core gives comes with
     * [Listener.onBreakpointsVerified].
     * zh-CN: 以 [list] 替换 [source] 的断点 (P8.4); 调试核心给出的状态经 [Listener.onBreakpointsVerified] 告知.
     */
    fun setBreakpoints(source: String, list: List<BreakpointRequest>) {
        val key = DebugSourceNames.normalize(source)
        val sorted = list.sortedBy { it.line }
        requests[key] = sorted
        val session = session ?: return
        submit {
            infos[key] = send(session, key, sorted)
            main.post { listener.onBreakpointsVerified(key) }
        }
    }

    // Sends the requests of [key] (in the lines of the editor) to the core and gives the infos in the lines of the editor, in
    // the order of the requests (T285). A line that came in after the run started is not sent: its info says so. The same
    // lines as last time are not sent again (the hit counts of the core stay).
    // zh-CN: 把 [key] 的请求 (编辑器行号) 发给调试核心, 并以编辑器行号, 按请求的顺序给出状态 (T285). 运行开始后新增的行不发送, 其状态写明这一点.
    // 与上次相同的行不再重发 (调试核心的命中计数保持).
    private fun send(session: DebugSession, key: String, list: List<BreakpointRequest>): List<BreakpointInfo> {
        val lines = runLines?.takeIf { key == startedKey() } ?: return session.setBreakpoints(key, list)
        val toRun = list.map { it.copy(line = lines.runLine(it.line)) }
        val coreList = toRun.filter { it.line > 0 }
        val coreInfos = if (sent[key] == coreList) answered[key].orEmpty() else session.setBreakpoints(key, coreList).also {
            sent[key] = coreList
            answered[key] = it
        }
        var at = 0
        return list.mapIndexed { index, request ->
            if (toRun[index].line <= 0) {
                BreakpointInfo(UNSENT_ID, key, request.line, request.line, verified = false)
            } else {
                val info = coreInfos.getOrNull(at++) ?: BreakpointInfo(UNSENT_ID, key, request.line, request.line, verified = false)
                if (info.id == UNSENT_ID) info else info.copy(requestedLine = request.line, line = lines.editorLine(info.line))
            }
        }
    }

    private fun startedKey() = initialSource?.let(DebugSourceNames::normalize)

    // A line of the core in [source] as a line of the editor (T285). zh-CN: 调试核心在 [source] 中的行号换成编辑器的行号 (T285).
    private fun editorLine(source: String?, line: Int): Int {
        val lines = runLines ?: return line
        if (source == null || line <= 0 || DebugSourceNames.normalize(source) != startedKey()) return line
        return lines.editorLine(line)
    }

    /** The state the core gave for the breakpoints of [source], in the order of the requests. zh-CN: 调试核心对 [source] 断点给出的状态, 顺序同请求. */
    fun breakpointInfos(source: String): List<BreakpointInfo> = infos[DebugSourceNames.normalize(source)].orEmpty()

    /** The requests of [source] as last sent. zh-CN: [source] 最近一次下发的请求. */
    fun breakpointRequests(source: String): List<BreakpointRequest> = requests[DebugSourceNames.normalize(source)].orEmpty()

    fun stepOver() = step(StepKind.OVER)

    fun stepInto() = step(StepKind.INTO)

    fun stepOut() = step(StepKind.OUT)

    private fun step(kind: StepKind) {
        val session = session ?: return
        val threadId = selectedThread ?: return
        continued()
        submit { session.step(threadId, kind) }
    }

    fun resume() {
        val session = session ?: return
        continued()
        submit { session.resume() }
    }

    /** Asks [threadId] (all threads in the "pause all" mode, D8) to stop at its next line. zh-CN: 要求 [threadId] ("全部暂停" 模式下为全部线程, D8) 在下一行停下. */
    fun pause(threadId: Int?) {
        val session = session ?: return
        submit { session.pause(threadId) }
    }

    // The state of a step or a resume changes when it is asked, not when the core tells Continued: that event comes on the
    // thread that asked, and may come after the next Stopped of the script thread.
    // zh-CN: 单步或继续的状态在请求时改变, 而不是在调试核心告知 Continued 时: 该事件在发起请求的线程上告知, 可能晚于脚本线程的下一次 Stopped.
    private fun continued() {
        generation.incrementAndGet()
        stoppedThreadId = null
        selectedThreadId = null
        frameId = null
        main.post { listener.onContinued() }
    }

    /**
     * Shows [threadId] and its frame [frameId] (P8.3): steps go to that thread, evaluations run in that frame.
     * zh-CN: 显示 [threadId] 及其帧 [frameId] (P8.3): 单步作用于该线程, 求值在该帧中进行.
     */
    fun select(threadId: Int, frameId: Int?) {
        selectedThreadId = threadId
        this.frameId = frameId
    }

    /**
     * Evaluates [expression] in the top frame of the stopped thread and gives the value, or the message of the error, to
     * [callback] on the main thread; null when nothing is stopped.
     * zh-CN: 在已停线程的栈顶帧中对 [expression] 求值, 在主线程上把值或错误消息交给 [callback]; 没有停下的线程时为 null.
     */
    fun evaluate(expression: String?, context: EvaluateContext, callback: ResultCallback) {
        val session = session
        if (expression.isNullOrBlank() || session == null || stoppedThreadId == null && selectedThreadId == null) {
            main.post { callback.onResult(null) }
            return
        }
        val frame = frameId
        submit {
            val result = try {
                session.evaluate(expression, frame, context).result
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
            main.post { callback.onResult(result) }
        }
    }

    /**
     * Evaluates [expression] in the selected frame with the whole result (expandable; P8.2).
     * zh-CN: 在所选帧中对 [expression] 求值, 给出完整结果 (可展开; P8.2).
     */
    fun evaluateValue(expression: String, context: EvaluateContext, callback: Callback<DebugEvaluation>) {
        val frame = frameId
        call(callback) { session -> session.evaluate(expression, frame, context) }
    }

    /** The threads of the target (P8.3). zh-CN: 目标的线程 (P8.3). */
    fun threads(callback: Callback<List<DebugThreadInfo>>) = call(callback, stale = false) { it.threads() }

    /** The frames of the stopped [threadId] (P8.3). zh-CN: 已停下的 [threadId] 的帧 (P8.3). */
    fun frames(threadId: Int, callback: Callback<DebugStackPage>) = call(callback) { session ->
        session.stackFrames(threadId).let { page ->
            if (runLines == null) page else page.copy(frames = page.frames.map { it.copy(line = editorLine(it.sourceName, it.line)) })
        }
    }

    /** The scopes of [frameId] (P8.2). zh-CN: [frameId] 的作用域 (P8.2). */
    fun scopes(frameId: Int, callback: Callback<List<DebugScopeInfo>>) = call(callback) { it.scopes(frameId) }

    /** The children [load] asks for (P8.2). zh-CN: [load] 所要的子项 (P8.2). */
    fun variables(load: DebugTreeLoad, callback: Callback<List<DebugVariable>>) =
        call(callback) { it.variables(load.reference, load.filter, load.start, load.count) }

    /** Sets [name] of [reference] to the value of the expression [value] (P8.2). zh-CN: 把 [reference] 的 [name] 设为表达式 [value] 的值 (P8.2). */
    fun setVariable(reference: Int, name: String, value: String, callback: Callback<DebugVariable>) =
        call(callback) { it.setVariable(reference, name, value) }

    /**
     * Whether child [name] of [reference] (a scope or a value of the variable tree) can be watched for writes (P10.2e): its
     * dataId, or why not. Like [variables], it reads the stopped thread, so a result asked for before the latest stop or
     * continue is dropped.
     * zh-CN: [reference] (变量树中的作用域或值) 的子项 [name] 能否被监视写入 (P10.2e): 其 dataId, 或不能的原因. 与 [variables] 相同, 它读取已停下的线程,
     * 因此在最近一次停顿或继续之前请求的结果被丢弃.
     */
    fun dataBreakpointInfo(reference: Int, name: String, callback: Callback<DataBreakpointTarget>) =
        call(callback) { it.dataBreakpointInfo(reference, name) }

    /**
     * Replaces the data breakpoints of the session by [requests] (P10.2e) and gives their state in the same order. A dataId
     * holds for the whole session, so the result is not dropped when the script went on meanwhile; the caller keeps only the
     * answer of its latest table.
     * zh-CN: 以 [requests] 替换会话的数据断点 (P10.2e), 并按相同顺序给出其状态. dataId 在整个会话内有效, 因此脚本在此期间继续运行时结果也不丢弃;
     * 调用方只采用其最新一张表的答复.
     */
    fun setDataBreakpoints(requests: List<DataBreakpointRequest>, callback: Callback<List<DataBreakpointInfo>>) =
        call(callback, stale = false) { it.setDataBreakpoints(requests) }

    /**
     * The text of [source] as the core has it (P8.3, a frame of another file); null on failure.
     * zh-CN: 调试核心所持有的 [source] 文本 (P8.3, 其他文件的帧); 失败时为 null.
     */
    fun sourceText(source: String, callback: Callback<String>) = call(callback, stale = false) { shownText(it.sourceContent(source).content) }

    /** The editor now shows [source]. zh-CN: 编辑器现在显示 [source]. */
    fun showing(source: String) {
        currentSource = source
    }

    // Runs [block] with the session on the worker and gives its result on the main thread; with [stale], a result asked for
    // before the latest stop or continue is dropped.
    // zh-CN: 在工作线程上以会话运行 [block], 并在主线程上给出结果; [stale] 时, 在最近一次停顿或继续之前请求的结果被丢弃.
    private fun <T> call(callback: Callback<T>, stale: Boolean = true, block: (DebugSession) -> T) {
        val session = session
        if (session == null) {
            main.post { callback.onResult(null, DETACHED) }
            return
        }
        val asked = generation.get()
        submit {
            val (value, error) = try {
                block(session) to null
            } catch (e: DebugException) {
                null to (e.message ?: e.error.code)
            } catch (e: RuntimeException) {
                null to (e.message ?: e.javaClass.simpleName)
            }
            main.post {
                if (!stale || asked == generation.get()) callback.onResult(value, error)
            }
        }
    }

    /** Ends the session (the script goes on without a debugger) and the lease. zh-CN: 结束会话 (脚本不带调试器继续运行) 与租约. */
    fun detach() {
        val session = session
        this.session = null
        stoppedThreadId = null
        selectedThreadId = null
        frameId = null
        generation.incrementAndGet()
        if (session != null) {
            try {
                if (session.isActive) session.detach()
            } catch (e: Exception) {
                Log.w(TAG, "detach: ${e.javaClass.simpleName}")
            }
        }
        closeLease()
        worker.shutdown()
    }

    private fun closeLease() {
        val lease = lease ?: return
        this.lease = null
        lease.close()
    }

    override fun onEvent(event: DebugEvent) {
        when (event) {
            // The core lets a stop of the UI thread go on at once (keepUiThreadRunning, Q111 B): only told, on the main thread
            // after the code of the UI thread returns.
            // zh-CN: 调试核心让界面线程的停下立即继续 (keepUiThreadRunning, Q111 B): 只做告知, 在界面线程的代码返回后于主线程上告知.
            is DebugEvent.Stopped -> if (event.uiThread) uiThreadContinued(event) else {
                generation.incrementAndGet()
                stoppedThreadId = event.threadId
                selectedThreadId = event.threadId
                frameId = null
                submit { showStop(event) }
            }
            // Continued of a request of this debugger was told when asked (see [continued]); the one that follows a stop of
            // the UI thread (ui_thread_kept_running since Q143 B) concerns no thread this debugger shows.
            // zh-CN: 本调试器请求引起的 Continued 已在请求时告知 (见 [continued]); 界面线程停下之后的 Continued (自 Q143 B 起原因为 ui_thread_kept_running)
            // 不涉及本调试器显示的线程.
            is DebugEvent.Continued -> if (event.reason != ContinueReason.REQUEST) submit {
                if (stoppedThreadId == event.threadId || event.allThreadsContinued) {
                    generation.incrementAndGet()
                    stoppedThreadId = null
                    selectedThreadId = null
                    frameId = null
                    main.post { listener.onContinued() }
                }
            }
            is DebugEvent.TargetExited -> submit {
                generation.incrementAndGet()
                stoppedThreadId = null
                selectedThreadId = null
                frameId = null
                main.post {
                    listener.onContinued()
                    listener.onTargetExited()
                }
            }
            is DebugEvent.ThreadStarted, is DebugEvent.ThreadExited -> threadsChanged()
            is DebugEvent.BreakpointChanged -> breakpointChanged(event.breakpoint)
            // A data breakpoint no longer watches (P10.2e); told before the stop that follows it. zh-CN: 数据断点不再监视 (P10.2e); 先于随后的停顿告知.
            is DebugEvent.DataBreakpointChanged -> main.post { listener.onDataBreakpointChanged(event.breakpoint) }
            // The text of a log point goes where `console.log` goes (the log page), the line as written (P8.4).
            // zh-CN: 日志点的文本去往 `console.log` 所去之处 (日志页), 原样一行 (P8.4).
            is DebugEvent.Output -> if (event.category == OutputCategory.LOGPOINT) {
                try {
                    AutoJs.instance.globalConsole.println(Log.DEBUG, event.text)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "log point: ${e.javaClass.simpleName}")
                }
            }
            else -> Unit
        }
    }

    private fun threadsChanged() {
        if (!threadsChangePending.compareAndSet(false, true)) return
        main.postDelayed({
            threadsChangePending.set(false)
            listener.onThreadsChanged()
        }, THREADS_CHANGE_DELAY_MS)
    }

    private fun breakpointChanged(info: BreakpointInfo) {
        val key = info.sourceName
        val list = infos[key] ?: return
        val at = list.indexOfFirst { it.id == info.id }
        if (at < 0) return
        answered[key]?.let { core -> answered[key] = core.map { if (it.id == info.id) info else it } }
        val shown = info.copy(requestedLine = list[at].requestedLine, line = editorLine(key, info.line))
        infos[key] = list.toMutableList().also { it[at] = shown }
        main.post { listener.onBreakpointsVerified(key) }
    }

    private fun uiThreadContinued(event: DebugEvent.Stopped) {
        val message = event.exception?.description?.takeIf { event.reason == StopReason.EXCEPTION }
        if (uiThreadStop.getAndSet(Stop(event.sourceName, editorLine(event.sourceName, event.line), null, message, event.threadId, event.reason)) != null) return
        main.post { uiThreadStop.getAndSet(null)?.let(listener::onUiThreadContinued) }
    }

    private fun showStop(event: DebugEvent.Stopped) {
        val session = session ?: return
        if (stoppedThreadId != event.threadId) return
        val asked = generation.get()
        val top = try {
            session.stackFrames(event.threadId, 0, 1).frames.firstOrNull()?.id
        } catch (e: Exception) {
            null
        }
        if (asked == generation.get()) frameId = top
        val source = event.sourceName
        val text = if (source == currentSource) null else try {
            shownText(session.sourceContent(source).content)
        } catch (e: Exception) {
            Log.w(TAG, "source content: ${e.javaClass.simpleName}")
            null
        }
        if (text != null) currentSource = source
        val message = event.exception?.description?.takeIf { event.reason == StopReason.EXCEPTION }
        val hit = event.dataBreakpoint?.let { it.copy(line = editorLine(it.sourceName, it.line)) }
        val stop = Stop(source, editorLine(source, event.line), text, message, event.threadId, event.reason, event.conditionError, top ?: 0, hit)
        main.post { if (asked == generation.get()) listener.onStopped(stop) }
    }

    private fun submit(task: () -> Unit) {
        try {
            worker.execute {
                try {
                    task()
                } catch (e: Exception) {
                    Log.w(TAG, "${e.javaClass.simpleName}: ${e.message}")
                }
            }
        } catch (_: RejectedExecutionException) {
            // Detached. zh-CN: 已分离.
        }
    }

    companion object {

        private const val TAG = "EditorDebugger"

        /**
         * The id of the info of a breakpoint on a line that came in after the run started (not sent; T285).
         * zh-CN: 运行开始后新增的行上的断点的状态 id (未发送; T285).
         */
        const val UNSENT_ID = -1

        /**
         * The text the editor shows for [content] of a source: a module that `require` ran, without the function wrapper of
         * [ScriptRequire] (the wrapper shares the first line, so the line numbers stay those of the file).
         * zh-CN: 编辑器为源的 [content] 显示的文本: 经 `require` 运行的模块去掉 [ScriptRequire] 的函数包装 (包装与第一行同行, 行号仍与文件一致).
         */
        internal fun shownText(content: String): String {
            val head = ScriptRequire.WRAPPER_HEAD
            val tail = ScriptRequire.WRAPPER_TAIL
            return if (content.length >= head.length + tail.length && content.startsWith(head) && content.endsWith(tail)) {
                content.substring(head.length, content.length - tail.length)
            } else content
        }

        private const val DETACHED = "detached"

        private const val THREADS_CHANGE_DELAY_MS = 150L

        /** The label of this frontend, the controller of its targets. zh-CN: 本前端的标签, 即其目标的控制方. */
        const val LABEL = DebugFrontend.EDITOR_LABEL

        // Only the execution of the editor, as before (child scripts run without it). The UI thread, which is the thread of the
        // editor, never stays stopped: its stops go on at once and it does not follow other threads (Q111 B; the remote
        // frontends keep the 60 s of D9). The other options are the defaults of the core: all threads stop (D8), just my code (D20).
        // zh-CN: 只调试编辑器的执行, 与原先一致 (子脚本不带它运行). 界面线程即编辑器所在的线程, 从不保持停下: 它的停下立即继续, 也不跟随其他线程 (Q111 B;
        // 远程前端仍按 D9 的 60 秒). 其他选项沿用调试核心的默认值: 全部线程停下 (D8), 仅我的代码 (D20).
        private val OPTIONS = DebugAttachOptions(debugChildScripts = false, keepUiThreadRunning = true)

        /**
         * The label of the frontend that controls an execution of the script at [path] other than this debugger, or null.
         * zh-CN: 控制路径为 [path] 的脚本某次执行的其他前端的标签 (不是本调试器), 没有时为 null.
         */
        @JvmStatic
        fun remoteController(path: String?): String? {
            if (path.isNullOrEmpty()) return null
            val name = DebugSourceNames.normalize(path)
            return DebugCore.instance.targets().firstNotNullOfOrNull { target ->
                target.controllerLabel?.takeIf { !target.isClosed && target.sourceName == name && it != LABEL }
            }
        }
    }

}
