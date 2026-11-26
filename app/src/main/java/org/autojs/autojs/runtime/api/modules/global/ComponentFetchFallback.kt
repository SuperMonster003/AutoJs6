package org.autojs.autojs.runtime.api.modules.global

import android.util.Log
import org.autojs.autojs.runtime.api.modules.global.GlobalValues.ComponentFetchMode
import org.autojs.autojs.runtime.exception.ScriptInterruptedException

/**
 * How currentPackage / currentActivity / currentComponent read their value (docs/feedback-680/ROADMAP.md P28.1, T9).
 * An explicit mode calls its source directly, so an exception of that source reaches the script as before. The automatic
 * mode tries Shizuku, root and accessibility in turn and returns the first non-empty value; a source that throws (for
 * example DeadObjectException from a Shizuku user service that has just died) is logged at debug level and skipped, and
 * when every source throws or has nothing, the result is "", as when no source could read anything. Interrupting the
 * script is never swallowed. The current `Global` and the new script module layer (`GlobalModule`) both read through
 * [fetch].
 *
 * zh-CN: currentPackage / currentActivity / currentComponent 的取值方式 (docs/feedback-680/ROADMAP.md P28.1, T9). 显式指定的模式直接调用对应来源,
 * 其异常照旧抛给脚本. 自动模式依次尝试 Shizuku, root 与无障碍, 返回第一个非空值; 抛出异常的来源 (例如刚死亡的 Shizuku 用户服务抛出的
 * DeadObjectException) 记一条调试日志后跳过, 全部来源都抛异常或取不到值时返回 "", 与各来源都取不到值时相同. 脚本被中断时不吞掉中断. 现有
 * `Global` 与新脚本模块层 (`GlobalModule`) 都经 [fetch] 取值.
 */
internal object ComponentFetchFallback {

    private const val TAG = "ComponentFetchFallback"

    /** A failing source is logged at most once a minute; the failures in between are counted in the next log. */
    private const val LOG_INTERVAL_NANOS = 60_000_000_000L

    enum class Source(val id: String) { SHIZUKU("shizuku"), ROOT("root"), ACCESSIBILITY("accessibility") }

    /** Receives a source failure of the automatic mode, with the failures of that source not logged since its last log. */
    fun interface DebugSink {
        fun log(function: String, source: Source, e: Exception, unlogged: Int)
    }

    private val sharedThrottle = LogThrottle(LOG_INTERVAL_NANOS)

    /** The value of [function] (named in the debug log) read as [mode] says. */
    @JvmStatic
    @JvmOverloads
    fun fetch(
        function: String,
        mode: ComponentFetchMode,
        shizuku: () -> String,
        root: () -> String,
        accessibility: () -> String,
        sink: DebugSink = LogcatSink,
        throttle: LogThrottle = sharedThrottle,
    ): String = when (mode) {
        ComponentFetchMode.ACCESSIBILITY -> accessibility()
        ComponentFetchMode.SHIZUKU -> shizuku()
        ComponentFetchMode.ROOT -> root()
        ComponentFetchMode.AUTOMATISM -> firstAvailable(
            function,
            listOf(Source.SHIZUKU to shizuku, Source.ROOT to root, Source.ACCESSIBILITY to accessibility),
            sink,
            throttle,
        )
    }

    /** The first non-empty value of [sources] in order, skipping the sources that throw; "" when none has a value. */
    @JvmStatic
    fun firstAvailable(function: String, sources: List<Pair<Source, () -> String>>, sink: DebugSink, throttle: LogThrottle): String {
        for ((source, read) in sources) {
            val value = try {
                read()
            } catch (e: Exception) {
                if (ScriptInterruptedException.causedByInterrupt(e)) throw e
                throttle.admit(source)?.let { unlogged -> sink.log(function, source, e, unlogged) }
                continue
            }
            if (value.isNotEmpty()) return value
        }
        return ""
    }

    /**
     * Lets the first failure of each source through, then at most one per [intervalNanos] (by [clock]), and counts the
     * failures held back in between.
     * zh-CN: 每个来源的第一次失败直接放行, 之后每 [intervalNanos] (按 [clock]) 最多放行一次, 并统计期间被压下的失败次数.
     */
    class LogThrottle(private val intervalNanos: Long, private val clock: () -> Long = System::nanoTime) {

        private val loggedAt = LongArray(Source.entries.size)
        private val logged = BooleanArray(Source.entries.size)
        private val heldBack = IntArray(Source.entries.size)

        /** The failures of [source] held back since its last log when this one is to be logged, or null when it is held back. */
        @Synchronized
        fun admit(source: Source): Int? {
            val i = source.ordinal
            val now = clock()
            if (logged[i] && now - loggedAt[i] < intervalNanos) {
                heldBack[i]++
                return null
            }
            logged[i] = true
            loggedAt[i] = now
            return heldBack[i].also { heldBack[i] = 0 }
        }
    }

    private object LogcatSink : DebugSink {
        override fun log(function: String, source: Source, e: Exception, unlogged: Int) {
            val more = if (unlogged > 0) " ($unlogged more failures since the last log)" else ""
            try {
                Log.d(TAG, "$function: the ${source.id} source failed, trying the next source$more", e)
            } catch (_: RuntimeException) {
                // No android.util.Log on the plain JVM (unit tests).
            }
        }
    }

}
