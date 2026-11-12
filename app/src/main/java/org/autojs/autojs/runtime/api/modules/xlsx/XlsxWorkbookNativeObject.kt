package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.xlsx.XlsxWorkbookHandle
import org.autojs.autojs.util.RhinoUtils
import org.mozilla.javascript.NativeObject

/**
 * The script-visible `Workbook` (3-Tally Sheet roadmap P1.3, appendix B.2): `format` and `mode` of the opening, `isClosed`,
 * and the methods of [XlsxWorkbookHandle.METHODS] with their `Async` forms (`saveAsync` reports progress). The script's exit
 * closes a workbook that is still open (the handle registry of the runtime).
 * zh-CN: 脚本可见的 `Workbook` (3-Tally Sheet 路线图 P1.3, 附录 B.2): 打开时的 `format` 与 `mode`, `isClosed`, 以及
 * [XlsxWorkbookHandle.METHODS] 中的方法及其 `Async` 形态 (`saveAsync` 报告进度). 脚本退出时关闭仍打开的工作簿 (运行时的句柄登记表).
 */
class XlsxWorkbookNativeObject internal constructor(
    private val scriptRuntime: ScriptRuntime,
    private val handle: XlsxWorkbookHandle,
) : NativeObject() {

    init {
        RhinoUtils.initNativeObjectPrototype(this)
        defineProperty("format", handle.format, READONLY or PERMANENT)
        defineProperty("mode", handle.mode, READONLY or PERMANENT)
        defineProperty("isClosed", { handle.isClosed }, null, READONLY or PERMANENT)
        for ((name, arity) in XlsxWorkbookHandle.METHODS) {
            XlsxCalls.definePair(scriptRuntime, this, name, arity, reportsProgress = name in XlsxWorkbookHandle.PROGRESS_METHODS) { call ->
                handle.call(name, call.args, call.progress)
            }
        }
        XlsxCalls.defineFunction(scriptRuntime, this, "toString") { describe() }
    }

    override fun getClassName(): String = CLASS_NAME

    private fun describe(): String = buildString {
        append(CLASS_NAME).append(" { format: ").append(handle.format)
        handle.mode?.let { append(", mode: ").append(it) }
        if (handle.isClosed) append(", closed")
        append(" }")
    }

    private companion object {
        const val CLASS_NAME = "Workbook"
    }
}
