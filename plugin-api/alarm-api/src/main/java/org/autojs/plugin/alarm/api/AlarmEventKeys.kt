package org.autojs.plugin.alarm.api

/**
 * Keys of an alarm event (roadmap appendix A section 5.1), shared by the [IAlarmEventCallback] Bundle and the JSON
 * document of the [AlarmPluginActions.HOST_TRIGGER] broadcast, plus the broadcast extras (`EXTRA_*`) and the result
 * extras the host answers with (`RESULT_*`). [AlarmEvent] is the typed view.
 *
 * zh-CN: 闹钟事件的键 (路线图附录 A 第 5.1 节), [IAlarmEventCallback] 的 Bundle 与 [AlarmPluginActions.HOST_TRIGGER] 广播的 JSON 文档共用,
 * 外加广播的 extras (`EXTRA_*`) 与宿主应答的结果 extras (`RESULT_*`). [AlarmEvent] 是类型化视图.
 */
object AlarmEventKeys {

    // Common fields of every event.

    /** String: one of [AlarmContract.EVENTS]. */
    const val TYPE = "type"

    /** String: [AlarmContract.KIND_ALARM] or [AlarmContract.KIND_TIMER]. */
    const val KIND = "kind"

    /** String: alarm id, or the timer id for timer events. */
    const val ALARM_ID = "alarmId"
    const val LABEL = "label"

    /** Long: the time this instance was due (for a timer, its end time); absent on `change` events. */
    const val SCHEDULED_AT = "scheduledAt"

    /** Long: the time the plugin produced the event. */
    const val FIRED_AT = "firedAt"

    /**
     * String: opaque identifier of one ringing round (at most [AlarmLimits.MAX_OCCURRENCE_CHARS] characters), chosen by
     * the plugin. `beforeRing`, `skip`, `miss` and the first `ring` of a scheduled instance share one value; a `ring`
     * after a snooze starts a new round with a new value (roadmap P5.5: a ring after a snooze is a new occurrence); `snooze`, `dismiss` and `silence` carry the value of the round they end; a `change` event carries
     * a value of its own. The host starts each bound script at most once per (occurrence, event, script).
     */
    const val OCCURRENCE = "occurrence"

    // Event-specific fields.

    /** Long (`beforeRing`): decisions arriving later are ignored. */
    const val DEADLINE = "deadline"

    /** Int (`ring`, `snooze`): snoozes so far in this instance. */
    const val SNOOZE_COUNT = "snoozeCount"

    /** String (`snooze`, `dismiss`): one of [AlarmContract.BY_VALUES]. */
    const val BY = "by"

    /** Int (`snooze`): snooze minutes. */
    const val MINUTES = "minutes"

    /** String (`dismiss`): the challenge passed, or absent. */
    const val CHALLENGE = "challenge"

    /** Long (`silence`): how long it rang. */
    const val RING_MILLIS = "ringMillis"

    /** String (`miss`, `skip`): one of [AlarmContract.MISS_REASONS] or [AlarmContract.SKIP_REASONS]. */
    const val REASON = "reason"

    /** String (`skip` with reason `script`): the script's free-form reason. */
    const val DETAIL = "detail"

    /** String (`change`): one of [AlarmContract.CHANGE_ACTIONS]. */
    const val ACTION = "action"

    /** String (`change`): one of [AlarmContract.SOURCES]. */
    const val SOURCE = "source"

    /** String, optional: why bound scripts were not started ([AlarmContract.SCRIPT_SKIPPED_VALUES]). */
    const val SCRIPT_SKIPPED = "scriptSkipped"

    // Extras of the AlarmPluginActions.HOST_TRIGGER broadcast.

    /** Int: [AlarmContract.CONTRACT_VERSION] of the sender. */
    const val EXTRA_CONTRACT_VERSION = AlarmContract.KEY_CONTRACT_VERSION

    /** String: [AlarmContract.REQUEST_EVENT] (default) or [AlarmContract.REQUEST_UNBIND]. */
    const val EXTRA_REQUEST = "request"

    /** String: the event as a JSON document ([AlarmEvent.toJson]); request `event` only. */
    const val EXTRA_EVENT_JSON = "eventJson"

    /** String: the event's [OCCURRENCE], repeated so the host can drop duplicates before parsing. */
    const val EXTRA_OCCURRENCE = "occurrence"

    /** String: the alarm whose bindings the user removed; request `unbind` only. */
    const val EXTRA_ALARM_ID = "alarmId"

    // Result extras of the ordered broadcast (result code Activity.RESULT_OK when the host handled it).

    /** Int: scripts the host started for this event. */
    const val RESULT_LAUNCHED = "launched"

    /** Int: bound scripts skipped because the same (occurrence, event, script) was already started. */
    const val RESULT_DUPLICATES = "duplicates"

    /** Int: bound scripts skipped because their file no longer exists. */
    const val RESULT_MISSING = "missing"

    /** String, optional: [AlarmContract.SCRIPT_SKIPPED_LOCKED] when the host could not run scripts at all. */
    const val RESULT_SCRIPT_SKIPPED = "scriptSkipped"

    /** Int: bindings the host removed (request `unbind`, or a `change` event with action `remove`). */
    const val RESULT_REMOVED = "removed"
}
