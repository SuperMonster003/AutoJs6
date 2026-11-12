package org.autojs.autojs.core.http

import android.util.Log
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.Collections
import java.util.WeakHashMap

/**
 * Created by Stardust on Apr 11, 2018.
 * Modified by SuperMonster003 as of Sep 8, 2022.
 */
class MutableOkHttp @JvmOverloads constructor(
    systemProxy: () -> Any = SystemProxyWatch::currentSnapshot,
) : OkHttpClient() {

    private var mTimeout = DEFAULT_TIMEOUT
    private var mIsInsecure = DEFAULT_IS_INSECURE
    private lateinit var mOkHttpClient: OkHttpClient
    private val mInterceptors: MutableList<Interceptor> = ArrayList()

    // Connection pools of the clients built here, held weakly: the shared one, and those a script set via client options.
    // zh-CN: 这里构建的客户端的连接池 (弱引用): 共享的那个, 以及脚本经 client 选项设置的.
    private val mPools: MutableSet<ConnectionPool> = Collections.newSetFromMap(WeakHashMap())

    private val mProxyWatch = SystemProxyWatch(systemProxy) { evictIdleConnections() }

    @JvmField
    var maxRetries = DEFAULT_MAX_RETRIES

    init {
        mInterceptors.add(LocalNetworkDiagnostics())
        mInterceptors.add(mProxyWatch)
        mInterceptors.add(getRetryInterceptor())
        muteClient(Builder().eventListenerFactory(mProxyWatch.eventListenerFactory))
    }

    fun client() = mOkHttpClient

    @Synchronized
    fun muteClient(builder: Builder) {
        mInterceptors.forEach { if (it !in builder.interceptors()) builder.addInterceptor(it) }
        mOkHttpClient = track(builder.build())
    }

    /**
     * Remembers the connection pool of [client], so that a change of the system proxy also drops its idle connections.
     *
     * zh-CN: 记下 [client] 的连接池, 系统代理变化时一并清空其中的空闲连接.
     */
    fun track(client: OkHttpClient): OkHttpClient = client.also { synchronized(mPools) { mPools.add(it.connectionPool) } }

    private fun evictIdleConnections() {
        synchronized(mPools) { mPools.toList() }.forEach { it.evictAll() }
    }

    private fun getRetryInterceptor() = Interceptor { chain ->

        // @Reference to stackoverflow.com by SuperMonster003 on Apr 9, 2024.
        //  ! https://stackoverflow.com/questions/24562716/how-to-retry-http-requests-with-okhttp-retrofit

        val request = chain.request()
        var response = chain.proceed(request)
        var tryCount = 0
        while (!response.isSuccessful && tryCount < maxRetries) {
            Log.w(TAG, "Request is not successful - $tryCount")
            tryCount++
            response.close()
            response = chain.proceed(request)
        }
        response
    }

    @Suppress("MayBeConstant")
    companion object {

        private val TAG = MutableOkHttp::class.java.simpleName

        @JvmField
        val DEFAULT_TIMEOUT = 30 * 1000L

        @JvmField
        val DEFAULT_IS_INSECURE = false

        @JvmField
        val DEFAULT_MAX_RETRIES = 3

    }

}
