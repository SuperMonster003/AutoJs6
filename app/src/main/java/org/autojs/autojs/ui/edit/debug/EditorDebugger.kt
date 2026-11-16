package org.autojs.autojs.ui.edit.debug

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.autojs.autojs.core.debug.BreakpointRequest
import org.autojs.autojs.core.debug.ContinueReason
import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugStartRequest
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.core.debug.ExceptionFilter
import org.autojs.autojs.core.debug.StepKind
import org.autojs.autojs.core.debug.StopReason
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicReference

/**
 * The debugger of the editor as a frontend of the debug core (3-Probe Debugger ROADMAP P1.9, D6): the script of the editor
 * starts held under this frontend ([prepare], [start]), with the breakpoints of the editor and a stop on every exception, as
 * the former debugger on Dim did. Breakpoints of child threads and timer callbacks stop like those of the main thread. The UI
 * thread is the thread of the editor itself, so a stop there goes on at once and is only told ([Listener.onUiThreadContinued],
 * 3-Probe Debugger Q111 B); to look into code on the UI thread, a remote debugger is the way.
 *
 * The core tells the events on the thread of the script; this class reads frames, sources and values on a worker thread
 * and gives [Listener] the results on the main thread, so that no call of the editor waits for a stopped script on the main
 * thread.
 *
 * zh-CN: 编辑器调试器, 作为调试核心的一个前端 (3-Probe Debugger ROADMAP P1.9, D6): 编辑器的脚本在本前端控制下以持有状态启动 ([prepare], [start]),
 * 带编辑器的断点, 并在每个异常处停下, 与原先基于 Dim 的调试器一致. 子线程与定时器回调里的断点与主线程的一样会停下. 界面线程就是编辑器自身所在的线程,
 * 因此在那里的停下立即继续, 只做告知 ([Listener.onUiThreadContinued], 3-Probe Debugger Q111 B); 要查看界面线程上的代码, 请使用远程调试器.
 *
 * 调试核心在脚本线程上告知事件; 本类在工作线程上读取帧, 源与值, 再在主线程上把结果交给 [Listener], 因此编辑器的任何调用都不会在主线程上等待已停下的脚本.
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

    }

    /** A stop to show. zh-CN: 一次要显示的停顿. */
    class Stop(
        /** The normalized name of the source. zh-CN: 源的规范化名称. */
        val sourceName: String,
        /** 1-based. zh-CN: 从 1 开始. */
        val line: Int,
        /** The text of the source when the editor shows another source, else null. zh-CN: 编辑器显示的是另一个源时为该源的文本, 否则为 null. */
        val sourceText: String?,
        /** The description of the exception of an exception stop, else null. zh-CN: 异常停顿时为异常的描述, 否则为 null. */
        val message: String?,
    )

    /** A result of [evaluate], on the main thread. zh-CN: [evaluate] 的结果, 在主线程上给出. */
    fun interface ResultCallback {
        fun onResult(result: String?)
    }

    override val label: String get() = LABEL

    private val main = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "editor-debugger").apply { isDaemon = true }
    }

    private val breakpoints = ConcurrentHashMap<String, MutableSet<Int>>()

    @Volatile
    private var lease: AutoCloseable? = null

    @Volatile
    private var session: DebugSession? = null

    @Volatile
    private var stoppedThreadId: Int? = null

    @Volatile
    private var frameId: Int? = null

    @Volatile
    private var initialSource: String? = null

    // The latest stop of the UI thread still to be told; one message to the main thread at a time (Q111 B).
    // zh-CN: 尚未告知的最近一次界面线程停下; 同一时间只向主线程投递一条消息 (Q111 B).
    private val uiThreadStop = AtomicReference<Stop?>()

    /** The normalized name of the source the editor shows. zh-CN: 编辑器所显示源的规范化名称. */
    @Volatile
    var currentSource: String? = null
        private set

    /** A session controls the target. zh-CN: 有会话控制目标. */
    val isAttached: Boolean get() = session?.isActive == true

    /** The editor shows a source other than the one it started. zh-CN: 编辑器显示的源不是它启动的那一个. */
    val isSourceChanged: Boolean get() = currentSource != initialSource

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
        val session = request.session ?: return false
        this.session = session
        val source = session.target.sourceName
        initialSource = source
        currentSource = source
        breakpoints[source] = lines.toCollection(ConcurrentHashMap.newKeySet())
        try {
            session.setBreakpoints(source, lines.sorted().map { BreakpointRequest(it) })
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
        val lines = breakpoints.getOrPut(source) { ConcurrentHashMap.newKeySet() }
        if (enabled) lines += line else lines -= line
        sendBreakpoints(source, lines)
    }

    /** Removes the breakpoints of the source the editor shows. zh-CN: 移除编辑器所显示源的断点. */
    fun clearBreakpoints() {
        val source = currentSource ?: return
        val lines = breakpoints[source] ?: return
        lines.clear()
        sendBreakpoints(source, lines)
    }

    private fun sendBreakpoints(source: String, lines: Set<Int>) {
        val session = session ?: return
        val requests = lines.sorted().map { BreakpointRequest(it) }
        submit { session.setBreakpoints(source, requests) }
    }

    fun stepOver() = step(StepKind.OVER)

    fun stepInto() = step(StepKind.INTO)

    fun stepOut() = step(StepKind.OUT)

    private fun step(kind: StepKind) {
        val session = session ?: return
        val threadId = stoppedThreadId ?: return
        continued()
        submit { session.step(threadId, kind) }
    }

    fun resume() {
        val session = session ?: return
        continued()
        submit { session.resume() }
    }

    // The state of a step or a resume changes when it is asked, not when the core tells Continued: that event comes on the
    // thread that asked, and may come after the next Stopped of the script thread.
    // zh-CN: 单步或继续的状态在请求时改变, 而不是在调试核心告知 Continued 时: 该事件在发起请求的线程上告知, 可能晚于脚本线程的下一次 Stopped.
    private fun continued() {
        stoppedThreadId = null
        frameId = null
        main.post { listener.onContinued() }
    }

    /**
     * Evaluates [expression] in the top frame of the stopped thread and gives the value, or the message of the error, to
     * [callback] on the main thread; null when nothing is stopped.
     * zh-CN: 在已停线程的栈顶帧中对 [expression] 求值, 在主线程上把值或错误消息交给 [callback]; 没有停下的线程时为 null.
     */
    fun evaluate(expression: String?, context: EvaluateContext, callback: ResultCallback) {
        val session = session
        if (expression.isNullOrBlank() || session == null || stoppedThreadId == null) {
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

    /** Ends the session (the script goes on without a debugger) and the lease. zh-CN: 结束会话 (脚本不带调试器继续运行) 与租约. */
    fun detach() {
        val session = session
        this.session = null
        stoppedThreadId = null
        frameId = null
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
                stoppedThreadId = event.threadId
                frameId = null
                submit { showStop(event) }
            }
            // Continued of a request of this debugger was told when asked (see [continued]); the one that follows a stop of
            // the UI thread (ui_thread_kept_running since Q143 B) concerns no thread this debugger shows.
            // zh-CN: 本调试器请求引起的 Continued 已在请求时告知 (见 [continued]); 界面线程停下之后的 Continued (自 Q143 B 起原因为 ui_thread_kept_running)
            // 不涉及本调试器显示的线程.
            is DebugEvent.Continued -> if (event.reason != ContinueReason.REQUEST) submit {
                if (stoppedThreadId == event.threadId || event.allThreadsContinued) {
                    stoppedThreadId = null
                    frameId = null
                    main.post { listener.onContinued() }
                }
            }
            is DebugEvent.TargetExited -> submit {
                stoppedThreadId = null
                frameId = null
                main.post { listener.onContinued() }
            }
            else -> Unit
        }
    }

    private fun uiThreadContinued(event: DebugEvent.Stopped) {
        val message = event.exception?.description?.takeIf { event.reason == StopReason.EXCEPTION }
        if (uiThreadStop.getAndSet(Stop(event.sourceName, event.line, null, message)) != null) return
        main.post { uiThreadStop.getAndSet(null)?.let(listener::onUiThreadContinued) }
    }

    private fun showStop(event: DebugEvent.Stopped) {
        val session = session ?: return
        if (stoppedThreadId != event.threadId) return
        frameId = try {
            session.stackFrames(event.threadId, 0, 1).frames.firstOrNull()?.id
        } catch (e: Exception) {
            null
        }
        val source = event.sourceName
        val text = if (source == currentSource) null else try {
            session.sourceContent(source).content
        } catch (e: Exception) {
            Log.w(TAG, "source content: ${e.javaClass.simpleName}")
            null
        }
        if (text != null) currentSource = source
        val message = event.exception?.description?.takeIf { event.reason == StopReason.EXCEPTION }
        val stop = Stop(source, event.line, text, message)
        main.post { listener.onStopped(stop) }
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

        /** The label of this frontend, the controller of its targets. zh-CN: 本前端的标签, 即其目标的控制方. */
        const val LABEL = "editor"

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
