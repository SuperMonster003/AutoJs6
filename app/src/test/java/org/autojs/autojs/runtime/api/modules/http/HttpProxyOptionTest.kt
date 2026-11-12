package org.autojs.autojs.runtime.api.modules.http

import org.autojs.autojs.core.http.MutableOkHttp
import org.autojs.autojs.runtime.api.modules.http.RequestBuilder.Companion.applyOkHttpClientBuilder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.ConsString
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.Wrapper
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector

/**
 * feedback-680 P19.4 (Q111): the forms of `client.proxy` (kept for later requests of the same client) and of the
 * request-only `proxy` option, and the error that lists the accepted forms.
 *
 * zh-CN: feedback-680 P19.4 (Q111): `client.proxy` (同一客户端的后续请求沿用) 与仅对本次请求生效的 `proxy` 选项的各种写法, 以及列出可用写法的报错.
 */
class HttpProxyOptionTest {

    private lateinit var cx: Context
    private lateinit var scope: VarScope

    @Before
    fun setUp() {
        cx = Context.enter()
        cx.languageVersion = Context.VERSION_ES6
        scope = cx.initStandardObjects()
    }

    @After
    fun tearDown() {
        Context.exit()
    }

    @Test
    fun stringForms() {
        assertProxy(Proxy.Type.HTTP, "10.0.2.2", 8080, HttpProxyOption.parse("10.0.2.2:8080", OPTION))
        assertProxy(Proxy.Type.HTTP, "proxy.example", 3128, HttpProxyOption.parse(" http://proxy.example:3128/ ", OPTION))
        assertProxy(Proxy.Type.HTTP, "h", 1, HttpProxyOption.parse("HTTP://h:1", OPTION))
        assertProxy(Proxy.Type.SOCKS, "h", 1080, HttpProxyOption.parse("socks5://h:1080", OPTION))
        assertProxy(Proxy.Type.SOCKS, "h", 1080, HttpProxyOption.parse("socks://h:1080", OPTION))
        assertProxy(Proxy.Type.HTTP, "::1", 8080, HttpProxyOption.parse("[::1]:8080", OPTION))
        assertProxy(Proxy.Type.SOCKS, "fe80::1", 1080, HttpProxyOption.parse("socks5://[fe80::1]:1080", OPTION))
        assertProxy(Proxy.Type.HTTP, "10.0.2.2", 8080, HttpProxyOption.parse(ConsString("10.0.2.2:", "8080"), OPTION))
        assertSame(Proxy.NO_PROXY, HttpProxyOption.parse("direct", OPTION))
        assertSame(Proxy.NO_PROXY, HttpProxyOption.parse("DIRECT", OPTION))
    }

    @Test
    fun objectForms() {
        assertProxy(Proxy.Type.HTTP, "h", 8080, HttpProxyOption.parse(js("({ host: 'h', port: 8080 })"), OPTION))
        assertProxy(Proxy.Type.SOCKS, "h", 1080, HttpProxyOption.parse(js("({ host: 'h', port: '1080', type: 'SOCKS5' })"), OPTION))
        assertProxy(Proxy.Type.SOCKS, "h", 1080, HttpProxyOption.parse(js("({ host: 'h', port: 1080, type: java.net.Proxy.Type.SOCKS })"), OPTION))
        assertProxy(Proxy.Type.HTTP, "::1", 80, HttpProxyOption.parse(js("({ host: '[::1]', port: 80, type: 'http' })"), OPTION))
        assertSame(Proxy.NO_PROXY, HttpProxyOption.parse(js("({ type: 'direct' })"), OPTION))
    }

    @Test
    fun javaProxyPassesThrough() {
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("h", 1))
        assertSame(proxy, HttpProxyOption.parse(proxy, OPTION))
        assertSame(proxy, HttpProxyOption.parse(Wrapper { proxy }, OPTION))
        assertSame(Proxy.NO_PROXY, HttpProxyOption.parse(js("java.net.Proxy.NO_PROXY"), OPTION))
    }

    @Test
    fun wrongValuesListTheAcceptedForms() {
        mapOf(
            "h" to "the port is missing",
            "h:0" to "from 1 to 65535",
            "h:65536" to "from 1 to 65535",
            "h:x" to "from 1 to 65535",
            ":8080" to "the host is empty",
            "" to "the port is missing",
            "https://h:443" to "the scheme \"https\"",
            "socks4://h:1080" to "the scheme \"socks4\"",
            "http://u:p@h:1" to "client.proxyAuthenticator",
            "http://h:1/path" to "no path",
            "::1:80" to "brackets",
            "[::1:80" to "closing bracket",
        ).forEach { (text, reason) -> assertInvalid(text, "\"$text\"", reason) }
        assertInvalid(js("({ host: 'h' })"), "{ host }", "the port is missing")
        assertInvalid(js("({ port: 80 })"), "{ port }", "the host is missing")
        assertInvalid(js("({ host: 'h', port: 1.5 })"), "{ host, port }", "from 1 to 65535")
        assertInvalid(js("({ host: 'h', port: 80, type: 'https' })"), "{ host, port, type }", "the type \"https\"")
        assertInvalid(js("({ host: 'h', port: 80, username: 'u' })"), "{ host, port, username }", "unknown key \"username\"")
        assertInvalid(js("({ host: 1, port: 80 })"), "{ host, port }", "the host must be a string")
        assertInvalid(8080.0, "8080", null)
        assertInvalid(true, "true", null)
        assertInvalid(js("[1, 2]"), null, null)
    }

    @Test
    fun clientProxyAcceptsTheNewFormsAndStaysForLaterRequests() {
        val okhttp = MutableOkHttp()
        assertProxy(Proxy.Type.HTTP, "h", 1, okhttp.applyOkHttpClientBuilder(options("({ client: { proxy: 'h:1' } })")).proxy!!)
        assertProxy(Proxy.Type.HTTP, "h", 1, okhttp.applyOkHttpClientBuilder(options("({})")).proxy!!)
        assertProxy(Proxy.Type.SOCKS, "h", 2, okhttp.applyOkHttpClientBuilder(options("({ client: { proxy: { host: 'h', port: 2, type: 'socks' } } })")).proxy!!)
        assertProxy(Proxy.Type.SOCKS, "h", 2, okhttp.client().proxy!!)
        val restored = okhttp.applyOkHttpClientBuilder(options("({ client: { proxy: null } })"))
        assertNull("null restores the system proxy", restored.proxy)
        // Not the "direct only" selector the proxied client carried (found on the AVD with the system proxy on).
        // zh-CN: 不是带代理的客户端所用的 "只直连" selector (在开启系统代理的 AVD 上发现).
        assertSame(ProxySelector.getDefault(), restored.proxySelector)
        assertNull(okhttp.applyOkHttpClientBuilder(options("({})")).proxy)
        assertSame(ProxySelector.getDefault(), okhttp.client().proxySelector)
        val javaProxy = okhttp.applyOkHttpClientBuilder(options("({ client: { proxy: new java.net.Proxy(java.net.Proxy.Type.HTTP, new java.net.InetSocketAddress('127.0.0.1', 3)) } })")).proxy!!
        assertEquals(Proxy.Type.HTTP, javaProxy.type())
        assertEquals(3, (javaProxy.address() as InetSocketAddress).port)
    }

    @Test
    fun topLevelProxyAppliesToThisRequestOnly() {
        val okhttp = MutableOkHttp()
        assertProxy(Proxy.Type.SOCKS, "h", 2, okhttp.applyOkHttpClientBuilder(options("({ proxy: 'socks5://h:2' })")).proxy!!)
        assertNull(okhttp.client().proxy)
        assertNull(okhttp.applyOkHttpClientBuilder(options("({})")).proxy)
        assertProxy(Proxy.Type.HTTP, "h", 3, okhttp.applyOkHttpClientBuilder(options("({ proxy: { host: 'h', port: 3 } })")).proxy!!)
        assertNull(okhttp.applyOkHttpClientBuilder(options("({ proxy: undefined })")).proxy)

        // The top-level option wins over the client option for this request, and the client option stays.
        // zh-CN: 本次请求以顶层选项为准, client 选项仍被保存.
        assertSame(Proxy.NO_PROXY, okhttp.applyOkHttpClientBuilder(options("({ client: { proxy: 'h:1' }, proxy: 'direct' })")).proxy)
        assertProxy(Proxy.Type.HTTP, "h", 1, okhttp.client().proxy!!)
        assertProxy(Proxy.Type.HTTP, "h", 1, okhttp.applyOkHttpClientBuilder(options("({})")).proxy!!)
    }

    @Test
    fun wrongValueChangesNothing() {
        val okhttp = MutableOkHttp()
        expectError("\"proxy\"") { okhttp.applyOkHttpClientBuilder(options("({ client: { proxy: 'h:1', followRedirects: false }, proxy: 'nope' })")) }
        expectError("\"client.proxy\"") { okhttp.applyOkHttpClientBuilder(options("({ client: { followRedirects: false, proxy: { host: 'h' } } })")) }
        assertNull(okhttp.client().proxy)
        assertTrue(okhttp.client().followRedirects)
    }

    private fun js(source: String): Any? = cx.evaluateString(scope, source, "test", 1, null)

    private fun options(source: String) = js(source) as NativeObject

    private fun assertProxy(type: Proxy.Type, host: String, port: Int, proxy: Proxy) {
        assertEquals(type, proxy.type())
        val address = proxy.address() as InetSocketAddress
        assertEquals(host, address.hostString)
        assertEquals(port, address.port)
        assertTrue("names stay unresolved", address.isUnresolved)
    }

    private fun assertInvalid(value: Any?, shown: String?, reason: String?) {
        val message = expectError("\"$OPTION\"") { HttpProxyOption.parse(value, OPTION) }
        shown?.let { assertTrue(message, message.contains(it)) }
        reason?.let { assertTrue(message, message.contains(it)) }
    }

    private fun expectError(option: String, block: () -> Unit): String {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            val message = e.message.orEmpty()
            assertTrue(message, message.contains(option))
            assertTrue(message, message.contains(HttpProxyOption.ACCEPTED_FORMS))
            return message
        }
        fail("no error for $option")
        throw AssertionError()
    }

    private companion object {
        const val OPTION = "client.proxy"
    }

}
