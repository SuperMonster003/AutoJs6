package org.autojs.autojs.runtime.api

/**
 * Why an `app.launch` family call did not, or may not, bring the target app up (feedback-680 P16.2).
 * The return values of those calls stay as they were; the reason only goes to the log.
 * zh-CN: app.launch 系列没能 (或可能没能) 拉起目标应用的原因 (feedback-680 P16.2). 返回值保持原样, 原因只写进日志.
 */
object AppLaunchDiagnosis {

    // Values of ActivityManager.RunningAppProcessInfo.IMPORTANCE_*, copied so that the JVM tests need no framework.
    // zh-CN: 照抄 ActivityManager.RunningAppProcessInfo.IMPORTANCE_* 的值, JVM 单测不依赖框架.
    const val IMPORTANCE_FOREGROUND = 100
    const val IMPORTANCE_VISIBLE = 200

    private const val SDK_Q = 29
    private const val SDK_R = 30

    enum class Reason {
        /** The package is not installed (or disabled) and package visibility filtering does not apply. zh-CN: 未安装 (或已停用), 且不受包可见性过滤. */
        NOT_INSTALLED,

        /** The package was not found while Android 11+ package visibility filtering applies. zh-CN: 受 Android 11+ 包可见性过滤时找不到该包. */
        NOT_VISIBLE,

        /** The package is visible but has no launcher entry. zh-CN: 包可见但没有桌面入口. */
        NO_LAUNCH_ENTRY,

        /** `startActivity` threw. zh-CN: startActivity 抛出异常. */
        START_REJECTED,

        /** `startActivity` returned while the caller sat in the background without an exemption, so Android 10+ may drop it silently. zh-CN: 调用方在后台且不在豁免之列, Android 10+ 可能静默丢弃. */
        MAYBE_BLOCKED_IN_BACKGROUND,

        /** No app carries the label passed to `launchApp`, and package visibility filtering does not apply. zh-CN: 没有应用叫这个名称, 且不受包可见性过滤. */
        NAME_NOT_FOUND,

        /** No visible app carries the label while package visibility filtering applies. zh-CN: 受包可见性过滤时, 可见的应用里没有这个名称. */
        NAME_NOT_VISIBLE,
    }

    data class Facts(
        val sdkInt: Int,
        val targetSdkVersion: Int,
        val hasQueryAllPackages: Boolean,
        val packageFound: Boolean,
        val launchIntentFound: Boolean,
        val startError: Throwable? = null,
        val started: Boolean = false,
        val callerImportance: Int = IMPORTANCE_FOREGROUND,
        val canDrawOverlays: Boolean = false,
        val accessibilityServiceBound: Boolean = false,
    )

    /**
     * Android 11+ hides other packages from an app that targets 30+ unless its manifest asks for them.
     * zh-CN: Android 11+ 上, targetSdk >= 30 的应用默认看不到清单里没有声明的其他包.
     */
    @JvmStatic
    fun isVisibilityFiltered(sdkInt: Int, targetSdkVersion: Int, hasQueryAllPackages: Boolean) =
        sdkInt >= SDK_R && targetSdkVersion >= SDK_R && !hasQueryAllPackages

    /**
     * Background activity starts are restricted from Android 10. A visible window, a granted overlay permission
     * and a bound accessibility service exempt the caller; a foreground service does not.
     * zh-CN: Android 10 起限制后台启动界面. 有可见窗口, 已授予悬浮窗权限, 无障碍服务已绑定时豁免; 前台服务不豁免.
     */
    @JvmStatic
    fun isInBackground(callerImportance: Int) =
        callerImportance != IMPORTANCE_FOREGROUND && callerImportance != IMPORTANCE_VISIBLE

    @JvmStatic
    fun mayBeBlockedInBackground(sdkInt: Int, callerImportance: Int, canDrawOverlays: Boolean, accessibilityServiceBound: Boolean) =
        sdkInt >= SDK_Q && isInBackground(callerImportance) && !canDrawOverlays && !accessibilityServiceBound

    @JvmStatic
    fun classify(facts: Facts): Reason? = with(facts) {
        when {
            !packageFound -> when {
                isVisibilityFiltered(sdkInt, targetSdkVersion, hasQueryAllPackages) -> Reason.NOT_VISIBLE
                else -> Reason.NOT_INSTALLED
            }
            !launchIntentFound -> Reason.NO_LAUNCH_ENTRY
            startError != null -> Reason.START_REJECTED
            started && mayBeBlockedInBackground(sdkInt, callerImportance, canDrawOverlays, accessibilityServiceBound) -> {
                Reason.MAYBE_BLOCKED_IN_BACKGROUND
            }
            else -> null
        }
    }

    @JvmStatic
    fun classifyAppName(sdkInt: Int, targetSdkVersion: Int, hasQueryAllPackages: Boolean): Reason = when {
        isVisibilityFiltered(sdkInt, targetSdkVersion, hasQueryAllPackages) -> Reason.NAME_NOT_VISIBLE
        else -> Reason.NAME_NOT_FOUND
    }

}
