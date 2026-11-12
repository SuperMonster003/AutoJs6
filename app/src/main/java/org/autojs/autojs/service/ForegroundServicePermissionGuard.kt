package org.autojs.autojs.service

import org.autojs.autojs.project.RuntimeRequiredPermissions

/**
 * Decides whether a foreground service may be started: on Android 9+ the app must request `FOREGROUND_SERVICE`
 * (and on Android 14+ the permission of each type the service passes to `startForeground()`, `FOREGROUND_SERVICE_SPECIAL_USE`
 * for `AppForegroundService`) in its manifest, otherwise `startForeground()` throws in the service and the system kills
 * the process (issue #594, Q8). Packaged apps built with a custom `permissions` list may lack them.
 *
 * Free of Android classes, so that JVM tests can drive it with a fake [Checker].
 *
 * zh-CN:
 *
 * 判断是否可以启动前台服务: 在 Android 9+ 上, 应用清单必须申请 `FOREGROUND_SERVICE`
 * (Android 14+ 上还须申请服务传给 `startForeground()` 的每个类型对应的权限, `AppForegroundService` 为 `FOREGROUND_SERVICE_SPECIAL_USE`),
 * 否则服务里的 `startForeground()` 抛出异常, 系统结束进程 (issue #594, Q8). 用自定义 `permissions` 打包的应用可能缺少它们.
 *
 * 不依赖 Android 类, 以便 JVM 测试用假的 [Checker] 驱动.
 */
object ForegroundServicePermissionGuard {

    private const val SDK_P = 28
    private const val SDK_UPSIDE_DOWN_CAKE = 34

    const val FOREGROUND_SERVICE_CAMERA = "android.permission.FOREGROUND_SERVICE_CAMERA"
    const val FOREGROUND_SERVICE_MICROPHONE = "android.permission.FOREGROUND_SERVICE_MICROPHONE"
    const val FOREGROUND_SERVICE_MEDIA_PROJECTION = "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"

    /**
     * Type permission of a `specialUse` service, the default of the functions below.
     * zh-CN: `specialUse` 类型服务的类型权限, 也是下列函数的默认值.
     */
    @JvmField
    val SPECIAL_USE: List<String> = listOf(RuntimeRequiredPermissions.FOREGROUND_SERVICE_SPECIAL_USE)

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

    /**
     * Manifest permissions a service passing the types of [typePermissions] to `startForeground()` needs on [sdkInt].
     * zh-CN: 在 [sdkInt] 上, 向 `startForeground()` 传入 [typePermissions] 对应类型的服务所需的清单权限.
     */
    @JvmStatic
    @JvmOverloads
    fun requiredPermissions(sdkInt: Int, typePermissions: Collection<String> = SPECIAL_USE): List<String> = buildList {
        if (sdkInt >= SDK_P) add(RuntimeRequiredPermissions.FOREGROUND_SERVICE)
        if (sdkInt >= SDK_UPSIDE_DOWN_CAKE) typePermissions.forEach { if (it !in this) add(it) }
    }

    @JvmStatic
    @JvmOverloads
    fun missingPermissions(sdkInt: Int, requested: Collection<String>?, typePermissions: Collection<String> = SPECIAL_USE): List<String> {
        requested ?: return emptyList()
        return requiredPermissions(sdkInt, typePermissions).filter { it !in requested }
    }

    /**
     * Failure reason given to scripts and callers when [subject] is not started for [missing] permissions.
     * English like the other script errors, with the full permission names so that they can be copied into `project.json`.
     *
     * zh-CN:
     *
     * 因缺少 [missing] 权限而不启动 [subject] 时, 交给脚本与调用方的失败原因.
     * 与其他脚本错误一样用英文, 并写完整权限名, 以便复制到 `project.json`.
     */
    @JvmStatic
    fun missingPermissionsMessage(subject: String, missing: List<String>): String =
        "$subject not started: the manifest of this app does not request ${missing.joinToString(", ")}. " +
            "For a packaged app, add ${if (missing.size == 1) "it" else "them"} to \"permissions\" in project.json and build the app again"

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
