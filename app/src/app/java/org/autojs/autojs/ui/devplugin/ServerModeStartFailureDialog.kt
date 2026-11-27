package org.autojs.autojs.ui.devplugin

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.permission.LocalNetworkPermission
import org.autojs.autojs.pluginclient.ServerStartFailure
import org.autojs.autojs.pluginclient.ServerStartFailure.Kind
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Explains why server mode did not start (docs/feedback-680/ROADMAP.md F19): a missing local network permission with
 * "Authorize", a port in use with its number, likely causes and "Retry", anything else with the exception text.
 * zh-CN: 说明服务端模式为何未能启动 (docs/feedback-680/ROADMAP.md F19): 缺少本地网络权限时带 "授权", 端口被占用时
 * 给出端口号, 可能原因与 "重试", 其他情况给出异常文本.
 */
object ServerModeStartFailureDialog {

    /**
     * Shows the dialog on [context]'s Activity, or a toast when there is none. [onRetry] starts server mode again;
     * after "Authorize" it runs once the permission is granted.
     * zh-CN: 在 [context] 所属的 Activity 上显示对话框, 没有 Activity 时改为 toast. [onRetry] 重新启动服务端模式;
     * 点 "授权" 后在权限授予时执行.
     */
    @JvmStatic
    fun show(context: Context, failure: ServerStartFailure, onRetry: () -> Unit): MaterialDialog? {
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            ViewUtils.showToast(context, message(context, failure), true)
            return null
        }
        val builder = MaterialDialog.Builder(activity)
            .widgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
        when (failure.kind) {
            Kind.PERMISSION -> builder
                .title(R.string.text_server_mode_needs_local_network_permission)
                .content(R.string.text_server_mode_needs_local_network_permission_content)
                .positiveText(R.string.dialog_button_authorize)
                .onPositive { _, _ -> LocalNetworkPermission(activity).requestAgainOrOpenSettings { granted -> if (granted) onRetry() } }
            Kind.PORT_IN_USE -> builder
                .title(activity.getString(R.string.text_server_mode_port_in_use, failure.port))
                .content(R.string.text_server_mode_port_in_use_content)
                .positiveText(R.string.dialog_button_retry)
                .onPositive { _, _ -> onRetry() }
            Kind.OTHER -> builder
                .title(if (failure.whileRunning) R.string.text_server_mode_stopped else R.string.text_server_mode_start_failed)
                .content(failure.detail)
                .positiveText(R.string.dialog_button_retry)
                .onPositive { _, _ -> onRetry() }
        }
        return builder.show()
    }

    /** One line for a toast and the last error row of the server mode manager. zh-CN: 用于 toast 与服务端模式管理器最近错误行的单行文本. */
    @JvmStatic
    fun message(context: Context, failure: ServerStartFailure): String = when (failure.kind) {
        Kind.PERMISSION -> context.getString(R.string.text_server_mode_needs_local_network_permission)
        Kind.PORT_IN_USE -> context.getString(R.string.text_server_mode_port_in_use, failure.port)
        Kind.OTHER -> {
            val title = context.getString(if (failure.whileRunning) R.string.text_server_mode_stopped else R.string.text_server_mode_start_failed)
            "$title: ${failure.detail}"
        }
    }

}
