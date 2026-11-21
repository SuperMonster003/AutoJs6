package org.autojs.autojs.engine

import android.content.Context
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import android.os.TransactionTooLargeException
import android.util.Log
import org.autojs.autojs.runtime.memory.BridgeExecutionObserver
import org.autojs.autojs.runtime.resource.RuntimeResourceScope
import org.autojs.plugin.nodejs.api.INodeJsHostCapabilityBroker
import org.autojs.plugin.nodejs.api.INodeJsHostCapabilityCallback
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Host capabilities of one Node.js plugin execution.
 *
 * The plugin process receives [binder], not this object: Binder keeps an exported stub reachable
 * through a JNI global reference until the plugin process collects its proxy, which may be long
 * after the execution ended. The stub only reaches this broker until [destroy], so the provider,
 * the execution console and the script runtime behind it are not pinned by the plugin
 * (docs/memory-phase2/ROADMAP.md C30).
 * zh-CN: 插件进程拿到的是 [binder] 而不是本对象: 导出的存根经 JNI 全局引用保持可达, 直到插件进程回收其代理,
 * 可能远晚于执行结束. 存根只在 [destroy] 之前指向本 broker, 因此 provider, 执行控制台及其背后的脚本运行时
 * 不会被插件钉住 (docs/memory-phase2/ROADMAP.md C30).
 */
internal class NodeJsHostCapabilityBroker(
    context: Context,
    request: NodePluginScriptRequest,
    launchSurface: String,
    console: org.autojs.autojs.core.console.ConsoleImpl? = null,
    agentExecutionState: org.autojs.autojs.execution.AgentScriptExecutionState? = null,
    resources: RuntimeResourceScope? = null,
) {

    val id: String = request.executionId
        ?.takeIf { it.isNotBlank() }
        ?: "node-plugin-host-${System.nanoTime()}"

    private val appContext = context.applicationContext
    private val destroyed = AtomicBoolean(false)
    private val bridgeLimits = NodeBridgeLimits.fromRuntimeModuleOrWorkingDirectory(
        request.runtimeModuleSources[NodeBridgeLimits.RUNTIME_MODULE_NAME],
        request.workingDirectory,
    )
    private val engineInfo = NodeBridgeEngineInfo
        .fromContext(
            context = appContext,
            id = id,
            sourceName = request.sourceName,
            cwd = request.workingDirectory.orEmpty(),
            executionMode = request.executionMode,
            launchSurface = launchSurface,
            spawnDepth = request.spawnDepth,
            pid = Process.myPid(),
        )
        .copy(backend = "plugin")
    private val provider = AndroidNodeBridgeCapabilityProvider(
        context = appContext,
        engineInfo = engineInfo,
        javaInteropEnabled = request.javaInteropEnabled != false,
        bridgeLimits = bridgeLimits,
        executionConsole = console,
        agentExecutionState = agentExecutionState,
        resources = resources,
    )
    private val exported = ExportedBroker(id, this)

    /** The stub handed to the plugin process. */
    val binder: IBinder
        get() = exported

    init {
        // Weak tracking by the bridge leak gate only (docs/memory-phase2/ROADMAP.md T1 (a)); no listener in production.
        // zh-CN: 仅供桥接泄漏门禁弱引用跟踪 (docs/memory-phase2/ROADMAP.md T1 (a)); 生产环境没有监听者.
        BridgeExecutionObserver.created("node", "broker", request.executionId, this)
        BridgeExecutionObserver.created("node", "provider", request.executionId, provider)
        // Checked weakly after the script ends (docs/memory-phase2/ROADMAP.md T6); the runtime owns the end of the execution.
        // zh-CN: 脚本结束后弱引用复查 (docs/memory-phase2/ROADMAP.md T6); 执行的收尾由运行时持有.
        resources?.track(this, "node.broker")
        resources?.track(provider, "node.provider")
    }

    fun getBrokerInfo(): Bundle {
        return Bundle().apply {
            putInt(
                NodeJsRuntimeContract.KEY_HOST_CAPABILITY_BROKER_VERSION,
                NodeJsRuntimeContract.HOST_CAPABILITY_BROKER_CONTRACT_VERSION,
            )
            putString(NodeJsRuntimeContract.KEY_HOST_CAPABILITY_BROKER_ID, id)
            putString(NodeJsRuntimeContract.KEY_BRIDGE_ENGINE_INFO, engineInfo.toJson())
            putStringArray(
                NodeJsRuntimeContract.KEY_HOST_CAPABILITY_MODULES,
                NodeBridgeModules.supportedMethodsByModule.keys.toTypedArray(),
            )
            // M20.2 batch 14: fetch bodies and WebSocket messages may arrive as descriptors.
            putString(
                NodeJsRuntimeContract.KEY_BRIDGE_REQUEST_BINARY_TRANSPORT,
                NodeJsRuntimeContract.BRIDGE_REQUEST_BINARY_TRANSPORT_PFD,
            )
            // 3-Paper PDF Q320 (c): arguments above an operation's inline ceiling may arrive through the same descriptors.
            // zh-CN: 3-Paper PDF Q320 (c): 超过操作内联上限的参数可以经同一种描述符送达.
            putString(NodeJsRuntimeContract.KEY_BRIDGE_ARGS_UPLOAD_JSON, NodeCapabilityBrokerPolicy.argsUploadOfferJson())
            // M20.2 batch 15: the plugin runtime shows this allowlist as java.policy instead of its own copy.
            putString(NodeJsRuntimeContract.KEY_JAVA_INTEROP_POLICY_JSON, ControlledJavaInteropPolicy.policyJson().toString())
            putStringArray(NodeJsRuntimeContract.KEY_NATIVE_PAYLOAD, nativePayload(nativeDiagnostics()))
        }
    }

    fun dispatch(request: Bundle?, callback: INodeJsHostCapabilityCallback?) {
        if (callback == null) {
            return
        }
        if (destroyed.get()) {
            rejectDestroyed(request, callback)
            return
        }
        val requestJson = request
            ?.getString(NodeJsRuntimeContract.KEY_BRIDGE_REQUEST_JSON)
            .orEmpty()
        val upload = requestUpload(request)
        val bridgeRequest = runCatching {
            val parsed = NodeBridgeRequest.fromJson(requestJson)
            if (parsed.argsUploadRequested) withUploadedArgs(parsed, upload) else parsed.copy(upload = upload)
        }.getOrElse { error ->
            upload?.close()
            val module = NodeBridgeRequest.recoverModule(requestJson)
            val method = NodeBridgeRequest.recoverMethod(requestJson)
            sendResponse(
                callback,
                NodeBridgeResponse.failure(
                    requestId(requestJson),
                    if (error is NodeBridgeArgsUpload.LimitExceeded) {
                        NodeBridgeError.resourceLimit(error.message.orEmpty(), module = module, method = method)
                    } else {
                        NodeBridgeError.invalidRequest(
                            error.message ?: "AutoJs6 host capability broker request is malformed.",
                            module = module,
                            method = method,
                        )
                    },
                ),
            )
            return
        }
        runCatching {
            provider.dispatch(bridgeRequest) { response ->
                // The descriptor served this call; events keep flowing without it.
                if (!response.event) upload?.close()
                sendResponse(callback, response, bridgeRequest.module, bridgeRequest.method)
            }
        }.onFailure { error ->
            upload?.close()
            sendResponse(
                callback,
                NodeBridgeResponse.failure(
                    bridgeRequest.id,
                    NodeBridgeError.providerFailed(
                        message = error.message ?: error.javaClass.name,
                        module = bridgeRequest.module,
                        method = bridgeRequest.method,
                        stack = error.stackTraceToString(),
                    ),
                ),
            )
        }
    }

    fun getNativeDiagnostics(): Bundle {
        return Bundle().apply {
            putStringArray(NodeJsRuntimeContract.KEY_NATIVE_PAYLOAD, nativePayload(nativeDiagnostics()))
        }
    }

    fun destroy(reason: Bundle?) {
        if (destroyed.compareAndSet(false, true)) {
            exported.clear()
            try {
                provider.destroy(
                    NodeBridgeError.processDead(
                        reason
                            ?.getString(NodeJsRuntimeContract.KEY_ERROR_MESSAGE)
                            ?.takeIf { it.isNotBlank() }
                            ?: "AutoJs6 host capability broker destroyed.",
                    ),
                )
            } finally {
                // The session objects of the execution, for the memory diagnostics (docs/memory-phase2/ROADMAP.md P4.4).
                // zh-CN: 本次执行的会话对象, 供内存诊断使用 (docs/memory-phase2/ROADMAP.md P4.4).
                BridgeExecutionObserver.ended("node", id, listOf(this, provider))
            }
        }
    }

    private fun nativeDiagnostics(): Map<String, String> {
        return provider.nativeDiagnostics()
    }

    private fun nativePayload(values: Map<String, String>): Array<String> {
        return values.map { (key, value) -> "$key=$value" }.toTypedArray()
    }

    /**
     * The exported side of a broker. Once the broker is destroyed it answers on its own, holding nothing
     * but the broker id.
     * zh-CN: broker 的导出端. broker 销毁后由它自行应答, 只保留 broker id.
     */
    private class ExportedBroker(
        private val brokerId: String,
        broker: NodeJsHostCapabilityBroker,
    ) : INodeJsHostCapabilityBroker.Stub() {

        private val target = AtomicReference<NodeJsHostCapabilityBroker?>(broker)

        fun clear() {
            target.set(null)
        }

        override fun getBrokerInfo(): Bundle {
            return target.get()?.getBrokerInfo() ?: Bundle().apply {
                putInt(
                    NodeJsRuntimeContract.KEY_HOST_CAPABILITY_BROKER_VERSION,
                    NodeJsRuntimeContract.HOST_CAPABILITY_BROKER_CONTRACT_VERSION,
                )
                putString(NodeJsRuntimeContract.KEY_HOST_CAPABILITY_BROKER_ID, brokerId)
            }
        }

        override fun dispatch(request: Bundle?, callback: INodeJsHostCapabilityCallback?) {
            val broker = target.get()
            when {
                broker != null -> broker.dispatch(request, callback)
                callback != null -> rejectDestroyed(request, callback)
                else -> requestUpload(request)?.close()
            }
        }

        override fun getNativeDiagnostics(): Bundle {
            return target.get()?.getNativeDiagnostics() ?: Bundle()
        }

        override fun destroy(reason: Bundle?) {
            target.get()?.destroy(reason)
        }
    }

    private companion object {
        private const val TAG = "NodeJsHostCapabilityBroker"

        private fun rejectDestroyed(request: Bundle?, callback: INodeJsHostCapabilityCallback) {
            requestUpload(request)?.close()
            sendResponse(
                callback,
                NodeBridgeResponse.failure(
                    requestId(request),
                    NodeBridgeError.processDead("AutoJs6 host capability broker is already destroyed."),
                ),
            )
        }

        /**
         * 3-Paper PDF Q320 (c): the arguments of [parsed] from the upload descriptor, read before any check so that the call
         * goes on as the inline one ([NodeBridgeArgsUpload]); the descriptor is closed here whatever happens.
         * zh-CN: 3-Paper PDF Q320 (c): 从上传描述符读出 [parsed] 的参数, 在任何检查之前读取, 使调用与内联时一样继续 ([NodeBridgeArgsUpload]);
         * 描述符无论成败都在这里关闭.
         */
        private fun withUploadedArgs(parsed: NodeBridgeRequest, upload: NodeBridgeRequestUpload?): NodeBridgeRequest {
            try {
                return NodeBridgeArgsUpload.materialize(parsed, upload?.byteCount ?: -1L, upload?.let { { it.openStream() } })
            } finally {
                upload?.close()
            }
        }

        /** M20.2 batch 14: a request body or message delivered as a descriptor (closed once answered). */
        private fun requestUpload(request: Bundle?): NodeBridgeRequestUpload? {
            @Suppress("DEPRECATION")
            val descriptor = request?.getParcelable<ParcelFileDescriptor>(NodeJsRuntimeContract.KEY_BRIDGE_REQUEST_BINARY_PFD)
                ?: return null
            return NodeBridgeRequestUpload(
                descriptor,
                request.getLong(NodeJsRuntimeContract.KEY_BRIDGE_REQUEST_BINARY_BYTE_COUNT, -1L),
            )
        }

        private fun sendResponse(
            callback: INodeJsHostCapabilityCallback,
            response: NodeBridgeResponse,
            module: String? = null,
            method: String? = null,
        ) {
            val responseJson = response.toJson()
            val responseBundle = Bundle().apply {
                putString(NodeJsRuntimeContract.KEY_BRIDGE_RESPONSE_JSON, responseJson)
                if (response.event) putBoolean("event", true)
                putBoolean(NodeJsRuntimeContract.KEY_BRIDGE_RESPONSE_OK, response.ok)
                response.binary?.let { descriptor ->
                    putParcelable(NodeJsRuntimeContract.KEY_BRIDGE_BINARY_PFD, descriptor)
                    putLong(NodeJsRuntimeContract.KEY_BRIDGE_BINARY_BYTE_COUNT, response.binaryByteCount)
                }
                response.error?.message?.let { message ->
                    putString(NodeJsRuntimeContract.KEY_BRIDGE_ERROR_MESSAGE, message)
                }
            }
            try {
                callback.onResponse(responseBundle)
            } catch (error: TransactionTooLargeException) {
                // Binder refused the reply, so the plugin never saw it. Answer with a small
                // provider failure instead of leaving the script to its bridge timeout.
                reportOversizedResponse(callback, response, responseJson.length, module, method, error)
            } catch (_: RemoteException) {
                // Plugin process may have died; the script result path will surface the runtime failure.
            } finally {
                response.binary?.close()
            }
        }

        private fun reportOversizedResponse(
            callback: INodeJsHostCapabilityCallback,
            response: NodeBridgeResponse,
            jsonLength: Int,
            module: String?,
            method: String?,
            error: TransactionTooLargeException,
        ) {
            val target = listOfNotNull(module, method).joinToString(".").ifBlank { "bridge call" }
            if (response.event) {
                Log.w(
                    TAG,
                    "AutoJs6 host event for $target ($jsonLength JSON chars) exceeded the Binder transaction size and was dropped: ${error.message}",
                )
                return
            }
            val failure = NodeBridgeResponse.failure(
                response.id,
                NodeBridgeError.providerFailed(
                    message = "AutoJs6 host response for $target ($jsonLength JSON chars) exceeded the Binder transaction size; " +
                        "use the descriptor-based binary transport or request a smaller payload.",
                    module = module,
                    method = method,
                    code = NodeRuntimeErrorCodes.BRIDGE_PROVIDER_FAILED,
                ),
            )
            val failureBundle = Bundle().apply {
                putString(NodeJsRuntimeContract.KEY_BRIDGE_RESPONSE_JSON, failure.toJson())
                putBoolean(NodeJsRuntimeContract.KEY_BRIDGE_RESPONSE_OK, false)
                failure.error?.message?.let { putString(NodeJsRuntimeContract.KEY_BRIDGE_ERROR_MESSAGE, it) }
            }
            try {
                callback.onResponse(failureBundle)
            } catch (_: RemoteException) {
                // Plugin process may have died; nothing else to report.
            }
        }

        private fun requestId(request: Bundle?): String {
            return requestId(request?.getString(NodeJsRuntimeContract.KEY_BRIDGE_REQUEST_JSON).orEmpty())
        }

        private fun requestId(requestJson: String): String {
            return NodeBridgeRequest.recoverId(requestJson) ?: "invalid"
        }
    }
}
