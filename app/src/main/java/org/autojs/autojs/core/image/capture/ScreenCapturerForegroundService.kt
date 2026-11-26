package org.autojs.autojs.core.image.capture

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import org.autojs.autojs.tool.ForegroundServiceCreator
import org.autojs.autojs.util.ForegroundServiceUtils.FOREGROUND_SERVICE_TYPE_UNKNOWN
import org.autojs.autojs6.R
import kotlin.concurrent.thread

/**
 * Created by SuperMonster003 on Apr 10, 2022.
 * Transformed by SuperMonster003 on Dec 6, 2023.
 */
class ScreenCapturerForegroundService : Service() {

    private var mForegroundServiceCreator: ForegroundServiceCreator? = null
    private var mForegroundStarted = false

    private val mMainHandler = Handler(Looper.getMainLooper())
    private val mRefreshNotificationContent = Runnable { refreshNotificationContent() }

    private val mForegroundServiceType = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        else -> FOREGROUND_SERVICE_TYPE_UNKNOWN
    }

    override fun onBind(intent: Intent): IBinder = Binder()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopScreenCapture(startId)
            return START_NOT_STICKY
        }
        instance = this
        clearForegroundStartFailure()
        try {
            mForegroundServiceCreator = ForegroundServiceCreator.Builder(this)
                .setClassName(ScreenCapturerForegroundService::class.java)
                .setIntent(
                    // @Reference to TonyJiangWJ/Auto.js (https://github.com/TonyJiangWJ/Auto.js) by SuperMonster003 on Apr 10, 2022.
                    // Intent(this, ScreenCaptureRequestActivity::class.java)

                    packageManager.getLaunchIntentForPackage(packageName)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                        setPackage(null)
                    }
                )
                .setNotificationId(NOTIFICATION_ID)
                .setServiceName(R.string.screen_capturer_foreground_notification_channel_name)
                .setServiceDescription(R.string.screen_capturer_foreground_notification_channel_name)
                .setNotificationTitle(R.string.screen_capturer_foreground_notification_title)
                .setNotificationContent(notificationContent())
                .addNotificationAction(stopAction())
                .create()
                .apply { startForeground(mForegroundServiceType) }
            mForegroundStarted = true
        } catch (e: RuntimeException) {
            mForegroundStarted = false
            sForegroundStartFailure = e
            Log.w(TAG, "Failed to start screen capture foreground service", e)
            stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    // Who captures now (docs/issues/ROADMAP.md P23, D23), or the general text without capturers.
    // zh-CN: 当前的捕获者 (docs/issues/ROADMAP.md P23, D23), 没有捕获者时为通用正文.
    private fun notificationContent(): String =
        ScreenCaptureMessages.capturers(sCapturers) ?: getString(R.string.screen_capturer_foreground_notification_text)

    // Several changes close together make one update (the system drops the updates of a notification posted too often, the last one
    // included). zh-CN: 相隔很近的多次变化合为一次更新 (通知更新过于频繁时系统会丢弃更新, 包括最后一次).
    private fun scheduleNotificationContentRefresh() {
        mMainHandler.removeCallbacks(mRefreshNotificationContent)
        mMainHandler.postDelayed(mRefreshNotificationContent, NOTIFICATION_REFRESH_DELAY_MS)
    }

    // Runs on the main thread like onStartCommand, so the text shown is the latest list. zh-CN: 与 onStartCommand 一样在主线程运行, 因此显示的是最新的列表.
    private fun refreshNotificationContent() {
        if (mForegroundStarted) mForegroundServiceCreator?.updateNotificationContent(notificationContent())
    }

    // The "stop" button (P5.5, appendix B Q15): HyperOS shows no system entry that stops a screen capture projection, and ColorOS
    // hides the notification shade from a mirroring while one runs.
    // zh-CN: "停止" 按钮 (P5.5, 附录 B Q15): HyperOS 没有停止屏幕捕获投影的系统入口, ColorOS 在投影期间对镜像画面隐藏通知栏.
    private fun stopAction(): NotificationCompat.Action {
        val intent = PendingIntent.getService(
            this, REQUEST_CODE_STOP, Intent(this, ScreenCapturerForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_close_black_24dp, getString(R.string.text_stop), intent).build()
    }

    // Ends every screen capture session as the system would (T5): the participants are told and request again on their next capture.
    // The last session released stops this service. Releasing a projection waits for a capture that is reading its frame, so it runs
    // off the main thread; with no session left (a notification that outlived its sessions) the service stops itself.
    // zh-CN: 像系统一样结束全部屏幕捕获会话 (T5): 告知参与者, 其下一次截图重新申请. 最后一个会话释放时本服务随之停止. 释放投影要等待正在读取帧的截图,
    // 因此不在主线程进行; 没有会话时 (通知比会话存活得久) 服务自行停止.
    private fun stopScreenCapture(startId: Int) {
        Log.i(TAG, "Screen capture is stopped with the notification")
        thread(name = "ScreenCaptureStop") {
            if (ScreenCaptureSessions.stopAll() == 0) stopSelfResult(startId)
        }
    }

    override fun onDestroy() {
        mMainHandler.removeCallbacks(mRefreshNotificationContent)
        if (mForegroundStarted) {
            mForegroundServiceCreator?.stopForeground(STOP_FOREGROUND_REMOVE)
        }
        mForegroundStarted = false
        instance = null
        super.onDestroy()
    }

    companion object {

        private const val TAG = "ScreenCapturerFgService"

        const val NOTIFICATION_ID = 0xCF

        /** The "stop" button of the notification (P5.5, appendix B Q15). zh-CN: 通知的 "停止" 按钮 (P5.5, 附录 B Q15). */
        private const val ACTION_STOP = "org.autojs.autojs.core.image.capture.action.STOP_SCREEN_CAPTURE"

        private const val REQUEST_CODE_STOP = 1

        private const val NOTIFICATION_REFRESH_DELAY_MS = 300L

        @Volatile
        var instance: ScreenCapturerForegroundService? = null

        @Volatile
        private var sForegroundStartFailure: RuntimeException? = null

        // The display names of who captures now, see ScreenCaptureLeaseTable.capturers (D23). zh-CN: 当前捕获者的显示名称, 见 ScreenCaptureLeaseTable.capturers (D23).
        @Volatile
        private var sCapturers: List<String> = emptyList()

        /**
         * Names who captures now in the notification (docs/issues/ROADMAP.md P23, D23): a notification already shown gets the new text
         * without alerting again, a notification shown later starts with it. Any thread.
         * zh-CN: 在通知中写明当前的捕获者 (docs/issues/ROADMAP.md P23, D23): 已显示的通知换成新正文且不再次提醒, 之后显示的通知以它开始. 可在任何线程调用.
         */
        @JvmStatic
        fun updateCapturers(capturers: List<String>) {
            sCapturers = capturers
            instance?.scheduleNotificationContentRefresh()
        }

        @JvmStatic
        fun clearForegroundStartFailure() {
            sForegroundStartFailure = null
        }

        @JvmStatic
        fun getForegroundStartFailure(): RuntimeException? = sForegroundStartFailure

        @JvmStatic
        fun isForegroundStarted() = instance?.mForegroundStarted == true

        fun stopService() {
            instance?.stopSelf()
        }

    }

}
