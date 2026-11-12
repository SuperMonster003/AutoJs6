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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ScriptableObject
import java.time.ZoneId

/**
 * Host side of `alarms.timers` / `alarms.stopwatch` (3-Chime Alarm roadmap P7.3, derived decisions T130 - T135): the
 * duration forms and their bounds, the timer options, the `addTime` amount, the script values of timers, stopwatch states
 * and laps, and the `Timer` snapshot methods. Inputs are value trees as `AlarmCalls.tree` produces them (numbers are Double).
 */
class AlarmTimersTest {

    private val files = mapOf("/sdcard/Scripts/ring.mp3" to 1024L, "/sdcard/big.flac" to AlarmLimits.MAX_RINGTONE_BYTES + 1)
    private val options = AlarmScriptOptions(
        AlarmScriptOptions.Env(
            resolvePath = { path -> if (path.startsWith("/")) path else "/sdcard/Scripts/" + path.removePrefix("./") },
            fileSize = { path -> files[path] },
            deviceZone = { ZoneId.of("Asia/Shanghai") },
        )
    )

    @Test
    fun durationsAreMillisecondsOrUnitStrings() {
        assertEquals(1_000L, millis(1_000.0))
        assertEquals(90_000L, millis(90_000.0))
        assertEquals(1_500_000L, millis("25m"))
        assertEquals(5_400_000L, millis("1h30m"))
        assertEquals(90_000L, millis("90s"))
        assertEquals(5_415_000L, millis("1H 30m 15S"))
        assertEquals(7_200_000L, millis(" 2h "))
        assertEquals(1_000L, millis("0h0m1s"))
        assertEquals("100 h is the upper bound", AlarmLimits.MAX_TIMER_MILLIS, millis("100h"))
        assertEquals(AlarmLimits.MAX_TIMER_MILLIS, millis(AlarmLimits.MAX_TIMER_MILLIS.toDouble()))
    }

    @Test
    fun durationsOutsideTheBoundsOrMalformedFail() {
        for (duration in listOf<Any>(999.0, 0.0, AlarmLimits.MAX_TIMER_MILLIS + 1.0, "100h1s", "0s", "1000000000h")) {
            assertInvalid("duration must be 1 s - 100 h (1000 - 360000000 ms)") { millis(duration) }
        }
        assertInvalid("duration must not be negative") { millis(-1_000.0) }
        assertInvalid("duration must not be negative") { millis("-5m") }
        assertInvalid("duration must be an integer") { millis(1_500.5) }
        assertInvalid("duration must be an integer") { millis(Double.NaN) }
        assertInvalid("duration is out of range") { millis("99999999999h") }
        for (duration in listOf("", "  ", "1h30", "30m1h", "1d", "1.5h", "5", "m", "1h1h")) {
            assertInvalid("duration must be integral milliseconds or a duration such as \"25m\", \"1h30m\" or \"90s\"") { millis(duration) }
        }
        assertInvalid("duration must be integral milliseconds") { millis(true) }
        assertInvalid("duration must be integral milliseconds") { millis(null) }
        assertInvalid("duration must be integral milliseconds") { millis(listOf(1.0)) }
    }

    @Test
    fun timerOptionsAreCheckedOnTheHost() {
        val full = options.timer(
            "25m",
            mapOf(
                "label" to "tea",
                "sound" to mapOf("source" to "./ring.mp3", "volume" to 0.5),
                "vibrate" to listOf(0.0, 300.0, 200.0, 300.0),
                "speak" to mapOf("text" to "tea is ready"),
                "autoSilenceMinutes" to 5.0,
            ),
        )
        assertEquals("/sdcard/Scripts/ring.mp3", full.ringtoneFile)
        val wire = full.wire
        assertEquals(1_500_000L, wire[AlarmOptionKeys.DURATION_MILLIS])
        assertEquals("tea", wire[AlarmOptionKeys.LABEL])
        assertEquals(0.5, (wire[AlarmOptionKeys.SOUND] as Map<*, *>)[AlarmOptionKeys.SOUND_VOLUME])
        assertEquals(true, wire[AlarmOptionKeys.VIBRATE])
        assertArrayEquals(longArrayOf(0, 300, 200, 300), wire[AlarmOptionKeys.VIBRATE_PATTERN] as LongArray)
        assertEquals("tea is ready", (wire[AlarmOptionKeys.SPEAK] as Map<*, *>)[AlarmOptionKeys.SPEAK_TEXT])
        assertEquals(5, wire[AlarmOptionKeys.AUTO_SILENCE_MINUTES])
        assertNull("the source is replaced once the file is imported", full.withSoundSource("content://chime/ringtones/1").ringtoneFile)

        val plain = options.timer(60_000.0, null)
        assertEquals(mapOf<String, Any?>(AlarmOptionKeys.DURATION_MILLIS to 60_000L), plain.wire)
        assertNull(plain.ringtoneFile)
        assertEquals("null options are left out", plain.wire, options.timer(60_000.0, mapOf("label" to null, "sound" to null, "speak" to null)).wire)
        assertEquals(false, options.timer("1m", mapOf("vibrate" to false)).wire[AlarmOptionKeys.VIBRATE])

        assertInvalid("unknown option repeat (known: label, sound, vibrate, speak, autoSilenceMinutes)") {
            options.timer("1m", mapOf("repeat" to "FREQ=DAILY"))
        }
        assertInvalid("unknown options snooze, time") { options.timer("1m", mapOf("snooze" to 9.0, "time" to "07:30")) }
        assertInvalid("timer options must be an object") { options.timer("1m", "tea") }
        assertInvalid("vibrate cannot be null") { options.timer("1m", mapOf("vibrate" to null)) }
        assertInvalid("vibrate must be a boolean or an array of milliseconds") { options.timer("1m", mapOf("vibrate" to "on")) }
        assertInvalid("speak.text is required") { options.timer("1m", mapOf("speak" to mapOf("mode" to "only"))) }
        assertInvalid("autoSilenceMinutes must be") { options.timer("1m", mapOf("autoSilenceMinutes" to 0.0)) }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "at most ${AlarmLimits.MAX_LABEL_CHARS}") {
            options.timer("1m", mapOf("label" to "x".repeat(AlarmLimits.MAX_LABEL_CHARS + 1)))
        }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "(20 MiB)") { options.timer("1m", mapOf("sound" to mapOf("source" to "/sdcard/big.flac"))) }
        assertInvalid("duration must be 1 s - 100 h") { options.timer(500.0, mapOf("label" to "too short")) }
    }

    @Test
    fun addTimeAmountsMayBeNegativeWithinTheRange() {
        assertEquals(AlarmLimits.MIN_TIMER_MILLIS - AlarmLimits.MAX_TIMER_MILLIS, AlarmScriptOptions.MIN_ADD_MILLIS)
        assertEquals(60_000L, options.addMillis(60_000.0))
        assertEquals(-300_000L, options.addMillis("-5m"))
        assertEquals(-300_000L, options.addMillis(-300_000.0))
        assertEquals(3_600_000L, options.addMillis("1h"))
        assertEquals(0L, options.addMillis(0.0))
        assertEquals(AlarmScriptOptions.MIN_ADD_MILLIS, options.addMillis(AlarmScriptOptions.MIN_ADD_MILLIS.toDouble()))
        assertEquals(AlarmLimits.MAX_TIMER_MILLIS, options.addMillis("100h"))
        for (amount in listOf<Any>(AlarmScriptOptions.MIN_ADD_MILLIS - 1.0, AlarmLimits.MAX_TIMER_MILLIS + 1.0, "-100h", "100h1s")) {
            assertInvalid("millis must be -359999000 - 360000000 (the remaining time must stay within 1 s - 100 h)") { options.addMillis(amount) }
        }
        assertInvalid("millis must be an integer") { options.addMillis(1.5) }
        assertInvalid("millis must be integral milliseconds or a duration") { options.addMillis("5") }
        assertInvalid("millis must be integral milliseconds or a duration") { options.addMillis(null) }
    }

    @Test
    fun scriptValuesOfTimersStopwatchStatesAndLaps() {
        val timer = AlarmScriptValues.timer(
            mapOf(
                AlarmResultKeys.ID to "t_1",
                AlarmOptionKeys.LABEL to "tea",
                AlarmResultKeys.DURATION_MILLIS to 1_500_000L,
                AlarmResultKeys.REMAINING_MILLIS to 1_200_000L,
                AlarmResultKeys.STATE to AlarmContract.TIMER_RUNNING,
                AlarmResultKeys.ENDS_AT to 1_800_000_000_000L,
                AlarmOptionKeys.VIBRATE to true,
                AlarmOptionKeys.VIBRATE_PATTERN to longArrayOf(0, 300),
                "future" to 1,
            )
        )
        assertEquals(
            listOf("id", "label", "durationMillis", "remainingMillis", "state", "endsAt", "sound", "vibrate", "speak", "autoSilenceMinutes", "future"),
            timer.keys.toList(),
        )
        assertEquals(1_500_000, timer["durationMillis"])
        assertEquals(1.8e12, timer["endsAt"])
        assertEquals("the pattern stands for vibrate", listOf(0, 300), timer["vibrate"])
        assertNull(timer["sound"])
        assertEquals(1, timer["future"])
        assertEquals(false, AlarmScriptValues.timer(mapOf(AlarmResultKeys.ID to "t_2", AlarmOptionKeys.VIBRATE to false))["vibrate"])

        val state = AlarmScriptValues.stopwatch(
            mapOf(
                AlarmResultKeys.STATE to AlarmContract.STOPWATCH_RUNNING,
                AlarmResultKeys.ELAPSED_MILLIS to 65_000L,
                AlarmResultKeys.LAPS to listOf(mapOf(AlarmResultKeys.LAP_MILLIS to 30_000L, AlarmResultKeys.LAP_INDEX to 1, AlarmResultKeys.TOTAL_MILLIS to 30_000L)),
            )
        )
        assertEquals(listOf("state", "elapsedMillis", "laps"), state.keys.toList())
        assertEquals(listOf(mapOf("index" to 1, "lapMillis" to 30_000, "totalMillis" to 30_000)), state["laps"])
        assertEquals(listOf("index", "lapMillis", "totalMillis"), ((state["laps"] as List<*>)[0] as Map<*, *>).keys.toList())
        val idle = AlarmScriptValues.stopwatch(mapOf(AlarmResultKeys.STATE to AlarmContract.STOPWATCH_IDLE, AlarmResultKeys.ELAPSED_MILLIS to 0L))
        assertEquals("no laps is an empty array", emptyList<Any?>(), idle["laps"])

        val lap = AlarmScriptValues.lap(mapOf(AlarmResultKeys.TOTAL_MILLIS to 65_000L, AlarmResultKeys.LAP_INDEX to 2, AlarmResultKeys.LAP_MILLIS to 35_000L))
        assertEquals(listOf("index", "lapMillis", "totalMillis"), lap.keys.toList())
        assertEquals(35_000, lap["lapMillis"])

        val limits = AlarmScriptValues.limits()
        assertEquals(AlarmLimits.MAX_TIMERS, limits["maxTimers"])
        assertEquals(AlarmLimits.MIN_TIMER_MILLIS, limits["minTimerMillis"])
        assertEquals(AlarmLimits.MAX_TIMER_MILLIS, limits["maxTimerMillis"])
        assertEquals(AlarmLimits.MAX_STOPWATCH_LAPS, limits["maxStopwatchLaps"])
    }

    @Test
    fun timerSnapshotMethodsForwardTheirNameTheIdAndTheArguments() {
        assertEquals(listOf("pause" to 0, "resume" to 0, "addTime" to 1, "reset" to 0, "cancel" to 0, "bind" to 1), AlarmsTimers.TIMER_METHODS)
        assertEquals(
            listOf("update", "remove", "enable", "disable", "skipNext", "cancelSkip", "bind", "unbind"),
            Alarms.ALARM_METHODS.map { it.first },
        )
        val context = Context.enter().apply {
            languageVersion = Context.VERSION_ES6
            isInterpretedMode = true
        }
        try {
            val scope = TopLevelScope().apply { initStandardObjects(context, false) }
            val forwarded = ArrayList<String>()
            val proto = AlarmCalls.snapshotPrototype(context, scope, AlarmsTimers.TIMER_METHODS) { name, id, rest ->
                forwarded += "$name(" + (listOf(id) + rest.toList()).joinToString { if (it == null) "null" else Context.toString(it) } + ")"
                name == "cancel"
            }
            val timer = context.newObject(scope).apply {
                ScriptableObject.putProperty(this, "id", "t_1")
                prototype = proto
            }
            ScriptableObject.putProperty(scope, "timer", timer)
            val result = Context.toString(
                context.evaluateString(
                    scope,
                    """
                    timer.pause();
                    timer.addTime(60000);
                    timer.addTime('-5m', undefined);
                    timer.bind('/x.js', undefined, undefined);
                    timer.bind('/y.js', { events: ['dismiss'] });
                    var cancelled = timer.cancel();
                    var detached = timer.reset;
                    detached();
                    JSON.stringify({
                        keys: Object.keys(timer),
                        inherited: 'pause' in timer && !timer.hasOwnProperty('pause'),
                        lengths: ['pause', 'resume', 'addTime', 'reset', 'cancel', 'bind'].map(function (k) { return timer[k].length; }),
                        cancelled: cancelled
                    });
                    """.trimIndent(),
                    "test.js", 1, null,
                )
            )
            assertEquals("""{"keys":["id"],"inherited":true,"lengths":[0,0,1,0,0,1],"cancelled":true}""", result)
            assertEquals(
                listOf("pause(t_1)", "addTime(t_1, 60000)", "addTime(t_1, -5m)", "bind(t_1, /x.js)", "bind(t_1, /y.js, [object Object])", "cancel(t_1)", "reset(null)"),
                forwarded,
            )
        } finally {
            Context.exit()
        }
    }

    private fun millis(duration: Any?): Any? = options.timer(duration, null).wire[AlarmOptionKeys.DURATION_MILLIS]

    private fun assertInvalid(fragment: String, block: () -> Unit) = assertCode(AlarmErrorCodes.INVALID_OPTIONS, fragment, block)

    private fun assertCode(code: String, fragment: String, block: () -> Unit) {
        try {
            block()
            fail("$code expected")
        } catch (e: AlarmPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$fragment'", e.error.message.contains(fragment))
            assertFalse(e.error.message.isBlank())
        }
    }
}
