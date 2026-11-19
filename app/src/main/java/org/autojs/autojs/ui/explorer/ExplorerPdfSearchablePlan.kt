package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.runtime.api.pdf.PdfPageRanges
import org.autojs.plugin.pdf.api.PdfErrorCodes
import java.io.File

/**
 * The plain logic of the file manager command "Make searchable PDF" (3-Paper PDF roadmap D67, P6.11), kept apart from
 * the dialog ([ExplorerPdfSearchableUi]) so the JVM tests reach it: the output name (`<source name>-searchable.pdf` in
 * the source's directory, numbered like the plugin's own tools when taken, appendix D Q2), the checks of the fields
 * under "Advanced" (page range, DPI), the engine labels, the entry (the form, or the guide to Plugin Center when no OCR
 * engine is installed), the steps of the progress and the failures the dialog explains, and [Run], which deletes an
 * unfinished output when the dialog is closed.
 *
 * Plain Kotlin without Android types.
 *
 * zh-CN: 文件管理器命令 "生成可搜索 PDF" (3-Paper PDF 路线图 D67, P6.11) 的纯逻辑, 与对话框 ([ExplorerPdfSearchableUi]) 分开以便 JVM 测试:
 * 输出文件名 (源文件所在目录的 `<源名>-searchable.pdf`, 重名时与插件自己的工具一样编号, 附录 D Q2), "高级" 中各字段 (页范围, DPI) 的检查, 引擎名称,
 * 入口 (表单, 或没有安装 OCR 引擎时去插件中心的引导), 进度的步骤与对话框要解释的失败, 以及 [Run] (关闭对话框时删除未完成的输出).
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

        /** The PDF needs an open password, which the dialog does not ask for (appendix D Q231). zh-CN: PDF 设有打开密码 (附录 D Q231). */
        ENCRYPTED,

        /** Anything else: the message of the error. zh-CN: 其他: 显示错误消息. */
        OTHER,
    }

    fun failureOf(error: Throwable): Failure = when ((error as? PdfPluginException)?.code) {
        PdfErrorCodes.OCR_UNAVAILABLE -> Failure.NO_ENGINE
        PdfErrorCodes.PASSWORD_REQUIRED, PdfErrorCodes.WRONG_PASSWORD -> Failure.ENCRYPTED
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
