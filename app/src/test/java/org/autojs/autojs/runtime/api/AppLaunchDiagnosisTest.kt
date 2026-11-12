package org.autojs.autojs.runtime.api

import org.autojs.autojs.runtime.api.AppLaunchDiagnosis.Facts
import org.autojs.autojs.runtime.api.AppLaunchDiagnosis.Reason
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
    ) = Facts(
        sdkInt, targetSdkVersion, hasQueryAllPackages, packageFound, launchIntentFound,
        startError, started, callerImportance, canDrawOverlays, accessibilityServiceBound,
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
