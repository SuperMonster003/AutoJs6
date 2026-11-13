package org.autojs.autojs.core.plugin.xlsx

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.autojs.autojs.AutoJs
import org.autojs.plugin.xlsx.api.XlsxActions
import org.autojs.plugin.xlsx.api.XlsxErrorCodes

/**
 * Both host steps of the viewer launch (3-Tally Sheet roadmap P1.2, D32): before `openViewer` the host must be in the
 * foreground, else `UI_REQUIRES_FOREGROUND` without calling the plugin; after the session answered its token, the host resolves
 * the single exported Activity of the plugin package for the viewer action of its entry ([action]: `VIEWER_ACTIVITY_ACTION`, or
 * `PACKAGED_VIEWER_ACTIVITY_ACTION` in a packaged app, Q20 (b), D60) and starts it explicitly with the token as its only extra.
 * An Activity start the system refuses (background launch restrictions) is `UI_REQUIRES_FOREGROUND` as well (roadmap P1.2).
 * The plugin never starts the Activity itself.
 * zh-CN: 查看器启动的两步宿主操作 (3-Tally Sheet 路线图 P1.2, D32): 调用 `openViewer` 之前宿主必须在前台, 否则不经插件即报 `UI_REQUIRES_FOREGROUND`;
 * 会话应答令牌之后, 宿主在插件包内解析所属入口的查看器 action ([action]: `VIEWER_ACTIVITY_ACTION`, 打包应用中为 `PACKAGED_VIEWER_ACTIVITY_ACTION`,
 * Q20 (b), D60) 唯一导出的 Activity, 以显式组件启动, 令牌是唯一的附加数据. 系统拒绝的 Activity 启动 (后台启动限制) 同样报 `UI_REQUIRES_FOREGROUND`
 * (路线图 P1.2). 插件从不自行启动该 Activity.
 */
object XlsxViewerLauncher {

    /**
     * Whether AutoJs6 shows an Activity now (the precedent of the camera preview, `CameraScriptCalls.isHostVisible`).
     * zh-CN: AutoJs6 当前是否显示着 Activity (沿用相机预览的判断, `CameraScriptCalls.isHostVisible`).
     */
    fun isHostInForeground(): Boolean = runCatching { AutoJs.instance.appUtils.currentActivity != null }.getOrDefault(false)

    /**
     * `UI_REQUIRES_FOREGROUND` naming [function] unless [foreground] holds.
     * zh-CN: [foreground] 不成立时报 `UI_REQUIRES_FOREGROUND`, 消息中写明 [function].
     */
    fun requireForeground(function: String, foreground: Boolean = isHostInForeground()) {
        if (!foreground) throw foregroundRequired(function)
    }

    /**
     * The token a new `xlsx.view` takes over (roadmap appendix D Q36 (b), D114): [token] of the previous viewer session of the
     * script when the plugin reports `viewerReplace` ([supported]) and the session answers [visible]; null (also when asking
     * fails) keeps the foreground check.
     * zh-CN: 新的 `xlsx.view` 要接管的令牌 (路线图附录 D Q36 (b), D114): 插件声明 `viewerReplace` ([supported]) 且脚本上一个查看器会话应答 [visible] 时为该会话的
     * [token]; 为 null (询问失败时也是) 时照旧检查前台.
     */
    fun replaceToken(supported: Boolean, token: String?, visible: () -> Boolean): String? {
        if (!supported || token.isNullOrBlank()) return null
        return token.takeIf { runCatching(visible).getOrDefault(false) }
    }

    /**
     * After the plugin refused a takeover: returns normally when the refusal is `SESSION_CLOSED` (the old viewer closed or went
     * out of sight meanwhile) and AutoJs6 is in the [foreground] now, so the session opens the ordinary way; `SESSION_CLOSED`
     * in the background is `UI_REQUIRES_FOREGROUND`; any other [failure] is rethrown.
     * zh-CN: 插件拒绝接管之后: 拒绝为 `SESSION_CLOSED` (旧查看器在此期间已关闭或不可见) 且 AutoJs6 此刻在前台 ([foreground]) 时正常返回, 会话改走普通路径;
     * 后台时的 `SESSION_CLOSED` 报 `UI_REQUIRES_FOREGROUND`; 其他 [failure] 原样抛出.
     */
    fun checkTakeoverFallback(failure: Throwable, function: String, foreground: Boolean) {
        if ((failure as? XlsxPluginException)?.code != XlsxErrorCodes.SESSION_CLOSED) throw failure
        if (!foreground) throw foregroundRequired(function, failure)
    }

    /**
     * A taken-over session must answer `visible` (a plugin that ignored `replaceToken` leaves it unclaimed), else
     * `UI_REQUIRES_FOREGROUND`.
     * zh-CN: 被接管的会话必须应答 `visible` (忽略了 `replaceToken` 的插件会让它无人领取), 否则报 `UI_REQUIRES_FOREGROUND`.
     */
    fun requireTakenOver(visible: Boolean, function: String) {
        if (!visible) throw foregroundRequired(function, IllegalStateException("the plugin did not take over the visible viewer"))
    }

    fun foregroundRequired(function: String, cause: Throwable? = null): XlsxPluginException = XlsxErrorMapper.failure(
        XlsxErrorCodes.UI_REQUIRES_FOREGROUND,
        "$function needs AutoJs6 in the foreground to show the viewer" + (((cause as? XlsxPluginException)?.error?.message ?: cause?.message)?.let { ": $it" } ?: ""),
        cause,
    )

    /**
     * The viewer action of the entry [context] binds (signed or packaged, [XlsxEntry]).
     * zh-CN: [context] 所绑定入口 (签名或打包, [XlsxEntry]) 的查看器 action.
     */
    fun action(context: Context): String = XlsxEntry.of(context).viewerAction

    /**
     * The single exported Activity of [packageName] that answers the viewer action, or `PLUGIN_INCOMPATIBLE`.
     * zh-CN: [packageName] 中响应查看器 action 的唯一导出 Activity, 否则报 `PLUGIN_INCOMPATIBLE`.
     */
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
        return components.singleOrNull() ?: throw XlsxErrorMapper.failure(
            XlsxErrorCodes.PLUGIN_INCOMPATIBLE,
            if (components.isEmpty()) "$packageName declares no viewer Activity for $action"
            else "$packageName declares ${components.size} viewer Activities for $action",
        )
    }

    fun intent(context: Context, component: ComponentName, token: String): Intent =
        Intent(action(context)).apply {
            this.component = component
            addCategory(Intent.CATEGORY_DEFAULT)
            putExtra(XlsxActions.EXTRA_SESSION_TOKEN, token)
            // A viewer already on top of its task receives the new session through onNewIntent (as the EPUB reader, D32).
            // zh-CN: 已位于任务顶部的查看器经 onNewIntent 接收新会话 (同 EPUB 阅读器, D32).
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Starts the viewer of [packageName] for the session [token]; a refused start is `UI_REQUIRES_FOREGROUND`.
     * zh-CN: 为会话 [token] 启动 [packageName] 的查看器; 启动被拒绝时报 `UI_REQUIRES_FOREGROUND`.
     */
    fun launch(context: Context, packageName: String, token: String, function: String = "xlsx.view") {
        val intent = intent(context, resolve(context, packageName), token)
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            throw foregroundRequired(function, t)
        }
    }
}
