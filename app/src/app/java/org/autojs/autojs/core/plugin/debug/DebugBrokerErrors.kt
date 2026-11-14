package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.DebugError
import org.autojs.autojs.core.debug.DebugException
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import org.json.JSONException

/**
 * A broker failure carrying an error code of the debug adapter contract (3-Probe P2.2, T89).
 * zh-CN: 带调试适配器契约错误码的 broker 失败 (3-Probe P2.2, T89).
 */
class DebugBrokerException(val code: String, message: String = code) : RuntimeException(message)

/**
 * Error codes the broker answers with, and how the debug core's [DebugError] maps onto them (3-Probe P2.2, T89).
 *
 * | DebugError | contract code |
 * |---|---|
 * | ALREADY_CONTROLLED | already_controlled |
 * | NO_SUCH_TARGET | no_such_target |
 * | NO_SUCH_THREAD | no_such_thread |
 * | NOT_STOPPED | not_stopped |
 * | NO_EXCEPTION | not_stopped (the contract has no own code: the thread is not stopped by an exception) |
 * | DETACHED | detached |
 * | NO_SUCH_FRAME | no_such_frame |
 * | NO_SUCH_REFERENCE | no_such_reference |
 * | INVALID_ARGUMENTS | invalid_arguments |
 * | EVALUATION_FAILED | evaluation_failed |
 * | EVALUATION_TIMEOUT | evaluation_timeout |
 * | EVALUATION_SIDE_EFFECT | evaluation_side_effect |
 * | NO_SUCH_SOURCE | no_such_source |
 * | LAUNCH_FAILED | launch_failed (P1.7) |
 * | ENGINE_UNAVAILABLE | engine_unavailable (P1.7) |
 * | NOT_ATTACHABLE | not_attachable (P1.7) |
 * | a later entry whose code is a contract code | the same code |
 * | anything else | internal |
 *
 * Other throwables: [DebugBrokerException] keeps its code, malformed JSON and [IllegalArgumentException] answer
 * invalid_arguments, everything else internal. Messages are cut to [DebugAdapterContract.MAX_ERROR_MESSAGE_BYTES].
 *
 * zh-CN: broker 应答使用的错误码, 以及调试核心 [DebugError] 到它们的对应 (3-Probe P2.2, T89). 对应表见上;
 * NO_EXCEPTION 契约里没有同名码, 答 not_stopped (线程不是因异常停下); P1.7 的 launch_failed, engine_unavailable, not_attachable 与以后新增且码值在契约词表里的条目
 * 原样对应; 其他答 internal. 其他异常: [DebugBrokerException] 保留自身的码, JSON 格式错误与
 * [IllegalArgumentException] 答 invalid_arguments, 其余答 internal. 消息按 UTF-8 截到 [DebugAdapterContract.MAX_ERROR_MESSAGE_BYTES].
 */
object DebugBrokerErrors {

    /** Every error code a broker may answer with. zh-CN: broker 可能应答的全部错误码. */
    val CODES: Set<String> = setOf(
        DebugAdapterContract.DEBUG_ERROR_ALREADY_CONTROLLED,
        DebugAdapterContract.DEBUG_ERROR_NO_SUCH_TARGET,
        DebugAdapterContract.DEBUG_ERROR_NO_SUCH_THREAD,
        DebugAdapterContract.DEBUG_ERROR_NOT_STOPPED,
        DebugAdapterContract.DEBUG_ERROR_DETACHED,
        DebugAdapterContract.DEBUG_ERROR_NO_SUCH_FRAME,
        DebugAdapterContract.DEBUG_ERROR_NO_SUCH_REFERENCE,
        DebugAdapterContract.DEBUG_ERROR_NO_SUCH_SOURCE,
        DebugAdapterContract.DEBUG_ERROR_UNSUPPORTED_METHOD,
        DebugAdapterContract.DEBUG_ERROR_INVALID_ARGUMENTS,
        DebugAdapterContract.DEBUG_ERROR_EVALUATION_FAILED,
        DebugAdapterContract.DEBUG_ERROR_EVALUATION_TIMEOUT,
        DebugAdapterContract.DEBUG_ERROR_EVALUATION_SIDE_EFFECT,
        DebugAdapterContract.DEBUG_ERROR_TOO_MANY_SESSIONS,
        DebugAdapterContract.DEBUG_ERROR_TOO_MANY_CALLS,
        DebugAdapterContract.DEBUG_ERROR_PAYLOAD_TOO_LARGE,
        DebugAdapterContract.DEBUG_ERROR_WAIT_TIMEOUT,
        DebugAdapterContract.DEBUG_ERROR_LAUNCH_FAILED,
        DebugAdapterContract.DEBUG_ERROR_ENGINE_UNAVAILABLE,
        DebugAdapterContract.DEBUG_ERROR_NOT_ATTACHABLE,
        DebugAdapterContract.DEBUG_ERROR_BROKER_DESTROYED,
        DebugAdapterContract.ERROR_INTERNAL,
    )

    /** Core errors whose code differs from the contract's. zh-CN: 码值与契约不同的核心错误. */
    private val RENAMED: Map<DebugError, String> = mapOf(
        DebugError.NO_EXCEPTION to DebugAdapterContract.DEBUG_ERROR_NOT_STOPPED,
    )

    /** The contract code of [error]. zh-CN: [error] 对应的契约错误码. */
    fun codeOf(error: DebugError): String = RENAMED[error] ?: error.code.takeIf { it in CODES } ?: DebugAdapterContract.ERROR_INTERNAL

    /** The whole mapping, one row per [DebugError] entry. zh-CN: 完整对应表, 每个 [DebugError] 条目一行. */
    fun table(): Map<DebugError, String> = DebugError.entries.associateWith { codeOf(it) }

    data class Failure(val code: String, val message: String)

    /** The answer for a failed call. zh-CN: 调用失败时的应答. */
    fun failureOf(error: Throwable): Failure = when (error) {
        is DebugBrokerException -> Failure(error.code.takeIf { it in CODES } ?: DebugAdapterContract.ERROR_INTERNAL, clip(error.message ?: error.code))
        is DebugException -> codeOf(error.error).let { Failure(it, clip(error.message ?: it)) }
        is JSONException -> Failure(DebugAdapterContract.DEBUG_ERROR_INVALID_ARGUMENTS, clip(error.message ?: "malformed JSON"))
        is IllegalArgumentException -> Failure(DebugAdapterContract.DEBUG_ERROR_INVALID_ARGUMENTS, clip(error.message ?: "invalid arguments"))
        else -> Failure(DebugAdapterContract.ERROR_INTERNAL, clip(error.message?.let { "${error.javaClass.simpleName}: $it" } ?: error.javaClass.simpleName))
    }

    fun invalid(message: String) = DebugBrokerException(DebugAdapterContract.DEBUG_ERROR_INVALID_ARGUMENTS, message)

    fun clip(message: String, maxBytes: Int = DebugAdapterContract.MAX_ERROR_MESSAGE_BYTES): String = DebugBrokerText.clipUtf8(message, maxBytes)

}
