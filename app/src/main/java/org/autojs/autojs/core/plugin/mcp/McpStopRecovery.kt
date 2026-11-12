package org.autojs.autojs.core.plugin.mcp

import kotlin.math.min

/**
 * Automatic recovery of an MCP Server that was force-stopped while its switch was on (docs/feedback-680/ROADMAP.md
 * D20, P17.2).
 *
 * ColorOS force-stops plugins when the user clears the recent apps from the home screen (`o-stop`), so the plugin
 * package comes back as stopped ([McpServerUiState.ACTIVATION_REQUIRED]) although nobody turned the server off in
 * AutoJs6. The host then tries to wake and reconnect the plugin once per stop ([Action.RECOVER]). Attempts back off
 * ([delayAfter]) so that a system that keeps stopping the plugin is not fought in a loop; in between, and when an
 * attempt fails, the drawer explains why the server stopped ([Action.EXPLAIN]). A quiet period ([QUIET_RESET_MS])
 * since the last attempt, or a switch the user turned on or off ([reset]), starts the schedule over.
 *
 * zh-CN: 开关为开时被强行停止的 MCP Server 的自动恢复 (docs/feedback-680/ROADMAP.md D20, P17.2).
 * ColorOS 在用户从桌面清理最近任务时会强行停止插件 (`o-stop`), 插件包因此回到 "已停止" 状态 ([McpServerUiState.ACTIVATION_REQUIRED]),
 * 尽管没有人在 AutoJs6 中关闭服务. 此时宿主每次停止只尝试一次唤醒并重新连接插件 ([Action.RECOVER]). 尝试之间按 [delayAfter]
 * 退避, 以免与反复停止插件的系统形成循环; 退避期间以及尝试失败时, 抽屉说明服务停止的原因 ([Action.EXPLAIN]). 距上次尝试已过
 * [QUIET_RESET_MS], 或用户打开 / 关闭了开关 ([reset]) 时, 重新开始计算.
 *
 * @param now monotonic clock in milliseconds (`SystemClock.elapsedRealtime` in the app, a fake clock in tests).
 */
class McpStopRecovery(private val now: () -> Long) {

    enum class Action {
        /** Not a stopped plugin behind a switch that is on: handle it as before. zh-CN: 不属于开关为开时插件被停止的情况, 按原有方式处理. */
        NONE,

        /** Wake and reconnect the plugin now. zh-CN: 立即唤醒并重新连接插件. */
        RECOVER,

        /** Keep the switch intent and explain why the server stopped; a later check may recover. zh-CN: 保留开关意图并说明服务停止的原因; 之后的检查可能恢复. */
        EXPLAIN,
    }

    private var attempts = 0
    private var lastAttemptAt = 0L

    /** Number of attempts in the current schedule. zh-CN: 当前计算周期内的尝试次数. */
    val attemptCount: Int
        get() = if (isQuiet()) 0 else attempts

    /**
     * What to do about a plugin found in state [inspected] while the switch is [switchOn] (on, and not turned off by
     * the user in AutoJs6).
     * zh-CN: 开关状态为 [switchOn] (为开且不是用户在 AutoJs6 中关闭) 时, 发现插件处于 [inspected] 状态应当如何处理.
     */
    fun decide(inspected: McpServerUiState?, switchOn: Boolean): Action = when {
        !switchOn || inspected != McpServerUiState.ACTIVATION_REQUIRED -> Action.NONE
        isDue() -> Action.RECOVER
        else -> Action.EXPLAIN
    }

    /** Whether the backoff lets an attempt start now. zh-CN: 退避是否允许现在开始一次尝试. */
    fun isDue(): Boolean = attempts == 0 || isQuiet() || now() - lastAttemptAt >= delayAfter(attempts)

    /** Records an attempt that starts now. zh-CN: 记录现在开始的一次尝试. */
    fun onAttempt() {
        if (isQuiet()) attempts = 0
        attempts++
        lastAttemptAt = now()
    }

    /** The user turned the switch on or off: the next stop is recovered at once. zh-CN: 用户打开或关闭了开关: 下一次停止立即恢复. */
    fun reset() {
        attempts = 0
    }

    private fun isQuiet(): Boolean = attempts > 0 && now() - lastAttemptAt >= QUIET_RESET_MS

    companion object {

        /** Wait after the first attempt. zh-CN: 第一次尝试之后的等待时间. */
        const val FIRST_DELAY_MS = 60_000L

        /** Longest wait between attempts. zh-CN: 两次尝试之间的最长等待时间. */
        const val MAX_DELAY_MS = 30 * 60_000L

        /** Time without attempts after which the schedule starts over. zh-CN: 无尝试经过此时长后重新开始计算. */
        const val QUIET_RESET_MS = 60 * 60_000L

        /**
         * Wait required after [attempts] attempts: none before the first, then [FIRST_DELAY_MS], doubling up to
         * [MAX_DELAY_MS].
         * zh-CN: 已尝试 [attempts] 次之后须等待的时间: 第一次之前不等待, 之后为 [FIRST_DELAY_MS], 逐次加倍, 最多 [MAX_DELAY_MS].
         */
        fun delayAfter(attempts: Int): Long = when {
            attempts <= 0 -> 0L
            attempts >= 16 -> MAX_DELAY_MS
            else -> min(FIRST_DELAY_MS shl (attempts - 1), MAX_DELAY_MS)
        }
    }
}
