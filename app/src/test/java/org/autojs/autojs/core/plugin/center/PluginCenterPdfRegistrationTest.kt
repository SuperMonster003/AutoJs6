package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.autojs.core.plugin.pdf.PdfPluginHost
import org.autojs.plugin.pdf.api.PdfActions
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The 3-Paper PDF package exports an INFO, a PDF and an Explorer Action service (3-Paper PDF roadmap P1.6). The Plugin
 * Center keys its entry by the common INFO endpoint and probes the package through the PDF service, which both discovery
 * tables of [InstalledPluginRepository] list; the plugin is enabled by default and listed under the file manager category
 * of the install wizard once the official index lists it. The manifest queries the package and the PDF service with its
 * category. A plugin declaring the contract's smallest host version is incompatible with the public 6.8.0 host (6640).
 *
 * zh-CN: 3-Paper PDF 包导出 INFO, PDF 与 Explorer Action 服务 (3-Paper PDF 路线图 P1.6). 插件中心以公共 INFO 端点为条目键, 并经 PDF 服务探测该包,
 * [InstalledPluginRepository] 的两张发现表都列出该服务; 插件默认启用, 官方索引收录后列在安装向导的文件管理分类下. 清单查询该包以及带分类的 PDF 服务.
 * 声明契约最小宿主版本的插件与公开的 6.8.0 宿主 (6640) 不兼容.
 */
class PluginCenterPdfRegistrationTest {

    @Test
    fun engineResolvesToThePdfServiceAction() {
        assertEquals("org.autojs.plugin.PDF", PdfPluginHost.ACTION_PDF)
        assertEquals(PdfActions.SERVICE_ACTION, PluginCenterViewModel.serviceActionFromEngine(PdfIds.ENGINE))
        assertEquals(PdfActions.SERVICE_ACTION, PluginCenterViewModel.serviceActionFromEngine(" PDF "))
        assertNull(PluginCenterViewModel.serviceActionFromEngine("pdf-viewer"))
    }

    @Test
    fun bothDiscoveryTablesListThePdfService() {
        val source = compact(locate("src/main/java/org/autojs/autojs/core/plugin/center/InstalledPluginRepository.kt").readText())
        // The probe table: a package whose preferred endpoint is the PDF service is probed through PdfPluginHost.
        // zh-CN: 探测表: 首选端点为 PDF 服务的包经 PdfPluginHost 探测.
        assertTrue(source.contains("PdfPluginHost.ACTION_PDF->PdfPluginHost.discover(context,packageName)"))
        assertTrue(source.contains("serviceAction=PdfPluginHost.ACTION_PDF)"))
        // The declared-service table: the PDF service is queried with its category.
        // zh-CN: 声明服务表: 以分类查询 PDF 服务.
        assertTrue(source.contains("ServiceQuery(action=PdfPluginHost.ACTION_PDF,category=PdfActions.SERVICE_CATEGORY,)"))
    }

    @Test
    fun thePluginCenterProbesThePdfService() {
        val source = compact(locate("src/main/java/org/autojs/autojs/core/plugin/center/PluginCenterFragment.kt").readText())
        assertTrue(source.contains("PdfPluginHost.ACTION_PDF->PdfPluginHost.probe(contextRef,item.packageName)"))
    }

    @Test
    fun theCommonInfoEndpointWinsForTheMultiServicePackage() {
        assertNull(PluginDiscoveryEndpointPolicy.selectAction(listOf(PdfActions.SERVICE_ACTION, null)))
    }

    @Test
    fun thePluginIsEnabledByDefault() {
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(PdfIds.ENGINE))
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(PdfIds.ENGINE, PluginAuthorizedState.OFFICIAL))
    }

    @Test
    fun theInstallWizardListsThePluginUnderFileManager() {
        val entry = PluginInstallWizardCatalog.find(PdfIds.OFFICIAL_PACKAGE)
        assertEquals(PluginInstallWizardCategory.FILE_MANAGER, entry?.category)
        assertEquals("Three Paper PDF", entry?.fallbackTitle)
        // Like 3-Folio EPUB, the plugin is offered but not part of the standard or minimal selection.
        // zh-CN: 与 3-Folio EPUB 一样, 插件可选, 但不属于标准或最小选择.
        assertFalse(entry?.inStandard == true)
        assertFalse(entry?.inMinimal == true)
    }

    @Test
    fun theWizardRowAppearsUnderFileManagerOnceTheOfficialIndexListsThePlugin() {
        val packageName = PdfIds.OFFICIAL_PACKAGE
        val indexed = PluginIndexEntry(packageName = packageName, title = "", source = PluginIndexSource.OFFICIAL)
        val item = PluginInstallWizardLoader.buildItems(listOf(indexed), { false }, listOf("arm64-v8a"), 4096L).single()
        assertEquals(PluginInstallWizardCategory.FILE_MANAGER, item.category)
        assertEquals("Three Paper PDF", item.title)
        assertFalse(item.isInstalled)
        // The wizard builds rows only for catalog entries the official index lists, so the row is missing until the plugin
        // is published (roadmap P5.4); the Plugin Center lists the installed plugin regardless.
        // zh-CN: 向导只为官方索引列出的目录条目建行, 插件发布 (路线图 P5.4) 前没有这一行; 插件中心照常列出已安装的插件.
        val others = PluginIndexEntry(packageName = "io.github.supermonster003.autojs6.plugin.opencv", title = "OpenCV", source = PluginIndexSource.OFFICIAL)
        assertTrue(PluginInstallWizardLoader.buildItems(listOf(others), { true }, listOf("arm64-v8a"), 4096L).none { it.packageName == packageName })
    }

    @Test
    fun theManifestQueriesTheServiceAndThePackage() {
        val lines = locate("src/main/AndroidManifest.xml").readLines().map { it.trim() }
        val queries = lines.subList(lines.indexOf("<queries>"), lines.indexOf("</queries>"))
        val action = queries.indexOf("<action android:name=\"${PdfActions.SERVICE_ACTION}\" />")
        assertTrue("the PDF intent is queried", action >= 0)
        assertEquals("<category android:name=\"${PdfActions.SERVICE_CATEGORY}\" />", queries[action + 1])
        assertTrue(queries.contains("<package android:name=\"${PdfIds.OFFICIAL_PACKAGE}\" />"))
    }

    @Test
    fun thePublicSixEightZeroHostIsTooOldForThePlugin() {
        // 6.8.0 was published as VERSION_BUILD 6640; the contract asks for a later build, which P5.4 raises to the 6.8.1 build.
        // zh-CN: 6.8.0 以 VERSION_BUILD 6640 公开; 契约要求更晚的构建, P5.4 再改为 6.8.1 的构建号.
        val publicSixEightZero = 6640L
        assertTrue(PdfIds.REQUIRED_HOST_VERSION_CODE > publicSixEightZero)
        assertFalse(PluginCapabilityResolver.isHostVersionCompatible(publicSixEightZero, PdfIds.REQUIRED_HOST_VERSION_CODE))
        assertTrue(PluginCapabilityResolver.isHostVersionCompatible(PdfIds.REQUIRED_HOST_VERSION_CODE, PdfIds.REQUIRED_HOST_VERSION_CODE))
    }

    private fun compact(text: String): String = text.filterNot { it.isWhitespace() }

    private fun locate(relative: String): File =
        listOf(File(relative), File("app", relative)).firstOrNull(File::isFile) ?: error("$relative not found from ${File("").absolutePath}")
}
