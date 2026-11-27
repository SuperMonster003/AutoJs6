package org.autojs.autojs.runtime.api.modules.files

import org.autojs.autojs.runtime.ScriptRuntime

/**
 * The members of the `files.batchRename` module object that [FilesBatchRenameModule] hands its arguments to
 * (docs/inrt-slim/ROADMAP.md P6.26, D55): `BatchRename` in AutoJs6, which asks the Batch Rename plugin for the names and
 * performs, journals and undoes the renames, and [PackagedAppBatchRename] in packaged apps, whose members that need the
 * plugin throw `BatchRenameError` with the code `PACKAGED_APP_UNAVAILABLE`. The `BatchRenameError` class does not go
 * through it.
 *
 * zh-CN: [FilesBatchRenameModule] 把参数交给的 `files.batchRename` 模块对象成员 (docs/inrt-slim/ROADMAP.md P6.26, D55): AutoJs6 中为
 * `BatchRename`, 它向 Batch Rename 插件要名称, 并执行, 记录与撤销改名; 打包应用中为 [PackagedAppBatchRename], 其需要插件的成员抛出错误码为
 * `PACKAGED_APP_UNAVAILABLE` 的 `BatchRenameError`. `BatchRenameError` 类不经过它.
 */
interface BatchRenameBackend {

    /** `files.batchRename(paths, options)`: plans and applies in one step. zh-CN: 一步完成方案与执行. */
    fun invoke(vararg args: Any?): Any?

    fun plan(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun planAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any

    /** `apply(plan, applyOptions)`. */
    fun applyPlan(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun applyAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any

    fun undo(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun undoAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any

    fun history(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun preview(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun previewAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any

    fun presets(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun presetsAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any

    fun importPresets(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun importPresetsAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any

    fun deleteHistory(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun clearHistory(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any?

}
