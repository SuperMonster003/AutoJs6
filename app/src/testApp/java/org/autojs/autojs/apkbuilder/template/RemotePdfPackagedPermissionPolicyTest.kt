package org.autojs.autojs.apkbuilder.template

import org.autojs.autojs.core.plugin.bun.BunHostCapabilityGrants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which packaged requests receive the normal permission of the packaged 3-Paper PDF entry (3-Paper PDF roadmap D45, Q150 (a)).
 *
 * zh-CN: 哪些打包请求获得 3-Paper PDF 打包入口的普通权限 (3-Paper PDF 路线图 D45, Q150 (a)).
 */
class RemotePdfPackagedPermissionPolicyTest {

    @Test
    fun rhinoProjectAlwaysReceivesThePermission() {
        assertTrue(RemoteApkBuildRequestPreparer.requiresPdfPackagedPermission(false, false, false, emptyList()))
    }

    @Test
    fun nodeProjectFollowsItsFilesCapability() {
        assertTrue(RemoteApkBuildRequestPreparer.requiresPdfPackagedPermission(true, true, false, emptyList()))
        assertFalse(RemoteApkBuildRequestPreparer.requiresPdfPackagedPermission(true, false, false, emptyList()))
    }

    @Test
    fun bunProjectNeedsThePdfControlGrant() {
        assertTrue(
            RemoteApkBuildRequestPreparer.requiresPdfPackagedPermission(false, false, true, listOf(BunHostCapabilityGrants.PDF_CONTROL)),
        )
        assertFalse(
            RemoteApkBuildRequestPreparer.requiresPdfPackagedPermission(false, false, true, listOf(BunHostCapabilityGrants.XLSX_CONTROL)),
        )
        assertFalse(RemoteApkBuildRequestPreparer.requiresPdfPackagedPermission(false, false, true, emptyList()))
    }
}
