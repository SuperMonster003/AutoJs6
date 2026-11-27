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
import java.util.concurrent.TimeUnit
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
    roleOf: (Thread) -> DebugThreadRole = { DebugThreadRole.OTHER },
    /** The device path a launch or "debug run" started (P1.7), null otherwise. zh-CN: 启动或 "调试运行" 所启动的设备路径 (P1.7), 其他情况为 null. */
    val program: String? = null,
    /** The execution whose child script this is (P1.7, D19). zh-CN: 本执行作为子脚本所属的执行 (P1.7, D19). */
    val parentExecutionId: Int? = null,
    /** The parent outside the core whose child script this is ([DebugExternalParent], Q99 B). zh-CN: 本执行作为子脚本所属的核心外父方 ([DebugExternalParent], Q99 B). */
    val parentTargetId: String? = null,
) : ScriptDebugTarget {

    // Set when a held target starts on its engine thread ([bind]). zh-CN: 被持有的目标在其引擎线程上开始时设置 ([bind]).
    @Volatile
    private var roleOf: (Thread) -> DebugThreadRole = roleOf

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

    // The data breakpoints of the session (3-Probe P10.2b); their ids share the numbering of the breakpoints.
    // zh-CN: 会话的数据断点 (3-Probe P10.2b); 其 id 与断点共用编号.
    internal val dataBreakpoints = DebugDataBreakpoints(this)

    // The exceptions seen by the exception breakpoints, the newest last, guarded by lock (P1.4).
    // zh-CN: 异常断点见过的异常, 最新的在最后, 由 lock 保护 (P1.4).
    private val seenExceptions = ArrayList<SeenException>()

    // The ids given out while threads are stopped (frames, scopes, values), guarded by lock; an id is never reused (P1.5).
    // zh-CN: 线程停下期间发出的 id (帧, 作用域, 值), 由 lock 保护; id 不复用 (P1.5).
    private val handles = HashMap<Int, DebugHandle>()
    private var nextHandle = 1

    // The public Java members read for variables, kept by the target so that the classes of the script go with it (P1.5).
    // zh-CN: 为变量读取的 Java 公开成员, 由目标持有, 脚本的类随目标释放 (P1.5).
    internal val javaMembers = DebugJavaMembers()

    private val listeners = CopyOnWriteArrayList<DebugEventListener>()

    private val controlListeners = CopyOnWriteArrayList<DebugControlListener>()

    @Volatile
    internal var exitError: Throwable? = null

    /** [DebugTargetState.HELD] until a held start runs (P1.7); see [info] for [DebugTargetState.EXITED]. zh-CN: 被持有的启动运行之前为 [DebugTargetState.HELD] (P1.7); 退出状态见 [info]. */
    @Volatile
    var state: DebugTargetState = DebugTargetState.RUNNING
        private set

    @Volatile
    var holdReason: DebugHoldReason? = null
        private set

    // The held start and the thread that stops on entry when it starts, guarded by lock (P1.7).
    // zh-CN: 被持有的启动, 以及开始后要在入口停下的线程, 由 lock 保护 (P1.7).
    private var heldStart: DebugHeldStart? = null
    private var entryThread: Thread? = null

    // Learns about the hold ("debug run", P1.7); set before the target is registered.
    // zh-CN: 获知持有状态的变化 ("调试运行", P1.7); 在目标登记之前设置.
    @Volatile
    internal var holdListener: DebugHoldListener? = null

    // Put before the names of the threads of a child script joined to the session of its parent: "<child script> / "
    // (P1.7, D19). zh-CN: 并入父会话的子脚本的线程名前缀: "<子脚本名> / " (P1.7, D19).
    @Volatile
    internal var threadNamePrefix = ""

    /**
     * A snapshot for the list of targets (the target object of the contract, P1.7); attachable unless
     * [DebugTargetState.EXITED].
     * zh-CN: 供目标列表使用的快照 (契约的 target 对象, P1.7); 除 [DebugTargetState.EXITED] 外均可附加.
     */
    /** The label of the frontend in control, null while none is attached (P1.7). zh-CN: 控制方前端的标签, 无前端附加时为 null (P1.7). */
    val controllerLabel: String? get() = session?.frontend?.label

    fun info(): DebugTargetInfo {
        val exited = isClosed
        return DebugTargetInfo(
            executionId = executionId,
            name = sourceName,
            engine = engineName,
            state = if (exited) DebugTargetState.EXITED else state,
            holdReason = if (exited) null else holdReason,
            parentExecutionId = parentExecutionId,
            controller = if (exited) null else session?.frontend?.label,
            startTime = startTime,
            program = program,
            parentTargetId = parentTargetId,
        )
    }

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

    /** Learns which frontend controls this target (P2.5). zh-CN: 获知本目标由哪个前端控制 (P2.5). */
    fun addControlListener(listener: DebugControlListener) {
        controlListeners += listener
    }

    fun removeControlListener(listener: DebugControlListener) {
        controlListeners -= listener
    }

    private fun control(notify: (DebugControlListener) -> Unit) = controlListeners.forEach {
        try {
            notify(it)
        } catch (e: RuntimeException) {
            e.printStackTrace()
        }
    }

    /**
     * Makes [frontend] the controller of this target. A second frontend gets [DebugError.ALREADY_CONTROLLED]; the same
     * frontend gets its session back.
     * zh-CN: 使 [frontend] 成为本目标的控制者. 第二个前端得到 [DebugError.ALREADY_CONTROLLED]; 同一前端再次附加时得到原会话.
     */
    fun attach(frontend: DebugFrontend, stopAllThreads: Boolean = true): DebugSession =
        attach(frontend, DebugAttachOptions(stopAllThreads = stopAllThreads))

    /**
     * Like [attach] with the options of the launch / attach request (P1.7); the same frontend gets its session back with the
     * options unchanged. A target that exited gets [DebugError.NOT_ATTACHABLE].
     * zh-CN: 与 [attach] 相同, 带 launch / attach 请求的选项 (P1.7); 同一前端再次附加时得到原会话, 选项不变. 已退出的目标得到 [DebugError.NOT_ATTACHABLE].
     */
    fun attach(frontend: DebugFrontend, options: DebugAttachOptions): DebugSession {
        val created = lock.withLock {
            if (isClosed) throw DebugException(DebugError.NOT_ATTACHABLE)
            session?.let {
                if (it.frontend === frontend) return it
                throw DebugException(DebugError.ALREADY_CONTROLLED, "${DebugError.ALREADY_CONTROLLED.code}: ${it.frontend.label}")
            }
            DebugSession(this, frontend, options).also { session = it }
        }
        holdListener?.onAttached(this)
        control { it.onAttached(this, created) }
        return created
    }

    /**
     * Holds the target before its execution starts (P1.7): [start] runs at [releaseHold], or is cancelled at [cancelHold];
     * one of them, once.
     * zh-CN: 在执行开始之前持有目标 (P1.7): [releaseHold] 时运行 [start], [cancelHold] 时取消它; 二者只发生一个, 且只一次.
     */
    internal fun hold(reason: DebugHoldReason, start: DebugHeldStart) {
        lock.withLock {
            heldStart = start
            holdReason = reason
            state = DebugTargetState.HELD
        }
    }

    private fun takeHeldLocked(): DebugHeldStart? {
        val start = heldStart ?: return null
        heldStart = null
        holdReason = null
        state = DebugTargetState.RUNNING
        return start
    }

    /**
     * Starts a held target; false when it is not held. [DebugError.LAUNCH_FAILED] when the start fails (the target then
     * exits).
     * zh-CN: 让被持有的目标开始运行; 未被持有时为 false. 启动失败时得到 [DebugError.LAUNCH_FAILED] (目标随之退出).
     */
    internal fun releaseHold(): Boolean {
        val start = lock.withLock { takeHeldLocked() } ?: return false
        holdListener?.onReleased(this)
        start.run()?.let { throw DebugException(DebugError.LAUNCH_FAILED, "${DebugError.LAUNCH_FAILED.code}: ${it.message ?: it.javaClass.simpleName}") }
        return true
    }

    /** Ends a held target without starting it; false when it is not held. zh-CN: 不启动即结束被持有的目标; 未被持有时为 false. */
    internal fun cancelHold(): Boolean {
        val start = lock.withLock { takeHeldLocked() } ?: return false
        start.cancel()
        return true
    }

    internal fun configurationDone(session: DebugSession) {
        lock.withLock { checkLocked(session) }
        if (!session.isConfigured) {
            session.isConfigured = true
            control { it.onConfigured(this, session) }
        }
        releaseHold()
    }

    internal fun terminate(session: DebugSession) {
        lock.withLock { checkLocked(session) }
        if (cancelHold()) return
        core?.stopExecution(this)
    }

    /**
     * A held target started on its engine thread (P1.7): [roleOf] knows that thread now, and with stopOnEntry [entry] stops at
     * the first line of user code while a session is attached.
     * zh-CN: 被持有的目标在其引擎线程上开始 (P1.7): [roleOf] 此时可识别该线程; stopOnEntry 时, 若有会话附加, [entry] 在第一行用户代码处停下.
     */
    internal fun bind(roleOf: (Thread) -> DebugThreadRole, entry: Thread?) {
        lock.withLock {
            this.roleOf = roleOf
            if (entry == null || session == null) return
            val existing = threads[entry]
            if (existing != null) existing.pending = PendingStop.ENTRY else entryThread = entry
        }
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

    /** Sends [text] to the listeners as output of the script. zh-CN: 把 [text] 作为脚本输出送给监听者. */
    fun output(category: OutputCategory, text: String, sourceName: String? = null, line: Int = -1, level: OutputLevel? = null) {
        emit(DebugEvent.Output(executionId, category, text, sourceName, line, level))
    }

    /**
     * A line the console of this execution printed (3-Probe P3.3, D10), called by the console after it took the line, on the
     * thread that printed it: sent as [OutputCategory.CONSOLE] output with the level of [priority] (an [android.util.Log]
     * priority). On a thread of this target that runs script code, the position is that of the innermost frame of user code
     * (as shown, so a TypeScript line names its .ts file). Does nothing while no frontend or listener is there.
     * zh-CN: 本执行的控制台打印的一行 (3-Probe P3.3, D10), 由控制台在收下该行之后, 在打印它的线程上调用: 作为 [OutputCategory.CONSOLE] 输出送出, 级别取自
     * [priority] ([android.util.Log] 优先级). 在本目标运行脚本代码的线程上, 位置取最内层用户代码帧 (按显示位置, 因此 TypeScript 的行指向其 .ts 文件).
     * 没有前端或监听者时什么也不做.
     */
    fun consoleOutput(priority: Int, text: CharSequence) {
        if (isClosed || session == null && listeners.isEmpty()) return
        val frame = userFrameOfCurrentThread()
        val line = frame?.shownLine ?: -1
        output(OutputCategory.CONSOLE, text.toString(), frame?.takeIf { line >= 1 }?.sourceName, line, OutputLevel.ofPriority(priority))
    }

    // The innermost frame of user code on the current thread when that thread runs script code of this target; read by the
    // thread of the frames, the only one that changes them.
    // zh-CN: 当前线程运行本目标的脚本代码时, 其最内层的用户代码帧; 由帧所在线程读取, 也只有它修改这些帧.
    private fun userFrameOfCurrentThread(): DebugStackFrame? {
        val cx = Context.getCurrentContext() ?: return null
        val thread = cx.debuggerContextData as? DebugThread ?: return null
        if (thread.target !== this || thread.thread !== Thread.currentThread()) return null
        val frames = thread.frames
        for (i in frames.indices.reversed()) {
            val frame = frames[i]
            if (frame.line >= 1 && !frame.source.shownEntry(frame.line).isInternal) return frame
        }
        return null
    }

    // Installs the debugger of this target in [cx], a Context of the current thread bound to this target. A debugger that is
    // not of the core (rhino/debug Dim, which the editor no longer uses since P1.9) keeps a Context it has taken.
    // zh-CN: 在 [cx] (当前线程上绑定到本目标的 Context) 中安装本目标的调试器. 不属于调试核心的调试器 (rhino/debug Dim, 编辑器自 P1.9 起不再使用) 已占用的 Context 保持不变.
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
    internal fun sourceOf(script: DebuggableScript, text: String? = null): DebugSourceEntry {
        val raw = script.sourceName ?: ""
        val entry = sourcesByRaw[raw] ?: entryFor(raw)
        if (text != null && script.isTopLevel) entry.text = text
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
        var originalFirst = false
        val changed: List<BreakpointInfo>
        lock.withLock {
            val wasLoaded = entry.isLoaded
            if (!entry.addRootLocked(root)) return
            first = !wasLoaded
            val original = entry.original
            val map = entry.map
            if (original != null && map != null) originalFirst = original.adoptLinesLocked(entry, map)
            changed = verifyLocked(entry)
        }
        if (first) emit(DebugEvent.SourceLoaded(executionId, entry.name, entry.info))
        if (originalFirst) entry.original?.let { emit(DebugEvent.SourceLoaded(executionId, it.name, it.info)) }
        changed.forEach { emit(DebugEvent.BreakpointChanged(executionId, it)) }
    }

    /**
     * Notes the generated sources of this execution before they compile (P1.6), such as JavaScript compiled from
     * TypeScript: breakpoints on an original source stop in its generated code, and frames, stops and exceptions in mapped
     * lines are shown at the original source and line. Called by the engine with the source maps of the execution.
     * zh-CN: 在编译之前登记本执行的生成源 (P1.6), 例如由 TypeScript 编译出的 JavaScript: 原始源上的断点在其生成代码中停下, 有映射的行上的帧, 停下与异常以原始源与原始行显示.
     * 由引擎用本执行的源映射调用.
     */
    internal fun useSourceMaps(sources: List<DebugMappedSource>) {
        val changed = ArrayList<BreakpointInfo>(0)
        lock.withLock {
            for (mapped in sources) {
                val generated = sourcesByRaw[mapped.generatedName] ?: entryLocked(DebugSourceNames.normalize(mapped.generatedName))
                sourcesByRaw.putIfAbsent(mapped.generatedName, generated)
                val original = entryLocked(DebugSourceNames.normalize(mapped.originalName))
                if (original === generated) continue
                generated.origin = DebugSourceOrigin.CACHE
                // Generated code is internal exactly when its original is (T305): with justMyCode, steps, pauses and the entry
                // stop then treat the JavaScript of a TypeScript text as user code, like the JavaScript of a `.ts` file.
                // zh-CN: 生成代码是否为内部源与其原始源一致 (T305): justMyCode 下的单步, 暂停与入口停下因此把 TypeScript 文本编出的
                // JavaScript 当作用户代码, 与 `.ts` 文件编出的 JavaScript 相同.
                generated.isInternal = original.isInternal
                original.language = mapped.language
                original.originalText = mapped.originalText
                original.generated = generated
                generated.map = mapped.map
                generated.original = original
                if (generated.isLoaded) original.adoptLinesLocked(generated, mapped.map)
                changed += verifyLocked(generated)
            }
        }
        changed.forEach { emit(DebugEvent.BreakpointChanged(executionId, it)) }
    }

    /**
     * Moves the breakpoints of a source to the lines with code and makes the table of the source that runs; returns the
     * states that changed. Breakpoints on an original source (P1.6) take the first line with code at or after the one asked
     * for among its lines, and stop at the first breakable generated line of that line.
     * zh-CN: 把源的断点移到有代码的行, 并生成实际运行的源的断点表; 返回状态有变化的断点. 原始源上的断点 (P1.6) 在其可断行中取请求行及之后的第一行,
     * 停在该行对应的第一个可断生成行.
     */
    private fun verifyLocked(entry: DebugSourceEntry): List<BreakpointInfo> {
        val generated = entry.generated ?: entry
        val original = generated.original
        val map = generated.map
        val direct = breakpoints[generated.name]
        val mapped = if (original != null && map != null) breakpoints[original.name] else null
        if (direct == null && mapped == null) {
            generated.breakpoints = null
            return emptyList()
        }
        val changed = ArrayList<BreakpointInfo>(0)
        direct?.let { placeLocked(generated, it, null, null, changed) }
        mapped?.let { placeLocked(original!!, it, generated, map, changed) }
        generated.breakpoints = BreakpointTable.of(direct.orEmpty() + mapped.orEmpty())
        return changed
    }

    private fun placeLocked(shown: DebugSourceEntry, list: List<Breakpoint>, runs: DebugSourceEntry?, map: DebugSourceMap?, changed: MutableList<BreakpointInfo>) {
        for (bp in list) {
            if (bp.isInvalid || !shown.isLoaded) continue
            val before = bp.info()
            val line = shown.breakableLineAtOrAfter(bp.request.line)
            val stopLine = when {
                line < 0 -> -1
                runs == null || map == null -> line
                else -> runs.firstBreakableOf(map.generatedLinesOf(line))
            }
            if (stopLine < 0) {
                bp.line = bp.request.line
                bp.stopLine = -1
                bp.verified = false
                bp.problem = BreakpointProblem.NO_CODE
            } else {
                bp.line = line
                bp.stopLine = stopLine
                bp.verified = true
                bp.problem = null
            }
            val after = bp.info()
            if (after != before) changed += after
        }
    }

    /**
     * The text of the source with [reference] (P1.6): see [DebugSourceEntry.content]. An unknown reference, or a source whose
     * text cannot be had, gets [DebugError.NO_SUCH_SOURCE].
     * zh-CN: 引用为 [reference] 的源的文本 (P1.6), 见 [DebugSourceEntry.content]. 未知引用, 或取不到文本的源, 得到 [DebugError.NO_SUCH_SOURCE].
     */
    internal fun sourceContent(session: DebugSession?, reference: Int): DebugSourceContent {
        val entry = lock.withLock {
            session?.let(::checkLocked)
            sourcesByName.values.firstOrNull { it.reference == reference }
        }
        return entry?.content() ?: throw DebugException(DebugError.NO_SUCH_SOURCE)
    }

    /** Like [sourceContent] by the name of the source. zh-CN: 与 [sourceContent] 相同, 按源名查找. */
    internal fun sourceContent(session: DebugSession?, sourceName: String): DebugSourceContent {
        val name = DebugSourceNames.normalize(sourceName)
        val entry = lock.withLock {
            session?.let(::checkLocked)
            sourcesByName[name]
        }
        return entry?.content() ?: throw DebugException(DebugError.NO_SUCH_SOURCE)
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

    // The breakpoint requests of the session by normalized source name, copied to a child script that joins it (P1.7).
    // zh-CN: 会话的断点请求, 按规范化源名, 复制给并入的子脚本 (P1.7).
    internal fun breakpointRequests(): Map<String, List<BreakpointRequest>> = lock.withLock {
        breakpoints.mapValues { (_, list) -> list.map { it.request } }
    }

    // Sends an event of the session (a child script, P1.7) to its frontend and the listeners. zh-CN: 把会话事件 (子脚本, P1.7) 发给前端与监听者.
    internal fun postChild(event: DebugChildEvent) {
        val frontend = session?.frontend ?: return
        try {
            frontend.onChildEvent(event)
        } catch (e: RuntimeException) {
            e.printStackTrace()
        }
    }

    // Drops the breakpoints of a session that ends. zh-CN: 丢弃已结束会话的断点.
    private fun clearBreakpointsLocked() {
        breakpoints.clear()
        sourcesByName.values.forEach { it.breakpoints = null }
        dataBreakpoints.clear()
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
    // taken only when the thread may stop. [entry]: the first line event of the frame, where a step or a pause passes over the
    // line of the body block ([DebugStackFrame.isBodyEntry]); a breakpoint there still stops.
    // zh-CN: 附加前端期间, 线程有暂停或单步, 或源有断点时的一行. 只在线程可能停下时取锁. [entry]: 帧的第一个行事件, 单步与暂停在此越过函数体块的行
    // ([DebugStackFrame.isBodyEntry]); 该行的断点照常停下.
    internal fun onLine(cx: Context, thread: DebugThread, frame: DebugStackFrame, line: Int, entry: Boolean) {
        // Writes seen by data breakpoints since the last line stop here, after the write (P10.2b, T227).
        // zh-CN: 数据断点自上一行以来遇到的写入在此停下, 即写入之后 (P10.2b, T227).
        val data = thread.dataWrites?.let {
            thread.dataWrites = null
            dataBreakpoints.check(cx, frame, it)
        }
        val here = frame.source.breakpoints?.at(line)
        val check = if (here == null) null else checkBreakpoints(cx, frame, line, here)
        if (data != null) {
            val hits = if (check == null) data.ids else check.hits + data.ids
            stop(thread, frame, line, forced = null, hits, check?.conditionError ?: data.conditionError, data = data.hit)
        } else if (check != null) {
            stop(thread, frame, line, forced = null, check.hits, check.conditionError)
        } else if (thread.attention && (thread.pending != null || thread.step?.reached(thread.frames.size) == true)) {
            if (entry && frame.isBodyEntry(line)) return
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
            output(OutputCategory.LOGPOINT, logText(cx, frame, bp, log), frame.source.shownEntry(line).name, frame.source.shownLine(line))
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

    /**
     * The last frame of [thread] exits with writes seen by data breakpoints (P10.2b, T227): no line follows on this thread, so
     * it stops at the frame's line before the frame leaves.
     * zh-CN: [thread] 的最后一帧带着数据断点遇到的写入退出 (P10.2b, T227): 本线程之后没有行事件, 因此在帧离开之前停在帧的当前行.
     */
    internal fun onDataExit(cx: Context, thread: DebugThread, frame: DebugStackFrame) {
        val writes = thread.dataWrites ?: return
        thread.dataWrites = null
        if (session == null) return
        val data = dataBreakpoints.check(cx, frame, writes) ?: return
        stop(thread, frame, frame.line, forced = null, data.ids, data.conditionError, data = data.hit)
    }

    internal fun onDebuggerStatement(thread: DebugThread, frame: DebugStackFrame) {
        stop(thread, frame, frame.line, forced = StopReason.DEBUGGER_STATEMENT)
    }

    /**
     * Stops the current [thread] at [line] when a reason holds, and waits until it is released. A thread that follows a stop
     * of another thread in the "pause all" mode stops without an event, unless a reason of its own holds (a breakpoint is
     * then not passed over silently, T49). With justMyCode (D20) a pause or a step goes on to the next line of user code; a
     * step over or out that returned into an internal source becomes a step into, so it stops at the next line of user code
     * at any depth. [frame] is null for a stop with no frame (an unhandled rejection), at [sourceName].
     * zh-CN: 有停下原因时让当前线程 [thread] 停在 [line], 并等待被放行. "全部暂停" 模式下跟随其他线程停下的线程不发事件, 除非它自身也有停下原因
     * (此时不会悄悄越过断点, T49). justMyCode (D20) 下暂停与单步继续到下一行用户代码; 跳过或跳出回到内部源后改为进入, 从而在任意深度的下一行用户代码停下.
     * 无帧的停下 (未处理的拒绝) [frame] 为 null, 位置为 [sourceName].
     */
    private fun stop(
        thread: DebugThread,
        frame: DebugStackFrame?,
        line: Int,
        forced: StopReason?,
        hits: List<Int> = emptyList(),
        conditionError: String? = null,
        exception: DebugExceptionDetails? = null,
        sourceName: String = frame?.source?.shownEntry(line)?.name ?: this.sourceName,
        data: DataBreakpointHit? = null,
    ) {
        val event: DebugEvent.Stopped?
        var passed: DebugEvent.Continued? = null
        val ui = thread.role == DebugThreadRole.UI
        // The line as the frontend sees it: the original line of mapped generated code (P1.6). zh-CN: 前端看到的行: 有映射的生成代码为原始行 (P1.6).
        val shownLine = frame?.source?.shownLine(line) ?: line
        lock.lock()
        try {
            val session = session ?: return
            if (isClosed || thread.exited || thread.stopped) return
            val depth = thread.frames.size
            val pending = thread.pending
            var step = thread.step
            val skip = session.justMyCode && frame != null && frame.source.isInternal
            if (skip && step != null && step.kind != StepKind.INTO && step.reached(depth)) {
                step = StepRequest(StepKind.INTO, depth)
                thread.step = step
            }
            val reason = when {
                forced != null -> forced
                pending == PendingStop.ENTRY && frame != null && !frame.source.isInternal -> StopReason.ENTRY
                pending == PendingStop.PAUSE && !skip -> StopReason.PAUSE
                step != null && !skip && step.reached(depth) -> StopReason.STEP
                hits.isNotEmpty() -> StopReason.BREAKPOINT
                pending == PendingStop.FOLLOW -> null
                else -> return
            }
            // In mapped generated code a step goes on over lines with no original line (helpers of the compiler) and over
            // the other generated lines of the original line it started from, in the same frame (P1.6).
            // zh-CN: 在有映射的生成代码中, 单步越过没有原始行的行 (编译器的辅助代码), 以及同一帧中与起点同一原始行的其他生成行 (P1.6).
            if (reason == StopReason.STEP && hits.isEmpty() && frame != null && frame.source.original != null && step != null) {
                if (frame.source.shownEntry(line) === frame.source) return
                if (depth == step.depth && step.fromLine == shownLine && step.fromSourceName == sourceName) return
            }
            // The entry stop and a pause go on the same way over the lines with no original line, so they stop at the first
            // line of the original source (T306), not at a helper such as the "use strict" line of compiled TypeScript.
            // zh-CN: 入口停下与暂停同样越过没有原始行的行, 因而停在原始源的行上 (T306), 而不是编译产物 "use strict" 这类辅助代码的行.
            if ((reason == StopReason.ENTRY || reason == StopReason.PAUSE) && hits.isEmpty() && frame != null &&
                frame.source.original != null && frame.source.shownEntry(line) === frame.source
            ) return
            // A session that keeps the UI thread running (the editor, Q111 B) tells a stop of its own and lets it go on at
            // once, as with a pause time of zero; the UI thread does not follow other threads and does not make them follow.
            // zh-CN: 让界面线程保持运行的会话 (编辑器, Q111 B) 告知界面线程自身的停下并立即放行, 相当于暂停时长为零; 界面线程不跟随其他线程, 也不让其他线程跟随.
            if (ui && session.keepUiThreadRunning) {
                thread.pending = null
                thread.step = null
                if (reason == null) return
                event = DebugEvent.Stopped(executionId, thread.id, reason, sourceName, shownLine, false, hits, conditionError, exception, true, 0L, data)
                passed = DebugEvent.Continued(executionId, thread.id, allThreadsContinued = false, reason = ContinueReason.UI_THREAD_KEPT_RUNNING)
            } else {
                thread.stopped = true
                thread.stopReason = reason ?: StopReason.PAUSE
                thread.stopFrame = frame
                thread.stopSourceName = sourceName
                thread.stopLine = shownLine
                thread.stopDepth = depth
                thread.stopException = exception
                thread.pending = null
                thread.step = null
                // The UI thread may stay stopped for uiThreadPauseTimeoutMs, then goes on by itself (P1.8, D9).
                // zh-CN: 界面线程最多停留 uiThreadPauseTimeoutMs, 之后自行继续 (P1.8, D9).
                val timeout = session.uiThreadPauseTimeoutMs
                val remaining = if (ui && timeout > 0) timeout else null
                thread.uiPauseDeadline = if (remaining != null) System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(remaining) else 0L
                val stopAll = session.stopAllThreads
                if (stopAll && !allStopped) {
                    allStopped = true
                    threads.values.forEach { if (it !== thread && !it.stopped) it.pending = PendingStop.FOLLOW }
                }
                // A step or a pause that ends on a breakpoint also names it (DAP hitBreakpointIds).
                // zh-CN: 停在断点上的单步或暂停同样带上该断点 (DAP hitBreakpointIds).
                event = reason?.let {
                    DebugEvent.Stopped(executionId, thread.id, it, sourceName, shownLine, stopAll, hits, conditionError, exception, ui, remaining, data)
                }
            }
        } finally {
            lock.unlock()
        }
        // Data breakpoints that no longer watch are told before the stop (P10.2b, T228). zh-CN: 不再监视的数据断点在停下之前告知 (P10.2b, T228).
        dataBreakpoints.revalidate()
        if (passed != null) {
            event?.let(::emit)
            emit(passed)
            return
        }
        // A stopped UI thread is reported to the main thread watchdog before the event, so that a frontend told of the stop
        // finds it reported until the thread goes on (T112).
        // zh-CN: 停下的界面线程在发出事件之前就向主线程看门狗报告暂停, 因此得知停下的前端在线程继续之前都能看到该报告 (T112).
        if (ui) DebugCore.enterUiThreadPause()
        try {
            event?.let(::emit)
        } catch (t: Throwable) {
            if (ui) DebugCore.leaveUiThreadPause()
            throw t
        }
        awaitResume(thread)
    }

    // Waits until [thread] is released, running the work the frontend gives it meanwhile (variables, evaluation, P1.5). A
    // stopped UI thread, whose pause [stop] reported to the main thread watchdog, ends the report when it is released and goes
    // on by itself at its deadline (P1.8).
    // zh-CN: 等待 [thread] 被放行, 期间执行前端交给它的工作 (变量, 求值, P1.5). 停下的界面线程 (由 [stop] 向主线程看门狗报告了暂停) 在被放行时撤销报告,
    // 到期后自行继续 (P1.8).
    private fun awaitResume(thread: DebugThread) {
        val cx = Context.getCurrentContext()
        val ui = thread.role == DebugThreadRole.UI
        var timedOut: DebugEvent? = null
        lock.lock()
        try {
            while (thread.stopped) {
                val task = thread.tasks.removeFirstOrNull()
                if (task == null) {
                    val deadline = thread.uiPauseDeadline
                    if (deadline == 0L) {
                        resumed.await()
                        continue
                    }
                    val left = deadline - System.nanoTime()
                    if (left > 0) {
                        resumed.awaitNanos(left)
                        continue
                    }
                    timedOut = autoContinueLocked(thread)
                    break
                }
                if (cx == null) {
                    task.fail(DebugException(DebugError.NOT_STOPPED))
                    continue
                }
                lock.unlock()
                try {
                    task.run(cx)
                } finally {
                    lock.lock()
                }
                if (Thread.interrupted()) throw InterruptedException()
            }
        } catch (_: InterruptedException) {
            // The script is being stopped: leave the stop and end the script code of this thread.
            // zh-CN: 脚本正在被停止: 离开停下状态, 结束本线程的脚本代码.
            releaseLocked(thread)
            Thread.currentThread().interrupt()
            throw ScriptInterruptedException()
        } finally {
            failTasksLocked(thread)
            lock.unlock()
            if (ui) DebugCore.leaveUiThreadPause()
        }
        timedOut?.let(::emit)
    }

    // The time of the stopped UI thread [thread] ran out: it goes on with every thread in the "pause all" mode, alone
    // otherwise (P1.8, D9). zh-CN: 停下的界面线程 [thread] 时间已到: "全部暂停" 模式下与全部线程一起继续, 否则单独继续 (P1.8, D9).
    private fun autoContinueLocked(thread: DebugThread): DebugEvent? {
        val session = session
        if (session == null) {
            releaseLocked(thread)
            return null
        }
        val all = session.stopAllThreads
        if (all) {
            releaseAllLocked()
        } else {
            releaseLocked(thread)
            thread.pending = null
            thread.step = null
            resumed.signalAll()
        }
        return DebugEvent.Continued(executionId, thread.id, allThreadsContinued = all, reason = ContinueReason.UI_THREAD_TIMEOUT)
    }

    internal fun setExceptionFilters(session: DebugSession, filters: Set<ExceptionFilter>) {
        lock.withLock {
            checkLocked(session)
            session.exceptionFilters = filters.toSet()
        }
    }

    /**
     * An exception thrown in [frame] (P1.4, T55), with the prediction of the fork (Q31.3): the first callback for an exception
     * decides; "all" stops where it is thrown, "uncaught" when no JavaScript handler will catch it. With justMyCode an exception
     * of an internal source stops when it leaves for a frame of user code ([onThrowExit]).
     * zh-CN: [frame] 中抛出的异常 (P1.4, T55), 带 fork 的预测 (Q31.3): 同一异常以第一次回调为准; "全部" 停在抛出点, "未捕获" 在没有 JavaScript 处理器会捕获它时停下.
     * justMyCode 下内部源的异常在离开到用户代码帧时才停 ([onThrowExit]).
     */
    internal fun onException(cx: Context, thread: DebugThread, frame: DebugStackFrame, ex: Throwable, willBeCaught: Boolean) {
        val session = session ?: return
        val filters = session.exceptionFilters
        if (filters.isEmpty() || DebugExceptions.isControlFlow(ex)) return
        val keys = DebugExceptions.keysOf(ex)
        val seen = lock.withLock {
            if (findSeenLocked(keys) != null) return
            SeenException(keys, willBeCaught, DebugExceptions.stackOf(thread.frames), frame.sourceName, frame.shownLine).also(::rememberLocked)
        }
        val filter = when {
            !willBeCaught && ExceptionFilter.UNCAUGHT in filters -> ExceptionFilter.UNCAUGHT
            ExceptionFilter.ALL in filters -> ExceptionFilter.ALL
            else -> return
        }
        if (session.justMyCode && frame.source.isInternal) {
            thread.deferredException = DeferredException(seen, filter)
            return
        }
        stopOnException(cx, thread, frame, frame.line, ex, null, seen, filter, ExceptionStopKind.THROWN, uncaught = !willBeCaught)
    }

    /**
     * [frame], at [index] of the frames of [thread], exits by [ex] (P1.4). An exception deferred by justMyCode stops when it
     * leaves for a frame of user code, at the call there; the outermost frame stops for an exception that was not stopped and
     * not predicted to be caught (fallback, T55: an async function hands its exception to its driver, which the prediction
     * follows).
     * zh-CN: [frame] (位于 [thread] 帧列表的 [index]) 因 [ex] 退出 (P1.4). justMyCode 延后的异常离开到用户代码帧时停在那里的调用处; 最外层帧对没停过且未被预测为
     * 会被捕获的异常停下 (兜底, T55: async 函数把异常交给其驱动器, 预测已沿着它判断).
     */
    internal fun onThrowExit(cx: Context, thread: DebugThread, frame: DebugStackFrame, index: Int, ex: Throwable?) {
        val session = session ?: return
        val deferred = thread.deferredException
        val filters = session.exceptionFilters
        if (filters.isEmpty() || ex == null || DebugExceptions.isControlFlow(ex)) {
            thread.deferredException = null
            return
        }
        val frames = thread.frames
        val keys = DebugExceptions.keysOf(ex)
        if (deferred != null && deferred.seen.matches(keys)) {
            if (index == 0) {
                thread.deferredException = null
                return
            }
            val caller = frames[index - 1]
            if (caller.source.isInternal) return
            thread.deferredException = null
            while (frames.size > index) frames.removeAt(frames.lastIndex)
            val uncaught = !deferred.seen.willBeCaught
            stopOnException(cx, thread, caller, caller.line, ex, null, deferred.seen, deferred.filter, ExceptionStopKind.USER_FRAME, uncaught)
            return
        }
        if (index != 0 || (session.justMyCode && frame.source.isInternal)) return
        val seen = lock.withLock {
            val known = findSeenLocked(keys)
            if (known != null && (known.stopped || known.willBeCaught)) return
            known ?: SeenException(keys, false, DebugExceptions.stackOf(frames), frame.sourceName, frame.shownLine).also(::rememberLocked)
        }
        val filter = if (ExceptionFilter.UNCAUGHT in filters) ExceptionFilter.UNCAUGHT else ExceptionFilter.ALL
        stopOnException(cx, thread, frame, frame.line, ex, null, seen, filter, ExceptionStopKind.OUTERMOST_FRAME, uncaught = true)
    }

    /**
     * The microtask checkpoint of [thread] found [reason] rejected with no handler (P1.4, fallback of T55): stops, with no frame,
     * unless the exception stopped where it was thrown. The location is the throw seen earlier, else the `fileName` and
     * `lineNumber` of an error object.
     * zh-CN: [thread] 的微任务检查点发现 [reason] 被拒绝且无人处理 (P1.4, T55 的兜底): 停下 (无帧), 除非该异常已在抛出点停过. 位置取此前见过的抛出点,
     * 否则取错误对象的 `fileName` 与 `lineNumber`.
     */
    internal fun onUnhandledRejection(cx: Context, thread: DebugThread, reason: Any?) {
        val session = session ?: return
        val filters = session.exceptionFilters
        if (filters.isEmpty()) return
        val keys = DebugExceptions.keysOf(null, reason)
        val seen = lock.withLock {
            val known = findSeenLocked(keys)
            if (known?.stopped == true) return
            known ?: DebugExceptions.locationOf(reason).let { (name, line) ->
                // The error names the source Rhino compiled; show the original of a mapped line (P1.6).
                // zh-CN: 错误给出的是 Rhino 编译的源; 有映射的行显示为原始源 (P1.6).
                val entry = name?.let { sourcesByName[it] }
                SeenException(keys, false, "", entry?.shownEntry(line)?.name ?: name ?: sourceName, entry?.shownLine(line) ?: line).also(::rememberLocked)
            }
        }
        val filter = if (ExceptionFilter.UNCAUGHT in filters) ExceptionFilter.UNCAUGHT else ExceptionFilter.ALL
        stopOnException(cx, thread, null, seen.line, null, reason, seen, filter, ExceptionStopKind.UNHANDLED_REJECTION, uncaught = true, seen.sourceName)
    }

    private fun stopOnException(
        cx: Context,
        thread: DebugThread,
        frame: DebugStackFrame?,
        line: Int,
        ex: Throwable?,
        value: Any?,
        seen: SeenException,
        filter: ExceptionFilter,
        kind: ExceptionStopKind,
        uncaught: Boolean,
        sourceName: String = frame?.sourceName ?: seen.sourceName,
    ) {
        val details = DebugExceptions.details(cx, ex, value, seen.stackTrace, uncaught, filter, kind)
        seen.stopped = true
        stop(thread, frame, line, forced = StopReason.EXCEPTION, exception = details, sourceName = sourceName)
    }

    // The exceptions seen are few and short-lived: a linear search by identity. zh-CN: 见过的异常少且短命: 按同一性线性查找.
    private fun findSeenLocked(keys: List<Any>): SeenException? {
        for (i in seenExceptions.indices.reversed()) {
            val seen = seenExceptions[i]
            if (seen.matches(keys)) return seen
        }
        return null
    }

    private fun rememberLocked(seen: SeenException) {
        seenExceptions.removeAll { it.isCleared }
        while (seenExceptions.size >= DebugExceptions.MAX_SEEN) seenExceptions.removeAt(0)
        seenExceptions.add(seen)
    }

    /** The exception of a thread stopped by an exception (P1.4). zh-CN: 因异常停下的线程的异常 (P1.4). */
    internal fun exceptionInfo(session: DebugSession, threadId: Int): DebugExceptionDetails = lock.withLock {
        checkLocked(session)
        val thread = threadLocked(threadId)
        if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
        thread.stopException ?: throw DebugException(DebugError.NO_EXCEPTION)
    }

    internal fun resume(session: DebugSession, threadId: Int?) {
        val event = lock.withLock {
            checkLocked(session)
            if (threadId == null || session.stopAllThreads) {
                releaseAllLocked()
                DebugEvent.Continued(executionId, threadId ?: 0, allThreadsContinued = true)
            } else {
                val thread = threadLocked(threadId)
                releaseLocked(thread)
                thread.pending = null
                thread.step = null
                resumed.signalAll()
                DebugEvent.Continued(executionId, threadId, allThreadsContinued = false)
            }
        }
        emit(event)
    }

    // A step releases only the stepped thread; in the "pause all" mode the others stay stopped (P1.2). A stop with no frame
    // steps into the next line (P1.4).
    // zh-CN: 步进只放行被步进的线程; "全部暂停" 模式下其他线程保持停下 (P1.2). 无帧的停下按进入处理 (P1.4).
    internal fun step(session: DebugSession, threadId: Int, kind: StepKind) {
        lock.withLock {
            checkLocked(session)
            val thread = threadLocked(threadId)
            if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
            thread.step = StepRequest(if (thread.stopDepth == 0) StepKind.INTO else kind, thread.stopDepth, thread.stopSourceName, thread.stopLine)
            releaseLocked(thread)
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

    /** The frames of a stopped thread, the innermost first, internal ones included. zh-CN: 已停下线程的帧, 最内层在前, 含内部帧. */
    internal fun stackTrace(session: DebugSession, threadId: Int): List<DebugFrameInfo> = lock.withLock {
        checkLocked(session)
        val thread = threadLocked(threadId)
        if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
        thread.frames.asReversed().map { frameInfoLocked(thread, it) }
    }

    /**
     * A page of the frames of a stopped thread (DAP `stackTrace`, P1.5): [levels] frames from [startFrame], the innermost
     * first, 0 for a full page. With justMyCode the frames of internal sources are left out, except the one it stopped in.
     * zh-CN: 已停下线程的一页帧 (DAP `stackTrace`, P1.5): 从 [startFrame] 起的 [levels] 个帧, 最内层在前, 0 表示整页. justMyCode 时省略内部源的帧, 停下所在的帧除外.
     */
    internal fun stackFrames(session: DebugSession, threadId: Int, startFrame: Int, levels: Int): DebugStackPage = lock.withLock {
        checkLocked(session)
        if (startFrame < 0 || levels < 0) throw DebugException(DebugError.INVALID_ARGUMENTS)
        val thread = threadLocked(threadId)
        if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
        val frames = thread.frames.asReversed().let { all ->
            if (session.justMyCode) all.filter { !it.source.isInternal || it === thread.stopFrame } else all
        }
        val count = if (levels == 0) DebugInspector.MAX_FRAMES else minOf(levels, DebugInspector.MAX_FRAMES)
        val page = if (startFrame >= frames.size) emptyList() else frames.subList(startFrame, minOf(frames.size, startFrame + count))
        DebugStackPage(page.map { frameInfoLocked(thread, it) }, frames.size)
    }

    private fun frameInfoLocked(thread: DebugThread, frame: DebugStackFrame) =
        DebugFrameInfo(frame.functionName, frame.sourceName, frame.shownLine, frameIdLocked(thread, frame), frame.source.shownEntry(frame.line).isInternal)

    internal fun scopes(session: DebugSession, frameId: Int): List<DebugScopeInfo> {
        val handle = lock.withLock { frameLocked(session, frameId) }
        return runOn(session, handle.thread, DebugInspector.MAX_EVALUATE_MILLIS) { it.scopes(handle.frame!!) }
    }

    internal fun variables(session: DebugSession, reference: Int, filter: VariablesFilter?, start: Int, count: Int): List<DebugVariable> {
        if (start < 0 || count < 0) throw DebugException(DebugError.INVALID_ARGUMENTS)
        val handle = lock.withLock { handleLocked(session, reference) }
        val size = if (count == 0) DebugInspector.MAX_PAGE else minOf(count, DebugInspector.MAX_PAGE)
        return runOn(session, handle.thread, DebugInspector.MAX_EVALUATE_MILLIS) { it.variables(handle, filter, start, size) }
    }

    internal fun setVariable(session: DebugSession, reference: Int, name: String, value: String): DebugVariable {
        val handle = lock.withLock { handleLocked(session, reference) }
        return runOn(session, handle.thread, DebugInspector.MAX_EVALUATE_MILLIS) { it.setVariable(handle, name, value) }
    }

    internal fun evaluate(session: DebugSession, expression: String, frameId: Int?, context: EvaluateContext, timeoutMs: Long?): DebugEvaluation {
        val timeout = when {
            timeoutMs == null -> DebugInspector.MAX_EVALUATE_MILLIS
            timeoutMs <= 0 -> throw DebugException(DebugError.INVALID_ARGUMENTS)
            else -> minOf(timeoutMs, DebugInspector.MAX_EVALUATE_MILLIS)
        }
        val place = lock.withLock { placeLocked(session, frameId) } ?: throw DebugException(DebugError.NOT_STOPPED)
        return runOn(session, place.first, timeout) { it.evaluate(place.second, expression, context) }
    }

    internal fun completions(session: DebugSession, text: String, column: Int, line: Int?, frameId: Int?): List<DebugCompletionItem> {
        if (column < 1 || (line != null && line < 1)) throw DebugException(DebugError.INVALID_ARGUMENTS)
        val place = lock.withLock { placeLocked(session, frameId) } ?: return emptyList()
        return runOn(session, place.first, DebugInspector.MAX_EVALUATE_MILLIS) { it.completions(place.second, text, column, line) }
    }

    // The thread and frame of [frameId], or the first stopped thread (at its top level) when it is null.
    // zh-CN: [frameId] 所指的线程与帧; 为 null 时取第一个已停下的线程 (在其顶层).
    private fun placeLocked(session: DebugSession, frameId: Int?): Pair<DebugThread, DebugStackFrame?>? {
        if (frameId != null) return frameLocked(session, frameId).let { it.thread to it.frame }
        checkLocked(session)
        val thread = threads.values.firstOrNull { it.stopped && !it.exited } ?: return null
        return thread to null
    }

    /**
     * Runs [block] on [thread], which must be stopped, and waits for it at most [timeoutMillis] (and a second more for the
     * thread to take it). The debugger is off the Context meanwhile, so nothing stops, and script code that runs longer than
     * [timeoutMillis] fails ([DebugError.EVALUATION_TIMEOUT]). On the thread itself (a listener of [DebugEvent.Stopped]) it
     * runs at once.
     * zh-CN: 在必须已停下的 [thread] 上执行 [block], 最多等待 [timeoutMillis] (另加一秒供线程取走任务). 期间 Context 上没有调试器, 因此不会停下,
     * 运行超过 [timeoutMillis] 的脚本代码以 [DebugError.EVALUATION_TIMEOUT] 失败. 在该线程自身上 ([DebugEvent.Stopped] 的监听器) 立即执行.
     */
    internal fun <T> runOn(session: DebugSession, thread: DebugThread, timeoutMillis: Long, block: (DebugInspector) -> T): T {
        val task = DebugTask { cx -> DebugEvaluator.withoutDebugger(cx, timeoutMillis) { block(DebugInspector(cx, this, thread)) } }
        val inline = Thread.currentThread() === thread.thread
        val cx = if (inline) Context.getCurrentContext() else null
        lock.withLock {
            checkLocked(session)
            if (!thread.stopped || thread.exited || (inline && cx == null)) throw DebugException(DebugError.NOT_STOPPED)
            if (!inline) {
                thread.tasks.addLast(task)
                resumed.signalAll()
            }
        }
        if (cx != null) task.run(cx)
        return try {
            task.await(timeoutMillis + TASK_PICKUP_MILLIS)
        } catch (e: DebugException) {
            if (e.error == DebugError.EVALUATION_TIMEOUT) lock.withLock { thread.tasks.remove(task) }
            throw e
        } catch (e: DebugEvalTimeoutException) {
            throw DebugException(DebugError.EVALUATION_TIMEOUT, "timeout")
        } catch (e: Throwable) {
            if (DebugEvaluator.mustPropagate(e)) throw DebugException(DebugError.NOT_STOPPED)
            throw DebugException(DebugError.EVALUATION_FAILED, DebugEvaluator.messageOf(e))
        }
    }

    /**
     * Whether child [name] of a scope or a value can be watched for writes (3-Probe P10.2b): resolved on the stopped thread of
     * [reference] as [setVariable] finds what it changes, then given a dataId of this session.
     * zh-CN: 作用域或值的子项 [name] 能否被监视写入 (3-Probe P10.2b): 在 [reference] 所属的已停下线程上解析 (与 [setVariable] 查找修改对象的方式相同),
     * 然后分配本会话的 dataId.
     */
    internal fun dataBreakpointInfo(session: DebugSession, reference: Int, name: String): DataBreakpointTarget {
        val handle = lock.withLock { handleLocked(session, reference) }
        val resolution = runOn(session, handle.thread, DebugInspector.MAX_EVALUATE_MILLIS) { it.dataLocation(handle, name) }
        lock.withLock { checkLocked(session) }
        return dataBreakpoints.register(resolution)
    }

    internal fun setDataBreakpoints(session: DebugSession, requests: List<DataBreakpointRequest>): List<DataBreakpointInfo> {
        lock.withLock { checkLocked(session) }
        return dataBreakpoints.set(session, requests) { nextBreakpointId.getAndIncrement() }
    }

    // A stopped thread to install watches on, [preferred] when it is stopped. zh-CN: 用于安装监视的已停下线程, [preferred] 已停下时取它.
    internal fun stoppedThread(preferred: DebugThread?): DebugThread? = lock.withLock {
        if (preferred != null && preferred.stopped && !preferred.exited && threads[preferred.thread] === preferred) return preferred
        threads.values.firstOrNull { it.stopped && !it.exited }
    }

    internal fun dataBreakpointChanged(info: DataBreakpointInfo) = emit(DebugEvent.DataBreakpointChanged(executionId, info))

    internal fun newHandle(handle: DebugHandle): Int = lock.withLock { newHandleLocked(handle) }

    private fun newHandleLocked(handle: DebugHandle): Int {
        val thread = handle.thread
        if (!thread.stopped) throw DebugException(DebugError.NOT_STOPPED)
        val id = nextHandle++
        handles[id] = handle
        thread.handleIds += id
        return id
    }

    private fun frameIdLocked(thread: DebugThread, frame: DebugStackFrame): Int =
        thread.frameIds[frame] ?: newHandleLocked(DebugHandle.Frame(thread, frame)).also { thread.frameIds[frame] = it }

    private fun frameLocked(session: DebugSession, frameId: Int): DebugHandle.Frame {
        checkLocked(session)
        return handles[frameId] as? DebugHandle.Frame ?: throw DebugException(DebugError.NO_SUCH_FRAME)
    }

    private fun handleLocked(session: DebugSession, reference: Int): DebugHandle {
        checkLocked(session)
        val handle = handles[reference]
        if (handle == null || handle is DebugHandle.Frame) throw DebugException(DebugError.NO_SUCH_REFERENCE)
        return handle
    }

    // Leaves the stop of [thread]: its ids end and the work still queued fails (P1.5).
    // zh-CN: 离开 [thread] 的停下状态: 其 id 作废, 仍在排队的工作失败 (P1.5).
    private fun releaseLocked(thread: DebugThread) {
        thread.stopped = false
        thread.uiPauseDeadline = 0L
        for (id in thread.handleIds) handles.remove(id)
        thread.handleIds.clear()
        thread.frameIds.clear()
        failTasksLocked(thread)
    }

    private fun failTasksLocked(thread: DebugThread) {
        while (true) {
            val task = thread.tasks.removeFirstOrNull() ?: return
            task.fail(DebugException(DebugError.NOT_STOPPED))
        }
    }

    // A target held by a launch or for a child session starts when its frontend leaves; one of "debug run" waits on (P1.7).
    // zh-CN: 被启动或子会话持有的目标在其前端离开时开始运行; "调试运行" 的目标继续等待 (P1.7).
    internal fun detach(session: DebugSession) {
        val release = lock.withLock {
            if (this.session !== session) return
            this.session = null
            entryThread = null
            clearBreakpointsLocked()
            releaseAllLocked()
            holdReason != null && holdReason != DebugHoldReason.WAIT_FOR_DEBUGGER
        }
        holdListener?.onDetached(this)
        control { it.onDetached(this, session) }
        if (release) runCatching { releaseHold() }.onFailure { it.printStackTrace() }
    }

    // Ends the target: releases its threads and tells the frontend and the listeners (T32).
    // zh-CN: 结束目标: 放行其线程, 并通知前端与监听者 (T32).
    // A target closed while held (the last lease ended) starts without a debugger, like after a detach (P1.7).
    // zh-CN: 持有期间被关闭 (最后一个租约结束) 的目标不带调试器开始运行, 与分离后一致 (P1.7).
    internal fun close() {
        var held: DebugHeldStart? = null
        val ended = lock.withLock {
            if (isClosed) return
            isClosed = true
            held = takeHeldLocked()
            entryThread = null
            val session = session
            this.session = null
            clearBreakpointsLocked()
            releaseAllLocked()
            threads.values.forEach { it.exited = true }
            threads.clear()
            session
        }
        val event = DebugEvent.TargetExited(executionId, exitError)
        ended?.frontend?.let { deliver(it, event) }
        listeners.forEach { deliver(it, event) }
        ended?.let { session -> control { it.onDetached(this, session) } }
        holdListener?.onClosed(this)
        // Child scripts held for a session of their own start now; joined ones stay attached (P1.7, D19).
        // zh-CN: 为独立会话而持有的子脚本此时开始运行; 并入的子会话保持附加 (P1.7, D19).
        ended?.ended(detached = false)
        held?.run()?.printStackTrace()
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
                if (allStopped) {
                    it.pending = PendingStop.FOLLOW
                } else if (javaThread === entryThread) {
                    it.pending = PendingStop.ENTRY
                }
                if (javaThread === entryThread) entryThread = null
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
        releaseLocked(thread)
        thread.pending = null
        thread.step = null
    }

    private fun releaseAllLocked() {
        allStopped = false
        threads.values.forEach {
            releaseLocked(it)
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

        // The time a stopped thread may take to pick up work, on top of its time limit. zh-CN: 已停下线程取走工作可用的时间, 在其时限之外另加.
        private const val TASK_PICKUP_MILLIS = 1_000L
    }

}

/**
 * A frame of a stopped thread: [id] names it in `scopes` and `evaluate` until the thread continues (P1.5); [internal] is true
 * for a frame of an internal source (T43), which a frontend shows subtly.
 * zh-CN: 已停下线程的一个帧: [id] 在线程继续之前用于 `scopes` 与 `evaluate` (P1.5); 内部源 (T43) 的帧 [internal] 为 true, 前端以弱化样式显示.
 */
data class DebugFrameInfo(
    val functionName: String,
    val sourceName: String,
    val line: Int,
    val id: Int = 0,
    val internal: Boolean = false,
)
