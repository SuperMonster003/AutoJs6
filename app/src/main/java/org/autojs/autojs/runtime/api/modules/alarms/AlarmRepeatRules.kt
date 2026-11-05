package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The `repeat` option of the `alarms` module (3-Chime Alarm roadmap P1.4, appendix A 4.3): an RRULE string (an
 * `RRULE:` prefix is allowed), a structured rule, or the weekday shorthand (`[1, 2, 3, 4, 5]`, numbers `0` Sunday to
 * `6` Saturday) all become one canonical RRULE without the prefix, the form the plugin stores and `Alarm.repeat` reads
 * back. Unsupported parts (`SECONDLY` / `MINUTELY` / `HOURLY`, `BYHOUR` / `BYMINUTE` / `BYSECOND`, `RDATE`, `EXRULE`,
 * `DTSTART` / `EXDATE` inside the rule) fail with `INVALID_RULE` naming the part, as do the RFC 5545 combinations the
 * plugin could not honor. Canonical order: `FREQ`, `INTERVAL` (omitted when 1), `COUNT`, `UNTIL`, `BYMONTH`,
 * `BYWEEKNO`, `BYYEARDAY`, `BYMONTHDAY`, `BYDAY` (Monday first), `BYSETPOS`, `WKST` (omitted when `MO`); lists are
 * sorted without repeats. Pure Kotlin, so the JVM tests run it directly.
 *
 * zh-CN: `alarms` 模块的 `repeat` 选项 (3-Chime Alarm 路线图 P1.4, 附录 A 4.3): RRULE 字符串 (可带 `RRULE:` 前缀), 结构化规则或星期简写
 * (`[1, 2, 3, 4, 5]`, `0` 为星期日至 `6` 为星期六) 都转为一个不带前缀的规范 RRULE, 即插件保存且 `Alarm.repeat` 回读的形式. 不支持的部分
 * (`SECONDLY` / `MINUTELY` / `HOURLY`, `BYHOUR` / `BYMINUTE` / `BYSECOND`, `RDATE`, `EXRULE`, 规则内的 `DTSTART` / `EXDATE`) 以
 * `INVALID_RULE` 失败并写明该部分, 插件无法遵循的 RFC 5545 组合同样如此. 规范顺序: `FREQ`, `INTERVAL` (为 1 时省略), `COUNT`, `UNTIL`,
 * `BYMONTH`, `BYWEEKNO`, `BYYEARDAY`, `BYMONTHDAY`, `BYDAY` (周一在前), `BYSETPOS`, `WKST` (为 `MO` 时省略); 列表排序且去重. 纯 Kotlin,
 * JVM 测试可直接运行.
 */
internal object AlarmRepeatRules {

    /** RRULE weekday codes by script weekday number (`0` Sunday ... `6` Saturday). zh-CN: 按脚本星期编号 (`0` 星期日 ... `6` 星期六) 排列的 RRULE 星期代码. */
    val WEEKDAYS: List<String> = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")

    private val MONDAY_FIRST = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val FREQS = listOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY")
    private val SUB_DAILY_FREQS = setOf("SECONDLY", "MINUTELY", "HOURLY")
    private val TIME_PARTS = setOf("BYHOUR", "BYMINUTE", "BYSECOND")
    private val PROPERTIES = setOf("DTSTART", "EXDATE", "RDATE", "EXRULE")
    private val ORDER = listOf("FREQ", "INTERVAL", "COUNT", "UNTIL", "BYMONTH", "BYWEEKNO", "BYYEARDAY", "BYMONTHDAY", "BYDAY", "BYSETPOS", "WKST")
    private val BY_PARTS = setOf("BYMONTH", "BYWEEKNO", "BYYEARDAY", "BYMONTHDAY", "BYDAY")

    private val STRUCTURED_KEYS = mapOf(
        "freq" to "FREQ", "interval" to "INTERVAL", "count" to "COUNT", "until" to "UNTIL",
        "byMonth" to "BYMONTH", "byWeekNo" to "BYWEEKNO", "byYearDay" to "BYYEARDAY", "byMonthDay" to "BYMONTHDAY",
        "byDay" to "BYDAY", "bySetPos" to "BYSETPOS", "weekStart" to "WKST",
    )
    private val STRUCTURED_UNSUPPORTED = mapOf(
        "byHour" to "BYHOUR", "byMinute" to "BYMINUTE", "bySecond" to "BYSECOND",
        "rdate" to "RDATE", "exrule" to "EXRULE", "dtstart" to "DTSTART", "exdate" to "EXDATE",
    )

    private val BY_DAY_PATTERN = Regex("^([+-]?\\d{1,2})?(SU|MO|TU|WE|TH|FR|SA)$")
    private val UNTIL_PATTERN = Regex("^(\\d{8})(?:T(\\d{6})(Z)?)?$")
    private val ISO_DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val UNTIL_UTC: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /**
     * The canonical rule of a script `repeat` value: a String (RRULE), a List (weekday shorthand) or a Map (structured
     * rule); numbers may be any [Number].
     *
     * zh-CN: 脚本 `repeat` 值的规范规则: 字符串 (RRULE), 列表 (星期简写) 或映射 (结构化规则); 数字可为任意 [Number].
     */
    fun normalize(value: Any?): String = when (value) {
        is String -> fromString(value)
        is List<*> -> fromWeekdays(value)
        is Map<*, *> -> fromStructured(value)
        else -> throw invalidOptions("repeat must be an RRULE string, a rule object or an array of weekday numbers (0 - 6)")
    }

    /** The canonical form of an RRULE string. zh-CN: RRULE 字符串的规范形式. */
    fun fromString(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) throw invalidRule("repeat: the rule is empty")
        if (trimmed.contains('\n') || trimmed.contains('\r')) {
            throw invalidRule("repeat: only one RRULE line is supported (use date for the first day and exclude for excluded dates)")
        }
        var body = trimmed
        val colon = body.indexOf(':')
        if (colon >= 0) {
            val name = body.substring(0, colon).trim().uppercase()
            when {
                name == "RRULE" -> body = body.substring(colon + 1)
                name in PROPERTIES -> throw unsupportedProperty(name)
                else -> throw invalidRule("repeat: unknown property \"${body.substring(0, colon).trim()}\"")
            }
        }
        val parts = LinkedHashMap<String, String>()
        for (segment in body.split(';')) {
            val part = segment.trim()
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            if (eq <= 0) throw invalidRule("repeat: malformed part \"$part\"")
            val name = part.substring(0, eq).trim().uppercase()
            val partValue = part.substring(eq + 1).trim()
            if (name in parts) throw invalidRule("repeat: $name appears more than once")
            if (partValue.isEmpty()) throw invalidRule("repeat: $name has no value")
            parts[name] = partValue
        }
        return build(parts)
    }

    /** `FREQ=WEEKLY;BYDAY=...` of the weekday shorthand. zh-CN: 星期简写对应的 `FREQ=WEEKLY;BYDAY=...`. */
    fun fromWeekdays(days: List<*>): String {
        if (days.isEmpty()) throw invalidRule("repeat: the weekday array is empty")
        val codes = days.map { day ->
            val number = (day as? Number)?.toDouble()
            if (number == null || number != Math.floor(number) || number < 0 || number > 6) {
                throw invalidRule("repeat: weekday numbers are 0 (Sunday) to 6 (Saturday), got ${describe(day)}")
            }
            WEEKDAYS[number.toInt()]
        }
        return build(linkedMapOf("FREQ" to "WEEKLY", "BYDAY" to codes.joinToString(",")))
    }

    /** The canonical form of a structured rule (appendix A 4.3 `RepeatRule`). zh-CN: 结构化规则 (附录 A 4.3 `RepeatRule`) 的规范形式. */
    fun fromStructured(rule: Map<*, *>): String {
        rule.keys.firstNotNullOfOrNull { STRUCTURED_UNSUPPORTED[it] }?.let { throw unsupportedPart(it) }
        val unknown = rule.keys.filter { it !in STRUCTURED_KEYS }
        if (unknown.isNotEmpty()) throw invalidOptions("repeat: unknown key${if (unknown.size > 1) "s" else ""} ${unknown.joinToString(", ")}")
        val parts = LinkedHashMap<String, String>()
        for ((key, part) in STRUCTURED_KEYS) {
            val value = rule[key] ?: continue
            parts[part] = when (key) {
                "freq" -> (value as? String)?.trim()?.uppercase() ?: throw invalidRule("repeat.freq must be 'daily', 'weekly', 'monthly' or 'yearly'")
                "interval", "count" -> integerText("repeat.$key", value)
                "until" -> untilText(value)
                "byDay" -> listOf(value).flatMapList().joinToString(",") { byDayText(it) }
                "weekStart" -> weekStartText(value)
                else -> listOf(value).flatMapList().joinToString(",") { integerText("repeat.$key", it) }
            }
        }
        return build(parts)
    }

    /** The parts of a canonical rule by name. zh-CN: 规范规则按名称的各部分. */
    fun parts(rule: String): Map<String, String> = rule.split(';').filter { it.isNotEmpty() }.associate {
        val eq = it.indexOf('=')
        it.substring(0, eq) to it.substring(eq + 1)
    }

    private fun build(parts: Map<String, String>): String {
        parts.keys.firstOrNull { it in TIME_PARTS }?.let { throw unsupportedPart(it) }
        parts.keys.firstOrNull { it in PROPERTIES }?.let { throw unsupportedProperty(it) }
        parts.keys.firstOrNull { it !in ORDER }?.let { throw invalidRule("repeat: unknown part $it") }
        val freq = parts["FREQ"]?.uppercase() ?: throw invalidRule("repeat: FREQ is required")
        if (freq in SUB_DAILY_FREQS) throw invalidRule("repeat: FREQ=$freq is not supported (an alarm rings once a day at its time; use DAILY, WEEKLY, MONTHLY or YEARLY)")
        if (freq !in FREQS) throw invalidRule("repeat: unknown FREQ=$freq")
        val out = HashMap<String, String>()
        out["FREQ"] = freq
        parts["INTERVAL"]?.let { val n = positive("INTERVAL", it); if (n != 1) out["INTERVAL"] = n.toString() }
        val count = parts["COUNT"]?.let { positive("COUNT", it) }
        val until = parts["UNTIL"]?.let { until(it) }
        if (count != null && until != null) throw invalidRule("repeat: COUNT and UNTIL are exclusive")
        count?.let { out["COUNT"] = it.toString() }
        until?.let { out["UNTIL"] = it }
        parts["BYMONTH"]?.let { out["BYMONTH"] = numbers("BYMONTH", it, 12, signed = false) }
        parts["BYWEEKNO"]?.let {
            if (freq != "YEARLY") throw invalidRule("repeat: BYWEEKNO needs FREQ=YEARLY")
            out["BYWEEKNO"] = numbers("BYWEEKNO", it, 53, signed = true)
        }
        parts["BYYEARDAY"]?.let {
            if (freq != "YEARLY") throw invalidRule("repeat: BYYEARDAY is not allowed with FREQ=$freq")
            out["BYYEARDAY"] = numbers("BYYEARDAY", it, 366, signed = true)
        }
        parts["BYMONTHDAY"]?.let {
            if (freq == "WEEKLY") throw invalidRule("repeat: BYMONTHDAY is not allowed with FREQ=WEEKLY")
            out["BYMONTHDAY"] = numbers("BYMONTHDAY", it, 31, signed = true)
        }
        parts["BYDAY"]?.let { out["BYDAY"] = byDay(it, freq, "BYWEEKNO" in parts) }
        parts["BYSETPOS"]?.let {
            if (BY_PARTS.none { part -> part in parts }) throw invalidRule("repeat: BYSETPOS needs another BY part")
            out["BYSETPOS"] = numbers("BYSETPOS", it, 366, signed = true)
        }
        parts["WKST"]?.let {
            val day = it.uppercase()
            if (day !in WEEKDAYS) throw invalidRule("repeat: WKST must be one of ${MONDAY_FIRST.joinToString(", ")}")
            if (day != "MO") out["WKST"] = day
        }
        return ORDER.mapNotNull { key -> out[key]?.let { "$key=$it" } }.joinToString(";")
    }

    private fun positive(name: String, text: String): Int {
        val n = text.removePrefix("+").toIntOrNull()
        if (n == null || n <= 0) throw invalidRule("repeat: $name must be a positive integer, got \"$text\"")
        return n
    }

    private fun until(text: String): String {
        val upper = text.uppercase()
        val match = UNTIL_PATTERN.matchEntire(upper) ?: throw invalidRule("repeat: UNTIL must be yyyyMMdd or yyyyMMddTHHmmss[Z], got \"$text\"")
        try {
            LocalDate.parse(match.groupValues[1], DateTimeFormatter.BASIC_ISO_DATE)
            match.groupValues[2].takeIf { it.isNotEmpty() }?.let { LocalTime.parse(it, DateTimeFormatter.ofPattern("HHmmss")) }
        } catch (_: Exception) {
            throw invalidRule("repeat: UNTIL is not a valid date, got \"$text\"")
        }
        return upper
    }

    private fun numbers(name: String, text: String, max: Int, signed: Boolean): String {
        val values = text.split(',').map { item ->
            val trimmed = item.trim()
            val n = trimmed.removePrefix("+").toIntOrNull()
            val valid = n != null && n != 0 && (if (signed) Math.abs(n) <= max else n in 1..max)
            if (!valid) throw invalidRule("repeat: $name values are ${if (signed) "-$max to -1 or 1" else "1"} to $max, got \"$trimmed\"")
            n!!
        }
        return values.distinct().sorted().joinToString(",")
    }

    private fun byDay(text: String, freq: String, hasWeekNo: Boolean): String {
        val days = text.split(',').map { item ->
            val trimmed = item.trim().uppercase()
            val match = BY_DAY_PATTERN.matchEntire(trimmed) ?: throw invalidRule("repeat: BYDAY values are MO ... SU with an optional ordinal (2TU, -1FR), got \"${item.trim()}\"")
            val ordinal = match.groupValues[1].takeIf { it.isNotEmpty() }?.removePrefix("+")?.toInt()
            if (ordinal != null) {
                val limit = when (freq) {
                    "MONTHLY" -> 5
                    "YEARLY" -> 53
                    else -> throw invalidRule("repeat: BYDAY with an ordinal (\"${item.trim()}\") needs FREQ=MONTHLY or FREQ=YEARLY")
                }
                if (freq == "YEARLY" && hasWeekNo) throw invalidRule("repeat: BYDAY with an ordinal is not allowed together with BYWEEKNO")
                if (ordinal == 0 || Math.abs(ordinal) > limit) throw invalidRule("repeat: the BYDAY ordinal is -$limit to -1 or 1 to $limit with FREQ=$freq, got \"${item.trim()}\"")
            }
            ordinal to match.groupValues[2]
        }
        return days.distinct()
            .sortedWith(compareBy<Pair<Int?, String>>({ MONDAY_FIRST.indexOf(it.second) }, { it.first != null }, { it.first ?: 0 }))
            .joinToString(",") { (ordinal, day) -> (ordinal?.toString() ?: "") + day }
    }

    private fun integerText(name: String, value: Any?): String {
        val number = (value as? Number)?.toDouble() ?: (value as? String)?.trim()?.toDoubleOrNull()
        if (number == null || number != Math.floor(number) || number.isInfinite()) throw invalidRule("$name must be an integer, got ${describe(value)}")
        return number.toLong().toString()
    }

    private fun byDayText(value: Any?): String = when (value) {
        is Number -> {
            val number = value.toDouble()
            if (number != Math.floor(number) || number < 0 || number > 6) throw invalidRule("repeat.byDay numbers are 0 (Sunday) to 6 (Saturday), got ${describe(value)}")
            WEEKDAYS[number.toInt()]
        }
        is String -> value.trim()
        else -> throw invalidRule("repeat.byDay entries are 0 - 6 or RRULE weekdays such as \"MO\", \"2TU\", \"-1FR\", got ${describe(value)}")
    }

    private fun untilText(value: Any?): String = when (value) {
        is Number -> {
            val millis = value.toDouble()
            if (millis.isNaN() || millis.isInfinite()) throw invalidRule("repeat.until must be a date, got ${describe(value)}")
            UNTIL_UTC.format(Instant.ofEpochMilli(millis.toLong()))
        }
        is String -> {
            val trimmed = value.trim()
            if (ISO_DATE_PATTERN.matches(trimmed)) {
                try {
                    LocalDate.parse(trimmed).format(DateTimeFormatter.BASIC_ISO_DATE)
                } catch (_: Exception) {
                    throw invalidRule("repeat.until is not a valid date, got \"$trimmed\"")
                }
            } else trimmed
        }
        else -> throw invalidRule("repeat.until must be \"YYYY-MM-DD\", a Date or a timestamp, got ${describe(value)}")
    }

    private fun weekStartText(value: Any?): String = when ((value as? Number)?.toDouble()) {
        0.0 -> "SU"
        1.0 -> "MO"
        else -> throw invalidRule("repeat.weekStart must be 0 (Sunday) or 1 (Monday), got ${describe(value)}")
    }

    private fun List<Any?>.flatMapList(): List<Any?> = flatMap { if (it is List<*>) it else listOf(it) }

    private fun unsupportedPart(name: String): AlarmPluginException = when (name) {
        "RDATE", "EXRULE", "DTSTART", "EXDATE" -> unsupportedProperty(name)
        else -> invalidRule("repeat: $name is not supported (an alarm has one ring time per day, set by time)")
    }

    private fun unsupportedProperty(name: String): AlarmPluginException = when (name) {
        "DTSTART" -> invalidRule("repeat: DTSTART is not supported in the rule (use date for the first day)")
        "EXDATE" -> invalidRule("repeat: EXDATE is not supported in the rule (use exclude)")
        else -> invalidRule("repeat: $name is not supported")
    }

    internal fun describe(value: Any?): String = when (value) {
        null -> "null"
        is String -> "\"$value\""
        is Number -> value.toDouble().let { if (it == Math.floor(it) && !it.isInfinite()) it.toLong().toString() else it.toString() }
        is Boolean -> value.toString()
        is List<*> -> "an array"
        is Map<*, *> -> "an object"
        else -> value.toString()
    }

    private fun invalidRule(message: String): AlarmPluginException = AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_RULE, message)

    private fun invalidOptions(message: String): AlarmPluginException = AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, message)
}
