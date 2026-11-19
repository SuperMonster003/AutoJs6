package org.autojs.autojs.ui.explorer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.runtime.api.pdf.PdfSearchableOptions
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Entry
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Failure
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Inspector
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.NameCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.PagesCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.PasswordCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Protection
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Step
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Verdict
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
 * explains, and the deletion of an unfinished output when the run fails, is cancelled or the dialog is closed; and the
 * password of a protected PDF (appendix D Q231 (b)): which PDF gets the field, the check of what is typed, the wrong
 * password that keeps the form open, and the password that reaches `makeSearchable`.
 * zh-CN: 文件管理器命令 "生成可搜索 PDF" 的纯逻辑 (3-Paper PDF 路线图 D67, P6.11; E1): 输出命名与编号, 表单检查, 没有 OCR 引擎时的入口, 进度步骤,
 * 对话框要解释的失败, 以及运行失败, 被取消或关闭对话框时删除未完成的输出; 以及受保护 PDF 的密码 (附录 D Q231 (b)): 哪些 PDF 出现密码框, 输入内容的检查,
 * 密码错误时留在表单, 以及传给 `makeSearchable` 的密码.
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
        assertEquals(Failure.PASSWORD, ExplorerPdfSearchablePlan.failureOf(PdfErrorMapper.failure(PdfErrorCodes.PASSWORD_REQUIRED, "locked")))
        assertEquals(Failure.PASSWORD, ExplorerPdfSearchablePlan.failureOf(PdfErrorMapper.failure(PdfErrorCodes.WRONG_PASSWORD, "locked")))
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

    /** The keys of `PdfInfo` the check reads, with [denied] permissions missing. zh-CN: 检查读取的 `PdfInfo` 键, [denied] 中的权限缺失. */
    private fun info(encrypted: Boolean, denied: Set<String> = emptySet()): Map<String, Any?> =
        mapOf("encrypted" to encrypted, "permissions" to PdfContract.PERMISSIONS.associateWith { it !in denied })

    private fun failing(code: String) = PdfErrorMapper.failure(code, "from the plugin")

    @Test
    fun onlyAProtectedPdfGetsThePasswordField() = runBlocking<Unit> {
        val sent = mutableListOf<String?>()
        suspend fun check(answer: () -> Map<String, Any?>) = ExplorerPdfSearchablePlan.check(Inspector { sent += it; answer() })
        // Not encrypted, or encrypted without restrictions (an empty user password): the form shows and starts as before.
        // zh-CN: 未加密, 或加密但无限制 (用户密码为空): 表单照旧显示与开始.
        assertEquals(Protection.NONE, check { info(encrypted = false) })
        assertEquals(Protection.NONE, check { info(encrypted = true) })
        assertEquals(Protection.NONE, check { info(encrypted = false, denied = PdfContract.PERMISSIONS) })
        // An open password, however the plugin words it. zh-CN: 打开密码, 不论插件用哪个错误码.
        assertEquals(Protection.OPEN_PASSWORD, check { throw failing(PdfErrorCodes.PASSWORD_REQUIRED) })
        assertEquals(Protection.OPEN_PASSWORD, check { throw failing(PdfErrorCodes.WRONG_PASSWORD) })
        // Opens but restricts changes: the copy needs the permissions password. zh-CN: 能打开但限制修改: 副本需要权限密码.
        PdfContract.PERMISSIONS.forEach { assertEquals(it, Protection.OWNER_PASSWORD, check { info(encrypted = true, denied = setOf(it)) }) }
        assertEquals(Protection.OWNER_PASSWORD, check { mapOf("encrypted" to true) })
        // Anything else: no field, the run reports it. zh-CN: 其他情况: 没有密码框, 由运行报告.
        assertEquals(Protection.UNKNOWN, check { throw failing(PdfErrorCodes.IO_ERROR) })
        assertEquals(Protection.UNKNOWN, check { throw failing(PdfErrorCodes.PERMISSION_DENIED) })
        assertEquals(Protection.UNKNOWN, check { throw IOException("gone") })
        // The check itself never sends a password. zh-CN: 检查本身从不发送密码.
        assertEquals(List(9 + PdfContract.PERMISSIONS.size) { null }, sent)
        assertEquals(listOf(Protection.OPEN_PASSWORD, Protection.OWNER_PASSWORD), Protection.entries.filter { it.needsPassword })
    }

    @Test
    fun closingTheDialogCancelsTheCheckInsteadOfAnsweringIt() {
        val closed = Inspector { throw CancellationException("dialog closed") }
        try {
            runBlocking { ExplorerPdfSearchablePlan.check(closed) }
            fail("the check took the cancellation for an answer")
        } catch (_: CancellationException) {
            // Expected. zh-CN: 预期如此.
        }
        try {
            runBlocking { ExplorerPdfSearchablePlan.verify(closed, "secret") }
            fail("the verification took the cancellation for an answer")
        } catch (_: CancellationException) {
            // Expected. zh-CN: 预期如此.
        }
    }

    @Test
    fun theTypedPasswordIsCheckedOnlyWhenTheFieldIsShown() {
        // Without the field nothing is sent, whatever the hidden field holds. zh-CN: 没有密码框时不发送任何内容, 不论隐藏的输入框里有什么.
        assertEquals(PasswordCheck.Valid(null), ExplorerPdfSearchablePlan.checkPassword(Protection.NONE, "left over"))
        assertEquals(PasswordCheck.Valid(null), ExplorerPdfSearchablePlan.checkPassword(Protection.UNKNOWN, ""))
        listOf(Protection.OPEN_PASSWORD, Protection.OWNER_PASSWORD).forEach { protection ->
            assertEquals(PasswordCheck.Invalid.BLANK, ExplorerPdfSearchablePlan.checkPassword(protection, ""))
            // Spaces may belong to a password and are kept. zh-CN: 空格可能是密码的一部分, 予以保留.
            assertEquals(PasswordCheck.Valid(" "), ExplorerPdfSearchablePlan.checkPassword(protection, " "))
            assertEquals(PasswordCheck.Valid(" pa ss "), ExplorerPdfSearchablePlan.checkPassword(protection, " pa ss "))
            val longest = "x".repeat(PdfContract.MAX_PASSWORD_LENGTH)
            assertEquals(PasswordCheck.Valid(longest), ExplorerPdfSearchablePlan.checkPassword(protection, longest))
            assertEquals(PasswordCheck.Invalid.TOO_LONG, ExplorerPdfSearchablePlan.checkPassword(protection, longest + "x"))
        }
    }

    @Test
    fun aWrongPasswordKeepsTheFormOpen() = runBlocking<Unit> {
        val sent = mutableListOf<String?>()
        suspend fun verify(password: String, answer: () -> Map<String, Any?>) = ExplorerPdfSearchablePlan.verify(Inspector { sent += it; answer() }, password)
        assertEquals(Verdict.START, verify("owner") { info(encrypted = true) })
        assertEquals(Verdict.WRONG_PASSWORD, verify("guess") { throw failing(PdfErrorCodes.WRONG_PASSWORD) })
        assertEquals(Verdict.WRONG_PASSWORD, verify("guess") { throw failing(PdfErrorCodes.PASSWORD_REQUIRED) })
        // A user password opens the PDF but keeps its restrictions: the form asks for the permissions password.
        // zh-CN: 用户密码能打开 PDF 但保留限制: 表单请求权限密码.
        assertEquals(Verdict.NOT_OWNER, verify("user") { info(encrypted = true, denied = setOf(PdfContract.PERMISSIONS.first())) })
        // Other failures are left to the run, which reports them. zh-CN: 其他失败交给运行报告.
        assertEquals(Verdict.START, verify("owner") { throw IOException("disk") })
        assertEquals(listOf("owner", "guess", "guess", "user", "owner"), sent)
    }

    @Test
    fun thePasswordReachesMakeSearchable() = runBlocking<Unit> {
        val options = ExplorerPdfSearchablePlan.options("1-3", true, 200, "paddle-ocr", "pa ss")
        assertEquals("1-3", options.pages)
        assertTrue(options.force)
        assertEquals(200, options.ocrDpi)
        assertEquals("paddle-ocr", options.ocrOptions?.get(ExplorerPdfSearchablePlan.OCR_OPTION_ENGINE)?.asString)
        assertEquals("pa ss", options.password)
        val output = File(folder.root, "scan-searchable.pdf")
        var received: Triple<String?, PdfSearchableOptions, File>? = null
        val run = ExplorerPdfSearchablePlan.run(output, options) { password, request, file ->
            received = Triple(password, request, file)
            file.writeText("%PDF")
            mapOf("pageCount" to 3)
        }
        assertEquals(mapOf("pageCount" to 3), run.execute())
        assertEquals("pa ss", received?.first)
        assertSame(options, received?.second)
        assertEquals(output, received?.third)
        // A PDF without a password sends none, and no engine means no OCR options. zh-CN: 没有密码的 PDF 不发送密码; 未选引擎时没有 OCR 选项.
        val plain = ExplorerPdfSearchablePlan.options(null, false, 300, null, null)
        assertNull(plain.pages)
        assertNull(plain.ocrOptions)
        assertNull(plain.password)
        ExplorerPdfSearchablePlan.run(File(folder.root, "plain-searchable.pdf"), plain) { password, _, _ -> assertNull(password); emptyMap() }.execute()
    }

    @Test
    fun aPasswordTheRunNoLongerTakesLeavesNoOutput() {
        val output = File(folder.root, "scan-searchable.pdf")
        val options = ExplorerPdfSearchablePlan.options(null, false, 300, null, "old")
        val run = ExplorerPdfSearchablePlan.run(output, options) { _, _, file ->
            file.writeText("%PDF half")
            throw failing(PdfErrorCodes.WRONG_PASSWORD)
        }
        val error = try {
            runBlocking { run.execute() }
            null
        } catch (e: Exception) {
            e
        }
        // The file changed after the form took the password: the dialog asks to run the command again.
        // zh-CN: 表单接受密码后文件被改动: 对话框请用户重新运行命令.
        assertEquals(Failure.PASSWORD, error?.let(ExplorerPdfSearchablePlan::failureOf))
        assertFalse(run.finished)
        assertFalse(output.exists())
    }

    @Test
    fun cancellingARunWithAPasswordDeletesTheUnfinishedOutput() {
        val output = File(folder.root, "scan-searchable.pdf")
        val inside = CompletableDeferred<Unit>()
        val never = CompletableDeferred<Unit>()
        val run = ExplorerPdfSearchablePlan.run(output, ExplorerPdfSearchablePlan.options(null, false, 300, null, "owner")) { _, _, file ->
            file.writeText("%PDF half")
            inside.complete(Unit)
            never.await()
            mapOf("pageCount" to 1)
        }
        runBlocking {
            val job = async(Dispatchers.IO) { run.execute() }
            inside.await()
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
}
