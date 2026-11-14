package org.autojs.autojs.pluginclient

import android.content.Context
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import com.google.gson.JsonObject
import org.autojs.autojs.app.tool.DebugAdapterInspector
import org.autojs.autojs.app.tool.DebugAdapterOwner
import org.autojs.autojs.app.tool.DebugAdapterUiPolicy
import org.autojs.autojs.app.tool.DebugAdapterUiState
import org.autojs.autojs.core.plugin.RemoteDebugEntry
import org.autojs.autojs.core.pref.keys.ConnectionKeys
import java.util.IdentityHashMap
import java.util.concurrent.Executors
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * 3-Probe Debugger on the development connection (ROADMAP P2.4): the `dap` feature, the `dap` tunnel frames, the
 * `debug.info` / `debug.start` requests and the automatic start when a connection completes its handshake (T19). Packaged
 * apps announce no `dap` feature and answer every frame with `not_supported`.
 * zh-CN: 开发连接上的 3-Probe Debugger (ROADMAP P2.4): `dap` 特性, `dap` 隧道帧, `debug.info` / `debug.start` 请求, 以及连接完成握手时的
 * 自动开启 (T19). 打包应用不声明 `dap` 特性, 对每个帧回 `not_supported`.
 */
object DevDebugConnections {

    private const val TAG = "DevDebugConnections"

    /** The feature in the hello of protocol v2. zh-CN: 协议 v2 hello 中的特性. */
    const val FEATURE_DAP = "dap"

    /** How long `debug.start` waits for the listener. zh-CN: `debug.start` 等待监听就绪的时长. */
    const val START_TIMEOUT_MILLIS = 15_000L

    // The holds of the automatic start per connection; null while the start is being decided. Guarded by itself.
    // zh-CN: 每条连接的自动开启持有; 正在判断时为 null. 以自身为锁.
    private val holds = IdentityHashMap<JsonSocket, AutoCloseable?>()

    private val starter = Executors.newSingleThreadExecutor { Thread(it, "DevDebugAutoStart").apply { isDaemon = true } }

    @JvmStatic
    val isSupported: Boolean get() = RemoteDebugEntry.isSupported

    private fun owner(context: Context) = DebugAdapterOwner.get(context)

    /** A `dap` frame from [socket] (the main thread). zh-CN: 来自 [socket] 的 `dap` 帧 (主线程). */
    @JvmStatic
    @MainThread
    fun onDapFrame(context: Context, socket: JsonSocket, message: JsonObject) {
        val data = message.get("data")?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()
        val frame = DevDapFrame(
            kind = data.optString("kind") ?: "",
            payload = data.optString("payload"),
            clientName = data.optString("clientName"),
        )
        when {
            !isSupported -> socket.writeDapFrame(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_NOT_SUPPORTED, RemoteDebugEntry.UNSUPPORTED_MESSAGE))
            socket.peerHelloAt <= 0L -> socket.writeDapFrame(DevDebugTunnels.closeFrame(DevDebugTunnels.ERROR_HANDSHAKE_REQUIRED, "a debug tunnel needs a completed handshake"))
            else -> owner(context).tunnels.onPeerFrame(socket, frame)
        }
    }

    /**
     * [socket] completed its handshake: start the debug service for it when the setting allows, the plugin is available
     * and the user has not stopped the service (T19, T97); nothing is shown when the plugin is missing.
     * zh-CN: [socket] 已完成握手: 设置允许, 插件可用且用户未停止服务时为它开启调试服务 (T19, T97); 插件缺失时不提示.
     */
    @JvmStatic
    @MainThread
    fun onHandshake(context: Context, socket: JsonSocket) {
        if (!isSupported || !ConnectionKeys.DEBUG_ADAPTER_AUTO_START.get()) return
        synchronized(holds) {
            if (holds.containsKey(socket)) return
            holds[socket] = null
        }
        val owner = owner(context)
        starter.execute {
            val hold = runCatching { owner.acquireForDevConnection() }
                .onFailure { Log.w(TAG, "automatic start failed: ${it.message}") }
                .getOrNull()
            val kept = synchronized(holds) {
                if (holds.containsKey(socket) && hold != null) true.also { holds[socket] = hold } else false.also { holds.remove(socket) }
            }
            if (!kept) hold?.close()
            Log.i(TAG, "automatic start for a development connection: ${if (kept) "held" else "skipped"}")
        }
    }

    /** [socket] went away: release its hold and close its tunnel. zh-CN: [socket] 已离开: 释放其持有并关闭其隧道. */
    @JvmStatic
    fun onConnectionClosed(context: Context, socket: JsonSocket) {
        if (!isSupported) return
        val hold = synchronized(holds) { holds.remove(socket) }
        runCatching { hold?.close() }.onFailure { Log.w(TAG, "releasing the hold failed: ${it.message}") }
        owner(context).tunnels.onPeerClosed(socket)
    }

    /** The result of `debug.info`. zh-CN: `debug.info` 的结果. */
    @WorkerThread
    fun info(context: Context, socket: JsonSocket?): JsonObject = JsonObject().apply {
        addProperty("supported", isSupported)
        addProperty("autoStart", ConnectionKeys.DEBUG_ADAPTER_AUTO_START.get())
        if (!isSupported) {
            addProperty("available", false)
            addProperty("reason", DevDebugTunnels.ERROR_NOT_SUPPORTED)
            addProperty("state", C.STATE_STOPPED)
            addProperty("tunnel", false)
            return@apply
        }
        val owner = owner(context)
        val inspection = runCatching { DebugAdapterInspector.inspect(context) }.getOrNull()
        val inspected = inspection?.state ?: DebugAdapterUiState.FAILED
        addProperty("available", inspected == DebugAdapterUiState.AVAILABLE)
        DebugAdapterUiPolicy.reasonOf(inspected)?.let { addProperty("reason", it) }
        inspection?.versionName?.let { addProperty("pluginVersion", it) }
        inspection?.versionCode?.takeIf { it > 0L }?.let { addProperty("pluginVersionCode", it) }
        val status = owner.status()
        val state = status?.getString(C.KEY_STATUS_STATE) ?: C.STATE_STOPPED
        addProperty("state", state)
        if (state == C.STATE_RUNNING) {
            status?.getInt(C.KEY_STATUS_DAP_PORT, 0)?.takeIf { it > 0 }?.let { addProperty("dapPort", it) }
            status?.getInt(C.KEY_STATUS_RELAY_PORT, 0)?.takeIf { it > 0 }?.let { addProperty("relayPort", it) }
        }
        status?.getString(C.KEY_STATUS_LAST_ERROR_CODE)?.let { addProperty("lastErrorCode", it) }
        status?.getString(C.KEY_STATUS_LAST_ERROR)?.let { addProperty("lastError", it) }
        addProperty("tunnel", socket != null && owner.tunnels.hasTunnel(socket))
    }

    /**
     * `debug.start`: starts the debug service as the user's own start (T106) and answers with `debug.info` once it runs.
     * Throws with a `code: message` text when the plugin is not available or the listener does not start.
     * zh-CN: `debug.start`: 按用户本人的开启启动调试服务 (T106), 运行后以 `debug.info` 作答. 插件不可用或监听未能启动时抛出 `代码: 消息` 文本.
     */
    @WorkerThread
    fun start(context: Context, socket: JsonSocket?): JsonObject {
        if (!isSupported) throw IllegalStateException("${DevDebugTunnels.ERROR_NOT_SUPPORTED}: ${RemoteDebugEntry.UNSUPPORTED_MESSAGE}")
        val inspected = runCatching { DebugAdapterInspector.inspect(context).state }.getOrDefault(DebugAdapterUiState.FAILED)
        if (inspected != DebugAdapterUiState.AVAILABLE) {
            val reason = DebugAdapterUiPolicy.reasonOf(inspected) ?: "unavailable"
            throw IllegalStateException("$reason: ${unavailableMessage(inspected)}")
        }
        val reached = owner(context).startForRequest(START_TIMEOUT_MILLIS)
        return when (reached.state) {
            DebugAdapterUiState.RUNNING, DebugAdapterUiState.HOST_UNAVAILABLE -> info(context, socket)
            DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING ->
                throw IllegalStateException("timeout: the debug service did not start within ${START_TIMEOUT_MILLIS / 1000} s")
            else -> throw IllegalStateException("${reached.lastErrorCode ?: C.ERROR_INTERNAL}: ${reached.lastError ?: "the debug service did not start"}")
        }
    }

    private fun unavailableMessage(state: DebugAdapterUiState) = when (state) {
        DebugAdapterUiState.NOT_INSTALLED -> "3-Probe Debugger is not installed"
        DebugAdapterUiState.APPLICATION_DISABLED -> "3-Probe Debugger is disabled in the system settings"
        DebugAdapterUiState.ACTIVATION_REQUIRED -> "3-Probe Debugger has to be opened once before AutoJs6 can start it"
        DebugAdapterUiState.PLUGIN_DISABLED -> "3-Probe Debugger is disabled in Plugin Center of AutoJs6"
        DebugAdapterUiState.AUTHORIZATION_REQUIRED -> "3-Probe Debugger needs authorization in Plugin Center of AutoJs6"
        DebugAdapterUiState.INCOMPATIBLE -> "the installed 3-Probe Debugger does not work with this version of AutoJs6"
        else -> "3-Probe Debugger could not be checked"
    }

    private fun JsonObject.optString(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }
}
