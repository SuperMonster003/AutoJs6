package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.plugin.common.api.PluginInfo
import java.util.concurrent.ConcurrentHashMap

/**
 * Plugin service hosts of the app flavor that the plugin center discovers and probes by their service action
 * (docs/inrt-slim/ROADMAP.md S2). The plugin center is still in the main source set until inrt-slim P6.15 (D35), while the
 * host of Explorer Action plugins moved to the app flavor with the file manager in P6.14 (D36); the app flavor registers
 * that host at start-up ([register], called from `FlavorRegistrations`). A packaged application has no plugin center and
 * registers nothing. Once P6.15 moves the plugin center to the app flavor, the plugin center can call the hosts directly
 * again and this registration point can go.
 *
 * zh-CN: 插件中心按服务 action 发现与探测的 app 风味插件服务宿主 (docs/inrt-slim/ROADMAP.md S2). 插件中心在 inrt-slim P6.15 (D35)
 * 之前仍在 main 源集, 而文件操作插件 (Explorer Action) 的宿主已在 P6.14 随文件管理器移到 app 风味 (D36); app 风味在启动时登记该宿主
 * ([register], 由 `FlavorRegistrations` 调用). 打包应用没有插件中心, 不登记任何内容. P6.15 把插件中心移到 app 风味后, 插件中心可以重新
 * 直接调用这些宿主, 本登记点即可去掉.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
object PluginCenterServiceHosts {

    /** zh-CN: 一类插件服务的发现与探测. */
    interface Host {

        suspend fun discover(context: Context, packageName: String?): List<AidlPluginHost.Discovered>

        suspend fun probe(context: Context, packageName: String): PluginInfo

    }

    private val hosts = ConcurrentHashMap<String, Host>()

    /** Called at start-up by the app flavor. zh-CN: 由 app 风味在启动时调用. */
    @JvmStatic
    fun register(action: String, host: Host) {
        hosts[action] = host
    }

    /** The host registered for [action], or null (always null in a packaged application). zh-CN: 为 [action] 登记的宿主, 没有时为 null (打包应用中总是 null). */
    @JvmStatic
    operator fun get(action: String): Host? = hosts[action]

    /**
     * Probes [packageName] with the host registered for [action].
     * zh-CN: 用为 [action] 登记的宿主探测 [packageName].
     *
     * @throws IllegalStateException when no host is registered for [action]. zh-CN: 没有为 [action] 登记宿主时.
     */
    suspend fun probe(action: String, context: Context, packageName: String): PluginInfo {
        val host = checkNotNull(hosts[action]) { "No plugin service host is registered for $action" }
        return host.probe(context, packageName)
    }

}
