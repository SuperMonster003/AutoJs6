package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.core.debug.DataAccessType
import org.autojs.autojs.core.debug.DataBreakpointHit
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointProblem
import org.autojs.autojs.core.debug.DataBreakpointRequest
import org.autojs.autojs.core.debug.DebugDataBreakpoints
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs6.R

/**
 * A data breakpoint of the debug panel (3-Probe Debugger ROADMAP P10.2e): the [dataId] the debugger gave for a variable, the
 * [description] of where it watches (`obj.x`, `list[3]`, a name) and what the user set. It is a runtime object of the
 * session: never saved with the file, gone when debugging ends.
 * zh-CN: 调试面板的一个数据断点 (3-Probe Debugger ROADMAP P10.2e): 调试器为变量给出的 [dataId], 监视位置的说明 [description] (`obj.x`, `list[3]`, 名称)
 * 以及用户的设置. 它是会话的运行时对象: 不随文件保存, 调试结束即消失.
 */
data class EditorDataBreakpointSpec(
    val dataId: String,
    val description: String,
    val enabled: Boolean = true,
    val condition: String? = null,
    val hitCondition: String? = null,
) {
    /** Has a condition or a hit count. zh-CN: 带条件或命中次数. */
    val isConditional: Boolean get() = !condition.isNullOrBlank() || !hitCondition.isNullOrBlank()

    /** The request for the debug core (writes only). zh-CN: 发给调试核心的请求 (只有写入). */
    fun toRequest() = DataBreakpointRequest(dataId, DataAccessType.WRITE, condition, hitCondition)

    /** The same breakpoint with blank texts as null. zh-CN: 空白文本归为 null 后的同一断点. */
    fun normalized() = copy(
        condition = condition?.trim()?.takeIf { it.isNotEmpty() },
        hitCondition = hitCondition?.trim()?.takeIf { it.isNotEmpty() },
    )
}

/**
 * The data breakpoints of one debugging session of the editor (3-Probe Debugger ROADMAP P10.2e), in the order they were
 * added, with what the debugger made of each. The debugger takes the whole table at a time (DAP `setDataBreakpoints`): the
 * enabled ones in order, from [snapshot]; its answer comes back with the version of that table and is taken only when no
 * later table was made ([applied]), so a slow answer never overwrites a newer state. At most [MAX] (the limit of the core).
 * Pure logic, on the main thread.
 * zh-CN: 编辑器一次调试会话的数据断点 (3-Probe Debugger ROADMAP P10.2e), 按添加顺序排列, 带调试器对每个的校验结果. 调试器每次接收整张表 (DAP
 * `setDataBreakpoints`): 由 [snapshot] 给出的已启用项, 按顺序; 其答复带着该表的版本号返回, 只有在之后没有新表时才采用 ([applied]), 因此迟到的答复不会覆盖更新的状态.
 * 至多 [MAX] 个 (调试核心的上限). 纯逻辑, 在主线程上使用.
 */
class EditorDataBreakpoints {

    /** One data breakpoint and the last state the debugger gave for it (null while disabled or not answered yet). zh-CN: 一个数据断点及调试器给出的最新状态 (停用或尚未答复时为 null). */
    class Entry(val spec: EditorDataBreakpointSpec, val info: DataBreakpointInfo?)

    private val entries = ArrayList<Entry>()
    private var version = 0

    /** The data breakpoints in the order they were added. zh-CN: 按添加顺序排列的数据断点. */
    val list: List<Entry> get() = entries.toList()

    val isEmpty: Boolean get() = entries.isEmpty()

    /** No more can be added. zh-CN: 不能再添加. */
    val isFull: Boolean get() = entries.size >= MAX

    fun find(dataId: String): Entry? = entries.firstOrNull { it.spec.dataId == dataId }

    /**
     * Adds [spec], or replaces the one with the same dataId (keeping its place); false when a new one would pass [MAX].
     * zh-CN: 添加 [spec], 或替换同一 dataId 的那个 (位置不变); 新增会超过 [MAX] 时为 false.
     */
    fun put(spec: EditorDataBreakpointSpec): Boolean {
        val value = spec.normalized()
        val at = entries.indexOfFirst { it.spec.dataId == value.dataId }
        if (at >= 0) {
            val old = entries[at]
            if (old.spec == value) return true
            // A changed request makes a new breakpoint in the core (a new id, hits from zero). zh-CN: 请求改变后调试核心会新建断点 (新 id, 命中次数从零计).
            entries[at] = Entry(value, null)
        } else {
            if (isFull) return false
            entries += Entry(value, null)
        }
        version++
        return true
    }

    fun remove(dataId: String): Boolean {
        if (!entries.removeAll { it.spec.dataId == dataId }) return false
        version++
        return true
    }

    fun setEnabled(dataId: String, enabled: Boolean): Boolean {
        val entry = find(dataId) ?: return false
        return entry.spec.enabled == enabled || put(entry.spec.copy(enabled = enabled))
    }

    /** The table to send: its version and the requests of the enabled ones in order. zh-CN: 要下发的表: 版本号与已启用项按顺序的请求. */
    fun snapshot(): Pair<Int, List<DataBreakpointRequest>> = version to entries.filter { it.spec.enabled }.map { it.spec.toRequest() }

    /**
     * The debugger answered the table of [sentVersion] with [infos] (in the order of its requests); taken when it is still
     * the latest table. True when the entries changed.
     * zh-CN: 调试器以 [infos] (顺序同请求) 答复了版本 [sentVersion] 的表; 该表仍是最新时才采用. 条目有变化时为 true.
     */
    fun applied(sentVersion: Int, infos: List<DataBreakpointInfo>): Boolean {
        if (sentVersion != version) return false
        var next = 0
        for (i in entries.indices) {
            val entry = entries[i]
            val info = if (entry.spec.enabled) infos.getOrNull(next++) else null
            entries[i] = Entry(entry.spec, info)
        }
        return true
    }

    /**
     * The debugger told that [info] changed (it no longer watches, [DataBreakpointProblem.GONE]). True when one of the
     * entries had that id.
     * zh-CN: 调试器告知 [info] 有变化 (不再监视, [DataBreakpointProblem.GONE]). 有条目持有该 id 时为 true.
     */
    fun changed(info: DataBreakpointInfo): Boolean {
        val at = entries.indexOfFirst { it.spec.enabled && it.info?.id == info.id }
        if (at < 0) return false
        entries[at] = Entry(entries[at].spec, info)
        return true
    }

    /** The entries hit by a stop with [ids]. zh-CN: 被带 [ids] 的停顿命中的条目. */
    fun hitBy(ids: Collection<Int>): List<Entry> = entries.filter { entry -> entry.info?.id?.let { it in ids } == true }

    /**
     * An enabled array element waits for a stopped thread ([DataBreakpointProblem.NOT_STOPPED]): the table is sent again at
     * the next stop.
     * zh-CN: 有已启用的数组元素在等待线程停下 ([DataBreakpointProblem.NOT_STOPPED]): 下一次停下时重新下发该表.
     */
    val waitsForStop: Boolean get() = entries.any { it.spec.enabled && it.info?.problem == DataBreakpointProblem.NOT_STOPPED }

    companion object {
        /** The data breakpoints of a session (the limit of the debug core, T228). zh-CN: 每个会话的数据断点上限 (调试核心的上限, T228). */
        const val MAX = DebugDataBreakpoints.MAX_DATA_BREAKPOINTS
    }
}

/**
 * The texts of data breakpoints in the debug panel (3-Probe Debugger ROADMAP P10.2e), from the resources through [text]
 * (`Context.getString`), so that the logic runs in JVM tests.
 * zh-CN: 调试面板中数据断点的文案 (3-Probe Debugger ROADMAP P10.2e), 经 [text] (`Context.getString`) 取自资源, 以便在 JVM 测试中运行.
 */
object EditorDataBreakpointTexts {

    /** Values longer than this are cut with "...". zh-CN: 超过这个长度的值以 "..." 截断. */
    const val MAX_VALUE_LENGTH = 40

    /** Why a variable cannot be watched, as a string resource. zh-CN: 变量不能被监视的原因, 字符串资源. */
    @JvmStatic
    fun unwatchable(problem: DataBreakpointProblem?): Int = when (problem) {
        DataBreakpointProblem.ACCESSOR -> R.string.text_editor_data_breakpoint_problem_accessor
        DataBreakpointProblem.BUILT_IN -> R.string.text_editor_data_breakpoint_problem_built_in
        DataBreakpointProblem.READ_ONLY -> R.string.text_editor_data_breakpoint_problem_read_only
        DataBreakpointProblem.NOT_SUPPORTED -> R.string.text_editor_data_breakpoint_problem_not_supported
        else -> R.string.text_editor_data_breakpoint_problem_not_found
    }

    /**
     * The problem of [info] for the breakpoint page and whether it is an error (red); null when it watches.
     * zh-CN: 断点页上 [info] 的问题文案, 以及是否为错误 (红色); 正在监视时为 null.
     */
    @JvmStatic
    fun problem(info: DataBreakpointInfo, text: (Int, Array<out Any>) -> String): Pair<String, Boolean>? = when (info.problem) {
        null -> null
        DataBreakpointProblem.NOT_STOPPED -> text(R.string.text_editor_data_breakpoint_not_stopped, emptyArray()) to false
        DataBreakpointProblem.GONE -> text(R.string.text_editor_data_breakpoint_gone, emptyArray()) to true
        DataBreakpointProblem.LIMIT -> text(R.string.text_editor_data_breakpoint_over_limit, arrayOf(EditorDataBreakpoints.MAX)) to true
        DataBreakpointProblem.UNKNOWN_DATA_ID -> text(R.string.text_editor_data_breakpoint_unknown, emptyArray()) to true
        DataBreakpointProblem.UNSUPPORTED_ACCESS_TYPE -> text(R.string.text_editor_data_breakpoint_write_only, emptyArray()) to true
        DataBreakpointProblem.INVALID_CONDITION -> text(R.string.text_editor_breakpoint_invalid_condition, arrayOf(info.detail.orEmpty())) to true
        DataBreakpointProblem.INVALID_HIT_CONDITION -> text(R.string.text_editor_breakpoint_invalid_hit_condition, emptyArray()) to true
        DataBreakpointProblem.NOT_FOUND, DataBreakpointProblem.ACCESSOR, DataBreakpointProblem.BUILT_IN,
        DataBreakpointProblem.READ_ONLY, DataBreakpointProblem.NOT_SUPPORTED -> text(unwatchable(info.problem), emptyArray()) to true
    }

    /**
     * What a stop for a data breakpoint tells (the reason of the summary row): `obj.x changed to 5 (written at line 12, 3
     * writes)`; the file is named when the write was in another one than [stopSource].
     * zh-CN: 因数据断点停下时说明的内容 (摘要行的原因): `obj.x 改为 5 (第 12 行写入, 共 3 次)`; 写入发生在 [stopSource] 以外的文件时写出文件名.
     */
    @JvmStatic
    fun reason(hit: DataBreakpointHit, stopSource: String, text: (Int, Array<out Any>) -> String): String {
        val changed = text(R.string.text_editor_debug_data_changed, arrayOf(hit.description, shortValue(hit.value)))
        val notes = ArrayList<String>(2)
        if (hit.line > 0) {
            val source = hit.sourceName
            notes += if (source == null || source == stopSource) {
                text(R.string.text_editor_debug_data_written_at, arrayOf(hit.line))
            } else {
                text(R.string.text_editor_debug_data_written_in, arrayOf<Any>(PFiles.getName(source), hit.line))
            }
        }
        if (hit.writes > 1) notes += text(R.string.text_editor_debug_data_writes, arrayOf(hit.writes))
        return if (notes.isEmpty()) changed else "$changed (${notes.joinToString(", ")})"
    }

    /** [value] on one line, cut at [MAX_VALUE_LENGTH]. zh-CN: 单行显示的 [value], 截断到 [MAX_VALUE_LENGTH]. */
    @JvmStatic
    fun shortValue(value: String): String {
        val line = value.replace(Regex("\\s*\\n\\s*"), " ")
        return if (line.length <= MAX_VALUE_LENGTH) line else line.take(MAX_VALUE_LENGTH - 3) + "..."
    }
}
