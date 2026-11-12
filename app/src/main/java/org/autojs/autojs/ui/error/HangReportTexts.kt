package org.autojs.autojs.ui.error

import android.content.Context
import org.autojs.autojs.tool.hang.HangReportStore
import org.autojs.autojs6.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Localized texts shared by the hang report page and the launch notice (feedback-680 P14.4).
 * zh-CN: 无响应报告页与启动提示共用的本地化文本 (feedback-680 P14.4).
 */
object HangReportTexts {

    fun time(wallTime: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(wallTime))

    /** Rounded to whole seconds; hours drop the seconds. zh-CN: 取整到秒; 一小时以上不显示秒. */
    fun duration(context: Context, millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) + 500L) / 1000L
        return when {
            totalSeconds < 60 -> context.getString(R.string.text_hang_duration_seconds, totalSeconds.toInt())
            totalSeconds < 3600 -> context.getString(R.string.text_hang_duration_minutes, (totalSeconds / 60).toInt(), (totalSeconds % 60).toInt())
            else -> context.getString(R.string.text_hang_duration_hours, (totalSeconds / 3600).toInt(), (totalSeconds % 3600 / 60).toInt())
        }
    }

    fun kind(context: Context, kind: HangReportStore.Kind): String = context.getString(
        when (kind) {
            HangReportStore.Kind.UNRESPONSIVE -> R.string.text_hang_report_kind_unresponsive
            HangReportStore.Kind.RESTART -> R.string.text_hang_report_kind_restart
            HangReportStore.Kind.RESTART_SKIPPED -> R.string.text_hang_report_kind_restart_skipped
        }
    )

    fun freeze(context: Context, freeze: HangReportStore.Freeze): String =
        context.getString(R.string.text_hang_freeze_record, time(freeze.wallTime), duration(context, freeze.frozenMillis), freeze.runningScripts)
}
