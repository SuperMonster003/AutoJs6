package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionFileWriter.Failure
import org.autojs.autojs.core.companion.CompanionFileWriter.Outcome
import org.autojs.autojs.core.companion.CompanionPackManifest.FileEntry
import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.CompanionPackTestKit.readerOf
import org.autojs.autojs.core.companion.CompanionPackTestKit.sha256
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.autojs.autojs.testing.SymbolicLinkAssumptions.assumeCanonicalFileResolvesSymbolicLinks
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * docs/companion/ROADMAP.md P3.7 (R6, D13, R7): [CompanionFileWriter] normalizes paths and refuses those outside the
 * working directory (also through a symbolic link), writes new files, skips or overwrites existing ones by the policy
 * (the old file goes to the trash first and stays when the trash refuses), leaves files of the same content alone,
 * refuses conflicts, deletes what a failed or cancelled read left, and records one result per file.
 *
 * zh-CN: ROADMAP P3.7 (R6, D13, R7): [CompanionFileWriter] 规范化路径并拒绝工作目录之外的路径 (包括经符号链接), 写入新文件, 按策略跳过或覆盖已有文件
 * (旧文件先移入回收站, 回收站拒绝时保留), 内容相同的文件不动, 拒绝冲突, 删除读取失败或取消时的残留, 每个文件记录一个结果.
 */
class CompanionFileWriterTest {

    private val pack = standardPack()
    private val entries = pack.manifest.files!!.entries
    private val main = pack.data.getValue("files/projects/demo/main.js")
    private val project = pack.data.getValue("files/projects/demo/project.json")

    /** A trash that keeps the old files under its own directory. */
    private class FakeTrash(private val directory: File, private val refuse: Boolean = false) : CompanionFileWriter.Trash {
        val moved = mutableListOf<File>()

        override fun move(file: File): String {
            if (refuse) throw IOException("The trash is full")
            val id = "trash-${moved.size}"
            val kept = File(directory, id)
            directory.mkdirs()
            file.copyTo(kept)
            check(file.delete())
            moved += kept
            return id
        }
    }

    private fun write(root: File, trash: CompanionFileWriter.Trash, policy: FilePolicy, list: List<FileEntry> = entries, isCancelled: () -> Boolean = { false }) =
        readerOf(pack.bytes()).session().use { session ->
            CompanionFileWriter(root, trash).write(list, policy, { entry, target -> session.extract(entry, target) }, isCancelled)
        }

    private fun leftovers(root: File): List<File> = root.walkTopDown().filter { it.name.endsWith(CompanionFileWriter.TEMPORARY_SUFFIX) }.toList()

    @Test
    fun writesNewFilesAndCreatesTheirDirectories() {
        val root = tempDir("writer-new")
        val trash = FakeTrash(tempDir("writer-new-trash"))
        val results = write(root, trash, FilePolicy.SKIP)
        assertEquals(listOf(Outcome.WRITTEN, Outcome.WRITTEN), results.map { it.outcome })
        assertEquals(entries.map { it.path }, results.map { it.path })
        assertArrayEquals(main, File(root, "projects/demo/main.js").readBytes())
        assertArrayEquals(project, File(root, "projects/demo/project.json").readBytes())
        assertTrue(trash.moved.isEmpty())
        assertTrue(leftovers(root).isEmpty())
    }

    @Test
    fun aSecondApplySkipsFilesOfTheSameContentWithEitherPolicy() {
        val root = tempDir("writer-again")
        val trash = FakeTrash(tempDir("writer-again-trash"))
        write(root, trash, FilePolicy.SKIP)
        assertEquals(listOf(Outcome.UNCHANGED, Outcome.UNCHANGED), write(root, trash, FilePolicy.SKIP).map { it.outcome })
        assertEquals(listOf(Outcome.UNCHANGED, Outcome.UNCHANGED), write(root, trash, FilePolicy.OVERWRITE).map { it.outcome })
        assertTrue(trash.moved.isEmpty())
    }

    @Test
    fun skipKeepsAnotherExistingFile() {
        val root = tempDir("writer-skip")
        val old = File(root, "projects/demo/main.js").apply { parentFile!!.mkdirs(); writeText("old") }
        val results = write(root, FakeTrash(tempDir("writer-skip-trash")), FilePolicy.SKIP)
        assertEquals(listOf(Outcome.SKIPPED, Outcome.WRITTEN), results.map { it.outcome })
        assertEquals("old", old.readText())
    }

    @Test
    fun overwriteMovesTheOldFileToTheTrashFirst() {
        val root = tempDir("writer-overwrite")
        val old = File(root, "projects/demo/main.js").apply { parentFile!!.mkdirs(); writeText("old") }
        val trash = FakeTrash(tempDir("writer-overwrite-trash"))
        val results = write(root, trash, FilePolicy.OVERWRITE)
        assertEquals(listOf(Outcome.OVERWRITTEN, Outcome.WRITTEN), results.map { it.outcome })
        assertEquals("trash-0", results[0].trashId)
        assertArrayEquals(main, old.readBytes())
        assertEquals("old", trash.moved.single().readText())
        assertTrue(leftovers(root).isEmpty())
    }

    @Test
    fun aRefusingTrashKeepsTheOldFile() {
        val root = tempDir("writer-trash-refuses")
        val old = File(root, "projects/demo/main.js").apply { parentFile!!.mkdirs(); writeText("old") }
        val results = write(root, FakeTrash(tempDir("writer-trash-refuses-trash"), refuse = true), FilePolicy.OVERWRITE)
        assertEquals(Outcome.FAILED, results[0].outcome)
        assertEquals(Failure.TRASH, results[0].failure)
        assertEquals("The trash is full", results[0].detail)
        assertEquals("old", old.readText())
        assertEquals(Outcome.WRITTEN, results[1].outcome)
        assertTrue(leftovers(root).isEmpty())
    }

    @Test
    fun conflictsAreNotWritten() {
        val root = tempDir("writer-conflict")
        // A directory at the path of main.js, and a file where the directory of project.json should be.
        File(root, "projects/demo/main.js").mkdirs()
        val other = listOf(FileEntry("projects/demo/main.js/inner.txt", 1, sha256(byteArrayOf(1))))
        assertEquals(Outcome.CONFLICT, write(root, FakeTrash(tempDir("writer-conflict-trash")), FilePolicy.OVERWRITE, entries.take(1))[0].outcome)
        File(root, "projects/demo/main.js").delete()
        File(root, "projects/demo/main.js").writeText("a file")
        val result = CompanionFileWriter(root, FakeTrash(tempDir("writer-conflict-trash2"))).write(other, FilePolicy.OVERWRITE, { _, _ -> throw AssertionError("not read") })
        assertEquals(Outcome.CONFLICT, result.single().outcome)
        assertEquals("a file", File(root, "projects/demo/main.js").readText())
    }

    @Test
    fun pathsAreNormalizedAndKeptInsideTheWorkingDirectory() {
        val root = tempDir("writer-paths")
        val writer = CompanionFileWriter(root, FakeTrash(tempDir("writer-paths-trash")))
        assertEquals(File(root.canonicalFile, "a" + File.separator + "b.js"), writer.resolve("a/b.js"))
        listOf("../evil.js", "a/../../evil.js", "/etc/passwd", "a//b.js", "a/./b.js", "a\\b.js", "", "C:/x.js").forEach {
            assertNull(it, writer.resolve(it))
        }
        val refused = writer.write(listOf(FileEntry("../evil.js", 1, sha256(byteArrayOf(1)))), FilePolicy.OVERWRITE, { _, _ -> throw AssertionError("not read") })
        assertEquals(Outcome.REFUSED, refused.single().outcome)
        assertFalse(File(root.parentFile, "evil.js").exists())
    }

    @Test
    fun aSymbolicLinkOutOfTheWorkingDirectoryIsRefused() {
        val root = tempDir("writer-link")
        val outside = tempDir("writer-link-outside")
        val link = File(root, "projects")
        val created = runCatching { Files.createSymbolicLink(link.toPath(), outside.canonicalFile.toPath()) }.isSuccess
        assumeTrue("No permission to create symbolic links here", created)
        assumeCanonicalFileResolvesSymbolicLinks()
        val results = write(root, FakeTrash(tempDir("writer-link-trash")), FilePolicy.OVERWRITE)
        assertEquals(listOf(Outcome.REFUSED, Outcome.REFUSED), results.map { it.outcome })
        assertTrue(outside.listFiles().isNullOrEmpty())
    }

    @Test
    fun aDamagedEntryLeavesNothing() {
        val damaged = pack.data.toMutableMap().apply {
            put("files/projects/demo/main.js", main.copyOf().also { it[0] = (it[0] + 1).toByte() })
        }
        val bytes = CompanionPackTestKit.Pack(pack.manifest, damaged).bytes()
        val root = tempDir("writer-damaged")
        val results = readerOf(bytes).session().use { session ->
            CompanionFileWriter(root, FakeTrash(tempDir("writer-damaged-trash"))).write(entries, FilePolicy.SKIP, { entry, target -> session.extract(entry, target) })
        }
        assertEquals(Outcome.FAILED, results[0].outcome)
        assertEquals(Failure.READ, results[0].failure)
        assertEquals(CompanionPackException.Reason.HASH_MISMATCH, results[0].reason)
        assertFalse(File(root, "projects/demo/main.js").exists())
        assertTrue(leftovers(root).isEmpty())
    }

    @Test
    fun aCancelEndsWithTheRestCancelled() {
        val root = tempDir("writer-cancel")
        var asked = 0
        val results = write(root, FakeTrash(tempDir("writer-cancel-trash")), FilePolicy.SKIP, isCancelled = { asked++ > 0 })
        assertEquals(listOf(Outcome.WRITTEN, Outcome.CANCELLED), results.map { it.outcome })
        val stopped = CompanionFileWriter(root, FakeTrash(tempDir("writer-cancel-trash2"))).write(
            entries.map { it.copy(path = "other/" + it.path) },
            FilePolicy.SKIP,
            { _, _ -> throw CompanionPackException(CompanionPackException.Reason.CANCELLED, "cancelled") },
        )
        assertEquals(listOf(Outcome.CANCELLED, Outcome.CANCELLED), stopped.map { it.outcome })
        assertFalse(File(root, "other").exists() && File(root, "other").walkTopDown().any { it.isFile })
        assertTrue(leftovers(root).isEmpty())
    }
}
