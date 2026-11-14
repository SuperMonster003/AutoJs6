package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.engine.NodeRuntimeErrorCodes
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract

/**
 * How a failed Node.js debug launch (3-Probe P2.6) answers `target.launch`. Runtime codes are matched as literals (Q67 A):
 * the Node.js runtime plugin reports them as strings, and the host does not depend on the plugin's classes.
 * zh-CN: Node.js 调试启动 (3-Probe P2.6) 失败时 `target.launch` 的应答. 运行时错误码按字面量识别 (Q67 A): Node.js 运行时插件
 * 以字符串回报, 宿主不依赖插件的类.
 */
object DebugNodeLaunchErrors {

    /** The plugin is too old for debug launches. zh-CN: 插件版本过低, 不支持调试启动. */
    const val DEBUG_LAUNCH_UNSUPPORTED = NodeRuntimeErrorCodes.NODE_PLUGIN_DEBUG_LAUNCH_UNSUPPORTED

    /** The inspector could not listen on a port (Q67 A). zh-CN: Inspector 无法在端口上监听 (Q67 A). */
    const val INSPECTOR_OPEN_FAILED = "ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED"

    /** Codes meaning no usable runtime, answered with engine_unavailable. zh-CN: 表示没有可用运行时的错误码, 答 engine_unavailable. */
    val ENGINE_UNAVAILABLE_CODES: Set<String> = setOf(
        DEBUG_LAUNCH_UNSUPPORTED,
        NodeRuntimeErrorCodes.NODE_DISABLED,
        NodeRuntimeErrorCodes.NODE_RUNTIME_UNAVAILABLE,
        NodeRuntimeErrorCodes.NODE_PLUGIN_UNAVAILABLE,
        NodeRuntimeErrorCodes.NODE_PLUGIN_CONTRACT_MISMATCH,
    )

    const val MESSAGE_TOO_OLD = "the Node.js runtime plugin is too old for debug launches; update it"
    const val MESSAGE_INSPECTOR_OPEN_FAILED = "the Node.js inspector could not open its port"
    const val MESSAGE_ENDED_EARLY = "the Node.js script ended before the inspector listened"

    fun failureOf(outcome: DebugNodeOutcome): DebugBrokerErrors.Failure {
        val code = outcome.errorCode
        val detail = outcome.errorMessage?.takeIf { it.isNotBlank() }
        return when (code) {
            DEBUG_LAUNCH_UNSUPPORTED -> failure(DebugAdapterContract.DEBUG_ERROR_ENGINE_UNAVAILABLE, MESSAGE_TOO_OLD, code)
            in ENGINE_UNAVAILABLE_CODES -> failure(DebugAdapterContract.DEBUG_ERROR_ENGINE_UNAVAILABLE, detail ?: code!!, code)
            INSPECTOR_OPEN_FAILED -> failure(DebugAdapterContract.DEBUG_ERROR_LAUNCH_FAILED, detail?.let { "$MESSAGE_INSPECTOR_OPEN_FAILED: $it" } ?: MESSAGE_INSPECTOR_OPEN_FAILED, code)
            else -> failure(DebugAdapterContract.DEBUG_ERROR_LAUNCH_FAILED, detail ?: MESSAGE_ENDED_EARLY, code)
        }
    }

    private fun failure(contractCode: String, message: String, runtimeCode: String?): DebugBrokerErrors.Failure {
        val text = if (runtimeCode != null && !message.contains(runtimeCode)) "$message ($runtimeCode)" else message
        return DebugBrokerErrors.Failure(contractCode, DebugBrokerErrors.clip(text))
    }

}
