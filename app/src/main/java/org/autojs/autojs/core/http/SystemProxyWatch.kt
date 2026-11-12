package org.autojs.autojs.core.http

import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.Response
import java.net.ProxySelector

/**
 * Calls [onChange] before a request once the system proxy differs from the one the previous request saw (feedback-680
 * P19.3, Q110). OkHttp keys pooled connections by address, and the address of a client without a proxy of its own only
 * names the default ProxySelector, so a connection opened before the system proxy was set or cleared kept being reused
 * with its old route. [MutableOkHttp] drops its idle connections in [onChange]. A request that is already running when
 * the proxy changes finishes on its connection; [eventListenerFactory] calls [onChange] again when that connection is
 * given back, so no later request picks it up.
 *
 * zh-CN: 系统代理与上一个请求看到的不同时, 在请求开始前调用 [onChange] (feedback-680 P19.3, Q110). OkHttp 按地址复用连接池里的连接, 没有自带代理的客户端的
 * 地址只记着默认 ProxySelector, 所以设置或清除系统代理之前建立的连接会按旧路线继续被复用. [MutableOkHttp] 在 [onChange] 里清空空闲连接. 代理变化时已在
 * 进行中的请求仍在原连接上完成; [eventListenerFactory] 在该连接归还时再调用一次 [onChange], 后续请求不会再取到它.
 */
class SystemProxyWatch(
    private val snapshot: () -> Any = ::currentSnapshot,
    private val onChange: () -> Unit,
) : Interceptor {

    private var mLast: Any? = null

    // Counts the changes; a connection taken in an earlier generation has an old route.
    // zh-CN: 变化次数; 在更早的代次里取得的连接按旧路线建立.
    @Volatile
    private var mGeneration = 0

    /**
     * For `OkHttpClient.Builder.eventListenerFactory`: when a call gives back a connection it took before the latest
     * change, calls [onChange] so that the connection, idle again, is dropped as well. A client whose event listener a
     * script replaced via client options keeps such a connection until it is closed.
     *
     * zh-CN: 用于 `OkHttpClient.Builder.eventListenerFactory`: 请求归还的连接是在最近一次变化之前取得的时, 调用 [onChange], 让这条重新空闲的连接也被清掉.
     * 脚本经 client 选项替换了事件监听器的客户端, 会保留这类连接直到它被关闭.
     */
    val eventListenerFactory = EventListener.Factory { ConnectionGeneration() }

    override fun intercept(chain: Interceptor.Chain): Response {
        check()
        return chain.proceed(chain.request())
    }

    /**
     * Returns true and calls [onChange] when the system proxy changed since the previous call; the first call only records it.
     *
     * zh-CN: 系统代理自上次调用以来有变化时返回 true 并调用 [onChange]; 第一次调用只记录.
     */
    fun check(): Boolean {
        val current = snapshot()
        val changed = synchronized(this) {
            val previous = mLast
            mLast = current
            (previous != null && previous != current).also { if (it) mGeneration++ }
        }
        if (changed) onChange()
        return changed
    }

    private inner class ConnectionGeneration : EventListener() {

        // Events of one call arrive one after another, so a plain field is enough.
        // zh-CN: 同一请求的事件依次到达, 普通字段即可.
        private var mAcquired = -1

        override fun connectionAcquired(call: Call, connection: Connection) {
            mAcquired = mGeneration
        }

        override fun connectionReleased(call: Call, connection: Connection) {
            if (mAcquired != -1 && mAcquired != mGeneration) onChange()
            mAcquired = -1
        }

    }

    private data class Snapshot(val properties: List<String?>, val selector: ProxySelector?)

    companion object {

        // Android sets the http / https properties from the global and the per-network proxy; a PAC proxy replaces the default selector.
        // zh-CN: Android 按全局代理与当前网络的代理设置 http / https 这几项属性; PAC 代理会替换默认 selector.
        private val PROPERTIES = listOf(
            "http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort",
            "http.nonProxyHosts", "https.nonProxyHosts", "socksProxyHost", "socksProxyPort",
        )

        @JvmStatic
        fun currentSnapshot(): Any = Snapshot(PROPERTIES.map { System.getProperty(it) }, ProxySelector.getDefault())

    }

}
