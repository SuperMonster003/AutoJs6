package org.autojs.autojs.core.plugin.pdf

import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Foreground decision of the viewer launch and the token gate of viewer events (3-Paper PDF roadmap P1.2, D21).
 * zh-CN: 查看器启动的前台判断与查看器事件的令牌闸门 (3-Paper PDF 路线图 P1.2, D21).
 */
class PdfViewerLauncherTest {

    @Test
    fun theHostLaunchesWhenVisibleBelowAndroid10OrWithTheOverlayPermission() {
        // Android 10+ in the background without the overlay permission is the only blocked case. zh-CN: 只有 Android 10+ 后台且无悬浮窗权限时被阻止.
        assertFalse(PdfViewerLauncher.canLaunch(hostVisible = false, sdkInt = 29, canDrawOverlays = false))
        assertFalse(PdfViewerLauncher.canLaunch(hostVisible = false, sdkInt = 36, canDrawOverlays = false))
        assertTrue(PdfViewerLauncher.canLaunch(hostVisible = true, sdkInt = 36, canDrawOverlays = false))
        assertTrue(PdfViewerLauncher.canLaunch(hostVisible = false, sdkInt = 36, canDrawOverlays = true))
        assertTrue(PdfViewerLauncher.canLaunch(hostVisible = false, sdkInt = 28, canDrawOverlays = false))
        assertTrue(PdfViewerLauncher.canLaunch(hostVisible = false, sdkInt = 24, canDrawOverlays = false))
        assertTrue(PdfViewerLauncher.canLaunch(hostVisible = true, sdkInt = 24, canDrawOverlays = true))
    }

    @Test
    fun aBlockedLaunchIsUiRequiresForeground() {
        val error = PdfViewerLauncher.foregroundRequired()
        assertEquals(PdfErrorCodes.UI_REQUIRES_FOREGROUND, error.code)
        assertTrue(error.error.message.contains("foreground"))
    }

    @Test
    fun eventsBeforeTheTokenIsKnownAreDropped() {
        val gate = PdfViewerGate()
        assertFalse(gate.accepts("t1"))
        assertFalse(gate.accepts(null))
        gate.bind("t1")
        assertTrue(gate.accepts("t1"))
    }

    @Test
    fun eventsOfAnotherSessionAreDropped() {
        val gate = PdfViewerGate()
        gate.bind("t1")
        assertFalse(gate.accepts("t2"))
        assertFalse(gate.accepts(null))
        assertFalse(gate.accepts(""))
    }

    @Test
    fun theGateClosesOnceAndThenDropsEverything() {
        val gate = PdfViewerGate()
        gate.bind("t1")
        assertFalse(gate.isClosed)
        assertTrue(gate.close())
        assertFalse(gate.close())
        assertTrue(gate.isClosed)
        assertFalse(gate.accepts("t1"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aBlankTokenIsRejected() {
        PdfViewerGate().bind("  ")
    }
}
