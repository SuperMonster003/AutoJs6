package org.autojs.plugin.alarm.api

/**
 * Request keys of the [IAlarmPlugin] methods (roadmap T24). Alarm options travel in the host-normalized form: `time`
 * as [HOUR] / [MINUTE] / [SECOND], `date` as `YYYY-MM-DD`, `at` as epoch milliseconds, `repeat` always as a normalized
 * RRULE string without the `RRULE:` prefix, groups (`sound`, `speak`, `snooze`, `dismiss`, `holidays`) as nested
 * Bundles. [AlarmSpec] is the typed view of the same keys.
 *
 * zh-CN: [IAlarmPlugin] 各方法的请求键 (路线图 T24). 闹钟选项以宿主规范化后的形态传输: `time` 拆为 [HOUR] / [MINUTE] / [SECOND], `date` 为
 * `YYYY-MM-DD`, `at` 为 epoch 毫秒, `repeat` 一律为不带 `RRULE:` 前缀的规范化 RRULE 字符串, 分组 (`sound`, `speak`, `snooze`, `dismiss`,
 * `holidays`) 为嵌套 Bundle. [AlarmSpec] 是这些键的类型化视图.
 */
object AlarmOptionKeys {

    // Addressing.

    /** String: alarm or timer id (roadmap D24). Optional for `dismiss` / `snooze` (absent means every ringing one). */
    const val ID = "id"

    /** Bundle: the patch of `updateAlarm`, keyed like the alarm options; see the protocol document for clearing. */
    const val PATCH = "patch"

    /** Bundle: the alarm options of `preview`. */
    const val OPTIONS = "options"

    /** Bundle: an alarm filter ([FILTER_SOURCES], [FILTER_TAG], [FILTER_ENABLED], [FILTER_LABEL]) of `listAlarms` / `upcoming`. */
    const val FILTER = "filter"

    /** Int: entry count of `upcoming` / `preview`. */
    const val COUNT = "count"

    // Alarm options (roadmap appendix A section 4.2).

    const val HOUR = "hour"
    const val MINUTE = "minute"
    const val SECOND = "second"

    /** String `YYYY-MM-DD`: date of a one-shot alarm, or DTSTART of a recurrence. */
    const val DATE = "date"

    /** Long: absolute epoch milliseconds of a one-shot alarm; exclusive with [HOUR] / [MINUTE]. */
    const val AT = "at"

    /** String: normalized RRULE without the `RRULE:` prefix; absent means one-shot. */
    const val REPEAT = "repeat"

    /** String array of `YYYY-MM-DD`: excluded dates (EXDATE). */
    const val EXCLUDE = "exclude"

    /** String: IANA time zone id; absent follows the device. */
    const val TIME_ZONE = "timeZone"

    /** Bundle: holiday filter ([HOLIDAY_REGION], [HOLIDAY_MODE]); feature `holidays`. */
    const val HOLIDAYS = "holidays"
    const val HOLIDAY_REGION = "region"
    const val HOLIDAY_MODE = "mode"

    const val LABEL = "label"
    const val ENABLED = "enabled"
    const val TAG = "tag"

    /** Bundle: [SOUND_SOURCE] (`default`, `silent` or a ringtone uri), [SOUND_VOLUME] (Double 0 - 1), [SOUND_RAMP_SECONDS] (Int). */
    const val SOUND = "sound"
    const val SOUND_SOURCE = "source"
    const val SOUND_VOLUME = "volume"
    const val SOUND_RAMP_SECONDS = "rampSeconds"

    /** Boolean: vibrate with the default pattern. */
    const val VIBRATE = "vibrate"

    /** Long array: custom pattern (wait, vibrate, wait, vibrate, ...); implies [VIBRATE]. */
    const val VIBRATE_PATTERN = "vibratePattern"

    /** Bundle: text to speak while ringing. */
    const val SPEAK = "speak"
    const val SPEAK_TEXT = "text"
    const val SPEAK_ENGINE = "engine"
    const val SPEAK_LANGUAGE = "language"
    const val SPEAK_RATE = "rate"
    const val SPEAK_PITCH = "pitch"
    const val SPEAK_MODE = "mode"
    const val SPEAK_REPEAT_INTERVAL = "repeatInterval"

    /** Bundle: [SNOOZE_ENABLED] (false for `snooze: false`), [SNOOZE_MINUTES], [SNOOZE_MAX]. */
    const val SNOOZE = "snooze"
    const val SNOOZE_ENABLED = "enabled"
    const val SNOOZE_MINUTES = "minutes"
    const val SNOOZE_MAX = "max"

    const val AUTO_SILENCE_MINUTES = "autoSilenceMinutes"

    /** Bundle: dismiss challenge (feature `challenges`), flattened from `dismiss.math` / `shake` / `type` / `script`. */
    const val DISMISS = "dismiss"
    const val CHALLENGE = "challenge"
    const val MATH_DIFFICULTY = "mathDifficulty"
    const val MATH_COUNT = "mathCount"
    const val SHAKE_COUNT = "shakeCount"
    const val TYPE_TEXT = "typeText"
    const val SCRIPT_FALLBACK = "scriptFallback"
    const val ALLOW_SNOOZE = "allowSnooze"

    // Filter (roadmap appendix A section 4.5). A RegExp label filter is applied by the host after the answer.

    const val FILTER_SOURCES = "sources"
    const val FILTER_TAG = "tag"
    const val FILTER_ENABLED = "enabled"

    /** String: exact label match. */
    const val FILTER_LABEL = "label"

    // Ringing control.

    /** Int: snooze minutes of `snooze`; absent uses the alarm's own setting. */
    const val MINUTES = "minutes"

    // Ringtones.

    /** String: display name of an imported ringtone file (the file name the script gave). */
    const val DISPLAY_NAME = "displayName"

    /** String, optional: MIME type the host detected. */
    const val MIME_TYPE = "mimeType"

    // Events and bindings (roadmap T12, T13).

    /** String array: event names ([AlarmContract.EVENTS]) of a callback registration or a binding hint. */
    const val EVENTS = "events"

    /** Parcelable array list of Bundles ([HINT_ALARM_ID], [EVENTS], [LEAD_SECONDS]): the complete hint table of `setBindingHints`. */
    const val HINTS = "hints"
    const val HINT_ALARM_ID = "alarmId"

    /** Int: `beforeRing` lead of a binding hint (seconds). */
    const val LEAD_SECONDS = "leadSeconds"

    // beforeRing decisions (feature `beforeRing`).

    const val OCCURRENCE = "occurrence"
    const val ALARM_ID = "alarmId"

    /** String: [AlarmContract.DECISION_SKIP] or [AlarmContract.DECISION_RING]. */
    const val DECISION = "decision"

    /** String: free-form reason of a skip decision (at most [AlarmLimits.MAX_LABEL_CHARS] characters). */
    const val REASON = "reason"

    /** Bundle: overrides of a ring decision, limited to [AlarmContract.BEFORE_RING_OVERRIDE_KEYS]. */
    const val OVERRIDES = "overrides"

    // Timers and stopwatch (features `timers`, `stopwatch`).

    /** Long: timer duration of `startTimer`. */
    const val DURATION_MILLIS = "durationMillis"

    /** String: control action ([AlarmContract.TIMER_ACTIONS] or [AlarmContract.STOPWATCH_ACTIONS]). */
    const val ACTION = "action"

    /** Long: time to add with [AlarmContract.TIMER_ACTION_ADD_TIME] (may be negative). */
    const val MILLIS = "millis"

    // Holidays (feature `holidays`).

    /** String: ISO 3166-1 alpha-2 code, optionally with a subdivision (`US-CA`); absent uses the plugin's default region. */
    const val REGION = "region"
    const val YEAR = "year"
}
