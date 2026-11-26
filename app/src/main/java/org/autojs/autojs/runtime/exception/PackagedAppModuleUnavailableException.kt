package org.autojs.autojs.runtime.exception

/**
 * The failure of a member of a placeholder module whose module reports errors as Kotlin exceptions (`yolo`, the synchronous
 * members of `plugins.tools`; docs/inrt-slim/ROADMAP.md D54, P6.24): an IllegalStateException as those modules throw, with
 * the message `PACKAGED_APP_UNAVAILABLE: <member>: only available in AutoJs6, ...` (the `CODE: detail` form of
 * `YoloScriptException`) and [code] as a field.
 *
 * zh-CN: 占位模块成员的失败, 用于以 Kotlin 异常报告错误的模块 (`yolo`, `plugins.tools` 的同步成员; docs/inrt-slim/ROADMAP.md D54, P6.24):
 * 与这些模块抛出的一样是 IllegalStateException, 消息为 `PACKAGED_APP_UNAVAILABLE: <成员>: 只在 AutoJs6 中可用, ...` (即 `YoloScriptException`
 * 的 `代码: 详情` 形式), [code] 作为字段.
 */
class PackagedAppModuleUnavailableException(
    @JvmField val member: String,
    detail: String = PackagedAppUnavailable.message(member),
) : IllegalStateException("${PackagedAppUnavailable.CODE}: $detail") {

    @JvmField
    val code: String = PackagedAppUnavailable.CODE

}
