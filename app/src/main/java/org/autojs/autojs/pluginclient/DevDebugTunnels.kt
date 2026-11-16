package org.autojs.autojs.pluginclient

import java.net.Inet6Address
import java.net.InetAddress
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * A tunnel frame between AutoJs6 and 3-Probe Debugger, free of Android types (the Bundle of `sendTunnelFrame` /
 * `onTunnelFrame` is built and read in `DebugAdapterOwner`); the keys are `DebugAdapterContract.KEY_TUNNEL_*`.
 * zh-CN: AutoJs6 与 3-Probe Debugger 之间的隧道帧, 不含 Android 类型 (`sendTunnelFrame` / `onTunnelFrame` 的 Bundle 在 `DebugAdapterOwner`
 * 中构造与读取); 键为 `DebugAdapterContract.KEY_TUNNEL_*`.
 */
data class DebugTunnelFrame(
    val tunnelId: Long,
    val kind: String,
    val payload: String? = null,
    val more: Boolean = false,
    val clientName: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    /** Open frames: the IP address of the other end of the development connection (Q137 A). zh-CN: open 帧: 开发连接对端的 IP 地址 (Q137 A). */
    val peerAddress: String? = null,
)

/**
 * The `data` of a `{"type": "dap"}` frame on a development connection (`docs/dev/debug-adapter-protocol-v1.md`,
 * "Development connection tunnel"): [payload] is the text of one whole DAP message.
 * zh-CN: 开发连接上 `{"type": "dap"}` 帧的 `data`; [payload] 是一条完整 DAP 消息的文本.
 */
data class DevDapFrame(
    val kind: String,
    val payload: String? = null,
    val clientName: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
)

/**
 * The development connection tunnels of 3-Probe Debugger (ROADMAP P2.4, T105): each development connection carries at
 * most one tunnel, that is one DAP session of the plugin. AutoJs6 picks the tunnel id, cuts the messages of the
 * connection into parts of at most [PART_BYTES] of UTF-8 for the plugin (Q103) and joins the plugin's parts into whole
 * messages for the connection. A connection that goes away closes its tunnel in the plugin; a listener that stops, a
 * failed send or a too large message closes the tunnel towards the connection with an error code.
 *
 * Frames are handed to [PluginSide.send] and [Peer.writeDapFrame] while the registry lock is held; both must only queue
 * the frame (the plugin side sends from one worker thread in order), so the order of the frames of one tunnel is the
 * order they were accepted here.
 *
 * zh-CN: 3-Probe Debugger 的开发连接隧道 (ROADMAP P2.4, T105): 每条开发连接至多承载一条隧道, 即插件的一个 DAP 会话. AutoJs6 选定隧道 id,
 * 把连接发来的消息切成至多 [PART_BYTES] UTF-8 的分片发给插件 (Q103), 把插件的分片拼成完整消息发给连接. 连接离开时在插件中关闭其隧道;
 * 监听停止, 发送失败或消息过大时向连接关闭隧道并附错误码. 帧在持有登记表锁时交给 [PluginSide.send] 与 [Peer.writeDapFrame], 两者都只能排队
 * (插件一侧由一个工作线程按序发送), 因此同一隧道的帧顺序就是在这里被接受的顺序.
 */
class DevDebugTunnels(
    private val plugin: PluginSide,
    private val nextTunnelId: () -> Long = AtomicLong(1)::getAndIncrement,
) {

    /** The plugin end of the tunnels. zh-CN: 隧道的插件端. */
    interface PluginSide {
        /**
         * Queues [frame] for the plugin; a send that fails later is reported through [onPluginSendFailed].
         * zh-CN: 把 [frame] 排队发给插件; 之后发送失败时经 [onPluginSendFailed] 报告.
         */
        fun send(frame: DebugTunnelFrame)
    }

    /** A development connection. zh-CN: 一条开发连接. */
    interface Peer {
        /** Queues a `dap` frame on the connection. zh-CN: 在连接上排队一个 `dap` 帧. */
        fun writeDapFrame(frame: DevDapFrame)

        /** The name the connection gave in its hello, for the plugin's client name. zh-CN: 连接在 hello 中给出的名称. */
        fun dapPeerName(): String? = null

        /**
         * The IP address of the other end of the connection ([addressText]), for the plugin to admit the same computer at
         * its Node.js relay (Q137 A); null when unknown. zh-CN: 连接对端的 IP 地址 ([addressText]), 供插件在 Node.js 中继放行同一台电脑
         * (Q137 A); 未知时为 null.
         */
        fun dapPeerAddress(): String? = null
    }

    private class Tunnel(val id: Long, val peer: Peer) {
        val incoming = StringBuilder()
        var incomingBytes = 0L
    }

    private val lock = Any()
    private val byPeer = IdentityHashMap<Peer, Tunnel>()
    private val byId = HashMap<Long, Tunnel>()

    // Whether the listener of the plugin is running; an `open` reaches the plugin only then.
    // zh-CN: 插件的监听是否在运行; 只有此时 `open` 才会发给插件.
    private var listening = false

    /** Whether [peer] has an open tunnel (`debug.info`). zh-CN: [peer] 是否有打开的隧道. */
    fun hasTunnel(peer: Peer): Boolean = synchronized(lock) { peer in byPeer }

    /** The number of open tunnels. zh-CN: 打开的隧道数. */
    val size: Int get() = synchronized(lock) { byPeer.size }

    /** A `dap` frame from a development connection. zh-CN: 来自开发连接的 `dap` 帧. */
    fun onPeerFrame(peer: Peer, frame: DevDapFrame): Unit = synchronized(lock) {
        when (frame.kind) {
            KIND_OPEN -> open(peer, frame.clientName ?: peer.dapPeerName())
            KIND_MESSAGE -> {
                val tunnel = byPeer[peer] ?: return peer.writeDapFrame(closeFrame(ERROR_NOT_OPEN, MESSAGE_NOT_OPEN))
                val payload = frame.payload ?: return closeBoth(tunnel, ERROR_INVALID_FRAME, "a message frame needs a payload")
                if (utf8Length(payload) > MAX_MESSAGE_BYTES) return closeBoth(tunnel, ERROR_MESSAGE_TOO_LARGE, MESSAGE_TOO_LARGE)
                val parts = splitUtf8(payload, PART_BYTES)
                parts.forEachIndexed { index, part ->
                    // A send that failed at once has closed the tunnel. zh-CN: 立即失败的发送已关闭隧道.
                    if (byId[tunnel.id] !== tunnel) return
                    plugin.send(DebugTunnelFrame(tunnel.id, KIND_MESSAGE, payload = part, more = index < parts.lastIndex))
                }
            }
            KIND_CLOSE -> byPeer[peer]?.let { closeTowardsPlugin(it) }
            else -> {
                val message = "unknown dap frame kind: ${frame.kind}"
                byPeer[peer]?.let { closeBoth(it, ERROR_INVALID_FRAME, message) } ?: peer.writeDapFrame(closeFrame(ERROR_INVALID_FRAME, message))
            }
        }
    }

    private fun open(peer: Peer, clientName: String?) {
        // A second open replaces the tunnel of the connection. zh-CN: 第二次 open 替换连接上的隧道.
        byPeer[peer]?.let { closeTowardsPlugin(it) }
        if (!listening) return peer.writeDapFrame(closeFrame(ERROR_NOT_RUNNING, MESSAGE_NOT_RUNNING))
        val tunnel = Tunnel(nextTunnelId(), peer)
        byPeer[peer] = tunnel
        byId[tunnel.id] = tunnel
        val name = clientName?.takeIf { it.isNotEmpty() }?.let { splitUtf8(it, MAX_CLIENT_NAME_BYTES).first() }
        // The address of the computer goes with the open frame (Q137 A, T179). zh-CN: 电脑的地址随 open 帧发出 (Q137 A, T179).
        val address = runCatching { peer.dapPeerAddress() }.getOrNull()?.takeIf { it.isNotEmpty() && it.length <= MAX_PEER_ADDRESS_CHARS }
        plugin.send(DebugTunnelFrame(tunnel.id, KIND_OPEN, clientName = name, peerAddress = address))
    }

    /** A tunnel frame from the plugin (a binder thread, in order). zh-CN: 来自插件的隧道帧 (binder 线程, 按序). */
    fun onPluginFrame(frame: DebugTunnelFrame): Unit = synchronized(lock) {
        val tunnel = byId[frame.tunnelId]
        when (frame.kind) {
            KIND_MESSAGE -> {
                if (tunnel == null) {
                    // The tunnel ended here first; let the plugin end its session too.
                    // zh-CN: 隧道已先在这里结束; 让插件也结束其会话.
                    if (listening) plugin.send(DebugTunnelFrame(frame.tunnelId, KIND_CLOSE))
                    return
                }
                val part = frame.payload.orEmpty()
                tunnel.incomingBytes += utf8Length(part)
                if (tunnel.incomingBytes > MAX_MESSAGE_BYTES) return closeBoth(tunnel, ERROR_MESSAGE_TOO_LARGE, MESSAGE_TOO_LARGE)
                if (frame.more) {
                    tunnel.incoming.append(part)
                    return
                }
                val message = if (tunnel.incoming.isEmpty()) part else tunnel.incoming.append(part).toString()
                tunnel.incoming.setLength(0)
                tunnel.incomingBytes = 0
                tunnel.peer.writeDapFrame(DevDapFrame(KIND_MESSAGE, payload = message))
            }
            KIND_CLOSE -> {
                tunnel ?: return
                forget(tunnel)
                tunnel.peer.writeDapFrame(closeFrame(frame.errorCode, frame.errorMessage))
            }
        }
    }

    /**
     * The listener state from the plugin's status: when it is no longer running, every tunnel is closed towards its
     * connection (the plugin ends its sessions by itself, or has gone away).
     * zh-CN: 来自插件状态的监听状态: 不再运行时向各连接关闭全部隧道 (插件自行结束其会话, 或已离开).
     */
    fun onListenerState(running: Boolean, detail: String? = null): Unit = synchronized(lock) {
        listening = running
        if (running) return
        val message = if (detail.isNullOrEmpty()) MESSAGE_STOPPED else "$MESSAGE_STOPPED ($detail)"
        byPeer.values.toList().forEach {
            forget(it)
            it.peer.writeDapFrame(closeFrame(ERROR_NOT_RUNNING, message))
        }
    }

    /** A queued frame could not be sent to the plugin. zh-CN: 排队的帧未能发给插件. */
    fun onPluginSendFailed(tunnelId: Long, errorCode: String, errorMessage: String?): Unit = synchronized(lock) {
        val tunnel = byId[tunnelId] ?: return
        forget(tunnel)
        tunnel.peer.writeDapFrame(closeFrame(errorCode, errorMessage))
    }

    /** A development connection went away. zh-CN: 一条开发连接已离开. */
    fun onPeerClosed(peer: Peer): Unit = synchronized(lock) {
        byPeer[peer]?.let { closeTowardsPlugin(it) }
    }

    private fun closeTowardsPlugin(tunnel: Tunnel) {
        forget(tunnel)
        if (listening) plugin.send(DebugTunnelFrame(tunnel.id, KIND_CLOSE))
    }

    private fun closeBoth(tunnel: Tunnel, errorCode: String, errorMessage: String) {
        closeTowardsPlugin(tunnel)
        tunnel.peer.writeDapFrame(closeFrame(errorCode, errorMessage))
    }

    private fun forget(tunnel: Tunnel) {
        if (byPeer[tunnel.peer] === tunnel) byPeer.remove(tunnel.peer)
        byId.remove(tunnel.id)
    }

    companion object {

        const val KIND_OPEN = "open"
        const val KIND_MESSAGE = "message"
        const val KIND_CLOSE = "close"

        /** The listener is not running: start it with `debug.start` first. zh-CN: 监听未运行: 先用 `debug.start` 开启. */
        const val ERROR_NOT_RUNNING = "not_running"

        /** A message for a connection that has no open tunnel. zh-CN: 连接没有打开的隧道却发来消息. */
        const val ERROR_NOT_OPEN = "not_open"

        /** A message above [MAX_MESSAGE_BYTES]. zh-CN: 消息超过 [MAX_MESSAGE_BYTES]. */
        const val ERROR_MESSAGE_TOO_LARGE = "message_too_large"

        /** A frame without a known kind, or a message without a payload. zh-CN: 种类未知的帧, 或没有负载的消息. */
        const val ERROR_INVALID_FRAME = "invalid_frame"

        /** Remote debugging is not available in this build (packaged apps). zh-CN: 本构建没有远程调试 (打包应用). */
        const val ERROR_NOT_SUPPORTED = "not_supported"

        /** The connection has not finished its handshake. zh-CN: 连接尚未完成握手. */
        const val ERROR_HANDSHAKE_REQUIRED = "handshake_required"

        /**
         * The UTF-8 size of a part towards the plugin (Q103 (A)): a Bundle carries strings as UTF-16, so a part at the
         * protocol ceiling (`MAX_TUNNEL_FRAME_BYTES`, 512 KiB) would not fit into one Binder transaction.
         * zh-CN: 发往插件的分片的 UTF-8 大小 (Q103 (A)): Bundle 以 UTF-16 携带字符串, 协议上限 (512 KiB) 的分片放不进一次 Binder 事务.
         */
        const val PART_BYTES = 64 * 1024

        /** The UTF-8 size of a client name in an open frame (`DebugAdapterContract.MAX_CLIENT_NAME_BYTES`). zh-CN: open 帧中客户端名称的 UTF-8 大小. */
        const val MAX_CLIENT_NAME_BYTES = 256

        /** The largest DAP message in either direction, as in the plugin (T113). zh-CN: 任一方向最大的 DAP 消息, 与插件一致. */
        const val MAX_MESSAGE_BYTES = 16L * 1024 * 1024

        /** The longest peer address sent (an IPv6 address with a scope). zh-CN: 发出的对端地址的最大长度 (带作用域的 IPv6 地址). */
        const val MAX_PEER_ADDRESS_CHARS = 128

        /**
         * The text of [address] for `tunnelPeerAddress` (Q137 A): `InetAddress.getHostAddress()`, an IPv4-mapped IPv6
         * address in its IPv4 form; null for null. zh-CN: [address] 用于 `tunnelPeerAddress` 的文本 (Q137 A): `InetAddress.getHostAddress()`,
         * IPv4 映射的 IPv6 地址写成 IPv4 形式; null 时为 null.
         */
        @JvmStatic
        fun addressText(address: InetAddress?): String? {
            if (address == null) return null
            if (address is Inet6Address) {
                val bytes = address.address
                val mapped = (0 until 10).all { bytes[it].toInt() == 0 } && bytes[10].toInt() == -1 && bytes[11].toInt() == -1
                if (mapped) return InetAddress.getByAddress(bytes.copyOfRange(12, 16)).hostAddress
            }
            return address.hostAddress
        }

        const val MESSAGE_NOT_RUNNING = "the debug service of 3-Probe Debugger is not running; start it with the debug.start request or the switch in the AutoJs6 drawer"
        const val MESSAGE_STOPPED = "the debug service of 3-Probe Debugger stopped"
        const val MESSAGE_NOT_OPEN = "this development connection has no open debug tunnel"
        const val MESSAGE_TOO_LARGE = "a DAP message is larger than 16 MiB"

        fun closeFrame(errorCode: String?, errorMessage: String?) = DevDapFrame(KIND_CLOSE, errorCode = errorCode, errorMessage = errorMessage)

        /** The UTF-8 size of [text]; a lone surrogate counts as the 3 bytes of its replacement. zh-CN: [text] 的 UTF-8 大小. */
        fun utf8Length(text: CharSequence): Long {
            var bytes = 0L
            var index = 0
            while (index < text.length) {
                val char = text[index]
                when {
                    char.code < 0x80 -> bytes += 1
                    char.code < 0x800 -> bytes += 2
                    Character.isHighSurrogate(char) && index + 1 < text.length && Character.isLowSurrogate(text[index + 1]) -> {
                        bytes += 4
                        index++
                    }
                    else -> bytes += 3
                }
                index++
            }
            return bytes
        }

        /**
         * Cuts [text] into parts of at most [maxBytes] of UTF-8, never inside a surrogate pair; an empty text is one empty
         * part.
         * zh-CN: 把 [text] 切成至多 [maxBytes] UTF-8 的分片, 不拆代理对; 空文本为一个空分片.
         */
        fun splitUtf8(text: String, maxBytes: Int): List<String> {
            require(maxBytes >= 4) { "maxBytes must hold one code point" }
            if (text.length.toLong() * 3 <= maxBytes) return listOf(text)
            val parts = ArrayList<String>()
            var start = 0
            var bytes = 0
            var index = 0
            while (index < text.length) {
                val char = text[index]
                val pair = Character.isHighSurrogate(char) && index + 1 < text.length && Character.isLowSurrogate(text[index + 1])
                val size = when {
                    char.code < 0x80 -> 1
                    char.code < 0x800 -> 2
                    pair -> 4
                    else -> 3
                }
                if (bytes + size > maxBytes) {
                    parts += text.substring(start, index)
                    start = index
                    bytes = 0
                }
                bytes += size
                index += if (pair) 2 else 1
            }
            parts += text.substring(start)
            return parts
        }
    }
}
