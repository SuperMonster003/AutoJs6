package org.autojs.autojs.core.debug

import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.mozilla.javascript.Context
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.debug.DebuggableScript
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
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
    sourceName: String,
    val engineName: String = ENGINE_RHINO,
    val startTime: Long = System.currentTimeMillis(),
    private val roleOf: (Thread) -> DebugThreadRole = { DebugThreadRole.OTHER },
) {

    /** The normalized name of the main script ([DebugSourceNames.normalize]). zh-CN: 主脚本的规范化源名 ([DebugSourceNames.normalize]). */
    val sourceName: String = DebugSourceNames.normalize(sourceName)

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

    // The sources by the name Rhino gives (looked up at each call) and by the normalized name (guarded by lock).
    // zh-CN: 源按 Rhino 给出的名称 (每次调用时查找) 与按规范化名称 (由 lock 保护) 索引.
    private val sourcesByRaw = ConcurrentHashMap<String, DebugSourceEntry>()
    private val sourcesByName = HashMap<String, DebugSourceEntry>()
    private var nextSourceReference = 1

    // The breakpoints of the session by normalized source name, guarded by lock (P1.3).
    // zh-CN: 会话的断点, 按规范化源名索引, 由 lock 保护 (P1.3).
    private val breakpoints = HashMap<String, List<Breakpoint>>()
    private val nextBreakpointId = AtomicInteger(1)

    private val listeners = CopyOnWriteArrayList<DebugEventListener>()

    @Volatile
    internal var exitError: Throwable? = null

    /** The normalized names of the sources this target has compiled or run so far. zh-CN: 本目标至今编译或运行过的源的规范化名称. */
    val loadedSources: List<String> get() = sources().map { it.name }

    /** The sources this target has compiled or run so far, by reference. zh-CN: 本目标至今编译或运行过的源, 按引用排序. */
    fun sources(): List<DebugSourceInfo> = lock.withLock {
        sourcesByName.values.filter { it.isLoaded }.sortedBy { it.reference }.map { it.info }
    }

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

    /**
     * The source of [script], noted on its first compilation or call (T45). A new top-level script adds its lines to the
     * breakable lines of the source and verifies the breakpoints there (P1.3).
     * zh-CN: [script] 所属的源, 在首次编译或调用时登记 (T45). 新的顶层脚本把其行加入该源的可断行, 并校验那里的断点 (P1.3).
     */
    internal fun sourceOf(script: DebuggableScript): DebugSourceEntry {
        val raw = script.sourceName ?: ""
        val entry = sourcesByRaw[raw] ?: entryFor(raw)
        if (script.isTopLevel) {
            if (entry.lastRoot !== script) addRoot(entry, script)
        } else if (!entry.isLoaded) {
            addRoot(entry, DebugSourceEntry.rootOf(script))
        }
        return entry
    }

    private fun entryFor(raw: String): DebugSourceEntry {
        val name = DebugSourceNames.normalize(raw)
        val entry = lock.withLock { entryLocked(name) }
        sourcesByRaw.putIfAbsent(raw, entry)
        return entry
    }

    private fun entryLocked(name: String) = sourcesByName.getOrPut(name) {
        DebugSourceEntry(
            reference = nextSourceReference++,
            name = name,
            kind = DebugSourceNames.kindOf(name),
            isInternal = DebugSourceNames.isInternal(name, sourceName),
        )
    }

    private fun addRoot(entry: DebugSourceEntry, root: DebuggableScript) {
        val first: Boolean
        val changed: List<BreakpointInfo>
        lock.withLock {
            val wasLoaded = entry.isLoaded
            if (!entry.addRootLocked(root)) return
            first = !wasLoaded
            changed = verifyLocked(entry)
        }
        if (first) emit(DebugEvent.SourceLoaded(executionId, entry.name, entry.info))
        changed.forEach { emit(DebugEvent.BreakpointChanged(executionId, it)) }
    }

    // Moves the breakpoints of [entry] to the lines with code and makes its table; returns the states that changed.
    // zh-CN: 把 [entry] 的断点移到有代码的行并生成其断点表; 返回状态有变化的断点.
    private fun verifyLocked(entry: DebugSourceEntry): List<BreakpointInfo> {
        val list = breakpoints[entry.name]
        if (list == null) {
            entry.breakpoints = null
            return emptyList()
        }
        val changed = ArrayList<BreakpointInfo>(0)
        for (bp in list) {
            if (bp.isInvalid || !entry.isLoaded) continue
            val before = bp.info()
            val line = entry.breakableLineAtOrAfter(bp.request.line)
            if (line < 0) {
                bp.line = bp.request.line
                bp.verified = false
                bp.problem = BreakpointProblem.NO_CODE
            } else {
                bp.line = line
                bp.verified = true
                bp.problem = null
            }
            val after = bp.info()
            if (after != before) changed += after
        }
        entry.breakpoints = BreakpointTable.of(list)
        return changed
    }

    internal fun setBreakpoints(session: DebugSession, sourceName: String, requests: List<BreakpointRequest>): List<BreakpointInfo> {
        val name = DebugSourceNames.normalize(sourceName)
        val created = requests.map { Breakpoint.create(nextBreakpointId.getAndIncrement(), name, it) }
        return lock.withLock {
            checkLocked(session)
            if (created.isEmpty()) breakpoints.remove(name) else breakpoints[name] = created
            sourcesByName[name]?.let { verifyLocked(it) }
            created.map { it.info() }
        }
    }

    internal fun breakpointLocations(session: DebugSession, sourceName: String, line: Int, endLine: Int): List<Int>? {
        val name = DebugSourceNames.normalize(sourceName)
        val entry = lock.withLock {
            checkLocked(session)
            sourcesByName[name]
        }
        return entry?.breakableLinesIn(line, maxOf(line, endLine))
    }

    // Drops the breakpoints of a session that ends. zh-CN: 丢弃已结束会话的断点.
    private fun clearBreakpointsLocked() {
        breakpoints.clear()
        sourcesByName.values.forEach { it.breakpoints = null }
    }

    /** [javaThread] left the Context bound to this target. zh-CN: [javaThread] 离开了绑定到本目标的 Context. */
    internal fun threadLeft(javaThread: Thread) {
        val left = lock.withLock {
            threads.remove(javaThread)?.also { leaveLocked(it) }
        } ?: return
        if (javaThread === Thread.currentThread()) left.frames.clear()
        emit(DebugEvent.ThreadExited(executionId, left.id))
    }

    // A line where the thread has a pause or a step, or the source has breakpoints, while a frontend is attached. The lock is
    // taken only when the thread may stop. zh-CN: 附加前端期间, 线程有暂停或单步, 或源有断点时的一行. 只在线程可能停下时取锁.
    internal fun onLine(cx: Context, thread: DebugThread, frame: DebugStackFrame, line: Int) {
        val here = frame.source.breakpoints?.at(line)
        val check = if (here == null) null else checkBreakpoints(cx, frame, line, here)
        if (check != null) {
            stop(thread, frame, line, forced = null, check.hits, check.conditionError)
        } else if (thread.attention && (thread.pending != null || thread.step?.reached(thread.frames.size) == true)) {
            stop(thread, frame, line, forced = null)
        }
    }

    // The breakpoints that stop at a line and the first condition error. zh-CN: 在某行停下的断点与第一个条件错误.
    private class BreakpointCheck(val hits: List<Int>, val conditionError: String?)

    /**
     * Checks the breakpoints at a line (P1.3): the condition (an error stops, with its message), then the hit count; a log
     * point sends its text and does not stop. Null when no breakpoint stops, the usual case of a condition that does not hold.
     * zh-CN: 检查某行的断点 (P1.3): 先求条件 (出错即停下, 并带上错误信息), 再看命中次数; 日志点输出文本, 不停下. 没有断点停下时 (条件不成立的常见情形) 为 null.
     */
    private fun checkBreakpoints(cx: Context, frame: DebugStackFrame, line: Int, here: Array<Breakpoint>): BreakpointCheck? {
        var hits: ArrayList<Int>? = null
        var conditionError: String? = null
        for (bp in here) {
            val condition = bp.condition
            if (condition != null) {
                var error: String? = null
                val holds = try {
                    DebugEvaluator.withoutDebugger(cx, DebugEvaluator.BREAKPOINT_TIMEOUT_MILLIS) {
                        val script = bp.conditionScript
                            ?: DebugEvaluator.compileExpression(cx, condition, "<condition>").also { bp.conditionScript = it }
                        // Calls written out: the debuggable build does not inline. zh-CN: 调用直接展开: 可调试构建不做内联.
                        ScriptRuntime.toBoolean(script.exec(cx, frame.evalScope(cx) ?: throw IllegalStateException("no scope"), frame.thisObj))
                    }
                } catch (e: RuntimeException) {
                    if (DebugEvaluator.mustPropagate(e)) throw e
                    error = DebugEvaluator.messageOf(e)
                    false
                }
                if (error != null) {
                    hits = (hits ?: ArrayList(1)).apply { add(bp.id) }
                    if (conditionError == null) conditionError = error
                    continue
                }
                if (!holds) continue
            }
            if (!bp.hit()) continue
            val log = bp.logMessage
            if (log == null) {
                hits = (hits ?: ArrayList(1)).apply { add(bp.id) }
                continue
            }
            output(OutputCategory.LOGPOINT, logText(cx, frame, bp, log), frame.sourceName, line)
        }
        return hits?.let { BreakpointCheck(it, conditionError) }
    }

    // The text of a log point; an expression that fails shows its error in braces.
    // zh-CN: 日志点的文本; 求值失败的表达式显示为花括号括起的错误信息.
    private fun logText(cx: Context, frame: DebugStackFrame, bp: Breakpoint, log: LogMessageTemplate): String {
        val scripts = bp.logScripts ?: try {
            DebugEvaluator.withoutDebugger(cx, DebugEvaluator.BREAKPOINT_TIMEOUT_MILLIS) {
                log.expressions.map { DebugEvaluator.compileExpression(cx, it, "<logpoint>") }.toTypedArray()
            }.also { bp.logScripts = it }
        } catch (e: RuntimeException) {
            if (DebugEvaluator.mustPropagate(e)) throw e
            return "{${DebugEvaluator.messageOf(e)}}"
        }
        val sb = StringBuilder()
        var index = 0
        for (part in log.parts) {
            when (part) {
                is LogMessageTemplate.Part.Text -> sb.append(part.text)
                is LogMessageTemplate.Part.Expression -> {
                    val script = scripts[index++]
                    val text = try {
                        DebugEvaluator.withoutDebugger(cx, DebugEvaluator.BREAKPOINT_TIMEOUT_MILLIS) {
                            DebugValueFormatter.display(DebugEvaluator.exec(cx, script, frame))
                        }
                    } catch (e: RuntimeException) {
                        if (DebugEvaluator.mustPropagate(e)) throw e
                        "{${DebugEvaluator.messageOf(e)}}"
                    }
                    sb.append(text)
                }
            }
        }
        return sb.toString()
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
    private fun stop(
        thread: DebugThread,
        frame: DebugStackFrame,
        line: Int,
        forced: StopReason?,
        hits: List<Int> = emptyList(),
        conditionError: String? = null,
    ) {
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
                hits.isNotEmpty() -> StopReason.BREAKPOINT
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
            // A step or a pause that ends on a breakpoint also names it (DAP hitBreakpointIds).
            // zh-CN: 停在断点上的单步或暂停同样带上该断点 (DAP hitBreakpointIds).
            event = reason?.let { DebugEvent.Stopped(executionId, thread.id, it, frame.sourceName, line, stopAll, hits, conditionError) }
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
            clearBreakpointsLocked()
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
            clearBreakpointsLocked()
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
