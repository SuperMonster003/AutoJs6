package org.autojs.autojs.runtime.api.pdf

import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import org.autojs.autojs.core.plugin.pdf.PdfOcrSelection
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfOps

/**
 * The method table of the `pdf` script API shared by the Rhino module and the Node / Bun bridge (3-Paper PDF roadmap
 * P1.3, P1.5, appendix B): a call is parsed at once from its JSON arguments (so argument errors surface before any work,
 * synchronously in Rhino) and answers a [Work] that runs later, in the caller's coroutine, and returns plain script
 * values ([PdfTexts] for `text`, which each engine shapes itself). `render` (a bitmap), `open`, `view`, `isAvailable` and
 * `close` belong to the engines.
 *
 * The optional output argument (`output`, `outputDir`) follows one rule: a string is the output, `null` / `undefined`
 * asks for the default, and any other value means the output was left out and the value belongs to the next
 * parameter. `extract` and `delete`, whose next parameter (`pages`) may itself be a string, read a string there as the
 * output only when a page range follows it; `setOutline`, whose `items` may be null (clear the outline), reads a null
 * there as the default output only when another argument follows it.
 *
 * The methods of contract version 2 (P6.9, appendix B.6: `forms`, `fillForm`, `watermark`, `stamp`, `addTextLayer`,
 * `compress`, `setInfo`, `setOutline`, `makeSearchable`) need 3-Paper PDF 1.1.0; with 1.0.0 they end with `UNSUPPORTED`
 * and the upgrade hint (D58). Their `PdfDocument` forms take no `password`: `forms` asks the open document, the write
 * methods run on its file again with the password it was opened with (D70); `makeSearchable` recognizes the pages of
 * the open document and writes its file again (D63).
 *
 * zh-CN: `pdf` 脚本 API 的方法表, 由 Rhino 模块与 Node / Bun 桥接共用 (3-Paper PDF 路线图 P1.3, P1.5, 附录 B): 调用立即从 JSON 参数解析 (参数错误因此先于任何工作
 * 出现, 在 Rhino 中同步抛出), 返回稍后在调用方协程中运行的 [Work], 结果为普通脚本值 (`text` 返回 [PdfTexts], 由各引擎自行整理). `render` (位图), `open`, `view`,
 * `isAvailable` 与 `close` 归各引擎处理.
 *
 * 可选的输出参数 (`output`, `outputDir`) 遵循同一规则: 字符串即输出, `null` / `undefined` 表示使用默认输出, 其他值表示省略了输出, 该值属于下一个参数.
 * `extract` 与 `delete` 的下一个参数 (`pages`) 本身可能是字符串, 因此只有其后还跟着页码范围时, 才把该处的字符串视为输出; `setOutline` 的 `items` 可以是
 * null (清除大纲), 因此只有其后还有参数时, 才把该处的 null 视为默认输出.
 *
 * 契约版本 2 的方法 (P6.9, 附录 B.6: `forms`, `fillForm`, `watermark`, `stamp`, `addTextLayer`, `compress`, `setInfo`, `setOutline`,
 * `makeSearchable`) 需要 3-Paper PDF 1.1.0; 遇到 1.0.0 时以 `UNSUPPORTED` 加升级提示结束 (D58). 它们的 `PdfDocument` 形态不接受 `password`: `forms`
 * 询问已打开的文档, 写出方法以文档打开时的密码对其文件重新执行 (D70); `makeSearchable` 识别已打开文档的页并重新写出其文件 (D63).
 */
class PdfMethods(private val service: PdfService) {

    /** The work of one call; [run] gets the progress sink of `xxxAsync` (null for plain calls). zh-CN: 一次调用的工作; [run] 接收 `xxxAsync` 的进度接收方 (普通调用为 null). */
    fun interface Work {
        suspend fun run(progress: PdfProgressSink?): Any?
    }

    /**
     * The `pdf.<name>` call with [args]; null when [name] is not in the table. Argument errors are `INVALID_ARGUMENT`.
     * zh-CN: 带 [args] 的 `pdf.<name>` 调用; [name] 不在表中时为 null. 参数错误为 `INVALID_ARGUMENT`.
     */
    fun module(name: String, args: List<JsonElement?>): Work? {
        val a = Args("pdf.$name", args)
        return when (name) {
            "info" -> {
                val path = a.path("path")
                val options = PdfScriptArguments.open(a.next())
                a.done(2)
                Work { service.withDocument(path, options.password) { it.info() } }
            }
            "text" -> {
                val path = a.path("path")
                val options = PdfScriptArguments.text(a.next())
                validateOcr(options)
                a.done(2)
                Work { progress -> service.withDocument(path, options.password) { it.text(options, progress) } }
            }
            "outline" -> {
                val path = a.path("path")
                val options = PdfScriptArguments.open(a.next())
                a.done(2)
                Work { service.withDocument(path, options.password) { it.outline() } }
            }
            "search" -> {
                val path = a.path("path")
                val keyword = a.next()
                val options = PdfScriptArguments.search(keyword, a.next())
                a.done(3)
                Work { service.withDocument(path, options.password) { it.search(options) } }
            }
            "renderToFile" -> {
                val path = a.path("path")
                val page = a.next()
                val output = a.output("output")
                val options = PdfScriptArguments.render(page, a.next(), toFile = true)
                a.done(4)
                Work {
                    service.withDocument(path, options.password) { document ->
                        document.renderToFile(options, renderOutput(output, document.file.name, options))
                    }
                }
            }
            "images" -> {
                val path = a.path("path")
                val options = PdfScriptArguments.pages(a.next())
                a.done(2)
                Work { service.withDocument(path, options.password) { it.images(options.pages) } }
            }
            "extractImages" -> {
                val path = a.path("path")
                val output = a.output("outputDir")
                val options = PdfScriptArguments.extractImages(a.next())
                a.done(3)
                Work { progress ->
                    service.withDocument(path, options.password) { document ->
                        document.extractImages(service.output(output, path, "images", null), options.pages, options.namePattern, progress)
                    }
                }
            }
            "merge" -> {
                val inputs = PdfScriptArguments.paths(a.next(), "inputs", 1, PdfContract.MAX_RUN_INPUTS)
                val output = a.output("output")
                val files = inputs.map(service::file)
                val options = PdfScriptArguments.merge(files.map { it.name }, a.next())
                a.done(3)
                Work { progress -> service.run(PdfOps.MERGE, files, service.output(output, inputs.first(), "merge", PdfOutputPaths.EXTENSION_PDF), options.request, progress) }
            }
            "split" -> {
                val path = a.path("path")
                val output = a.output("outputDir")
                val options = PdfScriptArguments.split(a.next())
                a.done(3)
                Work { progress ->
                    service.withDocument(path, options.password) { document ->
                        document.split(options, service.output(output, path, "split", null), progress)
                    }
                }
            }
            "extract", "delete" -> {
                val path = a.path("path")
                val output = a.outputBeforeString("output")
                val pages = a.next()
                val options = if (name == "extract") PdfScriptArguments.extract(pages, a.next()) else PdfScriptArguments.delete(pages, a.next())
                a.done(4)
                save(path, output, name, options)
            }
            "reorder" -> {
                val path = a.path("path")
                val output = a.output("output")
                val options = PdfScriptArguments.reorder(a.next(), a.next())
                a.done(4)
                save(path, output, name, options)
            }
            "rotate" -> {
                val path = a.path("path")
                val output = a.output("output")
                val options = PdfScriptArguments.rotate(a.next(), a.next())
                a.done(4)
                save(path, output, name, options)
            }
            "fromImages" -> {
                val inputs = PdfScriptArguments.paths(a.next(), "paths", 1, PdfContract.MAX_RUN_INPUTS)
                val output = a.output("output")
                val options = PdfScriptArguments.fromImages(a.next())
                a.done(3)
                Work { progress -> service.run(PdfOps.FROM_IMAGES, inputs.map(service::file), service.output(output, inputs.first(), name, PdfOutputPaths.EXTENSION_PDF), options.request, progress) }
            }
            "fromText" -> {
                val text = PdfScriptArguments.content(a.next(), "text")
                val output = a.output("output")
                val options = PdfScriptArguments.fromText(a.next())
                a.done(3)
                Work { progress ->
                    service.fromText(text, options.fontPath, service.output(output, "text", name, PdfOutputPaths.EXTENSION_PDF), options.run.request, progress)
                }
            }
            "fromHtml" -> {
                val html = PdfScriptArguments.content(a.next(), "htmlOrPath")
                if (!PdfService.isHtml(html)) PdfScriptArguments.path(JsonPrimitive(html), "htmlOrPath")
                val output = a.output("output")
                val options = PdfScriptArguments.fromHtml(a.next())
                a.done(3)
                val source = if (PdfService.isHtml(html)) "html" else html
                Work { progress -> service.fromHtml(html, service.output(output, source, name, PdfOutputPaths.EXTENSION_PDF), options.request, progress) }
            }
            "encrypt", "decrypt" -> {
                val path = a.path("path")
                val output = a.output("output")
                val options = if (name == "encrypt") PdfScriptArguments.encrypt(a.next()) else PdfScriptArguments.decrypt(a.next())
                a.done(3)
                Work { progress -> service.run(options.op, listOf(service.file(path)), service.output(output, path, name, PdfOutputPaths.EXTENSION_PDF), options.request, progress) }
            }
            // Contract version 2 (P6.9, appendix B.6). zh-CN: 契约版本 2 (P6.9, 附录 B.6).
            "forms" -> {
                val path = a.path("path")
                val options = PdfScriptArguments.open(a.next())
                a.done(2)
                Work { service.withDocument(path, options.password) { it.forms() } }
            }
            "fillForm" -> {
                val path = a.path("path")
                val output = a.output("output")
                val edit = PdfEditArguments.fillForm(a.next(), a.next())
                a.done(4)
                editWork(path, output, edit)
            }
            "watermark", "stamp" -> {
                val path = a.path("path")
                val output = a.output("output")
                val edit = if (name == "watermark") PdfEditArguments.watermark(a.next()) else PdfEditArguments.stamp(a.next())
                a.done(3)
                editWork(path, output, edit)
            }
            "addTextLayer" -> {
                val path = a.path("path")
                val output = a.output("output")
                val edit = PdfEditArguments.addTextLayer(a.next(), a.next())
                a.done(4)
                editWork(path, output, edit)
            }
            "compress" -> {
                val path = a.path("path")
                val output = a.output("output")
                val edit = PdfEditArguments.compress(a.next())
                a.done(3)
                editWork(path, output, edit)
            }
            "setInfo" -> {
                val path = a.path("path")
                val output = a.output("output")
                val edit = PdfEditArguments.setInfo(a.next(), a.next())
                a.done(4)
                editWork(path, output, edit)
            }
            "setOutline" -> {
                val path = a.path("path")
                val output = a.outputBeforeNullable("output")
                val edit = PdfEditArguments.setOutline(a.next(), a.next())
                a.done(4)
                editWork(path, output, edit)
            }
            PdfSearchable.METHOD -> {
                val path = a.path("path")
                val output = a.output("output")
                val options = PdfEditArguments.makeSearchable(a.next())
                a.done(3)
                Work { progress ->
                    service.makeSearchable(null, service.file(path), options.password, options, service.output(output, path, name, PdfOutputPaths.EXTENSION_PDF), progress)
                }
            }
            else -> null
        }
    }

    /**
     * The `PdfDocument.<name>` call on [document]; null when [name] is not in the table.
     * zh-CN: [document] 上的 `PdfDocument.<name>` 调用; [name] 不在表中时为 null.
     */
    fun document(document: PdfDocumentHandle, name: String, args: List<JsonElement?>): Work? {
        val a = Args("PdfDocument.$name", args)
        return when (name) {
            "info" -> a.done(0).let { Work { document.info() } }
            "pageCount" -> a.done(0).let { Work { document.pageCount() } }
            "pageSize" -> {
                val page = PdfScriptArguments.page(a.next(), "page")
                a.done(1)
                Work { document.pageSize(page) }
            }
            "text" -> {
                val options = PdfScriptArguments.documentText(a.next())
                if (options.password != null) throw PdfScriptArguments.invalid("PdfDocument.text takes no password; the document is already open")
                validateOcr(options)
                a.done(1)
                Work { progress -> document.text(options, progress) }
            }
            "outline" -> a.done(0).let { Work { document.outline() } }
            "search" -> {
                val keyword = a.next()
                val options = PdfScriptArguments.search(keyword, a.next())
                noPassword(name, options.password)
                a.done(2)
                Work { document.search(options) }
            }
            "renderToFile" -> {
                val page = a.next()
                val output = a.output("output")
                val options = PdfScriptArguments.render(page, a.next(), toFile = true)
                noPassword(name, options.password)
                a.done(3)
                Work { document.renderToFile(options, renderOutput(output, document.file.name, options)) }
            }
            "images" -> {
                val options = PdfScriptArguments.documentPages(a.next())
                noPassword(name, options.password)
                a.done(1)
                Work { document.images(options.pages) }
            }
            "extractImages" -> {
                val output = a.output("outputDir")
                val options = PdfScriptArguments.extractImages(a.next())
                noPassword(name, options.password)
                a.done(2)
                Work { progress -> document.extractImages(service.output(output, document.file.name, "images", null), options.pages, options.namePattern, progress) }
            }
            "save" -> {
                val output = a.output("output")
                val options = PdfScriptArguments.save(a.next())
                noPassword(name, options.password)
                a.done(2)
                Work { progress -> document.save(options, service.output(output, document.file.name, "save", PdfOutputPaths.EXTENSION_PDF), progress) }
            }
            // Contract version 2 (P6.9, appendix B.6; D70). zh-CN: 契约版本 2 (P6.9, 附录 B.6; D70).
            "forms" -> a.done(0).let { Work { document.forms() } }
            "fillForm" -> {
                val output = a.output("output")
                val edit = PdfEditArguments.fillForm(a.next(), a.next())
                a.done(3)
                editWork(document, name, output, edit)
            }
            "watermark", "stamp" -> {
                val output = a.output("output")
                val edit = if (name == "watermark") PdfEditArguments.watermark(a.next()) else PdfEditArguments.stamp(a.next())
                a.done(2)
                editWork(document, name, output, edit)
            }
            "addTextLayer" -> {
                val output = a.output("output")
                val edit = PdfEditArguments.addTextLayer(a.next(), a.next())
                a.done(3)
                editWork(document, name, output, edit)
            }
            "compress" -> {
                val output = a.output("output")
                val edit = PdfEditArguments.compress(a.next())
                a.done(2)
                editWork(document, name, output, edit)
            }
            "setInfo" -> {
                val output = a.output("output")
                val edit = PdfEditArguments.setInfo(a.next(), null)
                a.done(2)
                editWork(document, name, output, edit)
            }
            "setOutline" -> {
                val output = a.outputBeforeNullable("output")
                val edit = PdfEditArguments.setOutline(a.next(), null)
                a.done(2)
                editWork(document, name, output, edit)
            }
            PdfSearchable.METHOD -> {
                val output = a.output("output")
                val options = PdfEditArguments.makeSearchable(a.next())
                noPassword(name, options.password)
                a.done(2)
                Work { progress ->
                    service.makeSearchable(document, document.file, document.password, options, service.output(output, document.file.name, name, PdfOutputPaths.EXTENSION_PDF), progress)
                }
            }
            else -> null
        }
    }

    /** A version-2 write method of the convenience layer: [path] opened with the `password` option. zh-CN: 便捷层的版本 2 写出方法: 以 `password` 选项打开 [path]. */
    private fun editWork(path: String, output: String?, edit: PdfEdit) = Work { progress ->
        service.edit(edit, service.file(path), edit.password, service.output(output, path, edit.method, PdfOutputPaths.EXTENSION_PDF), progress)
    }

    /** The same method on an open document: its file and the password it was opened with (D70). zh-CN: 已打开文档上的同一方法: 其文件与打开时的密码 (D70). */
    private fun editWork(document: PdfDocumentHandle, name: String, output: String?, edit: PdfEdit): Work {
        noPassword(name, edit.password)
        return Work { progress ->
            service.edit(edit, document.file, document.password, service.output(output, document.file.name, edit.method, PdfOutputPaths.EXTENSION_PDF), progress)
        }
    }

    private fun save(path: String, output: String?, operation: String, options: PdfScriptArguments.Save) = Work { progress ->
        service.withDocument(path, options.password) { document ->
            document.save(options, service.output(output, path, operation, PdfOutputPaths.EXTENSION_PDF), progress)
        }
    }

    private fun renderOutput(output: String?, source: String, options: PdfScriptArguments.Render) =
        service.output(output, source, "render-p${options.page}", PdfOutputPaths.extensionOf(options.format))

    private fun validateOcr(options: PdfScriptArguments.Text) {
        if (options.ocrOptions != null && options.ocr == PdfOcrMode.OFF) {
            throw PdfScriptArguments.invalid("'options.ocrOptions' needs ocr: true or 'always'")
        }
        PdfOcrSelection.of(options.ocrOptions, null)
    }

    private fun noPassword(name: String, password: String?) {
        if (password != null) throw PdfScriptArguments.invalid("PdfDocument.$name takes no password; the document is already open")
    }

    /** Positional reading of one call's arguments. zh-CN: 按位置读取一次调用的参数. */
    internal class Args(private val method: String, private val values: List<JsonElement?>) {

        private var position = 0

        fun next(): JsonElement? = values.getOrNull(position++)

        fun path(label: String): String = PdfScriptArguments.path(next(), label)

        /** The optional output (see the class comment). zh-CN: 可选的输出 (见类注释). */
        fun output(label: String): String? {
            val value = values.getOrNull(position)
            return when {
                value == null || value.isJsonNull -> {
                    if (position < values.size) position += 1
                    null
                }
                value.isJsonPrimitive && value.asJsonPrimitive.isString -> {
                    position += 1
                    PdfScriptArguments.path(value, label)
                }
                else -> null
            }
        }

        /** [output] before a parameter that may be a string itself: a string is the output only when a non-object follows. zh-CN: 位于自身也可能是字符串的参数之前的输出. */
        fun outputBeforeString(label: String): String? {
            val value = values.getOrNull(position)
            if (value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                val following = values.getOrNull(position + 1)
                if (following == null || following.isJsonNull || following.isJsonObject) return null
            }
            return output(label)
        }

        /**
         * [output] before a parameter that may be null itself (`setOutline`'s `items`): a null there is the default output
         * only when another argument follows, else it is that parameter.
         * zh-CN: 位于自身也可能为 null 的参数 (`setOutline` 的 `items`) 之前的输出: 只有其后还有参数时, 该处的 null 才是默认输出, 否则它属于该参数.
         */
        fun outputBeforeNullable(label: String): String? {
            val value = values.getOrNull(position)
            if ((value == null || value.isJsonNull) && position + 1 >= values.size) return null
            return output(label)
        }

        /** Refuses arguments past [max] (trailing `undefined` ignored). zh-CN: 拒绝超过 [max] 个的参数 (忽略末尾的 `undefined`). */
        fun done(max: Int) {
            val used = values.indexOfLast { it != null && !it.isJsonNull } + 1
            if (used > max) throw PdfScriptArguments.invalid("$method takes at most $max arguments, got $used")
        }
    }
}
