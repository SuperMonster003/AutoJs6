package org.autojs.autojs.core.plugin.mcp

import org.autojs.autojs.core.plugin.PluginStopRecovery

/**
 * Automatic recovery of an MCP Server that was force-stopped while its switch was on (docs/feedback-680/ROADMAP.md
 * D20, P17.2): the MCP view of the shared [PluginStopRecovery], where a stopped plugin is one in
 * [McpServerUiState.ACTIVATION_REQUIRED]. The schedule (attempts, backoff, quiet reset) lives in [PluginStopRecovery],
 * which the debug service of 3-Probe Debugger uses as well (3-Probe Q148 A).
 *
 * zh-CN: 开关为开时被强行停止的 MCP Server 的自动恢复 (docs/feedback-680/ROADMAP.md D20, P17.2): 共用的 [PluginStopRecovery] 在 MCP
 * 一侧的视图, 插件处于 [McpServerUiState.ACTIVATION_REQUIRED] 即为被停止. 计算 (尝试次数, 退避, 静默重置) 在 [PluginStopRecovery] 中,
 * 3-Probe Debugger 的调试服务也使用它 (3-Probe Q148 A).
 *
 * @param now monotonic clock in milliseconds (`SystemClock.elapsedRealtime` in the app, a fake clock in tests).
 */
class McpStopRecovery(now: () -> Long) {

    enum class Action {
        /** Not a stopped plugin behind a switch that is on: handle it as before. zh-CN: 不属于开关为开时插件被停止的情况, 按原有方式处理. */
        NONE,

        /** Wake and reconnect the plugin now. zh-CN: 立即唤醒并重新连接插件. */
        RECOVER,

        /** Keep the switch intent and explain why the server stopped; a later check may recover. zh-CN: 保留开关意图并说明服务停止的原因; 之后的检查可能恢复. */
        EXPLAIN,
    }

    private val schedule = PluginStopRecovery(now)

    /** Number of attempts in the current schedule. zh-CN: 当前计算周期内的尝试次数. */
    val attemptCount: Int
        get() = schedule.attemptCount

    /**
     * What to do about a plugin found in state [inspected] while the switch is [switchOn] (on, and not turned off by
     * the user in AutoJs6).
     * zh-CN: 开关状态为 [switchOn] (为开且不是用户在 AutoJs6 中关闭) 时, 发现插件处于 [inspected] 状态应当如何处理.
     */
    fun decide(inspected: McpServerUiState?, switchOn: Boolean): Action =
        when (schedule.decide(inspected == McpServerUiState.ACTIVATION_REQUIRED, switchOn)) {
            PluginStopRecovery.Action.NONE -> Action.NONE
            PluginStopRecovery.Action.RECOVER -> Action.RECOVER
            PluginStopRecovery.Action.EXPLAIN -> Action.EXPLAIN
        }

    /** Whether the backoff lets an attempt start now. zh-CN: 退避是否允许现在开始一次尝试. */
    fun isDue(): Boolean = schedule.isDue()

    /** Records an attempt that starts now. zh-CN: 记录现在开始的一次尝试. */
    fun onAttempt() = schedule.onAttempt()

    /** The user turned the switch on or off: the next stop is recovered at once. zh-CN: 用户打开或关闭了开关: 下一次停止立即恢复. */
    fun reset() = schedule.reset()

    companion object {

        /** Wait after the first attempt. zh-CN: 第一次尝试之后的等待时间. */
        const val FIRST_DELAY_MS = PluginStopRecovery.FIRST_DELAY_MS

        /** Longest wait between attempts. zh-CN: 两次尝试之间的最长等待时间. */
        const val MAX_DELAY_MS = PluginStopRecovery.MAX_DELAY_MS

        /** Time without attempts after which the schedule starts over. zh-CN: 无尝试经过此时长后重新开始计算. */
        const val QUIET_RESET_MS = PluginStopRecovery.QUIET_RESET_MS

        /** See [PluginStopRecovery.delayAfter]. zh-CN: 见 [PluginStopRecovery.delayAfter]. */
        fun delayAfter(attempts: Int): Long = PluginStopRecovery.delayAfter(attempts)
    }
}
