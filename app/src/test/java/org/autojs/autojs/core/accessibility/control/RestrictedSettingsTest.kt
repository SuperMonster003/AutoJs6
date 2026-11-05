package org.autojs.autojs.core.accessibility.control

import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestrictedSettingsTest {

    @Test
    fun belowAndroid13NothingIsRestricted() {
        assertEquals(Verdict.NOT_APPLICABLE, RestrictedSettings.assess(32, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertEquals(Verdict.NOT_APPLICABLE, RestrictedSettings.assess(24, null))
        assertFalse(Verdict.NOT_APPLICABLE.mayBeRestricted)
    }

    @Test
    fun storeInstallsAreExempt() {
        assertEquals(Verdict.UNLIKELY, RestrictedSettings.assess(33, RestrictedSettings.PACKAGE_SOURCE_STORE))
        assertEquals(Verdict.UNLIKELY, RestrictedSettings.assess(37, RestrictedSettings.PACKAGE_SOURCE_STORE))
        assertFalse(Verdict.UNLIKELY.mayBeRestricted)
    }

    @Test
    fun fileInstallsAreLikelyRestricted() {
        assertEquals(Verdict.LIKELY, RestrictedSettings.assess(33, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertEquals(Verdict.LIKELY, RestrictedSettings.assess(36, RestrictedSettings.PACKAGE_SOURCE_DOWNLOADED_FILE))
        assertTrue(Verdict.LIKELY.mayBeRestricted)
    }

    // adb install -r over a restricted sideload gives source 0 (API 33) or 1 (API 36) and keeps the restriction (p8-reproduce.md).
    @Test
    fun unknownSourcesMayStillBeRestricted() {
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(33, RestrictedSettings.PACKAGE_SOURCE_UNSPECIFIED))
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(36, RestrictedSettings.PACKAGE_SOURCE_OTHER))
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(36, null))
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(36, 99))
        assertTrue(Verdict.POSSIBLE.mayBeRestricted)
    }

    @Test
    fun guideShowsOncePerPeriodWhileTheServiceIsOff() {
        val period = 1_762_339_421_000L
        assertTrue(RestrictedSettings.shouldGuide(Verdict.LIKELY, serviceEnabled = false, period = period, shownForPeriod = -1L))
        assertTrue(RestrictedSettings.shouldGuide(Verdict.POSSIBLE, serviceEnabled = false, period = period, shownForPeriod = period - 1))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.LIKELY, serviceEnabled = false, period = period, shownForPeriod = period))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.LIKELY, serviceEnabled = true, period = period, shownForPeriod = -1L))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.UNLIKELY, serviceEnabled = false, period = period, shownForPeriod = -1L))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.NOT_APPLICABLE, serviceEnabled = false, period = period, shownForPeriod = -1L))
    }

}
