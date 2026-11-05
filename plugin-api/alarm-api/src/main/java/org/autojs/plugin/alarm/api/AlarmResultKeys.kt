package org.autojs.plugin.alarm.api

/**
 * Answer keys of the [IAlarmPlugin] methods and the snapshot key families (roadmap T24). An alarm snapshot carries the
 * alarm option keys of [AlarmOptionKeys] plus the read-only keys below; [AlarmSnapshot], [TimerSnapshot],
 * [RingingSnapshot], [OccurrenceSnapshot], [StopwatchSnapshot] and [RingtoneSnapshot] are the typed views.
 *
 * zh-CN: [IAlarmPlugin] 各方法的应答键与快照键族 (路线图 T24). 闹钟快照带 [AlarmOptionKeys] 的闹钟选项键, 外加下面的只读键; [AlarmSnapshot],
 * [TimerSnapshot], [RingingSnapshot], [OccurrenceSnapshot], [StopwatchSnapshot] 与 [RingtoneSnapshot] 是它们的类型化视图.
 */
object AlarmResultKeys {

    // Answer containers.

    /** Bundle: one alarm snapshot. */
    const val ALARM = "alarm"

    /** Parcelable array list of alarm snapshots (at most [AlarmLimits.MAX_ALARMS]). */
    const val ALARMS = "alarms"

    /** Boolean: whether `removeAlarm` / `controlTimer(cancel)` removed something. */
    const val REMOVED = "removed"

    /** Parcelable array list of occurrences (at most [AlarmLimits.MAX_UPCOMING_COUNT]). */
    const val OCCURRENCES = "occurrences"

    /** Long array: trigger times of `preview` (at most [AlarmLimits.MAX_PREVIEW_COUNT]). */
    const val TIMES = "times"

    /** Parcelable array list of ringing entries. */
    const val RINGING = "ringing"

    /** Boolean: whether `dismiss` / `snooze` acted on at least one ringing alarm or timer. */
    const val HANDLED = "handled"

    /** Parcelable array list of ringtones (at most [AlarmLimits.MAX_RINGTONES]). */
    const val RINGTONES = "ringtones"

    /** Bundle: one ringtone (`importRingtone`). */
    const val RINGTONE = "ringtone"

    /** Bundle: one timer snapshot. */
    const val TIMER = "timer"

    /** Parcelable array list of timer snapshots (at most [AlarmLimits.MAX_TIMERS]). */
    const val TIMERS = "timers"

    /** Bundle: the stopwatch state. */
    const val STOPWATCH = "stopwatch"

    /** Bundle: the lap `stopwatch(lap)` recorded. */
    const val LAP = "lap"

    /** Parcelable array list of holiday regions. */
    const val REGIONS = "regions"

    /** Boolean answers of `checkDate`. */
    const val IS_HOLIDAY = "isHoliday"
    const val IS_WORKDAY = "isWorkday"

    /** Parcelable array list of holiday entries of `listHolidays`. */
    const val HOLIDAY_ENTRIES = "entries"

    /** Bundle: holiday data info ([VERSION], [DATA_SOURCE], [UPDATED_AT]). */
    const val HOLIDAY_INFO = "info"

    /** String array: hinted alarm ids the plugin does not know (answer of `setBindingHints`); the host drops their bindings. */
    const val UNKNOWN_IDS = "unknownIds"

    // Alarm snapshot (roadmap appendix A section 4.5), in addition to the AlarmOptionKeys option keys.

    const val ID = "id"
    const val SOURCE = "source"
    const val UPDATED_BY = "updatedBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val REPEAT_TEXT = "repeatText"

    /** Long: next trigger (holidays, skips and exclusions applied); absent when the alarm will not ring again. */
    const val NEXT_TRIGGER = "nextTrigger"
    const val SKIPPING = "skipping"
    const val HAS_BINDINGS = "hasBindings"

    // Occurrence.

    const val ALARM_ID = "alarmId"
    const val LABEL = "label"
    const val AT = "at"

    // Ringing.

    const val KIND = "kind"
    const val SINCE = "since"
    const val SNOOZED = "snoozed"
    const val SNOOZE_COUNT = "snoozeCount"
    const val CHALLENGE = "challenge"

    // Timer.

    const val DURATION_MILLIS = "durationMillis"
    const val REMAINING_MILLIS = "remainingMillis"
    const val STATE = "state"
    const val ENDS_AT = "endsAt"

    // Stopwatch and laps.

    const val ELAPSED_MILLIS = "elapsedMillis"
    const val LAPS = "laps"
    const val LAP_INDEX = "index"
    const val LAP_MILLIS = "lapMillis"
    const val TOTAL_MILLIS = "totalMillis"

    // Ringtone.

    const val URI = "uri"
    const val TITLE = "title"

    /** String: [AlarmContract.RINGTONE_SYSTEM] or [AlarmContract.RINGTONE_IMPORTED]. */
    const val RINGTONE_SOURCE = "source"

    /** Boolean: the system default alarm ringtone. */
    const val IS_DEFAULT = "default"

    // Holiday region, entry and info.

    const val CODE = "code"
    const val NAME = "name"
    const val FIRST_YEAR = "firstYear"
    const val LAST_YEAR = "lastYear"
    const val HAS_MAKEUP_WORKDAYS = "hasMakeupWorkdays"
    const val DATE = "date"
    const val TYPE = "type"
    const val VERSION = "version"
    const val DATA_SOURCE = "source"
}
