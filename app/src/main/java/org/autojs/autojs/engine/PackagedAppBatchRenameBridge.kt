package org.autojs.autojs.engine

import org.autojs.autojs.runtime.api.modules.files.BatchRenameHistoryArguments
import org.autojs.autojs.runtime.api.modules.files.BatchRenameScriptCodes
import org.autojs.autojs.runtime.api.modules.files.BatchRenameScriptException
import org.autojs.autojs.runtime.api.modules.files.PackagedAppBatchRename
import org.json.JSONArray
import org.json.JSONException
import java.io.Closeable

/**
 * The `batch_rename` bridge module of a packaged app for Node and Bun (docs/inrt-slim/ROADMAP.md P6.26, D55, Q222): what
 * [PackagedAppBatchRename] is for Rhino. The clients open and poll as in AutoJs6, so the history members answer as AutoJs6
 * does with an empty journal, after its argument checks: `history` is `[]`, `deleteHistory` false, `clearHistory` 0 and `undo`
 * fails with `UNDO_UNAVAILABLE`. The operations that need the Batch Rename plugin (`isAvailable`, `plan`, `preview`, `apply`,
 * `presets`, `importPresets`) fail with `PACKAGED_APP_UNAVAILABLE` and the text "only available in AutoJs6" (P6.10), whether or
 * not the plugin is installed; the facades of Node and Bun answer `isAvailable()` false from it (D65).
 *
 * zh-CN: 打包应用给 Node 与 Bun 的 `batch_rename` 桥接模块 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q222): 相当于 Rhino 的 [PackagedAppBatchRename].
 * 客户端照常 open 与 poll, 因此历史成员在与 AutoJs6 相同的参数检查之后, 按 AutoJs6 中日志为空时的结果应答: `history` 为 `[]`, `deleteHistory` 为 false,
 * `clearHistory` 为 0, `undo` 以 `UNDO_UNAVAILABLE` 失败. 需要 Batch Rename 插件的操作 (`isAvailable`, `plan`, `preview`, `apply`, `presets`, `importPresets`)
 * 以 `PACKAGED_APP_UNAVAILABLE` 与 "只在 AutoJs6 中可用" 的文字 (P6.10) 失败, 与插件是否安装无关; Node 与 Bun 的门面据此让 `isAvailable()` 返回 false (D65).
 */
internal class PackagedAppBatchRenameBridge : RuntimeOperationClients<Closeable>("batch_rename", "BATCH_RENAME") {

    override val operations = OPERATIONS

    override fun newSession() = Closeable {}

    override fun errorOf(error: Throwable): Pair<String, String> = errorOfBatchRename(error)

    override suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any? = when (method) {
        "history" -> {
            BatchRenameHistoryArguments.historyLimit(args.json(0), Int.MAX_VALUE)
            emptyList<Any?>()
        }
        "deleteHistory" -> {
            BatchRenameHistoryArguments.historyBatchId(args.json(0))
            false
        }
        "clearHistory" -> {
            BatchRenameHistoryArguments.historySource(args.json(0))
            0
        }
        "undo" -> throw BatchRenameHistoryArguments.notKept(BatchRenameHistoryArguments.batchId(args.json(0)))
        in OPERATIONS -> throw PackagedAppBatchRename.failure(method)
        else -> throw IllegalArgumentException("Unknown batch rename operation: $method")
    }

    companion object {

        /**
         * The operations of the `batch_rename` module, in AutoJs6 and in packaged apps.
         * zh-CN: `batch_rename` 模块的操作, AutoJs6 与打包应用相同.
         */
        val OPERATIONS = setOf("isAvailable", "plan", "preview", "apply", "undo", "history", "presets", "importPresets", "deleteHistory", "clearHistory")

        /**
         * The `{ code, message }` of a failure of a `batch_rename` operation, in AutoJs6 and in packaged apps.
         * zh-CN: `batch_rename` 操作失败时的 `{ code, message }`, AutoJs6 与打包应用相同.
         */
        fun errorOfBatchRename(error: Throwable): Pair<String, String> = when (error) {
            is BatchRenameScriptException -> error.code to error.message.orEmpty()
            is IllegalArgumentException, is JSONException -> BatchRenameScriptCodes.INVALID_OPTIONS to (error.message ?: "Invalid batch rename arguments")
            else -> BatchRenameScriptCodes.INTERNAL to (error.message ?: error.toString())
        }

    }

}
