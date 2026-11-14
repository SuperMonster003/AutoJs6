package org.autojs.autojs.runtime.api.xlsx

import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.Date

/**
 * The engine-neutral argument layer of the `xlsx` module (3-Tally Sheet roadmap P1.3): 1-based rows and columns and A1 ranges
 * (D34), option objects and their serialization into contract requests, default output paths, and the JSON of plain values
 * with dates (`{"$d": epochMillis}`).
 * zh-CN: `xlsx` 模块与引擎无关的参数层 (3-Tally Sheet 路线图 P1.3): 1 基行列号与 A1 范围 (D34), 选项对象及其到契约请求的序列化, 默认输出路径, 以及带日期的
 * 普通值 JSON (`{"$d": epochMillis}`).
 */
class XlsxScriptArgumentsTest {

    private fun codeOf(block: () -> Unit): String {
        try {
            block()
        } catch (e: XlsxPluginException) {
            return e.error.code
        }
        fail("expected an XlsxPluginException")
        throw AssertionError()
    }

    private fun messageOf(block: () -> Unit): String {
        try {
            block()
        } catch (e: XlsxPluginException) {
            return e.error.message
        }
        fail("expected an XlsxPluginException")
        throw AssertionError()
    }

    private fun options(method: String, allowed: Set<String>, vararg pairs: Pair<String, Any?>) = XlsxOptions.of(linkedMapOf(*pairs), method, allowed)

    // ------------------------------------------------------------------ rows, columns and ranges (D34)

    @Test
    fun columnLettersAndNumbersAreOneBased() {
        assertEquals("A", XlsxRanges.columnLetters(1))
        assertEquals("Z", XlsxRanges.columnLetters(26))
        assertEquals("AA", XlsxRanges.columnLetters(27))
        assertEquals("AZ", XlsxRanges.columnLetters(52))
        assertEquals("XFD", XlsxRanges.columnLetters(XlsxContract.MAX_COLUMNS_XLSX))
        assertEquals(1, XlsxRanges.columnNumber("a"))
        assertEquals(28, XlsxRanges.columnNumber("AB"))
        assertEquals(XlsxContract.MAX_COLUMNS_XLSX, XlsxRanges.columnNumber("xfd"))
        for (column in listOf(1, 2, 25, 26, 27, 702, 703, 16384)) assertEquals(column, XlsxRanges.columnNumber(XlsxRanges.columnLetters(column)))
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.columnLetters(0) })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.columnLetters(XlsxContract.MAX_COLUMNS_XLSX + 1) })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.columnNumber("XFE") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.columnNumber("A1") })
    }

    @Test
    fun columnsAreGivenAsNumbersOrLetters() {
        assertEquals("C", XlsxRanges.column(3, "col"))
        assertEquals("C", XlsxRanges.column(3.0, "col"))
        assertEquals("C", XlsxRanges.column(" c ", "col"))
        assertEquals("C", XlsxRanges.column("\$C", "col"))
        assertEquals(3, XlsxRanges.columnIndex("C", "col"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.column(0, "col") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.column(1.5, "col") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.column(true, "col") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.column("C3", "col") })
        assertTrue(messageOf { XlsxRanges.column(null, "sheet.getCell col") }.contains("'sheet.getCell col'"))
    }

    @Test
    fun rowsAreOneBasedAndBounded() {
        assertEquals(1, XlsxRanges.row(1, "row"))
        assertEquals(XlsxContract.MAX_ROWS_XLSX, XlsxRanges.row(XlsxContract.MAX_ROWS_XLSX, "row"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.row(0, "row") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.row(XlsxContract.MAX_ROWS_XLSX + 1, "row") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.row("3", "row") })
        assertEquals("B4", XlsxRanges.cellRef(4, 2))
    }

    @Test
    fun cellReferencesAreNormalized() {
        assertEquals("B4", XlsxRanges.ref("b4", "ref"))
        assertEquals("B4", XlsxRanges.ref(" \$B\$4 ", "ref"))
        assertEquals("XFD1048576", XlsxRanges.ref("xfd1048576", "ref"))
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.ref("B", "ref") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.ref("A1:B2", "ref") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.ref(4, "ref") })
    }

    @Test
    fun rangesTakeEveryA1FormAndAreReordered() {
        assertEquals("A1", XlsxRanges.range("a1", "range"))
        assertEquals("A1:D20", XlsxRanges.range("A1:D20", "range"))
        assertEquals("A1:D20", XlsxRanges.range("d20:a1", "range"))
        assertEquals("A2:C5", XlsxRanges.range("C2:A5", "range"))
        assertEquals("B2:C3", XlsxRanges.range("\$B\$2:\$C\$3", "range"))
        assertEquals("B:B", XlsxRanges.range("b:b", "range"))
        assertEquals("B:D", XlsxRanges.range("D:B", "range"))
        assertEquals("3:3", XlsxRanges.range("3:3", "range"))
        assertEquals("3:7", XlsxRanges.range("7:3", "range"))
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.range("A1:C", "range") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.range("A:3", "range") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.range("A1:B2:C3", "range") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.range("A1:", "range") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.range("XFE1:XFE2", "range") })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRanges.range("hello", "range") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRanges.range(12, "range") })
        assertTrue(messageOf { XlsxRanges.range("A1:C", "read options.range") }.contains("'read options.range'"))
    }

    @Test
    fun blocksCoverTheWrittenRows() {
        assertEquals("A2:B4", XlsxRanges.block(2, 3, 2))
        assertEquals("A1:A1", XlsxRanges.block(1, 1, 1))
        assertNull(XlsxRanges.block(1, 0, 3))
        assertNull(XlsxRanges.block(1, 3, 0))
    }

    // ------------------------------------------------------------------ options and their serialization

    @Test
    fun optionsRefuseUnknownKeysAndNonObjects() {
        assertTrue(XlsxOptions.of(null, "read", XlsxRequests.READ_KEYS).keys.isEmpty())
        val unknown = messageOf { options("read", XlsxRequests.READ_KEYS, "sheet" to "A", "colour" to 1, "size" to 2) }
        assertTrue(unknown, unknown.startsWith("read does not know the options 'colour', 'size'; known: "))
        assertTrue(unknown, unknown.contains("blankRows"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { options("read", XlsxRequests.READ_KEYS, "colour" to 1) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxOptions.of("A1", "read", XlsxRequests.READ_KEYS) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxOptions.of(listOf(1), "read", XlsxRequests.READ_KEYS) })
        assertTrue(XlsxOptions.of(emptyMap<String, Any?>(), "sniff", XlsxRequests.SNIFF_KEYS).keys.isEmpty())
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { options("sniff", XlsxRequests.SNIFF_KEYS, "x" to 1) })
    }

    @Test
    fun typedOptionsNameTheOptionWhenRefused() {
        val o = options("read", XlsxRequests.READ_KEYS, "header" to "yes", "limit" to -1, "sheet" to null)
        assertFalse(o.has("sheet"))
        assertTrue(o.has("header"))
        assertEquals("'read options.header' must be a boolean, got a string", messageOf { o.boolean("header") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { o.integer("limit", 0) })
        assertTrue(messageOf { o.integer("limit", 0) }.contains("'read options.limit'"))
        assertNull(o.string("sheet"))
        assertEquals(setOf("sheet", "limit"), o.without("header").keys)
    }

    @Test
    fun readOptionsBecomeAReadRowsRequest() {
        val o = options("read", XlsxRequests.READ_KEYS, "range" to "d20:a1", "from" to 2.0, "to" to 9, "header" to true, "cells" to false, "trim" to true, "limit" to 0)
        val request = XlsxRequests.rows(o, "Orders")
        assertEquals(
            linkedMapOf<String, Any>(
                XlsxContract.KEY_SHEET to "Orders", XlsxContract.KEY_RANGE to "A1:D20", XlsxContract.KEY_FROM to 2, XlsxContract.KEY_TO to 9,
                XlsxContract.KEY_HEADER to true, XlsxContract.KEY_CELLS to false, XlsxContract.KEY_TRIM to true, XlsxContract.KEY_LIMIT to 0,
            ),
            request.values,
        )
        assertEquals(3, XlsxRequests.rows(XlsxOptions.of(null, "read", XlsxRequests.READ_KEYS), 3)[XlsxContract.KEY_SHEET_INDEX])
        assertEquals(XlsxContract.ROW_CHUNK_ROWS, XlsxRequests.rows(XlsxOptions.of(null, "eachRow", XlsxRequests.EACH_ROW_KEYS), null, batch = true)[XlsxContract.KEY_BATCH])
        assertEquals(50, XlsxRequests.rows(options("eachRow", XlsxRequests.EACH_ROW_KEYS, "batch" to 50), null, batch = true)[XlsxContract.KEY_BATCH])
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.rows(options("eachRow", XlsxRequests.EACH_ROW_KEYS, "batch" to XlsxContract.ROW_CHUNK_ROWS + 1), null, batch = true) })
        assertEquals(XlsxErrorCodes.RANGE_INVALID, codeOf { XlsxRequests.rows(options("read", XlsxRequests.READ_KEYS, "from" to 5, "to" to 4), null) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.rows(XlsxOptions.of(null, "read", XlsxRequests.READ_KEYS), 0) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.rows(XlsxOptions.of(null, "read", XlsxRequests.READ_KEYS), true) })
    }

    @Test
    fun openOptionsCarryTheSourceKeys() {
        val o = options("open", XlsxRequests.OPEN_KEYS, "format" to "CSV", "encoding" to "GBK", "delimiter" to ";", "mode" to "stream")
        val request = XlsxRequests.open(o, "data.txt")
        assertEquals("data.txt", request[XlsxContract.KEY_DISPLAY_NAME])
        assertEquals("csv", request[XlsxContract.KEY_SOURCE_FORMAT])
        assertEquals("GBK", request[XlsxContract.KEY_ENCODING])
        assertEquals(";", request[XlsxContract.KEY_DELIMITER])
        assertEquals("stream", request[XlsxContract.KEY_MODE])
        assertFalse(request.values.containsKey(XlsxContract.KEY_PASSWORD))
        assertEquals(XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { XlsxRequests.open(options("open", XlsxRequests.OPEN_KEYS, "format" to "pdf"), null) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.open(options("open", XlsxRequests.OPEN_KEYS, "mode" to "fast"), null) })
    }

    @Test
    fun writeHeadersAreFlagsOrNames() {
        val flagged = XlsxRequests.writeRows(options("write", XlsxRequests.WRITE_KEYS, "header" to false, "dateFormat" to "yyyy-mm-dd", "formulas" to true), "S", 1)
        assertEquals(false, flagged[XlsxContract.KEY_HEADER])
        assertEquals(1, flagged[XlsxContract.KEY_ROW_START])
        assertEquals("yyyy-mm-dd", flagged[XlsxContract.KEY_DATE_FORMAT])
        assertEquals(true, flagged[XlsxContract.KEY_FORMULAS])
        val named = XlsxRequests.writeRows(options("write", XlsxRequests.WRITE_KEYS, "header" to listOf("id", "value")), null, 3)
        assertArrayEquals(arrayOf("id", "value"), named[XlsxContract.KEY_HEADER_NAMES] as Array<*>)
        assertEquals(true, named[XlsxContract.KEY_HEADER])
        assertFalse(XlsxRequests.writeRows(options("write", XlsxRequests.WRITE_KEYS, "header" to listOf("id")), null, 3, header = false).values.containsKey(XlsxContract.KEY_HEADER_NAMES))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.writeRows(options("write", XlsxRequests.WRITE_KEYS, "header" to emptyList<String>()), null, 1) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.writeRows(options("write", XlsxRequests.WRITE_KEYS, "header" to "id"), null, 1) })
    }

    @Test
    fun writerSheetHeaderFalseWritesNoHeaderRow() {
        val bare = XlsxRequests.writerSheet("S", options("addSheet", XlsxRequests.WRITER_SHEET_KEYS, "header" to false))
        assertEquals(false, bare[XlsxContract.KEY_HEADER])
        assertFalse(bare.values.containsKey(XlsxContract.KEY_HEADER_NAMES))
        assertEquals(listOf(XlsxContract.KEY_NAME, XlsxContract.KEY_HEADER), bare.values.keys.toList())

        val kept = XlsxRequests.writerSheet("S", options("addSheet", XlsxRequests.WRITER_SHEET_KEYS, "header" to true))
        assertEquals(listOf(XlsxContract.KEY_NAME), kept.values.keys.toList())
        assertEquals(listOf(XlsxContract.KEY_NAME), XlsxRequests.writerSheet("S", options("addSheet", XlsxRequests.WRITER_SHEET_KEYS)).values.keys.toList())

        val named = XlsxRequests.writerSheet("S", options("createWriter", XlsxRequests.WRITER_KEYS, "header" to listOf("id", "name"), "columnWidths" to "auto"))
        assertArrayEquals(arrayOf("id", "name"), named[XlsxContract.KEY_HEADER_NAMES] as Array<*>)
        assertFalse(named.values.containsKey(XlsxContract.KEY_HEADER))
        assertEquals("{\"A\":\"auto\",\"B\":\"auto\"}", named[XlsxContract.KEY_COLUMN_WIDTHS])

        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.writerSheet("S", options("addSheet", XlsxRequests.WRITER_SHEET_KEYS, "header" to false, "columnWidths" to "auto")) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.writerSheet("S", options("addSheet", XlsxRequests.WRITER_SHEET_KEYS, "header" to emptyList<String>())) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.writerSheet("S", options("addSheet", XlsxRequests.WRITER_SHEET_KEYS, "header" to "id")) })
    }

    @Test
    fun stylesAreSpecsOrIds() {
        val spec = XlsxRequest().also { XlsxRequests.putStyle(it, linkedMapOf("font" to linkedMapOf("bold" to true), "fill" to "#DDEBF7"), "style") }
        assertEquals("{\"font\":{\"bold\":true},\"fill\":\"#DDEBF7\"}", spec[XlsxContract.KEY_STYLE])
        val id = XlsxRequest().also { XlsxRequests.putStyle(it, 4.0, "style") }
        assertEquals(4, id[XlsxContract.KEY_STYLE_ID])
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.putStyle(XlsxRequest(), "bold", "style") })
    }

    // ------------------------------------------------------------------ layout on writeRows (Q22 (b))

    private val layoutContext = setOf(XlsxContract.KEY_FROM, XlsxContract.KEY_HAS_HEADER)

    @Test
    fun layoutOptionsBecomeTheContractJsonOfWriteRows() {
        val layout = XlsxLayout.of(
            options(
                "write", XlsxRequests.WRITE_KEYS,
                "styles" to linkedMapOf(
                    "header" to linkedMapOf("font" to linkedMapOf("bold" to true)),
                    "body" to linkedMapOf("border" to "thin"),
                    "columns" to linkedMapOf("2" to linkedMapOf("numFmt" to "0.00"), "c" to linkedMapOf("align" to "right")),
                ),
                "columnWidths" to listOf(12.0, null, "auto"),
                "rowHeights" to linkedMapOf("1" to 24.0),
                "merges" to "C1:A1",
                "freeze" to 1.0,
                "autoFilter" to true,
            ),
        )
        val request = layout.putInto(XlsxRequest(), 1, true)
        assertEquals(
            "{\"header\":{\"font\":{\"bold\":true}},\"body\":{\"border\":\"thin\"},\"columns\":{\"B\":{\"numFmt\":\"0.00\"},\"C\":{\"align\":\"right\"}}}",
            request[XlsxContract.KEY_STYLES],
        )
        assertEquals("{\"A\":12,\"C\":\"auto\"}", request[XlsxContract.KEY_COLUMN_WIDTHS])
        assertEquals("{\"1\":24}", request[XlsxContract.KEY_ROW_HEIGHTS])
        assertEquals("[\"A1:C1\"]", request[XlsxContract.KEY_MERGES])
        assertEquals("{\"rows\":1,\"cols\":0}", request[XlsxContract.KEY_FREEZE])
        assertEquals(XlsxContract.AUTO_FILTER_USED_RANGE, request[XlsxContract.KEY_AUTO_FILTER])
        assertEquals(1, request[XlsxContract.KEY_FROM])
        assertEquals(true, request[XlsxContract.KEY_HAS_HEADER])
        assertEquals(XlsxContract.WRITE_LAYOUT_KEYS + layoutContext, request.values.keys)

        val auto = XlsxLayout.of(options("write", XlsxRequests.WRITE_KEYS, "columnWidths" to "auto", "autoFilter" to "b2:a1"))
            .putInto(XlsxRequest(), 1, false)
        assertEquals("{\"*\":\"auto\"}", auto[XlsxContract.KEY_COLUMN_WIDTHS])
        assertEquals("A1:B2", auto[XlsxContract.KEY_AUTO_FILTER])
        assertEquals(false, auto[XlsxContract.KEY_HAS_HEADER])
        assertEquals(setOf(XlsxContract.KEY_COLUMN_WIDTHS, XlsxContract.KEY_AUTO_FILTER) + layoutContext, auto.values.keys)

        val none = XlsxLayout.of(options("write", XlsxRequests.WRITE_KEYS, "header" to true))
        assertTrue(none.isEmpty)
        assertTrue(none.putInto(XlsxRequest(), 1, true).values.isEmpty())

        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxLayout.of(options("write", XlsxRequests.WRITE_KEYS, "styles" to linkedMapOf("footer" to linkedMapOf<String, Any>()))) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxLayout.of(options("write", XlsxRequests.WRITE_KEYS, "columnWidths" to listOf(256.0))) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxLayout.of(options("write", XlsxRequests.WRITE_KEYS, "autoFilter" to 1.0)) })
    }

    @Test
    fun layoutTravelsOnlyOnTheLastChunkOfASheet() {
        val rows = (1..5).map { linkedMapOf("id" to it.toDouble(), "name" to "n$it") }
        val chunks = org.autojs.autojs.core.plugin.xlsx.RowChunker(rows.iterator(), maxRows = 2).asSequence().toList()
        assertEquals(3, chunks.size)
        val options = options("write", XlsxRequests.WRITE_KEYS, "autoFilter" to true, "freeze" to 1.0)
        val write = XlsxRowWrite("S", options, chunks, 1, true, null, XlsxLayout.of(options), true)
        assertEquals(3, write.chunks.size)

        val first = write.request(0, 1)
        assertEquals(true, first[XlsxContract.KEY_HEADER])
        assertEquals("S", first[XlsxContract.KEY_SHEET])
        assertTrue((XlsxContract.WRITE_LAYOUT_KEYS + layoutContext).none { first.values.containsKey(it) })

        val middle = write.request(1, 4)
        assertEquals(4, middle[XlsxContract.KEY_ROW_START])
        assertArrayEquals(arrayOf("id", "name"), middle[XlsxContract.KEY_HEADER_NAMES] as Array<*>)
        assertTrue((XlsxContract.WRITE_LAYOUT_KEYS + layoutContext).none { middle.values.containsKey(it) })

        val last = write.request(2, 6)
        assertEquals(XlsxContract.AUTO_FILTER_USED_RANGE, last[XlsxContract.KEY_AUTO_FILTER])
        assertEquals("{\"rows\":1,\"cols\":0}", last[XlsxContract.KEY_FREEZE])
        assertEquals(1, last[XlsxContract.KEY_FROM])
        assertEquals(true, last[XlsxContract.KEY_HAS_HEADER])
        assertArrayEquals(arrayOf("id", "name"), last[XlsxContract.KEY_HEADER_NAMES] as Array<*>)

        val plain = XlsxRowWrite("S", options, chunks, 1, true, null, null, true)
        assertTrue((0..2).all { index -> (XlsxContract.WRITE_LAYOUT_KEYS + layoutContext).none { plain.request(index, 1).values.containsKey(it) } })
    }

    @Test
    fun aWriteWithoutRowsSendsOneEmptyChunkWithTheHeaderAndTheLayout() {
        val options = options("write", XlsxRequests.WRITE_KEYS, "header" to listOf("id", "name"), "styles" to linkedMapOf("header" to linkedMapOf("fill" to "#DDEBF7")))
        val write = XlsxRowWrite("S", options, emptyList(), 1, true, null, XlsxLayout.of(options), true)
        val chunk = write.chunks.single()
        assertEquals(0, chunk.rowCount)
        assertEquals("[]", String(chunk.bytes, Charsets.UTF_8))
        val request = write.request(0, 1)
        assertArrayEquals(arrayOf("id", "name"), request[XlsxContract.KEY_HEADER_NAMES] as Array<*>)
        assertEquals("{\"header\":{\"fill\":\"#DDEBF7\"}}", request[XlsxContract.KEY_STYLES])
        assertEquals(1, request[XlsxContract.KEY_FROM])
        assertEquals(true, request[XlsxContract.KEY_HAS_HEADER])
    }

    @Test
    fun appendTakesTheLayoutOptionsForTheAppendedBlock() {
        val options = options(
            "append", XlsxRequests.APPEND_KEYS,
            "styles" to linkedMapOf("body" to linkedMapOf("fill" to "#FFF2CC")),
            "columnWidths" to listOf(10.0),
            "rowHeights" to linkedMapOf("11" to 20.0),
            "merges" to "A11:B11",
            "freeze" to 1.0,
            "autoFilter" to true,
        )
        val layout = XlsxLayout.of(options)
        assertFalse(layout.isEmpty)
        val rows = (1..3).map { linkedMapOf("id" to it.toDouble(), "name" to "n$it") }
        val chunks = org.autojs.autojs.core.plugin.xlsx.RowChunker(rows.iterator(), maxRows = 2).asSequence().toList()
        assertTrue(XlsxOperations.headerRow(options, chunks))

        val filled = XlsxRowWrite("S", options, chunks, 11, false, arrayOf("id", "name"), layout, false)
        val first = filled.request(0, 11)
        assertFalse(first.values.containsKey(XlsxContract.KEY_HEADER))
        assertTrue((XlsxContract.WRITE_LAYOUT_KEYS + layoutContext).none { first.values.containsKey(it) })
        val last = filled.request(1, 13)
        assertEquals(11, last[XlsxContract.KEY_FROM])
        assertEquals(false, last[XlsxContract.KEY_HAS_HEADER])
        assertEquals("{\"body\":{\"fill\":\"#FFF2CC\"}}", last[XlsxContract.KEY_STYLES])
        assertEquals("{\"11\":20}", last[XlsxContract.KEY_ROW_HEIGHTS])
        assertEquals("[\"A11:B11\"]", last[XlsxContract.KEY_MERGES])
        assertEquals(XlsxContract.AUTO_FILTER_USED_RANGE, last[XlsxContract.KEY_AUTO_FILTER])
        assertArrayEquals(arrayOf("id", "name"), last[XlsxContract.KEY_HEADER_NAMES] as Array<*>)

        val empty = XlsxRowWrite("S", options, chunks, 1, true, null, layout, XlsxOperations.headerRow(options, chunks))
        assertEquals(true, empty.request(0, 1)[XlsxContract.KEY_HEADER])
        val emptyLast = empty.request(1, 4)
        assertEquals(1, emptyLast[XlsxContract.KEY_FROM])
        assertEquals(true, emptyLast[XlsxContract.KEY_HAS_HEADER])

        assertFalse(XlsxOperations.headerRow(options("append", XlsxRequests.APPEND_KEYS, "header" to false), chunks))
        assertTrue(XlsxOperations.headerRow(options("append", XlsxRequests.APPEND_KEYS, "header" to listOf("id")), emptyList()))
        val arrays = org.autojs.autojs.core.plugin.xlsx.RowChunker(listOf(listOf(1.0, "a")).iterator(), maxRows = 2).asSequence().toList()
        assertFalse(XlsxOperations.headerRow(options("append", XlsxRequests.APPEND_KEYS), arrays))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxLayout.of(options("append", XlsxRequests.APPEND_KEYS, "merges" to 3.0)) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { options("append", XlsxRequests.APPEND_KEYS, "style" to linkedMapOf("fill" to "#FFF2CC")) })
    }

    @Test
    fun savePasswordKeepsAnExplicitNull() {
        val removed = XlsxRequests.save(options("save", XlsxRequests.SAVE_KEYS, "password" to null), "xlsx")
        assertTrue(removed.values.containsKey(XlsxContract.KEY_PASSWORD))
        assertTrue(removed.isNull(XlsxContract.KEY_PASSWORD))
        assertNull(removed[XlsxContract.KEY_PASSWORD])
        assertEquals(listOf(XlsxContract.KEY_FORMAT, XlsxContract.KEY_PASSWORD), removed.values.keys.toList())

        val blank = XlsxRequests.save(options("save", XlsxRequests.SAVE_KEYS, "password" to ""), "xlsx")
        assertEquals("", blank[XlsxContract.KEY_PASSWORD])
        assertFalse(blank.isNull(XlsxContract.KEY_PASSWORD))
        assertEquals("s3cret", XlsxRequests.save(options("save", XlsxRequests.SAVE_KEYS, "password" to "s3cret"), null)[XlsxContract.KEY_PASSWORD])

        val kept = XlsxRequests.save(options("save", XlsxRequests.SAVE_KEYS, "evaluate" to true), "xlsx")
        assertFalse(kept.values.containsKey(XlsxContract.KEY_PASSWORD))
        assertFalse(kept.isNull(XlsxContract.KEY_PASSWORD))

        val write = XlsxRequests.save(options("write", XlsxRequests.WRITE_KEYS, "password" to null), "xlsx")
        assertTrue(write.isNull(XlsxContract.KEY_PASSWORD))
        val append = XlsxRequest().put(XlsxContract.KEY_FORMAT, "xlsx").also { XlsxRequests.putSavePassword(it, options("append", XlsxRequests.APPEND_KEYS, "password" to null)) }
        assertTrue(append.isNull(XlsxContract.KEY_PASSWORD))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.save(options("save", XlsxRequests.SAVE_KEYS, "password" to 1.0), "xlsx") })
    }

    @Test
    fun viewerSelectableIsABooleanOrOneOfThreeStrings() {
        fun selectable(value: Any?) = XlsxRequests.viewer(options("view", XlsxRequests.VIEW_KEYS, "selectable" to value), "a.xlsx", rows = false)[XlsxContract.KEY_SELECTABLE]
        assertEquals(true, selectable(true))
        assertEquals(false, selectable(false))
        assertEquals("row", selectable("row"))
        assertEquals("cell", selectable("cell"))
        assertEquals("none", selectable(StringBuilder("none")))
        assertEquals(listOf("row", "cell", "none"), XlsxContract.SELECTABLES.toList())
        assertFalse(XlsxRequests.viewer(options("view", XlsxRequests.VIEW_KEYS), null, rows = true).values.containsKey(XlsxContract.KEY_SELECTABLE))
        assertEquals("'view options.selectable' must be a boolean or one of 'row', 'cell', 'none', got 'column'", messageOf { selectable("column") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { selectable(1.0) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { selectable("Row") })
    }

    @Test
    fun planSplitSendsTheHeaderFlagOnlyWhenGiven() {
        val byRows = linkedMapOf("rows" to 100.0)
        val plain = XlsxRequests.planSplit(options("split", XlsxRequests.SPLIT_KEYS, "by" to byRows))
        assertFalse(plain.values.containsKey(XlsxContract.KEY_HEADER))
        assertEquals(XlsxContract.SPLIT_BY_ROWS, plain[XlsxContract.KEY_BY])
        assertEquals(100, plain[XlsxContract.KEY_COUNT])
        assertEquals(false, XlsxRequests.planSplit(options("split", XlsxRequests.SPLIT_KEYS, "by" to byRows, "header" to false))[XlsxContract.KEY_HEADER])
        assertEquals(true, XlsxRequests.planSplit(options("split", XlsxRequests.SPLIT_KEYS, "by" to linkedMapOf("column" to "C"), "header" to true))[XlsxContract.KEY_HEADER])
        assertEquals(false, XlsxRequests.planSplit(options("split", XlsxRequests.SPLIT_KEYS, "header" to false))[XlsxContract.KEY_HEADER])
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxRequests.planSplit(options("split", XlsxRequests.SPLIT_KEYS, "header" to "no")) })
        assertFalse(XlsxRequests.open(options("split", XlsxRequests.SPLIT_KEYS, "header" to false), "a.xlsx").values.containsKey(XlsxContract.KEY_HEADER))
    }

    @Test
    fun mergeOutputPasswordIsSentAsGivenAndRefusedForATextTarget() {
        val names = listOf("a.xlsx", "b.xlsx")
        fun merge(format: String, vararg pairs: Pair<String, Any?>) = XlsxRequests.merge(options("merge", XlsxRequests.MERGE_KEYS, *pairs), names, format)
        assertFalse(merge("xlsx").values.containsKey(XlsxContract.KEY_OUTPUT_PASSWORD))
        assertFalse(merge("xlsx").isNull(XlsxContract.KEY_OUTPUT_PASSWORD))
        assertEquals("s3cret", merge("xlsx", "outputPassword" to "s3cret")[XlsxContract.KEY_OUTPUT_PASSWORD])
        assertEquals("s3cret", merge("xls", "outputPassword" to "s3cret", "passwords" to listOf("p", null))[XlsxContract.KEY_OUTPUT_PASSWORD])
        val blank = merge("xlsx", "outputPassword" to "")
        assertEquals("", blank[XlsxContract.KEY_OUTPUT_PASSWORD])
        assertFalse(blank.isNull(XlsxContract.KEY_OUTPUT_PASSWORD))
        val removed = merge("xlsm", "outputPassword" to null)
        assertTrue(removed.values.containsKey(XlsxContract.KEY_OUTPUT_PASSWORD))
        assertTrue(removed.isNull(XlsxContract.KEY_OUTPUT_PASSWORD))
        assertTrue(merge("csv", "outputPassword" to null).isNull(XlsxContract.KEY_OUTPUT_PASSWORD))
        assertEquals("", merge("tsv", "outputPassword" to "")[XlsxContract.KEY_OUTPUT_PASSWORD])
        assertEquals("'merge options.outputPassword' is not available for a csv target", messageOf { merge("csv", "outputPassword" to "s3cret") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { merge("tsv", "outputPassword" to "s3cret") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { merge("xlsx", "outputPassword" to 1.0) })
        assertEquals(XlsxContract.KEY_OUTPUT_PASSWORD, merge("xlsx", "header" to false, "outputPassword" to "x").values.keys.last())
    }

    @Test
    fun convertSendsTheSourceEncodingWhenTheFormatsDiffer() {
        // Q92 (a): csv to tsv and text to a workbook travel as `convert`, which carries `sourceEncoding` like `csvRecode`.
        // zh-CN: Q92 (a): csv 转 tsv 与文本转工作簿以 `convert` 发送, 与 `csvRecode` 一样携带 `sourceEncoding`.
        fun convert(format: String, vararg pairs: Pair<String, Any?>) = XlsxRequests.convert(options("convert", XlsxRequests.CONVERT_KEYS, *pairs), "data.csv", format)
        val toTsv = convert("tsv", "sourceEncoding" to "GBK", "encoding" to "UTF-8")
        assertEquals(org.autojs.plugin.xlsx.api.XlsxOps.CONVERT, toTsv[XlsxContract.KEY_OP])
        assertEquals("GBK", toTsv[XlsxContract.KEY_SOURCE_ENCODING])
        assertEquals("UTF-8", toTsv[XlsxContract.KEY_ENCODING])
        assertEquals("Shift_JIS", convert("xlsx", "sourceEncoding" to "Shift_JIS")[XlsxContract.KEY_SOURCE_ENCODING])
        assertFalse(convert("xlsx").values.containsKey(XlsxContract.KEY_SOURCE_ENCODING))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { convert("tsv", "sourceEncoding" to 936.0) })
        val toCsv = XlsxRequests.convert(options("toCsv", XlsxRequests.TO_CSV_KEYS, "sourceEncoding" to "Big5"), "data.tsv", XlsxContract.FORMAT_CSV)
        assertEquals("Big5", toCsv[XlsxContract.KEY_SOURCE_ENCODING])
        val recode = XlsxRequests.csvRecode(options("convert", XlsxRequests.CONVERT_KEYS, "sourceEncoding" to "GBK"), "data.csv")
        assertEquals("GBK", recode[XlsxContract.KEY_SOURCE_ENCODING])
    }

    @Test
    fun requestValuesDropNullsAndKeepOrder() {
        val request = XlsxRequest().put("b", 1).put("a", "x").put("c", null).put("d", arrayOf("p", "q"))
        assertEquals(listOf("b", "a", "d"), request.values.keys.toList())
        request.put("a", null)
        assertEquals(listOf("b", "d"), request.values.keys.toList())
        val copy = request.copy().put("e", true)
        assertFalse(request.values.containsKey("e"))
        assertTrue(copy.values.containsKey("b"))
        val explicit = XlsxRequest().put("a", "x").putNull("p")
        assertEquals(listOf("a", "p"), explicit.values.keys.toList())
        assertTrue(explicit.isNull("p"))
        assertNull(explicit["p"])
        assertTrue(explicit.copy().isNull("p"))
        explicit.put("p", null)
        assertFalse(explicit.values.containsKey("p"))
        try {
            XlsxRequest().put("x", Date())
            fail("a Date is not a request value")
        } catch (_: IllegalArgumentException) {
        }
    }

    // ------------------------------------------------------------------ default outputs

    private fun localDate(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Date = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, hour, minute, second)
    }.time

    @Test
    fun defaultOutputsNameTheSourceTheOperationAndTheLocalTime() {
        val directory = File("/sdcard/Documents/${XlsxOutputPaths.DIRECTORY_NAME}")
        val now = localDate(2026, 11, 12, 8, 9, 10)
        assertEquals("20261112-080910", XlsxOutputPaths.timestamp(now))
        val output = XlsxOutputPaths.defaultOutput(directory, "/sdcard/Download/orders.xlsx", "convert", "csv", now) { false }
        assertEquals(File(directory, "orders-convert-20261112-080910.csv"), output)
        assertEquals("/sdcard/Documents/3-Tally Sheet/orders-convert-20261112-080910.csv", output.path.replace(File.separatorChar, '/'))
        val created = XlsxOutputPaths.defaultOutput(directory, null, "create", "xlsx", now) { false }
        assertEquals("sheet-create-20261112-080910.xlsx", created.name)
        val taken = setOf("orders-dedupe-20261112-080910.xlsx", "orders-dedupe-20261112-080910-2.xlsx")
        assertEquals("orders-dedupe-20261112-080910-3.xlsx", XlsxOutputPaths.defaultOutput(directory, "orders.xlsx", "dedupe", "xlsx", now) { it.name in taken }.name)
        assertEquals("orders-split-20261112-080910", XlsxOutputPaths.defaultDirectory(directory, "a/orders.xls", "split", now) { false }.name)
        assertEquals("orders-split-20261112-080910-2", XlsxOutputPaths.defaultDirectory(directory, "a/orders.xls", "split", now) { it.name == "orders-split-20261112-080910" }.name)
    }

    @Test
    fun formatsFollowTheExtension() {
        assertEquals("xlsx", XlsxOutputPaths.formatOf("/a/b/Report.XLSX"))
        assertEquals("tsv", XlsxOutputPaths.formatOf("x.tsv"))
        assertNull(XlsxOutputPaths.formatOf("x.txt"))
        assertNull(XlsxOutputPaths.formatOf("x"))
        assertEquals("xls", XlsxOutputPaths.format("XLS", "format"))
        assertEquals(XlsxErrorCodes.UNSUPPORTED_FORMAT, codeOf { XlsxOutputPaths.format("pdf", "format") })
        assertEquals("sheet", XlsxOutputPaths.baseName(""))
        assertEquals("a.b", XlsxOutputPaths.baseName("/x/a.b.csv"))
    }

    // ------------------------------------------------------------------ JSON of plain values

    @Test
    fun jsonCarriesDatesAndIntegralNumbers() {
        val date = Date(1_700_000_000_123L)
        assertEquals("{\"at\":{\"\$d\":1700000000123},\"n\":3,\"x\":1.5,\"l\":[true,null,\"s\"]}",
            XlsxValues.json(linkedMapOf("at" to date, "n" to 3.0, "x" to 1.5, "l" to listOf(true, null, "s")), "v"))
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxValues.json(Double.NaN, "v") })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxValues.json(Any(), "v") })
        var deep: Any? = 1
        repeat(40) { deep = listOf(deep) }
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxValues.json(deep, "v") })
    }

    @Test
    fun parsedDocumentsKeepOrderAndNumberKinds() {
        val parsed = XlsxValues.parse("{\"b\":1,\"a\":5000000000,\"c\":1.25,\"d\":2.0,\"e\":[\"x\",null,false],\"\$d\":{\"\$d\":7}}") as Map<*, *>
        assertEquals(listOf("b", "a", "c", "d", "e", "\$d"), parsed.keys.toList())
        assertEquals(1, parsed["b"])
        assertEquals(5_000_000_000L, parsed["a"])
        assertEquals(1.25, parsed["c"])
        assertEquals(2, parsed["d"])
        assertEquals(listOf("x", null, false), parsed["e"])
        assertEquals(mapOf("\$d" to 7), parsed["\$d"])
        assertNull(XlsxValues.parse(null))
        assertEquals(XlsxErrorCodes.INTERNAL, codeOf { XlsxValues.parse("{\"a\":") })
    }
}
