package org.autojs.autojs.runtime.api.pdf

import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

/**
 * Script values of contract version 2 (3-Paper PDF roadmap P6.9, D62, appendix B.6): `PdfFormField` entries from the
 * `getFormFields` items, the pages of `getFormFields` read to the end, and the keys `formFieldCount` / `xfa` of `PdfInfo`.
 * zh-CN: 契约版本 2 的脚本值 (3-Paper PDF 路线图 P6.9, D62, 附录 B.6): 由 `getFormFields` 条目得到的 `PdfFormField`, 读到末尾的 `getFormFields` 分页, 以及
 * `PdfInfo` 的 `formFieldCount` / `xfa` 键.
 */
class PdfVersion2ValuesTest {

    @Test
    fun formFieldsKeepTheFieldsOfTheirType() {
        val items = """[
            { "name": "person.name", "type": "text", "value": "张三", "defaultValue": null, "label": "Name", "readOnly": false, "required": true,
              "multiline": false, "password": false, "maxLength": 20, "page": 1, "rect": [10, 20, 110.5, 40], "widgets": [ { "page": 1, "rect": [10, 20, 110.5, 40] } ] },
            { "name": "agree", "type": "checkbox", "value": true, "defaultValue": false, "readOnly": false, "required": false, "page": 2,
              "rect": [1, 2, 3, 4], "widgets": [ { "page": 2, "rect": [1, 2, 3, 4] }, { "page": 3, "rect": [5, 6, 7, 8] } ] },
            { "name": "city", "type": "combo", "value": "sh", "defaultValue": null, "options": [ { "value": "sh", "label": "Shanghai" }, { "value": "bj" } ],
              "readOnly": false, "required": false, "page": 1, "rect": [0, 0, 1, 1], "widgets": [] },
            { "name": "langs", "type": "list", "value": ["en", "zh"], "defaultValue": [], "options": [ { "value": "en", "label": "English" } ], "multiSelect": true,
              "readOnly": true, "required": false, "page": 0, "widgets": [] },
            { "name": "sign", "type": "signature", "value": null, "defaultValue": null, "signed": true, "readOnly": false, "required": false, "page": 0, "widgets": [] }
        ]"""
        val fields = PdfScriptValues.formFields(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to items)))
        assertEquals(
            linkedMapOf(
                "name" to "person.name", "type" to "text", "value" to "张三", "defaultValue" to null, "label" to "Name", "readOnly" to false, "required" to true,
                "multiline" to false, "password" to false, "maxLength" to 20, "page" to 1, "rect" to listOf(10.0, 20.0, 110.5, 40.0),
                "widgets" to listOf(mapOf("page" to 1, "rect" to listOf(10.0, 20.0, 110.5, 40.0))),
            ),
            fields[0],
        )
        assertEquals(listOf("name", "type", "value", "defaultValue", "label", "readOnly", "required", "multiline", "password", "maxLength", "page", "rect", "widgets"), fields[0].keys.toList())
        fields[1].run {
            assertEquals(true, get("value"))
            assertEquals(false, get("defaultValue"))
            assertEquals(null, get("label"))
            assertFalse(containsKey("options") || containsKey("multiline") || containsKey("multiSelect"))
            assertEquals(2, (get("widgets") as List<*>).size)
        }
        // A missing label repeats the value (D62). zh-CN: 缺少显示文本时与值相同 (D62).
        assertEquals(listOf(mapOf("value" to "sh", "label" to "Shanghai"), mapOf("value" to "bj", "label" to "bj")), fields[2]["options"])
        fields[3].run {
            assertEquals(listOf("en", "zh"), get("value"))
            assertEquals(emptyList<String>(), get("defaultValue"))
            assertEquals(true, get("multiSelect"))
            // Page 0: no widget on a page, so page and rect are null. zh-CN: page 0 表示没有页面上的控件, page 与 rect 为 null.
            assertEquals(null, get("page"))
            assertEquals(null, get("rect"))
        }
        assertEquals(true, fields[4]["signed"])
        assertEquals(emptyList<Any>(), PdfScriptValues.formFields(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to "[]"))))
    }

    @Test
    fun theFormFieldPagesAreReadToTheEnd() {
        val pages = mapOf(
            0 to mapOf(PdfContract.KEY_ITEMS to """[ { "name": "a", "type": "text" }, { "name": "b", "type": "text" } ]""", PdfContract.KEY_HAS_MORE to true, PdfContract.KEY_NEXT_OFFSET to 2),
            2 to mapOf(PdfContract.KEY_ITEMS to """[ { "name": "c", "type": "button" } ]""", PdfContract.KEY_HAS_MORE to false),
        )
        val offsets = ArrayList<Int>()
        val fields = PdfScriptValues.collectFormFields { offset ->
            offsets += offset
            PdfAnswer.of(pages.getValue(offset))
        }
        assertEquals(listOf(0, 2), offsets)
        assertEquals(listOf("a", "b", "c"), fields.map { it["name"] })
        try {
            PdfScriptValues.collectFormFields { PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to """[ { "name": "a" } ]""", PdfContract.KEY_HAS_MORE to true, PdfContract.KEY_NEXT_OFFSET to 0)) }
            fail("a page that does not move forward")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.INTERNAL, e.code)
        }
    }

    @Test
    fun infoCarriesTheFormKeysOnlyWhenThePluginAnswersThem() {
        val base = mapOf<String, Any?>(PdfContract.KEY_PAGE_COUNT to 1)
        val v1 = PdfScriptValues.info(PdfAnswer.of(base))
        assertFalse(v1.containsKey("formFieldCount") || v1.containsKey("xfa"))
        val v2 = PdfScriptValues.info(PdfAnswer.of(base + (PdfContract.KEY_FORM_FIELD_COUNT to 12)))
        assertEquals(12, v2["formFieldCount"])
        assertFalse(v2.containsKey("xfa"))
        val xfa = PdfScriptValues.info(PdfAnswer.of(base + (PdfContract.KEY_FORM_FIELD_COUNT to 0) + (PdfContract.KEY_XFA to PdfContract.XFA_STATIC)))
        assertEquals(0, xfa["formFieldCount"])
        assertEquals("static", xfa["xfa"])
    }
}
