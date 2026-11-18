package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioPluginHost
import org.autojs.plugin.mediastudio.api.MediaStudioPluginActions
import org.autojs.plugin.mediastudio.api.MediaStudioPluginIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The 3-Slate Studio package exports an INFO and a MEDIA_STUDIO service (3-Slate Studio roadmap D38, P1.5). The Plugin
 * Center keys its entry by the common INFO endpoint and probes the package through the MEDIA_STUDIO service, which both
 * discovery tables of [InstalledPluginRepository] list; the plugin is enabled by default and listed under the tools
 * category of the install wizard (Q4, fallback title "Three Slate Studio") once the official index lists it. The manifest
 * queries the package and the MEDIA_STUDIO service with its category.
 *
 * zh-CN: 3-Slate Studio 包导出 INFO 与 MEDIA_STUDIO 服务 (3-Slate Studio 路线图 D38, P1.5). 插件中心以公共 INFO 端点为条目键, 并经 MEDIA_STUDIO
 * 服务探测该包, [InstalledPluginRepository] 的两张发现表都列出该服务; 插件默认启用, 官方索引收录后列在安装向导的工具分类下 (Q4, 后备标题
 * "Three Slate Studio"). 清单查询该包以及带分类的 MEDIA_STUDIO 服务.
 */
class PluginCenterMediaStudioRegistrationTest {

    @Test
    fun theFrozenIdentifiers() {
        assertEquals("three-slate-studio", MediaStudioPluginIds.OFFICIAL_PLUGIN_ID)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.slate.studio", MediaStudioPluginIds.OFFICIAL_PACKAGE_NAME)
        // Read from the source: initializing MediaStudioPluginHost needs the main Looper, which local unit tests do not have.
        // zh-CN: 从源码读取: 初始化 MediaStudioPluginHost 需要主 Looper, 本地单元测试没有.
        assertEquals(MediaStudioPluginIds.OFFICIAL_PACKAGE_NAME, MissingPluginGuide.official("three.slate.studio"))
        val host = compact(locate("src/main/java/org/autojs/autojs/core/plugin/mediastudio/MediaStudioPluginHost.kt").readText())
        assertTrue(host.contains("valGUIDE_PACKAGE_NAME:String=MissingPluginGuide.official(\"three.slate.studio\")"))
        assertEquals(6641L, MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE)
    }

    @Test
    fun engineResolvesToTheMediaStudioServiceAction() {
        assertEquals("org.autojs.plugin.MEDIA_STUDIO", MediaStudioPluginHost.ACTION_MEDIA_STUDIO)
        assertEquals(MediaStudioPluginActions.MEDIA_STUDIO, PluginCenterViewModel.serviceActionFromEngine(MediaStudioPluginIds.ENGINE))
        assertEquals(MediaStudioPluginActions.MEDIA_STUDIO, PluginCenterViewModel.serviceActionFromEngine(" Media-Studio "))
        assertNull(PluginCenterViewModel.serviceActionFromEngine("media-studio-x"))
    }

    @Test
    fun bothDiscoveryTablesListTheMediaStudioService() {
        val source = compact(locate("src/main/java/org/autojs/autojs/core/plugin/center/InstalledPluginRepository.kt").readText())
        // The probe table: a package whose preferred endpoint is the MEDIA_STUDIO service is probed through MediaStudioPluginHost.
        // zh-CN: 探测表: 首选端点为 MEDIA_STUDIO 服务的包经 MediaStudioPluginHost 探测.
        assertTrue(source.contains("MediaStudioPluginHost.ACTION_MEDIA_STUDIO->MediaStudioPluginHost.discover(context,packageName)"))
        assertTrue(source.contains("serviceAction=MediaStudioPluginHost.ACTION_MEDIA_STUDIO)"))
        // The declared-service table: the MEDIA_STUDIO service is queried with its category.
        // zh-CN: 声明服务表: 以分类查询 MEDIA_STUDIO 服务.
        assertTrue(source.contains("ServiceQuery(action=MediaStudioPluginHost.ACTION_MEDIA_STUDIO,category=MediaStudioPluginActions.SERVICE_CATEGORY,)"))
    }

    @Test
    fun theCommonInfoEndpointWinsForTheTwoServicePackage() {
        assertNull(PluginDiscoveryEndpointPolicy.selectAction(listOf(MediaStudioPluginActions.MEDIA_STUDIO, null)))
    }

    @Test
    fun thePluginIsEnabledByDefault() {
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(MediaStudioPluginIds.ENGINE))
    }

    @Test
    fun theInstallWizardListsThePluginUnderTools() {
        val entry = PluginInstallWizardCatalog.find(MediaStudioPluginIds.OFFICIAL_PACKAGE_NAME)
        assertEquals(PluginInstallWizardCategory.TOOLS, entry?.category)
        assertEquals("Three Slate Studio", entry?.fallbackTitle)
        assertFalse(entry?.inStandard == true)
        assertFalse(entry?.inMinimal == true)
    }

    @Test
    fun theWizardRowAppearsUnderToolsOnceTheOfficialIndexListsThePlugin() {
        val packageName = MediaStudioPluginIds.OFFICIAL_PACKAGE_NAME
        val indexed = PluginIndexEntry(packageName = packageName, title = "", source = PluginIndexSource.OFFICIAL)
        val item = PluginInstallWizardLoader.buildItems(listOf(indexed), { it == packageName }, listOf("arm64-v8a"), 4096L).single()
        assertEquals(PluginInstallWizardCategory.TOOLS, item.category)
        assertEquals("Three Slate Studio", item.title)
        assertTrue(item.isInstalled)
        val others = PluginIndexEntry(packageName = "io.github.supermonster003.autojs6.plugin.opencv", title = "OpenCV", source = PluginIndexSource.OFFICIAL)
        assertTrue(PluginInstallWizardLoader.buildItems(listOf(others), { true }, listOf("arm64-v8a"), 4096L).none { it.packageName == packageName })
    }

    @Test
    fun theManifestQueriesTheServiceAndThePackage() {
        val lines = locate("src/main/AndroidManifest.xml").readLines().map { it.trim() }
        val queries = lines.subList(lines.indexOf("<queries>"), lines.indexOf("</queries>"))
        val action = queries.indexOf("<action android:name=\"${MediaStudioPluginActions.MEDIA_STUDIO}\" />")
        assertTrue("the MEDIA_STUDIO intent is queried", action >= 0)
        assertEquals("<category android:name=\"${MediaStudioPluginActions.SERVICE_CATEGORY}\" />", queries[action + 1])
        assertTrue(queries.contains("<package android:name=\"${MediaStudioPluginIds.OFFICIAL_PACKAGE_NAME}\" />"))
    }

    @Test
    fun theManifestProtectsTheCreateScriptEntry() {
        // The entry is host-only and declared in the app flavor manifest (docs/inrt-slim/ROADMAP.md P1.1).
        // zh-CN: 该入口只服务宿主, 声明在 app 风味清单中 (docs/inrt-slim/ROADMAP.md P1.1).
        assertTrue("not in the main manifest", "external.open.CreateScriptActivity" !in locate("src/main/AndroidManifest.xml").readText())
        val manifest = locate("src/app/AndroidManifest.xml").readText().replace("\r\n", "\n")
        val start = manifest.indexOf("android:name=\"org.autojs.autojs.external.open.CreateScriptActivity\"")
        assertTrue("CreateScriptActivity is declared", start >= 0)
        val block = manifest.substring(start, manifest.indexOf("</activity>", start))
        assertTrue(block.contains("android:exported=\"true\""))
        assertTrue(block.contains("android:permission=\"org.autojs.permission.PLUGIN\""))
        assertTrue(block.contains("<action android:name=\"org.autojs.autojs.action.CREATE_SCRIPT\" />"))
        assertTrue(block.contains("<category android:name=\"android.intent.category.DEFAULT\" />"))
    }

    private fun compact(text: String): String = text.filterNot { it.isWhitespace() }

    private fun locate(relative: String): File =
        listOf(File(relative), File("app", relative)).firstOrNull(File::isFile) ?: error("$relative not found from ${File("").absolutePath}")
}
