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
 * Tells the user once about the last automatic restart (feedback-680 P14.4). A freeze is not told, only listed on
 * the "Hang reports" page (Roadmap Q90). Called from the main activity's resume; the notice file is removed when the
 * dialog is shown, so it appears only once.
 *
 * zh-CN: 对上一次自动重启提示用户一次 (feedback-680 P14.4). 冻结不提示, 只列在 "无响应报告" 页 (Roadmap Q90).
 * 由主界面恢复时调用; 显示对话框时删除提示文件, 所以只出现一次.
 */
object HangNotice {

    /**
     * Gives a relaunch broadcast delivered to the same new process time to write its notice first.
     * zh-CN: 让送达同一个新进程的拉起广播先写入提示.
     */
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
        MaterialDialog.Builder(activity)
            .title(R.string.text_hang_notice_restart_title)
            .content(R.string.text_hang_notice_restart_content, time, duration)
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_view_report)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { _, _ -> HangReportActivity.launch(activity, report = notice.report) }
            .widgetThemeColor()
            .showAdaptive()
    }
}
