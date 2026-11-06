package org.autojs.autojs.core.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityInfoProviderPolicyTest {

    @Test
    fun `accepts a focused event window`() {
        assertTrue(
            shouldAcceptWindowStateChange(
                eventWindowId = 7,
                eventPackage = "com.example.app",
                eventWindowFocused = true,
                activeRootWindowId = 8,
                activeRootPackage = "com.example.other",
            ),
        )
    }

    @Test
    fun `rejects an unfocused event window even when the active root matches`() {
        assertFalse(
            shouldAcceptWindowStateChange(
                eventWindowId = 7,
                eventPackage = "com.example.app",
                eventWindowFocused = false,
                activeRootWindowId = 7,
                activeRootPackage = "com.example.app",
            ),
        )
    }

    @Test
    fun `rejects a missing event window when the active root window differs`() {
        assertFalse(
            shouldAcceptWindowStateChange(
                eventWindowId = 7,
                eventPackage = "com.example.app",
                eventWindowFocused = null,
                activeRootWindowId = 8,
                activeRootPackage = "com.example.app",
            ),
        )
    }

    @Test
    fun `rejects a missing event window when the active root package differs`() {
        assertFalse(
            shouldAcceptWindowStateChange(
                eventWindowId = 7,
                eventPackage = "com.example.app",
                eventWindowFocused = null,
                activeRootWindowId = 7,
                activeRootPackage = "com.example.other",
            ),
        )
    }

    @Test
    fun `accepts a missing event window verified by the active root`() {
        assertTrue(
            shouldAcceptWindowStateChange(
                eventWindowId = 7,
                eventPackage = "com.example.app",
                eventWindowFocused = null,
                activeRootWindowId = 7,
                activeRootPackage = "com.example.app",
            ),
        )
    }

    @Test
    fun `rejects a missing event window with no package evidence`() {
        assertFalse(
            shouldAcceptWindowStateChange(
                eventWindowId = 7,
                eventPackage = null,
                eventWindowFocused = null,
                activeRootWindowId = 7,
                activeRootPackage = null,
            ),
        )
    }

    /* Focus changes of the window list (SuperMonster003/AutoJs6#585). zh-CN: 窗口列表的焦点变化. */

    private val noRootLookup: () -> String? = { error("the root package must not be looked up for a recorded window") }

    @Test
    fun `a recorded window that already is the cached component changes nothing`() {
        assertNull(
            resolveFocusedWindowComponent(
                knownPackage = "com.android.launcher",
                knownActivity = "com.android.launcher.Launcher",
                latestPackage = "com.android.launcher",
                latestActivity = "com.android.launcher.Launcher",
                rootPackage = noRootLookup,
            ),
        )
    }

    @Test
    fun `focus returning to the recorded launcher restores it without waiting for its event`() {
        assertEquals(
            "com.android.launcher" to "com.android.launcher.Launcher",
            resolveFocusedWindowComponent(
                knownPackage = "com.android.launcher",
                knownActivity = "com.android.launcher.Launcher",
                latestPackage = "com.tencent.ima",
                latestActivity = "com.tencent.ima.MainActivity",
                rootPackage = noRootLookup,
            ),
        )
    }

    @Test
    fun `focus returning to the recorded app from the recents restores its Activity`() {
        assertEquals(
            "com.tencent.ima" to "com.tencent.ima.MainActivity",
            resolveFocusedWindowComponent(
                knownPackage = "com.tencent.ima",
                knownActivity = "com.tencent.ima.MainActivity",
                latestPackage = "com.android.launcher",
                latestActivity = "android.widget.ListView",
                rootPackage = noRootLookup,
            ),
        )
    }

    @Test
    fun `a recorded window of the cached package restores its own Activity after a dialog`() {
        assertEquals(
            "com.example.app" to "com.example.app.MainActivity",
            resolveFocusedWindowComponent(
                knownPackage = "com.example.app",
                knownActivity = "com.example.app.MainActivity",
                latestPackage = "com.example.app",
                latestActivity = "android.widget.FrameLayout",
                rootPackage = noRootLookup,
            ),
        )
    }

    @Test
    fun `an unrecorded window of another package contributes its root package with an unknown Activity`() {
        assertEquals(
            "com.example.other" to "",
            resolveFocusedWindowComponent(
                knownPackage = null,
                knownActivity = null,
                latestPackage = "com.example.app",
                latestActivity = "com.example.app.MainActivity",
                rootPackage = { "com.example.other" },
            ),
        )
    }

    @Test
    fun `an unrecorded window of the cached package keeps the cached Activity`() {
        assertNull(
            resolveFocusedWindowComponent(
                knownPackage = null,
                knownActivity = null,
                latestPackage = "com.example.app",
                latestActivity = "com.example.app.MainActivity",
                rootPackage = { "com.example.app" },
            ),
        )
    }

    @Test
    fun `an unrecorded window without a root package changes nothing`() {
        assertNull(resolveFocusedWindowComponent(null, null, "com.example.app", "com.example.app.MainActivity") { null })
        assertNull(resolveFocusedWindowComponent(null, null, "com.example.app", "com.example.app.MainActivity") { "" })
    }

    @Test
    fun `known windows are kept by id, ignore the undefined id and evict the least recently used`() {
        val windows = KnownWindows(capacity = 2)
        val record = { pkg: String -> KnownWindow(pkg, "$pkg.Main", ActivityWindowIdentity(pkg, "$pkg.Main")) }
        windows.remember(-1, record("undefined"))
        assertEquals(0, windows.size)
        windows.remember(1, record("launcher"))
        windows.remember(2, record("first"))
        assertEquals("launcher", windows[1]?.packageName)
        windows.remember(3, record("second"))
        assertEquals(2, windows.size)
        assertNull(windows[2])
        assertEquals("launcher", windows[1]?.packageName)
        assertEquals("second", windows[3]?.packageName)
    }

}
