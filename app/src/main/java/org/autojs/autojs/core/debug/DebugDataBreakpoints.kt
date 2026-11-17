package org.autojs.autojs.core.debug

import org.mozilla.javascript.Context
import org.mozilla.javascript.DataWatches
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Script
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.WithScope
import java.lang.ref.WeakReference
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * The access of a data breakpoint (DAP `DataBreakpointAccessType`); the core watches writes only (3-Probe P10.2b, T228).
 * zh-CN: 数据断点的访问类型 (DAP `DataBreakpointAccessType`); 调试核心只监视写入 (3-Probe P10.2b, T228).
 */
enum class DataAccessType(val key: String) {
    READ("read"),
    WRITE("write"),
    READ_WRITE("readWrite"),
    ;

    companion object {
        fun ofKey(key: String): DataAccessType? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Why a variable cannot be watched, or why a data breakpoint is not verified (3-Probe P10.2b, T228); [code] is the word of
 * the contract.
 * zh-CN: 变量不能监视的原因, 或数据断点未通过校验的原因 (3-Probe P10.2b, T228); [code] 为契约中的词.
 */
enum class DataBreakpointProblem(val code: String) {
    /** No such variable, or no own property of that name or index. zh-CN: 没有该变量, 或没有该名称或下标的自有属性. */
    NOT_FOUND("not_found"),

    /** A getter / setter property. zh-CN: getter / setter 属性. */
    ACCESSOR("accessor"),

    /** A property implemented in Java, such as `length` of an array. zh-CN: 由 Java 实现的属性, 例如数组的 `length`. */
    BUILT_IN("built_in"),

    /** A constant, `this`, or a non-writable property. zh-CN: 常量, `this`, 或不可写的属性. */
    READ_ONLY("read_only"),

    /** A Java object or field, a typed array, a Map / Set entry, a proxy. zh-CN: Java 对象或字段, 类型化数组, Map / Set 条目, Proxy. */
    NOT_SUPPORTED("not_supported"),

    /** The dataId was not given by [DebugSession.dataBreakpointInfo] of this session. zh-CN: dataId 不是本会话的 [DebugSession.dataBreakpointInfo] 给出的. */
    UNKNOWN_DATA_ID("unknown_data_id"),

    /** Read access was asked; only writes are watched. zh-CN: 请求了读访问; 只监视写入. */
    UNSUPPORTED_ACCESS_TYPE("unsupported_access_type"),

    INVALID_CONDITION("invalid_condition"),
    INVALID_HIT_CONDITION("invalid_hit_condition"),

    /** More than [DebugDataBreakpoints.MAX_DATA_BREAKPOINTS] in the session. zh-CN: 会话中超过 [DebugDataBreakpoints.MAX_DATA_BREAKPOINTS] 个. */
    LIMIT("limit"),

    /** An array element is watched only while a thread is stopped (its storage is rebuilt). zh-CN: 数组元素只在有线程停下时监视 (其存储会被重建). */
    NOT_STOPPED("not_stopped"),

    /** The frame of the variable exited, the property was deleted or became an accessor, or the object was collected. zh-CN: 变量所在的帧已退出, 属性被删除或改成访问器, 或对象已被回收. */
    GONE("gone"),
}

/**
 * Whether a variable can be watched (DAP `dataBreakpointInfo`): its [dataId], null with the [problem] when it cannot; the
 * [description] of the location (an expression such as `obj.x` or `list[3]` when known, else the name); the [accessTypes]
 * (`write` only, T228). A dataId holds for the session; [canPersist] is false.
 * zh-CN: 变量能否被监视 (DAP `dataBreakpointInfo`): 其 [dataId], 不能时为 null 并给出 [problem]; 位置的 [description] (已知时为 `obj.x`, `list[3]` 之类的表达式,
 * 否则为名称); [accessTypes] (只有 `write`, T228). dataId 在会话内有效; [canPersist] 为 false.
 */
data class DataBreakpointTarget(
    val dataId: String?,
    val description: String,
    val accessTypes: List<DataAccessType>,
    val problem: DataBreakpointProblem? = null,
) {
    val canPersist: Boolean get() = false
}

/**
 * A data breakpoint asked for (DAP `DataBreakpoint`): [accessType] null means write; [condition] and [hitCondition] work as
 * for line breakpoints (P1.3), the condition with the read-only name `$newValue` for the value written.
 * zh-CN: 请求的数据断点 (DAP `DataBreakpoint`): [accessType] 为 null 表示写入; [condition] 与 [hitCondition] 与行断点相同 (P1.3), 条件中可用只读名称
 * `$newValue` 读取写入的值.
 */
data class DataBreakpointRequest(
    val dataId: String,
    val accessType: DataAccessType? = null,
    val condition: String? = null,
    val hitCondition: String? = null,
)

/**
 * The state of a data breakpoint: [id] shares the numbering of line breakpoints (DAP `hitBreakpointIds`); [detail] is the
 * parser message of an invalid condition.
 * zh-CN: 数据断点的状态: [id] 与行断点共用编号 (DAP `hitBreakpointIds`); [detail] 为无效条件的解析器信息.
 */
data class DataBreakpointInfo(
    val id: Int,
    val dataId: String,
    val description: String,
    val verified: Boolean,
    val problem: DataBreakpointProblem? = null,
    val detail: String? = null,
)

/**
 * What a stop for data breakpoints tells (T227): the hit [breakpointIds], the [description] of the first one, its new
 * [value] as shown, where the write was ([sourceName], [line], as shown; null and -1 when unknown) and how many writes it
 * counted since the last line (a loop on one line, a built-in such as `Array.prototype.fill`).
 * zh-CN: 因数据断点停下时给出的内容 (T227): 命中的 [breakpointIds], 第一个的 [description], 其新值的显示文本 [value], 写入的位置 ([sourceName], [line],
 * 对前端显示的位置; 未知时为 null 与 -1), 以及自上一行以来计入的写入次数 (同一行内的循环, `Array.prototype.fill` 之类的内建函数).
 */
data class DataBreakpointHit(
    val breakpointIds: List<Int>,
    val description: String,
    val value: String,
    val sourceName: String?,
    val line: Int,
    val writes: Int,
)

internal fun dataProblemOf(reason: DataWatches.Unwatchable?): DataBreakpointProblem? = when (reason) {
    null -> null
    DataWatches.Unwatchable.NOT_FOUND -> DataBreakpointProblem.NOT_FOUND
    DataWatches.Unwatchable.ACCESSOR -> DataBreakpointProblem.ACCESSOR
    DataWatches.Unwatchable.BUILT_IN -> DataBreakpointProblem.BUILT_IN
    DataWatches.Unwatchable.READ_ONLY -> DataBreakpointProblem.READ_ONLY
    DataWatches.Unwatchable.NOT_SUPPORTED -> DataBreakpointProblem.NOT_SUPPORTED
}

/**
 * Where a data breakpoint watches, as resolved from a variable by [DebugInspector.dataLocation]: an own property ([key] a
 * name, symbol or index) of an object, or a variable ([variable]) of a scope; for a register local the scope is the view of
 * [frame], valid until it exits. Weak, so a dataId keeps nothing alive.
 * zh-CN: 数据断点监视的位置, 由 [DebugInspector.dataLocation] 从变量解析得到: 对象的自有属性 ([key] 为名称, 符号或下标), 或作用域的变量 ([variable]);
 * 寄存器局部变量的作用域是 [frame] 的视图, 在该帧退出前有效. 弱引用, 因此 dataId 不会让任何东西存活.
 */
internal class DataLocation(
    owner: Any,
    val key: Any,
    val variable: Boolean,
    val frame: DebugStackFrame?,
    val thread: DebugThread,
    val description: String,
) {
    private val ref = WeakReference(owner)

    val owner: Any? get() = ref.get()

    // An array element: watching it rebuilds the storage of the array. zh-CN: 数组元素: 监视它会重建数组的存储.
    val element: Boolean get() = !variable && key is Int

    // A register stays the view its frame entered with until the frame exits (onExit clears the scope of the frame).
    // zh-CN: 寄存器在帧退出前一直是帧进入时的视图 (onExit 会清掉帧的作用域).
    val alive: Boolean
        get() {
            val owner = owner ?: return false
            return frame == null || frame.scope === owner
        }

    fun sameAs(other: DataLocation): Boolean {
        val owner = owner ?: return false
        return other.variable == variable && other.key == key && other.owner === owner
    }
}

/** A variable resolved for [DebugSession.dataBreakpointInfo]. zh-CN: 为 [DebugSession.dataBreakpointInfo] 解析的变量. */
internal class DataResolution(val location: DataLocation?, val description: String, val problem: DataBreakpointProblem?)

/**
 * The writes a thread saw since its last line event (T227), kept by the thread itself ([DebugThread.dataWrites]): one entry
 * per data breakpoint, with the last value and the frame and line of the last write.
 * zh-CN: 线程自上一个行事件以来遇到的写入 (T227), 由线程自己保存 ([DebugThread.dataWrites]): 每个数据断点一项, 记最后的值与最后一次写入的帧和行.
 */
internal class DataWrites {

    class Entry(val breakpoint: DataBreakpoint, var value: Any?, var frame: DebugStackFrame?, var line: Int) {
        var count = 1
    }

    val entries = ArrayList<Entry>(2)

    fun add(breakpoint: DataBreakpoint, value: Any?, frame: DebugStackFrame?) {
        val line = frame?.line ?: -1
        for (e in entries) {
            if (e.breakpoint !== breakpoint) continue
            e.count++
            e.value = value
            e.frame = frame
            e.line = line
            return
        }
        entries += Entry(breakpoint, value, frame, line)
    }
}

/**
 * One data breakpoint of a session (3-Probe P10.2b): the listener of its watch. Hits count writes (T227): a condition that
 * holds counts all the writes seen since the last line, and the hit count matches when any of those counts does.
 * zh-CN: 会话中的一个数据断点 (3-Probe P10.2b): 也是其监视的监听器. 命中按写入计数 (T227): 条件成立时计入自上一行以来的全部写入, 其中任一计数满足命中次数条件即算满足.
 */
internal class DataBreakpoint(
    val id: Int,
    val dataId: String,
    val location: DataLocation?,
    val request: DataBreakpointRequest,
    private val table: DebugDataBreakpoints,
) : DataWatches.Listener {

    val condition: String? = request.condition?.takeIf { it.isNotBlank() }

    var hitCondition: HitCondition? = null

    // Compiled on first use by a script thread; two threads may both compile it. zh-CN: 由脚本线程首次使用时编译; 两个线程可能都编译一次.
    @Volatile
    var conditionScript: Script? = null

    val hits = AtomicInteger()

    @Volatile
    var watch: DataWatches.Watch? = null

    @Volatile
    var problem: DataBreakpointProblem? = null

    var detail: String? = null

    @Volatile
    var removed = false

    // When the last note about a write of another thread was sent (System.nanoTime), 0 for never.
    // zh-CN: 上一次发出 "其他线程写入" 说明的时间 (System.nanoTime), 0 表示从未发出.
    @Volatile
    var noticeAt = 0L

    val description: String get() = location?.description ?: dataId

    val live: Boolean get() = watch != null && problem == null && !removed

    fun info() = DataBreakpointInfo(id, dataId, description, watch != null && problem == null, problem, detail)

    fun hit(writes: Int): Boolean {
        val to = hits.addAndGet(writes)
        return hitCondition?.matchesAny(to - writes + 1, to) ?: true
    }

    fun cancel() {
        removed = true
        watch?.cancel()
    }

    override fun onWrite(cx: Context?, watch: DataWatches.Watch, newValue: Any?) = table.written(this, cx, newValue)

}

/**
 * The data breakpoints of a [DebugTarget] for its session (3-Probe P10.2b, T227 / T228). A watch reports a write on the
 * writing thread, possibly inside a built-in or a slot map lock; a thread of this target notes it and stops at its next line
 * event (or when its last frame exits), a thread of another target or with no Context only sends a note, and the debugger's
 * own writes (setting a variable, the console, conditions) run with [DebugEvalGuard.Run] as the context data and are left
 * out. With no data breakpoint nothing is watched and the line path reads one more field of the thread.
 * zh-CN: [DebugTarget] 为其会话保存的数据断点 (3-Probe P10.2b, T227 / T228). 监视在写入的线程上报告写入, 可能位于内建函数或槽表的锁之内; 本目标的线程记下写入,
 * 在其下一个行事件 (或最后一帧退出时) 停下; 其他目标的线程或没有 Context 的线程只发出一条说明; 调试器自己的写入 (改变量值, 控制台, 条件) 运行时上下文数据为
 * [DebugEvalGuard.Run], 不计入. 没有数据断点时什么都不监视, 行事件路径只多读线程的一个字段.
 */
internal class DebugDataBreakpoints(private val target: DebugTarget) {

    private val monitor = Any()

    // Serializes [set], which may run on a stopped thread. zh-CN: 串行化 [set], 它可能在已停下的线程上执行.
    private val setLock = Any()

    // dataId -> location, in the order given out; guarded by [monitor]. zh-CN: dataId -> 位置, 按发放顺序; 由 [monitor] 保护.
    private val locations = LinkedHashMap<String, DataLocation>()

    private var active: List<DataBreakpoint> = emptyList()

    private var nextDataId = 1

    // The number of live watches, read without the monitor. zh-CN: 有效监视的个数, 不取 monitor 读取.
    @Volatile
    private var liveCount = 0

    fun register(resolution: DataResolution): DataBreakpointTarget {
        val location = resolution.location ?: return DataBreakpointTarget(null, resolution.description, emptyList(), resolution.problem)
        val dataId = synchronized(monitor) {
            locations.entries.firstOrNull { it.value.sameAs(location) }?.key ?: run {
                pruneLocked()
                "data-${nextDataId++}".also { locations[it] = location }
            }
        }
        return DataBreakpointTarget(dataId, location.description, WRITE_ONLY)
    }

    // Drops the locations of collected objects, then the oldest unused ones beyond [MAX_LOCATIONS].
    // zh-CN: 丢弃对象已被回收的位置, 然后丢弃超出 [MAX_LOCATIONS] 的最早的未用位置.
    private fun pruneLocked() {
        val used = active.mapTo(HashSet()) { it.dataId }
        locations.entries.removeAll { it.key !in used && it.value.owner == null }
        val iterator = locations.entries.iterator()
        while (locations.size >= MAX_LOCATIONS && iterator.hasNext()) {
            if (iterator.next().key !in used) iterator.remove()
        }
    }

    /**
     * Replaces the data breakpoints (DAP `setDataBreakpoints`). One that is asked for again unchanged keeps its id, watch and
     * hit count; the others are new. Watches are installed on a stopped thread when there is one (preferring the thread the
     * dataId came from), as watching an array element rebuilds the array; otherwise an element is left [DataBreakpointProblem.NOT_STOPPED].
     * zh-CN: 替换数据断点 (DAP `setDataBreakpoints`). 原样再次请求的保留其 id, 监视与命中计数; 其余为新建. 有已停下的线程时在该线程上安装监视 (优先取 dataId
     * 来源的线程), 因为监视数组元素会重建数组; 否则数组元素为 [DataBreakpointProblem.NOT_STOPPED].
     */
    fun set(session: DebugSession, requests: List<DataBreakpointRequest>, newId: () -> Int): List<DataBreakpointInfo> = synchronized(setLock) {
        val next = ArrayList<DataBreakpoint>(requests.size)
        val install = ArrayList<DataBreakpoint>()
        val removed: List<DataBreakpoint>
        synchronized(monitor) {
            val unused = active.toMutableList()
            var slots = MAX_DATA_BREAKPOINTS
            for (request in requests) {
                val kept = unused.firstOrNull { it.request == request && it.live && it.location?.alive == true }
                if (kept != null) {
                    unused.remove(kept)
                    next += kept
                    slots--
                    continue
                }
                val bp = DataBreakpoint(newId(), request.dataId, locations[request.dataId], request, this)
                validate(bp)
                if (bp.problem == null) {
                    if (slots > 0) {
                        install += bp
                        slots--
                    } else {
                        bp.problem = DataBreakpointProblem.LIMIT
                    }
                }
                next += bp
            }
            removed = unused
        }
        removed.forEach { it.cancel() }
        install(session, install)
        synchronized(monitor) {
            active = next
            liveCount = next.count { it.live }
        }
        next.map { it.info() }
    }

    // The checks that need no thread: the dataId, the access type, the texts. zh-CN: 不需要线程的检查: dataId, 访问类型, 文本.
    private fun validate(bp: DataBreakpoint) {
        val request = bp.request
        val location = bp.location
        bp.problem = when {
            location == null -> DataBreakpointProblem.UNKNOWN_DATA_ID
            request.accessType != null && request.accessType != DataAccessType.WRITE -> DataBreakpointProblem.UNSUPPORTED_ACCESS_TYPE
            !location.alive -> DataBreakpointProblem.GONE
            else -> null
        }
        if (bp.problem != null) return
        request.hitCondition?.takeIf { it.isNotBlank() }?.let { text ->
            bp.hitCondition = runCatching { HitCondition.parse(text) }.getOrNull() ?: run {
                bp.problem = DataBreakpointProblem.INVALID_HIT_CONDITION
                return
            }
        }
        bp.condition?.let { condition ->
            Breakpoint.syntaxError(Breakpoint.expressionSource(condition))?.let {
                bp.problem = DataBreakpointProblem.INVALID_CONDITION
                bp.detail = it
            }
        }
    }

    private fun install(session: DebugSession, list: List<DataBreakpoint>) {
        if (list.isEmpty()) return
        val thread = target.stoppedThread(list.first().location?.thread)
        if (thread != null) {
            try {
                target.runOn(session, thread, DebugInspector.MAX_EVALUATE_MILLIS) { list.forEach { installOne(it, stopped = true) } }
                return
            } catch (e: DebugException) {
                // The thread went on meanwhile. zh-CN: 线程在此期间继续运行了.
                if (e.error != DebugError.NOT_STOPPED) throw e
            }
        }
        list.forEach { if (it.watch == null && it.problem == null) installOne(it, stopped = false) }
    }

    private fun installOne(bp: DataBreakpoint, stopped: Boolean) {
        val location = bp.location ?: return
        val owner = location.owner
        if (owner == null || !location.alive) {
            bp.problem = DataBreakpointProblem.GONE
            return
        }
        if (location.element && !stopped) {
            bp.problem = DataBreakpointProblem.NOT_STOPPED
            return
        }
        val watch = if (location.variable) {
            DataWatches.watchVariable(owner as VarScope, location.key as String, bp)
        } else {
            DataWatches.watchProperty(owner as Scriptable, location.key, bp)
        }
        if (watch == null) {
            val reason = if (location.variable) {
                DataWatches.checkVariable(owner as VarScope, location.key as String)
            } else {
                DataWatches.checkProperty(owner as Scriptable, location.key)
            }
            bp.problem = dataProblemOf(reason) ?: DataBreakpointProblem.NOT_SUPPORTED
            return
        }
        bp.watch = watch
        if (watch.isRegister) location.frame?.dataWatched = true
    }

    /** Called by a watch on the writing thread: notes the write and returns. zh-CN: 由监视在写入的线程上调用: 记下写入后返回. */
    fun written(bp: DataBreakpoint, cx: Context?, value: Any?) {
        val data = cx?.debuggerContextData
        if (data is DebugEvalGuard.Run) return
        if (data is DebugThread && data.target === target && !data.exited && data.thread === Thread.currentThread()) {
            val writes = data.dataWrites ?: DataWrites().also { data.dataWrites = it }
            writes.add(bp, value, data.frames.lastOrNull())
            return
        }
        notice(bp)
    }

    // A write of a thread that does not stop for this target: one note per breakpoint at most every NOTICE_NANOS, sent by
    // another thread, as the writing one may hold a lock. zh-CN: 不为本目标停下的线程的写入: 每个断点至多每 NOTICE_NANOS 一条说明, 由另一个线程发出,
    // 因为写入的线程可能持有锁.
    private fun notice(bp: DataBreakpoint) {
        val now = System.nanoTime()
        val last = bp.noticeAt
        if (last != 0L && now - last < NOTICE_NANOS) return
        bp.noticeAt = now
        val text = "Data breakpoint ${bp.id} (${bp.description}) was written on thread \"${Thread.currentThread().name}\", " +
                "which is not a thread of this debugged script, so it did not stop there."
        notices.execute { runCatching { target.output(OutputCategory.CONSOLE, text) } }
    }

    /** The result of [check] for a stop. zh-CN: [check] 的结果, 用于停下. */
    class Check(val ids: List<Int>, val conditionError: String?, val hit: DataBreakpointHit)

    /**
     * Checks the writes a thread saw, on that thread with the debugger on ([frame] is its top frame): the condition of each
     * data breakpoint with `$newValue` (an error stops, with its message), then the hit count. Null when none stops.
     * zh-CN: 在线程自身上 (调试器在位, [frame] 为其栈顶帧) 检查它遇到的写入: 先以 `$newValue` 求各数据断点的条件 (出错即停下, 并带上错误信息), 再看命中次数.
     * 没有断点停下时为 null.
     */
    fun check(cx: Context, frame: DebugStackFrame, writes: DataWrites): Check? {
        var ids: ArrayList<Int>? = null
        var conditionError: String? = null
        var first: DataWrites.Entry? = null
        for (w in writes.entries) {
            val bp = w.breakpoint
            if (!bp.live) continue
            val condition = bp.condition
            if (condition != null) {
                var error: String? = null
                val holds = try {
                    holds(cx, frame, bp, condition, w.value)
                } catch (e: RuntimeException) {
                    if (DebugEvaluator.mustPropagate(e)) throw e
                    error = DebugEvaluator.messageOf(e)
                    false
                }
                if (error != null) {
                    if (conditionError == null) conditionError = error
                } else if (!holds || !bp.hit(w.count)) {
                    continue
                }
            } else if (!bp.hit(w.count)) {
                continue
            }
            ids = (ids ?: ArrayList(1)).apply { add(bp.id) }
            if (first == null) first = w
        }
        val w = first ?: return null
        val shown = w.frame?.takeIf { w.line >= 0 }?.source
        val hit = DataBreakpointHit(
            breakpointIds = ids!!,
            description = w.breakpoint.description,
            value = valueText(cx, w.value),
            sourceName = shown?.shownEntry(w.line)?.name,
            line = shown?.shownLine(w.line) ?: -1,
            writes = w.count,
        )
        return Check(ids, conditionError, hit)
    }

    // The condition in the top frame, with `$newValue` in front of its scope. zh-CN: 在栈顶帧中求条件, 其作用域前面加上 `$newValue`.
    private fun holds(cx: Context, frame: DebugStackFrame, bp: DataBreakpoint, condition: String, value: Any?): Boolean =
        DebugEvaluator.withoutDebugger(cx, DebugEvaluator.BREAKPOINT_TIMEOUT_MILLIS) {
            val script = bp.conditionScript
                ?: DebugEvaluator.compileExpression(cx, condition, "<condition>").also { bp.conditionScript = it }
            val scope = frame.evalScope(cx) ?: throw IllegalStateException("no scope")
            val names = NativeObject()
            names.defineProperty(NEW_VALUE, value, ScriptableObject.READONLY or ScriptableObject.PERMANENT)
            ScriptRuntime.toBoolean(script.exec(cx, WithScope(scope, names), frame.thisObj))
        }

    private fun valueText(cx: Context, value: Any?): String = try {
        DebugEvaluator.withoutDebugger(cx, DebugEvaluator.BREAKPOINT_TIMEOUT_MILLIS) { DebugValueFormatter.display(value) }
    } catch (e: RuntimeException) {
        if (DebugEvaluator.mustPropagate(e)) throw e
        "{${DebugEvaluator.messageOf(e)}}"
    }

    /**
     * Checks that the watches still hold (T228): a deleted property, one that became an accessor, a collected object, an
     * exited frame. Called before a stop is sent and when the list is set; sends [DebugEvent.DataBreakpointChanged].
     * zh-CN: 检查监视是否仍然有效 (T228): 属性被删除或改成访问器, 对象已被回收, 帧已退出. 在发出停下之前与设置列表时调用; 发出 [DebugEvent.DataBreakpointChanged].
     */
    fun revalidate() {
        if (liveCount == 0) return
        gone { bp -> bp.watch?.isValid != true || bp.location?.alive != true }
    }

    /** [frame] exited: the watches of its register locals end. zh-CN: [frame] 已退出: 其寄存器局部变量的监视结束. */
    fun frameExited(frame: DebugStackFrame) {
        if (liveCount == 0) return
        gone { bp -> bp.location?.frame === frame }
    }

    private inline fun gone(test: (DataBreakpoint) -> Boolean) {
        var changed: ArrayList<DataBreakpointInfo>? = null
        synchronized(monitor) {
            for (bp in active) {
                if (!bp.live || !test(bp)) continue
                bp.problem = DataBreakpointProblem.GONE
                bp.watch?.cancel()
                changed = (changed ?: ArrayList(1)).apply { add(bp.info()) }
            }
            if (changed != null) liveCount = active.count { it.live }
        }
        changed?.forEach(target::dataBreakpointChanged)
    }

    /** The session ended: every watch ends and the dataIds are forgotten. zh-CN: 会话结束: 全部监视结束, dataId 作废. */
    fun clear() {
        val ended = synchronized(monitor) {
            val list = active
            active = emptyList()
            locations.clear()
            liveCount = 0
            list
        }
        ended.forEach { it.cancel() }
    }

    companion object {

        /** The data breakpoints of a session (T228). zh-CN: 每个会话的数据断点上限 (T228). */
        const val MAX_DATA_BREAKPOINTS = 32

        /** The read-only name of the value written, in a condition. zh-CN: 条件中表示写入值的只读名称. */
        const val NEW_VALUE = "\$newValue"

        // The dataIds kept per session. zh-CN: 每个会话保留的 dataId 数.
        private const val MAX_LOCATIONS = 256

        private const val NOTICE_NANOS = 5_000_000_000L

        private val WRITE_ONLY = listOf(DataAccessType.WRITE)

        private val notices: ExecutorService by lazy {
            Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "debug-data-notice").apply { isDaemon = true } }
        }

    }

}
