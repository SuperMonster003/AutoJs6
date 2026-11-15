package org.autojs.autojs.pluginclient

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.autojs.autojs.util.NetworkUtils
import java.net.Inet4Address

/**
 * Default network callback of server mode (issue #600), registered while the server listens ([start] / [stop]).
 * Availability, loss and link property changes of the default network are coalesced for [DEBOUNCE_MILLIS] and then
 * reported once through [onChanged] on the main thread, so a quick series of switches announces the server once.
 * Capability changes are not followed (Wi-Fi reports one for every change of the signal strength). The first reports
 * right after registration describe the current network; [ServerNetworkFollower] finds them equal to its baseline.
 * Same pattern as the client mode reconnector (`DevPluginClientReconnector.registerNetworkCallback`).
 *
 * zh-CN: 服务端模式的默认网络回调 (issue #600), 在服务端监听期间注册 ([start] / [stop]). 默认网络的可用, 丢失与链路属性变化合并
 * [DEBOUNCE_MILLIS] 后在主线程经 [onChanged] 报告一次, 短时间内连续切换只重新广播一次. 不跟随能力变化 (Wi-Fi 的信号强度每变一次就报告一次).
 * 注册后立即报告的是当前网络, [ServerNetworkFollower] 会发现它与基线相同. 写法同客户端模式的重连器 (`DevPluginClientReconnector.registerNetworkCallback`).
 */
internal class ServerNetworkMonitor(context: Context, private val onChanged: () -> Unit) {

    private val appContext = context.applicationContext

    private val handler = Handler(Looper.getMainLooper())

    private val report = Runnable { onChanged() }

    private var callback: ConnectivityManager.NetworkCallback? = null

    val isRegistered: Boolean
        @Synchronized get() = callback != null

    @Synchronized
    fun start() {
        if (callback != null) return
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        val registration = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = schedule()
            override fun onLost(network: Network) = schedule()
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = schedule()
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.registerDefaultNetworkCallback(registration, handler)
            } else {
                manager.registerDefaultNetworkCallback(registration)
            }
        }.onSuccess { callback = registration }.onFailure { Log.w(TAG, "Unable to register the network callback", it) }
    }

    @Synchronized
    fun stop() {
        handler.removeCallbacks(report)
        val registration = callback ?: return
        callback = null
        runCatching { appContext.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(registration) }
            .onFailure { Log.w(TAG, "Unable to unregister the network callback", it) }
    }

    private fun schedule() {
        handler.removeCallbacks(report)
        handler.postDelayed(report, DEBOUNCE_MILLIS)
    }

    companion object {

        private val TAG = ServerNetworkMonitor::class.java.simpleName

        const val DEBOUNCE_MILLIS = 1_000L

        /**
         * The network state server mode shows and follows. The address is the IPv4 address of a Wi-Fi or Ethernet
         * network (the default network first, then the others, VPNs left out), which is where a computer on the LAN
         * reaches the server; without one it is the first non-loopback IPv4 address of the device as before
         * (`NetworkUtils.getIpAddress`, which also covers the hotspot of the device and mobile data).
         * zh-CN: 服务端模式显示并跟随的网络状态. 地址取 Wi-Fi 或以太网网络的 IPv4 地址 (先默认网络, 再其他网络, 不含 VPN), 局域网中的电脑
         * 由此连接服务端; 没有这类网络时沿用设备第一个非回环 IPv4 地址 (`NetworkUtils.getIpAddress`, 也覆盖设备热点与移动数据).
         */
        @JvmStatic
        fun read(context: Context): ServerNetworkFollower.Snapshot {
            val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
            val default = runCatching { manager?.activeNetwork }.getOrNull()
            val address = runCatching { lanAddress(manager, default) }.getOrNull() ?: NetworkUtils.getIpAddress()
            return ServerNetworkFollower.Snapshot(default, address, address != NetworkUtils.DEFAULT_IP_ADDRESS)
        }

        @JvmStatic
        fun address(context: Context): String = read(context).address

        @Suppress("DEPRECATION")
        private fun lanAddress(manager: ConnectivityManager?, default: Network?): String? {
            manager ?: return null
            val networks = listOfNotNull(default) + manager.allNetworks.filter { it != default }
            for (network in networks) {
                val capabilities = manager.getNetworkCapabilities(network) ?: continue
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                ) continue
                val ipv4 = manager.getLinkProperties(network)?.linkAddresses
                    ?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
                if (ipv4 != null) return ipv4.hostAddress
            }
            return null
        }
    }
}
