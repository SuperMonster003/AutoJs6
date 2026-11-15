package org.autojs.autojs.app

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.autojs.autojs.util.JavaUtils

object AppOps {

    private fun getAppOps(context: Context) = object {
        val uid = context.applicationInfo.uid
        val packageName = context.applicationInfo.packageName
        val manager = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    }

    /**
     * Whether the app op [permission] is granted. An op in [AppOpsManager.MODE_DEFAULT] leaves the decision to the
     * permission behind it, as the system does (usage access: `UsageStatsService` checks `PACKAGE_USAGE_STATS` then), so
     * with [fallbackPermission] the op counts as granted when that permission is (companion appendix C Q20: a device whose
     * op is default while the permission is granted showed the usage access as missing). Ops without such a permission
     * keep counting only [AppOpsManager.MODE_ALLOWED].
     *
     * zh-CN: app op [permission] 是否已授予. [AppOpsManager.MODE_DEFAULT] 表示交给其背后的权限决定, 系统也是这样判断的 (使用情况访问权限: 此时
     * `UsageStatsService` 检查 `PACKAGE_USAGE_STATS`), 因此给出 [fallbackPermission] 时, 该权限已授予即视为已授予 (companion 附录 C Q20: op 为
     * default 而权限已授予的设备曾显示为未授予). 没有对应权限的 op 仍只认 [AppOpsManager.MODE_ALLOWED].
     */
    private fun isOpPermissionGranted(context: Context, permission: Any, fallbackPermission: String? = null): Boolean = try {
        getAppOps(context).run {
            val mode = when (permission) {
                is Int -> {
                    val cIntPrim = Int::class.javaPrimitiveType
                    val cString = String::class.java
                    manager.javaClass
                        .getMethod("checkOpNoThrow", cIntPrim, cIntPrim, cString)
                        .invoke(manager, permission, uid, packageName) as Int
                }
                else -> permission.toString().let {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        manager.unsafeCheckOpNoThrow(it, uid, packageName)
                    } else {
                        manager.checkOpNoThrow(it, uid, packageName)
                    }
                }
            }
            isGranted(mode, fallbackPermission != null) {
                context.checkSelfPermission(fallbackPermission!!) == PackageManager.PERMISSION_GRANTED
            }
        }
    } catch (e: Exception) {
        e.printStackTrace().let { false }
    }

    /**
     * The decision of [isOpPermissionGranted] for an op in [mode]: allowed, or default with a [hasFallback] permission
     * that [fallbackGranted] says is granted. Pure, for JVM tests.
     * zh-CN: [isOpPermissionGranted] 对处于 [mode] 的 op 的判定: allow; 或 default 且有对应权限 ([hasFallback]) 并经 [fallbackGranted] 判定已授予. 纯函数, 供 JVM 测试.
     */
    @JvmStatic
    internal fun isGranted(mode: Int, hasFallback: Boolean, fallbackGranted: () -> Boolean): Boolean = when (mode) {
        AppOpsManager.MODE_ALLOWED -> true
        AppOpsManager.MODE_DEFAULT -> hasFallback && fallbackGranted()
        else -> false
    }

    @JvmStatic
    fun isUsageStatsPermissionGranted(context: Context) =
        isOpPermissionGranted(context, AppOpsManager.OPSTR_GET_USAGE_STATS, Manifest.permission.PACKAGE_USAGE_STATS)

    @JvmStatic
    fun isProjectMediaAccessGranted(context: Context) = try {
        AppOpsManager::class.java.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // @Const "android:project_media"
                JavaUtils.reflect(it, "OPSTR_PROJECT_MEDIA") as String
            } else {
                // @Const 46
                JavaUtils.reflect(it, "OP_PROJECT_MEDIA") as Int
            }
        }.let { isOpPermissionGranted(context, it) }
    } catch (e: Exception) {
        e.printStackTrace().let { false }
    }

}
