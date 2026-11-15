package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CompletableDeferred
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManager.ReadyPackage
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManagerTest.FakeFetcher
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManagerTest.FakeStore
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Downloaded
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Failed
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Idle
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Installing
import org.autojs.autojs.core.plugin.center.download.PluginInstallCoordinator.RouteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * plugin-center P2.2 (T7, D5, D10): the install coordinator with a fake route, fake checks and a fake device, stepped by a
 * manual dispatcher: a success deletes the package, a failure keeps it with its reason, an update counts by its version
 * code, nothing installs while no Plugin Center page is shown, a refused package leaves the store, installations run one at
 * a time, and a download that asks for its installation goes all the way through the manager.
 *
 * zh-CN: plugin-center P2.2 (T7, D5, D10): 用假安装路径, 假校验与假设备测试安装协调器, 由手动调度器逐步推进: 成功即删包, 失败保留并记原因,
 * 更新按版本号判定, 没有显示中的插件中心页面时不安装, 未通过校验的安装包移出仓库, 一次只装一个, 以及请求安装的下载经管理器完整走通.
 */
class PluginInstallCoordinatorTest {

    private val dispatcher = ManualDispatcher()
    private val fetcher = FakeFetcher()
    private val storeView = FakeStore()
    private val manager = PluginDownloadManager(fetcher, storeView, dispatcher.scope)
    private val store = FakeWrites()
    private val installed = HashMap<String, Long>()
    private var host: FakeHost? = FakeHost()
    private var problem: PluginPackageProblem? = null
    private val route = FakeRoute()
    private val coordinator = PluginInstallCoordinator(
        manager = manager,
        hosts = { host?.takeIf { it.isUsable } },
        verifier = { problem },
        route = route,
        device = { installed[it] },
        store = store,
        scope = dispatcher.scope,
    ).also { manager.readyHandler = it }

    @Test
    fun aFreshInstallationDeletesThePackage() {
        val ready = ready("a", version = 3)
        coordinator.onReady(ready)
        assertEquals(Installing(ready.target, waiting = true), manager.state("a"))
        dispatcher.runCurrent()
        assertEquals(Installing(ready.target, waiting = false), manager.state("a"))
        assertEquals(listOf(ready.target.key), store.inUse.toList())
        installed["a"] = 3L
        route.finish(RouteResult.Success)
        dispatcher.runCurrent()
        assertEquals(Idle, manager.state("a"))
        assertEquals(listOf(ready.target.key), store.removed)
        assertTrue("The key is released", store.inUse.isEmpty())
        assertFalse(coordinator.isBusy)
    }

    @Test
    fun aFailedInstallationKeepsThePackageWithItsReason() {
        val ready = ready("a")
        coordinator.onReady(ready)
        dispatcher.runCurrent()
        route.finish(RouteResult.Failure("Not confirmed"))
        dispatcher.runCurrent()
        assertEquals(Downloaded(ready.target, "Not confirmed"), manager.state("a"))
        assertTrue(store.removed.isEmpty())
        assertEquals(mapOf(ready.target.key to "Not confirmed"), store.failures)
    }

    @Test
    fun anUpdateCountsOnlyOnceTheVersionCodeIsReached() {
        installed["a"] = 4L
        val ready = ready("a", version = 5)
        coordinator.onReady(ready)
        dispatcher.runCurrent()
        // The installer says yes, the device still has version 4. zh-CN: 安装器报告成功, 设备上仍是版本 4.
        route.finish(RouteResult.Success)
        dispatcher.runCurrent()
        assertTrue(manager.state("a") is Downloaded)
        assertTrue((manager.state("a") as Downloaded).lastInstallFailure!!.contains("below 5"))
        assertTrue(store.removed.isEmpty())
        coordinator.onReady(ready)
        dispatcher.runCurrent()
        installed["a"] = 5L
        route.finish(RouteResult.Success)
        dispatcher.runCurrent()
        assertEquals(Idle, manager.state("a"))
        assertEquals(listOf(ready.target.key), store.removed)
        assertTrue(PluginInstallCoordinator.isSatisfied(6L, 5L))
        assertFalse(PluginInstallCoordinator.isSatisfied(null, null))
        assertTrue(PluginInstallCoordinator.isSatisfied(1L, null))
    }

    @Test
    fun nothingInstallsWhilePluginCenterIsNotShown() {
        host = null
        val ready = ready("a")
        coordinator.onReady(ready)
        dispatcher.runCurrent()
        assertEquals(Downloaded(ready.target), manager.state("a"))
        assertEquals(0, route.calls.size)
        // A page that is not started does not count either. zh-CN: 未处于 STARTED 的页面同样不算.
        host = FakeHost(usable = false)
        coordinator.onReady(ready)
        dispatcher.runCurrent()
        assertEquals(0, route.calls.size)
    }

    @Test
    fun aRefusedPackageLeavesTheStoreWithoutAnInstaller() {
        problem = PluginPackageProblem.UndeclaredSigner("a")
        val ready = ready("a")
        coordinator.onReady(ready)
        dispatcher.runCurrent()
        assertEquals(Failed(ready.target, PluginDownloadFailure.Package(problem!!)), manager.state("a"))
        assertEquals(listOf(ready.target.key), store.removed)
        assertEquals(0, route.calls.size)
        assertEquals("The page that was shown tells the user", listOf("a" to problem), route.refusals)
    }

    @Test
    fun installationsRunOneAtATimeAndTheQueueWaitsWhileTheFirstCoversThePage() {
        val a = ready("a")
        val b = ready("b")
        coordinator.onReady(a)
        dispatcher.runCurrent()
        // The installer of a covers the page; b finishes meanwhile and still joins the queue. zh-CN: a 的安装器盖住页面; 期间 b 下载完成, 仍进入队列.
        host!!.usable = false
        coordinator.onReady(b)
        dispatcher.runCurrent()
        assertEquals(Installing(b.target, waiting = true), manager.state("b"))
        assertEquals(listOf("a"), route.calls.map { it.packageName })
        host!!.usable = true
        installed["a"] = 1L
        route.finish(RouteResult.Success)
        dispatcher.runCurrent()
        assertEquals(listOf("a", "b"), route.calls.map { it.packageName })
        assertEquals(Installing(b.target, waiting = false), manager.state("b"))
        route.finish(RouteResult.Handed)
        dispatcher.runCurrent()
        assertEquals("The confirmation dialog took it, its outcome is not followed", Downloaded(b.target), manager.state("b"))
    }

    @Test
    fun aDownloadThatAsksForItsInstallationIsInstalledThroughTheManager() {
        val request = PluginDownloadRequest("a", "a", "https://example.com/a.apk", "ab".repeat(32), 1000L, 2L, installWhenReady = true)
        manager.enqueue(request)
        dispatcher.runCurrent()
        fetcher.single().ready()
        dispatcher.runCurrent()
        assertEquals(listOf("a"), route.calls.map { it.packageName })
        assertEquals(Installing(request.target, waiting = false), manager.state("a"))
        installed["a"] = 2L
        route.finish(RouteResult.Success)
        dispatcher.runCurrent()
        assertEquals(Idle, manager.state("a"))
        assertEquals(listOf(request.key), store.removed)
    }

    // ---- fakes ----

    private fun ready(name: String, version: Long = 1L): ReadyPackage {
        val request = PluginDownloadRequest(name, name, "https://example.com/$name.apk", name.first().code.toString(16).repeat(32), 1000L, version)
        return ReadyPackage(request, File("package.apk"), request.sha256, 1000L, reused = false)
    }

    private class FakeHost(var usable: Boolean = true) : PluginInstallCoordinator.InstallHost {
        override val isUsable: Boolean get() = usable
    }

    private class FakeRoute : PluginInstallCoordinator.Route {
        val calls = mutableListOf<PluginDownloadRequest>()
        val refusals = mutableListOf<Pair<String, PluginPackageProblem>>()
        private var pending: CompletableDeferred<RouteResult>? = null

        fun finish(result: RouteResult) {
            pending!!.complete(result)
        }

        override suspend fun install(ready: ReadyPackage, host: PluginInstallCoordinator.InstallHost): RouteResult {
            calls += ready.request
            return CompletableDeferred<RouteResult>().also { pending = it }.await()
        }

        override fun refused(ready: ReadyPackage, host: PluginInstallCoordinator.InstallHost, problem: PluginPackageProblem) {
            refusals += ready.request.packageName to problem
        }
    }

    private class FakeWrites : PluginInstallCoordinator.StoreWrites {
        val inUse = LinkedHashSet<String>()
        val removed = mutableListOf<String>()
        val failures = LinkedHashMap<String, String?>()

        override fun markInUse(key: String) {
            inUse += key
        }

        override fun releaseInUse(key: String) {
            inUse -= key
        }

        override fun remove(key: String) {
            removed += key
        }

        override fun recordInstallFailure(key: String, reason: String?) {
            failures[key] = reason
        }
    }
}
