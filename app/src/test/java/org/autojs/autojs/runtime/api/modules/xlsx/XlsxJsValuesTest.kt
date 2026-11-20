package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.core.plugin.xlsx.XlsxError
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import java.io.FileNotFoundException
import java.util.Calendar
import java.util.Date

/**
 * The Rhino side of the `xlsx` module (3-Tally Sheet roadmap P1.3): script arguments as plain values, results as script
 * values, the `Date` round trip in local time (Q7), `onProgress` taken from the options (D47), row arguments kept as given,
 * the argument counts, and failures as `XlsxError` instances (D42) including the `UNSUPPORTED` answers of operations the
 * plugin does not implement yet (`NOT_IMPLEMENTED: <op>`).
 * zh-CN: `xlsx` 模块的 Rhino 侧 (3-Tally Sheet 路线图 P1.3): 脚本参数转为普通值, 结果转为脚本值, 本地时区的 `Date` 往返 (Q7), 从选项中取出 `onProgress`
 * (D47), 行参数保持原样, 参数个数, 以及失败成为 `XlsxError` 实例 (D42), 包括插件尚未实现的操作应答的 `UNSUPPORTED` (`NOT_IMPLEMENTED: <op>`).
 */
class XlsxJsValuesTest {

    private lateinit var context: Context
    private lateinit var scope: VarScope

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

    /** Evaluates [predicate] with [value] bound to `v`. zh-CN: 把 [value] 绑定为 `v` 后计算 [predicate]. */
    private fun holds(value: Any?, predicate: String): Boolean {
        ScriptableObject.putProperty(scope, "v", value)
        return js(predicate) == true
    }

    private fun codeOf(block: () -> Unit): String {
        try {
            block()
        } catch (e: XlsxPluginException) {
            return e.error.code
        }
        fail("expected an XlsxPluginException")
        throw AssertionError()
    }

    // ------------------------------------------------------------------ script values to plain values

    @Test
    fun scriptArgumentsBecomePlainValues() {
        val plain = XlsxJsValues.toPlain(js("({ a: 1, b: 'x' + 'y', c: [1, null, undefined], d: new Date(5), e: { f: true }, u: undefined, g: function () {} })")) as Map<*, *>
        assertEquals(listOf("a", "b", "c", "d", "e", "g"), plain.keys.toList())
        assertEquals(1.0, (plain["a"] as Number).toDouble(), 0.0)
        assertEquals("xy", plain["b"])
        assertEquals(3, (plain["c"] as List<*>).size)
        assertEquals(listOf(null, null), (plain["c"] as List<*>).drop(1))
        assertEquals(Date(5), plain["d"])
        assertEquals(mapOf("f" to true), plain["e"])
        assertTrue(plain["g"] is Function)
        assertNull(XlsxJsValues.toPlain(Undefined.instance))
        assertEquals("s", XlsxJsValues.toPlain(js("'s'")))
    }

    @Test
    fun valuesThatContainThemselvesAreRefused() {
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxJsValues.toPlain(js("var o = {}; o.self = o; o")) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxJsValues.toPlain(js("var a = []; a.push(a); a")) })
    }

    @Test
    fun objectsOfRowsKeepTheirRowsAsGiven() {
        val sheets = XlsxJsValues.toShallowMap(js("({ First: [[1, 2]], 2: [['x']] })")) as Map<*, *>
        assertEquals(setOf("First", "2"), sheets.keys)
        assertTrue(sheets["First"] is NativeArray)
        assertTrue(sheets["2"] is NativeArray)
        assertEquals(listOf(listOf(1.0)), (XlsxJsValues.toShallowMap(js("[[1]]")) as List<*>).map { row -> (row as List<*>).map { (it as Number).toDouble() } })
        assertNull(XlsxJsValues.toShallowMap(null))
    }

    // ------------------------------------------------------------------ plain values to script values

    @Test
    fun resultsBecomeScriptValues() {
        val result = XlsxJsValues.toJs(context, scope, linkedMapOf(
            "rows" to listOf(listOf(1, "a", null), listOf(true)),
            "count" to 7L,
            "big" to 5_000_000_000L,
            "ratio" to 0.5f,
            "names" to arrayOf("x", "y"),
            "none" to Unit,
        ))
        assertTrue(holds(result, "v.rows.length === 2 && v.rows[0][1] === 'a' && v.rows[0][2] === null && v.rows[1][0] === true"))
        assertTrue(holds(result, "v.count === 7 && v.big === 5000000000 && v.ratio === 0.5"))
        assertTrue(holds(result, "Array.isArray(v.names) && v.names.join() === 'x,y' && v.none === null"))
        assertTrue(holds(result, "Object.keys(v).join() === 'rows,count,big,ratio,names,none'"))
        assertNull(XlsxJsValues.toJs(context, scope, null))
    }

    @Test
    fun handlesAreWrappedByTheGivenFunction() {
        val handle = Any()
        val marker = js("({ wrapped: true })")
        assertSame(marker, XlsxJsValues.toJs(context, scope, handle) { if (it === handle) marker else null })
        assertTrue(holds(XlsxJsValues.toJs(context, scope, listOf(handle)) { marker }, "v[0].wrapped === true"))
    }

    @Test
    fun datesRoundTripInLocalTime() {
        val instant = Date(1_700_000_000_123L)
        val script = XlsxJsValues.toJs(context, scope, instant)
        assertTrue(holds(script, "v instanceof Date && v.getTime() === 1700000000123"))
        assertEquals(instant, XlsxJsValues.toPlain(script))
        // A date built from local fields in the script keeps those fields in Java (Q7: local time zone).
        // zh-CN: 脚本中按本地字段构造的日期在 Java 中保持这些字段 (Q7: 本地时区).
        val local = XlsxJsValues.toPlain(js("new Date(2026, 10, 12, 8, 9, 10)")) as Date
        val calendar = Calendar.getInstance().apply { time = local }
        assertEquals(listOf(2026, 10, 12, 8, 9, 10), listOf(Calendar.YEAR, Calendar.MONTH, Calendar.DAY_OF_MONTH, Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND).map(calendar::get))
        assertTrue(holds(XlsxJsValues.toJs(context, scope, local), "v.getFullYear() === 2026 && v.getMonth() === 10 && v.getDate() === 12 && v.getHours() === 8 && v.getMinutes() === 9"))
    }

    // ------------------------------------------------------------------ onProgress (D47)

    @Test
    fun progressIsTakenFromTheLastOptions() {
        val callback = js("(function () {})") as Function
        val options = linkedMapOf<String, Any?>("sheet" to "S", XlsxJsValues.ON_PROGRESS to callback)
        val args = mutableListOf<Any?>("a.xlsx", options)
        assertSame(callback, XlsxJsValues.takeProgress(args))
        assertEquals(mapOf("sheet" to "S"), options)
        assertNull(XlsxJsValues.takeProgress(args))

        val nullish = linkedMapOf<String, Any?>(XlsxJsValues.ON_PROGRESS to null)
        assertNull(XlsxJsValues.takeProgress(mutableListOf("a", nullish)))
        assertTrue(nullish.isEmpty())

        val bad = linkedMapOf<String, Any?>(XlsxJsValues.ON_PROGRESS to 3)
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxJsValues.takeProgress(mutableListOf("a", bad)) })
        assertNull(XlsxJsValues.takeProgress(mutableListOf("a", "b")))
        assertNull(XlsxJsValues.takeProgress(mutableListOf()))
    }

    @Test
    fun rowArgumentsAreNeverReadAsOptions() {
        val callback = js("(function () {})") as Function
        // `writeAll(path, sheets)`: an object of rows whose sheet happens to be named onProgress stays a sheet.
        // zh-CN: `writeAll(path, sheets)`: 恰好有名为 onProgress 的 sheet 的行对象仍然是 sheet.
        val sheets = linkedMapOf<String, Any?>(XlsxJsValues.ON_PROGRESS to callback)
        assertNull(XlsxJsValues.takeProgress(mutableListOf("a.xlsx", sheets), setOf(1)))
        assertTrue(sheets.containsKey(XlsxJsValues.ON_PROGRESS))
    }

    // ------------------------------------------------------------------ arguments

    @Test
    fun argumentCountsAreCheckedAndRowArgumentsKeptAsGiven() {
        val rows = js("[[1, 2], { a: new Date(1) }]")
        val args = XlsxCalls.arguments("write", 2..3, setOf(1), arrayOf("out.xlsx", rows, js("({ sheet: 'S' })")))
        assertEquals("out.xlsx", args[0])
        assertSame(rows, args[1])
        assertEquals(mapOf("sheet" to "S"), args[2])
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxCalls.arguments("write", 2..3, setOf(1), arrayOf("out.xlsx")) })
        assertEquals(XlsxErrorCodes.INVALID_ARGUMENT, codeOf { XlsxCalls.arguments("info", 1..2, emptySet(), arrayOf("a", null, null)) })
        try {
            XlsxCalls.arguments("info", 1..2, emptySet(), emptyArray<Any?>())
            fail()
        } catch (e: XlsxPluginException) {
            assertEquals("info needs at least 1 argument(s), got 0", e.error.message)
        }
        assertNull(XlsxCalls.rows(Undefined.instance))
        assertEquals("a.csv", XlsxCalls.rows(js("'a' + '.csv'")))
        assertSame(rows, XlsxCalls.rows(rows))
    }

    @Test
    fun argumentCountsCarryTheNameAndTheRange() {
        val args = arrayOf<Any?>("a")
        val count = XlsxCalls.count("info", args, 1..2)
        assertEquals("info", count.name)
        assertSame(args, count.args)
        assertEquals(1..2, count.arity)
    }

    // ------------------------------------------------------------------ XlsxError (D42)

    private fun installXlsxError() {
        ScriptableObject.putProperty(scope, "XlsxError", XlsxJsErrors.constructor(context, scope))
    }

    @Test
    fun pluginFailuresBecomeXlsxErrors() {
        installXlsxError()
        val error = XlsxJsErrors.toJs(context, scope, XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED, "NOT_IMPLEMENTED: open"))
        assertTrue(holds(error, "v instanceof XlsxError && v instanceof Error && v.name === 'XlsxError'"))
        assertTrue(holds(error, "v.code === 'UNSUPPORTED' && v.message.indexOf('NOT_IMPLEMENTED: open') >= 0"))
        assertTrue(holds(error, "String(v) === 'XlsxError [UNSUPPORTED]: ' + v.message"))
        assertTrue(holds(error, "v.javaException !== undefined && Object.keys(v).indexOf('javaException') < 0"))
    }

    @Test
    fun theDetailsOfAFailureBecomePropertiesOfTheXlsxError() {
        installXlsxError()
        // Q228 (a): a render beyond the ceilings carries maxScale as a number. zh-CN: 超出上限的渲染以数字带上 maxScale.
        val limit = XlsxPluginException(XlsxError(XlsxErrorCodes.LIMIT_EXCEEDED, "the largest scale that fits is 0.36", maxScale = 0.36))
        assertTrue(holds(XlsxJsErrors.toJs(context, scope, limit), "v.code === 'LIMIT_EXCEEDED' && typeof v.maxScale === 'number' && v.maxScale === 0.36"))
        val formula = XlsxPluginException(XlsxError(XlsxErrorCodes.FORMULA_ERROR, "#DIV/0!", cause = "ArithmeticException", sheet = "Data", ref = "B2"))
        assertTrue(holds(XlsxJsErrors.toJs(context, scope, formula), "v.cause === 'ArithmeticException' && v.sheet === 'Data' && v.ref === 'B2' && !('maxScale' in v)"))
    }

    @Test
    fun plainExceptionsAreMappedToCodes() {
        installXlsxError()
        val missing = XlsxJsErrors.toJs(context, scope, FileNotFoundException("/sdcard/none.xlsx"))
        assertTrue(holds(missing, "v instanceof XlsxError && typeof v.code === 'string' && v.code !== ''"))
        val invalid = XlsxJsErrors.toJs(context, scope, XlsxErrorMapper.failure(XlsxErrorCodes.RANGE_INVALID, "bad range"))
        assertTrue(holds(invalid, "v.code === 'RANGE_INVALID' && v.message === 'bad range'"))
    }

    @Test
    fun theConstructorWorksWithAndWithoutNew() {
        installXlsxError()
        assertTrue(js("var e = XlsxError('m'); e instanceof XlsxError && e.code === 'INTERNAL' && e.message === 'm'") == true)
        assertTrue(js("var f = new XlsxError('n', 'IO_ERROR'); f.code === 'IO_ERROR' && f.message === 'n' && Object.keys(f).join() === 'code'") == true)
        assertSame(XlsxJsErrors.constructor(context, scope), XlsxJsErrors.constructor(context, scope))
    }

    @Test
    fun scriptValuesThrownByCallbacksStayWhatTheyWere() {
        installXlsxError()
        val thrown = assertThrows(JavaScriptException::class.java) { js("throw 'stop'") }
        assertEquals("stop", XlsxJsErrors.toJs(context, scope, thrown))
        assertSame(thrown, XlsxJsErrors.jsException(context, scope, thrown))
        assertFalse(holds(XlsxJsErrors.toJs(context, scope, IllegalStateException("x")), "v === undefined"))
    }
}
