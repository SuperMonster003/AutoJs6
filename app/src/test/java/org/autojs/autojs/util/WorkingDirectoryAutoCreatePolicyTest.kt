package org.autojs.autojs.util

import org.autojs.autojs.util.WorkingDirectoryAutoCreatePolicy.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkingDirectoryAutoCreatePolicyTest {

    private val storage = "/storage/emulated/0"

    private class FakeDisk(existing: Set<String> = emptySet(), private val failing: Boolean = false) {
        val directories = existing.toMutableSet()
        val created = mutableListOf<String>()
        val checked = mutableListOf<String>()

        fun isDirectory(path: String) = (path in directories).also { checked += path }

        fun mkdirs(path: String): Boolean {
            if (failing) return false
            created += path
            directories += path
            return true
        }
    }

    private fun run(path: String, disk: FakeDisk, hasPermission: Boolean = true) =
        WorkingDirectoryAutoCreatePolicy.apply(path, storage, hasPermission, disk::isDirectory, disk::mkdirs)

    @Test
    fun `missing directory inside shared storage is created with permission`() {
        val disk = FakeDisk()
        assertEquals(Outcome.CREATED, run("$storage/Scripts", disk))
        assertEquals(listOf("$storage/Scripts"), disk.created)
        // Nested user-chosen directories are created as a whole.
        val nested = FakeDisk()
        assertEquals(Outcome.CREATED, run("$storage/Projects//AutoJs6/scripts/", nested))
        assertEquals(listOf("$storage/Projects/AutoJs6/scripts"), nested.created)
    }

    @Test
    fun `paths outside shared storage are never touched`() {
        listOf(
            "/storage/1234-5678/Scripts",
            "/data/local/tmp/Scripts",
            "$storage/../1234-5678/Scripts",
            "$storage/Scripts/../../..",
            storage,
            "$storage/",
            "$storage/Scripts/..",
            "Scripts",
            "",
            "$storage" + "x/Scripts",
        ).forEach { path ->
            val disk = FakeDisk()
            assertEquals(path, Outcome.NOT_IN_SHARED_STORAGE, run(path, disk))
            assertTrue(path, disk.checked.isEmpty() && disk.created.isEmpty())
        }
    }

    @Test
    fun `existing directory is left alone even without permission`() {
        val disk = FakeDisk(setOf("$storage/Scripts"))
        assertEquals(Outcome.ALREADY_EXISTS, run("$storage/Scripts", disk, hasPermission = false))
        assertEquals(Outcome.ALREADY_EXISTS, run("$storage/./Scripts", disk))
        assertTrue(disk.created.isEmpty())
    }

    @Test
    fun `missing directory without permission is not created`() {
        val disk = FakeDisk()
        assertEquals(Outcome.NO_PERMISSION, run("$storage/Scripts", disk, hasPermission = false))
        assertTrue(disk.created.isEmpty())
    }

    @Test
    fun `failed creation is reported instead of thrown`() {
        assertEquals(Outcome.FAILED, run("$storage/Scripts", FakeDisk(failing = true)))
        val throwing = WorkingDirectoryAutoCreatePolicy.apply(
            "$storage/Scripts", storage, true,
            isDirectory = { false },
            mkdirs = { throw SecurityException("denied") },
        )
        assertEquals(Outcome.FAILED, throwing)
        // A concurrent creator wins the race: mkdirs returns false, the directory exists afterwards.
        val raced = mutableSetOf<String>()
        val outcome = WorkingDirectoryAutoCreatePolicy.apply(
            "$storage/Scripts", storage, true,
            isDirectory = { it in raced },
            mkdirs = { raced += it; false },
        )
        assertEquals(Outcome.CREATED, outcome)
    }

    @Test
    fun `normalization collapses dots and slashes without leaving the root`() {
        assertEquals("/a/c", WorkingDirectoryAutoCreatePolicy.normalize("/a/./b/../c/"))
        assertEquals("/", WorkingDirectoryAutoCreatePolicy.normalize("//"))
        assertNull(WorkingDirectoryAutoCreatePolicy.normalize("/.."))
        assertNull(WorkingDirectoryAutoCreatePolicy.normalize("relative/path"))
        assertNull(WorkingDirectoryAutoCreatePolicy.normalize("/a\u0000b"))
    }
}
