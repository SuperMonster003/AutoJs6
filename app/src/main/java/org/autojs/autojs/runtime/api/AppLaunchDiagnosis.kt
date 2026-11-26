package org.autojs.autojs.runtime.api

import org.autojs.autojs6.R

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

    /**
     * A permission whose absence lets the system drop a start from the background; the log names it and where to grant it
     * (feedback-680 P25.5). zh-CN: 缺少时系统可能丢弃后台启动的权限; 日志写明缺哪一项与在哪里授予 (feedback-680 P25.5).
     */
    enum class LaunchPermission {
        /** "Display over other apps" (SYSTEM_ALERT_WINDOW) is declared but not granted. zh-CN: 已声明但未授予 "显示在其他应用上层". */
        DISPLAY_OVER_OTHER_APPS,

        /**
         * The app does not declare SYSTEM_ALERT_WINDOW (an app packed without it), so the system settings cannot grant it.
         * zh-CN: 应用没有声明 SYSTEM_ALERT_WINDOW (打包时没有勾选), 系统设置里无法授予.
         */
        DISPLAY_OVER_OTHER_APPS_NOT_DECLARED,

        /** MIUI / HyperOS "Display pop-up windows while running in the background" is denied. zh-CN: MIUI / HyperOS 未允许 "后台弹出界面". */
        MIUI_BACKGROUND_POPUP,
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
        val overlayPermissionDeclared: Boolean = true,
        val miuiBackgroundPopupDenied: Boolean = false,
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
            started && missingLaunchPermissions(facts).isNotEmpty() -> Reason.MAYBE_BLOCKED_IN_BACKGROUND
            else -> null
        }
    }

    /**
     * The permissions a start from the background lacks, in the order the log lists them. "Display over other apps" only
     * matters from Android 10 and is moot with a bound accessibility service; MIUI / HyperOS checks "background pop-up"
     * on its own, whatever the Android version and the other exemptions.
     * zh-CN: 后台启动缺少的权限, 顺序即日志里的顺序. "显示在其他应用上层" 只在 Android 10 起需要, 无障碍服务已绑定时不需要;
     * MIUI / HyperOS 另外单独检查 "后台弹出界面", 与 Android 版本和其他豁免无关.
     */
    @JvmStatic
    fun missingLaunchPermissions(facts: Facts): List<LaunchPermission> = with(facts) {
        if (!started || !isInBackground(callerImportance)) return emptyList()
        buildList {
            if (mayBeBlockedInBackground(sdkInt, callerImportance, canDrawOverlays, accessibilityServiceBound)) {
                add(if (overlayPermissionDeclared) LaunchPermission.DISPLAY_OVER_OTHER_APPS else LaunchPermission.DISPLAY_OVER_OTHER_APPS_NOT_DECLARED)
            }
            if (miuiBackgroundPopupDenied) {
                add(LaunchPermission.MIUI_BACKGROUND_POPUP)
            }
        }
    }

    /** The string naming [permission] and where to grant it. zh-CN: 写明缺少 [permission] 与授予位置的字符串. */
    @JvmStatic
    fun missingPermissionHint(permission: LaunchPermission): Int = when (permission) {
        LaunchPermission.DISPLAY_OVER_OTHER_APPS -> R.string.text_app_launch_missing_display_over_other_apps
        LaunchPermission.DISPLAY_OVER_OTHER_APPS_NOT_DECLARED -> R.string.text_app_launch_display_over_other_apps_not_declared
        LaunchPermission.MIUI_BACKGROUND_POPUP -> R.string.text_app_launch_missing_miui_background_popup
    }

    /**
     * The log line of [Reason.MAYBE_BLOCKED_IN_BACKGROUND]: the request, then each missing permission with where to grant it.
     * zh-CN: [Reason.MAYBE_BLOCKED_IN_BACKGROUND] 的日志: 先说明请求, 再逐项写出缺少的权限与授予位置.
     */
    @JvmStatic
    fun backgroundLaunchMessage(target: String, missing: List<LaunchPermission>, getString: (resId: Int, args: Array<out Any>) -> String): String {
        val request = getString(R.string.text_app_launch_may_be_blocked_in_background, arrayOf(target))
        return when {
            missing.isEmpty() -> request
            else -> missing.joinToString(separator = "; ", prefix = "$request. ") { getString(missingPermissionHint(it), emptyArray()) }
        }
    }

    @JvmStatic
    fun classifyAppName(sdkInt: Int, targetSdkVersion: Int, hasQueryAllPackages: Boolean): Reason = when {
        isVisibilityFiltered(sdkInt, targetSdkVersion, hasQueryAllPackages) -> Reason.NAME_NOT_VISIBLE
        else -> Reason.NAME_NOT_FOUND
    }

}
