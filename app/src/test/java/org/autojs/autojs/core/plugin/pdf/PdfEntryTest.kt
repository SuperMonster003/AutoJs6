package org.autojs.autojs.core.plugin.pdf

import org.autojs.plugin.pdf.api.PdfActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Entry selection of the PDF host (3-Paper PDF roadmap Q145 (b), D43, as the XLSX host of 3-Tally Sheet D60): only AutoJs6 holding the signature permission binds
 * the signed entry; a packaged app, and AutoJs6 without the permission, bind the packaged entry with its own service action,
 * permission and viewer action.
 * zh-CN: PDF 宿主的入口选择 (3-Paper PDF 路线图 Q145 (b), D43, 同 3-Tally Sheet D60 的 XLSX 宿主): 只有持有签名权限的 AutoJs6 绑定签名入口; 打包应用, 以及没有该权限的 AutoJs6, 绑定
 * 打包入口, 使用其自己的服务 action, 权限与查看器 action.
 */
class PdfEntryTest {

    @Test
    fun hostWithSignaturePermissionUsesSignedEntry() {
        val entry = PdfEntry.of(PdfEntry.HOST_PACKAGE_NAME, pluginPermissionGranted = true)
        assertEquals(PdfEntry.SIGNED, entry)
        assertEquals(PdfActions.SERVICE_ACTION, entry.serviceAction)
        assertEquals(PdfActions.PLUGIN_PERMISSION, entry.permission)
        assertEquals(PdfActions.VIEWER_ACTIVITY_ACTION, entry.viewerAction)
    }

    @Test
    fun packagedAppUsesPackagedEntry() {
        listOf(true, false).forEach { granted ->
            val entry = PdfEntry.of("com.example.packaged", pluginPermissionGranted = granted)
            assertEquals(PdfEntry.PACKAGED, entry)
            assertEquals(PdfActions.PACKAGED_SERVICE_ACTION, entry.serviceAction)
            assertEquals(PdfActions.PACKAGED_PERMISSION, entry.permission)
            assertEquals(PdfActions.PACKAGED_VIEWER_ACTIVITY_ACTION, entry.viewerAction)
        }
    }

    @Test
    fun hostWithoutSignaturePermissionFallsBackToPackagedEntry() {
        assertEquals(PdfEntry.PACKAGED, PdfEntry.of(PdfEntry.HOST_PACKAGE_NAME, pluginPermissionGranted = false))
    }

    @Test
    fun entriesNeverShareActionsOrPermissions() {
        assertEquals("org.autojs.autojs6", PdfEntry.HOST_PACKAGE_NAME)
        assertNotEquals(PdfEntry.SIGNED.serviceAction, PdfEntry.PACKAGED.serviceAction)
        assertNotEquals(PdfEntry.SIGNED.permission, PdfEntry.PACKAGED.permission)
        assertNotEquals(PdfEntry.SIGNED.viewerAction, PdfEntry.PACKAGED.viewerAction)
        assertEquals(2, PdfEntry.entries.size)
    }
}
