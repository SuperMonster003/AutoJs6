package org.autojs.autojs.app

import android.app.AppOpsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/companion/ROADMAP.md appendix C Q20: an app op in `MODE_DEFAULT` counts as granted when the permission behind it
 * is granted (usage access: `PACKAGE_USAGE_STATS`), as the system decides; ops without such a permission (project media)
 * and the other modes keep their old answer.
 *
 * zh-CN: ROADMAP 附录 C Q20: app op 为 `MODE_DEFAULT` 时, 其背后的权限 (使用情况访问权限: `PACKAGE_USAGE_STATS`) 已授予即视为已授予, 与系统的判断一致;
 * 没有对应权限的 op (屏幕投影) 与其他模式保持原来的结果.
 */
class AppOpsTest {

    @Test
    fun allowedIsGrantedWhateverThePermission() {
        assertTrue(AppOps.isGranted(AppOpsManager.MODE_ALLOWED, hasFallback = true) { false })
        assertTrue(AppOps.isGranted(AppOpsManager.MODE_ALLOWED, hasFallback = false) { false })
    }

    @Test
    fun defaultFollowsThePermissionBehindTheOp() {
        assertTrue(AppOps.isGranted(AppOpsManager.MODE_DEFAULT, hasFallback = true) { true })
        assertFalse(AppOps.isGranted(AppOpsManager.MODE_DEFAULT, hasFallback = true) { false })
    }

    @Test
    fun defaultWithoutAPermissionStaysNotGranted() {
        var asked = 0
        assertFalse(AppOps.isGranted(AppOpsManager.MODE_DEFAULT, hasFallback = false) { asked++; true })
        assertEquals(0, asked)
    }

    @Test
    fun ignoredErroredAndForegroundAreNotGranted() {
        var asked = 0
        listOf(AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED, 4 /* MODE_FOREGROUND */).forEach {
            assertFalse(AppOps.isGranted(it, hasFallback = true) { asked++; true })
        }
        assertEquals(0, asked)
    }
}
