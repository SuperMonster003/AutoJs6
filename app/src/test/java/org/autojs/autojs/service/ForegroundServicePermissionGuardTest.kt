package org.autojs.autojs.service

import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.project.RuntimeRequiredPermissions.FOREGROUND_SERVICE
import org.autojs.autojs.project.RuntimeRequiredPermissions.FOREGROUND_SERVICE_SPECIAL_USE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The foreground service is not started when the manifest lacks its permissions (issue #594, docs/issues/ROADMAP.md P2.4 / T4),
 * and the required permission list keeps a user list as it is (P2.2).
 *
 * zh-CN: 清单缺少前台服务权限时不启动前台服务 (issue #594, docs/issues/ROADMAP.md P2.4 / T4); 必需权限的合并原样保留用户清单 (P2.2).
 */
class ForegroundServicePermissionGuardTest {

    private class FakeChecker(private val requested: Collection<String>?) : ForegroundServicePermissionGuard.Checker {
        val reports = mutableListOf<List<String>>()
        override fun requestedPermissions() = requested
        override fun onMissing(missing: List<String>) {
            reports += missing
        }
    }

    private class Launcher(private val result: Boolean = true) {
        var calls = 0
        fun launch(): Boolean {
            calls += 1
            return result
        }
    }

    @Test
    fun missingPermissionDoesNotStartTheService() {
        val checker = FakeChecker(listOf("android.permission.INTERNET"))
        val launcher = Launcher()
        val started = ForegroundServicePermissionGuard.startIfPermitted(31, checker, launcher::launch)
        assertFalse("start() must report false, so the switch stays off", started)
        assertEquals("startForegroundService must not be called", 0, launcher.calls)
        assertEquals("one report per refused start", listOf(listOf(FOREGROUND_SERVICE)), checker.reports)
    }

    @Test
    fun specialUseIsRequiredOnAndroid14() {
        val checker = FakeChecker(listOf(FOREGROUND_SERVICE))
        val launcher = Launcher()
        assertFalse(ForegroundServicePermissionGuard.startIfPermitted(34, checker, launcher::launch))
        assertEquals(0, launcher.calls)
        assertEquals(listOf(listOf(FOREGROUND_SERVICE_SPECIAL_USE)), checker.reports)

        val both = FakeChecker(emptyList())
        assertFalse(ForegroundServicePermissionGuard.startIfPermitted(35, both, launcher::launch))
        assertEquals(listOf(listOf(FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE)), both.reports)
        assertEquals(0, launcher.calls)
    }

    @Test
    fun completePermissionsStartAsBefore() {
        for ((sdk, requested) in listOf(31 to listOf(FOREGROUND_SERVICE), 34 to RuntimeRequiredPermissions.PERMISSIONS)) {
            for (result in listOf(true, false)) {
                val checker = FakeChecker(requested)
                val launcher = Launcher(result)
                assertEquals("sdk $sdk", result, ForegroundServicePermissionGuard.startIfPermitted(sdk, checker, launcher::launch))
                assertEquals(1, launcher.calls)
                assertTrue(checker.reports.isEmpty())
            }
        }
    }

    @Test
    fun noRequirementBeforeAndroid9OrWhenTheManifestIsUnknown() {
        assertEquals(emptyList<String>(), ForegroundServicePermissionGuard.requiredPermissions(27))
        assertEquals(listOf(FOREGROUND_SERVICE), ForegroundServicePermissionGuard.requiredPermissions(33))
        val launcher = Launcher()
        assertTrue(ForegroundServicePermissionGuard.startIfPermitted(27, FakeChecker(emptyList()), launcher::launch))
        assertTrue(ForegroundServicePermissionGuard.startIfPermitted(35, FakeChecker(null), launcher::launch))
        assertEquals(2, launcher.calls)
    }

    @Test
    fun requiredPermissionsKeepTheUserList() {
        val custom = listOf("android.permission.SYSTEM_ALERT_WINDOW", "android.permission.READ_EXTERNAL_STORAGE")
        assertEquals(custom + RuntimeRequiredPermissions.PERMISSIONS, RuntimeRequiredPermissions.withRequired(custom))
        val withOne = listOf(FOREGROUND_SERVICE_SPECIAL_USE, "android.permission.INTERNET")
        assertEquals(withOne + FOREGROUND_SERVICE, RuntimeRequiredPermissions.withRequired(withOne))
        val complete = listOf("android.permission.INTERNET", FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE)
        assertTrue("an unchanged list is returned as it is", complete === RuntimeRequiredPermissions.withRequired(complete))
        assertEquals(RuntimeRequiredPermissions.PERMISSIONS, RuntimeRequiredPermissions.withRequired(emptyList()))
    }

}
