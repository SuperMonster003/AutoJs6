package org.autojs.autojs.ui.explorer

import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.runtime.api.pdf.PdfPageRanges
import org.autojs.autojs.runtime.api.pdf.PdfSearchableOptions
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import java.io.File

/**
 * The plain logic of the file manager command "Make searchable PDF" (3-Paper PDF roadmap D67, P6.11), kept apart from
 * the dialog ([ExplorerPdfSearchableUi]) so the JVM tests reach it: the output name (`<source name>-searchable.pdf` in
 * the source's directory, numbered like the plugin's own tools when taken, appendix D Q2), the checks of the fields
 * under "Advanced" (page range, DPI), the engine labels, the entry (the form, or the guide to Plugin Center when no OCR
 * engine is installed), the password of a protected PDF (appendix D Q231 (b): [check] while the form is open,
 * [checkPassword], [verify] before the run, [options]), the steps of the progress and the failures the dialog explains,
 * and [Run], which deletes an unfinished output when the dialog is closed.
 *
 * Plain Kotlin without Android types.
 *
 * zh-CN: 文件管理器命令 "生成可搜索 PDF" (3-Paper PDF 路线图 D67, P6.11) 的纯逻辑, 与对话框 ([ExplorerPdfSearchableUi]) 分开以便 JVM 测试:
 * 输出文件名 (源文件所在目录的 `<源名>-searchable.pdf`, 重名时与插件自己的工具一样编号, 附录 D Q2), "高级" 中各字段 (页范围, DPI) 的检查, 引擎名称,
 * 入口 (表单, 或没有安装 OCR 引擎时去插件中心的引导), 受保护 PDF 的密码 (附录 D Q231 (b): 表单打开期间 [check], [checkPassword], 运行前 [verify], [options]),
 * 进度的步骤与对话框要解释的失败, 以及 [Run] (关闭对话框时删除未完成的输出).
 *
 * 纯 Kotlin, 不依赖 Android 类型.
 */
internal object ExplorerPdfSearchablePlan {

    /** Added to the source's base name. zh-CN: 加在源文件基本名之后. */
    const val NAME_SUFFIX = "-searchable"

    const val EXTENSION = ".pdf"

    /** The DPI of the rendered pages, as `pdf.makeSearchable`. zh-CN: 页面渲染 DPI, 同 `pdf.makeSearchable`. */
    const val DEFAULT_DPI = 300

    /** The DPI the dialog takes: lower recognizes poorly, higher only costs time and memory. zh-CN: 对话框接受的 DPI. */
    val DPI_RANGE: IntRange = 72..600

    /** File names longer than this many UTF-8 bytes do not fit most file systems. zh-CN: 大多数文件系统的文件名字节上限. */
    const val MAX_NAME_BYTES = 255

    /** The engine names of `ocr` (`OcrPluginHost.AUTOMATIC_ENGINE_ORDER`), shown as is in every language. zh-CN: 引擎名称, 各语言不翻译. */
    private val ENGINE_NAMES = mapOf("mlkit-ocr" to "ML Kit OCR", "paddle-ocr" to "Paddle OCR", "rapid-ocr" to "Rapid OCR")

    /** The `ocrOptions` key that names the engine (`PaddleOcrOptionExtraKeys.ENGINE`). zh-CN: 指定引擎的 `ocrOptions` 键. */
    const val OCR_OPTION_ENGINE = "engine"

    enum class Entry {
        /** The form: an OCR engine is installed. zh-CN: 表单: 已安装 OCR 引擎. */
        FORM,

        /** The guide to Plugin Center: no OCR engine (D67). zh-CN: 去插件中心的引导: 没有 OCR 引擎 (D67). */
        NO_ENGINE,
    }

    /** What the command opens for the installed engines [availableEngines]. zh-CN: 已安装引擎为 [availableEngines] 时命令打开什么. */
    fun entry(availableEngines: List<String>): Entry = if (availableEngines.isEmpty()) Entry.NO_ENGINE else Entry.FORM

    /** The engine "Automatic" uses: the first of [availableEngines] (`OcrPluginHost.select` with `automatic`). zh-CN: "自动" 实际使用的引擎. */
    fun automaticEngine(availableEngines: List<String>): String? = availableEngines.firstOrNull()

    fun engineName(engine: String): String = ENGINE_NAMES[engine] ?: engine

    /**
     * The default output name: `<base>-searchable.pdf`, else `<base>-searchable (1).pdf`, `(2)` and so on, the first that
     * [taken] does not report (the numbering of the plugin's own tools, appendix D Q2).
     * zh-CN: 默认输出文件名: `<基本名>-searchable.pdf`, 被占用时依次为 `<基本名>-searchable (1).pdf`, `(2)` 等, 取 [taken] 未报告的第一个
     * (与插件自己的工具编号方式相同, 附录 D Q2).
     */
    fun defaultOutputName(sourceName: String, taken: (String) -> Boolean): String {
        val base = sourceName.substringBeforeLast('.').ifEmpty { sourceName } + NAME_SUFFIX
        if (!taken("$base$EXTENSION")) return "$base$EXTENSION"
        return generateSequence(1) { it + 1 }.map { "$base ($it)$EXTENSION" }.first { !taken(it) }
    }

    sealed interface NameCheck {
        data class Valid(val fileName: String) : NameCheck

        enum class Invalid : NameCheck { BLANK, BAD_CHARACTER, TOO_LONG, SAME_AS_SOURCE, EXISTS }
    }

    /**
     * Checks the output name the user typed: `.pdf` is added when missing; a name with a path separator or a control
     * character, longer than [MAX_NAME_BYTES], equal to the source's or [taken] is refused (the dialog never overwrites a
     * file, so [Run] may delete an unfinished output).
     * zh-CN: 检查用户输入的输出文件名: 缺少 `.pdf` 时补上; 含路径分隔符或控制字符, 超过 [MAX_NAME_BYTES], 与源文件同名或已被 [taken] 占用的名称被拒绝
     * (对话框从不覆盖文件, 因此 [Run] 可以删除未完成的输出).
     */
    fun checkOutputName(input: String, sourceName: String, taken: (String) -> Boolean): NameCheck {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." || trimmed.equals(EXTENSION, ignoreCase = true)) return NameCheck.Invalid.BLANK
        if (trimmed.any { it == '/' || it == '\\' || it.isISOControl() }) return NameCheck.Invalid.BAD_CHARACTER
        val name = if (trimmed.endsWith(EXTENSION, ignoreCase = true)) trimmed else "$trimmed$EXTENSION"
        if (name.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES) return NameCheck.Invalid.TOO_LONG
        if (name.equals(sourceName, ignoreCase = true)) return NameCheck.Invalid.SAME_AS_SOURCE
        if (taken(name)) return NameCheck.Invalid.EXISTS
        return NameCheck.Valid(name)
    }

    sealed interface PagesCheck {
        /** [range] is the normalized range, null for every page. zh-CN: [range] 为规范化的范围, null 表示全部页. */
        data class Valid(val range: String?) : PagesCheck

        data object Invalid : PagesCheck
    }

    /**
     * Checks the page range typed under "Advanced": blank for every page, else the syntax of `pdf.makeSearchable`
     * (`1-3,5`, `7-`), spaces ignored. Pages beyond the document are reported by the run (`PAGE_OUT_OF_RANGE`).
     * zh-CN: 检查 "高级" 中输入的页范围: 留空为全部页, 否则为 `pdf.makeSearchable` 的写法 (`1-3,5`, `7-`), 忽略空格. 超出文档的页由运行时报告
     * (`PAGE_OUT_OF_RANGE`).
     */
    fun checkPages(input: String): PagesCheck {
        val text = input.filterNot { it.isWhitespace() }
        if (text.isEmpty()) return PagesCheck.Valid(null)
        return try {
            PagesCheck.Valid(PdfPageRanges.normalize(text, "pages"))
        } catch (_: PdfPluginException) {
            PagesCheck.Invalid
        }
    }

    /** The DPI typed under "Advanced": blank for [DEFAULT_DPI], null when not an integer of [DPI_RANGE]. zh-CN: "高级" 中输入的 DPI. */
    fun checkDpi(input: String): Int? {
        val text = input.trim()
        if (text.isEmpty()) return DEFAULT_DPI
        return text.toIntOrNull()?.takeIf { it in DPI_RANGE }
    }

    /**
     * What the form knows about the source's protection (appendix D Q231 (b)). [check] finds it while the form is open, so
     * the form of a PDF without a password shows and starts as before, and only a protected one gets the password field.
     * Every write of the plugin saves the copy without encryption and needs the rights of the owner for it, which is why
     * a PDF that opens without a password but restricts changes asks for its permissions password.
     * zh-CN: 表单对源文件保护情况的了解 (附录 D Q231 (b)). [check] 在表单打开期间得出结果, 因此没有密码的 PDF 的表单照旧显示与开始, 只有受保护的 PDF
     * 才出现密码框. 插件的每次写出都把副本存为不加密的文件, 并为此需要所有者权限, 所以无需密码就能打开但限制修改的 PDF 要输入权限密码.
     */
    enum class Protection {
        /** Not encrypted, or encrypted without restrictions and opened without a password: no field. zh-CN: 未加密, 或加密但无限制且无需密码即可打开: 没有密码框. */
        NONE,

        /** An open password: the PDF does not open without one. zh-CN: 打开密码: 没有密码打不开. */
        OPEN_PASSWORD,

        /** Opens without a password but restricts changes: the copy needs the permissions (owner) password. zh-CN: 无需密码即可打开但限制修改: 副本需要权限 (所有者) 密码. */
        OWNER_PASSWORD,

        /** The check failed otherwise (no plugin, an unreadable file): no field, the run reports the error. zh-CN: 检查因其他原因失败: 没有密码框, 由运行报告错误. */
        UNKNOWN,
        ;

        /** Whether the form shows the password field and needs it filled in. zh-CN: 表单是否显示密码框并要求填写. */
        val needsPassword: Boolean get() = this == OPEN_PASSWORD || this == OWNER_PASSWORD
    }

    /**
     * Opens the source in the plugin with a password (null: none), answers its `PdfInfo` (`encrypted`, `permissions`) and
     * closes it again: `PdfService.openFile` and `PdfDocumentHandle.info` in the dialog, a fake in the tests.
     * zh-CN: 用给定密码 (null 为不带密码) 在插件中打开源文件, 返回其 `PdfInfo` (`encrypted`, `permissions`) 后再关闭: 对话框中为 `PdfService.openFile` 与
     * `PdfDocumentHandle.info`, 测试中为假实现.
     */
    fun interface Inspector {
        suspend fun inspect(password: String?): Map<String, Any?>
    }

    /**
     * The check of the form: opens the source without a password. An open password shows as `PASSWORD_REQUIRED`; an
     * encrypted PDF that opens but lacks one of the permissions needs the permissions password; any other failure is
     * [Protection.UNKNOWN] and left to the run.
     * zh-CN: 表单的检查: 不带密码打开源文件. 打开密码表现为 `PASSWORD_REQUIRED`; 能打开但缺少任一权限的加密 PDF 需要权限密码; 其他失败为
     * [Protection.UNKNOWN], 交给运行处理.
     */
    suspend fun check(inspector: Inspector): Protection = try {
        if (restricted(inspector.inspect(null))) Protection.OWNER_PASSWORD else Protection.NONE
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        if (isPasswordError(t)) Protection.OPEN_PASSWORD else Protection.UNKNOWN
    }

    sealed interface PasswordCheck {
        /** [password] goes to `makeSearchable`; null when the PDF needs none. zh-CN: [password] 交给 `makeSearchable`; PDF 不需要密码时为 null. */
        data class Valid(val password: String?) : PasswordCheck

        enum class Invalid : PasswordCheck { BLANK, TOO_LONG }
    }

    /**
     * Checks the password typed for [protection]: ignored (null) when the PDF needs none; else required, at most
     * `PdfContract.MAX_PASSWORD_LENGTH` characters and taken exactly as typed (spaces may belong to it).
     * zh-CN: 按 [protection] 检查输入的密码: PDF 不需要密码时忽略 (null); 否则必填, 至多 `PdfContract.MAX_PASSWORD_LENGTH` 个字符, 按输入原样使用
     * (空格可能是密码的一部分).
     */
    fun checkPassword(protection: Protection, input: String): PasswordCheck = when {
        !protection.needsPassword -> PasswordCheck.Valid(null)
        input.isEmpty() -> PasswordCheck.Invalid.BLANK
        input.length > PdfContract.MAX_PASSWORD_LENGTH -> PasswordCheck.Invalid.TOO_LONG
        else -> PasswordCheck.Valid(input)
    }

    enum class Verdict {
        /** Start the run: the password opens the PDF with the rights to write the copy, or the check failed otherwise (the run reports that). zh-CN: 开始运行. */
        START,

        /** The password does not open the PDF: the form stays and says so. zh-CN: 密码打不开 PDF: 留在表单并提示. */
        WRONG_PASSWORD,

        /** It opens the PDF but restricts changes (a user password): the form stays and asks for the permissions password. zh-CN: 能打开但限制修改 (用户密码): 留在表单, 请求权限密码. */
        NOT_OWNER,
    }

    /**
     * Tries [password] before the run, so a wrong one keeps the form open instead of failing after the recognition.
     * zh-CN: 运行前试用 [password], 这样密码错误时留在表单, 而不是在识别之后才失败.
     */
    suspend fun verify(inspector: Inspector, password: String): Verdict = try {
        if (restricted(inspector.inspect(password))) Verdict.NOT_OWNER else Verdict.START
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        if (isPasswordError(t)) Verdict.WRONG_PASSWORD else Verdict.START
    }

    /**
     * Encrypted with one of the permissions missing: the access is a user's, and the plugin writes no copy without the
     * owner's (`PERMISSION_DENIED`). With every permission the access may still be a user's; `PdfInfo` cannot tell.
     * zh-CN: 加密且缺少任一权限: 为用户访问, 插件没有所有者权限时不写副本 (`PERMISSION_DENIED`). 权限齐全时仍可能是用户访问, `PdfInfo` 无法区分.
     */
    private fun restricted(info: Map<String, Any?>): Boolean {
        if (info["encrypted"] != true) return false
        val permissions = info["permissions"] as? Map<*, *> ?: return true
        return !PdfContract.PERMISSIONS.all { permissions[it] == true }
    }

    private fun isPasswordError(error: Throwable) = (error as? PdfPluginException)?.code.let { it == PdfErrorCodes.PASSWORD_REQUIRED || it == PdfErrorCodes.WRONG_PASSWORD }

    /**
     * The `makeSearchable` options of the form; [password] (Q231 (b)) is null when the PDF needs none.
     * zh-CN: 表单的 `makeSearchable` 选项; PDF 不需要密码时 [password] (Q231 (b)) 为 null.
     */
    fun options(pages: String?, force: Boolean, dpi: Int, engine: String?, password: String?): PdfSearchableOptions =
        PdfSearchableOptions(pages, force, dpi, engine?.let { JsonObject().apply { addProperty(OCR_OPTION_ENGINE, it) } }, password)

    /**
     * Runs `makeSearchable` of the source into an output with the password that opens the source: `PdfService.makeSearchable`
     * in the dialog, a fake in the tests.
     * zh-CN: 以打开源文件的密码对源文件执行 `makeSearchable` 并写入输出: 对话框中为 `PdfService.makeSearchable`, 测试中为假实现.
     */
    fun interface Searcher {
        suspend fun makeSearchable(password: String?, options: PdfSearchableOptions, output: File): Map<String, Any?>
    }

    /**
     * The [Run] of [options] into [output]: the password of [options] opens the source for both stages of `makeSearchable`.
     * zh-CN: 把 [options] 写入 [output] 的 [Run]: [options] 中的密码在 `makeSearchable` 的两个阶段都用于打开源文件.
     */
    fun run(output: File, options: PdfSearchableOptions, searcher: Searcher): Run = Run(output) { searcher.makeSearchable(options.password, options, output) }

    sealed interface Step {
        /** Page [current] of [total] recognized (`ocr` stage). zh-CN: 已识别 [total] 页中的 [current] 页 (`ocr` 阶段). */
        data class Recognizing(val current: Int, val total: Int) : Step

        /** The plugin writes the text layer, [percent] done. zh-CN: 插件写入文字层, 已完成 [percent]. */
        data class Writing(val percent: Int) : Step
    }

    /** The step a progress value of `pdf.makeSearchable` stands for. zh-CN: `pdf.makeSearchable` 的进度值代表的步骤. */
    fun stepOf(progress: Map<String, Any?>): Step {
        fun int(key: String) = (progress[key] as? Number)?.toInt() ?: 0
        return if (progress["stage"] == PdfOcr.STAGE_OCR) {
            Step.Recognizing(int("current"), int("total"))
        } else {
            Step.Writing(int("percent").coerceIn(0, 100))
        }
    }

    enum class Failure {
        /** No OCR engine after all (uninstalled meanwhile): the guide to Plugin Center. zh-CN: 实际没有 OCR 引擎: 去插件中心的引导. */
        NO_ENGINE,

        /**
         * The password no longer opens the PDF although [verify] took it (the file changed meanwhile): run the command again
         * (appendix D Q231 (b)).
         * zh-CN: [verify] 接受的密码后来打不开 PDF (期间文件被改动): 重新运行命令 (附录 D Q231 (b)).
         */
        PASSWORD,

        /** Anything else: the message of the error. zh-CN: 其他: 显示错误消息. */
        OTHER,
    }

    fun failureOf(error: Throwable): Failure = when {
        (error as? PdfPluginException)?.code == PdfErrorCodes.OCR_UNAVAILABLE -> Failure.NO_ENGINE
        isPasswordError(error) -> Failure.PASSWORD
        else -> Failure.OTHER
    }

    /**
     * One run of the command: [work] writes [output], a name that was free when the dialog chose it ([checkOutputName]).
     * A failure or a cancellation of [execute] deletes [output], and [discard] (closing the dialog) deletes it unless the
     * run finished, so no unfinished output stays in the directory (D67; the plugin writes through a part file anyway).
     * zh-CN: 命令的一次运行: [work] 写入 [output] (对话框选定时未被占用的名称, [checkOutputName]). [execute] 失败或被取消时删除 [output],
     * [discard] (关闭对话框) 在运行未完成时删除它, 因此目录中不会留下未完成的输出 (D67; 插件本身也经分段文件写出).
     */
    class Run(private val output: File, private val work: suspend () -> Map<String, Any?>) {

        @Volatile
        var finished = false
            private set

        suspend fun execute(): Map<String, Any?> {
            try {
                return work().also { finished = true }
            } catch (t: Throwable) {
                discard()
                throw t
            }
        }

        /** Deletes [output] unless the run finished; answers whether no unfinished output is left. zh-CN: 运行未完成时删除 [output]. */
        fun discard(): Boolean = finished || !output.exists() || output.delete()
    }
}
