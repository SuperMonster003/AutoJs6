package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManager.Enqueued
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Downloaded
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Downloading
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Failed
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Idle
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Installing
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Partial
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Queued
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState.Verifying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * plugin-center P2.1 (T6): every state change of the download manager, driven step by step by a manual dispatcher and a
 * fake fetcher (no real time passes): queued, verifying a cached package, downloading with progress and retries,
 * downloaded, failed with the part kept, cancelled back to the part, the third download waiting, joins and replacements,
 * the hand-off of a package that asks for its installation, and the states rebuilt from the store after a process start.
 *
 * zh-CN: plugin-center P2.1 (T6): 用手动调度器与假下载器逐步驱动下载管理器的每一次状态变化 (没有真实时间流逝): 排队, 校验缓存的安装包,
 * 带进度与重试的下载, 已下载, 失败并保留部分, 取消后回到部分, 第三个下载等待, 合并与替换, 请求安装的安装包的移交, 以及进程启动后按仓库重建的状态.
 */
class PluginDownloadManagerTest {

    private val dispatcher = ManualDispatcher()
    private val fetcher = FakeFetcher()
    private val store = FakeStore()
    private val handed = mutableListOf<PluginDownloadManager.ReadyPackage>()
    private val manager = PluginDownloadManager(fetcher, store, dispatcher.scope).also { m ->
        m.readyHandler = PluginDownloadManager.ReadyHandler { handed += it }
    }

    @Test
    fun aDownloadGoesFromQueuedThroughDownloadingWithRetriesToDownloaded() {
        val request = request("a")
        assertEquals(Enqueued.STARTED, manager.enqueue(request))
        assertEquals(Queued(request.target), manager.state("a"))
        dispatcher.runCurrent()
        assertEquals(Downloading(request.target, 0L, 1000L), manager.state("a"))
        val call = fetcher.single()
        call.progress(400L, 1000L)
        assertEquals(Downloading(request.target, 400L, 1000L), manager.state("a"))
        val failure = PluginPackageFetcher.Failure(PluginPackageFetcher.FailureKind.NETWORK, "reset", request.url, "example.com", downloadedBytes = 450L)
        call.retry(1, 2_000L, failure)
        assertEquals(Downloading(request.target, 450L, 1000L, PluginDownloadState.Retry(1, 2, 2_000L, failure)), manager.state("a"))
        call.progress(450L, 1000L)
        assertNull((manager.state("a") as Downloading).retry)
        call.ready()
        dispatcher.runCurrent()
        assertEquals(Downloaded(request.target), manager.state("a"))
        assertTrue("A download that did not ask for its installation is not handed over", handed.isEmpty())
        assertFalse(manager.isRunning("a"))
    }

    @Test
    fun aCachedPackageIsVerifiedBeforeItIsUsed() {
        val request = request("a")
        store.put(request.key, "a", packageBytes = 1000L)
        manager.enqueue(request)
        dispatcher.runCurrent()
        assertEquals(Verifying(request.target, 0L, 1000L), manager.state("a"))
        fetcher.single().apply {
            verifying(500L, 1000L)
            assertEquals(Verifying(request.target, 500L, 1000L), manager.state("a"))
            ready(reused = true)
        }
        dispatcher.runCurrent()
        assertEquals(Downloaded(request.target), manager.state("a"))
    }

    @Test
    fun theThirdDownloadWaitsUntilOneOfTwoEnds() {
        val (a, b, c) = listOf(request("a"), request("b"), request("c"))
        listOf(a, b, c).forEach { manager.enqueue(it) }
        dispatcher.runCurrent()
        assertEquals(listOf("a", "b"), fetcher.calls.map { it.request.packageName })
        assertEquals(Queued(c.target), manager.state("c"))
        fetcher.calls[0].ready()
        dispatcher.runCurrent()
        assertEquals(listOf("a", "b", "c"), fetcher.calls.map { it.request.packageName })
        assertEquals(Downloading(c.target, 0L, 1000L), manager.state("c"))
        assertEquals(2, fetcher.calls.count { !it.result.isCompleted })
    }

    @Test
    fun cancellingKeepsThePartAndRestsAsPartial() {
        val request = request("a")
        store.put(request.key, "a", partBytes = 300L)
        manager.enqueue(request)
        dispatcher.runCurrent()
        assertEquals(Downloading(request.target, 300L, 1000L), manager.state("a"))
        fetcher.single().progress(600L, 1000L)
        store.put(request.key, "a", partBytes = 600L)
        assertTrue(manager.cancel("a"))
        dispatcher.runCurrent()
        assertTrue(fetcher.single().cancelFlag.get())
        assertEquals(Partial(request.target, 600L, 1000L), manager.state("a"))
        assertFalse(manager.isRunning("a"))
        assertFalse("Nothing runs any more", manager.cancel("a"))
    }

    @Test
    fun cancellingAQueuedDownloadWithoutAPartGoesBackToIdle() {
        val (a, b, c) = listOf(request("a"), request("b"), request("c"))
        listOf(a, b, c).forEach { manager.enqueue(it) }
        dispatcher.runCurrent()
        manager.cancel("c")
        dispatcher.runCurrent()
        assertEquals(Idle, manager.state("c"))
        assertFalse("c" in manager.states.value)
        fetcher.calls[0].ready()
        dispatcher.runCurrent()
        assertEquals("The cancelled one never starts", listOf("a", "b"), fetcher.calls.map { it.request.packageName })
    }

    @Test
    fun aFailureKeepsThePartForTheNextAttempt() {
        val request = request("a")
        manager.enqueue(request)
        dispatcher.runCurrent()
        val failure = PluginPackageFetcher.Failure(
            PluginPackageFetcher.FailureKind.HTTP_STATUS, "HTTP 503", request.url, "example.com", 503, downloadedBytes = 700L, totalBytes = 1000L, retries = 2,
        )
        fetcher.single().result.complete(PluginPackageFetcher.Outcome.Failed(failure))
        dispatcher.runCurrent()
        assertEquals(Failed(request.target, PluginDownloadFailure.Fetch(failure), 700L, 1000L), manager.state("a"))
        // The next attempt starts from the bytes of the part. zh-CN: 下一次尝试从部分的字节数开始.
        store.put(request.key, "a", partBytes = 700L)
        manager.enqueue(request)
        dispatcher.runCurrent()
        assertEquals(Downloading(request.target, 700L, 1000L), manager.state("a"))
    }

    @Test
    fun aSeenFailureRestsOnWhatTheStoreHolds() {
        val request = request("a")
        manager.enqueue(request)
        dispatcher.runCurrent()
        val failure = PluginPackageFetcher.Failure(PluginPackageFetcher.FailureKind.NETWORK, "reset", request.url, "example.com", downloadedBytes = 700L, totalBytes = 1000L)
        fetcher.single().result.complete(PluginPackageFetcher.Outcome.Failed(failure))
        dispatcher.runCurrent()
        store.put(request.key, "a", partBytes = 700L)
        // plugin-center P3.3: the row's failure ends once seen, the part waits for the next download. zh-CN: 行上的失败查看后结束, 部分等待下一次下载.
        assertTrue(manager.dismissFailure("a"))
        assertEquals(Partial(request.target, 700L, 1000L), manager.state("a"))
        assertFalse("Only a failure ends", manager.dismissFailure("a"))
        assertEquals(Partial(request.target, 700L, 1000L), manager.state("a"))
        // A failure without anything stored goes back to idle. zh-CN: 仓库中没有内容的失败回到空闲.
        val other = request("b")
        manager.enqueue(other)
        dispatcher.runCurrent()
        fetcher.calls.last().result.complete(PluginPackageFetcher.Outcome.Failed(failure.copy(url = other.url, downloadedBytes = 0L)))
        dispatcher.runCurrent()
        assertTrue(manager.dismissFailure("b"))
        assertEquals(Idle, manager.state("b"))
    }

    @Test
    fun aDeletedPackageSettlesBackToIdleButARunningDownloadIsLeftAlone() {
        val request = request("a")
        store.put(request.key, "a", versionCode = 1L, packageBytes = 1000L)
        manager.restore()
        assertTrue(manager.state("a") is Downloaded)
        // plugin-center P3.4 "Delete the package". zh-CN: plugin-center P3.4 "删除安装包".
        store.remove(request.key)
        manager.settle("a")
        assertEquals(Idle, manager.state("a"))
        manager.enqueue(request)
        dispatcher.runCurrent()
        manager.settle("a")
        assertTrue("A running download keeps its state", manager.state("a") is Downloading)
    }

    @Test
    fun aRequestForTheSameReleaseJoinsAndCanAskForTheInstallation() {
        val request = request("a")
        assertEquals(Enqueued.STARTED, manager.enqueue(request))
        dispatcher.runCurrent()
        assertEquals(Enqueued.JOINED, manager.enqueue(request.copy(installWhenReady = true)))
        dispatcher.runCurrent()
        assertEquals(1, fetcher.calls.size)
        fetcher.single().ready()
        dispatcher.runCurrent()
        assertEquals(listOf("a"), handed.map { it.request.packageName })
        assertEquals("Handed over as waiting for its installation", Installing(request.target, waiting = true), manager.state("a"))
        // A request during the installation joins it. zh-CN: 安装期间的请求并入安装.
        assertEquals(Enqueued.JOINED, manager.enqueue(request))
        assertEquals(1, fetcher.calls.size)
    }

    @Test
    fun anotherReleaseOfTheSamePluginReplacesTheRunningDownload() {
        val old = request("a", version = 1)
        val new = request("a", version = 2)
        manager.enqueue(old)
        dispatcher.runCurrent()
        assertEquals(Enqueued.STARTED, manager.enqueue(new))
        dispatcher.runCurrent()
        assertTrue(fetcher.calls[0].cancelFlag.get())
        assertEquals(new.key, fetcher.calls[1].request.key)
        assertEquals(Downloading(new.target, 0L, 1000L), manager.state("a"))
        fetcher.calls[1].ready()
        dispatcher.runCurrent()
        assertEquals(Downloaded(new.target), manager.state("a"))
    }

    @Test
    fun theStatesOfAnEndedProcessAreRebuiltFromTheStore() {
        val finished = request("finished", version = 3)
        val part = request("part", version = 3)
        val installed = request("installed", version = 5)
        val older = request("two", version = 6)
        val newer = request("two", version = 7)
        store.put(finished.key, "finished", versionCode = 3, packageBytes = 1000L, lastInstallFailure = "Not confirmed")
        store.put(part.key, "part", versionCode = 3, partBytes = 250L)
        store.put(installed.key, "installed", versionCode = 5, packageBytes = 1000L)
        store.installed["installed"] = 5L
        store.put(older.key, "two", versionCode = 6, packageBytes = 1000L)
        store.put(newer.key, "two", versionCode = 7, partBytes = 10L)
        store.put(PluginPackageKey.forUrl("https://example.com/url.apk"), "url", versionCode = 9, packageBytes = 1000L)
        manager.restore()
        assertEquals(Downloaded(finished.target.copy(url = null), "Not confirmed"), manager.state("finished"))
        assertEquals(Partial(part.target.copy(url = null), 250L, 1000L), manager.state("part"))
        assertEquals("An installed version is not offered again", Idle, manager.state("installed"))
        assertEquals("A finished package wins over a part", Downloaded(older.target.copy(url = null)), manager.state("two"))
        assertEquals("URL packages have no list row", Idle, manager.state("url"))
        // A running download keeps its state; a resting state the store no longer backs goes away.
        // zh-CN: 进行中的下载保留其状态; 仓库已不再支持的静止状态被移除.
        manager.enqueue(request("running"))
        store.remove(part.key)
        manager.restore()
        assertEquals(Queued(request("running").target), manager.state("running"))
        assertEquals(Idle, manager.state("part"))
    }

    @Test
    fun aPlannedPackageBelowTheInstalledVersionRestoresAsDownloaded() {
        // P3.5 / Q33 B: a reinstall plan kept in the metadata keeps its package below the installed version for the row.
        // zh-CN: P3.5 / Q33 B: 元数据中保留的重装计划使其低于已安装版本的安装包仍显示在行上.
        val planned = request("planned", version = 3)
        val plain = request("plain", version = 3)
        store.put(planned.key, "planned", versionCode = 3, packageBytes = 1000L, reinstall = PluginPackageMeta.ReinstallPlan(1L, "planned", replacesVersionCode = 5L))
        store.put(plain.key, "plain", versionCode = 3, packageBytes = 1000L)
        store.installed["planned"] = 5L
        store.installed["plain"] = 5L
        manager.restore()
        assertEquals(Downloaded(planned.target.copy(url = null)), manager.state("planned"))
        assertEquals("Without a plan a lower version is not offered", Idle, manager.state("plain"))
    }

    @Test
    fun aPrefetchNeverReplacesOrJoinsWhatTheUserStarted() {
        // T13: a prefetch only starts where nothing runs for the plugin. zh-CN: T13: 预下载只在该插件没有进行中的任务时开始.
        val user = request("a", version = 1)
        val prefetch = request("a", version = 2).copy(origin = PluginPackageMeta.Origin.PREFETCH)
        manager.enqueue(user)
        dispatcher.runCurrent()
        assertFalse(manager.enqueuePrefetch(prefetch))
        assertEquals(1, fetcher.calls.size)
        assertFalse(fetcher.single().cancelFlag.get())
        fetcher.single().ready()
        dispatcher.runCurrent()
        assertTrue("A resting state does not stop a prefetch", manager.enqueuePrefetch(prefetch))
        dispatcher.runCurrent()
        assertEquals(PluginPackageMeta.Origin.PREFETCH, fetcher.calls.last().request.origin)
        assertFalse("A second prefetch of a running one is skipped", manager.enqueuePrefetch(prefetch))
        fetcher.calls.last().ready()
        dispatcher.runCurrent()
        assertEquals(Downloaded(prefetch.target), manager.state("a"))
        assertTrue("A prefetched package is not installed", handed.isEmpty())
    }

    @Test
    fun aStoppedPrefetchLeavesItsDownloadUnlessTheUserJoinedIt() {
        val alone = request("a").copy(origin = PluginPackageMeta.Origin.PREFETCH)
        val joined = request("b").copy(origin = PluginPackageMeta.Origin.PREFETCH)
        assertTrue(manager.enqueuePrefetch(alone))
        assertTrue(manager.enqueuePrefetch(joined))
        dispatcher.runCurrent()
        fetcher.calls[0].progress(300L, 1000L)
        // The user taps the row's update of b while it is prefetched. zh-CN: 预下载 b 期间用户点了行上的更新.
        assertEquals(Enqueued.JOINED, manager.enqueue(request("b").copy(installWhenReady = true)))
        assertFalse("Another key is not this prefetch", manager.cancelPrefetch("a", request("a", version = 9).key))
        assertTrue(manager.cancelPrefetch("a", alone.key))
        assertFalse(manager.cancelPrefetch("b", joined.key))
        dispatcher.runCurrent()
        assertTrue(fetcher.calls[0].cancelFlag.get())
        assertFalse(fetcher.calls[1].cancelFlag.get())
        fetcher.calls[1].ready()
        dispatcher.runCurrent()
        assertEquals("The joined prefetch installs as the user asked", listOf("b"), handed.map { it.request.packageName })
        assertEquals("and its package becomes a user package", listOf(joined.key), store.claimed)
    }

    // ---- fakes ----

    private fun request(name: String, version: Long = 1L) = PluginDownloadRequest(
        packageName = name,
        title = name,
        url = "https://example.com/$name-$version.apk",
        sha256 = (name.hashCode().toLong() * 31 + version).toULong().toString(16).padStart(64, '0'),
        sizeBytes = 1000L,
        versionCode = version,
    )

    class FakeFetcher : PluginDownloadManager.Fetcher {
        inner class Call(val request: PluginPackageFetcher.Request, val cancelFlag: AtomicBoolean, val listener: PluginPackageFetcher.Listener) {
            val result = CompletableDeferred<PluginPackageFetcher.Outcome>()

            fun progress(bytes: Long, total: Long) = runBlocking { listener.onProgress(bytes, total) }

            fun verifying(bytes: Long, total: Long) = runBlocking { listener.onVerifying(bytes, total) }

            fun retry(retry: Int, delayMillis: Long, failure: PluginPackageFetcher.Failure) = runBlocking { listener.onRetry(retry, delayMillis, failure) }

            fun ready(reused: Boolean = false) {
                result.complete(PluginPackageFetcher.Outcome.Ready(request.key, File("package.apk"), request.key, 1000L, reused))
            }
        }

        val calls = mutableListOf<Call>()

        fun single(): Call = calls.single()

        override suspend fun fetch(request: PluginPackageFetcher.Request, cancelFlag: AtomicBoolean, listener: PluginPackageFetcher.Listener): PluginPackageFetcher.Outcome {
            val call = Call(request, cancelFlag, listener)
            calls += call
            return call.result.await()
        }
    }

    class FakeStore : PluginDownloadManager.StoreView {
        private val entries = LinkedHashMap<String, PluginPackageStore.EntryInfo>()
        val installed = HashMap<String, Long>()

        val claimed = mutableListOf<String>()

        fun put(
            key: String, packageName: String, versionCode: Long? = null, packageBytes: Long = 0L, partBytes: Long = 0L, lastInstallFailure: String? = null,
            reinstall: PluginPackageMeta.ReinstallPlan? = null,
        ) {
            val meta = PluginPackageMeta(
                key = key, packageName = packageName, versionCode = versionCode, sizeBytes = 1000L, lastInstallFailure = lastInstallFailure, lastUsedAt = 1L,
                reinstall = reinstall,
            )
            entries[key] = PluginPackageStore.EntryInfo(
                key, meta, packageBytes, partBytes,
                packageModified = if (packageBytes > 0) 1L else 0L,
                partModified = if (partBytes > 0) 1L else 0L,
            )
        }

        fun remove(key: String) {
            entries.remove(key)
        }

        override fun entries() = entries.values.toList()

        override fun entry(key: String) = entries[key]

        override fun installedVersionCode(packageName: String) = installed[packageName]

        override fun claimForUser(key: String) {
            claimed += key
        }
    }
}
