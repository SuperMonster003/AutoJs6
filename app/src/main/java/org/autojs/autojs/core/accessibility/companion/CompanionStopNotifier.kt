package org.autojs.autojs.core.accessibility.companion

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.text.BidiFormatter
import org.autojs.autojs.util.NotificationUtils
import org.autojs.autojs6.R

/**
 * The notice the host shows when a follow-host companion service stays stopped after the host could only notify the
 * companion (Q128): one notification per companion (tagged with its package name) that opens the companion, which
 * restores its service on its own or explains what it lacks. Without the notification permission nothing is asked;
 * the notice is only logged (Q135).
 * zh-CN: 宿主只能通知伴生插件, 而 follow-host 伴生服务仍保持停止时显示的通知 (Q128): 每个伴生插件一条 (以包名为标签),
 * 点按打开该插件, 由插件自行恢复服务或说明缺少什么. 没有通知权限时不申请, 只记入日志 (Q135).
 *
 * Created by SuperMonster003 on Nov 13, 2026.
 */
object CompanionStopNotifier {

    private const val TAG = "A11yCompanionSync"
    private const val CHANNEL_ID = "a11y_companion"
    private const val NOTIFICATION_ID = 0x680_5002

    /**
     * Shows the notice of [packageName]; returns false when it was only logged (no permission, notifications switched
     * off, no launcher entry or a failure).
     * zh-CN: 显示 [packageName] 的通知; 只记入日志时 (无权限, 通知已关闭, 没有启动入口或出错) 返回 false.
     */
    fun show(context: Context, packageName: String): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED || !manager.areNotificationsEnabled()) {
            Log.i(TAG, "notice: $packageName stays stopped; no notification permission, not shown")
            return false
        }
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage(packageName)
        if (launch == null) {
            Log.i(TAG, "notice: $packageName stays stopped; no launcher entry, not shown")
            return false
        }
        return runCatching {
            NotificationUtils.createNotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.text_a11y_companion_channel_name),
                context.getString(R.string.text_a11y_companion_channel_description),
                NotificationManager.IMPORTANCE_DEFAULT,
                null, null, null, null, null,
            )
            val label = BidiFormatter.getInstance().unicodeWrap(labelOf(context, packageName))
            val pendingIntent = PendingIntent.getActivity(
                context,
                packageName.hashCode(),
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.autojs6_status_bar_icon)
                .setContentTitle(context.getString(R.string.text_a11y_companion_stopped_title, label))
                .setContentText(context.getString(R.string.text_a11y_companion_stopped_content))
                .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.text_a11y_companion_stopped_detail, label)))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            manager.notify(packageName, NOTIFICATION_ID, notification)
            true
        }.getOrElse {
            Log.w(TAG, "notice: $packageName notification failed", it)
            false
        }
    }

    fun cancel(context: Context, packageName: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(packageName, NOTIFICATION_ID) }
            .onFailure { Log.w(TAG, "notice: unable to cancel the notification of $packageName", it) }
    }

    /** The companions whose notice is still shown, read back after a process start. zh-CN: 仍显示着通知的伴生插件, 进程启动后读回. */
    fun shownPackages(context: Context): List<String> = runCatching {
        context.getSystemService(NotificationManager::class.java)?.activeNotifications.orEmpty()
            .filter { it.id == NOTIFICATION_ID }
            .mapNotNull { it.tag }
    }.getOrDefault(emptyList())

    /** The companion's own application name, never a hard-coded one. zh-CN: 伴生插件自己的应用名, 不硬编码. */
    private fun labelOf(context: Context, packageName: String): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, 0)
        }
        pm.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

}
