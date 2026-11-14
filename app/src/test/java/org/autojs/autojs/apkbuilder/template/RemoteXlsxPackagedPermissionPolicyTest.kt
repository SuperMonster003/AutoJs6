package org.autojs.autojs.apkbuilder.template

import org.autojs.autojs.core.plugin.bun.BunHostCapabilityGrants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which packaged requests receive the normal permission of the packaged 3-Tally Sheet entry (3-Tally Sheet roadmap Q20 (b),
 * Q86 (a)).
 *
 * zh-CN: 哪些打包请求获得 3-Tally Sheet 打包入口的普通权限 (3-Tally Sheet 路线图 Q20 (b), Q86 (a)).
 */
class RemoteXlsxPackagedPermissionPolicyTest {

    @Test
    fun rhinoProjectAlwaysReceivesThePermission() {
        assertTrue(RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission(false, false, false, emptyList()))
    }

    @Test
    fun nodeProjectFollowsItsFilesCapability() {
        assertTrue(RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission(true, true, false, emptyList()))
        assertFalse(RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission(true, false, false, emptyList()))
    }

    @Test
    fun bunProjectNeedsTheXlsxControlGrant() {
        assertTrue(
            RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission(false, false, true, listOf(BunHostCapabilityGrants.XLSX_CONTROL)),
        )
        assertFalse(
            RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission(false, false, true, listOf(BunHostCapabilityGrants.PDF_CONTROL)),
        )
        assertFalse(RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission(false, false, true, emptyList()))
    }
}
