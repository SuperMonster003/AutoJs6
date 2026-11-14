package org.autojs.autojs.core.plugin.debug

import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.IOException
import java.util.concurrent.Executor
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * Bundle forms of the debug adapter contract (protocol "Bundle Keys"): the control plane (config, status, reasons, events)
 * and the broker envelopes (requests, responses, debug events, broker info) with their pipes above the inline ceiling.
 * zh-CN: 调试适配器契约的 Bundle 形式 (协议 "Bundle Keys"): 控制面 (配置, 状态, 原因, 事件) 与 broker 信封 (请求, 应答, 调试事件,
 * broker 信息), 以及超过内联上限时使用的管道.
 */
object DebugAdapterBundles {

    // ---------------------------------------------------------------- control plane

    fun configToBundle(config: DebugAdapterConfig): Bundle = Bundle().apply {
        putInt(C.KEY_CONTRACT_VERSION, C.CONTRACT_VERSION)
        config.dapPort?.let { putInt(C.KEY_SERVER_CONFIG_DAP_PORT, it) }
        config.relayPort?.let { putInt(C.KEY_SERVER_CONFIG_RELAY_PORT, it) }
        config.bindScope?.let { putString(C.KEY_SERVER_CONFIG_BIND_SCOPE, it) }
        config.tokenMode?.let { putBoolean(C.KEY_SERVER_CONFIG_TOKEN_MODE, it) }
        config.hostLabel?.let { putString(C.KEY_SERVER_CONFIG_HOST_LABEL, it) }
        config.startReason?.let { putString(C.KEY_SERVER_CONFIG_START_REASON, it) }
    }

    fun configFromBundle(bundle: Bundle?): DebugAdapterConfig {
        bundle ?: return DebugAdapterConfig()
        return DebugAdapterConfig(
            dapPort = bundle.intOrNull(C.KEY_SERVER_CONFIG_DAP_PORT),
            relayPort = bundle.intOrNull(C.KEY_SERVER_CONFIG_RELAY_PORT),
            bindScope = bundle.getString(C.KEY_SERVER_CONFIG_BIND_SCOPE),
            tokenMode = if (bundle.containsKey(C.KEY_SERVER_CONFIG_TOKEN_MODE)) bundle.getBoolean(C.KEY_SERVER_CONFIG_TOKEN_MODE) else null,
            hostLabel = bundle.getString(C.KEY_SERVER_CONFIG_HOST_LABEL),
            startReason = bundle.getString(C.KEY_SERVER_CONFIG_START_REASON),
        )
    }

    fun statusFromBundle(bundle: Bundle?): DebugAdapterStatus {
        bundle ?: return DebugAdapterStatus.failed(C.ERROR_INTERNAL, "the debug adapter returned no status")
        val state = bundle.getString(C.KEY_STATUS_STATE)?.takeIf(C::isKnownState) ?: C.STATE_FAILED
        return DebugAdapterStatus(
            state = state,
            dapPort = bundle.intOrNull(C.KEY_STATUS_DAP_PORT),
            relayPort = bundle.intOrNull(C.KEY_STATUS_RELAY_PORT),
            bindScope = bundle.getString(C.KEY_STATUS_BIND_SCOPE),
            tokenMode = if (bundle.containsKey(C.KEY_STATUS_TOKEN_MODE)) bundle.getBoolean(C.KEY_STATUS_TOKEN_MODE) else null,
            endpoints = bundle.getStringArray(C.KEY_STATUS_ENDPOINTS)?.toList() ?: emptyList(),
            pairedClientCount = bundle.getInt(C.KEY_STATUS_PAIRED_CLIENT_COUNT, 0),
            activeSessionCount = bundle.getInt(C.KEY_STATUS_ACTIVE_SESSION_COUNT, 0),
            startedAt = if (bundle.containsKey(C.KEY_STATUS_STARTED_AT)) bundle.getLong(C.KEY_STATUS_STARTED_AT) else null,
            hostAvailable = bundle.getBoolean(C.KEY_STATUS_HOST_AVAILABLE, true),
            lastErrorCode = bundle.getString(C.KEY_STATUS_LAST_ERROR_CODE),
            lastError = bundle.getString(C.KEY_STATUS_LAST_ERROR)?.let(DebugAdapterStatus::clipError),
        )
    }

    fun statusToBundle(status: DebugAdapterStatus): Bundle = Bundle().apply {
        putInt(C.KEY_CONTRACT_VERSION, C.CONTRACT_VERSION)
        putString(C.KEY_STATUS_STATE, status.state)
        status.dapPort?.let { putInt(C.KEY_STATUS_DAP_PORT, it) }
        status.relayPort?.let { putInt(C.KEY_STATUS_RELAY_PORT, it) }
        status.bindScope?.let { putString(C.KEY_STATUS_BIND_SCOPE, it) }
        status.tokenMode?.let { putBoolean(C.KEY_STATUS_TOKEN_MODE, it) }
        putStringArray(C.KEY_STATUS_ENDPOINTS, status.endpoints.toTypedArray())
        putInt(C.KEY_STATUS_PAIRED_CLIENT_COUNT, status.pairedClientCount)
        putInt(C.KEY_STATUS_ACTIVE_SESSION_COUNT, status.activeSessionCount)
        status.startedAt?.let { putLong(C.KEY_STATUS_STARTED_AT, it) }
        putBoolean(C.KEY_STATUS_HOST_AVAILABLE, status.hostAvailable)
        status.lastErrorCode?.let { putString(C.KEY_STATUS_LAST_ERROR_CODE, it) }
        status.lastError?.let { putString(C.KEY_STATUS_LAST_ERROR, it) }
    }

    fun reasonBundle(code: String, message: String? = null): Bundle = Bundle().apply {
        putString(C.KEY_ERROR_CODE, code)
        message?.let { putString(C.KEY_ERROR_MESSAGE, DebugBrokerErrors.clip(it)) }
    }

    fun reasonFromBundle(bundle: Bundle?): DebugAdapterProblem? {
        val code = bundle?.getString(C.KEY_ERROR_CODE) ?: return null
        return DebugAdapterProblem(code, bundle.getString(C.KEY_ERROR_MESSAGE))
    }

    fun eventFromBundle(bundle: Bundle?): DebugAdapterEvent? {
        val type = bundle?.getString(C.KEY_EVENT_TYPE) ?: return null
        return DebugAdapterEvent(
            type = type,
            text = bundle.getString(C.KEY_EVENT_TEXT)?.let { DebugBrokerText.clipUtf8(it, C.MAX_EVENT_TEXT_BYTES) },
            timestamp = bundle.getLong(C.KEY_EVENT_TIMESTAMP, 0L),
            clientName = bundle.getString(C.KEY_EVENT_CLIENT_NAME)?.let { DebugBrokerText.clipUtf8(it, C.MAX_CLIENT_NAME_BYTES) },
            targetId = bundle.getString(C.KEY_EVENT_TARGET_ID),
        )
    }

    fun adapterEventToBundle(event: DebugAdapterEvent): Bundle = Bundle().apply {
        putString(C.KEY_EVENT_TYPE, event.type)
        event.text?.let { putString(C.KEY_EVENT_TEXT, it) }
        putLong(C.KEY_EVENT_TIMESTAMP, event.timestamp)
        event.clientName?.let { putString(C.KEY_EVENT_CLIENT_NAME, it) }
        event.targetId?.let { putString(C.KEY_EVENT_TARGET_ID, it) }
    }

    // ---------------------------------------------------------------- broker envelopes

    fun infoToBundle(info: DebugBrokerInfo): Bundle = Bundle().apply {
        putInt(C.KEY_CONTRACT_VERSION, info.contractVersion)
        putString(C.KEY_BROKER_ID, info.brokerId)
        putLong(C.KEY_BROKER_HOST_VERSION_CODE, info.hostVersionCode)
        putString(C.KEY_BROKER_HOST_VERSION_NAME, info.hostVersionName)
        putStringArray(C.KEY_BROKER_METHODS, info.methods.toTypedArray())
        putStringArray(C.KEY_BROKER_ENGINES, info.engines.toTypedArray())
        putStringArray(C.KEY_BROKER_FEATURES, info.features.toTypedArray())
        putStringArray(C.KEY_BROKER_EXCEPTION_FILTERS, info.exceptionFilters.toTypedArray())
        putStringArray(C.KEY_BROKER_EVALUATE_CONTEXTS, info.evaluateContexts.toTypedArray())
        putInt(C.KEY_BROKER_MAX_SESSIONS, info.maxSessions)
        putInt(C.KEY_BROKER_MAX_CONCURRENT_CALLS, info.maxConcurrentCalls)
        putInt(C.KEY_BROKER_MAX_INLINE_JSON_BYTES, info.maxInlineJsonBytes)
        putInt(C.KEY_BROKER_MAX_PAYLOAD_BYTES, info.maxPayloadBytes)
    }

    /**
     * A request from its Bundle. Arguments behind [C.KEY_REQUEST_ARGUMENTS_FD] are read by the returned request's reader on
     * the session lane; [Incoming.release] closes the descriptor whether or not it was read.
     * zh-CN: 由 Bundle 得到请求. [C.KEY_REQUEST_ARGUMENTS_FD] 后的参数由返回请求的读取器在会话通道上读取; 无论是否读过,
     * [Incoming.release] 都会关闭描述符.
     */
    fun requestFromBundle(bundle: Bundle?): Incoming {
        bundle ?: return Incoming(DebugBrokerRequest(0L, 0, "", null), null)
        val pipe = parcelable(bundle, C.KEY_REQUEST_ARGUMENTS_FD)
        val length = if (bundle.containsKey(C.KEY_PAYLOAD_BYTES)) bundle.getLong(C.KEY_PAYLOAD_BYTES) else -1L
        val request = DebugBrokerRequest(
            requestId = bundle.getLong(C.KEY_REQUEST_ID, 0L),
            sessionId = bundle.getInt(C.KEY_REQUEST_SESSION_ID, 0),
            method = bundle.getString(C.KEY_REQUEST_METHOD).orEmpty(),
            argumentsJson = bundle.getString(C.KEY_REQUEST_ARGUMENTS_JSON),
            clientName = bundle.getString(C.KEY_REQUEST_CLIENT_NAME),
            argumentsReader = pipe?.let { fd -> { readPipe(fd, length) } },
        )
        return Incoming(request, pipe)
    }

    class Incoming(val request: DebugBrokerRequest, private val pipe: ParcelFileDescriptor?) {
        fun release() {
            pipe?.let { runCatching { it.close() } }
        }
    }

    /**
     * The Bundle of [response]; a result above [C.MAX_INLINE_JSON_BYTES] goes through a pipe written on [writer].
     * zh-CN: [response] 的 Bundle; 超过 [C.MAX_INLINE_JSON_BYTES] 的结果经管道传递, 由 [writer] 写入.
     */
    fun responseToBundle(response: DebugBrokerResponse, writer: Executor): Bundle = Bundle().apply {
        putLong(C.KEY_REQUEST_ID, response.requestId)
        putBoolean(C.KEY_RESPONSE_OK, response.ok)
        if (!response.ok) {
            putString(C.KEY_ERROR_CODE, response.errorCode ?: C.ERROR_INTERNAL)
            putString(C.KEY_ERROR_MESSAGE, DebugBrokerErrors.clip(response.errorMessage ?: response.errorCode ?: C.ERROR_INTERNAL))
            return@apply
        }
        val result = response.resultJson ?: return@apply
        val bytes = result.toByteArray(Charsets.UTF_8)
        if (bytes.size <= C.MAX_INLINE_JSON_BYTES) {
            putString(C.KEY_RESPONSE_RESULT_JSON, result)
            return@apply
        }
        val (read, write) = ParcelFileDescriptor.createPipe()
        putParcelable(C.KEY_RESPONSE_RESULT_FD, read)
        putLong(C.KEY_PAYLOAD_BYTES, bytes.size.toLong())
        writer.execute {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(bytes) }
            } catch (_: IOException) {
                // The plugin closed its side or died. zh-CN: 插件关闭了读端或已死亡.
            }
        }
    }

    /** Closes the local copy of a piped result once the Bundle was sent. zh-CN: Bundle 发出后关闭本地的管道读端副本. */
    fun releaseResponse(bundle: Bundle) {
        parcelable(bundle, C.KEY_RESPONSE_RESULT_FD)?.let { runCatching { it.close() } }
    }

    fun eventToBundle(event: DebugBrokerEvent): Bundle = Bundle().apply {
        putString(C.KEY_DEBUG_EVENT_TYPE, event.type)
        event.targetId?.let { putString(C.KEY_DEBUG_EVENT_TARGET_ID, it) }
        event.sessionId?.let { putInt(C.KEY_DEBUG_EVENT_SESSION_ID, it) }
        putLong(C.KEY_DEBUG_EVENT_SEQUENCE, event.sequence)
        putLong(C.KEY_DEBUG_EVENT_TIMESTAMP, event.timestamp)
        putString(C.KEY_DEBUG_EVENT_BODY_JSON, event.bodyJson)
        if (event.droppedCount > 0) putInt(C.KEY_DEBUG_EVENT_DROPPED_COUNT, event.droppedCount)
    }

    private fun readPipe(pipe: ParcelFileDescriptor, length: Long): String {
        if (length < 0) throw DebugBrokerErrors.invalid("${C.KEY_REQUEST_ARGUMENTS_FD} needs ${C.KEY_PAYLOAD_BYTES}")
        if (length > C.MAX_PAYLOAD_BYTES) throw DebugBrokerException(C.DEBUG_ERROR_PAYLOAD_TOO_LARGE, "arguments exceed ${C.MAX_PAYLOAD_BYTES} bytes")
        val bytes = ByteArray(length.toInt())
        ParcelFileDescriptor.AutoCloseInputStream(pipe).use { input ->
            var read = 0
            while (read < bytes.size) {
                val n = input.read(bytes, read, bytes.size - read)
                if (n < 0) throw DebugBrokerErrors.invalid("the arguments pipe ended after $read of ${bytes.size} bytes")
                read += n
            }
        }
        return String(bytes, Charsets.UTF_8)
    }

    @Suppress("DEPRECATION")
    private fun parcelable(bundle: Bundle, key: String): ParcelFileDescriptor? = bundle.getParcelable(key) as? ParcelFileDescriptor

    private fun Bundle.intOrNull(key: String): Int? = if (containsKey(key)) getInt(key) else null

}
