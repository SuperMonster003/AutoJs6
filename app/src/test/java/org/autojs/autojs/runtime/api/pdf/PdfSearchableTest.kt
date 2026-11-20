package org.autojs.autojs.runtime.api.pdf

import android.content.Context
import android.content.ContextWrapper
import android.os.IBinder
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.ServiceBindingLease
import org.autojs.autojs.core.plugin.pdf.PdfDocumentClient
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.core.plugin.pdf.PdfOcrLayers
import org.autojs.autojs.core.plugin.pdf.PdfOcrLine
import org.autojs.autojs.core.plugin.pdf.PdfOcrPage
import org.autojs.autojs.core.plugin.pdf.PdfOcrSelection
import org.autojs.autojs.core.plugin.pdf.PdfOpened
import org.autojs.autojs.core.plugin.pdf.PdfPeer
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.core.plugin.pdf.PdfRuns
import org.autojs.plugin.pdf.api.IPdfDocument
import org.autojs.plugin.pdf.api.IPdfPlugin
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException

/**
 * `pdf.makeSearchable` and `PdfDocument.makeSearchable` end to end on the host (3-Paper PDF roadmap P6.9 row 2, D63, E1),
 * with a fake source document (page count, text layer, version gate), a fake OCR engine and a fake plugin in place of
 * `IPdfPlugin.run`: the pages chosen, the boxes passed into the `addTextLayer` payload, the request and result, the same
 * call through `PdfDocument`, `OCR_UNAVAILABLE`, cancellation in the OCR stage and in the write stage, the progress of
 * both stages, the refusal by a version-1 plugin before any OCR, and the argument checks.
 * zh-CN: 宿主侧 `pdf.makeSearchable` 与 `PdfDocument.makeSearchable` 的端到端测试 (3-Paper PDF 路线图 P6.9 第 2 行, D63, E1), 以假源文档 (页数, 文本层,
 * 版本门), 假 OCR 引擎与代替 `IPdfPlugin.run` 的假插件进行: 选中的页, 传入 `addTextLayer` payload 的框, 请求与结果, 经 `PdfDocument` 的同一调用,
 * `OCR_UNAVAILABLE`, OCR 阶段与写入阶段的取消, 两个阶段的进度, 版本 1 插件在任何 OCR 之前的拒绝, 以及参数检查.
 */
class PdfSearchableTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val root by lazy { folder.newFolder("work") }
    private val cache by lazy { folder.newFolder("cache") }

    private val runner = FakeRunner()
    private val source = FakeSource()
    private val sources = FakeSources(source)

    private val service by lazy {
        PdfService(
            context = TestContext(cache),
            resolve = { path -> if (File(path).isAbsolute) path else File(root, path).path },
            outputRoot = { File(root, "out") },
            defaultOcrEngine = { "mlkit-ocr" },
            runner = runner,
            searchables = sources,
        )
    }

    private val methods by lazy { PdfMethods(service) }

    @After
    fun tearDown() = service.close()

    @Test
    fun pagesWithoutTextAreRecognizedAndTheirLinesBecomeTheTextLayer() {
        source.pageCount = 4
        source.texts = mapOf(1 to "one", 2 to " ", 4 to "four")
        runner.answers[PdfOps.ADD_TEXT_LAYER] = mapOf(
            PdfContract.KEY_PAGE_COUNT to 4, PdfContract.KEY_SIZE_BYTES to 900L, PdfContract.KEY_LAYER_PAGES to 2, PdfContract.KEY_SKIPPED_PAGES to 0, PdfContract.KEY_LINES to 4,
        )
        val result = call("""["a.pdf", "o.pdf", { "password": "pw", "ocrDpi": 200 }]""")
        assertEquals(listOf(File(root, "a.pdf") to "pw"), sources.opened)
        assertEquals(listOf(2 to 200, 3 to 200), source.renderer.rendered)
        assertTrue(source.closed)
        runner.last().run {
            assertEquals(PdfOps.ADD_TEXT_LAYER, op)
            assertEquals(listOf(src("a.pdf"), PAYLOAD), names)
            // The host chose the pages, so the plugin writes them all (force). zh-CN: 页由宿主选定, 插件全部写入 (force).
            assertEquals(mapOf(PdfContract.KEY_PASSWORD to "pw", PdfContract.KEY_FORCE to true), request)
            assertEquals(File(root, "o.pdf"), output)
            // The boxes reach the payload as the engine answered them, in the pixels of the rendered page. zh-CN: 框按引擎的应答原样进入 payload, 单位为渲染页的像素.
            assertEquals(
                json(
                    """{ "layers": [
                    { "page": 2, "width": 1002, "height": 2002, "lines": [ { "text": "first 2", "bounds": [20, 30, 400, 70] }, { "text": "second 2", "bounds": [20, 90, 500, 130] } ] },
                    { "page": 3, "width": 1003, "height": 2003, "lines": [ { "text": "first 3", "bounds": [30, 30, 400, 70] }, { "text": "second 3", "bounds": [30, 90, 500, 130] } ] }
                    ] }""",
                ),
                json(payload!!),
            )
        }
        assertEquals(
            mapOf(
                "path" to File(root, "o.pdf").path, "pageCount" to 4, "sizeBytes" to 900, "warnings" to emptyList<String>(), "warningCodes" to emptyList<String?>(),
                "ocrPages" to 2, "layerPages" to 2, "skippedPages" to 2, "lines" to 4,
            ),
            result,
        )
        assertEquals(emptySet<File>(), service.pendingTemporaries)
    }

    @Test
    fun forceRecognizesEveryPageOfTheRange() {
        source.pageCount = 5
        source.texts = (1..5).associateWith { "text $it" }
        val result = call("""["a.pdf", "o.pdf", { "pages": "2-3,5", "force": true }]""")
        assertEquals(listOf(2 to 300, 3 to 300, 5 to 300), source.renderer.rendered)
        assertEquals(0, source.textReads)
        assertEquals(listOf(2, 3, 5), json(runner.last().payload!!).asJsonObject.getAsJsonArray("layers").map { it.asJsonObject.get("page").asInt })
        assertEquals(listOf(3, 0), listOf(result["ocrPages"], result["skippedPages"]))
    }

    @Test
    fun aDocumentWithTextEverywhereNeedsNoEngineAndIsWrittenUnchanged() {
        source.pageCount = 2
        source.texts = mapOf(1 to "one", 2 to "two")
        source.detector = { throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine") }
        val result = call("""["a.pdf", "o.pdf"]""")
        assertTrue(source.renderer.rendered.isEmpty())
        assertEquals(json("""{ "layers": [] }"""), json(runner.last().payload!!))
        assertEquals(listOf(0, 2), listOf(result["ocrPages"], result["skippedPages"]))
    }

    @Test
    fun noEngineIsOcrUnavailableAndNothingIsWritten() {
        source.texts = emptyMap()
        source.detector = { throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine is available for makeSearchable") }
        expect(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine") { call("""["a.pdf", "o.pdf"]""") }
        assertTrue(source.renderer.rendered.isEmpty())
        assertTrue(runner.calls.isEmpty())
        assertTrue(source.closed)
        assertFalse(File(root, "o.pdf").exists())
    }

    @Test
    fun theEngineSelectionIsThatOfPdfText() {
        call("""["a.pdf", "o.pdf", { "ocrOptions": { "mode": "paddle", "variant": "v5" } }]""")
        call("""["a.pdf", "o.pdf"]""")
        assertEquals(listOf("paddle-ocr" to "v5", "mlkit-ocr" to null), source.selections.map { it.engine to it.variant })
    }

    @Test
    fun thePdfDocumentFormSendsTheSameCallWithTheOpeningPassword() {
        source.texts = mapOf(1 to "one")
        val document = handle(PdfPeer(2, emptySet()), password = "pw")
        val viaModule = call("""["a.pdf", "o.pdf", { "pages": "1-3", "password": "pw" }]""")
        val moduleCall = runner.last()
        val viaDocument = runBlocking { methods.document(document, "makeSearchable", args("""["o.pdf", { "pages": "1-3" }]"""))!!.run(null) }
        val documentCall = runner.last()
        assertEquals(listOf(document), sources.documents)
        assertEquals(moduleCall.op, documentCall.op)
        assertEquals(moduleCall.names, documentCall.names)
        assertEquals(moduleCall.request, documentCall.request)
        assertEquals(moduleCall.payload, documentCall.payload)
        assertEquals(moduleCall.output, documentCall.output)
        assertEquals(viaModule, viaDocument)
        assertEquals("pw", documentCall.request[PdfContract.KEY_PASSWORD])
        // Only the convenience layer opened a document of its own. zh-CN: 只有便捷层自行打开了文档.
        assertEquals(1, sources.opened.size)
        // Default outputs are named after the source and the method. zh-CN: 默认输出以源与方法命名.
        runBlocking { methods.document(document, "makeSearchable", args("[]"))!!.run(null) }
        assertTrue(runner.last().output.name, runner.last().output.name.startsWith("a-makeSearchable-"))
        call("""["a.pdf"]""")
        assertTrue(runner.last().output.parentFile == File(root, "out") && runner.last().output.name.startsWith("a-makeSearchable-"))
    }

    @Test
    fun aVersionOnePluginRefusesBeforeAnyPageIsRecognized() {
        source.peer = PdfPeer.BASELINE
        source.texts = emptyMap()
        val error = expect(PdfErrorCodes.UNSUPPORTED, "Requires 3-Paper PDF 1.1.0 or later (") { call("""["a.pdf", "o.pdf"]""") }
        assertTrue(error, error.endsWith("needs PDF contract version 2, the PDF plugin speaks version 1)"))
        assertTrue(source.renderer.rendered.isEmpty())
        assertEquals(0, source.textReads)
        assertTrue(runner.calls.isEmpty())
        assertTrue(source.closed)
        // The open document's own client refuses as well, before any request reaches the plugin.
        // zh-CN: 已打开文档的客户端同样拒绝, 插件收不到任何请求.
        val plain = PdfService(TestContext(cache), resolve = { File(root, it).path }, outputRoot = { File(root, "out") }, runner = runner)
        try {
            val document = handle(PdfPeer.BASELINE, password = null, owner = plain)
            val message = expect(PdfErrorCodes.UNSUPPORTED, "Requires 3-Paper PDF 1.1.0 or later (") {
                runBlocking { PdfMethods(plain).document(document, "makeSearchable", args("[]"))!!.run(null) }
            }
            assertTrue(message, message.contains("addTextLayer needs PDF contract version 2"))
            assertEquals(emptyList<String>(), binderCalls)
            assertTrue(runner.calls.isEmpty())
        } finally {
            plain.close()
        }
    }

    @Test
    fun cancellingTheOcrStageWritesNothing() {
        source.texts = emptyMap()
        val inside = CompletableDeferred<Unit>()
        source.onDetect = { image -> if (image == "image-2") { inside.complete(Unit); CompletableDeferred<Unit>().await() } }
        runBlocking {
            val job = async(Dispatchers.IO) { methods.module("makeSearchable", args("""["a.pdf", "o.pdf"]"""))!!.run(null) }
            inside.await()
            job.cancel()
            try {
                job.await()
                fail("the call went on after cancel()")
            } catch (_: CancellationException) {
                // Expected. zh-CN: 预期如此.
            }
        }
        assertEquals(listOf("image-1", "image-2"), source.renderer.released)
        assertTrue(runner.calls.isEmpty())
        assertTrue(source.closed)
        assertEquals(emptySet<File>(), service.pendingTemporaries)
        assertFalse(File(root, "o.pdf").exists())
    }

    @Test
    fun cancellingTheWriteStageDeletesThePayload() {
        source.texts = emptyMap()
        val entered = CompletableDeferred<Unit>()
        runner.hold = CompletableDeferred()
        runner.entered = entered
        runBlocking {
            val job = async(Dispatchers.IO) { methods.module("makeSearchable", args("""["a.pdf", "o.pdf"]"""))!!.run(null) }
            entered.await()
            val payload = runner.last().payloadFile!!
            assertTrue(payload.exists())
            // The OCR stage is over: its document is closed while the plugin writes. zh-CN: OCR 阶段已结束, 插件写入时其文档已关闭.
            assertTrue(source.closed)
            job.cancel()
            runCatching { job.await() }
            assertFalse(payload.exists())
        }
        assertEquals(emptySet<File>(), service.pendingTemporaries)
    }

    @Test
    fun progressGoesFromTheOcrStageToThePluginStages() {
        source.pageCount = 3
        source.texts = mapOf(2 to "two")
        runner.progress = mapOf("opId" to 7, "percent" to 40, "stage" to PdfContract.STAGE_WRITING, "current" to 2, "total" to 5)
        val seen = CopyOnWriteArrayList<Map<String, Any?>>()
        runBlocking { methods.module("makeSearchable", args("""["a.pdf", "o.pdf"]"""))!!.run { seen += it } }
        fun ocr(percent: Int, current: Int) = mapOf("opId" to 0, "percent" to percent, "stage" to PdfOcr.STAGE_OCR, "current" to current, "total" to 2)
        assertEquals(listOf(ocr(0, 0), ocr(50, 1), ocr(100, 2), runner.progress), seen.toList())
    }

    @Test
    fun argumentsAreCheckedWhenTheCallIsMade() {
        invalid("unknown option 'options.dpi'") { methods.module("makeSearchable", args("""["a.pdf", { "dpi": 300 }]""")) }
        invalid("'options.ocrDpi' must be") { methods.module("makeSearchable", args("""["a.pdf", { "ocrDpi": 0 }]""")) }
        invalid("'options.ocrDpi' must be") { methods.module("makeSearchable", args("""["a.pdf", { "ocrDpi": 2401 }]""")) }
        invalid("'options.force' must be a boolean") { methods.module("makeSearchable", args("""["a.pdf", { "force": 1 }]""")) }
        invalid("unknown option 'options.ocrOptions.lang'") { methods.module("makeSearchable", args("""["a.pdf", { "ocrOptions": { "lang": "zh" } }]""")) }
        invalid("'options.ocrOptions.mode' must be one of") { methods.module("makeSearchable", args("""["a.pdf", { "ocrOptions": { "mode": "x" } }]""")) }
        invalid("'options.pages' is not a page range") { methods.module("makeSearchable", args("""["a.pdf", { "pages": "a" }]""")) }
        invalid("pdf.makeSearchable takes at most 3 arguments") { methods.module("makeSearchable", args("""["a.pdf", "o.pdf", {}, 1]""")) }
        invalid("'path' is required") { methods.module("makeSearchable", args("[]")) }
        val document = handle(PdfPeer(2, emptySet()), password = null)
        invalid("PdfDocument.makeSearchable takes no password") { methods.document(document, "makeSearchable", args("""[null, { "password": "x" }]""")) }
        invalid("PdfDocument.makeSearchable takes at most 2 arguments") { methods.document(document, "makeSearchable", args("""["o.pdf", {}, 1]""")) }
        // Nothing ran. zh-CN: 没有运行任何工作.
        assertTrue(sources.opened.isEmpty())
        assertTrue(runner.calls.isEmpty())
    }

    // ------------------------------------------------------------------ fakes

    private fun call(json: String): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        return runBlocking { methods.module("makeSearchable", args(json))!!.run(null) } as Map<String, Any?>
    }

    private fun src(path: String) = File(root, path).path

    private fun args(json: String): List<JsonElement?> =
        JsonParser.parseString(json).asJsonArray.map { it.takeUnless { element -> element.isJsonNull } }

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

    private fun invalid(expected: String, block: () -> Unit) {
        expect(PdfErrorCodes.INVALID_ARGUMENT, expected, block)
    }

    /** Runs [block], expects a [code] failure whose message contains [expected], and answers the message. zh-CN: 期望失败并返回消息. */
    private fun expect(code: String, expected: String, block: () -> Unit): String {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return e.error.message
        }
        fail("expected $code containing '$expected'")
        error("unreachable")
    }

    private class Renderer : PdfOcr.Renderer<String> {
        val rendered = CopyOnWriteArrayList<Pair<Int, Int>>()
        val released = CopyOnWriteArrayList<String>()

        override suspend fun render(page: Int, dpi: Int): String = "image-$page".also { rendered += page to dpi }

        override fun release(image: String) {
            released += image
        }
    }

    /**
     * A source document of [pageCount] pages whose text layer is [texts]; its engine answers two lines per page with boxes
     * that encode the page. zh-CN: [pageCount] 页, 文本层为 [texts] 的源文档; 其引擎每页回答两行, 框里编码页码.
     */
    private class FakeSource : PdfSearchableSource {
        var pageCount = 3
        var texts: Map<Int, String> = emptyMap()
        var peer = PdfPeer(2, emptySet())
        var closed = false
        var textReads = 0
        val renderer = Renderer()
        val selections = CopyOnWriteArrayList<PdfOcrSelection>()
        var onDetect: suspend (String) -> Unit = {}
        var detector: suspend () -> PdfOcrLayers.Detector<String> = {
            PdfOcrLayers.Detector { image ->
                onDetect(image)
                val page = image.substringAfter('-').toInt()
                PdfOcrPage(1000 + page, 2000 + page, listOf(PdfOcrLine("first $page", 10 * page, 30, 400, 70), PdfOcrLine("second $page", 10 * page, 90, 500, 130)))
            }
        }

        override fun requireTextLayers() = peer.requireSupported(PdfOps.ADD_TEXT_LAYER, PdfPeer::defaultUpgradeHint)

        override suspend fun pageCount(): Int = pageCount

        override suspend fun textLayer(pages: String?): PdfTexts {
            textReads += 1
            return PdfTexts().apply { PdfPageRanges.expand(pages, pageCount).forEach { page -> this@FakeSource.texts[page]?.let { add(page, it) } } }
        }

        override fun ocr(selection: PdfOcrSelection): PdfOcrLayers<*> {
            selections += selection
            return PdfOcrLayers(renderer) { detector() }
        }

        override fun close() {
            closed = true
        }
    }

    private class FakeSources(private val source: FakeSource) : PdfSearchableSources {
        val opened = CopyOnWriteArrayList<Pair<File, String?>>()
        val documents = CopyOnWriteArrayList<PdfDocumentHandle>()

        override suspend fun open(service: PdfService, file: File, password: String?): PdfSearchableSource {
            opened += file to password
            source.closed = false
            return source
        }

        override fun of(service: PdfService, document: PdfDocumentHandle): PdfSearchableSource {
            documents += document
            source.closed = false
            return source
        }
    }

    private class Call(val op: String, val inputs: List<File>, val payloadFile: File, val payload: String, val request: Map<String, Any>, val output: File) {
        val names: List<String> get() = inputs.map { if (it == payloadFile) PAYLOAD else it.path }
    }

    /** Records each `addTextLayer` like `IPdfPlugin.run` would see it. zh-CN: 记录每次 `addTextLayer`. */
    private class FakeRunner : PdfRunner {
        val calls = CopyOnWriteArrayList<Call>()
        val answers = HashMap<String, Map<String, Any?>>()
        var progress: Map<String, Any?>? = null
        var hold: CompletableDeferred<Unit>? = null
        var entered: CompletableDeferred<Unit>? = null

        fun last(): Call = calls.last()

        override suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): PdfAnswer =
            error("makeSearchable runs a payload operation, not $op")

        override suspend fun runPayload(
            op: String,
            source: File,
            payload: File,
            images: List<File>,
            font: File?,
            output: File,
            request: PdfRequest,
            progress: PdfProgressSink?,
        ): PdfAnswer {
            val layout = PdfRuns.arrange(op, source, payload, payload.length(), images, font)
            calls += Call(op, layout.inputs, payload, payload.readText(Charsets.UTF_8), request.toMap(), output)
            this.progress?.let { progress?.onProgress(it) }
            entered?.complete(Unit)
            hold?.await()
            return PdfAnswer.of(answers[op] ?: mapOf(PdfContract.KEY_PAGE_COUNT to 1, PdfContract.KEY_SIZE_BYTES to 1L))
        }
    }

    /** Methods called on the fake Binder objects (`asBinder` and `Object` methods left out). zh-CN: 在假 Binder 对象上调用过的方法. */
    private val binderCalls = CopyOnWriteArrayList<String>()

    private fun objectMethod(proxy: Any, method: Method, args: Array<out Any?>?): Any? = when (method.name) {
        "hashCode" -> System.identityHashCode(proxy)
        "equals" -> proxy === args?.firstOrNull()
        "toString" -> "fake ${method.declaringClass.simpleName}"
        else -> null
    }

    private val binder: IBinder by lazy {
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IBinder::class.java)) { proxy, method, args ->
            when {
                method.declaringClass == Any::class.java -> objectMethod(proxy, method, args)
                method.returnType == java.lang.Boolean.TYPE -> true
                else -> null
            }
        } as IBinder
    }

    private inline fun <reified T> fake(): T = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
        if (method.declaringClass == Any::class.java) return@newProxyInstance objectMethod(proxy, method, args)
        if (method.name == "asBinder") return@newProxyInstance binder
        binderCalls += "${T::class.java.simpleName}.${method.name}"
        when (method.returnType) {
            java.lang.Boolean.TYPE -> false
            Integer.TYPE -> 1
            else -> null
        }
    } as T

    /** An open document of [peer] on `a.pdf`, opened with [password]. zh-CN: 以 [password] 打开的 `a.pdf` 文档, 对端为 [peer]. */
    private fun handle(peer: PdfPeer, password: String?, owner: PdfService = service): PdfDocumentHandle {
        val leased = AidlPluginHost.LeasedCall(PdfOpened(fake<IPdfPlugin>(), fake<IPdfDocument>()), ServiceBindingLease { binderCalls += "unbind" })
        return PdfDocumentHandle(owner, PdfDocumentClient(leased, peer, PdfPeer::defaultUpgradeHint), owner.file("a.pdf"), password)
    }

    private class TestContext(private val cache: File) : ContextWrapper(null) {

        override fun getApplicationContext(): Context = this

        override fun getCacheDir(): File = cache
    }

    private companion object {
        const val PAYLOAD = "<payload>"
    }
}
