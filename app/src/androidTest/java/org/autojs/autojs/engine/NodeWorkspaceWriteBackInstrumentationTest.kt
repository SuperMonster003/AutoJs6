package org.autojs.autojs.engine

import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * docs/feedback-680/ROADMAP.md P2.3 (T4): saving a source file of a Node project while it runs.
 * The plugin side is simulated: it reads the input archive and returns a snapshot that keeps the source as it was handed over.
 * zh-CN: docs/feedback-680/ROADMAP.md P2.3 (T4): Node 项目运行中保存源文件.
 * 插件一侧为模拟: 读取输入归档, 交回的快照中源文件保持交出时的内容.
 */
class NodeWorkspaceWriteBackInstrumentationTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File

    @Before
    fun setUp() {
        root = File(context.cacheDir, "feedback680-node-write-back/${UUID.randomUUID()}").canonicalFile
        check(root.mkdirs())
    }

    @After
    fun tearDown() {
        root.parentFile?.deleteRecursively()
    }

    @Test
    fun sourceSavedDuringTheRunKeepsItsNewContentAndTime() {
        File(root, "project.json").writeText("""{"name":"WriteBack","main":"main.js"}""")
        val main = File(root, "main.js").apply { writeText("console.log('old');") }
        val notes = File(root, "notes.txt").apply { writeText("notes before") }
        val conflict = File(root, "conflict.txt").apply { writeText("conflict before") }
        val doomed = File(root, "doomed.txt").apply { writeText("to be deleted") }
        val keptDoomed = File(root, "kept-doomed.txt").apply { writeText("to be deleted") }
        val oldTime = System.currentTimeMillis() - 60_000L
        listOf(main, notes, conflict, doomed, keptDoomed).forEach { it.setLastModified(oldTime) }

        val transport = NodeJsPluginWorkspaceArchiveTransport.create(
            context,
            NodePluginScriptRequest(
                source = main.readText(),
                sourceName = main.path,
                workingDirectory = root.path,
                sandboxRoot = root.path,
                executionId = "feedback680-p23",
            ),
        )
        val skipped = transport.use {
            val request = Bundle().also(transport::attachTo)
            val inputEntries = readInput(request)
            assertEquals("console.log('old');", inputEntries["main.js"]?.toString(Charsets.UTF_8))

            // The user saves main.js and conflict.txt in the editor while the script runs.
            // zh-CN: 脚本运行期间, 用户在编辑器中保存 main.js 与 conflict.txt.
            Thread.sleep(20L)
            main.writeText("console.log('new');")
            conflict.writeText("conflict saved by the user")
            keptDoomed.writeText("saved again by the user")
            val savedTime = main.lastModified()

            // The script writes out.txt, changes notes.txt and conflict.txt, and deletes doomed.txt and kept-doomed.txt.
            // zh-CN: 脚本写出 out.txt, 改动 notes.txt 与 conflict.txt, 删除 doomed.txt 与 kept-doomed.txt.
            val output = LinkedHashMap(inputEntries)
            output.remove("doomed.txt")
            output.remove("kept-doomed.txt")
            output["notes.txt"] = "notes written by the script".toByteArray()
            output["conflict.txt"] = "conflict written by the script".toByteArray()
            output["out/result.txt"] = "result".toByteArray()
            writeOutput(request, output, deleted = listOf("doomed.txt", "kept-doomed.txt"))

            val beforeSync = System.currentTimeMillis()
            transport.synchronizeBack().also {
                assertEquals("console.log('new');", main.readText())
                assertEquals(savedTime, main.lastModified())
                assertEquals("notes written by the script", notes.readText())
                assertTrue("written file keeps its new time", notes.lastModified() >= beforeSync - 2_000L)
                assertEquals("result", File(root, "out/result.txt").readText())
                assertEquals("conflict saved by the user", conflict.readText())
                assertTrue(!doomed.exists())
                assertEquals("saved again by the user", keptDoomed.readText())
            }
        }
        assertEquals(listOf("conflict.txt", "kept-doomed.txt"), skipped.sorted())
    }

    private fun readInput(request: Bundle): Map<String, ByteArray> {
        @Suppress("DEPRECATION")
        val descriptor = request.getParcelable<ParcelFileDescriptor>(NodeJsRuntimeContract.KEY_WORKSPACE_ARCHIVE_INPUT_FD)!!
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(FileInputStream(descriptor.fileDescriptor)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && !entry.name.startsWith(".autojs6-workspace-transport/")) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun writeOutput(request: Bundle, entries: Map<String, ByteArray>, deleted: List<String>) {
        @Suppress("DEPRECATION")
        val descriptor = request.getParcelable<ParcelFileDescriptor>(NodeJsRuntimeContract.KEY_WORKSPACE_ARCHIVE_OUTPUT_FD)!!
        ZipOutputStream(FileOutputStream(descriptor.fileDescriptor)).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry(".autojs6-workspace-transport/deletions-v1.json"))
            val manifest = deleted.joinToString(",", prefix = """{"version":1,"deletedFiles":[""", postfix = "]}") { "\"$it\"" }
            zip.write(manifest.toByteArray())
            zip.closeEntry()
        }
    }
}
