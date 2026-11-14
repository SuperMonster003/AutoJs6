package org.autojs.autojs.core.plugin.debug

import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.os.RemoteException
import android.util.Log
import org.autojs.plugin.debug.adapter.api.IDebugHostBroker
import org.autojs.plugin.debug.adapter.api.IDebugHostCallback
import org.autojs.plugin.debug.adapter.api.IDebugHostEventSink
import java.util.concurrent.Executor
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * The Binder face of a [DebugHostBroker] handed to the plugin in `openServer` (3-Probe P2.2, T87 - T90). Only the bound
 * plugin's UID may call it (protocol "Security"); calls from the host process itself are local and allowed.
 * zh-CN: 在 `openServer` 中交给插件的 [DebugHostBroker] 的 Binder 外观 (3-Probe P2.2, T87 - T90). 只有已绑定插件的 UID 可以调用
 * (协议 "Security"); 宿主进程自身的调用是本地调用, 允许.
 */
class DebugHostBrokerStub(
    val broker: DebugHostBroker,
    private val gate: DebugBrokerCallerGate,
    private val pipeWriter: Executor = DebugBrokerExecutors.newExecutor(),
) : IDebugHostBroker.Stub() {

    override fun getBrokerInfo(): Bundle {
        checkCaller()
        return DebugAdapterBundles.infoToBundle(broker.info())
    }

    override fun dispatch(request: Bundle?, callback: IDebugHostCallback?) {
        checkCaller()
        val incoming = DebugAdapterBundles.requestFromBundle(request)
        if (callback == null) {
            incoming.release()
            return
        }
        broker.dispatch(incoming.request) { response ->
            incoming.release()
            val bundle = try {
                DebugAdapterBundles.responseToBundle(response, pipeWriter)
            } catch (error: Throwable) {
                // A pipe that cannot be created answers internal instead of no answer at all.
                // zh-CN: 无法创建管道时答 internal, 而不是不应答.
                DebugAdapterBundles.responseToBundle(
                    DebugBrokerResponse.failure(response.requestId, C.ERROR_INTERNAL, error.message ?: error.javaClass.simpleName),
                    pipeWriter,
                )
            }
            try {
                callback.onResponse(bundle)
            } catch (error: RemoteException) {
                Log.w(TAG, "response ${response.requestId} not delivered: ${error.message}")
            } finally {
                DebugAdapterBundles.releaseResponse(bundle)
            }
        }
    }

    override fun subscribe(sink: IDebugHostEventSink?) {
        checkCaller()
        if (sink == null) {
            broker.subscribe(null)
            return
        }
        broker.subscribe { event ->
            try {
                sink.onEvent(DebugAdapterBundles.eventToBundle(event))
            } catch (error: RemoteException) {
                Log.w(TAG, "event ${event.sequence} not delivered: ${error.message}")
            }
        }
    }

    override fun destroy(reason: Bundle?) {
        checkCaller()
        val problem = DebugAdapterBundles.reasonFromBundle(reason)
        broker.destroy(problem?.let { listOfNotNull(it.code, it.message).joinToString(": ") })
    }

    private fun checkCaller() {
        val uid = Binder.getCallingUid()
        if (uid != Process.myUid()) gate.check(uid)
    }

    private companion object {
        const val TAG = "DebugHostBroker"
    }

}
