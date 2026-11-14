package org.autojs.autojs.core.plugin.alarm

import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmEvent

/**
 * Counts the bound scripts that the `ring` of a `script` dismiss challenge started, so the host can answer the plugin's
 * `scriptStatus` poll (3-Chime Alarm roadmap P9.2, `docs/dev/alarm-plugin-protocol-v1.md` "Script challenge status").
 * While a round of a `script` challenge rings, the plugin polls every host it handed the `ring` to; once no started
 * script is left running and the alarm still rings, it falls back to the challenge of `dismiss.script.fallback`.
 *
 * - A round is the `occurrence` of a `ring` event whose `challenge` is `script`. Later `ring` events of the same
 *   occurrence (the plugin resends it after its process restarted) add to the same round.
 * - `running` counts the starts handed to the main thread and not yet tried, plus the started executions that have not
 *   ended; `started` counts the executions that started (ended ones included); `failed` counts the starts that failed
 *   and the bound scripts that were already gone (`missing` of the `ring` answer).
 * - An execution ends when the global execution listener hears `onSuccess` or `onException` (a stopped script included).
 *   Only execution ids are kept, never an execution.
 * - The [capacity] most recent rounds are kept; an evicted or unknown round answers `tracked` false.
 *
 * Thread-safe (the `ring` arrives on an io thread, starts and polls on the main thread, endings on script threads).
 * Pure Kotlin.
 *
 * zh-CN: 统计 `script` 关闭挑战的一次 `ring` 启动的绑定脚本, 供宿主应答插件的 `scriptStatus` 轮询 (3-Chime Alarm 路线图 P9.2,
 * `docs/dev/alarm-plugin-protocol-v1.md` "Script challenge status"). `script` 挑战的一轮响铃期间, 插件轮询它投递过 `ring` 的每个宿主;
 * 已启动的脚本都已结束而闹钟仍在响时, 退回 `dismiss.script.fallback` 的挑战.
 *
 * - 一轮是 `challenge` 为 `script` 的 `ring` 事件的 `occurrence`. 同一 occurrence 之后的 `ring` 事件 (插件进程重启后重发) 计入同一轮.
 * - `running` 计已投递到主线程尚未尝试的启动, 加上已启动未结束的执行; `started` 计已启动的执行 (含已结束的); `failed` 计启动失败的,
 *   以及已经不存在的绑定脚本 (`ring` 应答的 `missing`).
 * - 全局执行监听收到 `onSuccess` 或 `onException` 时执行即结束 (被停止的脚本也算). 只保存执行 id, 不保存执行对象.
 * - 保留最近 [capacity] 轮; 已淘汰或未知的轮次应答 `tracked` false.
 *
 * 线程安全 (`ring` 在 io 线程到达, 启动与轮询在主线程, 结束在脚本线程). 纯 Kotlin.
 */
class AlarmScriptChallengeTracker(private val capacity: Int = CAPACITY) {

    /**
     * The answer to one `scriptStatus` poll; [UNTRACKED] for an unknown round.
     *
     * zh-CN: 对一次 `scriptStatus` 轮询的应答; 未知轮次为 [UNTRACKED].
     */
    data class Status(val tracked: Boolean, val running: Int, val started: Int, val failed: Int) {
        companion object {
            val UNTRACKED = Status(tracked = false, running = 0, started = 0, failed = 0)
        }
    }

    /**
     * A [status] and whether it differs from the previous answer for the same round (the receiver logs changes only).
     *
     * zh-CN: 一个 [status], 以及它是否与同一轮上次的应答不同 (接收器只记录变化).
     */
    data class Answer(val status: Status, val changed: Boolean)

    private class Round(val alarmId: String) {
        var pending = 0
        var started = 0
        var failed = 0
        val running = LinkedHashSet<Int>()
        var answered: Status? = null

        fun status() = Status(tracked = true, running = pending + running.size, started = started, failed = failed)
    }

    private val rounds = object : LinkedHashMap<String, Round>(16, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Round>?): Boolean = size > capacity
    }

    /** Executions that ended before their start was recorded (a script that ends at once). zh-CN: 启动尚未记录就已结束的执行 (立即结束的脚本). */
    private val endedEarly = LinkedHashSet<Int>()

    /**
     * Opens the round of [event], or keeps the open one of its occurrence; false (nothing kept) unless [event] is a `ring`
     * whose `challenge` is `script`.
     *
     * zh-CN: 打开 [event] 的轮次, 或保留其 occurrence 已打开的轮次; 除非 [event] 是 `challenge` 为 `script` 的 `ring`, 否则返回 false (不保存任何内容).
     */
    @Synchronized
    fun open(event: AlarmEvent): Boolean {
        if (!tracks(event)) return false
        rounds.getOrPut(event.occurrence) { Round(event.alarmId) }
        return true
    }

    /**
     * Records that one start of [occurrence] was handed to the main thread; call before posting it.
     *
     * zh-CN: 记录 [occurrence] 的一次启动已投递到主线程; 在投递之前调用.
     */
    @Synchronized
    fun expect(occurrence: String) {
        rounds[occurrence]?.let { it.pending++ }
    }

    /**
     * Records the result of one expected start of [occurrence]: [executionId] null when it failed, else the id of the
     * started execution, [finished] true when that execution has already ended.
     *
     * zh-CN: 记录 [occurrence] 一次预期启动的结果: 失败时 [executionId] 为 null, 否则为已启动执行的 id; 该执行已经结束时 [finished] 为 true.
     */
    @Synchronized
    fun launched(occurrence: String, executionId: Int?, finished: Boolean = false) {
        val round = rounds[occurrence]
        val endedAlready = executionId != null && endedEarly.remove(executionId)
        if (round == null) return
        if (round.pending > 0) round.pending--
        when {
            executionId == null -> round.failed++
            else -> {
                round.started++
                if (!finished && !endedAlready) round.running += executionId
            }
        }
    }

    /**
     * Adds the [missing] bound scripts of the `ring` answer to the failed starts of [occurrence].
     *
     * zh-CN: 把 `ring` 应答里 [missing] 个已不存在的绑定脚本计入 [occurrence] 的失败启动.
     */
    @Synchronized
    fun missing(occurrence: String, missing: Int) {
        if (missing > 0) rounds[occurrence]?.let { it.failed += missing }
    }

    /**
     * Records that the execution [executionId] ended (any script of the process; unknown ids are ignored, or kept for a
     * moment while a start is still pending).
     *
     * zh-CN: 记录执行 [executionId] 已结束 (进程内的任意脚本; 未知 id 被忽略, 或在仍有启动待定时暂存片刻).
     */
    @Synchronized
    fun ended(executionId: Int) {
        if (rounds.values.any { it.running.remove(executionId) }) return
        if (rounds.values.any { it.pending > 0 }) {
            endedEarly += executionId
            if (endedEarly.size > ENDED_EARLY_CAPACITY) endedEarly.remove(endedEarly.first())
        }
    }

    /**
     * Answers a `scriptStatus` poll for [occurrence]; a round of another alarm than [alarmId] (when given) counts as unknown.
     *
     * zh-CN: 应答 [occurrence] 的 `scriptStatus` 轮询; 给出 [alarmId] 而轮次属于其他闹钟时按未知处理.
     */
    @Synchronized
    fun answer(occurrence: String?, alarmId: String?): Answer {
        val round = occurrence?.let { rounds[it] }?.takeIf { alarmId == null || it.alarmId == alarmId }
            ?: return Answer(Status.UNTRACKED, changed = false)
        val status = round.status()
        val changed = status != round.answered
        round.answered = status
        return Answer(status, changed)
    }

    /** The round of [occurrence] without counting as an answer, for tests and logs. zh-CN: [occurrence] 的轮次, 不算作应答, 供测试与日志使用. */
    @Synchronized
    fun status(occurrence: String): Status = rounds[occurrence]?.status() ?: Status.UNTRACKED

    /** How many rounds are kept now (at most [capacity]). zh-CN: 当前保留的轮数 (至多 [capacity]). */
    @Synchronized
    fun rounds(): Int = rounds.size

    companion object {

        /** Rounds kept for the poll; a round rings for at most 60 minutes. zh-CN: 为轮询保留的轮数; 一轮最多响 60 分钟. */
        const val CAPACITY = 64

        private const val ENDED_EARLY_CAPACITY = 32

        /** The `request` value of the poll (a literal, not a contract constant: T25). zh-CN: 轮询的 `request` 值 (字面量, 不是契约常量: T25). */
        const val REQUEST_SCRIPT_STATUS = "scriptStatus"

        /** Result extras of the poll. zh-CN: 轮询的结果 extras. */
        const val RESULT_TRACKED = "tracked"
        const val RESULT_RUNNING = "running"
        const val RESULT_STARTED = "started"
        const val RESULT_FAILED = "failed"

        /** Whether [event] opens a round: a `ring` whose `challenge` is `script`. zh-CN: [event] 是否打开一轮: `challenge` 为 `script` 的 `ring`. */
        fun tracks(event: AlarmEvent): Boolean = event.type == AlarmContract.EVENT_RING && event.challenge == AlarmContract.CHALLENGE_SCRIPT
    }
}
