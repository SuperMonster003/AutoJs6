package org.autojs.autojs.ui.project

import org.autojs.autojs.ui.project.BuildPrecheck.Requirement.ALL_FILES_ACCESS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** feedback-680 P10.2 (b): which build paths need all files access before a build may start. */
class BuildPrecheckTest {

    private val shared = listOf("/storage", "/sdcard", "/mnt/sdcard", "/mnt/user", "/storage/emulated/0")
    private val appOwn = listOf(
        "/storage/emulated/0/Android/data/org.autojs.autojs6",
        "/storage/emulated/0/Android/obb/org.autojs.autojs6",
        "/storage/emulated/0/Android/media/org.autojs.autojs6",
    )

    private fun missing(vararg paths: String?, granted: Boolean = false) =
        BuildPrecheck.missingRequirements(paths.toList(), shared, appOwn, granted)

    @Test
    fun projectOnSharedStorageWithoutAccessNeedsAllFilesAccess() {
        assertEquals(listOf(ALL_FILES_ACCESS), missing("/storage/emulated/0/脚本/demo", "/storage/emulated/0/脚本/demo/build"))
        assertEquals(listOf(ALL_FILES_ACCESS), missing("/sdcard/脚本/demo"))
        assertEquals(listOf(ALL_FILES_ACCESS), missing("/storage/1A2B-3C4D/projects/demo"))
    }

    @Test
    fun grantedAccessNeedsNothing() {
        assertEquals(emptyList<BuildPrecheck.Requirement>(), missing("/storage/emulated/0/脚本/demo", granted = true))
    }

    @Test
    fun outputOnSharedStorageAloneIsEnough() {
        assertEquals(
            listOf(ALL_FILES_ACCESS),
            missing("/data/user/0/org.autojs.autojs6/files/demo", "/storage/emulated/0/Download"),
        )
    }

    @Test
    fun appOwnDirectoriesAndInternalStorageNeedNothing() {
        assertEquals(
            emptyList<BuildPrecheck.Requirement>(),
            missing(
                "/data/user/0/org.autojs.autojs6/files/demo",
                "/data/user/0/org.autojs.autojs6/files/demo/build",
                "/storage/emulated/0/Android/data/org.autojs.autojs6/files/out",
            ),
        )
    }

    @Test
    fun emptyAndMissingPathsAreIgnored() {
        assertEquals(emptyList<BuildPrecheck.Requirement>(), missing(null, "", "   "))
    }

    @Test
    fun sharedStorageMatchesWholePathSegmentsOnly() {
        assertTrue(BuildPrecheck.isOnSharedStorage("/storage/emulated/0", shared, appOwn))
        assertTrue(BuildPrecheck.isOnSharedStorage("/sdcard/", shared, appOwn))
        assertFalse(BuildPrecheck.isOnSharedStorage("/sdcard0/demo", listOf("/sdcard"), emptyList()))
        assertFalse(BuildPrecheck.isOnSharedStorage("/storagebox/demo", listOf("/storage"), emptyList()))
        assertFalse(BuildPrecheck.isOnSharedStorage("/data/local/tmp/demo", shared, appOwn))
    }

    @Test
    fun anotherAppsDataDirectoryIsStillSharedStorage() {
        assertTrue(BuildPrecheck.isOnSharedStorage("/storage/emulated/0/Android/data/com.example/files", shared, appOwn))
        assertTrue(BuildPrecheck.isOnSharedStorage("/storage/emulated/0/Android/data/org.autojs.autojs6x/files", shared, appOwn))
    }

    @Test
    fun dotSegmentsAreResolvedBeforeMatching() {
        assertTrue(
            BuildPrecheck.isOnSharedStorage(
                "/storage/emulated/0/Android/data/org.autojs.autojs6/../../../脚本/demo",
                shared,
                appOwn,
            ),
        )
    }
}
