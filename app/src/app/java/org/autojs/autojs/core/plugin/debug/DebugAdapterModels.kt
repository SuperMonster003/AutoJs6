package org.autojs.autojs.core.plugin.debug

import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * What the host asks of the 3-Probe Debugger listener (`openServer` / `updateConfig`, 3-Probe P2.2). A null field means the
 * value saved in the plugin settings.
 * zh-CN: 宿主对 3-Probe Debugger 监听的要求 (`openServer` / `updateConfig`, 3-Probe P2.2). 字段为 null 表示沿用插件设置里保存的值.
 */
data class DebugAdapterConfig(
    val dapPort: Int? = null,
    val relayPort: Int? = null,
    val bindScope: String? = null,
    val tokenMode: Boolean? = null,
    val hostLabel: String? = null,
    val startReason: String? = C.START_REASON_USER,
) {

    /** The first problem of this config, or null. zh-CN: 本配置的第一个问题, 没有时为 null. */
    fun validate(): DebugAdapterProblem? {
        dapPort?.let { if (!C.isValidPort(it)) return invalid("DAP port $it is outside ${C.MIN_PORT} - ${C.MAX_PORT}") }
        relayPort?.let { if (!C.isValidPort(it)) return invalid("relay port $it is outside ${C.MIN_PORT} - ${C.MAX_PORT}") }
        if (dapPort != null && dapPort == relayPort) return invalid("the DAP port and the relay port are both $dapPort")
        bindScope?.let { if (it !in C.BIND_SCOPES) return invalid("unknown bind scope: $it") }
        hostLabel?.let { if (it.length > C.MAX_HOST_LABEL_CHARS) return invalid("the host label is longer than ${C.MAX_HOST_LABEL_CHARS} characters") }
        startReason?.let { if (it !in C.START_REASONS) return invalid("unknown start reason: $it") }
        return null
    }

    private fun invalid(message: String) = DebugAdapterProblem(C.ERROR_INVALID_CONFIG, message)

}

/** An error or reason code with its detail. zh-CN: 错误码或原因码及其说明. */
data class DebugAdapterProblem(val code: String, val message: String?)

/**
 * A full status snapshot of the listener (`getStatus` / `onStatus`).
 * zh-CN: 监听的完整状态快照 (`getStatus` / `onStatus`).
 */
data class DebugAdapterStatus(
    val state: String,
    val dapPort: Int? = null,
    val relayPort: Int? = null,
    val bindScope: String? = null,
    val tokenMode: Boolean? = null,
    val endpoints: List<String> = emptyList(),
    val pairedClientCount: Int = 0,
    val activeSessionCount: Int = 0,
    val startedAt: Long? = null,
    val hostAvailable: Boolean = true,
    val lastErrorCode: String? = null,
    val lastError: String? = null,
) {

    val isActive: Boolean get() = C.isActiveState(state)

    companion object {

        fun stopped(code: String? = null, message: String? = null) = DebugAdapterStatus(C.STATE_STOPPED, lastErrorCode = code, lastError = message?.let(::clipError))

        fun starting(code: String? = null, message: String? = null) = DebugAdapterStatus(C.STATE_STARTING, lastErrorCode = code, lastError = message?.let(::clipError))

        fun failed(code: String, message: String?) = DebugAdapterStatus(C.STATE_FAILED, lastErrorCode = code, lastError = message?.let(::clipError))

        fun clipError(message: String): String = DebugBrokerText.clipUtf8(message, C.MAX_ERROR_MESSAGE_BYTES)

    }

}

/** An informational event of the listener (`IDebugAdapterCallback.onEvent`). zh-CN: 监听的通知事件. */
data class DebugAdapterEvent(
    val type: String,
    val text: String? = null,
    val timestamp: Long = 0L,
    val clientName: String? = null,
    val targetId: String? = null,
)

/**
 * Rebinding after the plugin process died: 1 s, 3 s, 9 s, then the listener stops (protocol "Lifecycle And Death Handling").
 * zh-CN: 插件进程死亡后的重绑: 1 s, 3 s, 9 s, 之后监听停止 (协议 "Lifecycle And Death Handling").
 */
object DebugAdapterRebindPolicy {

    @JvmField
    val DELAYS_MS = longArrayOf(1_000L, 3_000L, 9_000L)

    val MAX_ATTEMPTS: Int get() = DELAYS_MS.size

    /** Delay before the 1-based [attempt], or null when no attempt is left. zh-CN: 第 [attempt] 次 (从 1 起) 之前的延迟, 用尽时为 null. */
    fun delayForAttempt(attempt: Int): Long? = DELAYS_MS.getOrNull(attempt - 1)

}
