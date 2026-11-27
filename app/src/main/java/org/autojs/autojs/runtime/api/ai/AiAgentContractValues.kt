package org.autojs.autojs.runtime.api.ai

import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentContract as C

/**
 * The values of the 3-Stove Agent contract that `ai.agent` and the Agent bridge of Node.js and Bun read at run time
 * (docs/inrt-slim/ROADMAP.md P6.26, D55): the contract API is in the app flavor only, so packaged apps keep these copies
 * and take nothing but compile-time constants from the contract (the elements below are such constants).
 * `AiAgentContractValuesTest` (app flavor tests) holds the copies against the contract.
 *
 * zh-CN: `ai.agent` 与 Node.js / Bun 的 Agent 桥接在运行期读取的 3-Stove Agent 契约值 (docs/inrt-slim/ROADMAP.md P6.26, D55): 契约 API 只在 app
 * 风味中, 因此打包应用保留这些拷贝, 对契约只取编译期常量 (下面的元素都是这样的常量). `AiAgentContractValuesTest` (app 风味的测试) 核对拷贝与契约一致.
 */
internal object AiAgentContractValues {

    /** `ThreeStoveAgentContract.ERROR_INVALID_REQUEST`. */
    const val ERROR_INVALID_REQUEST = C.ERROR_INVALID_REQUEST

    /** A copy of `ThreeStoveAgentContract.ERROR_CODES`, in its order. zh-CN: `ThreeStoveAgentContract.ERROR_CODES` 的拷贝, 顺序相同. */
    val ERROR_CODES: Set<String> = linkedSetOf(
        C.ERROR_PLUGIN_UNAVAILABLE,
        C.ERROR_LINK_DETACHED,
        C.ERROR_HOST_UNAVAILABLE,
        C.ERROR_QUEUE_FULL,
        C.ERROR_RUN_NOT_FOUND,
        C.ERROR_RUN_NOT_INTERACTIVE,
        C.ERROR_TOOL_UNKNOWN,
        C.ERROR_TOOL_DISABLED,
        C.ERROR_TOOL_ARGUMENTS_INVALID,
        C.ERROR_TOOL_FAILED,
        C.ERROR_CAPABILITY_DENIED,
        C.ERROR_QUOTA_EXCEEDED,
        C.ERROR_RATE_LIMITED,
        C.ERROR_LIMIT_EXCEEDED,
        C.ERROR_TARGET_UNSUPPORTED,
        C.ERROR_TARGET_UNAVAILABLE,
        C.ERROR_MODEL_FAILED,
        C.ERROR_MODEL_TIMEOUT,
        C.ERROR_DECISION_UNPARSABLE,
        C.ERROR_A11Y_SERVICE_NOT_RUNNING,
        C.ERROR_NODE_REF_STALE,
        C.ERROR_NODE_NOT_FOUND,
        C.ERROR_SCREEN_LOCKED,
        C.ERROR_SCRIPT_NOT_REGISTERED,
        C.ERROR_SCRIPT_TIMEOUT,
        C.ERROR_SCRIPT_FAILED,
        C.ERROR_OCR_PLUGIN_REQUIRED,
        C.ERROR_USER_DENIED,
        C.ERROR_USER_TIMEOUT,
        C.ERROR_BUDGET_EXCEEDED,
        C.ERROR_CANCELLED,
        C.ERROR_INVALID_REQUEST,
        C.ERROR_UNSUPPORTED_CONTRACT,
    )

    /** A copy of `ThreeStoveAgentContract.RUN_STATES`, in its order. zh-CN: `ThreeStoveAgentContract.RUN_STATES` 的拷贝, 顺序相同. */
    val RUN_STATES: Set<String> = linkedSetOf(
        C.RUN_STATE_QUEUED,
        C.RUN_STATE_RUNNING,
        C.RUN_STATE_WAITING_INPUT,
        C.RUN_STATE_WAITING_CONFIRMATION,
        C.RUN_STATE_CANCELLING,
        C.RUN_STATE_COMPLETED,
        C.RUN_STATE_PARTIAL,
        C.RUN_STATE_FAILED,
        C.RUN_STATE_BLOCKED,
        C.RUN_STATE_CANCELLED,
    )

}
