package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.xlsx.XlsxSheetHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxValues
import org.autojs.autojs.util.RhinoUtils
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeObject

/**
 * The script-visible `Sheet` (3-Tally Sheet roadmap P1.3, appendix B.3): `name` and the live properties `index`, `rows`,
 * `cols` and `dimension` (read from the plugin on each access), the methods of [XlsxSheetHandle.METHODS] with their `Async`
 * forms, and `eachRow(callback, options)`, whose callback receives `(rows, startRow)` on the script thread chunk by chunk and
 * stops the read by returning `false`. `setRows` and `append` take their rows as given (the row codec reads them).
 * zh-CN: 脚本可见的 `Sheet` (3-Tally Sheet 路线图 P1.3, 附录 B.3): `name` 与实时属性 `index`, `rows`, `cols`, `dimension` (每次访问时从插件读取),
 * [XlsxSheetHandle.METHODS] 中的方法及其 `Async` 形态, 以及 `eachRow(callback, options)`: 回调在脚本线程上逐块收到 `(rows, startRow)`, 返回 `false`
 * 停止读取. `setRows` 与 `append` 的行参数保持原样 (由行编解码读取).
 */
class XlsxSheetNativeObject internal constructor(
    private val scriptRuntime: ScriptRuntime,
    private val handle: XlsxSheetHandle,
) : NativeObject() {

    init {
        RhinoUtils.initNativeObjectPrototype(this)
        defineProperty("name", { handle.name }, null, READONLY or PERMANENT)
        for (key in XlsxSheetHandle.PROPERTIES) {
            if (key != "name") defineProperty(key, { live(key) }, null, READONLY or PERMANENT)
        }
        for ((name, arity) in XlsxSheetHandle.METHODS) {
            if (name in XlsxSheetHandle.CALLBACK_METHODS || name in XlsxSheetHandle.INTERNAL_METHODS) continue
            XlsxCalls.definePair(scriptRuntime, this, name, arity, raw = RAW_ARGUMENTS[name].orEmpty(), reportsProgress = name in XlsxSheetHandle.PROGRESS_METHODS) { call ->
                handle.call(name, call.args, call.progress)
            }
        }
        val eachRowArity = XlsxSheetHandle.METHODS.getValue(EACH_ROW)
        XlsxCalls.definePair(scriptRuntime, this, EACH_ROW, eachRowArity) { call ->
            val callback = call[0] as? Function
                ?: throw XlsxValues.invalid("'${call.name} callback' must be a function, got ${XlsxValues.describe(call[0])}")
            handle.eachRow(call[1], XlsxCalls.rowCallback(scriptRuntime, callback, call.dispatcher))
        }
        XlsxCalls.defineFunction(scriptRuntime, this, "toString") { describe() }
    }

    override fun getClassName(): String = CLASS_NAME

    /** A live property from `getSheetInfo`. zh-CN: 来自 `getSheetInfo` 的实时属性. */
    private fun live(key: String): Any? = try {
        val info = XlsxCalls.block(scriptRuntime, handle.call(INFO, emptyList())) as? Map<*, *>
        XlsxCalls.toJs(scriptRuntime, info?.get(key))
    } catch (t: Throwable) {
        XlsxJsErrors.throwInto(scriptRuntime, t)
    }

    private fun describe(): String = buildString {
        append(CLASS_NAME).append(" { name: ").append(handle.name)
        if (handle.removed) append(", removed")
        append(" }")
    }

    private companion object {

        const val CLASS_NAME = "Sheet"

        const val EACH_ROW = "eachRow"

        const val INFO = "info"

        /** Row arguments by method, kept as given. zh-CN: 各方法的行参数, 保持原样. */
        val RAW_ARGUMENTS: Map<String, Set<Int>> = mapOf("setRows" to setOf(1), "append" to setOf(0))
    }
}
