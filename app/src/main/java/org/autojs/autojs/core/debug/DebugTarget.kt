package org.autojs.autojs.core.debug

import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.mozilla.javascript.Context
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * One debuggable execution (3-Probe Debugger ROADMAP P1.1 / P1.2): its threads, its stops and the frontend that controls it.
 * [DebugCore] registers a target when a Rhino execution starts while debugging is enabled, and unregisters it when the engine
 * ends (T32). Every Context of the execution carries [debugger] (T41 / T44), whose frames are kept also while no frontend is
 * attached (Q37 (a), T46); the callbacks only check [session] then.
 * zh-CN: 一个可调试的执行 (3-Probe Debugger ROADMAP P1.1 / P1.2): 其线程, 停下状态与控制它的前端. 启用调试期间 Rhino 执行开始时由 [DebugCore] 登记,
 * 引擎结束时注销 (T32). 执行的每个 Context 都挂 [debugger] (T41 / T44), 未附加前端时也维护帧 (Q37 (a), T46), 此时回调只检查 [session].
 */
class DebugTarget internal constructor(
    internal val core: DebugCore?,
    val executionId: Int,
    val sourceName: String,
    val engineName: String = ENGINE_RHINO,
    val startTime: Long = System.currentTimeMillis(),
    private val roleOf: (Thread) -> DebugThreadRole = { DebugThreadRole.OTHER },
) {

    private val lock = ReentrantLock()
    private val resumed = lock.newCondition()

    /** The session of the frontend that controls this target, if any. zh-CN: 控制本目标的前端会话, 没有时为 null. */
    @Volatile
    var session: DebugSession? = null
        private set

    val debugger = ForwardingDebugger(this)

    // Guarded by lock. Ids stay the same for a Java thread while the target lives (T48).
    // zh-CN: 由 lock 保护. 目标存续期间同一 Java 线程的 id 不变 (T48).
    private val threads = LinkedHashMap<Thread, DebugThread>()
    private val threadIds = WeakHashMap<Thread, Int>()
    private var nextThreadId = 1
    private var allStopped = false

    @Volatile
    var isClosed = false
        private set

    private val sources: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val listeners = CopyOnWriteArrayList<DebugEventListener>()

    @Volatile
    internal var exitError: Throwable? = null

    /** The sources this target has run so far. zh-CN: 本目标至今运行过的源. */
    val loadedSources: List<String> get() = sources.concurrentSnapshot()

    /** Listens to the events of this target without controlling it. zh-CN: 监听本目标的事件但不控制它. */
    fun addListener(listener: DebugEventListener) {
        listeners += listener
    }

    fun removeListener(listener: DebugEventListener) {
        listeners -= listener
    }

    /**
     * Makes [frontend] the controller of this target. A second frontend gets [DebugError.ALREADY_CONTROLLED]; the same
     * frontend gets its session back.
     * zh-CN: 使 [frontend] 成为本目标的控制者. 第二个前端得到 [DebugError.ALREADY_CONTROLLED]; 同一前端再次附加时得到原会话.
     */
    fun attach(frontend: DebugFrontend, stopAllThreads: Boolean = true): DebugSession = lock.withLock {
        if (isClosed) throw DebugException(DebugError.NO_SUCH_TARGET)
        session?.let {
            if (it.frontend === frontend) return it
            throw DebugException(DebugError.ALREADY_CONTROLLED, "${DebugError.ALREADY_CONTROLLED.code}: ${it.frontend.label}")
        }
        DebugSession(this, frontend, stopAllThreads).also { session = it }
    }

    fun threads(): List<DebugThreadInfo> {
        val exited = ArrayList<DebugThread>(0)
        val infos = lock.withLock {
            pruneLocked(exited)
            threads.values.map { it.infoLocked() }
        }
        exited.forEach { emit(DebugEvent.ThreadExited(executionId, it.id)) }
        return infos
    }

    /** Sends [text] to the listeners as output of the script (wired to the console by P2). zh-CN: 把 [text] 作为脚本输出送给监听者 (P2 接到控制台). */
    fun output(category: OutputCategory, text: String, sourceName: String? = null, line: Int = -1) {
        emit(DebugEvent.Output(executionId, category, text, sourceName, line))
    }

    // Installs the debugger of this target in [cx], a Context of the current thread bound to this target. The debugger of the
    // editor (rhino/debug Dim) keeps a Context it has taken.
    // zh-CN: 在 [cx] (当前线程上绑定到本目标的 Context) 中安装本目标的调试器. 编辑器调试器 (rhino/debug Dim) 已占用的 Context 保持不变.
    internal fun install(cx: Context) {
        val current = cx.debugger
        if (current != null && current !is ForwardingDebugger) return
        if (isClosed) {
            if (current != null) cx.setDebugger(null, null)
            return
        }
        val thread = threadFor(Thread.currentThread()) ?: return
        if (current === debugger && cx.debuggerContextData === thread) return
        cx.setDebugger(debugger, thread)
    }

    internal fun noteSource(name: String?) {
        if (name.isNullOrEmpty() || !sources.add(name)) return
        emit(DebugEvent.SourceLoaded(executionId, name))
    }

    /** [javaThread] left the Context bound to this target. zh-CN: [javaThread] 离开了绑定到本目标的 Context. */
    internal fun threadLeft(javaThread: Thread) {
        val left = lock.withLock {
            threads.remove(javaThread)?.also { leaveLocked(it) }
        } ?: return
        if (javaThread === Thread.currentThread()) left.frames.clear()
        emit(DebugEvent.ThreadExited(executionId, left.id))
    }

    // The fast path of every line while a frontend is attached. zh-CN: 附加前端期间每一行的快速路径.
    internal fun onLine(thread: DebugThread, frame: DebugStackFrame, line: Int) {
        val session = session ?: return
        if (thread.pending == null) {
            val step = thread.step
            if ((step == null || !step.reached(thread.frames.size)) && !session.hasBreakpoint(frame.sourceName, line)) return
        }
        stop(thread, frame, line, forced = null)
    }

    internal fun onDebuggerStatement(thread: DebugThread, frame: DebugStackFrame) {
        stop(thread, frame, frame.line, forced = StopReason.DEBUGGER_STATEMENT)
    }

    /**
     * Stops the current [thread] at [line] when a reason holds, and waits until it is released. A thread that follows a stop
     * of another thread in the "pause all" mode stops without an event, unless a reason of its own holds (a breakpoint is
     * then not passed over silently, T49).
     * zh-CN: 有停下原因时让当前线程 [thread] 停在 [line], 并等待被放行. "全部暂停" 模式下跟随其他线程停下的线程不发事件, 除非它自身也有停下原因
     * (此时不会悄悄越过断点, T49).
     */
    private fun stop(thread: DebugThread, frame: DebugStackFrame, line: Int, forced: StopReason?) {
        val event: DebugEvent.Stopped?
        lock.lock()
        try {
            val session = session ?: return
            if (isClosed || thread.exited || thread.stopped) return
            val depth = thread.frames.size
            val pending = thread.pending
            val step = thread.step
            val reason = when {
                forced != null -> forced
                pending == PendingStop.PAUSE -> StopReason.PAUSE
                step != null && step.reached(depth) -> StopReason.STEP
                session.hasBreakpoint(frame.sourceName, line) -> StopReason.BREAKPOINT
                pending == PendingStop.FOLLOW -> null
                else -> return
            }
            thread.stopped = true
            thread.stopReason = reason ?: StopReason.PAUSE
            thread.stopFrame = frame
            thread.stopLine = line
            thread.stopDepth = depth
            thread.pending = null
            thread.step = null
            val stopAll = session.stopAllThreads
            if (stopAll && !allStopped) {
                allStopped = true
                threads.values.forEach { if (it !== thread && !it.stopped) it.pending = PendingStop.FOLLOW }
            }
            event = reason?.let { DebugEvent.Stopped(executionId, thread.id, it, frame.sourceName, line, stopAll) }
        } finally {
            lock.unlock()
        }
        event?.let(::emit)
        lock.lock()
        try {
            while (thread.stopped) resumed.await()
        } catch (_: InterruptedException) {
            // The script is being stopped: leave the stop and end the script code of this thread.
            // zh-CN: 脚本正在被停止: 离开停下状态, 结束本线程的脚本代码.
            thread.stopped = false
            Thread.currentThread().interrupt()
            throw ScriptInterruptedException()
        } finally {
            lock.unlock()
        }
    }

    internal fun resume(session: DebugSession, threadId: Int?) {
        val event = lock.withLock {
            checkLocked(session)
            if (threadId == null || session.stopAllThreads) {
                releaseAllLocked()
                DebugEvent.Continued(executionId, threadId ?: 0, allThreadsContinued = true)
            } else {
                val thread = threadLocked(threadId)
                thread.stopped = false
                thread.pending = null
                thread.step = null
                resumed.signalAll()
                DebugEvent.Continued(executionId, threadId, allThreadsContinued = false)
            }
        }
        emit(event)
    }

    // A step releases only the stepped thread; in the "pause all" mode the others stay stopped (P1.2). Temporary until P1.4.
    // zh-CN: 步进只放行被步进的线程; "全部暂停" 模式下其他线程保持停下 (P1.2). 临时实现, P1.4 替换.
    internal fun step(session: DebugSession, threadId: Int, kind: StepKind) {
        lock.withLock {
            checkLocked(session)
            val thread = threadLocked(threadId)
            if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
            thread.step = StepRequest(kind, thread.stopDepth)
            thread.stopped = false
            resumed.signalAll()
        }
        emit(DebugEvent.Continued(executionId, threadId, allThreadsContinued = false))
    }

    // In the "pause all" mode every thread is asked, and the first one to reach a line stops the others (P1.2).
    // zh-CN: "全部暂停" 模式下要求全部线程停下, 最先走到下一行的线程让其他线程跟随停下 (P1.2).
    internal fun pause(session: DebugSession, threadId: Int?) {
        val exited = ArrayList<DebugThread>(0)
        lock.withLock {
            checkLocked(session)
            pruneLocked(exited)
            if (threadId == null || session.stopAllThreads) {
                threads.values.forEach { if (!it.stopped) it.pending = PendingStop.PAUSE }
            } else {
                val thread = threadLocked(threadId)
                if (!thread.stopped) thread.pending = PendingStop.PAUSE
            }
        }
        exited.forEach { emit(DebugEvent.ThreadExited(executionId, it.id)) }
    }

    /** The frames of a stopped thread, the innermost first. zh-CN: 已停下线程的帧, 最内层在前. */
    internal fun stackTrace(session: DebugSession, threadId: Int): List<DebugFrameInfo> = lock.withLock {
        checkLocked(session)
        val thread = threadLocked(threadId)
        if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
        thread.frames.asReversed().map { DebugFrameInfo(it.functionName, it.sourceName, it.line) }
    }

    internal fun detach(session: DebugSession) {
        lock.withLock {
            if (this.session !== session) return
            this.session = null
            releaseAllLocked()
        }
    }

    // Ends the target: releases its threads and tells the frontend and the listeners (T32).
    // zh-CN: 结束目标: 放行其线程, 并通知前端与监听者 (T32).
    internal fun close() {
        val frontend = lock.withLock {
            if (isClosed) return
            isClosed = true
            val session = session
            this.session = null
            releaseAllLocked()
            threads.values.forEach { it.exited = true }
            threads.clear()
            session?.frontend
        }
        val event = DebugEvent.TargetExited(executionId, exitError)
        frontend?.let { deliver(it, event) }
        listeners.forEach { deliver(it, event) }
    }

    private fun threadFor(javaThread: Thread): DebugThread? {
        val exited = ArrayList<DebugThread>(0)
        var started: DebugThread? = null
        val thread = lock.withLock {
            if (isClosed) return null
            threads[javaThread]?.let { return it }
            pruneLocked(exited)
            val id = threadIds.getOrPut(javaThread) { nextThreadId++ }
            DebugThread(this, id, javaThread, roleOf(javaThread)).also {
                if (allStopped) it.pending = PendingStop.FOLLOW
                threads[javaThread] = it
                started = it
            }
        }
        exited.forEach { emit(DebugEvent.ThreadExited(executionId, it.id)) }
        started?.let { emit(DebugEvent.ThreadStarted(executionId, it.id, it.name)) }
        return thread
    }

    // Threads that died without leaving the Context (a Context that was never exited). zh-CN: 未离开 Context 就已结束的线程 (从未退出的 Context).
    private fun pruneLocked(exited: MutableList<DebugThread>) {
        val iterator = threads.values.iterator()
        while (iterator.hasNext()) {
            val thread = iterator.next()
            if (thread.thread.isAlive) continue
            iterator.remove()
            leaveLocked(thread)
            exited += thread
        }
    }

    private fun leaveLocked(thread: DebugThread) {
        thread.exited = true
        thread.stopped = false
        thread.pending = null
        thread.step = null
    }

    private fun releaseAllLocked() {
        allStopped = false
        threads.values.forEach {
            it.stopped = false
            it.pending = null
            it.step = null
        }
        resumed.signalAll()
    }

    private fun checkLocked(session: DebugSession) {
        if (this.session !== session) throw DebugException(DebugError.DETACHED)
    }

    private fun threadLocked(threadId: Int) = threads.values.firstOrNull { it.id == threadId }
        ?: throw DebugException(DebugError.NO_SUCH_THREAD)

    private fun emit(event: DebugEvent) {
        session?.let { deliver(it.frontend, event) }
        listeners.forEach { deliver(it, event) }
    }

    // A listener that fails must not break the script code of the thread that sends the event.
    // zh-CN: 监听器出错不能打断送出事件的线程上的脚本代码.
    private fun deliver(listener: DebugEventListener, event: DebugEvent) {
        try {
            listener.onEvent(event)
        } catch (e: RuntimeException) {
            e.printStackTrace()
        }
    }

    override fun toString() = "DebugTarget(executionId=$executionId, sourceName=$sourceName)"

    companion object {
        const val ENGINE_RHINO = "rhino"
    }

}

data class DebugFrameInfo(val functionName: String, val sourceName: String, val line: Int)
