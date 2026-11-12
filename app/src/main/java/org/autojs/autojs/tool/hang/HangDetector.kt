package org.autojs.autojs.tool.hang

import kotlin.math.max
import kotlin.math.min

/**
 * Decision core of the main thread watchdog (feedback-680 P14.2 / P14.3), free of Android types so that JVM tests can
 * drive it with any clock. The watchdog thread calls [onTick] about once per [Config.tickMillis] with the two system
 * clocks, posts a probe to the main thread whenever the result asks for one, and acts on the returned events.
 *
 * Clocks: `uptime` is `SystemClock.uptimeMillis()` (stops in deep sleep), `elapsed` is `SystemClock.elapsedRealtime()`
 * (keeps counting in deep sleep). A sleeping watchdog thread is resumed on the uptime clock, so a deep sleep makes the
 * elapsed gap large and leaves the uptime gap close to one tick, while a frozen or stopped process (cached app freezer,
 * `SIGSTOP`) makes the uptime gap large. The time a probe waits is measured on the uptime clock, and the frozen part of
 * a gap is taken off it, so neither a deep sleep nor a freeze counts as the main thread being blocked.
 *
 * zh-CN:
 *
 * 主线程看门狗的判定核心 (feedback-680 P14.2 / P14.3), 不含 Android 类型, JVM 测试可用任意时钟驱动. 看门狗线程大约每
 * [Config.tickMillis] 调用一次 [onTick], 传入两个系统时钟; 结果要求时向主线程投递探针, 并处理返回的事件.
 *
 * 时钟: `uptime` 是 `SystemClock.uptimeMillis()` (深度睡眠时停止), `elapsed` 是 `SystemClock.elapsedRealtime()` (深度睡眠
 * 时继续计时). 看门狗线程的休眠按 uptime 时钟恢复, 所以深度睡眠时 elapsed 间隔变大而 uptime 间隔仍接近一个心跳, 进程被冻结或
 * 停止 (缓存应用冻结, `SIGSTOP`) 时 uptime 间隔变大. 探针的等待时间按 uptime 时钟计算并扣除间隔中被冻结的部分, 所以深度睡眠
 * 与冻结都不会被算作主线程阻塞.
 */
class HangDetector(val config: Config = Config()) {

    data class Config(
        /** Interval between two heartbeats. zh-CN: 两次心跳的间隔. */
        val tickMillis: Long = 1_000L,
        /** A probe left unanswered this long makes a report. zh-CN: 探针这么久未被处理即生成报告. */
        val reportAfterMillis: Long = 10_000L,
        /** Uptime beyond one tick that counts as the process having been frozen. zh-CN: 超出一个心跳多少 uptime 算作进程曾被冻结. */
        val freezeSlackMillis: Long = 5_000L,
    )

    sealed interface Event {
        /**
         * The watchdog did not run for [frozenMillis] of awake time; [deepSleepMillis] is the deep sleep in the same gap.
         * zh-CN: 看门狗有 [frozenMillis] 的唤醒时间没有运行; [deepSleepMillis] 是同一间隔里的深度睡眠时间.
         */
        data class Frozen(val frozenMillis: Long, val deepSleepMillis: Long) : Event

        /** First report of an unanswered probe. zh-CN: 探针未被处理的首次报告. */
        data class Unresponsive(val blockedMillis: Long) : Event

        /** The restart threshold is reached (once per episode). zh-CN: 达到重启阈值 (每次卡死只报一次). */
        data class RestartDue(val blockedMillis: Long) : Event

        /** A reported episode ended. zh-CN: 已报告的卡死结束. */
        data class Recovered(val blockedMillis: Long) : Event
    }

    class Tick(val postProbe: Boolean, val events: List<Event>)

    private var mLastUptime = NONE
    private var mLastElapsed = NONE
    private var mProbePostedAt = NONE
    private var mReported = false
    private var mRestartDue = false

    /** Uptime at which the outstanding probe was posted, or -1. zh-CN: 未处理探针的投递时刻 (uptime), 没有时为 -1. */
    val probePostedAt: Long get() = mProbePostedAt

    /**
     * @param probeAnsweredAt uptime at which the main thread ran the outstanding probe, or -1 when it has not run yet
     * @param debuggerAttached a debugger may suspend any thread, so nothing is judged while one is attached
     * @param restartAfterMillis restart threshold, 0 or less when automatic restart is off
     *
     * zh-CN:
     * @param probeAnsweredAt 主线程处理未决探针的时刻 (uptime), 还没处理时为 -1
     * @param debuggerAttached 调试器可能挂起任何线程, 连接期间不作判定
     * @param restartAfterMillis 重启阈值, 关闭自动重启时为 0 或负数
     */
    fun onTick(uptime: Long, elapsed: Long, probeAnsweredAt: Long, debuggerAttached: Boolean, restartAfterMillis: Long): Tick {
        val lastUptime = mLastUptime
        val lastElapsed = mLastElapsed
        mLastUptime = uptime
        mLastElapsed = elapsed

        if (debuggerAttached) {
            resetEpisode()
            return Tick(postProbe = false, events = emptyList())
        }

        val events = ArrayList<Event>(2)
        if (lastUptime != NONE) {
            val uptimeGap = uptime - lastUptime
            val frozen = uptimeGap - config.tickMillis
            if (frozen > config.freezeSlackMillis) {
                val deepSleep = max(0L, (elapsed - lastElapsed) - uptimeGap)
                events.add(Event.Frozen(frozen, deepSleep))
                if (mProbePostedAt != NONE) {
                    // The main thread could not run the probe while the process was frozen.
                    // zh-CN: 进程被冻结期间主线程无法处理探针.
                    mProbePostedAt = min(uptime, mProbePostedAt + frozen)
                }
            }
        }

        if (mProbePostedAt == NONE || probeAnsweredAt != NONE) {
            if (mProbePostedAt != NONE && mReported) {
                val answeredAt = if (probeAnsweredAt in mProbePostedAt..uptime) probeAnsweredAt else uptime
                events.add(Event.Recovered(answeredAt - mProbePostedAt))
            }
            resetEpisode()
            mProbePostedAt = uptime
            return Tick(postProbe = true, events = events)
        }

        val blocked = uptime - mProbePostedAt
        if (blocked >= config.reportAfterMillis && !mReported) {
            mReported = true
            events.add(Event.Unresponsive(blocked))
        }
        if (restartAfterMillis > 0 && blocked >= max(restartAfterMillis, config.reportAfterMillis) && !mRestartDue) {
            mRestartDue = true
            events.add(Event.RestartDue(blocked))
        }
        return Tick(postProbe = false, events = events)
    }

    /**
     * Moves the gap baseline to now after the watchdog spent time on its own work (writing a report), so that the next
     * tick does not take that time for a freeze.
     * zh-CN: 看门狗在自身工作 (写报告) 上花了时间后, 把间隔基准移到现在, 以免下一次心跳把这段时间当成冻结.
     */
    fun rebase(uptime: Long, elapsed: Long) {
        mLastUptime = uptime
        mLastElapsed = elapsed
    }

    private fun resetEpisode() {
        mProbePostedAt = NONE
        mReported = false
        mRestartDue = false
    }

    companion object {
        const val NONE = -1L
    }
}
