package org.autojs.autojs.core.image.capture

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/screen-capture/ROADMAP.md P6.1: the summaries of the segment timing (grouping by owner, warm-up shots left out, nearest-rank
 * percentiles, shares and coverage, the `other` remainder, the JSON line read by tools/screen-capture/device_shared_capture_check.py),
 * the cap of a session log, and that every timing point is a no-op while the timing is off.
 *
 * zh-CN: docs/screen-capture/ROADMAP.md P6.1: 分段计时的汇总 (按持有者分组, 去掉暖机次数, 最近秩百分位, 占比与覆盖率, `other` 余数,
 * tools/screen-capture/device_shared_capture_check.py 读取的 JSON 行), 会话日志的上限, 以及计时关闭时每个计时点都不起作用.
 */
class ScreenCaptureTimingTest {

    @After
    fun switchOff() = ScreenCaptureTiming.setEnabled(false)

    private fun ms(value: Double) = (value * 1e6).toLong()

    private fun shot(owner: String, total: Double, lock: Double = 0.0, wait: Double = 0.0, heal: Double = 0.0, copy: Double = 0.0, read: Double = 0.0, sleep: Double = 0.0, attempts: Int = 1) =
        ScreenCaptureTiming.Shot(owner).apply {
            totalNanos = ms(total)
            lockNanos = ms(lock)
            waitNanos = ms(wait)
            healNanos = ms(heal)
            copyNanos = ms(copy)
            // The reader's part is measured on its own since P8 (outside the locks); the cases give it as read minus copy.
            // zh-CN: P8 起读取方的部分单独测量 (在锁之外); 用例按 read 减 copy 给出.
            wrapNanos = (ms(read) - ms(copy)).coerceAtLeast(0L)
            sleepNanos = ms(sleep)
            this.attempts = attempts
        }

    @Test
    fun summariesGroupByOwnerInOrderOfFirstShotAndSkipTheWarmUp() {
        val shots = listOf(
            shot("b", 1000.0),
            shot("a", 1000.0),
            shot("b", 10.0, wait = 4.0, copy = 3.0, read = 5.0),
            shot("a", 20.0, lock = 5.0, wait = 10.0, copy = 2.0, read = 3.0),
            shot("a", 40.0, lock = 15.0, wait = 10.0, heal = 5.0, copy = 4.0, read = 7.0, sleep = 1.0, attempts = 2),
            shot("c", 7.0),
        )
        val summaries = ScreenCaptureTiming.summarize(shots, 1)
        assertEquals(listOf("b", "a"), summaries.map { it.owner })

        val a = summaries[1]
        assertEquals(2, a.count)
        assertEquals(3, a.attempts)
        assertEquals(30.0, a.total.mean, 1e-9)
        assertEquals(10.0, a.segments.getValue("lock").mean, 1e-9)
        assertEquals(10.0, a.segments.getValue("wait").mean, 1e-9)
        assertEquals(2.5, a.segments.getValue("heal").mean, 1e-9)
        assertEquals(3.0, a.segments.getValue("copy").mean, 1e-9)
        // wrap = read - copy: 1 and 3 ms. zh-CN: wrap = read - copy: 1 与 3 ms.
        assertEquals(2.0, a.segments.getValue("wrap").mean, 1e-9)
        assertEquals(0.5, a.segments.getValue("sleep").mean, 1e-9)
        // other = total - sum of the segments: 20 - 18 = 2 and 40 - 38 = 2. zh-CN: other = 总时长 - 各分段之和.
        assertEquals(2.0, a.segments.getValue("other").mean, 1e-9)
        assertEquals(listOf("lock", "wait", "heal", "copy", "wrap", "sleep", "other"), a.segments.keys.toList())
        assertEquals(10.0 / 30.0, a.shares.getValue("lock"), 1e-9)
        assertEquals(2.0 / 30.0, a.shares.getValue("other"), 1e-9)
        assertEquals(28.0 / 30.0, a.coverage, 1e-9)
        assertEquals(1.0, a.shares.values.sum(), 1e-9)

        val b = summaries[0]
        assertEquals(1, b.count)
        assertEquals(10.0, b.total.p50, 1e-9)
        assertEquals(0.9, b.coverage, 1e-9)

        // Merged: the 3 shots left after each owner's warm-up, as one owner. zh-CN: 合并: 各持有者去掉暖机后剩下的 3 次, 作为一个持有者.
        val all = ScreenCaptureTiming.summarize(shots, 1, merged = true).single()
        assertEquals(ScreenCaptureTiming.ALL_OWNERS, all.owner)
        assertEquals(3, all.count)
        assertEquals(4, all.attempts)
        assertEquals(70.0 / 3, all.total.mean, 1e-9)
        assertEquals(20.0, all.total.p50, 1e-9)
        assertEquals(65.0 / 70.0, all.coverage, 1e-9)
        assertTrue(ScreenCaptureTiming.summarize(shots, 5, merged = true).isEmpty())
    }

    @Test
    fun percentilesUseTheNearestRank() {
        val shots = (1..20).map { shot("a", it.toDouble()) }
        val total = ScreenCaptureTiming.summarize(shots, 0).single().total
        // round(0.5 * 19) = 10 -> the 11th value, round(0.95 * 19) = 18 -> the 19th, as percentile() of the check script.
        // zh-CN: round(0.5 * 19) = 10 -> 第 11 个值, round(0.95 * 19) = 18 -> 第 19 个, 与检查脚本的 percentile() 相同.
        assertEquals(11.0, total.p50, 1e-9)
        assertEquals(19.0, total.p95, 1e-9)
        assertEquals(10.5, total.mean, 1e-9)
    }

    @Test
    fun segmentsNeverExceedingTheTotalLeaveNoNegativeRemainder() {
        val summary = ScreenCaptureTiming.summarize(listOf(shot("a", 10.0, wait = 8.0, copy = 4.0, read = 3.0)), 0).single()
        // read below copy counts as no wrap, the remainder never goes below 0. zh-CN: read 小于 copy 时 wrap 为 0, 余数不小于 0.
        assertEquals(0.0, summary.segments.getValue("wrap").mean, 1e-9)
        assertEquals(0.0, summary.segments.getValue("other").mean, 1e-9)
        assertEquals(1.2, summary.coverage, 1e-9)
    }

    @Test
    fun jsonLineCarriesEverySegmentWithEscapedOwner() {
        val summary = ScreenCaptureTiming.summarize(listOf(shot("q\"\\\n", 12.3456, wait = 2.0, copy = 1.0, read = 1.5)), 0).single()
        val json = summary.toJson()
        assertTrue(json, json.startsWith("{\"owner\":\"q\\\"\\\\\\u000a\",\"n\":1,\"attempts\":1,\"coverage\":0.284,"))
        assertTrue(json, json.contains("\"total\":{\"p50\":12.346,\"p95\":12.346,\"mean\":12.346}"))
        assertTrue(json, json.contains("\"wait\":{\"p50\":2.000,\"p95\":2.000,\"mean\":2.000,\"share\":0.162}"))
        assertTrue(json, json.contains("\"wrap\":{\"p50\":0.500,"))
        assertTrue(json, json.endsWith("\"share\":0.716}}}"))
        listOf("lock", "wait", "heal", "copy", "wrap", "sleep", "other").forEach { assertTrue(it, json.contains("\"$it\":{")) }
    }

    @Test
    fun timingPointsDoNothingWhileOff() {
        ScreenCaptureTiming.setEnabled(false)
        assertNull(ScreenCaptureTiming.begin("a"))
        assertEquals(0L, ScreenCaptureTiming.mark())
        val log = ScreenCaptureTiming()
        ScreenCaptureTiming.attempt(log)
        ScreenCaptureTiming.addLock(0L)
        ScreenCaptureTiming.end(null)
        assertTrue(log.shots().isEmpty())
    }

    @Test
    fun aTimedShotGoesToTheLogOfTheSessionItAsked() {
        ScreenCaptureTiming.setEnabled(true)
        val log = ScreenCaptureTiming()
        val shot = ScreenCaptureTiming.begin("runtime@1")
        assertNotNull(shot)
        // A nested capture on the same thread is timed by the outer one. zh-CN: 同一线程上嵌套的截图由外层计时.
        assertNull(ScreenCaptureTiming.begin("runtime@1"))
        val lockSince = ScreenCaptureTiming.mark()
        assertTrue(lockSince != 0L)
        ScreenCaptureTiming.attempt(log)
        ScreenCaptureTiming.addLock(lockSince)
        ScreenCaptureTiming.addWait(ScreenCaptureTiming.mark())
        ScreenCaptureTiming.end(shot)
        assertEquals(0L, ScreenCaptureTiming.mark())
        val kept = log.shots().single()
        assertSame(shot, kept)
        assertEquals(1, kept.attempts)
        assertTrue(kept.totalNanos >= kept.lockNanos + kept.waitNanos)

        // A shot that never asked a session (no lease, a recording frame) is dropped. zh-CN: 从未向会话请求截图的截图 (没有租约, 录制画面) 被丢弃.
        ScreenCaptureTiming.end(ScreenCaptureTiming.begin("runtime@1"))
        assertEquals(1, log.shots().size)
    }

    @Test
    fun theCopyRecordsTheLayoutOfTheFrameForTheSessionLog() {
        val log = ScreenCaptureTiming()
        ScreenCaptureTiming.setEnabled(false)
        ScreenCaptureTiming.addCopy(ScreenCaptureTiming.mark(), 1800, 2880, 4, 7424, ScreenCaptureTiming.COPY_ROWS)
        assertNull(log.frame())
        ScreenCaptureTiming.setEnabled(true)
        val shot = ScreenCaptureTiming.begin("runtime@2")
        ScreenCaptureTiming.attempt(log)
        ScreenCaptureTiming.addCopy(ScreenCaptureTiming.mark(), 1800, 2880, 4, 7424, ScreenCaptureTiming.COPY_ROWS)
        ScreenCaptureTiming.end(shot)
        assertEquals("1800x2880 pixelStride 4 rowStride 7424 padding 224 copy rows", log.frame())
        assertTrue(log.shots().single().copyNanos >= 0L)
        log.clear()
        assertNull(log.frame())
    }

    @Test
    fun aSessionLogKeepsAtMostMaxShots() {
        val log = ScreenCaptureTiming()
        repeat(ScreenCaptureTiming.MAX_SHOTS + 3) { log.add(shot("a", 1.0)) }
        assertEquals(ScreenCaptureTiming.MAX_SHOTS, log.shots().size)
        assertEquals(3, log.dropped())
        assertEquals(1, log.summaries(0, false).size)
        log.clear()
        assertTrue(log.shots().isEmpty())
        assertEquals(0, log.dropped())
    }
}
