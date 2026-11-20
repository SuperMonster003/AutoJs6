package org.autojs.autojs.runtime.api.xlsx

import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxNeeds
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxOps
import java.io.File
import java.util.Locale

/**
 * Script options of the contract version 2 methods (3-Tally Sheet roadmap P11.1, appendix B.9 / B.10) to contract
 * requests (docs/dev/plugin-xlsx-contract.md "Contract Version 2"): `xlsx.fill`, the renders of `xlsx.renderImage` /
 * `Sheet.renderImage` and the chart specs. Script names differ from the contract keys only as the protocol document's
 * "Script Options And Contract Keys" lists (D258); everything here is plain values, testable on the JVM.
 * zh-CN: 契约版本 2 方法的脚本选项 (3-Tally Sheet 路线图 P11.1, 附录 B.9 / B.10) 到契约请求的转换 (docs/dev/plugin-xlsx-contract.md "Contract
 * Version 2"): `xlsx.fill`, `xlsx.renderImage` / `Sheet.renderImage` 的渲染与图表规格. 脚本名与契约键只在协议文档 "Script Options And Contract
 * Keys" 所列之处不同 (D258); 这里全是普通值, 可在 JVM 上测试.
 */
internal object XlsxV2Requests {

    /** Options of `xlsx.fill` (`format` since Q224 (b)). zh-CN: `xlsx.fill` 的选项 (`format` 自 Q224 (b) 起). */
    val FILL_KEYS = setOf("password", "outputPassword", "missing", "evaluate", "dateFormat", "format")

    /** Options of `Sheet.renderImage`. zh-CN: `Sheet.renderImage` 的选项. */
    val SHEET_RENDER_KEYS = setOf("range", "scale", "headers", "gridLines", "background", "format", "quality", "pages")

    /** Options of `xlsx.renderImage`: a file source adds `sheet` and `password`, rows add `title`, `columns` and `header`. zh-CN: `xlsx.renderImage` 的选项. */
    val RENDER_KEYS = SHEET_RENDER_KEYS + setOf("sheet", "password", "title", "columns", "header")

    private val FILE_ONLY_KEYS = listOf("sheet", "password")
    private val ROWS_ONLY_KEYS = listOf("title", "columns", "header")
    private val PAGES_KEYS = setOf("maxRows", "maxHeight", "repeatRows")

    /** File name extensions of a template image reference (D260). zh-CN: 模板图片引用的文件扩展名 (D260). */
    val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp", "heic", "heif")

    private val COLOR = Regex("^#[0-9a-fA-F]{6}$")
    private val BACKGROUND = Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

    // ------------------------------------------------------------------ fill

    /**
     * The target format of a fill into [output]: a workbook format by its extension; csv, tsv and unknown extensions fail
     * with `UNSUPPORTED_FORMAT` (D260).
     * zh-CN: 填充到 [output] 的目标格式: 按扩展名取工作簿格式; csv, tsv 与未知扩展名以 `UNSUPPORTED_FORMAT` 失败 (D260).
     */
    fun fillFormat(path: String, label: String): String {
        val format = XlsxOutputPaths.formatOf(path)
        if (format == null || XlsxRequests.isText(format)) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "'$label' must be an xlsx, xlsm, xls or ods file, got '${File(path).name}'")
        }
        return format
    }

    /**
     * The target format of a fill (3-Tally Sheet roadmap Q224 (b), the order of `convert` and `merge`): the `format` option,
     * else the extension of [output] ([fillFormat]), else [templateFormat] (the default output). `format` must be a
     * workbook format (csv and tsv fail with `UNSUPPORTED_FORMAT`, D260) and wins over the extension, so an output with
     * another or no extension is written in that format.
     * zh-CN: 填充的目标格式 (3-Tally Sheet 路线图 Q224 (b), 与 `convert` 和 `merge` 同序): 取 `format` 选项, 其次取 [output] 的扩展名 ([fillFormat]),
     * 再次取 [templateFormat] (默认输出). `format` 必须是工作簿格式 (csv 与 tsv 以 `UNSUPPORTED_FORMAT` 失败, D260), 且优先于扩展名, 因此扩展名不同或没有扩展名的
     * 输出按该格式写出.
     */
    fun fillTarget(options: XlsxOptions, output: String?, templateFormat: String): String {
        options["format"]?.let { value ->
            val label = options.label("format")
            val format = XlsxOutputPaths.format(value, label)
            if (XlsxRequests.isText(format)) {
                throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "'$label' of a fill must be xlsx, xlsm, xls or ods, got '$format'")
            }
            return format
        }
        return output?.let { fillFormat(it, "fill output") } ?: templateFormat
    }

    /**
     * The image references of fill [data] (D260): every string, a plain value or the `path` of an image object, that ends
     * with an image extension and for which [exists] (the path resolved against the script directory is a regular file)
     * holds; distinct, in first-seen order, exactly as written. More than `MAX_FILL_IMAGES` fails with `LIMIT_EXCEEDED`.
     * zh-CN: 填充数据 [data] 中的图片引用 (D260): 以图片扩展名结尾, 且 [exists] 成立 (按脚本目录解析后是普通文件) 的每个字符串 (普通值或图片对象的
     * `path`); 去重, 按首次出现的顺序, 保持原文. 超过 `MAX_FILL_IMAGES` 个以 `LIMIT_EXCEEDED` 失败.
     */
    fun imageReferences(data: Any?, exists: (String) -> Boolean): List<String> {
        val found = LinkedHashSet<String>()
        val checked = HashSet<String>()
        fun visit(value: Any?, depth: Int) {
            if (depth > 64) return
            when (value) {
                is CharSequence -> {
                    val text = value.toString()
                    if (text in checked) return
                    checked += text
                    if (isImageReference(text) && exists(text)) found += text
                }
                is Map<*, *> -> value.values.forEach { visit(it, depth + 1) }
                is List<*> -> value.forEach { visit(it, depth + 1) }
            }
        }
        visit(data, 0)
        if (found.size > XlsxContract.MAX_FILL_IMAGES) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "the fill data names ${found.size} images, above ${XlsxContract.MAX_FILL_IMAGES}")
        }
        return found.toList()
    }

    /** Whether [text] may name a template image: an image extension, no uri scheme. zh-CN: [text] 能否指向模板图片: 图片扩展名, 且不是 uri. */
    fun isImageReference(text: String): Boolean {
        if (text.isBlank() || "://" in text || text.length > 4096) return false
        val extension = text.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return extension in IMAGE_EXTENSIONS && text.length > extension.length + 1
    }

    /**
     * The `fill` run request: [displayNames] are the template, the data document (when [data] is null) and the images,
     * [format] the target format, [data] the inline JSON (at most `MAX_DOCUMENT_BYTES`) or null when it travels as an input.
     * zh-CN: `fill` 的 run 请求: [displayNames] 依次为模板, 数据文档 ([data] 为 null 时) 与图片, [format] 为目标格式, [data] 为随请求发送的 JSON
     * (不超过 `MAX_DOCUMENT_BYTES`), 作为输入发送时为 null.
     */
    fun fill(options: XlsxOptions, displayNames: List<String>, format: String, data: String?, images: List<String>): XlsxRequest =
        XlsxRequests.run(XlsxOps.FILL, displayNames).also { request ->
            request.put(XlsxContract.KEY_FORMAT, format)
            request.put(XlsxContract.KEY_DATA, data)
            if (images.isNotEmpty()) request.put(XlsxContract.KEY_IMAGES, images.toTypedArray())
            options["missing"]?.let { missing ->
                val text = XlsxValues.string(missing, options.label("missing"))
                if (text !in XlsxContract.MISSINGS) throw XlsxValues.invalid("'${options.label("missing")}' must be one of ${XlsxContract.MISSINGS.joinToString()}, got '$text'")
                request.put(XlsxContract.KEY_MISSING, text)
            }
            request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
            XlsxRequests.putOutputPassword(request, options, format)
            request.put(XlsxContract.KEY_EVALUATE, options.boolean("evaluate"))
            request.put(XlsxContract.KEY_DATE_FORMAT, options.string("dateFormat"))
        }

    /**
     * What a fill of a [template]-format template into a [target]-format output needs from the plugin (D243): the `fill`
     * operation, both formats, and ods encryption when an ods side carries a password (the output keeps the template's
     * password while `outputPassword` is absent).
     * zh-CN: 把 [template] 格式的模板填充为 [target] 格式的输出对插件的要求 (D243): `fill` 操作, 两种格式, 以及 ods 一侧带密码时的 ods 加密 (未给
     * `outputPassword` 时输出沿用模板密码).
     */
    fun fillNeeds(options: XlsxOptions, template: String, target: String): XlsxNeeds {
        val password = options["password"]?.let { it is CharSequence && it.isNotEmpty() } == true
        val outputPassword = if ("outputPassword" in options.keys) options["outputPassword"].let { it is CharSequence && it.isNotEmpty() } else password
        val ods = XlsxContract.FORMAT_ODS
        val encrypted = (template == ods && password) || (target == ods && outputPassword)
        return XlsxNeeds.forMethod("xlsx.fill") + XlsxNeeds.formats("xlsx.fill", listOf(template), listOf(target), encrypted)
    }

    // ------------------------------------------------------------------ render

    /** Where a render reads from. zh-CN: 渲染的来源. */
    enum class RenderSource { FILE, ROWS, WORKBOOK }

    /**
     * One render request without `op` and `displayNames`: [imageFormat] of the output, [paged] when the script asked for
     * pages (only with an output, D252).
     * zh-CN: 不含 `op` 与 `displayNames` 的一次渲染请求: [imageFormat] 为输出图片格式, 脚本要求分页时 [paged] 为 true (只在给出输出时, D252).
     */
    class Render(val request: XlsxRequest, val imageFormat: String, val paged: Boolean)

    /**
     * The render request of [options] from [source] into [output] (null: the `Image` channel, png only and never paged).
     * The image format is `format`, else the extension of [output] (`.png`, `.jpg` / `.jpeg`, `.webp`; png without one).
     * zh-CN: 从 [source] 渲染到 [output] 的请求 ([output] 为 null 时走 `Image` 通道, 只能是 png 且不分页). 图片格式取 `format`, 否则取 [output] 的扩展名
     * (`.png`, `.jpg` / `.jpeg`, `.webp`; 没有扩展名时为 png).
     */
    fun render(options: XlsxOptions, source: RenderSource, output: String?): Render {
        val request = XlsxRequest()
        when (source) {
            RenderSource.ROWS -> {
                FILE_ONLY_KEYS.firstOrNull { options.has(it) }?.let { throw XlsxValues.invalid("'${options.label(it)}' is not available when rendering rows") }
                request.put(XlsxContract.KEY_SOURCE_KIND, XlsxContract.SOURCE_ROWS)
                request.put(XlsxContract.KEY_TITLE, options.string("title"))
                request.put(XlsxContract.KEY_HEADER, options.boolean("header"))
                options["columns"]?.let { columns ->
                    val list = XlsxValues.list(columns, options.label("columns"))
                    if (list.isNotEmpty() && list.all { it is Map<*, *> }) {
                        request.put(XlsxContract.KEY_COLUMN_SPECS, XlsxRequests.columnSpecs(list, options.label("columns")))
                    } else {
                        request.put(XlsxContract.KEY_COLUMNS, list.mapIndexed { index, column -> XlsxRanges.columnIndex(column, "${options.label("columns")}[$index]") }.toIntArray())
                    }
                }
            }
            RenderSource.FILE -> {
                ROWS_ONLY_KEYS.firstOrNull { options.has(it) }?.let { throw XlsxValues.invalid("'${options.label(it)}' is only available when rendering rows") }
                XlsxRequests.putSheet(request, options["sheet"], options.label("sheet"))
                request.put(XlsxContract.KEY_PASSWORD, options.string("password"))
            }
            RenderSource.WORKBOOK -> Unit
        }
        options["range"]?.let { request.put(XlsxContract.KEY_RANGE, XlsxRanges.range(it, options.label("range"))) }
        options["scale"]?.let { scale ->
            val value = XlsxValues.number(scale, options.label("scale"))
            if (value < XlsxContract.MIN_RENDER_SCALE || value > XlsxContract.MAX_RENDER_SCALE) {
                throw XlsxValues.invalid("'${options.label("scale")}' must be in ${XlsxContract.MIN_RENDER_SCALE}..${XlsxContract.MAX_RENDER_SCALE}, got $value")
            }
            request.put(XlsxContract.KEY_SCALE, value)
        }
        request.put(XlsxContract.KEY_HEADINGS, options.boolean("headers"))
        request.put(XlsxContract.KEY_GRID_LINES, options.boolean("gridLines"))
        options["background"]?.let { background ->
            val text = XlsxValues.string(background, options.label("background"))
            if (!BACKGROUND.matches(text)) throw XlsxValues.invalid("'${options.label("background")}' must be '#RRGGBB' or '#AARRGGBB', got '$text'")
            request.put(XlsxContract.KEY_BACKGROUND, text)
        }
        request.put(XlsxContract.KEY_QUALITY, options.integer("quality", 0, 100))
        val imageFormat = imageFormat(options, output)
        request.put(XlsxContract.KEY_IMAGE_FORMAT, imageFormat)
        val paged = putPages(request, options, output != null)
        output?.let { request.put(XlsxContract.KEY_OUTPUT_NAME, File(it).name) }
        return Render(request, imageFormat, paged)
    }

    /**
     * The image format of a render into [output]: `format`, else by extension; the `Image` channel ([output] null) is png.
     * zh-CN: 渲染到 [output] 的图片格式: 取 `format`, 否则按扩展名; `Image` 通道 ([output] 为 null) 为 png.
     */
    fun imageFormat(options: XlsxOptions, output: String?): String {
        val label = options.label("format")
        val requested = options["format"]?.let { value ->
            val text = XlsxValues.string(value, label).lowercase(Locale.ROOT).let { if (it == "jpeg") XlsxContract.IMAGE_FORMAT_JPG else it }
            if (text !in XlsxContract.IMAGE_FORMATS) throw XlsxValues.invalid("'$label' must be one of ${XlsxContract.IMAGE_FORMATS.joinToString()}, got '$text'")
            text
        }
        if (output == null) {
            if (requested != null && requested != XlsxContract.IMAGE_FORMAT_PNG) {
                throw XlsxValues.invalid("'$label' must be png when rendering to an Image (no output path), got '$requested'")
            }
            return XlsxContract.IMAGE_FORMAT_PNG
        }
        if (requested != null) return requested
        return when (val extension = File(output).extension.lowercase(Locale.ROOT)) {
            "", "png" -> XlsxContract.IMAGE_FORMAT_PNG
            "jpg", "jpeg" -> XlsxContract.IMAGE_FORMAT_JPG
            "webp" -> XlsxContract.IMAGE_FORMAT_WEBP
            else -> throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED_FORMAT, "cannot tell the image format of '.$extension'; name a .png, .jpg or .webp file or set '$label'")
        }
    }

    private fun putPages(request: XlsxRequest, options: XlsxOptions, hasOutput: Boolean): Boolean {
        val label = options.label("pages")
        val pages = options["pages"] ?: return false
        val paged = when (pages) {
            is Boolean -> pages
            is Map<*, *> -> {
                val map = XlsxValues.map(pages, label)
                val unknown = map.keys - PAGES_KEYS
                if (unknown.isNotEmpty()) throw XlsxValues.invalid("'$label' does not know ${unknown.joinToString { "'$it'" }}; known: ${PAGES_KEYS.joinToString()}")
                map["maxRows"]?.let { request.put(XlsxContract.KEY_MAX_ROWS, XlsxValues.integer(it, "$label.maxRows", 1)) }
                map["maxHeight"]?.let { request.put(XlsxContract.KEY_MAX_HEIGHT, XlsxValues.integer(it, "$label.maxHeight", 1, XlsxContract.MAX_RENDER_SIDE)) }
                map["repeatRows"]?.let { request.put(XlsxContract.KEY_REPEAT_ROWS, XlsxValues.integer(it, "$label.repeatRows", 0)) }
                true
            }
            else -> throw XlsxValues.invalid("'$label' must be a boolean or an object { maxRows, maxHeight, repeatRows }, got ${XlsxValues.describe(pages)}")
        }
        if (paged && !hasOutput) throw XlsxValues.invalid("'$label' needs an output path; an Image holds one page")
        if (paged) request.put(XlsxContract.KEY_PAGES, true)
        return paged
    }

    /**
     * The script result of a render (D261 answers `{format, pages: [{index, range, width, height, sizeBytes}], warnings}`):
     * one image gives `{path, format, range, width, height, sizeBytes, warnings}`, a paged render (the script gave `pages`)
     * gives `{paths, format, pages: [{index, path, range, width, height, sizeBytes}], warnings}` with [paths] in plan order.
     * zh-CN: 渲染的脚本结果 (D261 的应答为 `{format, pages: [...], warnings}`): 单张图片为 `{path, format, range, width, height, sizeBytes, warnings}`,
     * 分页渲染 (脚本给出了 `pages`) 为 `{paths, format, pages: [{index, path, range, width, height, sizeBytes}], warnings}`, [paths] 按清单顺序.
     */
    fun renderResult(document: Any?, paths: List<String>, paged: Boolean): Map<String, Any?> {
        val map = document as? Map<*, *> ?: emptyMap<String, Any?>()
        val pages = (map["pages"] as? List<*>).orEmpty().map { it as? Map<*, *> ?: emptyMap<String, Any?>() }
        val warnings = map["warnings"] ?: emptyList<Any?>()
        val format = map["format"]
        if (!paged) {
            val page = pages.firstOrNull() ?: emptyMap<String, Any?>()
            return linkedMapOf(
                "path" to paths.firstOrNull(), "format" to format, "range" to page["range"], "width" to page["width"], "height" to page["height"],
                "sizeBytes" to page["sizeBytes"], "warnings" to warnings,
            )
        }
        val described = pages.mapIndexed { index, page ->
            linkedMapOf(
                "index" to (page["index"] ?: index + 1), "path" to paths.getOrNull(index), "range" to page["range"], "width" to page["width"],
                "height" to page["height"], "sizeBytes" to page["sizeBytes"],
            )
        }
        return linkedMapOf("paths" to paths, "format" to format, "pages" to described, "warnings" to warnings)
    }

    /** The page file names of a render plan (`renderPlan`). zh-CN: 渲染清单 (`renderPlan`) 中各页的文件名. */
    fun planNames(plan: Any?): List<String> = (plan as? List<*>).orEmpty().mapIndexed { index, entry ->
        ((entry as? Map<*, *>)?.get("name") as? String)?.takeIf { it.isNotBlank() }
            ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the render plan has no name for page ${index + 1}")
    }

    // ------------------------------------------------------------------ charts

    private val CHART_KEYS = setOf("type", "title", "categories", "series", "anchor", "stacked", "legend", "dataLabels", "axes", "smooth", "holeSize", "varyColors")
    private val SERIES_KEYS = setOf("name", "values", "x", "size", "color")
    private val ANCHOR_KEYS = setOf("from", "width", "height")
    private val AXES_KEYS = setOf("x", "y")
    private val AXIS_KEYS = setOf("title", "min", "max")

    /**
     * The JSON of a chart spec (appendix B.9, D258), checked for its shape: known keys, `type` from `CHART_TYPES` (required
     * unless [partial], the keys of `updateChart`), 1 to `MAX_CHART_SERIES` series, colors `#RRGGBB`. References stay text;
     * the plugin checks them and fails with `INVALID_ARGUMENT` naming the field.
     * zh-CN: 图表规格的 JSON (附录 B.9, D258), 检查其结构: 已知键, `type` 取自 `CHART_TYPES` (除 [partial] 即 `updateChart` 的键外必填), 1 到
     * `MAX_CHART_SERIES` 个系列, 颜色 `#RRGGBB`. 引用保持为文本, 由插件检查, 不合法时以 `INVALID_ARGUMENT` 指出字段.
     */
    fun chart(value: Any?, label: String, partial: Boolean = false): String {
        val spec = XlsxValues.map(value, label)
        unknown(spec, CHART_KEYS, label)
        val out = LinkedHashMap<String, Any?>()
        val type = spec["type"]
        if (type == null) {
            if (!partial) throw XlsxValues.invalid("'$label.type' is required, one of ${XlsxContract.CHART_TYPES.joinToString()}")
        } else {
            val text = XlsxValues.string(type, "$label.type")
            if (text !in XlsxContract.CHART_TYPES) throw XlsxValues.invalid("'$label.type' must be one of ${XlsxContract.CHART_TYPES.joinToString()}, got '$text'")
            out["type"] = text
        }
        spec["title"]?.let { out["title"] = XlsxValues.string(it, "$label.title", allowBlank = true) }
        spec["categories"]?.let { out["categories"] = XlsxValues.string(it, "$label.categories") }
        if ("series" in spec) {
            val series = XlsxValues.list(spec["series"], "$label.series")
            if (series.isEmpty() || series.size > XlsxContract.MAX_CHART_SERIES) {
                throw XlsxValues.invalid("'$label.series' must hold 1 to ${XlsxContract.MAX_CHART_SERIES} series, got ${series.size}")
            }
            out["series"] = series.mapIndexed { index, item -> series(item, "$label.series[$index]") }
        } else if (!partial) {
            throw XlsxValues.invalid("'$label.series' is required")
        }
        spec["anchor"]?.let { out["anchor"] = anchor(it, "$label.anchor") }
        if ("stacked" in spec) {
            out["stacked"] = when (val stacked = spec["stacked"]) {
                is Boolean -> stacked
                XlsxContract.CHART_STACKED_PERCENT -> stacked
                is CharSequence -> if (stacked.toString() == XlsxContract.CHART_STACKED_PERCENT) XlsxContract.CHART_STACKED_PERCENT else throw XlsxValues.invalid("'$label.stacked' must be a boolean or '${XlsxContract.CHART_STACKED_PERCENT}', got '$stacked'")
                else -> throw XlsxValues.invalid("'$label.stacked' must be a boolean or '${XlsxContract.CHART_STACKED_PERCENT}', got ${XlsxValues.describe(stacked)}")
            }
        }
        if ("legend" in spec) {
            out["legend"] = when (val legend = spec["legend"]) {
                false -> false
                is CharSequence -> legend.toString().also { if (it !in XlsxContract.CHART_LEGENDS) throw XlsxValues.invalid("'$label.legend' must be one of ${XlsxContract.CHART_LEGENDS.joinToString()} or false, got '$it'") }
                else -> throw XlsxValues.invalid("'$label.legend' must be one of ${XlsxContract.CHART_LEGENDS.joinToString()} or false, got ${XlsxValues.describe(legend)}")
            }
        }
        for (flag in listOf("dataLabels", "smooth", "varyColors")) spec[flag]?.let { out[flag] = XlsxValues.boolean(it, "$label.$flag") }
        spec["holeSize"]?.let { out["holeSize"] = XlsxValues.integer(it, "$label.holeSize", 0, 100) }
        spec["axes"]?.let { axes ->
            val map = XlsxValues.map(axes, "$label.axes")
            unknown(map, AXES_KEYS, "$label.axes")
            out["axes"] = LinkedHashMap<String, Any?>().also { result ->
                map.forEach { (name, axis) -> if (axis != null) result[name] = axis(axis, "$label.axes.$name") }
            }
        }
        return XlsxValues.json(out, label)
    }

    private fun series(value: Any?, label: String): Map<String, Any?> {
        val map = XlsxValues.map(value, label)
        unknown(map, SERIES_KEYS, label)
        return LinkedHashMap<String, Any?>().also { out ->
            map["name"]?.let { out["name"] = XlsxValues.string(it, "$label.name", allowBlank = true) }
            for (key in listOf("values", "x", "size")) map[key]?.let { out[key] = XlsxValues.string(it, "$label.$key") }
            map["color"]?.let { color ->
                val text = XlsxValues.string(color, "$label.color")
                if (!COLOR.matches(text)) throw XlsxValues.invalid("'$label.color' must be '#RRGGBB', got '$text'")
                out["color"] = text
            }
        }
    }

    private fun anchor(value: Any, label: String): Any = when (value) {
        is CharSequence -> XlsxValues.string(value, label)
        is Map<*, *> -> {
            val map = XlsxValues.map(value, label)
            unknown(map, ANCHOR_KEYS, label)
            LinkedHashMap<String, Any?>().also { out ->
                out["from"] = XlsxValues.string(map["from"], "$label.from")
                map["width"]?.let { out["width"] = XlsxValues.integer(it, "$label.width", 1) }
                map["height"]?.let { out["height"] = XlsxValues.integer(it, "$label.height", 1) }
            }
        }
        else -> throw XlsxValues.invalid("'$label' must be an A1 range or { from, width, height }, got ${XlsxValues.describe(value)}")
    }

    private fun axis(value: Any, label: String): Map<String, Any?> {
        val map = XlsxValues.map(value, label)
        unknown(map, AXIS_KEYS, label)
        return LinkedHashMap<String, Any?>().also { out ->
            map["title"]?.let { out["title"] = XlsxValues.string(it, "$label.title", allowBlank = true) }
            for (key in listOf("min", "max")) map[key]?.let { bound ->
                val number = (bound as? Number)?.toDouble() ?: throw XlsxValues.invalid("'$label.$key' must be a number, got ${XlsxValues.describe(bound)}")
                if (number.isNaN() || number.isInfinite()) throw XlsxValues.invalid("'$label.$key' must be finite, got $number")
                out[key] = bound
            }
        }
    }

    private fun unknown(map: Map<String, Any?>, known: Set<String>, label: String) {
        val unknown = map.keys - known
        if (unknown.isNotEmpty()) throw XlsxValues.invalid("'$label' does not know ${unknown.joinToString { "'$it'" }}; known: ${known.sorted().joinToString()}")
    }

    /** The answer `{index, name}` of `addChart` / `updateChart`. zh-CN: `addChart` / `updateChart` 的应答 `{index, name}`. */
    fun chartAnswer(index: Int, name: String?): Map<String, Any?> = linkedMapOf("index" to index, "name" to name)
}
