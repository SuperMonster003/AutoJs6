package org.autojs.autojs.runtime.api.modules.files

/**
 * Error codes of the `files.batchRename` script API (plugin roadmap D27); scripts read them as `error.code`. They are
 * here, with [BatchRenameScriptException], so that the packaged app part of the module needs no Batch Rename plugin type
 * (docs/inrt-slim/ROADMAP.md P6.26, D55); the script code of an error code the plugin answered is `fromPluginErrorCode`
 * next to the plugin Bundles. A packaged app adds `PACKAGED_APP_UNAVAILABLE` (`PackagedAppUnavailable.CODE`).
 * zh-CN: `files.batchRename` 脚本 API 的错误码 (插件路线图 D27); 脚本以 `error.code` 读取. 它们与 [BatchRenameScriptException] 放在这里,
 * 是为了让模块的打包应用部分不需要 Batch Rename 插件类型 (docs/inrt-slim/ROADMAP.md P6.26, D55); 插件应答的错误码对应的脚本错误码见插件 Bundle
 * 旁的 `fromPluginErrorCode`. 打包应用另有 `PACKAGED_APP_UNAVAILABLE` (`PackagedAppUnavailable.CODE`).
 */
object BatchRenameScriptCodes {
    /** No Batch Rename plugin is installed. zh-CN: 未安装 Batch Rename 插件. */
    const val PLUGIN_UNAVAILABLE = "PLUGIN_UNAVAILABLE"

    /** The plugin is installed but disabled or not authorized in the Plugin Center. zh-CN: 插件已安装但未启用或未授权. */
    const val PLUGIN_DISABLED = "PLUGIN_DISABLED"

    /** The plugin needs a newer host, or speaks a contract version this host does not. zh-CN: 插件与宿主版本不兼容. */
    const val PLUGIN_INCOMPATIBLE = "PLUGIN_INCOMPATIBLE"
    const val INVALID_OPTIONS = "INVALID_OPTIONS"
    const val INVALID_PATHS = "INVALID_PATHS"
    const val LIMIT_EXCEEDED = "LIMIT_EXCEEDED"

    /** The plan has conflicting or invalid items and `onConflict` is `"fail"`. zh-CN: 方案含冲突或非法项且策略为 `"fail"`. */
    const val PLAN_REJECTED = "PLAN_REJECTED"

    /** The plan is unknown to this script, expired or already applied. zh-CN: 方案不属于本脚本, 已过期或已执行. */
    const val PLAN_STALE = "PLAN_STALE"
    const val IO_FAILED = "IO_FAILED"
    const val UNDO_UNAVAILABLE = "UNDO_UNAVAILABLE"

    /** A failure of the host or the plugin that the script cannot fix. zh-CN: 脚本无法处理的宿主或插件内部失败. */
    const val INTERNAL = "INTERNAL"
}

/**
 * A `files.batchRename` failure with its script error [code].
 * zh-CN: 带脚本错误码 [code] 的 `files.batchRename` 失败.
 */
class BatchRenameScriptException(val code: String, message: String, cause: Throwable? = null) : RuntimeException(message, cause)

internal fun batchRenameFailure(code: String, message: String): Nothing = throw BatchRenameScriptException(code, message)
