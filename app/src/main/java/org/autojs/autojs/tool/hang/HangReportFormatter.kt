package org.autojs.autojs.tool.hang

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Text of a hang report (feedback-680 P14.2). The report is meant for developers and is written in English; the main
 * thread comes first, the other threads follow by name. Pure function of a [Snapshot] so that JVM tests can check it.
 *
 * zh-CN: 无响应报告的文本 (feedback-680 P14.2). 报告供开发者阅读, 使用英文; 主线程在前, 其他线程按名称排列. 是 [Snapshot]
 * 的纯函数, 便于 JVM 测试核对.
 */
object HangReportFormatter {

    const val MAX_MAIN_FRAMES = 256
    const val MAX_OTHER_FRAMES = 64
    const val MAX_THREADS = 400

    data class ThreadInfo(val name: String, val id: Long, val state: String, val daemon: Boolean, val isMain: Boolean, val frames: List<String>)

    data class ScriptInfo(val id: Int, val name: String)

    data class Snapshot(
        val kind: HangReportStore.Kind,
        val wallTime: Long,
        val appVersion: String,
        val device: String,
        val pid: Int,
        val processUptimeMillis: Long,
        val blockedMillis: Long,
        val reportAfterMillis: Long,
        /** 0 or less when automatic restart is off. zh-CN: 关闭自动重启时为 0 或负数. */
        val restartAfterMillis: Long,
        /** Null when unknown (the console did not answer in time). zh-CN: 未知时为 null (控制台未及时响应). */
        val lastLogWallTime: Long?,
        /** Null when unknown. zh-CN: 未知时为 null. */
        val scripts: List<ScriptInfo>?,
        val threads: List<ThreadInfo>,
        val recentFreezes: List<HangReportStore.Freeze>,
        val recentRestarts: Int,
        val watchdogStats: String,
        val note: String? = null,
        val timeZone: TimeZone = TimeZone.getDefault(),
    )

    fun format(snapshot: Snapshot): String = buildString {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).apply { timeZone = snapshot.timeZone }
        fun time(wall: Long) = dateFormat.format(Date(wall))

        line("AutoJs6 hang report")
        line("kind: ${snapshot.kind.id}")
        line("time: ${time(snapshot.wallTime)}")
        line("app: ${snapshot.appVersion}")
        line("device: ${snapshot.device}")
        line("pid: ${snapshot.pid}, process uptime: ${duration(snapshot.processUptimeMillis)}")
        val restart = if (snapshot.restartAfterMillis > 0) "after ${duration(snapshot.restartAfterMillis)}" else "off"
        line("main thread blocked: ${duration(snapshot.blockedMillis)} (report after ${duration(snapshot.reportAfterMillis)}, automatic restart $restart)")
        line("automatic restarts in the last ${duration(HangRestartGuard.WINDOW_MILLIS)}: ${snapshot.recentRestarts} (at most ${HangRestartGuard.MAX_RESTARTS})")
        val lastLog = snapshot.lastLogWallTime
        line(
            when {
                lastLog == null -> "last console log: unknown"
                lastLog <= 0L -> "last console log: none in this process"
                else -> "last console log: ${time(lastLog)} (${duration(snapshot.wallTime - lastLog)} before)"
            }
        )
        line("watchdog: ${snapshot.watchdogStats}")
        snapshot.note?.let { line("note: $it") }
        line()

        val scripts = snapshot.scripts
        when {
            scripts == null -> line("running scripts: unknown (the engine service did not answer in time)")
            scripts.isEmpty() -> line("running scripts: none")
            else -> {
                line("running scripts (${scripts.size}):")
                scripts.forEach { line("  #${it.id} ${it.name}") }
            }
        }
        line()

        if (snapshot.recentFreezes.isNotEmpty()) {
            line("recent freezes (newest first):")
            snapshot.recentFreezes.forEach { line("  ${time(it.wallTime)} frozen ${duration(it.frozenMillis)}, running scripts ${it.runningScripts}") }
            line()
        }

        val ordered = snapshot.threads.sortedWith(compareByDescending<ThreadInfo> { it.isMain }.thenBy { it.name }.thenBy { it.id })
        line("threads (${ordered.size}):")
        ordered.take(MAX_THREADS).forEach { thread ->
            line()
            val daemon = if (thread.daemon) " daemon" else ""
            line("\"${thread.name}\" tid=${thread.id}$daemon state=${thread.state}")
            val limit = if (thread.isMain) MAX_MAIN_FRAMES else MAX_OTHER_FRAMES
            thread.frames.take(limit).forEach { line("    at $it") }
            if (thread.frames.size > limit) line("    ... ${thread.frames.size - limit} more")
        }
        if (ordered.size > MAX_THREADS) {
            line()
            line("... ${ordered.size - MAX_THREADS} more threads")
        }
    }

    /** `1h 2m 3s`, `12.3 s` below one minute. zh-CN: 一分钟以下为 `12.3 s`, 否则为 `1h 2m 3s`. */
    fun duration(millis: Long): String {
        if (millis < 0) return "-" + duration(-millis)
        if (millis < 60_000L) return String.format(Locale.US, "%.1f s", millis / 1000.0)
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = totalSeconds % 3600 / 60
        val seconds = totalSeconds % 60
        return buildString {
            if (hours > 0) append(hours).append("h ")
            append(minutes).append("m ")
            append(seconds).append('s')
        }
    }

    private fun StringBuilder.line(text: String = "") {
        append(text).append(Char(10))
    }
}
