package org.autojs.plugin.alarm.api

import org.autojs.plugin.alarm.api.AlarmValues.putIfPresent

/**
 * Typed snapshots of the [IAlarmPlugin] answers (roadmap appendix A sections 4.5, 5.1, 6). Each converts to and from
 * the value tree of [AlarmValues]; [AlarmBundles] and [AlarmJson] carry that tree over Binder and broadcasts.
 * `fromValues` throws [IllegalArgumentException] (message encoded with [AlarmErrorCodes.INVALID_OPTIONS]) for a missing
 * required key and ignores unknown keys, so a newer writer stays readable.
 *
 * zh-CN: [IAlarmPlugin] 应答的类型化快照 (路线图附录 A 第 4.5, 5.1, 6 节). 每个快照都能与 [AlarmValues] 值树互转, [AlarmBundles] 与 [AlarmJson]
 * 负责经 Binder 与广播传输这棵树. `fromValues` 遇到必需键缺失时抛 [IllegalArgumentException] (消息以 [AlarmErrorCodes.INVALID_OPTIONS] 编码),
 * 忽略未知键, 因此较新的写方仍可被读取.
 */
data class AlarmSnapshot(
    val id: String,
    val source: String,
    val updatedBy: String,
    val createdAt: Long,
    val updatedAt: Long,
    val repeatText: String? = null,
    val nextTrigger: Long? = null,
    val skipping: Boolean = false,
    val hasBindings: Boolean = false,
    val spec: AlarmSpec = AlarmSpec(),
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmResultKeys.ID, id)
        spec.putInto(this)
        put(AlarmResultKeys.SOURCE, source)
        put(AlarmResultKeys.UPDATED_BY, updatedBy)
        put(AlarmResultKeys.CREATED_AT, createdAt)
        put(AlarmResultKeys.UPDATED_AT, updatedAt)
        putIfPresent(AlarmResultKeys.REPEAT_TEXT, repeatText)
        putIfPresent(AlarmResultKeys.NEXT_TRIGGER, nextTrigger)
        put(AlarmResultKeys.SKIPPING, skipping)
        put(AlarmResultKeys.HAS_BINDINGS, hasBindings)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = AlarmSnapshot(
            id = AlarmValues.string(values, AlarmResultKeys.ID) ?: throw AlarmValues.missing(AlarmResultKeys.ID),
            source = AlarmValues.string(values, AlarmResultKeys.SOURCE) ?: throw AlarmValues.missing(AlarmResultKeys.SOURCE),
            updatedBy = AlarmValues.string(values, AlarmResultKeys.UPDATED_BY) ?: throw AlarmValues.missing(AlarmResultKeys.UPDATED_BY),
            createdAt = AlarmValues.long(values, AlarmResultKeys.CREATED_AT) ?: throw AlarmValues.missing(AlarmResultKeys.CREATED_AT),
            updatedAt = AlarmValues.long(values, AlarmResultKeys.UPDATED_AT) ?: throw AlarmValues.missing(AlarmResultKeys.UPDATED_AT),
            repeatText = AlarmValues.string(values, AlarmResultKeys.REPEAT_TEXT),
            nextTrigger = AlarmValues.long(values, AlarmResultKeys.NEXT_TRIGGER),
            skipping = AlarmValues.boolean(values, AlarmResultKeys.SKIPPING) ?: false,
            hasBindings = AlarmValues.boolean(values, AlarmResultKeys.HAS_BINDINGS) ?: false,
            spec = AlarmSpec.fromValues(values),
        )
    }
}

/** One entry of `upcoming`. zh-CN: `upcoming` 的一项. */
data class OccurrenceSnapshot(val alarmId: String, val label: String?, val at: Long) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmResultKeys.ALARM_ID, alarmId)
        putIfPresent(AlarmResultKeys.LABEL, label)
        put(AlarmResultKeys.AT, at)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = OccurrenceSnapshot(
            alarmId = AlarmValues.string(values, AlarmResultKeys.ALARM_ID) ?: throw AlarmValues.missing(AlarmResultKeys.ALARM_ID),
            label = AlarmValues.string(values, AlarmResultKeys.LABEL),
            at = AlarmValues.long(values, AlarmResultKeys.AT) ?: throw AlarmValues.missing(AlarmResultKeys.AT),
        )
    }
}

/** One ringing (or snoozed) alarm or timer, answer of `ringing`. zh-CN: 正在响铃 (或贪睡中) 的闹钟或计时器, `ringing` 的应答项. */
data class RingingSnapshot(
    val id: String,
    val kind: String,
    val label: String?,
    val since: Long,
    val snoozed: Boolean,
    val snoozeCount: Int,
    val challenge: String? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmResultKeys.ID, id)
        put(AlarmResultKeys.KIND, kind)
        putIfPresent(AlarmResultKeys.LABEL, label)
        put(AlarmResultKeys.SINCE, since)
        put(AlarmResultKeys.SNOOZED, snoozed)
        put(AlarmResultKeys.SNOOZE_COUNT, snoozeCount)
        putIfPresent(AlarmResultKeys.CHALLENGE, challenge)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = RingingSnapshot(
            id = AlarmValues.string(values, AlarmResultKeys.ID) ?: throw AlarmValues.missing(AlarmResultKeys.ID),
            kind = AlarmValues.string(values, AlarmResultKeys.KIND) ?: throw AlarmValues.missing(AlarmResultKeys.KIND),
            label = AlarmValues.string(values, AlarmResultKeys.LABEL),
            since = AlarmValues.long(values, AlarmResultKeys.SINCE) ?: throw AlarmValues.missing(AlarmResultKeys.SINCE),
            snoozed = AlarmValues.boolean(values, AlarmResultKeys.SNOOZED) ?: false,
            snoozeCount = AlarmValues.int(values, AlarmResultKeys.SNOOZE_COUNT) ?: 0,
            challenge = AlarmValues.string(values, AlarmResultKeys.CHALLENGE),
        )
    }
}

/** Options of a timer (subset of the alarm options). zh-CN: 计时器选项 (闹钟选项的子集). */
data class TimerSpec(
    val label: String? = null,
    val sound: AlarmSound? = null,
    val vibrate: Boolean? = null,
    val vibratePattern: List<Long>? = null,
    val speak: AlarmSpeak? = null,
    val autoSilenceMinutes: Int? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().also { putInto(it) }

    internal fun putInto(map: MutableMap<String, Any?>) {
        map.putIfPresent(AlarmOptionKeys.LABEL, label)
        map.putIfPresent(AlarmOptionKeys.SOUND, sound?.toValues())
        map.putIfPresent(AlarmOptionKeys.VIBRATE, vibrate)
        map.putIfPresent(AlarmOptionKeys.VIBRATE_PATTERN, vibratePattern?.toLongArray())
        map.putIfPresent(AlarmOptionKeys.SPEAK, speak?.toValues())
        map.putIfPresent(AlarmOptionKeys.AUTO_SILENCE_MINUTES, autoSilenceMinutes)
    }

    companion object {
        /** Every option key a timer accepts besides [AlarmOptionKeys.DURATION_MILLIS]. */
        val KEYS: Set<String> = linkedSetOf(
            AlarmOptionKeys.LABEL, AlarmOptionKeys.SOUND, AlarmOptionKeys.VIBRATE, AlarmOptionKeys.VIBRATE_PATTERN,
            AlarmOptionKeys.SPEAK, AlarmOptionKeys.AUTO_SILENCE_MINUTES,
        )

        fun fromValues(values: Map<String, Any?>) = TimerSpec(
            label = AlarmValues.string(values, AlarmOptionKeys.LABEL),
            sound = AlarmValues.map(values, AlarmOptionKeys.SOUND)?.let(AlarmSound::fromValues),
            vibrate = AlarmValues.boolean(values, AlarmOptionKeys.VIBRATE),
            vibratePattern = AlarmValues.longList(values, AlarmOptionKeys.VIBRATE_PATTERN),
            speak = AlarmValues.map(values, AlarmOptionKeys.SPEAK)?.let(AlarmSpeak::fromValues),
            autoSilenceMinutes = AlarmValues.int(values, AlarmOptionKeys.AUTO_SILENCE_MINUTES),
        )
    }
}

/** A timer (feature `timers`). zh-CN: 计时器 (功能 `timers`). */
data class TimerSnapshot(
    val id: String,
    val durationMillis: Long,
    val remainingMillis: Long,
    val state: String,
    val endsAt: Long? = null,
    val spec: TimerSpec = TimerSpec(),
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmResultKeys.ID, id)
        spec.putInto(this)
        put(AlarmResultKeys.DURATION_MILLIS, durationMillis)
        put(AlarmResultKeys.REMAINING_MILLIS, remainingMillis)
        put(AlarmResultKeys.STATE, state)
        putIfPresent(AlarmResultKeys.ENDS_AT, endsAt)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = TimerSnapshot(
            id = AlarmValues.string(values, AlarmResultKeys.ID) ?: throw AlarmValues.missing(AlarmResultKeys.ID),
            durationMillis = AlarmValues.long(values, AlarmResultKeys.DURATION_MILLIS) ?: throw AlarmValues.missing(AlarmResultKeys.DURATION_MILLIS),
            remainingMillis = AlarmValues.long(values, AlarmResultKeys.REMAINING_MILLIS) ?: throw AlarmValues.missing(AlarmResultKeys.REMAINING_MILLIS),
            state = AlarmValues.string(values, AlarmResultKeys.STATE) ?: throw AlarmValues.missing(AlarmResultKeys.STATE),
            endsAt = AlarmValues.long(values, AlarmResultKeys.ENDS_AT),
            spec = TimerSpec.fromValues(values),
        )
    }
}

/** One stopwatch lap; [index] starts at 1. zh-CN: 秒表的一圈; [index] 从 1 开始. */
data class StopwatchLap(val index: Int, val lapMillis: Long, val totalMillis: Long) {

    fun toValues(): Map<String, Any?> = linkedMapOf(
        AlarmResultKeys.LAP_INDEX to index,
        AlarmResultKeys.LAP_MILLIS to lapMillis,
        AlarmResultKeys.TOTAL_MILLIS to totalMillis,
    )

    companion object {
        fun fromValues(values: Map<String, Any?>) = StopwatchLap(
            index = AlarmValues.int(values, AlarmResultKeys.LAP_INDEX) ?: throw AlarmValues.missing(AlarmResultKeys.LAP_INDEX),
            lapMillis = AlarmValues.long(values, AlarmResultKeys.LAP_MILLIS) ?: throw AlarmValues.missing(AlarmResultKeys.LAP_MILLIS),
            totalMillis = AlarmValues.long(values, AlarmResultKeys.TOTAL_MILLIS) ?: throw AlarmValues.missing(AlarmResultKeys.TOTAL_MILLIS),
        )
    }
}

/** The single stopwatch (feature `stopwatch`). zh-CN: 唯一的秒表 (功能 `stopwatch`). */
data class StopwatchSnapshot(val state: String, val elapsedMillis: Long, val laps: List<StopwatchLap> = emptyList()) {

    fun toValues(): Map<String, Any?> = linkedMapOf(
        AlarmResultKeys.STATE to state,
        AlarmResultKeys.ELAPSED_MILLIS to elapsedMillis,
        AlarmResultKeys.LAPS to laps.map { it.toValues() },
    )

    companion object {
        fun fromValues(values: Map<String, Any?>) = StopwatchSnapshot(
            state = AlarmValues.string(values, AlarmResultKeys.STATE) ?: throw AlarmValues.missing(AlarmResultKeys.STATE),
            elapsedMillis = AlarmValues.long(values, AlarmResultKeys.ELAPSED_MILLIS) ?: throw AlarmValues.missing(AlarmResultKeys.ELAPSED_MILLIS),
            laps = AlarmValues.mapList(values, AlarmResultKeys.LAPS)?.map(StopwatchLap::fromValues).orEmpty(),
        )
    }
}

/** A ringtone usable as `sound.source`. zh-CN: 可用作 `sound.source` 的铃声. */
data class RingtoneSnapshot(val uri: String, val title: String, val source: String, val isDefault: Boolean = false) {

    fun toValues(): Map<String, Any?> = linkedMapOf(
        AlarmResultKeys.URI to uri,
        AlarmResultKeys.TITLE to title,
        AlarmResultKeys.RINGTONE_SOURCE to source,
        AlarmResultKeys.IS_DEFAULT to isDefault,
    )

    companion object {
        fun fromValues(values: Map<String, Any?>) = RingtoneSnapshot(
            uri = AlarmValues.string(values, AlarmResultKeys.URI) ?: throw AlarmValues.missing(AlarmResultKeys.URI),
            title = AlarmValues.string(values, AlarmResultKeys.TITLE) ?: throw AlarmValues.missing(AlarmResultKeys.TITLE),
            source = AlarmValues.string(values, AlarmResultKeys.RINGTONE_SOURCE) ?: throw AlarmValues.missing(AlarmResultKeys.RINGTONE_SOURCE),
            isDefault = AlarmValues.boolean(values, AlarmResultKeys.IS_DEFAULT) ?: false,
        )
    }
}

/**
 * One alarm or timer event (roadmap appendix A section 5.1), delivered through [IAlarmEventCallback] and, for alarms
 * with bindings, the [AlarmPluginActions.HOST_TRIGGER] broadcast. The host gives the same value tree to live
 * listeners and, as `execArgv.alarm`, to bound scripts.
 *
 * zh-CN: 一个闹钟或计时器事件 (路线图附录 A 第 5.1 节), 经 [IAlarmEventCallback] 投递, 有绑定的闹钟另经 [AlarmPluginActions.HOST_TRIGGER] 广播投递.
 * 宿主把同一棵值树交给实时监听者, 并作为 `execArgv.alarm` 交给绑定脚本.
 */
data class AlarmEvent(
    val type: String,
    val kind: String,
    val alarmId: String,
    val occurrence: String,
    val firedAt: Long,
    val scheduledAt: Long? = null,
    val label: String? = null,
    val deadline: Long? = null,
    val snoozeCount: Int? = null,
    val by: String? = null,
    val minutes: Int? = null,
    val challenge: String? = null,
    val ringMillis: Long? = null,
    val reason: String? = null,
    val detail: String? = null,
    val action: String? = null,
    val source: String? = null,
    val scriptSkipped: String? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmEventKeys.TYPE, type)
        put(AlarmEventKeys.KIND, kind)
        put(AlarmEventKeys.ALARM_ID, alarmId)
        putIfPresent(AlarmEventKeys.LABEL, label)
        putIfPresent(AlarmEventKeys.SCHEDULED_AT, scheduledAt)
        put(AlarmEventKeys.FIRED_AT, firedAt)
        put(AlarmEventKeys.OCCURRENCE, occurrence)
        putIfPresent(AlarmEventKeys.DEADLINE, deadline)
        putIfPresent(AlarmEventKeys.SNOOZE_COUNT, snoozeCount)
        putIfPresent(AlarmEventKeys.BY, by)
        putIfPresent(AlarmEventKeys.MINUTES, minutes)
        putIfPresent(AlarmEventKeys.CHALLENGE, challenge)
        putIfPresent(AlarmEventKeys.RING_MILLIS, ringMillis)
        putIfPresent(AlarmEventKeys.REASON, reason)
        putIfPresent(AlarmEventKeys.DETAIL, detail)
        putIfPresent(AlarmEventKeys.ACTION, action)
        putIfPresent(AlarmEventKeys.SOURCE, source)
        putIfPresent(AlarmEventKeys.SCRIPT_SKIPPED, scriptSkipped)
    }

    /** The JSON document of the trigger broadcast (`eventJson`). */
    fun toJson(): String = AlarmJson.write(toValues())

    fun withScriptSkipped(value: String?): AlarmEvent = copy(scriptSkipped = value)

    companion object {

        /**
         * Reads an event; throws for a missing common field, an unknown [type] or [kind], or an occurrence longer than
         * [AlarmLimits.MAX_OCCURRENCE_CHARS].
         */
        fun fromValues(values: Map<String, Any?>): AlarmEvent {
            val type = AlarmValues.string(values, AlarmEventKeys.TYPE)?.takeIf { it in AlarmContract.EVENTS }
                ?: throw AlarmValues.missing(AlarmEventKeys.TYPE)
            val kind = AlarmValues.string(values, AlarmEventKeys.KIND)?.takeIf { it in AlarmContract.KINDS }
                ?: throw AlarmValues.missing(AlarmEventKeys.KIND)
            val occurrence = AlarmValues.string(values, AlarmEventKeys.OCCURRENCE)
                ?.takeIf { it.isNotEmpty() && it.length <= AlarmLimits.MAX_OCCURRENCE_CHARS }
                ?: throw AlarmValues.missing(AlarmEventKeys.OCCURRENCE)
            return AlarmEvent(
                type = type,
                kind = kind,
                alarmId = AlarmValues.string(values, AlarmEventKeys.ALARM_ID)?.takeIf { it.isNotEmpty() } ?: throw AlarmValues.missing(AlarmEventKeys.ALARM_ID),
                occurrence = occurrence,
                firedAt = AlarmValues.long(values, AlarmEventKeys.FIRED_AT) ?: throw AlarmValues.missing(AlarmEventKeys.FIRED_AT),
                scheduledAt = AlarmValues.long(values, AlarmEventKeys.SCHEDULED_AT),
                label = AlarmValues.string(values, AlarmEventKeys.LABEL),
                deadline = AlarmValues.long(values, AlarmEventKeys.DEADLINE),
                snoozeCount = AlarmValues.int(values, AlarmEventKeys.SNOOZE_COUNT),
                by = AlarmValues.string(values, AlarmEventKeys.BY),
                minutes = AlarmValues.int(values, AlarmEventKeys.MINUTES),
                challenge = AlarmValues.string(values, AlarmEventKeys.CHALLENGE),
                ringMillis = AlarmValues.long(values, AlarmEventKeys.RING_MILLIS),
                reason = AlarmValues.string(values, AlarmEventKeys.REASON),
                detail = AlarmValues.string(values, AlarmEventKeys.DETAIL),
                action = AlarmValues.string(values, AlarmEventKeys.ACTION),
                source = AlarmValues.string(values, AlarmEventKeys.SOURCE),
                scriptSkipped = AlarmValues.string(values, AlarmEventKeys.SCRIPT_SKIPPED),
            )
        }

        /** Reads a value tree, or null when it is not a valid event. */
        fun fromValuesOrNull(values: Map<String, Any?>?): AlarmEvent? =
            values?.let { runCatching { fromValues(it) }.getOrNull() }

        /** Parses `eventJson`, or null when it is not a valid event or longer than [AlarmLimits.MAX_EVENT_JSON_BYTES]. */
        fun fromJson(text: String?): AlarmEvent? {
            if (text == null || text.length > AlarmLimits.MAX_EVENT_JSON_BYTES) return null
            if (text.toByteArray(Charsets.UTF_8).size > AlarmLimits.MAX_EVENT_JSON_BYTES) return null
            return fromValuesOrNull(AlarmJson.parse(text))
        }
    }
}

/**
 * One row of the binding-hint table the host sends with `setBindingHints` (roadmap T12): the alarm has at least one
 * bound script, [events] is the union of the bound events and [leadSeconds] the smallest `beforeRing` lead (present
 * only when [events] contains `beforeRing`).
 *
 * zh-CN: 宿主经 `setBindingHints` 发送的绑定提示表的一行 (路线图 T12): 该闹钟至少绑定了一个脚本, [events] 是绑定事件的并集, [leadSeconds] 是
 * 最小的 `beforeRing` 提前量 (仅当 [events] 含 `beforeRing` 时存在).
 */
data class BindingHint(val alarmId: String, val events: Set<String>, val leadSeconds: Int? = null) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmOptionKeys.HINT_ALARM_ID, alarmId)
        put(AlarmOptionKeys.EVENTS, events.toList())
        putIfPresent(AlarmOptionKeys.LEAD_SECONDS, leadSeconds)
    }

    companion object {

        fun fromValues(values: Map<String, Any?>) = BindingHint(
            alarmId = AlarmValues.string(values, AlarmOptionKeys.HINT_ALARM_ID) ?: throw AlarmValues.missing(AlarmOptionKeys.HINT_ALARM_ID),
            events = AlarmValues.stringList(values, AlarmOptionKeys.EVENTS)?.filterTo(LinkedHashSet()) { it in AlarmContract.EVENTS }
                ?: throw AlarmValues.missing(AlarmOptionKeys.EVENTS),
            leadSeconds = AlarmValues.int(values, AlarmOptionKeys.LEAD_SECONDS),
        )

        /** The request of `setBindingHints`: the complete table under [AlarmOptionKeys.HINTS]. */
        fun tableToValues(hints: Collection<BindingHint>): Map<String, Any?> =
            linkedMapOf(AlarmOptionKeys.HINTS to hints.map { it.toValues() })

        fun tableFromValues(values: Map<String, Any?>): List<BindingHint> =
            AlarmValues.mapList(values, AlarmOptionKeys.HINTS)?.map(::fromValues).orEmpty()
    }
}
