package org.autojs.autojs.pluginclient

import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.function.LongSupplier

/**
 * When a [JsonSocket] pings its peer and when it gives the peer up (protocol.md of the VSCode extension, section 5;
 * 3-Probe Q240, T326 - T328). A single frame may hold 64 MiB, so on a slow network it can be under way for minutes.
 *
 * - Every received byte counts as a sign of life, also those of a frame that is still arriving.
 * - A ping goes out after [interval] without a whole message, as in every released version. While a frame arrives, one
 *   goes out every [receivingInterval] as well: the peer is busy sending, its own ping waits behind that frame, and
 *   these pings are what it sees of this side.
 * - The peer is lost after [timeout] without a byte, unless it cannot have answered yet: a ping that waits behind other
 *   frames does not start its time (`timeout - interval`, what a ping has had in every version) before it is written,
 *   as long as the peer still takes the bytes before it. Nothing else this side sends counts, so a peer that stopped
 *   reading or answering is lost as before.
 *
 * Thread-safe. [now] must be monotonic.
 *
 * zh-CN:
 *
 * [JsonSocket] 何时 ping 对端, 何时判定对端失联 (VSCode 扩展 protocol.md 第 5 节; 3-Probe Q240, T326 - T328). 单帧最大 64 MiB,
 * 在慢速网络上可能传输数分钟.
 *
 * - 收到的每个字节都算存活, 包括仍在传输中的帧.
 * - [interval] 内没有收到完整消息时发送 ping, 与已发布的各版本相同. 接收一帧的途中另外每 [receivingInterval] 发送一次: 对端正忙于发送,
 *   它自己的 ping 排在这一帧之后, 这些 ping 是它能看到的本端动静.
 * - [timeout] 内没有收到任何字节则判定失联, 除非对端还不可能应答: 排在其他帧之后的 ping, 只要对端仍在收走它之前的字节, 就从它真正写出之后
 *   才开始计时 (`timeout - interval`, 即各版本中一个 ping 能等到的时长). 本端发送的其他内容都不算, 因此停止读取或不再应答的对端照旧失联.
 *
 * 线程安全. [now] 须为单调时钟.
 */
internal class PeerLiveness(
    private val interval: Long,
    private val timeout: Long,
    private val receivingInterval: Long,
    private val now: LongSupplier,
) {

    /** A ping of this connection. zh-CN: 本连接的一次 ping. */
    class Ping internal constructor(internal val queuedAt: Long) {
        internal var writtenAt: Long? = null
    }

    /** What the heartbeat has to do. zh-CN: 心跳要做的事. */
    class Check internal constructor(
        /** The peer is lost: nothing came for so long. zh-CN: 对端失联: 这么久没有收到任何字节. */
        @JvmField val lostAfterMillis: Long?,
        /** The ping to send, if any. zh-CN: 要发送的 ping (如有). */
        @JvmField val ping: Ping?,
        /** When to check again. zh-CN: 多久之后再检查. */
        @JvmField val nextMillis: Long,
    )

    private var started = false
    private var receivedAt = now.asLong
    private var messageAt = receivedAt
    private var takenAt = receivedAt
    private var pingedAt = receivedAt

    /** First bytes of the frame that is arriving. zh-CN: 正在接收的帧的首批字节. */
    private var frameAt: Long? = null

    /** The ping that is not written yet. zh-CN: 尚未写出的 ping. */
    private var queued: Ping? = null

    /** The first ping since the last received byte. zh-CN: 最近一次收到字节之后的第一个 ping. */
    private var unanswered: Ping? = null

    /**
     * The heartbeat starts (the peer speaks protocol v2): what happened before does not count, and no ping is sent before.
     * zh-CN: 心跳开始 (对端支持协议 v2): 此前的情况不算, 在此之前也不发送 ping.
     */
    @Synchronized
    fun start() {
        started = true
        receivedAt = now.asLong
        messageAt = receivedAt
        pingedAt = receivedAt
        unanswered = null
    }

    /** Bytes arrived. Returns the ping to send, if any. zh-CN: 收到字节. 返回要发送的 ping (如有). */
    @Synchronized
    fun onReceived(): Ping? {
        val time = now.asLong
        receivedAt = time
        unanswered = null
        val arrivingSince = frameAt ?: time.also { frameAt = it }
        return if (started && time - maxOf(arrivingSince, pingedAt) >= receivingInterval) newPing(time) else null
    }

    /** A whole message arrived. zh-CN: 收到一条完整消息. */
    @Synchronized
    fun onMessage() {
        messageAt = now.asLong
        frameAt = null
    }

    /** The socket took outgoing bytes. zh-CN: 套接字收走了出站字节. */
    @Synchronized
    fun onTaken() {
        takenAt = now.asLong
    }

    /** The socket took the whole frame of [ping]. zh-CN: 套接字收走了 [ping] 的整个帧. */
    @Synchronized
    fun onWritten(ping: Ping) {
        ping.writtenAt = now.asLong
        if (queued === ping) queued = null
    }

    @Synchronized
    fun check(): Check {
        val time = now.asLong
        val silent = time - receivedAt
        var next = interval
        if (silent >= timeout) {
            val waited = unanswered?.let { time - (it.writtenAt ?: maxOf(it.queuedAt, takenAt)) } ?: silent
            val remaining = timeout - interval - waited
            if (remaining <= 0) return Check(silent, null, interval)
            next = minOf(interval, remaining)
        }
        return Check(null, if (time - messageAt >= interval) newPing(time) else null, next)
    }

    /** At most one ping waits for the socket. zh-CN: 最多一个 ping 在等待写出. */
    private fun newPing(time: Long): Ping? {
        val waiting = queued
        val ping = waiting ?: Ping(time).also { queued = it; pingedAt = time }
        if (unanswered == null) unanswered = ping
        return if (waiting == null) ping else null
    }

    /** Reports every read that brought bytes. zh-CN: 每次读到字节都回报. */
    class Input(input: InputStream, private val onReceived: Runnable) : FilterInputStream(input) {

        override fun read(): Int = super.read().also { if (it >= 0) onReceived.run() }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) onReceived.run() }

    }

    /**
     * Writes in slices and reports each one the socket took, so that a large frame on a slow network shows its progress.
     * zh-CN: 分片写出, 套接字每收走一片就回报, 使慢速网络上的大帧能看出进展.
     */
    class Output(private val output: OutputStream, private val onTaken: Runnable) : OutputStream() {

        override fun write(b: Int) {
            output.write(b)
            onTaken.run()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var done = 0
            while (done < len) {
                val count = minOf(WRITE_SLICE_BYTES, len - done)
                output.write(b, off + done, count)
                done += count
                onTaken.run()
            }
        }

        override fun flush() = output.flush()

        override fun close() = output.close()

    }

    companion object {

        /** Largest piece of a frame written at once. zh-CN: 一次写出的最大片段. */
        const val WRITE_SLICE_BYTES = 16 * 1024

        /**
         * Bound of the send buffer of the socket. Bytes that only reached that buffer say nothing about the peer; left to
         * itself the system keeps some MiB in there. Enough for 25 MB/s at a round trip time of 10 ms.
         * zh-CN: 套接字发送缓冲的上限. 只进了该缓冲的字节说明不了对端的状态, 而系统默认会在其中保留数 MiB. 往返 10 ms 时足够 25 MB/s.
         */
        const val SEND_BUFFER_BYTES = 256 * 1024

    }

}
