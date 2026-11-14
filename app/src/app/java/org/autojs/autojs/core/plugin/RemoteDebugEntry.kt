package org.autojs.autojs.core.plugin

import android.content.Context
import android.os.Bundle
import org.autojs.autojs.core.plugin.debug.DebugAdapterBundles
import org.autojs.autojs.core.plugin.debug.DebugAdapterEvent
import org.autojs.autojs.core.plugin.debug.DebugAdapterPluginHost
import org.autojs.autojs.core.plugin.debug.DebugAdapterSessionController
import org.autojs.autojs.core.plugin.debug.DebugAdapterStatus

/**
 * The flavor-neutral entry of remote debugging (3-Probe Debugger D14 / Q78): the app flavor drives the 3-Probe Debugger
 * listener through [DebugAdapterSessionController]; the inrt flavor carries a copy with the same signatures that answers
 * "not supported", so packaged apps contain no debug proxy classes. Callers in the main source set use only Bundles.
 * zh-CN: 远程调试的风味无关入口 (3-Probe Debugger D14 / Q78): app 风味经 [DebugAdapterSessionController] 驱动 3-Probe Debugger 监听;
 * inrt 风味带一份签名相同的副本, 答 "不支持", 因此打包应用不含调试代理类. main 源集的调用方只使用 Bundle.
 */
object RemoteDebugEntry {

    const val UNSUPPORTED_MESSAGE = "remote debugging is not available in packaged apps"

    /** True in the app flavor. zh-CN: app 风味中为 true. */
    val isSupported: Boolean get() = true

    interface Listener {
        /** A status Bundle (`DebugAdapterContract.KEY_STATUS_*`). zh-CN: 状态 Bundle. */
        fun onStatus(status: Bundle)

        /** An event Bundle (`DebugAdapterContract.KEY_EVENT_*`). zh-CN: 事件 Bundle. */
        fun onEvent(event: Bundle)

        /** A dev connection tunnel frame (P2.4). zh-CN: 开发连接隧道帧 (P2.4). */
        fun onTunnelFrame(frame: Bundle) = Unit
    }

    interface Controller {
        val isOpen: Boolean

        fun status(): Bundle

        /** Opens the listener with a config Bundle (`KEY_SERVER_CONFIG_*`). zh-CN: 以配置 Bundle 打开监听. */
        suspend fun open(config: Bundle): Bundle

        suspend fun updateConfig(config: Bundle)

        suspend fun sendTunnelFrame(frame: Bundle)

        suspend fun stop(reasonCode: String? = null, message: String? = null)

        suspend fun close(reasonCode: String? = null, message: String? = null)

        /** Closes because the host is going away. zh-CN: 因宿主即将离开而关闭. */
        suspend fun shutdown()

        /**
         * Serves the "debug run" entry as its debugging service (debug-core-interfaces 9.8) until the handle is closed.
         * zh-CN: 作为 "调试运行" 入口的调试服务 (debug-core-interfaces 9.8), 直到关闭返回的句柄.
         */
        fun installAsDebugServerHost(): AutoCloseable

        /**
         * Holds the listener for a start reason (`DebugAdapterContract.START_REASON_*`) until the handle is closed: it is
         * opened when closed, and the last release closes a listener that only holders opened (3-Probe P2.4).
         * zh-CN: 以启动原因持有监听, 直到关闭返回的句柄: 关闭时打开, 最后一次释放时关闭只为持有者打开的监听 (3-Probe P2.4).
         */
        fun acquire(startReason: String): AutoCloseable

        /**
         * The plugin's `getCapabilities()` (`DebugAdapterCapabilityKeys`); binds the plugin and throws when it refuses.
         * zh-CN: 插件的 `getCapabilities()`; 会绑定插件, 插件拒绝时抛出.
         */
        suspend fun capabilities(): Bundle
    }

    /** A new controller, or null where remote debugging is not supported. zh-CN: 新的控制器, 不支持远程调试时为 null. */
    fun newController(context: Context, listener: Listener): Controller? = ControllerImpl(context, listener)

    private class ControllerImpl(context: Context, listener: Listener) : Controller {

        private val appContext = context.applicationContext

        private val controller = DebugAdapterSessionController(context, object : DebugAdapterSessionController.Listener {
            override fun onStatus(status: DebugAdapterStatus) = listener.onStatus(DebugAdapterBundles.statusToBundle(status))
            override fun onEvent(event: DebugAdapterEvent) = listener.onEvent(DebugAdapterBundles.adapterEventToBundle(event))
            override fun onTunnelFrame(frame: Bundle) = listener.onTunnelFrame(frame)
        })

        override val isOpen: Boolean get() = controller.isOpen

        override fun status(): Bundle = DebugAdapterBundles.statusToBundle(controller.status.value)

        override suspend fun open(config: Bundle): Bundle = DebugAdapterBundles.statusToBundle(controller.open(DebugAdapterBundles.configFromBundle(config)))

        override suspend fun updateConfig(config: Bundle) = controller.updateConfig(DebugAdapterBundles.configFromBundle(config))

        override suspend fun sendTunnelFrame(frame: Bundle) = controller.sendTunnelFrame(frame)

        override suspend fun stop(reasonCode: String?, message: String?) = if (reasonCode == null) controller.stop(message = message) else controller.stop(reasonCode, message)

        override suspend fun close(reasonCode: String?, message: String?) = if (reasonCode == null) controller.close(message = message) else controller.close(reasonCode, message)

        override suspend fun shutdown() = controller.shutdown()

        override fun installAsDebugServerHost(): AutoCloseable = controller.installAsDebugServerHost()

        override fun acquire(startReason: String): AutoCloseable = controller.acquire(startReason)

        override suspend fun capabilities(): Bundle = DebugAdapterPluginHost.getCapabilities(appContext)
    }

}
