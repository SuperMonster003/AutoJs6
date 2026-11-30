package org.autojs.autojs.permission

import android.content.Context
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.ui.main.drawer.PermissionItemHelper
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import rikka.shizuku.Shizuku
import java.lang.ref.WeakReference

open class ShizukuPermission(override val context: Context) : PermissionItemHelper {

    override fun has() = ShizukuAccessRequest.backendFactory(context).isGranted

    /**
     * Asks for the access, explaining a refusal ([ShizukuAccessRequest]); whether the Shizuku app was opened instead.
     * zh-CN: 申请授权, 被拒绝时给出说明 ([ShizukuAccessRequest]); 返回是否改为打开了 Shizuku 应用.
     */
    override fun request(): Boolean {
        val owner = WeakReference(this)
        return ShizukuAccessRequest.detached(context).start { granted ->
            if (granted) WrappedShizuku.bindUserServiceIfNeeded()
            owner.get()?.onAnswered(granted)
        }
    }

    /**
     * Opens the Shizuku app when it has granted the access or does not run, and asks for the access otherwise, for the
     * places which show the state of Shizuku and lead on from there.
     *
     * zh-CN: Shizuku 已授权或未运行时打开 Shizuku 应用, 否则申请授权; 供显示 Shizuku 状态并由此继续操作之处使用.
     */
    fun requestOrOpenShizuku() {
        val backend = ShizukuAccessRequest.backendFactory(context)
        if (backend.isGranted || !backend.isRunning) backend.openShizuku() else request()
    }

    /** The user answered a [request]; on the main thread. zh-CN: 用户答复了 [request]; 在主线程调用. */
    protected open fun onAnswered(granted: Boolean) {
        /* Nothing to do by default. */
    }

    override fun revoke(): Boolean {
        return when {
            !WrappedShizuku.isInstalled(context) -> false.also { ViewUtils.showToast(context, R.string.error_shizuku_is_not_installed) }
            Shizuku.isPreV11() -> false.also { ViewUtils.showToast(context, R.string.error_shizuku_version_is_not_supported) }
            else -> WrappedShizuku.configWithContext(context, false)?.let { true }
                ?: ViewUtils.showToast(context, R.string.error_failed_to_revoke_shizuku_access).let { false }
        }
    }

}
