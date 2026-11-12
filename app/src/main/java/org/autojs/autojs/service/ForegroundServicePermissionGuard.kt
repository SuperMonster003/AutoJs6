package org.autojs.autojs.service

import org.autojs.autojs.project.RuntimeRequiredPermissions

/**
 * Decides whether `AppForegroundService` may be started: on Android 9+ the app must request
 * `FOREGROUND_SERVICE` (and `FOREGROUND_SERVICE_SPECIAL_USE` on Android 14+, the type of the service) in its manifest,
 * otherwise `startForeground()` throws in the service and the system kills the process (issue #594).
 * Packaged apps built before 6.8.1 with a custom `permissions` list may lack them.
 *
 * Free of Android classes, so that JVM tests can drive it with a fake [Checker].
 *
 * zh-CN:
 *
 * 判断是否可以启动 `AppForegroundService`: 在 Android 9+ 上, 应用清单必须申请 `FOREGROUND_SERVICE`
 * (Android 14+ 上还须申请服务类型对应的 `FOREGROUND_SERVICE_SPECIAL_USE`), 否则服务里的 `startForeground()`
 * 抛出异常, 系统结束进程 (issue #594). 6.8.1 之前用自定义 `permissions` 打包的应用可能缺少它们.
 *
 * 不依赖 Android 类, 以便 JVM 测试用假的 [Checker] 驱动.
 */
object ForegroundServicePermissionGuard {

    private const val SDK_P = 28
    private const val SDK_UPSIDE_DOWN_CAKE = 34

    interface Checker {

        /**
         * Permissions requested by the manifest of the running app, or null when they cannot be read (the check is then skipped).
         * zh-CN: 当前应用清单申请的权限; 无法读取时返回 null (此时跳过检查).
         */
        fun requestedPermissions(): Collection<String>?

        /**
         * Called once for each refused start, with the missing permissions.
         * zh-CN: 每次拒绝启动时调用一次, 参数为缺少的权限.
         */
        fun onMissing(missing: List<String>)

    }

    @JvmStatic
    fun requiredPermissions(sdkInt: Int): List<String> = buildList {
        if (sdkInt >= SDK_P) add(RuntimeRequiredPermissions.FOREGROUND_SERVICE)
        if (sdkInt >= SDK_UPSIDE_DOWN_CAKE) add(RuntimeRequiredPermissions.FOREGROUND_SERVICE_SPECIAL_USE)
    }

    @JvmStatic
    fun missingPermissions(sdkInt: Int, requested: Collection<String>?): List<String> {
        requested ?: return emptyList()
        return requiredPermissions(sdkInt).filter { it !in requested }
    }

    /**
     * Calls [launch] only when no required permission is missing; otherwise reports them through [Checker.onMissing] and returns false.
     * zh-CN: 没有缺少必需权限时才调用 [launch]; 否则经 [Checker.onMissing] 报告并返回 false.
     */
    @JvmStatic
    fun startIfPermitted(sdkInt: Int, checker: Checker, launch: () -> Boolean): Boolean {
        val missing = missingPermissions(sdkInt, checker.requestedPermissions())
        if (missing.isNotEmpty()) {
            checker.onMissing(missing)
            return false
        }
        return launch()
    }

}
