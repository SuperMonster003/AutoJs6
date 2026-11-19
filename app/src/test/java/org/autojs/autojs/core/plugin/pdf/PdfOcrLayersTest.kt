package org.autojs.autojs.core.plugin.pdf

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The OCR stage of `pdf.makeSearchable` with a fake renderer and detector (3-Paper PDF roadmap P6.9 row 2, D63; E1 "page
 * selection", "coordinates", "OCR_UNAVAILABLE", "cancellation in the OCR stage").
 * zh-CN: 用假渲染器与假检测器测试 `pdf.makeSearchable` 的 OCR 阶段 (3-Paper PDF 路线图 P6.9 第 2 行, D63; E1 "选页", "坐标", "OCR_UNAVAILABLE",
 * "OCR 阶段的取消").
 */
class PdfOcrLayersTest {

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

    /** Answers two lines per page whose boxes encode the page, so the tests see where each one went. zh-CN: 每页两行, 框里编码页码. */
    private class FakeDetector : PdfOcrLayers.Detector<String> {
        val seen = mutableListOf<String>()
        var onDetect: suspend (String) -> Unit = {}

        override suspend fun detect(image: String): PdfOcrPage {
            seen += image
            onDetect(image)
            val page = image.substringAfter('-').toInt()
            return PdfOcrPage(
                width = 1000 + page,
                height = 2000 + page,
                lines = listOf(
                    PdfOcrLine("line one of $page", 10 * page, 20, 300, 60),
                    PdfOcrLine("line two of $page", 10 * page, 80, 400, 120),
                ),
            )
        }
    }

    private val renderer = FakeRenderer()
    private val detector = FakeDetector()
    private var resolved = 0
    private val layers = PdfOcrLayers(renderer) { resolved += 1; detector }

    @Test
    fun withoutForceOnlyPagesWithoutTextAreRecognized() = runBlocking {
        // Page 2 is blank, page 3 is absent from the text layer, pages 1 and 4 have text. zh-CN: 第 2 页空白, 第 3 页缺失, 第 1, 4 页有文本.
        val detected = layers.detect(false, listOf(1, 2, 3, 4), 300, { texts(1 to "one", 2 to " \n ", 4 to "four") }, null)
        assertEquals(listOf(2, 3), detected.targets)
        assertEquals(listOf(2 to 300, 3 to 300), renderer.rendered)
        assertEquals(listOf("image-2", "image-3"), renderer.released)
        assertEquals(listOf(2, 3), detected.layers.keys.toList())
        assertEquals(1, resolved)
    }

    @Test
    fun forceRecognizesEveryPageOfTheRangeWithoutReadingTheTextLayer() = runBlocking {
        var read = false
        val detected = layers.detect(true, listOf(2, 5), 450, { read = true; PdfTexts() }, null)
        assertEquals(false, read)
        assertEquals(listOf(2, 5), detected.targets)
        assertEquals(listOf(2 to 450, 5 to 450), renderer.rendered)
    }

    @Test
    fun theBoxesStayInThePixelsOfTheRenderedPage() = runBlocking {
        val page = layers.detect(true, listOf(7), 300, { PdfTexts() }, null).layers.getValue(7)
        assertEquals(1007 to 2007, page.width to page.height)
        assertEquals(listOf(listOf(70, 20, 300, 60), listOf(70, 80, 400, 120)), page.lines.map { listOf(it.left, it.top, it.right, it.bottom) })
        assertEquals(listOf("line one of 7", "line two of 7"), page.lines.map { it.text })
    }

    @Test
    fun blankLinesEmptyBoxesAndEmptyPagesAreLeftOut() = runBlocking {
        val sparse = PdfOcrLayers(renderer) {
            PdfOcrLayers.Detector { image ->
                when (image) {
                    "image-1" -> PdfOcrPage(10, 10, listOf(PdfOcrLine(" ", 0, 0, 5, 5), PdfOcrLine("a", 3, 3, 3, 9), PdfOcrLine("b", 0, 4, 9, 4), PdfOcrLine("kept", 1, 1, 9, 9)))
                    else -> PdfOcrPage(10, 10, emptyList())
                }
            }
        }
        val detected = sparse.detect(true, listOf(1, 2), 300, { PdfTexts() }, null)
        // Page 2 was recognized but found nothing: it counts as recognized and has no layer. zh-CN: 第 2 页识别过但没有结果: 计入识别, 没有层.
        assertEquals(listOf(1, 2), detected.targets)
        assertEquals(listOf(1), detected.layers.keys.toList())
        assertEquals(listOf("kept"), detected.layers.getValue(1).lines.map { it.text })
    }

    @Test
    fun aFullTextLayerNeverAsksForAnEngine() = runBlocking {
        val none = PdfOcrLayers(renderer) { throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine") }
        val detected = none.detect(false, listOf(1, 2), 300, { texts(1 to "one", 2 to "two") }, null)
        assertEquals(emptyList<Int>(), detected.targets)
        assertTrue(renderer.rendered.isEmpty())
    }

    @Test
    fun noEngineIsOcrUnavailableBeforeAnyPageIsRendered() {
        val none = PdfOcrLayers<String>(renderer) { throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine is available for makeSearchable") }
        try {
            runBlocking { none.detect(false, listOf(1), 300, { texts(1 to "") }, null) }
            fail("a blank page was recognized without an engine")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.OCR_UNAVAILABLE, e.code)
        }
        assertTrue(renderer.rendered.isEmpty())
    }

    @Test
    fun progressAdvancesPerRecognizedPageInTheOcrStage() = runBlocking {
        val events = mutableListOf<PdfProgress>()
        layers.detect(false, listOf(1, 2, 3), 300, { texts(1 to "", 2 to "two", 3 to "") }, { events += it })
        assertEquals(
            listOf(
                PdfProgress(PdfOps.ADD_TEXT_LAYER, 0, PdfOcr.STAGE_OCR, 0, 2),
                PdfProgress(PdfOps.ADD_TEXT_LAYER, 50, PdfOcr.STAGE_OCR, 1, 2),
                PdfProgress(PdfOps.ADD_TEXT_LAYER, 100, PdfOcr.STAGE_OCR, 2, 2),
            ),
            events,
        )
    }

    @Test
    fun cancellationStopsBeforeTheNextPageAndReleasesTheImage() {
        val inside = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        detector.onDetect = { image ->
            if (image == "image-2") {
                inside.complete(Unit)
                resume.await()
            }
        }
        runBlocking {
            val job = async(Dispatchers.IO) { layers.detect(true, listOf(1, 2, 3), 300, { PdfTexts() }, null) }
            inside.await()
            job.cancel()
            try {
                job.await()
                fail("the stage went on after cancel()")
            } catch (_: CancellationException) {
                // Expected. zh-CN: 预期如此.
            }
        }
        // Page 2 was being recognized (its image is released), page 3 never starts. zh-CN: 第 2 页正在识别 (图像已释放), 第 3 页没有开始.
        assertEquals(listOf(1 to 300, 2 to 300), renderer.rendered)
        assertEquals(listOf("image-1", "image-2"), renderer.released)
    }

    @Test
    fun moreLinesThanTheContractTakesIsLimitExceededAtThePageThatCrossesIt() {
        val many = PdfOcrLayers(renderer) {
            PdfOcrLayers.Detector { _ -> PdfOcrPage(10, 10, List(PdfContract.MAX_TEXT_LAYER_LINES / 2 + 1) { PdfOcrLine("x", 0, 0, 1, 1) }) }
        }
        try {
            runBlocking { many.detect(true, listOf(1, 2, 3), 300, { PdfTexts() }, null) }
            fail("more than ${PdfContract.MAX_TEXT_LAYER_LINES} lines were kept")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.LIMIT_EXCEEDED, e.code)
            assertTrue(e.error.message, e.error.message.contains("by page 2"))
        }
        assertEquals(listOf(1 to 300, 2 to 300), renderer.rendered)
    }

    private fun texts(vararg pages: Pair<Int, String>) = PdfTexts().apply { pages.forEach { (page, text) -> add(page, text) } }
}
