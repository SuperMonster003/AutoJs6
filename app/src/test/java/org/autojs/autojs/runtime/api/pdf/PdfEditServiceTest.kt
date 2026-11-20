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
import org.autojs.autojs.core.plugin.pdf.PdfError
import org.autojs.autojs.core.plugin.pdf.PdfOpened
import org.autojs.autojs.core.plugin.pdf.PdfOperationListener
import org.autojs.autojs.core.plugin.pdf.PdfPeer
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.core.plugin.pdf.PdfRuns
import org.autojs.autojs.core.plugin.pdf.PdfScriptCapabilities
import org.autojs.plugin.pdf.api.IPdfDocument
import org.autojs.plugin.pdf.api.IPdfPlugin
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.autojs.plugin.pdf.api.PdfWarningCodes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The write methods of contract version 2 end to end on the host, with a fake plugin in place of `IPdfPlugin.run`
 * (3-Paper PDF roadmap P6.9, E1): the operation, the inputs in protocol order, the request keys and the payload each
 * method sends, the result it answers, the same call through `PdfDocument` (file and password of the open document,
 * D70), the temporary payload file (deleted after success, failure, cancellation and script exit), the progress, and
 * the refusal by a version-1 plugin (`UNSUPPORTED` with the upgrade hint, nothing started, D58).
 * zh-CN: 宿主侧契约版本 2 写出方法的端到端测试, 以假插件代替 `IPdfPlugin.run` (3-Paper PDF 路线图 P6.9, E1): 每个方法发送的操作, 按协议顺序的输入, 请求键与
 * payload, 返回的结果, 经 `PdfDocument` 的同一调用 (已打开文档的文件与密码, D70), 临时 payload 文件 (成功, 失败, 取消与脚本退出后删除), 进度, 以及版本 1
 * 插件的拒绝 (`UNSUPPORTED` 加升级提示, 不启动任何操作, D58).
 */
class PdfEditServiceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val root by lazy { folder.newFolder("work") }
    private val cache by lazy { folder.newFolder("cache") }

    private val runner = FakeRunner()

    private val service by lazy {
        PdfService(
            context = TestContext(cache),
            resolve = { path -> if (File(path).isAbsolute) path else File(root, path).path },
            outputRoot = { File(root, "out") },
            runner = runner,
        )
    }

    private val methods by lazy { PdfMethods(service) }

    @After
    fun tearDown() = service.close()

    @Test
    fun everyWriteMethodSendsItsOperationRequestAndPayload() {
        call("fillForm", """["a.pdf", "o.pdf", { "name": "x" }, { "ignoreMissing": true, "password": "pw" }]""")
        runner.last().run {
            assertEquals(PdfOps.FILL_FORM, op)
            assertEquals(listOf(src("a.pdf"), PAYLOAD), names)
            assertEquals(mapOf(PdfContract.KEY_PASSWORD to "pw", PdfContract.KEY_IGNORE_MISSING to true), request)
            assertEquals(json("""{ "values": { "name": "x" } }"""), json(payload!!))
            assertEquals(File(root, "o.pdf"), output)
        }
        call("watermark", """["a.pdf", { "image": "logo.png" }]""")
        runner.last().run {
            assertEquals(PdfOps.STAMP, op)
            assertEquals(listOf(src("a.pdf"), PAYLOAD, src("logo.png")), names)
            assertEquals(mapOf(PdfContract.KEY_DISPLAY_NAME to "a.pdf"), request)
            assertEquals(1, imageCount)
            assertEquals(false, hasFont)
        }
        call("stamp", """["a.pdf", null, { "pageNumbers": true, "items": [ { "type": "image", "image": "b.png" }, { "type": "image", "image": "c.png" } ], "fontPath": "f.ttf" }]""")
        runner.last().run {
            // Protocol order: source, payload, images, font (appendix C.4). zh-CN: 协议顺序: 源, payload, 图片, 字体 (附录 C.4).
            assertEquals(listOf(src("a.pdf"), PAYLOAD, src("b.png"), src("c.png"), src("f.ttf")), names)
            assertEquals(2, imageCount)
            assertEquals(true, hasFont)
            assertEquals(3, json(payload!!).asJsonObject.getAsJsonArray("items").size())
        }
        call("addTextLayer", """["a.pdf", [ { "page": 1, "width": 10, "height": 10, "lines": [] } ], { "force": true }]""")
        runner.last().run {
            assertEquals(PdfOps.ADD_TEXT_LAYER, op)
            assertEquals(listOf(src("a.pdf"), PAYLOAD), names)
            assertEquals(mapOf(PdfContract.KEY_FORCE to true), request)
        }
        call("compress", """["a.pdf", "o.pdf", { "preset": "high" }]""")
        runner.last().run {
            assertEquals(PdfOps.COMPRESS, op)
            // compress takes the source alone, no payload (D59). zh-CN: compress 只有源文件, 没有 payload (D59).
            assertEquals(listOf(src("a.pdf")), names)
            assertNull(payload)
            assertEquals(mapOf(PdfContract.KEY_IMAGE_DPI to 220, PdfContract.KEY_IMAGE_QUALITY to 85), request)
        }
        call("setInfo", """["a.pdf", { "title": "T" }]""")
        runner.last().run {
            assertEquals(PdfOps.SET_INFO, op)
            assertEquals(json("""{ "info": { "title": "T" } }"""), json(payload!!))
        }
        call("setOutline", """["a.pdf", null]""")
        runner.last().run {
            assertEquals(PdfOps.SET_OUTLINE, op)
            assertEquals(json("""{ "items": [] }"""), json(payload!!))
            assertTrue(output.parentFile == File(root, "out") && output.name.startsWith("a-setOutline-") && output.name.endsWith(".pdf"))
        }
        call("setOutline", """["a.pdf", "o.pdf", null]""")
        assertEquals(File(root, "o.pdf"), runner.last().output)
        call("setOutline", """["a.pdf", null, [ { "title": "A", "page": 1 } ]]""")
        runner.last().run {
            assertEquals(json("""{ "items": [ { "title": "A", "page": 1 } ] }"""), json(payload!!))
            assertEquals(File(root, "out"), output.parentFile)
        }
        // Every temporary payload is gone once its call ended. zh-CN: 每个临时 payload 在调用结束后都已删除.
        assertTrue(runner.calls.mapNotNull { it.payloadFile }.none(File::exists))
        assertEquals(emptySet<File>(), service.pendingTemporaries)
    }

    @Test
    fun theResultsCarryTheCompletionKeysOfEachOperation() {
        runner.answers[PdfOps.FILL_FORM] = mapOf(PdfContract.KEY_PAGE_COUNT to 2, PdfContract.KEY_SIZE_BYTES to 900L, PdfContract.KEY_FILLED to 3)
        assertEquals(
            mapOf("path" to File(root, "o.pdf").path, "pageCount" to 2, "sizeBytes" to 900, "warnings" to emptyList<String>(), "warningCodes" to emptyList<String?>(), "filled" to 3),
            call("fillForm", """["a.pdf", "o.pdf", {}]"""),
        )
        runner.answers[PdfOps.ADD_TEXT_LAYER] = mapOf(
            PdfContract.KEY_PAGE_COUNT to 3, PdfContract.KEY_SIZE_BYTES to 10L, PdfContract.KEY_LAYER_PAGES to 2, PdfContract.KEY_SKIPPED_PAGES to 1, PdfContract.KEY_LINES to 40,
        )
        val layered = call("addTextLayer", """["a.pdf", "o.pdf", []]""")
        assertEquals(listOf(2, 1, 40), listOf(layered["layerPages"], layered["skippedPages"], layered["lines"]))
        runner.answers[PdfOps.COMPRESS] = mapOf(
            PdfContract.KEY_PAGE_COUNT to 3,
            PdfContract.KEY_SIZE_BYTES to 5_000_000_000L,
            PdfContract.KEY_SOURCE_BYTES to 4_000L,
            PdfContract.KEY_IMAGES_TOTAL to 5,
            PdfContract.KEY_IMAGES_RECOMPRESSED to 3,
            PdfContract.KEY_IMAGES_SKIPPED to 2,
            PdfContract.KEY_OBJECT_STREAMS to true,
            PdfContract.KEY_WARNINGS to arrayOf("the output is not smaller than the source"),
            PdfContract.KEY_WARNING_CODES to arrayOf(PdfWarningCodes.OUTPUT_NOT_SMALLER),
            PdfContract.KEY_WARNING_ARGS to arrayOf("""{"sizeBytes":5000000000,"sourceBytes":4000}"""),
        )
        // D57: a larger output is a result with a warning, not an error. zh-CN: D57: 输出更大时照样返回结果并带警告, 不报错.
        assertEquals(
            mapOf(
                "path" to File(root, "o.pdf").path, "pageCount" to 3, "sizeBytes" to 5.0E9, "warnings" to listOf("the output is not smaller than the source"),
                "warningCodes" to listOf("OUTPUT_NOT_SMALLER"),
                "sourceBytes" to 4000, "images" to mapOf("total" to 5, "recompressed" to 3, "skipped" to 2), "objectStreams" to true,
            ),
            call("compress", """["a.pdf", "o.pdf"]"""),
        )
        runner.answers[PdfOps.SET_INFO] = mapOf(PdfContract.KEY_PAGE_COUNT to 1, PdfContract.KEY_SIZE_BYTES to 7L)
        assertEquals(setOf("path", "pageCount", "sizeBytes", "warnings", "warningCodes"), call("setInfo", """["a.pdf", "o.pdf", { "title": null }]""").keys)
    }

    @Test
    fun thePdfDocumentFormsSendTheSameCallsWithTheOpeningPassword() {
        val document = handle(PdfPeer(2, emptySet()), password = "pw")
        val pairs = listOf(
            "fillForm" to ("""["a.pdf", "o.pdf", { "n": true }, { "flatten": true, "password": "pw" }]""" to """["o.pdf", { "n": true }, { "flatten": true }]"""),
            "watermark" to ("""["a.pdf", "o.pdf", { "text": "W", "password": "pw" }]""" to """["o.pdf", { "text": "W" }]"""),
            "stamp" to ("""["a.pdf", "o.pdf", { "footer": "F", "items": [ { "type": "image", "image": "i.png" } ], "password": "pw" }]""" to
                """["o.pdf", { "footer": "F", "items": [ { "type": "image", "image": "i.png" } ] }]"""),
            "addTextLayer" to ("""["a.pdf", "o.pdf", [], { "password": "pw" }]""" to """["o.pdf", []]"""),
            "compress" to ("""["a.pdf", "o.pdf", { "preset": "low", "password": "pw" }]""" to """["o.pdf", { "preset": "low" }]"""),
            "setInfo" to ("""["a.pdf", "o.pdf", { "author": "A" }, { "password": "pw" }]""" to """["o.pdf", { "author": "A" }]"""),
            "setOutline" to ("""["a.pdf", "o.pdf", [ { "title": "T" } ], { "password": "pw" }]""" to """["o.pdf", [ { "title": "T" } ]]"""),
        )
        pairs.forEach { (name, calls) ->
            val moduleResult = call(name, calls.first)
            val viaModule = runner.last()
            val documentResult = runBlocking { methods.document(document, name, args(calls.second))!!.run(null) }
            val viaDocument = runner.last()
            assertEquals(name, viaModule.op, viaDocument.op)
            assertEquals(name, viaModule.names, viaDocument.names)
            assertEquals(name, viaModule.request, viaDocument.request)
            assertEquals(name, viaModule.payload, viaDocument.payload)
            assertEquals(name, viaModule.output, viaDocument.output)
            assertEquals(name, viaModule.imageCount, viaDocument.imageCount)
            assertEquals(name, moduleResult, documentResult)
            assertEquals(name, "pw", viaDocument.request[PdfContract.KEY_PASSWORD])
        }
        // Default outputs of the document are named after its file. zh-CN: 文档的默认输出以其文件命名.
        runBlocking { methods.document(document, "compress", args("[]"))!!.run(null) }
        assertTrue(runner.last().output.name.startsWith("a-compress-"))
        // The open document is already unlocked: a password option is refused. zh-CN: 文档已解锁: 拒绝 password 选项.
        invalid("PdfDocument.compress takes no password") { methods.document(document, "compress", args("""[null, { "password": "x" }]""")) }
        invalid("PdfDocument.fillForm takes no password") { methods.document(document, "fillForm", args("""[{}, { "password": "x" }]""")) }
        invalid("PdfDocument.setInfo takes at most 2 arguments") { methods.document(document, "setInfo", args("""["o.pdf", {}, { "password": "x" }]""")) }
    }

    @Test
    fun theStampCarriesTheSourceNameForThePlaceholder() {
        call("stamp", """["sub/报告.PDF", { "header": "{name}" }]""")
        assertEquals("报告.PDF", runner.last().request[PdfContract.KEY_DISPLAY_NAME])
        assertTrue(runner.last().output.name.startsWith("报告-stamp-"))
    }

    @Test
    fun thePayloadIsDeletedAfterFailureCancellationAndScriptExit() {
        // Failure. zh-CN: 失败.
        runner.failure = PdfPluginException(PdfError(PdfErrorCodes.INVALID_ARGUMENT, "unknown field"))
        try {
            call("fillForm", """["a.pdf", { "x": "1" }]""")
            fail("the fake plugin failed")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.INVALID_ARGUMENT, e.code)
        }
        assertFalse(runner.last().payloadFile!!.exists())
        runner.failure = null
        // Cancellation of the caller (Async cancel(), script stop). zh-CN: 调用方被取消 (Async 的 cancel(), 脚本停止).
        val entered = CompletableDeferred<Unit>()
        runner.hold = CompletableDeferred()
        runner.entered = entered
        runBlocking {
            val job = async(Dispatchers.IO) { methods.module("setInfo", args("""["a.pdf", { "title": "t" }]"""))!!.run(null) }
            entered.await()
            val payload = runner.last().payloadFile!!
            assertTrue(payload.exists())
            assertEquals(setOf(payload), service.pendingTemporaries)
            job.cancel()
            runCatching { job.await() }
            assertFalse(payload.exists())
            assertEquals(emptySet<File>(), service.pendingTemporaries)
        }
        // Script exit while the call still runs: close() deletes the file. zh-CN: 调用仍在运行时脚本退出: close() 删除文件.
        val again = CompletableDeferred<Unit>()
        runner.hold = CompletableDeferred()
        runner.entered = again
        runBlocking {
            val job = async(Dispatchers.IO) { runCatching { methods.module("setOutline", args("""["a.pdf", []]"""))!!.run(null) } }
            again.await()
            val payload = runner.last().payloadFile!!
            assertTrue(payload.exists())
            service.close()
            assertFalse(payload.exists())
            runner.hold!!.complete(Unit)
            job.await()
        }
        assertEquals(emptySet<File>(), service.pendingTemporaries)
        // After exit the service refuses new calls. zh-CN: 退出后服务拒绝新的调用.
        try {
            call("compress", """["a.pdf"]""")
            fail("the service is closed")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.SESSION_CLOSED, e.code)
        }
    }

    @Test
    fun progressReachesTheSinkOfTheAsyncForm() {
        runner.progress = mapOf("opId" to 7, "percent" to 50, "stage" to PdfContract.STAGE_VERIFYING, "current" to 1, "total" to 2)
        val seen = CopyOnWriteArrayList<Map<String, Any?>>()
        runBlocking { methods.module("compress", args("""["a.pdf"]"""))!!.run { seen += it } }
        assertEquals(listOf(runner.progress), seen)
    }

    @Test
    fun aVersionOnePluginRefusesEveryNewMethodBeforeAnythingStarts() {
        val refusing = VersionOneRunner()
        val old = PdfService(TestContext(cache), resolve = { File(root, it).path }, outputRoot = { File(root, "out") }, runner = refusing)
        try {
            val table = PdfMethods(old)
            val calls = linkedMapOf(
                "fillForm" to """["a.pdf", { "a": "b" }]""",
                "watermark" to """["a.pdf", { "text": "W" }]""",
                "stamp" to """["a.pdf", { "pageNumbers": true, "items": [ { "type": "image", "image": "i.png" } ], "fontPath": "f.ttf" }]""",
                "addTextLayer" to """["a.pdf", []]""",
                "compress" to """["a.pdf"]""",
                "setInfo" to """["a.pdf", { "title": "t" }]""",
                "setOutline" to """["a.pdf", []]""",
            )
            // makeSearchable refuses after opening its source, before any OCR (PdfSearchableTest). zh-CN: makeSearchable 在打开源之后, 任何 OCR 之前拒绝.
            assertEquals(PdfScriptCapabilities.VERSION_2_METHODS - "forms" - "makeSearchable", calls.keys.toList())
            calls.forEach { (name, json) ->
                try {
                    runBlocking { table.module(name, args(json))!!.run(null) }
                    fail("$name ran on a version-1 plugin")
                } catch (e: PdfPluginException) {
                    assertEquals(name, PdfErrorCodes.UNSUPPORTED, e.code)
                    assertTrue(e.error.message, e.error.message.startsWith("Requires 3-Paper PDF 1.1.0 or later ("))
                    assertTrue(e.error.message, e.error.message.endsWith("needs PDF contract version 2, the PDF plugin speaks version 1)"))
                }
            }
            assertEquals(0, refusing.started)
            assertEquals(7, refusing.refused)
            assertEquals(emptySet<File>(), old.pendingTemporaries)
            assertTrue(File(cache, PdfService.INPUT_DIRECTORY).listFiles().orEmpty().isEmpty())
        } finally {
            old.close()
        }
        // forms asks the open document, whose version-1 client refuses before any request. zh-CN: forms 询问已打开的文档, 其版本 1 客户端在发请求前拒绝.
        val document = handle(PdfPeer.BASELINE, password = null)
        try {
            runBlocking { methods.document(document, "forms", args("[]"))!!.run(null) }
            fail("forms ran on a version-1 plugin")
        } catch (e: PdfPluginException) {
            assertEquals(PdfErrorCodes.UNSUPPORTED, e.code)
            assertTrue(e.error.message, e.error.message.startsWith("Requires 3-Paper PDF 1.1.0 or later ("))
        }
        assertEquals(emptyList<String>(), binderCalls.filter { it.startsWith("IPdfDocument.getFormFields") })
    }

    @Test
    fun theFormsOfTheTableParseWithoutWork() {
        assertNotNull(methods.module("forms", args("""["a.pdf", { "password": "p" }]""")))
        invalid("unknown option 'options.pages'") { methods.module("forms", args("""["a.pdf", { "pages": "1" }]""")) }
        invalid("PdfDocument.forms takes at most 0 arguments") { methods.document(handle(PdfPeer(2, emptySet()), null), "forms", args("""[{}]""")) }
        invalid("pdf.compress takes at most 3 arguments") { methods.module("compress", args("""["a.pdf", "o.pdf", {}, 1]""")) }
        invalid("'options' is required: pdf.watermark needs text or image") { methods.module("watermark", args("""["a.pdf", "o.pdf"]""")) }
    }

    // ------------------------------------------------------------------ fakes

    private fun call(name: String, json: String): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        return runBlocking { methods.module(name, args(json))!!.run(null) } as Map<String, Any?>
    }

    private fun src(path: String) = File(root, path).path

    private fun args(json: String): List<JsonElement?> =
        JsonParser.parseString(json).asJsonArray.map { it.takeUnless { element -> element.isJsonNull } }

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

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

    /** One `run` the fake plugin received. zh-CN: 假插件收到的一次 `run`. */
    private class Call(
        val op: String,
        val inputs: List<File>,
        val payloadFile: File?,
        val payload: String?,
        val request: Map<String, Any>,
        val output: File,
        val imageCount: Int?,
        val hasFont: Boolean?,
    ) {
        /** Input paths with the payload (a new temporary file each call) written as [PAYLOAD]. zh-CN: 输入路径, payload 记为 [PAYLOAD]. */
        val names: List<String> get() = inputs.map { if (it == payloadFile) PAYLOAD else it.path }
    }

    /** Records each call like `IPdfPlugin.run` would see it; the input order is `PdfRuns.arrange`, as in `startPayloadRun`. zh-CN: 记录每次调用. */
    private class FakeRunner : PdfRunner {
        val calls = CopyOnWriteArrayList<Call>()
        val answers = HashMap<String, Map<String, Any?>>()
        var failure: Throwable? = null
        var progress: Map<String, Any?>? = null
        var hold: CompletableDeferred<Unit>? = null
        var entered: CompletableDeferred<Unit>? = null

        fun last(): Call = calls.last()

        override suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): PdfAnswer {
            calls += Call(op, inputs, null, null, request.toMap(), output, null, null)
            return answer(op, progress)
        }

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
            assertEquals(PdfContract.PAYLOAD_INPUT_INDEX, layout.inputs.indexOf(payload))
            calls += Call(op, layout.inputs, payload, payload.readText(Charsets.UTF_8), request.toMap(), output, layout.imageCount, layout.hasFont)
            return answer(op, progress)
        }

        private suspend fun answer(op: String, sink: PdfProgressSink?): PdfAnswer {
            progress?.let { sink?.onProgress(it) }
            entered?.complete(Unit)
            hold?.await()
            failure?.let { throw it }
            return PdfAnswer.of(answers[op] ?: mapOf(PdfContract.KEY_PAGE_COUNT to 1, PdfContract.KEY_SIZE_BYTES to 1L))
        }
    }

    /** `startRun` / `startPayloadRun` against 3-Paper PDF 1.0.0: the version gate of `PdfRuns.launch`. zh-CN: 对 3-Paper PDF 1.0.0 的版本门. */
    private class VersionOneRunner : PdfRunner {
        var started = 0
        var refused = 0

        private val listener = object : PdfOperationListener {
            override fun onComplete(result: android.os.Bundle) = fail("completed")
            override fun onError(error: PdfError) = fail("failed: $error")
        }

        override suspend fun run(op: String, inputs: List<File>, output: File, request: PdfRequest, progress: PdfProgressSink?): PdfAnswer = refuse(op)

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
            PdfRuns.arrange(op, source, payload, payload.length(), images, font)
            return refuse(op)
        }

        private suspend fun refuse(op: String): PdfAnswer {
            try {
                PdfRuns.launch(PdfPeer.BASELINE, op, PdfPeer::defaultUpgradeHint, listener, {}) { _, _ ->
                    started += 1
                    error("started")
                }
            } catch (e: PdfPluginException) {
                refused += 1
                throw e
            }
            error("launch returned")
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
    private fun handle(peer: PdfPeer, password: String?): PdfDocumentHandle {
        val leased = AidlPluginHost.LeasedCall(PdfOpened(fake<IPdfPlugin>(), fake<IPdfDocument>()), ServiceBindingLease { binderCalls += "unbind" })
        return PdfDocumentHandle(service, PdfDocumentClient(leased, peer, PdfPeer::defaultUpgradeHint), service.file("a.pdf"), password)
    }

    private class TestContext(private val cache: File) : ContextWrapper(null) {

        override fun getApplicationContext(): Context = this

        override fun getCacheDir(): File = cache
    }

    private companion object {
        const val PAYLOAD = "<payload>"
    }
}
