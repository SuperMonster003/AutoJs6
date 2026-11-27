package org.autojs.autojs.core.plugin.alarm

/**
 * Keeps the bindings of an alarm this host removed until the plugin's `change` / `remove` trigger is handled (3-Chime
 * Alarm roadmap Q14 (b), `docs/dev/alarm-plugin-protocol-v1.md` "`ALARM_TRIGGER`"). The plugin sends that broadcast
 * before `removeAlarm` answers, but it reaches [AlarmTriggerReceiver] later, so deleting the bindings on the answer kept
 * the scripts bound to `change` from seeing the removal. Now the bindings stay: the receiver deletes them when it handles
 * the event (after starting the `change` scripts), and [graceMs] after the removal a fallback deletes whatever is left
 * (the broadcast never came, for example because the plugin process was killed) and reports it, so the hint table is
 * sent again. Both paths delete through the same idempotent unbind, so whichever comes second deletes nothing. While an
 * alarm waits, a hint send that reports it in `unknownIds` (the plugin forgets a removed alarm right after its broadcast)
 * does not drop its bindings ([droppable]), and the script layer does not list them ([isWaiting]). Removals by the
 * plugin's screens, plugin tools, clock intents or another host never pass here and behave as before. Thread-safe;
 * [schedule] runs a task once after a delay (the host uses its IO scope). Pure Kotlin.
 *
 * zh-CN: 让本宿主删除的闹钟的绑定保留到插件的 `change` / `remove` 触发广播处理完毕 (3-Chime Alarm 路线图 Q14 (b)). 插件在 `removeAlarm` 应答前
 * 发出该广播, 但它较晚才到达 [AlarmTriggerReceiver], 所以在应答时删除绑定会使绑定在 `change` 上的脚本看不到这次删除. 现在绑定保留: 接收器处理该
 * 事件时 (启动 `change` 脚本之后) 删除绑定, 删除后 [graceMs] 再由兜底删除剩余的绑定 (广播没有到达, 例如插件进程被杀) 并报告, 以便重发提示表.
 * 两条路径经同一个幂等的解绑删除, 后到的一方什么也不删. 闹钟等待期间, 提示表发送时插件在 `unknownIds` 中报告它 (插件在发出广播后立即忘记已删除的
 * 闹钟), 也不删除其绑定 ([droppable]), 脚本层也不列出这些绑定 ([isWaiting]). 插件界面, 插件工具, 时钟 Intent 或其他宿主的删除不经过这里,
 * 行为不变. 线程安全; [schedule] 在延迟后运行一次任务 (宿主使用其 IO 作用域). 纯 Kotlin.
 */
class AlarmRemovalGrace(
    private val graceMs: Long = GRACE_MS,
    private val schedule: (delayMs: Long, task: () -> Unit) -> Unit,
) {

    private val waiting = HashSet<String>()

    /**
     * Called after this host's `removeAlarm` answered `removed` true. When [alarmId] still has [bindings] (> 0), marks it
     * waiting and schedules the fallback, which deletes the bindings through [drop] (answering how many it deleted) and
     * calls [onDropped] when that is more than none. Returns whether the fallback was scheduled.
     *
     * zh-CN: 在本宿主的 `removeAlarm` 应答 `removed` 为 true 后调用. [alarmId] 仍有 [bindings] (> 0) 个绑定时, 将其标为等待并安排兜底: 兜底经
     * [drop] 删除绑定 (返回删除数), 删除数大于零时调用 [onDropped]. 返回是否安排了兜底.
     */
    fun removedByHost(alarmId: String, bindings: Int, drop: (String) -> Int, onDropped: (Int) -> Unit): Boolean {
        if (bindings <= 0) return false
        synchronized(waiting) { waiting += alarmId }
        schedule(graceMs) {
            try {
                val dropped = drop(alarmId)
                if (dropped > 0) onDropped(dropped)
            } finally {
                synchronized(waiting) { waiting -= alarmId }
            }
        }
        return true
    }

    /**
     * The receiver deleted the bindings of [alarmId] for its `change` / `remove` event; the fallback then finds nothing.
     *
     * zh-CN: 接收器已为 [alarmId] 的 `change` / `remove` 事件删除其绑定; 兜底随后什么也找不到.
     */
    fun removeEventHandled(alarmId: String) {
        synchronized(waiting) { waiting -= alarmId }
    }

    /** Whether the bindings of [alarmId] wait for its remove event. zh-CN: [alarmId] 的绑定是否在等待其删除事件. */
    fun isWaiting(alarmId: String): Boolean = synchronized(waiting) { alarmId in waiting }

    /**
     * The ids of [unknown] (a hint send's `unknownIds`) whose bindings may be dropped now: all but the waiting alarms.
     *
     * zh-CN: [unknown] (提示表发送应答的 `unknownIds`) 中现在可以删除绑定的 id: 除等待中的闹钟外的全部.
     */
    fun droppable(unknown: Collection<String>): List<String> = synchronized(waiting) { unknown.filterNot { it in waiting } }

    companion object {

        /** How long the bindings of an alarm removed by this host wait for its remove event (Q14 (b)). zh-CN: 本宿主删除的闹钟的绑定等待其删除事件的时长. */
        const val GRACE_MS = 10_000L
    }
}
