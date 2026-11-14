package org.autojs.autojs.core.plugin

import android.content.Context
import android.os.Bundle

/**
 * The inrt copy of the remote debugging entry (3-Probe Debugger D14 / Q78): packaged apps carry no debug proxy, so
 * [isSupported] is false and [newController] answers null. The signatures match the app flavor copy.
 * zh-CN: 远程调试入口的 inrt 副本 (3-Probe Debugger D14 / Q78): 打包应用不带调试代理, 因此 [isSupported] 为 false,
 * [newController] 答 null. 签名与 app 风味副本一致.
 */
object RemoteDebugEntry {

    const val UNSUPPORTED_MESSAGE = "remote debugging is not available in packaged apps"

    val isSupported: Boolean get() = false

    interface Listener {
        fun onStatus(status: Bundle)

        fun onEvent(event: Bundle)

        fun onTunnelFrame(frame: Bundle) = Unit
    }

    interface Controller {
        val isOpen: Boolean

        fun status(): Bundle

        suspend fun open(config: Bundle): Bundle

        suspend fun updateConfig(config: Bundle)

        suspend fun sendTunnelFrame(frame: Bundle)

        suspend fun stop(reasonCode: String? = null, message: String? = null)

        suspend fun close(reasonCode: String? = null, message: String? = null)

        suspend fun shutdown()

        fun installAsDebugServerHost(): AutoCloseable

        fun acquire(startReason: String): AutoCloseable

        suspend fun capabilities(): Bundle
    }

    @Suppress("UNUSED_PARAMETER")
    fun newController(context: Context, listener: Listener): Controller? = null

}
