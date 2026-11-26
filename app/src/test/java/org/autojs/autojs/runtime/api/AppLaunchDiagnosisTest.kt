package org.autojs.autojs.runtime.api

import org.autojs.autojs.runtime.api.AppLaunchDiagnosis.Facts
import org.autojs.autojs.runtime.api.AppLaunchDiagnosis.LaunchPermission
import org.autojs.autojs.runtime.api.AppLaunchDiagnosis.Reason
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Failure reasons of the app.launch family (feedback-680 P16.2).
 * zh-CN: app.launch 系列的失败原因判定 (feedback-680 P16.2).
 */
class AppLaunchDiagnosisTest {

    private val importanceCached = 400
    private val importanceForegroundService = 125

    private fun facts(
        sdkInt: Int = 33,
        targetSdkVersion: Int = 37,
        hasQueryAllPackages: Boolean = false,
        packageFound: Boolean = true,
        launchIntentFound: Boolean = true,
        startError: Throwable? = null,
        started: Boolean = false,
        callerImportance: Int = AppLaunchDiagnosis.IMPORTANCE_FOREGROUND,
        canDrawOverlays: Boolean = false,
        accessibilityServiceBound: Boolean = false,
        overlayPermissionDeclared: Boolean = true,
        miuiBackgroundPopupDenied: Boolean = false,
    ) = Facts(
        sdkInt, targetSdkVersion, hasQueryAllPackages, packageFound, launchIntentFound,
        startError, started, callerImportance, canDrawOverlays, accessibilityServiceBound,
        overlayPermissionDeclared, miuiBackgroundPopupDenied,
    )

    /** Resolves a string as "<resource name>(<args>)", so that a test can see which strings a message is built from. */
    private fun fakeString(resId: Int, args: Array<out Any>): String {
        val name = R.string::class.java.fields.first { it.getInt(null) == resId }.name
        return "$name(${args.joinToString()})"
    }

    private fun backgroundStart(
        sdkInt: Int = 33,
        canDrawOverlays: Boolean = false,
        accessibilityServiceBound: Boolean = false,
        overlayPermissionDeclared: Boolean = true,
        miuiBackgroundPopupDenied: Boolean = false,
        callerImportance: Int = importanceCached,
    ) = facts(
        sdkInt = sdkInt, started = true, callerImportance = callerImportance, canDrawOverlays = canDrawOverlays,
        accessibilityServiceBound = accessibilityServiceBound, overlayPermissionDeclared = overlayPermissionDeclared,
        miuiBackgroundPopupDenied = miuiBackgroundPopupDenied,
    )

    @Test
    fun missingPackageUnderVisibilityFilteringIsNotVisible() {
        assertEquals(Reason.NOT_VISIBLE, AppLaunchDiagnosis.classify(facts(packageFound = false, launchIntentFound = false)))
    }

    @Test
    fun missingPackageWithQueryAllPackagesIsNotInstalled() {
        assertEquals(Reason.NOT_INSTALLED, AppLaunchDiagnosis.classify(facts(hasQueryAllPackages = true, packageFound = false, launchIntentFound = false)))
    }

    @Test
    fun missingPackageBeforeAndroid11IsNotInstalled() {
        assertEquals(Reason.NOT_INSTALLED, AppLaunchDiagnosis.classify(facts(sdkInt = 29, packageFound = false, launchIntentFound = false)))
    }

    @Test
    fun missingPackageWithOldTargetIsNotInstalled() {
        assertEquals(Reason.NOT_INSTALLED, AppLaunchDiagnosis.classify(facts(targetSdkVersion = 29, packageFound = false, launchIntentFound = false)))
    }

    @Test
    fun visiblePackageWithoutLaunchIntentHasNoLaunchEntry() {
        assertEquals(Reason.NO_LAUNCH_ENTRY, AppLaunchDiagnosis.classify(facts(launchIntentFound = false)))
        assertEquals(Reason.NO_LAUNCH_ENTRY, AppLaunchDiagnosis.classify(facts(sdkInt = 29, launchIntentFound = false)))
    }

    @Test
    fun startErrorIsRejected() {
        assertEquals(Reason.START_REJECTED, AppLaunchDiagnosis.classify(facts(startError = SecurityException("denied"))))
    }

    @Test
    fun foregroundStartIsFine() {
        assertNull(AppLaunchDiagnosis.classify(facts(started = true)))
        assertNull(AppLaunchDiagnosis.classify(facts(started = true, callerImportance = AppLaunchDiagnosis.IMPORTANCE_VISIBLE)))
    }

    @Test
    fun backgroundStartWithoutExemptionMayBeBlocked() {
        assertEquals(Reason.MAYBE_BLOCKED_IN_BACKGROUND, AppLaunchDiagnosis.classify(facts(started = true, callerImportance = importanceCached)))
    }

    @Test
    fun foregroundServiceDoesNotExemptBackgroundStarts() {
        assertEquals(Reason.MAYBE_BLOCKED_IN_BACKGROUND, AppLaunchDiagnosis.classify(facts(started = true, callerImportance = importanceForegroundService)))
    }

    @Test
    fun overlayPermissionOrAccessibilityServiceExemptBackgroundStarts() {
        assertNull(AppLaunchDiagnosis.classify(facts(started = true, callerImportance = importanceCached, canDrawOverlays = true)))
        assertNull(AppLaunchDiagnosis.classify(facts(started = true, callerImportance = importanceCached, accessibilityServiceBound = true)))
    }

    @Test
    fun backgroundStartsBeforeAndroid10AreNotRestricted() {
        assertNull(AppLaunchDiagnosis.classify(facts(sdkInt = 28, started = true, callerImportance = importanceCached)))
    }

    @Test
    fun missingOverlayPermissionIsNamedWithWhereToGrantIt() {
        val facts = backgroundStart()
        assertEquals(Reason.MAYBE_BLOCKED_IN_BACKGROUND, AppLaunchDiagnosis.classify(facts))
        assertEquals(listOf(LaunchPermission.DISPLAY_OVER_OTHER_APPS), AppLaunchDiagnosis.missingLaunchPermissions(facts))
        assertEquals(
            "text_app_launch_may_be_blocked_in_background(org.example). text_app_launch_missing_display_over_other_apps()",
            AppLaunchDiagnosis.backgroundLaunchMessage("org.example", AppLaunchDiagnosis.missingLaunchPermissions(facts), ::fakeString),
        )
    }

    @Test
    fun overlayPermissionLeftOutOfThePackedManifestPointsToTheBuildPage() {
        // A packed app without SYSTEM_ALERT_WINDOW cannot be granted it in the system settings.
        // zh-CN: 打包时没有勾选 SYSTEM_ALERT_WINDOW 的应用, 系统设置里无法授予这项权限.
        val facts = backgroundStart(overlayPermissionDeclared = false)
        assertEquals(listOf(LaunchPermission.DISPLAY_OVER_OTHER_APPS_NOT_DECLARED), AppLaunchDiagnosis.missingLaunchPermissions(facts))
        assertEquals(
            "text_app_launch_may_be_blocked_in_background(org.example). text_app_launch_display_over_other_apps_not_declared()",
            AppLaunchDiagnosis.backgroundLaunchMessage("org.example", AppLaunchDiagnosis.missingLaunchPermissions(facts), ::fakeString),
        )
    }

    @Test
    fun miuiBackgroundPopupIsNamedEvenWithTheOverlayPermissionGranted() {
        // MIUI / HyperOS checks "background pop-up" on its own; before P25.5 such a start logged nothing.
        // zh-CN: MIUI / HyperOS 单独检查 "后台弹出界面"; P25.5 之前这种情况什么都不记录.
        val facts = backgroundStart(canDrawOverlays = true, miuiBackgroundPopupDenied = true)
        assertEquals(Reason.MAYBE_BLOCKED_IN_BACKGROUND, AppLaunchDiagnosis.classify(facts))
        assertEquals(listOf(LaunchPermission.MIUI_BACKGROUND_POPUP), AppLaunchDiagnosis.missingLaunchPermissions(facts))
        assertEquals(
            "text_app_launch_may_be_blocked_in_background(org.example). text_app_launch_missing_miui_background_popup()",
            AppLaunchDiagnosis.backgroundLaunchMessage("org.example", AppLaunchDiagnosis.missingLaunchPermissions(facts), ::fakeString),
        )
        val withAccessibility = backgroundStart(accessibilityServiceBound = true, miuiBackgroundPopupDenied = true)
        assertEquals(listOf(LaunchPermission.MIUI_BACKGROUND_POPUP), AppLaunchDiagnosis.missingLaunchPermissions(withAccessibility))
    }

    @Test
    fun bothMissingPermissionsAreListedOverlayFirst() {
        val facts = backgroundStart(miuiBackgroundPopupDenied = true)
        assertEquals(
            listOf(LaunchPermission.DISPLAY_OVER_OTHER_APPS, LaunchPermission.MIUI_BACKGROUND_POPUP),
            AppLaunchDiagnosis.missingLaunchPermissions(facts),
        )
        assertEquals(
            "text_app_launch_may_be_blocked_in_background(org.example). " +
                    "text_app_launch_missing_display_over_other_apps(); text_app_launch_missing_miui_background_popup()",
            AppLaunchDiagnosis.backgroundLaunchMessage("org.example", AppLaunchDiagnosis.missingLaunchPermissions(facts), ::fakeString),
        )
    }

    @Test
    fun miuiBackgroundPopupAlsoMattersBeforeAndroid10() {
        val facts = backgroundStart(sdkInt = 28, miuiBackgroundPopupDenied = true)
        assertEquals(Reason.MAYBE_BLOCKED_IN_BACKGROUND, AppLaunchDiagnosis.classify(facts))
        assertEquals(listOf(LaunchPermission.MIUI_BACKGROUND_POPUP), AppLaunchDiagnosis.missingLaunchPermissions(facts))
    }

    @Test
    fun grantedPermissionsOrAForegroundCallerReportNothing() {
        assertTrue(AppLaunchDiagnosis.missingLaunchPermissions(backgroundStart(canDrawOverlays = true)).isEmpty())
        assertNull(AppLaunchDiagnosis.classify(backgroundStart(canDrawOverlays = true)))
        val foreground = backgroundStart(miuiBackgroundPopupDenied = true, callerImportance = AppLaunchDiagnosis.IMPORTANCE_FOREGROUND)
        assertTrue(AppLaunchDiagnosis.missingLaunchPermissions(foreground).isEmpty())
        assertNull(AppLaunchDiagnosis.classify(foreground))
        // Not started (a failure has its own reason): no permission is blamed.
        // zh-CN: 没有启动 (失败有自己的原因) 时不归咎于权限.
        assertTrue(AppLaunchDiagnosis.missingLaunchPermissions(facts(callerImportance = importanceCached, miuiBackgroundPopupDenied = true)).isEmpty())
    }

    @Test
    fun eachMissingPermissionHasItsOwnHint() {
        val hints = LaunchPermission.entries.map { AppLaunchDiagnosis.missingPermissionHint(it) }
        assertEquals(LaunchPermission.entries.size, hints.toSet().size)
        assertEquals(
            "text_app_launch_may_be_blocked_in_background(org.example)",
            AppLaunchDiagnosis.backgroundLaunchMessage("org.example", emptyList(), ::fakeString),
        )
    }

    @Test
    fun notStartedWithoutErrorReportsNothing() {
        // A call that never reached startActivity with no error has nothing to report.
        // zh-CN: 没调用 startActivity 也没有异常时, 不报告任何原因.
        assertNull(AppLaunchDiagnosis.classify(facts()))
    }

    @Test
    fun appNameLookupFollowsVisibilityFiltering() {
        assertEquals(Reason.NAME_NOT_VISIBLE, AppLaunchDiagnosis.classifyAppName(33, 37, false))
        assertEquals(Reason.NAME_NOT_FOUND, AppLaunchDiagnosis.classifyAppName(33, 37, true))
        assertEquals(Reason.NAME_NOT_FOUND, AppLaunchDiagnosis.classifyAppName(29, 37, false))
    }

    @Test
    fun visibilityFilteringNeedsAndroid11AndTarget30() {
        assertTrue(AppLaunchDiagnosis.isVisibilityFiltered(30, 30, false))
        assertFalse(AppLaunchDiagnosis.isVisibilityFiltered(30, 29, false))
        assertFalse(AppLaunchDiagnosis.isVisibilityFiltered(29, 37, false))
        assertFalse(AppLaunchDiagnosis.isVisibilityFiltered(35, 37, true))
    }

}
