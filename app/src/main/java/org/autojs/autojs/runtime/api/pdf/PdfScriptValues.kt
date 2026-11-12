package org.autojs.autojs.runtime.api.pdf

import android.os.Bundle
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSyntaxException
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfProgress
import org.autojs.autojs.core.plugin.pdf.PdfViewerState
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes

/**
 * Read access to one plugin answer (3-Paper PDF roadmap P1.3): a `Bundle` on the device, a map in the JVM tests. Number
 * reads accept any boxed number, array reads accept the Bundle arrays and lists.
 * zh-CN: 对一个插件应答的读取 (3-Paper PDF 路线图 P1.3): 设备上为 `Bundle`, JVM 测试中为 map. 数值读取接受任意装箱数值, 数组读取接受 Bundle 数组与列表.
 */
class PdfAnswer private constructor(private val read: (String) -> Any?) {

    fun has(key: String) = read(key) != null

    fun string(key: String): String? = read(key) as? String

    fun int(key: String, default: Int = 0): Int = (read(key) as? Number)?.toInt() ?: default

    fun long(key: String): Long? = (read(key) as? Number)?.toLong()

    fun float(key: String): Float? = (read(key) as? Number)?.toFloat()

    fun boolean(key: String): Boolean = read(key) as? Boolean ?: false

    fun strings(key: String): List<String>? = when (val value = read(key)) {
        is Array<*> -> value.map { it?.toString().orEmpty() }
        is List<*> -> value.map { it?.toString().orEmpty() }
        else -> null
    }

    fun ints(key: String): List<Int>? = when (val value = read(key)) {
        is IntArray -> value.toList()
        is List<*> -> value.map { (it as? Number)?.toInt() ?: 0 }
        else -> null
    }

    fun floats(key: String): List<Float>? = when (val value = read(key)) {
        is FloatArray -> value.toList()
        is List<*> -> value.map { (it as? Number)?.toFloat() ?: 0f }
        else -> null
    }

    companion object {
        @Suppress("DEPRECATION")
        fun of(bundle: Bundle): PdfAnswer = PdfAnswer { key -> bundle.get(key) }

        fun of(map: Map<String, Any?>): PdfAnswer = PdfAnswer { key -> map[key] }
    }
}

/**
 * The script values of the `pdf` API (3-Paper PDF roadmap P1.3, appendix B.4): plain maps, lists, strings, numbers and
 * booleans that the Rhino layer turns into JS objects (`RhinoUtils.toJsValue`) and the Node bridge into JSON. Floats are
 * passed through their decimal text, so `595.28` stays `595.28` instead of the binary tail of the Float.
 * zh-CN: `pdf` API 的脚本值 (3-Paper PDF 路线图 P1.3, 附录 B.4): 普通的 map, list, 字符串, 数值与布尔值, 由 Rhino 层转为 JS 对象
 * (`RhinoUtils.toJsValue`), 由 Node 桥接转为 JSON. 浮点数经十进制文本转换, 因此 `595.28` 仍是 `595.28`, 不带 Float 的二进制尾数.
 */
object PdfScriptValues {

    const val CHILDREN = "children"
    const val SOURCE_TEXT = "text"
    const val SOURCE_OCR = "ocr"

    /** `PdfInfo.permissions` names in contract order. zh-CN: `PdfInfo.permissions` 的名称, 按契约顺序. */
    val PERMISSION_NAMES: List<String> = listOf(
        PdfContract.PERMISSION_PRINT,
        PdfContract.PERMISSION_COPY,
        PdfContract.PERMISSION_MODIFY,
        PdfContract.PERMISSION_ANNOTATE,
        PdfContract.PERMISSION_FILL_FORMS,
        PdfContract.PERMISSION_EXTRACT_FOR_ACCESSIBILITY,
        PdfContract.PERMISSION_ASSEMBLE,
        PdfContract.PERMISSION_PRINT_HIGH_QUALITY,
    )

    private val METADATA_KEYS = listOf(
        PdfContract.KEY_TITLE,
        PdfContract.KEY_AUTHOR,
        PdfContract.KEY_SUBJECT,
        PdfContract.KEY_KEYWORDS,
        PdfContract.KEY_CREATOR,
        PdfContract.KEY_PRODUCER,
        PdfContract.KEY_CREATION_DATE,
        PdfContract.KEY_MODIFICATION_DATE,
    )

    /**
     * `PdfInfo` of a `getInfo` answer: `{ pageCount, pages: [{ width, height, rotation }], title, author, subject, keywords,
     * creator, producer, creationDate, modificationDate, version, encrypted, permissions: { print, ... }, sizeBytes }`;
     * absent metadata is null.
     * zh-CN: `getInfo` 应答的 `PdfInfo`; 缺失的元数据为 null.
     */
    fun info(answer: PdfAnswer): Map<String, Any?> {
        val pageCount = answer.int(PdfContract.KEY_PAGE_COUNT)
        val widths = answer.floats(PdfContract.KEY_PAGE_WIDTHS).orEmpty()
        val heights = answer.floats(PdfContract.KEY_PAGE_HEIGHTS).orEmpty()
        val rotations = answer.ints(PdfContract.KEY_PAGE_ROTATIONS).orEmpty()
        val granted = answer.strings(PdfContract.KEY_PERMISSIONS).orEmpty().toSet()
        return linkedMapOf<String, Any?>().apply {
            put("pageCount", pageCount)
            put("pages", (0 until pageCount).map { index ->
                linkedMapOf<String, Any?>(
                    "width" to widths.getOrNull(index)?.let(::decimal),
                    "height" to heights.getOrNull(index)?.let(::decimal),
                    "rotation" to (rotations.getOrNull(index) ?: 0),
                )
            })
            METADATA_KEYS.forEach { key -> put(key, answer.string(key)) }
            put("version", answer.string(PdfContract.KEY_PDF_VERSION))
            put("encrypted", answer.boolean(PdfContract.KEY_ENCRYPTED))
            put("permissions", PERMISSION_NAMES.associateWithTo(linkedMapOf<String, Any?>()) { it in granted })
            put("sizeBytes", answer.long(PdfContract.KEY_SIZE_BYTES)?.let(::number))
        }
    }

    /** `PdfDocument.pageSize(page)`: `{ width, height, rotation }` of page [page] (1-based). zh-CN: 第 [page] 页 (从 1 计) 的尺寸. */
    @Suppress("UNCHECKED_CAST")
    fun pageSize(info: Map<String, Any?>, page: Int): Map<String, Any?> {
        val pages = info["pages"] as List<Map<String, Any?>>
        return pages.getOrNull(page - 1) ?: throw PdfErrorMapper.failure(PdfErrorCodes.PAGE_OUT_OF_RANGE, "page $page is outside 1..${pages.size}")
    }

    /**
     * The `{ title, page, level, children }` tree of the flat `getOutline` items: an entry becomes a child of the nearest
     * preceding entry with a smaller `level`; `page` 0 (no page destination) becomes null.
     * zh-CN: 扁平 `getOutline` 条目的 `{ title, page, level, children }` 树: 每项成为前面最近的 `level` 更小者的子项; `page` 为 0 (没有页目标) 时为 null.
     */
    fun outline(answer: PdfAnswer): List<Map<String, Any?>> {
        val roots = ArrayList<Map<String, Any?>>()
        val stack = ArrayList<Pair<Int, MutableList<Map<String, Any?>>>>()
        items(answer).forEach { item ->
            val entry = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val level = entry.intOf(PdfContract.FIELD_LEVEL).coerceAtLeast(0)
            val children = ArrayList<Map<String, Any?>>()
            val node = linkedMapOf<String, Any?>(
                "title" to entry.stringOf(PdfContract.FIELD_TITLE).orEmpty(),
                "page" to entry.intOf(PdfContract.FIELD_PAGE).takeIf { it > 0 },
                "level" to level,
                CHILDREN to children,
            )
            while (stack.isNotEmpty() && stack.last().first >= level) stack.removeAt(stack.size - 1)
            if (stack.isEmpty()) roots += node else stack.last().second += node
            stack += level to children
        }
        return roots
    }

    /**
     * Search hits `{ page, rect, rects, context }`: `rect` is the union of the hit's `rects` (`[left, top, right, bottom]`
     * in points), `rects` the parts of a hit that wraps lines.
     * zh-CN: 搜索命中 `{ page, rect, rects, context }`: `rect` 为命中各 `rects` (单位为点的 `[left, top, right, bottom]`) 的并集, `rects` 为跨行命中的各部分.
     */
    fun searchHits(answer: PdfAnswer): List<Map<String, Any?>> = items(answer).mapNotNull { item ->
        val entry = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        val rects = entry.get(PdfContract.FIELD_RECTS)?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { rect -> rect.takeIf { it.isJsonArray }?.asJsonArray?.takeIf { it.size() == 4 }?.map { it.asDouble } }
            .orEmpty()
        val union = rects.takeIf { it.isNotEmpty() }?.let { all ->
            listOf(all.minOf { it[0] }, all.minOf { it[1] }, all.maxOf { it[2] }, all.maxOf { it[3] })
        }
        linkedMapOf(
            "page" to entry.intOf(PdfContract.FIELD_PAGE),
            "rect" to union,
            "rects" to rects,
            "context" to entry.stringOf(PdfContract.FIELD_CONTEXT).orEmpty(),
        )
    }

    /** Image entries `{ page, index, width, height, format }` (`index` from 0 inside its page). zh-CN: 图片条目 (`index` 在页内从 0 计). */
    fun images(answer: PdfAnswer): List<Map<String, Any?>> = items(answer).mapNotNull { item ->
        val entry = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        linkedMapOf(
            "page" to entry.intOf(PdfContract.FIELD_PAGE),
            "index" to entry.intOf(PdfContract.FIELD_INDEX),
            "width" to entry.intOf(PdfContract.FIELD_WIDTH),
            "height" to entry.intOf(PdfContract.FIELD_HEIGHT),
            "format" to entry.stringOf(PdfContract.FIELD_FORMAT),
        )
    }

    /** Split manifest entries `(index, pages, pageCount)`. zh-CN: 拆分清单条目. */
    fun splitPlan(answer: PdfAnswer): List<SplitPart> = items(answer).mapNotNull { item ->
        val entry = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        SplitPart(entry.intOf(PdfContract.FIELD_INDEX), entry.stringOf(PdfContract.FIELD_PAGES).orEmpty(), entry.intOf(PdfContract.FIELD_PAGE_COUNT))
    }

    class SplitPart(val index: Int, val pages: String, val pageCount: Int)

    /** `PdfResult` of a written file: `{ path, pageCount, sizeBytes, warnings }`. zh-CN: 已写文件的 `PdfResult`. */
    fun result(path: String, answer: PdfAnswer): Map<String, Any?> = linkedMapOf(
        "path" to path,
        "pageCount" to answer.int(PdfContract.KEY_PAGE_COUNT),
        "sizeBytes" to answer.long(PdfContract.KEY_SIZE_BYTES)?.let(::number),
        "warnings" to answer.strings(PdfContract.KEY_WARNINGS).orEmpty(),
    )

    /** `renderToFile`: `{ path, width, height, format, sizeBytes }`. zh-CN: `renderToFile` 的结果. */
    fun rendered(path: String, answer: PdfAnswer): Map<String, Any?> = linkedMapOf(
        "path" to path,
        "width" to answer.int(PdfContract.KEY_WIDTH),
        "height" to answer.int(PdfContract.KEY_HEIGHT),
        "format" to answer.string(PdfContract.KEY_FORMAT),
        "sizeBytes" to answer.long(PdfContract.KEY_SIZE_BYTES)?.let(::number),
    )

    /** `split` / `extractImages`: `{ paths, warnings }`. zh-CN: `split` / `extractImages` 的结果. */
    fun paths(paths: List<String>, warnings: List<String> = emptyList()): Map<String, Any?> = linkedMapOf(
        "paths" to paths,
        "warnings" to warnings,
    )

    /** The progress object `{ opId, percent, stage, current, total }`; host-side steps (OCR, image export) have `opId` 0. zh-CN: 进度对象; 宿主侧步骤 (OCR, 图片导出) 的 `opId` 为 0. */
    fun progress(opId: Int, progress: PdfProgress): Map<String, Any?> = linkedMapOf(
        "opId" to opId,
        "percent" to progress.percent,
        "stage" to progress.stage,
        "current" to progress.current,
        "total" to progress.total,
    )

    /** `PdfViewSession.state()`: `{ page, pageCount, zoom, token, visible }`. zh-CN: 查看器会话状态. */
    fun viewState(state: PdfViewerState): Map<String, Any?> = linkedMapOf(
        "page" to state.page,
        "pageCount" to state.pageCount,
        "zoom" to state.zoom?.let(::decimal),
        "token" to state.token,
        "visible" to state.visible,
    )

    /** The parsed `items` JSON array of an answer; anything else is a broken answer (`INTERNAL`). zh-CN: 应答中解析后的 `items` JSON 数组; 其他情况为损坏的应答 (`INTERNAL`). */
    fun items(answer: PdfAnswer): JsonArray {
        val text = answer.string(PdfContract.KEY_ITEMS) ?: return JsonArray()
        val parsed: JsonElement = try {
            JsonParser.parseString(text)
        } catch (e: JsonSyntaxException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the plugin answered items that are not JSON", e)
        }
        if (parsed is JsonNull) return JsonArray()
        if (!parsed.isJsonArray) throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the plugin answered items that are not an array")
        return parsed.asJsonArray
    }

    /** A Float as the Double of its decimal text. zh-CN: 以十进制文本转换的 Float. */
    fun decimal(value: Float): Double = value.toString().toDouble()

    /** A Long that stays an `Int` when it fits, else a `Double` (script numbers). zh-CN: 能放进 `Int` 时保持 `Int`, 否则为 `Double` (脚本数值). */
    fun number(value: Long): Number = if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else value.toDouble()

    private fun com.google.gson.JsonObject.intOf(key: String): Int =
        get(key)?.takeIf { it is JsonPrimitive && it.isNumber }?.asInt ?: 0

    private fun com.google.gson.JsonObject.stringOf(key: String): String? =
        get(key)?.takeIf { it is JsonPrimitive }?.asString
}

/**
 * Texts of `pdf.text` collected over `getText` answers (and OCR pages): one entry per page, the parts of a page split
 * over two answers joined; [sources] tells `text` or `ocr` per entry (Q22).
 * zh-CN: 经多个 `getText` 应答 (以及 OCR 页) 收集的 `pdf.text` 文本: 每页一项, 被拆到两个应答里的同一页会拼接; [sources] 逐项标明 `text` 或 `ocr` (Q22).
 */
class PdfTexts {

    private val textList = ArrayList<String>()
    private val pageList = ArrayList<Int>()
    private val sourceList = ArrayList<String>()

    val texts: List<String> get() = textList
    val pages: List<Int> get() = pageList
    val sources: List<String> get() = sourceList

    val size: Int get() = textList.size

    /** Adds [text] of [page]; continues the last entry when it is the same page. zh-CN: 添加第 [page] 页的 [text]; 与最后一项同页时接在其后. */
    fun add(page: Int, text: String, source: String = PdfScriptValues.SOURCE_TEXT) {
        if (pageList.isNotEmpty() && pageList.last() == page && sourceList.last() == source) {
            textList[textList.size - 1] = textList.last() + text
            return
        }
        textList += text
        pageList += page
        sourceList += source
    }

    /** Replaces the entry of [page] by the OCR [text]. zh-CN: 用 OCR 的 [text] 替换第 [page] 页的条目. */
    fun replace(page: Int, text: String) {
        val index = pageList.indexOf(page)
        if (index < 0) {
            add(page, text, PdfScriptValues.SOURCE_OCR)
            return
        }
        textList[index] = text
        sourceList[index] = PdfScriptValues.SOURCE_OCR
    }

    /** Adds every entry of one `getText` answer. zh-CN: 添加一个 `getText` 应答的全部条目. */
    fun addAnswer(answer: PdfAnswer) {
        val texts = answer.strings(PdfContract.KEY_TEXTS).orEmpty()
        val numbers = answer.ints(PdfContract.KEY_PAGE_NUMBERS).orEmpty()
        if (texts.size != numbers.size) {
            throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "getText answered ${texts.size} texts for ${numbers.size} page numbers")
        }
        texts.forEachIndexed { index, text -> add(numbers[index], text) }
    }

    /** The wire form `{ texts, pages, sources }` (Node, Bun). zh-CN: 线格式 `{ texts, pages, sources }` (Node, Bun). */
    fun toPlain(): Map<String, Any?> = linkedMapOf("texts" to texts.toList(), "pages" to pages.toList(), "sources" to sources.toList())

    companion object {

        /**
         * Collects every chunk of `getText`: [fetch] gets the start page (null for the first page of the range) and the
         * character offset; an answer that does not move forward is `INTERNAL`.
         * zh-CN: 收集 `getText` 的每个分块: [fetch] 接收起始页 (null 表示范围的首页) 与字符偏移; 不前进的应答为 `INTERNAL`.
         */
        inline fun collect(into: PdfTexts = PdfTexts(), fetch: (page: Int?, offset: Int) -> PdfAnswer): PdfTexts {
            var page: Int? = null
            var offset = 0
            while (true) {
                val answer = fetch(page, offset)
                into.addAnswer(answer)
                if (!answer.boolean(PdfContract.KEY_HAS_MORE)) return into
                val nextPage = answer.int(PdfContract.KEY_NEXT_PAGE, -1)
                val nextOffset = answer.int(PdfContract.KEY_NEXT_OFFSET, -1)
                val previous = page
                val stuck = nextPage < 1 || nextOffset < 0 || previous != null && (nextPage < previous || nextPage == previous && nextOffset <= offset)
                if (stuck) throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "getText did not move forward (page $nextPage, offset $nextOffset)")
                page = nextPage
                offset = nextOffset
            }
        }
    }
}
