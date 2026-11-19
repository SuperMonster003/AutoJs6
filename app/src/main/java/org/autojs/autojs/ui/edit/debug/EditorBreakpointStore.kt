package org.autojs.autojs.ui.edit.debug

import android.content.Context
import android.util.Log
import org.autojs.autojs.core.debug.BreakpointRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * A breakpoint of the editor (3-Probe Debugger ROADMAP P8.4): [line] is 1-based; a breakpoint with a [logMessage] is a log
 * point; a disabled one is kept (with its condition) but not sent to the debugger and not shown in the gutter.
 * zh-CN: 编辑器的一个断点 (3-Probe Debugger ROADMAP P8.4): [line] 从 1 开始; 带 [logMessage] 的是日志点; 停用的断点 (连同条件) 保留, 但不发给调试器, 也不显示在行号栏.
 */
data class EditorBreakpointSpec(
    val line: Int,
    val enabled: Boolean = true,
    val condition: String? = null,
    val hitCondition: String? = null,
    val logMessage: String? = null,
) {
    val isLogpoint: Boolean get() = !logMessage.isNullOrEmpty()

    /** Has a condition or a hit count. zh-CN: 带条件或命中次数. */
    val isConditional: Boolean get() = !condition.isNullOrBlank() || !hitCondition.isNullOrBlank()

    /** The request for the debug core. zh-CN: 发给调试核心的请求. */
    fun toRequest() = BreakpointRequest(
        line = line,
        condition = condition?.takeIf { it.isNotBlank() },
        hitCondition = hitCondition?.takeIf { it.isNotBlank() },
        logMessage = logMessage?.takeIf { it.isNotEmpty() },
    )

    /** The same breakpoint with blank texts as null. zh-CN: 空白文本归为 null 后的同一断点. */
    fun normalized() = copy(
        condition = condition?.trim()?.takeIf { it.isNotEmpty() },
        hitCondition = hitCondition?.trim()?.takeIf { it.isNotEmpty() },
        logMessage = logMessage?.takeIf { it.isNotEmpty() },
    )
}

/**
 * The breakpoints and watch expressions of the editor by source (3-Probe Debugger ROADMAP P8.2, P8.4), the normalized
 * source name of the debug core as key. Those of files on the device are kept in [file] and come back when the file opens
 * again; those of other sources (assets, eval code, remote names) live as long as the process. All calls come from the main
 * thread; writes go to [file] on [io], replacing it whole.
 * zh-CN: 编辑器按源保存的断点与监视表达式 (3-Probe Debugger ROADMAP P8.2, P8.4), 以调试核心的规范化源名为键. 设备文件的保存在 [file] 中, 重新打开文件后恢复;
 * 其他源 (资源, eval 代码, 远程名称) 只在进程存续期间保留. 调用都来自主线程; 写盘在 [io] 上整份替换 [file].
 */
class EditorBreakpointStore(
    private val file: File?,
    private val io: Executor,
    private val warn: (String) -> Unit = { Log.w(TAG, it) },
) {

    /** Told on the thread of the change (the main thread) after the breakpoints of [source] changed. zh-CN: [source] 的断点变化后, 在变化所在线程 (主线程) 上告知. */
    fun interface Listener {
        fun onBreakpointsChanged(source: String)
    }

    private class Entry(var breakpoints: MutableMap<Int, EditorBreakpointSpec>, var watches: List<String>, var usedAt: Long)

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()
    private val listeners = CopyOnWriteArrayList<Listener>()

    @Volatile
    private var loaded = false

    /**
     * The level the debug panel opens at, remembered for the life of the process (not a setting; P8.1).
     * zh-CN: 调试面板展开时的档位, 在进程存续期间记住 (不作为设置项; P8.1).
     */
    @Volatile
    var panelLevel: DebugPanelLevel = DebugPanelLevel.HALF

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    /** The breakpoints of [source] by line. zh-CN: [source] 的断点, 按行排序. */
    fun breakpoints(source: String): List<EditorBreakpointSpec> = synchronized(lock) {
        ensureLoaded()
        entries[source]?.breakpoints?.values?.sortedBy { it.line }.orEmpty()
    }

    fun breakpoint(source: String, line: Int): EditorBreakpointSpec? = synchronized(lock) {
        ensureLoaded()
        entries[source]?.breakpoints?.get(line)
    }

    /** The lines (1-based) of the enabled breakpoints of [source], the marks of the gutter. zh-CN: [source] 已启用断点的行 (从 1 开始), 即行号栏的标记. */
    fun gutterLines(source: String): Set<Int> = breakpoints(source).filter { it.enabled }.mapTo(LinkedHashSet()) { it.line }

    /** The sources that have breakpoints, [first] first when it has any. zh-CN: 有断点的源, [first] 有断点时排在最前. */
    fun sources(first: String? = null): List<String> = synchronized(lock) {
        ensureLoaded()
        val all = entries.filterValues { it.breakpoints.isNotEmpty() }.keys.sorted()
        if (first != null && first in all) listOf(first) + (all - first) else all
    }

    /** Puts [spec] at its line of [source], replacing the breakpoint there. zh-CN: 把 [spec] 放到 [source] 的对应行, 替换该行原有的断点. */
    fun put(source: String, spec: EditorBreakpointSpec) {
        require(spec.line >= 1) { "line ${spec.line}" }
        val changed = synchronized(lock) {
            ensureLoaded()
            val entry = entryOf(source)
            val value = spec.normalized()
            (entry.breakpoints.put(value.line, value) != value).also { if (it) touch(source, entry) }
        }
        if (changed) changed(source)
    }

    /** Moves the breakpoint at [from] to [spec] (a new line or new properties). zh-CN: 把 [from] 行的断点改为 [spec] (新的行或新的属性). */
    fun replace(source: String, from: Int, spec: EditorBreakpointSpec) {
        synchronized(lock) {
            ensureLoaded()
            val entry = entryOf(source)
            entry.breakpoints.remove(from)
            val value = spec.normalized()
            entry.breakpoints[value.line] = value
            touch(source, entry)
        }
        changed(source)
    }

    fun remove(source: String, line: Int) {
        val changed = synchronized(lock) {
            ensureLoaded()
            val entry = entries[source] ?: return
            (entry.breakpoints.remove(line) != null).also { if (it) touch(source, entry) }
        }
        if (changed) changed(source)
    }

    fun setEnabled(source: String, line: Int, enabled: Boolean) {
        val spec = breakpoint(source, line) ?: return
        if (spec.enabled != enabled) put(source, spec.copy(enabled = enabled))
    }

    /** Removes all breakpoints of [source] (the "remove all breakpoints" of the editor). zh-CN: 移除 [source] 的全部断点 (编辑器的 "删除所有断点"). */
    fun clear(source: String) {
        val changed = synchronized(lock) {
            ensureLoaded()
            val entry = entries[source] ?: return
            entry.breakpoints.isNotEmpty().also { if (it) { entry.breakpoints.clear(); touch(source, entry) } }
        }
        if (changed) changed(source)
    }

    /**
     * The gutter of the editor showing [source] got a mark at [line]: the breakpoint there is enabled, or a new one is added.
     * Marks the store put there itself change nothing.
     * zh-CN: 显示 [source] 的编辑器行号栏在 [line] 行出现了标记: 该行的断点被启用, 或新增一个断点. 本存储自己放上的标记不引起变化.
     */
    fun onGutterAdded(source: String, line: Int) {
        val spec = breakpoint(source, line)
        when {
            spec == null -> put(source, EditorBreakpointSpec(line))
            !spec.enabled -> put(source, spec.copy(enabled = true))
        }
    }

    /**
     * The gutter of the editor showing [source] lost the mark at [line]: an enabled breakpoint there is removed. A disabled one
     * has no mark, so it stays (the store takes the mark off when it disables a breakpoint).
     * zh-CN: 显示 [source] 的编辑器行号栏在 [line] 行的标记消失: 该行已启用的断点被移除. 停用的断点本就没有标记, 因此保留 (停用断点时本存储会撤下标记).
     */
    fun onGutterRemoved(source: String, line: Int) {
        val spec = breakpoint(source, line) ?: return
        if (spec.enabled) remove(source, line)
    }

    /**
     * Moves the breakpoints of [source] with their lines after an edit (P8.5, E4, T284): [map] takes and gives 0-based lines,
     * -1 when the content of the line is gone (its breakpoint goes with it). When two breakpoints end on one line the one from
     * the earlier line stays. True when anything changed.
     * zh-CN: 编辑之后让 [source] 的断点随所在行移动 (P8.5, E4, T284): [map] 接收并给出从 0 开始的行号, 行的内容已不存在时为 -1 (其断点随之移除).
     * 两个断点落到同一行时保留原先行号较小的那个. 有变化时为 true.
     */
    fun moveLines(source: String, map: (Int) -> Int): Boolean = moveLines(source, map, null)

    /**
     * [moveLines], and each breakpoint taken away goes to [dropped] as it was before the edit (Q222 B, T292).
     * zh-CN: 同 [moveLines], 并把每个被移除的断点以编辑前的样子交给 [dropped] (Q222 B, T292).
     */
    fun moveLines(source: String, map: (Int) -> Int, dropped: ((EditorBreakpointSpec) -> Unit)?): Boolean {
        val gone = ArrayList<EditorBreakpointSpec>()
        val changed = synchronized(lock) {
            ensureLoaded()
            val entry = entries[source] ?: return false
            if (entry.breakpoints.isEmpty()) return false
            val moved = LinkedHashMap<Int, EditorBreakpointSpec>()
            entry.breakpoints.values.sortedBy { it.line }.forEach { spec ->
                val to = map(spec.line - 1) + 1
                if (to >= 1 && to !in moved) moved[to] = spec.copy(line = to) else gone += spec
            }
            (moved != entry.breakpoints).also {
                if (it) {
                    entry.breakpoints = moved
                    touch(source, entry)
                }
            }
        }
        if (dropped != null) gone.forEach(dropped)
        if (changed) changed(source)
        return changed
    }

    /**
     * Puts back breakpoints an edit took away, with their condition, hit count, log message and enabled state (Q222 B, T292):
     * each goes on its line unless a breakpoint is there now. True when anything changed.
     * zh-CN: 放回被编辑移除的断点, 连同条件, 命中次数, 日志消息与启用状态 (Q222 B, T292): 各自回到原行, 该行现在已有断点时不放. 有变化时为 true.
     */
    fun restore(source: String, specs: Collection<EditorBreakpointSpec>): Boolean {
        if (specs.isEmpty()) return false
        val changed = synchronized(lock) {
            ensureLoaded()
            val entry = entryOf(source)
            var any = false
            specs.sortedBy { it.line }.forEach { spec ->
                if (spec.line >= 1 && spec.line !in entry.breakpoints) {
                    entry.breakpoints[spec.line] = spec.normalized()
                    any = true
                }
            }
            any.also { if (it) touch(source, entry) }
        }
        if (changed) changed(source)
        return changed
    }

    fun watches(source: String): List<String> = synchronized(lock) {
        ensureLoaded()
        entries[source]?.watches.orEmpty()
    }

    fun setWatches(source: String, watches: List<String>) {
        synchronized(lock) {
            ensureLoaded()
            val entry = entryOf(source)
            if (entry.watches == watches) return
            entry.watches = watches.toList()
            touch(source, entry)
        }
    }

    private fun entryOf(source: String) = entries.getOrPut(source) { Entry(LinkedHashMap(), emptyList(), System.currentTimeMillis()) }

    // Called with the lock held. zh-CN: 持锁调用.
    private fun touch(source: String, entry: Entry) {
        entry.usedAt = System.currentTimeMillis()
        if (isPersistent(source)) scheduleWrite()
    }

    private fun changed(source: String) {
        listeners.forEach { it.onBreakpointsChanged(source) }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val text = try {
            file?.takeIf { it.isFile }?.readText()
        } catch (e: Exception) {
            warn("read: ${e.javaClass.simpleName}")
            null
        } ?: return
        try {
            decode(text).forEach { (source, state) ->
                entries[source] = Entry(state.breakpoints.associateByTo(LinkedHashMap()) { it.line }, state.watches, state.usedAt)
            }
        } catch (e: Exception) {
            warn("decode: ${e.javaClass.simpleName}")
        }
    }

    private fun scheduleWrite() {
        val target = file ?: return
        val snapshot = entries.filterKeys(::isPersistent).mapValues { (_, e) ->
            FileState(e.breakpoints.values.sortedBy { it.line }, e.watches, e.usedAt)
        }
        val text = encode(snapshot)
        io.execute {
            try {
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, target.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(target)) {
                    target.delete()
                    if (!tmp.renameTo(target)) warn("rename failed")
                }
            } catch (e: Exception) {
                warn("write: ${e.javaClass.simpleName}")
            }
        }
    }

    /** The saved state of one source. zh-CN: 一个源的保存状态. */
    data class FileState(val breakpoints: List<EditorBreakpointSpec>, val watches: List<String>, val usedAt: Long)

    companion object {

        private const val TAG = "EditorBreakpointStore"
        private const val VERSION = 1

        /** At most this many files are kept, the least recently changed go first. zh-CN: 最多保留这么多个文件, 最久未改动的先去掉. */
        const val MAX_FILES = 200

        @Volatile
        private var instance: EditorBreakpointStore? = null

        /** The store of the process (app files/editor-debug/state.json). zh-CN: 进程内的存储 (应用 files/editor-debug/state.json). */
        @JvmStatic
        fun get(context: Context): EditorBreakpointStore = instance ?: synchronized(this) {
            instance ?: EditorBreakpointStore(
                File(context.applicationContext.filesDir, "editor-debug/state.json"),
                Executors.newSingleThreadExecutor { r -> Thread(r, "editor-breakpoints").apply { isDaemon = true } },
            ).also { instance = it }
        }

        /** Breakpoints of [source] are kept on disk: a path of a file on the device, not eval code. zh-CN: [source] 的断点会写盘: 设备文件路径, 不是 eval 代码. */
        @JvmStatic
        fun isPersistent(source: String): Boolean = source.startsWith("/") && '#' !in source

        /** The JSON of [files], the most recently used [MAX_FILES] of them. zh-CN: [files] 的 JSON, 只取最近使用的 [MAX_FILES] 个. */
        @JvmStatic
        fun encode(files: Map<String, FileState>): String {
            val root = JSONObject().put("version", VERSION)
            val out = JSONObject()
            files.entries
                .filter { it.value.breakpoints.isNotEmpty() || it.value.watches.isNotEmpty() }
                .sortedByDescending { it.value.usedAt }
                .take(MAX_FILES)
                .forEach { (source, state) ->
                    val bps = JSONArray()
                    state.breakpoints.forEach { bp ->
                        bps.put(JSONObject().apply {
                            put("line", bp.line)
                            if (!bp.enabled) put("enabled", false)
                            bp.condition?.let { put("condition", it) }
                            bp.hitCondition?.let { put("hitCondition", it) }
                            bp.logMessage?.let { put("logMessage", it) }
                        })
                    }
                    out.put(source, JSONObject().apply {
                        put("breakpoints", bps)
                        if (state.watches.isNotEmpty()) put("watches", JSONArray(state.watches))
                        put("usedAt", state.usedAt)
                    })
                }
            return root.put("files", out).toString()
        }

        /** The files of [text]; entries that cannot be read are skipped. zh-CN: [text] 中的文件; 读不出的条目跳过. */
        @JvmStatic
        fun decode(text: String): Map<String, FileState> {
            val root = JSONObject(text)
            val files = root.optJSONObject("files") ?: return emptyMap()
            val out = LinkedHashMap<String, FileState>()
            files.keys().forEach { source ->
                val obj = files.optJSONObject(source) ?: return@forEach
                val bps = ArrayList<EditorBreakpointSpec>()
                val array = obj.optJSONArray("breakpoints") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val bp = array.optJSONObject(i) ?: continue
                    val line = bp.optInt("line", 0)
                    if (line < 1) continue
                    bps += EditorBreakpointSpec(
                        line = line,
                        enabled = bp.optBoolean("enabled", true),
                        condition = bp.optString("condition").takeIf { bp.has("condition") },
                        hitCondition = bp.optString("hitCondition").takeIf { bp.has("hitCondition") },
                        logMessage = bp.optString("logMessage").takeIf { bp.has("logMessage") },
                    ).normalized()
                }
                val watches = obj.optJSONArray("watches")?.let { w -> (0 until w.length()).mapNotNull { w.optString(it).takeIf(String::isNotEmpty) } }.orEmpty()
                out[source] = FileState(bps.distinctBy { it.line }, watches, obj.optLong("usedAt", 0L))
            }
            return out
        }
    }

}
