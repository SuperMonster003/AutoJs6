package org.autojs.autojs.external.foreground

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
import android.os.Build
import android.os.IBinder
import android.util.Log
import org.autojs.autojs.AbstractAutoJs.Companion.isInrt
import org.autojs.autojs.tool.ForegroundServiceCreator
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.ForegroundServiceUtils.FOREGROUND_SERVICE_TYPE_UNKNOWN
import org.autojs.autojs6.R
import org.autojs.autojs.inrt.LogActivity as LogActivityInrt

/**
 * Transformed by SuperMonster003 on May 13, 2023.
 * Modified by SuperMonster003 as of Jan 28, 2026.
 */
class AppForegroundService : Service() {

    private lateinit var mForegroundServiceCreator: ForegroundServiceCreator

    private val mForegroundServiceType = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
            FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
        else -> FOREGROUND_SERVICE_TYPE_UNKNOWN
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onCreate() {
        super.onCreate()

        val label = packageManager.getApplicationLabel(applicationInfo).toString()
        val intentClass = if (!isInrt) MainActivity::class.java else LogActivityInrt::class.java

        // @Hint by SuperMonster003 on Dec 4, 2023.
        //  ! service.startForeground() may need to be called within "onCreate" rather than a static method.
        //  ! Reference: https://stackoverflow.com/questions/44425584/context-startforegroundservice-did-not-then-call-service-startforeground
        //  ! zh-CN:
        //  ! service.startForeground() 可能需要在 "onCreate" 中调用, 而非在静态方法中.
        //  ! 参阅: https://stackoverflow.com/questions/44425584/context-startforegroundservice-did-not-then-call-service-startforeground
        // A manifest without the foreground service permissions (packaged apps built before 6.8.1, issue #594)
        // makes startForeground() throw; the service then stops itself instead of crashing in onCreate.
        // zh-CN: 清单缺少前台服务权限时 (6.8.1 之前打包的应用, issue #594) startForeground() 会抛出异常;
        // 此时服务自行结束, 而不是在 onCreate 中崩溃.
        try {
            mForegroundServiceCreator = ForegroundServiceCreator.Builder(this)
                .setClassName(AppForegroundService::class.java)
                .setIntent(Intent(this, intentClass))
                .setNotificationId(NOTIFICATION_ID)
                .setServiceName(getString(R.string.foreground_notification_channel_name, label))
                .setServiceDescription(getString(R.string.foreground_notification_channel_name, label))
                .setNotificationTitle(getString(R.string.foreground_notification_title, label))
                .setNotificationContent(getString(R.string.foreground_notification_text, label))
                .create()
                .apply { startForeground(mForegroundServiceType) }
        } catch (e: RuntimeException) {
            // SecurityException, and on Android 12+ ForegroundServiceStartNotAllowedException (an IllegalStateException).
            // zh-CN: SecurityException, 以及 Android 12+ 的 ForegroundServiceStartNotAllowedException (IllegalStateException 的子类).
            Log.e(TAG, "Failed to start the foreground service", e)
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (::mForegroundServiceCreator.isInitialized) {
            mForegroundServiceCreator.stopForeground(STOP_FOREGROUND_REMOVE)
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AppForegroundService"
        private const val NOTIFICATION_ID = 0xBF
    }

}
