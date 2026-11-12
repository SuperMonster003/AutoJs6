package org.autojs.autojs.tool.hang

import org.autojs.autojs.tool.hang.HangReportStore.Freeze
import org.autojs.autojs.tool.hang.HangReportStore.Kind
import org.autojs.autojs.tool.hang.HangReportStore.Notice
import org.autojs.autojs.tool.hang.HangReportStore.RestartRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * feedback-680 P14.2 - P14.4: report rotation, freeze and restart records, the once-only launch notice and the storm
 * protection of automatic restarts.
 * zh-CN: feedback-680 P14.2 - P14.4: 报告轮换, 冻结与重启记录, 只提示一次的启动提示, 以及自动重启的风暴保护.
 */
class HangReportStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun store() = HangReportStore(File(folder.root, HangReportStore.DIRECTORY_NAME))

    @Test
    fun onlyTheNewestFiveReportsAreKept() {
        val store = store()
        val files = (1..7).map { store.writeReport(Kind.UNRESPONSIVE, 1_000L * it, "report $it") }
        val reports = store.listReports()
        assertEquals(HangReportStore.MAX_REPORTS, reports.size)
        assertEquals(listOf(7_000L, 6_000L, 5_000L, 4_000L, 3_000L), reports.map { it.wallTime })
        assertFalse(files[0].exists())
        assertFalse(files[1].exists())
        assertEquals("report 7", reports.first().file.readText())
        assertTrue(store.directory.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun rotationCountsAllKindsAndKeepsOtherFiles() {
        val store = store()
        store.appendFreeze(Freeze(10L, 70_000L, 1))
        store.appendRestart(RestartRecord(1L, 2L))
        store.writeNotice(Notice(HangReportStore.NOTICE_RESTART, 3L, 60_000L))
        store.writeReport(Kind.UNRESPONSIVE, 1_000L, "a")
        store.writeReport(Kind.RESTART, 2_000L, "b")
        store.writeReport(Kind.RESTART_SKIPPED, 3_000L, "c")
        repeat(4) { store.writeReport(Kind.UNRESPONSIVE, 4_000L + it, "d$it") }
        assertEquals(5, store.listReports().size)
        assertEquals(Kind.RESTART_SKIPPED, store.listReports().last().kind)
        assertEquals(1, store.listFreezes().size)
        assertEquals(1, store.listRestarts().size)
        assertNotNull(store.readNotice())
    }

    @Test
    fun reportsWrittenInTheSameMillisecondGetDistinctNames() {
        val store = store()
        val first = store.writeReport(Kind.UNRESPONSIVE, 5_000L, "first")
        val second = store.writeReport(Kind.UNRESPONSIVE, 5_000L, "second")
        assertFalse(first == second)
        assertEquals("first", first.readText())
        assertEquals("second", second.readText())
        assertEquals(2, store.listReports().size)
    }

    @Test
    fun findReportAcceptsOnlyGeneratedNames() {
        val store = store()
        val file = store.writeReport(Kind.RESTART, 1_234L, "r")
        assertEquals(file, store.findReport(file.name)?.file)
        assertEquals(Kind.RESTART, store.findReport(file.name)?.kind)
        listOf("../hang-1234-restart.txt", "hang-1234-unknown.txt", "freezes.txt", "notice.properties", "hang-x-restart.txt", "hang-999-restart.txt")
            .forEach { assertNull(it, store.findReport(it)) }
    }

    @Test
    fun noticeIsTakenOnlyOnce() {
        val store = store()
        assertNull(store.takeNotice())
        store.writeNotice(Notice(HangReportStore.NOTICE_RESTART, 42L, 61_000L, "hang-42-restart.txt"))
        assertEquals(Notice(HangReportStore.NOTICE_RESTART, 42L, 61_000L, "hang-42-restart.txt"), store.takeNotice())
        assertNull(store.takeNotice())
        assertNull(store.readNotice())
    }

    @Test
    fun freezeNoticeNeverReplacesAPendingRestartNotice() {
        val store = store()
        store.writeNotice(Notice(HangReportStore.NOTICE_RESTART, 1L, 60_000L, "hang-1-restart.txt"))
        store.writeNotice(Notice(HangReportStore.NOTICE_FREEZE, 2L, 600_000L))
        assertEquals(HangReportStore.NOTICE_RESTART, store.readNotice()?.kind)
        store.takeNotice()
        store.writeNotice(Notice(HangReportStore.NOTICE_FREEZE, 3L, 120_000L))
        store.writeNotice(Notice(HangReportStore.NOTICE_RESTART, 4L, 30_000L))
        assertEquals(Notice(HangReportStore.NOTICE_RESTART, 4L, 30_000L), store.readNotice())
    }

    @Test
    fun brokenNoticeFilesAreIgnored() {
        val store = store()
        store.directory.mkdirs()
        File(store.directory, "notice.properties").writeText("kind=other" + Char(10) + "time=1" + Char(10) + "duration=2" + Char(10))
        assertNull(store.readNotice())
        File(store.directory, "notice.properties").writeText("kind=freeze" + Char(10) + "time=x" + Char(10))
        assertNull(store.readNotice())
    }

    @Test
    fun freezeRecordsKeepTheNewestTwentyNewestFirst() {
        val store = store()
        (1..25).forEach { store.appendFreeze(Freeze(it * 1_000L, it * 10_000L, it % 3)) }
        File(store.directory, "freezes.txt").appendText("garbage" + Char(10) + "1,2" + Char(10))
        val freezes = store.listFreezes()
        assertEquals(HangReportStore.MAX_FREEZES, freezes.size)
        assertEquals(Freeze(25_000L, 250_000L, 1), freezes.first())
        assertEquals(Freeze(6_000L, 60_000L, 0), freezes.last())
    }

    @Test
    fun restartRecordsKeepTheNewestTen() {
        val store = store()
        (1..12).forEach { store.appendRestart(RestartRecord(it * 100L, it * 1_000L)) }
        val records = store.listRestarts()
        assertEquals(HangReportStore.MAX_RESTART_RECORDS, records.size)
        assertEquals(RestartRecord(300L, 3_000L), records.first())
        assertEquals(RestartRecord(1_200L, 12_000L), records.last())
    }

    @Test
    fun atMostTwoRestartsWithinTenMinutes() {
        val now = 50_000_000L
        val minute = 60_000L
        assertTrue(HangRestartGuard.allowsRestart(emptyList(), now))
        assertTrue(HangRestartGuard.allowsRestart(listOf(RestartRecord(now - 3 * minute, 0L)), now))
        val two = listOf(RestartRecord(now - 9 * minute, 0L), RestartRecord(now - 1 * minute, 0L))
        assertEquals(2, HangRestartGuard.recentRestarts(two, now))
        assertFalse(HangRestartGuard.allowsRestart(two, now))
        // The older one leaves the window after ten minutes.
        // zh-CN: 较早的一次在十分钟后离开窗口.
        assertTrue(HangRestartGuard.allowsRestart(two, now + 1 * minute + 1L))
        assertTrue(HangRestartGuard.allowsRestart(listOf(RestartRecord(now - 11 * minute, 0L), RestartRecord(now - 1 * minute, 0L)), now))
    }

    @Test
    fun restartRecordsFromBeforeARebootDoNotCount() {
        val now = 90_000L
        val beforeReboot = listOf(RestartRecord(5_000_000L, 0L), RestartRecord(5_100_000L, 0L))
        assertEquals(0, HangRestartGuard.recentRestarts(beforeReboot, now))
        assertTrue(HangRestartGuard.allowsRestart(beforeReboot, now))
    }

    @Test
    fun armedRelaunchFiresAfterTheThresholdOfTheEpisode() {
        val slack = HangRestartGuard.ARMED_RELAUNCH_SLACK_MILLIS
        // First report at 10 s of a 60 s threshold: the episode reaches the threshold 50 s later.
        // zh-CN: 60 秒阈值下 10 秒时的首份报告: 该次卡死再过 50 秒到达阈值.
        assertEquals(1_000_000L + 50_000L + slack, HangRestartGuard.armedRelaunchAt(1_000_000L, 10_000L, 60_000L))
        assertEquals(1_000_000L + 20_000L + slack, HangRestartGuard.armedRelaunchAt(1_000_000L, 10_000L, 30_000L))
        // Already past the threshold: only the slack is left.
        // zh-CN: 已过阈值: 只剩余量.
        assertEquals(1_000_000L + slack, HangRestartGuard.armedRelaunchAt(1_000_000L, 70_000L, 60_000L))
        assertNull(HangRestartGuard.armedRelaunchAt(1_000_000L, 10_000L, 0L))
    }

    @Test
    fun restartKeepsAnArmedRelaunchThatFiresSoon() {
        val now = 1_000_000L
        // The usual case: the restart starts within a heartbeat after the threshold, the armed alarm is 1 - 3 s away.
        // zh-CN: 通常情况: 重启在阈值之后一次心跳内开始, 预设的闹钟还有 1 - 3 秒.
        assertTrue(HangRestartGuard.keepsArmedRelaunch(now + 2_000L, now))
        assertTrue(HangRestartGuard.keepsArmedRelaunch(now + HangRestartGuard.ARMED_RELAUNCH_MIN_LEAD_MILLIS, now))
        assertTrue(HangRestartGuard.keepsArmedRelaunch(now + HangRestartGuard.ALARM_MIN_FUTURITY_MILLIS, now))
        // Too close: the broadcast could reach the hung process before it dies. Too far: a new alarm fires sooner.
        // zh-CN: 太近: 广播可能在卡住的进程结束之前到达它. 太远: 新安排的闹钟更早触发.
        assertFalse(HangRestartGuard.keepsArmedRelaunch(now + HangRestartGuard.ARMED_RELAUNCH_MIN_LEAD_MILLIS - 1, now))
        assertFalse(HangRestartGuard.keepsArmedRelaunch(now - 500L, now))
        assertFalse(HangRestartGuard.keepsArmedRelaunch(now + HangRestartGuard.ALARM_MIN_FUTURITY_MILLIS + 1, now))
        assertFalse(HangRestartGuard.keepsArmedRelaunch(0L, now))
        // An armed relaunch scheduled at the first report of a 60 s threshold, checked 1 s after the threshold.
        // zh-CN: 60 秒阈值下首份报告时预设的拉起, 在阈值之后 1 秒检查.
        val armedAt = HangRestartGuard.armedRelaunchAt(now, 10_000L, 60_000L)!!
        assertTrue(HangRestartGuard.keepsArmedRelaunch(armedAt, now + 51_000L))
    }

    @Test
    fun onlyAYoungProcessCountsAPreArmedRelaunch() {
        assertTrue(HangRestartGuard.isFreshProcess(0L))
        assertTrue(HangRestartGuard.isFreshProcess(HangRestartGuard.FRESH_PROCESS_MILLIS))
        assertFalse(HangRestartGuard.isFreshProcess(HangRestartGuard.FRESH_PROCESS_MILLIS + 1))
        assertFalse(HangRestartGuard.isFreshProcess(-1L))
        // A restart the watchdog recorded 5 s ago is the same episode; one recorded 40 s ago (shortest threshold 30 s
        // plus the start) is an earlier episode.
        // zh-CN: 看门狗 5 秒前记录的重启属于同一次卡死; 40 秒前 (最短阈值 30 秒加启动时间) 记录的是更早的一次.
        val now = 1_000_000L
        assertTrue(HangRestartGuard.restartedJustNow(listOf(RestartRecord(now - 5_000L, 0L)), now))
        assertFalse(HangRestartGuard.restartedJustNow(listOf(RestartRecord(now - 40_000L, 0L)), now))
        assertFalse(HangRestartGuard.restartedJustNow(listOf(RestartRecord(now + 5_000L, 0L)), now))
        assertFalse(HangRestartGuard.restartedJustNow(emptyList(), now))
    }
}
