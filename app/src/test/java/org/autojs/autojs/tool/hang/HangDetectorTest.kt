package org.autojs.autojs.tool.hang

import org.autojs.autojs.tool.hang.HangDetector.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * feedback-680 P14.2 / P14.3: decisions of the main thread watchdog with injected clocks.
 * zh-CN: feedback-680 P14.2 / P14.3: 注入时钟后的主线程看门狗判定.
 */
class HangDetectorTest {

    /**
     * Drives a detector like the watchdog thread does. The main thread answers a probe at once unless [blocked]; a
     * blocked main thread answers the outstanding probe when [unblock] is called.
     */
    private class Sim(var restartAfter: Long = 60_000L) {
        val detector = HangDetector()
        var uptime = 100_000L
        var elapsed = 500_000L
        var blocked = false
        var debugger = false
        var pending = false
        var answeredAt = HangDetector.NONE
        val events = mutableListOf<Pair<Long, Event>>()

        fun tick(uptimeStep: Long = 1_000L, elapsedStep: Long = uptimeStep): HangDetector.Tick {
            uptime += uptimeStep
            elapsed += elapsedStep
            val tick = detector.onTick(uptime, elapsed, if (pending) HangDetector.NONE else answeredAt, debugger, restartAfter)
            tick.events.forEach { events += uptime to it }
            if (tick.postProbe) {
                if (blocked) {
                    pending = true
                } else {
                    pending = false
                    answeredAt = uptime
                }
            }
            return tick
        }

        fun ticks(count: Int) = repeat(count) { tick() }

        fun unblock() {
            blocked = false
            if (pending) {
                pending = false
                answeredAt = uptime
            }
        }

        inline fun <reified T : Event> eventsOf(): List<Pair<Long, T>> = events.mapNotNull { (time, event) -> (event as? T)?.let { time to it } }
    }

    @Test
    fun healthyMainThreadProducesNoEvents() {
        val sim = Sim()
        sim.ticks(600)
        assertTrue(sim.events.isEmpty())
    }

    @Test
    fun blockedMainThreadIsReportedAtTenSecondsAndRestartIsDueAtTheThreshold() {
        val sim = Sim(restartAfter = 60_000L)
        sim.ticks(5)
        sim.blocked = true
        sim.tick()
        val postedAt = sim.uptime
        sim.ticks(9)
        assertTrue(sim.events.isEmpty())
        sim.tick()
        assertEquals(listOf(postedAt + 10_000L to Event.Unresponsive(10_000L)), sim.eventsOf<Event.Unresponsive>())
        sim.ticks(49)
        assertTrue(sim.eventsOf<Event.RestartDue>().isEmpty())
        sim.tick()
        assertEquals(listOf(postedAt + 60_000L to Event.RestartDue(60_000L)), sim.eventsOf<Event.RestartDue>())
        sim.ticks(120)
        assertEquals(1, sim.eventsOf<Event.Unresponsive>().size)
        assertEquals(1, sim.eventsOf<Event.RestartDue>().size)
    }

    @Test
    fun recoveryEndsTheEpisodeAndANewHangIsReportedAgain() {
        val sim = Sim()
        sim.blocked = true
        sim.ticks(13)
        sim.unblock()
        sim.tick()
        assertEquals(listOf(Event.Recovered(12_000L)), sim.eventsOf<Event.Recovered>().map { it.second })
        sim.ticks(5)
        sim.blocked = true
        sim.ticks(12)
        assertEquals(2, sim.eventsOf<Event.Unresponsive>().size)
    }

    @Test
    fun shortPausesAreNotReported() {
        val sim = Sim()
        repeat(20) {
            sim.blocked = true
            sim.ticks(9)
            sim.unblock()
            sim.ticks(2)
        }
        assertTrue(sim.events.isEmpty())
    }

    @Test
    fun automaticRestartOffNeverMakesARestartDue() {
        val sim = Sim(restartAfter = 0L)
        sim.blocked = true
        sim.ticks(400)
        assertEquals(1, sim.eventsOf<Event.Unresponsive>().size)
        assertTrue(sim.eventsOf<Event.RestartDue>().isEmpty())
    }

    @Test
    fun restartIsNeverDueBeforeTheReport() {
        val sim = Sim(restartAfter = 3_000L)
        sim.blocked = true
        sim.tick()
        val postedAt = sim.uptime
        sim.ticks(10)
        assertEquals(listOf(postedAt + 10_000L to Event.RestartDue(10_000L)), sim.eventsOf<Event.RestartDue>())
    }

    @Test
    fun thresholdChangesApplyToTheRunningEpisode() {
        val sim = Sim(restartAfter = 120_000L)
        sim.blocked = true
        sim.ticks(40)
        sim.restartAfter = 30_000L
        sim.tick()
        assertEquals(listOf(Event.RestartDue(40_000L)), sim.eventsOf<Event.RestartDue>().map { it.second })
    }

    @Test
    fun stoppedProcessIsRecordedAsFrozenAndTheFrozenTimeDoesNotCountAsBlocked() {
        val sim = Sim()
        sim.ticks(3)
        sim.blocked = true
        sim.tick()
        // kill -STOP for 600 s right after the probe was posted, then kill -CONT.
        // zh-CN: 探针投递后立即 kill -STOP 600 秒, 然后 kill -CONT.
        sim.tick(uptimeStep = 601_000L)
        assertEquals(listOf(Event.Frozen(600_000L, 0L)), sim.events.map { it.second })
        sim.unblock()
        sim.ticks(30)
        assertEquals(1, sim.events.size)
    }

    @Test
    fun blockedTimeBeforeAndAfterAFreezeAddsUp() {
        val sim = Sim()
        sim.blocked = true
        sim.tick()
        val postedAt = sim.uptime
        sim.ticks(4)
        sim.tick(uptimeStep = 601_000L)
        sim.ticks(4)
        assertTrue(sim.eventsOf<Event.Unresponsive>().isEmpty())
        sim.tick()
        assertEquals(listOf(postedAt + 4_000L + 601_000L + 5_000L to Event.Unresponsive(10_000L)), sim.eventsOf<Event.Unresponsive>())
    }

    @Test
    fun deepSleepIsNeitherAFreezeNorAHang() {
        val sim = Sim()
        sim.ticks(3)
        sim.tick(uptimeStep = 1_000L, elapsedStep = 3_600_000L)
        sim.blocked = true
        sim.tick()
        sim.tick(uptimeStep = 1_000L, elapsedStep = 7_200_000L)
        sim.ticks(5)
        assertTrue(sim.events.isEmpty())
    }

    @Test
    fun freezeInsideADeepSleepReportsBothParts() {
        val sim = Sim()
        sim.ticks(3)
        sim.tick(uptimeStep = 31_000L, elapsedStep = 3_631_000L)
        assertEquals(listOf(Event.Frozen(30_000L, 3_600_000L)), sim.events.map { it.second })
    }

    @Test
    fun gapsWithinTheSlackAreNotFreezes() {
        val sim = Sim()
        sim.ticks(3)
        sim.tick(uptimeStep = 6_000L)
        assertTrue(sim.events.isEmpty())
        sim.tick(uptimeStep = 6_001L)
        assertEquals(listOf(Event.Frozen(5_001L, 0L)), sim.events.map { it.second })
    }

    @Test
    fun nothingIsJudgedWhileADebuggerIsAttached() {
        val sim = Sim()
        sim.blocked = true
        sim.debugger = true
        repeat(200) { assertFalse(sim.tick().postProbe) }
        sim.tick(uptimeStep = 900_000L)
        assertTrue(sim.events.isEmpty())
        sim.debugger = false
        sim.tick()
        val postedAt = sim.uptime
        sim.ticks(10)
        assertEquals(listOf(postedAt + 10_000L to Event.Unresponsive(10_000L)), sim.eventsOf<Event.Unresponsive>())
    }

    @Test
    fun rebaseKeepsTheWatchdogsOwnWorkOutOfTheFreezeDetection() {
        val sim = Sim()
        sim.ticks(3)
        // Writing a report took 20 s of the watchdog thread.
        // zh-CN: 写报告占用了看门狗线程 20 秒.
        sim.uptime += 20_000L
        sim.elapsed += 20_000L
        sim.detector.rebase(sim.uptime, sim.elapsed)
        sim.tick()
        assertTrue(sim.events.isEmpty())
    }
}
