package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.plugin.center.download.PluginDownloadManagerTest.FakeFetcher
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManagerTest.FakeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P3.5: a reinstall of a lower matched version downloads and checks the package first, asks for the
 * uninstallation only then (and only on a shown page), and installs the stored package once the plugin is gone, without a
 * second download; the package stays in use for the retention rules meanwhile, and a cancelled download ends the plan.
 * zh-CN: plugin-center P3.5: 较低配套版本的重新安装先下载并校验安装包, 之后才请求卸载 (且只在显示中的页面上), 插件移除后无需再次下载即安装仓库中的安装包;
 * 期间安装包对保留规则保持使用中, 下载被取消即结束计划.
 */
class PluginReinstallPlansTest {

    private val dispatcher = ManualDispatcher()
    private val fetcher = FakeFetcher()
    private val store = FakeStore()
    private val handed = mutableListOf<PluginDownloadManager.ReadyPackage>()
    private val manager = PluginDownloadManager(fetcher, store, dispatcher.scope).also { m ->
        m.readyHandler = PluginDownloadManager.ReadyHandler { handed += it }
    }
    private val inUse = HashMap<String, Int>()
    private val installed = HashSet<String>()
    private val uninstallAsked = mutableListOf<String>()
    private var pageShown = true
    private val plans = PluginReinstallPlans(
        manager = manager,
        store = object : PluginReinstallPlans.Store {
            override fun markInUse(key: String) {
                inUse[key] = (inUse[key] ?: 0) + 1
            }

            override fun releaseInUse(key: String) {
                inUse[key] = (inUse[key] ?: 0) - 1
            }

            override fun hasPackage(key: String) = store.entry(key)?.hasPackage == true
        },
        device = { it in installed },
        uninstaller = { packageName -> pageShown.also { if (it) uninstallAsked += packageName } },
        scope = dispatcher.scope,
    )

    private val request = PluginDownloadRequest(
        packageName = "a", title = "a", url = "https://example.com/a-1.apk", sha256 = "d".repeat(64), sizeBytes = 1000L, versionCode = 1L,
    )

    @Test
    fun theUninstallationIsAskedOnlyAfterTheDownloadAndTheStoredPackageInstallsAfterIt() {
        installed += "a"
        plans.start(request)
        dispatcher.runCurrent()
        assertTrue("Nothing is uninstalled before the package is there", uninstallAsked.isEmpty())
        assertEquals("The package is held for the retention rules", 1, inUse[request.key])
        fetcher.single().ready()
        dispatcher.runCurrent()
        assertTrue("A downloaded downgrade is not installed over the plugin", handed.isEmpty())
        assertEquals(listOf("a"), uninstallAsked)
        assertTrue(plans.isPlanned("a"))
        // The uninstallation was confirmed. zh-CN: 卸载已确认.
        installed -= "a"
        store.put(request.key, "a", versionCode = 1L, packageBytes = 1000L)
        assertTrue(plans.onUninstalled("a"))
        assertFalse(plans.isPlanned("a"))
        dispatcher.runCurrent()
        assertEquals("The stored package is checked again, not downloaded", 2, fetcher.calls.size)
        fetcher.calls.last().ready(reused = true)
        dispatcher.runCurrent()
        assertEquals("The package goes to the installation", listOf(request.key), handed.map { it.request.key })
        assertEquals("The plan let the package go", 0, inUse[request.key])
    }

    @Test
    fun withoutAShownPageThePlanWaitsAndResumesWhenThePluginIsGone() {
        installed += "a"
        pageShown = false
        plans.start(request)
        dispatcher.runCurrent()
        fetcher.single().ready()
        dispatcher.runCurrent()
        assertTrue(uninstallAsked.isEmpty())
        assertTrue(plans.isPlanned("a"))
        // A page shown again while the plugin is still installed changes nothing. zh-CN: 插件仍在时页面再次显示不改变任何内容.
        plans.resume()
        assertTrue(plans.isPlanned("a"))
        // The plugin was uninstalled while no page was shown; the next shown page installs it. zh-CN: 插件在没有页面显示时被卸载; 下一次显示的页面安装它.
        installed -= "a"
        plans.resume()
        assertFalse(plans.isPlanned("a"))
        dispatcher.runCurrent()
        assertEquals(2, fetcher.calls.size)
    }

    @Test
    fun aCancelledDownloadEndsThePlan() {
        installed += "a"
        plans.start(request)
        dispatcher.runCurrent()
        manager.cancel("a")
        dispatcher.runCurrent()
        assertFalse(plans.isPlanned("a"))
        assertTrue(uninstallAsked.isEmpty())
        assertEquals(0, inUse[request.key])
        assertFalse("A broadcast without a plan installs nothing", plans.onUninstalled("a"))
    }

    @Test
    fun aPluginAlreadyGoneInstallsRightAfterTheDownload() {
        plans.start(request)
        dispatcher.runCurrent()
        fetcher.single().ready()
        dispatcher.runCurrent()
        assertTrue(uninstallAsked.isEmpty())
        assertFalse(plans.isPlanned("a"))
        dispatcher.runCurrent()
        assertEquals(2, fetcher.calls.size)
    }
}
