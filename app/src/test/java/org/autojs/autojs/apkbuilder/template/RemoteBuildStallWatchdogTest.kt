package org.autojs.autojs.apkbuilder.template

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** feedback-680 P10.2 (c): the 90 s notice of a remote build step without progress, with injected time. */
class RemoteBuildStallWatchdogTest {

    @Test
    fun noticeStartsAtNinetySecondsButNotOneMillisecondBefore() {
        val threshold = RemoteBuildStallWatchdog.STALL_NOTICE_AFTER_MILLIS
        assertEquals(90_000L, threshold)
        assertNull(RemoteBuildStallWatchdog.stalledSeconds(threshold - 1L, 0L))
        assertEquals(90L, RemoteBuildStallWatchdog.stalledSeconds(threshold, 0L))
        assertEquals(125L, RemoteBuildStallWatchdog.stalledSeconds(125_999L, 0L))
    }

    @Test
    fun waitedTimeCountsFromTheLastProgressNotFromTheBuildStart() {
        assertNull(RemoteBuildStallWatchdog.stalledSeconds(nowElapsedMillis = 600_000L, lastActivityElapsedMillis = 520_000L))
        assertEquals(91L, RemoteBuildStallWatchdog.stalledSeconds(nowElapsedMillis = 611_000L, lastActivityElapsedMillis = 520_000L))
    }

    @Test
    fun clockGoingBackwardsNeverReportsAStall() {
        assertNull(RemoteBuildStallWatchdog.stalledSeconds(nowElapsedMillis = 1_000L, lastActivityElapsedMillis = 200_000L))
    }

    @Test
    fun pollReportsEveryFiveSecondsAndClearsWhenProgressResumes() {
        val watchdog = RemoteBuildStallWatchdog()
        assertNull(watchdog.poll(nowElapsedMillis = 10_000L, lastActivityElapsedMillis = 0L))
        assertEquals(90L, watchdog.poll(nowElapsedMillis = 90_000L, lastActivityElapsedMillis = 0L))
        assertNull(watchdog.poll(nowElapsedMillis = 90_250L, lastActivityElapsedMillis = 0L))
        assertNull(watchdog.poll(nowElapsedMillis = 94_999L, lastActivityElapsedMillis = 0L))
        assertEquals(95L, watchdog.poll(nowElapsedMillis = 95_000L, lastActivityElapsedMillis = 0L))
        assertEquals(0L, watchdog.poll(nowElapsedMillis = 95_250L, lastActivityElapsedMillis = 95_200L))
        assertNull(watchdog.poll(nowElapsedMillis = 96_000L, lastActivityElapsedMillis = 95_200L))
        assertEquals(90L, watchdog.poll(nowElapsedMillis = 185_200L, lastActivityElapsedMillis = 95_200L))
        assertEquals(90L, RemoteBuildStallWatchdog(thresholdMillis = 88_000L).poll(91_000L, 0L))
    }

    @Test
    fun noticeComesBeforeTheTwelveMinuteNoProgressTimeout() {
        val watchdog = RemoteBuildStallWatchdog()
        val timeout = RemoteBuildWaitPolicy.NO_PROGRESS_TIMEOUT_MILLIS
        assertEquals(715L, watchdog.poll(timeout - 1L, 0L))
        assertEquals(
            RemoteBuildWaitPolicy.Decision.CONTINUE,
            RemoteBuildWaitPolicy.evaluate(timeout - 1L, 0L, 0L, true),
        )
        assertEquals(
            RemoteBuildWaitPolicy.Decision.NO_PROGRESS_TIMEOUT,
            RemoteBuildWaitPolicy.evaluate(timeout, 0L, 0L, true),
        )
    }

    @Test
    fun thresholdMustBePositiveAndShorterThanTheTimeout() {
        assertThrows(IllegalArgumentException::class.java) { RemoteBuildStallWatchdog(thresholdMillis = 0L) }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteBuildStallWatchdog(thresholdMillis = RemoteBuildWaitPolicy.NO_PROGRESS_TIMEOUT_MILLIS)
        }
        assertEquals(5L, RemoteBuildStallWatchdog(thresholdMillis = 5_000L).poll(5_000L, 0L))
    }
}
