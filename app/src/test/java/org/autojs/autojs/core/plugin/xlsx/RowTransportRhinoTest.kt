package org.autojs.autojs.core.plugin.xlsx

import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Callable
import org.mozilla.javascript.ConsString
import org.mozilla.javascript.Context
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

/**
 * The row chunk codec with Rhino values (3-Tally Sheet roadmap P1.2, D31): decoded rows are script arrays, objects and `Date`s,
 * index-like keys are reachable as numbers, and encoding follows `JSON.stringify` for `undefined`, functions, holes and strings
 * built at run time ([ConsString], issue #587).
 * zh-CN: 使用 Rhino 值的行块编解码 (3-Tally Sheet 路线图 P1.2, D31): 解码得到脚本数组, 对象与 `Date`, 下标形式的键可按数字访问, 编码对 `undefined`, 函数,
 * 空位与运行时拼接的字符串 ([ConsString], issue #587) 遵循 `JSON.stringify`.
 */
class RowTransportRhinoTest {

    private lateinit var context: Context
    private lateinit var scope: VarScope

    private val d = XlsxContract.FIELD_DATE

    @Before
    fun enterContext() {
        context = Context.enter()
        scope = context.initStandardObjects()
    }

    @After
    fun exitContext() {
        Context.exit()
    }

    private fun js(source: String): Any? = context.evaluateString(scope, source, "xlsx", 1, null)

    private fun holds(rows: Any, predicate: String): Boolean {
        val function = js("(function (rows) { return $predicate; })") as Callable
        return function.call(context, scope, Undefined.SCRIPTABLE_UNDEFINED, arrayOf(rows)) == true
    }

    private fun json(row: Any?, index: Int = 0) = String(RowTransport.encodeRow(row, index), StandardCharsets.UTF_8)

    private fun decode(chunk: String): DecodedRows =
        RowTransport.decode(ByteArrayInputStream(chunk.toByteArray(StandardCharsets.UTF_8)), RhinoRowValues(context, scope))

    @Test
    fun decodedRowsAreScriptValues() {
        val decoded = decode("""[[1,"a",{"$d":1700000000000},null,[2,true]],{"2024":"y","name":"n","when":{"$d":0}}]""")
        assertEquals(2, decoded.rowCount)
        listOf(
            "Array.isArray(rows) && rows.length === 2",
            "Array.isArray(rows[0]) && rows[0].length === 5",
            "rows[0][0] === 1 && rows[0][1] === 'a' && rows[0][3] === null",
            "rows[0][2] instanceof Date && rows[0][2].getTime() === 1700000000000",
            "Array.isArray(rows[0][4]) && rows[0][4][0] === 2 && rows[0][4][1] === true",
            "rows[1][2024] === 'y' && rows[1]['2024'] === 'y' && rows[1].name === 'n'",
            "rows[1].when instanceof Date && rows[1].when.getTime() === 0",
            "Object.prototype.toString.call(rows[1]) === '[object Object]'",
            "Object.keys(rows[1]).join() === '2024,name,when'",
        ).forEach { predicate -> assertTrue(predicate, holds(decoded.rows, predicate)) }
    }

    @Test
    fun scriptRowsEncodeLikeJsonStringify() {
        val row = js(
            "var s = 'a'; for (var i = 0; i < 3; i++) s += i;" +
                "[1, s, new Date(1700000000000), undefined, function () {}, null, [1, , 3], {x: 1, y: undefined, f: function () {}, t: s}, {5: 'five'}]",
        )
        assertEquals(
            """[1,"a012",{"$d":1700000000000},null,null,null,[1,null,3],{"x":1,"t":"a012"},{"5":"five"}]""",
            json(row),
        )
        assertEquals("""{"name":"ab","list":["cd"]}""", json(mapOf("name" to ConsString("a", "b"), "list" to listOf(ConsString("c", "d")))))
    }

    @Test
    fun decodedScriptRowsEncodeBackToTheSameChunk() {
        val chunk = """[[1,"a",{"$d":1700000000000},null,{"v":{"$d":0},"f":"=A1"}],{"2":true,"name":"n"}]"""
        val decoded = decode(chunk)
        val rows = RowChunker(RowChunker.rowsOf(decoded.rows)).asSequence().toList()
        assertEquals(1, rows.size)
        val again = String(rows[0].bytes, StandardCharsets.UTF_8)
        assertEquals(chunk, again)
    }

    @Test
    fun invalidScriptValuesAreRefused() {
        fun refused(source: String): String = try {
            RowChunker(RowChunker.rowsOf(js(source))).asSequence().toList()
            fail("$source should be refused")
            ""
        } catch (e: XlsxPluginException) {
            assertEquals(e.error.message, XlsxErrorCodes.INVALID_ARGUMENT, e.code)
            e.error.message
        }
        assertEquals("rows[0][0] is an invalid Date", refused("[[new Date(NaN)]]"))
        assertEquals("rows[1] is null, not an array or an object", refused("[[1], , [2]]"))
        assertEquals("rows[0] is a Date, not an array or an object", refused("[new Date(0)]"))
        assertEquals("rows[0].n is NaN; NaN and infinite numbers cannot be written", refused("[{n: 0 / 0}]"))
        assertEquals("rows[0][\"a-b\"] is Infinity; NaN and infinite numbers cannot be written", refused("[{'a-b': 1 / 0}]"))
        assertTrue(refused("var loop = []; loop.push(loop); [loop]").endsWith("(a value that contains itself?)"))
        try {
            RowChunker.rowsOf(js("({length: 1, 0: [1]})"))
            fail("an array-like object is not an array of rows")
        } catch (e: XlsxPluginException) {
            assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, e.code)
        }
    }
}
