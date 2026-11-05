package org.autojs.plugin.alarm.api

import org.autojs.plugin.alarm.api.AlarmValues.putIfPresent

/**
 * Typed view of the alarm options in their wire form (roadmap appendix A section 4.2, keys of [AlarmOptionKeys]).
 * Absent fields stay null and are omitted from [toValues]; the plugin applies its defaults. The host normalizes script
 * input into this form (roadmap P1.4); the plugin validates it again against [AlarmLimits].
 *
 * zh-CN: 闹钟选项的线上形态的类型化视图 (路线图附录 A 第 4.2 节, 键见 [AlarmOptionKeys]). 缺省字段为 null, [toValues] 中省略; 默认值由插件填.
 * 宿主把脚本输入规范化为此形态 (路线图 P1.4); 插件再按 [AlarmLimits] 校验一次.
 */
data class AlarmSpec(
    val time: AlarmTime? = null,
    val date: String? = null,
    val at: Long? = null,
    val repeat: String? = null,
    val exclude: List<String>? = null,
    val timeZone: String? = null,
    val holidays: AlarmHolidayFilter? = null,
    val label: String? = null,
    val enabled: Boolean? = null,
    val tag: String? = null,
    val sound: AlarmSound? = null,
    val vibrate: Boolean? = null,
    val vibratePattern: List<Long>? = null,
    val speak: AlarmSpeak? = null,
    val snooze: AlarmSnooze? = null,
    val autoSilenceMinutes: Int? = null,
    val dismiss: AlarmDismiss? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().also { putInto(it) }

    internal fun putInto(map: MutableMap<String, Any?>) {
        time?.let {
            map[AlarmOptionKeys.HOUR] = it.hour
            map[AlarmOptionKeys.MINUTE] = it.minute
            map[AlarmOptionKeys.SECOND] = it.second
        }
        map.putIfPresent(AlarmOptionKeys.DATE, date)
        map.putIfPresent(AlarmOptionKeys.AT, at)
        map.putIfPresent(AlarmOptionKeys.REPEAT, repeat)
        map.putIfPresent(AlarmOptionKeys.EXCLUDE, exclude)
        map.putIfPresent(AlarmOptionKeys.TIME_ZONE, timeZone)
        map.putIfPresent(AlarmOptionKeys.HOLIDAYS, holidays?.toValues())
        map.putIfPresent(AlarmOptionKeys.LABEL, label)
        map.putIfPresent(AlarmOptionKeys.ENABLED, enabled)
        map.putIfPresent(AlarmOptionKeys.TAG, tag)
        map.putIfPresent(AlarmOptionKeys.SOUND, sound?.toValues())
        map.putIfPresent(AlarmOptionKeys.VIBRATE, vibrate)
        map.putIfPresent(AlarmOptionKeys.VIBRATE_PATTERN, vibratePattern?.toLongArray())
        map.putIfPresent(AlarmOptionKeys.SPEAK, speak?.toValues())
        map.putIfPresent(AlarmOptionKeys.SNOOZE, snooze?.toValues())
        map.putIfPresent(AlarmOptionKeys.AUTO_SILENCE_MINUTES, autoSilenceMinutes)
        map.putIfPresent(AlarmOptionKeys.DISMISS, dismiss?.toValues())
    }

    companion object {

        /** Every key the alarm options may use at the top level of a request or snapshot. */
        val KEYS: Set<String> = linkedSetOf(
            AlarmOptionKeys.HOUR, AlarmOptionKeys.MINUTE, AlarmOptionKeys.SECOND, AlarmOptionKeys.DATE, AlarmOptionKeys.AT,
            AlarmOptionKeys.REPEAT, AlarmOptionKeys.EXCLUDE, AlarmOptionKeys.TIME_ZONE, AlarmOptionKeys.HOLIDAYS,
            AlarmOptionKeys.LABEL, AlarmOptionKeys.ENABLED, AlarmOptionKeys.TAG, AlarmOptionKeys.SOUND, AlarmOptionKeys.VIBRATE,
            AlarmOptionKeys.VIBRATE_PATTERN, AlarmOptionKeys.SPEAK, AlarmOptionKeys.SNOOZE, AlarmOptionKeys.AUTO_SILENCE_MINUTES,
            AlarmOptionKeys.DISMISS,
        )

        fun fromValues(values: Map<String, Any?>): AlarmSpec {
            val hour = AlarmValues.int(values, AlarmOptionKeys.HOUR)
            val minute = AlarmValues.int(values, AlarmOptionKeys.MINUTE)
            return AlarmSpec(
                time = if (hour != null && minute != null) AlarmTime(hour, minute, AlarmValues.int(values, AlarmOptionKeys.SECOND) ?: 0) else null,
                date = AlarmValues.string(values, AlarmOptionKeys.DATE),
                at = AlarmValues.long(values, AlarmOptionKeys.AT),
                repeat = AlarmValues.string(values, AlarmOptionKeys.REPEAT),
                exclude = AlarmValues.stringList(values, AlarmOptionKeys.EXCLUDE),
                timeZone = AlarmValues.string(values, AlarmOptionKeys.TIME_ZONE),
                holidays = AlarmValues.map(values, AlarmOptionKeys.HOLIDAYS)?.let(AlarmHolidayFilter::fromValues),
                label = AlarmValues.string(values, AlarmOptionKeys.LABEL),
                enabled = AlarmValues.boolean(values, AlarmOptionKeys.ENABLED),
                tag = AlarmValues.string(values, AlarmOptionKeys.TAG),
                sound = AlarmValues.map(values, AlarmOptionKeys.SOUND)?.let(AlarmSound::fromValues),
                vibrate = AlarmValues.boolean(values, AlarmOptionKeys.VIBRATE),
                vibratePattern = AlarmValues.longList(values, AlarmOptionKeys.VIBRATE_PATTERN),
                speak = AlarmValues.map(values, AlarmOptionKeys.SPEAK)?.let(AlarmSpeak::fromValues),
                snooze = AlarmValues.map(values, AlarmOptionKeys.SNOOZE)?.let(AlarmSnooze::fromValues),
                autoSilenceMinutes = AlarmValues.int(values, AlarmOptionKeys.AUTO_SILENCE_MINUTES),
                dismiss = AlarmValues.map(values, AlarmOptionKeys.DISMISS)?.let(AlarmDismiss::fromValues),
            )
        }
    }
}

/** Wall-clock time of an alarm. zh-CN: 闹钟的墙上时间. */
data class AlarmTime(val hour: Int, val minute: Int, val second: Int = 0)

/** Holiday filter (feature `holidays`); a null region uses the plugin's default region. zh-CN: 节假日过滤; region 为 null 时用插件默认地区. */
data class AlarmHolidayFilter(val region: String?, val mode: String) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        putIfPresent(AlarmOptionKeys.HOLIDAY_REGION, region)
        put(AlarmOptionKeys.HOLIDAY_MODE, mode)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = AlarmHolidayFilter(
            region = AlarmValues.string(values, AlarmOptionKeys.HOLIDAY_REGION),
            mode = AlarmValues.string(values, AlarmOptionKeys.HOLIDAY_MODE) ?: throw AlarmValues.missing(AlarmOptionKeys.HOLIDAY_MODE),
        )
    }
}

/** Sound of a ringing alarm or timer. zh-CN: 闹钟或计时器响铃的声音. */
data class AlarmSound(val source: String? = null, val volume: Double? = null, val rampSeconds: Int? = null) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        putIfPresent(AlarmOptionKeys.SOUND_SOURCE, source)
        putIfPresent(AlarmOptionKeys.SOUND_VOLUME, volume)
        putIfPresent(AlarmOptionKeys.SOUND_RAMP_SECONDS, rampSeconds)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = AlarmSound(
            source = AlarmValues.string(values, AlarmOptionKeys.SOUND_SOURCE),
            volume = AlarmValues.double(values, AlarmOptionKeys.SOUND_VOLUME),
            rampSeconds = AlarmValues.int(values, AlarmOptionKeys.SOUND_RAMP_SECONDS),
        )
    }
}

/** Text to speak while ringing. zh-CN: 响铃时朗读的文字. */
data class AlarmSpeak(
    val text: String,
    val engine: String? = null,
    val language: String? = null,
    val rate: Double? = null,
    val pitch: Double? = null,
    val mode: String? = null,
    val repeatInterval: Int? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmOptionKeys.SPEAK_TEXT, text)
        putIfPresent(AlarmOptionKeys.SPEAK_ENGINE, engine)
        putIfPresent(AlarmOptionKeys.SPEAK_LANGUAGE, language)
        putIfPresent(AlarmOptionKeys.SPEAK_RATE, rate)
        putIfPresent(AlarmOptionKeys.SPEAK_PITCH, pitch)
        putIfPresent(AlarmOptionKeys.SPEAK_MODE, mode)
        putIfPresent(AlarmOptionKeys.SPEAK_REPEAT_INTERVAL, repeatInterval)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = AlarmSpeak(
            text = AlarmValues.string(values, AlarmOptionKeys.SPEAK_TEXT) ?: throw AlarmValues.missing(AlarmOptionKeys.SPEAK_TEXT),
            engine = AlarmValues.string(values, AlarmOptionKeys.SPEAK_ENGINE),
            language = AlarmValues.string(values, AlarmOptionKeys.SPEAK_LANGUAGE),
            rate = AlarmValues.double(values, AlarmOptionKeys.SPEAK_RATE),
            pitch = AlarmValues.double(values, AlarmOptionKeys.SPEAK_PITCH),
            mode = AlarmValues.string(values, AlarmOptionKeys.SPEAK_MODE),
            repeatInterval = AlarmValues.int(values, AlarmOptionKeys.SPEAK_REPEAT_INTERVAL),
        )
    }
}

/** Snooze policy; `enabled = false` is the script's `snooze: false`. zh-CN: 贪睡策略; `enabled = false` 即脚本的 `snooze: false`. */
data class AlarmSnooze(val enabled: Boolean = true, val minutes: Int? = null, val max: Int? = null) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        put(AlarmOptionKeys.SNOOZE_ENABLED, enabled)
        putIfPresent(AlarmOptionKeys.SNOOZE_MINUTES, minutes)
        putIfPresent(AlarmOptionKeys.SNOOZE_MAX, max)
    }

    companion object {
        val DISABLED = AlarmSnooze(enabled = false)

        fun fromValues(values: Map<String, Any?>) = AlarmSnooze(
            enabled = AlarmValues.boolean(values, AlarmOptionKeys.SNOOZE_ENABLED) ?: true,
            minutes = AlarmValues.int(values, AlarmOptionKeys.SNOOZE_MINUTES),
            max = AlarmValues.int(values, AlarmOptionKeys.SNOOZE_MAX),
        )
    }
}

/** Dismiss challenge (feature `challenges`), flattened. zh-CN: 关闭挑战 (功能 `challenges`), 已展平. */
data class AlarmDismiss(
    val challenge: String? = null,
    val mathDifficulty: Int? = null,
    val mathCount: Int? = null,
    val shakeCount: Int? = null,
    val typeText: String? = null,
    val scriptFallback: String? = null,
    val allowSnooze: Boolean? = null,
) {

    fun toValues(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        putIfPresent(AlarmOptionKeys.CHALLENGE, challenge)
        putIfPresent(AlarmOptionKeys.MATH_DIFFICULTY, mathDifficulty)
        putIfPresent(AlarmOptionKeys.MATH_COUNT, mathCount)
        putIfPresent(AlarmOptionKeys.SHAKE_COUNT, shakeCount)
        putIfPresent(AlarmOptionKeys.TYPE_TEXT, typeText)
        putIfPresent(AlarmOptionKeys.SCRIPT_FALLBACK, scriptFallback)
        putIfPresent(AlarmOptionKeys.ALLOW_SNOOZE, allowSnooze)
    }

    companion object {
        fun fromValues(values: Map<String, Any?>) = AlarmDismiss(
            challenge = AlarmValues.string(values, AlarmOptionKeys.CHALLENGE),
            mathDifficulty = AlarmValues.int(values, AlarmOptionKeys.MATH_DIFFICULTY),
            mathCount = AlarmValues.int(values, AlarmOptionKeys.MATH_COUNT),
            shakeCount = AlarmValues.int(values, AlarmOptionKeys.SHAKE_COUNT),
            typeText = AlarmValues.string(values, AlarmOptionKeys.TYPE_TEXT),
            scriptFallback = AlarmValues.string(values, AlarmOptionKeys.SCRIPT_FALLBACK),
            allowSnooze = AlarmValues.boolean(values, AlarmOptionKeys.ALLOW_SNOOZE),
        )
    }
}
