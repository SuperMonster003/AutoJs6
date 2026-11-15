package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/companion/ROADMAP.md P4.2, T12: the scan of the agreed folders (no descent into subfolders, the suffix alone,
 * one result per file, the newest five) and the dismissed keys (path, size and modification time).
 *
 * zh-CN: ROADMAP P4.2, T12: 约定目录的扫描 (不进入子目录, 只看后缀, 每个文件一个结果, 最新的五个) 与已关掉的键 (路径, 大小与修改时间).
 */
class CompanionPackScannerTest {

    private val base = 1_700_000_000_000L

    private fun pack(dir: File, name: String, minutes: Int, bytes: Int = 10): File = File(dir, name).apply {
        parentFile.mkdirs()
        writeBytes(ByteArray(bytes) { it.toByte() })
        setLastModified(base + minutes * 60_000L)
    }

    @Test
    fun onlyTheFolderItselfAndOnlyTheSuffix() {
        val root = tempDir("scan-suffix")
        val download = File(root, "Download")
        pack(download, "a.aj6pack", 1)
        pack(download, "B.AJ6PACK", 2)
        pack(download, "c.aj6pack.zip", 3)
        pack(download, "d.zip", 4)
        pack(download, ".aj6pack", 5)
        pack(File(download, "sub"), "deep.aj6pack", 6)
        File(download, "folder.aj6pack").mkdirs()

        val found = CompanionPackScanner.scan(listOf(download))
        assertEquals(listOf("B.AJ6PACK", "a.aj6pack"), found.map { it.name })
        assertTrue(found.all { it.folder == download.path })
        assertTrue(CompanionPackScanner.hasPackSuffix("x.Aj6Pack"))
        assertFalse(CompanionPackScanner.hasPackSuffix(".aj6pack"))
        assertFalse(CompanionPackScanner.hasPackSuffix("x.aj6pack.part"))
    }

    @Test
    fun theNewestFiveAcrossFoldersOncePerFile() {
        val root = tempDir("scan-newest")
        val download = File(root, "Download")
        val work = File(root, "Scripts")
        (1..4).forEach { pack(download, "d$it.aj6pack", it) }
        (5..7).forEach { pack(work, "w$it.aj6pack", it) }
        // The same folders again (the working directory may be the download folder), by another path, and a missing one.
        val again = File(download, "../Download")
        val found = CompanionPackScanner.scan(listOf(download, work, again, File(root, "missing")))
        assertEquals(listOf("w7", "w6", "w5", "d4", "d3"), found.map { it.name.removeSuffix(".aj6pack") })
        assertEquals("one result per file", found.map { it.path }.toSet().size, found.size)
        assertEquals(download.path, found[3].folder)
        assertEquals(CompanionPackScanner.MAX_RESULTS, found.size)
        assertEquals(2, CompanionPackScanner.scan(listOf(download), limit = 2).size)
    }

    @Test
    fun dismissedFilesAreLeftOutAfterTheNewestAreTaken() {
        val root = tempDir("scan-dismissed")
        val dir = File(root, "Download")
        (1..7).forEach { pack(dir, "p$it.aj6pack", it) }
        val all = CompanionPackScanner.scan(listOf(dir))
        val dismissed = setOf(all[0].key, all[1].key)

        val left = CompanionPackScanner.scan(listOf(dir), dismissed)
        // The newest five are p7 - p3; without the dismissed p7 and p6, older packs do not move up.
        assertEquals(listOf("p5", "p4", "p3"), left.map { it.name.removeSuffix(".aj6pack") })
        assertTrue(CompanionPackScanner.scan(listOf(dir), all.map { it.key }.toSet()).isEmpty())

        // A replaced file (another size or time) is another file.
        val p7 = File(dir, "p7.aj6pack")
        pack(dir, "p7.aj6pack", 7, bytes = 20)
        val replaced = CompanionPackScanner.scan(listOf(dir), dismissed)
        assertEquals("p7.aj6pack", replaced.first().name)
        assertNotEquals(all[0].key, replaced.first().key)
        assertEquals(CompanionPackScanner.keyOf(p7.canonicalPath, 20, p7.lastModified()), replaced.first().key)
    }

    @Test
    fun dismissedKeysKeepTheLatestFifty() {
        val keys = (1..60).map { "k$it" }
        val merged = CompanionPackDiscovery.merge(emptyList(), keys)
        assertEquals(CompanionPackDiscovery.MAX_DISMISSED, merged.size)
        assertEquals("k11", merged.first())
        assertEquals("k60", merged.last())
        // A key dismissed again moves to the end instead of being listed twice.
        val again = CompanionPackDiscovery.merge(listOf("a", "b", "c"), listOf("a", "d"))
        assertEquals(listOf("b", "c", "a", "d"), again)
    }
}
