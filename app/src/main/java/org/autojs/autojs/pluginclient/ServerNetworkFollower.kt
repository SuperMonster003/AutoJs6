package org.autojs.autojs.pluginclient

/**
 * Follows the network while server mode listens (issue #600). [start] takes the current snapshot as the baseline and
 * publishes its address; each [onNetworkChanged] (sent by [ServerNetworkMonitor] after the default network or its
 * link properties changed) reads a new snapshot, publishes the address when it differs, and asks [readvertise] to
 * announce the server again when the device moved to another network or got another address. Losing every network
 * only publishes the address: there is nothing to announce on, and the next network announces again. A network
 * without an IPv4 address yet (reported before DHCP finished) is not announced either; the address that follows is.
 * After [stop] the events are ignored until the next [start].
 *
 * zh-CN: 服务端模式监听期间跟随网络 (issue #600). [start] 以当前快照为基线并发布其地址; 每次 [onNetworkChanged] (默认网络或其链路属性
 * 变化后由 [ServerNetworkMonitor] 发出) 读取新快照, 地址不同则发布, 设备换到另一个网络或得到另一个地址时调用 [readvertise] 重新广播服务端.
 * 失去全部网络时只发布地址: 没有可广播的网络, 下一个网络到来时再广播. 尚无 IPv4 地址的网络 (DHCP 完成前就报告的) 也不广播, 随后得到
 * 地址时再广播. [stop] 之后忽略事件, 直到下一次 [start].
 */
internal class ServerNetworkFollower(
    private val read: () -> Snapshot,
    private val publish: (address: String) -> Unit,
    private val readvertise: () -> Unit,
) {

    /**
     * [network] identifies the default network (null without one), [address] is the address server mode shows,
     * [hasAddress] is false when no IPv4 address could be found (the address is then a placeholder).
     * zh-CN: [network] 标识默认网络 (没有时为 null), [address] 是服务端模式显示的地址, 找不到 IPv4 地址时 [hasAddress] 为 false (此时地址为占位值).
     */
    data class Snapshot(val network: Any?, val address: String, val hasAddress: Boolean = true)

    private var last: Snapshot? = null

    val isFollowing: Boolean
        @Synchronized get() = last != null

    @Synchronized
    fun start() {
        val now = read()
        last = now
        publish(now.address)
    }

    @Synchronized
    fun onNetworkChanged() {
        val before = last ?: return
        val now = read()
        last = now
        if (now.address != before.address) publish(now.address)
        if (now.network != null && now.hasAddress && now != before) readvertise()
    }

    @Synchronized
    fun stop() {
        last = null
    }
}
