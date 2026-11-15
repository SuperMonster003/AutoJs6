package org.autojs.autojs.core.virtualscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingWindowGeometryTest {

    @Test
    fun portraitDisplayKeepsItsAspectRatio() {
        // 1080x1920 at a 176dp card width -> 313dp, clamped to the maximum.
        assertEquals(
            FloatingWindowGeometry.MAX_PREVIEW_HEIGHT_DP,
            FloatingWindowGeometry.previewHeightDp(1080, 1920),
        )
        // A squarer display fits without clamping.
        assertEquals(235, FloatingWindowGeometry.previewHeightDp(1080, 1440))
    }

    @Test
    fun landscapeDisplayIsClampedToMinimum() {
        assertEquals(
            FloatingWindowGeometry.MIN_PREVIEW_HEIGHT_DP,
            FloatingWindowGeometry.previewHeightDp(2400, 1080),
        )
        // 16:9 at the 176dp card width -> 99dp: above the minimum, so not clamped.
        assertEquals(99, FloatingWindowGeometry.previewHeightDp(1920, 1080))
    }

    @Test
    fun invalidGeometryFallsBackToDefault() {
        val fallback = FloatingWindowGeometry.DEFAULT_PREVIEW_HEIGHT_DP
        assertEquals(fallback, FloatingWindowGeometry.previewHeightDp(0, 1080))
        assertEquals(fallback, FloatingWindowGeometry.previewHeightDp(1080, -1))
        assertEquals(fallback, FloatingWindowGeometry.previewHeightDp(1080, 1080, 0))
    }

    @Test
    fun cardWidthScalesTheHeight() {
        assertEquals(120, FloatingWindowGeometry.previewHeightDp(1000, 1000, 120))
        assertEquals(240, FloatingWindowGeometry.previewHeightDp(1000, 1000, 240))
    }

    @Test
    fun overlayIsVisibleOnlyWithALiveVirtualDisplay() {
        assertTrue(FloatingWindowGeometry.shouldShowOverlay(prefEnabled = true, hasLiveSession = true))
        assertFalse(FloatingWindowGeometry.shouldShowOverlay(prefEnabled = true, hasLiveSession = false))
        assertFalse(FloatingWindowGeometry.shouldShowOverlay(prefEnabled = false, hasLiveSession = true))
        assertFalse(FloatingWindowGeometry.shouldShowOverlay(prefEnabled = false, hasLiveSession = false))
    }

}
