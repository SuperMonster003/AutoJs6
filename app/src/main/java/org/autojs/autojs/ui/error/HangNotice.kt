package org.autojs.autojs.ui.error

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.tool.hang.HangReportStore
import org.autojs.autojs.tool.hang.MainThreadWatchdog
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs6.R

/**
 * Tells the user once about the last automatic restart or a long freeze (feedback-680 P14.4). Called from the main
 * activity's resume; the notice file is removed when the dialog is shown, so it appears only once.
 *
 * zh-CN: 对上一次自动重启或长时间冻结提示用户一次 (feedback-680 P14.4). 由主界面恢复时调用; 显示对话框时删除提示文件,
 * 所以只出现一次.
 */
object HangNotice {

    /** The watchdog notices a thawed process within a heartbeat. zh-CN: 进程解冻后看门狗在一个心跳内察觉. */
    private const val CHECK_DELAY_MILLIS = 1_500L

    @JvmStatic
    fun showIfPending(activity: AppCompatActivity) {
        if (!MainThreadWatchdog.noticeMayBePending) return
        val appContext = activity.applicationContext
        activity.lifecycleScope.launch {
            delay(CHECK_DELAY_MILLIS)
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
            MainThreadWatchdog.noticeMayBePending = false
            val store = MainThreadWatchdog.store(appContext)
            val notice = withContext(Dispatchers.IO) { runCatching { store.takeNotice() }.getOrNull() } ?: return@launch
            if (activity.isFinishing || activity.isDestroyed) {
                withContext(Dispatchers.IO) { runCatching { store.writeNotice(notice) } }
                MainThreadWatchdog.noticeMayBePending = true
                return@launch
            }
            show(activity, notice)
        }
    }

    private fun show(activity: AppCompatActivity, notice: HangReportStore.Notice) {
        val time = HangReportTexts.time(notice.wallTime)
        val duration = HangReportTexts.duration(activity, notice.durationMillis)
        val restart = notice.kind == HangReportStore.NOTICE_RESTART
        MaterialDialog.Builder(activity)
            .title(if (restart) R.string.text_hang_notice_restart_title else R.string.text_hang_notice_freeze_title)
            .content(if (restart) R.string.text_hang_notice_restart_content else R.string.text_hang_notice_freeze_content, time, duration)
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_view_report)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { _, _ -> HangReportActivity.launch(activity, report = notice.report, freezes = !restart) }
            .widgetThemeColor()
            .showAdaptive()
    }
}
