package org.autojs.autojs.core.plugin.explorer

import org.autojs.autojs.util.FileUtils
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.xlsx.api.XlsxIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 3-Tally Sheet catalog of plugin roadmap P3.5 (four overflow tools for one table file, matched by extension, and
 * merge of the selection) against the Explorer entry points (P3.5 host row). Matching and placement run as
 * `ExplorerActionRegistry.actionsFor` combines them; the targets are built like `ExplorerActionRegistry.targetFor`
 * builds them for the sheet types of `FileUtils.TYPE`. Opening a table file is the host's own previewer (plugin roadmap
 * D40), not a catalog action. The same-directory rule of a selection lives in the registry (filesystem) and is not
 * covered here.
 *
 * zh-CN: 插件路线图 P3.5 的 3-Tally Sheet 目录 (四个单个表格文件的溢出工具, 按扩展名匹配, 以及合并所选) 对照文件管理器各入口 (P3.5 宿主行). 匹配与放置位置的
 * 组合方式与 `ExplorerActionRegistry.actionsFor` 一致; 目标的构造方式与 `ExplorerActionRegistry.targetFor` 对 `FileUtils.TYPE` 表格类型的构造一致. 打开表格
 * 文件由宿主自己的预览器负责 (插件路线图 D40), 不是目录动作. 选择须在同一目录的规则在注册表中 (依赖文件系统), 本测试不覆盖.
 */
class ExplorerSheetEntryPointsTest {

    private val toXlsx = tool("to-xlsx", "csv", "tsv", "xls", "xlsm")
    private val toCsv = tool("to-csv", "xlsx", "xlsm", "xls", "tsv")
    private val split = tool("split-sheets", "xlsx", "xlsm", "xls")
    private val recode = tool("csv-recode", "csv", "tsv")
    private val merge = shape(
        "merge",
        ExplorerActionValues.PLACEMENT_SELECTION_TOOLBAR,
        ExplorerActionValues.CARDINALITY_MULTIPLE,
        listOf("xlsx", "xlsm", "xls", "csv", "tsv"),
    )
    private val tools = listOf(toXlsx, toCsv, split, recode)
    private val catalog = tools + merge

    private val xlsx = sheet("report.xlsx", FileUtils.TYPE.XLSX)
    private val upperCaseXlsx = sheet("REPORT.XLSX", FileUtils.TYPE.XLSX)
    private val xlsm = sheet("macros.xlsm", FileUtils.TYPE.XLSM)
    private val xls = sheet("old.xls", FileUtils.TYPE.XLS)
    private val csv = sheet("data.csv", FileUtils.TYPE.CSV)
    private val tsv = sheet("data.tsv", FileUtils.TYPE.TSV)
    private val ods = sheet("office.ods", FileUtils.TYPE.ODS)
    private val text = ExplorerActionTarget("text/plain", "txt", ExplorerActionValues.TARGET_FILE, "notes.txt")
    private val folder = ExplorerActionTarget("inode/directory", "", ExplorerActionValues.TARGET_DIRECTORY, "tables")

    @Test
    fun aTableRowOffersTheToolsForItsFormatInItsMenu() {
        val menu = ExplorerActionEntryPoint.OVERFLOW_MENU
        assertEquals(ids(toCsv, split), listed(menu, xlsx))
        assertEquals(ids(toCsv, split), listed(menu, upperCaseXlsx))
        assertEquals(ids(toXlsx, toCsv, split), listed(menu, xlsm))
        assertEquals(ids(toXlsx, toCsv, split), listed(menu, xls))
        assertEquals(ids(toXlsx, recode), listed(menu, csv))
        assertEquals(ids(toXlsx, toCsv, recode), listed(menu, tsv))
        // Merge is a selection toolbar action only; a click opens the host previewer, not a tool.
        // zh-CN: 合并只是选择栏动作; 点按打开宿主预览器, 而不是工具.
        listOf(xlsx, xlsm, xls, csv, tsv).forEach { target ->
            assertFalse(merge.id in listed(menu, target))
            assertEquals(emptySet<String>(), listed(ExplorerActionEntryPoint.DEFAULT_CLICK, target))
            assertEquals(emptySet<String>(), listed(ExplorerActionEntryPoint.PRIMARY_BUTTON, target))
        }
    }

    @Test
    fun otherFilesAndFoldersGetNoSheetEntry() {
        ExplorerActionEntryPoint.entries.forEach { entryPoint ->
            assertEquals(emptySet<String>(), listed(entryPoint, ods))
            assertEquals(emptySet<String>(), listed(entryPoint, text))
            assertEquals(emptySet<String>(), listed(entryPoint, folder))
        }
    }

    @Test
    fun theSelectionToolbarOffersMergeOnlyWhenEveryItemIsATableFile() {
        val toolbar = ExplorerActionEntryPoint.SELECTION_TOOLBAR
        assertEquals(ids(merge), listed(toolbar, xlsx, upperCaseXlsx))
        // Formats may be mixed; the plugin asks for the output format. zh-CN: 格式可以混合; 输出格式由插件询问.
        assertEquals(ids(merge), listed(toolbar, xlsx, xls, xlsm, csv, tsv))
        assertEquals(ids(merge), listed(toolbar, *Array(ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST) { sheet("part $it.csv", FileUtils.TYPE.CSV) }))
        assertEquals(emptySet<String>(), listed(toolbar, xlsx, text))
        assertEquals(emptySet<String>(), listed(toolbar, xlsx, ods))
        assertEquals(emptySet<String>(), listed(toolbar, xlsx, folder))
        assertEquals(emptySet<String>(), listed(toolbar, *Array(ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST + 1) { sheet("part $it.csv", FileUtils.TYPE.CSV) }))
    }

    @Test
    fun aSingleSelectedTableFileGetsNoMergeFromTheOfficialPlugin() {
        val toolbar = ExplorerActionEntryPoint.SELECTION_TOOLBAR
        assertEquals(emptySet<String>(), listed(toolbar, xlsx))
        assertEquals(emptySet<String>(), listed(toolbar, csv))
        // The catalog alone would offer it: the minimum is the host rule of the official package.
        // zh-CN: 只看目录会提供它: 最少两个是官方包的宿主规则.
        assertEquals(ids(merge), listed(toolbar, xlsx, packageName = "com.example.sheet.tools"))
        assertTrue(merge.id in ExplorerActionMatchingPolicy.matchingActionIds(catalog, listOf(xlsx)))
    }

    @Test
    fun theMinimumOnlyConcernsSelectionToolbarActionsOfTheOfficialPackage() {
        assertEquals(2, ExplorerSheetActionPolicy.MIN_SELECTION_TARGETS)
        assertFalse(ExplorerSheetActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, merge, 1))
        assertTrue(ExplorerSheetActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, merge, 2))
        assertTrue(ExplorerSheetActionPolicy.allows("com.example.sheet.tools", merge, 1))
        tools.forEach { assertTrue(ExplorerSheetActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, it, 1)) }
        // Each official plugin keeps its own rule. zh-CN: 各官方插件的规则互不影响.
        assertTrue(ExplorerPdfActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, merge, 1))
        assertTrue(ExplorerSheetActionPolicy.allows("io.github.supermonster003.autojs6.plugin.three.paper.pdf", merge, 1))
    }

    @Test
    fun odsGetsTheToolsOfAPluginThatListsItOnlyWhileThePluginServesOds() {
        // Plugin 1.1.0 lists ods in its catalog (plugin roadmap P12.3); 1.0.0 does not read it, so the host keeps it away.
        // zh-CN: 插件 1.1.0 的目录列出 ods (插件路线图 P12.3); 1.0.0 不能读取它, 所以由宿主挡下.
        val odsToXlsx = tool("to-xlsx", "csv", "tsv", "xls", "xlsm", "ods")
        val odsMerge = shape(
            "merge",
            ExplorerActionValues.PLACEMENT_SELECTION_TOOLBAR,
            ExplorerActionValues.CARDINALITY_MULTIPLE,
            listOf("xlsx", "xlsm", "xls", "csv", "tsv", "ods"),
        )
        val odsCatalog = listOf(odsToXlsx, odsMerge)
        fun matching(odsDeclared: Boolean, vararg targets: ExplorerActionTarget, packageName: String = XlsxIds.DEFAULT_PACKAGE_NAME) =
            ExplorerActionMatchingPolicy.matchingActionIds(packageName, odsCatalog, targets.toList(), odsDeclared)

        assertEquals(ids(odsToXlsx), matching(odsDeclared = true, ods))
        assertEquals(emptySet<String>(), matching(odsDeclared = false, ods))
        assertEquals(ids(odsMerge), matching(odsDeclared = true, xlsx, ods))
        assertEquals(emptySet<String>(), matching(odsDeclared = false, xlsx, ods))
        // Other formats and other packages are not affected. zh-CN: 其他格式与其他包不受影响.
        assertEquals(ids(odsToXlsx), matching(odsDeclared = false, csv))
        assertEquals(ids(odsMerge), matching(odsDeclared = false, xlsx, csv))
        // A third-party package keeps both (neither the ods rule nor the two-file minimum of merge applies to it).
        // zh-CN: 第三方包两者都保留 (ods 规则与合并至少两个文件的规则都不适用于它).
        assertEquals(ids(odsToXlsx, odsMerge), matching(odsDeclared = false, ods, packageName = "com.example.sheet.tools"))

        assertTrue(ExplorerSheetActionPolicy.isOds(ods))
        assertTrue(ExplorerSheetActionPolicy.isOds(ExplorerActionTarget("application/octet-stream", "ODS", ExplorerActionValues.TARGET_FILE, "OFFICE.ODS")))
        assertTrue(ExplorerSheetActionPolicy.isOds(ExplorerActionTarget("application/vnd.oasis.opendocument.spreadsheet", "", ExplorerActionValues.TARGET_FILE, "office")))
        assertFalse(ExplorerSheetActionPolicy.isOds(xlsx))
        assertFalse(ExplorerSheetActionPolicy.isOds(ExplorerActionTarget("inode/directory", "ods", ExplorerActionValues.TARGET_DIRECTORY, "tables.ods")))
        assertFalse(ExplorerSheetActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, odsToXlsx, listOf(ods), odsDeclared = false))
        assertTrue(ExplorerSheetActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, odsToXlsx, listOf(ods), odsDeclared = true))
        assertTrue(ExplorerSheetActionPolicy.allows(XlsxIds.DEFAULT_PACKAGE_NAME, odsToXlsx, listOf(csv), odsDeclared = false))
    }

    @Test
    fun noSheetEntryReachesExplorersWithoutPluginEntryPoints() {
        ExplorerActionEntryPoint.entries.forEach { entryPoint ->
            catalog.forEach { action -> assertFalse(ExplorerActionPolicy.allows(ExplorerSurface.UNSPECIFIED, entryPoint, action)) }
        }
    }

    private fun listed(
        entryPoint: ExplorerActionEntryPoint,
        vararg targets: ExplorerActionTarget,
        packageName: String = XlsxIds.DEFAULT_PACKAGE_NAME,
    ): Set<String> {
        val matching = ExplorerActionMatchingPolicy.matchingActionIds(packageName, catalog, targets.toList())
        return catalog
            .filter { it.id in matching && ExplorerActionPolicy.allows(ExplorerSurface.MAIN_FILES, entryPoint, it) }
            .mapTo(linkedSetOf(), ExplorerActionDescriptor::id)
    }

    private fun ids(vararg descriptors: ExplorerActionDescriptor): Set<String> = descriptors.mapTo(linkedSetOf(), ExplorerActionDescriptor::id)

    private fun sheet(fileName: String, type: FileUtils.TYPE): ExplorerActionTarget {
        val resolved = ExplorerActionTargetTypePolicy.resolve(type, "application/octet-stream", fileName.substringAfterLast('.'))
        return ExplorerActionTarget(resolved.mimeType, resolved.extension, ExplorerActionValues.TARGET_FILE, fileName)
    }

    private fun tool(id: String, vararg extensions: String): ExplorerActionDescriptor =
        shape(id, ExplorerActionValues.PLACEMENT_OVERFLOW, ExplorerActionValues.CARDINALITY_SINGLE, extensions.toList())

    private fun shape(id: String, placement: Int, cardinality: Int, extensions: List<String>): ExplorerActionDescriptor =
        requireNotNull(
            ExplorerActionCatalogPolicy.normalizeDescriptor(
                protocolVersion = ExplorerActionProtocol.VERSION,
                packageName = XlsxIds.DEFAULT_PACKAGE_NAME,
                id = id,
                labelResourceName = null,
                labelFallback = id,
                activityClassName = ".explorer.ExplorerToolActivity",
                priority = 0,
                targetKind = ExplorerActionValues.TARGET_FILE,
                cardinality = cardinality,
                accessMode = ExplorerActionValues.ACCESS_CREATE_IN_PARENT,
                placement = placement,
                mimeTypes = emptyList(),
                extensions = extensions,
            ),
        ) { "$id must be a valid protocol ${ExplorerActionProtocol.VERSION} descriptor" }
}
