package org.autojs.autojs.pluginclient

import org.autojs.autojs.pluginclient.DevDebugTunnels.Companion.KIND_CLOSE
import org.autojs.autojs.pluginclient.DevDebugTunnels.Companion.KIND_MESSAGE
import org.autojs.autojs.pluginclient.DevDebugTunnels.Companion.KIND_OPEN
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet6Address
import java.net.InetAddress

/**
 * The development connection tunnels of 3-Probe Debugger (ROADMAP P2.4, T105): forwarding in both directions, the parts
 * towards the plugin (Q103), joining the plugin's parts, and the cleanup when a connection, the listener or a send goes
 * away.
 * zh-CN: 3-Probe Debugger 的开发连接隧道 (ROADMAP P2.4, T105): 双向转发, 发往插件的分片 (Q103), 拼接插件的分片, 以及连接, 监听或发送离开时的清理.
 */
class DevDebugTunnelsTest {

    private class FakePlugin : DevDebugTunnels.PluginSide {
        val frames = mutableListOf<DebugTunnelFrame>()
        var onSend: ((DebugTunnelFrame) -> Unit)? = null
        override fun send(frame: DebugTunnelFrame) {
            frames += frame
            onSend?.invoke(frame)
        }
    }

    private class FakePeer(private val name: String? = "VS Code", private val address: () -> String? = { null }) : DevDebugTunnels.Peer {
        val frames = mutableListOf<DevDapFrame>()
        override fun writeDapFrame(frame: DevDapFrame) {
            frames += frame
        }

        override fun dapPeerName() = name

        override fun dapPeerAddress() = address()
    }

    private val plugin = FakePlugin()
    private val tunnels = DevDebugTunnels(plugin)

    private fun listening() = tunnels.apply { onListenerState(true) }

    private fun open(peer: FakePeer, clientName: String? = null) = tunnels.onPeerFrame(peer, DevDapFrame(KIND_OPEN, clientName = clientName))

    private fun message(peer: FakePeer, payload: String) = tunnels.onPeerFrame(peer, DevDapFrame(KIND_MESSAGE, payload = payload))

    @Test
    fun kindsAndLimitsMatchTheContract() {
        assertEquals(DebugAdapterContract.TUNNEL_FRAME_OPEN, KIND_OPEN)
        assertEquals(DebugAdapterContract.TUNNEL_FRAME_MESSAGE, KIND_MESSAGE)
        assertEquals(DebugAdapterContract.TUNNEL_FRAME_CLOSE, KIND_CLOSE)
        assertEquals(DebugAdapterContract.MAX_CLIENT_NAME_BYTES, DevDebugTunnels.MAX_CLIENT_NAME_BYTES)
        // Q103 (A): a part, carried as UTF-16 in a Bundle, stays far below one Binder transaction.
        assertTrue(DevDebugTunnels.PART_BYTES * 2 <= DebugAdapterContract.MAX_TUNNEL_FRAME_BYTES / 2)
    }

    @Test
    fun anOpenCarriesTheAddressOfTheComputer() {
        // Q137 A (T179): the plugin admits this computer at its Node.js relay; a loopback address is adb forward.
        // zh-CN: Q137 A (T179): 插件据此在 Node.js 中继放行这台电脑; 回环地址表示 adb forward.
        listening()
        open(FakePeer(address = { "192.168.3.222" }))
        open(FakePeer(address = { "127.0.0.1" }))
        open(FakePeer())
        open(FakePeer(address = { "" }))
        open(FakePeer(address = { throw IllegalStateException("closed") }))
        open(FakePeer(address = { "f".repeat(DevDebugTunnels.MAX_PEER_ADDRESS_CHARS + 1) }))
        assertEquals(listOf("192.168.3.222", "127.0.0.1", null, null, null, null), plugin.frames.map { it.peerAddress })
        assertTrue(plugin.frames.all { it.kind == KIND_OPEN })
        // Only open frames carry it. zh-CN: 只有 open 帧携带它.
        val peer = FakePeer(address = { "10.0.0.2" })
        open(peer)
        message(peer, "{}")
        assertEquals("10.0.0.2", plugin.frames[plugin.frames.size - 2].peerAddress)
        assertEquals(null, plugin.frames.last().peerAddress)
    }

    @Test
    fun addressesAreTheirHostTextWithMappedIpv4InIpv4Form() {
        assertEquals(null, DevDebugTunnels.addressText(null))
        assertEquals("192.168.3.222", DevDebugTunnels.addressText(InetAddress.getByName("192.168.3.222")))
        val mapped = ByteArray(16).also { it[10] = -1; it[11] = -1; it[12] = 10; it[13] = 0; it[14] = 0; it[15] = 7 }
        assertEquals("10.0.0.7", DevDebugTunnels.addressText(Inet6Address.getByAddress(null, mapped, null as java.net.NetworkInterface?)))
        assertEquals("127.0.0.1", DevDebugTunnels.addressText(InetAddress.getByName("127.0.0.1")))
        assertEquals("fe80:0:0:0:0:0:0:1", DevDebugTunnels.addressText(InetAddress.getByName("fe80::1")))
        assertEquals(DebugAdapterContract.KEY_TUNNEL_PEER_ADDRESS, "tunnelPeerAddress")
    }

    @Test
    fun anOpenWhileTheListenerIsNotRunningIsClosedTowardsTheConnection() {
        val peer = FakePeer()
        open(peer)
        assertEquals(listOf(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_NOT_RUNNING, DevDebugTunnels.MESSAGE_NOT_RUNNING)), peer.frames)
        assertTrue(plugin.frames.isEmpty())
        assertFalse(tunnels.hasTunnel(peer))
    }

    @Test
    fun anOpenReachesThePluginWithTheClientName() {
        listening()
        val peer = FakePeer("Peer name")
        open(peer, "Visual Studio Code")
        open(FakePeer("Peer name"))
        open(FakePeer(null), "x".repeat(300) + "😀")
        assertEquals(
            listOf(
                DebugTunnelFrame(1, KIND_OPEN, clientName = "Visual Studio Code"),
                DebugTunnelFrame(2, KIND_OPEN, clientName = "Peer name"),
                DebugTunnelFrame(3, KIND_OPEN, clientName = "x".repeat(256)),
            ),
            plugin.frames,
        )
        assertTrue(tunnels.hasTunnel(peer))
        assertEquals(3, tunnels.size)
    }

    @Test
    fun aShortMessageIsOnePart() {
        listening()
        val peer = FakePeer()
        open(peer)
        message(peer, """{"seq":1,"type":"request","command":"initialize"}""")
        assertEquals(DebugTunnelFrame(1, KIND_MESSAGE, payload = """{"seq":1,"type":"request","command":"initialize"}"""), plugin.frames.last())
    }

    @Test
    fun aLongMessageIsCutIntoPartsOfAtMost64KiBWithoutSplittingSurrogatePairs() {
        listening()
        val peer = FakePeer()
        open(peer)
        // ASCII, CJK (3 bytes) and emoji (4 bytes, a surrogate pair) placed so that a cut falls inside a pair.
        val payload = buildString {
            append("a".repeat(DevDebugTunnels.PART_BYTES - 2))
            repeat(40_000) { append("😀") }
            repeat(30_000) { append("调") }
            append("end")
        }
        message(peer, payload)
        val parts = plugin.frames.drop(1)
        assertTrue(parts.size > 3)
        parts.forEachIndexed { index, part ->
            assertEquals(1L, part.tunnelId)
            assertEquals(KIND_MESSAGE, part.kind)
            assertEquals(index < parts.lastIndex, part.more)
            val text = part.payload!!
            assertTrue(DevDebugTunnels.utf8Length(text) <= DevDebugTunnels.PART_BYTES)
            assertEquals(text.toByteArray(Charsets.UTF_8).size.toLong(), DevDebugTunnels.utf8Length(text))
            assertFalse(Character.isHighSurrogate(text.last()))
            assertFalse(Character.isLowSurrogate(text.first()))
        }
        assertEquals(payload, parts.joinToString("") { it.payload!! })
    }

    @Test
    fun splitAndMeasureUtf8() {
        assertEquals(listOf(""), DevDebugTunnels.splitUtf8("", 4))
        assertEquals(listOf("abcd", "e"), DevDebugTunnels.splitUtf8("abcde", 4))
        assertEquals(listOf("a", "😀", "b"), DevDebugTunnels.splitUtf8("a😀b", 4))
        assertEquals(listOf("éé", "é"), DevDebugTunnels.splitUtf8("ééé", 4))
        assertEquals(1L + 2 + 3 + 4, DevDebugTunnels.utf8Length("aé调😀"))
        // A lone surrogate is measured as its 3-byte replacement. zh-CN: 孤立代理项按 3 字节替换字符计.
        assertEquals(3L, DevDebugTunnels.utf8Length("\uD83D"))
    }

    @Test
    fun aMessageWithoutATunnelIsAnsweredWithClose() {
        listening()
        val peer = FakePeer()
        message(peer, "{}")
        assertEquals(listOf(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_NOT_OPEN, DevDebugTunnels.MESSAGE_NOT_OPEN)), peer.frames)
        assertTrue(plugin.frames.isEmpty())
    }

    @Test
    fun thePluginsPartsAreJoinedIntoOneMessage() {
        listening()
        val peer = FakePeer()
        open(peer)
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_MESSAGE, payload = """{"seq":1,"type":"response",""", more = true))
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_MESSAGE, payload = """"command":"initialize",""", more = true))
        assertTrue(peer.frames.isEmpty())
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_MESSAGE, payload = """"success":true}"""))
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_MESSAGE, payload = """{"seq":2,"type":"event","event":"initialized"}"""))
        assertEquals(
            listOf(
                DevDapFrame(KIND_MESSAGE, payload = """{"seq":1,"type":"response","command":"initialize","success":true}"""),
                DevDapFrame(KIND_MESSAGE, payload = """{"seq":2,"type":"event","event":"initialized"}"""),
            ),
            peer.frames,
        )
    }

    @Test
    fun aCloseFromThePluginReachesTheConnectionOnce() {
        listening()
        val peer = FakePeer()
        open(peer)
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_CLOSE, errorCode = "too_many_sessions", errorMessage = "too many DAP sessions"))
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_CLOSE))
        assertEquals(listOf(DevDebugTunnels.closeFrame("too_many_sessions", "too many DAP sessions")), peer.frames)
        assertFalse(tunnels.hasTunnel(peer))
        message(peer, "{}")
        assertEquals(DevDebugTunnels.ERROR_NOT_OPEN, peer.frames.last().errorCode)
    }

    @Test
    fun aConnectionThatGoesAwayClosesItsTunnelInThePlugin() {
        listening()
        val peer = FakePeer()
        open(peer)
        tunnels.onPeerClosed(peer)
        assertEquals(DebugTunnelFrame(1, KIND_CLOSE), plugin.frames.last())
        assertEquals(0, tunnels.size)
        // Late frames of the plugin: a message is answered with close, a close is ignored; nothing reaches the connection.
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_MESSAGE, payload = "{}"))
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_CLOSE))
        assertEquals(listOf(DebugTunnelFrame(1, KIND_OPEN, clientName = "VS Code"), DebugTunnelFrame(1, KIND_CLOSE), DebugTunnelFrame(1, KIND_CLOSE)), plugin.frames)
        assertTrue(peer.frames.isEmpty())
        tunnels.onPeerClosed(peer)
        assertEquals(3, plugin.frames.size)
    }

    @Test
    fun aCloseFromTheConnectionIsNotAnswered() {
        listening()
        val peer = FakePeer()
        open(peer)
        tunnels.onPeerFrame(peer, DevDapFrame(KIND_CLOSE))
        assertEquals(DebugTunnelFrame(1, KIND_CLOSE), plugin.frames.last())
        assertTrue(peer.frames.isEmpty())
    }

    @Test
    fun aSecondOpenReplacesTheTunnelOfTheConnection() {
        listening()
        val peer = FakePeer()
        open(peer)
        open(peer)
        assertEquals(
            listOf(DebugTunnelFrame(1, KIND_OPEN, clientName = "VS Code"), DebugTunnelFrame(1, KIND_CLOSE), DebugTunnelFrame(2, KIND_OPEN, clientName = "VS Code")),
            plugin.frames,
        )
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_CLOSE, errorCode = "internal"))
        tunnels.onPluginFrame(DebugTunnelFrame(2, KIND_MESSAGE, payload = "{\"seq\":1}"))
        assertEquals(listOf(DevDapFrame(KIND_MESSAGE, payload = "{\"seq\":1}")), peer.frames)
        message(peer, "{}")
        assertEquals(DebugTunnelFrame(2, KIND_MESSAGE, payload = "{}"), plugin.frames.last())
    }

    @Test
    fun aStoppedListenerClosesEveryTunnelTowardsItsConnection() {
        listening()
        val first = FakePeer()
        val second = FakePeer()
        open(first)
        open(second)
        tunnels.onListenerState(false, "plugin_died")
        val expected = DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_NOT_RUNNING, "${DevDebugTunnels.MESSAGE_STOPPED} (plugin_died)")
        assertEquals(listOf(expected), first.frames)
        assertEquals(listOf(expected), second.frames)
        assertEquals(2, plugin.frames.size)
        assertEquals(0, tunnels.size)
        // The plugin's own close frames after the stop find no tunnel. zh-CN: 停止后插件自己的 close 帧找不到隧道.
        tunnels.onPluginFrame(DebugTunnelFrame(1, KIND_CLOSE))
        tunnels.onPluginFrame(DebugTunnelFrame(2, KIND_MESSAGE, payload = "{}"))
        assertEquals(1, first.frames.size)
        assertEquals(2, plugin.frames.size)
        open(first)
        assertEquals(DevDebugTunnels.ERROR_NOT_RUNNING, first.frames.last().errorCode)
    }

    @Test
    fun aFailedSendClosesTheTunnelTowardsTheConnection() {
        listening()
        val peer = FakePeer()
        open(peer)
        tunnels.onPluginSendFailed(1, DevDebugTunnels.ERROR_NOT_RUNNING, "the debug adapter is not open")
        tunnels.onPluginSendFailed(1, DevDebugTunnels.ERROR_NOT_RUNNING, "again")
        assertEquals(listOf(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_NOT_RUNNING, "the debug adapter is not open")), peer.frames)
        assertFalse(tunnels.hasTunnel(peer))
    }

    @Test
    fun aSendThatFailsAtOnceStopsTheRemainingParts() {
        listening()
        val peer = FakePeer()
        open(peer)
        plugin.onSend = { if (it.kind == KIND_MESSAGE) tunnels.onPluginSendFailed(it.tunnelId, "internal", "too much DAP data is waiting") }
        message(peer, "a".repeat(DevDebugTunnels.PART_BYTES * 3))
        assertEquals(1, plugin.frames.count { it.kind == KIND_MESSAGE })
        assertEquals(listOf(DevDebugTunnels.closeFrame("internal", "too much DAP data is waiting")), peer.frames)
    }

    @Test
    fun messagesAbove16MiBEndTheTunnelInBothDirections() {
        listening()
        val toPlugin = FakePeer()
        open(toPlugin)
        message(toPlugin, "a".repeat((DevDebugTunnels.MAX_MESSAGE_BYTES + 1).toInt()))
        assertEquals(DebugTunnelFrame(1, KIND_CLOSE), plugin.frames.last())
        assertEquals(listOf(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_MESSAGE_TOO_LARGE, DevDebugTunnels.MESSAGE_TOO_LARGE)), toPlugin.frames)

        val fromPlugin = FakePeer()
        open(fromPlugin)
        val part = "b".repeat(1024 * 1024)
        repeat(17) { tunnels.onPluginFrame(DebugTunnelFrame(2, KIND_MESSAGE, payload = part, more = true)) }
        assertEquals(DebugTunnelFrame(2, KIND_CLOSE), plugin.frames.last())
        assertEquals(listOf(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_MESSAGE_TOO_LARGE, DevDebugTunnels.MESSAGE_TOO_LARGE)), fromPlugin.frames)
    }

    @Test
    fun invalidFrames() {
        listening()
        val peer = FakePeer()
        tunnels.onPeerFrame(peer, DevDapFrame("ping"))
        assertEquals(DevDebugTunnels.ERROR_INVALID_FRAME, peer.frames.last().errorCode)
        open(peer)
        tunnels.onPeerFrame(peer, DevDapFrame(KIND_MESSAGE))
        assertEquals(DevDebugTunnels.ERROR_INVALID_FRAME, peer.frames.last().errorCode)
        assertEquals(DebugTunnelFrame(1, KIND_CLOSE), plugin.frames.last())
        assertFalse(tunnels.hasTunnel(peer))
    }
}
