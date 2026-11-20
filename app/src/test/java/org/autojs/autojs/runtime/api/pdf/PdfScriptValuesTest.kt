package org.autojs.autojs.runtime.api.pdf

import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.core.plugin.pdf.PdfProgress
import org.autojs.autojs.core.plugin.pdf.PdfViewerState
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.autojs.plugin.pdf.api.PdfWarningCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

/**
 * What the `pdf` script API answers, built from plugin answers (3-Paper PDF roadmap P1.3, appendix B; Q22 text sources).
 * zh-CN: `pdf` 脚本 API 的返回值, 由插件应答构造 (3-Paper PDF 路线图 P1.3, 附录 B; Q22 文本来源).
 */
class PdfScriptValuesTest {

    @Test
    fun infoListsPagesMetadataAndEveryPermission() {
        val info = PdfScriptValues.info(
            PdfAnswer.of(
                mapOf(
                    PdfContract.KEY_PAGE_COUNT to 2,
                    PdfContract.KEY_PAGE_WIDTHS to floatArrayOf(595.3f, 612f),
                    PdfContract.KEY_PAGE_HEIGHTS to floatArrayOf(841.9f, 792f),
                    PdfContract.KEY_PAGE_ROTATIONS to intArrayOf(0, 90),
                    PdfContract.KEY_TITLE to "Annual",
                    PdfContract.KEY_PDF_VERSION to "1.7",
                    PdfContract.KEY_ENCRYPTED to true,
                    PdfContract.KEY_PERMISSIONS to arrayOf(PdfContract.PERMISSION_PRINT, PdfContract.PERMISSION_COPY),
                    PdfContract.KEY_SIZE_BYTES to 4_000_000_000L,
                ),
            ),
        )
        assertEquals(2, info["pageCount"])
        assertEquals(
            listOf(
                mapOf("width" to 595.3, "height" to 841.9, "rotation" to 0),
                mapOf("width" to 612.0, "height" to 792.0, "rotation" to 90),
            ),
            info["pages"],
        )
        assertEquals("Annual", info[PdfContract.KEY_TITLE])
        assertNull(info[PdfContract.KEY_AUTHOR])
        assertEquals("1.7", info["version"])
        assertEquals(true, info["encrypted"])
        val permissions = info["permissions"] as Map<*, *>
        assertEquals(PdfScriptValues.PERMISSION_NAMES, permissions.keys.toList())
        assertEquals(listOf(true, true, false, false, false, false, false, false), permissions.values.toList())
        // Sizes above Int stay exact as a double. zh-CN: 超过 Int 的大小以 double 精确保存.
        assertEquals(4.0e9, info["sizeBytes"])
        assertEquals(mapOf("width" to 612.0, "height" to 792.0, "rotation" to 90), PdfScriptValues.pageSize(info, 2))
        try {
            PdfScriptValues.pageSize(info, 3)
            fail("page 3 of 2 was answered")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.PAGE_OUT_OF_RANGE, e.code)
        }
    }

    @Test
    fun outlineItemsBecomeATreeByLevel() {
        val items = """[
            {"title": "One", "page": 1, "level": 0},
            {"title": "One.A", "page": 2, "level": 1},
            {"title": "One.A.i", "page": 0, "level": 2},
            {"title": "One.B", "page": 3, "level": 1},
            {"title": "Two", "page": 9, "level": 0}
        ]"""
        val answer = PdfScriptValues.outline(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to items)))
        // Without hasMore the plugin answered every item. zh-CN: 没有 hasMore 时插件应答了全部条目.
        assertEquals(false, answer.truncated)
        val outline = answer.items
        assertEquals(listOf("One", "Two"), outline.map { it["title"] })
        val one = outline[0]
        val children = one[PdfScriptValues.CHILDREN] as List<*>
        assertEquals(listOf("One.A", "One.B"), children.map { (it as Map<*, *>)["title"] })
        val deepest = ((children[0] as Map<*, *>)[PdfScriptValues.CHILDREN] as List<*>).single() as Map<*, *>
        assertEquals("One.A.i", deepest["title"])
        // A bookmark without a destination has page null. zh-CN: 没有目标的书签 page 为 null.
        assertNull(deepest["page"])
        assertEquals(2, deepest["level"])
        val empty = PdfScriptValues.outline(PdfAnswer.of(emptyMap()))
        assertEquals(emptyList<Any>(), empty.items)
        assertEquals(false, empty.truncated)
    }

    @Test
    fun outlineCutByTheAnswerBudgetIsTruncated() {
        // The plugin stops at its answer budget and says hasMore (Q270 b, Q280). zh-CN: 插件在应答预算处停下并给出 hasMore.
        val items = """[{"title": "One", "page": 1, "level": 0}, {"title": "One.A", "page": 2, "level": 1}]"""
        val cut = PdfScriptValues.outline(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to items, PdfContract.KEY_HAS_MORE to true)))
        assertEquals(true, cut.truncated)
        assertEquals(listOf("One"), cut.items.map { it["title"] })
        assertEquals(listOf("One.A"), (cut.items[0][PdfScriptValues.CHILDREN] as List<*>).map { (it as Map<*, *>)["title"] })
        val whole = PdfScriptValues.outline(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to items, PdfContract.KEY_HAS_MORE to false)))
        assertEquals(false, whole.truncated)
        assertEquals(cut.items, whole.items)
        assertEquals(mapOf("items" to cut.items, "truncated" to true), cut.toPlain())
        assertEquals(mapOf("items" to whole.items, "truncated" to false), whole.toPlain())
    }

    @Test
    fun searchHitsCarryTheUnionOfTheirRects() {
        val items = """[
            {"page": 2, "rects": [[10, 20, 30, 28], [5, 30, 25, 38]], "context": "... Total ..."},
            {"page": 3, "rects": []}
        ]"""
        val hits = PdfScriptValues.searchHits(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to items)))
        assertEquals(2, hits[0]["page"])
        assertEquals(listOf(5.0, 20.0, 30.0, 38.0), hits[0]["rect"])
        assertEquals(listOf(listOf(10.0, 20.0, 30.0, 28.0), listOf(5.0, 30.0, 25.0, 38.0)), hits[0]["rects"])
        assertEquals("... Total ...", hits[0]["context"])
        assertNull(hits[1]["rect"])
        assertEquals("", hits[1]["context"])
    }

    @Test
    fun itemsThatAreNotAJsonArrayAreInternalErrors() {
        for (text in listOf("{oops", """{"page": 1}""")) {
            try {
                PdfScriptValues.items(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to text)))
                fail("'$text' was taken for items")
            } catch (e: PdfPluginException) {
                assertEquals(PdfErrorCodes.INTERNAL, e.code)
            }
        }
        assertEquals(0, PdfScriptValues.items(PdfAnswer.of(mapOf(PdfContract.KEY_ITEMS to "null"))).size())
    }

    @Test
    fun warningCodesFollowTheWarningsAndFallBackToNull() {
        val warnings = arrayOf("the input is not encrypted; it was copied unchanged", "a note of a newer plugin", "a note without code", "a malformed code")
        val codes = arrayOf(PdfWarningCodes.NOT_ENCRYPTED, "NEWER_PLUGIN_CODE", "", "not a code")
        val answer = PdfAnswer.of(mapOf(PdfContract.KEY_WARNINGS to warnings, PdfContract.KEY_WARNING_CODES to codes, PdfContract.KEY_WARNING_ARGS to arrayOf("{}", "{}", "{}", "{}")))
        val result = PdfScriptValues.result("/out/a.pdf", answer)
        assertEquals(warnings.toList(), result["warnings"])
        // Well-formed codes pass, unknown ones included (Q302); the arguments stay with the plugin. zh-CN: 格式正确的代码 (含未知的) 通过; 参数不给脚本.
        assertEquals(listOf("NOT_ENCRYPTED", "NEWER_PLUGIN_CODE", null, null), result["warningCodes"])
        // 3-Paper PDF 1.0.x sends no codes; a code array of another length counts as none. zh-CN: 1.0.x 不发代码; 长度不符视为没有.
        val legacy = PdfScriptValues.result("/out/a.pdf", PdfAnswer.of(mapOf(PdfContract.KEY_WARNINGS to arrayOf("w1", "w2"))))
        assertEquals(listOf(null, null), legacy["warningCodes"])
        val misaligned = PdfAnswer.of(mapOf(PdfContract.KEY_WARNINGS to arrayOf("w1", "w2"), PdfContract.KEY_WARNING_CODES to arrayOf(PdfWarningCodes.XMP_REMOVED)))
        assertEquals(listOf(null, null), PdfScriptValues.result("/out/a.pdf", misaligned)["warningCodes"])
        assertEquals(emptyList<String?>(), PdfScriptValues.result("/out/a.pdf", PdfAnswer.of(emptyMap<String, Any?>()))["warningCodes"])
        // Version-2 results keep the order `warnings`, `warningCodes`, then their own members. zh-CN: 版本 2 结果保持该顺序.
        val compressed = PdfScriptValues.edited(PdfOps.COMPRESS, "/out/c.pdf", PdfAnswer.of(mapOf(PdfContract.KEY_WARNINGS to arrayOf("w"), PdfContract.KEY_WARNING_CODES to listOf(PdfWarningCodes.OUTPUT_NOT_SMALLER))))
        assertEquals(listOf("OUTPUT_NOT_SMALLER"), compressed["warningCodes"])
        assertEquals(listOf("path", "pageCount", "sizeBytes", "warnings", "warningCodes", "sourceBytes", "images", "objectStreams"), compressed.keys.toList())
        // split answers its warnings with codes; extractImages has none. zh-CN: split 带警告与代码; extractImages 没有.
        val split = PdfScriptValues.paths(listOf("/out/a-1.pdf"), PdfAnswer.of(mapOf(PdfContract.KEY_WARNINGS to arrayOf("w"), PdfContract.KEY_WARNING_CODES to arrayOf(PdfWarningCodes.OUTLINE_DAMAGED))))
        assertEquals(mapOf("paths" to listOf("/out/a-1.pdf"), "warnings" to listOf("w"), "warningCodes" to listOf("OUTLINE_DAMAGED")), split)
        assertEquals(mapOf("paths" to listOf("/out/p1.png"), "warnings" to emptyList<String>(), "warningCodes" to emptyList<String?>()), PdfScriptValues.paths(listOf("/out/p1.png")))
        assertEquals(listOf(null), PdfScriptValues.paths(emptyList(), listOf("w"))["warningCodes"])
    }

    @Test
    fun resultsAndProgressHaveTheirFieldsInOrder() {
        val result = PdfScriptValues.result("/out/a.pdf", PdfAnswer.of(mapOf(PdfContract.KEY_PAGE_COUNT to 3, PdfContract.KEY_SIZE_BYTES to 1024L, PdfContract.KEY_WARNINGS to arrayOf("font substituted"))))
        assertEquals(mapOf("path" to "/out/a.pdf", "pageCount" to 3, "sizeBytes" to 1024, "warnings" to listOf("font substituted"), "warningCodes" to listOf(null)), result)
        assertEquals(listOf("path", "pageCount", "sizeBytes", "warnings", "warningCodes"), result.keys.toList())
        assertEquals(
            listOf("opId", "percent", "stage", "current", "total"),
            PdfScriptValues.progress(4, PdfProgress("merge", 50, "writing", 2, 4)).keys.toList(),
        )
        assertEquals(mapOf("opId" to 4, "percent" to 50, "stage" to "writing", "current" to 2, "total" to 4), PdfScriptValues.progress(4, PdfProgress("merge", 50, "writing", 2, 4)))
        assertEquals(
            mapOf("page" to 3, "pageCount" to 10, "zoom" to 1.5, "token" to "t", "visible" to true),
            PdfScriptValues.viewState(PdfViewerState("t", 3, 10, 1.5f, true)),
        )
        assertNull(PdfScriptValues.viewState(PdfViewerState(null, 1, 1, null, false))["zoom"])
    }

    @Test
    fun textsJoinChunksOfOnePageAndMarkOcrPages() {
        val texts = PdfTexts()
        texts.add(1, "Hello, ")
        texts.add(1, "world")
        texts.add(2, "")
        texts.add(3, "Three")
        assertEquals(listOf("Hello, world", "", "Three"), texts.texts)
        texts.replace(2, "scanned")
        texts.replace(5, "appended")
        assertEquals(
            mapOf(
                "texts" to listOf("Hello, world", "scanned", "Three", "appended"),
                "pages" to listOf(1, 2, 3, 5),
                "sources" to listOf("text", "ocr", "text", "ocr"),
            ),
            texts.toPlain(),
        )
    }

    @Test
    fun collectFollowsThePagingCursorAndRefusesAStuckOne() {
        val answers = ArrayDeque(
            listOf(
                answer(listOf("a1"), listOf(1), more = true, nextPage = 1, nextOffset = 2),
                answer(listOf("a2", "b"), listOf(1, 2), more = true, nextPage = 3, nextOffset = 0),
                answer(listOf("c"), listOf(3), more = false),
            ),
        )
        val cursors = mutableListOf<Pair<Int?, Int>>()
        val texts = PdfTexts.collect { page, offset ->
            cursors += page to offset
            answers.removeFirst()
        }
        assertEquals(listOf(null to 0, 1 to 2, 3 to 0), cursors)
        assertEquals(listOf("a1a2", "b", "c"), texts.texts)
        assertEquals(listOf(1, 2, 3), texts.pages)

        val stuck = ArrayDeque(listOf(answer(listOf("x"), listOf(1), more = true, nextPage = 1, nextOffset = 5), answer(listOf("y"), listOf(1), more = true, nextPage = 1, nextOffset = 5)))
        try {
            PdfTexts.collect { _, _ -> stuck.removeFirst() }
            fail("a cursor that did not move was followed")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.INTERNAL, e.code)
        }
        try {
            PdfTexts().addAnswer(PdfAnswer.of(mapOf(PdfContract.KEY_TEXTS to arrayOf("a", "b"), PdfContract.KEY_PAGE_NUMBERS to intArrayOf(1))))
            fail("texts without page numbers were accepted")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.INTERNAL, e.code)
        }
    }

    private fun answer(texts: List<String>, pages: List<Int>, more: Boolean, nextPage: Int = 0, nextOffset: Int = 0) = PdfAnswer.of(
        mapOf(
            PdfContract.KEY_TEXTS to texts.toTypedArray(),
            PdfContract.KEY_PAGE_NUMBERS to pages.toIntArray(),
            PdfContract.KEY_HAS_MORE to more,
            PdfContract.KEY_NEXT_PAGE to nextPage,
            PdfContract.KEY_NEXT_OFFSET to nextOffset,
        ),
    )
}
