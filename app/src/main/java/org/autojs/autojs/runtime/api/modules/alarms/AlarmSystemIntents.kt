package org.autojs.autojs.runtime.api.modules.alarms

import android.provider.AlarmClock
import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import java.util.Calendar

/**
 * The `AlarmClock` Intents of `alarms.system` (3-Chime Alarm roadmap P1.5, D8 / D23, appendix A 9) as plain [Spec] values:
 * the method options are checked here (unknown keys named, ranges, `days` 0 - 6 turned into [Calendar] constants,
 * `skipUi` true unless given, D23) and the API level each action needs is enforced with `UNSUPPORTED`. Target resolution
 * (Q9 (a): implicit without `package`, explicit with it), `NO_HANDLER` and the start itself live in [AlarmsSystem]. Pure
 * apart from the `AlarmClock` / `Calendar` constants (compile-time constants), so the JVM tests snapshot the specs.
 *
 * zh-CN: `alarms.system` 的 `AlarmClock` Intent (3-Chime Alarm 路线图 P1.5, D8 / D23, 附录 A 9), 以普通 [Spec] 值表示: 在这里检查方法选项 (写明
 * 未知键, 范围, `days` 0 - 6 转为 [Calendar] 常量, 未写 `skipUi` 时为 true, D23), 并以 `UNSUPPORTED` 强制各动作所需的 API 级别. 目标解析
 * (Q9 (a): 无 `package` 时隐式, 有则显式), `NO_HANDLER` 与启动本身在 [AlarmsSystem]. 除 `AlarmClock` / `Calendar` 常量 (编译期常量) 外是纯
 * Kotlin, JVM 测试对规格做快照.
 */
internal object AlarmSystemIntents {

    /** An Intent to start: [action], [extras] in insertion order, the clock app [packageName] or null (Q9 (a)). zh-CN: 待启动的 Intent: [action], 按插入顺序的 [extras], 时钟应用 [packageName] 或 null (Q9 (a)). */
    data class Spec(val action: String, val extras: Map<String, Any>, val packageName: String?)

    /** A `handlers(action)` name with its Intent action and the API level it needs. zh-CN: `handlers(action)` 的名称, 及其 Intent 动作与所需 API 级别. */
    enum class Action(val scriptName: String, val action: String, val minSdk: Int) {
        SET_ALARM("setAlarm", AlarmClock.ACTION_SET_ALARM, 19),
        SET_TIMER("setTimer", AlarmClock.ACTION_SET_TIMER, 19),
        SHOW_ALARMS("showAlarms", AlarmClock.ACTION_SHOW_ALARMS, 19),
        SHOW_TIMERS("showTimers", AlarmClock.ACTION_SHOW_TIMERS, 26),
        DISMISS_ALARM("dismissAlarm", AlarmClock.ACTION_DISMISS_ALARM, 23),
        SNOOZE_ALARM("snoozeAlarm", AlarmClock.ACTION_SNOOZE_ALARM, 23),
        DISMISS_TIMER("dismissTimer", AlarmClock.ACTION_DISMISS_TIMER, 28),
        ;

        companion object {
            fun of(name: Any?): Action {
                if (name == null) return SET_ALARM
                return entries.firstOrNull { it.scriptName == name } ?: throw invalid("action must be ${entries.joinToString(", ") { "'${it.scriptName}'" }}, got ${describe(name)}")
            }
        }
    }

    const val MAX_TIMER_SECONDS = 86400

    /** Search modes of `dismissAlarm` by script name. zh-CN: `dismissAlarm` 的搜索模式, 按脚本名称. */
    private val SEARCH_MODES = linkedMapOf(
        "next" to AlarmClock.ALARM_SEARCH_MODE_NEXT,
        "all" to AlarmClock.ALARM_SEARCH_MODE_ALL,
        "time" to AlarmClock.ALARM_SEARCH_MODE_TIME,
        "label" to AlarmClock.ALARM_SEARCH_MODE_LABEL,
    )

    private val SET_ALARM_KEYS = linkedSetOf("hour", "minute", "label", "days", "vibrate", "ringtone", "skipUi", "package")
    private val SET_TIMER_KEYS = linkedSetOf("seconds", "label", "skipUi", "package")
    private val PACKAGE_KEYS = linkedSetOf("package")
    private val DISMISS_ALARM_KEYS = linkedSetOf("mode", "hour", "minute", "label", "package")
    private val SNOOZE_ALARM_KEYS = linkedSetOf("minutes", "package")
    private val URI_PATTERN = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
    private val PACKAGE_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    fun setAlarm(input: Any?, sdk: Int): Spec {
        val map = options("options", input, SET_ALARM_KEYS, required = true)
        val extras = LinkedHashMap<String, Any>()
        extras[AlarmClock.EXTRA_HOUR] = int("hour", map["hour"] ?: throw invalid("hour is required"), 0, 23)
        extras[AlarmClock.EXTRA_MINUTES] = int("minute", map["minute"] ?: throw invalid("minute is required"), 0, 59)
        map["label"]?.let { extras[AlarmClock.EXTRA_MESSAGE] = string("label", it) }
        map["days"]?.let { extras[AlarmClock.EXTRA_DAYS] = days(it) }
        map["vibrate"]?.let { extras[AlarmClock.EXTRA_VIBRATE] = bool("vibrate", it) }
        map["ringtone"]?.let { extras[AlarmClock.EXTRA_RINGTONE] = ringtone(it) }
        extras[AlarmClock.EXTRA_SKIP_UI] = map["skipUi"]?.let { bool("skipUi", it) } ?: true
        return spec(Action.SET_ALARM, extras, map, sdk)
    }

    fun setTimer(input: Any?, sdk: Int): Spec {
        val map = options("options", input, SET_TIMER_KEYS, required = true)
        val extras = LinkedHashMap<String, Any>()
        extras[AlarmClock.EXTRA_LENGTH] = int("seconds", map["seconds"] ?: throw invalid("seconds is required"), 1, MAX_TIMER_SECONDS)
        map["label"]?.let { extras[AlarmClock.EXTRA_MESSAGE] = string("label", it) }
        extras[AlarmClock.EXTRA_SKIP_UI] = map["skipUi"]?.let { bool("skipUi", it) } ?: true
        return spec(Action.SET_TIMER, extras, map, sdk)
    }

    fun showAlarms(input: Any?, sdk: Int): Spec = packageOnly(Action.SHOW_ALARMS, input, sdk)

    fun showTimers(input: Any?, sdk: Int): Spec = packageOnly(Action.SHOW_TIMERS, input, sdk)

    fun dismissTimer(input: Any?, sdk: Int): Spec = packageOnly(Action.DISMISS_TIMER, input, sdk)

    fun dismissAlarm(input: Any?, sdk: Int): Spec {
        val map = options("options", input, DISMISS_ALARM_KEYS, required = false)
        val modeName = map["mode"]?.let { string("mode", it) } ?: "next"
        val mode = SEARCH_MODES[modeName] ?: throw invalid("mode must be ${SEARCH_MODES.keys.joinToString(", ") { "'$it'" }}, got ${describe(modeName)}")
        val extras = LinkedHashMap<String, Any>()
        extras[AlarmClock.EXTRA_ALARM_SEARCH_MODE] = mode
        val hasTime = map["hour"] != null || map["minute"] != null
        when (modeName) {
            "time" -> {
                extras[AlarmClock.EXTRA_HOUR] = int("hour", map["hour"] ?: throw invalid("mode 'time' needs hour and minute"), 0, 23)
                extras[AlarmClock.EXTRA_MINUTES] = int("minute", map["minute"] ?: throw invalid("mode 'time' needs hour and minute"), 0, 59)
                if (map["label"] != null) throw invalid("label needs mode 'label'")
            }
            "label" -> {
                extras[AlarmClock.EXTRA_MESSAGE] = string("label", map["label"] ?: throw invalid("mode 'label' needs label"))
                if (hasTime) throw invalid("hour and minute need mode 'time'")
            }
            else -> {
                if (hasTime) throw invalid("hour and minute need mode 'time'")
                if (map["label"] != null) throw invalid("label needs mode 'label'")
            }
        }
        return spec(Action.DISMISS_ALARM, extras, map, sdk)
    }

    fun snoozeAlarm(input: Any?, sdk: Int): Spec {
        val map = options("options", input, SNOOZE_ALARM_KEYS, required = false)
        val extras = LinkedHashMap<String, Any>()
        map["minutes"]?.let { extras[AlarmClock.EXTRA_ALARM_SNOOZE_DURATION] = int("minutes", it, AlarmLimits.MIN_SNOOZE_MINUTES, AlarmLimits.MAX_SNOOZE_MINUTES) }
        return spec(Action.SNOOZE_ALARM, extras, map, sdk)
    }

    /** `UNSUPPORTED` when [sdk] is below what [action] needs. zh-CN: [sdk] 低于 [action] 所需时报 `UNSUPPORTED`. */
    fun requireSdk(action: Action, sdk: Int) {
        if (sdk < action.minSdk) throw AlarmErrorMapper.failure(AlarmErrorCodes.UNSUPPORTED, "alarms.system.${action.scriptName} needs Android API ${action.minSdk} or later, this device has API $sdk")
    }

    private fun packageOnly(action: Action, input: Any?, sdk: Int): Spec = spec(action, LinkedHashMap(), options("options", input, PACKAGE_KEYS, required = false), sdk)

    private fun spec(action: Action, extras: Map<String, Any>, map: Map<*, *>, sdk: Int): Spec {
        val packageName = map["package"]?.let { value ->
            val text = string("package", value).trim()
            if (!PACKAGE_PATTERN.matches(text)) throw invalid("package must be an application package name such as \"com.google.android.deskclock\", got ${describe(value)}")
            text
        }
        requireSdk(action, sdk)
        return Spec(action.action, extras, packageName)
    }

    private fun days(value: Any?): ArrayList<Int> {
        val list = value as? List<*> ?: throw invalid("days must be an array of weekday numbers 0 (Sunday) - 6 (Saturday), got ${describe(value)}")
        if (list.isEmpty()) throw invalid("days is an empty array (leave it out for a one-time alarm)")
        val out = ArrayList<Int>()
        for (day in list) {
            // Calendar.SUNDAY is 1 ... Calendar.SATURDAY is 7. zh-CN: Calendar.SUNDAY 为 1 ... Calendar.SATURDAY 为 7.
            val constant = Calendar.SUNDAY + int("days[]", day, 0, 6)
            if (constant !in out) out.add(constant)
        }
        out.sort()
        return out
    }

    private fun ringtone(value: Any?): String {
        val text = string("ringtone", value).trim()
        return when {
            text == "silent" -> AlarmClock.VALUE_RINGTONE_SILENT
            URI_PATTERN.containsMatchIn(text) -> text
            else -> throw invalid("ringtone must be 'silent' or a ringtone URI such as \"content://media/internal/audio/media/12\", got ${describe(value)}")
        }
    }

    private fun options(what: String, input: Any?, allowed: Set<String>, required: Boolean): Map<*, *> {
        val map = when (input) {
            null -> if (required) throw invalid("$what are required") else emptyMap<String, Any?>()
            is Map<*, *> -> input
            else -> throw invalid("$what must be an object, got ${describe(input)}")
        }
        val unknown = map.keys.map { it.toString() }.filter { it !in allowed }
        if (unknown.isNotEmpty()) {
            throw invalid("unknown ${if (unknown.size == 1) "option" else "options"} ${unknown.joinToString(", ")} (known: ${allowed.joinToString(", ")})")
        }
        return map
    }

    private fun int(name: String, value: Any?, min: Int, max: Int): Int {
        val number = (value as? Number)?.toDouble()
        if (number == null || number.isNaN() || number != Math.floor(number)) throw invalid("$name must be an integer, got ${describe(value)}")
        if (number < min || number > max) throw invalid("$name must be $min - $max, got ${describe(value)}")
        return number.toInt()
    }

    private fun string(name: String, value: Any?): String = value as? String ?: throw invalid("$name must be a string, got ${describe(value)}")

    private fun bool(name: String, value: Any?): Boolean = value as? Boolean ?: throw invalid("$name must be a boolean, got ${describe(value)}")

    private fun describe(value: Any?): String = AlarmRepeatRules.describe(value)

    private fun invalid(message: String): AlarmPluginException = AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, message)
}
