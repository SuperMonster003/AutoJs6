package org.autojs.autojs.runtime.api.pdf

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfOcrPage
import org.autojs.autojs.core.plugin.pdf.PdfOcrSelection
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments.PdfOptions
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments.brief
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments.integral
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments.invalid
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import kotlin.math.abs

/**
 * One parsed call of a write method of contract version 2 (3-Paper PDF roadmap P6.9, D59, appendix B.6): the run
 * operation, its scalar request keys, the UTF-8 JSON payload (the second input, null for `compress`) and, for `stamp`,
 * the script paths of the image and font inputs. The source and its password come from the caller (the convenience layer
 * reads the `password` option, `PdfDocument` uses the password it was opened with, D70).
 * zh-CN: 契约版本 2 写出方法的一次已解析调用 (3-Paper PDF 路线图 P6.9, D59, 附录 B.6): run 操作, 标量请求键, UTF-8 JSON payload (第 2 个输入, `compress`
 * 为 null), 以及 `stamp` 的图片与字体输入的脚本路径. 源文件与密码由调用方给出 (便捷层读 `password` 选项, `PdfDocument` 用打开时的密码, D70).
 */
class PdfEdit internal constructor(
    /** The run operation (one of `PdfOps.RUN_OPS_V2`). zh-CN: run 操作 (`PdfOps.RUN_OPS_V2` 之一). */
    val op: String,
    /** The script method, also the operation part of default output names. zh-CN: 脚本方法名, 也是默认输出名中的操作部分. */
    val method: String,
    /** The `password` option (always null on `PdfDocument`). zh-CN: `password` 选项 (`PdfDocument` 上始终为 null). */
    val password: String?,
    /** Scalar request keys; the service adds `password` and, for `stamp`, `displayName`. zh-CN: 标量请求键; 服务另加 `password`, `stamp` 另加 `displayName`. */
    val request: PdfRequest,
    /** The payload as UTF-8 JSON without a byte order mark. zh-CN: UTF-8 JSON 形式的 payload, 不带 BOM. */
    val payload: ByteArray?,
    /** Script paths of the image inputs of `stamp`, in index order. zh-CN: `stamp` 图片输入的脚本路径, 按序号排列. */
    val images: List<String> = emptyList(),
    /** Script path of the font input of `stamp`. zh-CN: `stamp` 字体输入的脚本路径. */
    val fontPath: String? = null,
) {
    /** The payload as text (tests and diagnostics). zh-CN: payload 的文本形式 (测试与诊断). */
    val payloadText: String? get() = payload?.toString(Charsets.UTF_8)
}

/**
 * Argument normalization of the write methods of contract version 2 (3-Paper PDF roadmap P6.9, D54 - D66, appendix B.6):
 * `fillForm`, `watermark`, `stamp`, `addTextLayer`, `compress`, `setInfo` and `setOutline`. As in [PdfScriptArguments],
 * unknown option keys are refused by name (stamp items included, they are option sets), every refusal is an
 * `INVALID_ARGUMENT` and the checks run when the call is made, before any work; data entries (form values, text layer
 * lines, outline entries) ignore keys they do not know, as the payload readers of the plugin do, so a script may pass
 * back what `pdf.outline` or an OCR engine answered. Counts above the contract's ceilings (stamp items and images, text
 * layer lines, outline entries and depth, payload bytes) are `LIMIT_EXCEEDED` (appendix D Q185). The payload is built
 * here as the contract's JSON (D59). Nothing here touches Rhino or Android, so the JVM tests cover it.
 * zh-CN: 契约版本 2 写出方法的参数规整 (3-Paper PDF 路线图 P6.9, D54 - D66, 附录 B.6): `fillForm`, `watermark`, `stamp`, `addTextLayer`, `compress`,
 * `setInfo` 与 `setOutline`. 同 [PdfScriptArguments]: 未知选项键按名拒绝 (印章条目也是选项集, 同样拒绝), 每个拒绝都是 `INVALID_ARGUMENT`, 检查在调用时即进行,
 * 先于任何工作; 数据条目 (表单值, 文本层的行, 大纲条目) 忽略不认识的键, 与插件读取 payload 时一致, 因此脚本可以把 `pdf.outline` 或 OCR 引擎的结果直接传回.
 * 超过契约上限的数量 (印章条目与图片, 文本层行数, 大纲条目数与深度, payload 字节数) 为 `LIMIT_EXCEEDED` (附录 D Q185). payload 在这里按契约的 JSON 构造 (D59).
 * 这里不触碰 Rhino 与 Android, 因此由 JVM 测试覆盖.
 */
object PdfEditArguments {

    /** Defaults of `pdf.watermark` (D61): counterclockwise 45 degrees (text), opacity 0.3, grey. zh-CN: `pdf.watermark` 的缺省值 (D61). */
    const val WATERMARK_TEXT_ROTATION = 45.0
    const val WATERMARK_IMAGE_ROTATION = 0.0
    const val WATERMARK_OPACITY = 0.3
    const val WATERMARK_COLOR = "#808080"

    /** Defaults of the page numbers, header and footer of `pdf.stamp` (D61). zh-CN: `pdf.stamp` 页码, 页眉与页脚的缺省值 (D61). */
    const val STAMP_FONT_SIZE = 10.0
    const val PAGE_NUMBER_FORMAT = "{page} / {total}"
    const val PAGE_NUMBER_POSITION = PdfContract.POSITION_BOTTOM_CENTER

    /** Keys of `pdf.setInfo` (D66). zh-CN: `pdf.setInfo` 的键 (D66). */
    val INFO_KEYS: List<String> = listOf(
        PdfContract.FIELD_TITLE,
        PdfContract.FIELD_AUTHOR,
        PdfContract.FIELD_SUBJECT,
        PdfContract.FIELD_KEYWORDS,
        PdfContract.FIELD_CREATOR,
    )

    /** Names of the compression presets (D55). zh-CN: 压缩预设的名称 (D55). */
    val COMPRESS_PRESET_NAMES: Set<String> = PdfContract.COMPRESS_PRESETS.mapTo(linkedSetOf()) { it.name }

    private val COLOR = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    // Ceilings of the stamp items, the same as the plugin engine's (plugin roadmap Q291 (a)): a value beyond them fails here
    // with the option path instead of in the plugin. zh-CN: 印章条目的上限, 与插件引擎一致 (插件路线图 Q291 (a)): 超出的值在宿主
    // 就以带选项路径的错误失败, 不再交给插件.

    /** Largest font size of a text item in points (plugin `TextStamp.MAX_FONT_SIZE`); the size must be above 0. zh-CN: 文字条目的最大字号 (磅, 插件 `TextStamp.MAX_FONT_SIZE`); 字号须大于 0. */
    const val MAX_FONT_SIZE = 1000.0

    /**
     * Largest length in points (plugin `StampItems.MAX_LENGTH`, 200 inches): image `width` / `height` (above 0), `margin`,
     * `gapX`, `gapY` (from 0) and either way for `offsetX`, `offsetY` and the `[x, y]` of `position`.
     * zh-CN: 最大长度 (磅, 插件 `StampItems.MAX_LENGTH`, 200 英寸): 图片的 `width` / `height` (大于 0), `margin`, `gapX`, `gapY` (自 0 起),
     * 以及 `offsetX`, `offsetY` 与 `position` 的 `[x, y]` 的正负两个方向.
     */
    const val MAX_LENGTH = 14_400.0

    /** Largest `scale` of an image item (plugin `StampItems.MAX_SCALE`); the scale must be above 0. zh-CN: 图片条目 `scale` 的最大值 (插件 `StampItems.MAX_SCALE`); 须大于 0. */
    const val MAX_SCALE = 100.0

    /** Largest `rotation` either way in degrees (plugin `StampItems.MAX_ROTATION`, 100 turns). zh-CN: `rotation` 正负方向的最大度数 (插件 `StampItems.MAX_ROTATION`, 100 圈). */
    const val MAX_ROTATION = 36_000.0

    // fillForm (D56, D62).

    /** `fillForm(path, output?, values, { flatten, ignoreMissing, password })`. zh-CN: 见方法签名. */
    fun fillForm(values: JsonElement?, value: JsonElement?, label: String = "options"): PdfEdit = PdfOptions.of(value, label).run {
        val payload = JsonObject()
        payload.add(PdfContract.FIELD_VALUES, formValues(values, "values"))
        element("flatten")?.let { payload.add(PdfContract.FIELD_FLATTEN, flatten(it, "$label.flatten")) }
        val request = PdfRequest().putIfNotNull(PdfContract.KEY_IGNORE_MISSING, bool("ignoreMissing"))
        val password = password()
        finish()
        PdfEdit(PdfOps.FILL_FORM, "fillForm", password, request, payloadOf(PdfOps.FILL_FORM, payload))
    }

    /**
     * The `values` of `fillForm`: field names to a string, a boolean, an array of strings or null (back to the default
     * value); a finite number is taken as its text (`30` -> `"30"`). Whether a value suits its field is the plugin's check.
     * zh-CN: `fillForm` 的 `values`: 字段名到字符串, 布尔值, 字符串数组或 null (恢复默认值) 的映射; 有限数按其文本处理 (`30` -> `"30"`). 值是否适合该字段由插件检查.
     */
    private fun formValues(value: JsonElement?, label: String): JsonObject {
        if (value == null || value.isJsonNull || !value.isJsonObject) {
            throw invalid("'$label' must be an object of field values (name: string, boolean, array of strings or null), got ${brief(value)}")
        }
        val values = JsonObject()
        value.asJsonObject.entrySet().forEach { (name, element) ->
            if (name.isEmpty()) throw invalid("'$label' holds an empty field name")
            val item = "$label[${quoted(name)}]"
            values.add(name, when {
                element.isJsonNull -> JsonNull.INSTANCE
                element.isJsonArray -> JsonArray().apply { element.asJsonArray.forEachIndexed { index, choice -> add(formText(choice, "$item[$index]")) } }
                element.isJsonPrimitive && element.asJsonPrimitive.isBoolean -> element
                element.isJsonPrimitive -> JsonPrimitive(formText(element, item))
                else -> throw invalid("'$item' must be a string, a boolean, an array of strings or null, got ${brief(element)}")
            })
        }
        return values
    }

    private fun formText(value: JsonElement, label: String): String {
        val primitive = value.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: throw invalid("'$label' must be a string, got ${brief(value)}")
        return when {
            primitive.isString -> primitive.asString
            primitive.isNumber -> primitive.asString.also { if (!primitive.asDouble.isFinite()) throw invalid("'$label' must be a finite number") }
            else -> throw invalid("'$label' must be a string, got ${brief(value)}")
        }
    }

    private fun flatten(value: JsonElement, label: String): JsonElement = when {
        value.isJsonPrimitive && value.asJsonPrimitive.isBoolean -> value
        value.isJsonArray -> JsonArray().apply { value.asJsonArray.forEachIndexed { index, name -> add(nonEmpty(name, "$label[$index]")) } }
        else -> throw invalid("'$label' must be true, false or an array of field names, got ${brief(value)}")
    }

    // watermark and stamp (D60, D61).

    /**
     * `watermark(path, output?, options)`: one stamp item, text (`text`) or image (`image`, a path); defaults of D61 for
     * text: centered, counterclockwise 45 degrees, opacity 0.3, grey, the font size that fits half the page width; an
     * image keeps rotation 0 (appendix D Q210) and opacity 0.3. Text keys on an image and image keys on a text are refused.
     * zh-CN: `watermark(path, output?, options)`: 一个印章条目, 文字 (`text`) 或图片 (`image`, 路径); 文字按 D61 缺省: 居中, 逆时针 45 度, 不透明度 0.3,
     * 灰色, 字号使文字宽为页宽一半; 图片旋转缺省为 0 (附录 D Q210), 不透明度 0.3. 图片上的文字键与文字上的图片键被拒绝.
     */
    fun watermark(value: JsonElement?, label: String = "options"): PdfEdit {
        if (value == null || value.isJsonNull) throw invalid("'$label' is required: pdf.watermark needs text or image")
        return PdfOptions.of(value, label).run {
            val images = StampImages()
            val text = has("text")
            val image = has("image")
            if (text == image) throw invalid("'$label' takes one of text and image, ${if (text) "not both" else "got neither"}")
            val type = if (text) PdfContract.STAMP_TEXT else PdfContract.STAMP_IMAGE
            val item = item(this, type, images, rotation = if (text) WATERMARK_TEXT_ROTATION else WATERMARK_IMAGE_ROTATION)
            item.addIfAbsent(PdfContract.FIELD_OPACITY, JsonPrimitive(WATERMARK_OPACITY))
            if (text) item.addIfAbsent(PdfContract.FIELD_COLOR, JsonPrimitive(WATERMARK_COLOR))
            val fontPath = element("fontPath")?.let { PdfScriptArguments.path(it, "$label.fontPath") }
            if (fontPath != null && !text) throw invalid("'$label.fontPath' applies to text watermarks only")
            val password = password()
            finish()
            stampEdit("watermark", password, listOf(item), images, fontPath)
        }
    }

    /**
     * `stamp(path, output?, { pageNumbers, header, footer, items, fontSize, color, fontPath, margin, pages, password })`
     * (D61): `pageNumbers` is `true` or `{ format, position, start, ... }` (format `{page} / {total}`, position
     * `bottom-center`; `start` makes the first page they are drawn on show that number, appendix D Q211),
     * `header` / `footer` a string (centered) or `{ left, center, right, ... }`; the top-level `fontSize` (default 10),
     * `color`, `margin` and `pages` are the defaults of those entries, `items` are complete stamp items of their own (an
     * item's `image` is a path; equal paths share one image input), and `fontPath` draws every text.
     * zh-CN: `pageNumbers` 为 `true` 或 `{ format, position, start, ... }` (格式 `{page} / {total}`, 位置 `bottom-center`; `start` 使绘制页码的第一页显示该数,
     * 附录 D Q211), `header` / `footer` 为字符串 (居中)
     * 或 `{ left, center, right, ... }`; 顶层的 `fontSize` (缺省 10), `color`, `margin` 与 `pages` 是这些条目的缺省值, `items` 是各自完整的印章条目 (条目的
     * `image` 是路径, 相同路径共用一个图片输入), `fontPath` 用于全部文字.
     */
    fun stamp(value: JsonElement?, label: String = "options"): PdfEdit {
        if (value == null || value.isJsonNull) throw invalid("'$label' is required: pdf.stamp needs pageNumbers, header, footer or items")
        return PdfOptions.of(value, label).run {
            val shared = JsonObject()
            shared.add(PdfContract.FIELD_FONT_SIZE, JsonPrimitive(positive("fontSize", MAX_FONT_SIZE) ?: STAMP_FONT_SIZE))
            string("color")?.let { shared.add(PdfContract.FIELD_COLOR, JsonPrimitive(color(it, "$label.color"))) }
            number("margin", 0.0, MAX_LENGTH)?.let { shared.add(PdfContract.FIELD_MARGIN, JsonPrimitive(it)) }
            pages("pages")?.let { shared.add(PdfContract.FIELD_PAGES, JsonPrimitive(it)) }
            val images = StampImages()
            val items = ArrayList<JsonObject>()
            element("pageNumbers")?.let { items += pageNumbers(it, "$label.pageNumbers", shared) }
            element("header")?.let { items += margins(it, "$label.header", shared, top = true) }
            element("footer")?.let { items += margins(it, "$label.footer", shared, top = false) }
            element("items")?.let { list ->
                if (!list.isJsonArray) throw invalid("'$label.items' must be an array of stamp items, got ${brief(list)}")
                list.asJsonArray.forEachIndexed { index, entry ->
                    if (!entry.isJsonObject) throw invalid("'$label.items[$index]' must be an object, got ${brief(entry)}")
                    PdfOptions.of(entry, "$label.items[$index]").run {
                        val type = choice("type", PdfContract.STAMP_TYPES) ?: throw invalid("'${this.label}.type' is required (text or image)")
                        items += item(this, type, images).also { finish() }
                    }
                }
            }
            val fontPath = element("fontPath")?.let { PdfScriptArguments.path(it, "$label.fontPath") }
            val password = password()
            finish()
            if (items.isEmpty()) throw invalid("'$label' needs pageNumbers, header, footer or a non-empty items")
            stampEdit("stamp", password, items, images, fontPath)
        }
    }

    private fun pageNumbers(value: JsonElement, label: String, shared: JsonObject): List<JsonObject> {
        if (value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) {
            if (!value.asBoolean) return emptyList()
            return listOf(textItem(PAGE_NUMBER_FORMAT, JsonPrimitive(PAGE_NUMBER_POSITION), JsonObject(), shared))
        }
        if (!value.isJsonObject) throw invalid("'$label' must be true or an object { format, position, start, ... }, got ${brief(value)}")
        return PdfOptions.of(value, label).run {
            val format = element("format")?.let { stampText(it, "$label.format") } ?: PAGE_NUMBER_FORMAT
            val position = element("position")?.let { position(it, "$label.position") } ?: JsonPrimitive(PAGE_NUMBER_POSITION)
            val start = int("start", 1..PdfContract.MAX_PAGE_OFFSET)
            val own = textStyle(this)
            finish()
            val item = textItem(format, position, own, shared)
            start?.let { pageOffset(it, item.get(PdfContract.FIELD_PAGES)?.asString, "$label.start") }?.let { item.add(PdfContract.FIELD_PAGE_OFFSET, JsonPrimitive(it)) }
            listOf(item)
        }
    }

    /**
     * The `pageOffset` (appendix D Q211) that makes the first page of [pages] (page 1 without a range) show [start]: later
     * pages count on by their physical distance, pages left out of the range included; null when it is 0. `{total}`
     * stays the page count. Without `start` no offset is written and `{page}` is the physical page number.
     * zh-CN: 使 [pages] 的第一页 (没有范围时为第 1 页) 显示 [start] 的 `pageOffset` (附录 D Q211): 之后的页按物理距离递增, 范围外跳过的页也计数; 为 0 时返回 null.
     * `{total}` 仍是总页数. 没有 `start` 时不写偏移, `{page}` 即物理页码.
     */
    internal fun pageOffset(start: Int, pages: String?, label: String): Int? {
        val first = PdfPageRanges.first(pages)
        val offset = start.toLong() - first
        if (abs(offset) > PdfContract.MAX_PAGE_OFFSET) {
            throw invalid("'$label' $start on page $first needs a page offset of $offset, beyond ${PdfContract.MAX_PAGE_OFFSET} either way")
        }
        return offset.toInt().takeIf { it != 0 }
    }

    /** `header` (top row) or `footer` (bottom row): a string is the center, an object names `left`, `center`, `right`. zh-CN: 字符串即居中, 对象写 `left`, `center`, `right`. */
    private fun margins(value: JsonElement, label: String, shared: JsonObject, top: Boolean): List<JsonObject> {
        val row = if (top) {
            listOf(PdfContract.POSITION_TOP_LEFT, PdfContract.POSITION_TOP_CENTER, PdfContract.POSITION_TOP_RIGHT)
        } else {
            listOf(PdfContract.POSITION_BOTTOM_LEFT, PdfContract.POSITION_BOTTOM_CENTER, PdfContract.POSITION_BOTTOM_RIGHT)
        }
        if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
            val text = stampText(value, label)
            return listOf(textItem(text, JsonPrimitive(row[1]), JsonObject(), shared))
        }
        if (!value.isJsonObject) throw invalid("'$label' must be a string or an object { left, center, right, ... }, got ${brief(value)}")
        return PdfOptions.of(value, label).run {
            val texts = listOf("left", "center", "right").map { side -> element(side)?.let { stampText(it, "$label.$side") } }
            val own = textStyle(this)
            finish()
            if (texts.all { it == null }) throw invalid("'$label' needs left, center or right")
            texts.mapIndexedNotNull { index, text -> text?.let { textItem(it, JsonPrimitive(row[index]), own, shared) } }
        }
    }

    /** The style keys of `pageNumbers`, `header` and `footer`. zh-CN: `pageNumbers`, `header` 与 `footer` 的样式键. */
    private fun textStyle(options: PdfOptions): JsonObject = options.run {
        JsonObject().apply {
            pages("pages")?.let { add(PdfContract.FIELD_PAGES, JsonPrimitive(it)) }
            positive("fontSize", MAX_FONT_SIZE)?.let { add(PdfContract.FIELD_FONT_SIZE, JsonPrimitive(it)) }
            string("color")?.let { add(PdfContract.FIELD_COLOR, JsonPrimitive(color(it, "$label.color"))) }
            number("opacity", 0.0, 1.0)?.let { add(PdfContract.FIELD_OPACITY, JsonPrimitive(it)) }
            bool("bold")?.let { add(PdfContract.FIELD_BOLD, JsonPrimitive(it)) }
            bool("italic")?.let { add(PdfContract.FIELD_ITALIC, JsonPrimitive(it)) }
            number("offsetX", -MAX_LENGTH, MAX_LENGTH)?.let { add(PdfContract.FIELD_OFFSET_X, JsonPrimitive(it)) }
            number("offsetY", -MAX_LENGTH, MAX_LENGTH)?.let { add(PdfContract.FIELD_OFFSET_Y, JsonPrimitive(it)) }
            number("margin", 0.0, MAX_LENGTH)?.let { add(PdfContract.FIELD_MARGIN, JsonPrimitive(it)) }
            choice("layer", PdfContract.LAYERS)?.let { add(PdfContract.FIELD_LAYER, JsonPrimitive(it)) }
        }
    }

    private fun textItem(text: String, position: JsonElement, own: JsonObject, shared: JsonObject): JsonObject = JsonObject().apply {
        add(PdfContract.FIELD_TYPE, JsonPrimitive(PdfContract.STAMP_TEXT))
        add(PdfContract.FIELD_TEXT, JsonPrimitive(text))
        add(PdfContract.FIELD_POSITION, position)
        own.entrySet().forEach { (key, element) -> add(key, element) }
        shared.entrySet().forEach { (key, element) -> addIfAbsent(key, element) }
    }

    /**
     * A full stamp item of [type] from [options] (D61): the keys of every item, then those of text or image; a key of the
     * other type is refused. [rotation] is the default rotation (absent: the contract's 0).
     * zh-CN: 由 [options] 构造 [type] 的完整印章条目 (D61): 先读所有条目共有的键, 再读文字或图片的键; 另一类型的键被拒绝. [rotation] 为缺省旋转 (缺省时为契约的 0).
     */
    private fun item(options: PdfOptions, type: String, images: StampImages, rotation: Double? = null): JsonObject = options.run {
        val item = JsonObject()
        item.add(PdfContract.FIELD_TYPE, JsonPrimitive(type))
        val textKeys = listOf("text", "fontSize", "color", "bold", "italic", "pageOffset")
        val imageKeys = listOf("image", "width", "height", "scale")
        (if (type == PdfContract.STAMP_TEXT) imageKeys else textKeys).firstOrNull { has(it) }?.let { key ->
            throw invalid("'$label.$key' applies to ${if (type == PdfContract.STAMP_TEXT) "image" else "text"} items only")
        }
        if (type == PdfContract.STAMP_TEXT) {
            item.add(PdfContract.FIELD_TEXT, JsonPrimitive(stampText(element("text"), "$label.text")))
            positive("fontSize", MAX_FONT_SIZE)?.let { item.add(PdfContract.FIELD_FONT_SIZE, JsonPrimitive(it)) }
            string("color")?.let { item.add(PdfContract.FIELD_COLOR, JsonPrimitive(color(it, "$label.color"))) }
            bool("bold")?.let { item.add(PdfContract.FIELD_BOLD, JsonPrimitive(it)) }
            bool("italic")?.let { item.add(PdfContract.FIELD_ITALIC, JsonPrimitive(it)) }
            int("pageOffset", -PdfContract.MAX_PAGE_OFFSET..PdfContract.MAX_PAGE_OFFSET)?.let { item.add(PdfContract.FIELD_PAGE_OFFSET, JsonPrimitive(it)) }
        } else {
            val path = element("image")?.let { PdfScriptArguments.path(it, "$label.image") } ?: throw invalid("'$label.image' is required for an image item")
            item.add(PdfContract.FIELD_IMAGE, JsonPrimitive(images.indexOf(path)))
            positive("width", MAX_LENGTH)?.let { item.add(PdfContract.FIELD_WIDTH, JsonPrimitive(it)) }
            positive("height", MAX_LENGTH)?.let { item.add(PdfContract.FIELD_HEIGHT, JsonPrimitive(it)) }
            positive("scale", MAX_SCALE)?.let { item.add(PdfContract.FIELD_SCALE, JsonPrimitive(it)) }
        }
        pages("pages")?.let { item.add(PdfContract.FIELD_PAGES, JsonPrimitive(it)) }
        element("position")?.let { item.add(PdfContract.FIELD_POSITION, position(it, "$label.position")) }
        number("offsetX", -MAX_LENGTH, MAX_LENGTH)?.let { item.add(PdfContract.FIELD_OFFSET_X, JsonPrimitive(it)) }
        number("offsetY", -MAX_LENGTH, MAX_LENGTH)?.let { item.add(PdfContract.FIELD_OFFSET_Y, JsonPrimitive(it)) }
        (number("rotation", -MAX_ROTATION, MAX_ROTATION) ?: rotation)?.let { item.add(PdfContract.FIELD_ROTATION, JsonPrimitive(it)) }
        number("opacity", 0.0, 1.0)?.let { item.add(PdfContract.FIELD_OPACITY, JsonPrimitive(it)) }
        bool("tile")?.let { item.add(PdfContract.FIELD_TILE, JsonPrimitive(it)) }
        number("gapX", 0.0, MAX_LENGTH)?.let { item.add(PdfContract.FIELD_GAP_X, JsonPrimitive(it)) }
        number("gapY", 0.0, MAX_LENGTH)?.let { item.add(PdfContract.FIELD_GAP_Y, JsonPrimitive(it)) }
        choice("layer", PdfContract.LAYERS)?.let { item.add(PdfContract.FIELD_LAYER, JsonPrimitive(it)) }
        number("margin", 0.0, MAX_LENGTH)?.let { item.add(PdfContract.FIELD_MARGIN, JsonPrimitive(it)) }
        item
    }

    private fun stampEdit(method: String, password: String?, items: List<JsonObject>, images: StampImages, fontPath: String?): PdfEdit {
        if (items.size > PdfContract.MAX_STAMP_ITEMS) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "pdf.$method makes ${items.size} stamp items, at most ${PdfContract.MAX_STAMP_ITEMS}")
        }
        if (images.paths.size > PdfContract.MAX_STAMP_IMAGES) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "pdf.$method takes at most ${PdfContract.MAX_STAMP_IMAGES} images, got ${images.paths.size}")
        }
        val payload = JsonObject().apply { add(PdfContract.FIELD_ITEMS, JsonArray().apply { items.forEach { add(it) } }) }
        return PdfEdit(PdfOps.STAMP, method, password, PdfRequest(), payloadOf(PdfOps.STAMP, payload), images.paths.toList(), fontPath)
    }

    /** The image inputs of one stamp call: equal script paths share an index. zh-CN: 一次印章调用的图片输入: 相同的脚本路径共用一个序号. */
    private class StampImages {
        val paths = LinkedHashSet<String>()

        fun indexOf(path: String): Int {
            paths += path
            return paths.indexOf(path)
        }
    }

    private fun stampText(value: JsonElement?, label: String): String {
        val text = PdfScriptArguments.string(value, label)
        if (text.isEmpty()) throw invalid("'$label' must not be empty")
        if (text.length > PdfContract.MAX_STAMP_TEXT_LENGTH) throw invalid("'$label' must have at most ${PdfContract.MAX_STAMP_TEXT_LENGTH} characters, got ${text.length}")
        return text
    }

    /** A position name (`POSITIONS`) or `[x, y]` in points. zh-CN: 位置名 (`POSITIONS`) 或以点为单位的 `[x, y]`. */
    private fun position(value: JsonElement, label: String): JsonElement = when {
        value.isJsonPrimitive && value.asJsonPrimitive.isString -> {
            if (value.asString !in PdfContract.POSITIONS) throw invalid("'$label' must be one of ${PdfContract.POSITIONS.joinToString()} or [x, y], got ${brief(value)}")
            value
        }
        value.isJsonArray && value.asJsonArray.size() == 2 ->
            JsonArray().apply { value.asJsonArray.forEachIndexed { index, it -> add(PdfScriptArguments.number(it, "$label[$index]", -MAX_LENGTH, MAX_LENGTH)) } }
        else -> throw invalid("'$label' must be one of ${PdfContract.POSITIONS.joinToString()} or [x, y], got ${brief(value)}")
    }

    private fun color(value: String, label: String): String {
        if (!COLOR.matches(value)) throw invalid("'$label' must be #RRGGBB or #AARRGGBB, got \"${value.take(40)}\"")
        return value
    }

    // addTextLayer (D54, D63).

    /**
     * `addTextLayer(path, output?, layers, { force, password })`: `layers` is `[{ page, width, height, lines: [{ text,
     * bounds }] }]`, `bounds` either `[left, top, right, bottom]` or `{ left, top, right, bottom }` in the pixels of the
     * `width` x `height` image of the displayed page. A page listed twice is refused; more than `MAX_TEXT_LAYER_LINES`
     * lines in total is `LIMIT_EXCEEDED`.
     * zh-CN: `layers` 为 `[{ page, width, height, lines: [{ text, bounds }] }]`, `bounds` 为 `[left, top, right, bottom]` 或 `{ left, top, right,
     * bottom }`, 单位是显示页面 `width` x `height` 图像的像素. 同一页列出两次被拒绝; 行数合计超过 `MAX_TEXT_LAYER_LINES` 为 `LIMIT_EXCEEDED`.
     */
    fun addTextLayer(layers: JsonElement?, value: JsonElement?, label: String = "options"): PdfEdit = PdfOptions.of(value, label).run {
        val payload = JsonObject().apply { add(PdfContract.FIELD_LAYERS, textLayers(layers, "layers")) }
        val request = PdfRequest().putIfNotNull(PdfContract.KEY_FORCE, bool("force"))
        val password = password()
        finish()
        PdfEdit(PdfOps.ADD_TEXT_LAYER, "addTextLayer", password, request, payloadOf(PdfOps.ADD_TEXT_LAYER, payload))
    }

    /**
     * `makeSearchable(path, output?, { pages, force, ocrDpi, ocrOptions, password })` (D63): the page range, `force`
     * (recognize every page of it, not only those without a text layer), `ocrDpi` (default 300, as `pdf.text`) and
     * `ocrOptions` (the engine selection of `pdf.text`, checked now).
     * zh-CN: 页码范围, `force` (识别范围内的每一页, 而不只是没有文本层的页), `ocrDpi` (缺省 300, 同 `pdf.text`) 与 `ocrOptions` (`pdf.text` 的引擎选择,
     * 此时即检查).
     */
    fun makeSearchable(value: JsonElement?, label: String = "options"): PdfSearchableOptions = PdfOptions.of(value, label).run {
        val pages = pages("pages")
        val force = bool("force") ?: false
        val ocrDpi = int("ocrDpi", PdfSearchable.OCR_DPI_RANGE) ?: PdfSearchable.DEFAULT_OCR_DPI
        val ocrOptions = obj("ocrOptions")?.also { PdfOcrSelection.of(it, null) }
        val password = password()
        finish()
        PdfSearchableOptions(pages, force, ocrDpi, ocrOptions, password)
    }

    /**
     * The `addTextLayer` call of `makeSearchable` from the lines OCR found per page ([PdfOcrPage], boxes in the pixels of
     * the rendered page); `force` is set because the host already chose the pages. A page without lines is left out, so
     * the payload may hold no layer at all (the plugin then writes the document unchanged).
     * zh-CN: 由 OCR 在每页找到的行 ([PdfOcrPage], 框为渲染页的像素) 构造 `makeSearchable` 的 `addTextLayer` 调用; 页已由宿主选定, 因此设置 `force`. 没有行的页
     * 不列出, 因此 payload 可以不含任何层 (插件此时原样写出文档).
     */
    internal fun textLayers(method: String, password: String?, layers: Map<Int, PdfOcrPage>): PdfEdit {
        val array = JsonArray()
        layers.forEach { (page, found) ->
            array.add(JsonObject().apply {
                add(PdfContract.FIELD_PAGE, JsonPrimitive(page))
                add(PdfContract.FIELD_WIDTH, JsonPrimitive(found.width))
                add(PdfContract.FIELD_HEIGHT, JsonPrimitive(found.height))
                add(PdfContract.FIELD_LINES, JsonArray().apply {
                    found.lines.forEach { line ->
                        add(JsonObject().apply {
                            add(PdfContract.FIELD_TEXT, JsonPrimitive(line.text))
                            add(PdfContract.FIELD_BOUNDS, JsonArray().apply { listOf(line.left, line.top, line.right, line.bottom).forEach { add(it) } })
                        })
                    }
                })
            })
        }
        val payload = JsonObject().apply { add(PdfContract.FIELD_LAYERS, array) }
        return PdfEdit(PdfOps.ADD_TEXT_LAYER, method, password, PdfRequest().put(PdfContract.KEY_FORCE, true), payloadOf(PdfOps.ADD_TEXT_LAYER, payload))
    }

    private fun textLayers(value: JsonElement?, label: String): JsonArray {
        if (value == null || value.isJsonNull || !value.isJsonArray) throw invalid("'$label' must be an array of { page, width, height, lines }, got ${brief(value)}")
        val pages = HashSet<Int>()
        var lines = 0L
        return JsonArray().apply {
            value.asJsonArray.forEachIndexed { index, element ->
                val entry = "$label[$index]"
                val layer = element.takeIf { it.isJsonObject }?.asJsonObject ?: throw invalid("'$entry' must be an object, got ${brief(element)}")
                val page = integral(required(layer, PdfContract.FIELD_PAGE, entry), "$entry.page", 1.0, Int.MAX_VALUE.toDouble()).toInt()
                if (!pages.add(page)) throw invalid("'$entry.page' lists page $page a second time")
                val width = PdfScriptArguments.positiveOf(required(layer, PdfContract.FIELD_WIDTH, entry), "$entry.width")
                val height = PdfScriptArguments.positiveOf(required(layer, PdfContract.FIELD_HEIGHT, entry), "$entry.height")
                val list = required(layer, PdfContract.FIELD_LINES, entry).takeIf { it.isJsonArray }?.asJsonArray
                    ?: throw invalid("'$entry.lines' must be an array of { text, bounds }")
                lines += list.size()
                if (lines > PdfContract.MAX_TEXT_LAYER_LINES) {
                    throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "'$label' holds more than ${PdfContract.MAX_TEXT_LAYER_LINES} lines")
                }
                add(JsonObject().apply {
                    add(PdfContract.FIELD_PAGE, JsonPrimitive(page))
                    add(PdfContract.FIELD_WIDTH, JsonPrimitive(width))
                    add(PdfContract.FIELD_HEIGHT, JsonPrimitive(height))
                    add(PdfContract.FIELD_LINES, JsonArray().apply {
                        list.forEachIndexed { at, line ->
                            val name = "$entry.lines[$at]"
                            val obj = line.takeIf { it.isJsonObject }?.asJsonObject ?: throw invalid("'$name' must be an object { text, bounds }, got ${brief(line)}")
                            add(JsonObject().apply {
                                add(PdfContract.FIELD_TEXT, JsonPrimitive(PdfScriptArguments.string(obj.get(PdfContract.FIELD_TEXT), "$name.text")))
                                add(PdfContract.FIELD_BOUNDS, bounds(required(obj, PdfContract.FIELD_BOUNDS, name), "$name.bounds"))
                            })
                        }
                    })
                })
            }
        }
    }

    private fun bounds(value: JsonElement, label: String): JsonArray {
        val sides = listOf("left", "top", "right", "bottom")
        val numbers = when {
            value.isJsonArray && value.asJsonArray.size() == 4 -> value.asJsonArray.mapIndexed { index, it -> PdfScriptArguments.number(it, "$label[$index]", -Double.MAX_VALUE, Double.MAX_VALUE) }
            value.isJsonObject -> sides.map { side -> PdfScriptArguments.number(required(value.asJsonObject, side, label), "$label.$side", -Double.MAX_VALUE, Double.MAX_VALUE) }
            else -> throw invalid("'$label' must be [left, top, right, bottom] or { left, top, right, bottom }, got ${brief(value)}")
        }
        return JsonArray().apply { numbers.forEach { add(it) } }
    }

    // compress (D55, D57, D64).

    /**
     * `compress(path, output?, { preset, imageDpi, imageQuality, removeMetadata, objectStreams, password })`: the
     * preset (default `medium`) expands to `imageDpi` and `imageQuality` (D55, `PdfContract.COMPRESS_PRESETS`), explicit
     * numbers win; the request always carries both numbers.
     * zh-CN: 预设 (缺省 `medium`) 展开为 `imageDpi` 与 `imageQuality` (D55, `PdfContract.COMPRESS_PRESETS`), 显式给出的数值优先; 请求总是带这两个数值.
     */
    fun compress(value: JsonElement?, label: String = "options"): PdfEdit = PdfOptions.of(value, label).run {
        val preset = PdfContract.compressPreset(choice("preset", COMPRESS_PRESET_NAMES) ?: PdfContract.DEFAULT_COMPRESS_PRESET)!!
        val request = PdfRequest()
            .put(PdfContract.KEY_IMAGE_DPI, int("imageDpi", PdfContract.MIN_IMAGE_DPI..PdfContract.MAX_IMAGE_DPI) ?: preset.imageDpi)
            .put(PdfContract.KEY_IMAGE_QUALITY, int("imageQuality", PdfContract.MIN_QUALITY..PdfContract.MAX_QUALITY) ?: preset.imageQuality)
            .putIfNotNull(PdfContract.KEY_REMOVE_METADATA, bool("removeMetadata"))
            .putIfNotNull(PdfContract.KEY_OBJECT_STREAMS, bool("objectStreams"))
        val password = password()
        finish()
        PdfEdit(PdfOps.COMPRESS, "compress", password, request, payload = null)
    }

    // setInfo and setOutline (D66).

    /**
     * `setInfo(path, output?, info, { password })`: `info` sets `title`, `author`, `subject`, `keywords` and `creator`
     * (null clears, absent keeps); any other key is refused (`producer` and the dates stay the plugin's).
     * zh-CN: `info` 设置 `title`, `author`, `subject`, `keywords` 与 `creator` (null 清除, 未给出的保持); 其他键被拒绝 (`producer` 与日期由插件写).
     */
    fun setInfo(info: JsonElement?, value: JsonElement?, label: String = "options"): PdfEdit = PdfOptions.of(value, label).run {
        if (info == null || info.isJsonNull || !info.isJsonObject) throw invalid("'info' must be an object of ${INFO_KEYS.joinToString()}, got ${brief(info)}")
        val fields = JsonObject()
        info.asJsonObject.entrySet().forEach { (key, element) ->
            if (key !in INFO_KEYS) throw invalid("unknown key 'info.$key' (setInfo takes ${INFO_KEYS.joinToString()}; producer and the dates are written by the plugin)")
            fields.add(key, if (element.isJsonNull) JsonNull.INSTANCE else JsonPrimitive(PdfScriptArguments.string(element, "info.$key").also { text ->
                if (text.length > PdfContract.MAX_INFO_VALUE_LENGTH) throw invalid("'info.$key' must have at most ${PdfContract.MAX_INFO_VALUE_LENGTH} characters, got ${text.length}")
            }))
        }
        val password = password()
        finish()
        PdfEdit(PdfOps.SET_INFO, "setInfo", password, PdfRequest(), payloadOf(PdfOps.SET_INFO, JsonObject().apply { add(PdfContract.FIELD_INFO, fields) }))
    }

    /**
     * `setOutline(path, output?, items, { password })`: `items` is the `[{ title, page, children }]` tree that
     * `pdf.outline` answers (`level` and other keys ignored, `page` null or 0 for an entry without a destination); `[]`
     * and null remove the outline. More than `MAX_OUTLINE_ITEMS` entries or a depth above `MAX_OUTLINE_DEPTH` is
     * `LIMIT_EXCEEDED`.
     * zh-CN: `items` 为 `pdf.outline` 返回的 `[{ title, page, children }]` 树 (`level` 与其他键忽略, 没有目标的条目 `page` 为 null 或 0); `[]` 与 null 清除
     * 大纲. 条目超过 `MAX_OUTLINE_ITEMS` 或深度超过 `MAX_OUTLINE_DEPTH` 为 `LIMIT_EXCEEDED`.
     */
    fun setOutline(items: JsonElement?, value: JsonElement?, label: String = "options"): PdfEdit = PdfOptions.of(value, label).run {
        val count = IntArray(1)
        val tree = if (items == null || items.isJsonNull) JsonArray() else outline(items, "items", 1, count)
        val password = password()
        finish()
        PdfEdit(PdfOps.SET_OUTLINE, "setOutline", password, PdfRequest(), payloadOf(PdfOps.SET_OUTLINE, JsonObject().apply { add(PdfContract.FIELD_ITEMS, tree) }))
    }

    private fun outline(value: JsonElement, label: String, depth: Int, count: IntArray): JsonArray {
        if (!value.isJsonArray) throw invalid("'$label' must be an array of { title, page, children }, got ${brief(value)}")
        val entries = value.asJsonArray
        if (entries.size() > 0 && depth > PdfContract.MAX_OUTLINE_DEPTH) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "'$label' is nested deeper than ${PdfContract.MAX_OUTLINE_DEPTH} levels")
        }
        return JsonArray().apply {
            entries.forEachIndexed { index, element ->
                val name = "$label[$index]"
                val entry = element.takeIf { it.isJsonObject }?.asJsonObject ?: throw invalid("'$name' must be an object { title, page, children }, got ${brief(element)}")
                count[0] += 1
                if (count[0] > PdfContract.MAX_OUTLINE_ITEMS) {
                    throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "the outline holds more than ${PdfContract.MAX_OUTLINE_ITEMS} entries")
                }
                add(JsonObject().apply {
                    add(PdfContract.FIELD_TITLE, JsonPrimitive(PdfScriptArguments.string(entry.get(PdfContract.FIELD_TITLE), "$name.title")))
                    entry.get(PdfContract.FIELD_PAGE)?.takeUnless { it.isJsonNull }?.let { page ->
                        val number = integral(page, "$name.page", 0.0, Int.MAX_VALUE.toDouble()).toInt()
                        if (number > 0) add(PdfContract.FIELD_PAGE, JsonPrimitive(number))
                    }
                    entry.get(PdfContract.FIELD_CHILDREN)?.takeUnless { it.isJsonNull }?.let { children ->
                        val nested = outline(children, "$name.children", depth + 1, count)
                        if (nested.size() > 0) add(PdfContract.FIELD_CHILDREN, nested)
                    }
                })
            }
        }
    }

    // Helpers.

    /** The UTF-8 JSON of [payload]; above `MAX_PAYLOAD_BYTES` it is `LIMIT_EXCEEDED` (D59). zh-CN: [payload] 的 UTF-8 JSON; 超过 `MAX_PAYLOAD_BYTES` 为 `LIMIT_EXCEEDED`. */
    internal fun payloadOf(op: String, payload: JsonObject): ByteArray {
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > PdfContract.MAX_PAYLOAD_BYTES) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "the $op payload takes at most ${PdfContract.MAX_PAYLOAD_BYTES} bytes of UTF-8 JSON, got ${bytes.size}")
        }
        return bytes
    }

    private fun required(obj: JsonObject, key: String, label: String): JsonElement =
        obj.get(key)?.takeUnless { it.isJsonNull } ?: throw invalid("'$label.$key' is required")

    private fun nonEmpty(value: JsonElement, label: String): String =
        PdfScriptArguments.string(value, label).also { if (it.isEmpty()) throw invalid("'$label' must not be empty") }

    private fun quoted(name: String): String = "\"" + name.take(40).replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun JsonObject.addIfAbsent(key: String, value: JsonElement) {
        if (!has(key)) add(key, value)
    }
}
