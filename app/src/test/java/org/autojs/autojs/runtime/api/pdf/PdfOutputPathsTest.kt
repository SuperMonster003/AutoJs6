package org.autojs.autojs.runtime.api.pdf

import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Default output paths and the temporary-file replacement of the `pdf` script API (3-Paper PDF roadmap P1.3, D32,
 * E1 "default output paths").
 * zh-CN: `pdf` 脚本 API 的默认输出路径与临时文件替换 (3-Paper PDF 路线图 P1.3, D32, E1 "默认输出路径").
 */
class PdfOutputPathsTest {

    @get:Rule
    val temp = TemporaryFolder()

    // The stamp is local time, so the date is parsed in the local zone too. zh-CN: 时间戳是本地时间, 因此日期也按本地时区解析.
    private val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse("2026-11-12 09:05:07")!!

    @Test
    fun theDefaultOutputIsSourceOperationAndStampInTheDocumentsFolder() {
        assertEquals("3-Paper PDF", PdfOutputPaths.DIRECTORY_NAME)
        assertEquals("20261112-090507", PdfOutputPaths.stamp(now))
        val root = File("/sdcard/Documents/3-Paper PDF")
        val file = PdfOutputPaths.defaultOutput(root, "report", "merge", PdfOutputPaths.EXTENSION_PDF, now) { false }
        assertEquals(File(root, "report-merge-20261112-090507.pdf"), file)
        // A folder output (split, extractImages) has no extension. zh-CN: 目录输出 (split, extractImages) 没有扩展名.
        assertEquals(File(root, "report-split-20261112-090507"), PdfOutputPaths.defaultOutput(root, "report", "split", null, now) { false })
        assertEquals(File(root, "scan-render-p2-20261112-090507.png"), PdfOutputPaths.defaultOutput(root, "scan", "render-p2", "png", now) { false })
    }

    @Test
    fun anExistingNameGetsANumberedSuffix() {
        val root = File("/out")
        val taken = setOf("a-save-20261112-090507.pdf", "a-save-20261112-090507-1.pdf")
        val file = PdfOutputPaths.defaultOutput(root, "a", "save", "pdf", now) { it.name in taken }
        assertEquals(File(root, "a-save-20261112-090507-2.pdf"), file)
    }

    @Test
    fun theSourceNameDropsFoldersExtensionAndUnsafeCharacters() {
        assertEquals("My Report.v2", PdfOutputPaths.sourceName("/sdcard/Docs/My Report.v2.pdf", "pdf"))
        assertEquals("a_b", PdfOutputPaths.sourceName("C:\\x\\a:b.pdf", "pdf"))
        assertEquals("notes", PdfOutputPaths.sourceName("notes", "pdf"))
        assertEquals("images", PdfOutputPaths.sourceName(null, "images"))
        assertEquals("text", PdfOutputPaths.sourceName("/sdcard/.pdf", "text"))
        assertEquals(120, PdfOutputPaths.sourceName("/x/" + "n".repeat(200) + ".pdf", "pdf").length)
    }

    @Test
    fun imageExtensions() {
        assertEquals("jpg", PdfOutputPaths.extensionOf("jpeg"))
        assertEquals("png", PdfOutputPaths.extensionOf("png"))
        assertEquals("webp", PdfOutputPaths.extensionOf("webp"))
    }

    @Test
    fun namePatternsExpandAndGetTheirExtension() {
        assertEquals(
            listOf("doc-1.pdf", "doc-2.pdf"),
            PdfOutputPaths.names(PdfOutputPaths.SPLIT_PATTERN, "doc", listOf(1 to null, 2 to null), listOf("pdf", "pdf")),
        )
        assertEquals(
            listOf("doc-p3-1.png", "doc-p3-2.jpg"),
            PdfOutputPaths.names(PdfOutputPaths.IMAGES_PATTERN, "doc", listOf(1 to 3, 2 to 3), listOf("png", "jpg")),
        )
        assertEquals(listOf("Part-1.PDF"), PdfOutputPaths.names("Part-{index}.PDF", "doc", listOf(1 to null), listOf("pdf")))
        assertEquals(listOf("a_b-1.pdf"), PdfOutputPaths.names("{name}-{index}", "a:b", listOf(1 to null), listOf("pdf")))
    }

    @Test
    fun aPatternThatRepeatsANameIsRefused() {
        try {
            PdfOutputPaths.names("page", "doc", listOf(1 to 1, 2 to 2), listOf("png", "png"))
            fail("a repeated file name was accepted")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.INVALID_ARGUMENT, e.code)
            assertTrue(e.error.message, e.error.message.contains("gives the file name 'page.png' twice"))
        }
        // Names differing only in case collide on case-insensitive storage. zh-CN: 仅大小写不同的名称在不区分大小写的存储上冲突.
        try {
            PdfOutputPaths.names("{name}", "doc", listOf(1 to null, 2 to null), listOf("pdf", "PDF"))
            fail("names differing only in case were accepted")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.INVALID_ARGUMENT, e.code)
        }
    }

    @Test
    fun partFilesAreHiddenNextToTheirTarget() {
        val target = File(temp.root, "out.pdf")
        val part = PdfOutputPaths.partFileOf(target, "1234abcd")
        assertEquals(File(temp.root, ".out.pdf.1234abcd.part").absoluteFile, part)
        assertTrue(PdfOutputPaths.isPartFile(part))
        assertFalse(PdfOutputPaths.isPartFile(target))
        assertFalse(PdfOutputPaths.isPartFile(File(temp.root, "x.part")))
        assertTrue(PdfOutputPaths.isPartFile(PdfOutputFile(target).part))
    }

    @Test
    fun commitReplacesTheTargetAndAbortLeavesItAlone() {
        val target = temp.newFile("same.pdf").apply { writeText("old") }
        val replaced = PdfOutputFile(target)
        replaced.part.writeText("new")
        assertFalse(replaced.isEnded)
        assertEquals(target, replaced.commit())
        assertTrue(replaced.isEnded)
        assertEquals("new", target.readText())
        assertFalse(replaced.part.exists())

        val aborted = PdfOutputFile(target)
        aborted.part.writeText("partial")
        aborted.abort()
        assertTrue(aborted.isEnded)
        assertFalse(aborted.part.exists())
        assertEquals("new", target.readText())
    }

    @Test
    fun aMissingPartFailsTheCommitAsAnIoError() {
        val output = PdfOutputFile(File(temp.root, "never.pdf"))
        try {
            output.commit()
            fail("a commit without a part file succeeded")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.IO_ERROR, e.code)
        }
    }
}
