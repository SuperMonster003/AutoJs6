package org.autojs.autojs.core.plugin.alarm

import android.content.Context
import android.util.Log
import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmJson
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.autojs.plugin.alarm.api.AlarmValues
import org.autojs.plugin.alarm.api.BindingHint
import java.io.File
import java.io.IOException

/**
 * One script bound to an alarm or timer (3-Chime Alarm roadmap T12, appendix A 5.3): the absolute [script] path starts
 * when the plugin reports one of [events] for [alarmId]; [leadSeconds] is the `beforeRing` lead and present exactly when
 * [events] contains `beforeRing`.
 *
 * zh-CN: 绑定到闹钟或计时器的一个脚本 (3-Chime Alarm 路线图 T12, 附录 A 5.3): 插件为 [alarmId] 报告 [events] 之一时启动绝对路径 [script];
 * [leadSeconds] 是 `beforeRing` 的提前量, 当且仅当 [events] 含 `beforeRing` 时存在.
 */
data class AlarmBinding(
    val alarmId: String,
    val script: String,
    val events: Set<String>,
    val leadSeconds: Int? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(KEY_ALARM_ID, alarmId)
        put(KEY_SCRIPT, script)
        put(AlarmOptionKeys.EVENTS, events.toList())
        leadSeconds?.let { put(AlarmOptionKeys.LEAD_SECONDS, it) }
    }

    companion object {

        const val KEY_ALARM_ID = "alarmId"

        /**
         * The events a timer sends, with `kind` `timer` (protocol "Events"); a timer closes with `dismiss` or `silence`.
         *
         * zh-CN: 计时器发送的事件, `kind` 为 `timer` (协议 "Events"); 计时器以 `dismiss` 或 `silence` 关闭.
         */
        val TIMER_EVENTS: Set<String> = linkedSetOf(
            AlarmContract.EVENT_RING, AlarmContract.EVENT_SNOOZE, AlarmContract.EVENT_DISMISS, AlarmContract.EVENT_SILENCE,
        )

        /** Whether [id] names a timer (`t_` prefix, D24). zh-CN: [id] 是否为计时器 (`t_` 前缀, D24). */
        fun isTimer(id: String): Boolean = id.startsWith(AlarmContract.TIMER_ID_PREFIX)
        const val KEY_SCRIPT = "script"

        /** Longest alarm or timer id the host stores; the plugin's ids are far shorter. zh-CN: 宿主存储的最长闹钟或计时器 id; 插件的 id 远短于此. */
        const val MAX_ID_CHARS = AlarmLimits.MAX_OCCURRENCE_CHARS

        /**
         * Validates one binding request: a non-blank [alarmId], an absolute [script] path (`/...`), [events] within the
         * eight event types (null or empty means `['ring']`, D22) and [leadSeconds] in 15 - 300 (default 60) only with
         * `beforeRing`. Throws [AlarmPluginException] `INVALID_OPTIONS`.
         *
         * zh-CN: 校验一次绑定请求: 非空 [alarmId], 绝对路径 [script] (`/...`), [events] 属于八种事件 (null 或空表示 `['ring']`, D22),
         * [leadSeconds] 仅在含 `beforeRing` 时允许, 范围 15 - 300 (默认 60). 抛出 [AlarmPluginException] `INVALID_OPTIONS`.
         *
         * A timer id (`t_...`) only binds the events timers send, [TIMER_EVENTS] (derived decision T131).
         *
         * zh-CN: 计时器 id (`t_...`) 只能绑定计时器会发送的事件 [TIMER_EVENTS] (派生决定 T131).
         */
        fun of(alarmId: String, script: String, events: Collection<String>?, leadSeconds: Int?): AlarmBinding {
            val id = alarmId.trim()
            if (id.isEmpty() || id.length > MAX_ID_CHARS) throw invalid("alarm id must be 1 - $MAX_ID_CHARS characters")
            if (!script.startsWith("/") || script.any { it.code == 0 }) throw invalid("script must be an absolute path: $script")
            val requested = if (events.isNullOrEmpty()) AlarmContract.DEFAULT_BINDING_EVENTS else events.toSet()
            requested.firstOrNull { it !in AlarmContract.EVENTS }?.let { throw invalid("unknown event \"$it\"") }
            if (isTimer(id)) {
                requested.firstOrNull { it !in TIMER_EVENTS }?.let { throw invalid("a timer sends no \"$it\" event (timers send ${TIMER_EVENTS.joinToString()})") }
            }
            val ordered = AlarmContract.EVENTS.filterTo(LinkedHashSet()) { it in requested }
            val lead = when {
                AlarmContract.EVENT_BEFORE_RING in ordered -> (leadSeconds ?: AlarmLimits.DEFAULT_LEAD_SECONDS).also {
                    if (it !in AlarmLimits.MIN_LEAD_SECONDS..AlarmLimits.MAX_LEAD_SECONDS) {
                        throw invalid("leadSeconds must be ${AlarmLimits.MIN_LEAD_SECONDS} - ${AlarmLimits.MAX_LEAD_SECONDS}, not $it")
                    }
                }
                leadSeconds != null -> throw invalid("leadSeconds needs the beforeRing event")
                else -> null
            }
            return AlarmBinding(id, script, ordered, lead)
        }

        /** A stored row, or null when it no longer validates (the row is dropped). zh-CN: 存储的一行; 不再通过校验时为 null (该行被丢弃). */
        fun fromValues(values: Map<String, Any?>): AlarmBinding? = runCatching {
            of(
                alarmId = AlarmValues.string(values, KEY_ALARM_ID) ?: return null,
                script = AlarmValues.string(values, KEY_SCRIPT) ?: return null,
                events = AlarmValues.stringList(values, AlarmOptionKeys.EVENTS) ?: return null,
                leadSeconds = AlarmValues.int(values, AlarmOptionKeys.LEAD_SECONDS),
            )
        }.getOrNull()

        private fun invalid(message: String) = AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, message)
    }
}

/**
 * The in-memory binding table (roadmap T12): at most [AlarmLimits.MAX_BINDINGS_PER_ALARM] scripts per alarm, one row per
 * (alarm, script) pair, a repeated bind replacing the row. Not thread-safe; [AlarmBindingStore] serializes access. Pure
 * Kotlin, so the JVM tests run it directly.
 *
 * zh-CN: 内存中的绑定表 (路线图 T12): 每个闹钟至多 [AlarmLimits.MAX_BINDINGS_PER_ALARM] 个脚本, 每个 (闹钟, 脚本) 一行, 重复绑定替换该行.
 * 非线程安全, 由 [AlarmBindingStore] 串行访问. 纯 Kotlin, JVM 测试可直接运行.
 */
class AlarmBindingTable(rows: Collection<AlarmBinding> = emptyList()) {

    private val byAlarm = LinkedHashMap<String, MutableList<AlarmBinding>>()

    init {
        rows.forEach { row -> runCatching { bind(row) } }
    }

    /**
     * Adds [binding] or replaces the row of the same script; returns the replaced row. Throws `LIMIT_EXCEEDED` when the
     * alarm already has the maximum of other scripts.
     *
     * zh-CN: 添加 [binding] 或替换同一脚本的行; 返回被替换的行. 闹钟已有上限数量的其他脚本时抛出 `LIMIT_EXCEEDED`.
     */
    fun bind(binding: AlarmBinding): AlarmBinding? {
        val rows = byAlarm.getOrPut(binding.alarmId) { ArrayList() }
        val index = rows.indexOfFirst { it.script == binding.script }
        if (index >= 0) return rows.set(index, binding)
        if (rows.size >= AlarmLimits.MAX_BINDINGS_PER_ALARM) {
            throw AlarmErrorMapper.failure(
                AlarmErrorCodes.LIMIT_EXCEEDED,
                "alarm ${binding.alarmId} already has ${AlarmLimits.MAX_BINDINGS_PER_ALARM} bound scripts",
            )
        }
        rows += binding
        return null
    }

    /**
     * Removes the row of [script], or every row of [alarmId] when [script] is null; returns the number removed.
     *
     * zh-CN: 删除 [script] 的行, [script] 为 null 时删除 [alarmId] 的全部行; 返回删除的行数.
     */
    fun unbind(alarmId: String, script: String? = null): Int {
        val rows = byAlarm[alarmId] ?: return 0
        val before = rows.size
        if (script == null) rows.clear() else rows.removeAll { it.script == script }
        if (rows.isEmpty()) byAlarm.remove(alarmId)
        return before - rows.size
    }

    /** Removes every row of [alarmIds]; returns the number removed. zh-CN: 删除 [alarmIds] 的全部行; 返回删除的行数. */
    fun removeAlarms(alarmIds: Collection<String>): Int = alarmIds.distinct().sumOf { unbind(it) }

    fun bindingsOf(alarmId: String): List<AlarmBinding> = byAlarm[alarmId]?.toList().orEmpty()

    fun all(): List<AlarmBinding> = byAlarm.values.flatten()

    fun alarmIds(): Set<String> = LinkedHashSet(byAlarm.keys)

    val size: Int
        get() = byAlarm.values.sumOf { it.size }

    /**
     * The hint table for `setBindingHints`: one row per bound alarm with the union of the events and the smallest
     * `beforeRing` lead.
     *
     * zh-CN: `setBindingHints` 的提示表: 每个有绑定的闹钟一行, 含事件并集与最小的 `beforeRing` 提前量.
     */
    fun hints(): List<BindingHint> = byAlarm.map { (alarmId, rows) ->
        val events = AlarmContract.EVENTS.filterTo(LinkedHashSet()) { event -> rows.any { event in it.events } }
        BindingHint(alarmId, events, rows.mapNotNull { it.leadSeconds }.minOrNull())
    }

    fun toJson(): String = AlarmJson.write(
        linkedMapOf(
            KEY_VERSION to FORMAT_VERSION,
            KEY_BINDINGS to all().map { it.toValues() },
        ),
    )

    companion object {

        const val FORMAT_VERSION = 1
        private const val KEY_VERSION = "version"
        private const val KEY_BINDINGS = "bindings"

        /**
         * Reads a stored table; a missing, malformed or newer document reads as empty, invalid rows are dropped.
         *
         * zh-CN: 读取存储的表; 缺失, 损坏或更新格式的文档读作空表, 无效行被丢弃.
         */
        fun fromJson(text: String?): AlarmBindingTable {
            val values = AlarmJson.parse(text) ?: return AlarmBindingTable()
            if (AlarmValues.int(values, KEY_VERSION) != FORMAT_VERSION) return AlarmBindingTable()
            val rows = AlarmValues.mapList(values, KEY_BINDINGS)?.mapNotNull(AlarmBinding::fromValues).orEmpty()
            return AlarmBindingTable(rows)
        }
    }
}

/**
 * The persisted binding table (roadmap T12, D20): `files/alarm/bindings.json` of the host, written whole after every
 * change (temporary file, then rename). Bindings of an alarm are deleted when its `change` / `remove` event arrives (for
 * a removal through this host at the latest [AlarmRemovalGrace.GRACE_MS] later), when the plugin reports the alarm
 * unknown (`unknownIds`) and when the user unbinds on the plugin's screen. Every change raises [revision], which the hint
 * sync of [AlarmPluginHost] compares.
 * Thread-safe; file I/O runs on the caller's thread, so callers stay off the main thread.
 *
 * zh-CN: 持久化的绑定表 (路线图 T12, D20): 宿主的 `files/alarm/bindings.json`, 每次变更后整体写入 (先写临时文件, 再改名). 闹钟的 `change` /
 * `remove` 事件到达 (经本宿主删除时最迟在 [AlarmRemovalGrace.GRACE_MS] 之后), 插件报告该闹钟未知 (`unknownIds`), 以及用户在插件界面解除绑定时,
 * 删除该闹钟的绑定. 每次变更递增
 * [revision], 供 [AlarmPluginHost] 的提示表同步比较. 线程安全; 文件 I/O 在调用方线程执行, 调用方须离开主线程.
 */
class AlarmBindingStore(private val file: File) {

    private val lock = Any()

    @Volatile
    private var loaded: AlarmBindingTable? = null

    @Volatile
    var revision: Long = 0
        private set

    fun bind(binding: AlarmBinding): AlarmBinding? = mutate { it.bind(binding) }

    fun unbind(alarmId: String, script: String? = null): Int = mutate { it.unbind(alarmId, script) }

    fun removeAlarms(alarmIds: Collection<String>): Int = if (alarmIds.isEmpty()) 0 else mutate { it.removeAlarms(alarmIds) }

    /** Puts [previous] back after a failed bind of [attempted] (same alarm and script). zh-CN: 在 [attempted] 绑定失败后放回 [previous] (同一闹钟与脚本). */
    fun restore(attempted: AlarmBinding, previous: AlarmBinding?) {
        mutate { table ->
            if (previous != null) table.bind(previous) else table.unbind(attempted.alarmId, attempted.script)
        }
    }

    fun bindingsOf(alarmId: String): List<AlarmBinding> = synchronized(lock) { table().bindingsOf(alarmId) }

    fun all(): List<AlarmBinding> = synchronized(lock) { table().all() }

    fun hints(): List<BindingHint> = synchronized(lock) { table().hints() }

    /** [hints] together with the [revision] they belong to. zh-CN: [hints] 及其所属的 [revision]. */
    fun hintsWithRevision(): Pair<List<BindingHint>, Long> = synchronized(lock) { table().hints() to revision }

    private fun <T> mutate(block: (AlarmBindingTable) -> T): T = synchronized(lock) {
        val table = table()
        val before = table.toJson()
        val result = block(table)
        val after = table.toJson()
        if (after != before) {
            try {
                write(after)
            } catch (e: AlarmPluginException) {
                // The change is not kept in memory either, so memory and file stay the same table.
                // zh-CN: 内存中也不保留该变更, 使内存与文件保持同一张表.
                loaded = AlarmBindingTable.fromJson(before)
                throw e
            }
            revision++
        }
        result
    }

    private fun table(): AlarmBindingTable = loaded ?: read().also { loaded = it }

    private fun read(): AlarmBindingTable {
        if (!file.isFile) return AlarmBindingTable()
        return try {
            AlarmBindingTable.fromJson(file.readText(Charsets.UTF_8))
        } catch (e: IOException) {
            Log.w(LOG_TAG, "alarm bindings unreadable, starting empty: ${e.message}")
            AlarmBindingTable()
        }
    }

    private fun write(json: String) {
        try {
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, file.name + ".tmp")
            temporary.writeText(json, Charsets.UTF_8)
            if (!temporary.renameTo(file)) {
                file.delete()
                if (!temporary.renameTo(file)) throw IOException("cannot replace ${file.name}")
            }
        } catch (e: IOException) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.IO_FAILED, "cannot save the alarm bindings: ${e.message}", e)
        }
    }

    companion object {

        private const val LOG_TAG = "AlarmBindingStore"

        @Volatile
        private var shared: AlarmBindingStore? = null

        /** The store of the host process. zh-CN: 宿主进程的存储. */
        fun of(context: Context): AlarmBindingStore = shared ?: synchronized(this) {
            shared ?: AlarmBindingStore(File(File(context.applicationContext.filesDir, "alarm"), "bindings.json")).also { shared = it }
        }
    }
}
