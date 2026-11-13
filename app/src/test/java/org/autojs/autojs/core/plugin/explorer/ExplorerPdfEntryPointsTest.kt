package org.autojs.autojs.core.plugin.explorer

import org.autojs.autojs.util.FileUtils
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 3-Paper PDF catalog of plugin roadmap D36 (one primary open action, five overflow tools for one PDF, merge of the
 * selection) against the Explorer entry points (P3.3 host row). Matching and placement run as
 * `ExplorerActionRegistry.actionsFor` combines them; the targets are built like `ExplorerActionRegistry.targetFor`
 * builds them for `FileUtils.TYPE.PDF`. The same-directory rule of a selection lives in the registry (filesystem) and is
 * not covered here.
 *
 * zh-CN: 插件路线图 D36 的 3-Paper PDF 目录 (一个主打开动作, 五个单个 PDF 的溢出工具, 合并所选) 对照文件管理器各入口 (P3.3 宿主行). 匹配与放置位置的组合方式与
 * `ExplorerActionRegistry.actionsFor` 一致; 目标的构造方式与 `ExplorerActionRegistry.targetFor` 对 `FileUtils.TYPE.PDF` 的构造一致. 选择须在同一目录的规则
 * 在注册表中 (依赖文件系统), 本测试不覆盖.
 */
class ExplorerPdfEntryPointsTest {

    private val open = shape("open", ExplorerActionValues.PLACEMENT_PRIMARY, ExplorerActionValues.CARDINALITY_SINGLE, ExplorerActionValues.ACCESS_READ_ONLY)
    private val tools = listOf("split", "to-images", "encrypt", "decrypt", "extract-text").map {
        shape(it, ExplorerActionValues.PLACEMENT_OVERFLOW, ExplorerActionValues.CARDINALITY_SINGLE, ExplorerActionValues.ACCESS_CREATE_IN_PARENT)
    }
    private val merge = shape("merge-selected", ExplorerActionValues.PLACEMENT_SELECTION_TOOLBAR, ExplorerActionValues.CARDINALITY_MULTIPLE, ExplorerActionValues.ACCESS_CREATE_IN_PARENT)
    private val catalog = listOf(open) + tools + merge
    private val toolIds = tools.mapTo(linkedSetOf(), ExplorerActionDescriptor::id)

    private val pdf = pdfTarget("report.pdf")
    private val upperCasePdf = pdfTarget("SCAN.PDF")
    private val text = ExplorerActionTarget("text/plain", "txt", ExplorerActionValues.TARGET_FILE, "notes.txt")
    private val folder = ExplorerActionTarget("inode/directory", "", ExplorerActionValues.TARGET_DIRECTORY, "papers")

    @Test
    fun aPdfRowOffersTheOpenActionOnClickAndTheFiveToolsInItsMenu() {
        assertEquals(setOf(open.id), listed(ExplorerActionEntryPoint.DEFAULT_CLICK, pdf))
        assertEquals(setOf(open.id), listed(ExplorerActionEntryPoint.PRIMARY_BUTTON, upperCasePdf))
        assertEquals(toolIds, listed(ExplorerActionEntryPoint.OVERFLOW_MENU, pdf))
        assertEquals(toolIds, listed(ExplorerActionEntryPoint.OVERFLOW_MENU, upperCasePdf))
        // Merge is a selection toolbar action only. zh-CN: 合并只是选择栏动作.
        assertFalse(merge.id in listed(ExplorerActionEntryPoint.OVERFLOW_MENU, pdf))
    }

    @Test
    fun otherFilesAndFoldersGetNoPdfEntry() {
        ExplorerActionEntryPoint.entries.forEach { entryPoint ->
            assertEquals(emptySet<String>(), listed(entryPoint, text))
            assertEquals(emptySet<String>(), listed(entryPoint, folder))
        }
    }

    @Test
    fun theSelectionToolbarOffersMergeOnlyWhenEveryItemIsAPdf() {
        val toolbar = ExplorerActionEntryPoint.SELECTION_TOOLBAR
        assertEquals(setOf(merge.id), listed(toolbar, pdf, upperCasePdf))
        assertEquals(setOf(merge.id), listed(toolbar, *Array(ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST) { pdfTarget("part $it.pdf") }))
        assertEquals(emptySet<String>(), listed(toolbar, pdf, text))
        assertEquals(emptySet<String>(), listed(toolbar, pdf, folder))
        assertEquals(emptySet<String>(), listed(toolbar, *Array(ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST + 1) { pdfTarget("part $it.pdf") }))
    }

    @Test
    fun aSingleSelectedPdfGetsNoMergeFromTheOfficialPlugin() {
        val toolbar = ExplorerActionEntryPoint.SELECTION_TOOLBAR
        assertEquals(emptySet<String>(), listed(toolbar, pdf))
        // The catalog alone would offer it: the minimum is the host rule of the official package (appendix D Q80).
        // zh-CN: 只看目录会提供它: 最少两个是官方包的宿主规则 (附录 D Q80).
        assertEquals(setOf(merge.id), listed(toolbar, pdf, packageName = "com.example.pdf.tools"))
        assertTrue(merge.id in ExplorerActionMatchingPolicy.matchingActionIds(catalog, listOf(pdf)))
    }

    @Test
    fun theMinimumOnlyConcernsSelectionToolbarActionsOfTheOfficialPackage() {
        assertEquals(2, ExplorerPdfActionPolicy.MIN_SELECTION_TARGETS)
        assertFalse(ExplorerPdfActionPolicy.allows(PdfIds.OFFICIAL_PACKAGE, merge, 1))
        assertTrue(ExplorerPdfActionPolicy.allows(PdfIds.OFFICIAL_PACKAGE, merge, 2))
        assertTrue(ExplorerPdfActionPolicy.allows("com.example.pdf.tools", merge, 1))
        (tools + open).forEach { assertTrue(ExplorerPdfActionPolicy.allows(PdfIds.OFFICIAL_PACKAGE, it, 1)) }
    }

    @Test
    fun noPdfEntryReachesExplorersWithoutPluginEntryPoints() {
        ExplorerActionEntryPoint.entries.forEach { entryPoint ->
            catalog.forEach { action -> assertFalse(ExplorerActionPolicy.allows(ExplorerSurface.UNSPECIFIED, entryPoint, action)) }
        }
    }

    private fun listed(
        entryPoint: ExplorerActionEntryPoint,
        vararg targets: ExplorerActionTarget,
        packageName: String = PdfIds.OFFICIAL_PACKAGE,
    ): Set<String> {
        val matching = ExplorerActionMatchingPolicy.matchingActionIds(packageName, catalog, targets.toList())
        return catalog
            .filter { it.id in matching && ExplorerActionPolicy.allows(ExplorerSurface.MAIN_FILES, entryPoint, it) }
            .mapTo(linkedSetOf(), ExplorerActionDescriptor::id)
    }

    private fun pdfTarget(fileName: String): ExplorerActionTarget {
        val type = ExplorerActionTargetTypePolicy.resolve(FileUtils.TYPE.PDF, "application/pdf", fileName.substringAfterLast('.'))
        return ExplorerActionTarget(type.mimeType, type.extension, ExplorerActionValues.TARGET_FILE, fileName)
    }

    private fun shape(id: String, placement: Int, cardinality: Int, accessMode: Int): ExplorerActionDescriptor =
        requireNotNull(
            ExplorerActionCatalogPolicy.normalizeDescriptor(
                protocolVersion = ExplorerActionProtocol.VERSION,
                packageName = PdfIds.OFFICIAL_PACKAGE,
                id = id,
                labelResourceName = null,
                labelFallback = id,
                activityClassName = ".explorer.PdfToolActivity",
                priority = 0,
                targetKind = ExplorerActionValues.TARGET_FILE,
                cardinality = cardinality,
                accessMode = accessMode,
                placement = placement,
                mimeTypes = listOf("application/pdf"),
                extensions = listOf("pdf"),
            ),
        ) { "$id must be a valid protocol ${ExplorerActionProtocol.VERSION} descriptor" }
}
