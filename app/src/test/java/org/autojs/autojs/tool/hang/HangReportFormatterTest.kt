package org.autojs.autojs.tool.hang

import org.autojs.autojs.tool.hang.HangReportFormatter.ScriptInfo
import org.autojs.autojs.tool.hang.HangReportFormatter.Snapshot
import org.autojs.autojs.tool.hang.HangReportFormatter.ThreadInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * feedback-680 P14.2: text of a hang report (main thread first, truncation, unknown parts).
 * zh-CN: feedback-680 P14.2: 无响应报告的文本 (主线程在前, 截断, 未知部分).
 */
class HangReportFormatterTest {

    private fun snapshot(
        threads: List<ThreadInfo>,
        scripts: List<ScriptInfo>? = emptyList(),
        lastLog: Long? = 0L,
        restartAfter: Long = 60_000L,
    ) = Snapshot(
        kind = HangReportStore.Kind.UNRESPONSIVE,
        wallTime = 1_762_900_000_000L,
        appVersion = "6.8.1 (6700) debug",
        device = "Google sdk_gphone64_x86_64, Android 13 (API 33)",
        pid = 4321,
        processUptimeMillis = 3_723_000L,
        blockedMillis = 10_042L,
        reportAfterMillis = 10_000L,
        restartAfterMillis = restartAfter,
        lastLogWallTime = lastLog,
        scripts = scripts,
        threads = threads,
        recentFreezes = listOf(HangReportStore.Freeze(1_762_800_000_000L, 600_000L, 2)),
        recentRestarts = 1,
        watchdogStats = "10 heartbeats",
        timeZone = TimeZone.getTimeZone("UTC"),
    )

    private val main = ThreadInfo("main", 2L, "RUNNABLE", daemon = false, isMain = true, frames = listOf("org.mozilla.javascript.Interpreter.interpretLoop(Interpreter.java:1)"))

    @Test
    fun headerAndMainThreadComeFirst() {
        val others = listOf(
            ThreadInfo("AAA worker", 30L, "WAITING", daemon = true, isMain = false, frames = listOf("java.lang.Object.wait(Native Method)")),
            ThreadInfo("Binder:1", 20L, "RUNNABLE", daemon = false, isMain = false, frames = emptyList()),
        )
        val text = HangReportFormatter.format(snapshot(others + main, scripts = listOf(ScriptInfo(3, "hang.js (/sdcard/hang.js)")), lastLog = 1_762_899_998_000L))
        val lines = text.lines()
        assertEquals("AutoJs6 hang report", lines[0])
        assertTrue(text.contains("time: 2025-11-11 22:26:40.000 +0000"))
        assertTrue(text.contains("main thread blocked: 10.0 s (report after 10.0 s, automatic restart after 1m 0s)"))
        assertTrue(text.contains("pid: 4321, process uptime: 1h 2m 3s"))
        assertTrue(text.contains("last console log: 2025-11-11 22:26:38.000 +0000 (2.0 s before)"))
        assertTrue(text.contains("running scripts (1):" + Char(10) + "  #3 hang.js (/sdcard/hang.js)"))
        assertTrue(text.contains("recent freezes (newest first):" + Char(10) + "  2025-11-10 18:40:00.000 +0000 frozen 10m 0s, running scripts 2"))
        val threadHeaders = lines.filter { it.startsWith("\"") }
        assertEquals(listOf("\"main\" tid=2 state=RUNNABLE", "\"AAA worker\" tid=30 daemon state=WAITING", "\"Binder:1\" tid=20 state=RUNNABLE"), threadHeaders)
        assertTrue(text.contains("\"main\" tid=2 state=RUNNABLE" + Char(10) + "    at org.mozilla.javascript.Interpreter.interpretLoop(Interpreter.java:1)"))
    }

    @Test
    fun unknownAndEmptyPartsAreSpelledOut() {
        val unknown = HangReportFormatter.format(snapshot(listOf(main), scripts = null, lastLog = null, restartAfter = 0L))
        assertTrue(unknown.contains("running scripts: unknown"))
        assertTrue(unknown.contains("last console log: unknown"))
        assertTrue(unknown.contains("automatic restart off"))
        val empty = HangReportFormatter.format(snapshot(listOf(main), scripts = emptyList(), lastLog = 0L))
        assertTrue(empty.contains("running scripts: none"))
        assertTrue(empty.contains("last console log: none in this process"))
    }

    @Test
    fun longStacksAreTruncated() {
        val deep = ThreadInfo("deep", 9L, "RUNNABLE", daemon = false, isMain = false, frames = (1..100).map { "f$it" })
        val text = HangReportFormatter.format(snapshot(listOf(main, deep)))
        assertTrue(text.contains("    at f${HangReportFormatter.MAX_OTHER_FRAMES}" + Char(10) + "    ... ${100 - HangReportFormatter.MAX_OTHER_FRAMES} more"))
        assertTrue(!text.contains("    at f${HangReportFormatter.MAX_OTHER_FRAMES + 1}" + Char(10)))
    }

    @Test
    fun durations() {
        assertEquals("0.0 s", HangReportFormatter.duration(0L))
        assertEquals("12.3 s", HangReportFormatter.duration(12_345L))
        assertEquals("59.9 s", HangReportFormatter.duration(59_900L))
        assertEquals("2m 5s", HangReportFormatter.duration(125_000L))
        assertEquals("1h 2m 3s", HangReportFormatter.duration(3_723_000L))
    }
}
