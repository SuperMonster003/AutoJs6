package org.autojs.autojs.core.plugin.alarm

import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmEvent

/**
 * Decides which bound scripts one `ALARM_TRIGGER` event starts (3-Chime Alarm roadmap T11, T12,
 * `docs/dev/alarm-plugin-protocol-v1.md` "`ALARM_TRIGGER`"):
 *
 * - Before the first unlock nothing starts and nothing is remembered; the outcome carries `scriptSkipped` `locked`, and
 *   the scripts are not started later.
 * - Otherwise every binding of the alarm whose events contain the event type is checked: a (`occurrence`, event type,
 *   script) key among the [capacity] most recent ones counts as a duplicate, a script file that no longer exists is
 *   skipped (`missing`), every other script is handed to `launch`.
 * - A `change` event with action `remove`, and a timer's `dismiss` or `silence` (the timer is deleted, T132), then
 *   deletes the bindings (`removed`), so the bound scripts still see the event.
 *
 * Thread-safe; `launch` only schedules the start (the receiver posts it to the main thread). Pure Kotlin.
 *
 * zh-CN: 决定一个 `ALARM_TRIGGER` 事件启动哪些已绑定的脚本 (3-Chime Alarm 路线图 T11, T12):
 *
 * - 首次解锁之前不启动也不记录任何内容; 结果带 `scriptSkipped` `locked`, 之后也不补启动.
 * - 否则检查该闹钟每个事件集合包含该事件类型的绑定: 最近 [capacity] 个 (`occurrence`, 事件类型, 脚本) 键中已有的计为重复, 文件已不存在的脚本被跳过
 *   (`missing`), 其余脚本交给 `launch`.
 * - action 为 `remove` 的 `change` 事件, 以及计时器的 `dismiss` 或 `silence` (计时器随之删除, T132), 随后删除绑定 (`removed`),
 *   因此已绑定的脚本仍能看到该事件.
 *
 * 线程安全; `launch` 只安排启动 (接收器把它投递到主线程). 纯 Kotlin.
 */
class AlarmTriggerDispatcher(private val capacity: Int = DEDUP_CAPACITY) {

    /**
     * What one event did; the receiver answers these counts as the ordered broadcast's result extras (T28).
     *
     * zh-CN: 一个事件的处理结果; 接收器以这些计数作为有序广播的结果 extras 应答 (T28).
     */
    data class Outcome(
        val launched: Int = 0,
        val duplicates: Int = 0,
        val missing: Int = 0,
        val removed: Int = 0,
        val scriptSkipped: String? = null,
    )

    private val seen = object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > capacity
    }

    /**
     * Handles [event] against the current [bindings] of its alarm. [exists] tells whether a script file is still there,
     * [launch] schedules one start, [removeBindings] deletes the alarm's bindings and returns how many were deleted.
     *
     * zh-CN: 以其闹钟当前的 [bindings] 处理 [event]. [exists] 判断脚本文件是否仍在, [launch] 安排一次启动, [removeBindings] 删除该闹钟的绑定并返回删除数.
     */
    fun dispatch(
        event: AlarmEvent,
        bindings: List<AlarmBinding>,
        unlocked: Boolean,
        exists: (String) -> Boolean,
        launch: (AlarmBinding) -> Unit,
        removeBindings: (String) -> Int,
        onMissing: (AlarmBinding) -> Unit = {},
    ): Outcome {
        if (!unlocked) return Outcome(scriptSkipped = AlarmContract.SCRIPT_SKIPPED_LOCKED)
        var launched = 0
        var duplicates = 0
        var missing = 0
        bindings.filter { it.alarmId == event.alarmId && event.type in it.events }.forEach { binding ->
            val key = keyOf(event, binding.script)
            val repeated = synchronized(seen) { seen.containsKey(key) }
            when {
                repeated -> duplicates++
                !exists(binding.script) -> {
                    missing++
                    onMissing(binding)
                }
                else -> {
                    val first = synchronized(seen) { seen.put(key, true) == null }
                    if (first) {
                        launch(binding)
                        launched++
                    } else {
                        duplicates++
                    }
                }
            }
        }
        val removed = if (closes(event)) removeBindings(event.alarmId) else 0
        return Outcome(launched, duplicates, missing, removed)
    }

    /**
     * Whether [event] ends what it names, so its bindings go after the scripts started: an alarm's `change` / `remove`,
     * or a timer's `dismiss` / `silence` (a timer is deleted once it closes, derived decision T132).
     *
     * zh-CN: [event] 是否结束其所指对象, 因而在启动脚本之后删除其绑定: 闹钟的 `change` / `remove`, 或计时器的 `dismiss` / `silence`
     * (计时器关闭后即被删除, 派生决定 T132).
     */
    fun closes(event: AlarmEvent): Boolean = when {
        event.type == AlarmContract.EVENT_CHANGE -> event.action == AlarmContract.CHANGE_REMOVE
        event.kind == AlarmContract.KIND_TIMER || AlarmBinding.isTimer(event.alarmId) -> event.type == AlarmContract.EVENT_DISMISS || event.type == AlarmContract.EVENT_SILENCE
        else -> false
    }

    /** How many keys are remembered now (at most [capacity]). zh-CN: 当前记住的键数 (至多 [capacity]). */
    fun rememberedKeys(): Int = synchronized(seen) { seen.size }

    companion object {

        /** Keys remembered for the repeat check (protocol "Occurrence and dedup"). zh-CN: 重复检查记住的键数. */
        const val DEDUP_CAPACITY = 512

        /** Unit separator between the key parts; none of them may contain it. zh-CN: 键各部分之间的单元分隔符; 各部分都不含它. */
        private val SEPARATOR: Char = Char(31)

        fun keyOf(event: AlarmEvent, script: String): String = buildString {
            append(event.occurrence).append(SEPARATOR).append(event.type).append(SEPARATOR).append(script)
        }
    }
}
