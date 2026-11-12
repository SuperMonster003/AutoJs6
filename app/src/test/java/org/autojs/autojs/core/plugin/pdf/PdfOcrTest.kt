package org.autojs.autojs.core.plugin.pdf

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.runtime.api.pdf.PdfOcrMode
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The OCR branch of `pdf.text` with a fake renderer and engine (3-Paper PDF roadmap P1.4, D19, Q6; E1 "no text layer",
 * "ocrDpi default and override", "OCR_UNAVAILABLE", "merge by page with source", "progress").
 * zh-CN: 用假渲染器与假引擎测试 `pdf.text` 的 OCR 分支 (3-Paper PDF 路线图 P1.4, D19, Q6; E1 "无文本层判定", "ocrDpi 默认与覆盖", "OCR_UNAVAILABLE",
 * "按页合并与 source", "进度").
 */
class PdfOcrTest {

    private class FakeRenderer : PdfOcr.Renderer<String> {
        val rendered = mutableListOf<Pair<Int, Int>>()
        val released = mutableListOf<String>()

        override suspend fun render(page: Int, dpi: Int): String {
            rendered += page to dpi
            return "image-$page"
        }

        override fun release(image: String) {
            released += image
        }
    }

    private class FakeEngine(private val fail: Boolean = false) : PdfOcr.Engine<String> {
        val seen = mutableListOf<String>()

        override suspend fun recognize(image: String): String {
            seen += image
            if (fail) throw IllegalStateException("engine crashed")
            return "ocr of $image"
        }
    }

    private val renderer = FakeRenderer()
    private val engine = FakeEngine()
    private var engineResolved = 0
    private val ocr = PdfOcr(renderer) { engineResolved += 1; engine }

    @Test
    fun offReturnsTheTextLayerAndNeverAsksForAnEngine() = runBlocking {
        val layer = layer(1 to "", 2 to "two")
        val texts = ocr.text(PdfOcrMode.OFF, listOf(1, 2), PdfScriptArguments.DEFAULT_OCR_DPI, { layer }, null)
        assertTrue(texts === layer)
        assertEquals(0, engineResolved)
        assertTrue(renderer.rendered.isEmpty())
    }

    @Test
    fun missingRecognizesBlankAndAbsentPagesOnlyAndMergesThemInPageOrder() = runBlocking {
        // Page 2 is blank (spaces and a newline), page 3 is absent from the text layer. zh-CN: 第 2 页为空白 (空格与换行), 第 3 页在文本层中缺失.
        val layer = layer(1 to "one", 2 to " \n ", 4 to "four")
        val texts = ocr.text(PdfOcrMode.MISSING, listOf(1, 2, 3, 4), PdfScriptArguments.DEFAULT_OCR_DPI, { layer }, null)
        assertEquals(listOf(2 to 300, 3 to 300), renderer.rendered)
        assertEquals(listOf("image-2", "image-3"), renderer.released)
        assertEquals(
            mapOf(
                "texts" to listOf("one", "ocr of image-2", "ocr of image-3", "four"),
                "pages" to listOf(1, 2, 3, 4),
                "sources" to listOf("text", "ocr", "ocr", "text"),
            ),
            texts.toPlain(),
        )
        assertEquals(1, engineResolved)
    }

    @Test
    fun aFullTextLayerNeverResolvesTheEngineEvenWithoutOne() = runBlocking {
        val none = PdfOcr(renderer) { throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine") }
        val texts = none.text(PdfOcrMode.MISSING, listOf(1, 2), 300, { layer(1 to "one", 2 to "two") }, null)
        assertEquals(listOf("text", "text"), texts.sources)
        assertTrue(renderer.rendered.isEmpty())
    }

    @Test
    fun alwaysRecognizesEveryPageAtTheGivenDpiWithoutReadingTheTextLayer() = runBlocking {
        var extracted = false
        val texts = ocr.text(PdfOcrMode.ALWAYS, listOf(2, 5), 600, { extracted = true; PdfTexts() }, null)
        assertEquals(false, extracted)
        assertEquals(listOf(2 to 600, 5 to 600), renderer.rendered)
        assertEquals(listOf("ocr", "ocr"), texts.sources)
        assertEquals(listOf(2, 5), texts.pages)
    }

    @Test
    fun noEngineIsOcrUnavailableBeforeAnyPageIsRendered() {
        val none = PdfOcr(renderer) { throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine is available for pdf.text") }
        try {
            runBlocking { none.text(PdfOcrMode.MISSING, listOf(1), 300, { layer(1 to "") }, null) }
            fail("a blank page was answered without an engine")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.OCR_UNAVAILABLE, e.code)
        }
        assertTrue(renderer.rendered.isEmpty())
    }

    @Test
    fun progressAdvancesPerRecognizedPage() = runBlocking {
        val events = mutableListOf<PdfProgress>()
        ocr.text(PdfOcrMode.MISSING, listOf(1, 2, 3), 300, { layer(1 to "", 2 to "two", 3 to "") }, { events += it })
        assertEquals(
            listOf(
                PdfProgress(PdfOps.TEXT, 0, PdfOcr.STAGE_OCR, 0, 2),
                PdfProgress(PdfOps.TEXT, 50, PdfOcr.STAGE_OCR, 1, 2),
                PdfProgress(PdfOps.TEXT, 100, PdfOcr.STAGE_OCR, 2, 2),
            ),
            events,
        )
        assertEquals("ocr", PdfOcr.STAGE_OCR)
    }

    @Test
    fun aFailingRecognitionStillReleasesItsImage() {
        val failing = PdfOcr(renderer) { FakeEngine(fail = true) }
        try {
            runBlocking { failing.text(PdfOcrMode.ALWAYS, listOf(1, 2), 300, { PdfTexts() }, null) }
            fail("the engine failure was swallowed")
        } catch (e: IllegalStateException) {
            assertEquals("engine crashed", e.message)
        }
        assertEquals(listOf("image-1"), renderer.released)
    }

    @Test
    fun cancellationStopsBeforeTheNextPage() = runBlocking {
        lateinit var job: Job
        job = launch {
            ocr.text(PdfOcrMode.ALWAYS, listOf(1, 2, 3), 300, { PdfTexts() }) { progress -> if (progress.current == 1) job.cancel() }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(listOf(1, 2), renderer.rendered.map { it.first })
        assertEquals(listOf("image-1", "image-2"), renderer.released)
    }

    @Test
    fun selectionNamesAnEngineByModeOrNameAndFallsBackToTheDefault() {
        assertEquals("mlkit-ocr", PdfOcrSelection.of(null, "mlkit-ocr").engine)
        assertNull(PdfOcrSelection.of(null, null).engine)
        assertEquals("paddle-ocr", PdfOcrSelection.of(obj("""{ "mode": "Paddle" }"""), "mlkit-ocr").engine)
        // `auto` picks any engine, overriding the default. zh-CN: `auto` 任选引擎, 覆盖默认值.
        assertNull(PdfOcrSelection.of(obj("""{ "mode": "auto" }"""), "mlkit-ocr").engine)
        assertEquals("rapid-ocr", PdfOcrSelection.of(obj("""{ "mode": "paddle", "engine": "rapid-ocr" }"""), null).engine)
        assertEquals("mlkit-ocr", PdfOcrSelection.of(obj("""{ "engine": " " }"""), "mlkit-ocr").engine)
        val full = PdfOcrSelection.of(obj("""{ "engineId": "org.example.ocr", "variant": "v4", "profile": "server" }"""), null)
        assertEquals("org.example.ocr", full.engineId)
        assertEquals("v4", full.variant)
        assertEquals("server", full.profile)
    }

    @Test
    fun selectionRefusesUnknownKeysModesAndNonStrings() {
        invalid("unknown option 'options.ocrOptions.lang'") { PdfOcrSelection.of(obj("""{ "lang": "zh" }"""), null) }
        invalid("'options.ocrOptions.mode' must be one of mlkit, paddle, rapid, auto") { PdfOcrSelection.of(obj("""{ "mode": "tesseract" }"""), null) }
        invalid("'options.ocrOptions.engine' must be a string") { PdfOcrSelection.of(obj("""{ "engine": 3 }"""), null) }
    }

    private fun layer(vararg pages: Pair<Int, String>) = PdfTexts().apply { pages.forEach { (page, text) -> add(page, text) } }

    private fun obj(json: String): JsonObject = JsonParser.parseString(json).asJsonObject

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
