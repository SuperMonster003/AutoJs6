package org.autojs.autojs.core.plugin.center.update

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.download.PluginDownloadRequest
import org.autojs.autojs.core.plugin.center.download.PluginPackageMeta
import org.autojs.autojs.core.plugin.center.download.PluginPackageRetention
import org.autojs.autojs.core.plugin.center.download.PluginPackageStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P6.2 (D9, T13, T15): what a prefetch run downloads. The scope is the updatable set "Update all" ticks by
 * default (installed plugins whose update check is on, no reinstall below the installed version, nothing that may not fit
 * the device; a switched-off plugin is included, D15). The budget is what the store limit leaves free: nothing stored is
 * evicted for a prefetch, a `.part` counts only what it still lacks, a stored package needs nothing.
 * zh-CN: plugin-center P6.2 (D9, T13, T15): 一次预下载运行要下载的内容. 范围是 "全部更新" 默认勾选的可更新集合 (已安装且检查更新开着的插件, 不含低于已安装版本的重装,
 * 不含可能不适用本机的更新; 已关闭的插件包含在内, D15). 预算是仓库上限剩下的空间: 不为预下载驱逐任何已存内容, `.part` 只计仍缺少的部分, 已存的安装包不需要空间.
 */
class PluginUpdatePrefetchPlanTest {

    private val arm64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")

    private fun item(
        name: String,
        update: Long? = 20L,
        downgrade: Boolean = false,
        abis: List<String>? = null,
        enabled: Boolean = true,
        sha256: String? = name.first().toString().repeat(64),
        installed: Boolean = true,
    ) = PluginCenterItem(
        title = name, packageName = "org.example.$name", versionName = "1.0", versionCode = 10L, isInstalled = installed,
        updatableVersionName = update?.let { "v$it" }, updatableVersionCode = update, updatableApkUrl = "https://example.com/$name-$update.apk",
        updatableApkSha256 = sha256, updatableApkSizeBytes = 1_000L, requiresDowngradeReinstall = downgrade,
        supportedAbis = abis, isEnabled = enabled,
    )

    private fun request(name: String, size: Long? = 1_000L) = PluginDownloadRequest(
        packageName = "org.example.$name", title = name, url = "https://example.com/$name-20.apk", sha256 = name.first().toString().repeat(64),
        sizeBytes = size, versionCode = 20L,
    )

    private fun stored(request: PluginDownloadRequest, packageBytes: Long = 0L, partBytes: Long = 0L, origin: PluginPackageMeta.Origin = PluginPackageMeta.Origin.USER) =
        PluginPackageStore.EntryInfo(
            key = request.key,
            meta = PluginPackageMeta(key = request.key, packageName = request.packageName, versionCode = 20L, origin = origin),
            packageBytes = packageBytes, partBytes = partBytes,
            packageModified = if (packageBytes > 0) 1L else 0L, partModified = if (partBytes > 0) 1L else 0L,
        )

    @Test
    fun thePrefetchTakesWhatUpdateAllTicksByDefault() {
        val items = listOf(
            item("a"),
            item("b", enabled = false),
            item("c", update = 5L, downgrade = true),
            item("d", abis = listOf("x86_64")),
            item("e", sha256 = null),
            item("f", installed = false),
        )
        val set = PluginUpdatableSet.of(items, { it != "org.example.g" }, arm64, 4096L)
        val targets = PluginUpdatePrefetchPlan.targets(set).map { it.packageName.removePrefix("org.example.") }
        assertEquals("a switched-off plugin is included (D15); a reinstall, an update that may not fit and one without a SHA-256 are not", listOf("a", "b"), targets)
        val off = PluginUpdatableSet.of(listOf(item("g")), { it != "org.example.g" }, arm64, 4096L)
        assertTrue("A plugin whose update check is off is not prefetched (D9)", PluginUpdatePrefetchPlan.targets(off).isEmpty())
    }

    @Test
    fun aPrefetchRequestIsTheRowsRequestWithoutInstallation() {
        val row = request("a").copy(installWhenReady = true, confirmBeforeInstall = false)
        val prefetch = PluginUpdatePrefetchPlan.prefetchOf(row)
        assertEquals("The same package as the row's update (P6.3)", row.key, prefetch.key)
        assertEquals(PluginPackageMeta.Origin.PREFETCH, prefetch.origin)
        assertFalse(prefetch.installWhenReady)
        assertEquals(row.url, prefetch.url)
        assertFalse(prefetch.confirmBeforeInstall)
    }

    @Test
    fun onlyTheRoomTheLimitLeavesIsUsedAndNothingIsEvicted() {
        val user = request("u")
        val a = request("a", size = 600L)
        val b = request("b", size = 500L)
        val c = request("c", size = 300L)
        // 2000 B limit, 1000 B held by a user package: 1000 B free; a (600) fits, b (500) not, c (300) fits.
        // zh-CN: 上限 2000 B, 用户的安装包占 1000 B: 剩 1000 B; a (600) 放得下, b (500) 放不下, c (300) 放得下.
        val plan = PluginUpdatePrefetchPlan.budget(listOf(a, b, c), listOf(stored(user, packageBytes = 1000L)), maxTotalBytes = 2000L)
        assertEquals(1000L, plan.freeBytes)
        assertEquals(listOf(a, c), plan.fetch)
        assertEquals(listOf(b), plan.noRoom)
        // A full store prefetches nothing rather than evicting. zh-CN: 仓库已满时不预下载, 而不是驱逐.
        val full = PluginUpdatePrefetchPlan.budget(listOf(a), listOf(stored(user, packageBytes = 2500L)), maxTotalBytes = 2000L)
        assertEquals(0L, full.freeBytes)
        assertEquals(listOf(a), full.noRoom)
    }

    @Test
    fun aPartCountsOnlyWhatItLacksAndAStoredPackageNeedsNothing() {
        val a = request("a", size = 1000L)
        val b = request("b", size = 1000L)
        val c = request("c", size = null)
        // The .part of a (800 B) is already counted as stored: 1200 B free, a lacks 200 B, b needs 1000 B.
        // zh-CN: a 的 .part (800 B) 已计入已存: 剩 1200 B, a 缺 200 B, b 需要 1000 B.
        val plan = PluginUpdatePrefetchPlan.budget(listOf(a, b, c), listOf(stored(a, partBytes = 800L)), maxTotalBytes = 2000L)
        assertEquals(listOf(a, b), plan.fetch)
        assertEquals(listOf(c), plan.unknownSize)
        val again = PluginUpdatePrefetchPlan.budget(listOf(a, b), listOf(stored(a, packageBytes = 1000L, origin = PluginPackageMeta.Origin.PREFETCH)), maxTotalBytes = 2000L)
        assertEquals(listOf(a), again.stored)
        assertEquals(listOf(b), again.fetch)
    }

    @Test
    fun theDefaultLimitIsTheOneOfD3() {
        assertEquals(2L * 1024L * 1024L * 1024L, PluginPackageRetention.Limits().maxTotalBytes)
    }
}
