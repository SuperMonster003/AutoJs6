package org.autojs.autojs.core.plugin

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * After the drawer "Activate" button woke a plugin, [PluginActivationWake] wakes a plugin that is still stopped about
 * 1 s later once more, only once (docs/issues/ROADMAP.md D31), and leaves a plugin the first wake started alone.
 * zh-CN: 抽屉的 "激活" 按钮唤醒插件之后, [PluginActivationWake] 在约 1 秒后仍处于停止状态时再唤醒一次, 只一次 (D31);
 * 第一次唤醒就已启动的插件不受影响.
 */
class PluginActivationWakeTest {

    private val pkg = "org.autojs.plugin.activation"
    private val pauses = mutableListOf<Long>()
    private val wakes = mutableListOf<String>()
    private val logs = mutableListOf<Pair<String, Boolean>>()
    private var checks = 0

    /** Runs the settle step with a plugin whose stopped state at each check is [stopped]. zh-CN: 插件每次检查时的停止状态依次为 [stopped]. */
    private fun settle(vararg stopped: Boolean, wakeStarts: Boolean = true) = runBlocking {
        PluginActivationWake.settle(
            pkg,
            isStopped = { stopped.getOrElse(checks++) { stopped.last() } },
            wake = {
                wakes += pkg
                wakeStarts
            },
            pause = { pauses += it },
            log = { message, warning -> logs += message to warning },
        )
    }

    @Test
    fun aPluginTheActivationStartedIsConnectedAfterTheUsualPause() {
        assertEquals(PluginActivationWake.Outcome.RUNNING, settle(false))
        assertTrue(wakes.isEmpty())
        assertEquals(1, checks)
        // The same 500 ms the button waited before D31. zh-CN: 与 D31 之前按钮的等待相同, 500 ms.
        assertEquals(listOf(PluginActivationWake.CHECK_DELAY_MS), pauses)
        assertTrue(logs.isEmpty())
    }

    @Test
    fun aPluginThatStartsWithinTheSecondIsNotWokenAgain() {
        assertEquals(PluginActivationWake.Outcome.RUNNING, settle(true, false))
        assertTrue(wakes.isEmpty())
        assertEquals(2, checks)
        assertEquals(PluginActivationWake.SECOND_WAKE_DELAY_MS, pauses.sum())
    }

    @Test
    fun aPluginStillStoppedAfterAboutOneSecondIsWokenOnceMore() {
        assertEquals(PluginActivationWake.Outcome.WOKEN_AGAIN, settle(true, true))
        assertEquals(listOf(pkg), wakes)
        // Woken 1 s after the activation, then the usual pause before connecting. zh-CN: 激活 1 秒后唤醒, 之后照常等待再连接.
        assertEquals(
            listOf(PluginActivationWake.CHECK_DELAY_MS, PluginActivationWake.SECOND_WAKE_DELAY_MS - PluginActivationWake.CHECK_DELAY_MS, PluginActivationWake.CHECK_DELAY_MS),
            pauses,
        )
        assertEquals("woke $pkg again, still stopped 1000 ms after the activation" to false, logs.single())
    }

    @Test
    fun aPluginThatStaysStoppedIsWokenOnlyOnce() {
        settle(true)
        assertEquals(1, wakes.size)
        // Two checks, none after the second wake: the connection that follows reports what is left. zh-CN: 两次检查, 第二次唤醒后不再检查: 之后的连接会报告结果.
        assertEquals(2, checks)
    }

    @Test
    fun aSecondWakeThatCannotStartIsLoggedAndTheCallerConnectsAtOnce() {
        assertEquals(PluginActivationWake.Outcome.NOT_WOKEN, settle(true, wakeStarts = false))
        assertEquals(1, wakes.size)
        assertEquals(PluginActivationWake.SECOND_WAKE_DELAY_MS, pauses.sum())
        assertTrue(logs.single().second)
    }
}
