package org.autojs.autojs.permission

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.runtime.api.Permissions
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.drawer.PermissionItemHelper
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.util.WeakHashMap

/** User-initiated permission requests; never called automatically at app startup. */
class LocalNetworkPermission(override val context: Context) : PermissionItemHelper {

    override val isInMainThread = true

    override fun has() = isGranted(context)

    override fun request(): Boolean = has().also { if (!it) request { } }

    /**
     * Requests the permission; [onResult] runs on the main thread. [explainsDenial]: the caller explains a denial
     * itself, so neither the rationale dialog before the system request nor the settings hint after a final denial
     * is shown.
     * zh-CN: 申请权限; [onResult] 在主线程执行. [explainsDenial]: 调用方自行说明被拒的情况, 因此系统申请前的说明对话框
     * 与最终被拒后的设置提示都不显示.
     */
    fun request(explainsDenial: Boolean = false, onResult: (Boolean) -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            // Lifecycle observers and the result launcher need the main thread. A drawer switch toggled off it,
            // so the request threw before anything showed (docs/feedback-680/ROADMAP.md F19).
            // zh-CN: 生命周期观察者与结果启动器需要主线程. 抽屉开关曾在其他线程切换, 申请在显示任何内容之前就抛出异常
            // (docs/feedback-680/ROADMAP.md F19).
            Handler(Looper.getMainLooper()).post { request(explainsDenial, onResult) }
            return
        }
        if (has()) {
            onResult(true)
            return
        }
        val activity = context.findActivity() as? FragmentActivity
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onResult(false)
            return
        }
        pending[activity]?.let {
            it.callbacks.add(onResult)
            it.explainsDenial = it.explainsDenial && explainsDenial
            return
        }
        val request = PendingRequest(onResult, explainsDenial)
        // Observe first: a request registered without its observer would swallow every later request.
        // zh-CN: 先注册观察者: 没有观察者的登记会吞掉之后的每一次申请.
        activity.lifecycle.addObserver(request)
        pending[activity] = request
        val launch = {
            // Always let PermissionController decide whether another request is possible.
            // A persisted "already asked" bit would defeat Android 17's Nearby Devices
            // denial-counter reset when ACCESS_LOCAL_NETWORK is introduced on upgrade.
            try {
                Permissions.getRequestMultiplePermissionsLauncher(activity).launch(arrayOf(PERMISSION))
            } catch (e: RuntimeException) {
                Log.w(TAG, "the permission request could not be launched", e)
                complete(activity, false)
            }
        }
        if (!request.explainsDenial && ActivityCompat.shouldShowRequestPermissionRationale(activity, PERMISSION)) {
            request.dialog = MaterialDialog.Builder(activity)
                .title(R.string.text_local_network_permission)
                .content(R.string.description_local_network_permission)
                .widgetThemeColor()
                .negativeText(R.string.dialog_button_cancel)
                .positiveText(R.string.dialog_button_continue)
                .onPositive { _, _ -> launch() }
                .onNegative { _, _ -> complete(activity, false) }
                .cancelListener { complete(activity, false) }
                .show()
        } else {
            launch()
        }
    }

    override fun revoke(): Boolean = false.also {
        if (!isRequired(context) || !has()) return@also
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            config()
            return@also
        }
        // An app cannot drop a granted runtime permission at once: Android revokes it only after
        // every process of the app has ended. App info is not always reachable either (some
        // managed devices block it), so exiting is offered next to the system settings.
        MaterialDialog.Builder(activity)
            .title(R.string.text_local_network_permission)
            .content(R.string.text_local_network_permission_revoke)
            .widgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .neutralText(R.string.dialog_button_system_settings)
            .onNeutral { _, _ -> config() }
            .positiveText(R.string.dialog_button_revoke_and_exit)
            .onPositive { _, _ -> revokeAndExit(activity) }
            .show()
    }

    fun config() = IntentUtils.launchAppDetailsSettings(context)

    /**
     * Asks again after the caller explained a denial: the system request when Android still allows one, otherwise the
     * app details page (the permission is listed as "Nearby devices" or "Local network" there). [onResult] runs only
     * for the system request.
     * zh-CN: 调用方说明被拒原因后再次申请: 系统仍允许申请时弹出系统授权, 否则打开应用详情页 (权限在那里显示为
     * "附近设备" 或 "本地网络"). 仅系统授权会调用 [onResult].
     */
    fun requestAgainOrOpenSettings(onResult: (Boolean) -> Unit) {
        val activity = context.findActivity()
        if (activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, PERMISSION)) {
            request(explainsDenial = true, onResult = onResult)
        } else {
            config()
        }
    }

    @SuppressLint("NewApi")
    private fun revokeAndExit(activity: Activity) {
        // isRequired() above implies API 37, where revokeSelfPermissionOnKill (API 33) exists.
        activity.revokeSelfPermissionOnKill(PERMISSION)
        ViewUtils.showToast(activity, R.string.text_local_network_permission_revoke_exiting)
        // The system registers the revocation asynchronously. Exiting at once outran it on a
        // Samsung Android 17 device (the grant stayed until AutoJs6 later ran in the background),
        // while exiting 3 s later revoked it right away. The exit itself is the drawer's Exit
        // path, which also stops the services that would keep the process alive.
        Handler(Looper.getMainLooper()).postDelayed({
            IntentUtils.App.exit(activity, (activity as? MainActivity)?.let { it::beforeExit })
        }, EXIT_DELAY_AFTER_REVOKE_MILLIS)
    }

    companion object {

        const val PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK

        private const val TAG = "LocalNetworkPermission"

        private const val EXIT_DELAY_AFTER_REVOKE_MILLIS = 3000L

        @JvmStatic
        fun isRequired(context: Context) = Build.VERSION.SDK_INT >= 37 && context.applicationInfo.targetSdkVersion >= 37

        @JvmStatic
        fun isGranted(context: Context) = !isRequired(context) || context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

        private val pending = WeakHashMap<FragmentActivity, PendingRequest>()

        internal fun onRequestResult(activity: FragmentActivity, result: Map<String, Boolean>) {
            if (PERMISSION !in result && result.isNotEmpty()) return
            val explainsDenial = pending[activity]?.explainsDenial ?: return
            val granted = isGranted(activity)
            complete(activity, granted)
            if (!granted && !explainsDenial && PERMISSION in result && !activity.isFinishing && !activity.isDestroyed &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, PERMISSION)
            ) {
                // Offer a settings link only after a real denied result; never open it automatically.
                MaterialDialog.Builder(activity)
                    .title(R.string.text_local_network_permission)
                    .content(R.string.text_local_network_permission_settings)
                    .widgetThemeColor()
                    .negativeText(R.string.dialog_button_cancel)
                    .positiveText(R.string.dialog_button_system_settings)
                    .onPositive { _, _ -> IntentUtils.launchAppDetailsSettings(activity) }
                    .show()
            }
        }

        private fun complete(activity: FragmentActivity, granted: Boolean) {
            val request = pending.remove(activity) ?: return
            activity.lifecycle.removeObserver(request)
            request.dialog?.dismiss()
            request.callbacks.forEach { it(granted) }
        }

        private class PendingRequest(callback: (Boolean) -> Unit, var explainsDenial: Boolean) : DefaultLifecycleObserver {
            val callbacks = mutableListOf(callback)
            var dialog: MaterialDialog? = null

            override fun onDestroy(owner: LifecycleOwner) {
                // A destroyed screen must not resume a queued connection or retain its views.
                pending.remove(owner as FragmentActivity)
                callbacks.clear()
                dialog?.dismiss()
                owner.lifecycle.removeObserver(this)
            }
        }
    }
}
