package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.autojs.rhino.TopLevelScope
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.autojs.plugin.alarm.api.AlarmResultKeys
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ScriptableObject
import java.time.ZoneId

/**
 * Host side of `alarms.holidays` and of `AlarmEvent.skip` / `ring` (3-Chime Alarm roadmap P8.5 / P8.4, derived decisions
 * T200 - T208): regions with upstream subdivision codes, dates and years, the skip reason and the ring overrides, the
 * script values of regions, entries and the data info, and the `skip` / `ring` methods on a `beforeRing` event object.
 * Inputs are value trees as `AlarmCalls.tree` produces them (numbers are Double).
 */
class AlarmHolidaysTest {

    private val files = mapOf("/sdcard/Scripts/ring.mp3" to 1024L, "/sdcard/big.flac" to AlarmLimits.MAX_RINGTONE_BYTES + 1)

    /** 2026-11-13 23:30 in Shanghai, already 2026-11-13 15:30 in UTC. */
    private val now = 1_794_583_800_000L

    private val options = AlarmScriptOptions(
        AlarmScriptOptions.Env(
            resolvePath = { path -> if (path.startsWith("/")) path else "/sdcard/Scripts/" + path.removePrefix("./") },
            fileSize = { path -> files[path] },
            deviceZone = { ZoneId.of("Asia/Shanghai") },
            now = { now },
        )
    )

    // ---------------------------------------------------------------- regions (T200)

    @Test
    fun regionsKeepTheUpstreamSubdivisionCodes() {
        assertEquals("CN", options.region("region", "cn"))
        assertEquals("CN", options.region("region", " CN "))
        assertEquals("US-CA", options.region("region", "us-CA"))
        assertEquals("AU-NSW Western", options.region("region", "au-NSW Western"))
        assertEquals("BE-Flemish", options.region("region", "BE-Flemish"))
        assertEquals("BR-S\u00e3o Paulo Capital", options.region("region", "BR-S\u00e3o Paulo Capital"))
        assertEquals("CH-Stadt Zurich", options.region("region", "CH-Stadt Zurich"))
        assertEquals("only the first '-' separates", "XX-a-b", options.region("region", "xx-a-b"))
        assertEquals("CN-" + "s".repeat(AlarmScriptOptions.MAX_SUBDIVISION_CHARS), options.region("region", "CN-" + "s".repeat(AlarmScriptOptions.MAX_SUBDIVISION_CHARS)))
        assertEquals("the value as a whole is trimmed", "CN-x", options.region("region", " cn-x "))
        for (bad in listOf("", "C", "CHN", "C1", "CN-", "CN- x", "CN-a\u0001b", "-CA", "CN-" + "s".repeat(AlarmScriptOptions.MAX_SUBDIVISION_CHARS + 1))) {
            assertInvalid("region must be an ISO 3166-1 alpha-2 code") { options.region("region", bad) }
        }
        for (bad in listOf<Any?>(86.0, true)) {
            assertInvalid("region must be a string") { options.region("region", bad) }
        }
        assertNull(options.optionalRegion(null))
        assertEquals("JP", options.optionalRegion("jp"))
    }

    @Test
    fun alarmHolidayRegionsUseTheSameRule() {
        val wire = options.add(mapOf("time" to "07:30", "holidays" to mapOf("region" to "au-NSW Western", "mode" to "skip"))).wire
        assertEquals("AU-NSW Western", (wire[AlarmOptionKeys.HOLIDAYS] as Map<*, *>)[AlarmOptionKeys.HOLIDAY_REGION])
        assertInvalid("holidays.region must be an ISO 3166-1 alpha-2 code") {
            options.add(mapOf("time" to "07:30", "holidays" to mapOf("region" to "CHN", "mode" to "skip")))
        }
    }

    // ---------------------------------------------------------------- dates and years (T201, T202)

    @Test
    fun datesDefaultToTodayInTheDeviceZone() {
        assertEquals("2026-11-13", options.holidayDate(null))
        assertEquals("2026-10-01", options.holidayDate("2026-10-01"))
        assertEquals("2026-10-01", options.holidayDate(" 2026-10-01 "))
        assertEquals("a timestamp gives its local date in the device zone", "2026-11-14", options.holidayDate((now + 3_600_000).toDouble()))
        assertInvalid("date must be \"YYYY-MM-DD\", a Date or a timestamp") { options.holidayDate("2026/10/01") }
        assertInvalid("date is not a valid date") { options.holidayDate("2026-02-30") }
        assertInvalid("date must be a Date or a timestamp") { options.holidayDate(Double.NaN) }
        assertInvalid("date must be \"YYYY-MM-DD\", a Date or a timestamp") { options.holidayDate(true) }

        assertEquals(2026, options.holidayYear(2026.0))
        assertEquals(1, options.holidayYear(1.0))
        assertEquals(9999, options.holidayYear(9999.0))
        assertInvalid("year must be 1 - 9999") { options.holidayYear(0.0) }
        assertInvalid("year must be 1 - 9999") { options.holidayYear(10_000.0) }
        assertInvalid("year must be an integer") { options.holidayYear(2026.5) }
        assertInvalid("year") { options.holidayYear("2026") }
        assertInvalid("year") { options.holidayYear(null) }
    }

    // ---------------------------------------------------------------- skip reason and ring overrides (T208)

    @Test
    fun skipReasonsAreTrimmedAndLimited() {
        assertNull(options.skipReason(null))
        assertNull("a blank reason sends none", options.skipReason("   "))
        assertEquals("rain", options.skipReason("  rain "))
        val longest = "\u96e8".repeat(AlarmLimits.MAX_LABEL_CHARS)
        assertEquals(longest, options.skipReason(longest))
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "reason has 101 characters, at most 100") { options.skipReason(longest + "x") }
        assertInvalid("reason must be a string") { options.skipReason(1.0) }
    }

    @Test
    fun ringOverridesFollowTheTimerOptions() {
        assertTrue(options.ringOverrides(null).wire.isEmpty())
        assertTrue(options.ringOverrides(emptyMap<String, Any?>()).wire.isEmpty())
        val overrides = options.ringOverrides(
            mapOf(
                "label" to "take an umbrella",
                "sound" to mapOf("source" to "./ring.mp3"),
                "vibrate" to listOf(0.0, 300.0, 200.0, 300.0),
                "speak" to mapOf("text" to "It will rain at 9"),
            )
        )
        assertEquals("/sdcard/Scripts/ring.mp3", overrides.ringtoneFile)
        assertEquals("take an umbrella", overrides.wire[AlarmOptionKeys.LABEL])
        assertEquals(true, overrides.wire[AlarmOptionKeys.VIBRATE])
        assertArrayEquals(longArrayOf(0, 300, 200, 300), overrides.wire[AlarmOptionKeys.VIBRATE_PATTERN] as LongArray)
        assertEquals("It will rain at 9", (overrides.wire[AlarmOptionKeys.SPEAK] as Map<*, *>)[AlarmOptionKeys.SPEAK_TEXT])
        assertTrue(overrides.wire.keys.all { it in AlarmContract.BEFORE_RING_OVERRIDE_KEYS })
        assertEquals(false, options.ringOverrides(mapOf("vibrate" to false)).wire[AlarmOptionKeys.VIBRATE])

        assertInvalid("unknown option time (known: label, sound, vibrate, speak)") { options.ringOverrides(mapOf("time" to "07:30")) }
        assertInvalid("vibrate cannot be null") { options.ringOverrides(mapOf("vibrate" to null)) }
        assertInvalid("speak.text is required") { options.ringOverrides(mapOf("speak" to mapOf("rate" to 1.2))) }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "label has 101 characters") { options.ringOverrides(mapOf("label" to "x".repeat(101))) }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "") { options.ringOverrides(mapOf("sound" to mapOf("source" to "/sdcard/big.flac"))) }
        assertInvalid("ring overrides must be an object") { options.ringOverrides("loud") }
    }

    // ---------------------------------------------------------------- values (T203 - T205)

    @Test
    fun holidayValuesHaveTheirScriptShape() {
        val region = AlarmScriptValues.holidayRegion(
            mapOf(
                AlarmResultKeys.CODE to "CN",
                AlarmResultKeys.NAME to "China",
                AlarmResultKeys.FIRST_YEAR to 2020,
                AlarmResultKeys.LAST_YEAR to 2035,
                AlarmResultKeys.HAS_MAKEUP_WORKDAYS to true,
                "estimatedFrom" to 2027,
            )
        )
        assertEquals(listOf("code", "name", "years", "hasMakeupWorkdays", "estimatedFrom"), region.keys.toList())
        assertEquals(listOf(2020, 2035), region["years"])
        assertEquals(true, region["hasMakeupWorkdays"])
        assertEquals(2027, region["estimatedFrom"])
        assertEquals(false, AlarmScriptValues.holidayRegion(mapOf(AlarmResultKeys.CODE to "US"))["hasMakeupWorkdays"])

        val entry = AlarmScriptValues.holidayEntry(mapOf(AlarmResultKeys.TYPE to "workday", AlarmResultKeys.DATE to "2026-10-10", AlarmResultKeys.NAME to "National Day"))
        assertEquals(listOf("date", "name", "type"), entry.keys.toList())

        val info = AlarmScriptValues.holidayInfo(mapOf(AlarmResultKeys.UPDATED_AT to 1.0, AlarmResultKeys.VERSION to "2026.11.12", "estimated" to listOf("CN 2027")))
        assertEquals(listOf("version", "source", "updatedAt", "estimated"), info.keys.toList())
        assertNull(info["source"])
    }

    // ---------------------------------------------------------------- AlarmEvent.skip / ring (T207)

    @Test
    fun beforeRingEventsGetHiddenSkipAndRingMethods() {
        val context = Context.enter().apply {
            languageVersion = Context.VERSION_ES6
            isInterpretedMode = true
        }
        try {
            val scope = TopLevelScope().apply { initStandardObjects(context, false) }
            val forwarded = ArrayList<String>()
            val event = context.newObject(scope).apply {
                ScriptableObject.putProperty(this, "type", "beforeRing")
                ScriptableObject.putProperty(this, "occurrence", "o1")
            }
            val decorated = AlarmDecisions.withMethods(
                context, scope, event,
                { args -> forwarded += "skip(" + args.joinToString { Context.toString(it) } + ")"; true },
                { args -> forwarded += "ring(" + args.size + ")"; false },
            )
            ScriptableObject.putProperty(scope, "e", decorated)
            val result = Context.toString(
                context.evaluateString(
                    scope,
                    """
                    [
                        Object.keys(e).join(),
                        JSON.stringify(e),
                        e.skip('rain'),
                        e.skip(),
                        e.ring(undefined),
                        e.ring({ label: 'x' }),
                        typeof e.skip,
                        e.propertyIsEnumerable('skip'),
                        e.hasOwnProperty('ring'),
                    ].join('|')
                    """.trimIndent(),
                    "<test>", 1, null,
                )
            )
            assertEquals("type,occurrence|{\"type\":\"beforeRing\",\"occurrence\":\"o1\"}|true|true|false|false|function|false|false", result)
            assertEquals(listOf("skip(rain)", "skip()", "ring(0)", "ring(1)"), forwarded)
            assertEquals("a non-object is returned as it is", "x", AlarmDecisions.withMethods(context, scope, "x", { null }, { null }))
        } finally {
            Context.exit()
        }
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
