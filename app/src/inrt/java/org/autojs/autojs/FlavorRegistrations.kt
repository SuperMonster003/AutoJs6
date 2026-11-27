package org.autojs.autojs

import android.app.Application
import org.autojs.autojs.engine.HostNodeBridgePluginModules
import org.autojs.autojs.engine.NodeBridgePluginModules
import org.autojs.autojs.runtime.ScriptRuntimeHostServices
import org.autojs.autojs.runtime.api.gallery.GalleryService
import org.autojs.autojs.runtime.api.installer.InstallerService
import org.autojs.autojs.runtime.api.terminal.TerminalService

/**
 * The inrt copy of the start-up registrations (docs/inrt-slim/ROADMAP.md S2): a packaged application keeps the defaults of
 * the registration points (for example [org.autojs.autojs.runtime.api.ActivityShortForms.PACKAGED_APP]). The exceptions are
 * [NodeBridgePluginModules] (P6.24) and the factories of [ScriptRuntimeHostServices] (D62): the plugin modules they serve
 * are still in the template until P6.25, so [install] registers them as the app flavor does, and P6.25 removes those lines
 * together with the modules. The signatures match the app flavor copy.
 * zh-CN: 启动注册的 inrt 副本 (docs/inrt-slim/ROADMAP.md S2): 打包应用沿用各注册点的默认值 (例如
 * [org.autojs.autojs.runtime.api.ActivityShortForms.PACKAGED_APP]). 例外是 [NodeBridgePluginModules] (P6.24) 与 [ScriptRuntimeHostServices]
 * 的工厂 (D62): 它们所服务的插件模块在 P6.25 之前仍在模板里, 因此 [install] 与 app 风味一样登记, P6.25 连同模块一起删除这些行.
 * 签名与 app 风味副本一致.
 */
object FlavorRegistrations {

    @JvmStatic
    fun install(@Suppress("UNUSED_PARAMETER") application: Application) {
        // Until P6.25 moves the plugin modules to the app flavor (P6.24, D56, D62). zh-CN: 直到 P6.25 把插件模块搬到 app 风味 (P6.24, D56, D62).
        NodeBridgePluginModules.register(HostNodeBridgePluginModules)
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.INSTALLER) { context, runtime -> InstallerService(context, runtime) }
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.GALLERY) { context, runtime -> GalleryService(context, runtime) }
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.TERMINAL) { context, runtime -> TerminalService(context, runtime) }
    }

    /** A packaged application has no host page to set up. zh-CN: 打包应用没有需要准备的宿主页面. */
    @JvmStatic
    fun initializeMainProcess(@Suppress("UNUSED_PARAMETER") application: Application) = Unit

    /** A packaged application has none of the host's start-up maintenance. zh-CN: 打包应用没有宿主的启动维护. */
    @JvmStatic
    fun scheduleMaintenance(@Suppress("UNUSED_PARAMETER") application: Application) = Unit

}
