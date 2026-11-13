package org.autojs.autojs.core.debug

/**
 * The control of one [DebugTarget] by one [DebugFrontend] ([DebugTarget.attach]). Its calls fail with
 * [DebugError.DETACHED] after [detach] or after the target ended.
 * zh-CN: 一个 [DebugFrontend] 对一个 [DebugTarget] 的控制 ([DebugTarget.attach]). [detach] 之后或目标结束之后, 其调用以 [DebugError.DETACHED] 失败.
 */
class DebugSession internal constructor(val target: DebugTarget, val frontend: DebugFrontend, stopAllThreads: Boolean) {

    /**
     * "Pause all" (true, the default) stops the other threads of the target at their next line when one thread stops;
     * "current thread only" (false) lets them run.
     * zh-CN: "全部暂停" (true, 默认) 在一个线程停下时让目标的其他线程在各自的下一行停下; "仅当前线程" (false) 让它们继续运行.
     */
    @Volatile
    var stopAllThreads: Boolean = stopAllThreads

    // Temporary line breakpoints for P1.2 acceptance, replaced by P1.3 (verification, conditions, hit counts, log points):
    // the lines of each source, sorted, matched by the exact source name.
    // zh-CN: P1.2 验收用的临时行断点, 由 P1.3 替换 (校验, 条件, 命中次数, 日志点): 每个源的行号 (已排序), 按源名称精确匹配.
    @Volatile
    private var breakpoints: Map<String, IntArray> = emptyMap()

    val isActive: Boolean get() = target.session === this

    /** Temporary until P1.3: replaces the breakpoints of [sourceName]. zh-CN: 临时实现, 直到 P1.3: 替换 [sourceName] 的断点. */
    @Synchronized
    fun setBreakpoints(sourceName: String, lines: Collection<Int>) {
        val sorted = lines.distinct().sorted().toIntArray()
        breakpoints = HashMap(breakpoints).apply { if (sorted.isEmpty()) remove(sourceName) else put(sourceName, sorted) }
    }

    internal fun hasBreakpoint(sourceName: String, line: Int): Boolean {
        val lines = breakpoints[sourceName] ?: return false
        return lines.binarySearch(line) >= 0
    }

    /** Resumes [threadId], or every thread when it is null or in the "pause all" mode. zh-CN: 恢复 [threadId]; 为 null 或 "全部暂停" 模式下恢复全部线程. */
    fun resume(threadId: Int? = null) = target.resume(this, threadId)

    /** Temporary until P1.4. zh-CN: 临时实现, 直到 P1.4. */
    fun step(threadId: Int, kind: StepKind) = target.step(this, threadId, kind)

    fun pause(threadId: Int? = null) = target.pause(this, threadId)

    fun threads() = target.threads()

    fun stackTrace(threadId: Int) = target.stackTrace(this, threadId)

    /** Gives up the control; stopped threads run again. zh-CN: 放弃控制; 已停下的线程恢复运行. */
    fun detach() = target.detach(this)

}
