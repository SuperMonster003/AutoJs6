package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmEvent
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Host logic of timers (3-Chime Alarm roadmap P7.3): the feature gate naming the plugin release to update to (derived
 * decision T133), the events a timer binding may take (T131) and the bindings going once a timer closes (T132).
 */
class AlarmTimerHostTest {

    @Test
    fun aMissingFeatureNamesTheReleaseToUpdateTo() {
        val released = AlarmPeer(1, setOf(AlarmFeatures.ALARMS))
        released.requireFeature(AlarmFeatures.ALARMS)
        assertFailure(
            AlarmErrorCodes.PLUGIN_INCOMPATIBLE,
            "the installed alarm plugin does not offer \"timers\" yet (it offers: alarms); update 3-Chime Alarm to 1.1.0 or later",
        ) { released.requireFeature(AlarmFeatures.TIMERS) }
        assertFailure(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, "update 3-Chime Alarm to 1.1.0 or later") { released.requireFeature(AlarmFeatures.STOPWATCH) }
        assertFailure(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, "update 3-Chime Alarm to 1.2.0 or later") { released.requireFeature(AlarmFeatures.HOLIDAYS) }
        assertFailure(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, "update 3-Chime Alarm to 1.2.0 or later") { released.requireFeature(AlarmFeatures.BEFORE_RING) }
        assertFailure(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, "update 3-Chime Alarm to 1.3.0 or later") { released.requireFeature(AlarmFeatures.CHALLENGES) }

        val timers = AlarmPeer(1, setOf(AlarmFeatures.TIMERS, AlarmFeatures.ALARMS, AlarmFeatures.STOPWATCH))
        timers.requireFeature(AlarmFeatures.TIMERS)
        timers.requireFeature(AlarmFeatures.STOPWATCH)
        assertEquals(
            "the offers are sorted",
            "the installed alarm plugin does not offer \"holidays\" yet (it offers: alarms, stopwatch, timers); update 3-Chime Alarm to 1.2.0 or later",
            timers.missingFeatureMessage(AlarmFeatures.HOLIDAYS),
        )
        assertEquals(
            "a feature without a known release names none",
            "the installed alarm plugin does not offer \"somethingNew\" yet (it offers: nothing)",
            AlarmPeer(1, emptySet()).missingFeatureMessage("somethingNew"),
        )
        assertEquals("every feature but alarms has a release", AlarmFeatures.ALL - AlarmFeatures.ALARMS, AlarmPeer.FEATURE_SINCE.keys.toList())
    }

    @Test
    fun timerBindingsOnlyTakeTheEventsTimersSend() {
        assertTrue(AlarmBinding.isTimer("t_1"))
        assertFalse(AlarmBinding.isTimer("a1"))
        assertEquals(listOf(AlarmContract.EVENT_RING, AlarmContract.EVENT_SNOOZE, AlarmContract.EVENT_DISMISS, AlarmContract.EVENT_SILENCE), AlarmBinding.TIMER_EVENTS.toList())
        assertEquals(setOf(AlarmContract.EVENT_RING), AlarmBinding.of("t_1", "/x.js", null, null).events)
        assertEquals(
            AlarmBinding.TIMER_EVENTS,
            AlarmBinding.of("t_1", "/x.js", listOf("silence", "dismiss", "snooze", "ring"), null).events,
        )
        val others = AlarmContract.EVENTS - AlarmBinding.TIMER_EVENTS
        assertTrue(others.isNotEmpty())
        for (event in others) {
            assertFailure(AlarmErrorCodes.INVALID_OPTIONS, "a timer sends no \"$event\" event (timers send ring, snooze, dismiss, silence)") {
                AlarmBinding.of("t_1", "/x.js", listOf("ring", event), if (event == AlarmContract.EVENT_BEFORE_RING) 60 else null)
            }
            AlarmBinding.of("a1", "/x.js", listOf(event), null)
        }
        assertFailure(AlarmErrorCodes.INVALID_OPTIONS, "unknown event \"tick\"") { AlarmBinding.of("t_1", "/x.js", listOf("tick"), null) }
        assertEquals("a stored timer row with an event timers do not send is dropped", null, AlarmBinding.fromValues(AlarmBinding.of("a1", "/x.js", listOf("change"), null).toValues() + ("alarmId" to "t_1")))
    }

    @Test
    fun aTimerClosingRemovesItsBindingsAfterTheScriptsStart() {
        val dispatcher = AlarmTriggerDispatcher()
        val bindings = listOf(
            AlarmBinding.of("t_1", "/x.js", listOf("ring", "dismiss"), null),
            AlarmBinding.of("t_1", "/y.js", listOf("silence"), null),
            AlarmBinding.of("a1", "/z.js", listOf("dismiss"), null),
        )
        val launched = ArrayList<String>()
        val removed = ArrayList<String>()
        fun dispatch(event: AlarmEvent, unlocked: Boolean = true) = dispatcher.dispatch(
            event = event,
            bindings = bindings,
            unlocked = unlocked,
            exists = { true },
            launch = { launched += it.script },
            removeBindings = { id ->
                removed += id
                bindings.count { it.alarmId == id }
            },
        )

        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1), dispatch(timerEvent(AlarmContract.EVENT_RING)))
        assertEquals("ring and snooze keep the bindings", AlarmTriggerDispatcher.Outcome(), dispatch(timerEvent(AlarmContract.EVENT_SNOOZE)))
        assertTrue(removed.isEmpty())
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1, removed = 2), dispatch(timerEvent(AlarmContract.EVENT_DISMISS)))
        assertEquals(listOf("/x.js", "/x.js"), launched)
        assertEquals(listOf("t_1"), removed)
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1, removed = 2), dispatch(timerEvent(AlarmContract.EVENT_SILENCE, occurrence = "t_1@2000")))
        assertEquals(listOf("/x.js", "/x.js", "/y.js"), launched)

        // An alarm's dismiss keeps its bindings; only change / remove ends an alarm.
        val alarmDismiss = event(AlarmContract.EVENT_DISMISS, AlarmContract.KIND_ALARM, "a1", "a1@1000")
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1), dispatch(alarmDismiss))
        assertFalse(dispatcher.closes(alarmDismiss))
        // Before the first unlock nothing starts and the bindings stay; unknownIds cleans them up later.
        removed.clear()
        assertEquals(AlarmContract.SCRIPT_SKIPPED_LOCKED, dispatch(timerEvent(AlarmContract.EVENT_DISMISS, occurrence = "t_1@3000"), unlocked = false).scriptSkipped)
        assertTrue(removed.isEmpty())

        assertTrue("the kind alone marks a timer", dispatcher.closes(event(AlarmContract.EVENT_SILENCE, AlarmContract.KIND_TIMER, "x9", "x9@1")))
        assertTrue("so does the id prefix", dispatcher.closes(event(AlarmContract.EVENT_DISMISS, AlarmContract.KIND_ALARM, "t_9", "t_9@1")))
        assertTrue(dispatcher.closes(event(AlarmContract.EVENT_CHANGE, AlarmContract.KIND_TIMER, "t_9", "t_9@1", AlarmContract.CHANGE_REMOVE)))
        assertFalse(dispatcher.closes(event(AlarmContract.EVENT_CHANGE, AlarmContract.KIND_ALARM, "a1", "a1@1", "update")))
    }

    private fun timerEvent(type: String, occurrence: String = "t_1@1000") = event(type, AlarmContract.KIND_TIMER, "t_1", occurrence)

    private fun event(type: String, kind: String, id: String, occurrence: String, action: String? = null) = AlarmEvent(
        type = type,
        kind = kind,
        alarmId = id,
        occurrence = occurrence,
        firedAt = 1_000L,
        action = action,
    )

    private fun assertFailure(code: String, fragment: String, block: () -> Unit) {
        try {
            block()
            fail("$code expected")
        } catch (e: AlarmPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$fragment'", e.error.message.contains(fragment))
        }
    }
}
