package org.autojs.autojs.util;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import org.autojs.autojs6.R;

import java.util.Collections;
import java.util.List;

/**
 * Created by SuperMonster003 on Apr 10, 2022.
 */
public class ForegroundServiceUtils {

    public static int FOREGROUND_SERVICE_TYPE_UNKNOWN = -33127;

    public static void createNotificationChannelIfNeeded(Context context, Class<?> className, String name, @Nullable String description) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            String channelId = getChannelId(className);

            NotificationChannel channel = new NotificationChannel(channelId, name, NotificationManager.IMPORTANCE_MIN);

            if (description == null) {
                channel.setDescription(name);
            } else {
                channel.setDescription(description);
            }

            channel.enableLights(false);

            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            manager.createNotificationChannel(channel);
        }
    }

    public static Notification getNotification(Context context, Intent intent, Class<?> className, String title, String content) {
        return getNotification(context, intent, className, title, content, Collections.emptyList());
    }

    /**
     * The notification of a foreground service with {@code actions} as its buttons (for example the "stop" of the screen capture service).
     * zh-CN: 带有 {@code actions} 按钮的前台服务通知 (例如截图服务的 "停止").
     */
    public static Notification getNotification(Context context, Intent intent, Class<?> className, String title, String content, @NonNull List<NotificationCompat.Action> actions) {
        return getNotification(context, intent, className, title, content, actions, System.currentTimeMillis());
    }

    /**
     * Like {@link #getNotification(Context, Intent, Class, String, String, List)} with {@code when} as its time: an updated notification
     * keeps the time it was first shown and, being only-alert-once, does not alert again (docs/issues/ROADMAP.md P23, D23).
     * zh-CN: 同 {@link #getNotification(Context, Intent, Class, String, String, List)}, 以 {@code when} 作为通知时间: 更新后的通知保留首次显示的时间,
     * 并且只提醒一次, 不会再次提醒 (docs/issues/ROADMAP.md P23, D23).
     */
    public static Notification getNotification(Context context, Intent intent, Class<?> className, String title, String content, @NonNull List<NotificationCompat.Action> actions, long when) {
        PendingIntent contentIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);

        String channelId = getChannelId(className);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId);
        for (NotificationCompat.Action action : actions) {
            builder.addAction(action);
        }

        Notification notification = builder
                .setContentTitle(title)
                .setContentText(content)
                .setContentIntent(contentIntent)
                .setSmallIcon(R.drawable.autojs6_status_bar_icon)
                .setAutoCancel(true)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setWhen(when)
                .setChannelId(channelId)
                .build();

        notification.flags |= Notification.FLAG_FOREGROUND_SERVICE;

        return notification;
    }

    @NonNull
    public static String getChannelId(Class<?> clazz) {
        return clazz.getName() + ".foreground";
    }

    /**
     * @noinspection deprecation
     */
    public static boolean isRunning(Context context, Class<?> clazz) {
        ActivityManager manager = (ActivityManager) context.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
            if (clazz.getName().equals(service.service.getClassName())) {
                return service.foreground;
            }
        }
        return false;
    }

}
