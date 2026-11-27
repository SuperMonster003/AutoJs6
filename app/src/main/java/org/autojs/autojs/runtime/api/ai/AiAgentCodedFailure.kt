package org.autojs.autojs.runtime.api.ai

/**
 * A failure of the 3-Stove Agent with a contract error code and an optional hint, which `ai.agent` hands to the script as
 * `{ code, message, hint }` (docs/inrt-slim/ROADMAP.md P6.26, D55). The failures of the plugin client implement it, so
 * that `AiAgentJsErrors`, which packaged apps keep, does not name a type of the app flavor.
 *
 * zh-CN: 带契约错误码与可选提示的 3-Stove Agent 失败, `ai.agent` 以 `{ code, message, hint }` 交给脚本 (docs/inrt-slim/ROADMAP.md P6.26, D55).
 * 插件客户端的失败实现它, 这样打包应用保留的 `AiAgentJsErrors` 不必引用 app 风味的类型.
 */
internal interface AiAgentCodedFailure {

    /** The contract error code, e.g. `PLUGIN_UNAVAILABLE`. zh-CN: 契约错误码, 例如 `PLUGIN_UNAVAILABLE`. */
    val code: String

    /** What the user can do about it, or null. zh-CN: 用户可以采取的处理, 没有时为 null. */
    val hint: String?

}
