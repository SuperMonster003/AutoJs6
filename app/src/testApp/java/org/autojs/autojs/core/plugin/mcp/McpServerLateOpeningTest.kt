package org.autojs.autojs.core.plugin.mcp

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.FakeRemote
import org.autojs.autojs.core.plugin.openThroughAfterTheCallerWasCancelled
import org.autojs.autojs.core.plugin.registeredLease
import org.autojs.plugin.mcp.server.api.IMcpServerSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An MCP server that opens after the MCP switch was turned off (docs/memory/ROADMAP.md appendix C Q59): the boundary of
 * `McpServerPluginHost.openServer` closes the late session, which also stops its listener on the plugin side, and releases
 * the dedicated binding. A session opened in time is handed to the caller untouched.
 * zh-CN: 关掉 MCP 开关之后才打开的服务 (docs/memory/ROADMAP.md 附录 C Q59): `McpServerPluginHost.openServer` 的边界关闭迟到的会话 (插件侧同时停止监听),
 * 并释放专用绑定. 按时打开的会话原样交给调用方.
 */
class McpServerLateOpeningTest {

    @Test
    fun aServerOpenedAfterTheSwitchWasTurnedOffIsClosedAndReleasesItsBinding() {
        val remote = FakeRemote()
        val lease = registeredLease()

        openThroughAfterTheCallerWasCancelled({ open -> openingMcpServer(open) }) {
            AidlPluginHost.LeasedCall(remote.remote(IMcpServerSession::class.java), lease)
        }

        assertEquals(listOf("close"), remote.calls)
        assertTrue(lease.isClosed)
    }

    @Test
    fun aServerOpenedInTimeIsHandedToTheCaller() {
        val remote = FakeRemote()
        val lease = registeredLease()
        val opened = AidlPluginHost.LeasedCall(remote.remote(IMcpServerSession::class.java), lease)

        val returned = runBlocking { openingMcpServer { opened } }

        assertSame(opened, returned)
        assertTrue(remote.calls.isEmpty())
        assertFalse(lease.isClosed)
    }
}
