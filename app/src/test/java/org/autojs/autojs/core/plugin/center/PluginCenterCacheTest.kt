package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.download.PluginPackageFetcher
import org.autojs.autojs.core.plugin.center.download.PluginPackageStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Developer options > clear plugin center cache measures and clears the package store (plugin-center P1.5): packages in
 * use or used within the in-use window are kept, files of the old flat layout are cleared.
 * zh-CN: 开发者选项 > 清理插件中心缓存 统计与清理安装包仓库 (plugin-center P1.5): 正在使用或在使用窗口内用过的安装包保留, 旧平铺布局的文件被清理.
 */
class PluginCenterCacheTest {

    private lateinit var dir: File

    private var now = 1_800_000_000_000L

    private lateinit var store: PluginPackageStore

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("plugin_dl_test").toFile()
        store = PluginPackageStore(dir, clock = { now })
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun sha(n: Int) = n.toString(16).padStart(64, '0')

    /** A finished package of [size] bytes last used [ago] milliseconds before now. zh-CN: 大小为 [size], 在 [ago] 毫秒前最后使用的已完成安装包. */
    private fun entry(n: Int, size: Int, ago: Long): String {
        val saved = now
        now -= ago
        val request = PluginPackageFetcher.Request("https://example.org/$n.apk", sha(n), size.toLong())
        store.prepare(request)
        store.partFile(request.key).writeBytes(ByteArray(size))
        store.commit(request.key, sha(n), size.toLong())
        now = saved
        return request.key
    }

    private fun usage() = PluginCenterCache.measureDownloads(store)

    @Test
    fun measureSplitsOldAndRecentDownloads() {
        entry(1, 300, PluginCenterCache.IN_USE_WINDOW_MILLIS + 1)
        entry(2, 200, 2 * PluginCenterCache.IN_USE_WINDOW_MILLIS)
        entry(3, 50, PluginCenterCache.IN_USE_WINDOW_MILLIS - 1_000)
        File(dir, "legacy.apk").writeBytes(ByteArray(7))

        val usage = usage()

        assertEquals(PluginCenterCache.Part.DOWNLOADS, usage.part)
        // The metadata files count too; compare against the files themselves. zh-CN: 元数据文件也计入; 与文件本身比较.
        val metaBytes = { key: String -> File(store.entryDir(key), PluginPackageStore.META_FILE).length() }
        assertEquals(300L + 200L + 7L + metaBytes(sha(1)) + metaBytes(sha(2)), usage.bytes)
        assertEquals(50L + metaBytes(sha(3)), usage.keptBytes)
    }

    @Test
    fun clearDeletesOnlyEntriesNotInUse() {
        val old = entry(1, 300, PluginCenterCache.IN_USE_WINDOW_MILLIS + 1)
        val recent = entry(2, 50, 1_000)
        val busy = entry(3, 20, 10 * PluginCenterCache.IN_USE_WINDOW_MILLIS)
        val legacy = File(dir, "nested/old.apk").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(200)) }
        store.markInUse(busy)

        val freed = PluginCenterCache.clearDownloads(store)

        assertTrue(freed >= 500L)
        assertFalse(store.entryDir(old).exists())
        assertFalse(legacy.parentFile!!.exists())
        assertTrue(store.packageFile(recent).exists())
        assertTrue(store.packageFile(busy).exists())
        assertTrue(dir.isDirectory)
        assertEquals(0L, usage().bytes)
    }

    @Test
    fun missingDirectoryMeasuresAndClearsNothing() {
        val missing = PluginPackageStore(File(dir, "absent"), clock = { now })

        assertEquals(PluginCenterCache.Usage(PluginCenterCache.Part.DOWNLOADS, 0L, 0L), PluginCenterCache.measureDownloads(missing))
        assertEquals(0L, PluginCenterCache.clearDownloads(missing))
        assertFalse(missing.root.exists())
    }

}
