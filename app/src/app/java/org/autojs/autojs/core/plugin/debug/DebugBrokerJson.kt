package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.ContinueReason
import org.autojs.autojs.core.debug.DataBreakpointHit
import org.autojs.autojs.core.debug.DataBreakpointProblem
import org.autojs.autojs.core.debug.DebugThreadInfo
import org.autojs.autojs.core.debug.DebugThreadState
import org.autojs.autojs.core.debug.OutputCategory
import org.autojs.autojs.core.debug.OutputLevel
import org.autojs.autojs.core.debug.StopReason
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import org.autojs.plugin.debug.adapter.api.DebugAdapterFields
import org.json.JSONArray
import org.json.JSONObject

/**
 * Strict readers of request arguments (3-Probe P2.2): a key that is absent or null reads as null, a value of the wrong type
 * answers invalid_arguments.
 * zh-CN: 请求参数的严格读取 (3-Probe P2.2): 缺省或为 null 的键读作 null, 类型不对的值答 invalid_arguments.
 */
internal object DebugBrokerArgs {

    fun parse(text: String): JSONObject = if (text.isBlank()) JSONObject() else JSONObject(text)

    private fun raw(o: JSONObject, key: String): Any? = if (!o.has(key) || o.isNull(key)) null else o.get(key)

    fun string(o: JSONObject, key: String): String? = raw(o, key)?.let { it as? String ?: throw DebugBrokerErrors.invalid("$key must be a string") }

    fun bool(o: JSONObject, key: String): Boolean? = raw(o, key)?.let { it as? Boolean ?: throw DebugBrokerErrors.invalid("$key must be a boolean") }

    fun long(o: JSONObject, key: String): Long? = raw(o, key)?.let { value ->
        val number = value as? Number ?: throw DebugBrokerErrors.invalid("$key must be a number")
        val asLong = number.toLong()
        if ((number is Double || number is Float) && number.toDouble() != asLong.toDouble()) throw DebugBrokerErrors.invalid("$key must be an integer")
        asLong
    }

    fun int(o: JSONObject, key: String): Int? = long(o, key)?.let {
        if (it < Int.MIN_VALUE || it > Int.MAX_VALUE) throw DebugBrokerErrors.invalid("$key is out of range")
        it.toInt()
    }

    fun array(o: JSONObject, key: String): JSONArray? = raw(o, key)?.let { it as? JSONArray ?: throw DebugBrokerErrors.invalid("$key must be an array") }

    fun requireString(o: JSONObject, key: String): String = string(o, key) ?: throw DebugBrokerErrors.invalid("$key is required")

    fun requireInt(o: JSONObject, key: String): Int = int(o, key) ?: throw DebugBrokerErrors.invalid("$key is required")

}

/** Mappings of core values onto contract words (3-Probe P2.2, T90). zh-CN: 核心取值到契约词表的对应 (3-Probe P2.2, T90). */
internal object DebugBrokerWords {

    fun stopReason(reason: StopReason): String = when (reason) {
        StopReason.BREAKPOINT -> DebugAdapterContract.STOP_REASON_BREAKPOINT
        StopReason.STEP -> DebugAdapterContract.STOP_REASON_STEP
        StopReason.PAUSE -> DebugAdapterContract.STOP_REASON_PAUSE
        StopReason.ENTRY -> DebugAdapterContract.STOP_REASON_ENTRY
        StopReason.EXCEPTION -> DebugAdapterContract.STOP_REASON_EXCEPTION
        StopReason.DEBUGGER_STATEMENT -> DebugAdapterContract.STOP_REASON_DEBUGGER_STATEMENT
    }

    /** Why a thread runs again (roadmap P1.8). zh-CN: 线程恢复运行的原因 (路线图 P1.8). */
    fun continueReason(reason: ContinueReason): String = when (reason) {
        ContinueReason.REQUEST -> DebugAdapterContract.CONTINUE_REASON_REQUEST
        ContinueReason.UI_THREAD_TIMEOUT -> DebugAdapterContract.CONTINUE_REASON_UI_THREAD_TIMEOUT
        ContinueReason.UI_THREAD_KEPT_RUNNING -> DebugAdapterContract.CONTINUE_REASON_UI_THREAD_KEPT_RUNNING
    }

    /** Log point output is console output (the contract has no own category). zh-CN: 日志点输出归为 console (契约没有单独的类别). */
    fun outputCategory(category: OutputCategory): String = when (category) {
        OutputCategory.CONSOLE, OutputCategory.LOGPOINT -> DebugAdapterContract.OUTPUT_CATEGORY_CONSOLE
        OutputCategory.STDOUT -> DebugAdapterContract.OUTPUT_CATEGORY_STDOUT
        OutputCategory.STDERR -> DebugAdapterContract.OUTPUT_CATEGORY_STDERR
    }

    /** The level of a console line (3-Probe P3.3, D10). zh-CN: 控制台一行的级别 (3-Probe P3.3, D10). */
    fun outputLevel(level: OutputLevel): String = when (level) {
        OutputLevel.VERBOSE -> DebugAdapterContract.OUTPUT_LEVEL_VERBOSE
        OutputLevel.DEBUG -> DebugAdapterContract.OUTPUT_LEVEL_DEBUG
        OutputLevel.INFO -> DebugAdapterContract.OUTPUT_LEVEL_INFO
        OutputLevel.WARN -> DebugAdapterContract.OUTPUT_LEVEL_WARN
        OutputLevel.ERROR -> DebugAdapterContract.OUTPUT_LEVEL_ERROR
    }

    fun threadState(state: DebugThreadState): String = when (state) {
        DebugThreadState.RUNNING -> DebugAdapterContract.THREAD_STATE_RUNNING
        DebugThreadState.RUNNING_BLOCKED -> DebugAdapterContract.THREAD_STATE_RUNNING_BLOCKED
        DebugThreadState.STOPPED -> DebugAdapterContract.THREAD_STATE_STOPPED
    }

    fun threadJson(threadId: Int, info: DebugThreadInfo, targetId: String): JSONObject = JSONObject()
        .put(DebugAdapterFields.THREAD_ID, threadId)
        .put(DebugAdapterFields.NAME, info.name)
        .put(DebugAdapterFields.JAVA_NAME, info.javaName)
        .put(DebugAdapterFields.ROLE, info.role.key)
        .put(DebugAdapterFields.STATE, threadState(info.state))
        .put(DebugAdapterFields.TARGET_ID, targetId)

    /**
     * Why a location cannot be watched, the end of the `description` of `breakpoints.dataInfo` (3-Probe P10.2c).
     * zh-CN: 位置不能监视的原因, 即 `breakpoints.dataInfo` 的 `description` 的后半句 (3-Probe P10.2c).
     */
    fun dataProblem(problem: DataBreakpointProblem): String = when (problem) {
        DataBreakpointProblem.NOT_FOUND -> "it does not exist"
        DataBreakpointProblem.ACCESSOR -> "it is an accessor property"
        DataBreakpointProblem.BUILT_IN -> "it is built in"
        DataBreakpointProblem.READ_ONLY -> "it is read-only"
        else -> "this kind of value cannot be watched"
    }

    /**
     * The `description` of a stop for data breakpoints (3-Probe P10.2c, T227): the new value and the line of the write, with
     * its file when the thread stopped in another one, and the count of writes since the last line when there was more than one.
     * zh-CN: 因数据断点停下时的 `description` (3-Probe P10.2c, T227): 新值与写入所在的行 (线程停在另一个文件时带上文件名), 自上一行以来写入不止一次时附上次数.
     */
    fun dataStop(hit: DataBreakpointHit, stopSourceName: String?): String {
        val where = when {
            hit.line < 1 -> ""
            hit.sourceName != null && hit.sourceName != stopSourceName -> " at line ${hit.line} of ${displayName(hit.sourceName)}"
            else -> " at line ${hit.line}"
        }
        val times = if (hit.writes > 1) " (written ${hit.writes} times)" else ""
        return "Paused on data breakpoint: ${hit.description} was set to ${hit.value}$where$times"
    }

    /** The last path segment of a source name. zh-CN: 源名的最后一个路径段. */
    fun displayName(sourceName: String): String = sourceName.trimEnd('/').substringAfterLast('/').ifEmpty { sourceName }

    fun isDevicePath(sourceName: String): Boolean = sourceName.startsWith("/")

}
