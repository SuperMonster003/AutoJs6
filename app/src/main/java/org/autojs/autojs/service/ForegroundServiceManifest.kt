package org.autojs.autojs.service

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting

/**
 * Reads the permissions requested by the manifest of the running app, for the checks of [ForegroundServicePermissionGuard]
 * made before each `startForegroundService()` (issue #594, Q8), and for the "Run on boot" switch of packaged apps (D12).
 * The host always requests every foreground service permission; only a packaged app built with a custom `permissions` list may lack some.
 *
 * zh-CN:
 *
 * 读取当前应用清单申请的权限, 供每次 `startForegroundService()` 之前的 [ForegroundServicePermissionGuard] 检查
 * (issue #594, Q8) 与打包应用的 "开机运行" 开关 (D12) 使用. 宿主始终申请全部前台服务权限; 只有用自定义 `permissions` 打包的应用可能缺少其中一些.
 */
object ForegroundServiceManifest {

    private const val TAG = "ForegroundServiceManifest"

    /**
     * Replaces the requested permissions read from the manifest, so that device tests can drive the checks
     * of the real entries without building an app that lacks the permissions. Null in normal use.
     *
     * zh-CN:
     *
     * 替代从清单读出的申请权限, 让设备测试无需构建缺少权限的应用即可驱动真实入口的检查. 正常使用时为 null.
     */
    @Volatile
    @VisibleForTesting
    internal var requestedPermissionsOverride: Collection<String>? = null

    /**
     * Permissions requested by the manifest of the running app, or null when they cannot be read (the checks are then skipped).
     * zh-CN: 当前应用清单申请的权限; 无法读取时返回 null (此时跳过检查).
     */
    @JvmStatic
    fun requestedPermissions(context: Context): Collection<String>? {
        requestedPermissionsOverride?.let { return it }
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet() ?: emptySet()
        }.onFailure { Log.w(TAG, "Failed to read the requested permissions", it) }.getOrNull()
    }

    /**
     * Manifest permissions missing for a foreground service whose types need [typePermissions] on Android 14+.
     * zh-CN: 类型在 Android 14+ 上需要 [typePermissions] 的前台服务所缺的清单权限.
     */
    @JvmStatic
    @JvmOverloads
    fun missingPermissions(context: Context, typePermissions: Collection<String> = ForegroundServicePermissionGuard.SPECIAL_USE): List<String> =
        ForegroundServicePermissionGuard.missingPermissions(Build.VERSION.SDK_INT, requestedPermissions(context), typePermissions)

}
