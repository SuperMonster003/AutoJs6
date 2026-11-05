package org.autojs.plugin.alarm.api

import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Snapshot of every literal of alarm contract version 1 (3-Chime Alarm roadmap 4.3, T24, T25, appendix A sections 5 and
 * 11). The plugin, the host client and the script API repeat these values, so a change here is a protocol change:
 * append new values, never edit or remove frozen ones.
 *
 * zh-CN: 闹钟契约版本 1 全部字面值的快照 (3-Chime Alarm 路线图 4.3, T24, T25, 附录 A 第 5 与 11 节). 插件, 宿主客户端与脚本 API 都重复使用这些值,
 * 因此此处的变化即协议变化: 只能追加, 不能修改或删除已冻结的值.
 */
class AlarmContractTest {

    @Test
    fun discoveryAndIdentityAreFrozen() {
        assertEquals(PluginActions.INFO, AlarmPluginActions.INFO)
        assertEquals("org.autojs.plugin.ALARM", AlarmPluginActions.ALARM)
        assertEquals("alarm", AlarmPluginActions.SERVICE_CATEGORY)
        assertEquals("org.autojs.permission.PLUGIN", AlarmPluginActions.PLUGIN_PERMISSION)
        assertEquals("org.autojs.autojs6.action.ALARM_TRIGGER", AlarmPluginActions.HOST_TRIGGER)
        assertEquals("org.autojs.plugin.alarm.OPEN", AlarmPluginActions.OPEN)
        assertEquals("page", AlarmPluginActions.EXTRA_PAGE)
        assertEquals(listOf("alarms", "timers", "stopwatch", "permissions", "settings"), AlarmPluginActions.PAGES.toList())

        assertEquals("three-chime-alarm", AlarmPluginIds.OFFICIAL_PLUGIN_ID)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.chime.alarm", AlarmPluginIds.OFFICIAL_PACKAGE_NAME)
        assertEquals("alarm", AlarmPluginIds.ENGINE)
        assertEquals("alarm", AlarmPluginIds.CATEGORY)
        assertEquals(AlarmPluginActions.SERVICE_CATEGORY, AlarmPluginIds.CATEGORY)
        assertEquals("default", AlarmPluginIds.VARIANT_DEFAULT)
        // The first host build that carries the alarm contract, the plugin host and the trigger receiver (roadmap P1.3).
        assertEquals(6641L, AlarmPluginIds.REQUIRED_HOST_VERSION_CODE)
        assertEquals("org.autojs.plugin.alarm.api.IAlarmPlugin", IAlarmPlugin.DESCRIPTOR)
        assertEquals("org.autojs.plugin.alarm.api.IAlarmEventCallback", IAlarmEventCallback.DESCRIPTOR)
        assertEquals("org.autojs.plugin.alarm.api.IAlarmProgressCallback", IAlarmProgressCallback.DESCRIPTOR)
    }

    @Test
    fun contractVersionCapabilityKeysAndFeaturesAreFrozen() {
        assertEquals(1, AlarmContract.CONTRACT_VERSION)
        assertEquals(1, AlarmContract.MIN_CONTRACT_VERSION)
        assertEquals(1, AlarmContract.MAX_CONTRACT_VERSION)
        assertTrue(AlarmContract.supportsContractVersion(1))
        assertFalse(AlarmContract.supportsContractVersion(0))
        assertFalse(AlarmContract.supportsContractVersion(2))

        assertEquals(PluginCapabilityKeys.REQUIRES_HOST_VERSION, AlarmCapabilityKeys.REQUIRES_HOST_VERSION)
        assertEquals(
            listOf("alarmContractVersion", "alarmFeatures", "alarmPermissions", "alarmHolidayDataVersion", "alarmWarnings"),
            listOf(
                AlarmCapabilityKeys.CONTRACT_VERSION, AlarmCapabilityKeys.FEATURES, AlarmCapabilityKeys.PERMISSIONS,
                AlarmCapabilityKeys.HOLIDAY_DATA_VERSION, AlarmCapabilityKeys.WARNINGS,
            ),
        )
        assertEquals(listOf("alarms", "timers", "stopwatch", "holidays", "beforeRing", "challenges"), AlarmFeatures.ALL)
        assertEquals(constantsOf(AlarmFeatures::class.java, "").values.toSet(), AlarmFeatures.ALL.toSet())
        AlarmFeatures.ALL.forEach { assertTrue(it, AlarmFeatures.isKnown(it)) }
        assertFalse(AlarmFeatures.isKnown(null))
        assertFalse(AlarmFeatures.isKnown("speech"))
        assertEquals(listOf("exactAlarm", "notifications", "fullScreen"), AlarmContract.PERMISSIONS.toList())
    }

    @Test
    fun sharedKeysAndValueSetsAreFrozen() {
        assertEquals("contractVersion", AlarmContract.KEY_CONTRACT_VERSION)
        assertEquals("errorCode", AlarmContract.KEY_ERROR_CODE)
        assertEquals("errorMessage", AlarmContract.KEY_ERROR_MESSAGE)

        assertEquals(listOf("beforeRing", "ring", "snooze", "dismiss", "silence", "miss", "skip", "change"), AlarmContract.EVENTS.toList())
        assertEquals(constants("EVENT_").values.toSet(), AlarmContract.EVENTS)
        assertEquals(setOf("ring"), AlarmContract.DEFAULT_BINDING_EVENTS)
        assertEquals(listOf("alarm", "timer"), AlarmContract.KINDS.toList())
        assertEquals("a_", AlarmContract.ALARM_ID_PREFIX)
        assertEquals("t_", AlarmContract.TIMER_ID_PREFIX)
        assertEquals(listOf("user", "script", "tool", "intent"), AlarmContract.SOURCES.toList())
        assertEquals(listOf("user", "script", "tool", "challenge"), AlarmContract.BY_VALUES.toList())
        assertEquals(listOf("off", "late"), AlarmContract.MISS_REASONS.toList())
        assertEquals(listOf("skipNext", "holiday", "script"), AlarmContract.SKIP_REASONS.toList())
        assertEquals(listOf("add", "update", "remove"), AlarmContract.CHANGE_ACTIONS.toList())
        assertEquals(listOf("locked", "unavailable"), AlarmContract.SCRIPT_SKIPPED_VALUES.toList())
        assertEquals(listOf("running", "paused", "ringing"), AlarmContract.TIMER_STATES.toList())
        assertEquals(listOf("idle", "running", "paused"), AlarmContract.STOPWATCH_STATES.toList())
        assertEquals(listOf("pause", "resume", "addTime", "reset", "cancel"), AlarmContract.TIMER_ACTIONS.toList())
        assertEquals(listOf("state", "start", "pause", "resume", "lap", "reset"), AlarmContract.STOPWATCH_ACTIONS.toList())
        assertEquals(listOf("skip", "only", "workdays"), AlarmContract.HOLIDAY_MODES.toList())
        assertEquals(listOf("holiday", "workday"), AlarmContract.HOLIDAY_TYPES.toList())
        assertEquals("default", AlarmContract.SOUND_DEFAULT)
        assertEquals("silent", AlarmContract.SOUND_SILENT)
        assertEquals(listOf("before", "after", "interleave", "only"), AlarmContract.SPEAK_MODES.toList())
        assertEquals(listOf("system", "imported"), AlarmContract.RINGTONE_SOURCES.toList())
        assertEquals(listOf("none", "math", "shake", "type", "script"), AlarmContract.CHALLENGES.toList())
        assertEquals(AlarmContract.CHALLENGES - AlarmContract.CHALLENGE_SCRIPT, AlarmContract.CHALLENGE_FALLBACKS)
        assertEquals(listOf("skip", "ring"), AlarmContract.DECISIONS.toList())
        assertEquals(listOf("label", "sound", "speak", "vibrate", "vibratePattern"), AlarmContract.BEFORE_RING_OVERRIDE_KEYS.toList())
        assertEquals(listOf("event", "unbind"), AlarmContract.REQUESTS.toList())
        assertEquals(15_000L, AlarmContract.CALL_TIMEOUT_MS)
        assertEquals(60_000L, AlarmContract.IMPORT_TIMEOUT_MS)
        assertEquals(120_000L, AlarmContract.REFRESH_TIMEOUT_MS)
    }

    @Test
    fun eventAndBroadcastKeysAreFrozen() {
        assertEquals(
            listOf(
                "type", "kind", "alarmId", "label", "scheduledAt", "firedAt", "occurrence", "deadline", "snoozeCount", "by",
                "minutes", "challenge", "ringMillis", "reason", "detail", "action", "source", "scriptSkipped",
            ),
            listOf(
                AlarmEventKeys.TYPE, AlarmEventKeys.KIND, AlarmEventKeys.ALARM_ID, AlarmEventKeys.LABEL, AlarmEventKeys.SCHEDULED_AT,
                AlarmEventKeys.FIRED_AT, AlarmEventKeys.OCCURRENCE, AlarmEventKeys.DEADLINE, AlarmEventKeys.SNOOZE_COUNT,
                AlarmEventKeys.BY, AlarmEventKeys.MINUTES, AlarmEventKeys.CHALLENGE, AlarmEventKeys.RING_MILLIS,
                AlarmEventKeys.REASON, AlarmEventKeys.DETAIL, AlarmEventKeys.ACTION, AlarmEventKeys.SOURCE,
                AlarmEventKeys.SCRIPT_SKIPPED,
            ),
        )
        assertEquals("contractVersion", AlarmEventKeys.EXTRA_CONTRACT_VERSION)
        assertEquals("request", AlarmEventKeys.EXTRA_REQUEST)
        assertEquals("eventJson", AlarmEventKeys.EXTRA_EVENT_JSON)
        assertEquals("occurrence", AlarmEventKeys.EXTRA_OCCURRENCE)
        assertEquals("alarmId", AlarmEventKeys.EXTRA_ALARM_ID)
        assertEquals(
            listOf("launched", "duplicates", "missing", "scriptSkipped", "removed"),
            listOf(
                AlarmEventKeys.RESULT_LAUNCHED, AlarmEventKeys.RESULT_DUPLICATES, AlarmEventKeys.RESULT_MISSING,
                AlarmEventKeys.RESULT_SCRIPT_SKIPPED, AlarmEventKeys.RESULT_REMOVED,
            ),
        )
    }

    @Test
    fun optionKeysAreFrozen() {
        assertEquals(
            listOf(
                "hour", "minute", "second", "date", "at", "repeat", "exclude", "timeZone", "holidays", "label", "enabled", "tag",
                "sound", "vibrate", "vibratePattern", "speak", "snooze", "autoSilenceMinutes", "dismiss",
            ),
            AlarmSpec.KEYS.toList(),
        )
        assertEquals(listOf("label", "sound", "vibrate", "vibratePattern", "speak", "autoSilenceMinutes"), TimerSpec.KEYS.toList())
        assertTrue(AlarmSpec.KEYS.containsAll(TimerSpec.KEYS))
        assertTrue(AlarmSpec.KEYS.containsAll(AlarmContract.BEFORE_RING_OVERRIDE_KEYS))
        assertEquals(
            listOf("id", "patch", "options", "filter", "count", "events", "hints", "alarmId", "leadSeconds", "decision", "overrides"),
            listOf(
                AlarmOptionKeys.ID, AlarmOptionKeys.PATCH, AlarmOptionKeys.OPTIONS, AlarmOptionKeys.FILTER, AlarmOptionKeys.COUNT,
                AlarmOptionKeys.EVENTS, AlarmOptionKeys.HINTS, AlarmOptionKeys.HINT_ALARM_ID, AlarmOptionKeys.LEAD_SECONDS,
                AlarmOptionKeys.DECISION, AlarmOptionKeys.OVERRIDES,
            ),
        )
        assertEquals(
            listOf("text", "engine", "language", "rate", "pitch", "mode", "repeatInterval"),
            listOf(
                AlarmOptionKeys.SPEAK_TEXT, AlarmOptionKeys.SPEAK_ENGINE, AlarmOptionKeys.SPEAK_LANGUAGE, AlarmOptionKeys.SPEAK_RATE,
                AlarmOptionKeys.SPEAK_PITCH, AlarmOptionKeys.SPEAK_MODE, AlarmOptionKeys.SPEAK_REPEAT_INTERVAL,
            ),
        )
        assertEquals(
            listOf("challenge", "mathDifficulty", "mathCount", "shakeCount", "typeText", "scriptFallback", "allowSnooze"),
            listOf(
                AlarmOptionKeys.CHALLENGE, AlarmOptionKeys.MATH_DIFFICULTY, AlarmOptionKeys.MATH_COUNT, AlarmOptionKeys.SHAKE_COUNT,
                AlarmOptionKeys.TYPE_TEXT, AlarmOptionKeys.SCRIPT_FALLBACK, AlarmOptionKeys.ALLOW_SNOOZE,
            ),
        )
        assertEquals(
            listOf("id", "source", "updatedBy", "createdAt", "updatedAt", "repeatText", "nextTrigger", "skipping", "hasBindings"),
            listOf(
                AlarmResultKeys.ID, AlarmResultKeys.SOURCE, AlarmResultKeys.UPDATED_BY, AlarmResultKeys.CREATED_AT,
                AlarmResultKeys.UPDATED_AT, AlarmResultKeys.REPEAT_TEXT, AlarmResultKeys.NEXT_TRIGGER, AlarmResultKeys.SKIPPING,
                AlarmResultKeys.HAS_BINDINGS,
            ),
        )
        // Read-only snapshot keys never collide with an option key, so a snapshot is a valid patch after removing them.
        val readOnly = setOf(
            AlarmResultKeys.SOURCE, AlarmResultKeys.UPDATED_BY, AlarmResultKeys.CREATED_AT, AlarmResultKeys.UPDATED_AT,
            AlarmResultKeys.REPEAT_TEXT, AlarmResultKeys.NEXT_TRIGGER, AlarmResultKeys.SKIPPING, AlarmResultKeys.HAS_BINDINGS,
        )
        assertTrue(readOnly.intersect(AlarmSpec.KEYS).isEmpty())
    }

    @Test
    fun limitsMatchRoadmapAppendixA11() {
        assertEquals(300, AlarmLimits.MAX_ALARMS)
        assertEquals(200, AlarmLimits.MAX_ENABLED_ALARMS)
        assertEquals(20, AlarmLimits.MAX_TIMERS)
        assertEquals(100, AlarmLimits.MAX_STOPWATCH_LAPS)
        assertEquals(5, AlarmLimits.MAX_BINDINGS_PER_ALARM)
        assertEquals(100, AlarmLimits.MAX_LABEL_CHARS)
        assertEquals(500, AlarmLimits.MAX_SPEAK_TEXT_CHARS)
        assertEquals(20L * 1024 * 1024, AlarmLimits.MAX_RINGTONE_BYTES)
        assertEquals(366, AlarmLimits.MAX_PREVIEW_COUNT)
        assertEquals(10, AlarmLimits.DEFAULT_PREVIEW_COUNT)
        assertEquals(100, AlarmLimits.MAX_UPCOMING_COUNT)
        assertEquals(1, AlarmLimits.DEFAULT_UPCOMING_COUNT)
        assertEquals(1, AlarmLimits.MIN_AUTO_SILENCE_MINUTES)
        assertEquals(60, AlarmLimits.MAX_AUTO_SILENCE_MINUTES)
        assertEquals(10, AlarmLimits.DEFAULT_AUTO_SILENCE_MINUTES)
        assertEquals(30, AlarmLimits.DEFAULT_CHALLENGE_AUTO_SILENCE_MINUTES)
        assertEquals(10, AlarmLimits.DEFAULT_SNOOZE_MINUTES)
        assertEquals(3, AlarmLimits.DEFAULT_SNOOZE_MAX)
        assertEquals(300, AlarmLimits.MAX_RAMP_SECONDS)
        assertEquals(0.0, AlarmLimits.MIN_VOLUME, 0.0)
        assertEquals(1.0, AlarmLimits.MAX_VOLUME, 0.0)
        assertEquals(15, AlarmLimits.MIN_LEAD_SECONDS)
        assertEquals(300, AlarmLimits.MAX_LEAD_SECONDS)
        assertEquals(60, AlarmLimits.DEFAULT_LEAD_SECONDS)
        assertEquals(5_000L, AlarmLimits.BEFORE_RING_DEADLINE_MARGIN_MILLIS)
        assertEquals(1_000L, AlarmLimits.MIN_TIMER_MILLIS)
        assertEquals(100L * 60 * 60 * 1000, AlarmLimits.MAX_TIMER_MILLIS)
        assertEquals(5L * 60 * 1000, AlarmLimits.MISSED_RING_WINDOW_MILLIS)
        assertEquals(1, AlarmLimits.MIN_MATH_DIFFICULTY)
        assertEquals(3, AlarmLimits.MAX_MATH_DIFFICULTY)
        assertEquals(2, AlarmLimits.DEFAULT_MATH_DIFFICULTY)
        assertEquals(3, AlarmLimits.DEFAULT_MATH_COUNT)
        assertEquals(30, AlarmLimits.DEFAULT_SHAKE_COUNT)

        // Values this contract adds; they stay consistent with the appendix values above.
        assertEquals(128, AlarmLimits.MAX_OCCURRENCE_CHARS)
        assertEquals(16 * 1024, AlarmLimits.MAX_EVENT_JSON_BYTES)
        assertEquals(1024, AlarmLimits.MAX_ERROR_MESSAGE_BYTES)
        assertEquals(8, AlarmLimits.MAX_EVENT_CALLBACKS)
        assertTrue(AlarmLimits.MAX_ENABLED_ALARMS <= AlarmLimits.MAX_ALARMS)
        assertTrue(AlarmLimits.DEFAULT_PREVIEW_COUNT <= AlarmLimits.MAX_PREVIEW_COUNT)
        assertTrue(AlarmLimits.DEFAULT_UPCOMING_COUNT <= AlarmLimits.MAX_UPCOMING_COUNT)
        assertTrue(AlarmLimits.DEFAULT_AUTO_SILENCE_MINUTES in AlarmLimits.MIN_AUTO_SILENCE_MINUTES..AlarmLimits.MAX_AUTO_SILENCE_MINUTES)
        assertTrue(AlarmLimits.DEFAULT_CHALLENGE_AUTO_SILENCE_MINUTES in AlarmLimits.MIN_AUTO_SILENCE_MINUTES..AlarmLimits.MAX_AUTO_SILENCE_MINUTES)
        assertTrue(AlarmLimits.DEFAULT_SNOOZE_MINUTES in AlarmLimits.MIN_SNOOZE_MINUTES..AlarmLimits.MAX_SNOOZE_MINUTES)
        assertTrue(AlarmLimits.DEFAULT_SNOOZE_MAX <= AlarmLimits.MAX_SNOOZE_MAX)
        assertTrue(AlarmLimits.DEFAULT_LEAD_SECONDS in AlarmLimits.MIN_LEAD_SECONDS..AlarmLimits.MAX_LEAD_SECONDS)
        // The deadline lies after the earliest wake-up, so a script always gets some time to decide.
        assertTrue(AlarmLimits.BEFORE_RING_DEADLINE_MARGIN_MILLIS < AlarmLimits.MIN_LEAD_SECONDS * 1000L)
        assertTrue(AlarmLimits.DEFAULT_MATH_DIFFICULTY in AlarmLimits.MIN_MATH_DIFFICULTY..AlarmLimits.MAX_MATH_DIFFICULTY)
        assertTrue(AlarmLimits.DEFAULT_MATH_COUNT <= AlarmLimits.MAX_MATH_COUNT)
        assertTrue(AlarmLimits.DEFAULT_SHAKE_COUNT <= AlarmLimits.MAX_SHAKE_COUNT)
        assertTrue(AlarmLimits.MIN_TIMER_MILLIS < AlarmLimits.MAX_TIMER_MILLIS)
        assertTrue(AlarmLimits.MAX_ERROR_MESSAGE_BYTES < AlarmLimits.MAX_EVENT_JSON_BYTES)
        assertTrue(AlarmContract.IMPORT_TIMEOUT_MS > AlarmContract.CALL_TIMEOUT_MS)
        assertTrue(AlarmContract.REFRESH_TIMEOUT_MS > AlarmContract.IMPORT_TIMEOUT_MS)
    }

    @Test
    fun errorCodesAreFrozen() {
        assertEquals(
            listOf(
                "PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE", "PERMISSION_REQUIRED", "INVALID_OPTIONS",
                "INVALID_RULE", "NOT_FOUND", "LIMIT_EXCEEDED", "NO_HANDLER", "UNSUPPORTED", "IO_FAILED", "HOLIDAY_DATA_MISSING",
                "TIMEOUT", "SESSION_CLOSED", "INTERNAL",
            ),
            AlarmErrorCodes.ALL,
        )
        assertEquals(AlarmErrorCodes.ALL.size, AlarmErrorCodes.ALL.toSet().size)
        assertEquals(constantsOf(AlarmErrorCodes::class.java, "").values.toSet(), AlarmErrorCodes.ALL.toSet())
        AlarmErrorCodes.ALL.forEach { code -> assertTrue(code, AlarmErrorCodes.isKnown(code)) }
        assertFalse(AlarmErrorCodes.isKnown(null))
        assertFalse(AlarmErrorCodes.isKnown("NOT_A_CODE"))
        assertEquals(setOf("PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE", "NO_HANDLER"), AlarmErrorCodes.HOST_ONLY)
    }

    @Test
    fun exceptionMessagesRoundTripThroughEncodeAndDecode() {
        assertEquals("NOT_FOUND: a_1", AlarmErrorCodes.encode(AlarmErrorCodes.NOT_FOUND, "a_1"))
        assertEquals("SESSION_CLOSED", AlarmErrorCodes.encode(AlarmErrorCodes.SESSION_CLOSED, "  "))
        assertEquals("INVALID_OPTIONS" to "a: b", AlarmErrorCodes.decode(" INVALID_OPTIONS: a: b "))
        assertEquals("UNSUPPORTED" to "", AlarmErrorCodes.decode("UNSUPPORTED"))
        assertNull(AlarmErrorCodes.decode(null))
        assertNull(AlarmErrorCodes.decode("Something went wrong"))
        assertNull(AlarmErrorCodes.decode("NOT_FOUND_LATER: x"))
        assertTrue(runCatching { AlarmErrorCodes.encode("NOT_A_CODE") }.exceptionOrNull() is IllegalArgumentException)
        val missing = AlarmValues.missing(AlarmOptionKeys.ID)
        assertEquals(AlarmErrorCodes.INVALID_OPTIONS, AlarmErrorCodes.decode(missing.message)?.first)
    }

    private fun constants(prefix: String): Map<String, String> = constantsOf(AlarmContract::class.java, prefix)

    private fun constantsOf(type: Class<*>, prefix: String): Map<String, String> {
        return type.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && it.name.startsWith(prefix) }
            .filter { it.name != "INSTANCE" && it.name != "SEPARATOR" }
            .associate { field -> field.name to (field.apply { isAccessible = true }.get(null) as String) }
    }
}
