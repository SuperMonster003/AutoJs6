package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.Input
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.Kind
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.Label
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.ShizukuState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryAccessOptionStateTest {

    private fun options(
        mode: PrivilegedAccessMode? = null,
        allFiles: Boolean = false,
        shizuku: ShizukuState = ShizukuState.NOT_INSTALLED,
        root: Boolean = false,
    ) = DirectoryAccessOptionState.options(Input(mode, allFiles, shizuku, root)).associateBy { it.kind }

    @Test
    fun `four rows in the original callback order`() {
        assertEquals(
            listOf(Kind.STANDARD, Kind.ALL_FILES, Kind.SHIZUKU, Kind.ROOT),
            DirectoryAccessOptionState.options(Input(null, false, ShizukuState.GRANTED, true)).map { it.kind },
        )
    }

    @Test
    fun `without all files access standard access is current and all files is not granted`() {
        val options = options()
        assertTrue(options.getValue(Kind.STANDARD).current)
        assertEquals(listOf(Label.CURRENT), options.getValue(Kind.STANDARD).labels)
        val allFiles = options.getValue(Kind.ALL_FILES)
        assertFalse(allFiles.current)
        assertTrue(allFiles.available)
        assertEquals(listOf(Label.NOT_GRANTED), allFiles.labels)
        assertNull(allFiles.unavailableReason)
    }

    @Test
    fun `with all files access the all files row is current and granted`() {
        val options = options(allFiles = true)
        assertFalse(options.getValue(Kind.STANDARD).current)
        assertTrue(options.getValue(Kind.STANDARD).labels.isEmpty())
        assertEquals(listOf(Label.CURRENT, Label.GRANTED), options.getValue(Kind.ALL_FILES).labels)
        // A privileged mode takes over the current marker.
        val shizukuMode = options(mode = PrivilegedAccessMode.SHIZUKU, allFiles = true, shizuku = ShizukuState.GRANTED)
        assertFalse(shizukuMode.getValue(Kind.ALL_FILES).current)
        assertEquals(listOf(Label.GRANTED), shizukuMode.getValue(Kind.ALL_FILES).labels)
        assertEquals(listOf(Label.CURRENT, Label.GRANTED), shizukuMode.getValue(Kind.SHIZUKU).labels)
    }

    @Test
    fun `shizuku states`() {
        val missing = options(shizuku = ShizukuState.NOT_INSTALLED).getValue(Kind.SHIZUKU)
        assertFalse(missing.available)
        assertEquals(Label.SHIZUKU_MISSING, missing.unavailableReason)
        assertEquals(listOf(Label.SHIZUKU_MISSING), missing.labels)

        val stopped = options(shizuku = ShizukuState.NOT_RUNNING).getValue(Kind.SHIZUKU)
        assertFalse(stopped.available)
        assertEquals(Label.SHIZUKU_NOT_RUNNING, stopped.unavailableReason)

        val notGranted = options(shizuku = ShizukuState.NOT_GRANTED).getValue(Kind.SHIZUKU)
        assertTrue(notGranted.available)
        assertNull(notGranted.unavailableReason)
        assertEquals(listOf(Label.NOT_GRANTED), notGranted.labels)

        val granted = options(shizuku = ShizukuState.GRANTED).getValue(Kind.SHIZUKU)
        assertTrue(granted.available)
        assertEquals(listOf(Label.GRANTED), granted.labels)
        assertFalse(granted.current)
    }

    @Test
    fun `root available or not`() {
        val unavailable = options(root = false).getValue(Kind.ROOT)
        assertFalse(unavailable.available)
        assertEquals(Label.ROOT_UNAVAILABLE, unavailable.unavailableReason)

        val available = options(root = true).getValue(Kind.ROOT)
        assertTrue(available.available)
        assertEquals(listOf(Label.AVAILABLE), available.labels)

        // The current mode stays marked even when root disappeared meanwhile.
        val current = options(mode = PrivilegedAccessMode.ROOT, root = false).getValue(Kind.ROOT)
        assertTrue(current.current)
        assertEquals(listOf(Label.CURRENT, Label.ROOT_UNAVAILABLE), current.labels)
        assertFalse(options(mode = PrivilegedAccessMode.ROOT).getValue(Kind.STANDARD).current)
    }

    @Test
    fun `standard access is always available`() {
        ShizukuState.entries.forEach { shizuku ->
            listOf(true, false).forEach { allFiles ->
                val standard = options(allFiles = allFiles, shizuku = shizuku).getValue(Kind.STANDARD)
                assertTrue(standard.available)
                assertNull(standard.unavailableReason)
            }
        }
    }
}
