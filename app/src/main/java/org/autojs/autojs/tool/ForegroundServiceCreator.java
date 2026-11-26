package org.autojs.autojs.tool;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import org.autojs.autojs.util.ForegroundServiceUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static org.autojs.autojs.util.ForegroundServiceUtils.FOREGROUND_SERVICE_TYPE_UNKNOWN;
import static org.autojs.autojs.util.StringUtils.str;

/**
 * Created by SuperMonster003 on Apr 11, 2022.
 */
public class ForegroundServiceCreator {

    public int notificationId;
    public Service service;
    public Class<?> className;
    public Intent intent;
    public String serviceName;
    public String serviceDescription;
    public String notificationTitle;
    public String notificationContent;
    public List<NotificationCompat.Action> notificationActions = Collections.emptyList();
    private long notificationWhen;

    private static class Creator {
        Intent intent;
        Class<?> className;
        Service service;
        Notification notification;

        public Creator(Class<?> className, Intent intent, Service service, Notification notification) {
            this.className = className;
            this.intent = intent;
            this.service = service;
            this.notification = notification;
        }

        public static class Service {
            android.app.Service context;
            String name;
            String description;

            Service(android.app.Service context, String name, String description) {
                this.context = context;
                this.name = name;
                this.description = description;
            }
        }

        private static class Notification {
            int id;
            String title;
            String content;

            Notification(int id, String title, String content) {
                this.id = id;
                this.title = title;
                this.content = content;
            }
        }
    }

    private ForegroundServiceCreator(Creator creator) {
        Creator.Service service = creator.service;
        Creator.Notification notification = creator.notification;

        this.notificationId = notification.id;
        this.service = service.context;
        this.intent = creator.intent;
        this.className = creator.className;
        this.serviceName = service.name;
        this.serviceDescription = service.description;
        this.notificationTitle = notification.title;
        this.notificationContent = notification.content;
    }

    public void startForeground(int foregroundServiceType) {
        ForegroundServiceUtils.createNotificationChannelIfNeeded(service,
                className,
                serviceName,
                serviceDescription);

        notificationWhen = System.currentTimeMillis();
        Notification notification = ForegroundServiceUtils.getNotification(service,
                intent,
                className,
                notificationTitle,
                notificationContent,
                notificationActions,
                notificationWhen);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && foregroundServiceType != FOREGROUND_SERVICE_TYPE_UNKNOWN) {
            service.startForeground(notificationId, notification, foregroundServiceType);
        } else {
            service.startForeground(notificationId, notification);
        }
    }

    /**
     * Replaces the text of the notification of the started foreground service, keeping its time and buttons and without alerting
     * again (for example the capturers of the screen capture service, docs/issues/ROADMAP.md P23, D23). Does nothing before
     * {@link #startForeground(int)}.
     * zh-CN: 替换已启动前台服务的通知正文, 保留通知时间与按钮, 不再次提醒 (例如截图服务的捕获者, docs/issues/ROADMAP.md P23, D23).
     * 在 {@link #startForeground(int)} 之前调用时不做任何事.
     */
    public void updateNotificationContent(String content) {
        if (notificationWhen == 0L || Objects.equals(content, notificationContent)) return;
        notificationContent = content;
        Notification notification = ForegroundServiceUtils.getNotification(service,
                intent,
                className,
                notificationTitle,
                notificationContent,
                notificationActions,
                notificationWhen);
        NotificationManager manager = (NotificationManager) service.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(notificationId, notification);
        }
    }

    public void stopForeground(int notificationBehavior) {
        service.stopForeground(notificationBehavior);
    }

    public static class Builder {
        private final Service service;

        private int notificationId = 0;
        private Class<?> className;
        private Intent intent;
        private String serviceName;
        private String serviceDescription;
        private String notificationTitle;
        private String notificationContent;
        private final List<NotificationCompat.Action> notificationActions = new ArrayList<>();

        public Builder(Service context) {
            this.service = context;
        }

        public Builder setNotificationId(int notificationId) {
            this.notificationId = notificationId;
            return this;
        }

        public Builder setIntent(Intent intent) {
            this.intent = intent;
            return this;
        }

        public Builder setClassName(Class<?> className) {
            this.className = className;
            return this;
        }

        public Builder setServiceName(int resId) {
            return setServiceName(str(resId));
        }

        public Builder setServiceName(String s) {
            this.serviceName = s;
            return this;
        }

        public Builder setServiceDescription(int resId) {
            return setServiceDescription(str(resId));
        }

        public Builder setServiceDescription(String s) {
            this.serviceDescription = s;
            return this;
        }

        public Builder setNotificationTitle(int resId) {
            return setNotificationTitle(str(resId));
        }

        public Builder setNotificationTitle(String s) {
            this.notificationTitle = s;
            return this;
        }

        public Builder setNotificationContent(int resId) {
            return setNotificationContent(str(resId));
        }

        public Builder setNotificationContent(String s) {
            this.notificationContent = s;
            return this;
        }

        /**
         * Adds a button to the notification (for example the "stop" of the screen capture service).
         * zh-CN: 为通知添加一个按钮 (例如截图服务的 "停止").
         */
        public Builder addNotificationAction(NotificationCompat.Action action) {
            this.notificationActions.add(action);
            return this;
        }

        public ForegroundServiceCreator create() {
            ForegroundServiceCreator creator = new ForegroundServiceCreator(new Creator(className,
                    intent,
                    new Creator.Service(service, serviceName, serviceDescription),
                    new Creator.Notification(notificationId, notificationTitle, notificationContent)));
            creator.notificationActions = Collections.unmodifiableList(new ArrayList<>(notificationActions));
            return creator;
        }
    }

}