package org.autojs.autojs.tool.hang

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Target of the alarm that [MainThreadWatchdog] schedules before it kills a process whose main thread stopped
 * responding (feedback-680 P14.3). Delivering the broadcast starts the main process again; `App.onCreate` then does
 * what every process start does, including the "run on startup" tasks. The alarm armed at the first report (Q92)
 * fires only when the system ended the hung process before the watchdog restarted it; the new process then records
 * the restart in its place.
 *
 * zh-CN: [MainThreadWatchdog] 在结束主线程无响应的进程之前安排的闹钟的目标 (feedback-680 P14.3). 投递该广播会重新启动主进程;
 * 之后 `App.onCreate` 执行每次进程启动都会做的事, 包括 "启动时运行" 的任务. 首份报告时预设的闹钟 (Q92) 只在系统先于看门狗结束了
 * 卡住的进程时触发, 此时由新进程代为记录这次重启.
 */
class HangRelaunchReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MainThreadWatchdog.ACTION_RELAUNCH) return
        if (MainThreadWatchdog.isArmedRelaunch(intent)) {
            runCatching { MainThreadWatchdog.onArmedRelaunch(context, intent) }.onFailure { Log.w(TAG, "Failed to record the armed relaunch", it) }
        } else {
            Log.i(TAG, "Process started again after the main thread stopped responding")
        }
    }

    private companion object {
        const val TAG = "HangRelaunchReceiver"
    }
}
