package org.autojs.autojs.core.http

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * feedback-680 P19.3 (Q110): a change of the system proxy drops the idle pooled connections before the next request,
 * in both directions, also from a pool a script set via client options, and a connection that a request still held
 * at the change once it is given back.
 *
 * zh-CN: feedback-680 P19.3 (Q110): 系统代理变化后, 下一个请求开始前清空连接池里的空闲连接, 开 / 关两个方向都如此, 脚本经 client 选项设置的连接池也一样;
 * 变化时仍被请求占用的连接, 归还后也被清掉.
 */
class SystemProxyWatchTest {

    private lateinit var server: KeepAliveServer

    @Before
    fun setUp() {
        server = KeepAliveServer()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun firstCheckOnlyRecordsAndEachChangeCallsOnce() {
        var proxy = "none"
        val changes = AtomicInteger()
        val watch = SystemProxyWatch({ proxy }) { changes.incrementAndGet() }
        assertFalse(watch.check())
        assertFalse(watch.check())
        proxy = "10.0.2.2:8080"
        assertTrue(watch.check())
        assertFalse(watch.check())
        proxy = "none"
        assertTrue(watch.check())
        assertEquals(2, changes.get())
    }

    @Test
    fun currentSnapshotFollowsTheSystemProperties() {
        val key = "http.proxyHost"
        val saved = System.getProperty(key)
        try {
            System.clearProperty(key)
            val before = SystemProxyWatch.currentSnapshot()
            assertEquals(before, SystemProxyWatch.currentSnapshot())
            System.setProperty(key, "10.0.2.2")
            assertFalse(before == SystemProxyWatch.currentSnapshot())
        } finally {
            if (saved == null) System.clearProperty(key) else System.setProperty(key, saved)
        }
    }

    @Test
    fun pooledConnectionIsDroppedWhenTheProxyIsSetAndAgainWhenItIsCleared() {
        var proxy = "none"
        val okhttp = direct(MutableOkHttp { proxy })
        get(okhttp.client())
        get(okhttp.client())
        assertEquals("unchanged proxy reuses the connection", 1, server.connections.get())
        proxy = "10.0.2.2:8080"
        get(okhttp.client())
        assertEquals("proxy set: new connection", 2, server.connections.get())
        get(okhttp.client())
        assertEquals(2, server.connections.get())
        proxy = "none"
        get(okhttp.client())
        assertEquals("proxy cleared: new connection", 3, server.connections.get())
    }

    @Test
    fun poolsOfClientsBuiltPerRequestAreDroppedToo() {
        var proxy = "none"
        val okhttp = direct(MutableOkHttp { proxy })
        val custom = okhttp.track(okhttp.client().newBuilder().connectionPool(ConnectionPool()).build())
        get(custom)
        get(okhttp.client())
        assertEquals(1, custom.connectionPool.idleConnectionCount())
        assertEquals(1, okhttp.client().connectionPool.idleConnectionCount())
        proxy = "10.0.2.2:8080"
        get(okhttp.client())
        assertEquals("the other pool is emptied by the request of the shared client", 0, custom.connectionPool.idleConnectionCount())
        assertEquals(1, okhttp.client().connectionPool.idleConnectionCount())
    }

    @Test
    fun connectionHeldAcrossTheChangeIsDroppedWhenGivenBack() {
        var proxy = "none"
        val okhttp = direct(MutableOkHttp { proxy })
        get(okhttp.client())
        val slow = thread { get(okhttp.client(), "/slow") }
        assertTrue(server.slowArrived.await(10, TimeUnit.SECONDS))
        proxy = "10.0.2.2:8080"
        get(okhttp.client())
        assertEquals("the held connection is not idle, so the request opens another", 2, server.connections.get())
        server.slowRelease.countDown()
        slow.join(10_000)
        assertEquals("the connection held across the change is dropped once given back", 0, okhttp.client().connectionPool.idleConnectionCount())
        get(okhttp.client())
        assertEquals(3, server.connections.get())
        get(okhttp.client())
        assertEquals("no change since: reused", 3, server.connections.get())
    }

    // The test JVM may carry proxy properties of its own, so the requests themselves never use one.
    private fun direct(okhttp: MutableOkHttp) = okhttp.apply { muteClient(client().newBuilder().proxy(Proxy.NO_PROXY)) }

    private fun get(client: OkHttpClient, path: String = "/") {
        client.newCall(Request.Builder().url("http://127.0.0.1:${server.port}$path").build()).execute().use {
            assertEquals(200, it.code)
            it.body!!.string()
        }
    }

    private class KeepAliveServer : AutoCloseable {

        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port = socket.localPort
        val connections = AtomicInteger()
        val slowArrived = CountDownLatch(1)
        val slowRelease = CountDownLatch(1)

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    connections.incrementAndGet()
                    thread(isDaemon = true) { serve(client) }
                }
            }
        }

        private fun serve(client: Socket) = client.use {
            val input = it.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val output = it.getOutputStream()
            while (true) {
                val line = input.readLine() ?: return
                while (true) {
                    val header = input.readLine() ?: return
                    if (header.isEmpty()) break
                }
                if (line.contains("/slow")) {
                    slowArrived.countDown()
                    slowRelease.await(10, TimeUnit.SECONDS)
                }
                val body = "ok"
                output.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: keep-alive\r\n\r\n$body".toByteArray(Charsets.ISO_8859_1))
                output.flush()
            }
        }

        override fun close() = socket.close()

    }

}
