package org.autojs.autojs.core.plugin.pdf

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import org.autojs.autojs.AutoJs
import org.autojs.plugin.pdf.api.PdfActions
import org.autojs.plugin.pdf.api.PdfErrorCodes

/**
 * Foreground check and second step of the viewer launch (3-Paper PDF roadmap P1.2, D21, protocol "Viewer Sessions"):
 * before `openViewer` the host makes sure Android lets it start an Activity, else `UI_REQUIRES_FOREGROUND` without
 * calling the plugin; after `openViewer` answered with a session, the host resolves the single exported Activity of the
 * plugin package for the viewer action of its entry ([action]: `PdfActions.VIEWER_ACTIVITY_ACTION`, or
 * `PdfActions.PACKAGED_VIEWER_ACTIVITY_ACTION` in a packaged app, roadmap D43) and starts it explicitly with the session
 * token as its only extra. The plugin never starts the Activity itself.
 * zh-CN: 查看器启动的前台判断与第二步 (3-Paper PDF 路线图 P1.2, D21, 协议 "Viewer Sessions" 一节): `openViewer` 之前宿主确认 Android 允许它启动
 * Activity, 否则不调用插件, 直接报 `UI_REQUIRES_FOREGROUND`; `openViewer` 返回会话后, 宿主在插件包内解析所属入口的查看器 action ([action]:
 * `PdfActions.VIEWER_ACTIVITY_ACTION`, 打包应用中为 `PdfActions.PACKAGED_VIEWER_ACTIVITY_ACTION`, 路线图 D43) 的唯一导出 Activity, 以显式组件启动,
 * 会话令牌是唯一的 extra. 插件自己从不启动该 Activity.
 */
object PdfViewerLauncher {

    /**
     * Whether Android lets the host start an Activity now: the host has a visible Activity, the device is below Android 10
     * (no background Activity start restriction), or the host holds the overlay permission (an exemption of that
     * restriction). Pure so the JVM tests cover the table.
     * zh-CN: Android 此刻是否允许宿主启动 Activity: 宿主有可见的 Activity, 设备低于 Android 10 (没有后台启动 Activity 的限制), 或宿主持有悬浮窗权限 (该限制的
     * 豁免项). 纯函数, 便于 JVM 测试覆盖.
     */
    fun canLaunch(hostVisible: Boolean, sdkInt: Int, canDrawOverlays: Boolean): Boolean =
        hostVisible || sdkInt < Build.VERSION_CODES.Q || canDrawOverlays

    /** The failure of a launch Android would block (D21). zh-CN: Android 会阻止的启动所对应的失败 (D21). */
    fun foregroundRequired(): PdfPluginException = PdfErrorMapper.failure(
        PdfErrorCodes.UI_REQUIRES_FOREGROUND,
        "the PDF viewer needs AutoJs6 in the foreground (or the display over other apps permission) to open",
    )

    /** `UI_REQUIRES_FOREGROUND` unless [canLaunch] holds for the running host. zh-CN: 运行中的宿主不满足 [canLaunch] 时报 `UI_REQUIRES_FOREGROUND`. */
    fun requireLaunchable(context: Context) {
        val visible = runCatching { AutoJs.instance.appUtils.currentActivity != null }.getOrDefault(false)
        val overlays = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        if (!canLaunch(visible, Build.VERSION.SDK_INT, overlays)) throw foregroundRequired()
    }

    /**
     * The viewer action of the entry [context] binds (signed or packaged, [PdfEntry]).
     * zh-CN: [context] 所绑定入口 (签名或打包, [PdfEntry]) 的查看器 action.
     */
    fun action(context: Context): String = PdfEntry.of(context).viewerAction

    /** The single Activity of [packageName] that answers the viewer action, or `PLUGIN_INCOMPATIBLE`. zh-CN: [packageName] 中响应查看器动作的唯一 Activity, 否则为 `PLUGIN_INCOMPATIBLE`. */
    fun resolve(context: Context, packageName: String): ComponentName {
        val action = action(context)
        val intent = Intent(action).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setPackage(packageName)
        }
        val packageManager = context.packageManager
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        val components = resolved.mapNotNull { info ->
            info.activityInfo?.takeIf { it.exported && it.enabled }?.let { ComponentName(it.packageName, it.name) }
        }.distinct()
        return components.singleOrNull() ?: throw PdfErrorMapper.failure(
            PdfErrorCodes.PLUGIN_INCOMPATIBLE,
            if (components.isEmpty()) "$packageName declares no viewer Activity for $action"
            else "$packageName declares ${components.size} viewer Activities for $action",
        )
    }

    fun intent(context: Context, component: ComponentName, token: String): Intent =
        Intent(action(context)).apply {
            this.component = component
            addCategory(Intent.CATEGORY_DEFAULT)
            putExtra(PdfActions.EXTRA_SESSION_TOKEN, token)
            // A viewer already on top of its task must receive the new session through onNewIntent (EPUB reader precedent).
            // zh-CN: 已在任务顶部的查看器要经 onNewIntent 收到新会话 (沿用 EPUB 阅读器的做法).
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Starts the viewer Activity of [packageName] for [token]; the foreground is checked again right before the start.
     * zh-CN: 为 [token] 启动 [packageName] 的查看器 Activity; 启动前再检查一次前台.
     */
    fun launch(context: Context, packageName: String, token: String) {
        val intent = intent(context, resolve(context, packageName), token)
        requireLaunchable(context)
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            throw PdfErrorMapper.failure(PdfErrorCodes.PLUGIN_UNAVAILABLE, "cannot start the viewer Activity: ${t.message}", t)
        }
    }
}
