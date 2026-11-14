package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.WorkerThread
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.cache.DiskCache
import org.autojs.autojs.core.plugin.center.download.PluginPackageStore
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import java.io.File

/**
 * The rebuildable caches of the plugin center, measured and cleared by developer options > clear plugin center cache:
 * the online index, the snapshot of installed plugin metadata, the downloaded packages and the icons (the remote icon
 * caches of the list and the information dialog, and the Glide caches they load through, which script UI images share).
 * Each owner keeps the knowledge of its files; this object only adds them up.
 *
 * zh-CN: 插件中心可重建的缓存, 由 开发者选项 > 清理插件中心缓存 统计与清理: 在线索引, 已安装插件元数据快照, 下载的安装包
 * 与图标 (列表与信息对话框的远程图标缓存, 以及它们所经由的 Glide 缓存, 脚本界面的图片共用这份缓存). 各文件的位置由其所属类掌握,
 * 本对象只负责汇总.
 *
 * Created by Claude (Opus 5.5) on Nov 5, 2026.
 */
object PluginCenterCache {

    /** One cache shown in the confirmation dialog. zh-CN: 确认对话框中列出的一项缓存. */
    enum class Part { ONLINE_INDEX, INSTALLED_METADATA, DOWNLOADS, IMAGES }

    /**
     * The usage of one [part]: [bytes] can be cleared, [keptBytes] are kept because they may still be in use.
     * zh-CN: 一项缓存 [part] 的占用: [bytes] 可以清理, [keptBytes] 可能仍在使用而保留.
     */
    data class Usage(val part: Part, val bytes: Long, val keptBytes: Long = 0L)

    /**
     * Downloaded packages used within this window may still be read by an install session (the system installer
     * is awaited as long), so they are kept, like the packages the store has in use (plugin-center P1.5).
     * zh-CN: 在此时间窗内用过的安装包可能仍被安装会话读取 (系统安装器最多等待这么久), 因此与安装包仓库正在使用的安装包一样保留 (plugin-center P1.5).
     */
    const val IN_USE_WINDOW_MILLIS = PackageInstallRouter.SYSTEM_INSTALL_AWAIT_MILLIS

    /** Measures every [Part] in the order of the enum. zh-CN: 按枚举顺序统计每一项 [Part]. */
    @WorkerThread
    fun measure(context: Context): List<Usage> {
        val app = context.applicationContext
        return listOf(
            Usage(Part.ONLINE_INDEX, PluginIndexRepository.cacheFiles(app).sumOf { sizeOf(it) }),
            Usage(Part.INSTALLED_METADATA, sizeOf(InstalledPluginMetadataStore.cacheFile(app))),
            measureDownloads(PluginPackageStores.store(app)),
            Usage(Part.IMAGES, sizeOf(imageCacheDir(app))),
        )
    }

    /**
     * Clears every [Part], keeping the downloads in use or used within [IN_USE_WINDOW_MILLIS], and drops the memory caches.
     * Returns the freed bytes.
     * zh-CN: 清理每一项 [Part] (保留正在使用或 [IN_USE_WINDOW_MILLIS] 内用过的安装包) 并丢弃内存缓存. 返回释放的字节数.
     */
    @WorkerThread
    fun clear(context: Context): Long {
        val app = context.applicationContext
        var freed = PluginIndexRepository.clearCache(app)
        freed += InstalledPluginMetadataStore.clear(app)
        freed += clearDownloads(PluginPackageStores.store(app))
        val imageDir = imageCacheDir(app)
        val imageBytes = sizeOf(imageDir)
        // Glide requires a background thread for the disk cache. zh-CN: Glide 要求在后台线程清理磁盘缓存.
        Glide.get(app).clearDiskCache()
        freed += (imageBytes - sizeOf(imageDir)).coerceAtLeast(0L)
        clearMemoryCaches(app)
        return freed
    }

    /**
     * Drops the remote icon caches and the Glide memory cache (on the main thread, as Glide requires).
     * zh-CN: 丢弃远程图标缓存与 Glide 内存缓存 (按 Glide 的要求在主线程进行).
     */
    fun clearMemoryCaches(context: Context) {
        val app = context.applicationContext
        PluginCenterItemViewHolder.clearRemoteIconCache()
        PluginInfoDialogManager.clearRemoteIconCache()
        val mainLooper = Looper.getMainLooper()
        if (Looper.myLooper() == mainLooper) {
            Glide.get(app).clearMemory()
        } else {
            Handler(mainLooper).post { Glide.get(app).clearMemory() }
        }
    }

    /**
     * Measures the package store: entries in use or used within [IN_USE_WINDOW_MILLIS] count as kept; files of the old
     * flat layout can be cleared.
     * zh-CN: 统计安装包仓库: 正在使用或 [IN_USE_WINDOW_MILLIS] 内用过的条目计为保留; 旧平铺布局的文件可以清理.
     */
    internal fun measureDownloads(store: PluginPackageStore): Usage {
        val (bytes, keptBytes) = store.measure(IN_USE_WINDOW_MILLIS)
        return Usage(Part.DOWNLOADS, bytes, keptBytes)
    }

    /**
     * Deletes what [measureDownloads] counts as clearable; the store directory itself stays. Returns the freed bytes.
     * zh-CN: 删除 [measureDownloads] 计为可清理的内容, 仓库目录本身保留. 返回释放的字节数.
     */
    internal fun clearDownloads(store: PluginPackageStore): Long = store.clear(IN_USE_WINDOW_MILLIS)

    private fun filesIn(dir: File): List<File> =
        if (dir.isDirectory) dir.walkTopDown().filter { it.isFile }.toList() else emptyList()

    private fun sizeOf(file: File): Long = when {
        file.isFile -> file.length()
        file.isDirectory -> filesIn(file).sumOf { it.length() }
        else -> 0L
    }

    // The default disk cache of Glide (the app has no Glide module that moves it); the path is not created here.
    // zh-CN: Glide 的默认磁盘缓存 (应用没有改变其位置的 Glide 模块); 此处不创建该目录.
    private fun imageCacheDir(context: Context) = File(context.cacheDir, DiskCache.Factory.DEFAULT_DISK_CACHE_DIR)

}
