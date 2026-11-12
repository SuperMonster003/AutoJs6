package org.autojs.autojs.core.plugin.xlsx

import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The capability declarations of the `xlsx` module (3-Tally Sheet roadmap D32, P1.2): every `xlsx.*` method and every method of
 * `Workbook`, `Sheet` and `Writer` needs `files`; `xlsx.view` and the `SheetViewSession` methods need `files` and `ui`.
 * zh-CN: `xlsx` 模块的能力声明 (3-Tally Sheet 路线图 D32, P1.2): 每个 `xlsx.*` 方法以及 `Workbook`, `Sheet`, `Writer` 的每个方法都需要 `files`;
 * `xlsx.view` 与 `SheetViewSession` 的方法需要 `files` 与 `ui`.
 */
class XlsxScriptCapabilitiesTest {

    private val files = listOf(NodeBridgePermissionManifest.FILES)
    private val filesAndUi = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.UI)

    @Test
    fun everyModuleMethodNeedsFiles() {
        assertEquals(21, XlsxScriptCapabilities.MODULE_METHODS.size)
        assertEquals(41, XlsxScriptCapabilities.METHODS.size)
        assertEquals(XlsxScriptCapabilities.METHODS.size, XlsxScriptCapabilities.METHODS.toSet().size)
        XlsxScriptCapabilities.METHODS.filterNot { it.startsWith(XlsxScriptCapabilities.VIEW) }.forEach { method ->
            assertTrue(method, method.startsWith("xlsx."))
            assertEquals(method, files, XlsxScriptCapabilities.requiredFor(method))
        }
        listOf("xlsx.read", "xlsx.readAsync", "xlsx.isAvailable", "xlsx.createWriter", "xlsx.decryptAsync").forEach { method ->
            assertEquals(method, files, XlsxScriptCapabilities.requiredFor(method))
        }
    }

    @Test
    fun theViewerNeedsFilesAndUi() {
        listOf("xlsx.view", "xlsx.viewAsync", "SheetViewSession.update", "SheetViewSession.select", "SheetViewSession.close").forEach { method ->
            assertEquals(method, filesAndUi, XlsxScriptCapabilities.requiredFor(method))
        }
        val ui = XlsxScriptCapabilities.androidPermissionsFor("xlsx.view")
        assertTrue(ui.containsAll(XlsxScriptCapabilities.androidPermissionsFor("xlsx.read")))
        assertEquals(NodeBridgePermissionManifest.androidPermissionsForCapabilities(filesAndUi), ui)
    }

    @Test
    fun objectMethodsNeedFiles() {
        listOf("Workbook.save", "Workbook.sheet", "Sheet.getRows", "Sheet.setRows", "Writer.addRows", "Writer.close").forEach { method ->
            assertEquals(method, files, XlsxScriptCapabilities.requiredFor(method))
        }
    }

    @Test
    fun unknownMethodsDeclareNothing() {
        listOf("xlsx", "xlsx.teleport", "xlsx.isAvailableAsync", "epub.open", "Book.read", "", ".read").forEach { method ->
            assertEquals(method, emptyList<String>(), XlsxScriptCapabilities.requiredFor(method))
        }
    }
}
