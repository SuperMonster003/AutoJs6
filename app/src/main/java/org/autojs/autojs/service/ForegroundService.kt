package org.autojs.autojs.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import org.autojs.autojs.external.foreground.AppForegroundService
import org.autojs.autojs.ui.main.drawer.ServiceItemHelper
import org.autojs.autojs.util.ForegroundServiceUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

class ForegroundService @JvmOverloads constructor(
    override val context: Context,
    private val permissionChecker: ForegroundServicePermissionGuard.Checker = ManifestPermissionChecker(context),
) : ServiceItemHelper {

    private val mClassName = AppForegroundService::class.java

    override val isRunning
        get() = ForegroundServiceUtils.isRunning(context, mClassName)

    // The manifest is checked first, because a service started by startForegroundService() that cannot call
    // startForeground() makes the system kill the process (issue #594).
    // zh-CN: 先检查清单, 因为经 startForegroundService() 启动却无法调用 startForeground() 的服务会让系统结束进程 (issue #594).
    override fun start() = ForegroundServicePermissionGuard.startIfPermitted(Build.VERSION.SDK_INT, permissionChecker) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                context.startForegroundService(Intent(context, mClassName)) != null
            }
            else -> context.startService(Intent(context, mClassName)) != null
        }
    }

    override fun stop() = context.stopService(Intent(context, mClassName))

    /**
     * Reads the permissions requested by the manifest of the running app, and shows a toast for a refused start.
     * zh-CN: 读取当前应用清单申请的权限, 拒绝启动时显示提示.
     */
    private class ManifestPermissionChecker(private val context: Context) : ForegroundServicePermissionGuard.Checker {

        override fun requestedPermissions(): Collection<String>? = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet() ?: emptySet()
        }.onFailure { Log.w(TAG, "Failed to read the requested permissions", it) }.getOrNull()

        override fun onMissing(missing: List<String>) {
            Log.w(TAG, "Foreground service not started, missing permissions: $missing")
            val names = missing.joinToString(", ") { it.substringAfterLast('.') }
            ViewUtils.showToast(context, context.getString(R.string.text_foreground_service_missing_permissions, names), true)
        }

    }

    private companion object {
        const val TAG = "ForegroundService"
    }

}
