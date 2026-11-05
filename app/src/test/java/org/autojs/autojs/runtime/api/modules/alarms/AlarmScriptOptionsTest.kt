package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmBinding
import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneId
import java.util.regex.Pattern

/**
 * Host-side normalization of `alarms` options (3-Chime Alarm roadmap P1.4, appendix A 4.2 / 12): the appendix examples,
 * unknown keys named one by one, relative paths against the script directory, T29 patches merged over the stored groups,
 * limits as `LIMIT_EXCEEDED` and the T32 lead rule. Inputs are value trees as `AlarmCalls.tree` produces them (numbers are
 * Double).
 */
class AlarmScriptOptionsTest {

    private val files = mapOf("/sdcard/Scripts/ring.mp3" to 1024L, "/sdcard/big.flac" to AlarmLimits.MAX_RINGTONE_BYTES + 1)
    private val options = AlarmScriptOptions(
        AlarmScriptOptions.Env(
            resolvePath = { path -> if (path.startsWith("/")) path else "/sdcard/Scripts/" + path.removePrefix("./") },
            fileSize = { path -> files[path] },
            deviceZone = { ZoneId.of("Asia/Shanghai") },
        )
    )

    @Test
    fun workdaysWakeUpExample() {
        val normalized = options.add(
            mapOf(
                "time" to "07:30",
                "holidays" to mapOf("region" to "cn", "mode" to "workdays"),
                "label" to "wake up",
                "sound" to mapOf("source" to "default", "volume" to 0.8, "rampSeconds" to 30.0),
                "vibrate" to listOf(0.0, 500.0, 500.0, 500.0),
                "snooze" to mapOf("minutes" to 9.0, "max" to 3.0),
            )
        )
        val wire = normalized.wire
        assertNull(normalized.ringtoneFile)
        assertEquals(7, wire[AlarmOptionKeys.HOUR])
        assertEquals(30, wire[AlarmOptionKeys.MINUTE])
        assertEquals(0, wire[AlarmOptionKeys.SECOND])
        assertFalse("workdays without repeat leaves repeat to the plugin", wire.containsKey(AlarmOptionKeys.REPEAT))
        assertEquals(mapOf(AlarmOptionKeys.HOLIDAY_REGION to "CN", AlarmOptionKeys.HOLIDAY_MODE to AlarmContract.HOLIDAY_MODE_WORKDAYS), wire[AlarmOptionKeys.HOLIDAYS])
        assertEquals("wake up", wire[AlarmOptionKeys.LABEL])
        assertEquals(
            mapOf(AlarmOptionKeys.SOUND_SOURCE to AlarmContract.SOUND_DEFAULT, AlarmOptionKeys.SOUND_VOLUME to 0.8, AlarmOptionKeys.SOUND_RAMP_SECONDS to 30),
            wire[AlarmOptionKeys.SOUND],
        )
        assertEquals(true, wire[AlarmOptionKeys.VIBRATE])
        assertArrayEquals(longArrayOf(0, 500, 500, 500), wire[AlarmOptionKeys.VIBRATE_PATTERN] as LongArray)
        assertEquals(mapOf(AlarmOptionKeys.SNOOZE_ENABLED to true, AlarmOptionKeys.SNOOZE_MINUTES to 9, AlarmOptionKeys.SNOOZE_MAX to 3), wire[AlarmOptionKeys.SNOOZE])

        assertInvalid("holidays mode 'workdays' needs repeat omitted or daily with interval 1") {
            options.add(mapOf("time" to "07:30", "repeat" to listOf(1.0, 2.0, 3.0, 4.0, 5.0), "holidays" to mapOf("region" to "CN", "mode" to "workdays")))
        }
        assertEquals(
            "FREQ=DAILY",
            options.add(mapOf("time" to "07:30", "repeat" to "FREQ=DAILY", "holidays" to mapOf("region" to "CN", "mode" to "workdays"))).wire[AlarmOptionKeys.REPEAT],
        )
    }

    @Test
    fun lastFridayAndShiftExamples() {
        val monthly = options.add(mapOf("time" to "18:00", "repeat" to "FREQ=MONTHLY;BYDAY=-1FR", "label" to "monthly report")).wire
        assertEquals("FREQ=MONTHLY;BYDAY=-1FR", monthly[AlarmOptionKeys.REPEAT])
        assertEquals(18, monthly[AlarmOptionKeys.HOUR])

        val shift = options.add(mapOf("time" to "06:10", "date" to "2026-11-04", "repeat" to mapOf("freq" to "daily", "interval" to 3.0), "tag" to "shift")).wire
        assertEquals("2026-11-04", shift[AlarmOptionKeys.DATE])
        assertEquals("FREQ=DAILY;INTERVAL=3", shift[AlarmOptionKeys.REPEAT])
        assertEquals("shift", shift[AlarmOptionKeys.TAG])
        assertEquals(6, shift[AlarmOptionKeys.HOUR])
        assertEquals(10, shift[AlarmOptionKeys.MINUTE])
    }

    @Test
    fun weekdayShorthandAndStructuredTimeAndDates() {
        val wire = options.add(mapOf("time" to mapOf("hour" to 7.0, "minute" to 5.0, "second" to 9.0), "repeat" to listOf(1.0, 3.0, 5.0))).wire
        assertEquals(listOf(7, 5, 9), listOf(wire[AlarmOptionKeys.HOUR], wire[AlarmOptionKeys.MINUTE], wire[AlarmOptionKeys.SECOND]))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE,FR", wire[AlarmOptionKeys.REPEAT])

        // 2026-11-03T16:30Z is already 2026-11-04 in Asia/Shanghai, and 2026-11-03 in Pacific/Honolulu.
        val millis = 1793723400000.0
        assertEquals("2026-11-04", options.add(mapOf("time" to "6:10", "date" to millis)).wire[AlarmOptionKeys.DATE])
        assertEquals("2026-11-03", options.add(mapOf("time" to "6:10", "date" to millis, "timeZone" to "Pacific/Honolulu")).wire[AlarmOptionKeys.DATE])
        val excluded = options.add(mapOf("time" to "6:10", "exclude" to listOf("2026-12-25", "2026-12-24", "2026-12-25"))).wire[AlarmOptionKeys.EXCLUDE]
        assertEquals(listOf("2026-12-24", "2026-12-25"), excluded)
        assertEquals(1893456000000L, options.add(mapOf("at" to 1893456000000.0)).wire[AlarmOptionKeys.AT])
    }

    @Test
    fun unknownKeysAreNamedWithTheirPath() {
        assertInvalid("unknown option lable (known: time, date") { options.add(mapOf("time" to "07:30", "lable" to "x")) }
        assertInvalid("unknown options sound.vol, sound.loop (known: source, volume, rampSeconds)") {
            options.add(mapOf("time" to "07:30", "sound" to mapOf("vol" to 1.0, "loop" to true)))
        }
        assertInvalid("unknown option time.hours") { options.add(mapOf("time" to mapOf("hours" to 7.0, "minute" to 0.0))) }
        assertInvalid("unknown option snooze.count") { options.add(mapOf("time" to "07:30", "snooze" to mapOf("count" to 3.0))) }
        assertInvalid("unknown option filter.name") { options.filter(mapOf("name" to "x")) }
        assertInvalid("unknown option lead (known: events, leadSeconds)") { options.bindOptions(mapOf("lead" to 30.0)) }
    }

    @Test
    fun conflictingAndMissingFields() {
        assertInvalid("options need time or at") { options.add(mapOf("label" to "x")) }
        assertInvalid("time and at are exclusive") { options.add(mapOf("time" to "07:30", "at" to 1.0)) }
        assertInvalid("at is a one-shot moment and cannot repeat") { options.add(mapOf("at" to 1893456000000.0, "repeat" to "FREQ=DAILY")) }
        assertInvalid("at already holds the date") { options.add(mapOf("at" to 1893456000000.0, "date" to "2026-11-04")) }
        assertInvalid("time cannot be null") { options.add(mapOf("time" to null)) }
        assertInvalid("time is out of range") { options.add(mapOf("time" to "24:00")) }
        assertInvalid("time must be \"HH:mm\" or \"HH:mm:ss\", got \"7.30\"") { options.add(mapOf("time" to "7.30")) }
        assertInvalid("date is not a valid date, got \"2026-02-30\"") { options.add(mapOf("time" to "07:30", "date" to "2026-02-30")) }
        assertInvalid("timeZone is not a known IANA zone id") { options.add(mapOf("time" to "07:30", "timeZone" to "Mars/Base")) }
        assertInvalid("holidays.mode is required") { options.add(mapOf("time" to "07:30", "holidays" to mapOf("region" to "CN"))) }
        assertInvalid("holidays.region must be an ISO 3166-1 alpha-2 code") { options.add(mapOf("time" to "07:30", "holidays" to mapOf("region" to "China", "mode" to "skip"))) }
        assertInvalid("speak.text is required") { options.add(mapOf("time" to "07:30", "speak" to mapOf("mode" to "only"))) }
        assertInvalid("vibrate must be a boolean or an array of milliseconds") { options.add(mapOf("time" to "07:30", "vibrate" to "yes")) }
        assertCode(AlarmErrorCodes.INVALID_RULE, "BYHOUR is not supported") { options.add(mapOf("time" to "07:30", "repeat" to "FREQ=DAILY;BYHOUR=8")) }
    }

    @Test
    fun limitsAreLimitExceeded() {
        val label = "x".repeat(AlarmLimits.MAX_LABEL_CHARS + 1)
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "label has ${AlarmLimits.MAX_LABEL_CHARS + 1} characters") { options.add(mapOf("time" to "07:30", "label" to label)) }
        // Code points, not UTF-16 units: a label of emoji at the limit passes.
        val emoji = String(Character.toChars(0x1F514)).repeat(AlarmLimits.MAX_LABEL_CHARS)
        assertEquals(emoji, options.add(mapOf("time" to "07:30", "label" to emoji)).wire[AlarmOptionKeys.LABEL])
        val pattern = List(AlarmLimits.MAX_VIBRATE_PATTERN + 1) { 100.0 }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "vibrate has") { options.add(mapOf("time" to "07:30", "vibrate" to pattern)) }
        val dates = (1..AlarmLimits.MAX_EXCLUDE_DATES + 1).map { java.time.LocalDate.of(2027, 1, 1).plusDays(it.toLong()).toString() }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "exclude has") { options.add(mapOf("time" to "07:30", "exclude" to dates)) }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "count is at most ${AlarmLimits.MAX_UPCOMING_COUNT}") {
            options.count("count", (AlarmLimits.MAX_UPCOMING_COUNT + 1).toDouble(), AlarmLimits.MAX_UPCOMING_COUNT)
        }
        assertInvalid("count must be at least 1") { options.count("count", 0.0, AlarmLimits.MAX_PREVIEW_COUNT) }
        assertInvalid("count must be an integer") { options.count("count", 2.5, AlarmLimits.MAX_PREVIEW_COUNT) }
        assertEquals(AlarmLimits.MAX_PREVIEW_COUNT, options.count("count", AlarmLimits.MAX_PREVIEW_COUNT.toDouble(), AlarmLimits.MAX_PREVIEW_COUNT))
        assertNull(options.count("count", null, AlarmLimits.MAX_PREVIEW_COUNT))
        assertInvalid("sound.volume must be a number from") { options.add(mapOf("time" to "07:30", "sound" to mapOf("volume" to 1.5))) }
        assertInvalid("snooze.minutes must be") { options.add(mapOf("time" to "07:30", "snooze" to mapOf("minutes" to 0.0))) }
    }

    @Test
    fun ringtoneFilesResolveAgainstTheScriptDirectory() {
        val relative = options.add(mapOf("time" to "07:30", "sound" to mapOf("source" to "./ring.mp3", "volume" to 0.5)))
        assertEquals("/sdcard/Scripts/ring.mp3", relative.ringtoneFile)
        val imported = relative.withSoundSource("content://chime/ringtones/1")
        assertNull(imported.ringtoneFile)
        assertEquals(
            mapOf(AlarmOptionKeys.SOUND_SOURCE to "content://chime/ringtones/1", AlarmOptionKeys.SOUND_VOLUME to 0.5),
            imported.wire[AlarmOptionKeys.SOUND],
        )
        assertEquals("/sdcard/Scripts/ring.mp3", options.add(mapOf("time" to "07:30", "sound" to mapOf("source" to "file:///sdcard/Scripts/ring.mp3"))).ringtoneFile)

        val uri = options.add(mapOf("time" to "07:30", "sound" to mapOf("source" to "content://media/internal/audio/media/12")))
        assertNull("content URIs pass through", uri.ringtoneFile)
        assertEquals("silent", (options.add(mapOf("time" to "07:30", "sound" to mapOf("source" to "silent"))).wire[AlarmOptionKeys.SOUND] as Map<*, *>)[AlarmOptionKeys.SOUND_SOURCE])

        assertCode(AlarmErrorCodes.IO_FAILED, "no readable file at /sdcard/Scripts/missing.mp3") { options.add(mapOf("time" to "07:30", "sound" to mapOf("source" to "missing.mp3"))) }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "(20 MiB)") { options.add(mapOf("time" to "07:30", "sound" to mapOf("source" to "/sdcard/big.flac"))) }

        val preview = options.preview(mapOf("time" to "07:30", "sound" to mapOf("source" to "ring.mp3")))
        assertNull("preview never imports", preview.ringtoneFile)
        assertEquals(AlarmContract.SOUND_DEFAULT, (preview.wire[AlarmOptionKeys.SOUND] as Map<*, *>)[AlarmOptionKeys.SOUND_SOURCE])

        assertEquals("/sdcard/Scripts/after-wake.js", options.scriptPath("./after-wake.js"))
        assertEquals("/sdcard/other/x.js", options.scriptPath("/sdcard/other/x.js"))
        assertInvalid("script must be a non-empty path") { options.scriptPath(" ") }
    }

    @Test
    fun patchesSendClearedFieldsAsNullAndMergePartialGroups() {
        var snapshots = 0
        val stored = mapOf<String, Any?>(
            AlarmOptionKeys.HOUR to 7,
            AlarmOptionKeys.SOUND to mapOf(AlarmOptionKeys.SOUND_SOURCE to "content://chime/ringtones/1", AlarmOptionKeys.SOUND_VOLUME to 0.5),
            AlarmOptionKeys.SNOOZE to mapOf(AlarmOptionKeys.SNOOZE_ENABLED to true, AlarmOptionKeys.SNOOZE_MINUTES to 9, AlarmOptionKeys.SNOOZE_MAX to 3),
            AlarmOptionKeys.TIME_ZONE to "Pacific/Honolulu",
        )
        val snapshot = { snapshots++; stored }

        val label = options.patch(mapOf("label" to "new", "tag" to null), snapshot).wire
        assertEquals(mapOf(AlarmOptionKeys.LABEL to "new", AlarmOptionKeys.TAG to null), label)
        assertEquals("a patch without groups never reads the snapshot", 0, snapshots)

        val sound = options.patch(mapOf("sound" to mapOf("volume" to 0.9)), snapshot).wire
        assertEquals(mapOf(AlarmOptionKeys.SOUND_SOURCE to "content://chime/ringtones/1", AlarmOptionKeys.SOUND_VOLUME to 0.9), sound[AlarmOptionKeys.SOUND])
        val dropped = options.patch(mapOf("snooze" to mapOf("max" to null)), snapshot).wire
        assertEquals(mapOf(AlarmOptionKeys.SNOOZE_ENABLED to true, AlarmOptionKeys.SNOOZE_MINUTES to 9), dropped[AlarmOptionKeys.SNOOZE])
        // snooze: false turns snoozing off and keeps the stored minutes / max for a later snooze: true.
        assertEquals(
            mapOf(AlarmOptionKeys.SNOOZE_ENABLED to false, AlarmOptionKeys.SNOOZE_MINUTES to 9, AlarmOptionKeys.SNOOZE_MAX to 3),
            options.patch(mapOf("snooze" to false), snapshot).wire[AlarmOptionKeys.SNOOZE],
        )

        val cleared = options.patch(mapOf("repeat" to null, "sound" to null, "vibrate" to false), snapshot).wire
        assertTrue(cleared.containsKey(AlarmOptionKeys.REPEAT) && cleared[AlarmOptionKeys.REPEAT] == null)
        assertTrue(cleared.containsKey(AlarmOptionKeys.SOUND) && cleared[AlarmOptionKeys.SOUND] == null)
        assertEquals(false, cleared[AlarmOptionKeys.VIBRATE])
        assertTrue("vibrate false also clears the pattern", cleared.containsKey(AlarmOptionKeys.VIBRATE_PATTERN))

        // A patched date without timeZone uses the stored zone.
        assertEquals("2026-11-03", options.patch(mapOf("date" to 1793723400000.0), snapshot).wire[AlarmOptionKeys.DATE])

        assertInvalid("patch has nothing to change") { options.patch(emptyMap<String, Any?>(), snapshot) }
        assertInvalid("enabled cannot be null") { options.patch(mapOf("enabled" to null), snapshot) }
        val time = options.patch(mapOf("time" to "08:15"), snapshot).wire
        assertEquals(mapOf(AlarmOptionKeys.HOUR to 8, AlarmOptionKeys.MINUTE to 15, AlarmOptionKeys.SECOND to 0), time)
        assertFalse("new options leave cleared fields out", options.add(mapOf("time" to "07:30", "label" to null)).wire.containsKey(AlarmOptionKeys.LABEL))
    }

    @Test
    fun filtersMapToTheWireAndKeepRegExpOnTheHost() {
        val example = options.filter(mapOf("source" to "user", "enabled" to true))
        assertEquals(mapOf(AlarmOptionKeys.FILTER_SOURCES to listOf("user"), AlarmOptionKeys.FILTER_ENABLED to true), example.wire)
        assertNull(example.labelPattern)
        assertEquals(listOf("user", "script"), options.filter(mapOf("source" to listOf("user", "script", "user"))).wire!![AlarmOptionKeys.FILTER_SOURCES])

        val regex = options.filter(mapOf("label" to AlarmScriptRegex(Pattern.compile("^wake"), "/^wake/"), "tag" to "shift"))
        assertEquals(mapOf(AlarmOptionKeys.FILTER_TAG to "shift"), regex.wire)
        assertTrue(regex.matches("wake up"))
        assertFalse(regex.matches("report"))
        assertFalse(regex.matches(null))
        assertEquals(mapOf(AlarmOptionKeys.FILTER_LABEL to "exact"), options.filter(mapOf("label" to "exact")).wire)
        assertEquals(AlarmScriptOptions.Filter(null, null), options.filter(null))
        assertEquals(AlarmScriptOptions.Filter(null, null), options.filter(emptyMap<String, Any?>()))

        assertInvalid("filter.source must be 'user', 'script', 'tool', 'intent', got \"app\"") { options.filter(mapOf("source" to "app")) }
        assertInvalid("filter.source is an empty array") { options.filter(mapOf("source" to emptyList<Any>())) }
        assertInvalid("filter.label must be a string or a RegExp") { options.filter(mapOf("label" to 1.0)) }
    }

    @Test
    fun bindOptionsDefaultToRingAndRefuseALeadWithoutBeforeRing() {
        val plain = options.bindOptions(null)
        assertEquals(AlarmScriptOptions.Bind(null, null), plain)
        assertEquals(listOf(AlarmContract.EVENT_RING), AlarmBinding.of("a1", "/sdcard/Scripts/x.js", plain.events, plain.leadSeconds).events.toList())

        val dismiss = options.bindOptions(mapOf("events" to listOf("dismiss")))
        assertEquals(listOf("dismiss"), dismiss.events)
        val single = options.bindOptions(mapOf("events" to "dismiss"))
        assertEquals(listOf("dismiss"), single.events)

        // T32: leadSeconds only together with beforeRing.
        val lead = options.bindOptions(mapOf("events" to listOf("ring"), "leadSeconds" to 30.0))
        assertCode(AlarmErrorCodes.INVALID_OPTIONS, "leadSeconds") { AlarmBinding.of("a1", "/sdcard/Scripts/x.js", lead.events, lead.leadSeconds) }
        val before = options.bindOptions(mapOf("events" to listOf("beforeRing"), "leadSeconds" to 30.0))
        assertEquals(30, AlarmBinding.of("a1", "/sdcard/Scripts/x.js", before.events, before.leadSeconds).leadSeconds)

        assertInvalid("events is an empty array") { options.bindOptions(mapOf("events" to emptyList<Any>())) }
        assertInvalid("leadSeconds must be an integer") { options.bindOptions(mapOf("events" to listOf("beforeRing"), "leadSeconds" to 1.5)) }
    }

    @Test
    fun idsAndOtherArguments() {
        assertEquals("a1", options.id(" a1 "))
        assertInvalid("id must be a non-empty string, got 1") { options.id(1.0) }
        assertNull(options.optionalId(null))
        assertEquals(10, options.snoozeMinutes(10.0))
        assertInvalid("minutes must be") { options.snoozeMinutes(0.0) }
        assertInvalid("enabled must be a boolean") { options.enabled("yes") }
        assertEquals("permissions", options.page("permissions"))
    }

    private fun assertInvalid(fragment: String, block: () -> Unit) = assertCode(AlarmErrorCodes.INVALID_OPTIONS, fragment, block)

    private fun assertCode(code: String, fragment: String, block: () -> Unit) {
        try {
            block()
            fail("$code expected")
        } catch (e: AlarmPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$fragment'", e.error.message.contains(fragment))
        }
    }
}
