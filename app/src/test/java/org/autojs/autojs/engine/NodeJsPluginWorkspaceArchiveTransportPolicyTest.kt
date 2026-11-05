package org.autojs.autojs.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class NodeJsPluginWorkspaceArchiveTransportPolicyTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun unchangedSnapshotFilesIncludeEmptyAndMultiBufferBinaryContent() {
        for (size in listOf(0, 7, 65_543)) {
            val bytes = ByteArray(size) { (it % 251).toByte() }
            assertSnapshotComparison(bytes, bytes, expectedMatch = true)
        }
    }

    @Test
    fun changedSnapshotFilesAreNotSkippedEvenWhenLengthMatches() {
        val bytes = ByteArray(65_543) { (it % 251).toByte() }
        val changed = bytes.copyOf().apply { this[lastIndex] = (this[lastIndex] + 1).toByte() }
        assertSnapshotComparison(bytes, changed, expectedMatch = false)
        assertSnapshotComparison(bytes, bytes.copyOf(bytes.size - 1), expectedMatch = false)
        assertSnapshotComparison(bytes, bytes.copyOf(bytes.size + 1), expectedMatch = false)
    }

    private fun assertSnapshotComparison(expected: ByteArray, actual: ByteArray, expectedMatch: Boolean) {
        val archive = temporaryFolder.newFile()
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("dependency.bin"))
            zip.write(expected)
            zip.closeEntry()
        }
        val target = temporaryFolder.newFile().apply { writeBytes(actual) }
        ZipFile(archive).use { zip ->
            val matches = NodeJsPluginWorkspaceArchiveTransport.archiveEntryMatchesFile(zip, "dependency.bin", target)
            if (expectedMatch) assertTrue(matches) else assertFalse(matches)
            assertFalse(NodeJsPluginWorkspaceArchiveTransport.archiveEntryMatchesFile(zip, "missing.bin", target))
        }
    }

    @Test
    fun suppressesRuntimeOnlyModuleSourceFilesAndTheirReplacementTrees() {
        val ephemeral = setOf("main.cjs", "src/generated.mjs")

        assertTrue(
            NodeJsPluginWorkspaceArchiveTransport.isEphemeralModuleSourceOutput(
                "main.cjs",
                ephemeral,
            ),
        )
        assertTrue(
            NodeJsPluginWorkspaceArchiveTransport.isEphemeralModuleSourceOutput(
                "main.cjs/replacement.txt",
                ephemeral,
            ),
        )
        assertTrue(
            NodeJsPluginWorkspaceArchiveTransport.isEphemeralModuleSourceOutput(
                "src/generated.mjs",
                ephemeral,
            ),
        )
        assertFalse(
            NodeJsPluginWorkspaceArchiveTransport.isEphemeralModuleSourceOutput(
                "main.cjs.map",
                ephemeral,
            ),
        )
        assertFalse(
            NodeJsPluginWorkspaceArchiveTransport.isEphemeralModuleSourceOutput(
                "src/generated-other.mjs",
                ephemeral,
            ),
        )
    }

    // docs/feedback-680/ROADMAP.md P2.3 (T4): write back only what the script changed.
    // zh-CN: docs/feedback-680/ROADMAP.md P2.3 (T4): 只写回脚本改动的内容.

    @Test
    fun hostFilesChangedOutsideTheRunAreDetected() {
        val state = NodeJsPluginWorkspaceArchiveTransport.HostFileState(length = 10L, lastModified = 1_000L)
        val startedAt = 2_000L

        assertFalse(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(state, state.copy(), startedAt))
        assertTrue(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(state, state.copy(lastModified = 3_000L), startedAt))
        assertTrue(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(state, state.copy(length = 11L), startedAt))
        assertTrue(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(state, null, startedAt))

        // Files outside the input snapshot: only a modification after the start counts.
        assertFalse(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(null, null, startedAt))
        assertFalse(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(null, state, startedAt))
        assertTrue(NodeJsPluginWorkspaceArchiveTransport.isModifiedOutsideRun(null, state.copy(lastModified = 2_001L), startedAt))
    }

    @Test
    fun outputEntriesEqualToTheirInputEntriesAreUnchangedByTheScript() {
        val bytes = ByteArray(65_543) { (it % 251).toByte() }
        val changed = bytes.copyOf().apply { this[lastIndex] = (this[lastIndex] + 1).toByte() }
        val input = zipOf("src/main.js" to bytes, "notes.txt" to "a".toByteArray())
        val output = zipOf("src/main.js" to bytes, "notes.txt" to "b".toByteArray(), "out.txt" to "c".toByteArray())
        val outputChanged = zipOf("src/main.js" to changed)

        ZipFile(input).use { inputZip ->
            ZipFile(output).use { outputZip ->
                assertTrue(NodeJsPluginWorkspaceArchiveTransport.archiveEntriesMatch(outputZip, inputZip, "src/main.js", "src/main.js"))
                assertFalse(NodeJsPluginWorkspaceArchiveTransport.archiveEntriesMatch(outputZip, inputZip, "notes.txt", "notes.txt"))
                assertFalse(NodeJsPluginWorkspaceArchiveTransport.archiveEntriesMatch(outputZip, inputZip, "out.txt", "out.txt"))
                assertFalse(NodeJsPluginWorkspaceArchiveTransport.archiveEntriesMatch(outputZip, null, "src/main.js", "src/main.js"))
            }
            ZipFile(outputChanged).use { outputZip ->
                assertFalse(NodeJsPluginWorkspaceArchiveTransport.archiveEntriesMatch(outputZip, inputZip, "src/main.js", "src/main.js"))
            }
        }
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>) = temporaryFolder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }
}
