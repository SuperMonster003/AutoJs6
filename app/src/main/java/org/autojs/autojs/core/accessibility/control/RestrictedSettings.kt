package org.autojs.autojs.core.accessibility.control

import android.content.Context
import android.os.Build

/**
 * Whether the system may hold the accessibility switch of this app behind "restricted settings" (Android 13+,
 * docs/feedback-680/ROADMAP.md F20). Apps installed or updated from a local or downloaded file through the package
 * installer get the app op `ACCESS_RESTRICTED_SETTINGS` denied (Android 13 / 14) or are guarded by
 * EnhancedConfirmationManager (Android 15+), and the system page keeps their switch disabled until the user allows
 * restricted settings on the app info page. A normal app can read neither state (both need privileged permissions,
 * docs/feedback-680/evidence/p8-reproduce.md), so this only judges from the install source; enabling the service by
 * writing the secure setting (ADB / Shizuku / Root) is not affected.
 *
 * zh-CN: 系统是否可能用 "受限设置" 拦住本应用的无障碍开关 (Android 13 起, docs/feedback-680/ROADMAP.md F20).
 * 经软件包安装程序从本地文件或下载文件安装 / 更新的应用, 其 appop `ACCESS_RESTRICTED_SETTINGS` 被设为拒绝 (Android 13 / 14),
 * 或受 EnhancedConfirmationManager 管控 (Android 15 起), 系统页会一直禁用其开关, 直到用户在应用信息页允许受限设置.
 * 普通应用读不到这两种状态 (都需要特权权限, docs/feedback-680/evidence/p8-reproduce.md), 因此这里只按安装来源判断;
 * 通过写安全设置 (ADB / Shizuku / Root) 启用服务不受影响.
 */
object RestrictedSettings {

    /** Android 13, the first version with restricted settings. zh-CN: Android 13, 首个带受限设置的版本. */
    const val MIN_SDK = 33

    // The values of `PackageInstaller.PACKAGE_SOURCE_*` (API 33).
    // zh-CN: `PackageInstaller.PACKAGE_SOURCE_*` 的取值 (API 33).
    const val PACKAGE_SOURCE_UNSPECIFIED = 0
    const val PACKAGE_SOURCE_OTHER = 1
    const val PACKAGE_SOURCE_STORE = 2
    const val PACKAGE_SOURCE_LOCAL_FILE = 3
    const val PACKAGE_SOURCE_DOWNLOADED_FILE = 4

    enum class Verdict {

        /** Below Android 13. zh-CN: 低于 Android 13. */
        NOT_APPLICABLE,

        /** Installed by an app store, which the system exempts. zh-CN: 由应用商店安装, 系统不限制. */
        UNLIKELY,

        /**
         * The install source is unknown (adb, an installer that names no source, or unreadable). An adb update keeps a
         * restriction set by an earlier install from a file, so this is not taken as "not restricted".
         * zh-CN: 安装来源未知 (adb, 未注明来源的安装器, 或读取失败). adb 覆盖安装会保留此前从文件安装留下的限制, 所以不视为 "不受限".
         */
        POSSIBLE,

        /** Installed or updated from a local or downloaded file. zh-CN: 从本地文件或下载文件安装 / 更新. */
        LIKELY;

        val mayBeRestricted: Boolean
            get() = this == POSSIBLE || this == LIKELY
    }

    /** [packageSource] is null when it could not be read. zh-CN: 读取失败时 [packageSource] 为 null. */
    fun assess(sdkInt: Int, packageSource: Int?): Verdict = when {
        sdkInt < MIN_SDK -> Verdict.NOT_APPLICABLE
        packageSource == PACKAGE_SOURCE_STORE -> Verdict.UNLIKELY
        packageSource == PACKAGE_SOURCE_LOCAL_FILE || packageSource == PACKAGE_SOURCE_DOWNLOADED_FILE -> Verdict.LIKELY
        else -> Verdict.POSSIBLE
    }

    /** [assess] for this app on this device (a binder call). zh-CN: 针对本机上的本应用的 [assess] (一次 binder 调用). */
    fun assess(context: Context): Verdict = assess(Build.VERSION.SDK_INT, packageSourceOf(context))

    /** The install source of this app; null below Android 13 or when unreadable. zh-CN: 本应用的安装来源; 低于 Android 13 或读取失败时为 null. */
    fun packageSourceOf(context: Context): Int? = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> null
        else -> runCatching { context.packageManager.getInstallSourceInfo(context.packageName).packageSource }.getOrNull()
    }

    /**
     * The current restriction period, i.e. the last update time of this app; null when unreadable.
     * zh-CN: 当前受限期, 即本应用的最后更新时间; 读取失败时为 null.
     */
    @Suppress("DEPRECATION")
    fun periodOf(context: Context): Long? = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrNull()

    /**
     * Whether to show the guide once the user is back from the system settings page: the service is still not enabled,
     * a restriction is possible, and the guide has not been shown in this restriction period. [period] identifies the
     * period (the last update time of the package: every install or update may restrict the switch again), and
     * [shownForPeriod] is the period the guide was last shown for.
     *
     * zh-CN: 用户从系统设置页返回后是否显示引导: 服务仍未启用, 可能受限, 且本次受限期内尚未显示过. [period] 标识受限期
     * (本应用的最后更新时间: 每次安装或更新都可能重新受限), [shownForPeriod] 为上次显示时的受限期.
     */
    fun shouldGuide(verdict: Verdict, serviceEnabled: Boolean, period: Long, shownForPeriod: Long): Boolean =
        verdict.mayBeRestricted && !serviceEnabled && period != shownForPeriod

}
