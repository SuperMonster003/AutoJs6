package org.autojs.autojs.runtime.api.pdf

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import kotlin.math.floor

/**
 * Argument normalization of the `pdf` script API (3-Paper PDF roadmap P1.3, appendix B): script values arrive as Gson
 * trees (the Rhino layer serializes each argument like `JSON.stringify`, Node and Bun send JSON) and leave as typed
 * requests whose plugin part is a [PdfRequest] of contract keys. Unknown option keys are refused by name (D28), page
 * ranges become the contract's range string, ranges and ceilings follow [PdfContract], and every refusal is an
 * `INVALID_ARGUMENT`. Paths stay unresolved here (the service applies the working directory). Nothing here touches Rhino
 * or Android, so the JVM tests cover it.
 *
 * zh-CN: `pdf` 脚本 API 的参数规整 (3-Paper PDF 路线图 P1.3, 附录 B): 脚本值以 Gson 树到达 (Rhino 层像 `JSON.stringify` 那样序列化每个参数,
 * Node 与 Bun 发送 JSON), 离开时是带类型的请求, 其插件部分是由契约键组成的 [PdfRequest]. 未知选项键按名拒绝 (D28), 页码范围转为契约的范围字符串,
 * 取值范围与上限遵循 [PdfContract], 每个拒绝都是 `INVALID_ARGUMENT`. 路径在这里不解析 (由服务应用工作目录). 这里不触碰 Rhino 与 Android, 因此由 JVM 测试覆盖.
 */
object PdfScriptArguments {

    /** The callback option the Rhino layer takes out before serializing; ignored here. zh-CN: Rhino 层在序列化前取走的回调选项; 这里忽略. */
    const val ON_PROGRESS = "onProgress"

    /** Default resolution of the OCR branch of `text` (Q6). zh-CN: `text` 的 OCR 分支的默认分辨率 (Q6). */
    const val DEFAULT_OCR_DPI = 300

    private val URI_SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]+:")
    private val NAME_PATTERN_FORBIDDEN = Regex("[/\\\\\u0000]")

    class Open(val password: String?)

    class Text(
        val password: String?,
        val pages: String?,
        val layout: String?,
        val ocr: PdfOcrMode,
        val ocrDpi: Int,
        val ocrOptions: JsonObject?,
    )

    class Search(val keyword: String, val password: String?, val request: PdfRequest, val limit: Int)

    class Render(val page: Int, val password: String?, val request: PdfRequest, val format: String)

    class Pages(val password: String?, val pages: String?)

    class ExtractImages(val password: String?, val pages: String?, val namePattern: String?)

    class Save(val password: String?, val request: PdfRequest)

    class Split(val password: String?, val request: PdfRequest, val namePattern: String?)

    class Run(val op: String, val request: PdfRequest)

    class View(val password: String?, val request: PdfRequest)

    class Close(val finish: Boolean)

    // Positional values.

    /** A path argument: a non-blank string that is not a URI (`content://` and the like are refused). zh-CN: 路径参数: 非空白且不是 URI 的字符串 (拒绝 `content://` 等). */
    fun path(value: JsonElement?, label: String): String {
        val text = string(value, label)
        if (text.isBlank()) throw invalid("'$label' must not be blank")
        if (URI_SCHEME.containsMatchIn(text) && !isWindowsDrive(text)) throw invalid("'$label' must be a file path, URIs are not accepted: ${text.take(60)}")
        return text
    }

    /** Like [path], null when the value is absent, null or `undefined`. zh-CN: 同 [path], 值缺失, 为 null 或 `undefined` 时为 null. */
    fun optionalPath(value: JsonElement?, label: String): String? = if (value == null || value.isJsonNull) null else path(value, label)

    /** A non-empty array of paths. zh-CN: 非空的路径数组. */
    fun paths(value: JsonElement?, label: String, min: Int, max: Int): List<String> {
        if (value == null || value.isJsonNull || !value.isJsonArray) throw invalid("'$label' must be an array of paths, got ${brief(value)}")
        val array = value.asJsonArray
        if (array.size() < min || array.size() > max) throw invalid("'$label' must hold $min to $max paths, got ${array.size()}")
        return array.mapIndexed { index, element -> path(element, "$label[$index]") }
    }

    /** A page number counted from 1. zh-CN: 从 1 计的页码. */
    fun page(value: JsonElement?, label: String): Int = integral(required(value, label), label, 1.0, Int.MAX_VALUE.toDouble()).toInt()

    /** A required page range (`'1-3,5,8-'`, a page number or an array of page numbers). zh-CN: 必填的页码范围 (`'1-3,5,8-'`, 页码或页码数组). */
    fun pageRange(value: JsonElement?, label: String): String = PdfPageRanges.of(value, label) ?: throw invalid("'$label' is required")

    /** The new page order of `reorder`: page numbers counted from 1. zh-CN: `reorder` 的新页序: 从 1 计的页码. */
    fun order(value: JsonElement?, label: String): IntArray {
        if (value == null || value.isJsonNull || !value.isJsonArray || value.asJsonArray.isEmpty) throw invalid("'$label' must be a non-empty array of page numbers, got ${brief(value)}")
        return value.asJsonArray.mapIndexed { index, element -> integral(element, "$label[$index]", 1.0, Int.MAX_VALUE.toDouble()).toInt() }.toIntArray()
    }

    /** A clockwise rotation, a multiple of 90. zh-CN: 顺时针旋转角度, 90 的倍数. */
    fun degrees(value: JsonElement?, label: String): Int {
        val degrees = integral(required(value, label), label, -36000.0, 36000.0).toInt()
        if (degrees % 90 != 0) throw invalid("'$label' must be a multiple of 90, got $degrees")
        return degrees
    }

    /** A search keyword of the contract's length. zh-CN: 符合契约长度的搜索关键词. */
    fun keyword(value: JsonElement?, label: String): String {
        val keyword = string(value, label)
        if (keyword.length !in PdfContract.MIN_KEYWORD_LENGTH..PdfContract.MAX_KEYWORD_LENGTH) {
            throw invalid("'$label' must have ${PdfContract.MIN_KEYWORD_LENGTH} to ${PdfContract.MAX_KEYWORD_LENGTH} characters, got ${keyword.length}")
        }
        return keyword
    }

    /** The text of `fromText` (any string, empty included). zh-CN: `fromText` 的正文 (任意字符串, 包括空串). */
    fun content(value: JsonElement?, label: String): String = string(value, label)

    // Options of the methods (appendix B).

    fun open(value: JsonElement?, label: String = "options"): Open = PdfOptions.of(value, label).run {
        Open(password()).also { finish() }
    }

    fun text(value: JsonElement?, label: String = "options"): Text = PdfOptions.of(value, label).run {
        val ocr = ocrMode("ocr")
        val ocrDpi = int("ocrDpi", PdfContract.MIN_DPI..PdfContract.MAX_DPI) ?: DEFAULT_OCR_DPI
        val ocrOptions = obj("ocrOptions")
        Text(password(), pages("pages"), choice("layout", PdfContract.LAYOUTS), ocr, ocrDpi, ocrOptions).also { finish() }
    }

    /** The pages of `PdfDocument.text(pages?)`: a range or an options object. zh-CN: `PdfDocument.text(pages?)` 的页: 范围或选项对象. */
    fun documentText(value: JsonElement?, label: String = "pages"): Text =
        if (value != null && value.isJsonObject) text(value, "options") else Text(null, PdfPageRanges.of(value, label), null, PdfOcrMode.OFF, DEFAULT_OCR_DPI, null)

    fun search(keyword: JsonElement?, value: JsonElement?, label: String = "options"): Search = PdfOptions.of(value, label).run {
        val request = PdfRequest()
            .put(PdfContract.KEY_KEYWORD, keyword(keyword, "keyword"))
            .putIfNotNull(PdfContract.KEY_PAGES, pages("pages"))
            .putIfNotNull(PdfContract.KEY_CASE_SENSITIVE, bool("caseSensitive"))
            .putIfNotNull(PdfContract.KEY_WHOLE_WORD, bool("wholeWord"))
        val limit = int("limit", 1..PdfContract.MAX_SEARCH_HITS) ?: PdfContract.MAX_SEARCH_HITS
        Search(request.string(PdfContract.KEY_KEYWORD)!!, password(), request, limit).also { finish() }
    }

    /**
     * The options of `render` ([toFile] false) or `renderToFile` ([toFile] true; adds `format` and `quality`); [extra] names
     * further keys the caller reads itself from the returned reader before it is finished (Node's `encoding`, `output`).
     * zh-CN: `render` ([toFile] 为 false) 或 `renderToFile` ([toFile] 为 true; 另有 `format` 与 `quality`) 的选项; [extra] 指明调用方自行读取的其他键.
     */
    fun render(page: JsonElement?, value: JsonElement?, toFile: Boolean, label: String = "options", extra: (PdfOptions) -> Unit = {}): Render =
        PdfOptions.of(value, label).run {
            val number = page(page, "page")
            val request = PdfRequest().put(PdfContract.KEY_PAGE, number)
            val sizes = listOfNotNull(
                int("dpi", PdfContract.MIN_DPI..PdfContract.MAX_DPI)?.let { PdfContract.KEY_DPI to it },
                positive("scale")?.let { scale ->
                    // The plugin turns the scale into dpi the same way and refuses what falls outside (plugin roadmap Q310 (a)).
                    // zh-CN: 插件以同样的方式把倍数换算为 dpi 并拒绝范围之外的值 (插件路线图 Q310 (a)).
                    val dpi = scale * POINTS_PER_INCH
                    if (dpi < PdfContract.MIN_DPI || dpi > PdfContract.MAX_DPI) {
                        throw invalid("'$label.scale' times 72 must be ${PdfContract.MIN_DPI} to ${PdfContract.MAX_DPI} dpi, got $scale")
                    }
                    PdfContract.KEY_SCALE to scale
                },
                int("width", 1..Int.MAX_VALUE)?.let { PdfContract.KEY_WIDTH to it },
                int("height", 1..Int.MAX_VALUE)?.let { PdfContract.KEY_HEIGHT to it },
            )
            if (sizes.size > 1) throw invalid("'$label' takes at most one of dpi, scale, width and height, got ${sizes.joinToString { it.first }}")
            sizes.firstOrNull()?.let { (key, size) -> request.put(key, size) }
            request.putIfNotNull(PdfContract.KEY_TRANSPARENT, bool("transparent"))
            var format = PdfContract.FORMAT_PNG
            if (toFile) {
                format = format("format") ?: PdfContract.FORMAT_PNG
                request.put(PdfContract.KEY_FORMAT, format)
                int("quality", PdfContract.MIN_QUALITY..PdfContract.MAX_QUALITY)?.let { request.put(PdfContract.KEY_QUALITY, it) }
            }
            val password = password()
            extra(this)
            finish()
            Render(number, password, request, format)
        }

    fun pages(value: JsonElement?, label: String = "options"): Pages = PdfOptions.of(value, label).run {
        Pages(password(), pages("pages")).also { finish() }
    }

    /** `PdfDocument.images(pages?)`: a range or an options object. zh-CN: `PdfDocument.images(pages?)`: 范围或选项对象. */
    fun documentPages(value: JsonElement?, label: String = "pages"): Pages =
        if (value != null && value.isJsonObject) pages(value, "options") else Pages(null, PdfPageRanges.of(value, label))

    fun extractImages(value: JsonElement?, label: String = "options"): ExtractImages = PdfOptions.of(value, label).run {
        ExtractImages(password(), pages("pages"), namePattern("namePattern")).also { finish() }
    }

    /** `PdfDocument.save(output, { pages, order, rotate, delete })`. zh-CN: `PdfDocument.save(output, { pages, order, rotate, delete })`. */
    fun save(value: JsonElement?, label: String = "options"): Save = PdfOptions.of(value, label).run {
        val request = PdfRequest()
            .putIfNotNull(PdfContract.KEY_PAGES, pages("pages"))
            .putIfNotNull(PdfContract.KEY_DELETE_PAGES, pages("delete"))
        element("order")?.let { request.put(PdfContract.KEY_ORDER, order(it, "$label.order")) }
        element("rotate")?.let { rotate ->
            if (rotate.isJsonObject) {
                PdfOptions.of(rotate, "$label.rotate").run {
                    request.put(PdfContract.KEY_DEGREES, degrees(element("degrees"), "$label.rotate.degrees"))
                    request.putIfNotNull(PdfContract.KEY_ROTATE_PAGES, pages("pages"))
                    finish()
                }
            } else {
                request.put(PdfContract.KEY_DEGREES, degrees(rotate, "$label.rotate"))
            }
        }
        Save(password(), request).also { finish() }
    }

    /** `extract(path, output, pages, { password })`. zh-CN: `extract(path, output, pages, { password })`. */
    fun extract(pages: JsonElement?, value: JsonElement?, label: String = "options"): Save = PdfOptions.of(value, label).run {
        Save(password(), PdfRequest().put(PdfContract.KEY_PAGES, pageRange(pages, "pages"))).also { finish() }
    }

    /** `delete(path, output, pages, { password })`. zh-CN: `delete(path, output, pages, { password })`. */
    fun delete(pages: JsonElement?, value: JsonElement?, label: String = "options"): Save = PdfOptions.of(value, label).run {
        Save(password(), PdfRequest().put(PdfContract.KEY_DELETE_PAGES, pageRange(pages, "pages"))).also { finish() }
    }

    /** `reorder(path, output, order[], { password })`. zh-CN: `reorder(path, output, order[], { password })`. */
    fun reorder(order: JsonElement?, value: JsonElement?, label: String = "options"): Save = PdfOptions.of(value, label).run {
        Save(password(), PdfRequest().put(PdfContract.KEY_ORDER, order(order, "order"))).also { finish() }
    }

    /** `rotate(path, output, degrees, { pages, password })`. zh-CN: `rotate(path, output, degrees, { pages, password })`. */
    fun rotate(degrees: JsonElement?, value: JsonElement?, label: String = "options"): Save = PdfOptions.of(value, label).run {
        val request = PdfRequest().put(PdfContract.KEY_DEGREES, degrees(degrees, "degrees")).putIfNotNull(PdfContract.KEY_ROTATE_PAGES, pages("pages"))
        Save(password(), request).also { finish() }
    }

    /** `split(path, outputDir, { ranges | every, namePattern, password })`. zh-CN: `split(path, outputDir, { ranges | every, namePattern, password })`. */
    fun split(value: JsonElement?, label: String = "options"): Split = PdfOptions.of(value, label).run {
        val ranges = element("ranges")?.let { ranges ->
            if (!ranges.isJsonArray || ranges.asJsonArray.isEmpty) throw invalid("'$label.ranges' must be a non-empty array of page ranges, got ${brief(ranges)}")
            if (ranges.asJsonArray.size() > PdfContract.MAX_SPLIT_OUTPUTS) throw invalid("'$label.ranges' holds more than ${PdfContract.MAX_SPLIT_OUTPUTS} parts")
            ranges.asJsonArray.mapIndexed { index, range -> pageRange(range, "$label.ranges[$index]") }.toTypedArray()
        }
        val every = int("every", 1..Int.MAX_VALUE)
        val request = when {
            ranges != null && every != null -> throw invalid("'$label' takes one of ranges and every, not both")
            ranges != null -> PdfRequest().put(PdfContract.KEY_RANGES, ranges)
            every != null -> PdfRequest().put(PdfContract.KEY_EVERY, every)
            else -> throw invalid("'$label' needs ranges or every")
        }
        Split(password(), request, namePattern("namePattern")).also { finish() }
    }

    /**
     * `merge(inputs[], output, { outline, passwords, displayNames })`; [fileNames] holds the file name of each input: its
     * size checks the length of `passwords` and `displayNames`. `displayNames` titles the entry of each input in the
     * merged outline (appendix D Q31 = B, opened to scripts by Q81 = B): one string (or null) per input; a null item takes
     * the file name of its input without a trailing `.pdf`, and a blank item lets the plugin fall back to the document
     * title. Without the option the host sends those file names, and leaves them out when they would push the request past
     * [MERGE_REQUEST_BUDGET] (many long names; the plugin then falls back to the document titles). Names a script gave are
     * never left out: past the budget the call fails with `LIMIT_EXCEEDED` (3-Paper board Q110).
     * zh-CN: [fileNames] 是各输入的文件名: 其数量用于检查 `passwords` 与 `displayNames` 的长度. `displayNames` 为合并书签中各输入的条目命名
     * (附录 D Q31 = B, Q81 = B 向脚本开放): 每个输入一个字符串 (或 null); null 项取该输入去掉末尾 `.pdf` 的文件名, 空白项让插件回退为文档标题.
     * 未给出该选项时宿主发送这些文件名, 名称会使请求超过 [MERGE_REQUEST_BUDGET] 时 (大量长文件名) 不发送, 插件回退为文档标题. 脚本给出的名称
     * 不会被省略: 超出预算时调用以 `LIMIT_EXCEEDED` 失败 (3-Paper 看板 Q110).
     */
    fun merge(fileNames: List<String>, value: JsonElement?, label: String = "options"): Run = PdfOptions.of(value, label).run {
        val inputCount = fileNames.size
        val request = PdfRequest().putIfNotNull(PdfContract.KEY_OUTLINE, choice("outline", PdfContract.OUTLINE_MODES))
        element("passwords")?.let { passwords ->
            if (!passwords.isJsonArray || passwords.asJsonArray.size() != inputCount) {
                throw invalid("'$label.passwords' must be an array with one password (or null) per input, got ${brief(passwords)}")
            }
            request.put(PdfContract.KEY_PASSWORDS, passwords.asJsonArray.mapIndexed { index, password ->
                if (password.isJsonNull) "" else passwordOf(password, "$label.passwords[$index]")
            }.toTypedArray())
        }
        val given = element("displayNames")?.let { names ->
            if (!names.isJsonArray || names.asJsonArray.size() != inputCount) {
                throw invalid("'$label.displayNames' must be an array with one name (or null) per input, got ${brief(names)}")
            }
            names.asJsonArray.mapIndexed { index, name ->
                if (name.isJsonNull) displayNameOf(fileNames[index]) else string(name, "$label.displayNames[$index]")
            }
        }
        val names = PdfRequest().put(PdfContract.KEY_DISPLAY_NAMES, (given ?: fileNames.map(::displayNameOf)).toTypedArray())
        val fits = request.estimatedParcelBytes() + names.estimatedParcelBytes() <= MERGE_REQUEST_BUDGET
        if (!fits && given != null) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "'$label.displayNames' make the merge request larger than $MERGE_REQUEST_BUDGET bytes")
        }
        Run(PdfOps.MERGE, if (fits) request.plus(names) else request).also { finish() }
    }

    /**
     * Parcel bytes a merge request may use before the host leaves its own `displayNames` out (or refuses those of the
     * script): [PdfContract.MAX_OPTIONS_BYTES] less 1 KiB for the Bundle header and the keys the plugin host adds (contract
     * version, operation).
     * zh-CN: 宿主省略自己的 `displayNames` (或拒绝脚本给出的) 之前合并请求可用的 parcel 字节数: [PdfContract.MAX_OPTIONS_BYTES] 减去留给
     * Bundle 头与插件宿主附加键 (契约版本, 操作名) 的 1 KiB.
     */
    const val MERGE_REQUEST_BUDGET = PdfContract.MAX_OPTIONS_BYTES - 1024

    /**
     * The display name of a merge input: [fileName] without a trailing `.pdf` (any case); a name that is only `.pdf` stays.
     * zh-CN: 合并输入的显示名: 去掉末尾 `.pdf` (不区分大小写) 的 [fileName]; 名称只有 `.pdf` 时保持原样.
     */
    fun displayNameOf(fileName: String): String =
        if (fileName.length > PDF_SUFFIX.length && fileName.endsWith(PDF_SUFFIX, ignoreCase = true)) fileName.dropLast(PDF_SUFFIX.length) else fileName

    private const val PDF_SUFFIX = ".pdf"

    /** `fromImages(paths[], output, { pageSize, fit, margin, orientation, quality })`. zh-CN: 见方法签名. */
    fun fromImages(value: JsonElement?, label: String = "options"): Run = PdfOptions.of(value, label).run {
        val request = pageLayout(this)
            .putIfNotNull(PdfContract.KEY_FIT, choice("fit", PdfContract.FITS))
            .putIfNotNull(PdfContract.KEY_ORIENTATION, choice("orientation", PdfContract.ORIENTATIONS))
        element("quality")?.let { quality ->
            if (quality.isJsonPrimitive && quality.asJsonPrimitive.isString) {
                if (quality.asString != PdfContract.QUALITY_LOSSLESS) throw invalid("'$label.quality' must be 1 to 100 or '${PdfContract.QUALITY_LOSSLESS}', got ${brief(quality)}")
                request.put(PdfContract.KEY_QUALITY, PdfContract.QUALITY_LOSSLESS)
            } else {
                request.put(PdfContract.KEY_QUALITY, integral(quality, "$label.quality", PdfContract.MIN_QUALITY.toDouble(), PdfContract.MAX_QUALITY.toDouble()).toInt())
            }
        }
        Run(PdfOps.FROM_IMAGES, request).also { finish() }
    }

    /** `fromText(text, output, { pageSize, margin, fontSize, fontPath, lineSpacing, title })`; `fontPath` is read by the caller. zh-CN: `fontPath` 由调用方读取. */
    class FromText(val run: Run, val fontPath: String?)

    fun fromText(value: JsonElement?, label: String = "options"): FromText = PdfOptions.of(value, label).run {
        val request = pageLayout(this)
            .putIfNotNull(PdfContract.KEY_FONT_SIZE, positive("fontSize", MAX_TEXT_FONT_SIZE)?.toFloat())
            .putIfNotNull(PdfContract.KEY_LINE_SPACING, positive("lineSpacing", MAX_LINE_SPACING)?.toFloat())
            .putIfNotNull(PdfContract.KEY_TITLE, string("title"))
        val fontPath = element("fontPath")?.let { optionalPath(it, "$label.fontPath") }
        FromText(Run(PdfOps.FROM_TEXT, request), fontPath).also { finish() }
    }

    /**
     * `fromHtml(htmlOrPath, output, { pageSize, margin, baseUrl, timeout, javaScript })`; `javaScript` is sent only when
     * the script gives it (absent: the plugin runs the page's JavaScript, appendix D Q61 = A).
     * zh-CN: `javaScript` 只在脚本给出时发送 (缺省时插件执行页面 JavaScript, 附录 D Q61 = A).
     */
    fun fromHtml(value: JsonElement?, label: String = "options"): Run = PdfOptions.of(value, label).run {
        val request = pageLayout(this)
            .putIfNotNull(PdfContract.KEY_BASE_URL, string("baseUrl"))
            .putIfNotNull(PdfContract.KEY_TIMEOUT, long("timeout", 1L..PdfMaxSafe.INTEGER))
            .putIfNotNull(PdfContract.KEY_JAVA_SCRIPT, bool("javaScript"))
        Run(PdfOps.FROM_HTML, request).also { finish() }
    }

    /** `encrypt(path, output, { password, userPassword, ownerPassword, permissions, keyLength })`. zh-CN: 见方法签名. */
    fun encrypt(value: JsonElement?, label: String = "options"): Run = PdfOptions.of(value, label).run {
        val request = PdfRequest()
            .putIfNotNull(PdfContract.KEY_PASSWORD, password())
            .putIfNotNull(PdfContract.KEY_USER_PASSWORD, password("userPassword"))
            .putIfNotNull(PdfContract.KEY_OWNER_PASSWORD, password("ownerPassword"))
        element("permissions")?.let { request.put(PdfContract.KEY_PERMISSIONS, permissions(it, "$label.permissions")) }
        int("keyLength", 0..Int.MAX_VALUE)?.let { keyLength ->
            if (keyLength !in PdfContract.ENCRYPTION_KEY_LENGTHS) throw invalid("'$label.keyLength' must be 128 or 256, got $keyLength")
            request.put(PdfContract.KEY_KEY_LENGTH, keyLength)
        }
        if (!request.has(PdfContract.KEY_USER_PASSWORD) && !request.has(PdfContract.KEY_OWNER_PASSWORD)) {
            throw invalid("'$label' needs userPassword or ownerPassword")
        }
        Run(PdfOps.ENCRYPT, request).also { finish() }
    }

    /** `decrypt(path, output, { password })`. zh-CN: `decrypt(path, output, { password })`. */
    fun decrypt(value: JsonElement?, label: String = "options"): Run = PdfOptions.of(value, label).run {
        Run(PdfOps.DECRYPT, PdfRequest().putIfNotNull(PdfContract.KEY_PASSWORD, password())).also { finish() }
    }

    /** `view(path, { page, password, search })`. zh-CN: `view(path, { page, password, search })`. */
    fun view(value: JsonElement?, label: String = "options"): View = PdfOptions.of(value, label).run {
        val request = PdfRequest().putIfNotNull(PdfContract.KEY_PAGE, int("page", 1..Int.MAX_VALUE))
        element("search")?.let { request.put(PdfContract.KEY_KEYWORD, keyword(it, "$label.search")) }
        View(password(), request).also { finish() }
    }

    /** `PdfViewSession.close({ finish })`. zh-CN: `PdfViewSession.close({ finish })`. */
    fun close(value: JsonElement?, label: String = "options"): Close = PdfOptions.of(value, label).run {
        Close(bool("finish") ?: false).also { finish() }
    }

    /**
     * The `permissions` of `encrypt`: an array of granted names, or an object of booleans where an unnamed permission stays
     * granted and `false` withdraws it (Q25). The answer is the granted names in contract order.
     * zh-CN: `encrypt` 的 `permissions`: 授予名称的数组, 或布尔值对象 (未列出的权限保持授予, `false` 撤销, Q25). 结果是按契约顺序的授予名称.
     */
    fun permissions(value: JsonElement, label: String): Array<String> {
        val known = PdfContract.PERMISSIONS
        return when {
            value.isJsonArray -> {
                val names = value.asJsonArray.mapIndexed { index, element -> string(element, "$label[$index]") }
                names.firstOrNull { it !in known }?.let { throw invalid("unknown permission '$it' in '$label'") }
                known.filter { it in names }.toTypedArray()
            }
            value.isJsonObject -> {
                val obj = value.asJsonObject
                obj.keySet().firstOrNull { it !in known }?.let { throw invalid("unknown option '$label.$it'") }
                known.filter { name ->
                    val flag = obj.get(name)
                    when {
                        flag == null || flag.isJsonNull -> true
                        flag.isJsonPrimitive && flag.asJsonPrimitive.isBoolean -> flag.asBoolean
                        else -> throw invalid("'$label.$name' must be a boolean, got ${brief(flag)}")
                    }
                }.toTypedArray()
            }
            else -> throw invalid("'$label' must be an object of booleans or an array of permission names, got ${brief(value)}")
        }
    }

    private fun pageLayout(options: PdfOptions): PdfRequest = options.run {
        val request = PdfRequest()
        element("pageSize")?.let { size ->
            when {
                size.isJsonPrimitive && size.asJsonPrimitive.isString -> {
                    val name = PdfContract.PAGE_SIZES.firstOrNull { it.equals(size.asString, ignoreCase = true) }
                        ?: throw invalid("'$label.pageSize' must be one of ${PdfContract.PAGE_SIZES.joinToString()} or [width, height], got ${brief(size)}")
                    request.put(PdfContract.KEY_PAGE_SIZE, name)
                }
                size.isJsonArray && size.asJsonArray.size() == 2 -> request.put(
                    PdfContract.KEY_PAGE_SIZE,
                    size.asJsonArray.mapIndexed { index, side -> number(side, "$label.pageSize[$index]", MIN_PAGE_SIDE, MAX_PAGE_SIDE).toFloat() }.toFloatArray(),
                )
                else -> throw invalid("'$label.pageSize' must be one of ${PdfContract.PAGE_SIZES.joinToString()} or [width, height], got ${brief(size)}")
            }
        }
        element("margin")?.let { margin ->
            request.put(PdfContract.KEY_MARGIN, number(margin, "$label.margin", 0.0, MAX_MARGIN).toFloat())
        }
        request
    }

    /** Reads the options object of one call and refuses the keys nobody read. zh-CN: 读取一次调用的选项对象, 拒绝无人读取的键. */
    class PdfOptions private constructor(private val obj: JsonObject?, val label: String) {

        private val read = mutableSetOf(ON_PROGRESS)

        fun element(key: String): JsonElement? {
            read += key
            return obj?.get(key)?.takeUnless { it.isJsonNull }
        }

        fun string(key: String): String? = element(key)?.let { string(it, "$label.$key") }

        fun bool(key: String): Boolean? = element(key)?.let { value ->
            if (!value.isJsonPrimitive || !value.asJsonPrimitive.isBoolean) throw invalid("'$label.$key' must be a boolean, got ${brief(value)}")
            value.asBoolean
        }

        fun int(key: String, range: IntRange): Int? = element(key)?.let { value ->
            val number = integral(value, "$label.$key", Int.MIN_VALUE.toDouble(), Int.MAX_VALUE.toDouble()).toInt()
            if (number !in range) throw invalid("'$label.$key' must be ${range.first} to ${range.last}, got $number")
            number
        }

        fun long(key: String, range: LongRange): Long? = element(key)?.let { value ->
            val number = integral(value, "$label.$key", range.first.toDouble(), range.last.toDouble()).toLong()
            number
        }

        fun positive(key: String): Double? = element(key)?.let { positiveOf(it, "$label.$key") }

        /** A number above 0 and at most [max]. zh-CN: 大于 0 且不超过 [max] 的数. */
        fun positive(key: String, max: Double): Double? = element(key)?.let { positiveOf(it, "$label.$key", max) }

        /** A finite number within [min]..[max]. zh-CN: [min]..[max] 内的有限数. */
        fun number(key: String, min: Double = -Double.MAX_VALUE, max: Double = Double.MAX_VALUE): Double? = element(key)?.let { value ->
            number(value, "$label.$key", min, max).also { if (it.isInfinite()) throw invalid("'$label.$key' must be a finite number") }
        }

        /** Whether the options object holds [key] (null and `undefined` count as absent); does not mark it read. zh-CN: 选项对象是否含 [key] (null 与 `undefined` 视为缺失); 不标记为已读. */
        fun has(key: String): Boolean = obj?.get(key)?.isJsonNull == false

        fun choice(key: String, choices: Set<String>): String? = string(key)?.also { value ->
            if (value !in choices) throw invalid("'$label.$key' must be one of ${choices.joinToString()}, got \"${value.take(40)}\"")
        }

        /** An image format; `jpg` is taken for `jpeg`. zh-CN: 图片格式; `jpg` 视为 `jpeg`. */
        fun format(key: String): String? = string(key)?.let { value ->
            val normalized = value.lowercase().let { if (it == "jpg") PdfContract.FORMAT_JPEG else it }
            if (normalized !in PdfContract.RENDER_FORMATS) throw invalid("'$label.$key' must be one of png, jpeg, webp, got \"${value.take(40)}\"")
            normalized
        }

        fun pages(key: String): String? = element(key)?.let { PdfPageRanges.of(it, "$label.$key") }

        fun password(key: String = "password"): String? = element(key)?.let { passwordOf(it, "$label.$key") }

        fun obj(key: String): JsonObject? = element(key)?.let { value ->
            if (!value.isJsonObject) throw invalid("'$label.$key' must be an object, got ${brief(value)}")
            value.asJsonObject
        }

        fun ocrMode(key: String): PdfOcrMode = element(key)?.let { value ->
            when {
                value.isJsonPrimitive && value.asJsonPrimitive.isBoolean -> if (value.asBoolean) PdfOcrMode.MISSING else PdfOcrMode.OFF
                value.isJsonPrimitive && value.asJsonPrimitive.isString && value.asString == "always" -> PdfOcrMode.ALWAYS
                else -> throw invalid("'$label.$key' must be true, false or 'always', got ${brief(value)}")
            }
        } ?: PdfOcrMode.OFF

        fun namePattern(key: String): String? = string(key)?.also { pattern ->
            if (pattern.isBlank() || NAME_PATTERN_FORBIDDEN.containsMatchIn(pattern)) {
                throw invalid("'$label.$key' must be a file name without path separators, got \"${pattern.take(40)}\"")
            }
        }

        /** Refuses every key nobody read. zh-CN: 拒绝无人读取的键. */
        fun finish() {
            obj?.keySet()?.firstOrNull { it !in read }?.let { key -> throw invalid("unknown option '$label.$key'") }
        }

        companion object {
            /** The options object at [value]; absent, null and `undefined` read as no options. zh-CN: [value] 处的选项对象; 缺失, null 与 `undefined` 视为无选项. */
            fun of(value: JsonElement?, label: String): PdfOptions {
                if (value == null || value.isJsonNull) return PdfOptions(null, label)
                if (!value.isJsonObject) throw invalid("'$label' must be an object, got ${brief(value)}")
                return PdfOptions(value.asJsonObject, label)
            }
        }
    }

    // Helpers.

    internal fun invalid(message: String): PdfPluginException = PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, message)

    internal fun brief(value: JsonElement?): String = when {
        value == null || value.isJsonNull -> "null"
        value.isJsonArray -> "an array"
        value.isJsonObject -> "an object"
        value.asJsonPrimitive.isString -> "\"${value.asString.take(40)}\""
        else -> value.asJsonPrimitive.asString
    }

    internal fun integral(value: JsonElement, label: String, min: Double, max: Double): Double {
        val number = value.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.takeIf { it.isNumber }?.asDouble
            ?: throw invalid("'$label' must be an integer, got ${brief(value)}")
        if (number.isNaN() || number.isInfinite() || number != floor(number)) throw invalid("'$label' must be an integer, got ${value.asJsonPrimitive.asString}")
        if (number < min || number > max) throw invalid("'$label' must be ${min.toLong()} to ${max.toLong()}, got ${value.asJsonPrimitive.asString}")
        return number
    }

    internal fun number(value: JsonElement, label: String, min: Double, max: Double): Double {
        val number = value.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.takeIf { it.isNumber }?.asDouble
            ?: throw invalid("'$label' must be a number, got ${brief(value)}")
        if (number.isNaN() || number < min || number > max) throw invalid("'$label' must be $min to $max, got ${value.asJsonPrimitive.asString}")
        return number
    }

    internal fun positiveOf(value: JsonElement, label: String): Double {
        val number = value.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.takeIf { it.isNumber }?.asDouble
            ?: throw invalid("'$label' must be a number, got ${brief(value)}")
        if (number.isNaN() || number.isInfinite() || number <= 0.0) throw invalid("'$label' must be a positive number, got ${value.asJsonPrimitive.asString}")
        return number
    }

    /** [positiveOf] with an upper bound: above [max] is `INVALID_ARGUMENT` too. zh-CN: 带上限的 [positiveOf]: 超过 [max] 同样为 `INVALID_ARGUMENT`. */
    internal fun positiveOf(value: JsonElement, label: String, max: Double): Double {
        val number = positiveOf(value, label)
        if (number > max) throw invalid("'$label' must be greater than 0 and at most ${plain(max)}, got ${value.asJsonPrimitive.asString}")
        return number
    }

    /** [number] without a trailing `.0` when it is whole. zh-CN: 整数值的 [number] 不带末尾的 `.0`. */
    internal fun plain(number: Double): String = if (number % 1.0 == 0.0 && number in -1e15..1e15) number.toLong().toString() else number.toString()

    internal fun string(value: JsonElement?, label: String): String {
        if (value == null || value.isJsonNull) throw invalid("'$label' is required")
        if (!value.isJsonPrimitive || !value.asJsonPrimitive.isString) throw invalid("'$label' must be a string, got ${brief(value)}")
        return value.asString
    }

    internal fun passwordOf(value: JsonElement, label: String): String {
        val password = string(value, label)
        if (password.length > PdfContract.MAX_PASSWORD_LENGTH) throw invalid("'$label' must have at most ${PdfContract.MAX_PASSWORD_LENGTH} characters")
        return password
    }

    private fun required(value: JsonElement?, label: String): JsonElement =
        value?.takeUnless { it.isJsonNull } ?: throw invalid("'$label' is required")

    /** `C:\x` passes as a path on a desktop JVM; Android paths never look like this. zh-CN: 桌面 JVM 上 `C:\x` 视为路径; Android 路径不会是这种形态. */
    private fun isWindowsDrive(text: String) = text.length >= 3 && text[1] == ':' && text[0].isLetter() && (text[2] == '\\' || text[2] == '/')

    private const val MAX_MARGIN = 10_000.0

    // Ceilings of the plugin engine that the host checks first, so a script sees the option path in the error (plugin
    // roadmap Q310 (a); the engine keeps its own checks). zh-CN: 宿主先行检查的插件引擎上限, 让脚本在错误中看到选项路径
    // (插件路线图 Q310 (a); 引擎仍保留自己的检查).

    /** Largest `fromText` font size in points (plugin `TextToPdf.MAX_FONT_SIZE`). zh-CN: `fromText` 的最大字号 (磅, 插件 `TextToPdf.MAX_FONT_SIZE`). */
    const val MAX_TEXT_FONT_SIZE = 1000.0

    /** Largest `fromText` line spacing, a multiple of the font size (plugin `TextToPdf.MAX_LINE_SPACING`). zh-CN: `fromText` 的最大行距 (字号的倍数, 插件 `TextToPdf.MAX_LINE_SPACING`). */
    const val MAX_LINE_SPACING = 10.0

    /** Smallest side of a `[width, height]` page size in points (plugin `PageLayout`). zh-CN: `[width, height]` 页面尺寸的最小边长 (磅, 插件 `PageLayout`). */
    const val MIN_PAGE_SIDE = 1.0

    /** Largest side of a `[width, height]` page size in points (plugin `PageLayout.MAX_PAGE_SIDE`). zh-CN: `[width, height]` 页面尺寸的最大边长 (磅, 插件 `PageLayout.MAX_PAGE_SIDE`). */
    const val MAX_PAGE_SIDE = 14_400.0

    /** Pixels of a `render` scale of 1 per inch: one pixel a point. zh-CN: `render` 倍数为 1 时每英寸的像素数: 一磅一像素. */
    private const val POINTS_PER_INCH = 72.0

    /** Builds a JSON array of numbers (tests and callers that compose arguments). zh-CN: 构造数字 JSON 数组 (测试与组合参数的调用方). */
    fun jsonInts(vararg values: Int): JsonArray = JsonArray().apply { values.forEach { add(JsonPrimitive(it)) } }
}

/** The OCR modes of `text` (D19). zh-CN: `text` 的 OCR 模式 (D19). */
enum class PdfOcrMode {
    /** No OCR. zh-CN: 不识别. */
    OFF,

    /** Only pages without a text layer (`ocr: true`). zh-CN: 只识别无文本层的页 (`ocr: true`). */
    MISSING,

    /** Every page (`ocr: 'always'`). zh-CN: 识别每一页 (`ocr: 'always'`). */
    ALWAYS,
}

/** The largest integer a script number keeps exactly. zh-CN: 脚本数字能精确保存的最大整数. */
internal object PdfMaxSafe {
    const val INTEGER = 9_007_199_254_740_991L
}
