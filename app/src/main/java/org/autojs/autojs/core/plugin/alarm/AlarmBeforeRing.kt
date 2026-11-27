package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmEventKeys
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys

/**
 * The host side of `beforeRing` decisions (3-Chime Alarm roadmap P8.4, appendix A 5.4, protocol "beforeRing", derived
 * decisions T207 - T209): which event a decision answers, its deadline, the call timeout left before it and the wire
 * form of `decideBeforeRing`. The deadline is the event's `deadline`, else `scheduledAt - 5 s`; a decision is only sent
 * before it, and the call is cut to the time left, so a decision the plugin could only ignore is never sent and a script
 * that misses the deadline leaves the alarm ringing as configured. Pure Kotlin.
 *
 * zh-CN: `beforeRing` 决定的宿主侧 (3-Chime Alarm 路线图 P8.4, 附录 A 5.4, 协议 "beforeRing", 派生决定 T207 - T209): 决定回应哪个事件, 其截止时间,
 * 截止前剩余的调用超时与 `decideBeforeRing` 的线上形式. 截止时间为事件的 `deadline`, 否则为 `scheduledAt - 5 s`; 决定只在截止前发送, 调用截到剩余时间,
 * 因此插件只能忽略的决定不会发出, 错过截止时间的脚本让闹钟按原设置响铃. 纯 Kotlin.
 */
object AlarmBeforeRing {

    /**
     * What a decision answers: the [occurrence] and [alarmId] of a `beforeRing` event and its [deadline] (epoch
     * milliseconds; null when the event carries neither `deadline` nor `scheduledAt`, then the host sets no cut-off).
     *
     * zh-CN: 决定所回应的对象: `beforeRing` 事件的 [occurrence] 与 [alarmId] 及其 [deadline] (纪元毫秒; 事件既无 `deadline` 也无 `scheduledAt` 时为
     * null, 此时宿主不设截止).
     */
    data class Target(val occurrence: String, val alarmId: String, val deadline: Long?)

    /** The target of [event] (plain event values), or null when it is not a `beforeRing` event with an occurrence and an alarm id. zh-CN: [event] (纯事件值) 的决定对象; 不是带 occurrence 与闹钟 id 的 `beforeRing` 事件时为 null. */
    fun targetOf(event: Map<*, *>): Target? {
        if (event[AlarmEventKeys.TYPE] != AlarmContract.EVENT_BEFORE_RING) return null
        val occurrence = (event[AlarmEventKeys.OCCURRENCE] as? String)?.takeIf { it.isNotEmpty() } ?: return null
        val alarmId = (event[AlarmEventKeys.ALARM_ID] as? String)?.takeIf { it.isNotEmpty() } ?: return null
        return Target(occurrence, alarmId, deadlineOf(event))
    }

    /** `deadline`, else `scheduledAt - 5 s`, else null. zh-CN: `deadline`, 否则 `scheduledAt - 5 s`, 否则 null. */
    fun deadlineOf(event: Map<*, *>): Long? =
        epoch(event[AlarmEventKeys.DEADLINE]) ?: epoch(event[AlarmEventKeys.SCHEDULED_AT])?.minus(AlarmLimits.BEFORE_RING_DEADLINE_MARGIN_MILLIS)

    /**
     * The timeout of a decision sent at [now]: the plain call timeout (15 s) cut to the time left before [deadline]; zero
     * or less means the deadline has passed and nothing is sent.
     *
     * zh-CN: 在 [now] 发送的决定的超时: 普通调用超时 (15 s) 截到距 [deadline] 的剩余时间; 零或负数表示已过截止时间, 不发送.
     */
    fun timeoutAt(deadline: Long?, now: Long): Long =
        if (deadline == null) AlarmContract.CALL_TIMEOUT_MS else minOf(AlarmContract.CALL_TIMEOUT_MS, deadline - now)

    /** The wire `skip` decision; a null [reason] is left out. zh-CN: 线上的 `skip` 决定; [reason] 为 null 时略去. */
    fun skip(target: Target, reason: String?): Map<String, Any?> = decision(target, AlarmContract.DECISION_SKIP).apply {
        reason?.let { put(AlarmOptionKeys.REASON, it) }
    }

    /** The wire `ring` decision; empty [overrides] are left out. zh-CN: 线上的 `ring` 决定; [overrides] 为空时略去. */
    fun ring(target: Target, overrides: Map<String, Any?>): Map<String, Any?> = decision(target, AlarmContract.DECISION_RING).apply {
        if (overrides.isNotEmpty()) put(AlarmOptionKeys.OVERRIDES, overrides)
    }

    private fun decision(target: Target, decision: String): LinkedHashMap<String, Any?> = linkedMapOf(
        AlarmOptionKeys.OCCURRENCE to target.occurrence,
        AlarmOptionKeys.ALARM_ID to target.alarmId,
        AlarmOptionKeys.DECISION to decision,
    )

    private fun epoch(value: Any?): Long? = when (value) {
        is Double -> value.takeUnless { it.isNaN() || it.isInfinite() }?.toLong()
        is Float -> value.takeUnless { it.isNaN() || it.isInfinite() }?.toLong()
        is Number -> value.toLong()
        else -> null
    }
}

/**
 * The send rule of one script runtime's decisions (T208): nothing is sent once the deadline has passed or after the
 * script's first decision for the occurrence ([AlarmDecisionLedger]); [send] hands `transmit` the call timeout left at
 * the moment of the call (it may have shrunk while a sound file was imported). A [AlarmErrorCodes.TIMEOUT] at or after
 * the deadline answers false and keeps the claim; any other failure releases it and is rethrown.
 *
 * zh-CN: 一个脚本运行时的决定发送规则 (T208): 已过截止时间或脚本对该 occurrence 已作出第一个决定 ([AlarmDecisionLedger]) 时不再发送; [send] 把调用时刻
 * 剩余的调用超时交给 `transmit` (导入声音文件期间可能已缩短). 在截止时间或之后出现的 [AlarmErrorCodes.TIMEOUT] 返回 false 并保留占用; 其他失败释放占用并重新抛出.
 */
class AlarmDecisionSender(
    private val now: () -> Long = System::currentTimeMillis,
    private val ledger: AlarmDecisionLedger = AlarmDecisionLedger(),
) {

    /**
     * Sends the decision for [target] through [transmit] (which gets the timeout left and answers whether it sent); false
     * when nothing was sent.
     *
     * zh-CN: 经 [transmit] (得到剩余超时, 返回是否已发送) 发送对 [target] 的决定; 没有发送时为 false.
     */
    fun send(target: AlarmBeforeRing.Target, transmit: (timeoutLeft: () -> Long) -> Boolean): Boolean {
        if (AlarmBeforeRing.timeoutAt(target.deadline, now()) <= 0) return false
        if (!ledger.claim(target.occurrence)) return false
        return try {
            transmit { AlarmBeforeRing.timeoutAt(target.deadline, now()) }
        } catch (t: Throwable) {
            val deadline = target.deadline
            if (t is AlarmPluginException && t.code == AlarmErrorCodes.TIMEOUT && deadline != null && now() >= deadline) return false
            ledger.release(target.occurrence)
            throw t
        }
    }
}

/**
 * The occurrences one script runtime has decided (T208): the first `skip` / `ring` for an occurrence claims it and later
 * ones are not sent; a send that fails before the deadline releases the claim so the script may try again. Keeps the
 * newest [capacity] occurrences.
 *
 * zh-CN: 一个脚本运行时已作出决定的 occurrence (T208): 对某个 occurrence 的第一次 `skip` / `ring` 占用它, 之后的不再发送; 在截止前发送失败时释放占用,
 * 以便脚本重试. 保留最新的 [capacity] 个 occurrence.
 */
class AlarmDecisionLedger(private val capacity: Int = DEFAULT_CAPACITY) {

    private val claimed = LinkedHashSet<String>()

    /** True for the first claim of [occurrence]. zh-CN: 对 [occurrence] 的第一次占用时为 true. */
    @Synchronized
    fun claim(occurrence: String): Boolean {
        if (!claimed.add(occurrence)) return false
        if (claimed.size > capacity) claimed.iterator().run { next(); remove() }
        return true
    }

    /** Releases [occurrence] after a failed send. zh-CN: 发送失败后释放 [occurrence]. */
    @Synchronized
    fun release(occurrence: String) {
        claimed.remove(occurrence)
    }

    companion object {

        const val DEFAULT_CAPACITY = 64
    }
}
