package org.autojs.autojs.apkbuilder.template

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * feedback-680 P25.2 (T11): heartbeats of the template keep the 90 s stall notice and the 12 minute no-progress limit
 * quiet while a long step runs, and both still apply once the heartbeats stop or never come (templates 1.2.x).
 */
class RemoteBuildHeartbeatWatchdogTest {

    /** The stall notices (time, waited seconds) and the decision that ended the wait, if any. */
    private data class Waited(
        val notices: List<Pair<Long, Long>>,
        val ended: Pair<Long, RemoteBuildWaitPolicy.Decision>? = null,
    )

    private class Session {
        var now = 0L
        val activity = RemoteBuildActivityTracker { now }
        val watchdog = RemoteBuildStallWatchdog()

        /** Polls like the wait loop of [RemoteApkBuildClient], every 250 ms up to [untilMillis]. */
        fun waitUntil(untilMillis: Long, beatEveryMillis: Long? = null, beatTitle: String = "Processing"): Waited {
            val notices = arrayListOf<Pair<Long, Long>>()
            while (now < untilMillis) {
                now += 250L
                if (beatEveryMillis != null && now % beatEveryMillis == 0L) {
                    activity.onProgress(beatTitle)
                }
                watchdog.poll(now, activity.lastActivityElapsedMillis())?.let { notices += now to it }
                val decision = RemoteBuildWaitPolicy.evaluate(
                    nowElapsedMillis = now,
                    startedAtElapsedMillis = 0L,
                    lastActivityElapsedMillis = activity.lastActivityElapsedMillis(),
                    binderAlive = true,
                )
                if (decision != RemoteBuildWaitPolicy.Decision.CONTINUE) {
                    return Waited(notices, now to decision)
                }
            }
            return Waited(notices)
        }
    }

    @Test
    fun heartbeatsEveryFiveSecondsKeepTheWatchdogAndTheNoProgressLimitSilentForTwentyMinutes() {
        val session = Session()
        session.activity.onProgress("Creating unsigned APK")
        val waited = session.waitUntil(untilMillis = 20 * 60_000L, beatEveryMillis = 5_000L)
        assertEquals("no stall notice and no timeout while heartbeats arrive", Waited(emptyList()), waited)
        assertEquals("Processing", session.activity.lastStepTitle)
    }

    @Test
    fun watchdogStillFiresNinetySecondsAfterTheHeartbeatsStop() {
        val session = Session()
        session.activity.onProgress("Processing")
        assertEquals(Waited(emptyList()), session.waitUntil(untilMillis = 300_000L, beatEveryMillis = 5_000L))
        // The last beat came at 300 s; the template is then frozen.
        val notices = session.waitUntil(untilMillis = 300_000L + 95_000L).notices
        assertEquals(390_000L to 90L, notices.first())
        assertEquals(395_000L to 95L, notices.last())
        assertEquals(2, notices.size)
    }

    @Test
    fun templateWithoutHeartbeatsGetsTheNoticeAtNinetySecondsAndTheTimeoutAtTwelveMinutes() {
        val session = Session()
        session.activity.onProgress("Processing")
        val waited = session.waitUntil(untilMillis = 13 * 60_000L)
        assertEquals(90_000L to 90L, waited.notices.first())
        assertEquals(12 * 60_000L to RemoteBuildWaitPolicy.Decision.NO_PROGRESS_TIMEOUT, waited.ended)
    }

    @Test
    fun noticeClearsOnTheFirstHeartbeatAfterAStall() {
        val session = Session()
        session.activity.onProgress("Processing")
        assertEquals(90_000L to 90L, session.waitUntil(untilMillis = 90_000L).notices.single())
        session.now = 92_000L
        session.activity.onProgress("Processing")
        assertEquals(0L, session.watchdog.poll(92_250L, session.activity.lastActivityElapsedMillis()))
        assertNull(session.watchdog.poll(92_500L, session.activity.lastActivityElapsedMillis()))
    }

    @Test
    fun blankTitlesCountAsActivityButKeepTheLastStepTitle() {
        val session = Session()
        session.activity.onProgress("Re-signing APK")
        session.now = 50_000L
        session.activity.onProgress(" ")
        session.activity.onProgress(null)
        assertEquals(50_000L, session.activity.lastActivityElapsedMillis())
        assertEquals("Re-signing APK", session.activity.lastStepTitle)
        session.now = 60_000L
        session.activity.onCompleted()
        assertEquals(60_000L, session.activity.lastActivityElapsedMillis())
    }
}
