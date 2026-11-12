package org.autojs.autojs.tool.hang

import java.io.File
import java.util.Properties

/**
 * Files of the main thread watchdog in the app-private directory `hang-reports/` (feedback-680 P14.2 - P14.4):
 *
 * - `hang-<wall millis>-<kind>.txt`: thread dump reports, the newest [maxReports] are kept
 * - `freezes.txt`: one line per freeze ("wall millis, frozen millis, running scripts"), the newest [MAX_FREEZES] are kept
 * - `restarts.txt`: one line per automatic restart ("elapsedRealtime, wall millis"), read by [HangRestartGuard]
 * - `notice.properties`: what the next launch tells the user once (see [Notice])
 *
 * Plain text files on purpose: JSON files under `filesDir` must be registered in the settings layer's `JsonFileStores`.
 * Only the watchdog thread writes; readers on other threads tolerate a partial line.
 *
 * zh-CN:
 *
 * 主线程看门狗在应用私有目录 `hang-reports/` 下的文件 (feedback-680 P14.2 - P14.4):
 *
 * - `hang-<墙钟毫秒>-<类型>.txt`: 线程栈报告, 只保留最新 [maxReports] 份
 * - `freezes.txt`: 每次冻结一行 ("墙钟毫秒, 冻结毫秒, 运行中的脚本数"), 只保留最新 [MAX_FREEZES] 行
 * - `restarts.txt`: 每次自动重启一行 ("elapsedRealtime, 墙钟毫秒"), 由 [HangRestartGuard] 读取
 * - `notice.properties`: 下次启动时提示用户一次的内容 (见 [Notice])
 *
 * 有意使用纯文本: `filesDir` 下的 JSON 文件必须登记到设置层的 `JsonFileStores`. 只有看门狗线程写入, 其他线程读取时容忍不完整的行.
 */
class HangReportStore(val directory: File, private val maxReports: Int = MAX_REPORTS) {

    enum class Kind(val id: String) {
        /** The main thread did not answer for the report threshold. zh-CN: 主线程超过报告阈值未响应. */
        UNRESPONSIVE("unresponsive"),

        /** Written right before an automatic restart. zh-CN: 自动重启前写入. */
        RESTART("restart"),

        /** The restart threshold was reached but restart was skipped (storm protection). zh-CN: 达到重启阈值但跳过了重启 (风暴保护). */
        RESTART_SKIPPED("restart-skipped");

        companion object {
            fun of(id: String): Kind? = entries.firstOrNull { it.id == id }
        }
    }

    data class Report(val file: File, val wallTime: Long, val kind: Kind)

    data class Freeze(val wallTime: Long, val frozenMillis: Long, val runningScripts: Int)

    data class RestartRecord(val elapsedRealtime: Long, val wallTime: Long)

    /**
     * Shown once by the next launch. [kind] is [NOTICE_RESTART] or [NOTICE_FREEZE]; [durationMillis] is the blocked time
     * before the restart or the frozen time; [report] names the report file of a restart.
     *
     * zh-CN: 由下次启动提示一次. [kind] 为 [NOTICE_RESTART] 或 [NOTICE_FREEZE]; [durationMillis] 是重启前的阻塞时长或冻结时长;
     * [report] 是重启时报告文件的名称.
     */
    data class Notice(val kind: String, val wallTime: Long, val durationMillis: Long, val report: String? = null)

    private val freezesFile get() = File(directory, FREEZES_FILE)
    private val restartsFile get() = File(directory, RESTARTS_FILE)
    private val noticeFile get() = File(directory, NOTICE_FILE)

    fun writeReport(kind: Kind, wallTime: Long, text: String): File {
        directory.mkdirs()
        var time = wallTime
        var file = File(directory, fileName(time, kind))
        while (file.exists()) file = File(directory, fileName(++time, kind))
        val temp = File(directory, file.name + ".tmp")
        temp.writeText(text)
        if (!temp.renameTo(file)) {
            file.writeText(text)
            temp.delete()
        }
        listReports().drop(maxReports).forEach { it.file.delete() }
        return file
    }

    /** Newest first. zh-CN: 最新的在前. */
    fun listReports(): List<Report> = directory.listFiles().orEmpty()
        .mapNotNull { file -> parseName(file.name)?.let { (time, kind) -> Report(file, time, kind) } }
        .sortedWith(compareByDescending<Report> { it.wallTime }.thenByDescending { it.file.name })

    /** Only names produced by [writeReport] are accepted. zh-CN: 只接受 [writeReport] 生成的文件名. */
    fun findReport(name: String): Report? = parseName(name)?.let { (time, kind) ->
        File(directory, name).takeIf { it.isFile }?.let { Report(it, time, kind) }
    }

    fun appendFreeze(freeze: Freeze) {
        val lines = readLines(freezesFile) + "${freeze.wallTime},${freeze.frozenMillis},${freeze.runningScripts}"
        writeLines(freezesFile, lines.takeLast(MAX_FREEZES))
    }

    /** Newest first. zh-CN: 最新的在前. */
    fun listFreezes(): List<Freeze> = readLines(freezesFile).mapNotNull { line ->
        val parts = line.split(',')
        if (parts.size != 3) return@mapNotNull null
        val wall = parts[0].toLongOrNull() ?: return@mapNotNull null
        val frozen = parts[1].toLongOrNull() ?: return@mapNotNull null
        val scripts = parts[2].toIntOrNull() ?: return@mapNotNull null
        Freeze(wall, frozen, scripts)
    }.reversed()

    fun appendRestart(record: RestartRecord) {
        val lines = readLines(restartsFile) + "${record.elapsedRealtime},${record.wallTime}"
        writeLines(restartsFile, lines.takeLast(MAX_RESTART_RECORDS))
    }

    fun listRestarts(): List<RestartRecord> = readLines(restartsFile).mapNotNull { line ->
        val parts = line.split(',')
        if (parts.size != 2) return@mapNotNull null
        val elapsed = parts[0].toLongOrNull() ?: return@mapNotNull null
        val wall = parts[1].toLongOrNull() ?: return@mapNotNull null
        RestartRecord(elapsed, wall)
    }

    /**
     * A restart notice is never replaced by a freeze notice: the restart is the event the user has to learn about.
     * zh-CN: 冻结提示不会覆盖重启提示: 重启才是必须让用户知道的事件.
     */
    fun writeNotice(notice: Notice) {
        if (notice.kind == NOTICE_FREEZE && readNotice()?.kind == NOTICE_RESTART) return
        directory.mkdirs()
        val properties = Properties().apply {
            setProperty(KEY_KIND, notice.kind)
            setProperty(KEY_TIME, notice.wallTime.toString())
            setProperty(KEY_DURATION, notice.durationMillis.toString())
            notice.report?.let { setProperty(KEY_REPORT, it) }
        }
        val temp = File(directory, "$NOTICE_FILE.tmp")
        temp.outputStream().use { properties.store(it, null) }
        if (!temp.renameTo(noticeFile)) {
            noticeFile.outputStream().use { properties.store(it, null) }
            temp.delete()
        }
    }

    fun readNotice(): Notice? {
        val file = noticeFile
        if (!file.isFile) return null
        val properties = runCatching { Properties().apply { file.inputStream().use { load(it) } } }.getOrNull() ?: return null
        val kind = properties.getProperty(KEY_KIND)?.takeIf { it == NOTICE_RESTART || it == NOTICE_FREEZE } ?: return null
        val time = properties.getProperty(KEY_TIME)?.toLongOrNull() ?: return null
        val duration = properties.getProperty(KEY_DURATION)?.toLongOrNull() ?: return null
        return Notice(kind, time, duration, properties.getProperty(KEY_REPORT))
    }

    /** Reads and removes the notice, so that it is shown only once. zh-CN: 读取并删除提示, 使其只显示一次. */
    fun takeNotice(): Notice? = readNotice().also { noticeFile.delete() }

    private fun readLines(file: File): List<String> =
        if (file.isFile) runCatching { file.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList()) else emptyList()

    private fun writeLines(file: File, lines: List<String>) {
        directory.mkdirs()
        val temp = File(directory, file.name + ".tmp")
        temp.writeText(lines.joinToString(separator = LINE_BREAK, postfix = LINE_BREAK))
        if (!temp.renameTo(file)) {
            file.writeText(lines.joinToString(separator = LINE_BREAK, postfix = LINE_BREAK))
            temp.delete()
        }
    }

    companion object {

        const val DIRECTORY_NAME = "hang-reports"
        const val MAX_REPORTS = 5
        const val MAX_FREEZES = 20
        const val MAX_RESTART_RECORDS = 10

        const val NOTICE_RESTART = "restart"
        const val NOTICE_FREEZE = "freeze"

        private const val FREEZES_FILE = "freezes.txt"
        private const val RESTARTS_FILE = "restarts.txt"
        private const val NOTICE_FILE = "notice.properties"

        private const val KEY_KIND = "kind"
        private const val KEY_TIME = "time"
        private const val KEY_DURATION = "duration"
        private const val KEY_REPORT = "report"

        private val LINE_BREAK = Char(10).toString()
        private val NAME_PATTERN = Regex("hang-(\\d{1,19})-([a-z-]+)\\.txt")

        fun fileName(wallTime: Long, kind: Kind) = "hang-$wallTime-${kind.id}.txt"

        private fun parseName(name: String): Pair<Long, Kind>? {
            val match = NAME_PATTERN.matchEntire(name) ?: return null
            val time = match.groupValues[1].toLongOrNull() ?: return null
            val kind = Kind.of(match.groupValues[2]) ?: return null
            return time to kind
        }
    }
}

/**
 * Storm protection of the automatic restart (feedback-680 P14.3): at most [MAX_RESTARTS] restarts within
 * [WINDOW_MILLIS]; after that the watchdog only writes reports. Records come from `elapsedRealtime`, so a record later
 * than now belongs to the time before a reboot and does not count.
 *
 * zh-CN: 自动重启的风暴保护 (feedback-680 P14.3): [WINDOW_MILLIS] 内最多重启 [MAX_RESTARTS] 次, 之后看门狗只写报告.
 * 记录取自 `elapsedRealtime`, 晚于现在的记录属于重启设备之前, 不计入.
 */
object HangRestartGuard {

    const val WINDOW_MILLIS = 10 * 60_000L
    const val MAX_RESTARTS = 2

    fun recentRestarts(records: List<HangReportStore.RestartRecord>, nowElapsed: Long): Int =
        records.count { it.elapsedRealtime in (nowElapsed - WINDOW_MILLIS)..nowElapsed }

    fun allowsRestart(records: List<HangReportStore.RestartRecord>, nowElapsed: Long): Boolean =
        recentRestarts(records, nowElapsed) < MAX_RESTARTS

    /**
     * Extra time after the threshold before the relaunch armed at the first report fires. The restart of the watchdog
     * itself starts within a heartbeat after the threshold and writes its report first, so the process is normally
     * killed before the alarm, which then starts the new process ([keepsArmedRelaunch]). An armed relaunch that
     * arrives anyway is harmless: a live process ignores it, and a restart recorded within [FRESH_PROCESS_MILLIS] is
     * not recorded twice.
     * zh-CN: 首份报告时预设的拉起在阈值之后再等的时间. 看门狗自己的重启在阈值之后一次心跳内开始, 先写报告, 所以进程通常在闹钟之前被结束,
     * 随后由闹钟启动新进程 ([keepsArmedRelaunch]). 即使预设的拉起仍然到达也无害: 存活的进程忽略它, [FRESH_PROCESS_MILLIS] 内已记录的重启
     * 不会重复记录.
     */
    const val ARMED_RELAUNCH_SLACK_MILLIS = 3_000L

    /**
     * AlarmManager moves an alarm of an app that is due sooner to this long after it was set (`min_futurity` of AOSP),
     * so a relaunch scheduled when the process is killed fires 5 s later at the earliest.
     * zh-CN: AlarmManager 会把应用设置的更早到期的闹钟推迟到设置后这么久 (AOSP 的 `min_futurity`), 所以结束进程时才安排的拉起最早在
     * 5 秒后触发.
     */
    const val ALARM_MIN_FUTURITY_MILLIS = 5_000L

    /**
     * The armed relaunch is kept only when it fires at least this long after the kill; a broadcast that reaches the
     * hung process before it dies is lost with it.
     * zh-CN: 预设的拉起至少在结束进程这么久之后触发时才保留; 在卡住的进程结束之前到达它的广播会随它一起丢失.
     */
    const val ARMED_RELAUNCH_MIN_LEAD_MILLIS = 300L

    /**
     * Whether the restart of the watchdog keeps the relaunch armed at [armedAt] (0 for none) instead of scheduling a
     * new one: a new alarm would not fire before [ALARM_MIN_FUTURITY_MILLIS], so an armed one due within that time and
     * not sooner than [ARMED_RELAUNCH_MIN_LEAD_MILLIS] starts the new process earlier.
     * zh-CN: 看门狗重启时是否保留在 [armedAt] 触发的预设拉起 (0 表示没有) 而不重新安排: 新闹钟不会早于 [ALARM_MIN_FUTURITY_MILLIS]
     * 触发, 所以在这段时间内且不早于 [ARMED_RELAUNCH_MIN_LEAD_MILLIS] 到期的预设拉起能更早启动新进程.
     */
    fun keepsArmedRelaunch(armedAt: Long, nowElapsed: Long): Boolean =
        armedAt > 0 && armedAt - nowElapsed in ARMED_RELAUNCH_MIN_LEAD_MILLIS..ALARM_MIN_FUTURITY_MILLIS

    /**
     * A pre-armed relaunch counts as a restart only in a process this young (the process its broadcast started, not a
     * process somebody else started meanwhile) and only without a restart recorded this recently (the watchdog of the
     * hung process restarted it itself). Episodes are at least the shortest threshold (30 s) apart.
     * zh-CN: 只有在这么年轻的进程中 (即该广播启动的进程, 而不是期间由别处启动的进程), 并且最近这段时间内没有重启记录时 (卡住的进程的看门狗
     * 已自行重启), 预设的拉起才计为一次重启. 两次卡死至少相隔最短的阈值 (30 秒).
     */
    const val FRESH_PROCESS_MILLIS = 20_000L

    fun restartedJustNow(records: List<HangReportStore.RestartRecord>, nowElapsed: Long): Boolean =
        records.any { nowElapsed - it.elapsedRealtime in 0..FRESH_PROCESS_MILLIS }

    /**
     * Elapsed time at which the relaunch armed when the main thread has not responded for [blockedMillis] fires
     * (feedback-680 Q92): the system may end the process first (for example an ANR of a background job), and then
     * nothing of the process is left to restart it. Null when the automatic restart is off.
     * zh-CN: 主线程已 [blockedMillis] 无响应时预设的拉起在哪个 elapsed 时刻触发 (feedback-680 Q92): 系统可能先结束进程
     * (例如后台任务的 ANR), 此时进程里已没有任何东西能重启它. 自动重启关闭时为 null.
     */
    fun armedRelaunchAt(nowElapsed: Long, blockedMillis: Long, restartAfterMillis: Long): Long? =
        if (restartAfterMillis <= 0) null else nowElapsed + (restartAfterMillis - blockedMillis).coerceAtLeast(0L) + ARMED_RELAUNCH_SLACK_MILLIS

    fun isFreshProcess(uptimeMillis: Long): Boolean = uptimeMillis in 0..FRESH_PROCESS_MILLIS
}
