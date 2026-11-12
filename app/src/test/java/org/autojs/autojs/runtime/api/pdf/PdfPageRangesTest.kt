package org.autojs.autojs.runtime.api.pdf

import com.google.gson.JsonParser
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Page ranges of the `pdf` script API (3-Paper PDF roadmap P1.3, E1 "page ranges").
 * zh-CN: `pdf` 脚本 API 的页码范围 (3-Paper PDF 路线图 P1.3, E1 "页码范围").
 */
class PdfPageRangesTest {

    @Test
    fun stringsLoseTheirBlanksAndKeepTheirShape() {
        assertEquals("1-3,5,8-", of("\" 1 - 3 , 5,8- \""))
        assertEquals("2,1", of("\"2,1\""))
        assertEquals("4-4", PdfPageRanges.normalize("4-4", "pages"))
    }

    @Test
    fun numbersAndArraysBecomeCompactStrings() {
        assertEquals("7", of("7"))
        assertEquals("1-3,5", of("[1, 2, 3, 5]"))
        assertEquals("3,2,1", of("[3, 2, 1]"))
        // An array with a range string is sent as written. zh-CN: 含范围字符串的数组按原样发送.
        assertEquals("1,4-6,9", of("""[1, "4-6", 9]"""))
        assertEquals("1-3,5", PdfPageRanges.compact("1,2,3,5"))
        assertEquals("2147483646-2147483647", PdfPageRanges.compact("2147483646,2147483647"))
    }

    @Test
    fun absentNullAndUndefinedAreNoRange() {
        assertNull(PdfPageRanges.of(null, "pages"))
        assertNull(of("null"))
    }

    @Test
    fun malformedRangesAreInvalidArguments() {
        invalid("'pages' must not be empty") { of("\"  \"") }
        invalid("'pages' must not be empty") { of("[]") }
        invalid("'pages' counts pages from 1") { of("\"0-2\"") }
        invalid("'pages' must be 1 to") { of("0") }
        invalid("'pages' must be an integer") { of("2.5") }
        invalid("whose end is before its start") { of("\"5-2\"") }
        invalid("is not a page range") { of("\"1..3\"") }
        invalid("is not a page range") { of("\"-3\"") }
        invalid("'pages[1]' must be a page number or a page range") { of("""[1, true]""") }
        invalid("'pages' must be a page range string") { of("""{ "from": 1 }""") }
    }

    @Test
    fun expandWalksTheSelectedPagesInOrderOnce() {
        assertEquals(listOf(1, 2, 3, 4), PdfPageRanges.expand(null, 4))
        assertEquals(listOf(1, 2, 3, 5), PdfPageRanges.expand("5,1-3,2", 6))
        assertEquals(listOf(4, 5, 6), PdfPageRanges.expand("4-", 6))
        assertEquals(emptyList<Int>(), PdfPageRanges.expand(null, 0))
        val error = try {
            PdfPageRanges.expand("2-9", 4)
            fail("a page above the count was accepted")
            return
        } catch (e: PdfPluginException) {
            e
        }
        assertEquals(PdfErrorCodes.PAGE_OUT_OF_RANGE, error.code)
        assertEquals("page range 2-9 is outside 1..4", error.error.message)
    }

    private fun of(json: String): String? = PdfPageRanges.of(JsonParser.parseString(json), "pages")

    private fun invalid(expected: String, block: () -> Unit) {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, PdfErrorCodes.INVALID_ARGUMENT, e.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return
        }
        fail("expected INVALID_ARGUMENT containing '$expected'")
    }
}
