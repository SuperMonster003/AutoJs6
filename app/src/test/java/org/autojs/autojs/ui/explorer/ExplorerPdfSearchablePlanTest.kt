package org.autojs.autojs.ui.explorer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Entry
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Failure
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.NameCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.PagesCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Step
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * The plain logic of the file manager command "Make searchable PDF" (3-Paper PDF roadmap D67, P6.11; E1): output naming
 * and numbering, the checks of the form, the entry without an OCR engine, the progress steps, the failures the dialog
 * explains, and the deletion of an unfinished output when the run fails, is cancelled or the dialog is closed.
 * zh-CN: 文件管理器命令 "生成可搜索 PDF" 的纯逻辑 (3-Paper PDF 路线图 D67, P6.11; E1): 输出命名与编号, 表单检查, 没有 OCR 引擎时的入口, 进度步骤,
 * 对话框要解释的失败, 以及运行失败, 被取消或关闭对话框时删除未完成的输出.
 */
class ExplorerPdfSearchablePlanTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theDefaultNameAddsTheSuffixAndIsNumberedLikeThePluginsTools() {
        val taken = mutableSetOf<String>()
        assertEquals("scan-searchable.pdf", ExplorerPdfSearchablePlan.defaultOutputName("scan.pdf") { it in taken })
        taken += "scan-searchable.pdf"
        assertEquals("scan-searchable (1).pdf", ExplorerPdfSearchablePlan.defaultOutputName("scan.pdf") { it in taken })
        taken += "scan-searchable (1).pdf"
        assertEquals("scan-searchable (2).pdf", ExplorerPdfSearchablePlan.defaultOutputName("scan.pdf") { it in taken })
        // Only the last extension goes; upper case and names without one keep their base. zh-CN: 只去掉最后一个扩展名.
        assertEquals("a.b-searchable.pdf", ExplorerPdfSearchablePlan.defaultOutputName("a.b.PDF") { false })
        assertEquals("notes-searchable.pdf", ExplorerPdfSearchablePlan.defaultOutputName("notes") { false })
        assertEquals(".pdf-searchable.pdf", ExplorerPdfSearchablePlan.defaultOutputName(".pdf") { false })
    }

    @Test
    fun theTypedNameIsCheckedAndNeverOverwritesAFile() {
        fun check(input: String, taken: Set<String> = emptySet()) = ExplorerPdfSearchablePlan.checkOutputName(input, "scan.pdf") { it in taken }
        assertEquals(NameCheck.Valid("out.pdf"), check("out"))
        assertEquals(NameCheck.Valid("out.PDF"), check("  out.PDF "))
        assertEquals(NameCheck.Valid("out (1).pdf"), check("out (1).pdf"))
        assertEquals(NameCheck.Invalid.BLANK, check("   "))
        assertEquals(NameCheck.Invalid.BLANK, check(".."))
        assertEquals(NameCheck.Invalid.BLANK, check(".pdf"))
        assertEquals(NameCheck.Invalid.BAD_CHARACTER, check("dir/out"))
        assertEquals(NameCheck.Invalid.BAD_CHARACTER, check("dir\\out"))
        assertEquals(NameCheck.Invalid.BAD_CHARACTER, check("out" + 7.toChar()))
        assertEquals(NameCheck.Invalid.TOO_LONG, check("x".repeat(252)))
        assertEquals(NameCheck.Valid("x".repeat(251) + ".pdf"), check("x".repeat(251)))
        // A name of 85 three-byte characters plus ".pdf" is 259 bytes. zh-CN: 85 个三字节字符加 ".pdf" 共 259 字节.
        assertEquals(NameCheck.Invalid.TOO_LONG, check("字".repeat(85)))
        assertEquals(NameCheck.Invalid.SAME_AS_SOURCE, check("Scan"))
        assertEquals(NameCheck.Invalid.EXISTS, check("out", setOf("out.pdf")))
    }

    @Test
    fun theAdvancedFieldsAreChecked() {
        assertEquals(PagesCheck.Valid(null), ExplorerPdfSearchablePlan.checkPages("  "))
        assertEquals(PagesCheck.Valid("1-3,5"), ExplorerPdfSearchablePlan.checkPages(" 1-3, 5 "))
        assertEquals(PagesCheck.Valid("7-"), ExplorerPdfSearchablePlan.checkPages("7-"))
        listOf("a", "0", "3-1", "1,,2", "-2").forEach { assertEquals(it, PagesCheck.Invalid, ExplorerPdfSearchablePlan.checkPages(it)) }
        assertEquals(300, ExplorerPdfSearchablePlan.checkDpi(""))
        assertEquals(72, ExplorerPdfSearchablePlan.checkDpi("72"))
        assertEquals(600, ExplorerPdfSearchablePlan.checkDpi(" 600 "))
        assertNull(ExplorerPdfSearchablePlan.checkDpi("71"))
        assertNull(ExplorerPdfSearchablePlan.checkDpi("601"))
        assertNull(ExplorerPdfSearchablePlan.checkDpi("3e2"))
    }

    @Test
    fun withoutAnEngineTheCommandGuidesToPluginCenter() {
        assertEquals(Entry.NO_ENGINE, ExplorerPdfSearchablePlan.entry(emptyList()))
        assertEquals(Entry.FORM, ExplorerPdfSearchablePlan.entry(listOf("paddle-ocr")))
        // "Automatic" names the engine OcrPluginHost picks first. zh-CN: "自动" 写出 OcrPluginHost 首选的引擎.
        assertNull(ExplorerPdfSearchablePlan.automaticEngine(emptyList()))
        assertEquals("paddle-ocr", ExplorerPdfSearchablePlan.automaticEngine(listOf("paddle-ocr", "rapid-ocr")))
        assertEquals("ML Kit OCR", ExplorerPdfSearchablePlan.engineName("mlkit-ocr"))
        assertEquals("Paddle OCR", ExplorerPdfSearchablePlan.engineName("paddle-ocr"))
        assertEquals("Rapid OCR", ExplorerPdfSearchablePlan.engineName("rapid-ocr"))
        assertEquals("other-ocr", ExplorerPdfSearchablePlan.engineName("other-ocr"))
    }

    @Test
    fun progressIsPerRecognizedPageThenThePluginsPercent() {
        assertEquals(Step.Recognizing(2, 5), ExplorerPdfSearchablePlan.stepOf(mapOf("opId" to 0, "percent" to 40, "stage" to PdfOcr.STAGE_OCR, "current" to 2, "total" to 5)))
        assertEquals(Step.Writing(40), ExplorerPdfSearchablePlan.stepOf(mapOf("opId" to 7, "percent" to 40, "stage" to "writing", "current" to 2, "total" to 5)))
        assertEquals(Step.Writing(100), ExplorerPdfSearchablePlan.stepOf(mapOf("percent" to 140.0)))
        assertEquals(Step.Writing(0), ExplorerPdfSearchablePlan.stepOf(emptyMap()))
    }

    @Test
    fun theFailuresTheDialogExplains() {
        assertEquals(Failure.NO_ENGINE, ExplorerPdfSearchablePlan.failureOf(PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "none")))
        assertEquals(Failure.ENCRYPTED, ExplorerPdfSearchablePlan.failureOf(PdfErrorMapper.failure(PdfErrorCodes.PASSWORD_REQUIRED, "locked")))
        assertEquals(Failure.ENCRYPTED, ExplorerPdfSearchablePlan.failureOf(PdfErrorMapper.failure(PdfErrorCodes.WRONG_PASSWORD, "locked")))
        assertEquals(Failure.OTHER, ExplorerPdfSearchablePlan.failureOf(PdfErrorMapper.failure(PdfErrorCodes.UNSUPPORTED, "update")))
        assertEquals(Failure.OTHER, ExplorerPdfSearchablePlan.failureOf(IOException("disk")))
    }

    @Test
    fun aFinishedRunKeepsItsOutput() = runBlocking {
        val output = File(folder.root, "scan-searchable.pdf")
        val run = ExplorerPdfSearchablePlan.Run(output) { output.writeText("%PDF"); mapOf("pageCount" to 1) }
        assertEquals(mapOf("pageCount" to 1), run.execute())
        assertTrue(run.finished)
        // Closing the result dialog keeps the file. zh-CN: 关闭结果对话框不删除文件.
        assertTrue(run.discard())
        assertTrue(output.exists())
    }

    @Test
    fun aFailedRunLeavesNoOutput() {
        val output = File(folder.root, "scan-searchable.pdf")
        val run = ExplorerPdfSearchablePlan.Run(output) { output.writeText("%PDF half"); throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "disk full") }
        try {
            runBlocking { run.execute() }
            fail("the run did not fail")
        } catch (_: Exception) {
            // Expected. zh-CN: 预期如此.
        }
        assertFalse(run.finished)
        assertFalse(output.exists())
    }

    @Test
    fun cancellingTheRunDeletesTheUnfinishedOutput() {
        val output = File(folder.root, "scan-searchable.pdf")
        val inside = CompletableDeferred<Unit>()
        val never = CompletableDeferred<Unit>()
        val run = ExplorerPdfSearchablePlan.Run(output) {
            output.writeText("%PDF half")
            inside.complete(Unit)
            never.await()
            mapOf("pageCount" to 1)
        }
        runBlocking {
            val job = async(Dispatchers.IO) { run.execute() }
            inside.await()
            assertTrue(output.exists())
            job.cancel()
            try {
                job.await()
                fail("the run went on after cancel()")
            } catch (_: CancellationException) {
                // Expected. zh-CN: 预期如此.
            }
        }
        assertFalse(run.finished)
        assertFalse(output.exists())
    }

    @Test
    fun closingTheDialogWhileTheRunGoesOnDeletesWhatIsThere() {
        val output = File(folder.root, "scan-searchable.pdf")
        val run = ExplorerPdfSearchablePlan.Run(output) { mapOf("pageCount" to 1) }
        // The dialog is closed before the run ends (D67): what was written so far goes. zh-CN: 运行结束前关闭对话框: 已写入的部分被删除.
        output.writeText("%PDF half")
        assertTrue(run.discard())
        assertFalse(output.exists())
        // Nothing written yet is fine too. zh-CN: 尚未写入任何内容也可以.
        assertTrue(run.discard())
    }
}
