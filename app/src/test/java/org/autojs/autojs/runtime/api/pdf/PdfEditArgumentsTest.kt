package org.autojs.autojs.runtime.api.pdf

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Argument parsing of the write methods of contract version 2 (3-Paper PDF roadmap P6.9, appendix B.6): the payload JSON
 * each call sends (D59), its scalar request keys, the defaults of D55 / D61, the refusals (`INVALID_ARGUMENT`) and the
 * count ceilings (`LIMIT_EXCEEDED`, appendix D Q185), all raised before any work.
 * zh-CN: 契约版本 2 写出方法的参数解析 (3-Paper PDF 路线图 P6.9, 附录 B.6): 每次调用发送的 payload JSON (D59), 标量请求键, D55 / D61 的缺省值, 拒绝
 * (`INVALID_ARGUMENT`) 与数量上限 (`LIMIT_EXCEEDED`, 附录 D Q185), 都在任何工作之前抛出.
 */
class PdfEditArgumentsTest {

    @Test
    fun fillFormSendsTheValuesAndFlattenInThePayloadAndTheFlagsInTheRequest() {
        val edit = PdfEditArguments.fillForm(
            json("""{ "name": "张三 😀", "agree": true, "langs": ["en", "zh"], "note": null, "age": 30 }"""),
            json("""{ "flatten": ["name"], "ignoreMissing": true, "password": "pw" }"""),
        )
        assertEquals(PdfOps.FILL_FORM, edit.op)
        assertEquals("fillForm", edit.method)
        assertEquals("pw", edit.password)
        assertEquals(mapOf(PdfContract.KEY_IGNORE_MISSING to true), edit.request.toMap())
        assertEquals(
            json("""{ "values": { "name": "张三 😀", "agree": true, "langs": ["en", "zh"], "note": null, "age": "30" }, "flatten": ["name"] }"""),
            payload(edit),
        )
        // The payload is UTF-8 JSON without a byte order mark; null values are written (D59). zh-CN: payload 为不带 BOM 的 UTF-8 JSON; null 值照写.
        assertEquals('{'.code.toByte(), edit.payload!!.first())
        assertTrue(edit.payloadText!!.contains("\"note\":null"))
        // Without options: no flatten in the payload, no keys in the request. zh-CN: 无选项: payload 不带 flatten, 请求不带键.
        val plain = PdfEditArguments.fillForm(json("""{ "a": "x" }"""), null)
        assertEquals(json("""{ "values": { "a": "x" } }"""), payload(plain))
        assertEquals(emptyMap<String, Any>(), plain.request.toMap())
        assertNull(plain.password)
        assertEquals(json("""{ "values": {}, "flatten": true }"""), payload(PdfEditArguments.fillForm(json("{}"), json("""{ "flatten": true }"""))))
    }

    @Test
    fun fillFormRefusesValuesOfOtherShapes() {
        invalid("'values' must be an object") { PdfEditArguments.fillForm(json("""["a"]"""), null) }
        invalid("'values' must be an object") { PdfEditArguments.fillForm(null, null) }
        invalid("'values[\"a\"]' must be a string, a boolean, an array of strings or null") { PdfEditArguments.fillForm(json("""{ "a": { "b": 1 } }"""), null) }
        invalid("'values[\"a\"][1]' must be a string") { PdfEditArguments.fillForm(json("""{ "a": ["x", true] }"""), null) }
        invalid("empty field name") { PdfEditArguments.fillForm(json("""{ "": "x" }"""), null) }
        invalid("'options.flatten' must be true, false or an array of field names") { PdfEditArguments.fillForm(json("{}"), json("""{ "flatten": "name" }""")) }
        invalid("unknown option 'options.flattenFields'") { PdfEditArguments.fillForm(json("{}"), json("""{ "flattenFields": ["a"] }""")) }
    }

    @Test
    fun aTextWatermarkTakesTheDefaultsOfD61() {
        val edit = PdfEditArguments.watermark(json("""{ "text": "DRAFT" }"""))
        assertEquals(PdfOps.STAMP, edit.op)
        assertEquals("watermark", edit.method)
        assertEquals(json("""{ "items": [ { "type": "text", "text": "DRAFT", "rotation": 45.0, "opacity": 0.3, "color": "#808080" } ] }"""), payload(edit))
        assertEquals(emptyList<String>(), edit.images)
        assertNull(edit.fontPath)
        val custom = PdfEditArguments.watermark(
            json("""{ "text": "机密", "rotation": 0, "opacity": 1, "color": "#80FF0000", "fontSize": 48, "bold": true, "position": [10, 20],
                "tile": true, "gapX": 0, "layer": "under", "pages": [1, 3], "fontPath": "/sdcard/f.ttf", "password": "pw" }"""),
        )
        assertEquals(
            json("""{ "items": [ { "type": "text", "text": "机密", "fontSize": 48.0, "color": "#80FF0000", "bold": true, "pages": "1,3", "position": [10.0, 20.0],
                "rotation": 0.0, "opacity": 1.0, "tile": true, "gapX": 0.0, "layer": "under" } ] }"""),
            payload(custom),
        )
        assertEquals("/sdcard/f.ttf", custom.fontPath)
        assertEquals("pw", custom.password)
    }

    @Test
    fun anImageWatermarkIsTheFirstImageInputAndKeepsItsRotation() {
        val edit = PdfEditArguments.watermark(json("""{ "image": "./logo.png", "width": 72, "position": "top-right", "margin": 18 }"""))
        assertEquals(listOf("./logo.png"), edit.images)
        assertEquals(
            json("""{ "items": [ { "type": "image", "image": 0, "width": 72.0, "position": "top-right", "rotation": 0.0, "margin": 18.0, "opacity": 0.3 } ] }"""),
            payload(edit),
        )
    }

    @Test
    fun watermarkRefusesMixedOrMissingContent() {
        invalid("'options' is required: pdf.watermark needs text or image") { PdfEditArguments.watermark(null) }
        invalid("takes one of text and image, got neither") { PdfEditArguments.watermark(json("""{ "opacity": 0.5 }""")) }
        invalid("takes one of text and image, not both") { PdfEditArguments.watermark(json("""{ "text": "a", "image": "b.png" }""")) }
        invalid("'options.fontSize' applies to text items only") { PdfEditArguments.watermark(json("""{ "image": "b.png", "fontSize": 9 }""")) }
        invalid("'options.scale' applies to image items only") { PdfEditArguments.watermark(json("""{ "text": "a", "scale": 2 }""")) }
        invalid("'options.fontPath' applies to text watermarks only") { PdfEditArguments.watermark(json("""{ "image": "b.png", "fontPath": "f.ttf" }""")) }
        invalid("'options.position' must be one of top-left") { PdfEditArguments.watermark(json("""{ "text": "a", "position": "middle" }""")) }
        invalid("'options.color' must be #RRGGBB or #AARRGGBB") { PdfEditArguments.watermark(json("""{ "text": "a", "color": "red" }""")) }
        invalid("'options.opacity' must be 0.0 to 1.0") { PdfEditArguments.watermark(json("""{ "text": "a", "opacity": 1.5 }""")) }
        invalid("'options.layer' must be one of over, under") { PdfEditArguments.watermark(json("""{ "text": "a", "layer": "top" }""")) }
        invalid("'options.text' must not be empty") { PdfEditArguments.watermark(json("""{ "text": "" }""")) }
        invalid("'options.text' must have at most 4096 characters") { PdfEditArguments.watermark(json("""{ "text": "${"x".repeat(4097)}" }""")) }
        invalid("'options.image' must be a file path, URIs are not accepted") { PdfEditArguments.watermark(json("""{ "image": "content://media/1" }""")) }
        invalid("unknown option 'options.angle'") { PdfEditArguments.watermark(json("""{ "text": "a", "angle": 30 }""")) }
    }

    @Test
    fun stampExpandsPageNumbersHeaderAndFooterAndKeepsItsItems() {
        val edit = PdfEditArguments.stamp(
            json(
                """{ "pageNumbers": true, "header": "{name}", "footer": { "left": "{date}", "right": "Page {page}", "fontSize": 8 },
                "items": [ { "type": "image", "image": "a.png", "position": "top-left" }, { "type": "text", "text": "X" }, { "type": "image", "image": "a.png", "scale": 0.5 } ],
                "fontSize": 12, "color": "#333333", "margin": 24, "pages": "2-", "fontPath": "f.ttf" }""",
            ),
        )
        assertEquals("stamp", edit.method)
        assertEquals(listOf("a.png"), edit.images)
        assertEquals("f.ttf", edit.fontPath)
        val shared = """ "fontSize": 12.0, "color": "#333333", "margin": 24.0, "pages": "2-" """
        assertEquals(
            json(
                """{ "items": [
                { "type": "text", "text": "{page} / {total}", "position": "bottom-center", $shared },
                { "type": "text", "text": "{name}", "position": "top-center", $shared },
                { "type": "text", "text": "{date}", "position": "bottom-left", "fontSize": 8.0, "color": "#333333", "margin": 24.0, "pages": "2-" },
                { "type": "text", "text": "Page {page}", "position": "bottom-right", "fontSize": 8.0, "color": "#333333", "margin": 24.0, "pages": "2-" },
                { "type": "image", "image": 0, "position": "top-left" },
                { "type": "text", "text": "X" },
                { "type": "image", "image": 0, "scale": 0.5 }
                ] }""",
            ),
            payload(edit),
        )
        // Page numbers alone get the default size 10 and their own format and position. zh-CN: 只有页码时取缺省字号 10 与自己的格式和位置.
        assertEquals(
            json("""{ "items": [ { "type": "text", "text": "第 {page} 页", "position": "top-right", "fontSize": 10.0 } ] }"""),
            payload(PdfEditArguments.stamp(json("""{ "pageNumbers": { "format": "第 {page} 页", "position": "top-right" } }"""))),
        )
    }

    @Test
    fun stampRefusesEmptyCallsAndCountsAboveTheCeilings() {
        invalid("'options' is required") { PdfEditArguments.stamp(null) }
        invalid("needs pageNumbers, header, footer or a non-empty items") { PdfEditArguments.stamp(json("""{ "pageNumbers": false, "items": [] }""")) }
        invalid("'options.header' needs left, center or right") { PdfEditArguments.stamp(json("""{ "header": { "fontSize": 9 } }""")) }
        invalid("'options.items[0].type' is required") { PdfEditArguments.stamp(json("""{ "items": [ { "text": "a" } ] }""")) }
        invalid("unknown option 'options.items[0].txt'") { PdfEditArguments.stamp(json("""{ "items": [ { "type": "text", "text": "a", "txt": "b" } ] }""")) }
        invalid("'options.items[0].image' is required for an image item") { PdfEditArguments.stamp(json("""{ "items": [ { "type": "image" } ] }""")) }
        val texts = JsonArray().apply { repeat(PdfContract.MAX_STAMP_ITEMS + 1) { add(json("""{ "type": "text", "text": "t$it" }""")) } }
        limit("makes 65 stamp items, at most 64") { PdfEditArguments.stamp(JsonObject().apply { add("items", texts) }) }
        val images = JsonArray().apply { repeat(PdfContract.MAX_STAMP_IMAGES + 1) { add(json("""{ "type": "image", "image": "i$it.png" }""")) } }
        limit("takes at most 16 images, got 17") { PdfEditArguments.stamp(JsonObject().apply { add("items", images) }) }
        // Equal paths share one input, so 64 items of one image pass. zh-CN: 相同路径共用一个输入, 因此同一图片的 64 个条目可以通过.
        val same = JsonArray().apply { repeat(PdfContract.MAX_STAMP_ITEMS) { add(json("""{ "type": "image", "image": "same.png" }""")) } }
        assertEquals(listOf("same.png"), PdfEditArguments.stamp(JsonObject().apply { add("items", same) }).images)
    }

    @Test
    fun pageNumbersStartBecomesThePageOffsetOfTheFirstSelectedPage() {
        fun offset(options: String): Int? = payload(PdfEditArguments.stamp(json(options))).asJsonObject.getAsJsonArray("items")[0].asJsonObject.get("pageOffset")?.asInt
        // Without start {page} is the physical page number, so no field is written (appendix D Q211).
        // zh-CN: 没有 start 时 {page} 是物理页码, 不写该字段 (附录 D Q211).
        assertNull(offset("""{ "pageNumbers": { "pages": "3-" } }"""))
        assertNull(offset("""{ "pageNumbers": { "start": 1 } }"""))
        assertEquals(4, offset("""{ "pageNumbers": { "start": 5 } }"""))
        // The first page drawn on shows start: the smallest page of their own pages, else of the top-level pages.
        // zh-CN: 绘制的第一页显示 start: 取自身 pages 的最小页, 没有时取顶层 pages.
        assertEquals(-2, offset("""{ "pageNumbers": { "start": 1, "pages": "3-" } }"""))
        assertEquals(-4, offset("""{ "pageNumbers": { "start": 1 }, "pages": "9,5-7" }"""))
        assertEquals(6, offset("""{ "pageNumbers": { "start": 10, "pages": [4, 6] }, "pages": "1-" }"""))
        assertEquals(1, PdfPageRanges.first(null))
        assertEquals(5, PdfPageRanges.first("9,5-7"))
        assertEquals(
            json("""{ "items": [ { "type": "text", "text": "- {page} -", "position": "bottom-center", "pages": "3-", "fontSize": 10.0, "pageOffset": -2 } ] }"""),
            payload(PdfEditArguments.stamp(json("""{ "pageNumbers": { "format": "- {page} -", "start": 1, "pages": "3-" } }"""))),
        )
        invalid("'options.pageNumbers.start' must be 1 to 1000000, got 0") { PdfEditArguments.stamp(json("""{ "pageNumbers": { "start": 0 } }""")) }
        invalid("'options.pageNumbers.start' must be an integer, got 1.5") { PdfEditArguments.stamp(json("""{ "pageNumbers": { "start": 1.5 } }""")) }
        invalid("'options.pageNumbers.start' 1 on page 1000002 needs a page offset of -1000001") {
            PdfEditArguments.stamp(json("""{ "pageNumbers": { "start": 1, "pages": "1000002-" } }"""))
        }
        // Text items take the contract field as it is; image items refuse it. zh-CN: 文字条目直接收契约字段; 图片条目拒绝.
        assertEquals(
            json("""{ "items": [ { "type": "text", "text": "{page}", "pages": "3-", "pageOffset": -2 } ] }"""),
            payload(PdfEditArguments.stamp(json("""{ "items": [ { "type": "text", "text": "{page}", "pages": "3-", "pageOffset": -2 } ] }"""))),
        )
        invalid("'options.items[0].pageOffset' applies to text items only") {
            PdfEditArguments.stamp(json("""{ "items": [ { "type": "image", "image": "a.png", "pageOffset": 1 } ] }"""))
        }
        invalid("'options.items[0].pageOffset' must be -1000000 to 1000000, got 1000001") {
            PdfEditArguments.stamp(json("""{ "items": [ { "type": "text", "text": "{page}", "pageOffset": 1000001 } ] }"""))
        }
    }

    @Test
    fun addTextLayerSendsTheLayersAndAcceptsBothBoundsForms() {
        val edit = PdfEditArguments.addTextLayer(
            json(
                """[ { "page": 2, "width": 2480, "height": 3508, "lines": [
                { "text": "Line one", "bounds": [180, 240, 1460, 300], "confidence": 0.9 },
                { "text": "第二行", "bounds": { "left": 1, "top": 2, "right": 3, "bottom": 4 } } ] } ]""",
            ),
            json("""{ "force": true, "password": "pw" }"""),
        )
        assertEquals(PdfOps.ADD_TEXT_LAYER, edit.op)
        assertEquals(mapOf(PdfContract.KEY_FORCE to true), edit.request.toMap())
        assertEquals(
            json(
                """{ "layers": [ { "page": 2, "width": 2480.0, "height": 3508.0, "lines": [
                { "text": "Line one", "bounds": [180.0, 240.0, 1460.0, 300.0] }, { "text": "第二行", "bounds": [1.0, 2.0, 3.0, 4.0] } ] } ] }""",
            ),
            payload(edit),
        )
        assertEquals(json("""{ "layers": [] }"""), payload(PdfEditArguments.addTextLayer(json("[]"), null)))
    }

    @Test
    fun addTextLayerRefusesBrokenLayersAndTooManyLines() {
        invalid("'layers' must be an array") { PdfEditArguments.addTextLayer(null, null) }
        invalid("'layers[0].page' is required") { PdfEditArguments.addTextLayer(json("""[ { "width": 1, "height": 1, "lines": [] } ]"""), null) }
        invalid("'layers[1].page' lists page 1 a second time") {
            PdfEditArguments.addTextLayer(json("""[ { "page": 1, "width": 1, "height": 1, "lines": [] }, { "page": 1, "width": 1, "height": 1, "lines": [] } ]"""), null)
        }
        invalid("'layers[0].width' must be a positive number") { PdfEditArguments.addTextLayer(json("""[ { "page": 1, "width": 0, "height": 1, "lines": [] } ]"""), null) }
        invalid("'layers[0].lines[0].bounds' must be [left, top, right, bottom]") {
            PdfEditArguments.addTextLayer(json("""[ { "page": 1, "width": 1, "height": 1, "lines": [ { "text": "a", "bounds": [1, 2, 3] } ] } ]"""), null)
        }
        invalid("'layers[0].lines[0].text' must be a string") {
            PdfEditArguments.addTextLayer(json("""[ { "page": 1, "width": 1, "height": 1, "lines": [ { "text": 1, "bounds": [1, 2, 3, 4] } ] } ]"""), null)
        }
        val many = JsonArray().apply { repeat(PdfContract.MAX_TEXT_LAYER_LINES + 1) { add(JsonNull.INSTANCE) } }
        val layer = json("""{ "page": 1, "width": 1, "height": 1 }""").asJsonObject.apply { add("lines", many) }
        limit("holds more than 200000 lines") { PdfEditArguments.addTextLayer(JsonArray().apply { add(layer) }, null) }
    }

    @Test
    fun compressExpandsThePresetIntoTheNumbersOfTheContract() {
        fun numbers(options: String?) = PdfEditArguments.compress(options?.let(::json)).request.toMap()
        assertEquals(mapOf(PdfContract.KEY_IMAGE_DPI to 150, PdfContract.KEY_IMAGE_QUALITY to 75), numbers(null))
        assertEquals(mapOf(PdfContract.KEY_IMAGE_DPI to 96, PdfContract.KEY_IMAGE_QUALITY to 60), numbers("""{ "preset": "low" }"""))
        assertEquals(mapOf(PdfContract.KEY_IMAGE_DPI to 150, PdfContract.KEY_IMAGE_QUALITY to 75), numbers("""{ "preset": "medium" }"""))
        assertEquals(mapOf(PdfContract.KEY_IMAGE_DPI to 220, PdfContract.KEY_IMAGE_QUALITY to 85), numbers("""{ "preset": "high" }"""))
        // Explicit numbers win over the preset (D55). zh-CN: 显式数值优先于预设 (D55).
        assertEquals(mapOf(PdfContract.KEY_IMAGE_DPI to 300, PdfContract.KEY_IMAGE_QUALITY to 85), numbers("""{ "preset": "high", "imageDpi": 300 }"""))
        assertEquals(
            mapOf(PdfContract.KEY_IMAGE_DPI to 96, PdfContract.KEY_IMAGE_QUALITY to 40, PdfContract.KEY_REMOVE_METADATA to true, PdfContract.KEY_OBJECT_STREAMS to false),
            numbers("""{ "preset": "low", "imageQuality": 40, "removeMetadata": true, "objectStreams": false }"""),
        )
        val edit = PdfEditArguments.compress(json("""{ "password": "pw" }"""))
        assertEquals(PdfOps.COMPRESS, edit.op)
        assertNull(edit.payload)
        assertEquals("pw", edit.password)
        invalid("'options.preset' must be one of low, medium, high") { PdfEditArguments.compress(json("""{ "preset": "max" }""")) }
        invalid("'options.imageDpi' must be 36 to 1200, got 35") { PdfEditArguments.compress(json("""{ "imageDpi": 35 }""")) }
        invalid("'options.imageQuality' must be 1 to 100, got 0") { PdfEditArguments.compress(json("""{ "imageQuality": 0 }""")) }
        invalid("'options.imageDpi' must be an integer") { PdfEditArguments.compress(json("""{ "imageDpi": 150.5 }""")) }
    }

    @Test
    fun setInfoSetsClearsAndRefusesThePluginsKeys() {
        val edit = PdfEditArguments.setInfo(json("""{ "title": "Guide", "keywords": null, "author": "AutoJs6" }"""), json("""{ "password": "pw" }"""))
        assertEquals(PdfOps.SET_INFO, edit.op)
        assertEquals("pw", edit.password)
        assertEquals(json("""{ "info": { "title": "Guide", "keywords": null, "author": "AutoJs6" } }"""), payload(edit))
        invalid("unknown key 'info.producer'") { PdfEditArguments.setInfo(json("""{ "producer": "x" }"""), null) }
        invalid("'info' must be an object") { PdfEditArguments.setInfo(json("\"Guide\""), null) }
        invalid("'info.title' must be a string") { PdfEditArguments.setInfo(json("""{ "title": 1 }"""), null) }
        invalid("'info.subject' must have at most 32767 characters") { PdfEditArguments.setInfo(json("""{ "subject": "${"s".repeat(32_768)}" }"""), null) }
    }

    @Test
    fun setOutlineSendsTheTreeOfPdfOutlineAndClearsWithNullOrEmpty() {
        // The tree pdf.outline answers goes back as it is: level ignored, page null or 0 dropped. zh-CN: pdf.outline 的树原样传回.
        val edit = PdfEditArguments.setOutline(
            json(
                """[ { "title": "Chapter 1", "page": 1, "level": 0, "children": [ { "title": "1.1", "page": 3, "level": 1, "children": [] } ] },
                { "title": "Appendix", "page": null, "level": 0, "children": [] }, { "title": "Group", "page": 0 } ]""",
            ),
            null,
        )
        assertEquals(PdfOps.SET_OUTLINE, edit.op)
        assertEquals(
            json("""{ "items": [ { "title": "Chapter 1", "page": 1, "children": [ { "title": "1.1", "page": 3 } ] }, { "title": "Appendix" }, { "title": "Group" } ] }"""),
            payload(edit),
        )
        assertEquals(json("""{ "items": [] }"""), payload(PdfEditArguments.setOutline(null, null)))
        assertEquals(json("""{ "items": [] }"""), payload(PdfEditArguments.setOutline(json("[]"), null)))
        invalid("'items[0].title' is required") { PdfEditArguments.setOutline(json("""[ { "page": 1 } ]"""), null) }
        invalid("'items[0].page' must be 0 to") { PdfEditArguments.setOutline(json("""[ { "title": "a", "page": -1 } ]"""), null) }
        invalid("'items' must be an array") { PdfEditArguments.setOutline(json("""{ "title": "a" }"""), null) }
    }

    @Test
    fun setOutlineRefusesTreesAboveTheCeilings() {
        var deepest: JsonElement = JsonArray()
        repeat(PdfContract.MAX_OUTLINE_DEPTH + 1) { level ->
            deepest = JsonArray().apply { add(JsonObject().apply { addProperty("title", "L$level"); add("children", deepest) }) }
        }
        limit("nested deeper than 32 levels") { PdfEditArguments.setOutline(deepest, null) }
        var exactly: JsonElement = JsonArray()
        repeat(PdfContract.MAX_OUTLINE_DEPTH) { level ->
            exactly = JsonArray().apply { add(JsonObject().apply { addProperty("title", "L$level"); add("children", exactly) }) }
        }
        PdfEditArguments.setOutline(exactly, null)
        val flat = JsonArray().apply { repeat(PdfContract.MAX_OUTLINE_ITEMS + 1) { add(JsonObject().apply { addProperty("title", "t") }) } }
        limit("more than 10000 entries") { PdfEditArguments.setOutline(flat, null) }
    }

    /**
     * Every number of a stamp item stops where the plugin engine stops (plugin roadmap Q291 (a)): the ceiling itself passes
     * and reaches the payload, one step beyond fails here with the option path.
     * zh-CN: 印章条目的每个数值都止于插件引擎的上限 (插件路线图 Q291 (a)): 恰好等于上限时通过并进入载荷, 超出一点即在宿主以带选项路径的错误失败.
     */
    @Test
    fun stampNumbersStopAtTheCeilingsOfThePluginEngine() {
        val text: (String) -> PdfEdit = { PdfEditArguments.watermark(json("""{ "text": "a", $it }""")) }
        val image: (String) -> PdfEdit = { PdfEditArguments.watermark(json("""{ "image": "a.png", $it }""")) }
        val shared: (String) -> PdfEdit = { PdfEditArguments.stamp(json("""{ "pageNumbers": true, $it }""")) }
        val style: (String) -> PdfEdit = { PdfEditArguments.stamp(json("""{ "pageNumbers": { $it } }""")) }
        val item: (String) -> PdfEdit = { PdfEditArguments.stamp(json("""{ "items": [ { "type": "image", "image": "a.png", $it } ] }""")) }
        val cases = listOf(
            Ceiling(text, "fontSize", "1000", "1000.5", "'options.fontSize' must be greater than 0 and at most 1000, got 1000.5"),
            Ceiling(text, "offsetX", "-14400", "-14400.5", "'options.offsetX' must be -14400.0 to 14400.0, got -14400.5"),
            Ceiling(text, "offsetY", "14400", "14400.5", "'options.offsetY' must be -14400.0 to 14400.0, got 14400.5"),
            Ceiling(text, "rotation", "-36000", "-36000.5", "'options.rotation' must be -36000.0 to 36000.0, got -36000.5"),
            Ceiling(text, "rotation", "36000", "36001", "'options.rotation' must be -36000.0 to 36000.0, got 36001"),
            Ceiling(text, "gapX", "14400", "14400.5", "'options.gapX' must be 0.0 to 14400.0, got 14400.5"),
            Ceiling(text, "gapY", "14400", "14401", "'options.gapY' must be 0.0 to 14400.0, got 14401"),
            Ceiling(text, "margin", "14400", "14400.5", "'options.margin' must be 0.0 to 14400.0, got 14400.5"),
            Ceiling(text, "position", "[-14400, 14400]", "[-14400.5, 0]", "'options.position[0]' must be -14400.0 to 14400.0, got -14400.5"),
            Ceiling(text, "position", "[0, 14400]", "[0, 14400.5]", "'options.position[1]' must be -14400.0 to 14400.0, got 14400.5"),
            Ceiling(image, "width", "14400", "14400.5", "'options.width' must be greater than 0 and at most 14400, got 14400.5"),
            Ceiling(image, "height", "14400", "14401", "'options.height' must be greater than 0 and at most 14400, got 14401"),
            Ceiling(image, "scale", "100", "100.5", "'options.scale' must be greater than 0 and at most 100, got 100.5"),
            Ceiling(shared, "fontSize", "1000", "1001", "'options.fontSize' must be greater than 0 and at most 1000, got 1001"),
            Ceiling(shared, "margin", "14400", "14400.5", "'options.margin' must be 0.0 to 14400.0, got 14400.5"),
            Ceiling(style, "fontSize", "1000", "1000.5", "'options.pageNumbers.fontSize' must be greater than 0 and at most 1000, got 1000.5"),
            Ceiling(style, "offsetX", "14400", "14400.5", "'options.pageNumbers.offsetX' must be -14400.0 to 14400.0, got 14400.5"),
            Ceiling(style, "offsetY", "-14400", "-14401", "'options.pageNumbers.offsetY' must be -14400.0 to 14400.0, got -14401"),
            Ceiling(style, "margin", "14400", "14400.5", "'options.pageNumbers.margin' must be 0.0 to 14400.0, got 14400.5"),
            Ceiling(item, "scale", "100", "101", "'options.items[0].scale' must be greater than 0 and at most 100, got 101"),
            Ceiling(item, "width", "14400", "14400.5", "'options.items[0].width' must be greater than 0 and at most 14400, got 14400.5"),
        )
        for (case in cases) {
            val sent = payload(case.make(""" "${case.key}": ${case.at} """)).asJsonObject.getAsJsonArray("items")[0].asJsonObject
            assertEquals("${case.key} = ${case.at}", json(case.at), sent[case.key])
            invalid(case.message) { case.make(""" "${case.key}": ${case.beyond} """) }
        }
        // Sizes and scales stay above 0. zh-CN: 尺寸与倍数仍须大于 0.
        invalid("'options.fontSize' must be a positive number, got 0") { text(""" "fontSize": 0 """) }
        invalid("'options.width' must be a positive number, got -1") { image(""" "width": -1 """) }
        invalid("'options.scale' must be a positive number, got 0") { image(""" "scale": 0 """) }
    }

    private class Ceiling(val make: (String) -> PdfEdit, val key: String, val at: String, val beyond: String, val message: String)

    @Test
    fun aPayloadAbove16MiBIsLimitExceeded() {
        val values = JsonObject().apply { addProperty("big", "x".repeat(PdfContract.MAX_PAYLOAD_BYTES.toInt())) }
        limit("the fillForm payload takes at most 16777216 bytes of UTF-8 JSON") { PdfEditArguments.fillForm(values, null) }
    }

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

    private fun payload(edit: PdfEdit): JsonElement = JsonParser.parseString(edit.payloadText!!)

    private fun invalid(expected: String, block: () -> Unit) = expect(PdfErrorCodes.INVALID_ARGUMENT, expected, block)

    private fun limit(expected: String, block: () -> Unit) = expect(PdfErrorCodes.LIMIT_EXCEEDED, expected, block)

    private fun expect(code: String, expected: String, block: () -> Unit) {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return
        }
        fail("expected $code containing '$expected'")
    }
}
