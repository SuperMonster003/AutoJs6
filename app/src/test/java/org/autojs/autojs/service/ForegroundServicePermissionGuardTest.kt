package org.autojs.autojs.service

import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.project.RuntimeRequiredPermissions.FOREGROUND_SERVICE
import org.autojs.autojs.project.RuntimeRequiredPermissions.FOREGROUND_SERVICE_SPECIAL_USE
import org.autojs.autojs.project.RuntimeRequiredPermissions.RECEIVE_BOOT_COMPLETED
import org.autojs.autojs.service.ForegroundServicePermissionGuard.FOREGROUND_SERVICE_CAMERA
import org.autojs.autojs.service.ForegroundServicePermissionGuard.FOREGROUND_SERVICE_MEDIA_PROJECTION
import org.autojs.autojs.service.ForegroundServicePermissionGuard.FOREGROUND_SERVICE_MICROPHONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The foreground service is not started when the manifest lacks its permissions (issue #594, docs/issues/ROADMAP.md P2.4 / T4),
 * and the required permission list keeps a user list as it is (P2.2). The other foreground services check the permissions
 * of their own types on Android 14+ and name the missing ones in the failure reason (Q8, P7.5), and a project set to run on boot
 * keeps `RECEIVE_BOOT_COMPLETED` (D12).
 *
 * zh-CN: 清单缺少前台服务权限时不启动前台服务 (issue #594, docs/issues/ROADMAP.md P2.4 / T4); 必需权限的合并原样保留用户清单 (P2.2).
 * 其他前台服务在 Android 14+ 上检查各自类型的权限, 并在失败原因里写出所缺权限 (Q8, P7.5); 设为开机运行的项目保留 `RECEIVE_BOOT_COMPLETED` (D12).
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

    @Test
    fun typePermissionsAreRequiredFromAndroid14() {
        val media = listOf(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE)
        assertEquals(emptyList<String>(), ForegroundServicePermissionGuard.requiredPermissions(27, media))
        assertEquals(listOf(FOREGROUND_SERVICE), ForegroundServicePermissionGuard.requiredPermissions(33, media))
        assertEquals(listOf(FOREGROUND_SERVICE) + media, ForegroundServicePermissionGuard.requiredPermissions(34, media))
        assertEquals(listOf(FOREGROUND_SERVICE), ForegroundServicePermissionGuard.requiredPermissions(35, emptyList()))
        assertEquals(
            "each permission once",
            listOf(FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROJECTION),
            ForegroundServicePermissionGuard.requiredPermissions(34, listOf(FOREGROUND_SERVICE_MEDIA_PROJECTION, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROJECTION)),
        )
        // Calls without types keep the specialUse requirement of AppForegroundService.
        // zh-CN: 不传类型的调用保持 AppForegroundService 的 specialUse 要求.
        assertEquals(listOf(FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE), ForegroundServicePermissionGuard.requiredPermissions(34))
        assertEquals(ForegroundServicePermissionGuard.requiredPermissions(34, ForegroundServicePermissionGuard.SPECIAL_USE), ForegroundServicePermissionGuard.requiredPermissions(34))
    }

    @Test
    fun missingTypePermissionsAreListed() {
        val camera = listOf(FOREGROUND_SERVICE_CAMERA)
        val both = listOf(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE)
        assertEquals(listOf(FOREGROUND_SERVICE_MICROPHONE), ForegroundServicePermissionGuard.missingPermissions(34, listOf(FOREGROUND_SERVICE) + camera, both))
        assertEquals(both, ForegroundServicePermissionGuard.missingPermissions(35, listOf(FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE), both))
        assertEquals(emptyList<String>(), ForegroundServicePermissionGuard.missingPermissions(33, listOf(FOREGROUND_SERVICE), both))
        assertEquals(listOf(FOREGROUND_SERVICE), ForegroundServicePermissionGuard.missingPermissions(31, emptyList(), both))
        assertEquals("unknown manifest", emptyList<String>(), ForegroundServicePermissionGuard.missingPermissions(35, null, both))
        val projection = listOf(FOREGROUND_SERVICE_MEDIA_PROJECTION)
        assertEquals(projection, ForegroundServicePermissionGuard.missingPermissions(34, RuntimeRequiredPermissions.PERMISSIONS, projection))
        assertEquals(emptyList<String>(), ForegroundServicePermissionGuard.missingPermissions(34, listOf(FOREGROUND_SERVICE) + projection, projection))
    }

    @Test
    fun failureReasonNamesTheMissingPermissions() {
        val one = ForegroundServicePermissionGuard.missingPermissionsMessage("Screen capture foreground service", listOf(FOREGROUND_SERVICE_MEDIA_PROJECTION))
        assertTrue(one, one.startsWith("Screen capture foreground service not started: "))
        assertTrue(one, one.contains("does not request $FOREGROUND_SERVICE_MEDIA_PROJECTION."))
        assertTrue(one, one.contains("add it to \"permissions\" in project.json"))
        val two = ForegroundServicePermissionGuard.missingPermissionsMessage("Web media foreground service", listOf(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE))
        assertTrue(two, two.contains("$FOREGROUND_SERVICE_CAMERA, $FOREGROUND_SERVICE_MICROPHONE."))
        assertTrue(two, two.contains("add them to"))
        assertTrue("ASCII only: $two", (one + two).all { it.code < 0x80 })
    }

    @Test
    fun runOnBootKeepsReceiveBootCompleted() {
        val custom = listOf("android.permission.SYSTEM_ALERT_WINDOW")
        assertEquals(RuntimeRequiredPermissions.withRequired(custom), RuntimeRequiredPermissions.withRequired(custom, false))
        assertEquals(custom + RuntimeRequiredPermissions.PERMISSIONS + RECEIVE_BOOT_COMPLETED, RuntimeRequiredPermissions.withRequired(custom, true))
        val withBoot = listOf(RECEIVE_BOOT_COMPLETED) + RuntimeRequiredPermissions.PERMISSIONS
        assertTrue("an unchanged list is returned as it is", withBoot === RuntimeRequiredPermissions.withRequired(withBoot, true))
        assertEquals(RuntimeRequiredPermissions.PERMISSIONS + RECEIVE_BOOT_COMPLETED, RuntimeRequiredPermissions.withRequired(emptyList(), true))
    }

}
