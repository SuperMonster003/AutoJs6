package org.autojs.autojs.core.plugin.center.download

import android.content.Context
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterProcessLogger
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * The process-wide plugin package store and its fetcher on `cacheDir/plugin_dl/` (plugin-center T1), and the cleanup
 * that applies the retention rules of D3 with the installed packages and the cached index. Cleanups run when Plugin
 * Center loads, after an index refresh, in the index sync task and after an installation; the first three are
 * throttled to one per [CLEANUP_INTERVAL_MILLIS].
 *
 * zh-CN: 进程级的插件安装包仓库及其下载器, 位于 `cacheDir/plugin_dl/` (plugin-center T1), 以及按已安装的包与缓存的索引执行 D3 保留规则的清理.
 * 清理在插件中心加载, 索引刷新后, 索引同步任务中与安装之后进行; 前三者节流为每 [CLEANUP_INTERVAL_MILLIS] 最多一次.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
object PluginPackageStores {

    private const val TAG = "PluginPackageStore"

    const val DIRECTORY_NAME = "plugin_dl"

    const val CLEANUP_INTERVAL_MILLIS = 60_000L

    private class Components(val store: PluginPackageStore, val fetcher: PluginPackageFetcher)

    @Volatile
    private var components: Components? = null

    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val lastCleanupAt = AtomicLong(0L)

    fun directory(context: Context): File = File(context.applicationContext.cacheDir, DIRECTORY_NAME)

    fun store(context: Context): PluginPackageStore = components(context).store

    fun fetcher(context: Context): PluginPackageFetcher = components(context).fetcher

    private fun components(context: Context): Components = components ?: synchronized(this) {
        components ?: run {
            val store = PluginPackageStore(directory(context), log = ::log)
            Components(store, PluginPackageFetcher(store, log = ::log))
        }.also { components = it }
    }

    /**
     * Applies the retention rules (D3) unless a throttled cleanup ran within [CLEANUP_INTERVAL_MILLIS]; [force] skips the throttle.
     * zh-CN: 执行保留规则 (D3), 除非 [CLEANUP_INTERVAL_MILLIS] 内已有一次节流的清理; [force] 不受节流限制.
     */
    suspend fun cleanup(context: Context, force: Boolean = false): PluginPackageStore.CleanupReport? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val last = lastCleanupAt.get()
        if (!force && now - last in 0 until CLEANUP_INTERVAL_MILLIS) return@withContext null
        if (!force && !lastCleanupAt.compareAndSet(last, now)) return@withContext null
        if (force) lastCleanupAt.set(now)
        val app = context.applicationContext
        val store = store(app)
        if (!store.root.exists()) return@withContext null
        val newest = runCatching {
            PluginIndexRepository().getCachedIndex(app, PluginIndexSource.entries.toSet())
                .groupBy { it.packageName }
                .mapValues { (_, entries) -> entries.flatMap { it.releases }.maxOfOrNull { it.versionCode } ?: 0L }
        }.getOrDefault(emptyMap())
        val packageManager = app.packageManager
        runCatching {
            store.cleanup(
                installedVersionCode = { name -> runCatching { PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(name, 0)) }.getOrNull() },
                newestIndexVersionCode = { name -> newest[name]?.takeIf { it > 0 } },
            )
        }.onFailure { log("Plugin package store cleanup failed: ${PluginPackageFetcher.describe(it)}") }.getOrNull()
            // The resting states of the download manager follow what the cleanup removed (T6).
            // zh-CN: 下载管理器的静止状态随清理删除的内容更新 (T6).
            ?.also { PluginDownloads.refresh(app) }
    }

    /** [cleanup] in the background. zh-CN: 在后台执行 [cleanup]. */
    fun cleanupInBackground(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        cleanupScope.launch { cleanup(app, force) }
    }

    /**
     * Records what the package of a URL download says about itself, for the retention rules.
     * zh-CN: 记录 URL 下载的安装包自身的信息, 供保留规则使用.
     */
    fun annotate(context: Context, key: String, packageName: String?, versionCode: Long?) {
        if (!PluginPackageKey.isSha256Key(key)) store(context).annotate(key, packageName, versionCode)
    }

    fun log(message: String) {
        Log.i(TAG, message)
        PluginCenterProcessLogger.i(message)
    }

}
