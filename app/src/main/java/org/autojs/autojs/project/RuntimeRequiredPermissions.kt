package org.autojs.autojs.project

/**
 * Permissions that every packaged app keeps whatever the `permissions` of its project, because the runtime
 * of the packaged app needs them: the "Foreground service" switch starts `AppForegroundService`
 * (type `specialUse` on Android 14+), which crashes the app on Android 9+ without them (issue #594).
 *
 * zh-CN:
 *
 * 无论项目的 `permissions` 如何, 每个打包应用都保留的权限, 因为打包应用的运行时需要它们:
 * "前台服务" 开关会启动 `AppForegroundService` (Android 14+ 上类型为 `specialUse`),
 * 缺少这些权限时应用在 Android 9+ 上崩溃 (issue #594).
 */
object RuntimeRequiredPermissions {

    const val FOREGROUND_SERVICE = "android.permission.FOREGROUND_SERVICE"
    const val FOREGROUND_SERVICE_SPECIAL_USE = "android.permission.FOREGROUND_SERVICE_SPECIAL_USE"
    const val RECEIVE_BOOT_COMPLETED = "android.permission.RECEIVE_BOOT_COMPLETED"

    @JvmField
    val PERMISSIONS: List<String> = listOf(FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE)

    @JvmStatic
    fun isRequired(permission: String?) = permission in PERMISSIONS

    /**
     * [permissions] as they are, followed by the required permissions that are missing.
     * zh-CN: 原样保留 [permissions], 再在末尾补上缺少的必需权限.
     */
    @JvmStatic
    fun withRequired(permissions: List<String>): List<String> {
        val missing = PERMISSIONS.filter { it !in permissions }
        return if (missing.isEmpty()) permissions else permissions + missing
    }

    /**
     * [withRequired], plus `RECEIVE_BOOT_COMPLETED` when the project is set to run on boot, without which the packaged app
     * never receives the boot broadcast (Q8, docs/issues/ROADMAP.md D12).
     *
     * zh-CN:
     *
     * 在 [withRequired] 的基础上, 项目设为开机运行时再补上 `RECEIVE_BOOT_COMPLETED`; 缺少它时打包应用收不到开机广播
     * (Q8, docs/issues/ROADMAP.md D12).
     */
    @JvmStatic
    fun withRequired(permissions: List<String>, runOnBoot: Boolean): List<String> {
        val required = withRequired(permissions)
        return if (!runOnBoot || RECEIVE_BOOT_COMPLETED in required) required else required + RECEIVE_BOOT_COMPLETED
    }

}
