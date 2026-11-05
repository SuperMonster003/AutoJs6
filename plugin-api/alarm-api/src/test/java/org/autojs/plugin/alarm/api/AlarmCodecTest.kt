package org.autojs.plugin.alarm.api

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round trips of the typed snapshots through the value tree and through [AlarmJson] (roadmap T24). The Bundle bridge
 * ([AlarmBundles]) needs a real `android.os.Bundle`, so the plugin's device contract test (roadmap P2.7) covers it; the
 * value tree it encodes is the one checked here.
 *
 * zh-CN: 类型化快照经值树与 [AlarmJson] 的往返 (路线图 T24). Bundle 桥 ([AlarmBundles]) 需要真实的 `android.os.Bundle`, 由插件的设备契约测试
 * (路线图 P2.7) 覆盖; 它编码的值树即此处检查的值树.
 */
class AlarmCodecTest {

    private val fullAlarm = AlarmSnapshot(
        id = "a_01",
        source = AlarmContract.SOURCE_SCRIPT,
        updatedBy = AlarmContract.SOURCE_USER,
        createdAt = 1_793_000_000_000L,
        updatedAt = 1_793_000_123_456L,
        repeatText = "Mon - Fri",
        nextTrigger = 1_793_100_000_000L,
        skipping = true,
        hasBindings = true,
        spec = AlarmSpec(
            time = AlarmTime(7, 30, 15),
            date = "2026-11-05",
            repeat = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR",
            exclude = listOf("2026-12-25", "2027-01-01"),
            timeZone = "Asia/Shanghai",
            holidays = AlarmHolidayFilter("CN", AlarmContract.HOLIDAY_MODE_WORKDAYS),
            label = "起床 wake up",
            enabled = true,
            tag = "morning",
            sound = AlarmSound(AlarmContract.SOUND_DEFAULT, 0.5, 30),
            vibrate = true,
            vibratePattern = listOf(0L, 500L, 250L, 500L),
            speak = AlarmSpeak("早上好", "com.example.tts", "zh-CN", 1.0, 0.9, AlarmContract.SPEAK_MODE_AFTER, 60),
            snooze = AlarmSnooze(true, 5, 2),
            autoSilenceMinutes = 15,
            dismiss = AlarmDismiss(AlarmContract.CHALLENGE_MATH, 3, 5, null, null, AlarmContract.CHALLENGE_SHAKE, false),
        ),
    )

    @Test
    fun alarmSnapshotRoundTripsThroughValuesAndJson() {
        val values = fullAlarm.toValues()
        assertTrue(AlarmValues.isWireMap(values))
        assertEquals(fullAlarm, AlarmSnapshot.fromValues(values))
        assertEquals(fullAlarm, AlarmSnapshot.fromValues(checkNotNull(AlarmJson.parse(AlarmJson.write(values)))))

        val minimal = AlarmSnapshot("a_02", AlarmContract.SOURCE_TOOL, AlarmContract.SOURCE_TOOL, 1L, 2L, spec = AlarmSpec(at = 1_800_000_000_000L))
        val minimalValues = minimal.toValues()
        assertEquals(setOf("id", "at", "source", "updatedBy", "createdAt", "updatedAt", "skipping", "hasBindings"), minimalValues.keys)
        assertEquals(minimal, AlarmSnapshot.fromValues(checkNotNull(AlarmJson.parse(AlarmJson.write(minimalValues)))))
    }

    @Test
    fun specGroupsAndPatchNullsSurviveJson() {
        val spec = AlarmSpec(snooze = AlarmSnooze.DISABLED, sound = AlarmSound(AlarmContract.SOUND_SILENT), vibratePattern = listOf(100L))
        assertEquals(spec, AlarmSpec.fromValues(checkNotNull(AlarmJson.parse(AlarmJson.write(spec.toValues())))))

        // A patch keeps "present with a null value" apart from "absent": the plugin clears the former.
        val patch = linkedMapOf<String, Any?>(AlarmOptionKeys.LABEL to null, AlarmOptionKeys.SNOOZE to null, AlarmOptionKeys.TAG to "t")
        val parsed = checkNotNull(AlarmJson.parse(AlarmJson.write(patch)))
        assertEquals(patch, parsed)
        assertTrue(parsed.containsKey(AlarmOptionKeys.LABEL))
        assertTrue(!parsed.containsKey(AlarmOptionKeys.SOUND))
    }

    @Test
    fun answerSnapshotsRoundTrip() {
        val occurrence = OccurrenceSnapshot("a_01", "起床", 1_793_100_000_000L)
        assertEquals(occurrence, OccurrenceSnapshot.fromValues(jsonTrip(occurrence.toValues())))

        val ringing = RingingSnapshot("t_03", AlarmContract.KIND_TIMER, null, 1_793_000_000_000L, snoozed = true, snoozeCount = 2, challenge = AlarmContract.CHALLENGE_TYPE)
        assertEquals(ringing, RingingSnapshot.fromValues(ringing.toValues()))
        assertEquals(ringing, RingingSnapshot.fromValues(jsonTrip(ringing.toValues())))

        val timer = TimerSnapshot(
            id = "t_03",
            durationMillis = 90_000L,
            remainingMillis = 45_500L,
            state = AlarmContract.TIMER_PAUSED,
            endsAt = null,
            spec = TimerSpec(label = "tea", sound = AlarmSound(volume = 0.25), vibrate = false, speak = AlarmSpeak("tea is ready"), autoSilenceMinutes = 2),
        )
        assertEquals(timer, TimerSnapshot.fromValues(timer.toValues()))
        assertEquals(timer, TimerSnapshot.fromValues(jsonTrip(timer.toValues())))

        val stopwatch = StopwatchSnapshot(AlarmContract.STOPWATCH_RUNNING, 12_345L, listOf(StopwatchLap(1, 5_000L, 5_000L), StopwatchLap(2, 7_000L, 12_000L)))
        assertEquals(stopwatch, StopwatchSnapshot.fromValues(jsonTrip(stopwatch.toValues())))
        val idle = StopwatchSnapshot(AlarmContract.STOPWATCH_IDLE, 0L)
        assertEquals(idle, StopwatchSnapshot.fromValues(jsonTrip(idle.toValues())))

        val ringtone = RingtoneSnapshot("content://media/internal/audio/media/12", "Bell", AlarmContract.RINGTONE_SYSTEM, isDefault = true)
        assertEquals(ringtone, RingtoneSnapshot.fromValues(jsonTrip(ringtone.toValues())))
    }

    @Test
    fun eventsRoundTripThroughTheTriggerDocument() {
        val events = listOf(
            AlarmEvent(AlarmContract.EVENT_RING, AlarmContract.KIND_ALARM, "a_01", "a_01:1793100000000:0", 1_793_100_000_120L, 1_793_100_000_000L, label = "起床", snoozeCount = 0),
            AlarmEvent(AlarmContract.EVENT_SNOOZE, AlarmContract.KIND_ALARM, "a_01", "a_01:1793100000000:0", 1_793_100_030_000L, 1_793_100_000_000L, by = AlarmContract.BY_USER, minutes = 10, snoozeCount = 1),
            AlarmEvent(AlarmContract.EVENT_BEFORE_RING, AlarmContract.KIND_ALARM, "a_01", "o1", 1_793_099_940_000L, 1_793_100_000_000L, deadline = 1_793_099_995_000L),
            AlarmEvent(AlarmContract.EVENT_DISMISS, AlarmContract.KIND_TIMER, "t_03", "o2", 5L, 4L, by = AlarmContract.BY_CHALLENGE, challenge = AlarmContract.CHALLENGE_MATH),
            AlarmEvent(AlarmContract.EVENT_SILENCE, AlarmContract.KIND_ALARM, "a_01", "o3", 6L, 4L, ringMillis = 600_000L),
            AlarmEvent(AlarmContract.EVENT_MISS, AlarmContract.KIND_ALARM, "a_01", "o4", 7L, 4L, reason = AlarmContract.MISS_REASON_OFF, scriptSkipped = AlarmContract.SCRIPT_SKIPPED_LOCKED),
            AlarmEvent(AlarmContract.EVENT_SKIP, AlarmContract.KIND_ALARM, "a_01", "o5", 8L, 4L, reason = AlarmContract.SKIP_REASON_SCRIPT, detail = "day off"),
            AlarmEvent(AlarmContract.EVENT_CHANGE, AlarmContract.KIND_ALARM, "a_01", "c1", 9L, action = AlarmContract.CHANGE_REMOVE, source = AlarmContract.SOURCE_TOOL),
        )
        assertEquals(AlarmContract.EVENTS, events.map { it.type }.toSet())
        events.forEach { event ->
            assertEquals(event, AlarmEvent.fromValues(event.toValues()))
            assertEquals(event, AlarmEvent.fromJson(event.toJson()))
        }
        val change = events.last()
        assertTrue(!change.toValues().containsKey(AlarmEventKeys.SCHEDULED_AT))
        assertEquals(AlarmContract.SCRIPT_SKIPPED_LOCKED, AlarmEvent.fromJson(events[0].withScriptSkipped(AlarmContract.SCRIPT_SKIPPED_LOCKED).toJson())?.scriptSkipped)
    }

    @Test
    fun invalidEventDocumentsAreRejected() {
        val valid = AlarmEvent(AlarmContract.EVENT_RING, AlarmContract.KIND_ALARM, "a_01", "o1", 2L, 1L).toValues()
        assertNotNull(AlarmEvent.fromValuesOrNull(valid))
        assertNull(AlarmEvent.fromValuesOrNull(valid + (AlarmEventKeys.TYPE to "explode")))
        assertNull(AlarmEvent.fromValuesOrNull(valid + (AlarmEventKeys.KIND to "stopwatch")))
        assertNull(AlarmEvent.fromValuesOrNull(valid - AlarmEventKeys.OCCURRENCE))
        assertNull(AlarmEvent.fromValuesOrNull(valid + (AlarmEventKeys.OCCURRENCE to "")))
        assertNull(AlarmEvent.fromValuesOrNull(valid + (AlarmEventKeys.OCCURRENCE to "x".repeat(AlarmLimits.MAX_OCCURRENCE_CHARS + 1))))
        assertNotNull(AlarmEvent.fromValuesOrNull(valid + (AlarmEventKeys.OCCURRENCE to "x".repeat(AlarmLimits.MAX_OCCURRENCE_CHARS))))
        assertNull(AlarmEvent.fromValuesOrNull(valid - AlarmEventKeys.ALARM_ID))
        assertNull(AlarmEvent.fromValuesOrNull(valid - AlarmEventKeys.FIRED_AT))
        assertNull(AlarmEvent.fromValuesOrNull(null))
        // Unknown keys of a newer plugin are ignored.
        assertNotNull(AlarmEvent.fromValuesOrNull(valid + ("futureKey" to "x")))

        assertNull(AlarmEvent.fromJson(null))
        assertNull(AlarmEvent.fromJson(""))
        assertNull(AlarmEvent.fromJson("[1,2]"))
        assertNull(AlarmEvent.fromJson("{" + q("type") + ":"))
        val oversized = AlarmEvent(AlarmContract.EVENT_RING, AlarmContract.KIND_ALARM, "a_01", "o1", 2L, 1L, label = "x".repeat(AlarmLimits.MAX_EVENT_JSON_BYTES))
        assertNull(AlarmEvent.fromJson(oversized.toJson()))
    }

    @Test
    fun jsonEscapesNumbersAndNesting() {
        val quote = 34.toChar()
        val backslash = 92.toChar()
        val tricky = "a" + quote + "b" + backslash + "c" + 10.toChar() + 13.toChar() + 9.toChar() + 1.toChar() + 0x2028.toChar() + "/é中" + String(Character.toChars(0x1F514))
        val values = linkedMapOf<String, Any?>(
            "s" to tricky,
            "k" + quote to "v",
            "min" to Long.MIN_VALUE,
            "max" to Long.MAX_VALUE,
            "int" to 42,
            "neg" to -7,
            "d" to 0.001,
            "whole" to 3.0,
            "t" to true,
            "f" to false,
            "n" to null,
            "longs" to longArrayOf(1L, -2L, 3L),
            "strings" to listOf("x", "y"),
            "maps" to listOf(linkedMapOf<String, Any?>("a" to 1L), linkedMapOf<String, Any?>("b" to "c")),
            "nested" to linkedMapOf<String, Any?>("inner" to linkedMapOf<String, Any?>("deep" to "yes")),
            "empty" to emptyList<String>(),
        )
        val text = AlarmJson.write(values)
        assertTrue(text.none { it.code < 0x20 })
        val parsed = checkNotNull(AlarmJson.parse(text))
        assertEquals(values.keys.toList(), parsed.keys.toList())
        assertEquals(tricky, parsed["s"])
        assertEquals("v", parsed["k" + quote])
        assertEquals(Long.MIN_VALUE, parsed["min"])
        assertEquals(Long.MAX_VALUE, parsed["max"])
        assertEquals(42L, parsed["int"])
        assertEquals(-7L, parsed["neg"])
        assertEquals(0.001, parsed["d"])
        assertEquals(3.0, parsed["whole"])
        assertEquals(true, parsed["t"])
        assertEquals(false, parsed["f"])
        assertTrue(parsed.containsKey("n") && parsed["n"] == null)
        assertArrayEquals(longArrayOf(1L, -2L, 3L), parsed["longs"] as LongArray)
        assertEquals(listOf("x", "y"), parsed["strings"])
        assertEquals(listOf(mapOf("a" to 1L), mapOf("b" to "c")), parsed["maps"])
        assertEquals(mapOf("inner" to mapOf("deep" to "yes")), parsed["nested"])
        assertEquals(emptyList<Any?>(), parsed["empty"])
        // Readers accept the JSON widening of Int to Long.
        assertEquals(42, AlarmValues.int(parsed, "int"))

        // Escapes written by other JSON libraries.
        val foreign = "{" + q("a") + ":" + q(backslash + "u0041" + backslash + "/" + backslash + "b") + " , " + q("b") + " : [ 1.5e2 , -0 ] }"
        val foreignParsed = checkNotNull(AlarmJson.parse(foreign))
        assertEquals("A/" + 8.toChar(), foreignParsed["a"])
        assertEquals(listOf(150.0, 0L), (foreignParsed["b"] as List<*>))

        var deep: Map<String, Any?> = mapOf("leaf" to 1L)
        repeat(AlarmJson.MAX_DEPTH) { deep = mapOf("x" to deep) }
        assertNull(AlarmJson.parse(AlarmJson.write(deep)))
        assertNull(AlarmJson.parse("{" + q("a") + ":1} trailing"))
        assertNull(AlarmJson.parse("{" + q("a") + ":" + quote + "raw" + 10.toChar() + "line" + quote + "}"))
        assertNull(AlarmJson.parse("{" + q("a") + ":tru}"))
        assertTrue(runCatching { AlarmJson.write(mapOf("bad" to Double.NaN)) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { AlarmJson.write(mapOf("bad" to Any())) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun bindingHintTableRoundTrips() {
        val hints = listOf(
            BindingHint("a_01", linkedSetOf(AlarmContract.EVENT_RING)),
            BindingHint("a_02", linkedSetOf(AlarmContract.EVENT_BEFORE_RING, AlarmContract.EVENT_DISMISS), leadSeconds = 120),
        )
        val values = BindingHint.tableToValues(hints)
        assertTrue(AlarmValues.isWireMap(values))
        assertEquals(hints, BindingHint.tableFromValues(values))
        assertEquals(hints, BindingHint.tableFromValues(jsonTrip(values)))
        assertEquals(emptyList<BindingHint>(), BindingHint.tableFromValues(jsonTrip(BindingHint.tableToValues(emptyList()))))
        // Unknown event names of a newer host are dropped by an older plugin.
        val future = mapOf(AlarmOptionKeys.HINT_ALARM_ID to "a_03", AlarmOptionKeys.EVENTS to listOf("ring", "futureEvent"))
        assertEquals(setOf("ring"), BindingHint.fromValues(future).events)
    }

    @Test
    fun valueReadersAreLenientAboutNumbersOnly() {
        val values = mapOf<String, Any?>("i" to 5, "l" to 5L, "d" to 5.0, "frac" to 5.5, "big" to Long.MAX_VALUE, "s" to "5", "ints" to intArrayOf(1, 2))
        assertEquals(5, AlarmValues.int(values, "i"))
        assertEquals(5, AlarmValues.int(values, "l"))
        assertEquals(5, AlarmValues.int(values, "d"))
        assertNull(AlarmValues.int(values, "frac"))
        assertNull(AlarmValues.int(values, "big"))
        assertNull(AlarmValues.int(values, "s"))
        assertEquals(5L, AlarmValues.long(values, "i"))
        assertEquals(5.0, AlarmValues.double(values, "l"))
        assertNull(AlarmValues.string(values, "i"))
        assertEquals(listOf(1L, 2L), AlarmValues.longList(values, "ints"))
        assertTrue(!AlarmValues.isWireValue(intArrayOf(1)))
        assertTrue(!AlarmValues.isWireValue(listOf("a", 1)))
        assertTrue(AlarmValues.isWireValue(emptyList<Any>()))
    }

    @Test
    fun errorMessagesAreCutOnCharacterBoundaries() {
        assertEquals("abc", AlarmBundles.truncateUtf8("abc", 3))
        assertEquals("ab", AlarmBundles.truncateUtf8("abc", 2))
        assertEquals("中", AlarmBundles.truncateUtf8("中文", 4))
        val bell = String(Character.toChars(0x1F514))
        assertEquals("a", AlarmBundles.truncateUtf8("a" + bell, 4))
        assertEquals("a" + bell, AlarmBundles.truncateUtf8("a" + bell, 5))
    }

    private fun jsonTrip(values: Map<String, Any?>): Map<String, Any?> = checkNotNull(AlarmJson.parse(AlarmJson.write(values)))

    private fun q(text: String): String = 34.toChar() + text + 34.toChar()
}
