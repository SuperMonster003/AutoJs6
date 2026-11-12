package org.autojs.autojs.core.plugin.mcp

import org.autojs.autojs.core.plugin.mcp.McpStopRecovery.Action
import org.junit.Assert.*
import org.junit.Test

/** docs/feedback-680/ROADMAP.md D20, P17.2. */
class McpStopRecoveryTest {
    private var clock = 1_000_000L
    private val recovery = McpStopRecovery { clock }
    private val stopped = McpServerUiState.ACTIVATION_REQUIRED

    @Test fun `only a stopped plugin behind a switch that is on is recovered`() {
        assertEquals(Action.NONE, recovery.decide(stopped, switchOn = false))
        assertEquals(Action.NONE, recovery.decide(null, switchOn = true))
        McpServerUiState.entries.filter { it != stopped }.forEach {
            assertEquals(it.name, Action.NONE, recovery.decide(it, switchOn = true))
        }
        assertEquals(Action.RECOVER, recovery.decide(stopped, switchOn = true))
    }

    @Test fun `deciding does not count an attempt`() {
        repeat(3) { assertEquals(Action.RECOVER, recovery.decide(stopped, switchOn = true)) }
        assertEquals(0, recovery.attemptCount)
    }

    @Test fun `a second stop within the first delay is explained, then recovered when the delay is over`() {
        recovery.onAttempt()
        assertEquals(1, recovery.attemptCount)
        clock += McpStopRecovery.FIRST_DELAY_MS - 1
        assertEquals(Action.EXPLAIN, recovery.decide(stopped, switchOn = true))
        clock += 1
        assertEquals(Action.RECOVER, recovery.decide(stopped, switchOn = true))
    }

    @Test fun `delays double up to the cap`() {
        assertEquals(0L, McpStopRecovery.delayAfter(0))
        assertEquals(60_000L, McpStopRecovery.delayAfter(1))
        assertEquals(120_000L, McpStopRecovery.delayAfter(2))
        assertEquals(240_000L, McpStopRecovery.delayAfter(3))
        assertEquals(960_000L, McpStopRecovery.delayAfter(5))
        assertEquals(McpStopRecovery.MAX_DELAY_MS, McpStopRecovery.delayAfter(6))
        assertEquals(McpStopRecovery.MAX_DELAY_MS, McpStopRecovery.delayAfter(64))
        assertEquals(McpStopRecovery.MAX_DELAY_MS, McpStopRecovery.delayAfter(Int.MAX_VALUE))
    }

    @Test fun `each attempt waits longer than the one before`() {
        recovery.onAttempt()
        recovery.onAttempt()
        recovery.onAttempt()
        clock += McpStopRecovery.delayAfter(3) - 1
        assertEquals(Action.EXPLAIN, recovery.decide(stopped, switchOn = true))
        clock += 1
        assertEquals(Action.RECOVER, recovery.decide(stopped, switchOn = true))
    }

    @Test fun `a quiet hour starts the schedule over`() {
        repeat(5) { recovery.onAttempt() }
        clock += McpStopRecovery.QUIET_RESET_MS
        assertEquals(0, recovery.attemptCount)
        assertEquals(Action.RECOVER, recovery.decide(stopped, switchOn = true))
        recovery.onAttempt()
        assertEquals(1, recovery.attemptCount)
        clock += McpStopRecovery.FIRST_DELAY_MS - 1
        assertEquals(Action.EXPLAIN, recovery.decide(stopped, switchOn = true))
    }

    @Test fun `turning the switch on or off recovers the next stop at once`() {
        repeat(4) { recovery.onAttempt() }
        assertEquals(Action.EXPLAIN, recovery.decide(stopped, switchOn = true))
        recovery.reset()
        assertEquals(0, recovery.attemptCount)
        assertEquals(Action.RECOVER, recovery.decide(stopped, switchOn = true))
    }

    @Test fun `a system that keeps stopping the plugin is not fought in a loop`() {
        // The plugin is stopped every 10 seconds and the drawer checks it each time.
        // zh-CN: 插件每 10 秒被停止一次, 抽屉每次都检查.
        val attempts = mutableListOf<Long>()
        val start = clock
        while (clock - start < 4 * 60 * 60_000L) {
            if (recovery.decide(stopped, switchOn = true) == Action.RECOVER) {
                recovery.onAttempt()
                attempts += clock - start
            }
            clock += 10_000L
        }
        val firstHour = attempts.count { it < 60 * 60_000L }
        assertTrue("attempts in the first hour: $firstHour", firstHour <= 7)
        attempts.zipWithNext().drop(6).forEach { (a, b) -> assertTrue("gap ${b - a} ms", b - a >= McpStopRecovery.MAX_DELAY_MS) }
        attempts.zipWithNext().forEach { (a, b) -> assertTrue("gap ${b - a} ms", b - a >= McpStopRecovery.FIRST_DELAY_MS) }
    }
}
