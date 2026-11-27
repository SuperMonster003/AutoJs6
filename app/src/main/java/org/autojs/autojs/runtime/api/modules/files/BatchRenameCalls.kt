package org.autojs.autojs.runtime.api.modules.files

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.RhinoUtils.js_json_stringify
import org.mozilla.javascript.Callable
import org.mozilla.javascript.Context
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import kotlin.coroutines.cancellation.CancellationException
import org.mozilla.javascript.ScriptRuntime as RhinoScriptRuntime

/**
 * The Rhino-side plumbing that [BatchRename] and [PackagedAppBatchRename] share (docs/inrt-slim/ROADMAP.md P6.26, D55):
 * every failure leaves as `BatchRenameError` (stopping the script stays an interruption), arguments are read as JSON trees,
 * answers become script values, and a failure known before any work starts becomes a rejected Promise.
 *
 * zh-CN: [BatchRename] 与 [PackagedAppBatchRename] 共用的 Rhino 侧管道 (docs/inrt-slim/ROADMAP.md P6.26, D55): 每个失败都以 `BatchRenameError`
 * 离开 (停止脚本仍是中断), 参数按 JSON 树读取, 应答转为脚本值, 在任何工作开始前就已确定的失败成为被拒绝的 Promise.
 */
internal class BatchRenameCalls(private val scriptRuntime: ScriptRuntime) {

    /** Failures leave as `BatchRenameError`; stopping the script stays an interruption. zh-CN: 失败以 `BatchRenameError` 离开; 停止脚本仍是中断. */
    fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        when {
            ScriptInterruptedException.causedByInterrupt(t) -> throw t
            t is CancellationException -> throw ScriptInterruptedException(t)
            else -> BatchRenameJsErrors.throwInto(scriptRuntime, t)
        }
    }

    /** [value] as a script value. zh-CN: [value] 的脚本值. */
    fun js(value: Any?): Any? = RhinoUtils.toJsValue(scriptRuntime.topLevelScope, value)

    /**
     * `Promise.reject(error)` with [error] as `BatchRenameError` and the global `Promise` of the script: a failure known
     * before any work starts, so nothing waits on the script's looper (as the placeholder objects of P6.24 reject).
     *
     * zh-CN: 以 `BatchRenameError` 形式的 [error] 调用脚本全局 `Promise` 的 `Promise.reject(error)`: 失败在任何工作开始前就已确定, 所以不占用脚本
     * looper 的等待 (与 P6.24 的占位对象拒绝的方式相同).
     */
    fun rejected(error: Throwable): Any = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
        val scope = scriptRuntime.topLevelScope
        val promise = RhinoScriptRuntime.toObject(cx, scope, RhinoScriptRuntime.name(cx, scope, "Promise"))
        (ScriptableObject.getProperty(promise, "reject") as Callable).call(cx, scope, promise, arrayOf(BatchRenameJsErrors.toJs(cx, scope, error)))
    }

    companion object {

        /** A script argument as a JSON tree, like `JSON.stringify` sees it; `undefined` and null become null. */
        fun json(value: Any?): JsonElement? = when (value) {
            null, is Undefined -> null
            is CharSequence -> JsonPrimitive(value.toString())
            is Number -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            is Scriptable -> {
                val serialized = js_json_stringify(value)
                if (serialized is Undefined) {
                    throw BatchRenameScriptException(BatchRenameScriptCodes.INVALID_OPTIONS, "argument must be JSON-compatible, got ${value.jsBrief()}")
                }
                JsonParser.parseString(Context.toString(serialized))
            }
            else -> throw BatchRenameScriptException(BatchRenameScriptCodes.INVALID_OPTIONS, "unsupported argument ${value.jsBrief()}")
        }

    }

}
