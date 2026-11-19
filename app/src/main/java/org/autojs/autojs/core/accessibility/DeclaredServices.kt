package org.autojs.autojs.core.accessibility

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import org.autojs.autojs.core.notification.NotificationListenerService

/**
 * Whether this app declares the accessibility service and the notification listener service. A packaged app may leave
 * them out (build page, "System services", docs/inrt-slim/ROADMAP.md P1.5, D7); its scripts then get a clear error
 * instead of being sent to a settings page that does not list the app. AutoJs6 itself always declares both.
 * The manifest cannot change while the process runs, so each answer is read once.
 *
 * zh-CN: 本应用是否声明了无障碍服务与通知监听服务. 打包应用可以不声明它们 (打包页 "系统服务", docs/inrt-slim/ROADMAP.md P1.5, D7);
 * 此时脚本得到明确的错误, 而不是被引到一个不列出本应用的设置页. AutoJs6 本身始终声明两者. 进程运行期间清单不会变, 每项只读一次.
 */
object DeclaredServices {

    @Volatile
    private var accessibilityService: Boolean? = null

    @Volatile
    private var notificationListenerService: Boolean? = null

    @JvmStatic
    fun isAccessibilityServiceDeclared(context: Context): Boolean =
        accessibilityService ?: isDeclared(context, AccessibilityServiceUsher::class.java).also { accessibilityService = it }

    @JvmStatic
    fun isNotificationListenerServiceDeclared(context: Context): Boolean =
        notificationListenerService ?: isDeclared(context, NotificationListenerService::class.java).also { notificationListenerService = it }

    /** Whether the manifest of this package declares [serviceClass], enabled or not. zh-CN: 本包清单是否声明了 [serviceClass] (不论是否启用). */
    @JvmStatic
    fun isDeclared(context: Context, serviceClass: Class<*>): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getServiceInfo(
            ComponentName(context.packageName, serviceClass.name),
            PackageManager.MATCH_DISABLED_COMPONENTS,
        )
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

}
