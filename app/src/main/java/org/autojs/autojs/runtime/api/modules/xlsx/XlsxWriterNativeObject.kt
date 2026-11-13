package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.xlsx.XlsxWriterHandle
import org.autojs.autojs.util.RhinoUtils
import org.mozilla.javascript.NativeObject

/**
 * The script-visible `Writer` (3-Tally Sheet roadmap P1.3, appendix B.4): `format`, `rowCount` (the data rows added so far)
 * and the methods of [XlsxWriterHandle.METHODS] with their `Async` forms (`closeAsync({ onProgress })` reports progress, Q40 (a)). `addRows` takes its
 * rows as given (the row codec reads them); `addRow` takes one array or object. The script's exit discards an unfinished file.
 * zh-CN: 脚本可见的 `Writer` (3-Tally Sheet 路线图 P1.3, 附录 B.4): `format`, `rowCount` (目前已添加的数据行) 以及 [XlsxWriterHandle.METHODS] 中的方法
 * 及其 `Async` 形态 (`closeAsync({ onProgress })` 报告进度, Q40 (a)). `addRows` 的行参数保持原样 (由行编解码读取); `addRow` 接受一个数组或对象. 脚本退出时丢弃未完成的文件.
 */
class XlsxWriterNativeObject internal constructor(
    private val scriptRuntime: ScriptRuntime,
    private val handle: XlsxWriterHandle,
) : NativeObject() {

    init {
        RhinoUtils.initNativeObjectPrototype(this)
        defineProperty("format", handle.format, READONLY or PERMANENT)
        defineProperty("rowCount", { handle.rowCount }, null, READONLY or PERMANENT)
        for ((name, arity) in XlsxWriterHandle.METHODS) {
            val raw = if (name == ADD_ROWS) setOf(0) else emptySet()
            XlsxCalls.definePair(scriptRuntime, this, name, arity, raw, reportsProgress = name in XlsxWriterHandle.PROGRESS_METHODS) { call ->
                handle.call(name, call.args, call.progress)
            }
        }
        XlsxCalls.defineFunction(scriptRuntime, this, "toString") { describe() }
    }

    override fun getClassName(): String = CLASS_NAME

    private fun describe(): String = "$CLASS_NAME { format: ${handle.format}, rowCount: ${handle.rowCount} }"

    private companion object {
        const val CLASS_NAME = "Writer"
        const val ADD_ROWS = "addRows"
    }
}
