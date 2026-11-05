package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.camera.CameraPluginHost
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.plugin.camera.api.CameraPluginActions
import org.autojs.plugin.camera.api.CameraPluginIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The 3-Prism Camera package exports an INFO and a CAMERA service (3-Prism Camera roadmap P1.3). The Plugin Center keys
 * its entry by the common INFO endpoint and probes the package through the CAMERA service, which both discovery tables
 * of [InstalledPluginRepository] list; the plugin is enabled by default and listed under the image category of the
 * install wizard (appendix D Q1) once the official index lists it (Q10). The manifest queries the package and the CAMERA
 * service with its category.
 *
 * zh-CN: 3-Prism Camera 包导出 INFO 与 CAMERA 服务 (3-Prism Camera 路线图 P1.3). 插件中心以公共 INFO 端点为条目键, 并经 CAMERA 服务探测该包,
 * [InstalledPluginRepository] 的两张发现表都列出该服务; 插件默认启用, 官方索引收录后列在安装向导的图像分类下 (附录 D Q1, Q10). 清单查询该包以及带分类的
 * CAMERA 服务.
 */
class PluginCenterCameraRegistrationTest {

    @Test
    fun engineResolvesToTheCameraServiceAction() {
        assertEquals("org.autojs.plugin.CAMERA", CameraPluginHost.ACTION_CAMERA)
        assertEquals(CameraPluginActions.CAMERA, PluginCenterViewModel.serviceActionFromEngine(CameraPluginIds.ENGINE))
        assertEquals(CameraPluginActions.CAMERA, PluginCenterViewModel.serviceActionFromEngine(" Camera "))
        assertNull(PluginCenterViewModel.serviceActionFromEngine("camera-x"))
    }

    @Test
    fun bothDiscoveryTablesListTheCameraService() {
        val source = compact(locate("src/main/java/org/autojs/autojs/core/plugin/center/InstalledPluginRepository.kt").readText())
        // The probe table: a package whose preferred endpoint is the CAMERA service is probed through CameraPluginHost.
        // zh-CN: 探测表: 首选端点为 CAMERA 服务的包经 CameraPluginHost 探测.
        assertTrue(source.contains("CameraPluginHost.ACTION_CAMERA->CameraPluginHost.discover(context,packageName)"))
        assertTrue(source.contains("serviceAction=CameraPluginHost.ACTION_CAMERA)"))
        // The declared-service table: the CAMERA service is queried with its category.
        // zh-CN: 声明服务表: 以分类查询 CAMERA 服务.
        assertTrue(source.contains("ServiceQuery(action=CameraPluginHost.ACTION_CAMERA,category=CameraPluginActions.SERVICE_CATEGORY,)"))
    }

    @Test
    fun theCommonInfoEndpointWinsForTheTwoServicePackage() {
        assertNull(PluginDiscoveryEndpointPolicy.selectAction(listOf(CameraPluginActions.CAMERA, null)))
    }

    @Test
    fun thePluginIsEnabledByDefault() {
        assertTrue(PluginDefaultEnabledPolicy.isEnabledByDefault(CameraPluginIds.ENGINE))
    }

    @Test
    fun theInstallWizardListsThePluginUnderImage() {
        val entry = PluginInstallWizardCatalog.find(CameraPluginIds.OFFICIAL_PACKAGE_NAME)
        assertEquals(PluginInstallWizardCategory.IMAGE, entry?.category)
        assertEquals("Three Prism Camera", entry?.fallbackTitle)
        assertFalse(entry?.inStandard == true)
        assertFalse(entry?.inMinimal == true)
    }

    @Test
    fun theWizardRowAppearsUnderImageOnceTheOfficialIndexListsThePlugin() {
        val packageName = CameraPluginIds.OFFICIAL_PACKAGE_NAME
        val indexed = PluginIndexEntry(packageName = packageName, title = "", source = PluginIndexSource.OFFICIAL)
        val item = PluginInstallWizardLoader.buildItems(listOf(indexed), { it == packageName }, listOf("arm64-v8a"), 4096L).single()
        assertEquals(PluginInstallWizardCategory.IMAGE, item.category)
        assertEquals("Three Prism Camera", item.title)
        assertTrue(item.isInstalled)
        // The wizard builds rows only for catalog entries the official index lists, so the row is missing until the plugin
        // is published (appendix D Q10); the Plugin Center lists the installed plugin regardless.
        // zh-CN: 向导只为官方索引列出的目录条目建行, 插件发布前没有这一行 (附录 D Q10); 插件中心照常列出已安装的插件.
        val others = PluginIndexEntry(packageName = "io.github.supermonster003.autojs6.plugin.opencv", title = "OpenCV", source = PluginIndexSource.OFFICIAL)
        assertTrue(PluginInstallWizardLoader.buildItems(listOf(others), { true }, listOf("arm64-v8a"), 4096L).none { it.packageName == packageName })
    }

    @Test
    fun theManifestQueriesTheServiceAndThePackage() {
        val lines = locate("src/main/AndroidManifest.xml").readLines().map { it.trim() }
        val queries = lines.subList(lines.indexOf("<queries>"), lines.indexOf("</queries>"))
        val action = queries.indexOf("<action android:name=\"${CameraPluginActions.CAMERA}\" />")
        assertTrue("the CAMERA intent is queried", action >= 0)
        assertEquals("<category android:name=\"${CameraPluginActions.SERVICE_CATEGORY}\" />", queries[action + 1])
        assertTrue(queries.contains("<package android:name=\"${CameraPluginIds.OFFICIAL_PACKAGE_NAME}\" />"))
    }

    private fun compact(text: String): String = text.filterNot { it.isWhitespace() }

    private fun locate(relative: String): File =
        listOf(File(relative), File("app", relative)).firstOrNull(File::isFile) ?: error("$relative not found from ${File("").absolutePath}")
}
