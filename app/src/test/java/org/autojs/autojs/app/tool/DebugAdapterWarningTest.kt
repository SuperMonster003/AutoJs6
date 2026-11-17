package org.autojs.autojs.app.tool

import org.autojs.autojs.app.tool.DebugAdapterWarning.Kind
import org.autojs.autojs.core.plugin.PluginStopRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The warnings of 3-Probe Debugger on the debug service entry (3-Probe Q148 A): which texts of the plugin the host
 * recognizes, which warnings the entry keeps and which get a toast; and the stop recovery the entry shares with MCP Server.
 * zh-CN: 调试服务入口上的 3-Probe Debugger 警告 (3-Probe Q148 A): 宿主识别插件的哪些文本, 入口保留哪些警告, 哪些警告弹出 toast; 以及入口
 * 与 MCP Server 共用的停止恢复.
 */
class DebugAdapterWarningTest {

    @Test
    fun theTextsOfThePluginAreRecognized() {
        assertEquals(listOf(DebugAdapterWarning(Kind.BACKGROUND_RESTRICTED)), DebugAdapterWarnings.parse(BACKGROUND))
        assertEquals(listOf(DebugAdapterWarning(Kind.FOREGROUND_SERVICE_NOT_STARTED)), DebugAdapterWarnings.parse(FOREGROUND))
        assertEquals(listOf(DebugAdapterWarning(Kind.RELAY_PORT_UNAVAILABLE, port = 8348)), DebugAdapterWarnings.parse(RELAY))
        assertEquals(
            listOf(DebugAdapterWarning(Kind.ADDRESS_BLOCKED, address = "192.168.1.20", seconds = 30L)),
            DebugAdapterWarnings.parse("192.168.1.20 is blocked for 30 s after repeated failed attempts"),
        )
    }

    @Test
    fun oneEventMayJoinSeveralWarnings() {
        // ServiceForegroundHost.enter joins its warnings with "; ", and the background warning has a "; " of its own.
        // zh-CN: ServiceForegroundHost.enter 以 "; " 连接警告, 后台警告本身也含有 "; ".
        assertEquals(
            listOf(DebugAdapterWarning(Kind.BACKGROUND_RESTRICTED), DebugAdapterWarning(Kind.FOREGROUND_SERVICE_NOT_STARTED)),
            DebugAdapterWarnings.parse("$BACKGROUND; $FOREGROUND"),
        )
    }

    @Test
    fun otherTextIsShownAsItIs() {
        assertEquals(listOf(DebugAdapterWarning(Kind.OTHER, text = "a token was rejected")), DebugAdapterWarnings.parse("  a token was rejected "))
        assertEquals(
            listOf(DebugAdapterWarning(Kind.BACKGROUND_RESTRICTED), DebugAdapterWarning(Kind.OTHER, text = "something new happened")),
            DebugAdapterWarnings.parse("$BACKGROUND; something new happened"),
        )
        // A reworded warning still shows, as the plugin wrote it. zh-CN: 改写过的警告仍会按插件原文显示.
        val reworded = "Android restricts 3-Probe Debugger in the background"
        assertEquals(listOf(DebugAdapterWarning(Kind.OTHER, text = reworded)), DebugAdapterWarnings.parse(reworded))
        assertEquals(emptyList<DebugAdapterWarning>(), DebugAdapterWarnings.parse(null))
        assertEquals(emptyList<DebugAdapterWarning>(), DebugAdapterWarnings.parse(" ; "))
    }

    @Test
    fun theEntryKeepsLastingWarningsWhileTheListenerRuns() {
        val background = DebugAdapterWarning(Kind.BACKGROUND_RESTRICTED)
        val relay = DebugAdapterWarning(Kind.RELAY_PORT_UNAVAILABLE, port = 8348)
        val blocked = DebugAdapterWarning(Kind.ADDRESS_BLOCKED, address = "192.168.1.20", seconds = 30L)
        assertEquals(listOf(background, relay), DebugAdapterWarnings.merge(listOf(background), listOf(relay, background, blocked)))
        assertTrue(background.lasting && background.aboutBackground)
        assertTrue(DebugAdapterWarning(Kind.FOREGROUND_SERVICE_NOT_STARTED).aboutBackground)
        assertFalse(relay.aboutBackground)
        assertFalse(blocked.lasting)
        assertTrue(DebugAdapterWarnings.keptIn(DebugAdapterUiState.RUNNING))
        assertTrue(DebugAdapterWarnings.keptIn(DebugAdapterUiState.HOST_UNAVAILABLE))
        DebugAdapterUiState.entries.filter { it != DebugAdapterUiState.RUNNING && it != DebugAdapterUiState.HOST_UNAVAILABLE }.forEach {
            assertFalse(it.name, DebugAdapterWarnings.keptIn(it))
        }
    }

    @Test
    fun aLastingWarningGetsOneToastUntilItGoesAway() {
        val announcer = DebugAdapterWarningAnnouncer()
        val background = DebugAdapterWarning(Kind.BACKGROUND_RESTRICTED)
        val blocked = DebugAdapterWarning(Kind.ADDRESS_BLOCKED, address = "192.168.1.20", seconds = 30L)
        val other = DebugAdapterWarning(Kind.OTHER, text = "a")
        assertEquals(listOf(background, blocked, other), announcer.announce(listOf(background, blocked, other)))
        // The listener starts again with the same warnings: only the one that ends by itself is announced again.
        // zh-CN: 监听带着同样的警告重新启动: 只有会自行结束的警告再次提示.
        assertEquals(listOf(blocked), announcer.announce(listOf(background, blocked, other)))
        assertEquals(listOf(DebugAdapterWarning(Kind.OTHER, text = "b")), announcer.announce(listOf(DebugAdapterWarning(Kind.OTHER, text = "b"))))
        announcer.forget(background)
        assertEquals(listOf(background), announcer.announce(listOf(background)))
    }

    @Test
    fun theDebugServiceSharesTheStopRecoveryOfMcpServer() {
        var clock = 1_000_000L
        val recovery = PluginStopRecovery { clock }
        assertEquals(PluginStopRecovery.Action.NONE, recovery.decide(stopped = true, switchOn = false))
        assertEquals(PluginStopRecovery.Action.NONE, recovery.decide(stopped = false, switchOn = true))
        assertEquals(PluginStopRecovery.Action.RECOVER, recovery.decide(stopped = true, switchOn = true))
        recovery.onAttempt()
        clock += PluginStopRecovery.FIRST_DELAY_MS - 1
        assertEquals(PluginStopRecovery.Action.EXPLAIN, recovery.decide(stopped = true, switchOn = true))
        clock += 1
        assertEquals(PluginStopRecovery.Action.RECOVER, recovery.decide(stopped = true, switchOn = true))
        recovery.onAttempt()
        recovery.reset()
        assertEquals(PluginStopRecovery.Action.RECOVER, recovery.decide(stopped = true, switchOn = true))
    }

    private companion object {
        // The texts of 3-Probe Debugger 1.0.0 (ServiceForegroundHost, DapTexts). zh-CN: 3-Probe Debugger 1.0.0 的文本.
        const val BACKGROUND = "Android restricts the background activity of 3-Probe Debugger, so the foreground service may be ignored and " +
            "the listener may stop in the background; allow background activity for the plugin in the system settings"
        const val FOREGROUND = "the foreground service could not be started (ForegroundServiceStartNotAllowedException); " +
            "the listener runs until Android reclaims the process"
        const val RELAY = "3-Probe Debugger: the Node.js Inspector relay cannot listen on port 8348 (port_in_use); " +
            "Rhino debugging still works, Node.js debugging needs a free relay port"
    }
}
