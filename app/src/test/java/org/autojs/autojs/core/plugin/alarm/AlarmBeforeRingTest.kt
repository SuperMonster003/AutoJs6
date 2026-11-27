package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmEventKeys
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Host side of `beforeRing` decisions (3-Chime Alarm roadmap P8.4, derived decisions T207 - T209): which event a decision
 * answers, its deadline and timeout, the wire form of `decideBeforeRing`, the per-script ledger and the send rule (first
 * decision only, nothing after the deadline, a timeout past the deadline is no failure, other failures may be retried),
 * plus the feature gate of the `holidays` / `beforeRing` entries (T133).
 */
class AlarmBeforeRingTest {

    private val scheduledAt = 1_800_000_000_000L

    private fun event(vararg extra: Pair<String, Any?>): Map<String, Any?> = linkedMapOf<String, Any?>(
        AlarmEventKeys.TYPE to AlarmContract.EVENT_BEFORE_RING,
        AlarmEventKeys.ALARM_ID to "a1",
        AlarmEventKeys.OCCURRENCE to "o1",
        AlarmEventKeys.SCHEDULED_AT to scheduledAt.toDouble(),
    ).apply { putAll(extra) }

    // ---------------------------------------------------------------- target, deadline, timeout

    @Test
    fun onlyBeforeRingEventsWithAnOccurrenceAndAnAlarmHaveATarget() {
        assertEquals(AlarmBeforeRing.Target("o1", "a1", scheduledAt - 5_000), AlarmBeforeRing.targetOf(event()))
        assertEquals("an explicit deadline wins", scheduledAt - 20_000, AlarmBeforeRing.targetOf(event(AlarmEventKeys.DEADLINE to (scheduledAt - 20_000).toDouble()))!!.deadline)
        assertEquals("integer deadlines are read as well", 42L, AlarmBeforeRing.deadlineOf(mapOf(AlarmEventKeys.DEADLINE to 42)))
        assertNull(AlarmBeforeRing.targetOf(event(AlarmEventKeys.TYPE to "ring")))
        assertNull(AlarmBeforeRing.targetOf(event(AlarmEventKeys.OCCURRENCE to "")))
        assertNull(AlarmBeforeRing.targetOf(event(AlarmEventKeys.OCCURRENCE to null)))
        assertNull(AlarmBeforeRing.targetOf(event(AlarmEventKeys.ALARM_ID to 7)))
        val noTimes = AlarmBeforeRing.targetOf(event(AlarmEventKeys.SCHEDULED_AT to null))!!
        assertNull("no deadline and no scheduledAt: the host sets no cut-off", noTimes.deadline)
        assertNull(AlarmBeforeRing.deadlineOf(mapOf(AlarmEventKeys.SCHEDULED_AT to Double.NaN)))
        assertEquals(scheduledAt - 5_000, AlarmBeforeRing.deadlineOf(mapOf(AlarmEventKeys.DEADLINE to Double.NaN, AlarmEventKeys.SCHEDULED_AT to scheduledAt.toDouble())))
    }

    @Test
    fun theTimeoutIsTheCallTimeoutCutToTheTimeLeft() {
        val deadline = scheduledAt - 5_000
        assertEquals(AlarmContract.CALL_TIMEOUT_MS, AlarmBeforeRing.timeoutAt(null, scheduledAt))
        assertEquals(AlarmContract.CALL_TIMEOUT_MS, AlarmBeforeRing.timeoutAt(deadline, deadline - 60_000))
        assertEquals(4_000L, AlarmBeforeRing.timeoutAt(deadline, deadline - 4_000))
        assertEquals(0L, AlarmBeforeRing.timeoutAt(deadline, deadline))
        assertTrue(AlarmBeforeRing.timeoutAt(deadline, deadline + 1) < 0)
    }

    @Test
    fun decisionsHaveTheProtocolWireForm() {
        val target = AlarmBeforeRing.Target("o1", "a1", null)
        assertEquals(
            mapOf(AlarmOptionKeys.OCCURRENCE to "o1", AlarmOptionKeys.ALARM_ID to "a1", AlarmOptionKeys.DECISION to AlarmContract.DECISION_SKIP, AlarmOptionKeys.REASON to "rain"),
            AlarmBeforeRing.skip(target, "rain"),
        )
        assertFalse(AlarmBeforeRing.skip(target, null).containsKey(AlarmOptionKeys.REASON))
        assertEquals(
            mapOf(AlarmOptionKeys.OCCURRENCE to "o1", AlarmOptionKeys.ALARM_ID to "a1", AlarmOptionKeys.DECISION to AlarmContract.DECISION_RING),
            AlarmBeforeRing.ring(target, emptyMap()),
        )
        assertEquals(mapOf(AlarmOptionKeys.LABEL to "umbrella"), AlarmBeforeRing.ring(target, mapOf(AlarmOptionKeys.LABEL to "umbrella"))[AlarmOptionKeys.OVERRIDES])
    }

    // ---------------------------------------------------------------- ledger and send rule

    @Test
    fun theLedgerKeepsTheFirstClaimOfTheNewestOccurrences() {
        val ledger = AlarmDecisionLedger(capacity = 2)
        assertTrue(ledger.claim("o1"))
        assertFalse(ledger.claim("o1"))
        ledger.release("o1")
        assertTrue("a released occurrence may be claimed again", ledger.claim("o1"))
        assertTrue(ledger.claim("o2"))
        assertTrue(ledger.claim("o3"))
        assertTrue("the oldest claim was dropped beyond the capacity", ledger.claim("o1"))
        assertFalse(ledger.claim("o3"))
    }

    @Test
    fun onlyTheFirstDecisionBeforeTheDeadlineIsSent() {
        var now = scheduledAt - 30_000
        val sender = AlarmDecisionSender(now = { now })
        val target = AlarmBeforeRing.targetOf(event())!!
        val timeouts = ArrayList<Long>()
        assertTrue(sender.send(target) { left -> timeouts += left(); true })
        assertEquals(listOf(AlarmContract.CALL_TIMEOUT_MS), timeouts)
        assertFalse("a second decision of the same script is not sent", sender.send(target) { fail("sent twice"); true })
        val other = target.copy(occurrence = "o2")
        now = target.deadline!! - 3_000
        assertTrue(sender.send(other) { left -> timeouts += left(); true })
        assertEquals("the timeout is cut to the time left", 3_000L, timeouts.last())
        now = target.deadline!!
        assertFalse("nothing is sent at or after the deadline", sender.send(target.copy(occurrence = "o3")) { fail("sent after the deadline"); true })
        assertTrue("the occurrence was not claimed", sender.send(target.copy(occurrence = "o3", deadline = null)) { true })
    }

    @Test
    fun aTimeoutPastTheDeadlineAnswersFalseAndOtherFailuresMayBeRetried() {
        var now = scheduledAt - 30_000
        val sender = AlarmDecisionSender(now = { now })
        val target = AlarmBeforeRing.targetOf(event())!!

        val unavailable = AlarmErrorMapper.failure(AlarmErrorCodes.PLUGIN_UNAVAILABLE, "gone")
        val thrown = try {
            sender.send(target) { throw unavailable }
            null
        } catch (e: AlarmPluginException) {
            e
        }
        assertSame(unavailable, thrown)
        assertTrue("a failed send releases the claim", sender.send(target) { true })

        val late = target.copy(occurrence = "o2")
        assertFalse(sender.send(late) { now = target.deadline!! + 1; throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "decideBeforeRing did not answer") })
        now = scheduledAt - 30_000
        assertFalse("a timeout past the deadline keeps the claim", sender.send(late) { fail("sent again"); true })

        val early = target.copy(occurrence = "o3")
        try {
            sender.send(early) { throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "decideBeforeRing did not answer") }
            fail("a timeout before the deadline is an AlarmError")
        } catch (e: AlarmPluginException) {
            assertEquals(AlarmErrorCodes.TIMEOUT, e.code)
        }
        assertTrue(sender.send(early) { true })

        val imported = target.copy(occurrence = "o4")
        assertFalse("the time spent before the call counts", sender.send(imported) { left -> now = target.deadline!!; left() > 0 })
    }

    // ---------------------------------------------------------------- feature gate

    @Test
    fun aPluginWithoutTheFeaturesIsAskedToUpdateTo120() {
        val old = AlarmPeer.of(1, listOf(AlarmFeatures.ALARMS, AlarmFeatures.TIMERS, AlarmFeatures.STOPWATCH))
        for (feature in listOf(AlarmFeatures.HOLIDAYS, AlarmFeatures.BEFORE_RING)) {
            try {
                old.requireFeature(feature)
                fail("$feature should be refused")
            } catch (e: AlarmPluginException) {
                assertEquals(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, e.code)
                assertTrue(e.error.message, e.error.message.contains("\"$feature\"") && e.error.message.contains("1.2.0"))
            }
        }
        try {
            old.requireEvents(listOf(AlarmContract.EVENT_BEFORE_RING))
            fail("beforeRing should be refused")
        } catch (e: AlarmPluginException) {
            assertEquals(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, e.code)
        }
        val current = AlarmPeer.of(1, old.features + AlarmFeatures.HOLIDAYS + AlarmFeatures.BEFORE_RING)
        current.requireFeature(AlarmFeatures.HOLIDAYS)
        current.requireFeature(AlarmFeatures.BEFORE_RING)
        current.requireEvents(listOf(AlarmContract.EVENT_BEFORE_RING))
    }
}
