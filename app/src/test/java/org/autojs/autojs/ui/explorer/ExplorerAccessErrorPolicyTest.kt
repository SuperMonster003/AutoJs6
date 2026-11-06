package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerAccessErrorPolicy.Action
import org.autojs.autojs.ui.explorer.ExplorerAccessErrorPolicy.Failure
import org.autojs.autojs.ui.explorer.ExplorerAccessErrorPolicy.Input
import org.autojs.autojs.ui.explorer.ExplorerAccessErrorPolicy.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerAccessErrorPolicyTest {

    private fun panel(
        failure: Failure = Failure.NOT_FOUND,
        workingDirectory: Boolean = true,
        permission: Boolean = false,
        restricted: Boolean = false,
        api: Int = 35,
    ) = ExplorerAccessErrorPolicy.resolve(Input(failure, workingDirectory, permission, restricted, api))

    @Test
    fun `missing working directory without permission asks for the permission`() {
        val panel = panel()
        assertEquals(State.PERMISSION_REQUIRED, panel.state)
        assertEquals(Action.GRANT_PERMISSION, panel.primary)
        assertEquals(Action.ACCESS_OPTIONS, panel.secondary)
        assertFalse(panel.legacyStoragePermission)
        // An unreadable working directory without permission is the same case on Android 11+.
        assertEquals(State.PERMISSION_REQUIRED, panel(failure = Failure.ACCESS_DENIED).state)
        assertEquals(State.PERMISSION_REQUIRED, panel(failure = Failure.READ_FAILED).state)
    }

    @Test
    fun `android 10 and below name the legacy storage permission`() {
        val panel = panel(api = 29)
        assertEquals(State.PERMISSION_REQUIRED, panel.state)
        assertTrue(panel.legacyStoragePermission)
        assertFalse(panel(api = 30).legacyStoragePermission)
    }

    @Test
    fun `other directories never ask for the permission`() {
        val missing = panel(workingDirectory = false)
        assertEquals(State.MISSING, missing.state)
        assertEquals(Action.REFRESH, missing.primary)
        assertEquals(Action.ACCESS_OPTIONS, missing.secondary)
        assertEquals(State.FAILED, panel(workingDirectory = false, failure = Failure.ACCESS_DENIED).state)
    }

    @Test
    fun `working directory with permission falls back to the existing panels`() {
        assertEquals(State.MISSING, panel(permission = true).state)
        val failed = panel(permission = true, failure = Failure.ACCESS_DENIED)
        assertEquals(State.FAILED, failed.state)
        assertEquals(Action.ACCESS_OPTIONS, failed.primary)
        assertEquals(Action.REFRESH, failed.secondary)
        assertFalse(failed.restrictedHint)
    }

    @Test
    fun `a file in place of the directory or an unknown error is a failure`() {
        assertEquals(State.FAILED, panel(failure = Failure.NOT_DIRECTORY).state)
        val other = panel(failure = Failure.OTHER)
        assertEquals(State.FAILED, other.state)
        assertTrue(other.showErrorDetail)
        assertFalse(panel(failure = Failure.ACCESS_DENIED, workingDirectory = false).showErrorDetail)
    }

    @Test
    fun `restricted android data paths get the hint instead of the permission button`() {
        val restricted = panel(failure = Failure.ACCESS_DENIED, workingDirectory = true, restricted = true)
        assertEquals(State.FAILED, restricted.state)
        assertTrue(restricted.restrictedHint)
        // Android 10 and below have no such restriction; the legacy permission applies.
        assertEquals(State.PERMISSION_REQUIRED, panel(failure = Failure.ACCESS_DENIED, restricted = true, api = 29).state)
        assertFalse(panel(failure = Failure.ACCESS_DENIED, workingDirectory = false, restricted = true, api = 29).restrictedHint)
        // A missing restricted directory stays a missing directory.
        assertEquals(State.MISSING, panel(workingDirectory = false, restricted = true).state)
    }

    @Test
    fun `silent creation only for a missing working directory with permission and once`() {
        assertTrue(ExplorerAccessErrorPolicy.shouldCreateSilently(Failure.NOT_FOUND, true, true, false))
        assertFalse(ExplorerAccessErrorPolicy.shouldCreateSilently(Failure.NOT_FOUND, true, true, alreadyAttempted = true))
        assertFalse(ExplorerAccessErrorPolicy.shouldCreateSilently(Failure.NOT_FOUND, true, false, false))
        assertFalse(ExplorerAccessErrorPolicy.shouldCreateSilently(Failure.NOT_FOUND, false, true, false))
        assertFalse(ExplorerAccessErrorPolicy.shouldCreateSilently(Failure.ACCESS_DENIED, true, true, false))
        assertFalse(ExplorerAccessErrorPolicy.shouldCreateSilently(Failure.NOT_DIRECTORY, true, true, false))
    }
}
