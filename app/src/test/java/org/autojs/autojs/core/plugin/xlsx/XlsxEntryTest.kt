package org.autojs.autojs.core.plugin.xlsx

import org.autojs.plugin.xlsx.api.XlsxActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Entry selection of the XLSX host (3-Tally Sheet roadmap Q20 (b), D60): only AutoJs6 holding the signature permission binds
 * the signed entry; a packaged app, and AutoJs6 without the permission, bind the packaged entry with its own service action,
 * permission and viewer action.
 * zh-CN: XLSX 宿主的入口选择 (3-Tally Sheet 路线图 Q20 (b), D60): 只有持有签名权限的 AutoJs6 绑定签名入口; 打包应用, 以及没有该权限的 AutoJs6, 绑定
 * 打包入口, 使用其自己的服务 action, 权限与查看器 action.
 */
class XlsxEntryTest {

    @Test
    fun hostWithSignaturePermissionUsesSignedEntry() {
        val entry = XlsxEntry.of(XlsxEntry.HOST_PACKAGE_NAME, pluginPermissionGranted = true)
        assertEquals(XlsxEntry.SIGNED, entry)
        assertEquals(XlsxActions.SERVICE_ACTION, entry.serviceAction)
        assertEquals(XlsxActions.PLUGIN_PERMISSION, entry.permission)
        assertEquals(XlsxActions.VIEWER_ACTIVITY_ACTION, entry.viewerAction)
    }

    @Test
    fun packagedAppUsesPackagedEntry() {
        listOf(true, false).forEach { granted ->
            val entry = XlsxEntry.of("com.example.packaged", pluginPermissionGranted = granted)
            assertEquals(XlsxEntry.PACKAGED, entry)
            assertEquals(XlsxActions.PACKAGED_SERVICE_ACTION, entry.serviceAction)
            assertEquals(XlsxActions.PACKAGED_PERMISSION, entry.permission)
            assertEquals(XlsxActions.PACKAGED_VIEWER_ACTIVITY_ACTION, entry.viewerAction)
        }
    }

    @Test
    fun hostWithoutSignaturePermissionFallsBackToPackagedEntry() {
        assertEquals(XlsxEntry.PACKAGED, XlsxEntry.of(XlsxEntry.HOST_PACKAGE_NAME, pluginPermissionGranted = false))
    }

    @Test
    fun entriesNeverShareActionsOrPermissions() {
        assertEquals("org.autojs.autojs6", XlsxEntry.HOST_PACKAGE_NAME)
        assertNotEquals(XlsxEntry.SIGNED.serviceAction, XlsxEntry.PACKAGED.serviceAction)
        assertNotEquals(XlsxEntry.SIGNED.permission, XlsxEntry.PACKAGED.permission)
        assertNotEquals(XlsxEntry.SIGNED.viewerAction, XlsxEntry.PACKAGED.viewerAction)
        assertEquals(2, XlsxEntry.entries.size)
    }
}
