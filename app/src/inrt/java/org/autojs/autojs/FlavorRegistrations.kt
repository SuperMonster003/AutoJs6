package org.autojs.autojs

import android.app.Application
import org.autojs.autojs.engine.HostNodeBridgePluginModules
import org.autojs.autojs.engine.NodeBridgePluginModules

/**
 * The inrt copy of the start-up registrations (docs/inrt-slim/ROADMAP.md S2): a packaged application keeps the defaults of
 * the registration points (for example [org.autojs.autojs.runtime.api.ActivityShortForms.PACKAGED_APP]). The one exception
 * is [NodeBridgePluginModules] (P6.24): the plugin modules it serves are still in the template until P6.25, so [install]
 * registers [HostNodeBridgePluginModules] as the app flavor does, and P6.25 removes that line together with the modules.
 * The signatures match the app flavor copy.
 * zh-CN: 启动注册的 inrt 副本 (docs/inrt-slim/ROADMAP.md S2): 打包应用沿用各注册点的默认值 (例如
 * [org.autojs.autojs.runtime.api.ActivityShortForms.PACKAGED_APP]). 唯一的例外是 [NodeBridgePluginModules] (P6.24): 它所服务的插件模块在
 * P6.25 之前仍在模板里, 因此 [install] 与 app 风味一样登记 [HostNodeBridgePluginModules], P6.25 连同模块一起删除这一行.
 * 签名与 app 风味副本一致.
 */
object FlavorRegistrations {

    @JvmStatic
    fun install(@Suppress("UNUSED_PARAMETER") application: Application) {
        // Until P6.25 moves the plugin modules to the app flavor (P6.24, D56). zh-CN: 直到 P6.25 把插件模块搬到 app 风味 (P6.24, D56).
        NodeBridgePluginModules.register(HostNodeBridgePluginModules)
    }

    /** A packaged application has no host page to set up. zh-CN: 打包应用没有需要准备的宿主页面. */
    @JvmStatic
    fun initializeMainProcess(@Suppress("UNUSED_PARAMETER") application: Application) = Unit

    /** A packaged application has none of the host's start-up maintenance. zh-CN: 打包应用没有宿主的启动维护. */
    @JvmStatic
    fun scheduleMaintenance(@Suppress("UNUSED_PARAMETER") application: Application) = Unit

}
