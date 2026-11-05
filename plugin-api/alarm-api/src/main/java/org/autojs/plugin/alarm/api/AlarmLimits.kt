package org.autojs.plugin.alarm.api

/**
 * Ceilings and defaults of the alarm contract (roadmap appendix A section 11 and the defaults of sections 4 - 8). The
 * host checks them before a call and the plugin checks them again; the plugin's answer wins.
 *
 * zh-CN: 闹钟契约的上限与默认值 (路线图附录 A 第 11 节, 以及第 4 - 8 节的默认值). 宿主在调用前检查, 插件再检查一次; 以插件的应答为准.
 */
object AlarmLimits {

    /** Alarms in total, enabled or not. */
    const val MAX_ALARMS = 300

    /** Enabled alarms (each takes at most two `AlarmManager` slots; the system allows 500 per UID). */
    const val MAX_ENABLED_ALARMS = 200

    /** Timers running or paused at the same time. */
    const val MAX_TIMERS = 20

    /** Laps the stopwatch keeps. */
    const val MAX_STOPWATCH_LAPS = 100

    /** Scripts bound to one alarm or timer (host side, roadmap T12). */
    const val MAX_BINDINGS_PER_ALARM = 5

    /** Characters of `label`. */
    const val MAX_LABEL_CHARS = 100

    /** Characters of `speak.text`. */
    const val MAX_SPEAK_TEXT_CHARS = 500

    /** Characters of `tag`. */
    const val MAX_TAG_CHARS = 100

    /** Bytes of an imported ringtone file (20 MiB). */
    const val MAX_RINGTONE_BYTES = 20L * 1024 * 1024

    /** Entries of a `preview` answer. */
    const val MAX_PREVIEW_COUNT = 366
    const val DEFAULT_PREVIEW_COUNT = 10

    /** Entries of an `upcoming` answer. */
    const val MAX_UPCOMING_COUNT = 100
    const val DEFAULT_UPCOMING_COUNT = 1

    /** Dates of `exclude` (EXDATE) on one alarm. */
    const val MAX_EXCLUDE_DATES = 366

    /** Entries of a vibration pattern. */
    const val MAX_VIBRATE_PATTERN = 64

    /** `autoSilenceMinutes`: range and defaults (30 under a dismiss challenge, roadmap appendix A section 8). */
    const val MIN_AUTO_SILENCE_MINUTES = 1
    const val MAX_AUTO_SILENCE_MINUTES = 60
    const val DEFAULT_AUTO_SILENCE_MINUTES = 10
    const val DEFAULT_CHALLENGE_AUTO_SILENCE_MINUTES = 30

    /** `snooze`: defaults (`{ minutes: 10, max: 3 }`) and accepted ranges. */
    const val DEFAULT_SNOOZE_MINUTES = 10
    const val DEFAULT_SNOOZE_MAX = 3
    const val MIN_SNOOZE_MINUTES = 1
    const val MAX_SNOOZE_MINUTES = 60
    const val MAX_SNOOZE_MAX = 10

    /** `sound.rampSeconds`: 0 turns the ramp off. */
    const val MAX_RAMP_SECONDS = 300

    /** `sound.volume` is a fraction in this range. */
    const val MIN_VOLUME = 0.0
    const val MAX_VOLUME = 1.0

    /** `speak.repeatInterval` in seconds; 0 reads once. */
    const val MAX_SPEAK_REPEAT_INTERVAL_SECONDS = 3600

    /** `leadSeconds` of a `beforeRing` binding (roadmap appendix A section 5.3). */
    const val MIN_LEAD_SECONDS = 15
    const val MAX_LEAD_SECONDS = 300
    const val DEFAULT_LEAD_SECONDS = 60

    /** Default `deadline` of a `beforeRing` event: this long before `scheduledAt`. */
    const val BEFORE_RING_DEADLINE_MARGIN_MILLIS = 5_000L

    /** Timer duration range (1 s to 100 h). */
    const val MIN_TIMER_MILLIS = 1_000L
    const val MAX_TIMER_MILLIS = 100L * 60 * 60 * 1000

    /** A missed alarm still rings when it is found within this window (roadmap T16). */
    const val MISSED_RING_WINDOW_MILLIS = 5L * 60 * 1000

    /** Dismiss challenge parameters (roadmap appendix A section 8). */
    const val MIN_MATH_DIFFICULTY = 1
    const val MAX_MATH_DIFFICULTY = 3
    const val DEFAULT_MATH_DIFFICULTY = 2
    const val DEFAULT_MATH_COUNT = 3
    const val MAX_MATH_COUNT = 20
    const val DEFAULT_SHAKE_COUNT = 30
    const val MAX_SHAKE_COUNT = 300
    const val MAX_TYPE_TEXT_CHARS = 200

    /** Characters of an `occurrence` identifier. */
    const val MAX_OCCURRENCE_CHARS = 128

    /** Bytes of an event document carried by [AlarmPluginActions.HOST_TRIGGER] (UTF-8). */
    const val MAX_EVENT_JSON_BYTES = 16 * 1024

    /** Bytes of [AlarmContract.KEY_ERROR_MESSAGE] (UTF-8). */
    const val MAX_ERROR_MESSAGE_BYTES = 1024

    /** Ringtones listed by `listRingtones`. */
    const val MAX_RINGTONES = 500

    /** Event callbacks one plugin keeps (one per host process; more are refused with [AlarmErrorCodes.LIMIT_EXCEEDED]). */
    const val MAX_EVENT_CALLBACKS = 8
}
