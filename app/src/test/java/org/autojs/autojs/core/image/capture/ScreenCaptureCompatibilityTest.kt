package org.autojs.autojs.core.image.capture

import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Reason
import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests of the compatibility matrix of docs/screen-capture/ROADMAP.md T3 (appendix B Q1 (a)): what a requester did not specify is
 * compatible, what it specified must equal the session, asynchronous requests and sessions are exclusive.
 * zh-CN: docs/screen-capture/ROADMAP.md T3 兼容矩阵的 JVM 测试 (附录 B Q1 (a)): 申请者未指定的项兼容, 指定的项须与会话相同, 异步申请与异步会话独占.
 */
class ScreenCaptureCompatibilityTest {

    private fun spec(orientation: Int = AUTO, width: Int = -1, height: Int = -1, scope: String? = "entire_screen", isAsync: Boolean = false) =
        Spec(orientation, width, height, scope, isAsync)

    @Test
    fun aDefaultRequestJoinsAnySharedSynchronousSession() {
        for (session in listOf(spec(), spec(PORTRAIT), spec(LANDSCAPE), spec(NONE, 720, 1280))) {
            assertNull("$session", ScreenCaptureCompatibility.check(spec(), session, shareable = true))
        }
    }

    @Test
    fun anExplicitOrientationMustBeTheModeOfTheSession() {
        assertNull(ScreenCaptureCompatibility.check(spec(LANDSCAPE), spec(LANDSCAPE), true))
        assertEquals(Reason.ORIENTATION, ScreenCaptureCompatibility.check(spec(LANDSCAPE), spec(), true))
        assertEquals(Reason.ORIENTATION, ScreenCaptureCompatibility.check(spec(PORTRAIT), spec(LANDSCAPE), true))
        assertEquals(Reason.ORIENTATION, ScreenCaptureCompatibility.check(spec(NONE, 720, 1280), spec(PORTRAIT), true))
        // An explicit auto counts as not specified. zh-CN: 显式的 auto 视为未指定.
        assertNull(ScreenCaptureCompatibility.check(spec(AUTO), spec(PORTRAIT), true))
    }

    @Test
    fun anExplicitSizeMustBeTheFrameSizeOfTheSession() {
        assertNull(ScreenCaptureCompatibility.check(spec(NONE, 720, 1280), spec(NONE, 720, 1280), true))
        assertEquals(Reason.SIZE, ScreenCaptureCompatibility.check(spec(NONE, 720, 1280), spec(NONE, 1080, 2400), true))
        // Only the mode none uses width and height, other modes ignore them. zh-CN: 只有 none 模式使用宽高, 其他模式忽略它们.
        assertFalse(spec(AUTO, 720, 1280).hasExplicitSize)
        assertTrue(spec(NONE, 720, 1280).hasExplicitSize)
        assertNull(ScreenCaptureCompatibility.check(spec(AUTO, 720, 1280), spec(LANDSCAPE), true))
    }

    @Test
    fun theCaptureScopeSettingMustNotHaveChanged() {
        assertEquals(Reason.SCOPE, ScreenCaptureCompatibility.check(spec(scope = "user_choice"), spec(scope = "entire_screen"), true))
        // Below Android 14 there is no scope on either side. zh-CN: Android 14 以下两边都没有范围.
        assertNull(ScreenCaptureCompatibility.check(spec(scope = null), spec(scope = null), true))
    }

    @Test
    fun asynchronousRequestsAndSessionsAreExclusive() {
        assertEquals(Reason.ASYNC_REQUEST, ScreenCaptureCompatibility.check(spec(isAsync = true), spec(), true))
        assertEquals(Reason.ASYNC_REQUEST, ScreenCaptureCompatibility.check(spec(isAsync = true), spec(isAsync = true), false))
        assertEquals(Reason.EXCLUSIVE_SESSION, ScreenCaptureCompatibility.check(spec(), spec(isAsync = true), false))
    }

    @Test
    fun nobodyJoinsASessionCreatedWhileSharingWasOff() {
        assertEquals(Reason.PRIVATE_SESSION, ScreenCaptureCompatibility.check(spec(), spec(), shareable = false))
    }

    @Test
    fun theReasonNamesWhatDiffers() {
        assertEquals(
            "orientation landscape differs from auto of the current session",
            ScreenCaptureCompatibility.describe(Reason.ORIENTATION, spec(LANDSCAPE), spec()),
        )
        assertEquals(
            "size 720x1280 differs from 1080x2400 of the current session",
            ScreenCaptureCompatibility.describe(Reason.SIZE, spec(NONE, 720, 1280), spec(NONE, 1080, 2400)),
        )
        assertEquals(
            "capture scope user_choice differs from entire_screen of the current session",
            ScreenCaptureCompatibility.describe(Reason.SCOPE, spec(scope = "user_choice"), spec()),
        )
        assertEquals("none 720x1280, scope entire_screen, isAsync", spec(NONE, 720, 1280, isAsync = true).toString())
    }

    private companion object {
        const val AUTO = ScreenCapturer.ORIENTATION_AUTO
        const val NONE = ScreenCapturer.ORIENTATION_NONE
        const val PORTRAIT = ScreenCapturer.ORIENTATION_PORTRAIT
        const val LANDSCAPE = ScreenCapturer.ORIENTATION_LANDSCAPE
    }
}
