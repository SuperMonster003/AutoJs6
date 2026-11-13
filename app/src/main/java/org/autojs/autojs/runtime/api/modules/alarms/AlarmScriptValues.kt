package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmBinding
import org.autojs.autojs.core.plugin.alarm.AlarmCapabilities
import org.autojs.autojs.core.plugin.alarm.AlarmPlainValues
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.autojs.plugin.alarm.api.AlarmResultKeys
import java.util.Locale
import java.util.regex.Pattern

/**
 * A script `RegExp` in the value tree of the `alarms` module; only `filter.label` accepts it.
 *
 * zh-CN: `alarms` 模块值树中的脚本 `RegExp`; 只有 `filter.label` 接受它.
 */
internal class AlarmScriptRegex(val pattern: Pattern, private val literal: String) {
    override fun toString(): String = literal
}

/**
 * A script value with no place in an option (a function, a Java object, ...); [description] names it in the error.
 *
 * zh-CN: 在选项里没有位置的脚本值 (函数, Java 对象等); [description] 在错误信息里指称它.
 */
internal class AlarmScriptOpaque(private val description: String) {
    override fun toString(): String = description
}

/**
 * How the plugin's answers look to a script (3-Chime Alarm roadmap P1.4, appendix A 4.5 / 5.3): an alarm snapshot reads
 * `time` (`"HH:mm"`, `"HH:mm:ss"` when the second is not zero) instead of `hour` / `minute` / `second`, `vibrate` as the
 * pattern array or a boolean, `snooze` as `false` or `{ minutes, max }` and `dismiss` in the nested script form; the
 * snapshot keys of appendix A 4.5 and every option key are always present (null when the plugin left them out, `enabled`
 * defaults to true), and keys this host does not know pass through unchanged. Pure Kotlin.
 *
 * zh-CN: 插件应答在脚本眼中的样子 (3-Chime Alarm 路线图 P1.4, 附录 A 4.5 / 5.3): 闹钟快照以 `time` (`"HH:mm"`, 秒不为零时为 `"HH:mm:ss"`)
 * 代替 `hour` / `minute` / `second`, `vibrate` 为节奏数组或布尔值, `snooze` 为 `false` 或 `{ minutes, max }`, `dismiss` 为嵌套的脚本形式;
 * 附录 A 4.5 的快照键与每个选项键总是存在 (插件省略时为 null, `enabled` 默认为 true), 本宿主不认识的键原样透传. 纯 Kotlin.
 */
internal object AlarmScriptValues {

    private val CONSUMED = setOf(
        AlarmOptionKeys.ID, AlarmOptionKeys.HOUR, AlarmOptionKeys.MINUTE, AlarmOptionKeys.SECOND, AlarmOptionKeys.DATE, AlarmOptionKeys.AT,
        AlarmOptionKeys.REPEAT, "repeatText", AlarmOptionKeys.EXCLUDE, AlarmOptionKeys.TIME_ZONE, AlarmOptionKeys.HOLIDAYS, AlarmOptionKeys.LABEL,
        AlarmOptionKeys.ENABLED, AlarmOptionKeys.TAG, AlarmOptionKeys.SOUND, AlarmOptionKeys.VIBRATE, AlarmOptionKeys.VIBRATE_PATTERN,
        AlarmOptionKeys.SPEAK, AlarmOptionKeys.SNOOZE, AlarmOptionKeys.AUTO_SILENCE_MINUTES, AlarmOptionKeys.DISMISS,
        "source", "updatedBy", "createdAt", "updatedAt", "nextTrigger", "skipping", "hasBindings",
    )

    /** The script view of an alarm snapshot. zh-CN: 闹钟快照的脚本视图. */
    fun alarm(wire: Map<String, Any?>): Map<String, Any?> {
        val plain = AlarmPlainValues.toPlain(wire)
        val out = LinkedHashMap<String, Any?>()
        out["id"] = plain[AlarmOptionKeys.ID]
        out["label"] = plain[AlarmOptionKeys.LABEL]
        val hour = intOf(plain[AlarmOptionKeys.HOUR])
        val minute = intOf(plain[AlarmOptionKeys.MINUTE])
        out["time"] = if (hour != null && minute != null) formatTime(hour, minute, intOf(plain[AlarmOptionKeys.SECOND]) ?: 0) else null
        out["date"] = plain[AlarmOptionKeys.DATE]
        out["at"] = plain[AlarmOptionKeys.AT]
        out["repeat"] = plain[AlarmOptionKeys.REPEAT]
        out["repeatText"] = plain["repeatText"]
        out["exclude"] = plain[AlarmOptionKeys.EXCLUDE]
        out["timeZone"] = plain[AlarmOptionKeys.TIME_ZONE]
        out["holidays"] = plain[AlarmOptionKeys.HOLIDAYS]
        out["enabled"] = plain[AlarmOptionKeys.ENABLED] ?: true
        out["tag"] = plain[AlarmOptionKeys.TAG]
        out["sound"] = plain[AlarmOptionKeys.SOUND]
        out["vibrate"] = (plain[AlarmOptionKeys.VIBRATE_PATTERN] as? List<*>)?.takeIf { it.isNotEmpty() } ?: plain[AlarmOptionKeys.VIBRATE]
        out["speak"] = plain[AlarmOptionKeys.SPEAK]
        out["snooze"] = (plain[AlarmOptionKeys.SNOOZE] as? Map<*, *>)?.let(::snooze)
        out["autoSilenceMinutes"] = plain[AlarmOptionKeys.AUTO_SILENCE_MINUTES]
        out["dismiss"] = (plain[AlarmOptionKeys.DISMISS] as? Map<*, *>)?.let(::dismiss)
        out["source"] = plain["source"]
        out["updatedBy"] = plain["updatedBy"]
        out["createdAt"] = plain["createdAt"]
        out["updatedAt"] = plain["updatedAt"]
        out["nextTrigger"] = plain["nextTrigger"]
        out["skipping"] = plain["skipping"] ?: false
        out["hasBindings"] = plain["hasBindings"] ?: false
        plain.forEach { (key, value) -> if (key !in CONSUMED) out[key] = value }
        return out
    }

    /**
     * The script view of a timer snapshot (derived decision T134): `id`, `label`, `durationMillis`, `remainingMillis`,
     * `state`, `endsAt` and the timer options `sound`, `vibrate` (the pattern array or a boolean), `speak`,
     * `autoSilenceMinutes` are always present (null when the plugin left them out); unknown keys pass through.
     *
     * zh-CN: 计时器快照的脚本视图 (派生决定 T134): `id`, `label`, `durationMillis`, `remainingMillis`, `state`, `endsAt` 与计时器选项 `sound`,
     * `vibrate` (节奏数组或布尔值), `speak`, `autoSilenceMinutes` 总是存在 (插件省略时为 null); 未知键透传.
     */
    fun timer(wire: Map<String, Any?>): Map<String, Any?> {
        val plain = AlarmPlainValues.toPlain(wire)
        val out = LinkedHashMap<String, Any?>()
        out["id"] = plain[AlarmResultKeys.ID]
        out["label"] = plain[AlarmOptionKeys.LABEL]
        out["durationMillis"] = plain[AlarmResultKeys.DURATION_MILLIS]
        out["remainingMillis"] = plain[AlarmResultKeys.REMAINING_MILLIS]
        out["state"] = plain[AlarmResultKeys.STATE]
        out["endsAt"] = plain[AlarmResultKeys.ENDS_AT]
        out["sound"] = plain[AlarmOptionKeys.SOUND]
        out["vibrate"] = (plain[AlarmOptionKeys.VIBRATE_PATTERN] as? List<*>)?.takeIf { it.isNotEmpty() } ?: plain[AlarmOptionKeys.VIBRATE]
        out["speak"] = plain[AlarmOptionKeys.SPEAK]
        out["autoSilenceMinutes"] = plain[AlarmOptionKeys.AUTO_SILENCE_MINUTES]
        plain.forEach { (key, value) -> if (key !in TIMER_CONSUMED) out[key] = value }
        return out
    }

    /** `{ state, elapsedMillis, laps }` (`StopwatchState`), each lap as [lap]. zh-CN: `{ state, elapsedMillis, laps }` (`StopwatchState`), 每圈同 [lap]. */
    fun stopwatch(wire: Map<String, Any?>): Map<String, Any?> {
        val out = withKeys(wire, AlarmResultKeys.STATE, AlarmResultKeys.ELAPSED_MILLIS, AlarmResultKeys.LAPS)
        out[AlarmResultKeys.LAPS] = (out[AlarmResultKeys.LAPS] as? List<*>)?.mapNotNull { item ->
            (item as? Map<*, *>)?.let { lap -> lap(LinkedHashMap<String, Any?>().apply { lap.forEach { (key, value) -> put(key.toString(), value) } }) }
        }.orEmpty()
        return out
    }

    /** `{ index, lapMillis, totalMillis }` (`Lap`). zh-CN: `{ index, lapMillis, totalMillis }` (`Lap`). */
    fun lap(wire: Map<String, Any?>): Map<String, Any?> = withKeys(wire, AlarmResultKeys.LAP_INDEX, AlarmResultKeys.LAP_MILLIS, AlarmResultKeys.TOTAL_MILLIS)

    /** `{ alarmId, label, at }`. zh-CN: `{ alarmId, label, at }`. */
    fun occurrence(wire: Map<String, Any?>): Map<String, Any?> = withKeys(wire, "alarmId", "label", "at")

    /** `{ id, kind, label, since, snoozed, snoozeCount, challenge }`. zh-CN: `{ id, kind, label, since, snoozed, snoozeCount, challenge }`. */
    fun ringing(wire: Map<String, Any?>): Map<String, Any?> = withKeys(wire, "id", "kind", "label", "since", "snoozed", "snoozeCount", "challenge")

    /** `{ uri, title, source, default }`. zh-CN: `{ uri, title, source, default }`. */
    fun ringtone(wire: Map<String, Any?>): Map<String, Any?> = withKeys(wire, "uri", "title", "source", "default")

    /** `{ alarmId, script, events, leadSeconds? }` (appendix A 5.3). zh-CN: `{ alarmId, script, events, leadSeconds? }` (附录 A 5.3). */
    fun binding(binding: AlarmBinding): Map<String, Any?> = AlarmPlainValues.toPlain(binding.toValues())

    /** The event as plain values, the form `execArgv.alarm` also has. zh-CN: 事件的纯值形式, 与 `execArgv.alarm` 相同. */
    fun event(values: Map<String, Any?>): Map<String, Any?> = AlarmPlainValues.toPlain(values)

    /**
     * A holiday region (T203): `{ code, name, years: [firstYear, lastYear], hasMakeupWorkdays }`, other keys passed through.
     *
     * zh-CN: 节假日地区 (T203): `{ code, name, years: [firstYear, lastYear], hasMakeupWorkdays }`, 其他键透传.
     */
    fun holidayRegion(wire: Map<String, Any?>): Map<String, Any?> {
        val plain = AlarmPlainValues.toPlain(wire)
        val out = LinkedHashMap<String, Any?>()
        out["code"] = plain[AlarmResultKeys.CODE]
        out["name"] = plain[AlarmResultKeys.NAME]
        out["years"] = listOf(plain[AlarmResultKeys.FIRST_YEAR], plain[AlarmResultKeys.LAST_YEAR])
        out["hasMakeupWorkdays"] = plain[AlarmResultKeys.HAS_MAKEUP_WORKDAYS] == true
        plain.forEach { (key, value) -> if (key !in out && key !in REGION_CONSUMED) out[key] = value }
        return out
    }

    /** A holiday entry `{ date, name, type }` (`holiday` or `workday`). zh-CN: 节假日条目 `{ date, name, type }` (`holiday` 或 `workday`). */
    fun holidayEntry(wire: Map<String, Any?>): Map<String, Any?> = withKeys(wire, AlarmResultKeys.DATE, AlarmResultKeys.NAME, "type")

    /** The holiday data info `{ version, source, updatedAt }` (T205), other keys passed through. zh-CN: 节假日数据信息 (T205), 其他键透传. */
    fun holidayInfo(wire: Map<String, Any?>): Map<String, Any?> = withKeys(wire, AlarmResultKeys.VERSION, AlarmResultKeys.DATA_SOURCE, AlarmResultKeys.UPDATED_AT)

    /** `alarms.capabilities()`: plugin and contract versions, permissions, features and the contract limits. zh-CN: 插件与契约版本, 权限, 功能与契约限制值. */
    fun capabilities(capabilities: AlarmCapabilities): Map<String, Any?> = linkedMapOf(
        "pluginVersionName" to capabilities.pluginVersionName,
        "pluginVersionCode" to capabilities.pluginVersionCode,
        "packageName" to capabilities.packageName,
        "contractVersion" to capabilities.contractVersion,
        "features" to capabilities.features,
        "permissions" to capabilities.permissions,
        "holidayDataVersion" to capabilities.holidayDataVersion,
        "warnings" to capabilities.warnings,
        "limits" to limits(),
    )

    /** The contract limits as `capabilities().limits`. zh-CN: 作为 `capabilities().limits` 的契约限制值. */
    fun limits(): Map<String, Any?> = linkedMapOf(
        "maxAlarms" to AlarmLimits.MAX_ALARMS,
        "maxEnabledAlarms" to AlarmLimits.MAX_ENABLED_ALARMS,
        "maxTimers" to AlarmLimits.MAX_TIMERS,
        "minTimerMillis" to AlarmLimits.MIN_TIMER_MILLIS,
        "maxTimerMillis" to AlarmLimits.MAX_TIMER_MILLIS,
        "maxStopwatchLaps" to AlarmLimits.MAX_STOPWATCH_LAPS,
        "maxBindingsPerAlarm" to AlarmLimits.MAX_BINDINGS_PER_ALARM,
        "maxLabelChars" to AlarmLimits.MAX_LABEL_CHARS,
        "maxTagChars" to AlarmLimits.MAX_TAG_CHARS,
        "maxSpeakTextChars" to AlarmLimits.MAX_SPEAK_TEXT_CHARS,
        "maxRingtoneBytes" to AlarmLimits.MAX_RINGTONE_BYTES,
        "maxPreviewCount" to AlarmLimits.MAX_PREVIEW_COUNT,
        "maxUpcomingCount" to AlarmLimits.MAX_UPCOMING_COUNT,
        "maxExcludeDates" to AlarmLimits.MAX_EXCLUDE_DATES,
        "maxVibratePattern" to AlarmLimits.MAX_VIBRATE_PATTERN,
        "minAutoSilenceMinutes" to AlarmLimits.MIN_AUTO_SILENCE_MINUTES,
        "maxAutoSilenceMinutes" to AlarmLimits.MAX_AUTO_SILENCE_MINUTES,
        "minSnoozeMinutes" to AlarmLimits.MIN_SNOOZE_MINUTES,
        "maxSnoozeMinutes" to AlarmLimits.MAX_SNOOZE_MINUTES,
        "maxSnoozeCount" to AlarmLimits.MAX_SNOOZE_MAX,
        "maxRampSeconds" to AlarmLimits.MAX_RAMP_SECONDS,
        "minLeadSeconds" to AlarmLimits.MIN_LEAD_SECONDS,
        "maxLeadSeconds" to AlarmLimits.MAX_LEAD_SECONDS,
    )

    /**
     * The `hint` of an `AlarmError` with [code], or null: where a person fixes it. [pluginCenter] and [installWizard] are
     * the localized names of the Plugin Center and its install wizard.
     *
     * zh-CN: 带 [code] 的 `AlarmError` 的 `hint`, 或 null: 在哪里修复. [pluginCenter] 与 [installWizard] 为插件中心及其安装向导的本地化名称.
     */
    fun hint(code: String, pluginCenter: String, installWizard: String): String? = when (code) {
        AlarmErrorCodes.PLUGIN_UNAVAILABLE, AlarmErrorCodes.PLUGIN_INCOMPATIBLE -> "$pluginCenter > $installWizard > $PLUGIN_TITLE"
        AlarmErrorCodes.PLUGIN_DISABLED -> "$pluginCenter > $PLUGIN_TITLE"
        AlarmErrorCodes.PERMISSION_REQUIRED -> "alarms.openPlugin('permissions')"
        AlarmErrorCodes.NO_HANDLER -> "alarms.system.handlers()"
        else -> null
    }

    const val PLUGIN_TITLE = "3-Chime Alarm"

    internal fun formatTime(hour: Int, minute: Int, second: Int): String =
        if (second == 0) String.format(Locale.ROOT, "%02d:%02d", hour, minute) else String.format(Locale.ROOT, "%02d:%02d:%02d", hour, minute, second)

    private fun snooze(stored: Map<*, *>): Any {
        if (stored[AlarmOptionKeys.SNOOZE_ENABLED] == false) return false
        return LinkedHashMap<String, Any?>().apply {
            stored[AlarmOptionKeys.SNOOZE_MINUTES]?.let { put("minutes", it) }
            stored[AlarmOptionKeys.SNOOZE_MAX]?.let { put("max", it) }
        }
    }

    private fun dismiss(stored: Map<*, *>): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
        stored[AlarmOptionKeys.CHALLENGE]?.let { put("challenge", it) }
        val math = LinkedHashMap<String, Any?>()
        stored[AlarmOptionKeys.MATH_DIFFICULTY]?.let { math["difficulty"] = it }
        stored[AlarmOptionKeys.MATH_COUNT]?.let { math["count"] = it }
        if (math.isNotEmpty()) put("math", math)
        stored[AlarmOptionKeys.SHAKE_COUNT]?.let { put("shake", linkedMapOf("count" to it)) }
        stored[AlarmOptionKeys.TYPE_TEXT]?.let { put("type", linkedMapOf("text" to it)) }
        stored[AlarmOptionKeys.SCRIPT_FALLBACK]?.let { put("script", linkedMapOf("fallback" to it)) }
        stored[AlarmOptionKeys.ALLOW_SNOOZE]?.let { put("allowSnooze", it) }
    }

    private val REGION_CONSUMED = setOf(AlarmResultKeys.FIRST_YEAR, AlarmResultKeys.LAST_YEAR)

    private val TIMER_CONSUMED = setOf(
        AlarmResultKeys.ID, AlarmOptionKeys.LABEL, AlarmResultKeys.DURATION_MILLIS, AlarmResultKeys.REMAINING_MILLIS, AlarmResultKeys.STATE,
        AlarmResultKeys.ENDS_AT, AlarmOptionKeys.SOUND, AlarmOptionKeys.VIBRATE, AlarmOptionKeys.VIBRATE_PATTERN, AlarmOptionKeys.SPEAK,
        AlarmOptionKeys.AUTO_SILENCE_MINUTES,
    )

    private fun withKeys(wire: Map<String, Any?>, vararg keys: String): MutableMap<String, Any?> {
        val plain = AlarmPlainValues.toPlain(wire)
        val out = LinkedHashMap<String, Any?>()
        keys.forEach { out[it] = plain[it] }
        plain.forEach { (key, value) -> if (key !in out) out[key] = value }
        return out
    }

    private fun intOf(value: Any?): Int? = (value as? Number)?.toInt()
}
