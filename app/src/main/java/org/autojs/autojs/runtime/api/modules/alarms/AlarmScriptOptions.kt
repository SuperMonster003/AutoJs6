package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.regex.Pattern

/**
 * Host-side normalization of the `alarms` script options (3-Chime Alarm roadmap P1.4, appendix A 4.2 - 4.5, 5.3,
 * `docs/dev/alarm-plugin-protocol-v1.md` "Alarm options"): script values (the value tree of the Rhino layer: String,
 * Boolean, Number, Map, List, [AlarmScriptRegex], [AlarmScriptOpaque], null; an `undefined` property is already left out)
 * become the wire options before anything reaches the plugin. Unknown keys fail with `INVALID_OPTIONS` naming each key at
 * its level, the rule goes through [AlarmRepeatRules] (`INVALID_RULE`), counts above a limit of appendix A 11 (`label`,
 * `tag`, `speak.text`, `exclude`, the vibration pattern, the ringtone file, `preview` / `upcoming`) fail with
 * `LIMIT_EXCEEDED` and every other range or type with `INVALID_OPTIONS`. A local ringtone path (relative to the script's
 * working directory, or `file://`) must name a readable file of at most 20 MiB and is returned as [Normalized.ringtoneFile]
 * for the Rhino layer to import through a read-only descriptor (T15). A patch follows T29: an absent key keeps the stored
 * value, null clears it, and a partial group (`sound`, `speak`, `snooze`, `dismiss`, `holidays`) is merged with the
 * stored snapshot, which is only fetched when needed. Pure Kotlin: [Env] supplies paths, file sizes and the device zone.
 *
 * zh-CN: `alarms` 脚本选项的宿主侧规范化 (3-Chime Alarm 路线图 P1.4, 附录 A 4.2 - 4.5, 5.3, 协议文档 "Alarm options"): 脚本值 (Rhino 层给出的值树:
 * 字符串, 布尔, 数字, 映射, 列表, [AlarmScriptRegex], [AlarmScriptOpaque], null; `undefined` 属性已被略去) 在触达插件前转为线上选项. 未知键以
 * `INVALID_OPTIONS` 失败并在所在层级逐个写出键名, 规则经 [AlarmRepeatRules] (`INVALID_RULE`), 超过附录 A 11 限制的数量 (`label`, `tag`,
 * `speak.text`, `exclude`, 振动节奏, 铃声文件, `preview` / `upcoming`) 以 `LIMIT_EXCEEDED` 失败, 其余范围或类型错误为 `INVALID_OPTIONS`.
 * 本地铃声路径 (相对脚本工作目录, 或 `file://`) 必须指向至多 20 MiB 的可读文件, 以 [Normalized.ringtoneFile] 返回, 由 Rhino 层通过只读描述符导入
 * (T15). patch 遵循 T29: 缺省的键保留原值, null 清除, 不完整的分组 (`sound`, `speak`, `snooze`, `dismiss`, `holidays`) 与保存的快照合并,
 * 快照只在需要时获取. 纯 Kotlin: [Env] 提供路径, 文件大小与设备时区.
 */
internal class AlarmScriptOptions(private val env: Env) {

    /**
     * [resolvePath] turns a script path into an absolute one, [fileSize] answers the size of a readable file (null
     * otherwise), [deviceZone] the zone that dates without `timeZone` use, [now] the current epoch milliseconds (the
     * default date of `alarms.holidays`).
     *
     * zh-CN: [resolvePath] 把脚本路径转为绝对路径, [fileSize] 返回可读文件的大小 (否则 null), [deviceZone] 为未写 `timeZone` 时日期使用的时区,
     * [now] 为当前纪元毫秒 (`alarms.holidays` 的默认日期).
     */
    class Env(
        val resolvePath: (String) -> String,
        val fileSize: (String) -> Long?,
        val deviceZone: () -> ZoneId,
        val now: () -> Long = System::currentTimeMillis,
    )

    /** Wire options plus the local ringtone file still to import. zh-CN: 线上选项, 加上仍待导入的本地铃声文件. */
    data class Normalized(val wire: Map<String, Any?>, val ringtoneFile: String?) {

        /** These options with [uri] as `sound.source` and nothing left to import. zh-CN: 以 [uri] 为 `sound.source` 且无待导入文件的选项. */
        fun withSoundSource(uri: String): Normalized {
            val sound = LinkedHashMap<String, Any?>()
            (wire[AlarmOptionKeys.SOUND] as? Map<*, *>)?.forEach { (key, value) -> sound[key.toString()] = value }
            sound[AlarmOptionKeys.SOUND_SOURCE] = uri
            return Normalized(LinkedHashMap(wire).apply { put(AlarmOptionKeys.SOUND, sound) }, null)
        }
    }

    /** The wire filter (null when empty) plus a host-side label pattern. zh-CN: 线上筛选条件 (为空时 null), 加上宿主侧的标签正则. */
    data class Filter(val wire: Map<String, Any?>?, val labelPattern: Pattern?) {

        /** Whether [label] passes the host-side pattern. zh-CN: [label] 是否通过宿主侧的正则. */
        fun matches(label: Any?): Boolean = labelPattern == null || (label is String && labelPattern.matcher(label).find())
    }

    /** `alarms.bind` options before `AlarmBinding.of` checks them. zh-CN: 经 `AlarmBinding.of` 检查之前的 `alarms.bind` 选项. */
    data class Bind(val events: List<String>?, val leadSeconds: Int?)

    fun add(input: Any?): Normalized = alarm(input, "options", null)

    /** Like [add]; `preview` only computes times, so a ringtone file is checked but never imported. zh-CN: 同 [add]; `preview` 只推算时刻, 铃声文件只检查不导入. */
    fun preview(input: Any?): Normalized = alarm(input, "options", null).let {
        if (it.ringtoneFile != null) it.withSoundSource(AlarmContract.SOUND_DEFAULT) else it
    }

    /** A T29 patch; [snapshot] answers the stored wire alarm and is called at most once, only when needed. zh-CN: T29 patch; [snapshot] 返回保存的线上闹钟, 至多调用一次且只在需要时调用. */
    fun patch(input: Any?, snapshot: () -> Map<String, Any?>): Normalized = alarm(input, "patch", snapshot)

    fun filter(input: Any?): Filter {
        if (input == null) return Filter(null, null)
        val map = objectOf("filter", input)
        rejectUnknown(map, FILTER_KEYS, "filter.")
        val out = LinkedHashMap<String, Any?>()
        var pattern: Pattern? = null
        map["source"]?.let { value ->
            val sources = listOrSingle(value).map { source ->
                val text = string("filter.source", source)
                if (text !in AlarmContract.SOURCES) throw invalid("filter.source must be ${oneOf(AlarmContract.SOURCES)}, got ${describe(source)}")
                text
            }.distinct()
            if (sources.isEmpty()) throw invalid("filter.source is an empty array")
            out[AlarmOptionKeys.FILTER_SOURCES] = sources
        }
        map["tag"]?.let { out[AlarmOptionKeys.FILTER_TAG] = string("filter.tag", it) }
        map["enabled"]?.let { out[AlarmOptionKeys.FILTER_ENABLED] = bool("filter.enabled", it) }
        map["label"]?.let {
            when (it) {
                is AlarmScriptRegex -> pattern = it.pattern
                is String -> out[AlarmOptionKeys.FILTER_LABEL] = it
                else -> throw invalid("filter.label must be a string or a RegExp, got ${describe(it)}")
            }
        }
        return Filter(out.takeIf { it.isNotEmpty() }, pattern)
    }

    /** A count from 1 to [max] (`LIMIT_EXCEEDED` above), or null when absent. zh-CN: 1 至 [max] 的条数 (超出为 `LIMIT_EXCEEDED`), 缺省时 null. */
    fun count(name: String, value: Any?, max: Int): Int? {
        if (value == null) return null
        val number = integral(name, value)
        if (number < 1) throw invalid("$name must be at least 1, got ${describe(value)}")
        if (number > max) throw limit("$name is at most $max, got ${describe(value)}")
        return number.toInt()
    }

    fun id(value: Any?): String {
        val text = (value as? String)?.trim()
        if (text.isNullOrEmpty()) throw invalid("id must be a non-empty string, got ${describe(value)}")
        return text
    }

    fun optionalId(value: Any?): String? = value?.let { id(it) }

    fun snoozeMinutes(value: Any?): Int? = value?.let {
        int("minutes", it, AlarmLimits.MIN_SNOOZE_MINUTES, AlarmLimits.MAX_SNOOZE_MINUTES)
    }

    fun page(value: Any?): String? = value?.let { string("page", it) }

    fun enabled(value: Any?): Boolean = bool("enabled", value)

    /** The absolute path of a script argument. zh-CN: 脚本参数的绝对路径. */
    fun scriptPath(value: Any?): String {
        val text = (value as? String)?.trim()
        if (text.isNullOrEmpty()) throw invalid("script must be a non-empty path, got ${describe(value)}")
        return env.resolvePath(text)
    }

    fun bindOptions(input: Any?): Bind {
        if (input == null) return Bind(null, null)
        val map = objectOf("bind options", input)
        rejectUnknown(map, BIND_KEYS, "")
        val events = map["events"]?.let { value -> listOrSingle(value).map { string("events", it) } }
        if (events != null && events.isEmpty()) throw invalid("events is an empty array")
        val lead = map["leadSeconds"]?.let { integral("leadSeconds", it).toInt() }
        return Bind(events, lead)
    }

    // ------------------------------------------------------------------ timers (P7.3)

    /**
     * `alarms.timers.start` (derived decision T130): [duration] within 1 s - 100 h, plus the timer options (`label`,
     * `sound`, `vibrate`, `speak`, `autoSilenceMinutes`, protocol "Timers and the stopwatch"); a null option is left out,
     * except `vibrate`, which cannot be null, and `speak` needs `text`.
     *
     * zh-CN: `alarms.timers.start` (派生决定 T130): [duration] 须在 1 s - 100 h 之内, 加上计时器选项 (`label`, `sound`, `vibrate`, `speak`,
     * `autoSilenceMinutes`); 值为 null 的选项被略去, 但 `vibrate` 不可为 null, `speak` 须有 `text`.
     */
    fun timer(duration: Any?, input: Any?): Normalized {
        val millis = duration("duration", duration, signed = false)
        if (millis < AlarmLimits.MIN_TIMER_MILLIS || millis > AlarmLimits.MAX_TIMER_MILLIS) {
            throw invalid("duration must be 1 s - 100 h (${AlarmLimits.MIN_TIMER_MILLIS} - ${AlarmLimits.MAX_TIMER_MILLIS} ms), got ${describe(duration)}")
        }
        val wire = LinkedHashMap<String, Any?>()
        wire[AlarmOptionKeys.DURATION_MILLIS] = millis
        var ringtoneFile: String? = null
        if (input != null) {
            val options = objectOf("timer options", input)
            rejectUnknown(options, TIMER_OPTION_KEYS, "")
            ringtoneFile = ringContent(options, wire)
            options["autoSilenceMinutes"]?.let {
                wire[AlarmOptionKeys.AUTO_SILENCE_MINUTES] = int("autoSilenceMinutes", it, AlarmLimits.MIN_AUTO_SILENCE_MINUTES, AlarmLimits.MAX_AUTO_SILENCE_MINUTES)
            }
        }
        return Normalized(wire, ringtoneFile)
    }

    /**
     * `label`, `sound`, `vibrate` and `speak` of [options] (timer options, `ring` overrides) into [wire]: a null option is
     * left out, except `vibrate`, which cannot be null, and `speak` needs `text`. Answers the local ringtone file to import.
     *
     * zh-CN: 把 [options] (计时器选项, `ring` 覆盖) 中的 `label`, `sound`, `vibrate` 与 `speak` 写入 [wire]: 值为 null 的选项被略去, 但 `vibrate`
     * 不可为 null, `speak` 须有 `text`. 返回待导入的本地铃声文件.
     */
    private fun ringContent(options: Map<String, Any?>, wire: MutableMap<String, Any?>): String? {
        var ringtoneFile: String? = null
        if (options.containsKey("vibrate") && options["vibrate"] == null) throw invalid("vibrate cannot be null")
        options["label"]?.let { wire[AlarmOptionKeys.LABEL] = text("label", it, AlarmLimits.MAX_LABEL_CHARS) }
        options["sound"]?.let { value ->
            val (group, file) = sound(value)
            ringtoneFile = file
            wire[AlarmOptionKeys.SOUND] = merge(AlarmOptionKeys.SOUND, group, SOUND_GROUP, false) { emptyMap() }
        }
        options["vibrate"]?.let { vibrate(wire, it, false) }
        options["speak"]?.let { value ->
            val speak = merge(AlarmOptionKeys.SPEAK, speak(value), SPEAK_GROUP, false) { emptyMap() }
            if (speak[AlarmOptionKeys.SPEAK_TEXT] == null) throw invalid("speak.text is required")
            wire[AlarmOptionKeys.SPEAK] = speak
        }
        return ringtoneFile
    }

    /**
     * The `millis` of `addTime` (T130): a duration that may be negative, from -(100 h - 1 s) to 100 h, the only amounts
     * that can leave a remaining time within 1 s - 100 h; whether the result fits is the plugin's answer.
     *
     * zh-CN: `addTime` 的 `millis` (T130): 可为负的时长, 范围 -(100 h - 1 s) 至 100 h, 只有这些量可能让剩余时间落在 1 s - 100 h 之内; 结果是否合规以插件应答为准.
     */
    fun addMillis(value: Any?): Long {
        val millis = duration("millis", value, signed = true)
        if (millis < MIN_ADD_MILLIS || millis > AlarmLimits.MAX_TIMER_MILLIS) {
            throw invalid("millis must be $MIN_ADD_MILLIS - ${AlarmLimits.MAX_TIMER_MILLIS} (the remaining time must stay within 1 s - 100 h), got ${describe(value)}")
        }
        return millis
    }

    /**
     * A duration (T130): an integral number of milliseconds, or a string of whole hours, minutes and seconds, each unit at
     * most once and in this order (`"25m"`, `"1h30m"`, `"90s"`, `"1h 30m 15s"`, case-insensitive); [signed] allows a
     * leading `-`. Fractions, bare digits and other units fail with `INVALID_OPTIONS`.
     *
     * zh-CN: 时长 (T130): 整数毫秒, 或由整数小时, 分钟, 秒组成的字符串, 每个单位至多一次且按此顺序 (`"25m"`, `"1h30m"`, `"90s"`, `"1h 30m 15s"`,
     * 不分大小写); [signed] 时允许前导 `-`. 小数, 不带单位的数字串与其他单位以 `INVALID_OPTIONS` 失败.
     */
    fun duration(name: String, value: Any?, signed: Boolean): Long = when (value) {
        is Number -> integral(name, value).also { if (!signed && it < 0) throw invalid("$name must not be negative, got ${describe(value)}") }
        is String -> {
            val groups = DURATION_PATTERN.matchEntire(value)?.groupValues
            val parts = groups?.subList(2, 5)
            if (groups == null || parts == null || parts.all { it.isEmpty() }) throw invalid("$name ${DURATION_FORMS}, got ${describe(value)}")
            val negative = groups[1].isNotEmpty()
            if (negative && !signed) throw invalid("$name must not be negative, got ${describe(value)}")
            val amounts = parts.map { part ->
                if (part.isEmpty()) 0L else part.toLongOrNull()?.takeIf { it <= MAX_DURATION_PART } ?: throw invalid("$name is out of range, got ${describe(value)}")
            }
            val millis = (amounts[0] * 3600L + amounts[1] * 60L + amounts[2]) * 1000L
            if (negative) -millis else millis
        }
        else -> throw invalid("$name ${DURATION_FORMS}, got ${describe(value)}")
    }

    // ------------------------------------------------------------------ holidays and beforeRing (P8.4, P8.5)

    /**
     * A holiday region (derived decision T200): an ISO 3166-1 alpha-2 code, upper-cased, optionally followed by `-` and a
     * subdivision code of the holiday data kept as written (`"CN"`, `"us-CA"` becomes `"US-CA"`, `"AU-NSW Western"`,
     * `"BE-Flemish"`): the subdivision codes come from the upstream data unchanged, so the host only checks their shape
     * (1 - 64 characters, no control characters, no surrounding spaces) and the plugin answers an unknown region.
     *
     * zh-CN: 节假日地区 (派生决定 T200): ISO 3166-1 两位字母代码 (转为大写), 可在 `-` 后跟节假日数据中的下级地区代码 (保持原样: `"CN"`, `"us-CA"` 成为
     * `"US-CA"`, `"AU-NSW Western"`, `"BE-Flemish"`): 下级地区代码原样来自上游数据, 宿主只检查形状 (1 - 64 个字符, 无控制字符, 前后无空格),
     * 未知地区由插件应答.
     */
    fun region(name: String, value: Any?): String {
        val text = string(name, value).trim()
        val cut = text.indexOf('-')
        val country = if (cut < 0) text else text.substring(0, cut)
        val subdivision = if (cut < 0) null else text.substring(cut + 1)
        val shaped = COUNTRY_PATTERN.matches(country) && (
            subdivision == null || subdivision.isNotEmpty() && subdivision.length <= MAX_SUBDIVISION_CHARS &&
                subdivision == subdivision.trim() && subdivision.none { Character.isISOControl(it) }
            )
        if (!shaped) {
            throw invalid("$name must be an ISO 3166-1 alpha-2 code, optionally with \"-\" and a subdivision code of the holiday data (\"CN\", \"US-CA\"), got ${describe(value)}")
        }
        return country.uppercase(Locale.ROOT) + (subdivision?.let { "-$it" } ?: "")
    }

    /** An optional holiday region; null uses the plugin's default region. zh-CN: 可选的节假日地区; null 使用插件的默认地区. */
    fun optionalRegion(value: Any?): String? = value?.let { region("region", it) }

    /**
     * The date of `alarms.holidays.isHoliday` / `isWorkday` (T201): omitted or null is today in the device zone, a
     * `"YYYY-MM-DD"` string is taken as written, a Date or a timestamp gives its local date in the device zone.
     *
     * zh-CN: `alarms.holidays.isHoliday` / `isWorkday` 的日期 (T201): 省略或 null 为设备时区的今天, `"YYYY-MM-DD"` 字符串按原样,
     * Date 或时间戳取其在设备时区的本地日期.
     */
    fun holidayDate(value: Any?): String = when (value) {
        null -> Instant.ofEpochMilli(env.now()).atZone(env.deviceZone()).toLocalDate().toString()
        else -> date("date", value, env.deviceZone)
    }

    /** The year of `alarms.holidays.list` (T202): an integer from 1 to 9999. zh-CN: `alarms.holidays.list` 的年份 (T202): 1 - 9999 的整数. */
    fun holidayYear(value: Any?): Int = int("year", value, 1, 9999)

    /**
     * The reason of `AlarmEvent.skip(reason?)` (T208): a string of at most 100 characters (`LIMIT_EXCEEDED` above),
     * trimmed; omitted, null or blank sends no reason.
     *
     * zh-CN: `AlarmEvent.skip(reason?)` 的原因 (T208): 至多 100 个字符的字符串 (超过为 `LIMIT_EXCEEDED`), 去掉首尾空白; 省略, null 或空白时不发送原因.
     */
    fun skipReason(value: Any?): String? = value?.let { text("reason", string("reason", it).trim(), AlarmLimits.MAX_LABEL_CHARS) }?.takeIf { it.isNotEmpty() }

    /**
     * The overrides of `AlarmEvent.ring(overrides?)` (T208): `label`, `sound`, `vibrate` and `speak` checked as the
     * timer options are (protocol "beforeRing"); null or `{}` rings as configured.
     *
     * zh-CN: `AlarmEvent.ring(overrides?)` 的覆盖 (T208): `label`, `sound`, `vibrate` 与 `speak` 按计时器选项的规则检查 (协议 "beforeRing");
     * null 或 `{}` 按原设置响铃.
     */
    fun ringOverrides(input: Any?): Normalized {
        if (input == null) return Normalized(emptyMap(), null)
        val options = objectOf("ring overrides", input)
        rejectUnknown(options, RING_OVERRIDE_KEYS, "")
        val wire = LinkedHashMap<String, Any?>()
        val ringtoneFile = ringContent(options, wire)
        return Normalized(wire, ringtoneFile)
    }

    // ------------------------------------------------------------------ alarm options

    private fun alarm(input: Any?, what: String, snapshotSupplier: (() -> Map<String, Any?>)?): Normalized {
        val patch = snapshotSupplier != null
        val options = objectOf(what, input)
        rejectUnknown(options, OPTION_KEYS, "")
        val stored: Map<String, Any?> by lazy { snapshotSupplier?.invoke() ?: emptyMap() }
        fun has(key: String) = options.containsKey(key)

        for (key in NOT_NULL_KEYS) if (has(key) && options[key] == null) throw invalid("$key cannot be null")
        if (has("time") && has("at")) throw invalid("time and at are exclusive")
        if (!patch && !has("time") && !has("at")) throw invalid("$what need time or at")
        if (has("at") && options["repeat"] != null) throw invalid("at is a one-shot moment and cannot repeat (use time with repeat)")
        if (has("at") && has("date")) throw invalid("at already holds the date (use time with date)")

        val wire = LinkedHashMap<String, Any?>()
        var ringtoneFile: String? = null
        val timeZone: String? = options["timeZone"]?.let { timeZone(it) }
        val zone: ZoneId by lazy {
            when {
                timeZone != null -> ZoneId.of(timeZone)
                has("timeZone") || !patch -> env.deviceZone()
                else -> (stored[AlarmOptionKeys.TIME_ZONE] as? String)?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: env.deviceZone()
            }
        }

        options["time"]?.let {
            val time = time(it)
            wire[AlarmOptionKeys.HOUR] = time[0]
            wire[AlarmOptionKeys.MINUTE] = time[1]
            wire[AlarmOptionKeys.SECOND] = time[2]
        }
        options["date"]?.let { wire[AlarmOptionKeys.DATE] = date("date", it) { zone } }
        options["at"]?.let { wire[AlarmOptionKeys.AT] = moment("at", it) }
        var repeat: String? = null
        if (has("repeat")) {
            repeat = options["repeat"]?.let { AlarmRepeatRules.normalize(it) }
            put(wire, AlarmOptionKeys.REPEAT, repeat, patch)
        }
        if (has("exclude")) put(wire, AlarmOptionKeys.EXCLUDE, options["exclude"]?.let { exclude(it) { zone } }, patch)
        if (has("timeZone")) put(wire, AlarmOptionKeys.TIME_ZONE, timeZone, patch)
        if (has("holidays")) {
            val holidays = options["holidays"]?.let { value ->
                val merged = merge(AlarmOptionKeys.HOLIDAYS, holidays(value), HOLIDAY_GROUP, patch) { stored }
                val mode = merged[AlarmOptionKeys.HOLIDAY_MODE] ?: throw invalid("holidays.mode is required")
                if (mode == AlarmContract.HOLIDAY_MODE_WORKDAYS && (has("repeat") || !patch)) checkWorkdays(repeat)
                merged
            }
            put(wire, AlarmOptionKeys.HOLIDAYS, holidays, patch)
        }
        if (has("label")) put(wire, AlarmOptionKeys.LABEL, options["label"]?.let { text("label", it, AlarmLimits.MAX_LABEL_CHARS) }, patch)
        options["enabled"]?.let { wire[AlarmOptionKeys.ENABLED] = bool("enabled", it) }
        if (has("tag")) put(wire, AlarmOptionKeys.TAG, options["tag"]?.let { text("tag", it, AlarmLimits.MAX_TAG_CHARS) }, patch)
        if (has("sound")) {
            val sound = options["sound"]?.let { value ->
                val (group, file) = sound(value)
                ringtoneFile = file
                merge(AlarmOptionKeys.SOUND, group, SOUND_GROUP, patch) { stored }
            }
            put(wire, AlarmOptionKeys.SOUND, sound, patch)
        }
        options["vibrate"]?.let { vibrate(wire, it, patch) }
        if (has("speak")) {
            val speak = options["speak"]?.let { value ->
                val merged = merge(AlarmOptionKeys.SPEAK, speak(value), SPEAK_GROUP, patch) { stored }
                if (merged[AlarmOptionKeys.SPEAK_TEXT] == null) throw invalid("speak.text is required")
                merged
            }
            put(wire, AlarmOptionKeys.SPEAK, speak, patch)
        }
        if (has("snooze")) put(wire, AlarmOptionKeys.SNOOZE, options["snooze"]?.let { merge(AlarmOptionKeys.SNOOZE, snooze(it), SNOOZE_GROUP, patch) { stored } }, patch)
        if (has("autoSilenceMinutes")) {
            val minutes = options["autoSilenceMinutes"]?.let { int("autoSilenceMinutes", it, AlarmLimits.MIN_AUTO_SILENCE_MINUTES, AlarmLimits.MAX_AUTO_SILENCE_MINUTES) }
            put(wire, AlarmOptionKeys.AUTO_SILENCE_MINUTES, minutes, patch)
        }
        if (has("dismiss")) put(wire, AlarmOptionKeys.DISMISS, options["dismiss"]?.let { merge(AlarmOptionKeys.DISMISS, dismiss(it), DISMISS_GROUP, patch) { stored } }, patch)
        if (patch && wire.isEmpty()) throw invalid("patch has nothing to change")
        return Normalized(wire, ringtoneFile)
    }

    /** A cleared option is sent as null in a patch and left out of new options. zh-CN: 清除的选项在 patch 中以 null 发送, 在新建选项中略去. */
    private fun put(wire: MutableMap<String, Any?>, key: String, value: Any?, patch: Boolean) {
        if (value != null || patch) wire[key] = value
    }

    /**
     * [partial] merged over the stored group of [key] when it is a patch and [partial] lacks some of [groupKeys]; null
     * members of [partial] drop the stored member (back to the plugin default).
     *
     * zh-CN: 当为 patch 且 [partial] 缺少 [groupKeys] 中的某些键时, 把 [partial] 合并到 [key] 的已存分组之上; [partial] 中为 null 的成员删除已存成员
     * (回到插件默认值).
     */
    private fun merge(key: String, partial: Map<String, Any?>, groupKeys: Set<String>, patch: Boolean, stored: () -> Map<String, Any?>): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        if (patch && !partial.keys.containsAll(groupKeys)) {
            (stored()[key] as? Map<*, *>)?.forEach { (k, v) -> out[k.toString()] = v }
        }
        out.putAll(partial)
        out.entries.removeAll { it.value == null }
        return out
    }

    private fun time(value: Any?): IntArray = when (value) {
        is String -> {
            val match = TIME_PATTERN.matchEntire(value.trim()) ?: throw invalid("time must be \"HH:mm\" or \"HH:mm:ss\", got ${describe(value)}")
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            val second = match.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: 0
            if (hour > 23 || minute > 59 || second > 59) throw invalid("time is out of range (00:00:00 - 23:59:59), got ${describe(value)}")
            intArrayOf(hour, minute, second)
        }
        is Map<*, *> -> {
            rejectUnknown(value, TIME_KEYS, "time.")
            intArrayOf(
                int("time.hour", value["hour"] ?: throw invalid("time.hour is required"), 0, 23),
                int("time.minute", value["minute"] ?: throw invalid("time.minute is required"), 0, 59),
                value["second"]?.let { int("time.second", it, 0, 59) } ?: 0,
            )
        }
        else -> throw invalid("time must be \"HH:mm\", \"HH:mm:ss\" or { hour, minute, second? }, got ${describe(value)}")
    }

    private fun date(name: String, value: Any?, zone: () -> ZoneId): String = when (value) {
        is String -> {
            val text = value.trim()
            if (!DATE_PATTERN.matches(text)) throw invalid("$name must be \"YYYY-MM-DD\", a Date or a timestamp, got ${describe(value)}")
            try {
                LocalDate.parse(text).toString()
            } catch (_: Exception) {
                throw invalid("$name is not a valid date, got ${describe(value)}")
            }
        }
        is Number -> Instant.ofEpochMilli(moment(name, value)).atZone(zone()).toLocalDate().toString()
        else -> throw invalid("$name must be \"YYYY-MM-DD\", a Date or a timestamp, got ${describe(value)}")
    }

    private fun moment(name: String, value: Any?): Long {
        val number = (value as? Number)?.toDouble()
        if (number == null || number.isNaN() || number.isInfinite()) throw invalid("$name must be a Date or a timestamp, got ${describe(value)}")
        return number.toLong()
    }

    private fun exclude(value: Any?, zone: () -> ZoneId): List<String> {
        val list = value as? List<*> ?: throw invalid("exclude must be an array of \"YYYY-MM-DD\" dates, got ${describe(value)}")
        val dates = list.map { date("exclude[]", it, zone) }.distinct().sorted()
        if (dates.size > AlarmLimits.MAX_EXCLUDE_DATES) throw limit("exclude has ${dates.size} dates, at most ${AlarmLimits.MAX_EXCLUDE_DATES}")
        return dates
    }

    private fun timeZone(value: Any?): String {
        val text = string("timeZone", value).trim()
        try {
            ZoneId.of(text)
        } catch (_: Exception) {
            throw invalid("timeZone is not a known IANA zone id, got ${describe(value)}")
        }
        return text
    }

    private fun holidays(value: Any?): Map<String, Any?> {
        val map = objectOf("holidays", value)
        rejectUnknown(map, HOLIDAYS_KEYS, "holidays.")
        val out = LinkedHashMap<String, Any?>()
        if (map.containsKey("region")) {
            out[AlarmOptionKeys.HOLIDAY_REGION] = map["region"]?.let {
                region("holidays.region", it)
            }
        }
        map["mode"]?.let { out[AlarmOptionKeys.HOLIDAY_MODE] = choice("holidays.mode", it, AlarmContract.HOLIDAY_MODES) }
        return out
    }

    private fun checkWorkdays(repeat: String?) {
        if (repeat == null) return
        val parts = AlarmRepeatRules.parts(repeat)
        if (parts.keys != setOf("FREQ") || parts["FREQ"] != "DAILY") {
            throw invalid("holidays mode 'workdays' needs repeat omitted or daily with interval 1 (it adds the makeup workdays outside the weekday rule), got repeat \"$repeat\"")
        }
    }

    private fun sound(value: Any?): Pair<Map<String, Any?>, String?> {
        val map = objectOf("sound", value)
        rejectUnknown(map, SOUND_KEYS, "sound.")
        val out = LinkedHashMap<String, Any?>()
        var file: String? = null
        if (map.containsKey("source")) {
            out[AlarmOptionKeys.SOUND_SOURCE] = map["source"]?.let { source ->
                val text = string("sound.source", source).trim()
                when {
                    text.isEmpty() -> throw invalid("sound.source is empty")
                    text == AlarmContract.SOUND_DEFAULT || text == AlarmContract.SOUND_SILENT -> text
                    text.startsWith("file:", ignoreCase = true) -> localFile(fileUriPath(text)).also { file = it }
                    URI_PATTERN.containsMatchIn(text) -> text
                    else -> localFile(text).also { file = it }
                }
            }
        }
        if (map.containsKey("volume")) out[AlarmOptionKeys.SOUND_VOLUME] = map["volume"]?.let { number("sound.volume", it, AlarmLimits.MIN_VOLUME, AlarmLimits.MAX_VOLUME) }
        if (map.containsKey("rampSeconds")) out[AlarmOptionKeys.SOUND_RAMP_SECONDS] = map["rampSeconds"]?.let { int("sound.rampSeconds", it, 0, AlarmLimits.MAX_RAMP_SECONDS) }
        return out to file
    }

    private fun fileUriPath(text: String): String = try {
        URI(text).path?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException()
    } catch (_: Exception) {
        throw invalid("sound.source is not a valid file uri, got \"$text\"")
    }

    private fun localFile(path: String): String {
        val resolved = env.resolvePath(path)
        val size = env.fileSize(resolved) ?: throw failure(AlarmErrorCodes.IO_FAILED, "sound.source: no readable file at $resolved")
        if (size > AlarmLimits.MAX_RINGTONE_BYTES) throw limit("sound.source: the file has $size bytes, at most ${AlarmLimits.MAX_RINGTONE_BYTES} (20 MiB)")
        return resolved
    }

    /** `vibrate`: a boolean, or a pattern that also turns vibration on; a patch with a boolean clears the stored pattern. zh-CN: `vibrate`: 布尔值, 或同时开启振动的节奏; patch 中的布尔值清除已存节奏. */
    private fun vibrate(wire: MutableMap<String, Any?>, value: Any, patch: Boolean) {
        when (value) {
            is Boolean -> {
                wire[AlarmOptionKeys.VIBRATE] = value
                if (patch) wire[AlarmOptionKeys.VIBRATE_PATTERN] = null
            }
            is List<*> -> {
                wire[AlarmOptionKeys.VIBRATE] = true
                wire[AlarmOptionKeys.VIBRATE_PATTERN] = vibratePattern(value)
            }
            else -> throw invalid("vibrate must be a boolean or an array of milliseconds, got ${describe(value)}")
        }
    }

    private fun vibratePattern(list: List<*>): LongArray {
        if (list.isEmpty()) throw invalid("vibrate is an empty array")
        if (list.size > AlarmLimits.MAX_VIBRATE_PATTERN) throw limit("vibrate has ${list.size} entries, at most ${AlarmLimits.MAX_VIBRATE_PATTERN}")
        return LongArray(list.size) { index ->
            val millis = integral("vibrate[$index]", list[index])
            if (millis < 0) throw invalid("vibrate[$index] must not be negative, got ${describe(list[index])}")
            millis
        }
    }

    private fun speak(value: Any?): Map<String, Any?> {
        val map = objectOf("speak", value)
        rejectUnknown(map, SPEAK_KEYS, "speak.")
        val out = LinkedHashMap<String, Any?>()
        if (map.containsKey("text")) {
            out[AlarmOptionKeys.SPEAK_TEXT] = map["text"]?.let {
                text("speak.text", it, AlarmLimits.MAX_SPEAK_TEXT_CHARS).also { text -> if (text.isBlank()) throw invalid("speak.text is empty") }
            }
        }
        if (map.containsKey("engine")) out[AlarmOptionKeys.SPEAK_ENGINE] = map["engine"]?.let { nonEmpty("speak.engine", it) }
        if (map.containsKey("language")) out[AlarmOptionKeys.SPEAK_LANGUAGE] = map["language"]?.let { nonEmpty("speak.language", it) }
        if (map.containsKey("rate")) out[AlarmOptionKeys.SPEAK_RATE] = map["rate"]?.let { positive("speak.rate", it) }
        if (map.containsKey("pitch")) out[AlarmOptionKeys.SPEAK_PITCH] = map["pitch"]?.let { positive("speak.pitch", it) }
        if (map.containsKey("mode")) out[AlarmOptionKeys.SPEAK_MODE] = map["mode"]?.let { choice("speak.mode", it, AlarmContract.SPEAK_MODES) }
        if (map.containsKey("repeatInterval")) {
            out[AlarmOptionKeys.SPEAK_REPEAT_INTERVAL] = map["repeatInterval"]?.let { int("speak.repeatInterval", it, 0, AlarmLimits.MAX_SPEAK_REPEAT_INTERVAL_SECONDS) }
        }
        return out
    }

    private fun snooze(value: Any?): Map<String, Any?> = when (value) {
        is Boolean -> linkedMapOf(AlarmOptionKeys.SNOOZE_ENABLED to value)
        is Map<*, *> -> {
            rejectUnknown(value, SNOOZE_KEYS, "snooze.")
            LinkedHashMap<String, Any?>().apply {
                put(AlarmOptionKeys.SNOOZE_ENABLED, true)
                if (value.containsKey("minutes")) put(AlarmOptionKeys.SNOOZE_MINUTES, value["minutes"]?.let { int("snooze.minutes", it, AlarmLimits.MIN_SNOOZE_MINUTES, AlarmLimits.MAX_SNOOZE_MINUTES) })
                if (value.containsKey("max")) put(AlarmOptionKeys.SNOOZE_MAX, value["max"]?.let { int("snooze.max", it, 1, AlarmLimits.MAX_SNOOZE_MAX) })
            }
        }
        else -> throw invalid("snooze must be false, true or { minutes?, max? }, got ${describe(value)}")
    }

    private fun dismiss(value: Any?): Map<String, Any?> {
        val map = objectOf("dismiss", value)
        rejectUnknown(map, DISMISS_KEYS, "dismiss.")
        val out = LinkedHashMap<String, Any?>()
        if (map.containsKey("challenge")) out[AlarmOptionKeys.CHALLENGE] = map["challenge"]?.let { choice("dismiss.challenge", it, AlarmContract.CHALLENGES) }
        map["math"]?.let { math ->
            val group = objectOf("dismiss.math", math)
            rejectUnknown(group, MATH_KEYS, "dismiss.math.")
            if (group.containsKey("difficulty")) {
                out[AlarmOptionKeys.MATH_DIFFICULTY] = group["difficulty"]?.let { int("dismiss.math.difficulty", it, AlarmLimits.MIN_MATH_DIFFICULTY, AlarmLimits.MAX_MATH_DIFFICULTY) }
            }
            if (group.containsKey("count")) out[AlarmOptionKeys.MATH_COUNT] = group["count"]?.let { int("dismiss.math.count", it, 1, AlarmLimits.MAX_MATH_COUNT) }
        }
        map["shake"]?.let { shake ->
            val group = objectOf("dismiss.shake", shake)
            rejectUnknown(group, COUNT_KEYS, "dismiss.shake.")
            if (group.containsKey("count")) out[AlarmOptionKeys.SHAKE_COUNT] = group["count"]?.let { int("dismiss.shake.count", it, 1, AlarmLimits.MAX_SHAKE_COUNT) }
        }
        map["type"]?.let { type ->
            val group = objectOf("dismiss.type", type)
            rejectUnknown(group, TEXT_KEYS, "dismiss.type.")
            if (group.containsKey("text")) {
                out[AlarmOptionKeys.TYPE_TEXT] = group["text"]?.let {
                    text("dismiss.type.text", it, AlarmLimits.MAX_TYPE_TEXT_CHARS).also { text -> if (text.isBlank()) throw invalid("dismiss.type.text is empty") }
                }
            }
        }
        map["script"]?.let { script ->
            val group = objectOf("dismiss.script", script)
            rejectUnknown(group, FALLBACK_KEYS, "dismiss.script.")
            if (group.containsKey("fallback")) {
                out[AlarmOptionKeys.SCRIPT_FALLBACK] = group["fallback"]?.let { choice("dismiss.script.fallback", it, AlarmContract.CHALLENGE_FALLBACKS) }
            }
        }
        if (map.containsKey("allowSnooze")) out[AlarmOptionKeys.ALLOW_SNOOZE] = map["allowSnooze"]?.let { bool("dismiss.allowSnooze", it) }
        return out
    }

    // ------------------------------------------------------------------ value checks

    private fun objectOf(name: String, value: Any?): Map<String, Any?> {
        val map = value as? Map<*, *> ?: throw invalid("$name must be an object, got ${describe(value)}")
        return LinkedHashMap<String, Any?>().apply { map.forEach { (key, member) -> put(key.toString(), member) } }
    }

    private fun rejectUnknown(map: Map<*, *>, allowed: Set<String>, prefix: String) {
        val unknown = map.keys.map { it.toString() }.filter { it !in allowed }
        if (unknown.isEmpty()) return
        val noun = if (unknown.size == 1) "option" else "options"
        throw invalid("unknown $noun ${unknown.joinToString(", ") { prefix + it }} (known: ${allowed.joinToString(", ")})")
    }

    private fun listOrSingle(value: Any?): List<Any?> = if (value is List<*>) value else listOf(value)

    private fun string(name: String, value: Any?): String = value as? String ?: throw invalid("$name must be a string, got ${describe(value)}")

    private fun nonEmpty(name: String, value: Any?): String = string(name, value).trim().also { if (it.isEmpty()) throw invalid("$name is empty") }

    private fun text(name: String, value: Any?, max: Int): String {
        val text = string(name, value)
        val length = text.codePointCount(0, text.length)
        if (length > max) throw limit("$name has $length characters, at most $max")
        return text
    }

    private fun bool(name: String, value: Any?): Boolean = value as? Boolean ?: throw invalid("$name must be a boolean, got ${describe(value)}")

    private fun choice(name: String, value: Any?, choices: Set<String>): String {
        val text = string(name, value)
        if (text !in choices) throw invalid("$name must be ${oneOf(choices)}, got ${describe(value)}")
        return text
    }

    private fun integral(name: String, value: Any?): Long {
        val number = (value as? Number)?.toDouble()
        if (number == null || number.isNaN() || number.isInfinite() || number != Math.floor(number)) throw invalid("$name must be an integer, got ${describe(value)}")
        return number.toLong()
    }

    private fun int(name: String, value: Any?, min: Int, max: Int): Int {
        val number = integral(name, value)
        if (number < min || number > max) throw invalid("$name must be $min - $max, got ${describe(value)}")
        return number.toInt()
    }

    private fun number(name: String, value: Any?, min: Double, max: Double): Double {
        val number = (value as? Number)?.toDouble()
        if (number == null || number.isNaN() || number < min || number > max) throw invalid("$name must be a number from $min to $max, got ${describe(value)}")
        return number
    }

    private fun positive(name: String, value: Any?): Double {
        val number = (value as? Number)?.toDouble()
        if (number == null || number.isNaN() || number.isInfinite() || number <= 0) throw invalid("$name must be a positive number, got ${describe(value)}")
        return number
    }

    private fun oneOf(choices: Set<String>): String = choices.joinToString(", ") { "'$it'" }

    private fun describe(value: Any?): String = AlarmRepeatRules.describe(value)

    private fun invalid(message: String): AlarmPluginException = failure(AlarmErrorCodes.INVALID_OPTIONS, message)

    private fun limit(message: String): AlarmPluginException = failure(AlarmErrorCodes.LIMIT_EXCEEDED, message)

    private fun failure(code: String, message: String): AlarmPluginException = AlarmErrorMapper.failure(code, message)

    companion object {

        /** The `AlarmOptions` keys of appendix A 4.2. zh-CN: 附录 A 4.2 的 `AlarmOptions` 键. */
        val OPTION_KEYS: Set<String> = linkedSetOf(
            "time", "date", "at", "repeat", "exclude", "timeZone", "holidays", "label", "enabled", "tag",
            "sound", "vibrate", "speak", "snooze", "autoSilenceMinutes", "dismiss",
        )

        /** The `TimerOptions` keys (protocol "Timers and the stopwatch"). zh-CN: `TimerOptions` 的键. */
        val TIMER_OPTION_KEYS: Set<String> = linkedSetOf("label", "sound", "vibrate", "speak", "autoSilenceMinutes")

        /** The keys of `AlarmEvent.ring(overrides)` (protocol "beforeRing"). zh-CN: `AlarmEvent.ring(overrides)` 的键. */
        val RING_OVERRIDE_KEYS: Set<String> = linkedSetOf("label", "sound", "vibrate", "speak")

        /** The longest subdivision code accepted in a holiday region. zh-CN: 节假日地区中可接受的最长下级地区代码. */
        const val MAX_SUBDIVISION_CHARS = 64

        /** The most negative `addTime` amount: -(100 h - 1 s). zh-CN: `addTime` 最小的负值: -(100 h - 1 s). */
        const val MIN_ADD_MILLIS: Long = AlarmLimits.MIN_TIMER_MILLIS - AlarmLimits.MAX_TIMER_MILLIS

        /** A duration part above this is out of every range, so the sum cannot overflow. zh-CN: 超过此值的时长分量必然越界, 求和因此不会溢出. */
        private const val MAX_DURATION_PART = 1_000_000_000L

        private const val DURATION_FORMS = "must be integral milliseconds or a duration such as \"25m\", \"1h30m\" or \"90s\""

        private val NOT_NULL_KEYS = listOf("time", "at", "date", "enabled", "vibrate")
        private val FILTER_KEYS = linkedSetOf("source", "tag", "enabled", "label")
        private val BIND_KEYS = linkedSetOf("events", "leadSeconds")
        private val TIME_KEYS = linkedSetOf("hour", "minute", "second")
        private val HOLIDAYS_KEYS = linkedSetOf("region", "mode")
        private val SOUND_KEYS = linkedSetOf("source", "volume", "rampSeconds")
        private val SPEAK_KEYS = linkedSetOf("text", "engine", "language", "rate", "pitch", "mode", "repeatInterval")
        private val SNOOZE_KEYS = linkedSetOf("minutes", "max")
        private val DISMISS_KEYS = linkedSetOf("challenge", "math", "shake", "type", "script", "allowSnooze")
        private val MATH_KEYS = linkedSetOf("difficulty", "count")
        private val COUNT_KEYS = linkedSetOf("count")
        private val TEXT_KEYS = linkedSetOf("text")
        private val FALLBACK_KEYS = linkedSetOf("fallback")

        private val HOLIDAY_GROUP = setOf(AlarmOptionKeys.HOLIDAY_REGION, AlarmOptionKeys.HOLIDAY_MODE)
        private val SOUND_GROUP = setOf(AlarmOptionKeys.SOUND_SOURCE, AlarmOptionKeys.SOUND_VOLUME, AlarmOptionKeys.SOUND_RAMP_SECONDS)
        private val SPEAK_GROUP = setOf(
            AlarmOptionKeys.SPEAK_TEXT, AlarmOptionKeys.SPEAK_ENGINE, AlarmOptionKeys.SPEAK_LANGUAGE, AlarmOptionKeys.SPEAK_RATE,
            AlarmOptionKeys.SPEAK_PITCH, AlarmOptionKeys.SPEAK_MODE, AlarmOptionKeys.SPEAK_REPEAT_INTERVAL,
        )
        private val SNOOZE_GROUP = setOf(AlarmOptionKeys.SNOOZE_ENABLED, AlarmOptionKeys.SNOOZE_MINUTES, AlarmOptionKeys.SNOOZE_MAX)
        private val DISMISS_GROUP = setOf(
            AlarmOptionKeys.CHALLENGE, AlarmOptionKeys.MATH_DIFFICULTY, AlarmOptionKeys.MATH_COUNT, AlarmOptionKeys.SHAKE_COUNT,
            AlarmOptionKeys.TYPE_TEXT, AlarmOptionKeys.SCRIPT_FALLBACK, AlarmOptionKeys.ALLOW_SNOOZE,
        )

        private val TIME_PATTERN = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$")
        private val DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val COUNTRY_PATTERN = Regex("^[A-Za-z]{2}$")
        private val URI_PATTERN = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
        private val DURATION_PATTERN = Regex("^\\s*(-)?\\s*(?:(\\d+)\\s*h)?\\s*(?:(\\d+)\\s*m)?\\s*(?:(\\d+)\\s*s)?\\s*$", RegexOption.IGNORE_CASE)
    }
}
