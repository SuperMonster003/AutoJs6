package org.autojs.autojs.runtime.api.modules.files

import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable

/**
 * The `files.batchRename` members of a packaged app (docs/inrt-slim/ROADMAP.md P6.26, D55, Q216): the Batch Rename plugin
 * client and the rename journal are in the app flavor only. A packaged app cannot bind the plugin (its permission is a
 * signature permission), so no plan can be made and no batch journaled; the history members answer as AutoJs6 does with an
 * empty journal: `history()` is `[]`, `undo(batchId)` fails with `UNDO_UNAVAILABLE`, `deleteHistory(batchId)` is false and
 * `clearHistory()` is 0, after the argument checks of AutoJs6, and `isAvailable()` is false. The members that need the
 * plugin (the call itself, `plan`, `apply`, `preview`, `presets`, `importPresets`) throw `BatchRenameError` with the code
 * `PACKAGED_APP_UNAVAILABLE` and the text "only available in AutoJs6" (P6.10), whether or not the plugin is installed, and
 * their `Async` forms return a Promise rejected with it.
 *
 * zh-CN: 打包应用的 `files.batchRename` 成员 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q216): Batch Rename 插件客户端与改名日志只在 app 风味中.
 * 打包应用绑定不了插件 (其权限是签名权限), 因此做不出方案, 也不会记录批次; 历史成员按 AutoJs6 中日志为空时的结果应答: `history()` 为 `[]`,
 * `undo(batchId)` 以 `UNDO_UNAVAILABLE` 失败, `deleteHistory(batchId)` 为 false, `clearHistory()` 为 0, 参数检查与 AutoJs6 相同;
 * `isAvailable()` 为 false. 需要插件的成员 (调用本身, `plan`, `apply`, `preview`, `presets`, `importPresets`) 抛出错误码为
 * `PACKAGED_APP_UNAVAILABLE`, 文字为 "只在 AutoJs6 中可用" (P6.10) 的 `BatchRenameError`, 与插件是否安装无关, 其 `Async` 形态返回以它拒绝的
 * Promise.
 */
@Suppress("UNUSED_PARAMETER")
internal class PackagedAppBatchRename(scriptRuntime: ScriptRuntime) : ArgumentGuards(), BatchRenameBackend {

    private val calls = BatchRenameCalls(scriptRuntime)

    override fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(false) }
    }

    override fun history(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            BatchRenameHistoryArguments.historyLimit(BatchRenameCalls.json(a.getOrNull(0)), Int.MAX_VALUE)
            calls.js(emptyList<Any?>())
        }
    }

    override fun undo(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsOnlyOne(args) { target -> throw notKept(target) }
    }

    override fun undoAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = calls.guarded {
        ensureArgumentsOnlyOne(args) { target ->
            val error = try {
                notKept(target)
            } catch (t: Throwable) {
                t
            }
            calls.rejected(error)
        }
    }

    override fun deleteHistory(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsOnlyOne(args) { target ->
            BatchRenameHistoryArguments.historyBatchId(BatchRenameCalls.json(target))
            calls.js(false)
        }
    }

    override fun clearHistory(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            BatchRenameHistoryArguments.historySource(BatchRenameCalls.json(a.getOrNull(0)))
            calls.js(0)
        }
    }

    override fun invoke(vararg args: Any?): Any? = unavailable(null)

    override fun plan(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("plan")

    override fun planAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = rejected("planAsync")

    override fun applyPlan(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("apply")

    override fun applyAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = rejected("applyAsync")

    override fun preview(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("preview")

    override fun previewAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = rejected("previewAsync")

    override fun presets(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("presets")

    override fun presetsAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = rejected("presetsAsync")

    override fun importPresets(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("importPresets")

    override fun importPresetsAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = rejected("importPresetsAsync")

    /** The `undo` failure for [target] once its batch ID is checked: no batch is ever kept. zh-CN: 检查批次 ID 之后 [target] 的 `undo` 失败: 不会保留任何批次. */
    private fun notKept(target: Any?): BatchRenameScriptException =
        BatchRenameHistoryArguments.notKept(BatchRenameHistoryArguments.batchId(BatchRenameCalls.json(target)))

    private fun unavailable(member: String?): Nothing = calls.guarded { throw failure(member) }

    private fun rejected(member: String): Any = calls.guarded { calls.rejected(failure(member)) }

    companion object {

        /**
         * The failure of the member [member] of `files.batchRename` (null for the call itself), e.g.
         * `files.batchRename.plan: only available in AutoJs6, not in packaged applications.` with the code
         * `PACKAGED_APP_UNAVAILABLE`; [BatchRenameJsErrors] keeps the code.
         *
         * zh-CN: `files.batchRename` 的成员 [member] (调用本身为 null) 的失败, 例如错误码为 `PACKAGED_APP_UNAVAILABLE` 的
         * `files.batchRename.plan: 只在 AutoJs6 中可用, 打包应用不支持.`; [BatchRenameJsErrors] 保留这个错误码.
         */
        fun failure(member: String?): BatchRenameScriptException =
            PackagedAppUnavailable.coded(if (member == null) MODULE else "$MODULE.$member") { code, message -> BatchRenameScriptException(code, message) }

        private const val MODULE = "files.batchRename"

    }

}
