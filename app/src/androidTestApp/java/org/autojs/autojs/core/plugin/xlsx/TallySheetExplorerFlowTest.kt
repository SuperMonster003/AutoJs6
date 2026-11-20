package org.autojs.autojs.core.plugin.xlsx

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.pm.PackageInfoCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint
import org.autojs.autojs.core.plugin.explorer.ExplorerActionLauncher
import org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.plugin.xlsx.api.XlsxIds
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.charset.Charset
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * The file manager path of the 3-Tally Sheet tools end to end (plugin roadmap P3.5): the host's Explorer Action
 * registry offers the installed plugin's tools for each table format and merge only for a selection of two or more
 * table files ([org.autojs.autojs.core.plugin.explorer.ExplorerSheetActionPolicy]), the launcher opens the plugin's
 * tool screen with a real host session, the test starts the tool through [UiAutomation] (the plugin exposes its test
 * tags as resource IDs), and the results appear next to the sources on disk, written through the host session. The
 * Open button of a result shows it in the plugin viewer: in place when the plugin can read it (shared storage, all files
 * access), else as a read-only copy the viewer marks (plugin appendix D Q70 (b)). Skipped without the plugin.
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.xlsx.TallySheetExplorerFlowTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * zh-CN: 3-Tally Sheet 工具的文件管理器路径端到端测试 (插件路线图 P3.5): 宿主的 Explorer Action 注册表按表格格式提供已安装插件的工具,
 * 合并只对两个及以上表格文件的选择提供 ([org.autojs.autojs.core.plugin.explorer.ExplorerSheetActionPolicy]), 启动器以真实宿主会话
 * 打开插件的工具界面, 测试经 [UiAutomation] 启动工具 (插件把测试标签作为资源 ID 暴露), 结果经宿主会话写在磁盘上源文件的旁边. 结果的
 * "打开" 按钮在插件查看器中显示它: 插件能读取结果时 (共享存储, 所有文件访问权限) 直接打开, 否则以查看器标明的只读副本打开 (插件附录 D
 * Q70 (b)). 未安装插件时跳过.
 */
@RunWith(AndroidJUnit4::class)
class TallySheetExplorerFlowTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private val folderName = "tally-explorer-flow-${UUID.randomUUID()}"
    private var root = File(context.cacheDir, folderName)
    private lateinit var automation: UiAutomation
    private var wasEnabled = true

    @Before
    fun setUp() {
        assumeTrue("No 3-Tally Sheet plugin is installed", XlsxPluginHost.queryServiceCount(context) > 0)
        automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        assertTrue(root.mkdirs())
        wasEnabled = PluginEnableStore.isEnabled(context, PLUGIN_PACKAGE)
        if (!wasEnabled) PluginEnableStore.setEnabled(context, PLUGIN_PACKAGE, true)
        runBlocking { ExplorerActionRegistry.refresh(context) }
    }

    @After
    fun cleanUp() {
        if (!::automation.isInitialized) return
        runCatching { closePluginScreens() }
        if (!wasEnabled) {
            PluginEnableStore.setEnabled(context, PLUGIN_PACKAGE, false)
            runBlocking { ExplorerActionRegistry.refresh(context) }
        }
        root.deleteRecursively()
    }

    @Test
    fun eachTableFormatGetsItsToolsAndMergeNeedsTwoTableFiles() {
        val xlsx = workbook("report.xlsx")
        val csv = text("data.csv")
        val tsv = File(root, "data.tsv").apply { writeText("Item\tQty\nPen\t3\n") }
        val notes = File(root, "notes.txt").apply { writeText("notes") }
        val menu = ExplorerActionEntryPoint.OVERFLOW_MENU
        // Plugin builds since PLUGIN_IMAGE_SINCE add to-ods and to-image (plugin roadmap P12.3). zh-CN: 自 PLUGIN_IMAGE_SINCE
        // 起的插件构建增加 to-ods 与 to-image (插件路线图 P12.3).
        val images = pluginVersionCode() >= PLUGIN_IMAGE_SINCE
        fun tools(vararg ids: String): Set<String> = ids.filterTo(linkedSetOf()) { images || it !in IMAGE_TOOLS }
        assertEquals(tools("to-ods", "to-csv", "to-image", "split-sheets"), offered(menu, xlsx))
        assertEquals(tools("to-xlsx", "to-ods", "to-image", "csv-recode"), offered(menu, csv))
        assertEquals(tools("to-xlsx", "to-ods", "to-csv", "to-image", "csv-recode"), offered(menu, tsv))
        assertEquals(emptySet<String>(), offered(menu, notes))
        val toolbar = ExplorerActionEntryPoint.SELECTION_TOOLBAR
        assertEquals(setOf("merge"), offered(toolbar, xlsx, csv))
        assertEquals(setOf("merge"), offered(toolbar, xlsx, csv, tsv))
        assertEquals(emptySet<String>(), offered(toolbar, xlsx))
        assertEquals(emptySet<String>(), offered(toolbar, xlsx, notes))
        // Opening a table file stays the host previewer. zh-CN: 打开表格文件仍由宿主预览器负责.
        assertEquals(emptySet<String>(), offered(ExplorerActionEntryPoint.DEFAULT_CLICK, xlsx))
    }

    /**
     * An ods file gets the plugin's tools only while the installed plugin serves ods (plugin roadmap P12.3, [XlsxOdsSupport]):
     * plugin 1.1.0 lists ods in `to-xlsx`, `to-csv`, `to-image`, `split-sheets` and `merge` and reads it, plugin 1.0.0 does
     * neither and the host offers nothing for ods. Opening an ods file stays the host previewer either way.
     * zh-CN: 只有已安装的插件支持 ods 时, ods 文件才获得插件的工具 (插件路线图 P12.3, [XlsxOdsSupport]): 插件 1.1.0 在 `to-xlsx`, `to-csv`,
     * `to-image`, `split-sheets` 与 `merge` 中列出 ods 并能读取它, 插件 1.0.0 两者都没有, 宿主对 ods 什么也不提供. 两种情况下打开 ods 文件都由宿主预览器负责.
     */
    @Test
    fun odsGetsToolsOnlyWhileThePluginServesOds() {
        val ods = File(root, "office.ods").apply { writeBytes(ByteArray(0)) }
        val xlsx = workbook("report.xlsx")
        val menu = offered(ExplorerActionEntryPoint.OVERFLOW_MENU, ods)
        val toolbar = offered(ExplorerActionEntryPoint.SELECTION_TOOLBAR, xlsx, ods)
        if (XlsxOdsSupport.declared(context, PLUGIN_PACKAGE)) {
            if (pluginVersionCode() >= PLUGIN_IMAGE_SINCE) {
                assertEquals(setOf("to-xlsx", "to-csv", "to-image", "split-sheets"), menu)
            } else {
                assertTrue("ods tools: $menu", menu.containsAll(listOf("to-xlsx", "to-csv", "split-sheets")))
            }
            assertEquals(setOf("merge"), toolbar)
        } else {
            assertEquals(emptySet<String>(), menu)
            assertEquals(emptySet<String>(), toolbar)
        }
        assertEquals(emptySet<String>(), offered(ExplorerActionEntryPoint.DEFAULT_CLICK, ods))
    }

    /**
     * An ods file written by another program goes through every tool that reads workbooks (plugin roadmap P12.3): to xlsx,
     * to csv, to an image, split into ods files and merged with an xlsx. Skipped while the plugin does not serve ods.
     * zh-CN: 其他程序写的 ods 文件经过每个读取工作簿的工具 (插件路线图 P12.3): 转为 xlsx, 转为 csv, 转为图片, 拆分为 ods 文件, 与 xlsx 合并.
     * 插件不支持 ods 时跳过.
     */
    @Test
    fun odsFilesAreConvertedDrawnSplitAndMerged() {
        assumeTrue("the plugin does not serve ods", XlsxOdsSupport.declared(context, PLUGIN_PACKAGE) && pluginVersionCode() >= PLUGIN_IMAGE_SINCE)
        val ods = odsFile("office.ods")
        val menu = ExplorerActionEntryPoint.OVERFLOW_MENU
        assertEquals(listOf("office-converted.xlsx"), runTool("to-xlsx", menu, ods))
        assertTrue("the workbook holds the ods text", zipText(File(root, "office-converted.xlsx")).contains("Pen"))
        closePluginScreens()
        assertEquals(listOf("office-converted.csv"), runTool("to-csv", menu, ods))
        assertEquals(listOf("Item,Qty", "Pen,3"), lines(File(root, "office-converted.csv"), Charsets.UTF_8))
        closePluginScreens()
        assertEquals(listOf("office-image.png"), runTool("to-image", menu, ods))
        assertPng(File(root, "office-image.png"))
        closePluginScreens()
        assertEquals(listOf("office-Sales.ods", "office-Notes.ods"), runTool("split-sheets", menu, ods))
        val sales = odsContent(File(root, "office-Sales.ods"))
        assertTrue(sales, sales.contains("table:name=\"Sales\"") && !sales.contains("table:name=\"Notes\""))
        closePluginScreens()
        val xlsx = workbook("report.xlsx")
        assertEquals(listOf("report-merged.xlsx"), runTool("merge", ExplorerActionEntryPoint.SELECTION_TOOLBAR, xlsx, ods))
        assertTrue("the merged workbook holds the ods text", zipText(File(root, "report-merged.xlsx")).contains("Pen"))
    }

    @Test
    fun convertToOdsWritesAnOdsPackageNextToTheWorkbook() {
        assumeTrue("the plugin predates to-ods", pluginVersionCode() >= PLUGIN_IMAGE_SINCE)
        assertEquals(listOf("report-converted.ods"), runTool("to-ods", ExplorerActionEntryPoint.OVERFLOW_MENU, workbook("report.xlsx")))
        val ods = File(root, "report-converted.ods")
        ZipFile(ods).use { zip ->
            assertEquals(ODS_MIME, zip.getInputStream(zip.getEntry("mimetype") ?: throw AssertionError("no mimetype")).bufferedReader().readText())
        }
        val content = odsContent(ods)
        assertTrue(content, content.contains("table:name=\"Sales\"") && content.contains("table:name=\"Notes\"") && content.contains("Pen"))
    }

    @Test
    fun convertToImageWritesAPngNextToTheWorkbook() {
        assumeTrue("the plugin predates to-image", pluginVersionCode() >= PLUGIN_IMAGE_SINCE)
        assertEquals(listOf("report-image.png"), runTool("to-image", ExplorerActionEntryPoint.OVERFLOW_MENU, workbook("report.xlsx")))
        assertPng(File(root, "report-image.png"))
    }

    @Test
    fun convertToXlsxWritesTheWorkbookNextToTheCsv() {
        val csv = text("data.csv")
        assertEquals(listOf("data-converted.xlsx"), runTool("to-xlsx", ExplorerActionEntryPoint.OVERFLOW_MENU, csv))
        assertTrue("the workbook holds the csv text", zipText(File(root, "data-converted.xlsx")).contains("苹果"))
        // The source is untouched, and a second run numbers its result. zh-CN: 源文件不变, 再次执行时结果编号.
        assertEquals(CSV_TEXT, csv.readText())
        closePluginScreens()
        assertEquals(listOf("data-converted-2.xlsx"), runTool("to-xlsx", ExplorerActionEntryPoint.OVERFLOW_MENU, csv))
    }

    /**
     * A result the plugin can read (shared storage with all files access) gets Open, which shows it in the plugin viewer
     * in place. Skipped when the host or the plugin lacks the access (granted by the person running the test, e.g.
     * `appops set`).
     * zh-CN: 插件能读取的结果 (共享存储且有所有文件访问权限) 带 "打开", 在插件查看器中直接显示它. 宿主或插件没有该权限时跳过 (由运行测试的人
     * 授予, 例如 `appops set`).
     */
    @Test
    fun openShowsAResultInSharedStorageInThePluginViewer() {
        useSharedStorage()
        val csv = text("data.csv")
        assertEquals(listOf("data-converted.xlsx"), runTool("to-xlsx", ExplorerActionEntryPoint.OVERFLOW_MENU, csv))
        assertNull("a readable result opens in place", find(TAG_COPY_HINT))
        assertTrue(waitFor(TAG_OPEN).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        waitUntil("the plugin viewer did not come to the front") { topActivity().contains(VIEWER_ACTIVITY) }
        assertNull(find(TAG_COPY_LABEL))
    }

    /**
     * Without all files access a result still gets Open (plugin appendix D Q70 (b)): the plugin reads it back through
     * the host session before it is published and opens that copy, which the viewer marks; the result stays as written.
     * Skipped when the plugin has the access (the case above) or predates the copies.
     * zh-CN: 没有所有文件访问权限时结果仍带 "打开" (插件附录 D Q70 (b)): 插件在结果发布之前经宿主会话读回它并打开该副本, 查看器标明副本;
     * 结果保持写入时的内容. 插件有该权限 (上一个用例) 或早于副本功能时跳过.
     */
    @Test
    fun openShowsAReadOnlyCopyWithoutAllFilesAccess() {
        assumeTrue("the plugin predates read-only result copies", pluginVersionCode() >= PLUGIN_COPIES_SINCE)
        assumeTrue("the plugin has all files access", !pluginReadsSharedStorage())
        val csv = text("data.csv")
        assertEquals(listOf("data-converted.xlsx"), runTool("to-xlsx", ExplorerActionEntryPoint.OVERFLOW_MENU, csv))
        val result = File(root, "data-converted.xlsx")
        val written = result.readBytes()
        waitFor(TAG_COPY_HINT, scroll = true)
        assertTrue(waitFor(TAG_OPEN, scroll = true).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        waitUntil("the plugin viewer did not come to the front") { topActivity().contains(VIEWER_ACTIVITY) }
        waitFor(TAG_COPY_LABEL)
        assertArrayEquals("the result is unchanged", written, result.readBytes())
    }

    @Test
    fun convertToCsvWritesTheFirstSheet() {
        workbook("report.xlsx").also { assertEquals(listOf("report-converted.csv"), runTool("to-csv", ExplorerActionEntryPoint.OVERFLOW_MENU, it)) }
        assertEquals(listOf("Item,Qty", "Pen,3"), lines(File(root, "report-converted.csv"), Charsets.UTF_8))
    }

    @Test
    fun splitSheetsWritesOneWorkbookPerSheet() {
        val names = runTool("split-sheets", ExplorerActionEntryPoint.OVERFLOW_MENU, workbook("report.xlsx"))
        assertEquals(listOf("report-Sales.xlsx", "report-Notes.xlsx"), names)
        val sales = workbookXml(File(root, "report-Sales.xlsx"))
        assertTrue(sales, sales.contains("name=\"Sales\"") && !sales.contains("name=\"Notes\""))
        val notes = workbookXml(File(root, "report-Notes.xlsx"))
        assertTrue(notes, notes.contains("name=\"Notes\"") && !notes.contains("name=\"Sales\""))
    }

    @Test
    fun csvRecodeWritesTheSameTextInTheTargetEncoding() {
        val csv = text("data.csv")
        val name = runTool("csv-recode", ExplorerActionEntryPoint.OVERFLOW_MENU, csv).single()
        val encoding = RECODED.matchEntire(name)?.groupValues?.get(1) ?: throw AssertionError("unexpected result name $name")
        assertFalse("the target differs from the UTF-8 source", encoding.equals("utf-8", ignoreCase = true))
        assertEquals(lines(csv, Charsets.UTF_8), lines(File(root, name), Charset.forName(encoding)))
    }

    @Test
    fun mergeOfTheSelectionWritesOneWorkbookNamedAfterTheFirstFile() {
        val xlsx = workbook("report.xlsx")
        val csv = text("data.csv")
        assertEquals(listOf("report-merged.xlsx"), runTool("merge", ExplorerActionEntryPoint.SELECTION_TOOLBAR, xlsx, csv))
        val merged = File(root, "report-merged.xlsx")
        val book = workbookXml(merged)
        assertTrue(book, book.contains("name=\"Sales\"") && book.contains("name=\"Notes\""))
        assertTrue("the merged workbook holds the csv text", zipText(merged).contains("苹果"))
    }

    private fun offered(entryPoint: ExplorerActionEntryPoint, vararg files: File): Set<String> =
        ExplorerActionRegistry.actionsFor(ExplorerSurface.MAIN_FILES, entryPoint, files.map { ExplorerFileItem(it, null) })
            .filter { it.packageName == PLUGIN_PACKAGE }
            .mapTo(linkedSetOf()) { it.descriptor.id }

    /**
     * Launches [actionId] for [files] as the file manager does, taps Start and returns the result names the plugin lists,
     * each checked on disk next to the sources.
     * zh-CN: 像文件管理器一样为 [files] 启动 [actionId], 点按开始, 返回插件列出的结果名称, 并逐个核对磁盘上源文件旁边的文件.
     */
    private fun runTool(actionId: String, entryPoint: ExplorerActionEntryPoint, vararg files: File): List<String> {
        val items = files.map<File, ExplorerItem> { ExplorerFileItem(it, null) }
        val action = ExplorerActionRegistry.actionsFor(ExplorerSurface.MAIN_FILES, entryPoint, items)
            .singleOrNull { it.packageName == PLUGIN_PACKAGE && it.descriptor.id == actionId }
            ?: throw AssertionError("the registry offers no $actionId for $entryPoint")
        ExplorerActionLauncher.launch(context, ExplorerSurface.MAIN_FILES, items, action).getOrThrow()
        assertTrue(waitFor(TAG_START, scroll = true) { it.isEnabled }.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        waitUntil("the tool did not finish; visible: ${visibleIds()}") {
            find(TAG_FAILED)?.let { throw AssertionError("the tool failed: ${find(TAG_ERROR)?.text}") }
            find(TAG_DONE) != null
        }
        val names = pluginNodes().filter { it.viewIdResourceName == TAG_RESULT }.map { it.text.toString() }
        names.forEach { name -> assertTrue("$name is not next to the source", File(root, name).isFile) }
        return names
    }

    private fun closePluginScreens() {
        repeat(3) {
            if (pluginNodes().isEmpty()) return
            automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            SystemClock.sleep(500)
        }
    }

    private fun text(name: String): File = File(root, name).apply { writeText(CSV_TEXT) }

    /** Moves [root] to the shared Download folder, or skips the test without the access. zh-CN: 把 [root] 移到共享的 Download 目录, 没有权限时跳过. */
    private fun useSharedStorage() {
        val shared = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), folderName)
        assumeTrue("the host cannot write to shared storage", shared.mkdirs())
        root.deleteRecursively()
        root = shared
        assumeTrue("the plugin cannot read shared storage", pluginReadsSharedStorage())
    }

    /** Whether the plugin has all files access (the storage permissions before Android 11). zh-CN: 插件是否有所有文件访问权限 (Android 11 之前为存储权限). */
    private fun pluginReadsSharedStorage(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        shell("appops get $PLUGIN_PACKAGE MANAGE_EXTERNAL_STORAGE").contains("allow")
    } else {
        shell("dumpsys package $PLUGIN_PACKAGE").contains("android.permission.READ_EXTERNAL_STORAGE: granted=true")
    }

    private fun pluginVersionCode(): Long = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(PLUGIN_PACKAGE, 0))

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    /**
     * A two-sheet workbook (Sales, Notes) written by hand, as a foreign program would, with inline strings.
     * zh-CN: 手写的两个 sheet 的工作簿 (Sales, Notes), 与外部程序写的一样, 使用内联字符串.
     */
    private fun workbook(name: String): File {
        val file = File(root, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray())
                zip.closeEntry()
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""" +
                    """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                    """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
                    """<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""",
            )
            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            )
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """ +
                    """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Sales" sheetId="1" r:id="rId1"/>""" +
                    """<sheet name="Notes" sheetId="2" r:id="rId2"/></sheets></workbook>""",
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
                    """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/></Relationships>""",
            )
            put("xl/worksheets/sheet1.xml", sheet(row(1, cell("A1", "Item"), cell("B1", "Qty")) + row(2, cell("A2", "Pen"), """<c r="B2"><v>3</v></c>""")))
            put("xl/worksheets/sheet2.xml", sheet(row(1, cell("A1", "Note")) + row(2, cell("A2", "hello"))))
        }
        return file
    }

    /**
     * A two-sheet ods (Sales, Notes) written by hand, as a foreign program would: the stored mimetype first, then the
     * content and the manifest. The content carries an empty `office:automatic-styles` as LibreOffice and Excel write it:
     * without one the plugin's ods reader (SODS 1.10.1) passes over `office:body` and finds no sheet.
     * zh-CN: 手写的两个 sheet 的 ods (Sales, Notes), 与外部程序写的一样: 先是不压缩的 mimetype, 然后是内容与清单. 内容与 LibreOffice 和 Excel
     * 写出的一样带有空的 `office:automatic-styles`: 缺少它时插件的 ods 读取器 (SODS 1.10.1) 会越过 `office:body`, 读不到任何工作表.
     */
    private fun odsFile(name: String): File {
        val file = File(root, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            val mime = ODS_MIME.toByteArray()
            zip.putNextEntry(
                ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED
                    size = mime.size.toLong()
                    compressedSize = mime.size.toLong()
                    crc = CRC32().apply { update(mime) }.value
                },
            )
            zip.write(mime)
            zip.closeEntry()
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray())
                zip.closeEntry()
            }
            put(
                "content.xml",
                """<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" """ +
                    """xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.2">""" +
                    """<office:automatic-styles/><office:body><office:spreadsheet>""" +
                    """<table:table table:name="Sales">${odsRow(odsText("Item"), odsText("Qty"))}${odsRow(odsText("Pen"), odsNumber(3))}</table:table>""" +
                    """<table:table table:name="Notes">${odsRow(odsText("Note"))}${odsRow(odsText("hello"))}</table:table>""" +
                    """</office:spreadsheet></office:body></office:document-content>""",
            )
            put(
                "META-INF/manifest.xml",
                """<?xml version="1.0" encoding="UTF-8"?><manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">""" +
                    """<manifest:file-entry manifest:full-path="/" manifest:media-type="$ODS_MIME"/>""" +
                    """<manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/></manifest:manifest>""",
            )
        }
        return file
    }

    private fun odsRow(vararg cells: String) = "<table:table-row>${cells.joinToString("")}</table:table-row>"

    private fun odsText(value: String) = """<table:table-cell office:value-type="string"><text:p>$value</text:p></table:table-cell>"""

    private fun odsNumber(value: Int) = """<table:table-cell office:value-type="float" office:value="$value"><text:p>$value</text:p></table:table-cell>"""

    private fun odsContent(file: File): String = ZipFile(file).use { zip ->
        zip.getInputStream(zip.getEntry("content.xml") ?: throw AssertionError("${file.name} has no content part")).bufferedReader().readText()
    }

    /** Checks that [file] is a PNG image with pixels. zh-CN: 检查 [file] 是有像素的 PNG 图片. */
    private fun assertPng(file: File) {
        val head = file.readBytes().copyOf(PNG_SIGNATURE.size)
        assertArrayEquals("${file.name} is not a PNG", PNG_SIGNATURE, head)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertTrue("${file.name}: ${bounds.outWidth} x ${bounds.outHeight}", bounds.outWidth > 0 && bounds.outHeight > 0)
    }

    private fun sheet(rows: String) =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rows</sheetData></worksheet>"""

    private fun row(index: Int, vararg cells: String) = """<row r="$index">${cells.joinToString("")}</row>"""

    private fun cell(reference: String, value: String) = """<c r="$reference" t="inlineStr"><is><t>$value</t></is></c>"""

    private fun workbookXml(file: File): String = ZipFile(file).use { zip ->
        zip.getInputStream(zip.getEntry("xl/workbook.xml") ?: throw AssertionError("${file.name} has no workbook part")).bufferedReader().readText()
    }

    /** The text of every XML part of a package. zh-CN: 包中全部 XML 部件的文本. */
    private fun zipText(file: File): String = ZipFile(file).use { zip ->
        zip.entries().asSequence().filter { it.name.endsWith(".xml") }.joinToString("\n") { zip.getInputStream(it).bufferedReader().readText() }
    }

    private fun lines(file: File, charset: Charset): List<String> =
        file.readText(charset).removePrefix("\uFEFF").split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }

    /** The resumed activity of the front task, from `dumpsys activity`. zh-CN: 前台任务中处于 resumed 状态的活动, 取自 `dumpsys activity`. */
    private fun topActivity(): String {
        val dump = shell("dumpsys activity activities")
        return dump.lineSequence().firstOrNull { it.contains("topResumedActivity") || it.contains("mResumedActivity") }.orEmpty()
    }

    /**
     * Waits for the node [id]; with [scroll], scrolls the plugin's screen forward while it is not shown, because Compose does not
     * expose nodes outside the viewport (on a 360 x 640 dp screen the merge options push the start button below the fold).
     * zh-CN: 等待节点 [id]; 指定 [scroll] 时, 节点未显示就向前滚动插件界面, 因为 Compose 不暴露视口之外的节点
     * (360 x 640 dp 的屏幕上合并选项会把开始按钮挤到首屏之外).
     */
    private fun waitFor(id: String, scroll: Boolean = false, predicate: (AccessibilityNodeInfo) -> Boolean = { true }): AccessibilityNodeInfo {
        var found: AccessibilityNodeInfo? = null
        try {
            waitUntil("$id did not appear") {
                val node = find(id)
                if (node == null && scroll) pluginNodes().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                node?.takeIf(predicate)?.also { found = it } != null
            }
        } catch (error: AssertionError) {
            throw AssertionError("${error.message}; visible: ${visibleIds()}", error)
        }
        return found!!
    }

    /** Resource IDs and texts of the plugin's visible nodes, for failure messages. zh-CN: 插件可见节点的资源 ID 与文本, 用于失败消息. */
    private fun visibleIds(): String = pluginNodes()
        .filter { it.viewIdResourceName != null || !it.text.isNullOrEmpty() }
        .joinToString { "${it.viewIdResourceName ?: ""}[${it.text ?: ""}${if (it.isEnabled) "" else ", disabled"}]" }

    /** The current node of the plugin window whose resource ID is [id] (a Compose test tag). zh-CN: 插件窗口中资源 ID 为 [id] (Compose 测试标签) 的当前节点. */
    private fun find(id: String): AccessibilityNodeInfo? = pluginNodes().firstOrNull { it.viewIdResourceName == id }

    /**
     * Every node of the plugin's windows, each refreshed: the accessibility cache misses some Compose changes.
     * zh-CN: 插件窗口中的全部节点, 逐个刷新: 无障碍缓存会漏掉部分 Compose 变化.
     */
    private fun pluginNodes(): List<AccessibilityNodeInfo> {
        val nodes = ArrayList<AccessibilityNodeInfo>()
        val roots = automation.windows.mapNotNull { it.root } + listOfNotNull(automation.rootInActiveWindow)
        roots.filter { it.packageName == PLUGIN_PACKAGE }.distinctBy { it.windowId }.forEach { root ->
            val queue = ArrayDeque(listOf(root))
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (!node.refresh()) continue
                nodes += node
                (0 until node.childCount).mapNotNullTo(queue) { node.getChild(it) }
            }
        }
        return nodes
    }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        var failure: AssertionError? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val met = try {
                condition()
            } catch (error: AssertionError) {
                failure = error
                break
            } catch (_: RuntimeException) {
                false
            }
            if (met) return
            SystemClock.sleep(200)
        }
        throw failure ?: AssertionError("Timed out: $message")
    }

    private companion object {
        val PLUGIN_PACKAGE: String = XlsxIds.DEFAULT_PACKAGE_NAME
        const val VIEWER_ACTIVITY = ".viewer.ThreeTallySheetViewerActivity"
        const val CSV_TEXT = "名称,数量\n苹果,12\n梨,7\n"
        val RECODED = Regex("data-(.+)\\.csv")
        const val TAG_START = "explorer-start"
        const val TAG_DONE = "explorer-done"
        const val TAG_RESULT = "explorer-result"
        const val TAG_OPEN = "explorer-open"
        const val TAG_COPY_HINT = "explorer-copy-hint"
        const val TAG_COPY_LABEL = "viewer-copy-label"
        const val TAG_FAILED = "explorer-failed"
        const val TAG_ERROR = "explorer-error"
        const val TIMEOUT_MILLIS = 60_000L

        /** The first plugin build that opens results as read-only copies (Q70 (b)). zh-CN: 首个以只读副本打开结果的插件构建 (Q70 (b)). */
        const val PLUGIN_COPIES_SINCE = 58L

        /** The first plugin build with to-ods and to-image (plugin roadmap P12.3). zh-CN: 首个带 to-ods 与 to-image 的插件构建 (插件路线图 P12.3). */
        const val PLUGIN_IMAGE_SINCE = 112L

        val IMAGE_TOOLS = setOf("to-ods", "to-image")

        const val ODS_MIME = "application/vnd.oasis.opendocument.spreadsheet"

        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
