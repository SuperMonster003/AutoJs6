package org.autojs.autojs.core.plugin.center

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The download sweep of developer options > clear plugin center cache keeps the packages that may still be in use.
 * zh-CN: 开发者选项 > 清理插件中心缓存 对下载目录的清扫会保留可能仍在使用的安装包.
 */
class PluginCenterCacheTest {

    private lateinit var dir: File

    private val now = 1_800_000_000_000L

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("plugin_dl_test").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun measureSplitsOldAndRecentDownloads() {
        file("old.apk", 300, now - PluginCenterCache.IN_USE_WINDOW_MILLIS - 1)
        file("nested/old.apk", 200, now - 2 * PluginCenterCache.IN_USE_WINDOW_MILLIS)
        file("recent.apk", 50, now - PluginCenterCache.IN_USE_WINDOW_MILLIS + 1_000)
        file("future.apk", 7, now + 60_000)

        val usage = PluginCenterCache.measureDownloads(dir, now)

        assertEquals(PluginCenterCache.Part.DOWNLOADS, usage.part)
        assertEquals(500L, usage.bytes)
        assertEquals(57L, usage.keptBytes)
    }

    @Test
    fun clearDeletesOnlyOldDownloadsAndEmptiedDirectories() {
        val old = file("old.apk", 300, now - PluginCenterCache.IN_USE_WINDOW_MILLIS - 1)
        val nestedOld = file("nested/old.apk", 200, now - 2 * PluginCenterCache.IN_USE_WINDOW_MILLIS)
        val recent = file("recent.apk", 50, now - 1_000)
        val keptNested = file("kept/recent.apk", 20, now - 1_000)

        val freed = PluginCenterCache.clearDownloads(dir, now)

        assertEquals(500L, freed)
        assertFalse(old.exists())
        assertFalse(nestedOld.exists())
        assertFalse(File(dir, "nested").exists())
        assertTrue(recent.exists())
        assertTrue(keptNested.exists())
        assertTrue(dir.isDirectory)
        assertEquals(70L, PluginCenterCache.measureDownloads(dir, now).keptBytes)
        assertEquals(0L, PluginCenterCache.measureDownloads(dir, now).bytes)
    }

    @Test
    fun missingDirectoryMeasuresAndClearsNothing() {
        val missing = File(dir, "absent")

        assertEquals(PluginCenterCache.Usage(PluginCenterCache.Part.DOWNLOADS, 0L, 0L), PluginCenterCache.measureDownloads(missing, now))
        assertEquals(0L, PluginCenterCache.clearDownloads(missing, now))
        assertFalse(missing.exists())
    }

    private fun file(path: String, size: Int, lastModified: Long): File = File(dir, path).apply {
        parentFile?.mkdirs()
        writeBytes(ByteArray(size))
        assertTrue(setLastModified(lastModified))
    }

}
