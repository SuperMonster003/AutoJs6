package org.autojs.autojs.core.plugin.explorer

import org.autojs.autojs.core.plugin.explorer.ExplorerHostEngineActionPolicy.AutoJs4Source
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.autojs.autojs.ui.explorer.ExplorerMenuIds
import org.autojs.autojs.ui.explorer.ExplorerMenuLayout
import org.autojs.autojs.ui.explorer.ExplorerMenuLayout.MenuItem
import org.autojs.autojs.ui.explorer.ExplorerMenuLayout.Submenu
import org.autojs.plugin.explorer.api.ExplorerActionHostEngineIds
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/explorer/ROADMAP.md P8.2 (appendix B Q52 (b), protocol v28): the host engine presentation, through which AutoJs4
 * Runtime 1.1.0 declares "Run with AutoJs4" and "Run with AutoJs4 and compare" in its catalog, and the AutoJs4 entries of
 * the file and directory menus with the plugin absent, at 1.0.1 (the host's shim) and at 1.1.0 (the catalog); and the
 * command "Make searchable PDF" of 3-Paper PDF 1.1.0 (3-Paper PDF roadmap D67, P6.11), which only the official PDF
 * package may declare and which leaves the AutoJs4 commands as they were.
 *
 * zh-CN: ROADMAP P8.2 (附录 B Q52 (b), 协议 v28): 宿主引擎呈现方式 (AutoJs4 Runtime 1.1.0 借此在 catalog 中声明 "使用 AutoJs4 运行" 与
 * "使用 AutoJs4 运行并对照"), 以及未安装插件, 1.0.1 (宿主 shim) 与 1.1.0 (catalog) 三种状态下文件菜单与目录菜单中的 AutoJs4 项; 以及 3-Paper PDF 1.1.0
 * 的命令 "生成可搜索 PDF" (3-Paper PDF 路线图 D67, P6.11): 只有官方 PDF 包可以声明, 且不影响 AutoJs4 的两个命令.
 */
class ExplorerHostEngineActionPolicyTest {

    private val autoJs4 = "io.github.supermonster003.autojs6.plugin.autojs4.runtime"

    private fun descriptor(
        id: String = ExplorerActionHostEngineIds.AUTOJS4_RUN,
        packageName: String = autoJs4,
        protocolVersion: Int = 28,
        presentation: Int? = ExplorerActionValues.PRESENTATION_HOST_ENGINE,
        targetKind: Int = ExplorerActionValues.TARGET_MIXED,
        cardinality: Int = ExplorerActionValues.CARDINALITY_SINGLE,
        accessMode: Int = ExplorerActionValues.ACCESS_READ_ONLY,
        placement: Int = ExplorerActionValues.PLACEMENT_OVERFLOW,
        activityClassName: String? = null,
        outputMode: Int? = null,
    ) = ExplorerActionCatalogPolicy.normalizeDescriptor(
        protocolVersion = protocolVersion,
        packageName = packageName,
        id = id,
        labelResourceName = "explorer_action_run_with_autojs4",
        labelFallback = "Run with AutoJs4",
        activityClassName = activityClassName,
        priority = 0,
        targetKind = targetKind,
        cardinality = cardinality,
        accessMode = accessMode,
        placement = placement,
        presentation = presentation,
        mimeTypes = emptyList(),
        extensions = when {
            targetKind == ExplorerActionValues.TARGET_DIRECTORY -> emptyList()
            packageName == PdfIds.OFFICIAL_PACKAGE -> listOf("pdf")
            else -> listOf("js", "auto")
        },
        outputMode = outputMode,
        outputMimeTypes = if (outputMode == ExplorerActionValues.OUTPUT_CREATE_SIBLING) listOf("text/plain") else null,
        outputNameSuffix = if (outputMode == ExplorerActionValues.OUTPUT_CREATE_SIBLING) ".txt" else null,
    )

    @Test
    fun theProtocolDefinesThePresentation() {
        assertEquals(28, ExplorerActionProtocol.VERSION)
        assertEquals(ExplorerActionProtocol.VERSION, ExplorerHostEngineActionPolicy.PROTOCOL_VERSION)
        assertEquals(3, ExplorerActionValues.PRESENTATION_HOST_ENGINE)
        assertEquals(listOf("autojs4-run", "autojs4-compare", "pdf-make-searchable"), ExplorerHostEngineActionPolicy.COMMANDS.toList())
        assertEquals(setOf("autojs4-run", "autojs4-compare"), ExplorerHostEngineActionPolicy.AUTOJS4_COMMANDS)
        assertEquals(setOf("pdf-make-searchable"), ExplorerHostEngineActionPolicy.PDF_COMMANDS)
    }

    @Test
    fun aV28CatalogDeclaresTheCommandsWithoutAnActivity() {
        val run = descriptor()
        assertNotNull(run)
        assertEquals(ExplorerActionValues.PRESENTATION_HOST_ENGINE, run!!.presentation)
        assertEquals("", run.activityClassName)
        assertEquals(setOf("js", "auto"), run.extensions)
        assertTrue(ExplorerHostEngineActionPolicy.isHostEngine(run))
        assertTrue(ExplorerActionMenuGroupPolicy.isFileMenuAction(run))
        // Files or directories alone are allowed too; an Activity named by mistake is ignored.
        // zh-CN: 只作用于文件或只作用于目录也可以; 误写的 Activity 被忽略.
        val compare = descriptor(
            id = ExplorerActionHostEngineIds.AUTOJS4_COMPARE,
            targetKind = ExplorerActionValues.TARGET_DIRECTORY,
            activityClassName = ".CompareActivity",
        )
        assertEquals("", compare!!.activityClassName)
        assertEquals(ExplorerActionValues.TARGET_DIRECTORY, compare.targetKind)
        assertNotNull(descriptor(targetKind = ExplorerActionValues.TARGET_FILE))
        // Activity actions of a v28 catalog still need their Activity.
        // zh-CN: v28 catalog 中的 Activity 动作仍须声明 Activity.
        assertNull(descriptor(id = "open", presentation = null))
        assertNotNull(descriptor(id = "open", presentation = null, activityClassName = ".OpenActivity"))
    }

    @Test
    fun thePresentationIsRejectedOutsideItsBounds() {
        // Older catalogs, unknown commands and other shapes than a single-target read-only overflow action without output.
        // zh-CN: 旧 catalog, 未知命令, 以及单目标只读且不带输出的溢出菜单动作以外的形式.
        assertNull(descriptor(protocolVersion = 27))
        assertNull(descriptor(protocolVersion = 5))
        assertNull(descriptor(id = "autojs4-debug"))
        assertNull(descriptor(cardinality = ExplorerActionValues.CARDINALITY_MULTIPLE))
        assertNull(descriptor(accessMode = ExplorerActionValues.ACCESS_CREATE_IN_PARENT))
        assertNull(descriptor(placement = ExplorerActionValues.PLACEMENT_PRIMARY))
        assertNull(descriptor(outputMode = ExplorerActionValues.OUTPUT_CREATE_SIBLING))
        assertNull(descriptor(presentation = 4))
    }

    @Test
    fun onlyThePackageOfTheEngineMayDeclareTheCommands() {
        ExplorerHostEngineActionPolicy.AUTOJS4_COMMANDS.forEach { id ->
            assertTrue(ExplorerHostEngineActionPolicy.acceptsPackage(id, autoJs4, autoJs4))
            assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage(id, "org.example.other", autoJs4))
            assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage(id, autoJs4, null))
            // The official PDF package may not declare the AutoJs4 commands. zh-CN: 官方 PDF 包不能声明 AutoJs4 命令.
            assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage(id, PdfIds.OFFICIAL_PACKAGE, autoJs4))
        }
        assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage("autojs4-debug", autoJs4, autoJs4))
    }

    @Test
    fun onlyTheOfficialPdfPackageMayDeclareMakeSearchable() {
        val id = ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE
        assertEquals("pdf-make-searchable", id)
        // With or without AutoJs4 Runtime installed. zh-CN: 无论是否安装 AutoJs4 Runtime.
        assertTrue(ExplorerHostEngineActionPolicy.acceptsPackage(id, PdfIds.OFFICIAL_PACKAGE, null))
        assertTrue(ExplorerHostEngineActionPolicy.acceptsPackage(id, PdfIds.OFFICIAL_PACKAGE, autoJs4))
        // Another package, AutoJs4 Runtime included, or a look-alike package name. zh-CN: 其他包, 包括 AutoJs4 Runtime 与相似的包名.
        assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage(id, autoJs4, autoJs4))
        assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage(id, "org.example.pdf", null))
        assertFalse(ExplorerHostEngineActionPolicy.acceptsPackage(id, PdfIds.OFFICIAL_PACKAGE + ".fork", null))
    }

    @Test
    fun makeSearchableIsASingleReadOnlyOverflowActionOnFiles() {
        fun pdf(targetKind: Int = ExplorerActionValues.TARGET_FILE, protocolVersion: Int = 28) = descriptor(
            id = ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE,
            packageName = PdfIds.OFFICIAL_PACKAGE,
            targetKind = targetKind,
            protocolVersion = protocolVersion,
        )
        val action = pdf()!!
        assertTrue(ExplorerHostEngineActionPolicy.isHostEngine(action))
        assertFalse(ExplorerHostEngineActionPolicy.isAutoJs4Command(action))
        assertEquals("", action.activityClassName)
        fun file(name: String) = ExplorerActionTarget(mimeType = "*/*", extension = name.substringAfterLast('.'), fileName = name)
        assertTrue(ExplorerActionCatalogPolicy.matches(action, file("scan.pdf")))
        assertFalse(ExplorerActionCatalogPolicy.matches(action, file("main.js")))
        assertTrue(ExplorerHostEngineActionPolicy.appliesTo(action, directory = false, autoJs4File = false, project = false))
        // Not on directories, not before v28, and the other shapes are refused as for AutoJs4.
        // zh-CN: 不作用于目录, 不早于 v28, 其他形式与 AutoJs4 一样被拒绝.
        assertNull(pdf(targetKind = ExplorerActionValues.TARGET_DIRECTORY))
        assertNull(pdf(targetKind = ExplorerActionValues.TARGET_MIXED))
        assertNull(pdf(protocolVersion = 27))
        fun allows(cardinality: Int, accessMode: Int, placement: Int) = ExplorerHostEngineActionPolicy.allows(
            28, ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE, ExplorerActionValues.TARGET_FILE, cardinality, accessMode, placement, ExplorerActionValues.OUTPUT_NONE,
        )
        val single = ExplorerActionValues.CARDINALITY_SINGLE
        val readOnly = ExplorerActionValues.ACCESS_READ_ONLY
        val overflow = ExplorerActionValues.PLACEMENT_OVERFLOW
        assertTrue(allows(single, readOnly, overflow))
        assertFalse(allows(ExplorerActionValues.CARDINALITY_MULTIPLE, readOnly, overflow))
        assertFalse(allows(single, ExplorerActionValues.ACCESS_CREATE_IN_PARENT, overflow))
        assertFalse(allows(single, readOnly, ExplorerActionValues.PLACEMENT_PRIMARY))
        // The AutoJs4 commands keep files, directories and both. zh-CN: AutoJs4 命令仍可作用于文件, 目录或两者.
        listOf(ExplorerActionValues.TARGET_FILE, ExplorerActionValues.TARGET_DIRECTORY, ExplorerActionValues.TARGET_MIXED).forEach { kind ->
            assertNotNull(descriptor(targetKind = kind))
        }
    }

    @Test
    fun makeSearchableLeavesTheAutoJs4ItemsAndOrderAlone() {
        val pdf = descriptor(id = ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE, packageName = PdfIds.OFFICIAL_PACKAGE, targetKind = ExplorerActionValues.TARGET_FILE)!!
        // A PDF host action alone does not replace the AutoJs4 shim (AutoJs4 Runtime 1.0.1 installed).
        // zh-CN: 只有 PDF 宿主动作时不替换 AutoJs4 shim (已安装 AutoJs4 Runtime 1.0.1).
        assertFalse(ExplorerHostEngineActionPolicy.supersedesShim(listOf(pdf)))
        assertEquals(AutoJs4Source.SHIM, ExplorerHostEngineActionPolicy.autoJs4Source(true, listOf(pdf)))
        assertEquals(AutoJs4Source.NONE, ExplorerHostEngineActionPolicy.autoJs4Source(false, listOf(pdf)))
        assertEquals(AutoJs4Source.CATALOG, ExplorerHostEngineActionPolicy.autoJs4Source(true, catalog + pdf))
        // The AutoJs4 commands keep their order; the PDF command sorts first among its own package's actions.
        // zh-CN: AutoJs4 命令保持顺序; PDF 命令在其所属包的动作中排在最前.
        assertEquals(listOf(0, 1, 2), (catalog + pdf).map(ExplorerHostEngineActionPolicy::commandOrder))
        val other = descriptor(
            id = "a-open",
            packageName = PdfIds.OFFICIAL_PACKAGE,
            presentation = null,
            activityClassName = ".OpenActivity",
            targetKind = ExplorerActionValues.TARGET_FILE,
        )!!
        assertEquals(
            listOf(ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE, "a-open"),
            listOf(other, pdf).sortedWith(compareBy(ExplorerHostEngineActionPolicy::commandOrder).thenBy { it.id }).map { it.id },
        )
        // The AutoJs4 rule for rows (scripts, project directories) still holds. zh-CN: AutoJs4 的行规则 (脚本, 项目目录) 不变.
        val run = descriptor()!!
        assertTrue(ExplorerHostEngineActionPolicy.isAutoJs4Command(run))
        assertFalse(ExplorerHostEngineActionPolicy.appliesTo(run, directory = false, autoJs4File = false, project = false))
        assertTrue(ExplorerHostEngineActionPolicy.appliesTo(run, directory = true, autoJs4File = false, project = true))
    }

    @Test
    fun theCommandsKeepTheHostOrderWithinThePackage() {
        // The registry sorts by priority, package, this key, then id: by id alone "autojs4-compare" would come first.
        // zh-CN: 注册表按优先级, 包名, 此键, 再按 id 排序: 只按 id 时 "autojs4-compare" 会排在前面.
        val run = descriptor()!!
        val compare = descriptor(id = ExplorerActionHostEngineIds.AUTOJS4_COMPARE)!!
        val other = descriptor(id = "a-open", presentation = null, activityClassName = ".OpenActivity")!!
        val order = compareBy(ExplorerHostEngineActionPolicy::commandOrder).thenBy { it.id }
        assertEquals(
            listOf(ExplorerActionHostEngineIds.AUTOJS4_RUN, ExplorerActionHostEngineIds.AUTOJS4_COMPARE, "a-open"),
            listOf(other, compare, run).sortedWith(order).map { it.id },
        )
        assertEquals(Int.MAX_VALUE, ExplorerHostEngineActionPolicy.commandOrder(other))
    }

    @Test
    fun theCommandsApplyToAutoJs4FilesAndProjects() {
        // One action per command covers files (by its matchers) and directories (by the host's rule).
        // zh-CN: 每个命令一个动作, 文件由其匹配条件选择, 目录由宿主的规则选择.
        val run = descriptor()!!
        fun file(name: String) = ExplorerActionTarget(mimeType = "*/*", extension = name.substringAfterLast('.'), fileName = name)
        val directory = ExplorerActionTarget(mimeType = "inode/directory", extension = "", kind = ExplorerActionValues.TARGET_DIRECTORY)
        assertTrue(ExplorerActionCatalogPolicy.matches(run, file("main.js")))
        assertTrue(ExplorerActionCatalogPolicy.matches(run, file("record.auto")))
        assertFalse(ExplorerActionCatalogPolicy.matches(run, file("notes.txt")))
        assertTrue(ExplorerActionCatalogPolicy.matches(run, directory))
        assertTrue(ExplorerHostEngineActionPolicy.appliesTo(run, directory = false, autoJs4File = true, project = false))
        assertFalse(ExplorerHostEngineActionPolicy.appliesTo(run, directory = false, autoJs4File = false, project = false))
        assertTrue(ExplorerHostEngineActionPolicy.appliesTo(run, directory = true, autoJs4File = false, project = true))
        assertFalse(ExplorerHostEngineActionPolicy.appliesTo(run, directory = true, autoJs4File = false, project = false))
        // The host's rule does not extend to Activity actions: their file matchers keep directories out.
        // zh-CN: 宿主的规则不适用于 Activity 动作: 其文件匹配条件不包括目录.
        val mixedActivity = descriptor(id = "open", presentation = null, activityClassName = ".OpenActivity")!!
        assertFalse(ExplorerActionCatalogPolicy.matches(mixedActivity, directory))
        // Other plugin actions keep their matchers only.
        // zh-CN: 其他插件动作只看自己的匹配条件.
        val other = descriptor(id = "open", presentation = null, activityClassName = ".OpenActivity")!!
        assertTrue(ExplorerHostEngineActionPolicy.appliesTo(other, directory = true, autoJs4File = false, project = false))
    }

    // The menu of an AutoJs4 script in the three states, built the way ExplorerOptionsMenu.arrange builds it: the host's
    // shim group only for AutoJs4Source.SHIM, the plugin's group from its catalog actions otherwise.
    // zh-CN: 三种状态下 AutoJs4 脚本的菜单, 按 ExplorerOptionsMenu.arrange 的方式构建: 只有 AutoJs4Source.SHIM 时才有宿主的 shim 分组,
    // 否则由插件的 catalog 动作组成分组.
    private val catalog = listOf(
        descriptor()!!,
        descriptor(id = ExplorerActionHostEngineIds.AUTOJS4_COMPARE)!!,
    )
    private val runItem = ExplorerMenuIds.pluginItem(autoJs4, ExplorerActionHostEngineIds.AUTOJS4_RUN)
    private val compareItem = ExplorerMenuIds.pluginItem(autoJs4, ExplorerActionHostEngineIds.AUTOJS4_COMPARE)
    private val hostItems = setOf("action_info", "action_rename", "action_version_history", "action_send")

    private fun menu(installed: Boolean, catalogActions: List<ExplorerActionDescriptor>, customization: ExplorerMenuCustomization = ExplorerMenuCustomization.DEFAULT): List<ExplorerMenuLayout.Entry> {
        val source = ExplorerHostEngineActionPolicy.autoJs4Source(installed, catalogActions)
        val groups = buildList {
            if (source == AutoJs4Source.SHIM) add(ExplorerMenuLayout.PluginGroup(autoJs4, ExplorerMenuLayout.AUTOJS4_ITEMS))
            if (catalogActions.isNotEmpty()) add(ExplorerMenuLayout.PluginGroup(autoJs4, catalogActions.map { ExplorerMenuIds.pluginItem(autoJs4, it.id) }))
        }
        val available = hostItems + (if (source == AutoJs4Source.SHIM) ExplorerMenuLayout.AUTOJS4_ITEMS else emptyList()) +
            catalogActions.map { ExplorerMenuIds.pluginItem(autoJs4, it.id) }
        val tree = ExplorerMenuLayout.merge(customization, ExplorerMenuLayout.template(groups))
        return ExplorerMenuLayout.resolve(tree, available)
    }

    private fun autoJs4Entries(entries: List<ExplorerMenuLayout.Entry>): List<String> = entries.flatMap { entry ->
        when (entry) {
            is MenuItem -> listOf(entry.id)
            is Submenu -> autoJs4Entries(entry.children).map { "${entry.id} > $it" }
        }
    }.filter { autoJs4 in it || "autojs4" in it }

    @Test
    fun withoutThePluginTheMenuHasNoAutoJs4Entry() {
        assertEquals(AutoJs4Source.NONE, ExplorerHostEngineActionPolicy.autoJs4Source(false, emptyList()))
        assertEquals(emptyList<String>(), autoJs4Entries(menu(installed = false, catalogActions = emptyList())))
    }

    @Test
    fun at101TheHostShimShowsTheTwoItemsOnce() {
        assertEquals(AutoJs4Source.SHIM, ExplorerHostEngineActionPolicy.autoJs4Source(true, emptyList()))
        val group = ExplorerMenuIds.pluginGroup(autoJs4)
        assertEquals(
            listOf("$group > action_run_with_autojs4", "$group > action_compare_with_autojs4"),
            autoJs4Entries(menu(installed = true, catalogActions = emptyList())),
        )
    }

    @Test
    fun at110TheCatalogShowsTheTwoItemsOnceInTheSameGroup() {
        assertEquals(AutoJs4Source.CATALOG, ExplorerHostEngineActionPolicy.autoJs4Source(true, catalog))
        val group = ExplorerMenuIds.pluginGroup(autoJs4)
        assertEquals(listOf("$group > $runItem", "$group > $compareItem"), autoJs4Entries(menu(installed = true, catalogActions = catalog)))
        // Other plugins' actions alone do not replace the shim.
        // zh-CN: 只有其他插件的动作时不替换 shim.
        val other = descriptor(id = "open", presentation = null, activityClassName = ".OpenActivity")!!
        assertEquals(AutoJs4Source.SHIM, ExplorerHostEngineActionPolicy.autoJs4Source(true, listOf(other)))
    }

    @Test
    fun aLayoutSavedAt101KeepsTheGroupInPlaceAfterTheUpgrade() {
        // The user moved the AutoJs4 group to the top at 1.0.1; after the upgrade the group stays there with the
        // catalog's items, and the former host items no longer show.
        // zh-CN: 用户在 1.0.1 时把 AutoJs4 分组移到最前; 升级后该分组仍在原处, 包含 catalog 的两项, 原来的宿主项不再显示.
        val group = ExplorerMenuIds.pluginGroup(autoJs4)
        val saved = ExplorerMenuCustomization(
            listOf(Group(group, children = ExplorerMenuLayout.AUTOJS4_ITEMS.map(::Item))) +
                ExplorerMenuLayout.FIRST_LEVEL.map(::Item) +
                Group(ExplorerMenuIds.MORE, children = ExplorerMenuLayout.MORE_ITEMS.map(::Item)),
        )
        val entries = menu(installed = true, catalogActions = catalog, customization = saved)
        val first = entries.first() as Submenu
        assertEquals(group, first.id)
        assertEquals(listOf(MenuItem(runItem), MenuItem(compareItem)), first.children)
        assertEquals(listOf("$group > $runItem", "$group > $compareItem"), autoJs4Entries(entries))
    }
}
