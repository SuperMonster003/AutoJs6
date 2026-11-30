package org.autojs.autojs.pluginclient

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * The heartbeat of the development connection (3-Probe Q240): a peer that is still sending or taking a large frame on a
 * slow network is not given up, one that is gone is given up as before. Time is simulated.
 * zh-CN: 开发连接的心跳 (3-Probe Q240): 在慢速网络上仍在发送或收走一个大帧的对端不判失联, 已经不在的对端照旧判失联. 时间为模拟.
 */
class PeerLivenessTest {

    private var time = 5_000_000L
    private val origin = time
    private val liveness = PeerLiveness(INTERVAL, TIMEOUT, RECEIVING) { time }
    private var nextCheck = 0L

    /** When pings were sent and when the peer was given up, in ms since the heartbeat started. zh-CN: ping 的发送时刻与判失联的时刻 (心跳开始后的毫秒数). */
    private val pings = mutableListOf<Long>()
    private var lostAt: Long? = null

    /** Whether the socket takes a ping at once. zh-CN: 套接字是否立即收走 ping. */
    private var pingsAreTaken = true
    private val waiting = mutableListOf<PeerLiveness.Ping>()

    private val elapsed get() = time - origin

    private fun start() {
        liveness.start()
        nextCheck = time + INTERVAL
    }

    private fun send(ping: PeerLiveness.Ping?) {
        if (ping == null) return
        pings += elapsed
        waiting += ping
        if (pingsAreTaken) takeWaiting()
    }

    private fun takeWaiting() {
        waiting.forEach { liveness.onWritten(it) }
        waiting.clear()
    }

    private fun receive() = send(liveness.onReceived())

    private fun receiveMessage() {
        receive()
        liveness.onMessage()
    }

    /** Lets the time pass until [until] (ms since the start), in steps of 100 ms. zh-CN: 让时间走到 [until] (开始后的毫秒数), 每步 100 ms. */
    private fun pass(until: Long, everySecond: () -> Unit = {}) {
        while (elapsed < until && lostAt == null) {
            time += 100
            if (elapsed % 1_000 == 0L) everySecond()
            if (time >= nextCheck) {
                val check = liveness.check()
                if (check.lostAfterMillis != null) {
                    lostAt = elapsed
                    return
                }
                send(check.ping)
                nextCheck = time + check.nextMillis
            }
        }
    }

    @Test
    fun aFrameThatIsStillArrivingIsASignOfLife() {
        start()
        pass(300_000) { receive() }
        assertNull("a frame that takes 300 s", lostAt)
        liveness.onMessage()
        pass(350_000)
        assertNull(lostAt)
    }

    @Test
    fun aPeerThatStopsInTheMiddleOfAFrameIsLost() {
        start()
        pass(100_000) { receive() }
        pass(400_000)
        assertTrue("lost 60 to 80 s after the last byte, not at $lostAt", lostAt in 160_000L..180_000L)
    }

    @Test
    fun aSilentPeerIsLostAtTheSameTimeAsBefore() {
        for (last in 0L..19_000L step 500L) {
            val test = PeerLivenessTest()
            test.start()
            test.pass(last)
            test.receiveMessage()
            test.pass(300_000)
            // What the released versions do at every 20 s. zh-CN: 已发布的版本每 20 s 做的判断.
            val ticks = (1..20).map { it * INTERVAL }
            val expectedLost = ticks.first { it - last >= TIMEOUT }
            assertEquals("lost, last message at $last", expectedLost, test.lostAt)
            assertEquals("pings, last message at $last", ticks.filter { it - last >= INTERVAL && it < expectedLost }, test.pings)
        }
    }

    @Test
    fun aPingThatIsWrittenALittleLaterDelaysTheEndOnlyByThat() {
        start()
        pingsAreTaken = false
        pass(20_300)
        takeWaiting()
        pingsAreTaken = true
        pass(300_000)
        assertEquals(60_300L, lostAt)
    }

    @Test
    fun answeredPingsKeepTheConnection() {
        start()
        pass(600_000) {
            if (pings.isNotEmpty()) {
                pings.clear()
                receiveMessage()
            }
        }
        assertNull(lostAt)
    }

    @Test
    fun aPeerThatSendsALargeFrameGetsPings() {
        start()
        pass(2_000)
        pass(32_000) { receive() }
        // The first byte came at 3 s; a ping every 5 s, and the one after 20 s without a message.
        // zh-CN: 第一个字节在 3 s 时到达; 每 5 s 一个 ping, 另有 20 s 没有消息时的那一个.
        val expected = listOf(8_000L, 13_000L, 18_000L, 20_000L, 25_000L, 30_000L)
        assertEquals(expected, pings)
    }

    @Test
    fun pingsDoNotStopWhileALargeFrameArrives() {
        // Released peers (VSCode extension up to 1.3.0, JetBrains plugin 1.0.0) give up 25 s after the last byte from here;
        // the ping they sent before that waits behind their own frame.
        // zh-CN: 已发布的对端 (VSCode 扩展 1.3.0 及以前, JetBrains 插件 1.0.0) 在最后一次收到本端字节 25 s 后判失联, 它们此前发出的 ping 排在自己的大帧之后.
        start()
        receiveMessage()
        pass(300_000) { receive() }
        var last = 0L
        for (at in pings + 300_000L) {
            assertTrue("no ping between $last and $at", at - last <= 10_000)
            last = at
        }
    }

    @Test
    fun shortFramesDoNotCausePings() {
        start()
        pass(19_000) { receiveMessage() }
        pass(34_000) // Longer than the pause between two pings. zh-CN: 长于两个 ping 的间隔.
        receiveMessage()
        assertEquals(emptyList<Long>(), pings)
    }

    @Test
    fun aPeerThatStillTakesALargeFrameIsNotLost() {
        start()
        pingsAreTaken = false
        pass(300_000) { liveness.onTaken() }
        assertNull("a frame that takes 300 s", lostAt)
        assertEquals("one ping waits behind the frame", 1, waiting.size)
        takeWaiting()
        pingsAreTaken = true
        pass(301_000)
        receiveMessage()
        pass(350_000)
        assertNull(lostAt)
    }

    @Test
    fun aPeerThatTookALargeFrameButDoesNotAnswerIsLost() {
        start()
        pingsAreTaken = false
        pass(300_000) { liveness.onTaken() }
        takeWaiting()
        pingsAreTaken = true
        // Other messages still go out. zh-CN: 其他消息仍在发出.
        pass(600_000) { liveness.onTaken() }
        assertTrue("lost 40 s after the ping was written, not at $lostAt", lostAt in 340_000L..341_000L)
    }

    @Test
    fun aPeerThatStopsTakingALargeFrameIsLost() {
        start()
        pingsAreTaken = false
        pass(100_000) { liveness.onTaken() }
        pass(600_000)
        assertTrue("lost 40 s after it last took something, not at $lostAt", lostAt in 140_000L..141_000L)
    }

    @Test
    fun aPeerThatTakesNothingAtAllIsLostAtTheSameTimeAsBefore() {
        start()
        pingsAreTaken = false
        pass(300_000)
        assertEquals(60_000L, lostAt)
    }

    @Test
    fun outgoingTrafficDoesNotHideASilentPeer() {
        start()
        pass(300_000) { liveness.onTaken() }
        assertEquals(60_000L, lostAt)
    }

    @Test
    fun aPingThatWaitsIsNotForgottenWhenBytesArrive() {
        start()
        pingsAreTaken = false
        pass(25_000)
        receive()
        pass(300_000)
        // The ping of 20 s still waits: no second one behind it, and the peer is lost 60 s after the byte.
        // zh-CN: 20 s 时的 ping 仍在等待: 不再排第二个, 且在收到该字节 60 s 之后判失联.
        assertEquals(listOf(20_000L), pings)
        assertTrue("lost at $lostAt", lostAt in 85_000L..100_000L)
    }

    @Test
    fun nothingIsSentBeforeTheHeartbeatStarts() {
        repeat(120) {
            time += 1_000
            assertNull(liveness.onReceived())
        }
        start()
        time += 6_000
        assertNotNull("the frame is still arriving", liveness.onReceived())
    }

    /* The streams. zh-CN: 流. */

    @Test
    fun theInputReportsEveryReadOfAFrame() {
        val frame = ByteArray(100_000) { it.toByte() }
        // 1000 bytes a second: the frame takes 100 s. zh-CN: 每秒 1000 字节: 这一帧要 100 s.
        val slow = object : InputStream() {
            private var at = 0
            override fun read() = if (at >= frame.size) -1 else frame[at++].toInt() and 0xff
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (at >= frame.size) return -1
                pass(elapsed + 1_000)
                val count = minOf(1_000, len, frame.size - at)
                System.arraycopy(frame, at, b, off, count)
                at += count
                return count
            }
        }
        start()
        val input = BufferedInputStream(PeerLiveness.Input(slow) { receive() })
        val read = ByteArray(frame.size)
        var done = 0
        while (done < read.size) done += input.read(read, done, read.size - done)
        assertArrayEquals(frame, read)
        assertEquals(100_000L, elapsed)
        assertNull(lostAt)
        assertEquals(-1, input.read())
        var reports = 0
        val single = PeerLiveness.Input(byteArrayOf(1, 2).inputStream()) { reports++ }
        assertEquals(1, single.read())
        assertEquals(2, single.read())
        assertEquals(-1, single.read())
        assertEquals(2, reports)
    }

    @Test
    fun theOutputWritesInSlicesAndReportsEachOne() {
        val taken = ByteArrayOutputStream()
        val slices = mutableListOf<Int>()
        var reports = 0
        val output = PeerLiveness.Output(object : OutputStream() {
            override fun write(b: Int) = taken.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) {
                assertEquals("reported after every slice", slices.size, reports)
                slices += len
                taken.write(b, off, len)
            }
        }) { reports++ }
        val frame = ByteArray(100_000) { (it * 7).toByte() }
        BufferedOutputStream(output).apply {
            write(frame, 0, 8)
            write(frame, 8, frame.size - 8)
            flush()
        }
        assertArrayEquals(frame, taken.toByteArray())
        assertTrue("slices of at most 16 KiB: $slices", slices.all { it <= 16 * 1024 })
        assertEquals(slices.size, reports)
        output.write(1)
        assertEquals(slices.size + 1, reports)
    }

    @Test
    fun aSliceTheSocketRefusesIsNotReported() {
        var reports = 0
        val output = PeerLiveness.Output(object : OutputStream() {
            private var room = 2
            override fun write(b: Int) = throw IOException("closed")
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (room-- == 0) throw IOException("closed")
            }
        }) { reports++ }
        var failed = false
        try {
            output.write(ByteArray(64 * 1024))
        } catch (e: IOException) {
            failed = true
        }
        assertTrue(failed)
        assertEquals(2, reports)
    }

    private companion object {
        const val INTERVAL = JsonSocket.HEARTBEAT_INTERVAL
        const val TIMEOUT = JsonSocket.HEARTBEAT_TIMEOUT
        const val RECEIVING = JsonSocket.RECEIVING_PING_INTERVAL
    }

}
