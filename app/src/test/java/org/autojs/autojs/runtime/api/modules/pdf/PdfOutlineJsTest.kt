package org.autojs.autojs.runtime.api.modules.pdf

import org.autojs.autojs.rhino.TopLevelScope
import org.autojs.autojs.runtime.api.pdf.PdfOutline
import org.autojs.autojs.util.RhinoUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ScriptableObject

/**
 * Bare Rhino: `pdf.outline` and `doc.outline` answer the outline array of 1.0.0 with a hidden read-only `truncated`, true
 * when the plugin's answer budget cut the outline (Q270 (b), Q280). Everything a script saw before stays as it was: the
 * items, `length`, `Object.keys`, `for...in` and `JSON.stringify`.
 * zh-CN: 裸 Rhino: `pdf.outline` 与 `doc.outline` 返回 1.0.0 的大纲数组, 另带隐藏的只读 `truncated`, 插件应答预算截断大纲时为 true (Q270 (b), Q280).
 * 脚本以前看到的一切保持不变: 条目, `length`, `Object.keys`, `for...in` 与 `JSON.stringify`.
 */
class PdfOutlineJsTest {

    private lateinit var context: Context
    private lateinit var scope: TopLevelScope

    @Before
    fun enterContext() {
        context = Context.enter().apply {
            languageVersion = Context.VERSION_ES6
            isInterpretedMode = true
        }
        scope = TopLevelScope().apply { initStandardObjects(context, false) }
    }

    @After
    fun exitContext() {
        Context.exit()
    }

    private val items = listOf(
        mapOf(
            "title" to "One", "page" to 1, "level" to 0,
            "children" to listOf(mapOf("title" to "One.A", "page" to null, "level" to 1, "children" to emptyList<Any>())),
        ),
        mapOf("title" to "Two", "page" to 9, "level" to 0, "children" to emptyList<Any>()),
    )

    @Test
    fun anOutlineCutByTheBudgetSaysTruncated() {
        ScriptableObject.putProperty(scope, "out", PdfCalls.outline(scope, PdfOutline(items, truncated = true)))
        assertEquals(
            """{"truncated":true,"isArray":true,"length":2,"titles":["One","Two"],"child":"One.A",""" +
                """"keys":["0","1"],"forIn":["0","1"],"enumerable":false,"writable":false,""" +
                """"afterWrite":true,"concat":"undefined","slice":"undefined","roundTrip":"undefined"}""",
            evaluate(
                """
                var truncated = out.truncated;
                var forIn = [];
                for (var k in out) forIn.push(k);
                var d = Object.getOwnPropertyDescriptor(out, 'truncated');
                out.truncated = false;
                JSON.stringify({
                    truncated: truncated,
                    isArray: Array.isArray(out),
                    length: out.length,
                    titles: out.map(function (it) { return it.title; }),
                    child: out[0].children[0].title,
                    keys: Object.keys(out),
                    forIn: forIn,
                    enumerable: d.enumerable,
                    writable: d.writable,
                    afterWrite: out.truncated,
                    concat: typeof out.concat([]).truncated,
                    slice: typeof out.slice(0).truncated,
                    roundTrip: typeof JSON.parse(JSON.stringify(out)).truncated,
                })
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun aWholeOutlineSaysNotTruncatedAndLooksAsBefore() {
        val before = RhinoUtils.toJsValue(scope, items)
        ScriptableObject.putProperty(scope, "before", before)
        ScriptableObject.putProperty(scope, "out", PdfCalls.outline(scope, PdfOutline(items, truncated = false)))
        assertEquals(
            """{"truncated":false,"type":"boolean","same":true,"keys":true,"length":true}""",
            evaluate(
                """
                JSON.stringify({
                    truncated: out.truncated,
                    type: typeof out.truncated,
                    same: JSON.stringify(out) === JSON.stringify(before),
                    keys: JSON.stringify(Object.keys(out)) === JSON.stringify(Object.keys(before)),
                    length: out.length === before.length,
                })
                """.trimIndent(),
            ),
        )
        // An empty outline is still an array, with truncated false. zh-CN: 空大纲仍是数组, truncated 为 false.
        ScriptableObject.putProperty(scope, "none", PdfCalls.outline(scope, PdfOutline(emptyList(), truncated = false)))
        assertEquals("""[0,false,"[]"]""", evaluate("JSON.stringify([none.length, none.truncated, JSON.stringify(none)])"))
    }

    private fun evaluate(source: String): Any? = context.evaluateString(scope, source, "test.js", 1, null)
}
