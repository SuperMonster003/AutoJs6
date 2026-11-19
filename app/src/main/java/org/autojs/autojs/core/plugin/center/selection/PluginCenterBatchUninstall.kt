package org.autojs.autojs.core.plugin.center.selection

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.atomic.AtomicLong

/**
 * Asks the system to uninstall one plugin of a batch and tells, once the system dialog returned, whether the plugin is
 * gone (plugin-center P25, T128): a batch asks for the next plugin only then, and a dialog cancelled skips its plugin.
 * Device tests replace [launcher] with a stub, the system dialog being the user's to confirm.
 * zh-CN: 请系统卸载批量操作中的一个插件, 系统对话框返回后告知该插件是否已被移除 (plugin-center P25, T128): 批量操作此时才请求下一个插件,
 * 取消的对话框跳过其插件. 设备测试用桩替换 [launcher], 系统对话框由用户确认.
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
internal object PluginCenterBatchUninstall {

    fun interface Launcher {
        /** Starts the uninstallation of [packageName]; [onReturned] runs once the system dialog closed. zh-CN: 开始卸载 [packageName]; 系统对话框关闭后执行 [onReturned]. */
        fun launch(activity: FragmentActivity, packageName: String, onReturned: () -> Unit)
    }

    @VisibleForTesting
    @Volatile
    var launcher: Launcher = SystemLauncher

    fun uninstall(activity: FragmentActivity, packageName: String, done: (removed: Boolean) -> Unit) {
        launcher.launch(activity, packageName) { done(!isInstalled(activity, packageName)) }
    }

    @Suppress("DEPRECATION")
    private fun isInstalled(context: Context, packageName: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

    /**
     * The system uninstall dialog with its result, registered without a LifecycleOwner (the tap comes after STARTED) and
     * unregistered when the activity is destroyed, so a recreated page cannot resume an old batch.
     * zh-CN: 带结果的系统卸载对话框, 不带 LifecycleOwner 登记 (点按发生在 STARTED 之后), 活动销毁时注销, 以免重建的页面继续旧的批量操作.
     */
    private object SystemLauncher : Launcher {
        private val requests = AtomicLong()

        override fun launch(activity: FragmentActivity, packageName: String, onReturned: () -> Unit) {
            if (activity.isFinishing || activity.isDestroyed) return
            val request = object : DefaultLifecycleObserver {
                var launcher: ActivityResultLauncher<Intent>? = null
                var completed = false

                fun close() {
                    if (completed) return
                    completed = true
                    launcher?.unregister()
                    activity.lifecycle.removeObserver(this)
                }

                override fun onDestroy(owner: LifecycleOwner) = close()
            }
            activity.lifecycle.addObserver(request)
            request.launcher = activity.activityResultRegistry.register(
                "plugin-center-batch-uninstall-${requests.incrementAndGet()}", ActivityResultContracts.StartActivityForResult(),
            ) {
                if (!request.completed) {
                    request.close()
                    onReturned()
                }
            }
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, "package:$packageName".toUri()).putExtra(Intent.EXTRA_RETURN_RESULT, true)
            try {
                request.launcher?.launch(intent)
            } catch (_: ActivityNotFoundException) {
                request.close()
                onReturned()
            } catch (_: SecurityException) {
                request.close()
                onReturned()
            }
        }
    }
}
