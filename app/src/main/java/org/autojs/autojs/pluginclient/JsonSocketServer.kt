package org.autojs.autojs.pluginclient

import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import com.google.gson.JsonElement
import io.reactivex.subjects.BehaviorSubject
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs6.R
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket

class JsonSocketServer @JvmOverloads constructor(service: DevPluginService?, port: Int, openListener: Boolean = true) : JsonSocket(service) {

    private var mSocket: Socket? = null

    init {
        if (openListener) {
            try {
                setStateConnecting()
                if (!isServerSocketSetUp) {
                    serverSocket = ServerSocket(port)
                }
            } catch (e: IOException) {
                setStateDisconnected()
                throw e
            }
        }
    }

    override fun isSocketReady(): Boolean {
        val s = mSocket ?: return false
        return s.isConnected &&
                !s.isClosed &&
                !s.isInputShutdown &&
                !s.isOutputShutdown
    }

    private val isServerSocketSetUp
        get() = serverSocket != null && !serverSocket!!.isClosed

    override fun getSocket() = mSocket

    override fun setSocket(socket: Socket) = also { mSocket = socket }

    @Throws(IOException::class)
    override fun switchOff() {
        if (isServerSocketSetUp) {
            serverSocket?.close()
            serverSocket = null
        }
        close()
        setStateDisconnected()
        isServerSocketNormallyClosed = true
    }

    @Throws(IOException::class)
    override fun close() {
        releaseResources()
        if (isSocketReady) {
            mSocket?.close()
            mSocket = null
        }
    }

    override fun monitorMessage() = also { super.monitorMessage(mSocket, this) }

    @MainThread
    override fun onSocketData(element: JsonElement) {
        Log.d(TAG, "onSocketData...")
        try {
            if (!element.isJsonObject) {
                onSocketError(Exception("Not a JSON object"))
                return
            }
            val obj = element.asJsonObject
            val typeElement = obj["type"]
            if (typeElement == null || !typeElement.isJsonPrimitive) {
                return
            }
            val type = typeElement.asString
            Log.d(TAG, "json type: $type")
            when (type) {
                TYPE_HELLO -> {
                    onPeerHello(obj)
                    setStateConnected()
                    service.onServerClientHello(this)
                }
                TYPE_PING, TYPE_PONG, TYPE_REQUEST, TYPE_RESPONSE, TYPE_BYE, TYPE_DAP -> handleProtocolMessage(type, obj)
                TYPE_BYTES_COMMAND -> {
                    val md5 = obj["md5"].asString
                    val bytes = sBytes.remove(md5)
                    if (bytes != null) {
                        handleBytes(obj, bytes)
                    } else {
                        sRequiredBytesCommands[md5] = obj
                    }
                }
                else -> service.responseHandler.handle(this, obj)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @WorkerThread
    override fun onSocketData(bytes: Bytes) {
        Log.d(TAG, "onSocketData bytes")
        val command = sRequiredBytesCommands.remove(bytes.md5)
        if (command != null) {
            handleBytes(command, bytes)
        } else {
            sBytes[bytes.md5] = bytes
        }
    }

    /**
     * The extension announced its close (user disconnect, VSCode shutdown, replaced connection): release this
     * client socket quietly, the listening socket stays up. Whether VSCode reconnects later is its decision.
     * zh-CN: 插件宣告关闭 (用户断开, VSCode 退出, 连接被替换): 静默释放该客户端 socket, 监听 socket 保持. 之后是否重连由 VSCode 决定.
     */
    @MainThread
    override fun onPeerBye(reason: String) {
        super.onPeerBye(reason)
        try {
            close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        service.onServerClientDisconnected(this)
    }

    @MainThread
    public override fun onSocketError(e: Throwable) {
        Log.w(TAG, "onSocketError")
        e.printStackTrace()

        // Close client socket and keep listening socket alive.
        // zh-CN: 关闭客户端 socket, 保持监听 socket 存活.
        try {
            close()
        } catch (ex: Exception) {
            ex.printStackTrace()
        }

        // Notify service to update connection count.
        // zh-CN: 通知 service 更新连接计数.
        service.onServerClientDisconnected(this)
    }

    override fun setStateConnected() = also { setState(cxnState, DevPluginService.State.CONNECTED) }

    private fun setStateConnecting() = also { setState(cxnState, DevPluginService.State.CONNECTING) }

    private fun setStateDisconnected() = also { setState(cxnState, DevPluginService.State.DISCONNECTED) }

    companion object {

        private val TAG = JsonSocketServer::class.java.simpleName

        // Replay latest state to new subscribers (e.g. after language change / recreation).
        // zh-CN: 向新订阅者回放最新状态 (例如切换语言/重建后).
        val cxnState: BehaviorSubject<DevPluginService.State> =
            BehaviorSubject.createDefault(DevPluginService.State(DevPluginService.State.DISCONNECTED))

        var isServerSocketNormallyClosed
            get() = MiscStateKeys.SERVER_SOCKET_NORMALLY_CLOSED.get()
            set(state) {
                MiscStateKeys.SERVER_SOCKET_NORMALLY_CLOSED.set(state)
            }

        var serverSocket: ServerSocket? = null

    }

}
