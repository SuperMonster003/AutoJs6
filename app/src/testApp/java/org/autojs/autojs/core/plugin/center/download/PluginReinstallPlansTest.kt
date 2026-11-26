package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManagerTest.FakeFetcher
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManagerTest.FakeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P3.5: a reinstall of a lower matched version downloads and checks the package first, asks for the
 * uninstallation only then (and only on a shown page), and installs the stored package once the plugin is gone, without a
 * second download; the package stays in use for the retention rules meanwhile, and a cancelled download ends the plan.
 * Q33 B: the plan is kept in the store and taken up again by a new process, and an uninstall dialog that returns with the
 * plugin still installed ends it.
 *
 * zh-CN: plugin-center P3.5: 较低配套版本的重新安装先下载并校验安装包, 之后才请求卸载 (且只在显示中的页面上), 插件移除后无需再次下载即安装仓库中的安装包;
 * 期间安装包对保留规则保持使用中, 下载被取消即结束计划. Q33 B: 计划保留在仓库中并由新进程重新接管, 卸载对话框返回而插件仍在时计划结束.
 */
class PluginReinstallPlansTest {

    /** One host process: its manager and plans, on the store and device shared by all processes of a test. zh-CN: 一个宿主进程: 其管理器与计划, 使用测试中各进程共享的仓库与设备. */
    private inner class Process {
        val dispatcher = ManualDispatcher()
        val fetcher = FakeFetcher()
        val handed = mutableListOf<PluginDownloadManager.ReadyPackage>()
        val inUse = HashMap<String, Int>()
        val manager = PluginDownloadManager(fetcher, store, dispatcher.scope).also { m ->
            m.readyHandler = PluginDownloadManager.ReadyHandler { handed += it }
        }
        val plans = PluginReinstallPlans(
            manager = manager,
            store = object : PluginReinstallPlans.Store {
                override fun markInUse(key: String) {
                    inUse[key] = (inUse[key] ?: 0) + 1
                }

                override fun releaseInUse(key: String) {
                    inUse[key] = (inUse[key] ?: 0) - 1
                }

                override fun hasPackage(key: String) = store.entry(key)?.hasPackage == true

                override fun savePlan(request: PluginDownloadRequest, plan: PluginPackageMeta.ReinstallPlan?) {
                    if (plan == null) saved.remove(request.key) else saved[request.key] = PluginReinstallPlans.SavedPlan(request, plan)
                }

                override fun savedPlans() = saved.values.toList()
            },
            device = { installed[it] },
            uninstaller = uninstaller,
            scope = dispatcher.scope,
            clock = { now },
        )

        fun resume() = runBlocking { plans.resume() }
    }

    private val store = FakeStore()
    private val saved = LinkedHashMap<String, PluginReinstallPlans.SavedPlan>()
    private val installed = HashMap<String, Long>()
    private var now = 1_800_000_000_000L
    private var pageShown = true
    private val uninstallAsked = mutableListOf<String>()
    private val collected = mutableListOf<String>()
    private val returned = HashMap<String, () -> Unit>()
    private val uninstaller = object : PluginReinstallPlans.Uninstaller {
        override suspend fun uninstall(packageName: String, onReturned: () -> Unit): Boolean {
            if (!pageShown) return false
            uninstallAsked += packageName
            returned[packageName] = onReturned
            return true
        }

        override fun collect(packageName: String, onReturned: () -> Unit) {
            collected += packageName
            returned[packageName] = onReturned
        }

        override fun forget(packageName: String) {
            returned.remove(packageName)
        }
    }

    private val request = PluginDownloadRequest(
        packageName = "a", title = "A", url = "https://example.com/a-1.apk", sha256 = "d".repeat(64), sizeBytes = 1000L, versionCode = 1L,
        signerSha256 = setOf("e".repeat(64)), confirmBeforeInstall = false,
    )

    /** The download of [process] finished: the package is in the store. zh-CN: [process] 的下载完成: 安装包已在仓库中. */
    private fun downloaded(process: Process) {
        store.put(request.key, "a", versionCode = 1L, packageBytes = 1000L)
        process.fetcher.calls.last().ready()
        process.dispatcher.runCurrent()
    }

    @Test
    fun theUninstallationIsAskedOnlyAfterTheDownloadAndTheStoredPackageInstallsAfterIt() {
        val p = Process()
        installed["a"] = 2L
        p.plans.start(request)
        p.dispatcher.runCurrent()
        assertTrue("Nothing is uninstalled before the package is there", uninstallAsked.isEmpty())
        assertEquals("The package is held for the retention rules", 1, p.inUse[request.key])
        assertEquals("The plan is kept in the store (Q33 B)", 2L, saved[request.key]?.plan?.replacesVersionCode)
        downloaded(p)
        assertTrue("A downloaded downgrade is not installed over the plugin", p.handed.isEmpty())
        assertEquals(listOf("a"), uninstallAsked)
        assertTrue(p.plans.isPlanned("a"))
        assertEquals(now, saved[request.key]?.plan?.uninstallAskedAt)
        // The uninstallation was confirmed. zh-CN: 卸载已确认.
        installed -= "a"
        returned.getValue("a").invoke()
        assertFalse(p.plans.isPlanned("a"))
        assertTrue("The plan left the store", saved.isEmpty())
        p.dispatcher.runCurrent()
        assertEquals("The stored package is checked again, not downloaded", 2, p.fetcher.calls.size)
        p.fetcher.calls.last().ready(reused = true)
        p.dispatcher.runCurrent()
        assertEquals("The package goes to the installation", listOf(request.key), p.handed.map { it.request.key })
        assertEquals("The plan let the package go", 0, p.inUse[request.key])
        assertFalse("A later broadcast finds no plan", p.plans.onUninstalled("a"))
    }

    @Test
    fun anUninstallDialogThatReturnsWithThePluginStillInstalledEndsThePlan() {
        val p = Process()
        installed["a"] = 2L
        p.plans.start(request)
        p.dispatcher.runCurrent()
        downloaded(p)
        assertEquals(listOf("a"), uninstallAsked)
        // The user cancelled the system dialog. zh-CN: 用户取消了系统对话框.
        returned.getValue("a").invoke()
        assertFalse(p.plans.isPlanned("a"))
        assertTrue(saved.isEmpty())
        assertEquals(0, p.inUse[request.key])
        assertEquals("The package rests as downloaded", PluginDownloadState.Downloaded(request.target), p.manager.state("a"))
        // An uninstallation from elsewhere later installs nothing. zh-CN: 之后在别处卸载不会触发安装.
        installed -= "a"
        assertFalse(p.plans.onUninstalled("a"))
        p.resume()
        p.dispatcher.runCurrent()
        assertEquals(1, p.fetcher.calls.size)
        assertTrue(p.handed.isEmpty())
        // "Reinstall" again: the stored package is checked, not downloaded, and the uninstallation is asked again.
        // zh-CN: 再点 "重新安装": 仓库中的安装包只校验不下载, 并再次请求卸载.
        installed["a"] = 2L
        p.plans.start(request)
        p.dispatcher.runCurrent()
        p.fetcher.calls.last().ready(reused = true)
        p.dispatcher.runCurrent()
        assertEquals(2, p.fetcher.calls.size)
        assertEquals(listOf("a", "a"), uninstallAsked)
        assertTrue(p.plans.isPlanned("a"))
    }

    @Test
    fun aPlanKeptInTheStoreGoesOnInANewProcess() {
        val first = Process()
        installed["a"] = 2L
        first.plans.start(request)
        first.dispatcher.runCurrent()
        downloaded(first)
        assertEquals(listOf("a"), uninstallAsked)
        // The process ends with the plan in the store; the plugin is uninstalled meanwhile (the dialog, or the system settings).
        // zh-CN: 进程结束, 计划留在仓库中; 期间插件被卸载 (对话框, 或系统设置).
        installed -= "a"
        val second = Process()
        assertFalse(second.plans.isPlanned("a"))

        second.resume()

        assertFalse("The restored plan went on", second.plans.isPlanned("a"))
        assertTrue(saved.isEmpty())
        second.dispatcher.runCurrent()
        val check = second.fetcher.single()
        assertEquals("The request is rebuilt from the store", request.copy(installWhenReady = true).toFetchRequest(), check.request)
        check.ready(reused = true)
        second.dispatcher.runCurrent()
        val ready = second.handed.single()
        assertEquals(request.key, ready.request.key)
        assertEquals("Its checks come back too (red line 1)", request.signerSha256, ready.request.signerSha256)
        assertFalse(ready.request.confirmBeforeInstall)
        assertEquals(0, second.inUse[request.key])
    }

    @Test
    fun aRestoredPlanWithThePluginStillInstalledWaitsAndCollectsTheDialogResult() {
        val first = Process()
        installed["a"] = 2L
        first.plans.start(request)
        first.dispatcher.runCurrent()
        downloaded(first)
        returned.clear()
        val second = Process()

        second.resume()

        assertTrue(second.plans.isPlanned("a"))
        assertEquals(1, second.inUse[request.key])
        assertEquals("A page recreated since the request picks up its result", listOf("a"), collected)
        assertTrue(second.fetcher.calls.isEmpty())
        // The dialog shown before the restart returns with the plugin still installed. zh-CN: 重启前显示的对话框返回, 插件仍在.
        returned.getValue("a").invoke()
        assertFalse(second.plans.isPlanned("a"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aKeptPlanEndsAtTheProcessStartWithoutItsPackageAfterAVersionChangeOrWhenTooOld() {
        fun keep(name: String, packageBytes: Long, replaces: Long, plannedAt: Long): PluginDownloadRequest {
            val r = request.copy(packageName = name, url = "https://example.com/$name-1.apk", sha256 = name.repeat(64).take(64))
            store.put(r.key, name, versionCode = 1L, packageBytes = packageBytes, partBytes = if (packageBytes == 0L) 10L else 0L)
            saved[r.key] = PluginReinstallPlans.SavedPlan(r, PluginPackageMeta.ReinstallPlan(plannedAt, name, replacesVersionCode = replaces))
            installed[name] = 2L
            return r
        }
        keep("b", packageBytes = 0L, replaces = 2L, plannedAt = now)
        keep("c", packageBytes = 1000L, replaces = 3L, plannedAt = now)
        keep("e", packageBytes = 1000L, replaces = 2L, plannedAt = now - PluginReinstallPlans.MAX_AGE_MILLIS - 1L)
        val kept = keep("f", packageBytes = 1000L, replaces = 2L, plannedAt = now - PluginReinstallPlans.MAX_AGE_MILLIS + 1L)
        val p = Process()

        p.resume()

        assertEquals("Ended: no package (b), another installed version (c), too old (e)", listOf(kept.key), saved.keys.toList())
        assertEquals(listOf("f"), listOf("b", "c", "e", "f").filter { p.plans.isPlanned(it) })
        assertTrue("No uninstallation was asked for the kept plan, so there is nothing to collect", collected.isEmpty())
    }

    @Test
    fun withoutAShownPageThePlanWaitsAndResumesWhenThePluginIsGone() {
        val p = Process()
        installed["a"] = 2L
        pageShown = false
        p.plans.start(request)
        p.dispatcher.runCurrent()
        downloaded(p)
        assertTrue(uninstallAsked.isEmpty())
        assertTrue(p.plans.isPlanned("a"))
        assertNull("Not asked yet", saved[request.key]?.plan?.uninstallAskedAt)
        // A page shown again while the plugin is still installed changes nothing. zh-CN: 插件仍在时页面再次显示不改变任何内容.
        p.resume()
        assertTrue(p.plans.isPlanned("a"))
        // The plugin was uninstalled while no page was shown; the next shown page installs it. zh-CN: 插件在没有页面显示时被卸载; 下一次显示的页面安装它.
        installed -= "a"
        p.resume()
        assertFalse(p.plans.isPlanned("a"))
        p.dispatcher.runCurrent()
        assertEquals(2, p.fetcher.calls.size)
    }

    @Test
    fun aCancelledDownloadEndsThePlan() {
        val p = Process()
        installed["a"] = 2L
        p.plans.start(request)
        p.dispatcher.runCurrent()
        assertNotNull(saved[request.key])
        p.manager.cancel("a")
        p.dispatcher.runCurrent()
        assertFalse(p.plans.isPlanned("a"))
        assertTrue(uninstallAsked.isEmpty())
        assertEquals(0, p.inUse[request.key])
        assertTrue(saved.isEmpty())
        assertFalse("A broadcast without a plan installs nothing", p.plans.onUninstalled("a"))
    }

    @Test
    fun aPluginAlreadyGoneInstallsRightAfterTheDownload() {
        val p = Process()
        p.plans.start(request)
        p.dispatcher.runCurrent()
        downloaded(p)
        assertTrue(uninstallAsked.isEmpty())
        assertFalse(p.plans.isPlanned("a"))
        p.dispatcher.runCurrent()
        assertEquals(2, p.fetcher.calls.size)
    }

    @Test
    fun theRequestOfAKeptPlanComesFromItsMetadata() {
        val meta = PluginReinstallPlans.baseMetaOf(request).copy(reinstall = PluginPackageMeta.ReinstallPlan(5L, "A", listOf("e".repeat(64)), confirmBeforeInstall = false))
        assertEquals(request, PluginReinstallPlans.savedPlanOf(meta)?.request)
        assertNull("A URL package has no plan", PluginReinstallPlans.savedPlanOf(meta.copy(key = PluginPackageKey.forUrl(request.url))))
        assertNull(PluginReinstallPlans.savedPlanOf(meta.copy(reinstall = null)))
    }
}
