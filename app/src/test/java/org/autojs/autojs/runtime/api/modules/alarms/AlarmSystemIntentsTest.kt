package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The `AlarmClock` Intents of `alarms.system` (3-Chime Alarm roadmap P1.5, appendix A 9) as snapshots of their action,
 * extras and target package: `days` 0 - 6 become `Calendar` constants, `skipUi` is true unless given (D23), the options
 * are checked with unknown keys named, and an action above the device API level fails with `UNSUPPORTED`. The wire
 * values are spelled out so that a change of an `AlarmClock` constant or of the mapping shows here.
 */
class AlarmSystemIntentsTest {

    @Test
    fun setAlarmSnapshot() {
        val spec = AlarmSystemIntents.setAlarm(
            mapOf("hour" to 7.0, "minute" to 30.0, "label" to "起床", "days" to listOf(5.0, 1.0, 2.0, 3.0, 4.0, 1.0), "vibrate" to true, "ringtone" to "silent"),
            31,
        )
        assertEquals(
            "android.intent.action.SET_ALARM {android.intent.extra.alarm.HOUR=7, android.intent.extra.alarm.MINUTES=30, " +
                "android.intent.extra.alarm.MESSAGE=起床, android.intent.extra.alarm.DAYS=[2, 3, 4, 5, 6], android.intent.extra.alarm.VIBRATE=true, " +
                "android.intent.extra.alarm.RINGTONE=silent, android.intent.extra.alarm.SKIP_UI=true} package=null",
            snapshot(spec),
        )
        // Sunday 0 is Calendar.SUNDAY (1), Saturday 6 is Calendar.SATURDAY (7); skipUi as given; a ringtone URI passes.
        assertEquals(
            "android.intent.action.SET_ALARM {android.intent.extra.alarm.HOUR=0, android.intent.extra.alarm.MINUTES=0, " +
                "android.intent.extra.alarm.DAYS=[1, 7], android.intent.extra.alarm.RINGTONE=content://media/internal/audio/media/12, " +
                "android.intent.extra.alarm.SKIP_UI=false} package=com.google.android.deskclock",
            snapshot(
                AlarmSystemIntents.setAlarm(
                    mapOf(
                        "hour" to 0.0, "minute" to 0.0, "days" to listOf(6.0, 0.0), "ringtone" to "content://media/internal/audio/media/12",
                        "skipUi" to false, "package" to " com.google.android.deskclock ",
                    ),
                    24,
                ),
            ),
        )
        val days = AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "days" to listOf(1.0)), 31).extras["android.intent.extra.alarm.DAYS"]
        assertTrue("EXTRA_DAYS goes out as an ArrayList<Integer>", days is ArrayList<*> && days.single() is Int)
    }

    @Test
    fun setTimerAndThePackageOnlyActions() {
        assertEquals(
            "android.intent.action.SET_TIMER {android.intent.extra.alarm.LENGTH=90, android.intent.extra.alarm.MESSAGE=tea, android.intent.extra.alarm.SKIP_UI=true} package=null",
            snapshot(AlarmSystemIntents.setTimer(mapOf("seconds" to 90.0, "label" to "tea"), 31)),
        )
        assertEquals("android.intent.action.SHOW_ALARMS {} package=null", snapshot(AlarmSystemIntents.showAlarms(null, 24)))
        assertEquals("android.intent.action.SHOW_TIMERS {} package=null", snapshot(AlarmSystemIntents.showTimers(emptyMap<String, Any?>(), 26)))
        assertEquals("android.intent.action.DISMISS_TIMER {} package=com.android.deskclock", snapshot(AlarmSystemIntents.dismissTimer(mapOf("package" to "com.android.deskclock"), 28)))
        assertInvalid("seconds must be 1 - 86400, got 0") { AlarmSystemIntents.setTimer(mapOf("seconds" to 0.0), 31) }
        assertInvalid("seconds must be 1 - 86400, got 86401") { AlarmSystemIntents.setTimer(mapOf("seconds" to 86401.0), 31) }
        assertInvalid("seconds is required") { AlarmSystemIntents.setTimer(mapOf("label" to "tea"), 31) }
        assertInvalid("unknown option minutes (known: package)") { AlarmSystemIntents.showAlarms(mapOf("minutes" to 1.0), 31) }
    }

    @Test
    fun dismissAndSnoozeAlarm() {
        assertEquals(
            "android.intent.action.DISMISS_ALARM {android.intent.extra.alarm.SEARCH_MODE=android.next} package=null",
            snapshot(AlarmSystemIntents.dismissAlarm(null, 23)),
        )
        assertEquals(
            "android.intent.action.DISMISS_ALARM {android.intent.extra.alarm.SEARCH_MODE=android.all} package=null",
            snapshot(AlarmSystemIntents.dismissAlarm(mapOf("mode" to "all"), 31)),
        )
        assertEquals(
            "android.intent.action.DISMISS_ALARM {android.intent.extra.alarm.SEARCH_MODE=android.time, android.intent.extra.alarm.HOUR=6, " +
                "android.intent.extra.alarm.MINUTES=45} package=null",
            snapshot(AlarmSystemIntents.dismissAlarm(mapOf("mode" to "time", "hour" to 6.0, "minute" to 45.0), 31)),
        )
        assertEquals(
            "android.intent.action.DISMISS_ALARM {android.intent.extra.alarm.SEARCH_MODE=android.label, android.intent.extra.alarm.MESSAGE=chime-test} package=null",
            snapshot(AlarmSystemIntents.dismissAlarm(mapOf("mode" to "label", "label" to "chime-test"), 31)),
        )
        assertInvalid("mode 'time' needs hour and minute") { AlarmSystemIntents.dismissAlarm(mapOf("mode" to "time", "hour" to 6.0), 31) }
        assertInvalid("mode 'label' needs label") { AlarmSystemIntents.dismissAlarm(mapOf("mode" to "label"), 31) }
        assertInvalid("hour and minute need mode 'time'") { AlarmSystemIntents.dismissAlarm(mapOf("hour" to 6.0, "minute" to 0.0), 31) }
        assertInvalid("label needs mode 'label'") { AlarmSystemIntents.dismissAlarm(mapOf("mode" to "time", "hour" to 6.0, "minute" to 0.0, "label" to "x"), 31) }
        assertInvalid("mode must be 'next', 'all', 'time', 'label', got") { AlarmSystemIntents.dismissAlarm(mapOf("mode" to "first"), 31) }

        assertEquals(
            "android.intent.action.SNOOZE_ALARM {android.intent.extra.alarm.SNOOZE_DURATION=5} package=null",
            snapshot(AlarmSystemIntents.snoozeAlarm(mapOf("minutes" to 5.0), 31)),
        )
        assertEquals("android.intent.action.SNOOZE_ALARM {} package=null", snapshot(AlarmSystemIntents.snoozeAlarm(null, 31)))
        assertInvalid("minutes must be 1 - 60, got 61") { AlarmSystemIntents.snoozeAlarm(mapOf("minutes" to 61.0), 31) }
    }

    @Test
    fun actionsBelowTheirApiLevelAreUnsupported() {
        assertUnsupported("alarms.system.showTimers needs Android API 26 or later, this device has API 25") { AlarmSystemIntents.showTimers(null, 25) }
        assertUnsupported("alarms.system.dismissTimer needs Android API 28 or later, this device has API 27") { AlarmSystemIntents.dismissTimer(null, 27) }
        assertUnsupported("alarms.system.dismissAlarm needs Android API 23 or later") { AlarmSystemIntents.dismissAlarm(null, 22) }
        assertUnsupported("alarms.system.snoozeAlarm needs Android API 23 or later") { AlarmSystemIntents.snoozeAlarm(null, 22) }
        // The options are checked first, so a wrong call fails the same way on every device.
        assertInvalid("unknown option mode") { AlarmSystemIntents.dismissTimer(mapOf("mode" to "all"), 27) }
        assertEquals(
            listOf("setAlarm 19", "setTimer 19", "showAlarms 19", "showTimers 26", "dismissAlarm 23", "snoozeAlarm 23", "dismissTimer 28"),
            AlarmSystemIntents.Action.entries.map { "${it.scriptName} ${it.minSdk}" },
        )
    }

    @Test
    fun optionsAreChecked() {
        assertInvalid("options are required") { AlarmSystemIntents.setAlarm(null, 31) }
        assertInvalid("options must be an object, got") { AlarmSystemIntents.setAlarm("7:30", 31) }
        assertInvalid("unknown options hours, repeat (known: hour, minute, label, days, vibrate, ringtone, skipUi, package)") {
            AlarmSystemIntents.setAlarm(mapOf("hours" to 7.0, "minute" to 0.0, "repeat" to "FREQ=DAILY"), 31)
        }
        assertInvalid("hour is required") { AlarmSystemIntents.setAlarm(mapOf("minute" to 0.0), 31) }
        assertInvalid("hour must be 0 - 23, got 24") { AlarmSystemIntents.setAlarm(mapOf("hour" to 24.0, "minute" to 0.0), 31) }
        assertInvalid("minute must be an integer, got 7.5") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 7.5), 31) }
        assertInvalid("days is an empty array") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "days" to emptyList<Any>()), 31) }
        assertInvalid("days[] must be 0 - 6, got 7") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "days" to listOf(7.0)), 31) }
        assertInvalid("days must be an array of weekday numbers") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "days" to 1.0), 31) }
        assertInvalid("ringtone must be 'silent' or a ringtone URI") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "ringtone" to "loud"), 31) }
        assertInvalid("vibrate must be a boolean") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "vibrate" to "yes"), 31) }
        assertInvalid("package must be an application package name") { AlarmSystemIntents.setAlarm(mapOf("hour" to 7.0, "minute" to 0.0, "package" to "deskclock"), 31) }
    }

    @Test
    fun handlerActionNames() {
        assertEquals(AlarmSystemIntents.Action.SET_ALARM, AlarmSystemIntents.Action.of(null))
        assertEquals("android.intent.action.DISMISS_TIMER", AlarmSystemIntents.Action.of("dismissTimer").action)
        assertInvalid("action must be 'setAlarm', 'setTimer', 'showAlarms', 'showTimers', 'dismissAlarm', 'snoozeAlarm', 'dismissTimer', got") {
            AlarmSystemIntents.Action.of("alarm")
        }
        assertNull(AlarmSystemIntents.showAlarms(null, 31).packageName)
    }

    private fun snapshot(spec: AlarmSystemIntents.Spec): String =
        "${spec.action} ${spec.extras.entries.joinToString(", ", "{", "}") { (k, v) -> "$k=$v" }} package=${spec.packageName}"

    private fun assertInvalid(fragment: String, block: () -> Unit) = assertCode(AlarmErrorCodes.INVALID_OPTIONS, fragment, block)

    private fun assertUnsupported(fragment: String, block: () -> Unit) = assertCode(AlarmErrorCodes.UNSUPPORTED, fragment, block)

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
