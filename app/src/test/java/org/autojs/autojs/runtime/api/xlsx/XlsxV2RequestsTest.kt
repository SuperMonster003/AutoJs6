package org.autojs.autojs.runtime.api.xlsx

import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxOps
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The script side of the contract version 2 methods (3-Tally Sheet roadmap P11.1, appendix B.9 / B.10): options of `xlsx.fill`,
 * `xlsx.renderImage` / `Sheet.renderImage` and the chart methods to contract requests, and the plugin answers to script
 * results. Each method gets a passing request and a refused one; the plugin side is the fake peer of `XlsxPeerGateTest`.
 * zh-CN: 契约版本 2 方法的脚本侧 (3-Tally Sheet 路线图 P11.1, 附录 B.9 / B.10): `xlsx.fill`, `xlsx.renderImage` / `Sheet.renderImage` 与图表方法的选项到契约
 * 请求, 以及插件应答到脚本结果. 每个方法各有一个通过的请求与一个被拒绝的请求; 插件侧见 `XlsxPeerGateTest` 的伪造对端.
 */
class XlsxV2RequestsTest {

    private fun codeOf(block: () -> Unit): String {
        try {
            block()
        } catch (e: XlsxPluginException) {
            return e.code
        }
        fail("expected an XlsxPluginException")
        throw AssertionError()
    }

    private fun options(method: String, allowed: Set<String>, vararg pairs: Pair<String, Any?>) = XlsxOptions.of(linkedMapOf(*pairs), method, allowed)

    private fun fillOptions(vararg pairs: Pair<String, Any?>) = options("fill", XlsxV2Requests.FILL_KEYS, *pairs)

    private fun renderOptions(vararg pairs: Pair<String, Any?>) = options("renderImage", XlsxV2Requests.RENDER_KEYS, *pairs)

    // ------------------------------------------------------------------ xlsx.fill

    @Test
    fun fillTargetsAWorkbookFormat() {
        assertEquals("xlsx", XlsxV2Requests.fillFormat("/sdcard/out/report.xlsx", "output"))
        assertEquals("ods", XlsxV2Requests.fillFormat("report.ODS", "output"))
        assertEquals("xlsm", XlsxV2Requests.fillFormat("report.xlsm", "output"))
        listOf("report.csv", "report.tsv", "report.txt", "report").forEach { name ->
            assertEquals(name, XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { XlsxV2Requests.fillFormat(name, "output") })
        }
    }

    @Test
    fun fillFormatOptionWinsOverTheOutputExtensionAndTheTemplate() {
        // Q224 (b): `format`, else the output's extension, else the template's format. zh-CN: 先 `format`, 其次输出扩展名, 再次模板格式.
        assertTrue("format" in XlsxV2Requests.FILL_KEYS)
        assertEquals("ods", XlsxV2Requests.fillTarget(fillOptions("format" to "ods"), "/sdcard/out/report.xlsx", "xlsx"))
        assertEquals("xls", XlsxV2Requests.fillTarget(fillOptions("format" to "XLS"), "/sdcard/out/report", "xlsx"))
        assertEquals("xlsm", XlsxV2Requests.fillTarget(fillOptions("format" to "xlsm"), null, "ods"))
        assertEquals("ods", XlsxV2Requests.fillTarget(fillOptions(), "/sdcard/out/report.ods", "xlsx"))
        assertEquals("xls", XlsxV2Requests.fillTarget(fillOptions("format" to null), null, "xls"))
        // Without `format` the extension must still name a workbook format. zh-CN: 没有 `format` 时扩展名仍须是工作簿格式.
        assertEquals(XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { XlsxV2Requests.fillTarget(fillOptions(), "/sdcard/out/report", "xlsx") })
        assertEquals(XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { XlsxV2Requests.fillTarget(fillOptions(), "/sdcard/out/report.csv", "xlsx") })
        // A text or unknown format is refused even with a workbook extension. zh-CN: 文本格式或未知格式即使扩展名是工作簿格式也被拒绝.
        listOf("csv", "tsv", "pdf").forEach { format ->
            assertEquals(format, XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { XlsxV2Requests.fillTarget(fillOptions("format" to format), "/sdcard/out/report.xlsx", "xlsx") })
        }
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.fillTarget(fillOptions("format" to 3), null, "xlsx") })
        // The resolved format is the contract key `format` of the request. zh-CN: 解析出的格式即请求的契约键 `format`.
        val options = fillOptions("format" to "ods", "missing" to "keep")
        val request = XlsxV2Requests.fill(options, listOf("template.xlsx"), XlsxV2Requests.fillTarget(options, "/sdcard/out/report.xlsx", "xlsx"), "{}", emptyList())
        assertEquals("ods", request[XlsxContract.KEY_FORMAT])
        assertEquals(setOf("ods"), XlsxV2Requests.fillNeeds(options, "xlsx", "ods").writes)
    }

    @Test
    fun fillFindsTheImagesItsDataNames() {
        val data = linkedMapOf(
            "title" to "Q3",
            "logo" to "images/logo.png",
            "rows" to listOf(linkedMapOf("photo" to linkedMapOf("path" to "a.JPG", "width" to 40)), linkedMapOf("photo" to "images/logo.png")),
            "missing" to "gone.png",
            "link" to "https://example.com/x.png",
            "note" to "readme.txt",
        )
        val images = XlsxV2Requests.imageReferences(data) { it != "gone.png" }
        assertEquals(listOf("images/logo.png", "a.JPG"), images)
        assertFalse(XlsxV2Requests.isImageReference(".png"))
        assertFalse(XlsxV2Requests.isImageReference("content://media/1.png"))
        assertTrue(XlsxV2Requests.isImageReference("photo.webp"))

        val tooMany = (0..XlsxContract.MAX_FILL_IMAGES).map { "p$it.png" }
        assertEquals(XlsxErrorCodes.LIMIT_EXCEEDED, codeOf { XlsxV2Requests.imageReferences(tooMany) { true } })
    }

    @Test
    fun fillRequestCarriesDataImagesAndOptions() {
        val request = XlsxV2Requests.fill(
            fillOptions("missing" to "keep", "evaluate" to true, "dateFormat" to "yyyy-MM-dd", "password" to "in"),
            listOf("template.xlsx", "logo.png"),
            "xlsx",
            """{"name":"Ann"}""",
            listOf("logo.png"),
        )
        assertEquals(XlsxOps.FILL, request[XlsxContract.KEY_OP])
        assertArrayEquals(arrayOf("template.xlsx", "logo.png"), request[XlsxContract.KEY_DISPLAY_NAMES] as Array<*>)
        assertEquals("xlsx", request[XlsxContract.KEY_FORMAT])
        assertEquals("""{"name":"Ann"}""", request[XlsxContract.KEY_DATA])
        assertArrayEquals(arrayOf("logo.png"), request[XlsxContract.KEY_IMAGES] as Array<*>)
        assertEquals("keep", request[XlsxContract.KEY_MISSING])
        assertEquals(true, request[XlsxContract.KEY_EVALUATE])
        assertEquals("yyyy-MM-dd", request[XlsxContract.KEY_DATE_FORMAT])
        assertEquals("in", request[XlsxContract.KEY_PASSWORD])

        // The data document travels as an input when it is large: no inline data, no images key without images.
        // zh-CN: 数据文档较大时作为输入发送: 没有内联数据, 没有图片时也没有图片键.
        val large = XlsxV2Requests.fill(fillOptions(), listOf("template.xlsx", "data.json"), "ods", null, emptyList())
        assertNull(large[XlsxContract.KEY_DATA])
        assertNull(large[XlsxContract.KEY_IMAGES])

        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.fill(fillOptions("missing" to "skip"), listOf("t.xlsx"), "xlsx", "{}", emptyList()) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { fillOptions("sheet" to "Data") })
    }

    @Test
    fun fillNeedsOdsEncryptionOnlyForAPasswordOnAnOdsSide() {
        assertFalse(XlsxV2Requests.fillNeeds(fillOptions("password" to "p"), "xlsx", "xlsx").encrypted)
        assertTrue(XlsxV2Requests.fillNeeds(fillOptions("password" to "p"), "ods", "xlsx").encrypted)
        // The output keeps the template password unless outputPassword says otherwise. zh-CN: 未给 outputPassword 时输出沿用模板密码.
        assertTrue(XlsxV2Requests.fillNeeds(fillOptions("password" to "p"), "xlsx", "ods").encrypted)
        assertFalse(XlsxV2Requests.fillNeeds(fillOptions("password" to "p", "outputPassword" to ""), "xlsx", "ods").encrypted)
        val needs = XlsxV2Requests.fillNeeds(fillOptions(), "ods", "xlsx")
        assertEquals(XlsxOps.FILL, needs.op)
        assertEquals(setOf("ods"), needs.reads)
        assertEquals(setOf("xlsx"), needs.writes)
    }

    // ------------------------------------------------------------------ renderImage

    @Test
    fun renderingAFileTakesSheetPasswordAndLayout() {
        val render = XlsxV2Requests.render(
            renderOptions("sheet" to "Data", "password" to "p", "range" to "A1:C3", "scale" to 2, "headers" to true, "gridLines" to false, "background" to "#FFFFFF", "quality" to 80),
            XlsxV2Requests.RenderSource.FILE,
            "/sdcard/out/table.jpg",
        )
        val request = render.request
        assertEquals("Data", request[XlsxContract.KEY_SHEET])
        assertEquals("p", request[XlsxContract.KEY_PASSWORD])
        assertEquals(true, request[XlsxContract.KEY_HEADINGS])
        assertEquals(false, request[XlsxContract.KEY_GRID_LINES])
        assertEquals("#FFFFFF", request[XlsxContract.KEY_BACKGROUND])
        assertEquals(80, request[XlsxContract.KEY_QUALITY])
        assertEquals("table.jpg", request[XlsxContract.KEY_OUTPUT_NAME])
        assertEquals("jpg", render.imageFormat)
        assertFalse(render.paged)
        assertNull(request[XlsxContract.KEY_PAGES])

        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("title" to "T"), XlsxV2Requests.RenderSource.FILE, "a.png") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("scale" to 8), XlsxV2Requests.RenderSource.FILE, "a.png") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("background" to "white"), XlsxV2Requests.RenderSource.FILE, "a.png") })
    }

    @Test
    fun renderingRowsTakesTitleColumnsAndHeader() {
        val render = XlsxV2Requests.render(renderOptions("title" to "Sales", "header" to true, "columns" to listOf("A", 3)), XlsxV2Requests.RenderSource.ROWS, null)
        val request = render.request
        assertEquals(XlsxContract.SOURCE_ROWS, request[XlsxContract.KEY_SOURCE_KIND])
        assertEquals("Sales", request[XlsxContract.KEY_TITLE])
        assertEquals(true, request[XlsxContract.KEY_HEADER])
        assertTrue(request[XlsxContract.KEY_COLUMNS] is IntArray)
        assertNull(request[XlsxContract.KEY_OUTPUT_NAME])
        assertEquals("png", render.imageFormat)

        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("sheet" to 1), XlsxV2Requests.RenderSource.ROWS, null) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("password" to "p"), XlsxV2Requests.RenderSource.ROWS, "a.png") })
    }

    @Test
    fun theImageFormatComesFromTheOptionOrTheExtension() {
        fun format(output: String?, vararg pairs: Pair<String, Any?>) = XlsxV2Requests.imageFormat(renderOptions(*pairs), output)
        assertEquals("png", format(null))
        assertEquals("png", format("out"))
        assertEquals("jpg", format("out.JPEG"))
        assertEquals("webp", format("out.webp"))
        assertEquals("jpg", format("out.png", "format" to "jpeg"))
        assertEquals("png", format(null, "format" to "png"))
        assertEquals(XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { format("out.bmp") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { format("out.png", "format" to "gif") })
        // An Image is decoded from png only. zh-CN: Image 只从 png 解码.
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { format(null, "format" to "jpg") })
    }

    @Test
    fun pagesNeedAnOutputPath() {
        val paged = XlsxV2Requests.render(renderOptions("pages" to linkedMapOf("maxRows" to 40, "repeatRows" to 1)), XlsxV2Requests.RenderSource.WORKBOOK, "/sdcard/out/sheet.png")
        assertTrue(paged.paged)
        assertEquals(true, paged.request[XlsxContract.KEY_PAGES])
        assertEquals(40, paged.request[XlsxContract.KEY_MAX_ROWS])
        assertEquals(1, paged.request[XlsxContract.KEY_REPEAT_ROWS])
        assertTrue(XlsxV2Requests.render(renderOptions("pages" to true), XlsxV2Requests.RenderSource.WORKBOOK, "a.png").paged)
        assertFalse(XlsxV2Requests.render(renderOptions("pages" to false), XlsxV2Requests.RenderSource.WORKBOOK, "a.png").paged)

        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("pages" to true), XlsxV2Requests.RenderSource.WORKBOOK, null) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("pages" to linkedMapOf("rows" to 4)), XlsxV2Requests.RenderSource.WORKBOOK, "a.png") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.render(renderOptions("pages" to "all"), XlsxV2Requests.RenderSource.WORKBOOK, "a.png") })
    }

    @Test
    fun renderResultsDescribeOneImageOrEveryPage() {
        val answer = linkedMapOf(
            "format" to "png",
            "pages" to listOf(
                linkedMapOf("index" to 1, "range" to "A1:D40", "width" to 800, "height" to 1200, "sizeBytes" to 5000),
                linkedMapOf("index" to 2, "range" to "A41:D60", "width" to 800, "height" to 600, "sizeBytes" to 3000),
            ),
            "warnings" to listOf("clipped"),
        )
        val single = XlsxV2Requests.renderResult(answer, listOf("/out/a.png"), paged = false)
        assertEquals(listOf("path", "format", "range", "width", "height", "sizeBytes", "warnings"), single.keys.toList())
        assertEquals("/out/a.png", single["path"])
        assertEquals("A1:D40", single["range"])
        assertEquals(listOf("clipped"), single["warnings"])

        val pages = XlsxV2Requests.renderResult(answer, listOf("/out/a-1.png", "/out/a-2.png"), paged = true)
        assertEquals(listOf("/out/a-1.png", "/out/a-2.png"), pages["paths"])
        val second = (pages["pages"] as List<*>)[1] as Map<*, *>
        assertEquals(2, second["index"])
        assertEquals("/out/a-2.png", second["path"])
        assertEquals(600, second["height"])

        assertEquals(emptyList<Any?>(), XlsxV2Requests.renderResult(null, emptyList(), paged = false)["warnings"])
    }

    @Test
    fun aRenderPlanNamesEveryPage() {
        assertEquals(listOf("a-1.png", "a-2.png"), XlsxV2Requests.planNames(listOf(linkedMapOf("name" to "a-1.png"), linkedMapOf("name" to "a-2.png"))))
        assertEquals(emptyList<String>(), XlsxV2Requests.planNames(null))
        assertEquals(XlsxErrorCodes.INTERNAL, codeOf { XlsxV2Requests.planNames(listOf(linkedMapOf("name" to "a-1.png"), linkedMapOf("range" to "A1"))) })
    }

    @Test
    fun rowsTravelAsOneJsonArray() {
        val chunks = listOf(
            RowChunk(0, 1, 2, "[[1,2],[3,4]]".toByteArray()),
            RowChunk(1, 3, 0, "[]".toByteArray()),
            RowChunk(2, 3, 1, """ [["a"]] """.toByteArray()),
        )
        assertEquals("""[[1,2],[3,4],["a"]]""", String(XlsxV2Operations.rowsDocument(chunks)))
        assertEquals("[]", String(XlsxV2Operations.rowsDocument(emptyList())))
        assertEquals(XlsxErrorCodes.INTERNAL, codeOf { XlsxV2Operations.rowsDocument(listOf(RowChunk(0, 1, 1, "{}".toByteArray()))) })
    }

    // ------------------------------------------------------------------ charts

    @Test
    fun aChartSpecIsCheckedForItsShape() {
        val json = XlsxV2Requests.chart(
            linkedMapOf(
                "type" to "column",
                "title" to "Sales",
                "categories" to "A2:A5",
                "series" to listOf(linkedMapOf("name" to "2026", "values" to "B2:B5", "color" to "#4472C4")),
                "anchor" to linkedMapOf("from" to "E2", "width" to 480, "height" to 288),
                "stacked" to "percent",
                "legend" to false,
                "axes" to linkedMapOf("y" to linkedMapOf("title" to "Qty", "min" to 0)),
            ),
            "addChart spec",
        )
        val spec = XlsxValues.parse(json) as Map<*, *>
        assertEquals("column", spec["type"])
        assertEquals("percent", spec["stacked"])
        assertEquals(false, spec["legend"])
        assertEquals("B2:B5", ((spec["series"] as List<*>)[0] as Map<*, *>)["values"])

        fun code(vararg pairs: Pair<String, Any?>, partial: Boolean = false) = codeOf { XlsxV2Requests.chart(linkedMapOf(*pairs), "spec", partial) }
        val series = listOf(linkedMapOf("values" to "B2:B5"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("series" to series))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "radar3d", "series" to series))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line", "series" to emptyList<Any?>()))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line", "series" to List(XlsxContract.MAX_CHART_SERIES + 1) { linkedMapOf("values" to "B1") }))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line", "series" to listOf(linkedMapOf("values" to "B1", "color" to "red"))))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line", "series" to series, "colour" to "#000000"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line", "series" to series, "stacked" to "full"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, code("type" to "line", "series" to series, "legend" to "middle"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.chart("column", "spec") })
    }

    @Test
    fun anUpdateCarriesOnlyTheChangedKeys() {
        val spec = XlsxValues.parse(XlsxV2Requests.chart(linkedMapOf("title" to "New"), "updateChart spec", partial = true)) as Map<*, *>
        assertEquals(setOf("title"), spec.keys)
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxV2Requests.chart(linkedMapOf("type" to "pie3d"), "updateChart spec", partial = true) })
        assertEquals(linkedMapOf("index" to 2, "name" to "Chart 2"), XlsxV2Requests.chartAnswer(2, "Chart 2"))
    }
}
