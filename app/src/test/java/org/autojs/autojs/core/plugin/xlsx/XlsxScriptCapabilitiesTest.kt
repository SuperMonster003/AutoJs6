package org.autojs.autojs.core.plugin.xlsx

import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The capability declarations of the `xlsx` module (3-Tally Sheet roadmap D32, P1.2): every `xlsx.*` method and every method of
 * `Workbook`, `Sheet` and `Writer` needs `files`; the file-writing ones also need `files.write` (Q23 (a)); `xlsx.view` and the
 * `SheetViewSession` methods need `files` and `ui`.
 * zh-CN: `xlsx` 模块的能力声明 (3-Tally Sheet 路线图 D32, P1.2): 每个 `xlsx.*` 方法以及 `Workbook`, `Sheet`, `Writer` 的每个方法都需要 `files`;
 * 写文件的方法另需 `files.write` (Q23 (a)); `xlsx.view` 与 `SheetViewSession` 的方法需要 `files` 与 `ui`.
 */
class XlsxScriptCapabilitiesTest {

    private val files = listOf(NodeBridgePermissionManifest.FILES)
    private val filesAndWrite = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.FILES_WRITE)
    private val filesAndUi = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.UI)

    @Test
    fun everyModuleMethodNeedsFiles() {
        assertEquals(23, XlsxScriptCapabilities.MODULE_METHODS.size)
        assertEquals(45, XlsxScriptCapabilities.METHODS.size)
        assertEquals(XlsxScriptCapabilities.METHODS.size, XlsxScriptCapabilities.METHODS.toSet().size)
        XlsxScriptCapabilities.METHODS.filterNot { it.startsWith(XlsxScriptCapabilities.VIEW) }.forEach { method ->
            assertTrue(method, method.startsWith("xlsx."))
            val writes = method.removeSuffix("Async") in XlsxScriptCapabilities.MODULE_WRITE_METHODS
            assertEquals(method, if (writes) filesAndWrite else files, XlsxScriptCapabilities.requiredFor(method))
        }
        listOf("xlsx.read", "xlsx.readAsync", "xlsx.isAvailable", "xlsx.sniffAsync", "xlsx.open", "xlsx.create", "xlsx.readAll").forEach { method ->
            assertEquals(method, files, XlsxScriptCapabilities.requiredFor(method))
        }
    }

    @Test
    fun fileWritingMethodsAlsoNeedFilesWrite() {
        assertEquals(14, XlsxScriptCapabilities.MODULE_WRITE_METHODS.size)
        assertTrue(XlsxScriptCapabilities.METHODS.containsAll(XlsxScriptCapabilities.MODULE_WRITE_METHODS))
        listOf(
            "xlsx.write", "xlsx.writeAsync", "xlsx.writeAll", "xlsx.append", "xlsx.convert", "xlsx.toCsvAsync", "xlsx.merge",
            "xlsx.split", "xlsx.dedupe", "xlsx.recalc", "xlsx.encrypt", "xlsx.decryptAsync", "xlsx.createWriter", "xlsx.createWriterAsync",
            "Workbook.save", "Workbook.saveAsync", "Writer.addSheet", "Writer.addRow", "Writer.addRows", "Writer.close", "Writer.closeAsync",
            "Writer.abort", "xlsx.fill", "xlsx.fillAsync", "xlsx.renderImage", "xlsx.renderImageAsync", "Sheet.renderImage",
            "Sheet.renderImageAsync", "Writer.addChart", "Writer.addChartAsync",
        ).forEach { method ->
            assertEquals(method, filesAndWrite, XlsxScriptCapabilities.requiredFor(method))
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
        // Editing a sheet changes the open workbook only; Workbook.recalc recalculates it in plugin memory.
        listOf("Workbook.sheet", "Workbook.recalc", "Workbook.close", "Sheet.read", "Sheet.setRows", "Sheet.eachRow", "Sheet.setStyle").forEach { method ->
            assertEquals(method, files, XlsxScriptCapabilities.requiredFor(method))
        }
    }

    @Test
    fun theMethodsOfContractVersion2() {
        // 3-Tally Sheet roadmap P11.1: xlsx.renderImage declares files.write even when it hands back an Image (it may write the
        // output file); chart methods on a sheet edit the open workbook only, a writer's chart lands in the file it writes.
        // zh-CN: 3-Tally Sheet 路线图 P11.1: xlsx.renderImage 即使返回 Image 也声明 files.write (可能写出输出文件); 工作表上的图表方法只改动已打开的工作簿,
        // 写入器的图表写进它写出的文件.
        assertEquals(8, XlsxScriptCapabilities.VERSION_2_METHODS.size)
        assertTrue(XlsxScriptCapabilities.METHODS.containsAll(listOf("xlsx.fill", "xlsx.fillAsync", "xlsx.renderImage", "xlsx.renderImageAsync")))
        listOf("Sheet.addChart", "Sheet.addChartAsync", "Sheet.charts", "Sheet.removeChart", "Sheet.updateChart", "Sheet.updateChartAsync").forEach { method ->
            assertEquals(method, files, XlsxScriptCapabilities.requiredFor(method))
        }
        assertEquals(filesAndWrite, XlsxScriptCapabilities.requiredFor("Sheet.renderImage"))
        assertEquals(filesAndWrite, XlsxScriptCapabilities.requiredFor("xlsx.renderImage"))
    }

    @Test
    fun unknownMethodsDeclareNothing() {
        listOf("xlsx", "xlsx.teleport", "xlsx.isAvailableAsync", "epub.open", "Book.read", "", ".read").forEach { method ->
            assertEquals(method, emptyList<String>(), XlsxScriptCapabilities.requiredFor(method))
        }
    }
}
